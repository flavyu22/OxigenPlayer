// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SoftwareFallbackStateTest {
    @Test
    fun `an undecodable file cannot rebuild the player forever`() {
        val state = SoftwareFallbackState()
        state.onItemChanged("a")
        var rebuilds = 0
        // Every rebuild re-adds the same item, which Media3 reports as a transition.
        while (state.canAttemptRecovery() && rebuilds < 10) {
            state.recordAttempt()
            state.onPlayerCreated(softwareOnly = true)
            state.onItemChanged("a")
            rebuilds++
        }
        assertTrue(rebuilds == 1)
    }

    @Test
    fun `hardware re-prepares are bounded per item`() {
        val state = SoftwareFallbackState()
        state.onItemChanged("a")
        repeat(MAX_SOFTWARE_FALLBACK_ATTEMPTS) { state.recordAttempt() }
        assertFalse(state.canAttemptRecovery())
        assertFalse(state.onItemChanged("a"))
        assertFalse(state.canAttemptRecovery())
    }

    @Test
    fun `the next file returns to the hardware player with a fresh budget`() {
        val state = SoftwareFallbackState()
        state.onItemChanged("a")
        state.recordAttempt()
        state.onPlayerCreated(softwareOnly = true)
        assertTrue(state.onItemChanged("b"))
        // Until the hardware player is back, an error must not trigger another rebuild.
        assertFalse(state.canAttemptRecovery())
        state.onPlayerCreated(softwareOnly = false)
        assertFalse(state.onItemChanged("b"))
        assertTrue(state.canAttemptRecovery())
    }

    @Test
    fun `clearing the playlist does not request a rebuild`() {
        val state = SoftwareFallbackState()
        state.onItemChanged("a")
        state.onPlayerCreated(softwareOnly = true)
        assertFalse(state.onItemChanged(null))
    }
}
