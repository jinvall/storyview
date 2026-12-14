package com.example.ui.walkthrough

import com.example.ai.DirectorSuggestion
import com.example.ai.ProviderCapability
import com.example.core.StudioPreferences
import com.example.data.StoryForgeRepository
import com.example.domain.model.ExportFormat
import com.example.domain.model.ProjectBundle
import com.example.domain.model.StoryProject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import java.io.File

class WalkthroughPipelineRunner(
    private val projectId: String,
    private val repository: StoryForgeRepository,
    private val pipeline: StudioProductionPipeline,
    private val preferences: StudioPreferences,
    private val uiState: MutableStateFlow<WalkthroughUiState>,
    private val onDirectorSuggestions: (List<DirectorSuggestion>) -> Unit
) {
    fun estimatePaidImageCount(bundle: ProjectBundle?, config: WalkthroughConfig): Int {
        if (bundle == null) return 0
        var count = 0
        if (config.generateCastAndLocationRefs) {
            val missingChars = bundle.characters.count { it.canonicalReferencePath.isNullOrBlank() }
            val missingLocs = bundle.locations.count { it.referenceImagePath.isNullOrBlank() }
            // Estimate at least 2 cast/location plates if breakdown hasn't run yet
            count += if (bundle.characters.isEmpty() && bundle.locations.isEmpty()) 2 else (missingChars + missingLocs)
        }
        if (config.generateShotPhotos) {
            val missingShots = if (bundle.frames.isEmpty()) {
                (bundle.project.frameGranularity * 2).coerceIn(2, 8)
            } else {
                bundle.frames.count { it.approvedImagePath.isNullOrBlank() || !File(it.approvedImagePath).exists() }
            }
            count += if (config.limitShotPhotosToFour) missingShots.coerceAtMost(4) else missingShots
        }
        return count
    }

    fun estimateCostUsd(
        bundle: ProjectBundle?,
        config: WalkthroughConfig,
        capabilities: List<ProviderCapability>,
        selectedImageProviderId: String
    ): Double {
        val cap = capabilities.firstOrNull { it.id == selectedImageProviderId }
        val unit = cap?.estimatedCostPerUnitUsd ?: 0.03
        return estimatePaidImageCount(bundle, config) * unit
    }

    suspend fun runFullPipeline(fromStage: WalkthroughStage = WalkthroughStage.CONCEPT) {
        uiState.update {
            it.copy(
                isRunning = true,
                errorMessage = null,
                statusMessage = "Running live production pipeline..."
            )
        }
        try {
            val stages = WalkthroughStage.entries.dropWhile { it.stepNumber < fromStage.stepNumber }
            for (stage in stages) {
                val ok = executeStage(stage, forceReRun = false)
                if (!ok) {
                    uiState.update {
                        it.copy(
                            isRunning = false,
                            activeStage = stage,
                            expandedStage = stage
                        )
                    }
                    return
                }
            }
            uiState.update {
                it.copy(
                    isRunning = false,
                    activeStage = null,
                    expandedStage = WalkthroughStage.FINAL_EXPORT,
                    statusMessage = "Live production complete! All exports are ready below."
                )
            }
        } catch (e: CancellationException) {
            val current = uiState.value.activeStage
            uiState.update { state ->
                val updatedMap = if (current != null && state.stageOverrides[current]?.status == WalkthroughStageStatus.RUNNING) {
                    state.stageOverrides + (current to WalkthroughStageState(current, WalkthroughStageStatus.PENDING, "Stopped by user"))
                } else {
                    state.stageOverrides
                }
                state.copy(
                    isRunning = false,
                    activeStage = null,
                    stageOverrides = updatedMap,
                    statusMessage = "Walkthrough paused."
                )
            }
            throw e
        }
    }

    suspend fun runSingleStage(stage: WalkthroughStage, forceReRun: Boolean = true) {
        uiState.update {
            it.copy(
                isRunning = true,
                errorMessage = null,
                expandedStage = stage
            )
        }
        try {
            val ok = executeStage(stage, forceReRun = forceReRun)
            if (ok) {
                val next = WalkthroughStage.entries.firstOrNull { it.stepNumber == stage.stepNumber + 1 }
                uiState.update {
                    it.copy(
                        isRunning = false,
                        activeStage = null,
                        expandedStage = next ?: stage,
                        statusMessage = "${stage.shortLabel} stage completed."
                    )
                }
            } else {
                uiState.update {
                    it.copy(
                        isRunning = false,
                        activeStage = stage,
                        expandedStage = stage
                    )
                }
            }
        } catch (e: CancellationException) {
            uiState.update {
                it.copy(
                    isRunning = false,
                    activeStage = null,
                    statusMessage = "Stage stopped."
                )
            }
            throw e
        }
    }

    private fun updateStage(stage: WalkthroughStage, state: WalkthroughStageState) {
        uiState.update { current ->
            current.copy(
                activeStage = if (state.status == WalkthroughStageStatus.RUNNING) stage else current.activeStage,
                expandedStage = if (state.status == WalkthroughStageStatus.RUNNING || state.status == WalkthroughStageStatus.FAILED) stage else current.expandedStage,
                stageOverrides = current.stageOverrides + (stage to state),
                errorMessage = state.error ?: current.errorMessage
            )
        }
    }

    private suspend fun executeStage(stage: WalkthroughStage, forceReRun: Boolean): Boolean {
        val bundle = repository.getProjectBundle(projectId) ?: run {
            updateStage(stage, WalkthroughStageState(stage, WalkthroughStageStatus.FAILED, error = "Project not found."))
            return false
        }
        val stateSnapshot = uiState.value
        val config = stateSnapshot.config

        return when (stage) {
            WalkthroughStage.CONCEPT -> runConceptStage(bundle.project, stateSnapshot.conceptInput)
            WalkthroughStage.STORY_EXPANSION -> runStoryExpansionStage(bundle.project, stateSnapshot.conceptInput, forceReRun)
            WalkthroughStage.STORYBOARD_BREAKDOWN -> runStoryboardBreakdownStage(bundle, config, forceReRun)
            WalkthroughStage.CAST_AND_WORLD_REFS -> runCastAndWorldStage(bundle, config, forceReRun)
            WalkthroughStage.FRAME_PHOTOGRAPHY -> runFramePhotographyStage(bundle, config, forceReRun)
            WalkthroughStage.AUDIO_AND_MOTION -> runAudioAndMotionStage(bundle, config, forceReRun)
            WalkthroughStage.TIMELINE_COMPILATION -> runTimelineCompilationStage(bundle, config, forceReRun)
            WalkthroughStage.FINAL_EXPORT -> runFinalExportStage(bundle, config)
        }
    }

    private suspend fun runConceptStage(project: StoryProject, conceptInput: String): Boolean {
        updateStage(
            WalkthroughStage.CONCEPT,
            WalkthroughStageState(WalkthroughStage.CONCEPT, WalkthroughStageStatus.RUNNING, "Validating concept & production spec...", progress = 0.5f)
        )
        if (conceptInput.isBlank() && project.rawStoryText.isBlank()) {
            updateStage(
                WalkthroughStage.CONCEPT,
                WalkthroughStageState(
                    WalkthroughStage.CONCEPT,
                    WalkthroughStageStatus.FAILED,
                    error = "Enter a story concept or pick a sample logline to start the live walkthrough."
                )
            )
            return false
        }
        val updated = if (project.synopsis.isBlank() && conceptInput.isNotBlank()) {
            project.copy(synopsis = conceptInput.trim())
        } else {
            project
        }
        repository.saveProject(updated)
        updateStage(
            WalkthroughStage.CONCEPT,
            WalkthroughStageState(
                WalkthroughStage.CONCEPT,
                WalkthroughStageStatus.COMPLETED,
                "${updated.genre} • ${updated.visualStyle.displayName} • ${updated.aspectRatio.label}",
                progress = 1f
            )
        )
        return true
    }

    private suspend fun runStoryExpansionStage(
        project: StoryProject,
        conceptInput: String,
        forceReRun: Boolean
    ): Boolean {
        if (!forceReRun && project.rawStoryText.isNotBlank()) {
            val words = project.rawStoryText.trim().split(Regex("\\s+")).size
            updateStage(
                WalkthroughStage.STORY_EXPANSION,
                WalkthroughStageState(
                    WalkthroughStage.STORY_EXPANSION,
                    WalkthroughStageStatus.COMPLETED,
                    "Screenplay ready ($words words)",
                    progress = 1f
                )
            )
            return true
        }
        val effectiveConcept = conceptInput.ifBlank { project.synopsis }.ifBlank { project.title }
        updateStage(
            WalkthroughStage.STORY_EXPANSION,
            WalkthroughStageState(
                WalkthroughStage.STORY_EXPANSION,
                WalkthroughStageStatus.RUNNING,
                "Expanding concept into formatted scenes & dialogue via Gemini...",
                progress = 0.35f
            )
        )
        val res = pipeline.expandConcept(project, effectiveConcept)
        return res.fold(
            onSuccess = { expandedProj ->
                val words = expandedProj.rawStoryText.trim().split(Regex("\\s+")).size
                updateStage(
                    WalkthroughStage.STORY_EXPANSION,
                    WalkthroughStageState(
                        WalkthroughStage.STORY_EXPANSION,
                        WalkthroughStageStatus.COMPLETED,
                        "Expanded screenplay ($words words)",
                        progress = 1f
                    )
                )
                true
            },
            onFailure = { err ->
                if (err is CancellationException) throw err
                updateStage(
                    WalkthroughStage.STORY_EXPANSION,
                    WalkthroughStageState(
                        WalkthroughStage.STORY_EXPANSION,
                        WalkthroughStageStatus.FAILED,
                        error = err.localizedMessage ?: "Concept expansion failed."
                    )
                )
                false
            }
        )
    }

    private suspend fun runStoryboardBreakdownStage(
        initialBundle: ProjectBundle,
        config: WalkthroughConfig,
        forceReRun: Boolean
    ): Boolean {
        val fresh = repository.getProjectBundle(projectId) ?: initialBundle
        if (!forceReRun && fresh.scenes.isNotEmpty() && fresh.frames.isNotEmpty()) {
            updateStage(
                WalkthroughStage.STORYBOARD_BREAKDOWN,
                WalkthroughStageState(
                    WalkthroughStage.STORYBOARD_BREAKDOWN,
                    WalkthroughStageStatus.COMPLETED,
                    "${fresh.scenes.size} scenes • ${fresh.frames.size} shots ready",
                    progress = 1f
                )
            )
            return true
        }
        updateStage(
            WalkthroughStage.STORYBOARD_BREAKDOWN,
            WalkthroughStageState(
                WalkthroughStage.STORYBOARD_BREAKDOWN,
                WalkthroughStageStatus.RUNNING,
                "Analyzing cast, locations & chronology...",
                progress = 0.25f
            )
        )
        val res = pipeline.analyzeAndGenerateStoryboard(fresh.project) { msg ->
            val pct = if (msg.contains("storyboard", ignoreCase = true)) 0.65f else 0.35f
            updateStage(
                WalkthroughStage.STORYBOARD_BREAKDOWN,
                WalkthroughStageState(WalkthroughStage.STORYBOARD_BREAKDOWN, WalkthroughStageStatus.RUNNING, msg, progress = pct)
            )
        }
        return res.fold(
            onSuccess = { latest ->
                if (config.runDirectorAudit) {
                    updateStage(
                        WalkthroughStage.STORYBOARD_BREAKDOWN,
                        WalkthroughStageState(
                            WalkthroughStage.STORYBOARD_BREAKDOWN,
                            WalkthroughStageStatus.RUNNING,
                            "Running Creative Director continuity audit...",
                            progress = 0.88f
                        )
                    )
                    pipeline.runCreativeDirectorAudit(latest).onSuccess { suggestions ->
                        onDirectorSuggestions(suggestions)
                    }
                }
                updateStage(
                    WalkthroughStage.STORYBOARD_BREAKDOWN,
                    WalkthroughStageState(
                        WalkthroughStage.STORYBOARD_BREAKDOWN,
                        WalkthroughStageStatus.COMPLETED,
                        "${latest.scenes.size} scenes • ${latest.frames.size} shots • ${latest.characters.size} cast • ${latest.locations.size} sets",
                        progress = 1f
                    )
                )
                true
            },
            onFailure = { err ->
                if (err is CancellationException) throw err
                updateStage(
                    WalkthroughStage.STORYBOARD_BREAKDOWN,
                    WalkthroughStageState(
                        WalkthroughStage.STORYBOARD_BREAKDOWN,
                        WalkthroughStageStatus.FAILED,
                        error = err.localizedMessage ?: "Storyboard breakdown failed."
                    )
                )
                false
            }
        )
    }

    private suspend fun runCastAndWorldStage(
        initialBundle: ProjectBundle,
        config: WalkthroughConfig,
        forceReRun: Boolean
    ): Boolean {
        if (!config.generateCastAndLocationRefs) {
            updateStage(
                WalkthroughStage.CAST_AND_WORLD_REFS,
                WalkthroughStageState(WalkthroughStage.CAST_AND_WORLD_REFS, WalkthroughStageStatus.SKIPPED, "Skipped by configuration")
            )
            return true
        }
        val fresh = repository.getProjectBundle(projectId) ?: initialBundle
        val targetChars = if (forceReRun) fresh.characters else fresh.characters.filter { it.canonicalReferencePath.isNullOrBlank() }
        val targetLocs = if (forceReRun) fresh.locations else fresh.locations.filter { it.referenceImagePath.isNullOrBlank() }
        val total = targetChars.size + targetLocs.size
        if (total == 0) {
            val totalExisting = fresh.characters.size + fresh.locations.size
            updateStage(
                WalkthroughStage.CAST_AND_WORLD_REFS,
                WalkthroughStageState(
                    WalkthroughStage.CAST_AND_WORLD_REFS,
                    WalkthroughStageStatus.COMPLETED,
                    if (totalExisting == 0) "No cast or locations extracted" else "$totalExisting/$totalExisting references ready",
                    progress = 1f
                )
            )
            return true
        }
        var done = 0
        for (char in targetChars) {
            updateStage(
                WalkthroughStage.CAST_AND_WORLD_REFS,
                WalkthroughStageState(
                    WalkthroughStage.CAST_AND_WORLD_REFS,
                    WalkthroughStageStatus.RUNNING,
                    "Portrait ${done + 1}/$total: ${char.name}...",
                    progress = done.toFloat() / total.toFloat()
                )
            )
            val res = pipeline.generateCharacterReference(fresh.project, char)
            if (res.isFailure) {
                val err = res.exceptionOrNull()
                if (err is CancellationException) throw err
                updateStage(
                    WalkthroughStage.CAST_AND_WORLD_REFS,
                    WalkthroughStageState(
                        WalkthroughStage.CAST_AND_WORLD_REFS,
                        WalkthroughStageStatus.FAILED,
                        detail = "Completed $done/$total before error",
                        error = err?.localizedMessage ?: "Failed generating portrait for ${char.name}"
                    )
                )
                return false
            }
            done++
        }
        for (loc in targetLocs) {
            updateStage(
                WalkthroughStage.CAST_AND_WORLD_REFS,
                WalkthroughStageState(
                    WalkthroughStage.CAST_AND_WORLD_REFS,
                    WalkthroughStageStatus.RUNNING,
                    "Environment plate ${done + 1}/$total: ${loc.name}...",
                    progress = done.toFloat() / total.toFloat()
                )
            )
            val res = pipeline.generateLocationReference(fresh.project, loc)
            if (res.isFailure) {
                val err = res.exceptionOrNull()
                if (err is CancellationException) throw err
                updateStage(
                    WalkthroughStage.CAST_AND_WORLD_REFS,
                    WalkthroughStageState(
                        WalkthroughStage.CAST_AND_WORLD_REFS,
                        WalkthroughStageStatus.FAILED,
                        detail = "Completed $done/$total before error",
                        error = err?.localizedMessage ?: "Failed generating plate for ${loc.name}"
                    )
                )
                return false
            }
            done++
        }
        updateStage(
            WalkthroughStage.CAST_AND_WORLD_REFS,
            WalkthroughStageState(
                WalkthroughStage.CAST_AND_WORLD_REFS,
                WalkthroughStageStatus.COMPLETED,
                "${fresh.characters.size} character & ${fresh.locations.size} set references locked",
                progress = 1f
            )
        )
        return true
    }

    private suspend fun runFramePhotographyStage(
        initialBundle: ProjectBundle,
        config: WalkthroughConfig,
        forceReRun: Boolean
    ): Boolean {
        if (!config.generateShotPhotos) {
            updateStage(
                WalkthroughStage.FRAME_PHOTOGRAPHY,
                WalkthroughStageState(WalkthroughStage.FRAME_PHOTOGRAPHY, WalkthroughStageStatus.SKIPPED, "Skipped by configuration")
            )
            return true
        }
        val fresh = repository.getProjectBundle(projectId) ?: initialBundle
        if (fresh.frames.isEmpty()) {
            updateStage(
                WalkthroughStage.FRAME_PHOTOGRAPHY,
                WalkthroughStageState(WalkthroughStage.FRAME_PHOTOGRAPHY, WalkthroughStageStatus.FAILED, error = "Generate storyboard shots first.")
            )
            return false
        }
        val candidateList = if (forceReRun) {
            fresh.frames
        } else {
            fresh.frames.filter { it.approvedImagePath.isNullOrBlank() || !File(it.approvedImagePath).exists() }
        }
        val targetFrames = if (config.limitShotPhotosToFour) candidateList.take(4) else candidateList
        if (targetFrames.isEmpty()) {
            updateStage(
                WalkthroughStage.FRAME_PHOTOGRAPHY,
                WalkthroughStageState(
                    WalkthroughStage.FRAME_PHOTOGRAPHY,
                    WalkthroughStageStatus.COMPLETED,
                    "${fresh.frames.size} shot photographs ready",
                    progress = 1f
                )
            )
            return true
        }
        targetFrames.forEachIndexed { idx, frame ->
            updateStage(
                WalkthroughStage.FRAME_PHOTOGRAPHY,
                WalkthroughStageState(
                    WalkthroughStage.FRAME_PHOTOGRAPHY,
                    WalkthroughStageStatus.RUNNING,
                    "Shooting frame ${idx + 1}/${targetFrames.size}: ${frame.shotTitle}...",
                    progress = idx.toFloat() / targetFrames.size.toFloat()
                )
            )
            val latestBundle = repository.getProjectBundle(projectId) ?: fresh
            val res = pipeline.generateFramePhoto(latestBundle, frame, useReferences = true)
            if (res.isFailure) {
                val err = res.exceptionOrNull()
                if (err is CancellationException) throw err
                updateStage(
                    WalkthroughStage.FRAME_PHOTOGRAPHY,
                    WalkthroughStageState(
                        WalkthroughStage.FRAME_PHOTOGRAPHY,
                        WalkthroughStageStatus.FAILED,
                        detail = "Photographed $idx/${targetFrames.size} shots",
                        error = err?.localizedMessage ?: "Failed generating Frame ${frame.frameNumber}"
                    )
                )
                return false
            }
        }
        val updatedCount = repository.getProjectBundle(projectId)?.frames?.count {
            !it.approvedImagePath.isNullOrBlank() && File(it.approvedImagePath).exists()
        } ?: targetFrames.size
        updateStage(
            WalkthroughStage.FRAME_PHOTOGRAPHY,
            WalkthroughStageState(
                WalkthroughStage.FRAME_PHOTOGRAPHY,
                WalkthroughStageStatus.COMPLETED,
                "$updatedCount/${fresh.frames.size} storyboard frames photographed",
                progress = 1f
            )
        )
        return true
    }

    private suspend fun runAudioAndMotionStage(
        initialBundle: ProjectBundle,
        config: WalkthroughConfig,
        forceReRun: Boolean
    ): Boolean {
        if (!config.generateNarrationAudio && !config.generateMotionClips) {
            updateStage(
                WalkthroughStage.AUDIO_AND_MOTION,
                WalkthroughStageState(WalkthroughStage.AUDIO_AND_MOTION, WalkthroughStageStatus.SKIPPED, "Skipped by configuration")
            )
            return true
        }
        val fresh = repository.getProjectBundle(projectId) ?: initialBundle
        if (fresh.frames.isEmpty()) {
            updateStage(
                WalkthroughStage.AUDIO_AND_MOTION,
                WalkthroughStageState(WalkthroughStage.AUDIO_AND_MOTION, WalkthroughStageStatus.FAILED, error = "No storyboard frames found.")
            )
            return false
        }

        val audioTargets = if (config.generateNarrationAudio) {
            fresh.frames.filter { frame ->
                val hasText = frame.dialogueOrNarration.isNotBlank() || frame.shotDescription.isNotBlank()
                val missing = forceReRun || frame.audioPath.isNullOrBlank() || !File(frame.audioPath).exists()
                hasText && missing
            }
        } else emptyList()

        val videoTargets = if (config.generateMotionClips) {
            fresh.frames.filter { frame ->
                val img = frame.approvedImagePath ?: frame.candidateImagePaths.firstOrNull()
                val hasImage = !img.isNullOrBlank() && File(img).exists()
                val missing = forceReRun || frame.videoClipPath.isNullOrBlank() || !File(frame.videoClipPath).exists()
                hasImage && missing
            }
        } else emptyList()

        val totalWork = audioTargets.size + videoTargets.size
        if (totalWork == 0) {
            val audioReady = fresh.frames.count { !it.audioPath.isNullOrBlank() && File(it.audioPath).exists() }
            val videoReady = fresh.frames.count { !it.videoClipPath.isNullOrBlank() && File(it.videoClipPath).exists() }
            updateStage(
                WalkthroughStage.AUDIO_AND_MOTION,
                WalkthroughStageState(
                    WalkthroughStage.AUDIO_AND_MOTION,
                    WalkthroughStageStatus.COMPLETED,
                    "$audioReady audio cues • $videoReady motion clips ready",
                    progress = 1f
                )
            )
            return true
        }

        var done = 0
        for (frame in audioTargets) {
            updateStage(
                WalkthroughStage.AUDIO_AND_MOTION,
                WalkthroughStageState(
                    WalkthroughStage.AUDIO_AND_MOTION,
                    WalkthroughStageStatus.RUNNING,
                    "Synthesizing narration for Shot ${frame.frameNumber}...",
                    progress = done.toFloat() / totalWork.toFloat()
                )
            )
            val res = pipeline.synthesizeFrameNarration(frame)
            if (res.isFailure) {
                val err = res.exceptionOrNull()
                if (err is CancellationException) throw err
                // Continue non-fatally if TTS unavailable on headless env, or fail if user explicitly needs it?
                // Surface error cleanly so user sees real diagnostics and can retry or skip.
                updateStage(
                    WalkthroughStage.AUDIO_AND_MOTION,
                    WalkthroughStageState(
                        WalkthroughStage.AUDIO_AND_MOTION,
                        WalkthroughStageStatus.FAILED,
                        detail = "Completed $done/$totalWork audio & motion tasks",
                        error = err?.localizedMessage ?: "TTS narration synthesis failed for Shot ${frame.frameNumber}"
                    )
                )
                return false
            }
            done++
        }

        for (frame in videoTargets) {
            val latestBundle = repository.getProjectBundle(projectId) ?: fresh
            val freshFrame = latestBundle.frames.firstOrNull { it.id == frame.id } ?: frame
            val baseProgress = done.toFloat() / totalWork.toFloat()
            updateStage(
                WalkthroughStage.AUDIO_AND_MOTION,
                WalkthroughStageState(
                    WalkthroughStage.AUDIO_AND_MOTION,
                    WalkthroughStageStatus.RUNNING,
                    "Rendering motion animatic for Shot ${freshFrame.frameNumber}...",
                    progress = baseProgress
                )
            )
            val res = pipeline.generateFrameVideo(latestBundle, freshFrame) { msg, pct ->
                updateStage(
                    WalkthroughStage.AUDIO_AND_MOTION,
                    WalkthroughStageState(
                        WalkthroughStage.AUDIO_AND_MOTION,
                        WalkthroughStageStatus.RUNNING,
                        "Shot ${freshFrame.frameNumber}: $msg",
                        progress = ((done + pct) / totalWork.toFloat()).coerceIn(0f, 0.99f)
                    )
                )
            }
            if (res.isFailure) {
                val err = res.exceptionOrNull()
                if (err is CancellationException) throw err
                updateStage(
                    WalkthroughStage.AUDIO_AND_MOTION,
                    WalkthroughStageState(
                        WalkthroughStage.AUDIO_AND_MOTION,
                        WalkthroughStageStatus.FAILED,
                        detail = "Completed $done/$totalWork audio & motion tasks",
                        error = err?.localizedMessage ?: "Motion clip render failed for Shot ${freshFrame.frameNumber}"
                    )
                )
                return false
            }
            done++
        }

        val finalBundle = repository.getProjectBundle(projectId) ?: fresh
        val audioReady = finalBundle.frames.count { !it.audioPath.isNullOrBlank() && File(it.audioPath).exists() }
        val videoReady = finalBundle.frames.count { !it.videoClipPath.isNullOrBlank() && File(it.videoClipPath).exists() }
        updateStage(
            WalkthroughStage.AUDIO_AND_MOTION,
            WalkthroughStageState(
                WalkthroughStage.AUDIO_AND_MOTION,
                WalkthroughStageStatus.COMPLETED,
                "$audioReady audio cues • $videoReady motion clips ready",
                progress = 1f
            )
        )
        return true
    }

    private suspend fun runTimelineCompilationStage(
        initialBundle: ProjectBundle,
        config: WalkthroughConfig,
        forceReRun: Boolean
    ): Boolean {
        if (!config.compileMasterMp4) {
            updateStage(
                WalkthroughStage.TIMELINE_COMPILATION,
                WalkthroughStageState(WalkthroughStage.TIMELINE_COMPILATION, WalkthroughStageStatus.SKIPPED, "Skipped by configuration")
            )
            return true
        }
        val fresh = repository.getProjectBundle(projectId) ?: initialBundle
        val existingMp4 = fresh.exportHistory.firstOrNull {
            it.format == ExportFormat.COMPILED_MP4 && File(it.filePath).exists()
        }
        if (!forceReRun && existingMp4 != null) {
            updateStage(
                WalkthroughStage.TIMELINE_COMPILATION,
                WalkthroughStageState(
                    WalkthroughStage.TIMELINE_COMPILATION,
                    WalkthroughStageStatus.COMPLETED,
                    "Master MP4 ready: ${existingMp4.fileName}",
                    progress = 1f
                )
            )
            return true
        }
        val hasMedia = fresh.timelineClips.any { it.mediaPath.isNotBlank() && File(it.mediaPath).exists() }
        if (!hasMedia) {
            updateStage(
                WalkthroughStage.TIMELINE_COMPILATION,
                WalkthroughStageState(
                    WalkthroughStage.TIMELINE_COMPILATION,
                    WalkthroughStageStatus.SKIPPED,
                    "Skipped MP4 compile (no shot visuals generated yet)"
                )
            )
            return true
        }

        updateStage(
            WalkthroughStage.TIMELINE_COMPILATION,
            WalkthroughStageState(
                WalkthroughStage.TIMELINE_COMPILATION,
                WalkthroughStageStatus.RUNNING,
                "Compiling H.264/AAC MP4 master sequence...",
                progress = 0.08f
            )
        )
        val res = pipeline.compileTimelineMp4(fresh) { pct ->
            updateStage(
                WalkthroughStage.TIMELINE_COMPILATION,
                WalkthroughStageState(
                    WalkthroughStage.TIMELINE_COMPILATION,
                    WalkthroughStageStatus.RUNNING,
                    "Compiling sequence ${(pct * 100).toInt()}%...",
                    progress = pct
                )
            )
        }
        return res.fold(
            onSuccess = { file ->
                updateStage(
                    WalkthroughStage.TIMELINE_COMPILATION,
                    WalkthroughStageState(
                        WalkthroughStage.TIMELINE_COMPILATION,
                        WalkthroughStageStatus.COMPLETED,
                        "${file.name} (${(file.length() / 1024).coerceAtLeast(1)} KB)",
                        progress = 1f
                    )
                )
                true
            },
            onFailure = { err ->
                if (err is CancellationException) throw err
                updateStage(
                    WalkthroughStage.TIMELINE_COMPILATION,
                    WalkthroughStageState(
                        WalkthroughStage.TIMELINE_COMPILATION,
                        WalkthroughStageStatus.FAILED,
                        error = err.localizedMessage ?: "Master MP4 compilation failed."
                    )
                )
                false
            }
        )
    }

    private suspend fun runFinalExportStage(
        initialBundle: ProjectBundle,
        config: WalkthroughConfig
    ): Boolean {
        val fresh = repository.getProjectBundle(projectId) ?: initialBundle
        val steps = mutableListOf<String>()
        if (config.exportPdf) steps += "PDF"
        if (config.exportImageSequenceZip && fresh.frames.any { !it.approvedImagePath.isNullOrBlank() && File(it.approvedImagePath).exists() }) {
            steps += "IMG_ZIP"
        }
        if (config.exportProjectArchiveZip) steps += "ARCHIVE"
        if (steps.isEmpty()) {
            updateStage(
                WalkthroughStage.FINAL_EXPORT,
                WalkthroughStageState(WalkthroughStage.FINAL_EXPORT, WalkthroughStageStatus.SKIPPED, "No export formats selected")
            )
            return true
        }

        val generatedNames = mutableListOf<String>()
        var done = 0
        for (kind in steps) {
            val latest = repository.getProjectBundle(projectId) ?: fresh
            val label = when (kind) {
                "PDF" -> "Rendering Storyboard PDF..."
                "IMG_ZIP" -> "Packaging Image Sequence ZIP..."
                else -> "Creating Full Project Archive (.zip)..."
            }
            updateStage(
                WalkthroughStage.FINAL_EXPORT,
                WalkthroughStageState(
                    WalkthroughStage.FINAL_EXPORT,
                    WalkthroughStageStatus.RUNNING,
                    label,
                    progress = done.toFloat() / steps.size.toFloat()
                )
            )
            val res = when (kind) {
                "PDF" -> pipeline.exportStoryboardPdf(latest)
                "IMG_ZIP" -> pipeline.exportImageSequence(latest)
                else -> pipeline.exportProjectArchive(latest)
            }
            if (res.isFailure) {
                val err = res.exceptionOrNull()
                if (err is CancellationException) throw err
                updateStage(
                    WalkthroughStage.FINAL_EXPORT,
                    WalkthroughStageState(
                        WalkthroughStage.FINAL_EXPORT,
                        WalkthroughStageStatus.FAILED,
                        error = err?.localizedMessage ?: "Export failed during $kind"
                    )
                )
                return false
            }
            generatedNames += res.getOrThrow().name
            done++
        }

        val settingsNow = preferences.settings.first()
        var syncNote = ""
        if (settingsNow.cloudSyncEnabled && fresh.project.cloudSyncEnabled) {
            runCatching { repository.syncProjectToCloud(projectId) }
                .onSuccess { syncNote = " + Cloud Sync" }
        }

        updateStage(
            WalkthroughStage.FINAL_EXPORT,
            WalkthroughStageState(
                WalkthroughStage.FINAL_EXPORT,
                WalkthroughStageStatus.COMPLETED,
                "Packaged ${generatedNames.size} deliverable(s)$syncNote",
                progress = 1f
            )
        )
        return true
    }
}
