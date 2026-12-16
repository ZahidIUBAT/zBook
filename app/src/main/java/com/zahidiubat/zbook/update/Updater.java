package com.zahidiubat.zbook.update;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.zahidiubat.zbook.data.Prefs;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Updates, from inside the app.
 *
 * <p>The old way was a browser, a GitHub release page, a download that the phone
 * treats as an unrelated file, and a manual install. This is the same three steps
 * with one tap and a progress line: ask GitHub what the newest release is, download
 * the APK it names, and hand it to Android's own installer.
 *
 * <p>It is deliberately not clever. No background updates, no silent installs, no
 * third-party library: {@link HttpURLConnection} and the platform's {@code org.json},
 * both already in the APK. Nothing downloads until the person taps Download, and the
 * file is checked before it is offered: right package, higher version, and signed by
 * the same key as the app that is running. An APK that fails any of those three is
 * deleted, not installed.
 *
 * <p>The state lives here, not in the screen, so leaving Settings and coming back
 * does not restart a download — which on a slow connection is the difference between
 * an updater and a joke.
 */
public final class Updater {

    private static final String TAG = "zBook/Updater";
    /** The ordinary website's redirect: not rate-limited, a few hundred bytes. */
    private static final String RELEASES_LATEST =
            "https://github.com/ZahidIUBAT/zBook/releases/latest";
    /** The fallback, for the day the redirect route changes. 60 requests/hour/IP. */
    private static final String API =
            "https://api.github.com/repos/ZahidIUBAT/zBook/releases/latest";

    /** Six hours between automatic checks: GitHub allows 60 an hour per address. */
    private static final long STALE_MS = 6L * 60L * 60L * 1000L;

    public enum Kind { IDLE, CHECKING, UP_TO_DATE, AVAILABLE, DOWNLOADING, READY, INSTALLING, FAILED }

    /** One immutable answer to "what is happening", read by the settings screen. */
    public static final class State {
        public final Kind kind;
        public final String version;
        public final long done;
        public final long total;
        public final String message;

        State(Kind kind, String version, long done, long total, String message) {
            this.kind = kind;
            this.version = version;
            this.done = done;
            this.total = total;
            this.message = message;
        }

        static State of(Kind kind) {
            return new State(kind, null, 0, 0, null);
        }

        public boolean busy() {
            return kind == Kind.CHECKING || kind == Kind.DOWNLOADING || kind == Kind.INSTALLING;
        }

        public int percent() {
            if (total <= 0) return 0;
            return (int) Math.min(100, (done * 100) / total);
        }
    }

    private static final class Release {
        final String version;
        final String url;
        final long size;

        Release(String version, String url, long size) {
            this.version = version;
            this.url = url;
            this.size = size;
        }
    }

    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final List<Runnable> WATCHERS = new CopyOnWriteArrayList<>();

    private static volatile State state = State.of(Kind.IDLE);
    private static volatile Release latest;
    private static volatile File downloaded;

    private Updater() {
    }

    public static State state() {
        return state;
    }

    /** True when a checked APK is sitting in the cache, ready to hand to Android. */
    public static boolean hasDownload() {
        File apk = downloaded;
        return apk != null && apk.isFile();
    }

    /** Called on the main thread; the screen reads {@link #state()} inside it. */
    public static void watch(Runnable watcher) {
        if (watcher != null && !WATCHERS.contains(watcher)) WATCHERS.add(watcher);
    }

    public static void forget(Runnable watcher) {
        WATCHERS.remove(watcher);
    }

    public static String installedVersion(Context context) {
        try {
            return context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException impossible) {
            return "0.0.0";
        }
    }

    /** The check the settings screen runs when it opens, at most every six hours. */
    public static void checkIfStale(Context context) {
        if (state.kind != Kind.IDLE && state.kind != Kind.UP_TO_DATE) return;
        long last = new Prefs(context).lastUpdateCheck();
        if (System.currentTimeMillis() - last < STALE_MS) return;
        if (!online(context)) return;
        check(context);
    }

    public static void check(Context context) {
        if (state.busy()) return;
        final Context app = context.getApplicationContext();
        publish(State.of(Kind.CHECKING));
        IO.execute(() -> {
            try {
                Release release = fetch(app);
                Prefs prefs = new Prefs(app);
                prefs.setLastUpdateCheck(System.currentTimeMillis());
                if (release != null) prefs.setLatest(release.version, release.size);
                String installed = installedVersion(app);
                if (release == null || !Version.isNewer(release.version, installed)) {
                    publish(new State(Kind.UP_TO_DATE, installed, 0, 0, null));
                    return;
                }
                latest = release;
                // A download that survived the screen being closed is still a
                // download; asking again would throw away the progress.
                File cached = fileFor(app, release.version);
                if (cached.isFile() && verify(app, cached, release.version, false)) {
                    downloaded = cached;
                    publish(new State(Kind.READY, release.version, cached.length(),
                            cached.length(), null));
                    return;
                }
                publish(new State(Kind.AVAILABLE, release.version, 0, release.size, null));
            } catch (IOException error) {
                Log.w(TAG, "check failed", error);
                // A check that fails is not the same as "no update": if an earlier
                // check already found one, say so instead of showing an error.
                Prefs prefs = new Prefs(app);
                String known = prefs.latestVersion();
                if (known != null && Version.isNewer(known, installedVersion(app))) {
                    latest = new Release(known,
                            "https://github.com/ZahidIUBAT/zBook/releases/download/" + known
                                    + "/zBook-" + known + ".apk", prefs.latestSize());
                    publish(new State(Kind.AVAILABLE, known, 0, prefs.latestSize(),
                            "found by an earlier check"));
                    return;
                }
                publish(new State(Kind.FAILED, null, 0, 0, friendly(error)));
            }
        });
    }

    public static void download(Context context) {
        if (state.kind != Kind.AVAILABLE) return;
        final Context app = context.getApplicationContext();
        final Release release = latest;
        if (release == null) return;
        publish(new State(Kind.DOWNLOADING, release.version, 0, release.size, null));
        IO.execute(() -> {
            File target = null;
            try {
                target = fileFor(app, release.version);
                File dir = target.getParentFile();
                if (dir != null && !dir.isDirectory() && !dir.mkdirs()) {
                    throw new IOException("no place to put the download");
                }
                File temporary = new File(target.getPath() + ".part");
                long total = transfer(release, temporary);
                if (!temporary.renameTo(target)) throw new IOException("could not finish the file");
                if (!verify(app, target, release.version, true)) {
                    //noinspection ResultOfMethodCallIgnored
                    target.delete();
                    publish(new State(Kind.FAILED, release.version, 0, 0,
                            "The download is not signed by this app's key, or it is not newer. "
                                    + "It was deleted rather than installed."));
                    return;
                }
                downloaded = target;
                publish(new State(Kind.READY, release.version, total, total, null));
            } catch (IOException error) {
                Log.w(TAG, "download failed", error);
                if (target != null) {
                    //noinspection ResultOfMethodCallIgnored
                    new File(target.getPath() + ".part").delete();
                }
                publish(new State(Kind.FAILED, release.version, 0, 0, friendly(error)));
            }
        });
    }

    /** Hands the checked file to Android's installer. */
    public static void install(Context context) {
        final File apk = downloaded;
        if (apk == null || !apk.isFile()) {
            publish(new State(Kind.FAILED, state.version, 0, 0,
                    "There is no downloaded update to install."));
            return;
        }
        final Context app = context.getApplicationContext();
        PackageManager manager = app.getPackageManager();
        if (!manager.canRequestPackageInstalls()) {
            // One switch, in a screen Android owns, once per install source.
            publish(new State(Kind.FAILED, state.version, 0, 0,
                    "Android needs permission to install updates from zBook. Allow it, "
                            + "then tap Install again."));
            openInstallPermission(app);
            return;
        }
        publish(new State(Kind.INSTALLING, state.version, apk.length(), apk.length(), null));
        IO.execute(() -> {
            PackageInstaller.Session session = null;
            try {
                PackageInstaller installer = app.getPackageManager().getPackageInstaller();
                PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                        PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setAppPackageName(app.getPackageName());
                int id = installer.createSession(params);
                session = installer.openSession(id);
                try (InputStream in = new FileInputStream(apk);
                     OutputStream out = session.openWrite("base.apk", 0, apk.length())) {
                    byte[] buffer = new byte[32 * 1024];
                    int read;
                    while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
                    session.fsync(out);
                }
                Intent result = new Intent(app, UpdateInstallReceiver.class)
                        .setAction(UpdateInstallReceiver.ACTION_RESULT);
                PendingIntent pending = PendingIntent.getBroadcast(app, id, result,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
                session.commit(pending.getIntentSender());
            } catch (IOException | SecurityException error) {
                Log.w(TAG, "install failed", error);
                publish(new State(Kind.FAILED, state.version, 0, 0,
                        error instanceof SecurityException
                                ? "Android refused the install. Allow zBook to install apps, "
                                    + "then try again."
                                : "Android could not start the install: " + error.getMessage()));
            } finally {
                // The session must stay open until commit() has been called; closing
                // earlier abandons it and the installer silently does nothing.
                if (session != null) session.close();
            }
        });
    }

    // ---------------------------------------------------------------- the network

    /**
     * What the newest release is, without the rate-limited API.
     *
     * <p>The first version of this asked {@code api.github.com}. It works on Wi-Fi
     * and fails on a phone: GitHub allows sixty unauthenticated requests an hour
     * <em>per address</em>, and a mobile carrier puts thousands of phones behind one.
     * The screenshot that produced this method is a phone being told "GitHub is
     * limiting how often this phone may check" on its first ever check.
     *
     * <p>So the primary route is a redirect. {@code /releases/latest} answers 302
     * with {@code Location: …/releases/tag/v0.21.0} — that is the answer, it costs a
     * few hundred bytes, and it is not rate-limited, because it is the ordinary
     * website. The APK's name is this project's own convention
     * ({@code zBook-<version>.apk}), so the download URL follows from the tag, and a
     * HEAD request gives the size for the menu.
     *
     * <p>The API stays as a fallback, for the day the redirect route changes.
     */
    private static Release fetch(Context context) throws IOException {
        try {
            Release redirected = fetchFromRedirect(context);
            if (redirected != null) return redirected;
        } catch (IOException redirectRoute) {
            Log.w(TAG, "the redirect route did not answer; asking the API", redirectRoute);
        }
        return fetchFromApi(context);
    }

    private static Release fetchFromRedirect(Context context) throws IOException {
        HttpURLConnection connection = open(RELEASES_LATEST, context);
        try {
            connection.setInstanceFollowRedirects(false);
            int code = connection.getResponseCode();
            if (code != 301 && code != 302 && code != 303 && code != 307 && code != 308) {
                return null;
            }
            String tag = Version.tagFromLocation(connection.getHeaderField("Location"));
            if (tag == null) return null;
            String version = Version.withoutPrefix(tag);
            String asset = "https://github.com/ZahidIUBAT/zBook/releases/download/" + tag
                    + "/zBook-" + version + ".apk";
            long size = 0;
            try {
                size = head(asset, context);
            } catch (IOException noHead) {
                // A size is a courtesy in the menu; the download works without it.
                Log.w(TAG, "the asset did not say how big it is", noHead);
            }
            return new Release(tag, asset, size);
        } finally {
            connection.disconnect();
        }
    }

    /** How large a file is, following GitHub's redirect to its storage. */
    private static long head(String url, Context context) throws IOException {
        HttpURLConnection connection = open(url, context);
        try {
            connection.setRequestMethod("HEAD");
            connection.setInstanceFollowRedirects(true);
            if (connection.getResponseCode() != 200) return 0;
            String type = connection.getContentType();
            // A redirect that ends on an HTML page is not the APK.
            if (type != null && type.contains("text/html")) return 0;
            return connection.getContentLengthLong();
        } finally {
            connection.disconnect();
        }
    }

    private static Release fetchFromApi(Context context) throws IOException {
        HttpURLConnection connection = open(API, context);
        try {
            int code = connection.getResponseCode();
            if (code == 403 || code == 429) {
                throw new IOException("rate limited");
            }
            if (code != 200) throw new IOException("GitHub answered " + code);
            String body = read(connection.getInputStream(), 196 * 1024);
            JSONObject release = new JSONObject(body);
            String tag = release.optString("tag_name", "");
            if (tag.isEmpty()) throw new IOException("the release has no tag");
            JSONArray assets = release.optJSONArray("assets");
            if (assets == null) return null;
            for (int i = 0; i < assets.length(); i++) {
                JSONObject asset = assets.optJSONObject(i);
                if (asset == null) continue;
                String name = asset.optString("name", "");
                String url = asset.optString("browser_download_url", "");
                if (!name.endsWith(".apk") || url.isEmpty()) continue;
                return new Release(tag, url, asset.optLong("size", 0));
            }
            return null;
        } catch (org.json.JSONException broken) {
            throw new IOException("the release could not be read");
        } finally {
            connection.disconnect();
        }
    }

    private static long transfer(Release release, File into) throws IOException {
        HttpURLConnection connection = open(release.url, null);
        try {
            int code = connection.getResponseCode();
            if (code != 200) throw new IOException("the download answered " + code);
            long total = connection.getContentLengthLong();
            if (total <= 0) total = release.size;
            long done = 0;
            long lastReport = 0;
            try (InputStream in = connection.getInputStream();
                 OutputStream out = new FileOutputStream(into)) {
                byte[] buffer = new byte[16 * 1024];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    out.write(buffer, 0, read);
                    done += read;
                    long now = System.currentTimeMillis();
                    if (now - lastReport > 250) {
                        lastReport = now;
                        publish(new State(Kind.DOWNLOADING, release.version, done, total, null));
                    }
                }
                out.flush();
            }
            // A truncated file is the common failure on a bad connection, and it is
            // the one that fails at install time with a message nobody can act on.
            if (release.size > 0 && done != release.size) {
                throw new IOException("the download stopped at " + done + " of " + release.size
                        + " bytes");
            }
            return done;
        } finally {
            connection.disconnect();
        }
    }

    private static HttpURLConnection open(String url, Context context) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(15_000);
        connection.setReadTimeout(30_000);
        connection.setInstanceFollowRedirects(true);
        // GitHub's API refuses a request with no User-Agent.
        connection.setRequestProperty("User-Agent",
                "zBook/" + (context == null ? "update" : installedVersion(context)));
        connection.setRequestProperty("Accept", "application/vnd.github+json");
        return connection;
    }

    private static String read(InputStream in, int limit) throws IOException {
        try (InputStream stream = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8 * 1024];
            int read;
            while ((read = stream.read(buffer)) > 0) {
                out.write(buffer, 0, read);
                if (out.size() > limit) throw new IOException("the response is too large");
            }
            return out.toString("UTF-8");
        }
    }

    // ------------------------------------------------------------------ the file

    private static File fileFor(Context context, String version) {
        File dir = new File(context.getCacheDir(), "updates");
        return new File(dir, "zBook-" + version.replaceAll("[^0-9A-Za-z._-]", "_") + ".apk");
    }

    /**
     * Right package, newer than what is running, signed by the same key.
     *
     * <p>The signature check is the reason this is not a browser download: a file
     * that claims to be zBook 0.19.0 but was signed with someone else's key cannot
     * be installed over this app anyway, and finding that out after a 200 KB
     * download on a bad connection is a waste of the connection.
     */
    private static boolean verify(Context context, File apk, String version, boolean checkNewer) {
        PackageManager manager = context.getPackageManager();
        PackageInfo archive = manager.getPackageArchiveInfo(apk.getAbsolutePath(),
                PackageManager.GET_SIGNING_CERTIFICATES);
        if (archive == null || archive.signingInfo == null) {
            Log.w(TAG, "the file is not a readable APK");
            return false;
        }
        if (!context.getPackageName().equals(archive.packageName)) {
            Log.w(TAG, "the file is a different app: " + archive.packageName);
            return false;
        }
        try {
            PackageInfo running = manager.getPackageInfo(context.getPackageName(),
                    PackageManager.GET_SIGNING_CERTIFICATES);
            Signature[] offered = archive.signingInfo.getApkContentsSigners();
            Signature[] current = running.signingInfo == null
                    ? null : running.signingInfo.getApkContentsSigners();
            if (current == null || offered == null || !sameSignatures(offered, current)) {
                Log.w(TAG, "the file is not signed by this app's key");
                return false;
            }
            // A cached file that has outlived its release (the app was updated some
            // other way) is not an update any more.
            if (archive.getLongVersionCode() <= running.getLongVersionCode()) {
                Log.w(TAG, "the file is not newer than what is installed");
                return false;
            }
            if (checkNewer && version != null && !Version.isNewer(version,
                    installedVersion(context))) {
                return false;
            }
            return true;
        } catch (PackageManager.NameNotFoundException impossible) {
            return false;
        }
    }

    private static boolean sameSignatures(Signature[] one, Signature[] other) {
        if (one.length == 0 || other.length == 0) return false;
        List<Signature> mine = new ArrayList<>(Arrays.asList(other));
        return mine.containsAll(Arrays.asList(one));
    }

    private static boolean online(Context context) {
        ConnectivityManager manager =
                context.getSystemService(ConnectivityManager.class);
        if (manager == null) return true;
        NetworkCapabilities capabilities =
                manager.getNetworkCapabilities(manager.getActiveNetwork());
        return capabilities != null
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    private static void openInstallPermission(Context context) {
        try {
            Intent intent = new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    android.net.Uri.parse("package:" + context.getPackageName()));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (RuntimeException unavailable) {
            Log.w(TAG, "no settings screen for install permissions", unavailable);
        }
    }

    private static String friendly(IOException error) {
        String message = error.getMessage() == null ? "" : error.getMessage();
        if (message.contains("rate limited")) {
            return "GitHub is limiting how often this phone may check. Try again in an hour.";
        }
        if (message.contains("Unable to resolve host") || message.contains("timeout")
                || message.contains("timed out") || message.contains("connect")) {
            return "No connection to GitHub. The check will run again when the network is back.";
        }
        if (message.startsWith("the download")) return "The download was cut off: " + message;
        return "Could not check for updates: " + message;
    }

    private static void publish(State next) {
        state = next;
        MAIN.post(() -> {
            for (Runnable watcher : WATCHERS) {
                try {
                    watcher.run();
                } catch (RuntimeException ignored) {
                    // A screen that is being torn down must not break the updater.
                }
            }
        });
    }
}
