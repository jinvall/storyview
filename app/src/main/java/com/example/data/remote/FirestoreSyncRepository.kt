package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.domain.model.CameraAngle
import com.example.domain.model.CameraMovement
import com.example.domain.model.CharacterProfile
import com.example.domain.model.LocationProfile
import com.example.domain.model.ProjectBundle
import com.example.domain.model.ShotType
import com.example.domain.model.StoryProject
import com.example.domain.model.StoryScene
import com.example.domain.model.StoryboardFrame
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before syncing to Firestore.")

    fun observeCloudProjects(userId: String): Flow<List<StoryProject>> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank() || uid != userId) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/projects"
        emitAll(
            db.collection("users").document(uid).collection("projects")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StoryProjectSyncDto::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun syncProjectBundle(bundle: ProjectBundle): Result<Long> {
        val project = bundle.project
        var currentPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/${project.id}"
        return try {
            val uid = requireUserId()
            check(uid == project.userId) { "Project belongs to a different account." }
            val projectRef = db.collection("users").document(uid).collection("projects").document(project.id)
            currentPath = projectRef.path

            val existing = projectRef.get().await()
            if (existing.exists()) {
                projectRef.update(project.toFirestoreUpdateMap(bundle.scenes.size, bundle.frames.size)).await()
            } else {
                projectRef.set(project.toFirestoreCreateMap(uid, bundle.scenes.size, bundle.frames.size)).await()
            }

            // Sync child scenes, frames, characters, and locations preserving createdAt if already present
            for (scene in bundle.scenes) {
                val ref = projectRef.collection("scenes").document(scene.id)
                currentPath = ref.path
                val doc = ref.get().await()
                if (doc.exists()) {
                    val updateMap = scene.toFirestoreCreateMap(uid).toMutableMap().apply {
                        remove("userId")
                        remove("projectId")
                        remove("createdAt")
                    }
                    ref.update(updateMap).await()
                } else {
                    ref.set(scene.toFirestoreCreateMap(uid)).await()
                }
            }

            for (frame in bundle.frames) {
                val ref = projectRef.collection("frames").document(frame.id)
                currentPath = ref.path
                val doc = ref.get().await()
                if (doc.exists()) {
                    val updateMap = frame.toFirestoreCreateMap(uid).toMutableMap().apply {
                        remove("userId")
                        remove("projectId")
                        remove("createdAt")
                    }
                    ref.update(updateMap).await()
                } else {
                    ref.set(frame.toFirestoreCreateMap(uid)).await()
                }
            }

            for (character in bundle.characters) {
                val ref = projectRef.collection("characters").document(character.id)
                currentPath = ref.path
                val doc = ref.get().await()
                if (doc.exists()) {
                    val updateMap = character.toFirestoreCreateMap(uid).toMutableMap().apply {
                        remove("userId")
                        remove("projectId")
                        remove("createdAt")
                    }
                    ref.update(updateMap).await()
                } else {
                    ref.set(character.toFirestoreCreateMap(uid)).await()
                }
            }

            for (location in bundle.locations) {
                val ref = projectRef.collection("locations").document(location.id)
                currentPath = ref.path
                val doc = ref.get().await()
                if (doc.exists()) {
                    val updateMap = location.toFirestoreCreateMap(uid).toMutableMap().apply {
                        remove("userId")
                        remove("projectId")
                        remove("createdAt")
                    }
                    ref.update(updateMap).await()
                } else {
                    ref.set(location.toFirestoreCreateMap(uid)).await()
                }
            }

            Result.success(System.currentTimeMillis())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, currentPath)
            Result.failure(e)
        }
    }

    suspend fun fetchCloudBundle(projectId: String): Result<ProjectBundle?> {
        var currentPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            val projectRef = db.collection("users").document(uid).collection("projects").document(projectId)
            currentPath = projectRef.path

            val projectSnap = projectRef.get().await()
            val projectDto = projectSnap.toObject(
                StoryProjectSyncDto::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.success(null)

            val project = projectDto.toDomain()

            val scenes = projectRef.collection("scenes").get().await()
                .toObjects(StorySceneSyncDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedBy { it.orderIndex }
                .map { dto ->
                    StoryScene(
                        id = dto.id,
                        projectId = dto.projectId,
                        orderIndex = dto.orderIndex.toInt(),
                        sceneNumber = dto.sceneNumber.toInt(),
                        title = dto.title,
                        summary = dto.summary,
                        locationName = dto.locationName,
                        timeOfDay = dto.timeOfDay,
                        emotionalTone = dto.emotionalTone,
                        transitionToNext = dto.transitionToNext,
                        soundAndAmbientNotes = dto.soundNotes,
                        durationEstimateSec = dto.durationEstimateSec.toInt()
                    )
                }

            val frames = projectRef.collection("frames").get().await()
                .toObjects(StoryboardFrameSyncDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedBy { it.orderIndex }
                .map { dto ->
                    StoryboardFrame(
                        id = dto.id,
                        projectId = dto.projectId,
                        sceneId = dto.sceneId,
                        frameNumber = dto.frameNumber.toInt(),
                        orderIndex = dto.orderIndex.toInt(),
                        shotTitle = dto.shotTitle,
                        shotDescription = dto.shotDescription,
                        dialogueOrNarration = dto.dialogue,
                        cameraAngle = CameraAngle.fromName(dto.cameraAngle),
                        cameraMovement = CameraMovement.fromName(dto.cameraMovement),
                        shotType = ShotType.fromName(dto.shotType),
                        lighting = dto.lighting,
                        composition = dto.composition,
                        imagePrompt = dto.imagePrompt,
                        videoPrompt = dto.videoPrompt,
                        durationSec = dto.durationSec.toInt(),
                        aspectRatio = project.aspectRatio,
                        visualStyle = project.visualStyle,
                        imageApproved = dto.imageApproved
                    )
                }

            val characters = projectRef.collection("characters").get().await()
                .toObjects(CharacterProfileSyncDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .map { dto ->
                    CharacterProfile(
                        id = dto.id,
                        projectId = dto.projectId,
                        name = dto.name,
                        physicalAppearance = dto.appearance,
                        ageRange = dto.ageRange,
                        clothing = dto.clothing,
                        personality = dto.personality,
                        relationships = dto.relationships,
                        approved = dto.approved
                    )
                }

            val locations = projectRef.collection("locations").get().await()
                .toObjects(LocationProfileSyncDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .map { dto ->
                    LocationProfile(
                        id = dto.id,
                        projectId = dto.projectId,
                        name = dto.name,
                        architecture = dto.architecture,
                        weather = dto.weather,
                        lighting = dto.lighting,
                        timeOfDay = dto.timeOfDay,
                        recurringDetails = dto.recurringDetails,
                        approved = dto.approved
                    )
                }

            Result.success(
                ProjectBundle(
                    project = project,
                    characters = characters,
                    locations = locations,
                    scenes = scenes,
                    frames = frames
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, currentPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudProject(projectId: String): Result<Unit> {
        var currentPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            val projectRef = db.collection("users").document(uid).collection("projects").document(projectId)
            currentPath = projectRef.path
            for (sub in listOf("scenes", "frames", "characters", "locations")) {
                val docs = projectRef.collection(sub).get().await()
                for (doc in docs.documents) {
                    doc.reference.delete().await()
                }
            }
            projectRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, currentPath)
            Result.failure(e)
        }
    }
}
