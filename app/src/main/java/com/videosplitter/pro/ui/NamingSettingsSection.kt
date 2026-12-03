package com.videosplitter.pro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.videosplitter.pro.splitter.NamingConfig

@Composable
fun NamingSettingsSection(
    originalVideoName: String?,
    namingConfig: NamingConfig,
    onConfigChange: (NamingConfig) -> Unit
) {
    var customName by remember(namingConfig.baseName) { mutableStateOf(namingConfig.baseName) }
    var startNumber by remember { mutableStateOf(namingConfig.startNumber.toString()) }
    var digitCount by remember { mutableStateOf(namingConfig.digitCount) }
    var includePart by remember { mutableStateOf(namingConfig.includePartLabel) }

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
        onConfigChange(currentConfig)
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "4. Part Naming Settings",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = customName,
                onValueChange = { customName = it },
                label = { Text("Custom Name") },
                placeholder = { Text(originalVideoName?.substringBeforeLast(".") ?: "My_Video") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                supportingText = { Text("Leave empty to use original video name") }
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = startNumber,
                    onValueChange = { if (it.all { c -> c.isDigit() } || it.isEmpty()) startNumber = it },
                    label = { Text("Start Number") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text("Digits", style = MaterialTheme.typography.labelMedium)
                    Row {
                        listOf(1, 2, 3).forEach { digits ->
                            FilterChip(
                                selected = digitCount == digits,
                                onClick = { digitCount = digits },
                                label = { Text("$digits") },
                                modifier = Modifier.padding(end = 4.dp)
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Include word 'Part'", modifier = Modifier.weight(1f))
                Switch(checked = includePart, onCheckedChange = { includePart = it })
            }

            HorizontalDivider()

            Text("Filename Preview (first 5)", style = MaterialTheme.typography.labelLarge)
            currentConfig.preview(5).forEach { name ->
                Text(
                    text = "• $name",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
