package com.ttsreader.app.web

import android.content.Context
import com.ttsreader.app.reader.Chapter
import com.ttsreader.app.reader.HtmlChapterParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONTokener
import org.jsoup.Jsoup
import kotlin.coroutines.resume

class Rescued(val url: String, val chapter: Chapter)

/**
 * For chapters a plain download cannot get: loads the page in a WebView that is never shown, so it
 * also works with the screen off. Must be called on the main thread.
 */
class ChapterRescue(private val context: Context) {
    /** Tries the chapter's own address first, then presses next or previous on the current page. */
    suspend fun fetch(from: String, direct: String?, step: Int, old: Chapter): Rescued? {
        var crashed = false
        val view = BlockingWebView(context, onAddress = {}, onCrash = { crashed = true })
        try {
            view.applyBlocking(Blocking(ads = true, popups = true, images = false))
            view.layout(0, 0, 1080, 1920) // some pages load nothing into a zero-sized window

            if (direct != null) {
                view.loadUrl(direct)
                read(view, from, old) { crashed }?.let { return it }
            }
            if (crashed) return null
            view.loadUrl(from)
            val clicked = withTimeoutOrNull(PAGE_MILLIS) {
                var misses = 0
                while (!crashed && misses < MISSES_ON_A_LOADED_PAGE) {
                    delay(POLL_MILLIS)
                    if (evaluate(view, click(step)) == "true") return@withTimeoutOrNull true
                    // No link on a finished page means this is the first or last chapter.
                    if (evaluate(view, "document.readyState") == "complete") misses++
                }
                false
            }
            return if (clicked == true) read(view, from, old) { crashed } else null
        } finally {
            view.stopLoading()
            view.destroy()
        }
    }

    /** Waits for a different page whose text has stopped changing. */
    private suspend fun read(view: BlockingWebView, from: String, old: Chapter, crashed: () -> Boolean): Rescued? =
        withTimeoutOrNull(PAGE_MILLIS) {
            var last: List<String>? = null
            while (!crashed()) {
                delay(POLL_MILLIS)
                val url = view.url ?: continue
                if (url == from || url == view.failedUrl || !url.startsWith("http")) continue
                val html = evaluate(view, "document.documentElement.outerHTML") ?: continue
                val chapter = withContext(Dispatchers.Default) { HtmlChapterParser.parse(Jsoup.parse(html, url)) }
                    ?: continue
                if (chapter.paragraphs == old.paragraphs) continue
                if (chapter.paragraphs == last) return@withTimeoutOrNull Rescued(url, chapter)
                last = chapter.paragraphs
            }
            null
        }

    private suspend fun evaluate(view: BlockingWebView, script: String): String? =
        suspendCancellableCoroutine { continuation ->
            view.evaluateJavascript(script) { json ->
                if (continuation.isActive) {
                    val value = json?.let { JSONTokener(it).nextValue() }
                    continuation.resume(value?.toString()?.takeIf { it != "null" })
                }
            }
        }

    private fun click(step: Int): String {
        val rel = if (step > 0) "next" else "prev"
        val word = if (step > 0) "next" else "prev(ious)?"
        val marks = if (step > 0) HtmlChapterParser.NEXT_MARKS else HtmlChapterParser.PREVIOUS_MARKS
        return """
            (function () {
              var label = /^\W*$word(\s+(chapter|chap\.?|ch\.?|part|episode))?\W*$/i;
              var el = document.querySelector('a[rel=$rel]') ||
                Array.prototype.find.call(document.querySelectorAll('a,button,[role=button]'), function (e) {
                  return label.test((e.textContent || '').trim()) || label.test(e.getAttribute('aria-label') || '');
                });
              el = el || document.querySelector('$marks');
              if (el) { el.removeAttribute('target'); el.click(); return true; }
              var head = document.querySelector('link[rel=$rel]');
              if (head && head.href) { location.href = head.href; return true; }
              return false;
            })()
        """.trimIndent()
    }

    private companion object {
        const val PAGE_MILLIS = 20_000L
        const val POLL_MILLIS = 750L
        const val MISSES_ON_A_LOADED_PAGE = 5
    }
}
