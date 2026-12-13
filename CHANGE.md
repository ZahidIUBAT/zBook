## 0.2.1-rc3 — diagnostic build (crash reporting)

This build adds an on-device crash report so a failure that prevents the app
from starting can be identified without `adb`. When an uncaught exception
occurs, Nobook writes the full stack trace to `nobook-crash-*.txt` in its
app-private files directory and shows a dialog with the exception type and
the first frames of the trace.

No user-facing behaviour changes otherwise.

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
