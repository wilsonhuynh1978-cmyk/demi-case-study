// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
package com.example.demi

/**
 * Natural turn-taking (STEP 3): when Demi ended on a question (relay `expects_reply`), or "Keep listening after
 * every reply" is on, the mic re-opens for ONE short turn after she has finished speaking. Pure decisions, unit-tested.
 */
object Relisten {
    /** Wait after the Speaker has fully drained, so her own voice tail is gone before the mic opens. */
    const val SETTLE_MS = 300L
    /** Pause after the soft chime, so the chime itself is not picked up as speech. */
    const val CHIME_GAP_MS = 80L
    /** How long we wait for the owner to start talking. */
    const val WINDOW_MS = 8000

    /** At the end of a reply: should we arm a relisten for when playback goes idle? */
    fun shouldArm(action: String, expectsReply: Boolean, keepListening: Boolean, earsOn: Boolean, muted: Boolean): Boolean =
        (action == "talk" || action == "view") && earsOn && !muted && (expectsReply || keepListening)

    /** While sharing the camera the mic stays open (no wake word): a longer wait for the next question. */
    const val SHARE_WINDOW_MS = 30_000

    /** After the settle delay: is it still right to open the mic? (barge-in, new request, mute, ears off cancel it) */
    fun readyToOpen(armed: Boolean, speakerBusy: Boolean, earsOn: Boolean, muted: Boolean, mood: Mood): Boolean =
        armed && !speakerBusy && earsOn && !muted && mood == Mood.LISTENING

    /** STEP 9: the mic stays closed this long AFTER the AudioTrack has really finished (room echo / speaker ring-down). */
    const val TAIL_MS = 600L
    /** STEP 9: at most this many follow-up windows in a row may open with no real user speech. */
    const val MAX_EMPTY_RELISTENS = 3

    /** STEP 12: when the mic is closed on purpose or by the loop guard, the call screen must say so. null = mic is fine. */
    fun closedNote(muted: Boolean, capReached: Boolean): String? = when {
        muted -> "Mic is muted. Tap the mic to unmute."
        capReached -> "Mic is closed. Tap Demi to talk."
        else -> null
    }
}

/**
 * STEP 9 mic gate (pure, unit-tested; the service feeds it real events and a clock).
 * PLAYING (mic closed) -> playbackFinished -> TAIL (mic still closed, TAIL_MS) -> tick() says OPEN once the tail is over.
 * A follow-up window that hears nothing (or only echo/noise) counts as an empty relisten; after MAX_EMPTY_RELISTENS in a
 * row no more windows open until the owner really speaks (wake word or a real turn resets the count).
 */
class MicGate(private val tailMs: Long = Relisten.TAIL_MS, private val maxEmpty: Int = Relisten.MAX_EMPTY_RELISTENS) {
    enum class State { IDLE, PLAYING, TAIL, OPEN }
    // STEP 12: the ears thread, the speaker thread and coroutines all touch the gate: every access is @Synchronized on the gate.
    @Volatile var state = State.IDLE; private set
    @Volatile var emptyRelistens = 0; private set
    private var tailEndsAt = 0L

    /** Demi started playing audio (any chunk): the mic must be shut. */
    @Synchronized fun playbackStarted() { state = State.PLAYING; tailEndsAt = 0L }

    /** The AudioTrack head reached the last written frame (or playback was stopped). Starts the tail. */
    @Synchronized fun playbackFinished(nowMs: Long) { if (state == State.PLAYING) { state = State.TAIL; tailEndsAt = nowMs + tailMs } }

    /** True while the microphone must not deliver audio to the recogniser. */
    @Synchronized fun micClosed(): Boolean = state == State.PLAYING || state == State.TAIL

    /** Returns true exactly once, when the tail is over and a follow-up window is wanted and under the cap. */
    @Synchronized fun tick(nowMs: Long, wantsRelisten: Boolean): Boolean {
        if (state != State.TAIL || nowMs < tailEndsAt) return false
        if (wantsRelisten && emptyRelistens < maxEmpty) { state = State.OPEN; return true }
        state = State.IDLE
        return false
    }

    /** Milliseconds until the tail ends (0 if not in a tail). */
    @Synchronized fun tailRemainingMs(nowMs: Long): Long = if (state == State.TAIL) (tailEndsAt - nowMs).coerceAtLeast(0) else 0

    /** A follow-up window closed with nothing real (silence, noise, echo, other speaker). */
    /** [cameraOn]: while the camera is shared, a silent window is normal (he is looking at something): it does not count toward the cap. */
    @Synchronized fun windowEmpty(cameraOn: Boolean = false) { if (state == State.OPEN) state = State.IDLE; if (!cameraOn) emptyRelistens++ }

    /** Real user speech (a real turn, or a wake word): the loop count starts over. */
    @Synchronized fun realSpeech() { emptyRelistens = 0; if (state == State.OPEN) state = State.IDLE }

    @Synchronized fun capReached(): Boolean = emptyRelistens >= maxEmpty
}

/** STEP 9 client-side echo check, same idea as the relay's (ratio > 0.6 against what Demi said in the last 10 s). */
object EchoCheck {
    const val RATIO = 0.6
    const val WINDOW_MS = 10_000L

    fun norm(s: String): String = s.lowercase().replace(Regex("[^a-z0-9 ]+"), " ").trim().replace(Regex("\\s+"), " ")

    /** 2*LCS/(len a + len b) on normalised text: 1.0 identical, 0.0 nothing shared. */
    fun similarity(a: String, b: String): Double {
        val x = norm(a); val y = norm(b)
        if (x.isEmpty() || y.isEmpty()) return 0.0
        var prev = IntArray(y.length + 1)
        for (i in 1..x.length) {
            val cur = IntArray(y.length + 1)
            for (j in 1..y.length) cur[j] = if (x[i - 1] == y[j - 1]) prev[j - 1] + 1 else maxOf(prev[j], cur[j - 1])
            prev = cur
        }
        return 2.0 * prev[y.length] / (x.length + y.length)
    }

    /** [said] = (spoken at ms, text). True when [heard] is Demi hearing herself. */
    fun isEcho(heard: String, said: List<Pair<Long, String>>, nowMs: Long): Boolean {
        val h = norm(heard)
        if (h.isEmpty()) return false
        val words = h.split(" ")
        return said.any { (at, text) ->
            nowMs - at <= WINDOW_MS && (similarity(h, text) > RATIO || (words.size >= 4 && norm(text).contains(h)))
        }
    }
}
