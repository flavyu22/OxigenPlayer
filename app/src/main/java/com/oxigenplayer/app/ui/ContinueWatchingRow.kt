// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oxigenplayer.app.OxigenStrings
import com.oxigenplayer.app.WatchHistoryEntry
import com.oxigenplayer.app.formatTime
import com.oxigenplayer.app.tvFocusable
import kotlinx.coroutines.delay

private const val CONFIRM_TIMEOUT_MS = 4_000L

/** Unfinished titles on the start screen. OK/tap resumes; a long press removes one title. */
@Composable
fun ContinueWatchingRow(
    entries: List<WatchHistoryEntry>,
    appLang: String,
    firstCardFocus: FocusRequester,
    onResume: (WatchHistoryEntry) -> Unit,
    onRemove: (WatchHistoryEntry) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Same side margin as the top bar.
    val sideMargin = if (LocalConfiguration.current.screenWidthDp < 640) 16.dp else 40.dp
    Column(
        modifier = modifier
            .fillMaxWidth()
            // Down from the top bar goes to the first film, not to the nearer "clear list".
            .focusProperties {
                onEnter = {
                    if (requestedFocusDirection == FocusDirection.Down) firstCardFocus.requestFocus()
                }
            }
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = sideMargin),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = OxigenStrings.get(appLang, "continue_watching"),
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = OxigenStrings.get(appLang, "continue_watching_hint"),
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 12.sp,
                )
            }
            ClearHistoryButton(appLang, onClear)
        }
        // A plain row: at most twenty light cards, and the first one can take focus right away.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = sideMargin, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            entries.forEachIndexed { index, entry ->
                key(entry.uri) {
                    ContinueWatchingCard(
                        entry = entry,
                        appLang = appLang,
                        focusRequester = firstCardFocus.takeIf { index == 0 },
                        onResume = { onResume(entry) },
                        onRemove = { onRemove(entry) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    entry: WatchHistoryEntry,
    appLang: String,
    focusRequester: FocusRequester?,
    onResume: () -> Unit,
    onRemove: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(220.dp)
            .height(96.dp)
            .tvFocusable(
                focusRequester = focusRequester,
                scaleAmount = 1.05f,
                onClick = onResume,
                onLongClick = onRemove,
                onLongClickLabel = OxigenStrings.get(appLang, "continue_watching_remove"),
            )
            .background(OxigenCardColor)
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = entry.title,
            color = Color.White,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = OxigenStrings.get(appLang, "continue_watching_remaining")
                    .format(formatTime(entry.remainingMs)),
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 12.sp,
                maxLines = 1,
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.2f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(entry.progress)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}

/** Clearing cannot be undone, so the first press only arms the button for a few seconds. */
@Composable
private fun ClearHistoryButton(appLang: String, onClear: () -> Unit) {
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(armed) {
        if (armed) {
            delay(CONFIRM_TIMEOUT_MS)
            armed = false
        }
    }
    Text(
        text = OxigenStrings.get(
            appLang,
            if (armed) "continue_watching_clear_confirm" else "continue_watching_clear",
        ),
        color = if (armed) MaterialTheme.colorScheme.error else Color.White.copy(alpha = 0.8f),
        fontSize = 13.sp,
        maxLines = 1,
        modifier = Modifier
            .tvFocusable(onClick = { if (armed) onClear() else armed = true })
            .padding(horizontal = 14.dp, vertical = 12.dp),
    )
}
