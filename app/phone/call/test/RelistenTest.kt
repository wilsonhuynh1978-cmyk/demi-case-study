// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
// Read-along test of Relisten.kt.
package com.example.demi

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RelistenTest {
    @Test fun armsOnlyForQuestionsByDefault() {
        assertTrue(Relisten.shouldArm("talk", expectsReply = true, keepListening = false, earsOn = true, muted = false))
        assertFalse(Relisten.shouldArm("talk", expectsReply = false, keepListening = false, earsOn = true, muted = false))
    }

    @Test fun keepListeningArmsAfterEveryReply() {
        assertTrue(Relisten.shouldArm("talk", expectsReply = false, keepListening = true, earsOn = true, muted = false))
    }

    @Test fun neverArmsWhenMutedEarsOffOrNotATalkTurn() {
        assertFalse(Relisten.shouldArm("talk", true, true, earsOn = true, muted = true))
        assertFalse(Relisten.shouldArm("talk", true, true, earsOn = false, muted = false))
        assertFalse(Relisten.shouldArm("stop", true, true, true, false))
        assertFalse(Relisten.shouldArm("look", true, true, true, false))
    }

    // ---- STEP 12
    @Test fun silentWindowsDoNotCountWhileTheCameraIsOn() {
        val g = MicGate(tailMs = 0, maxEmpty = 3)
        repeat(10) { g.windowEmpty(cameraOn = true) }
        assertEquals(0, g.emptyRelistens); assertFalse(g.capReached())
        repeat(3) { g.windowEmpty() }                         // camera off: the old cap of 3 still applies
        assertTrue(g.capReached())
    }

    @Test fun capStillClosesTheMicAndTheScreenSaysSo() {
        assertEquals("Mic is closed. Tap Demi to talk.", Relisten.closedNote(muted = false, capReached = true))
        assertTrue(Relisten.closedNote(muted = true, capReached = false)!!.contains("muted"))
        assertEquals(null, Relisten.closedNote(muted = false, capReached = false))
        val s = UiState(mood = Mood.LISTENING, earsOn = true, micNote = "Mic is closed. Tap Demi to talk.")
        assertTrue(CallModel.statusLine(s).startsWith("Mic is closed"))
        assertEquals("Listening\u2026", CallModel.statusLine(s.copy(mood = Mood.HEARING, micNote = "")))
    }

    @Test fun gateSurvivesHammeringFromThreeThreads() {
        val g = MicGate(tailMs = 0, maxEmpty = 1_000_000)
        val ts = (0 until 3).map { k ->
            Thread { repeat(20_000) { i ->
                when ((i + k) % 5) { 0 -> g.playbackStarted(); 1 -> g.playbackFinished(i.toLong()); 2 -> g.tick(i.toLong(), true)
                    3 -> g.windowEmpty(); else -> g.realSpeech() }
                g.micClosed(); g.capReached()
            } }
        }
        ts.forEach { it.start() }; ts.forEach { it.join(20_000) }
        assertTrue(ts.none { it.isAlive })
        assertTrue(g.emptyRelistens >= 0)
    }

    @Test fun opensOnlyWhenQuietAndListening() {
        assertTrue(Relisten.readyToOpen(true, speakerBusy = false, earsOn = true, muted = false, mood = Mood.LISTENING))
        assertFalse("not armed (barge-in cleared it)", Relisten.readyToOpen(false, false, true, false, Mood.LISTENING))
        assertFalse("still playing", Relisten.readyToOpen(true, true, true, false, Mood.LISTENING))
        assertFalse("muted meanwhile", Relisten.readyToOpen(true, false, true, true, Mood.LISTENING))
        assertFalse("ears off", Relisten.readyToOpen(true, false, false, false, Mood.LISTENING))
    }

    @Test fun doesNotOpenOverANewTurn() {
        for (m in listOf(Mood.HEARING, Mood.THINKING, Mood.SPEAKING, Mood.LOOKING, Mood.UNREACHABLE, Mood.OFF))
            assertFalse("$m", Relisten.readyToOpen(true, false, true, false, m))
    }

    @Test fun timingsMatchTheBrief() {
        assertEquals(600L, Relisten.TAIL_MS)
        assertEquals(3, Relisten.MAX_EMPTY_RELISTENS)
        assertEquals(8000, Relisten.WINDOW_MS)
    }

    // ---- STEP 9: mic gate (playback -> tail -> open; cap 3)
    @Test fun micStaysClosedDuringPlaybackAndTail() {
        val g = MicGate()
        assertFalse(g.micClosed())
        g.playbackStarted(); assertTrue(g.micClosed())
        assertFalse("playing: never opens", g.tick(10_000, true))
        g.playbackFinished(1_000)
        assertTrue("tail: still closed", g.micClosed())
        assertFalse(g.tick(1_599, true)); assertEquals(1L, g.tailRemainingMs(1_599))
        assertTrue("tail over: opens once", g.tick(1_600, true))
        assertFalse("and only once", g.tick(1_700, true))
        assertFalse(g.micClosed())
    }

    @Test fun newPlaybackDuringTailRestartsTheGate() {
        val g = MicGate()
        g.playbackStarted(); g.playbackFinished(0)
        g.playbackStarted()                                  // next streamed sentence
        assertTrue(g.micClosed()); assertFalse(g.tick(5_000, true))
        g.playbackFinished(5_000); assertTrue(g.tick(5_600, true))
    }

    @Test fun noRelistenWantedMeansNoWindow() {
        val g = MicGate(); g.playbackStarted(); g.playbackFinished(0)
        assertFalse(g.tick(700, false)); assertEquals(MicGate.State.IDLE, g.state)
    }

    @Test fun capsEmptyRelistensAtThreeInARow() {
        val g = MicGate(); var windows = 0
        var now = 0L
        repeat(10) {                                         // keep-listening forever, the mic only ever hears echo
            g.playbackStarted(); g.playbackFinished(now); now += Relisten.TAIL_MS
            if (g.tick(now, true)) { windows++; g.windowEmpty() }
            now += 1000
        }
        assertEquals(3, windows); assertTrue(g.capReached())
    }

    @Test fun realSpeechResetsTheCap() {
        val g = MicGate()
        repeat(3) { g.playbackStarted(); g.playbackFinished(0); assertTrue(g.tick(600, true)); g.windowEmpty() }
        assertTrue(g.capReached())
        g.realSpeech(); assertFalse(g.capReached())
        g.playbackStarted(); g.playbackFinished(0); assertTrue(g.tick(600, true))
    }

    // ---- STEP 9: echo similarity
    @Test fun echoOfWhatDemiSaidIsDetected() {
        val said = listOf(1_000L to "It's sunny tomorrow, about twenty four degrees, with a light breeze.")
        assertTrue(EchoCheck.isEcho("It's sunny tomorrow about 24 degrees with a light breeze", said, 5_000))
        assertTrue("a tail fragment", EchoCheck.isEcho("with a light breeze", said, 5_000))
        assertTrue(EchoCheck.similarity("hello there", "Hello there!") > 0.95)
    }

    @Test fun realFollowUpIsNotEcho() {
        val said = listOf(1_000L to "It's sunny tomorrow, about twenty four degrees.")
        assertFalse(EchoCheck.isEcho("and what about the weekend", said, 5_000))
        assertFalse(EchoCheck.isEcho("", said, 5_000))
    }

    @Test fun echoWindowIsTenSeconds() {
        val said = listOf(0L to "Dinner is almost ready.")
        assertTrue(EchoCheck.isEcho("dinner is almost ready", said, 9_900))
        assertFalse(EchoCheck.isEcho("dinner is almost ready", said, 10_100))
    }
}
