package com.zahidiubat.zbook.web;

import android.net.Uri;
import android.webkit.PermissionRequest;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The rule that decides whether a page may hold the camera and the microphone.
 *
 * <p>Two conditions, both required:
 * <ol>
 *   <li>the origin is https on a Facebook or Messenger host — a page on any other
 *       site (an ad frame, an embedded article, a wb:// URL somebody pasted) gets
 *       nothing, even though it is the same WebView;</li>
 *   <li>the request is for audio or video capture only. Protected media, MIDI and
 *       anything else the browser can ask for is refused.</li>
 * </ol>
 *
 * <p>The Android side is then checked separately: without {@code RECORD_AUDIO}
 * granted, granting the web permission only moves the failure.
 */
public final class MediaPermissions {

    private MediaPermissions() {
    }

    public static boolean isCallableOrigin(Uri origin) {
        if (origin == null) return false;
        String scheme = origin.getScheme();
        if (scheme == null || !scheme.toLowerCase(Locale.ROOT).equals("https")) return false;
        return Urls.isCallableOrigin(origin.getHost());
    }

    /** The subset of {@code requested} this app is ever willing to hand over. */
    public static String[] allowedResources(String[] requested) {
        if (requested == null) return new String[0];
        List<String> allowed = new ArrayList<>();
        for (String resource : requested) {
            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)
                    || PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)) {
                allowed.add(resource);
            }
        }
        return allowed.toArray(new String[0]);
    }

    /** Android runtime permissions needed before those web resources work. */
    public static String[] androidPermissionsFor(String[] webResources) {
        Set<String> permissions = new LinkedHashSet<>();
        for (String resource : webResources) {
            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) {
                permissions.add(android.Manifest.permission.RECORD_AUDIO);
            } else if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)) {
                permissions.add(android.Manifest.permission.CAMERA);
            }
        }
        return permissions.toArray(new String[0]);
    }
}
