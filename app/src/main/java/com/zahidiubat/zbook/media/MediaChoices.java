package com.zahidiubat.zbook.media;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What the save sheet offers, in the order a person would want it.
 *
 * <p>The complaint that produced this class: "it should give me options to save".
 * A long press used to offer one guess — "Save image" — built from whichever URL
 * happened to be under the finger, usually the thumbnail the page rendered. This
 * turns everything the page can see into a short, labelled, ordered menu: the full
 * size first, then what was rendered, then the original as a fallback, and a video
 * with whichever files the player actually listed.
 *
 * <p>Pure Java and free of Android types so the ordering and the labels — the parts
 * that can be wrong without anything crashing — are unit-tested.
 */
public final class MediaChoices {

    /** One address the page offered, before anything is decided about it. */
    public static final class Raw {
        public final String url;
        public final boolean video;
        /** From the page when it knew (naturalWidth, a srcset width); 0 otherwise. */
        public final int width;
        public final int height;
        /** True for a URL this app generated at full size, not one the page had. */
        public final boolean fullSize;

        public Raw(String url, boolean video, int width, int height, boolean fullSize) {
            this.url = url;
            this.video = video;
            this.width = width;
            this.height = height;
            this.fullSize = fullSize;
        }

        public static Raw of(String url, boolean video) {
            return new Raw(url, video, 0, 0, false);
        }
    }

    /** One line in the sheet. */
    public static final class Choice {
        public final String url;
        public final boolean video;
        public final String label;
        /** Bigger is better; only used for ordering. */
        final long score;

        Choice(String url, boolean video, String label, long score) {
            this.url = url;
            this.video = video;
            this.label = label;
            this.score = score;
        }

        @Override
        public String toString() {
            return label + " " + url;
        }
    }

    /** Five is a menu. Twelve is a research project. */
    static final int MAX_CHOICES = 5;

    private MediaChoices() {
    }

    /**
     * Deduplicates, drops what cannot be saved as one file, orders (videos, then
     * largest), and labels.
     *
     * <p>A manifest ({@code .mpd}, {@code .m3u8}) and a blob are not files: saving
     * one writes a few kilobytes of text into the gallery named {@code .mp4}. They
     * are still worth <em>offering</em> as a copied address, which the caller does
     * from the raw list — this method's job is only the files.
     */
    public static List<Choice> build(List<Raw> raws) {
        Map<String, Raw> unique = new LinkedHashMap<>();
        for (Raw raw : raws) {
            if (raw == null || raw.url == null) continue;
            String url = raw.url.trim();
            if (!savable(url)) continue;
            Raw existing = unique.get(url);
            if (existing == null) {
                unique.put(url, new Raw(url, raw.video, raw.width, raw.height, raw.fullSize));
            } else if (raw.width * raw.height > existing.width * existing.height) {
                // The same file seen twice, once with a size attached: keep the size.
                unique.put(url, new Raw(url, raw.video, raw.width, raw.height, raw.fullSize));
            }
        }

        List<Choice> choices = new ArrayList<>();
        for (Raw raw : unique.values()) {
            choices.add(new Choice(raw.url, raw.video, label(raw), score(raw)));
        }
        // Videos first, then bigger first. A post that has a video also has its
        // poster as an image, and the poster is not what the person held the finger
        // on; comparing a 1280x720 video to a 600x600 poster by pixel count would
        // put the poster on top, which is the bug this line fixes.
        choices.sort((one, other) -> {
            if (one.video != other.video) return one.video ? -1 : 1;
            return Long.compare(other.score, one.score);
        });

        // Two labels that say the same thing are a menu with two identical lines,
        // which reads as a bug. Keep the first (highest scoring) of each label.
        Map<String, Choice> byLabel = new LinkedHashMap<>();
        for (Choice choice : choices) {
            byLabel.putIfAbsent(choice.label, choice);
        }
        List<Choice> result = new ArrayList<>(byLabel.values());
        return result.size() > MAX_CHOICES ? new ArrayList<>(result.subList(0, MAX_CHOICES)) : result;
    }

    /**
     * True when this address can become one file in the gallery.
     *
     * <p>Mirrors {@code savable()} in {@code block.js}: the page decides what to
     * offer, this decides what to promise. A blob or a data URL has no bytes to
     * fetch; a DASH or HLS manifest is a directory of fragments, not a video.
     */
    public static boolean savable(String url) {
        if (url == null) return false;
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.startsWith("blob:") || lower.startsWith("data:")) return false;
        // https only: the downloader refuses anything else, and a menu line that
        // always fails is worse than no line.
        if (!lower.startsWith("https://")) return false;
        if (lower.matches(".*\\.(mpd|m3u8)(\\?|$).*")) return false;
        return !lower.contains("/dash");
    }

    /** "Save photo · 2048 × 2048", "Save video", "Save photo · full size". */
    static String label(Raw raw) {
        String kind = raw.video ? "Save video" : "Save photo";
        int width = raw.width;
        int height = raw.height;
        if (width <= 0 || height <= 0) {
            int[] fromUrl = MediaUrl.size(raw.url);
            width = fromUrl[0];
            height = fromUrl[1];
        }
        if (width > 0 && height > 0 && Math.max(width, height) > 0) {
            // The full-size URL is a request, not a measurement: labelling it with
            // the number that was asked for would be a claim the file may not meet.
            if (raw.fullSize) return kind + " · largest the CDN serves";
            return kind + " · " + width + " × " + height;
        }
        return raw.fullSize ? kind + " · largest the CDN serves" : kind;
    }

    static long score(Raw raw) {
        long pixels = (long) raw.width * raw.height;
        if (pixels <= 0) pixels = MediaUrl.pixels(raw.url);
        // A generated full-size URL cannot be measured before it is fetched, so it
        // sorts above the measured thumbnail it was derived from but below a
        // measured candidate that is already big.
        if (raw.fullSize) return Math.max(pixels, (long) MediaUrl.FULL * MediaUrl.FULL);
        // A video has no size in its URL; put it above an unmeasured image and let
        // the sheet's own order (one video per post) do the rest.
        if (raw.video && pixels <= 0) return 1;
        return pixels;
    }
}
