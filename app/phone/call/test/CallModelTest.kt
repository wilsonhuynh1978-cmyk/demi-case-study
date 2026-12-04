// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
// Read-along test of CallModel.kt.
package com.example.demi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallModelTest {
    @Test fun sceneFromMood() {
        assertEquals(Scene.IDLE, CallModel.scene(Mood.LISTENING, true))
        assertEquals(Scene.IDLE, CallModel.scene(Mood.OFF, null))
        assertEquals(Scene.LISTENING, CallModel.scene(Mood.HEARING, true))
        assertEquals(Scene.LISTENING, CallModel.scene(Mood.LOOKING, true))
        assertEquals(Scene.THINKING, CallModel.scene(Mood.THINKING, true))
        assertEquals(Scene.SPEAKING, CallModel.scene(Mood.SPEAKING, true))
        assertEquals(Scene.OFFLINE, CallModel.scene(Mood.UNREACHABLE, false))
        assertEquals(Scene.OFFLINE, CallModel.scene(Mood.LISTENING, false))
        assertEquals(Scene.SPEAKING, CallModel.scene(Mood.SPEAKING, false))
    }

    @Test fun screenOnlyWhileThinking() {
        assertEquals(Screen.NONE, CallModel.screen(Scene.SPEAKING, "calendar"))
        assertEquals(Screen.NONE, CallModel.screen(Scene.IDLE, "web"))
        assertEquals(Screen.CALENDAR, CallModel.screen(Scene.THINKING, "calendar"))
        assertEquals(Screen.EMAIL, CallModel.screen(Scene.THINKING, "email"))
        assertEquals(Screen.VISION, CallModel.screen(Scene.THINKING, "vision"))
        assertEquals("Looking\u2026", CallModel.defaultStatus("vision"))
        assertEquals(Screen.WEB, CallModel.screen(Scene.THINKING, "web"))
        assertEquals(Screen.MEMORY, CallModel.screen(Scene.THINKING, "memory"))
        assertEquals(Screen.FILES, CallModel.screen(Scene.THINKING, "files"))
        assertEquals(Screen.FAMILY, CallModel.screen(Scene.THINKING, "family"))
        assertEquals(Screen.CODE, CallModel.screen(Scene.THINKING, "thinking"))
        assertEquals(Screen.CODE, CallModel.screen(Scene.THINKING, ""))
    }

    @Test fun statusLines() {
        val think = UiState(mood = Mood.THINKING, earsOn = true)
        assertEquals("Demi is typing\u2026", CallModel.statusLine(think))
        assertEquals("Checking your calendar\u2026", CallModel.statusLine(think.copy(activity = "calendar")))
        assertEquals("Custom text", CallModel.statusLine(think.copy(activity = "web", note = "Custom text")))
        assertEquals("Demi is speaking", CallModel.statusLine(think.copy(mood = Mood.SPEAKING)))
        assertEquals("Listening\u2026", CallModel.statusLine(think.copy(mood = Mood.HEARING)))
        assertEquals("Your mic is muted", CallModel.statusLine(think.copy(muted = true)))
        assertTrue(CallModel.statusLine(UiState(mood = Mood.UNREACHABLE)).contains("unreachable"))
        assertEquals("Tap Demi to talk", CallModel.statusLine(UiState(mood = Mood.LISTENING, earsOn = true)))
    }

    @Test fun timerFormat() {
        assertEquals("00:00", CallModel.timer(0)); assertEquals("00:00", CallModel.timer(-5))
        assertEquals("01:05", CallModel.timer(65_900)); assertEquals("1:01:01", CallModel.timer(3_661_000))
    }

    @Test fun sessionClock() {
        assertEquals(500L, CallModel.sessionStart(100, false, 500))   // ears off: a new call
        assertEquals(100L, CallModel.sessionStart(100, true, 500))    // still on: keep the clock
        assertEquals(500L, CallModel.sessionStart(0, true, 500))
    }

    @Test fun captionsFollowTheConversation() {
        DemiState.update { UiState() }
        DemiState.caption("what's on today", "")
        DemiState.appendDemi("Let me check."); DemiState.appendDemi("You have two things.")
        assertEquals("Let me check. You have two things.", DemiState.state.value.demiSaid)
        DemiState.mood(Mood.HEARING)
        assertEquals("", DemiState.state.value.youSaid); assertEquals("", DemiState.state.value.demiSaid)
    }

    @Test fun voiceLevel() {
        assertEquals(0f, VoiceLevel.rms(ByteArray(0), 0, 0), 0f)
        assertEquals(0f, VoiceLevel.rms(ByteArray(64), 0, 64), 0f)
        val loud = ByteArray(64) { if (it % 2 == 1) 0x40 else 0 }          // 0x4000 = half scale
        assertEquals(1f, VoiceLevel.rms(loud, 0, 64), 0f)                   // clamped
        val quiet = ByteArray(64) { if (it % 2 == 1) 0x04 else 0 }          // 0x0400
        val q = VoiceLevel.rms(quiet, 0, 64)
        assertTrue(q > 0.1f && q < 0.2f)
    }
}
