// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalPlaybackTest {
    private val uri = "http://127.0.0.1:8090/film"

    private fun read(vararg extras: Pair<String, Any?>) =
        ExternalPlaybackRequest.read(uri) { mapOf(*extras)[it] }

    private fun snapshot(
        phase: PlaybackPhase,
        position: Long = 0L,
        duration: Long = 100_000L,
        live: Boolean = false,
        media: String = uri,
    ) = PlaybackSnapshot(
        hasMedia = true, isPlaying = phase == PlaybackPhase.READY, playWhenReady = true, phase = phase,
        positionMs = position, durationMs = duration, bufferedPositionMs = position,
        isLive = live, isSeekable = !live, mediaUri = media,
    )

    private fun tracker(vararg extras: Pair<String, Any?>) =
        ExternalPlaybackTracker(read(*extras)).also { it.takeStartPosition(uri) }

    @Test
    fun extrasAcceptIntAndLongAndIgnoreEverythingElse() {
        assertEquals(5_000L, read("position" to 5_000).positionMs)
        assertEquals(5_000L, read("position" to 5_000L).positionMs)
        assertEquals(0L, read().positionMs)
        assertEquals(0L, read("position" to "5000").positionMs)
        assertEquals(0L, read("position" to -1).positionMs)
        assertFalse(read("from_start" to "true", "return_result" to 1).let { it.fromStart || it.returnResult })
        assertTrue(read("from_start" to true, "return_result" to true).let { it.fromStart && it.returnResult })
    }

    @Test
    fun fromStartWinsOverPositionAndPositionOverTheSavedOne() {
        assertEquals(0L, read("from_start" to true, "position" to 5_000).startPositionMs)
        assertEquals(5_000L, read("position" to 5_000).startPositionMs)
        assertNull(read().startPositionMs)
    }

    @Test
    fun theStartPositionIsUsedOnceAndOnlyForItsOwnVideo() {
        val tracker = ExternalPlaybackTracker(read("position" to 5_000))
        assertNull(tracker.takeStartPosition("http://other"))
        assertEquals(5_000L, tracker.takeStartPosition(uri))
        assertNull(tracker.takeStartPosition(uri))
    }

    @Test
    fun aStartPastTheEndIsReportedOnce() {
        val tracker = tracker("position" to 200_000)
        assertFalse(tracker.startsPastEnd(snapshot(PlaybackPhase.BUFFERING, duration = 0L)))
        assertTrue(tracker.startsPastEnd(snapshot(PlaybackPhase.ENDED)))
        assertFalse(tracker.startsPastEnd(snapshot(PlaybackPhase.ENDED)))
        assertFalse(tracker("position" to 5_000).startsPastEnd(snapshot(PlaybackPhase.READY)))
    }

    @Test
    fun leavingReportsPositionAndDuration() {
        val tracker = tracker()
        tracker.onSnapshot(snapshot(PlaybackPhase.READY, 40_000L))
        tracker.onSnapshot(snapshot(PlaybackPhase.IDLE, 0L, 0L))
        assertEquals(ExternalPlaybackResult("user", 40_000, 100_000), tracker.result())
    }

    @Test
    fun theEndHasNoPositionAndReplayingClearsIt() {
        val tracker = tracker()
        tracker.onSnapshot(snapshot(PlaybackPhase.READY, 99_000L))
        tracker.onSnapshot(snapshot(PlaybackPhase.ENDED, 100_000L))
        assertEquals(ExternalPlaybackResult("playback_completion", null, 100_000), tracker.result())
        tracker.onSnapshot(snapshot(PlaybackPhase.READY, 10_000L))
        assertEquals("user", tracker.result()?.endBy)
    }

    @Test
    fun aFailedStartHasNoResultAndALaterErrorKeepsTheLastGoodPosition() {
        val failed = tracker("position" to 5_000)
        failed.onSnapshot(snapshot(PlaybackPhase.BUFFERING, 5_000L))
        failed.onSnapshot(snapshot(PlaybackPhase.ERROR, 5_000L))
        assertNull(failed.result())

        val interrupted = tracker()
        interrupted.onSnapshot(snapshot(PlaybackPhase.READY, 40_000L))
        interrupted.onSnapshot(snapshot(PlaybackPhase.ERROR, 0L, 0L))
        assertEquals(ExternalPlaybackResult("user", 40_000, 100_000), interrupted.result())
    }

    @Test
    fun liveStreamsAndZeroSendNoPosition() {
        val live = tracker()
        live.onSnapshot(snapshot(PlaybackPhase.READY, 40_000L, live = true))
        assertEquals(ExternalPlaybackResult("user"), live.result())

        val atZero = tracker()
        atZero.onSnapshot(snapshot(PlaybackPhase.READY, 0L, 0L))
        assertEquals(ExternalPlaybackResult("user"), atZero.result())
    }

    @Test
    fun anotherVideoOpenedInThePlayerIsNotReported() {
        val tracker = tracker()
        tracker.onSnapshot(snapshot(PlaybackPhase.READY, 40_000L))
        tracker.onSnapshot(snapshot(PlaybackPhase.READY, 90_000L, media = "http://other"))
        tracker.onSnapshot(snapshot(PlaybackPhase.ENDED, 90_000L, media = "http://other"))
        assertEquals(ExternalPlaybackResult("user", 40_000, 100_000), tracker.result())
    }
}
