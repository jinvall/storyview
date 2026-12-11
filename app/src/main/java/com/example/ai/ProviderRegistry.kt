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
            listOf(CustomHttpImageProvider.SLOT_KEY, ExternalAsyncVideoProvider.SLOT_KEY)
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
                    capabilitySummary = "Structured story analysis, scene breakdown, continuity audit (App Check)"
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
                    capabilitySummary = "Fast storyboard photography with character & location reference conditioning (Blaze plan)"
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
                    capabilitySummary = "Studio-grade high-fidelity hero frames & typography rendering (Blaze plan)"
                ),
                ProviderCapability(
                    id = CustomHttpImageProvider.SLOT_KEY.let { "custom_http_image" },
                    displayName = "Custom HTTP Image API",
                    category = ProviderCategory.IMAGE_GENERATION,
                    isBuiltIn = false,
                    requiresApiKey = true,
                    isConfigured = customImgReady,
                    supportsResolutions = listOf(ImageResolutionOption.RES_1K),
                    estimatedCostPerUnitUsd = 0.04,
                    capabilitySummary = if (customImgReady) "Configured via Keystore" else "Requires API key in Settings"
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
