package com.pinkshare.core

import com.pinkshare.model.SharedFile
import java.io.InputStream

fun interface PayloadOpener {
    fun open(payload: String): InputStream?
}

fun interface PayloadSizer {
    fun lengthOf(file: SharedFile): Long
}

fun interface StaticAssets {
    fun read(path: String): ByteArray?
}

fun interface EventSink {
    fun onEvent(event: ServerEvent)
}

sealed interface ServerEvent {
    val at: Long
    val client: String

    data class Downloaded(
        val fileId: String,
        val fileName: String,
        val size: Long,
        override val client: String,
        override val at: Long
    ) : ServerEvent

    data class Uploaded(
        val fileId: String,
        val fileName: String,
        val size: Long,
        override val client: String,
        override val at: Long
    ) : ServerEvent

    data class Visitor(
        override val client: String,
        override val at: Long
    ) : ServerEvent
}
