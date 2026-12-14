package com.example.ui.walkthrough

import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.example.ai.AudioSynthesisRequest
import com.example.ai.DirectorSuggestion
import com.example.ai.ImageGenerationRequest
import com.example.ai.PromptBuilder
import com.example.ai.ProviderRegistry
import com.example.ai.VideoGenerationRequest
import com.example.core.StudioPreferences
import com.example.data.StoryForgeRepository
import com.example.domain.model.AspectRatioOption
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
import com.example.domain.model.StoryboardFrame
import com.example.media.MediaStorageManager
import com.example.media.ProjectArchiveManager
import com.example.media.StoryboardPdfExporter
import com.example.media.TimelineVideoCompiler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.io.File
import java.util.UUID

@OptIn(UnstableApi::class)
class StudioProductionPipeline(
    private val projectId: String,
    private val repository: StoryForgeRepository,
    private val providerRegistry: ProviderRegistry,
    private val mediaStorage: MediaStorageManager,
    private val pdfExporter: StoryboardPdfExporter,
    private val archiveManager: ProjectArchiveManager,
    private val timelineCompiler: TimelineVideoCompiler,
    private val preferences: StudioPreferences
) {
    suspend fun expandConcept(project: StoryProject, concept: String): Result<StoryProject> {
        if (concept.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter a short concept to expand."))
        }
        val result = providerRegistry.narrativeProvider.expandConceptToStory(
            concept = concept,
            genre = project.genre,
            audience = project.audience,
            targetDurationSec = project.targetDurationSec,
            creativeDirection = project.creativeDirection
        )
        return result.map { expanded ->
            val updated = project.copy(rawStoryText = expanded)
            repository.saveProject(updated)
            updated
        }
    }

    suspend fun analyzeAndGenerateStoryboard(
        project: StoryProject,
        onStatus: (String) -> Unit = {}
    ): Result<ProjectBundle> {
        if (project.rawStoryText.isBlank()) {
            return Result.failure(IllegalStateException("Write or import a story before analyzing."))
        }
        repository.saveProject(project)
        onStatus("Analyzing characters, locations & chronology...")

        val analysisRes = providerRegistry.narrativeProvider.analyzeStory(project)
        val extraction = analysisRes.getOrElse { return Result.failure(it) }

        onStatus("Generating scenes & storyboard shots...")
        val updatedProject = project.copy(
            title = if (project.title.startsWith("Untitled") && extraction.titleSuggestion.isNotBlank()) {
                extraction.titleSuggestion
            } else {
                project.title
            },
            synopsis = extraction.synopsis.ifBlank { project.synopsis },
            analysis = extraction.analysis
        )

        val sbRes = providerRegistry.storyboardProvider.generateStoryboard(updatedProject, extraction)
        val sb = sbRes.getOrElse { return Result.failure(it) }

        repository.saveGeneratedStoryboard(
            project = updatedProject,
            characters = extraction.characters,
            locations = extraction.locations,
            scenes = sb.scenes,
            frames = sb.frames
        )
        val currentSettings = preferences.settings.first()
        if (currentSettings.cloudSyncEnabled && updatedProject.cloudSyncEnabled) {
            runCatching { repository.syncProjectToCloud(projectId) }
        }
        val latest = repository.getProjectBundle(projectId)
            ?: return Result.failure(IllegalStateException("Project disappeared after saving storyboard."))
        return Result.success(latest)
    }

    suspend fun runCreativeDirectorAudit(bundle: ProjectBundle): Result<List<DirectorSuggestion>> {
        if (bundle.scenes.isEmpty()) {
            return Result.failure(IllegalStateException("Generate a storyboard before running Creative Director."))
        }
        return providerRegistry.creativeDirector.auditContinuityAndDirect(
            project = bundle.project,
            characters = bundle.characters,
            locations = bundle.locations,
            scenes = bundle.scenes,
            frames = bundle.frames
        )
    }

    suspend fun generateCharacterReference(
        project: StoryProject,
        character: CharacterProfile,
        providerIdOverride: String? = null
    ): Result<CharacterProfile> {
        val currentSettings = preferences.settings.first()
        val provider = providerRegistry.getImageProvider(providerIdOverride ?: currentSettings.selectedImageProviderId)
        val prompt = buildString {
            append("Character design turnaround portrait sheet on neutral studio backdrop: ")
            append(character.name)
            if (character.ageRange.isNotBlank()) append(", ${character.ageRange}")
            if (character.physicalAppearance.isNotBlank()) append(", ${character.physicalAppearance}")
            if (character.hair.isNotBlank()) append(", hair: ${character.hair}")
            if (character.facialFeatures.isNotBlank()) append(", face: ${character.facialFeatures}")
            if (character.clothing.isNotBlank()) append(", wearing ${character.clothing}")
            if (character.accessories.isNotBlank()) append(", ${character.accessories}")
            append(". Style: ${project.visualStyle.promptDirective}, crisp lighting, clear face")
        }
        val res = provider.generateOrEditImage(
            ImageGenerationRequest(
                frameId = character.id,
                prompt = prompt,
                style = project.visualStyle,
                aspectRatio = AspectRatioOption.RATIO_3_4,
                resolution = ImageResolutionOption.RES_1K
            )
        )
        return res.map { out ->
            val (fullPath, thumbPath) = mediaStorage.saveGeneratedBitmap(out.bitmap, "char_${character.id}")
            out.bitmap.recycle()
            val updated = character.copy(
                canonicalReferencePath = fullPath,
                referenceImagePaths = (listOf(fullPath) + character.referenceImagePaths).distinct(),
                approved = true
            )
            repository.saveCharacter(updated)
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
            updated
        }
    }

    suspend fun generateLocationReference(
        project: StoryProject,
        location: LocationProfile,
        providerIdOverride: String? = null
    ): Result<LocationProfile> {
        val currentSettings = preferences.settings.first()
        val provider = providerRegistry.getImageProvider(providerIdOverride ?: currentSettings.selectedImageProviderId)
        val prompt = "Architectural environment concept plate, no people: " +
            "${PromptBuilder.buildLocationConsistencyBlock(location)}. Style: ${project.visualStyle.promptDirective}"
        val res = provider.generateOrEditImage(
            ImageGenerationRequest(
                frameId = location.id,
                prompt = prompt,
                style = project.visualStyle,
                aspectRatio = project.aspectRatio,
                resolution = ImageResolutionOption.RES_1K
            )
        )
        return res.map { out ->
            val (fullPath, thumbPath) = mediaStorage.saveGeneratedBitmap(out.bitmap, "loc_${location.id}")
            out.bitmap.recycle()
            val updated = location.copy(referenceImagePath = fullPath, approved = true)
            repository.saveLocation(updated)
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
            updated
        }
    }

    suspend fun generateFramePhoto(
        bundle: ProjectBundle,
        frame: StoryboardFrame,
        resolution: ImageResolutionOption = ImageResolutionOption.RES_1K,
        useReferences: Boolean = true,
        editFromApproved: Boolean = false
    ): Result<StoryboardFrame> {
        val currentSettings = preferences.settings.first()
        val providerId = currentSettings.selectedImageProviderId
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

        val chars = bundle.characters.filter { it.id in frame.characterIds }
        val loc = bundle.locations.firstOrNull { it.id == frame.locationId }
        val scene = bundle.scenes.firstOrNull { it.id == frame.sceneId }

        val refBitmaps = if (useReferences) {
            buildList {
                chars.forEach { c ->
                    mediaStorage.loadSampledBitmap(c.canonicalReferencePath, 640)?.let { add(it) }
                }
                loc?.referenceImagePath?.let { p ->
                    mediaStorage.loadSampledBitmap(p, 640)?.let { add(it) }
                }
            }
        } else {
            emptyList()
        }

        val baseBitmap = if (editFromApproved) {
            mediaStorage.loadSampledBitmap(frame.approvedImagePath, 1024)
        } else {
            null
        }

        val prompt = PromptBuilder.buildImagePrompt(bundle.project, frame, scene, chars, loc)

        val res = try {
            imageProvider.generateOrEditImage(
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
        } finally {
            refBitmaps.forEach { it.recycle() }
            baseBitmap?.recycle()
        }

        return res.fold(
            onSuccess = { output ->
                val (fullPath, thumbPath) = mediaStorage.saveGeneratedBitmap(output.bitmap, "frame_${frame.frameNumber}")
                output.bitmap.recycle()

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
                Result.success(updated)
            },
            onFailure = { err ->
                if (err is CancellationException) throw err
                val msg = err.localizedMessage ?: "Photo generation failed."
                Log.e("StudioPipeline", "Photo generation error", err)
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
                Result.failure(err)
            }
        )
    }

    suspend fun synthesizeFrameNarration(
        frame: StoryboardFrame,
        textOverride: String? = null
    ): Result<StoryboardFrame> {
        val text = (textOverride ?: frame.dialogueOrNarration).ifBlank { frame.shotDescription }
        if (text.isBlank()) {
            return Result.failure(IllegalArgumentException("No dialogue or narration text on frame ${frame.frameNumber}."))
        }
        val currentSettings = preferences.settings.first()
        val audioProvider = providerRegistry.getAudioProvider(currentSettings.selectedAudioProviderId)
        return audioProvider.synthesizeSpeech(AudioSynthesisRequest(id = frame.id, text = text)).map { out ->
            val updated = frame.copy(audioPath = out.filePath)
            repository.saveFrame(updated)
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
            updated
        }
    }

    suspend fun generateFrameVideo(
        bundle: ProjectBundle,
        frame: StoryboardFrame,
        providerIdOverride: String? = null,
        durationSec: Int = frame.durationSec,
        motionIntensity: Float = 0.5f,
        characterMotion: String = "",
        environmentMotion: String = "",
        endFramePath: String? = null,
        onProgress: (String, Float) -> Unit = { _, _ -> }
    ): Result<StoryboardFrame> {
        val currentSettings = preferences.settings.first()
        val providerId = providerIdOverride ?: currentSettings.selectedVideoProviderId
        val videoProvider = providerRegistry.getVideoProvider(providerId)

        val chars = bundle.characters.filter { it.id in frame.characterIds }
        val loc = bundle.locations.firstOrNull { it.id == frame.locationId }
        val scene = bundle.scenes.firstOrNull { it.id == frame.sceneId }
        val prompt = PromptBuilder.buildVideoPrompt(
            bundle.project, frame, scene, chars, loc, motionIntensity, characterMotion, environmentMotion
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

        var latestFrame = frame
        var failure: Throwable? = null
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
                    latestFrame = latestFrame.copy(videoStatus = update.status, lastError = null)
                    repository.saveFrame(latestFrame)
                    onProgress(update.message, update.progress)
                }
                GenerationStatus.COMPLETED -> {
                    val path = update.outputVideoPath
                    latestFrame = latestFrame.copy(
                        videoClipPath = path,
                        videoStatus = GenerationStatus.COMPLETED,
                        lastError = null
                    )
                    repository.saveFrame(latestFrame)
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
                }
                GenerationStatus.FAILED, GenerationStatus.CANCELLED -> {
                    val errText = update.errorMessage ?: update.message
                    latestFrame = latestFrame.copy(videoStatus = update.status, lastError = errText)
                    repository.saveFrame(latestFrame)
                    failure = IllegalStateException(errText)
                }
                GenerationStatus.IDLE -> Unit
            }
        }
        return failure?.let { Result.failure(it) } ?: Result.success(latestFrame)
    }

    suspend fun compileTimelineMp4(
        bundle: ProjectBundle,
        onProgress: (Float) -> Unit = {}
    ): Result<File> {
        val res = timelineCompiler.compileSequenceToMp4(bundle.project.title, bundle.timelineClips, onProgress)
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
        }
        return res
    }

    suspend fun exportStoryboardPdf(bundle: ProjectBundle): Result<File> =
        pdfExporter.exportStoryboardPdf(bundle).onSuccess { file ->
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
        }

    suspend fun exportImageSequence(bundle: ProjectBundle): Result<File> =
        archiveManager.exportImageSequenceZip(bundle).onSuccess { file ->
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
        }

    suspend fun exportProjectArchive(bundle: ProjectBundle): Result<File> =
        archiveManager.exportProjectArchiveZip(bundle).onSuccess { file ->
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
        }
}
