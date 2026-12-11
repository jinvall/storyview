package com.example.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class VisualStyle(val displayName: String, val promptDirective: String) {
    CINEMATIC("Cinematic Film", "35mm anamorphic cinema photography, natural film grain, dramatic lighting"),
    PHOTOREALISTIC("Photorealistic", "Ultra-detailed photorealistic editorial photography, sharp optics, realistic textures"),
    DOCUMENTARY("Documentary", "Handheld documentary film still, natural ambient lighting, authentic candid framing"),
    ILLUSTRATED("Concept Art", "High-end film production concept art illustration, painterly atmosphere, rich lighting"),
    ANIME("Anime Feature", "Theatrical anime feature film cel shading, detailed painted backgrounds, expressive lighting"),
    WATERCOLOR("Watercolor Story", "Luminous hand-painted watercolor cinema storyboard illustration, textured paper"),
    COMIC("Graphic Novel", "Bold graphic novel ink and atmospheric halftone color illustration, dynamic contrast"),
    NOIR("Neo-Noir Monochrome", "High-contrast black and white neo-noir cinematography, venetian blind shadows");

    companion object {
        fun fromName(raw: String?): VisualStyle =
            entries.firstOrNull { it.name == raw } ?: CINEMATIC
    }
}

@Serializable
enum class AspectRatioOption(val label: String, val widthRatio: Int, val heightRatio: Int) {
    RATIO_16_9("16:9 Widescreen", 16, 9),
    RATIO_21_9("2.39:1 Anamorphic", 21, 9),
    RATIO_4_3("4:3 Classic Academy", 4, 3),
    RATIO_1_1("1:1 Square", 1, 1),
    RATIO_9_16("9:16 Vertical", 9, 16),
    RATIO_3_4("3:4 Portrait", 3, 4);

    val ratioFloat: Float get() = widthRatio.toFloat() / heightRatio.toFloat()

    companion object {
        fun fromName(raw: String?): AspectRatioOption =
            entries.firstOrNull { it.name == raw } ?: RATIO_16_9
    }
}

@Serializable
enum class ImageResolutionOption(val label: String) {
    RES_1K("1K (1024px)"),
    RES_2K("2K (2048px)"),
    RES_4K("4K (4096px)");

    companion object {
        fun fromName(raw: String?): ImageResolutionOption =
            entries.firstOrNull { it.name == raw } ?: RES_1K
    }
}

@Serializable
enum class CameraAngle(val label: String) {
    EYE_LEVEL("Eye Level"),
    LOW_ANGLE("Low Angle"),
    HIGH_ANGLE("High Angle"),
    DUTCH_TILT("Dutch Angle"),
    BIRDS_EYE("Bird's Eye"),
    OVER_THE_SHOULDER("Over-the-Shoulder"),
    POV("Point of View");

    companion object {
        fun fromName(raw: String?): CameraAngle =
            entries.firstOrNull { it.name == raw } ?: EYE_LEVEL
    }
}

@Serializable
enum class CameraMovement(val label: String) {
    STATIC("Static Locked"),
    PAN_LEFT("Pan Left"),
    PAN_RIGHT("Pan Right"),
    TILT_UP("Tilt Up"),
    TILT_DOWN("Tilt Down"),
    DOLLY_IN("Dolly In"),
    DOLLY_OUT("Dolly Out"),
    TRACKING("Tracking Shot"),
    CRANE_UP("Crane / Jib"),
    HANDHELD("Handheld");

    companion object {
        fun fromName(raw: String?): CameraMovement =
            entries.firstOrNull { it.name == raw } ?: STATIC
    }
}

@Serializable
enum class ShotType(val label: String) {
    ESTABLISHING("Establishing Shot"),
    EXTREME_WIDE("Extreme Wide"),
    WIDE("Wide Shot"),
    MEDIUM_WIDE("Medium Wide"),
    MEDIUM("Medium Shot"),
    MEDIUM_CLOSE("Medium Close-Up"),
    CLOSE_UP("Close-Up"),
    EXTREME_CLOSE_UP("Extreme Close-Up"),
    INSERT("Insert / Detail");

    companion object {
        fun fromName(raw: String?): ShotType =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

@Serializable
enum class GenerationStatus(val label: String) {
    IDLE("Ready"),
    QUEUED("Queued"),
    PROCESSING("Generating"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Cancelled");

    companion object {
        fun fromName(raw: String?): GenerationStatus =
            entries.firstOrNull { it.name == raw } ?: IDLE
    }
}

@Serializable
enum class TransitionType(val label: String) {
    CUT("Hard Cut"),
    CROSSFADE("Cross Dissolve"),
    FADE_BLACK("Fade to Black"),
    DIP_WHITE("Dip to White");

    companion object {
        fun fromName(raw: String?): TransitionType =
            entries.firstOrNull { it.name == raw } ?: CUT
    }
}

@Serializable
enum class MediaAssetType {
    PHOTO, VIDEO, AUDIO, REFERENCE
}

@Serializable
enum class AudioCueType(val label: String) {
    NARRATION("Narration"),
    DIALOGUE("Dialogue"),
    AMBIENT("Ambient Sound"),
    SFX("Sound Effect"),
    MUSIC("Score / Music")
}

@Serializable
enum class ExportFormat(val label: String, val extension: String) {
    PDF_STORYBOARD("Storyboard PDF", "pdf"),
    INDIVIDUAL_IMAGE("Single Frame PNG", "png"),
    IMAGE_SEQUENCE("Image Sequence ZIP", "zip"),
    VIDEO_CLIP("Scene Video Clip MP4", "mp4"),
    COMPILED_MP4("Compiled Sequence MP4", "mp4"),
    PROJECT_ARCHIVE("StoryForge Archive", "zip")
}

@Serializable
data class WardrobeChange(
    val sceneNumber: Int,
    val description: String
)

@Serializable
data class StoryAnalysis(
    val timelineChronology: String = "",
    val majorPlotEvents: List<String> = emptyList(),
    val visualContinuityNotes: String = "",
    val creativeDirectorNotes: String = "",
    val transitionsSummary: String = "",
    val keyProps: List<String> = emptyList(),
    val analyzedAtMillis: Long = 0L
)

@Serializable
data class StoryProject(
    val id: String,
    val userId: String,
    val title: String,
    val synopsis: String = "",
    val rawStoryText: String = "",
    val creativeDirection: String = "",
    val targetDurationSec: Int = 90,
    val genre: String = "Drama",
    val audience: String = "General Adult",
    val visualStyle: VisualStyle = VisualStyle.CINEMATIC,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_16_9,
    val frameGranularity: Int = 3,
    val analysis: StoryAnalysis? = null,
    val cloudSyncEnabled: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val cloudSyncedAtMillis: Long? = null
)

@Serializable
data class CharacterProfile(
    val id: String,
    val projectId: String,
    val name: String,
    val role: String = "Supporting",
    val physicalAppearance: String = "",
    val ageRange: String = "",
    val hair: String = "",
    val facialFeatures: String = "",
    val clothing: String = "",
    val accessories: String = "",
    val distinguishingCharacteristics: String = "",
    val personality: String = "",
    val voiceCharacteristics: String = "",
    val relationships: String = "",
    val wardrobeTimeline: List<WardrobeChange> = emptyList(),
    val canonicalReferencePath: String? = null,
    val referenceImagePaths: List<String> = emptyList(),
    val approved: Boolean = false
)

@Serializable
data class LocationProfile(
    val id: String,
    val projectId: String,
    val name: String,
    val architecture: String = "",
    val interiorDesign: String = "",
    val geography: String = "",
    val weather: String = "",
    val lighting: String = "",
    val timeOfDay: String = "Day",
    val environmentalObjects: String = "",
    val spatialRelationships: String = "",
    val recurringDetails: String = "",
    val referenceImagePath: String? = null,
    val approved: Boolean = false
)

@Serializable
data class StoryScene(
    val id: String,
    val projectId: String,
    val orderIndex: Int,
    val sceneNumber: Int,
    val title: String,
    val summary: String = "",
    val locationId: String? = null,
    val locationName: String = "",
    val timeOfDay: String = "Day",
    val charactersPresent: List<String> = emptyList(),
    val emotionalTone: String = "",
    val transitionToNext: String = "Cut",
    val soundAndAmbientNotes: String = "",
    val durationEstimateSec: Int = 12
)

@Serializable
data class StoryboardFrame(
    val id: String,
    val projectId: String,
    val sceneId: String,
    val frameNumber: Int,
    val orderIndex: Int,
    val shotTitle: String,
    val shotDescription: String,
    val actionDescription: String = "",
    val dialogueOrNarration: String = "",
    val cameraAngle: CameraAngle = CameraAngle.EYE_LEVEL,
    val cameraMovement: CameraMovement = CameraMovement.STATIC,
    val shotType: ShotType = ShotType.MEDIUM,
    val lighting: String = "",
    val composition: String = "",
    val environmentDetails: String = "",
    val soundCue: String = "",
    val durationSec: Int = 4,
    val imagePrompt: String = "",
    val videoPrompt: String = "",
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_16_9,
    val visualStyle: VisualStyle = VisualStyle.CINEMATIC,
    val approvedImagePath: String? = null,
    val candidateImagePaths: List<String> = emptyList(),
    val imageApproved: Boolean = false,
    val videoClipPath: String? = null,
    val audioPath: String? = null,
    val imageStatus: GenerationStatus = GenerationStatus.IDLE,
    val videoStatus: GenerationStatus = GenerationStatus.IDLE,
    val characterIds: List<String> = emptyList(),
    val locationId: String? = null,
    val lastError: String? = null
)

@Serializable
data class MediaAsset(
    val id: String,
    val projectId: String,
    val frameId: String? = null,
    val characterId: String? = null,
    val locationId: String? = null,
    val assetType: MediaAssetType,
    val filePath: String,
    val thumbnailPath: String? = null,
    val promptUsed: String = "",
    val providerId: String = "",
    val style: String = "",
    val aspectRatio: String = "",
    val resolution: String = "",
    val durationSec: Int = 0,
    val approved: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
data class TimelineClip(
    val id: String,
    val projectId: String,
    val frameId: String,
    val sceneId: String,
    val orderIndex: Int,
    val title: String,
    val mediaPath: String,
    val isVideoClip: Boolean = false,
    val durationMs: Long = 4000L,
    val transitionType: TransitionType = TransitionType.CROSSFADE,
    val captionText: String = "",
    val narrationPath: String? = null,
    val volume: Float = 1.0f
)

@Serializable
data class AudioCue(
    val id: String,
    val projectId: String,
    val sceneId: String? = null,
    val frameId: String? = null,
    val cueType: AudioCueType = AudioCueType.NARRATION,
    val title: String,
    val scriptText: String = "",
    val voiceId: String = "default",
    val audioFilePath: String? = null,
    val startTimeMs: Long = 0L,
    val durationMs: Long = 4000L,
    val volume: Float = 1.0f
)

@Serializable
data class GenerationJob(
    val id: String,
    val projectId: String,
    val targetId: String,
    val targetLabel: String,
    val jobType: String,
    val providerId: String,
    val status: GenerationStatus,
    val progress: Float = 0f,
    val estimatedCostUsd: Double = 0.0,
    val errorMessage: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Serializable
data class ExportRecord(
    val id: String,
    val projectId: String,
    val format: ExportFormat,
    val fileName: String,
    val filePath: String,
    val fileSizeBytes: Long,
    val statusMessage: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
data class ProjectBundle(
    val project: StoryProject,
    val characters: List<CharacterProfile> = emptyList(),
    val locations: List<LocationProfile> = emptyList(),
    val scenes: List<StoryScene> = emptyList(),
    val frames: List<StoryboardFrame> = emptyList(),
    val mediaAssets: List<MediaAsset> = emptyList(),
    val timelineClips: List<TimelineClip> = emptyList(),
    val audioCues: List<AudioCue> = emptyList(),
    val exportHistory: List<ExportRecord> = emptyList()
)
