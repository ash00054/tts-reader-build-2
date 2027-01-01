package com.ttsreader.app.data

/** Rules for the tab list, kept free of Android so they can be tested. */
object Tabs {
    fun newId(tabs: List<TabEntity>): Long = (tabs.maxOfOrNull { it.id } ?: 0L) + 1

    fun blank(tabs: List<TabEntity>) = TabEntity(newId(tabs), kind = "", source = "", title = "New tab")

    fun replace(tabs: List<TabEntity>, tab: TabEntity) = tabs.map { if (it.id == tab.id) tab else it }

    /** The tab to show after closing the one at this id: its right-hand neighbour, else the left. */
    fun neighbour(tabs: List<TabEntity>, closing: Long): TabEntity? {
        val index = tabs.indexOfFirst { it.id == closing }
        if (index < 0) return null
        return tabs.getOrNull(index + 1) ?: tabs.getOrNull(index - 1)
    }

    fun position(tab: TabEntity) = Position(tab.chapter, tab.chunk, tab.charOffset)
}
