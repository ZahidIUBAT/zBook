package com.ycngmn.nobook.utils

import com.multiplatform.webview.request.RequestInterceptor
import com.multiplatform.webview.request.WebRequest
import com.multiplatform.webview.request.WebRequestInterceptResult
import com.multiplatform.webview.web.WebViewNavigator

class ExternalRequestInterceptor(
    private val handleExternalUrl: (String) -> Unit,
    private val onMessagesUrl: (String) -> Unit = {},
    /** Set to false inside a Messages-only view, where messages URLs are the destination. */
    private val interceptMessages: Boolean = true,
) : RequestInterceptor {

    override fun onInterceptUrlRequest(
        request: WebRequest,
        navigator: WebViewNavigator
    ): WebRequestInterceptResult {

        // Facebook's mobile site sends Messages traffic to messenger.com,
        // m.me or fb-messenger://. Those pages either redirect to the Messenger
        // app or render poorly in a mobile WebView; open them in the desktop
        // Messages activity instead.
        if (interceptMessages && request.isForMainFrame && isMessagesUrl(request.url)) {
            onMessagesUrl(messagesDesktopUrl(request.url))
            return WebRequestInterceptResult.Reject
        }

        // Only Facebook's and Messenger's own pages stay in the WebView. The host
        // is matched on label boundaries so lookalikes such as notfacebook.com
        // are still treated as external, and l./lm. link wrappers are excluded
        // because their target is only known after following them.
        val internalUrlRegex = Regex(
            """^https?://(?!(?:l|lm)\.)(?:[a-z0-9-]+\.)*(?:facebook|messenger)\.com(?:[/:?#]|$)""",
            RegexOption.IGNORE_CASE
        )
        return if (request.isForMainFrame && internalUrlRegex.containsMatchIn(request.url)) {
            WebRequestInterceptResult.Allow
        } else {
            handleExternalUrl(fbRedirectSanitizer(request.url))
            WebRequestInterceptResult.Reject
        }
    }
}
