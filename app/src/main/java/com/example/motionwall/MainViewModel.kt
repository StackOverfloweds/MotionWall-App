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
    var message by mutableStateOf<String?>(null)
        private set

    // Runs storage changes one at a time so an older result never replaces a newer one.
    private val storageMutex = Mutex()

    init {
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

    fun showMessage(text: String) {
        message = text
    }

    fun onMessageShown() {
        message = null
    }

    /** Applies [change] on a background thread, then shows the resulting library. */
    private suspend fun updateLibrary(
        successMessage: String? = null,
        failureMessage: String,
        change: (Context) -> Unit
    ) = storageMutex.withLock {
        try {
            library = withContext(Dispatchers.IO) {
                val context = getApplication<Application>()
                change(context)
                VideoStorageRepository.loadLibrary(context)
            }
            if (successMessage != null) message = successMessage
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            message = error.message ?: failureMessage
        }
    }
}
