package com.example.motionwall

import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.motionwall.data.DisplayMode
import com.example.motionwall.data.WallpaperSettings
import com.example.motionwall.data.WallpaperSettingsRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WallpaperSettingsRepositoryTest {

    // Redirects storage so the tests never change the user's settings.
    private val context = object : ContextWrapper(
        InstrumentationRegistry.getInstrumentation().targetContext
    ) {
        override fun getSharedPreferences(name: String, mode: Int) =
            super.getSharedPreferences("test_$name", mode)
    }

    @Before
    @After
    fun clear() {
        WallpaperSettingsRepository.preferences(context).edit().clear().commit()
    }

    @Test
    fun defaultsAreUsedBeforeAnythingIsSaved() {
        assertEquals(WallpaperSettings(), WallpaperSettingsRepository.load(context))
    }

    @Test
    fun savedSettingsAreRestored() {
        val settings = WallpaperSettings(
            displayMode = DisplayMode.FIT,
            playbackSpeed = 0.75f,
            pauseInBatterySaver = true
        )

        WallpaperSettingsRepository.save(context, settings)

        assertEquals(settings, WallpaperSettingsRepository.load(context))
    }

    @Test
    fun unknownValuesFallBackToDefaults() {
        WallpaperSettingsRepository.preferences(context).edit()
            .putString("display_mode", "UNKNOWN")
            .putFloat("playback_speed", 0f)
            .commit()

        assertEquals(WallpaperSettings(), WallpaperSettingsRepository.load(context))
    }
}
