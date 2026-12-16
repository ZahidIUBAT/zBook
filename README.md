# zBook

A distraction-free Facebook client for Android. No reels, no sponsored posts, no
suggested-for-you, no tracker pixels — and Messages with a call window for the
times a call is worth having.

Built from an empty module: plain Java on the framework `WebView`, no Kotlin, no
Compose, no Material Components. The release APK is a few hundred kilobytes.

**Android 14 (API 34) or newer.** Built and signed by GitHub Actions; every
release has exactly one asset, the APK.

---

## Install

1. Open [Releases](../../releases) and download `zBook-<version>.apk`.
2. Open the file. Android will ask once to allow installs from this source.
3. Updates install over the previous build — the signing key never changes.

## Updating, from inside the app

**Settings → Updates** is the whole mechanism. It asks GitHub what the newest
release is (at most once every six hours), shows the version, and — only when you
tap **Download** — fetches the APK, checks that it is this app's package, a higher
`versionCode`, and signed by the same key, then hands it to Android's own installer.
Nothing is installed without the system's confirmation screen, and a file that fails
a check is deleted rather than installed.

On Xiaomi / Redmi / POCO (HyperOS, MIUI) do this once, or the system will freeze
the app in the background and end calls early:

* `Settings → Apps → zBook → Battery saver` → **No restrictions**
* `Settings → Apps → zBook → Autostart` → **on**
* In recents, long-press the zBook card → **lock** it

---

## What it does

Everything below is a switch in Settings and is applied inside Facebook's own
pages, from the first frame:

| | |
|---|---|
| Sponsored posts | structural detection + label text in ~60 languages |
| Reels | shelf, tab, and the reel viewer itself (bounces to the feed) |
| Stories | the tray at the top of the feed |
| Suggested for you · People you may know · Groups · Marketplace · AI posts | labelled clutter cards |
| “Open app” pills and the bottom bar | the ones that try to send you into the real app |
| Watch tab | optional |
| Notification counts, like counts | optional, for a calmer feed |
| Empty home feed | the "messages and groups only" mode |
| Ad pixels and analytics | cancelled at the network layer before they leave the phone |
| `fbclid`, `l.facebook.com` redirect hops | stripped from every link |

Messages opens in the desktop layout, because the mobile layout refuses to
message anything that is not the Messenger app — and that includes every messages
link tapped inside Facebook: an `https` link to `/messages` opens the Messages
layer instead of the page that says "Use Messenger to keep chatting".

**[The whole app and its story in one file](docs/ZBOOK-FULL.md)** — every source file, the
release history, the architecture and the traps, written to be handed to another AI.

**Diagnostics** (Settings → The app → Diagnostics) proves the blockers still work: it runs
every filter against a fixture of Facebook's markup held inside the APK and shows
one pass/fail row per feature, plus the phone's WebView version and whether that
WebView supports blocking before first paint. A red row names the selector that
stopped matching — that is what "reels are back" looks like before it reaches
your feed. **Inspect the live page** asks the page on the screen right now the
same question in a different way — how many posts it has, whether the script is
installed in it, and the HTML of anything that looks like an ad label — and copies
the answer, which is what turns "the ad is still there" into something fixable.
**Page health** is there too: how many times the page's process was
killed and the last main-frame error, because "it went black" is otherwise two
different problems wearing the same face.

Calls: mic and camera are granted only to Facebook/Messenger HTTPS origins,
`window.open` is captured into a full-screen call window, audio is routed as a
communication call, and a microphone-typed foreground service keeps the mic alive
with the screen off. This is best-effort — see
[the research report](docs/RESEARCH_REPORT.md#33-calling-how-it-actually-works-and-why-it-is-fragile)
for exactly why Meta can switch it off at any time.

## Notifications

Unread counts (messages, notifications, friend requests) are polled about every
five minutes — fifteen if you turn the quick check off — and turned into an Android
notification only when a count **grows**. The first check after installing is
silent, and reading everything clears the alert. No hidden browser: it is one HTTPS
request carrying the WebView's own login cookies, reading the counts out of the
mobile site's tab bar.

A message is more than a count. When one arrives, the same check fetches the
messages page and posts **who wrote and what they said**, on a high-importance
channel, with a reply box: the words you type there are put in that conversation's
own composer, so you see them before they go. A call Facebook reports gets its own
channel and a full-screen intent, which is the only way an app may cover a locked
screen — **Answer** opens the conversation, **Dismiss** puts the phone back.

The honest limits, also written in Settings: a call that rings only inside Messenger
never becomes a page a poll can see, and a message is found by the next check, not by
push — Meta's servers only push to Meta's own apps. Nothing here is hidden: the
switches are in Settings, and both screens have buttons that post the real
notification shapes and say which channel each one went through.

HyperOS postpones background jobs, so opening the app also refreshes a check that
is more than half an hour old. Diagnostics → Notifications states whether the job
is scheduled, whether the backup alarm is registered, and how long ago the last
check ran — the facts that answer "why was I not told?".

## The screen

The page starts **below the status bar**, not under it: the shell is edge-to-edge
on every Android version and one inset listener decides where the content column
begins, so the clock and the battery never sit on top of Facebook's header. The
keyboard is treated as its own bottom inset — a comment box opens above it, not
behind it.

At the bottom there is a three-part bar: **Feed**, **Messenger**, **Settings**.
Feed returns to the top of the feed (and closes the Messages layer if it is
open), Messenger opens the same layer the menu opens, Settings is the switches.
The bar stays on the Messenger screen with that tab lit — the bottom edge of the
app should not move when a screen opens on top of it — and it steps out of the
way during a call and in picture-in-picture.

There is no floating button. Everything that used to hide behind one lives in
**Settings → The app**, with an icon and a sentence each: **Reload Facebook**,
**Copy this page's link**, **Diagnostics**; desktop mode is the switch just below
them. Nothing is behind a glyph you have to guess at.

While a page is loading there is a small **Loading…** pill over it: a black
rectangle is not an answer to "is it working?". When it arrives it fades in over
180 ms instead of snapping, and an opened screen rises into place — the app is not
a browser waiting to paint.

## Pictures and videos

Rest a finger on a picture for **Save image** and **Copy image address**; on a
video, for **Save video** and **Copy video address**; on a link, for **Copy link**
and **Open in browser**. **Copy link to this page** is in the menu, with tracking
parameters already stripped.

The gesture is detected in the page rather than by the WebView, because a real
phone gives the WebView's own long-press to text selection — which is exactly why
this looked missing. The page reports *which* element was under the finger; the
app re-validates both URLs and only then offers the sheet, so `data:`, `blob:`
and `javascript:` have no path to the downloader.

Saving asks Facebook's CDN for the file itself instead of copying the
scaled-down version off the screen. The file lands in `Pictures/zBook` through
MediaStore: no storage permission, no path the app was not given, invisible to
the gallery until it is complete. The login cookie is only ever sent to
`facebook.com` — the CDN needs none, and a redirect that leaves Facebook takes no
cookie with it.

What it cannot do: a video Facebook streams as separate audio and video tracks
(DASH, the default for Reels) has no single file to save. The sheet then offers
the address and the browser instead of a download that would produce a silent
clip.

## Look

Dark by design and free of Material Components: hand-built widgets, one accent
colour, no design library in the APK. **AMOLED black** in Settings turns the
chrome true `#000000`, and asks the WebView to darken the page itself — Android's
own algorithmic darkening, which rewrites colours instead of inverting pixels, so
photos and contrast survive; the page's backdrop is forced to true black on top of
that. Facebook's own dark mode (Facebook settings → Dark mode) is still the
cleanest result, and the two do not conflict.

Two quirks of Facebook's composer are handled deliberately: the network filter
never blocks an endpoint that writes (uploads, the composer, GraphQL) — blocking
one is how a wrapper ends up with an upload that hangs at 0%; and the
photo picker cannot be opened twice by a composer that fires two file inputs,
which is the bug people report as "it uploaded my photo twice".

## Video

Press Home while a video plays and it keeps playing in a small window, with a
**Pause** action and without the floating menu covering a third of the frame.
**Keep audio playing in the background** is off by default; turned on, leaving
zBook keeps the sound going behind a notification with its own pause button,
backed by a `mediaPlayback` foreground service so HyperOS does not kill it
mid-sentence.

What it will not do is put Facebook's video on a lock-screen media widget: a
WebView playing someone else's video has no `MediaSession`, and faking one to
grab the system's media controls is a bug report waiting to happen.

## What it deliberately does not do

* **No push notifications.** See above: the polling above is the closest a third
  party can get, and it is 15 minutes at best.
* **No session interception, no token copying, no proxy.** Login happens in
  Facebook's own page and never leaves the WebView.
* **No claims about calls being supported.** They work or they don't, and the
  app says which. Every layer has a **Messenger** button that hands the call to
  the official app when Meta refuses it inside a WebView.

## Build it yourself

```bash
./gradlew assembleRelease     # signed with signing/zbook.p12
./gradlew assembleDebug       # separate applicationId, for testing
```

CI: `.github/workflows/build.yml`

* push to a branch → build + artifact
* push a `vX.Y.Z` tag, or run the workflow manually → GitHub Release with one
  APK

The keystore in `signing/` is intentionally public (it only signs sideloaded
builds, and it must stay stable for updates to install). Override it with the
`ZBOOK_KEYSTORE_BASE64`, `ZBOOK_KEYSTORE_PASSWORD`, `ZBOOK_KEY_ALIAS` and
`ZBOOK_KEY_PASSWORD` secrets to use your own.

## Layout

```
app/src/main/java/com/zahidiubat/zbook/
  MainActivity.java        the shell: feed WebView + Messages layer + call layer
  web/                     WebView factory, clients, permission policy, injector,
                           network filter (rules in BlockRules), URL hygiene
  data/                    the Feature list every switch comes from, and Prefs
  media/                   saving pictures through MediaStore, and safe file names
  diagnostics/             the selector self-test
  ui/                      settings screen, palette, bottom sheet, hand-built widgets
  call/                    audio routing and the microphone foreground service
app/src/main/assets/
  block.js                 the blocking script (one try/catch per feature)
  blocklist.txt            the network filter
  selftest/fixture.html    the markup the self-test runs the blockers against
docs/RESEARCH_REPORT.md    reality check, how web/FB Lite calling works, the plan
```

## Licence

GPL-3.0. It is a WebView client for Facebook; it is not affiliated with Meta.
Logging in through a wrapper is the same grey area as every app in this family.
