package com.example.motionwall

import android.app.Activity
import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build

/** Tells whether MotionWall is the live wallpaper of the home screen or the lock screen. */
fun isMotionWallActive(context: Context): Boolean {
    val manager = WallpaperManager.getInstance(context)
    if (manager.wallpaperInfo?.packageName == context.packageName) return true

    return Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
        manager.getWallpaperInfo(WallpaperManager.FLAG_LOCK)?.packageName == context.packageName
}

/**
 * Opens Android's screen where the user confirms the live wallpaper; apps cannot skip it.
 * Returns false if the device has no such screen.
 */
fun openWallpaperConfirmation(activity: Activity): Boolean {
    val confirmation = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
        WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
        ComponentName(activity, VideoWallpaperService::class.java)
    )
    // Some devices only offer the list of all live wallpapers.
    val chooser = Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)

    return listOf(confirmation, chooser).any { intent ->
        try {
            activity.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}
