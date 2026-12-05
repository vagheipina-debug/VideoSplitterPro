package com.videosplitter.pro.util

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class VideoInfo(
    val displayName: String,
    val durationMs: Long,
    val durationSec: Long,
    val width: Int,
    val height: Int,
    val rotation: Int,
    val frameRate: Float?,
    val bitrate: Long?,
    val sizeBytes: Long,
    val mimeType: String?,
    val hasVideoTrack: Boolean,
    val hasAudioTrack: Boolean
) {
    val resolution: String
        get() = if (width > 0 && height > 0) "${width}x${height}" else "Unknown"

    val sizeMb: Double
        get() = sizeBytes / (1024.0 * 1024.0)

    val formattedDuration: String
        get() = StorageHelper.formatDurationMs(durationMs)
}

object MediaInfoExtractor {

    private const val TAG = "MediaInfoExtractor"

    fun extract(context: Context, uri: Uri): VideoInfo? {
        return try {
            val displayName = getDisplayName(context, uri) ?: "Selected_Video.mp4"
            val sizeBytes = getFileSize(context, uri)

            var hasVideo = false
            var hasAudio = false
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(context, uri, null)
                for (i in 0 until extractor.trackCount) {
                    val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
                    if (mime.startsWith("video/")) hasVideo = true
                    if (mime.startsWith("audio/")) hasAudio = true
                }
            } catch (_: Exception) {
                hasVideo = true
            } finally {
                try { extractor.release() } catch (_: Exception) {}
            }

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

                val rotation = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION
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
                    durationMs = durationMs,
                    durationSec = (durationMs / 1000L).coerceAtLeast(if (durationMs > 0) 1L else 0L),
                    width = width,
                    height = height,
                    rotation = rotation,
                    frameRate = frameRate,
                    bitrate = bitrate,
                    sizeBytes = sizeBytes,
                    mimeType = mimeType,
                    hasVideoTrack = hasVideo,
                    hasAudioTrack = hasAudio
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to extract media info", e)
            null
        }
    }

    suspend fun extractThumbnailAt(
        context: Context,
        uri: Uri,
        timeUs: Long
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            MediaMetadataRetriever().use { retriever ->
                retriever.setDataSource(context, uri)
                retriever.getFrameAtTime(
                    timeUs.coerceAtLeast(0L),
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Thumbnail extraction failed at $timeUs", e)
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
        } catch (_: Exception) {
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
        } catch (_: Exception) {
            0L
        }
    }
}
