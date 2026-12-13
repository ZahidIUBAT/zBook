# Nobook

A distraction-free Facebook client for Android, built as a fork of
[ycngmn/Nobook](https://github.com/ycngmn/Nobook). It is a WebView wrapper around
`m.facebook.com` (mobile layout) and `facebook.com/messages` (desktop layout),
with the feed stripped of sponsored and suggested content.

<p align="center">
  <img src='images/nobook_github_cover.png' height='200' alt='nobook_cover'>
</p>

## Features

**Feed**

- Blocks sponsored ads, suggested posts, reels, stories, People You May Know and
  Groups posts.
- A curated network-level blocklist (based on Brave's lists) rejects ad and
  analytics requests before they reach the network, in addition to the DOM
  scripts that hide already-rendered sponsored cards.
- Optional filters for AI-generated posts and Marketplace recommendations.
- Media download, copy-to-clipboard, sticky navbar, AMOLED black, pinch-to-zoom,
  immersive mode and the original download/copy toolbar.

**Messaging and calling**

- The feed's Messages tab and a small **Calls** pill open a full-screen desktop
  Messages view. The mobile layout is not usable for messaging — Facebook serves
  "mobile browser can't use Messenger" — so messages are rendered with the
  desktop layout.
- Messenger voice/video calls can be started from that view. WebRTC needs three
  native pieces, all implemented here:
  - `WebChromeClient.onPermissionRequest` grants `RESOURCE_AUDIO_CAPTURE` and
    `RESOURCE_VIDEO_CAPTURE` for `facebook.com`/`messenger.com` over HTTPS only,
    after the runtime `CAMERA`/`RECORD_AUDIO` dialog.
  - `setSupportMultipleWindows(true)` plus `onCreateWindow`, which attaches a
    **new** WebView (never the parent) because Messenger opens the call page with
    `window.open()`.
  - `MODIFY_AUDIO_SETTINGS`, without which device selection can fail with
    `NotReadableError`.

**Privacy and plumbing**

- No analytics; scripts are bundled in the APK instead of being downloaded from
  the archived upstream repository, so the JavaScript that runs and the APK that
  ships cannot drift apart.
- Optional "Block trackers" switch (on by default) controls the network
  blocklist.

## Requirements and honest limitations

- Android 6.0+ (minSdk 23), targeting Android 14 (API 34). The APK is produced
  by CI; no physical-device test was run in this environment.
- Calls are **not** an officially supported Meta configuration. Meta's help pages
  name Chrome, Opera and Edge for Facebook video calling, and an embedded WebView
  is not among them. The WebView implementation is Chromium-based and does carry
  WebRTC, so calls generally work, but Facebook can change signalling or DOM
  without notice, and nothing guarantees future compatibility.
- Video calls are not end-to-end encrypted: media is encrypted with DTLS-SRTP
  between the two browsers, and Facebook's servers handle the session key.
- Camera and microphone permissions are requested the first time a call starts.
  Users can revoke them in system settings; calls will then fail with a browser
  permission error, as expected.

## Building

Open the project in Android Studio (File ▸ Open, then *Sync Project*) or build
from a terminal:

```bash
./gradlew assembleRelease
```

The release build is minified and resource-shrunk. Release APKs must be signed
with a keystore; see the release workflow below.

## Releases

`.github/workflows/create-release.yml` builds and publishes a signed APK:

- Triggered by pushing a `v*.*.*` tag, or manually from the Actions tab with a
  `release_tag` input.
- Installs the Android 16 (API 36) platform and build-tools, runs
  `assembleRelease`, zip-aligns, signs with the `KEYSTORE_FILE`,
  `KEY_ALIAS`, `KEYSTORE_PASSWORD` and `KEY_PASSWORD` repository secrets, and
  verifies the signature with `apksigner verify` before uploading.
- Publishes exactly one asset, `Nobook_<tag>.apk`. No debug APK and no
  checksum/hash files are produced.

## Attribution

Fork of [ycngmn/Nobook](https://github.com/ycngmn/Nobook) (GPL-3.0), itself built
on [compose-webview-multiplatform](https://github.com/KevinnZou/compose-webview-multiplatform).
The network blocklist design follows
[Ufoex/Faceboost](https://github.com/Ufoex/Faceboost); its rule set is adapted from
[Brave's adblock lists](https://github.com/brave/adblock-lists).
