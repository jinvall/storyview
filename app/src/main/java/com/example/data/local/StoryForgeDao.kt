package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface StoryForgeDao {

    @Query("SELECT * FROM projects WHERE userId = :userId ORDER BY updatedAtMillis DESC")
    fun observeProjects(userId: String): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :projectId")
    fun observeProject(projectId: String): Flow<ProjectEntity?>

    @Query("SELECT * FROM projects WHERE id = :projectId")
    suspend fun getProject(projectId: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertProjectIgnore(project: ProjectEntity): Long

    @androidx.room.Update
    suspend fun updateProject(project: ProjectEntity)

    @Transaction
    suspend fun upsertProject(project: ProjectEntity) {
        if (insertProjectIgnore(project) == -1L) {
            updateProject(project)
        }
    }

    @Query("DELETE FROM projects WHERE id = :projectId")
    suspend fun deleteProject(projectId: String)

    // Characters
    @Query("SELECT * FROM characters WHERE projectId = :projectId ORDER BY name ASC")
    fun observeCharacters(projectId: String): Flow<List<CharacterEntity>>

    @Query("SELECT * FROM characters WHERE projectId = :projectId ORDER BY name ASC")
    suspend fun getCharacters(projectId: String): List<CharacterEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCharacters(items: List<CharacterEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCharacter(item: CharacterEntity)

    @Query("DELETE FROM characters WHERE id = :characterId")
    suspend fun deleteCharacter(characterId: String)

    @Query("DELETE FROM characters WHERE projectId = :projectId")
    suspend fun deleteCharactersByProject(projectId: String)

    // Locations
    @Query("SELECT * FROM locations WHERE projectId = :projectId ORDER BY name ASC")
    fun observeLocations(projectId: String): Flow<List<LocationEntity>>

    @Query("SELECT * FROM locations WHERE projectId = :projectId ORDER BY name ASC")
    suspend fun getLocations(projectId: String): List<LocationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocations(items: List<LocationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocation(item: LocationEntity)

    @Query("DELETE FROM locations WHERE id = :locationId")
    suspend fun deleteLocation(locationId: String)

    @Query("DELETE FROM locations WHERE projectId = :projectId")
    suspend fun deleteLocationsByProject(projectId: String)

    // Scenes
    @Query("SELECT * FROM scenes WHERE projectId = :projectId ORDER BY orderIndex ASC")
    fun observeScenes(projectId: String): Flow<List<SceneEntity>>

    @Query("SELECT * FROM scenes WHERE projectId = :projectId ORDER BY orderIndex ASC")
    suspend fun getScenes(projectId: String): List<SceneEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertScenes(items: List<SceneEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertScene(item: SceneEntity)

    @Query("DELETE FROM scenes WHERE id = :sceneId")
    suspend fun deleteScene(sceneId: String)

    @Query("DELETE FROM scenes WHERE projectId = :projectId")
    suspend fun deleteScenesByProject(projectId: String)

    // Frames
    @Query("SELECT * FROM frames WHERE projectId = :projectId ORDER BY orderIndex ASC")
    fun observeFrames(projectId: String): Flow<List<FrameEntity>>

    @Query("SELECT * FROM frames WHERE projectId = :projectId ORDER BY orderIndex ASC")
    suspend fun getFrames(projectId: String): List<FrameEntity>

    @Query("SELECT * FROM frames WHERE id = :frameId")
    suspend fun getFrame(frameId: String): FrameEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFrames(items: List<FrameEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFrame(item: FrameEntity)

    @Query("DELETE FROM frames WHERE id = :frameId")
    suspend fun deleteFrame(frameId: String)

    @Query("DELETE FROM frames WHERE projectId = :projectId")
    suspend fun deleteFramesByProject(projectId: String)

    // Media Assets (with pagination support + recent stream)
    @Query("SELECT * FROM media_assets WHERE projectId = :projectId ORDER BY createdAtMillis DESC LIMIT :limit OFFSET :offset")
    suspend fun getMediaAssetsPaged(projectId: String, limit: Int, offset: Int): List<MediaAssetEntity>

    @Query("SELECT * FROM media_assets WHERE projectId = :projectId ORDER BY createdAtMillis DESC")
    fun observeMediaAssets(projectId: String): Flow<List<MediaAssetEntity>>

    @Query("SELECT * FROM media_assets ORDER BY createdAtMillis DESC LIMIT :limit")
    fun observeRecentMediaAssets(limit: Int = 20): Flow<List<MediaAssetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMediaAsset(asset: MediaAssetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMediaAssets(assets: List<MediaAssetEntity>)

    @Query("DELETE FROM media_assets WHERE id = :assetId")
    suspend fun deleteMediaAsset(assetId: String)

    // Timeline Clips
    @Query("SELECT * FROM timeline_clips WHERE projectId = :projectId ORDER BY orderIndex ASC")
    fun observeTimelineClips(projectId: String): Flow<List<TimelineClipEntity>>

    @Query("SELECT * FROM timeline_clips WHERE projectId = :projectId ORDER BY orderIndex ASC")
    suspend fun getTimelineClips(projectId: String): List<TimelineClipEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTimelineClips(clips: List<TimelineClipEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTimelineClip(clip: TimelineClipEntity)

    @Query("DELETE FROM timeline_clips WHERE id = :clipId")
    suspend fun deleteTimelineClip(clipId: String)

    @Query("DELETE FROM timeline_clips WHERE projectId = :projectId")
    suspend fun deleteTimelineClipsByProject(projectId: String)

    // Audio Cues
    @Query("SELECT * FROM audio_cues WHERE projectId = :projectId ORDER BY startTimeMs ASC")
    fun observeAudioCues(projectId: String): Flow<List<AudioCueEntity>>

    @Query("SELECT * FROM audio_cues WHERE projectId = :projectId ORDER BY startTimeMs ASC")
    suspend fun getAudioCues(projectId: String): List<AudioCueEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAudioCue(cue: AudioCueEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAudioCues(cues: List<AudioCueEntity>)

    @Query("DELETE FROM audio_cues WHERE id = :cueId")
    suspend fun deleteAudioCue(cueId: String)

    // Generation Jobs
    @Query("SELECT * FROM generation_jobs WHERE projectId = :projectId ORDER BY createdAtMillis DESC LIMIT 50")
    fun observeGenerationJobs(projectId: String): Flow<List<GenerationJobEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGenerationJob(job: GenerationJobEntity)

    @Query("SELECT * FROM generation_jobs WHERE id = :jobId")
    suspend fun getGenerationJob(jobId: String): GenerationJobEntity?

    // Exports
    @Query("SELECT * FROM export_records WHERE projectId = :projectId ORDER BY createdAtMillis DESC")
    fun observeExportRecords(projectId: String): Flow<List<ExportRecordEntity>>

    @Query("SELECT * FROM export_records WHERE projectId = :projectId ORDER BY createdAtMillis DESC")
    suspend fun getExportRecords(projectId: String): List<ExportRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExportRecord(record: ExportRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExportRecords(records: List<ExportRecordEntity>)

    @Transaction
    suspend fun replaceStoryboardPreserveApproved(
        project: ProjectEntity,
        characters: List<CharacterEntity>,
        locations: List<LocationEntity>,
        scenes: List<SceneEntity>,
        frames: List<FrameEntity>
    ) {
        upsertProject(project)
        deleteCharactersByProject(project.id)
        upsertCharacters(characters)
        deleteLocationsByProject(project.id)
        upsertLocations(locations)
        deleteScenesByProject(project.id)
        upsertScenes(scenes)
        deleteFramesByProject(project.id)
        upsertFrames(frames)
    }

    @Transaction
    suspend fun saveFullBundle(
        project: ProjectEntity,
        characters: List<CharacterEntity>,
        locations: List<LocationEntity>,
        scenes: List<SceneEntity>,
        frames: List<FrameEntity>,
        mediaAssets: List<MediaAssetEntity>,
        timelineClips: List<TimelineClipEntity>,
        audioCues: List<AudioCueEntity>,
        exportRecords: List<ExportRecordEntity>
    ) {
        upsertProject(project)
        upsertCharacters(characters)
        upsertLocations(locations)
        upsertScenes(scenes)
        upsertFrames(frames)
        upsertMediaAssets(mediaAssets)
        upsertTimelineClips(timelineClips)
        upsertAudioCues(audioCues)
        upsertExportRecords(exportRecords)
    }
}
