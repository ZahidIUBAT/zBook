package com.ycngmn.nobook.utils

import android.content.Context
import android.webkit.WebView

/**
 * Nobook's WebView subclass.
 *
 * `setSupportMultipleWindows(true)` is what makes `window.open()` reachable from
 * the page: Chromium drops popup windows when it is false, and Messenger's call
 * page is opened exactly that way. The companion `MessagesWebChromeClient`
 * creates the window; this class only enables the mechanism.
 */
internal class NobookWebView(context: Context) : WebView(context) {
    init {
        // Multi-window support is a WebSettings flag, not a WebView method.
        settings.setSupportMultipleWindows(true)
        settings.javaScriptCanOpenWindowsAutomatically = true
    }
}
