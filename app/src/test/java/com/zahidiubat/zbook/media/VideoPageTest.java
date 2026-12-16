package com.zahidiubat.zbook.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

/**
 * The page-reading half of video downloading: what a Facebook page names, and in what
 * order.
 *
 * <p>The failure this prevents is quiet and specific. A video played through Media
 * Source Extensions has no file in the DOM — the element's src is a {@code blob:} — so
 * the player cannot hand anything over, and "nothing under the finger to save" was the
 * app's honest answer to a page that named the file six times.
 */
public class VideoPageTest {

    @Test
    public void hdComesBeforeSdAndNothingIsLost() {
        String html = "{\"playable_url_quality_hd\":\"https:\\/\\/video.fbcdn.net\\/hd.mp4?oh=1\","
                + "\"sd_src\":\"https:\\/\\/video.fbcdn.net\\/sd.mp4?oh=2\"}";
        List<VideoPage.File> files = VideoPage.files(html);
        assertEquals(2, files.size());
        assertEquals("HD", files.get(0).quality);
        assertTrue(files.get(0).url.contains("hd.mp4"));
        assertEquals("SD", files.get(1).quality);
    }

    @Test
    public void escapedSlashesAreTheNormalCase() {
        String html = "{\"playable_url\":\"https:\\/\\/scontent.xx.fbcdn.net\\/v\\/t42\\/a.mp4\"}";
        assertEquals(1, VideoPage.files(html).size());
        assertTrue(VideoPage.files(html).get(0).url.startsWith("https://scontent."));
    }

    @Test
    public void theSameFileNamedTwiceIsOneRow() {
        String html = "{\"hd_src\":\"https:\\/\\/v.fbcdn.net\\/x.mp4\","
                + "\"playable_url\":\"https:\\/\\/v.fbcdn.net\\/x.mp4\"}";
        assertEquals(1, VideoPage.files(html).size());
    }

    @Test
    public void aManifestIsNotAFile() {
        String html = "{\"playable_url\":\"https:\\/\\/v.fbcdn.net\\/x.mpd?x=1\"}";
        assertTrue(VideoPage.files(html).isEmpty());
    }

    @Test
    public void anOffFacebookAddressIsRefused() {
        String html = "{\"playable_url\":\"https:\\/\\/evil.example\\/x.mp4\"}";
        assertEquals(1, VideoPage.files(html).size());
        // The extractor keeps it — the downloader's own allow-list is the second
        // gate — but it must never be reachable over http.
        String plain = "{\"playable_url\":\"http:\\/\\/v.fbcdn.net\\/x.mp4\"}";
        assertTrue(VideoPage.files(plain).isEmpty());
    }

    @Test
    public void theDownloadLinkIsDecodedWithoutTurningPlusIntoSpace() {
        String html = "<a href=\"/video_redirect/?src=https%3A%2F%2Fv.fbcdn.net%2Fa+b.mp4%3Foh%3D1\">x</a>";
        List<VideoPage.File> files = VideoPage.files(html);
        assertEquals(1, files.size());
        assertTrue("a plus in an address is a plus, not a space: " + files.get(0).url,
                files.get(0).url.contains("a+b.mp4"));
        assertTrue(files.get(0).url.contains("?oh=1"));
    }

    @Test
    public void anEmptyOrMissingPageNamesNothing() {
        assertTrue(VideoPage.files(null).isEmpty());
        assertTrue(VideoPage.files("").isEmpty());
        assertTrue(VideoPage.files("<html>no video here</html>").isEmpty());
    }

    @Test
    public void aPageWithAnSsrfShapedKeyIsStillJustText() {
        String html = "{\"playable_url\":\"javascript:alert(1)\"}";
        assertTrue(VideoPage.files(html).isEmpty());
        assertFalse(html.isEmpty());
    }
}
