package com.videosplitter.pro.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    when {
        uiState.isProcessing -> {
            BackHandler(enabled = true) {
                // Prevent accidental back exit while exporting; user can tap Cancel
            }
            ProcessingScreen(
                percent = uiState.progressPercent,
                currentClip = uiState.currentClip,
                totalClips = uiState.totalClips,
                status = uiState.statusText,
                currentFileName = uiState.currentFileName,
                estimatedRemainingMs = uiState.estimatedRemainingMs,
                audioOnly = uiState.audioOnly,
                videoAspectRatio = uiState.videoAspectRatio,
                onCancel = onCancel
            )
        }

        uiState.isCompleted || uiState.errorMessage != null -> {
            BackHandler(enabled = true) {
                if (uiState.isCompleted) {
                    viewModel.resetForAnotherVideo()
                } else {
                    viewModel.dismissError()
                }
            }
            CompletionScreen(
                success = uiState.isCompleted,
                clipsCreated = uiState.clipsCreated,
                exportedClips = uiState.exportedClips,
                outputFolderDisplay = uiState.completedFolderDisplay,
                processingTimeMs = uiState.processingTimeMs,
                errorMessage = uiState.errorMessage,
                audioOnly = uiState.audioOnly,
                onOpenFolder = {
                    IntentHelpers.openOutputLocation(
                        context = context,
                        folderUri = uiState.outputFolderUri,
                        isAudioOnly = uiState.audioOnly
                    )
                },
                onShareAllInOrder = {
                    IntentHelpers.shareClipsInOrder(
                        context = context,
                        clipUris = uiState.createdClipUris,
                        isAudioOnly = uiState.audioOnly
                    )
                },
                onShareSingleClip = { uri ->
                    IntentHelpers.shareClipsInOrder(
                        context = context,
                        clipUris = listOf(uri),
                        isAudioOnly = uiState.audioOnly
                    )
                },
                onOpenClipExternally = { uri ->
                    IntentHelpers.openClipExternally(
                        context = context,
                        clipUri = uri,
                        isAudioOnly = uiState.audioOnly
                    )
                },
                onSplitAnother = {
                    if (uiState.isCompleted) {
                        viewModel.resetForAnotherVideo()
                    } else {
                        viewModel.dismissError()
                    }
                }
            )
        }

        else -> {
            MainScreen(
                uiState = uiState,
                onSelectVideo = onSelectVideo,
                onSelectFolder = onSelectFolder,
                onClearCustomFolder = { viewModel.clearCustomOutputFolder() },
                onModeChange = { viewModel.selectSplitMode(it) },
                onSocialPresetChange = { viewModel.selectSocialPreset(it) },
                onCustomDurationChange = { h, m, s -> viewModel.updateCustomDuration(h, m, s) },
                onAddCustomTimeRange = { viewModel.addCustomTimeRange() },
                onUpdateCustomTimeRange = { id, start, end -> viewModel.updateCustomTimeRange(id, start, end) },
                onRemoveCustomTimeRange = { id -> viewModel.removeCustomTimeRange(id) },
                onUpdateCustomRangeSubSplit = { enabled, sec -> viewModel.updateCustomRangeSubSplit(enabled, sec) },
                onTargetPartsChange = { viewModel.updateTargetParts(it) },
                onMaxFileSizeChange = { viewModel.updateMaxFileSizeMb(it) },
                onAspectRatioChange = { viewModel.selectVideoAspectRatio(it) },
                onScrubberChange = { viewModel.updateScrubberPosition(it) },
                onAddSplitMarker = { viewModel.addSplitMarkerAtScrubber() },
                onRemoveSplitMarker = { viewModel.removeSplitMarker(it) },
                onClearSplitMarkers = { viewModel.clearAllSplitMarkers() },
                onToggleSegmentIncluded = { viewModel.toggleSegmentIncluded(it) },
                onAudioOnlyChange = { viewModel.setAudioOnly(it) },
                onNamingConfigChange = { viewModel.updateNamingConfig(it) },
                onApplyProfile = { viewModel.applyProfile(it) },
                onSaveProfile = { viewModel.saveCurrentProfile(it) },
                onDeleteProfile = { viewModel.deleteProfile(it) },
                onThemeChange = { viewModel.setTheme(it) },
                onStart = onStartSplitting
            )
        }
    }
}
