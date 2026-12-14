package com.zahidiubat.zbook.web;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The network filter's rules, parsed and matched. Pure Java on purpose: this is
 * the part that decides whether a request dies, so it is tested on a JVM instead
 * of being trusted because the APK built.
 *
 * <p>Two rule shapes, both taken from the Adblock-style notation people already
 * know:
 *
 * <pre>
 *   ||host^        the host and every subdomain of it
 *   ||host/path    that path (and everything under it) on that host
 * </pre>
 *
 * <p>One rule outranks all of them: <b>a request that writes is never blocked</b>.
 * Blocking {@code /tr} is free — it is a beacon. Blocking the POST that carries a
 * just-picked photo is how a wrapper ends up with a composer that spins forever,
 * which is exactly the bug other Facebook wrappers have shipped. Upload paths,
 * the composer and GraphQL are named below and always let through.
 */
public final class BlockRules {

    /** Uploads, the composer, and every page write ride on these. */
    private static final String[] WRITE_PATHS = {
            "/upload", "/media", "/composer", "/graphql", "/ajax/graphql",
    };

    /** Logging endpoints that must stay blockable even though they live under /ajax/. */
    private static final String[] LOGGING_PATHS = {
            "/ajax/bz", "/ajax/logging", "/ajax/audience", "/ajax/ad_requests",
    };

    public static final class Rule {
        public final String host;
        /** Null means "the whole host". */
        public final String path;

        Rule(String host, String path) {
            this.host = host;
            this.path = path;
        }
    }

    private BlockRules() {
    }

    public static List<Rule> parse(List<String> lines) {
        if (lines == null) return Collections.emptyList();
        List<Rule> parsed = new ArrayList<>();
        for (String raw : lines) {
            if (raw == null) continue;
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("!") || line.startsWith("#")) continue;
            if (!line.startsWith("||")) continue;
            line = line.substring(2);
            if (line.endsWith("^")) {
                String host = line.substring(0, line.length() - 1);
                if (host.isEmpty()) continue;
                parsed.add(new Rule(host.toLowerCase(Locale.ROOT), null));
            } else {
                int slash = line.indexOf('/');
                if (slash <= 0) continue;
                parsed.add(new Rule(line.substring(0, slash).toLowerCase(Locale.ROOT),
                        line.substring(slash)));
            }
        }
        return parsed;
    }

    /**
     * @param rules     parsed rules, may be null or empty
     * @param host      request host, may be null
     * @param path      request path, may be null
     * @param mainFrame true for the page the user is on — never blocked
     * @param method    HTTP method, may be null
     */
    public static boolean blocks(List<Rule> rules, String host, String path, boolean mainFrame,
                                 String method) {
        if (rules == null || rules.isEmpty() || mainFrame) return false;
        if (host == null || host.isEmpty()) return false;

        String lowerHost = host.toLowerCase(Locale.ROOT);
        String lowerPath = path == null || path.isEmpty() ? "/" : path;
        if (isWrite(lowerPath, method)) return false;

        for (Rule rule : rules) {
            boolean hostMatches = lowerHost.equals(rule.host) || lowerHost.endsWith("." + rule.host);
            if (!hostMatches) continue;
            if (rule.path == null || lowerPath.startsWith(rule.path)) return true;
        }
        return false;
    }

    /**
     * True when this request is part of something the user asked the site to do
     * rather than something the site does to the user.
     */
    static boolean isWrite(String path, String method) {
        String lower = path.toLowerCase(Locale.ROOT);
        for (String write : WRITE_PATHS) {
            if (lower.startsWith(write)) return true;
        }
        if (lower.startsWith("/ajax/")) {
            for (String logging : LOGGING_PATHS) {
                if (lower.startsWith(logging)) return false;
            }
            // Every other /ajax/ endpoint is how the site submits things.
            return true;
        }
        // A POST to anything else is a submission too; only GETs are beacons.
        return method != null && !"GET".equalsIgnoreCase(method);
    }
}
