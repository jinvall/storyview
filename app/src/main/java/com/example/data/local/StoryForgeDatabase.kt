package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ProjectEntity::class,
        CharacterEntity::class,
        LocationEntity::class,
        SceneEntity::class,
        FrameEntity::class,
        MediaAssetEntity::class,
        TimelineClipEntity::class,
        AudioCueEntity::class,
        GenerationJobEntity::class,
        ExportRecordEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class StoryForgeDatabase : RoomDatabase() {
    abstract fun dao(): StoryForgeDao

    companion object {
        @Volatile
        private var INSTANCE: StoryForgeDatabase? = null

        fun getInstance(context: Context): StoryForgeDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StoryForgeDatabase::class.java,
                    "storyforge_studio.db"
                ).build().also { INSTANCE = it }
            }
    }
}
