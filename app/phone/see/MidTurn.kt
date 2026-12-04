// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
package com.example.demi

import org.json.JSONObject

/** 2.14: the relay can ask the app to open the live camera share in the middle of a turn. */
object MidTurn {
    fun lookAction(ev: JSONObject, shareOn: Boolean, inCall: Boolean): Boolean =
        ev.optString("type") == "action" && ev.optString("action") == "look" && !shareOn && inCall
}
