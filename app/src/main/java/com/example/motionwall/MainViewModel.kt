package com.example.motionwall

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.motionwall.data.ImportedVideo
import com.example.motionwall.data.VideoStorageRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Holds the dashboard state so it survives rotation and other configuration changes. */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    var importedVideo by mutableStateOf<ImportedVideo?>(null)
        private set
    var isImporting by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    init {
        viewModelScope.launch {
            val restored = withContext(Dispatchers.IO) {
                VideoStorageRepository.loadSelectedVideo(getApplication())
            }
            // An import may have finished while the saved video was loading.
            if (importedVideo == null) importedVideo = restored
        }
    }

    fun importVideo(uri: Uri) {
        if (isImporting) return
        isImporting = true

        viewModelScope.launch {
            try {
                importedVideo = withContext(Dispatchers.IO) {
                    VideoStorageRepository.importVideo(getApplication(), uri)
                }
                message = "Video berhasil diimpor."
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                message = error.message ?: "Video gagal diimpor. Silakan coba lagi."
            } finally {
                isImporting = false
            }
        }
    }

    fun showMessage(text: String) {
        message = text
    }

    fun onMessageShown() {
        message = null
    }
}
