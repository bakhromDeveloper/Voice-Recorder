# Voice-Recorder

A small Android voice recorder that captures raw microphone audio with `AudioRecord`, applies the platform noise suppressor and exports the result as a standard WAV file.

## Features

- Records 44.1 kHz, 16-bit mono PCM on a background thread
- Uses the `VOICE_COMMUNICATION` audio source and attaches `NoiseSuppressor` when the device supports it
- Converts the raw `.pcm` recording to `.wav` by writing the 44-byte RIFF/WAVE header by hand (`PcmToWavConverter`)
- Runtime `RECORD_AUDIO` permission handling with the Activity Result API
- Files are saved to the app's external files directory (`recorded_audio.pcm` / `recorded_audio.wav`)

## Tech stack

- Kotlin
- `AudioRecord`, `NoiseSuppressor`, `MediaRecorder` (Android media APIs)
- AndroidX AppCompat, Material Components, ConstraintLayout

## Project structure

| File | Purpose |
| --- | --- |
| `MainActivity.kt` | Record / Stop buttons, permission request, starts the WAV conversion |
| `NoiseSuppressingVoiceRecorder.kt` | PCM recording with noise suppression |
| `VoiceRecorder.kt` | Simpler `MediaRecorder`-based recorder, kept for comparison |
| `PcmToWavConverter.kt` | Wraps raw PCM data in a WAV container |

## Build and run

Requirements: Android Studio, JDK 11+, Android SDK 36. Min SDK is 24.

```bash
git clone https://github.com/bakhromDeveloper/Voice-Recorder.git
cd Voice-Recorder
./gradlew installDebug
```

Tap **Record**, allow microphone access, then tap **Stop** — the path of the saved WAV file is shown in a toast.

## Author

Bakhrom Primqulov — [bakhromdeveloper.github.io](https://bakhromdeveloper.github.io)
