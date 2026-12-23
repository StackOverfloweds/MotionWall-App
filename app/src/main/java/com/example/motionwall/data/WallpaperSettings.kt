package com.example.motionwall.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

enum class DisplayMode {
    /** Covers the whole screen and crops the edges of the video. */
    FILL,

    /** Shows the whole video, with black bars where it does not match the screen. */
    FIT
}

data class WallpaperSettings(
    val displayMode: DisplayMode = DisplayMode.FILL,
    val playbackSpeed: Float = 1f,
    val pauseInBatterySaver: Boolean = false
) {
    companion object {
        val PLAYBACK_SPEEDS = listOf(0.5f, 0.75f, 1f, 1.5f, 2f)
    }
}

/** Stores how the wallpaper is played. Small enough to use on the main thread. */
object WallpaperSettingsRepository {

    private const val PREFERENCES_NAME = "wallpaper_settings"
    private const val KEY_DISPLAY_MODE = "display_mode"
    private const val KEY_PLAYBACK_SPEED = "playback_speed"
    private const val KEY_PAUSE_IN_BATTERY_SAVER = "pause_in_battery_saver"

    fun load(context: Context): WallpaperSettings {
        val preferences = preferences(context)
        val defaults = WallpaperSettings()
        val displayMode = preferences.getString(KEY_DISPLAY_MODE, null)
        val speed = preferences.getFloat(KEY_PLAYBACK_SPEED, defaults.playbackSpeed)

        // Unknown values can come from a backup made by another version of the app.
        return WallpaperSettings(
            displayMode = DisplayMode.entries.find { it.name == displayMode }
                ?: defaults.displayMode,
            playbackSpeed = speed.takeIf { it in WallpaperSettings.PLAYBACK_SPEEDS }
                ?: defaults.playbackSpeed,
            pauseInBatterySaver = preferences.getBoolean(
                KEY_PAUSE_IN_BATTERY_SAVER,
                defaults.pauseInBatterySaver
            )
        )
    }

    fun save(context: Context, settings: WallpaperSettings) {
        preferences(context).edit {
            putString(KEY_DISPLAY_MODE, settings.displayMode.name)
            putFloat(KEY_PLAYBACK_SPEED, settings.playbackSpeed)
            putBoolean(KEY_PAUSE_IN_BATTERY_SAVER, settings.pauseInBatterySaver)
        }
    }

    fun preferences(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
}
