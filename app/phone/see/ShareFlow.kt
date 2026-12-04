// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
package com.example.demi

import java.nio.ByteBuffer

/**
 * STEP 12 share logic that needs no Android: frame freshness, "did the scene change", the share-resume window and the
 * X-Phone-Timing header. Unit-tested.
 */
object ShareFlow {
    /** A frame older than this is never sent: it shows where the camera WAS pointing, not where it is. */
    const val MAX_FRAME_AGE_MS = 2000L
    /** Leaving the call screen and coming back within this long resumes the share. */
    const val RESUME_MS = 60_000L
    /** STEP 14b (M3): after a share starts, wait this long for the first analysed frame before the mic is opened / the look question is let go. */
    const val FIRST_FRAME_WAIT_MS = 2500L
    /** Scene signature = 16 x 12 luma cells; mean absolute difference above this (0..255) means "the picture changed". */
    const val SIG_W = 16
    const val SIG_H = 12
    const val CHANGE_THRESHOLD = 14.0

    fun fresh(f: FramePick.Frame?, nowMs: Long): FramePick.Frame? = f?.takeIf { nowMs - it.atMs in 0..MAX_FRAME_AGE_MS }

    /** Cheap scene signature from the camera's Y plane (one tap per cell centre; no allocation beyond the 192 bytes). */
    fun signature(luma: ByteBuffer, w: Int, h: Int, stride: Int = w): ByteArray {
        val out = ByteArray(SIG_W * SIG_H)
        val lim = luma.limit()
        for (cy in 0 until SIG_H) for (cx in 0 until SIG_W) {
            val x = ((cx + 0.5) * w / SIG_W).toInt().coerceIn(0, w - 1)
            val y = ((cy + 0.5) * h / SIG_H).toInt().coerceIn(0, h - 1)
            val i = y * stride + x
            out[cy * SIG_W + cx] = if (i < lim) luma.get(i) else 0
        }
        return out
    }

    /** True when [b] looks like a different scene from [a]. Unknown signatures count as changed (send it: it is fresh). */
    fun changed(a: ByteArray?, b: ByteArray?): Boolean {
        if (a == null || b == null || a.size != b.size || a.isEmpty()) return true
        var sum = 0L
        for (i in a.indices) sum += Math.abs((a[i].toInt() and 0xff) - (b[i].toInt() and 0xff))
        return sum.toDouble() / a.size > CHANGE_THRESHOLD
    }

    /** At the end of the question: the second frame to upload, or null (not fresh / same scene / same frame). */
    fun second(early: FramePick.Frame?, candidate: FramePick.Frame?, nowMs: Long): FramePick.Frame? {
        val c = fresh(candidate, nowMs) ?: return null
        if (early == null) return c
        if (c.atMs == early.atMs) return null
        return if (changed(early.sig, c.sig)) c else null
    }

    /** True while a share that was suspended at [suspendedAtMs] (0 = none) may be resumed. */
    fun resumable(suspendedAtMs: Long, nowMs: Long): Boolean = suspendedAtMs > 0 && nowMs - suspendedAtMs in 0..RESUME_MS

    /** The X-Phone-Timing header value the relay parses. Unknown values are left out. */
    fun phoneTiming(endpointMs: Long?, frameAgeMs: Long?, uploadMs: Long?, firstAudioMs: Long?, net: String?): String {
        val p = ArrayList<String>()
        endpointMs?.let { p.add("endpoint_ms=${it.coerceAtLeast(0)}") }
        frameAgeMs?.let { p.add("frame_age_ms=${it.coerceAtLeast(0)}") }
        uploadMs?.let { p.add("upload_ms=${it.coerceAtLeast(0)}") }
        firstAudioMs?.let { p.add("first_audio_ms=${it.coerceAtLeast(0)}") }
        if (net == "wifi" || net == "cell" || net == "other") p.add("net=$net")
        return p.joinToString(",")
    }
}

/** What happened to a frame upload (one retry already used). */
enum class UploadState { PENDING, DONE, FAILED }

/** One upload of the frame(s) for a question. Thread-safe; the turn reads [state] when it is sent. */
class FrameUpload(val id: String, val frame: FramePick.Frame) {
    @Volatile var state = UploadState.PENDING; private set
    @Volatile var ms = -1L; private set
    @Volatile var second: FrameUpload? = null

    /** Runs [send] (blocking), retrying ONCE on an IOException. Returns the state. Auth errors are not retried. */
    fun run(clock: () -> Long, send: (String, ByteArray) -> Unit): UploadState {
        val t0 = clock()
        var attempt = 0
        while (true) {
            try { send(id, frame.jpeg); ms = clock() - t0; state = UploadState.DONE; return state }
            catch (e: RelayAuthException) { ms = clock() - t0; state = UploadState.FAILED; return state }
            catch (e: java.io.IOException) { if (++attempt >= 2) { ms = clock() - t0; state = UploadState.FAILED; return state } }
        }
    }

    /** What the turn should do: no frame is coming (FAILED, nothing else usable) -> say "camera not ready" at once. */
    fun usable(): Boolean = state != UploadState.FAILED || second?.state.let { it == UploadState.PENDING || it == UploadState.DONE }
}

/** What a sharing turn carries: its share id, the upload(s) behind it, and whether to tell the relay there is no frame. */
class ShareTurn(val id: String, val upload: FrameUpload?, val noFrame: Boolean, val frameAgeMs: Long?)
