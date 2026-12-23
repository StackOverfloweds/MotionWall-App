package com.example.motionwall

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The size in pixels of a copy that has the shape of the screen. */
data class CopySize(val width: Int, val height: Int)

/**
 * Tells whether the system can show the video without help from the GPU. It can crop, but it
 * cannot add black bars, and it distorts videos that are stored sideways.
 */
fun canShowDirectly(video: VideoTraits, screenWidth: Int, screenHeight: Int, crop: Boolean) =
    !video.isRotated && (crop || hasSameShape(video, screenWidth, screenHeight))

/**
 * Returns the size of the copy that is cheaper to play than [video], or null when the video itself
 * is already cheap enough. The copy never enlarges the video, since the screen does that for free.
 */
fun planWallpaperCopy(
    video: VideoTraits,
    screenWidth: Int,
    screenHeight: Int,
    crop: Boolean
): CopySize? {
    if (min(video.width, video.height) <= 0 || min(screenWidth, screenHeight) <= 0) return null

    val scaleX = screenWidth.toFloat() / video.width
    val scaleY = screenHeight.toFloat() / video.height
    val enlargement = max(1f, if (crop) max(scaleX, scaleY) else min(scaleX, scaleY))
    val size = CopySize(
        toEven(screenWidth / enlargement),
        toEven(screenHeight / enlargement)
    )

    val videoPixels = video.width.toLong() * video.height
    val copyPixels = size.width.toLong() * size.height
    val isTooLarge = videoPixels > copyPixels * WORTHWHILE_REDUCTION
    return size.takeIf {
        isTooLarge || !canShowDirectly(video, screenWidth, screenHeight, crop)
    }
}

private fun hasSameShape(video: VideoTraits, screenWidth: Int, screenHeight: Int): Boolean {
    if (video.height <= 0 || screenHeight <= 0) return false
    val videoShape = video.width.toFloat() / video.height
    val screenShape = screenWidth.toFloat() / screenHeight
    return abs(videoShape / screenShape - 1f) < 0.01f
}

// Video encoders only accept even sizes.
private fun toEven(value: Float) = max(2, (value / 2).roundToInt() * 2)

private const val WORTHWHILE_REDUCTION = 1.1f
