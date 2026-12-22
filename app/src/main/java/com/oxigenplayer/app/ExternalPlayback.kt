// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app

/**
 * What another app asked for when it opened a video, in the MX Player format that Just Player and
 * mpv also use: `position` in ms, `from_start`, `return_result`.
 */
internal data class ExternalPlaybackRequest(
    val mediaUri: String,
    val positionMs: Long = 0L,
    val fromStart: Boolean = false,
    val returnResult: Boolean = false,
) {
    /** The start position the caller decides, or null when the player's own saved one applies. */
    val startPositionMs: Long?
        get() = when {
            fromStart -> 0L
            positionMs > 0L -> positionMs
            else -> null
        }

    companion object {
        const val EXTRA_POSITION = "position"
        const val EXTRA_FROM_START = "from_start"
        const val EXTRA_RETURN_RESULT = "return_result"

        /** [extra] reads one extra as stored. Values come from other apps, so any type may arrive. */
        fun read(mediaUri: String, extra: (String) -> Any?): ExternalPlaybackRequest {
            val position = when (val value = extra(EXTRA_POSITION)) {
                is Int -> value.toLong()
                is Long -> value
                else -> 0L
            }
            return ExternalPlaybackRequest(
                mediaUri = mediaUri,
                positionMs = position.coerceAtLeast(0L),
                fromStart = extra(EXTRA_FROM_START) == true,
                returnResult = extra(EXTRA_RETURN_RESULT) == true,
            )
        }
    }
}

/** The answer for the calling app; null values are left out of the result intent. */
internal data class ExternalPlaybackResult(
    val endBy: String,
    val positionMs: Int? = null,
    val durationMs: Int? = null,
) {
    companion object {
        const val EXTRA_DURATION = "duration"
        const val EXTRA_END_BY = "end_by"
        const val END_BY_USER = "user"
        const val END_BY_COMPLETION = "playback_completion"
    }
}

/**
 * Follows only the video another app asked for. Positions count once it has really played, so a
 * failed start never reports a position, and an error later keeps the last good one.
 */
internal class ExternalPlaybackTracker(val request: ExternalPlaybackRequest) {
    private var pendingStartMs: Long? = request.startPositionMs
    private var uncheckedStartMs: Long = 0L
    private var started = false
    private var live = false
    private var positionMs = 0L
    private var durationMs = 0L

    var completed = false
        private set

    /** The requested start, once. Later loads of the same video use the saved position. */
    fun takeStartPosition(mediaUri: String): Long? {
        if (mediaUri != request.mediaUri) return null
        return pendingStartMs?.also {
            pendingStartMs = null
            uncheckedStartMs = it
        }
    }

    /** True once, when the requested start turns out to lie past the end of the video. */
    fun startsPastEnd(snapshot: PlaybackSnapshot): Boolean {
        if (uncheckedStartMs <= 0L || snapshot.mediaUri != request.mediaUri) return false
        if (snapshot.durationMs <= 0L || snapshot.isLive) return false
        val pastEnd = uncheckedStartMs >= snapshot.durationMs
        uncheckedStartMs = 0L
        return pastEnd
    }

    fun onSnapshot(snapshot: PlaybackSnapshot) {
        if (snapshot.mediaUri != request.mediaUri || pendingStartMs != null) return
        when (snapshot.phase) {
            PlaybackPhase.READY -> {
                started = true
                completed = false
                live = snapshot.isLive
                record(snapshot.positionMs, snapshot.durationMs)
            }
            PlaybackPhase.BUFFERING -> if (started) record(snapshot.positionMs, snapshot.durationMs)
            PlaybackPhase.ENDED -> if (started) {
                completed = true
                record(snapshot.positionMs, snapshot.durationMs)
            }
            PlaybackPhase.IDLE, PlaybackPhase.ERROR -> Unit
        }
    }

    private fun record(position: Long, duration: Long) {
        if (position > 0L) positionMs = position
        if (duration > 0L) durationMs = duration
    }

    /** Null means the video never played: the caller gets a cancelled result. */
    fun result(): ExternalPlaybackResult? {
        if (!started) return null
        val duration = durationMs.takeIf { it > 0L && !live }?.toResultMillis()
        if (completed) return ExternalPlaybackResult(ExternalPlaybackResult.END_BY_COMPLETION, null, duration)
        val position = positionMs.takeIf { it > 0L && !live }?.toResultMillis()
        return ExternalPlaybackResult(ExternalPlaybackResult.END_BY_USER, position, duration)
    }

    private fun Long.toResultMillis(): Int = coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
}
