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
| Watch tab | optional |
| Notification counts, like counts | optional, for a calmer feed |
| Empty home feed | the "messages and groups only" mode |
| Ad pixels and analytics | cancelled at the network layer before they leave the phone |
| `fbclid`, `l.facebook.com` redirect hops | stripped from every link |

Messages opens in the desktop layout, because the mobile layout refuses to
message anything that is not the Messenger app.

**Diagnostics** (menu → Diagnostics) proves the blockers still work: it runs
every filter against a fixture of Facebook's markup held inside the APK and shows
one pass/fail row per feature, plus the phone's WebView version and whether that
WebView supports blocking before first paint. A red row names the selector that
stopped matching — that is what "reels are back" looks like before it reaches
your feed.

Calls: mic and camera are granted only to Facebook/Messenger HTTPS origins,
`window.open` is captured into a full-screen call window, audio is routed as a
communication call, and a microphone-typed foreground service keeps the mic alive
with the screen off. This is best-effort — see
[the research report](docs/RESEARCH_REPORT.md#33-calling-how-it-actually-works-and-why-it-is-fragile)
for exactly why Meta can switch it off at any time.

## Notifications

Unread counts (messages, notifications, friend requests) are polled about every
15 minutes and turned into an Android notification only when a count **grows** —
the first check after installing is silent, and reading everything clears the
alert. No hidden browser: it is one HTTPS request carrying the WebView's own
login cookies, reading the counts out of the mobile site's tab bar.

This is polling, so it is never instant: Meta's servers only push to Meta's own
apps. It is in no way hidden — the switch is in Settings, and Diagnostics has a
**Check notifications now** button that reports exactly what the poll sees.

HyperOS postpones background jobs, so opening the app also refreshes a check that
is more than half an hour old. Diagnostics → Notifications states whether the job
is scheduled and how long ago the last check ran — the two facts that answer "why
was I not told?".

## Pictures and links

Long-press a picture for **Save image** and **Copy image address**; long-press a
link for **Copy link** and **Open in browser**. **Copy link to this page** is in
the menu, with tracking parameters already stripped.

Saving asks Facebook's CDN for the image's real file instead of copying the
scaled-down version off the screen. The file lands in `Pictures/zBook` through
MediaStore: no storage permission, no path the app was not given, invisible to
the gallery until it is complete. The login cookie is only ever sent to
`facebook.com` — the CDN needs none, and a redirect that leaves Facebook takes no
cookie with it.

Videos play inside the page and are not downloadable; the app says so rather than
pretending.

## Look

Dark by design and free of Material Components: hand-built widgets, one accent
colour, no design library in the APK. **AMOLED black** in Settings turns the
chrome true `#000000`, so on an OLED panel those pixels switch off
instead of glowing near-black.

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
