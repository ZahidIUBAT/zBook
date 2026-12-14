package com.zahidiubat.zbook;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.pm.ServiceInfo;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.zahidiubat.zbook.media.BackgroundAudio;

import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Picture-in-picture and background audio live in the manifest, and both fail
 * silently when they do not: the window simply never opens, or the audio stops
 * the moment the screen locks. Nothing in the Java code can notice that, so the
 * test asks the installed package what it actually declares.
 */
@RunWith(AndroidJUnit4.class)
public class PlaybackDeclaredTest {

    private static Context context() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    @Test
    public void theMainActivitySupportsPictureInPicture() throws Exception {
        ActivityInfo info = context().getPackageManager()
                .getActivityInfo(new ComponentName(context(), MainActivity.class), 0);

        assertTrue("android:supportsPictureInPicture is missing from MainActivity",
                info.supportsPictureInPicture);
    }

    @Test
    public void backgroundAudioIsDeclaredAsMediaPlayback() throws Exception {
        ServiceInfo info = context().getPackageManager()
                .getServiceInfo(new ComponentName(context(), BackgroundAudio.class), 0);

        assertEquals("BackgroundAudio must be a mediaPlayback foreground service",
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK, info.getForegroundServiceType());
    }
}
