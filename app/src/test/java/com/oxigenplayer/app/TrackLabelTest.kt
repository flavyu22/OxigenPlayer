// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app

import com.oxigenplayer.app.ui.trackLabel
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackLabelTest {
    private fun label(name: String?, language: String?) = trackLabel(name, language, "en", "Track 2")

    @Test
    fun `the language stays visible next to a generic name`() {
        assertEquals("Italian \u2014 full", label("full", "it"))
        assertEquals("German \u2014 forced", label(" forced ", "de"))
    }

    @Test
    fun `a name that already says the language is kept as it is`() {
        assertEquals("English SDH", label("English SDH", "en"))
        assertEquals("Italiano (full)", label("Italiano (full)", "it"))
    }

    @Test
    fun `missing data falls back to the name and then to the number`() {
        assertEquals("Italian", label(null, "it"))
        assertEquals("full", label("full", "und"))
        assertEquals("Track 2", label(" ", null))
    }
}
