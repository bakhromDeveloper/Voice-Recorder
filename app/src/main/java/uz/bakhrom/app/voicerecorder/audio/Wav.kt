package uz.bakhrom.app.voicerecorder.audio

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Minimal reader/writer for 16-bit mono PCM WAV files, the app's internal track format. */
object Wav {
    const val HEADER_SIZE = 44

    data class Info(val sampleRate: Int, val dataOffset: Long, val dataSize: Long) {
        val frames: Long get() = dataSize / 2
        val durationMs: Long get() = frames * 1000 / sampleRate
    }

    /** Writes (or rewrites) the 44-byte RIFF header at the start of the file. */
    fun writeHeader(raf: RandomAccessFile, sampleRate: Int, dataSize: Long) {
        val header = ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray())
        header.putInt((36 + dataSize).toInt())
        header.put("WAVE".toByteArray())
        header.put("fmt ".toByteArray())
        header.putInt(16)                 // PCM chunk size
        header.putShort(1)                // PCM format
        header.putShort(1)                // mono
        header.putInt(sampleRate)
        header.putInt(sampleRate * 2)     // byte rate
        header.putShort(2)                // block align
        header.putShort(16)               // bits per sample
        header.put("data".toByteArray())
        header.putInt(dataSize.toInt())
        raf.seek(0)
        raf.write(header.array())
    }

    fun readInfo(file: File): Info {
        RandomAccessFile(file, "r").use { raf ->
            val head = ByteArray(12)
            raf.readFully(head)
            require(String(head, 0, 4) == "RIFF" && String(head, 8, 4) == "WAVE") { "Not a WAV file" }
            var sampleRate = 48000
            val chunk = ByteArray(8)
            while (raf.filePointer + 8 <= raf.length()) {
                raf.readFully(chunk)
                val id = String(chunk, 0, 4)
                val size = ByteBuffer.wrap(chunk, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xffffffffL
                when (id) {
                    "fmt " -> {
                        val fmt = ByteArray(size.toInt())
                        raf.readFully(fmt)
                        sampleRate = ByteBuffer.wrap(fmt, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    }
                    "data" -> {
                        val offset = raf.filePointer
                        return Info(sampleRate, offset, minOf(size, raf.length() - offset))
                    }
                    else -> raf.seek(raf.filePointer + size + (size and 1))
                }
            }
            error("WAV file has no data chunk")
        }
    }
}
