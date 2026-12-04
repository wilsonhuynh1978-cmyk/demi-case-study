// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
package com.example.demi

import java.io.IOException

/** Thrown when the relay refuses a request. */
class RelayAuthException : IOException("the relay refused the request")
