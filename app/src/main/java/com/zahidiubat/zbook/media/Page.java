package com.zahidiubat.zbook.media;

import android.content.Context;
import android.webkit.CookieManager;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * A Facebook page, fetched with the login that is already in the WebView.
 *
 * <p>This is the app's second way of asking the page a question, after the injected
 * script. It exists because of video: a player using Media Source Extensions has no
 * file in the DOM to hand over, and the file is only ever named inside the page that
 * rendered it. The WebView refuses to be read from Java, so the page is fetched again
 * — with the same cookies, the same address and the same user agent — and read as
 * text.
 *
 * <p>Facebook and Messenger only, https only, at most four redirects, and a cap on
 * how much is read: this is a fact-finding request, not a download.
 */
public final class Page {

    private static final int MAX_REDIRECTS = 4;
    private static final int MAX_CHARS = 900_000;
    private static final String FALLBACK_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/120.0.0.0 Mobile Safari/537.36";

    private Page() {
    }

    /** The page's HTML, or an {@link IOException} that says what went wrong. */
    public static String fetch(Context context, String start, String userAgent) throws IOException {
        URL url = new URL(start);
        if (!allowed(url)) throw new IOException("Not a Facebook page: " + url.getHost());
        String agent = userAgent == null || userAgent.isEmpty() ? FALLBACK_AGENT : userAgent;
        String cookies = cookies(url);

        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            try {
                connection.setInstanceFollowRedirects(false);
                if (cookies != null && !cookies.isEmpty()) {
                    connection.setRequestProperty("Cookie", cookies);
                }
                connection.setRequestProperty("User-Agent", agent);
                connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
                connection.setRequestProperty("Upgrade-Insecure-Requests", "1");
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(20000);

                int code = connection.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String location = connection.getHeaderField("Location");
                    if (location == null) throw new IOException("A redirect with no address.");
                    URL next = new URL(url, location);
                    if (!allowed(next)) {
                        throw new IOException("The page redirected off Facebook: " + next.getHost());
                    }
                    url = next;
                    continue;
                }
                if (code == 403 || code == 401) {
                    throw new IOException("Facebook refused the request (HTTP " + code
                            + "). The login in the app may have expired.");
                }
                if (code != 200) throw new IOException("HTTP " + code + " from " + url.getHost());

                StringBuilder body = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(connection.getInputStream(), "UTF-8"))) {
                    char[] buffer = new char[8192];
                    int read;
                    while ((read = reader.read(buffer)) > 0) {
                        body.append(buffer, 0, read);
                        if (body.length() > MAX_CHARS) break;
                    }
                }
                return body.toString();
            } finally {
                connection.disconnect();
            }
        }
        throw new IOException("Too many redirects.");
    }

    private static String cookies(URL url) {
        try {
            CookieManager manager = CookieManager.getInstance();
            String host = url.getHost();
            String origin = "https://" + host + "/";
            String cookies = manager.getCookie(origin);
            if (cookies == null || cookies.isEmpty()) {
                cookies = manager.getCookie("https://m.facebook.com/");
            }
            return cookies;
        } catch (RuntimeException error) {
            // CookieManager is only available once the WebView has been touched, and
            // asking for cookies must never be the thing that stops a save.
            return null;
        }
    }

    /** Facebook and Messenger, https, and nothing else. */
    static boolean allowed(URL url) {
        if (!"https".equals(url.getProtocol())) return false;
        String host = url.getHost() == null ? "" : url.getHost().toLowerCase(java.util.Locale.ROOT);
        if (!host.endsWith("facebook.com") && !host.endsWith("messenger.com")
                && !host.endsWith("fb.com")) {
            return false;
        }
        return url.getPort() == -1 || url.getPort() == 443;
    }
}
