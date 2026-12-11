package com.videosplitter.pro.splitter

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import com.videosplitter.pro.util.StorageHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

class VideoSplitterEngine(private val context: Context) {

    companion object {
        private const val TAG = "VideoSplitterEngine"
        private const val BUFFER_SIZE = 2 * 1024 * 1024 // 2 MB sample buffer
        private const val MP4_OVERHEAD_RATIO = 0.95 // Leave 5% headroom for MP4 container moov box
        const val GALLERY_VIDEO_SUBFOLDER = "Movies/VideoSplitterPro"
        const val GALLERY_AUDIO_SUBFOLDER = "Music/VideoSplitterPro"
    }

    private data class OutputTarget(
        val uri: Uri,
        val fileName: String,
        val isMediaStore: Boolean,
        val legacyFile: File? = null
    )

    private class ActiveSegment(
        val target: OutputTarget,
        val pfd: ParcelFileDescriptor,
        val muxer: MediaMuxer,
        val muxerVideoTrack: Int,
        val muxerAudioTrack: Int,
        var clipStartUs: Long = -1L,
        var lastWrittenUs: Long = 0L,
        var lastVideoPtsUs: Long = -1L,
        var lastAudioPtsUs: Long = -1L,
        var writtenBytes: Long = 0L,
        var hasWrittenSample: Boolean = false,
        var muxerStarted: Boolean = false
    )

    suspend fun splitVideo(
        inputUri: Uri,
        outputDirUri: Uri?,
        request: SplitRequest,
        onProgress: (SplitProgress) -> Unit,
        isCancelled: () -> Boolean
    ): SplitResult = withContext(Dispatchers.IO) {

        val startTime = System.currentTimeMillis()
        val exportedClips = mutableListOf<ExportedClip>()
        val outputDisplay = resolveOutputFolderDisplay(outputDirUri, request.audioOnly)
        var extractor: MediaExtractor? = null
        var activeSegment: ActiveSegment? = null

        try {
            coroutineContext.ensureActive()

            val sourceSizeBytes = queryFileSize(inputUri)
            val storageCheck = StorageHelper.checkAvailableStorage(context, sourceSizeBytes, request.audioOnly)
            if (!storageCheck.hasEnoughSpace) {
                return@withContext SplitResult(
                    success = false,
                    clipsCreated = 0,
                    outputFolderDisplay = outputDisplay,
                    errorMessage = "Insufficient storage space. Available: ${StorageHelper.formatBytes(storageCheck.availableBytes)}, required: ${StorageHelper.formatBytes(storageCheck.requiredBytes)}."
                )
            }

            val meta = extractMeta(inputUri)
                ?: return@withContext SplitResult(
                    success = false,
                    clipsCreated = 0,
                    outputFolderDisplay = outputDisplay,
                    errorMessage = "Cannot read source video metadata."
                )

            val durationUs = meta.first
            val rotationDegrees = meta.second
            if (durationUs <= 0L) {
                return@withContext SplitResult(
                    success = false,
                    clipsCreated = 0,
                    outputFolderDisplay = outputDisplay,
                    errorMessage = "Video has an invalid duration."
                )
            }

            // Path C: Aspect Ratio Conversion (e.g. 9:16 Vertical Fill/Fit, 1:1 Square, 16:9 Wide) via Media3 Transformer
            if (!request.audioOnly && request.videoAspectRatio != VideoAspectRatio.ORIGINAL) {
                return@withContext splitWithAspectRatioConversion(
                    inputUri = inputUri,
                    outputDirUri = outputDirUri,
                    request = request,
                    durationUs = durationUs,
                    sourceSizeBytes = sourceSizeBytes,
                    outputDisplay = outputDisplay,
                    startTime = startTime,
                    onProgress = onProgress,
                    isCancelled = isCancelled
                )
            }

            extractor = MediaExtractor().apply {
                setDataSource(context, inputUri, null)
            }

            val videoTrackIndex = if (request.audioOnly) -1 else findTrack(extractor, "video/")
            val audioTrackIndex = findTrack(extractor, "audio/")

            if (request.audioOnly && audioTrackIndex == -1) {
                return@withContext SplitResult(
                    success = false,
                    clipsCreated = 0,
                    outputFolderDisplay = outputDisplay,
                    errorMessage = "This video does not contain an audio track to extract."
                )
            }
            if (!request.audioOnly && videoTrackIndex == -1) {
                return@withContext SplitResult(
                    success = false,
                    clipsCreated = 0,
                    outputFolderDisplay = outputDisplay,
                    errorMessage = "No compatible video track found."
                )
            }

            if (videoTrackIndex != -1) extractor.selectTrack(videoTrackIndex)
            if (audioTrackIndex != -1) extractor.selectTrack(audioTrackIndex)

            val videoFormat = if (videoTrackIndex != -1) extractor.getTrackFormat(videoTrackIndex) else null
            val audioFormat = if (audioTrackIndex != -1) extractor.getTrackFormat(audioTrackIndex) else null

            val buffer = ByteBuffer.allocate(BUFFER_SIZE)
            val info = MediaCodec.BufferInfo()

            val isExplicitSegmentMode = (request.mode == SplitMode.MULTI_TRIM || request.mode == SplitMode.CUSTOM_RANGE) &&
                request.manualSegments.isNotEmpty()

            if (isExplicitSegmentMode) {
                // Path B: Explicit Time Ranges / Multi-Trim segments with keyframe alignment
                val segments = request.manualSegments
                    .map { SegmentSpec(it.startUs.coerceIn(0L, durationUs), it.endUs.coerceIn(0L, durationUs)) }
                    .filter { it.endUs > it.startUs }
                if (segments.isEmpty()) {
                    return@withContext SplitResult(
                        success = false,
                        clipsCreated = 0,
                        outputFolderDisplay = outputDisplay,
                        errorMessage = "No valid time segments selected to export."
                    )
                }

                val totalClips = segments.size
                onProgress(SplitProgress(0, 0, totalClips, "Preparing $totalClips segments..."))

                for ((clipIdx, segment) in segments.withIndex()) {
                    checkCancel(isCancelled)

                    val fileName = request.namingConfig.generateFileName(clipIdx, request.audioOnly)
                    val elapsed = System.currentTimeMillis() - startTime
                    val eta = if (clipIdx > 0) (elapsed / clipIdx) * (totalClips - clipIdx) else 0L

                    onProgress(
                        SplitProgress(
                            percent = ((clipIdx * 100) / totalClips).coerceIn(0, 99),
                            currentClip = clipIdx + 1,
                            totalClips = totalClips,
                            status = "Exporting clip ${clipIdx + 1} of $totalClips",
                            currentFileName = fileName,
                            estimatedRemainingMs = eta
                        )
                    )

                    val seg = openSegment(
                        outputDirUri = outputDirUri,
                        fileName = fileName,
                        audioOnly = request.audioOnly,
                        videoFormat = videoFormat,
                        audioFormat = audioFormat,
                        rotationDegrees = rotationDegrees
                    ) ?: return@withContext SplitResult(
                        success = false,
                        clipsCreated = exportedClips.size,
                        outputUris = exportedClips.map { Uri.parse(it.uriString) },
                        exportedClips = exportedClips,
                        outputFolderDisplay = outputDisplay,
                        errorMessage = "Unable to create output file: $fileName"
                    )
                    activeSegment = seg

                    extractor.seekTo(segment.startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

                    var foundStartSync = request.audioOnly
                    var sawVideoDone = request.audioOnly
                    var sawAudioDone = audioTrackIndex == -1

                    while (!(sawVideoDone && sawAudioDone)) {
                        checkCancel(isCancelled)

                        val trackIdx = extractor.sampleTrackIndex
                        if (trackIdx < 0) break

                        val sampleTimeUs = extractor.sampleTime
                        val sampleFlags = extractor.sampleFlags
                        val isVideo = trackIdx == videoTrackIndex
                        val isAudio = trackIdx == audioTrackIndex

                        if (!isVideo && !isAudio) {
                            extractor.advance()
                            continue
                        }

                        // Ensure every video segment begins strictly on a keyframe (SAMPLE_FLAG_SYNC)
                        if (!foundStartSync) {
                            if (isVideo && (sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                                foundStartSync = true
                                seg.clipStartUs = sampleTimeUs
                            } else {
                                extractor.advance()
                                continue
                            }
                        } else if (seg.clipStartUs < 0L) {
                            if (sampleTimeUs < segment.startUs) {
                                extractor.advance()
                                continue
                            }
                            seg.clipStartUs = sampleTimeUs
                        }

                        // Check if we passed the segment end boundary
                        if (sampleTimeUs >= segment.endUs) {
                            if (isVideo) sawVideoDone = true
                            if (isAudio) sawAudioDone = true
                            if (sawVideoDone && sawAudioDone) break
                            extractor.advance()
                            continue
                        }

                        if (isAudio && sampleTimeUs < seg.clipStartUs) {
                            extractor.advance()
                            continue
                        }

                        val bytesRead = extractor.readSampleData(buffer, 0)
                        if (bytesRead < 0) {
                            if (isVideo) sawVideoDone = true
                            if (isAudio) sawAudioDone = true
                            break
                        }

                        writeNormalizedSample(seg, trackIdx, videoTrackIndex, audioTrackIndex, buffer, info, bytesRead, sampleTimeUs, sampleFlags)
                        extractor.advance()
                    }

                    val clip = finalizeSegment(seg, request.audioOnly)
                    activeSegment = null
                    if (clip != null) {
                        exportedClips.add(clip)
                    }
                }
            } else {
                // Path A: Continuous Single-Pass Keyframe-Aligned Splitting
                val isMaxSizeMode = request.mode == SplitMode.MAX_FILE_SIZE
                val maxBytesPerClip = if (isMaxSizeMode) {
                    (request.maxFileSizeMb.coerceAtLeast(1.0) * 1024.0 * 1024.0 * MP4_OVERHEAD_RATIO).toLong()
                } else {
                    Long.MAX_VALUE
                }

                val targetDurationUs: Long = when (request.mode) {
                    SplitMode.BY_PARTS -> {
                        val parts = request.targetParts.coerceAtLeast(1)
                        max(1_000_000L, durationUs / parts)
                    }
                    SplitMode.MAX_FILE_SIZE -> {
                        val effectiveTotalBytes = if (request.audioOnly) {
                            (sourceSizeBytes * 0.15).toLong().coerceAtLeast(1L)
                        } else {
                            sourceSizeBytes.coerceAtLeast(1L)
                        }
                        val estParts = ceil(effectiveTotalBytes.toDouble() / maxBytesPerClip.toDouble()).toInt().coerceAtLeast(1)
                        max(1_000_000L, durationUs / estParts)
                    }
                    else -> max(1_000_000L, request.clipDurationSec.coerceAtLeast(1L) * 1_000_000L)
                }

                var estimatedTotalClips = when (request.mode) {
                    SplitMode.BY_PARTS -> request.targetParts.coerceAtLeast(1)
                    SplitMode.MAX_FILE_SIZE -> {
                        val effectiveTotalBytes = if (request.audioOnly) {
                            (sourceSizeBytes * 0.15).toLong().coerceAtLeast(1L)
                        } else {
                            sourceSizeBytes.coerceAtLeast(1L)
                        }
                        ceil(effectiveTotalBytes.toDouble() / maxBytesPerClip.toDouble()).toInt().coerceAtLeast(1)
                    }
                    else -> ceil(durationUs.toDouble() / targetDurationUs.toDouble()).toInt().coerceAtLeast(1)
                }

                onProgress(SplitProgress(0, 0, estimatedTotalClips, "Preparing lossless split..."))

                extractor.seekTo(0L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

                var clipIndex = 0
                var currentTargetEndUs = if (isMaxSizeMode) Long.MAX_VALUE else targetDurationUs
                var waitingForSyncToSplit = false
                var lastProgressBroadcastMs = 0L

                fun startNextSegment(fileIndex: Int): ActiveSegment? {
                    val fileName = request.namingConfig.generateFileName(fileIndex, request.audioOnly)
                    val displayTotal = max(estimatedTotalClips, fileIndex + 1)
                    val elapsed = System.currentTimeMillis() - startTime
                    val eta = if (fileIndex > 0) (elapsed / fileIndex) * (displayTotal - fileIndex).coerceAtLeast(0) else 0L
                    val pct = if (durationUs > 0L && activeSegment != null) {
                        ((activeSegment!!.clipStartUs + activeSegment!!.lastWrittenUs) * 100L / durationUs).toInt().coerceIn(0, 99)
                    } else {
                        ((fileIndex * 100) / displayTotal).coerceIn(0, 99)
                    }
                    onProgress(
                        SplitProgress(
                            percent = pct,
                            currentClip = fileIndex + 1,
                            totalClips = displayTotal,
                            status = "Exporting clip ${fileIndex + 1} of $displayTotal",
                            currentFileName = fileName,
                            estimatedRemainingMs = eta
                        )
                    )
                    return openSegment(
                        outputDirUri = outputDirUri,
                        fileName = fileName,
                        audioOnly = request.audioOnly,
                        videoFormat = videoFormat,
                        audioFormat = audioFormat,
                        rotationDegrees = rotationDegrees
                    )
                }

                activeSegment = startNextSegment(clipIndex)
                    ?: return@withContext SplitResult(
                        success = false,
                        clipsCreated = 0,
                        outputFolderDisplay = outputDisplay,
                        errorMessage = "Unable to create initial output file."
                    )

                while (true) {
                    checkCancel(isCancelled)

                    val trackIdx = extractor.sampleTrackIndex
                    if (trackIdx < 0) break

                    val sampleTimeUs = extractor.sampleTime
                    val sampleFlags = extractor.sampleFlags
                    val isVideo = trackIdx == videoTrackIndex
                    val isAudio = trackIdx == audioTrackIndex

                    if (!isVideo && !isAudio) {
                        extractor.advance()
                        continue
                    }

                    val seg = activeSegment!!
                    val isSyncFrame = (sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0

                    // Never start a video segment on a predicted (P/B) frame
                    if (!request.audioOnly && seg.clipStartUs < 0L) {
                        if (isVideo && isSyncFrame) {
                            seg.clipStartUs = sampleTimeUs
                        } else {
                            extractor.advance()
                            continue
                        }
                    } else if (request.audioOnly && seg.clipStartUs < 0L) {
                        seg.clipStartUs = sampleTimeUs
                    }

                    val reachedTimeLimit = !isMaxSizeMode &&
                        sampleTimeUs >= currentTargetEndUs &&
                        (request.mode != SplitMode.BY_PARTS || (clipIndex + 1) < request.targetParts)
                    val reachedSizeLimit = isMaxSizeMode && seg.hasWrittenSample && seg.writtenBytes >= maxBytesPerClip

                    if (reachedTimeLimit || reachedSizeLimit) {
                        waitingForSyncToSplit = true
                    }

                    val canCutNow = waitingForSyncToSplit && (
                        (request.audioOnly && isAudio) ||
                        (!request.audioOnly && isVideo && isSyncFrame && seg.hasWrittenSample)
                    )

                    if (canCutNow) {
                        val completed = finalizeSegment(seg, request.audioOnly)
                        activeSegment = null
                        if (completed != null) {
                            exportedClips.add(completed)
                        }
                        clipIndex++
                        if (clipIndex + 1 > estimatedTotalClips) {
                            estimatedTotalClips = clipIndex + 1
                        }
                        currentTargetEndUs = if (isMaxSizeMode) {
                            Long.MAX_VALUE
                        } else {
                            (clipIndex + 1) * targetDurationUs
                        }
                        waitingForSyncToSplit = false

                        val nextSeg = startNextSegment(clipIndex)
                            ?: return@withContext SplitResult(
                                success = false,
                                clipsCreated = exportedClips.size,
                                outputUris = exportedClips.map { Uri.parse(it.uriString) },
                                exportedClips = exportedClips,
                                outputFolderDisplay = outputDisplay,
                                errorMessage = "Unable to create output clip #${clipIndex + 1}."
                            )
                        nextSeg.clipStartUs = sampleTimeUs
                        activeSegment = nextSeg
                    }

                    val bytesRead = extractor.readSampleData(buffer, 0)
                    if (bytesRead < 0) break

                    writeNormalizedSample(
                        seg = activeSegment!!,
                        trackIdx = trackIdx,
                        videoTrackIndex = videoTrackIndex,
                        audioTrackIndex = audioTrackIndex,
                        buffer = buffer,
                        info = info,
                        bytesRead = bytesRead,
                        sampleTimeUs = sampleTimeUs,
                        rawSampleFlags = sampleFlags
                    )

                    val now = System.currentTimeMillis()
                    if (now - lastProgressBroadcastMs >= 250L && durationUs > 0L) {
                        lastProgressBroadcastMs = now
                        val overallPercent = ((sampleTimeUs * 100L) / durationUs).toInt().coerceIn(0, 99)
                        val elapsed = now - startTime
                        val eta = if (overallPercent > 2) {
                            (elapsed * (100 - overallPercent)) / overallPercent
                        } else 0L
                        val displayTotal = max(estimatedTotalClips, clipIndex + 1)
                        onProgress(
                            SplitProgress(
                                percent = overallPercent,
                                currentClip = clipIndex + 1,
                                totalClips = displayTotal,
                                status = "Exporting clip ${clipIndex + 1} of $displayTotal",
                                currentFileName = activeSegment!!.target.fileName,
                                estimatedRemainingMs = eta
                            )
                        )
                    }

                    extractor.advance()
                }

                activeSegment?.let { lastSeg ->
                    val completed = finalizeSegment(lastSeg, request.audioOnly)
                    activeSegment = null
                    if (completed != null) {
                        exportedClips.add(completed)
                    }
                }
            }

            if (exportedClips.isEmpty()) {
                return@withContext SplitResult(
                    success = false,
                    clipsCreated = 0,
                    outputFolderDisplay = outputDisplay,
                    errorMessage = "No clips were generated from this video."
                )
            }

            onProgress(
                SplitProgress(
                    percent = 100,
                    currentClip = exportedClips.size,
                    totalClips = exportedClips.size,
                    status = "Completed",
                    currentFileName = exportedClips.last().displayName,
                    estimatedRemainingMs = 0L
                )
            )

            SplitResult(
                success = true,
                clipsCreated = exportedClips.size,
                outputUris = exportedClips.map { Uri.parse(it.uriString) },
                exportedClips = exportedClips,
                outputFolderDisplay = outputDisplay,
                totalTimeMs = System.currentTimeMillis() - startTime
            )
        } catch (e: CancellationException) {
            abortAndDeleteSegment(activeSegment)
            activeSegment = null
            SplitResult(
                success = false,
                clipsCreated = exportedClips.size,
                outputUris = exportedClips.map { Uri.parse(it.uriString) },
                exportedClips = exportedClips,
                outputFolderDisplay = outputDisplay,
                errorMessage = "Export cancelled",
                totalTimeMs = System.currentTimeMillis() - startTime,
                wasCancelled = true
            )
        } catch (e: Exception) {
            Log.e(TAG, "Split failed", e)
            abortAndDeleteSegment(activeSegment)
            activeSegment = null
            SplitResult(
                success = false,
                clipsCreated = exportedClips.size,
                outputUris = exportedClips.map { Uri.parse(it.uriString) },
                exportedClips = exportedClips,
                outputFolderDisplay = outputDisplay,
                errorMessage = e.message ?: "Unexpected error while splitting video.",
                totalTimeMs = System.currentTimeMillis() - startTime
            )
        } finally {
            abortAndDeleteSegment(activeSegment)
            try { extractor?.release() } catch (_: Exception) {}
        }
    }

    /**
     * Splits video into segments while converting aspect ratio (e.g. 9:16 Fill / 9:16 Fit / 1:1 / 16:9)
     * via Jetpack Media3 Transformer, then publishes each clip immediately to Scoped Storage / SAF.
     */
    private suspend fun splitWithAspectRatioConversion(
        inputUri: Uri,
        outputDirUri: Uri?,
        request: SplitRequest,
        durationUs: Long,
        sourceSizeBytes: Long,
        outputDisplay: String,
        startTime: Long,
        onProgress: (SplitProgress) -> Unit,
        isCancelled: () -> Boolean
    ): SplitResult {
        val segments = computeSegmentsForTranscode(request, durationUs, sourceSizeBytes)
        if (segments.isEmpty()) {
            return SplitResult(
                success = false,
                clipsCreated = 0,
                outputFolderDisplay = outputDisplay,
                errorMessage = "No valid segments to convert."
            )
        }

        val exportedClips = mutableListOf<ExportedClip>()
        val totalClips = segments.size
        val ratioLabel = request.videoAspectRatio.shortLabel

        onProgress(SplitProgress(0, 0, totalClips, "Converting to $ratioLabel..."))

        for ((index, segment) in segments.withIndex()) {
            checkCancel(isCancelled)

            val fileName = request.namingConfig.generateFileName(index, audioOnly = false)
            val tempFile = File(context.cacheDir, "vsp_transcode_${System.currentTimeMillis()}_$index.mp4")
            var target: OutputTarget? = null

            try {
                AspectRatioTranscoder.exportSegmentToTempFile(
                    context = context,
                    inputUri = inputUri,
                    startMs = segment.startUs / 1000L,
                    endMs = segment.endUs / 1000L,
                    aspectRatio = request.videoAspectRatio,
                    tempOutputFile = tempFile,
                    onSegmentProgress = { clipPct ->
                        val overallPct = (((index * 100) + clipPct) / totalClips).coerceIn(0, 99)
                        val elapsed = System.currentTimeMillis() - startTime
                        val eta = if (overallPct > 2) (elapsed * (100 - overallPct)) / overallPct else 0L
                        onProgress(
                            SplitProgress(
                                percent = overallPct,
                                currentClip = index + 1,
                                totalClips = totalClips,
                                status = "Converting clip ${index + 1} of $totalClips ($ratioLabel)",
                                currentFileName = fileName,
                                estimatedRemainingMs = eta
                            )
                        )
                    },
                    isCancelled = isCancelled
                )

                checkCancel(isCancelled)

                // Publish transformed MP4 into MediaStore (with IS_PENDING) or chosen SAF folder
                target = createOutputTarget(outputDirUri, fileName, audioOnly = false)
                    ?: return SplitResult(
                        success = false,
                        clipsCreated = exportedClips.size,
                        outputUris = exportedClips.map { Uri.parse(it.uriString) },
                        exportedClips = exportedClips,
                        outputFolderDisplay = outputDisplay,
                        errorMessage = "Cannot create output file: $fileName"
                    )

                copyTempFileToTarget(tempFile, target)

                if (target.isMediaStore && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.IS_PENDING, 0)
                    }
                    context.contentResolver.update(target.uri, values, null, null)
                } else if (target.legacyFile != null) {
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(target.legacyFile.absolutePath),
                        arrayOf("video/mp4"),
                        null
                    )
                }

                val finalSize = queryFileSize(target.uri).takeIf { it > 0L } ?: tempFile.length()
                exportedClips.add(
                    ExportedClip(
                        uriString = target.uri.toString(),
                        displayName = target.fileName,
                        durationMs = ((segment.endUs - segment.startUs) / 1000L).coerceAtLeast(1000L),
                        sizeBytes = finalSize,
                        isAudioOnly = false
                    )
                )
            } catch (e: CancellationException) {
                target?.let { deleteTarget(it) }
                throw e
            } catch (e: Exception) {
                target?.let { deleteTarget(it) }
                throw e
            } finally {
                if (tempFile.exists()) {
                    tempFile.delete()
                }
            }
        }

        onProgress(
            SplitProgress(
                percent = 100,
                currentClip = exportedClips.size,
                totalClips = exportedClips.size,
                status = "Completed ($ratioLabel)",
                currentFileName = exportedClips.last().displayName,
                estimatedRemainingMs = 0L
            )
        )

        return SplitResult(
            success = true,
            clipsCreated = exportedClips.size,
            outputUris = exportedClips.map { Uri.parse(it.uriString) },
            exportedClips = exportedClips,
            outputFolderDisplay = outputDisplay,
            totalTimeMs = System.currentTimeMillis() - startTime
        )
    }

    private fun computeSegmentsForTranscode(
        request: SplitRequest,
        durationUs: Long,
        sourceSizeBytes: Long
    ): List<SegmentSpec> {
        if ((request.mode == SplitMode.MULTI_TRIM || request.mode == SplitMode.CUSTOM_RANGE) &&
            request.manualSegments.isNotEmpty()
        ) {
            return request.manualSegments
                .map { SegmentSpec(it.startUs.coerceIn(0L, durationUs), it.endUs.coerceIn(0L, durationUs)) }
                .filter { it.endUs > it.startUs }
        }

        val clipLengthUs = when (request.mode) {
            SplitMode.BY_PARTS -> max(1_000_000L, durationUs / request.targetParts.coerceAtLeast(1))
            SplitMode.MAX_FILE_SIZE -> {
                val capBytes = (request.maxFileSizeMb.coerceAtLeast(1.0) * 1024.0 * 1024.0 * MP4_OVERHEAD_RATIO).toLong()
                val estParts = ceil(sourceSizeBytes.coerceAtLeast(1L).toDouble() / capBytes.toDouble()).toInt().coerceAtLeast(1)
                max(1_000_000L, durationUs / estParts)
            }
            else -> max(1_000_000L, request.clipDurationSec.coerceAtLeast(1L) * 1_000_000L)
        }

        val list = mutableListOf<SegmentSpec>()
        var cursor = 0L
        while (cursor < durationUs) {
            val end = min(cursor + clipLengthUs, durationUs)
            if (end - cursor >= 250_000L) {
                list.add(SegmentSpec(cursor, end))
            }
            cursor = end
        }
        return list
    }

    private fun copyTempFileToTarget(sourceFile: File, target: OutputTarget) {
        val pfd = context.contentResolver.openFileDescriptor(target.uri, "w")
            ?: throw IllegalStateException("Unable to open output stream for ${target.fileName}")
        pfd.use { descriptor ->
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(descriptor.fileDescriptor).use { output ->
                    val buf = ByteArray(128 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                    }
                    output.flush()
                }
            }
        }
    }

    private suspend fun checkCancel(isCancelled: () -> Boolean) {
        coroutineContext.ensureActive()
        if (isCancelled()) {
            throw CancellationException("Cancelled by user")
        }
    }

    private fun writeNormalizedSample(
        seg: ActiveSegment,
        trackIdx: Int,
        videoTrackIndex: Int,
        audioTrackIndex: Int,
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo,
        bytesRead: Int,
        sampleTimeUs: Long,
        rawSampleFlags: Int
    ) {
        val rawPts = (sampleTimeUs - seg.clipStartUs).coerceAtLeast(0L)
        val isVideo = trackIdx == videoTrackIndex
        val isAudio = trackIdx == audioTrackIndex

        val normalizedPts = if (isVideo) {
            seg.lastVideoPtsUs = max(seg.lastVideoPtsUs, rawPts)
            rawPts
        } else {
            val safeAudioPts = if (seg.lastAudioPtsUs >= 0L && rawPts < seg.lastAudioPtsUs) {
                seg.lastAudioPtsUs
            } else {
                rawPts
            }
            seg.lastAudioPtsUs = safeAudioPts
            safeAudioPts
        }

        var bufferFlags = 0
        if ((rawSampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
            bufferFlags = bufferFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
        }
        if ((rawSampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0) {
            bufferFlags = bufferFlags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
        }

        info.offset = 0
        info.size = bytesRead
        info.presentationTimeUs = normalizedPts
        info.flags = bufferFlags

        when {
            isVideo && seg.muxerVideoTrack != -1 -> {
                seg.muxer.writeSampleData(seg.muxerVideoTrack, buffer, info)
                seg.hasWrittenSample = true
                seg.writtenBytes += bytesRead
                seg.lastWrittenUs = max(seg.lastWrittenUs, normalizedPts)
            }
            isAudio && seg.muxerAudioTrack != -1 -> {
                seg.muxer.writeSampleData(seg.muxerAudioTrack, buffer, info)
                seg.hasWrittenSample = true
                seg.writtenBytes += bytesRead
                seg.lastWrittenUs = max(seg.lastWrittenUs, normalizedPts)
            }
        }
    }

    private fun openSegment(
        outputDirUri: Uri?,
        fileName: String,
        audioOnly: Boolean,
        videoFormat: MediaFormat?,
        audioFormat: MediaFormat?,
        rotationDegrees: Int
    ): ActiveSegment? {
        val target = createOutputTarget(outputDirUri, fileName, audioOnly) ?: return null
        val pfd = try {
            context.contentResolver.openFileDescriptor(target.uri, "w")
        } catch (e: Exception) {
            Log.e(TAG, "openFileDescriptor failed for ${target.uri}", e)
            deleteTarget(target)
            null
        } ?: run {
            deleteTarget(target)
            return null
        }

        return try {
            val muxer = MediaMuxer(pfd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            if (!audioOnly && rotationDegrees != 0) {
                try {
                    muxer.setOrientationHint(rotationDegrees)
                } catch (_: Exception) {}
            }
            val muxerVideoTrack = if (!audioOnly && videoFormat != null) muxer.addTrack(videoFormat) else -1
            val muxerAudioTrack = if (audioFormat != null) muxer.addTrack(audioFormat) else -1
            muxer.start()
            ActiveSegment(
                target = target,
                pfd = pfd,
                muxer = muxer,
                muxerVideoTrack = muxerVideoTrack,
                muxerAudioTrack = muxerAudioTrack,
                muxerStarted = true
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize MediaMuxer for $fileName", e)
            try { pfd.close() } catch (_: Exception) {}
            deleteTarget(target)
            null
        }
    }

    private fun finalizeSegment(seg: ActiveSegment, audioOnly: Boolean): ExportedClip? {
        if (!seg.hasWrittenSample) {
            abortAndDeleteSegment(seg)
            return null
        }

        try {
            if (seg.muxerStarted) {
                seg.muxer.stop()
            }
        } catch (e: Exception) {
            Log.w(TAG, "muxer.stop() failed for ${seg.target.fileName}", e)
            abortAndDeleteSegment(seg)
            return null
        } finally {
            try { seg.muxer.release() } catch (_: Exception) {}
            try { seg.pfd.close() } catch (_: Exception) {}
        }

        if (seg.target.isMediaStore && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                context.contentResolver.update(seg.target.uri, values, null, null)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear IS_PENDING for ${seg.target.uri}", e)
            }
        } else if (seg.target.legacyFile != null) {
            val mime = if (audioOnly) "audio/mp4" else "video/mp4"
            MediaScannerConnection.scanFile(
                context,
                arrayOf(seg.target.legacyFile.absolutePath),
                arrayOf(mime),
                null
            )
        }

        val actualSize = queryFileSize(seg.target.uri).takeIf { it > 0L } ?: seg.writtenBytes
        return ExportedClip(
            uriString = seg.target.uri.toString(),
            displayName = seg.target.fileName,
            durationMs = (seg.lastWrittenUs / 1000L).coerceAtLeast(1000L),
            sizeBytes = actualSize,
            isAudioOnly = audioOnly
        )
    }

    private fun abortAndDeleteSegment(seg: ActiveSegment?) {
        if (seg == null) return
        try {
            if (seg.muxerStarted && seg.hasWrittenSample) {
                seg.muxer.stop()
            }
        } catch (_: Exception) {}
        try { seg.muxer.release() } catch (_: Exception) {}
        try { seg.pfd.close() } catch (_: Exception) {}
        deleteTarget(seg.target)
    }

    private fun createOutputTarget(outputDirUri: Uri?, fileName: String, audioOnly: Boolean): OutputTarget? {
        val mime = if (audioOnly) "audio/mp4" else "video/mp4"
        if (outputDirUri != null) {
            val uri = createSafFile(outputDirUri, fileName, mime) ?: return null
            return OutputTarget(uri = uri, fileName = fileName, isMediaStore = false)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = if (audioOnly) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val relativePath = if (audioOnly) {
                "${Environment.DIRECTORY_MUSIC}/VideoSplitterPro"
            } else {
                "${Environment.DIRECTORY_MOVIES}/VideoSplitterPro"
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = try {
                context.contentResolver.insert(collection, values)
            } catch (e: Exception) {
                Log.e(TAG, "MediaStore insert failed for $fileName", e)
                null
            } ?: return null

            return OutputTarget(uri = uri, fileName = fileName, isMediaStore = true)
        } else {
            val baseDir = context.getExternalFilesDir(
                if (audioOnly) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
            ) ?: context.filesDir
            val targetDir = File(baseDir, "VideoSplitterPro").apply { mkdirs() }
            var candidate = File(targetDir, fileName)
            var counter = 1
            while (candidate.exists() && counter <= 50) {
                val base = fileName.substringBeforeLast(".")
                val ext = fileName.substringAfterLast(".", if (audioOnly) "m4a" else "mp4")
                candidate = File(targetDir, "${base}_$counter.$ext")
                counter++
            }
            return OutputTarget(
                uri = Uri.fromFile(candidate),
                fileName = candidate.name,
                isMediaStore = false,
                legacyFile = candidate
            )
        }
    }

    private fun createSafFile(dirUri: Uri, fileName: String, mime: String): Uri? {
        var finalName = fileName
        var counter = 1
        while (counter <= 50) {
            val uri = try {
                val docUri = DocumentsContract.buildDocumentUriUsingTree(
                    dirUri,
                    DocumentsContract.getTreeDocumentId(dirUri)
                )
                DocumentsContract.createDocument(
                    context.contentResolver,
                    docUri,
                    mime,
                    finalName
                )
            } catch (e: Exception) {
                Log.e(TAG, "SAF createDocument failed for $finalName", e)
                null
            }
            if (uri != null) return uri
            val nameWithoutExt = fileName.substringBeforeLast(".")
            val ext = fileName.substringAfterLast(".", "mp4")
            finalName = "${nameWithoutExt}_${counter}.$ext"
            counter++
        }
        return null
    }

    private fun deleteTarget(target: OutputTarget) {
        try {
            when {
                target.isMediaStore -> context.contentResolver.delete(target.uri, null, null)
                target.legacyFile != null -> target.legacyFile.delete()
                else -> DocumentsContract.deleteDocument(context.contentResolver, target.uri)
            }
        } catch (_: Exception) {}
    }

    private fun findTrack(extractor: MediaExtractor, mimePrefix: String): Int {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith(mimePrefix)) return i
        }
        return -1
    }

    private fun extractMeta(uri: Uri): Pair<Long, Int>? {
        return try {
            MediaMetadataRetriever().use { retriever ->
                retriever.setDataSource(context, uri)
                val durationMs = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_DURATION
                )?.toLongOrNull() ?: return null
                val rotation = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION
                )?.toIntOrNull() ?: 0
                Pair(durationMs * 1000L, rotation)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun queryFileSize(uri: Uri): Long {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (idx != -1 && cursor.moveToFirst()) cursor.getLong(idx) else 0L
            } ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    private fun resolveOutputFolderDisplay(outputDirUri: Uri?, audioOnly: Boolean): String {
        if (outputDirUri == null) {
            return if (audioOnly) GALLERY_AUDIO_SUBFOLDER else GALLERY_VIDEO_SUBFOLDER
        }
        return try {
            val docId = DocumentsContract.getTreeDocumentId(outputDirUri)
            docId.substringAfter(":", docId).ifBlank { "Custom Folder" }
        } catch (_: Exception) {
            "Custom Folder"
        }
    }
}
