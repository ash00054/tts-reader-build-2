package com.ttsreader.app.web

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Message
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream

data class Blocking(val ads: Boolean, val popups: Boolean, val images: Boolean)

private fun isWeb(url: Uri) = url.scheme == "http" || url.scheme == "https"

/** A WebView with the reader's three blockers. Call applyBlocking() whenever the settings change. */
@SuppressLint("ViewConstructor", "SetJavaScriptEnabled")
class BlockingWebView(
    context: Context,
    private val onAddress: (String) -> Unit,
    private val onCrash: () -> Unit,
) : WebView(context) {
    // Read from the WebView's network thread.
    @Volatile private var blocking = Blocking(ads = true, popups = true, images = true)
    private var applied: Blocking? = null

    /** The address of the latest page if it failed to load, so an error page is not read as a story. */
    @Volatile var failedUrl: String? = null
        private set

    init {
        settings.javaScriptEnabled = true // many story sites need it
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true

        webViewClient = object : WebViewClient() {
            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) failedUrl = request.url.toString()
            }

            override fun onReceivedHttpError(
                view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse,
            ) {
                if (request.isForMainFrame) failedUrl = request.url.toString()
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (request.isForMainFrame) failedUrl = null // a new attempt, e.g. after a browser check
                if (blocking.ads && AdBlocker.isAd(request.url.host)) {
                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                }
                return null
            }

            // True means "do not load it": other apps' links (intent:, market:) and ad pages.
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                !isWeb(request.url) || (blocking.ads && AdBlocker.isAd(request.url.host))

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                if (url.startsWith("http://") || url.startsWith("https://")) onAddress(url)
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                onCrash() // the screen closes and releases this view; the app itself survives
                return true
            }
        }

        // Only used when pop-ups are allowed: the new window's address is opened in this view.
        webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(
                view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message,
            ): Boolean {
                if (blocking.popups) return false
                val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                val carrier = WebView(view.context)
                carrier.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(popup: WebView, request: WebResourceRequest): Boolean {
                        val url = request.url
                        if (isWeb(url) && !(blocking.ads && AdBlocker.isAd(url.host))) view.loadUrl(url.toString())
                        popup.post { popup.destroy() }
                        return true
                    }
                }
                transport.webView = carrier
                resultMsg.sendToTarget()
                return true
            }
        }
    }

    fun applyBlocking(next: Blocking) {
        if (next == applied) return
        val reload = applied != null
        applied = next
        blocking = next
        // false: a link that wants a new window stays in this one, and scripts cannot open windows.
        settings.setSupportMultipleWindows(!next.popups)
        settings.javaScriptCanOpenWindowsAutomatically = !next.popups
        settings.loadsImagesAutomatically = next.images
        settings.blockNetworkImage = !next.images
        if (reload) reload()
    }
}
