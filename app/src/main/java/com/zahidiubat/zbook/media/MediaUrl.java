package com.zahidiubat.zbook.media;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Facebook's CDN URLs, and the size they are asking for.
 *
 * <p>The mobile site does not link to a file, it links to a <em>rendering</em> of
 * one: {@code ?stp=dst-jpg_s600x600} is "give me this picture at 600 pixels". The
 * file behind it is usually far larger, and the same URL with a bigger size serves
 * the bigger file. Saving the URL the page rendered is therefore how "download
 * media" quietly produces a thumbnail — the exact complaint this class exists to
 * end.
 *
 * <p>Everything here is a string operation on a URL, which is why it is plain Java
 * with unit tests. It never promises that the CDN will serve the larger size; it
 * asks, and {@link MediaChoices} keeps the original as the fallback.
 */
public final class MediaUrl {

    /** The largest size Facebook's own web client asks for. */
    public static final int FULL = 2048;

    /**
     * A size token: one letter, then two to four digits either side of an "x".
     *
     * <p>Facebook writes them three ways — {@code s600x600} in {@code stp},
     * {@code p1080x1080} for portrait crops, and {@code /s600x600/} as a path
     * segment — and the letter matters: rewriting {@code p} to {@code s} changes a
     * crop into a fit.
     */
    private static final Pattern SIZE_TOKEN =
            Pattern.compile("(?<![0-9a-zA-Z])([spc])(\\d{2,4})x(\\d{2,4})(?![0-9])");

    private MediaUrl() {
    }

    /** True for the hosts this app is willing to rewrite or label. */
    public static boolean isFacebookMedia(String url) {
        if (url == null) return false;
        String lower = url.toLowerCase(Locale.ROOT);
        return lower.contains("fbcdn.net") || lower.contains("fbsbx.com")
                || lower.contains("facebook.com");
    }

    /**
     * The same file asked for at {@link #FULL} pixels, or the URL unchanged when
     * there is no size token to raise (already full size, or not a Facebook CDN).
     */
    public static String fullSize(String url) {
        if (url == null || url.isEmpty() || !isFacebookMedia(url)) return url;
        Matcher matcher = SIZE_TOKEN.matcher(url);
        if (!matcher.find()) return url;
        StringBuffer out = new StringBuffer();
        do {
            int width = parse(matcher.group(2));
            int height = parse(matcher.group(3));
            // Orientation survives: a 16:9 crop stays 16:9 at the largest side the
            // CDN serves, instead of silently turning square.
            int newWidth = width;
            int newHeight = height;
            if (width > 0 && height > 0) {
                if (width >= height) {
                    newWidth = FULL;
                    newHeight = Math.max(1, Math.round(height * (FULL / (float) width)));
                } else {
                    newHeight = FULL;
                    newWidth = Math.max(1, Math.round(width * (FULL / (float) height)));
                }
            }
            // Every match appends, even an unchanged one: skipping the call would
            // drop that stretch of the URL from the result.
            matcher.appendReplacement(out, Matcher.quoteReplacement(
                    matcher.group(1) + newWidth + "x" + newHeight));
        } while (matcher.find());
        matcher.appendTail(out);
        return out.toString();
    }

    /**
     * The size the URL asks for, as {width, height}, or {0, 0} when it does not say.
     *
     * <p>Used for the label in the sheet ("Save photo · 600 × 600") and for putting
     * the biggest candidate first: a person choosing what to save should see which
     * one is the big one.
     */
    public static int[] size(String url) {
        if (url == null) return new int[]{0, 0};
        Matcher matcher = SIZE_TOKEN.matcher(url);
        if (!matcher.find()) return new int[]{0, 0};
        return new int[]{parse(matcher.group(2)), parse(matcher.group(3))};
    }

    /** Pixels in the URL's size token: the sort key when nothing else is known. */
    public static long pixels(String url) {
        int[] size = size(url);
        return (long) size[0] * size[1];
    }

    private static int parse(String digits) {
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException impossible) {
            return 0;
        }
    }
}
