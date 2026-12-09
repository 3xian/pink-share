package com.pinkshare.util

object Mime {

    private val byExtension = mapOf(
        "html" to "text/html",
        "htm" to "text/html",
        "css" to "text/css",
        "js" to "application/javascript",
        "svg" to "image/svg+xml",
        "png" to "image/png",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "ico" to "image/x-icon",
        "apk" to "application/vnd.android.package-archive",
        "zip" to "application/zip",
        "gz" to "application/gzip",
        "7z" to "application/x-7z-compressed",
        "rar" to "application/vnd.rar",
        "tar" to "application/x-tar",
        "md" to "text/markdown",
        "json" to "application/json",
        "csv" to "text/csv",
        "yml" to "text/yaml",
        "yaml" to "text/yaml",
        "webp" to "image/webp",
        "avif" to "image/avif",
        "heic" to "image/heic",
        "heif" to "image/heif",
        "mkv" to "video/x-matroska",
        "flac" to "audio/flac",
        "m4a" to "audio/mp4",
        "opus" to "audio/opus",
        "ts" to "video/mp2t",
        "woff2" to "font/woff2",
        "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    )

    fun of(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        byExtension[ext]?.let { return it }
        return runCatching { java.net.URLConnection.guessContentTypeFromName(name) }.getOrNull()
            ?: "application/octet-stream"
    }

    fun isInlinePreviewable(mime: String): Boolean =
        mime.startsWith("image/") || mime.startsWith("video/") || mime.startsWith("audio/") ||
            mime == "application/pdf"
}
