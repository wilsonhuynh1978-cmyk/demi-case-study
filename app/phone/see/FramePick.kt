// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
package com.example.demi

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Live share (STEP 4): which of the last few camera frames to send with a question. Pure, unit-tested.
 * Sharpness = variance of the Laplacian on a sub-sampled luma plane (cheap; blur and motion lower it).
 */
object FramePick {
    const val WINDOW_MS = 1000L
    const val KEEP = 3
    /** Frame ring / analysis cadence: at most 5 per second (we use ~3). */
    const val MIN_FRAME_GAP_MS = 250L
    /** Long side of frames sent to the relay (the cloud vision model needs no more) and the JPEG quality. */
    const val SEND_LONG_SIDE = 1024      // STEP 12: encoded ONCE on the phone at 1024 px q85; the relay does the only resize
    const val SEND_QUALITY = 85
    /** Live boxes: at most 10 scans a minute. */
    const val SCAN_GAP_MS = 6000L
    /** Scale factor to bring the longer side down to [SEND_LONG_SIDE] (never up). */
    fun sendScale(w: Int, h: Int): Float = (SEND_LONG_SIDE.toFloat() / maxOf(w, h, 1)).coerceAtMost(1f)

    /**
     * Variance of the 4-neighbour Laplacian of [luma] (row stride [stride], image [w] x [h]), sampling
     * every [step]-th pixel so a 1280x720 frame costs about 15k taps.
     */
    fun sharpness(luma: ByteArray, w: Int, h: Int, stride: Int = w, step: Int = 1): Double =
        sharpness(java.nio.ByteBuffer.wrap(luma), w, h, stride, step)

    /** Same, read straight from the camera's Y-plane buffer by absolute index (no copy of the plane, nothing allocated). */
    fun sharpness(luma: java.nio.ByteBuffer, w: Int, h: Int, stride: Int = w, step: Int = 1): Double {
        val s = step.coerceAtLeast(1)
        val cols = w / s; val rows = h / s
        if (cols < 3 || rows < 3) return 0.0
        val lim = luma.limit()
        if ((rows - 1) * s * stride + (cols - 1) * s >= lim) return 0.0
        fun px(cx: Int, cy: Int) = (luma.get(cy * s * stride + cx * s).toInt() and 0xff)
        var n = 0; var sum = 0.0; var sum2 = 0.0
        for (y in 1 until rows - 1) for (x in 1 until cols - 1) {
            val v = (4 * px(x, y) - px(x - 1, y) - px(x + 1, y) - px(x, y - 1) - px(x, y + 1)).toDouble()
            sum += v; sum2 += v * v; n++
        }
        if (n == 0) return 0.0
        val mean = sum / n
        return sum2 / n - mean * mean
    }

    /** [sig] = scene signature ([ShareFlow.signature]) used to decide whether a second frame is worth sending. */
    class Frame(val atMs: Long, val sharp: Double, val jpeg: ByteArray, val sig: ByteArray? = null)

    /** Index of the sharpest frame no older than [windowMs]; if all are older, the newest; null when empty. */
    fun pick(frames: List<Frame>, nowMs: Long, windowMs: Long = WINDOW_MS): Int? {
        if (frames.isEmpty()) return null
        var best = -1
        for (i in frames.indices) {
            if (nowMs - frames[i].atMs > windowMs) continue
            if (best < 0 || frames[i].sharp > frames[best].sharp) best = i
        }
        return if (best >= 0) best else frames.indices.maxByOrNull { frames[it].atMs }
    }
}

/** The last [FramePick.KEEP] frames, in memory only (nothing touches the disk). */
class FrameRing(private val keep: Int = FramePick.KEEP) {
    private val frames = ArrayList<FramePick.Frame>()

    @Synchronized fun add(f: FramePick.Frame) { frames.add(f); while (frames.size > keep) frames.removeAt(0) }
    @Synchronized fun best(nowMs: Long): FramePick.Frame? = FramePick.pick(frames, nowMs)?.let { frames[it] }
    @Synchronized fun clear() = frames.clear()
    @Synchronized fun size() = frames.size
}

/** Shared between the call screen (owns the camera) and the call service (asks the questions). */
object LiveShare {
    /** True while the back camera is being shared. The activity starts/stops the camera from this. */
    val on = MutableStateFlow(false)
    val ring = FrameRing()
    /** Small (~640 px) upright frame for the HUD detection scans (STEP 5), refreshed every ~1.5 s while sharing. */
    class ScanFrame(val jpeg: ByteArray, val w: Int, val h: Int)
    @Volatile var scan: ScanFrame? = null
    /** Size of the upright frames sent to the relay (boxes come back normalised to these). */
    @Volatile var frameW = 3
    @Volatile var frameH = 4
    @Volatile var session = ""
    private var n = 0
    /** When the share was suspended because the call screen went to the background (0 = not suspended). */
    @Volatile var suspendedAt = 0L
    fun start() { suspendedAt = 0L; ring.clear(); session = java.lang.Long.toString(System.currentTimeMillis(), 36); n = 0; on.value = true }
    /** STEP 14b (M1): why the share ended (stop_tap | voice | camera_failed | background); the relay logs it. "" = other. */
    @Volatile var endReason = ""
    fun stop(reason: String = "") { suspendedAt = 0L; if (reason.isNotEmpty() && on.value) endReason = reason; on.value = false; ring.clear(); scan = null }
    /** The call screen left the foreground: the camera must stop, but returning within [ShareFlow.RESUME_MS] resumes the share. */
    fun suspend(nowMs: Long) { val was = on.value; stop("background"); if (was) suspendedAt = nowMs }
    @Synchronized fun nextId(): String { n++; return "$session.$n" }
}
