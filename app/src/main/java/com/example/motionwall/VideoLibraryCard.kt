package com.example.motionwall

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.motionwall.data.ImportedVideo
import com.example.motionwall.data.VideoLibrary
import com.example.motionwall.data.VideoThumbnailLoader
import java.io.File

/** Lists every imported video and lets the user select or delete one. */
@Composable
fun VideoLibraryCard(
    library: VideoLibrary,
    isWallpaperActive: Boolean,
    enabled: Boolean,
    onSelect: (ImportedVideo) -> Unit,
    onDelete: (ImportedVideo) -> Unit,
    modifier: Modifier = Modifier
) {
    // Stored as a file name so the confirmation dialog survives rotation.
    var pendingDeleteName by rememberSaveable { mutableStateOf<String?>(null) }
    val pendingDelete = library.videos.find { it.storedFile.name == pendingDeleteName }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1B202B))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "VIDEO LIBRARY",
                color = Color(0xFF9AA2B4),
                fontSize = 10.sp,
                letterSpacing = 1.5.sp,
                fontWeight = FontWeight.SemiBold
            )

            if (library.videos.isEmpty()) {
                Text(
                    text = "Your imported videos will be listed here.",
                    color = Color(0xFF9AA2B4),
                    fontSize = 12.sp
                )
            } else {
                Column(modifier = Modifier.selectableGroup()) {
                    library.videos.forEach { video ->
                        key(video.storedFile.name) {
                            VideoRow(
                                video = video,
                                selected = video == library.selected,
                                isWallpaper = isWallpaperActive && video == library.wallpaper,
                                enabled = enabled,
                                onSelect = { onSelect(video) },
                                onDelete = { pendingDeleteName = video.storedFile.name }
                            )
                        }
                    }
                }
            }
        }
    }

    if (pendingDelete != null) {
        DeleteVideoDialog(
            video = pendingDelete,
            onConfirm = {
                pendingDeleteName = null
                onDelete(pendingDelete)
            },
            onDismiss = { pendingDeleteName = null }
        )
    }
}

@Composable
private fun VideoRow(
    video: ImportedVideo,
    selected: Boolean,
    isWallpaper: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onSelect
            )
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // The whole row handles the click, so the radio button only shows the state.
        RadioButton(selected = selected, onClick = null, enabled = enabled)

        VideoThumbnail(file = video.storedFile)

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = video.displayName,
                color = Color(0xFFF3F1FA),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatFileSize(video.sizeBytes) +
                    if (isWallpaper) " • Current wallpaper" else "",
                color = Color(0xFF9AA2B4),
                fontSize = 11.sp
            )
        }

        TextButton(
            onClick = onDelete,
            // Deleting the current wallpaper would leave the home screen black.
            enabled = enabled && !isWallpaper,
            modifier = Modifier.semantics {
                contentDescription = "Delete ${video.displayName}"
            },
            colors = ButtonDefaults.textButtonColors(
                contentColor = MaterialTheme.colorScheme.error
            )
        ) {
            Text(text = "Delete", fontSize = 12.sp)
        }
    }
}

@Composable
private fun VideoThumbnail(file: File) {
    val thumbnail by produceState<ImageBitmap?>(initialValue = null, file) {
        value = VideoThumbnailLoader.load(file)?.asImageBitmap()
    }

    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF30344C))
    ) {
        thumbnail?.let { bitmap ->
            // Decorative: the row already names the video.
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
    }
}

@Composable
private fun DeleteVideoDialog(
    video: ImportedVideo,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "Delete video?") },
        text = {
            Text(
                text = "\"${video.displayName}\" will be removed from MotionWall. " +
                    "The original file on your device is not affected."
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text(text = "Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = "Cancel") }
        }
    )
}
