package com.example.motionwall

import android.content.SharedPreferences
import android.media.MediaMetadataRetriever
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.exoplayer.ExoPlayer
import com.example.motionwall.data.VideoStorageRepository
import java.io.File

/** Plays the applied video as the device's live wallpaper. Android controls its lifecycle. */
class VideoWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = VideoEngine()

    private inner class VideoEngine : Engine() {

        private var player: ExoPlayer? = null

        // Kept in a field because SharedPreferences only holds listeners weakly.
        private val wallpaperListener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (VideoStorageRepository.isWallpaperKey(key)) restartPlayer()
            }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            VideoStorageRepository.preferences(applicationContext)
                .registerOnSharedPreferenceChangeListener(wallpaperListener)
        }

        // Also called right after the surface is created.
        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            restartPlayer()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            if (visible && player == null) {
                // Playback failed earlier, for example because another app needed the decoder.
                restartPlayer()
            } else {
                // Pausing while hidden is what keeps the wallpaper from draining the battery.
                player?.playWhenReady = visible
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            releasePlayer()
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            VideoStorageRepository.preferences(applicationContext)
                .unregisterOnSharedPreferenceChangeListener(wallpaperListener)
            releasePlayer()
            super.onDestroy()
        }

        @OptIn(UnstableApi::class)
        private fun restartPlayer() {
            releasePlayer()

            if (!surfaceHolder.surface.isValid) return
            val file = VideoStorageRepository.findWallpaperFile(applicationContext) ?: return

            player = createLoopingVideoPlayer(applicationContext, file).apply {
                // Fill the whole screen, cropping the edges instead of stretching the video.
                if (isRotated(file)) {
                    // Android's own cropping ignores rotation, which stretches videos recorded
                    // with a phone held upright. Media3 crops these correctly on the GPU.
                    val screen = surfaceHolder.surfaceFrame
                    setVideoEffects(
                        listOf(
                            Presentation.createForWidthAndHeight(
                                screen.width(),
                                screen.height(),
                                Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
                            )
                        )
                    )
                } else {
                    videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                }
                setVideoSurfaceHolder(surfaceHolder)
                addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) = releasePlayer()
                })
                playWhenReady = isVisible
                prepare()
            }
        }

        private fun releasePlayer() {
            player?.release()
            player = null
        }
    }

    /** Tells whether [file] stores its frames sideways, as phones do for portrait videos. */
    private fun isRotated(file: File): Boolean {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.path)
            val degrees = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            degrees % 180 != 0
        } catch (_: RuntimeException) {
            // Damaged files are reported by the player instead.
            false
        } finally {
            retriever.release()
        }
    }
}
