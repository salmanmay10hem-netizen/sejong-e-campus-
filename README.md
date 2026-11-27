# Sejong Pulse — Autonomous ADHD Study Co-Pilot (Android)

Native Kotlin + Jetpack Compose Android app (`kr.ecampus.agent`) upgraded from `EcampusAgent` into the full **Sejong Pulse** ADHD Study Co-Pilot for Sejong University students using Coursemos (`ecampus.sejong.ac.kr`).

## Key Capabilities

- **Dual-Mode Sejong eCampus Sync**
  - **Mode A (WebView Cookie Bridge)**: Sign in once inside the in-app Sejong WebView; `MoodleSession` cookies are captured automatically and stored encrypted via Android Keystore (`EncryptedSharedPreferences`).
  - **Mode B (Encrypted Credentials Fallback)**: Optional encrypted Student ID & password auto-recovery with deep Coursemos parsing (`/mod/assign/view.php`, `/mod/vod/`, `ubboard` notices), polite jitter, and SHA-256 diffing.
- **ADHD Cognitive Engine**
  - **The "Next 1 Thing" Anchor**: Single glowing hero card with a 2-minute frictionless starter step and a **"Make Step 1 Smaller"** button.
  - **Energy State Router**: Switch between *Brain Fog / Low*, *Steady Cruise*, and *Hyperfocus Mode* to dynamically route matching tasks.
  - **Zero-Guilt Liquid Planner**: Interactive timeline with 1-tap **Reflow Day**, **VOD Auto-Slotter**, 10-minute recovery buffers, and 1-tap **Google Calendar** export.
  - **Focus Sprint Studio**: OLED **Liquid Timer Ring**, adaptive presets (10m / 25m / 45m / +10m Flow), pinned single micro-step, on-device procedural **Soundscapes** (*Brown Noise*, *Library Rain*, *Soft Lo-Fi*), AI Body-Double kickoff, and **Distraction Parking Lot** (Brain Dump).
  - **Zen / Calm Mode**: 1-tap toggle freezes AGSL ambient shaders for zero sensory overload.
- **Dual-Mode Gemini Study Lab**
  - Works **100% free without an API key** (offline Korean Coursemos glossary translator, deterministic micro-sparks, FSRS spaced-repetition flashcards, TTS Audio Overview player, and **1-tap Share to your Gemini Pro app**).
  - Or add an optional **Gemini API key** in Settings (encrypted on-device, with automatic PII redaction of student IDs, phone numbers, and emails) for live **Gemini 2.5 Flash & 2.5 Pro** briefings, Socratic tutoring, and Exam War Room roadmaps.
- **Jetpack Glance Home Screen Widget & Smart Notifications**
  - Live **Next 1 Thing** home screen widget with countdown, VOD budget, and 1-tap 10m Spark launch.
  - WorkManager 45-minute background sync with Quiet Hours (23:30–08:00 KST), SHA-256 diff gating, and optional **Telegram Bot Mirror**.

## Build APK

### Via GitHub Actions
1. Push to `main` or open **Actions → Build APK → Run workflow**.
2. Download the `sejong-pulse-apk` artifact (`app-debug.apk`).

### Locally
```bash
./gradlew assembleDebug
```
The built APK is output to `app/build/outputs/apk/debug/app-debug.apk`.
