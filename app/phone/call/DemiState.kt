// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
package com.example.demi

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class Mood(val label: String) {
    OFF("Ears off"),
    LISTENING("Ready"),
    HEARING("I'm listening…"),
    THINKING("Thinking…"),
    SPEAKING("Speaking"),
    LOOKING("Show me…"),
    UNREACHABLE("Demi is at home and unreachable"),
}

data class Exchange(val at: Long, val you: String, val demi: String, val kind: String = "talk", val queued: Boolean = false)

data class UiState(
    val mood: Mood = Mood.OFF,
    val earsOn: Boolean = false,
    val reachable: Boolean? = null,
    val queued: Int = 0,
    val note: String = "",
    /** Live progress from the relay: calendar|email|web|memory|files|family|thinking (STEP 2 draws it). */
    val activity: String = "",
    val exchanges: List<Exchange> = emptyList(),
    /** Live captions for the call screen. */
    val youSaid: String = "",
    val demiSaid: String = "",
    val muted: Boolean = false,
    /** STEP 12: why the mic is closed when it closed on its own (loop guard, mute); "" = open or normal. */
    val micNote: String = "",
    /** STEP 14: the mic is streaming to the relay for the whole call (open mic) right now. The call screen always shows the mic state. */
    val micLive: Boolean = false,
    /** +1 on every status() call (even identical ones), so the call screen sees each relay progress beat. */
    val beats: Int = 0,
)

/** Process-wide state shared by the service, tile, widget and UI. */
object DemiState {
    private val _s = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _s.asStateFlow()

    fun update(f: (UiState) -> UiState) { _s.value = f(_s.value) }
    fun mood(m: Mood, note: String = "") = update {
        if (m == Mood.HEARING) it.copy(mood = m, note = note, activity = "", youSaid = "", demiSaid = "", micNote = "")
        else it.copy(mood = m, note = note, activity = "")
    }
    fun caption(you: String, demi: String) = update { it.copy(youSaid = you, demiSaid = demi) }
    fun appendDemi(text: String) = update { it.copy(demiSaid = if (it.demiSaid.isBlank()) text else it.demiSaid + " " + text) }
    fun status(activity: String, text: String) = update { it.copy(activity = keepActivity(it.activity, activity), note = text, beats = it.beats + 1) }
    fun addExchange(e: Exchange) = update { it.copy(exchanges = (listOf(e) + it.exchanges).take(8), youSaid = e.you, demiSaid = e.demi) }
}


/** A relay working tick says "thinking": keep the tool screen already showing instead of flipping back to CODE. */
fun keepActivity(prev: String, next: String): String =
    if (next == "thinking" && prev != "" && prev != "thinking") prev else next
