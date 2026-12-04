// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
package com.example.demi

import kotlin.math.max

/**
 * 2.15 B1: where a tap on the preview lands on the upright frame that was sent to the relay. Pure Kotlin (JVM-tested).
 * The preview shows the frame with FILL_CENTER, so this is the exact inverse of [HudMath.toView]:
 * s = max(vw/fw, vh/fh); nx = (x - (vw - fw*s)/2) / (fw*s); same for y. Result is clamped to 0..1000 (a tap on the
 * cropped margin lands on the nearest edge of the frame).
 */
object TapMath {
    const val RING_MS = 6000L
    const val RING_FADE_MS = 1500L

    fun toFrame(x: Float, y: Float, viewW: Float, viewH: Float, frameW: Int, frameH: Int): CamBus.Tap? {
        if (viewW <= 0f || viewH <= 0f || frameW <= 0 || frameH <= 0) return null
        val s = max(viewW / frameW, viewH / frameH)
        val dw = frameW * s; val dh = frameH * s
        val nx = (x - (viewW - dw) / 2f) / dw
        val ny = (y - (viewH - dh) / 2f) / dh
        return CamBus.Tap(to1000(nx), to1000(ny))
    }

    /** Frame point (0..1000) back to view pixels: the ring's centre. out[0]=x, out[1]=y. */
    fun toView(nx: Int, ny: Int, viewW: Float, viewH: Float, frameW: Int, frameH: Int, out: FloatArray) {
        val s = max(viewW / frameW, viewH / frameH)
        val dw = frameW * s; val dh = frameH * s
        out[0] = (viewW - dw) / 2f + nx / 1000f * dw
        out[1] = (viewH - dh) / 2f + ny / 1000f * dh
    }

    private fun to1000(v: Float): Int = Math.round(v.coerceIn(0f, 1f) * 1000f)

    /** Ring opacity 0..255 at [ageMs] since the tap: solid, then a fade over the last [RING_FADE_MS] of [RING_MS]. */
    fun ringAlpha(ageMs: Long): Int = when {
        ageMs < 0 -> 255
        ageMs >= RING_MS -> 0
        ageMs <= RING_MS - RING_FADE_MS -> 255
        else -> (255L * (RING_MS - ageMs) / RING_FADE_MS).toInt().coerceIn(0, 255)
    }

    /** A tap counts as a tap (not a drag) when it moved no more than [slopPx] between down and up. */
    fun isTap(downX: Float, downY: Float, upX: Float, upY: Float, slopPx: Float): Boolean {
        val dx = upX - downX; val dy = upY - downY
        return dx * dx + dy * dy <= slopPx * slopPx
    }
}
