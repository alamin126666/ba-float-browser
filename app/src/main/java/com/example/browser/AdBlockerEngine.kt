package com.example.browser

import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import com.example.core.security.UrlSecurityValidator
import java.io.ByteArrayInputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Filter-list based Ad & Tracker blocker for WebView subresource requests.
 * Uses EasyList / EasyPrivacy-inspired domain rules + path token matching,
 * while strictly preserving main-frame navigation and allowlisted sites.
 */
class AdBlockerEngine {

    @Volatile
    var adBlockingEnabled: Boolean = true

    @Volatile
    var trackerBlockingEnabled: Boolean = true

    private val allowlistDomains = ConcurrentHashMap.newKeySet<String>()
    private val sessionBlockedCounts = ConcurrentHashMap<String, AtomicInteger>()

    // Maintained curated ad network host rules (EasyList subset)
    private val adDomains = hashSetOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "ads.pubmatic.com",
        "adnxs.com",
        "rubiconproject.com",
        "openx.net",
        "criteo.com",
        "criteo.net",
        "taboola.com",
        "outbrain.com",
        "amazon-adsystem.com",
        "moatads.com",
        "adroll.com",
        "bidswitch.net",
        "casalemedia.com",
        "smartadserver.com",
        "zedo.com",
        "yieldmo.com",
        "media.net",
        "revcontent.com",
        "mgid.com",
        "sharethrough.com",
        "triplelift.com",
        "33across.com",
        "spotxchange.com",
        "teads.tv",
        "unityads.unity3d.com",
        "applovin.com",
        "vungle.com",
        "inmobi.com",
        "smaato.net",
        "advertising.com",
        "adform.net",
        "adcolony.com"
    )

    // Maintained curated tracker / analytics host rules (EasyPrivacy subset)
    private val trackerDomains = hashSetOf(
        "google-analytics.com",
        "analytics.google.com",
        "googletagmanager.com",
        "scorecardresearch.com",
        "quantserve.com",
        "hotjar.com",
        "mixpanel.com",
        "segment.io",
        "segment.com",
        "amplitude.com",
        "fullstory.com",
        "mouseflow.com",
        "crazyegg.com",
        "chartbeat.com",
        "newrelic.com",
        "nr-data.net",
        "omtrdc.net",
        "demdex.net",
        "krxd.net",
        "bluekai.com",
        "exelator.com",
        "rlcdn.com",
        "tapad.com",
        "branch.io",
        "appsflyer.com",
        "adjust.com",
        "kochava.com",
        "pixel.facebook.com",
        "connect.facebook.net",
        "analytics.twitter.com",
        "ads-twitter.com",
        "bat.bing.com",
        "clarity.ms"
    )

    private val adPathHints = listOf(
        "/pagead/",
        "/ads/js/",
        "/adserver/",
        "/ad_banner",
        "/sponsored-ads/",
        "/doubleclick/"
    )

    fun updateAllowlist(domains: Collection<String>) {
        allowlistDomains.clear()
        domains.forEach { d ->
            val normalized = d.trim().lowercase()
            if (normalized.isNotEmpty()) allowlistDomains.add(normalized)
        }
    }

    fun isSiteAllowlisted(pageUrl: String?): Boolean {
        val host = UrlSecurityValidator.extractHost(pageUrl)
        if (host.isEmpty()) return false
        return matchesDomainSet(host, allowlistDomains)
    }

    fun getBlockedCountForSession(sessionId: String): Int =
        sessionBlockedCounts[sessionId]?.get() ?: 0

    fun resetSessionCount(sessionId: String) {
        sessionBlockedCounts.remove(sessionId)
    }

    fun shouldBlock(
        request: WebResourceRequest,
        currentPageUrl: String?,
        sessionId: String,
        onBlockedCallback: () -> Unit
    ): WebResourceResponse? {
        if (!adBlockingEnabled && !trackerBlockingEnabled) return null
        if (request.isForMainFrame) return null

        val pageHost = UrlSecurityValidator.extractHost(currentPageUrl)
        if (pageHost.isNotEmpty() && matchesDomainSet(pageHost, allowlistDomains)) {
            return null
        }

        val reqUri = request.url ?: return null
        val reqHost = reqUri.host?.lowercase() ?: return null
        // Never block first-party essential assets unless path is explicit ad path
        val isSameDomain = pageHost.isNotEmpty() &&
            (reqHost == pageHost || reqHost.endsWith(".$pageHost") || pageHost.endsWith(".$reqHost"))

        val blockedAsAd = adBlockingEnabled && (
            matchesDomainSet(reqHost, adDomains) ||
                (!isSameDomain && adPathHints.any { reqUri.toString().lowercase().contains(it) })
            )
        val blockedAsTracker = trackerBlockingEnabled && !isSameDomain && matchesDomainSet(reqHost, trackerDomains)

        if (blockedAsAd || blockedAsTracker) {
            sessionBlockedCounts.getOrPut(sessionId) { AtomicInteger(0) }.incrementAndGet()
            onBlockedCallback()
            return WebResourceResponse(
                "text/plain",
                "utf-8",
                ByteArrayInputStream(ByteArray(0))
            )
        }
        return null
    }

    private fun matchesDomainSet(host: String, domainSet: Set<String>): Boolean {
        if (domainSet.isEmpty()) return false
        var candidate = host.lowercase()
        while (candidate.isNotEmpty()) {
            if (candidate in domainSet) return true
            val dotIndex = candidate.indexOf('.')
            if (dotIndex < 0) break
            candidate = candidate.substring(dotIndex + 1)
        }
        return false
    }
}
