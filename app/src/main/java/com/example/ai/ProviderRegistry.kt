package com.example.ai

import com.example.core.SecureCredentialVault
import com.example.domain.model.ImageResolutionOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ProviderRegistry(
    val narrativeProvider: NarrativeAnalysisProvider,
    val storyboardProvider: StoryboardGenerationProvider,
    val creativeDirector: CreativeDirectorProvider,
    val imageProviders: List<ImageGenerationProvider>,
    val videoProviders: List<VideoGenerationProvider>,
    val audioProviders: List<AudioNarrationProvider>,
    private val vault: SecureCredentialVault
) {

    fun observeCapabilities(): Flow<List<ProviderCapability>> =
        vault.observeConfiguredSlots(
            slots = listOf(CustomHttpImageProvider.SLOT_KEY, ExternalAsyncVideoProvider.SLOT_KEY),
            allowEndpointOnlySlots = setOf(CustomHttpImageProvider.SLOT_KEY)
        ).map { slotMap ->
            val customImgReady = slotMap[CustomHttpImageProvider.SLOT_KEY] == true
            val extVidReady = slotMap[ExternalAsyncVideoProvider.SLOT_KEY] == true

            listOf(
                ProviderCapability(
                    id = narrativeProvider.providerId,
                    displayName = narrativeProvider.displayName,
                    category = ProviderCategory.NARRATIVE_AND_STORYBOARD,
                    isBuiltIn = true,
                    requiresApiKey = false,
                    isConfigured = true,
                    capabilitySummary = "100% Free (Spark tier): story expansion, scene breakdown & continuity audit (App Check)"
                ),
                ProviderCapability(
                    id = LocalPreVizSlateProvider.PROVIDER_ID,
                    displayName = "On-Device Pre-Viz Slate (100% Free)",
                    category = ProviderCategory.IMAGE_GENERATION,
                    isBuiltIn = true,
                    requiresApiKey = false,
                    isConfigured = true,
                    supportsReferenceConditioning = true,
                    supportsResolutions = ImageResolutionOption.entries,
                    estimatedCostPerUnitUsd = 0.0,
                    capabilitySummary = "100% Free on-device Pre-Viz storyboard slates, turnaround cards & set plates (no billing required)"
                ),
                ProviderCapability(
                    id = "firebase_gemini_nano_banana",
                    displayName = "Gemini Nano Banana 2.1",
                    category = ProviderCategory.IMAGE_GENERATION,
                    isBuiltIn = true,
                    requiresApiKey = false,
                    isConfigured = true,
                    supportsReferenceConditioning = true,
                    supportsResolutions = ImageResolutionOption.entries,
                    estimatedCostPerUnitUsd = 0.03,
                    capabilitySummary = "Paid Cloud (Requires Firebase Blaze plan): fast photorealistic storyboard generation"
                ),
                ProviderCapability(
                    id = "firebase_gemini_pro_image",
                    displayName = "Gemini 3 Pro Image",
                    category = ProviderCategory.IMAGE_GENERATION,
                    isBuiltIn = true,
                    requiresApiKey = false,
                    isConfigured = true,
                    supportsReferenceConditioning = true,
                    supportsResolutions = ImageResolutionOption.entries,
                    estimatedCostPerUnitUsd = 0.08,
                    capabilitySummary = "Paid Cloud (Requires Firebase Blaze plan): high-fidelity hero frames & typography"
                ),
                ProviderCapability(
                    id = "custom_http_image",
                    displayName = "Custom HTTP Image API",
                    category = ProviderCategory.IMAGE_GENERATION,
                    isBuiltIn = false,
                    requiresApiKey = false,
                    isConfigured = customImgReady,
                    supportsResolutions = listOf(ImageResolutionOption.RES_1K),
                    estimatedCostPerUnitUsd = 0.0,
                    capabilitySummary = if (customImgReady) {
                        "Configured custom HTTP endpoint (works with free/local or BYO servers)"
                    } else {
                        "Add free/local or BYO endpoint URL (and optional key) in Settings"
                    }
                ),
                ProviderCapability(
                    id = "media3_animatic_local",
                    displayName = "Media3 Motion Animatic (Local)",
                    category = ProviderCategory.VIDEO_GENERATION,
                    isBuiltIn = true,
                    requiresApiKey = false,
                    isConfigured = true,
                    supportsImageToVideo = true,
                    estimatedCostPerUnitUsd = 0.0,
                    capabilitySummary = "Renders H.264 MP4 camera motion shots from approved frame photos on-device"
                ),
                ProviderCapability(
                    id = "external_async_video",
                    displayName = "External AI Video API",
                    category = ProviderCategory.VIDEO_GENERATION,
                    isBuiltIn = false,
                    requiresApiKey = true,
                    isConfigured = extVidReady,
                    supportsImageToVideo = true,
                    estimatedCostPerUnitUsd = 0.32,
                    capabilitySummary = if (extVidReady) "Configured for async Text/Image-to-Video" else "Requires endpoint URL + API key in Settings"
                ),
                ProviderCapability(
                    id = "android_tts_local",
                    displayName = "On-Device Studio Narration (TTS)",
                    category = ProviderCategory.AUDIO_AND_TTS,
                    isBuiltIn = true,
                    requiresApiKey = false,
                    isConfigured = true,
                    estimatedCostPerUnitUsd = 0.0,
                    capabilitySummary = "Synthesizes synchronized WAV narration & dialogue tracks locally"
                )
            )
        }

    fun getImageProvider(providerId: String): ImageGenerationProvider =
        imageProviders.firstOrNull { it.providerId == providerId } ?: imageProviders.first()

    fun getVideoProvider(providerId: String): VideoGenerationProvider =
        videoProviders.firstOrNull { it.providerId == providerId } ?: videoProviders.first()

    fun getAudioProvider(providerId: String): AudioNarrationProvider =
        audioProviders.firstOrNull { it.providerId == providerId } ?: audioProviders.first()
}
