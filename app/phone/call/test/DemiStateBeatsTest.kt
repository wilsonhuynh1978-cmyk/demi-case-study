// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
// Read-along test of DemiState.kt.
package com.example.demi

import org.junit.Assert.*
import org.junit.Test

class DemiStateBeatsTest {
    @Test fun keepActivityTable() {
        assertEquals("calendar", keepActivity("calendar", "thinking"))
        assertEquals("thinking", keepActivity("", "thinking"))
        assertEquals("thinking", keepActivity("thinking", "thinking"))
        assertEquals("email", keepActivity("calendar", "email"))
        assertEquals("calendar", keepActivity("", "calendar"))
    }

    @Test fun identicalStatusTicksAreDistinctValues() {
        val before = DemiState.state.value.beats
        val first = DemiState.state.value
        DemiState.status("thinking", "Still working on it\u2026")
        val a = DemiState.state.value
        DemiState.status("thinking", "Still working on it\u2026")
        val b = DemiState.state.value
        assertEquals(before + 2, b.beats)
        assertNotEquals(a, b)          // StateFlow would drop equal values; beats keeps them distinct
        assertNotEquals(first, a)
    }

    @Test fun toolSurvivesWorkingTicksAndMoodClearsIt() {
        DemiState.mood(Mood.HEARING)
        DemiState.status("calendar", "Checking your calendar")
        DemiState.status("thinking", "Still working")
        assertEquals("calendar", DemiState.state.value.activity)
        DemiState.mood(Mood.THINKING)
        assertEquals("", DemiState.state.value.activity)
        DemiState.status("thinking", "x")
        assertEquals("thinking", DemiState.state.value.activity)
        DemiState.mood(Mood.LISTENING)
    }
}
