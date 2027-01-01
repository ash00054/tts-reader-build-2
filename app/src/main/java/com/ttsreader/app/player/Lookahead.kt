package com.ttsreader.app.player

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Producer and consumer: while one item plays, up to `ahead` later ones are already being prepared.
 * Cancelling the caller stops both.
 */
suspend fun <I, O> lookahead(
    items: List<I>,
    ahead: Int,
    produce: suspend (I) -> O,
    consume: suspend (I, O) -> Unit,
): Unit = coroutineScope {
    require(ahead >= 1)
    // The producer holds one finished item while the buffer is full, hence ahead - 1.
    val ready = Channel<Pair<I, O>>(ahead - 1)
    launch {
        for (item in items) ready.send(item to produce(item))
        ready.close()
    }
    for ((item, output) in ready) consume(item, output)
}
