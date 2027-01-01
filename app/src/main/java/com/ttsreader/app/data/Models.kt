package com.ttsreader.app.data

import com.ttsreader.app.reader.Chunk

enum class SourceKind { EPUB, WEB }

enum class Palette(val description: String) {
    PAPER("Warm cream, like a new paperback."),
    SEPIA("Soft tan with brown ink."),
    PARCHMENT("Deeper yellow, like an old manuscript."),
    LINEN("Near-white with neutral ink."),
    MINT("Pale green that cuts glare."),
}

enum class DarkStyle(val label: String, val description: String) {
    WARM("Warm", "Dark brown with cream text."),
    MIDNIGHT("Midnight", "Deep blue with cool text."),
    BLACK("Black", "True black, which saves power on OLED screens."),
    DOTS("Dots", "Charcoal with a faint dot pattern."),
    LINES("Ruled", "Navy with faint ruled lines."),
}

const val MIN_RATE = 0.5f
const val MAX_RATE = 2.0f
const val MAX_SPEED = 4.0f
/** The neural voice is made at this speed at most; the audio player supplies the rest. */
const val MAX_SYNTHESIS_SPEED = 2.0f
const val MAX_PRELOAD = 50

/** Keeps a speed or pitch value usable, whatever was stored or dragged. */
fun clampRate(value: Float): Float = if (value.isNaN()) 1f else value.coerceIn(MIN_RATE, MAX_RATE)
fun clampSpeed(value: Float): Float = if (value.isNaN()) 1f else value.coerceIn(MIN_RATE, MAX_SPEED)

data class Settings(
    val speed: Float = 1f,
    val pitch: Float = 1f,
    val resumeLast: Boolean = true,
    val palette: Palette = Palette.PAPER,
    val darkMode: Boolean = false,
    val darkStyle: DarkStyle = DarkStyle.WARM,
    val soundEffects: Boolean = false,
    val blockAds: Boolean = true,
    val blockPopups: Boolean = true,
    val loadImages: Boolean = true,
    val narratorVoice: Int = 21,
    val phoneVoice: Boolean = false,
    val lockEarbudTaps: Boolean = false,
    val autoNext: Boolean = true,
    val autoPrevious: Boolean = false,
    val chapterFallback: Boolean = true,
    val preloadChapters: Int = 10,
)

/** A place in a book. charOffset counts from the start of the chapter's text. */
data class Position(val chapter: Int = 0, val chunk: Int = 0, val charOffset: Int = 0)

/**
 * The chunk to resume at. The character offset wins because it still points at the same words if a
 * later version splits sentences differently; the chunk number is only the fallback.
 */
fun resumeIndex(chunks: List<Chunk>, position: Position): Int {
    if (chunks.isEmpty()) return 0
    val byOffset = chunks.indexOfLast { it.start <= position.charOffset }
    return if (byOffset >= 0 && position.charOffset < chunks.last().end) byOffset
    else position.chunk.coerceIn(0, chunks.lastIndex)
}
