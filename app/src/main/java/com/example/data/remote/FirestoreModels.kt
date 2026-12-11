package com.example.data.remote

import androidx.annotation.Keep
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.CameraAngle
import com.example.domain.model.CameraMovement
import com.example.domain.model.CharacterProfile
import com.example.domain.model.LocationProfile
import com.example.domain.model.ShotType
import com.example.domain.model.StoryAnalysis
import com.example.domain.model.StoryProject
import com.example.domain.model.StoryScene
import com.example.domain.model.StoryboardFrame
import com.example.domain.model.VisualStyle
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class StoryProjectSyncDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val synopsis: String = "",
    val rawStoryText: String = "",
    val creativeDirection: String = "",
    val genre: String = "Drama",
    val audience: String = "General Adult",
    val visualStyle: String = VisualStyle.CINEMATIC.name,
    val aspectRatio: String = AspectRatioOption.RATIO_16_9.name,
    val targetDurationSec: Long = 90L,
    val frameGranularity: Long = 3L,
    val scenesCount: Long = 0L,
    val framesCount: Long = 0L,
    val timelineChronology: String? = null,
    val continuityNotes: String? = null,
    val directorNotes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StorySceneSyncDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val orderIndex: Long = 0L,
    val sceneNumber: Long = 1L,
    val title: String = "",
    val summary: String = "",
    val locationName: String = "",
    val timeOfDay: String = "Day",
    val emotionalTone: String = "",
    val transitionToNext: String = "Cut",
    val soundNotes: String = "",
    val durationEstimateSec: Long = 12L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StoryboardFrameSyncDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val sceneId: String = "",
    val frameNumber: Long = 1L,
    val orderIndex: Long = 0L,
    val shotTitle: String = "",
    val shotDescription: String = "",
    val dialogue: String = "",
    val cameraAngle: String = CameraAngle.EYE_LEVEL.name,
    val cameraMovement: String = CameraMovement.STATIC.name,
    val shotType: String = ShotType.MEDIUM.name,
    val lighting: String = "",
    val composition: String = "",
    val imagePrompt: String = "",
    val videoPrompt: String = "",
    val durationSec: Long = 4L,
    val imageApproved: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CharacterProfileSyncDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val name: String = "",
    val appearance: String = "",
    val ageRange: String = "",
    val clothing: String = "",
    val personality: String = "",
    val relationships: String = "",
    val approved: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LocationProfileSyncDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val name: String = "",
    val architecture: String = "",
    val weather: String = "",
    val lighting: String = "",
    val timeOfDay: String = "Day",
    val recurringDetails: String = "",
    val approved: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

fun StoryProject.toFirestoreCreateMap(uid: String, scenesCount: Int, framesCount: Int): Map<String, Any> {
    val map = mutableMapOf<String, Any?>(
        "userId" to uid,
        "title" to title.ifBlank { "Untitled Project" }.take(200),
        "synopsis" to synopsis.take(2000),
        "rawStoryText" to rawStoryText.take(200000),
        "creativeDirection" to creativeDirection.take(4000),
        "genre" to genre.take(100),
        "audience" to audience.take(100),
        "visualStyle" to visualStyle.name.take(64),
        "aspectRatio" to aspectRatio.name.take(24),
        "targetDurationSec" to targetDurationSec.coerceIn(0, 36000),
        "frameGranularity" to frameGranularity.coerceIn(1, 10),
        "scenesCount" to scenesCount.coerceIn(0, 500),
        "framesCount" to framesCount.coerceIn(0, 2000),
        "timelineChronology" to analysis?.timelineChronology?.take(8000),
        "continuityNotes" to analysis?.visualContinuityNotes?.take(8000),
        "directorNotes" to analysis?.creativeDirectorNotes?.take(8000),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    @Suppress("UNCHECKED_CAST")
    return map.filterValues { it != null } as Map<String, Any>
}

fun StoryProject.toFirestoreUpdateMap(scenesCount: Int, framesCount: Int): Map<String, Any> {
    val map = mutableMapOf<String, Any?>(
        "title" to title.ifBlank { "Untitled Project" }.take(200),
        "synopsis" to synopsis.take(2000),
        "rawStoryText" to rawStoryText.take(200000),
        "creativeDirection" to creativeDirection.take(4000),
        "genre" to genre.take(100),
        "audience" to audience.take(100),
        "visualStyle" to visualStyle.name.take(64),
        "aspectRatio" to aspectRatio.name.take(24),
        "targetDurationSec" to targetDurationSec.coerceIn(0, 36000),
        "frameGranularity" to frameGranularity.coerceIn(1, 10),
        "scenesCount" to scenesCount.coerceIn(0, 500),
        "framesCount" to framesCount.coerceIn(0, 2000),
        "timelineChronology" to analysis?.timelineChronology?.take(8000),
        "continuityNotes" to analysis?.visualContinuityNotes?.take(8000),
        "directorNotes" to analysis?.creativeDirectorNotes?.take(8000),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    @Suppress("UNCHECKED_CAST")
    return map.filterValues { it != null } as Map<String, Any>
}

fun StoryScene.toFirestoreCreateMap(uid: String): Map<String, Any> = mapOf(
    "userId" to uid,
    "projectId" to projectId,
    "orderIndex" to orderIndex.coerceIn(0, 1000),
    "sceneNumber" to sceneNumber.coerceIn(1, 1000),
    "title" to title.ifBlank { "Scene $sceneNumber" }.take(200),
    "summary" to summary.take(4000),
    "locationName" to locationName.take(200),
    "timeOfDay" to timeOfDay.take(100),
    "emotionalTone" to emotionalTone.take(200),
    "transitionToNext" to transitionToNext.take(300),
    "soundNotes" to soundAndAmbientNotes.take(1000),
    "durationEstimateSec" to durationEstimateSec.coerceIn(1, 3600),
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)

fun StoryboardFrame.toFirestoreCreateMap(uid: String): Map<String, Any> = mapOf(
    "userId" to uid,
    "projectId" to projectId,
    "sceneId" to sceneId,
    "frameNumber" to frameNumber.coerceIn(1, 5000),
    "orderIndex" to orderIndex.coerceIn(0, 5000),
    "shotTitle" to shotTitle.ifBlank { "Shot $frameNumber" }.take(200),
    "shotDescription" to shotDescription.take(4000),
    "dialogue" to dialogueOrNarration.take(4000),
    "cameraAngle" to cameraAngle.name.take(80),
    "cameraMovement" to cameraMovement.name.take(80),
    "shotType" to shotType.name.take(80),
    "lighting" to lighting.take(500),
    "composition" to composition.take(500),
    "imagePrompt" to imagePrompt.take(4000),
    "videoPrompt" to videoPrompt.take(4000),
    "durationSec" to durationSec.coerceIn(1, 600),
    "imageApproved" to imageApproved,
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)

fun CharacterProfile.toFirestoreCreateMap(uid: String): Map<String, Any> = mapOf(
    "userId" to uid,
    "projectId" to projectId,
    "name" to name.ifBlank { "Character" }.take(160),
    "appearance" to physicalAppearance.take(2000),
    "ageRange" to ageRange.take(60),
    "clothing" to clothing.take(1000),
    "personality" to personality.take(1000),
    "relationships" to relationships.take(1000),
    "approved" to approved,
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)

fun LocationProfile.toFirestoreCreateMap(uid: String): Map<String, Any> = mapOf(
    "userId" to uid,
    "projectId" to projectId,
    "name" to name.ifBlank { "Location" }.take(160),
    "architecture" to architecture.take(2000),
    "weather" to weather.take(300),
    "lighting" to lighting.take(500),
    "timeOfDay" to timeOfDay.take(100),
    "recurringDetails" to recurringDetails.take(1500),
    "approved" to approved,
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)

fun StoryProjectSyncDto.toDomain(): StoryProject = StoryProject(
    id = id,
    userId = userId,
    title = title,
    synopsis = synopsis,
    rawStoryText = rawStoryText,
    creativeDirection = creativeDirection,
    targetDurationSec = targetDurationSec.toInt(),
    genre = genre,
    audience = audience,
    visualStyle = VisualStyle.fromName(visualStyle),
    aspectRatio = AspectRatioOption.fromName(aspectRatio),
    frameGranularity = frameGranularity.toInt().coerceIn(1, 10),
    analysis = if (!timelineChronology.isNullOrBlank() || !continuityNotes.isNullOrBlank() || !directorNotes.isNullOrBlank()) {
        StoryAnalysis(
            timelineChronology = timelineChronology.orEmpty(),
            visualContinuityNotes = continuityNotes.orEmpty(),
            creativeDirectorNotes = directorNotes.orEmpty(),
            analyzedAtMillis = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
        )
    } else null,
    cloudSyncEnabled = true,
    createdAtMillis = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
    updatedAtMillis = updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
    cloudSyncedAtMillis = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
)
