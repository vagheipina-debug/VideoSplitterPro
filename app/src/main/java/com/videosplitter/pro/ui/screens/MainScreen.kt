package com.videosplitter.pro.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.videosplitter.pro.AppTheme
import com.videosplitter.pro.UiState
import com.videosplitter.pro.data.SavedSplitProfile
import com.videosplitter.pro.splitter.NamingConfig
import com.videosplitter.pro.splitter.SocialPreset
import com.videosplitter.pro.splitter.SplitMode
import com.videosplitter.pro.splitter.VideoAspectRatio
import com.videosplitter.pro.ui.NamingSettingsSection
import com.videosplitter.pro.ui.components.SavedProfilesSection
import com.videosplitter.pro.ui.components.SplitModePanel
import com.videosplitter.pro.ui.components.VideoFormatSection
import com.videosplitter.pro.ui.theme.MonoFontFamily
import com.videosplitter.pro.util.StorageHelper
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    uiState: UiState,
    onSelectVideo: () -> Unit,
    onSelectFolder: () -> Unit,
    onClearCustomFolder: () -> Unit,
    onModeChange: (SplitMode) -> Unit,
    onSocialPresetChange: (SocialPreset) -> Unit,
    onCustomDurationChange: (Int, Int, Int) -> Unit,
    onAddCustomTimeRange: () -> Unit,
    onUpdateCustomTimeRange: (String, Long, Long) -> Unit,
    onRemoveCustomTimeRange: (String) -> Unit,
    onUpdateCustomRangeSubSplit: (Boolean, Long) -> Unit,
    onTargetPartsChange: (Int) -> Unit,
    onMaxFileSizeChange: (Double) -> Unit,
    onAspectRatioChange: (VideoAspectRatio) -> Unit,
    onScrubberChange: (Long) -> Unit,
    onAddSplitMarker: () -> Unit,
    onRemoveSplitMarker: (Long) -> Unit,
    onClearSplitMarkers: () -> Unit,
    onToggleSegmentIncluded: (Int) -> Unit,
    onAudioOnlyChange: (Boolean) -> Unit,
    onNamingConfigChange: (NamingConfig) -> Unit,
    onApplyProfile: (SavedSplitProfile) -> Unit,
    onSaveProfile: (String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onThemeChange: (AppTheme) -> Unit,
    onStart: () -> Unit
) {
    val scrollState = rememberScrollState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Video Splitter Pro",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            color = if (!uiState.audioOnly && uiState.videoAspectRatio != VideoAspectRatio.ORIGINAL) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Bolt,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp),
                                    tint = if (!uiState.audioOnly && uiState.videoAspectRatio != VideoAspectRatio.ORIGINAL) {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    }
                                )
                                Text(
                                    text = if (!uiState.audioOnly && uiState.videoAspectRatio != VideoAspectRatio.ORIGINAL) {
                                        uiState.videoAspectRatio.shortLabel.uppercase()
                                    } else {
                                        "LOSSLESS"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (!uiState.audioOnly && uiState.videoAspectRatio != VideoAspectRatio.ORIGINAL) {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    }
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                actions = {
                    var expanded by remember { mutableStateOf(false) }

                    IconButton(
                        onClick = { expanded = true },
                        modifier = Modifier.testTag("theme_menu_button")
                    ) {
                        Icon(Icons.Default.Brightness6, contentDescription = "Switch Theme")
                    }

                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        DropdownMenuItem(
                            text = { Text("System Theme") },
                            onClick = {
                                onThemeChange(AppTheme.SYSTEM)
                                expanded = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Light Theme") },
                            onClick = {
                                onThemeChange(AppTheme.LIGHT)
                                expanded = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Dark Theme") },
                            onClick = {
                                onThemeChange(AppTheme.DARK)
                                expanded = false
                            }
                        )
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 8.dp,
                shadowElevation = 10.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (uiState.storageWarning != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = uiState.storageWarning,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onStart,
                        enabled = uiState.canStart,
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("split_video_button")
                    ) {
                        Icon(
                            imageVector = if (uiState.audioOnly) Icons.Default.GraphicEq else Icons.Default.ContentCut,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(10.dp))
                        val ratioSuffix = if (!uiState.audioOnly && uiState.videoAspectRatio != VideoAspectRatio.ORIGINAL) {
                            " • ${uiState.videoAspectRatio.shortLabel}"
                        } else ""
                        val label = when {
                            uiState.selectedVideoUri == null -> "Select a Video to Split"
                            uiState.audioOnly && uiState.outputEstimate.clipCount > 0 ->
                                "Split Audio (${uiState.outputEstimate.clipCount} M4A Clips)"
                            uiState.outputEstimate.clipCount > 0 ->
                                "Split Video (${uiState.outputEstimate.clipCount} Clips$ratioSuffix)"
                            else -> "Split Video"
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Source Video Card
                VideoSourceCard(
                    uiState = uiState,
                    onSelectVideo = onSelectVideo
                )

                // 2. Saved Split Profiles
                SavedProfilesSection(
                    profiles = uiState.savedProfiles,
                    activeProfileId = uiState.activeProfileId,
                    onApplyProfile = onApplyProfile,
                    onSaveProfile = onSaveProfile,
                    onDeleteProfile = onDeleteProfile
                )

                // 3. Splitting Modes (Social, Duration, Time Range, By Parts, Max Size, Multi-Trim)
                SplitModePanel(
                    uiState = uiState,
                    onModeChange = onModeChange,
                    onSocialPresetChange = onSocialPresetChange,
                    onCustomDurationChange = onCustomDurationChange,
                    onAddCustomTimeRange = onAddCustomTimeRange,
                    onUpdateCustomTimeRange = onUpdateCustomTimeRange,
                    onRemoveCustomTimeRange = onRemoveCustomTimeRange,
                    onUpdateCustomRangeSubSplit = onUpdateCustomRangeSubSplit,
                    onTargetPartsChange = onTargetPartsChange,
                    onMaxFileSizeChange = onMaxFileSizeChange,
                    onScrubberChange = onScrubberChange,
                    onAddSplitMarker = onAddSplitMarker,
                    onRemoveSplitMarker = onRemoveSplitMarker,
                    onClearSplitMarkers = onClearSplitMarkers,
                    onToggleSegmentIncluded = onToggleSegmentIncluded
                )

                // 4. Video Format / Aspect Ratio (9:16 Fill, 9:16 Fit, 1:1, 16:9, Original)
                VideoFormatSection(
                    selectedRatio = uiState.videoAspectRatio,
                    audioOnly = uiState.audioOnly,
                    previewThumbnail = uiState.scrubberThumbnail,
                    onSelectRatio = onAspectRatioChange
                )

                // 5. Scoped Storage Gallery / Output Destination Card
                OutputDestinationCard(
                    uiState = uiState,
                    onSelectFolder = onSelectFolder,
                    onClearCustomFolder = onClearCustomFolder
                )

                // 6. Naming, Audio-Only & Live Output Summary Card
                NamingSettingsSection(
                    originalVideoName = uiState.selectedVideoName,
                    namingConfig = uiState.namingConfig,
                    audioOnly = uiState.audioOnly,
                    videoHasAudio = uiState.videoHasAudio,
                    outputEstimate = uiState.outputEstimate,
                    onAudioOnlyChange = onAudioOnlyChange,
                    onConfigChange = onNamingConfigChange
                )

                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun VideoSourceCard(
    uiState: UiState,
    onSelectVideo: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("video_source_card"),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.VideoFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Source Video",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (uiState.availableStorageBytes > 0L) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Storage,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${StorageHelper.formatBytes(uiState.availableStorageBytes)} free",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (uiState.selectedVideoName != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 80.dp, height = 54.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            if (uiState.scrubberThumbnail != null) {
                                Image(
                                    bitmap = uiState.scrubberThumbnail.asImageBitmap(),
                                    contentDescription = "Selected video thumbnail",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.VideoFile,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = uiState.selectedVideoName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val metaParts = buildList {
                                if (uiState.videoDurationMs > 0L) add(StorageHelper.formatDurationMs(uiState.videoDurationMs))
                                uiState.videoResolution?.let { add(it) }
                                uiState.videoSizeMb?.let { add(String.format(Locale.US, "%.1f MB", it)) }
                            }
                            Text(
                                text = metaParts.joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            FilledTonalButton(
                onClick = onSelectVideo,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("select_video_button")
            ) {
                Icon(Icons.Default.VideoFile, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (uiState.selectedVideoName != null) "Change Video" else "Choose Video from Device")
            }
        }
    }
}

@Composable
private fun OutputDestinationCard(
    uiState: UiState,
    onSelectFolder: () -> Unit,
    onClearCustomFolder: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("output_destination_card"),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (uiState.outputFolderUri == null) Icons.Default.PhotoLibrary else Icons.Default.FolderOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = "Output & Live Gallery Sync",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = uiState.displayOutputFolder,
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = MonoFontFamily,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (uiState.outputFolderUri == null) {
                            "Clips sync immediately to your Gallery via Scoped Storage as each part finishes."
                        } else {
                            "Saving directly to your chosen custom folder."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onSelectFolder,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("select_folder_button")
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (uiState.outputFolderUri != null) "Change Folder" else "Custom Folder (Optional)")
                }

                if (uiState.outputFolderUri != null) {
                    TextButton(
                        onClick = onClearCustomFolder,
                        modifier = Modifier.testTag("reset_gallery_button")
                    ) {
                        Text("Use Gallery")
                    }
                }
            }
        }
    }
}
