package uz.bakhrom.app.voicerecorder.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.NoiseSuppressor
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.abs

/**
 * Records the microphone as 16-bit mono PCM straight into a WAV file.
 * [onFrame] is called from the recording thread with the elapsed time, the peak level (0..1)
 * of the last buffer and whether that buffer clipped.
 */
class Recorder(private val onFrame: (elapsedMs: Long, level: Float, clipped: Boolean) -> Unit) {

    @Volatile
    private var running = false
    private var thread: Thread? = null

    val isRecording: Boolean get() = running

    @SuppressLint("MissingPermission")
    fun start(file: File, source: Int = MediaRecorder.AudioSource.MIC, sampleRate: Int = SAMPLE_RATE) {
        if (running) return
        val minSize = AudioRecord.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val bufferSize = maxOf(minSize, 4096)
        val record = AudioRecord(
            source,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize * 2
        )
        check(record.state == AudioRecord.STATE_INITIALIZED) { "Microphone is not available" }
        val suppressor = if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(record.audioSessionId) else null
        suppressor?.enabled = true

        running = true
        thread = Thread({
            val samples = ShortArray(bufferSize / 2)
            val bytes = ByteArray(samples.size * 2)
            var written = 0L
            RandomAccessFile(file, "rw").use { raf ->
                raf.setLength(0)
                Wav.writeHeader(raf, sampleRate, 0)
                record.startRecording()
                while (running) {
                    val n = record.read(samples, 0, samples.size)
                    if (n <= 0) continue
                    var peak = 0
                    var hot = 0
                    for (i in 0 until n) {
                        val s = samples[i].toInt()
                        bytes[i * 2] = s.toByte()
                        bytes[i * 2 + 1] = (s shr 8).toByte()
                        val a = abs(s)
                        if (a > peak) peak = a
                        if (a >= CLIP_LEVEL) hot++
                    }
                    raf.write(bytes, 0, n * 2)
                    written += n * 2
                    onFrame(written / 2 * 1000 / sampleRate, peak / 32768f, hot >= CLIP_SAMPLES)
                }
                record.stop()
                Wav.writeHeader(raf, sampleRate, written)
            }
            suppressor?.release()
            record.release()
        }, "recorder").also { it.start() }
    }

    /** Stops recording and blocks until the file is finalized. */
    fun stop() {
        if (!running) return
        running = false
        thread?.join(2000)
        thread = null
    }

    companion object {
        const val SAMPLE_RATE = 48000
        private const val CLIP_LEVEL = 32000
        // A buffer counts as overloaded only when several samples hit the ceiling, not on a single click.
        private const val CLIP_SAMPLES = 8
    }
}
