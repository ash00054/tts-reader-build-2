package com.ttsreader.app.data

import android.net.Uri
import com.ttsreader.app.TtsReaderApp
import com.ttsreader.app.reader.Book
import com.ttsreader.app.reader.Chapter
import com.ttsreader.app.reader.Chunk
import com.ttsreader.app.reader.Chunker
import com.ttsreader.app.reader.EpubReader
import com.ttsreader.app.reader.WebChapterLoader
import com.ttsreader.app.web.ChapterRescue
import com.ttsreader.app.web.UrlNormalizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** The tabs, and the loaded chapter of the active one. tab is null until something has loaded. */
data class ReaderState(
    val tabs: List<TabEntity> = emptyList(),
    val activeId: Long = 0,
    val tab: TabEntity? = null,
    val book: Book? = null,
    val chapter: Int = 0,
    val paragraphs: List<String> = emptyList(),
    val chunks: List<Chunk> = emptyList(),
    val current: Int = 0,
    val loading: Boolean = false,
    val error: String? = null,
)

/**
 * One per process, so reading goes on, and keeps saving, with the screen off or closed.
 * All calls are made on the main thread.
 */
class ReadingSession(private val app: TtsReaderApp) {
    private val web = WebChapterLoader(app.http.newBuilder().callTimeout(30, TimeUnit.SECONDS).build())
    private val rescue = ChapterRescue(app)
    private val booksDir = File(app.filesDir, "books")
    private var loadJob: Job? = null
    private var retry: (() -> Unit)? = null

    /** Set by the player. Speech belongs to one tab, so it stops before another is shown. */
    var beforeTabSwitch: (() -> Unit)? = null

    /** Latest scroll place of each tab, written to disk with the next save. */
    private val scroll = mutableMapOf<Long, Pair<Int, Int>>()

    /** The last few books, so switching tabs is instant and works offline. */
    private val books = object : LinkedHashMap<String, Book>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Book>) = size > 4
    }

    private val mutableState = MutableStateFlow(ReaderState())
    val state: StateFlow<ReaderState> = mutableState

    private val restore: Job = app.appScope.launch(start = CoroutineStart.LAZY) { restoreTabs() }

    /** Web chapters fetched ahead, by address. Read ones are dropped. Held in memory only. */
    private val preloaded = mutableMapOf<String, Chapter>()
    private val ready = MutableStateFlow(0)
    /** How many chapters after the open one are in memory. */
    val preloadReady: StateFlow<Int> = ready
    private val lastInMode = mutableMapOf<SourceKind, Long>()

    init {
        restore.start()
        app.appScope.launch { preload() }
    }

    /** Restarts from the open chapter whenever it, or the preload setting, changes. */
    private suspend fun preload() {
        combine(
            state.map { s -> s.book?.takeIf { s.tab?.kind == SourceKind.WEB.name }?.chapters?.firstOrNull() },
            app.currentSettings.map { it.preloadChapters },
        ) { chapter, limit -> chapter to limit }.distinctUntilChanged().collectLatest { (open, limit) ->
            if (open == null) { // an EPUB or an empty tab: keep the web window for the way back
                ready.value = 0
                return@collectLatest
            }
            val kept = Tabs.window(open.nextUrl, preloaded, limit) { it.nextUrl }
            preloaded.keys.retainAll(kept)
            ready.value = kept.size
            var url = open.nextUrl
            val seen = mutableSetOf<String>()
            while (url != null && seen.size < limit && seen.add(url)) {
                var chapter = preloaded[url]
                if (chapter == null) {
                    delay(PRELOAD_GAP_MILLIS) // one request at a time, without hammering the site
                    chapter = try {
                        web.load(url)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        return@collectLatest // the move itself will report it, or use the fallback
                    }
                    preloaded[url] = chapter
                }
                ready.value = seen.size
                url = chapter.nextUrl
            }
        }
    }

    private suspend fun restoreTabs() {
        var tabs = app.reading.tabs()
        val resume = app.settings.settings.first().resumeLast
        var target = tabs.firstOrNull { it.id == app.settings.activeTab() } ?: tabs.firstOrNull()
        // With "reopen last book" off, start on an empty tab and leave the others to be tapped.
        if (target == null || (!resume && target.source.isNotEmpty())) {
            target = tabs.firstOrNull { it.source.isEmpty() }
                ?: Tabs.blank(tabs).also { tabs = tabs + it; app.reading.saveTab(it) }
        }
        mutableState.update { it.copy(tabs = tabs, activeId = target.id) }
        app.settings.setActiveTab(target.id)
        // Something opened while the tabs were being read wins over the saved one.
        if (loadJob == null && target.source.isNotEmpty()) show(target)
    }

    fun openUrl(input: String) {
        val url = UrlNormalizer.normalize(input)
        if (url == null) {
            mutableState.update { it.copy(error = "That does not look like a web address") }
            return
        }
        switchMode(SourceKind.WEB)
        savePosition()
        openWeb(url, place = null)
    }

    private fun openWeb(url: String, place: Position?) {
        retry = { openWeb(url, place) }
        load { open(mutableState.value.activeId, SourceKind.WEB.name, url, place, fresh = true) }
    }

    fun openEpub(uri: Uri) {
        if (mutableState.value.tabs.isEmpty()) return
        switchMode(SourceKind.EPUB)
        // Each book gets its own tab, so switching between books is one tap.
        if (mutableState.value.tabs.first { it.id == mutableState.value.activeId }.source.isNotEmpty()) {
            val empty = mutableState.value.tabs.firstOrNull { Tabs.mode(it) == SourceKind.EPUB && it.source.isEmpty() }
            if (empty != null) selectTab(empty.id) else newTab()
        }
        savePosition()
        retry = { openEpub(uri) }
        load {
            val id = mutableState.value.activeId
            val file = withContext(Dispatchers.IO) {
                val input = app.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open that file")
                input.use { importEpub(it, booksDir) }
            }
            open(id, SourceKind.EPUB.name, file.name, place = null)
        }
    }

    fun retryLast() {
        retry?.invoke()
    }

    /** Waits for a load that is still running, e.g. when play is pressed straight after start. */
    suspend fun awaitLoad() {
        restore.join()
        loadJob?.join()
    }

    // ---- Tabs -----------------------------------------------------------------------------------

    fun selectTab(id: Long) {
        val now = mutableState.value
        val target = now.tabs.firstOrNull { it.id == id } ?: return
        if (id == now.activeId) {
            // Tapping the tab you are on loads it if it is not loaded yet.
            if (now.tab == null && !now.loading && target.source.isNotEmpty()) show(target)
            return
        }
        leaveTab()
        activate(id, mutableState.value.tabs)
    }

    private fun currentMode() = mutableState.value.run {
        tabs.firstOrNull { it.id == activeId }?.let(Tabs::mode) ?: SourceKind.WEB
    }

    /** Goes to the tab last used in that mode, or a new one. Playback pauses first. */
    fun switchMode(mode: SourceKind) {
        val now = mutableState.value
        if (now.tabs.isEmpty() || currentMode() == mode) return
        val mine = now.tabs.filter { Tabs.mode(it) == mode }
        val target = mine.firstOrNull { it.id == lastInMode[mode] } ?: mine.lastOrNull()
        if (target != null) selectTab(target.id) else addTab(mode)
    }

    fun newTab() = addTab(currentMode())

    private fun addTab(mode: SourceKind) {
        if (mutableState.value.tabs.isEmpty()) return // still being restored
        leaveTab()
        val tabs = mutableState.value.tabs
        val tab = Tabs.blank(tabs, mode)
        app.reading.saveTab(tab)
        activate(tab.id, tabs + tab)
    }

    /** The book's own place is kept, so opening it again later returns there. */
    fun closeTab(id: Long) {
        val active = id == mutableState.value.activeId
        if (mutableState.value.tabs.none { it.id == id }) return
        if (active) leaveTab()
        val before = mutableState.value.tabs
        var tabs = before.filterNot { it.id == id }
        val mode = Tabs.mode(before.first { it.id == id })
        var next = Tabs.neighbour(before.filter { Tabs.mode(it) == mode }, id)
        if (next == null) {
            next = Tabs.blank(before, mode).also { tabs = tabs + it; app.reading.saveTab(it) }
        }
        scroll.remove(id)
        app.reading.deleteTab(id)
        if (active) activate(next.id, tabs) else mutableState.update { it.copy(tabs = tabs) }
    }

    private fun leaveTab() {
        beforeTabSwitch?.invoke()
        lastInMode[currentMode()] = mutableState.value.activeId
        savePosition()
        loadJob?.cancel()
    }

    private fun activate(id: Long, tabs: List<TabEntity>) {
        retry = null
        mutableState.value = ReaderState(tabs = tabs, activeId = id)
        app.appScope.launch { app.settings.setActiveTab(id) }
        tabs.firstOrNull { it.id == id }?.takeIf { it.source.isNotEmpty() }?.let { show(it) }
    }

    private fun show(tab: TabEntity) {
        retry = { show(tab) }
        load { open(tab.id, tab.kind, tab.source, Tabs.position(tab)) }
    }

    // ---- Loading --------------------------------------------------------------------------------

    /**
     * Puts a source into a tab. place is where to resume; null means where this book was last left.
     * Nothing is saved unless this succeeds.
     */
    private suspend fun open(
        id: Long, kind: String, source: String, place: Position?, fresh: Boolean = false,
    ) {
        val book = books[source]?.takeUnless { fresh } ?: if (kind == SourceKind.WEB.name) {
            val chapter = web.load(source)
            Book(chapter.title, listOf(chapter))
        } else {
            withContext(Dispatchers.IO) { EpubReader.read(File(booksDir, source)) }
        }
        books[source] = book
        val saved = place ?: app.reading.position(source) ?: Position()
        val chapter = saved.chapter.coerceIn(0, book.chapters.lastIndex)
        val paragraphs = book.chapters[chapter].paragraphs
        val chunks = Chunker.chunks(paragraphs)
        val current = if (chapter == saved.chapter) resumeIndex(chunks, saved) else 0

        val now = mutableState.value
        val old = now.tabs.firstOrNull { it.id == id } ?: return // closed meanwhile
        val samePlace = old.source == source && old.chapter == chapter
        if (!samePlace) scroll.remove(id)
        val tab = old.copy(
            kind = kind, source = source, title = book.title, chapter = chapter,
            scrollIndex = if (samePlace) old.scrollIndex else -1,
            scrollOffset = if (samePlace) old.scrollOffset else 0,
        )
        mutableState.value = now.copy(
            tabs = Tabs.replace(now.tabs, tab), tab = tab, book = book, chapter = chapter,
            paragraphs = paragraphs, chunks = chunks, current = current, error = null,
        )
        savePosition()
    }

    private fun load(block: suspend () -> Unit) {
        loadJob?.cancel()
        loadJob = app.appScope.launch {
            restore.join()
            mutableState.update { it.copy(loading = true, error = null) }
            try {
                block()
                mutableState.update { it.copy(loading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableState.update { it.copy(loading = false, error = e.message ?: "Could not open it") }
            }
        }
    }

    // ---- Position -------------------------------------------------------------------------------

    /** Move to a sentence. Every move is saved at once, so a force-close loses nothing. */
    fun select(chunk: Int) {
        val now = mutableState.value
        if (chunk !in now.chunks.indices || chunk == now.current) return
        mutableState.value = now.copy(current = chunk)
        savePosition()
    }

    /** The tab's last scroll place, or null if it should follow the current sentence. */
    fun scrollOf(id: Long): Pair<Int, Int>? = scroll[id]
        ?: mutableState.value.tabs.firstOrNull { it.id == id && it.scrollIndex >= 0 }
            ?.let { it.scrollIndex to it.scrollOffset }

    /** Called while scrolling, so it only updates memory. */
    fun rememberScroll(id: Long, index: Int, offset: Int) {
        if (mutableState.value.tab?.id == id) scroll[id] = index to offset
    }

    fun savePosition() {
        val now = mutableState.value
        val tab = now.tab ?: return
        val chunk = now.chunks.getOrNull(now.current) ?: return
        val place = scroll[tab.id] ?: (tab.scrollIndex to tab.scrollOffset)
        val updated = tab.copy(
            chapter = now.chapter, chunk = now.current, charOffset = chunk.start,
            scrollIndex = place.first, scrollOffset = place.second,
        )
        mutableState.value = now.copy(tab = updated, tabs = Tabs.replace(now.tabs, updated))
        app.reading.save(updated)
    }

    /** One sentence on or back. With auto-previous on, going back from the first one changes chapter. */
    fun step(delta: Int) {
        val now = mutableState.value
        if (delta < 0 && now.current == 0 && app.currentSettings.value.autoPrevious) {
            // While playing, start at the top: from the last sentence it would jump straight forward again.
            if (!now.loading) moveChapter(-1, atEnd = !app.playback.value.playing)
        } else {
            select(now.current + delta)
        }
    }

    /** atEnd lands on the last sentence, for reading backwards. */
    fun moveChapter(step: Int, atEnd: Boolean = false) {
        val now = mutableState.value
        val tab = now.tab ?: return
        val book = now.book ?: return
        if (tab.kind == SourceKind.WEB.name) {
            val chapter = book.chapters[now.chapter]
            val url = if (step > 0) chapter.nextUrl else chapter.previousUrl
            val fallback = app.currentSettings.value.chapterFallback
            if (url == null && !fallback) return
            savePosition()
            books.remove(tab.source) // a read chapter is not kept in memory
            retry = { moveChapter(step, atEnd) }
            // A new chapter starts at its top, even if it was read before.
            val place = if (atEnd) Position(0, Int.MAX_VALUE, Int.MAX_VALUE) else Position()
            load { openChapter(tab.id, tab.source, url, step, chapter, place, fallback) }
            return
        }
        val index = now.chapter + step
        if (index !in book.chapters.indices) return
        val paragraphs = book.chapters[index].paragraphs
        val chunks = Chunker.chunks(paragraphs)
        scroll.remove(tab.id)
        mutableState.value = now.copy(
            tab = tab.copy(scrollIndex = -1, scrollOffset = 0),
            chapter = index, paragraphs = paragraphs, chunks = chunks,
            current = if (atEnd) (chunks.size - 1).coerceAtLeast(0) else 0,
        )
        savePosition()
    }

    /** Preloaded copy, then a direct download, then (if allowed) the page itself in a hidden view. */
    private suspend fun openChapter(
        id: Long, from: String, direct: String?, step: Int, old: Chapter, place: Position, fallback: Boolean,
    ) {
        var url = direct
        var chapter = direct?.let { preloaded[it] }
        var failure: Exception? = null
        if (chapter == null && direct != null) {
            try {
                chapter = web.load(direct)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e
            }
        }
        if (chapter == null && fallback) {
            rescue.fetch(from, direct, step, old)?.let {
                url = it.url
                chapter = it.chapter
            }
        }
        val found = chapter ?: throw failure
            ?: IOException(if (step > 0) "Could not open a next chapter" else "Could not open a previous chapter")
        val target = url ?: return
        books[target] = Book(found.title, listOf(found))
        open(id, SourceKind.WEB.name, target, place)
    }

    /** For playback reaching the end of a chapter. False when there is no next one or it failed to load. */
    suspend fun advanceChapter(): Boolean {
        val before = mutableState.value
        moveChapter(1)
        awaitLoad()
        val after = mutableState.value
        return after.book !== before.book || after.chapter != before.chapter
    }

    private companion object {
        const val PRELOAD_GAP_MILLIS = 1000L
    }
}
