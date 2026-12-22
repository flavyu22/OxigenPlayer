// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app

import java.nio.charset.Charset

/**
 * Picks the code page of a subtitle file that is neither UTF-8 nor UTF-16.
 *
 * The same bytes are valid text in several code pages (0xF1 is Spanish "ñ" or Polish "ń"), so each
 * page is judged by how well the result fits the alphabet of one real language that uses it.
 */
internal object LegacySubtitleCharset {
    private class Alphabet(val charsets: List<String>, letters: String, val latin: Boolean = true) {
        val letters: Set<Char> = (letters + letters.uppercase()).toSet()
    }

    private val WESTERN = listOf("windows-1252")
    private val CENTRAL = listOf("windows-1250", "ISO-8859-2")

    /** The order decides between equally good fits. */
    private val ALPHABETS = listOf(
        Alphabet(CENTRAL, "ăâîşţ"), // Romanian
        Alphabet(WESTERN, "áéíóúüñ¿¡ºª"), // Spanish
        Alphabet(WESTERN, "àâæçéèêëîïôœùûüÿ"), // French
        Alphabet(WESTERN, "àáâãçéêíóôõúüºª"), // Portuguese
        Alphabet(WESTERN, "àèéìíîòóùú"), // Italian
        Alphabet(WESTERN, "äöüß"), // German
        Alphabet(WESTERN, "åäöøæéü"), // Nordic
        Alphabet(WESTERN, "àáéèëïíóöúüçñò·"), // Dutch, Catalan
        Alphabet(CENTRAL, "ąćęłńóśźż"), // Polish
        Alphabet(CENTRAL, "áéíóöőúüű"), // Hungarian
        Alphabet(CENTRAL, "áčďéěíňóřšťúůýžäôľĺŕ"), // Czech, Slovak
        Alphabet(CENTRAL, "čćžšđ"), // Croatian, Serbian, Slovenian
        Alphabet(listOf("windows-1254"), "çğıöşüâîûİ"), // Turkish
        Alphabet(listOf("windows-1251"), ('а'..'я').joinToString("") + "ёіїєґ", latin = false),
        Alphabet(listOf("windows-1253"), ('α'..'ω').joinToString("") + "άέήίόύώϊϋΐΰ", latin = false),
    )

    /** Punctuation and symbols that say nothing about the language. */
    private const val NEUTRAL = "\u00A0\u00AD«»‹›„“”‘’‚…–—•·°©®™€£§×♪№"

    private const val CASE_SAMPLE_BYTES = 64 * 1024

    fun decode(bytes: ByteArray): String? {
        val counts = IntArray(256)
        val besideAscii = IntArray(256)
        for (i in bytes.indices) {
            val value = bytes[i].toInt() and 0xFF
            if (value < 0x80) continue
            counts[value]++
            if (isAsciiLetter(bytes.getOrNull(i - 1)) || isAsciiLetter(bytes.getOrNull(i + 1))) {
                besideAscii[value]++
            }
        }

        var bestCharset: Charset? = null
        var bestScore = Long.MIN_VALUE
        for (alphabet in ALPHABETS) {
            for (name in alphabet.charsets) {
                val charset = runCatching { Charset.forName(name) }.getOrNull() ?: continue
                val score = score(alphabet, charset, counts, besideAscii) -
                    if (alphabet.latin) 0L else 4L * capitalsInsideWords(bytes, charset)
                if (score > bestScore) {
                    bestScore = score
                    bestCharset = charset
                }
            }
        }
        return bestCharset?.let { String(bytes, it) }
    }

    private fun score(alphabet: Alphabet, charset: Charset, counts: IntArray, besideAscii: IntArray): Long {
        var score = 0L
        for (value in 0x80..0xFF) {
            val count = counts[value]
            if (count == 0) continue
            val char = String(byteArrayOf(value.toByte()), charset).firstOrNull() ?: '\uFFFD'
            score += when {
                // A Cyrillic or Greek letter glued to a Latin one is a misread Latin word.
                char in alphabet.letters && !alphabet.latin -> count - 4L * besideAscii[value]
                char in alphabet.letters -> count.toLong()
                char == '\uFFFD' || char.code in 0x80..0x9F -> -5L * count
                char in NEUTRAL -> 0L
                else -> -2L * count
            }
        }
        return score
    }

    /** Greek read as Cyrillic (or the reverse) turns accented letters into capitals inside words. */
    private fun capitalsInsideWords(bytes: ByteArray, charset: Charset): Int =
        String(bytes, 0, minOf(bytes.size, CASE_SAMPLE_BYTES), charset)
            .zipWithNext()
            .count { (previous, next) -> previous.isLowerCase() && next.isUpperCase() }

    private fun isAsciiLetter(value: Byte?): Boolean =
        value != null && (value.toInt().toChar() in 'a'..'z' || value.toInt().toChar() in 'A'..'Z')
}
