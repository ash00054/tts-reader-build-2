package com.ttsreader.app

import com.ttsreader.app.data.Position
import com.ttsreader.app.data.VoiceDownload
import com.ttsreader.app.data.VoiceInstaller
import com.ttsreader.app.data.VoiceSpec
import com.ttsreader.app.data.VoiceState
import com.ttsreader.app.data.clampRate
import com.ttsreader.app.data.importEpub
import com.ttsreader.app.data.resumeIndex
import com.ttsreader.app.reader.Chunker
import com.ttsreader.app.reader.DomTextExtractor
import com.ttsreader.app.reader.EpubReader
import com.ttsreader.app.reader.HtmlChapterParser
import com.ttsreader.app.web.UrlNormalizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class CoreTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun addressesGetHttpsOnlyWhenNoSchemeWasTyped() {
        assertEquals("https://example.com/ch/1", UrlNormalizer.normalize("  example.com/ch/1 \n"))
        assertEquals("http://example.com/a?b=1", UrlNormalizer.normalize("http://example.com/a?b=1"))
        assertEquals("https://example.com", UrlNormalizer.normalize("HTTPS://example.com"))
        assertEquals("https://example.com/x", UrlNormalizer.normalize("//example.com/x"))
        assertEquals("https://192.168.1.4:8080/b", UrlNormalizer.normalize("192.168.1.4:8080/b"))
        assertNull(UrlNormalizer.normalize("ftp://example.com"))
        assertNull(UrlNormalizer.normalize("mailto:someone@example.com"))
        assertNull(UrlNormalizer.normalize("two words"))
        assertNull(UrlNormalizer.normalize("   "))
    }

    @Test fun looseTextBesideParagraphsIsKeptInOrder() {
        val html = "<div>Loose one.<p>Para <em>two</em>.</p>Loose <b>three</b>.<br>Four.<div>Five.</div>Six." +
            "<script>x()</script><span hidden>No.</span></div>"
        assertEquals(
            listOf("Loose one.", "Para two.", "Loose three.", "Four.", "Five.", "Six."),
            DomTextExtractor.paragraphs(Jsoup.parse(html).body()),
        )
    }

    @Test fun webPageKeepsStoryAndDropsMenus() {
        val html = "<nav>Home About</nav><div id='story'>The first loose line of the story.<p>Then a paragraph " +
            "of the story follows here.</p></div><div class='sidebar'>Buy now</div><a href='/c/2'>Next chapter</a>"
        val chapter = HtmlChapterParser.parse(Jsoup.parse(html, "http://site.test/c/1"))!!
        assertEquals("The first loose line of the story.", chapter.paragraphs.first())
        assertTrue(chapter.paragraphs.none { "Buy now" in it || "Home" in it })
        assertEquals("http://site.test/c/2", chapter.nextUrl)
    }

    @Test fun chunksSplitSentencesAndCarryExactOffsets() {
        val paragraphs = listOf("Mr. Hale left. \"Run!\" cried the old man. It rained.", "word ".repeat(150).trim())
        val chunks = Chunker.chunks(paragraphs)
        assertEquals("Mr. Hale left.", chunks[0].text)
        assertEquals("\"Run!\" cried the old man.", chunks[1].text)
        assertEquals("It rained.", chunks[2].text)
        val whole = paragraphs.joinToString("\n")
        chunks.forEach {
            assertEquals(it.text, whole.substring(it.start, it.end))
            assertTrue(it.text.length <= Chunker.MAX_LENGTH)
        }
    }

    @Test fun resumeFollowsTheCharacterOffset() {
        val chunks = Chunker.chunks(listOf("One. Two. Three."))
        assertEquals(2, resumeIndex(chunks, Position(0, 2, chunks[2].start)))
        assertEquals(1, resumeIndex(chunks, Position(0, 9, chunks[1].start + 2)))
        assertEquals(2, resumeIndex(chunks, Position(0, 9, 10_000)))
        assertEquals(0, resumeIndex(emptyList(), Position(0, 4, 4)))
    }

    @Test fun ratesAreClamped() {
        assertEquals(0.5f, clampRate(0.1f))
        assertEquals(2.0f, clampRate(9f))
        assertEquals(1.0f, clampRate(Float.NaN))
    }

    @Test fun epubReadsSpineTitlesAndLooseText() {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            fun add(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry()
            }
            add("META-INF/container.xml", "<container><rootfiles><rootfile full-path='OEBPS/b.opf'/></rootfiles></container>")
            add("OEBPS/b.opf", "<package><metadata><dc:title>Test Book</dc:title></metadata><manifest>" +
                "<item id='c' href='ch%201.xhtml' media-type='application/xhtml+xml'/></manifest>" +
                "<spine><itemref idref='c'/></spine></package>")
            add("OEBPS/ch 1.xhtml", "<html><body><h1>One</h1>Loose text.<p>A paragraph.</p></body></html>")
        }
        val file = importEpub(ByteArrayInputStream(bytes.toByteArray()), folder.newFolder("books"))
        val again = importEpub(ByteArrayInputStream(bytes.toByteArray()), file.parentFile!!)
        assertEquals(file, again)
        val book = EpubReader.read(file)
        assertEquals("Test Book", book.title)
        assertEquals("One", book.chapters.single().title)
        assertEquals(listOf("One", "Loose text.", "A paragraph."), book.chapters.single().paragraphs)
    }

    private val spec = VoiceSpec("pack", "unused", mapOf("model.bin" to 10L), minFreeBytes = 0)

    private fun archive(entry: String = "pack/model.bin"): ByteArray {
        val bytes = ByteArrayOutputStream()
        TarArchiveOutputStream(BZip2CompressorOutputStream(bytes)).use { tar ->
            val data = ByteArray(64) { it.toByte() }
            tar.putArchiveEntry(TarArchiveEntry(entry).apply { size = data.size.toLong() })
            tar.write(data)
            tar.closeArchiveEntry()
        }
        return bytes.toByteArray()
    }

    private fun finish(installer: VoiceInstaller): VoiceState = runBlocking {
        withTimeout(20_000) {
            installer.state.first { it == VoiceState.Installed || it is VoiceState.Failed }
        }
    }

    @Test fun secondTapWhileDownloadingIsRefused() {
        val release = CountDownLatch(1)
        val opened = AtomicInteger()
        val data = archive()
        val installer = VoiceInstaller(folder.newFolder(), spec, CoroutineScope(Dispatchers.Default)) {
            opened.incrementAndGet()
            release.await()
            VoiceDownload(ByteArrayInputStream(data), data.size.toLong())
        }
        assertTrue(installer.start())
        assertFalse(installer.start())
        release.countDown()
        assertEquals(VoiceState.Installed, finish(installer))
        assertFalse(installer.start())
        assertEquals(1, opened.get())
        assertEquals(listOf("pack"), installer.dir.parentFile!!.list()!!.toList())
    }

    @Test fun shortDownloadFailsAndCanBeRetried() {
        val data = archive()
        var attempt = 0
        val voices = folder.newFolder()
        val installer = VoiceInstaller(voices, spec, CoroutineScope(Dispatchers.Default)) {
            val sent = if (attempt++ == 0) data.copyOf(data.size / 2) else data
            VoiceDownload(ByteArrayInputStream(sent), data.size.toLong())
        }
        installer.start()
        assertTrue(finish(installer) is VoiceState.Failed)
        assertFalse(installer.dir.exists())
        assertEquals(0, voices.list()!!.size)
        assertTrue(installer.start())
        assertEquals(VoiceState.Installed, finish(installer))
    }

    @Test fun archivePathsCannotEscape() {
        val data = archive("../../escaped.bin")
        val voices = folder.newFolder("a", "b")
        val installer = VoiceInstaller(voices, spec, CoroutineScope(Dispatchers.Default)) {
            VoiceDownload(ByteArrayInputStream(data), data.size.toLong())
        }
        installer.start()
        assertTrue(finish(installer) is VoiceState.Failed)
        assertFalse(File(voices.parentFile, "escaped.bin").exists())
    }
}
