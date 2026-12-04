// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
// Read-along test of MicLevel.kt and CallCounters.kt.
package com.example.demi

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class CallAudio2132Test {
    @Test fun duckVolume() { assertEquals(0.5f, CallProto.OpenMic.DUCK_VOLUME, 0f) }

    @Test fun duckGate() {
        val d = CallProto.OpenMic
        assertTrue(d.shouldDuck(true, true, 3, -2))          // first duck
        assertFalse(d.shouldDuck(true, true, 3, 3))          // same gen, spent
        assertTrue(d.shouldDuck(true, true, 4, 3))           // new gen
        assertFalse(d.shouldDuck(false, true, 4, 3))
        assertFalse(d.shouldDuck(true, false, 4, 3))
        assertTrue(d.shouldDuck(true, true)); assertFalse(d.shouldDuck(false, true)); assertFalse(d.shouldDuck(true, false))
    }

    @Test fun lastSpeechWindowReplay() {
        assertEquals(-1, CallProto.lastSpeechWindow(emptyList()))
        assertEquals(-1, CallProto.lastSpeechWindow(listOf(false, false)))
        assertEquals(2, CallProto.lastSpeechWindow(listOf(false, true, true, false)))
        assertEquals(0, CallProto.lastSpeechWindow(listOf(true, false, false)))
    }

    @Test fun firstHoldBlockSkipsPreStartAudio() {
        // 30 blocks drained, last one is the current frame, 15 arrived during the hold: replay starts at block 14.
        assertEquals(14, CallProto.firstHoldBlock(30, 15))
        // No hold (or nothing held): nothing is replayed through the VAD.
        assertEquals(29, CallProto.firstHoldBlock(30, 0))
        // The backlog was capped shorter than the hold: replay all of it.
        assertEquals(0, CallProto.firstHoldBlock(30, 40))
        assertEquals(0, CallProto.firstHoldBlock(1, 5))
        assertEquals(0, CallProto.firstHoldBlock(0, 0))
    }

    @Test fun socketWait() {
        assertEquals(1500L, CallProto.socketWaitMs("wifi"))
        assertEquals(3000L, CallProto.socketWaitMs("cell"))
        assertEquals(1500L, CallProto.socketWaitMs("other"))
    }

    @Test fun holdForSocket() {
        assertTrue(CallProto.holdForSocket(true, true, 99, 100))
        assertFalse(CallProto.holdForSocket(true, true, 100, 100))
        assertFalse(CallProto.holdForSocket(true, true, 101, 100))
        assertFalse(CallProto.holdForSocket(false, true, 0, 100))
        assertFalse(CallProto.holdForSocket(true, false, 0, 100))
    }

    @Test fun statsJson() {
        val s = CallProto.statsJson(4, 1, 0, false)
        assertEquals("{\"type\":\"stats\",\"ducks\":4,\"duck_timer\":1,\"under\":0,\"final\":false}", s)
        val j = JSONObject(s)
        assertEquals("stats", j.getString("type")); assertEquals(4, j.getInt("ducks")); assertEquals(1, j.getInt("duck_timer"))
        assertEquals(0, j.getInt("under")); assertTrue(j.get("final") is Boolean)
        assertTrue(JSONObject(CallProto.statsJson(1, 1, 1, true)).getBoolean("final"))
    }

    @Test fun networkChanged() {
        assertFalse(CallProto.networkChanged(null, 7L))
        assertFalse(CallProto.networkChanged(7L, 7L))
        assertTrue(CallProto.networkChanged(7L, 8L))
    }

    @Test fun countersReset() {
        CallCounters.ducks.set(3); CallCounters.duckTimer.set(2); CallCounters.under.set(1)
        assertEquals("{\"type\":\"stats\",\"ducks\":3,\"duck_timer\":2,\"under\":1,\"final\":true}", CallCounters.json(true))
        CallCounters.reset()
        assertEquals(0, CallCounters.ducks.get()); assertEquals(0, CallCounters.duckTimer.get()); assertEquals(0, CallCounters.under.get())
    }
}
