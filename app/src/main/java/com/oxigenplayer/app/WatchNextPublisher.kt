// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.tv.TvContract
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

/** A card this app already has in the Android TV "Watch Next" row. */
internal data class WatchNextRow(
    val rowId: Long,
    val entryId: String?,
    /** False once the viewer removed the card from the home screen. */
    val browsable: Boolean,
    val lastEngagementMs: Long,
)

internal data class WatchNextPlan(
    val deleteRowIds: List<Long>,
    val updates: List<Pair<Long, WatchHistoryEntry>>,
    val inserts: List<WatchHistoryEntry>,
)

internal const val MAX_WATCH_NEXT_CARDS = 5

/**
 * Compares the home screen with the history. A card the viewer removed stays removed until they
 * actually watch that title again.
 */
internal fun planWatchNext(entries: List<WatchHistoryEntry>, rows: List<WatchNextRow>): WatchNextPlan {
    val wanted = entries.take(MAX_WATCH_NEXT_CARDS).associateBy(WatchHistoryEntry::id)
    val handled = HashSet<String>()
    val deletes = mutableListOf<Long>()
    val updates = mutableListOf<Pair<Long, WatchHistoryEntry>>()
    rows.forEach { row ->
        val entry = wanted[row.entryId]
        when {
            entry == null || entry.id in handled -> deletes += row.rowId
            !row.browsable && entry.lastWatchedMs > row.lastEngagementMs -> deletes += row.rowId
            else -> {
                handled += entry.id
                if (row.browsable && entry.lastWatchedMs != row.lastEngagementMs) updates += row.rowId to entry
            }
        }
    }
    return WatchNextPlan(deletes, updates, wanted.values.filter { it.id !in handled })
}

/** Keeps the Android TV home screen in step with the watch history. */
internal object WatchNextPublisher {
    private const val TAG = "WatchNextPublisher"
    private val executor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "watch-next").apply { isDaemon = true }
    }
    private val pending = AtomicReference<List<WatchHistoryEntry>?>(null)

    fun publish(context: Context, entries: List<WatchHistoryEntry>) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !isTelevisionDevice(context)) return
        // Bursts of player events collapse into one pass over the newest list.
        if (pending.getAndSet(entries) != null) return
        executor.execute {
            val latest = pending.getAndSet(null) ?: return@execute
            try {
                sync(context, latest)
            } catch (error: RuntimeException) {
                // Launchers without the TV provider, or one that refuses the app: playback goes on.
                Log.w(TAG, "Unable to update the home screen row", error)
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun sync(context: Context, entries: List<WatchHistoryEntry>) {
        val resolver = context.contentResolver
        val plan = planWatchNext(entries, readRows(context))
        plan.deleteRowIds.forEach { resolver.delete(rowUri(it), null, null) }
        plan.updates.forEach { (rowId, entry) -> resolver.update(rowUri(rowId), values(context, entry), null, null) }
        plan.inserts.forEach { entry ->
            resolver.insert(TvContract.WatchNextPrograms.CONTENT_URI, values(context, entry))
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun rowUri(rowId: Long) =
        ContentUris.withAppendedId(TvContract.WatchNextPrograms.CONTENT_URI, rowId)

    @RequiresApi(Build.VERSION_CODES.O)
    private fun readRows(context: Context): List<WatchNextRow> {
        // The provider returns only the rows owned by this package.
        val projection = arrayOf(
            TvContract.WatchNextPrograms._ID,
            TvContract.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID,
            TvContract.WatchNextPrograms.COLUMN_BROWSABLE,
            TvContract.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS,
        )
        return context.contentResolver
            .query(TvContract.WatchNextPrograms.CONTENT_URI, projection, null, null, null)
            ?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(
                            WatchNextRow(
                                rowId = cursor.getLong(0),
                                entryId = cursor.getString(1),
                                browsable = cursor.getInt(2) != 0,
                                lastEngagementMs = cursor.getLong(3),
                            ),
                        )
                    }
                }
            }
            .orEmpty()
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun values(context: Context, entry: WatchHistoryEntry) = ContentValues().apply {
        put(TvContract.WatchNextPrograms.COLUMN_TYPE, TvContract.WatchNextPrograms.TYPE_MOVIE)
        put(
            TvContract.WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE,
            TvContract.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE,
        )
        put(TvContract.WatchNextPrograms.COLUMN_TITLE, entry.title)
        put(TvContract.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID, entry.id)
        put(TvContract.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS, entry.lastWatchedMs)
        put(TvContract.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS, entry.positionMs.toProviderInt())
        put(TvContract.WatchNextPrograms.COLUMN_DURATION_MILLIS, entry.durationMs.toProviderInt())
        // Launchers skip cards without artwork.
        put(
            TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI,
            "android.resource://${context.packageName}/drawable/" +
                context.resources.getResourceEntryName(R.drawable.tv_banner),
        )
        put(
            TvContract.WatchNextPrograms.COLUMN_POSTER_ART_ASPECT_RATIO,
            TvContract.WatchNextPrograms.ASPECT_RATIO_16_9,
        )
        put(
            TvContract.WatchNextPrograms.COLUMN_INTENT_URI,
            WatchHistoryStore.resumeIntent(context, entry.id).toUri(Intent.URI_INTENT_SCHEME),
        )
    }

    private fun Long.toProviderInt(): Int = coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
}
