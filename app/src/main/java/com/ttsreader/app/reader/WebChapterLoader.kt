package com.ttsreader.app.reader

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.io.IOException

class WebChapterLoader(private val http: OkHttpClient) {
    /** url must already be normalised (see UrlNormalizer). */
    suspend fun load(url: String): Chapter = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0 (Linux; Android) TTSReader").build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("The site answered HTTP ${response.code}")
            val body = response.body ?: throw IOException("The site sent an empty page")
            // With no charset in the header, jsoup reads the page's own <meta charset>.
            val document = body.byteStream().use {
                Jsoup.parse(it, body.contentType()?.charset()?.name(), response.request.url.toString())
            }
            HtmlChapterParser.parse(document)
                ?: throw IOException("No readable text (the page may need JavaScript or a login)")
        }
    }
}
