// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TitrariSearchParserTest {
    private fun block(id: String, title: String, comment: String) =
        "<tr><td class=row1><h1><a style=color:black href=index.php?z5=1>$title</a></h1>" +
            "<td align=center>[ Romana ]<br></td><a href=\"/getcomments.php?id=$id\">0</a>" +
            "<td rowspan=5 class=row4><a href=get.php?id=$id><font color=red>Descarca</font></a></td>" +
            "<td class=\"row1, test\" colspan=5>Comentariu:<table><tr>" +
            "<td class=comment width=100%>$comment</td></tr></table></td></tr>"

    @Test
    fun readsTheCurrentPageLayout() {
        val html = block("135383", "Inception (2010)", "WEB-DL") +
            block("85728", "Tom &amp; Jerry (2021)", "  Toate variantele<br>BluRay ")
        val results = TitrariSearchParser.parse(html, "https://www.titrari.ro")

        assertEquals(listOf("135383", "85728"), results.map { it.id })
        assertEquals("Inception", results[0].movieName)
        assertEquals("2010", results[0].year)
        assertEquals("WEB-DL", results[0].fileName)
        assertEquals("RO", results[0].language)
        assertEquals("https://www.titrari.ro/get.php?id=135383", results[0].downloadUrl)
        assertEquals("Tom & Jerry", results[1].movieName)
        assertEquals("Toate variantele BluRay", results[1].fileName)
    }

    @Test
    fun resultsSurviveRankingForAQueryWithYear() {
        val results = TitrariSearchParser.parse(
            block("1", "Inception (2010)", "WEB-DL"),
            "https://www.titrari.ro",
        )
        assertEquals(1, rankSubtitleResults("Inception 2010", results).size)
    }

    @Test
    fun aPageWithoutResultsGivesNothing() {
        assertTrue(TitrariSearchParser.parse("<html><h1><a>Stiri</a></h1></html>", "https://x").isEmpty())
    }

    @Test
    fun rarArchivesAreRecognised() {
        assertTrue(SubtitlePayloadCodec.isRarArchive("Rar!\u001A\u0007\u0001\u0000".toByteArray()))
        assertFalse(SubtitlePayloadCodec.isRarArchive("PK\u0003\u0004abcdef".toByteArray()))
    }
}
