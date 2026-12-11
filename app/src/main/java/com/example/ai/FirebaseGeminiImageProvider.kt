package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.ImageResolutionOption
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

private const val TAG = "GeminiImageProvider"
private const val IMAGE_TIMEOUT_MS = 60_000L

class FirebaseGeminiImageProvider(
    private val modelName: String = "gemini-nano-banana-2.1",
    override val providerId: String = "firebase_gemini_nano_banana",
    override val displayName: String = "Gemini Nano Banana 2.1 (Firebase AI Logic)"
) : ImageGenerationProvider {

    override suspend fun isAvailable(): Boolean = true

    override fun estimateCostUsd(resolution: ImageResolutionOption): Double = when (resolution) {
        ImageResolutionOption.RES_1K -> if (modelName == "gemini-3-pro-image") 0.08 else 0.03
        ImageResolutionOption.RES_2K -> 0.08
        ImageResolutionOption.RES_4K -> 0.14
    }

    private fun buildModel(aspectRatio: AspectRatioOption, resolution: ImageResolutionOption): GenerativeModel {
        val sdkAspect = when (aspectRatio) {
            AspectRatioOption.RATIO_16_9, AspectRatioOption.RATIO_21_9 -> AspectRatio.LANDSCAPE_16x9
            AspectRatioOption.RATIO_4_3 -> AspectRatio.LANDSCAPE_4x3
            AspectRatioOption.RATIO_1_1 -> AspectRatio.SQUARE_1x1
            AspectRatioOption.RATIO_9_16 -> AspectRatio.PORTRAIT_9x16
            AspectRatioOption.RATIO_3_4 -> AspectRatio.PORTRAIT_3x4
        }
        val sdkSize = when (resolution) {
            ImageResolutionOption.RES_1K -> ImageSize.SIZE_1K
            ImageResolutionOption.RES_2K -> ImageSize.SIZE_2K
            ImageResolutionOption.RES_4K -> ImageSize.SIZE_4K
        }
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(sdkAspect)
                .setImageSize(sdkSize)
                .build()
        }
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = config
        )
    }

    override suspend fun generateOrEditImage(request: ImageGenerationRequest): Result<ImageGenerationOutput> {
        return try {
            val model = buildModel(request.aspectRatio, request.resolution)
            val fullPrompt = buildString {
                append(request.prompt)
                if (request.referenceNotes.isNotBlank()) {
                    append(". Reference continuity instructions: ")
                    append(request.referenceNotes)
                }
            }

            val bitmap = withTimeout(IMAGE_TIMEOUT_MS) {
                val response = if (request.baseImageForEdit != null || request.referenceBitmaps.isNotEmpty()) {
                    model.generateContent(
                        content {
                            request.baseImageForEdit?.let { base ->
                                image(scaleDownForPayload(base, 1024))
                                text("Use this base composition and revise according to instructions.")
                            }
                            request.referenceBitmaps.take(3).forEachIndexed { index, refBmp ->
                                image(scaleDownForPayload(refBmp, 768))
                                text("Visual consistency reference #${index + 1}: preserve character appearance, wardrobe, and environment details shown here.")
                            }
                            text(fullPrompt)
                        }
                    )
                } else {
                    model.generateContent(fullPrompt)
                }

                response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()
                    ?.image
            }

            if (bitmap != null) {
                Result.success(
                    ImageGenerationOutput(
                        bitmap = bitmap,
                        providerId = providerId,
                        resolvedPrompt = fullPrompt,
                        estimatedCostUsd = estimateCostUsd(request.resolution)
                    )
                )
            } else {
                Result.failure(IllegalStateException("Image model returned no image output."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Image generation timed out after 60s", e)
            Result.failure(IllegalStateException("Image generation timed out after 60 seconds. Please retry."))
        } catch (e: QuotaExceededException) {
            Log.e(TAG, "Image generation quota exceeded", e)
            Result.failure(IllegalStateException("Image generation quota exceeded or Blaze plan required on Firebase."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Image generation failed", e)
            Result.failure(e)
        }
    }

    private fun scaleDownForPayload(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxEdge && h <= maxEdge) return bitmap
        val scale = maxEdge.toFloat() / maxOf(w, h).toFloat()
        return Bitmap.createScaledBitmap(
            bitmap,
            (w * scale).toInt().coerceAtLeast(1),
            (h * scale).toInt().coerceAtLeast(1),
            true
        )
    }
}
