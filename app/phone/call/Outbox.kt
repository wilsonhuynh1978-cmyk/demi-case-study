// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
package com.example.demi

import java.io.File

/**
 * Durable offline queue: one file pair per request (payload + .meta). Pure Kotlin so it is unit-tested.
 * kind = "converse" (WAV) or "look" (JPEG/MP4). Items older than maxAgeMs or beyond maxItems are dropped.
 */
class Outbox(private val dir: File, private val maxItems: Int = 20, private val maxAgeMs: Long = 48L * 3600_000,
             private val clock: () -> Long = System::currentTimeMillis) {

    data class Item(val id: String, val kind: String, val createdAt: Long, val contentType: String,
                    val question: String, val mode: String, val payload: File)

    init { dir.mkdirs() }

    companion object {
        /** STEP 14: an utterance id: the file name in the outbox AND the relay's idempotency key (`uid`), so a replay is never answered twice. */
        fun newId(now: Long = System.currentTimeMillis()): String = "%013d-%04d".format(now, (0..9999).random())
    }

    fun add(kind: String, contentType: String, payload: ByteArray, question: String = "", mode: String = "describe",
            id0: String? = null): Item {
        val now = clock()
        val id = id0 ?: newId(now)
        val f = File(dir, "$id.bin")
        f.writeBytes(payload)
        File(dir, "$id.meta").writeText(listOf(kind, now.toString(), contentType, mode, question.replace("\n", " ")).joinToString("\n"))
        prune()
        return Item(id, kind, now, contentType, question, mode, f)
    }

    fun list(): List<Item> {
        prune()
        return dir.listFiles { f -> f.name.endsWith(".meta") }.orEmpty().sortedBy { it.name }.mapNotNull { m ->
            val l = m.readText().split("\n")
            val id = m.name.removeSuffix(".meta")
            val p = File(dir, "$id.bin")
            if (l.size < 4 || !p.exists()) null
            else Item(id, l[0], l[1].toLongOrNull() ?: 0, l[2], l.getOrElse(4) { "" }, l[3], p)
        }
    }

    fun remove(id: String) {
        File(dir, "$id.bin").delete(); File(dir, "$id.meta").delete()
    }

    fun size(): Int = list().size

    private fun prune() {
        val metas = dir.listFiles { f -> f.name.endsWith(".meta") }.orEmpty().sortedBy { it.name }
        val now = clock()
        metas.forEachIndexed { i, m ->
            val created = m.name.substringBefore('-').toLongOrNull() ?: 0
            if (now - created > maxAgeMs || i < metas.size - maxItems) remove(m.name.removeSuffix(".meta"))
        }
    }
}
