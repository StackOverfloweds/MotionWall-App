package com.example.motionwall

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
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
        private var renderer: VideoFrameRenderer? = null

        private val copyMaker = WallpaperCopyMaker(applicationContext) {
            // While released, the copy is picked up when the wallpaper appears again.
            if (player != null) restartPlayer()
        }

        // Where to continue after the player was released.
        private var playingFile: File? = null
        private var resumePosition = 0L

        private val handler = Handler(Looper.getMainLooper())
        private val releaseWhileHidden = Runnable {
            releasePlayer()
            makeCopyWhileIdle()
        }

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
            handler.removeCallbacks(releaseWhileHidden)
            if (visible && player == null) {
                // Released while hidden, or playback failed because another app needed the decoder.
                restartPlayer()
            } else {
                updatePlayback()
            }
            // Frees the decoder and its memory for other apps. The delay keeps short visits to
            // another app seamless.
            if (!visible) handler.postDelayed(releaseWhileHidden, RELEASE_DELAY_MS)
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
            copyMaker.cancel()
            releasePlayer()
            super.onDestroy()
        }

        @OptIn(UnstableApi::class)
        private fun restartPlayer() {
            releasePlayer()

            val surface = surfaceHolder.surface
            if (!surface.isValid) return
            val file = VideoStorageRepository.findWallpaperFile(applicationContext) ?: return
            val settings = WallpaperSettingsRepository.load(applicationContext)
            val traits = VideoTraits.read(file)
            val screen = surfaceHolder.surfaceFrame
            val crop = settings.displayMode == DisplayMode.FILL
            val copy = findOrMakeCopy(file, traits, crop, isPlaying = true)

            player = createLoopingVideoPlayer(
                applicationContext,
                copy ?: file,
                settings.playbackSpeed
            ).apply {
                when {
                    // The cheapest way: the system fits the video to the screen while showing it.
                    copy != null ||
                        canShowDirectly(traits, screen.width(), screen.height(), crop) -> {
                        videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                        setVideoSurfaceHolder(surfaceHolder)
                    }

                    // Only Media3 converts HDR colors, at the price of much more GPU work.
                    traits.isHdr -> {
                        val layout = if (crop) {
                            Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
                        } else {
                            Presentation.LAYOUT_SCALE_TO_FIT
                        }
                        setVideoEffects(
                            listOf(
                                Presentation.createForWidthAndHeight(
                                    screen.width(),
                                    screen.height(),
                                    layout
                                )
                            )
                        )
                        setVideoSurfaceHolder(surfaceHolder)
                    }

                    else -> renderThroughGpu(
                        VideoFrameRenderer(surface, screen.width(), screen.height(), crop),
                        settings.playbackSpeed
                    )
                }
                addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        releasePlayer()
                        resumePosition = 0
                        if (copy != null) {
                            copyMaker.reject(copy)
                            restartPlayer()
                        }
                    }
                })
                if (file == playingFile) seekTo(resumePosition)
                playWhenReady = shouldPlay()
                prepare()
            }
            playingFile = file

            // Happens when the video or a setting is changed inside the app.
            if (!isVisible) handler.postDelayed(releaseWhileHidden, RELEASE_DELAY_MS)
        }

        /** Tries again when the video hardware was too busy while the wallpaper was playing. */
        private fun makeCopyWhileIdle() {
            val file = VideoStorageRepository.findWallpaperFile(applicationContext) ?: return
            val settings = WallpaperSettingsRepository.load(applicationContext)
            val crop = settings.displayMode == DisplayMode.FILL
            findOrMakeCopy(file, VideoTraits.read(file), crop, isPlaying = false)
        }

        /** Returns the copy to play instead of [file], or null while the original must be used. */
        private fun findOrMakeCopy(
            file: File,
            traits: VideoTraits,
            crop: Boolean,
            isPlaying: Boolean
        ): File? {
            val screen = surfaceHolder.surfaceFrame
            val size = planWallpaperCopy(traits, screen.width(), screen.height(), crop)
            val copy = size?.let { copyMaker.locate(file, it, crop) }
            if (copy != null && copyMaker.isUsable(copy)) {
                copyMaker.cancel()
                return copy
            }

            // The system's preview is too short-lived to make a copy.
            if (!isPreview) {
                if (copy != null) {
                    copyMaker.make(file, copy, size, crop, isPlaying)
                } else {
                    copyMaker.cancel()
                }
                copyMaker.deleteOthers(file, crop)
            }
            return null
        }

        @OptIn(UnstableApi::class)
        private fun ExoPlayer.renderThroughGpu(newRenderer: VideoFrameRenderer, speed: Float) {
            renderer = newRenderer
            setVideoSurface(newRenderer.input)
            addListener(object : Player.Listener {
                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    if (videoSize.height == 0) return
                    val frameRate = videoFormat?.frameRate?.takeIf { it > 0 } ?: 0f
                    newRenderer.setVideoFormat(
                        aspectRatio = videoSize.width * videoSize.pixelWidthHeightRatio /
                            videoSize.height,
                        frameRate = frameRate * speed
                    )
                }
            })
        }

        private fun releasePlayer() {
            handler.removeCallbacks(releaseWhileHidden)
            player?.let {
                resumePosition = it.currentPosition
                it.release()
            }
            player = null
            renderer?.release()
            renderer = null
        }
    }

    private companion object {
        const val RELEASE_DELAY_MS = 10_000L
    }
}
