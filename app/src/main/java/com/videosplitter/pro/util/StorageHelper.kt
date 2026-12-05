package com.videosplitter.pro.util

import android.content.Context
import android.os.Environment
import android.os.StatFs
import java.util.Locale

data class StorageCheckResult(
    val hasEnoughSpace: Boolean,
    val availableBytes: Long,
    val requiredBytes: Long
)

object StorageHelper {

    fun checkAvailableStorage(context: Context, sourceSizeBytes: Long, audioOnly: Boolean): StorageCheckResult {
        val availableBytes = getAvailableStorageBytes(context)
        val estimatedNeeded = if (audioOnly) {
            (sourceSizeBytes * 0.2).toLong().coerceAtLeast(5L * 1024L * 1024L)
        } else {
            // Require strictly greater than source size (with 5% container overhead safety buffer)
            (sourceSizeBytes * 1.05).toLong().coerceAtLeast(sourceSizeBytes + 1024L * 1024L)
        }
        return StorageCheckResult(
            hasEnoughSpace = availableBytes > estimatedNeeded,
            availableBytes = availableBytes,
            requiredBytes = estimatedNeeded
        )
    }

    fun getAvailableStorageBytes(context: Context): Long {
        return try {
            val path = Environment.getExternalStorageDirectory()
            val stat = StatFs(path.path)
            stat.availableBytes
        } catch (_: Exception) {
            try {
                val stat = StatFs(context.filesDir.path)
                stat.availableBytes
            } catch (_: Exception) {
                Long.MAX_VALUE
            }
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            else -> String.format(Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
        }
    }

    fun formatDurationMs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%d:%02d", m, s)
        }
    }

    fun formatDurationSec(seconds: Long): String = formatDurationMs(seconds * 1000L)
}
