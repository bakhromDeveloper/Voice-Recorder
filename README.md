<p align="center"><img src="screenshots/icon.png" width="96" alt="Voice Recorder icon"></p>

# Voice-Recorder

An Android voice recorder with a built-in sound-enhancement chain, background recording and automatic call recording.

Recordings are kept untouched as lossless WAV. Style, tone, noise reduction, boost and trim are applied live on playback and rendered only when you export — so every edit can be changed or undone at any time.

- **Package:** `uz.bakhrom.voicerecorder`
- **Min SDK:** 24 (Android 7.0) · **Target SDK:** 36
- **Stack:** Kotlin, Jetpack Compose, no third-party libraries

## Modeled on Dolby On

The feature set of this app follows **[Dolby On](https://play.google.com/store/apps/details?id=com.dolby.dolby234)**, Dolby's recording app: I went through it screen by screen and rebuilt its audio workflow — record, library, track details and the Style / Noise Reduction / Tone / Boost / Trim tools — as a learning project.

Only the *functionality* is modeled on it. The interface, the icon, the preset names and all of the code are my own, and the sound processing is a plain-Kotlin DSP chain written from scratch — it is not Dolby's technology and does not sound identical. This project is not affiliated with or endorsed by Dolby.

| Dolby On | This app |
| --- | --- |
| Audio recording with live visualization and timer | ✅ |
| 3-2-1 countdown | ✅ |
| Mic details / level check (overload warning) | ✅ |
| Library with search, favorites, filter, bulk actions | ✅ (filter: favorites) |
| Import a track | ✅ |
| Track details with playback and seek bar | ✅ |
| "Dolby" on/off switch to compare with the original | ✅ enhancement on/off |
| Tools: Style, Noise Reduction, Tone, Boost, Trim | ✅ all five |
| Rename, delete, favorite | ✅ |
| Share audio / save audio | ✅ |
| Lossless audio setting | ✅ (WAV export) |
| Video recording, "Add visuals", video export | ❌ not implemented |
| Live streaming (Twitch, YouTube) | ❌ not implemented |
| SoundCloud / Instagram integration, hashtags | ❌ not implemented |
| — | ➕ recording and playback in the background |
| — | ➕ automatic call recording, and import of the phone's own two-sided call recordings |

## Screenshots

| Record | Track | Tools | Tone |
| --- | --- | --- | --- |
| ![Recording screen](screenshots/record.png) | ![Track playback](screenshots/track.png) | ![Tools](screenshots/tools.png) | ![Tone tool](screenshots/tone.png) |

| Library | Settings |
| --- | --- |
| ![Library](screenshots/library.png) | ![Settings](screenshots/settings.png) |

## Features in detail

### 1. Record screen

The start screen of the app.

- **Record button** — tap to start, tap again to stop. The first tap asks for the microphone permission (and, on Android 13+, the notification permission).
- **Timer** — elapsed time, calculated from the number of samples actually written, not from a clock.
- **Live level graph** — a scrolling bar graph of the last ~4.5 seconds of microphone level; the newest bar is on the right.
- **Countdown** — when enabled in Settings, a 3-2-1 countdown is shown before recording starts; tapping the button during the countdown cancels it.
- **Overload warning** — if the input clips (several samples in a buffer hit the ceiling), the status line turns red with "Mic is overloading — move it away" and the mic icon becomes a warning sign.
- **Mic details** (top-left icon) — a dialog with the device model, the input format (48 kHz, 16-bit mono), whether the system noise suppressor is available, and the result of the level check.
- **Library** and **Settings** buttons — disabled while a recording is running.
- When a recording is stopped it is saved as "Track N" and opened immediately on the Track screen. Recordings shorter than 0.3 s are discarded.

Recording format: 48 kHz, 16-bit, mono PCM, written straight into a WAV file in app-private storage. The platform `NoiseSuppressor` is attached when the device has one.

### 2. Background recording and playback

- A recording keeps running when you leave the app, switch to another app or turn the screen off.
- While it runs, an ongoing notification shows **"Recording"** with a running timer and a **Stop** action; tapping the notification returns to the app.
- Playback also continues in the background, with a **Pause** action in the notification.
- Implemented with a foreground service (`microphone` type while recording, `mediaPlayback` while playing) that stops itself as soon as nothing is running.
- The recorder and player live in an application-scoped object, so closing the Activity (even swiping the app from recents) does not interrupt the session.

### 3. Library

- **List of tracks**, newest first: date and time, duration (after trimming), title, an "imported" mark for imported files.
- **Search** — filters by title as you type.
- **Favorites** — star a track in the list; the star button in the top bar shows favorites only.
- **Open** — tap a track to open it on the Track screen.
- **Multi-select** — long-press a track (or use "Select all") to enter selection mode, then:
  - **Share** all selected tracks in one go,
  - **Save** all selected tracks to the device,
  - **Delete** them (with a confirmation dialog).
- **Import** — pick any audio file the device can decode (mp3, m4a/aac, ogg, flac, wav…). It is decoded with `MediaExtractor` + `MediaCodec`, mixed down to mono and stored as a WAV track, so every tool works on it too.
- **Mic button** at the bottom returns to the Record screen.

### 4. Track screen

- **Play / pause** — the big round visualizer; it pulses with the level of the audio being played.
- **Seek bar** with current position and total length.
- **Enhancement switch** (top right) — turns the whole effect chain on or off instantly, to compare the processed sound with the original recording. Trim stays applied either way.
- **Rename** — tap the title, or use the ⋮ menu.
- **Favorite** — the star button.
- **Share** menu:
  - *Share to apps* — renders the track and opens the system share sheet,
  - *Save to device* — renders the track into `Music/VoiceRecorder` (through `MediaStore` on Android 10+).
- **Delete** — in the ⋮ menu, with confirmation.
- **Tools** — opens the editing tools described below.

### 5. Tools (non-destructive editing)

All tools change only the track's settings; the original WAV is never modified. Changes are heard immediately, even while the track is playing. Each tool has ✕ (discard this tool's change) and ✓ (keep it); the Tools panel itself has **Cancel** (discard everything changed since it was opened) and **Done**.

| Tool | What it does | Range |
| --- | --- | --- |
| **Style** | A sound preset: an EQ curve plus an amount of compression. *Standard* (balanced, slightly brighter), *Natural* (light touch), *Punch* (strong lows, crisp highs), *Rock* (loud and forward), *Vocal* (voice to the front), *Deep* (powerful bass), *Off*. | 7 presets |
| **Noise reduction** | A rumble (high-pass) filter plus a soft noise gate that turns quiet background down instead of muting it. Higher levels raise the cut-off and the gate threshold. | 0 (off) – 10, default 5 |
| **Tone** | Three-band equalizer: **Treble** (high shelf, 5 kHz), **Mids** (peak, 1.2 kHz), **Bass** (low shelf, 160 Hz). Added on top of the style's curve. | −10 … +10 each |
| **Boost** | Extra loudness (1.5 dB per step). Peaks are rounded off by a soft limiter instead of clipping. | 0 – 10 |
| **Trim** | Drag the start and end handles; only the selected part is played and exported. At least 0.5 s is always kept. | whole track |

### 6. Export

- **AAC (.m4a)** by default: 160 kbit/s, encoded with `MediaCodec` and written with `MediaMuxer`.
- **Lossless (.wav)** when "Lossless export" is on in Settings: 16-bit PCM at the track's sample rate.
- The exported file always contains what you hear: effects and trim applied (or just the trimmed original when enhancement is off).
- Files are shared through a `FileProvider`, so no storage permission is needed.

### 7. Call recording

There are two ways, both off by default, both switched on in **Settings → Calls**.

#### a) Import the phone's own call recordings — both sides, clear

Many phones (for example Samsung in a lot of regions) have a call recorder built into the Phone app. It records the call line itself, so **both you and the other person are clear** — something Android does not allow an ordinary app to do.

With **Import phone's call recordings** on:

- When a call ends, the app looks for the new file the phone's recorder saved (a `Call` folder, e.g. `Recordings/Call` on Samsung) and adds it to the Library under the same name, marked "imported".
- It happens in the background, even if the app is not running; anything missed is picked up the next time the app is opened.
- The recording is copied into the app as a WAV track, so Style, Noise reduction, Tone, Boost, Trim and export all work on it. The phone's own file is left untouched.
- Only calls recorded after the switch was turned on are imported — never the existing history.
- Requires: call recording enabled in the Phone app's own settings, and the "music and audio" permission (plus phone state, to react right when the call ends).

#### b) Record with the microphone

For phones without a built-in recorder. Switch on **Record calls with the microphone**; the app then asks for the phone-state permission.

- While the switch is on, a small ongoing notification ("Call recording is on") is shown and the app watches the phone state.
- When a call is answered or dialed, a recording starts automatically; when the call ends, it is saved to the Library as **"Call 12 Dec, 14:22"**.
- A playback in progress is paused when a call recording starts.
- The Settings screen shows whether microphone access during calls is enabled and has a shortcut to the system accessibility settings.

**Limitations you should know about**

- Android does not give ordinary apps access to the call audio line. The call is recorded **through the microphone**: your own voice is always captured, the other side only as loud as the microphone hears it — use the speaker.
- On Android 10 and newer the system mutes the microphone for other apps during a call unless an accessibility service of the app is enabled. The app ships an empty accessibility service (`CallAccessService`) for exactly this: it handles no events and cannot read the screen. Turn on "Voice Recorder call access" in the accessibility settings, otherwise the call recording will be silent.
- After a reboot, open the app once to re-arm call recording.
- Recording calls without consent is illegal in some countries. Tell the other person.

### 8. Settings

| Setting | Effect |
| --- | --- |
| **Countdown** | 3-2-1 countdown before a recording starts |
| **Lossless export** | Export WAV instead of AAC (.m4a) |
| **Import phone's call recordings** | Add each new recording made by the phone's built-in call recorder to the library (both sides of the call) |
| **Record calls with the microphone** | Automatic microphone recording during calls (see above) |
| **Microphone access during calls** | Status of the accessibility service and a shortcut to enable it (shown when call recording is on) |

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

- `Player` streams the WAV through `FxChain` into an `AudioTrack` on its own thread, so slider changes are heard immediately and no temporary files are rendered.
- `Exporter` runs the same chain offline over the trimmed region.
- The filters are biquads from the RBJ audio EQ cookbook; the gate, compressor and limiter are simple envelope followers. Everything is plain Kotlin — no native code, no audio libraries.
- `Studio` (created in the `Application`) owns the track list, the recorder and the player and exposes Compose state; the screens are stateless functions of it.
- `SessionService` is the foreground service: it mirrors the session into a notification and, when call recording is on, listens for phone-state broadcasts.
- Track metadata (title, favorite, effect settings, trim) is stored in a JSON file next to the audio files.

## Project structure

```
uz.bakhrom.voicerecorder
├── App.kt                 Application: creates Studio
├── Studio.kt              App state: tracks, recording, playback, export, settings
├── MainActivity.kt        Compose host, permissions, screen switching
├── SessionService.kt      Foreground service: background sessions and call detection
├── CallAccessService.kt   Empty accessibility service for mic access during calls
├── SystemCallRecordings.kt  Finds and imports the phone's own call recordings (receiver + job)
├── audio/
│   ├── Recorder.kt        Microphone → WAV, level and clipping callbacks
│   ├── Fx.kt              Style presets, Fx settings, Biquad filter, FxChain
│   ├── Player.kt          Streaming playback through the effect chain
│   ├── Exporter.kt        Render to WAV or AAC (.m4a)
│   ├── Importer.kt        Decode any audio file to a mono WAV track
│   └── Wav.kt             WAV header reader / writer
├── data/
│   └── Track.kt           Track model and JSON-backed TrackStore
└── ui/
    ├── RecordScreen.kt    Record screen, level graph, mic details
    ├── LibraryScreen.kt   Library, search, selection, import
    ├── TrackScreen.kt     Playback, share, rename, tools
    ├── SettingsScreen.kt  Settings and call-recording setup
    └── Theme.kt           Colors and formatting helpers
```

## Permissions

| Permission | Why |
| --- | --- |
| `RECORD_AUDIO` | Recording |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Recording and playback in the background |
| `POST_NOTIFICATIONS` | The background-session notification (optional) |
| `READ_PHONE_STATE` | Only for call recording / import: to know when a call starts and ends |
| `READ_MEDIA_AUDIO` (`READ_EXTERNAL_STORAGE` before Android 13) | Only for importing the phone's own call recordings |

No contacts or network permissions. Nothing leaves the device unless you share a file yourself.

## Build and run

Requirements: Android Studio, JDK 17, Android SDK 36.

```bash
git clone https://github.com/bakhromDeveloper/Voice-Recorder.git
cd Voice-Recorder
./gradlew installDebug
```

## Known limitations

- Audio only: no video recording or live streaming.
- Microphone call recording was verified with a simulated call on the emulator (start / stop / save). How much of the other side is audible depends on the device.
- Import of the phone's call recordings was verified on the emulator with a simulated call and a test file in `Recordings/Call`; it relies on the phone saving its recordings in a folder named `Call`.
- The sound tools were checked for function, not tuned by ear against a reference.

## Author

Bakhrom Primqulov — [bakhromdeveloper.github.io](https://bakhromdeveloper.github.io)
