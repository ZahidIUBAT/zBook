package com.zahidiubat.zbook.media;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * The URL half of "highest possible quality", tested on the shapes Facebook
 * actually serves.
 *
 * <p>These strings are the difference between saving a 2048-pixel photograph and
 * saving the 600-pixel copy the feed rendered. Every case below is a URL shape seen
 * in this project's own probes or in the public client.
 */
public class MediaUrlTest {

    private static final String THUMB =
            "https://scontent-lax3-1.xx.fbcdn.net/v/t39.30808-6/12345_n.jpg"
                    + "?stp=dst-jpg_s600x600&_nc_cat=101&oh=00_abc&oe=6700ABCD";

    @Test
    public void theRenderedSizeIsRaisedToTheLargest() {
        String full = MediaUrl.fullSize(THUMB);
        assertTrue(full.contains("dst-jpg_s2048x2048"));
        assertFalse(full.contains("s600x600"));
        // Everything else in the URL — signature parameters included — is untouched:
        // drop the oh/oe pair and the CDN answers 403.
        assertTrue(full.contains("oh=00_abc"));
        assertTrue(full.contains("oe=6700ABCD"));
    }

    @Test
    public void orientationSurvivesTheRaise() {
        String wide = MediaUrl.fullSize("https://scontent.xx.fbcdn.net/v/a.jpg?stp=dst-jpg_s960x540");
        assertTrue(wide.contains("s2048x1152"));
        String tall = MediaUrl.fullSize("https://scontent.xx.fbcdn.net/v/a.jpg?stp=dst-jpg_p540x960");
        assertTrue(tall.contains("p1152x2048"));
    }

    @Test
    public void aCropPrefixIsNotMistakenForASize() {
        // stp=c0.5000x0.5000f_dst-jpg_p960x960 is a fractional crop plus a size.
        String url = "https://scontent.xx.fbcdn.net/v/a.jpg?stp=c0.5000x0.5000f_dst-jpg_p960x960";
        String full = MediaUrl.fullSize(url);
        assertTrue(full.contains("c0.5000x0.5000f_dst-jpg_p2048x2048"));
    }

    @Test
    public void urlsWithoutASizeAreLeftAlone() {
        String plain = "https://scontent.xx.fbcdn.net/v/t39.30808-6/12345_n.jpg?oh=1&oe=2";
        assertEquals(plain, MediaUrl.fullSize(plain));
        // A size in the path is a size, though.
        String path = "https://scontent.xx.fbcdn.net/v/t1/s600x600/12345_n.jpg";
        assertTrue(MediaUrl.fullSize(path).contains("/s2048x2048/"));
    }

    @Test
    public void nothingOutsideFacebookIsRewritten() {
        String other = "https://example.com/picture?stp=dst-jpg_s600x600";
        assertEquals(other, MediaUrl.fullSize(other));
        assertFalse(MediaUrl.isFacebookMedia(other));
        assertTrue(MediaUrl.isFacebookMedia(THUMB));
    }

    @Test
    public void theSizeIsReadBackForTheLabel() {
        assertArrayEquals(new int[]{600, 600}, MediaUrl.size(THUMB));
        assertArrayEquals(new int[]{960, 540},
                MediaUrl.size("https://x.fbcdn.net/a.jpg?stp=dst-jpg_s960x540"));
        assertArrayEquals(new int[]{0, 0}, MediaUrl.size("https://x.fbcdn.net/a.jpg"));
        assertArrayEquals(new int[]{0, 0}, MediaUrl.size(null));
        assertEquals(600L * 600L, MediaUrl.pixels(THUMB));
    }
}
