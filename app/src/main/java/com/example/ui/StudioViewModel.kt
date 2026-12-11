package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.util.UnstableApi
import com.example.ai.AudioSynthesisRequest
import com.example.ai.DirectorSuggestion
import com.example.ai.ImageGenerationRequest
import com.example.ai.PromptBuilder
import com.example.ai.ProviderCapability
import com.example.ai.ProviderRegistry
import com.example.ai.VideoGenerationRequest
import com.example.core.StudioPreferences
import com.example.core.StudioSettings
import com.example.data.StoryForgeRepository
import com.example.di.StoryForgeContainer
import com.example.domain.model.AudioCue
import com.example.domain.model.AudioCueType
import com.example.domain.model.CharacterProfile
import com.example.domain.model.ExportFormat
import com.example.domain.model.ExportRecord
import com.example.domain.model.GenerationJob
import com.example.domain.model.GenerationStatus
import com.example.domain.model.ImageResolutionOption
import com.example.domain.model.LocationProfile
import com.example.domain.model.MediaAsset
import com.example.domain.model.MediaAssetType
import com.example.domain.model.ProjectBundle
import com.example.domain.model.StoryProject
import com.example.domain.model.StoryScene
import com.example.domain.model.StoryboardFrame
import com.example.domain.model.TimelineClip
import com.example.media.DocumentImporter
import com.example.media.MediaStorageManager
import com.example.media.ProjectArchiveManager
import com.example.media.StoryboardPdfExporter
import com.example.media.TimelineVideoCompiler
import com.example.workers.StoryboardBatchWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

sealed interface StudioActionState {
    data object Idle : StudioActionState
    data class Working(val label: String, val progress: Float? = null) : StudioActionState
    data class Success(val message: String) : StudioActionState
    data class Error(val message: String) : StudioActionState
}

@OptIn(UnstableApi::class)
class StudioViewModel(
    private val appContext: Context,
    private val projectId: String,
    private val repository: StoryForgeRepository,
    private val providerRegistry: ProviderRegistry,
    private val mediaStorage: MediaStorageManager,
    private val pdfExporter: StoryboardPdfExporter,
    private val archiveManager: ProjectArchiveManager,
    private val timelineCompiler: TimelineVideoCompiler,
    private val preferences: StudioPreferences
) : ViewModel() {

    val bundle: StateFlow<ProjectBundle?> = repository.observeProjectBundle(projectId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val jobs: StateFlow<List<GenerationJob>> = repository.observeGenerationJobs(projectId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val settings: StateFlow<StudioSettings> = preferences.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), StudioSettings())

    val capabilities: StateFlow<List<ProviderCapability>> = providerRegistry.observeCapabilities()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _actionState = MutableStateFlow<StudioActionState>(StudioActionState.Idle)
    val actionState: StateFlow<StudioActionState> = _actionState.asStateFlow()

    private val _directorSuggestions = MutableStateFlow<List<DirectorSuggestion>>(emptyList())
    val directorSuggestions: StateFlow<List<DirectorSuggestion>> = _directorSuggestions.asStateFlow()

    private val activeVideoJobs = mutableMapOf<String, Job>()

    fun clearActionState() {
        _actionState.value = StudioActionState.Idle
    }

    fun updateProject(updated: StoryProject) {
        viewModelScope.launch {
            repository.saveProject(updated)
        }
    }

    fun importStoryIntoProject(context: Context, uri: Uri) {
        viewModelScope.launch {
            val proj = bundle.value?.project ?: return@launch
            DocumentImporter.importFromUri(context, uri).onSuccess { doc ->
                val merged = if (proj.rawStoryText.isBlank()) doc.text
                else "${proj.rawStoryText}\n\n${doc.text}"
                repository.saveProject(proj.copy(rawStoryText = merged))
                _actionState.value = StudioActionState.Success("Imported ${doc.fileName}")
            }.onFailure { err ->
                _actionState.value = StudioActionState.Error(err.localizedMessage ?: "Import failed")
            }
        }
    }

    fun expandConcept(concept: String) {
        val proj = bundle.value?.project ?: return
        if (concept.isBlank()) {
            _actionState.value = StudioActionState.Error("Enter a short concept to expand.")
            return
        }
        viewModelScope.launch {
            _actionState.value = StudioActionState.Working("Expanding concept into screenplay...")
            val result = providerRegistry.narrativeProvider.expandConceptToStory(
                concept = concept,
                genre = proj.genre,
                audience = proj.audience,
                targetDurationSec = proj.targetDurationSec,
                creativeDirection = proj.creativeDirection
            )
            result.onSuccess { expanded ->
                repository.saveProject(proj.copy(rawStoryText = expanded))
                _actionState.value = StudioActionState.Success("Concept expanded into story editor.")
            }.onFailure { err ->
                _actionState.value = StudioActionState.Error(err.localizedMessage ?: "Expansion failed.")
            }
        }
    }

    fun analyzeAndGenerateStoryboard(projectOverride: StoryProject? = null) {
        val proj = projectOverride ?: bundle.value?.project ?: return
        if (proj.rawStoryText.isBlank()) {
            _actionState.value = StudioActionState.Error("Write or import a story before analyzing.")
            return
        }
        viewModelScope.launch {
            repository.saveProject(proj)
            _actionState.value = StudioActionState.Working("Analyzing characters, locations & chronology...")

            val analysisRes = providerRegistry.narrativeProvider.analyzeStory(proj)
            val extraction = analysisRes.getOrElse { err ->
                _actionState.value = StudioActionState.Error(err.localizedMessage ?: "Story analysis failed.")
                return@launch
            }

            _actionState.value = StudioActionState.Working("Generating scenes & storyboard shots...")
            val updatedProject = proj.copy(
                title = if (proj.title.startsWith("Untitled") && extraction.titleSuggestion.isNotBlank()) {
                    extraction.titleSuggestion
                } else proj.title,
                synopsis = extraction.synopsis.ifBlank { proj.synopsis },
                analysis = extraction.analysis
            )

            val sbRes = providerRegistry.storyboardProvider.generateStoryboard(updatedProject, extraction)
            sbRes.onSuccess { sb ->
                repository.saveGeneratedStoryboard(
                    project = updatedProject,
                    characters = extraction.characters,
                    locations = extraction.locations,
                    scenes = sb.scenes,
                    frames = sb.frames
                )
                if (settings.value.cloudSyncEnabled && updatedProject.cloudSyncEnabled) {
                    repository.syncProjectToCloud(projectId)
                }
                _actionState.value = StudioActionState.Success(
                    "Generated ${sb.scenes.size} scenes and ${sb.frames.size} storyboard frames."
                )
            }.onFailure { err ->
                _actionState.value = StudioActionState.Error(err.localizedMessage ?: "Storyboard generation failed.")
            }
        }
    }

    fun runCreativeDirectorAudit() {
        val b = bundle.value ?: return
        if (b.scenes.isEmpty()) {
            _actionState.value = StudioActionState.Error("Generate a storyboard before running Creative Director.")
            return
        }
        viewModelScope.launch {
            _actionState.value = StudioActionState.Working("Creative Director reviewing continuity & framing...")
            providerRegistry.creativeDirector.auditContinuityAndDirect(
                project = b.project,
                characters = b.characters,
                locations = b.locations,
                scenes = b.scenes,
                frames = b.frames
            ).onSuccess { suggestions ->
                _directorSuggestions.value = suggestions
                _actionState.value = StudioActionState.Success("Creative Director prepared ${suggestions.size} recommendations.")
            }.onFailure { err ->
                _actionState.value = StudioActionState.Error(err.localizedMessage ?: "Creative Director audit failed.")
            }
        }
    }

    fun refinePromptsWithDirector(frame: StoryboardFrame) {
        val b = bundle.value ?: return
        viewModelScope.launch {
            _actionState.value = StudioActionState.Working("Refining image & video prompts...")
            val chars = b.characters.filter { it.id in frame.characterIds }
            val loc = b.locations.firstOrNull { it.id == frame.locationId }
            providerRegistry.creativeDirector.refineFramePrompts(b.project, frame, chars, loc)
                .onSuccess { (imgP, vidP) ->
                    repository.saveFrame(frame.copy(imagePrompt = imgP, videoPrompt = vidP))
                    _actionState.value = StudioActionState.Success("Prompts refined.")
                }
                .onFailure { err ->
                    _actionState.value = StudioActionState.Error(err.localizedMessage ?: "Prompt refinement failed.")
                }
        }
    }

    fun saveFrame(frame: StoryboardFrame) {
        viewModelScope.launch { repository.saveFrame(frame) }
    }

    fun addFrameToScene(sceneId: String) {
        viewModelScope.launch {
            repository.addBlankFrame(projectId, sceneId)
            _actionState.value = StudioActionState.Success("Added new storyboard shot.")
        }
    }

    fun deleteFrame(frameId: String) {
        viewModelScope.launch { repository.deleteFrame(frameId, projectId) }
    }

    fun saveScene(scene: StoryScene) {
        viewModelScope.launch { repository.saveScene(scene) }
    }

    fun deleteScene(sceneId: String) {
        viewModelScope.launch { repository.deleteScene(sceneId, projectId) }
    }

    fun moveScene(fromIndex: Int, toIndex: Int) {
        viewModelScope.launch { repository.moveScene(projectId, fromIndex, toIndex) }
    }

    fun moveFrame(fromIndex: Int, toIndex: Int) {
        viewModelScope.launch { repository.moveFrame(projectId, fromIndex, toIndex) }
    }

    fun generateFramePhoto(
        frame: StoryboardFrame,
        resolution: ImageResolutionOption = ImageResolutionOption.RES_1K,
        useReferences: Boolean = true,
        editFromApproved: Boolean = false
    ) {
        val b = bundle.value ?: return
        viewModelScope.launch {
            val providerId = settings.value.selectedImageProviderId
            val imageProvider = providerRegistry.getImageProvider(providerId)
            val jobId = "img_${frame.id}_${System.currentTimeMillis()}"
            val cost = imageProvider.estimateCostUsd(resolution)

            repository.upsertJob(
                GenerationJob(
                    id = jobId,
                    projectId = projectId,
                    targetId = frame.id,
                    targetLabel = "Frame ${frame.frameNumber}: ${frame.shotTitle}",
                    jobType = "PHOTO",
                    providerId = providerId,
                    status = GenerationStatus.PROCESSING,
                    progress = 0.25f,
                    estimatedCostUsd = cost
                )
            )
            repository.saveFrame(frame.copy(imageStatus = GenerationStatus.PROCESSING, lastError = null))
            _actionState.value = StudioActionState.Working("Generating photograph for Frame ${frame.frameNumber} (30–60s)...")

            val chars = b.characters.filter { it.id in frame.characterIds }
            val loc = b.locations.firstOrNull { it.id == frame.locationId }
            val scene = b.scenes.firstOrNull { it.id == frame.sceneId }

            val refBitmaps = if (useReferences) {
                buildList {
                    chars.forEach { c ->
                        mediaStorage.loadSampledBitmap(c.canonicalReferencePath, 640)?.let { add(it) }
                    }
                    loc?.referenceImagePath?.let { p ->
                        mediaStorage.loadSampledBitmap(p, 640)?.let { add(it) }
                    }
                }
            } else emptyList()

            val baseBitmap = if (editFromApproved) {
                mediaStorage.loadSampledBitmap(frame.approvedImagePath, 1024)
            } else null

            val prompt = PromptBuilder.buildImagePrompt(b.project, frame, scene, chars, loc)

            val res = imageProvider.generateOrEditImage(
                ImageGenerationRequest(
                    frameId = frame.id,
                    prompt = prompt,
                    style = frame.visualStyle,
                    aspectRatio = frame.aspectRatio,
                    resolution = resolution,
                    referenceBitmaps = refBitmaps,
                    baseImageForEdit = baseBitmap
                )
            )

            refBitmaps.forEach { it.recycle() }
            baseBitmap?.recycle()

            res.onSuccess { output ->
                val (fullPath, thumbPath) = mediaStorage.saveGeneratedBitmap(output.bitmap, "frame_${frame.frameNumber}")
                output.bitmap.recycle()

                // Never silently overwrite an approved image; store as candidate or assign if none approved yet
                val newCandidates = (listOf(fullPath) + frame.candidateImagePaths).distinct()
                val updated = if (frame.imageApproved && frame.approvedImagePath != null) {
                    frame.copy(
                        candidateImagePaths = newCandidates,
                        imageStatus = GenerationStatus.COMPLETED,
                        lastError = null
                    )
                } else {
                    frame.copy(
                        approvedImagePath = fullPath,
                        candidateImagePaths = newCandidates,
                        imageStatus = GenerationStatus.COMPLETED,
                        lastError = null
                    )
                }
                repository.saveFrame(updated)
                repository.recordMediaAsset(
                    MediaAsset(
                        id = "asset_${UUID.randomUUID().toString().take(10)}",
                        projectId = projectId,
                        frameId = frame.id,
                        assetType = MediaAssetType.PHOTO,
                        filePath = fullPath,
                        thumbnailPath = thumbPath,
                        promptUsed = output.resolvedPrompt,
                        providerId = output.providerId,
                        style = frame.visualStyle.displayName,
                        aspectRatio = frame.aspectRatio.label,
                        resolution = resolution.label
                    )
                )
                repository.upsertJob(
                    GenerationJob(
                        id = jobId,
                        projectId = projectId,
                        targetId = frame.id,
                        targetLabel = "Frame ${frame.frameNumber}: ${frame.shotTitle}",
                        jobType = "PHOTO",
                        providerId = providerId,
                        status = GenerationStatus.COMPLETED,
                        progress = 1f,
                        estimatedCostUsd = output.estimatedCostUsd
                    )
                )
                _actionState.value = StudioActionState.Success(
                    if (frame.imageApproved) "Saved new alternative composition without overwriting approved frame."
                    else "Photograph generated for Frame ${frame.frameNumber}."
                )
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Photo generation failed."
                Log.e("StudioVM", "Photo generation error", err)
                repository.saveFrame(frame.copy(imageStatus = GenerationStatus.FAILED, lastError = msg))
                repository.upsertJob(
                    GenerationJob(
                        id = jobId,
                        projectId = projectId,
                        targetId = frame.id,
                        targetLabel = "Frame ${frame.frameNumber}: ${frame.shotTitle}",
                        jobType = "PHOTO",
                        providerId = providerId,
                        status = GenerationStatus.FAILED,
                        progress = 0f,
                        errorMessage = msg
                    )
                )
                _actionState.value = StudioActionState.Error(msg)
            }
        }
    }

    fun approveFrameCandidate(frame: StoryboardFrame, candidatePath: String) {
        viewModelScope.launch {
            repository.saveFrame(
                frame.copy(
                    approvedImagePath = candidatePath,
                    imageApproved = true,
                    imageStatus = GenerationStatus.COMPLETED
                )
            )
            _actionState.value = StudioActionState.Success("Approved Frame ${frame.frameNumber} image.")
        }
    }

    fun attachReferencePhotoToFrame(frame: StoryboardFrame, uri: Uri) {
        viewModelScope.launch {
            val saved = mediaStorage.importImageFromUri(uri, "ref_frame_${frame.frameNumber}")
            if (saved != null) {
                val (fullPath, thumbPath) = saved
                repository.saveFrame(
                    frame.copy(
                        approvedImagePath = if (frame.imageApproved) frame.approvedImagePath else fullPath,
                        candidateImagePaths = (listOf(fullPath) + frame.candidateImagePaths).distinct()
                    )
                )
                repository.recordMediaAsset(
                    MediaAsset(
                        id = "asset_${UUID.randomUUID().toString().take(10)}",
                        projectId = projectId,
                        frameId = frame.id,
                        assetType = MediaAssetType.REFERENCE,
                        filePath = fullPath,
                        thumbnailPath = thumbPath,
                        promptUsed = "User uploaded reference image",
                        providerId = "user_upload"
                    )
                )
                _actionState.value = StudioActionState.Success("Uploaded reference photo to Frame ${frame.frameNumber}.")
            } else {
                _actionState.value = StudioActionState.Error("Unable to decode selected image.")
            }
        }
    }

    fun enqueueBatchPhotoGeneration() {
        val providerId = settings.value.selectedImageProviderId
        StoryboardBatchWorker.enqueueBatch(appContext, projectId, providerId)
        _actionState.value = StudioActionState.Success("Queued background batch generation via WorkManager.")
    }

    fun generateFrameVideo(
        frame: StoryboardFrame,
        providerIdOverride: String? = null,
        durationSec: Int = frame.durationSec,
        motionIntensity: Float = 0.5f,
        characterMotion: String = "",
        environmentMotion: String = "",
        endFramePath: String? = null
    ) {
        val b = bundle.value ?: return
        val providerId = providerIdOverride ?: settings.value.selectedVideoProviderId
        val videoProvider = providerRegistry.getVideoProvider(providerId)

        activeVideoJobs[frame.id]?.cancel()
        val job = viewModelScope.launch {
            val chars = b.characters.filter { it.id in frame.characterIds }
            val loc = b.locations.firstOrNull { it.id == frame.locationId }
            val scene = b.scenes.firstOrNull { it.id == frame.sceneId }
            val prompt = PromptBuilder.buildVideoPrompt(
                b.project, frame, scene, chars, loc, motionIntensity, characterMotion, environmentMotion
            )

            val request = VideoGenerationRequest(
                frameId = frame.id,
                prompt = prompt,
                style = frame.visualStyle,
                aspectRatio = frame.aspectRatio,
                durationSec = durationSec.coerceIn(2, 30),
                cameraMovement = frame.cameraMovement,
                motionIntensity = motionIntensity,
                characterMotion = characterMotion,
                environmentMotion = environmentMotion,
                startFramePath = frame.approvedImagePath ?: frame.candidateImagePaths.firstOrNull(),
                endFramePath = endFramePath
            )

            videoProvider.generateVideo(request).collect { update ->
                repository.upsertJob(
                    GenerationJob(
                        id = update.jobId,
                        projectId = projectId,
                        targetId = frame.id,
                        targetLabel = "Video Frame ${frame.frameNumber}",
                        jobType = "VIDEO",
                        providerId = providerId,
                        status = update.status,
                        progress = update.progress,
                        estimatedCostUsd = update.estimatedCostUsd,
                        errorMessage = update.errorMessage
                    )
                )
                when (update.status) {
                    GenerationStatus.QUEUED, GenerationStatus.PROCESSING -> {
                        repository.saveFrame(frame.copy(videoStatus = update.status, lastError = null))
                        _actionState.value = StudioActionState.Working(update.message, update.progress)
                    }
                    GenerationStatus.COMPLETED -> {
                        val path = update.outputVideoPath
                        repository.saveFrame(
                            frame.copy(
                                videoClipPath = path,
                                videoStatus = GenerationStatus.COMPLETED,
                                lastError = null
                            )
                        )
                        if (path != null) {
                            repository.recordMediaAsset(
                                MediaAsset(
                                    id = "asset_${UUID.randomUUID().toString().take(10)}",
                                    projectId = projectId,
                                    frameId = frame.id,
                                    assetType = MediaAssetType.VIDEO,
                                    filePath = path,
                                    promptUsed = prompt,
                                    providerId = providerId,
                                    style = frame.visualStyle.displayName,
                                    aspectRatio = frame.aspectRatio.label,
                                    durationSec = durationSec
                                )
                            )
                        }
                        _actionState.value = StudioActionState.Success("Video clip ready for Frame ${frame.frameNumber}.")
                    }
                    GenerationStatus.FAILED, GenerationStatus.CANCELLED -> {
                        repository.saveFrame(
                            frame.copy(
                                videoStatus = update.status,
                                lastError = update.errorMessage ?: update.message
                            )
                        )
                        _actionState.value = StudioActionState.Error(update.errorMessage ?: update.message)
                    }
                    GenerationStatus.IDLE -> Unit
                }
            }
        }
        activeVideoJobs[frame.id] = job
    }

    fun cancelVideoGeneration(frame: StoryboardFrame) {
        activeVideoJobs.remove(frame.id)?.cancel()
        viewModelScope.launch {
            repository.saveFrame(frame.copy(videoStatus = GenerationStatus.CANCELLED))
            _actionState.value = StudioActionState.Success("Cancelled video generation.")
        }
    }

    fun synthesizeFrameNarration(frame: StoryboardFrame, textOverride: String? = null) {
        val text = (textOverride ?: frame.dialogueOrNarration).ifBlank { frame.shotDescription }
        if (text.isBlank()) {
            _actionState.value = StudioActionState.Error("No dialogue or narration text on this frame.")
            return
        }
        viewModelScope.launch {
            _actionState.value = StudioActionState.Working("Synthesizing audio narration...")
            val audioProvider = providerRegistry.getAudioProvider(settings.value.selectedAudioProviderId)
            audioProvider.synthesizeSpeech(AudioSynthesisRequest(id = frame.id, text = text))
                .onSuccess { out ->
                    repository.saveFrame(frame.copy(audioPath = out.filePath))
                    repository.saveAudioCue(
                        AudioCue(
                            id = "cue_${frame.id}",
                            projectId = projectId,
                            sceneId = frame.sceneId,
                            frameId = frame.id,
                            cueType = AudioCueType.NARRATION,
                            title = "Shot ${frame.frameNumber} Audio",
                            scriptText = text,
                            audioFilePath = out.filePath,
                            durationMs = out.durationMs
                        )
                    )
                    repository.recordMediaAsset(
                        MediaAsset(
                            id = "asset_${UUID.randomUUID().toString().take(10)}",
                            projectId = projectId,
                            frameId = frame.id,
                            assetType = MediaAssetType.AUDIO,
                            filePath = out.filePath,
                            promptUsed = text,
                            providerId = out.providerId,
                            durationSec = (out.durationMs / 1000L).toInt().coerceAtLeast(1)
                        )
                    )
                    _actionState.value = StudioActionState.Success("Audio track synthesized.")
                }
                .onFailure { err ->
                    _actionState.value = StudioActionState.Error(err.localizedMessage ?: "Audio synthesis failed.")
                }
        }
    }

    // Character & Location Consistency
    fun saveCharacter(character: CharacterProfile) {
        viewModelScope.launch { repository.saveCharacter(character) }
    }

    fun addNewCharacter(name: String, appearance: String, clothing: String) {
        viewModelScope.launch {
            val char = CharacterProfile(
                id = "char_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                projectId = projectId,
                name = name.ifBlank { "New Character" },
                physicalAppearance = appearance,
                clothing = clothing
            )
            repository.saveCharacter(char)
        }
    }

    fun generateCharacterReference(character: CharacterProfile) {
        val proj = bundle.value?.project ?: return
        viewModelScope.launch {
            _actionState.value = StudioActionState.Working("Generating character reference sheet for ${character.name}...")
            val provider = providerRegistry.getImageProvider(settings.value.selectedImageProviderId)
            val prompt = buildString {
                append("Character design turnaround portrait sheet on neutral studio backdrop: ")
                append(character.name)
                if (character.ageRange.isNotBlank()) append(", ${character.ageRange}")
                if (character.physicalAppearance.isNotBlank()) append(", ${character.physicalAppearance}")
                if (character.hair.isNotBlank()) append(", hair: ${character.hair}")
                if (character.facialFeatures.isNotBlank()) append(", face: ${character.facialFeatures}")
                if (character.clothing.isNotBlank()) append(", wearing ${character.clothing}")
                if (character.accessories.isNotBlank()) append(", ${character.accessories}")
                append(". Style: ${proj.visualStyle.promptDirective}, crisp lighting, clear face")
            }
            provider.generateOrEditImage(
                ImageGenerationRequest(
                    frameId = character.id,
                    prompt = prompt,
                    style = proj.visualStyle,
                    aspectRatio = com.example.domain.model.AspectRatioOption.RATIO_3_4,
                    resolution = ImageResolutionOption.RES_1K
                )
            ).onSuccess { out ->
                val (fullPath, thumbPath) = mediaStorage.saveGeneratedBitmap(out.bitmap, "char_${character.id}")
                out.bitmap.recycle()
                repository.saveCharacter(
                    character.copy(
                        canonicalReferencePath = fullPath,
                        referenceImagePaths = (listOf(fullPath) + character.referenceImagePaths).distinct(),
                        approved = true
                    )
                )
                repository.recordMediaAsset(
                    MediaAsset(
                        id = "asset_${UUID.randomUUID().toString().take(10)}",
                        projectId = projectId,
                        characterId = character.id,
                        assetType = MediaAssetType.REFERENCE,
                        filePath = fullPath,
                        thumbnailPath = thumbPath,
                        promptUsed = out.resolvedPrompt,
                        providerId = out.providerId,
                        approved = true
                    )
                )
                _actionState.value = StudioActionState.Success("Canonical reference portrait saved for ${character.name}.")
            }.onFailure { err ->
                _actionState.value = StudioActionState.Error(err.localizedMessage ?: "Character reference failed.")
            }
        }
    }

    fun uploadCharacterReference(character: CharacterProfile, uri: Uri) {
        viewModelScope.launch {
            val saved = mediaStorage.importImageFromUri(uri, "char_${character.id}")
            if (saved != null) {
                val (fullPath, thumbPath) = saved
                repository.saveCharacter(
                    character.copy(
                        canonicalReferencePath = fullPath,
                        referenceImagePaths = (listOf(fullPath) + character.referenceImagePaths).distinct(),
                        approved = true
                    )
                )
                repository.recordMediaAsset(
                    MediaAsset(
                        id = "asset_${UUID.randomUUID().toString().take(10)}",
                        projectId = projectId,
                        characterId = character.id,
                        assetType = MediaAssetType.REFERENCE,
                        filePath = fullPath,
                        thumbnailPath = thumbPath,
                        promptUsed = "Uploaded character reference",
                        providerId = "user_upload",
                        approved = true
                    )
                )
                _actionState.value = StudioActionState.Success("Uploaded canonical reference for ${character.name}.")
            }
        }
    }

    fun saveLocation(location: LocationProfile) {
        viewModelScope.launch { repository.saveLocation(location) }
    }

    fun addNewLocation(name: String, architecture: String, lighting: String) {
        viewModelScope.launch {
            repository.saveLocation(
                LocationProfile(
                    id = "loc_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                    projectId = projectId,
                    name = name.ifBlank { "New Location" },
                    architecture = architecture,
                    lighting = lighting
                )
            )
        }
    }

    fun generateLocationReference(location: LocationProfile) {
        val proj = bundle.value?.project ?: return
        viewModelScope.launch {
            _actionState.value = StudioActionState.Working("Generating location concept art for ${location.name}...")
            val provider = providerRegistry.getImageProvider(settings.value.selectedImageProviderId)
            val prompt = "Architectural environment concept plate, no people: ${PromptBuilder.buildLocationConsistencyBlock(location)}. Style: ${proj.visualStyle.promptDirective}"
            provider.generateOrEditImage(
                ImageGenerationRequest(
                    frameId = location.id,
                    prompt = prompt,
                    style = proj.visualStyle,
                    aspectRatio = proj.aspectRatio,
                    resolution = ImageResolutionOption.RES_1K
                )
            ).onSuccess { out ->
                val (fullPath, thumbPath) = mediaStorage.saveGeneratedBitmap(out.bitmap, "loc_${location.id}")
                out.bitmap.recycle()
                repository.saveLocation(location.copy(referenceImagePath = fullPath, approved = true))
                repository.recordMediaAsset(
                    MediaAsset(
                        id = "asset_${UUID.randomUUID().toString().take(10)}",
                        projectId = projectId,
                        locationId = location.id,
                        assetType = MediaAssetType.REFERENCE,
                        filePath = fullPath,
                        thumbnailPath = thumbPath,
                        promptUsed = out.resolvedPrompt,
                        providerId = out.providerId,
                        approved = true
                    )
                )
                _actionState.value = StudioActionState.Success("Location reference plate saved for ${location.name}.")
            }.onFailure { err ->
                _actionState.value = StudioActionState.Error(err.localizedMessage ?: "Location reference failed.")
            }
        }
    }

    // Timeline & Export
    fun updateTimelineClip(clip: TimelineClip) {
        viewModelScope.launch { repository.saveTimelineClip(clip) }
    }

    fun moveTimelineClip(fromIndex: Int, toIndex: Int) {
        viewModelScope.launch { repository.moveTimelineClip(projectId, fromIndex, toIndex) }
    }

    fun compileTimelineMp4() {
        val b = bundle.value ?: return
        viewModelScope.launch {
            _actionState.value = StudioActionState.Working("Compiling H.264/AAC MP4 sequence...", 0.05f)
            val res = timelineCompiler.compileSequenceToMp4(b.project.title, b.timelineClips) { pct ->
                _actionState.value = StudioActionState.Working("Compiling sequence ${(pct * 100).toInt()}%...", pct)
            }
            res.onSuccess { file ->
                repository.addExportRecord(
                    ExportRecord(
                        id = "exp_${UUID.randomUUID().toString().take(10)}",
                        projectId = projectId,
                        format = ExportFormat.COMPILED_MP4,
                        fileName = file.name,
                        filePath = file.absolutePath,
                        fileSizeBytes = file.length(),
                        statusMessage = "Compiled H.264/AAC MP4 sequence"
                    )
                )
                _actionState.value = StudioActionState.Success("Compiled MP4 saved: ${file.name}")
            }.onFailure { err ->
                _actionState.value = StudioActionState.Error(err.localizedMessage ?: "MP4 compilation failed.")
            }
        }
    }

    fun exportStoryboardPdf() {
        val b = bundle.value ?: return
        viewModelScope.launch {
            _actionState.value = StudioActionState.Working("Rendering Storyboard PDF...")
            pdfExporter.exportStoryboardPdf(b).onSuccess { file ->
                repository.addExportRecord(
                    ExportRecord(
                        id = "exp_${UUID.randomUUID().toString().take(10)}",
                        projectId = projectId,
                        format = ExportFormat.PDF_STORYBOARD,
                        fileName = file.name,
                        filePath = file.absolutePath,
                        fileSizeBytes = file.length(),
                        statusMessage = "Storyboard PDF exported"
                    )
                )
                _actionState.value = StudioActionState.Success("Exported PDF: ${file.name}")
            }.onFailure { err ->
                _actionState.value = StudioActionState.Error(err.localizedMessage ?: "PDF export failed.")
            }
        }
    }

    fun exportImageSequence() {
        val b = bundle.value ?: return
        viewModelScope.launch {
            _actionState.value = StudioActionState.Working("Packaging image sequence ZIP...")
            archiveManager.exportImageSequenceZip(b).onSuccess { file ->
                repository.addExportRecord(
                    ExportRecord(
                        id = "exp_${UUID.randomUUID().toString().take(10)}",
                        projectId = projectId,
                        format = ExportFormat.IMAGE_SEQUENCE,
                        fileName = file.name,
                        filePath = file.absolutePath,
                        fileSizeBytes = file.length(),
                        statusMessage = "Image sequence ZIP exported"
                    )
                )
                _actionState.value = StudioActionState.Success("Exported image sequence: ${file.name}")
            }.onFailure { err ->
                _actionState.value = StudioActionState.Error(err.localizedMessage ?: "Image sequence export failed.")
            }
        }
    }

    fun exportProjectArchive() {
        val b = bundle.value ?: return
        viewModelScope.launch {
            _actionState.value = StudioActionState.Working("Creating StoryForge project archive...")
            archiveManager.exportProjectArchiveZip(b).onSuccess { file ->
                repository.addExportRecord(
                    ExportRecord(
                        id = "exp_${UUID.randomUUID().toString().take(10)}",
                        projectId = projectId,
                        format = ExportFormat.PROJECT_ARCHIVE,
                        fileName = file.name,
                        filePath = file.absolutePath,
                        fileSizeBytes = file.length(),
                        statusMessage = "Full project archive exported"
                    )
                )
                _actionState.value = StudioActionState.Success("Exported archive: ${file.name}")
            }.onFailure { err ->
                _actionState.value = StudioActionState.Error(err.localizedMessage ?: "Archive export failed.")
            }
        }
    }

    fun syncToCloud() {
        viewModelScope.launch {
            _actionState.value = StudioActionState.Working("Syncing project to Firestore cloud...")
            repository.syncProjectToCloud(projectId).onSuccess {
                _actionState.value = StudioActionState.Success("Project synced to cloud.")
            }.onFailure { err ->
                _actionState.value = StudioActionState.Error(err.localizedMessage ?: "Cloud sync failed.")
            }
        }
    }

    fun copyExportToExternalUri(sourcePath: String, destUri: Uri) {
        viewModelScope.launch {
            runCatching {
                val src = File(sourcePath)
                appContext.contentResolver.openOutputStream(destUri)?.use { out ->
                    src.inputStream().use { it.copyTo(out) }
                } ?: error("Cannot write to destination.")
            }.onSuccess {
                _actionState.value = StudioActionState.Success("Saved export to device storage.")
            }.onFailure { err ->
                _actionState.value = StudioActionState.Error(err.localizedMessage ?: "Save failed.")
            }
        }
    }

    companion object {
        fun provideFactory(context: Context, projectId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val c = StoryForgeContainer.getInstance(context)
                StudioViewModel(
                    appContext = context.applicationContext,
                    projectId = projectId,
                    repository = c.repository,
                    providerRegistry = c.providerRegistry,
                    mediaStorage = c.mediaStorage,
                    pdfExporter = c.pdfExporter,
                    archiveManager = c.archiveManager,
                    timelineCompiler = c.timelineCompiler,
                    preferences = c.preferences
                )
            }
        }
    }
}
