package com.videosplitter.pro.splitter

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import kotlin.math.min

class VideoSplitterEngine(private val context: Context) {

    companion object {
        private const val TAG = "VideoSplitterEngine"
        private const val BUFFER_SIZE = 2 * 1024 * 1024 // 2 MB sample buffer
    }

    suspend fun splitVideo(
        inputUri: Uri,
        outputDirUri: Uri,
        clipDurationSec: Long,
        namingConfig: NamingConfig,
        onProgress: (SplitProgress) -> Unit,
        isCancelled: () -> Boolean
    ): SplitResult = withContext(Dispatchers.IO) {

        val startTime = System.currentTimeMillis()
        val createdUris = mutableListOf<Uri>()
        var extractor: MediaExtractor? = null
        var muxer: MediaMuxer? = null

        try {
            val durationUs = getDurationUs(inputUri)
                ?: return@withContext SplitResult(false, 0, emptyList(), "Cannot read video duration")

            val clipLengthUs = clipDurationSec * 1_000_000L
            val totalClips = ((durationUs + clipLengthUs - 1) / clipLengthUs).toInt()
            if (totalClips <= 0) {
                return@withContext SplitResult(false, 0, emptyList(), "Invalid video duration")
            }

            onProgress(SplitProgress(0, 0, totalClips, "Preparing..."))

            extractor = MediaExtractor().apply {
                setDataSource(context, inputUri, null)
            }

            val videoTrackIndex = findTrack(extractor, "video/")
            val audioTrackIndex = findTrack(extractor, "audio/")

            if (videoTrackIndex == -1) {
                return@withContext SplitResult(false, 0, emptyList(), "No video track found")
            }

            extractor.selectTrack(videoTrackIndex)
            if (audioTrackIndex != -1) {
                extractor.selectTrack(audioTrackIndex)
            }

            val buffer = ByteBuffer.allocate(BUFFER_SIZE)
            val info = MediaCodec.BufferInfo()

            for (clipIndex in 0 until totalClips) {
                if (isCancelled() || !isActive) throw CancellationException("User cancelled")

                val clipStartUs = clipIndex * clipLengthUs
                val clipEndUs = min((clipIndex + 1) * clipLengthUs, durationUs)
                val fileName = namingConfig.generateFileName(clipIndex)

                val elapsedBefore = System.currentTimeMillis() - startTime
                val etaBefore = if (clipIndex > 0) {
                    (elapsedBefore / clipIndex) * (totalClips - clipIndex)
                } else 0L

                onProgress(
                    SplitProgress(
                        percent = (clipIndex * 100) / totalClips,
                        currentClip = clipIndex + 1,
                        totalClips = totalClips,
                        status = "Creating $fileName",
                        currentFileName = fileName,
                        estimatedRemainingMs = etaBefore
                    )
                )

                val outputUri = createOutputFile(outputDirUri, fileName)
                    ?: return@withContext SplitResult(
                        false,
                        createdUris.size,
                        createdUris,
                        "Cannot create output file: $fileName"
                    )

                val pfd = context.contentResolver.openFileDescriptor(outputUri, "w")
                    ?: return@withContext SplitResult(
                        false,
                        createdUris.size,
                        createdUris,
                        "Cannot open output file: $fileName"
                    )

                muxer = MediaMuxer(pfd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

                val videoFormat = extractor.getTrackFormat(videoTrackIndex)
                val muxerVideoTrack = muxer.addTrack(videoFormat)

                var muxerAudioTrack = -1
                if (audioTrackIndex != -1) {
                    val audioFormat = extractor.getTrackFormat(audioTrackIndex)
                    muxerAudioTrack = muxer.addTrack(audioFormat)
                }

                muxer.start()

                extractor.seekTo(clipStartUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

                var sawVideoEos = false
                var sawAudioEos = audioTrackIndex == -1
                var clipBaseTimeUs = -1L

                while (!(sawVideoEos && sawAudioEos)) {
                    if (isCancelled() || !isActive) {
                        try { muxer?.stop() } catch (_: Exception) {}
                        try { muxer?.release() } catch (_: Exception) {}
                        muxer = null
                        try { pfd.close() } catch (_: Exception) {}
                        deleteFile(outputUri)
                        throw CancellationException("Cancelled")
                    }

                    val sampleTrack = extractor.sampleTrackIndex
                    if (sampleTrack < 0) {
                        sawVideoEos = true
                        sawAudioEos = true
                        break
                    }

                    val presentationTimeUs = extractor.sampleTime
                    if (presentationTimeUs >= clipEndUs) {
                        if (sampleTrack == videoTrackIndex) sawVideoEos = true
                        if (sampleTrack == audioTrackIndex) sawAudioEos = true
                        extractor.advance()
                        continue
                    }

                    if (presentationTimeUs < clipStartUs && sampleTrack == videoTrackIndex) {
                        extractor.advance()
                        continue
                    }

                    if (clipBaseTimeUs < 0L) {
                        clipBaseTimeUs = presentationTimeUs
                    }

                    info.offset = 0
                    info.size = extractor.readSampleData(buffer, 0)
                    info.presentationTimeUs = (presentationTimeUs - clipBaseTimeUs).coerceAtLeast(0L)
                    info.flags = extractor.sampleFlags

                    if (info.size < 0) {
                        info.size = 0
                        if (sampleTrack == videoTrackIndex) sawVideoEos = true
                        if (sampleTrack == audioTrackIndex) sawAudioEos = true
                    } else {
                        when (sampleTrack) {
                            videoTrackIndex -> muxer?.writeSampleData(muxerVideoTrack, buffer, info)
                            audioTrackIndex -> if (muxerAudioTrack != -1) {
                                muxer?.writeSampleData(muxerAudioTrack, buffer, info)
                            }
                        }
                        extractor.advance()
                    }
                }

                muxer?.stop()
                muxer?.release()
                muxer = null
                pfd.close()

                createdUris.add(outputUri)

                val elapsed = System.currentTimeMillis() - startTime
                val avgTimePerClip = elapsed / (clipIndex + 1)
                val remainingClips = totalClips - (clipIndex + 1)
                val estimatedRemainingMs = avgTimePerClip * remainingClips
                val percent = (((clipIndex + 1) * 100) / totalClips).coerceAtMost(99)

                onProgress(
                    SplitProgress(
                        percent = percent,
                        currentClip = clipIndex + 1,
                        totalClips = totalClips,
                        status = "Finished $fileName",
                        currentFileName = fileName,
                        estimatedRemainingMs = estimatedRemainingMs
                    )
                )
            }

            onProgress(SplitProgress(100, totalClips, totalClips, "Completed", "", 0L))

            SplitResult(
                success = true,
                clipsCreated = createdUris.size,
                outputUris = createdUris,
                totalTimeMs = System.currentTimeMillis() - startTime
            )
        } catch (e: CancellationException) {
            SplitResult(false, createdUris.size, createdUris, "Cancelled by user")
        } catch (e: Exception) {
            Log.e(TAG, "Split failed", e)
            SplitResult(false, createdUris.size, createdUris, e.message ?: "Unknown error")
        } finally {
            try { extractor?.release() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
        }
    }

    private fun findTrack(extractor: MediaExtractor, mimePrefix: String): Int {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith(mimePrefix)) return i
        }
        return -1
    }

    private fun getDurationUs(uri: Uri): Long? {
        return try {
            MediaMetadataRetriever().use { retriever ->
                retriever.setDataSource(context, uri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.times(1000L)
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun createOutputFile(dirUri: Uri, fileName: String): Uri? {
        var finalName = fileName
        var counter = 1
        while (counter <= 50) {
            val uri = tryCreate(dirUri, finalName)
            if (uri != null) return uri
            val nameWithoutExt = fileName.substringBeforeLast(".")
            val ext = fileName.substringAfterLast(".", "mp4")
            finalName = "${nameWithoutExt}_${counter}.$ext"
            counter++
        }
        return null
    }

    private fun tryCreate(dirUri: Uri, fileName: String): Uri? {
        return try {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(
                dirUri,
                DocumentsContract.getTreeDocumentId(dirUri)
            )
            DocumentsContract.createDocument(
                context.contentResolver,
                docUri,
                "video/mp4",
                fileName
            )
        } catch (e: Exception) {
            Log.e(TAG, "tryCreate failed for $fileName", e)
            null
        }
    }

    private fun deleteFile(uri: Uri) {
        try {
            DocumentsContract.deleteDocument(context.contentResolver, uri)
        } catch (_: Exception) {}
    }
}
