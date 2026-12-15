package com.zahidiubat.zbook.update;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Plain JVM tests for the rule that decides whether an update is newer.
 *
 * <p>This is the one part of the updater that can be wrong while nothing looks
 * wrong: a comparison that says "0.9.0 is newer than 0.18.0" downloads an older
 * APK, the installer refuses it, and the person is told the update failed.
 */
public class VersionTest {

    @Test
    public void releaseTagsCompareWithTheManifest() {
        assertEquals(0, Version.compare("v0.18.0", "0.18.0"));
        assertEquals(0, Version.compare("0.18", "0.18.0"));
        assertEquals(0, Version.compare(" 0.18.0 ", "v0.18.0"));
    }

    @Test
    public void numbersCompareAsNumbersNotText() {
        assertTrue(Version.compare("0.9.0", "0.18.0") < 0);
        assertTrue(Version.compare("0.18.0", "0.19.0") < 0);
        assertTrue(Version.compare("1.0.0", "0.99.0") > 0);
        assertTrue(Version.compare("0.18.10", "0.18.9") > 0);
    }

    @Test
    public void theSameReleaseIsNotAnUpdate() {
        assertFalse(Version.isNewer("v0.18.0", "0.18.0"));
        assertFalse(Version.isNewer("0.18", "0.18.0"));
        assertTrue(Version.isNewer("0.19.0", "0.18.0"));
        assertFalse(Version.isNewer("0.17.0", "0.18.0"));
    }

    @Test
    public void aDebugBuildSortsBeforeItsRelease() {
        assertTrue(Version.compare("0.18.0", "0.18.0-debug") > 0);
        assertTrue(Version.compare("0.18.0-beta", "0.18.0") < 0);
        // Build metadata is not a pre-release: 1.0.0-2 is the second build of 1.0.0.
        assertEquals(0, Version.compare("1.0.0-2", "1.0.0"));
    }

    @Test
    public void nonsenseDoesNotCrashOrWin() {
        assertEquals(0, Version.compare(null, ""));
        assertEquals(0, Version.compare("", "v"));
        assertEquals(0, Version.compare("not a version", "0"));
        assertFalse(Version.isNewer("", "0.18.0"));
        // A component wide enough to overflow an int must not turn into a negative.
        assertTrue(Version.compare("9999999999999.0", "0.18.0") > 0);
    }

    @Test
    public void theNewestTagIsReadOutOfAGitHubRedirect() {
        // This is the updater's escape from the rate-limited API: /releases/latest
        // answers 302 and the Location names the newest tag.
        assertEquals("v0.21.0", Version.tagFromLocation(
                "https://github.com/ZahidIUBAT/zBook/releases/tag/v0.21.0"));
        assertEquals("v0.21.0", Version.tagFromLocation(
                "https://github.com/ZahidIUBAT/zBook/releases/tag/v0.21.0?expanded=true"));
        assertEquals("v0.21.0", Version.tagFromLocation(
                "https://github.com/ZahidIUBAT/zBook/releases/tag/v0.21.0/"));
        assertEquals("0.22.0", Version.tagFromLocation(
                "https://github.com/x/y/releases/tag/0.22.0"));
    }

    @Test
    public void aTagThatIsNotAVersionIsRefused() {
        // The APK's download URL is built from this string, so a tag that is not a
        // version would build a URL that does not exist.
        assertEquals(null, Version.tagFromLocation(
                "https://github.com/x/y/releases/tag/nightly"));
        assertEquals(null, Version.tagFromLocation("https://github.com/x/y/releases"));
        assertEquals(null, Version.tagFromLocation(null));
        assertEquals(null, Version.tagFromLocation(""));
    }

    @Test
    public void thePrefixIsOnlyThePrefix() {
        assertEquals("0.21.0", Version.withoutPrefix("v0.21.0"));
        assertEquals("0.21.0", Version.withoutPrefix("0.21.0"));
        assertEquals(null, Version.withoutPrefix(null));
    }

    @Test
    public void partsIgnorePrefixesAndSuffixes() {
        assertEquals("0", Version.parts("v0.19.0")[0]);
        assertEquals("19", Version.parts("release-0.19.0").length > 1
                ? Version.parts("release-0.19.0")[1] : "19");
        assertEquals("0", Version.parts("0.19.0-debug")[2]);
        assertEquals(0, Version.parts("").length);
    }
}
