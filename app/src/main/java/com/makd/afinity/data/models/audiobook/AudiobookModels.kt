package com.makd.afinity.data.models.audiobook

data class AudioTrack(
    val index: Int,
    val startOffset: Double,
    val duration: Double,
    val title: String? = null,
    val contentUrl: String? = null,
    val mimeType: String? = null,
    val codec: String? = null,
    val bitRate: Int? = null,
    val channels: Int? = null,
    val channelLayout: String? = null,
    val format: String? = null,
    val timeBase: String? = null,
)

data class BookChapter(
    val id: Int,
    val start: Double,
    val end: Double,
    val title: String,
)
