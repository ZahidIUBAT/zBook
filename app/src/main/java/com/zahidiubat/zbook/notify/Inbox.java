package com.zahidiubat.zbook.notify;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Who wrote, and what they wrote — read out of Facebook's own messages and
 * notifications pages.
 *
 * <p>A counter says "3 new messages". A notification that says "3 new messages"
 * is not what the person asked for; they asked for the message. Both facts are
 * on the same page the counter came from, so the poll fetches that page once more
 * and this class turns it into names and previews.
 *
 * <p>No Android imports: this is the part that can be tested without a phone
 * ({@code InboxTest}), and the part most likely to be broken by a redesign — so
 * every method answers with what it could read and never throws. When it reads
 * nothing the caller keeps its counter-shaped alert rather than showing an empty
 * one.
 */
public final class Inbox {

    /** One conversation as the messages page shows it. */
    public static final class Thread {
        /** The thread number, which is all a tap needs. */
        public final String id;
        public final String name;
        public final String snippet;

        Thread(String id, String name, String snippet) {
            this.id = id;
            this.name = name;
            this.snippet = snippet;
        }

        /** The conversation's own page: what a tap on the notification opens. */
        public String url() {
            if (id == null || id.isEmpty() || "0".equals(id)) return MESSAGES_PAGE;
            return "https://m.facebook.com/messages/thread/" + id + "/";
        }

        /** The line a notification shows: "Ruhi: are you there?" */
        public String line() {
            if (snippet.isEmpty()) return name;
            if (name.isEmpty()) return snippet;
            return name + ": " + snippet;
        }
    }

    /** The page the threads are read from. */
    public static final String MESSAGES_PAGE = "https://m.facebook.com/messages/";

    /** Words Facebook puts in a notification when somebody calls. */
    private static final Pattern CALL_WORDS = Pattern.compile(
            "(?i)(called you|missed (?:your )?call|missed call|started a (?:video |voice )?call"
                    + "|is calling you|video call)");

    /** A relative time, which is never part of a message. */
    private static final Pattern TIME = Pattern.compile(
            "(?i)\\s*(?:·\\s*)?(?:just now|yesterday|\\d{1,2}\\s?(?:m|min|mins|minutes|h|hr|hrs"
                    + "|hours|d|days|w|weeks|y|years)\\b\\.?|\\d{1,2}:\\d{2}\\s?(?:am|pm)?)\\s*$");

    private static final Pattern THREAD_HREF = Pattern.compile(
            "/messages/(?:thread|read|e2ee/t)/?(?:\\?[^\"'#]*?\\btid=)?([0-9]{5,})");

    private Inbox() {
    }

    /**
     * One made-up conversation, so the test button can post the real thing.
     *
     * <p>Its id is zero, which means "no thread": tapping it opens the messages page
     * rather than a conversation that does not exist.
     */
    public static Thread sample() {
        return new Thread("0", "zBook",
                "This is what a message notification looks like. Reply from here to see.");
    }

    /**
     * The conversations the messages page lists, newest first.
     *
     * <p>Named and previewed from the row itself. A row that carries a name but no
     * preview is still worth a notification with a name; a row that carries neither
     * is skipped, because "New message" five times is noise.
     */
    public static List<Thread> threads(String html) {
        List<Thread> out = new ArrayList<>();
        if (html == null || html.isEmpty()) return out;

        Set<String> seen = new LinkedHashSet<>();
        Matcher href = THREAD_HREF.matcher(html);
        while (href.find() && out.size() < 4) {
            String id = href.group(1);
            if (!seen.add(id)) continue;

            // The row's own text: from the end of the anchor tag to its closing tag.
            int open = html.indexOf('>', href.end());
            if (open < 0) continue;
            int close = html.indexOf("</a>", open);
            if (close < 0 || close - open > 4000) continue;
            String inner = html.substring(open + 1, close);

            String text = strip(inner);
            if (text.isEmpty()) continue;

            String name = firstSpanText(inner);
            if (name.isEmpty()) name = beforeSeparator(text);
            String snippet = text;
            if (!name.isEmpty() && text.startsWith(name)) {
                snippet = text.substring(name.length()).trim();
            }
            snippet = trimSeparators(snippet);
            name = trimSeparators(name);
            if (name.isEmpty() && snippet.isEmpty()) continue;

            // A group chat row stacks sender names first; one is enough for a line.
            if (name.length() > 60) name = name.substring(0, 60).trim();
            if (snippet.length() > 160) snippet = snippet.substring(0, 160).trim();
            out.add(new Thread(id, name, snippet));
        }
        return out;
    }

    /**
     * The names the notifications page says called, newest first.
     *
     * <p>Facebook's mobile notifications do carry "X called you" and "Missed call
     * from X" rows, and that row is the only call signal a page poll can see: a
     * ringing call happens inside Messenger, not in a page. So this is what a
     * full-screen alert can honestly be built on.
     *
     * <p>Read row by row, because the phrase alone is not a name: the text before it
     * in the same row is the caller, and the text before that is other rows.
     */
    public static List<String> callers(String html) {
        List<String> out = new ArrayList<>();
        if (html == null || html.isEmpty()) return out;

        Set<String> seen = new LinkedHashSet<>();
        Matcher href = Pattern.compile("href=\"[^\"]*/(?:notifications|messages)[^\"]*\"")
                .matcher(html);
        while (href.find() && out.size() < 3) {
            int open = html.indexOf('>', href.end());
            if (open < 0) continue;
            int close = html.indexOf("</a>", open);
            if (close < 0 || close - open > 4000) continue;

            String row = strip(html.substring(open + 1, close));
            Matcher call = CALL_WORDS.matcher(row);
            if (!call.find()) continue;

            String name = "";
            String lower = row.toLowerCase(Locale.ROOT);
            int from = lower.indexOf("call from ");
            if (from >= 0) {
                name = row.substring(from + "call from ".length());
            } else {
                name = row.substring(0, call.start());
            }
            name = trimSeparators(name).trim();
            if (name.length() > 60) name = name.substring(name.length() - 60).trim();
            if (name.isEmpty()) name = call.group(1);
            if (seen.add(name.toLowerCase(Locale.ROOT))) out.add(name);
        }
        return out;
    }

    /**
     * The page's visible text, with tags removed.
     *
     * <p>Deliberately a small scanner rather than a parser: a regex that strips
     * {@code <[^>]*>} once leaves half a tag behind when Facebook ships a broken
     * one, and the leftovers then read as a sender's name.
     */
    static String strip(String html) {
        if (html == null) return "";
        StringBuilder out = new StringBuilder(html.length() / 3 + 16);
        boolean tag = false;
        for (int i = 0; i < html.length(); i++) {
            char c = html.charAt(i);
            if (tag) {
                if (c == '>') {
                    tag = false;
                    // Every tag is a word boundary: without this, two spans become
                    // "Ruhi Çenetare you coming", and the preview is the name.
                    if (out.length() > 0 && out.charAt(out.length() - 1) != ' ') out.append(' ');
                }
                continue;
            }
            if (c == '<') {
                tag = true;
                continue;
            }
            if (c == '&') {
                int semi = html.indexOf(';', i);
                if (semi > i && semi - i <= 8) {
                    String entity = html.substring(i + 1, semi);
                    out.append(entity.equalsIgnoreCase("amp") ? "&"
                            : entity.equalsIgnoreCase("nbsp") ? " "
                            : entity.equalsIgnoreCase("quot") ? "\""
                            : entity.equalsIgnoreCase("#39") || entity.equalsIgnoreCase("apos") ? "'"
                            : " ");
                    i = semi;
                    continue;
                }
            }
            out.append(c);
        }
        return out.toString().replaceAll("[ \\t\\r\\n]+", " ").trim();
    }

    /** The text of the row's first span, which is where the sender's name sits. */
    private static String firstSpanText(String inner) {
        int open = inner.indexOf("<span");
        if (open < 0) return "";
        int start = inner.indexOf('>', open);
        if (start < 0) return "";
        int end = inner.indexOf("</span>", start);
        if (end < 0 || end - start > 200) return "";
        return trimSeparators(strip(inner.substring(start + 1, end)));
    }

    /** Text before the first separator Facebook puts between a name and a preview. */
    private static String beforeSeparator(String text) {
        int cut = text.length();
        for (String separator : new String[]{" · ", " | ", " — ", " – ", ": "}) {
            int at = text.indexOf(separator);
            if (at > 0 && at < cut) cut = at;
        }
        String head = text.substring(0, cut).trim();
        return head.length() > 60 ? "" : head;
    }

    /** Drops stray separators and a trailing relative time. */
    private static String trimSeparators(String text) {
        String out = text == null ? "" : text.trim();
        while (out.startsWith("·") || out.startsWith("|") || out.startsWith("-")) {
            out = out.substring(1).trim();
        }
        out = TIME.matcher(out).replaceAll("").trim();
        while (out.endsWith("·") || out.endsWith("|")) {
            out = out.substring(0, out.length() - 1).trim();
        }
        return out;
    }
}
