package com.example.ui.walkthrough

import com.example.domain.model.ExportFormat
import com.example.domain.model.ProjectBundle
import java.io.File

enum class WalkthroughStage(
    val stepNumber: Int,
    val shortLabel: String,
    val title: String,
    val subtitle: String
) {
    CONCEPT(
        stepNumber = 1,
        shortLabel = "Concept",
        title = "1. Concept & Production Spec",
        subtitle = "Logline, visual look, aspect ratio, duration & pipeline scope"
    ),
    STORY_EXPANSION(
        stepNumber = 2,
        shortLabel = "Script",
        title = "2. Screenplay Expansion",
        subtitle = "Expand concept into scene headings, characters & dialogue"
    ),
    STORYBOARD_BREAKDOWN(
        stepNumber = 3,
        shortLabel = "Breakdown",
        title = "3. Narrative Analysis & Shot List",
        subtitle = "Extract cast, locations, continuity rules & camera shots"
    ),
    CAST_AND_WORLD_REFS(
        stepNumber = 4,
        shortLabel = "Cast/Sets",
        title = "4. Cast & Location Reference Sheets",
        subtitle = "Generate canonical character portraits & environment plates"
    ),
    FRAME_PHOTOGRAPHY(
        stepNumber = 5,
        shortLabel = "Shots",
        title = "5. Storyboard Shot Photography",
        subtitle = "Shoot continuity-locked storyboard key frames"
    ),
    AUDIO_AND_MOTION(
        stepNumber = 6,
        shortLabel = "Motion/TTS",
        title = "6. Narration Audio & Motion Clips",
        subtitle = "Synthesize TTS voice tracks & render Media3 animatics"
    ),
    TIMELINE_COMPILATION(
        stepNumber = 7,
        shortLabel = "Master MP4",
        title = "7. Master Sequence Compilation",
        subtitle = "Assemble shots & audio into an H.264/AAC MP4 reel"
    ),
    FINAL_EXPORT(
        stepNumber = 8,
        shortLabel = "Export",
        title = "8. Production Deliverables & Export",
        subtitle = "Render Storyboard PDF, Image Sequence ZIP & Archive"
    )
}

enum class WalkthroughStageStatus(val label: String) {
    PENDING("Pending"),
    RUNNING("Live"),
    COMPLETED("Complete"),
    SKIPPED("Skipped"),
    FAILED("Needs Attention")
}

data class WalkthroughConfig(
    val generateCastAndLocationRefs: Boolean = true,
    val generateShotPhotos: Boolean = true,
    val limitShotPhotosToFour: Boolean = false,
    val generateNarrationAudio: Boolean = true,
    val generateMotionClips: Boolean = true,
    val compileMasterMp4: Boolean = true,
    val exportPdf: Boolean = true,
    val exportImageSequenceZip: Boolean = true,
    val exportProjectArchiveZip: Boolean = true,
    val runDirectorAudit: Boolean = true
)

data class WalkthroughStageState(
    val stage: WalkthroughStage,
    val status: WalkthroughStageStatus = WalkthroughStageStatus.PENDING,
    val detail: String = "",
    val error: String? = null,
    val progress: Float? = null
)

data class WalkthroughSampleConcept(
    val id: String,
    val label: String,
    val title: String,
    val genre: String,
    val concept: String,
    val creativeDirection: String
)

data class WalkthroughUiState(
    val isRunning: Boolean = false,
    val activeStage: WalkthroughStage? = null,
    val expandedStage: WalkthroughStage = WalkthroughStage.CONCEPT,
    val conceptInput: String = "",
    val config: WalkthroughConfig = WalkthroughConfig(),
    val stageOverrides: Map<WalkthroughStage, WalkthroughStageState> = emptyMap(),
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    fun resolveStageStates(bundle: ProjectBundle?): List<WalkthroughStageState> {
        return WalkthroughStage.entries.map { stage ->
            val override = stageOverrides[stage]
            if (override != null && (override.status == WalkthroughStageStatus.RUNNING ||
                    override.status == WalkthroughStageStatus.FAILED ||
                    override.status == WalkthroughStageStatus.SKIPPED ||
                    override.status == WalkthroughStageStatus.COMPLETED)
            ) {
                override
            } else {
                deriveBaselineStageState(stage, bundle, conceptInput, config)
            }
        }
    }
}

fun deriveBaselineStageState(
    stage: WalkthroughStage,
    bundle: ProjectBundle?,
    conceptInput: String,
    config: WalkthroughConfig
): WalkthroughStageState {
    if (bundle == null) return WalkthroughStageState(stage)
    val project = bundle.project
    return when (stage) {
        WalkthroughStage.CONCEPT -> {
            val ready = conceptInput.isNotBlank() || project.rawStoryText.isNotBlank()
            WalkthroughStageState(
                stage = stage,
                status = if (ready) WalkthroughStageStatus.COMPLETED else WalkthroughStageStatus.PENDING,
                detail = "${project.genre} • ${project.visualStyle.displayName} • ${project.aspectRatio.label}"
            )
        }
        WalkthroughStage.STORY_EXPANSION -> {
            val words = project.rawStoryText.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.size
            if (project.rawStoryText.isNotBlank()) {
                WalkthroughStageState(
                    stage = stage,
                    status = WalkthroughStageStatus.COMPLETED,
                    detail = "$words words ready in screenplay"
                )
            } else {
                WalkthroughStageState(stage = stage, detail = "Awaiting concept expansion or script")
            }
        }
        WalkthroughStage.STORYBOARD_BREAKDOWN -> {
            if (bundle.scenes.isNotEmpty() && bundle.frames.isNotEmpty()) {
                WalkthroughStageState(
                    stage = stage,
                    status = WalkthroughStageStatus.COMPLETED,
                    detail = "${bundle.scenes.size} scenes • ${bundle.frames.size} shots • ${bundle.characters.size} cast • ${bundle.locations.size} sets"
                )
            } else {
                WalkthroughStageState(stage = stage, detail = "Analyze narrative into scenes & shot list")
            }
        }
        WalkthroughStage.CAST_AND_WORLD_REFS -> {
            val total = bundle.characters.size + bundle.locations.size
            val done = bundle.characters.count { !it.canonicalReferencePath.isNullOrBlank() } +
                bundle.locations.count { !it.referenceImagePath.isNullOrBlank() }
            when {
                !config.generateCastAndLocationRefs -> WalkthroughStageState(stage, WalkthroughStageStatus.SKIPPED, "Disabled in pipeline settings")
                total > 0 && done >= total -> WalkthroughStageState(stage, WalkthroughStageStatus.COMPLETED, "$done/$total canonical references ready")
                done > 0 -> WalkthroughStageState(stage, WalkthroughStageStatus.PENDING, "$done/$total references generated")
                else -> WalkthroughStageState(stage, WalkthroughStageStatus.PENDING, "Generate character & set reference sheets")
            }
        }
        WalkthroughStage.FRAME_PHOTOGRAPHY -> {
            val total = bundle.frames.size
            val done = bundle.frames.count { !it.approvedImagePath.isNullOrBlank() && File(it.approvedImagePath).exists() }
            when {
                !config.generateShotPhotos -> WalkthroughStageState(stage, WalkthroughStageStatus.SKIPPED, "Disabled in pipeline settings")
                total > 0 && done >= total -> WalkthroughStageState(stage, WalkthroughStageStatus.COMPLETED, "$done/$total shot photographs ready")
                done > 0 -> WalkthroughStageState(stage, WalkthroughStageStatus.PENDING, "$done/$total shots photographed")
                else -> WalkthroughStageState(stage, WalkthroughStageStatus.PENDING, "Render storyboard shot visuals")
            }
        }
        WalkthroughStage.AUDIO_AND_MOTION -> {
            val audioDone = bundle.frames.count { !it.audioPath.isNullOrBlank() && File(it.audioPath).exists() }
            val videoDone = bundle.frames.count { !it.videoClipPath.isNullOrBlank() && File(it.videoClipPath).exists() }
            val total = bundle.frames.size
            val wantsAny = config.generateNarrationAudio || config.generateMotionClips
            val done = total > 0 &&
                (!config.generateNarrationAudio || audioDone > 0) &&
                (!config.generateMotionClips || videoDone >= total)
            when {
                !wantsAny -> WalkthroughStageState(stage, WalkthroughStageStatus.SKIPPED, "Disabled in pipeline settings")
                done -> WalkthroughStageState(stage, WalkthroughStageStatus.COMPLETED, "$audioDone narration cues • $videoDone/$total motion clips")
                audioDone > 0 || videoDone > 0 -> WalkthroughStageState(stage, WalkthroughStageStatus.PENDING, "$audioDone audio • $videoDone motion clips")
                else -> WalkthroughStageState(stage, WalkthroughStageStatus.PENDING, "Synthesize narration & Media3 motion clips")
            }
        }
        WalkthroughStage.TIMELINE_COMPILATION -> {
            val compiledMp4 = bundle.exportHistory.firstOrNull {
                it.format == ExportFormat.COMPILED_MP4 && File(it.filePath).exists()
            }
            when {
                !config.compileMasterMp4 -> WalkthroughStageState(stage, WalkthroughStageStatus.SKIPPED, "Disabled in pipeline settings")
                compiledMp4 != null -> WalkthroughStageState(
                    stage = stage,
                    status = WalkthroughStageStatus.COMPLETED,
                    detail = "${compiledMp4.fileName} (${(compiledMp4.fileSizeBytes / 1024).coerceAtLeast(1)} KB)"
                )
                else -> WalkthroughStageState(stage, WalkthroughStageStatus.PENDING, "Compile sequence into playable MP4")
            }
        }
        WalkthroughStage.FINAL_EXPORT -> {
            val deliveryFormats = setOf(ExportFormat.PDF_STORYBOARD, ExportFormat.IMAGE_SEQUENCE, ExportFormat.PROJECT_ARCHIVE)
            val deliverables = bundle.exportHistory.filter { it.format in deliveryFormats && File(it.filePath).exists() }
            if (deliverables.isNotEmpty()) {
                WalkthroughStageState(
                    stage = stage,
                    status = WalkthroughStageStatus.COMPLETED,
                    detail = "${deliverables.size} export deliverable(s) packaged"
                )
            } else {
                WalkthroughStageState(stage = stage, detail = "Package Storyboard PDF, Image ZIP & Archive")
            }
        }
    }
}

val WALKTHROUGH_SAMPLE_CONCEPTS: List<WalkthroughSampleConcept> = listOf(
    WalkthroughSampleConcept(
        id = "sample_subway_relay",
        label = "Sci-Fi Noir",
        title = "Neon Rain: Sector 7",
        genre = "Sci-Fi Noir",
        concept = "In a flooded underground subway station at night, investigator Elena Vance discovers an active brass memory relay that someone powered before the dawn tide bell—until her estranged colleague Marcus Chen steps out of the rain.",
        creativeDirection = "Anamorphic 35mm neo-noir, wet concrete reflections, amber & cyan lighting"
    ),
    WalkthroughSampleConcept(
        id = "sample_watchtower",
        label = "Alpine Drama",
        title = "The Last Watchtower",
        genre = "Adventure Drama",
        concept = "Veteran fire lookout Tomas spots a sudden smoke plume across a misty alpine valley at golden hour and races back to his glass-walled timber lookout cabin before an early storm cuts off radio contact.",
        creativeDirection = "Golden hour naturalism, crisp mountain textures, smooth tracking shots"
    ),
    WalkthroughSampleConcept(
        id = "sample_lantern",
        label = "Animated Fable",
        title = "Clockwork Lantern",
        genre = "Fantasy Animation",
        concept = "Young tinkerer Mira sprints through a lantern-lit cobblestone market cradling a fading mechanical spark, bursting into Master Orin's moonlit clocktower workshop to relight the city's heart.",
        creativeDirection = "Warm theatrical hand-painted aesthetic, luminous embers, expressive framing"
    )
)
