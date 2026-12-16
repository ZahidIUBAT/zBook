package com.zahidiubat.zbook.web;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;

import com.zahidiubat.zbook.data.Prefs;
import com.zahidiubat.zbook.ui.Palette;

import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewFeature;

/**
 * WebView construction and configuration.
 *
 * <p>Every WebView the app makes goes through here, so a setting cannot drift
 * between the feed, the Messages screen and the call window. The important ones:
 *
 * <ul>
 *   <li><b>third-party cookies</b> — Facebook's login, Messenger's call page and
 *       its CDN all rely on them; off, the app reports "you are logged out"
 *       seconds after a successful login.</li>
 *   <li><b>multiple windows</b> — desktop Messenger opens a call with
 *       {@code window.open}. With this off, that call silently does nothing,
 *       because there is no window for it to open into.</li>
 *   <li><b>media without a gesture</b> — otherwise a call's remote audio never
 *       starts until the user taps the call page.</li>
 *   <li><b>no file access, no mixed content</b> — the app never needs either,
 *       and both are attack surface.</li>
 * </ul>
 */
public final class ZWebView extends WebView {

    private ZWebView(Context context) {
        super(context);
    }

    @SuppressLint("SetJavaScriptEnabled")
    public static ZWebView create(Context context, Prefs prefs, boolean desktop) {
        ZWebView web = new ZWebView(context);
        web.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // Matching the app's background stops a white flash between pages, and in
        // AMOLED mode the gap between pages is genuinely black.
        web.setBackgroundColor(Palette.background(prefs.amoled()));

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setAllowFileAccess(false);
        // Content access, on purpose: a photo picked with ACTION_GET_CONTENT is a
        // content:// URI, and with this off the renderer cannot read what the user
        // chose — the upload sits at 0% forever. File-system access stays off, and
        // pages are still only reachable over https.
        s.setAllowContentAccess(true);
        s.setSaveFormData(false);
        s.setGeolocationEnabled(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setDisplayZoomControls(false);
        s.setBuiltInZoomControls(prefs.get(Prefs.PINCH_ZOOM, false));
        s.setSupportZoom(prefs.get(Prefs.PINCH_ZOOM, false));
        String mobile = Urls.mobileUserAgent(s.getUserAgentString());
        s.setUserAgentString(desktop ? Urls.DESKTOP : mobile);
        // The polling job runs on a background thread and must not initialise a
        // WebView to ask what string to send; the real one is kept here instead.
        //
        // Always the *mobile* one, even when this WebView was built for the
        // desktop Messages layout: reading the tab bar out of m.facebook.com with
        // a Windows user agent is how the poll ended up reporting "not the mobile
        // site" for a whole release.
        prefs.rememberUserAgent(mobile);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        // A renderer that is asked to keep running through a call is less likely
        // to be reaped by the system mid-call.
        web.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false);
        // App, not browser: no glow at the ends of a scroll, no scrollbar gutter.
        web.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        // AMOLED asks for a dark page. Android's own algorithmic darkening rewrites
        // the page's colours rather than inverting the pixels, which is the only
        // version of "dark mode" that keeps photos and contrast intact.
        if (prefs.amoled() && WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            try {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(s, true);
            } catch (RuntimeException error) {
                android.util.Log.w("zBook/WebView", "darkening refused", error);
            }
        }

        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(web, true);

        web.addJavascriptInterface(new Bridge(prefs, web), "zbookBridge");
        Injector.install(web, prefs);
        return web;
    }

    /** Re-applies the settings that a layout switch changes. */
    public static void applyLayout(ZWebView web, Prefs prefs, boolean desktop) {
        WebSettings s = web.getSettings();
        // The remembered string is the mobile identity; deriving it from the
        // current one would turn a desktop user agent "mobile" by deleting "wv".
        String mobile = prefs.userAgent();
        if (mobile == null || mobile.isEmpty()) mobile = Urls.mobileUserAgent(s.getUserAgentString());
        s.setUserAgentString(desktop ? Urls.DESKTOP : mobile);
        prefs.rememberUserAgent(mobile);
        s.setBuiltInZoomControls(prefs.get(Prefs.PINCH_ZOOM, false));
        s.setSupportZoom(prefs.get(Prefs.PINCH_ZOOM, false));
    }
}
