// SPDX-License-Identifier: MIT
// Real code from the Demi phone app, cleaned for this repo.
// Read-along test of ShareFlow.kt.
package com.example.demi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.nio.ByteBuffer

/** STEP 12 acceptance for the share path: fresh frames only, second frame only on a changed scene, one retry and a reported
 *  failure, a sharing turn always carries its id, the resume window, the phone-timing header and the query the relay reads. */
class ShareFlowTest {
    private fun frame(at: Long, sig: ByteArray? = null) = FramePick.Frame(at, 100.0, byteArrayOf(1, 2, 3), sig)
    private fun flat(v: Int) = ByteArray(ShareFlow.SIG_W * ShareFlow.SIG_H) { v.toByte() }

    @Test fun neverSendsAFrameOlderThanTwoSeconds() {
        assertNotNull(ShareFlow.fresh(frame(10_000), 11_999))
        assertNotNull(ShareFlow.fresh(frame(10_000), 12_000))
        assertNull(ShareFlow.fresh(frame(10_000), 12_001))
        assertNull(ShareFlow.fresh(null, 12_000))
        assertNull("a frame from the future is not trusted", ShareFlow.fresh(frame(20_000), 12_000))
    }

    @Test fun secondFrameOnlyWhenTheSceneChanged() {
        val early = frame(1000, flat(100))
        assertNull("same scene", ShareFlow.second(early, frame(2000, flat(104)), 2100))
        assertNotNull("different scene", ShareFlow.second(early, frame(2000, flat(200)), 2100))
        assertNull("same frame", ShareFlow.second(early, early, 1100))
        assertNull("changed but stale", ShareFlow.second(early, frame(1000, flat(200)).let { FramePick.Frame(100, 1.0, it.jpeg, flat(200)) }, 5000))
        assertNotNull("no early frame: any fresh one is sent", ShareFlow.second(null, frame(2000), 2100))
        assertNotNull("unknown signature counts as changed", ShareFlow.second(frame(1000), frame(2000, flat(1)), 2100))
    }

    @Test fun signatureSeesAMovedCamera() {
        val w = 64; val h = 48
        val a = ByteBuffer.wrap(ByteArray(w * h) { ((it % w) * 4).toByte() })            // a left-to-right ramp
        val b = ByteBuffer.wrap(ByteArray(w * h) { (255 - (it % w) * 4).toByte() })       // the mirrored scene
        val sa = ShareFlow.signature(a, w, h); val sb = ShareFlow.signature(b, w, h)
        assertEquals(ShareFlow.SIG_W * ShareFlow.SIG_H, sa.size)
        assertFalse(ShareFlow.changed(sa, ShareFlow.signature(ByteBuffer.wrap(a.array().copyOf()), w, h)))
        assertTrue(ShareFlow.changed(sa, sb))
        assertEquals("short buffer: safe", ShareFlow.SIG_W * ShareFlow.SIG_H, ShareFlow.signature(ByteBuffer.allocate(5), w, h).size)
    }

    @Test fun uploadRetriesOnceThenReportsFailure() {
        var calls = 0
        val ok = FrameUpload("s.1", frame(1)); var t = 0L
        assertEquals(UploadState.DONE, ok.run({ t += 50; t }) { _, _ -> calls++; if (calls == 1) throw IOException("blip") })
        assertEquals(2, calls); assertTrue(ok.ms >= 0)

        calls = 0
        val bad = FrameUpload("s.2", frame(1))
        assertEquals(UploadState.FAILED, bad.run({ 0L }) { _, _ -> calls++; throw IOException("down") })
        assertEquals("one retry, no more", 2, calls)
        assertFalse(bad.usable())
    }

    @Test fun authFailureIsNotRetried() {
        var calls = 0
        val u = FrameUpload("s.3", frame(1))
        assertEquals(UploadState.FAILED, u.run({ 0L }) { _, _ -> calls++; throw RelayAuthException() })
        assertEquals(1, calls)
    }

    @Test fun aFailedFirstUploadIsCoveredByASecondOne() {
        val first = FrameUpload("s.4", frame(1)); first.run({ 0L }) { _, _ -> throw IOException("x") }
        assertFalse(first.usable())
        val second = FrameUpload("s.4", frame(2)); first.second = second
        assertTrue("second still pending", first.usable())
        second.run({ 0L }) { _, _ -> }
        assertTrue(first.usable())
        val bothFail = FrameUpload("s.5", frame(1)); bothFail.run({ 0L }) { _, _ -> throw IOException("x") }
        bothFail.second = FrameUpload("s.5", frame(2)).also { it.run({ 0L }) { _, _ -> throw IOException("x") } }
        assertFalse(bothFail.usable())
    }

    @Test fun shareResumesWithin60SecondsOnly() {
        assertTrue(ShareFlow.resumable(1_000, 1_000 + 59_999))
        assertTrue(ShareFlow.resumable(1_000, 1_000 + 60_000))
        assertFalse(ShareFlow.resumable(1_000, 1_000 + 60_001))
        assertFalse("never suspended", ShareFlow.resumable(0, 5_000))
    }

    @Test fun liveShareSuspendRemembersOnlyAShareThatWasOn() {
        LiveShare.stop(); LiveShare.suspend(5_000)
        assertEquals(0L, LiveShare.suspendedAt)
        LiveShare.start(); LiveShare.suspend(7_000)
        assertFalse(LiveShare.on.value); assertEquals(7_000L, LiveShare.suspendedAt)
        LiveShare.start(); assertEquals(0L, LiveShare.suspendedAt)
        LiveShare.stop()
    }

    @Test fun everyShareIdIsDistinctAndCarriedByTheTurn() {
        LiveShare.start()
        val ids = (1..5).map { LiveShare.nextId() }.toSet()
        assertEquals(5, ids.size)
        LiveShare.stop()
        val t = ShareTurn("s.9", null, noFrame = true, frameAgeMs = null)
        assertEquals("s.9", t.id); assertTrue(t.noFrame)
    }

    @Test fun phoneTimingHeaderMatchesWhatTheRelayParses() {
        assertEquals("endpoint_ms=700,frame_age_ms=90,upload_ms=1200,first_audio_ms=2300,net=wifi", ShareFlow.phoneTiming(700, 90, 1200, 2300, "wifi"))
        assertEquals("net=cell", ShareFlow.phoneTiming(null, null, null, null, "cell"))
        assertEquals("endpoint_ms=0", ShareFlow.phoneTiming(-5, null, null, null, "weird"))
        assertEquals("", ShareFlow.phoneTiming(null, null, null, null, null))
    }
}
