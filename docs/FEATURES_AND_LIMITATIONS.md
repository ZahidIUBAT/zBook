# Nobook fork — findings and implementation notes

This document records what was verified before implementing the fork, how the
calling path works, and what the shipped code does about it. It is written for
reviewers; the README is the user-facing summary.

## 1. Reality check

**Upstream is frozen.** `ycngmn/Nobook` was archived by its owner on 2026-08-19.
The repository still exists and its last release (v0.1.1) works, but no feature
work can arrive from upstream. Every behaviour this fork changes had to be
changed locally, and the scripts used to be fetched from upstream's raw
directory — a URL that now serves a permanently frozen snapshot. That is why the
fork bundles its JavaScript in the APK and no longer downloads it: a downloaded
script set would silently stay on upstream's last version forever, regardless of
what the APK contained.

**The mobile layout cannot message.** Facebook serves the mobile WebView a
"mobile browser can't use Messenger" interstitial. Nobook 0.1.1's release notes
state this explicitly ("dropped Messenger support on default (mobile) layout;
use Desktop layout mode instead"), and the mobile navbar's Messages button in
earlier versions only switched the app into desktop layout. Forks hit the same
wall (e.g. `eepiemi/Materialbook#22`, `#44`). Any messaging or calling feature
therefore depends on the desktop layout or an explicit `messenger.com`/`m.me`
load; it cannot be bolted onto the mobile feed.

**WebView is a browser, not a supported Meta client.** Meta's help pages name
Chrome, Opera and Edge for Facebook video calling, and group calling is not
available in Firefox. An embedded WebView is not on that list. Android's WebView
is Chromium-based and does carry WebRTC (since Android 5.x), so the media
engine exists; the difference is that Meta can change signalling or DOM at any
time without notice, and no compatibility guarantee exists. The honest framing
for users is "works today, not officially supported", not "supported".

**The old Lite apps are gone.** Messenger Lite — the app that did voice/video
chat in 2018 — was deprecated on 18 September 2023 and removed from the Play
Store. Facebook Lite remains the lightweight official client (a few MB, built-in
messaging, Data Saver, dark mode from app version 181), but it is a native app
with a curated feature set, not a stripped WebView. "Close to Facebook Lite"
here means small payload, no feed clutter, low data use — not an identical
feature list.

## 2. How desktop calling works

Messenger web calls are WebRTC. The flow is:

1. The caller taps the camera icon in a conversation. Messenger's servers open a
   signalling channel (a WebSocket) and exchange SDP offers/answers and ICE
   candidates between the participants.
2. Media then flows peer-to-peer. STUN is used to discover the public mapping;
   TURN relays are used when direct NAT traversal fails (the fallback path, not
   the default).
3. Media is encrypted with DTLS-SRTP. Codec negotiation picks VP8/VP9/H.264 and
   adapts bitrate to network conditions. Screen sharing is desktop-only.
4. Group calls extend the same session with more participants.

This is **not end-to-end encryption**: the media is encrypted between the two
browsers, but the session key is handled by Facebook's servers. It is a
different property from "encrypted in transit", and the documentation should not
imply otherwise.

The browser-side prerequisites are exactly the ones a WebView must satisfy:
a secure context (HTTPS), `getUserMedia()` permission, a working audio device,
and a place where `window.open()` can go. Messenger opens the call page in a new
window; if the page cannot create one it fails silently rather than showing an
error.

## 3. What the fork implements

| Requirement | Implementation |
| --- | --- |
| Block sponsored posts | Existing `adblock.js` (DOM, MutationObserver) plus network rules `||facebook.com/ads/^` and `||facebook.com/ajax/bz^` |
| Block reels / stories / suggested / PYMK / groups | Existing `hide_reels.js`, `hide_stories.js`, `hide_suggested.js`, `hide_pymk.js`, `hide_groups.js`; settings toggle each |
| Block trackers | `BraveBlockList` + bundled `brave_blocklist.txt` (network layer), `BlockingWebViewClient` returns an empty `text/plain` response; `isAdsPixelUrl` drops `fbsbx.com/paid_ads_pixel` frames |
| Calls reachable | `messages_tab.js` redirects the mobile Messages tab and adds a **Calls** pill; `ExternalRequestInterceptor` routes any Messages URL to `MessagesActivity` |
| Calls permitted | `MediaPermissions.webMediaGrant` + `MessagesPermissionBridge`: HTTPS, `facebook.com`/`messenger.com` only, camera/mic only; runtime `CAMERA`/`RECORD_AUDIO` dialog |
| Call window | `NobookWebView.setSupportMultipleWindows(true)` + `MessagesWebChromeClient.onCreateWindow` creates a **new** WebView, attaches it to a full-screen dialog and hands it to Chromium via `WebViewTransport`. Reusing the parent throws `IllegalArgumentException` |
| Audio device selection | `android.permission.MODIFY_AUDIO_SETTINGS` |
| Desktop rendering | `MessagesActivity` loads `facebook.com/messages` with `DESKTOP_USER_AGENT` |

The grant policy is deliberately narrow, mirroring what Messenger itself needs:

- `http://` is refused (getUserMedia requires a secure context).
- `facebook.com.evil.com`, `facebook.com@evil.com`, `evil.com` are refused.
- `RESOURCE_PROTECTED_MEDIA_ID` and `RESOURCE_MIDI_SYSEX` are refused; only
  `RESOURCE_AUDIO_CAPTURE` and `RESOURCE_VIDEO_CAPTURE` are ever granted.

The same policy is unit-tested in `MediaPermissionsTest` in the reference
implementation (`Ufoex/Faceboost`) and was ported unchanged in spirit.

## 4. Known limitations and risks

1. **No compatibility guarantee.** Meta's supported-browser list excludes
   WebView; a page change can break call entry points without an app update.
2. **Popup handling is version-sensitive.** `WebView.WebViewTransport` requires
   API 24; on API 23 the fork falls back to loading the inbox directly in the
   popup window.
3. **Call media is not end-to-end encrypted** (see above).
4. **Permissions are runtime-gated.** Revoking camera/mic in system settings
   makes calls fail with a browser permission error; the app cannot and
   should not bypass that.
5. **The mobile layout remains read-only for messaging.** Messages are opened in
   a separate activity; there is no in-feed chat panel.
6. **Settings chrome still uses Material3 primitives.** The feed itself is a
   WebView and contains no Material design; the app's own settings surfaces
   still use `Switch`, `Text` and `Icon` from `androidx.compose.material3` for
   their controls. Replacing those with a custom design system is a separate
   visual refactor and was not mixed into the calling/blocking work, so a
   future change can do it without touching the WebView plumbing.
7. **Blocklist coverage is bounded.** The bundled list is a curated subset of
   Brave's lists (~30 third-party hosts plus first-party path rules). It is
   intentionally not exhaustive: over-blocking Facebook's own `ajax/mercury`,
   `ajax/chat` and `ajax/composer` endpoints would break the feed, so those are
   explicit exceptions.

## 5. Verification performed

The Kotlin sources compile cleanly against the pinned toolchain (AGP 9.1.0,
Kotlin 2.3.10, Compose WebView Multiplatform 2.0.3, JDK 17, API 36) in the CI
`Build check` workflow; the successful run is visible on the pull request.
That workflow runs the same `assembleRelease` task the release pipeline runs,
so compilation and resource packaging are covered. Signing, zip-aligning and
`apksigner verify` remain covered only by the release workflow itself, which
needs the repository's keystore secrets and therefore cannot be exercised
without them. No physical-device test was possible in this environment.

## 5. Release pipeline

`.github/workflows/create-release.yml` runs on `v*.*.*` tags or manually with a
`release_tag` input. The four signing secrets it needs, and the commands for
creating and uploading them, are written out in
`docs/RELEASE_SIGNING_SETUP.txt`. It installs the Android 16 platform and build-tools (the
project compiles against API 36, which the runner image does not ship by
default), runs `assembleRelease`, zip-aligns, signs with the repository's
`KEYSTORE_FILE` / `KEY_ALIAS` / `KEYSTORE_PASSWORD` / `KEY_PASSWORD` secrets,
verifies the signature with `apksigner verify`, and publishes exactly one asset:
`Nobook_<tag>.apk`. No debug APK and no checksum or hash files are produced.
