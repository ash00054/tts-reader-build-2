package com.ttsreader.app.data

/** Rules for the tab list, kept free of Android so they can be tested. */
object Tabs {
    fun newId(tabs: List<TabEntity>): Long = (tabs.maxOfOrNull { it.id } ?: 0L) + 1

    fun blank(tabs: List<TabEntity>) = TabEntity(newId(tabs), kind = "", source = "", title = "New tab")

    /** Webpage and EPUB reading are separate places. Tabs from older builds with no kind are web tabs. */
    fun mode(tab: TabEntity) = if (tab.kind == SourceKind.EPUB.name) SourceKind.EPUB else SourceKind.WEB

    fun blank(tabs: List<TabEntity>, mode: SourceKind) = blank(tabs).copy(kind = mode.name)

    fun replace(tabs: List<TabEntity>, tab: TabEntity) = tabs.map { if (it.id == tab.id) tab else it }

    /** The tab to show after closing the one at this id: its right-hand neighbour, else the left. */
    fun neighbour(tabs: List<TabEntity>, closing: Long): TabEntity? {
        val index = tabs.indexOfFirst { it.id == closing }
        if (index < 0) return null
        return tabs.getOrNull(index + 1) ?: tabs.getOrNull(index - 1)
    }

    /** The preloaded chapters that still follow on from the open one, at most limit of them. */
    fun <T> window(first: String?, cache: Map<String, T>, limit: Int, next: (T) -> String?): Set<String> {
        val keep = LinkedHashSet<String>()
        var url = first
        while (url != null && keep.size < limit) {
            val chapter = cache[url] ?: break
            if (!keep.add(url)) break
            url = next(chapter)
        }
        return keep
    }

    fun position(tab: TabEntity) = Position(tab.chapter, tab.chunk, tab.charOffset)
}
