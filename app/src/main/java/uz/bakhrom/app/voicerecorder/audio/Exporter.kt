package uz.bakhrom.app.voicerecorder.audio

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.RandomAccessFile

/** Renders a track with its effects and trim applied into a shareable file. */
object Exporter {
    private const val CHUNK = 4096

    /** Feeds the processed samples of the trimmed region to [sink], chunk by chunk. */
    private fun render(source: File, fx: Fx, sink: (ShortArray, Int) -> Unit): Int {
        val info = Wav.readInfo(source)
        val rate = info.sampleRate
        val start = (fx.trimStartMs * rate / 1000).coerceIn(0, info.frames)
        val end = if (fx.trimEndMs < 0) info.frames else (fx.trimEndMs * rate / 1000).coerceIn(start, info.frames)
        val chain = FxChain(rate).apply { configure(fx) }
        val samples = ShortArray(CHUNK)
        val bytes = ByteArray(CHUNK * 2)
        RandomAccessFile(source, "r").use { raf ->
            raf.seek(info.dataOffset + start * 2)
            var frame = start
            while (frame < end) {
                val want = minOf(CHUNK.toLong(), end - frame).toInt()
                val read = raf.read(bytes, 0, want * 2)
                if (read <= 0) break
                val n = read / 2
                for (i in 0 until n) {
                    samples[i] = ((bytes[i * 2].toInt() and 0xff) or (bytes[i * 2 + 1].toInt() shl 8)).toShort()
                }
                chain.process(samples, n)
                sink(samples, n)
                frame += n
            }
        }
        return rate
    }

    /** Lossless export: 16-bit PCM WAV. */
    fun toWav(source: File, fx: Fx, out: File) {
        RandomAccessFile(out, "rw").use { raf ->
            raf.setLength(0)
            raf.write(ByteArray(Wav.HEADER_SIZE))
            var written = 0L
            val bytes = ByteArray(CHUNK * 2)
            val rate = render(source, fx) { samples, n ->
                for (i in 0 until n) {
                    val s = samples[i].toInt()
                    bytes[i * 2] = s.toByte()
                    bytes[i * 2 + 1] = (s shr 8).toByte()
                }
                raf.write(bytes, 0, n * 2)
                written += n * 2
            }
            Wav.writeHeader(raf, rate, written)
        }
    }

    /** Compressed export: AAC in an MP4 container (.m4a), encoded with MediaCodec. */
    fun toM4a(source: File, fx: Fx, out: File) {
        val rate = Wav.readInfo(source).sampleRate
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 160_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, CHUNK * 2)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        val muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val bufferInfo = MediaCodec.BufferInfo()
        var trackIndex = -1
        var muxing = false
        var framesIn = 0L

        fun drain(untilEnd: Boolean) {
            while (true) {
                val index = codec.dequeueOutputBuffer(bufferInfo, if (untilEnd) 10_000 else 0)
                when {
                    index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        trackIndex = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        muxing = true
                    }
                    index >= 0 -> {
                        val buffer = codec.getOutputBuffer(index)!!
                        val isConfig = bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                        if (muxing && !isConfig && bufferInfo.size > 0) {
                            muxer.writeSampleData(trackIndex, buffer, bufferInfo)
                        }
                        codec.releaseOutputBuffer(index, false)
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                    !untilEnd -> return
                }
            }
        }

        fun queue(bytes: ByteArray, size: Int, endOfStream: Boolean) {
            var offset = 0
            do {
                val index = codec.dequeueInputBuffer(10_000)
                if (index < 0) { drain(false); continue }
                val buffer = codec.getInputBuffer(index)!!
                buffer.clear()
                val part = minOf(buffer.remaining(), size - offset)
                buffer.put(bytes, offset, part)
                val timeUs = framesIn * 1_000_000 / rate
                framesIn += part / 2
                offset += part
                val last = endOfStream && offset >= size
                codec.queueInputBuffer(index, 0, part, timeUs, if (last) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                drain(false)
            } while (offset < size)
        }

        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val bytes = ByteArray(CHUNK * 2)
            render(source, fx) { samples, n ->
                for (i in 0 until n) {
                    val s = samples[i].toInt()
                    bytes[i * 2] = s.toByte()
                    bytes[i * 2 + 1] = (s shr 8).toByte()
                }
                queue(bytes, n * 2, false)
            }
            queue(bytes, 0, true)
            drain(true)
        } finally {
            runCatching { codec.stop() }
            codec.release()
            runCatching { if (muxing) muxer.stop() }
            muxer.release()
        }
    }
}
