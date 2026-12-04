// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
package com.example.demi

import kotlin.math.sqrt

/**
 * Live microphone loudness for the call screen (0..1, same scale as [VoiceLevel]: normal speech about 0.5).
 * Written on the mic thread (and by the mic code on UI), read on UI. Volatile only, no locks.
 */
object MicLevel {
    @Volatile var level = 0f
    /** System.currentTimeMillis() of the last publish; the UI treats anything older than 400 ms as 0. */
    @Volatile var atMs = 0L

    /** sqrt(mean(s^2)) / 32768 * 5, clamped to 0..1; 0 when n <= 0. */
    fun rms(buf: ShortArray, n: Int): Float {
        val m = minOf(n, buf.size)
        if (m <= 0) return 0f
        var sum = 0.0
        for (i in 0 until m) { val s = buf[i].toDouble(); sum += s * s }
        return (sqrt(sum / m) / 32768.0 * 5.0).toFloat().coerceIn(0f, 1f)
    }

    fun publish(buf: ShortArray, n: Int) { level = rms(buf, n); atMs = System.currentTimeMillis() }
    fun clear() { level = 0f }
}
