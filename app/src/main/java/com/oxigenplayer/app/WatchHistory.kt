// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import androidx.core.content.edit
import androidx.core.net.toUri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest

/** One unfinished title. [positionMs] is for display; the resume point stays in [PreferencesManager]. */
@Immutable
data class WatchHistoryEntry(
    val uri: String,
    val title: String,
    val mimeType: String?,
    val positionMs: Long,
    val durationMs: Long,
    val lastWatchedMs: Long,
) {
    /**
     * Opaque handle given to the TV launcher instead of the address: stream links can carry
     * access tokens, and other apps may read what is published on the home screen.
     */
    val id: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        MessageDigest.getInstance("SHA-256").digest(uri.toByteArray(Charsets.UTF_8))
            .take(16)
            .joinToString("") { byte -> (byte.toInt() and 0xFF).toString(16).padStart(2, '0') }
    }

    val progress: Float
        get() = if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)

    val remainingMs: Long
        get() = (durationMs - positionMs).coerceAtLeast(0L)
}

internal const val MAX_HISTORY_ENTRIES = 20

/** Trailers and short clips do not belong in a "continue watching" list. */
internal const val MIN_HISTORY_DURATION_MS = 2L * 60L * 1_000L

/** A title sampled for a few seconds was not really started. */
internal const val MIN_HISTORY_POSITION_MS = 30_000L

/** Past this point only the credits are left. */
private const val FINISHED_FRACTION = 0.95

/**
 * Applies one playback checkpoint to [entries] (newest first). Returns the same instance when
 * nothing changed, so a paused player neither rewrites the store nor refreshes the watch time.
 */
internal fun recordWatchProgress(
    entries: List<WatchHistoryEntry>,
    current: WatchHistoryEntry,
    ended: Boolean,
): List<WatchHistoryEntry> {
    if (current.uri.isBlank() || current.durationMs < MIN_HISTORY_DURATION_MS) return entries
    val existing = entries.firstOrNull { it.uri == current.uri }
    if (ended || current.positionMs >= current.durationMs * FINISHED_FRACTION) {
        return if (existing == null) entries else entries - existing
    }
    if (existing == null && current.positionMs < MIN_HISTORY_POSITION_MS) return entries
    if (existing != null && existing.copy(lastWatchedMs = current.lastWatchedMs) == current) return entries
    return (listOf(current) + entries.filter { it.uri != current.uri }).take(MAX_HISTORY_ENTRIES)
}

private const val FORMAT_VERSION = "1"
private const val FIELD_COUNT = 7

/** One line per entry; free-form fields are URL-encoded so they can never contain a separator. */
internal fun encodeWatchHistory(entries: List<WatchHistoryEntry>): String =
    entries.joinToString("\n") { entry ->
        listOf(
            FORMAT_VERSION,
            entry.lastWatchedMs.toString(),
            entry.positionMs.toString(),
            entry.durationMs.toString(),
            URLEncoder.encode(entry.mimeType.orEmpty(), "UTF-8"),
            URLEncoder.encode(entry.uri, "UTF-8"),
            URLEncoder.encode(entry.title, "UTF-8"),
        ).joinToString("|")
    }

/** Skips damaged lines instead of losing the whole list. */
internal fun decodeWatchHistory(raw: String?): List<WatchHistoryEntry> =
    raw.orEmpty().lineSequence().mapNotNull { line ->
        val fields = line.split('|')
        if (fields.size != FIELD_COUNT || fields[0] != FORMAT_VERSION) return@mapNotNull null
        runCatching {
            WatchHistoryEntry(
                uri = URLDecoder.decode(fields[5], "UTF-8"),
                title = URLDecoder.decode(fields[6], "UTF-8"),
                mimeType = URLDecoder.decode(fields[4], "UTF-8").ifBlank { null },
                positionMs = fields[2].toLong().coerceAtLeast(0L),
                durationMs = fields[3].toLong(),
                lastWatchedMs = fields[1].toLong(),
            )
        }.getOrNull()?.takeIf { it.uri.isNotBlank() && it.durationMs > 0L }
    }
        .distinctBy(WatchHistoryEntry::uri)
        .take(MAX_HISTORY_ENTRIES)
        .toList()

/** Private on-device list of unfinished titles. Excluded from backups together with the other prefs. */
class WatchHistoryStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences("oxigen_watch_history", Context.MODE_PRIVATE)
    private val _entries = MutableStateFlow(decodeWatchHistory(prefs.getString(KEY_ENTRIES, null)))
    val entries: StateFlow<List<WatchHistoryEntry>> = _entries.asStateFlow()

    fun find(id: String?): WatchHistoryEntry? = _entries.value.firstOrNull { it.id == id }

    fun contains(uri: Uri): Boolean = uri.toString().let { value -> _entries.value.any { it.uri == value } }

    fun record(entry: WatchHistoryEntry, ended: Boolean) {
        // A one-off grant dies with the process; listing such a file would only offer an error.
        if (!ended && !canReopenLater(entry.uri)) return
        replace(recordWatchProgress(_entries.value, entry, ended))
    }

    fun remove(entry: WatchHistoryEntry) = replace(_entries.value.filter { it.uri != entry.uri })

    fun clear() = replace(emptyList())

    /** Mirrors the list to the Android TV home screen; does nothing on other devices. */
    fun publishToHomeScreen() = WatchNextPublisher.publish(appContext, _entries.value)

    @Synchronized
    private fun replace(updated: List<WatchHistoryEntry>) {
        if (updated == _entries.value) return
        _entries.value = updated
        prefs.edit {
            if (updated.isEmpty()) remove(KEY_ENTRIES) else putString(KEY_ENTRIES, encodeWatchHistory(updated))
        }
    }

    private fun canReopenLater(rawUri: String): Boolean {
        val uri = rawUri.toUri()
        if (!uri.scheme.equals("content", ignoreCase = true)) return true
        // MediaStore rows are covered by the media permission; photo-picker rows are not.
        if (uri.authority == MediaStore.AUTHORITY && uri.pathSegments.firstOrNull()?.startsWith("picker") != true) {
            return true
        }
        return appContext.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
    }

    companion object {
        private const val KEY_ENTRIES = "entries"
        private const val ACTION_CONTINUE = "com.oxigenplayer.app.action.CONTINUE_WATCHING"
        private const val EXTRA_ENTRY_ID = "entry_id"

        fun resumeIntent(context: Context, entryId: String): Intent =
            Intent(ACTION_CONTINUE)
                .setClass(context, MainActivity::class.java)
                .putExtra(EXTRA_ENTRY_ID, entryId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun isResumeIntent(intent: Intent): Boolean = intent.action == ACTION_CONTINUE

        fun entryIdOf(intent: Intent): String? = intent.getStringExtra(EXTRA_ENTRY_ID)
    }
}
