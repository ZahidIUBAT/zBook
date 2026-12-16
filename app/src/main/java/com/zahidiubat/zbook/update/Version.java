package com.zahidiubat.zbook.update;

/**
 * Version strings, compared the way a person reads them.
 *
 * <p>Plain Java on purpose: the rule that decides whether a download is newer than
 * what is installed is the one part of the updater that must not be discovered to be
 * wrong while a half-downloaded APK sits in the cache. It has unit tests.
 *
 * <p>The tags in this repository are {@code v0.18.0}, the manifest says
 * {@code 0.18.0}, and both have to compare equal. A trailing {@code -debug} is a
 * debug build, which sorts before the same number released.
 */
public final class Version {

    private Version() {
    }

    /** Negative if {@code left} is older, zero if they are the same release. */
    public static int compare(String left, String right) {
        String[] a = parts(left);
        String[] b = parts(right);
        int count = Math.max(a.length, b.length);
        for (int i = 0; i < count; i++) {
            int one = i < a.length ? number(a[i]) : 0;
            int other = i < b.length ? number(b[i]) : 0;
            if (one != other) return one < other ? -1 : 1;
        }
        boolean preReleaseLeft = preRelease(left);
        boolean preReleaseRight = preRelease(right);
        if (preReleaseLeft != preReleaseRight) return preReleaseLeft ? -1 : 1;
        return 0;
    }

    /**
     * The release tag in a GitHub address: {@code /releases/tag/v0.21.0} → "v0.21.0".
     *
     * <p>This is how the updater avoids the rate-limited API: {@code /releases/latest}
     * answers with a redirect whose {@code Location} names the newest tag. Only a
     * version-shaped tag is accepted, because the APK's download URL is built from
     * it — a tag called "nightly" would build a URL that 404s, and the menu is not
     * allowed to name a file that does not exist.
     */
    public static String tagFromLocation(String location) {
        if (location == null) return null;
        int at = location.indexOf("/releases/tag/");
        if (at < 0) return null;
        String tag = location.substring(at + "/releases/tag/".length());
        for (int i = 0; i < tag.length(); i++) {
            char c = tag.charAt(i);
            if (c == '?' || c == '#' || c == '/') {
                tag = tag.substring(0, i);
                break;
            }
        }
        if (tag.isEmpty()) return null;
        return tag.matches("[vV]?[0-9]+(\\.[0-9]+)*") ? tag : null;
    }

    /** "v0.21.0" → "0.21.0". */
    public static String withoutPrefix(String tag) {
        if (tag == null) return null;
        if (tag.startsWith("v") || tag.startsWith("V")) return tag.substring(1);
        return tag;
    }

    /** True when {@code offered} is something worth installing over {@code installed}. */
    public static boolean isNewer(String offered, String installed) {
        return compare(offered, installed) > 0;
    }

    /**
     * "v0.19.0" → {"0", "19", "0"}. Anything before the first digit is a prefix
     * ("v", "release-"), anything after a hyphen or a plus is a suffix, and both are
     * dropped: they belong to {@link #preRelease}, not to the numbers.
     */
    static String[] parts(String version) {
        if (version == null) return new String[0];
        String value = version.trim();
        int start = 0;
        while (start < value.length() && !Character.isDigit(value.charAt(start))) start++;
        int end = value.length();
        for (int i = start; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '-' || c == '+') {
                end = i;
                break;
            }
        }
        if (end <= start) return new String[0];
        return value.substring(start, end).split("\\.");
    }

    /** The numeric head of a part: "3" → 3, "3beta" → 3, "" → 0, null → 0. */
    static int number(String part) {
        if (part == null || part.isEmpty()) return 0;
        int value = 0;
        int digits = 0;
        for (int i = 0; i < part.length(); i++) {
            char c = part.charAt(i);
            if (c < '0' || c > '9') break;
            // Ten digits of a version component is already nonsense; stop before an
            // int overflows into a negative number and reverses the comparison.
            if (digits++ >= 9) break;
            value = value * 10 + (c - '0');
        }
        return value;
    }

    /** True for "0.19.0-beta", "1.0-rc1", "0.19.0-debug": a build before the release. */
    static boolean preRelease(String version) {
        if (version == null) return false;
        String value = version.trim();
        int hyphen = value.indexOf('-');
        int plus = value.indexOf('+');
        if (hyphen < 0 && plus < 0) return false;
        int cut = hyphen < 0 ? plus : (plus < 0 ? hyphen : Math.min(hyphen, plus));
        String suffix = value.substring(cut + 1).trim();
        if (suffix.isEmpty()) return false;
        // A numeric suffix is build metadata ("1.0.0-2"), not a pre-release.
        return !suffix.chars().allMatch(Character::isDigit);
    }
}
