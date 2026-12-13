package com.ycngmn.nobook.ui.screens

import android.content.Context
import android.content.Intent
import android.view.View
import android.webkit.CookieManager
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import com.multiplatform.webview.web.PlatformWebViewParams
import com.multiplatform.webview.web.WebView
import com.multiplatform.webview.web.rememberSaveableWebViewState
import com.multiplatform.webview.web.rememberWebViewNavigator
import com.ycngmn.nobook.utils.BlockingWebViewClient
import com.ycngmn.nobook.utils.DESKTOP_USER_AGENT
import com.ycngmn.nobook.utils.ExternalRequestInterceptor
import com.ycngmn.nobook.utils.MessagesPopupHost
import com.ycngmn.nobook.utils.MessagesPermissionBridge
import com.ycngmn.nobook.utils.MessagesWebChromeClient
import com.ycngmn.nobook.utils.MESSAGES_URL
import com.ycngmn.nobook.utils.NobookWebView
import com.ycngmn.nobook.utils.rememberFileChooserChromeClient
import com.ycngmn.nobook.utils.jsBridge.ClipboardBridge
import com.ycngmn.nobook.utils.jsBridge.DownloadBridge

/**
 * Desktop Messages, rendered in its own WebView.
 *
 * Messenger's mobile layout is not usable — Facebook serves "mobile browser can't
 * use Messenger" — and the call controls only exist on the desktop layout. Calls
 * are therefore entered from a dedicated activity that loads
 * facebook.com/messages with the desktop user agent, so the mobile feed chrome and
 * the "mobile browser" interstitial never appear.
 */
@Composable
fun MessagesWebView(url: String = MESSAGES_URL) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    if (activity is ComponentActivity) MessagesScreen(url, activity, context)
}

@Composable
private fun MessagesScreen(
    url: String,
    activity: ComponentActivity,
    context: Context
) {
    val state = rememberSaveableWebViewState(url)
    val navigator = rememberWebViewNavigator(
        requestInterceptor = ExternalRequestInterceptor(
            handleExternalUrl = { externalUrl -> openExternal(context, externalUrl) },
            // Conversation URLs are the destination here; only the ones that
            // leave the Facebook domain should go to the system browser.
            interceptMessages = false
        )
    )

    LaunchedEffect(navigator) {
        if (state.viewState == null) navigator.loadUrl(url)
    }

    BackHandler {
        if (navigator.canGoBack) navigator.navigateBack()
    }

    val fileChooser = rememberFileChooserChromeClient()
    val permissionBridge = remember { MessagesPermissionBridge(activity) }
    val popupHost = remember { MessagesPopupHost(activity) }
    val chromeClient = remember { MessagesWebChromeClient(permissionBridge, popupHost, fileChooser) }
    val webViewParams = remember(chromeClient) {
        PlatformWebViewParams(
            client = BlockingWebViewClient(),
            chromeClient = chromeClient
        )
    }

    // The call window is a separate window; back closes it before leaving the page.
    BackHandler(enabled = popupHost.isShowing) { popupHost.dismiss() }

    WebView(
        modifier = Modifier.fillMaxSize().background(Color.Transparent),
        state = state,
        navigator = navigator,
        platformWebViewParams = webViewParams,
        captureBackPresses = false,
        factory = { param -> NobookWebView(param.context) },
        onCreated = { webView ->
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(webView, true)
            cookieManager.flush()

            // The desktop UA is what makes the conversation list and the call
            // controls render; the mobile UA gets the "mobile browser" interstitial.
            webView.settings.userAgentString = DESKTOP_USER_AGENT

            webView.apply {
                addJavascriptInterface(DownloadBridge(context), "DownloadBridge")
                addJavascriptInterface(ClipboardBridge(context), "ClipboardBridge")
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                overScrollMode = View.OVER_SCROLL_NEVER
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                settings.setSupportZoom(true)
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
            }
            state.webSettings.apply {
                isJavaScriptEnabled = true
                androidWebSettings.apply {
                    domStorageEnabled = true
                    hideDefaultVideoPoster = true
                    mediaPlaybackRequiresUserGesture = false
                }
            }
        }
    )
}

private fun openExternal(context: Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, url.toUri()).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        )
    }
}
