// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app

import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitleCueCleaningTest {
    @Test
    fun positionTagsInSrtAreNotShown() {
        val srt = "1\n00:00:01,000 --> 00:00:02,000\n{\\an8}<i>Salut</i>\n\n" +
            "2\n00:00:03,000 --> 00:00:04,000\n{ascuns} rămâne\n"
        assertEquals(
            listOf("Salut", "{ascuns} rămâne"),
            SubtitleParser.parseContent(srt, "a.srt").entries.map { it.text },
        )
    }

    @Test
    fun assDrawingsAreNotShownAsText() {
        val ass = "[Script Info]\n[Events]\n" +
            "Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n" +
            "Dialogue: 0,0:00:01.00,0:00:02.00,D,,0,0,0,,{\\an7\\p1}m 0 0 l 100 0 100 50{\\p0}\n" +
            "Dialogue: 0,0:00:01.00,0:00:02.00,D,,0,0,0,,{\\pos(10,20)}Bună, lume\n"
        assertEquals(listOf("Bună, lume"), SubtitleParser.parseContent(ass, "a.ass").entries.map { it.text })
    }

    @Test
    fun languageSampleUsesSeveralLinesAndIsBounded() {
        val cues = List(200) { SubtitleEntry(it, it * 1_000L, it * 1_000L + 500L, "Hola\namigo $it") }
        val sample = subtitleLanguageSample(cues)
        assertEquals(1_500, sample.length)
        assertEquals("Hola amigo 0", sample.lineSequence().first())
    }
}
