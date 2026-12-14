package com.zahidiubat.zbook.web;

import android.net.Uri;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/** Host classification, link hygiene and user agents. */
public final class Urls {

    /**
     * A desktop Chrome user agent, which is what makes Facebook serve the full
     * site (the only layout whose Messages screen works at all — the mobile
     * layout answers with "your browser can't use Messenger").
     *
     * <p>It is a Chromium identity on purpose: Messenger's call page checks for
     * a browser it knows, and a user agent containing {@code wv} (an Android
     * WebView) is the one thing guaranteed to be rejected.
     */
    public static final String DESKTOP =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/140.0.0.0 Safari/537.36";

    private static final Set<String> PARAM_KEYS = new LinkedHashSet<>();

    static {
        // Parameters that exist only to follow the user across the web.
        PARAM_KEYS.add("fbclid");
        PARAM_KEYS.add("gclid");
        PARAM_KEYS.add("dti");
        PARAM_KEYS.add("__tn__");
        PARAM_KEYS.add("__xts__");
        PARAM_KEYS.add("__cft__");
        PARAM_KEYS.add("mibextid");
        PARAM_KEYS.add("sfnsn");
    }

    private Urls() {
    }

    /**
     * The WebView's own user agent with the parts Facebook treats as "an
     * embedded Android view" removed: the {@code wv} token and the
     * {@code Version/4.0} Chrome-for-WebView marker. Everything else (model,
     * Android version, Chromium version) is left intact so pages keep getting
     * the right capabilities.
     */
    /**
     * What to send when no WebView string is available, or when the one at hand is
     * a desktop identity. A desktop user agent cannot be made mobile by editing
     * it: Facebook answers it with the desktop site and redirects
     * {@code m.facebook.com} to {@code www.facebook.com}, where the tab bar the
     * notification poll reads does not exist.
     */
    public static final String MOBILE_FALLBACK =
            "Mozilla/5.0 (Linux; Android 14; SM-A065F) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/140.0.0.0 Mobile Safari/537.36";

    public static String mobileUserAgent(String webViewDefault) {
        if (webViewDefault == null) return MOBILE_FALLBACK;
        if (webViewDefault.indexOf("Android") < 0) return MOBILE_FALLBACK;
        String ua = webViewDefault.replace("; wv", "");
        ua = ua.replace("Version/4.0 ", "");
        return ua;
    }

    /** True when the string is a desktop identity rather than an Android one. */
    public static boolean looksDesktop(String userAgent) {
        if (userAgent == null || userAgent.isEmpty()) return false;
        return userAgent.indexOf("Android") < 0;
    }

    public static boolean isFacebookWeb(String host) {
        return host != null && (hostMatches(host, "facebook.com")
                || hostMatches(host, "fb.com")
                || hostMatches(host, "fb.watch")
                || hostMatches(host, "fb.me"));
    }

    public static boolean isMessenger(String host) {
        return host != null && (hostMatches(host, "messenger.com")
                || hostMatches(host, "m.me")
                || hostMatches(host, "msngr.com"));
    }

    /** Hosts whose pages are allowed to hold the camera and the microphone. */
    public static boolean isCallableOrigin(String host) {
        return isFacebookWeb(host) || isMessenger(host) || hostMatches(host, "facebook.net");
    }

    /** Pages that stay inside zBook instead of being handed to a browser. */
    public static boolean staysInside(String host) {
        return isFacebookWeb(host) || isMessenger(host);
    }

    private static boolean hostMatches(String host, String domain) {
        String h = host.toLowerCase(Locale.ROOT);
        return h.equals(domain) || h.endsWith("." + domain);
    }

    /**
     * Unwraps Facebook's redirector.
     *
     * <p>{@code https://l.facebook.com/l.php?u=https%3A%2F%2Fexample.com%2F&h=AT0...}
     * is an outbound link wearing Facebook's clothes: the {@code h} parameter is
     * a per-link identifier that tells Facebook where the tap came from.
     */
    public static String unwrap(String url) {
        return unwrap(url, 0, new LinkedHashSet<String>());
    }

    /**
     * Bounded on purpose: a page can hand us {@code l.php?u=…l.php?u=…} as deep as
     * it likes, and an unbounded recursion ends in a StackOverflowError on a phone.
     * Four hops is more than Facebook's own redirector ever produces.
     */
    private static String unwrap(String url, int depth, Set<String> seen) {
        if (url == null) return null;
        if (depth >= 4 || !seen.add(url)) return url;
        Uri uri = Uri.parse(url);
        String host = uri.getHost();
        if (host == null) return url;
        String h = host.toLowerCase(Locale.ROOT);
        if (h.equals("l.facebook.com") || h.equals("lm.facebook.com") || h.equals("l.messenger.com")) {
            String target = uri.getQueryParameter("u");
            if (target != null && !target.isEmpty()) return unwrap(target, depth + 1, seen);
        }
        return url;
    }

    /**
     * May this address be loaded into the WebView that owns the zBook bridge?
     *
     * <p>That WebView has native code behind it and a script injected at document
     * start. An exported activity accepting an arbitrary {@code EXTRA_OPEN_URL}
     * would let any installed app put its own page in front of both, so the test
     * is a host allow-list, not a scheme check.
     */
    public static boolean isTrustedWeb(String url) {
        if (url == null) return false;
        String trimmed = url.trim();
        if (trimmed.isEmpty()) return false;
        Uri uri;
        try {
            uri = Uri.parse(trimmed);
        } catch (RuntimeException error) {
            return false;
        }
        String scheme = uri.getScheme();
        if (scheme == null || !scheme.equalsIgnoreCase("https")) return false;
        return staysInside(uri.getHost());
    }

    /**
     * Rewrites the deep links Facebook's own pages use into the web URL they
     * stand for, so a tapped name opens the profile here instead of launching
     * the real Facebook app.
     */
    public static String fbSchemeToHttps(String url) {
        if (url == null) return null;
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.startsWith("fb-messenger://")) return "https://www.facebook.com/messages/";
        if (!lower.startsWith("fb://") && !lower.startsWith("facebook://")) return null;

        String rest = url.substring(url.indexOf("://") + 3);
        String kind;
        String id;
        int slash = rest.indexOf('/');
        if (slash < 0) {
            kind = rest;
            id = "";
        } else {
            kind = rest.substring(0, slash);
            id = rest.substring(slash + 1);
        }
        kind = kind.toLowerCase(Locale.ROOT);
        if (id.contains("?")) {
            String query = id.substring(id.indexOf('?') + 1);
            id = id.substring(0, id.indexOf('?'));
            for (String pair : query.split("&")) {
                if (pair.startsWith("id=") && id.isEmpty()) id = pair.substring(3);
            }
        }
        switch (kind) {
            case "profile":
            case "page":
            case "group":
                return id.isEmpty() ? "https://www.facebook.com/" : "https://www.facebook.com/" + id;
            case "messages":
            case "messaging":
            case "thread":
                return "https://www.facebook.com/messages/";
            case "feed":
            case "home":
            case "notifications":
                return "https://www.facebook.com/";
            case "story":
                return "https://www.facebook.com/";
            default:
                return null;
        }
    }

    /** Drops parameters that only exist to follow the user across the web. */
    public static String stripParams(String url) {
        if (url == null) return null;
        Uri uri = Uri.parse(url);
        Set<String> present = new LinkedHashSet<>();
        for (String key : PARAM_KEYS) {
            if (uri.getQueryParameter(key) != null) present.add(key);
        }
        if (present.isEmpty()) return url;

        Uri.Builder builder = uri.buildUpon().clearQuery();
        for (String name : uri.getQueryParameterNames()) {
            if (present.contains(name)) continue;
            for (String value : uri.getQueryParameters(name)) {
                builder.appendQueryParameter(name, value);
            }
        }
        return builder.build().toString();
    }
}
