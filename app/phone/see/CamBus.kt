// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
package com.example.demi

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

/** 2.15 (B-P2): the one hand-off between the call screen (B-P4) and the call service. Memory only; nothing here is logged. */
object CamBus {
    data class Tap(val nx: Int, val ny: Int)                                   // 0..1000 of the upright sent frame
    val taps = MutableSharedFlow<Tap>(extraBufferCapacity = 1)                 // screen -> service
    data class Code(val kind: String, val value: String, val host: String?, val fmt: String, val atMs: Long)
    val codes = MutableSharedFlow<Code>(extraBufferCapacity = 4)               // screen -> service (stable codes only)
    @Volatile var lastCode: Code? = null                                       // copy source "code" (30 s)
    val caps = MutableStateFlow<Set<String>>(emptySet())                       // from hello_ack; empty when the socket is down
    val watching = MutableStateFlow(false)                                     // service -> screen
    val watchStop = MutableSharedFlow<Unit>(extraBufferCapacity = 1)           // screen X -> service -> relay
}
