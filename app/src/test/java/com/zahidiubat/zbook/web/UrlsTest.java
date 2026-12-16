package com.zahidiubat.zbook.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Host classification is a security boundary in this app: it decides what stays
 * inside the WebView, and which pages may hold the microphone. A look-alike
 * domain slipping through would be a phishing surface with a working camera.
 *
 * <p>Only the string-only helpers are tested here; {@code unwrap} and
 * {@code stripParams} parse with {@code android.net.Uri}, which does not exist on
 * a plain JVM — they are exercised on the emulator by the smoke test instead.
 */
public class UrlsTest {

    @Test
    public void facebookAndMessengerStayInside() {
        assertTrue(Urls.staysInside("www.facebook.com"));
        assertTrue(Urls.staysInside("m.facebook.com"));
        assertTrue(Urls.staysInside("www.messenger.com"));
        assertTrue(Urls.staysInside("messenger.com"));
        assertTrue(Urls.staysInside("m.me"));
    }

    @Test
    public void everythingElseGoesToTheBrowser() {
        assertFalse(Urls.staysInside("example.com"));
        assertFalse(Urls.staysInside("notfacebook.com"));
        assertFalse(Urls.staysInside("facebook.com.evil.example"));
        assertFalse(Urls.staysInside(null));
    }

    @Test
    public void onlyFacebookAndMessengerMayHoldTheMicrophone() {
        assertTrue(Urls.isCallableOrigin("www.facebook.com"));
        assertTrue(Urls.isCallableOrigin("www.messenger.com"));
        assertTrue(Urls.isCallableOrigin("static.xx.facebook.net"));
        assertFalse(Urls.isCallableOrigin("evil.example"));
        assertFalse(Urls.isCallableOrigin("facebook.com.evil.example"));
        assertFalse(Urls.isCallableOrigin("messenger.com.evil.example"));
    }

    @Test
    public void deepLinksBecomeWebPages() {
        assertEquals("https://www.facebook.com/123", Urls.fbSchemeToHttps("fb://profile/123"));
        assertEquals("https://www.facebook.com/messages/", Urls.fbSchemeToHttps("fb://messages"));
        assertEquals("https://www.facebook.com/messages/",
                Urls.fbSchemeToHttps("fb-messenger://anything"));
        assertEquals("https://www.facebook.com/", Urls.fbSchemeToHttps("fb://feed"));
    }

    @Test
    public void anUnknownDeepLinkIsLeftToTheSystem() {
        assertNull(Urls.fbSchemeToHttps("fb://somethingnew/1"));
        assertNull(Urls.fbSchemeToHttps("https://www.facebook.com/"));
        assertNull(Urls.fbSchemeToHttps(null));
    }

    @Test
    public void theAndroidWebViewMarkerIsRemoved() {
        String webView = "Mozilla/5.0 (Linux; Android 14; 2312DRA50G Build/UKQ1.230804.001; wv) "
                + "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/140.0.0.0 "
                + "Mobile Safari/537.36";
        String ua = Urls.mobileUserAgent(webView);

        assertFalse("wv marker still present: " + ua, ua.contains("; wv"));
        assertFalse("Version/4.0 still present: " + ua, ua.contains("Version/4.0"));
        assertTrue("the device model must survive: " + ua, ua.contains("2312DRA50G"));
        assertTrue(ua.contains("Chrome/"));
    }

    @Test
    public void aMissingUserAgentFallsBackToAndroidNotDesktop() {
        // This used to assert the opposite, and the opposite was a bug: the
        // notification poll sends this string to m.facebook.com, and a desktop
        // identity there is redirected to www.facebook.com, where the tab bar the
        // counts come from does not exist. The phone reported exactly that:
        // "Facebook answered with a page that is not the mobile site".
        String ua = Urls.mobileUserAgent(null);
        assertTrue(ua.contains("Android"));
        assertFalse(ua.contains("Windows"));
    }

    @Test
    public void aDesktopUserAgentIsNeverMadeMobileByTrimmingIt() {
        // Deleting "wv" from a Windows string leaves a Windows string.
        String ua = Urls.mobileUserAgent(Urls.DESKTOP);
        assertTrue("expected an Android identity, got: " + ua, ua.contains("Android"));
        assertFalse(ua.contains("Windows NT"));
    }

    @Test
    public void desktopIdentityIsRecognisedWhereverItComesFrom() {
        assertTrue(Urls.looksDesktop(Urls.DESKTOP));
        assertTrue(Urls.looksDesktop("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)"));
        assertFalse(Urls.looksDesktop(
                "Mozilla/5.0 (Linux; Android 14; SM-A065F) AppleWebKit/537.36 Mobile Safari/537.36"));
        // Nothing cached is not a desktop string; the callers have their own
        // fallback and asking them to distinguish "" from null buys nothing.
        assertFalse(Urls.looksDesktop(null));
        assertFalse(Urls.looksDesktop(""));
    }
}
