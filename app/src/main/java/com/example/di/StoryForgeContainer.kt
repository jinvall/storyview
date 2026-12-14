package com.example.di

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.example.ai.AndroidTtsAudioProvider
import com.example.ai.CustomHttpImageProvider
import com.example.ai.ExternalAsyncVideoProvider
import com.example.ai.FirebaseGeminiImageProvider
import com.example.ai.FirebaseGeminiNarrativeProvider
import com.example.ai.LocalPreVizSlateProvider
import com.example.ai.ProviderRegistry
import com.example.core.SecureCredentialVault
import com.example.core.StudioPreferences
import com.example.data.StoryForgeRepository
import com.example.data.local.StoryForgeDatabase
import com.example.data.remote.FirestoreSyncRepository
import com.example.media.Media3AnimaticVideoProvider
import com.example.media.MediaStorageManager
import com.example.media.ProjectArchiveManager
import com.example.media.StoryboardPdfExporter
import com.example.media.TimelineVideoCompiler

@OptIn(UnstableApi::class)
class StoryForgeContainer private constructor(context: Context) {

    private val appContext = context.applicationContext

    val database: StoryForgeDatabase by lazy { StoryForgeDatabase.getInstance(appContext) }
    val preferences: StudioPreferences by lazy { StudioPreferences(appContext) }
    val credentialVault: SecureCredentialVault by lazy { SecureCredentialVault(appContext) }
    val mediaStorage: MediaStorageManager by lazy { MediaStorageManager(appContext) }
    val pdfExporter: StoryboardPdfExporter by lazy { StoryboardPdfExporter(mediaStorage) }
    val archiveManager: ProjectArchiveManager by lazy { ProjectArchiveManager(appContext, mediaStorage) }
    val timelineCompiler: TimelineVideoCompiler by lazy { TimelineVideoCompiler(appContext, mediaStorage) }

    val firestoreSync: FirestoreSyncRepository by lazy { FirestoreSyncRepository(appContext) }
    val repository: StoryForgeRepository by lazy {
        StoryForgeRepository(database.dao(), firestoreSync)
    }

    val providerRegistry: ProviderRegistry by lazy {
        val narrative = FirebaseGeminiNarrativeProvider()
        val localPreVizSlate = LocalPreVizSlateProvider()
        val nanoBanana = FirebaseGeminiImageProvider(
            modelName = "gemini-nano-banana-2.1",
            providerId = "firebase_gemini_nano_banana",
            displayName = "Gemini Nano Banana 2.1"
        )
        val proImage = FirebaseGeminiImageProvider(
            modelName = "gemini-3-pro-image",
            providerId = "firebase_gemini_pro_image",
            displayName = "Gemini 3 Pro Image"
        )
        val customImage = CustomHttpImageProvider(credentialVault)
        val animaticVideo = Media3AnimaticVideoProvider(appContext, mediaStorage)
        val externalVideo = ExternalAsyncVideoProvider(credentialVault, mediaStorage.videosDir)
        val ttsAudio = AndroidTtsAudioProvider(appContext, mediaStorage.audioDir)

        ProviderRegistry(
            narrativeProvider = narrative,
            storyboardProvider = narrative,
            creativeDirector = narrative,
            imageProviders = listOf(localPreVizSlate, nanoBanana, proImage, customImage),
            videoProviders = listOf(animaticVideo, externalVideo),
            audioProviders = listOf(ttsAudio),
            vault = credentialVault
        )
    }

    companion object {
        @Volatile
        private var INSTANCE: StoryForgeContainer? = null

        fun getInstance(context: Context): StoryForgeContainer =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: StoryForgeContainer(context).also { INSTANCE = it }
            }
    }
}
