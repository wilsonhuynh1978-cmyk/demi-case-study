// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
package com.example.demi

import java.util.concurrent.atomic.AtomicInteger

/** Call-audio counters sent to the relay in the "stats" message. Counts only. No android imports. */
object CallCounters {
    val ducks = AtomicInteger(0)
    val duckTimer = AtomicInteger(0)
    val under = AtomicInteger(0)

    fun reset() { ducks.set(0); duckTimer.set(0); under.set(0) }

    fun json(final: Boolean): String = CallProto.statsJson(ducks.get(), duckTimer.get(), under.get(), final)
}
