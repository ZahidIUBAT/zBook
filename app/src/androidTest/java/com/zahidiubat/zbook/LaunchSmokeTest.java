package com.zahidiubat.zbook;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * The one test this app cannot ship without: it starts.
 *
 * <p>The previous build in this repository installed and closed immediately, and
 * nobody noticed until it was on a phone. This launches the real activity on a
 * real emulator, waits for the first frame, and fails if the activity has
 * finished or thrown by then.
 */
@RunWith(AndroidJUnit4.class)
public class LaunchSmokeTest {

    @Test
    public void launchesAndSurvivesTheFirstFrames() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            // Give the WebView time to be created, attach and start loading. A
            // crash inside onCreate or a renderer failure would surface here.
            Thread.sleep(4000);

            scenario.onActivity(activity -> {
                assertNotNull("activity is null", activity);
                assertFalse("activity finished on its own — it crashed", activity.isFinishing());
                assertFalse("activity was destroyed on its own", activity.isDestroyed());
            });
        }
    }
}
