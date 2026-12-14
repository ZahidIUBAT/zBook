package com.zahidiubat.zbook.media;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * A media address comes from the page, and the page is the internet.
 *
 * <p>These are the four ways an address that "looks like Facebook" is not: the
 * wrong scheme, the wrong port, a lookalike host, and a host that is simply
 * somebody else's.
 */
public class MediaPolicyTest {

    @Test
    public void aFacebookCdnAddressIsAllowed() {
        assertTrue(MediaSaver.isAllowedMediaUrl("https://scontent.xx.fbcdn.net/v/t1/t.jpg?stp=dst-jpg"));
    }

    @Test
    public void plainHttpIsRefused() {
        assertFalse(MediaSaver.isAllowedMediaUrl("http://scontent.xx.fbcdn.net/v/t1/t.jpg"));
    }

    @Test
    public void aLookalikeHostIsRefused() {
        assertFalse(MediaSaver.isAllowedMediaUrl("https://facebook.com.evil.example/x.jpg"));
        assertFalse(MediaSaver.isAllowedMediaUrl("https://notfbcdn.net/x.jpg"));
    }

    @Test
    public void anUnusualPortIsRefused() {
        assertFalse(MediaSaver.isAllowedMediaUrl("https://scontent.xx.fbcdn.net:8443/x.jpg"));
    }

    @Test
    public void somebodyElsesHostIsRefused() {
        assertFalse(MediaSaver.isAllowedMediaUrl("https://192.168.1.1/admin.jpg"));
        assertFalse(MediaSaver.isAllowedMediaUrl("https://example.com/x.jpg"));
        assertFalse(MediaSaver.isAllowedMediaUrl(null));
        assertFalse(MediaSaver.isAllowedMediaUrl("file:///etc/passwd"));
    }
}
