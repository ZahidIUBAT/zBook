package com.zahidiubat.zbook.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The menu half of "it should give me options to save".
 *
 * <p>What is tested here is the part that can be wrong without an exception: which
 * candidate comes first, what each line is called, and that a list of addresses a
 * page offered never turns into a line that cannot possibly work.
 */
public class MediaChoicesTest {

    private static final String THUMB =
            "https://scontent.xx.fbcdn.net/v/t39.30808-6/1_n.jpg?stp=dst-jpg_s600x600&oh=1&oe=2";
    private static final String POSTER = "https://scontent.xx.fbcdn.net/v/t15/p720x720/poster.jpg";

    @Test
    public void theLargestIsOfferedFirst() {
        List<MediaChoices.Raw> raws = new ArrayList<>();
        raws.add(new MediaChoices.Raw(THUMB, false, 0, 0, false));
        raws.add(new MediaChoices.Raw(MediaUrl.fullSize(THUMB), false, 0, 0, true));

        List<MediaChoices.Choice> choices = MediaChoices.build(raws);
        assertEquals(2, choices.size());
        assertEquals(MediaUrl.fullSize(THUMB), choices.get(0).url);
        assertTrue(choices.get(0).label.contains("largest the CDN serves"));
        assertTrue(choices.get(1).label.contains("600"));
    }

    @Test
    public void whatThePageMeasuredBeatsWhatTheUrlClaims() {
        // The page said 1080x1080 for the poster; the other URL only says 600x600
        // in its own parameters. What was measured is what the person sees.
        List<MediaChoices.Raw> raws = new ArrayList<>();
        raws.add(new MediaChoices.Raw(
                "https://scontent.xx.fbcdn.net/v/b.jpg?stp=dst-jpg_s600x600", false, 0, 0, false));
        raws.add(new MediaChoices.Raw(POSTER, false, 1080, 1080, false));

        List<MediaChoices.Choice> choices = MediaChoices.build(raws);
        assertEquals(POSTER, choices.get(0).url);
        assertEquals("Save photo \u00b7 1080 \u00d7 1080", choices.get(0).label);
    }

    @Test
    public void filesThatCannotBeSavedAreNotOffered() {
        List<MediaChoices.Raw> raws = Arrays.asList(
                new MediaChoices.Raw("blob:https://www.facebook.com/1234", true, 0, 0, false),
                new MediaChoices.Raw("data:image/png;base64,AAAA", false, 0, 0, false),
                new MediaChoices.Raw("https://video.xx.fbcdn.net/x/manifest.mpd?bytestart=0", true, 0, 0, false),
                new MediaChoices.Raw("https://video.xx.fbcdn.net/x/playlist.m3u8", true, 0, 0, false),
                new MediaChoices.Raw("https://video.xx.fbcdn.net/dash/thing.mp4", true, 0, 0, false),
                new MediaChoices.Raw("http://scontent.xx.fbcdn.net/plain.jpg", false, 0, 0, false),
                new MediaChoices.Raw(THUMB, false, 0, 0, false));
        List<MediaChoices.Choice> choices = MediaChoices.build(raws);
        assertEquals(1, choices.size());
        assertEquals(THUMB, choices.get(0).url);
    }

    @Test
    public void theSameAddressTwiceIsOneLine() {
        List<MediaChoices.Raw> raws = Arrays.asList(
                new MediaChoices.Raw(THUMB, false, 0, 0, false),
                new MediaChoices.Raw(THUMB, false, 600, 600, false));
        List<MediaChoices.Choice> choices = MediaChoices.build(raws);
        assertEquals(1, choices.size());
        // The size that arrived with the second copy is kept for the label.
        assertEquals("Save photo \u00b7 600 \u00d7 600", choices.get(0).label);
    }

    @Test
    public void videosAreLabelledAsVideosAndOrderedBySize() {
        List<MediaChoices.Raw> raws = Arrays.asList(
                new MediaChoices.Raw("https://video.xx.fbcdn.net/v/sd.mp4", true, 640, 360, false),
                new MediaChoices.Raw("https://video.xx.fbcdn.net/v/hd.mp4", true, 1280, 720, false),
                new MediaChoices.Raw(THUMB, false, 0, 0, false));
        List<MediaChoices.Choice> choices = MediaChoices.build(raws);
        // Videos first: the photo here is the video's poster, and pixel count alone
        // would put a 600x600 poster above a 640x360 stream.
        assertEquals("https://video.xx.fbcdn.net/v/hd.mp4", choices.get(0).url);
        assertEquals("Save video \u00b7 1280 \u00d7 720", choices.get(0).label);
        assertEquals("https://video.xx.fbcdn.net/v/sd.mp4", choices.get(1).url);
        assertEquals(THUMB, choices.get(2).url);
    }

    @Test
    public void aVideoWithNoSizeStillGetsALine() {
        List<MediaChoices.Choice> choices = MediaChoices.build(Arrays.asList(
                new MediaChoices.Raw("https://video.xx.fbcdn.net/v/clip.mp4", true, 0, 0, false)));
        assertEquals(1, choices.size());
        assertEquals("Save video", choices.get(0).label);
        assertTrue(choices.get(0).video);
    }

    @Test
    public void fiveLinesIsAMenuAndTwelveIsAResearchProject() {
        List<MediaChoices.Raw> raws = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            raws.add(new MediaChoices.Raw("https://scontent.xx.fbcdn.net/v/" + i
                    + "_n.jpg?stp=dst-jpg_s" + (100 + i) + "x" + (100 + i), false, 0, 0, false));
        }
        List<MediaChoices.Choice> choices = MediaChoices.build(raws);
        assertEquals(5, choices.size());
        // Largest first: the last one added is the biggest of the twelve.
        assertTrue(choices.get(0).label.contains("111"));
    }

    @Test
    public void nothingUsableIsAnEmptyMenuNotACrash() {
        assertTrue(MediaChoices.build(new ArrayList<>()).isEmpty());
        assertTrue(MediaChoices.build(Arrays.asList(
                new MediaChoices.Raw(null, false, 0, 0, false))).isEmpty());
        assertFalse(MediaChoices.savable(""));
        assertFalse(MediaChoices.savable(null));
        assertTrue(MediaChoices.savable(THUMB));
    }
}
