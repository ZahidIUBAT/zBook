package com.ycngmn.nobook.utils

import android.app.Activity
import android.app.Dialog
import android.webkit.WebView

/**
 * Hosts the separate window Messenger opens for a call. Android WebView does not
 * create popups by itself; [MessagesWebChromeClient.onCreateWindow] supplies a
 * new WebView and this class attaches it to a full-screen dialog.
 */
class MessagesPopupHost(private val activity: Activity) {

    private var dialog: Dialog? = null

    val isShowing: Boolean get() = dialog?.isShowing == true

    fun show(webView: WebView) {
        dialog?.takeIf { it.isShowing }?.dismiss()

        val next = Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        next.setContentView(webView)
        next.setOnDismissListener {
            runCatching { webView.destroy() }
            if (dialog === next) dialog = null
        }
        dialog = next
        next.show()
        webView.requestFocus()
    }

    fun dismiss() {
        dialog?.dismiss()
    }
}
