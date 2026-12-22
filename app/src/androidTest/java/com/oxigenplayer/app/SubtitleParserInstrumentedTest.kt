// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Android rejects patterns that the desktop JVM accepts, such as an unescaped closing brace. */
@RunWith(AndroidJUnit4::class)
class SubtitleParserInstrumentedTest {

    @Test
    fun assPatterns_compileOnAndroid() {
        val ass = """
            [Script Info]
            ScriptType: v4.00+

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:01.00,0:00:02.00,Default,,0,0,0,,{\i1}Bun{\i0} venit
        """.trimIndent()
        assertEquals(listOf("Bun venit"), SubtitleParser.parseContent(ass, "a.ass").entries.map { it.text })
    }

    @Test
    fun srtOverrides_compileOnAndroid() {
        val srt = "1\n00:00:01,000 --> 00:00:02,000\n{\\an8}Salut\n"
        assertEquals(listOf("Salut"), SubtitleParser.parseContent(srt, "a.srt").entries.map { it.text })
    }
}
