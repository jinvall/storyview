package com.example.workers

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.ai.ImageGenerationRequest
import com.example.ai.PromptBuilder
import com.example.di.StoryForgeContainer
import com.example.domain.model.GenerationJob
import com.example.domain.model.GenerationStatus
import com.example.domain.model.ImageResolutionOption
import com.example.domain.model.MediaAsset
import com.example.domain.model.MediaAssetType
import kotlinx.coroutines.flow.first
import java.util.UUID

/**
 * Persistent background WorkManager worker for batch storyboard photo generation
 * across unapproved frames and automatic project preservation.
 */
class StoryboardBatchWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val projectId = inputData.getString(KEY_PROJECT_ID) ?: return Result.failure()
        val providerId = inputData.getString(KEY_PROVIDER_ID) ?: com.example.ai.LocalPreVizSlateProvider.PROVIDER_ID
        val container = StoryForgeContainer.getInstance(applicationContext)
        val repo = container.repository
        val bundle = repo.getProjectBundle(projectId) ?: return Result.failure()

        val targetFrames = bundle.frames.sortedBy { it.orderIndex }
            .filter { !it.imageApproved && it.approvedImagePath == null }

        if (targetFrames.isEmpty()) {
            return Result.success(workDataOf(KEY_COMPLETED_COUNT to 0))
        }

        val imageProvider = container.providerRegistry.getImageProvider(providerId)
        val charById = bundle.characters.associateBy { it.id }
        val locById = bundle.locations.associateBy { it.id }
        val sceneById = bundle.scenes.associateBy { it.id }

        var completedCount = 0
        for ((index, frame) in targetFrames.withIndex()) {
            if (isStopped) break
            setProgress(workDataOf(KEY_PROGRESS to (index.toFloat() / targetFrames.size)))

            val jobId = "batch_${frame.id}_${System.currentTimeMillis()}"
            repo.upsertJob(
                GenerationJob(
                    id = jobId,
                    projectId = projectId,
                    targetId = frame.id,
                    targetLabel = "Frame ${frame.frameNumber}: ${frame.shotTitle}",
                    jobType = "PHOTO",
                    providerId = providerId,
                    status = GenerationStatus.PROCESSING,
                    progress = 0.2f,
                    estimatedCostUsd = imageProvider.estimateCostUsd(ImageResolutionOption.RES_1K)
                )
            )
            repo.saveFrame(frame.copy(imageStatus = GenerationStatus.PROCESSING, lastError = null))

            val chars = frame.characterIds.mapNotNull { charById[it] }
            val loc = frame.locationId?.let { locById[it] }
            val scene = sceneById[frame.sceneId]

            val refBitmaps = buildList {
                chars.forEach { c ->
                    container.mediaStorage.loadSampledBitmap(c.canonicalReferencePath, 640)?.let { add(it) }
                }
                loc?.referenceImagePath?.let { p ->
                    container.mediaStorage.loadSampledBitmap(p, 640)?.let { add(it) }
                }
            }

            val prompt = PromptBuilder.buildImagePrompt(bundle.project, frame, scene, chars, loc)
            val result = imageProvider.generateOrEditImage(
                ImageGenerationRequest(
                    frameId = frame.id,
                    prompt = prompt,
                    style = frame.visualStyle,
                    aspectRatio = frame.aspectRatio,
                    resolution = ImageResolutionOption.RES_1K,
                    referenceBitmaps = refBitmaps
                )
            )

            refBitmaps.forEach { it.recycle() }

            result.onSuccess { output ->
                val (fullPath, thumbPath) = container.mediaStorage.saveGeneratedBitmap(output.bitmap, "frame_${frame.frameNumber}")
                output.bitmap.recycle()
                val updated = frame.copy(
                    approvedImagePath = fullPath,
                    candidateImagePaths = (listOf(fullPath) + frame.candidateImagePaths).distinct(),
                    imageStatus = GenerationStatus.COMPLETED,
                    lastError = null
                )
                repo.saveFrame(updated)
                repo.recordMediaAsset(
                    MediaAsset(
                        id = "asset_${UUID.randomUUID().toString().take(10)}",
                        projectId = projectId,
                        frameId = frame.id,
                        assetType = MediaAssetType.PHOTO,
                        filePath = fullPath,
                        thumbnailPath = thumbPath,
                        promptUsed = output.resolvedPrompt,
                        providerId = output.providerId,
                        style = frame.visualStyle.displayName,
                        aspectRatio = frame.aspectRatio.label,
                        resolution = ImageResolutionOption.RES_1K.label
                    )
                )
                repo.upsertJob(
                    GenerationJob(
                        id = jobId,
                        projectId = projectId,
                        targetId = frame.id,
                        targetLabel = "Frame ${frame.frameNumber}: ${frame.shotTitle}",
                        jobType = "PHOTO",
                        providerId = providerId,
                        status = GenerationStatus.COMPLETED,
                        progress = 1f,
                        estimatedCostUsd = output.estimatedCostUsd
                    )
                )
                completedCount++
            }.onFailure { err ->
                repo.saveFrame(
                    frame.copy(
                        imageStatus = GenerationStatus.FAILED,
                        lastError = err.localizedMessage ?: "Generation failed"
                    )
                )
                repo.upsertJob(
                    GenerationJob(
                        id = jobId,
                        projectId = projectId,
                        targetId = frame.id,
                        targetLabel = "Frame ${frame.frameNumber}: ${frame.shotTitle}",
                        jobType = "PHOTO",
                        providerId = providerId,
                        status = GenerationStatus.FAILED,
                        progress = 0f,
                        errorMessage = err.localizedMessage
                    )
                )
            }
        }

        val settings = container.preferences.settings.first()
        if (settings.cloudSyncEnabled && bundle.project.cloudSyncEnabled) {
            repo.syncProjectToCloud(projectId)
        }

        return Result.success(Data.Builder().putInt(KEY_COMPLETED_COUNT, completedCount).build())
    }

    companion object {
        const val KEY_PROJECT_ID = "project_id"
        const val KEY_PROVIDER_ID = "provider_id"
        const val KEY_PROGRESS = "progress"
        const val KEY_COMPLETED_COUNT = "completed_count"

        fun enqueueBatch(context: Context, projectId: String, providerId: String) {
            val builder = OneTimeWorkRequestBuilder<StoryboardBatchWorker>()
                .setInputData(
                    workDataOf(
                        KEY_PROJECT_ID to projectId,
                        KEY_PROVIDER_ID to providerId
                    )
                )
            if (providerId != com.example.ai.LocalPreVizSlateProvider.PROVIDER_ID) {
                builder.setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
            }
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(
                    "storyforge_batch_$projectId",
                    ExistingWorkPolicy.REPLACE,
                    builder.build()
                )
        }
    }
}
