package com.ycngmn.nobook.utils

import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import com.multiplatform.webview.web.AccompanistWebViewClient
import java.io.ByteArrayInputStream

/**
 * Enforces [BraveBlockList] and [isAdsPixelUrl] at the actual network-request
 * layer.
 *
 * [ExternalRequestInterceptor] only sees navigation attempts (it is wired to
 * shouldOverrideUrlLoading), so it never gets a chance to evaluate the image,
 * script, XHR or fetch calls that ad and tracker networks actually use.
 * shouldInterceptRequest fires for every subresource the page loads, which is
 * where that traffic travels.
 *
 * Returning an empty response is required to block a request: returning null
 * means "not intercepted" and the request would load normally.
 */
class BlockingWebViewClient : AccompanistWebViewClient() {

    override fun shouldInterceptRequest(
        view: WebView?,
        request: WebResourceRequest?
    ): WebResourceResponse? {
        val url = request?.url?.toString()
        if (url != null &&
            (isAdsPixelUrl(url) || BraveBlockList.isBlocked(url, request.isForMainFrame))
        ) {
            return WebResourceResponse(
                "text/plain",
                "utf-8",
                ByteArrayInputStream(ByteArray(0))
            )
        }
        return super.shouldInterceptRequest(view, request)
    }

    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun shouldInterceptRequest(view: WebView?, url: String?): WebResourceResponse? {
        if (url != null && (isAdsPixelUrl(url) || BraveBlockList.isBlocked(url))) {
            return WebResourceResponse(
                "text/plain",
                "utf-8",
                ByteArrayInputStream(ByteArray(0))
            )
        }
        return super.shouldInterceptRequest(view, url)
    }
}
