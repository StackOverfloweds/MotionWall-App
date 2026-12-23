package com.example.motionwall

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.motionwall.data.ImportedVideo
import com.example.motionwall.data.VideoLibrary
import com.example.motionwall.data.VideoStorageRepository
import com.example.motionwall.data.WallpaperSettings
import com.example.motionwall.data.WallpaperSettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Holds the dashboard state so it survives rotation and other configuration changes. */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    var library by mutableStateOf(VideoLibrary())
        private set
    var isImporting by mutableStateOf(false)
        private set
    var isWallpaperActive by mutableStateOf(false)
        private set
    /** True when the user still has to confirm the wallpaper on Android's own screen. */
    var needsSystemConfirmation by mutableStateOf(false)
        private set
    var settings by mutableStateOf(WallpaperSettingsRepository.load(application))
        private set
    var message by mutableStateOf<String?>(null)
        private set

    // Runs storage changes one at a time so an older result never replaces a newer one.
    private val storageMutex = Mutex()

    /** Reloads everything that may have changed while the app was in the background. */
    fun refresh() {
        viewModelScope.launch {
            updateLibrary(failureMessage = "Daftar video gagal dimuat.") {}
        }
    }

    fun importVideo(uri: Uri) {
        if (isImporting) return
        isImporting = true

        viewModelScope.launch {
            try {
                updateLibrary(
                    successMessage = "Video berhasil diimpor.",
                    failureMessage = "Video gagal diimpor. Silakan coba lagi."
                ) { context -> VideoStorageRepository.importVideo(context, uri) }
            } finally {
                isImporting = false
            }
        }
    }

    fun selectVideo(video: ImportedVideo) {
        viewModelScope.launch {
            updateLibrary(failureMessage = "Video gagal dipilih.") { context ->
                VideoStorageRepository.selectVideo(context, video)
            }
        }
    }

    fun deleteVideo(video: ImportedVideo) {
        viewModelScope.launch {
            updateLibrary(
                successMessage = "Video berhasil dihapus.",
                failureMessage = "Video gagal dihapus."
            ) { context -> VideoStorageRepository.deleteVideo(context, video) }
        }
    }

    /** Applies [video] at once if MotionWall is the current wallpaper, else asks the system. */
    fun applyWallpaper(video: ImportedVideo) {
        viewModelScope.launch {
            val applied = updateLibrary(failureMessage = "Wallpaper gagal diterapkan.") { context ->
                VideoStorageRepository.setWallpaperVideo(context, video)
            }
            if (!applied) return@launch

            if (isWallpaperActive) {
                message = "Wallpaper berhasil diganti."
            } else {
                needsSystemConfirmation = true
            }
        }
    }

    fun onSystemConfirmationOpened() {
        needsSystemConfirmation = false
    }

    /** Saves [newSettings]; a running wallpaper picks them up by itself. */
    fun updateSettings(newSettings: WallpaperSettings) {
        settings = newSettings
        WallpaperSettingsRepository.save(getApplication(), newSettings)
    }

    fun showMessage(text: String) {
        message = text
    }

    fun onMessageShown() {
        message = null
    }

    /**
     * Applies [change] on a background thread, then shows the resulting library.
     * Returns whether it succeeded.
     */
    private suspend fun updateLibrary(
        successMessage: String? = null,
        failureMessage: String,
        change: (Context) -> Unit
    ): Boolean = storageMutex.withLock {
        try {
            val context = getApplication<Application>()
            withContext(Dispatchers.IO) {
                change(context)
                VideoStorageRepository.loadLibrary(context) to isMotionWallActive(context)
            }.let { (newLibrary, active) ->
                library = newLibrary
                isWallpaperActive = active
            }
            if (successMessage != null) message = successMessage
            true
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            message = error.message ?: failureMessage
            false
        }
    }
}
