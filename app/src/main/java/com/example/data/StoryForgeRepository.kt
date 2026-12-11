package com.example.data

import com.example.data.local.StoryForgeDao
import com.example.data.local.toDomain
import com.example.data.local.toEntity
import com.example.data.remote.FirestoreSyncRepository
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.AudioCue
import com.example.domain.model.CharacterProfile
import com.example.domain.model.ExportRecord
import com.example.domain.model.GenerationJob
import com.example.domain.model.LocationProfile
import com.example.domain.model.MediaAsset
import com.example.domain.model.MediaAssetType
import com.example.domain.model.ProjectBundle
import com.example.domain.model.StoryProject
import com.example.domain.model.StoryScene
import com.example.domain.model.StoryboardFrame
import com.example.domain.model.TimelineClip
import com.example.domain.model.TransitionType
import com.example.domain.model.VisualStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.UUID

data class StoryTemplate(
    val id: String,
    val title: String,
    val genre: String,
    val audience: String,
    val visualStyle: VisualStyle,
    val aspectRatio: AspectRatioOption,
    val targetDurationSec: Int,
    val creativeDirection: String,
    val sampleStory: String
)

class StoryForgeRepository(
    private val dao: StoryForgeDao,
    private val cloudSync: FirestoreSyncRepository? = null
) {

    fun observeProjects(userId: String): Flow<List<StoryProject>> =
        dao.observeProjects(userId).map { list -> list.map { it.toDomain() } }

    fun observeProject(projectId: String): Flow<StoryProject?> =
        dao.observeProject(projectId).map { it?.toDomain() }

    fun observeCharacters(projectId: String): Flow<List<CharacterProfile>> =
        dao.observeCharacters(projectId).map { list -> list.map { it.toDomain() } }

    fun observeLocations(projectId: String): Flow<List<LocationProfile>> =
        dao.observeLocations(projectId).map { list -> list.map { it.toDomain() } }

    fun observeScenes(projectId: String): Flow<List<StoryScene>> =
        dao.observeScenes(projectId).map { list -> list.map { it.toDomain() } }

    fun observeFrames(projectId: String): Flow<List<StoryboardFrame>> =
        dao.observeFrames(projectId).map { list -> list.map { it.toDomain() } }

    fun observeMediaAssets(projectId: String): Flow<List<MediaAsset>> =
        dao.observeMediaAssets(projectId).map { list -> list.map { it.toDomain() } }

    fun observeRecentMediaAssets(limit: Int = 20): Flow<List<MediaAsset>> =
        dao.observeRecentMediaAssets(limit).map { list -> list.map { it.toDomain() } }

    fun observeTimelineClips(projectId: String): Flow<List<TimelineClip>> =
        dao.observeTimelineClips(projectId).map { list -> list.map { it.toDomain() } }

    fun observeAudioCues(projectId: String): Flow<List<AudioCue>> =
        dao.observeAudioCues(projectId).map { list -> list.map { it.toDomain() } }

    fun observeGenerationJobs(projectId: String): Flow<List<GenerationJob>> =
        dao.observeGenerationJobs(projectId).map { list -> list.map { it.toDomain() } }

    fun observeExportRecords(projectId: String): Flow<List<ExportRecord>> =
        dao.observeExportRecords(projectId).map { list -> list.map { it.toDomain() } }

    fun observeProjectBundle(projectId: String): Flow<ProjectBundle?> {
        val coreFlow = combine(
            observeProject(projectId),
            observeCharacters(projectId),
            observeLocations(projectId),
            observeScenes(projectId),
            observeFrames(projectId)
        ) { project, chars, locs, scenes, frames ->
            project?.let {
                ProjectBundle(
                    project = it,
                    characters = chars,
                    locations = locs,
                    scenes = scenes,
                    frames = frames
                )
            }
        }
        val mediaFlow = combine(
            observeMediaAssets(projectId),
            observeTimelineClips(projectId),
            observeAudioCues(projectId),
            observeExportRecords(projectId)
        ) { media, clips, cues, exports ->
            Quad(media, clips, cues, exports)
        }
        return combine(coreFlow, mediaFlow) { bundle, extras ->
            bundle?.copy(
                mediaAssets = extras.first,
                timelineClips = extras.second,
                audioCues = extras.third,
                exportHistory = extras.fourth
            )
        }
    }

    suspend fun getMediaAssetsPaged(projectId: String, page: Int, pageSize: Int = 24): List<MediaAsset> =
        dao.getMediaAssetsPaged(projectId, limit = pageSize, offset = page * pageSize).map { it.toDomain() }

    suspend fun getProjectBundle(projectId: String): ProjectBundle? {
        val project = dao.getProject(projectId)?.toDomain() ?: return null
        return ProjectBundle(
            project = project,
            characters = dao.getCharacters(projectId).map { it.toDomain() },
            locations = dao.getLocations(projectId).map { it.toDomain() },
            scenes = dao.getScenes(projectId).map { it.toDomain() },
            frames = dao.getFrames(projectId).map { it.toDomain() },
            mediaAssets = dao.getMediaAssetsPaged(projectId, 500, 0).map { it.toDomain() },
            timelineClips = dao.getTimelineClips(projectId).map { it.toDomain() },
            audioCues = dao.getAudioCues(projectId).map { it.toDomain() },
            exportHistory = dao.getExportRecords(projectId).map { it.toDomain() }
        )
    }

    suspend fun saveProject(project: StoryProject) {
        dao.upsertProject(project.copy(updatedAtMillis = System.currentTimeMillis()).toEntity())
    }

    suspend fun createProject(
        userId: String,
        title: String,
        rawStoryText: String = "",
        synopsis: String = "",
        creativeDirection: String = "",
        genre: String = "Drama",
        audience: String = "General Adult",
        visualStyle: VisualStyle = VisualStyle.CINEMATIC,
        aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_16_9,
        targetDurationSec: Int = 90,
        frameGranularity: Int = 3
    ): StoryProject {
        val now = System.currentTimeMillis()
        val project = StoryProject(
            id = "proj_${UUID.randomUUID().toString().replace("-", "").take(16)}",
            userId = userId,
            title = title.ifBlank { "Untitled Production" },
            synopsis = synopsis,
            rawStoryText = rawStoryText,
            creativeDirection = creativeDirection,
            targetDurationSec = targetDurationSec,
            genre = genre,
            audience = audience,
            visualStyle = visualStyle,
            aspectRatio = aspectRatio,
            frameGranularity = frameGranularity,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        dao.upsertProject(project.toEntity())
        return project
    }

    suspend fun duplicateProject(projectId: String, userId: String): StoryProject? {
        val bundle = getProjectBundle(projectId) ?: return null
        val now = System.currentTimeMillis()
        val newProjId = "proj_${UUID.randomUUID().toString().replace("-", "").take(16)}"

        val charIdMap = bundle.characters.associate { it.id to "char_${UUID.randomUUID().toString().take(8)}" }
        val locIdMap = bundle.locations.associate { it.id to "loc_${UUID.randomUUID().toString().take(8)}" }
        val sceneIdMap = bundle.scenes.associate { it.id to "scene_${UUID.randomUUID().toString().take(8)}" }
        val frameIdMap = bundle.frames.associate { it.id to "frame_${UUID.randomUUID().toString().take(8)}" }

        val copiedProject = bundle.project.copy(
            id = newProjId,
            userId = userId,
            title = "${bundle.project.title} (Copy)",
            createdAtMillis = now,
            updatedAtMillis = now,
            cloudSyncedAtMillis = null
        )
        val copiedChars = bundle.characters.map { it.copy(id = charIdMap.getValue(it.id), projectId = newProjId) }
        val copiedLocs = bundle.locations.map { it.copy(id = locIdMap.getValue(it.id), projectId = newProjId) }
        val copiedScenes = bundle.scenes.map {
            it.copy(
                id = sceneIdMap.getValue(it.id),
                projectId = newProjId,
                locationId = it.locationId?.let { lid -> locIdMap[lid] }
            )
        }
        val copiedFrames = bundle.frames.map {
            it.copy(
                id = frameIdMap.getValue(it.id),
                projectId = newProjId,
                sceneId = sceneIdMap[it.sceneId] ?: it.sceneId,
                locationId = it.locationId?.let { lid -> locIdMap[lid] },
                characterIds = it.characterIds.mapNotNull { cid -> charIdMap[cid] }
            )
        }
        val copiedClips = bundle.timelineClips.map {
            it.copy(
                id = "clip_${UUID.randomUUID().toString().take(8)}",
                projectId = newProjId,
                frameId = frameIdMap[it.frameId] ?: it.frameId,
                sceneId = sceneIdMap[it.sceneId] ?: it.sceneId
            )
        }

        dao.saveFullBundle(
            project = copiedProject.toEntity(),
            characters = copiedChars.map { it.toEntity() },
            locations = copiedLocs.map { it.toEntity() },
            scenes = copiedScenes.map { it.toEntity() },
            frames = copiedFrames.map { it.toEntity() },
            mediaAssets = emptyList(),
            timelineClips = copiedClips.map { it.toEntity() },
            audioCues = emptyList(),
            exportRecords = emptyList()
        )
        return copiedProject
    }

    suspend fun deleteProject(projectId: String) {
        dao.deleteProject(projectId)
        cloudSync?.deleteCloudProject(projectId)
    }

    suspend fun saveGeneratedStoryboard(
        project: StoryProject,
        characters: List<CharacterProfile>,
        locations: List<LocationProfile>,
        scenes: List<StoryScene>,
        frames: List<StoryboardFrame>
    ) {
        // Never discard approved character/location reference images if names match existing approved profiles
        val existingChars = dao.getCharacters(project.id).map { it.toDomain() }.associateBy { it.name.lowercase() }
        val existingLocs = dao.getLocations(project.id).map { it.toDomain() }.associateBy { it.name.lowercase() }

        val mergedChars = characters.map { incoming ->
            val prev = existingChars[incoming.name.lowercase()]
            if (prev != null && prev.approved) {
                incoming.copy(
                    canonicalReferencePath = prev.canonicalReferencePath,
                    referenceImagePaths = prev.referenceImagePaths,
                    approved = true
                )
            } else incoming
        }
        val mergedLocs = locations.map { incoming ->
            val prev = existingLocs[incoming.name.lowercase()]
            if (prev != null && prev.approved) {
                incoming.copy(
                    referenceImagePath = prev.referenceImagePath,
                    approved = true
                )
            } else incoming
        }

        // Preserve any previously approved frames by orderIndex or shotTitle if regenerating
        val existingApprovedFrames = dao.getFrames(project.id)
            .map { it.toDomain() }
            .filter { it.imageApproved && it.approvedImagePath != null }
            .associateBy { it.shotTitle.lowercase() }

        val mergedFrames = frames.map { frame ->
            val prev = existingApprovedFrames[frame.shotTitle.lowercase()]
            if (prev != null) {
                frame.copy(
                    approvedImagePath = prev.approvedImagePath,
                    candidateImagePaths = prev.candidateImagePaths,
                    imageApproved = true,
                    videoClipPath = prev.videoClipPath
                )
            } else frame
        }

        dao.replaceStoryboardPreserveApproved(
            project = project.copy(updatedAtMillis = System.currentTimeMillis()).toEntity(),
            characters = mergedChars.map { it.toEntity() },
            locations = mergedLocs.map { it.toEntity() },
            scenes = scenes.map { it.toEntity() },
            frames = mergedFrames.map { it.toEntity() }
        )

        // Build/refresh default timeline clips from frames
        rebuildTimelineFromFrames(project.id, mergedFrames)
    }

    suspend fun rebuildTimelineFromFrames(projectId: String, framesInput: List<StoryboardFrame>? = null) {
        val frames = framesInput ?: dao.getFrames(projectId).map { it.toDomain() }.sortedBy { it.orderIndex }
        val existingClipsByFrame = dao.getTimelineClips(projectId).map { it.toDomain() }.associateBy { it.frameId }
        val clips = frames.mapIndexed { idx, frame ->
            val existing = existingClipsByFrame[frame.id]
            val mediaPath = frame.videoClipPath ?: frame.approvedImagePath ?: existing?.mediaPath.orEmpty()
            TimelineClip(
                id = existing?.id ?: "clip_${frame.id}",
                projectId = projectId,
                frameId = frame.id,
                sceneId = frame.sceneId,
                orderIndex = idx,
                title = frame.shotTitle,
                mediaPath = mediaPath,
                isVideoClip = frame.videoClipPath != null,
                durationMs = existing?.durationMs ?: (frame.durationSec.coerceAtLeast(1) * 1000L),
                transitionType = existing?.transitionType ?: TransitionType.CROSSFADE,
                captionText = existing?.captionText?.ifBlank { frame.dialogueOrNarration } ?: frame.dialogueOrNarration,
                narrationPath = frame.audioPath ?: existing?.narrationPath,
                volume = existing?.volume ?: 1.0f
            )
        }
        dao.deleteTimelineClipsByProject(projectId)
        dao.upsertTimelineClips(clips.map { it.toEntity() })
    }

    suspend fun saveCharacter(character: CharacterProfile) {
        dao.upsertCharacter(character.toEntity())
        touchProject(character.projectId)
    }

    suspend fun deleteCharacter(characterId: String, projectId: String) {
        dao.deleteCharacter(characterId)
        touchProject(projectId)
    }

    suspend fun saveLocation(location: LocationProfile) {
        dao.upsertLocation(location.toEntity())
        touchProject(location.projectId)
    }

    suspend fun deleteLocation(locationId: String, projectId: String) {
        dao.deleteLocation(locationId)
        touchProject(projectId)
    }

    suspend fun saveScene(scene: StoryScene) {
        dao.upsertScene(scene.toEntity())
        touchProject(scene.projectId)
    }

    suspend fun deleteScene(sceneId: String, projectId: String) {
        val frames = dao.getFrames(projectId).filter { it.sceneId == sceneId }
        frames.forEach { dao.deleteFrame(it.id) }
        dao.deleteScene(sceneId)
        renumberScenesAndFrames(projectId)
    }

    suspend fun saveFrame(frame: StoryboardFrame) {
        dao.upsertFrame(frame.toEntity())
        rebuildTimelineFromFrames(frame.projectId)
        touchProject(frame.projectId)
    }

    suspend fun addBlankFrame(projectId: String, sceneId: String): StoryboardFrame {
        val existing = dao.getFrames(projectId).map { it.toDomain() }.sortedBy { it.orderIndex }
        val nextNum = (existing.maxOfOrNull { it.frameNumber } ?: 0) + 1
        val project = dao.getProject(projectId)?.toDomain()
        val frame = StoryboardFrame(
            id = "frame_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            projectId = projectId,
            sceneId = sceneId,
            frameNumber = nextNum,
            orderIndex = existing.size,
            shotTitle = "Shot $nextNum",
            shotDescription = "New storyboard shot",
            aspectRatio = project?.aspectRatio ?: AspectRatioOption.RATIO_16_9,
            visualStyle = project?.visualStyle ?: VisualStyle.CINEMATIC
        )
        dao.upsertFrame(frame.toEntity())
        rebuildTimelineFromFrames(projectId)
        touchProject(projectId)
        return frame
    }

    suspend fun deleteFrame(frameId: String, projectId: String) {
        dao.deleteFrame(frameId)
        renumberScenesAndFrames(projectId)
    }

    suspend fun moveScene(projectId: String, fromIndex: Int, toIndex: Int) {
        val scenes = dao.getScenes(projectId).map { it.toDomain() }.sortedBy { it.orderIndex }.toMutableList()
        if (fromIndex !in scenes.indices || toIndex !in scenes.indices || fromIndex == toIndex) return
        val moved = scenes.removeAt(fromIndex)
        scenes.add(toIndex, moved)
        val updatedScenes = scenes.mapIndexed { idx, s -> s.copy(orderIndex = idx, sceneNumber = idx + 1) }
        dao.upsertScenes(updatedScenes.map { it.toEntity() })

        // Re-order frames cleanly according to new scene order
        val framesByScene = dao.getFrames(projectId).map { it.toDomain() }.groupBy { it.sceneId }
        var globalIdx = 0
        val updatedFrames = mutableListOf<StoryboardFrame>()
        for (scene in updatedScenes) {
            val sceneFrames = framesByScene[scene.id].orEmpty().sortedBy { it.orderIndex }
            for (f in sceneFrames) {
                updatedFrames.add(f.copy(orderIndex = globalIdx, frameNumber = globalIdx + 1))
                globalIdx++
            }
        }
        dao.upsertFrames(updatedFrames.map { it.toEntity() })
        rebuildTimelineFromFrames(projectId, updatedFrames)
        touchProject(projectId)
    }

    suspend fun moveFrame(projectId: String, fromIndex: Int, toIndex: Int) {
        val frames = dao.getFrames(projectId).map { it.toDomain() }.sortedBy { it.orderIndex }.toMutableList()
        if (fromIndex !in frames.indices || toIndex !in frames.indices || fromIndex == toIndex) return
        val moved = frames.removeAt(fromIndex)
        frames.add(toIndex, moved)
        val renumbered = frames.mapIndexed { idx, f -> f.copy(orderIndex = idx, frameNumber = idx + 1) }
        dao.upsertFrames(renumbered.map { it.toEntity() })
        rebuildTimelineFromFrames(projectId, renumbered)
        touchProject(projectId)
    }

    private suspend fun renumberScenesAndFrames(projectId: String) {
        val scenes = dao.getScenes(projectId).map { it.toDomain() }.sortedBy { it.orderIndex }
            .mapIndexed { idx, s -> s.copy(orderIndex = idx, sceneNumber = idx + 1) }
        dao.upsertScenes(scenes.map { it.toEntity() })

        val frames = dao.getFrames(projectId).map { it.toDomain() }.sortedBy { it.orderIndex }
            .mapIndexed { idx, f -> f.copy(orderIndex = idx, frameNumber = idx + 1) }
        dao.upsertFrames(frames.map { it.toEntity() })
        rebuildTimelineFromFrames(projectId, frames)
        touchProject(projectId)
    }

    suspend fun recordMediaAsset(asset: MediaAsset) {
        dao.upsertMediaAsset(asset.toEntity())
    }

    suspend fun saveTimelineClip(clip: TimelineClip) {
        dao.upsertTimelineClip(clip.toEntity())
        touchProject(clip.projectId)
    }

    suspend fun moveTimelineClip(projectId: String, fromIndex: Int, toIndex: Int) {
        val clips = dao.getTimelineClips(projectId).map { it.toDomain() }.sortedBy { it.orderIndex }.toMutableList()
        if (fromIndex !in clips.indices || toIndex !in clips.indices || fromIndex == toIndex) return
        val moved = clips.removeAt(fromIndex)
        clips.add(toIndex, moved)
        dao.upsertTimelineClips(clips.mapIndexed { idx, c -> c.copy(orderIndex = idx).toEntity() })
        touchProject(projectId)
    }

    suspend fun saveAudioCue(cue: AudioCue) {
        dao.upsertAudioCue(cue.toEntity())
        touchProject(cue.projectId)
    }

    suspend fun deleteAudioCue(cueId: String) {
        dao.deleteAudioCue(cueId)
    }

    suspend fun upsertJob(job: GenerationJob) {
        dao.upsertGenerationJob(job.toEntity())
    }

    suspend fun addExportRecord(record: ExportRecord) {
        dao.upsertExportRecord(record.toEntity())
    }

    suspend fun importProjectBundle(bundle: ProjectBundle, userId: String): StoryProject {
        val now = System.currentTimeMillis()
        val importedProject = bundle.project.copy(
            id = "proj_${UUID.randomUUID().toString().replace("-", "").take(16)}",
            userId = userId,
            title = "${bundle.project.title} (Imported)",
            createdAtMillis = now,
            updatedAtMillis = now,
            cloudSyncedAtMillis = null
        )
        val pid = importedProject.id
        dao.saveFullBundle(
            project = importedProject.toEntity(),
            characters = bundle.characters.map { it.copy(projectId = pid).toEntity() },
            locations = bundle.locations.map { it.copy(projectId = pid).toEntity() },
            scenes = bundle.scenes.map { it.copy(projectId = pid).toEntity() },
            frames = bundle.frames.map { it.copy(projectId = pid).toEntity() },
            mediaAssets = bundle.mediaAssets.map { it.copy(projectId = pid).toEntity() },
            timelineClips = bundle.timelineClips.map { it.copy(projectId = pid).toEntity() },
            audioCues = bundle.audioCues.map { it.copy(projectId = pid).toEntity() },
            exportRecords = bundle.exportHistory.map { it.copy(projectId = pid).toEntity() }
        )
        return importedProject
    }

    suspend fun syncProjectToCloud(projectId: String): Result<Long> {
        val syncRepo = cloudSync ?: return Result.failure(IllegalStateException("Cloud sync unavailable."))
        val bundle = getProjectBundle(projectId)
            ?: return Result.failure(IllegalStateException("Project not found locally."))
        val res = syncRepo.syncProjectBundle(bundle)
        res.onSuccess { syncedAt ->
            dao.upsertProject(bundle.project.copy(cloudSyncedAtMillis = syncedAt).toEntity())
        }
        return res
    }

    private suspend fun touchProject(projectId: String) {
        val existing = dao.getProject(projectId) ?: return
        dao.upsertProject(existing.copy(updatedAtMillis = System.currentTimeMillis()))
    }

    companion object {
        val BUILT_IN_TEMPLATES: List<StoryTemplate> = listOf(
            StoryTemplate(
                id = "tpl_scifi_noir",
                title = "Neon Rain: Sector 7",
                genre = "Sci-Fi Noir",
                audience = "General Adult",
                visualStyle = VisualStyle.CINEMATIC,
                aspectRatio = AspectRatioOption.RATIO_21_9,
                targetDurationSec = 60,
                creativeDirection = "Anamorphic 35mm neo-noir, wet asphalt reflections, teal & amber neon contrast.",
                sampleStory = """
                    INT. FLOODED SUBWAY PLATFORM - NIGHT
                    Rain pours through a fractured concrete skylight onto ankle-deep black water.
                    ELENA VANCE (30s, sharp silver-streaked dark bob, weathered charcoal trench coat) sweeps a narrow amber flashlight across rusted turnstiles.
                    She kneels beside a glowing brass memory relay half-submerged near the tracks.
                    ELENA (V.O.): Three districts drowned in winter. Somebody still kept the transit relays warm.
                    Footsteps splash behind her. MARCUS CHEN (40s, round wire spectacles, rain-soaked canvas parka) steps out from behind a tiled pillar, holding an umbrella and a vintage leather satchel.
                    MARCUS: You shouldn't be down here before the tide bell, Elena.
                    ELENA: Neither should the relay. Who powered Sector 7?
                    EXT. ROOFTOP MONORAIL OVERLOOK - DAWN
                    Elena and Marcus stand on a wind-swept concrete terrace overlooking a misty drowned skyline as golden morning light breaks through storm clouds.
                """.trimIndent()
            ),
            StoryTemplate(
                id = "tpl_alpine_doc",
                title = "The Last Watchtower",
                genre = "Adventure Drama",
                audience = "All Audiences",
                visualStyle = VisualStyle.PHOTOREALISTIC,
                aspectRatio = AspectRatioOption.RATIO_16_9,
                targetDurationSec = 45,
                creativeDirection = "Natural golden hour cinematography, crisp alpine textures, steady gimbal tracking.",
                sampleStory = """
                    EXT. TIMBER RIDGE TRAIL - GOLDEN HOUR
                    Pine needles crunch under heavy leather boots. TOMAS (50s, sun-weathered face, grey wool beanie, rust-red insulated parka) pauses at a granite switchback, checking an analog brass barometer.
                    Smoke curls from a distant cedar valley miles below.
                    TOMAS: Storm front's six hours early.
                    INT. WOODEN FIRE LOOKOUT CABIN - DUSK
                    Warm lantern glow fills a glass-walled timber lookout perched above the clouds. Maps are pinned across a pine drafting table beside a crackling shortwave radio.
                    Tomas leans toward the microphone as wind rattles the windowpanes.
                """.trimIndent()
            ),
            StoryTemplate(
                id = "tpl_animated_fable",
                title = "Clockwork Lantern",
                genre = "Fantasy Animation",
                audience = "Family / YA",
                visualStyle = VisualStyle.ANIME,
                aspectRatio = AspectRatioOption.RATIO_16_9,
                targetDurationSec = 60,
                creativeDirection = "Warm theatrical hand-painted aesthetic, luminous floating embers, expressive wide lenses.",
                sampleStory = """
                    EXT. COBBLESTONE MARKET ALLEY - TWILIGHT
                    Paper lanterns sway above steep slate rooftops. MIRA (16, bright copper braids, patched emerald apron, brass goggles pushed onto her forehead) sprints past shuttered tea stalls cradling a ticking glass lantern.
                    Inside the glass, a tiny golden spark flutters like a moth.
                    MIRA: Hold on just a little longer!
                    INT. GRAND CLOCKTOWER WORKSHOP - NIGHT
                    Towering bronze gears turn slowly in moonlight. Old clockmaker MASTER ORIN (70s, silver beard, magnifying monocle) opens a velvet workbench drawer as Mira bursts through the arched oak door.
                """.trimIndent()
            )
        )
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
