// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DoubleBackExitGuardTest {
    private val guard = DoubleBackExitGuard(windowMs = 3_000L)

    @Test
    fun secondPressInsideTheWindowExits() {
        assertFalse(guard.onBackPressed(10_000L))
        assertTrue(guard.onBackPressed(13_000L))
    }

    @Test
    fun lateSecondPressStartsAgain() {
        assertFalse(guard.onBackPressed(10_000L))
        assertFalse(guard.onBackPressed(13_001L))
        assertTrue(guard.onBackPressed(13_500L))
    }

    @Test
    fun pressThatClosedADialogDoesNotCount() {
        assertFalse(guard.onBackPressed(10_000L))
        guard.reset()
        assertFalse(guard.onBackPressed(10_500L))
        assertTrue(guard.onBackPressed(11_000L))
    }

    @Test
    fun firstPressRightAfterBootDoesNotExit() {
        assertFalse(guard.onBackPressed(0L))
    }
}
