package com.ttsreader.app.reader

data class Chapter(
    val title: String,
    val paragraphs: List<String>,
    val nextUrl: String? = null,
    val previousUrl: String? = null,
)

data class Book(val title: String, val chapters: List<Chapter>)
