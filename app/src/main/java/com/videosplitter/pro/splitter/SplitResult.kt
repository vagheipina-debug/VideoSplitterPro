package com.videosplitter.pro.splitter

import android.net.Uri

data class SplitResult(
    val success: Boolean,
    val clipsCreated: Int,
    val outputUris: List<Uri> = emptyList(),
    val exportedClips: List<ExportedClip> = emptyList(),
    val outputFolderDisplay: String = "",
    val errorMessage: String? = null,
    val totalTimeMs: Long = 0L,
    val wasCancelled: Boolean = false
)
