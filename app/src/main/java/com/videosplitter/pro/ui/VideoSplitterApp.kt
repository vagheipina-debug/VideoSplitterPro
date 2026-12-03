package com.videosplitter.pro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import com.videosplitter.pro.SplitterViewModel
import com.videosplitter.pro.ui.screens.CompletionScreen
import com.videosplitter.pro.ui.screens.MainScreen
import com.videosplitter.pro.ui.screens.ProcessingScreen
import com.videosplitter.pro.util.IntentHelpers

@Composable
fun VideoSplitterApp(
    viewModel: SplitterViewModel,
    onSelectVideo: () -> Unit,
    onSelectFolder: () -> Unit,
    onStartSplitting: () -> Unit,
    onCancel: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    when {
        uiState.isProcessing -> {
            ProcessingScreen(
                percent = uiState.progressPercent,
                currentClip = uiState.currentClip,
                totalClips = uiState.totalClips,
                status = uiState.statusText,
                currentFileName = uiState.currentFileName,
                estimatedRemainingMs = uiState.estimatedRemainingMs,
                onCancel = onCancel
            )
        }

        uiState.isCompleted || uiState.errorMessage != null -> {
            CompletionScreen(
                success = uiState.isCompleted,
                clipsCreated = uiState.clipsCreated,
                processingTimeMs = uiState.processingTimeMs,
                errorMessage = uiState.errorMessage,
                onOpenFolder = {
                    IntentHelpers.openOutputFolder(context, uiState.outputFolderUri)
                },
                onShare = {
                    if (uiState.createdClipUris.isNotEmpty()) {
                        IntentHelpers.shareClips(context, uiState.createdClipUris)
                    } else {
                        IntentHelpers.shareFromFolder(context, uiState.outputFolderUri)
                    }
                },
                onSplitAnother = { viewModel.reset() }
            )
        }

        else -> {
            MainScreen(
                uiState = uiState,
                onSelectVideo = onSelectVideo,
                onSelectFolder = onSelectFolder,
                onClipDurationChange = { viewModel.updateClipDuration(it) },
                onNamingConfigChange = { viewModel.updateNamingConfig(it) },
                onThemeChange = { viewModel.setTheme(it) },
                onStart = onStartSplitting
            )
        }
    }
}
