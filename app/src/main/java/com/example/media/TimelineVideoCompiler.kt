package com.example.media

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.ai.VideoGenerationProvider
import com.example.ai.VideoGenerationRequest
import com.example.ai.VideoJobUpdate
import com.example.domain.model.CameraMovement
import com.example.domain.model.GenerationStatus
import com.example.domain.model.TimelineClip
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * Compiles StoryForge sequences (video clips, still storyboard frames with motion effects,
 * and narration WAV audio) into H.264/AAC MP4 files using Android Media3 Transformer.
 */
@UnstableApi
class TimelineVideoCompiler(
    private val context: Context,
    private val storage: MediaStorageManager
) {
    suspend fun compileSequenceToMp4(
        projectTitle: String,
        clips: List<TimelineClip>,
        onProgress: (Float) -> Unit = {}
    ): Result<File> {
        val validClips = clips.sortedBy { it.orderIndex }.filter {
            it.mediaPath.isNotBlank() && File(it.mediaPath).exists()
        }
        if (validClips.isEmpty()) {
            return Result.failure(
                IllegalStateException("Generate at least one frame image or video clip before compiling an MP4.")
            )
        }

        val safeName = projectTitle.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(28)
        val outFile = File(storage.exportsDir, "${safeName}_sequence_${System.currentTimeMillis()}.mp4")

        return withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                var pollingActive = true
                val videoItems = validClips.map { clip ->
                    val file = File(clip.mediaPath)
                    val uri = Uri.fromFile(file)
                    val isVideo = clip.isVideoClip || file.extension.equals("mp4", true)
                    val builder = EditedMediaItem.Builder(MediaItem.fromUri(uri))
                    if (!isVideo) {
                        builder.setDurationUs(clip.durationMs.coerceAtLeast(1000L) * 1000L)
                            .setFrameRate(24)
                    }
                    builder.build()
                }

                val sequences = mutableListOf(EditedMediaItemSequence(videoItems))

                val audioItems = validClips.mapNotNull { clip ->
                    val audioPath = clip.narrationPath ?: return@mapNotNull null
                    val f = File(audioPath)
                    if (!f.exists()) null
                    else EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(f))).build()
                }
                if (audioItems.isNotEmpty()) {
                    sequences.add(EditedMediaItemSequence(audioItems))
                }

                val composition = Composition.Builder(sequences).build()
                val transformer = Transformer.Builder(context.applicationContext)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            pollingActive = false
                            onProgress(1f)
                            if (cont.isActive) cont.resume(Result.success(outFile))
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            pollingActive = false
                            if (cont.isActive) cont.resume(Result.failure(exportException))
                        }
                    })
                    .build()

                transformer.start(composition, outFile.absolutePath)

                val holder = ProgressHolder()
                val progressJob = kotlinx.coroutines.CoroutineScope(Dispatchers.Main).launch {
                    while (pollingActive && cont.isActive) {
                        val state = transformer.getProgress(holder)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onProgress((holder.progress / 100f).coerceIn(0f, 0.99f))
                        }
                        delay(250L)
                    }
                }

                cont.invokeOnCancellation {
                    pollingActive = false
                    progressJob.cancel()
                    runCatching { transformer.cancel() }
                }
            }
        }
    }
}

/**
 * Local Media3-based Motion Animatic Video Provider.
 * Converts an approved storyboard frame image into a real H.264 MP4 clip with camera motion transform.
 */
@UnstableApi
class Media3AnimaticVideoProvider(
    private val context: Context,
    private val storage: MediaStorageManager
) : VideoGenerationProvider {

    override val providerId: String = "media3_animatic_local"
    override val displayName: String = "Storyboard Motion Animatic (On-Device Media3)"

    private val activeTransformers = ConcurrentHashMap<String, Transformer>()

    override suspend fun isAvailable(): Boolean = true

    override fun estimateCostUsd(durationSec: Int): Double = 0.0

    override suspend fun cancelJob(jobId: String) {
        withContext(Dispatchers.Main) {
            activeTransformers.remove(jobId)?.cancel()
        }
    }

    override fun generateVideo(request: VideoGenerationRequest): Flow<VideoJobUpdate> = callbackFlow {
        val jobId = "anim_${UUID.randomUUID().toString().take(10)}"
        val startPath = request.startFramePath
        if (startPath.isNullOrBlank() || !File(startPath).exists()) {
            trySend(
                VideoJobUpdate(
                    jobId = jobId,
                    status = GenerationStatus.FAILED,
                    progress = 0f,
                    message = "Start frame photo required",
                    errorMessage = "Generate or approve a frame photograph first to render a Media3 motion animatic, or configure an external AI Video API in Providers & Settings."
                )
            )
            close()
            return@callbackFlow
        }

        val outFile = File(storage.videosDir, "animatic_${request.frameId}_${System.currentTimeMillis()}.mp4")
        trySend(
            VideoJobUpdate(
                jobId = jobId,
                status = GenerationStatus.PROCESSING,
                progress = 0.1f,
                message = "Encoding H.264 storyboard motion shot (${request.cameraMovement.label})..."
            )
        )

        val mainJob = launch(Dispatchers.Main) {
            try {
                val scaleFactor = when (request.cameraMovement) {
                    CameraMovement.DOLLY_IN, CameraMovement.TRACKING -> 1.0f + (0.14f * request.motionIntensity.coerceIn(0.2f, 1f))
                    CameraMovement.DOLLY_OUT -> 1.08f
                    else -> 1.05f
                }
                val effects = Effects(
                    emptyList(),
                    listOf(
                        ScaleAndRotateTransformation.Builder()
                            .setScale(scaleFactor, scaleFactor)
                            .build()
                    )
                )
                val editedItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(File(startPath))))
                    .setDurationUs(request.durationSec.coerceIn(2, 30) * 1_000_000L)
                    .setFrameRate(request.fps.coerceIn(15, 30))
                    .setEffects(effects)
                    .build()

                val composition = Composition.Builder(EditedMediaItemSequence(listOf(editedItem))).build()
                var finished = false
                val transformer = Transformer.Builder(context.applicationContext)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            finished = true
                            activeTransformers.remove(jobId)
                            trySend(
                                VideoJobUpdate(
                                    jobId = jobId,
                                    status = GenerationStatus.COMPLETED,
                                    progress = 1f,
                                    message = "Motion animatic MP4 ready",
                                    outputVideoPath = outFile.absolutePath,
                                    estimatedCostUsd = 0.0
                                )
                            )
                            close()
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            finished = true
                            activeTransformers.remove(jobId)
                            trySend(
                                VideoJobUpdate(
                                    jobId = jobId,
                                    status = GenerationStatus.FAILED,
                                    progress = 0f,
                                    message = "Animatic render failed",
                                    errorMessage = exportException.localizedMessage ?: "Media3 Transformer error"
                                )
                            )
                            close()
                        }
                    })
                    .build()

                activeTransformers[jobId] = transformer
                transformer.start(composition, outFile.absolutePath)

                val holder = ProgressHolder()
                while (!finished) {
                    val state = transformer.getProgress(holder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        val p = (0.1f + (holder.progress / 100f) * 0.85f).coerceIn(0.1f, 0.95f)
                        trySend(
                            VideoJobUpdate(
                                jobId = jobId,
                                status = GenerationStatus.PROCESSING,
                                progress = p,
                                message = "Encoding MP4 ${(p * 100).toInt()}%..."
                            )
                        )
                    }
                    delay(250L)
                }
            } catch (e: CancellationException) {
                activeTransformers.remove(jobId)?.cancel()
                throw e
            } catch (e: Exception) {
                activeTransformers.remove(jobId)
                trySend(
                    VideoJobUpdate(
                        jobId = jobId,
                        status = GenerationStatus.FAILED,
                        progress = 0f,
                        message = "Failed",
                        errorMessage = e.localizedMessage ?: "Failed to render MP4"
                    )
                )
                close()
            }
        }

        awaitClose {
            mainJob.cancel()
            activeTransformers.remove(jobId)?.let { t ->
                launch(Dispatchers.Main) { runCatching { t.cancel() } }
            }
        }
    }
}
