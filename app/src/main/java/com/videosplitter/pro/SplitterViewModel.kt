package com.videosplitter.pro

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import com.videosplitter.pro.splitter.NamingConfig
import com.videosplitter.pro.util.MediaInfoExtractor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class AppTheme { SYSTEM, LIGHT, DARK }

data class UiState(
    val selectedVideoUri: Uri? = null,
    val selectedVideoName: String? = null,
    val videoDurationSec: Long? = null,
    val videoResolution: String? = null,
    val videoSizeMb: Double? = null,
    val outputFolderUri: Uri? = null,
    val clipDurationSec: Long = 60L,
    val namingConfig: NamingConfig = NamingConfig(),
    val isProcessing: Boolean = false,
    val progressPercent: Int = 0,
    val currentClip: Int = 0,
    val totalClips: Int = 0,
    val statusText: String = "",
    val currentFileName: String = "",
    val estimatedRemainingMs: Long = 0L,
    val isCompleted: Boolean = false,
    val clipsCreated: Int = 0,
    val createdClipUris: List<Uri> = emptyList(),
    val processingTimeMs: Long = 0L,
    val errorMessage: String? = null,
    val appTheme: AppTheme = AppTheme.SYSTEM
)

class SplitterViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    fun onVideoSelected(uri: Uri, context: Context) {
        val info = MediaInfoExtractor.extract(context, uri)
        val name = info?.displayName ?: getFileName(context, uri) ?: "Selected Video"
        _uiState.update {
            it.copy(
                selectedVideoUri = uri,
                selectedVideoName = name,
                videoDurationSec = info?.durationSec,
                videoResolution = info?.resolution,
                videoSizeMb = info?.sizeMb,
                namingConfig = it.namingConfig.copy(
                    baseName = NamingConfig.sanitizeFileName(
                        name.substringBeforeLast(".")
                    )
                )
            )
        }
    }

    fun onOutputFolderSelected(uri: Uri) {
        _uiState.update { it.copy(outputFolderUri = uri) }
    }

    fun updateClipDuration(seconds: Long) {
        _uiState.update { it.copy(clipDurationSec = seconds) }
    }

    fun updateNamingConfig(config: NamingConfig) {
        _uiState.update { it.copy(namingConfig = config) }
    }

    fun setTheme(theme: AppTheme) {
        _uiState.update { it.copy(appTheme = theme) }
    }

    fun setProcessing(processing: Boolean) {
        _uiState.update {
            it.copy(
                isProcessing = processing,
                isCompleted = false,
                errorMessage = null,
                progressPercent = 0,
                estimatedRemainingMs = 0L,
                createdClipUris = emptyList()
            )
        }
    }

    fun updateProgress(
        percent: Int,
        currentClip: Int,
        totalClips: Int,
        status: String,
        fileName: String,
        etaMs: Long
    ) {
        _uiState.update {
            it.copy(
                progressPercent = percent,
                currentClip = currentClip,
                totalClips = totalClips,
                statusText = status,
                currentFileName = fileName,
                estimatedRemainingMs = etaMs
            )
        }
    }

    fun onSplitFinished(
        success: Boolean,
        clipsCreated: Int,
        outputUris: List<Uri>,
        error: String?,
        timeMs: Long
    ) {
        _uiState.update {
            it.copy(
                isProcessing = false,
                isCompleted = success,
                clipsCreated = clipsCreated,
                createdClipUris = outputUris,
                processingTimeMs = timeMs,
                errorMessage = error,
                progressPercent = if (success) 100 else it.progressPercent
            )
        }
    }

    fun reset() {
        _uiState.update {
            UiState(
                namingConfig = it.namingConfig,
                appTheme = it.appTheme
            )
        }
    }

    private fun getFileName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex != -1 && cursor.moveToFirst()) {
                    cursor.getString(nameIndex)
                } else null
            }
        } catch (e: Exception) {
            null
        }
    }
}
