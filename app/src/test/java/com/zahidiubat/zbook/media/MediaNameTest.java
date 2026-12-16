package com.zahidiubat.zbook.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * The name of a saved file is the only part of a URL that reaches the
 * filesystem, so it is where the awkward cases live: signed query strings,
 * percent-encoded separators, quotes, 200-character names.
 */
public class MediaNameTest {

    @Test
    public void keepsTheUsefulPartOfAFacebookUrl() {
        String name = MediaName.suggest(
                "https://scontent-ams4-1.xx.fbcdn.net/v/t39.30808-6/345678901_123_n.jpg?_nc_cat=1&oh=00_Af",
                "image/jpeg; charset=binary", 0);
        assertEquals("345678901_123_n.jpg", name);
    }

    @Test
    public void addsTheExtensionTheHeaderKnows() {
        assertEquals("photo.png", MediaName.suggest("https://x.example/photo", "image/png", 0));
    }

    @Test
    public void fallsBackToATimestampAndTheHeaderExtension() {
        String name = MediaName.suggest("https://x.example/", "image/webp", 1_766_000_000_000L);
        assertTrue(name.matches("zbook-[0-9]{8}-[0-9]{6}\\.webp"));
    }

    @Test
    public void percentEncodedSeparatorsCannotEscape() {
        String name = MediaName.suggest(
                "https://x.example/a%2F..%2F..%2Fetc%2Fpasswd.jpg", "image/jpeg", 0);
        assertEquals("passwd.jpg", name);
    }

    @Test
    public void quotesAndSpacesAreReplaced() {
        String name = MediaName.suggest(
                "https://x.example/my photo%0A%22quoted%22.jpg", "image/jpeg", 0);
        assertTrue("safe alphabet only: " + name, name.matches("[A-Za-z0-9._-]+"));
        assertFalse(name.contains("--"));
        assertTrue(name.endsWith(".jpg"));
    }

    @Test
    public void aVeryLongNameIsCappedButKeepsItsExtension() {
        StringBuilder url = new StringBuilder("https://x.example/");
        for (int i = 0; i < 200; i++) url.append('a');
        url.append(".png");
        String name = MediaName.suggest(url.toString(), "image/png", 0);
        assertTrue(name.length() <= MediaName.MAX_LENGTH);
        assertTrue(name.endsWith(".png"));
    }

    @Test
    public void leadingDotsCannotMakeItAHiddenFile() {
        String name = MediaName.suggest("https://x.example/...hidden.jpg", "image/jpeg", 0);
        assertFalse(name.startsWith("."));
        assertTrue(name.endsWith(".jpg"));
    }

    @Test
    public void twoSavesOfTheSameFileGetDifferentNames() {
        String first = MediaName.disambiguate("video.mp4", 1_766_000_000_000L);
        String second = MediaName.disambiguate("video.mp4", 1_766_000_060_000L);

        assertNotEquals(first, second);
        assertTrue(first.startsWith("video-"));
        assertTrue(first.endsWith(".mp4"));
        assertTrue(second.length() <= MediaName.MAX_LENGTH);
    }

    @Test
    public void aDownloadWithoutANameStillGetsOne() {
        String name = MediaName.disambiguate(null, 1_766_000_000_000L);
        assertTrue(name.endsWith(".jpg"));
        assertTrue(name.startsWith("zbook-"));

        // No extension to preserve: the stamp is simply appended.
        assertEquals("noext-000000", MediaName.disambiguate("noext", 0L));
    }

    @Test
    public void knowsWhatItSaved() {
        assertEquals("image/png", MediaName.mimeFor("a.png"));
        assertEquals("video/mp4", MediaName.mimeFor("clip.mp4"));
        assertTrue(MediaName.isVideo("clip.mp4"));
        assertFalse(MediaName.isVideo("pic.jpg"));
    }

    @Test
    public void videosKeepTheirExtension() {
        assertEquals("reel.mp4", MediaName.suggest("https://x.example/reel.mp4?token=a", "video/mp4", 0));
        assertEquals("clip.webm", MediaName.suggest("https://x.example/clip", "video/webm", 0));
    }
}
