package com.yasaraqat.aljabal

data class Task(
    val id: Long,
    var text: String,
    val type: String, // "text", "voice", "image"
    val imageUri: String? = null,
    val createdAt: String,
    var isDone: Boolean = false
)
