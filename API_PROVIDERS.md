# AI & Media Providers Guide

StoryForge uses a modular `ProviderRegistry` so narrative, image, video, and audio engines can be discovered dynamically with honest capability and cost metadata.

## 1. Built-In Narrative, Storyboard & Creative Director
- **Provider**: `FirebaseGeminiNarrativeProvider` (`firebase_gemini_narrative`)
- **Models**: `gemini-4-hydrogen` (`ThinkingLevel.LOW`, 25s timeout) with automatic failover to `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`, 35s timeout).
- **Authentication**: Secured automatically via Firebase App Check (`AppCheckInit.kt`). No client API key is stored in `.env` or source code.

## 2. Image Generation Providers
- **Gemini Nano Banana 2.1 (`firebase_gemini_nano_banana`)**: Fast built-in storyboard image synthesis & multimodal reference conditioning (`1K`, `2K`, `4K`).
- **Gemini 3 Pro Image (`firebase_gemini_pro_image`)**: High-fidelity hero frame and typography generation.
- **Custom HTTP Image API (`custom_http_image`)**: Optional user-configured REST endpoint (`POST` JSON `{ prompt, aspect_ratio, style }` returning `image_base64` or `url`). Requires configuring an endpoint URL and Bearer API key in **Providers & Settings** (encrypted with AndroidKeyStore AES-256-GCM).

## 3. Video Generation Providers
- **Media3 Motion Animatic (`media3_animatic_local`)**: Built-in on-device video renderer using Android `MediaCodec` + `Surface` to render real H.264 `.mp4` camera-motion clips (Pan, Tilt, Dolly In/Out, Tracking, Handheld) directly from approved storyboard frame images at zero API cost.
- **External AI Video API (`external_async_video`)**: Pluggable async REST video provider (`POST` job creation returning `{ job_id }`, `GET /{job_id}` polling status `processing` / `completed` with `video_url`, `DELETE /{job_id}` cancellation). Requires user-supplied endpoint URL and Bearer token in **Providers & Settings**.

## 4. Audio & Narration
- **On-Device Studio Narration (`android_tts_local`)**: Synthesizes local `.wav` dialogue and narration tracks via Android `TextToSpeech` with zero network cost.
