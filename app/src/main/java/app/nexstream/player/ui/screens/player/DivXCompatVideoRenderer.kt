package app.nexstream.player.ui.screens.player

import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.CryptoConfig
import androidx.media3.decoder.ffmpeg.FfmpegVideoDecoder
import androidx.media3.decoder.ffmpeg.FfmpegVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener

@OptIn(UnstableApi::class)
class DivXCompatVideoRenderer(
    allowedJoiningTimeMs: Long,
    eventHandler: android.os.Handler?,
    eventListener: VideoRendererEventListener?,
    maxDroppedFramesToNotify: Int
) : FfmpegVideoRenderer(allowedJoiningTimeMs, eventHandler, eventListener, maxDroppedFramesToNotify) {

    private companion object {
        const val TAG = "nexDivX"
        val MPEG4_ALIASES = setOf("video/divx", "video/x-divx", "video/xvid", "video/x-xvid")
    }

    init {
        Log.d(TAG, "DivXCompatVideoRenderer instantiated")
    }

    private fun remap(format: Format): Format =
        if (format.sampleMimeType in MPEG4_ALIASES)
            format.buildUpon().setSampleMimeType(MimeTypes.VIDEO_MP4V).build()
        else format

    override fun supportsFormat(format: Format): Int {
        val result = super.supportsFormat(remap(format))
        if (format.sampleMimeType in MPEG4_ALIASES) {
            Log.d(TAG, "supportsFormat: ${format.sampleMimeType} ${format.width}x${format.height} → result=$result")
        }
        return result
    }

    override fun createDecoder(format: Format, cryptoConfig: CryptoConfig?): FfmpegVideoDecoder {
        val remapped = remap(format)
        Log.d(TAG, "createDecoder: ${format.sampleMimeType} → ${remapped.sampleMimeType}")
        return super.createDecoder(remapped, cryptoConfig)
    }
}
