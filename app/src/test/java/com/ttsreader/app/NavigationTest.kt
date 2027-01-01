package com.ttsreader.app

import com.ttsreader.app.data.Tabs
import com.ttsreader.app.reader.HtmlChapterParser
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationTest {
    @Test
    fun windowDropsReadChaptersAndStopsAtTheLimit() {
        val cache = mapOf("9" to "10", "10" to "11", "11" to "12")
        assertEquals(setOf("10", "11"), Tabs.window("10", cache, 10) { it })
        assertEquals(setOf("10"), Tabs.window("10", cache, 1) { it })
    }

    @Test
    fun findsMarkedButtonsPastAnUnusableLink() {
        val html = "<body><a href='#'>Next</a><a id='next_chap' href='/c/3'>Onward</a>" +
            "<a rel='previous nofollow' href='/c/1'>Back</a><p>The story goes on.</p></body>"
        val chapter = HtmlChapterParser.parse(Jsoup.parse(html, "https://example.com/c/2"))!!
        assertEquals("https://example.com/c/3", chapter.nextUrl)
        assertEquals("https://example.com/c/1", chapter.previousUrl)
    }
}
