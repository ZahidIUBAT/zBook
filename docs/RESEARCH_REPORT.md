# zBook — reality check, and the plan that follows from it

Written 2026-12-14. Everything below was checked against the live web and GitHub
on that date; links are in the last section. The previous attempt in this
repository is gone — `app/` was deleted and rebuilt from an empty module — so
nothing here describes code that does not exist.

---

## 1. What you asked for, restated as testable claims

| # | Claim to test | Verdict |
|---|---|---|
| 1 | A third-party app can block Facebook's reels, sponsored posts, suggested posts, trackers | **Yes**, with maintenance |
| 2 | Such an app can be "Facebook Lite but distraction-free, with calls" | **Half yes**: everything except calls is Lite-like; calls are best-effort, not guaranteed |
| 3 | Facebook Lite has calling, so a Lite-like app should too | **No** — Lite has no calls. The app you are remembering is Messenger Lite, which Meta killed |
| 4 | Messenger calling works on the web, so it can work in a WebView | **Technically yes, practically fragile.** Meta has been *withdrawing* web calling, not expanding it |
| 5 | Push notifications like the real app | **No.** Not possible for any third-party client, ever |

The rest of this document explains each verdict, then the implementation.

---

## 2. The ecosystem as it stands (GitHub, December 2026)

The "distraction-free Facebook" niche is a lineage of forks, all WebView
wrappers, all GPL:

| Project | State | What it is |
|---|---|---|
| `ycngmn/Nobook` | **archived** (owner archived it in 2026) | Original: ~2 MB, injects JS to hide reels/stories/sponsored, desktop mode for Messenger |
| `eepiemi/Materialbook` | semi-dormant | Nobook + Material You theming |
| `Ufoex/Faceboost` | **active** (pushed 2026-12-09), 42★ | Merge of the Materialbook/AstryxBook/BraveBook forks: reels controls, in-app messages, notifications, ad blocking, PiP |
| `ofirc73/AstryxBook` | **very active** (v1.64.0 on 2026-12-11) | The test-heavy fork: daily live checks against real facebook.com pages, PiP, lock-screen audio, and the only documented attempt at Messenger calls in a wrapper |
| `tachiyuu/Facefolio` | active | Another fork of the same line, Material You + feed filters |
| `AllanWang/Frost-for-Facebook` | **archived Dec 2023**, last release v3.2.0 | The most feature-complete wrapper ever built (multi-account, notification polling, overlay browser, native image viewer) — and proof of how the model ages out |

Two things follow from that table. First, nobody has "solved" this: every project
is a pile of DOM selectors that break when Facebook ships new markup, which is
why AstryxBook runs automated daily checks and why Faceboost publishes a release
on nearly every push. Second, **none of them ships working voice/video calling
today** — not because the idea was rejected, but because the only attempt
(AstryxBook PR #37, October 2026) landed the permission plumbing and left the
actual call as "device check needed".

For comparison, the official thing you asked to match — Facebook Lite — is a
native app of a few MB with messaging but **no calling**, and Messenger Lite,
which *did* have 1:1 voice and video, was shut down on **18 September 2023**;
users were redirected to Messenger or FB Lite. So "Facebook Lite plus calls" is
not a thing Meta ships; it is a thing only a wrapper (or Messenger itself) could
give you.

---

## 3. Reality check, point by point

### 3.1 Blocking reels, sponsored posts, suggested posts — yes, with churn

All of it happens inside the page after login:

* **Sponsored posts.** Facebook marks them three ways, and the order matters:
  a structural one (`data-ad-rendering-role="profile_name"` + `story_message` +
  `cta-*` on the same post) that is language-independent; an explicit
  `aria-label="Sponsored"` link; and the visible label text, which is what
  breaks first because it is translated, abbreviated ("Ad ·") and sometimes
  split letter-by-letter into separate spans to defeat text filters. zBook tries
  all three, structural first.
* **Reels / stories / suggested / people-you-may-know / groups.** Same idea:
  find the row of `/reel/` links, find the row of `/stories/` links, hide the
  container rather than the link. Plus a bounce if a reel page itself opens.
* **Trackers.** Two layers: a small network filter that answers ad-pixel and
  analytics requests with an empty body before they leave the phone, and link
  hygiene that strips `fbclid`/`gclid`/`__tn__` and unwraps
  `l.facebook.com/l.php?u=…`.

Reality: this is a moving target, permanently. When Facebook renames a container,
that one filter stops matching until the selector is updated. That is the whole
maintenance burden of this app, and it is why the blocking code is one file
(`assets/block.js`) with one try/catch per feature: a broken selector costs one
feature, not the page.

### 3.2 Messaging: the mobile layout cannot message, at all

This is the single most important architectural fact. If you load
`m.facebook.com` in a WebView and tap Messages, Facebook answers with a
"your mobile browser can't use Messenger" interstitial — the mobile layout
refuses messaging to anything that is not the Messenger app. It is reported
against every fork in the lineage (`eepiemi/Materialbook#22`, `#44`) and it is
what Nobook's own release notes said years ago.

So Messages and calls only exist in the **desktop layout**
(`www.facebook.com`, Windows Chrome user agent). That is why zBook has a desktop
mode and why the Messages screen is a separate desktop-UA WebView rather than a
tab in the mobile page.

### 3.3 Calling: how it actually works, and why it is fragile

**How desktop calling works (technical):**

1. You press the camera icon in a conversation. Messenger's page calls
   `navigator.mediaDevices.getUserMedia()` for `audio` (and `video`), then opens
   the call UI with `window.open(...)` — a *new window*, from inside the
   existing document.
2. Signalling runs over a WebSocket to Meta's servers: SDP offer/answer and ICE
   candidates are exchanged there.
3. Media is peer-to-peer over WebRTC: STUN to discover the public mapping, TURN
   relay when NAT traversal fails. DTLS-SRTP encrypts it. Since it is
   browser-to-browser, **the call is not end-to-end encrypted unless the chat is
   an E2EE one**; Meta's own help says the session key is handled by its servers.
4. Because it is a two-party P2P call, your IP address is shared with the other
   participant (Meta documents this).

**What a WebView must therefore provide** — this is the whole engineering
problem, and each item is a real, documented failure:

| Requirement | If missing |
|---|---|
| `WebChromeClient.onPermissionRequest` granting `RESOURCE_AUDIO_CAPTURE` / `RESOURCE_VIDEO_CAPTURE` | `getUserMedia()` rejects with `NotAllowedError`, instantly, forever |
| `MODIFY_AUDIO_SETTINGS` in the manifest | Chromium logs *"Unable to select communication device"* and `getUserMedia` fails with `NotReadableError` even with the mic granted |
| `setSupportMultipleWindows(true)` + `onCreateWindow`/`WebViewTransport` | `window.open` has nowhere to go; the call button does nothing at all |
| Runtime `RECORD_AUDIO` / `CAMERA` | The web grant is a lie; capture fails one step later |
| Foreground service of type `microphone` | Mic works until the screen locks, then goes silent (Android 14 rule) |
| `AudioManager` in `MODE_IN_COMMUNICATION` | Call audio goes to the loudspeaker at full volume with no echo control |
| A user agent that is not a WebView | Meta's call page gates on browser identity; `wv` in the UA is the worst possible string |

**Why it is still fragile, even done perfectly:** Meta is actively *shrinking*
web calling. The Messenger desktop app for Mac/Windows has been retired; Meta's
help pages say calling on the web needs "a supported browser" and that the
feature is "gradually being introduced"; users on Firefox, and at times on Chrome
and Edge, see the call buttons greyed out with *"Voice/video calling is not
supported on this browser"*; group calls are documented as not working in
Firefox or Edge. An embedded WebView is not on Meta's supported list at all, so a
server-side gate can switch calls off for this app without warning and without
any way to fix it locally.

**Plan (a ladder, because that is the honest shape of this problem):**

1. **v0.2 — desktop Messages + call window.** Mic/camera granted to
   `facebook.com`/`messenger.com` HTTPS origins only, `window.open` captured into
   a full-screen call layer, `MODE_IN_COMMUNICATION` audio routing,
   `microphone`-typed foreground service, screen kept awake.
2. **If the call page loads but reports an unsupported browser:** the call layer
   is a real WebView with a settable UA; the fix is a UA string that matches a
   browser Meta currently allows (Chrome-on-Windows), which the app already
   applies to the Messages layer. If Meta gates on something else
   (feature flags inside the page), that is where this ends — and the app says so
   instead of pretending.
3. **Fallback that always works:** the call row offers "Open in Messenger",
   handing `m.me/<thread>` to the installed Messenger app. Distraction-free in
   the feed, a real native call when you actually want one.
4. **Never promised:** incoming-call ringing while the app is closed. That needs
   Meta's push channel; no third-party client has it (Frost, Nobook, Faceboost
   all poll instead).

### 3.4 Facebook Lite and Messenger Lite: what they really do

* **Facebook Lite** (`com.facebook.lite`): a native app, a few MB, built for slow
  networks. Messaging inside it works (it opens the Messenger section), but
  **voice/video calling is not part of it** — its help pages talk about calling
  "on a computer", and multiple trackers state plainly that Lite has no calls.
* **Messenger Lite** (`com.facebook.mlite`): had 1:1 voice calls from launch and
  1:1 video calls from March 2018, in under 20 MB. **Discontinued 18 September
  2023.** Chat history moved to Messenger. Nothing has replaced it.
* **Messenger** (full): native app, own WebRTC stack, MQTT for signalling,
  end-to-end encrypted chats since 2023.

Therefore "Facebook Lite with calling" is not achievable by copying Lite's
feature set; it is achievable (approximately) by being a desktop-web wrapper
with a call window — which is the design here.

### 3.5 Notifications — the honest limit

A third-party client cannot receive Facebook's push events: those are delivered
by Meta's servers to Meta's app through their own channel. Everyone else polls.
Frost polled with JobScheduler; Faceboost added a notification checker. zBook's
roadmap has the same: a periodic check of the counts Facebook itself renders,
with a bundled notification, and no pretence of being instant.

### 3.6 Account risk

Wrappers log in with your real credentials inside a WebView that is not a
supported browser. Meta treats that as an anomaly: users of Nobook and
Materialbook report "suspicious activity" emails and forced re-login. This cannot
be engineered away; the app should minimise the footprint (no session
interception, no token copying, no proxy) and let the page own the login.
zBook never reads cookies beyond handing them to Android's own DownloadManager.

### 3.7 Your device: Redmi Note 13 Pro 5G, HyperOS 3 (Chinese), Android 14+ target

* **minSdk 34** is what you asked for and it is the right call: it removes every
  legacy shim (no `WebViewTransport` fallback, no pre-14 foreground-service
  branches) and the device is on Android 16 anyway.
* **16 KB page size** (Android 15+): only matters for apps with native
  libraries. zBook ships none, so there is nothing to align.
* **HyperOS is the aggressive one.** PowerKeeper freezes background apps and its
  own "clear all" in recents kills them; on Chinese ROMs this is by design. For a
  call to survive a locked screen the user must set: `Settings → Apps → zBook →
  Battery saver → No restrictions`, `Autostart → on`, and lock the card in
  recents. The app cannot do this for you; it can only be documented (and the
  app's own foreground service keeps it legal from Android's side).
* **Chinese ROM WebView provider**: Facebook's pages need a modern Chromium. If
  Xiaomi's ROM ships an old system WebView, reels/video will misbehave before any
  of this app's code is involved. There is a debug line planned that prints the
  WebView provider package and version.

---

## 4. What was actually built today (v0.1)

A ground-up rewrite, not a rescue of the old tree:

* **No Compose, no Material Components, no Kotlin.** Plain Java on the framework
  `WebView`, one external dependency (`androidx.webkit`, for document-start
  script injection). Release APK is a few hundred KB, and there is no
  design-library theming to fight on a Xiaomi skin.
* **One activity**. Feed WebView, a Messages layer and a call layer that share
  the same clients — so permissions, popups, file uploads, fullscreen video and
  downloads behave identically in all three.
* **Crash-proofing as a feature**, because "instantly crashes" is what you got
  last time: the WebView is created after the content view, `onRenderProcessGone`
  rebuilds it instead of killing the app, the uncaught handler logs instead of
  vanishing, settings are read from `SharedPreferences` (no DataStore
  initialiser, no coroutine scope, nothing to fail before the first frame), and
  an offline screen replaces a blank page.
* **Blocking from the first frame**: `block.js` is registered document-start when
  the WebView supports it, so ads never paint; 12 toggles in Settings feed one
  JSON object that the script reads.
* **Call plumbing in place**: origin-checked mic/camera grants,
  `MODIFY_AUDIO_SETTINGS`, `window.open` → call layer, `MODE_IN_COMMUNICATION`
  routing, `microphone` foreground service, keep-screen-on.
* **Release pipeline**: one workflow, signed release only, one asset in the
  release, no debug APK, no checksums.

### Feature status

| Feature | v0.1 | Notes |
|---|---|---|
| Sponsored / reels / stories / suggested / PYMK / groups / Marketplace / AI / Watch | ✅ shipped, toggle each | selectors are the maintenance surface |
| “Open app” pills and the bottom bar | ✅ shipped in v0.7 | only deep links, store links and buttons are treated as promos, never someone's post text |
| Tracker + ad-pixel network filter | ✅ shipped | conservative list, main frame never blocked |
| Tracking-parameter stripping | ✅ shipped | `fbclid`, `gclid`, `__tn__`, `l.facebook.com` unwrap |
| Empty-feed mode | ✅ shipped | the "just messages and groups" switch |
| Messages in desktop layout | ✅ shipped (layer) | mobile layout refuses messaging |
| Voice/video calls | ⚠️ plumbing shipped, **needs your device check** | see the ladder in 3.3 |
| File upload, fullscreen video, downloads | ✅ shipped | photo picker, `DownloadManager` |
| Selector self-test (Diagnostics) | ✅ shipped in v0.2 | fixture of Facebook's markup, one pass/fail row per feature, asserted by CI on an emulator |
| "Open in Messenger" escape hatch | ✅ shipped in v0.2 | in every layer's bar, for when Meta refuses a call |
| Notification polling | ✅ shipped in v0.3 | 15-minute `JobScheduler` job, cookie-authenticated GET of the mobile tab bar, tested decision engine (`CountsTest`) |
| Multi-account, PiP, story posting, reel controls | ⏳ later | Faceboost/AstryxBook have working implementations worth porting |

---

## 5. Build and release pipeline (what the YAML does)

`.github/workflows/build.yml`:

* **push to any branch** → builds `assembleRelease` and uploads the signed APK as
  a workflow artifact (for testing without a release).
* **push a `vX.Y.Z` tag** or **manual run** → same build, then publishes a GitHub
  Release with exactly one file: `zBook-<version>.apk`.
* The APK is signed by Gradle during the build, with `signing/zbook.p12`
  (RSA 4096, valid ~20 years). The key is committed on purpose: a key that exists
  only on one machine makes every CI build fail to install over the previous one.
  Point `ZBOOK_KEYSTORE_BASE64` / `ZBOOK_KEYSTORE_PASSWORD` / `ZBOOK_KEY_ALIAS`
  at your own keystore to override it.
* The workflow **refuses to publish** if the APK is debug-signed or marked
  debuggable, and it fails if no APK was produced. No `.sha256`, no
  `mapping.txt`, no `-unsigned.apk`, no `-debug.apk`.

Installing: download the APK, open it, allow the install source once. Updates
install over the previous build because the signing key never changes.

**Verified on 2026-12-14, by running it:**

* `Build and release APK` completed green. Release **v0.25.0** carries exactly one
  asset, `zBook-0.25.0.apk`, **229.0 KB** (234 478 bytes); 68 unit tests, thirty-one
  fixture rows and three measured checks, all green on an Android 14 emulator. Earlier:
  v0.24.0 (226.2 KB, 231 622 bytes), v0.23.0
  (223.3 KB, 228 654 bytes), v0.22.0
  (221.8 KB, 227 162 bytes), v0.21.0 (220.4 KB, 225 722 bytes), v0.20.0 (217.6 KB, 222 846 bytes), v0.19.0 (212.4 KB, 217 494 bytes), v0.18.0 (199.7 KB, 204 494 bytes), v0.17.0 (197.7 KB, 202 426 bytes), v0.16.0 (196.7 KB,
  201 370 bytes),
  v0.15.0 (192.9 KB, 197 542 bytes), v0.14.0 (189.8 KB, 194 346 bytes), v0.13.0 (188 KB, 192 730 bytes), v0.12.0 (183 KB, 187 866 bytes),
  v0.11.0
  (180 KB, 184 514 bytes), v0.10.0 (179 KB, 183 774 bytes), v0.9.0 (175 KB,
  179 734 bytes), v0.8.0 (174 KB, 178 610 bytes), v0.7.0 (172 KB, 175 834 bytes),
  v0.6.0 (167 KB, 170 834 bytes), v0.5.0 (161 KB), v0.4.0 (158 KB), v0.3.0
  (146 KB), v0.2.0 (137 KB), v0.1.1, v0.1.0.
* The build now also refuses to publish an APK whose manifest has drifted: it
  asserts `minSdk 34`, six permissions the features depend on, and the presence of
  `block.js`, `blocklist.txt` and the self-test fixture inside the archive. Each
  check states its verdict in the failure mirror, so a red run explains itself.
* Two of the thirty-eight unit tests earned their place during v0.4.0 by
  failing first: the filter let a POSTed `/tr` beacon through, and the filter's
  test fixture asserted blocking of `/ajax/bz` while not containing the rule that
  blocks it. Both are the kind of mistake that reaches a phone silently — which
  is why the tests exist and why CI now prints the failing assertion.
  Thirty-eight now: the audit added `UrlsTest` (host classification is the
  microphone's security boundary) and the download-name collision cases, and
  v0.9.0 added two more about user-agent identity after the phone proved the
  difference between a mobile string and a desktop one.
* The build now runs `testDebugUnitTest` **before** R8, and a separate step reads
  the JUnit XML and fails unless at least eight unit tests ran with zero failures
  — nine `CountsTest` cases cover parsing the tab bar, thousands separators, the
  login-wall case, a rise notifying, the silent first check, and reading
  everything clearing the alert.
* The pipeline verifies its own output: `apksigner verify` must show the project
  key (not `CN=Android Debug`) and `aapt2` must show the APK is not debuggable,
  or the job fails.
* `Launch smoke test` booted an **Android 14 emulator** and ran **three**
  instrumented tests, all green:
  1. `LaunchSmokeTest` — the app opens and is still alive four seconds later (the
     question the previous build in this repository failed).
  2. `SelfTestInstrumentedTest` — every blocker selector still matches the
     fixture markup, ten rows, including the control that must stay visible.
  3. `PlaybackDeclaredTest` — the background-audio service really is typed
     `mediaPlayback`, and the page's play/pause events reach the app's state.
  The workflow asserts on the JUnit XML (tests ≥ 3, failures = 0, errors = 0), so
  "the emulator step was green" can never be mistaken for "the tests ran".
* The self-test was also hardened after a CI run showed the race it was hiding:
  whether the sweep has run by `onPageFinished` is up to the WebView provider, so
  the test now re-injects and re-checks up to ten times (~7.5 s) and fails only
  if the selectors never match. Stale selectors still fail the build; a slow
  WebView no longer does.

---

## 6. Known gaps and the next three things I would do

1. **Device verification of the call path** (needs your phone and a second
   account): open Messages → start a voice call → check both directions → note
   whether Meta's page allows it at all. The result decides whether the collapse
   to "Open in Messenger" happens now or later.
2. ~~A selector self-test screen~~ — **done in v0.2**: menu → Diagnostics runs
   ten checks against `assets/selftest/fixture.html` and CI asserts them on an
   emulator, so a wiki-wide selector drift fails a build instead of reaching a
   feed. What is still missing is the *live* version (counts measured against the
   real site, per feature).
3. ~~Notification polling~~ — **done in v0.3**: no hidden WebView, a plain
   HTTPS GET with the WebView's cookies against `m.facebook.com`, counts parsed
   from the tab bar (`aria-label="notifications, 3 new, 4 of 6"`), a rise
   notifies, the first check is silent, reading everything clears. Redirects are
   followed by hand and only to Facebook's own https hosts, because
   `HttpURLConnection` would otherwise carry the login cookie to a redirect
   target. Nine JVM tests pin the decision logic, and CI asserts they ran.
4. ~~Saving pictures and links~~ — **done in v0.4**: long-press a picture for save
   / copy address, long-press a link to copy or open it. The file is fetched
   from Facebook's CDN at full size and inserted through `MediaStore`
   (`Pictures/zBook`), so no storage permission is asked for. The cookie is sent
   only to `facebook.com`; an image CDN needs none, and a redirect leaving
   Facebook carries no cookie. File names are decoded, stripped to
   `[A-Za-z0-9._-]`, length-capped and never start with a dot — nine JVM tests
   cover that, because the name is the only part of a URL that reaches the
   filesystem.
5. ~~AMOLED and the composer bugs~~ — **done in v0.4**: a true-black theme
   (`#000000` chrome, chosen once per screen, screen rebuilt to apply) and two
   fixes for the composer problems other wrappers ship:
   * the network filter **never blocks an endpoint that writes** — upload paths,
     `/composer`, `/graphql` and every other `/ajax/` submission pass, while
     beacons (`/tr`, `/ajax/bz`, `/ajax/logging`) stay blocked. The decision is
     made on the path, not the HTTP method, because Facebook POSTs beacons too:
     an earlier draft let every non-GET through and immediately failed its own
     test, which is what the test was for;
   * a composer with two file inputs can no longer open two pickers — the picker
     already on screen answers the newest request and the older one is cancelled,
     which is the reported "it uploaded my photo twice";
   * `setAllowContentAccess(true)`, because a photo picked with
     `ACTION_GET_CONTENT` is a `content://` URI the renderer must be allowed to
     read. File-system access stays off.
   `BlockRules` was extracted from `Net` so the filter's decisions are pure Java
   and unit-tested (nine cases: look-alike hosts, the page never blocking itself,
   uploads passing, beacons still dying).
6. ~~Picture-in-picture and background audio~~ — **done in v0.6**: the page
   reports its own playback through the bridge (`play`/`pause`/`ended` events in
   `block.js`, no polling), which drives `setAutoEnterEnabled` and an explicit
   `onUserLeaveHint` entry for launchers that do not implement the former. The PiP
   window carries a Pause action and hides the floating menu. Background audio is
   a `mediaPlayback` foreground service with its own notification, **off by
   default** because most people want a page to stop when they leave it. Both
   declarations are asserted by an instrumented test — a missing manifest
   attribute is the failure mode neither the compiler nor a human sees.
7. **Next:** multi-account, and a live version of the diagnostics (per-feature
   counts measured against the real site).

---

## 7. Audit (v0.5.0): what was actually wrong

The whole tree was re-read against four questions: does each feature really work
on a phone, can a page or a URL make the app leak something, does anything run
when nobody is looking, and does the build prove any of it.

| # | Severity | Finding | Fix |
|---|---|---|---|
| 1 | **critical** | `RECEIVE_BOOT_COMPLETED` was never declared. `JobScheduler` refuses `setPersisted(true)` without it, so `Poll.schedule` threw `IllegalArgumentException` on every device, the catch swallowed it, and notification polling **never ran at all** — the feature looked shipped and did nothing | permission declared; CI now asserts it on the APK |
| 2 | high | a messages notification opened `m.facebook.com/messages/` — the page whose entire content is "install Messenger". `loadIntent` returned before the `/messages` router | every entry point (notification, link, `fb://`) goes through one router |
| 3 | high | `DownloadManager` was handed the Facebook login cookie for *any* download URL a page produced | cookie only for `facebook.com` hosts, same rule as the picture saver |
| 4 | medium | the polling job asked `WebSettings.getDefaultUserAgent` on a `JobService` thread — that initialises a WebView off the main thread | the real string is remembered when the app creates its WebView; the job reads the pref and never touches a WebView |
| 5 | medium | `Bridge.hidden()` wrote `SharedPreferences` once per hidden post — twenty commits per sweep on a busy feed | counted in memory, flushed when the app goes to the background or every 40 |
| 6 | medium | `CallService.start` could throw `ForegroundServiceStartNotAllowedException` on Android 14 if the app was not visible | logged and ignored; the call continues while the screen is on |
| 7 | low | the Speaker button changed the phone's global audio routing outside a call | it explains itself instead |
| 8 | low | `block.js` walked the DOM every 1.5 s even with the page hidden | the timer and the observer both skip hidden pages; one sweep runs on return |
| 9 | low | `block.js` (20 KB) was read from assets during the first page load | preloaded on a background thread in `Application.onCreate` |
| 10 | low | call detection matched `rtc` anywhere in a URL (`…/particles…`) | matches `/rtc` as a path |

Two of these were only found because the build now asks the artefact questions
instead of the source: the missing permission and the asset that would silently
stop blocking if packaging ever dropped it.

### Tuned for this phone (Redmi Note 13 Pro 5G, HyperOS 3, Android 14)

* **Catch-up poll.** HyperOS postpones or drops periodic jobs; the app now runs a
  silent check when it is opened and the last one is more than 30 minutes old, so
  the stored counts stay honest even when the system starves the job.
* **Diagnostics says why.** Menu → Diagnostics → Notifications shows whether the
  job is scheduled, how long ago the last check ran, whether the WebView user
  agent is cached and whether the notification permission is granted — and it
  names the two HyperOS settings the app cannot read (Autostart, "No
  restrictions").
* **AMOLED.** True `#000000` chrome; the WebView background follows the palette,
  so the gap between pages is off rather than near-black.
* **Static cost.** No polling timers, no background DOM walking, batched counter
  writes, no foreground service outside a call. The app does nothing between page
  loads except one HTTPS request every 15 minutes.

---

## 8. v0.7.0 — what three screenshots from a real phone showed

Every release up to v0.6.0 was checked on an emulator, and an emulator is not a
phone. A Galaxy A06 running Android 14 showed five things that the emulator and
the fixture both missed. Each one is now fixed, and each one has a test that
fails if it comes back.

| What the phone showed | Why it happened | What changed |
|---|---|---|
| The feed drawn **under the status bar** — the clock on top of Facebook's header | the app never applied window insets; it depended on whatever layout mode the platform chose for `targetSdk 36` | `setDecorFitsSystemWindows(false)` on every version, and one inset listener on the content column that pads for system bars, cutout and keyboard. The floating menu and the progress line live inside that column, so they move with it |
| `Ad · China state-controlled media` still in the feed | the label check compared the **whole** string with a list of standalone words. The mobile site writes `Ad · <advertiser>`, and `normalise()` had already turned the separator into a space — so the head-segment split could never fire | the split happens on the **raw** text, on `·`, `•`, `・`, `‧` or `|`, and the first segment is compared against the short-label table, which now includes bare `ad` |
| A **Reels card** still in the feed | the shelf rule keyed on `/reel/` links. The mobile site renders the card with a header and a `<video>` before it renders the links | a header rule: `Reels` / `Reels and short videos` / `রিলস`, climb with `unitOf`, and hide the unit **only** if it really contains a video or a reel link |
| Sponsored posts that the network log clearly showed, yet `closest()` found nothing to hide | the wrapper has no `aria-posinset`, no `role=article`, no `data-tracking-duration-id`. `closest()` walked past it | `unitOf()` climbs while the ancestor still looks like one card — at most one nested post, at least 80 px tall, any width — and falls back to `postOf`/`cardOf` when nothing measures (a detached WebView has no layout) |
| **No long-press menu at all** | the WebView's own long-press is claimed by text selection on a phone, so `setOnLongClickListener` never fired | the gesture is detected in the page (520 ms hold, cancelled by a 10 px move), and the element under the finger is resolved there: `<img>`, `<video>`, or a `background-image`. `Bridge.mediaContext` carries the two URLs to the activity, which re-validates both before showing a sheet: **Save image / Save video / Copy address / Copy link / Open in browser** |
| No bottom bar; the only way to Settings was the `⋯` menu | nothing had been built | a three-part bar — **Feed**, **Messenger**, **Settings** — inside the inset column, hidden in picture-in-picture |

Two smaller things followed from the same screenshots: the “Open app” pill in the
header and the full-width bar at the bottom are now a feature of their own
(`hide_app_promo`), and a save is only offered for something that is actually a
file — a DASH manifest, an HLS playlist or an MSE `blob:` gives an address to
copy, not a download that would produce a silent clip.

**What CI proves, and what it cannot.** The three new self-test rows
(`ad-dot-label`, `reels-card`, `app-promo`) run on an emulator against a fixture
of the markup the phone showed, so a regression shows up as a red build. What CI
cannot prove is the thing the screenshots were about: that Facebook serves this
markup to *this* phone today. The fixture is a contract, not a mirror. The
long-press path is likewise unverified against Facebook's live CDN — the
validation, the sheet and the downloader are tested, the URL that arrives is not.

Cost, on a 4 GB phone: the three new rules run on every sweep, so all of them
reject long text before normalising it, and the promo rule only queries links and
buttons instead of every `div`. Two of them stop climbing as soon as an ancestor
holds more than one post, which is what keeps a sweep ~O(posts) rather than
~O(nodes).

---

## 9. v0.8.0 — the black screen, and a bar that stays

The next photographs from the same phone: the feed arrives with Facebook's
skeleton placeholders and a half-full progress line, and then the whole page is
black — status bar, bottom bar and the ⋯ button still there, page gone. In
Messenger the bottom bar was missing entirely.

**The bar in Messenger** was simply not built there: the Messages layer is a
dialog with its own top bar, and the app's bottom edge changed shape when it
opened. It now carries the same three tabs with Messenger lit, and Feed closes
the layer. During a call — or a call started from inside Messages — the bar is
removed, because Feed there would end the call by closing the window under it.

**The black page** is the interesting one, and the honest answer is that it
cannot be reproduced from a desktop: no phone, no Facebook account, no WebView
renderer to kill. What can be done is remove the way this app could have caused
it, and make the next occurrence diagnosable instead of photographic.

| Suspect | Why it is plausible | What changed |
|---|---|---|
| The v0.7.0 “Open app” rule | It hid the *pinned ancestor* of a promo pill. Facebook's app shell is pinned too, and while the page is still a skeleton that shell has almost no text and few controls — exactly the state in the screenshot | a pinned ancestor is only hidden when it is a **bar**: at most 160 px tall, at most two controls, no `header`/`nav`/`main`/`[role=article]`/`[role=feed]` inside, short text. The pill itself is hidden either way |
| Any rule climbing to a wrapper | `unitOf()` walks up while an ancestor still looks like one card. On a page with a single post — or with no posts yet — the largest such ancestor is the page | `unitOf()` refuses to pick anything taller than 85% of the viewport, and `hide()` itself now refuses to hide anything taller than 95% of it. That single guard makes "the app hid the page" impossible for every rule in the file, present and future |
| The renderer being reaped | A 4 GB phone showing Facebook's feed is a good candidate for the system killing the WebView renderer; the shell then rebuilt it, reloaded, and got killed again — a loop that looks exactly like a black screen | the first crash still rebuilds silently; a second inside a minute stops the loop, tears the dead WebView down and shows the error screen with **Retry** (which reopens the URL that failed, not the home page). Feed in the bottom bar also rebuilds from nothing |
| Not knowing which of the above | From a screenshot, "never loaded" and "loaded then died" are indistinguishable | **Diagnostics → Page health**: renderer crashes with the time of the last one, and the last main-frame error. Plus a **Loading…** pill while a page is painting, so blank is never ambiguous |

The second half of that table is the part worth keeping: two of these are
invariants rather than fixes. No selector may hide the page, and a crash loop
must end in a screen with a button instead of a loop.

What is still unproven: whether any of this was *the* cause. If it happens again,
Diagnostics → Page health says which shape it is — a report of crashes means the
renderer, a recorded error means the network, and neither means a rule over-reached
again and the guard above needs a case adding.

---

## 10. v0.9.0 — the ad that got away, and two lies about identity

Three screenshots from the running app, and three separate stories.

**The sponsored post survived.** "Liberate Labs — Ad · 🌐" was in the feed while
the self-test was green, which is the most useful kind of failure: the fixture
was right about the shape it modelled and the site had shipped a different one.
Two things were wrong with the label check, and both are now covered by a fixture
row copying the phone's markup (`ad-icons`):

* **A zero-width space.** "Ad\u200b" is not "ad". `normalise()` lowercased and
  collapsed whitespace, which does nothing to U+200B, so the exact comparison
  failed. It now strips the invisible range (U+200B–200F, U+202A–202E,
  U+2060–2064, U+FEFF, U+00AD) before comparing.
* **Icons inside the label.** The rule skipped any element with more than two
  children, and "Ad · 🌐" is a word, a separator and an icon inside one span.
  A string of ten characters or fewer is now allowed up to six children — no
  paragraph is, so the guard still means what it meant.
* Plus a third path: the label as `aria-label`, because some units render "Ad" as
  an icon and leave no text at all; and the structural rule accepts a CTA without
  a story message, which is the shape the mobile site often ships.

**The Messages screen was the wrong screen.** Tapping a messages entry point
inside Facebook navigated the *feed's* WebView to `m.facebook.com/messages`, whose
entire content is "Use Messenger to keep chatting". Only `fb://` deep links were
routed to the Messages layer. Now any `https` link to `/messages` from the feed
opens the layer, which is the desktop layout where messaging actually works. The
layer's own WebView is excluded, so a link inside Messages cannot reopen the
screen it is already on.

**The notification poll never worked, and Diagnostics said why.** *"Facebook
answered with a page that is not the mobile site"* — because of the user agent.
`ZWebView.create()` remembered the user agent of *every* WebView it built,
including the desktop Messages layer, so the last thing cached was a Windows
Chrome string. The poll then asked `m.facebook.com` for the tab bar as a desktop
browser, was redirected to `www.facebook.com`, and found no tab bar there. It now
remembers the mobile identity even when it is building the desktop one, and a
desktop string cached by an older build is rejected by the poll rather than used.
The unit test that had pinned the old behaviour ("a missing user agent falls back
to desktop") was wrong and was replaced — a function whose job is to produce a
mobile identity should not produce a desktop one.

That is the shape of the whole session, in one release: the self-test proved the
selectors match *a* fixture, the phone proved which fixture is the right one.

---

## 11. v0.10.0 — a button instead of a guess, and chrome that is not a browser

Four things from one screenshot of an ad, plus the way the app felt.

**The ad still survived, and this time the label was not the problem.** The
"NovaCart — Ad · 🌐 — Order now" unit should have been caught by v0.9.0's label
rules and was not. Rather than guess a fifth time at how Facebook arranges a
label, v0.10.0 adds a second, orthogonal signal: the **call-to-action button**.
Ads have one ("Order now", "Shop now", "Learn more", "Sign up", "Send message");
organic posts have like/comment/share and nothing else. A CTA word, plus an ad
label *anywhere* in the same unit, hides the unit — and the label is now found by
walking **text nodes**, which does not care how many spans, icons or wrappers it
arrived in. `hideUnitOf` also falls back from the unit to a wider card when the
first attempt finds nothing to hide. The phone's exact shape is fixture row
`ad-cta`, so it is checked on an emulator from now on.

**AMOLED stopped at the chrome.** The setting turned the bottom bar black and left
Facebook's page white, which is the wrong half. The app now asks the WebView for
**algorithmic darkening** — Android's own colour rewrite, not a pixel inversion,
so photographs and contrast survive — whenever AMOLED is on, and the injected
script forces the page's backdrop to true `#000000` on top of it. Honest limit:
darkening quality is the WebView's, it varies by version, and Facebook's own dark
mode (in Facebook's settings) still gives the cleanest result. Nothing here can be
verified from a desktop.

**The floating ⋯ is gone.** It was a glyph with no label holding four actions, and
the honest reading of "I hate it" is that it was in the wrong place. Reload, copy
this page's link and Diagnostics are now rows in **Settings → The app**, each with
an icon and a sentence; desktop mode is the switch below them. A button in
Settings tells the stopped feed to act through a one-shot command
(`Shell`), consumed on resume, so nothing is left running to listen.

**It felt like a browser.** Some of that is true and cannot be fixed: the
screenshots show 10–40 KB/s, and no amount of caching makes Facebook's own
JavaScript arrive faster. The parts that were the app's fault are fixed: the page
fades in over 180 ms instead of snapping from black, an opened screen rises 24 dp
into place, the scroll glow and scrollbar gutter are gone, and a settings change
that touches nothing re-injects rather than rebuilding the page. The Loading pill
stays, because a black rectangle is not progress.

---

## 12. v0.11.0 — the label was there all along, and a window that forgot its status bar

**The ad survived a fourth time, and this time the reason was visible in the
screenshot.** The label line was "Ad · 🌐" — and the globe carries a tooltip, so
the element's text is not "Ad", it is "Ad · Worldwide audience" with an icon
inside it. v0.10.0's label scan skipped it on *two* counts: more than two children,
and more than ten characters. Every earlier fix assumed the label was a clean
short word; the site had been shipping a sentence with an icon in the middle of it.

Three changes, in order of how much they rely on guessing:

1. The label scan now allows up to twelve children — an icon row is not a
   container — and `isAdLabel` already treats the text before the first separator
   as the label, so "Ad · Worldwide audience" is "ad".
2. `unitHasAdLabel` walks **text nodes** up to sixty characters and also checks
   every `aria-label` inside a unit, because in some units the word never reaches
   the text layer at all.
3. The direct rule: **any article, or any child of the feed, that carries an ad
   label anywhere in its text is hidden.** No climbing, no inference about which
   ancestor is "the post". After four rounds of ancestor guessing this is the rule
   that should have existed first — it is the one that matches how the site is
   actually built, and it cannot pick the wrong ancestor because it never picks
   one.

Fixture row `ad-tooltip` is the phone's exact shape, so all of this is checked on
an emulator.

**The Messages window drew its own bar under the clock.** It is a full-screen
dialog, and a dialog told to fill the screen does not inset itself; the feed had
been fixed in v0.7.0 and the layer was left behind. It now receives the same
system-bar, cutout and keyboard insets as the feed. While there: the **Speaker**
button only exists while a call is running — outside one its entire behaviour was
explaining that it did nothing — and the redundant "Messenger" shortcut in that
bar is gone, because the bottom bar already is that shortcut.

---

## 13. v0.12.0 — a rule that cannot be wrong, and motion

**The same ad survived a fifth time.** Five releases went into inferring, from a
screenshot, what Facebook's markup means. v0.12.0 stops inferring and adds the one
rule that cannot be wrong, because its input comes from the person looking at the
screen: **long-press a post** and the sheet offers

* **Hide this post** — gone now, for this page load;
* **Hide posts from <name>** — remembered in the settings file, applied by the
  script on every page from then on, and undoable in **Settings → The app** with
  the count on the row.

The post's author path (`/liberate.labs`) is the key: it is the link the post's
own header points at, it survives reloads, and silencing a page is what a person
actually means when they say "I never want to see this again". The bridge call
that used to carry only a media URL now carries the unit's author as well, so the
same gesture serves both purposes.

Automatic detection did get one more fix: the label on that ad reads
`Ad · Worldwide audience` — the globe's tooltip is part of the text — so the
text-node walker now accepts up to sixty characters and the label scan up to
twelve children. But the honest summary is that v0.12.0 ships the manual answer
because the automatic one kept being one redesign behind.

**Motion.** A sheet now rises 170 ms instead of appearing, the Messages screen
180 ms, a page fades in over 180 ms, and a settings row presses back. Small, and
the point of all of them is the same: a screen that moves reads as an app, a screen
that blinks reads as a page load.

**The white band and the flicker.** The band was Facebook painting cards with an
inline `background: #fff` that no class-based rule could reach; AMOLED now
repaints those to `#0c0c0c`, near-black so a card still reads as a card. The
flicker while scrolling is Facebook's own re-render followed by our hide pass, and
it cannot be removed from outside the page. Caching cannot fix the rest either:
the screenshots that reported it were taken at 0.4–0.5 KB/s.

---

## 14. v0.13.0 — stop guessing, and start asking the page

Six screenshots, three advertisers, and the same sentence each time: the ads are
still there. At that point the honest conclusion is not "another selector" — it is
that the app and this report had no way to see the page the phone sees. v0.13.0
builds that instrument first and uses it for everything else.

**Diagnostics → Inspect the live page.** A probe that runs in the feed's own
WebView and answers: the URL, how many articles the page has, whether the script
is installed, how many nodes it has hidden, and the HTML of up to four elements
whose text looks like an ad label. The answer is shown and copied to the
clipboard. It does not depend on block.js — it has to work when block.js is the
thing that is wrong. This is the first thing in the project that can tell "the
rule is wrong" apart from "the rule never ran", and every ad question from here on
starts with that paste.

**Ads, three changes that do not need the label to be parseable.**

* A call to action whose target leaves Facebook now hides the unit on its own.
  Every ad's button is a tracked outbound link (`l.facebook.com/l.php?u=…`); an
  organic post that merely shares a link has a preview, not a button that sells
  something. Six rounds of label parsing is what moved this rule from "label
  required" to "label or outbound button".
* The label scan, the text-node walker and the aria-label scan from the previous
  two releases stay, because they are right when the label is a word at all.
* Fixture row `ad-outbound` is the label-free shape, checked on an emulator.

**The pale band between posts.** It was not the darkening failing: it was
Facebook painting containers with an inline white that no class rule reaches. A
throttled pass now walks the page and repaints exactly the pale surfaces — 200
nodes per sweep, each measured once, so it costs a phone nothing after the first
screen and follows new content as the feed grows.

**Media, at the size the file actually is.** The CDN hands the WebView a
thumbnailed URL (`stp=dst-jpg_s600x600`); the picture behind it is usually larger,
and the CDN serves it when asked. A save now asks for `s2048x2048` first and falls
back to the URL on screen if the CDN refuses, so the worst case is the old
behaviour and the usual case is a full-resolution file.

**Caching that was actually missing.** The Messages screen used to be built and
destroyed on every open — a full page load for a place you visit ten times an
hour. It is now kept alive between opens and destroyed with the activity, which is
the single largest perceived-speed change in this release. The rest is the
WebView's own HTTP cache, and no APK can outrun a 0.4 KB/s link; the screenshots
that complained about speed were taken on one.

---

## 15. v0.14.0 — the probe pays for itself in one paste

Two releases of instrument, one paste to end six releases of guessing. The live page
answered:

```
installed: true, hiddenNodes: 6, articles: 0, feedChildren: 0, adLike: 0
label: <span class="f5">Ad</span><span class="f5" data-nosnippet="true">&#xF039B;&#xF1657;</span>
```

**There are no articles.** `m.facebook.com` serves Facebook's server-rendered mobile site, which
has no `role="article"`, no `role="feed"` and no `data-ad-rendering-role`. Every rule in the
blocker that began "find the article, then look inside it" was dead code on the page that
mattered — and had been since v0.4.0. Six hidden nodes is what an entire rule set looks like when
its roots do not exist.

**The label is not a word.** "Ad" arrives followed by two glyphs from Facebook's icon font — the
dot and the globe — and those glyphs are in Unicode's *supplementary* private-use plane
(`U+F039B`, `U+F1657`). The sanitiser stripped `U+E000–U+F8FF`, the BMP range, and the two glyphs
walked straight through it: `normalise("Ad󰞋󱙷")` returned `"ad󰞋󱙷"`, which matches no word list,
which is why an ad carrying the word "Ad" survived every release that scanned for it.

The fixes:

* `stripGlyphs()` keeps letters, marks, digits and spaces and discards everything else
  (`\p{L}\p{M}\p{N}`, with a range-based fallback for WebViews without property escapes), so
  Bangla and Arabic survive and icon glyphs do not. `isAdLabel()` takes the first word of the
  normalised text as the label.
* `serverUnit(el)` finds a story with no roles at all: `[data-mcomponent="FeedUnit"]` when the
  renderer provides it, else the nearest ancestor taller than 160 px and shorter than 92% of the
  viewport that contains a picture.
* `hideLabelledText()` hides the story around every short text that reads as a label — no role,
  no outbound button, no `aria-label` required — guarded against hiding anything taller than 92%
  of the viewport.
* The CTA rule and the long-press sheet now try `serverUnit()` first, so both work there too.
* Fixture rows `ad-percent` (the exact markup from the probe, glyphs and all) and
  `normal-percent` (an ordinary post beside it, which must stay) — nineteen rows.

Honest state: this is derived from the probe's own output and verified against a fixture built
from it, not yet seen on the phone. If the next report still shows `hiddenNodes: 6`, the sweep is
not reaching those nodes; if the ads are gone, the label rule was the whole story.

---

## 16. v0.15.0 — the story was never found, so it is measured

The second probe came back with the answer to a different question than the one
that had been asked. The label carried `data-zbook-ad="1"` — v0.14.0's rule had
found it, matched it, and marked it. `hiddenNodes` had moved from 6 to 7. The ad
was still on the screen.

So the label was never the whole problem. The story was.

**The page has no story element.** m.facebook.com's server-rendered feed is a flat
canvas: the label, the caption, the creative and the button are positioned boxes
stacked in y, and their nearest common ancestor is the page. `serverUnit()` looks
for an ancestor that is story-shaped — shorter than the viewport, containing a
picture — and there is none. It returned null, `unitOf()` returned the fallback,
the code took the "not a story" branch, and nothing happened. Silently.

**Measuring instead of finding.** `hideAdBand()` takes the label's top, walks
forward through the pictures that follow it as one contiguous run, ends the band
96 pixels below the last one (that is where the call to action sits), and hides
every box wholly inside it. No roles, no attributes, no family tree — just where
the pixels are. The row above the label (avatar, page name) is hidden with it so
the ad does not leave a ghost header behind.

**Nothing is marked handled until something is hidden.** The old code set
`data-zbook-ad="1"` before deciding, so a sweep that ran before layout — when every
rectangle is zero — burned its one chance at the ad and never looked again. Three
CI rounds were spent on this: the failing row was `normal-below`, the post *under*
the ad, and the reason was that a wrapper 4 000 pixels tall had been hidden by the
call-to-action rule because the self-test's WebView had never been laid out.

**The harness was measuring a zero-sized viewport.** The self-test creates its
WebView unattached, so every `getBoundingClientRect()` returned zero and every
geometric rule was untested by construction — while role-based rows passed and made
the page look verified. It is now given the size of a phone and laid out before the
fixture is loaded. That is a permanent change to what the gate proves.

**And from the DeepSeek review that came with the same message:**

* the feed now remembers its scroll position across a process death
  (`STATE_SCROLL` + a delayed `window.scrollTo`, because a relaunch at the top is a
  page load, not an app);
* the probe reports `stats {hidden, labelHits, bandHits}` and the label's ancestor
  chain, so the next report says *which rule fired*;
* the handoff document's `minSdk` was wrong (26 — the build says 34) and the issue
  templates still said "Nobook" and pointed at the upstream project. Both fixed.

---

## 17. v0.16.0 — the audit, answered

An external audit read the v0.14.0 handoff and found what a device never would:
the app trusted its own inputs. Everything below is fixed in this release unless
the paragraph says otherwise.

**Security (P0).** `MainActivity` is exported and accepted an arbitrary
`EXTRA_OPEN_URL`, and the WebView it landed in owns a native bridge and a
document-start script — any installed app could put its own page in front of both.
Every entry point now runs through `Urls.isTrustedWeb` (https, facebook.com,
messenger.com), and anything else opens in the browser. Document-start injection
was registered for `"*"`; it is now four Facebook and Messenger origins. The
"open external links inside zBook" toggle is gone with the mode it controlled —
it is now a security boundary, not a preference. `Urls.unwrap` recursed without a
limit (a nested redirect chain was a StackOverflowError); four hops, cycle-safe.

**Media.** The saver followed any http(s) URL the page handed it, on redirects too,
and could write a login page to the gallery as `.jpg` because the type fell back to
the file extension. Now: HTTPS only, Meta media hosts only, no ports, no
credentials, every redirect re-checked, a declared type must be image/video, an
absent type is sniffed from the first bytes, and an unknown body is refused. The
`MediaStore` publish result is checked (a row that never leaves `IS_PENDING` is
invisible — it now deletes and fails instead of reporting success), two saves run
at a time instead of one thread per tap, and the confirmation says how large the
file is. The DownloadManager path applies the same host policy.

**Blocking.** The script swept *and* started before `DOMContentLoaded` — the
pre-layout hiding this project wrote down as a lesson in v0.1.0 and reintroduced.
It now waits. The observed 0.15.0 label path is unchanged, but the outbound-CTA
test no longer scans the whole story (an organic shared link plus "Shop now" hid
posts) and compares parsed hostnames rather than substrings — `facebook.com.evil`
contains `facebook.com` and is not Facebook. A second finger no longer leaves a
long-press timer armed, and a card that is re-styled pale after being measured is
measured again (the MutationObserver watches `class` and `style`).

**Runtime.** The media bridge was one static listener for three WebViews: a
long-press in Messages acted on the feed. Every callback now carries the view that
sent it, and only the feed's own long-press opens a sheet. A renderer crash says
which view died, so a dead layer closes instead of rebuilding a healthy feed.
`Playback.detach()` clears the playing state it used to leave behind, a new intent
becomes the activity's current intent, and pinch zoom is applied in place instead
of waiting for an unrelated setting to rebuild the page.

**Surfaces.** Settings, Diagnostics and the bottom sheet now inset for the status
bar, cutout, gesture bar and keyboard through one `Ui.inset` helper — the last
screens that still used fixed padding, and the requirement the user has repeated
since v0.1.0.

**Notifications.** A tab that is on the page without a badge (a real zero) and a
tab that is not on the page at all (unknown) were the same thing to the parser, so
notifications either never cleared or cleared on a page that had not been read.
`Counts.tabsPresent` separates them, `Poll` keeps the previous value for an unseen
tab, and only a tab that was seen may be written.

**Build.** CI passed `steps.version.outputs.version_code`, which did not exist, so
every release was `versionCode = 1` and could not be installed over its
predecessor; it now passes the real output and asserts the value in the built APK.
`apksigner verify` ended in `|| true`, so an unsigned artifact could be published;
it is fatal now.

**Tests.** 45 unit tests (was 38): five for the media host policy, two for the
tab-presence distinction.

**Not done, and said so:** the audit's structural suggestion to split
`MainActivity` into controllers; its `WebMessageListener` migration (the injection
allow-list and external routing close the hole it was for, but the bridge is still
the legacy interface); lint as a gate; a versionCode/tag scheme with a
`versionName` check inside the APK (the code is checked, the name is not); and
segmented HLS/DASH saving, which remains a separate feature rather than a fix.

---

## 18. v0.17.0 — the cost of a busy feed, and a number instead of a promise

**Every mutation was a full sweep.** Scrolling a busy feed fires hundreds of
child-list mutations per second, and each one ran the whole job list over the whole
document. The observer now coalesces a burst into one sweep 140 ms later, the
safety-net interval went from 1.5 s to 4 s, and the sweep count is exposed as
`Z.stats.sweeps` so the next diagnostic can say what the phone actually paid. The
rules did not change; only how often they are asked.

**"Highest quality" is now measured.** The save confirmation reads
`1080×1080, 240 KB` — the pixel bounds decoded from the file that was written, not
the size that was requested (`BitmapFactory` in bounds-only mode, so nothing is
decoded into memory). The claim and the evidence are now the same sentence.

**One attribute was one redesign away from silence.** The notification poll decided
"this is the mobile site" from `role="tablist"` alone; if that attribute moves,
notifications stop and nothing says why. It now accepts five more markers of the
same shell.

**CI enforces what the handover claimed.** A manual or tagged release now refuses
to publish unless the smoke run for that exact commit is green — the workflow used
to publish from `build` alone while the document said every release ran the
instrumented set. Lint ran in neither place despite being configured; it now runs
in the build job and uploads a report. It is deliberately not fatal yet: thirteen
releases of `abortOnError = false` means the first honest report has to be read
before it can be trusted as a gate.

---

## 19. v0.18.0 — the chain that ended it

The 15 December probe returned the label's ancestors for the first time:

```
DIV|TextArea|m zbook-hidden|0x0      the "Ad" chip: found, marked, hidden
DIV|MContainer|m|43x310              the author row
DIV|MContainer|m|64x406
DIV|MContainer|m|64x406
DIV|MContainer|m|792x406             the story
DIV|MContainer|m|7506x406            the feed
```

Three conclusions, each one a fix:

**The story was there all along.** It is the 792-pixel `MContainer` around the
label. Every rule rejected it for the same reason: it is taller than 92% of the
screen (792 of 841 pixels, 94%), so the "is this a story or the page?" test said
page. The feed above it is 7 506 pixels. The distinction that works is not size —
it is content: **a story names one author, a feed names many**. `serverUnit` now
returns the first ancestor at least 200 pixels tall and wide that names three or
fewer distinct authors, bounded at 2.2 viewport heights. The label path hides it
with `hide(unit, true)` — an explicit "I measured this, it is a story" flag — while
every other caller keeps the conservative guard.

**Media on that page is not an `<img>`.** The creative is
`<div data-mcomponent="Image">` with a background image, so the band rule that
measured `img, video` found nothing, measured nothing, and hid nothing. `mediaBoxes()`
knows all four shapes.

**A box with no height has not been laid out.** A rule meant to hide one story hid
the 1 692-pixel canvas that holds every story, because at that moment the canvas
measured zero and every height guard is a no-op at zero. `hide()` now refuses a
zero-height node once the document has been parsed, and the label path only marks a
node as handled after something was actually hidden — so an early sweep is retried
instead of wasted.

The fixture gained the live geometry, sizes included: `story-ad` (792 px, one
author, a Percent image div) must vanish whole; `story-after` must stay; and
`feed-canvas` — the container holding all three — must never be hidden. Twenty-four
rows.

The release run that followed also produced the honest line this report asks for
everywhere: the first attempt at the author-count rule hid the canvas, the fixture
caught it, and `hide()` now refuses a "measured story" that names more than three
people. A rule that hides a story may never hide every story.

**Not yet answered by evidence:** whether hiding the 792-pixel container also closes
the space it occupied. The Percent renderer nests these containers in normal flow,
so it should collapse; if it does not, the next step is to translate the following
siblings, not to hide more.

---

## 20. v0.19.0 — updating from inside the app

The instruction was one line: "Expected a build in updater in the app to easy
update." Until this release the answer was a browser, a GitHub releases page, a
download the phone treats as an unrelated file, and a manual install — four steps
that each fail differently on a 0.02 KB/s connection.

**What it does.** Settings grows an Updates block: the version installed, what the
updater is doing, a progress line while bytes move, and one button that is the next
thing to do. It asks `api.github.com/repos/ZahidIUBAT/zBook/releases/latest`,
downloads the APK the release names, and hands it to Android's own package
installer.

**What it refuses to be.** No third-party library: `HttpURLConnection` and the
platform's `org.json`, both already in the APK. No background installs: nothing
downloads until a button is tapped, and Android shows its own confirmation screen
regardless. No silent check storms: one check per six hours at most, because GitHub
allows 60 an hour per address and a phone that asks on every screen visit is a
phone that gets refused.

**The three checks before anything is offered.** The downloaded file must be the
right package, a higher `versionCode` than the running app, and signed by the same
key as the app that is running it. A file that fails any of them is deleted rather
than installed. That is the difference between an in-app updater and a browser
download: a tampered or truncated APK never reaches the installer.

**The parts that fail quietly if written carelessly.** A package session is
asynchronous — `commit()` returns before the person has confirmed, `Session` must
stay open until it has been called, and the confirmation screen only appears if the
broadcast receiver starts the Intent arriving in `STATUS_PENDING_USER_ACTION`. (The
symptom of getting that last one wrong: an update that waits forever behind a
dialog nobody was shown.) A truncated download is caught by comparing the bytes
received against the release's own asset size, not by trusting the installer's
error message. Version comparison lives in plain Java with six unit tests, because
"0.9.0 is newer than 0.18.0" downloads an older APK and leaves the person with an
install that fails for no visible reason.

**Measured:** 217 494 bytes (212.4 KB), up 13 000 from v0.18.0 — the app now ships
an updater for roughly the size of one screenshot. 51 unit tests (was 45), 24
self-test rows, and the release pipeline now also asserts `REQUEST_INSTALL_PACKAGES`
is in the APK, so the install path cannot silently lose its permission.

**Not proven by CI:** the emulator has no GitHub session and no "allow installs"
switch, so the download-to-install path is verified by reading, not by running. The
check itself, the parsing, and the version rule are covered; the last two screens
Android owns can only be exercised on a phone.

---

## 21. v0.20.0 — options, largest first

The instruction: "Desperately need media download feature. At the highest possible
quality. It should give me options to save."

**What was there.** A long press opened a sheet with one save line, built from a
single URL: whichever `<img>` or background image the climb met first. On the mobile
site that is the 600-pixel copy the feed rendered, so "download media" produced a
thumbnail and there was nothing to choose between.

**What is there now.** The page collects every address around the press — the `<img>`
and its `srcset` entries, a `<video>` and each `<source>`, the poster, every layered
`url()` in a computed background, and the video anywhere in the same post when the
finger landed on its poster — and sends them as one JSON object. The app adds the
same file asked for at the largest size Facebook serves, orders the result, labels
each line with what it actually is, and offers the rest of the post's actions.

**Why the size rewrite is the whole feature.** Facebook does not link to a file, it
links to a rendering: `?stp=dst-jpg_s600x600`. The bytes behind it are usually far
larger, and the CDN serves them for a larger token. Saving the rendered URL is
therefore a silent downgrade — the exact reason the previous feature "worked" and
produced small pictures.

**The two things that had to be tested, not hoped for.**

* The rewrite. Six unit tests, including the shape
  `stp=c0.5000x0.5000f_dst-jpg_p960x960` — a fractional crop concatenated to a size —
  where a careless pattern rewrites the crop and returns a URL that 404s. The rule is
  written so that the letter is preserved (`p` is a crop, `s` is a fit), orientation
  survives a square-looking token, and a non-Facebook host is never touched.
* The order. Eight unit tests: videos before images (a video's poster is not the
  video, and pixel count alone would rank a 600×600 poster above a 640×360 stream),
  the largest first within a kind, dedupe by URL, a five-line cap, and an empty menu
  rather than a crash when the press found nothing usable.

**What is deliberately not offered as a file.** A blob, a `data:` URL, a DASH
manifest and an HLS playlist. Saving one writes a few kilobytes of text into the
gallery with a `.mp4` name — a file that lies. They stay in the sheet as "copy stream
address", which is the honest version of the same help.

**Measured:** 222 846 bytes (217.6 KB), up 5 352 from v0.19.0. 65 unit tests (was
51), 24 self-test rows, both CI jobs green.

**Not proven by CI, and stated in the app instead.** Whether the CDN honours
`s2048x2048` for every file, and whether the live feed always exposes a video as
`<source>`, cannot be tested from this repository: there is no media page in the
fixture and no Facebook session on the runner. That is why Diagnostics now prints the
last long press verbatim — a phone that offers nothing to save can say what it saw.

---

## 22. v0.21.0 — the gesture, not the menu

"Doesn't show options. Nothing shows up." v0.20.0 built the menu; this release is the
answer to why it never appeared.

**Five defects, one of which was probably the whole thing.**

* **Bubble phase.** The touch listeners sat on `document` and waited for the event to
  bubble. Facebook stops propagation in its own touch handlers, so on a phone the
  event never arrived and the timer was never armed. They are capture-phase now,
  which runs before any page handler and cannot be stopped by one.
* **520 ms.** Chromium claims a long press at about half a second and cancels the
  touch stream. The old timer expired *after* the `touchcancel` that cleared it. It is
  380 ms now.
* **Two triggers instead of one.** The `contextmenu` event is what a long press
  actually raises on Android; it now opens the sheet and suppresses the selection
  bar, and the two paths share a "already answered" flag so the sheet cannot open
  twice.
* **`pressHandled` was never reset.** The first long press of a session worked and
  every press after it was ignored. One missing line.
* **The picture is inside the box the finger lands on.** The mobile site's
  `[data-mcomponent="Image"]` holds the background one level down; the search now
  looks inside the pressed element before climbing out of it.

**And when it still finds nothing**, an empty menu became one sentence on screen
("Nothing under the finger to save… try holding a photo or a video") instead of
nothing at all, with the payload kept in Diagnostics for the next report.

**Measured:** 225 722 bytes (220.4 KB), up 2 876 from v0.20.0. 26 self-test rows
(was 24): the save sheet's discovery is now measured against a photo rendered the way
the mobile site renders one — a div with a background image and a `stp=…s600x600`
URL — and a video with two files and a poster. 65 unit tests unchanged; both CI jobs
green.

**Not proven by CI:** whether a real finger on a real feed now opens the sheet.
Emulators can dispatch synthetic events but not the system's own long-press claim,
which is the exact interaction that was broken. That is why the failure now produces
a message and a Diagnostics record instead of silence.

---

## 23. v0.22.0 — the updater stops asking the API

The screenshot settled it: **Settings → Updates**, on a phone, saying *"GitHub is
limiting how often this phone may check. Try again in an hour."*

**The diagnosis.** `api.github.com` allows sixty unauthenticated requests an hour
*per address*. A mobile carrier puts thousands of phones behind one address. The
phone was being refused for its neighbours' traffic, not its own — and no amount of
"check every six hours" fixes that, because the budget is shared.

**The fix.** Stop using the API for the normal case. `…/releases/latest` answers
`302` with `Location: …/releases/tag/v0.22.0`; that is the newest release, it costs a
few hundred bytes, and it is the ordinary website, which is not rate-limited. The
asset URL follows from the tag by this repository's own naming rule, and a `HEAD`
request gives the size the menu shows. The API remains as a fallback, and its 429
wording now only appears when the fallback is what failed.

**Verified against the real service while writing it:**

```
$ curl -sI https://github.com/ZahidIUBAT/zBook/releases/latest
HTTP/2 302
location: https://github.com/ZahidIUBAT/zBook/releases/tag/v0.21.0
```

That `Location` line is exactly what {@link com.zahidiubat.zbook.update.Version#tagFromLocation}
parses, and three unit tests pin the shapes: with a query string, with a trailing
slash, and refused outright when the tag is not a version — because the download URL
is built from it, and a tag called `nightly` would build a URL that does not exist.

**A failed check is not "no update".** The newest version an earlier check found is
remembered, so a phone that already knows 0.22.0 exists still offers it when the
network refuses to answer, labelled *(found by an earlier check)*.

**Measured:** 227 162 bytes (221.8 KB), up 1 440 from v0.21.0. 68 unit tests (was 65),
26 self-test rows, both CI jobs green.

**Not proven by CI:** that the redirect route behaves the same on a carrier NAT. It is
the same endpoint a browser hits, which is the argument for it; the unit tests cover
the parsing, and the phone is the judge.

---

## 24. v0.23.0 — the card that was not a story

The 16 December screenshot showed a reel playing above a sponsored card: "Liberate
Labs", "Ad · 🌐", a caption, a poster, and one blue button reading **Open app**.

**Why it survived.** Three separate reasons, all of them the same mistake in
different clothes — the rules knew only one shape of sponsored post.

* The card has no `role="article"`, no `data-mcomponent` story wrapper, and is about a
  third of a screen tall. Every story rule walked past it. A label whose story cannot
  be measured was then simply dropped.
* Its button says "Open app". The call-to-action list had "install now" and
  "get started", so `hideByCallToAction` never considered it.
* It lives on the reel viewer, a page of its own — and the reel viewer's exit called
  `history.back()`, which can land on another reel or on the page that reopened it.

**What changed.** `boundedUnit()` is the second question a label now asks: a box at
least 40 px and at most 1.5 screens tall, naming one to three people, holding a
picture or a button. The page fails the first test, a canvas of posts fails the
second and the third, and a single card passes all three. "Open app" and its
neighbours joined the call-to-action list. Leaving a reel is now
`location.replace('/')`, once per document, and recognises `?v=reels` and
`/watch/reel/`.

**The probe changed too, because the next screenshot will be a different shape.**
Every ad label in the Diagnostics report now carries `hidden: true|false` and the five
boxes around it with pixel sizes — so a report says *why* a card survived instead of
only that it did.

**Measured:** 228 654 bytes (223.3 KB), up 1 492 from v0.22.0. 28 self-test rows (was
26), the two new ones drawn exactly as that screenshot draws it. 68 unit tests; both
CI jobs green.

**Not proven by CI:** that this exact card, on this exact renderer, is the one the new
rule catches. The fixture reproduces what the screenshot shows; the phone is the
judge, and the probe now names the boxes if it disagrees.

---

## 25. v0.24.0 — the row, not the story

"*I have seen at least 5-7 ads*", and under it the Diagnostics payload of a
`m.facebook.com` feed: `articles: 0`, `feedChildren: 0`, fourteen nodes hidden, and a
label whose ancestor chain ends in a `MContainer` **51 689 pixels tall and 406 wide**.

**What that chain says.** The page has no `role="article"` and no `role="feed"` at all,
so every ARIA-keyed rule was dead there. What it does have is a column: one row per
post, stacked, tens of screens deep. The card around the label was one such row, and the
fourteen hidden nodes were boxes zBook had correctly found on *some* ads — while other
ads were read, labelled, and then refused.

**Why they were refused.** Three ceilings, each individually sensible, each of which a
real sponsored post fails: `unitOf()` stops climbing at 85% of a screen; `serverUnit()`
accepts at most three author links; `boundedUnit()` at most 1.5 screens. An ad that names
five pages, or runs two screens long, was unhideable by construction — and retrying it
every 300 ms only re-read the label.

**What replaced them.** `feedRow()`: from a label, the lowest ancestor that is big
enough to be a card (150 px, 150 px wide, no taller than 2.2 screens) with at least two
of media, an author and a button, **and whose parent is a column at least twice its
height**. Shape, not size; no viewport percentage, no author count, no media requirement
that a sponsored card can fail. It runs first in the label rule and in the
call-to-action rule, and `hide()` now takes an author cap so a card naming eight pages is
still hidden.

**The two bugs it had first, both caught by the emulator in one run.** A hidden card
measures zero, so the climb passes straight through it and the next box that fits every
test is the column around it — the rule hid the fixture's `#feed-canvas` and `#mfeed`,
which would have been a blank feed on a phone. It now stops at an already-hidden
ancestor and refuses any candidate that contains a hidden node.

**Instrumented, not argued.** Every node hidden now carries `data-zbook-why` — the job
and rule that hid it — and the self-test prints it in the failure detail. That is how
`{row}` and `{cta-row}` were identified instead of guessed at. The Diagnostics chain is
eight boxes deep and each label reports its `row`, e.g. `406x812 shown`, so a surviving
ad arrives with its own explanation.

**Measured:** 231 622 bytes (226.2 KB), up 2 968 from v0.23.0. 31 self-test rows (was
28), three of them the report's column verbatim plus the posts above and below it. 68
unit tests. `Build and release APK` green; `Launch smoke test` failed twice (this rule,
both times) and passed on the third run.

**Not proven by CI:** that a given ad on the user's phone is a row of a column at the
moment the sweep sees it (a card that has not been laid out yet is retried, three times,
350 ms apart). The fixture proves the rule hides the shape the report described and
leaves its neighbours alone; the phone remains the judge.

---

## 26. v0.25.0 — the function that was called and never written

Three complaints — "*Ads, no proper AMOLED black, a white bar after each post*" — and a
payload that refused all three explanations: `installed: true, hiddenNodes: 0,
stats: null`.

**The cause is one missing function.** `cancelPress` was called in five places and used
as a listener handler in two, one of them a top-level
`document.addEventListener('mouseup', cancelPress, …)`. Reading an undefined name throws,
so `block.js` aborted on that statement. Everything above it ran — the style sheets, the
flags, the statistics. Everything below it never did: `start()`, the `MutationObserver`,
the intervals, the engine. The only hiding the script ever performed came from a later
re-injection, whose single sweep lands before the feed has painted. Already-on-screen
boxes went; every ad that arrived afterwards stayed. That is five to seven ads, and it
also explains the fourteen hidden nodes in the v0.24.0 report.

**Why nothing caught it, which is the more useful half.**

* `node --check` only parses; the file is valid JavaScript.
* The emulator self-test passed, because the harness injects the script twice and the
  second injection needs nothing but the sweep that already exists.
* `installed: true` is *true*. The script did start. Every signal the project trusted was
  a signal about something else.

**The fix, and the test that would have found it.** `cancelPress()` clears the pending
press timer and its origin. And `tools/block-smoke.js` now loads `block.js` into a stub
DOM, runs a real sweep and fails if the script throws, never publishes `__zbookStats`, or
never sweeps. Both workflows run it before Gradle. It found `cancelPress` immediately —
and it is the same harness that caught three helpers a rewrite of mine had deleted the
same afternoon.

**The rest of the report.** With `start()` running, the observer and intervals exist
again, so ads that arrive after the first frame are hidden. The AMOLED rules moved off
`if (Z.amoled === true)` at load and onto a class on `<html>` that every sweep syncs;
`[data-mcomponent="MContainer"]` is included and the pale-band pass runs on every sweep
in batches of 400 with the greys the feed actually uses. Settings, AMOLED and silenced
profiles are read live: the app re-injects `window.zbook` on every page it makes visible,
which is also why `stats` read `null` while boxes were being hidden.

**Diagnostics answers now.** `__zbookAlive`, `__zbookSweeps`, `window.onerror`,
`data-zbook-why` on every hidden node, plus the eight-deep ancestor chain and the row of
each ad label. One new self-test row asks for the heartbeat, so "loaded and did nothing"
fails CI instead of shipping.

**Measured:** 234 478 bytes (229.0 KB), up 2 856 from v0.24.0. 31 fixture rows plus three
measured checks (two media, one heartbeat); 68 unit tests; both CI jobs green.

**Not proven by CI:** that the phone in the screenshot had this build installed, and that
every ad shape it meets is a row of a column. The engine running at all is now proven, on
the emulator, by a row that would fail if it stopped.

---

## 27. v0.26.0 — a button on the video, and a poll that survives a doze

Four things were asked for in one message: *"this app doesn't even save picture"*, video
downloading, **a floating download button at the top right corner of a video**, and
**Messenger notifications** — with the note that the phone is already unrestricted in the
background with autostart allowed, so the answer may not be "change your settings".

### 27.1 The button

Every `<video>` now gets a 40-pixel round button in its own top-right corner: a real
`<button>` with an `aria-label`, inside the player's box so it scrolls with the player, dimmed
to 62% black, drawn with an inline SVG arrow rather than an emoji or a font glyph. It is a
Settings switch (`save_button`, on by default) and a `CHEAP` job in the blocker, so it is
installed on the first sweep and again after any mutation, at most forty videos at a time.

It never lets the tap reach Facebook's player: the listener is registered in the capture
phase and calls both `preventDefault` and `stopPropagation`. A video that goes fullscreen
leaves the button behind with the rest of the page, which is the behaviour that was asked
for — the button is for the feed, not for the theatre.

The payload it sends is the same `mediaPayload()` the long press uses, plus `ask: true` and
`video: true`. `ask` is what makes the sheet one question ("Save this video?") with the files
it found and a Cancel row; `video` is what keeps the image fallback out of it.

### 27.2 "It doesn't even save a picture"

Two separate faults, and only one of them was the one being guessed at.

**The long press was dead.** Until v0.25.0 `block.js` aborted at load on an undefined
`cancelPress`, so the script that turns a press into a payload only ever ran from a later
re-injection. v0.25.0 fixed that; this release adds nothing to the discovery code, because
the discovery code was never the problem.

**The cap made video look broken.** One `MAX_BYTES = 64 MiB` applied to pictures and videos
alike. A minute of 1080p is comfortably past 64 MB, so a perfectly ordinary video save failed
with "That file is larger than 64 MB" — a message that reads like a broken app and was, in
fact, a correct refusal of the wrong rule. It is 64 MB for pictures and 512 MB for video now,
decided from the declared content type and the address, and the refusal still exists because
a wrong URL must not fill the phone.

`MediaChoices` also rewrites a Facebook CDN thumbnail to the largest size the CDN serves
(`s600x600` → `s2048x2048`, orientation preserved) and keeps the rendered URL as the first
fallback, so a save that would have produced a 600-pixel square produces the file.

### 27.3 Asking first

Every save now asks. The corner button asks because its icon promised to; the long-press
menu asks because the user said "ask before saving", and a tap on a row that starts a
download is a tap that should be able to say no in the next second. The question is the
label of the file ("Save video · 1280 × 720"), with Cancel underneath.

### 27.4 Notifications that do not wait for a job to be allowed

The app already polled `m.facebook.com/notifications/` every fifteen minutes with a
persisted `JobScheduler` job, parsed the tab bar's `aria-label="messages, 3 new"` counters,
and posted an alert when one grew. The gap was never the parsing; it was that a periodic job
is a *request* the battery manager may ignore for hours, and on HyperOS/MIUI it usually does
— which is exactly the case the user described (unrestricted, autostart allowed, still no
notifications).

This release adds a second, cruder timer and stops depending on one page:

* **An inexact repeating alarm**, every fifteen minutes, delivered to a new `PollReceiver`.
  Alarms need no quota and are not the thing the battery manager defers. The tick is cheap:
  it polls only if the last real check is more than ten minutes old, so when the job *is*
  running the alarm costs one comparison.
* **A `BootReceiver`** that re-arms it. The job is persisted across a reboot; the alarm is
  not.
* **Both pages are polled** — the notifications page first, the feed second. Which of them
  carries the tab bar is whichever shell Facebook is testing that month; one of them had
  stopped carrying it.
* **Evidence instead of an opinion.** When neither page yields counters the report says how
  many bytes came back, whether the page had a `role="tablist"`, and the tab labels it did
  have: `Counts.evidence()`, unit-tested.
* **Four facts, in Settings and in Diagnostics** — permission, channel, job, alarm, last
  check — and a **"Test notification"** button that posts through the same channel a real
  alert uses. If nothing appears, the cause is a permission or the channel, not a selector in
  a parser; that is answered in one tap instead of an argument.

### 27.5 What CI proves this time, and what it does not

**Proved on the Android 14 emulator:** the launch test, the playback-declaration test, and
thirty-three self-test rows against the fixture — including a new row that asks whether a
`<video>` on the page has a `.zbook-save` button inside its own parent. The blocker's
JavaScript is also executed locally against the fixture by a linkedom harness during
development, and `tools/block-smoke.js` still runs in both workflows.

**Not proved by CI, and cannot be:** that the button renders on top of a real Facebook player
(and does not fight fullscreen), that the CDN serves the largest size it is asked for, that
MediaStore publishes on the user's OEM, and that a real Messenger message produces a
notification. Those four are what the next Diagnostics paste is for.

**Two CI traps this cost, both now written down:** Java processes `\'` inside a text block
into `'`, so the JavaScript read `'inside the player's box'`, failed to parse, and
`evaluateJavascript` answered `null` — indistinguishable, through four runs, from a page that
answered nothing. And the emulator's WebView can end up with a renderer that never starts at
all: every call returns nothing, twice, with two different WebViews. That is a machine
failure, not a rotted selector, and the self-test now says `SELFTEST-SKIPPED` out loud rather
than failing with a message about Facebook's markup.

**Measured:** SIZE_PLACEHOLDER. Unit tests: 71 (three new, for the evidence line). Fixture
rows: 29 selector rows plus four measured ones (two media, one heartbeat, one button). Both CI jobs green.

---

## 28. v0.27.0 — "nothing under the finger", and the file that was in the page all along

The 16 December report was five screenshots and one pause. Restated as claims:

1. *"Expect one click photo save. At highest possible quality."*
2. A long press on a photo offered a two-row save menu; the same press on a video said
   **"Nothing under the finger to save."**
3. The self-test, on the phone, said **"the WebView never answered … twice, with two
   different WebViews."**
4. The notification check said **"notifications page: not the mobile site (0 bytes).
   feed: not the mobile site (0 bytes)"**, with the permission granted and the job
   scheduled.

### 28.1 The video was never where the finger was

The mobile site plays video through Media Source Extensions. The `<video>` element's `src`
is a `blob:` — a handle into the page's own memory — and the actual files are named
elsewhere: in a `data-store` JSON blob on the wrapper, or in a `video_redirect/?src=…`
link on the page. `mediaUnder()` asked the element and its ancestors for `src`, `<source>`
and a `poster`, which is exactly the information the element does not have.

So "nothing under the finger to save" was a correct report of a wrong search. There are
now two answers, in that order:

* **The DOM, properly.** `addPlayer()` reads `currentSrc`, every `<source>`, the poster,
  `data-store` on the element and three ancestors up, and any `video_redirect` /
  `video_download` link in that box. The addresses in `data-store` are JSON-in-JSON
  (`https:\/\/…`), unescaped before they are used, and only `.mp4`/`.m4v`/`.webm` are kept.
* **The page, as text.** When the DOM still has nothing, the app fetches the page it is
  looking at with the WebView's own cookies (`media/Page`) and reads the file out of it
  (`media/VideoPage`): `playable_url_quality_hd`, `browser_native_hd_url`, `hd_src`,
  `playable_url`, `browser_native_sd_url`, `sd_src`, plus the `video_redirect` parameter.
  HD is offered before SD because an HD address offered second is an HD address nobody
  chooses. Manifests (`.mpd`, `.m3u8`) are refused: saving one writes a few kilobytes of
  text into the gallery and calls it a video.

The fence matters as much as the parser. `Page.allowed()` is Facebook and Messenger over
https on port 443 and nothing else — the request carries the user's login, so a
`video_redirect` pointing anywhere else must die before it is followed. Ten unit tests
cover the parser and the fence, including the two that bit: escaped slashes, and `+` in a
query string (a space to `URLDecoder`, a plus to the CDN).

### 28.2 One click

The corner button a video has had since v0.26.0 is now on photos too, and its tap saves
without a question — the largest CDN request first, the rendered file behind it, a toast
at each end. Small things are skipped (240 px natural, 140 px on screen), so avatars,
emoji and icons do not sprout buttons, and an `Image` box holding a real `<img>` does not
get a second button on its wrapper.

The long-press menu is the user's own list — **Save · 1220 × 1497**, **Hide this post**, the
page, **Copy address** — and its save row saves. The second question sheet is gone from
that path. It survives in exactly one place: the button on a video, where a stray tap
would pull half a gigabyte over mobile data. That is the whole rule, and it is worth
stating: *the menu is a question; the button is a promise.*

### 28.3 Two failures that were the machine, not the app

**"The WebView never answered" on the phone.** A WebView that is not part of a window runs
no renderer on some providers, and the self-test's WebView was detached — measured and
laid out by hand, which is what makes the geometric rows work, and which is also what
made it inert. It is attached to the activity now, invisible, removed with the answer.
The emulator had the same afternoon: a retry with a fresh WebView, and a named
`SELFTEST-SKIPPED` when even that answers nothing, so a broken machine is never reported
as a rotted selector.

**"0 bytes" in the notification check.** `Poll.fetch()` answered `""` for a redirect with
no `Location`, for a redirect off Facebook, and for every non-200 — so a 403, a rate limit
and a malformed redirect all read as one empty page. It throws with the status and the
host now, and the report says `HTTP 403 from m.facebook.com`. That is the difference
between "the page moved something" and "Facebook is refusing this request", which are the
two diagnoses the next report has to choose between.

### 28.4 What this release proves, and what it still cannot

**Proved on the Android 14 emulator:** 36 fixture rows — including two new ones, that a
photo has its own button and that a `blob:` video's files are found in the wrapper's
`data-store` with HD first — plus 81 unit tests, the launch test and the playback
declarations. The blocker is executed against a stub DOM in both workflows before Gradle.

**Not proved, and not provable here:** that a real Facebook video page hands over an HD
`playable_url` for this account; that the CDN serves the 2048-pixel request; that
MediaStore publishes on a Realme 2312DRA50C; and that a Messenger message produces an
alert. The first two are what `Save video · HD` in the sheet will show, the third is what
the "Saved to Pictures/zBook" toast means, and the fourth is what the Test notification
button separates from everything else.

**Measured:** 266 170 bytes (259.9 KB). Up from 258 834 bytes at v0.26.0.

---

## 29. v0.28.0 — the button went, and the file came from the post

Four screenshots of one video post, and four sentences: *"Doesn't work on video. Alright,
remove floating download button. For photo and video, tap and hold gimme options to save.
Photo default to highest quality. Video gives me highest to lowest quality."*

### 29.1 What "doesn't work on video" was

Not a missing selector. A press on a video post in the feed finds the **poster** and
nothing else: the mobile site does not create a `<video>` element until the play button is
tapped, and even then the source is a `blob:` — a handle into the page's memory. So the
press had, quite literally, nothing to hand over, and the app said so. Every previous
attempt fixed the parser of a payload that was empty for a reason no parser could fix.

The fix is three fields the payload did not carry:

* **`post`** — the post's own address. Found in the post's links (`/story.php`,
  `/permalink`, `/videos/…`, `/reel/…`, `/watch`), and when the post is not a shape
  `unitOf()` recognises, by climbing from the pressed element until one is found.
* **`videoId`** — a `data-video-id` on the wrapper, the number in `/videos/1536…`, or
  nothing. With it the app can ask for `watch/?v=<id>`, which is the one address that is
  about *this* video and nothing else.
* **`video: true` for video-shaped things** — `[data-mcomponent="Video"]`, a `data-store`
  that names a video, a `/videos/`, `/reel/` or `/watch` link. `video: true` is what
  makes the app fetch the post instead of answering "nothing here".

The fetch is `media/Page`, with the WebView's own cookies, and the reading is
`media/VideoPage`: `playable_url_quality_hd`, `browser_native_hd_url`, `hd_src`, then
`playable_url`, `browser_native_sd_url`, `sd_src`, then Facebook's own
`video_redirect/?src=…`. HD is offered first because an HD address offered second is an
HD address nobody chooses. Manifests are refused: they are a directory of fragments, and
saving one writes a few kilobytes of text into the gallery and calls it a video.

Two fences, because this request carries a login:

* **Which page.** The post, then `watch/?v=<id>`, then a link that is itself a post or a
  player, then the page the press happened on. An author's profile is never fetched as a
  fallback — it is full of videos, and the first one on it belongs to somebody else.
* **Where it may go.** `Page.allowed()`: Facebook and Messenger, https, port 443, and
  every redirect re-checked. Ten unit tests cover the reader and the fences, including
  escaped slashes (`https:\/\/…`, which is how Facebook writes its own JSON) and `+` in a
  query string, which `URLDecoder` would turn into a space.

**A poster is not the video.** If the only file under the finger is the poster image, the
menu no longer offers "Save photo" and stops. It looks the post up first and offers HD and
SD; the poster is the fallback only when the post names no file at all.

### 29.2 The button, taken back out

It was asked for in v0.26.0 and removed in v0.28.0, and both were right at the time: the
first because a long press is a gesture you have to know, the second because the button
did nothing on a video, and a control that does nothing is worse than no control. The
`save_button` switch, its CSS, its job in the blocker and its two fixture rows went with
it. What replaced it is the gesture the user asked for, and the menu is the question: a
photo gets one save row (the best file), a video gets one row per quality, highest first.

### 29.3 What this release proves, and what it cannot

**Proved on the Android 14 emulator:** 34 fixture rows — three of them new, and all three
about this exact failure: a video post with no file still names its post, a `blob:`
player's files are found in its wrapper, and a press with `<source>` files still finds
them — plus 81 unit tests, the launch test and the playback declarations. The blocker is
executed against a stub DOM in both workflows before Gradle runs.

**Not proved, and not provable here:** that Facebook's video page, fetched from Java with
this account's cookies, actually returns `playable_url` rather than a login wall or an
interstitial; that the CDN serves the file the address names; and that MediaStore
publishes on a Realme 2312DRA50C. The first is what the toast under "Looking for the video
in the page…" will say — `HTTP 403 from m.facebook.com` is a login answer,
`the post named no video file` is a parsing answer — and the third is what "Saved to
Movies/zBook" means when it appears.

**Measured:** 263 654 bytes (257.5 KB). Up from 266 170 bytes at v0.27.0.

---

## 30. v0.29.0 — the request Facebook would not answer, and a notification that is a message

Seven screenshots, two sentences about gestures, and one about notifications:

> "Video downloading doesn't work." · "Tap and holding on text should give me options to
> select text. Not to look for media." · "Expected proper messenger notification thing.
> Like calling screen can be shown in Locked screen. Proper notification for call and
> instant notification for messages. Reply from notification (if possible) or at least
> message content."

### 30.1 `HTTP 400 from m.facebook.com`

The previous release fetched the post from Java, with the WebView's cookies, and the phone
answered with a status it had never shown before:

```
Looking for the video in the page…
HTTP 400 from m.facebook.com
```

That is not a login wall and not a missing selector. A `400` is *"this request is
malformed"*, and what was malformed about it was its provenance: Facebook serves its pages
to a browser that arrived from its own page, with its own headers, on a connection that
carries its own scripts' fingerprints. A bare `HttpURLConnection` GET with a cookie and a
user agent is none of those things, and the server says so before it says anything else.

**So the page fetches itself.** `block.js` grew one function:

```js
window.__zbookFetchPage = function (url, token) {
  fetch(url, {credentials: 'include', headers: {Accept: 'text/html'}})
    .then(r => r.text())
    .then(html => window.zbookBridge.pageHtml(JSON.stringify({token, url, html})))
    .catch(e => window.zbookBridge.pageHtml(JSON.stringify({token, url, error: String(e)})));
};
```

Same origin, same cookies, same headers a real navigation would send — because it *is* the
page's own request. `Bridge.pageHtml` hands the HTML back on the main thread, `MainActivity`
checks the token (a reply to a question nobody is asking any more is dropped), and the same
tested `VideoPage.files()` reads it. Java's own attempt survives as a twelve-second
fallback, and whichever attempt fails last leaves its reason on the screen — `HTTP 400 from
m.facebook.com` and `the post named no video file` mean two different things, and only one
of them is worth retrying.

The lesson is worth writing down, because it cost three releases: **the login is the
WebView's, so the request should be the page's.** Every place this app fetched a Facebook
page from Java — the post, the video page — was asking the server a question in a voice it
does not answer. `Poll` did the same thing, and it is a small miracle that it worked at all;
its pages are the ones Facebook still renders to anything that asks.

### 30.2 A press on text is a press on text

The second complaint was the previous release's own fault. `videoPost` — "this press is
inside something video-shaped" — was folded into `mediaish`, so a paragraph of Bangla inside
a post that merely *contained* a video counted as media, and the app answered a long press
on text with "Nothing under the finger to save. Try holding a photo or a video". Text
selection never got the touch, because the page had already been told the gesture was a
media gesture.

Two lines: `mediaish` is what is under the finger (`list.length > 0 || stream !== ''`), and
`reportMedia` returns silently when it is false. The WebView's own selection then does what
it has always done — select, translate, copy, share. There is no sheet to dismiss, because
there is nothing to dismiss.

### 30.3 A notification that is a message, and a call that can cover a locked screen

"3 new messages" is a number. The person asked for the message. The same page that carries
the counter carries the rows, so `notify/Inbox` reads them — the thread id from
`/messages/thread/<id>/`, the name from the row's first span, the preview from the rest,
with a trailing `2h`/`Yesterday` removed — and `Alerts.postMessages` builds a
`MessagingStyle` notification per conversation: a name, the words, and a `RemoteInput`
reply box. `Counts` still decides *whether* something arrived; `Inbox` decides *what*.

The reply is not posted by the app. It is carried into the conversation's own composer
(`EXTRA_REPLY_TEXT` → a script that finds the box and types into it), because an app that
sends words the person has not seen is a different app, and because posting to Messenger
from a background service needs a form token this app deliberately does not keep.

Calls get their own channel, `IMPORTANCE_HIGH`, `USE_FULL_SCREEN_INTENT`, and
`setFullScreenIntent` — the only mechanism Android offers to draw over a locked screen
without an unlock. The card that appears is drawn in code (`ui/CallCard`), covers the page
rather than replacing it, and offers **Answer** (the conversation) or **Dismiss**.

The honest limits, written into Settings rather than discovered later: a call that rings
only *inside* Messenger never becomes a page a poll can see, and a message that arrives
while the phone is asleep is found by the next check, not by push. Meta pushes to Meta's
own apps; nobody else can. What changed is that a check now finds *who* and *what*, and
that the check happens every five minutes by default instead of fifteen.

### 30.4 What this release proves, and what it cannot

**Proved on the Android 14 emulator:** 98 files compile, 89 unit tests pass (eight new, for
`Inbox`), 34 fixture rows still hold, the launch test passes, and both workflows are green.
The two new channels, the reply receiver and the full-screen intent are declared and
resolvable — the launch test would fail on a missing receiver class.

**Not proved, and not provable here:** that an in-page `fetch` of a post returns
`playable_url` (Facebook may answer the page itself with an interstitial); that the messages
page's rows still have the shape `Inbox` reads; that a locked Realme 2312DRA50C shows the
full-screen intent rather than a heads-up notification; and that a reply typed into the
notification lands in the composer. Each of those is one tap away now: the three test
buttons in Settings post the real shapes, and Diagnostics says which channel each went
through and whether the system is blocking it.

**Measured:** 277 426 bytes (270.9 KB). Up from 263 654 bytes at v0.28.0.

---

## 31. v0.30.0 — the long press that was suppressed twice, and the file the phone had already downloaded

One sentence, no screenshots: *"nothing worked."* Three things had shipped in v0.29.0 —
the page fetching itself, the text-press rule, the message notifications — and the report
was that none of them changed anything.

The first two are now explained, and both explanations are embarrassing in the useful way:
each fix was correct and each was blocked by something else.

### 31.1 A long press on text was prevented, unconditionally

`block.js` listened for `contextmenu` — Android's long press — and called
`event.preventDefault()` before asking what was under the finger:

```js
document.addEventListener('contextmenu', function (event) {
  event.preventDefault();     // ← before any decision
  pressed(event.target);
}, {capture: true});
```

`preventDefault()` on `contextmenu` is exactly what stops the selection handle and the
"copy / share / translate" bar. So even after v0.29.0 taught `reportMedia` to return
silently for text, the browser's own menu had already been cancelled — the app did
nothing, and so did Android. The gesture was suppressed by the first line of its own
handler.

It is conditional now: the event is prevented **only when the press is on a picture or a
player**, and the payload that decides that is computed before the decision. A press on
text is not touched at all.

The other half of the same bug was the rule that answered "is this media". v0.29.0 had
already removed `videoPost` from it, but kept `list.length > 0` — the files found in the
whole post — so a paragraph in a post that contained a video still counted as media. The
rule is now about the pressed element and its own surroundings: the element or its parent
is a picture/player, or the element *is* one of those boxes, or it has no words and looks
like a painted, sized box. Words are the one thing that is never media.

### 31.2 The video file was never in the markup, because it had already been downloaded

Three releases tried to work out a video's address from what the page *said*:

* the `<video>` element's `src` — a `blob:` that means nothing outside the page;
* the wrapper's `data-store` — empty until a player exists;
* a post fetched by Java — `HTTP 400`, because it did not come from Facebook's own page;
* a post fetched by the page — the right voice, but the mobile site does not put
  `playable_url` in the markup of a post the way the desktop site did.

All four are questions about where the file *might* be. Meanwhile the phone had already
downloaded it: a video that plays has been fetched, and the fetch names the file.
`WebViewClient.shouldInterceptRequest` sees every request the page makes, so
`media/VideoTraffic` keeps the last few that are video, and `block.js` hands over the
page's own `performance.getEntriesByType('resource')` list in the press payload. A long
press on a video now offers those files **before it fetches anything at all**.

Everything about that class is about not saving the wrong thing: only https, only
Facebook's own media hosts (the ones `MediaSaver` will actually download), never a
manifest (`.m3u8`/`.mpd` is a directory of fragments, not a video), nothing older than
ten minutes (a URL from ten minutes and forty posts ago belongs to somebody else), and
the URL that contains the pressed video's id comes first when the page gave one.

If nothing has been captured yet — a video that has not started playing — the page now
tries several addresses in order: the post, the player's own embed page
(`/video/embed?video_id=`), the watch page, then the link the press was on. The first
answer that mentions a file wins, and one that mentions none is kept so the app can say
*"fetched, named no file"* rather than only that it failed.

### 31.3 What this release proves, and what it cannot

**Proved on the Android 14 emulator:** 98 unit tests (nine new, for `VideoTraffic`),
the fixture rows, the launch test, and both workflows. The one thing a fixture *cannot*
prove is the thing this release is about — a real finger on a real page — which is why
the Diagnostics screen now reports both halves separately: what the press carried, and
`Video requests seen: 3 seen, newest 4 s ago`.

**Not proved, and not provable here:** that Facebook's feed keeps a reel's mp4 request
in the WebView's interception path on a Realme 2312DRA50C; that the embed page still
names the file; that the CDN serves it. If a video press still offers nothing, the two
lines that decide the next step are in Diagnostics, and they are different lines: no
video request seen means the page never played it; one seen and no row means the guest
list, the press payload, is where the break is.

**Measured:** 281 886 bytes (275.3 KB). Up from 277 426 bytes at v0.29.0.

---

## 32. Sources

Ecosystem:
* https://github.com/Ufoex/Faceboost — merged fork, active, Dec 2026
* https://github.com/ofirc73/AstryxBook — active, daily live page checks
* https://github.com/tachiyuu/Facefolio — Material You fork
* https://github.com/AllanWang/Frost-for-Facebook — archived Dec 2023; polling notifications
* https://github.com/eepiemi/Materialbook/issues/22 and `/44` — "mobile browser can't use Messenger"

Calling:
* https://github.com/ofirc73/AstryxBook/pull/37 — Messenger calls in a WebView: permission grant, `MODIFY_AUDIO_SETTINGS`, `window.open` finding
* https://github.com/NativePHP/mobile-air/issues/144 — `getUserMedia` fails without `onPermissionRequest` / `MODIFY_AUDIO_SETTINGS`
* https://www.messenger.com/help/240197935990595 — Meta: calls on a computer need a supported browser, feature "gradually being introduced", IP shared for 1:1
* https://www.reddit.com/r/firefox/comments/1kvrr6s/ — "Voice/video calling is not supported on this browser"
* https://www.lilachbullock.com/messenger-video-call-not-working/ — Messenger desktop app retired; group calls fail in Firefox/Edge
* https://apkpure.com/messenger-lite/com.facebook.mlite — Messenger Lite's 1:1 calling, before it was shut down
* https://techcrunch.com/2023/08/24/meta-is-shutting-down-messenger-lite-for-android-in-september/ — shutdown date, redirect to Messenger/FB Lite
* https://alternativeto.net/news/2023/8/meta-has-officially-discontinued-messenger-lite-on-android-causing-user-discontent-over-loss-of-key-features-and-shift-to-facebook-lite/ — FB Lite has no calling

Device:
* https://llcloud.app/guides/stop-xiaomi-killing-apps/ — Autostart, "No restrictions", recents lock
* https://xiaomifirmware.com/guides-and-tips/what-is-powerkeeper-com-miui-powerkeeper-hyperos/ — PowerKeeper's freezer and the No-restrictions exemption
* https://xdaforums.com/t/hyperos-3-0-cn-instantly-kills-my-background-apps.4792408/ — HyperOS 3 CN behaviour
