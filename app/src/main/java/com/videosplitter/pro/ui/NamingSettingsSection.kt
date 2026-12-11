package com.videosplitter.pro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.videosplitter.pro.splitter.NamingConfig
import com.videosplitter.pro.splitter.OutputEstimate
import com.videosplitter.pro.ui.theme.MonoFontFamily
import java.util.Locale

@Composable
fun NamingSettingsSection(
    originalVideoName: String?,
    namingConfig: NamingConfig,
    audioOnly: Boolean,
    videoHasAudio: Boolean,
    outputEstimate: OutputEstimate,
    onAudioOnlyChange: (Boolean) -> Unit,
    onConfigChange: (NamingConfig) -> Unit
) {
    var customName by remember(namingConfig.baseName) { mutableStateOf(namingConfig.baseName) }
    var startNumber by remember(namingConfig.startNumber) { mutableStateOf(namingConfig.startNumber.toString()) }
    var digitCount by remember(namingConfig.digitCount) { mutableStateOf(namingConfig.digitCount) }
    var includePart by remember(namingConfig.includePartLabel) { mutableStateOf(namingConfig.includePartLabel) }

    val currentConfig = remember(customName, startNumber, digitCount, includePart, originalVideoName) {
        NamingConfig(
            baseName = customName.ifBlank {
                originalVideoName?.substringBeforeLast(".") ?: "Video"
            }.let { NamingConfig.sanitizeFileName(it) },
            startNumber = startNumber.toIntOrNull()?.coerceAtLeast(0) ?: 1,
            digitCount = digitCount.coerceIn(1, 4),
            includePartLabel = includePart
        )
    }

    LaunchedEffect(currentConfig) {
        if (currentConfig != namingConfig) {
            onConfigChange(currentConfig)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("naming_settings_card"),
            shape = MaterialTheme.shapes.large
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DriveFileRenameOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Naming & Format",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Audio-Only Split Export Toggle
                Surface(
                    color = if (audioOnly) {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = if (audioOnly) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Audio-Only Export (M4A / AAC)",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = if (videoHasAudio) {
                                    "Extract & split only the audio stream for lectures or podcasts"
                                } else {
                                    "Selected video has no audio track"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = audioOnly,
                            enabled = videoHasAudio,
                            onCheckedChange = onAudioOnlyChange,
                            modifier = Modifier.testTag("audio_only_switch")
                        )
                    }
                }

                OutlinedTextField(
                    value = customName,
                    onValueChange = { customName = it },
                    label = { Text("Base Filename") },
                    placeholder = { Text(originalVideoName?.substringBeforeLast(".") ?: "Trip") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("naming_base_input"),
                    supportingText = { Text("Leave blank to use original video name") }
                )

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = startNumber,
                        onValueChange = { if (it.all { c -> c.isDigit() } || it.isEmpty()) startNumber = it },
                        label = { Text("Start #") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(0.9f)
                            .testTag("naming_start_number_input")
                    )

                    Column(modifier = Modifier.weight(1.3f)) {
                        Text(
                            text = "Number Digits",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(1, 2, 3).forEach { digits ->
                                FilterChip(
                                    selected = digitCount == digits,
                                    onClick = { digitCount = digits },
                                    label = { Text("$digits") },
                                    modifier = Modifier.testTag("naming_digits_$digits")
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Include 'Part' label in filename",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = includePart,
                        onCheckedChange = { includePart = it },
                        modifier = Modifier.testTag("naming_include_part_switch")
                    )
                }
            }
        }

        // Live Output Summary Card directly under Naming Settings
        LiveOutputSummaryCard(
            namingConfig = currentConfig,
            estimate = outputEstimate
        )
    }
}

@Composable
private fun LiveOutputSummaryCard(
    namingConfig: NamingConfig,
    estimate: OutputEstimate
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_output_summary_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Summarize,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Live Output Summary",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            val summaryLine = if (estimate.clipCount > 0) {
                val sizeStr = if (estimate.approxSizeMbPerClip >= 1.0) {
                    String.format(Locale.US, "~%.1f MB each", estimate.approxSizeMbPerClip)
                } else if (estimate.approxSizeMbPerClip > 0.0) {
                    String.format(Locale.US, "~%.0f KB each", estimate.approxSizeMbPerClip * 1024.0)
                } else {
                    "lossless"
                }
                val clipLabel = if (estimate.clipCount == 1) "1 clip" else "~${estimate.clipCount} clips"
                "Output: ${estimate.firstFileName} • ${estimate.aspectRatioLabel} • $clipLabel • $sizeStr"
            } else {
                "Output: ${estimate.firstFileName} • ${estimate.aspectRatioLabel} • Select a video to preview"
            }

            Text(
                text = summaryLine,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))

            Text(
                text = "Filename Preview",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val previewCount = if (estimate.clipCount in 1..4) estimate.clipCount else 4
            namingConfig.preview(previewCount, estimate.isAudioOnly).forEach { fileName ->
                Text(
                    text = "• $fileName",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = MonoFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
