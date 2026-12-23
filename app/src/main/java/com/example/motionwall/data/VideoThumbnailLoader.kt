package com.example.motionwall.data

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.LruCache
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object VideoThumbnailLoader {

    private const val MAX_SIZE_PX = 256
    private const val CACHE_SIZE_BYTES = 8 * 1024 * 1024

    // Stored files never change, so their path is enough to recognize them.
    private val cache = object : LruCache<String, Bitmap>(CACHE_SIZE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    // Each load opens a video decoder, so a long library must not start them all at once.
    private val dispatcher = Dispatchers.IO.limitedParallelism(2)

    /** Returns a frame from the start of [file], or null if the video cannot be read. */
    suspend fun load(file: File): Bitmap? =
        cache.get(file.path) ?: decode(file)?.also { cache.put(file.path, it) }

    private suspend fun decode(file: File): Bitmap? = withContext(dispatcher) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.path)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    0,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    MAX_SIZE_PX,
                    MAX_SIZE_PX
                )
            } else {
                retriever.getFrameAtTime(0)
            }
        } catch (_: RuntimeException) {
            // Thrown for damaged or unsupported files.
            null
        } finally {
            retriever.release()
        }
    }
}
