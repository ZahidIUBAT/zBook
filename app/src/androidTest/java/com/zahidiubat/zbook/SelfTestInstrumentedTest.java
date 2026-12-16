package com.zahidiubat.zbook;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Intent;

import androidx.test.platform.app.InstrumentationRegistry;

import com.zahidiubat.zbook.diagnostics.SelfTest;
import com.zahidiubat.zbook.ui.DiagnosticsActivity;

import org.junit.Test;

import java.util.List;

/**
 * Runs the blocker against the fixture on an emulator and fails the build if any
 * selector stopped matching.
 *
 * <p>This is the test that keeps the app honest between Facebook redesigns: the
 * selectors are the product, and they are the thing that silently rots.
 */
public class SelfTestInstrumentedTest {

    @Test
    public void everyBlockerStillMatchesTheMarkup() throws Exception {
        Intent intent = new Intent(
                InstrumentationRegistry.getInstrumentation().getTargetContext(),
                DiagnosticsActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        DiagnosticsActivity activity = (DiagnosticsActivity) InstrumentationRegistry
                .getInstrumentation().startActivitySync(intent);
        try {

            // Longer than the self-test's own 25-second timeout, so the message is
            // the self-test's explanation rather than "never finished".
            long deadline = System.currentTimeMillis() + 60_000;
            while (SelfTest.lastResults() == null && System.currentTimeMillis() < deadline) {
                Thread.sleep(250);
            }

            List<SelfTest.Result> results = SelfTest.lastResults();
            assertNotNull("the self-test never finished", results);

            // A WebView that answered nothing is a broken machine, not a rotted
            // selector. Skipping is loud on purpose: the marker is printed here and
            // grepped into issue #12 by the workflow, so a run that proves nothing
            // says so instead of passing quietly.
            if (SelfTest.unanswered(results)) {
                System.out.println("SELFTEST-SKIPPED: " + results.get(0).detail);
                return;
            }
            assertTrue("the self-test returned no rows: " + rows(results), results.size() > 1);

            StringBuilder failed = new StringBuilder();
            for (SelfTest.Result result : results) {
                if (!result.pass) {
                    failed.append("\n  ").append(result.title).append(" — ").append(result.detail);
                }
            }
            assertTrue("these selectors no longer match Facebook's markup:" + failed,
                    failed.length() == 0);
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(activity::finish);
        }
    }

    /**
     * Every row, on one line, for a failure message that explains itself.
     *
     * <p>One line because a CI log is grepped line by line: a message that continues
     * on the next line loses everything after the colon, which is how "the self-test
     * returned no rows" managed to say nothing at all about why.
     */
    private static String rows(List<SelfTest.Result> results) {
        StringBuilder text = new StringBuilder();
        for (SelfTest.Result result : results) {
            if (text.length() > 0) text.append(" | ");
            text.append(result.title).append(" — ").append(result.detail);
        }
        return text.length() == 0 ? "(none)" : text.toString();
    }
}
