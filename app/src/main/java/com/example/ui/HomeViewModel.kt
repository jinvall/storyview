package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.CustomHttpImageProvider
import com.example.ai.ExternalAsyncVideoProvider
import com.example.ai.ProviderCapability
import com.example.core.SecureCredentialVault
import com.example.core.StudioPreferences
import com.example.core.StudioSettings
import com.example.data.StoryForgeRepository
import com.example.data.StoryTemplate
import com.example.data.remote.FirestoreSyncRepository
import com.example.di.StoryForgeContainer
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.MediaAsset
import com.example.domain.model.StoryProject
import com.example.domain.model.VisualStyle
import com.example.media.DocumentImporter
import com.example.media.ProjectArchiveManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CloudSyncBannerState {
    data object Idle : CloudSyncBannerState
    data class Synced(val count: Int) : CloudSyncBannerState
    data class Error(val message: String) : CloudSyncBannerState
}

class HomeViewModel(
    private val repository: StoryForgeRepository,
    private val firestoreSync: FirestoreSyncRepository,
    private val preferences: StudioPreferences,
    private val vault: SecureCredentialVault,
    private val archiveManager: ProjectArchiveManager,
    private val capabilitiesFlow: kotlinx.coroutines.flow.Flow<List<ProviderCapability>>,
    private val currentUserId: String
) : ViewModel() {

    val projects: StateFlow<List<StoryProject>> = repository.observeProjects(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val recentMedia: StateFlow<List<MediaAsset>> = repository.observeRecentMediaAssets(16)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val settings: StateFlow<StudioSettings> = preferences.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), StudioSettings())

    val capabilities: StateFlow<List<ProviderCapability>> = capabilitiesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val cloudProjectsState: StateFlow<CloudSyncBannerState> = firestoreSync.observeCloudProjects(currentUserId)
        .map<List<StoryProject>, CloudSyncBannerState> { list -> CloudSyncBannerState.Synced(list.size) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w("HomeVM", "Cloud projects observation error", root)
            emit(CloudSyncBannerState.Error(root.localizedMessage ?: "Cloud sync unavailable"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudSyncBannerState.Idle)

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val customImageEndpoint = vault.observeEndpoint(CustomHttpImageProvider.SLOT_KEY)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "")

    val externalVideoEndpoint = vault.observeEndpoint(ExternalAsyncVideoProvider.SLOT_KEY)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "")

    fun clearStatus() {
        _statusMessage.value = null
    }

    fun createNewProject(
        title: String,
        genre: String = "Drama",
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            val s = settings.value
            val created = repository.createProject(
                userId = currentUserId,
                title = title,
                genre = genre,
                visualStyle = s.defaultStyle,
                aspectRatio = s.defaultAspectRatio,
                frameGranularity = s.defaultFrameGranularity
            )
            onCreated(created.id)
        }
    }

    fun startWalkthroughProject(onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val s = settings.value
            val created = repository.createProject(
                userId = currentUserId,
                title = "Untitled Production",
                genre = "Sci-Fi Drama",
                visualStyle = s.defaultStyle,
                aspectRatio = s.defaultAspectRatio,
                targetDurationSec = 60,
                frameGranularity = s.defaultFrameGranularity.coerceAtLeast(2)
            )
            onCreated(created.id)
        }
    }

    fun createFromTemplate(template: StoryTemplate, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val created = repository.createProject(
                userId = currentUserId,
                title = template.title,
                rawStoryText = template.sampleStory,
                creativeDirection = template.creativeDirection,
                genre = template.genre,
                audience = template.audience,
                visualStyle = template.visualStyle,
                aspectRatio = template.aspectRatio,
                targetDurationSec = template.targetDurationSec,
                frameGranularity = 3
            )
            onCreated(created.id)
        }
    }

    fun importStoryDocument(context: Context, uri: Uri, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            DocumentImporter.importFromUri(context, uri).onSuccess { doc ->
                val baseTitle = doc.fileName.substringBeforeLast('.').replace('_', ' ').ifBlank { "Imported Story" }
                val s = settings.value
                val created = repository.createProject(
                    userId = currentUserId,
                    title = baseTitle,
                    rawStoryText = doc.text,
                    visualStyle = s.defaultStyle,
                    aspectRatio = s.defaultAspectRatio,
                    frameGranularity = s.defaultFrameGranularity
                )
                _statusMessage.value = "Imported ${doc.format} story (${doc.text.length} chars)"
                onCreated(created.id)
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Failed to import story file."
            }
        }
    }

    fun importProjectArchive(uri: Uri, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            archiveManager.importProjectArchive(uri).onSuccess { bundle ->
                val imported = repository.importProjectBundle(bundle, currentUserId)
                _statusMessage.value = "Imported archive: ${imported.title}"
                onCreated(imported.id)
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Failed to import project archive."
            }
        }
    }

    fun duplicateProject(projectId: String) {
        viewModelScope.launch {
            val copy = repository.duplicateProject(projectId, currentUserId)
            _statusMessage.value = if (copy != null) "Duplicated \"${copy.title}\"" else "Duplicate failed"
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
            _statusMessage.value = "Project deleted"
        }
    }

    fun pullCloudProjectsToLocal() {
        viewModelScope.launch {
            _statusMessage.value = "Checking cloud projects..."
            // Trigger sync for any local projects with cloudSyncEnabled
            val local = projects.value
            var synced = 0
            for (p in local) {
                if (p.cloudSyncEnabled) {
                    if (repository.syncProjectToCloud(p.id).isSuccess) synced++
                }
            }
            _statusMessage.value = "Synced $synced project(s) with Firestore cloud."
        }
    }

    fun setDarkTheme(enabled: Boolean) = viewModelScope.launch { preferences.setDarkTheme(enabled) }
    fun setAutoSave(enabled: Boolean) = viewModelScope.launch { preferences.setAutoSave(enabled) }
    fun setCloudSync(enabled: Boolean) = viewModelScope.launch { preferences.setCloudSync(enabled) }
    fun setWarnOnPaid(enabled: Boolean) = viewModelScope.launch { preferences.setWarnOnPaidGeneration(enabled) }
    fun setDefaultStyle(style: VisualStyle) = viewModelScope.launch { preferences.setDefaultStyle(style) }
    fun setDefaultAspect(aspect: AspectRatioOption) = viewModelScope.launch { preferences.setDefaultAspectRatio(aspect) }
    fun setSelectedImageProvider(id: String) = viewModelScope.launch { preferences.setSelectedImageProvider(id) }
    fun setSelectedVideoProvider(id: String) = viewModelScope.launch { preferences.setSelectedVideoProvider(id) }

    fun saveCustomImageProviderConfig(endpoint: String, apiKey: String) {
        viewModelScope.launch {
            vault.saveEndpointConfig(CustomHttpImageProvider.SLOT_KEY, endpoint)
            if (apiKey.isNotBlank()) vault.saveSecret(CustomHttpImageProvider.SLOT_KEY, apiKey)
            _statusMessage.value = "Saved Custom Image API settings securely in Android Keystore."
        }
    }

    fun clearCustomImageKey() {
        viewModelScope.launch {
            vault.saveSecret(CustomHttpImageProvider.SLOT_KEY, "")
            _statusMessage.value = "Cleared Custom Image API key."
        }
    }

    fun saveExternalVideoProviderConfig(endpoint: String, apiKey: String) {
        viewModelScope.launch {
            vault.saveEndpointConfig(ExternalAsyncVideoProvider.SLOT_KEY, endpoint)
            if (apiKey.isNotBlank()) vault.saveSecret(ExternalAsyncVideoProvider.SLOT_KEY, apiKey)
            _statusMessage.value = "Saved External Video API settings securely in Android Keystore."
        }
    }

    fun clearExternalVideoKey() {
        viewModelScope.launch {
            vault.saveSecret(ExternalAsyncVideoProvider.SLOT_KEY, "")
            _statusMessage.value = "Cleared External Video API key."
        }
    }

    companion object {
        fun provideFactory(context: Context, userId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val c = StoryForgeContainer.getInstance(context)
                HomeViewModel(
                    repository = c.repository,
                    firestoreSync = c.firestoreSync,
                    preferences = c.preferences,
                    vault = c.credentialVault,
                    archiveManager = c.archiveManager,
                    capabilitiesFlow = c.providerRegistry.observeCapabilities(),
                    currentUserId = userId
                )
            }
        }
    }
}
