package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.AudioCue
import com.example.domain.model.AudioCueType
import com.example.domain.model.CameraAngle
import com.example.domain.model.CameraMovement
import com.example.domain.model.CharacterProfile
import com.example.domain.model.ExportFormat
import com.example.domain.model.ExportRecord
import com.example.domain.model.GenerationJob
import com.example.domain.model.GenerationStatus
import com.example.domain.model.LocationProfile
import com.example.domain.model.MediaAsset
import com.example.domain.model.MediaAssetType
import com.example.domain.model.ShotType
import com.example.domain.model.StoryAnalysis
import com.example.domain.model.StoryProject
import com.example.domain.model.StoryScene
import com.example.domain.model.StoryboardFrame
import com.example.domain.model.TimelineClip
import com.example.domain.model.TransitionType
import com.example.domain.model.VisualStyle
import com.example.domain.model.WardrobeChange
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val roomJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

@Entity(tableName = "projects", indices = [Index("userId"), Index("updatedAtMillis")])
data class ProjectEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val title: String,
    val synopsis: String,
    val rawStoryText: String,
    val creativeDirection: String,
    val targetDurationSec: Int,
    val genre: String,
    val audience: String,
    val visualStyle: String,
    val aspectRatio: String,
    val frameGranularity: Int,
    val analysisJson: String?,
    val cloudSyncEnabled: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val cloudSyncedAtMillis: Long?
)

@Entity(
    tableName = "characters",
    foreignKeys = [ForeignKey(
        entity = ProjectEntity::class,
        parentColumns = ["id"],
        childColumns = ["projectId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("projectId")]
)
data class CharacterEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val name: String,
    val role: String,
    val physicalAppearance: String,
    val ageRange: String,
    val hair: String,
    val facialFeatures: String,
    val clothing: String,
    val accessories: String,
    val distinguishingCharacteristics: String,
    val personality: String,
    val voiceCharacteristics: String,
    val relationships: String,
    val wardrobeTimelineJson: String,
    val canonicalReferencePath: String?,
    val referenceImagePathsJson: String,
    val approved: Boolean
)

@Entity(
    tableName = "locations",
    foreignKeys = [ForeignKey(
        entity = ProjectEntity::class,
        parentColumns = ["id"],
        childColumns = ["projectId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("projectId")]
)
data class LocationEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val name: String,
    val architecture: String,
    val interiorDesign: String,
    val geography: String,
    val weather: String,
    val lighting: String,
    val timeOfDay: String,
    val environmentalObjects: String,
    val spatialRelationships: String,
    val recurringDetails: String,
    val referenceImagePath: String?,
    val approved: Boolean
)

@Entity(
    tableName = "scenes",
    foreignKeys = [ForeignKey(
        entity = ProjectEntity::class,
        parentColumns = ["id"],
        childColumns = ["projectId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("projectId"), Index("orderIndex")]
)
data class SceneEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val orderIndex: Int,
    val sceneNumber: Int,
    val title: String,
    val summary: String,
    val locationId: String?,
    val locationName: String,
    val timeOfDay: String,
    val charactersPresentJson: String,
    val emotionalTone: String,
    val transitionToNext: String,
    val soundAndAmbientNotes: String,
    val durationEstimateSec: Int
)

@Entity(
    tableName = "frames",
    foreignKeys = [ForeignKey(
        entity = ProjectEntity::class,
        parentColumns = ["id"],
        childColumns = ["projectId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("projectId"), Index("sceneId"), Index("orderIndex")]
)
data class FrameEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val sceneId: String,
    val frameNumber: Int,
    val orderIndex: Int,
    val shotTitle: String,
    val shotDescription: String,
    val actionDescription: String,
    val dialogueOrNarration: String,
    val cameraAngle: String,
    val cameraMovement: String,
    val shotType: String,
    val lighting: String,
    val composition: String,
    val environmentDetails: String,
    val soundCue: String,
    val durationSec: Int,
    val imagePrompt: String,
    val videoPrompt: String,
    val aspectRatio: String,
    val visualStyle: String,
    val approvedImagePath: String?,
    val candidateImagePathsJson: String,
    val imageApproved: Boolean,
    val videoClipPath: String?,
    val audioPath: String?,
    val imageStatus: String,
    val videoStatus: String,
    val characterIdsJson: String,
    val locationId: String?,
    val lastError: String?
)

@Entity(
    tableName = "media_assets",
    foreignKeys = [ForeignKey(
        entity = ProjectEntity::class,
        parentColumns = ["id"],
        childColumns = ["projectId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("projectId"), Index("frameId"), Index("createdAtMillis")]
)
data class MediaAssetEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val frameId: String?,
    val characterId: String?,
    val locationId: String?,
    val assetType: String,
    val filePath: String,
    val thumbnailPath: String?,
    val promptUsed: String,
    val providerId: String,
    val style: String,
    val aspectRatio: String,
    val resolution: String,
    val durationSec: Int,
    val approved: Boolean,
    val createdAtMillis: Long
)

@Entity(
    tableName = "timeline_clips",
    foreignKeys = [ForeignKey(
        entity = ProjectEntity::class,
        parentColumns = ["id"],
        childColumns = ["projectId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("projectId"), Index("orderIndex")]
)
data class TimelineClipEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val frameId: String,
    val sceneId: String,
    val orderIndex: Int,
    val title: String,
    val mediaPath: String,
    val isVideoClip: Boolean,
    val durationMs: Long,
    val transitionType: String,
    val captionText: String,
    val narrationPath: String?,
    val volume: Float
)

@Entity(
    tableName = "audio_cues",
    foreignKeys = [ForeignKey(
        entity = ProjectEntity::class,
        parentColumns = ["id"],
        childColumns = ["projectId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("projectId")]
)
data class AudioCueEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val sceneId: String?,
    val frameId: String?,
    val cueType: String,
    val title: String,
    val scriptText: String,
    val voiceId: String,
    val audioFilePath: String?,
    val startTimeMs: Long,
    val durationMs: Long,
    val volume: Float
)

@Entity(tableName = "generation_jobs", indices = [Index("projectId"), Index("createdAtMillis")])
data class GenerationJobEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val targetId: String,
    val targetLabel: String,
    val jobType: String,
    val providerId: String,
    val status: String,
    val progress: Float,
    val estimatedCostUsd: Double,
    val errorMessage: String?,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(
    tableName = "export_records",
    foreignKeys = [ForeignKey(
        entity = ProjectEntity::class,
        parentColumns = ["id"],
        childColumns = ["projectId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("projectId"), Index("createdAtMillis")]
)
data class ExportRecordEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val format: String,
    val fileName: String,
    val filePath: String,
    val fileSizeBytes: Long,
    val statusMessage: String,
    val createdAtMillis: Long
)

fun ProjectEntity.toDomain(): StoryProject = StoryProject(
    id = id,
    userId = userId,
    title = title,
    synopsis = synopsis,
    rawStoryText = rawStoryText,
    creativeDirection = creativeDirection,
    targetDurationSec = targetDurationSec,
    genre = genre,
    audience = audience,
    visualStyle = VisualStyle.fromName(visualStyle),
    aspectRatio = AspectRatioOption.fromName(aspectRatio),
    frameGranularity = frameGranularity,
    analysis = analysisJson?.let { runCatching { roomJson.decodeFromString<StoryAnalysis>(it) }.getOrNull() },
    cloudSyncEnabled = cloudSyncEnabled,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    cloudSyncedAtMillis = cloudSyncedAtMillis
)

fun StoryProject.toEntity(): ProjectEntity = ProjectEntity(
    id = id,
    userId = userId,
    title = title,
    synopsis = synopsis,
    rawStoryText = rawStoryText,
    creativeDirection = creativeDirection,
    targetDurationSec = targetDurationSec,
    genre = genre,
    audience = audience,
    visualStyle = visualStyle.name,
    aspectRatio = aspectRatio.name,
    frameGranularity = frameGranularity,
    analysisJson = analysis?.let { roomJson.encodeToString(it) },
    cloudSyncEnabled = cloudSyncEnabled,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    cloudSyncedAtMillis = cloudSyncedAtMillis
)

fun CharacterEntity.toDomain(): CharacterProfile = CharacterProfile(
    id = id,
    projectId = projectId,
    name = name,
    role = role,
    physicalAppearance = physicalAppearance,
    ageRange = ageRange,
    hair = hair,
    facialFeatures = facialFeatures,
    clothing = clothing,
    accessories = accessories,
    distinguishingCharacteristics = distinguishingCharacteristics,
    personality = personality,
    voiceCharacteristics = voiceCharacteristics,
    relationships = relationships,
    wardrobeTimeline = runCatching { roomJson.decodeFromString<List<WardrobeChange>>(wardrobeTimelineJson) }.getOrDefault(emptyList()),
    canonicalReferencePath = canonicalReferencePath,
    referenceImagePaths = runCatching { roomJson.decodeFromString<List<String>>(referenceImagePathsJson) }.getOrDefault(emptyList()),
    approved = approved
)

fun CharacterProfile.toEntity(): CharacterEntity = CharacterEntity(
    id = id,
    projectId = projectId,
    name = name,
    role = role,
    physicalAppearance = physicalAppearance,
    ageRange = ageRange,
    hair = hair,
    facialFeatures = facialFeatures,
    clothing = clothing,
    accessories = accessories,
    distinguishingCharacteristics = distinguishingCharacteristics,
    personality = personality,
    voiceCharacteristics = voiceCharacteristics,
    relationships = relationships,
    wardrobeTimelineJson = roomJson.encodeToString(wardrobeTimeline),
    canonicalReferencePath = canonicalReferencePath,
    referenceImagePathsJson = roomJson.encodeToString(referenceImagePaths),
    approved = approved
)

fun LocationEntity.toDomain(): LocationProfile = LocationProfile(
    id = id,
    projectId = projectId,
    name = name,
    architecture = architecture,
    interiorDesign = interiorDesign,
    geography = geography,
    weather = weather,
    lighting = lighting,
    timeOfDay = timeOfDay,
    environmentalObjects = environmentalObjects,
    spatialRelationships = spatialRelationships,
    recurringDetails = recurringDetails,
    referenceImagePath = referenceImagePath,
    approved = approved
)

fun LocationProfile.toEntity(): LocationEntity = LocationEntity(
    id = id,
    projectId = projectId,
    name = name,
    architecture = architecture,
    interiorDesign = interiorDesign,
    geography = geography,
    weather = weather,
    lighting = lighting,
    timeOfDay = timeOfDay,
    environmentalObjects = environmentalObjects,
    spatialRelationships = spatialRelationships,
    recurringDetails = recurringDetails,
    referenceImagePath = referenceImagePath,
    approved = approved
)

fun SceneEntity.toDomain(): StoryScene = StoryScene(
    id = id,
    projectId = projectId,
    orderIndex = orderIndex,
    sceneNumber = sceneNumber,
    title = title,
    summary = summary,
    locationId = locationId,
    locationName = locationName,
    timeOfDay = timeOfDay,
    charactersPresent = runCatching { roomJson.decodeFromString<List<String>>(charactersPresentJson) }.getOrDefault(emptyList()),
    emotionalTone = emotionalTone,
    transitionToNext = transitionToNext,
    soundAndAmbientNotes = soundAndAmbientNotes,
    durationEstimateSec = durationEstimateSec
)

fun StoryScene.toEntity(): SceneEntity = SceneEntity(
    id = id,
    projectId = projectId,
    orderIndex = orderIndex,
    sceneNumber = sceneNumber,
    title = title,
    summary = summary,
    locationId = locationId,
    locationName = locationName,
    timeOfDay = timeOfDay,
    charactersPresentJson = roomJson.encodeToString(charactersPresent),
    emotionalTone = emotionalTone,
    transitionToNext = transitionToNext,
    soundAndAmbientNotes = soundAndAmbientNotes,
    durationEstimateSec = durationEstimateSec
)

fun FrameEntity.toDomain(): StoryboardFrame = StoryboardFrame(
    id = id,
    projectId = projectId,
    sceneId = sceneId,
    frameNumber = frameNumber,
    orderIndex = orderIndex,
    shotTitle = shotTitle,
    shotDescription = shotDescription,
    actionDescription = actionDescription,
    dialogueOrNarration = dialogueOrNarration,
    cameraAngle = CameraAngle.fromName(cameraAngle),
    cameraMovement = CameraMovement.fromName(cameraMovement),
    shotType = ShotType.fromName(shotType),
    lighting = lighting,
    composition = composition,
    environmentDetails = environmentDetails,
    soundCue = soundCue,
    durationSec = durationSec,
    imagePrompt = imagePrompt,
    videoPrompt = videoPrompt,
    aspectRatio = AspectRatioOption.fromName(aspectRatio),
    visualStyle = VisualStyle.fromName(visualStyle),
    approvedImagePath = approvedImagePath,
    candidateImagePaths = runCatching { roomJson.decodeFromString<List<String>>(candidateImagePathsJson) }.getOrDefault(emptyList()),
    imageApproved = imageApproved,
    videoClipPath = videoClipPath,
    audioPath = audioPath,
    imageStatus = GenerationStatus.fromName(imageStatus),
    videoStatus = GenerationStatus.fromName(videoStatus),
    characterIds = runCatching { roomJson.decodeFromString<List<String>>(characterIdsJson) }.getOrDefault(emptyList()),
    locationId = locationId,
    lastError = lastError
)

fun StoryboardFrame.toEntity(): FrameEntity = FrameEntity(
    id = id,
    projectId = projectId,
    sceneId = sceneId,
    frameNumber = frameNumber,
    orderIndex = orderIndex,
    shotTitle = shotTitle,
    shotDescription = shotDescription,
    actionDescription = actionDescription,
    dialogueOrNarration = dialogueOrNarration,
    cameraAngle = cameraAngle.name,
    cameraMovement = cameraMovement.name,
    shotType = shotType.name,
    lighting = lighting,
    composition = composition,
    environmentDetails = environmentDetails,
    soundCue = soundCue,
    durationSec = durationSec,
    imagePrompt = imagePrompt,
    videoPrompt = videoPrompt,
    aspectRatio = aspectRatio.name,
    visualStyle = visualStyle.name,
    approvedImagePath = approvedImagePath,
    candidateImagePathsJson = roomJson.encodeToString(candidateImagePaths),
    imageApproved = imageApproved,
    videoClipPath = videoClipPath,
    audioPath = audioPath,
    imageStatus = imageStatus.name,
    videoStatus = videoStatus.name,
    characterIdsJson = roomJson.encodeToString(characterIds),
    locationId = locationId,
    lastError = lastError
)

fun MediaAssetEntity.toDomain(): MediaAsset = MediaAsset(
    id = id,
    projectId = projectId,
    frameId = frameId,
    characterId = characterId,
    locationId = locationId,
    assetType = MediaAssetType.entries.firstOrNull { it.name == assetType } ?: MediaAssetType.PHOTO,
    filePath = filePath,
    thumbnailPath = thumbnailPath,
    promptUsed = promptUsed,
    providerId = providerId,
    style = style,
    aspectRatio = aspectRatio,
    resolution = resolution,
    durationSec = durationSec,
    approved = approved,
    createdAtMillis = createdAtMillis
)

fun MediaAsset.toEntity(): MediaAssetEntity = MediaAssetEntity(
    id = id,
    projectId = projectId,
    frameId = frameId,
    characterId = characterId,
    locationId = locationId,
    assetType = assetType.name,
    filePath = filePath,
    thumbnailPath = thumbnailPath,
    promptUsed = promptUsed,
    providerId = providerId,
    style = style,
    aspectRatio = aspectRatio,
    resolution = resolution,
    durationSec = durationSec,
    approved = approved,
    createdAtMillis = createdAtMillis
)

fun TimelineClipEntity.toDomain(): TimelineClip = TimelineClip(
    id = id,
    projectId = projectId,
    frameId = frameId,
    sceneId = sceneId,
    orderIndex = orderIndex,
    title = title,
    mediaPath = mediaPath,
    isVideoClip = isVideoClip,
    durationMs = durationMs,
    transitionType = TransitionType.fromName(transitionType),
    captionText = captionText,
    narrationPath = narrationPath,
    volume = volume
)

fun TimelineClip.toEntity(): TimelineClipEntity = TimelineClipEntity(
    id = id,
    projectId = projectId,
    frameId = frameId,
    sceneId = sceneId,
    orderIndex = orderIndex,
    title = title,
    mediaPath = mediaPath,
    isVideoClip = isVideoClip,
    durationMs = durationMs,
    transitionType = transitionType.name,
    captionText = captionText,
    narrationPath = narrationPath,
    volume = volume
)

fun AudioCueEntity.toDomain(): AudioCue = AudioCue(
    id = id,
    projectId = projectId,
    sceneId = sceneId,
    frameId = frameId,
    cueType = AudioCueType.entries.firstOrNull { it.name == cueType } ?: AudioCueType.NARRATION,
    title = title,
    scriptText = scriptText,
    voiceId = voiceId,
    audioFilePath = audioFilePath,
    startTimeMs = startTimeMs,
    durationMs = durationMs,
    volume = volume
)

fun AudioCue.toEntity(): AudioCueEntity = AudioCueEntity(
    id = id,
    projectId = projectId,
    sceneId = sceneId,
    frameId = frameId,
    cueType = cueType.name,
    title = title,
    scriptText = scriptText,
    voiceId = voiceId,
    audioFilePath = audioFilePath,
    startTimeMs = startTimeMs,
    durationMs = durationMs,
    volume = volume
)

fun GenerationJobEntity.toDomain(): GenerationJob = GenerationJob(
    id = id,
    projectId = projectId,
    targetId = targetId,
    targetLabel = targetLabel,
    jobType = jobType,
    providerId = providerId,
    status = GenerationStatus.fromName(status),
    progress = progress,
    estimatedCostUsd = estimatedCostUsd,
    errorMessage = errorMessage,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun GenerationJob.toEntity(): GenerationJobEntity = GenerationJobEntity(
    id = id,
    projectId = projectId,
    targetId = targetId,
    targetLabel = targetLabel,
    jobType = jobType,
    providerId = providerId,
    status = status.name,
    progress = progress,
    estimatedCostUsd = estimatedCostUsd,
    errorMessage = errorMessage,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun ExportRecordEntity.toDomain(): ExportRecord = ExportRecord(
    id = id,
    projectId = projectId,
    format = ExportFormat.entries.firstOrNull { it.name == format } ?: ExportFormat.PDF_STORYBOARD,
    fileName = fileName,
    filePath = filePath,
    fileSizeBytes = fileSizeBytes,
    statusMessage = statusMessage,
    createdAtMillis = createdAtMillis
)

fun ExportRecord.toEntity(): ExportRecordEntity = ExportRecordEntity(
    id = id,
    projectId = projectId,
    format = format.name,
    fileName = fileName,
    filePath = filePath,
    fileSizeBytes = fileSizeBytes,
    statusMessage = statusMessage,
    createdAtMillis = createdAtMillis
)
