package com.videosplitter.pro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.videosplitter.pro.AppTheme
import com.videosplitter.pro.UiState
import com.videosplitter.pro.splitter.NamingConfig
import com.videosplitter.pro.ui.NamingSettingsSection

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    uiState: UiState,
    onSelectVideo: () -> Unit,
    onSelectFolder: () -> Unit,
    onClipDurationChange: (Long) -> Unit,
    onNamingConfigChange: (NamingConfig) -> Unit,
    onThemeChange: (AppTheme) -> Unit,
    onStart: () -> Unit
) {
    val scrollState = rememberScrollState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Video Splitter Pro", fontWeight = FontWeight.Bold) },
                actions = {
                    var expanded by remember { mutableStateOf(false) }

                    IconButton(onClick = { expanded = true }) {
                        Icon(Icons.Default.Brightness6, contentDescription = "Theme")
                    }

                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        DropdownMenuItem(
                            text = { Text("System") },
                            onClick = {
                                onThemeChange(AppTheme.SYSTEM)
                                expanded = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Light") },
                            onClick = {
                                onThemeChange(AppTheme.LIGHT)
                                expanded = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Dark") },
                            onClick = {
                                onThemeChange(AppTheme.DARK)
                                expanded = false
                            }
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("1. Select Video", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))

                    Button(
                        onClick = onSelectVideo,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.VideoFile, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (uiState.selectedVideoName != null) "Change Video" else "Select Video")
                    }

                    if (uiState.selectedVideoName != null) {
                        Spacer(Modifier.height(12.dp))
                        Text(uiState.selectedVideoName, fontWeight = FontWeight.Medium)
                        uiState.videoDurationSec?.let {
                            Text("Duration: ${formatDuration(it)}")
                        }
                        uiState.videoResolution?.let { Text("Resolution: $it") }
                        uiState.videoSizeMb?.let { Text("Size: %.1f MB".format(it)) }
                    }
                }
            }

            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("2. Clip Duration", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))

                    val options = listOf(
                        10L to "10 sec",
                        15L to "15 sec",
                        30L to "30 sec",
                        60L to "1 min",
                        120L to "2 min",
                        300L to "5 min"
                    )

                    options.chunked(3).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            row.forEach { (sec, label) ->
                                FilterChip(
                                    selected = uiState.clipDurationSec == sec,
                                    onClick = { onClipDurationChange(sec) },
                                    label = { Text(label) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    var customText by remember { mutableStateOf("") }
                    OutlinedTextField(
                        value = customText,
                        onValueChange = {
                            customText = it.filter { c -> c.isDigit() }
                            customText.toLongOrNull()?.let { sec ->
                                if (sec > 0) onClipDurationChange(sec)
                            }
                        },
                        label = { Text("Custom seconds") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("3. Output Folder", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = onSelectFolder,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Folder, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (uiState.outputFolderUri != null) "Change Folder" else "Select Output Folder")
                    }
                    if (uiState.outputFolderUri != null) {
                        Spacer(Modifier.height(8.dp))
                        Text("Folder selected ✓", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            NamingSettingsSection(
                originalVideoName = uiState.selectedVideoName,
                namingConfig = uiState.namingConfig,
                onConfigChange = onNamingConfigChange
            )

            val canStart = uiState.selectedVideoUri != null &&
                uiState.outputFolderUri != null &&
                uiState.clipDurationSec > 0

            Button(
                onClick = onStart,
                enabled = canStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Start Splitting", style = MaterialTheme.typography.titleMedium)
            }

            if (!canStart) {
                Text(
                    "Please select a video and output folder",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

private fun formatDuration(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
