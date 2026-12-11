package com.example.ai

import android.content.Context
import android.media.MediaMetadataRetriever
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Modular local Audio & Narration synthesizer powered by Android TextToSpeech.
 * Synthesizes real WAV files for timeline synchronization and preview without external keys.
 */
class AndroidTtsAudioProvider(
    private val context: Context,
    private val outputDir: File
) : AudioNarrationProvider {

    override val providerId: String = "android_tts_local"
    override val displayName: String = "On-Device Studio Narration (TTS)"

    override suspend fun isAvailable(): Boolean = true

    override suspend fun synthesizeSpeech(request: AudioSynthesisRequest): Result<AudioSynthesisOutput> =
        withContext(Dispatchers.IO) {
            if (request.text.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Narration or dialogue text is empty."))
            }
            outputDir.mkdirs()
            val outFile = File(outputDir, "narration_${request.id}_${System.currentTimeMillis()}.wav")

            suspendCancellableCoroutine { cont ->
                var tts: TextToSpeech? = null
                tts = TextToSpeech(context.applicationContext) { status ->
                    if (status != TextToSpeech.SUCCESS) {
                        tts?.shutdown()
                        if (cont.isActive) {
                            cont.resume(Result.failure(IllegalStateException("TextToSpeech engine unavailable on this device.")))
                        }
                        return@TextToSpeech
                    }
                    val engine = tts ?: return@TextToSpeech
                    engine.language = Locale.US
                    engine.setPitch(request.pitch.coerceIn(0.6f, 1.6f))
                    engine.setSpeechRate(request.speechRate.coerceIn(0.6f, 1.6f))
                    val utteranceId = "sf_utt_${request.id}"
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) {}
                        override fun onDone(id: String?) {
                            engine.shutdown()
                            val durationMs = readAudioDurationMs(outFile).coerceAtLeast(1500L)
                            if (cont.isActive) {
                                cont.resume(
                                    Result.success(
                                        AudioSynthesisOutput(
                                            filePath = outFile.absolutePath,
                                            durationMs = durationMs,
                                            providerId = providerId
                                        )
                                    )
                                )
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(id: String?) {
                            engine.shutdown()
                            if (cont.isActive) {
                                cont.resume(Result.failure(IllegalStateException("TTS synthesis failed.")))
                            }
                        }
                    })
                    val params = Bundle()
                    val res = engine.synthesizeToFile(request.text, params, outFile, utteranceId)
                    if (res != TextToSpeech.SUCCESS) {
                        engine.shutdown()
                        if (cont.isActive) {
                            cont.resume(Result.failure(IllegalStateException("Failed to enqueue TTS synthesis.")))
                        }
                    }
                }
                cont.invokeOnCancellation {
                    runCatching { tts?.stop(); tts?.shutdown() }
                }
            }
        }

    private fun readAudioDurationMs(file: File): Long {
        if (!file.exists() || file.length() == 0L) return 0L
        return runCatching {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(file.absolutePath)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            retriever.release()
            dur
        }.getOrDefault(0L)
    }
}
