package uz.bakhrom.app.voicerecorder.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.abs

/**
 * Streams a WAV track through the [FxChain] into an [AudioTrack], so every edit is heard
 * immediately without rendering a new file. Callbacks are delivered on the main thread.
 */
class Player(
    private val onProgress: (positionMs: Long, level: Float) -> Unit,
    private val onFinished: () -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private var thread: Thread? = null

    @Volatile private var alive = false
    @Volatile private var playing = false
    @Volatile private var fx = Fx()
    @Volatile private var fxDirty = true
    @Volatile private var seekFrame = -1L

    private var info: Wav.Info? = null

    val isPlaying: Boolean get() = playing

    fun load(file: File, fx: Fx) {
        release()
        val info = Wav.readInfo(file).also { this.info = it }
        this.fx = fx
        fxDirty = true
        seekFrame = startFrame(fx, info)
        alive = true
        thread = Thread({ run(file, info) }, "player").also { it.start() }
    }

    fun play() { playing = true }
    fun pause() { playing = false }

    fun seekTo(positionMs: Long) {
        val info = info ?: return
        seekFrame = (positionMs * info.sampleRate / 1000).coerceIn(0, info.frames)
    }

    fun setFx(fx: Fx) {
        this.fx = fx
        fxDirty = true
    }

    fun release() {
        alive = false
        playing = false
        thread?.join(1000)
        thread = null
    }

    private fun startFrame(fx: Fx, info: Wav.Info) = (fx.trimStartMs * info.sampleRate / 1000).coerceIn(0, info.frames)
    private fun endFrame(fx: Fx, info: Wav.Info) =
        if (fx.trimEndMs < 0) info.frames else (fx.trimEndMs * info.sampleRate / 1000).coerceIn(0, info.frames)

    private fun run(file: File, info: Wav.Info) {
        val rate = info.sampleRate
        val minSize = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val track = AudioTrack(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build(),
            AudioFormat.Builder()
                .setSampleRate(rate)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build(),
            maxOf(minSize, CHUNK * 4),
            AudioTrack.MODE_STREAM,
            android.media.AudioManager.AUDIO_SESSION_ID_GENERATE
        )
        val chain = FxChain(rate)
        val samples = ShortArray(CHUNK)
        val bytes = ByteArray(CHUNK * 2)
        var frame = 0L
        var started = false
        try {
            RandomAccessFile(file, "r").use { raf ->
                while (alive) {
                    val current = fx
                    if (fxDirty) {
                        fxDirty = false
                        chain.configure(current)
                    }
                    val pending = seekFrame
                    if (pending >= 0) {
                        seekFrame = -1
                        frame = pending
                        raf.seek(info.dataOffset + frame * 2)
                        val position = frame * 1000 / rate
                        main.post { onProgress(position, 0f) }
                    }
                    if (!playing) {
                        if (started) { track.pause(); started = false }
                        Thread.sleep(20)
                        continue
                    }
                    val end = endFrame(current, info)
                    if (frame >= end) {
                        // Reached the end (or the trim end): rewind and stop.
                        playing = false
                        seekFrame = startFrame(current, info)
                        main.post(onFinished)
                        continue
                    }
                    if (!started) { track.play(); started = true }
                    val want = minOf(CHUNK.toLong(), end - frame).toInt()
                    val read = raf.read(bytes, 0, want * 2)
                    if (read <= 0) { frame = end; continue }
                    val n = read / 2
                    for (i in 0 until n) {
                        samples[i] = ((bytes[i * 2].toInt() and 0xff) or (bytes[i * 2 + 1].toInt() shl 8)).toShort()
                    }
                    chain.process(samples, n)
                    var peak = 0
                    for (i in 0 until n) { val a = abs(samples[i].toInt()); if (a > peak) peak = a }
                    track.write(samples, 0, n)
                    frame += n
                    val position = frame * 1000 / rate
                    val level = peak / 32768f
                    main.post { onProgress(position, level) }
                }
            }
        } finally {
            runCatching { track.stop() }
            track.release()
        }
    }

    companion object {
        private const val CHUNK = 2048
    }
}
