package com.ycngmn.nobook.utils

import android.os.Build
import android.os.Message
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import com.multiplatform.webview.web.AccompanistWebChromeClient

/**
 * WebChromeClient for a page that can open a Messenger call.
 *
 * Three things are needed here and none of them exist in Nobook:
 *  - onPermissionRequest grants the camera/microphone getUserMedia() asks for,
 *    otherwise the browser rejects the call with NotAllowedError;
 *  - onCreateWindow attaches a *new* WebView when Messenger opens its call
 *    window, because Messenger calls use window.open() and give up silently
 *    when no window is created (and reusing the parent WebView throws);
 *  - onShowFileChooser keeps the existing upload-photo/file-picker behaviour.
 */
internal class MessagesWebChromeClient(
    private val permissionBridge: MessagesPermissionBridge,
    private val popupHost: MessagesPopupHost,
    private val fileChooser: FileChoosableWebChromeClient,
) : AccompanistWebChromeClient() {

    override fun onPermissionRequest(request: PermissionRequest) {
        if (!permissionBridge.handle(request)) {
            request.deny()
        }
    }

    override fun onPermissionRequestCanceled(request: PermissionRequest) {
        // Nothing to release; the pending dialog, if any, is dismissed by the
        // activity result callback.
    }

    override fun onShowFileChooser(
        webView: WebView?,
        filePathCallback: android.webkit.ValueCallback<Array<android.net.Uri>>?,
        fileChooserParams: WebChromeClient.FileChooserParams?,
    ): Boolean = fileChooser.onShowFileChooser(webView, filePathCallback, fileChooserParams)

    /**
     * Called by Chromium when a page runs window.open(). A fresh WebView is
     * created and handed back through the message; the parent WebView must not
     * be reused (IllegalArgumentException: Parent WebView cannot host its own
     * popup window).
     */
    override fun onCreateWindow(
        view: WebView?,
        isDialog: Boolean,
        isUserGesture: Boolean,
        resultMsg: Message?,
    ): Boolean {
        val parent = view ?: return false
        val message = resultMsg ?: return false
        val popup = NobookWebView(parent.context)

        popup.settings.javaScriptEnabled = true
        popup.settings.domStorageEnabled = true
        popup.settings.mediaPlaybackRequiresUserGesture = false
        popup.settings.javaScriptCanOpenWindowsAutomatically = true
        popup.settings.userAgentString = parent.settings.userAgentString
        popup.webViewClient = MessagesPopupWebViewClient(parent.context)
        popup.webChromeClient = this

        popupHost.show(popup)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            // Chromium hands us a message whose target is already a
            // WebViewTransport; we only have to attach the new WebView to it
            // and dispatch the message. (The transport is an inner class in the
            // SDK stubs, so it cannot be constructed directly from Kotlin.)
            try {
                val transport = Message.obtain(message) as WebView.WebViewTransport
                transport.setWebView(popup)
                message.sendToTarget()
                return true
            } catch (_: Throwable) {
                // No transport was attached; fall through and load the inbox.
            }
        }

        // API 23 has no WebViewTransport; load the inbox ourselves.
        popup.loadUrl(MESSAGES_URL)
        return true
    }
}
