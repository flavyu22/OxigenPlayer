// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchHistoryTest {
    private val hour = 3_600_000L

    private fun entry(
        name: String,
        position: Long = 600_000L,
        watched: Long = 1_000L,
        duration: Long = hour,
    ) = WatchHistoryEntry("https://host.example/$name.mkv", name, "video/x-matroska", position, duration, watched)

    @Test
    fun newestTitleComesFirstAndIsNotDuplicated() {
        val list = listOf(entry("a", watched = 2), entry("b", watched = 1))
        val updated = recordWatchProgress(list, entry("b", position = 700_000L, watched = 3), ended = false)
        assertEquals(listOf("b", "a"), updated.map { it.title })
        assertEquals(700_000L, updated.first().positionMs)
    }

    @Test
    fun pausedPlayerDoesNotRefreshTheWatchTime() {
        val list = listOf(entry("a", watched = 2))
        assertSame(list, recordWatchProgress(list, entry("a", watched = 99), ended = false))
    }

    @Test
    fun finishedTitlesAreRemoved() {
        val list = listOf(entry("a"), entry("b"))
        assertEquals(listOf("b"), recordWatchProgress(list, entry("a"), ended = true).map { it.title })
        val credits = entry("a", position = (hour * 0.96).toLong())
        assertEquals(listOf("b"), recordWatchProgress(list, credits, ended = false).map { it.title })
    }

    @Test
    fun shortClipsAndBrieflyOpenedTitlesAreIgnored() {
        assertTrue(recordWatchProgress(emptyList(), entry("clip", 60_000L, duration = 90_000L), false).isEmpty())
        assertTrue(recordWatchProgress(emptyList(), entry("peek", 5_000L), false).isEmpty())
    }

    @Test
    fun rewindingAKnownTitleKeepsItListed() {
        val updated = recordWatchProgress(listOf(entry("a")), entry("a", position = 1_000L, watched = 5), false)
        assertEquals(1_000L, updated.single().positionMs)
    }

    @Test
    fun listIsBounded() {
        var list = emptyList<WatchHistoryEntry>()
        repeat(MAX_HISTORY_ENTRIES + 5) { list = recordWatchProgress(list, entry("t$it", watched = it.toLong()), false) }
        assertEquals(MAX_HISTORY_ENTRIES, list.size)
        assertEquals("t${MAX_HISTORY_ENTRIES + 4}", list.first().title)
    }

    @Test
    fun storageRoundTripKeepsSeparatorsAndDiacritics() {
        val list = listOf(
            WatchHistoryEntry("https://h.example/a|b?x=1&y=ă%20\n", "Țară | 100% + 1\nfilm", null, 1L, 2L, 3L),
            entry("b"),
        )
        assertEquals(list, decodeWatchHistory(encodeWatchHistory(list)))
    }

    @Test
    fun damagedLinesAreSkipped() {
        val good = encodeWatchHistory(listOf(entry("a")))
        assertEquals(listOf("a"), decodeWatchHistory("garbage\n1|x|y|z|||\n$good\n9|1|1|1|a|b|c").map { it.title })
        assertTrue(decodeWatchHistory(null).isEmpty())
    }

    @Test
    fun identifierDoesNotRevealTheAddress() {
        val id = entry("secret").id
        assertEquals(32, id.length)
        assertFalse(id.contains("secret"))
        assertNotEquals(id, entry("other").id)
    }

    private fun row(id: Long, entry: WatchHistoryEntry, browsable: Boolean = true, engaged: Long = entry.lastWatchedMs) =
        WatchNextRow(id, entry.id, browsable, engaged)

    @Test
    fun homeScreenPlanInsertsUpdatesAndDeletes() {
        val a = entry("a", watched = 10)
        val b = entry("b", watched = 9)
        val c = entry("c", watched = 8)
        val plan = planWatchNext(listOf(a, b, c), listOf(row(1, a), row(2, b, engaged = 5), row(3, entry("gone"))))
        assertEquals(listOf(3L), plan.deleteRowIds)
        assertEquals(listOf(2L to b), plan.updates)
        assertEquals(listOf(c), plan.inserts)
    }

    @Test
    fun cardRemovedByTheViewerReturnsOnlyAfterWatchingAgain() {
        val a = entry("a", watched = 10)
        assertEquals(WatchNextPlan(emptyList(), emptyList(), emptyList()), planWatchNext(listOf(a), listOf(row(1, a, browsable = false))))
        val again = planWatchNext(listOf(a), listOf(row(1, a, browsable = false, engaged = 5)))
        assertEquals(listOf(1L), again.deleteRowIds)
        assertEquals(listOf(a), again.inserts)
    }

    @Test
    fun homeScreenIsLimitedAndDuplicatesAreDropped() {
        val entries = List(8) { entry("t$it", watched = 100L - it) }
        assertEquals(MAX_WATCH_NEXT_CARDS, planWatchNext(entries, emptyList()).inserts.size)
        val duplicate = planWatchNext(entries.take(1), listOf(row(1, entries[0]), row(2, entries[0])))
        assertEquals(listOf(2L), duplicate.deleteRowIds)
    }
}
