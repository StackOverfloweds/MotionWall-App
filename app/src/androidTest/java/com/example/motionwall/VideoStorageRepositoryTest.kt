package com.example.motionwall

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.motionwall.data.VideoLibrary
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

        val restored = VideoStorageRepository.loadLibrary(context).selected

        assertEquals(imported, restored)
        assertArrayEquals(content, restored!!.storedFile.readBytes())
    }

    @Test
    fun emptyVideoIsRejectedWithoutLeavingFiles() {
        assertThrows(IOException::class.java) {
            VideoStorageRepository.importVideo(context, sourceUri(ByteArray(0)))
        }

        assertTrue(videoDirectory.listFiles().orEmpty().isEmpty())
        assertNull(VideoStorageRepository.loadLibrary(context).selected)
    }

    @Test
    fun interruptedCopiesAreRemovedOnLoad() {
        videoDirectory.mkdirs()
        val partial = File(videoDirectory, "video.mp4.part").apply { writeText("partial") }

        assertNull(VideoStorageRepository.loadLibrary(context).selected)
        assertFalse(partial.exists())
    }

    @Test
    fun missingFileIsNotRestored() {
        val imported = VideoStorageRepository.importVideo(context, sourceUri(byteArrayOf(1)))
        imported.storedFile.delete()

        assertNull(VideoStorageRepository.loadLibrary(context).selected)
    }

    @Test
    fun videosAreListedNewestFirst() {
        val older = importVideo(1)
        val newer = importVideo(2)
        older.storedFile.setLastModified(1_000_000)
        newer.storedFile.setLastModified(2_000_000)

        assertEquals(
            VideoLibrary(videos = listOf(newer, older), selected = newer),
            VideoStorageRepository.loadLibrary(context)
        )
    }

    @Test
    fun selectedVideoIsRemembered() {
        val first = importVideo(1)
        importVideo(2)

        VideoStorageRepository.selectVideo(context, first)

        assertEquals(first, VideoStorageRepository.loadLibrary(context).selected)
    }

    @Test
    fun deletedVideoCannotBeSelected() {
        val video = importVideo(1)
        VideoStorageRepository.deleteVideo(context, video)

        assertThrows(IOException::class.java) {
            VideoStorageRepository.selectVideo(context, video)
        }
    }

    @Test
    fun deletingSelectedVideoClearsSelection() {
        val kept = importVideo(1)
        val deleted = importVideo(2)

        VideoStorageRepository.deleteVideo(context, deleted)

        assertFalse(deleted.storedFile.exists())
        assertEquals(
            VideoLibrary(videos = listOf(kept), selected = null),
            VideoStorageRepository.loadLibrary(context)
        )
    }

    @Test
    fun deletingAnotherVideoKeepsSelection() {
        val deleted = importVideo(1)
        val selected = importVideo(2)

        VideoStorageRepository.deleteVideo(context, deleted)

        assertEquals(
            VideoLibrary(videos = listOf(selected), selected = selected),
            VideoStorageRepository.loadLibrary(context)
        )
    }

    @Test
    fun wallpaperStaysWhenAnotherVideoIsSelected() {
        val wallpaper = importVideo(1)
        VideoStorageRepository.setWallpaperVideo(context, wallpaper)
        val selected = importVideo(2)

        val library = VideoStorageRepository.loadLibrary(context)

        assertEquals(selected, library.selected)
        assertEquals(wallpaper, library.wallpaper)
        assertEquals(wallpaper.storedFile, VideoStorageRepository.findWallpaperFile(context))
    }

    @Test
    fun selectedVideoBecomesWallpaperWhenNoneWasApplied() {
        assertNull(VideoStorageRepository.findWallpaperFile(context))
        val selected = importVideo(1)

        assertEquals(selected.storedFile, VideoStorageRepository.findWallpaperFile(context))
        assertEquals(selected, VideoStorageRepository.loadLibrary(context).wallpaper)
    }

    @Test
    fun deletingWallpaperVideoClearsIt() {
        val video = importVideo(1)
        VideoStorageRepository.setWallpaperVideo(context, video)

        VideoStorageRepository.deleteVideo(context, video)

        assertNull(VideoStorageRepository.loadLibrary(context).wallpaper)
        assertNull(VideoStorageRepository.findWallpaperFile(context))
    }

    private fun importVideo(content: Byte) =
        VideoStorageRepository.importVideo(context, sourceUri(byteArrayOf(content)))

    private fun sourceUri(content: ByteArray): Uri =
        Uri.fromFile(File(testRoot, "source.mp4").apply { writeBytes(content) })
}
