package com.zahidiubat.zbook.notify;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The unread counters Facebook puts in its tab bar, and what a change in them
 * means for the user.
 *
 * <p>This class deliberately has no Android imports: it is the part of
 * notification polling that can be tested without a device, and it is tested
 * (`CountsTest`). Everything else in the package is I/O and plumbing.
 *
 * <p>The counts come from the mobile site's HTML, where each tab carries a label
 * like {@code aria-label="notifications, 3 new, 4 of 6"}. Facebook writes those
 * labels in English regardless of the account's language, and a tab with nothing
 * unread simply has no "N new" part. That is why polling does not need a WebView,
 * a parser per language, or any of Meta's APIs.
 */
public final class Counts {

    /** The three tabs worth an Android notification. */
    public enum Kind {
        MESSAGES("messages", 2001, "messages", "messages/"),
        NOTIFICATIONS("notifications", 2002, "notifications", "notifications/"),
        FRIENDS("friends", 2003, "friend requests", "friends/");

        public final String tab;
        public final int alertId;
        /** What the alert calls this thing: "3 new notifications". */
        public final String label;
        /** The page a tap on the alert opens. */
        public final String path;

        Kind(String tab, int alertId, String label, String path) {
            this.tab = tab;
            this.alertId = alertId;
            this.label = label;
            this.path = path;
        }
    }

    /** What to do with one counter after a check. */
    public enum Action {
        /** More unread than last time: post an alert. */
        NOTIFY,
        /** Everything was read: remove the alert. */
        CLEAR,
        /** Nothing worth doing. */
        NOTHING
    }

    // Bidirectional marks Facebook wraps around its labels; they break naive
    // substring matching, so they are removed before parsing.
    private static final String BIDI = "[\u200E\u200F\u202A-\u202E\u2066-\u2069]";

    private static final Map<Kind, Pattern> PATTERNS = new EnumMap<>(Kind.class);

    static {
        for (Kind kind : Kind.values()) {
            PATTERNS.put(kind, Pattern.compile(
                    "aria-label=\"" + kind.tab + ", ([0-9][0-9,.]*?)\\+? new",
                    Pattern.CASE_INSENSITIVE));
        }
    }

    private Counts() {
    }

    /**
     * The unread count per tab found in {@code html}, or an empty map when the
     * page carries no tab bar (a login page, an error page, a redirect stub) —
     * in which case the caller knows nothing and must keep what it had.
     */
    public static Map<Kind, Integer> parse(String html) {
        if (html == null || html.isEmpty()) return Collections.emptyMap();
        String text = html.replaceAll(BIDI, "");

        Map<Kind, Integer> found = new EnumMap<>(Kind.class);
        for (Map.Entry<Kind, Pattern> entry : PATTERNS.entrySet()) {
            Matcher matcher = entry.getValue().matcher(text);
            if (!matcher.find()) continue;
            String digits = matcher.group(1).replace(",", "").replace(".", "");
            try {
                found.put(entry.getKey(), Integer.parseInt(digits));
            } catch (NumberFormatException overflow) {
                // "1,234,567 new" is not a real number of unread items.
                found.put(entry.getKey(), 999);
            }
        }
        return found;
    }

    /**
     * Which tabs the page actually rendered.
     *
     * <p>This is the difference between "no unread messages" and "the messages tab
     * is not on this page at all". Both produce no "N new" match, so a parser that
     * treats absence as zero will clear a notification the moment Facebook changes
     * one tab's markup — and will never clear one when every count really reaches
     * zero, because an empty map reads as "no information".
     */
    public static java.util.Set<Kind> tabsPresent(String html) {
        java.util.Set<Kind> present = java.util.EnumSet.noneOf(Kind.class);
        if (html == null || html.isEmpty()) return present;
        String text = html.replaceAll(BIDI, "");
        for (Kind kind : Kind.values()) {
            if (Pattern.compile("aria-label=\"" + kind.tab + "[\",]",
                    Pattern.CASE_INSENSITIVE).matcher(text).find()) {
                present.add(kind);
            }
        }
        return present;
    }

    /**
     * What the page carried, in one line.
     *
     * <p>Written for the case that matters: a poll found no counters, and the question
     * is whether Facebook moved them or never rendered them. "None" is not an answer a
     * person can act on; "4 tabs present, labels: messages, 3 new | home | …" is.
     */
    public static String evidence(String html) {
        if (html == null || html.isEmpty()) return "an empty page";
        String text = html.replaceAll(BIDI, "");
        java.util.LinkedHashSet<String> seen = new java.util.LinkedHashSet<>();
        Matcher labels = Pattern.compile("aria-label=\"([^\"]{1,64})\"",
                Pattern.CASE_INSENSITIVE).matcher(text);
        while (labels.find() && seen.size() < 4) {
            String label = labels.group(1).trim();
            String lower = label.toLowerCase(java.util.Locale.ROOT);
            if (!(lower.contains("messages") || lower.contains("notifications")
                    || lower.contains("friends") || lower.contains("home")
                    || lower.contains("menu") || lower.contains("new"))) {
                continue;
            }
            seen.add(label);
        }
        StringBuilder out = new StringBuilder();
        out.append(text.length()).append(" bytes");
        out.append(", tablist ").append(text.contains("role=\"tablist\"") ? "yes" : "no");
        out.append(", labels: ");
        if (seen.isEmpty()) {
            out.append("none");
        } else {
            boolean first = true;
            for (String label : seen) {
                if (!first) out.append(" | ");
                first = false;
                out.append(label);
            }
        }
        return out.toString();
    }

    /** True when the page is the mobile site's shell rather than a login/error page. */
    public static boolean looksLikeMobileSite(String html) {
        if (html == null || html.isEmpty()) return false;
        // One attribute was one redesign away from a false "login page" answer, and
        // a false answer here means notifications silently stop. The tab bar has
        // three shapes depending on which renderer answered, and the feed itself
        // has two more.
        String text = html.replaceAll(BIDI, "");
        return text.contains("role=\"tablist\"") || text.contains("role='tablist'")
                || text.contains("aria-label=\"home,") || text.contains("aria-label=\"home \"")
                || text.contains("data-sigil=\"m-tab-bar\"") || text.contains("id=\"mJewelNav\"")
                || text.contains("m.facebook.com/l.php");
    }

    /**
     * What each counter means now, given what the previous check saw.
     *
     * <p>{@code primed} is false on the very first check after installing: the
     * user gets no alert for a count that was already there, only for a count
     * that grows. That is the difference between a helpful app and one that
     * announces 47 unread items the moment it is installed.
     */
    public static Map<Kind, Action> decide(Map<Kind, Integer> before,
                                           Map<Kind, Integer> now,
                                           boolean primed) {
        Map<Kind, Action> actions = new EnumMap<>(Kind.class);
        for (Map.Entry<Kind, Integer> entry : now.entrySet()) {
            Kind kind = entry.getKey();
            int current = entry.getValue();
            int previous = before.containsKey(kind) ? before.get(kind) : 0;

            if (current <= 0) {
                actions.put(kind, previous > 0 ? Action.CLEAR : Action.NOTHING);
            } else if (primed && current > previous) {
                actions.put(kind, Action.NOTIFY);
            } else {
                actions.put(kind, Action.NOTHING);
            }
        }
        return actions;
    }

    /** "3 new notifications", the text an alert shows. */
    public static String describe(Kind kind, int count) {
        return count + " new " + kind.label;
    }
}
