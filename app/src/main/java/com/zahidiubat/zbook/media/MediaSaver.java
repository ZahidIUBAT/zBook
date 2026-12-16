package com.zahidiubat.zbook.media;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;
import android.webkit.CookieManager;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/**
 * Saves an image the user is looking at into their gallery.
 *
 * <p>Why a request instead of reading the bitmap back out of the WebView:
 * Facebook serves images scaled to the screen, so the copy inside the WebView is
 * a thumbnail. Asking the CDN for the original URL gives the file the user
 * actually wants.
 *
 * <p>Three constraints, all of them deliberate:
 *
 * <ul>
 *   <li><b>Scoped storage only.</b> The file is inserted through
 *       {@link MediaStore} into {@code Pictures/zBook}; no storage permission is
 *       needed on Android 10+ and the app still touches no path it was not given.</li>
 *   <li><b>The cookie goes to Facebook only.</b> Images live on
 *       {@code *.fbcdn.net}, which needs no login; a redirect that leaves
 *       {@code facebook.com} is followed without the cookie, not with it.</li>
 *   <li><b>A hard size cap.</b> 64 MB, enforced both from the declared length and
 *       while copying, so a hostile or wrong URL cannot fill the phone.</li>
 * </ul>
 */
public final class MediaSaver {

    private static final String TAG = "zBook/Save";
    /**
     * 64 MB for a picture, 512 MB for a video.
     *
     * <p>One cap for both is what made "video downloading" look broken: a minute of
     * 1080p is comfortably past 64 MB, so the save the user asked for failed with
     * "That file is larger than 64 MB" on a perfectly ordinary video. The cap still
     * exists — a hostile or wrong URL must not fill the phone — it just knows what it
     * is downloading.
     */
    private static final long MAX_IMAGE_BYTES = 64L * 1024 * 1024;
    private static final long MAX_VIDEO_BYTES = 512L * 1024 * 1024;
    private static final int MAX_REDIRECTS = 4;

    /** Two saves at a time: a tap is a person, and three taps are still a person. */
    private static final java.util.concurrent.ExecutorService SAVES =
            java.util.concurrent.Executors.newFixedThreadPool(2);
    private static final String FACEBOOK_HOME = "https://www.facebook.com/";

    /** Reported on the caller's thread, which is <b>not</b> the UI thread. */
    public interface Listener {
        void done(boolean saved, String message);
    }

    private MediaSaver() {
    }

    public static void save(Context context, String url, String userAgent, Listener listener) {
        save(context, url, null, userAgent, listener);
    }

    /**
     * Saves the first URL that works.
     *
     * <p>Two addresses for one picture: the copy Facebook rendered, and the same
     * file asked for at full size. The CDN usually honours the second, and when it
     * does not — a signed URL that only accepts its own parameters, a 404 for a
     * size it will not produce — the first still saves a picture rather than an
     * error. A save that silently degrades is better than one that quietly
     * returns a thumbnail.
     */
    public static void save(Context context, String url, String fallback, String userAgent,
                            Listener listener) {
        save(context, candidates(url, fallback), userAgent, listener);
    }

    /**
     * Saves the first address in the list that works, in the order given.
     *
     * <p>The list is what the sheet showed, best first: the same file asked for at
     * full size, then whatever the page had rendered, then the next candidate the
     * page offered. Falling through is deliberate — a CDN that will not produce the
     * bigger size answers 404, and a save that quietly degrades to the rendered copy
     * is better than an error dialog about a picture the person can see on screen.
     */
    public static void save(Context context, String[] candidates, String userAgent,
                            Listener listener) {
        final Context app = context.getApplicationContext();
        final String agent = userAgent == null ? "Mozilla/5.0" : userAgent;
        SAVES.execute(() -> {
            String message = "There was nothing to save.";
            for (String candidate : candidates) {
                try {
                    Saved result = download(app, candidate, agent);
                    if (listener != null) {
                        listener.done(true, "Saved to " + result.folder + " as " + result.name
                                + " (" + result.dimensions + (result.bytes / 1024) + " KB)");
                    }
                    return;
                } catch (IOException error) {
                    message = error.getMessage() == null ? "The download failed." : error.getMessage();
                    Log.w(TAG, "save fell through: " + candidate, error);
                } catch (RuntimeException error) {
                    Log.w(TAG, "could not save " + candidate, error);
                    message = "The gallery would not take the file.";
                }
            }
            if (listener != null) listener.done(false, message);
        });
    }

    private static String[] candidates(String url, String fallback) {
        if (fallback == null || fallback.isEmpty() || fallback.equals(url)) {
            return new String[]{url};
        }
        if (url == null || url.isEmpty()) return new String[]{fallback};
        return new String[]{url, fallback};
    }

    /**
     * Android 13 and later show their own "copied" confirmation, so this stays
     * silent on purpose: a Toast on top of the system's is noise.
     */
    public static void copy(Context context, CharSequence value) {
        if (value == null || value.length() == 0) return;
        ClipboardManager manager = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (manager == null) return;
        try {
            manager.setPrimaryClip(ClipData.newPlainText("zBook", value));
        } catch (RuntimeException error) {
            Log.w(TAG, "clipboard refused the value", error);
        }
    }

    private static final class Saved {
        final String name;
        final String folder;
        final long bytes;
        final String dimensions;

        Saved(String name, String folder, long bytes, String dimensions) {
            this.name = name;
            this.folder = folder;
            this.bytes = bytes;
            this.dimensions = dimensions;
        }
    }

    /**
     * Where a save is allowed to fetch from.
     *
     * <p>The address comes from the page, and the page is Facebook — but "the page
     * said so" is not a security boundary. A media URL that pointed at a router, a
     * local server or an arbitrary host would turn a long-press into a request the
     * app makes on someone else's behalf. Meta's media families only, HTTPS only.
     */
    /** True when a page-supplied address may be fetched: https, allowed host, no port. */
    public static boolean isAllowedMediaUrl(String url) {
        if (url == null) return false;
        try {
            requireAllowed(new URL(url));
            return true;
        } catch (IOException | RuntimeException error) {
            return false;
        }
    }

    private static boolean isAllowedMediaHost(String host) {
        if (host == null) return false;
        String h = host.toLowerCase(Locale.ROOT);
        return h.equals("facebook.com") || h.endsWith(".facebook.com")
                || h.equals("fbcdn.net") || h.endsWith(".fbcdn.net")
                || h.equals("fbsbx.com") || h.endsWith(".fbsbx.com");
    }

    private static URL requireAllowed(URL url) throws IOException {
        if (!"https".equalsIgnoreCase(url.getProtocol())) {
            throw new IOException("Only https media addresses are saved.");
        }
        if (url.getUserInfo() != null) throw new IOException("That address carries credentials.");
        int port = url.getPort();
        if (port != -1 && port != 443) throw new IOException("That address uses an unexpected port.");
        if (!isAllowedMediaHost(url.getHost())) {
            throw new IOException("That address is not a Facebook media host.");
        }
        return url;
    }

    private static Saved download(Context context, String url, String agent) throws IOException {
        if (url == null || url.isEmpty()) throw new IOException("There was no image to save.");
        String lower = url.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            throw new IOException("That image has no web address to fetch.");
        }

        String cookie = CookieManager.getInstance().getCookie(FACEBOOK_HOME);
        URL current = requireAllowed(new URL(url));

        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpURLConnection connection = (HttpURLConnection) current.openConnection();
            try {
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(30000);
                connection.setRequestProperty("User-Agent", agent);
                connection.setRequestProperty("Accept", "image/*,video/*;q=0.8,*/*;q=0.5");
                if (isFacebookHost(current.getHost())) {
                    if (cookie != null) connection.setRequestProperty("Cookie", cookie);
                    connection.setRequestProperty("Referer", FACEBOOK_HOME);
                }

                int code = connection.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String location = connection.getHeaderField("Location");
                    if (location == null) throw new IOException("The server sent an empty redirect.");
                    // Every hop is checked, not just the first: a redirect is the
                    // easiest way to leave an allow-list.
                    current = requireAllowed(new URL(current, location));
                    continue;
                }
                if (code != 200) throw new IOException("Facebook answered " + code + ".");

                String type = connection.getContentType();
                long cap = capFor(current.toString(), type);
                long declared = connection.getContentLengthLong();
                if (declared > cap) throw new IOException(tooLarge(cap));
                return store(context, current.toString(), type,
                        connection.getInputStream(), cap);
            } finally {
                connection.disconnect();
            }
        }
        throw new IOException("Too many redirects.");
    }

    /** The ceiling for this file, decided from the address and the declared type. */
    private static long capFor(String url, String contentType) {
        String type = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        if (type.startsWith("video/")) return MAX_VIDEO_BYTES;
        String path = url == null ? "" : url.toLowerCase(Locale.ROOT).split("\\?")[0];
        if (path.endsWith(".mp4") || path.endsWith(".m4v") || path.endsWith(".webm")
                || path.endsWith(".mkv") || path.endsWith(".mov")) {
            return MAX_VIDEO_BYTES;
        }
        return MAX_IMAGE_BYTES;
    }

    private static String tooLarge(long cap) {
        return "That file is larger than " + (cap / (1024L * 1024L)) + " MB.";
    }

    private static Saved store(Context context, String url, String contentType, InputStream input,
                               long cap)
            throws IOException {
        InputStream buffered = input.markSupported() ? input : new java.io.BufferedInputStream(input);
        String name = MediaName.suggest(url, contentType, System.currentTimeMillis());
        String mime = mimeOf(buffered, contentType, name);
        boolean video = mime.startsWith("video/");
        Uri collection = video
                ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        String folder = (video ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_PICTURES)
                + "/zBook";

        ContentResolver resolver = context.getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, folder);
        // Invisible to the gallery until the bytes are all there: a half-written
        // photo is not something the user should ever see.
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);

        Uri target = resolver.insert(collection, values);
        if (target == null) throw new IOException("The gallery would not create the file.");

        long total = 0;
        try {
            OutputStream out = resolver.openOutputStream(target);
            if (out == null) throw new IOException("The gallery would not open the file.");
            try (InputStream in = buffered; OutputStream sink = out) {
                byte[] buffer = new byte[16 * 1024];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    total += read;
                    if (total > cap) throw new IOException(tooLarge(cap));
                    sink.write(buffer, 0, read);
                }
            }
        } catch (IOException | RuntimeException error) {
            try {
                resolver.delete(target, null, null);
            } catch (RuntimeException ignored) {
                // The row is already gone; nothing left to clean up.
            }
            if (error instanceof IOException) throw (IOException) error;
            throw new IOException("The gallery rejected the file.");
        }

        ContentValues ready = new ContentValues();
        ready.put(MediaStore.MediaColumns.IS_PENDING, 0);
        int published = resolver.update(target, ready, null, null);
        if (published != 1) {
            // Still pending means invisible to the gallery: a row that says "saved"
            // and a file nobody can open.
            try {
                resolver.delete(target, null, null);
            } catch (RuntimeException ignored) {
                // Nothing left to clean up.
            }
            throw new IOException("The gallery would not publish the file.");
        }
        // What was actually saved, not what was hoped for: "highest quality" is a
        // claim until the pixel size is measured. Bounds only — decoding a 2048px
        // image on the save thread to print two numbers would be absurd.
        String dimensions = "";
        if (mime.startsWith("image/")) {
            android.graphics.BitmapFactory.Options bounds =
                    new android.graphics.BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream probe = resolver.openInputStream(target)) {
                if (probe != null) android.graphics.BitmapFactory.decodeStream(probe, null, bounds);
                if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                    dimensions = bounds.outWidth + "\u00d7" + bounds.outHeight + ", ";
                }
            } catch (IOException | RuntimeException ignored) {
                /// The size is a courtesy; the file is already saved.
            }
        }
        return new Saved(name, folder, total, dimensions);
    }

    /**
     * The type of the bytes, or a refusal.
     *
     * <p>{@code mimeOf} used to fall back to the file extension when the server sent
     * no type — so a login page or an error document could be written to the gallery
     * as {@code .jpg}. A declared type must be a media type; an absent one is
     * sniffed from the first bytes, and an unknown body is refused rather than
     * guessed.
     */
    private static String mimeOf(InputStream input, String contentType, String name)
            throws IOException {
        String declared = contentType == null ? "" : contentType.split(";")[0].trim().toLowerCase(Locale.ROOT);
        if (!declared.isEmpty()) {
            if (declared.startsWith("image/") || declared.startsWith("video/")) return declared;
            throw new IOException("The server sent " + declared + ", not an image or video.");
        }
        String sniffed = sniff(input);
        if (sniffed != null) return sniffed;
        throw new IOException("The server did not say what kind of file this is.");
    }

    /** The first bytes, classified. Null when they are none of the known signatures. */
    private static String sniff(InputStream input) throws IOException {
        if (!input.markSupported()) return null;
        input.mark(24);
        byte[] head = new byte[16];
        int read = 0;
        while (read < head.length) {
            int step = input.read(head, read, head.length - read);
            if (step < 0) break;
            read += step;
        }
        input.reset();
        if (read < 12) return null;

        int b0 = head[0] & 0xFF;
        int b1 = head[1] & 0xFF;
        int b2 = head[2] & 0xFF;
        if (b0 == 0xFF && b1 == 0xD8 && b2 == 0xFF) return "image/jpeg";
        if (b0 == 0x89 && b1 == 0x50 && b2 == 0x4E) return "image/png";
        if (b0 == 0x47 && b1 == 0x49 && b2 == 0x46) return "image/gif";
        if (b0 == 0x52 && b1 == 0x49 && b2 == 0x46 && head[8] == 'W' && head[9] == 'E') {
            return "image/webp";
        }
        if (head[4] == 'f' && head[5] == 't' && head[6] == 'y' && head[7] == 'p') {
            // ISO base media: mp4, 3gp, m4a and HEIC all start this way.
            char brand = (char) head[8];
            return brand == 'h' || brand == 'm' ? "image/heic" : "video/mp4";
        }
        if (b0 == 0x1A && b1 == 0x45 && b2 == 0xDF) return "video/webm";
        return null;
    }

    /** True for facebook.com and its subdomains; the cookie never leaves these. */
    public static boolean isFacebookHost(String host) {
        if (host == null) return false;
        String lower = host.toLowerCase(Locale.ROOT);
        return lower.equals("facebook.com") || lower.endsWith(".facebook.com");
    }
}
