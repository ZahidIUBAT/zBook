package com.zahidiubat.zbook;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;

import com.zahidiubat.zbook.call.CallAudio;
import com.zahidiubat.zbook.call.CallService;
import com.zahidiubat.zbook.data.Feature;
import com.zahidiubat.zbook.data.Prefs;
import com.zahidiubat.zbook.notify.Poll;
import com.zahidiubat.zbook.ui.SettingsActivity;
import com.zahidiubat.zbook.ui.Ui;
import com.zahidiubat.zbook.web.Host;
import com.zahidiubat.zbook.web.Injector;
import com.zahidiubat.zbook.web.Net;
import com.zahidiubat.zbook.web.Urls;
import com.zahidiubat.zbook.web.ZChromeClient;
import com.zahidiubat.zbook.web.ZWebView;
import com.zahidiubat.zbook.web.ZWebViewClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The entire shell: one WebView for Facebook, and two optional layers — Messages
 * and a call window — that share the same clients.
 *
 * <p>Design rules that the code keeps to, because they are what a previous
 * version of this app got wrong:
 *
 * <ul>
 *   <li>Nothing is created in a way that can throw before the first frame. The
 *       WebView is built by {@link ZWebView#create} after the content view
 *       exists, and a dead renderer is replaced instead of killing the app.</li>
 *   <li>Settings are read once into {@link Prefs}; a change recreates the
 *       WebView, because the blocking script is registered per document and a
 *       reload alone would run the old flags again.</li>
 *   <li>Back does the obvious thing: fullscreen → layer → page history → leave.</li>
 * </ul>
 */
public final class MainActivity extends Activity implements Host {

    private static final String TAG = "zBook/Main";
    private static final String HOME_MOBILE = "https://m.facebook.com/";
    private static final String HOME_DESKTOP = "https://www.facebook.com/";
    private static final String MESSAGES_URL = "https://www.facebook.com/messages/";

    private static final int REQ_FILE = 4101;
    private static final int REQ_WEB_PERMISSION = 4102;
    private static final int REQ_NOTIFICATIONS = 4103;

    /** Extra a poll's notification uses to say which page to open. */
    public static final String EXTRA_OPEN_URL = "zbook_open_url";

    private Prefs prefs;
    private FrameLayout root;
    private FrameLayout pageHost;
    private ZWebView web;
    private ProgressBar progress;
    private View errorView;

    private Dialog layer;
    private ZWebView layerWeb;
    private boolean layerIsCall;
    private boolean callActive;

    private FrameLayout fullscreenHost;
    private View fullscreenView;
    private WebChromeClient.CustomViewCallback fullscreenCallback;

    private PermissionRequest pendingPermission;
    private String[] pendingWebResources;
    private ValueCallback<Uri[]> pendingFileCallback;

    private boolean desktop;
    private Map<String, Boolean> flagsSnapshot;

    // ---------------------------------------------------------------- lifecycle

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = new Prefs(this);
        Net.load(this);
        Net.setEnabled(prefs.feature(Feature.NETWORK_BLOCK));
        desktop = prefs.get(Prefs.DESKTOP_MODE, false);
        flagsSnapshot = prefs.allFeatures();

        buildUi();
        installWebView(null);
        registerBackCallback();

        // Notification polling: a job the system runs, plus a one-time ask for the
        // permission Android 13+ needs before any of it can be seen.
        Poll.schedule(this, prefs.get(Prefs.NOTIF_POLL, true));
        ensureNotificationPermissionOnce();

        Intent intent = getIntent();
        if (intent != null && (intent.getData() != null
                || intent.getStringExtra(EXTRA_OPEN_URL) != null)) {
            loadIntent(intent);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent != null) loadIntent(intent);
    }

    private void loadIntent(Intent intent) {
        String fromNotification = intent.getStringExtra(EXTRA_OPEN_URL);
        if (fromNotification != null && web != null) {
            web.loadUrl(fromNotification);
            return;
        }
        Uri data = intent.getData();
        if (data == null) return;
        String url = data.toString();
        String https = Urls.fbSchemeToHttps(url);
        if (https != null) url = https;
        if (url.toLowerCase(Locale.ROOT).contains("/messages")) {
            openMessages();
            return;
        }
        if (web != null) web.loadUrl(url);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // No alerts while the counts are on screen.
        Poll.appVisible = true;
        if (web != null) web.onResume();
        if (settingsChanged()) applySettings();
    }

    @Override
    protected void onPause() {
        super.onPause();
        Poll.appVisible = false;
        // Pausing the WebView stops its media; a call must not stop when the
        // screen turns off, and the foreground service is what keeps it legal.
        if (web != null && !callActive) web.onPause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        closeLayer();
        if (web != null) {
            pageHost.removeView(web);
            web.destroy();
            web = null;
        }
    }

    private boolean settingsChanged() {
        boolean desktopNow = prefs.get(Prefs.DESKTOP_MODE, false);
        Map<String, Boolean> flagsNow = prefs.allFeatures();
        if (desktopNow != desktop || !flagsNow.equals(flagsSnapshot)) {
            desktop = desktopNow;
            flagsSnapshot = flagsNow;
            return true;
        }
        return false;
    }

    private void applySettings() {
        Net.setEnabled(prefs.feature(Feature.NETWORK_BLOCK));
        String url = web != null ? web.getUrl() : null;
        installWebView(url);
    }

    // --------------------------------------------------------------------- UI

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);

        pageHost = new FrameLayout(this);
        root.addView(pageHost, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal, 0);
        progress.setMax(100);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        FrameLayout.LayoutParams progressParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 3));
        progressParams.gravity = Gravity.TOP;
        root.addView(progress, progressParams);

        TextView menu = Ui.floatingButton(this, "⋯");
        FrameLayout.LayoutParams menuParams = new FrameLayout.LayoutParams(
                Ui.dp(this, 46), Ui.dp(this, 46));
        menuParams.gravity = Gravity.BOTTOM | Gravity.END;
        menuParams.setMargins(0, 0, Ui.dp(this, 16), Ui.dp(this, 24));
        menu.setOnClickListener(this::showMenu);
        root.addView(menu, menuParams);

        setContentView(root);
    }

    private void showMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 1, 0, R.string.messages);
        menu.getMenu().add(0, 2, 1, R.string.reload);
        menu.getMenu().add(0, 3, 2, desktop ? R.string.desktop_mode_on : R.string.desktop_mode_off);
        menu.getMenu().add(0, 4, 3, R.string.settings);
        menu.getMenu().add(0, 5, 4, "Diagnostics");
        menu.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1:
                    openMessages();
                    return true;
                case 2:
                    if (web != null) web.reload();
                    return true;
                case 3:
                    prefs.set(Prefs.DESKTOP_MODE, !desktop);
                    desktop = !desktop;
                    flagsSnapshot = prefs.allFeatures();
                    applySettings();
                    Toast.makeText(this,
                            desktop ? R.string.desktop_mode_on : R.string.desktop_mode_off,
                            Toast.LENGTH_SHORT).show();
                    return true;
                case 4:
                    startActivity(new Intent(this, SettingsActivity.class));
                    return true;
                case 5:
                    startActivity(new Intent(this, com.zahidiubat.zbook.ui.DiagnosticsActivity.class));
                    return true;
                default:
                    return false;
            }
        });
        menu.show();
    }

    // ---------------------------------------------------------------- WebView

    private void installWebView(String url) {
        if (web != null) {
            pageHost.removeView(web);
            web.destroy();
            web = null;
        }
        hideError();

        web = ZWebView.create(this, prefs, desktop);
        web.setWebViewClient(new ZWebViewClient(this));
        web.setWebChromeClient(new ZChromeClient(this) {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progress.setProgress(newProgress);
                progress.setVisibility(newProgress >= 100 ? View.INVISIBLE : View.VISIBLE);
            }
        });
        web.setDownloadListener((downloadUrl, userAgent, contentDisposition, mimeType, length) ->
                download(downloadUrl, userAgent, contentDisposition, mimeType, length));
        pageHost.addView(web);
        web.loadUrl(url != null ? url : (desktop ? HOME_DESKTOP : HOME_MOBILE));
    }

    // ------------------------------------------------------------------ layers

    @Override
    public void openMessages() {
        openLayer(MESSAGES_URL);
    }

    @Override
    public void openCallWindow(ZWebView child) {
        openLayerWith(child);
    }

    private void openLayer(String url) {
        if (layer != null) closeLayer();

        ZWebView view = ZWebView.create(this, prefs, true);
        view.setWebViewClient(new ZWebViewClient(this));
        view.setWebChromeClient(new ZChromeClient(this));
        openLayerWith(view);
        layerWeb.loadUrl(url);
    }

    private void openLayerWith(ZWebView view) {
        layerIsCall = false;
        callActive = false;

        Dialog dialog = new Dialog(this, R.style.Theme_ZBook_Layer);
        LinearLayout shell = Ui.column(this);
        shell.setBackgroundColor(Ui.BG);

        shell.addView(layerBar());

        FrameLayout body = new FrameLayout(this);
        body.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        shell.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        dialog.setContentView(shell);
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnDismissListener(d -> {
            if (layerWeb != null) {
                layerWeb.stopLoading();
                layerWeb.destroy();
                layerWeb = null;
            }
            if (callActive) endCallAudio();
        });

        layer = dialog;
        layerWeb = view;

        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            window.setBackgroundDrawable(new ColorDrawable(Ui.BG));
            if (prefs.get(Prefs.KEEP_SCREEN_ON_CALLS, true)) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            }
        }
    }

    /** The thin bar above a layer: title, speaker switch, close. */
    private View layerBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(Ui.SURFACE);
        bar.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));

        TextView title = Ui.text(this, getString(R.string.messages), 15, Ui.TEXT, true);
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView speaker = Ui.text(this, "Speaker", 13, Ui.ACCENT, false);
        speaker.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        speaker.setOnClickListener(v -> {
            boolean on = !CallAudio.isSpeaker(this);
            CallAudio.setSpeaker(this, on);
            ((TextView) v).setTextColor(on ? Ui.ACCENT : Ui.TEXT_DIM);
        });
        bar.addView(speaker);

        TextView messenger = Ui.text(this, "Messenger", 12.5f, Ui.TEXT_DIM, false);
        messenger.setPadding(Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10));
        messenger.setOnClickListener(v -> openExternal("https://m.me/"));
        bar.addView(messenger);

        TextView close = Ui.text(this, "✕", 20, Ui.TEXT_DIM, false);
        close.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6));
        close.setOnClickListener(v -> closeLayer());
        bar.addView(close);

        return bar;
    }

    private void closeLayer() {
        if (layer != null) {
            Dialog closing = layer;
            layer = null;
            closing.dismiss();
        }
    }

    // ------------------------------------------------------------------- calls

    /**
     * A layer counts as a call once it shows something that looks like a call
     * page. Starting the microphone service for every popup would be a battery
     * and privacy cost paid by people who just opened a photo.
     */
    private void maybeBeginCall(WebView view, String url) {
        if (callActive || url == null || view != layerWeb) return;
        String u = url.toLowerCase(Locale.ROOT);
        boolean looksLikeCall = u.contains("/call")
                || u.contains("videochat")
                || u.contains("/vc/")
                || u.contains("rtc")
                || u.contains("messenger.com/t/") && u.contains("call");
        if (!looksLikeCall) return;

        callActive = true;
        layerIsCall = true;
        CallAudio.begin(this);
        ensureNotificationPermission();
        CallService.start(this);
    }

    private void endCallAudio() {
        callActive = false;
        layerIsCall = false;
        CallAudio.end(this);
        CallService.stop(this);
    }

    private void ensureNotificationPermissionOnce() {
        if (!prefs.get(Prefs.NOTIF_POLL, true)) return;
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) return;
        if (prefs.get("asked_notifications", false)) return;
        prefs.set("asked_notifications", true);
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
    }

    private void ensureNotificationPermission() {
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
        }
    }

    // ------------------------------------------------------------ Host contract

    @Override
    public Prefs prefs() {
        return prefs;
    }

    @Override
    public void openExternal(String url) {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException error) {
            Toast.makeText(this, "Nothing on this phone can open that link", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onPageVisible(WebView view) {
        Injector.injectNow(view, prefs);
        maybeBeginCall(view, view.getUrl());
    }

    @Override
    public void handleWebPermission(PermissionRequest request, String[] webResources,
                                    String[] androidPermissions) {
        List<String> missing = new ArrayList<>();
        for (String permission : androidPermissions) {
            if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                missing.add(permission);
            }
        }
        if (missing.isEmpty()) {
            grant(request, webResources);
            return;
        }
        if (pendingPermission != null) {
            try {
                pendingPermission.deny();
            } catch (RuntimeException ignored) {
                // The earlier request may already be gone; nothing to do.
            }
        }
        pendingPermission = request;
        pendingWebResources = webResources;
        requestPermissions(missing.toArray(new String[0]), REQ_WEB_PERMISSION);
    }

    private void grant(PermissionRequest request, String[] resources) {
        try {
            request.grant(resources);
        } catch (RuntimeException error) {
            Log.w(TAG, "the page withdrew its permission request", error);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != REQ_WEB_PERMISSION) return;

        PermissionRequest request = pendingPermission;
        String[] resources = pendingWebResources;
        pendingPermission = null;
        pendingWebResources = null;
        if (request == null) return;

        boolean allGranted = true;
        for (int result : results) {
            if (result != PackageManager.PERMISSION_GRANTED) allGranted = false;
        }
        if (allGranted) {
            grant(request, resources);
        } else {
            try {
                request.deny();
            } catch (RuntimeException ignored) {
                // Same as above: a withdrawn request cannot be denied twice.
            }
            Toast.makeText(this, R.string.permission_mic, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void handleFileChooser(ValueCallback<Uri[]> callback, WebChromeClient.FileChooserParams params) {
        if (pendingFileCallback != null) {
            pendingFileCallback.onReceiveValue(null);
            pendingFileCallback = null;
        }
        pendingFileCallback = callback;

        Intent intent = null;
        try {
            intent = params.createIntent();
        } catch (RuntimeException error) {
            Log.w(TAG, "the file chooser intent could not be built", error);
        }
        if (intent == null) {
            intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
        }
        if (params.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        }
        try {
            startActivityForResult(intent, REQ_FILE);
        } catch (ActivityNotFoundException error) {
            pendingFileCallback = null;
            callback.onReceiveValue(null);
            Toast.makeText(this, "No file picker on this phone", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_FILE) return;

        ValueCallback<Uri[]> callback = pendingFileCallback;
        pendingFileCallback = null;
        if (callback == null) return;
        if (resultCode != RESULT_OK || data == null) {
            callback.onReceiveValue(null);
            return;
        }
        Uri[] uris = null;
        if (data.getClipData() != null) {
            int count = data.getClipData().getItemCount();
            uris = new Uri[count];
            for (int i = 0; i < count; i++) {
                uris[i] = data.getClipData().getItemAt(i).getUri();
            }
        } else if (data.getData() != null) {
            uris = new Uri[]{data.getData()};
        }
        callback.onReceiveValue(uris);
    }

    @Override
    public void enterFullscreen(View view, WebChromeClient.CustomViewCallback callback) {
        if (fullscreenView != null) {
            callback.onCustomViewHidden();
            return;
        }
        fullscreenView = view;
        fullscreenCallback = callback;

        fullscreenHost = new FrameLayout(this);
        fullscreenHost.setBackgroundColor(Color.BLACK);
        fullscreenHost.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(fullscreenHost, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        WindowInsetsController controller;
        if (root.getWindowInsetsController() != null) {
            controller = root.getWindowInsetsController();
            controller.hide(WindowInsets.Type.systemBars());
            controller.setSystemBarsBehavior(
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        }
    }

    @Override
    public void leaveFullscreen() {
        if (fullscreenHost == null) return;
        WindowInsetsController controller = root.getWindowInsetsController();
        if (controller != null) controller.show(WindowInsets.Type.systemBars());
        root.removeView(fullscreenHost);
        fullscreenHost = null;
        fullscreenView = null;
        if (fullscreenCallback != null) {
            fullscreenCallback.onCustomViewHidden();
            fullscreenCallback = null;
        }
    }

    @Override
    public void onRendererCrash() {
        Log.w(TAG, "WebView renderer died; rebuilding");
        String url = web != null ? web.getUrl() : null;
        installWebView(url);
        Toast.makeText(this, R.string.crashed_title, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onLoadError() {
        showError();
    }

    @Override
    public void download(String url, String userAgent, String contentDisposition,
                         String mimeType, long length) {
        if (url == null || url.startsWith("blob:") || url.startsWith("data:")) {
            Toast.makeText(this, "That video is played in the page, not downloaded",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        String fileName = URLUtil.guessFileName(url, contentDisposition, mimeType);
        DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
        request.setMimeType(mimeType);
        request.addRequestHeader("Cookie", CookieManager.getInstance().getCookie(url));
        request.setNotificationVisibility(
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);
        DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        if (manager == null) return;
        manager.enqueue(request);
        Toast.makeText(this, "Downloading " + fileName, Toast.LENGTH_SHORT).show();
    }

    // -------------------------------------------------------------- error view

    private void showError() {
        if (errorView != null) return;
        LinearLayout box = Ui.column(this);
        box.setBackgroundColor(Ui.BG);
        box.setGravity(Gravity.CENTER);
        box.setPadding(Ui.dp(this, 32), Ui.dp(this, 32), Ui.dp(this, 32), Ui.dp(this, 32));

        TextView title = Ui.text(this, getString(R.string.offline_title), 20, Ui.TEXT, true);
        title.setGravity(Gravity.CENTER);
        box.addView(title);

        TextView body = Ui.text(this, getString(R.string.offline_body), 14, Ui.TEXT_DIM, false);
        body.setGravity(Gravity.CENTER);
        body.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 24));
        box.addView(body);

        box.addView(Ui.button(this, getString(R.string.retry), Ui.ACCENT,
                () -> installWebView(null)));

        errorView = box;
        root.addView(errorView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void hideError() {
        if (errorView == null) return;
        root.removeView(errorView);
        errorView = null;
    }

    // -------------------------------------------------------------------- back

    private void registerBackCallback() {
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::handleBack);
    }

    private void handleBack() {
        if (fullscreenView != null) {
            leaveFullscreen();
            return;
        }
        if (layer != null && layer.isShowing()) {
            closeLayer();
            return;
        }
        if (web != null && web.canGoBack()) {
            web.goBack();
            return;
        }
        finish();
    }
}
