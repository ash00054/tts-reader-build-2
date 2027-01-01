package com.ttsreader.app.web

/** A short list of common advertising and pop-up networks. A host matches with its subdomains. */
object AdBlocker {
    private val domains = setOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "googletagservices.com",
        "adservice.google.com", "google-analytics.com", "amazon-adsystem.com", "adnxs.com", "adsrvr.org",
        "criteo.com", "criteo.net", "pubmatic.com", "rubiconproject.com", "openx.net", "casalemedia.com",
        "advertising.com", "adform.net", "smartadserver.com", "moatads.com", "adsafeprotected.com",
        "taboola.com", "outbrain.com", "mgid.com", "revcontent.com", "media.net", "zedo.com",
        "sharethrough.com", "triplelift.com", "33across.com", "scorecardresearch.com", "popads.net",
        "popcash.net", "propellerads.com", "onclickads.net", "adsterra.com", "exoclick.com",
        "juicyads.com", "trafficjunky.net", "hilltopads.net", "adskeeper.com",
    )

    fun isAd(host: String?): Boolean {
        var name = host?.lowercase()?.trimEnd('.') ?: return false
        while (name.isNotEmpty()) {
            if (name in domains) return true
            name = name.substringAfter('.', "")
        }
        return false
    }
}
