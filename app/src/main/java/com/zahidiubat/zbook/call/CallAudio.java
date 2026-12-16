package com.zahidiubat.zbook.call;

import android.content.Context;
import android.media.AudioManager;
import android.util.Log;

/**
 * Audio routing for a Messenger call.
 *
 * <p>A WebView plays its audio as media by default, which means the call comes
 * out of the loudspeaker at full volume and the microphone keeps picking up
 * everything in the room. Putting the {@link AudioManager} into
 * {@code MODE_IN_COMMUNICATION} is what makes the platform treat it as a call,
 * so the earpiece is used, the platform's echo canceller is applied, and a
 * Bluetooth headset or wired headset is routed automatically.
 */
public final class CallAudio {

    private static final String TAG = "zBook/CallAudio";
    private static AudioManager audio;

    private CallAudio() {
    }

    private static AudioManager manager(Context context) {
        if (audio == null) audio = (AudioManager) context.getApplicationContext()
                .getSystemService(Context.AUDIO_SERVICE);
        return audio;
    }

    public static void begin(Context context) {
        AudioManager am = manager(context);
        if (am == null) return;
        try {
            am.setMode(AudioManager.MODE_IN_COMMUNICATION);
            // Video calls open on the loudspeaker, like every messenger does; the
            // call bar has a switch that moves it to the earpiece.
            am.setSpeakerphoneOn(true);
        } catch (RuntimeException error) {
            Log.w(TAG, "could not switch the audio route to communication", error);
        }
    }

    public static void setSpeaker(Context context, boolean speaker) {
        AudioManager am = manager(context);
        if (am == null) return;
        try {
            am.setSpeakerphoneOn(speaker);
        } catch (RuntimeException error) {
            Log.w(TAG, "could not change the speaker state", error);
        }
    }

    public static boolean isSpeaker(Context context) {
        AudioManager am = manager(context);
        return am != null && am.isSpeakerphoneOn();
    }

    public static void end(Context context) {
        AudioManager am = manager(context);
        if (am == null) return;
        try {
            am.setSpeakerphoneOn(false);
            am.setMode(AudioManager.MODE_NORMAL);
        } catch (RuntimeException error) {
            Log.w(TAG, "could not restore the audio mode", error);
        }
    }
}
