# StoryForge — AI Storyboard, Image & Video Production Studio

**StoryForge** is a production-quality Android application built with **Kotlin**, **Jetpack Compose (Material 3)**, **Firebase AI Logic**, **Firebase Firestore**, **Room**, and **Media3** that transforms stories, scripts, and concepts into structured visual storyboards, consistent character/location artwork, narrated animatics, and compiled H.264/AAC MP4 sequences.

## Core Capabilities

- **Multi-Format Story Input & Expansion**: Rich story/screenplay editor supporting TXT, Fountain, Final Draft (`.fdx`), DOCX, and text-stream PDF import, plus AI concept expansion and creative direction controls.
- **Narrative Analysis & Storyboard Generation**: Structured Gemini JSON extraction of characters, relationships, wardrobe timelines, locations, props, chronology, scenes, and multi-shot frames without silently rewriting the user's story.
- **5-Mode Interactive Storyboard Workspace**:
  1. Storyboard Grid (drag-and-drop & arrow reordering)
  2. Horizontal Cinematic Timeline
  3. Scene-by-Scene Editor
  4. Full-Screen Frame Viewer
  5. Script & Storyboard Synchronized View
- **Photo Generation & Reference Conditioning**: Per-frame visual generation (`1K`, `2K`, `4K`) using Firebase AI Logic (`gemini-nano-banana-2.1` / `gemini-3-pro-image`) with character & location visual reference conditioning, `PickVisualMedia` uploads, candidate galleries, and explicit overwrite protection for approved shots.
- **Video Generation & Sequence Compilation**: On-device **Media3 Motion Animatic** MP4 rendering (with Ken Burns camera-motion matrices) plus pluggable **External Async Video REST API** support, live **Media3 ExoPlayer** sequence preview, and **Media3 Transformer** H.264/AAC MP4 compilation.
- **Audio & Narration**: On-device `AndroidTtsAudioProvider` synthesizing synchronized WAV narration tracks per frame and timeline cue.
- **Export & Portable Archives**: Print-ready Storyboard PDFs, Image Sequence ZIPs, Compiled MP4 videos, and full Project Archive ZIPs with `FileProvider` sharing and Storage Access Framework (`CreateDocument`).

## Quick Start

1. Open the project in Android Studio or build via Gradle (`./gradlew :app:assembleDebug`).
2. Firebase AI Logic, App Check (`DebugAppCheckProviderFactory` in debug / `RecaptchaAppCheckProviderFactory` in release), Auth (Google Sign-In via Credential Manager), and Firestore (`ai-studio-android-storyfor-d725176f-2195-432d-9052-d91203d6a3d8`) are pre-wired via `app/google-services.json` and `firebase_applet_config.xml`.
3. Optional 3rd-party HTTP image or async video endpoints can be added inside **Providers & Settings** and are encrypted at rest with **AndroidKeyStore AES-256-GCM**.

See `OVERVIEW.md`, `ARCHITECTURE.md`, `API_PROVIDERS.md`, `TESTING.md`, and `TODO.md` for deeper technical guides.
