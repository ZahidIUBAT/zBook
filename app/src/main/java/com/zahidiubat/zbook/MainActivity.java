package com.zahidiubat.zbook;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.app.PendingIntent;
import android.app.PictureInPictureParams;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Icon;
import android.app.RemoteAction;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.util.Log;
import android.util.Rational;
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
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;

import com.zahidiubat.zbook.call.CallAudio;
import com.zahidiubat.zbook.call.CallService;
import com.zahidiubat.zbook.data.Feature;
import com.zahidiubat.zbook.data.Prefs;
import com.zahidiubat.zbook.media.BackgroundAudio;
import com.zahidiubat.zbook.media.MediaChoices;
import com.zahidiubat.zbook.media.MediaName;
import com.zahidiubat.zbook.media.MediaSaver;
import com.zahidiubat.zbook.media.Page;
import com.zahidiubat.zbook.media.VideoPage;
import com.zahidiubat.zbook.media.VideoTraffic;
import com.zahidiubat.zbook.media.MediaUrl;
import com.zahidiubat.zbook.notify.Poll;
import com.zahidiubat.zbook.update.Updater;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import com.zahidiubat.zbook.ui.CallCard;
import com.zahidiubat.zbook.ui.SettingsActivity;
import com.zahidiubat.zbook.ui.Sheet;
import com.zahidiubat.zbook.ui.Ui;
import com.zahidiubat.zbook.web.Bridge;
import com.zahidiubat.zbook.web.Host;
import com.zahidiubat.zbook.web.Injector;
import com.zahidiubat.zbook.web.Net;
import com.zahidiubat.zbook.web.PageHealth;
import com.zahidiubat.zbook.web.PageProbe;
import com.zahidiubat.zbook.web.Playback;
import com.zahidiubat.zbook.web.Urls;
import com.zahidiubat.zbook.web.ZChromeClient;
import com.zahidiubat.zbook.web.ZWebView;
import com.zahidiubat.zbook.web.ZWebViewClient;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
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

    /**
     * Extra a notification's reply box uses to carry the typed words in.
     *
     * <p>The reply is not posted by the app: it is put in the conversation's own
     * composer, where the person can see it before it goes. An app that sends words
     * nobody has read is a different app.
     */
    public static final String EXTRA_REPLY_TEXT = "zbook_reply_text";

    /** Extra a call notification uses: who Facebook says is calling. */
    public static final String EXTRA_CALL_FROM = "zbook_call_from";

    /**
     * Extra the launch smoke test uses to open with an empty page.
     *
     * <p>The test asks one question — does the activity survive its first frames — and
     * answering it by loading Facebook over the network makes the answer depend on the
     * network and on a renderer that has to start for a real page. An empty start is
     * the same three lines of code with neither dependency.
     */
    public static final String EXTRA_BLANK = "zbook_blank_start";

    /** The page in front of the user, kept across a rotation or a theme change. */
    private static final String STATE_URL = "state_url";
    private static final String STATE_SCROLL = "state_scroll";
    /** Where the feed was when the activity was last saved; -1 means nowhere. */
    private int pendingScroll = -1;
    private boolean scrollRestored;

    private Prefs prefs;

    /** True when the launch smoke test opened us with no page at all. */
    private boolean blankStart;

    /** What the last long press offered, so a save can fall back through it. */
    private List<MediaChoices.Choice> lastChoices = Collections.emptyList();
    private FrameLayout root;
    private FrameLayout content;
    private LinearLayout navBar;
    private LinearLayout layerNavBar;
    private boolean pinchSnapshot;
    /** The Messages screen, kept alive between opens: recreating it cost a load. */
    private ZWebView cachedLayerWeb;
    /** The Speaker control: only meaningful while a call is running. */
    private TextView layerSpeaker;
    private TextView loading;
    /** The last URL the page reported, so Retry reopens *this* page. */
    private String lastUrl;
    /** One fade per page load, so a reload does not flash black then snap. */
    private boolean faded;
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
    private boolean amoledSnapshot;
    private Map<String, Boolean> flagsSnapshot;

    /** True while a picker activity is on screen, so a second request cannot open one. */
    private boolean chooserOpen;

    // ---------------------------------------------------------------- lifecycle

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Ui.applyTheme(this);
        // Edge to edge on every version this app supports, so the inset listener
        // in buildUi() is the single place that decides where the page starts.
        // Android 15 forces this anyway; doing it explicitly means 14 and 15 lay
        // out identically instead of one of them double-padding.
        getWindow().setDecorFitsSystemWindows(false);
        prefs = new Prefs(this);
        amoledSnapshot = prefs.amoled();
        Net.load(this);
        Net.setEnabled(prefs.feature(Feature.NETWORK_BLOCK));
        desktop = prefs.get(Prefs.DESKTOP_MODE, false);
        flagsSnapshot = prefs.allFeatures();
        blankStart = getIntent() != null
                && getIntent().getBooleanExtra(EXTRA_BLANK, false);

        buildUi();
        installWebView(savedInstanceState != null ? savedInstanceState.getString(STATE_URL) : null);
        if (savedInstanceState != null) {
            pendingScroll = savedInstanceState.getInt(STATE_SCROLL, -1);
        }
        registerBackCallback();

        // Notification polling: a job the system runs, plus a one-time ask for the
        // permission Android 13+ needs before any of it can be seen.
        Poll.schedule(this, prefs.get(Prefs.NOTIF_POLL, true));
        ensureNotificationPermissionOnce();

        // One update check in the background, at most every six hours, so the answer
        // is already there when Settings is opened. It downloads nothing: that is
        // always a tap on a button.
        Updater.checkIfStale(this);

        Bridge.setMediaListener(this::showMediaSheet);
        Bridge.setPageListener(this::onPageHtml);
        pinchSnapshot = prefs.get(Prefs.PINCH_ZOOM, false);
        // Playback changes arrive from the page; both consumers are UI.
        Playback.setListener(playing -> {
            updatePip();
            if (!playing) BackgroundAudio.stop(this);
        });

        Intent intent = getIntent();
        if (intent != null && (intent.getData() != null
                || intent.getStringExtra(EXTRA_OPEN_URL) != null
                || intent.getStringExtra(EXTRA_CALL_FROM) != null)) {
            loadIntent(intent);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (web != null && web.getUrl() != null) out.putString(STATE_URL, web.getUrl());
        // A relaunch that lands at the top of the feed is a page load; landing where
        // the reader was is an app. Android kills backgrounded processes, so this is
        // saved here rather than left to the WebView's own history.
        if (web != null) out.putInt(STATE_SCROLL, Math.max(0, web.getScrollY()));
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent != null) {
            setIntent(intent);
            blankStart = intent.getBooleanExtra(EXTRA_BLANK, false);
            loadIntent(intent);
        }
    }

    /**
     * Every way into the app — a notification, a Facebook link from another app,
     * a {@code fb://} deep link — lands here, because they all have to make the
     * same decisions. The messages case matters most: the notification used to
     * open the mobile messages page, which is exactly the page that tells you to
     * install Messenger, so tapping it did nothing useful.
     */
    private void loadIntent(Intent intent) {
        String reply = intent.getStringExtra(EXTRA_REPLY_TEXT);
        if (reply != null && !reply.isEmpty()) pendingReply = reply;
        String callFrom = intent.getStringExtra(EXTRA_CALL_FROM);
        if (callFrom != null) showCallCard(callFrom);

        String target = intent.getStringExtra(EXTRA_OPEN_URL);
        if (target == null && intent.getData() != null) {
            String raw = intent.getData().toString();
            String https = Urls.fbSchemeToHttps(raw);
            target = https != null ? https : raw;
        }
        if (target == null || target.isEmpty()) return;
        target = Urls.unwrap(target);

        if (target.toLowerCase(Locale.ROOT).contains("/messages")) {
            openMessages();
            deliverReply();
            return;
        }
        // This activity is exported: any installed app can hand us a URL, and the
        // WebView it would land in owns a native bridge and a document-start script.
        // Only Facebook and Messenger pages may load there; everything else goes to
        // the browser, which has neither.
        if (!Urls.isTrustedWeb(target)) {
            openExternal(target);
            return;
        }
        if (web != null) web.loadUrl(target);
    }

    /**
     * Shows the call card and lets it cover a locked screen.
     *
     * <p>Only reachable from the app's own notification: a full-screen intent starts
     * this activity, and the extras it carries are the app's. Nothing else can make a
     * call card appear.
     */
    private void showCallCard(String who) {
        try {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } catch (RuntimeException refused) {
            // Not fatal: the notification is still there and the app still opens.
            Log.i(TAG, "the system refused the lock-screen flags", refused);
        }
        CallCard.show(this, who, () -> {
            openMessages();
            deliverReply();
        });
    }

    /**
     * Types a reply from the notification into the conversation.
     *
     * <p>The messages page renders its composer late — after a script has replaced the
     * skeleton — so this waits for the page instead of racing it, and says whether the
     * box was there. Nothing is pressed: sending is the person's.
     */
    private void deliverReply() {
        final String text = pendingReply;
        if (text == null || text.isEmpty()) return;
        pendingReply = null;
        handler.postDelayed(() -> {
            if (web == null) return;
            String script = "(function(t){try{"
                    + "var b=document.querySelector('textarea,[contenteditable],[role=textbox]');"
                    + "if(!b)return 'no box';b.focus();"
                    + "if(b.tagName==='TEXTAREA'){b.value=t;}"
                    + "else{b.textContent=t;}"
                    + "b.dispatchEvent(new Event('input',{bubbles:true}));"
                    + "return 'ok';}catch(e){return 'failed';}})(" + JSONObject.quote(text) + ")";
            web.evaluateJavascript(script, result -> {
                boolean filled = result != null && result.contains("ok");
                Toast.makeText(this,
                        filled ? R.string.reply_ready : R.string.reply_no_box,
                        Toast.LENGTH_LONG).show();
            });
        }, 3500);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // No alerts while the counts are on screen.
        Poll.appVisible = true;
        // A colour change touches every widget, so the honest way to apply it is
        // to rebuild the screen rather than repaint half of it.
        if (prefs.amoled() != amoledSnapshot) {
            recreate();
            return;
        }
        if (web != null) web.onResume();
        if (layerWeb != null) layerWeb.onResume();
        BackgroundAudio.stop(this);
        // Whatever the battery manager did to the periodic job, opening the app is
        // a good moment to refresh the counters — silently, since they are on
        // screen anyway.
        Poll.maybeCatchUp(this);
        if (settingsChanged()) applySettings();
        // A button in Settings says "reload the page" to an activity that was
        // stopped when it was pressed. This is where that lands.
        int command = Shell.take();
        if (command == Shell.RELOAD) {
            if (web != null) web.reload();
            else installWebView(lastUrl);
        } else if (command == Shell.COPY_LINK && web != null) {
            MediaSaver.copy(this, web.getUrl());
        }
        updatePip();
    }

    @Override
    protected void onPause() {
        super.onPause();
        Poll.appVisible = false;
        // One SharedPreferences commit for however many posts were hidden, instead
        // of one per post.
        Bridge.flush(prefs);
        // Three reasons not to suspend the page: a call is running, the page is
        // in a picture-in-picture window (still visible, just smaller), or the
        // user asked for audio to keep playing.
        boolean keepAudio = prefs.get(Prefs.BACKGROUND_AUDIO, false)
                && Playback.isPlaying() && !isInPictureInPictureMode();
        // A playing video under picture-in-picture must survive this pause too:
        // the small window is about to be created, and a suspended page has
        // nothing to show in it.
        boolean keepPage = callActive || isInPictureInPictureMode() || keepAudio
                || (Playback.isPlaying() && prefs.get(Prefs.PIP, true));

        if (web != null && !keepPage) web.onPause();
        if (layerWeb != null && !keepPage) layerWeb.onPause();
        if (keepAudio) BackgroundAudio.start(this);
    }

    @Override
    protected void onDestroy() {
        PageProbe.detach();
        super.onDestroy();
        if (pendingFileCallback != null) {
            pendingFileCallback.onReceiveValue(null);
            pendingFileCallback = null;
        }
        Bridge.setMediaListener(null);
        Playback.setListener(null);
        Playback.detach();
        BackgroundAudio.stop(this);
        closeLayer();
        if (cachedLayerWeb != null) {
            cachedLayerWeb.destroy();
            cachedLayerWeb = null;
        }
        if (web != null) {
            pageHost.removeView(web);
            web.destroy();
            web = null;
        }
    }

    private boolean settingsChanged() {
        // Pinch zoom is applied in place: it changes a WebSettings flag, not the
        // injected script, so rebuilding the WebView for it would be a page reload
        // for nothing (and a reload is what makes the app feel like a browser).
        boolean pinchNow = prefs.get(Prefs.PINCH_ZOOM, false);
        if (pinchNow != pinchSnapshot) {
            pinchSnapshot = pinchNow;
            if (web != null) ZWebView.applyLayout(web, prefs, desktop);
            if (layerWeb != null) ZWebView.applyLayout(layerWeb, prefs, desktop);
            if (cachedLayerWeb != null) ZWebView.applyLayout(cachedLayerWeb, prefs, desktop);
        }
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

        // The page, the progress hairline and the bottom bar live inside a padded
        // column, so insets never apply to a fullscreen video.
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        root.addView(column, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        content = new FrameLayout(this);
        column.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        pageHost = new FrameLayout(this);
        content.addView(pageHost, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal, 0);
        progress.setMax(100);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        FrameLayout.LayoutParams progressParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 3));
        progressParams.gravity = Gravity.TOP;
        content.addView(progress, progressParams);

        loading = Ui.text(this, getString(R.string.loading_page), 12.5f, Ui.TEXT_DIM, false);
        loading.setBackground(Ui.rounded(this, Ui.SURFACE, 14, false));
        loading.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        FrameLayout.LayoutParams loadingParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        loadingParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        loadingParams.setMargins(0, 0, 0, Ui.dp(this, 18));
        loading.setVisibility(View.GONE);
        content.addView(loading, loadingParams);

        navBar = navBar(false);
        column.addView(navBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Respect the status bar, the gesture bar, the cutout and the keyboard:
        // the page starts below them instead of drawing under the clock and the
        // battery, which is what the phone showed.
        column.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            // The keyboard is a bottom inset of its own once the window is
            // edge-to-edge: a comment box would otherwise open underneath it.
            Insets keyboard = insets.getInsets(WindowInsets.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right,
                    Math.max(bars.bottom, keyboard.bottom));
            return insets;
        });
        root.requestApplyInsets();

        setContentView(root);
    }

    /**
     * Feed, Messenger, Settings: the three places this app is actually used.
     *
     * <p>{@code inMessenger} builds the same bar for the Messages layer, with that
     * tab lit and Feed closing the layer instead of reloading the feed — the
     * bottom edge of the app should not change when a screen opens on top of it.
     */
    private LinearLayout navBar(boolean inMessenger) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(Ui.SURFACE);
        bar.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 2));

        LinearLayout.LayoutParams item = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bar.addView(navItem(R.drawable.ic_home, "Feed",
                inMessenger ? this::closeLayer : this::showFeed, false), item);
        bar.addView(navItem(R.drawable.ic_chat, "Messenger",
                inMessenger ? () -> { } : this::openMessages, inMessenger), item);
        bar.addView(navItem(R.drawable.ic_gear, "Settings", this::openSettings, false), item);
        return bar;
    }

    private View navItem(int icon, String label, Runnable action, boolean active) {
        LinearLayout item = Ui.column(this);
        item.setGravity(Gravity.CENTER);
        item.setPadding(0, Ui.dp(this, 7), 0, Ui.dp(this, 7));

        android.widget.ImageView image = new android.widget.ImageView(this);
        image.setImageResource(icon);
        image.setColorFilter(active ? Ui.ACCENT : Ui.TEXT_DIM);
        LinearLayout.LayoutParams imageParams = new LinearLayout.LayoutParams(
                Ui.dp(this, 22), Ui.dp(this, 22));
        imageParams.gravity = Gravity.CENTER_HORIZONTAL;
        item.addView(image, imageParams);

        TextView text = Ui.text(this, label, 11, active ? Ui.ACCENT : Ui.TEXT_DIM, false);
        text.setGravity(Gravity.CENTER);
        text.setPadding(0, Ui.dp(this, 2), 0, 0);
        item.addView(text);

        item.setOnClickListener(v -> {
            image.setColorFilter(Ui.ACCENT);
            text.setTextColor(Ui.ACCENT);
            item.postDelayed(() -> {
                image.setColorFilter(active ? Ui.ACCENT : Ui.TEXT_DIM);
                text.setTextColor(active ? Ui.ACCENT : Ui.TEXT_DIM);
            }, 260);
            action.run();
        });
        return item;
    }

    private void openSettings() {
        startActivity(new Intent(this, SettingsActivity.class));
        // A cross-fade, not a browser tab: the page does not slide sideways.
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    private void showFeed() {
        if (layer != null) closeLayer();
        if (web == null) {
            // Nothing on screen: the renderer took the page down and the rebuild
            // gave up. Feed is a fair way to ask for it again.
            installWebView(lastUrl);
            return;
        }
        web.loadUrl(desktop ? HOME_DESKTOP : HOME_MOBILE);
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
        // Diagnostics can ask this page what it is actually made of.
        PageProbe.attach(web);
        faded = false;
        web.setAlpha(0f);
        // A page that never reports a commit would otherwise stay invisible: the
        // fade is a courtesy, not a state machine.
        pageHost.postDelayed(() -> {
            if (web != null) revealPage(web);
        }, 3000);
        Playback.attach(web);
        web.setWebViewClient(new ZWebViewClient(this));
        web.setWebChromeClient(new ZChromeClient(this) {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progress.setProgress(newProgress);
                boolean busy = newProgress < 100;
                progress.setVisibility(busy ? View.VISIBLE : View.INVISIBLE);
                if (!busy && view == web) revealPage(view);
                // A black rectangle is not an answer to "is it loading?": say so
                // until the page is painted.
                if (loading != null && view == web && !isInPictureInPictureMode()) {
                    loading.setVisibility(busy ? View.VISIBLE : View.GONE);
                }
            }
        });
        web.setDownloadListener((downloadUrl, userAgent, contentDisposition, mimeType, length) ->
                download(downloadUrl, userAgent, contentDisposition, mimeType, length));
        pageHost.addView(web);
        web.loadUrl(blankStart ? "about:blank"
                : url != null ? url : (desktop ? HOME_DESKTOP : HOME_MOBILE));
    }

    // ------------------------------------------------------------------ layers

    @Override
    public boolean isMain(WebView view) {
        return view != null && view == web;
    }

    @Override
    public void openMessages() {
        openLayer(MESSAGES_URL);
    }

    @Override
    public void openCallWindow(ZWebView child) {
        openLayerWith(child, true);
    }

    private void openLayer(String url) {
        if (layer != null) closeLayer();

        // Second and later opens: the same WebView, still on the conversation list
        // it was on. That is the difference between a tab and a page load on a
        // phone whose connection is measured in kilobytes per second.
        if (cachedLayerWeb != null) {
            ZWebView view = cachedLayerWeb;
            cachedLayerWeb = null;
            openLayerWith(view, false);
            if (view.getUrl() == null) view.loadUrl(url);
            view.onResume();
            return;
        }

        ZWebView view = ZWebView.create(this, prefs, true);
        view.setWebViewClient(new ZWebViewClient(this));
        view.setWebChromeClient(new ZChromeClient(this));
        openLayerWith(view, false);
        layerWeb.loadUrl(url);
    }

    private void openLayerWith(ZWebView view, boolean isCall) {
        layerIsCall = isCall;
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
        // Not in a call window: that one owns the whole screen and has its own bar.
        // The Messages screen keeps the app's bottom edge; a call window does not —
        // Feed there would end the call by closing the window under it.
        layerNavBar = isCall ? null : navBar(true);
        if (layerNavBar != null) {
            shell.addView(layerNavBar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        dialog.setContentView(shell);
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnDismissListener(d -> {
            ZWebView closing = layerWeb;
            layerWeb = null;
            if (closing != null) {
                closing.stopLoading();
                // A call window is one-shot; the Messages screen is a place, and it
                // is kept — detached from the dialog that is going away.
                boolean keep = !layerIsCall && !callActive;
                if (closing.getParent() instanceof ViewGroup) {
                    ((ViewGroup) closing.getParent()).removeView(closing);
                }
                if (keep) {
                    closing.onPause();
                    cachedLayerWeb = closing;
                } else {
                    closing.destroy();
                }
            }
            if (callActive) endCallAudio();
        });

        layer = dialog;
        layerWeb = view;
        // A call or the Messages screen must never become a floating video.
        updatePip();

        shell.setOnApplyWindowInsetsListener((layerView, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            Insets keyboard = insets.getInsets(WindowInsets.Type.ime());
            layerView.setPadding(bars.left, bars.top, bars.right,
                    Math.max(bars.bottom, keyboard.bottom));
            return insets;
        });

        dialog.show();
        shell.requestApplyInsets();
        // A screen that rises 24 dp reads as "this opened"; one that appears does
        // not. 180 ms, the same duration as the page fade.
        shell.setTranslationY(Ui.dp(this, 24));
        shell.animate().translationY(0f).setDuration(180).start();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            window.setBackgroundDrawable(new ColorDrawable(Ui.BG));
            // Without this the layer drew its own bar under the clock: a dialog
            // window that is told to fill the screen does not inset itself.
            window.setDecorFitsSystemWindows(false);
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
        // Only while there is a call to route. Outside one it was a button whose
        // whole behaviour was explaining that it did nothing.
        speaker.setVisibility(callActive ? View.VISIBLE : View.GONE);
        layerSpeaker = speaker;
        speaker.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        speaker.setOnClickListener(v -> {
            if (!callActive) {
                // Outside a call this would put the whole phone's audio into
                // communication mode, which is not what the button promises.
                Toast.makeText(this, R.string.call_speaker_only_in_call, Toast.LENGTH_SHORT).show();
                return;
            }
            boolean on = !CallAudio.isSpeaker(this);
            CallAudio.setSpeaker(this, on);
            ((TextView) v).setTextColor(on ? Ui.ACCENT : Ui.TEXT_DIM);
        });
        bar.addView(speaker);

        TextView close = Ui.text(this, "✕", 20, Ui.TEXT_DIM, false);
        close.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6));
        close.setOnClickListener(v -> closeLayer());
        bar.addView(close);

        return bar;
    }

    private void closeLayer() {
        layerNavBar = null;
        layerSpeaker = null;
        if (layer != null) {
            Dialog closing = layer;
            layer = null;
            closing.dismiss();
            updatePip();
        }
    }

    // ------------------------------------------------------------ picture in picture

    /**
     * Tells the system whether pressing Home should shrink the page into a small
     * window instead of pausing it.
     *
     * <p>{@code setAutoEnterEnabled} is what makes this feel native: the system
     * animates into the small window by itself, without the app detecting a Home
     * press. It is only enabled while something is actually playing — otherwise
     * Home would shrink a page the user wanted to leave.
     */
    private void updatePip() {
        if (web == null) return;
        boolean allowed = prefs.get(Prefs.PIP, true) && Playback.isPlaying() && layer == null;
        PictureInPictureParams.Builder builder = new PictureInPictureParams.Builder()
                .setAspectRatio(new Rational(16, 9))
                .setSeamlessResizeEnabled(true)
                .setAutoEnterEnabled(allowed)
                .setActions(pipActions());
        try {
            Rect bounds = new Rect();
            if (web.getGlobalVisibleRect(bounds)) builder.setSourceRectHint(bounds);
        } catch (RuntimeException ignored) {
            // The hint only smooths the animation; the transition works without it.
        }
        try {
            setPictureInPictureParams(builder.build());
        } catch (RuntimeException error) {
            Log.w(TAG, "could not set the picture-in-picture parameters", error);
        }
    }

    private List<RemoteAction> pipActions() {
        Intent pause = new Intent(this, BackgroundAudio.class)
                .setAction(BackgroundAudio.ACTION_PAUSE);
        PendingIntent pending = PendingIntent.getService(this, 1, pause,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Icon icon = Icon.createWithResource(this, R.drawable.ic_pause);
        return Collections.singletonList(new RemoteAction(icon,
                getString(R.string.audio_pause), getString(R.string.audio_pause), pending));
    }

    /**
     * Home is pressed while something plays: enter the small window explicitly.
     *
     * <p>{@code setAutoEnterEnabled} already asks the system to do this, but only
     * on a device whose launcher supports it. Doing it here as well costs one
     * method and makes the feature work everywhere — and it happens before
     * {@code onPause}, which is what lets the page keep running.
     */
    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (layer != null || web == null) return;
        if (!prefs.get(Prefs.PIP, true) || !Playback.isPlaying()) return;
        try {
            updatePip();
            enterPictureInPictureMode(new PictureInPictureParams.Builder()
                    .setAspectRatio(new Rational(16, 9))
                    .setActions(pipActions())
                    .build());
        } catch (RuntimeException error) {
            Log.w(TAG, "could not enter picture-in-picture", error);
        }
    }

    /**
     * In the small window the app's own chrome is noise: the floating menu would
     * cover a third of the video and the progress bar is a hairline of nothing.
     */
    @Override
    public void onPictureInPictureModeChanged(boolean inPip, Configuration configuration) {
        super.onPictureInPictureModeChanged(inPip, configuration);
        if (navBar != null) navBar.setVisibility(inPip ? View.GONE : View.VISIBLE);
        if (progress != null) {
            progress.setVisibility(inPip ? View.GONE : View.INVISIBLE);
        }
        if (!inPip) {
            if (web != null) web.onResume();
            updatePip();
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
                || u.contains("/rtc")
                || u.contains("messenger.com/t/") && u.contains("call");
        if (!looksLikeCall) return;

        callActive = true;
        layerIsCall = true;
        if (layerSpeaker != null) layerSpeaker.setVisibility(View.VISIBLE);
        // A call that started inside Messages: drop the bar that could close it.
        if (layerNavBar != null) layerNavBar.setVisibility(View.GONE);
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
        if (view == web) {
            lastUrl = view.getUrl();
            revealPage(view);
            if (!scrollRestored && pendingScroll > 0) {
                scrollRestored = true;
                final int y = pendingScroll;
                pendingScroll = -1;
                view.postDelayed(() -> {
                    if (web != null) {
                        web.evaluateJavascript("window.scrollTo(0," + y + ")", null);
                    }
                }, 400);
            }
        }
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

        // A composer with two inputs fires this twice within a second. Opening a
        // second picker on top of the first is the bug people report as "it
        // uploads the photo twice"; the picker already on screen answers the
        // newest callback, and the older one was just given null above.
        if (chooserOpen) return;
        chooserOpen = true;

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
            chooserOpen = false;
            pendingFileCallback = null;
            callback.onReceiveValue(null);
            Toast.makeText(this, "No file picker on this phone", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_FILE) return;
        chooserOpen = false;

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
    public void onRendererCrash(android.webkit.WebView failed) {
        PageHealth.noteCrash();
        // Which view died decides what to rebuild. Rebuilding the feed because the
        // Messages layer crashed leaves a dead layer on the screen and throws away a
        // feed that was fine.
        if (failed != null && failed != web) {
            Log.w(TAG, "a layer's renderer died; closing the layer");
            if (failed == layerWeb) closeLayer();
            if (failed == cachedLayerWeb) {
                try {
                    failed.destroy();
                } catch (RuntimeException ignored) {
                    // Already torn down.
                }
                cachedLayerWeb = null;
            }
            return;
        }
        String url = web != null ? web.getUrl() : (lastUrl != null ? lastUrl : null);
        Log.w(TAG, "WebView renderer died " + PageHealth.crashes() + "x; url=" + url);

        if (PageHealth.crashesRecently() >= 2) {
            // Twice inside a minute is not a fluke: rebuilding again would loop,
            // and the loop is what leaves a black rectangle on the screen. Stop,
            // explain, and let Retry do it once more by hand.
            if (web != null) {
                pageHost.removeView(web);
                try {
                    web.destroy();
                } catch (RuntimeException ignored) {
                    // Already torn down.
                }
                web = null;
            }
            showError();
            return;
        }
        installWebView(url);
        Toast.makeText(this, R.string.crashed_title, Toast.LENGTH_SHORT).show();
    }

    /** The page fades in once per load instead of snapping from black. */
    private void revealPage(WebView view) {
        if (faded || view == null) return;
        faded = true;
        view.animate().alpha(1f).setDuration(180).start();
    }

    @Override
    public void onLoadError(android.webkit.WebView failed) {
        if (failed != null && failed != web) {
            // A layer that failed to load is a layer problem, not a dead feed.
            Log.w(TAG, "a layer failed to load");
            closeLayer();
            return;
        }
        if (web != null) revealPage(web);
        showError();
    }

    @Override
    public void download(String url, String userAgent, String contentDisposition,
                         String mimeType, long length) {
        if (url == null || url.startsWith("blob:") || url.startsWith("data:")) {
            Toast.makeText(this, R.string.media_not_downloadable,
                    Toast.LENGTH_SHORT).show();
            return;
        }
        // Same rule as MediaSaver: the address comes from a page, and a page does
        // not get to aim the downloader at an arbitrary host.
        if (!MediaSaver.isAllowedMediaUrl(url)) {
            Toast.makeText(this, R.string.media_not_downloadable, Toast.LENGTH_SHORT).show();
            return;
        }
        String guessed = URLUtil.guessFileName(url, contentDisposition, mimeType);
        // DownloadManager fails the whole download when the destination already
        // exists, so a second save of the same file used to do nothing silently.
        String fileName = MediaName.disambiguate(guessed, System.currentTimeMillis());

        DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
        request.setMimeType(mimeType);
        // The login cookie is Facebook's, and only Facebook gets it: a download
        // URL handed to us by a page is not a reason to authenticate to a
        // third-party host.
        String host = Uri.parse(url).getHost();
        if (MediaSaver.isFacebookHost(host)) {
            String cookie = CookieManager.getInstance().getCookie(url);
            if (cookie != null) request.addRequestHeader("Cookie", cookie);
        }
        request.setNotificationVisibility(
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);
        DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        if (manager == null) return;
        manager.enqueue(request);
        Toast.makeText(this, "Downloading " + fileName, Toast.LENGTH_SHORT).show();
    }

    // --------------------------------------------------------------- media

    /**
     * What the press was, once it has been checked.
     *
     * <p>A small record rather than six locals, because the answer sometimes needs a
     * second step — a video whose files are only named inside the page — and the
     * second step has to remember everything the first one knew.
     */
    private static final class Press {
        final List<MediaChoices.Raw> raws = new ArrayList<>();
        String link;
        String stream;
        String page;
        /** The post's own address, which is where a video's files are named. */
        String post;
        /** The video's id, from the markup, when the page gives one. */
        String videoId;
        String who;
        String path;
        boolean video;
        String firstFile;
        /** Files the page named, filled in by {@link #askThePage}. */
        List<VideoPage.File> files = new ArrayList<>();
        /** Video files the page itself fetched, from the press's own payload. */
        final List<String> traffic = new ArrayList<>();
        /** Why the lookup found nothing, when it did. */
        String why;
    }

    /** The files the page named, once it has been fetched and read. */
    private List<VideoPage.File> pageFiles = new ArrayList<>();
    /** The page whose files are in {@link #pageFiles}, so it is fetched once. */
    private String pageFilesFor;

    /**
     * The page reported a press: here is what can be done with it.
     *
     * <p>Nothing in the message is trusted. Every URL is re-checked here, the ones
     * that cannot become a file are dropped, and the sheet is built from
     * {@link MediaChoices} — the tested part that decides what is best.
     *
     * <p>The menu is the user's own list: save at the best size, hide this post, and
     * copy the address. One tap on the save row saves; the menu was the question. The
     * only place that still asks twice is the button in a video's corner, whose whole
     * job is downloading one thing — a stray tap on a video should not pull half a
     * gigabyte over mobile data.
     */
    private void showMediaSheet(android.webkit.WebView source, String json) {
        // Only the feed's own long-press opens a sheet. A press inside the Messages
        // layer used to open one too, and every action in it ran against the feed.
        if (source != null && source != web) return;

        final Press press = new Press();
        try {
            JSONObject payload = new JSONObject(json == null ? "{}" : json);
            press.link = safeLink(payload.optString("link", ""));
            press.stream = payload.optString("stream", "");
            if (press.stream != null && press.stream.isEmpty()) press.stream = null;
            press.page = safeLink(payload.optString("page", ""));
            press.who = payload.optString("name", "");
            if (press.who != null && press.who.isEmpty()) press.who = null;
            String profile = payload.optString("profile", "");
            press.path = profile == null || profile.isEmpty() ? null : profile;
            press.video = payload.optBoolean("video", false);
            press.post = safeLink(payload.optString("post", ""));
            if (press.post != null && press.post.startsWith("/")) {
                press.post = "https://m.facebook.com" + press.post;
            }
            press.videoId = payload.optString("videoId", "");
            if (press.videoId != null && press.videoId.isEmpty()) press.videoId = null;
            JSONArray traffic = payload.optJSONArray("traffic");
            for (int i = 0; traffic != null && i < traffic.length(); i++) {
                String url = safeMedia(traffic.optString(i, ""));
                if (url != null) press.traffic.add(url);
            }
            JSONArray media = payload.optJSONArray("media");
            for (int i = 0; media != null && i < media.length(); i++) {
                JSONObject item = media.optJSONObject(i);
                if (item == null) continue;
                String url = safeMedia(item.optString("u", ""));
                if (url == null) continue;
                boolean isVideo = item.optInt("v", 0) == 1;
                press.raws.add(new MediaChoices.Raw(url, isVideo,
                        item.optInt("w", 0), item.optInt("h", 0), false));
                if (press.firstFile == null) press.firstFile = url;
                // The same picture asked for at the largest size Facebook serves.
                // Only for images: a video URL has no size token to raise, and
                // rewriting one would produce a 404 that looks like a broken app.
                if (!isVideo) {
                    String full = MediaUrl.fullSize(url);
                    if (full == null || full.equals(url)) continue;
                    if (!MediaSaver.isAllowedMediaUrl(full)) continue;
                    press.raws.add(new MediaChoices.Raw(full, false, 0, 0, true));
                }
            }
        } catch (JSONException | RuntimeException broken) {
            Log.w(TAG, "the press did not parse", broken);
        }

        List<MediaChoices.Choice> choices = MediaChoices.build(press.raws);
        openSheet(press, choices);
    }

    /**
     * The sheet itself, from whatever is known.
     *
     * <p>Two shapes, because two things were asked for. A photo gets one save row, the
     * best file there is. A video gets one row per quality, highest first — HD, SD —
     * because a video's size is a choice the person is making, and a single "save"
     * would have to guess.
     *
     * <p>Called twice in the video case: once with what the DOM had, and once more
     * with what the page named. A player using Media Source Extensions has no file in
     * the DOM at all, so the second call is usually the only one that matters.
     */
    private void openSheet(Press press, List<MediaChoices.Choice> choices) {
        lastChoices = choices;
        pressFiles = press;

        // A video post whose only "file" in the DOM is its poster: the poster is not
        // what the press was for, and a menu that offers it is the menu that made the
        // user say "it doesn't work on video". Look the post up first, once.
        boolean anyVideoFile = false;
        for (MediaChoices.Choice choice : choices) {
            if (choice.video) {
                anyVideoFile = true;
                break;
            }
        }
        // A video that has played has been downloaded, and the download names the file.
        // That is not a guess about the page's markup — it is the request this phone
        // already made — so it comes before any fetching, and it is the answer when the
        // DOM has nothing (MSE players never put a URL in an element).
        if (press.video && press.files.isEmpty() && !anyVideoFile) {
            List<VideoPage.File> known = knownVideoFiles(press);
            if (!known.isEmpty()) press.files = known;
        }
        if (press.video && !anyVideoFile && press.files.isEmpty() && askThePage(press)) {
            return;
        }

        List<Sheet.Row> rows = new ArrayList<>();

        if (press.video && !press.files.isEmpty()) {
            for (VideoPage.File file : press.files) {
                rows.add(new Sheet.Row(saveVideoLabel(file),
                        () -> saveMedia(file.url, new String[]{file.url})));
            }
        } else if (!choices.isEmpty()) {
            MediaChoices.Choice best = choices.get(0);
            rows.add(new Sheet.Row(saveRowLabel(choices, best), () -> saveChoice(best)));
        } else if (press.firstFile != null) {
            String url = press.firstFile;
            rows.add(new Sheet.Row(getString(press.video ? R.string.media_save_video
                    : R.string.media_save_image), () -> saveMedia(url, new String[]{url})));
        }

        if (rows.isEmpty()) {
            // Nothing in the DOM. For a video that is the normal case, not a failure:
            // the files are named in the page, so fetch it and try again.
            if (askThePage(press)) return;
            Toast.makeText(this, press.why == null
                    ? getString(R.string.media_nothing_found) : press.why,
                    Toast.LENGTH_LONG).show();
            return;
        }

        rows.add(new Sheet.Row(getString(R.string.menu_hide_post), this::hideLastPost));
        if (press.path != null) {
            rows.add(new Sheet.Row(press.who == null
                    ? getString(R.string.menu_hide_profile_generic)
                    : getString(R.string.menu_hide_profile, press.who),
                    () -> hideProfile(press.path)));
        }

        String address = !press.files.isEmpty() ? press.files.get(0).url
                : choices.isEmpty() ? press.firstFile : choices.get(0).url;
        if (address != null) {
            String url = address;
            rows.add(new Sheet.Row(getString(R.string.media_copy_address),
                    () -> MediaSaver.copy(this, url)));
        }

        String title = press.who != null ? press.who
                : getString(press.video ? R.string.media_video : R.string.media_image);
        Sheet.show(this, title, rows);
    }

    /** The press being shown, so the second half of a video lookup can finish it. */
    private Press pressFiles;
    /** The press a lookup is running for, and the token that cancels an old one. */
    private Press lookupPress;
    private long lookupToken;
    /** A reply from a notification, waiting for the messages page to render. */
    private String pendingReply;
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());

    /**
     * The video files this phone has already been told about.
     *
     * <p>Two sources, both of them evidence rather than markup: the URLs the page
     * listed as resources it fetched, and the ones {@link VideoTraffic} saw go past in
     * {@code shouldInterceptRequest}. Recent only — a URL from ten minutes ago is a
     * different video, and saving the wrong video is worse than saving nothing.
     */
    private List<VideoPage.File> knownVideoFiles(Press press) {
        List<VideoPage.File> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (VideoPage.File file : VideoTraffic.fromUrls(press.traffic)) {
            if (seen.add(file.url)) out.add(file);
        }
        for (VideoPage.File file : VideoTraffic.asFiles(3 * 60 * 1000L, press.videoId)) {
            if (seen.add(file.url)) out.add(file);
        }
        if (out.size() > 3) return new ArrayList<>(out.subList(0, 3));
        return out;
    }

    /**
     * Asks the page itself for the post, and reads the video files out of it.
     *
     * <p>Not a request from Java. Facebook answered {@code HTTP 400} to every one of
     * those — a request that does not come from its own page is not a request it
     * serves — and the files are only named inside that post. So the page fetches
     * itself, from its own origin with its own cookies, and hands back text
     * ({@code window.__zbookFetchPage} → {@link Bridge#pageHtml}). Java's own request
     * is the fallback for when the page has no bridge or no fetch, and the toast says
     * which one failed and why.
     *
     * <p>Returns true when it will come back with an answer.
     */
    private boolean askThePage(Press press) {
        List<String> candidates = new ArrayList<>();
        if (press.post != null) candidates.add(press.post);
        if (press.videoId != null) {
            // The player's own embed page is the one Facebook builds to be embedded
            // elsewhere, so it is the page most likely to carry the file in its
            // markup rather than behind a script.
            candidates.add("https://www.facebook.com/video/embed?video_id=" + press.videoId);
            candidates.add("https://m.facebook.com/video/embed?video_id=" + press.videoId);
            candidates.add("https://m.facebook.com/watch/?v=" + press.videoId);
        }
        // Only a link that is a post or a player. An author's profile also contains
        // videos, and saving the first one on it would save somebody else's.
        if (press.link != null && press.link.matches(
                ".*/(videos?/|reel/|watch|story\\.php|permalink|posts/).*")) {
            candidates.add(press.link);
        }
        if (press.page != null && !press.page.matches("https://[^/]+/?$")) {
            candidates.add(press.page);
        }
        if (candidates.isEmpty()) return false;

        String key = String.join("|", candidates);
        if (key.equals(pageFilesFor)) return false;   // this exact set was tried
        pageFilesFor = key;
        press.files = new ArrayList<>();

        final String url = candidates.get(0);
        lookupPress = press;
        final long token = ++lookupToken;
        Toast.makeText(this, R.string.media_looking_up, Toast.LENGTH_SHORT).show();

        if (web != null) {
            // The page tries each address in turn and answers as soon as one mentions a
            // file: a fetch that comes back with the post's comments is no better than
            // no fetch at all, and only the page can tell the difference cheaply.
            StringBuilder list = new StringBuilder("[");
            for (int i = 0; i < candidates.size() && i < 4; i++) {
                if (i > 0) list.append(',');
                list.append(JSONObject.quote(candidates.get(i)));
            }
            list.append(']');
            String call = "window.__zbookFetchPage&&window.__zbookFetchPage("
                    + list + "," + token + ")";
            web.evaluateJavascript(call, null);
        }
        // If the page cannot fetch it — no bridge, no fetch, a refused request — Java
        // tries, and whichever fails last leaves the reason on the screen.
        handler.postDelayed(() -> {
            if (token != lookupToken || lookupPress == null) return;
            fallbackFetch(token, candidates);
        }, 12000);
        return true;
    }

    /** Java's own attempt, for when the page could not fetch the post itself. */
    private void fallbackFetch(long token, List<String> candidates) {
        final List<String> urls = new ArrayList<>(candidates.subList(0, Math.min(3, candidates.size())));
        final String agent = web != null ? web.getSettings().getUserAgentString() : null;
        new Thread(() -> {
            List<VideoPage.File> found = new ArrayList<>();
            String problem = null;
            for (String candidate : urls) {
                if (!found.isEmpty()) break;
                try {
                    found.addAll(VideoPage.files(Page.fetch(this, candidate, agent)));
                    if (found.isEmpty()) problem = "the post named no video file";
                } catch (IOException error) {
                    problem = error.getMessage();
                }
            }
            final List<VideoPage.File> files = found;
            final String why = problem;
            runOnUiThread(() -> finishLookup(token, files, why));
        }, "zbook-video-lookup").start();
    }

    /** The page's answer, from {@link Bridge#pageHtml}. */
    private void onPageHtml(String json) {
        try {
            JSONObject answer = new JSONObject(json);
            if (answer.optLong("token", -1) != lookupToken) return;   // an old request
            String html = answer.optString("html", "");
            if (html.isEmpty()) {
                String error = answer.optString("error", "the page said nothing");
                finishLookup(lookupToken, new ArrayList<>(), error);
                return;
            }
            finishLookup(lookupToken, VideoPage.files(html), "the post named no video file");
        } catch (JSONException broken) {
            Log.w(TAG, "the page's answer did not parse", broken);
        }
    }

    /** One place that finishes a lookup: the sheet, or the reason it is empty. */
    private void finishLookup(long token, List<VideoPage.File> files, String why) {
        if (token != lookupToken) return;
        lookupToken++;                       // cancels whatever is still waiting
        Press press = lookupPress;
        lookupPress = null;
        if (press == null) return;
        press.files = files;
        press.why = why;
        if (files.isEmpty()) press.video = false;   // a poster fallback is still a photo
        openSheet(press, MediaChoices.build(press.raws));
    }

    /** "Save video · HD", or just the file's own name when the page did not say. */
    private String saveVideoLabel(VideoPage.File file) {
        String quality = file.quality == null ? "Video" : file.quality;
        if ("Video".equals(quality)) return getString(R.string.media_save_video);
        return getString(R.string.media_save_video) + " · " + quality;
    }

    /**
     * "Save photo · 1220 × 1497" — the size the page actually showed, on the row that
     * saves the biggest file the CDN will give.
     *
     * <p>The largest file cannot be measured before it is fetched, so the row is
     * labelled with the measured rendering and saves the larger request first, with
     * the measured file as the fallback. The label never promises a number the file
     * may not meet.
     */
    private String saveRowLabel(List<MediaChoices.Choice> choices, MediaChoices.Choice best) {
        String kind = getString(best.video ? R.string.media_save_video : R.string.media_save_image);
        int width = 0;
        int height = 0;
        for (MediaChoices.Choice choice : choices) {
            if (choice.video != best.video) continue;
            int[] size = MediaUrl.size(choice.url);
            if ((long) size[0] * size[1] > (long) width * height) {
                width = size[0];
                height = size[1];
            }
        }
        if (width <= 0 || height <= 0) return kind;
        return getString(R.string.media_save_row, kind, width + " × " + height);
    }

    /** One choice, with the rest of the menu as fallbacks behind it. */
    private void saveChoice(MediaChoices.Choice choice) {
        List<String> chain = new ArrayList<>();
        chain.add(choice.url);
        for (MediaChoices.Choice other : lastChoices) {
            if (!other.url.equals(choice.url) && other.video == choice.video) chain.add(other.url);
        }
        saveMedia(choice.url, chain.toArray(new String[0]));
    }

    /** Hides the post under the finger, here and now. */
    private void hideLastPost() {
        if (web != null) {
            web.evaluateJavascript("window.__zbookHideLast&&window.__zbookHideLast()", null);
        }
    }

    /**
     * Silences a page or a person.
     *
     * <p>Written to the settings file so it survives a reload, and applied to the
     * live page so it takes effect before the sheet has finished closing.
     */
    private void hideProfile(String path) {
        prefs.addHiddenProfile(path);
        if (web != null) {
            web.evaluateJavascript("window.__zbookHideProfile&&window.__zbookHideProfile('"
                    + path.replace("\\", "\\\\").replace("'", "\\'") + "')", null);
        }
        Toast.makeText(this, R.string.menu_hide_profile_done, Toast.LENGTH_SHORT).show();
    }

    private void saveMedia(String url, String fallback) {
        saveMedia(url, fallback == null ? null : new String[]{fallback});
    }

    private void saveMedia(String url, String[] chain) {
        Toast.makeText(this, R.string.media_saving, Toast.LENGTH_SHORT).show();
        String agent = web != null ? web.getSettings().getUserAgentString() : null;
        MediaSaver.save(this, chain == null ? new String[]{url} : chain, agent,
                (saved, message) -> runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            Toast.makeText(this, message, saved ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
        }));
    }

    /** http(s) only, with Facebook's own schemes translated back to a web page. */
    private static String safeLink(String raw) {
        if (raw == null) return null;
        String url = raw.trim();
        if (url.isEmpty()) return null;
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://")) return url;
        return Urls.fbSchemeToHttps(url);
    }

    /** A URL that can be fetched: no {@code data:}, no {@code blob:}. */
    private static String safeMedia(String raw) {
        if (raw == null) return null;
        String url = raw.trim();
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://")) return url;
        return null;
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
                () -> installWebView(lastUrl)));

        errorView = box;
        content.addView(errorView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void hideError() {
        if (errorView == null) return;
        content.removeView(errorView);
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
