// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app

import java.util.Locale

/**
 * Reads the Titrari.ro result page. Every result starts with its title in `<h1>` and holds one
 * `get.php?id=` link before the next title; table classes are ignored because the site changes them.
 */
internal object TitrariSearchParser {
    private val TITLE = Regex("""<h1>\s*<a[^>]*>(.*?)</a>\s*</h1>""", OPTIONS)
    private val DOWNLOAD_ID = Regex("""get\.php\?id=(\d{1,12})""", RegexOption.IGNORE_CASE)
    private val LANGUAGE = Regex("""\[\s*([\p{L} ]{2,30}?)\s*]""")
    private val COMMENT = Regex("""<td class="?comment\b[^>]*>(.*?)</td>""", OPTIONS)
    private val TITLE_YEAR = Regex("""\s*\(((?:19|20)\d{2})[^)]*\)\s*$""")
    private val TAG = Regex("<[^>]*>")
    private val SPACES = Regex("""\s+""")
    private const val MAX_RELEASE_CHARS = 160

    fun parse(html: String, baseUrl: String): List<SubtitleSearchResult> {
        val titles = TITLE.findAll(html).toList()
        return titles.mapIndexedNotNull { index, titleMatch ->
            val blockEnd = titles.getOrNull(index + 1)?.range?.first ?: html.length
            val block = html.substring(titleMatch.range.last + 1, blockEnd)
            val id = DOWNLOAD_ID.find(block)?.groupValues?.get(1) ?: return@mapIndexedNotNull null
            val title = plainText(titleMatch.groupValues[1]).ifBlank { return@mapIndexedNotNull null }
            val year = TITLE_YEAR.find(title)?.groupValues?.get(1).orEmpty()
            val release = COMMENT.find(block)?.let { plainText(it.groupValues[1]) }.orEmpty()
            SubtitleSearchResult(
                id = id,
                fileName = release.take(MAX_RELEASE_CHARS).ifBlank { title },
                language = languageCode(LANGUAGE.find(block)?.groupValues?.get(1)),
                downloadUrl = "$baseUrl/get.php?id=$id",
                movieName = title.replace(TITLE_YEAR, "").ifBlank { title },
                year = year,
                source = "Titrari.ro",
            )
        }
    }

    private fun plainText(html: String): String =
        SubtitleParser.decodeSubtitleEntities(html.replace(TAG, " ")).replace(SPACES, " ").trim()

    private fun languageCode(name: String?): String = when (val value = name?.trim()?.uppercase(Locale.ROOT)) {
        null, "", "ROMANA", "ROMÂNĂ" -> "RO"
        "ENGLEZA", "ENGLEZĂ" -> "EN"
        else -> value
    }
}

private val OPTIONS = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
