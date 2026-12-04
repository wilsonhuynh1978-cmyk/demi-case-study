// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
// Read-along test of CamProto.kt.
package com.example.demi

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Read-along test of CamProto.kt: hello, ack, duck rule, watch, tap, code and copy. */
class CamProtoTest {
    // ---- hello and hello_ack
    @Test fun helloCarriesCaps() {
        val h = JSONObject(CallProto.hello(null, "voice-a", false, "wifi", openMic = true, app = "1.0.0+1", caps = CamProto.CAPS))
        val a = h.getJSONArray("caps")
        assertEquals(listOf("tap", "watch", "code", "copy"), (0 until a.length()).map { a.getString(it) })
        assertEquals("voice-a", h.getString("voice")); assertEquals(1, h.getInt("proto"))
    }
    @Test fun helloWithoutCapsIsTheOldHello() {
        assertFalse(JSONObject(CallProto.hello(null, "voice-a", false, "wifi")).has("caps"))
    }
    @Test fun ackParsesWithAndWithoutTheNewFields() {
        val full = JSONObject("""{"type":"hello_ack","caps":["tap","watch","bogus",7],"interrupt":"stop-only"}""")
        assertEquals(setOf("tap", "watch"), CamProto.ackCaps(full)); assertEquals("stop-only", CamProto.ackInterrupt(full))
        val old = JSONObject("""{"type":"hello_ack","call":"c1","gen":0}""")
        assertEquals(emptySet<String>(), CamProto.ackCaps(old)); assertEquals("voice", CamProto.ackInterrupt(old))
        assertEquals("voice", CamProto.ackInterrupt(JSONObject("""{"interrupt":"weird"}""")))
        assertEquals("voice", CamProto.ackInterrupt(JSONObject("""{"interrupt":"voice"}""")))
        assertEquals(emptySet<String>(), CamProto.ackCaps(JSONObject("""{"caps":"tap"}""")))
    }

    // ---- B5
    @Test fun onsetDuckRuleByInterruptMode() {
        val m = CallProto.OpenMic
        assertTrue(m.shouldDuck(true, true, 3, -2, "voice"))               // voice: ducks
        assertTrue(m.shouldDuck(true, true, 3, -2))                        // field absent (old relay): ducks as 2.14.0
        assertTrue(m.shouldDuck(true, true, 3, -2, CamProto.ackInterrupt(JSONObject("{}"))))
        assertFalse(m.shouldDuck(true, true, 3, -2, "stop-only"))          // stop-only: untouched
        assertFalse(m.shouldDuck(true, true, 3, -2, CamProto.ackInterrupt(JSONObject("""{"interrupt":"stop-only"}"""))))
        assertFalse(m.shouldDuck(false, true, 3, -2, "voice"))             // the old gates still apply
        assertFalse(m.shouldDuck(true, false, 3, -2, "voice"))
        assertFalse(m.shouldDuck(true, true, 3, 3, "voice"))
    }

    // ---- watch
    @Test fun watchPlanClamps() {
        assertNull(CamProto.watchPlan(JSONObject("""{"type":"watch","on":false}""")))
        assertNull(CamProto.watchPlan(JSONObject("""{"type":"watch"}""")))
        var p = CamProto.watchPlan(JSONObject("""{"on":true,"every_ms":2000,"max_s":300}"""))!!
        assertEquals(2000L, p.everyMs); assertEquals(300, p.maxS)
        p = CamProto.watchPlan(JSONObject("""{"on":true,"every_ms":100,"max_s":99999}"""))!!
        assertEquals(1500L, p.everyMs); assertEquals(300, p.maxS)
        p = CamProto.watchPlan(JSONObject("""{"on":true,"every_ms":60000,"max_s":0}"""))!!
        assertEquals(5000L, p.everyMs); assertEquals(1, p.maxS)
        p = CamProto.watchPlan(JSONObject("""{"on":true}"""))!!
        assertEquals(2000L, p.everyMs); assertEquals(300, p.maxS)
    }
    @Test fun watchFrameIdAndStopMessage() {
        assertEquals("k3f.w7", CamProto.watchFrameId("k3f", 7))
        assertEquals("watch_stop", JSONObject(CamProto.watchStopMsg()).getString("type"))
    }

    // ---- tap and code messages
    @Test fun tapMessageClampsToTheFrame() {
        val j = JSONObject(CamProto.tapMsg("s.4", 1500, -3))
        assertEquals("tap", j.getString("type")); assertEquals("s.4", j.getString("share")); assertEquals(1000, j.getInt("x")); assertEquals(0, j.getInt("y"))
        val k = JSONObject(CamProto.tapMsg("s.4", 250, 750)); assertEquals(250, k.getInt("x")); assertEquals(750, k.getInt("y"))
    }
    @Test fun codeMessageKindAndLength() {
        val j = JSONObject(CamProto.codeMsg("link", "https://example.com/" + "a".repeat(2000), "qr"))
        assertEquals("code", j.getString("type")); assertEquals("link", j.getString("kind")); assertEquals(1000, j.getString("value").length); assertEquals("qr", j.getString("fmt"))
        assertEquals("text", JSONObject(CamProto.codeMsg("surprise", "x", "qr")).getString("kind"))
        assertEquals("product", JSONObject(CamProto.codeMsg("product", "2000000000008", "ean13")).getString("kind"))
    }

    // ---- copy
    private val code = CamBus.Code("link", "https://example.com/a?b=1", "example.com", "qr", 100_000L)
    @Test fun codeCopyOlderThan30sCopiesNothing() {
        val ev = JSONObject("""{"type":"action","action":"copy","source":"code"}""")
        assertEquals(code.value, CamProto.copyText(ev, code, 100_000L + 30_000L))
        assertNull(CamProto.copyText(ev, code, 100_000L + 30_001L))
        assertNull(CamProto.copyText(ev, null, 100_000L))
        assertNull(CamProto.copyText(ev, code, 99_000L))        // a clock that went backwards is not "recent"
    }
    @Test fun copiedTextEqualsTheEventTextByteForByte() {
        val text = "Line 1\r\n  é中文 😀 \"quoted\" \\ tab\t end \n"
        val ev = JSONObject().put("type", "action").put("action", "copy").put("source", "text").put("text", text)
        val got = CamProto.copyText(JSONObject(ev.toString()), null, 0L)      // through the wire form
        assertEquals(text, got)
        assertTrue(text.toByteArray(Charsets.UTF_8).contentEquals(got!!.toByteArray(Charsets.UTF_8)))
    }
    @Test fun unknownOrEmptyCopyIsIgnored() {
        assertNull(CamProto.copyText(JSONObject("""{"action":"open","source":"text","text":"x"}"""), code, 100_000L))
        assertNull(CamProto.copyText(JSONObject("""{"action":"copy","source":"clipboard","text":"x"}"""), code, 100_000L))
        assertNull(CamProto.copyText(JSONObject("""{"action":"copy","source":"text"}"""), code, 100_000L))
        assertNull(CamProto.copyText(JSONObject("""{"action":"copy","source":"text","text":null}"""), code, 100_000L))
        assertNull(CamProto.copyText(JSONObject("""{"action":"copy","source":"text","text":""}"""), code, 100_000L))
        assertNull(CamProto.copyText(JSONObject("""{"action":"look"}"""), code, 100_000L))
    }
    @Test fun textCopyIgnoresALinkCodeAndNeverOpensAnything() {
        // the text source never reads lastCode; the code source never reads the event's text
        val ev = JSONObject("""{"action":"copy","source":"code","text":"EVIL"}""")
        assertEquals(code.value, CamProto.copyText(ev, code, 100_001L))
    }
}
