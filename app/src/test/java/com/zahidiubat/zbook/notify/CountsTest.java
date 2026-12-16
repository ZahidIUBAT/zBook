package com.zahidiubat.zbook.notify;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Plain JVM tests for the part of notification polling that decides things.
 *
 * <p>The interesting behaviour is not "did the request succeed" — that is I/O —
 * but "should the phone make a noise": a rise notifies, the same count does not,
 * reading everything clears, and the first check after installing is silent.
 */
public class CountsTest {

    @Test
    public void aTabWithoutABadgeIsPresentAndCountsZero() {
        String html = "<div role=\"tablist\">"
                + "<div role=\"tab\" aria-label=\"messages\">Messages</div>"
                + "<div role=\"tab\" aria-label=\"notifications, 2 new, 2 of 6\">Alerts</div>"
                + "</div>";
        java.util.Set<Counts.Kind> present = Counts.tabsPresent(html);
        assertTrue(present.contains(Counts.Kind.MESSAGES));
        assertTrue(present.contains(Counts.Kind.NOTIFICATIONS));
        // Not on the page at all: unknown, not zero.
        assertFalse(present.contains(Counts.Kind.FRIENDS));
        assertEquals(Integer.valueOf(2), Counts.parse(html).get(Counts.Kind.NOTIFICATIONS));
        assertFalse(Counts.parse(html).containsKey(Counts.Kind.MESSAGES));
    }

    @Test
    public void aLoginPageHasNoTabs() {
        assertTrue(Counts.tabsPresent("<html><body>Log in to Facebook</body></html>").isEmpty());
        assertTrue(Counts.tabsPresent(null).isEmpty());
    }

    // Shaped like the tab bar of m.facebook.com: an aria-label per tab, the
    // unread part present only when there is something unread, and bidi marks
    // around the label.
    private static final String TAB_BAR = "<div role=\"tablist\">"
            + "<div role=\"tab\" aria-label=\"\u200Ehome, 1 of 6\">Home</div>"
            + "<div role=\"tab\" aria-label=\"\u200Emessages, 2 new, 3 of 6\">Messages</div>"
            + "<div role=\"tab\" aria-label=\"\u200Fnotifications, 1 new, 2 of 5\">Notifications</div>"
            + "<div role=\"tab\" aria-label=\"\u200Efriends, 15 of 20\">Friends</div>"
            + "<div role=\"tab\" aria-label=\"\u200Emenu, 6 of 6\">Menu</div>"
            + "</div>";

    @Test
    public void parsesTheUnreadCountOfEachTab() {
        Map<Counts.Kind, Integer> counts = Counts.parse(TAB_BAR);

        assertEquals(Integer.valueOf(2), counts.get(Counts.Kind.MESSAGES));
        assertEquals(Integer.valueOf(1), counts.get(Counts.Kind.NOTIFICATIONS));
        // A tab without "N new" has nothing unread — and no entry, so it is not
        // reported as a zero that would clear an alert.
        assertFalse(counts.containsKey(Counts.Kind.FRIENDS));
    }

    @Test
    public void understandsThousandsSeparators() {
        String html = "<div role=\"tablist\"><div role=\"tab\" "
                + "aria-label=\"messages, 1,234 new, 1,234 of 1,300\"></div></div>";
        assertEquals(Integer.valueOf(1234), Counts.parse(html).get(Counts.Kind.MESSAGES));
    }

    @Test
    public void aPageWithoutCountsYieldsNothing() {
        assertTrue(Counts.parse("<html><body>Log in to continue</body></html>").isEmpty());
        assertTrue(Counts.parse("").isEmpty());
        assertTrue(Counts.parse(null).isEmpty());
    }

    @Test
    public void aLoginWallIsNotAQuietFeed() {
        // The distinction that keeps alerts from being cleared by an error page.
        assertFalse(Counts.looksLikeMobileSite("<html>Log in to continue</html>"));
        assertTrue(Counts.looksLikeMobileSite(TAB_BAR));
    }

    @Test
    public void aRiseNotifies() {
        Map<Counts.Kind, Counts.Action> actions = Counts.decide(
                counts(2, 1, 0), counts(5, 1, 0), true);

        assertEquals(Counts.Action.NOTIFY, actions.get(Counts.Kind.MESSAGES));
        assertEquals(Counts.Action.NOTHING, actions.get(Counts.Kind.NOTIFICATIONS));
    }

    @Test
    public void theFirstCheckAfterInstallingIsSilent() {
        Map<Counts.Kind, Counts.Action> actions = Counts.decide(
                Collections.emptyMap(), counts(47, 9, 3), false);

        for (Counts.Action action : actions.values()) {
            assertEquals(Counts.Action.NOTHING, action);
        }
    }

    @Test
    public void readingEverythingClearsTheAlert() {
        Map<Counts.Kind, Counts.Action> actions = Counts.decide(
                counts(3, 0, 0), counts(0, 0, 0), true);

        assertEquals(Counts.Action.CLEAR, actions.get(Counts.Kind.MESSAGES));
        assertEquals(Counts.Action.NOTHING, actions.get(Counts.Kind.NOTIFICATIONS));
    }

    @Test
    public void aDropThatIsNotToZeroDoesNotClear() {
        // Facebook's counters go down when a message is read on another device;
        // the alert should stay until there is nothing left to read.
        Map<Counts.Kind, Counts.Action> actions = Counts.decide(counts(5, 0, 0), counts(2, 0, 0), true);
        assertEquals(Counts.Action.NOTHING, actions.get(Counts.Kind.MESSAGES));
    }

    @Test
    public void describesAnAlert() {
        assertEquals("3 new notifications", Counts.describe(Counts.Kind.NOTIFICATIONS, 3));
    }

    private static Map<Counts.Kind, Integer> counts(int messages, int notifications, int friends) {
        Map<Counts.Kind, Integer> map = new EnumMap<>(Counts.Kind.class);
        map.put(Counts.Kind.MESSAGES, messages);
        map.put(Counts.Kind.NOTIFICATIONS, notifications);
        map.put(Counts.Kind.FRIENDS, friends);
        return map;
    }

    @Test
    public void evidenceNamesTheLabelsAParserCouldNotUse() {
        String html = "<div role=\"tablist\">"
                + "<div role=\"tab\" aria-label=\"messages, 3 new\">Messages</div>"
                + "<div role=\"tab\" aria-label=\"notifications\">Alerts</div>"
                + "<div role=\"tab\" aria-label=\"menu\">Menu</div></div>";
        String evidence = Counts.evidence(html);
        assertTrue("should say the page is a shell: " + evidence, evidence.contains("tablist yes"));
        assertTrue("should quote the counters it saw: " + evidence,
                evidence.contains("messages, 3 new"));
        assertTrue("should quote the tabs without counters: " + evidence,
                evidence.contains("notifications"));
        assertTrue("should count bytes: " + evidence, evidence.contains(" bytes"));
    }

    @Test
    public void evidenceOnAnEmptyPageSaysSo() {
        assertEquals("an empty page", Counts.evidence(""));
        assertEquals("an empty page", Counts.evidence(null));
    }

    @Test
    public void evidenceKeepsTheBidiMarksOut() {
        String html = "\u200F<div role=\"tablist\">"
                + "<div role=\"tab\" aria-label=\"messages, 2 new\"></div></div>";
        String evidence = Counts.evidence(html);
        assertTrue("a label must not begin with a bidi mark: [" + evidence + "]",
                evidence.contains("labels: messages, 2 new"));
    }
}
