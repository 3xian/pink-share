package com.pinkshare.model

import kotlinx.serialization.Serializable

@Serializable
enum class Origin {
    PHONE,
    VISITOR
}

@Serializable
data class SharedFile(
    val id: String,
    val name: String,
    val size: Long,
    val mime: String,
    val addedAt: Long,
    val uploader: String,
    val origin: Origin,
    val payload: String,
    val downloads: Int = 0
)
