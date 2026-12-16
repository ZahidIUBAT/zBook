package com.zahidiubat.zbook.media;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * The video files the page has actually asked for.
 *
 * <p>Every attempt so far tried to work out a video's address from the document — from
 * a {@code <video src>} that is a {@code blob:}, from a {@code data-store} that is
 * empty until the player exists, from a post fetched by Java that Facebook answers with
 * {@code HTTP 400}. All three are guesses about a file the phone has already
 * downloaded. This is not a guess: a video that plays has been fetched, and the fetch
 * names the file.
 *
 * <p>{@link com.zahidiubat.zbook.web.ZWebViewClient} sees every request the WebView
 * makes, so it notes the ones that are video and this keeps the last few. That is the
 * difference between "the page might name a file" and "this is the file the page just
 * played".
 *
 * <p>The buffer is deliberately small and old entries expire: a URL that was good ten
 * minutes and forty posts ago belongs to somebody else's video, and offering it would
 * save the wrong thing — which is worse than offering nothing.
 */
public final class VideoTraffic {

    /** Enough for the video on screen plus a reel or two of scroll history. */
    private static final int MAX = 8;

    /** Older than this is somebody else's video. */
    private static final long KEEP_MS = 10 * 60 * 1000L;

    private static final Deque<Entry> SEEN = new ArrayDeque<>();

    private static final class Entry {
        final String url;
        final long at;

        Entry(String url, long at) {
            this.url = url;
            this.at = at;
        }
    }

    private VideoTraffic() {
    }

    /**
     * True when a URL is a playable video file rather than a page, an image or a
     * manifest.
     *
     * <p>Manifests are excluded on purpose: saving a {@code .m3u8} writes a few
     * kilobytes of text into the gallery and calls it a video.
     */
    public static boolean looksPlayable(String url) {
        if (url == null) return false;
        String lower = url.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("https://")) return false;
        if (lower.contains(".m3u8") || lower.endsWith(".mpd")) return false;
        if (lower.contains(".mp4") || lower.contains(".m4v") || lower.contains(".webm")) return true;
        // Facebook's own video CDN shapes, which carry no extension in the path.
        if (lower.contains("/v/t42.") || lower.contains("/o1/v/")) {
            return lower.contains("fbcdn.net");
        }
        return false;
    }

    /** Records a request the page made, if it is a video this app may save. Cheap. */
    public static void note(String url) {
        if (!looksPlayable(url)) return;
        // A file this app is not allowed to download is not a file: offering it would
        // be a row that fails with a policy message instead of saving anything.
        if (!MediaSaver.isAllowedMediaUrl(url)) return;
        synchronized (SEEN) {
            SEEN.removeIf(entry -> entry.url.equals(url));
            SEEN.addFirst(new Entry(url, System.currentTimeMillis()));
            while (SEEN.size() > MAX) SEEN.removeLast();
        }
    }

    /**
     * The files worth offering, best first: newest, and first anything that names the
     * video the press was about.
     */
    public static List<VideoPage.File> asFiles(long withinMs, String preferId) {
        List<VideoPage.File> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        List<String> urls = new ArrayList<>();
        synchronized (SEEN) {
            for (Entry entry : SEEN) {
                if (now - entry.at > Math.min(withinMs, KEEP_MS)) continue;
                urls.add(entry.url);
            }
        }
        if (preferId != null && !preferId.isEmpty()) {
            List<String> matching = new ArrayList<>();
            List<String> rest = new ArrayList<>();
            for (String url : urls) {
                (url.contains(preferId) ? matching : rest).add(url);
            }
            matching.addAll(rest);
            urls = matching;
        }
        for (String url : urls) {
            out.add(new VideoPage.File(url, qualityOf(url)));
        }
        return out;
    }

    /**
     * The files among a list of URLs the page handed over, best first.
     *
     * <p>The page can list what it fetched ({@code performance.getEntriesByType
     * ("resource")}), which is the same evidence this class collects from Java and
     * needs no interception. Both are filtered here, and the order is HD, then
     * anything, then SD: an HD file offered second is an HD file nobody picks.
     */
    public static List<VideoPage.File> fromUrls(List<String> urls) {
        List<VideoPage.File> out = new ArrayList<>();
        if (urls == null) return out;
        java.util.LinkedHashSet<String> seen = new java.util.LinkedHashSet<>();
        for (String url : urls) {
            if (!looksPlayable(url)) continue;
            if (!MediaSaver.isAllowedMediaUrl(url)) continue;
            if (!seen.add(url)) continue;
            out.add(new VideoPage.File(url, qualityOf(url)));
        }
        out.sort((a, b) -> rank(a.quality) - rank(b.quality));
        return out;
    }

    private static int rank(String quality) {
        if ("HD".equals(quality)) return 0;
        if ("Video".equals(quality)) return 1;
        return 2;
    }

    /** "HD", "SD" or "Video", from whatever the URL says about itself. */
    public static String qualityOf(String url) {
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.contains("_hd") || lower.contains("hd.mp4") || lower.contains("quality=hd")
                || lower.contains("_1080") || lower.contains("_720")) {
            return "HD";
        }
        if (lower.contains("_sd") || lower.contains("sd.mp4") || lower.contains("quality=sd")
                || lower.contains("_480") || lower.contains("_360")) {
            return "SD";
        }
        return "Video";
    }

    /** How many recent URLs are held, and whether any of them is fresh. Diagnostics. */
    public static String evidence() {
        synchronized (SEEN) {
            if (SEEN.isEmpty()) return "no video request seen yet";
            Entry newest = SEEN.peekFirst();
            long seconds = Math.max(0, (System.currentTimeMillis() - newest.at) / 1000L);
            return SEEN.size() + " seen, newest " + (seconds < 90 ? seconds + " s" : (seconds / 60) + " min")
                    + " ago";
        }
    }

    /** For the tests, and for Settings' "clear" if it ever needs one. */
    public static void clear() {
        synchronized (SEEN) {
            SEEN.clear();
        }
    }
}
