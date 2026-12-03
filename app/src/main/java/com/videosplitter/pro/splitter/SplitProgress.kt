package com.videosplitter.pro.splitter

data class SplitProgress(
    val percent: Int,
    val currentClip: Int,
    val totalClips: Int,
    val status: String,
    val currentFileName: String = "",
    val estimatedRemainingMs: Long = 0L
)
