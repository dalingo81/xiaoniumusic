package com.xiaoniu.music.data

/** NAS 目录中的一个条目 */
data class MusicItem(
    val name: String,
    val path: String,          // WebDAV 相对根路径，如 /music/某专辑/01.mp3
    val isDirectory: Boolean,
    val size: Long,
    val modified: Long,
    val isAudio: Boolean = false,
) {
    val displayName: String get() = name
    val extension: String
        get() = name.substringAfterLast('.', "").lowercase()
}

/** 常见音频扩展名 */
val AUDIO_EXTENSIONS = setOf(
    "mp3", "flac", "wav", "ogg", "oga", "m4a", "aac",
    "opus", "wma", "ape", "mid", "midi"
)
