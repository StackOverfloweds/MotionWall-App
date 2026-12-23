package com.example.motionwall

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.media.MediaMetadataRetriever
import android.os.PowerManager
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.exoplayer.ExoPlayer
import com.example.motionwall.data.DisplayMode
import com.example.motionwall.data.VideoStorageRepository
import com.example.motionwall.data.WallpaperSettingsRepository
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
        private val settingsListener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> restartPlayer() }

        private val batterySaverReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = updatePlayback()
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            VideoStorageRepository.preferences(applicationContext)
                .registerOnSharedPreferenceChangeListener(wallpaperListener)
            WallpaperSettingsRepository.preferences(applicationContext)
                .registerOnSharedPreferenceChangeListener(settingsListener)
            ContextCompat.registerReceiver(
                applicationContext,
                batterySaverReceiver,
                IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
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
                updatePlayback()
            }
        }

        private fun updatePlayback() {
            player?.playWhenReady = shouldPlay()
        }

        // Pausing while hidden is what keeps the wallpaper from draining the battery.
        private fun shouldPlay(): Boolean {
            if (!isVisible) return false

            val settings = WallpaperSettingsRepository.load(applicationContext)
            return !settings.pauseInBatterySaver ||
                !getSystemService(PowerManager::class.java).isPowerSaveMode
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            releasePlayer()
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            VideoStorageRepository.preferences(applicationContext)
                .unregisterOnSharedPreferenceChangeListener(wallpaperListener)
            WallpaperSettingsRepository.preferences(applicationContext)
                .unregisterOnSharedPreferenceChangeListener(settingsListener)
            applicationContext.unregisterReceiver(batterySaverReceiver)
            releasePlayer()
            super.onDestroy()
        }

        @OptIn(UnstableApi::class)
        private fun restartPlayer() {
            releasePlayer()

            if (!surfaceHolder.surface.isValid) return
            val file = VideoStorageRepository.findWallpaperFile(applicationContext) ?: return

            val settings = WallpaperSettingsRepository.load(applicationContext)

            player = createLoopingVideoPlayer(
                applicationContext,
                file,
                settings.playbackSpeed
            ).apply {
                // Android itself can only stretch a video or crop it, and its cropping distorts
                // videos recorded with a phone held upright. Media3 handles the rest on the GPU.
                val gpuLayout = when {
                    settings.displayMode == DisplayMode.FIT -> Presentation.LAYOUT_SCALE_TO_FIT
                    isRotated(file) -> Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
                    else -> null
                }
                if (gpuLayout != null) {
                    val screen = surfaceHolder.surfaceFrame
                    setVideoEffects(
                        listOf(
                            Presentation.createForWidthAndHeight(
                                screen.width(),
                                screen.height(),
                                gpuLayout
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
                playWhenReady = shouldPlay()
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
