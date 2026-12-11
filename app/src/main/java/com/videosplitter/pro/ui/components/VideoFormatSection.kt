package com.videosplitter.pro.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.videosplitter.pro.splitter.VideoAspectRatio
import com.videosplitter.pro.ui.theme.MonoFontFamily

@Composable
fun VideoFormatSection(
    selectedRatio: VideoAspectRatio,
    audioOnly: Boolean,
    previewThumbnail: Bitmap?,
    onSelectRatio: (VideoAspectRatio) -> Unit
) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("video_format_card"),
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
                        imageVector = Icons.Default.AspectRatio,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    Text(
                        text = "Video Format (9:16 & Ratio)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Surface(
                    color = if (selectedRatio == VideoAspectRatio.ORIGINAL || audioOnly) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer
                    },
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = if (audioOnly) "M4A" else selectedRatio.shortLabel.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        color = if (selectedRatio == VideoAspectRatio.ORIGINAL || audioOnly) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            if (audioOnly) {
                Text(
                    text = "Aspect ratio conversion is paused while Audio-Only (M4A) export is enabled.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                return@Column
            }

            // Horizontally scrollable M3 FilterChips with 9:16 highlighted
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VideoAspectRatio.entries.forEach { ratio ->
                    val selected = ratio == selectedRatio
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectRatio(ratio) },
                        label = { Text(ratio.shortLabel) },
                        leadingIcon = {
                            Icon(
                                imageVector = when (ratio) {
                                    VideoAspectRatio.ORIGINAL -> Icons.Default.Bolt
                                    VideoAspectRatio.VERTICAL_9_16_CROP -> Icons.Default.Smartphone
                                    VideoAspectRatio.VERTICAL_9_16_FIT -> Icons.Default.PhoneAndroid
                                    VideoAspectRatio.SQUARE_1_1_CROP -> Icons.Default.Crop
                                    VideoAspectRatio.LANDSCAPE_16_9_FIT -> Icons.Default.FitScreen
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onTertiaryContainer
                        ),
                        modifier = Modifier.testTag("aspect_chip_${ratio.name.lowercase()}")
                    )
                }
            }

            // Visual Aspect Ratio Frame Preview + Info Strip
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(
                    1.dp,
                    if (selectedRatio != VideoAspectRatio.ORIGINAL) {
                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Mini visual aspect frame showing 9:16 vs 1:1 vs 16:9
                    val (boxW, boxH) = when (selectedRatio) {
                        VideoAspectRatio.VERTICAL_9_16_CROP,
                        VideoAspectRatio.VERTICAL_9_16_FIT -> 36.dp to 64.dp
                        VideoAspectRatio.SQUARE_1_1_CROP -> 48.dp to 48.dp
                        VideoAspectRatio.LANDSCAPE_16_9_FIT,
                        VideoAspectRatio.ORIGINAL -> 64.dp to 36.dp
                    }

                    Box(
                        modifier = Modifier
                            .size(width = 66.dp, height = 66.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(boxW)
                                .height(boxH)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.Black)
                                .border(
                                    width = 1.5.dp,
                                    color = if (selectedRatio != VideoAspectRatio.ORIGINAL) {
                                        MaterialTheme.colorScheme.tertiary
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    shape = RoundedCornerShape(6.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (previewThumbnail != null) {
                                Image(
                                    bitmap = previewThumbnail.asImageBitmap(),
                                    contentDescription = "Aspect ratio preview",
                                    contentScale = if (selectedRatio.cropToFill) ContentScale.Crop else ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = when (selectedRatio) {
                                        VideoAspectRatio.VERTICAL_9_16_CROP,
                                        VideoAspectRatio.VERTICAL_9_16_FIT -> "9:16"
                                        VideoAspectRatio.SQUARE_1_1_CROP -> "1:1"
                                        VideoAspectRatio.LANDSCAPE_16_9_FIT -> "16:9"
                                        VideoAspectRatio.ORIGINAL -> "ORIG"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = MonoFontFamily,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = selectedRatio.subtitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = when (selectedRatio) {
                                VideoAspectRatio.ORIGINAL ->
                                    "Zero re-encoding. Fastest speed & original resolution."
                                VideoAspectRatio.VERTICAL_9_16_CROP ->
                                    "Hardware converts every clip to full-screen 9:16 vertical (center crop) for Reels, Shorts & Status."
                                VideoAspectRatio.VERTICAL_9_16_FIT ->
                                    "Hardware converts every clip to 9:16 vertical while keeping the full frame with dark cinematic bars."
                                VideoAspectRatio.SQUARE_1_1_CROP ->
                                    "Hardware crops every clip cleanly to 1:1 square format."
                                VideoAspectRatio.LANDSCAPE_16_9_FIT ->
                                    "Hardware formats every clip to 16:9 widescreen MP4."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
