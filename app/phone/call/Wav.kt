// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
package com.example.demi

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Pure helpers (unit-tested on the JVM): float PCM -> 16-bit WAV, and WAV header parsing. */
object Wav {
    fun encode(samples: FloatArray, sampleRate: Int = 16000): ByteArray {
        val data = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (s in samples) data.putShort((s.coerceIn(-1f, 1f) * 32767f).toInt().toShort())
        return withHeader(data.array(), sampleRate, 1)
    }

    fun withHeader(pcm16: ByteArray, sampleRate: Int, channels: Int): ByteArray {
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()); h.putInt(36 + pcm16.size); h.put("WAVE".toByteArray())
        h.put("fmt ".toByteArray()); h.putInt(16); h.putShort(1); h.putShort(channels.toShort())
        h.putInt(sampleRate); h.putInt(sampleRate * channels * 2); h.putShort((channels * 2).toShort()); h.putShort(16)
        h.put("data".toByteArray()); h.putInt(pcm16.size)
        val out = ByteArrayOutputStream(44 + pcm16.size)
        out.write(h.array()); out.write(pcm16)
        return out.toByteArray()
    }

    data class Pcm(val sampleRate: Int, val channels: Int, val bitsPerSample: Int, val data: ByteArray)

    /** Walks RIFF chunks (the voice engine writes a plain 44-byte header, but don't assume it). */
    fun parse(wav: ByteArray): Pcm {
        require(wav.size >= 12 && String(wav, 0, 4) == "RIFF" && String(wav, 8, 4) == "WAVE") { "not a WAV" }
        val b = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 12
        var rate = 0; var ch = 0; var bits = 0
        while (pos + 8 <= wav.size) {
            val id = String(wav, pos, 4)
            val len = b.getInt(pos + 4)
            val body = pos + 8
            if (id == "fmt ") {
                ch = b.getShort(body + 2).toInt(); rate = b.getInt(body + 4); bits = b.getShort(body + 14).toInt()
            } else if (id == "data") {
                val end = minOf(wav.size, body + len)
                require(rate > 0 && bits == 16) { "unsupported WAV format" }
                return Pcm(rate, ch, bits, wav.copyOfRange(body, end))
            }
            pos = body + len + (len and 1)
        }
        throw IllegalArgumentException("WAV has no data chunk")
    }

    fun durationMs(p: Pcm): Long = p.data.size.toLong() * 1000 / (p.sampleRate * p.channels * 2)
}
