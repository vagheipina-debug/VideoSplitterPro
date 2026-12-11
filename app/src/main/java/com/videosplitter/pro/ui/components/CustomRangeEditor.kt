package com.videosplitter.pro.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.videosplitter.pro.splitter.CustomTimeRange
import com.videosplitter.pro.ui.theme.MonoFontFamily
import com.videosplitter.pro.util.StorageHelper

@Composable
fun CustomRangeEditor(
    ranges: List<CustomTimeRange>,
    videoDurationSec: Long?,
    subSplitEnabled: Boolean,
    subSplitSec: Long,
    resolvedClipCount: Int,
    onAddRange: () -> Unit,
    onUpdateRange: (id: String, startSec: Long, endSec: Long) -> Unit,
    onRemoveRange: (id: String) -> Unit,
    onSubSplitChange: (enabled: Boolean, intervalSec: Long) -> Unit
) {
    var subSplitText by remember(subSplitSec) { mutableStateOf(subSplitSec.toString()) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Enter exact required Start & End timestamps (H : M : S) to extract specific parts.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        ranges.forEachIndexed { index, range ->
            val maxSec = videoDurationSec ?: 86399L
            val isInvalid = !range.isValid || (videoDurationSec != null && range.startSec >= videoDurationSec)

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(
                    1.dp,
                    if (isInvalid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_range_card_$index")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Range #${index + 1}  •  ${StorageHelper.formatDurationSec(range.durationSec)}",
                            style = MaterialTheme.typography.labelLarge,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = if (isInvalid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )

                        if (ranges.size > 1) {
                            IconButton(
                                onClick = { onRemoveRange(range.id) },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("remove_range_$index")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Remove range ${index + 1}",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Start Time H:M:S Row
                    HmsInputRow(
                        title = "Start",
                        totalSeconds = range.startSec,
                        onSecondsChanged = { newStart ->
                            onUpdateRange(range.id, newStart.coerceAtMost(maxSec), range.endSec)
                        },
                        tagPrefix = "range_${index}_start"
                    )

                    // End Time H:M:S Row
                    HmsInputRow(
                        title = "End",
                        totalSeconds = range.endSec,
                        onSecondsChanged = { newEnd ->
                            onUpdateRange(range.id, range.startSec, newEnd.coerceAtMost(maxSec))
                        },
                        tagPrefix = "range_${index}_end"
                    )

                    if (isInvalid) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "End time must be greater than Start time.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        FilledTonalButton(
            onClick = onAddRange,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("add_custom_range_button")
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Add Another Time Range")
        }

        // Optional: Sub-split each custom time range into equal clips
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sub-split inside selected time range",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(
                            text = "Divide your required range(s) into fixed-length clips ($resolvedClipCount total clips)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = subSplitEnabled,
                        onCheckedChange = { onSubSplitChange(it, subSplitSec) },
                        modifier = Modifier.testTag("custom_range_subsplit_switch")
                    )
                }

                if (subSplitEnabled) {
                    OutlinedTextField(
                        value = subSplitText,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(5)
                            subSplitText = digits
                            digits.toLongOrNull()?.let { sec ->
                                if (sec >= 1L) onSubSplitChange(true, sec)
                            }
                        },
                        label = { Text("Sub-clip Length (seconds)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_range_subsplit_seconds")
                    )
                }
            }
        }
    }
}

@Composable
private fun HmsInputRow(
    title: String,
    totalSeconds: Long,
    onSecondsChanged: (Long) -> Unit,
    tagPrefix: String
) {
    val h = (totalSeconds / 3600L).toInt()
    val m = ((totalSeconds % 3600L) / 60L).toInt()
    val s = (totalSeconds % 60L).toInt()

    var hText by remember(totalSeconds) { mutableStateOf(h.toString()) }
    var mText by remember(totalSeconds) { mutableStateOf(m.toString()) }
    var sText by remember(totalSeconds) { mutableStateOf(s.toString()) }

    fun emit(newH: Int, newM: Int, newS: Int) {
        val total = (newH.coerceIn(0, 23) * 3600L) +
            (newM.coerceIn(0, 59) * 60L) +
            newS.coerceIn(0, 59)
        onSecondsChanged(total)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(44.dp)
        )

        OutlinedTextField(
            value = hText,
            onValueChange = { raw ->
                val digits = raw.filter { it.isDigit() }.take(2)
                hText = digits
                emit(digits.toIntOrNull() ?: 0, mText.toIntOrNull() ?: 0, sText.toIntOrNull() ?: 0)
            },
            label = { Text("Hr") },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = MonoFontFamily,
                textAlign = TextAlign.Center
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
                .weight(1f)
                .testTag("${tagPrefix}_h")
        )

        OutlinedTextField(
            value = mText,
            onValueChange = { raw ->
                val digits = raw.filter { it.isDigit() }.take(2)
                mText = digits
                emit(hText.toIntOrNull() ?: 0, digits.toIntOrNull() ?: 0, sText.toIntOrNull() ?: 0)
            },
            label = { Text("Min") },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = MonoFontFamily,
                textAlign = TextAlign.Center
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
                .weight(1f)
                .testTag("${tagPrefix}_m")
        )

        OutlinedTextField(
            value = sText,
            onValueChange = { raw ->
                val digits = raw.filter { it.isDigit() }.take(2)
                sText = digits
                emit(hText.toIntOrNull() ?: 0, mText.toIntOrNull() ?: 0, digits.toIntOrNull() ?: 0)
            },
            label = { Text("Sec") },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = MonoFontFamily,
                textAlign = TextAlign.Center
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
                .weight(1f)
                .testTag("${tagPrefix}_s")
        )
    }
}
