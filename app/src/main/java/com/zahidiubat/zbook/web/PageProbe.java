package com.zahidiubat.zbook.web;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.webkit.WebView;
import android.widget.Toast;

import org.json.JSONTokener;

import java.lang.ref.WeakReference;

/**
 * Asks the page that is actually on the screen what it is made of.
 *
 * <p>The self-test in Diagnostics proves that the selectors match a fixture. It
 * cannot prove that the fixture is what Facebook serves to this phone today, and
 * five releases of "the ads are still there" is what that gap looks like from the
 * outside. This probe answers the other question directly: how many articles the
 * live page has, whether the script is installed, which of its labels look like an
 * ad, and the HTML of up to four of them.
 *
 * <p>The reference is weak on purpose. Diagnostics is a separate activity, and it
 * has no business keeping the feed alive.
 */
public final class PageProbe {

    private static final String TAG = "zBook/Probe";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static WeakReference<WebView> target = new WeakReference<>(null);

    private PageProbe() {
    }

    public static void attach(WebView web) {
        target = new WeakReference<>(web);
    }

    public static void detach() {
        target = new WeakReference<>(null);
    }

    public interface Result {
        /** {@code ok} false means there was no live page to look at. */
        void got(boolean ok, String report);
    }

    /** Runs the probe and reports on the main thread; also copies it to the clipboard. */
    public static void run(Context context, Result callback) {
        final Context app = context.getApplicationContext();
        final WebView web = target.get();
        if (web == null) {
            finish(callback, false, null);
            return;
        }
        MainThread.evaluate(web, SCRIPT, value -> finish(callback, true,
                app, value));
    }

    private static void finish(Result callback, boolean ok, String report) {
        finish(callback, ok, null, report == null ? "" : report);
    }

    private static void finish(Result callback, boolean ok, Context copyTo, String report) {
        String text = report == null ? "" : report;
        if (copyTo != null && !text.isEmpty()) {
            try {
                ClipboardManager manager =
                        (ClipboardManager) copyTo.getSystemService(Context.CLIPBOARD_SERVICE);
                if (manager != null) {
                    manager.setPrimaryClip(ClipData.newPlainText("zBook page probe", text));
                }
            } catch (RuntimeException error) {
                Log.w(TAG, "clipboard refused the report", error);
            }
        }
        if (callback != null) callback.got(ok, text);
    }

    /** The page answers in JSON; a JS string result arrives wrapped in quotes. */
    static String unwrap(String raw) {
        if (raw == null || raw.isEmpty() || "null".equals(raw)) return "";
        try {
            Object value = new JSONTokener(raw).nextValue();
            return value == null ? "" : String.valueOf(value);
        } catch (org.json.JSONException error) {
            return raw;
        } catch (RuntimeException error) {
            return raw;
        }
    }

    private static final class MainThread {
        static void evaluate(WebView web, String script, android.webkit.ValueCallback<String> back) {
            try {
                web.evaluateJavascript(script, value -> back.onReceiveValue(unwrap(value)));
            } catch (RuntimeException error) {
                Log.w(TAG, "evaluateJavascript failed", error);
                back.onReceiveValue("");
            }
        }
    }

    /**
     * Deliberately self-contained: no dependency on block.js, so it still answers
     * when block.js is the thing that is broken.
     *
     * <p>Each ad label reports whether it is still visible, the eight boxes around it
     * and — the answer that decides the next fix — the row of the feed it belongs to:
     * the box that has siblings of its own size inside a column many times taller than
     * itself. "The ad is still there" and "the ad is still there because the rule
     * measured a 51 689-pixel canvas instead of a 406-pixel card" are different
     * reports, and only one of them is actionable.
     */
    private static final String SCRIPT =
            "(function(){"
            + "var out={url:location.href,"
            + "installed:!!window.__zbookInstalled,"
            + "flags:(window.zbook&&window.zbook.flags)||null,"
            + "hiddenNodes:document.querySelectorAll('.zbook-hidden').length,"
            + "articles:document.querySelectorAll('[role=\"article\"],article').length,"
            + "feedChildren:(function(){var f=document.querySelector('[role=\"feed\"]');"
            + "return f?f.children.length:0;})(),"
            + "adLike:document.querySelectorAll('[aria-label=\"Ad\"],[data-ad-rendering-role]').length,"
            + "stats:window.__zbookStats||(window.zbook&&window.zbook.stats)||null,"
            // The heartbeat. "installed" only says the script started; these three say
            // whether it ever ran a sweep, and what killed it if it did not.
            + "alive:window.__zbookAlive||null,"
            + "sweeps:window.__zbookSweeps===undefined?null:window.__zbookSweeps,"
            + "error:window.__zbookError||null,"
            + "amoled:!!(document.documentElement&&document.documentElement.classList"
            + "&&document.documentElement.classList.contains('zbook-amoled')),"
            + "chain:(function(){var n=document.querySelector('[data-zbook-ad=\"1\"]');var o=[];"
            + "for(var i=0;n&&i<6;i++){var r=n.getBoundingClientRect();"
            + "o.push(n.tagName+'|'+(n.getAttribute('data-mcomponent')||'')+'|'"
            + "+(n.className&&n.className.toString?String(n.className).slice(0,18):'')+'|'"
            + "+Math.round(r.height)+'x'+Math.round(r.width));n=n.parentElement;}return o;})(),"
            + "labels:[]};"
            + "var hid=function(el){while(el&&el.nodeType===1){"
            + "if(el.classList&&el.classList.contains('zbook-hidden'))return true;"
            + "var cs=window.getComputedStyle(el);if(cs&&cs.display==='none')return true;"
            + "el=el.parentElement;}return false;};"
            + "var chainOf=function(el){var o=[],n=el;for(var k=0;n&&k<8;k++){var r=n.getBoundingClientRect();"
            + "o.push(n.tagName+(n.getAttribute&&n.getAttribute('data-mcomponent')?'|'+n.getAttribute('data-mcomponent'):'')"
            + "+'|'+Math.round(r.height)+'x'+Math.round(r.width));n=n.parentElement;}return o;};"
            // The row rule, measured the same way block.js measures it, so the next
            // report names the box that should have been hidden rather than a guess.
            + "var rowOf=function(el){if(window.innerHeight<=0)return 'none';var n=el;"
            + "for(var i=0;i<18;i++){var p=n.parentElement;"
            + "if(!p||p===document.body||p===document.documentElement)break;"
            + "var r=n.getBoundingClientRect();"
            + "if(r.height>=150&&r.width>=150&&r.height<=window.innerHeight*2.5){"
            + "var kids=p.children,c=0;"
            + "for(var k=0;k<kids.length;k++){if(kids[k].getBoundingClientRect().height>=r.height*0.7)c++;}"
            + "if(c>=2)return Math.round(r.height)+'x'+Math.round(r.width)+(hid(n)?' hidden':' shown');}"
            + "n=p;}return 'none';};"
            + "var re=/^(ad|sponsored|gesponsert|বিজ্ঞাপন)\\b/i;"
            + "var nodes=document.querySelectorAll('span,div,a');"
            + "for(var i=0;i<nodes.length&&out.labels.length<4;i++){"
            + "var t=(nodes[i].textContent||'').replace(/\\s+/g,' ').trim();"
            + "if(!t||t.length>24)continue;"
            + "if(!re.test(t))continue;"
            + "out.labels.push({text:t,children:nodes[i].children.length,"
            + "hidden:hid(nodes[i]),row:rowOf(nodes[i]),chain:chainOf(nodes[i]),"
            + "html:nodes[i].outerHTML.slice(0,360)});"
            + "}"
            + "return JSON.stringify(out);})()";
}
