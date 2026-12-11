package com.videosplitter.pro.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.videosplitter.pro.UiState
import com.videosplitter.pro.splitter.SocialPreset
import com.videosplitter.pro.splitter.SplitMode
import com.videosplitter.pro.splitter.TimelineSegment
import com.videosplitter.pro.ui.theme.MonoFontFamily
import com.videosplitter.pro.util.StorageHelper
import java.util.Locale

@Composable
fun SplitModePanel(
    uiState: UiState,
    onModeChange: (SplitMode) -> Unit,
    onSocialPresetChange: (SocialPreset) -> Unit,
    onCustomDurationChange: (Int, Int, Int) -> Unit,
    onAddCustomTimeRange: () -> Unit,
    onUpdateCustomTimeRange: (String, Long, Long) -> Unit,
    onRemoveCustomTimeRange: (String) -> Unit,
    onUpdateCustomRangeSubSplit: (Boolean, Long) -> Unit,
    onTargetPartsChange: (Int) -> Unit,
    onMaxFileSizeChange: (Double) -> Unit,
    onScrubberChange: (Long) -> Unit,
    onAddSplitMarker: () -> Unit,
    onRemoveSplitMarker: (Long) -> Unit,
    onClearSplitMarkers: () -> Unit,
    onToggleSegmentIncluded: (Int) -> Unit
) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("split_mode_card"),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Splitting Mode",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            // Horizontally scrollable Material 3 FilterChips for all 6 modes
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SplitMode.entries.forEach { mode ->
                    val selected = uiState.splitMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = { onModeChange(mode) },
                        label = { Text(mode.label) },
                        leadingIcon = {
                            Icon(
                                imageVector = when (mode) {
                                    SplitMode.SOCIAL_PRESETS -> Icons.Default.Share
                                    SplitMode.CUSTOM_DURATION -> Icons.Default.Schedule
                                    SplitMode.CUSTOM_RANGE -> Icons.Default.Timer
                                    SplitMode.BY_PARTS -> Icons.Default.GridView
                                    SplitMode.MAX_FILE_SIZE -> Icons.Default.DataUsage
                                    SplitMode.MULTI_TRIM -> Icons.Default.ContentCut
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("mode_chip_${mode.name.lowercase()}")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            AnimatedContent(
                targetState = uiState.splitMode,
                label = "split_mode_content"
            ) { mode ->
                when (mode) {
                    SplitMode.SOCIAL_PRESETS -> SocialPresetsContent(
                        selectedPreset = uiState.selectedPreset,
                        onSelectPreset = onSocialPresetChange
                    )

                    SplitMode.CUSTOM_DURATION -> CustomDurationContent(
                        hours = uiState.customHours,
                        minutes = uiState.customMinutes,
                        seconds = uiState.customSeconds,
                        onDurationChange = onCustomDurationChange
                    )

                    SplitMode.CUSTOM_RANGE -> CustomRangeEditor(
                        ranges = uiState.customTimeRanges,
                        videoDurationSec = uiState.videoDurationSec,
                        subSplitEnabled = uiState.customRangeSubSplitEnabled,
                        subSplitSec = uiState.customRangeSubSplitSec,
                        resolvedClipCount = uiState.resolvedCustomRangeSpecs.size,
                        onAddRange = onAddCustomTimeRange,
                        onUpdateRange = onUpdateCustomTimeRange,
                        onRemoveRange = onRemoveCustomTimeRange,
                        onSubSplitChange = onUpdateCustomRangeSubSplit
                    )

                    SplitMode.BY_PARTS -> SplitByPartsContent(
                        targetParts = uiState.targetParts,
                        videoDurationMs = uiState.videoDurationMs,
                        onTargetPartsChange = onTargetPartsChange
                    )

                    SplitMode.MAX_FILE_SIZE -> MaxFileSizeContent(
                        maxFileSizeMb = uiState.maxFileSizeMb,
                        videoSizeMb = uiState.videoSizeMb,
                        estimatedClips = uiState.outputEstimate.clipCount,
                        onMaxFileSizeChange = onMaxFileSizeChange
                    )

                    SplitMode.MULTI_TRIM -> MultiTrimContent(
                        hasVideo = uiState.selectedVideoUri != null && uiState.videoDurationMs > 0L,
                        durationMs = uiState.videoDurationMs,
                        scrubberMs = uiState.scrubberPositionMs,
                        thumbnail = uiState.scrubberThumbnail,
                        markersMs = uiState.splitMarkersMs,
                        segments = uiState.timelineSegments,
                        onScrubberChange = onScrubberChange,
                        onAddMarker = onAddSplitMarker,
                        onRemoveMarker = onRemoveSplitMarker,
                        onClearMarkers = onClearSplitMarkers,
                        onToggleSegment = onToggleSegmentIncluded
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SocialPresetsContent(
    selectedPreset: SocialPreset,
    onSelectPreset: (SocialPreset) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "One-tap platform limits (lossless keyframe aligned)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SocialPreset.entries.forEach { preset ->
                val selected = preset == selectedPreset
                FilterChip(
                    selected = selected,
                    onClick = { onSelectPreset(preset) },
                    label = { Text(preset.shortLabel) },
                    leadingIcon = if (selected) {
                        {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else null,
                    modifier = Modifier.testTag("preset_${preset.name.lowercase()}")
                )
            }
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = selectedPreset.platform,
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    text = "${selectedPreset.durationSec}s per clip",
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = MonoFontFamily,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun CustomDurationContent(
    hours: Int,
    minutes: Int,
    seconds: Int,
    onDurationChange: (Int, Int, Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Type or tap +/- for exact clip length (Hours : Minutes : Seconds)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TimeUnitStepper(
                label = "Hours",
                value = hours,
                maxVal = 23,
                onValueChange = { onDurationChange(it, minutes, seconds) },
                modifier = Modifier.weight(1f),
                tag = "custom_hours"
            )
            TimeUnitStepper(
                label = "Minutes",
                value = minutes,
                maxVal = 59,
                onValueChange = { onDurationChange(hours, it, seconds) },
                modifier = Modifier.weight(1f),
                tag = "custom_minutes"
            )
            TimeUnitStepper(
                label = "Seconds",
                value = seconds,
                maxVal = 59,
                onValueChange = { onDurationChange(hours, minutes, it) },
                modifier = Modifier.weight(1f),
                tag = "custom_seconds"
            )
        }

        // Quick duration jumps
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                Triple(0, 0, 15) to "15s",
                Triple(0, 0, 30) to "30s",
                Triple(0, 0, 45) to "45s",
                Triple(0, 1, 0) to "1m",
                Triple(0, 2, 0) to "2m",
                Triple(0, 5, 0) to "5m",
                Triple(0, 10, 0) to "10m"
            ).forEach { (hms, label) ->
                val active = hours == hms.first && minutes == hms.second && seconds == hms.third
                FilterChip(
                    selected = active,
                    onClick = { onDurationChange(hms.first, hms.second, hms.third) },
                    label = { Text(label) }
                )
            }
        }
    }
}

@Composable
private fun TimeUnitStepper(
    label: String,
    value: Int,
    maxVal: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    tag: String
) {
    var textVal by remember(value) { mutableStateOf(String.format(Locale.US, "%02d", value)) }

    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FilledTonalIconButton(
                onClick = { onValueChange((value + 1).coerceAtMost(maxVal)) },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("${tag}_inc")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Increase $label")
            }
            OutlinedTextField(
                value = textVal,
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }.take(2)
                    textVal = digits
                    digits.toIntOrNull()?.let { parsed ->
                        onValueChange(parsed.coerceIn(0, maxVal))
                    }
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${tag}_input")
            )
            FilledTonalIconButton(
                onClick = { onValueChange((value - 1).coerceAtLeast(0)) },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("${tag}_dec")
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Decrease $label")
            }
        }
    }
}

@Composable
private fun SplitByPartsContent(
    targetParts: Int,
    videoDurationMs: Long,
    onTargetPartsChange: (Int) -> Unit
) {
    var partsText by remember(targetParts) { mutableStateOf(targetParts.toString()) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Divide video into equal-length parts automatically",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(2, 3, 4, 5, 8, 10).forEach { count ->
                FilterChip(
                    selected = targetParts == count,
                    onClick = { onTargetPartsChange(count) },
                    label = { Text("$count parts") },
                    modifier = Modifier.testTag("parts_chip_$count")
                )
            }
        }

        OutlinedTextField(
            value = partsText,
            onValueChange = { raw ->
                val digits = raw.filter { it.isDigit() }.take(3)
                partsText = digits
                digits.toIntOrNull()?.let { n ->
                    if (n >= 1) onTargetPartsChange(n)
                }
            },
            label = { Text("Number of Equal Parts") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("parts_custom_input"),
            supportingText = {
                if (videoDurationMs > 0L && targetParts > 0) {
                    val segMs = videoDurationMs / targetParts
                    Text("Each clip will be approx. ${StorageHelper.formatDurationMs(segMs)}")
                } else {
                    Text("Select a video to preview exact segment length")
                }
            }
        )
    }
}

@Composable
private fun MaxFileSizeContent(
    maxFileSizeMb: Double,
    videoSizeMb: Double?,
    estimatedClips: Int,
    onMaxFileSizeChange: (Double) -> Unit
) {
    var customMbText by remember(maxFileSizeMb) {
        mutableStateOf(
            if (maxFileSizeMb % 1.0 == 0.0) maxFileSizeMb.toInt().toString()
            else String.format(Locale.US, "%.1f", maxFileSizeMb)
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Auto-cut on keyframes so every exported clip stays under your MB limit",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                16.0 to "16 MB (WhatsApp)",
                25.0 to "25 MB (Email/Chat)",
                100.0 to "100 MB (Cloud)"
            ).forEach { (mb, label) ->
                FilterChip(
                    selected = maxFileSizeMb == mb,
                    onClick = { onMaxFileSizeChange(mb) },
                    label = { Text(label) },
                    modifier = Modifier.testTag("maxsize_chip_${mb.toInt()}")
                )
            }
        }

        OutlinedTextField(
            value = customMbText,
            onValueChange = { raw ->
                val filtered = raw.filter { it.isDigit() || it == '.' }.take(6)
                customMbText = filtered
                filtered.toDoubleOrNull()?.let { mb ->
                    if (mb >= 1.0) onMaxFileSizeChange(mb)
                }
            },
            label = { Text("Custom Max Size (MB)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("maxsize_custom_input"),
            supportingText = {
                if (videoSizeMb != null && videoSizeMb > 0) {
                    Text(
                        "Source is %.1f MB → est. %d clips under %.0f MB".format(
                            Locale.US, videoSizeMb, estimatedClips, maxFileSizeMb
                        )
                    )
                } else {
                    Text("Includes 5% MP4 container overhead safety margin")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiTrimContent(
    hasVideo: Boolean,
    durationMs: Long,
    scrubberMs: Long,
    thumbnail: Bitmap?,
    markersMs: List<Long>,
    segments: List<TimelineSegment>,
    onScrubberChange: (Long) -> Unit,
    onAddMarker: () -> Unit,
    onRemoveMarker: (Long) -> Unit,
    onClearMarkers: () -> Unit,
    onToggleSegment: (Int) -> Unit
) {
    if (!hasVideo) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Movie,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
                Text(
                    text = "Select a video first to use the interactive Multi-Trim timeline",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val activeColor = MaterialTheme.colorScheme.primary
    val skippedColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val markerColor = MaterialTheme.colorScheme.secondary
    val playheadColor = MaterialTheme.colorScheme.tertiary

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            if (thumbnail != null) {
                Image(
                    bitmap = thumbnail.asImageBitmap(),
                    contentDescription = "Video frame at ${StorageHelper.formatDurationMs(scrubberMs)}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Movie,
                    contentDescription = null,
                    modifier = Modifier.size(40.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
            ) {
                Text(
                    text = "${StorageHelper.formatDurationMs(scrubberMs)} / ${StorageHelper.formatDurationMs(durationMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = MonoFontFamily,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .clip(RoundedCornerShape(8.dp))
        ) {
            val total = durationMs.coerceAtLeast(1L).toFloat()
            segments.forEach { seg ->
                val startX = (seg.startMs / total) * size.width
                val endX = (seg.endMs / total) * size.width
                val gap = 2.dp.toPx()
                drawRoundRect(
                    color = if (seg.isIncluded) activeColor else skippedColor,
                    topLeft = Offset(startX + gap / 2f, 2.dp.toPx()),
                    size = Size((endX - startX - gap).coerceAtLeast(2f), size.height - 4.dp.toPx()),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
            }
            markersMs.forEach { m ->
                val mx = (m / total) * size.width
                drawLine(
                    color = markerColor,
                    start = Offset(mx, 0f),
                    end = Offset(mx, size.height),
                    strokeWidth = 3.dp.toPx()
                )
            }
            val px = (scrubberMs / total) * size.width
            drawLine(
                color = playheadColor,
                start = Offset(px, 0f),
                end = Offset(px, size.height),
                strokeWidth = 3.dp.toPx()
            )
        }

        Slider(
            value = scrubberMs.toFloat(),
            onValueChange = { onScrubberChange(it.toLong()) },
            valueRange = 0f..durationMs.coerceAtLeast(1L).toFloat(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("timeline_scrubber")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = onAddMarker,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("add_split_marker_button")
            ) {
                Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Drop Split at ${StorageHelper.formatDurationMs(scrubberMs)}")
            }
            if (markersMs.isNotEmpty()) {
                OutlinedButton(
                    onClick = onClearMarkers,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("clear_markers_button")
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Clear all markers")
                }
            }
        }

        if (markersMs.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                markersMs.forEach { marker ->
                    InputChip(
                        selected = false,
                        onClick = { onScrubberChange(marker) },
                        label = {
                            Text(
                                StorageHelper.formatDurationMs(marker),
                                fontFamily = MonoFontFamily
                            )
                        },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Remove marker at ${StorageHelper.formatDurationMs(marker)}",
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { onRemoveMarker(marker) }
                            )
                        }
                    )
                }
            }
        }

        Text(
            text = "Segments (tap to skip unwanted parts)",
            style = MaterialTheme.typography.labelLarge
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            segments.forEach { seg ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (seg.isIncluded) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (seg.isIncluded) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onToggleSegment(seg.index) }
                        .testTag("timeline_segment_${seg.index}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (seg.isIncluded) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = if (seg.isIncluded) "Included" else "Skipped",
                                tint = if (seg.isIncluded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = "Segment ${seg.index + 1} (${StorageHelper.formatDurationMs(seg.durationMs)})",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = "${StorageHelper.formatDurationMs(seg.startMs)} → ${StorageHelper.formatDurationMs(seg.endMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = MonoFontFamily,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = if (seg.isIncluded) "KEEP" else "SKIP",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (seg.isIncluded) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}
