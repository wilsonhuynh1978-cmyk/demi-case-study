// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
package com.example.demi

import kotlin.math.sqrt

/** What Demi's call tile is acting out. */
enum class Scene { OFFLINE, IDLE, LISTENING, THINKING, SPEAKING }

/** What is shown on her monitor while she works (mapped from the relay's `activity`). */
enum class Screen { NONE, CODE, CALENDAR, EMAIL, WEB, MEMORY, FILES, FAMILY, VISION }

/** Playback loudness shared from the Speaker thread to the call tile (0..1). */
object VoiceLevel {
    @Volatile var out = 0f
    /** True while Android TTS speaks: no PCM to measure, so the tile uses a simple envelope. */
    @Volatile var synthetic = false

    /** RMS of 16-bit little-endian PCM in [off, off+len), scaled so normal speech is about 0.5. */
    fun rms(data: ByteArray, off: Int, len: Int): Float {
        val end = minOf(data.size, off + len) - 1
        var i = off; var n = 0; var sum = 0.0
        while (i < end) {
            val s = ((data[i + 1].toInt() shl 8) or (data[i].toInt() and 0xff)).toShort().toInt()
            sum += s.toDouble() * s; n++; i += 2
        }
        if (n == 0) return 0f
        return (sqrt(sum / n) / 32768.0 * 5.0).toFloat().coerceIn(0f, 1f)
    }
}

/** Shared call-session clock (the call screen is only a view onto the call service state). */
object CallSession {
    @Volatile var startMs = 0L
    /** The main screen is on screen: the wake word may pop the call screen over it. */
    @Volatile var mainVisible = false
    @Volatile var callVisible = false
}

/** Pure mapping from service state to the call screen (unit-tested). */
object CallModel {
    fun scene(mood: Mood, reachable: Boolean?): Scene = when {
        mood == Mood.UNREACHABLE || (reachable == false && mood == Mood.LISTENING) -> Scene.OFFLINE
        mood == Mood.HEARING || mood == Mood.LOOKING -> Scene.LISTENING
        mood == Mood.THINKING -> Scene.THINKING
        mood == Mood.SPEAKING -> Scene.SPEAKING
        else -> Scene.IDLE
    }

    fun screen(scene: Scene, activity: String): Screen {
        if (scene != Scene.THINKING) return Screen.NONE
        return when (activity) {
            "calendar" -> Screen.CALENDAR
            "email" -> Screen.EMAIL
            "web" -> Screen.WEB
            "memory" -> Screen.MEMORY
            "files" -> Screen.FILES
            "family" -> Screen.FAMILY
            "vision" -> Screen.VISION
            else -> Screen.CODE
        }
    }

    fun defaultStatus(activity: String): String = when (activity) {
        "calendar" -> "Checking your calendar…"
        "email" -> "Reading your email…"
        "web" -> "Searching the web…"
        "memory" -> "Looking through my notes…"
        "files" -> "Looking through files…"
        "vision" -> "Looking\u2026"
        "family" -> "Checking in with the family…"
        else -> "Demi is typing…"
    }

    /** One line of text for the call: what is Demi doing right now. */
    fun statusLine(s: UiState): String {
        val sc = scene(s.mood, s.reachable)
        return when {
            s.muted -> "Your mic is muted"
            s.micNote.isNotBlank() && (sc == Scene.LISTENING || s.mood == Mood.LISTENING) -> s.micNote     // STEP 12: the mic closed itself: say so
            sc == Scene.OFFLINE -> "Demi is at home and unreachable"
            sc == Scene.THINKING -> s.note.ifBlank { defaultStatus(s.activity) }
            sc == Scene.SPEAKING -> "Demi is speaking"
            sc == Scene.LISTENING -> "Listening…"
            !s.earsOn -> "Connecting…"
            else -> "Tap Demi to talk"
        }
    }

    /** STEP 14: the mic state, always on the call screen: open (streaming for the whole call) / muted / closed on its own / wake word only. */
    fun micLine(s: UiState): String = when {
        !s.earsOn -> ""
        s.muted -> "Mic muted"
        s.micLive || s.mood == Mood.HEARING -> "Mic open"
        s.micNote.isNotBlank() -> "Mic closed"
        else -> "Mic: tap Demi to talk"
    }

    /** STEP 14b (M1): the app version, small, at the end of the link line of the call screen ("... · v2.12.1"). */
    fun withVersion(line: String, versionName: String): String = if (line.isEmpty()) "v$versionName" else "$line \u00B7 v$versionName"

    fun timer(ms: Long): String {
        val t = (ms.coerceAtLeast(0) / 1000)
        val h = t / 3600; val m = (t / 60) % 60; val s = t % 60
        return if (h > 0) "%d:%02d:%02d".format(java.util.Locale.ROOT, h, m, s) else "%02d:%02d".format(java.util.Locale.ROOT, m, s)
    }

    /** Keep the running call's clock if the ears are already on; otherwise a new call starts now. */
    fun sessionStart(prev: Long, earsOn: Boolean, now: Long): Long = if (prev > 0 && earsOn) prev else now
}
