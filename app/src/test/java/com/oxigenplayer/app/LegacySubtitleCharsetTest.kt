// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app

import java.nio.charset.Charset
import org.junit.Assert.assertEquals
import org.junit.Test

class LegacySubtitleCharsetTest {
    private fun roundTrip(charset: String, text: String) {
        assertEquals(text, SubtitleParser.decodeText(text.toByteArray(Charset.forName(charset))))
    }

    @Test
    fun westernFilesKeepTheirLetters() {
        roundTrip("windows-1252", "El niño mañana comerá piña. ¿Dónde está la señora? ¡Qué año!")
        roundTrip("windows-1252", "Très bien, où êtes-vous ? À la fenêtre.")
        roundTrip("windows-1252", "Não, as crianças estão à mesa. Põe aqui.")
        roundTrip("windows-1252", "Perché è così? Più là, città.")
        roundTrip("windows-1252", "Schöne Grüße, das Mädchen hört.")
        roundTrip("windows-1252", "Señor")
    }

    @Test
    fun centralEuropeanFilesKeepTheirLetters() {
        roundTrip("windows-1250", "Dziękuję, źle się czuję, żona, ładny.")
        roundTrip("ISO-8859-2", "Dziękuję, źle się czuję, żona, ąś.")
        roundTrip("windows-1250", "Příliš žluťoučký kůň úpěl ďábelské ódy.")
        roundTrip("windows-1250", "Árvíztűrő tükörfúrógép, őszinte.")
        roundTrip("windows-1250", "Šta će biti, čovječe? Mržnja.")
    }

    @Test
    fun romanianBecomesCommaBelow() {
        val bytes = "Aşa că în faţă să fie câţiva băieţi.".toByteArray(Charset.forName("windows-1250"))
        assertEquals("Așa că în față să fie câțiva băieți.", SubtitleParser.decodeText(bytes))
        roundTrip("windows-1250", "că să fie")
    }

    @Test
    fun cyrillicGreekAndTurkishAreRecognised() {
        roundTrip("windows-1251", "Привет, как дела? Всё хорошо.")
        roundTrip("windows-1253", "Καλημέρα, τι κάνεις;")
        roundTrip("windows-1254", "Şimdi ışığı kapatıp gideceğiz.")
        // Turkish in UTF-8 keeps its cedilla as well.
        roundTrip("UTF-8", "Şimdi ışığı kapatıp gideceğiz.")
    }

    @Test
    fun utf16WithoutByteOrderMarkIsStillRead() {
        roundTrip("UTF-16LE", "1\n00:00:01,000 --> 00:00:02,000\nSalut\n")
    }
}
