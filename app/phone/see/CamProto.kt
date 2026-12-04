// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
package com.example.demi

import org.json.JSONObject

/** 2.15 (B-P2): pure helpers for the camera additions to the call socket. No Android; unit-tested. */
object CamProto {
    /** What this app can do; sent in hello. The relay only acts on caps it knows. */
    val CAPS = listOf("tap", "watch", "code", "copy")
    const val INTERRUPT_VOICE = "voice"
    const val INTERRUPT_STOP_ONLY = "stop-only"
    /** A "source code" copy is only valid this long after the code was seen. */
    const val CODE_COPY_MAX_AGE_MS = 30_000L
    const val CODE_MAX_CHARS = 1000
    const val WATCH_EVERY_MIN_MS = 1500L; const val WATCH_EVERY_MAX_MS = 5000L; const val WATCH_EVERY_DEFAULT_MS = 2000L
    const val WATCH_MAX_S = 300; const val WATCH_MAX_S_DEFAULT = 300

    /** hello_ack caps: only strings, only the ones this app knows. Absent (old relay) = none. */
    fun ackCaps(ack: JSONObject): Set<String> {
        val a = ack.optJSONArray("caps") ?: return emptySet()
        val out = HashSet<String>()
        for (i in 0 until a.length()) { val s = a.optString(i, ""); if (s in CAPS) out.add(s) }
        return out
    }

    /** hello_ack interrupt: "stop-only" or "voice"; absent or anything else = voice (today's behaviour). */
    fun ackInterrupt(ack: JSONObject): String = if (ack.optString("interrupt", "") == INTERRUPT_STOP_ONLY) INTERRUPT_STOP_ONLY else INTERRUPT_VOICE

    /** B5: the app ducks her volume at speech onset only in "voice" mode. */
    fun duckAllowed(interrupt: String) = interrupt != INTERRUPT_STOP_ONLY

    fun clamp1000(v: Int) = v.coerceIn(0, 1000)

    fun tapMsg(share: String, x: Int, y: Int): String =
        JSONObject().put("type", "tap").put("share", share).put("x", clamp1000(x)).put("y", clamp1000(y)).toString()

    fun codeMsg(kind: String, value: String, fmt: String): String =
        JSONObject().put("type", "code").put("kind", if (kind == "link" || kind == "product") kind else "text")
            .put("value", value.take(CODE_MAX_CHARS)).put("fmt", fmt.take(32)).toString()

    fun watchStopMsg(): String = "{\"type\":\"watch_stop\"}"

    /** The `watch` event from the relay: null when it is not a start. every_ms is clamped 1500..5000, max_s 1..300. */
    class WatchPlan(val everyMs: Long, val maxS: Int)
    fun watchPlan(ev: JSONObject): WatchPlan? =
        if (!ev.optBoolean("on", false)) null
        else WatchPlan(ev.optLong("every_ms", WATCH_EVERY_DEFAULT_MS).coerceIn(WATCH_EVERY_MIN_MS, WATCH_EVERY_MAX_MS),
            ev.optInt("max_s", WATCH_MAX_S_DEFAULT).coerceIn(1, WATCH_MAX_S))

    /** Watch frame id: "<session>.w<n>" (the relay routes ".w" ids to the watcher). */
    fun watchFrameId(session: String, n: Int) = "$session.w$n"

    /** The text the `action copy` event puts on the clipboard, or null for nothing (unknown action/source, stale or no code, empty text). Byte for byte. */
    fun copyText(ev: JSONObject, lastCode: CamBus.Code?, nowMs: Long): String? {
        if (ev.optString("action") != "copy") return null
        return when (ev.optString("source")) {
            "text" -> if (ev.isNull("text")) null else ev.optString("text", "").takeIf { it.isNotEmpty() }
            "code" -> lastCode?.takeIf { nowMs - it.atMs in 0..CODE_COPY_MAX_AGE_MS }?.value?.takeIf { it.isNotEmpty() }
            else -> null
        }
    }
}
