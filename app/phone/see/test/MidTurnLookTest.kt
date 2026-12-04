// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
// Read-along test of MidTurn.kt.
package com.example.demi

import org.json.JSONObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MidTurnLookTest {
    private fun ev(type: String, action: String) = JSONObject().put("type", type).put("action", action).put("why", "tool")

    @Test fun actionLookStartsShareWhenOff() = assertTrue(MidTurn.lookAction(ev("action", "look"), false, true))
    @Test fun actionLookIgnoredWhenShareOn() = assertFalse(MidTurn.lookAction(ev("action", "look"), true, true))
    @Test fun actionLookIgnoredOutsideCall() = assertFalse(MidTurn.lookAction(ev("action", "look"), false, false))
    @Test fun otherActionIgnored() = assertFalse(MidTurn.lookAction(ev("action", "stop_share"), false, true))
    @Test fun nonActionEventIgnored() = assertFalse(MidTurn.lookAction(ev("done", "look"), false, true))
}
