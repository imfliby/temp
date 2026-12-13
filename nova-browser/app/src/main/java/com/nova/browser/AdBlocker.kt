package com.nova.browser

import android.net.Uri

object AdBlocker {
    private val blockedHosts = setOf(
        "doubleclick.net", "googlesyndication.com", "googletagservices.com",
        "google-analytics.com", "googletagmanager.com", "adservice.google.com",
        "pagead2.googlesyndication.com", "amazon-adsystem.com", "adnxs.com",
        "adsrvr.org", "criteo.com", "criteo.net", "outbrain.com", "taboola.com",
        "scorecardresearch.com", "quantserve.com", "quantcast.com", "moatads.com",
        "hotjar.com", "crazyegg.com", "optimizely.com", "adform.net", "adroll.com",
        "rubiconproject.com", "pubmatic.com", "openx.net", "casalemedia.com",
        "smartadserver.com", "media.net", "sharethrough.com", "teads.tv",
        "yieldmo.com", "gumgum.com", "spotxchange.com", "tremorhub.com",
        "2mdn.net", "innovid.com", "flashtalking.com", "sizmek.com", "zetaglobal.com"
    )

    private val blockedSubstrings = listOf("/ads/", "/adserver", "/advert", "/banner/", "/popunder", "/prebid", "/gpt/pubads")

    fun isBlocked(url: String): Boolean {
        val host = try {
            Uri.parse(url).host?.lowercase() ?: return false
        } catch (e: Exception) {
            return false
        }
        if (blockedHosts.any { host == it || host.endsWith(".$it") }) return true
        if (host.contains("adservice") || host.contains("adserver") || host.contains("analytics.")) return true
        val lower = url.lowercase()
        return blockedSubstrings.any { lower.contains(it) }
    }
}
