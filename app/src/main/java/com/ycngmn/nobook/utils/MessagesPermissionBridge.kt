package com.ycngmn.nobook.utils

import android.Manifest
import android.content.pm.PackageManager
import android.webkit.PermissionRequest
import androidx.activity.ComponentActivity
import androidx.activity.registerForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

/**
 * Bridges a WebView's `onPermissionRequest` callback to Android's runtime
 * permission dialog. The WebView cannot prompt for camera/microphone itself;
 * without a WebChromeClient grant, `getUserMedia()` rejects with NotAllowedError.
 */
class MessagesPermissionBridge(private val activity: ComponentActivity) {

    private var pendingRequest: PermissionRequest? = null
    private var pendingAllowed: List<String> = emptyList()

    private val launcher = activity.registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val request = pendingRequest ?: return@registerForActivityResult
        val allowedResources = pendingAllowed
        pendingRequest = null
        pendingAllowed = emptyList()

        val granted = allowedResources.filter { resource ->
            val permission = androidPermissionFor(resource)
            result[permission] == true ||
                ContextCompat.checkSelfPermission(activity, permission) ==
                PackageManager.PERMISSION_GRANTED
        }
        if (granted.isEmpty()) {
            request.deny()
        } else {
            request.grant(granted.toTypedArray())
        }
    }

    /**
     * Handles a request. Returns false when the request is not for Facebook's
     * own HTTPS pages or asks for something other than camera/microphone; the
     * caller should then deny it.
     */
    fun handle(request: PermissionRequest): Boolean {
        val allowed = webMediaGrant(request.origin.toString(), request.resources) ?: return false
        val needed = allowed.map { androidPermissionFor(it) }.distinct()
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(activity, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            request.grant(allowed.toTypedArray())
            return true
        }
        pendingRequest = request
        pendingAllowed = allowed
        runCatching { launcher.launch(missing.toTypedArray()) }
        return true
    }
}
