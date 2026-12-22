// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app

import android.content.Context
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidKeystoreSecretStoreInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val raw = context.getSharedPreferences("oxigen_secure_v2", Context.MODE_PRIVATE)
    private val store = requireNotNull(AndroidKeystoreSecretStore.create(context))
    private val name = "instrumented_test_secret"

    @After
    fun cleanUp() = store.remove(name)

    @Test
    fun valueRoundTrips() {
        assertTrue(store.putString(name, "value"))
        assertEquals("value", store.getString(name))
        assertFalse(store.isStoredButUnreadable(name))
    }

    @Test
    fun failedReadKeepsTheStoredValue() {
        assertTrue(store.putString(name, "value"))
        val good = raw.getString(name, null)
        raw.edit(commit = true) { putString(name, "AQwAAAAAAAAAAAAAAAAAAAAAAAAAAAAA") }

        assertNull(store.getString(name))
        assertTrue(raw.contains(name))
        assertTrue(store.isStoredButUnreadable(name))

        raw.edit(commit = true) { putString(name, good) }
        assertEquals("value", store.getString(name))
    }
}
