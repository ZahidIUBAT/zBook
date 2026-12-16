package com.zahidiubat.zbook.media;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.net.MalformedURLException;
import java.net.URL;

/**
 * Which pages {@link Page} is willing to fetch.
 *
 * <p>This is the fence around a request the app makes by itself, with the user's
 * cookies attached. It has to be Facebook and Messenger, it has to be https, and a
 * URL that fails either test must never reach the network.
 */
public class PageTest {

    private static URL url(String value) throws MalformedURLException {
        return new URL(value);
    }

    @Test
    public void facebookOverHttpsIsAllowed() throws Exception {
        assertTrue(Page.allowed(url("https://m.facebook.com/watch/?v=1")));
        assertTrue(Page.allowed(url("https://www.facebook.com/PrivateUSAB/videos/123/")));
        assertTrue(Page.allowed(url("https://m.messenger.com/")));
        assertTrue(Page.allowed(url("https://facebook.com/")));
    }

    @Test
    public void anythingElseIsRefused() throws Exception {
        assertFalse(Page.allowed(url("http://m.facebook.com/")));
        assertFalse(Page.allowed(url("https://evil.example/facebook.com")));
        assertFalse(Page.allowed(url("https://facebook.com.evil.example/")));
        assertFalse(Page.allowed(url("https://scontent.xx.fbcdn.net/v/x.jpg")));
        assertFalse(Page.allowed(url("https://m.facebook.com:8443/")));
    }
}
