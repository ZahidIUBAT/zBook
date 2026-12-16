package com.zahidiubat.zbook.notify;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

/**
 * The message and call reading, against markup shaped like Facebook's mobile pages.
 *
 * <p>Nobody can run a phone in CI, and the pages themselves change, so the contract
 * these tests hold is the one that matters: a row with a name and a preview becomes
 * a name and a preview, a row with neither becomes nothing at all, and no input
 * throws. When a redesign breaks the selectors, the app must fall back to its count
 * — not to an exception in a background job.
 */
public class InboxTest {

    private static final String MESSAGES =
            "<div class=\"_1t2\">"
            + "<a href=\"/messages/thread/100012345678901/?refid=11\">"
            + "<span class=\"_52us\">Ruhi Çenet</span>"
            + "<span class=\"_52uu\">are you coming tomorrow?</span>"
            + "<span class=\"_52ut\">2h</span></a></div>"
            + "<div class=\"_1t2\">"
            + "<a href=\"/messages/read/?tid=7700123456789&amp;refid=13\">"
            + "<span>Adam</span>"
            + "<span>sent a photo</span>"
            + "<span>Yesterday</span></a></div>";

    @Test
    public void aRowBecomesANameAndTheWords() {
        List<Inbox.Thread> threads = Inbox.threads(MESSAGES);

        assertEquals(2, threads.size());
        assertEquals("Ruhi Çenet", threads.get(0).name);
        assertEquals("are you coming tomorrow?", threads.get(0).snippet);
        assertEquals("100012345678901", threads.get(0).id);
        assertEquals("Ruhi Çenet: are you coming tomorrow?", threads.get(0).line());
    }

    @Test
    public void theSecondShapeOfThreadLinkIsReadToo() {
        List<Inbox.Thread> threads = Inbox.threads(MESSAGES);

        assertEquals("Adam", threads.get(1).name);
        assertEquals("sent a photo", threads.get(1).snippet);
        assertTrue(threads.get(1).url().endsWith("/messages/thread/7700123456789/"));
    }

    @Test
    public void aThreadWithoutANameOrWordsIsSkipped() {
        String empty = "<a href=\"/messages/thread/100012345678901/\"><span></span></a>";
        assertTrue(Inbox.threads(empty).isEmpty());
    }

    @Test
    public void theSameConversationIsNotListedTwice() {
        String twice = "<a href=\"/messages/thread/100012345678901/\"><span>A</span>"
                + "<span>hello</span></a>"
                + "<a href=\"/messages/thread/100012345678901/\"><span>A</span>"
                + "<span>hello</span></a>";
        assertEquals(1, Inbox.threads(twice).size());
    }

    @Test
    public void nothingToReadIsNotAnError() {
        assertTrue(Inbox.threads(null).isEmpty());
        assertTrue(Inbox.threads("").isEmpty());
        assertTrue(Inbox.threads("<html><body>Sign in to Facebook</body></html>").isEmpty());
        assertTrue(Inbox.callers("<html><body>Sign in</body></html>").isEmpty());
        assertTrue(Inbox.callers("<a href=\"/notifications/\"><span>liked your post</span></a>")
                .isEmpty());
    }

    @Test
    public void aCallerIsTheTextBeforeThePhraseInTheSameRow() {
        String calls = "<a href=\"/notifications/?id=1\">"
                + "<span>Ruhi Çenet called you.</span><span>2h</span></a>"
                + "<a href=\"/notifications/?id=2\">Missed call from Adam</a>"
                + "<a href=\"/notifications/?id=3\"><span>Someone liked your photo</span></a>";

        List<String> callers = Inbox.callers(calls);

        assertEquals(2, callers.size());
        assertEquals("Ruhi Çenet", callers.get(0));
        assertEquals("Adam", callers.get(1));
        assertFalse(callers.contains("Someone liked your photo"));
    }

    @Test
    public void textIsStrippedWithWordBoundariesAndEntities() {
        assertEquals("Billy & the kids",
                Inbox.strip("<div><span>Billy</span><span>&amp;</span><span>the</span>"
                        + "<span>kids</span></div>"));
        assertEquals("", Inbox.strip("<div></div>"));
        assertEquals("", Inbox.strip(null));
    }

    @Test
    public void theTestThreadOpensTheInboxRatherThanANumberZero() {
        assertEquals(Inbox.MESSAGES_PAGE, Inbox.sample().url());
        assertTrue(Inbox.sample().line().contains("zBook"));
    }
}
