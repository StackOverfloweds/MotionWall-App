package com.example.motionwall

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.motionwall.data.DisplayMode
import com.example.motionwall.data.WallpaperSettings

/** Lets the user change how the wallpaper plays. Every change is applied immediately. */
@Composable
fun SettingsScreen(
    settings: WallpaperSettings,
    onSettingsChange: (WallpaperSettings) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 22.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 700.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                SettingsHeader(onBack = onBack)

                SettingsSection(title = "DISPLAY") {
                    Column(modifier = Modifier.selectableGroup()) {
                        DisplayModeRow(
                            title = "Fill screen",
                            description = "Covers the whole screen. The edges may be cropped.",
                            selected = settings.displayMode == DisplayMode.FILL,
                            onSelect = {
                                onSettingsChange(settings.copy(displayMode = DisplayMode.FILL))
                            }
                        )
                        DisplayModeRow(
                            title = "Show whole video",
                            description = "Nothing is cropped. Black bars may appear.",
                            selected = settings.displayMode == DisplayMode.FIT,
                            onSelect = {
                                onSettingsChange(settings.copy(displayMode = DisplayMode.FIT))
                            }
                        )
                    }
                }

                SettingsSection(title = "PLAYBACK SPEED") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WallpaperSettings.PLAYBACK_SPEEDS.forEach { speed ->
                            FilterChip(
                                selected = speed == settings.playbackSpeed,
                                onClick = {
                                    onSettingsChange(settings.copy(playbackSpeed = speed))
                                },
                                label = { Text(text = formatSpeed(speed)) }
                            )
                        }
                    }
                }

                SettingsSection(title = "BATTERY") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .toggleable(
                                value = settings.pauseInBatterySaver,
                                role = Role.Switch,
                                onValueChange = {
                                    onSettingsChange(settings.copy(pauseInBatterySaver = it))
                                }
                            )
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SettingText(
                            modifier = Modifier.weight(1f),
                            title = "Pause in Battery Saver",
                            description = "Shows a still image while Battery Saver is on."
                        )
                        // The whole row handles the click.
                        Switch(checked = settings.pauseInBatterySaver, onCheckedChange = null)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsHeader(onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Settings",
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 29.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.8).sp
        )
        Button(
            onClick = onBack,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF252B39),
                contentColor = Color(0xFFE6E2F4)
            )
        ) {
            Text(text = "Back", fontSize = 13.sp)
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1B202B))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                color = Color(0xFF9AA2B4),
                fontSize = 10.sp,
                letterSpacing = 1.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            content()
        }
    }
}

@Composable
private fun DisplayModeRow(
    title: String,
    description: String,
    selected: Boolean,
    onSelect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // The whole row handles the click, so the radio button only shows the state.
        RadioButton(selected = selected, onClick = null)
        SettingText(modifier = Modifier.weight(1f), title = title, description = description)
    }
}

@Composable
private fun SettingText(
    modifier: Modifier = Modifier,
    title: String,
    description: String
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            color = Color(0xFFF3F1FA),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = description,
            color = Color(0xFF9AA2B4),
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
    }
}

/** Formats 1.0 as "1x" and 0.75 as "0.75x". */
private fun formatSpeed(speed: Float): String = "${speed.toString().removeSuffix(".0")}x"
