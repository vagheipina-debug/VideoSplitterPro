package com.videosplitter.pro.splitter

import java.io.Serializable
import java.util.UUID

enum class SplitMode(val label: String) {
    SOCIAL_PRESETS("Social"),
    CUSTOM_DURATION("Duration"),
    CUSTOM_RANGE("Time Range"),
    BY_PARTS("By Parts"),
    MAX_FILE_SIZE("Max Size"),
    MULTI_TRIM("Multi-Trim")
}

enum class VideoAspectRatio(
    val shortLabel: String,
    val subtitle: String,
    val aspectRatio: Float?,
    val cropToFill: Boolean
) {
    ORIGINAL("Original", "Lossless Stream Copy", null, false),
    VERTICAL_9_16_CROP("9:16 Fill", "Vertical Center Crop (Reels/Shorts)", 9f / 16f, true),
    VERTICAL_9_16_FIT("9:16 Fit", "Vertical Full Frame (Letterbox)", 9f / 16f, false),
    SQUARE_1_1_CROP("1:1 Square", "Square Feed Crop", 1f, true),
    LANDSCAPE_16_9_FIT("16:9 Wide", "Widescreen Fit", 16f / 9f, false)
}

enum class SocialPreset(
    val shortLabel: String,
    val platform: String,
    val durationSec: Long
) {
    WHATSAPP_60("WhatsApp 60s", "WhatsApp Status", 60L),
    WHATSAPP_90("WhatsApp 90s", "WhatsApp Status", 90L),
    INSTAGRAM_15("Insta 15s", "Instagram Stories", 15L),
    INSTAGRAM_60("Insta 60s", "Instagram Stories", 60L),
    SHORTS_REELS_60("Shorts / Reels 60s", "YouTube & Reels", 60L)
}

data class CustomTimeRange(
    val id: String = UUID.randomUUID().toString(),
    val startSec: Long = 0L,
    val endSec: Long = 30L
) : Serializable {
    val durationSec: Long get() = (endSec - startSec).coerceAtLeast(0L)
    val isValid: Boolean get() = startSec >= 0L && endSec > startSec
}

data class TimelineSegment(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val isIncluded: Boolean = true
) : Serializable {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

data class SegmentSpec(
    val startUs: Long,
    val endUs: Long
) : Serializable {
    val durationUs: Long get() = (endUs - startUs).coerceAtLeast(0L)
}

data class SplitRequest(
    val mode: SplitMode = SplitMode.SOCIAL_PRESETS,
    val clipDurationSec: Long = 60L,
    val targetParts: Int = 4,
    val maxFileSizeMb: Double = 25.0,
    val manualSegments: List<SegmentSpec> = emptyList(),
    val videoAspectRatio: VideoAspectRatio = VideoAspectRatio.ORIGINAL,
    val audioOnly: Boolean = false,
    val namingConfig: NamingConfig = NamingConfig()
) : Serializable

data class OutputEstimate(
    val firstFileName: String,
    val clipCount: Int,
    val approxSizeMbPerClip: Double,
    val effectiveClipDurationSec: Double,
    val isAudioOnly: Boolean,
    val aspectRatioLabel: String = "Original"
)

data class ExportedClip(
    val uriString: String,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val isAudioOnly: Boolean
) : Serializable
