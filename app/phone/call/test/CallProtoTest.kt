// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
// Read-along test of CallProto.kt.
package com.example.demi

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** STEP 13: the call socket's wire format and fallback rules (pure; the relay has its own tests). */
class CallProtoTest {
    @Test fun wsUrlMapsSchemes() {
        assertEquals("ws://192.0.2.10:8080/call", CallProto.wsUrl("http://192.0.2.10:8080"))
        assertEquals("ws://192.0.2.10:8080/call", CallProto.wsUrl("http://192.0.2.10:8080/"))
        assertEquals("wss://relay.example.com/call", CallProto.wsUrl("https://relay.example.com"))
    }

    @Test fun audioMessageHeaderAndLittleEndianPcm() {
        val m = CallProto.audioMsg(0x01020304, shortArrayOf(1, -2, 0x1234), 1, 2)
        assertEquals(5 + 4, m.size)
        assertArrayEquals(byteArrayOf(1, 1, 2, 3, 4), m.copyOfRange(0, 5))
        assertArrayEquals(byteArrayOf(0xFE.toByte(), 0xFF.toByte(), 0x34, 0x12), m.copyOfRange(5, 9))
    }

    @Test fun twentyMsIs640Bytes() {
        assertEquals(5 + 640, CallProto.audioMsg(7, ShortArray(CallProto.FRAME_SAMPLES), 0, CallProto.FRAME_SAMPLES).size)
    }

    @Test fun frameMessage() {
        val m = CallProto.frameMsg("abc123", byteArrayOf(9, 8, 7))
        assertEquals(2, m[0].toInt())
        assertEquals(6, m[1].toInt())
        assertEquals("abc123", String(m, 2, 6, Charsets.US_ASCII))
        assertArrayEquals(byteArrayOf(9, 8, 7), m.copyOfRange(8, 11))
    }

    @Test fun playHeaderParse() {
        val p = CallProto.parsePlay(byteArrayOf(1, 0x01, 0x02, 0x00, 0x05, 10, 11))!!
        assertEquals(0x0102, p.gen); assertEquals(5, p.seq); assertEquals(5, p.offset)
        val hi = CallProto.parsePlay(byteArrayOf(1, 0xFF.toByte(), 0xFE.toByte(), 0xFF.toByte(), 0xFF.toByte()))!!
        assertEquals(0xFFFE, hi.gen); assertEquals(0xFFFF, hi.seq)       // unsigned
        assertNull(CallProto.parsePlay(byteArrayOf(2, 0, 0, 0, 0)))
        assertNull(CallProto.parsePlay(byteArrayOf(1, 0, 0)))
    }

    @Test fun helloAndListenJson() {
        val h = JSONObject(CallProto.hello("abc", "voice-a", false, "wifi"))
        assertEquals("hello", h.getString("type")); assertEquals("abc", h.getString("resume")); assertEquals(1, h.getInt("proto"))
        assertFalse(JSONObject(CallProto.hello(null, "voice-a", false, "cell")).has("resume"))
        val l = JSONObject(CallProto.listen(true, "f1", false, true, "net=wifi", "voice-a", true, "wifi"))
        assertEquals("f1", l.getString("share")); assertFalse(l.getBoolean("boxes")); assertTrue(l.getBoolean("noframe"))
        assertTrue(l.getBoolean("cont")); assertTrue(l.getBoolean("relisten")); assertEquals("net=wifi", l.getString("timing"))
        val plain = JSONObject(CallProto.listen(false, null, null, true, "", "voice-a", false, "cell"))
        assertFalse(plain.has("share")); assertFalse(plain.has("noframe")); assertFalse(plain.has("cont")); assertFalse(plain.has("timing"))
    }

    @Test fun backoffDoublesAndCaps() {
        assertEquals(listOf(500L, 1000L, 2000L, 4000L, 8000L, 8000L, 8000L), (1..7).map { CallProto.backoffMs(it) })
    }

    @Test fun fallbackRules() {
        assertTrue(CallProto.useSocket(callMode = true, linkOpen = true))
        assertFalse(CallProto.useSocket(callMode = false, linkOpen = true))     // setting off: always HTTP
        assertFalse(CallProto.useSocket(callMode = true, linkOpen = false))     // socket not open (3 s rule): HTTP
        assertEquals(3000L, CallProto.OPEN_TIMEOUT_MS)
    }
}
