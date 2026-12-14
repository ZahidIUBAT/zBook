package com.zahidiubat.zbook;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.zahidiubat.zbook.diagnostics.SelfTest;
import com.zahidiubat.zbook.ui.DiagnosticsActivity;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;

/**
 * Runs the blocker against the fixture on an emulator and fails the build if any
 * selector stopped matching.
 *
 * <p>This is the test that keeps the app honest between Facebook redesigns: the
 * selectors are the product, and they are the thing that silently rots.
 */
@RunWith(AndroidJUnit4.class)
public class SelfTestInstrumentedTest {

    @Test
    public void everyBlockerStillMatchesTheMarkup() throws Exception {
        try (ActivityScenario<DiagnosticsActivity> scenario =
                     ActivityScenario.launch(DiagnosticsActivity.class)) {

            long deadline = System.currentTimeMillis() + 30_000;
            while (SelfTest.lastResults() == null && System.currentTimeMillis() < deadline) {
                Thread.sleep(250);
            }

            List<SelfTest.Result> results = SelfTest.lastResults();
            assertNotNull("the self-test never finished", results);
            assertTrue("the self-test returned no rows", results.size() > 1);

            StringBuilder failed = new StringBuilder();
            for (SelfTest.Result result : results) {
                if (!result.pass) {
                    failed.append("\n  ").append(result.title).append(" — ").append(result.detail);
                }
            }
            assertTrue("these selectors no longer match Facebook's markup:" + failed,
                    failed.length() == 0);
        }
    }
}
