// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerNavigationTest {
    @Test
    fun `arrows pan only a zoomed picture without visible controls`() {
        assertTrue(dpadPansZoomedVideo(1.5f, hasMedia = true, controlsVisible = false))
        assertFalse(dpadPansZoomedVideo(1.5f, hasMedia = true, controlsVisible = true))
        assertFalse(dpadPansZoomedVideo(1.5f, hasMedia = false, controlsVisible = false))
        assertFalse(dpadPansZoomedVideo(1f, hasMedia = true, controlsVisible = false))
    }

    @Test
    fun `all seven buttons fit a common portrait phone`() {
        val available = 360.dp - 24.dp
        assertTrue(compactTopBarSlotWidth(available) * 7 <= available)
        // Very narrow screens keep a usable target and scroll.
        assertEquals(44.dp, compactTopBarSlotWidth(200.dp))
    }
}
