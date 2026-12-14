package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.util.UnstableApi
import com.example.ai.DirectorSuggestion
import com.example.ai.ProviderCapability
import com.example.ai.ProviderRegistry
import com.example.core.StudioPreferences
import com.example.core.StudioSettings
import com.example.data.StoryForgeRepository
import com.example.di.StoryForgeContainer
import com.example.domain.model.CharacterProfile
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
import com.example.ui.walkthrough.StudioProductionPipeline
import com.example.ui.walkthrough.WALKTHROUGH_SAMPLE_CONCEPTS
import com.example.ui.walkthrough.WalkthroughConfig
import com.example.ui.walkthrough.WalkthroughPipelineRunner
import com.example.ui.walkthrough.WalkthroughSampleConcept
import com.example.ui.walkthrough.WalkthroughStage
import com.example.ui.walkthrough.WalkthroughStageState
import com.example.ui.walkthrough.WalkthroughStageStatus
import com.example.ui.walkthrough.WalkthroughUiState
import com.example.workers.StoryboardBatchWorker
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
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
    pdfExporter: StoryboardPdfExporter,
    archiveManager: ProjectArchiveManager,
    timelineCompiler: TimelineVideoCompiler,
    private val preferences: StudioPreferences
) : ViewModel() {

    private val pipeline = StudioProductionPipeline(
        projectId = projectId,
        repository = repository,
        providerRegistry = providerRegistry,
        mediaStorage = mediaStorage,
        pdfExporter = pdfExporter,
        archiveManager = archiveManager,
        timelineCompiler = timelineCompiler,
        preferences = preferences
    )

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

    private val _walkthroughState = MutableStateFlow(WalkthroughUiState())
    val walkthroughState: StateFlow<WalkthroughUiState> = _walkthroughState.asStateFlow()

    private val walkthroughRunner = WalkthroughPipelineRunner(
        projectId = projectId,
        repository = repository,
        pipeline = pipeline,
        preferences = preferences,
        uiState = _walkthroughState,
        onDirectorSuggestions = { _directorSuggestions.value = it }
    )

    private val activeVideoJobs = mutableMapOf<String, Job>()
    private var walkthroughJob: Job? = null

    fun clearActionState() {
        _actionState.value = StudioActionState.Idle
    }

    // Live Walkthrough Orchestration Controls
    fun updateWalkthroughConcept(concept: String) {
        _walkthroughState.update { it.copy(conceptInput = concept) }
    }

    fun updateWalkthroughConfig(transform: (WalkthroughConfig) -> WalkthroughConfig) {
        _walkthroughState.update { it.copy(config = transform(it.config)) }
    }

    fun setExpandedWalkthroughStage(stage: WalkthroughStage) {
        _walkthroughState.update { it.copy(expandedStage = stage) }
    }

    fun dismissWalkthroughBanner() {
        _walkthroughState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun applySampleConcept(sample: WalkthroughSampleConcept) {
        val current = bundle.value?.project ?: return
        _walkthroughState.update {
            it.copy(
                conceptInput = sample.concept,
                stageOverrides = emptyMap(),
                statusMessage = "Loaded sample concept: ${sample.label}",
                errorMessage = null
            )
        }
        viewModelScope.launch {
            repository.saveProject(
                current.copy(
                    title = if (current.title.startsWith("Untitled")) sample.title else current.title,
                    genre = sample.genre,
                    creativeDirection = sample.creativeDirection,
                    synopsis = sample.concept
                )
            )
        }
    }

    fun loadDefaultSampleIfEmpty() {
        val sample = WALKTHROUGH_SAMPLE_CONCEPTS.first()
        applySampleConcept(sample)
    }

    fun estimateWalkthroughImageCount(): Int =
        walkthroughRunner.estimatePaidImageCount(bundle.value, _walkthroughState.value.config)

    fun setSelectedImageProvider(providerId: String) {
        viewModelScope.launch {
            preferences.setSelectedImageProvider(providerId)
        }
    }

    fun estimateWalkthroughImageCostUsd(): Double =
        walkthroughRunner.estimateCostUsd(
            bundle = bundle.value,
            config = _walkthroughState.value.config,
            capabilities = capabilities.value,
            selectedImageProviderId = settings.value.selectedImageProviderId
        )

    fun startLiveWalkthrough(fromStage: WalkthroughStage = WalkthroughStage.CONCEPT) {
        walkthroughJob?.cancel()
        walkthroughJob = viewModelScope.launch {
            walkthroughRunner.runFullPipeline(fromStage)
        }
    }

    fun runWalkthroughStage(stage: WalkthroughStage, forceReRun: Boolean = true) {
        walkthroughJob?.cancel()
        walkthroughJob = viewModelScope.launch {
            walkthroughRunner.runSingleStage(stage, forceReRun)
        }
    }

    fun skipWalkthroughStageAndContinue(stage: WalkthroughStage) {
        _walkthroughState.update { current ->
            current.copy(
                errorMessage = null,
                stageOverrides = current.stageOverrides + (
                    stage to WalkthroughStageState(stage, WalkthroughStageStatus.SKIPPED, "Skipped by user")
                )
            )
        }
        val next = WalkthroughStage.entries.firstOrNull { it.stepNumber == stage.stepNumber + 1 }
        if (next != null) {
            startLiveWalkthrough(fromStage = next)
        }
    }

    fun stopLiveWalkthrough() {
        walkthroughJob?.cancel()
        walkthroughJob = null
    }

    // Standard Studio Actions (shared with StudioProductionPipeline)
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
        viewModelScope.launch {
            _actionState.value = StudioActionState.Working("Expanding concept into screenplay...")
            pipeline.expandConcept(proj, concept).onSuccess {
                _actionState.value = StudioActionState.Success("Concept expanded into story editor.")
            }.onFailure { err ->
                _actionState.value = StudioActionState.Error(err.localizedMessage ?: "Expansion failed.")
            }
        }
    }

    fun analyzeAndGenerateStoryboard(projectOverride: StoryProject? = null) {
        val proj = projectOverride ?: bundle.value?.project ?: return
        viewModelScope.launch {
            _actionState.value = StudioActionState.Working("Analyzing characters, locations & chronology...")
            pipeline.analyzeAndGenerateStoryboard(proj) { status ->
                _actionState.value = StudioActionState.Working(status)
            }.onSuccess { updated ->
                _actionState.value = StudioActionState.Success(
                    "Generated ${updated.scenes.size} scenes and ${updated.frames.size} storyboard frames."
                )
            }.onFailure { err ->
                _actionState.value = StudioActionState.Error(err.localizedMessage ?: "Storyboard generation failed.")
            }
        }
    }

    fun runCreativeDirectorAudit() {
        val b = bundle.value ?: return
        viewModelScope.launch {
            _actionState.value = StudioActionState.Working("Creative Director reviewing continuity & framing...")
            pipeline.runCreativeDirectorAudit(b).onSuccess { suggestions ->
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
            _actionState.value = StudioActionState.Working("Generating photograph for Frame ${frame.frameNumber} (30–60s)...")
            pipeline.generateFramePhoto(b, frame, resolution, useReferences, editFromApproved)
                .onSuccess {
                    _actionState.value = StudioActionState.Success(
                        if (frame.imageApproved) "Saved new alternative composition without overwriting approved frame."
                        else "Photograph generated for Frame ${frame.frameNumber}."
                    )
                }
                .onFailure { err ->
                    _actionState.value = StudioActionState.Error(err.localizedMessage ?: "Photo generation failed.")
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
        activeVideoJobs[frame.id]?.cancel()
        val job = viewModelScope.launch {
            pipeline.generateFrameVideo(
                bundle = b,
                frame = frame,
                providerIdOverride = providerIdOverride,
                durationSec = durationSec,
                motionIntensity = motionIntensity,
                characterMotion = characterMotion,
                environmentMotion = environmentMotion,
                endFramePath = endFramePath
            ) { msg, pct ->
                _actionState.value = StudioActionState.Working(msg, pct)
            }.onSuccess {
                _actionState.value = StudioActionState.Success("Video clip ready for Frame ${frame.frameNumber}.")
            }.onFailure { err ->
                _actionState.value = StudioActionState.Error(err.localizedMessage ?: "Video generation failed.")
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
        viewModelScope.launch {
            _actionState.value = StudioActionState.Working("Synthesizing audio narration...")
            pipeline.synthesizeFrameNarration(frame, textOverride).onSuccess {
                _actionState.value = StudioActionState.Success("Audio track synthesized.")
            }.onFailure { err ->
                _actionState.value = StudioActionState.Error(err.localizedMessage ?: "Audio synthesis failed.")
            }
        }
    }

    fun saveCharacter(character: CharacterProfile) {
        viewModelScope.launch { repository.saveCharacter(character) }
    }

    fun addNewCharacter(name: String, appearance: String, clothing: String) {
        viewModelScope.launch {
            repository.saveCharacter(
                CharacterProfile(
                    id = "char_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                    projectId = projectId,
                    name = name.ifBlank { "New Character" },
                    physicalAppearance = appearance,
                    clothing = clothing
                )
            )
        }
    }

    fun generateCharacterReference(character: CharacterProfile) {
        val proj = bundle.value?.project ?: return
        viewModelScope.launch {
            _actionState.value = StudioActionState.Working("Generating character reference sheet for ${character.name}...")
            pipeline.generateCharacterReference(proj, character).onSuccess {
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
            pipeline.generateLocationReference(proj, location).onSuccess {
                _actionState.value = StudioActionState.Success("Location reference plate saved for ${location.name}.")
            }.onFailure { err ->
                _actionState.value = StudioActionState.Error(err.localizedMessage ?: "Location reference failed.")
            }
        }
    }

    fun uploadLocationReference(location: LocationProfile, uri: Uri) {
        viewModelScope.launch {
            val saved = mediaStorage.importImageFromUri(uri, "loc_${location.id}")
            if (saved != null) {
                val (fullPath, thumbPath) = saved
                repository.saveLocation(
                    location.copy(
                        referenceImagePath = fullPath,
                        approved = true
                    )
                )
                repository.recordMediaAsset(
                    MediaAsset(
                        id = "asset_${UUID.randomUUID().toString().take(10)}",
                        projectId = projectId,
                        locationId = location.id,
                        assetType = MediaAssetType.REFERENCE,
                        filePath = fullPath,
                        thumbnailPath = thumbPath,
                        promptUsed = "Uploaded location reference",
                        providerId = "user_upload",
                        approved = true
                    )
                )
                _actionState.value = StudioActionState.Success("Uploaded location reference for ${location.name}.")
            } else {
                _actionState.value = StudioActionState.Error("Unable to decode selected image.")
            }
        }
    }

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
            pipeline.compileTimelineMp4(b) { pct ->
                _actionState.value = StudioActionState.Working("Compiling sequence ${(pct * 100).toInt()}%...", pct)
            }.onSuccess { file ->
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
            pipeline.exportStoryboardPdf(b).onSuccess { file ->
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
            pipeline.exportImageSequence(b).onSuccess { file ->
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
            pipeline.exportProjectArchive(b).onSuccess { file ->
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
