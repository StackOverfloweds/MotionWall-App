package com.example.motionwall

import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.Build
import java.io.File

/** What the wallpaper must know about a video. The size is that of the upright video. */
data class VideoTraits(
    val width: Int = 0,
    val height: Int = 0,
    val isRotated: Boolean = false,
    val isHdr: Boolean = false
) {
    companion object {
        /** Damaged files give the default traits, because the player reports them instead. */
        fun read(file: File): VideoTraits {
            val retriever = MediaMetadataRetriever()
            return try {
                retriever.setDataSource(file.path)
                fun number(key: Int) = retriever.extractMetadata(key)?.toIntOrNull() ?: 0

                val width = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                val height = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                // Phones store portrait videos sideways.
                val isRotated =
                    number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0
                val colorTransfer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    number(MediaMetadataRetriever.METADATA_KEY_COLOR_TRANSFER)
                } else {
                    0
                }
                VideoTraits(
                    width = if (isRotated) height else width,
                    height = if (isRotated) width else height,
                    isRotated = isRotated,
                    isHdr = colorTransfer == MediaFormat.COLOR_TRANSFER_ST2084 ||
                        colorTransfer == MediaFormat.COLOR_TRANSFER_HLG
                )
            } catch (_: RuntimeException) {
                VideoTraits()
            } finally {
                retriever.release()
            }
        }
    }
}
