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
apps. It is off in no way hidden — the switch is in Settings, and Diagnostics has
a **Check notifications now** button that reports exactly what the poll sees.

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
                           network filter, URL hygiene
  data/                    the Feature list every switch comes from, and Prefs
  diagnostics/             the selector self-test
  ui/                      settings screen and hand-built widgets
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
