package com.example.motionwall

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import java.io.File

/**
 * Makes silent, upright copies of the wallpaper video that fit the screen exactly, so the system
 * can show them at the lowest cost. The original stays untouched and is used until, or whenever,
 * there is no copy. Use it on the main thread only.
 */
@OptIn(UnstableApi::class)
class WallpaperCopyMaker(
    private val context: Context,
    private val onCopyReady: () -> Unit
) {
    // Not backed up, because a copy can always be made again.
    private val directory = File(context.noBackupFilesDir, "wallpaper_copies")
    private var transformer: Transformer? = null
    private var currentCopy: File? = null

    /** Where the copy of [source] belongs, whether or not it exists yet. */
    fun locate(source: File, size: CopySize, crop: Boolean) =
        File(directory, "${prefix(source, crop)}${size.width}x${size.height}.mp4")

    fun isUsable(copy: File) = copy !in failedCopies && copy.isFile

    /** Stops using [copy] until the app restarts. */
    fun reject(copy: File) {
        failedCopies += copy
    }

    /** Deletes the copies for other videos and display modes. */
    fun deleteOthers(source: File, crop: Boolean) {
        // Copies for both screen orientations are kept.
        directory.listFiles { file -> !file.name.startsWith(prefix(source, crop)) }
            ?.forEach { it.delete() }
    }

    /**
     * Starts making [copy] in the background, unless that is happening or has failed already.
     * The video hardware can be too busy while the wallpaper [isPlaying], so a failure then only
     * counts as final when it happens again without it.
     */
    fun make(source: File, copy: File, size: CopySize, crop: Boolean, isPlaying: Boolean) {
        if (copy == currentCopy) return
        cancel()
        if (copy in failedCopies || (isPlaying && copy in postponedCopies)) return

        directory.mkdirs()
        val partialFile = File(directory, "${copy.name}.part")
        val layout = if (crop) {
            Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
        } else {
            Presentation.LAYOUT_SCALE_TO_FIT
        }
        val video = EditedMediaItem.Builder(MediaItem.fromUri(source.toURI().toString()))
            .setRemoveAudio(true)
            .setEffects(
                Effects(
                    emptyList(),
                    listOf(Presentation.createForWidthAndHeight(size.width, size.height, layout))
                )
            )
            .build()
        val composition = Composition.Builder(EditedMediaItemSequence.withVideoFrom(listOf(video)))
            .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
            .build()

        val startTime = SystemClock.elapsedRealtime()
        currentCopy = copy
        transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            // Otherwise portrait copies are stored sideways and need the GPU again.
            .setPortraitEncodingEnabled(true)
            .setEncoderFactory(modestEncoderFactory())
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    transformer = null
                    currentCopy = null
                    if (partialFile.renameTo(copy)) {
                        val seconds = (SystemClock.elapsedRealtime() - startTime) / 1000
                        Log.i(TAG, "Made a ${size.width}x${size.height} copy in $seconds s")
                    } else {
                        partialFile.delete()
                        reject(copy)
                    }
                    onCopyReady()
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    Log.w(TAG, "Cannot make a copy, isPlaying=$isPlaying", exportException)
                    transformer = null
                    currentCopy = null
                    partialFile.delete()
                    if (isPlaying) postponedCopies += copy else reject(copy)
                }
            })
            .build()
            .also { it.start(composition, partialFile.path) }
    }

    fun cancel() {
        transformer?.cancel()
        transformer = null
        currentCopy?.let { File(directory, "${it.name}.part").delete() }
        currentCopy = null
    }

    /**
     * By default Media3 asks for the highest possible speed, which some devices refuse while they
     * are also playing a large video.
     */
    private fun modestEncoderFactory() = DefaultEncoderFactory.Builder(context)
        .setRequestedVideoEncoderSettings(
            VideoEncoderSettings.Builder()
                .setEncoderPerformanceParameters(ENCODER_FRAME_RATE, ENCODER_BEST_EFFORT)
                .build()
        )
        .build()

    private fun prefix(source: File, crop: Boolean) =
        "${source.name}-${if (crop) "fill" else "fit"}-"

    private companion object {
        const val TAG = "WallpaperCopyMaker"
        const val ENCODER_FRAME_RATE = 30

        // The value of MediaFormat.KEY_PRIORITY for work that is not urgent.
        const val ENCODER_BEST_EFFORT = 1

        // Remembered until the process ends, so a video the device cannot convert is not retried
        // every time the wallpaper appears.
        val failedCopies = mutableSetOf<File>()

        // Failed while the wallpaper was playing, so they are tried again when it is not.
        val postponedCopies = mutableSetOf<File>()
    }
}
