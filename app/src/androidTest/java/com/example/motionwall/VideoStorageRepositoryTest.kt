package com.example.motionwall

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.motionwall.data.VideoStorageRepository
import java.io.File
import java.io.IOException
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VideoStorageRepositoryTest {

    private val appContext = InstrumentationRegistry.getInstrumentation().targetContext
    private val testRoot = File(appContext.cacheDir, "repository_test")

    // Redirects storage so the tests never touch videos imported by the user.
    private val context = object : ContextWrapper(appContext) {
        override fun getFilesDir(): File = testRoot

        override fun getSharedPreferences(name: String, mode: Int) =
            super.getSharedPreferences("test_$name", mode)
    }
    private val videoDirectory = File(testRoot, "videos")

    @Before
    fun setUp() {
        clear()
        testRoot.mkdirs()
    }

    @After
    fun clear() {
        testRoot.deleteRecursively()
        context.getSharedPreferences("imported_videos", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun importedVideoIsRestored() {
        val content = ByteArray(100_000) { it.toByte() }
        val imported = VideoStorageRepository.importVideo(context, sourceUri(content))

        val restored = VideoStorageRepository.loadSelectedVideo(context)

        assertEquals(imported, restored)
        assertArrayEquals(content, restored!!.storedFile.readBytes())
    }

    @Test
    fun emptyVideoIsRejectedWithoutLeavingFiles() {
        assertThrows(IOException::class.java) {
            VideoStorageRepository.importVideo(context, sourceUri(ByteArray(0)))
        }

        assertTrue(videoDirectory.listFiles().orEmpty().isEmpty())
        assertNull(VideoStorageRepository.loadSelectedVideo(context))
    }

    @Test
    fun interruptedCopiesAreRemovedOnLoad() {
        videoDirectory.mkdirs()
        val partial = File(videoDirectory, "video.mp4.part").apply { writeText("partial") }

        assertNull(VideoStorageRepository.loadSelectedVideo(context))
        assertFalse(partial.exists())
    }

    @Test
    fun missingFileIsNotRestored() {
        val imported = VideoStorageRepository.importVideo(context, sourceUri(byteArrayOf(1)))
        imported.storedFile.delete()

        assertNull(VideoStorageRepository.loadSelectedVideo(context))
    }

    private fun sourceUri(content: ByteArray): Uri =
        Uri.fromFile(File(testRoot, "source.mp4").apply { writeBytes(content) })
}
