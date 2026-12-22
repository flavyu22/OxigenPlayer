// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app

import com.oxigenplayer.app.TranslationSource.MLKIT
import com.oxigenplayer.app.TranslationSource.MOZHI
import com.oxigenplayer.app.TranslationSource.MY_MEMORY
import com.oxigenplayer.app.TranslationSource.OLLAMA
import org.junit.Assert.assertEquals
import org.junit.Test

class AutomaticProviderPolicyTest {
    private var now = 0L
    private val policy = AutomaticProviderPolicy { now }
    private val local = setOf(MLKIT, OLLAMA)
    private val all = listOf(MLKIT, OLLAMA, MOZHI, MY_MEMORY)
    private fun order() = policy.order(all) { it in local }

    @Test
    fun `a cloud success never moves ahead of local engines`() {
        policy.onFailure(MLKIT, isLocal = true)
        policy.onSuccess(MY_MEMORY, isLocal = false)
        assertEquals(listOf(MLKIT, OLLAMA, MY_MEMORY, MOZHI), order())
    }

    @Test
    fun `a failing local engine is skipped and retried later`() {
        repeat(AutomaticProviderPolicy.MAX_LOCAL_ERRORS) { policy.onFailure(OLLAMA, isLocal = true) }
        assertEquals(listOf(MLKIT, MOZHI, MY_MEMORY), order())
        now += AutomaticProviderPolicy.LOCAL_RETRY_INTERVAL_MS
        assertEquals(all, order())
    }

    @Test
    fun `success clears earlier local errors`() {
        repeat(AutomaticProviderPolicy.MAX_LOCAL_ERRORS - 1) { policy.onFailure(MLKIT, isLocal = true) }
        policy.onSuccess(MLKIT, isLocal = true)
        policy.onFailure(MLKIT, isLocal = true)
        assertEquals(all, order())
    }

    @Test
    fun `a failing cloud engine loses its preference`() {
        policy.onSuccess(MY_MEMORY, isLocal = false)
        policy.onFailure(MY_MEMORY, isLocal = false)
        assertEquals(all, order())
    }
}
