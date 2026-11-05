package app.nexstream.player.ui.screens.player

import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.CryptoConfig
import androidx.media3.decoder.ffmpeg.FfmpegVideoDecoder
import androidx.media3.decoder.ffmpeg.FfmpegVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener

// DivX (video/divx) is MPEG-4 Part 2 — identical bitstream to video/mp4v-es.
// FfmpegVideoRenderer does not list video/divx in its codec map, so it returns
// FORMAT_UNSUPPORTED_TYPE and the track is never selected. We remap DivX → mp4v-es
// in both supportsFormat (so TrackSelector picks this renderer) and createDecoder
// (so the FFmpeg mpeg4 codec is used instead of a null lookup).
@OptIn(UnstableApi::class)
class DivXCompatVideoRenderer(
    allowedJoiningTimeMs: Long,
    eventHandler: android.os.Handler?,
    eventListener: VideoRendererEventListener?,
    maxDroppedFramesToNotify: Int
) : FfmpegVideoRenderer(allowedJoiningTimeMs, eventHandler, eventListener, maxDroppedFramesToNotify) {

    private companion object {
        val MPEG4_ALIASES = setOf("video/divx", "video/x-divx", "video/xvid", "video/x-xvid")
    }

    private fun remap(format: Format): Format =
        if (format.sampleMimeType in MPEG4_ALIASES)
            format.buildUpon().setSampleMimeType(MimeTypes.VIDEO_MP4V).build()
        else format

    override fun supportsFormat(format: Format): Int = super.supportsFormat(remap(format))

    override fun createDecoder(format: Format, cryptoConfig: CryptoConfig?): FfmpegVideoDecoder =
        super.createDecoder(remap(format), cryptoConfig)
}
