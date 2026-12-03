package com.videosplitter.pro.splitter

import java.io.Serializable

data class NamingConfig(
    val baseName: String = "Part",
    val startNumber: Int = 1,
    val digitCount: Int = 3,
    val includePartLabel: Boolean = true,
    val separator: String = "_",
    val extension: String = "mp4"
) : Serializable {

    fun generateFileName(index: Int): String {
        val number = startNumber + index
        val padded = number.toString().padStart(digitCount, '0')
        val partLabel = if (includePartLabel) "Part$separator" else ""
        val raw = "${baseName}${separator}${partLabel}${padded}.$extension"
        return sanitizeFileName(raw)
    }

    fun preview(count: Int = 5): List<String> {
        return (0 until count).map { generateFileName(it) }
    }

    companion object {
        fun sanitizeFileName(name: String): String {
            val illegal = Regex("""[\\/:*?"<>|\x00-\x1F]""")
            return name
                .replace(illegal, "_")
                .trim()
                .ifBlank { "Part" }
                .take(180)
        }
    }
}
