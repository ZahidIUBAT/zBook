package com.zahidiubat.zbook.web;

import com.zahidiubat.zbook.media.VideoTraffic;
import android.graphics.Bitmap;
import android.net.Uri;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import com.zahidiubat.zbook.data.Feature;
import com.zahidiubat.zbook.data.Prefs;

import java.io.ByteArrayInputStream;
import java.util.Locale;

/**
 * Navigation, filtering and failure handling.
 *
 * <p>The three interesting decisions live here:
 *
 * <ul>
 *   <li>Facebook and Messenger stay inside the app; everything else leaves it.
 *       A wrapper that lets the real Facebook app take over the moment a page
 *       links to {@code fb://} is not distraction-free, it is a launcher.</li>
 *   <li>Every subresource request passes the network filter, and a blocked one
 *       is answered locally with an empty body.</li>
 *   <li>A dead renderer is a reload, not a crash dialog with a tombstone.</li>
 * </ul>
 */
public final class ZWebViewClient extends WebViewClient {

    private static final String BLOCKED_MIME = "text/plain";
    private static final String BLOCKED_ENCODING = "utf-8";

    private final Host host;

    public ZWebViewClient(Host host) {
        this.host = host;
    }

    @Override
    public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
        Uri uri = request.getUrl();
        return route(view, uri);
    }

    private boolean route(WebView view, Uri uri) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String hostName = uri.getHost();

        switch (scheme) {
            case "http":
            case "https": {
                String cleaned = host.prefs().get(Feature.STRIP_TRACKERS.key, true)
                        ? Urls.stripParams(Urls.unwrap(uri.toString()))
                        : Urls.unwrap(uri.toString());

                // m.facebook.com/messages answers "Use Messenger to keep chatting";
                // the tab is the only place that screen belongs. Any https link to
                // it from the feed is the Messages layer instead.
                String path = Uri.parse(cleaned).getPath();
                if (path != null && (path.equals("/messages") || path.startsWith("/messages/"))
                        && Urls.isFacebookWeb(Uri.parse(cleaned).getHost()) && host.isMain(view)) {
                    host.openMessages();
                    return true;
                }

                if (Urls.staysInside(Uri.parse(cleaned).getHost())) {
                    if (!cleaned.equals(uri.toString())) {
                        view.loadUrl(cleaned);
                        return true;
                    }
                    return false; // load it here
                }
                // Always out. Loading a third-party page here used to be an option,
                // but this WebView carries zbookBridge and the injected script, and
                // a page can reach both from any frame — so the option is gone
                // rather than merely discouraged.
                host.openExternal(cleaned);
                return true;
            }
            case "about":
            case "data":
            case "blob":
                return false;
            case "javascript":
                return true; // never navigate to a javascript: URL
            default: {
                // fb://, fb-messenger://, intent://, market://, mailto:, tel:, sms:
                // Facebook's own deep links are translated back into the page they
                // mean and kept in the app; anything else is handed to the system.
                String https = Urls.fbSchemeToHttps(uri.toString());
                if (https != null) {
                    if (https.contains("/messages")) {
                        host.openMessages();
                    } else {
                        view.loadUrl(https);
                    }
                    return true;
                }
                host.openExternal(uri.toString());
                return true;
            }
        }
    }

    @Override
    public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
        // Every request the page makes passes here, including the video it is
        // playing. That is the only place a video's real address appears: the
        // element's src is a blob: and the page's markup names nothing.
        try {
            VideoTraffic.note(request.getUrl().toString());
        } catch (RuntimeException ignore) {
            // A stored URL is never worth a page load.
        }
        if (Net.shouldBlock(request.getUrl(), request.isForMainFrame())) {
            return new WebResourceResponse(BLOCKED_MIME, BLOCKED_ENCODING,
                    new ByteArrayInputStream(new byte[0]));
        }
        return null;
    }

    @Override
    public void onPageStarted(WebView view, String url, Bitmap favicon) {
        super.onPageStarted(view, url, favicon);
    }

    @Override
    public void onPageCommitVisible(WebView view, String url) {
        host.onPageVisible(view);
    }

    @Override
    public void onPageFinished(WebView view, String url) {
        host.onPageVisible(view);
    }

    @Override
    public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
        if (request.isForMainFrame()) {
            // Kept for Diagnostics: a black screen with no text is either this or
            // a dead renderer, and the two need different answers.
            PageHealth.noteError(error.getDescription() + " — " + request.getUrl());
            host.onLoadError(view);
        }
    }

    @Override
    public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
        host.onRendererCrash(view);
        // Returning true tells the framework we dealt with it. The WebView must
        // then be destroyed and replaced — touching it is what throws.
        return true;
    }
}
