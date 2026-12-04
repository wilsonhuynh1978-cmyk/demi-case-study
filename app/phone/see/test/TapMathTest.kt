// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
// Read-along test of TapMath.kt.
package com.example.demi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Read-along test of TapMath.kt (the three TapMath tests of the app's screen test). */
class TapMathTest {
    @Test fun tapRoundTripPortraitAndLandscape() {
        val cases = listOf(intArrayOf(768, 1024, 1080, 1500), intArrayOf(768, 1024, 1500, 1000), intArrayOf(1024, 768, 1080, 1500),
            intArrayOf(1024, 768, 1500, 1000), intArrayOf(1024, 768, 2160, 1500))
        val box = FloatArray(4)
        for (c in cases) for (i in 0..10) for (j in 0..10) {
            val nx = i / 10f; val ny = j / 10f
            HudMath.toView(nx, ny, nx, ny, c[0], c[1], c[2].toFloat(), c[3].toFloat(), box)
            val t = TapMath.toFrame(box[0], box[1], c[2].toFloat(), c[3].toFloat(), c[0], c[1])!!
            assertTrue("nx ${t.nx} vs ${nx * 1000}", abs(t.nx - nx * 1000) <= 1)
            assertTrue("ny ${t.ny} vs ${ny * 1000}", abs(t.ny - ny * 1000) <= 1)
            val back = FloatArray(2)
            TapMath.toView(t.nx, t.ny, c[2].toFloat(), c[3].toFloat(), c[0], c[1], back)
            assertTrue(abs(back[0] - box[0]) < c[2] / 1000f + 1f && abs(back[1] - box[1]) < c[3] / 1000f + 1f)
        }
    }

    @Test fun marginTapsClampAndBadSizesGiveNull() {
        val t = TapMath.toFrame(-50f, 5000f, 1000f, 1000f, 768, 1024)!!
        assertEquals(0, t.nx); assertEquals(1000, t.ny)
        val c = TapMath.toFrame(500f, 500f, 1000f, 1000f, 768, 1024)!!       // centre is the frame centre
        assertEquals(500, c.nx); assertEquals(500, c.ny)
        // 4:3 frame in a tall view: the sides are cropped, so a tap at the left edge is inside the frame, not 0
        val e = TapMath.toFrame(0f, 750f, 1080f, 1500f, 1024, 768)!!
        assertTrue(e.nx in 1..400)
        assertNull(TapMath.toFrame(1f, 1f, 0f, 10f, 3, 4)); assertNull(TapMath.toFrame(1f, 1f, 10f, 10f, 0, 4))
    }

    @Test fun ringFadesAfterSixSeconds() {
        assertEquals(255, TapMath.ringAlpha(0)); assertEquals(255, TapMath.ringAlpha(4500))
        assertTrue(TapMath.ringAlpha(5200) in 1..254); assertEquals(0, TapMath.ringAlpha(6000)); assertEquals(0, TapMath.ringAlpha(9000))
        assertTrue(TapMath.isTap(10f, 10f, 12f, 11f, 16f)); assertFalse(TapMath.isTap(10f, 10f, 80f, 10f, 16f))
    }
}
