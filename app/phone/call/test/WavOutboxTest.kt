// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
// Read-along test of Wav.kt and Outbox.kt.
package com.example.demi

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.util.Base64

class WavTest {
    @Test fun roundTrip() {
        val samples = FloatArray(1600) { if (it % 2 == 0) 0.5f else -0.5f }
        val wav = Wav.encode(samples)
        assertEquals(44 + 3200, wav.size)
        val p = Wav.parse(wav)
        assertEquals(16000, p.sampleRate); assertEquals(1, p.channels); assertEquals(100L, Wav.durationMs(p))
    }

    @Test fun clipsOutOfRange() {
        val p = Wav.parse(Wav.encode(floatArrayOf(2f, -2f)))
        assertEquals(32767.toShort(), ((p.data[1].toInt() shl 8) or (p.data[0].toInt() and 0xff)).toShort())
    }

    @Test fun skipsExtraChunks() {
        val base = Wav.encode(FloatArray(10))
        // insert a LIST chunk between fmt and data
        val list = "LIST".toByteArray() + byteArrayOf(4, 0, 0, 0) + "abcd".toByteArray()
        val withList = base.copyOfRange(0, 36) + list + base.copyOfRange(36, base.size)
        assertEquals(20, Wav.parse(withList).data.size)
    }

    @Test(expected = IllegalArgumentException::class) fun rejectsGarbage() { Wav.parse("hello world!".toByteArray()) }
}

class OutboxTest {
    @Test fun queueOrderPruneAndRemove() {
        val dir = Files.createTempDirectory("outbox").toFile()
        var now = 1_000_000L
        val ob = Outbox(dir, maxItems = 3, maxAgeMs = 10_000, clock = { now })
        ob.add("converse", "audio/wav", byteArrayOf(1))
        now += 1; ob.add("look", "image/jpeg", byteArrayOf(2), "what is this", "receipt")
        assertEquals(listOf("converse", "look"), ob.list().map { it.kind })
        assertEquals("receipt", ob.list()[1].mode)
        assertEquals("what is this", ob.list()[1].question)
        now += 1; ob.add("converse", "audio/wav", byteArrayOf(3))
        now += 1; ob.add("converse", "audio/wav", byteArrayOf(4))
        assertEquals(3, ob.size())                         // oldest dropped
        ob.remove(ob.list().first().id)
        assertEquals(2, ob.size())
        now += 20_000
        assertEquals(0, ob.size())                         // expired
        dir.deleteRecursively()
    }
}
