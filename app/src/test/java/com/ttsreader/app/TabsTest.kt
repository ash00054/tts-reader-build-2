package com.ttsreader.app

import com.ttsreader.app.data.Position
import com.ttsreader.app.data.TabEntity
import com.ttsreader.app.data.Tabs
import com.ttsreader.app.web.AdBlocker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TabsTest {
    private fun tab(id: Long) = TabEntity(id, "WEB", "https://site.test/$id", "Tab $id")

    @Test fun newTabsGetFreshIds() {
        assertEquals(1L, Tabs.blank(emptyList()).id)
        assertEquals(8L, Tabs.blank(listOf(tab(2), tab(7))).id)
    }

    @Test fun closingPicksTheNeighbour() {
        val tabs = listOf(tab(1), tab(2), tab(3))
        assertEquals(3L, Tabs.neighbour(tabs, 2)?.id)
        assertEquals(2L, Tabs.neighbour(tabs, 3)?.id)
        assertNull(Tabs.neighbour(listOf(tab(1)), 1))
    }

    @Test fun eachTabKeepsItsOwnPlace() {
        val tabs = listOf(tab(1), tab(2))
        val moved = Tabs.replace(tabs, tabs[1].copy(chapter = 2, chunk = 5, charOffset = 90, scrollIndex = 4))
        assertEquals(Position(2, 5, 90), Tabs.position(moved[1]))
        assertEquals(Position(), Tabs.position(moved[0]))
        assertEquals(-1, moved[0].scrollIndex)
    }

    @Test fun adHostsAreMatchedByWholeDomainLabels() {
        assertTrue(AdBlocker.isAd("doubleclick.net"))
        assertTrue(AdBlocker.isAd("stats.g.DoubleClick.net."))
        assertTrue(AdBlocker.isAd("adservice.google.com"))
        assertFalse(AdBlocker.isAd("google.com"))
        assertFalse(AdBlocker.isAd("notdoubleclick.net"))
        assertFalse(AdBlocker.isAd("doubleclick.net.example.org"))
        assertFalse(AdBlocker.isAd(null))
    }
}
