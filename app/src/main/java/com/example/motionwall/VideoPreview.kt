package com.example.motionwall

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import java.io.File

/** Plays [file] silently in a loop, the way a live wallpaper would. Tap to pause or resume. */
@OptIn(UnstableApi::class)
@Composable
fun VideoPreview(
    file: File,
    height: Dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isPlaying by rememberSaveable(file.path) { mutableStateOf(true) }
    var hasFailed by remember(file.path) { mutableStateOf(false) }
    var player by remember { mutableStateOf<ExoPlayer?>(null) }

    // The player holds a video decoder, so it only exists while the app is visible.
    LifecycleStartEffect(file.path) {
        val newPlayer = ExoPlayer.Builder(context).build().apply {
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .build()
            repeatMode = Player.REPEAT_MODE_ONE
            playWhenReady = isPlaying
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    hasFailed = true
                }
            })
            setMediaItem(MediaItem.fromUri(file.toUri()))
            prepare()
        }
        hasFailed = false
        player = newPlayer

        onStopOrDispose {
            player = null
            newPlayer.release()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.Black)
            .clickable(
                enabled = !hasFailed,
                onClickLabel = if (isPlaying) "Pause preview" else "Play preview"
            ) {
                isPlaying = !isPlaying
                player?.playWhenReady = isPlaying
            },
        contentAlignment = Alignment.Center
    ) {
        if (hasFailed) {
            Text(
                text = "This video can't be played on this device.",
                color = Color(0xFFA3A9B9),
                fontSize = 12.sp
            )
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                // A TextureView follows the rounded corners and scrolling of the card.
                ContentFrame(
                    player = player,
                    surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                    contentScale = ContentScale.Fit
                )
            }
            if (!isPlaying) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "▶", color = Color(0xFFD1C8FF), fontSize = 23.sp)
                }
            }
        }
    }
}
