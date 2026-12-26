package com.plasmatv.browser.engine

import android.net.Uri
import android.webkit.WebResourceResponse
import com.plasmatv.browser.data.BrowserPrefs
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicInteger

class AdBlocker(private val prefs: BrowserPrefs) {
    private val sessionBlocked = AtomicInteger(0)

    private val blockedHosts = hashSetOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "amazon-adsystem.com",
        "adnxs.com",
        "adsrvr.org",
        "criteo.com",
        "criteo.net",
        "outbrain.com",
        "taboola.com",
        "pubmatic.com",
        "rubiconproject.com",
        "openx.net",
        "moatads.com",
        "scorecardresearch.com",
        "quantserve.com",
        "advertising.com",
        "adroll.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "exoclick.com",
        "trafficjunky.net",
        "zedo.com",
        "casalemedia.com",
        "media.net",
        "mgid.com",
        "revcontent.com",
        "adcolony.com",
        "unityads.unity3d.com",
        "applovin.com",
        "smartadserver.com",
        "yieldmo.com",
        "sharethrough.com",
        "indexww.com",
        "triplelift.com",
        "33across.com",
        "advertising.apple.com",
        "analytics.yahoo.com",
        "ads.yahoo.com",
        "pixel.advertising.com",
        "ad.doubleclick.net",
        "stats.g.doubleclick.net",
        "tpc.googlesyndication.com",
        "securepubads.g.doubleclick.net"
    )

    fun shouldBlock(uri: Uri?): Boolean {
        if (!prefs.adBlockEnabled || uri == null) return false
        val host = uri.host?.lowercase() ?: return false
        if (blockedHosts.contains(host)) {
            incrementCount()
            return true
        }
        var dotIndex = host.indexOf('.')
        while (dotIndex != -1) {
            val parent = host.substring(dotIndex + 1)
            if (blockedHosts.contains(parent)) {
                incrementCount()
                return true
            }
            dotIndex = host.indexOf('.', dotIndex + 1)
        }
        return false
    }

    private fun incrementCount() {
        val count = sessionBlocked.incrementAndGet()
        if (count % 5 == 0) {
            prefs.blockedAdsCount = prefs.blockedAdsCount + 5
        }
    }

    fun totalBlocked(): Int = prefs.blockedAdsCount + (sessionBlocked.get() % 5)

    fun resetCounter() {
        sessionBlocked.set(0)
        prefs.blockedAdsCount = 0
    }

    fun emptyResponse(): WebResourceResponse = WebResourceResponse(
        "text/plain",
        "utf-8",
        ByteArrayInputStream(ByteArray(0))
    )
}
