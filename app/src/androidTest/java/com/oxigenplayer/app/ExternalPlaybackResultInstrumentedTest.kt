// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Opens the player the way another app does and reads its answer. Needs a readable video of about
 * 20 s: `-e video /sdcard/Movies/name.mp4`; without it the tests are skipped.
 */
@RunWith(AndroidJUnit4::class)
class ExternalPlaybackResultInstrumentedTest {
    private val video = InstrumentationRegistry.getArguments().getString("video")?.let(::File)

    /**
     * A plain screen of its own starts the player and waits, as a calling app does. ActivityScenario
     * cannot launch the player itself: it recognises an activity by its intent, and MainActivity
     * clears the action of an intent it has handled.
     */
    private fun open(
        file: File? = video,
        playUntilMs: Long? = null,
        leave: Boolean = true,
        whilePlaying: () -> Unit = {},
        extras: Intent.() -> Unit = {},
    ): Instrumentation.ActivityResult {
        assumeTrue(video?.canRead() == true)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .setDataAndType(Uri.fromFile(file), "video/*")
            .putExtra("return_result", true)
            .apply(extras)
        val answer = ArrayBlockingQueue<Instrumentation.ActivityResult>(1)
        return ActivityScenario.launch(ComponentActivity::class.java).use { caller ->
            caller.onActivity { activity ->
                activity.activityResultRegistry.register(
                    "player",
                    ActivityResultContracts.StartActivityForResult(),
                ) { answer.offer(Instrumentation.ActivityResult(it.resultCode, it.data)) }.launch(intent)
            }
            awaitPlayer()
            // A slow device may need seconds for the first frame, so the film's own clock counts.
            if (playUntilMs != null) awaitPosition(playUntilMs) else SystemClock.sleep(4_000L)
            whilePlaying()
            if (leave) {
                assertNull("The answer came before the player was left", answer.peek())
                // On a television the first press may only hide the controls.
                repeat(2) {
                    onPlayer { if (!it.isFinishing) it.onBackPressedDispatcher.onBackPressed() }
                    SystemClock.sleep(300L)
                }
            }
            val result = answer.poll(20, TimeUnit.SECONDS)
            assertNotNull("The caller got no answer; ${playerState()}", result)
            caller.onActivity { assertFalse("The caller was closed with the player", it.isFinishing) }
            result!!
        }
    }

    private fun resumedPlayer(): MainActivity? = ActivityLifecycleMonitorRegistry.getInstance()
        .getActivitiesInStage(Stage.RESUMED).filterIsInstance<MainActivity>().firstOrNull()

    private fun onPlayer(block: (MainActivity) -> Unit) =
        InstrumentationRegistry.getInstrumentation().runOnMainSync { resumedPlayer()?.let(block) }

    private fun playerState(): String {
        var state = "no player on screen"
        onPlayer {
            val model = ViewModelProvider(it)[PlayerViewModel::class.java]
            it.refreshPlaybackSnapshot?.invoke()
            val ui = model.uiState.value
            state = "phase=${ui.playbackPhase} playWhenReady=${ui.playWhenReady} " +
                "playing=${ui.isPlaying} position=${model.currentPosition.value} error=${ui.playbackError}"
        }
        return state
    }

    private fun awaitPosition(positionMs: Long) {
        val deadline = SystemClock.elapsedRealtime() + 25_000L
        var reached = false
        while (!reached) {
            onPlayer {
                it.refreshPlaybackSnapshot?.invoke()
                val model = ViewModelProvider(it)[PlayerViewModel::class.java]
                reached = model.uiState.value.isPlaying && model.currentPosition.value >= positionMs
            }
            if (!reached) {
                assertTrue("Stuck before $positionMs ms: ${playerState()}", SystemClock.elapsedRealtime() < deadline)
                SystemClock.sleep(200L)
            }
        }
    }

    private fun awaitPlayer() {
        val deadline = SystemClock.elapsedRealtime() + 20_000L
        var ready = false
        while (!ready && SystemClock.elapsedRealtime() < deadline) {
            onPlayer { ready = true }
            if (!ready) SystemClock.sleep(100L)
        }
        assertTrue("The player did not open", ready)
    }

    private fun Instrumentation.ActivityResult.position() = resultData?.getIntExtra("position", -1) ?: -1

    @Test
    fun leavingReportsTheRequestedPositionPlusTheTimeWatched() {
        val result = open(playUntilMs = 11_000L) { putExtra("position", 9_000) }
        assertEquals(Activity.RESULT_OK, result.resultCode)
        assertEquals("user", result.resultData.getStringExtra("end_by"))
        assertEquals(Uri.fromFile(video), result.resultData.data)
        assertTrue("position ${result.position()}", result.position() in 11_000..17_000)
        assertTrue(result.resultData.getIntExtra("duration", 0) > 15_000)
    }

    @Test
    fun fromStartIgnoresTheRequestedAndSavedPositions() {
        val result = open(playUntilMs = 1_500L) { putExtra("position", 12_000).putExtra("from_start", true) }
        assertTrue("position ${result.position()}", result.position() in 1..8_000)
    }

    @Test
    fun theEndClosesThePlayerWithoutAPosition() {
        val result = open(leave = false) { putExtra("position", 17_000L) }
        assertEquals(Activity.RESULT_OK, result.resultCode)
        assertEquals("playback_completion", result.resultData.getStringExtra("end_by"))
        assertFalse(result.resultData.hasExtra("position"))
    }

    @Test
    fun aStartPastTheEndPlaysFromTheBeginning() {
        val result = open(playUntilMs = 1_500L) { putExtra("position", 900_000) }
        assertEquals("user", result.resultData?.getStringExtra("end_by"))
        assertTrue("position ${result.position()}", result.position() in 1..8_000)
    }

    @Test
    fun aMissingFileIsCancelled() {
        val result = open(file = File("/sdcard/Movies/missing.mp4"))
        assertEquals(Activity.RESULT_CANCELED, result.resultCode)
        assertFalse(result.resultData?.hasExtra("position") == true)
    }

    @Test
    fun recreationKeepsTheRequestAndDoesNotRestart() {
        val result = open(
            playUntilMs = 7_000L,
            whilePlaying = {
                onPlayer { it.recreate() }
                SystemClock.sleep(500L)
                awaitPlayer()
                awaitPosition(9_000L)
            },
        ) { putExtra("position", 5_000) }
        assertEquals(Activity.RESULT_OK, result.resultCode)
        assertTrue("position ${result.position()}", result.position() in 9_000..18_000)
    }
}
