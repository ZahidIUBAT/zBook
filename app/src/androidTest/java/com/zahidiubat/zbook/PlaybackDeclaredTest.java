package com.zahidiubat.zbook;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ServiceInfo;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.zahidiubat.zbook.media.BackgroundAudio;
import com.zahidiubat.zbook.web.Playback;

import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Background audio is declared entirely in the manifest, and a wrong declaration
 * fails in the quietest possible way: the service starts, the system refuses to
 * treat it as media playback, and HyperOS kills the audio the moment the screen
 * locks. Nothing in the Java code can notice, so this asks the installed package.
 *
 * <p>Picture-in-picture cannot be checked the same way — the flag behind
 * {@code supportsPictureInPicture} is not public API — so it is asserted on the
 * merged manifest in the build workflow instead.
 */
@RunWith(AndroidJUnit4.class)
public class PlaybackDeclaredTest {

    private static Context context() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    @Test
    public void backgroundAudioIsDeclaredAsMediaPlayback() throws Exception {
        ServiceInfo info = context().getPackageManager()
                .getServiceInfo(new ComponentName(context(), BackgroundAudio.class), 0);

        assertEquals("BackgroundAudio must be a mediaPlayback foreground service",
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK, info.getForegroundServiceType());
    }

    /**
     * The wiring between the page's events and the app's decisions: the bridge
     * reports, the state flips, and the activity's listener hears about it.
     */
    @Test
    public void playbackStateFollowsThePage() {
        Playback.report(false);
        assertFalse(Playback.isPlaying());

        Playback.report(true);
        assertTrue(Playback.isPlaying());

        // Leave the shared static state as it was found.
        Playback.report(false);
        assertFalse(Playback.isPlaying());
    }
}
