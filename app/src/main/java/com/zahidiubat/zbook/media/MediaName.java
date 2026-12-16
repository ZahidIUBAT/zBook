package com.zahidiubat.zbook.media;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * What to call a saved file. Pure Java, so the awkward cases are tested on a JVM
 * rather than on a phone.
 *
 * <p>Facebook's media URLs look like
 * {@code https://scontent-ams4-1.xx.fbcdn.net/v/t39.30808-6/345678901_123_n.jpg?_nc_cat=1&ccb=1-7&oh=00_Af…}
 * — the interesting part is the last path segment, everything after the question
 * mark is signed noise that changes on every request. A name derived from the
 * whole URL would be unreadable and could not be reused.
 *
 * <p>The name is also the only place a URL can escape into the filesystem, so it
 * is decoded first, stripped to a safe alphabet second, and length-capped third.
 * Nothing from the network reaches {@code MediaStore} as a path.
 */
public final class MediaName {

    /** Long enough to stay informative, short enough for any filesystem. */
    static final int MAX_LENGTH = 64;

    private static final String FALLBACK_PREFIX = "zbook-";

    private MediaName() {
    }

    /**
     * @param url         the media URL, query string and all
     * @param contentType the {@code Content-Type} header, may be null or junk
     * @param nowMillis   clock, passed in so the fallback name is testable
     */
    public static String suggest(String url, String contentType, long nowMillis) {
        String path = pathOf(url);
        String base = sanitise(baseName(path));
        String extension = extension(path, contentType);

        if (base.isEmpty()) base = FALLBACK_PREFIX + timestamp(nowMillis);
        if (!base.toLowerCase(Locale.ROOT).endsWith("." + extension)) {
            base = base + "." + extension;
        }
        if (base.length() > MAX_LENGTH) {
            // Keep the extension: a saved file whose type is unguessable is worse
            // than a shorter name.
            String suffix = "." + extension;
            base = base.substring(0, MAX_LENGTH - suffix.length()) + suffix;
        }
        return base;
    }

    /** The URL's path with the query and fragment removed, percent-decoding applied. */
    static String pathOf(String url) {
        if (url == null) return "";
        String clean = url;
        int hash = clean.indexOf('#');
        if (hash >= 0) clean = clean.substring(0, hash);
        int question = clean.indexOf('?');
        if (question >= 0) clean = clean.substring(0, question);
        int scheme = clean.indexOf("://");
        if (scheme >= 0) {
            int slash = clean.indexOf('/', scheme + 3);
            clean = slash >= 0 ? clean.substring(slash) : "/";
        }
        try {
            // Decode before taking the last segment, so "%2f..%2fetc" cannot smuggle
            // a directory separator past the sanitiser below.
            clean = URLDecoder.decode(clean, "UTF-8");
        } catch (UnsupportedEncodingException | IllegalArgumentException ignored) {
            // Keep the raw form; the sanitiser makes it safe either way.
        }
        return clean;
    }

    static String baseName(String path) {
        if (path == null) return "";
        int slash = path.lastIndexOf('/');
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    /** Only {@code [A-Za-z0-9._-]} survives; everything else becomes one dash. */
    static String sanitise(String raw) {
        if (raw == null) return "";
        String value = raw.trim();
        StringBuilder out = new StringBuilder(value.length());
        boolean lastDash = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean safe = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '.' || c == '_' || c == '-';
            if (safe) {
                out.append(c);
                lastDash = c == '-';
            } else if (!lastDash) {
                out.append('-');
                lastDash = true;
            }
        }
        String cleaned = out.toString();
        // No leading dots: a name starting with "." is a hidden file on every OS,
        // and ".." is a path, not a name.
        while (cleaned.startsWith(".") || cleaned.startsWith("-")) {
            cleaned = cleaned.substring(1);
        }
        while (cleaned.endsWith("-") || cleaned.endsWith("_")) {
            cleaned = cleaned.substring(0, cleaned.length() - 1);
        }
        return cleaned;
    }

    /** The name already carries an image or video extension, or a header says what it is. */
    static String extension(String path, String contentType) {
        String lower = path == null ? "" : path.toLowerCase(Locale.ROOT);
        for (String known : new String[]{"jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp",
                "mp4", "webm", "mov"}) {
            if (lower.endsWith("." + known)) return known;
        }
        return extensionForType(contentType);
    }

    static String extensionForType(String contentType) {
        if (contentType == null) return "jpg";
        String type = contentType.toLowerCase(Locale.ROOT);
        if (type.contains("png")) return "png";
        if (type.contains("webp")) return "webp";
        if (type.contains("gif")) return "gif";
        if (type.contains("heic")) return "heic";
        if (type.contains("bmp")) return "bmp";
        if (type.contains("mp4")) return "mp4";
        if (type.contains("webm")) return "webm";
        if (type.contains("quicktime") || type.contains("mov")) return "mov";
        return "jpg";
    }

    /** An {@code image/png} for a saved file, from the extension we settled on. */
    public static String mimeFor(String name) {
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".heic") || lower.endsWith(".heif")) return "image/heic";
        if (lower.endsWith(".bmp")) return "image/bmp";
        if (lower.endsWith(".mp4")) return "video/mp4";
        if (lower.endsWith(".webm")) return "video/webm";
        if (lower.endsWith(".mov")) return "video/quicktime";
        return "image/jpeg";
    }

    public static boolean isVideo(String name) {
        return mimeFor(name).startsWith("video/");
    }

    /**
     * A name that will not collide with the file already in Downloads.
     *
     * <p>{@code DownloadManager} fails the whole download when the destination
     * exists, so a second save of the same video used to do nothing and say
     * nothing. The time of day is enough to separate them without a counter that
     * would have to be stored.
     */
    public static String disambiguate(String fileName, long nowMillis) {
        String stamp = shortStamp(nowMillis);
        if (fileName == null || fileName.isEmpty()) {
            return FALLBACK_PREFIX + timestamp(nowMillis) + ".jpg";
        }
        int dot = fileName.lastIndexOf('.');
        String base = dot > 0 ? fileName.substring(0, dot) : fileName;
        String extension = dot > 0 ? fileName.substring(dot) : "";
        String name = base + "-" + stamp + extension;
        if (name.length() <= MAX_LENGTH) return name;
        return name.substring(0, MAX_LENGTH - extension.length()) + extension;
    }

    private static String shortStamp(long nowMillis) {
        SimpleDateFormat format = new SimpleDateFormat("HHmmss", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date(nowMillis));
    }

    private static String timestamp(long nowMillis) {
        SimpleDateFormat format = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date(nowMillis));
    }
}
