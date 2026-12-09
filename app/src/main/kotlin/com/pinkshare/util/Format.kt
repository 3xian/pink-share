package com.pinkshare.util

import java.security.SecureRandom

object Ids {
    private val random = SecureRandom()

    fun next(): String {
        val bytes = ByteArray(8)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

fun Long.asHumanSize(): String {
    if (this < 0) return "未知大小"
    if (this < 1024) return "$this B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = toDouble() / 1024.0
    var index = 0
    while (value >= 1024.0 && index < units.lastIndex) {
        value /= 1024.0
        index++
    }
    return if (value >= 100) "${value.toInt()} ${units[index]}" else String.format(java.util.Locale.getDefault(), "%.1f %s", value, units[index])
}

fun Long.asClock(): String {
    val instant = java.time.Instant.ofEpochMilli(this)
    val local = instant.atZone(java.time.ZoneId.systemDefault())
    return java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss").format(local)
}

fun Long.asRelativeTime(now: Long = System.currentTimeMillis()): String {
    val delta = (now - this).coerceAtLeast(0L) / 1000
    return when {
        delta < 10 -> "刚刚"
        delta < 60 -> "${delta} 秒前"
        delta < 3600 -> "${delta / 60} 分钟前"
        delta < 86400 -> "${delta / 3600} 小时前"
        else -> "${delta / 86400} 天前"
    }
}
