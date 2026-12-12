# Voice-Recorder

An Android voice recorder with a built-in sound-enhancement chain. Recordings are kept untouched as lossless WAV; style, tone, noise reduction, boost and trim are applied live on playback and rendered only when you export — so every edit can be changed or undone at any time.

Recording and playback keep running in the background, and the app can record phone calls automatically.

## Screenshots

| Record | Track | Tools | Tone |
| --- | --- | --- | --- |
| ![Recording screen](screenshots/record.png) | ![Track playback](screenshots/track.png) | ![Tools](screenshots/tools.png) | ![Tone tool](screenshots/tone.png) |

| Library | Settings |
| --- | --- |
| ![Library](screenshots/library.png) | ![Settings](screenshots/settings.png) |

## Features

**Recording**
- 48 kHz, 16-bit mono PCM written straight into a WAV file
- Live level graph and timer, optional 3-2-1 countdown
- Mic overload (clipping) warning and a mic details dialog
- Keeps recording with the app in the background or the screen off (foreground service with a Stop action in the notification)

**Editing — non-destructive**
- **Style** — seven sound presets (EQ curve + compression): Standard, Natural, Punch, Rock, Vocal, Deep, Off
- **Noise reduction** — rumble filter and a soft noise gate, 10 levels
- **Tone** — treble, mids and bass, ±10 each
- **Boost** — extra loudness with a soft limiter instead of hard clipping
- **Trim** — drag the start and end of the track
- One switch to compare the enhanced and the original sound

**Library**
- Search, favorites filter, rename, delete
- Multi-select for bulk share, save and delete
- Import any audio file the device can decode (mp3, m4a, ogg, wav…)

**Export**
- Share to other apps or save to `Music/VoiceRecorder`
- AAC (`.m4a`) by default, or lossless 16-bit WAV (setting)

**Call recording** (optional, off by default)
- When switched on, a recording starts automatically when a phone call begins and is saved when it ends

> Android does not give ordinary apps access to the call audio line. The call is recorded through the microphone: your own voice is always captured, the other side only as loud as the microphone hears it (use the speaker). On Android 10 and newer the system also mutes the microphone for other apps during a call unless an accessibility service of the app is enabled — the app ships an empty one for this purpose and links to the system setting. Recording calls without consent is illegal in some countries; tell the other person.

## How it works

```
Recorder ──► WAV (original, never modified)
                 │
                 ▼
            FxChain: high-pass ► noise gate ► 3-band EQ (style + tone) ► compressor ► boost ► limiter
                 │
        ┌────────┴────────┐
        ▼                 ▼
   Player (AudioTrack)   Exporter (WAV, or AAC via MediaCodec + MediaMuxer)
```

- `Player` streams the WAV through `FxChain` into an `AudioTrack`, so slider changes are heard immediately.
- `Exporter` runs the same chain offline over the trimmed region.
- The filters are biquads from the RBJ audio EQ cookbook, written in plain Kotlin — no native code and no audio libraries.
- `Studio` (created in the `Application`) owns the track list, recorder and player, so sessions survive the Activity; `SessionService` is the foreground service that keeps the process alive and watches the phone state.

## Tech stack

- Kotlin, Jetpack Compose (Material 3), Coroutines
- `AudioRecord`, `AudioTrack`, `MediaCodec`, `MediaMuxer`, `MediaExtractor`
- Foreground service (`microphone` / `mediaPlayback`), `MediaStore`, `FileProvider`
- No third-party libraries

## Project structure

```
audio/Recorder.kt      Microphone → WAV, level and clipping callbacks
audio/Fx.kt            Style presets, Fx settings, Biquad filter, FxChain
audio/Player.kt        Streaming playback through the effect chain
audio/Exporter.kt      Render to WAV or AAC (.m4a)
audio/Importer.kt      Decode any audio file to a mono WAV track
audio/Wav.kt           WAV header reader / writer
data/Track.kt          Track model and JSON-backed TrackStore
Studio.kt              App state: tracks, recording, playback, export, settings
SessionService.kt      Foreground service: background sessions and call detection
CallAccessService.kt   Empty accessibility service for mic access during calls
ui/                    Record, Library, Track (with tools) and Settings screens
```

## Permissions

| Permission | Why |
| --- | --- |
| `RECORD_AUDIO` | Recording |
| `FOREGROUND_SERVICE*`, `POST_NOTIFICATIONS` | Background recording / playback and its notification |
| `READ_PHONE_STATE` | Only for call recording: to know when a call starts and ends |

## Build and run

Requirements: Android Studio, JDK 17, Android SDK 36. Min SDK is 24.

```bash
git clone https://github.com/bakhromDeveloper/Voice-Recorder.git
cd Voice-Recorder
./gradlew installDebug
```

## Limitations

- Audio only: no video recording or live streaming.
- Call recording was verified with a simulated call on the emulator (start / stop / save); how much of the other side is audible depends on the device.
- After a reboot, open the app once to re-arm call recording.

## Author

Bakhrom Primqulov — [bakhromdeveloper.github.io](https://bakhromdeveloper.github.io)
