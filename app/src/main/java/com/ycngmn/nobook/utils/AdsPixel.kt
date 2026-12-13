package com.ycngmn.nobook.utils

import java.util.Locale

/**
 * Facebook's own Google Ads remarketing tag. Every full m.facebook.com page load
 * adds hidden www.fbsbx.com/paid_ads_pixel frames that load Google's gtag.js and
 * report the visit to doubleclick.net. Nothing on Facebook's pages depends on
 * it, so it can be rejected before it reaches the network.
 */
private val ADS_PIXEL_URL = Regex(
    """^https?://(?:[a-z0-9-]+\.)*fbsbx\.com(?::\d+)?/paid_ads_pixel(?:[/?#]|$)""",
    RegexOption.IGNORE_CASE
)

fun isAdsPixelUrl(url: String): Boolean = ADS_PIXEL_URL.containsMatchIn(url.lowercase(Locale.ROOT))
