package com.example.ai

import android.graphics.Bitmap
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.CameraAngle
import com.example.domain.model.CameraMovement
import com.example.domain.model.CharacterProfile
import com.example.domain.model.GenerationStatus
import com.example.domain.model.ImageResolutionOption
import com.example.domain.model.LocationProfile
import com.example.domain.model.ShotType
import com.example.domain.model.StoryAnalysis
import com.example.domain.model.StoryProject
import com.example.domain.model.StoryScene
import com.example.domain.model.StoryboardFrame
import com.example.domain.model.VisualStyle
import kotlinx.coroutines.flow.Flow

data class ProviderCapability(
    val id: String,
    val displayName: String,
    val category: ProviderCategory,
    val isBuiltIn: Boolean,
    val requiresApiKey: Boolean,
    val isConfigured: Boolean,
    val supportsReferenceConditioning: Boolean = false,
    val supportsImageToVideo: Boolean = false,
    val supportsResolutions: List<ImageResolutionOption> = listOf(ImageResolutionOption.RES_1K),
    val estimatedCostPerUnitUsd: Double = 0.0,
    val capabilitySummary: String
)

enum class ProviderCategory {
    NARRATIVE_AND_STORYBOARD,
    IMAGE_GENERATION,
    VIDEO_GENERATION,
    AUDIO_AND_TTS
}

data class NarrativeExtractionResult(
    val titleSuggestion: String,
    val synopsis: String,
    val analysis: StoryAnalysis,
    val characters: List<CharacterProfile>,
    val locations: List<LocationProfile>
)

data class StoryboardGenerationResult(
    val scenes: List<StoryScene>,
    val frames: List<StoryboardFrame>
)

data class DirectorSuggestion(
    val category: String,
    val title: String,
    val description: String,
    val targetSceneNumber: Int? = null,
    val suggestedCameraAngle: CameraAngle? = null,
    val suggestedShotType: ShotType? = null
)

data class ImageGenerationRequest(
    val frameId: String,
    val prompt: String,
    val style: VisualStyle,
    val aspectRatio: AspectRatioOption,
    val resolution: ImageResolutionOption = ImageResolutionOption.RES_1K,
    val referenceBitmaps: List<Bitmap> = emptyList(),
    val referenceNotes: String = "",
    val baseImageForEdit: Bitmap? = null
)

data class ImageGenerationOutput(
    val bitmap: Bitmap,
    val providerId: String,
    val resolvedPrompt: String,
    val estimatedCostUsd: Double
)

data class VideoGenerationRequest(
    val frameId: String,
    val prompt: String,
    val style: VisualStyle,
    val aspectRatio: AspectRatioOption,
    val durationSec: Int = 4,
    val fps: Int = 24,
    val cameraMovement: CameraMovement = CameraMovement.DOLLY_IN,
    val motionIntensity: Float = 0.5f,
    val characterMotion: String = "",
    val environmentMotion: String = "",
    val includeAudio: Boolean = false,
    val startFramePath: String? = null,
    val endFramePath: String? = null
)

data class VideoJobUpdate(
    val jobId: String,
    val status: GenerationStatus,
    val progress: Float,
    val message: String,
    val outputVideoPath: String? = null,
    val estimatedCostUsd: Double = 0.0,
    val errorMessage: String? = null
)

data class AudioSynthesisRequest(
    val id: String,
    val text: String,
    val voiceId: String = "default",
    val pitch: Float = 1.0f,
    val speechRate: Float = 1.0f
)

data class AudioSynthesisOutput(
    val filePath: String,
    val durationMs: Long,
    val providerId: String
)

interface NarrativeAnalysisProvider {
    val providerId: String
    val displayName: String

    suspend fun expandConceptToStory(
        concept: String,
        genre: String,
        audience: String,
        targetDurationSec: Int,
        creativeDirection: String
    ): Result<String>

    suspend fun analyzeStory(project: StoryProject): Result<NarrativeExtractionResult>
}

interface StoryboardGenerationProvider {
    val providerId: String
    val displayName: String

    suspend fun generateStoryboard(
        project: StoryProject,
        extraction: NarrativeExtractionResult
    ): Result<StoryboardGenerationResult>
}

interface CreativeDirectorProvider {
    suspend fun auditContinuityAndDirect(
        project: StoryProject,
        characters: List<CharacterProfile>,
        locations: List<LocationProfile>,
        scenes: List<StoryScene>,
        frames: List<StoryboardFrame>
    ): Result<List<DirectorSuggestion>>

    suspend fun refineFramePrompts(
        project: StoryProject,
        frame: StoryboardFrame,
        characters: List<CharacterProfile>,
        location: LocationProfile?
    ): Result<Pair<String, String>>
}

interface ImageGenerationProvider {
    val providerId: String
    val displayName: String

    suspend fun isAvailable(): Boolean
    fun estimateCostUsd(resolution: ImageResolutionOption): Double
    suspend fun generateOrEditImage(request: ImageGenerationRequest): Result<ImageGenerationOutput>
}

interface VideoGenerationProvider {
    val providerId: String
    val displayName: String

    suspend fun isAvailable(): Boolean
    fun estimateCostUsd(durationSec: Int): Double
    fun generateVideo(request: VideoGenerationRequest): Flow<VideoJobUpdate>
    suspend fun cancelJob(jobId: String)
}

interface AudioNarrationProvider {
    val providerId: String
    val displayName: String

    suspend fun isAvailable(): Boolean
    suspend fun synthesizeSpeech(request: AudioSynthesisRequest): Result<AudioSynthesisOutput>
}
