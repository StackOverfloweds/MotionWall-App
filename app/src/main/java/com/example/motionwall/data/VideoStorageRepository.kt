package com.example.motionwall.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.edit
import java.io.File
import java.io.IOException
import java.util.UUID

data class ImportedVideo(
    val displayName: String,
    val storedFile: File,
    val sizeBytes: Long
)

/**
 * All imported videos, newest first. [selected] is shown in the preview; [wallpaper] is the
 * one the live wallpaper plays. They differ while the user looks at other videos.
 */
data class VideoLibrary(
    val videos: List<ImportedVideo> = emptyList(),
    val selected: ImportedVideo? = null,
    val wallpaper: ImportedVideo? = null
)

object VideoStorageRepository {

    // Both names are excluded from cloud backup in res/xml; keep them in sync.
    private const val VIDEO_DIRECTORY = "videos"
    private const val PREFERENCES_NAME = "imported_videos"

    private const val KEY_SELECTED_FILE = "selected_file"
    private const val KEY_WALLPAPER_FILE = "wallpaper_file"
    private const val KEY_DISPLAY_NAME_PREFIX = "display_name:"
    private const val PARTIAL_SUFFIX = ".part"

    /**
     * Copies a user-selected MP4 document into MotionWall's private app storage.
     * The imported video becomes the selected video and is restored on the next launch.
     * Call this method on a background thread.
     */
    @Synchronized
    @Throws(IOException::class, IllegalArgumentException::class)
    fun importVideo(context: Context, uri: Uri): ImportedVideo {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri)
        val displayName = queryDisplayName(context, uri)
        val hasMp4Extension = displayName.endsWith(".mp4", ignoreCase = true)

        require(mimeType == "video/mp4" || hasMp4Extension) {
            "File yang dipilih bukan video MP4."
        }

        val safeName = sanitizeFileName(displayName)
        val videoDirectory = videoDirectory(context)

        if (!videoDirectory.exists() && !videoDirectory.mkdirs()) {
            throw IOException("Tidak dapat membuat folder penyimpanan video.")
        }

        val destination = File(
            videoDirectory,
            "${UUID.randomUUID()}_$safeName"
        )

        // Copy to a temporary name so an interrupted import never looks like a complete video.
        val partialFile = File(videoDirectory, destination.name + PARTIAL_SUFFIX)

        try {
            val input = resolver.openInputStream(uri)
                ?: throw IOException("Tidak dapat membaca file yang dipilih.")

            input.use { inputStream ->
                partialFile.outputStream().use { outputStream ->
                    inputStream.copyTo(outputStream)
                }
            }

            if (partialFile.length() == 0L || !partialFile.renameTo(destination)) {
                throw IOException("File video kosong atau gagal disalin.")
            }

            preferences(context).edit {
                putString(KEY_DISPLAY_NAME_PREFIX + destination.name, displayName)
                putString(KEY_SELECTED_FILE, destination.name)
            }

            return ImportedVideo(
                displayName = displayName,
                storedFile = destination,
                sizeBytes = destination.length()
            )
        } catch (error: Exception) {
            partialFile.delete()
            destination.delete()
            throw error
        }
    }

    /** Lists the imported videos. Call this method on a background thread. */
    @Synchronized
    fun loadLibrary(context: Context): VideoLibrary {
        deletePartialFiles(context)

        val preferences = preferences(context)
        val videos = videoDirectory(context)
            .listFiles { file -> file.isFile }
            .orEmpty()
            .sortedByDescending { it.lastModified() }
            .map { file ->
                ImportedVideo(
                    displayName = preferences.getString(KEY_DISPLAY_NAME_PREFIX + file.name, null)
                        ?: file.name,
                    storedFile = file,
                    sizeBytes = file.length()
                )
            }
        val selectedName = preferences.getString(KEY_SELECTED_FILE, null)
        val wallpaperName = preferences.getString(KEY_WALLPAPER_FILE, null)

        return VideoLibrary(
            videos = videos,
            selected = videos.find { it.storedFile.name == selectedName },
            wallpaper = videos.find { it.storedFile.name == wallpaperName }
        )
    }

    /** Remembers [video] as the selected one. Call this method on a background thread. */
    @Synchronized
    @Throws(IOException::class)
    fun selectVideo(context: Context, video: ImportedVideo) {
        if (!video.storedFile.isFile) throw IOException("File video tidak ditemukan.")

        preferences(context).edit { putString(KEY_SELECTED_FILE, video.storedFile.name) }
    }

    /** Makes the live wallpaper play [video]. Call this method on a background thread. */
    @Synchronized
    @Throws(IOException::class)
    fun setWallpaperVideo(context: Context, video: ImportedVideo) {
        if (!video.storedFile.isFile) throw IOException("File video tidak ditemukan.")

        preferences(context).edit { putString(KEY_WALLPAPER_FILE, video.storedFile.name) }
    }

    /**
     * Returns the file the live wallpaper should play, or null if there is none. When the
     * wallpaper was started from the system settings before a video was applied, the selected
     * video becomes the wallpaper.
     *
     * Not synchronized: the wallpaper calls this on the main thread, which must not wait for
     * a long import.
     */
    fun findWallpaperFile(context: Context): File? {
        val preferences = preferences(context)
        val directory = videoDirectory(context)

        preferences.getString(KEY_WALLPAPER_FILE, null)
            ?.let { File(directory, it) }
            ?.takeIf { it.isFile }
            ?.let { return it }

        val selected = preferences.getString(KEY_SELECTED_FILE, null)
            ?.let { File(directory, it) }
            ?.takeIf { it.isFile }
            ?: return null
        preferences.edit { putString(KEY_WALLPAPER_FILE, selected.name) }
        return selected
    }

    /** Tells whether a change of preference [key] means the wallpaper plays another video. */
    fun isWallpaperKey(key: String?) = key == KEY_WALLPAPER_FILE

    /**
     * Deletes MotionWall's copy of [video]. If it was selected, no video is selected afterwards.
     * Call this method on a background thread.
     */
    @Synchronized
    @Throws(IOException::class)
    fun deleteVideo(context: Context, video: ImportedVideo) {
        val file = video.storedFile
        if (!file.delete() && file.exists()) throw IOException("Video gagal dihapus.")

        val preferences = preferences(context)
        preferences.edit {
            remove(KEY_DISPLAY_NAME_PREFIX + file.name)
            if (preferences.getString(KEY_SELECTED_FILE, null) == file.name) {
                remove(KEY_SELECTED_FILE)
            }
            if (preferences.getString(KEY_WALLPAPER_FILE, null) == file.name) {
                remove(KEY_WALLPAPER_FILE)
            }
        }
    }

    /** Removes copies left behind when the app process was killed during an import. */
    private fun deletePartialFiles(context: Context) {
        videoDirectory(context)
            .listFiles { file -> file.name.endsWith(PARTIAL_SUFFIX) }
            ?.forEach { it.delete() }
    }

    private fun videoDirectory(context: Context) = File(context.filesDir, VIDEO_DIRECTORY)

    fun preferences(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    private fun queryDisplayName(context: Context, uri: Uri): String {
        val projection = arrayOf(OpenableColumns.DISPLAY_NAME)

        context.contentResolver.query(
            uri,
            projection,
            null,
            null,
            null
        )?.use { cursor ->
            val nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameColumn >= 0 && cursor.moveToFirst()) {
                cursor.getString(nameColumn)?.let { name ->
                    if (name.isNotBlank()) return name
                }
            }
        }

        return "imported_video.mp4"
    }

    private fun sanitizeFileName(name: String): String {
        val sanitized = name
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .take(100)

        return sanitized.ifBlank { "imported_video.mp4" }
    }
}
