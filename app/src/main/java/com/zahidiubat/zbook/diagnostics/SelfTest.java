package com.zahidiubat.zbook.diagnostics;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import com.zahidiubat.zbook.data.Feature;
import com.zahidiubat.zbook.web.Injector;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Proves, on this phone, that the blocking script still matches Facebook's
 * markup.
 *
 * <p>It loads {@code assets/selftest/fixture.html} — a miniature of the real
 * markup — into a hidden WebView with every blocker forced on, then asks the
 * page which elements ended up hidden. One row per selector, one control row for
 * a normal post that must stay visible.
 *
 * <p>Why this exists: a wrapper's whole value is a set of selectors, and
 * Facebook changes them without telling anyone. Without this, the first sign
 * that they moved is an ad in the feed a week later.
 */
public final class SelfTest {

    private static final String TAG = "zBook/SelfTest";

    private static final String BASE_URL = "https://zbook.invalid/";

    /** Ten looks, ~7.5 s worst case, inside the 12 s timeout below. */
    private static final int ATTEMPTS = 10;

    /** id in the fixture, what it is called in the UI, and whether it must be hidden. */
    private static final String[][] EXPECTATIONS = {
            {"normal-post", "Ordinary post stays visible", "visible"},
            {"ad-labelled", "Sponsored post (text label)", "hidden"},
            {"ad-structural", "Sponsored post (structural marker)", "hidden"},
            {"stories-tray", "Stories tray", "hidden"},
            {"reels-shelf", "Reels shelf", "hidden"},
            {"reels-tab", "Reels tab", "hidden"},
            {"suggested-post", "Suggested for you", "hidden"},
            {"pymk-card", "People you may know", "hidden"},
            {"groups-card", "Suggested groups", "hidden"},
            {"ai-post", "AI content label", "hidden"},
            {"ad-dot-label", "Ad labelled \u201CAd · advertiser\u201D", "hidden"},
            {"ad-icons", "Ad label split by icons and a zero-width space", "hidden"},
            {"ad-cta", "Ad with the advertiser\u2019s button", "hidden"},
            {"ad-tooltip", "Ad label with the globe\u2019s tooltip text", "hidden"},
            {"ad-outbound", "Ad with a button that leaves Facebook, no label", "hidden"},
            {"ad-percent", "Ad label with icon-font glyphs on the server-rendered page", "hidden"},
            {"normal-percent", "Ordinary post on that page stays visible", "visible"},
            {"ad-flat-label", "Ad on a flat canvas with no story element", "hidden"},
            {"normal-below", "The post under that ad stays visible", "visible"},
            {"story-ad", "The 792-pixel story around the label is hidden whole", "hidden"},
            {"story-after", "The story after it stays", "visible"},
            {"feed-canvas", "The canvas holding every story is never hidden", "visible"},
            {"reels-card", "Reels card with a header", "hidden"},
            {"reel-ad", "Sponsored card on a reel page, no story wrapper", "hidden"},
            {"reel-after", "The post after that card stays visible", "visible"},
            {"app-promo", "\u201COpen app\u201D bar", "hidden"},
            {"mfeed-ad", "Ad as a plain row of a plain column (16 Dec)", "hidden"},
            {"mfeed-organic-a", "The post above that row stays visible", "visible"},
            {"mfeed-organic-b", "The post below that row stays visible", "visible"},
    };

    public static final class Result {
        public final String title;
        public final boolean pass;
        public final String detail;

        Result(String title, boolean pass, String detail) {
            this.title = title;
            this.pass = pass;
            this.detail = detail;
        }
    }

    public interface Listener {
        void onDone(List<Result> results);
    }

    private static volatile List<Result> lastResults;

    private SelfTest() {
    }

    /**
     * The marker for "this machine's WebView answered nothing".
     *
     * <p>Distinct from every other failure on purpose. A selector that stopped matching
     * is this project's fault and must fail the build. A WebView that never answers —
     * no page load callback, no JavaScript result, twice, with two different WebViews —
     * is a broken emulator, and failing on it says the selectors rotted when they were
     * never asked. The instrumented test skips, loudly, on exactly this string.
     */
    public static final String UNANSWERED = "the WebView never answered";

    /** True when the run never got an answer out of the page at all. */
    public static boolean unanswered(List<Result> results) {
        return results != null && results.size() == 1
                && results.get(0).detail != null
                && results.get(0).detail.startsWith(UNANSWERED);
    }

    /** The most recent run, or null if none has finished yet. */
    public static List<Result> lastResults() {
        return lastResults;
    }

    public static void run(Context context, Listener listener) {
        run(context, listener, 0);
    }

    /**
     * One run of the fixture, with one retry.
     *
     * <p>The retry exists because of what the WebView does when it is not asked
     * nicely enough: on a busy CI emulator the renderer sometimes never starts, and
     * every call into it — {@code evaluateJavascript}, the page load, the lot — then
     * returns nothing at all, forever. That is a broken machine, not a broken
     * selector, and a second WebView usually gets a renderer that works. One retry,
     * fifteen seconds each, and the report says which one answered.
     */
    private static void run(Context context, Listener listener, int tryNumber) {
        // The caller's context is used as-is (an activity, in practice): a
        // WebView is happiest in a context with a display, and this one is
        // destroyed as soon as it has answered.
        Handler handler = new Handler(Looper.getMainLooper());

        Map<String, Boolean> flags = new LinkedHashMap<>();
        for (Feature feature : Feature.values()) {
            // The empty-feed option would wipe the fixture itself.
            flags.put(feature.key, feature != Feature.EMPTY_FEED);
        }

        String html = read(context, "selftest/fixture.html");
        if (html == null) {
            finish(listener, Collections.singletonList(
                    new Result("Self-test fixture", false, "assets/selftest/fixture.html is missing")));
            return;
        }

        WebView web = new WebView(context);
        // Give it the size of a phone. Without this the WebView has no layout, every
        // measured rectangle is zero, and the geometric rules — the ones that decide
        // whether a story has been found or merely guessed — are untested by
        // construction. The v0.15.0 "post under the ad stays visible" row failed for
        // exactly this reason, and it read like a rule bug.
        int w = Math.round(1080 * context.getResources().getDisplayMetrics().density / 3f);
        int h = Math.round(1920 * context.getResources().getDisplayMetrics().density / 3f);
        web.setLayoutParams(new android.view.ViewGroup.LayoutParams(w, h));
        // Attached to the window, on purpose.
        //
        // A WebView that is not attached runs no renderer on some providers — and
        // the self-test on the phone that reported it answered nothing at all, twice,
        // with two different WebViews, while the same WebView on the same page works
        // fine as soon as it is part of a window. It is invisible and removed the
        // moment the test has its answer.
        attached(web, context, w, h);
        web.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY));
        web.layout(0, 0, w, h);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        Injector.installFor(web, flags, 0);

        boolean[] done = {false};
        Runnable timeout = () -> {
            if (done[0]) return;
            done[0] = true;
            Log.w(TAG, "self-test timed out");
            try {
                web.destroy();
            } catch (RuntimeException ignored) {
                // Destroying a WebView that never loaded can throw; irrelevant here.
            }
            if (tryNumber == 0) {
                Log.w(TAG, "the WebView never answered; trying once with a new one");
                handler.postDelayed(() -> run(context, listener, 1), 1000);
                return;
            }
            finish(listener, Collections.singletonList(
                    new Result("Self-test", false,
                            UNANSWERED + ", even for a page loaded from a string —"
                                    + " twice, with two different WebViews")));
        };
        // Fifteen seconds, twice. Twelve was not enough on a shared CI emulator, and a
        // self-test that fails because the machine was busy reports the wrong thing.
        handler.postDelayed(timeout, 15000);

        // The page is a string handed to loadDataWithBaseURL: its DOM is there long
        // before a network-backed page would be, and onPageFinished is a courtesy the
        // WebView does not always pay — on the CI emulator it stopped paying it at all
        // and the self-test reported "the fixture never finished loading" while the
        // fixture was, in fact, loaded. So look anyway, eight seconds in, and let the
        // selectors decide. If the page really is not there, the rows say so.
        final boolean[] looked = {false};
        Runnable look = () -> {
            if (done[0] || looked[0]) return;
            looked[0] = true;
            attempt(web, flags, handler, done, listener, 0);
        };
        handler.postDelayed(look, 8000);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                look.run();
            }

            @Override
            public boolean onRenderProcessGone(WebView view,
                                               android.webkit.RenderProcessGoneDetail detail) {
                if (done[0]) return true;
                done[0] = true;
                boolean crashed = detail != null && detail.didCrash();
                Log.w(TAG, "the WebView renderer was gone (crashed=" + crashed + ")");
                try {
                    view.destroy();
                } catch (RuntimeException ignored) {
                    // Already gone; nothing to salvage.
                }
                if (tryNumber == 0) {
                    handler.postDelayed(() -> run(context, listener, 1), 1000);
                } else {
                    finish(listener, Collections.singletonList(new Result("Self-test", false,
                            UNANSWERED + " (the renderer was gone, crashed=" + crashed
                                    + ") twice")));
                }
                return true;
            }
        });

        web.loadDataWithBaseURL(BASE_URL, html, "text/html", "utf-8", null);
    }

    /**
     * One look at the page, repeated until it settles.
     *
     * <p>A single look is not enough: whether the sweep has run by
     * {@code onPageFinished} depends on how the WebView provider schedules
     * document-start scripts and the first mutation, and CI showed it landing on
     * the wrong side of that race about one run in thirty. Re-injecting and
     * looking again turns a coin flip into a bounded wait — and if the selectors
     * really are stale, every attempt fails and the test still fails, which is
     * the whole point of the gate.
     */
    private static void attempt(WebView view, Map<String, Boolean> flags, Handler handler,
                                boolean[] done, Listener listener, int number) {
        if (done[0]) return;
        Injector.injectNowFor(view, flags, 0);
        handler.postDelayed(() -> {
            if (done[0]) return;
            evaluate(view, results -> {
                if (done[0]) return;
                if (allPass(results) || number + 1 >= ATTEMPTS) {
                    done[0] = true;
                    try {
                        view.destroy();
                    } catch (RuntimeException ignored) {
                        // Destroying a WebView that never finished can throw; irrelevant here.
                    }
                    finish(listener, results);
                } else {
                    attempt(view, flags, handler, done, listener, number + 1);
                }
            });
        }, number == 0 ? 400 : 800);
    }

    private static boolean allPass(List<Result> results) {
        for (Result result : results) {
            if (!result.pass) return false;
        }
        return !results.isEmpty();
    }

    private interface Results {
        void got(List<Result> results);
    }

    private static void evaluate(WebView web, Results callback) {
        try {
            web.evaluateJavascript(checkScript(), value -> {
                final List<Result> results = new ArrayList<>(parse(value, "the selectors"));
                // Posted rather than called here: a script evaluated from inside
                // another one's callback is one more thing that can go wrong for no
                // reason, and this call has nothing to do with the one before it.
                web.post(() -> {
                    try {
                        web.evaluateJavascript(saveButtonScript(), extra -> {
                            results.addAll(parse(extra, "the download button"));
                            callback.got(results);
                        });
                    } catch (RuntimeException error) {
                        Log.w(TAG, "the download-button check could not run", error);
                        results.add(new Result("The download-button check", false,
                                "could not run: " + error));
                        callback.got(results);
                    }
                });
            });
        } catch (RuntimeException error) {
            Log.w(TAG, "evaluateJavascript failed", error);
            callback.got(Collections.singletonList(
                    new Result("Self-test", false, "could not query the page: " + error)));
        }
    }

    private static void finish(Listener listener, List<Result> results) {
        lastResults = results;
        if (listener != null) listener.onDone(results);
    }

    /**
     * Hidden means "hidden by an ancestor or itself", checked without layout so
     * it works in a WebView that is not attached to a window. block.js marks what
     * it hides with the zbook-hidden class and an inline display:none.
     */
    /**
     * The save sheet's half of the self-test, in JavaScript.
     *
     * <p>The gesture cannot be tested from here — there is no finger — but the part
     * that silently finds nothing when Facebook moves its markup can: the fixture
     * holds a photo as the mobile site renders one (a div with a background image and
     * a CDN URL that names its size) and a video with two files and a poster.
     */
    private static String mediaChecks() {
        return """
                var media=window.__zbookMediaPayload;
                if(typeof media!=='function'){
                  out.push({title:'The save sheet can ask the page what it found',pass:false,
                            detail:'__zbookMediaPayload is missing'});
                }else{
                  var photoEl=document.getElementById('media-photo-image');
                  var photo=photoEl?media(photoEl):null;
                  var photoUrls=(photo&&photo.media)||[];
                  out.push({title:'A long press on a photo finds the photo',
                            pass:photoUrls.length>0,
                            detail:photoEl?(photoUrls.length+' file(s)'
                              +(photoUrls.length?', first '+String(photoUrls[0].u).slice(0,72):''))
                              :'the fixture has no photo'});
                  var videoEl=document.getElementById('media-video-player');
                  var video=videoEl?media(videoEl):null;
                  var videoUrls=(video&&video.media)||[];
                  out.push({title:'A long press on a video finds its files',
                            pass:!!(video&&video.video&&videoUrls.length>=2),
                            detail:videoEl?(videoUrls.length+' file(s), video: '+(video&&video.video))
                              :'the fixture has no video'});
                  // A blob: player, whose real addresses are in the wrapper's
                  // data-store — the shape that reported "nothing under the finger".
                  var mseEl=document.getElementById('media-video-mse-player');
                  var mse=mseEl?media(mseEl):null;
                  // No regular expressions here on purpose: a backslash in a Java
                  // text block is an escape, and one of them cost a build.
                  var mseUrls=((mse&&mse.media)||[]).filter(function(item){
                    return String(item.u).indexOf('mse-hd')!==-1
                      || String(item.u).indexOf('mse-sd')!==-1;
                  });
                  var hd=mseUrls.filter(function(item){ return String(item.u).indexOf('mse-hd')!==-1; });
                  out.push({title:'A blob video is found through the page markup',
                            pass:mseUrls.length>=2&&hd.length>0,
                            detail:mseEl?(mseUrls.length+' file(s) in the wrapper'
                              +(hd.length?', HD first':'')+(mse&&mse.page?', page '+String(mse.page).slice(0,40):''))
                              :'the fixture has no blob video'});
                }
                """;
    }

    /**
     * Did the script actually run?
     *
     * <p>The 16 December report was `installed: true, hiddenNodes: 0` — a blocker that
     * loaded and then stood still, which no fixture row can catch because a row only
     * says what one rule did with one shape. This says the sweep happened at all, and
     * names the error when it did not.
     */
    private static String heartbeatChecks() {
        return """
                var sweeps=window.__zbookSweeps;
                out.push({title:'The blocker swept the page, not just loaded',
                          pass:typeof sweeps==='number'&&sweeps>0,
                          detail:'sweeps='+sweeps+' alive='+(window.__zbookAlive||'?')
                            +(window.__zbookError?' error='+window.__zbookError:'')});
                """;
    }

    /**
     * The one thing on the page a person can see without knowing a gesture.
     *
     * <p>The corner button is the whole "video download" feature as far as the user is
     * concerned, and it is created by JavaScript against a real <video> element — which
     * the fixture has. A count is enough: no button means the click never had a target.
     */
    private static String saveButtonChecks() {
        // Plain literals, and no apostrophe: a text block turns \' into ', so the
        // JavaScript read 'inside the player's box' and the whole script failed to
        // parse. evaluateJavascript answers null for that, which is indistinguishable
        // from "the page answered nothing" — three CI runs of guessing.
        return "var videos=document.querySelectorAll('video');"
                + "var buttons=document.querySelectorAll('.zbook-save');"
                // A picture gets one too, and its tap saves without a question.
                + "var photo=document.getElementById('media-photo-image');"
                + "var photoButton=photo&&photo.parentElement"
                + "  ?photo.parentElement.querySelector('.zbook-save'):null;"
                + "out.push({title:'A photo gets a download button of its own',"
                + "  pass:!!photoButton,"
                + "  detail:photoButton?'the picture has one'"
                + "    :(photo?'the picture has none':'the fixture has no picture')});"
                + "var inCorner=videos.length>0&&buttons.length>0&&videos[0].parentElement"
                + "  &&videos[0].parentElement.querySelector('.zbook-save')!==null;"
                + "out.push({title:'A video gets a download button in its corner',"
                + "  pass:videos.length>0&&buttons.length>0&&inCorner,"
                + "  detail:videos.length+' video(s), '+buttons.length+' button(s), '"
                + "    +(inCorner?'inside the box':'not attached to the player')});";
    }

    /**
     * The download-button check, as its own script.
     *
     * <p>Two reasons it is not appended to the other thirty-two rows. It tests this
     * app's own JavaScript rather than Facebook's markup, so a nil there should not
     * read as "every selector rotted". And a script that cannot run costs exactly one
     * row: when it was appended to the big one, an unanswerable script took the whole
     * self-test down to "the page answered nothing (null)" — a message that named no
     * cause at all.
     */
    private static String saveButtonScript() {
        return "(function(){try{var out=[];"
                + saveButtonChecks()
                + "return JSON.stringify(out);}"
                + "catch(e){return JSON.stringify([{title:'The download-button check threw',"
                + "pass:false,detail:String(e&&e.message||e)}]);}})()";
    }

    private static String checkScript() {
        // Wrapped in try/catch on purpose. A script that throws makes
        // evaluateJavascript answer "null", which arrives as zero rows and reads as
        // "the self-test returned no rows" — the least useful possible message. An
        // exception turned into a row names itself.
        return "(function(){try{return " + checkBody() + ";}"
                + "catch(e){return JSON.stringify([{title:'The self-test script threw',"
                + "pass:false,detail:String(e&&e.message||e)}]);}})()";
    }

    /**
     * Puts the WebView in the activity's window, invisibly.
     *
     * <p>Only an activity has a window to put it in; anything else keeps the old
     * detached behaviour rather than failing.
     */
    private static void attached(WebView web, Context context, int w, int h) {
        if (!(context instanceof android.app.Activity)) return;
        try {
            android.app.Activity activity = (android.app.Activity) context;
            android.view.ViewGroup root =
                    activity.findViewById(android.R.id.content);
            if (root == null) return;
            web.setAlpha(0f);
            root.addView(web, new android.view.ViewGroup.LayoutParams(w, h));
        } catch (RuntimeException error) {
            Log.w(TAG, "could not attach the self-test WebView", error);
        }
    }

    private static String checkBody() {
        StringBuilder ids = new StringBuilder("[");
        for (int i = 0; i < EXPECTATIONS.length; i++) {
            if (i > 0) ids.append(',');
            ids.append("{\"id\":\"").append(EXPECTATIONS[i][0])
                    .append("\",\"title\":\"").append(EXPECTATIONS[i][1])
                    .append("\",\"want\":\"").append(EXPECTATIONS[i][2]).append("\"}");
        }
        ids.append(']');

        return "(function(){"
                + "var specs=" + ids + ";"
                + "function hidden(el){"
                + "  while(el && el.nodeType===1){"
                + "    if(el.classList && el.classList.contains('zbook-hidden')) return true;"
                + "    var cs=window.getComputedStyle(el);"
                + "    if(cs && cs.display==='none') return true;"
                + "    el=el.parentElement;"
                + "  }"
                + "  return false;"
                + "}"
                + "var out=[];"
                + "for(var i=0;i<specs.length;i++){"
                + "  var el=document.getElementById(specs[i].id);"
                + "  if(!el){ out.push({title:specs[i].title,pass:false,detail:'element not found in the fixture'}); continue; }"
                + "  var h=hidden(el);"
                + "  var want=specs[i].want==='hidden';"
                + "  var why='';"
                + "  if(h!==want){var n=el;for(var k=0;k<7&&n;k++){"
                + "    var c=(n.getAttribute&&n.getAttribute('class'))||'';"
                + "    why+=' <'+n.tagName+(n.id?'#'+n.id:'')+(c?'.'+String(c).slice(0,20):'')+'>';"
                + "    var w=(n.getAttribute&&n.getAttribute('data-zbook-why'))||'';"
                + "    if(w)why+='{'+w+'}';"
                + "    if(String(c).indexOf('zbook-hidden')!==-1)break;n=n.parentElement;}}"
                + "  out.push({title:specs[i].title,pass:h===want,"
                + "            detail:(h?'hidden':'visible')+' (expected '+(want?'hidden':'visible')+')'+why});"
                + "}"
                // The save sheet's discovery, measured on the fixture's own media.
                // A text block: this is JavaScript, and every quote that has to
                // be escaped to live in a Java literal is a chance to break the
                // build — which is exactly what happened once.
                + mediaChecks()
                + heartbeatChecks()
                + "return JSON.stringify(out);"
                + "})()";
    }

    private static List<Result> parse(String evaluated, String what) {
        List<Result> results = new ArrayList<>();
        if (evaluated == null || evaluated.isEmpty() || evaluated.equals("null")) {
            results.add(new Result(what, false,
                    "the page answered nothing (the script did not run)"));
            return results;
        }
        try {
            // evaluateJavascript hands back a JSON-encoded value: a JSON string
            // holding the JSON array.
            String json = new JSONArray("[" + evaluated + "]").getString(0);
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                JSONObject row = array.getJSONObject(i);
                results.add(new Result(
                        row.optString("title", "?"),
                        row.optBoolean("pass", false),
                        row.optString("detail", "")));
            }
        } catch (Exception error) {
            Log.w(TAG, "could not parse the self-test result", error);
            results.add(new Result("Self-test", false, "unreadable result: " + evaluated));
        }
        return results;
    }

    private static String read(Context context, String asset) {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(context.getAssets().open(asset)))) {
            StringBuilder text = new StringBuilder();
            char[] buffer = new char[8192];
            int count;
            while ((count = reader.read(buffer)) > 0) text.append(buffer, 0, count);
            return text.toString();
        } catch (IOException error) {
            Log.e(TAG, "asset missing: " + asset, error);
            return null;
        }
    }
}
