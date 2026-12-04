// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
// Read-along test of FramePick.kt.
package com.example.demi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FramePickTest {
    private fun checker(w: Int, h: Int, cell: Int) = ByteArray(w * h) { i ->
        val x = i % w; val y = i / w
        if (((x / cell) + (y / cell)) % 2 == 0) 0 else 255.toByte()
    }
    private fun flat(w: Int, h: Int) = ByteArray(w * h) { 128.toByte() }
    private fun smooth(w: Int, h: Int) = ByteArray(w * h) { i -> ((i % w) * 255 / w).toByte() }
    private fun f(at: Long, sharp: Double) = FramePick.Frame(at, sharp, ByteArray(1))

    @Test fun sharpImageScoresHigherThanBlurredOrFlat() {
        val sharp = FramePick.sharpness(checker(64, 64, 2), 64, 64)
        val soft = FramePick.sharpness(smooth(64, 64), 64, 64)
        val flat = FramePick.sharpness(flat(64, 64), 64, 64)
        assertTrue(sharp > soft); assertTrue(soft >= flat); assertEquals(0.0, flat, 0.0001)
    }

    @Test fun honoursStrideAndStep() {
        val w = 32; val h = 32; val stride = 40
        val padded = ByteArray(stride * h) { i -> if ((i % stride) / 2 % 2 == 0) 0 else 255.toByte() }
        assertTrue(FramePick.sharpness(padded, w, h, stride) > 1000.0)
        assertTrue(FramePick.sharpness(checker(64, 64, 4), 64, 64, step = 2) >= 0.0)
        assertEquals(0.0, FramePick.sharpness(ByteArray(4), 2, 2), 0.0)
    }

    @Test fun picksTheSharpestOfTheLastSecond() {
        val frames = listOf(f(9000, 50.0), f(9400, 300.0), f(9800, 120.0))
        assertEquals(1, FramePick.pick(frames, 10_000))
    }

    @Test fun ignoresFramesOlderThanTheWindowUnlessAllAreOld() {
        val frames = listOf(f(7000, 900.0), f(9500, 100.0))
        assertEquals(1, FramePick.pick(frames, 10_000))
        assertEquals(1, FramePick.pick(frames, 20_000))     // all stale: the newest
        assertNull(FramePick.pick(emptyList(), 10_000))
    }

    @Test fun ringKeepsOnlyTheLastFewFramesInMemory() {
        val r = FrameRing(3)
        for (i in 1..5) r.add(f(i * 100L, i.toDouble()))
        assertEquals(3, r.size())
        assertEquals(5.0, r.best(600)!!.sharp, 0.0)
        r.clear(); assertNull(r.best(600))
    }

    @Test fun bufferSharpnessMatchesArrayAndNeedsNoCopy() {
        val a = checker(64, 48, 4)
        val buf = java.nio.ByteBuffer.wrap(a)
        buf.position(buf.limit())          // position is irrelevant: absolute reads
        assertEquals(FramePick.sharpness(a, 64, 48, 64, 2), FramePick.sharpness(buf, 64, 48, 64, 2), 1e-9)
        assertEquals(0.0, FramePick.sharpness(java.nio.ByteBuffer.allocate(10), 64, 48, 64, 2), 0.0)   // short buffer: safe zero
    }

    @Test fun frameKeepsItsSceneSignatureAndOldConstructorStillWorks() {
        val a = FramePick.Frame(1L, 2.0, ByteArray(1))
        assertEquals(null, a.sig)
        val b = FramePick.Frame(1L, 2.0, ByteArray(1), ByteArray(192))
        assertEquals(192, b.sig!!.size)
    }

    @Test fun sharpestWithinTheWindowWinsButNeverAnOldOneOverAFreshOne() {
        val frames = listOf(FramePick.Frame(1000, 900.0, ByteArray(1)), FramePick.Frame(2500, 50.0, ByteArray(1)))
        assertEquals(1, FramePick.pick(frames, 2900))        // the sharp one is 1.9 s old: outside the 1 s window
    }

    @Test fun sendScaleCapsLongSideAt1024() {
        assertEquals(0.8f, FramePick.sendScale(1280, 960), 0.001f)
        assertEquals(1f, FramePick.sendScale(640, 480), 0f)
        assertEquals(1024, (1024 * FramePick.sendScale(1024, 768)).toInt())
        assertEquals(1024, FramePick.SEND_LONG_SIDE); assertEquals(85, FramePick.SEND_QUALITY)
        assertTrue(FramePick.MIN_FRAME_GAP_MS >= 200)        // <= 5 fps
        assertTrue(60_000 / FramePick.SCAN_GAP_MS <= 10)     // <= 10 scans a minute
    }
}
