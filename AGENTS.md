# SmartGlassesNotes Project Instructions

The parent `../AGENTS.md` applies.

## Purpose and scope

`SmartGlassesNotes` (displayed as `Smart Glasses Notes`) is an independent Android application for private, hands-free notes captured through Ray-Ban Meta glasses. The application must not depend on ChatGPT, hosted transcription, a custom backend, or any external AI service for its core note flow.

## Durable architecture

- Kotlin, Gradle Kotlin DSL, Jetpack Compose, JVM 17, `minSdk 31`, `compileSdk 36`, and `targetSdk 36`.
- The phone is the edge-compute device; do not assume custom code or models can run on Ray-Ban Meta Gen 2.
- Treat stable capture from the glasses microphone over Android Bluetooth communication routing as a hard go/no-go prerequisite.
- Continuous listening must run in a microphone foreground service with visible Android notification and permission handling.
- Keep wake-word detection, voice activity detection, speech understanding, action validation, note storage, and TTS local to the phone.
- Use the Apache-2.0 Vosk Android runtime only for grammar-constrained wake, note-ending, cancellation, and service commands. Portuguese (`pt-BR`) uses the bundled `vosk-model-small-pt-0.3`; English (`en-US`) and Spanish (`es-ES`) download their official small Vosk models on first selection. Load only the selected language model. Transcribe bounded note audio in batch with the vendored MIT-licensed `whisper.cpp` v1.9.1 runtime and multilingual Whisper `small-q5_1`, passing the selected language (`pt`, `en`, or `es`) explicitly. Build native code only for `arm64-v8a` initially. Do not add network recognition as a fallback.
- Download official Whisper and optional Vosk language models only when required, validate pinned hashes, and store extracted models in private app storage. Network access is allowed only for this explicit model acquisition; recognition and transcription remain local. Removing app data may require downloading the models again.
- Load Whisper only for bounded batch transcription, retain it for up to five minutes after its latest use to accelerate consecutive notes, then release it while waiting. Always release it when the service stops. Route acknowledgement tones explicitly to the selected Bluetooth communication device.
- Keep language definitions centralized in `SpeechLanguage`; do not mix several wake languages in one active recognizer. Portuguese remains the default and preserves its conservative variants without accepting `anotação` alone. English and Spanish are the first optional languages and must remain labeled experimental until physically validated by fluent speakers. Add German, Italian, Chinese, Japanese, or Korean only with a compatible local model, natural phrases reviewed by a fluent speaker, pinned download integrity, and tests. While dictating, save after four seconds of silence or a configured language-specific ending phrase; omit the ending command from the saved note. Recognition text may exist transiently in memory, but continuous audio and intermediate transcripts must not be persisted.
- Keep continuous audio in a bounded in-memory buffer. Do not persist audio except during an explicit diagnostic recording or when the user explicitly chooses an audio note.
- Validate AI-produced actions through deterministic application rules before storing or executing them.
- Store notes locally. External export or synchronization must be optional and require a separate product decision.
- Allow explicit multi-selection for permanent local deletion with confirmation and for user-initiated Android text sharing. Join selected notes into one payload separated by blank paragraphs; do not integrate directly with a third-party account or bypass the Android share chooser.
- Add Meta Wearables DAT only when a feature requires it; standard Android Bluetooth audio routing is the source of truth for the microphone feasibility probe.

## Build isolation

- Source remains under OneDrive.
- Keep Gradle project cache and all generated build artifacts under `~/.gradle/project-caches/smartglassesnotes` and `~/.gradle/project-builds/smartglassesnotes`.
- Apply build-output isolation centrally so every future module inherits it.

## Verification

Run `assembleDebug`, `test`, and `lint`. Physical validation must distinguish the glasses microphone from the phone microphone by placing or covering the phone away from the speaker, and must include a background/screen-off test.

## Public repository and releases

- The canonical public repository is `https://github.com/edsonlima2000/SmartGlassesNotes`.
- Keep the README useful to an international community with an English overview and Portuguese operating/build documentation. Accept issues and contributions in either language.
- Keep repository Topics focused on smart glasses, Ray-Ban Meta, Android/Kotlin, offline voice notes, Bluetooth audio, Vosk, and Whisper.cpp; update them when the product scope materially changes.
- Original application code is MIT-licensed. Preserve `LICENSE`, `THIRD_PARTY_NOTICES.md`, and every vendored component's own license; do not imply that third-party code or models are relicensed by the application license.
- Maintain `CONTRIBUTING.md`, structured bug/feature issue forms, and `artwork/social-preview.jpg` alongside behavior that changes their guidance.
- Public releases are source-only until a production signing and distribution strategy is explicitly adopted. Do not attach debug-signed APKs as production releases.
- Use semantic release tags beginning with the experimental `v0.1.0` release and document physical-device validation and material privacy/model changes in release notes.

## Maintaining these instructions

Update this file in the same change whenever a durable architectural, privacy, model, storage, build, or release decision changes. Do not rely on conversation history.
