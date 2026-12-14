package com.example.ai

import android.graphics.BitmapFactory
import android.util.Base64
import com.example.core.SecureCredentialVault
import com.example.domain.model.GenerationStatus
import com.example.domain.model.ImageResolutionOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Modular third-party OpenAI-compatible Image generation provider.
 * Uses user-supplied API key stored securely in SecureCredentialVault.
 */
class CustomHttpImageProvider(
    private val vault: SecureCredentialVault,
    private val client: OkHttpClient = defaultHttpClient()
) : ImageGenerationProvider {

    companion object {
        const val SLOT_KEY = "custom_image_api"
        const val DEFAULT_ENDPOINT = "https://api.openai.com/v1/images/generations"

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    override val providerId: String = "custom_http_image"
    override val displayName: String = "Custom HTTP Image API (OpenAI-Compatible)"

    override suspend fun isAvailable(): Boolean =
        !vault.getSecret(SLOT_KEY).isNullOrBlank() || !vault.getEndpointConfig(SLOT_KEY).isNullOrBlank()

    override fun estimateCostUsd(resolution: ImageResolutionOption): Double = 0.0

    override suspend fun generateOrEditImage(request: ImageGenerationRequest): Result<ImageGenerationOutput> =
        withContext(Dispatchers.IO) {
            try {
                val apiKey = vault.getSecret(SLOT_KEY)?.takeIf { it.isNotBlank() }
                val configuredEndpoint = vault.getEndpointConfig(SLOT_KEY).orEmpty().trim()
                if (apiKey == null && configuredEndpoint.isBlank()) {
                    return@withContext Result.failure(
                        IllegalStateException(
                            "Configure a Custom HTTP Image endpoint URL (and optional API key) in Providers & Settings."
                        )
                    )
                }
                val endpoint = configuredEndpoint.ifBlank { DEFAULT_ENDPOINT }
                val sizeStr = when (request.aspectRatio) {
                    com.example.domain.model.AspectRatioOption.RATIO_16_9,
                    com.example.domain.model.AspectRatioOption.RATIO_21_9,
                    com.example.domain.model.AspectRatioOption.RATIO_4_3 -> "1792x1024"
                    com.example.domain.model.AspectRatioOption.RATIO_9_16,
                    com.example.domain.model.AspectRatioOption.RATIO_3_4 -> "1024x1792"
                    com.example.domain.model.AspectRatioOption.RATIO_1_1 -> "1024x1024"
                }

                val payload = JSONObject().apply {
                    put("prompt", request.prompt)
                    put("n", 1)
                    put("size", sizeStr)
                    put("response_format", "b64_json")
                }.toString()

                val reqBuilder = Request.Builder()
                    .url(endpoint)
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                if (apiKey != null) {
                    reqBuilder.addHeader("Authorization", "Bearer $apiKey")
                }

                val (contentType, rawBytes) = executeRawWithRetry(reqBuilder.build())
                val bmp = if (contentType.startsWith("image/", ignoreCase = true)) {
                    BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
                } else {
                    val bodyStr = rawBytes.toString(Charsets.UTF_8)
                    val json = JSONObject(bodyStr)
                    val first = json.optJSONArray("data")?.optJSONObject(0)
                    val b64 = first?.optString("b64_json").orEmpty()
                        .ifBlank { json.optString("b64_json").orEmpty() }
                        .ifBlank { json.optString("image").orEmpty() }
                        .ifBlank { json.optJSONArray("images")?.optString(0).orEmpty() }
                    if (b64.isNotBlank()) {
                        val cleanB64 = b64.substringAfter("base64,", b64)
                        val bytes = Base64.decode(cleanB64, Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    } else {
                        val url = first?.optString("url").orEmpty()
                            .ifBlank { json.optString("url").orEmpty() }
                        if (url.isBlank()) null else {
                            val imgResp = client.newCall(Request.Builder().url(url).build()).execute()
                            imgResp.use { resp ->
                                if (!resp.isSuccessful) null
                                else resp.body?.bytes()?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                            }
                        }
                    }
                }

                if (bmp != null) {
                    Result.success(
                        ImageGenerationOutput(
                            bitmap = bmp,
                            providerId = providerId,
                            resolvedPrompt = request.prompt,
                            estimatedCostUsd = if (apiKey == null) 0.0 else when (request.resolution) {
                                ImageResolutionOption.RES_1K -> 0.04
                                ImageResolutionOption.RES_2K -> 0.08
                                ImageResolutionOption.RES_4K -> 0.12
                            }
                        )
                    )
                } else {
                    Result.failure(IllegalStateException("Provider returned no decodable image."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private suspend fun executeRawWithRetry(request: Request, maxRetries: Int = 2): Pair<String, ByteArray> {
        var attempt = 0
        var lastError: Exception? = null
        while (attempt <= maxRetries) {
            try {
                client.newCall(request).execute().use { response ->
                    val contentType = response.header("Content-Type").orEmpty()
                    val bytes = response.body?.bytes() ?: ByteArray(0)
                    if (response.isSuccessful) return contentType to bytes
                    val preview = bytes.toString(Charsets.UTF_8).take(240)
                    if (response.code == 429 || response.code >= 500) {
                        lastError = IllegalStateException("HTTP ${response.code}: $preview")
                    } else {
                        throw IllegalStateException("HTTP ${response.code}: $preview")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                if (attempt >= maxRetries) throw e
            }
            attempt++
            delay(1500L * attempt)
        }
        throw lastError ?: IllegalStateException("Request failed after retries.")
    }
}

/**
 * Modular external async Video generation provider supporting job submission, status polling,
 * cancellation, retry, and MP4 download via user-configured REST API endpoint + API key.
 */
class ExternalAsyncVideoProvider(
    private val vault: SecureCredentialVault,
    private val outputDir: File,
    private val client: OkHttpClient = CustomHttpImageProvider.defaultHttpClient()
) : VideoGenerationProvider {

    companion object {
        const val SLOT_KEY = "external_video_api"
    }

    private val cancelledJobs = ConcurrentHashMap.newKeySet<String>()

    override val providerId: String = "external_async_video"
    override val displayName: String = "External AI Video API (Async Polling)"

    override suspend fun isAvailable(): Boolean =
        !vault.getSecret(SLOT_KEY).isNullOrBlank() &&
            !vault.getEndpointConfig(SLOT_KEY).isNullOrBlank()

    override fun estimateCostUsd(durationSec: Int): Double = durationSec * 0.08

    override suspend fun cancelJob(jobId: String) {
        cancelledJobs.add(jobId)
    }

    override fun generateVideo(request: VideoGenerationRequest): Flow<VideoJobUpdate> = flow {
        val localJobId = "vidjob_${UUID.randomUUID().toString().take(10)}"
        val cost = estimateCostUsd(request.durationSec)
        emit(
            VideoJobUpdate(
                jobId = localJobId,
                status = GenerationStatus.QUEUED,
                progress = 0.05f,
                message = "Submitting video generation job...",
                estimatedCostUsd = cost
            )
        )

        val apiKey = vault.getSecret(SLOT_KEY)
        val endpoint = vault.getEndpointConfig(SLOT_KEY)
        if (apiKey.isNullOrBlank() || endpoint.isNullOrBlank()) {
            emit(
                VideoJobUpdate(
                    jobId = localJobId,
                    status = GenerationStatus.FAILED,
                    progress = 0f,
                    message = "External Video API not configured.",
                    errorMessage = "Configure endpoint URL & API key in Providers & Settings, or use the Media3 Motion Animatic renderer."
                )
            )
            return@flow
        }

        try {
            val payload = JSONObject().apply {
                put("prompt", request.prompt)
                put("duration", request.durationSec)
                put("aspect_ratio", request.aspectRatio.label.substringBefore(" "))
                put("fps", request.fps)
                put("camera_movement", request.cameraMovement.name)
                put("motion_intensity", request.motionIntensity.toDouble())
                if (!request.startFramePath.isNullOrBlank()) {
                    val f = File(request.startFramePath)
                    if (f.exists() && f.length() < 8 * 1024 * 1024) {
                        put("image_base64", Base64.encodeToString(f.readBytes(), Base64.NO_WRAP))
                    }
                }
            }.toString()

            val createReq = Request.Builder()
                .url(endpoint)
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()

            val createBody = client.newCall(createReq).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Video API rejected job (HTTP ${resp.code}): ${text.take(220)}")
                }
                text
            }

            val createJson = JSONObject(createBody)
            val remoteId = createJson.optString("id", localJobId)
            val statusUrl = createJson.optString("status_url", "${endpoint.trimEnd('/')}/$remoteId")

            var pollAttempts = 0
            while (pollAttempts < 60) {
                if (cancelledJobs.contains(localJobId)) {
                    emit(
                        VideoJobUpdate(
                            jobId = localJobId,
                            status = GenerationStatus.CANCELLED,
                            progress = 0f,
                            message = "Cancelled by user."
                        )
                    )
                    return@flow
                }

                val pollReq = Request.Builder()
                    .url(statusUrl)
                    .addHeader("Authorization", "Bearer $apiKey")
                    .get()
                    .build()

                val pollJson = client.newCall(pollReq).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Polling failed (HTTP ${resp.code})")
                    }
                    JSONObject(text)
                }

                val state = pollJson.optString("status", "processing").lowercase()
                when (state) {
                    "completed", "succeeded", "done" -> {
                        val videoUrl = pollJson.optString("video_url", "")
                            .ifBlank { pollJson.optString("output_url", "") }
                        if (videoUrl.isBlank()) {
                            throw IllegalStateException("Completed job returned no video_url.")
                        }
                        outputDir.mkdirs()
                        val outFile = File(outputDir, "ext_video_${request.frameId}_${System.currentTimeMillis()}.mp4")
                        client.newCall(Request.Builder().url(videoUrl).build()).execute().use { dl ->
                            if (!dl.isSuccessful) throw IllegalStateException("Failed to download video MP4.")
                            outFile.writeBytes(dl.body?.bytes() ?: ByteArray(0))
                        }
                        emit(
                            VideoJobUpdate(
                                jobId = localJobId,
                                status = GenerationStatus.COMPLETED,
                                progress = 1f,
                                message = "External AI video clip ready",
                                outputVideoPath = outFile.absolutePath,
                                estimatedCostUsd = cost
                            )
                        )
                        return@flow
                    }
                    "failed", "error" -> {
                        val err = pollJson.optString("error", "Remote generation failed")
                        emit(
                            VideoJobUpdate(
                                jobId = localJobId,
                                status = GenerationStatus.FAILED,
                                progress = 0f,
                                message = "Failed",
                                errorMessage = err
                            )
                        )
                        return@flow
                    }
                    else -> {
                        val pct = (0.15f + pollAttempts * 0.014f).coerceAtMost(0.95f)
                        emit(
                            VideoJobUpdate(
                                jobId = localJobId,
                                status = GenerationStatus.PROCESSING,
                                progress = pct,
                                message = "Rendering on external provider ($state)...",
                                estimatedCostUsd = cost
                            )
                        )
                    }
                }
                pollAttempts++
                delay(3000L)
            }

            emit(
                VideoJobUpdate(
                    jobId = localJobId,
                    status = GenerationStatus.FAILED,
                    progress = 0f,
                    message = "Timed out",
                    errorMessage = "External video provider timed out after 3 minutes."
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emit(
                VideoJobUpdate(
                    jobId = localJobId,
                    status = GenerationStatus.FAILED,
                    progress = 0f,
                    message = "Error",
                    errorMessage = e.localizedMessage ?: "External video request failed"
                )
            )
        }
    }.flowOn(Dispatchers.IO)
}
