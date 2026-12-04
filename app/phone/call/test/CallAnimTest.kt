// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
// Read-along test of CallAnim.kt.
package com.example.demi

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class CallAnimTest {
    private fun draws(hz: Int, target: Int, seconds: Int = 1): Int {
        val p = FramePacer(target)
        var c = 0
        val frames = hz * seconds
        for (i in 0 until frames) if (p.shouldDraw(1_000_000_000L + i * 1_000_000_000L / hz)) c++
        return c
    }

    @Test fun micRms() {
        assertEquals(0f, MicLevel.rms(ShortArray(100), 100), 0f)
        val sq = ShortArray(100) { if (it % 2 == 0) 32767 else -32768 }
        assertEquals(1f, MicLevel.rms(sq, 100), 0f)
        val sine = ShortArray(1600) { (32768 * 0.1 * sin(2 * PI * it / 40.0)).toInt().toShort() }   // -20 dBFS peak
        assertEquals(0.354f, MicLevel.rms(sine, 1600), 0.01f)
        assertEquals(0f, MicLevel.rms(sine, 0), 0f)
        assertEquals(0f, MicLevel.rms(sine, -3), 0f)
    }

    @Test fun micPublishAndClear() {
        MicLevel.publish(ShortArray(10) { 3000 }, 10)
        assertTrue(MicLevel.level > 0f); assertTrue(MicLevel.atMs > 0L)
        MicLevel.clear(); assertEquals(0f, MicLevel.level, 0f)
    }

    @Test fun smootherAttackFastReleaseSlow() {
        val s = LevelSmoother()
        for (i in 0 until 6) s.step(1f, 1f / 60)
        assertTrue("rise ${s.value}", s.value >= 0.9f)
        val up = s.value
        for (i in 0 until 6) s.step(0f, 1f / 60)
        assertTrue("fall ${s.value}", s.value > up * 0.4f)       // slower than it rose
        s.reset(); assertEquals(0f, s.value, 0f)
    }

    @Test fun pacer() {
        assertEquals(60, draws(60, 60))
        assertTrue(draws(90, 60) in 58..60)
        assertTrue(draws(120, 60) in 59..61)
        assertTrue(draws(144, 60) in 55..61)
        assertTrue("30 on 120: ${draws(120, 30)}", draws(120, 30) in 29..31)
    }

    @Test fun pacerStallResyncsWithoutBurst() {
        val p = FramePacer(60)
        var t = 1_000_000_000L
        val step = 8_333_333L
        repeat(60) { p.shouldDraw(t); t += step }
        t += 200_000_000L                       // 200 ms stall
        var burst = 0
        repeat(12) { if (p.shouldDraw(t)) burst++; t += step }   // 100 ms of vsyncs: at most ~6 draws
        assertTrue("burst $burst", burst <= 7)
    }

    @Test fun statsSteady() {
        val s = FrameStats()
        var t = 1_000_000_000L
        repeat(200) { s.record(t); t += 16_700_000L }
        assertEquals(60f, s.fps(), 0.5f)
        assertEquals(0f, s.slowPct(), 0f)
        assertFalse(s.sustainedSlow())
    }

    @Test fun statsSlowAndGaps() {
        val s = FrameStats()
        var t = 1_000_000_000L
        for (i in 0 until 200) { s.record(t); t += if (i % 10 < 3) 33_000_000L else 16_700_000L }
        assertEquals(30f, s.slowPct(), 2f)
        assertTrue(s.sustainedSlow())
        s.reset()
        assertEquals(0f, s.fps(), 0f)
        assertFalse(s.sustainedSlow())
        // gaps over 250 ms are ignored
        t = 5_000_000_000L
        s.record(t); s.record(t + 300_000_000L); s.record(t + 316_700_000L)
        assertEquals(0f, s.slowPct(), 0f)
        assertEquals(60f, s.fps(), 1f)
    }

    private fun feed(s: FrameStats, ms: Float, seconds: Int, hz: Int) {
        var t = 1_000_000_000L
        val step = (ms * 1_000_000f).toLong()
        repeat((seconds * 1000f / ms).toInt()) { s.record(t, hz); t += step }
    }

    @Test fun statsRelativeToTarget() {
        val a = FrameStats(); feed(a, 33.3f, 10, 30)
        assertFalse(a.sustainedSlow()); assertEquals(0f, a.slowPct(), 0f)
        val b = FrameStats(); feed(b, 16.7f, 10, 60)
        assertFalse(b.sustainedSlow()); assertEquals(0f, b.slowPct(), 0f)
        val c = FrameStats(); feed(c, 40f, 10, 60)
        assertTrue(c.sustainedSlow()); assertEquals(100f, c.slowPct(), 0.1f)
        val d = FrameStats(); feed(d, 60f, 10, 30)
        assertTrue(d.sustainedSlow())
    }

    @Test fun statsMixedTargets() {
        val s = FrameStats(); feed(s, 33.3f, 5, 30)
        s.reset()                                   // what the draw loop does when hz changes
        assertEquals(0f, s.fps(), 0f); assertFalse(s.sustainedSlow())
        feed(s, 16.7f, 5, 60)
        assertEquals(0f, s.slowPct(), 0f)
    }

    @Test fun simpleModeBranches() {
        assertEquals(DrawMode.STILL, SimpleMode.decide(400f, false, false))
        assertEquals(DrawMode.STILL, SimpleMode.decide(100f, false, true))
        assertEquals(DrawMode.SIMPLE, SimpleMode.decide(150f, true, false))
        assertEquals(DrawMode.SIMPLE, SimpleMode.decide(400f, true, true))
        assertEquals(DrawMode.FULL, SimpleMode.decide(200f, true, false))
        assertEquals(DrawMode.FULL, SimpleMode.decide(411f, true, false))
    }

    @Test fun beatTracker() {
        val b = BeatTracker()
        assertFalse(b.update(Scene.IDLE, 5, 0f))
        assertFalse(b.update(Scene.THINKING, 5, 1f))       // entering is not a beat
        assertEquals(0, b.filled)
        for (i in 1..10) assertTrue(b.update(Scene.THINKING, 5 + i, 1f + i))
        assertEquals(2, b.filled); assertEquals(1, b.lap); assertEquals(11f, b.lastBeatS, 0f)
        assertFalse(b.update(Scene.THINKING, 15, 12f))      // same value: no beat
        assertFalse(b.update(Scene.SPEAKING, 15, 13f))
        assertEquals(0, b.filled); assertEquals(0, b.lap)
        assertFalse(b.update(Scene.THINKING, 15, 14f))
        assertTrue(b.update(Scene.THINKING, 16, 15f))
        assertEquals(1, b.filled)
        repeat(7) { b.update(Scene.THINKING, 17 + it, 16f) }
        assertEquals(8, b.filled); assertEquals(0, b.lap)
        b.reset(); assertEquals(0, b.filled)
    }

    @Test fun interruptDetector() {
        val d = InterruptDetector()
        assertTrue(d.onScene(Scene.SPEAKING, Scene.LISTENING, 1f))
        // loud speaker tail, silent mic: a normal end of reply, no interrupt
        for (i in 0 until 10) d.sample(1f + i * 0.05f, 0.02f, 0.4f)
        assertFalse(d.onScene(Scene.SPEAKING, Scene.IDLE, 1.5f))
        // loud speaker + recent loud mic: she was cut off
        val l = InterruptDetector()
        for (i in 0 until 10) l.sample(1f + i * 0.05f, if (i == 3) 0.5f else 0.02f, 0.4f)
        assertTrue(l.onScene(Scene.SPEAKING, Scene.IDLE, 1.5f))
        // loud mic but too old (more than 1.2 s)
        val o = InterruptDetector()
        o.sample(1f, 0.6f, 0f)
        for (i in 0 until 10) o.sample(3f + i * 0.05f, 0.02f, 0.4f)
        assertFalse(o.onScene(Scene.SPEAKING, Scene.IDLE, 3.5f))
        val q = InterruptDetector()
        for (i in 0 until 10) q.sample(1f + i * 0.05f, 0.6f, 0.02f)
        assertFalse(q.onScene(Scene.SPEAKING, Scene.IDLE, 1.5f))
        for (i in 0 until 10) l.sample(3f + i * 0.05f, 0.6f, 0.01f)
        assertFalse("stale loud sample", l.onScene(Scene.SPEAKING, Scene.IDLE, 3.5f))
        assertFalse(d.onScene(Scene.THINKING, Scene.SPEAKING, 1.5f))
        assertFalse(d.onScene(Scene.THINKING, Scene.LISTENING, 1.5f))
    }

    @Test fun springOvershootsOnceAndSettles() {
        val s = Spring(); s.target = 1f
        var max = 0f; var t = 0f; var crossings = 0; var above = false
        while (t < 0.6f) {
            s.step(1f / 60); t += 1f / 60
            if (s.x > max) max = s.x
            val a = s.x > 1f
            if (a != above) { crossings++; above = a }
        }
        assertTrue("max $max", max > 1.02f)
        assertTrue("crossings $crossings", crossings <= 2)
        assertEquals(1f, s.x, 0.03f)
        val v0 = s.v; s.kick(5f); assertEquals(v0 + 5f, s.v, 0.0001f)
    }

    @Test fun sceneMapAllScreens() {
        val want = mapOf(Screen.CODE to Prop.BRACKET, Screen.CALENDAR to Prop.PAGE, Screen.EMAIL to Prop.ENVELOPE,
            Screen.WEB to Prop.SPARK, Screen.MEMORY to Prop.NOTE, Screen.FILES to Prop.FOLDER,
            Screen.FAMILY to Prop.HEART, Screen.VISION to Prop.LENS, Screen.NONE to Prop.BRACKET)
        assertEquals(9, Screen.values().size)
        for (sc in Screen.values()) {
            assertEquals(want[sc], SceneMap.prop(sc))
            assertEquals(0xFF, (SceneMap.tint(sc) ushr 24) and 0xFF)
        }
    }

    @Test fun lcgDeterministic() {
        val a = Lcg(42); val b = Lcg(42)
        repeat(20) { assertEquals(a.next(), b.next()) }
        val c = Lcg(7)
        repeat(100) { val v = c.range(2f, 4f); assertTrue(v >= 2f && v < 4f) }
        assertNotEquals(Lcg(1).next(), Lcg(2).next())
    }
}

