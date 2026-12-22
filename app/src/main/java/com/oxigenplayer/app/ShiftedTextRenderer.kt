// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app

import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RendererConfiguration
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.SampleStream

/** Subtitle offset of the film's own tracks, shared with the player that the service owns. */
internal object EmbeddedSubtitleOffset {
    @Volatile
    var offsetMs: Long = 0L
        set(value) {
            field = clampSubtitleSyncOffset(value)
        }
}

/** The position whose cues must be on screen: a positive offset shows them later. */
internal fun shiftedSubtitlePositionUs(positionUs: Long, offsetMs: Long): Long =
    positionUs - offsetMs * 1_000L

/**
 * Applies the subtitle sync to embedded tracks. Media3 has no public text offset, so the renderer
 * is told a shifted position; samples are read ahead, which is what makes "earlier" possible.
 */
@UnstableApi
internal class ShiftedTextRenderer(
    renderer: Renderer,
    private val offsetMs: () -> Long = { EmbeddedSubtitleOffset.offsetMs },
) : ForwardingRenderer(renderer) {
    private fun shifted(positionUs: Long) = shiftedSubtitlePositionUs(positionUs, offsetMs())

    override fun enable(
        configuration: RendererConfiguration,
        formats: Array<Format>,
        stream: SampleStream,
        positionUs: Long,
        joining: Boolean,
        mayRenderStartOfStream: Boolean,
        startPositionUs: Long,
        offsetUs: Long,
        mediaPeriodId: MediaSource.MediaPeriodId,
    ) = super.enable(
        configuration, formats, stream, shifted(positionUs), joining,
        mayRenderStartOfStream, startPositionUs, offsetUs, mediaPeriodId,
    )

    override fun resetPosition(positionUs: Long, sampleStreamIsResetToKeyFrame: Boolean) =
        super.resetPosition(shifted(positionUs), sampleStreamIsResetToKeyFrame)

    override fun render(positionUs: Long, elapsedRealtimeUs: Long) =
        super.render(shifted(positionUs), elapsedRealtimeUs)

    /** Lines moved past the end of the film must not keep it from ending. */
    override fun isEnded(): Boolean = super.isEnded() || super.hasReadStreamToEnd()
}
