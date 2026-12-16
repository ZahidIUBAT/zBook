package com.zahidiubat.zbook.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

import java.util.List;

/**
 * The one class that answers "which file is the video".
 *
 * <p>Its whole job is to be right about which URLs are a playable file: a false
 * positive saves the wrong video, and a false negative puts the app back to "nothing
 * under the finger". So both directions are tested, plus the ordering that decides
 * which file a person gets when they tap HD.
 */
public class VideoTrafficTest {

    private static final String HD =
            "https://video.ord7-1.fna.fbcdn.net/o1/v/t2/f2/m69/AQ123_hd.mp4?_nc_cat=1&oe=1";
    private static final String SD =
            "https://video.ord7-1.fna.fbcdn.net/o1/v/t2/f2/m69/AQ123_sd.mp4?_nc_cat=1&oe=2";

    @After
    public void clear() {
        VideoTraffic.clear();
    }

    @Test
    public void aVideoFileIsRecognised() {
        assertTrue(VideoTraffic.looksPlayable(HD));
        assertTrue(VideoTraffic.looksPlayable(SD));
        assertTrue(VideoTraffic.looksPlayable("https://scontent.fdac1-1.fna.fbcdn.net/v/t42.1790-2/abc.mp4?_nc_cat=104"));
    }

    @Test
    public void aManifestIsNotAFile() {
        assertFalse(VideoTraffic.looksPlayable("https://video.fbcdn.net/v/t39/index.m3u8"));
        assertFalse(VideoTraffic.looksPlayable("https://video.fbcdn.net/v/t39/index.mpd"));
    }

    @Test
    public void pagesImagesAndJunkAreNotFiles() {
        assertFalse(VideoTraffic.looksPlayable("https://www.facebook.com/watch/?v=123"));
        assertFalse(VideoTraffic.looksPlayable("https://scontent.fdac1-1.fna.fbcdn.net/v/t1.6435/s600x0/p123_n.jpg"));
        assertFalse(VideoTraffic.looksPlayable("blob:https://www.facebook.com/4b8f"));
        assertFalse(VideoTraffic.looksPlayable("http://insecure.example/a.mp4"));
        assertFalse(VideoTraffic.looksPlayable(null));
        assertFalse(VideoTraffic.looksPlayable(""));
    }

    @Test
    public void theNewestFileComesFirstAndDuplicatesCollapse() {
        VideoTraffic.note(SD);
        VideoTraffic.note(HD);
        VideoTraffic.note(SD);

        List<VideoPage.File> files = VideoTraffic.asFiles(60_000L, null);

        assertEquals(2, files.size());
        assertEquals(SD, files.get(0).url);
        assertEquals(HD, files.get(1).url);
    }

    @Test
    public void thePressedVideoWinsWhenItsIdIsInTheUrl() {
        VideoTraffic.note("https://video.fbcdn.net/o1/v/t2/f2/m69/other.mp4?x=1");
        VideoTraffic.note("https://video.fbcdn.net/o1/v/t2/f2/m69/1536262061715355.mp4?x=2");

        List<VideoPage.File> files = VideoTraffic.asFiles(60_000L, "1536262061715355");

        assertTrue(files.get(0).url.contains("1536262061715355"));
    }

    @Test
    public void qualityIsReadFromTheUrlAndNeverGuessedUpwards() {
        assertEquals("HD", VideoTraffic.qualityOf(HD));
        assertEquals("SD", VideoTraffic.qualityOf(SD));
        // An URL that says nothing must not be sold as HD.
        assertEquals("Video", VideoTraffic.qualityOf(
                "https://video.fbcdn.net/o1/v/t2/f2/m69/AQ123.mp4?_nc_cat=1"));
    }

    @Test
    public void aStaleUrlIsNotOffered() {
        VideoTraffic.note(HD);
        // A window that ends before now: everything is older than it.
        assertTrue(VideoTraffic.asFiles(-1L, null).isEmpty());
    }

    @Test
    public void aFileThisAppCannotSaveIsNeverOffered() {
        // A .mp4 on somebody else's host: a real video, and one MediaSaver refuses, so
        // offering it would be a row that fails after the tap.
        String elsewhere = "https://cdn.example.com/clip.mp4";
        assertTrue(VideoTraffic.looksPlayable(elsewhere));

        VideoTraffic.note(elsewhere);
        assertTrue(VideoTraffic.asFiles(60_000L, null).isEmpty());
        assertTrue(VideoTraffic.fromUrls(java.util.Arrays.asList(elsewhere, HD)).size() == 1);
    }

    @Test
    public void evidenceSaysWhatWasSeen() {
        assertTrue(VideoTraffic.evidence().contains("no video request"));
        VideoTraffic.note(HD);
        assertTrue(VideoTraffic.evidence().contains("1 seen"));
    }
}
