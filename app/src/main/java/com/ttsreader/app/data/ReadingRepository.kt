package com.ttsreader.app.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Writes run on the application's scope, so closing the screen cannot cancel a save, and through one
 * fair lock, so they reach the database in the order they were made.
 */
class ReadingRepository(private val dao: ReaderDao, private val appScope: CoroutineScope) {
    private val writes = Mutex()

    suspend fun tabs(): List<TabEntity> = writes.withLock { dao.tabs() }

    suspend fun position(source: String): Position? = writes.withLock {
        dao.position(source)?.let { Position(it.chapter, it.chunk, it.charOffset) }
    }

    fun saveTab(tab: TabEntity) {
        appScope.launch { writes.withLock { dao.saveTab(tab) } }
    }

    fun deleteTab(id: Long) {
        appScope.launch { writes.withLock { dao.deleteTab(id) } }
    }

    /** Saves the tab with its place, and remembers that place for the book itself. */
    fun save(tab: TabEntity) {
        appScope.launch {
            writes.withLock {
                dao.saveTab(tab)
                dao.savePosition(
                    PositionEntity(tab.source, tab.chapter, tab.chunk, tab.charOffset, System.currentTimeMillis())
                )
            }
        }
    }
}
