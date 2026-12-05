package com.videosplitter.pro.splitter

import java.io.Serializable

enum class SplitMode(val label: String) {
    SOCIAL_PRESETS("Social"),
    CUSTOM_DURATION("Duration"),
    BY_PARTS("By Parts"),
    MAX_FILE_SIZE("Max Size"),
    MULTI_TRIM("Multi-Trim")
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
    val audioOnly: Boolean = false,
    val namingConfig: NamingConfig = NamingConfig()
) : Serializable

data class OutputEstimate(
    val firstFileName: String,
    val clipCount: Int,
    val approxSizeMbPerClip: Double,
    val effectiveClipDurationSec: Double,
    val isAudioOnly: Boolean
)

data class ExportedClip(
    val uriString: String,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val isAudioOnly: Boolean
) : Serializable
