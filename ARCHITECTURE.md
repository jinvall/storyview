# StoryForge Architecture

## Layer Breakdown

- **`core/`**:
  - `AppCheckInit.kt`: Configures Firebase App Check (`DebugAppCheckProviderFactory` in debug builds, `RecaptchaAppCheckProviderFactory` in release builds) before any Firebase API calls.
  - `SecureCredentialVault.kt`: Hardware-backed `AndroidKeyStore` AES-256-GCM encryption wrapping DataStore preferences for optional 3rd-party HTTP provider credentials.
  - `StudioPreferences.kt`: DataStore-backed UI theme, auto-save, cloud sync, paid-generation confirmation, and default provider settings.
- **`domain/model/`**:
  - `DomainModels.kt`: Immutable Kotlin `@Serializable` domain models (`StoryProject`, `StoryAnalysis`, `CharacterProfile`, `LocationProfile`, `StoryScene`, `StoryboardFrame`, `MediaAsset`, `TimelineClip`, `AudioCue`, `GenerationJob`, `ExportRecord`, `ProjectBundle`).
- **`data/`**:
  - `local/`: Room database (`StoryForgeDatabase`, `StoryForgeDao`, `RoomEntities.kt`) using `kotlinx.serialization` converters and transactional `saveFullBundle` / `replaceStoryboard`.
  - `remote/`: `FirestoreSyncRepository.kt`, `FirestoreModels.kt`, and `FirestoreErrorHandler.kt` enforcing named DB (`R.string.firestore_database_id`), `@DocumentId` safety, `@ServerTimestamp` ESTIMATE snapshots, and `users/{uid}/projects/{projectId}` ownership isolation.
  - `StoryForgeRepository.kt`: Local-first source of truth coordinating Room state, frame/scene/timeline reordering, duplication, and optional cloud backup.
- **`ai/`**:
  - `AiProviderInterfaces.kt`: Modular provider contracts (`NarrativeAnalysisProvider`, `StoryboardGenerationProvider`, `CreativeDirectorProvider`, `ImageGenerationProvider`, `VideoGenerationProvider`, `AudioNarrationProvider`).
  - `FirebaseGeminiNarrativeProvider.kt`: Uses `Firebase.ai.generativeModel` (`gemini-4-hydrogen` primary with `gemini-3.5-flash-lite` failover) and `Schema.obj(...)` structured JSON outputs.
  - `FirebaseGeminiImageProvider.kt`: Uses `gemini-nano-banana-2.1` and `gemini-3-pro-image` with `ImageConfig` (`AspectRatio`, `ImageSize`) and multimodal character/location reference conditioning.
  - `ExternalHttpProviders.kt`: `CustomHttpImageProvider`, `ExternalAsyncVideoProvider` (async job submit + polling + cancellation), and `Media3AnimaticVideoProvider` (on-device camera-motion MP4 renderer).
  - `AndroidTtsAudioProvider.kt`: Local WAV speech synthesis using Android `TextToSpeech.synthesizeToFile`.
- **`media/` & `workers/`**:
  - `DocumentImporter.kt`, `MediaStorageManager.kt`, `StoryboardPdfExporter.kt`, `ProjectArchiveManager.kt`, `TimelineVideoCompiler.kt` (`Media3 Transformer`), and `StoryboardBatchWorker.kt` (`WorkManager`).
- **`ui/`**:
  - `MainActivity.kt` & `auth/AuthScreen.kt`: Reactive `FirebaseAuth` gating with Jetpack Credential Manager Google Sign-In (`GetSignInWithGoogleOption` + `GetGoogleIdOption`).
  - `HomeViewModel.kt`, `StudioViewModel.kt`, and adaptive Compose Material 3 screens (`NavigationBar` on compact/medium, `NavigationRail` on expanded screens).
