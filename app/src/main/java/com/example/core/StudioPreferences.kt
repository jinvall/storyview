package com.example.core

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.VisualStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioPrefsDataStore by preferencesDataStore(name = "storyforge_studio_prefs")

data class StudioSettings(
    val darkTheme: Boolean = true,
    val autoSaveEnabled: Boolean = true,
    val cloudSyncEnabled: Boolean = true,
    val warnOnPaidGeneration: Boolean = true,
    val defaultStyle: VisualStyle = VisualStyle.CINEMATIC,
    val defaultAspectRatio: AspectRatioOption = AspectRatioOption.RATIO_16_9,
    val defaultFrameGranularity: Int = 3,
    val selectedImageProviderId: String = "firebase_gemini_nano_banana",
    val selectedVideoProviderId: String = "media3_animatic_local",
    val selectedAudioProviderId: String = "android_tts_local"
)

class StudioPreferences(private val context: Context) {

    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val AUTO_SAVE = booleanPreferencesKey("auto_save")
        val CLOUD_SYNC = booleanPreferencesKey("cloud_sync")
        val WARN_PAID = booleanPreferencesKey("warn_paid_generation")
        val DEFAULT_STYLE = stringPreferencesKey("default_style")
        val DEFAULT_ASPECT = stringPreferencesKey("default_aspect")
        val FRAME_GRANULARITY = intPreferencesKey("frame_granularity")
        val IMAGE_PROVIDER = stringPreferencesKey("image_provider")
        val VIDEO_PROVIDER = stringPreferencesKey("video_provider")
        val AUDIO_PROVIDER = stringPreferencesKey("audio_provider")
    }

    val settings: Flow<StudioSettings> = context.studioPrefsDataStore.data.map { prefs ->
        StudioSettings(
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            autoSaveEnabled = prefs[Keys.AUTO_SAVE] ?: true,
            cloudSyncEnabled = prefs[Keys.CLOUD_SYNC] ?: true,
            warnOnPaidGeneration = prefs[Keys.WARN_PAID] ?: true,
            defaultStyle = VisualStyle.fromName(prefs[Keys.DEFAULT_STYLE]),
            defaultAspectRatio = AspectRatioOption.fromName(prefs[Keys.DEFAULT_ASPECT]),
            defaultFrameGranularity = (prefs[Keys.FRAME_GRANULARITY] ?: 3).coerceIn(1, 10),
            selectedImageProviderId = prefs[Keys.IMAGE_PROVIDER] ?: "firebase_gemini_nano_banana",
            selectedVideoProviderId = prefs[Keys.VIDEO_PROVIDER] ?: "media3_animatic_local",
            selectedAudioProviderId = prefs[Keys.AUDIO_PROVIDER] ?: "android_tts_local"
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.studioPrefsDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setAutoSave(enabled: Boolean) {
        context.studioPrefsDataStore.edit { it[Keys.AUTO_SAVE] = enabled }
    }

    suspend fun setCloudSync(enabled: Boolean) {
        context.studioPrefsDataStore.edit { it[Keys.CLOUD_SYNC] = enabled }
    }

    suspend fun setWarnOnPaidGeneration(enabled: Boolean) {
        context.studioPrefsDataStore.edit { it[Keys.WARN_PAID] = enabled }
    }

    suspend fun setDefaultStyle(style: VisualStyle) {
        context.studioPrefsDataStore.edit { it[Keys.DEFAULT_STYLE] = style.name }
    }

    suspend fun setDefaultAspectRatio(aspect: AspectRatioOption) {
        context.studioPrefsDataStore.edit { it[Keys.DEFAULT_ASPECT] = aspect.name }
    }

    suspend fun setDefaultFrameGranularity(granularity: Int) {
        context.studioPrefsDataStore.edit { it[Keys.FRAME_GRANULARITY] = granularity.coerceIn(1, 10) }
    }

    suspend fun setSelectedImageProvider(id: String) {
        context.studioPrefsDataStore.edit { it[Keys.IMAGE_PROVIDER] = id }
    }

    suspend fun setSelectedVideoProvider(id: String) {
        context.studioPrefsDataStore.edit { it[Keys.VIDEO_PROVIDER] = id }
    }

    suspend fun setSelectedAudioProvider(id: String) {
        context.studioPrefsDataStore.edit { it[Keys.AUDIO_PROVIDER] = id }
    }
}
