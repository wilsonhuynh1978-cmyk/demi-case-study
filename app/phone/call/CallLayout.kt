// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
package com.example.demi

import kotlin.math.max
import kotlin.math.min

/**
 * Window-size logic for the call screen and the home screen, in dp (never pixels), so a folding phone works folded
 * (the narrow outer screen, about 400 x 900 dp), unfolded (the wide inner screen, nearly square, about 700 x 780 dp) and in landscape on either.
 * Pure functions, unit-tested.
 */
object CallLayout {
    /** Stage and controls side by side when there is room for a 300 dp side panel: landscape, or the near-square inner screen. */
    fun sideBySide(wDp: Int, hDp: Int): Boolean = wDp >= 560 && hDp <= wDp * 1.15

    /** Width of the captions + controls panel when side by side: 38 % of the window, 300..380 dp. */
    fun panelWidthDp(wDp: Int): Int = (wDp * 0.38f).toInt().coerceIn(300, 380)

    /** Corner tile (Demi while sharing, "You" otherwise): about a quarter of the stage width, 84..150 dp wide, 3:4-ish. */
    fun cornerTileDp(stageWDp: Int, stageHDp: Int): Pair<Int, Int> {
        val w = (stageWDp * 0.26f).toInt().coerceIn(84, 150)
        val h = (w * 1.28f).toInt()
        val cap = max(96, (stageHDp * 0.45f).toInt())          // never more than ~45 % of a short stage
        return if (h <= cap) w to h else (cap / 1.28f).toInt() to cap
    }

    /** Centred content column on wide screens: at most [maxDp], always at least [min] of the window. */
    fun contentWidthDp(wDp: Int, maxDp: Int = 640): Int = min(wDp, maxDp)

    /** Caption lines: fewer when the window is short (landscape phone). */
    fun captionLines(hDp: Int): Int = if (hDp < 420) 2 else 3
}
