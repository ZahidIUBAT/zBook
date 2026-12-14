## 0.2.1-diag4 — full UI, no startup tracing (candidate usable build)

diag2 showed Compose paints in this app once the WebView, the ViewModels and
`StartupTrace` are out of the startup path. This build puts the WebView and the
ViewModels back and removes `StartupTrace` from the startup path instead: no
`mark()`/`note()` calls in `MainActivity`, `NobookWV` or `NobookApp`, and the
15-second stall watchdog is disabled (it would otherwise raise a spurious
"Startup stalled" dialog, since the stage never reaches `ready`).

The reasoning is that `mark()` runs synchronously on the main thread inside the
composition that produces the first frame, and does three blocking file writes
per line (`filesDir`, `getExternalFilesDir(null)`, and the `Downloads` mirror).
If any of those stalls on this device, composition never completes and the
window paints nothing — which is consistent with rc10's splash-first build still
being black, and inconsistent with diag2 (no tracing at all) painting.

`StartupTrace` itself stays in the tree untouched; only the calls are removed,
so it can be re-added later behind a background dispatcher.

- Feed appears → tracing was the blocker; this build is the usable baseline and
  tracing can be restored asynchronously.
- Still black → tracing was not the cause; the fault is in the WebView or
  ViewModel path itself.
- Fatal crash → an exception in the restored tree; the stack trace now names
  the line, since the custom handler is still absent.

## 0.2.1-diag3 — full app, no custom exception handler

diag2 showed that a Compose tree paints in this app once the WebView, the
ViewModels and `StartupTrace` are out of the startup path. This build puts all
of them back and changes exactly one thing relative to rc11: the custom
uncaught-exception handler is **not** installed, so `NobookApp` behaves like a
stock `Application`.

That isolates the mechanism that rc9's fix assumed. If the black screen is an
exception thrown during composition or draw, rc11's handler was swallowing it
and leaving the Activity half-launched with a window that never completes a
draw (`mDrawState=DRAW_PENDING`, `mNumDrawnWindows=0`, process alive and idle).
Without a handler the same throw becomes an ordinary fatal crash: the system's
"app has stopped" dialog plus a `FATAL EXCEPTION` line in logcat with the full
stack trace, which identifies the exact line.

- **Fatal crash with a stack trace** → the throw site is now known and can be
  fixed directly.
- **Still black, process alive, no crash** → no exception is involved; the
  main thread is blocked (or the window is suppressed) and `StartupTrace`'
  synchronous file writes are the remaining suspect, since `mark()` runs inside
  the composition that produces the first frame.

This build is expected to be unstable if it does crash; uninstall or reinstall
afterwards. It is not a product candidate.

## 0.2.1-diag2 — diagnostic build (not a product release)

Companion to `0.2.1-diag1`, which replaced Compose entirely with a plain
`FrameLayout`. That build separates "the window cannot composite" from "Compose
never paints"; this one separates "Compose cannot paint in this app" from "the
WebView blocks the first frame".

`MainActivity` keeps `setContent { NobookTheme { … } }` — the same Compose host,
the same Material 3 theme and the same `dynamicDarkColorScheme` path — but the
only content is a single `Box` with a solid `#121212` background and one `Text`.
The platform WebView, `NobookWebView`, `MainViewModel`, `SettingsViewModel`,
`StartupTrace` and the JS bridges are all out of the startup path.
`window.setWindowAnimations(0)` is retained from rc11 so the window setup is
otherwise unchanged.

- Text visible → Compose paints in this app, and the WebView/JS layer is what
  starves the first frame.
- Black → Compose itself produces no drawable frame here, independent of the
  WebView; the remaining suspects are Compose runtime behaviour or the
  window/theme configuration.

## 0.2.1-diag1 — diagnostic build (not a product release)

Two consecutive candidate fixes (`rc10`: defer WebView construction behind a
loading frame; `rc11`: drop the window enter animation) left the screen black,
so the remaining uncertainty is layer-level rather than behavioural: we do not
know whether this Activity's window composites at all, or whether Compose simply
never produces a drawable frame.

This build answers that with one change: `MainActivity` no longer uses Compose,
the WebView, the ViewModels or `StartupTrace`. It calls `setContentView` with a
plain `FrameLayout` (opaque `#121212`) holding one `TextView`. Nothing in the
Compose runtime, the WebView stack or the app's own composables can run.

- If a dark screen with text appears, the window composites normally and the
  fault is in the Compose/WebView layer.
- If it stays black, the window itself is never promoted/composited on this
  device, and the theme, manifest attributes or the Application subclass are
  the remaining suspects.

`NobookApp` also now chains to the platform uncaught-exception handler after
writing its report, so a throw produces an ordinary fatal crash (and a
`FATAL EXCEPTION` line in logcat) instead of being swallowed into a silent,
permanently black screen.

## 0.2.1-rc11 — window animation removed

The rc10 dump was decisive about the mechanism: the window is fully laid out
(`mHaveFrame=true`, `mViewVisibility=0x4`, no relayout or draw outstanding) but is
never composited. Its `WindowStateAnimator` showed `mDrawState=DRAW_PENDING`,
`mEnterAnimationPending=true`, `mShownAlpha=0.0` against a target of `mAlpha=1.0`,
and `isOnScreen=false`; the Activity was `mAppStopped=true` with
`mVisibleRequested=false`, and the window was absent from
`mVisibleWindowsWithDisplayId`. A window composited at alpha 0 contributes no
pixels, which alone yields a black screen — and because WMS only advances the
enter animation once the Activity reaches RESUMED, an animation that never starts
leaves the window at 0.0 indefinitely.

`MainActivity.onCreate` now calls `window.setWindowAnimations(0)` before the first
view is added, which removes the window's enter animation and therefore the alpha
ramp. The window is then composited at full alpha as soon as it is drawn, instead
of waiting for an animation that the stopped Activity never triggers.

This also rules out the alternative reading of rc10: Faceboost (Ufoex/Faceboost),
a WebView-based Facebook client that runs correctly on this device, also builds its
platform WebView inside the composable factory and uses the same
`setDecorFitsSystemWindows(false)` + `enableEdgeToEdge()` + `setContent` pattern.
WebView construction is therefore not what prevents the first frame.

## 0.2.1-rc10 — first paint no longer depends on WebView construction

The app's Activity is created and the window exists, but no frame is ever produced
(`reportedDrawn=false`, `mNumDrawnWindows=0`) while the process is alive and idle.
WebView itself is healthy (`com.google.android.webview` 158.0.8127.92, installed and
enabled), so the remaining suspect is construction work inside the first
composition pass: `NobookWebView` builds the platform `WebView` in the composable
factory, and `NobookWV` only paints `SplashLoading` after that composition
completes. A slow `WebView`/provider initialisation therefore leaves the window
with no frame at all.

`NobookWV` now paints the Compose loading state on the first frame and mounts the
platform WebView on a following frame (`webViewMounted`, set after a short delay).
If construction is slow, the user sees the loading state rather than a black
screen; if it is fast, the feed appears exactly as before.

`CookieManager.getInstance()` and `flush()` — both known to block on first use —
also moved off the UI thread inside `onCreated`; `setAcceptThirdPartyCookies` stays
on the UI thread since it touches the WebView directly.

## 0.2.1-rc9 — startup diagnostics (no user-facing change)

rc8 was installed and launched (`am start` succeeded, process alive), yet produced
no log output at all: `logcat | grep nobook` was empty and the Activity record
showed `STOPPED`, `mVisible=false`, `reportedDrawn=false`, `startingSurface=null`.

The likely cause is ordering inside `StartupTrace.appendLine`: the milestone line
was written to app-private storage, then app-specific external storage, then the
`Downloads` mirror, and only *then* emitted via `Log.d`. A synchronous write on
FUSE (first-time directory creation) can stall indefinitely, which would block the
main thread before any log line existed — invisible in `logcat`, and consistent
with a black window that never draws.

`Log.d` is now the first statement of `appendLine`, before the file writes. The
file mirrors are unchanged and still best-effort, so a stall now leaves a log line
naming the stage it reached.

## 0.2.1-rc8 — startup diagnostics (no user-facing change)

Same build as rc7, with the diagnostic channel repaired. On the test device
`/sdcard/Downloads` does not exist, so creating `Downloads/Nobook/` fails with a
`SecurityException` that was silently swallowed — the trace was going only to the
app-private directory, which cannot be read on a release build.

Each milestone line is now also written to `getExternalFilesDir(null)`
(`/sdcard/Android/data/com.ycngmn.nobook/files/nobook-trace.txt`), which needs
no permission and is readable by the ADB shell user, and emitted through
`Log.d("NobookStartup", …)`, which is readable from `logcat` without any
permissions. The `Downloads/Nobook/` mirror is kept as a best-effort extra.

The `runBlocking` removal from `SettingsViewModel` and the rest of the
instrumentation are unchanged from rc7.

## 0.2.1-rc7 — startup diagnostics (no user-facing change)

rc6 was assembled from a tree that had lost an earlier fix: `SettingsViewModel`
still did `runBlocking { dataStore.prefs.first() }` on the main thread while the
prefs were being read into `stateIn` initial values. That is a blocking disk
read during composition, and it can stall the main thread before the first
frame — exactly the kind of silent hang the diagnostics exist to catch. rc7
restores the literal-default version (17 `initialValue`s, no `runBlocking`,
no `first()` import), which compiled and shipped in rc4.

The instrumentation from rc6 is unchanged: `app-oncreate-enter` as the first
statement of `Application.onCreate()`, the milestone trace, the 15-second
watchdog dialog, crash reports, and the mirror of all of it into
`Downloads/Nobook/` so it can be read on the device.

## 0.2.1-rc6 — startup diagnostics (no user-facing change)

Same diagnostic build as rc5, with one fix: `NobookApp` is now actually
registered in the manifest (`android:name=".NobookApp"`). In rc5 the class was
shipped but never instantiated, so the trace, the stall watchdog and the crash
reporter were all inert — which is why rc5 produced no observable output at all.

- `app-oncreate-enter` is written as the first statement of
  `Application.onCreate()`, before `filesDir` exists, so a line is recorded even
  if initialization fails immediately afterwards.
- Milestones continue through `app-oncreate-end` → `activity-oncreate-enter` →
  `activity-oncreate-super` → `set-content-complete` → `composition-body` →
  `webview-oncreated` → `ready`.
- Trace and crash reports are mirrored to `Downloads/Nobook/` so they can be
  read on the device (release builds are not debuggable).
- A 15-second watchdog shows a dialog with the last recorded stage if startup
  never reaches `ready`.

## 0.2.1-rc5 — startup diagnostics (no user-facing change)

This build exists to locate why the app opens to a black screen. Nothing in the
feed, blocking or Messenger behaviour changes.

- Every startup milestone (`app-oncreate-end` → `activity-oncreate-enter` →
  `activity-oncreate-super` → `set-content-complete` → `composition-body` →
  `webview-oncreated` → `ready`) is appended to `nobook-trace.txt`.
- The same lines are mirrored to `Downloads/Nobook/nobook-trace.txt` so the
  trace can be read on the device without `run-as` (release builds are not
  debuggable).
- A 15-second watchdog shows a dialog with the last recorded stage if startup
  never reaches `ready`, instead of hanging silently.
- Uncaught exceptions are written to `nobook-crash-<millis>.txt` (app-private
  and mirrored to `Downloads/Nobook/`) and shown in a dialog with the first
  frames.

## 0.2.0 — distraction-free feed, Messenger calling, tracked-request blocking

### Feed
- Blocked sponsored posts, suggested posts, reels, stories, People You May Know
  and Groups posts are now enforced twice: the existing DOM scripts hide them,
  and a curated network-level blocklist rejects the ad and tracker requests
  behind them. Toggle under *Block trackers*.
- New optional filters: AI-generated posts and Marketplace recommendations
  (both off by default).
- New in-feed **Calls** pill and a redirect of the mobile Messages tab to a
  desktop Messages view.

### Messenger calling
- Calls now work: camera and microphone access is granted to Facebook's and
  Messenger's own HTTPS pages, `window.open()` creates a real popup window for
  the call page, and the app requests `CAMERA`/`RECORD_AUDIO` at runtime.
- `MODIFY_AUDIO_SETTINGS` is added so device selection does not fail with
  `NotReadableError`.
- Messages links (`facebook.com/messages`, `m.me`, `messenger.com`,
  `fb-messenger://`) open in a dedicated full-screen desktop Messages activity
  instead of the mobile layout, which Facebook refuses to render.

### Fixes
- Scripts are bundled in the APK instead of being fetched from the archived
  upstream repository, so shipped JavaScript and shipped APK always match.
- Release workflow installs Android 16 (API 36) platform and build-tools,
  zip-aligns the APK, signs it, and verifies the signature before publishing.
- Release pipeline publishes exactly one signed APK; no debug or checksum files.
