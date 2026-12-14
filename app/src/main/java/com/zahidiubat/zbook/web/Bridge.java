package com.zahidiubat.zbook.web;

import android.webkit.JavascriptInterface;

import com.zahidiubat.zbook.data.Prefs;

/**
 * The only thing Facebook's pages can call back into the app.
 *
 * <p>It is deliberately one-way and tiny: the script reports how many posts it
 * hid, so the count in Settings is real rather than decorative. Nothing here
 * accepts a URL or an action from the page.
 */
public final class Bridge {

    private final Prefs prefs;

    public Bridge(Prefs prefs) {
        this.prefs = prefs;
    }

    @JavascriptInterface
    public void hidden() {
        prefs.bumpHidden();
    }

    @JavascriptInterface
    public int hiddenTotal() {
        return prefs.hiddenTotal();
    }
}
