// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
// Read-along test of CallLayout.kt.
package com.example.demi

import org.junit.Assert.*
import org.junit.Test

class CallLayoutTest {
    @Test fun outerScreenStacks() = assertFalse(CallLayout.sideBySide(411, 915))
    @Test fun innerScreenSideBySide() = assertTrue(CallLayout.sideBySide(700, 780))
    @Test fun phoneLandscapeSideBySide() = assertTrue(CallLayout.sideBySide(915, 411))
    @Test fun tallWideTabletStacks() = assertFalse(CallLayout.sideBySide(600, 1000))
    @Test fun panelWidthClamped() {
        assertEquals(300, CallLayout.panelWidthDp(560)); assertEquals(380, CallLayout.panelWidthDp(1200))
    }
    @Test fun cornerTileBounded() {
        val (w, h) = CallLayout.cornerTileDp(411, 500)
        assertTrue(w in 84..150); assertTrue(h <= 500 * 0.45f + 1)
        val (w2, h2) = CallLayout.cornerTileDp(900, 200)
        assertTrue(h2 <= 96 && w2 > 0)
    }
    @Test fun captionLinesShrinkWhenShort() { assertEquals(2, CallLayout.captionLines(360)); assertEquals(3, CallLayout.captionLines(900)) }
}
