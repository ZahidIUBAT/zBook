package com.zahidiubat.zbook.media;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The video files a Facebook page carries, found in the page rather than in the DOM.
 *
 * <p>The mobile site plays video through Media Source Extensions. The element's
 * {@code src} is a {@code blob:} that means nothing outside the page, and the files
 * themselves are only ever mentioned inside the page: {@code "playable_url"},
 * {@code "playable_url_quality_hd"}, {@code "browser_native_hd_url"},
 * {@code "hd_src"} — or as a {@code video_redirect/?src=…} link. That is why a long
 * press on an ordinary video said "nothing under the finger to save": there was
 * nothing under the finger, and the file was in the document all along.
 *
 * <p>Plain Java over a string, so the ordering and the labels are unit-tested. The
 * fetch itself lives in {@link Page}.
 */
public final class VideoPage {

    /** One file the page named, best first. */
    public static final class File {
        public final String url;
        /** "HD", "SD" or "Video": what the page called it. */
        public final String quality;

        File(String url, String quality) {
            this.url = url;
            this.quality = quality;
        }

        @Override
        public String toString() {
            return quality + " " + url;
        }
    }

    /**
     * The keys Facebook has used for the file, best quality first.
     *
     * <p>Order is the whole point: an HD URL that is offered second is an HD URL
     * nobody chooses. The keys are matched inside the JSON blob, whatever the
     * surrounding object is called.
     */
    private static final String[][] KEYS = {
            {"playable_url_quality_hd", "HD"},
            {"browser_native_hd_url", "HD"},
            {"hd_src", "HD"},
            {"playable_url", "Video"},
            {"browser_native_sd_url", "SD"},
            {"sd_src", "SD"},
    };

    private static final Pattern ANY_KEY = Pattern.compile(
            "\"([a-z_]*?(?:hd|sd|playable|browser)[a-z_]*)\"\\s*:\\s*\"(https:[^\"]+)\"");

    private static final Pattern REDIRECT = Pattern.compile(
            "video_(?:redirect|download)[^\"']*?[?&]src=([^&\"']+)");

    private VideoPage() {
    }

    /**
     * Every file the page names, deduplicated, HD first, https only.
     *
     * <p>Escaped slashes are the normal case ({@code https:\/\/…}) — Facebook writes
     * its JSON inside JSON — so the whole document is unescaped first and then read.
     */
    public static List<File> files(String html) {
        List<File> out = new ArrayList<>();
        if (html == null || html.isEmpty()) return out;
        String text = html.replace("\\/", "/");

        Map<String, File> byUrl = new LinkedHashMap<>();
        Map<String, String> qualityOf = new LinkedHashMap<>();
        for (String[] key : KEYS) {
            Matcher matcher = Pattern.compile(
                    "\"" + Pattern.quote(key[0]) + "\"\\s*:\\s*\"(https:[^\"]+)\"").matcher(text);
            while (matcher.find()) {
                String url = clean(matcher.group(1));
                if (url == null) continue;
                if (!qualityOf.containsKey(url)) qualityOf.put(url, key[1]);
            }
        }
        // Anything else that looks like a video key: last resort, still a file.
        Matcher any = ANY_KEY.matcher(text);
        while (any.find()) {
            String url = clean(any.group(2));
            if (url == null) continue;
            if (!qualityOf.containsKey(url)) {
                String key = any.group(1).toLowerCase(Locale.ROOT);
                qualityOf.put(url, key.contains("hd") ? "HD" : key.contains("sd") ? "SD" : "Video");
            }
        }
        // Facebook's own download link, with the address in a parameter.
        Matcher redirect = REDIRECT.matcher(text);
        while (redirect.find()) {
            String url = clean(decode(redirect.group(1)));
            if (url != null && !qualityOf.containsKey(url)) qualityOf.put(url, "Video");
        }

        for (Map.Entry<String, String> entry : qualityOf.entrySet()) {
            byUrl.put(entry.getKey(), new File(entry.getKey(), entry.getValue()));
        }
        List<File> list = new ArrayList<>(byUrl.values());
        list.sort((one, other) -> rank(one.quality) - rank(other.quality));
        return list;
    }

    /** HD before Video before SD, and nothing after that. */
    private static int rank(String quality) {
        if ("HD".equals(quality)) return 0;
        return "SD".equals(quality) ? 2 : 1;
    }

    /** One usable URL, or null: https only, and it has to look like a video file. */
    private static String clean(String raw) {
        if (raw == null) return null;
        String url = raw.trim();
        if (!url.startsWith("https://")) return null;
        String lower = url.toLowerCase(Locale.ROOT);
        // A manifest is a directory of fragments, not a file. MediaSaver would
        // write a few kilobytes of text into the gallery and call it a video.
        if (lower.contains(".mpd") || lower.contains(".m3u8")) return null;
        return url;
    }

    /**
     * Percent-decoding without the {@code +} rule.
     *
     * <p>{@code URLDecoder} turns {@code +} into a space, which is right for a form
     * and wrong for a URL: video addresses are full of them, and a space in a query
     * string is a different request.
     */
    static String decode(String raw) {
        if (raw == null || raw.indexOf('%') < 0) return raw;
        StringBuilder out = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '%' && i + 2 < raw.length()) {
                try {
                    out.append((char) Integer.parseInt(raw.substring(i + 1, i + 3), 16));
                    i += 2;
                    continue;
                } catch (NumberFormatException notHex) {
                    // A stray percent sign is part of the address, not an escape.
                }
            }
            out.append(c);
        }
        return out.toString();
    }
}
