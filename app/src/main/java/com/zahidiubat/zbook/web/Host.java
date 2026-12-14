package com.zahidiubat.zbook.web;

import android.net.Uri;
import android.view.View;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;

import com.zahidiubat.zbook.data.Prefs;

/**
 * Everything the app's WebViews need from their activity.
 *
 * <p>It exists so the WebView clients stay free of activity code (and can be
 * reasoned about on their own), and so the feed, the Messages screen and the
 * call window share one implementation of each behaviour.
 */
public interface Host {

    Prefs prefs();

    /** A link that does not belong to Facebook. */
    void openExternal(String url);

    /** Fired twice per page: at commit and at finish. Used for late injection. */
    void onPageVisible(android.webkit.WebView web);

    void openMessages();

    /** True for the feed's WebView, false for the Messages screen and call window. */
    boolean isMain(android.webkit.WebView view);

    /** A {@code window.open} child — in practice, a Messenger call page. */
    void openCallWindow(ZWebView child);

    void handleWebPermission(PermissionRequest request, String[] webResources, String[] androidPermissions);

    void handleFileChooser(ValueCallback<Uri[]> callback, WebChromeClient.FileChooserParams params);

    void enterFullscreen(View view, WebChromeClient.CustomViewCallback callback);

    void leaveFullscreen();

    void onRendererCrash(android.webkit.WebView failed);

    void onLoadError(android.webkit.WebView failed);

    void download(String url, String userAgent, String contentDisposition, String mimeType, long length);
}
