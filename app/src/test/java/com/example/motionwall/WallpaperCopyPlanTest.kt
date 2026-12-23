package com.example.motionwall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperCopyPlanTest {
    private val video4k = VideoTraits(width = 3840, height = 2160)

    @Test
    fun largeVideoIsReducedToTheScreen() {
        assertEquals(CopySize(3200, 2136), planWallpaperCopy(video4k, 3200, 2136, crop = true))
        assertEquals(CopySize(3200, 2136), planWallpaperCopy(video4k, 3200, 2136, crop = false))
        assertEquals(CopySize(972, 2160), planWallpaperCopy(video4k, 1080, 2400, crop = true))
    }

    @Test
    fun smallVideoIsNotEnlarged() {
        val video = VideoTraits(width = 1280, height = 720)
        assertEquals(CopySize(1280, 854), planWallpaperCopy(video, 3200, 2136, crop = false))
    }

    @Test
    fun cheapVideoNeedsNoCopy() {
        val video = VideoTraits(width = 1080, height = 2400)
        assertNull(planWallpaperCopy(video, 1080, 2400, crop = true))
        assertNull(planWallpaperCopy(video, 1080, 2400, crop = false))
    }

    @Test
    fun sidewaysVideoNeedsACopy() {
        val video = VideoTraits(width = 1080, height = 2400, isRotated = true)
        assertFalse(canShowDirectly(video, 1080, 2400, crop = true))
        assertEquals(CopySize(1080, 2400), planWallpaperCopy(video, 1080, 2400, crop = true))
    }

    @Test
    fun blackBarsNeedACopy() {
        val video = VideoTraits(width = 1920, height = 1080)
        assertTrue(canShowDirectly(video, 1080, 2400, crop = true))
        assertFalse(canShowDirectly(video, 1080, 2400, crop = false))
    }

    @Test
    fun unreadableVideoNeedsNoCopy() {
        assertNull(planWallpaperCopy(VideoTraits(), 1080, 2400, crop = true))
    }
}
