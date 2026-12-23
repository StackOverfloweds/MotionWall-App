package com.example.motionwall

import android.content.Context
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.io.File

/**
 * Creates a player that repeats [file] without sound. The preview and the live wallpaper
 * share it so both behave the same. The caller prepares and releases the player.
 */
fun createLoopingVideoPlayer(context: Context, file: File): ExoPlayer =
    ExoPlayer.Builder(context).build().apply {
        trackSelectionParameters = trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
            .build()
        repeatMode = Player.REPEAT_MODE_ONE
        setMediaItem(MediaItem.fromUri(file.toUri()))
    }
