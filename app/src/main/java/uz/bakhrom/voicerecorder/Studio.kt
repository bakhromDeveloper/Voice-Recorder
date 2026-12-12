package uz.bakhrom.voicerecorder

import android.util.Log
import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.bakhrom.voicerecorder.audio.Exporter
import uz.bakhrom.voicerecorder.audio.Fx
import uz.bakhrom.voicerecorder.audio.Importer
import uz.bakhrom.voicerecorder.audio.Player
import uz.bakhrom.voicerecorder.audio.Recorder
import uz.bakhrom.voicerecorder.audio.Wav
import uz.bakhrom.voicerecorder.data.Track
import uz.bakhrom.voicerecorder.data.TrackStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

sealed interface Screen {
    data object Record : Screen
    data object Library : Screen
    data object Settings : Screen
    data class Details(val trackId: String) : Screen
}

/**
 * The app's single source of state: track list, recording and playback.
 * It lives in the [App] object rather than in an Activity-scoped ViewModel, so a recording or
 * playback keeps running (inside [SessionService]) when the UI is in the background or closed.
 */
class Studio(private val context: Application) {
    private val scope = MainScope()
    private val store = TrackStore(context.filesDir)
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var screen by mutableStateOf<Screen>(Screen.Record)
        private set
    val tracks = mutableStateListOf<Track>().apply { addAll(store.load()) }

    // Settings
    var countdownEnabled by mutableStateOf(prefs.getBoolean("countdown", false))
        private set
    var losslessExport by mutableStateOf(prefs.getBoolean("lossless", false))
        private set
    var callRecordingEnabled by mutableStateOf(prefs.getBoolean("calls", false))
        private set
    var callImportEnabled by mutableStateOf(prefs.getBoolean("callImport", false))
        private set

    // Recording
    var recording by mutableStateOf(false)
        private set
    var countdown by mutableIntStateOf(0)
        private set
    var elapsedMs by mutableLongStateOf(0)
        private set
    var recordingStartedAt = 0L
        private set
    var micClipped by mutableStateOf(false)
        private set
    val levels = mutableStateListOf<Float>()

    // Playback
    var playing by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0)
        private set
    var playLevel by mutableFloatStateOf(0f)
        private set

    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)

    private var recordingFile: File? = null

    /** True while the current recording was started automatically by a phone call. */
    var callSession = false
        private set
    private var countdownJob: Job? = null
    private var lastLevelAt = 0L

    private val recorder = Recorder { elapsed, level, clipped ->
        // Called from the recording thread: forward to the main thread at about 20 fps.
        val now = System.currentTimeMillis()
        if (now - lastLevelAt < 50 && !clipped) return@Recorder
        lastLevelAt = now
        scope.launch {
            if (!recording) return@launch
            elapsedMs = elapsed
            if (clipped) micClipped = true
            levels.add(level)
            if (levels.size > MAX_LEVELS) levels.removeAt(0)
        }
    }

    private val player = Player(
        onProgress = { position, level -> positionMs = position; playLevel = level },
        onFinished = { playing = false; playLevel = 0f; SessionService.sync(context) },
    )

    val playingTitle: String? get() = currentTrack?.title

    val currentTrack: Track?
        get() = (screen as? Screen.Details)?.let { s -> tracks.firstOrNull { it.id == s.trackId } }

    // ---- Navigation ----

    fun open(target: Screen) {
        if (recording || countdown > 0) return
        stopPlayback()
        screen = target
        if (target is Screen.Details) {
            val track = tracks.firstOrNull { it.id == target.trackId } ?: return
            positionMs = track.fx.trimStartMs
            player.load(store.fileOf(track), track.fx)
        }
    }

    /** Returns false when there is nothing to go back to. */
    fun back(): Boolean {
        when (screen) {
            Screen.Record -> return false
            is Screen.Details -> open(Screen.Library)
            else -> open(Screen.Record)
        }
        return true
    }

    // ---- Settings ----

    fun updateCountdown(enabled: Boolean) {
        countdownEnabled = enabled
        prefs.edit().putBoolean("countdown", enabled).apply()
    }

    fun updateLossless(enabled: Boolean) {
        losslessExport = enabled
        prefs.edit().putBoolean("lossless", enabled).apply()
    }

    fun updateCallRecording(enabled: Boolean) {
        callRecordingEnabled = enabled
        prefs.edit().putBoolean("calls", enabled).apply()
        SessionService.sync(context)
    }

    /**
     * Turns the automatic import of the phone's own call recordings on or off. Only recordings
     * made after the switch was turned on are imported, never the existing history.
     */
    fun updateCallImport(enabled: Boolean) {
        callImportEnabled = enabled
        val edit = prefs.edit().putBoolean("callImport", enabled)
        if (enabled) edit.putLong("callImportSince", System.currentTimeMillis() / 1000)
        edit.apply()
    }

    private var scanningCalls = false

    /**
     * Looks for new files written by the phone's built-in call recorder and adds them to the
     * library. Must be called on the main thread; [onDone] receives the number of imported tracks.
     */
    fun importSystemCallRecordings(onDone: (Int) -> Unit = {}) {
        if (!callImportEnabled || scanningCalls) { onDone(0); return }
        scanningCalls = true
        scope.launch {
            val since = prefs.getLong("callImportSince", Long.MAX_VALUE)
            val known = prefs.getStringSet("callImportDone", emptySet())!!
            val added = withContext(Dispatchers.IO) {
                runCatching {
                    SystemCallRecordings.findNew(context, since, known).mapNotNull { rec ->
                        val file = File(store.dir, "${UUID.randomUUID()}.wav")
                        val duration = runCatching {
                            Importer.decodeToWav(context, rec.uri, file)
                            Wav.readInfo(file).durationMs
                        }.onFailure { Log.w("CallImport", "Cannot decode ${rec.title}", it) }.getOrDefault(0)
                        if (duration <= 0) {
                            file.delete()
                            null
                        } else {
                            rec to Track(
                                id = UUID.randomUUID().toString(),
                                title = rec.title,
                                createdAt = rec.addedAtMs,
                                durationMs = duration,
                                fileName = file.name,
                                imported = true,
                            )
                        }
                    }
                }.onFailure { Log.w("CallImport", "Scan failed", it) }.getOrDefault(emptyList())
            }
            if (added.isNotEmpty()) {
                added.sortedBy { it.second.createdAt }.forEach { tracks.add(0, it.second) }
                store.save(tracks)
                prefs.edit().putStringSet("callImportDone", known + added.map { it.first.id }).apply()
                message = if (added.size == 1) "Call recording added to the library" else "${added.size} call recordings added to the library"
            }
            scanningCalls = false
            onDone(added.size)
        }
    }

    // ---- Call recording (driven by SessionService) ----

    fun onCallStarted() {
        if (!callRecordingEnabled || recording) return
        countdownJob?.cancel(); countdown = 0
        if (playing) togglePlayback()
        startRecording(call = true)
    }

    fun onCallEnded() {
        if (recording && callSession) stopRecording()
    }

    // ---- Recording ----

    fun toggleRecording() {
        when {
            recording -> stopRecording()
            countdown > 0 -> { countdownJob?.cancel(); countdown = 0 }
            countdownEnabled -> countdownJob = scope.launch {
                for (i in 3 downTo 1) { countdown = i; delay(1000) }
                countdown = 0
                startRecording()
            }
            else -> startRecording()
        }
    }

    private fun startRecording(call: Boolean = false) {
        val file = File(store.dir, "${UUID.randomUUID()}.wav")
        try {
            // During a call the voice-recognition source is used: it is the least processed input
            // that ordinary apps are allowed to open while the phone app owns the microphone.
            recorder.start(file, if (call) MediaRecorder.AudioSource.VOICE_RECOGNITION else MediaRecorder.AudioSource.MIC)
        } catch (e: Exception) {
            message = e.message ?: "Could not start recording"
            return
        }
        recordingFile = file
        callSession = call
        levels.clear()
        elapsedMs = 0
        micClipped = false
        recordingStartedAt = System.currentTimeMillis()
        recording = true
        SessionService.sync(context)
    }

    private fun stopRecording() {
        val file = recordingFile ?: return
        val wasCall = callSession
        recording = false
        recordingFile = null
        callSession = false
        SessionService.sync(context)
        scope.launch {
            val duration = withContext(Dispatchers.IO) {
                recorder.stop()
                Wav.readInfo(file).durationMs
            }
            if (duration < 300) {
                file.delete()
                message = "Recording is too short"
                return@launch
            }
            val number = tracks.count { !it.imported && !it.title.startsWith(CALL_PREFIX) } + 1
            val track = Track(
                id = UUID.randomUUID().toString(),
                title = if (wasCall) CALL_PREFIX + SimpleDateFormat("d MMM, HH:mm", Locale.ENGLISH).format(Date()) else "Track $number",
                createdAt = System.currentTimeMillis(),
                durationMs = duration,
                fileName = file.name,
            )
            tracks.add(0, track)
            store.save(tracks)
            elapsedMs = 0
            levels.clear()
            // A call recording is saved silently; a manual one opens straight away for review.
            if (!wasCall) open(Screen.Details(track.id))
        }
    }

    // ---- Playback and editing ----

    fun togglePlayback() {
        if (playing) player.pause() else player.play()
        playing = !playing
        if (!playing) playLevel = 0f
        SessionService.sync(context)
    }

    private fun stopPlayback() {
        player.release()
        val wasPlaying = playing
        playing = false
        playLevel = 0f
        if (wasPlaying) SessionService.sync(context)
    }

    fun seekTo(ms: Long) {
        positionMs = ms
        player.seekTo(ms)
    }

    fun update(track: Track, persist: Boolean = true) {
        val index = tracks.indexOfFirst { it.id == track.id }
        if (index < 0) return
        val old = tracks[index]
        tracks[index] = track
        if (old.fx != track.fx && currentTrack?.id == track.id) {
            player.setFx(track.fx)
            val end = if (track.fx.trimEndMs < 0) track.durationMs else track.fx.trimEndMs
            if (positionMs < track.fx.trimStartMs || positionMs > end) seekTo(track.fx.trimStartMs)
        }
        if (persist) store.save(tracks)
    }

    fun updateFx(track: Track, fx: Fx) = update(track.copy(fx = fx))

    fun delete(ids: Collection<String>) {
        val doomed = tracks.filter { it.id in ids }
        if (currentTrack?.id in ids) { stopPlayback(); screen = Screen.Library }
        doomed.forEach { store.fileOf(it).delete() }
        tracks.removeAll(doomed)
        store.save(tracks)
    }

    // ---- Import / export ----

    fun import(uri: Uri) {
        busy = true
        scope.launch {
            val file = File(store.dir, "${UUID.randomUUID()}.wav")
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    Importer.decodeToWav(context, uri, file)
                    Wav.readInfo(file).durationMs
                }
            }
            busy = false
            val duration = result.getOrNull()
            if (duration == null || duration <= 0) {
                file.delete()
                message = "This file could not be imported"
                return@launch
            }
            val track = Track(
                id = UUID.randomUUID().toString(),
                title = displayName(uri) ?: "Imported track",
                createdAt = System.currentTimeMillis(),
                durationMs = duration,
                fileName = file.name,
                imported = true,
            )
            tracks.add(0, track)
            store.save(tracks)
            message = "Imported \"${track.title}\""
        }
    }

    private fun displayName(uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.substringBeforeLast('.') else null
        }

    private fun render(track: Track): File {
        val dir = File(context.cacheDir, "export").apply { mkdirs() }
        val safe = track.title.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().ifEmpty { "track" }
        return if (losslessExport) {
            File(dir, "$safe.wav").also { Exporter.toWav(store.fileOf(track), track.fx, it) }
        } else {
            File(dir, "$safe.m4a").also { Exporter.toM4a(store.fileOf(track), track.fx, it) }
        }
    }

    /** Renders the tracks and opens the system share sheet. */
    fun share(ids: Collection<String>) = export(ids) { files ->
        val uris = ArrayList(files.map { FileProvider.getUriForFile(context, "${context.packageName}.files", it) })
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        intent.type = "audio/*"
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "Share audio").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        null
    }

    /** Renders the tracks and copies them to the device's Music folder. */
    fun saveToDevice(ids: Collection<String>) = export(ids) { files ->
        files.forEach { copyToMusic(it) }
        if (files.size == 1) "Saved to Music/VoiceRecorder" else "${files.size} tracks saved to Music/VoiceRecorder"
    }

    private fun export(ids: Collection<String>, then: (List<File>) -> String?) {
        val selected = tracks.filter { it.id in ids }
        if (selected.isEmpty()) return
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { then(selected.map { render(it) }) } }
            busy = false
            message = result.getOrElse { "Export failed: ${it.message}" }
        }
    }

    private fun copyToMusic(file: File) {
        val mime = if (file.extension == "wav") "audio/wav" else "audio/mp4"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, file.name)
                put(MediaStore.Audio.Media.MIME_TYPE, mime)
                put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/VoiceRecorder")
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: error("No storage")
            resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "VoiceRecorder").apply { mkdirs() }
            file.copyTo(File(dir, file.name), overwrite = true)
        }
    }

    companion object {
        const val MAX_LEVELS = 90
        private const val CALL_PREFIX = "Call "
    }
}
