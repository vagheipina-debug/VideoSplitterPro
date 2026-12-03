package com.videosplitter.pro.util

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log

data class VideoInfo(
    val displayName: String,
    val durationSec: Long,
    val width: Int,
    val height: Int,
    val frameRate: Float?,
    val bitrate: Long?,
    val sizeBytes: Long,
    val mimeType: String?
) {
    val resolution: String
        get() = if (width > 0 && height > 0) "${width}x${height}" else "Unknown"

    val sizeMb: Double
        get() = sizeBytes / (1024.0 * 1024.0)

    val formattedDuration: String
        get() {
            val h = durationSec / 3600
            val m = (durationSec % 3600) / 60
            val s = durationSec % 60
            return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
        }
}

object MediaInfoExtractor {

    private const val TAG = "MediaInfoExtractor"

    fun extract(context: Context, uri: Uri): VideoInfo? {
        return try {
            val displayName = getDisplayName(context, uri) ?: "Unknown"
            val sizeBytes = getFileSize(context, uri)

            MediaMetadataRetriever().use { retriever ->
                retriever.setDataSource(context, uri)

                val durationMs = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_DURATION
                )?.toLongOrNull() ?: 0L

                val width = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
                )?.toIntOrNull() ?: 0

                val height = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
                )?.toIntOrNull() ?: 0

                val frameRate = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE
                )?.toFloatOrNull()

                val bitrate = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_BITRATE
                )?.toLongOrNull()

                val mimeType = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_MIMETYPE
                )

                VideoInfo(
                    displayName = displayName,
                    durationSec = durationMs / 1000L,
                    width = width,
                    height = height,
                    frameRate = frameRate,
                    bitrate = bitrate,
                    sizeBytes = sizeBytes,
                    mimeType = mimeType
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to extract media info", e)
            null
        }
    }

    private fun getDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex != -1 && cursor.moveToFirst()) {
                    cursor.getString(nameIndex)
                } else null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun getFileSize(context: Context, uri: Uri): Long {
        return try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIndex != -1 && cursor.moveToFirst()) {
                    cursor.getLong(sizeIndex)
                } else 0L
            } ?: 0L
        } catch (e: Exception) {
            0L
        }
    }
}
