package com.videosplitter.pro

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.videosplitter.pro.data.SavedSplitProfile
import com.videosplitter.pro.data.SplitProfileRepository
import com.videosplitter.pro.splitter.CustomTimeRange
import com.videosplitter.pro.splitter.ExportedClip
import com.videosplitter.pro.splitter.NamingConfig
import com.videosplitter.pro.splitter.OutputEstimate
import com.videosplitter.pro.splitter.SegmentSpec
import com.videosplitter.pro.splitter.SocialPreset
import com.videosplitter.pro.splitter.SplitMode
import com.videosplitter.pro.splitter.SplitRequest
import com.videosplitter.pro.splitter.TimelineSegment
import com.videosplitter.pro.splitter.VideoAspectRatio
import com.videosplitter.pro.splitter.VideoSplitterEngine
import com.videosplitter.pro.util.MediaInfoExtractor
import com.videosplitter.pro.util.StorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

enum class AppTheme { SYSTEM, LIGHT, DARK }

data class UiState(
    val selectedVideoUri: Uri? = null,
    val selectedVideoName: String? = null,
    val videoDurationMs: Long = 0L,
    val videoDurationSec: Long? = null,
    val videoResolution: String? = null,
    val videoSizeBytes: Long = 0L,
    val videoSizeMb: Double? = null,
    val videoHasAudio: Boolean = true,

    val outputFolderUri: Uri? = null,
    val outputFolderName: String? = null,

    val splitMode: SplitMode = SplitMode.SOCIAL_PRESETS,
    val selectedPreset: SocialPreset = SocialPreset.WHATSAPP_60,
    val customHours: Int = 0,
    val customMinutes: Int = 1,
    val customSeconds: Int = 0,

    // Custom Time Required Splitting (exact Start -> End time ranges + optional sub-split)
    val customTimeRanges: List<CustomTimeRange> = listOf(CustomTimeRange(startSec = 0L, endSec = 30L)),
    val customRangeSubSplitEnabled: Boolean = false,
    val customRangeSubSplitSec: Long = 30L,

    val targetParts: Int = 4,
    val maxFileSizeMb: Double = 25.0,

    // Video Format / Aspect Ratio (e.g. Original, 9:16 Fill, 9:16 Fit, 1:1, 16:9)
    val videoAspectRatio: VideoAspectRatio = VideoAspectRatio.ORIGINAL,

    // Multi-Trim & Timeline state
    val scrubberPositionMs: Long = 0L,
    val scrubberThumbnail: Bitmap? = null,
    val splitMarkersMs: List<Long> = emptyList(),
    val skippedSegmentIndices: Set<Int> = emptySet(),

    // Pro options
    val audioOnly: Boolean = false,
    val namingConfig: NamingConfig = NamingConfig(),
    val savedProfiles: List<SavedSplitProfile> = emptyList(),
    val activeProfileId: String? = null,

    // Pre-export storage validation
    val storageWarning: String? = null,
    val availableStorageBytes: Long = 0L,

    // Processing state
    val isProcessing: Boolean = false,
    val progressPercent: Int = 0,
    val currentClip: Int = 0,
    val totalClips: Int = 0,
    val statusText: String = "",
    val currentFileName: String = "",
    val estimatedRemainingMs: Long = 0L,

    // Completion state
    val isCompleted: Boolean = false,
    val clipsCreated: Int = 0,
    val createdClipUris: List<Uri> = emptyList(),
    val exportedClips: List<ExportedClip> = emptyList(),
    val completedFolderDisplay: String = "",
    val processingTimeMs: Long = 0L,
    val errorMessage: String? = null,

    val appTheme: AppTheme = AppTheme.SYSTEM
) {
    val customDurationSec: Long
        get() = (customHours * 3600L) + (customMinutes * 60L) + customSeconds

    val resolvedCustomRangeSpecs: List<SegmentSpec>
        get() {
            val maxDurUs = if (videoDurationMs > 0L) videoDurationMs * 1000L else Long.MAX_VALUE
            val results = mutableListOf<SegmentSpec>()
            val intervalUs = customRangeSubSplitSec.coerceAtLeast(1L) * 1_000_000L

            customTimeRanges.forEach { range ->
                val startUs = (range.startSec * 1_000_000L).coerceIn(0L, maxDurUs)
                val endUs = (range.endSec * 1_000_000L).coerceIn(0L, maxDurUs)
                if (endUs > startUs) {
                    if (customRangeSubSplitEnabled && intervalUs > 0L) {
                        var cursor = startUs
                        while (cursor < endUs) {
                            val chunkEnd = min(cursor + intervalUs, endUs)
                            if (chunkEnd - cursor >= 500_000L) {
                                results.add(SegmentSpec(cursor, chunkEnd))
                            }
                            cursor = chunkEnd
                        }
                    } else {
                        results.add(SegmentSpec(startUs, endUs))
                    }
                }
            }
            return results
        }

    val effectiveClipDurationSec: Long
        get() = when (splitMode) {
            SplitMode.SOCIAL_PRESETS -> selectedPreset.durationSec
            SplitMode.CUSTOM_DURATION -> customDurationSec.coerceAtLeast(1L)
            SplitMode.CUSTOM_RANGE -> {
                val specs = resolvedCustomRangeSpecs
                if (specs.isEmpty()) 0L else (specs.sumOf { it.durationUs } / specs.size / 1_000_000L).coerceAtLeast(1L)
            }
            SplitMode.BY_PARTS -> {
                val dur = videoDurationSec ?: 60L
                max(1L, dur / targetParts.coerceAtLeast(1))
            }
            SplitMode.MAX_FILE_SIZE -> {
                val dur = videoDurationSec ?: 60L
                val totalMb = effectiveSourceSizeMb()
                if (totalMb > 0.0 && maxFileSizeMb > 0.0) {
                    val estClips = ceil(totalMb / (maxFileSizeMb * 0.95)).toInt().coerceAtLeast(1)
                    max(1L, dur / estClips)
                } else 60L
            }
            SplitMode.MULTI_TRIM -> {
                val active = timelineSegments.filter { it.isIncluded }
                if (active.isEmpty()) 0L else (active.sumOf { it.durationMs } / active.size / 1000L).coerceAtLeast(1L)
            }
        }

    val timelineSegments: List<TimelineSegment>
        get() {
            if (videoDurationMs <= 0L) return emptyList()
            val boundaries = buildList {
                add(0L)
                addAll(splitMarkersMs.filter { it in 500L until (videoDurationMs - 500L) }.sorted().distinct())
                add(videoDurationMs)
            }
            return boundaries.zipWithNext().mapIndexed { index, (start, end) ->
                TimelineSegment(
                    index = index,
                    startMs = start,
                    endMs = end,
                    isIncluded = index !in skippedSegmentIndices
                )
            }
        }

    val displayOutputFolder: String
        get() = outputFolderName ?: if (audioOnly) {
            "${VideoSplitterEngine.GALLERY_AUDIO_SUBFOLDER} (Music)"
        } else {
            "${VideoSplitterEngine.GALLERY_VIDEO_SUBFOLDER} (Gallery)"
        }

    val canStart: Boolean
        get() {
            if (selectedVideoUri == null || videoDurationMs <= 0L) return false
            if (storageWarning != null) return false
            if (audioOnly && !videoHasAudio) return false
            return when (splitMode) {
                SplitMode.SOCIAL_PRESETS -> selectedPreset.durationSec > 0L
                SplitMode.CUSTOM_DURATION -> customDurationSec > 0L
                SplitMode.CUSTOM_RANGE -> resolvedCustomRangeSpecs.isNotEmpty()
                SplitMode.BY_PARTS -> targetParts >= 1
                SplitMode.MAX_FILE_SIZE -> maxFileSizeMb >= 1.0
                SplitMode.MULTI_TRIM -> timelineSegments.any { it.isIncluded && it.durationMs >= 500L }
            }
        }

    val outputEstimate: OutputEstimate
        get() {
            val firstFile = namingConfig.generateFileName(0, audioOnly)
            val totalSec = (videoDurationMs / 1000.0).coerceAtLeast(0.0)
            val effectiveMb = effectiveSourceSizeMb()
            val ratioLabel = if (audioOnly) "M4A Audio" else videoAspectRatio.shortLabel

            if (videoDurationMs <= 0L) {
                return OutputEstimate(
                    firstFileName = firstFile,
                    clipCount = 0,
                    approxSizeMbPerClip = 0.0,
                    effectiveClipDurationSec = effectiveClipDurationSec.toDouble(),
                    isAudioOnly = audioOnly,
                    aspectRatioLabel = ratioLabel
                )
            }

            return when (splitMode) {
                SplitMode.SOCIAL_PRESETS -> {
                    val segSec = selectedPreset.durationSec.toDouble().coerceAtLeast(1.0)
                    val count = ceil(totalSec / segSec).toInt().coerceAtLeast(1)
                    OutputEstimate(
                        firstFileName = firstFile,
                        clipCount = count,
                        approxSizeMbPerClip = if (effectiveMb > 0) effectiveMb / count else 0.0,
                        effectiveClipDurationSec = segSec,
                        isAudioOnly = audioOnly,
                        aspectRatioLabel = ratioLabel
                    )
                }
                SplitMode.CUSTOM_DURATION -> {
                    val segSec = customDurationSec.toDouble().coerceAtLeast(1.0)
                    val count = ceil(totalSec / segSec).toInt().coerceAtLeast(1)
                    OutputEstimate(
                        firstFileName = firstFile,
                        clipCount = count,
                        approxSizeMbPerClip = if (effectiveMb > 0) effectiveMb / count else 0.0,
                        effectiveClipDurationSec = segSec,
                        isAudioOnly = audioOnly,
                        aspectRatioLabel = ratioLabel
                    )
                }
                SplitMode.CUSTOM_RANGE -> {
                    val specs = resolvedCustomRangeSpecs
                    val count = specs.size
                    val includedDurationSec = specs.sumOf { it.durationUs } / 1_000_000.0
                    val ratio = if (totalSec > 0) (includedDurationSec / totalSec).coerceIn(0.0, 1.0) else 0.0
                    val avgMb = if (count > 0 && effectiveMb > 0) (effectiveMb * ratio) / count else 0.0
                    val avgSec = if (count > 0) includedDurationSec / count else 0.0
                    OutputEstimate(
                        firstFileName = firstFile,
                        clipCount = count,
                        approxSizeMbPerClip = avgMb,
                        effectiveClipDurationSec = avgSec,
                        isAudioOnly = audioOnly,
                        aspectRatioLabel = ratioLabel
                    )
                }
                SplitMode.BY_PARTS -> {
                    val count = targetParts.coerceAtLeast(1)
                    OutputEstimate(
                        firstFileName = firstFile,
                        clipCount = count,
                        approxSizeMbPerClip = if (effectiveMb > 0) effectiveMb / count else 0.0,
                        effectiveClipDurationSec = totalSec / count,
                        isAudioOnly = audioOnly,
                        aspectRatioLabel = ratioLabel
                    )
                }
                SplitMode.MAX_FILE_SIZE -> {
                    val capMb = (maxFileSizeMb * 0.95).coerceAtLeast(0.5)
                    val count = if (effectiveMb > 0) ceil(effectiveMb / capMb).toInt().coerceAtLeast(1) else 1
                    val avgMb = if (effectiveMb > 0) (effectiveMb / count).coerceAtMost(maxFileSizeMb) else maxFileSizeMb
                    OutputEstimate(
                        firstFileName = firstFile,
                        clipCount = count,
                        approxSizeMbPerClip = avgMb,
                        effectiveClipDurationSec = totalSec / count,
                        isAudioOnly = audioOnly,
                        aspectRatioLabel = ratioLabel
                    )
                }
                SplitMode.MULTI_TRIM -> {
                    val included = timelineSegments.filter { it.isIncluded }
                    val count = included.size
                    val includedDurationSec = included.sumOf { it.durationMs } / 1000.0
                    val ratio = if (totalSec > 0) (includedDurationSec / totalSec).coerceIn(0.0, 1.0) else 0.0
                    val avgMb = if (count > 0 && effectiveMb > 0) (effectiveMb * ratio) / count else 0.0
                    val avgSec = if (count > 0) includedDurationSec / count else 0.0
                    OutputEstimate(
                        firstFileName = firstFile,
                        clipCount = count,
                        approxSizeMbPerClip = avgMb,
                        effectiveClipDurationSec = avgSec,
                        isAudioOnly = audioOnly,
                        aspectRatioLabel = ratioLabel
                    )
                }
            }
        }

    private fun effectiveSourceSizeMb(): Double {
        val rawMb = videoSizeMb ?: 0.0
        return if (audioOnly) rawMb * 0.14 else rawMb
    }
}

class SplitterViewModel(application: Application) : AndroidViewModel(application) {

    private val profileRepository = SplitProfileRepository(application)
    private val _uiState = MutableStateFlow(
        UiState(
            savedProfiles = profileRepository.loadProfiles(),
            availableStorageBytes = StorageHelper.getAvailableStorageBytes(application)
        )
    )
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private var thumbnailJob: Job? = null

    fun onVideoSelected(uri: Uri, context: Context) {
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) { MediaInfoExtractor.extract(context, uri) }
            val name = info?.displayName ?: getFileName(context, uri) ?: "Selected_Video.mp4"
            val durationMs = info?.durationMs ?: 0L
            val durationSec = (durationMs / 1000L).coerceAtLeast(1L)
            val sizeBytes = info?.sizeBytes ?: 0L
            val currentAudioOnly = _uiState.value.audioOnly
            val storageCheck = StorageHelper.checkAvailableStorage(context, sizeBytes, currentAudioOnly)

            val initialMarkers = if (durationMs >= 4000L) listOf(durationMs / 2L) else emptyList()
            val initialRangeEnd = min(60L, durationSec)

            _uiState.update { state ->
                state.copy(
                    selectedVideoUri = uri,
                    selectedVideoName = name,
                    videoDurationMs = durationMs,
                    videoDurationSec = info?.durationSec,
                    videoResolution = info?.resolution,
                    videoSizeBytes = sizeBytes,
                    videoSizeMb = info?.sizeMb,
                    videoHasAudio = info?.hasAudioTrack ?: true,
                    scrubberPositionMs = 0L,
                    splitMarkersMs = initialMarkers,
                    skippedSegmentIndices = emptySet(),
                    customTimeRanges = listOf(CustomTimeRange(startSec = 0L, endSec = initialRangeEnd)),
                    availableStorageBytes = storageCheck.availableBytes,
                    storageWarning = if (storageCheck.hasEnoughSpace) null else {
                        "Low storage: ${StorageHelper.formatBytes(storageCheck.availableBytes)} free, need > ${StorageHelper.formatBytes(storageCheck.requiredBytes)}"
                    },
                    namingConfig = state.namingConfig.copy(
                        baseName = NamingConfig.sanitizeFileName(name.substringBeforeLast("."))
                    )
                )
            }
            loadThumbnailAt(uri, 0L)
        }
    }

    fun onOutputFolderSelected(uri: Uri) {
        val label = try {
            val docId = DocumentsContract.getTreeDocumentId(uri)
            docId.substringAfter(":", docId).ifBlank { "Custom Folder" }
        } catch (_: Exception) {
            "Custom Folder"
        }
        _uiState.update { it.copy(outputFolderUri = uri, outputFolderName = label) }
    }

    fun clearCustomOutputFolder() {
        _uiState.update { it.copy(outputFolderUri = null, outputFolderName = null) }
    }

    fun selectSplitMode(mode: SplitMode) {
        _uiState.update { it.copy(splitMode = mode, activeProfileId = null) }
    }

    fun selectSocialPreset(preset: SocialPreset) {
        _uiState.update {
            it.copy(
                splitMode = SplitMode.SOCIAL_PRESETS,
                selectedPreset = preset,
                activeProfileId = null
            )
        }
    }

    fun selectVideoAspectRatio(ratio: VideoAspectRatio) {
        _uiState.update {
            it.copy(
                videoAspectRatio = ratio,
                activeProfileId = null
            )
        }
    }

    fun updateCustomDuration(hours: Int, minutes: Int, seconds: Int) {
        _uiState.update {
            it.copy(
                customHours = hours.coerceIn(0, 23),
                customMinutes = minutes.coerceIn(0, 59),
                customSeconds = seconds.coerceIn(0, 59),
                activeProfileId = null
            )
        }
    }

    fun addCustomTimeRange() {
        _uiState.update { state ->
            val maxSec = (state.videoDurationSec ?: 300L).coerceAtLeast(2L)
            val lastEnd = state.customTimeRanges.lastOrNull()?.endSec ?: 0L
            val nextStart = lastEnd.coerceIn(0L, (maxSec - 1L).coerceAtLeast(0L))
            val nextEnd = min(nextStart + 30L, maxSec).coerceAtLeast(nextStart + 1L)
            state.copy(
                customTimeRanges = state.customTimeRanges + CustomTimeRange(
                    startSec = nextStart,
                    endSec = nextEnd
                )
            )
        }
    }

    fun updateCustomTimeRange(id: String, startSec: Long, endSec: Long) {
        _uiState.update { state ->
            val maxSec = (state.videoDurationSec ?: 86399L).coerceAtLeast(1L)
            val clampedStart = startSec.coerceIn(0L, maxSec)
            val clampedEnd = endSec.coerceIn(0L, maxSec)
            state.copy(
                customTimeRanges = state.customTimeRanges.map { r ->
                    if (r.id == id) r.copy(startSec = clampedStart, endSec = clampedEnd) else r
                }
            )
        }
    }

    fun removeCustomTimeRange(id: String) {
        _uiState.update { state ->
            if (state.customTimeRanges.size <= 1) return@update state
            state.copy(customTimeRanges = state.customTimeRanges.filterNot { it.id == id })
        }
    }

    fun updateCustomRangeSubSplit(enabled: Boolean, intervalSec: Long) {
        _uiState.update {
            it.copy(
                customRangeSubSplitEnabled = enabled,
                customRangeSubSplitSec = intervalSec.coerceIn(1L, 36000L)
            )
        }
    }

    fun updateTargetParts(parts: Int) {
        _uiState.update { it.copy(targetParts = parts.coerceIn(1, 500), activeProfileId = null) }
    }

    fun updateMaxFileSizeMb(mb: Double) {
        _uiState.update { it.copy(maxFileSizeMb = mb.coerceIn(1.0, 4096.0), activeProfileId = null) }
    }

    fun updateScrubberPosition(positionMs: Long) {
        val uri = _uiState.value.selectedVideoUri
        val clamped = positionMs.coerceIn(0L, _uiState.value.videoDurationMs.coerceAtLeast(0L))
        _uiState.update { it.copy(scrubberPositionMs = clamped) }
        if (uri != null) {
            loadThumbnailAt(uri, clamped * 1000L)
        }
    }

    fun addSplitMarkerAtScrubber() {
        _uiState.update { state ->
            val pos = state.scrubberPositionMs
            val dur = state.videoDurationMs
            if (dur <= 1000L || pos <= 500L || pos >= dur - 500L) return@update state
            if (state.splitMarkersMs.any { kotlin.math.abs(it - pos) < 500L }) return@update state
            state.copy(
                splitMarkersMs = (state.splitMarkersMs + pos).sorted(),
                skippedSegmentIndices = emptySet()
            )
        }
    }

    fun removeSplitMarker(markerMs: Long) {
        _uiState.update { state ->
            state.copy(
                splitMarkersMs = state.splitMarkersMs.filterNot { it == markerMs },
                skippedSegmentIndices = emptySet()
            )
        }
    }

    fun clearAllSplitMarkers() {
        _uiState.update { it.copy(splitMarkersMs = emptyList(), skippedSegmentIndices = emptySet()) }
    }

    fun toggleSegmentIncluded(segmentIndex: Int) {
        _uiState.update { state ->
            val next = state.skippedSegmentIndices.toMutableSet()
            if (segmentIndex in next) next.remove(segmentIndex) else next.add(segmentIndex)
            state.copy(skippedSegmentIndices = next)
        }
    }

    fun setAudioOnly(enabled: Boolean) {
        val ctx = getApplication<Application>()
        _uiState.update { state ->
            val storageCheck = if (state.videoSizeBytes > 0L) {
                StorageHelper.checkAvailableStorage(ctx, state.videoSizeBytes, enabled)
            } else null
            state.copy(
                audioOnly = enabled,
                activeProfileId = null,
                storageWarning = if (storageCheck == null || storageCheck.hasEnoughSpace) null else {
                    "Low storage: ${StorageHelper.formatBytes(storageCheck.availableBytes)} free, need > ${StorageHelper.formatBytes(storageCheck.requiredBytes)}"
                }
            )
        }
    }

    fun updateNamingConfig(config: NamingConfig) {
        _uiState.update { it.copy(namingConfig = config) }
    }

    fun saveCurrentProfile(name: String) {
        val cleanName = name.trim().ifBlank { return }
        val state = _uiState.value
        val profile = SavedSplitProfile(
            name = cleanName,
            mode = state.splitMode,
            socialPreset = state.selectedPreset,
            clipDurationSec = if (state.splitMode == SplitMode.SOCIAL_PRESETS) {
                state.selectedPreset.durationSec
            } else {
                state.customDurationSec.coerceAtLeast(1L)
            },
            targetParts = state.targetParts,
            maxFileSizeMb = state.maxFileSizeMb,
            videoAspectRatio = state.videoAspectRatio,
            audioOnly = state.audioOnly,
            namingConfig = state.namingConfig
        )
        val updated = profileRepository.saveProfile(profile)
        _uiState.update { it.copy(savedProfiles = updated, activeProfileId = profile.id) }
    }

    fun applyProfile(profile: SavedSplitProfile) {
        val hours = (profile.clipDurationSec / 3600L).toInt()
        val mins = ((profile.clipDurationSec % 3600L) / 60L).toInt()
        val secs = (profile.clipDurationSec % 60L).toInt()
        val ctx = getApplication<Application>()

        _uiState.update { state ->
            val storageCheck = if (state.videoSizeBytes > 0L) {
                StorageHelper.checkAvailableStorage(ctx, state.videoSizeBytes, profile.audioOnly)
            } else null
            state.copy(
                splitMode = profile.mode,
                selectedPreset = profile.socialPreset,
                customHours = hours,
                customMinutes = mins,
                customSeconds = secs,
                targetParts = profile.targetParts,
                maxFileSizeMb = profile.maxFileSizeMb,
                videoAspectRatio = profile.videoAspectRatio,
                audioOnly = profile.audioOnly,
                namingConfig = profile.namingConfig,
                activeProfileId = profile.id,
                storageWarning = if (storageCheck == null || storageCheck.hasEnoughSpace) null else {
                    "Low storage: ${StorageHelper.formatBytes(storageCheck.availableBytes)} free, need > ${StorageHelper.formatBytes(storageCheck.requiredBytes)}"
                }
            )
        }
    }

    fun deleteProfile(profileId: String) {
        val updated = profileRepository.deleteProfile(profileId)
        _uiState.update {
            it.copy(
                savedProfiles = updated,
                activeProfileId = if (it.activeProfileId == profileId) null else it.activeProfileId
            )
        }
    }

    fun buildSplitRequest(context: Context): SplitRequest? {
        val state = _uiState.value
        if (state.selectedVideoUri == null) return null

        val check = StorageHelper.checkAvailableStorage(context, state.videoSizeBytes, state.audioOnly)
        if (!check.hasEnoughSpace) {
            _uiState.update {
                it.copy(
                    availableStorageBytes = check.availableBytes,
                    storageWarning = "Insufficient storage: ${StorageHelper.formatBytes(check.availableBytes)} free, need > ${StorageHelper.formatBytes(check.requiredBytes)}."
                )
            }
            return null
        }

        val manualSpecs = when (state.splitMode) {
            SplitMode.MULTI_TRIM -> state.timelineSegments
                .filter { it.isIncluded && it.durationMs >= 500L }
                .map { SegmentSpec(startUs = it.startMs * 1000L, endUs = it.endMs * 1000L) }
            SplitMode.CUSTOM_RANGE -> state.resolvedCustomRangeSpecs
            else -> emptyList()
        }

        return SplitRequest(
            mode = state.splitMode,
            clipDurationSec = when (state.splitMode) {
                SplitMode.SOCIAL_PRESETS -> state.selectedPreset.durationSec
                SplitMode.CUSTOM_DURATION -> state.customDurationSec.coerceAtLeast(1L)
                else -> state.effectiveClipDurationSec.coerceAtLeast(1L)
            },
            targetParts = state.targetParts,
            maxFileSizeMb = state.maxFileSizeMb,
            manualSegments = manualSpecs,
            videoAspectRatio = if (state.audioOnly) VideoAspectRatio.ORIGINAL else state.videoAspectRatio,
            audioOnly = state.audioOnly,
            namingConfig = state.namingConfig
        )
    }

    fun setTheme(theme: AppTheme) {
        _uiState.update { it.copy(appTheme = theme) }
    }

    fun setProcessing(processing: Boolean) {
        _uiState.update {
            it.copy(
                isProcessing = processing,
                isCompleted = false,
                errorMessage = null,
                progressPercent = 0,
                currentClip = 0,
                totalClips = 0,
                statusText = if (processing) {
                    if (!it.audioOnly && it.videoAspectRatio != VideoAspectRatio.ORIGINAL) {
                        "Preparing ${it.videoAspectRatio.shortLabel} export..."
                    } else {
                        "Initializing lossless muxer..."
                    }
                } else "",
                currentFileName = "",
                estimatedRemainingMs = 0L,
                createdClipUris = emptyList(),
                exportedClips = emptyList()
            )
        }
    }

    fun updateProgress(
        percent: Int,
        currentClip: Int,
        totalClips: Int,
        status: String,
        fileName: String,
        etaMs: Long
    ) {
        _uiState.update {
            it.copy(
                progressPercent = percent,
                currentClip = currentClip,
                totalClips = totalClips,
                statusText = status,
                currentFileName = fileName,
                estimatedRemainingMs = etaMs
            )
        }
    }

    fun onSplitFinished(
        success: Boolean,
        wasCancelled: Boolean,
        clipsCreated: Int,
        outputUris: List<Uri>,
        exportedClips: List<ExportedClip>,
        outputFolderDisplay: String,
        error: String?,
        timeMs: Long
    ) {
        if (wasCancelled) {
            _uiState.update {
                it.copy(
                    isProcessing = false,
                    isCompleted = false,
                    errorMessage = null,
                    progressPercent = 0
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                isProcessing = false,
                isCompleted = success,
                clipsCreated = clipsCreated,
                createdClipUris = outputUris,
                exportedClips = exportedClips,
                completedFolderDisplay = outputFolderDisplay.ifBlank { it.displayOutputFolder },
                processingTimeMs = timeMs,
                errorMessage = if (success) null else error,
                progressPercent = if (success) 100 else it.progressPercent
            )
        }
    }

    fun resetForAnotherVideo() {
        val ctx = getApplication<Application>()
        _uiState.update { state ->
            UiState(
                splitMode = state.splitMode,
                selectedPreset = state.selectedPreset,
                customHours = state.customHours,
                customMinutes = state.customMinutes,
                customSeconds = state.customSeconds,
                targetParts = state.targetParts,
                maxFileSizeMb = state.maxFileSizeMb,
                videoAspectRatio = state.videoAspectRatio,
                audioOnly = state.audioOnly,
                namingConfig = state.namingConfig,
                savedProfiles = state.savedProfiles,
                outputFolderUri = state.outputFolderUri,
                outputFolderName = state.outputFolderName,
                availableStorageBytes = StorageHelper.getAvailableStorageBytes(ctx),
                appTheme = state.appTheme
            )
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null, isCompleted = false) }
    }

    private fun loadThumbnailAt(uri: Uri, timeUs: Long) {
        thumbnailJob?.cancel()
        thumbnailJob = viewModelScope.launch {
            delay(80L)
            val bmp = MediaInfoExtractor.extractThumbnailAt(getApplication(), uri, timeUs)
            if (bmp != null) {
                _uiState.update { it.copy(scrubberThumbnail = bmp) }
            }
        }
    }

    private fun getFileName(context: Context, uri: Uri): String? {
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
}
