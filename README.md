# Animax AI

An Android studio app built with **Kotlin** and **Jetpack Compose** that transforms story scripts into cinematic **2.5D animated movie** productions with locked character consistency, dynamic camera choreography, synchronized voice-over & subtitles, AI-generated keyframes/portraits, and downloadable **H.264 MP4** exports.

## Features

- **Director Studio**: Paste or write a full story script (or pick a quick starter preset), attach character/background reference photos via Android Photo Picker, and configure voice language, voice cast, art style, music mood, target duration, and output resolution (1080p / 4K, 60 FPS).
- **AI Production Pipeline (Firebase AI Logic)**: Uses `gemini-4-hydrogen` with automatic failover to `gemini-3.5-flash-lite` to produce structured scenes, dynamic shots, lighting/weather/particle cues, SFX tags, and punctuated subtitles without requiring a client-side Gemini API key.
- **2.5D Keyframe & Portrait Generation**: Generates 16:9 shot keyframes and 1:1 locked character model-sheet portraits via `gemini-nano-banana-2.1`.
- **Cinema 2.5D Preview Player**: Live 60 FPS Compose `Canvas` viewport with parallax camera motion (Dolly, Orbit, Crane, Pan, Zoom, Tracking), weather/particle effects (Rain, Snow, Fog, Dust, Smoke, Fire, Magic), synchronized subtitles, on-device `TextToSpeech` narration, and procedural `AudioTrack` ambient score.
- **Cast & World Bible**: Tracks locked character consistency attributes (face, hair, clothes, age, height, body shape, accessories, expressions, movement, lip-sync style) and environment specs.
- **Cloud Sync & Auth**: Saves movie projects and export history per user in **Cloud Firestore** with **Google Sign-In** (Jetpack Credential Manager) and tested zero-trust security rules (`firestore.rules`).
- **Real MP4 / SRT / JSON Export**: Encodes downloadable H.264 `.mp4` videos on device using `MediaCodec` + `MediaMuxer` (saved via `MediaStore`), plus shareable `.srt` subtitle files and `.json` production scripts.

## Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose, Material 3, adaptive NavigationBar / NavigationRail
- **AI & Cloud**: Firebase AI Logic (`firebase-ai`), Firebase App Check, Cloud Firestore, Firebase Auth (Credential Manager / Google Sign-In)
- **Media**: Android `MediaCodec` / `MediaMuxer` (H.264 MP4), `TextToSpeech`, `AudioTrack`, Coil, Android Photo Picker
- **Fonts**: Space Grotesk, Plus Jakarta Sans, JetBrains Mono (bundled in `app/src/main/res/font/`)

## Project Setup

1. Open the project in **Android Studio** (or build via `./gradlew assembleDebug`).
2. Firebase configuration:
   - `app/google-services.json` and `app/src/main/res/values/firebase_applet_config.xml` define the Firebase project, named Firestore database ID (`firestore_database_id`), and reCAPTCHA Enterprise App Check key.
   - If you fork this repository to your own Firebase project, enable **Firestore**, **Authentication (Google Sign-In)**, **Firebase AI Logic**, and **App Check**, register your app's SHA-1/SHA-256 signing fingerprints, and deploy `firestore.rules`.
3. No client-side `GEMINI_API_KEY` is needed—AI calls authenticate via Firebase App Check.
4. Security rules tests:
   ```bash
   firebase emulators:exec --only firestore --project demo-no-project "node --test firestore.test.js"
   ```

## GitHub Actions (Build APK)

A ready-to-use workflow is included at `.github/workflows/android-build.yml`. Every push to `main` (or manual **Run workflow** trigger from the **Actions** tab) builds the debug APK and uploads it as the downloadable `AnimaxAI-debug-apk` artifact.

- Optional: add a `DEBUG_KEYSTORE_BASE64` repository secret so the CI-built APK uses the same signing certificate SHA-1/SHA-256 registered for Google Sign-In in Firebase.

## License

Add your preferred license file (e.g., MIT) before public distribution.
