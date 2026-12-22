// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app

/** How long the second Back press may take. */
internal const val EXIT_CONFIRM_WINDOW_MS = 3_000L

/** Decides when two Back presses are close enough together to close the app. */
internal class DoubleBackExitGuard(private val windowMs: Long = EXIT_CONFIRM_WINDOW_MS) {
    private var firstPressMs: Long? = null

    /** Returns true when this press confirms the exit; otherwise it becomes the first press. */
    fun onBackPressed(nowMs: Long): Boolean {
        val first = firstPressMs
        if (first != null && nowMs - first in 0..windowMs) {
            firstPressMs = null
            return true
        }
        firstPressMs = nowMs
        return false
    }

    /** Back closed something else, such as a dialog, so it does not count towards the exit. */
    fun reset() {
        firstPressMs = null
    }
}
