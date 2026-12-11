# StoryForge Roadmap & Production Status

## Implemented
- [x] Firebase AI Logic narrative analysis, concept expansion, storyboard generation, and Creative Director continuity audit
- [x] Firebase App Check (`DebugAppCheckProviderFactory` + `RecaptchaAppCheckProviderFactory`)
- [x] Google Sign-In via Jetpack Credential Manager + per-user Firestore cloud backup (`users/{uid}/projects/{projectId}`)
- [x] Room local-first persistence with auto/manual save, duplication, and ZIP/JSON archive import/export
- [x] Multi-format story import (`.txt`, `.fountain`, `.fdx`, `.docx`, text-stream `.pdf`)
- [x] Character & Location Consistency Engine with canonical reference generation and `PickVisualMedia` uploads
- [x] 5-mode Storyboard Studio (Grid, Horizontal Timeline, Scene-by-Scene, Fullscreen Viewer, Script Sync)
- [x] Photo generation (`1K`/`2K`/`4K`) with candidate preservation and explicit overwrite confirmation
- [x] Video generation via built-in Media3 Motion Animatic MP4 renderer & pluggable External Async Video API
- [x] Audio TTS WAV narration, ExoPlayer sequence preview, and Media3 Transformer H.264/AAC MP4 compilation
- [x] Storyboard PDF & Image Sequence ZIP export with SAF Save As and `FileProvider` sharing
- [x] Automated JVM unit tests, Robolectric CUJ tests, and Firestore security rules emulator tests

## Future Enhancements
- [ ] Direct multi-track waveform scrubber and custom background score ducking in `TimelineVideoCompiler`
- [ ] Real-time collaborative multi-editor project sharing via invited team member UIDs in Firestore
- [ ] Optional on-device quantized local model adapter slot for offline storyboard drafting
