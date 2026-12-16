package com.zahidiubat.zbook;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

import android.content.Intent;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

/**
 * The one test this app cannot ship without: it starts.
 *
 * <p>The previous build in this repository installed and closed immediately, and
 * nobody noticed until it was on a phone. This launches the real activity on a
 * real emulator, waits for the first frame, and fails if the activity has finished
 * or thrown by then.
 *
 * <p>It used ActivityScenario, which lives in androidx.test:core — a Kotlin
 * dependency that pulls coroutines and Guava and was, on a shared CI runner, the
 * thing Maven Central answered with HTTP 429. A launch, a sleep and an assertion do
 * not need any of it.
 */
public class LaunchSmokeTest {

    @Test
    public void launchesAndSurvivesTheFirstFrames() throws Exception {
        Intent intent = new Intent(
                InstrumentationRegistry.getInstrumentation().getTargetContext(),
                MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        // No Facebook, no network: this test asks whether the activity survives its
        // first frames, and a page loaded off the internet answers a different
        // question — one that also leaves a renderer behind for the tests after it.
        intent.putExtra(MainActivity.EXTRA_BLANK, true);
        MainActivity activity = (MainActivity) InstrumentationRegistry.getInstrumentation()
                .startActivitySync(intent);
        try {
            // Give the WebView time to be created, attach and start loading. A
            // crash inside onCreate or a renderer failure would surface here.
            Thread.sleep(4000);
            assertNotNull("activity is null", activity);
            assertFalse("activity finished on its own — it crashed", activity.isFinishing());
            assertFalse("activity was destroyed on its own", activity.isDestroyed());
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(activity::finish);
        }
    }
}
