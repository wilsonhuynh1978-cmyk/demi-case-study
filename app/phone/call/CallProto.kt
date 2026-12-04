// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
package com.example.demi

import org.json.JSONObject

/**
 * STEP 13: the pure wire format of the call socket (the relay, PROTO 1). No Android, unit-tested.
 *   phone -> relay  binary 0x01 + u32 seq (big endian) + PCM16 mono 16 kHz   (20 ms = 640 bytes)
 *                   binary 0x02 + u8 idlen + frame id + JPEG
 *   relay -> phone  binary 0x01 + u16 gen + u16 seq + PCM16 mono 22050 Hz
 */
object CallProto {
    const val PROTO = 1
    const val UP_RATE = 16000
    const val FRAME_SAMPLES = 320                       // 20 ms
    const val OPEN_TIMEOUT_MS = 3000L                   // no hello_ack within this: use the HTTP path for the turn
    const val RETRY_AFTER_FAIL_MS = 8000L               // after a failed open, do not try again for this long
    const val PING_S = 15L

    /** http(s)://host:port -> ws(s)://host:port/call */
    fun wsUrl(base: String): String = base.trimEnd('/').let {
        (if (it.startsWith("https://")) "wss://" + it.removePrefix("https://") else if (it.startsWith("http://")) "ws://" + it.removePrefix("http://") else it) + "/call"
    }

    /** One 0x01 upstream audio message: [n] samples of [pcm] starting at [off]. */
    fun audioMsg(seq: Int, pcm: ShortArray, off: Int, n: Int): ByteArray {
        val b = ByteArray(5 + 2 * n)
        b[0] = 1
        b[1] = (seq ushr 24).toByte(); b[2] = (seq ushr 16).toByte(); b[3] = (seq ushr 8).toByte(); b[4] = seq.toByte()
        for (i in 0 until n) { val s = pcm[off + i].toInt(); b[5 + 2 * i] = s.toByte(); b[6 + 2 * i] = (s shr 8).toByte() }
        return b
    }

    fun frameMsg(id: String, jpeg: ByteArray): ByteArray {
        val idb = id.toByteArray(Charsets.US_ASCII)
        val b = ByteArray(2 + idb.size + jpeg.size)
        b[0] = 2; b[1] = idb.size.toByte()
        System.arraycopy(idb, 0, b, 2, idb.size); System.arraycopy(jpeg, 0, b, 2 + idb.size, jpeg.size)
        return b
    }

    /** A downstream audio message: gen, seq and where the PCM starts; null if it is not one. */
    class Play(val gen: Int, val seq: Int, val offset: Int = 5)
    fun parsePlay(b: ByteArray): Play? =
        if (b.size < 5 || b[0].toInt() != 1) null
        else Play(((b[1].toInt() and 0xff) shl 8) or (b[2].toInt() and 0xff), ((b[3].toInt() and 0xff) shl 8) or (b[4].toInt() and 0xff))

    /** [openMic] (STEP 14): the phone streams the mic for the whole call and sends no listen windows; the relay endpoints every turn. */
    fun hello(resume: String?, voice: String, boxes: Boolean, net: String, openMic: Boolean = false, barge: Boolean = true, app: String = "",
              caps: List<String> = emptyList()): String =
        JSONObject().put("type", "hello").put("proto", PROTO).put("voice", voice).put("boxes", boxes).put("net", net)
            .apply {
                if (app.isNotEmpty()) put("app", app); if (!resume.isNullOrEmpty()) put("resume", resume); if (openMic) { put("open_mic", true); put("barge", barge) }
                if (caps.isNotEmpty()) put("caps", org.json.JSONArray(caps))      // 2.15: an older relay ignores it
            }.toString()

    /** STEP 14b (M3): "the camera delivered its first frame" (the relay answers the look question it kept). */
    fun lookReady(share: String): String = JSONObject().put("type", "look_ready").put("share", share).toString()

    /** The listen message that opens (or, with [cont], updates) the mic window. Empty/unknown values are left out. */
    fun listen(relisten: Boolean, share: String?, boxes: Boolean?, noFrame: Boolean, timing: String, voice: String,
               cont: Boolean, net: String): String =
        JSONObject().put("type", "listen").put("relisten", relisten).put("voice", voice).put("net", net)
            .apply {
                if (share != null) { put("share", share); if (boxes != null) put("boxes", boxes); if (noFrame) put("noframe", true) }
                if (timing.isNotEmpty()) put("timing", timing)
                if (cont) put("cont", true)
            }.toString()

    /** Reconnect delay after the [n]th failure in a row (n from 1): 0.5, 1, 2, 4 ... capped at 8 s. */
    /** STEP 14: the speech-over-her-voice decisions, pure (unit-tested). */
    object OpenMic {
        /** Duck her volume at the first 150 ms of speech while she is talking. */
        fun shouldDuck(barge: Boolean, herVoicePlaying: Boolean, gen: Int = -1, spentGen: Int = -2, interrupt: String = CamProto.INTERRUPT_VOICE) =
            barge && herVoicePlaying && gen != spentGen && CamProto.duckAllowed(interrupt)      // 2.15 (B5): no dips in stop-only
        /** How far her volume drops while a possible barge-in is checked. */
        const val DUCK_VOLUME = 0.5f
        /** Not confirmed as a barge-in in this long: give her the volume back. */
        const val DUCK_RESTORE_MS = 650L
        /** The mic delivers no block for this long while it should be open: restart it. */
        const val MIC_STALL_MS = 3000L
        const val MIC_RESTART_GAP_MS = 5000L
        fun micStalled(open: Boolean, muted: Boolean, lastFrameAt: Long, now: Long) = open && !muted && lastFrameAt > 0 && now - lastFrameAt > MIC_STALL_MS
    }

    /** How long an utterance waits for the call socket before it falls back to the HTTP path. */
    fun socketWaitMs(net: String): Long = if (net == "cell") 3000L else 1500L
    /** Index of the last window flagged as speech (per-512-sample VAD flags of a replayed backlog), or -1 if none. */
    fun lastSpeechWindow(flags: List<Boolean>): Int = flags.lastIndexOf(true)
    /** Index of the first backlog block recorded during the socket hold. The drained backlog ends with the current frame,
     *  which is not replayed; blocks before this index are from before the start (the wake word, room sound). */
    fun firstHoldBlock(heldSize: Int, holdBlocks: Int): Int = (heldSize - 1 - holdBlocks).coerceIn(0, maxOf(0, heldSize - 1))
    fun holdForSocket(sinkMissing: Boolean, backlogOn: Boolean, now: Long, deadline: Long) = sinkMissing && backlogOn && now < deadline

    /** The phone -> relay counters message (cumulative counts for the current call id). */
    fun statsJson(ducks: Int, duckTimer: Int, under: Int, final: Boolean): String =
        "{\"type\":\"stats\",\"ducks\":$ducks,\"duck_timer\":$duckTimer,\"under\":$under,\"final\":$final}"

    /** [last]/[now] are Network.networkHandle values; a first callback (last == null) is not a change. */
    fun networkChanged(last: Long?, now: Long) = last != null && last != now

    fun backoffMs(n: Int): Long = (500L shl (n - 1).coerceIn(0, 4)).coerceAtMost(8000L)

    /** True when this turn may use the socket: the setting is on AND the link is up. Otherwise the HTTP path runs. */
    fun useSocket(callMode: Boolean, linkOpen: Boolean): Boolean = callMode && linkOpen
}
