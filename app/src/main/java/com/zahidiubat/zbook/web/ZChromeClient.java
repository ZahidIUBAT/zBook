package com.zahidiubat.zbook.web;

import android.net.Uri;
import android.os.Message;
import android.view.View;
import android.webkit.ConsoleMessage;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebView;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The browser-UI half of the app: permissions, popups, uploads, fullscreen.
 *
 * <p>Each callback here maps to one thing that silently does nothing in a plain
 * WebView, and each of those is a feature a user would report as "broken":
 *
 * <ul>
 *   <li>no {@code onPermissionRequest} → camera and microphone are always denied,
 *       and a call fails with NotAllowedError before it starts;</li>
 *   <li>no {@code onCreateWindow} → desktop Messenger's {@code window.open} call
 *       page has nowhere to go, and pressing the call button does nothing;</li>
 *   <li>no {@code onShowFileChooser} → the photo picker in the post composer
 *       never opens;</li>
 *   <li>no {@code onShowCustomView} → a video's fullscreen button does nothing.</li>
 * </ul>
 */
public class ZChromeClient extends WebChromeClient {

    private static final Logger LOG = Logger.getLogger("zBook/Chrome");

    private final Host host;

    public ZChromeClient(Host host) {
        this.host = host;
    }

    @Override
    public void onPermissionRequest(PermissionRequest request) {
        String[] webResources = MediaPermissions.allowedResources(request.getResources());

        if (!MediaPermissions.isCallableOrigin(request.getOrigin()) || webResources.length == 0) {
            request.deny();
            return;
        }
        String[] androidPermissions = MediaPermissions.androidPermissionsFor(webResources);
        host.handleWebPermission(request, webResources, androidPermissions);
    }

    @Override
    public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
        if (!(resultMsg.obj instanceof WebView.WebViewTransport)) return false;

        // The child WebView has to exist and be attached to a window before the
        // transport is handed back, otherwise Chromium has nothing to render the
        // call page into and the popup is dropped.
        ZWebView child = ZWebView.create(view.getContext(), host.prefs(), true);
        child.setWebViewClient(new ZWebViewClient(host));
        child.setWebChromeClient(new ZChromeClient(host));
        host.openCallWindow(child);

        WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
        transport.setWebView(child);
        resultMsg.sendToTarget();
        return true;
    }

    @Override
    public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> callback,
                                     FileChooserParams params) {
        host.handleFileChooser(callback, params);
        return true;
    }

    @Override
    public void onShowCustomView(View view, CustomViewCallback callback) {
        host.enterFullscreen(view, callback);
    }

    @Override
    public void onHideCustomView() {
        host.leaveFullscreen();
    }

    @Override
    public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
        // Check-in wants location; nothing else does. Denied, and the page is told
        // so rather than left waiting.
        callback.invoke(origin, false, false);
    }

    @Override
    public boolean onConsoleMessage(ConsoleMessage message) {
        if (LOG.isLoggable(Level.FINE)) {
            LOG.fine(message.message() + " @" + message.sourceId() + ":" + message.lineNumber());
        }
        return true;
    }
}
