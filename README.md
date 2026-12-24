# Jarvis AI — Android Voice Assistant

A pure monochrome, voice-first Android AI assistant built with Kotlin, Jetpack Compose, Gemini Live API (WebSockets via OkHttp), Vosk offline wake-word detection, Android Keystore AES-256-GCM encrypted preferences, Room local database, and user-authorized native phone controls.

## Architecture (`com.jarvis.assistant`)
- `audio/` — Single-owner `MicrophoneCoordinator` and low-latency `AudioStreamEngine` (16kHz PCM AEC/NS capture, 24kHz Gemini Live playback with barge-in flush).
- `live/` — `GeminiLiveClient` (OkHttp WebSocket with reconnection, 10s inactivity timeout, live voice preview) and `GeminiRestClient` (`x-goog-api-key` header for coding & prompt workspaces).
- `wake/` — `VoskWakeWordManager` on-device wake-word spotting (`Hey Jarvis`, `OK Jarvis`, `Jarvis`) with path-safe SAF `.zip` model import.
- `service/` — `JarvisWakeService` (`foregroundServiceType="microphone"`) and `JarvisAccessibilityService` (sensitive app blocklist + password-field refusal).
- `data/` — `SecurePreferences` (Android Keystore AES-256-GCM), `JarvisDatabase` (Room), `JarvisDao`, and `JarvisRepository` with verified deletion checks.
- `memory/` — `MemoryManager` handling Hindi/English/Hinglish memory & history voice commands with separate long-term memory storage and confirmation-gated deletion.
- `coding/` — `CodingEngine` supporting 19 languages/stacks, multi-file project parsing, and **Linux / Kali Linux general software development mode** (strictly separated from cybersecurity/exploitation activities).
- `promptengine/` — `PromptEngine` generating structured master prompts across 14 categories with missing-info checks and negative prompts.
- `tools/` — `PhoneController` preferring native Android APIs (`PackageManager`, `AlarmClock`, `AudioManager`, `CameraManager`, `ACTION_DIAL` with confirmation) before AccessibilityService fallback.
- `ui/` — Pure Black / Pure White monochrome UI featuring the **700-particle animated 3D Fibonacci sphere orb** (`FibonacciOrb`).

## Setup Instructions
1. **Gemini API Key** (no Firebase, no hardcoded keys):
   - Launch Jarvis -> **Settings** -> **1. API Key & Gemini Models**.
   - Enter your Gemini API key; it is encrypted at rest using Android Keystore AES-256-GCM and excluded from cloud backups.
   - Select or enter a supported Gemini Live WebSocket model ID (`models/gemini-2.5-flash-native-audio-preview-09-25` by default).
2. **Offline Wake Word (Vosk)**:
   - Download an offline Vosk acoustic model archive (for example, `vosk-model-small-en-us-0.15.zip`).
   - Open **Settings -> 3. Offline Wake Word (Vosk) -> IMPORT MODEL ZIP** to import it safely via the Android document picker (zero storage permissions needed).
   - Enable the toggle and grant Microphone & Notification permissions.
   - Tap the battery icon to exclude Jarvis from battery optimization for reliable screen-off listening where Android permits.
3. **Phone Control (Optional)**:
   - Native controls (flashlight, volume, media, alarms, timers, apps, websites) work directly.
   - For screen scroll/tap/non-sensitive text entry, open **Settings -> 5. Phone Control Permission -> ENABLE ACCESSIBILITY** and turn on **Jarvis Phone Control**.
   - Banking, UPI, wallet, authenticator, and password manager apps are strictly blocked.

## Security & Integrity Notes
- Zero hardcoded API keys, zero Firebase, zero mandatory login.
- Sensitive preferences and local database are excluded from Android auto-backup.
- History deletion is **always confirmation-gated**, verifies remaining row count before reporting success, and never removes saved long-term memories.
- Generated code is labeled `GENERATED — NOT EXECUTED` and is never executed automatically.
- All screen text inspected via AccessibilityService is treated strictly as untrusted data.

## Build
```bash
./gradlew :app:assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`

*Note: Hardware microphone/AEC, torch hardware, Vosk screen-off wake word, and live AccessibilityService flows require verification on a physical Android device.*
