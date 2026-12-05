package com.videosplitter.pro.splitter

import java.io.Serializable

data class NamingConfig(
    val baseName: String = "Video",
    val startNumber: Int = 1,
    val digitCount: Int = 3,
    val includePartLabel: Boolean = true,
    val separator: String = "_",
    val extension: String = "mp4"
) : Serializable {

    fun effectiveExtension(audioOnly: Boolean = false): String {
        return if (audioOnly) "m4a" else extension.ifBlank { "mp4" }
    }

    fun generateFileName(index: Int, audioOnly: Boolean = false): String {
        val number = startNumber + index
        val padded = number.toString().padStart(digitCount.coerceIn(1, 4), '0')
        val safeBase = sanitizeFileName(baseName)
        val partLabel = if (includePartLabel) "Part$separator" else ""
        val ext = effectiveExtension(audioOnly)
        return sanitizeFileName("${safeBase}${separator}${partLabel}${padded}.$ext")
    }

    fun preview(count: Int = 4, audioOnly: Boolean = false): List<String> {
        val safeCount = count.coerceIn(1, 10)
        return (0 until safeCount).map { generateFileName(it, audioOnly) }
    }

    companion object {
        fun sanitizeFileName(name: String): String {
            val illegal = Regex("""[\\/:*?"<>|\x00-\x1F]""")
            return name
                .replace(illegal, "_")
                .trim()
                .ifBlank { "Video" }
                .take(180)
        }
    }
}
