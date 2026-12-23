package com.example.motionwall

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.motionwall.data.ImportedVideo
import com.example.motionwall.data.VideoLibrary
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    // OpenDocument lets the user choose a document without broad storage permission.
    private val openVideoPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let(viewModel::importVideo)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            LaunchedEffect(viewModel.needsSystemConfirmation) {
                if (viewModel.needsSystemConfirmation) {
                    viewModel.onSystemConfirmationOpened()
                    if (!openWallpaperConfirmation(this@MainActivity)) {
                        viewModel.showMessage("Perangkat ini tidak mendukung live wallpaper.")
                    }
                }
            }

            MotionWallTheme {
                var showSettings by rememberSaveable { mutableStateOf(false) }

                if (showSettings) {
                    SettingsScreen(
                        settings = viewModel.settings,
                        onSettingsChange = viewModel::updateSettings,
                        onBack = { showSettings = false }
                    )
                } else {
                    MotionWallDashboard(
                        library = viewModel.library,
                        playbackSpeed = viewModel.settings.playbackSpeed,
                        isWallpaperActive = viewModel.isWallpaperActive,
                        isImporting = viewModel.isImporting,
                        message = viewModel.message,
                        onMessageShown = viewModel::onMessageShown,
                        onImportClick = { openVideoPicker.launch(arrayOf("video/mp4")) },
                        onApplyWallpaper = viewModel::applyWallpaper,
                        onSelectVideo = viewModel::selectVideo,
                        onDeleteVideo = viewModel::deleteVideo,
                        onSettingsClick = { showSettings = true }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refresh()
    }
}

private val MotionWallColors = darkColorScheme(
    primary = Color(0xFFB6A9FF),
    onPrimary = Color(0xFF211A3A),
    secondary = Color(0xFFB8C4E3),
    background = Color(0xFF10131B),
    surface = Color(0xFF1B202B),
    onBackground = Color(0xFFF3F1FA),
    onSurface = Color(0xFFF3F1FA)
)

@Composable
private fun MotionWallTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MotionWallColors,
        content = content
    )
}

@Composable
private fun MotionWallDashboard(
    library: VideoLibrary,
    playbackSpeed: Float,
    isWallpaperActive: Boolean,
    isImporting: Boolean,
    message: String?,
    onMessageShown: () -> Unit,
    onImportClick: () -> Unit,
    onApplyWallpaper: (ImportedVideo) -> Unit,
    onSelectVideo: (ImportedVideo) -> Unit,
    onDeleteVideo: (ImportedVideo) -> Unit,
    onSettingsClick: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onMessageShown()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                val isTabletLayout = maxWidth >= 700.dp
                val videoCount = library.videos.size
                val activeWallpaper = library.wallpaper.takeIf { isWallpaperActive }
                val isApplied = activeWallpaper != null && activeWallpaper == library.selected

                Column(
                    modifier = Modifier
                        .widthIn(max = 1000.dp)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    DashboardHeader(onSettingsClick = onSettingsClick)

                    if (isTabletLayout) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            WallpaperCard(
                                modifier = Modifier.weight(1.55f),
                                previewHeight = 340.dp,
                                importedVideo = library.selected,
                                playbackSpeed = playbackSpeed,
                                isApplied = isApplied,
                                isImporting = isImporting,
                                onApplyClick = onApplyWallpaper,
                                onImportClick = onImportClick
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                WallpaperStatusCard(activeWallpaper = activeWallpaper)
                                LibraryInfoCard(videoCount = videoCount)
                            }
                        }
                    } else {
                        WallpaperCard(
                            modifier = Modifier.fillMaxWidth(),
                            previewHeight = 220.dp,
                            importedVideo = library.selected,
                            playbackSpeed = playbackSpeed,
                            isApplied = isApplied,
                            isImporting = isImporting,
                            onApplyClick = onApplyWallpaper,
                            onImportClick = onImportClick
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            WallpaperStatusCard(
                                modifier = Modifier.weight(1f),
                                activeWallpaper = activeWallpaper
                            )
                            LibraryInfoCard(
                                modifier = Modifier.weight(1f),
                                videoCount = videoCount
                            )
                        }
                    }

                    VideoLibraryCard(
                        library = library,
                        isWallpaperActive = isWallpaperActive,
                        enabled = !isImporting,
                        onSelect = onSelectVideo,
                        onDelete = onDeleteVideo
                    )

                    Text(
                        text = "Make your screen feel alive.",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        color = Color(0xFF9299AA),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "MOTIONWALL  •  VERSION ${BuildConfig.VERSION_NAME}",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        color = Color(0xFF697184),
                        fontSize = 10.sp,
                        letterSpacing = 1.4.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun DashboardHeader(onSettingsClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = "MotionWall",
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 29.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.8).sp
            )
            Text(
                text = "Your screen, your motion.",
                color = Color(0xFF9AA2B4),
                fontSize = 13.sp
            )
        }

        Button(
            onClick = onSettingsClick,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF252B39),
                contentColor = Color(0xFFE6E2F4)
            )
        ) {
            Text(text = "Settings", fontSize = 13.sp)
        }
    }
}

@Composable
private fun WallpaperCard(
    modifier: Modifier = Modifier,
    previewHeight: Dp,
    importedVideo: ImportedVideo?,
    playbackSpeed: Float,
    isApplied: Boolean,
    isImporting: Boolean,
    onApplyClick: (ImportedVideo) -> Unit,
    onImportClick: () -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1B202B))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "YOUR WALLPAPER",
                        color = Color(0xFF9AA2B4),
                        fontSize = 10.sp,
                        letterSpacing = 1.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "My Wallpaper",
                        color = Color(0xFFF3F1FA),
                        fontSize = 21.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                StatusPill(
                    text = if (isApplied) "Applied" else "Not applied",
                    color = if (isApplied) Color(0xFF24483B) else Color(0xFF343B4B),
                    textColor = if (isApplied) Color(0xFF9BE3C0) else Color(0xFFD5D9E5)
                )
            }

            if (importedVideo == null) {
                VideoPreviewPlaceholder(height = previewHeight)
            } else {
                VideoPreview(
                    file = importedVideo.storedFile,
                    speed = playbackSpeed,
                    height = previewHeight
                )
            }

            if (importedVideo == null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "No video selected",
                        color = Color(0xFFF3F1FA),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Import an MP4 video to start creating your live wallpaper.",
                        color = Color(0xFF9AA2B4),
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            } else {
                ImportedVideoDetails(video = importedVideo)

                Button(
                    onClick = { onApplyClick(importedVideo) },
                    enabled = !isImporting && !isApplied,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = if (isApplied) "Current Wallpaper" else "Set as Wallpaper",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (isImporting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Button(
                onClick = onImportClick,
                enabled = !isImporting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
                // Applying the video is the main action once there is one.
                colors = if (importedVideo == null) {
                    ButtonDefaults.buttonColors()
                } else {
                    ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF252B39),
                        contentColor = Color(0xFFE6E2F4)
                    )
                }
            ) {
                Text(
                    text = when {
                        isImporting -> "Importing..."
                        importedVideo == null -> "+   Import Video"
                        else -> "+   Import Another Video"
                    },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ImportedVideoDetails(video: ImportedVideo) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = video.displayName,
            color = Color(0xFFF3F1FA),
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "Imported • ${formatFileSize(video.sizeBytes)}",
            color = Color(0xFF9AA2B4),
            fontSize = 12.sp
        )
        Text(
            text = "Saved in MotionWall storage",
            color = Color(0xFF9AA2B4),
            fontSize = 11.sp
        )
    }
}

@Composable
private fun VideoPreviewPlaceholder(height: Dp) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(20.dp))
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF30344C),
                        Color(0xFF1B2638),
                        Color(0xFF171B28)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFB6A9FF).copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "▶",
                    color = Color(0xFFD1C8FF),
                    fontSize = 23.sp
                )
            }
            Text(
                text = "VIDEO PREVIEW",
                color = Color(0xFFE4E1F0),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.3.sp
            )
            Text(
                text = "Your video will appear here",
                color = Color(0xFFA3A9B9),
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun WallpaperStatusCard(
    modifier: Modifier = Modifier,
    activeWallpaper: ImportedVideo?
) {
    InfoCard(
        modifier = modifier,
        title = "Wallpaper status",
        value = if (activeWallpaper != null) "Active" else "Not applied",
        supportingText = activeWallpaper?.displayName ?: "No live wallpaper is active.",
        markerColor = if (activeWallpaper != null) Color(0xFF6FD3A2) else Color(0xFFE6B86B)
    )
}

@Composable
private fun LibraryInfoCard(
    modifier: Modifier = Modifier,
    videoCount: Int
) {
    InfoCard(
        modifier = modifier,
        title = "Video library",
        value = if (videoCount == 1) "1 video" else "$videoCount videos",
        supportingText = "Videos saved in MotionWall.",
        markerColor = Color(0xFFB6A9FF)
    )
}

@Composable
private fun InfoCard(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    supportingText: String,
    markerColor: Color
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1B202B))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(markerColor)
                )
                Text(
                    text = title,
                    color = Color(0xFFADB4C4),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Text(
                text = value,
                color = Color(0xFFF3F1FA),
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = supportingText,
                color = Color(0xFF9299AA),
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun StatusPill(
    text: String,
    color: Color,
    textColor: Color
) {
    Surface(color = color, shape = RoundedCornerShape(50)) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            color = textColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

internal fun formatFileSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"

    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.getDefault(), "%.1f KB", kb)

    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.getDefault(), "%.1f MB", mb)

    return String.format(Locale.getDefault(), "%.2f GB", mb / 1024.0)
}
