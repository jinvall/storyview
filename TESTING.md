# StoryForge Testing Guide

## 1. Local JVM & Robolectric Test Suite
Run all Kotlin unit tests and Robolectric UI/persistence/export tests:

```bash
./gradlew :app:testDebugUnitTest
```

### Covered Areas
- **`StoryForgePipelineUnitTest.kt`**:
  - Structured JSON parsing of narrative analysis, characters, wardrobe timelines, locations, scenes, and shot metadata (`NarrativeJsonParser`).
  - Character & location consistency prompt assembly (`PromptBuilder`).
  - Deterministic mock `ImageGenerationProvider` and `VideoGenerationProvider` flow validation, plus graceful API timeout/504 failure handling.
  - Cumulative timeline sequence synchronization calculations.
- **`ExampleRobolectricTest.kt`**:
  - Brand resource verification (`app_name == "StoryForge"`).
  - Room in-memory persistence, frame reordering, and project duplication (`StoryForgeRepository`).
  - Storyboard PDF export (`StoryboardPdfExporter`) and Project Archive ZIP round-trip export/re-import (`ProjectArchiveManager`).
  - Multi-format document extraction (`DocumentImporter` for DOCX `word/document.xml`, Final Draft `.fdx`, and PDF text streams).
  - Jetpack Compose UI rendering of `AuthScreen` and interactive `google_sign_in_button` (`createComposeRule`).

## 2. Firestore Security Rules Unit Tests
With the local Firestore emulator running on `127.0.0.1:8085`:

```bash
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

Validates:
- Unauthenticated read/write denial.
- Cross-user `users/{otherUid}/...` read/write denial.
- Owner write validation matching Kotlin `FirestoreProjectDoc` payloads and `createdAt` immutability.
