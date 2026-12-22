// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleRankingTest {
    private fun result(id: String, year: String, imdb: Boolean = false, name: String = "Dune") =
        SubtitleSearchResult(
            id = id, fileName = "$name.$id", language = "RO", downloadUrl = id,
            movieName = name, year = year, matchedByImdb = imdb,
        )

    @Test
    fun `the requested year comes before newer films`() {
        val ranked = rankSubtitleResults(
            "Dune 1984",
            listOf(result("new", "2021"), result("unknown", ""), result("old", "1984")),
        )
        assertEquals(listOf("old", "unknown", "new"), ranked.map { it.id })
    }

    @Test
    fun `without a year newer films stay first`() {
        val ranked = rankSubtitleResults("Dune", listOf(result("old", "1984"), result("new", "2021")))
        assertEquals(listOf("new", "old"), ranked.map { it.id })
    }

    @Test
    fun `an IMDb match survives a duplicate found by title`() {
        val ranked = rankSubtitleResults(
            "Dune 2021",
            listOf(result("x", "2021"), result("x", "2021", imdb = true)),
        )
        assertEquals(1, ranked.size)
        assertTrue(ranked.single().matchedByImdb)
    }

    @Test
    fun `an exact title and year ranks with IMDb matches`() {
        val ranked = rankSubtitleResults(
            "Dune 2021",
            listOf(result("z", "2021", imdb = true), result("a", "2021"), result("b", "2021", name = "Dune Part One")),
        )
        assertEquals(setOf("z", "a"), ranked.take(2).map { it.id }.toSet())
        assertEquals("b", ranked.last().id)
    }

    @Test
    fun `translation picks the target language before any other embedded track`() {
        assertEquals(listOf("ro", "en", "es"), automaticSubtitleLanguages(true, "auto", "ro").take(3))
        assertEquals(listOf("ro", "ja", "en"), automaticSubtitleLanguages(true, "ja", "ro").take(3))
        assertTrue(automaticSubtitleLanguages(false, "auto", "ro").isEmpty())
    }

    @Test
    fun `unrelated titles are dropped`() {
        assertTrue(rankSubtitleResults("Dune", listOf(result("a", "2021", name = "Alien"))).isEmpty())
    }

    @Test
    fun `years inside the title are not the release year`() {
        assertEquals("2019", releaseYearInQuery("1917 2019"))
        assertEquals("2017", releaseYearInQuery("Blade Runner 2049 2017"))
        assertNull(releaseYearInQuery("2012"))
        assertNull(releaseYearInQuery("Dune"))
    }

    @Test
    fun `OpenSubtitles parameters are sent in alphabetical order`() {
        assertEquals(
            "https://x/subtitles?languages=ro,en&query=sintel+2010",
            openSubtitlesSearchUrl("https://x", mapOf("query" to "sintel+2010", "languages" to "ro,en")),
        )
    }

    @Test
    fun `a release group in front of the title can be dropped`() {
        assertEquals("sintel 2010", queryWithoutReleaseGroup("classicalhd-sintel 2010"))
        assertNull(queryWithoutReleaseGroup("Sintel 2010"))
        assertNull(queryWithoutReleaseGroup("Alien - Covenant"))
    }
}
