package com.ziadev.rusivoice.core

import java.io.File
import java.io.IOException

/**
 * Joins several WAV files produced by the same TTS engine into one WAV file.
 * Chunks share the same format, so only the first "fmt " chunk is kept and the
 * PCM payloads are concatenated.
 */
object WavMerger {

    private class Parsed(val fmt: ByteArray, val data: ByteArray)

    fun merge(parts: List<File>, out: File): File {
        if (parts.isEmpty()) throw IOException("no audio parts")
        if (parts.size == 1) return parts.first()

        val parsed = parts.map { read(it) }
        val fmt = parsed.first().fmt
        if (parsed.any { !it.fmt.contentEquals(fmt) }) {
            return parts.first()
        }

        val dataSize = parsed.sumOf { it.data.size }
        out.outputStream().use { o ->
            o.write("RIFF".toByteArray(Charsets.US_ASCII))
            o.write(intLe(4 + 8 + fmt.size + 8 + dataSize))
            o.write("WAVE".toByteArray(Charsets.US_ASCII))
            o.write("fmt ".toByteArray(Charsets.US_ASCII))
            o.write(intLe(fmt.size))
            o.write(fmt)
            o.write("data".toByteArray(Charsets.US_ASCII))
            o.write(intLe(dataSize))
            parsed.forEach { o.write(it.data) }
        }
        return out
    }

    private fun read(file: File): Parsed {
        val bytes = file.readBytes()
        if (bytes.size < 12) throw IOException("not a wav: ${file.name}")
        var pos = 12
        var fmt: ByteArray? = null
        var data: ByteArray? = null
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val size = leInt(bytes, pos + 4)
            if (size < 0) break
            val start = pos + 8
            val end = minOf(start + size, bytes.size)
            when (id) {
                "fmt " -> fmt = bytes.copyOfRange(start, end)
                "data" -> data = bytes.copyOfRange(start, end)
            }
            pos = start + size + (size and 1)
        }
        return Parsed(
            fmt = fmt ?: throw IOException("wav has no fmt chunk"),
            data = data ?: throw IOException("wav has no data chunk")
        )
    }

    private fun leInt(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or
            ((b[o + 1].toInt() and 0xFF) shl 8) or
            ((b[o + 2].toInt() and 0xFF) shl 16) or
            ((b[o + 3].toInt() and 0xFF) shl 24)

    private fun intLe(v: Int): ByteArray = byteArrayOf(
        (v and 0xFF).toByte(),
        ((v shr 8) and 0xFF).toByte(),
        ((v shr 16) and 0xFF).toByte(),
        ((v shr 24) and 0xFF).toByte()
    )
}
