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
