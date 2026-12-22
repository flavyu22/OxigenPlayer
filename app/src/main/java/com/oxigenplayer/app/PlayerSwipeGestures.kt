// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Which side of the screen a vertical swipe controls. */
enum class SwipeAdjustKind { VOLUME, BRIGHTNESS }

/** State shared between the gesture detector and the on-screen level indicator. */
class SwipeAdjustState {
    var kind by mutableStateOf<SwipeAdjustKind?>(null)
    var level by mutableFloatStateOf(0f)
    var visible by mutableStateOf(false)
    var releaseTick by mutableIntStateOf(0)
}

@Composable
fun rememberSwipeAdjustState(): SwipeAdjustState = remember { SwipeAdjustState() }

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun currentWindowBrightness(activity: Activity): Float {
    val override = activity.window.attributes.screenBrightness
    if (override in 0f..1f) return override
    // No per-window override yet: start from the system brightness so the first swipe does not jump.
    return runCatching {
        Settings.System.getInt(activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
    }.getOrDefault(0.5f).coerceIn(0f, 1f)
}

private fun applyWindowBrightness(activity: Activity, value: Float) {
    val params = activity.window.attributes
    // Never reach 0: some devices turn the panel fully black at 0.
    params.screenBrightness = value.coerceIn(0.01f, 1f)
    activity.window.attributes = params
}

/**
 * Phone/tablet player gesture, like professional players:
 *  - right half, swipe up/down  -> media volume up/down
 *  - left half,  swipe up/down  -> screen brightness up/down (this window only)
 *
 * Swipes that start in the top/bottom edge strips are ignored so they don't fight the system
 * status-bar / navigation gestures. A full screen-height swipe covers the whole 0..100% range.
 */
fun Modifier.volumeBrightnessSwipe(
    context: Context,
    state: SwipeAdjustState,
    onInteraction: () -> Unit = {},
): Modifier = pointerInput(context) {
    val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    val activity = context.findActivity()
    val maxVolume = audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 1
    var active = false
    var lastVolumeIndex = -1

    detectVerticalDragGestures(
        onDragStart = { start ->
            val edge = size.height * 0.08f
            active = start.y > edge && start.y < size.height - edge
            if (!active) return@detectVerticalDragGestures
            val kind = if (start.x >= size.width / 2f) SwipeAdjustKind.VOLUME else SwipeAdjustKind.BRIGHTNESS
            when (kind) {
                SwipeAdjustKind.VOLUME -> {
                    if (audio == null) { active = false; return@detectVerticalDragGestures }
                    lastVolumeIndex = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                    state.level = lastVolumeIndex / maxVolume.toFloat()
                }
                SwipeAdjustKind.BRIGHTNESS -> {
                    if (activity == null) { active = false; return@detectVerticalDragGestures }
                    state.level = currentWindowBrightness(activity)
                }
            }
            state.kind = kind
            state.visible = true
            onInteraction()
        },
        onDragEnd = { if (active) state.releaseTick++; active = false },
        onDragCancel = { if (active) state.releaseTick++; active = false },
        onVerticalDrag = { change, dragAmount ->
            if (!active) return@detectVerticalDragGestures
            change.consume()
            // Swipe up (negative y) increases the level.
            val newLevel = (state.level - dragAmount / size.height.toFloat()).coerceIn(0f, 1f)
            state.level = newLevel
            when (state.kind) {
                SwipeAdjustKind.VOLUME -> {
                    val index = (newLevel * maxVolume).roundToInt().coerceIn(0, maxVolume)
                    if (index != lastVolumeIndex && audio != null) {
                        runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, index, 0) }
                        lastVolumeIndex = index
                    }
                }
                SwipeAdjustKind.BRIGHTNESS -> activity?.let { applyWindowBrightness(it, newLevel) }
                null -> Unit
            }
        },
    )
}

/** Vertical level indicator shown while swiping; fades out shortly after release. */
@Composable
fun SwipeAdjustIndicator(state: SwipeAdjustState, modifier: Modifier = Modifier) {
    LaunchedEffect(state.releaseTick) {
        if (state.releaseTick > 0) {
            delay(800)
            state.visible = false
        }
    }
    AnimatedVisibility(
        visible = state.visible && state.kind != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        val level = state.level
        val icon = when (state.kind) {
            SwipeAdjustKind.VOLUME -> when {
                level <= 0.001f -> Icons.AutoMirrored.Filled.VolumeOff
                level < 0.5f -> Icons.AutoMirrored.Filled.VolumeDown
                else -> Icons.AutoMirrored.Filled.VolumeUp
            }
            else -> when {
                level < 0.34f -> Icons.Filled.BrightnessLow
                level < 0.67f -> Icons.Filled.BrightnessMedium
                else -> Icons.Filled.BrightnessHigh
            }
        }
        Column(
            modifier = Modifier
                .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                .padding(horizontal = 14.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .height(140.dp)
                    .background(Color.White.copy(alpha = 0.25f), RoundedCornerShape(3.dp)),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(level.coerceIn(0f, 1f))
                        .background(Color.White, RoundedCornerShape(3.dp)),
                )
            }
            Text("${(level * 100).roundToInt()}%", color = Color.White, fontSize = 14.sp)
        }
    }
}
