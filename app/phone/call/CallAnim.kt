// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
package com.example.demi

import kotlin.math.exp

// Pure animation logic for the call screen. NO android imports. No allocation in any per-frame method.

/** Exponential approach: cur + (target - cur) * (1 - exp(-rate * dt)). */
fun approach(cur: Float, target: Float, dt: Float, rate: Float): Float =
    cur + (target - cur) * (1f - exp(-rate * dt))

/** Fast attack, slower release: turns a 10 Hz level into continuous motion. */
class LevelSmoother(val attack: Float = 30f, val release: Float = 8f) {
    var value = 0f
    fun step(target: Float, dt: Float): Float {
        value = approach(value, target, dt, if (target > value) attack else release)
        return value
    }
    fun reset() { value = 0f }
}

/** Damped spring toward [target]; semi-implicit Euler, dt clamped so a hitch cannot blow it up. */
class Spring(val stiffness: Float = 220f, val damping: Float = 14f) {
    var x = 0f
    var v = 0f
    var target = 0f
    fun step(dt: Float): Float {
        val d = if (dt > 0.033f) 0.033f else dt
        if (d <= 0f) return x
        // two substeps keep it stable at 30 fps
        val h = d * 0.5f
        for (i in 0 until 2) {
            v += (stiffness * (target - x) - damping * v) * h
            x += v * h
        }
        return x
    }
    fun kick(dv: Float) { v += dv }
}

/** Decides which vsyncs become a draw so the screen never draws faster than [targetHz]. */
class FramePacer(var targetHz: Int = 60) {
    private var next = 0L
    fun shouldDraw(frameNs: Long): Boolean {
        val period = 1_000_000_000L / (if (targetHz < 1) 1 else targetHz)
        if (next == 0L || frameNs > next + period) next = frameNs   // first frame or stall: resync
        if (frameNs + 4_000_000L < next) return false
        next += period
        return true
    }
    fun reset() { next = 0L }
}

/** Frame cadence over the last [capacity] draws (UI thread only). */
class FrameStats(private val capacity: Int = 240) {
    private val ms = FloatArray(capacity)
    private val slow = BooleanArray(capacity)
    private var count = 0
    private var head = 0
    private var lastNs = 0L

    /** [targetHz]: the loop's own target; a frame is slow only when its gap exceeds 1.5 x the target period. */
    fun record(frameNs: Long, targetHz: Int = 60) {
        val last = lastNs
        lastNs = frameNs
        if (last == 0L) return
        val gap = (frameNs - last) / 1_000_000f
        if (gap > 250f || gap <= 0f) return          // a pause, not jank
        ms[head] = gap
        slow[head] = gap > 1500f / (if (targetHz < 1) 1 else targetHz)
        head = (head + 1) % capacity
        if (count < capacity) count++
    }

    fun fps(): Float {
        if (count == 0) return 0f
        var sum = 0f
        for (i in 0 until count) sum += ms[i]
        return if (sum <= 0f) 0f else 1000f * count / sum
    }

    fun slowPct(): Float {
        if (count == 0) return 0f
        var slow = 0
        for (i in 0 until count) if (this.slow[i]) slow++
        return 100f * slow / count
    }

    /** At least 120 intervals recorded and at least 20 % of the last 120 slow (see record). */
    fun sustainedSlow(): Boolean {
        if (count < 120) return false
        var slow = 0
        var idx = head
        for (i in 0 until 120) {
            idx = if (idx == 0) capacity - 1 else idx - 1
            if (this.slow[idx]) slow++
        }
        return slow * 5 >= 120
    }

    fun reset() { count = 0; head = 0; lastNs = 0L }
}

object FrameMeter {
    val stats = FrameStats()
    var visible = false
}

enum class DrawMode { FULL, SIMPLE, STILL }

object SimpleMode {
    fun decide(widthDp: Float, animatorsOn: Boolean, sustainedSlow: Boolean): DrawMode = when {
        !animatorsOn -> DrawMode.STILL
        widthDp < 200f || sustainedSlow -> DrawMode.SIMPLE
        else -> DrawMode.FULL
    }
}

/** Counts relay progress beats while Demi is THINKING; drives the 8-dot step trail. */
class BeatTracker(val slots: Int = 8) {
    private var inited = false
    private var seen = 0
    private var count = 0
    var lastBeatS = 0f
        private set

    /** 1..slots when count > 0 (slots when an exact multiple), else 0. */
    val filled: Int get() = if (count == 0) 0 else (count - 1) % slots + 1
    val lap: Int get() = if (count == 0) 0 else (count - 1) / slots

    /** Returns true when this call is a new beat. Entering THINKING is not a beat; the first status() of the span is. */
    fun update(scene: Scene, beats: Int, nowS: Float): Boolean {
        if (!inited) { inited = true; seen = beats }
        if (scene != Scene.THINKING) { count = 0; seen = beats; return false }
        if (beats == seen) return false
        seen = beats
        count++
        lastBeatS = nowS
        return true
    }

    fun reset() { count = 0; lastBeatS = 0f; inited = false }
}

/** Infers "the owner cut her off" from scene changes (see plan D4). Fixed 64-slot, 1 s ring. */
class InterruptDetector {
    private val ts = FloatArray(64)
    private val mics = FloatArray(64)
    private val spk = FloatArray(64)
    private var head = 0
    private var n = 0

    fun sample(nowS: Float, mic: Float, speaker: Float) {
        ts[head] = nowS; mics[head] = mic; spk[head] = speaker
        head = (head + 1) and 63
        if (n < 64) n++
    }

    private fun micPeak(nowS: Float, windowS: Float): Float {
        var peak = 0f
        var idx = head
        for (i in 0 until n) {
            idx = (idx + 63) and 63
            val t = ts[idx]
            if (nowS - t > windowS) break
            if (t <= nowS && mics[idx] > peak) peak = mics[idx]
        }
        return peak
    }

    private fun speakerPeak(nowS: Float, windowS: Float): Float {
        var peak = 0f
        var idx = head
        for (i in 0 until n) {
            idx = (idx + 63) and 63
            val t = ts[idx]
            if (nowS - t > windowS) break
            if (t <= nowS && spk[idx] > peak) peak = spk[idx]
        }
        return peak
    }

    fun onScene(prev: Scene, next: Scene, nowS: Float): Boolean {
        if (prev != Scene.SPEAKING) return false
        if (next == Scene.LISTENING) return true
        return next == Scene.IDLE && speakerPeak(nowS, 0.3f) >= 0.12f && micPeak(nowS, 1.2f) >= 0.25f
    }
}

enum class Prop { BRACKET, PAGE, ENVELOPE, SPARK, NOTE, FOLDER, HEART, LENS }

object SceneMap {
    fun prop(screen: Screen): Prop = when (screen) {
        Screen.CODE, Screen.NONE -> Prop.BRACKET
        Screen.CALENDAR -> Prop.PAGE
        Screen.EMAIL -> Prop.ENVELOPE
        Screen.WEB -> Prop.SPARK
        Screen.MEMORY -> Prop.NOTE
        Screen.FILES -> Prop.FOLDER
        Screen.FAMILY -> Prop.HEART
        Screen.VISION -> Prop.LENS
    }

    /** ARGB from the companion palette (hard-coded so this file stays free of android classes). */
    fun tint(screen: Screen): Int = when (screen) {
        Screen.CODE, Screen.NONE -> 0xFF9FE3C1.toInt()   // MINT
        Screen.CALENDAR -> 0xFFFFD86B.toInt()            // BUTTER
        Screen.EMAIL -> 0xFFFF8A7A.toInt()               // CORAL
        Screen.WEB -> 0xFFA9D8FF.toInt()                 // SKY
        Screen.MEMORY -> 0xFFFFD86B.toInt()              // BUTTER
        Screen.FILES -> 0xFFC8742E.toInt()               // COPPER
        Screen.FAMILY -> 0xFFF4A3B4.toInt()              // pink
        Screen.VISION -> 0xFFC9B6FF.toInt()              // LAVENDER
    }
}

/** Tiny deterministic generator, no java.util.Random per frame. */
class Lcg(seed: Int) {
    private var s = seed
    fun next(): Int { s = s * 1664525 + 1013904223; return s }
    fun range(lo: Float, hi: Float): Float = lo + ((next() ushr 8) and 0xFFFFFF) / 16777216f * (hi - lo)
}
