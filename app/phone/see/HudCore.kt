// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
package com.example.demi

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * STEP 5 HUD maths, pure Kotlin (no android.* so it is unit-tested on the JVM).
 * Boxes are normalised 0..1 as [left, top, right, bottom].
 */
object HudMath {
    /**
     * Turns a normalised box given in the camera buffer's own orientation into an upright normalised box.
     * [rotationDeg] is ImageInfo.rotationDegrees (clockwise degrees the buffer must be turned to look upright).
     * Our shared JPEGs are already rotated upright by the call screen, so the live path passes 0.
     */
    fun upright(l: Float, t: Float, r: Float, b: Float, rotationDeg: Int, out: FloatArray) {
        when (((rotationDeg % 360) + 360) % 360) {
            90 -> { out[0] = 1 - b; out[1] = l; out[2] = 1 - t; out[3] = r }
            180 -> { out[0] = 1 - r; out[1] = 1 - b; out[2] = 1 - l; out[3] = 1 - t }
            270 -> { out[0] = t; out[1] = 1 - r; out[2] = b; out[3] = 1 - l }
            else -> { out[0] = l; out[1] = t; out[2] = r; out[3] = b }
        }
    }

    /**
     * Upright normalised box -> pixel box inside a view that shows the frame with PreviewView FILL_CENTER
     * (uniform scale until the frame covers the view, centred, the overflow cropped). Result may extend past the view.
     */
    fun toView(l: Float, t: Float, r: Float, b: Float, frameW: Int, frameH: Int, viewW: Float, viewH: Float, out: FloatArray) {
        val s = max(viewW / frameW, viewH / frameH)
        val dw = frameW * s; val dh = frameH * s
        val ox = (viewW - dw) / 2f; val oy = (viewH - dh) / 2f
        out[0] = ox + l * dw; out[1] = oy + t * dh; out[2] = ox + r * dw; out[3] = oy + b * dh
    }

    /** Fraction of the box area that is visible inside the view (0..1). Boxes cropped away by FILL_CENTER are dropped. */
    fun visibleFraction(box: FloatArray, viewW: Float, viewH: Float): Float {
        val a = (box[2] - box[0]) * (box[3] - box[1])
        if (a <= 0f) return 0f
        val w = min(box[2], viewW) - max(box[0], 0f); val h = min(box[3], viewH) - max(box[1], 0f)
        return if (w <= 0f || h <= 0f) 0f else (w * h) / a
    }
}
