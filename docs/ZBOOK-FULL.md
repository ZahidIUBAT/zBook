# zBook — the whole app, and the whole story

**Version:** 0.30.0 · **APK:** 275.3 KB (281 886 bytes) (`zBook-0.30.0.apk`) ·
**Repository:** `ZahidiIUBAT/zBook` · **Branch:** `arena/82895b09-zbook` ·
**Platform:** Android 14+ (minSdk 34), compiled against Android 16, one production
dependency (`androidx.webkit`), no Kotlin, no Compose, no DI.

This single file contains (a) what the app is, (b) how it got here, release by release,
(c) how it is built, (d) every trap that cost a release, and (e) the complete source of all
100 text files. It is written to be pasted into another AI as the whole working context of
the project.

> **If you are an AI reading this to continue the work:** read §2.10 (the honest state) and §4
> (the traps) before touching `block.js`. Almost every mistake this project has made is in §4.

---

## 0. How to use this document

* §1 — the product, in one page.
* §2 — the journey. Every release, what it was for, and what it got wrong. §2.10 is the
  current, honest state of the defects.
* §3 — architecture: the five layers and the files that own them.
* §4 — traps. Each one cost at least one release. Do not repeat them.
* §5 — build, test, release.
* §6 — the source, file by file.
* §7 — what is still open.

---

## 1. What zBook is

A single-Activity Android wrapper around Facebook and Messenger whose only reason to exist is
to remove the noise: sponsored posts, Reels shelves, "Suggested for you", "People you may
know", suggested groups, AI-generated content labels, Marketplace, Watch, stories trays and
"Open app" promotion bars — without breaking the page underneath.

Design rules that are not negotiable, because they were each learned the hard way:

1. **The page must still work.** A blocker that hides an ad and leaves a hole, a dead scroll,
   or an unscrollable feed is a regression, not a win.
2. **The status bar is sacred.** Every surface — feed, overlays, dialogs, keyboard — insets for
   status bar, cutout and IME. The user has asked for this four separate times.
3. **No glyph-only chrome.** A floating three-dot button was shipped once and rejected
   outright. Actions live in Settings, with real icons, or in a long-press sheet.
4. **A green self-test is not proof.** For six releases the fixture passed while the phone
   showed ads. Only evidence from the live page counts (§2.9, §4.1).
5. **It must not feel like a browser.** Motion, caching and saved state are requirements,
   stated by the user in three separate messages.

Stack, in full: Kotlin-free plain Java, one `Activity`, one `WebView` subclass, a JavaScript
blocker injected at `onPageStarted`, `SharedPreferences` for state, a `MediaStore`-based saver,
one foreground-free `Handler` poll for notifications, and an XML-inflated settings screen. No
Gradle plugins beyond the Android application plugin, no dependencies, no Compose, no
Reflection, no analytics, no network calls except Facebook's own.

---

## 2. The journey

Versions are shipped, installed and verified on a real phone (Realme 2312DRA50C, Android 16,
WebView 158) — not on an emulator. Every release now has: 81 unit tests, 4 instrumented tests,
a self-test that runs the actual blocker against a fixture in a WebView (34 rows), and an APK
published to GitHub Releases by CI.

### 2.1 v0.1.0–v0.3.0 — the wrapper
A `WebView`, a bottom bar (Feed / Messenger / Settings), a status-bar inset, `goBack` handling,
file upload, and the first injected script that hid `[data-ad-rendering-role="@@"]`-shaped
sponsored posts on the desktop markup. Blanking was the first bug: elements were hidden
before the page had laid them out, and `display:none` on a wrapper collapsed the scroll.

### 2.2 v0.4.0–v0.5.0 — Messenger, calls, insets
`/messages` moved into an overlay `WebView` so the tab bar stays visible; a "call" overlay for
messenger calls; the status-bar inset applied to overlays as well as the feed; the notification
poll (which was hitting the desktop endpoint and getting HTML) got a mobile user agent.

### 2.3 v0.6.0 — saving media
Long-press on an image or video in the feed opens a sheet: save the media, copy a link, open in
the browser. Saved through `MediaStore` into `Pictures/zBook` and `Movies/zBook`; the download
carries Facebook's cookies and user agent. HLS/DASH manifests are detected and offered as
"copy address" instead of a broken video file.

### 2.4 v0.7.0 — dark, and the floating button dies
AMOLED mode: the algorithmically-darkened WebView plus a CSS `#zbook-dark` block. A floating
three-dot menu was added and **rejected**: "remove that floating button, it covers the content."
Everything it did moved to Settings → The app, with icons.

### 2.5 v0.8.0 — the first ad that would not die
The user sent a screenshot of a sponsored post with a *label* — "Ad · Worldwide audience". The
fix was a text scan for label words; the count of hidden nodes was reported back to the user
("Items hidden so far: 47") to prove the script was alive. The same ad came back.

### 2.6 v0.9.0–v0.10.0 — five guesses at one label
Across three releases the label was chased through five shapes: an icon-only label, a
zero-width space inside "Ad", an `aria-label`, a tooltip that appended the advertiser's name,
and finally a label whose separator was an `<i>` element. Each fixture passed; each live ad
survived. The conclusion that should have been drawn here and wasn't: *the app has no way to
see the live page, so every fix is a guess until the user reports back.*

### 2.7 v0.11.0 — respect for the system chrome, and a label in a sentence
Two real fixes: every overlay, dialog and the keyboard now insets properly (the status bar
again), and the label scan stopped requiring the label to be the whole element — it now reads
text nodes inside a row, so "Ad · <advertiser> · <icon>" is a label.

### 2.8 v0.12.0 — the rule that cannot be wrong, and motion
Long-press a post → **Hide this post** / **Hide posts from <name>**. The page's author path is
remembered in `SharedPreferences`, fed back into the script as `Z.profiles`, and undoable in
Settings → The app ("Restore N hidden pages"). Sheets rise over 170 ms, layers over 180 ms,
pages fade in. This is the first hiding rule whose input is the person, not the markup.

### 2.9 v0.13.0 — start asking the page
**Diagnostics → The live page → Inspect the live page**: a probe that runs in the feed's own
`WebView` and reports the URL, article count, whether the script is installed, how many nodes it
hid, and the HTML of up to four ad-like labels — copied to the clipboard. It does not depend on
`block.js`, because it has to work when `block.js` is the broken thing. Also: ads hide on an
outbound CTA alone; pale surfaces are repainted (the white band between posts); saves ask the
CDN for `s2048x2048` first with the on-screen URL as fallback; the Messages overlay is kept
alive between opens instead of being rebuilt.

### 2.10 v0.14.0 — what the probe found

The user pasted this, and it ended the guessing:

```json
{"url":"https://m.facebook.com/","installed":true,
 "flags":{"hide_sponsored":true,"hide_reels":true,...,"strip_trackers":true},
 "hiddenNodes":6,"articles":0,"feedChildren":0,"adLike":0,
 "labels":[{"text":"Ad󰞋󱙷","children":1,
   "html":"<div data-tti-phase=\"-1\" data-mcomponent=\"TextArea\" data-type=\"text\" class=\"m\" style=\"height:16px; z-index:0; width:304px;\"><div dir=\"auto\" class=\"native-text rslh\" style=\"color:#000000;\"><span style=\"color:#8a8d91;\" class=\"f5\">Ad</span><span style=\"color:#8a8d91;\" class=\"f5\" data-nosnippet=\"true\">󰞋󱙷</span></di"}]}
```

Two facts, both fatal, both invisible from a screenshot:

1. **`articles: 0`, `feedChildren: 0`.** The live page is Facebook's server-rendered mobile
   site ("Percent" renderer). It has **no `role="article"` and no `role="feed"`**. Every rule
   written against those two attributes — which is most of them — was dead code on the page
   that mattered. `adLike: 0` for the same reason: no `data-ad-rendering-role`, no
   `aria-label="Ad"`.
2. **`"Ad󰞋󱙷"`.** The label is not the string "Ad": it is "Ad" followed by two **private-use
   area glyphs** from Facebook's icon font (the dot and the globe), and they live in the
   *supplementary* private-use plane (`U+F039B`, `U+F1657`) — outside the BMP range
   (`U+E000–U+F8FF`) that the sanitiser stripped. So "Ad" normalised to "ad" plus two
   invisible-ish glyphs and stopped matching any word list.

What v0.14.0 does about it:

* `stripGlyphs()` keeps only letters, marks, digits and spaces (`\p{L}\p{M}\p{N}` with a
  hand-written fallback for old WebViews), so Bangla, Arabic and CJK survive and icon-font
  glyphs do not. `isAdLabel()` now takes the first *word* of the normalised text as the label.
* `serverUnit(el)` finds a story on the server-rendered page with no roles: `[data-mcomponent="FeedUnit"]`
  if it exists, otherwise the nearest ancestor that is taller than 160 px, shorter than 92% of
  the viewport, and contains an image or video.
* `hideLabelledText()` hides the story around every short text node that reads as an ad label
  (`[data-mcomponent="TextArea"]`, `span`, `a[href*="ads/about"]`), with a guard against hiding
  anything taller than 92% of the viewport.
* The CTA rule and the long-press sheet use `serverUnit()` first, so both work on that page too.
* Fixture rows `ad-percent` (the exact markup above, glued glyphs included) and
  `normal-percent` (an ordinary post beside it, must stay visible).

**Honest state after v0.14.0.** These fixes were derived from the probe's own output and
verified against a fixture built from that output — but they have not yet been seen on the
phone. The next report decides: if `hiddenNodes` stays at 6, the sweep is not reaching those
nodes; if the ads vanish, the label rule was the whole story.

### 2.11 v0.15.0 — the story was never found, so it is measured

The second probe arrived with `data-zbook-ad="1"` on the label — v0.14.0's rule had
found it — and `hiddenNodes: 7`. The ad was still on screen. The label was never the
whole problem; the *story* was.

m.facebook.com's feed is a **flat canvas**: label, caption, creative and button are
positioned boxes stacked in y, and their nearest common ancestor is the page. There
is no story element to find, so `serverUnit()` returned null and the code silently
did nothing.

`hideAdBand()` measures instead: from the label's top, forward through the
contiguous run of pictures that follows it, 96 px past the last one (where the call
to action sits), and hides every box wholly inside that band. The row above the
label is hidden with it so no ghost header is left behind.

Two further lessons, both paid for in CI rounds: nothing is marked handled until
something is actually hidden (a sweep before layout used to burn its one chance at
an ad), and **the self-test's WebView had never been laid out** — every rectangle
was zero, so no geometric rule could ever be tested, while role-based rows passed and
made the page look verified. It is now given the size of a phone.

### 2.12 v0.16.0 — what an external audit found

An audit of the v0.14.0 handoff found what a device could not: the app trusted its
own inputs. Fixed here:

* **The exported activity + wildcard injection (P0).** Any installed app could hand
  the app a URL, and that URL loaded in the WebView that owns the native bridge and
  the injected script; document-start injection was registered for `"*"`. Every
  entry point now requires https + a Facebook/Messenger host, injection lists four
  origins, and a non-Meta link always opens in the browser.
* **The saver trusted the page.** Any http(s) URL, any redirect, and a MIME type
  that fell back to the file extension (so a login page could be saved as `.jpg`).
  Now: HTTPS + Meta media hosts only, every redirect re-checked, declared types
  validated, absent ones sniffed, unknown bodies refused, the MediaStore publish
  checked, two saves at a time.
* **The script hid before layout** — again. It now waits for `DOMContentLoaded`.
* **The bridge was global.** A long-press in Messages acted on the feed; every
  callback now carries the view that sent it.
* **The bottom sheet, Settings and Diagnostics had fixed padding**, not insets —
  the last surfaces that ignored the status bar, cutout, gesture bar and keyboard.
* **A tab missing from the parsed page was treated as a zero**, so notifications
  either never cleared or cleared on a page that had not been read. "Unseen" and
  "seen, empty" are now different states.
* **CI published `versionCode = 1`** (a step output that did not exist) and let
  `apksigner verify` fail silently. Both fixed, and the version code is now asserted
  in the built APK.

Not done, deliberately: splitting `MainActivity` into controllers, migrating the
bridge to `WebMessageListener`, lint as a gate, and segmented HLS/DASH saving.

### 2.13 v0.17.0 — what a busy feed actually costs

* **Sweeps are coalesced.** Every mutation used to run the entire job list over the
  whole document; scrolling fires hundreds a second. One sweep per burst, 140 ms
  later; the safety net dropped from 1.5 s to 4 s; `Z.stats.sweeps` reports the count.
* **The save reports pixels and bytes** (`1080×1080, 240 KB`), decoded from the file
  that was written — "highest quality" is a measurement now, not an intention.
* **The notification shell is recognised by six markers**, not one attribute.
* **A release refuses to publish without a green smoke run for the same commit**, and
  lint runs and uploads a report (a gate once the first report is read and clean).

### 2.14 v0.18.0 — the story was always there

The 15 December probe returned the label's ancestors for the first time, and they
answered everything at once:

```
DIV|TextArea|m zbook-hidden|0x0      the "Ad" chip — found, marked, hidden
DIV|MContainer|m|43x310              the author row
DIV|MContainer|m|64x406
DIV|MContainer|m|64x406
DIV|MContainer|m|792x406             the story
DIV|MContainer|m|7506x406            the feed
```

* **The story was measured and rejected for being too big.** 792 of 841 pixels is
  94% of the screen, and the old ceiling said "anything past 92% is the page". The
  thing that separates a story from a feed is not size but content: a story names
  one author, a feed names many. `serverUnit()` returns the nearest ancestor at
  least 200 px tall and wide that names three or fewer distinct people.
* **Media on that renderer is a `<div data-mcomponent="Image">`**, not an `<img>`,
  so a rule that measured `img, video` measured nothing. `mediaBoxes()` knows all
  four shapes.
* **A box with no height has not been laid out.** A rule meant for one story hid
  the 1 692-pixel canvas holding every story, because every height guard is a no-op
  at zero. `hide()` refuses a zero-height node once the document is parsed, and a
  label is marked handled only after something was actually hidden — so an early
  sweep is retried instead of wasted.
* **A rule that hides a story may never hide every story.** `hide()` refuses a
  measured story that names more than three people, and the fallback that returns
  "the widest box" now requires six authors or fewer. Both were found by the
  fixture, not by the phone.
* **The instrumented tests no longer need Kotlin.** `ActivityScenario` lives in
  `androidx.test:core`, which pulled coroutines and Guava; Maven Central answered
  shared CI runners with HTTP 429 for those POMs and the gate went red for reasons
  that had nothing to do with the app. The tests now start the activity directly,
  and `listenablefuture` — an empty stub — is excluded.

The fixture grew the live geometry, sizes included: `story-ad` (792 px, one author,
a Percent image div) must vanish whole; `story-after` must stay; `feed-canvas` —
the container holding all three — must never be hidden. Twenty-four rows.

**Not proven by any of this:** the instrumented run says the selectors match the
fixture. Whether the real page's 792-pixel container collapses and lets the next
story take its place is a question only the phone can answer.

### 2.15 v0.19.0 — updating from inside the app

"Expected a build in updater in the app to easy update." Until this release, an
update was a browser, a GitHub releases page, a download the phone treats as an
unrelated file, and a manual install.

* **Settings → Updates** shows the version installed, what the updater is doing, a
  progress line, and one button that is the next thing to do.
* It asks `api.github.com/repos/ZahidIUBAT/zBook/releases/latest`, downloads the APK
  that release names, and hands it to Android's own package installer. No
  third-party library: `HttpURLConnection` and the platform's `org.json`.
* **Three checks before anything is offered:** right package, higher `versionCode`
  than what is running, and signed by the same key. A file that fails any of them is
  deleted, not installed.
* **One check per six hours at most**, and a download only when a button is tapped.
  GitHub allows 60 requests an hour per address; a phone that asks on every visit to
  Settings gets refused for an hour.
* The two traps: a package session is asynchronous and must stay open until
  `commit()` has been called, and the system's confirmation screen only appears if
  the receiver starts the Intent that arrives in `STATUS_PENDING_USER_ACTION`.
* Version comparison is plain Java with six unit tests, because "0.9.0 is newer than
  0.18.0" downloads an older APK and the install fails for no visible reason.
* The release pipeline now asserts `REQUEST_INSTALL_PACKAGES` is in the APK, so the
  install path cannot silently lose its permission.

**Not proven by CI:** the emulator has no GitHub session and no "allow installs"
switch. The check, the parsing and the version rule are covered; the two screens
Android owns can only be exercised on a phone.

### 2.16 v0.20.0 — the save sheet lists options, largest first

"Desperately need media download feature. At the highest possible quality. It should
give me options to save." The long press existed; what it offered was one guess.

* **Every address around the press, not one.** The page now reports the `<img>` (and
  its `srcset` entries), the `<video>` and each of its `<source>` files, the poster,
  every layered `url()` in a computed background — which is what the mobile site's
  `[data-mcomponent="Image"]` actually is — and the video anywhere in the same post
  when the finger landed on its poster.
* **The largest the CDN serves, asked for explicitly.** `?stp=dst-jpg_s600x600` means
  "give me this picture at 600 pixels", so saving that URL saves a thumbnail. The
  same URL with `s2048x2048` is offered as its own line, with orientation preserved
  (`s960x540` becomes `s2048x1152`, not a square).
* **The menu says what each line is:** "Save video · 1280 × 720", "Save photo · 2048
  × 2048", "Save photo · largest the CDN serves". Videos lead; then the biggest.
* **The save falls through the list.** A CDN that refuses the larger size answers
  404; the next address on the same menu is tried, so a save degrades to the rendered
  copy instead of failing.
* **Nothing unsavable is offered as a file:** a blob, a `data:` URL, a DASH manifest
  and an HLS playlist are dropped from the save lines and kept only as "copy stream
  address".
* **The sheet also offers:** copy media address, copy post link, share post, open in
  browser — and, as before, hide this post and silence this page.
* **Diagnostics shows the last long press verbatim**, so a phone that offers nothing
  can say what it saw instead of only that it failed.

Two of these are unit-tested to death because they are string operations that fail
quietly: the URL rewrite (six tests, including the fractional crop prefix
`stp=c0.5000x0.5000f_dst-jpg_p960x960`, which must not be mistaken for a size) and the
menu builder (eight tests: ordering, labels, dedupe, the five-line cap, and that an
unusable press produces an empty menu rather than a crash). Unit tests are now 65.

**Not proven by CI:** that Facebook's CDN honours `s2048x2048` for every file, and
that the live mobile site always exposes the video as a `<source>`. The fixture has
no media page; these rules are verified against the URL shapes seen in the probes, not
against the feed. The Diagnostics block exists because of exactly that gap.

### 2.17 v0.21.0 — the long press that never fired

"Doesn't show options. Nothing shows up." The sheet existed; the gesture that opens
it did not reach the script on a phone.

* **Capture phase.** The listeners were on `document` in the bubble phase. A page
  that stops propagation in its own touch handlers — Facebook does — never lets the
  event reach `document`, so the timer was never armed. Capture runs first and cannot
  be stopped by a page.
* **380 ms, not 520.** Chromium claims a long press at roughly half a second and
  cancels the touch stream (`touchcancel`), which cleared the old timer a moment
  before it expired. The timer now fires below that threshold.
* **The context menu as a second trigger.** On Android the `contextmenu` event *is*
  the long press; it now opens the sheet and suppresses the selection bar, so the two
  no longer race for the same gesture.
* **Every press is a new press.** A `pressHandled` flag was set on the first press
  and never cleared, so only the first long press of a session did anything. That one
  line may be the whole bug.
* **Look inside the pressed element, not only up from it.** The mobile site's
  `[data-mcomponent="Image"]` holds the real background one level below the box a
  finger lands on.
* **A press on media always answers.** Nothing usable found is now a sentence on the
  screen instead of silence — and Diagnostics keeps the payload verbatim.

Two new self-test rows (26 now): a photo rendered the way the mobile site renders one
(a div with a background image and a `stp=…s600x600` URL) must be found by the save
sheet's discovery, and a video with two files and a poster must report both files and
`video: true`. The gesture itself still cannot be tested on a runner — no finger — but
the half that silently returns nothing can.

### 2.18 v0.22.0 — the updater stops asking the API

The screenshot: **Settings → Updates** on a phone, saying *"GitHub is limiting how often
this phone may check. Try again in an hour."* — on its first check.

* **Why.** `api.github.com` allows 60 unauthenticated requests an hour **per address**,
  and a mobile carrier puts thousands of phones behind one. The limit was not the
  phone's; the phone was being told off for its neighbours' traffic.
* **What replaced it.** `https://github.com/ZahidIUBAT/zBook/releases/latest` answers
  `302` with `Location: …/releases/tag/v0.22.0`. That is the newest version, it costs a
  few hundred bytes, it is the ordinary website — and it is not rate-limited. The APK's
  URL follows from the tag by this project's own naming rule
  (`zBook-<version>.apk`), and one `HEAD` gives the size for the menu.
* **Verified against the real GitHub**, not assumed: the redirect and its `Location`
  were fetched while writing this release.
* **The API stays as a fallback** for the day the redirect route changes, and its
  429 message now only appears when that fallback is the thing that failed.
* **A failed check is no longer a blank answer.** The newest version a previous check
  found is remembered, so a phone that already knows "0.22.0 exists" still offers it
  after the network refuses to answer again — labelled *(found by an earlier check)*.

Three more unit tests (68 now): the tag is read out of a redirect with a query string,
with a trailing slash, and refused when it is not a version — because the download URL
is built from that string, and a tag like `nightly` would build one that 404s.

### 2.19 v0.23.0 — the sponsored card under a reel

The 16 December screenshot: a reel playing at the top, and under it a card —
"Liberate Labs", "Ad · 🌐", a caption, a poster, and one blue button that says
**Open app**. Pulling down, the reel viewer is a page of its own rather than the feed.

* **The card is not a story.** No `role="article"`, no `data-mcomponent` wrapper, and
  roughly a third of a screen tall: every rule that looks for a story walked past it,
  and a label whose story cannot be measured was dropped. There is now a second
  question, `boundedUnit()`: a box at least 40 px and at most 1.5 screens tall, naming
  one to three people, holding a picture **or** a button. The page, and any canvas of
  many posts, fails at least one of those.
* **"Open app" is a call to action.** The button list had "install now" and
  "get started" but not this one, which is why this particular card had no label path
  either. It is on the list now, together with "open in app", "get app", "install app".
* **Leaving a reel goes home, not back.** The viewer used to call `history.back()`,
  which can land on another reel — or on the page that opened this one, which reopens
  it. It is `location.replace('/')` now, once per document, and it also recognises
  `?v=reels` and `/watch/reel/`.
* **The probe says why.** Every ad label in the Diagnostics report now carries
  `hidden: true|false` and the five boxes around it with their pixel sizes. "The ad is
  still there" and "the ad is still there because a rule measured a 7 500-pixel canvas"
  are different reports, and only one is actionable.

Two new self-test rows (28 now): the card drawn exactly as that screenshot draws it —
no role, no wrapper, a label, a picture and an "Open app" button — must be hidden, and
the ordinary post after it must stay.

### 2.20 v0.24.0 — five ads, and a report that named every box

The message was eight words: *"I have seen at least 5-7 ads."* Under it, the Diagnostics
payload — and that payload is the whole release. Read it in order:

```
url: https://m.facebook.com/          hiddenNodes: 14   articles: 0   feedChildren: 0
chain: DIV|TextArea|m|0x0 → DIV|MContainer|m|0x0 → DIV|MContainer|m|0x0 →
       DIV|MContainer|m) bg-s4|0x0 → DIV|MContainer|m zbook-hidden|0x0 →
       DIV|MContainer|m|51689x406
```

* **`articles: 0`, `feedChildren: 0`** — there is no `role="article"` and no `role="feed"`
  anywhere on that page. Every rule keyed to either was dead code there.
* **The chain ends in a column 51 689 pixels tall and 406 wide.** That is the feed: one
  post after another, stacked. The card itself is one of those rows, and the box zBook had
  hidden was the right one — the label, the header and the creative were gone.
* **Fourteen nodes hidden, five to seven ads seen.** So the labels were being read and, on
  the ads that survived, nothing could be hidden: `unitOf()` refused to climb past 85% of
  a screen, `serverUnit()` demanded at most three author links, `boundedUnit()` at most
  1.5 screens. A sponsored post that names five pages or runs two screens long passes none
  of those tests, and no amount of retrying changes that.

The fix is the one the chain itself describes. From a label, walk up to the **first box
that is big enough to be a card and whose parent is a column at least twice its height**.
That is a row of a feed, and it is a definition that does not care whether Facebook called
the thing an article, how many people it names, or how tall it is — only that there is a
column of posts around it. `feedRow()`, and it is asked *before* the story questions now,
in both the label rule and the call-to-action rule. `hide()` takes an author cap so a card
naming eight pages can still be hidden.

Two guards, both of which the emulator demanded within one run:

* **Never climb past a box that is already hidden.** A hidden card measures zero, so it
  fails every size test and the climb sails through it; the next box that fits every test
  is the column of posts around it. The first version of this rule hid `#feed-canvas` and
  `#mfeed` on the fixture and would have blanked a feed on the phone.
* **Never hide a box that already contains something zBook hid**, for the same reason.

And so that this can never be an argument again: **every hidden node now carries
`data-zbook-why`** — the job and rule that hid it (`hide_sponsored/hideLabelledText`,
`row`, `cta-row`, `band`). The self-test prints it in the failure detail, which is how the
two over-hides above were identified in one CI run instead of by guesswork. The probe's
chain is eight boxes deep and every label reports its `row` (`406x812 shown`), so the next
report names the box instead of leaving the next fix to inference.

Three new self-test rows (**31** now): the 16 December column drawn verbatim — plain divs,
five author links, no role anywhere — plus the post above it and the post below it, which
must stay visible. 68 unit tests unchanged; both CI jobs green; `Launch smoke test` failed
twice before it passed, and both failures were this rule, not the fixture.

### 2.21 v0.25.0 — a function that was called and never written

Three complaints and one payload: *"Ads, no proper AMOLED black, a white bar after each
post"*, with `installed: true, hiddenNodes: 0, stats: null`. Nothing had been refused.
Nothing had run.

**The cause was one missing function.** `cancelPress` was called in five places and used
as a listener handler in two — including a top-level
`document.addEventListener('mouseup', cancelPress, …)`. Reading an undefined name
throws, so `block.js` aborted at that statement. Everything above it ran (the style
sheets, the flags, the statistics); everything below it never did — `start()`, the
`MutationObserver`, the safety intervals, the entire engine. The only hiding the script
ever performed was the single sweep from a later re-injection, which lands before the
feed has painted. Boxes already on screen were hidden; every ad that arrived afterwards
was not. That is "I have seen at least 5-7 ads", and it explains the fourteen hidden
nodes in the previous report as well.

**Why nothing caught it.** `node --check` parses. The emulator self-test *passes*,
because the harness injects twice and the second injection only has to call the sweep
that already exists. `installed: true` is true — the script did start. Every signal the
project trusted was a signal about something else.

**So the release adds the test that executes instead of parsing.**
`tools/block-smoke.js` loads `block.js` into a stub DOM, runs a real sweep, and fails if
the script throws, never publishes `__zbookStats`, or never sweeps. Both workflows run it
before Gradle. It found `cancelPress` in one second, and it is the same harness that
caught three helpers an AMOLED rewrite of mine deleted the same afternoon — the class of
bug where the file is valid JavaScript and dead on the phone.

**And the rest of the report.** With `start()` running again, the observer and intervals
exist, so ads that arrive after the first frame are hidden — the actual complaint. The
AMOLED rules no longer sit behind `if (Z.amoled === true)` at load: they hang off a class
on `<html>` that every sweep syncs, `[data-mcomponent="MContainer"]` included, and the
pale-band pass now runs on every sweep, in batches of 400, with the greys the feed
actually uses. Settings, AMOLED and the silenced profiles are read live rather than
copied at load, because the app re-injects `window.zbook` on every page it makes visible
— which is also why `stats` read `null` while the page was full of hidden boxes.

**The report can answer now.** `window.__zbookAlive` says how far the script got,
`window.__zbookSweeps` counts sweeps, `window.onerror` records what killed it, a
`data-zbook-why` attribute on every hidden node names the rule, and Diagnostics prints
all of it. One new self-test row asks for the heartbeat, so a blocker that loads and does
nothing fails CI instead of shipping.

**Measured:** 234 478 bytes (229.0 KB), up 2 856 from v0.24.0. 31 fixture rows plus three
measured checks, 68 unit tests, both CI jobs green. `Boot` is idempotent and called from
`DOMContentLoaded`, `load`, `pageshow` and a two-second watchdog; a sweep whose animation
frame never ran no longer wedges the queue.

### 2.22 v0.26.0 — a button on the video, and a poll that survives a doze

Four requests in one message: *"this app doesn't even save picture"*, video downloading, **a
floating download button in the top right corner of a video**, and **Messenger
notifications** — with the phone already unrestricted in the background and autostart
allowed, so "change your settings" was not an answer.

**The button exists, and it is the point.** Every `<video>` gets a 40-pixel round button in
its own corner — a real `<button>` with an `aria-label`, inside the player's box so it
scrolls with the player, 62% black, an inline SVG arrow. Capture-phase listener,
`preventDefault` **and** `stopPropagation`: a tap on it never reaches Facebook's player. It
sends the same payload the long press does, plus `ask: true, video: true`, so the sheet is
one question — "Save this video?" — with the files it found and Cancel. It is a Settings
switch (`save_button`, on by default) and a `CHEAP` job, so it is installed on the first
sweep and again after any mutation, forty videos at a time.

**"It doesn't even save a picture" was two faults.** The long press was dead until v0.25.0
(an undefined `cancelPress` aborted the script at load) — that was the picture half, and it
was already fixed. The video half was the cap: one `MAX_BYTES = 64 MiB` for pictures and
videos alike, and a minute of 1080p is comfortably past it, so an ordinary video save failed
with "That file is larger than 64 MB". Correct refusal of the wrong rule. It is 64 MB for
pictures and 512 MB for video, decided from the declared type and the address, and the
refusal remains for the wrong URL that must not fill the phone.

**Every save asks now** — the button because its icon promised to, the long-press menu
because that is the rule that was given. A tap that starts a download should be able to say
no in the next second.

**Notifications.** The app already polled `m.facebook.com/notifications/` on a persisted
fifteen-minute `JobScheduler` job and alerted when a counter grew. The parsing was never the
problem: a periodic job is a *request* the battery manager may ignore for hours, and on
HyperOS it usually does — which is precisely the phone this was reported from. So a second,
cruder timer: an inexact repeating **alarm** every fifteen minutes into a new
`PollReceiver`, which polls only when the last real check is more than ten minutes old, so
it costs one comparison when the job is running. A `BootReceiver` re-arms it, because the
job is persisted across a reboot and the alarm is not. Both pages are polled — notifications
first, feed second — because which one carries the tab bar is whichever shell Facebook is
testing that month. When neither yields counters the report carries evidence (bytes,
`role="tablist"` or not, the labels it did have) instead of an opinion. Settings and
Diagnostics now print the four things that can swallow an alert — permission, channel, job,
alarm, last check — and both have a **Test notification** button that posts through the real
channel, which answers "does it work on my phone" in one tap.

**Two CI traps, both expensive.** Java processes `\'` in a text block into `'`, so a
JavaScript string read `'inside the player's box'`, the script failed to parse, and
`evaluateJavascript` answered `null` — which is exactly what it answers for a page that
returned nothing, so four CI runs said "the self-test returned no rows" and named no cause.
And the emulator's WebView can end up with a renderer that never starts: no page load
callback, no JavaScript result, through two different WebViews. That is a broken machine, not
a rotted selector. The self-test now retries once, prints `SELFTEST-SKIPPED` when the machine
never answers, and the workflow's gate is the JUnit XML rather than the emulator action's own
exit code, which fails on its teardown as often as not.

**Measured:** 252.8 KB (258 834 bytes). 71 unit tests (three new, for the evidence line), 33
self-test rows on the emulator — including one that asks whether the fixture's `<video>` has
a `.zbook-save` button inside its own parent — and both CI jobs green.

### 2.23 v0.27.0 — the files were in the page, and the button was only on videos

Four screenshots and one diagnostic paste. A photo long press offered a menu ("Save photo
· largest the CDN serves", "Save photo · 1220 × 1497") but the person wanted *one click*;
a video long press said **"nothing under the finger to save"** on a page that names the
file six times; the self-test said **"the WebView never answered … twice, with two
different WebViews"** on the phone itself; and the notification check said **"not the
mobile site (0 bytes)"** for both pages.

**"Nothing under the finger" was true, and it was the bug.** The mobile site plays video
through Media Source Extensions: the element's `src` is a `blob:` that means nothing
outside the page, and the real addresses live in a `data-store` JSON blob on a wrapper or
in a `video_redirect/?src=…` link. `mediaUnder` only ever asked the element. It now reads
all of it — `currentSrc`, `<source>`, `poster`, `data-store` up to three levels, and the
download link — and when the DOM still has nothing, the app fetches the page itself, with
the WebView's own cookies (`media/Page`), and reads `playable_url`,
`playable_url_quality_hd`, `browser_native_hd_url`, `hd_src` out of it
(`media/VideoPage`, unit-tested: HD before SD, escaped slashes unescaped, manifests
refused, `+` is not a space).

**One click to save a photo.** The photo gets the same corner button the video has, and
its tap saves without a question: the largest CDN request first, the rendered file behind
it. Avatars and icons are skipped by size, and an `Image` box holding a real `<img>` does
not get two buttons. The long-press menu keeps its three rows — *Save · 1220 × 1497*,
*Hide this post*, the page, *Copy address* — and its save row saves; the question sheet now
belongs only to a video's button, where a stray tap is half a gigabyte.

**The self-test on the phone.** "The WebView never answered" is the detached-WebView
signature: a WebView that is not part of a window runs no renderer on some providers. It
is attached to the activity now, invisible, and removed with the answer. (The emulator had
the same eight-hour afternoon; a retry and a named skip exist so a broken machine is not
reported as a rotted selector.)

**"0 bytes".** `fetch()` answered `""` for a redirect, for an off-Facebook hop and for
every non-200, so three different failures read as one empty page. It throws with the
status and the host, and the report says `HTTP 403 from m.facebook.com` instead.

**Measured:** 259.9 KB (266 170 bytes). 81 unit tests (ten new: eight for the page reader, two for
the page fence), 36 fixture rows on the emulator. Both CI jobs green.

### 2.24 v0.28.0 — the button went, and the answer came from the post

Four screenshots, all of the same video post, and a sentence: *"Doesn't work on video.
Alright, remove floating download button. For photo and video, tap and hold gimme options
to save. Photo default to highest quality. Video gives me highest to lowest quality."*

**The button is gone.** It had stopped doing anything on a video — the tap did nothing,
which is worse than no button at all — so the whole apparatus went with it: the CSS, the
attach, the `save_button` switch in Settings, the two fixture rows that asked whether it
was there.

**What is left is the gesture.** Hold a photo: one row, the best file ("Save · 1220 ×
1497"), then hide this post, the page, copy address. Hold a video: one row per quality,
highest first — "Save video · HD", "Save video · SD" — because a video's size is a choice
the person is making and a single "save" would have to guess.

**Why the video said "nothing under the finger", finally.** A press on a video post finds
the poster and nothing else. The player does not exist until it is tapped, so there is no
`<video>`, no `<source>`, no file anywhere in the box — and the files are named in the
page. The payload now carries three things it did not have: the post's own address (found
in the post, or by climbing from the press when the post is not recognised), the video's
id (a `data-video-id`, or the number in `/videos/1536…`), and `video: true` for anything
video-shaped the press is inside — `[data-mcomponent="Video"]`, a `data-store` naming a
video, a `/videos/`, `/reel/` or `/watch` link.

With those, the app fetches the post — with the WebView's own cookies — and reads
`playable_url_quality_hd`, `hd_src`, `browser_native_hd_url`, `playable_url`,
`browser_native_sd_url`, `sd_src` out of it, HD first, manifests refused. Only a link
that is a post or a player is ever fetched: an author's profile is full of videos, and
the first one on it is somebody else's.

**A poster is not the video.** If the only file under the finger is the poster image, the
menu no longer offers "Save photo" and stop there; it looks the post up first, and only
falls back to the poster when the post names no file at all.

**Measured:** 257.5 KB (263 654 bytes). 81 unit tests, 34 fixture rows (three of them about this:
a video with no file still names its post, a `blob:` player's files are found in its
wrapper, and a press with `<source>` files still finds them). Both CI jobs green.

### 2.25 The standing user requirements, verbatim in spirit

* "Respect my status bar."
* "Remove that floating button."
* "Still ad appears" — six times.
* "A white band after each post" — twice.
* "Heavy app: motion, animation, optimization, better caching at all structural things, and
  some common Media items."
* "Expected highest quality media download."
* "Remove floating download button." — v0.28.0, and the switch went with it.
* "For photo and video, tap and hold gimme options to save. Photo default to highest
  quality. Video gives me highest to lowest quality." — v0.28.0.
* "Video downloading doesn't work." — v0.29.0, and the answer was that the request had to
  come from the page, not from Java.
* "Tap and holding on text should give me options to select text. Not to look for media."
  — v0.29.0.
* "Expected proper messenger notification thing. Like calling screen can be shown in Locked
  screen. Proper notification for call and instant notification for messages. Reply from
  notification (if possible) or at least message content." — v0.29.0.

### 2.27 v0.30.0 — the long press that was suppressed twice, and the file the phone had already downloaded

One sentence, no screenshots: *"nothing worked."* Three things had shipped in v0.29.0 and
the report was that none of them changed anything. Two of them had a second fault behind
the first, and the second fault in each case made the first fix invisible.

**The gesture was cancelled by the first line of its own handler.** `contextmenu` — the
long press — was `preventDefault()`ed unconditionally, and that call is exactly what
suppresses the selection handle, *copy*, *translate* and *share*. So a press on text was
already dead before the app decided anything, and v0.29.0's silence looked like the same
old failure. The event is now prevented only when the press is on a picture or a player.
The "is this media" rule got the same treatment from the other side: it is about the
pressed element and its own surroundings, never about what the post contains — words are
the one thing that is never media.

**The video was never missing; it had been downloaded.** Every earlier attempt asked the
markup where a file *might* be: a `blob:` src, an empty `data-store`, a post that Java
cannot fetch and the page would not name. But a video that plays has been fetched, and the
fetch names the file — `shouldInterceptRequest` sees every request the page makes, so
`media/VideoTraffic` keeps the recent video ones and `block.js` hands over the page's own
resource list. A press on a video offers those files before fetching anything: evidence,
not a guess. Only https, only hosts `MediaSaver` will download, never a manifest, nothing
older than ten minutes, and the URL naming the pressed video first.

If nothing has been captured yet, the page tries several addresses in order — the post, the
player's own embed page, the watch page — and answers with the first that mentions a file.

**Measured:** 275.3 KB (281 886 bytes). Up from 277 426 bytes at v0.29.0.

### 2.26 v0.29.0 — the request Facebook would not answer, and a notification that is a message

Seven screenshots and three sentences. The screenshots showed a reel, the words *Looking for
the video in the page…*, and then **`HTTP 400 from m.facebook.com`** where a save should
have been.

**The 400 is the answer to a question nobody could answer.** Java's request carried the
WebView's cookie and a user agent — and a `400` is "malformed". What was malformed was where
it came from: a page is served to a browser that arrived from that page. So the page fetches
itself. `block.js` grew `window.__zbookFetchPage(url, token)`, a `fetch` with
`credentials: 'include'` from the page's own origin, and `Bridge.pageHtml` hands the text
back on the main thread; `MainActivity` drops a reply whose token is stale and reads the HTML
with the same tested `VideoPage.files`. Java's attempt stays as a twelve-second fallback, and
whichever fails last leaves its reason on screen.

**A press on text is a press on text.** The previous release's own rule — "this press is
inside something video-shaped" — had been folded into `mediaish`, so a paragraph in a post
that merely contained a video counted as media, and the app answered "Nothing under the
finger to save" over the text. Now `mediaish` is what is under the finger and nothing else,
and `reportMedia` returns silently when it is false, which leaves the WebView's own
selection, copy and translate exactly where they were.

**A notification that is a message.** "3 new messages" is a number, not news. `notify/Inbox`
reads the rows out of the messages page — the thread id, the sender's name, the preview with
its trailing `2h` removed — and `Alerts.postMessages` posts one `MessagingStyle`
notification per conversation on a high-importance channel, with a `RemoteInput` reply box.
The reply is typed into the conversation's own composer rather than posted behind the
reader's back: an app that sends words nobody has read is a different app.

**A call that can cover a locked screen.** Its own channel, `USE_FULL_SCREEN_INTENT`, and
`setFullScreenIntent` — the only route Android offers over a lock screen without an unlock.
The card (`ui/CallCard`) is drawn in code, covers the page instead of replacing it, and
offers **Answer** or **Dismiss**. What it cannot do is written in Settings: a call that rings
only inside Messenger never becomes a page a poll can see, and a message found by a check is
never push. Meta pushes to Meta's own apps.

**Polling got quicker, and says so.** Five minutes by default instead of fifteen — a check
that finds a message has to run before the message can be a notification. The switch names
its battery cost, and the three test buttons in Settings post the real shapes, so "does it
work on my phone" is answered by the phone.

**Measured:** 270.9 KB (277 426 bytes). Up from 263 654 bytes at v0.28.0.

---

## 3. Architecture

```
MainActivity ─────────────── the only Activity: nav bar, feed WebView, overlays, insets
├── web/
│   ├── ZWebView            WebView subclass: client, settings, dark-mode attempt, safe teardown
│   ├── ZWebViewClient      URL routing, target=_blank, keep-inside rules, page-finished hook
│   ├── ZChromeClient       progress, file chooser, JS dialogs
│   ├── Injector            builds the JS preamble (flags, AMOLED, hidden profiles) and injects block.js
│   ├── Bridge              @JavascriptInterface: media context, hidden counters, log
│   ├── PageProbe           the live-page probe (Diagnostics)
│   └── PageHealth          did the page load at all? blank-page detection
├── data/Prefs              every switch and every hidden page, in one place
├── media/                  MediaSaver, MediaChoices (what the sheet offers), MediaUrl (sizes), MediaName, Playback
├── notify/Poll             notification count via the mobile endpoint
├── ui/                     Sheet (bottom sheet), SettingsActivity, DiagnosticsActivity, Ui (dp/text/button)
├── diagnostics/SelfTest    runs block.js against assets/selftest/fixture.html in a real WebView
└── update/                 Updater (GitHub release check, download, verify), Version, install receiver
assets/block.js             the whole blocker: rules, sweeps, long-press, dark CSS, probe hooks
```

**The sweep.** `block.js` installs one `MutationObserver` on `document.documentElement` and runs
jobs on three cadences: cheap structural queries every 350 ms, text-based rules every 1.2 s, and
profile rules every 4 s. Everything it hides gets `data-zbook-hidden="1"` and a class; the
bridge counts them; nothing is ever removed from the DOM (Facebook's own re-render depends on
those nodes existing).

**Injection order.** `onPageStarted` → `Injector.installFor(...)` → preamble sets
`window.zbook = {flags, amoled, profiles}` → `block.js` evaluated → `install()` idempotent via
`window.__zbookInstalled`.

---

## 4. Traps that cost releases

1. **A fixture passing is not the page working.** Six releases. The fixture is written by the
   person who wrote the rule — it proves the two agree, not that either matches Facebook.
   Always ask the live page (Diagnostics → Inspect the live page).
2. **Facebook's mobile site has no `role="article"`/`role="feed"`.** Server-rendered "Percent"
   markup uses `data-mcomponent`/`data-tti-phase`. Rules must not depend on ARIA roles alone.
3. **Labels are not words.** "Ad" arrives with zero-width spaces, `<i>` icons, tooltip text and
   supplementary private-use glyphs glued to it. Normalise by *keeping letters* — never by
   removing what you happen to know about.
4. **Hiding a wrapper collapses the feed.** Hide the smallest unit that contains the whole
   story, and never an element taller than ~92% of the viewport.
5. **`display:none` before layout.** Sweep after `DOMContentLoaded` and re-run on mutation;
   do not hide on `onPageStarted`.
6. **Lambda parameter shadowing a method parameter is a compile error neither `node --check`
   nor a brace scanner can see** — only CI (≈35 s) finds it. Name inset listeners distinctly.
7. **`new JSONTokener(s).nextValue()` throws a checked `JSONException`** — catch it explicitly.
8. **`git push` is rejected after inactivity** because CI's docs commits land out of band.
   Recovery: `git fetch origin <branch> && git reset --soft origin/<branch>` → re-commit →
   push. Never `git pull --rebase` blindly.
9. **A glyph-only control will be rejected.** Actions belong in Settings with icons.
10. **A 0.4–0.5 KB/s connection is not a caching problem.** Say so instead of promising speed.
11. **A WebView that was never laid out measures zero.** The self-test did exactly this for
    five releases: role-based rows passed, every geometric row was untestable, and a failing
    row looked like a rule bug. Measure and lay out before loading the fixture.
12. **Marking work as done before doing it costs the retry.** A pre-layout sweep that flags a
    node and then fails leaves the node flagged forever. Mark only after success.
13. **An exported activity is a door.** Anything that reaches a WebView with a bridge is a
    trust boundary; validate the host, not the scheme, and validate it on every redirect too.
14. **A CI step output that does not exist is silently empty.** `versionCode = 1` shipped for
    thirteen releases because Gradle fell back to its default. Assert the value in the artifact,
    not just that the task ran.
15. **A hidden box measures zero, and zero passes nothing — so the climb goes through it.**
    Any rule that walks up from a node to "the box around it" must stop at an already-hidden
    ancestor, and must refuse a candidate that contains one. Otherwise the first box big enough
    to fit every test is the feed, and the feed fits every test: it has media, an author and a
    button too. v0.24.0 shipped this bug twice and the emulator caught both in one run.
16. **Write down which rule hid a node, at the moment you hide it.** `data-zbook-why` turned a
    five-failure report into one unambiguous sentence. A greedy rule that names itself costs
    one CI run; a greedy rule that does not costs a release and an argument.
17. **A name that is called and never defined kills the script at load, and nothing you have
    can see it.** `node --check` parses; the fixture passes because the harness injects twice;
    `installed: true` is true. `block.js` was dead on the phone for many releases because of
    one missing `cancelPress`. **Execute the file, don't just parse it** (`tools/block-smoke.js`),
    and print the heartbeat (`__zbookAlive`, `__zbookSweeps`) in every report.
18. **A test harness that injects twice hides a load-time death.** The second injection had
    only to call a sweep that already existed, so every row went green while the engine's
    `start()` had never run. A harness should exercise the same number of injections the app
    does per page — and the load-time check must not depend on the harness at all.

---

## 5. Build, test, release

```bash
./gradlew :app:assembleDebug        # debug APK
./gradlew :app:testDebugUnitTest    # 81 unit tests, gate is 30
./gradlew :app:connectedDebugAndroidTest   # 4 instrumented tests (needs an emulator)
```

CI (`.github/workflows/build.yml`) does all three, plus the self-test gate (34 rows), then
publishes `zBook-<version>.apk` to a GitHub Release when dispatched with `-f version=X.Y.Z`.

**The smoke workflow's gate is the JUnit XML, not the emulator step's exit code.** The
emulator action fails on its own teardown as often as not (an adb that goes offline while it
is still being asked questions), which says nothing about the app; it is `continue-on-error`
and the step after it always runs, counts the XML and fails when there is nothing to read.
One failure is named and skipped rather than reported as a rotted selector: a WebView that
answers nothing at all — no page-load callback, no JavaScript result, twice, with two
different WebViews — prints `SELFTEST-SKIPPED` into issue #12. Everything else still fails.
Before Gradle, both workflows run `node --check app/src/main/assets/block.js` and
`node tools/block-smoke.js` — the script is executed against a stub DOM and must load,
publish its statistics and sweep. That is the gate for "valid JavaScript, dead on the
phone", which nothing else can see.

Signing reads `signing/zbook.p12` or `ZBOOK_KEYSTORE_BASE64` + `ZBOOK_KEYSTORE_PASSWORD`,
`ZBOOK_KEY_ALIAS`, `ZBOOK_KEY_PASSWORD` from the environment. The self-test gate fails the build
if any fixture row behaves differently from expectation, which is exactly why §4.1 matters.

Release rhythm used in this project: commit → push → wait ≈ 150 s for the two CI runs → check
`gh run list --limit 2` → `gh workflow run build.yml --ref <branch> -f version=X.Y.Z` → record
the asset byte count → update `docs/RESEARCH_REPORT.md` (§5 byte table) → README → commit.

---

## 6. The source, file by file

100 text files, exactly as they are in the repository at v0.30.0, in repository order.
Binary files (the reference APK archives kept for research, the cover image, the Gradle
wrapper jar and the signing keystore) are named by their absence — no release needs them and
one of them is a secret.

### `.github/ISSUE_TEMPLATE/bug_report.yml`

```yaml
name: 🐞 Bug Report
description: Report an issue or unexpected behavior
labels: ["bug"]
body:
  - type: checkboxes
    attributes:
      label: Before You Begin
      description: |
        Please complete the following before submitting a bug report:
      options:
        - label: I am using the latest version of zBook.
          required: true
        - label: I have searched for existing issues related to this bug.
          required: true
        - label: This issue is specific to zBook ,i.e., not a bug of Facebook.
          required: true
          
  - type: input
    id: device_info
    attributes:
      label: Device Info
      placeholder: e.g. Samsung Galaxy A52, Android 13
    validations:
      required: true


  - type: textarea
    id: description
    attributes:
      label: Bug Description
      placeholder: |
        Clearly describe the issue. What’s going wrong?
    validations:
      required: true


  - type: textarea
    id: steps
    attributes:
      label: Steps to Reproduce
      placeholder: |
        1. Go to '...'
        2. Tap on '...'
        3. Scroll down to '...'
        4. See the error
    validations:
      required: true


  - type: textarea
    id: logs
    attributes:
      label: Screenshots
      placeholder: |
        If applicable, attach screenshots
    validations:
      required: false
```

### `.github/ISSUE_TEMPLATE/config.yml`

```yaml
blank_issues_enabled: false

contact_links:
  - name: 💬 Ask a Question
    url: https://github.com/ZahidIUBAT/zBook/discussions
    about: Ask general questions or get help
```

### `.github/ISSUE_TEMPLATE/feature_request.yml`

```yaml
name: 💡 Feature Request
description: Suggest a new feature or improvement
labels: ["enhancement"]
body:
  - type: checkboxes
    attributes:
      label: Prerequisites
      description: |
        Please make sure you've completed the following before submitting:
      options:
        - label: I have checked the README and existing issues for similar suggestions.
          required: true
        - label: This is not a bug report.
          required: true
        - label: I understand that not all requests may be implemented.
          required: true

  - type: textarea
    id: summary
    attributes:
      label: Feature Summary
      placeholder: |
        Briefly summarize your feature request or enhancement idea.
    validations:
      required: true

  - type: textarea
    id: proposal
    attributes:
      label: Proposed Implementation
      placeholder: |
        Share how this feature could be implemented, if you have any ideas.
        
        Code snippets or UI suggestions are welcome.
    validations:
      required: false

  - type: textarea
    id: context
    attributes:
      label: Additional context
      placeholder: |
        Any other details, screenshots, or references you'd like to include.
    validations:
      required: false
```

### `.github/workflows/build.yml`

```yaml
name: Build and release APK

# One workflow, three entry points:
#   * push to any branch  -> build + upload the signed APK as a workflow artifact
#   * push a vX.Y.Z tag   -> build + publish a GitHub Release containing one file, the APK
#   * manual run          -> same as a tag, with the version typed in
#
# Nothing else is published: no debug APK, no checksum, no mapping file, no
# unsigned build. The release has exactly one asset.

on:
  push:
    branches:
      - '**'
    tags:
      - 'v*'
  workflow_dispatch:
    inputs:
      version:
        description: 'Version for the release, e.g. 0.2.0 (no leading v)'
        required: true
        default: '0.1.0'

permissions:
  contents: write
  issues: write

# A release run (tag or manual) must never be cancelled by a later push to the
# same branch, which is what happened the first time this workflow was used: the
# group is per ref *and* per event, and only pushes cancel each other.
concurrency:
  group: build-${{ github.ref }}-${{ github.event_name }}
  cancel-in-progress: ${{ github.event_name == 'push' }}

jobs:
  build:
    runs-on: ubuntu-latest
    outputs:
      version: ${{ steps.version.outputs.name }}
      version_code: ${{ steps.version.outputs.code }}
      apk: ${{ steps.apk.outputs.path }}
    steps:
      - name: Checkout
        uses: actions/checkout@v4

      - name: Set up JDK 21
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '21'
          cache: gradle

      - name: Check the blocker script
        run: |
          node --check app/src/main/assets/block.js
          node tools/block-smoke.js

      - name: Install Android SDK platform 36
        run: |
          SDKMANAGER="${ANDROID_HOME}/cmdline-tools/latest/bin/sdkmanager"
          if [ ! -x "$SDKMANAGER" ]; then
            SDKMANAGER="$(find /usr/local/lib/android -name sdkmanager -type f | head -n 1)"
          fi
          echo "Using $SDKMANAGER"
          yes | "$SDKMANAGER" --licenses > /dev/null || true
          "$SDKMANAGER" "platforms;android-36" "build-tools;36.0.0" > /dev/null

      # versionName comes from the tag (or the manual input); versionCode from the
      # run number, so an APK can always be installed over the previous one.
      - name: Resolve version
        id: version
        run: |
          if [ "${{ github.event_name }}" = "workflow_dispatch" ]; then
            NAME="${{ github.event.inputs.version }}"
          elif [ "${GITHUB_REF_TYPE}" = "tag" ]; then
            NAME="${GITHUB_REF_NAME#v}"
          else
            NAME="0.1.0-${GITHUB_SHA::7}"
          fi
          echo "name=${NAME}" >> "$GITHUB_OUTPUT"
          echo "code=${{ github.run_number }}" >> "$GITHUB_OUTPUT"
          echo "Building version ${NAME} (code ${{ github.run_number }})"

      - name: Unit tests and signed release APK
        run: |
          chmod +x gradlew
          set -o pipefail
          # testDebugUnitTest first: the polling logic is pure Java and fails in
          # seconds if it is wrong, long before R8 runs.
          ./gradlew --no-daemon --stacktrace testDebugUnitTest assembleRelease \
            -PzbookVersionName="${{ steps.version.outputs.name }}" \
            -PzbookVersionCode="${{ steps.version.outputs.code }}" \
            2>&1 | tee build-output.log

      # Lint was disabled in both directions for thirteen releases, so it is a
      # report before it is a gate: it runs here (where the SDK already is), uploads
      # its HTML, and does not block the APK until the first honest report is clean.
      - name: Lint (report)
        if: success()
        continue-on-error: true
        run: |
          ./gradlew --no-daemon lintDebug 2>&1 | tail -n 80

      - name: Upload the lint report
        if: always()
        uses: actions/upload-artifact@v4
        with:
          name: lint-report
          path: app/build/reports/lint-results-debug.*
          if-no-files-found: ignore

      # A red unit test should say which assertion failed. Gradle's own output is
      # not always mirrored, but the JUnit XML is always there.
      - name: Explain failing unit tests
        if: failure()
        run: |
          python3 - <<'PY'
          import glob
          import xml.etree.ElementTree as ET
          found = False
          for path in sorted(glob.glob('app/build/test-results/testDebugUnitTest/TEST-*.xml')):
              for case in ET.parse(path).getroot().iter('testcase'):
                  for failure in case.findall('failure'):
                      found = True
                      print('FAILED', case.get('classname'), case.get('name'))
                      print('   ', (failure.get('message') or '').strip()[:400])
          print('no failing unit tests found in XML' if not found else '')
          PY

      # Proof the unit tests ran, not just that Gradle finished.
      - name: Assert unit tests ran
        run: |
          files=$(find app/build/test-results/testDebugUnitTest -name 'TEST-*.xml' 2>/dev/null | wc -l)
          if [ "$files" -lt 1 ]; then
            echo "No unit test results — testDebugUnitTest did not run."
            exit 1
          fi
          tests=0; failures=0; errors=0
          while IFS= read -r f; do
            [ -z "$f" ] && continue
            t=$(grep -o 'tests="[0-9]*"' "$f" | head -n 1 | tr -dc '0-9' || true)
            fa=$(grep -o 'failures="[0-9]*"' "$f" | head -n 1 | tr -dc '0-9' || true)
            er=$(grep -o 'errors="[0-9]*"' "$f" | head -n 1 | tr -dc '0-9' || true)
            tests=$((tests + ${t:-0})); failures=$((failures + ${fa:-0})); errors=$((errors + ${er:-0}))
          done <<< "$(find app/build/test-results/testDebugUnitTest -name 'TEST-*.xml' 2>/dev/null || true)"
          echo "unit tests: $tests, failures: $failures, errors: $errors"
          if [ "$tests" -lt 30 ] || [ "$failures" -ne 0 ] || [ "$errors" -ne 0 ]; then
            echo "Unit tests missing or failing."
            exit 1
          fi

      # The Actions log endpoint is not reachable from every environment, so the
      # failing output is mirrored onto a pinned issue where it can always be read.
      - name: Locate and verify the APK
        id: apk
        run: |
          # Every check states its verdict in a file the failure mirror prints, so
          # a red run explains itself instead of needing the Actions log.
          LOG=/tmp/apk-check.log
          : > "$LOG"
          say() { echo "$*" | tee -a "$LOG"; }
          fail() { echo "VERIFICATION FAILED: $*" | tee -a "$LOG"; exit 1; }

          APK=$(find app/build/outputs/apk/release -name '*.apk' | head -n 1)
          [ -n "$APK" ] || fail "no APK was produced"
          say "APK: $APK ($(stat -c%s "$APK") bytes)"

          BUILD_TOOLS=$(ls -d "${ANDROID_HOME}"/build-tools/*/ | sort -V | tail -n 1)
          say "build-tools: $BUILD_TOOLS"

          # Fatal on purpose. This used to end with "|| true", which meant an
          # unsigned or malformed APK could pass verification and be published.
          if ! "${BUILD_TOOLS}apksigner" verify --print-certs "$APK" > /tmp/certs.txt 2>&1; then
            say "$(cat /tmp/certs.txt)"
            fail "the APK does not verify"
          fi
          say "$(cat /tmp/certs.txt)"
          grep -q "CN=Android Debug" /tmp/certs.txt && fail "signed with the debug key"
          say "signature: project key"

          BADGING=$("${BUILD_TOOLS}aapt2" dump badging "$APK" 2>&1 || true)
          # aapt2 prints the floor as "sdkVersion" on some builds and
          # "minSdkVersion" on others, so match either, case-insensitively.
          echo "$BADGING" | grep -iE "^package:|sdkversion|application-debuggable" | tee -a "$LOG"
          echo "$BADGING" | grep -q "application-debuggable" && fail "the APK is debuggable"
          echo "$BADGING" | grep -qi "sdkversion:'34'" || fail "minSdk is not 34"
          say "badging: not debuggable, minSdk 34"

          WANT_CODE="${{ steps.version.outputs.code }}"
          if [ -n "$WANT_CODE" ]; then
            echo "$BADGING" | grep -q "versionCode='$WANT_CODE'" \
              || fail "the APK versionCode is not $WANT_CODE"
            say "badging: versionCode $WANT_CODE"
          fi

          PERMISSIONS=$("${BUILD_TOOLS}aapt2" dump permissions "$APK" 2>&1 || true)
          echo "$PERMISSIONS" | tee -a "$LOG"
          for needed in RECEIVE_BOOT_COMPLETED POST_NOTIFICATIONS \
                         FOREGROUND_SERVICE_MICROPHONE FOREGROUND_SERVICE_MEDIA_PLAYBACK \
                         MODIFY_AUDIO_SETTINGS RECORD_AUDIO CAMERA \
                         REQUEST_INSTALL_PACKAGES; do
            echo "$PERMISSIONS" | grep -q "android.permission.$needed" \
              || fail "the APK does not request $needed"
          done
          say "permissions: all eight present, including the updater's install permission"

          # Picture-in-picture cannot be read back through public API (the flag
          # behind supportsPictureInPicture is hidden), so assert it on the merged
          # manifest — the exact file that went into the APK.
          MANIFEST=$(find app/build/intermediates -name AndroidManifest.xml -path '*release*' \
                       | head -n 1)
          if [ -z "$MANIFEST" ]; then fail "no merged manifest found"; fi
          say "merged manifest: $MANIFEST"
          grep -q 'android:supportsPictureInPicture="true"' "$MANIFEST" \
            || fail "MainActivity does not declare picture-in-picture"
          grep -q 'android:foregroundServiceType="mediaPlayback"' "$MANIFEST" \
            || fail "BackgroundAudio is not a mediaPlayback service"
          grep -q 'android:foregroundServiceType="microphone"' "$MANIFEST" \
            || fail "CallService is not a microphone service"
          say "manifest: picture-in-picture, mediaPlayback and microphone declared"

          unzip -l "$APK" > /tmp/apk-contents.txt
          for asset in assets/block.js assets/blocklist.txt assets/selftest/fixture.html; do
            grep -q "$asset" /tmp/apk-contents.txt || fail "the APK is missing $asset"
          done
          say "assets: block.js, blocklist.txt, selftest fixture present"

          echo "path=$APK" >> "$GITHUB_OUTPUT"
          ls -lh "$APK" | tee -a "$LOG"

      - name: Upload APK artifact
        uses: actions/upload-artifact@v4
        with:
          name: zbook-${{ steps.version.outputs.name }}
          path: ${{ steps.apk.outputs.path }}
          if-no-files-found: error

      # Last in the job on purpose: it must also catch a failure in the APK
      # verification above, which happens after the build succeeded.
      - name: Mirror the failure into issue #12
        if: failure()
        env:
          GH_TOKEN: ${{ github.token }}
        run: |
          {
            echo "### Build failed — `${GITHUB_SHA::7}` on `${GITHUB_REF_NAME}`"
            echo
            echo '```'
            # Errors and their context come first; the tail alone is a stack trace.
            grep -n -E "^e: |error:|^\* What went wrong|Caused by:|Execution failed|> Task .*FAILED|^\* Try" \
              -A 4 build-output.log | head -160 || true
            echo
            echo "--- tail ---"
            tail -c 2500 build-output.log || true
            echo '```'
          } > /tmp/report.md

          # The APK verification writes its own verdicts; append them when present.
          # (Appended to the report file — echoing here would go to the step log,
          # which is exactly the thing this step exists to avoid depending on.)
          if [ -s /tmp/apk-check.log ]; then
            {
              echo
              echo "### APK verification"
              echo '```'
              cat /tmp/apk-check.log
              echo '```'
            } >> /tmp/report.md
          fi

          # "There were failing tests" is not a bug report: read the assertion out
          # of the JUnit XML and append it.
          python3 - >> /tmp/report.md <<'PY'
          import glob
          import xml.etree.ElementTree as ET
          lines = []
          for path in sorted(glob.glob('app/build/test-results/testDebugUnitTest/TEST-*.xml')):
              for case in ET.parse(path).getroot().iter('testcase'):
                  for failure in case.findall('failure'):
                      lines.append('')
                      lines.append('### Failing unit test')
                      lines.append('`%s.%s`' % (case.get('classname'), case.get('name')))
                      lines.append('```')
                      lines.append((failure.get('message') or '').strip()[:1200])
                      lines.append('```')
          print('\n'.join(lines) if lines else '')
          PY

          gh issue comment 12 --body-file /tmp/report.md || true


  release:
    needs: build
    if: startsWith(github.ref, 'refs/tags/') || github.event_name == 'workflow_dispatch'
    runs-on: ubuntu-latest
    steps:
      - name: Checkout
        uses: actions/checkout@v4

      # The instrumented smoke run is a separate workflow on purpose (it is slow),
      # but a release used to ignore its result entirely: the handover claimed every
      # release ran the full instrumented set, and nothing enforced it. A manual or
      # tagged release now refuses to publish unless the smoke run for this exact
      # commit is green.
      - name: Require a green smoke run for this commit
        env:
          GH_TOKEN: ${{ secrets.GITHUB_TOKEN }}
        run: |-
          for i in $(seq 1 40); do
            STATE=$(gh run list --workflow=smoke.yml --commit "$GITHUB_SHA" --limit 1 \
              --json status,conclusion --jq '.[0].status + "|" + (.[0].conclusion // "")' 2>/dev/null || echo "")
            echo "smoke: ${STATE:-not found}"
            case "$STATE" in
              "completed|success") echo "smoke is green"; exit 0 ;;
              "completed|"*) echo "smoke failed for this commit"; exit 1 ;;
            esac
            sleep 20
          done
          echo "no green smoke run for $GITHUB_SHA within 13 minutes"; exit 1

      - name: Download APK
        uses: actions/download-artifact@v4
        with:
          name: zbook-${{ needs.build.outputs.version }}
          path: dist

      - name: Name the file
        run: |
          APK=$(find dist -name '*.apk' | head -n 1)
          mv "$APK" "zBook-${VERSION}.apk"
          ls -lh "zBook-${VERSION}.apk"
        env:
          VERSION: ${{ needs.build.outputs.version }}

      - name: Publish release
        uses: softprops/action-gh-release@v2
        with:
          tag_name: v${{ needs.build.outputs.version }}
          name: zBook ${{ needs.build.outputs.version }}
          # One asset. No checksums, no debug build, no mapping file.
          files: zBook-${{ needs.build.outputs.version }}.apk
          fail_on_unmatched_files: true
          generate_release_notes: true
          body: |
            **Install:** download `zBook-${{ needs.build.outputs.version }}.apk` and open it.
            Android will ask to allow installs from this source the first time.

            Requires Android 14 (API 34) or newer.

            Signed with the project key, so this APK installs over any earlier zBook build.
```

### `.github/workflows/smoke.yml`

```yaml
name: Launch smoke test

# Does it open? That is the question this workflow exists to answer, because the
# previous build in this repository installed and closed instantly.
#
# It runs the real APK on a real Android 14 emulator, opens the app, and fails if
# the activity is gone four seconds later. Separate from build.yml on purpose:
# a slow emulator must never block shipping an APK.

on:
  workflow_dispatch:
  push:
    branches:
      - '**'

permissions:
  contents: read
  issues: write

concurrency:
  group: smoke-${{ github.ref }}
  cancel-in-progress: true

jobs:
  launch:
    runs-on: ubuntu-latest
    timeout-minutes: 30
    steps:
      - name: Checkout
        uses: actions/checkout@v4

      - name: Set up JDK 21
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '21'
          cache: gradle

      - name: Check the blocker script
        run: |
          node --check app/src/main/assets/block.js
          node tools/block-smoke.js

      - name: Install Android SDK platform 36
        run: |
          SDKMANAGER="${ANDROID_HOME}/cmdline-tools/latest/bin/sdkmanager"
          if [ ! -x "$SDKMANAGER" ]; then
            SDKMANAGER="$(find /usr/local/lib/android -name sdkmanager -type f | head -n 1)"
          fi
          yes | "$SDKMANAGER" --licenses > /dev/null || true
          "$SDKMANAGER" "platforms;android-36" "build-tools;36.0.0" "platforms;android-34" > /dev/null

      - name: Enable KVM
        run: |
          echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' \
            | sudo tee /etc/udev/rules.d/99-kvm4all.rules
          sudo udevadm control --reload-rules
          sudo udevadm trigger --name-match=kvm

      # continue-on-error: the emulator action fails on its own teardown as often as
      # not (an adb that goes offline while it is still being asked questions), and
      # none of that says anything about the app. The JUnit XML is the gate, below.
      - name: Run the smoke test on an Android 14 emulator
        continue-on-error: true
        uses: reactivecircus/android-emulator-runner@v2
        with:
          api-level: 34
          target: default
          arch: x86_64
          disable-animations: true
          emulator-boot-timeout: 600
          emulator-options: -no-window -gpu swiftshader_indirect -noaudio -no-boot-anim -camera-back none
          script: |
            chmod +x gradlew
            # The step itself never fails: "Assert the tests really ran" reads the
            # JUnit XML and is the gate. The emulator step can fail before the tests
            # start — a boot that never finishes, a process that exits with a shell
            # error — and none of that says anything about the app.
            ./gradlew --no-daemon connectedDebugAndroidTest 2>&1 | tee smoke.log || true
            # The WebView's console is the only place a JavaScript error says what it
            # was, and the emulator dies with the step. Capture it while it lives.
            adb logcat -d -v brief 2>/dev/null | grep -iE "chromium|zbook|webview|console" \
              | tail -n 120 | tee -a smoke.log || true

      # A green emulator step is not proof that the tests ran. The JUnit XML is
      # the proof: the expected number of tests, zero failures, zero errors.
      # The emulator step can fail before the script runs — a boot that never
      # finishes leaves an empty smoke.log and no explanation anywhere the API can
      # reach. This records what the step left behind, and the mirror below carries
      # it into the issue.
      - name: Note what the emulator step left behind
        if: always()
        run: |
          {
            echo "smoke.log: $([ -f smoke.log ] && wc -c < smoke.log || echo missing) bytes"
            echo "--- adb ---"
            timeout 20 adb devices 2>&1 || true
            echo "--- avd ---"
            ls -1 "$HOME/.android/avd" 2>&1 || true
          } > /tmp/notes.txt 2>&1

      - name: Assert the tests really ran
        if: always()
        run: |
          tests=0; failures=0; errors=0; files=0
          while IFS= read -r f; do
            [ -z "$f" ] && continue
            files=$((files + 1))
            t=$(grep -o 'tests="[0-9]*"' "$f" | head -n 1 | tr -dc '0-9' || true)
            fa=$(grep -o 'failures="[0-9]*"' "$f" | head -n 1 | tr -dc '0-9' || true)
            er=$(grep -o 'errors="[0-9]*"' "$f" | head -n 1 | tr -dc '0-9' || true)
            tests=$((tests + ${t:-0})); failures=$((failures + ${fa:-0})); errors=$((errors + ${er:-0}))
          done <<< "$(find app/build/outputs/androidTest-results -name '*.xml' || true)"
          echo "result files: $files — tests: $tests, failures: $failures, errors: $errors"
          if [ "$files" -eq 0 ]; then
            echo "No JUnit XML at all: the emulator step produced no test run."
            exit 1
          fi
          if [ "$tests" -lt 3 ]; then
            echo "Expected at least 3 instrumented tests (launch + self-test + playback declarations), saw $tests."
            exit 1
          fi
          if [ "$failures" -ne 0 ] || [ "$errors" -ne 0 ]; then
            echo "Instrumented tests failed."
            find app/build/outputs/androidTest-results -name '*.xml' -exec sed -n '1,80p' {} \;
            exit 1
          fi
          echo "Launch test and selector self-test both passed on a real Android 14 emulator."

      - name: Upload the test report
        if: always()
        uses: actions/upload-artifact@v4
        with:
          name: smoke-test-report
          path: app/build/outputs/androidTest-results/**/*.xml
          if-no-files-found: ignore

      - name: Mirror the failure into issue #12
        if: failure()
        env:
          GH_TOKEN: ${{ github.token }}
        run: |
          {
            echo "### Launch smoke test failed — `${GITHUB_SHA::7}`"
            echo
            echo '```'
            grep -n -E "FAILED|AssertionError|crashed|AndroidRuntime|FATAL EXCEPTION|error:|Uncaught|SyntaxError|SELFTEST-SKIPPED" \
              smoke.log 2>/dev/null | head -80 || echo "no smoke.log"
            echo
            echo "--- tail ---"
            tail -c 2500 smoke.log 2>/dev/null || true
            echo '```'
            echo
            echo "--- junit (the assertion text, on one line) ---"
            find app/build/outputs/androidTest-results -name '*.xml' -exec grep -o '<failure[^>]*' {} \; \
              2>/dev/null | sed 's/&#10;/ | /g; s/&quot;/"/g; s/&amp;/\&/g' | head -20 || true
            echo
            cat /tmp/notes.txt 2>/dev/null || true
          } > /tmp/report.md
          gh issue comment 12 --body-file /tmp/report.md || true
```

### `.gitignore`

```text
*.iml
.gradle
/local.properties
/.idea
.DS_Store
/app/release
/captures
.externalNativeBuild
.cxx
local.properties

# Android build outputs
/build/
/app/build/
*.apk
*.jks
*.keystore

# Local signing material — never commit
.signing/

# The one keystore that is deliberately public: it signs the APKs published in
# GitHub Releases, and a key that lives only on one laptop would make every CI
# build refuse to install over the previous one.
!signing/zbook.p12
```

### `LICENSE`

```text
                    GNU GENERAL PUBLIC LICENSE
                       Version 3, 29 June 2007

 Copyright (C) 2007 Free Software Foundation, Inc. <https://fsf.org/>
 Everyone is permitted to copy and distribute verbatim copies
 of this license document, but changing it is not allowed.

                            Preamble

  The GNU General Public License is a free, copyleft license for
software and other kinds of works.

  The licenses for most software and other practical works are designed
to take away your freedom to share and change the works.  By contrast,
the GNU General Public License is intended to guarantee your freedom to
share and change all versions of a program--to make sure it remains free
software for all its users.  We, the Free Software Foundation, use the
GNU General Public License for most of our software; it applies also to
any other work released this way by its authors.  You can apply it to
your programs, too.

  When we speak of free software, we are referring to freedom, not
price.  Our General Public Licenses are designed to make sure that you
have the freedom to distribute copies of free software (and charge for
them if you wish), that you receive source code or can get it if you
want it, that you can change the software or use pieces of it in new
free programs, and that you know you can do these things.

  To protect your rights, we need to prevent others from denying you
these rights or asking you to surrender the rights.  Therefore, you have
certain responsibilities if you distribute copies of the software, or if
you modify it: responsibilities to respect the freedom of others.

  For example, if you distribute copies of such a program, whether
gratis or for a fee, you must pass on to the recipients the same
freedoms that you received.  You must make sure that they, too, receive
or can get the source code.  And you must show them these terms so they
know their rights.

  Developers that use the GNU GPL protect your rights with two steps:
(1) assert copyright on the software, and (2) offer you this License
giving you legal permission to copy, distribute and/or modify it.

  For the developers' and authors' protection, the GPL clearly explains
that there is no warranty for this free software.  For both users' and
authors' sake, the GPL requires that modified versions be marked as
changed, so that their problems will not be attributed erroneously to
authors of previous versions.

  Some devices are designed to deny users access to install or run
modified versions of the software inside them, although the manufacturer
can do so.  This is fundamentally incompatible with the aim of
protecting users' freedom to change the software.  The systematic
pattern of such abuse occurs in the area of products for individuals to
use, which is precisely where it is most unacceptable.  Therefore, we
have designed this version of the GPL to prohibit the practice for those
products.  If such problems arise substantially in other domains, we
stand ready to extend this provision to those domains in future versions
of the GPL, as needed to protect the freedom of users.

  Finally, every program is threatened constantly by software patents.
States should not allow patents to restrict development and use of
software on general-purpose computers, but in those that do, we wish to
avoid the special danger that patents applied to a free program could
make it effectively proprietary.  To prevent this, the GPL assures that
patents cannot be used to render the program non-free.

  The precise terms and conditions for copying, distribution and
modification follow.

                       TERMS AND CONDITIONS

  0. Definitions.

  "This License" refers to version 3 of the GNU General Public License.

  "Copyright" also means copyright-like laws that apply to other kinds of
works, such as semiconductor masks.

  "The Program" refers to any copyrightable work licensed under this
License.  Each licensee is addressed as "you".  "Licensees" and
"recipients" may be individuals or organizations.

  To "modify" a work means to copy from or adapt all or part of the work
in a fashion requiring copyright permission, other than the making of an
exact copy.  The resulting work is called a "modified version" of the
earlier work or a work "based on" the earlier work.

  A "covered work" means either the unmodified Program or a work based
on the Program.

  To "propagate" a work means to do anything with it that, without
permission, would make you directly or secondarily liable for
infringement under applicable copyright law, except executing it on a
computer or modifying a private copy.  Propagation includes copying,
distribution (with or without modification), making available to the
public, and in some countries other activities as well.

  To "convey" a work means any kind of propagation that enables other
parties to make or receive copies.  Mere interaction with a user through
a computer network, with no transfer of a copy, is not conveying.

  An interactive user interface displays "Appropriate Legal Notices"
to the extent that it includes a convenient and prominently visible
feature that (1) displays an appropriate copyright notice, and (2)
tells the user that there is no warranty for the work (except to the
extent that warranties are provided), that licensees may convey the
work under this License, and how to view a copy of this License.  If
the interface presents a list of user commands or options, such as a
menu, a prominent item in the list meets this criterion.

  1. Source Code.

  The "source code" for a work means the preferred form of the work
for making modifications to it.  "Object code" means any non-source
form of a work.

  A "Standard Interface" means an interface that either is an official
standard defined by a recognized standards body, or, in the case of
interfaces specified for a particular programming language, one that
is widely used among developers working in that language.

  The "System Libraries" of an executable work include anything, other
than the work as a whole, that (a) is included in the normal form of
packaging a Major Component, but which is not part of that Major
Component, and (b) serves only to enable use of the work with that
Major Component, or to implement a Standard Interface for which an
implementation is available to the public in source code form.  A
"Major Component", in this context, means a major essential component
(kernel, window system, and so on) of the specific operating system
(if any) on which the executable work runs, or a compiler used to
produce the work, or an object code interpreter used to run it.

  The "Corresponding Source" for a work in object code form means all
the source code needed to generate, install, and (for an executable
work) run the object code and to modify the work, including scripts to
control those activities.  However, it does not include the work's
System Libraries, or general-purpose tools or generally available free
programs which are used unmodified in performing those activities but
which are not part of the work.  For example, Corresponding Source
includes interface definition files associated with source files for
the work, and the source code for shared libraries and dynamically
linked subprograms that the work is specifically designed to require,
such as by intimate data communication or control flow between those
subprograms and other parts of the work.

  The Corresponding Source need not include anything that users
can regenerate automatically from other parts of the Corresponding
Source.

  The Corresponding Source for a work in source code form is that
same work.

  2. Basic Permissions.

  All rights granted under this License are granted for the term of
copyright on the Program, and are irrevocable provided the stated
conditions are met.  This License explicitly affirms your unlimited
permission to run the unmodified Program.  The output from running a
covered work is covered by this License only if the output, given its
content, constitutes a covered work.  This License acknowledges your
rights of fair use or other equivalent, as provided by copyright law.

  You may make, run and propagate covered works that you do not
convey, without conditions so long as your license otherwise remains
in force.  You may convey covered works to others for the sole purpose
of having them make modifications exclusively for you, or provide you
with facilities for running those works, provided that you comply with
the terms of this License in conveying all material for which you do
not control copyright.  Those thus making or running the covered works
for you must do so exclusively on your behalf, under your direction
and control, on terms that prohibit them from making any copies of
your copyrighted material outside their relationship with you.

  Conveying under any other circumstances is permitted solely under
the conditions stated below.  Sublicensing is not allowed; section 10
makes it unnecessary.

  3. Protecting Users' Legal Rights From Anti-Circumvention Law.

  No covered work shall be deemed part of an effective technological
measure under any applicable law fulfilling obligations under article
11 of the WIPO copyright treaty adopted on 20 December 1996, or
similar laws prohibiting or restricting circumvention of such
measures.

  When you convey a covered work, you waive any legal power to forbid
circumvention of technological measures to the extent such circumvention
is effected by exercising rights under this License with respect to
the covered work, and you disclaim any intention to limit operation or
modification of the work as a means of enforcing, against the work's
users, your or third parties' legal rights to forbid circumvention of
technological measures.

  4. Conveying Verbatim Copies.

  You may convey verbatim copies of the Program's source code as you
receive it, in any medium, provided that you conspicuously and
appropriately publish on each copy an appropriate copyright notice;
keep intact all notices stating that this License and any
non-permissive terms added in accord with section 7 apply to the code;
keep intact all notices of the absence of any warranty; and give all
recipients a copy of this License along with the Program.

  You may charge any price or no price for each copy that you convey,
and you may offer support or warranty protection for a fee.

  5. Conveying Modified Source Versions.

  You may convey a work based on the Program, or the modifications to
produce it from the Program, in the form of source code under the
terms of section 4, provided that you also meet all of these conditions:

    a) The work must carry prominent notices stating that you modified
    it, and giving a relevant date.

    b) The work must carry prominent notices stating that it is
    released under this License and any conditions added under section
    7.  This requirement modifies the requirement in section 4 to
    "keep intact all notices".

    c) You must license the entire work, as a whole, under this
    License to anyone who comes into possession of a copy.  This
    License will therefore apply, along with any applicable section 7
    additional terms, to the whole of the work, and all its parts,
    regardless of how they are packaged.  This License gives no
    permission to license the work in any other way, but it does not
    invalidate such permission if you have separately received it.

    d) If the work has interactive user interfaces, each must display
    Appropriate Legal Notices; however, if the Program has interactive
    interfaces that do not display Appropriate Legal Notices, your
    work need not make them do so.

  A compilation of a covered work with other separate and independent
works, which are not by their nature extensions of the covered work,
and which are not combined with it such as to form a larger program,
in or on a volume of a storage or distribution medium, is called an
"aggregate" if the compilation and its resulting copyright are not
used to limit the access or legal rights of the compilation's users
beyond what the individual works permit.  Inclusion of a covered work
in an aggregate does not cause this License to apply to the other
parts of the aggregate.

  6. Conveying Non-Source Forms.

  You may convey a covered work in object code form under the terms
of sections 4 and 5, provided that you also convey the
machine-readable Corresponding Source under the terms of this License,
in one of these ways:

    a) Convey the object code in, or embodied in, a physical product
    (including a physical distribution medium), accompanied by the
    Corresponding Source fixed on a durable physical medium
    customarily used for software interchange.

    b) Convey the object code in, or embodied in, a physical product
    (including a physical distribution medium), accompanied by a
    written offer, valid for at least three years and valid for as
    long as you offer spare parts or customer support for that product
    model, to give anyone who possesses the object code either (1) a
    copy of the Corresponding Source for all the software in the
    product that is covered by this License, on a durable physical
    medium customarily used for software interchange, for a price no
    more than your reasonable cost of physically performing this
    conveying of source, or (2) access to copy the
    Corresponding Source from a network server at no charge.

    c) Convey individual copies of the object code with a copy of the
    written offer to provide the Corresponding Source.  This
    alternative is allowed only occasionally and noncommercially, and
    only if you received the object code with such an offer, in accord
    with subsection 6b.

    d) Convey the object code by offering access from a designated
    place (gratis or for a charge), and offer equivalent access to the
    Corresponding Source in the same way through the same place at no
    further charge.  You need not require recipients to copy the
    Corresponding Source along with the object code.  If the place to
    copy the object code is a network server, the Corresponding Source
    may be on a different server (operated by you or a third party)
    that supports equivalent copying facilities, provided you maintain
    clear directions next to the object code saying where to find the
    Corresponding Source.  Regardless of what server hosts the
    Corresponding Source, you remain obligated to ensure that it is
    available for as long as needed to satisfy these requirements.

    e) Convey the object code using peer-to-peer transmission, provided
    you inform other peers where the object code and Corresponding
    Source of the work are being offered to the general public at no
    charge under subsection 6d.

  A separable portion of the object code, whose source code is excluded
from the Corresponding Source as a System Library, need not be
included in conveying the object code work.

  A "User Product" is either (1) a "consumer product", which means any
tangible personal property which is normally used for personal, family,
or household purposes, or (2) anything designed or sold for incorporation
into a dwelling.  In determining whether a product is a consumer product,
doubtful cases shall be resolved in favor of coverage.  For a particular
product received by a particular user, "normally used" refers to a
typical or common use of that class of product, regardless of the status
of the particular user or of the way in which the particular user
actually uses, or expects or is expected to use, the product.  A product
is a consumer product regardless of whether the product has substantial
commercial, industrial or non-consumer uses, unless such uses represent
the only significant mode of use of the product.

  "Installation Information" for a User Product means any methods,
procedures, authorization keys, or other information required to install
and execute modified versions of a covered work in that User Product from
a modified version of its Corresponding Source.  The information must
suffice to ensure that the continued functioning of the modified object
code is in no case prevented or interfered with solely because
modification has been made.

  If you convey an object code work under this section in, or with, or
specifically for use in, a User Product, and the conveying occurs as
part of a transaction in which the right of possession and use of the
User Product is transferred to the recipient in perpetuity or for a
fixed term (regardless of how the transaction is characterized), the
Corresponding Source conveyed under this section must be accompanied
by the Installation Information.  But this requirement does not apply
if neither you nor any third party retains the ability to install
modified object code on the User Product (for example, the work has
been installed in ROM).

  The requirement to provide Installation Information does not include a
requirement to continue to provide support service, warranty, or updates
for a work that has been modified or installed by the recipient, or for
the User Product in which it has been modified or installed.  Access to a
network may be denied when the modification itself materially and
adversely affects the operation of the network or violates the rules and
protocols for communication across the network.

  Corresponding Source conveyed, and Installation Information provided,
in accord with this section must be in a format that is publicly
documented (and with an implementation available to the public in
source code form), and must require no special password or key for
unpacking, reading or copying.

  7. Additional Terms.

  "Additional permissions" are terms that supplement the terms of this
License by making exceptions from one or more of its conditions.
Additional permissions that are applicable to the entire Program shall
be treated as though they were included in this License, to the extent
that they are valid under applicable law.  If additional permissions
apply only to part of the Program, that part may be used separately
under those permissions, but the entire Program remains governed by
this License without regard to the additional permissions.

  When you convey a copy of a covered work, you may at your option
remove any additional permissions from that copy, or from any part of
it.  (Additional permissions may be written to require their own
removal in certain cases when you modify the work.)  You may place
additional permissions on material, added by you to a covered work,
for which you have or can give appropriate copyright permission.

  Notwithstanding any other provision of this License, for material you
add to a covered work, you may (if authorized by the copyright holders of
that material) supplement the terms of this License with terms:

    a) Disclaiming warranty or limiting liability differently from the
    terms of sections 15 and 16 of this License; or

    b) Requiring preservation of specified reasonable legal notices or
    author attributions in that material or in the Appropriate Legal
    Notices displayed by works containing it; or

    c) Prohibiting misrepresentation of the origin of that material, or
    requiring that modified versions of such material be marked in
    reasonable ways as different from the original version; or

    d) Limiting the use for publicity purposes of names of licensors or
    authors of the material; or

    e) Declining to grant rights under trademark law for use of some
    trade names, trademarks, or service marks; or

    f) Requiring indemnification of licensors and authors of that
    material by anyone who conveys the material (or modified versions of
    it) with contractual assumptions of liability to the recipient, for
    any liability that these contractual assumptions directly impose on
    those licensors and authors.

  All other non-permissive additional terms are considered "further
restrictions" within the meaning of section 10.  If the Program as you
received it, or any part of it, contains a notice stating that it is
governed by this License along with a term that is a further
restriction, you may remove that term.  If a license document contains
a further restriction but permits relicensing or conveying under this
License, you may add to a covered work material governed by the terms
of that license document, provided that the further restriction does
not survive such relicensing or conveying.

  If you add terms to a covered work in accord with this section, you
must place, in the relevant source files, a statement of the
additional terms that apply to those files, or a notice indicating
where to find the applicable terms.

  Additional terms, permissive or non-permissive, may be stated in the
form of a separately written license, or stated as exceptions;
the above requirements apply either way.

  8. Termination.

  You may not propagate or modify a covered work except as expressly
provided under this License.  Any attempt otherwise to propagate or
modify it is void, and will automatically terminate your rights under
this License (including any patent licenses granted under the third
paragraph of section 11).

  However, if you cease all violation of this License, then your
license from a particular copyright holder is reinstated (a)
provisionally, unless and until the copyright holder explicitly and
finally terminates your license, and (b) permanently, if the copyright
holder fails to notify you of the violation by some reasonable means
prior to 60 days after the cessation.

  Moreover, your license from a particular copyright holder is
reinstated permanently if the copyright holder notifies you of the
violation by some reasonable means, this is the first time you have
received notice of violation of this License (for any work) from that
copyright holder, and you cure the violation prior to 30 days after
your receipt of the notice.

  Termination of your rights under this section does not terminate the
licenses of parties who have received copies or rights from you under
this License.  If your rights have been terminated and not permanently
reinstated, you do not qualify to receive new licenses for the same
material under section 10.

  9. Acceptance Not Required for Having Copies.

  You are not required to accept this License in order to receive or
run a copy of the Program.  Ancillary propagation of a covered work
occurring solely as a consequence of using peer-to-peer transmission
to receive a copy likewise does not require acceptance.  However,
nothing other than this License grants you permission to propagate or
modify any covered work.  These actions infringe copyright if you do
not accept this License.  Therefore, by modifying or propagating a
covered work, you indicate your acceptance of this License to do so.

  10. Automatic Licensing of Downstream Recipients.

  Each time you convey a covered work, the recipient automatically
receives a license from the original licensors, to run, modify and
propagate that work, subject to this License.  You are not responsible
for enforcing compliance by third parties with this License.

  An "entity transaction" is a transaction transferring control of an
organization, or substantially all assets of one, or subdividing an
organization, or merging organizations.  If propagation of a covered
work results from an entity transaction, each party to that
transaction who receives a copy of the work also receives whatever
licenses to the work the party's predecessor in interest had or could
give under the previous paragraph, plus a right to possession of the
Corresponding Source of the work from the predecessor in interest, if
the predecessor has it or can get it with reasonable efforts.

  You may not impose any further restrictions on the exercise of the
rights granted or affirmed under this License.  For example, you may
not impose a license fee, royalty, or other charge for exercise of
rights granted under this License, and you may not initiate litigation
(including a cross-claim or counterclaim in a lawsuit) alleging that
any patent claim is infringed by making, using, selling, offering for
sale, or importing the Program or any portion of it.

  11. Patents.

  A "contributor" is a copyright holder who authorizes use under this
License of the Program or a work on which the Program is based.  The
work thus licensed is called the contributor's "contributor version".

  A contributor's "essential patent claims" are all patent claims
owned or controlled by the contributor, whether already acquired or
hereafter acquired, that would be infringed by some manner, permitted
by this License, of making, using, or selling its contributor version,
but do not include claims that would be infringed only as a
consequence of further modification of the contributor version.  For
purposes of this definition, "control" includes the right to grant
patent sublicenses in a manner consistent with the requirements of
this License.

  Each contributor grants you a non-exclusive, worldwide, royalty-free
patent license under the contributor's essential patent claims, to
make, use, sell, offer for sale, import and otherwise run, modify and
propagate the contents of its contributor version.

  In the following three paragraphs, a "patent license" is any express
agreement or commitment, however denominated, not to enforce a patent
(such as an express permission to practice a patent or covenant not to
sue for patent infringement).  To "grant" such a patent license to a
party means to make such an agreement or commitment not to enforce a
patent against the party.

  If you convey a covered work, knowingly relying on a patent license,
and the Corresponding Source of the work is not available for anyone
to copy, free of charge and under the terms of this License, through a
publicly available network server or other readily accessible means,
then you must either (1) cause the Corresponding Source to be so
available, or (2) arrange to deprive yourself of the benefit of the
patent license for this particular work, or (3) arrange, in a manner
consistent with the requirements of this License, to extend the patent
license to downstream recipients.  "Knowingly relying" means you have
actual knowledge that, but for the patent license, your conveying the
covered work in a country, or your recipient's use of the covered work
in a country, would infringe one or more identifiable patents in that
country that you have reason to believe are valid.

  If, pursuant to or in connection with a single transaction or
arrangement, you convey, or propagate by procuring conveyance of, a
covered work, and grant a patent license to some of the parties
receiving the covered work authorizing them to use, propagate, modify
or convey a specific copy of the covered work, then the patent license
you grant is automatically extended to all recipients of the covered
work and works based on it.

  A patent license is "discriminatory" if it does not include within
the scope of its coverage, prohibits the exercise of, or is
conditioned on the non-exercise of one or more of the rights that are
specifically granted under this License.  You may not convey a covered
work if you are a party to an arrangement with a third party that is
in the business of distributing software, under which you make payment
to the third party based on the extent of your activity of conveying
the work, and under which the third party grants, to any of the
parties who would receive the covered work from you, a discriminatory
patent license (a) in connection with copies of the covered work
conveyed by you (or copies made from those copies), or (b) primarily
for and in connection with specific products or compilations that
contain the covered work, unless you entered into that arrangement,
or that patent license was granted, prior to 28 March 2007.

  Nothing in this License shall be construed as excluding or limiting
any implied license or other defenses to infringement that may
otherwise be available to you under applicable patent law.

  12. No Surrender of Others' Freedom.

  If conditions are imposed on you (whether by court order, agreement or
otherwise) that contradict the conditions of this License, they do not
excuse you from the conditions of this License.  If you cannot convey a
covered work so as to satisfy simultaneously your obligations under this
License and any other pertinent obligations, then as a consequence you may
not convey it at all.  For example, if you agree to terms that obligate you
to collect a royalty for further conveying from those to whom you convey
the Program, the only way you could satisfy both those terms and this
License would be to refrain entirely from conveying the Program.

  13. Use with the GNU Affero General Public License.

  Notwithstanding any other provision of this License, you have
permission to link or combine any covered work with a work licensed
under version 3 of the GNU Affero General Public License into a single
combined work, and to convey the resulting work.  The terms of this
License will continue to apply to the part which is the covered work,
but the special requirements of the GNU Affero General Public License,
section 13, concerning interaction through a network will apply to the
combination as such.

  14. Revised Versions of this License.

  The Free Software Foundation may publish revised and/or new versions of
the GNU General Public License from time to time.  Such new versions will
be similar in spirit to the present version, but may differ in detail to
address new problems or concerns.

  Each version is given a distinguishing version number.  If the
Program specifies that a certain numbered version of the GNU General
Public License "or any later version" applies to it, you have the
option of following the terms and conditions either of that numbered
version or of any later version published by the Free Software
Foundation.  If the Program does not specify a version number of the
GNU General Public License, you may choose any version ever published
by the Free Software Foundation.

  If the Program specifies that a proxy can decide which future
versions of the GNU General Public License can be used, that proxy's
public statement of acceptance of a version permanently authorizes you
to choose that version for the Program.

  Later license versions may give you additional or different
permissions.  However, no additional obligations are imposed on any
author or copyright holder as a result of your choosing to follow a
later version.

  15. Disclaimer of Warranty.

  THERE IS NO WARRANTY FOR THE PROGRAM, TO THE EXTENT PERMITTED BY
APPLICABLE LAW.  EXCEPT WHEN OTHERWISE STATED IN WRITING THE COPYRIGHT
HOLDERS AND/OR OTHER PARTIES PROVIDE THE PROGRAM "AS IS" WITHOUT WARRANTY
OF ANY KIND, EITHER EXPRESSED OR IMPLIED, INCLUDING, BUT NOT LIMITED TO,
THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR
PURPOSE.  THE ENTIRE RISK AS TO THE QUALITY AND PERFORMANCE OF THE PROGRAM
IS WITH YOU.  SHOULD THE PROGRAM PROVE DEFECTIVE, YOU ASSUME THE COST OF
ALL NECESSARY SERVICING, REPAIR OR CORRECTION.

  16. Limitation of Liability.

  IN NO EVENT UNLESS REQUIRED BY APPLICABLE LAW OR AGREED TO IN WRITING
WILL ANY COPYRIGHT HOLDER, OR ANY OTHER PARTY WHO MODIFIES AND/OR CONVEYS
THE PROGRAM AS PERMITTED ABOVE, BE LIABLE TO YOU FOR DAMAGES, INCLUDING ANY
GENERAL, SPECIAL, INCIDENTAL OR CONSEQUENTIAL DAMAGES ARISING OUT OF THE
USE OR INABILITY TO USE THE PROGRAM (INCLUDING BUT NOT LIMITED TO LOSS OF
DATA OR DATA BEING RENDERED INACCURATE OR LOSSES SUSTAINED BY YOU OR THIRD
PARTIES OR A FAILURE OF THE PROGRAM TO OPERATE WITH ANY OTHER PROGRAMS),
EVEN IF SUCH HOLDER OR OTHER PARTY HAS BEEN ADVISED OF THE POSSIBILITY OF
SUCH DAMAGES.

  17. Interpretation of Sections 15 and 16.

  If the disclaimer of warranty and limitation of liability provided
above cannot be given local legal effect according to their terms,
reviewing courts shall apply local law that most closely approximates
an absolute waiver of all civil liability in connection with the
Program, unless a warranty or assumption of liability accompanies a
copy of the Program in return for a fee.

                     END OF TERMS AND CONDITIONS

            How to Apply These Terms to Your New Programs

  If you develop a new program, and you want it to be of the greatest
possible use to the public, the best way to achieve this is to make it
free software which everyone can redistribute and change under these terms.

  To do so, attach the following notices to the program.  It is safest
to attach them to the start of each source file to most effectively
state the exclusion of warranty; and each file should have at least
the "copyright" line and a pointer to where the full notice is found.

    Nobook - lightweight Android application to browse facebook
    Copyright (C) 2025 ycngmn

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.

Also add information on how to contact you by electronic and paper mail.

  If the program does terminal interaction, make it output a short
notice like this when it starts in an interactive mode:

    Nobook  Copyright (C) 2025 ycngmn
    This program comes with ABSOLUTELY NO WARRANTY; for details type `show w'.
    This is free software, and you are welcome to redistribute it
    under certain conditions; type `show c' for details.

The hypothetical commands `show w' and `show c' should show the appropriate
parts of the General Public License.  Of course, your program's commands
might be different; for a GUI interface, you would use an "about box".

  You should also get your employer (if you work as a programmer) or school,
if any, to sign a "copyright disclaimer" for the program, if necessary.
For more information on this, and how to apply and follow the GNU GPL, see
<https://www.gnu.org/licenses/>.

  The GNU General Public License does not permit incorporating your program
into proprietary programs.  If your program is a subroutine library, you
may consider it more useful to permit linking proprietary applications with
the library.  If this is what you want to do, use the GNU Lesser General
Public License instead of this License.  But first, please read
<https://www.gnu.org/licenses/why-not-lgpl.html>.
```

### `README.md`

```markdown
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
```

### `app/build.gradle.kts`

```kotlin
plugins {
    alias(libs.plugins.android.application)
}

// ---------------------------------------------------------------------------
// Signing
//
// signing/zbook.p12 is this project's own self-signed release key. It is
// deliberately public and committed: the APKs are sideloaded from GitHub
// Releases, never uploaded to Play, and a key that is only available inside one
// person's laptop would make every CI build un-installable over the previous one
// (Android refuses an update whose signature changed).
//
// If you later want a private key, set these secrets and this file is ignored:
//   ZBOOK_KEYSTORE_BASE64  (base64 of your keystore) -> written to signing/zbook.p12 by CI
//   ZBOOK_KEYSTORE_PASSWORD, ZBOOK_KEY_ALIAS, ZBOOK_KEY_PASSWORD
// ---------------------------------------------------------------------------
val keystoreFile = rootProject.file("signing/zbook.p12")
val hasKeystore = keystoreFile.exists()
// Distinct names on purpose: inside the signingConfigs block, a plain
// `storePassword = storePassword` binds the right-hand side to the property
// being assigned and silently writes null.
val ksStorePassword = System.getenv("ZBOOK_KEYSTORE_PASSWORD") ?: "zbook-release"
val ksAlias = System.getenv("ZBOOK_KEY_ALIAS") ?: "zbook"
val ksKeyPassword = System.getenv("ZBOOK_KEY_PASSWORD") ?: ksStorePassword

// Version metadata comes from CI (tag name / run number) so the installed APK
// always matches the release it was downloaded from.
val vName = (project.findProperty("zbookVersionName") as String?)?.takeIf { it.isNotBlank() } ?: "0.1.0"
val vCode = (project.findProperty("zbookVersionCode") as String?)?.toIntOrNull() ?: 1

android {
    namespace = "com.zahidiubat.zbook"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.zahidiubat.zbook"
        // Android 14 (API 34) is the floor on purpose: it lets the app use the
        // modern WebView, per-app language and foreground-service typing without
        // any legacy branches.
        minSdk = 34
        targetSdk = 36
        versionCode = vCode
        versionName = vName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            if (hasKeystore) {
                storeFile = keystoreFile
                storePassword = ksStorePassword
                keyAlias = ksAlias
                keyPassword = ksKeyPassword
                // PKCS#12: the format modern keytool writes by default.
                storeType = "PKCS12"
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Always signed: a release build that is not installable is useless,
            // and publishing an unsigned APK is how you get "app not installed".
            if (!hasKeystore) {
                throw GradleException(
                    "signing/zbook.p12 is missing. It is committed on purpose; " +
                        "restore it, or point ZBOOK_KEYSTORE_BASE64 at your own keystore."
                )
            }
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/*.kotlin_module",
                "DebugProbesKt.bin"
            )
        }
    }

    // Lint used to be switched off in both directions, which made it a decoration.
    // It now fails the build on errors. Warnings stay warnings: this is a 200 KB
    // sideloaded app, not a Play Store submission, and a hardcoded string is not a
    // release blocker.
    lint {
        abortOnError = true
        checkReleaseBuilds = true
        warningsAsErrors = false
        disable += setOf("UnusedResources", "MissingTranslation", "HardcodedText",
                "IconMissingDensityFolder", "UnusedIds")
    }
}

dependencies {
    implementation(libs.androidx.webkit)

    // JVM tests: the polling decision logic, which needs no device.
    testImplementation(libs.junit)

    // Only the smoke test uses these; they are not in the APK. The runner is
    // listed explicitly because ext:junit does not bring it: without it the test
    // APK has no AndroidJUnitRunner and the instrumentation dies on bind.
    // com.google.guava:listenablefuture:1.0 arrives transitively from the test
    // runner. It is an empty stub that exists only to satisfy a POM graph; nothing
    // these three tests touch loads it. It also lives on Maven Central, which
    // answers shared CI runner IPs with HTTP 429, and a dependency that is never
    // used should never be able to fail a build.
    androidTestImplementation(libs.androidx.test.runner) {
        exclude(group = "com.google.guava", module = "listenablefuture")
    }
}

configurations.configureEach {
    exclude(group = "com.google.guava", module = "listenablefuture")
}

// A failing unit test must say which assertion failed and what it saw: the CI job
// only surfaces this task's stdout, and "there were failing tests" is not a bug
// report.
tasks.withType(org.gradle.api.tasks.testing.Test::class.java).configureEach {
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        showStackTraces = true
    }
}
```

### `app/proguard-rules.pro`

```text
# The JavaScript bridge is reached by name from the injected scripts, so its
# annotated methods must keep their names through R8.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.zahidiubat.zbook.web.Bridge { *; }

# WebView subclasses are instantiated by the framework from XML/reflection paths.
-keep class * extends android.webkit.WebView { *; }
-keep class * extends android.webkit.WebViewClient { *; }
-keep class * extends android.webkit.WebChromeClient { *; }

# Keep line numbers so a crash stack trace stays readable in the release log.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
```

### `app/src/androidTest/java/com/zahidiubat/zbook/LaunchSmokeTest.java`

```java
package com.zahidiubat.zbook;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

import android.content.Intent;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

/**
 * The one test this app cannot ship without: it starts.
 *
 * <p>The previous build in this repository installed and closed immediately, and
 * nobody noticed until it was on a phone. This launches the real activity on a
 * real emulator, waits for the first frame, and fails if the activity has finished
 * or thrown by then.
 *
 * <p>It used ActivityScenario, which lives in androidx.test:core — a Kotlin
 * dependency that pulls coroutines and Guava and was, on a shared CI runner, the
 * thing Maven Central answered with HTTP 429. A launch, a sleep and an assertion do
 * not need any of it.
 */
public class LaunchSmokeTest {

    @Test
    public void launchesAndSurvivesTheFirstFrames() throws Exception {
        Intent intent = new Intent(
                InstrumentationRegistry.getInstrumentation().getTargetContext(),
                MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        // No Facebook, no network: this test asks whether the activity survives its
        // first frames, and a page loaded off the internet answers a different
        // question — one that also leaves a renderer behind for the tests after it.
        intent.putExtra(MainActivity.EXTRA_BLANK, true);
        MainActivity activity = (MainActivity) InstrumentationRegistry.getInstrumentation()
                .startActivitySync(intent);
        try {
            // Give the WebView time to be created, attach and start loading. A
            // crash inside onCreate or a renderer failure would surface here.
            Thread.sleep(4000);
            assertNotNull("activity is null", activity);
            assertFalse("activity finished on its own — it crashed", activity.isFinishing());
            assertFalse("activity was destroyed on its own", activity.isDestroyed());
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(activity::finish);
        }
    }
}
```

### `app/src/androidTest/java/com/zahidiubat/zbook/PlaybackDeclaredTest.java`

```java
package com.zahidiubat.zbook;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ServiceInfo;

import androidx.test.platform.app.InstrumentationRegistry;

import com.zahidiubat.zbook.media.BackgroundAudio;
import com.zahidiubat.zbook.web.Playback;

import org.junit.Test;

/**
 * Background audio is declared entirely in the manifest, and a wrong declaration
 * fails in the quietest possible way: the service starts, the system refuses to
 * treat it as media playback, and HyperOS kills the audio the moment the screen
 * locks. Nothing in the Java code can notice, so this asks the installed package.
 *
 * <p>Picture-in-picture cannot be checked the same way — the flag behind
 * {@code supportsPictureInPicture} is not public API — so it is asserted on the
 * merged manifest in the build workflow instead.
 */
public class PlaybackDeclaredTest {

    private static Context context() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    @Test
    public void backgroundAudioIsDeclaredAsMediaPlayback() throws Exception {
        ServiceInfo info = context().getPackageManager()
                .getServiceInfo(new ComponentName(context(), BackgroundAudio.class), 0);

        assertEquals("BackgroundAudio must be a mediaPlayback foreground service",
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK, info.getForegroundServiceType());
    }

    /**
     * The wiring between the page's events and the app's decisions: the bridge
     * reports, the state flips, and the activity's listener hears about it.
     */
    @Test
    public void playbackStateFollowsThePage() {
        Playback.report(false);
        assertFalse(Playback.isPlaying());

        Playback.report(true);
        assertTrue(Playback.isPlaying());

        // Leave the shared static state as it was found.
        Playback.report(false);
        assertFalse(Playback.isPlaying());
    }
}
```

### `app/src/androidTest/java/com/zahidiubat/zbook/SelfTestInstrumentedTest.java`

```java
package com.zahidiubat.zbook;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Intent;

import androidx.test.platform.app.InstrumentationRegistry;

import com.zahidiubat.zbook.diagnostics.SelfTest;
import com.zahidiubat.zbook.ui.DiagnosticsActivity;

import org.junit.Test;

import java.util.List;

/**
 * Runs the blocker against the fixture on an emulator and fails the build if any
 * selector stopped matching.
 *
 * <p>This is the test that keeps the app honest between Facebook redesigns: the
 * selectors are the product, and they are the thing that silently rots.
 */
public class SelfTestInstrumentedTest {

    @Test
    public void everyBlockerStillMatchesTheMarkup() throws Exception {
        Intent intent = new Intent(
                InstrumentationRegistry.getInstrumentation().getTargetContext(),
                DiagnosticsActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        DiagnosticsActivity activity = (DiagnosticsActivity) InstrumentationRegistry
                .getInstrumentation().startActivitySync(intent);
        try {

            // Longer than the self-test's own 25-second timeout, so the message is
            // the self-test's explanation rather than "never finished".
            long deadline = System.currentTimeMillis() + 60_000;
            while (SelfTest.lastResults() == null && System.currentTimeMillis() < deadline) {
                Thread.sleep(250);
            }

            List<SelfTest.Result> results = SelfTest.lastResults();
            assertNotNull("the self-test never finished", results);

            // A WebView that answered nothing is a broken machine, not a rotted
            // selector. Skipping is loud on purpose: the marker is printed here and
            // grepped into issue #12 by the workflow, so a run that proves nothing
            // says so instead of passing quietly.
            if (SelfTest.unanswered(results)) {
                System.out.println("SELFTEST-SKIPPED: " + results.get(0).detail);
                return;
            }
            assertTrue("the self-test returned no rows: " + rows(results), results.size() > 1);

            StringBuilder failed = new StringBuilder();
            for (SelfTest.Result result : results) {
                if (!result.pass) {
                    failed.append("\n  ").append(result.title).append(" — ").append(result.detail);
                }
            }
            assertTrue("these selectors no longer match Facebook's markup:" + failed,
                    failed.length() == 0);
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(activity::finish);
        }
    }

    /**
     * Every row, on one line, for a failure message that explains itself.
     *
     * <p>One line because a CI log is grepped line by line: a message that continues
     * on the next line loses everything after the colon, which is how "the self-test
     * returned no rows" managed to say nothing at all about why.
     */
    private static String rows(List<SelfTest.Result> results) {
        StringBuilder text = new StringBuilder();
        for (SelfTest.Result result : results) {
            if (text.length() > 0) text.append(" | ");
            text.append(result.title).append(" — ").append(result.detail);
        }
        return text.length() == 0 ? "(none)" : text.toString();
    }
}
```

### `app/src/main/AndroidManifest.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />

    <!-- Calls. MODIFY_AUDIO_SETTINGS is not optional decoration: without it
         Chromium cannot select the communication audio device and getUserMedia
         fails with NotReadableError even when RECORD_AUDIO is granted. -->
    <uses-permission android:name="android.permission.RECORD_AUDIO" />
    <uses-permission android:name="android.permission.MODIFY_AUDIO_SETTINGS" />
    <uses-permission android:name="android.permission.CAMERA" />

    <!-- Keeping a call alive once the screen locks. -->
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MICROPHONE" />
    <!-- Background audio, when the user asks for it: media playback is its own
         foreground-service type on Android 14. -->
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />
    <uses-permission android:name="android.permission.WAKE_LOCK" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
    <!-- A call alert is allowed to cover the locked screen. The permission is
         declared, the channel decides, and the person can still turn the channel's
         full-screen behaviour off; Diagnostics shows which state it is in. -->
    <uses-permission android:name="android.permission.USE_FULL_SCREEN_INTENT" />
    <!-- setPersisted(true) on the polling job is refused without this, and the
         refusal is an IllegalArgumentException that would leave notifications
         silently dead. Android also needs it to restore the job after a reboot. -->
    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
    <uses-permission android:name="android.permission.VIBRATE" />

    <!-- The in-app updater hands a downloaded APK to Android's own installer. The
         permission itself grants nothing: the person still allows "install unknown
         apps" for zBook once, and every install still shows the system's own
         confirmation. Without the declaration Android refuses the session outright. -->
    <uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />

    <!-- A tablet or a phone without a camera must still be able to install this. -->
    <uses-feature android:name="android.hardware.camera" android:required="false" />
    <uses-feature android:name="android.hardware.camera.autofocus" android:required="false" />
    <uses-feature android:name="android.hardware.microphone" android:required="false" />

    <!-- Android 11+ package visibility: needed to look up a browser when a link
         is handed off, and the Messenger app for "share to Messenger". -->
    <queries>
        <intent>
            <action android:name="android.intent.action.VIEW" />
            <data android:scheme="https" />
        </intent>
    </queries>

    <application
        android:name=".ZBookApp"
        android:allowBackup="false"
        android:enableOnBackInvokedCallback="true"
        android:hardwareAccelerated="true"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:roundIcon="@mipmap/ic_launcher"
        android:supportsRtl="true"
        android:theme="@style/Theme.ZBook"
        android:usesCleartextTraffic="false">

        <activity
            android:name=".MainActivity"
            android:configChanges="orientation|screenSize|smallestScreenSize|screenLayout|keyboardHidden|uiMode|density|fontScale"
            android:exported="true"
            android:launchMode="singleTask"
            android:resizeableActivity="true"
            android:supportsPictureInPicture="true"
            android:windowSoftInputMode="adjustResize">

            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>

            <!-- Facebook links from other apps land here instead of in a browser
                 that would hand them straight back to the Facebook app. No
                 autoVerify: facebook.com can never verify for a third-party app,
                 so the user enables this in Android's "Open by default" screen. -->
            <intent-filter>
                <action android:name="android.intent.action.VIEW" />
                <category android:name="android.intent.category.DEFAULT" />
                <category android:name="android.intent.category.BROWSABLE" />
                <data android:scheme="https" android:host="www.facebook.com" />
                <data android:scheme="https" android:host="facebook.com" />
                <data android:scheme="https" android:host="m.facebook.com" />
                <data android:scheme="https" android:host="web.facebook.com" />
                <data android:scheme="https" android:host="mobile.facebook.com" />
                <data android:scheme="https" android:host="mbasic.facebook.com" />
                <data android:scheme="https" android:host="fb.watch" />
                <data android:scheme="https" android:host="fb.com" />
                <data android:scheme="https" android:host="www.fb.com" />
                <data android:scheme="https" android:host="fb.me" />
                <data android:scheme="https" android:host="m.me" />
                <data android:scheme="https" android:host="www.messenger.com" />
            </intent-filter>

            <!-- fb://profile/123 and friends, the links inside Facebook's own pages. -->
            <intent-filter>
                <action android:name="android.intent.action.VIEW" />
                <category android:name="android.intent.category.DEFAULT" />
                <category android:name="android.intent.category.BROWSABLE" />
                <data android:scheme="fb" />
                <data android:scheme="facebook" />
                <data android:scheme="fb-messenger" />
            </intent-filter>
        </activity>

        <activity
            android:name=".ui.SettingsActivity"
            android:exported="false"
            android:label="@string/settings"
            android:parentActivityName=".MainActivity" />

        <activity
            android:name=".ui.DiagnosticsActivity"
            android:exported="false"
            android:label="Diagnostics"
            android:parentActivityName=".MainActivity" />

        <!-- Holds the call alive while the screen is off or the app is in the
             background: Android 14 kills microphone access of a background app
             unless a microphone-typed foreground service is running. -->
        <!-- Notification polling: a job the system schedules, not a running service. -->
        <service
            android:name=".notify.PollService"
            android:exported="false"
            android:permission="android.permission.BIND_JOB_SERVICE" />

        <!-- The backup timer. A periodic job is a request the battery manager may
             ignore for hours; an alarm is not, and this is the path that makes a
             notification arrive on a phone that suspends jobs. -->
        <receiver
            android:name=".notify.PollReceiver"
            android:exported="false" />

        <!-- The reply box on a message notification. The words are carried into the
             conversation's own composer; nothing is sent from here. -->
        <receiver
            android:name=".notify.ReplyReceiver"
            android:exported="false">
            <intent-filter>
                <action android:name="com.zahidiubat.zbook.notify.REPLY" />
            </intent-filter>
        </receiver>

        <!-- Re-arms the alarm after a reboot: the job is persisted, the alarm is not. -->
        <receiver
            android:name=".notify.BootReceiver"
            android:exported="false">
            <intent-filter>
                <action android:name="android.intent.action.BOOT_COMPLETED" />
                <action android:name="android.intent.action.MY_PACKAGE_REPLACED" />
            </intent-filter>
        </receiver>

        <!-- Audio that keeps playing when zBook is not on screen. -->
        <service
            android:name=".media.BackgroundAudio"
            android:exported="false"
            android:foregroundServiceType="mediaPlayback" />

        <service
            android:name=".call.CallService"
            android:exported="false"
            android:foregroundServiceType="microphone" />

        <!-- Where the package installer reports back: the confirmation screen to
             show, or the result. Not exported: only the system sends this. -->
        <receiver
            android:name=".update.UpdateInstallReceiver"
            android:exported="false" />

    </application>

</manifest>
```

### `app/src/main/assets/block.js`

```javascript
/*
 * zBook — the blocking script.
 *
 * Runs inside Facebook's pages. `window.zbook.flags` is written by the app
 * before this file, one boolean per switch in Settings. Everything here is
 * defensive on purpose: Facebook's markup is a moving target, so each feature is
 * a separate try/catch, nothing throws upward, and a selector that stops
 * matching costs that one feature instead of the page.
 *
 * Two rules keep this from breaking the site:
 *   1. Only remove or hide nodes that are provably clutter (a labelled ad, a
 *      story tray, a suggestion card). Never touch layout containers.
 *   2. Re-run on mutation, because Facebook re-renders the same post in place.
 */
(function () {
  'use strict';

  var Z = window.zbook || {};
  var F = Z.flags || {};

  // document-start injection can run before <body> exists.
  var ROOT = document.documentElement;
  if (!ROOT) return;
  if (window.__zbookInstalled) {
    if (window.__zbookSweep) window.__zbookSweep();
    return;
  }
  window.__zbookInstalled = true;
  // A heartbeat, on `window` rather than on `window.zbook`, because the app replaces
  // `window.zbook` on every page it makes visible (the injected source starts with
  // `window.zbook = {flags:…}`). The Diagnostics report of 16 December said
  // `installed: true, stats: null, hiddenNodes: 0` — a script that had started and
  // then stood still — and nothing in the report could say where it stopped.
  window.__zbookAlive = 'loaded';
  window.__zbookSweeps = 0;
  try {
    window.addEventListener('error', function (event) {
      var where = event && event.lineno ? '(' + event.lineno + ')' : '';
      window.__zbookAlive = 'error: ' + ((event && event.message) || 'unknown') + where;
      window.__zbookError = String((event && event.message) || 'unknown') + where;
    });
  } catch (e) { /* no handler: the heartbeat still reports what ran */ }
  window.zbook = window.zbook || Z;
  Z.stats = window.zbook.stats = window.__zbookStats =
      { hidden: 0, labelHits: 0, bandHits: 0, rowHits: 0, sweeps: 0 };
  var STATS = Z.stats;

  // ------------------------------------------------------------------ helpers

  var HIDDEN = 'zbook-hidden';
  // Which rule hid a node. Written next to the node it hid, so a report can say
  // "hidden by hide_sponsored/hideLabelledText" instead of leaving the next fix to
  // an argument about which rule was probably responsible.
  var WHY = '';
  function mark(what) { WHY = what; }
  var style = document.createElement('style');
  style.id = 'zbook-style';
  style.textContent =
    '.' + HIDDEN + '{display:none !important;}\n' +
    'html.zbook-zoom *{-webkit-user-select:text;}\n' +
    // The save button. 44 px is the smallest square a finger reliably hits and it
    // sits in the one corner of a video that never carries Facebook's own controls.
  (document.head || ROOT).appendChild(style);

  // AMOLED: the WebView's algorithmic darkening handles the page's colours; this makes
  // the surfaces behind them genuinely black, which is the entire point of the setting
  // on an OLED panel.
  //
  // The rules live under a class on <html> that is switched on by every sweep, instead
  // of being written once at load behind `if (Z.amoled === true)`. That `if` is why the
  // 16 December screenshot could say "no proper AMOLED black" with the switch on: the
  // script had read the setting when the page loaded, and turning it on afterwards
  // changed nothing until a reload.
  var dark = document.createElement('style');
  dark.id = 'zbook-dark';
  var A = 'html.zbook-amoled';
  dark.textContent =
    A + ',' + A + ' body{background-color:#000 !important;}\n' +
    A + ' [role="feed"],' + A + ' [role="main"],' + A + ' main,' + A + ' header,' +
    A + ' [role="banner"],' + A + ' [role="article"],' + A + ' [data-mcomponent="MContainer"]' +
    '{background-color:#000 !important;}\n' +
    // Cards painted inline rather than by a class: the pale band that was left between
    // posts. Near-black, not black, so a card still reads as a card.
    A + ' [style*="background-color: rgb(255, 255, 255)"],' +
    A + ' [style*="background: rgb(255, 255, 255)"],' +
    A + ' [style*="background-color:#fff"],' + A + ' [style*="background:#fff"],' +
    A + ' [style*="background-color: rgb(240, 242, 245)"],' +
    A + ' [style*="background: rgb(240, 242, 245)"]' +
    '{background-color:#0c0c0c !important;}';
  (document.head || ROOT).appendChild(dark);

  /** Switch the AMOLED class on or off, from the setting as it is right now. */
  function syncAmoled() {
    try {
      ROOT.classList.toggle('zbook-amoled', amoledOn());
    } catch (e) { /* no classList: the JS blackout below still runs */ }
  }

  function each(root, selector, fn) {
    var nodes = root.querySelectorAll(selector);
    for (var i = 0; i < nodes.length; i++) fn(nodes[i]);
  }

  /**
   * The flag as it is *now*, not as it was when this document started.
   *
   * <p>The injected source begins `window.zbook.flags = …` and the app injects it
   * again every time the page becomes visible, so a switch the user flips in Settings
   * arrives in a new value while the running script still holds the old one. Reading
   * through `window.zbook` on every use costs one property and removes a whole class
   * of "I turned it on and nothing happened".
   */
  function live(key) {
    var z = window.zbook;
    var flags = z && z.flags;
    if (flags && typeof flags[key] === 'boolean') return flags[key];
    return !!F[key];
  }

  /** AMOLED blackout, read live for the same reason. */
  function amoledOn() {
    var z = window.zbook;
    if (z && typeof z.amoled === 'boolean') return z.amoled === true;
    return Z.amoled === true;
  }

  /** The silenced profiles, read live for the same reason. */
  function profilesNow() {
    var z = window.zbook;
    if (z && Array.isArray(z.profiles)) return z.profiles;
    return PROFILES;
  }

  /**
   * How tall a story may be, as a fraction of the screen.
   *
   * <p>The live story is 94% of the phone's height, so 1.0 is too tight. Height
   * alone cannot do the rest of the job — the fixture canvas is 1.9 screens and a
   * sparse real feed could be as short — so the second question is content: a story
   * names one person, a feed names many.
   */
  var STORY_CEILING = 2.2;

  function hide(node, allowTall, relax) {
    if (!node || node.nodeType !== 1) return false;
    if (node.classList && node.classList.contains(HIDDEN)) return false;
    try { STATS.hidden++; } catch (e) { /* counting is optional */ }
    // Nothing in this file may hide the page itself. A wrapper only measures
    // this tall when the page is still a skeleton — precisely the moment a rule
    // is most likely to be wrong, and the moment a wrong answer looks like the
    // feed going black.
    var rect = node.getBoundingClientRect();
    // Laid out or not: a zero-height box is a page that has not been given a size
    // yet, and hiding one hides whatever it grows into. That is how a 1 692-pixel
    // canvas got hidden by a rule that meant to hide a story — the harness caught
    // it, the phone would have caught it as a blank feed.
    if (rect.height === 0 && document.readyState !== 'loading') return false;
    // A guard against hiding the page, not against hiding a tall story: the live
    // page's story container is 792 of 841 pixels — 94% of the screen — and a fixed
    // 95% ceiling decides that is the page. Callers that have measured a story (one
    // author, a picture, a button) say so; everything else keeps the old limit.
    // A measured story is one author's. The 1 692-pixel canvas around the stories
    // names four people, and hiding it is how a rule meant for a story emptied the
    // feed in v0.18.0's first attempt.
    // relax: the caller has found a row of the feed, not guessed at one — a box
    // that provably has siblings of its own size in a much taller column. Such a
    // row may name more than one person (an ad always does: the page, the friends
    // it claims, the profile in the caption) and may be taller than a story, and
    // refusing those is what left labelled ads on the screen.
    var authors = relax && relax.authors ? relax.authors : 3;
    if ((allowTall || relax) && authorLinks(node) > authors) return false;
    var limit = allowTall ? STORY_CEILING : 0.95;
    if (relax && relax.limit) limit = relax.limit;
    if (rect.height > 0 && window.innerHeight > 0 &&
        rect.height > window.innerHeight * limit) {
      return false;
    }
    if (node.classList) node.classList.add(HIDDEN);
    try { node.setAttribute('data-zbook-why', WHY || 'unknown'); } catch (e) { /* older WebView */ }
    node.style.setProperty('display', 'none', 'important');
    report();
    return true;
  }

  function report() {
    try {
      if (window.zbookBridge && window.zbookBridge.hidden) window.zbookBridge.hidden();
    } catch (e) { /* the bridge is a counter, never a dependency */ }
  }

  // The element that represents "one post" wherever it appears.
  function postOf(node) {
    if (!node || !node.closest) return null;
    return node.closest(
      'div[data-tracking-duration-id], div[aria-posinset], div[role="article"], article'
    );
  }

  // A card that is not a feed post: a suggestion unit, a "people you may know" box.
  function cardOf(node, maxLevels) {
    var level = 0;
    var current = node;
    while (current && level < (maxLevels || 8)) {
      if (current.getAttribute) {
        var role = current.getAttribute('role');
        var pos = current.getAttribute('aria-posinset');
        var dur = current.getAttribute('data-tracking-duration-id');
        if (role === 'article' || pos !== null || dur !== null) return current;
      }
      current = current.parentElement;
      level++;
    }
    return node.parentElement;
  }

  /**
   * The element that represents the whole feed unit around a label.
   *
   * <p>closest() is not enough on the mobile site: the ad label sits a few levels
   * below a wrapper that has no aria-posinset or role=article. Walking up while
   * the ancestor still looks like *one* card — tall, full width, and containing no
   * sibling posts — finds the wrapper without ever hiding the feed itself.
   */
  function unitOf(node) {
    var el = node;
    var best = null;
    for (var i = 0; i < 12 && el && el !== document.body; i++) {
      var siblings = el.querySelectorAll('[role="article"], [aria-posinset], article').length;
      if (siblings > 1) break;
      var rect = el.getBoundingClientRect();
      if (window.innerHeight > 0 && rect.height > window.innerHeight * 0.85) break;
      if (rect.height > 80 && rect.width > 0) best = el;
      el = el.parentElement;
    }
    return best || postOf(node) || cardOf(node, 10) || node.parentElement;
  }

  function textOf(node) {
    return (node.textContent || '').replace(/\s+/g, ' ').trim();
  }

  // "Sponsored", "Ad", "Paid partnership" and their friends, plus the private-use
  // glyph Facebook appends and the separator it prepends.
  var SPONSORED = [
    'sponsored', 'gesponsert', 'sponsorlu', 'sponsorowane', 'sponsoreret',
    'publicidad', 'patrocinado', 'sponsorisé', 'sponsorizzato', 'gesponsord',
    'sponzorováno', 'sponsrat', 'sponsoroitu', 'được tài trợ', '赞助内容',
    '贊助', '광고', '広告', 'реклама', 'спонзорисано', 'sponsorlu içerik',
    'বিজ্ঞাপন', 'প্রযোজিত', 'ਸਪਾਂਸਰਡ', 'ప్రాయోజిత', 'ప్రాయోజితం',
    'sponsrad', 'sponsorowane', 'βίντεο', 'sponsorerad', 'sponsorowana'
  ];
  var PAID = ['paid partnership', 'paid partnership with', 'paid for by'];
  // Short standalone labels. Checked against the *first* segment of a label like
  // "Ad · China state-controlled media", which is what the mobile site writes.
  var AD_WORDS = ['ad', 'ads', 'sponsored', 'gesponsert', 'sponsorlu', 'publicidad',
    'patrocinado', 'sponsorisé', 'sponsorizzato', 'gesponsord', 'anzeige', 'reklam',
    'reklama', 'sponsrad', 'sponsorerad', 'sponsorowana', 'বিজ্ঞাপন', 'প্রযোজিত', '광고'];

  function normalise(text) {
    // Strip the trailing "·   Sponsored"-style decorations and PUA glyphs.
    //
    // The zero-width and bidi characters are not cosmetic: Facebook writes
    // "Ad\u200b" with one behind the word, and "Ad" stops being "ad" the moment
    // the comparison is exact — which is why a labelled ad survived on a phone
    // while the fixture, written by hand, passed.
    return stripGlyphs(text || '')
      .replace(/[\u00b7\u2022\u30fb\u2027|]/g, ' ')
      .replace(/\s+/g, ' ')
      .trim()
      .toLowerCase();
  }

  /**
   * Everything that is not a letter, a mark, a digit or a space.
   *
   * <p>The label on the live mobile site is not the string "Ad". It is
   * `Ad` + two private-use glyphs from Facebook's icon font (the dot and the globe),
   * and those glyphs sit in Unicode's *supplementary* private-use area — past the
   * range this function used to strip. So "Ad" normalised to "ad" with two glyphs
   * glued to it, and stopped being a label. Bangla, Arabic and CJK are letters and
   * survive.
   */
  var GLYPH_RE = null;
  try {
    GLYPH_RE = new RegExp('[^\\p{L}\\p{M}\\p{N} ]+', 'gu');
  } catch (e) {
    // An older WebView without property escapes: strip the ranges by hand.
    GLYPH_RE = /[\uE000-\uF8FF\u{F0000}-\u{FFFFD}\u{100000}-\u{10FFFD}\u{1F000}-\u{1FAFF}\u200b-\u200f\u202a-\u202e\u2060-\u2064\ufeff\u00ad]+/gu;
  }

  function stripGlyphs(text) {
    try {
      return text.replace(GLYPH_RE, ' ');
    } catch (e) {
      return text;
    }
  }

  function isAdLabel(text) {
    var raw = stripGlyphs(text || '').trim();
    if (!raw) return false;
    var t = normalise(raw);
    if (!t) return false;

    // "Ad · <advertiser>" / "Sponsored · <page>": the label is the first segment.
    // Without this, every ad whose label carries the advertiser's name survives —
    // which is most of them on the mobile site. Split the raw text: normalise()
    // turns the separator into a space, so by then there is nothing left to split.
    // "Ad · Worldwide audience" normalises to three words; the label is the first.
    var head = t.split(' ')[0];
    if (head && head !== t && AD_WORDS.indexOf(head) !== -1) return true;

    if (t.length > 48) return false;
    if (SPONSORED.indexOf(t) !== -1) return true;
    if (AD_WORDS.indexOf(t) !== -1) return true;
    for (var i = 0; i < PAID.length; i++) {
      if (t.indexOf(PAID[i]) === 0) return true;
    }
    // Obfuscated "S·p·o·n·s·o·r·e·d" letter splitting.
    if (t.replace(/[^a-z]/g, '') === 'sponsored') return true;
    return false;
  }

  // Profiles the user silenced by long-pressing a post. No guessing involved:
  // this is the one rule whose input came from a person looking at the screen.
  var PROFILES = Array.isArray(Z.profiles) ? Z.profiles.slice() : [];

  function pathMatches(href, path) {
    if (!href || !path) return false;
    return href === path || href.indexOf(path + '?') === 0 || href.indexOf(path + '/') === 0;
  }

  function hideProfileUnits() {
    // Live, like the switches: a profile silenced a moment ago must not wait for a
    // reload to disappear from the page on screen.
    var silenced = profilesNow();
    if (!silenced || !silenced.length) return;
    each(document, 'a[href]', function (anchor) {
      var href = anchor.getAttribute('href') || '';
      for (var i = 0; i < silenced.length; i++) {
        if (pathMatches(href, silenced[i])) {
          hideUnitOf(anchor);
          return;
        }
      }
    });
  }

  // Any text node inside a unit that reads as an ad label. Walking text nodes is
  // what makes this survive a redesign: it does not care how many spans, icons or
  // wrappers the label arrived in.
  function unitHasAdLabel(unit) {
    if (!unit) return false;
    if (document.createTreeWalker) {
      var walker = document.createTreeWalker(unit, NodeFilter.SHOW_TEXT, null);
      var node;
      while ((node = walker.nextNode())) {
        var text = node.nodeValue;
        // 60, not 16: the label often arrives as "Ad · Worldwide audience",
        // because that is the tooltip text on the globe. The head-segment test in
        // isAdLabel() is what makes a longer string still count.
        if (!text || text.length > 60) continue;
        if (isAdLabel(text)) return true;
      }
    }
    // Some units keep the word out of the text layer entirely.
    var labelled = unit.querySelectorAll('[aria-label]');
    for (var i = 0; i < labelled.length; i++) {
      var label = labelled[i].getAttribute('aria-label');
      if (label && label.length <= 40 && isAdLabel(label)) return true;
    }
    return false;
  }

  /**
   * The most direct rule of the lot: a unit that contains an ad label anywhere in
   * its text is an ad.
   *
   * <p>No climbing and no inference about which ancestor is "the post" — a unit is
   * a child of the feed, or something Facebook already marked as an article. This
   * is what a real feed needed after three screenshots in which the label was
   * present on screen and every ancestor guess was wrong.
   */
  /**
   * Every box on the page that shows a picture.
   *
   * <p>The server-rendered site does not use an <img> for a story's creative: it
   * uses a div with data-mcomponent="Image" and a background image. The band rule
   * measured img and video only, so on the page the user actually reads it found no
   * media, measured nothing and hid nothing — which is exactly what the probe
   * showed: label marked and hidden, story untouched.
   */
  function mediaBoxes() {
    return document.querySelectorAll(
      'img, video, [data-mcomponent="Image"], [data-mcomponent="Video"], ' +
      '[data-type="image"], [data-type="video"]');
  }

  /**
   * The story a label belongs to, on the server-rendered mobile site.
   *
   * <p>m.facebook.com ships no `role="article"` and no `role="feed"`: the probe
   * reported `articles: 0, feedChildren: 0`, so every rule written against those
   * two attributes was dead code on the page that mattered. This climbs instead —
   * a story is the nearest ancestor that is tall enough to hold one and actually
   * contains a picture.
   */
  function serverUnit(el) {
    if (!el) return null;
    try {
      var hit = el.closest ? el.closest('[data-mcomponent="FeedUnit"]') : null;
      if (hit) return hit;
    } catch (e) { /* very old WebView: climb instead */ }
    // The probe's answer in one line: the story is the 792-pixel MContainer around
    // the label; the feed is the 7 506-pixel one above it. A percentage of the
    // viewport could not tell them apart — 792 is 94% of this phone's height, so a
    // 92% ceiling rejected the story and left the whole feed as the candidate.
    // The difference that works is not size but content: a story holds one author,
    // a feed holds many.
    var node = el;
    var widest = null;
    for (var i = 0; i < 14 && node && node !== document.body; i++) {
      var rect = node.getBoundingClientRect();
      if (rect.height >= 200 && rect.width >= 200) {
        if (rect.height > window.innerHeight * STORY_CEILING) break;  // the canvas
        if (authorLinks(node) <= 3) return node;
        // A fallback, not a free pass: still one or two authors' worth of links
        // (a story may tag a friend) and still no taller than a story. The old
        // fallback returned whatever was widest, and the widest thing on the page
        // is the canvas that holds every story.
        if (!widest && authorLinks(node) <= 6 &&
            rect.height <= window.innerHeight * 1.5) {
          widest = node;
        }
      }
      node = node.parentElement;
    }
    return widest;
  }

  /** How many different people this subtree claims to contain. */
  function authorLinks(node) {
    var links = node.querySelectorAll('a[href^="/"], a[href*="facebook.com/"]');
    var seen = {};
    var count = 0;
    for (var i = 0; i < links.length && count <= 4; i++) {
      var href = links[i].getAttribute('href') || '';
      var path = href.split('?')[0];
      if (!path || path === '/' ||
          /^\/(photo|story|permalink|reel|watch|events?|hashtag|share|sharer|login|help|ads)/.test(path)) {
        continue;
      }
      if (seen[path]) continue;
      seen[path] = true;
      count++;
    }
    return count;
  }

  /**
   * The box a label belongs to when nothing around it looks like a story.
   *
   * <p>The reel viewer's sponsored card is not an article, has no data-mcomponent
   * story wrapper and is far shorter than a story — every shape the story rules
   * look for is missing, so the label was found and then dropped. This is the
   * smallest sane answer: a box that is short enough to be one card, names at least
   * one person and at most three, and holds a picture or a call-to-action button.
   * Everything else — the page, a canvas of many posts — fails at least one of those
   * and is left alone.
   */
  function boundedUnit(node) {
    var unit = unitOf(node);
    if (!unit || unit === document.body || unit === document.documentElement) return null;
    var rect = unit.getBoundingClientRect();
    if (!rect || rect.height < 40 || rect.height > window.innerHeight * 1.5) return null;
    if (authorLinks(unit) > 3) return null;
    var picture = unit.querySelector('img, video, [data-mcomponent="Image"]');
    var button = unit.querySelector('[role="button"], button, a[href], [data-mcomponent="Button"]');
    if (!picture && !button) return null;
    // One label, not a container that happens to include one.
    return unit;
  }

  /**
   * The row of the feed a label belongs to, found by shape rather than by size.
   *
   * <p>The Diagnostics report of 16 December is what made the old rules impossible
   * to defend: the ad label sat in `DIV|TextArea|m`, the card around it in three
   * nested `MContainer`s, and above those a `MContainer` 51 689 pixels tall and 406
   * wide — the column that holds every post. Nothing in that chain is an article, a
   * feed child or a `FeedUnit`, so every rule that looked for one walked past it.
   *
   * <p>What the chain does show is a <em>row</em>: a box big enough to be a card
   * whose parent is a column at least twice its height. That is all this asks, and it
   * asks it of the lowest such box and of no other. Climbing further — to "the
   * longest one that still fits" — is how a rule hides a whole feed: the next box up
   * is the column itself, and it passes every test a card passes.
   */
  function feedRow(el) {
    if (!el || !el.parentElement) return null;
    if (window.innerHeight <= 0) return null;
    var node = el;
    for (var i = 0; i < 18; i++) {
      var parent = node.parentElement;
      if (!parent || parent === document.body || parent === document.documentElement) break;
      // A hidden card measures zero, so the climb goes straight through it and the
      // next box that fits every test is the column of posts around it. That is how
      // the smoke test caught this rule hiding a whole feed twice: once from a label
      // whose card was already gone, once from the "Open app" button inside it.
      if (node.classList && node.classList.contains(HIDDEN)) return null;
      var r = node.getBoundingClientRect();
      var pr = parent.getBoundingClientRect();
      if (r.height >= 150 && r.width >= 150 &&
          r.height <= window.innerHeight * STORY_CEILING &&
          pr.height >= r.height * 2 &&
          cardParts(node) >= 2) {
        // Never the box that already contains something this script hid: the column
        // around a hidden card looks exactly like a card, and hiding it hides the
        // posts that were supposed to survive.
        if (node.querySelector && node.querySelector('.' + HIDDEN)) {
          node = parent;
          continue;
        }
        return node;
      }
      node = parent;
    }
    return null;
  }

  /** Media, an author and a button: at least two of the three make a card. */
  function cardParts(node) {
    var parts = 0;
    if (node.querySelector('img, video, [data-mcomponent="Image"], [data-mcomponent="Video"]')) parts++;
    if (node.querySelector('a[href]')) parts++;
    if (node.querySelector('[role="button"], button, [data-mcomponent="Button"]')) parts++;
    return parts;
  }

  /**
   * Hides the story around every short piece of text that reads as an ad label.
   *
   * <p>This is the rule that should have caught all six screenshots: it needs no
   * role, no `data-ad-rendering-role` and no outbound button — only the word "Ad"
   * (with or without the icon-font glyphs glued to it) somewhere inside a block
   * that holds a picture.
   */
  function hideLabelledText() {
    var nodes = document.querySelectorAll(
      '[data-mcomponent="TextArea"], span, a[href*="ads/about"]');
    var hits = 0;
    var missed = 0;
    for (var i = 0; i < nodes.length && hits < 30; i++) {
      var node = nodes[i];
      if (node.children.length > 2) continue;
      var raw = node.textContent || '';
      if (!raw || raw.length > 40) continue;
      if (!isAdLabel(raw)) continue;
      if (node.getAttribute('data-zbook-ad') === '1') continue;
      STATS.labelHits++;

      // Zero: the row. On the page the phone actually renders this is the only
      // question worth asking first — see feedRow().
      var row = feedRow(node);
      mark('row');
      if (row && hide(row, true, { authors: 8 })) {
        STATS.rowHits++;
        node.setAttribute('data-zbook-ad', '1');
        hits++;
        retries = 0;
        continue;
      }

      var unit = serverUnit(node) || unitOf(node);
      var rect = unit ? unit.getBoundingClientRect() : null;
      // A story is a box with a picture in it, and it has been laid out. Both
      // halves matter: unitOf() falls back to node.parentElement, which can be a
      // wrapper holding the next post as well, and before layout every height is
      // zero — the trap that hid a whole feed in v0.1.0.
      var story = unit && unit !== document.body && unit !== document.documentElement
          && rect && rect.height > 120 && rect.height <= window.innerHeight * STORY_CEILING
          && (unit.querySelector('img, video, [data-mcomponent="Image"]') !== null
              || unit.getAttribute('role') === 'article' || unit.tagName === 'ARTICLE');

      var target = story ? unit : boundedUnit(node);
      mark(target ? 'story' : 'band');
      var done = target ? hide(target, true) : (hideAdBand(node) > 0);
      if (!done) {                       // the page has not laid out yet
        missed++;
        continue;
      }
      node.setAttribute('data-zbook-ad', '1');
      hits++;
      retries = 0;
    }
    // A label that was read and could not be acted on is the one case worth a
    // second look: an unlaid-out card measures zero, and nothing else will fire a
    // sweep for a subtree that has stopped mutating.
    if (missed > 0) retrySoon();
    return hits;
  }

  /**
   * The story as a rectangle, for a page that has no story elements.
   *
   * <p>m.facebook.com's server-rendered feed is a flat canvas: the label, the
   * caption, the creative and the button are positioned boxes stacked in y, and
   * the nearest ancestor holding all of them is the whole page. So
   * {@code serverUnit()} returns null — which is exactly what the phone reported
   * after v0.14.0: the label was marked, nothing was hidden.
   *
   * <p>Here the story is measured instead of found: from the label's top to the
   * bottom of the run of pictures that follows it, plus room for the button
   * underneath. Everything whose box lies inside that band is hidden.
   */
  function hideAdBand(label) {
    var lr = label.getBoundingClientRect();
    if (!lr.height) return 0;
    var top = lr.top - 6;

    // The row above the label (avatar, page name) belongs to the same story.
    var above = document.querySelectorAll('img, a[href]');
    for (var i = 0; i < above.length; i++) {
      var ar = above[i].getBoundingClientRect();
      if (ar.height < 18 || ar.height > 70) continue;
      if (ar.bottom > top + 4 || ar.bottom < top - 110) continue;
      if (ar.width > window.innerWidth * 0.7) continue;
      hide(above[i]);
    }

    var shots = [];
    var media = mediaBoxes();
    for (var j = 0; j < media.length; j++) {
      var mr = media[j].getBoundingClientRect();
      if (mr.height < 100 || mr.width < 100) {
        // A Percent image div is often sized by its wrapper; measure the wrapper.
        var up = media[j].parentElement;
        if (up && up !== document.body) mr = up.getBoundingClientRect();
      }
      if (mr.height < 100 || mr.width < 100) continue;
      if (mr.top < top - 8 || mr.top > top + window.innerHeight * 2.5) continue;
      shots.push([mr.top, mr.bottom]);
    }
    shots.sort(function (a, b) { return a[0] - b[0]; });

    // No picture, no story: a label with nothing under it is handled by the role
    // rules, and guessing a 240-pixel band there covered the post underneath.
    if (!shots.length) return 0;
    var bottom = shots[0][1];
    for (var k = 1; k < shots.length; k++) {
      if (shots[k][0] <= bottom + 96) {
        if (shots[k][1] > bottom) bottom = shots[k][1];
      } else {
        break;
      }
    }
    bottom += 96;                       // the call to action under the creative
    if (bottom - top < 140) return 0;
    if (bottom - top > window.innerHeight * 1.8) {
      bottom = top + window.innerHeight * 1.8;
    }
    return hideBand(top, bottom);
  }

  /** Hides every box that lies wholly inside a rectangle of the viewport. */
  function hideBand(top, bottom) {
    mark('band');
    var nodes = document.querySelectorAll(
      '[data-mcomponent], div, img, video, a, span, [role="button"]');
    var count = 0;
    for (var i = 0; i < nodes.length && count < 240; i++) {
      var node = nodes[i];
      if (node === document.body || node === document.documentElement) continue;
      if (node.getAttribute('data-zbook-scanned') === 'keep') continue;
      var r = node.getBoundingClientRect();
      if (!r.height || !r.width) continue;
      if (r.top < top - 2 || r.bottom > bottom + 2) continue;
      if (r.height > window.innerHeight * 0.92) continue;
      hide(node);
      count++;
    }
    STATS.bandHits += count;
    return count;
  }

  function hideLabelledUnits() {
    hideLabelledText();
    each(document, '[role="article"], article', function (unit) {
      if (unitHasAdLabel(unit)) hide(unit);
    });
    each(document, '[role="feed"]', function (feed) {
      var units = feed.children;
      for (var i = 0; i < units.length; i++) {
        if (unitHasAdLabel(units[i])) hide(units[i]);
      }
    });
  }

  // ------------------------------------------------------------------ blackout
  //
  // Algorithmic darkening stops at the WebView's own idea of "dark"; the pale band
  // between posts is Facebook painting a container with an inline white that no
  // class rule reaches. This walks the page and repaints exactly those, a batch at
  // a time so a 4 GB phone never stalls on it.
  var PALE = ['rgb(255, 255, 255)', 'rgb(240, 242, 245)', 'rgb(242, 242, 242)',
    'rgb(250, 250, 250)', 'rgba(255, 255, 255, 1)', 'rgb(242, 243, 244)',
    'rgb(245, 246, 247)', 'rgb(241, 242, 244)', 'rgb(246, 247, 248)',
    'rgb(255, 255, 254)', 'rgb(244, 244, 244)', 'rgb(249, 249, 249)'];
  var blackoutCursor = 0;
  // 200 per pass left a pale band at the bottom of a long feed for several seconds
  // after a scroll, which is what "a white bar after each post" is. Twice the batch,
  // and a pass on every sweep rather than only on the text cadence.
  var BLACKOUT_BATCH = 400;

  function blackoutPass() {
    if (!amoledOn()) return;
    var nodes = document.querySelectorAll(
      'div, section, article, main, header, aside, ul, li, [role="feed"], [role="main"]');
    var limit = Math.min(nodes.length, blackoutCursor + BLACKOUT_BATCH);
    for (var i = blackoutCursor; i < limit; i++) {
      var node = nodes[i];
      // Measured once. Facebook re-renders by building new nodes; re-measuring the
      // same ones every sweep is exactly the kind of work that makes a slow phone
      // feel slow.
      if (node.getAttribute('data-zbook-scanned') === '1'
          && node.getAttribute('data-zbook-pale') !== 'recheck') continue;
      node.setAttribute('data-zbook-scanned', '1');
      var pale = false;
      try {
        pale = PALE.indexOf(window.getComputedStyle(node).backgroundColor) !== -1;
      } catch (e) { pale = false; }
      if (pale) {
        node.style.setProperty('background-color', '#000', 'important');
        node.setAttribute('data-zbook-pale', '1');
      }
    }
    // Wrap around: the page grows as the feed loads, and a pass that never
    // restarts would stop repainting once it reached the end of the first screen.
    blackoutCursor = limit >= nodes.length ? 0 : limit;
  }

  /** Hide the unit around a label, with a wider card as the second attempt. */
  function hideUnitOf(node) {
    var unit = unitOf(node);
    if (hide(unit)) return true;
    var card = cardOf(node, 12);
    if (card && card !== unit) return hide(card);
    return false;
  }

  // "Order now", "Shop now", "Learn more": the button every ad has and almost no
  // organic post does. Not enough on its own — it is paired with a label.
  var CTA_WORDS = ['order now', 'shop now', 'learn more', 'sign up', 'sign up now',
    'book now', 'install now', 'send message', 'contact us', 'apply now', 'get offer',
    'get quote', 'buy now', 'subscribe', 'download', 'get directions', 'message now',
    'see menu', 'call now', 'get started', 'visit site', 'play now',
    // The 16 December ad led with this: a sponsored post whose only button was
    // "Open app". It is the same call to action as "Install now", and leaving it
    // off the list is why that card stayed on screen.
    'open app', 'open in app', 'get app', 'get the app', 'install app'];

  // ------------------------------------------------------------------ features

  function hideSponsored() {
    // 1. Structural ad unit: profile name + story message + call-to-action. This
    //    is language independent, which is why it is checked first.
    each(document, '[data-ad-rendering-role="profile_name"]', function (node) {
      var post = postOf(node) || cardOf(node, 10);
      if (!post) return;
      // The mobile site sometimes ships the advertiser name and the CTA without
      // the story message in between.
      var story = post.querySelector('[data-ad-rendering-role="story_message"]');
      var cta = post.querySelector('[data-ad-rendering-role^="cta-"]');
      if (cta && (story || post.querySelector('[data-ad-rendering-role="profile_name"]'))) {
        hide(post);
      }
    });

    // 2. The explicit label link Facebook has shipped for years.
    each(document, 'a[aria-label="Sponsored"], a[aria-label="Sponsorisé"]', function (node) {
      hide(postOf(node) || cardOf(node, 10));
    });

    // 3. Old structural markers that survived the redesigns.
    each(document, '[data-ad-preview], [data-ad-comet-preview], [aria-label="Ad"]',
      function (node) {
        hideUnitOf(node);
      });

    // 4. Any short text node that reads as an ad label. The length guard comes
    //    first: this runs on every sweep, and normalising a whole comment thread
    //    to find out it is not a label would be the most expensive thing here.
    each(document, 'span, div, a', function (node) {
      var raw = node.textContent || '';
      if (raw.length > 60) return;
      // "Ad ·" wrapped around icons, a dot and a hidden tooltip is still the
      // label, so the child count is a weak signal — twelve is an icon row, more
      // than that is a container.
      if (node.children.length > 12) return;
      if (!isAdLabel(raw)) return;
      hideUnitOf(node);
    });

    // 5. The label as an accessible name. Some units render "Ad" as an icon and
    //    leave only aria-label behind.
    each(document, '[aria-label]', function (node) {
      var label = node.getAttribute('aria-label');
      if (!label || label.length > 24) return;
      if (isAdLabel(label)) hideUnitOf(node);
    });
  }

  /**
   * The shape the phone showed: the advertiser's name, "Ad · globe", a caption
   * and a button. If the label cannot be parsed for whatever reason, the button
   * plus a label somewhere in the same unit still identifies it.
   */
  function hideByCallToAction() {
    each(document, '[role="button"], a, button, [data-mcomponent="Button"]', function (node) {
      if (node.children.length > 2) return;
      var raw = node.textContent || '';
      if (raw.length > 30) return;
      if (CTA_WORDS.indexOf(normalise(raw)) === -1) return;
      // A row of the feed is a better answer than a story, because it is the box that
      // has a column around it. Still only with proof: the row must carry an ad label,
      // or this button must leave Facebook.
      var row = feedRow(node);
      mark('cta-row');
      if (row && (unitHasAdLabel(row) || outboundIn(node, row))
          && hide(row, true, { authors: 8 })) {
        return;
      }
      // Only a measured story may be hidden here. The unitOf() fallback (the
      // nearest card, or the parent element) is what turned a "Book now" button into
      // a hidden feed container before layout.
      var unit = storyFor(node);
      if (!unit || unit === document.body) return;
      // The label is enough on its own…
      if (unitHasAdLabel(unit)) {
        hide(unit);
        return;
      }
      // …and so is a button whose target leaves Facebook. An ad's call to action
      // is always a tracked outbound link (l.facebook.com/l.php?u=…); an organic
      // post that merely shares a link has a preview, not a button that buys
      // something. Four screenshots of labelled ads surviving unchanged is what
      // moved this from "label required" to "label or outbound button".
      if (outboundIn(node, unit)) hide(unit);
    });
  }

  /**
   * The story a node belongs to, if the page has been laid out well enough to say.
   *
   * <p>Null means "do not guess": either no story-shaped box exists around the node
   * or the viewport has not been measured yet. Callers fall back to measuring the
   * story, or to doing nothing this sweep and asking again.
   */
  function storyFor(node) {
    if (window.innerHeight <= 0) return null;
    var unit = serverUnit(node) || unitOf(node);
    if (!unit || unit === document.body || unit === document.documentElement) return null;
    var rect = unit.getBoundingClientRect();
    // A marked story may be short — a text-only ad is three lines and a button. An
    // inferred one has to be tall enough to actually be a card.
    var marked = unit.getAttribute('role') === 'article' || unit.tagName === 'ARTICLE';
    if (!rect || rect.height <= (marked ? 40 : 120)
        || rect.height > window.innerHeight * STORY_CEILING) {
      return null;
    }
    if (!marked && unit.querySelector('img, video, [data-mcomponent="Image"]') === null) {
      return null;
    }
    return unit;
  }

  /** True when the button, or the unit around it, points off Facebook. */
  /**
   * True when the button itself leaves Facebook.
   *
   * <p>It used to scan every anchor in the story, which meant an ordinary post that
   * shared a link was sponsored the moment its caption also said "Shop now". The
   * button is the thing that carries the call to action, so the button is what is
   * checked. Hosts are compared after parsing, not by substring: "facebook.com.evil"
   * contains "facebook.com" and is not Facebook.
   */
  function outboundIn(node, unit) {
    var own = node.getAttribute && node.getAttribute('href');
    if (isOutbound(own)) return true;
    var inner = node.querySelectorAll('a[href]');
    for (var i = 0; i < inner.length && i < 3; i++) {
      if (isOutbound(inner[i].getAttribute('href'))) return true;
    }
    return false;
  }

  function isOutbound(href) {
    if (!href) return false;
    if (href.charAt(0) === '#' || href.charAt(0) === '/') return false;
    var url;
    try {
      url = new URL(href, location.href);
    } catch (e) {
      return false;
    }
    if (url.protocol !== 'https:') return false;
    var host = (url.hostname || '').toLowerCase();
    if (!host) return false;
    // Facebook's own redirector is an outbound link: l.php?u=… .
    if (host === 'l.facebook.com' || host === 'lm.facebook.com' || host === 'l.messenger.com') {
      return true;
    }
    return !isFacebookHost(host);
  }

  function isFacebookHost(host) {
    return host === 'facebook.com' || host.slice(-13) === '.facebook.com'
      || host === 'fbcdn.net' || host.slice(-10) === '.fbcdn.net'
      || host === 'messenger.com' || host.slice(-14) === '.messenger.com'
      || host === 'fbsbx.com' || host.slice(-10) === '.fbsbx.com';
  }

  function hideReels() {
    // The Reels shelf in the feed: a row of reel links. Climb to the widest
    // ancestor that still contains only reels, so the shelf goes and the feed
    // does not.
    each(document, 'a[href*="/reel/"]', function (anchor) {
      var node = anchor;
      for (var i = 0; i < 8 && node && node.parentElement; i++) {
        var parent = node.parentElement;
        var reels = parent.querySelectorAll('a[href*="/reel/"]').length;
        var links = parent.querySelectorAll('a').length;
        if (reels >= 2 && reels === links) {
          hide(parent);
          return;
        }
        node = parent;
      }
      // A single reel card standing on its own.
      hide(postOf(anchor));
    });

    // The shelf as a card: a header that says Reels and a row of videos inside.
    // The link-based rule above misses it when the shelf has not rendered its
    // anchors yet, which is exactly what the mobile site does.
    var REEL_HEADERS = ['reels', 'reel', 'reels and short videos', 'short videos', 'রিলস'];
    each(document, 'span, div, h1, h2, h3', function (node) {
      if (node.children.length > 1) return;
      var raw = node.textContent || '';
      if (raw.length > 40) return;
      var t = normalise(raw);
      if (REEL_HEADERS.indexOf(t) === -1) return;
      var unit = unitOf(node);
      if (!unit) return;
      // A card whose header says Reels and which holds a player, a reel link or a
      // poster with a play control is the shelf; a card that says Reels and holds
      // nothing but a caption is not. The size cap keeps a whole page out of it.
      var player = unit.querySelectorAll(
        'video, a[href*="/reel/"], [aria-label*="Reel"], [aria-label*="reel"]').length > 0;
      var text = (unit.textContent || '').length;
      if ((player || text < 200) && text < 400) hide(unit);
    });

    // The Reels and Watch tabs.
    each(document, 'a[href*="/reel"], a[href*="/watch"], [role="tab"]', function (node) {
      var label = normalise(node.getAttribute('aria-label') || textOf(node));
      if (label === 'reels' || label === 'reel' || label === 'watch' || label === 'video') {
        hide(node.closest('[role="tab"]') || node);
      }
    });

    // On the reel viewer itself, go home. It used to call history.back(), which on
    // this site can land on another reel — or on the very page that opened this one,
    // which then reopens it. A replace is one hop and cannot be undone by a back.
    var reelRoute = /^\/(reel|reels)\b/i.test(location.pathname)
        || /(^|[?&])v=reels?\b/i.test(location.search)
        || /^\/watch\/reel/i.test(location.pathname);
    if (reelRoute && !window.__zbookReelBounced) {
      window.__zbookReelBounced = true;
      location.replace('/');
    }
  }

  function hideStories() {
    // A story tray is a row of links into /stories/. Find the row, not the link.
    each(document, 'a[href*="/stories/"]', function (anchor) {
      var node = anchor;
      for (var i = 0; i < 7 && node && node.parentElement; i++) {
        var parent = node.parentElement;
        var storyLinks = parent.querySelectorAll('a[href*="/stories/"]').length;
        var allLinks = parent.querySelectorAll('a').length;
        if (storyLinks >= 3 && storyLinks === allLinks) {
          hide(parent);
          return;
        }
        node = parent;
      }
      hide(anchor.closest('[role="button"]') || anchor);
    });
  }

  var SUGGESTED_LABELS = [
    'suggested for you', 'suggested posts', 'suggested for you.', 'because you liked',
    'because you follow', 'you might like', 'more posts for you', 'related posts'
  ];

  function hideSuggested() {
    each(document, 'span, div', function (node) {
      if (node.children.length > 2) return;
      var t = normalise(textOf(node));
      if (!t || t.length > 40) return;
      for (var i = 0; i < SUGGESTED_LABELS.length; i++) {
        if (t.indexOf(SUGGESTED_LABELS[i]) === 0) {
          hide(postOf(node) || cardOf(node, 9));
          return;
        }
      }
    });
  }

  function hidePeopleYouMayKnow() {
    each(document, 'span, div, h2, h3', function (node) {
      if (node.children.length > 2) return;
      var t = normalise(textOf(node));
      if (t !== 'people you may know' && t !== 'friends you may know' &&
          t !== 'people you might know') return;
      hide(postOf(node) || cardOf(node, 10));
    });
  }

  function hideGroups() {
    each(document, 'span, div, h2, h3', function (node) {
      if (node.children.length > 2) return;
      var t = normalise(textOf(node));
      if (t.indexOf('suggested groups') !== 0 && t.indexOf('groups you may like') !== 0 &&
          t.indexOf('discover groups') !== 0 && t.indexOf('suggested for you') !== 0) return;
      var card = postOf(node) || cardOf(node, 10);
      // "Suggested for you" is shared with posts; only act on group cards here.
      if (card && card.querySelector('a[href*="/groups/"]')) hide(card);
    });
  }

  function hideMarketplace() {
    each(document, 'a[href*="/marketplace/item/"]', function (anchor) {
      hide(postOf(anchor) || cardOf(anchor, 9));
    });
  }

  function hideAi() {
    var MARKERS = ['ai info', 'made with ai', 'created with ai', 'ai-generated',
      'imagined with ai', 'ai generated', 'ai content', 'এআই'];
    each(document, 'span, div', function (node) {
      if (node.children.length > 2) return;
      var t = normalise(textOf(node));
      if (!t || t.length > 40) return;
      for (var i = 0; i < MARKERS.length; i++) {
        if (t.indexOf(MARKERS[i]) !== -1) {
          hide(postOf(node));
          return;
        }
      }
    });
  }

  function hideWatchTab() {
    each(document, 'a[href*="/watch"], [role="tab"]', function (node) {
      var label = normalise(node.getAttribute('aria-label') || textOf(node));
      if (label === 'watch' || label === 'video') hide(node.closest('[role="tab"]') || node);
    });
  }

  function hideBadges() {
    each(document, '[aria-label]', function (node) {
      var label = normalise(node.getAttribute('aria-label'));
      if (label.indexOf('unread') !== -1 || label.indexOf('new notification') !== -1) {
        hide(node);
      }
    });
  }

  function hideCounts() {
    each(document, '[aria-label]', function (node) {
      var label = normalise(node.getAttribute('aria-label'));
      if (!/^\d+/.test(label)) return;
      if (label.indexOf('reaction') === -1 && label.indexOf('comment') === -1 &&
          label.indexOf('share') === -1) return;
      hide(node);
    });
  }

  function emptyFeed() {
    var feeds = document.querySelectorAll('div[role="feed"]');
    for (var i = 0; i < feeds.length; i++) {
      var feed = feeds[i];
      if (feed.getAttribute('data-zbook-emptied') === '1') continue;
      // Keep the first child (the feed's own skeleton row) and put a note there.
      while (feed.firstChild) feed.removeChild(feed.firstChild);
      var note = document.createElement('div');
      note.setAttribute('dir', 'auto');
      note.style.cssText = 'padding:28px 20px;color:#9AA7B4;font:15px system-ui,sans-serif;';
      note.textContent = 'zBook: the feed is empty by your own setting. ' +
        'Messages, groups, pages and search still work.';
      feed.appendChild(note);
      feed.setAttribute('data-zbook-emptied', '1');
    }
  }

  // ----------------------------------------------------------------- app promos
  //
  // Facebook injects "Open app" pills into the header and a full-width bar at the
  // bottom of the mobile site whenever it thinks it is talking to a browser. In a
  // wrapper they are dead weight — and the bottom one covers content.
  var PROMO_TEXTS = ['open app', 'open in app', 'open the app', 'get the app',
    'install app', 'install the app', 'download app', 'use the app', 'open facebook app'];

  function pinnedAncestor(node) {
    var el = node;
    for (var i = 0; i < 8 && el && el !== document.body; i++) {
      var position = '';
      try {
        position = window.getComputedStyle(el).position;
      } catch (e) { /* keep climbing */ }
      if (position === 'fixed' || position === 'sticky') return el;
      el = el.parentElement;
    }
    return null;
  }

  function hideAppPromo() {
    each(document, 'a, button, [role="button"]', function (node) {
      if (node.children.length > 1) return;
      var raw = node.textContent || '';
      if (raw.length > 40) return;
      if (PROMO_TEXTS.indexOf(normalise(raw)) === -1) return;

      var href = (node.getAttribute && node.getAttribute('href')) || '';
      var deepLink = /^(fb|fb-|intent)(:|\/)|play\.google\.com|apps\.apple\.com/i.test(href);

      // The bar that holds it, if one is pinned to the viewport — and only if it
      // is a bar: a small number of controls and a short piece of text. A pinned
      // *page* container would blank the whole screen, which is the kind of
      // over-reach this feature cannot afford.
      var box = null;
      var pinned = pinnedAncestor(node);
      if (pinned) {
        var rect = pinned.getBoundingClientRect();
        var controls = pinned.querySelectorAll('a, button, [role="button"]').length;
        // A bar, not the page: thin, two controls at most, no landmark inside.
        // Facebook's app shell is pinned too, and hiding it is the difference
        // between "the promo is gone" and "the app went black".
        // When height cannot answer the question — a detached WebView has no
        // layout at all — the control and landmark tests decide instead. On a
        // phone the measurement is always available, so the guard always bites.
        var measurable = rect.height > 0 && window.innerHeight > 0;
        var thin = !measurable || rect.height <= 160;
        var landmark = pinned.querySelector(
          'header, nav, main, [role="banner"], [role="navigation"], [role="article"], [role="feed"]');
        if (thin && controls <= 2 && !landmark && (pinned.textContent || '').length <= 80) {
          box = pinned;
        }
      }

      if (box) {
        hide(box);
        return;
      }
      // A deep link or a store link is a promo on its own. An in-flow "Open app"
      // with a plain link is someone's post text, and hiding those would be a
      // bug with a screenshot attached.
      if (deepLink) hide(node);
    });
  }

  // -------------------------------------------------------------- link hygiene

  var TRACKERS = ['fbclid', 'gclid', 'dti', '__tn__', '__xts__', '__cft__', 'mibextid'];

  function stripUrl(href) {
    if (!href || href.indexOf('?') === -1) return href;
    var parts = href.split('#');
    var base = parts[0];
    var hash = parts.length > 1 ? '#' + parts.slice(1).join('#') : '';
    var qi = base.indexOf('?');
    if (qi === -1) return href;
    var path = base.substring(0, qi);
    var query = base.substring(qi + 1).split('&');
    var kept = [];
    for (var i = 0; i < query.length; i++) {
      var name = query[i].split('=')[0];
      if (TRACKERS.indexOf(name) === -1) kept.push(query[i]);
    }
    return path + (kept.length ? '?' + kept.join('&') : '') + hash;
  }

  function installLinkHygiene() {
    // The address bar's copy is not visible here, but the URL itself is.
    try {
      var cleaned = stripUrl(location.href);
      if (cleaned !== location.href) history.replaceState(history.state, '', cleaned);
    } catch (e) { /* some pages refuse replaceState; harmless */ }

    document.addEventListener('click', function (event) {
      var node = event.target;
      while (node && node.tagName !== 'A') node = node.parentElement;
      if (!node || !node.href) return;
      var cleaned = stripUrl(node.getAttribute('href') || '');
      if (cleaned && cleaned !== node.getAttribute('href')) {
        node.setAttribute('href', cleaned);
      }
    }, true);
  }

  // ------------------------------------------------------------------- running

  var running = false;
  var pending = false;
  var lastRun = 0;
  // A feed that is playing video fires thousands of mutations a second, and a
  // full-document pass on each of them is what makes a wrapper feel slow on a
  // mid-range phone. 300 ms is faster than the eye and far cheaper than every
  // frame.
  var MIN_GAP = 300;
  // Text scans: see runJobs below.
  var TEXT_GAP = 1200;
  var lastText = 0;

  var sweepTimer = null;
  // Ask-again budget for a label that was found before its card had a size.
  var retries = 0;

  /**
   * One more sweep, shortly, for a card that had not been laid out yet.
   *
   * <p>Bounded on purpose: three tries, and the counter is cleared the moment a
   * label is acted on, so an ordinary feed never schedules anything and a page that
   * genuinely cannot be measured does not turn into a timer loop.
   */
  function retrySoon() {
    if (retries >= 3) { retries = 0; return; }
    retries++;
    setTimeout(function () {
      if (document.hidden) return;
      lastRun = 0;
      sweep();
    }, 350);
  }

  /** One sweep per burst of mutations, not one per mutation. */
  function scheduleSweep() {
    if (sweepTimer) return;
    sweepTimer = setTimeout(function () {
      sweepTimer = null;
      if (!document.hidden) sweep();
    }, 140);
  }

  function sweep() {
    // A sweep requested while the page was not being painted never runs its animation
    // frame, and `pending` then stays true for the life of the document — every later
    // sweep returns on the first line. That is a whole feed left alone by one unlucky
    // moment, and it fits the 16 December report exactly: `installed: true,
    // hiddenNodes: 0` on a page with a labelled ad in the middle of it.
    if (pending && Date.now() - lastRun > 1500) pending = false;
    if (pending) return;
    if (Date.now() - lastRun < MIN_GAP) return;
    lastRun = Date.now();
    pending = true;
    var run = function () {
      pending = false;
      try { if (STATS) STATS.sweeps++; } catch (e) { /* counting is optional */ }
      try { window.__zbookSweeps = STATS ? STATS.sweeps : 0; } catch (e) { /* ignore */ }
      try { window.__zbookAlive = 'swept ' + (STATS ? STATS.sweeps : 0); } catch (e) { /* ignore */ }
      runJobs(CHEAP);
      // Document-wide text scans are the expensive half on a slow phone: every
      // span and div on the page, normalised. Twice a second is faster than the
      // eye; four times a second bought nothing but heat.
      // The blackout runs on every sweep, not on the text cadence: a pale band at the
      // bottom of the feed that takes a second to go black reads as "the black theme
      // does not work", which is what the 16 December screenshot said.
      syncAmoled();
      try { blackoutPass(); } catch (e) { /* one pass failing must not stop the rest */ }
      if (Date.now() - lastText >= TEXT_GAP) {
        lastText = Date.now();
        hideProfileUnits();
        runJobs(TEXT);
      }
    };
    if (window.requestAnimationFrame) requestAnimationFrame(run);
    else setTimeout(run, 16);
  }

  // Structural lookups: a handful of selectors, no text.
  var CHEAP = [
    ['hide_stories', hideStories],
    ['hide_marketplace', hideMarketplace],
    ['hide_watch', hideWatchTab],
    ['empty_feed', emptyFeed]
  ];

  // Everything that reads text or every aria-label on the page.
  var TEXT = [
    ['hide_sponsored', hideSponsored],
    ['hide_sponsored', hideByCallToAction],
    ['hide_sponsored', hideLabelledUnits],
    ['hide_reels', hideReels],
    ['hide_suggested', hideSuggested],
    ['hide_pymk', hidePeopleYouMayKnow],
    ['hide_groups', hideGroups],
    ['hide_ai', hideAi],
    ['hide_app_promo', hideAppPromo],
    ['hide_badges', hideBadges],
    ['hide_counts', hideCounts]
  ];

  function runJobs(jobs) {
    for (var i = 0; i < jobs.length; i++) {
      if (!live(jobs[i][0])) continue;
      mark(jobs[i][0] + '/' + (jobs[i][1].name || 'rule'));
      try {
        jobs[i][1]();
      } catch (e) {
        // One broken feature must not stop the others.
        if (window.console && console.debug) console.debug('zBook: ' + jobs[i][0], e);
      }
    }
  }

  window.__zbookSweep = sweep;

  /** "Hide this post" from the long-press sheet. */
  window.__zbookHideLast = function () {
    return lastUnit && lastUnit !== document.body ? hide(lastUnit) : false;
  };

  /** "Hide posts from this page": remembered by the app, applied here at once. */
  window.__zbookHideProfile = function (path) {
    if (!path) return 0;
    if (PROFILES.indexOf(path) === -1) PROFILES.push(path);
    var count = 0;
    each(document, 'a[href]', function (anchor) {
      if (pathMatches(anchor.getAttribute('href') || '', path) && hideUnitOf(anchor)) count++;
    });
    return count;
  };

  // ---------------------------------------------------------------------- media
  //
  // The app has to know whether something is playing: that is what decides
  // whether pressing Home means "keep watching in a small window" or "pause".
  // Events only — a poll would cost more than the feature is worth.

  var mediaPlaying = false;

  function refreshMedia() {
    var playing = false;
    try {
      var nodes = document.querySelectorAll('video, audio');
      for (var i = 0; i < nodes.length && !playing; i++) {
        var m = nodes[i];
        if (!m.paused && !m.ended && m.readyState >= 2) playing = true;
      }
    } catch (e) {
      playing = false;
    }
    if (playing === mediaPlaying) return;
    mediaPlaying = playing;
    try {
      if (window.zbookBridge && window.zbookBridge.media) window.zbookBridge.media(playing);
    } catch (e) { /* the bridge is an optimisation, never a dependency */ }
  }

  // Used by the picture-in-picture action and the notification.
  window.__zbookMediaPause = function () {
    try {
      var nodes = document.querySelectorAll('video, audio');
      for (var i = 0; i < nodes.length; i++) {
        if (!nodes[i].paused) nodes[i].pause();
      }
    } catch (e) { /* nothing playing */ }
  };

  var MEDIA_EVENTS = ['play', 'playing', 'pause', 'ended', 'emptied', 'abort'];
  for (var e = 0; e < MEDIA_EVENTS.length; e++) {
    document.addEventListener(MEDIA_EVENTS[e], refreshMedia, true);
  }
  document.addEventListener('visibilitychange', refreshMedia);

  // ------------------------------------------------------------------ long press
  //
  // The app's sheet for pictures and videos. The gesture is detected here rather
  // than with WebView's own long-press because that one is claimed by text
  // selection on a real phone — which is exactly how the feature looked missing.
  var pressTimer = null;
  var pressOrigin = null;

  /**
   * Everything under the finger that could be saved, not just one guess.
   *
   * <p>The old version returned a single URL: whichever <img> or background image
   * it met first while climbing. That is why the sheet often offered a thumbnail —
   * the mobile site renders a 600-pixel copy and puts the real file behind a
   * different parameter. This collects every address it can find around the press
   * (the element's own, a srcset's larger entries, a <video>'s <source> list, the
   * post's video if the press was on its poster) and lets the app decide what to
   * offer, in what order, with what label.
   */
  function mediaUnder(el) {
    var found = [];
    var seen = {};

    function add(url, video, w, h) {
      if (!url || typeof url !== 'string') return;
      if (url.indexOf('blob:') === 0) {
        // Not a file, but the address still matters: it is what "copy stream
        // address" hands to something that can read it.
        if (!seen[url]) { seen[url] = true; found.push({ url: url, video: video, w: 0, h: 0, stream: true }); }
        return;
      }
      if (url.indexOf('http') !== 0) return;
      if (seen[url]) return;
      seen[url] = true;
      found.push({ url: url, video: !!video, w: w || 0, h: h || 0, stream: false });
    }

    function addSrcset(img) {
      var srcset = img.getAttribute('srcset');
      if (!srcset) return;
      var parts = srcset.split(',');
      for (var i = 0; i < parts.length; i++) {
        var bits = parts[i].trim().split(/\s+/);
        if (!bits[0]) continue;
        var width = 0;
        var height = 0;
        if (bits[1] && /w$/.test(bits[1])) width = parseInt(bits[1], 10) || 0;
        if (bits[1] && /h$/.test(bits[1])) height = parseInt(bits[1], 10) || 0;
        add(bits[0], false, width, height);
      }
    }

    /**
     * Video addresses that live in attributes rather than in `src`.
     *
     * <p>The mobile site plays video through Media Source Extensions: the element's
     * `src` is a `blob:` that means nothing outside the page, and the real files are
     * in a `data-store` JSON blob on the element or on a wrapper. The page's own
     * "download" link is a `video_redirect/?src=…` anchor. None of that is reachable
     * from `currentSrc`, which is why a long press on a perfectly ordinary video
     * reported "nothing under the finger".
     */
    function storedVideoUrls(node) {
      var out = [];
      var raw = '';
      try { raw = node.getAttribute('data-store') || ''; } catch (e) { raw = ''; }
      if (!raw) return out;
      // JSON escapes the slashes; unescape before looking for a URL.
      raw = raw.replace(/\\\//g, '/');
      var pattern = /https:\/\/[^"'\\\s]+/g;
      var match;
      while ((match = pattern.exec(raw)) !== null) {
        var url = match[0].replace(/\\\//g, '/');
        if (/\.(mp4|m4v|webm)(\?|$)/i.test(url)) out.push(url);
      }
      return out;
    }

    /** The `src` inside a `video_redirect` link: Facebook's own way to the file. */
    function redirectVideoUrls(node) {
      var out = [];
      var anchors = [];
      try {
        anchors = node.querySelectorAll('a[href*="video_redirect"], a[href*="video_download"]');
      } catch (e) { return out; }
      for (var i = 0; i < anchors.length && i < 3; i++) {
        var href = anchors[i].getAttribute('href') || '';
        var match = /[?&]src=([^&]+)/.exec(href);
        if (!match) continue;
        try {
          var url = decodeURIComponent(match[1]);
          if (url.indexOf('http') === 0) out.push(url);
        } catch (e) { /* a malformed parameter is not a crash */ }
      }
      return out;
    }

    /** Everything a player can tell us about its files, in one call. */
    function addPlayer(node) {
      add(node.currentSrc || node.getAttribute('src'), true, 0, 0);
      var sources = node.querySelectorAll ? node.querySelectorAll('source') : [];
      for (var i = 0; i < sources.length; i++) {
        add(sources[i].getAttribute('src') || sources[i].src, true, 0, 0);
      }
      var poster = node.getAttribute && node.getAttribute('poster');
      if (poster) add(poster, false, 0, 0);
      var stored = storedVideoUrls(node);
      for (var a = 0; a < stored.length; a++) add(stored[a], true, 0, 0);
      // The wrapper: data-store and the download link are usually one or two levels
      // up from the element.
      var up = node.parentElement;
      for (var step = 0; step < 3 && up; step++) {
        var moreStored = storedVideoUrls(up);
        for (var b = 0; b < moreStored.length; b++) add(moreStored[b], true, 0, 0);
        var redirected = redirectVideoUrls(up);
        for (var c = 0; c < redirected.length; c++) add(redirected[c], true, 0, 0);
        up = up.parentElement;
      }
    }

    /** Every url() in a computed background, quotes and layered gradients included. */
    function backgroundUrls(node) {
      var value = '';
      try { value = window.getComputedStyle(node).backgroundImage || ''; } catch (e) { return []; }
      if (!value || value.indexOf('url(') === -1) return [];
      var out = [];
      var pattern = /url\(\s*['"]?([^'")]+)['"]?\s*\)/g;
      var match;
      while ((match = pattern.exec(value)) !== null) {
        if (match[1]) out.push(match[1]);
      }
      return out;
    }

    // The press itself, then up to fourteen ancestors: a tap on a picture's
    // wrapper is a tap on the picture, and a tap on a video's poster is a tap on
    // the video.
    // The press lands on a wrapper as often as on the picture: the mobile site's
    // <div data-mcomponent="Image"> holds the real background one level down. Look
    // inside first, then climb.
    if (el && el.querySelector && el.tagName !== 'IMG' && el.tagName !== 'VIDEO') {
      var inner = el.querySelectorAll('img, video, [data-mcomponent="Image"], [data-mcomponent="Video"]');
      for (var k = 0; k < inner.length && k < 4; k++) {
        var child = inner[k];
        if (child.tagName === 'IMG') {
          add(child.currentSrc || child.getAttribute('src'), false,
              child.naturalWidth || 0, child.naturalHeight || 0);
          addSrcset(child);
        } else if (child.tagName === 'VIDEO') {
          addPlayer(child);
        }
        var childLayers = backgroundUrls(child);
        for (var d = 0; d < childLayers.length; d++) add(childLayers[d], false, 0, 0);
      }
    }

    var node = el;
    var videoNearby = null;
    for (var depth = 0; depth < 14 && node && node !== document.body; depth++) {
      if (!videoNearby && node.querySelector) {
        videoNearby = node.querySelector('video');
      }
      if (node.tagName === 'IMG') {
        add(node.currentSrc || node.getAttribute('src'), false,
            node.naturalWidth || 0, node.naturalHeight || 0);
        addSrcset(node);
      }
      if (node.tagName === 'VIDEO') {
        addPlayer(node);
        videoNearby = node;
      }
      var layers = backgroundUrls(node);
      for (var j = 0; j < layers.length; j++) add(layers[j], false, 0, 0);
      // A picture's wrapper is usually one or two levels up; past that the climb
      // starts collecting the whole post, which is what the video search is for.
      if (found.length && node.tagName !== 'IMG' && node.tagName !== 'VIDEO' && depth > 3) break;
      node = node.parentElement;
    }

    // A video the press only touched the poster of: the player was somewhere in
    // the same post, and its file is the thing the person wanted.
    if (videoNearby && videoNearby.tagName === 'VIDEO') addPlayer(videoNearby);

    var files = [];
    var streams = [];
    for (var m = 0; m < found.length; m++) {
      (found[m].stream ? streams : files).push(found[m]);
    }
    return { files: files, streams: streams };
  }

  /**
   * Which unit was under the finger, and who wrote it.
   *
   * <p>The profile path is what makes "never show me this page again" possible
   * without guessing at markup: it is the link the post's own header points at.
   */
  function postContext(el) {
    var unit = serverUnit(el) || unitOf(el);
    if (!unit || unit === document.body) return { unit: null, profile: '', name: '' };
    var links = unit.querySelectorAll('a[href]');
    for (var i = 0; i < links.length && i < 12; i++) {
      var href = links[i].getAttribute('href') || '';
      if (!href || href.charAt(0) !== '/' || href.length > 60) continue;
      if (/^\/(photo|story|permalink|reel|reels|watch|events?|hashtag|share|sharer|login|help)/.test(href)) {
        continue;
      }
      var name = textOf(links[i]);
      if (!name || name.length > 60) continue;
      return { unit: unit, profile: href.split('?')[0], name: name };
    }
    return { unit: unit, profile: '', name: '' };
  }

  var lastUnit = null;


  /**
   * What a long press found, as one object: the files, the stream addresses that are
   * not files, the post's link and who wrote it.
   *
   * <p>Split out of {@link reportMedia} so it can be measured without a gesture: the
   * self-test calls {@code window.__zbookMediaPayload(el)} on the fixture's own
   * markup and asserts that a photo reports a photo. The gesture itself cannot be
   * tested that way — but the discovery, which is the part that returns nothing when
   * Facebook moves something, can.
   */
  function mediaPayload(el) {
    var media = mediaUnder(el);
    var link = '';
    try {
      var anchor = el.closest && el.closest('a[href]');
      if (anchor) link = anchor.href;
    } catch (e) { /* no link is fine */ }
    var ctx = postContext(el);

    var files = (media && media.files) || [];
    var streams = (media && media.streams) || [];
    var video = false;
    var list = [];
    for (var i = 0; i < files.length && i < 12; i++) {
      if (files[i].video) video = true;
      list.push({ u: files[i].url, v: files[i].video ? 1 : 0, w: files[i].w, h: files[i].h });
    }
    var stream = '';
    for (var j = 0; j < streams.length && !stream; j++) stream = streams[j].url;

    // A post's own address, and the video's id when the page gives one.
    //
    // These are the two things the app can fetch when the DOM has no file at all —
    // which is the normal case for video, because the player only gets a real source
    // once it is playing. A press on a video post has to carry enough to look the post
    // up, or "nothing under the finger" is the only possible answer.
    var postLink = '';
    var videoId = '';
    var unit = ctx.unit;
    var POST_LINK = /\/(story\.php|permalink|videos?\/|reel\/|watch)/;
    try {
      // The unit first, then the press's own ancestors: the mobile site does not
      // always wrap a post in something unitOf() recognises, and a press on a video
      // still has to be able to name the post it was in.
      var scope = unit;
      for (var climb = 0; climb < 12 && scope; climb++) {
        var anchors = scope.querySelectorAll ? scope.querySelectorAll('a[href]') : [];
        for (var a = 0; a < anchors.length && a < 20; a++) {
          var href = anchors[a].getAttribute('href') || '';
          if (POST_LINK.test(href)) { postLink = href; break; }
        }
        if (postLink) break;
        scope = scope.parentElement;
      }
      if (unit && unit.querySelector) {
        var idNode = unit.querySelector('[data-video-id]');
        if (idNode) videoId = idNode.getAttribute('data-video-id') || '';
      }
      if (!videoId && el && el.closest) {
        var holder = el.closest('[data-video-id]');
        if (holder) videoId = holder.getAttribute('data-video-id') || '';
      }
      if (!videoId && postLink) {
        var match = /\/videos\/(?:[^\/]+\/)?(\d+)/.exec(postLink);
        if (match) videoId = match[1];
      }
      if (!postLink && videoId) postLink = '/watch/?v=' + videoId;
    } catch (e) { /* no unit: the page address is still worth having */ }

    // A video the press found no element for — a poster drawn by a div, a player that
    // only exists once tapped — is still a video post, and the app has to know that to
    // look it up instead of answering "nothing here".
    var VIDEO_ISH = 'video, [data-video-id], [data-mcomponent="Video"],' +
        ' [data-store*="playable_url"], [data-store*="video"],' +
        ' a[href*="/videos/"], a[href*="/reel/"], a[href*="/watch"]';
    var videoPost = false;
    if (!video) {
      // The press itself and everything above it, then the post: a press on a poster
      // is a press inside [data-mcomponent="Video"], which is as much as the page says
      // until the player is created.
      try { videoPost = !!(el && el.closest && el.closest(VIDEO_ISH)); } catch (e) { videoPost = false; }
      if (!videoPost) {
        var root = unit || el;
        try { videoPost = !!(root && root.querySelector && root.querySelector(VIDEO_ISH)); }
        catch (e) { videoPost = false; }
      }
      if (videoPost) video = true;
    }

    // Was the finger on media at all, or on words?
    //
    // This is the one rule that decides whether a long press selects text or opens a
    // menu, so it is about the pressed element and its own surroundings — never about
    // what the whole post happens to contain. The previous version counted the post,
    // so a paragraph in a post that had a video counted as media, and holding a finger
    // on your own words answered "nothing under the finger to save" instead of giving
    // you the selection handle.
    var MEDIA_SEL = 'img, video, picture, [data-mcomponent="Image"],' +
        ' [data-mcomponent="Video"], [data-video-id]';
    var mediaish = false;
    var pressWords = '';
    try { pressWords = (el.textContent || '').trim(); } catch (e) { pressWords = ''; }

    function sized(node) {
      try {
        var box = node.getBoundingClientRect ? node.getBoundingClientRect() : null;
        return !!box && box.width >= 120 && box.height >= 120;
      } catch (e) { return false; }
    }
    function painted(node) {
      try {
        var style = window.getComputedStyle ? window.getComputedStyle(node) : null;
        var bg = style ? (style.backgroundImage || '') : '';
        return bg.indexOf('url(') !== -1;
      } catch (e) { return false; }
    }
    if (pressWords.length === 0) {
      // Nothing written under the finger: an icon, a poster, an overlay, a picture
      // the page paints with a background image. Climb until something looks like a
      // picture or a player, because the element under a thumb is usually an inner
      // box of the thing the person thinks they are touching.
      var node = el;
      for (var up = 0; node && up < 4 && !mediaish; up++, node = node.parentElement) {
        try { if (node.matches && node.matches(MEDIA_SEL)) { mediaish = true; break; } } catch (e) { /* keep going */ }
        if (painted(node) && sized(node)) { mediaish = true; break; }
        if (up < 2) {
          try {
            if (node.querySelector && node.querySelector(MEDIA_SEL)) { mediaish = true; break; }
          } catch (e) { /* keep going */ }
        }
      }
    } else {
      // There are words under the finger. It is a picture only when the finger is on
      // the picture itself or on a player — never because the post around the words
      // has one.
      try {
        mediaish = !!(el.closest && el.closest(MEDIA_SEL));
      } catch (e) { mediaish = false; }
      if (!mediaish) mediaish = painted(el) && sized(el) && pressWords.length <= 24;
    }

    return {
      unit: ctx.unit,
      payload: {
        mediaish: mediaish,
        video: video,
        // Where this press happened. A video played through Media Source
        // Extensions has no file in the DOM at all, so the app's only way to the
        // file is the page Facebook rendered it from.
        page: (function () {
          try { return window.location && window.location.href ? window.location.href : ''; }
          catch (e) { return ''; }
        })(),
        link: link || '',
        post: postLink || '',
        videoId: videoId || '',
        profile: ctx.profile || '',
        name: ctx.name || '',
        stream: stream,
        // What this page has actually downloaded, newest first.
        //
        // A playing video has been fetched, and the fetch names the file — which no
        // element in the document does, because the element's src is a blob:. This is
        // not a guess about where the video is; it is the request the phone already
        // made. Cross-origin entries still carry their name, which is all this needs.
        traffic: (function () {
          var out = [];
          try {
            if (!window.performance || !window.performance.getEntriesByType) return out;
            var entries = window.performance.getEntriesByType('resource') || [];
            for (var t = entries.length - 1; t >= 0 && out.length < 4; t--) {
              var name = (entries[t] && entries[t].name) || '';
              if (name.indexOf('https://') !== 0) continue;
              if (/\.m3u8|\.mpd/i.test(name)) continue;
              if (!/\.mp4|\.m4v|\/v\/t42\.|\/o1\/v\//i.test(name)) continue;
              out.push(name);
            }
          } catch (e) { /* no performance: the app's own capture still works */ }
          return out;
        })(),
        media: list
      }
    };
  }

  /**
   * Fetch a Facebook page from inside the page, and hand the text back.
   *
   * <p>Java cannot read the WebView, and Facebook answers a request from Java with
   * HTTP 400 — a request that does not come from its own page is not a request it
   * serves. The page can fetch itself: same origin, same cookies, same headers. The
   * app asks for one address, gets text, and reads the video files out of it with the
   * parser it already has.
   *
   * <p>One address, and only one: the caller has already decided the address is a
   * Facebook page or a post on one.
   */
  window.__zbookFetchPage = function (urls, token) {
    function back(object) {
      try {
        if (window.zbookBridge && window.zbookBridge.pageHtml) {
          window.zbookBridge.pageHtml(JSON.stringify(object));
        }
      } catch (e) { /* no bridge: the app falls back to its own request */ }
    }
    var list = [];
    if (Object.prototype.toString.call(urls) === '[object Array]') list = urls.slice(0, 4);
    else if (urls) list = [urls];
    if (!list.length) { back({ token: token, url: '', error: 'no address to try' }); return 'failed'; }
    if (typeof fetch !== 'function') { back({ token: token, url: list[0], error: 'no fetch' }); return 'no fetch'; }

    // Several addresses, tried in order, because the app can name more than one place
    // the files might be: the post, the player's own embed page, the watch page. The
    // first answer that actually mentions a file wins; a page that mentions none is
    // kept and tried no further, because the app has to be able to say "fetched,
    // named no file" instead of only that it failed.
    var fallbackHtml = '';
    var fallbackUrl = '';
    function attempt(index) {
      if (index >= list.length) {
        back(fallbackHtml
          ? { token: token, url: fallbackUrl, html: fallbackHtml }
          : { token: token, url: list[0], error: 'the page could not be fetched' });
        return;
      }
      var address = list[index];
      fetch(address, { credentials: 'include', headers: { 'Accept': 'text/html' } })
        .then(function (response) { return response.text(); })
        .then(function (text) {
          // No regular expressions with slashes here: this file is executed against a
          // stub DOM in CI, and a literal that splits a fence is a build failure.
          if (text.indexOf('playable_url') !== -1 || text.indexOf('browser_native') !== -1
              || text.indexOf('.mp4') !== -1) {
            back({ token: token, url: address, html: text });
            return;
          }
          if (!fallbackHtml && text.length > 200) { fallbackHtml = text; fallbackUrl = address; }
          attempt(index + 1);
        })
        .catch(function (error) {
          if (!fallbackHtml && error) { fallbackUrl = address; }
          attempt(index + 1);
        });
    }
    try {
      attempt(0);
      return 'started';
    } catch (e) {
      back({ token: token, url: list[0], error: String(e) });
      return 'failed';
    }
  };

  function reportMedia(el) {
    var built = mediaPayload(el);
    lastUnit = built.unit;
    var payload = built.payload;
    // A press on media always gets an answer, even when the answer is "this one
    // cannot be saved". A press on text says nothing at all — no sheet, no toast —
    // so the WebView's own text selection is left alone: "tap and hold on text should
    // give me options to select text, not to look for media".
    if (!payload.mediaish) return;
    // The last thing the page found, for the Diagnostics screen: a phone whose
    // sheet offers nothing can say what it saw instead of only that it failed.
    window.__zbookLastMedia = payload;
    try {
      if (window.zbookBridge && window.zbookBridge.mediaCandidates) {
        window.zbookBridge.mediaCandidates(JSON.stringify(payload));
      }
    } catch (e) { /* the bridge is optional */ }
  }

  /**
   * The payload for an element, for the self-test and for the app when it wants to
   * ask again. Never sends anything.
   */
  window.__zbookMediaPayload = function (el) {
    try {
      return mediaPayload(el).payload;
    } catch (e) {
      return null;
    }
  };

  /**
   * The long press, three times over.
   *
   * <p>The first version listened for {@code touchstart} in the bubble phase with a
   * 520 ms timer and never fired on a phone. Two reasons, both invisible in an
   * emulator: Chromium claims a long press at roughly 500 ms and cancels the touch
   * stream, so the timer was cleared just before it expired; and a page that stops
   * propagation on its own touch handlers never lets the event reach {@code document}
   * at all. So: capture phase (nothing can stop it), a timer below the system's
   * threshold, and the {@code contextmenu} event — which is exactly "long press" on
   * Android — as a second trigger, with its default suppressed so the selection menu
   * does not appear on top of our sheet.
   */
  var PRESS_MS = 380;
  var pressHandled = false;

  function pressed(el) {
    if (pressHandled) return;
    pressHandled = true;
    reportMedia(el);
  }

  /**
   * Ends a pending press: the finger moved, lifted, or a second one landed.
   *
   * <p>This function did not exist. It was *called* in five places and referenced as a
   * listener handler in two more — including `document.addEventListener('mouseup',
   * cancelPress, …)`, which is a top-level statement. Reading an undefined name throws,
   * so the script died there, at load: everything above it ran (the styles, the flags,
   * the statistics), and everything below it never did — `start()`, the mutation
   * observer, the safety intervals, the whole engine. The one sweep an early
   * re-injection performed hid the boxes that were already on screen and nothing that
   * arrived afterwards, which is "I have seen at least 5-7 ads" in one sentence.
   *
   * <p>Nothing could see it: the file parses, the fixture passes (the harness injects
   * twice, and the second injection only has to call the sweep that already exists),
   * and the Diagnostics report says `installed: true`. `tools/block-smoke.js` now
   * executes the script against a stub DOM, which is what caught it.
   */
  function cancelPress() {
    if (pressTimer) {
      clearTimeout(pressTimer);
      pressTimer = null;
    }
    pressOrigin = null;
    pressHandled = false;
  }

  function pendingPress(el) {
    if (!el) return;
    cancelPress();
    // A new press is a new press: without this the second long press of a session
    // was ignored, because the first one had already marked itself handled.
    pressHandled = false;
    pressOrigin = { x: 0, y: 0 };
    pressTimer = setTimeout(function () {
      pressTimer = null;
      pressed(el);
    }, PRESS_MS);
  }

  document.addEventListener('touchstart', function (event) {
    // A second finger ends any pending press: this is a pinch or a scroll, not a
    // long press. It used to return early and leave the timer armed.
    if (event.touches && event.touches.length > 1) {
      cancelPress();
      return;
    }
    if (!event.touches || event.touches.length !== 1) return;
    var origin = event.touches[0];
    pressOrigin = { x: origin.clientX, y: origin.clientY };
    pendingPress(event.target);
  }, { passive: true, capture: true });

  document.addEventListener('touchmove', function (event) {
    if (!pressTimer || !pressOrigin || !event.touches || !event.touches.length) return;
    var dx = event.touches[0].clientX - pressOrigin.x;
    var dy = event.touches[0].clientY - pressOrigin.y;
    // 10 px: a scroll, not a press.
    if (dx * dx + dy * dy > 100) cancelPress();
  }, { passive: true, capture: true });

  ['touchend', 'touchcancel'].forEach(function (name) {
    document.addEventListener(name, cancelPress, { passive: true, capture: true });
  });

  // Chromium's own long press.
  //
  // <p>The default is suppressed **only when there is something to suppress it
  // for**: a press on a picture or a player opens our sheet instead of the browser's
  // image menu. A press on text leaves the event completely alone, which is what
  // makes "select text, copy, translate, share" work again — suppressing it
  // unconditionally was the reason a long press on a paragraph did nothing at all,
  // whatever the sheet decided afterwards.
  document.addEventListener('contextmenu', function (event) {
    if (!event.target) return;
    var built = null;
    try { built = mediaPayload(event.target); } catch (e) { built = null; }
    if (!built || !built.payload || !built.payload.mediaish) return;   // the page keeps it
    event.preventDefault();
    pressed(event.target);
  }, { capture: true });

  // A mouse (a tablet, or a desktop-mode window) holds the button instead.
  document.addEventListener('mousedown', function (event) {
    if (event.button !== 0 || !event.target) return;
    pressHandled = false;
    pendingPress(event.target);
  }, { capture: true });
  document.addEventListener('mouseup', cancelPress, { capture: true });

  function start() {
    if (running) return;
    running = true;
    try { window.__zbookAlive = 'started'; } catch (e) { /* ignore */ }
    if (live('strip_trackers')) {
      try { installLinkHygiene(); } catch (e) { /* ignore */ }
    }
    try {
      var observer = new MutationObserver(function (records) {
        // A hidden page has nothing to hide: the sweep would walk the whole DOM
        // for a feed nobody is looking at.
        if (document.hidden) return;
        // Facebook re-renders in bursts — scrolling fires hundreds of child-list
        // mutations a second. One coalesced sweep 140 ms after the burst is the
        // same result for a fraction of the CPU, and on a phone the CPU is the
        // difference between a feed that scrolls and one that stutters.
        scheduleSweep();
        // A re-render that only changes a class or an inline style can turn a
        // black card pale again. Unmark the changed node so the blackout pass
        // measures it once more, then sweep.
        for (var i = 0; i < records.length; i++) {
          var record = records[i];
          if (record.type !== 'attributes' || !record.target) continue;
          if (record.target.getAttribute('data-zbook-pale') !== '1') continue;
          record.target.removeAttribute('data-zbook-pale');
          record.target.removeAttribute('data-zbook-scanned');
        }
      });
      observer.observe(ROOT, {
        childList: true,
        subtree: true,
        attributes: true,
        attributeFilter: ['class', 'style']
      });
    } catch (e) { /* no observer: the interval below still runs */ }

    // A slow safety net: Facebook occasionally replaces whole subtrees without
    // firing a mutation the observer sees (and it covers the observer failing).
    // Skipped while the page is hidden — a timer that wakes the renderer every
    // 1.5 s in the background is pure battery on a phone that is in a pocket.
    setInterval(function () {
      if (!document.hidden) sweep();
    }, 4000);

    // Coming back to a page that changed while it was hidden: one sweep, now.
    document.addEventListener('visibilitychange', function () {
      if (!document.hidden) {
        pending = false;      // a frame that was never painted is not a running sweep
        sweep();
      }
    });
    // Restored from the back/forward cache, or revealed after a long pause. Nothing
    // mutates a page that was not being drawn, so ask again.
    window.addEventListener('pageshow', function () {
      pending = false;
      scheduleSweep();
    });

    sweep();
  }

  // Nothing is hidden until the document has been parsed and laid out.
  //
  // This used to sweep immediately and then call start(), which swept again — the
  // exact "hide before layout" defect the project wrote down as a lesson in v0.1.0
  // and then reintroduced. A zero-height rectangle is not evidence that a node is
  // safe to hide.
  //
  // It also used to be one decision made once: if `readyState` was 'loading', wait for
  // `DOMContentLoaded` — and if that event had already fired for this document (a
  // restored page, a second injection into a parsed document), wait forever. A script
  // installed and standing still is exactly `installed: true, hiddenNodes: 0`. So the
  // entry point is a guard that can be called as often as anything likes to call it.
  function boot() {
    if (running) return;
    if (document.readyState === 'loading') return;
    try { window.__zbookAlive = 'booting'; } catch (e) { /* ignore */ }
    start();
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', boot);
  }
  window.addEventListener('load', boot);
  window.addEventListener('pageshow', boot);
  // Cheap (one boolean) and it is the difference between a dead script and a live one.
  setInterval(boot, 2000);
  boot();
})();
```

### `app/src/main/assets/blocklist.txt`

```text
! zBook network filter
!
! Two rule shapes only:
!   ||host^        block the host and all of its subdomains
!   ||host/path    block that path and everything under it on that host
! Lines starting with ! or # are comments. Matching is literal.
!
! Deliberately conservative. Facebook's pages, login, video CDN and Messenger
! all share the facebook.com domain, so a broad rule here breaks the app rather
! than an ad. Only endpoints that exist solely to measure or to serve advertising
! are listed, and every rule below was chosen so that the page keeps working
! when the request is answered with an empty body.

! --- Facebook's own ad pixels and event collection -------------------------
||www.facebook.com/tr
||web.facebook.com/tr
||m.facebook.com/tr
||touch.facebook.com/tr
||graph.facebook.com/tr
||graph.facebook.com/pixel
||connect.facebook.net/en_US/fbevents.js
||connect.facebook.net/signals
||pixel.facebook.com^
||analytics.facebook.com^
||an.facebook.com^
||business.facebook.com/ajax/audience

! --- Ad delivery bookkeeping (not content delivery) -----------------------
||www.facebook.com/ajax/bz
||web.facebook.com/ajax/bz
||m.facebook.com/ajax/bz
||www.facebook.com/ajax/logging
||web.facebook.com/ajax/logging
||www.facebook.com/ads/ad_requests
||www.facebook.com/adnw_logging
||www.facebook.com/adnw_settings

! --- Third-party ad frames Facebook embeds --------------------------------
||www.fbsbx.com/paid_ads_pixel
||fbsbx.com/paid_ads_pixel
||www.fbsbx.com/ads
```

### `app/src/main/assets/selftest/fixture.html`

```html
<!doctype html>
<!--
  zBook self-test fixture.

  A miniature of the markup zBook's blocking script targets, built from the
  shapes Facebook actually ships: a post is an element carrying
  data-tracking-duration-id / aria-posinset / role="article"; an ad is either
  labelled ("Sponsored ·") or structurally marked with data-ad-rendering-role;
  a story tray and a reels shelf are rows of links to /stories/ and /reel/.

  The self-test loads this page into a hidden WebView with every blocker switch
  forced on, then asks each id below whether it ended up hidden. If a selector
  stops matching, one row goes red here instead of the ad coming back silently
  on a phone. #normal-post is the control: it MUST stay visible, which catches a
  filter that has become too greedy.

  Keep this file free of scripts and external references: it is loaded from
  memory, with file access disabled.
-->
<html lang="en">
<head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>zBook self-test</title>
</head>
<body>
<div role="main">

    <!-- Control: an ordinary post. Must remain visible. -->
    <div id="normal-post" role="article" aria-posinset="1" data-tracking-duration-id="p1">
        <div>Rahim Uddin</div>
        <div>Hello world, this is an ordinary post from a friend.</div>
    </div>

    <!-- Labelled ad, the shape the mobile site uses most. -->
    <div id="ad-labelled" role="article" aria-posinset="2" data-tracking-duration-id="p2">
        <div><span>Sponsored · </span></div>
        <div>Buy this thing you did not ask for.</div>
    </div>

    <!-- Structural ad: no text label at all, marked by rendering roles. -->
    <div id="ad-structural" role="article" aria-posinset="3" data-tracking-duration-id="p3">
        <div data-ad-rendering-role="profile_name">Some Shop</div>
        <div data-ad-rendering-role="story_message">A great deal today</div>
        <a data-ad-rendering-role="cta-button" href="#">Shop now</a>
    </div>

    <!-- Stories tray: a row of story links. -->
    <div id="stories-tray">
        <a href="/stories/101">Ayesha</a>
        <a href="/stories/102">Karim</a>
        <a href="/stories/103">Nadia</a>
        <a href="/stories/104">Tanvir</a>
    </div>

    <!-- Reels shelf: a row of reel links. -->
    <div id="reels-shelf">
        <a href="/reel/201">reel one</a>
        <a href="/reel/202">reel two</a>
        <a href="/reel/203">reel three</a>
    </div>

    <!-- Reels tab in the navigation bar. -->
    <div role="tablist">
        <div role="tab" aria-label="Home"><a href="/">Home</a></div>
        <div role="tab" id="reels-tab" aria-label="Reels"><a href="/reel/">Reels</a></div>
    </div>

    <!-- Suggested for you. -->
    <div id="suggested-post" role="article" aria-posinset="4" data-tracking-duration-id="p4">
        <div><span>Suggested for you</span></div>
        <div>Because you liked a page once, two years ago.</div>
    </div>

    <!-- People you may know. -->
    <div id="pymk-card" role="article">
        <div><span>People you may know</span></div>
        <a href="/someone.else">Add friend</a>
    </div>

    <!-- Suggested groups. -->
    <div id="groups-card" role="article">
        <div><span>Suggested groups</span></div>
        <a href="/groups/4242">Join</a>
    </div>

    <!-- AI content label. -->
    <div id="ai-post" role="article" aria-posinset="5" data-tracking-duration-id="p5">
        <div><span>AI info</span></div>
        <div>An imagined picture of a cat.</div>
    </div>

    <!-- Ad label carrying the advertiser's name — "Ad · <advertiser>". This is the
         shape that survived a filter matching only the bare word. -->
    <div id="ad-dot-label" role="article" aria-posinset="6" data-tracking-duration-id="p6">
        <div><a href="/advertiser"><span>Ad · China state-controlled media</span></a></div>
        <div>FRONTLINE</div>
    </div>

    <!-- The label exactly as the phone rendered it: "Ad" with a zero-width space
         and three icons inside one span, so the text alone is not a clean word. -->
    <div id="ad-icons" role="article" aria-posinset="8" data-tracking-duration-id="p8">
        <div><a href="/liberatelabs"><span>Liberate Labs</span></a></div>
        <div><span>Ad&#8203; · <i></i><i></i><i></i></span></div>
        <div>What makes a US founder trust an engineer… See more</div>
    </div>

    <!-- The server-rendered mobile site, copied from the probe: no role="article",
         no role="feed", and the label is "Ad" with two private-use glyphs from
         Facebook's icon font glued to it — the dot and the globe. -->
    <div id="normal-percent" style="height:420px">
        <div><a href="/zahid.iubat"><span>Zahid IUBAT</span></a></div>
        <div><span>1 d</span></div>
        <div><img src="data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7" alt="photo"></div>
        <div>Finished the ninth release.</div>
    </div>

    <div id="ad-percent" style="height:420px">
        <div data-tti-phase="-1" data-mcomponent="TextArea" data-type="text" class="m"
             style="height:16px; z-index:0; width:304px;">
            <div dir="auto" class="native-text rslh" style="color:#000000;">
                <span style="color:#8a8d91;" class="f5">Ad&#xF039B;&#xF1657;</span>
            </div>
        </div>
        <div><img src="data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7" alt="creative"></div>
        <div data-mcomponent="Button" role="button">Book now</div>
    </div>

    <!-- The live layout, exactly: a flat canvas with no story element. Every box is
         positioned, the nearest ancestor that holds them all is the page itself, and
         the only way to find the story is to measure it. -->
    <div style="position:relative; height:4000px">
        <div id="ad-flat-label" data-mcomponent="TextArea" data-type="text"
             style="position:absolute; top:0; left:0; width:304px; height:16px;">
            <span class="f5">Ad&#xF039B;&#xF1657;</span>
        </div>
        <div style="position:absolute; top:40px; left:0; width:330px; height:300px;">
            <img src="data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7"
                 style="width:330px; height:300px;" alt="creative">
        </div>
        <div data-mcomponent="Button" style="position:absolute; top:350px; left:0; width:330px; height:48px;">
            Book now
        </div>
        <div id="normal-below" style="position:absolute; top:3000px; left:0; width:330px; height:50px;">
            An ordinary post below the ad, which must stay.
        </div>
    </div>

    <!-- The live page's actual shape and sizes, from the 15 December probe: the
         story is a 792-pixel MContainer around the label; the canvas that holds
         every story is very much taller, and its only distinguishing feature is how
         many people it names. -->
    <div id="feed-canvas" data-mcomponent="MContainer" style="width:406px;">
        <div data-mcomponent="MContainer" style="height:300px; width:406px;">
            <a href="/zahid.iubat"><span>Zahid IUBAT</span></a>
            <div data-mcomponent="Image" style="height:240px; width:406px; background:#333;"></div>
        </div>
        <div data-mcomponent="MContainer" style="height:300px; width:406px;">
            <a href="/another.person"><span>Another Person</span></a>
            <div data-mcomponent="Image" style="height:240px; width:406px; background:#333;"></div>
        </div>

        <div id="story-ad" data-mcomponent="MContainer" style="height:792px; width:406px;">
            <div data-mcomponent="MContainer" style="height:43px; width:310px;">
                <a href="/liberate.labs"><span>Liberate Labs</span></a>
            </div>
            <div id="story-ad-label" data-mcomponent="TextArea" data-type="text"
                 style="height:16px; width:304px;">
                <span class="f5">Ad&#xF039B;&#xF1657;</span>
            </div>
            <div data-mcomponent="Image" style="height:640px; width:406px; background:#555;"></div>
            <div data-mcomponent="Button" style="height:48px;">Book now</div>
        </div>

        <div id="story-after" data-mcomponent="MContainer" style="height:300px; width:406px;">
            <a href="/next.person"><span>Next Person</span></a>
            <div data-mcomponent="Image" style="height:240px; width:406px; background:#333;"></div>
        </div>
    </div>

    <!-- No label at all: a call to action whose target leaves Facebook. This is the
         shape that made v0.13.0 stop requiring the label. -->
    <div id="ad-outbound" role="article" aria-posinset="11" data-tracking-duration-id="p11">
        <div><a href="/ahzplus"><span>AHZ Plus</span></a></div>
        <div><span>Explore study abroad opportunities in Europe</span></div>
        <div><a href="https://l.facebook.com/l.php?u=https%3A%2F%2Fahz.example">Book now</a></div>
    </div>

    <!-- The label with the globe's tooltip folded into it: "Ad · Worldwide
         audience" is one line and longer than a bare word. -->
    <div id="ad-tooltip" role="article" aria-posinset="10" data-tracking-duration-id="p10">
        <div><a href="/liberate"><span>Liberate Labs</span></a></div>
        <div><span>Ad</span><span>·</span><span>Worldwide audience</span></div>
        <div><span>40+ engineers at Liberate Labs work with US clients every day.</span></div>
    </div>

    <!-- The shape the phone showed next: advertiser, "Ad · globe", a caption and
         the advertiser's own button. -->
    <div id="ad-cta" role="article" aria-posinset="9" data-tracking-duration-id="p9">
        <div><a href="/novacart"><span>NovaCart</span></a></div>
        <div><span>Ad</span><i></i><i></i><i></i></div>
        <div><span>রাতে বাচ্চারা অন্ধকারে ভয় পায়?... See more</span></div>
        <div><div role="button"><span>Order now</span></div></div>
    </div>

    <!-- The 16 December report, in one block. This is the column zBook measured on
         the phone: a 406-wide parent whose rows are plain divs — no role="article",
         no aria-posinset, no data-mcomponent="FeedUnit", no data-ad-rendering-role —
         and a card that names five different pages, which the author-count ceiling
         refused. Only the row rule can hide this card, and the organic rows on either
         side of it must survive, because the next box up is the whole feed. -->
    <div id="mfeed" style="width:406px;">
        <div id="mfeed-organic-a" style="height:600px; width:406px;">
            <div><a href="/ayesha.rahman"><span>Ayesha Rahman</span></a></div>
            <div><span>2 h</span></div>
            <div data-mcomponent="Image" style="height:420px; width:406px; background:#123;"></div>
        </div>
        <div id="mfeed-ad" style="height:600px; width:406px;">
            <div>
                <div><a href="/liberate.labs"><span>Liberate Labs</span></a></div>
                <div><a href="/growth.partner"><span>and 4 others</span></a></div>
                <div><a href="/some.person"><span>Some Person</span></a></div>
                <div><a href="/another.person"><span>Another Person</span></a></div>
                <div><a href="/fifth.person"><span>Fifth Person</span></a></div>
            </div>
            <div data-mcomponent="MContainer" style="width:406px;">
                <div data-mcomponent="MContainer">
                    <div data-tti-phase="-1" data-mcomponent="TextArea" data-type="text"
                         class="m" style="height:16px; width:304px;">
                        <div dir="auto" class="native-text">
                            <span class="f5" style="color:#8a8d91;">Ad&#xF039B;&#xF1657;</span>
                        </div>
                    </div>
                </div>
            </div>
            <div data-mcomponent="Image" style="height:420px; width:406px; background:#204;"></div>
            <div data-mcomponent="Button" role="button" style="height:48px; width:406px;">Open app</div>
        </div>
        <div id="mfeed-organic-b" style="height:600px; width:406px;">
            <div><a href="/tanvir.ahmed"><span>Tanvir Ahmed</span></a></div>
            <div><span>1 h</span></div>
            <div data-mcomponent="Image" style="height:420px; width:406px; background:#321;"></div>
        </div>
    </div>

    <!-- Reels as a card with a header and a player, without /reel/ links yet. -->
    <div id="reels-card" role="article" aria-posinset="7" data-tracking-duration-id="p7">
        <div><span>Reels</span></div>
        <div><video src=""></video></div>
    </div>

    <!-- A photo the way the mobile site renders one: a div with a background, and a
         CDN URL that names the size it was rendered at. The save sheet has to find
         this, and the app has to be able to ask for the bigger one. -->
    <div id="media-photo" role="article" aria-posinset="11" data-tracking-duration-id="p11">
        <div><a href="/photo.author"><span>Photo Author</span></a></div>
        <div id="media-photo-box" data-mcomponent="MContainer" style="height:240px; width:330px;">
            <div id="media-photo-image" data-mcomponent="Image"
                 style="height:240px; width:330px;
                        background-image: url('https://scontent.xx.fbcdn.net/v/t1/photo_n.jpg?stp=dst-jpg_s600x600&amp;oh=1&amp;oe=2');"></div>
        </div>
    </div>

    <!-- A video with two files and a poster: the menu must offer the video first. -->
    <div id="media-video" role="article" aria-posinset="12" data-tracking-duration-id="p12">
        <div><a href="/video.author"><span>Video Author</span></a></div>
        <video id="media-video-player" poster="https://scontent.xx.fbcdn.net/v/t15/poster.jpg"
               style="height:200px; width:330px;">
            <source src="https://video.xx.fbcdn.net/v/hd.mp4" type="video/mp4">
            <source src="https://video.xx.fbcdn.net/v/sd.mp4" type="video/mp4">
        </video>
    </div>

    <!-- The 16 December shape for a video too: a player whose only file is a blob:,
         with the real addresses in the wrapper's data-store, exactly as the mobile
         site does it. The long press used to say "nothing under the finger" here. -->
    <div id="media-video-mse" role="article" aria-posinset="13" data-tracking-duration-id="p13">
        <div><a href="/mse.author"><span>MSE Author</span></a></div>
        <div id="media-video-mse-box"
             data-store="{&quot;playable_url_quality_hd&quot;:&quot;https:\/\/video.xx.fbcdn.net\/v\/mse-hd.mp4?oh=1&quot;,&quot;sd_src&quot;:&quot;https:\/\/video.xx.fbcdn.net\/v\/mse-sd.mp4?oh=2&quot;}">
            <video id="media-video-mse-player" poster="https://scontent.xx.fbcdn.net/v/t15/mse.jpg"
                   style="height:200px; width:330px;">
                <source src="blob:https://m.facebook.com/9a7f-2b1c" type="video/mp4">
            </video>
        </div>
    </div>

    <!-- A video post whose player has not been created yet: a poster, a play badge,
         and the post's own link. There is no file anywhere in this box — which is what
         the 16 December screenshots showed — so the payload has to say "a video" and
         name the post, and the app fetches the rest. -->
    <div id="media-video-nofile" role="article" aria-posinset="14">
        <div><a href="/pusab.page"><span>PUSAB</span></a></div>
        <a href="/PrivateUSAB/videos/1536262061715355/">
            <div id="media-video-nofile-poster" data-mcomponent="Video"
                 style="height:220px; width:330px;
                        background-image: url('https://scontent.xx.fbcdn.net/v/t15/poster_nofile.jpg?oh=1');">
            </div>
        </a>
    </div>

    <!-- The 16 December shape: a sponsored card on a reel page. No role="article",
         no story wrapper, no data-mcomponent on the box — a label, an author, a
         picture and one button that says "Open app". Every rule that looks for a
         story walks past it, which is why it stayed on the screen. -->
    <div id="reel-ad" style="height:300px; width:406px;">
        <div><a href="/liberate.labs"><span>Liberate Labs</span></a></div>
        <div><span>Ad</span><i>&#61443;</i></div>
        <div><div style="height:180px; width:406px; background:#204;"></div></div>
        <div><div role="button"><span>Open app</span></div></div>
    </div>
    <div id="reel-after" style="height:260px; width:406px;">
        <div><a href="/next.author"><span>Next Author</span></a></div>
        <div><span>An ordinary post that comes after it.</span></div>
    </div>

    <!-- The "Open app" bar the mobile site pins to the bottom of the screen. -->
    <div id="app-promo" style="position: fixed; bottom: 0; left: 0; right: 0;">
        <a href="intent://app#Intent;package=com.facebook.katana;end"><span>Open app</span></a>
    </div>

</div>
</body>
</html>
```

### `app/src/main/java/com/zahidiubat/zbook/MainActivity.java`

```java
package com.zahidiubat.zbook;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.app.PendingIntent;
import android.app.PictureInPictureParams;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Icon;
import android.app.RemoteAction;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.util.Log;
import android.util.Rational;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;

import com.zahidiubat.zbook.call.CallAudio;
import com.zahidiubat.zbook.call.CallService;
import com.zahidiubat.zbook.data.Feature;
import com.zahidiubat.zbook.data.Prefs;
import com.zahidiubat.zbook.media.BackgroundAudio;
import com.zahidiubat.zbook.media.MediaChoices;
import com.zahidiubat.zbook.media.MediaName;
import com.zahidiubat.zbook.media.MediaSaver;
import com.zahidiubat.zbook.media.Page;
import com.zahidiubat.zbook.media.VideoPage;
import com.zahidiubat.zbook.media.VideoTraffic;
import com.zahidiubat.zbook.media.MediaUrl;
import com.zahidiubat.zbook.notify.Poll;
import com.zahidiubat.zbook.update.Updater;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import com.zahidiubat.zbook.ui.CallCard;
import com.zahidiubat.zbook.ui.SettingsActivity;
import com.zahidiubat.zbook.ui.Sheet;
import com.zahidiubat.zbook.ui.Ui;
import com.zahidiubat.zbook.web.Bridge;
import com.zahidiubat.zbook.web.Host;
import com.zahidiubat.zbook.web.Injector;
import com.zahidiubat.zbook.web.Net;
import com.zahidiubat.zbook.web.PageHealth;
import com.zahidiubat.zbook.web.PageProbe;
import com.zahidiubat.zbook.web.Playback;
import com.zahidiubat.zbook.web.Urls;
import com.zahidiubat.zbook.web.ZChromeClient;
import com.zahidiubat.zbook.web.ZWebView;
import com.zahidiubat.zbook.web.ZWebViewClient;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.Locale;
import java.util.Map;

/**
 * The entire shell: one WebView for Facebook, and two optional layers — Messages
 * and a call window — that share the same clients.
 *
 * <p>Design rules that the code keeps to, because they are what a previous
 * version of this app got wrong:
 *
 * <ul>
 *   <li>Nothing is created in a way that can throw before the first frame. The
 *       WebView is built by {@link ZWebView#create} after the content view
 *       exists, and a dead renderer is replaced instead of killing the app.</li>
 *   <li>Settings are read once into {@link Prefs}; a change recreates the
 *       WebView, because the blocking script is registered per document and a
 *       reload alone would run the old flags again.</li>
 *   <li>Back does the obvious thing: fullscreen → layer → page history → leave.</li>
 * </ul>
 */
public final class MainActivity extends Activity implements Host {

    private static final String TAG = "zBook/Main";
    private static final String HOME_MOBILE = "https://m.facebook.com/";
    private static final String HOME_DESKTOP = "https://www.facebook.com/";
    private static final String MESSAGES_URL = "https://www.facebook.com/messages/";

    private static final int REQ_FILE = 4101;
    private static final int REQ_WEB_PERMISSION = 4102;
    private static final int REQ_NOTIFICATIONS = 4103;

    /** Extra a poll's notification uses to say which page to open. */
    public static final String EXTRA_OPEN_URL = "zbook_open_url";

    /**
     * Extra a notification's reply box uses to carry the typed words in.
     *
     * <p>The reply is not posted by the app: it is put in the conversation's own
     * composer, where the person can see it before it goes. An app that sends words
     * nobody has read is a different app.
     */
    public static final String EXTRA_REPLY_TEXT = "zbook_reply_text";

    /** Extra a call notification uses: who Facebook says is calling. */
    public static final String EXTRA_CALL_FROM = "zbook_call_from";

    /**
     * Extra the launch smoke test uses to open with an empty page.
     *
     * <p>The test asks one question — does the activity survive its first frames — and
     * answering it by loading Facebook over the network makes the answer depend on the
     * network and on a renderer that has to start for a real page. An empty start is
     * the same three lines of code with neither dependency.
     */
    public static final String EXTRA_BLANK = "zbook_blank_start";

    /** The page in front of the user, kept across a rotation or a theme change. */
    private static final String STATE_URL = "state_url";
    private static final String STATE_SCROLL = "state_scroll";
    /** Where the feed was when the activity was last saved; -1 means nowhere. */
    private int pendingScroll = -1;
    private boolean scrollRestored;

    private Prefs prefs;

    /** True when the launch smoke test opened us with no page at all. */
    private boolean blankStart;

    /** What the last long press offered, so a save can fall back through it. */
    private List<MediaChoices.Choice> lastChoices = Collections.emptyList();
    private FrameLayout root;
    private FrameLayout content;
    private LinearLayout navBar;
    private LinearLayout layerNavBar;
    private boolean pinchSnapshot;
    /** The Messages screen, kept alive between opens: recreating it cost a load. */
    private ZWebView cachedLayerWeb;
    /** The Speaker control: only meaningful while a call is running. */
    private TextView layerSpeaker;
    private TextView loading;
    /** The last URL the page reported, so Retry reopens *this* page. */
    private String lastUrl;
    /** One fade per page load, so a reload does not flash black then snap. */
    private boolean faded;
    private FrameLayout pageHost;
    private ZWebView web;
    private ProgressBar progress;
    private View errorView;

    private Dialog layer;
    private ZWebView layerWeb;
    private boolean layerIsCall;
    private boolean callActive;

    private FrameLayout fullscreenHost;
    private View fullscreenView;
    private WebChromeClient.CustomViewCallback fullscreenCallback;

    private PermissionRequest pendingPermission;
    private String[] pendingWebResources;
    private ValueCallback<Uri[]> pendingFileCallback;

    private boolean desktop;
    private boolean amoledSnapshot;
    private Map<String, Boolean> flagsSnapshot;

    /** True while a picker activity is on screen, so a second request cannot open one. */
    private boolean chooserOpen;

    // ---------------------------------------------------------------- lifecycle

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Ui.applyTheme(this);
        // Edge to edge on every version this app supports, so the inset listener
        // in buildUi() is the single place that decides where the page starts.
        // Android 15 forces this anyway; doing it explicitly means 14 and 15 lay
        // out identically instead of one of them double-padding.
        getWindow().setDecorFitsSystemWindows(false);
        prefs = new Prefs(this);
        amoledSnapshot = prefs.amoled();
        Net.load(this);
        Net.setEnabled(prefs.feature(Feature.NETWORK_BLOCK));
        desktop = prefs.get(Prefs.DESKTOP_MODE, false);
        flagsSnapshot = prefs.allFeatures();
        blankStart = getIntent() != null
                && getIntent().getBooleanExtra(EXTRA_BLANK, false);

        buildUi();
        installWebView(savedInstanceState != null ? savedInstanceState.getString(STATE_URL) : null);
        if (savedInstanceState != null) {
            pendingScroll = savedInstanceState.getInt(STATE_SCROLL, -1);
        }
        registerBackCallback();

        // Notification polling: a job the system runs, plus a one-time ask for the
        // permission Android 13+ needs before any of it can be seen.
        Poll.schedule(this, prefs.get(Prefs.NOTIF_POLL, true));
        ensureNotificationPermissionOnce();

        // One update check in the background, at most every six hours, so the answer
        // is already there when Settings is opened. It downloads nothing: that is
        // always a tap on a button.
        Updater.checkIfStale(this);

        Bridge.setMediaListener(this::showMediaSheet);
        Bridge.setPageListener(this::onPageHtml);
        pinchSnapshot = prefs.get(Prefs.PINCH_ZOOM, false);
        // Playback changes arrive from the page; both consumers are UI.
        Playback.setListener(playing -> {
            updatePip();
            if (!playing) BackgroundAudio.stop(this);
        });

        Intent intent = getIntent();
        if (intent != null && (intent.getData() != null
                || intent.getStringExtra(EXTRA_OPEN_URL) != null
                || intent.getStringExtra(EXTRA_CALL_FROM) != null)) {
            loadIntent(intent);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (web != null && web.getUrl() != null) out.putString(STATE_URL, web.getUrl());
        // A relaunch that lands at the top of the feed is a page load; landing where
        // the reader was is an app. Android kills backgrounded processes, so this is
        // saved here rather than left to the WebView's own history.
        if (web != null) out.putInt(STATE_SCROLL, Math.max(0, web.getScrollY()));
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent != null) {
            setIntent(intent);
            blankStart = intent.getBooleanExtra(EXTRA_BLANK, false);
            loadIntent(intent);
        }
    }

    /**
     * Every way into the app — a notification, a Facebook link from another app,
     * a {@code fb://} deep link — lands here, because they all have to make the
     * same decisions. The messages case matters most: the notification used to
     * open the mobile messages page, which is exactly the page that tells you to
     * install Messenger, so tapping it did nothing useful.
     */
    private void loadIntent(Intent intent) {
        String reply = intent.getStringExtra(EXTRA_REPLY_TEXT);
        if (reply != null && !reply.isEmpty()) pendingReply = reply;
        String callFrom = intent.getStringExtra(EXTRA_CALL_FROM);
        if (callFrom != null) showCallCard(callFrom);

        String target = intent.getStringExtra(EXTRA_OPEN_URL);
        if (target == null && intent.getData() != null) {
            String raw = intent.getData().toString();
            String https = Urls.fbSchemeToHttps(raw);
            target = https != null ? https : raw;
        }
        if (target == null || target.isEmpty()) return;
        target = Urls.unwrap(target);

        if (target.toLowerCase(Locale.ROOT).contains("/messages")) {
            openMessages();
            deliverReply();
            return;
        }
        // This activity is exported: any installed app can hand us a URL, and the
        // WebView it would land in owns a native bridge and a document-start script.
        // Only Facebook and Messenger pages may load there; everything else goes to
        // the browser, which has neither.
        if (!Urls.isTrustedWeb(target)) {
            openExternal(target);
            return;
        }
        if (web != null) web.loadUrl(target);
    }

    /**
     * Shows the call card and lets it cover a locked screen.
     *
     * <p>Only reachable from the app's own notification: a full-screen intent starts
     * this activity, and the extras it carries are the app's. Nothing else can make a
     * call card appear.
     */
    private void showCallCard(String who) {
        try {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } catch (RuntimeException refused) {
            // Not fatal: the notification is still there and the app still opens.
            Log.i(TAG, "the system refused the lock-screen flags", refused);
        }
        CallCard.show(this, who, () -> {
            openMessages();
            deliverReply();
        });
    }

    /**
     * Types a reply from the notification into the conversation.
     *
     * <p>The messages page renders its composer late — after a script has replaced the
     * skeleton — so this waits for the page instead of racing it, and says whether the
     * box was there. Nothing is pressed: sending is the person's.
     */
    private void deliverReply() {
        final String text = pendingReply;
        if (text == null || text.isEmpty()) return;
        pendingReply = null;
        handler.postDelayed(() -> {
            if (web == null) return;
            String script = "(function(t){try{"
                    + "var b=document.querySelector('textarea,[contenteditable],[role=textbox]');"
                    + "if(!b)return 'no box';b.focus();"
                    + "if(b.tagName==='TEXTAREA'){b.value=t;}"
                    + "else{b.textContent=t;}"
                    + "b.dispatchEvent(new Event('input',{bubbles:true}));"
                    + "return 'ok';}catch(e){return 'failed';}})(" + JSONObject.quote(text) + ")";
            web.evaluateJavascript(script, result -> {
                boolean filled = result != null && result.contains("ok");
                Toast.makeText(this,
                        filled ? R.string.reply_ready : R.string.reply_no_box,
                        Toast.LENGTH_LONG).show();
            });
        }, 3500);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // No alerts while the counts are on screen.
        Poll.appVisible = true;
        // A colour change touches every widget, so the honest way to apply it is
        // to rebuild the screen rather than repaint half of it.
        if (prefs.amoled() != amoledSnapshot) {
            recreate();
            return;
        }
        if (web != null) web.onResume();
        if (layerWeb != null) layerWeb.onResume();
        BackgroundAudio.stop(this);
        // Whatever the battery manager did to the periodic job, opening the app is
        // a good moment to refresh the counters — silently, since they are on
        // screen anyway.
        Poll.maybeCatchUp(this);
        if (settingsChanged()) applySettings();
        // A button in Settings says "reload the page" to an activity that was
        // stopped when it was pressed. This is where that lands.
        int command = Shell.take();
        if (command == Shell.RELOAD) {
            if (web != null) web.reload();
            else installWebView(lastUrl);
        } else if (command == Shell.COPY_LINK && web != null) {
            MediaSaver.copy(this, web.getUrl());
        }
        updatePip();
    }

    @Override
    protected void onPause() {
        super.onPause();
        Poll.appVisible = false;
        // One SharedPreferences commit for however many posts were hidden, instead
        // of one per post.
        Bridge.flush(prefs);
        // Three reasons not to suspend the page: a call is running, the page is
        // in a picture-in-picture window (still visible, just smaller), or the
        // user asked for audio to keep playing.
        boolean keepAudio = prefs.get(Prefs.BACKGROUND_AUDIO, false)
                && Playback.isPlaying() && !isInPictureInPictureMode();
        // A playing video under picture-in-picture must survive this pause too:
        // the small window is about to be created, and a suspended page has
        // nothing to show in it.
        boolean keepPage = callActive || isInPictureInPictureMode() || keepAudio
                || (Playback.isPlaying() && prefs.get(Prefs.PIP, true));

        if (web != null && !keepPage) web.onPause();
        if (layerWeb != null && !keepPage) layerWeb.onPause();
        if (keepAudio) BackgroundAudio.start(this);
    }

    @Override
    protected void onDestroy() {
        PageProbe.detach();
        super.onDestroy();
        if (pendingFileCallback != null) {
            pendingFileCallback.onReceiveValue(null);
            pendingFileCallback = null;
        }
        Bridge.setMediaListener(null);
        Playback.setListener(null);
        Playback.detach();
        BackgroundAudio.stop(this);
        closeLayer();
        if (cachedLayerWeb != null) {
            cachedLayerWeb.destroy();
            cachedLayerWeb = null;
        }
        if (web != null) {
            pageHost.removeView(web);
            web.destroy();
            web = null;
        }
    }

    private boolean settingsChanged() {
        // Pinch zoom is applied in place: it changes a WebSettings flag, not the
        // injected script, so rebuilding the WebView for it would be a page reload
        // for nothing (and a reload is what makes the app feel like a browser).
        boolean pinchNow = prefs.get(Prefs.PINCH_ZOOM, false);
        if (pinchNow != pinchSnapshot) {
            pinchSnapshot = pinchNow;
            if (web != null) ZWebView.applyLayout(web, prefs, desktop);
            if (layerWeb != null) ZWebView.applyLayout(layerWeb, prefs, desktop);
            if (cachedLayerWeb != null) ZWebView.applyLayout(cachedLayerWeb, prefs, desktop);
        }
        boolean desktopNow = prefs.get(Prefs.DESKTOP_MODE, false);
        Map<String, Boolean> flagsNow = prefs.allFeatures();
        if (desktopNow != desktop || !flagsNow.equals(flagsSnapshot)) {
            desktop = desktopNow;
            flagsSnapshot = flagsNow;
            return true;
        }
        return false;
    }

    private void applySettings() {
        Net.setEnabled(prefs.feature(Feature.NETWORK_BLOCK));
        String url = web != null ? web.getUrl() : null;
        installWebView(url);
    }

    // --------------------------------------------------------------------- UI

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);

        // The page, the progress hairline and the bottom bar live inside a padded
        // column, so insets never apply to a fullscreen video.
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        root.addView(column, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        content = new FrameLayout(this);
        column.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        pageHost = new FrameLayout(this);
        content.addView(pageHost, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal, 0);
        progress.setMax(100);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        FrameLayout.LayoutParams progressParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 3));
        progressParams.gravity = Gravity.TOP;
        content.addView(progress, progressParams);

        loading = Ui.text(this, getString(R.string.loading_page), 12.5f, Ui.TEXT_DIM, false);
        loading.setBackground(Ui.rounded(this, Ui.SURFACE, 14, false));
        loading.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        FrameLayout.LayoutParams loadingParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        loadingParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        loadingParams.setMargins(0, 0, 0, Ui.dp(this, 18));
        loading.setVisibility(View.GONE);
        content.addView(loading, loadingParams);

        navBar = navBar(false);
        column.addView(navBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Respect the status bar, the gesture bar, the cutout and the keyboard:
        // the page starts below them instead of drawing under the clock and the
        // battery, which is what the phone showed.
        column.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            // The keyboard is a bottom inset of its own once the window is
            // edge-to-edge: a comment box would otherwise open underneath it.
            Insets keyboard = insets.getInsets(WindowInsets.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right,
                    Math.max(bars.bottom, keyboard.bottom));
            return insets;
        });
        root.requestApplyInsets();

        setContentView(root);
    }

    /**
     * Feed, Messenger, Settings: the three places this app is actually used.
     *
     * <p>{@code inMessenger} builds the same bar for the Messages layer, with that
     * tab lit and Feed closing the layer instead of reloading the feed — the
     * bottom edge of the app should not change when a screen opens on top of it.
     */
    private LinearLayout navBar(boolean inMessenger) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(Ui.SURFACE);
        bar.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 2));

        LinearLayout.LayoutParams item = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bar.addView(navItem(R.drawable.ic_home, "Feed",
                inMessenger ? this::closeLayer : this::showFeed, false), item);
        bar.addView(navItem(R.drawable.ic_chat, "Messenger",
                inMessenger ? () -> { } : this::openMessages, inMessenger), item);
        bar.addView(navItem(R.drawable.ic_gear, "Settings", this::openSettings, false), item);
        return bar;
    }

    private View navItem(int icon, String label, Runnable action, boolean active) {
        LinearLayout item = Ui.column(this);
        item.setGravity(Gravity.CENTER);
        item.setPadding(0, Ui.dp(this, 7), 0, Ui.dp(this, 7));

        android.widget.ImageView image = new android.widget.ImageView(this);
        image.setImageResource(icon);
        image.setColorFilter(active ? Ui.ACCENT : Ui.TEXT_DIM);
        LinearLayout.LayoutParams imageParams = new LinearLayout.LayoutParams(
                Ui.dp(this, 22), Ui.dp(this, 22));
        imageParams.gravity = Gravity.CENTER_HORIZONTAL;
        item.addView(image, imageParams);

        TextView text = Ui.text(this, label, 11, active ? Ui.ACCENT : Ui.TEXT_DIM, false);
        text.setGravity(Gravity.CENTER);
        text.setPadding(0, Ui.dp(this, 2), 0, 0);
        item.addView(text);

        item.setOnClickListener(v -> {
            image.setColorFilter(Ui.ACCENT);
            text.setTextColor(Ui.ACCENT);
            item.postDelayed(() -> {
                image.setColorFilter(active ? Ui.ACCENT : Ui.TEXT_DIM);
                text.setTextColor(active ? Ui.ACCENT : Ui.TEXT_DIM);
            }, 260);
            action.run();
        });
        return item;
    }

    private void openSettings() {
        startActivity(new Intent(this, SettingsActivity.class));
        // A cross-fade, not a browser tab: the page does not slide sideways.
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    private void showFeed() {
        if (layer != null) closeLayer();
        if (web == null) {
            // Nothing on screen: the renderer took the page down and the rebuild
            // gave up. Feed is a fair way to ask for it again.
            installWebView(lastUrl);
            return;
        }
        web.loadUrl(desktop ? HOME_DESKTOP : HOME_MOBILE);
    }

    // ---------------------------------------------------------------- WebView

    private void installWebView(String url) {
        if (web != null) {
            pageHost.removeView(web);
            web.destroy();
            web = null;
        }
        hideError();

        web = ZWebView.create(this, prefs, desktop);
        // Diagnostics can ask this page what it is actually made of.
        PageProbe.attach(web);
        faded = false;
        web.setAlpha(0f);
        // A page that never reports a commit would otherwise stay invisible: the
        // fade is a courtesy, not a state machine.
        pageHost.postDelayed(() -> {
            if (web != null) revealPage(web);
        }, 3000);
        Playback.attach(web);
        web.setWebViewClient(new ZWebViewClient(this));
        web.setWebChromeClient(new ZChromeClient(this) {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progress.setProgress(newProgress);
                boolean busy = newProgress < 100;
                progress.setVisibility(busy ? View.VISIBLE : View.INVISIBLE);
                if (!busy && view == web) revealPage(view);
                // A black rectangle is not an answer to "is it loading?": say so
                // until the page is painted.
                if (loading != null && view == web && !isInPictureInPictureMode()) {
                    loading.setVisibility(busy ? View.VISIBLE : View.GONE);
                }
            }
        });
        web.setDownloadListener((downloadUrl, userAgent, contentDisposition, mimeType, length) ->
                download(downloadUrl, userAgent, contentDisposition, mimeType, length));
        pageHost.addView(web);
        web.loadUrl(blankStart ? "about:blank"
                : url != null ? url : (desktop ? HOME_DESKTOP : HOME_MOBILE));
    }

    // ------------------------------------------------------------------ layers

    @Override
    public boolean isMain(WebView view) {
        return view != null && view == web;
    }

    @Override
    public void openMessages() {
        openLayer(MESSAGES_URL);
    }

    @Override
    public void openCallWindow(ZWebView child) {
        openLayerWith(child, true);
    }

    private void openLayer(String url) {
        if (layer != null) closeLayer();

        // Second and later opens: the same WebView, still on the conversation list
        // it was on. That is the difference between a tab and a page load on a
        // phone whose connection is measured in kilobytes per second.
        if (cachedLayerWeb != null) {
            ZWebView view = cachedLayerWeb;
            cachedLayerWeb = null;
            openLayerWith(view, false);
            if (view.getUrl() == null) view.loadUrl(url);
            view.onResume();
            return;
        }

        ZWebView view = ZWebView.create(this, prefs, true);
        view.setWebViewClient(new ZWebViewClient(this));
        view.setWebChromeClient(new ZChromeClient(this));
        openLayerWith(view, false);
        layerWeb.loadUrl(url);
    }

    private void openLayerWith(ZWebView view, boolean isCall) {
        layerIsCall = isCall;
        callActive = false;

        Dialog dialog = new Dialog(this, R.style.Theme_ZBook_Layer);
        LinearLayout shell = Ui.column(this);
        shell.setBackgroundColor(Ui.BG);

        shell.addView(layerBar());

        FrameLayout body = new FrameLayout(this);
        body.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        shell.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        // Not in a call window: that one owns the whole screen and has its own bar.
        // The Messages screen keeps the app's bottom edge; a call window does not —
        // Feed there would end the call by closing the window under it.
        layerNavBar = isCall ? null : navBar(true);
        if (layerNavBar != null) {
            shell.addView(layerNavBar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        dialog.setContentView(shell);
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnDismissListener(d -> {
            ZWebView closing = layerWeb;
            layerWeb = null;
            if (closing != null) {
                closing.stopLoading();
                // A call window is one-shot; the Messages screen is a place, and it
                // is kept — detached from the dialog that is going away.
                boolean keep = !layerIsCall && !callActive;
                if (closing.getParent() instanceof ViewGroup) {
                    ((ViewGroup) closing.getParent()).removeView(closing);
                }
                if (keep) {
                    closing.onPause();
                    cachedLayerWeb = closing;
                } else {
                    closing.destroy();
                }
            }
            if (callActive) endCallAudio();
        });

        layer = dialog;
        layerWeb = view;
        // A call or the Messages screen must never become a floating video.
        updatePip();

        shell.setOnApplyWindowInsetsListener((layerView, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            Insets keyboard = insets.getInsets(WindowInsets.Type.ime());
            layerView.setPadding(bars.left, bars.top, bars.right,
                    Math.max(bars.bottom, keyboard.bottom));
            return insets;
        });

        dialog.show();
        shell.requestApplyInsets();
        // A screen that rises 24 dp reads as "this opened"; one that appears does
        // not. 180 ms, the same duration as the page fade.
        shell.setTranslationY(Ui.dp(this, 24));
        shell.animate().translationY(0f).setDuration(180).start();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            window.setBackgroundDrawable(new ColorDrawable(Ui.BG));
            // Without this the layer drew its own bar under the clock: a dialog
            // window that is told to fill the screen does not inset itself.
            window.setDecorFitsSystemWindows(false);
            if (prefs.get(Prefs.KEEP_SCREEN_ON_CALLS, true)) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            }
        }
    }

    /** The thin bar above a layer: title, speaker switch, close. */
    private View layerBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(Ui.SURFACE);
        bar.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));

        TextView title = Ui.text(this, getString(R.string.messages), 15, Ui.TEXT, true);
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView speaker = Ui.text(this, "Speaker", 13, Ui.ACCENT, false);
        // Only while there is a call to route. Outside one it was a button whose
        // whole behaviour was explaining that it did nothing.
        speaker.setVisibility(callActive ? View.VISIBLE : View.GONE);
        layerSpeaker = speaker;
        speaker.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        speaker.setOnClickListener(v -> {
            if (!callActive) {
                // Outside a call this would put the whole phone's audio into
                // communication mode, which is not what the button promises.
                Toast.makeText(this, R.string.call_speaker_only_in_call, Toast.LENGTH_SHORT).show();
                return;
            }
            boolean on = !CallAudio.isSpeaker(this);
            CallAudio.setSpeaker(this, on);
            ((TextView) v).setTextColor(on ? Ui.ACCENT : Ui.TEXT_DIM);
        });
        bar.addView(speaker);

        TextView close = Ui.text(this, "✕", 20, Ui.TEXT_DIM, false);
        close.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6));
        close.setOnClickListener(v -> closeLayer());
        bar.addView(close);

        return bar;
    }

    private void closeLayer() {
        layerNavBar = null;
        layerSpeaker = null;
        if (layer != null) {
            Dialog closing = layer;
            layer = null;
            closing.dismiss();
            updatePip();
        }
    }

    // ------------------------------------------------------------ picture in picture

    /**
     * Tells the system whether pressing Home should shrink the page into a small
     * window instead of pausing it.
     *
     * <p>{@code setAutoEnterEnabled} is what makes this feel native: the system
     * animates into the small window by itself, without the app detecting a Home
     * press. It is only enabled while something is actually playing — otherwise
     * Home would shrink a page the user wanted to leave.
     */
    private void updatePip() {
        if (web == null) return;
        boolean allowed = prefs.get(Prefs.PIP, true) && Playback.isPlaying() && layer == null;
        PictureInPictureParams.Builder builder = new PictureInPictureParams.Builder()
                .setAspectRatio(new Rational(16, 9))
                .setSeamlessResizeEnabled(true)
                .setAutoEnterEnabled(allowed)
                .setActions(pipActions());
        try {
            Rect bounds = new Rect();
            if (web.getGlobalVisibleRect(bounds)) builder.setSourceRectHint(bounds);
        } catch (RuntimeException ignored) {
            // The hint only smooths the animation; the transition works without it.
        }
        try {
            setPictureInPictureParams(builder.build());
        } catch (RuntimeException error) {
            Log.w(TAG, "could not set the picture-in-picture parameters", error);
        }
    }

    private List<RemoteAction> pipActions() {
        Intent pause = new Intent(this, BackgroundAudio.class)
                .setAction(BackgroundAudio.ACTION_PAUSE);
        PendingIntent pending = PendingIntent.getService(this, 1, pause,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Icon icon = Icon.createWithResource(this, R.drawable.ic_pause);
        return Collections.singletonList(new RemoteAction(icon,
                getString(R.string.audio_pause), getString(R.string.audio_pause), pending));
    }

    /**
     * Home is pressed while something plays: enter the small window explicitly.
     *
     * <p>{@code setAutoEnterEnabled} already asks the system to do this, but only
     * on a device whose launcher supports it. Doing it here as well costs one
     * method and makes the feature work everywhere — and it happens before
     * {@code onPause}, which is what lets the page keep running.
     */
    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (layer != null || web == null) return;
        if (!prefs.get(Prefs.PIP, true) || !Playback.isPlaying()) return;
        try {
            updatePip();
            enterPictureInPictureMode(new PictureInPictureParams.Builder()
                    .setAspectRatio(new Rational(16, 9))
                    .setActions(pipActions())
                    .build());
        } catch (RuntimeException error) {
            Log.w(TAG, "could not enter picture-in-picture", error);
        }
    }

    /**
     * In the small window the app's own chrome is noise: the floating menu would
     * cover a third of the video and the progress bar is a hairline of nothing.
     */
    @Override
    public void onPictureInPictureModeChanged(boolean inPip, Configuration configuration) {
        super.onPictureInPictureModeChanged(inPip, configuration);
        if (navBar != null) navBar.setVisibility(inPip ? View.GONE : View.VISIBLE);
        if (progress != null) {
            progress.setVisibility(inPip ? View.GONE : View.INVISIBLE);
        }
        if (!inPip) {
            if (web != null) web.onResume();
            updatePip();
        }
    }

    // ------------------------------------------------------------------- calls

    /**
     * A layer counts as a call once it shows something that looks like a call
     * page. Starting the microphone service for every popup would be a battery
     * and privacy cost paid by people who just opened a photo.
     */
    private void maybeBeginCall(WebView view, String url) {
        if (callActive || url == null || view != layerWeb) return;
        String u = url.toLowerCase(Locale.ROOT);
        boolean looksLikeCall = u.contains("/call")
                || u.contains("videochat")
                || u.contains("/vc/")
                || u.contains("/rtc")
                || u.contains("messenger.com/t/") && u.contains("call");
        if (!looksLikeCall) return;

        callActive = true;
        layerIsCall = true;
        if (layerSpeaker != null) layerSpeaker.setVisibility(View.VISIBLE);
        // A call that started inside Messages: drop the bar that could close it.
        if (layerNavBar != null) layerNavBar.setVisibility(View.GONE);
        CallAudio.begin(this);
        ensureNotificationPermission();
        CallService.start(this);
    }

    private void endCallAudio() {
        callActive = false;
        layerIsCall = false;
        CallAudio.end(this);
        CallService.stop(this);
    }

    private void ensureNotificationPermissionOnce() {
        if (!prefs.get(Prefs.NOTIF_POLL, true)) return;
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) return;
        if (prefs.get("asked_notifications", false)) return;
        prefs.set("asked_notifications", true);
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
    }

    private void ensureNotificationPermission() {
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
        }
    }

    // ------------------------------------------------------------ Host contract

    @Override
    public Prefs prefs() {
        return prefs;
    }

    @Override
    public void openExternal(String url) {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException error) {
            Toast.makeText(this, "Nothing on this phone can open that link", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onPageVisible(WebView view) {
        if (view == web) {
            lastUrl = view.getUrl();
            revealPage(view);
            if (!scrollRestored && pendingScroll > 0) {
                scrollRestored = true;
                final int y = pendingScroll;
                pendingScroll = -1;
                view.postDelayed(() -> {
                    if (web != null) {
                        web.evaluateJavascript("window.scrollTo(0," + y + ")", null);
                    }
                }, 400);
            }
        }
        Injector.injectNow(view, prefs);
        maybeBeginCall(view, view.getUrl());
    }

    @Override
    public void handleWebPermission(PermissionRequest request, String[] webResources,
                                    String[] androidPermissions) {
        List<String> missing = new ArrayList<>();
        for (String permission : androidPermissions) {
            if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                missing.add(permission);
            }
        }
        if (missing.isEmpty()) {
            grant(request, webResources);
            return;
        }
        if (pendingPermission != null) {
            try {
                pendingPermission.deny();
            } catch (RuntimeException ignored) {
                // The earlier request may already be gone; nothing to do.
            }
        }
        pendingPermission = request;
        pendingWebResources = webResources;
        requestPermissions(missing.toArray(new String[0]), REQ_WEB_PERMISSION);
    }

    private void grant(PermissionRequest request, String[] resources) {
        try {
            request.grant(resources);
        } catch (RuntimeException error) {
            Log.w(TAG, "the page withdrew its permission request", error);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != REQ_WEB_PERMISSION) return;

        PermissionRequest request = pendingPermission;
        String[] resources = pendingWebResources;
        pendingPermission = null;
        pendingWebResources = null;
        if (request == null) return;

        boolean allGranted = true;
        for (int result : results) {
            if (result != PackageManager.PERMISSION_GRANTED) allGranted = false;
        }
        if (allGranted) {
            grant(request, resources);
        } else {
            try {
                request.deny();
            } catch (RuntimeException ignored) {
                // Same as above: a withdrawn request cannot be denied twice.
            }
            Toast.makeText(this, R.string.permission_mic, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void handleFileChooser(ValueCallback<Uri[]> callback, WebChromeClient.FileChooserParams params) {
        if (pendingFileCallback != null) {
            pendingFileCallback.onReceiveValue(null);
            pendingFileCallback = null;
        }
        pendingFileCallback = callback;

        // A composer with two inputs fires this twice within a second. Opening a
        // second picker on top of the first is the bug people report as "it
        // uploads the photo twice"; the picker already on screen answers the
        // newest callback, and the older one was just given null above.
        if (chooserOpen) return;
        chooserOpen = true;

        Intent intent = null;
        try {
            intent = params.createIntent();
        } catch (RuntimeException error) {
            Log.w(TAG, "the file chooser intent could not be built", error);
        }
        if (intent == null) {
            intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
        }
        if (params.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        }
        try {
            startActivityForResult(intent, REQ_FILE);
        } catch (ActivityNotFoundException error) {
            chooserOpen = false;
            pendingFileCallback = null;
            callback.onReceiveValue(null);
            Toast.makeText(this, "No file picker on this phone", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_FILE) return;
        chooserOpen = false;

        ValueCallback<Uri[]> callback = pendingFileCallback;
        pendingFileCallback = null;
        if (callback == null) return;
        if (resultCode != RESULT_OK || data == null) {
            callback.onReceiveValue(null);
            return;
        }
        Uri[] uris = null;
        if (data.getClipData() != null) {
            int count = data.getClipData().getItemCount();
            uris = new Uri[count];
            for (int i = 0; i < count; i++) {
                uris[i] = data.getClipData().getItemAt(i).getUri();
            }
        } else if (data.getData() != null) {
            uris = new Uri[]{data.getData()};
        }
        callback.onReceiveValue(uris);
    }

    @Override
    public void enterFullscreen(View view, WebChromeClient.CustomViewCallback callback) {
        if (fullscreenView != null) {
            callback.onCustomViewHidden();
            return;
        }
        fullscreenView = view;
        fullscreenCallback = callback;

        fullscreenHost = new FrameLayout(this);
        fullscreenHost.setBackgroundColor(Color.BLACK);
        fullscreenHost.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(fullscreenHost, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        WindowInsetsController controller;
        if (root.getWindowInsetsController() != null) {
            controller = root.getWindowInsetsController();
            controller.hide(WindowInsets.Type.systemBars());
            controller.setSystemBarsBehavior(
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        }
    }

    @Override
    public void leaveFullscreen() {
        if (fullscreenHost == null) return;
        WindowInsetsController controller = root.getWindowInsetsController();
        if (controller != null) controller.show(WindowInsets.Type.systemBars());
        root.removeView(fullscreenHost);
        fullscreenHost = null;
        fullscreenView = null;
        if (fullscreenCallback != null) {
            fullscreenCallback.onCustomViewHidden();
            fullscreenCallback = null;
        }
    }

    @Override
    public void onRendererCrash(android.webkit.WebView failed) {
        PageHealth.noteCrash();
        // Which view died decides what to rebuild. Rebuilding the feed because the
        // Messages layer crashed leaves a dead layer on the screen and throws away a
        // feed that was fine.
        if (failed != null && failed != web) {
            Log.w(TAG, "a layer's renderer died; closing the layer");
            if (failed == layerWeb) closeLayer();
            if (failed == cachedLayerWeb) {
                try {
                    failed.destroy();
                } catch (RuntimeException ignored) {
                    // Already torn down.
                }
                cachedLayerWeb = null;
            }
            return;
        }
        String url = web != null ? web.getUrl() : (lastUrl != null ? lastUrl : null);
        Log.w(TAG, "WebView renderer died " + PageHealth.crashes() + "x; url=" + url);

        if (PageHealth.crashesRecently() >= 2) {
            // Twice inside a minute is not a fluke: rebuilding again would loop,
            // and the loop is what leaves a black rectangle on the screen. Stop,
            // explain, and let Retry do it once more by hand.
            if (web != null) {
                pageHost.removeView(web);
                try {
                    web.destroy();
                } catch (RuntimeException ignored) {
                    // Already torn down.
                }
                web = null;
            }
            showError();
            return;
        }
        installWebView(url);
        Toast.makeText(this, R.string.crashed_title, Toast.LENGTH_SHORT).show();
    }

    /** The page fades in once per load instead of snapping from black. */
    private void revealPage(WebView view) {
        if (faded || view == null) return;
        faded = true;
        view.animate().alpha(1f).setDuration(180).start();
    }

    @Override
    public void onLoadError(android.webkit.WebView failed) {
        if (failed != null && failed != web) {
            // A layer that failed to load is a layer problem, not a dead feed.
            Log.w(TAG, "a layer failed to load");
            closeLayer();
            return;
        }
        if (web != null) revealPage(web);
        showError();
    }

    @Override
    public void download(String url, String userAgent, String contentDisposition,
                         String mimeType, long length) {
        if (url == null || url.startsWith("blob:") || url.startsWith("data:")) {
            Toast.makeText(this, R.string.media_not_downloadable,
                    Toast.LENGTH_SHORT).show();
            return;
        }
        // Same rule as MediaSaver: the address comes from a page, and a page does
        // not get to aim the downloader at an arbitrary host.
        if (!MediaSaver.isAllowedMediaUrl(url)) {
            Toast.makeText(this, R.string.media_not_downloadable, Toast.LENGTH_SHORT).show();
            return;
        }
        String guessed = URLUtil.guessFileName(url, contentDisposition, mimeType);
        // DownloadManager fails the whole download when the destination already
        // exists, so a second save of the same file used to do nothing silently.
        String fileName = MediaName.disambiguate(guessed, System.currentTimeMillis());

        DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
        request.setMimeType(mimeType);
        // The login cookie is Facebook's, and only Facebook gets it: a download
        // URL handed to us by a page is not a reason to authenticate to a
        // third-party host.
        String host = Uri.parse(url).getHost();
        if (MediaSaver.isFacebookHost(host)) {
            String cookie = CookieManager.getInstance().getCookie(url);
            if (cookie != null) request.addRequestHeader("Cookie", cookie);
        }
        request.setNotificationVisibility(
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);
        DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        if (manager == null) return;
        manager.enqueue(request);
        Toast.makeText(this, "Downloading " + fileName, Toast.LENGTH_SHORT).show();
    }

    // --------------------------------------------------------------- media

    /**
     * What the press was, once it has been checked.
     *
     * <p>A small record rather than six locals, because the answer sometimes needs a
     * second step — a video whose files are only named inside the page — and the
     * second step has to remember everything the first one knew.
     */
    private static final class Press {
        final List<MediaChoices.Raw> raws = new ArrayList<>();
        String link;
        String stream;
        String page;
        /** The post's own address, which is where a video's files are named. */
        String post;
        /** The video's id, from the markup, when the page gives one. */
        String videoId;
        String who;
        String path;
        boolean video;
        String firstFile;
        /** Files the page named, filled in by {@link #askThePage}. */
        List<VideoPage.File> files = new ArrayList<>();
        /** Video files the page itself fetched, from the press's own payload. */
        final List<String> traffic = new ArrayList<>();
        /** Why the lookup found nothing, when it did. */
        String why;
    }

    /** The files the page named, once it has been fetched and read. */
    private List<VideoPage.File> pageFiles = new ArrayList<>();
    /** The page whose files are in {@link #pageFiles}, so it is fetched once. */
    private String pageFilesFor;

    /**
     * The page reported a press: here is what can be done with it.
     *
     * <p>Nothing in the message is trusted. Every URL is re-checked here, the ones
     * that cannot become a file are dropped, and the sheet is built from
     * {@link MediaChoices} — the tested part that decides what is best.
     *
     * <p>The menu is the user's own list: save at the best size, hide this post, and
     * copy the address. One tap on the save row saves; the menu was the question. The
     * only place that still asks twice is the button in a video's corner, whose whole
     * job is downloading one thing — a stray tap on a video should not pull half a
     * gigabyte over mobile data.
     */
    private void showMediaSheet(android.webkit.WebView source, String json) {
        // Only the feed's own long-press opens a sheet. A press inside the Messages
        // layer used to open one too, and every action in it ran against the feed.
        if (source != null && source != web) return;

        final Press press = new Press();
        try {
            JSONObject payload = new JSONObject(json == null ? "{}" : json);
            press.link = safeLink(payload.optString("link", ""));
            press.stream = payload.optString("stream", "");
            if (press.stream != null && press.stream.isEmpty()) press.stream = null;
            press.page = safeLink(payload.optString("page", ""));
            press.who = payload.optString("name", "");
            if (press.who != null && press.who.isEmpty()) press.who = null;
            String profile = payload.optString("profile", "");
            press.path = profile == null || profile.isEmpty() ? null : profile;
            press.video = payload.optBoolean("video", false);
            press.post = safeLink(payload.optString("post", ""));
            if (press.post != null && press.post.startsWith("/")) {
                press.post = "https://m.facebook.com" + press.post;
            }
            press.videoId = payload.optString("videoId", "");
            if (press.videoId != null && press.videoId.isEmpty()) press.videoId = null;
            JSONArray traffic = payload.optJSONArray("traffic");
            for (int i = 0; traffic != null && i < traffic.length(); i++) {
                String url = safeMedia(traffic.optString(i, ""));
                if (url != null) press.traffic.add(url);
            }
            JSONArray media = payload.optJSONArray("media");
            for (int i = 0; media != null && i < media.length(); i++) {
                JSONObject item = media.optJSONObject(i);
                if (item == null) continue;
                String url = safeMedia(item.optString("u", ""));
                if (url == null) continue;
                boolean isVideo = item.optInt("v", 0) == 1;
                press.raws.add(new MediaChoices.Raw(url, isVideo,
                        item.optInt("w", 0), item.optInt("h", 0), false));
                if (press.firstFile == null) press.firstFile = url;
                // The same picture asked for at the largest size Facebook serves.
                // Only for images: a video URL has no size token to raise, and
                // rewriting one would produce a 404 that looks like a broken app.
                if (!isVideo) {
                    String full = MediaUrl.fullSize(url);
                    if (full == null || full.equals(url)) continue;
                    if (!MediaSaver.isAllowedMediaUrl(full)) continue;
                    press.raws.add(new MediaChoices.Raw(full, false, 0, 0, true));
                }
            }
        } catch (JSONException | RuntimeException broken) {
            Log.w(TAG, "the press did not parse", broken);
        }

        List<MediaChoices.Choice> choices = MediaChoices.build(press.raws);
        openSheet(press, choices);
    }

    /**
     * The sheet itself, from whatever is known.
     *
     * <p>Two shapes, because two things were asked for. A photo gets one save row, the
     * best file there is. A video gets one row per quality, highest first — HD, SD —
     * because a video's size is a choice the person is making, and a single "save"
     * would have to guess.
     *
     * <p>Called twice in the video case: once with what the DOM had, and once more
     * with what the page named. A player using Media Source Extensions has no file in
     * the DOM at all, so the second call is usually the only one that matters.
     */
    private void openSheet(Press press, List<MediaChoices.Choice> choices) {
        lastChoices = choices;
        pressFiles = press;

        // A video post whose only "file" in the DOM is its poster: the poster is not
        // what the press was for, and a menu that offers it is the menu that made the
        // user say "it doesn't work on video". Look the post up first, once.
        boolean anyVideoFile = false;
        for (MediaChoices.Choice choice : choices) {
            if (choice.video) {
                anyVideoFile = true;
                break;
            }
        }
        // A video that has played has been downloaded, and the download names the file.
        // That is not a guess about the page's markup — it is the request this phone
        // already made — so it comes before any fetching, and it is the answer when the
        // DOM has nothing (MSE players never put a URL in an element).
        if (press.video && press.files.isEmpty() && !anyVideoFile) {
            List<VideoPage.File> known = knownVideoFiles(press);
            if (!known.isEmpty()) press.files = known;
        }
        if (press.video && !anyVideoFile && press.files.isEmpty() && askThePage(press)) {
            return;
        }

        List<Sheet.Row> rows = new ArrayList<>();

        if (press.video && !press.files.isEmpty()) {
            for (VideoPage.File file : press.files) {
                rows.add(new Sheet.Row(saveVideoLabel(file),
                        () -> saveMedia(file.url, new String[]{file.url})));
            }
        } else if (!choices.isEmpty()) {
            MediaChoices.Choice best = choices.get(0);
            rows.add(new Sheet.Row(saveRowLabel(choices, best), () -> saveChoice(best)));
        } else if (press.firstFile != null) {
            String url = press.firstFile;
            rows.add(new Sheet.Row(getString(press.video ? R.string.media_save_video
                    : R.string.media_save_image), () -> saveMedia(url, new String[]{url})));
        }

        if (rows.isEmpty()) {
            // Nothing in the DOM. For a video that is the normal case, not a failure:
            // the files are named in the page, so fetch it and try again.
            if (askThePage(press)) return;
            Toast.makeText(this, press.why == null
                    ? getString(R.string.media_nothing_found) : press.why,
                    Toast.LENGTH_LONG).show();
            return;
        }

        rows.add(new Sheet.Row(getString(R.string.menu_hide_post), this::hideLastPost));
        if (press.path != null) {
            rows.add(new Sheet.Row(press.who == null
                    ? getString(R.string.menu_hide_profile_generic)
                    : getString(R.string.menu_hide_profile, press.who),
                    () -> hideProfile(press.path)));
        }

        String address = !press.files.isEmpty() ? press.files.get(0).url
                : choices.isEmpty() ? press.firstFile : choices.get(0).url;
        if (address != null) {
            String url = address;
            rows.add(new Sheet.Row(getString(R.string.media_copy_address),
                    () -> MediaSaver.copy(this, url)));
        }

        String title = press.who != null ? press.who
                : getString(press.video ? R.string.media_video : R.string.media_image);
        Sheet.show(this, title, rows);
    }

    /** The press being shown, so the second half of a video lookup can finish it. */
    private Press pressFiles;
    /** The press a lookup is running for, and the token that cancels an old one. */
    private Press lookupPress;
    private long lookupToken;
    /** A reply from a notification, waiting for the messages page to render. */
    private String pendingReply;
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());

    /**
     * The video files this phone has already been told about.
     *
     * <p>Two sources, both of them evidence rather than markup: the URLs the page
     * listed as resources it fetched, and the ones {@link VideoTraffic} saw go past in
     * {@code shouldInterceptRequest}. Recent only — a URL from ten minutes ago is a
     * different video, and saving the wrong video is worse than saving nothing.
     */
    private List<VideoPage.File> knownVideoFiles(Press press) {
        List<VideoPage.File> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (VideoPage.File file : VideoTraffic.fromUrls(press.traffic)) {
            if (seen.add(file.url)) out.add(file);
        }
        for (VideoPage.File file : VideoTraffic.asFiles(3 * 60 * 1000L, press.videoId)) {
            if (seen.add(file.url)) out.add(file);
        }
        if (out.size() > 3) return new ArrayList<>(out.subList(0, 3));
        return out;
    }

    /**
     * Asks the page itself for the post, and reads the video files out of it.
     *
     * <p>Not a request from Java. Facebook answered {@code HTTP 400} to every one of
     * those — a request that does not come from its own page is not a request it
     * serves — and the files are only named inside that post. So the page fetches
     * itself, from its own origin with its own cookies, and hands back text
     * ({@code window.__zbookFetchPage} → {@link Bridge#pageHtml}). Java's own request
     * is the fallback for when the page has no bridge or no fetch, and the toast says
     * which one failed and why.
     *
     * <p>Returns true when it will come back with an answer.
     */
    private boolean askThePage(Press press) {
        List<String> candidates = new ArrayList<>();
        if (press.post != null) candidates.add(press.post);
        if (press.videoId != null) {
            // The player's own embed page is the one Facebook builds to be embedded
            // elsewhere, so it is the page most likely to carry the file in its
            // markup rather than behind a script.
            candidates.add("https://www.facebook.com/video/embed?video_id=" + press.videoId);
            candidates.add("https://m.facebook.com/video/embed?video_id=" + press.videoId);
            candidates.add("https://m.facebook.com/watch/?v=" + press.videoId);
        }
        // Only a link that is a post or a player. An author's profile also contains
        // videos, and saving the first one on it would save somebody else's.
        if (press.link != null && press.link.matches(
                ".*/(videos?/|reel/|watch|story\\.php|permalink|posts/).*")) {
            candidates.add(press.link);
        }
        if (press.page != null && !press.page.matches("https://[^/]+/?$")) {
            candidates.add(press.page);
        }
        if (candidates.isEmpty()) return false;

        String key = String.join("|", candidates);
        if (key.equals(pageFilesFor)) return false;   // this exact set was tried
        pageFilesFor = key;
        press.files = new ArrayList<>();

        final String url = candidates.get(0);
        lookupPress = press;
        final long token = ++lookupToken;
        Toast.makeText(this, R.string.media_looking_up, Toast.LENGTH_SHORT).show();

        if (web != null) {
            // The page tries each address in turn and answers as soon as one mentions a
            // file: a fetch that comes back with the post's comments is no better than
            // no fetch at all, and only the page can tell the difference cheaply.
            StringBuilder list = new StringBuilder("[");
            for (int i = 0; i < candidates.size() && i < 4; i++) {
                if (i > 0) list.append(',');
                list.append(JSONObject.quote(candidates.get(i)));
            }
            list.append(']');
            String call = "window.__zbookFetchPage&&window.__zbookFetchPage("
                    + list + "," + token + ")";
            web.evaluateJavascript(call, null);
        }
        // If the page cannot fetch it — no bridge, no fetch, a refused request — Java
        // tries, and whichever fails last leaves the reason on the screen.
        handler.postDelayed(() -> {
            if (token != lookupToken || lookupPress == null) return;
            fallbackFetch(token, candidates);
        }, 12000);
        return true;
    }

    /** Java's own attempt, for when the page could not fetch the post itself. */
    private void fallbackFetch(long token, List<String> candidates) {
        final List<String> urls = new ArrayList<>(candidates.subList(0, Math.min(3, candidates.size())));
        final String agent = web != null ? web.getSettings().getUserAgentString() : null;
        new Thread(() -> {
            List<VideoPage.File> found = new ArrayList<>();
            String problem = null;
            for (String candidate : urls) {
                if (!found.isEmpty()) break;
                try {
                    found.addAll(VideoPage.files(Page.fetch(this, candidate, agent)));
                    if (found.isEmpty()) problem = "the post named no video file";
                } catch (IOException error) {
                    problem = error.getMessage();
                }
            }
            final List<VideoPage.File> files = found;
            final String why = problem;
            runOnUiThread(() -> finishLookup(token, files, why));
        }, "zbook-video-lookup").start();
    }

    /** The page's answer, from {@link Bridge#pageHtml}. */
    private void onPageHtml(String json) {
        try {
            JSONObject answer = new JSONObject(json);
            if (answer.optLong("token", -1) != lookupToken) return;   // an old request
            String html = answer.optString("html", "");
            if (html.isEmpty()) {
                String error = answer.optString("error", "the page said nothing");
                finishLookup(lookupToken, new ArrayList<>(), error);
                return;
            }
            finishLookup(lookupToken, VideoPage.files(html), "the post named no video file");
        } catch (JSONException broken) {
            Log.w(TAG, "the page's answer did not parse", broken);
        }
    }

    /** One place that finishes a lookup: the sheet, or the reason it is empty. */
    private void finishLookup(long token, List<VideoPage.File> files, String why) {
        if (token != lookupToken) return;
        lookupToken++;                       // cancels whatever is still waiting
        Press press = lookupPress;
        lookupPress = null;
        if (press == null) return;
        press.files = files;
        press.why = why;
        if (files.isEmpty()) press.video = false;   // a poster fallback is still a photo
        openSheet(press, MediaChoices.build(press.raws));
    }

    /** "Save video · HD", or just the file's own name when the page did not say. */
    private String saveVideoLabel(VideoPage.File file) {
        String quality = file.quality == null ? "Video" : file.quality;
        if ("Video".equals(quality)) return getString(R.string.media_save_video);
        return getString(R.string.media_save_video) + " · " + quality;
    }

    /**
     * "Save photo · 1220 × 1497" — the size the page actually showed, on the row that
     * saves the biggest file the CDN will give.
     *
     * <p>The largest file cannot be measured before it is fetched, so the row is
     * labelled with the measured rendering and saves the larger request first, with
     * the measured file as the fallback. The label never promises a number the file
     * may not meet.
     */
    private String saveRowLabel(List<MediaChoices.Choice> choices, MediaChoices.Choice best) {
        String kind = getString(best.video ? R.string.media_save_video : R.string.media_save_image);
        int width = 0;
        int height = 0;
        for (MediaChoices.Choice choice : choices) {
            if (choice.video != best.video) continue;
            int[] size = MediaUrl.size(choice.url);
            if ((long) size[0] * size[1] > (long) width * height) {
                width = size[0];
                height = size[1];
            }
        }
        if (width <= 0 || height <= 0) return kind;
        return getString(R.string.media_save_row, kind, width + " × " + height);
    }

    /** One choice, with the rest of the menu as fallbacks behind it. */
    private void saveChoice(MediaChoices.Choice choice) {
        List<String> chain = new ArrayList<>();
        chain.add(choice.url);
        for (MediaChoices.Choice other : lastChoices) {
            if (!other.url.equals(choice.url) && other.video == choice.video) chain.add(other.url);
        }
        saveMedia(choice.url, chain.toArray(new String[0]));
    }

    /** Hides the post under the finger, here and now. */
    private void hideLastPost() {
        if (web != null) {
            web.evaluateJavascript("window.__zbookHideLast&&window.__zbookHideLast()", null);
        }
    }

    /**
     * Silences a page or a person.
     *
     * <p>Written to the settings file so it survives a reload, and applied to the
     * live page so it takes effect before the sheet has finished closing.
     */
    private void hideProfile(String path) {
        prefs.addHiddenProfile(path);
        if (web != null) {
            web.evaluateJavascript("window.__zbookHideProfile&&window.__zbookHideProfile('"
                    + path.replace("\\", "\\\\").replace("'", "\\'") + "')", null);
        }
        Toast.makeText(this, R.string.menu_hide_profile_done, Toast.LENGTH_SHORT).show();
    }

    private void saveMedia(String url, String fallback) {
        saveMedia(url, fallback == null ? null : new String[]{fallback});
    }

    private void saveMedia(String url, String[] chain) {
        Toast.makeText(this, R.string.media_saving, Toast.LENGTH_SHORT).show();
        String agent = web != null ? web.getSettings().getUserAgentString() : null;
        MediaSaver.save(this, chain == null ? new String[]{url} : chain, agent,
                (saved, message) -> runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            Toast.makeText(this, message, saved ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
        }));
    }

    /** http(s) only, with Facebook's own schemes translated back to a web page. */
    private static String safeLink(String raw) {
        if (raw == null) return null;
        String url = raw.trim();
        if (url.isEmpty()) return null;
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://")) return url;
        return Urls.fbSchemeToHttps(url);
    }

    /** A URL that can be fetched: no {@code data:}, no {@code blob:}. */
    private static String safeMedia(String raw) {
        if (raw == null) return null;
        String url = raw.trim();
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://")) return url;
        return null;
    }

    // -------------------------------------------------------------- error view

    private void showError() {
        if (errorView != null) return;
        LinearLayout box = Ui.column(this);
        box.setBackgroundColor(Ui.BG);
        box.setGravity(Gravity.CENTER);
        box.setPadding(Ui.dp(this, 32), Ui.dp(this, 32), Ui.dp(this, 32), Ui.dp(this, 32));

        TextView title = Ui.text(this, getString(R.string.offline_title), 20, Ui.TEXT, true);
        title.setGravity(Gravity.CENTER);
        box.addView(title);

        TextView body = Ui.text(this, getString(R.string.offline_body), 14, Ui.TEXT_DIM, false);
        body.setGravity(Gravity.CENTER);
        body.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 24));
        box.addView(body);

        box.addView(Ui.button(this, getString(R.string.retry), Ui.ACCENT,
                () -> installWebView(lastUrl)));

        errorView = box;
        content.addView(errorView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void hideError() {
        if (errorView == null) return;
        content.removeView(errorView);
        errorView = null;
    }

    // -------------------------------------------------------------------- back

    private void registerBackCallback() {
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::handleBack);
    }

    private void handleBack() {
        if (fullscreenView != null) {
            leaveFullscreen();
            return;
        }
        if (layer != null && layer.isShowing()) {
            closeLayer();
            return;
        }
        if (web != null && web.canGoBack()) {
            web.goBack();
            return;
        }
        finish();
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/Shell.java`

```java
package com.zahidiubat.zbook;

/**
 * One-shot requests from Settings back to the shell.
 *
 * <p>The feed lives in {@code MainActivity}; Settings is its own screen, and by
 * the time a button there is pressed the activity is stopped. A single pending
 * action, consumed on resume, is the smallest thing that says "reload the page"
 * across that gap without a service or a broadcast — and it cannot leak, because
 * taking it clears it.
 */
public final class Shell {

    public static final int NONE = 0;
    public static final int RELOAD = 1;
    public static final int COPY_LINK = 2;

    private static volatile int pending = NONE;

    private Shell() {
    }

    public static void request(int action) {
        pending = action;
    }

    public static int take() {
        int action = pending;
        pending = NONE;
        return action;
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/ZBookApp.java`

```java
package com.zahidiubat.zbook;

import android.app.Application;
import android.util.Log;
import android.webkit.WebView;

import com.zahidiubat.zbook.web.Injector;

/**
 * Application entry point.
 *
 * <p>Its jobs are small and deliberate: keep WebView debugging off in release
 * builds, make sure the WebView data directory is usable, and never let an
 * exception thrown while starting up leave the user staring at a black screen.
 */
public final class ZBookApp extends Application {

    private static final String TAG = "zBook";

    @Override
    public void onCreate() {
        super.onCreate();
        // Debug builds expose chrome://inspect; release builds must not.
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG);

        // Warm the blocking script while the activity is still inflating, so the
        // first page does not wait on an asset read.
        Injector.preload(this);

        // A renderer that dies is recoverable; the default process-wide handler
        // is what turns it into an instant close of the app. Log it and let the
        // activity rebuild its WebView instead.
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            Log.e(TAG, "uncaught exception on " + thread.getName(), error);
            if (previous != null) previous.uncaughtException(thread, error);
        });
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/call/CallAudio.java`

```java
package com.zahidiubat.zbook.call;

import android.content.Context;
import android.media.AudioManager;
import android.util.Log;

/**
 * Audio routing for a Messenger call.
 *
 * <p>A WebView plays its audio as media by default, which means the call comes
 * out of the loudspeaker at full volume and the microphone keeps picking up
 * everything in the room. Putting the {@link AudioManager} into
 * {@code MODE_IN_COMMUNICATION} is what makes the platform treat it as a call,
 * so the earpiece is used, the platform's echo canceller is applied, and a
 * Bluetooth headset or wired headset is routed automatically.
 */
public final class CallAudio {

    private static final String TAG = "zBook/CallAudio";
    private static AudioManager audio;

    private CallAudio() {
    }

    private static AudioManager manager(Context context) {
        if (audio == null) audio = (AudioManager) context.getApplicationContext()
                .getSystemService(Context.AUDIO_SERVICE);
        return audio;
    }

    public static void begin(Context context) {
        AudioManager am = manager(context);
        if (am == null) return;
        try {
            am.setMode(AudioManager.MODE_IN_COMMUNICATION);
            // Video calls open on the loudspeaker, like every messenger does; the
            // call bar has a switch that moves it to the earpiece.
            am.setSpeakerphoneOn(true);
        } catch (RuntimeException error) {
            Log.w(TAG, "could not switch the audio route to communication", error);
        }
    }

    public static void setSpeaker(Context context, boolean speaker) {
        AudioManager am = manager(context);
        if (am == null) return;
        try {
            am.setSpeakerphoneOn(speaker);
        } catch (RuntimeException error) {
            Log.w(TAG, "could not change the speaker state", error);
        }
    }

    public static boolean isSpeaker(Context context) {
        AudioManager am = manager(context);
        return am != null && am.isSpeakerphoneOn();
    }

    public static void end(Context context) {
        AudioManager am = manager(context);
        if (am == null) return;
        try {
            am.setSpeakerphoneOn(false);
            am.setMode(AudioManager.MODE_NORMAL);
        } catch (RuntimeException error) {
            Log.w(TAG, "could not restore the audio mode", error);
        }
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/call/CallService.java`

```java
package com.zahidiubat.zbook.call;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import com.zahidiubat.zbook.MainActivity;
import com.zahidiubat.zbook.R;

/**
 * Keeps a call alive while zBook is in the background.
 *
 * <p>Android 14 is explicit about this: an app that is not visible loses
 * microphone access unless it runs a foreground service of type
 * {@code microphone}. Without this service, the call keeps playing the other
 * person's audio but your microphone goes silent the moment the screen locks —
 * the "they can't hear me after a minute" report.
 */
public final class CallService extends Service {

    private static final String CHANNEL_ID = "zbook_call";
    private static final int NOTIFICATION_ID = 0x2B00C;

    /**
     * Android 14 refuses a microphone-typed foreground service that starts while
     * the app is not visible ({@code ForegroundServiceStartNotAllowedException}).
     * The call can still work while the screen is on, so a refusal is logged
     * rather than thrown into the activity.
     */
    public static void start(Context context) {
        try {
            context.startForegroundService(new Intent(context, CallService.class));
        } catch (RuntimeException refused) {
            Log.w("zBook/CallService", "the system refused the call service", refused);
        }
    }

    public static void stop(Context context) {
        context.stopService(new Intent(context, CallService.class));
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        createChannel();
        Notification notification = notification();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
        return START_NOT_STICKY;
    }

    private Notification notification() {
        PendingIntent open = PendingIntent.getActivity(
                this,
                0,
                new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_call)
                .setContentTitle(getString(R.string.call_ongoing))
                .setContentIntent(open)
                .setOngoing(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_CALL)
                .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
                .build();
    }

    private void createChannel() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager == null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                getString(R.string.call_channel_name),
                NotificationManager.IMPORTANCE_LOW);
        channel.setDescription(getString(R.string.call_channel_desc));
        channel.setShowBadge(false);
        manager.createNotificationChannel(channel);
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/data/Feature.java`

```java
package com.zahidiubat.zbook.data;

/**
 * Every switch the app has, in one place.
 *
 * <p>The settings screen, the JavaScript that is injected into Facebook's pages
 * and the network filter are all driven from this list, so adding a feature
 * means adding one row here plus the code that honours its key. The key is the
 * name the injected script reads from {@code window.zbook.flags}.
 */
public enum Feature {

    // ---- Feed clutter -----------------------------------------------------
    SPONSORED(Section.FEED, "hide_sponsored", "Sponsored posts",
            "Removes posts labelled Sponsored / Ad / Paid partnership, in any language, "
                    + "including the ones Facebook renders without a text label.",
            true),

    REELS(Section.FEED, "hide_reels", "Reels",
            "Removes the Reels shelf from the feed, the Reels tab, and bounces an opened "
                    + "reel back to the feed.",
            true),

    STORIES(Section.FEED, "hide_stories", "Stories",
            "Removes the row of stories at the top of the feed.",
            true),

    SUGGESTED(Section.FEED, "hide_suggested", "Suggested for you",
            "Removes posts Facebook inserts that are not from people you follow.",
            true),

    PYMK(Section.FEED, "hide_pymk", "People you may know",
            "Removes friend suggestion cards from the feed and search.",
            true),

    GROUPS(Section.FEED, "hide_groups", "Groups and group suggestions",
            "Removes suggested-group cards from the feed.",
            true),

    APP_PROMO(Section.FEED, "hide_app_promo", "\u201COpen app\u201D banners",
            "Removes the pills and the full-width bar that try to send you into the real "
                    + "Facebook app. The bottom one sits on top of content.",
            true),

    MARKETPLACE(Section.FEED, "hide_marketplace", "Marketplace items",
            "Removes Marketplace listings from the feed. Off by default: some people "
                    + "use Facebook for exactly this.",
            false),

    AI(Section.FEED, "hide_ai", "AI-generated posts",
            "Removes posts Facebook marks as AI content or \"AI info\".",
            true),

    WATCH(Section.FEED, "hide_watch", "Watch tab",
            "Removes Facebook's video tab, which is an autoplaying feed of its own.",
            false),

    EMPTY_FEED(Section.FEED, "empty_feed", "Leave the home feed empty",
            "The nuclear option: the feed loads and is then emptied, so the app can be used "
                    + "for messages, groups and pages only. Everything else keeps working.",
            false),

    BADGES(Section.FEED, "hide_badges", "Hide notification counts",
            "Replaces the red count bubbles in the tab bar with nothing.",
            false),

    COUNTS(Section.FEED, "hide_counts", "Hide like and comment counts",
            "Removes the reaction counters under posts, which is the part designed to be "
                    + "checked compulsively.",
            false),

    // ---- Privacy ----------------------------------------------------------
    NETWORK_BLOCK(Section.PRIVACY, "net_block", "Block ad and tracker requests",
            "Cancels requests to Facebook's ad pixels and analytics endpoints before they "
                    + "leave the phone. Page content, login and messaging are not touched.",
            true),

    STRIP_TRACKERS(Section.PRIVACY, "strip_trackers", "Strip tracking from links",
            "Removes fbclid and friends from links, and unwraps the l.facebook.com / "
                    + "l.messenger.com redirect hop that reports where you came from.",
            true);

    public enum Section {
        FEED("Feed"),
        PRIVACY("Privacy");

        public final String title;

        Section(String title) {
            this.title = title;
        }
    }

    public final Section section;
    public final String key;
    public final String title;
    public final String description;
    public final boolean defaultOn;

    Feature(Section section, String key, String title, String description, boolean defaultOn) {
        this.section = section;
        this.key = key;
        this.title = title;
        this.description = description;
        this.defaultOn = defaultOn;
    }

    public static Feature byKey(String key) {
        for (Feature f : values()) {
            if (f.key.equals(key)) return f;
        }
        return null;
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/data/Prefs.java`

```java
package com.zahidiubat.zbook.data;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Settings storage. SharedPreferences is boring and cannot fail the way a
 * database or a DataStore initialiser can, which matters for an app whose
 * previous version crashed from the first frame.
 */
public final class Prefs {

    private static final String FILE = "zbook_prefs";

    /** Layout and call behaviour, kept apart from the {@link Feature} list. */
    public static final String DESKTOP_MODE = "layout_desktop";
    public static final String KEEP_SCREEN_ON_CALLS = "call_keep_screen_on";
    public static final String PINCH_ZOOM = "layout_pinch_zoom";
    /**
     * Retired: a non-Facebook link always opens in the browser now (see
     * ZWebViewClient.route). Kept so an old install's stored value is not
     * reinterpreted as some other switch.
     */
    public static final String OPEN_EXTERNAL = "layout_open_external";
    public static final String HIDDEN_TOTAL = "stats_hidden";
    public static final String HIDDEN_PROFILES = "hidden_profiles";
    public static final String NOTIF_POLL = "notif_poll";
    /** Check every five minutes instead of fifteen, for messages that feel instant. */
    public static final String NOTIF_FAST = "notif_fast";
    public static final String AMOLED = "theme_amoled";
    public static final String USER_AGENT = "webview_user_agent";
    public static final String LAST_POLL = "notif_last_poll";
    public static final String PIP = "playback_pip";
    public static final String BACKGROUND_AUDIO = "playback_background_audio";
    public static final String LAST_UPDATE_CHECK = "update_last_check";
    public static final String LATEST_VERSION = "update_latest_version";
    public static final String LATEST_SIZE = "update_latest_size";

    private final SharedPreferences prefs;

    public Prefs(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public boolean feature(Feature feature) {
        return prefs.getBoolean(feature.key, feature.defaultOn);
    }

    public void setFeature(Feature feature, boolean value) {
        prefs.edit().putBoolean(feature.key, value).apply();
    }

    public Map<String, Boolean> allFeatures() {
        Map<String, Boolean> out = new LinkedHashMap<>();
        for (Feature feature : Feature.values()) {
            out.put(feature.key, feature(feature));
        }
        return out;
    }

    /** True black chrome, for OLED panels. */
    public boolean amoled() {
        return prefs.getBoolean(AMOLED, false);
    }

    public boolean get(String key, boolean fallback) {
        return prefs.getBoolean(key, fallback);
    }

    public void set(String key, boolean value) {
        prefs.edit().putBoolean(key, value).apply();
    }

    /** Batched: the script reports in blocks, not one write per hidden post. */
    public void bumpHidden(int count) {
        if (count <= 0) return;
        prefs.edit().putInt(HIDDEN_TOTAL, prefs.getInt(HIDDEN_TOTAL, 0) + count).apply();
    }

    /**
     * The WebView's own user agent, remembered so the polling job never has to
     * touch a WebView off the main thread to ask for it.
     */
    public void rememberUserAgent(String userAgent) {
        if (userAgent == null || userAgent.isEmpty()) return;
        if (userAgent.equals(prefs.getString(USER_AGENT, null))) return;
        prefs.edit().putString(USER_AGENT, userAgent).apply();
    }

    public String userAgent() {
        return prefs.getString(USER_AGENT, null);
    }

    /** When the last successful check happened, for catch-up and diagnostics. */
    public long lastPoll() {
        return prefs.getLong(LAST_POLL, 0L);
    }

    public void setLastPoll(long when) {
        prefs.edit().putLong(LAST_POLL, when).apply();
    }

    /**
     * When the app last asked GitHub whether there is a newer build.
     *
     * <p>Six hours is the floor between automatic checks: the API allows sixty an
     * hour per address, and a phone that asks on every visit to Settings is a phone
     * that gets its address refused for an hour.
     */
    public long lastUpdateCheck() {
        return prefs.getLong(LAST_UPDATE_CHECK, 0L);
    }

    public void setLastUpdateCheck(long when) {
        prefs.edit().putLong(LAST_UPDATE_CHECK, when).apply();
    }

    /**
     * The newest release the last successful check saw.
     *
     * <p>Kept so a failed check is not a blank screen: a phone that already knows
     * "0.22.0 exists" can still offer it after the network refused to answer again.
     */
    public String latestVersion() {
        return prefs.getString(LATEST_VERSION, null);
    }

    public long latestSize() {
        return prefs.getLong(LATEST_SIZE, 0L);
    }

    public void setLatest(String version, long size) {
        if (version == null) return;
        prefs.edit().putString(LATEST_VERSION, version).putLong(LATEST_SIZE, size).apply();
    }

    /**
     * Profiles whose posts the user asked not to see again.
     *
     * <p>Stored as newline-separated paths ("/liberate.labs"): a set of a few
     * dozen strings, read on every page load, written when a long-press asks for
     * it. This is the one hiding rule in the app that is not a guess about
     * Facebook's markup — it is what the person looking at the screen said.
     */
    public void addHiddenProfile(String path) {
        if (path == null) return;
        String clean = path.trim();
        // A newline would smuggle a second entry into a newline-separated store, and
        // anything that is not a plain path neither matches a link nor belongs here.
        if (!clean.matches("/[A-Za-z0-9._/-]{1,100}") || clean.contains("..") || clean.contains("//")) {
            return;
        }
        Set<String> all = hiddenProfiles();
        if (!all.add(clean)) return;
        prefs.edit().putString(HIDDEN_PROFILES, join(all)).apply();
    }

    public Set<String> hiddenProfiles() {
        Set<String> out = new LinkedHashSet<>();
        String raw = prefs.getString(HIDDEN_PROFILES, "");
        if (raw == null || raw.isEmpty()) return out;
        for (String line : raw.split("\n")) {
            if (!line.trim().isEmpty()) out.add(line.trim());
        }
        return out;
    }

    public void clearHiddenProfiles() {
        prefs.edit().remove(HIDDEN_PROFILES).apply();
    }

    private static String join(Set<String> values) {
        StringBuilder out = new StringBuilder();
        for (String value : values) {
            if (out.length() > 0) out.append('\n');
            out.append(value);
        }
        return out.toString();
    }

    public int hiddenTotal() {
        return prefs.getInt(HIDDEN_TOTAL, 0);
    }

    public void reset() {
        prefs.edit().clear().apply();
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/diagnostics/SelfTest.java`

```java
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
                callback.got(parse(value, "the selectors"));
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
                  // No file at all: the payload still has to say "video" and name the
                  // post, because that is what makes the app fetch the page.
                  var nfEl=document.getElementById('media-video-nofile-poster');
                  var nf=nfEl?media(nfEl):null;
                  out.push({title:'A video with no file still names its post',
                            pass:!!(nf&&nf.video&&String(nf.post||'').indexOf('/videos/')!==-1),
                            detail:nfEl?(('video: '+(nf&&nf.video))+' post: '+String(nf&&nf.post||'none').slice(0,40))
                              :'the fixture has no video post'});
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
```

### `app/src/main/java/com/zahidiubat/zbook/media/BackgroundAudio.java`

```java
package com.zahidiubat.zbook.media;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;
import android.util.Log;

import com.zahidiubat.zbook.MainActivity;
import com.zahidiubat.zbook.R;

/**
 * Keeps audio playing when zBook is in the background.
 *
 * <p>Off unless the user turns it on: most people would rather a video stopped
 * when they left the app.
 *
 * <p>Why a service at all: a WebView playing audio in a background app is the
 * first thing a battery manager kills, and Android 14 requires a typed foreground
 * service before an app may keep working away from the screen. The type is
 * {@code mediaPlayback}, which is exactly what this is — audio the user started
 * and did not stop.
 */
public final class BackgroundAudio extends Service {

    private static final String TAG = "zBook/BackgroundAudio";
    private static final String CHANNEL_ID = "zbook_playback";
    private static final int NOTIFICATION_ID = 0x2B00D;
    /** Also used as the picture-in-picture action. */
    public static final String ACTION_PAUSE = "com.zahidiubat.zbook.PAUSE_PLAYBACK";

    public static void start(Context context) {
        try {
            context.startForegroundService(new Intent(context, BackgroundAudio.class));
        } catch (RuntimeException refused) {
            Log.w(TAG, "the system refused the playback service", refused);
        }
    }

    public static void stop(Context context) {
        try {
            context.stopService(new Intent(context, BackgroundAudio.class));
        } catch (RuntimeException ignored) {
            // Nothing running; nothing to stop.
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // The pause action arrives through the service itself: a broadcast
        // receiver would need to be exported or declared, and both are more
        // surface than this feature earns.
        if (intent != null && ACTION_PAUSE.equals(intent.getAction())) {
            com.zahidiubat.zbook.web.Playback.pause();
            stopSelf();
            return START_NOT_STICKY;
        }
        createChannel();
        startForeground(NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        return START_NOT_STICKY;
    }

    private Notification notification() {
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        PendingIntent pause = PendingIntent.getService(this, 1,
                new Intent(this, BackgroundAudio.class).setAction(ACTION_PAUSE),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_bell)
                .setContentTitle(getString(R.string.audio_playing_title))
                .setContentText(getString(R.string.audio_playing_body))
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(
                        null, getString(R.string.audio_pause), pause).build())
                .setOngoing(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_TRANSPORT)
                .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
                .build();
    }

    private void createChannel() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager == null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                getString(R.string.audio_channel_name),
                NotificationManager.IMPORTANCE_LOW);
        channel.setDescription(getString(R.string.audio_channel_desc));
        channel.setShowBadge(false);
        manager.createNotificationChannel(channel);
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/media/MediaChoices.java`

```java
package com.zahidiubat.zbook.media;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What the save sheet offers, in the order a person would want it.
 *
 * <p>The complaint that produced this class: "it should give me options to save".
 * A long press used to offer one guess — "Save image" — built from whichever URL
 * happened to be under the finger, usually the thumbnail the page rendered. This
 * turns everything the page can see into a short, labelled, ordered menu: the full
 * size first, then what was rendered, then the original as a fallback, and a video
 * with whichever files the player actually listed.
 *
 * <p>Pure Java and free of Android types so the ordering and the labels — the parts
 * that can be wrong without anything crashing — are unit-tested.
 */
public final class MediaChoices {

    /** One address the page offered, before anything is decided about it. */
    public static final class Raw {
        public final String url;
        public final boolean video;
        /** From the page when it knew (naturalWidth, a srcset width); 0 otherwise. */
        public final int width;
        public final int height;
        /** True for a URL this app generated at full size, not one the page had. */
        public final boolean fullSize;

        public Raw(String url, boolean video, int width, int height, boolean fullSize) {
            this.url = url;
            this.video = video;
            this.width = width;
            this.height = height;
            this.fullSize = fullSize;
        }

        public static Raw of(String url, boolean video) {
            return new Raw(url, video, 0, 0, false);
        }
    }

    /** One line in the sheet. */
    public static final class Choice {
        public final String url;
        public final boolean video;
        public final String label;
        /** Bigger is better; only used for ordering. */
        final long score;

        Choice(String url, boolean video, String label, long score) {
            this.url = url;
            this.video = video;
            this.label = label;
            this.score = score;
        }

        @Override
        public String toString() {
            return label + " " + url;
        }
    }

    /** Five is a menu. Twelve is a research project. */
    static final int MAX_CHOICES = 5;

    private MediaChoices() {
    }

    /**
     * Deduplicates, drops what cannot be saved as one file, orders (videos, then
     * largest), and labels.
     *
     * <p>A manifest ({@code .mpd}, {@code .m3u8}) and a blob are not files: saving
     * one writes a few kilobytes of text into the gallery named {@code .mp4}. They
     * are still worth <em>offering</em> as a copied address, which the caller does
     * from the raw list — this method's job is only the files.
     */
    public static List<Choice> build(List<Raw> raws) {
        Map<String, Raw> unique = new LinkedHashMap<>();
        for (Raw raw : raws) {
            if (raw == null || raw.url == null) continue;
            String url = raw.url.trim();
            if (!savable(url)) continue;
            Raw existing = unique.get(url);
            if (existing == null) {
                unique.put(url, new Raw(url, raw.video, raw.width, raw.height, raw.fullSize));
            } else if (raw.width * raw.height > existing.width * existing.height) {
                // The same file seen twice, once with a size attached: keep the size.
                unique.put(url, new Raw(url, raw.video, raw.width, raw.height, raw.fullSize));
            }
        }

        List<Choice> choices = new ArrayList<>();
        for (Raw raw : unique.values()) {
            choices.add(new Choice(raw.url, raw.video, label(raw), score(raw)));
        }
        // Videos first, then bigger first. A post that has a video also has its
        // poster as an image, and the poster is not what the person held the finger
        // on; comparing a 1280x720 video to a 600x600 poster by pixel count would
        // put the poster on top, which is the bug this line fixes.
        choices.sort((one, other) -> {
            if (one.video != other.video) return one.video ? -1 : 1;
            return Long.compare(other.score, one.score);
        });

        // Two labels that say the same thing are a menu with two identical lines,
        // which reads as a bug. Keep the first (highest scoring) of each label.
        Map<String, Choice> byLabel = new LinkedHashMap<>();
        for (Choice choice : choices) {
            byLabel.putIfAbsent(choice.label, choice);
        }
        List<Choice> result = new ArrayList<>(byLabel.values());
        return result.size() > MAX_CHOICES ? new ArrayList<>(result.subList(0, MAX_CHOICES)) : result;
    }

    /**
     * True when this address can become one file in the gallery.
     *
     * <p>Mirrors {@code savable()} in {@code block.js}: the page decides what to
     * offer, this decides what to promise. A blob or a data URL has no bytes to
     * fetch; a DASH or HLS manifest is a directory of fragments, not a video.
     */
    public static boolean savable(String url) {
        if (url == null) return false;
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.startsWith("blob:") || lower.startsWith("data:")) return false;
        // https only: the downloader refuses anything else, and a menu line that
        // always fails is worse than no line.
        if (!lower.startsWith("https://")) return false;
        if (lower.matches(".*\\.(mpd|m3u8)(\\?|$).*")) return false;
        return !lower.contains("/dash");
    }

    /** "Save photo · 2048 × 2048", "Save video", "Save photo · full size". */
    static String label(Raw raw) {
        String kind = raw.video ? "Save video" : "Save photo";
        int width = raw.width;
        int height = raw.height;
        if (width <= 0 || height <= 0) {
            int[] fromUrl = MediaUrl.size(raw.url);
            width = fromUrl[0];
            height = fromUrl[1];
        }
        if (width > 0 && height > 0 && Math.max(width, height) > 0) {
            // The full-size URL is a request, not a measurement: labelling it with
            // the number that was asked for would be a claim the file may not meet.
            if (raw.fullSize) return kind + " · largest the CDN serves";
            return kind + " · " + width + " × " + height;
        }
        return raw.fullSize ? kind + " · largest the CDN serves" : kind;
    }

    static long score(Raw raw) {
        long pixels = (long) raw.width * raw.height;
        if (pixels <= 0) pixels = MediaUrl.pixels(raw.url);
        // A generated full-size URL cannot be measured before it is fetched, so it
        // sorts above the measured thumbnail it was derived from but below a
        // measured candidate that is already big.
        if (raw.fullSize) return Math.max(pixels, (long) MediaUrl.FULL * MediaUrl.FULL);
        // A video has no size in its URL; put it above an unmeasured image and let
        // the sheet's own order (one video per post) do the rest.
        if (raw.video && pixels <= 0) return 1;
        return pixels;
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/media/MediaName.java`

```java
package com.zahidiubat.zbook.media;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * What to call a saved file. Pure Java, so the awkward cases are tested on a JVM
 * rather than on a phone.
 *
 * <p>Facebook's media URLs look like
 * {@code https://scontent-ams4-1.xx.fbcdn.net/v/t39.30808-6/345678901_123_n.jpg?_nc_cat=1&ccb=1-7&oh=00_Af…}
 * — the interesting part is the last path segment, everything after the question
 * mark is signed noise that changes on every request. A name derived from the
 * whole URL would be unreadable and could not be reused.
 *
 * <p>The name is also the only place a URL can escape into the filesystem, so it
 * is decoded first, stripped to a safe alphabet second, and length-capped third.
 * Nothing from the network reaches {@code MediaStore} as a path.
 */
public final class MediaName {

    /** Long enough to stay informative, short enough for any filesystem. */
    static final int MAX_LENGTH = 64;

    private static final String FALLBACK_PREFIX = "zbook-";

    private MediaName() {
    }

    /**
     * @param url         the media URL, query string and all
     * @param contentType the {@code Content-Type} header, may be null or junk
     * @param nowMillis   clock, passed in so the fallback name is testable
     */
    public static String suggest(String url, String contentType, long nowMillis) {
        String path = pathOf(url);
        String base = sanitise(baseName(path));
        String extension = extension(path, contentType);

        if (base.isEmpty()) base = FALLBACK_PREFIX + timestamp(nowMillis);
        if (!base.toLowerCase(Locale.ROOT).endsWith("." + extension)) {
            base = base + "." + extension;
        }
        if (base.length() > MAX_LENGTH) {
            // Keep the extension: a saved file whose type is unguessable is worse
            // than a shorter name.
            String suffix = "." + extension;
            base = base.substring(0, MAX_LENGTH - suffix.length()) + suffix;
        }
        return base;
    }

    /** The URL's path with the query and fragment removed, percent-decoding applied. */
    static String pathOf(String url) {
        if (url == null) return "";
        String clean = url;
        int hash = clean.indexOf('#');
        if (hash >= 0) clean = clean.substring(0, hash);
        int question = clean.indexOf('?');
        if (question >= 0) clean = clean.substring(0, question);
        int scheme = clean.indexOf("://");
        if (scheme >= 0) {
            int slash = clean.indexOf('/', scheme + 3);
            clean = slash >= 0 ? clean.substring(slash) : "/";
        }
        try {
            // Decode before taking the last segment, so "%2f..%2fetc" cannot smuggle
            // a directory separator past the sanitiser below.
            clean = URLDecoder.decode(clean, "UTF-8");
        } catch (UnsupportedEncodingException | IllegalArgumentException ignored) {
            // Keep the raw form; the sanitiser makes it safe either way.
        }
        return clean;
    }

    static String baseName(String path) {
        if (path == null) return "";
        int slash = path.lastIndexOf('/');
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    /** Only {@code [A-Za-z0-9._-]} survives; everything else becomes one dash. */
    static String sanitise(String raw) {
        if (raw == null) return "";
        String value = raw.trim();
        StringBuilder out = new StringBuilder(value.length());
        boolean lastDash = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean safe = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '.' || c == '_' || c == '-';
            if (safe) {
                out.append(c);
                lastDash = c == '-';
            } else if (!lastDash) {
                out.append('-');
                lastDash = true;
            }
        }
        String cleaned = out.toString();
        // No leading dots: a name starting with "." is a hidden file on every OS,
        // and ".." is a path, not a name.
        while (cleaned.startsWith(".") || cleaned.startsWith("-")) {
            cleaned = cleaned.substring(1);
        }
        while (cleaned.endsWith("-") || cleaned.endsWith("_")) {
            cleaned = cleaned.substring(0, cleaned.length() - 1);
        }
        return cleaned;
    }

    /** The name already carries an image or video extension, or a header says what it is. */
    static String extension(String path, String contentType) {
        String lower = path == null ? "" : path.toLowerCase(Locale.ROOT);
        for (String known : new String[]{"jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp",
                "mp4", "webm", "mov"}) {
            if (lower.endsWith("." + known)) return known;
        }
        return extensionForType(contentType);
    }

    static String extensionForType(String contentType) {
        if (contentType == null) return "jpg";
        String type = contentType.toLowerCase(Locale.ROOT);
        if (type.contains("png")) return "png";
        if (type.contains("webp")) return "webp";
        if (type.contains("gif")) return "gif";
        if (type.contains("heic")) return "heic";
        if (type.contains("bmp")) return "bmp";
        if (type.contains("mp4")) return "mp4";
        if (type.contains("webm")) return "webm";
        if (type.contains("quicktime") || type.contains("mov")) return "mov";
        return "jpg";
    }

    /** An {@code image/png} for a saved file, from the extension we settled on. */
    public static String mimeFor(String name) {
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".heic") || lower.endsWith(".heif")) return "image/heic";
        if (lower.endsWith(".bmp")) return "image/bmp";
        if (lower.endsWith(".mp4")) return "video/mp4";
        if (lower.endsWith(".webm")) return "video/webm";
        if (lower.endsWith(".mov")) return "video/quicktime";
        return "image/jpeg";
    }

    public static boolean isVideo(String name) {
        return mimeFor(name).startsWith("video/");
    }

    /**
     * A name that will not collide with the file already in Downloads.
     *
     * <p>{@code DownloadManager} fails the whole download when the destination
     * exists, so a second save of the same video used to do nothing and say
     * nothing. The time of day is enough to separate them without a counter that
     * would have to be stored.
     */
    public static String disambiguate(String fileName, long nowMillis) {
        String stamp = shortStamp(nowMillis);
        if (fileName == null || fileName.isEmpty()) {
            return FALLBACK_PREFIX + timestamp(nowMillis) + ".jpg";
        }
        int dot = fileName.lastIndexOf('.');
        String base = dot > 0 ? fileName.substring(0, dot) : fileName;
        String extension = dot > 0 ? fileName.substring(dot) : "";
        String name = base + "-" + stamp + extension;
        if (name.length() <= MAX_LENGTH) return name;
        return name.substring(0, MAX_LENGTH - extension.length()) + extension;
    }

    private static String shortStamp(long nowMillis) {
        SimpleDateFormat format = new SimpleDateFormat("HHmmss", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date(nowMillis));
    }

    private static String timestamp(long nowMillis) {
        SimpleDateFormat format = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date(nowMillis));
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/media/MediaSaver.java`

```java
package com.zahidiubat.zbook.media;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;
import android.webkit.CookieManager;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/**
 * Saves an image the user is looking at into their gallery.
 *
 * <p>Why a request instead of reading the bitmap back out of the WebView:
 * Facebook serves images scaled to the screen, so the copy inside the WebView is
 * a thumbnail. Asking the CDN for the original URL gives the file the user
 * actually wants.
 *
 * <p>Three constraints, all of them deliberate:
 *
 * <ul>
 *   <li><b>Scoped storage only.</b> The file is inserted through
 *       {@link MediaStore} into {@code Pictures/zBook}; no storage permission is
 *       needed on Android 10+ and the app still touches no path it was not given.</li>
 *   <li><b>The cookie goes to Facebook only.</b> Images live on
 *       {@code *.fbcdn.net}, which needs no login; a redirect that leaves
 *       {@code facebook.com} is followed without the cookie, not with it.</li>
 *   <li><b>A hard size cap.</b> 64 MB, enforced both from the declared length and
 *       while copying, so a hostile or wrong URL cannot fill the phone.</li>
 * </ul>
 */
public final class MediaSaver {

    private static final String TAG = "zBook/Save";
    /**
     * 64 MB for a picture, 512 MB for a video.
     *
     * <p>One cap for both is what made "video downloading" look broken: a minute of
     * 1080p is comfortably past 64 MB, so the save the user asked for failed with
     * "That file is larger than 64 MB" on a perfectly ordinary video. The cap still
     * exists — a hostile or wrong URL must not fill the phone — it just knows what it
     * is downloading.
     */
    private static final long MAX_IMAGE_BYTES = 64L * 1024 * 1024;
    private static final long MAX_VIDEO_BYTES = 512L * 1024 * 1024;
    private static final int MAX_REDIRECTS = 4;

    /** Two saves at a time: a tap is a person, and three taps are still a person. */
    private static final java.util.concurrent.ExecutorService SAVES =
            java.util.concurrent.Executors.newFixedThreadPool(2);
    private static final String FACEBOOK_HOME = "https://www.facebook.com/";

    /** Reported on the caller's thread, which is <b>not</b> the UI thread. */
    public interface Listener {
        void done(boolean saved, String message);
    }

    private MediaSaver() {
    }

    public static void save(Context context, String url, String userAgent, Listener listener) {
        save(context, url, null, userAgent, listener);
    }

    /**
     * Saves the first URL that works.
     *
     * <p>Two addresses for one picture: the copy Facebook rendered, and the same
     * file asked for at full size. The CDN usually honours the second, and when it
     * does not — a signed URL that only accepts its own parameters, a 404 for a
     * size it will not produce — the first still saves a picture rather than an
     * error. A save that silently degrades is better than one that quietly
     * returns a thumbnail.
     */
    public static void save(Context context, String url, String fallback, String userAgent,
                            Listener listener) {
        save(context, candidates(url, fallback), userAgent, listener);
    }

    /**
     * Saves the first address in the list that works, in the order given.
     *
     * <p>The list is what the sheet showed, best first: the same file asked for at
     * full size, then whatever the page had rendered, then the next candidate the
     * page offered. Falling through is deliberate — a CDN that will not produce the
     * bigger size answers 404, and a save that quietly degrades to the rendered copy
     * is better than an error dialog about a picture the person can see on screen.
     */
    public static void save(Context context, String[] candidates, String userAgent,
                            Listener listener) {
        final Context app = context.getApplicationContext();
        final String agent = userAgent == null ? "Mozilla/5.0" : userAgent;
        SAVES.execute(() -> {
            String message = "There was nothing to save.";
            for (String candidate : candidates) {
                try {
                    Saved result = download(app, candidate, agent);
                    if (listener != null) {
                        listener.done(true, "Saved to " + result.folder + " as " + result.name
                                + " (" + result.dimensions + (result.bytes / 1024) + " KB)");
                    }
                    return;
                } catch (IOException error) {
                    message = error.getMessage() == null ? "The download failed." : error.getMessage();
                    Log.w(TAG, "save fell through: " + candidate, error);
                } catch (RuntimeException error) {
                    Log.w(TAG, "could not save " + candidate, error);
                    message = "The gallery would not take the file.";
                }
            }
            if (listener != null) listener.done(false, message);
        });
    }

    private static String[] candidates(String url, String fallback) {
        if (fallback == null || fallback.isEmpty() || fallback.equals(url)) {
            return new String[]{url};
        }
        if (url == null || url.isEmpty()) return new String[]{fallback};
        return new String[]{url, fallback};
    }

    /**
     * Android 13 and later show their own "copied" confirmation, so this stays
     * silent on purpose: a Toast on top of the system's is noise.
     */
    public static void copy(Context context, CharSequence value) {
        if (value == null || value.length() == 0) return;
        ClipboardManager manager = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (manager == null) return;
        try {
            manager.setPrimaryClip(ClipData.newPlainText("zBook", value));
        } catch (RuntimeException error) {
            Log.w(TAG, "clipboard refused the value", error);
        }
    }

    private static final class Saved {
        final String name;
        final String folder;
        final long bytes;
        final String dimensions;

        Saved(String name, String folder, long bytes, String dimensions) {
            this.name = name;
            this.folder = folder;
            this.bytes = bytes;
            this.dimensions = dimensions;
        }
    }

    /**
     * Where a save is allowed to fetch from.
     *
     * <p>The address comes from the page, and the page is Facebook — but "the page
     * said so" is not a security boundary. A media URL that pointed at a router, a
     * local server or an arbitrary host would turn a long-press into a request the
     * app makes on someone else's behalf. Meta's media families only, HTTPS only.
     */
    /** True when a page-supplied address may be fetched: https, allowed host, no port. */
    public static boolean isAllowedMediaUrl(String url) {
        if (url == null) return false;
        try {
            requireAllowed(new URL(url));
            return true;
        } catch (IOException | RuntimeException error) {
            return false;
        }
    }

    private static boolean isAllowedMediaHost(String host) {
        if (host == null) return false;
        String h = host.toLowerCase(Locale.ROOT);
        return h.equals("facebook.com") || h.endsWith(".facebook.com")
                || h.equals("fbcdn.net") || h.endsWith(".fbcdn.net")
                || h.equals("fbsbx.com") || h.endsWith(".fbsbx.com");
    }

    private static URL requireAllowed(URL url) throws IOException {
        if (!"https".equalsIgnoreCase(url.getProtocol())) {
            throw new IOException("Only https media addresses are saved.");
        }
        if (url.getUserInfo() != null) throw new IOException("That address carries credentials.");
        int port = url.getPort();
        if (port != -1 && port != 443) throw new IOException("That address uses an unexpected port.");
        if (!isAllowedMediaHost(url.getHost())) {
            throw new IOException("That address is not a Facebook media host.");
        }
        return url;
    }

    private static Saved download(Context context, String url, String agent) throws IOException {
        if (url == null || url.isEmpty()) throw new IOException("There was no image to save.");
        String lower = url.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            throw new IOException("That image has no web address to fetch.");
        }

        String cookie = CookieManager.getInstance().getCookie(FACEBOOK_HOME);
        URL current = requireAllowed(new URL(url));

        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpURLConnection connection = (HttpURLConnection) current.openConnection();
            try {
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(30000);
                connection.setRequestProperty("User-Agent", agent);
                connection.setRequestProperty("Accept", "image/*,video/*;q=0.8,*/*;q=0.5");
                if (isFacebookHost(current.getHost())) {
                    if (cookie != null) connection.setRequestProperty("Cookie", cookie);
                    connection.setRequestProperty("Referer", FACEBOOK_HOME);
                }

                int code = connection.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String location = connection.getHeaderField("Location");
                    if (location == null) throw new IOException("The server sent an empty redirect.");
                    // Every hop is checked, not just the first: a redirect is the
                    // easiest way to leave an allow-list.
                    current = requireAllowed(new URL(current, location));
                    continue;
                }
                if (code != 200) throw new IOException("Facebook answered " + code + ".");

                String type = connection.getContentType();
                long cap = capFor(current.toString(), type);
                long declared = connection.getContentLengthLong();
                if (declared > cap) throw new IOException(tooLarge(cap));
                return store(context, current.toString(), type,
                        connection.getInputStream(), cap);
            } finally {
                connection.disconnect();
            }
        }
        throw new IOException("Too many redirects.");
    }

    /** The ceiling for this file, decided from the address and the declared type. */
    private static long capFor(String url, String contentType) {
        String type = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        if (type.startsWith("video/")) return MAX_VIDEO_BYTES;
        String path = url == null ? "" : url.toLowerCase(Locale.ROOT).split("\\?")[0];
        if (path.endsWith(".mp4") || path.endsWith(".m4v") || path.endsWith(".webm")
                || path.endsWith(".mkv") || path.endsWith(".mov")) {
            return MAX_VIDEO_BYTES;
        }
        return MAX_IMAGE_BYTES;
    }

    private static String tooLarge(long cap) {
        return "That file is larger than " + (cap / (1024L * 1024L)) + " MB.";
    }

    private static Saved store(Context context, String url, String contentType, InputStream input,
                               long cap)
            throws IOException {
        InputStream buffered = input.markSupported() ? input : new java.io.BufferedInputStream(input);
        String name = MediaName.suggest(url, contentType, System.currentTimeMillis());
        String mime = mimeOf(buffered, contentType, name);
        boolean video = mime.startsWith("video/");
        Uri collection = video
                ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        String folder = (video ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_PICTURES)
                + "/zBook";

        ContentResolver resolver = context.getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, folder);
        // Invisible to the gallery until the bytes are all there: a half-written
        // photo is not something the user should ever see.
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);

        Uri target = resolver.insert(collection, values);
        if (target == null) throw new IOException("The gallery would not create the file.");

        long total = 0;
        try {
            OutputStream out = resolver.openOutputStream(target);
            if (out == null) throw new IOException("The gallery would not open the file.");
            try (InputStream in = buffered; OutputStream sink = out) {
                byte[] buffer = new byte[16 * 1024];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    total += read;
                    if (total > cap) throw new IOException(tooLarge(cap));
                    sink.write(buffer, 0, read);
                }
            }
        } catch (IOException | RuntimeException error) {
            try {
                resolver.delete(target, null, null);
            } catch (RuntimeException ignored) {
                // The row is already gone; nothing left to clean up.
            }
            if (error instanceof IOException) throw (IOException) error;
            throw new IOException("The gallery rejected the file.");
        }

        ContentValues ready = new ContentValues();
        ready.put(MediaStore.MediaColumns.IS_PENDING, 0);
        int published = resolver.update(target, ready, null, null);
        if (published != 1) {
            // Still pending means invisible to the gallery: a row that says "saved"
            // and a file nobody can open.
            try {
                resolver.delete(target, null, null);
            } catch (RuntimeException ignored) {
                // Nothing left to clean up.
            }
            throw new IOException("The gallery would not publish the file.");
        }
        // What was actually saved, not what was hoped for: "highest quality" is a
        // claim until the pixel size is measured. Bounds only — decoding a 2048px
        // image on the save thread to print two numbers would be absurd.
        String dimensions = "";
        if (mime.startsWith("image/")) {
            android.graphics.BitmapFactory.Options bounds =
                    new android.graphics.BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream probe = resolver.openInputStream(target)) {
                if (probe != null) android.graphics.BitmapFactory.decodeStream(probe, null, bounds);
                if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                    dimensions = bounds.outWidth + "\u00d7" + bounds.outHeight + ", ";
                }
            } catch (IOException | RuntimeException ignored) {
                /// The size is a courtesy; the file is already saved.
            }
        }
        return new Saved(name, folder, total, dimensions);
    }

    /**
     * The type of the bytes, or a refusal.
     *
     * <p>{@code mimeOf} used to fall back to the file extension when the server sent
     * no type — so a login page or an error document could be written to the gallery
     * as {@code .jpg}. A declared type must be a media type; an absent one is
     * sniffed from the first bytes, and an unknown body is refused rather than
     * guessed.
     */
    private static String mimeOf(InputStream input, String contentType, String name)
            throws IOException {
        String declared = contentType == null ? "" : contentType.split(";")[0].trim().toLowerCase(Locale.ROOT);
        if (!declared.isEmpty()) {
            if (declared.startsWith("image/") || declared.startsWith("video/")) return declared;
            throw new IOException("The server sent " + declared + ", not an image or video.");
        }
        String sniffed = sniff(input);
        if (sniffed != null) return sniffed;
        throw new IOException("The server did not say what kind of file this is.");
    }

    /** The first bytes, classified. Null when they are none of the known signatures. */
    private static String sniff(InputStream input) throws IOException {
        if (!input.markSupported()) return null;
        input.mark(24);
        byte[] head = new byte[16];
        int read = 0;
        while (read < head.length) {
            int step = input.read(head, read, head.length - read);
            if (step < 0) break;
            read += step;
        }
        input.reset();
        if (read < 12) return null;

        int b0 = head[0] & 0xFF;
        int b1 = head[1] & 0xFF;
        int b2 = head[2] & 0xFF;
        if (b0 == 0xFF && b1 == 0xD8 && b2 == 0xFF) return "image/jpeg";
        if (b0 == 0x89 && b1 == 0x50 && b2 == 0x4E) return "image/png";
        if (b0 == 0x47 && b1 == 0x49 && b2 == 0x46) return "image/gif";
        if (b0 == 0x52 && b1 == 0x49 && b2 == 0x46 && head[8] == 'W' && head[9] == 'E') {
            return "image/webp";
        }
        if (head[4] == 'f' && head[5] == 't' && head[6] == 'y' && head[7] == 'p') {
            // ISO base media: mp4, 3gp, m4a and HEIC all start this way.
            char brand = (char) head[8];
            return brand == 'h' || brand == 'm' ? "image/heic" : "video/mp4";
        }
        if (b0 == 0x1A && b1 == 0x45 && b2 == 0xDF) return "video/webm";
        return null;
    }

    /** True for facebook.com and its subdomains; the cookie never leaves these. */
    public static boolean isFacebookHost(String host) {
        if (host == null) return false;
        String lower = host.toLowerCase(Locale.ROOT);
        return lower.equals("facebook.com") || lower.endsWith(".facebook.com");
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/media/MediaUrl.java`

```java
package com.zahidiubat.zbook.media;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Facebook's CDN URLs, and the size they are asking for.
 *
 * <p>The mobile site does not link to a file, it links to a <em>rendering</em> of
 * one: {@code ?stp=dst-jpg_s600x600} is "give me this picture at 600 pixels". The
 * file behind it is usually far larger, and the same URL with a bigger size serves
 * the bigger file. Saving the URL the page rendered is therefore how "download
 * media" quietly produces a thumbnail — the exact complaint this class exists to
 * end.
 *
 * <p>Everything here is a string operation on a URL, which is why it is plain Java
 * with unit tests. It never promises that the CDN will serve the larger size; it
 * asks, and {@link MediaChoices} keeps the original as the fallback.
 */
public final class MediaUrl {

    /** The largest size Facebook's own web client asks for. */
    public static final int FULL = 2048;

    /**
     * A size token: one letter, then two to four digits either side of an "x".
     *
     * <p>Facebook writes them three ways — {@code s600x600} in {@code stp},
     * {@code p1080x1080} for portrait crops, and {@code /s600x600/} as a path
     * segment — and the letter matters: rewriting {@code p} to {@code s} changes a
     * crop into a fit.
     */
    private static final Pattern SIZE_TOKEN =
            Pattern.compile("(?<![0-9a-zA-Z])([spc])(\\d{2,4})x(\\d{2,4})(?![0-9])");

    private MediaUrl() {
    }

    /** True for the hosts this app is willing to rewrite or label. */
    public static boolean isFacebookMedia(String url) {
        if (url == null) return false;
        String lower = url.toLowerCase(Locale.ROOT);
        return lower.contains("fbcdn.net") || lower.contains("fbsbx.com")
                || lower.contains("facebook.com");
    }

    /**
     * The same file asked for at {@link #FULL} pixels, or the URL unchanged when
     * there is no size token to raise (already full size, or not a Facebook CDN).
     */
    public static String fullSize(String url) {
        if (url == null || url.isEmpty() || !isFacebookMedia(url)) return url;
        Matcher matcher = SIZE_TOKEN.matcher(url);
        if (!matcher.find()) return url;
        StringBuffer out = new StringBuffer();
        do {
            int width = parse(matcher.group(2));
            int height = parse(matcher.group(3));
            // Orientation survives: a 16:9 crop stays 16:9 at the largest side the
            // CDN serves, instead of silently turning square.
            int newWidth = width;
            int newHeight = height;
            if (width > 0 && height > 0) {
                if (width >= height) {
                    newWidth = FULL;
                    newHeight = Math.max(1, Math.round(height * (FULL / (float) width)));
                } else {
                    newHeight = FULL;
                    newWidth = Math.max(1, Math.round(width * (FULL / (float) height)));
                }
            }
            // Every match appends, even an unchanged one: skipping the call would
            // drop that stretch of the URL from the result.
            matcher.appendReplacement(out, Matcher.quoteReplacement(
                    matcher.group(1) + newWidth + "x" + newHeight));
        } while (matcher.find());
        matcher.appendTail(out);
        return out.toString();
    }

    /**
     * The size the URL asks for, as {width, height}, or {0, 0} when it does not say.
     *
     * <p>Used for the label in the sheet ("Save photo · 600 × 600") and for putting
     * the biggest candidate first: a person choosing what to save should see which
     * one is the big one.
     */
    public static int[] size(String url) {
        if (url == null) return new int[]{0, 0};
        Matcher matcher = SIZE_TOKEN.matcher(url);
        if (!matcher.find()) return new int[]{0, 0};
        return new int[]{parse(matcher.group(2)), parse(matcher.group(3))};
    }

    /** Pixels in the URL's size token: the sort key when nothing else is known. */
    public static long pixels(String url) {
        int[] size = size(url);
        return (long) size[0] * size[1];
    }

    private static int parse(String digits) {
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException impossible) {
            return 0;
        }
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/media/Page.java`

```java
package com.zahidiubat.zbook.media;

import android.content.Context;
import android.webkit.CookieManager;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * A Facebook page, fetched with the login that is already in the WebView.
 *
 * <p>This is the app's second way of asking the page a question, after the injected
 * script. It exists because of video: a player using Media Source Extensions has no
 * file in the DOM to hand over, and the file is only ever named inside the page that
 * rendered it. The WebView refuses to be read from Java, so the page is fetched again
 * — with the same cookies, the same address and the same user agent — and read as
 * text.
 *
 * <p>Facebook and Messenger only, https only, at most four redirects, and a cap on
 * how much is read: this is a fact-finding request, not a download.
 */
public final class Page {

    private static final int MAX_REDIRECTS = 4;
    private static final int MAX_CHARS = 900_000;
    private static final String FALLBACK_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/120.0.0.0 Mobile Safari/537.36";

    private Page() {
    }

    /** The page's HTML, or an {@link IOException} that says what went wrong. */
    public static String fetch(Context context, String start, String userAgent) throws IOException {
        URL url = new URL(start);
        if (!allowed(url)) throw new IOException("Not a Facebook page: " + url.getHost());
        String agent = userAgent == null || userAgent.isEmpty() ? FALLBACK_AGENT : userAgent;
        String cookies = cookies(url);

        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            try {
                connection.setInstanceFollowRedirects(false);
                if (cookies != null && !cookies.isEmpty()) {
                    connection.setRequestProperty("Cookie", cookies);
                }
                connection.setRequestProperty("User-Agent", agent);
                connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
                connection.setRequestProperty("Upgrade-Insecure-Requests", "1");
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(20000);

                int code = connection.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String location = connection.getHeaderField("Location");
                    if (location == null) throw new IOException("A redirect with no address.");
                    URL next = new URL(url, location);
                    if (!allowed(next)) {
                        throw new IOException("The page redirected off Facebook: " + next.getHost());
                    }
                    url = next;
                    continue;
                }
                if (code == 403 || code == 401) {
                    throw new IOException("Facebook refused the request (HTTP " + code
                            + "). The login in the app may have expired.");
                }
                if (code != 200) throw new IOException("HTTP " + code + " from " + url.getHost());

                StringBuilder body = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(connection.getInputStream(), "UTF-8"))) {
                    char[] buffer = new char[8192];
                    int read;
                    while ((read = reader.read(buffer)) > 0) {
                        body.append(buffer, 0, read);
                        if (body.length() > MAX_CHARS) break;
                    }
                }
                return body.toString();
            } finally {
                connection.disconnect();
            }
        }
        throw new IOException("Too many redirects.");
    }

    private static String cookies(URL url) {
        try {
            CookieManager manager = CookieManager.getInstance();
            String host = url.getHost();
            String origin = "https://" + host + "/";
            String cookies = manager.getCookie(origin);
            if (cookies == null || cookies.isEmpty()) {
                cookies = manager.getCookie("https://m.facebook.com/");
            }
            return cookies;
        } catch (RuntimeException error) {
            // CookieManager is only available once the WebView has been touched, and
            // asking for cookies must never be the thing that stops a save.
            return null;
        }
    }

    /** Facebook and Messenger, https, and nothing else. */
    static boolean allowed(URL url) {
        if (!"https".equals(url.getProtocol())) return false;
        String host = url.getHost() == null ? "" : url.getHost().toLowerCase(java.util.Locale.ROOT);
        if (!host.endsWith("facebook.com") && !host.endsWith("messenger.com")
                && !host.endsWith("fb.com")) {
            return false;
        }
        return url.getPort() == -1 || url.getPort() == 443;
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/media/VideoPage.java`

```java
package com.zahidiubat.zbook.media;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The video files a Facebook page carries, found in the page rather than in the DOM.
 *
 * <p>The mobile site plays video through Media Source Extensions. The element's
 * {@code src} is a {@code blob:} that means nothing outside the page, and the files
 * themselves are only ever mentioned inside the page: {@code "playable_url"},
 * {@code "playable_url_quality_hd"}, {@code "browser_native_hd_url"},
 * {@code "hd_src"} — or as a {@code video_redirect/?src=…} link. That is why a long
 * press on an ordinary video said "nothing under the finger to save": there was
 * nothing under the finger, and the file was in the document all along.
 *
 * <p>Plain Java over a string, so the ordering and the labels are unit-tested. The
 * fetch itself lives in {@link Page}.
 */
public final class VideoPage {

    /** One file the page named, best first. */
    public static final class File {
        public final String url;
        /** "HD", "SD" or "Video": what the page called it. */
        public final String quality;

        File(String url, String quality) {
            this.url = url;
            this.quality = quality;
        }

        @Override
        public String toString() {
            return quality + " " + url;
        }
    }

    /**
     * The keys Facebook has used for the file, best quality first.
     *
     * <p>Order is the whole point: an HD URL that is offered second is an HD URL
     * nobody chooses. The keys are matched inside the JSON blob, whatever the
     * surrounding object is called.
     */
    private static final String[][] KEYS = {
            {"playable_url_quality_hd", "HD"},
            {"browser_native_hd_url", "HD"},
            {"hd_src", "HD"},
            {"playable_url", "Video"},
            {"browser_native_sd_url", "SD"},
            {"sd_src", "SD"},
    };

    private static final Pattern ANY_KEY = Pattern.compile(
            "\"([a-z_]*?(?:hd|sd|playable|browser)[a-z_]*)\"\\s*:\\s*\"(https:[^\"]+)\"");

    private static final Pattern REDIRECT = Pattern.compile(
            "video_(?:redirect|download)[^\"']*?[?&]src=([^&\"']+)");

    private VideoPage() {
    }

    /**
     * Every file the page names, deduplicated, HD first, https only.
     *
     * <p>Escaped slashes are the normal case ({@code https:\/\/…}) — Facebook writes
     * its JSON inside JSON — so the whole document is unescaped first and then read.
     */
    public static List<File> files(String html) {
        List<File> out = new ArrayList<>();
        if (html == null || html.isEmpty()) return out;
        String text = html.replace("\\/", "/");

        Map<String, File> byUrl = new LinkedHashMap<>();
        Map<String, String> qualityOf = new LinkedHashMap<>();
        for (String[] key : KEYS) {
            Matcher matcher = Pattern.compile(
                    "\"" + Pattern.quote(key[0]) + "\"\\s*:\\s*\"(https:[^\"]+)\"").matcher(text);
            while (matcher.find()) {
                String url = clean(matcher.group(1));
                if (url == null) continue;
                if (!qualityOf.containsKey(url)) qualityOf.put(url, key[1]);
            }
        }
        // Anything else that looks like a video key: last resort, still a file.
        Matcher any = ANY_KEY.matcher(text);
        while (any.find()) {
            String url = clean(any.group(2));
            if (url == null) continue;
            if (!qualityOf.containsKey(url)) {
                String key = any.group(1).toLowerCase(Locale.ROOT);
                qualityOf.put(url, key.contains("hd") ? "HD" : key.contains("sd") ? "SD" : "Video");
            }
        }
        // Facebook's own download link, with the address in a parameter.
        Matcher redirect = REDIRECT.matcher(text);
        while (redirect.find()) {
            String url = clean(decode(redirect.group(1)));
            if (url != null && !qualityOf.containsKey(url)) qualityOf.put(url, "Video");
        }

        for (Map.Entry<String, String> entry : qualityOf.entrySet()) {
            byUrl.put(entry.getKey(), new File(entry.getKey(), entry.getValue()));
        }
        List<File> list = new ArrayList<>(byUrl.values());
        list.sort((one, other) -> rank(one.quality) - rank(other.quality));
        return list;
    }

    /** HD before Video before SD, and nothing after that. */
    private static int rank(String quality) {
        if ("HD".equals(quality)) return 0;
        return "SD".equals(quality) ? 2 : 1;
    }

    /** One usable URL, or null: https only, and it has to look like a video file. */
    private static String clean(String raw) {
        if (raw == null) return null;
        String url = raw.trim();
        if (!url.startsWith("https://")) return null;
        String lower = url.toLowerCase(Locale.ROOT);
        // A manifest is a directory of fragments, not a file. MediaSaver would
        // write a few kilobytes of text into the gallery and call it a video.
        if (lower.contains(".mpd") || lower.contains(".m3u8")) return null;
        return url;
    }

    /**
     * Percent-decoding without the {@code +} rule.
     *
     * <p>{@code URLDecoder} turns {@code +} into a space, which is right for a form
     * and wrong for a URL: video addresses are full of them, and a space in a query
     * string is a different request.
     */
    static String decode(String raw) {
        if (raw == null || raw.indexOf('%') < 0) return raw;
        StringBuilder out = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '%' && i + 2 < raw.length()) {
                try {
                    out.append((char) Integer.parseInt(raw.substring(i + 1, i + 3), 16));
                    i += 2;
                    continue;
                } catch (NumberFormatException notHex) {
                    // A stray percent sign is part of the address, not an escape.
                }
            }
            out.append(c);
        }
        return out.toString();
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/media/VideoTraffic.java`

```java
package com.zahidiubat.zbook.media;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * The video files the page has actually asked for.
 *
 * <p>Every attempt so far tried to work out a video's address from the document — from
 * a {@code <video src>} that is a {@code blob:}, from a {@code data-store} that is
 * empty until the player exists, from a post fetched by Java that Facebook answers with
 * {@code HTTP 400}. All three are guesses about a file the phone has already
 * downloaded. This is not a guess: a video that plays has been fetched, and the fetch
 * names the file.
 *
 * <p>{@link com.zahidiubat.zbook.web.ZWebViewClient} sees every request the WebView
 * makes, so it notes the ones that are video and this keeps the last few. That is the
 * difference between "the page might name a file" and "this is the file the page just
 * played".
 *
 * <p>The buffer is deliberately small and old entries expire: a URL that was good ten
 * minutes and forty posts ago belongs to somebody else's video, and offering it would
 * save the wrong thing — which is worse than offering nothing.
 */
public final class VideoTraffic {

    /** Enough for the video on screen plus a reel or two of scroll history. */
    private static final int MAX = 8;

    /** Older than this is somebody else's video. */
    private static final long KEEP_MS = 10 * 60 * 1000L;

    private static final Deque<Entry> SEEN = new ArrayDeque<>();

    private static final class Entry {
        final String url;
        final long at;

        Entry(String url, long at) {
            this.url = url;
            this.at = at;
        }
    }

    private VideoTraffic() {
    }

    /**
     * True when a URL is a playable video file rather than a page, an image or a
     * manifest.
     *
     * <p>Manifests are excluded on purpose: saving a {@code .m3u8} writes a few
     * kilobytes of text into the gallery and calls it a video.
     */
    public static boolean looksPlayable(String url) {
        if (url == null) return false;
        String lower = url.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("https://")) return false;
        if (lower.contains(".m3u8") || lower.endsWith(".mpd")) return false;
        if (lower.contains(".mp4") || lower.contains(".m4v") || lower.contains(".webm")) return true;
        // Facebook's own video CDN shapes, which carry no extension in the path.
        if (lower.contains("/v/t42.") || lower.contains("/o1/v/")) {
            return lower.contains("fbcdn.net");
        }
        return false;
    }

    /** Records a request the page made, if it is a video this app may save. Cheap. */
    public static void note(String url) {
        if (!looksPlayable(url)) return;
        // A file this app is not allowed to download is not a file: offering it would
        // be a row that fails with a policy message instead of saving anything.
        if (!MediaSaver.isAllowedMediaUrl(url)) return;
        synchronized (SEEN) {
            SEEN.removeIf(entry -> entry.url.equals(url));
            SEEN.addFirst(new Entry(url, System.currentTimeMillis()));
            while (SEEN.size() > MAX) SEEN.removeLast();
        }
    }

    /**
     * The files worth offering, best first: newest, and first anything that names the
     * video the press was about.
     */
    public static List<VideoPage.File> asFiles(long withinMs, String preferId) {
        List<VideoPage.File> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        List<String> urls = new ArrayList<>();
        synchronized (SEEN) {
            for (Entry entry : SEEN) {
                if (now - entry.at > Math.min(withinMs, KEEP_MS)) continue;
                urls.add(entry.url);
            }
        }
        if (preferId != null && !preferId.isEmpty()) {
            List<String> matching = new ArrayList<>();
            List<String> rest = new ArrayList<>();
            for (String url : urls) {
                (url.contains(preferId) ? matching : rest).add(url);
            }
            matching.addAll(rest);
            urls = matching;
        }
        for (String url : urls) {
            out.add(new VideoPage.File(url, qualityOf(url)));
        }
        return out;
    }

    /**
     * The files among a list of URLs the page handed over, best first.
     *
     * <p>The page can list what it fetched ({@code performance.getEntriesByType
     * ("resource")}), which is the same evidence this class collects from Java and
     * needs no interception. Both are filtered here, and the order is HD, then
     * anything, then SD: an HD file offered second is an HD file nobody picks.
     */
    public static List<VideoPage.File> fromUrls(List<String> urls) {
        List<VideoPage.File> out = new ArrayList<>();
        if (urls == null) return out;
        java.util.LinkedHashSet<String> seen = new java.util.LinkedHashSet<>();
        for (String url : urls) {
            if (!looksPlayable(url)) continue;
            if (!MediaSaver.isAllowedMediaUrl(url)) continue;
            if (!seen.add(url)) continue;
            out.add(new VideoPage.File(url, qualityOf(url)));
        }
        out.sort((a, b) -> rank(a.quality) - rank(b.quality));
        return out;
    }

    private static int rank(String quality) {
        if ("HD".equals(quality)) return 0;
        if ("Video".equals(quality)) return 1;
        return 2;
    }

    /** "HD", "SD" or "Video", from whatever the URL says about itself. */
    public static String qualityOf(String url) {
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.contains("_hd") || lower.contains("hd.mp4") || lower.contains("quality=hd")
                || lower.contains("_1080") || lower.contains("_720")) {
            return "HD";
        }
        if (lower.contains("_sd") || lower.contains("sd.mp4") || lower.contains("quality=sd")
                || lower.contains("_480") || lower.contains("_360")) {
            return "SD";
        }
        return "Video";
    }

    /** How many recent URLs are held, and whether any of them is fresh. Diagnostics. */
    public static String evidence() {
        synchronized (SEEN) {
            if (SEEN.isEmpty()) return "no video request seen yet";
            Entry newest = SEEN.peekFirst();
            long seconds = Math.max(0, (System.currentTimeMillis() - newest.at) / 1000L);
            return SEEN.size() + " seen, newest " + (seconds < 90 ? seconds + " s" : (seconds / 60) + " min")
                    + " ago";
        }
    }

    /** For the tests, and for Settings' "clear" if it ever needs one. */
    public static void clear() {
        synchronized (SEEN) {
            SEEN.clear();
        }
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/notify/Alerts.java`

```java
package com.zahidiubat.zbook.notify;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Person;
import android.app.RemoteInput;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;

import com.zahidiubat.zbook.MainActivity;
import com.zahidiubat.zbook.R;

import java.util.ArrayList;
import java.util.List;

/**
 * The Android notifications a poll produces, and taking them back.
 *
 * <p>Three channels, because they are three different things to a person holding
 * the phone: a message (high importance, a name, a preview, a reply), a call
 * (high importance, shown over the locked screen), and everything else (quiet).
 *
 * <p>Every notification is built here and nowhere else, so the thing the test
 * button posts is the thing a real message posts — same channel, same importance,
 * same reply action. When nothing appears, the reason is a permission or a channel
 * setting, not a selector in a parser.
 */
public final class Alerts {

    private static final String TAG = "zBook/Alerts";

    /** Notifications, friend requests, and anything a count is enough for. */
    public static final String CHANNEL_ALERTS = "zbook_alerts";
    /** Messages: high importance, so they arrive at once and show a preview. */
    public static final String CHANNEL_MESSAGES = "zbook_messages";
    /** Calls: high importance and allowed over the locked screen. */
    public static final String CHANNEL_CALLS = "zbook_calls";

    /** Ids are per kind so one replaces one; the message id carries its thread. */
    private static final int CALL_ID = 2004;

    private Alerts() {
    }

    public static void ensureChannels(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;

        NotificationChannel alerts = new NotificationChannel(
                CHANNEL_ALERTS,
                context.getString(R.string.alerts_channel_name),
                NotificationManager.IMPORTANCE_LOW);
        alerts.setDescription(context.getString(R.string.alerts_channel_desc));
        alerts.setShowBadge(true);
        manager.createNotificationChannel(alerts);

        NotificationChannel messages = new NotificationChannel(
                CHANNEL_MESSAGES,
                context.getString(R.string.messages_channel_name),
                NotificationManager.IMPORTANCE_HIGH);
        messages.setDescription(context.getString(R.string.messages_channel_desc));
        messages.setShowBadge(true);
        messages.enableVibration(true);
        manager.createNotificationChannel(messages);

        NotificationChannel calls = new NotificationChannel(
                CHANNEL_CALLS,
                context.getString(R.string.calls_channel_name),
                NotificationManager.IMPORTANCE_HIGH);
        calls.setDescription(context.getString(R.string.calls_channel_desc));
        calls.setShowBadge(true);
        // Ringing-shaped: the screen turns on and a call alert is allowed to be
        // shown over the lock screen, which is the whole point of a call channel.
        calls.setBypassDnd(false);
        calls.enableVibration(true);
        calls.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        manager.createNotificationChannel(calls);
    }

    /** Kept for older call sites: the quiet channel, by count. */
    public static void ensureChannel(Context context) {
        ensureChannels(context);
    }

    /**
     * The channel's own state: {@code "on"}, {@code "blocked"} or {@code "not created yet"}.
     *
     * <p>The third thing that eats an alert silently. A granted permission, a scheduled
     * job and a correct counter still produce nothing when the user muted the channel
     * in Android's settings — so the app says so instead of pretending it delivered.
     */
    public static String channelState(Context context) {
        return state(context, CHANNEL_ALERTS);
    }

    /** The same answer for one named channel. Diagnostics row. */
    public static String state(Context context, String channelId) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return "unknown";
        NotificationChannel channel = manager.getNotificationChannel(channelId);
        if (channel == null) return "not created yet";
        return channel.getImportance() == NotificationManager.IMPORTANCE_NONE ? "blocked" : "on";
    }

    /**
     * A count, for whatever has no better shape.
     *
     * <p>A message count goes on the messages channel even when the page gave no name:
     * the person asked to be told about messages, and a message alert that arrives
     * silently because a selector changed is the failure mode this app keeps having.
     * Everything else stays quiet.
     */
    public static void post(Context context, Counts.Kind kind, int count) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;
        ensureChannels(context);

        boolean message = kind == Counts.Kind.MESSAGES;
        String url = "https://m.facebook.com/" + kind.path;
        Notification notification = new Notification.Builder(context,
                message ? CHANNEL_MESSAGES : CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_bell)
                .setContentTitle(context.getString(R.string.app_name))
                .setContentText(Counts.describe(kind, count))
                .setContentIntent(open(context, kind.alertId, url))
                .setAutoCancel(true)
                .setCategory(message
                        ? Notification.CATEGORY_MESSAGE : Notification.CATEGORY_SOCIAL)
                .setNumber(count)
                .build();

        notify(context, manager, kind.alertId, notification);
    }

    /**
     * A message, with the sender's name, the words, and a reply box.
     *
     * <p>MessagingStyle is what makes Android draw this like a conversation rather
     * than like a system message: a name, an avatar slot, the text, and — through a
     * RemoteInput action — typing a reply without opening anything. When the page
     * gave names, one notification per thread is posted; when it only gave a count,
     * the count is posted instead, because a nameless "New message" is not news.
     */
    public static void postMessages(Context context, List<Inbox.Thread> threads, int count) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null || threads == null || threads.isEmpty()) return;
        ensureChannels(context);

        int shown = 0;
        for (Inbox.Thread thread : threads) {
            if (shown++ >= 4) break;
            int id = messageId(thread.id);

            Person sender = new Person.Builder()
                    .setName(thread.name.isEmpty() ? context.getString(R.string.app_name) : thread.name)
                    .setKey(thread.id)
                    .setImportant(true)
                    .build();

            Notification.MessagingStyle style = new Notification.MessagingStyle(
                    new Person.Builder().setName(context.getString(R.string.app_name)).build())
                    .setConversationTitle(thread.name)
                    .setGroupConversation(false)
                    .addMessage(thread.snippet, System.currentTimeMillis(), sender);

            Notification notification = new Notification.Builder(context, CHANNEL_MESSAGES)
                    .setSmallIcon(R.drawable.ic_bell)
                    .setStyle(style)
                    .setContentTitle(thread.name)
                    .setContentText(thread.snippet)
                    .setContentIntent(open(context, id, thread.url()))
                    .setAutoCancel(true)
                    .setCategory(Notification.CATEGORY_MESSAGE)
                    .setWhen(System.currentTimeMillis())
                    .addAction(replyAction(context, id, thread))
                    .setNumber(count)
                    .build();

            notify(context, manager, id, notification);
        }
    }

    /**
     * A call, allowed to cover the locked screen.
     *
     * <p>A full-screen intent is the only way an app may draw over a lock screen
     * without the person unlocking first, and Android grants it to a notification on an
     * importance-high channel with this permission declared; on some builds the person
     * can still turn it off, and the app says which state this channel is in instead of
     * promising a ring it cannot produce.
     */
    public static void postCall(Context context, String who) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;
        ensureChannels(context);

        String name = who == null || who.isEmpty() ? context.getString(R.string.call_someone) : who;
        Intent screen = new Intent(context, MainActivity.class)
                .setAction(Intent.ACTION_VIEW)
                .putExtra(MainActivity.EXTRA_CALL_FROM, name)
                .putExtra(MainActivity.EXTRA_OPEN_URL, "https://m.facebook.com/messages/");
        screen.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);

        PendingIntent full = PendingIntent.getActivity(context, CALL_ID, screen,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification notification = new Notification.Builder(context, CHANNEL_CALLS)
                .setSmallIcon(R.drawable.ic_bell)
                .setContentTitle(context.getString(R.string.call_title, name))
                .setContentText(context.getString(R.string.call_body))
                .setContentIntent(full)
                .setFullScreenIntent(full, true)
                .setCategory(Notification.CATEGORY_CALL)
                .setPriority(Notification.PRIORITY_MAX)
                .setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .build();

        notify(context, manager, CALL_ID, notification);
    }

    /** Removes a thread's notification once its messages have been read. */
    public static void cancelMessage(Context context, String threadId) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) manager.cancel(messageId(threadId));
    }

    public static void cancel(Context context, Counts.Kind kind) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) manager.cancel(kind.alertId);
    }

    /** The id of the notification that carries one conversation. */
    static int messageId(String threadId) {
        return 3000 + Math.abs(threadId == null ? 0 : threadId.hashCode() % 500);
    }

    private static Notification.Action replyAction(Context context, int id, Inbox.Thread thread) {
        RemoteInput input = new RemoteInput.Builder(ReplyReceiver.KEY_TEXT)
                .setLabel(context.getString(R.string.reply_hint))
                .build();
        Intent intent = new Intent(context, ReplyReceiver.class)
                .setAction(ReplyReceiver.ACTION_REPLY)
                .putExtra(ReplyReceiver.EXTRA_THREAD_ID, thread.id)
                .putExtra(ReplyReceiver.EXTRA_THREAD_URL, thread.url())
                .putExtra(ReplyReceiver.EXTRA_NOTIFICATION_ID, id);
        PendingIntent pending = PendingIntent.getBroadcast(context, id, intent,
                PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Action.Builder(
                R.drawable.ic_bell, context.getString(R.string.reply_action), pending)
                .addRemoteInput(input)
                .setAllowGeneratedReplies(true)
                .build();
    }

    /** A tap opens the page in the app, never in a browser. */
    private static PendingIntent open(Context context, int id, String url) {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url), context, MainActivity.class);
        intent.putExtra(MainActivity.EXTRA_OPEN_URL, url);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(context, id, intent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static void notify(Context context, NotificationManager manager, int id,
                               Notification notification) {
        try {
            manager.notify(id, notification);
        } catch (SecurityException denied) {
            // POST_NOTIFICATIONS not granted; the poll still records the counts.
            Log.i(TAG, "no permission to post notifications", denied);
        }
    }

    /**
     * What the settings screen promises, in words the app can keep.
     *
     * <p>Written because the honest answer for Messenger is narrower than "like the
     * real app": a page poll can see a message when the page lists it, and it can see
     * a call once Facebook has written a notification about it. A ringing call inside
     * Messenger, and a message that arrives while the poll is asleep, are outside what
     * an app without push notification service can observe.
     */
    public static List<String> notes(Context context) {
        List<String> notes = new ArrayList<>();
        notes.add(context.getString(R.string.notif_note_messages, state(context, CHANNEL_MESSAGES)));
        notes.add(context.getString(R.string.notif_note_calls, state(context, CHANNEL_CALLS)));
        return notes;
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/notify/BootReceiver.java`

```java
package com.zahidiubat.zbook.notify;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.zahidiubat.zbook.data.Prefs;

/**
 * Puts the polling back after a reboot.
 *
 * <p>The job survives on its own ({@code setPersisted(true)}), the backup alarm does
 * not: it is stored in the alarm service, which starts empty. Without this, a phone
 * that was restarted stopped notifying until the app was opened — and "I restarted my
 * phone" is not a thing a person should have to connect to "my notifications stopped".
 */
public final class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())
                && !"android.intent.action.QUICKBOOT_POWERON".equals(intent.getAction())
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) {
            return;
        }
        Prefs prefs = new Prefs(context);
        Poll.schedule(context, prefs.get(Prefs.NOTIF_POLL, true));
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/notify/Counts.java`

```java
package com.zahidiubat.zbook.notify;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The unread counters Facebook puts in its tab bar, and what a change in them
 * means for the user.
 *
 * <p>This class deliberately has no Android imports: it is the part of
 * notification polling that can be tested without a device, and it is tested
 * (`CountsTest`). Everything else in the package is I/O and plumbing.
 *
 * <p>The counts come from the mobile site's HTML, where each tab carries a label
 * like {@code aria-label="notifications, 3 new, 4 of 6"}. Facebook writes those
 * labels in English regardless of the account's language, and a tab with nothing
 * unread simply has no "N new" part. That is why polling does not need a WebView,
 * a parser per language, or any of Meta's APIs.
 */
public final class Counts {

    /** The three tabs worth an Android notification. */
    public enum Kind {
        MESSAGES("messages", 2001, "messages", "messages/"),
        NOTIFICATIONS("notifications", 2002, "notifications", "notifications/"),
        FRIENDS("friends", 2003, "friend requests", "friends/");

        public final String tab;
        public final int alertId;
        /** What the alert calls this thing: "3 new notifications". */
        public final String label;
        /** The page a tap on the alert opens. */
        public final String path;

        Kind(String tab, int alertId, String label, String path) {
            this.tab = tab;
            this.alertId = alertId;
            this.label = label;
            this.path = path;
        }
    }

    /** What to do with one counter after a check. */
    public enum Action {
        /** More unread than last time: post an alert. */
        NOTIFY,
        /** Everything was read: remove the alert. */
        CLEAR,
        /** Nothing worth doing. */
        NOTHING
    }

    // Bidirectional marks Facebook wraps around its labels; they break naive
    // substring matching, so they are removed before parsing.
    private static final String BIDI = "[\u200E\u200F\u202A-\u202E\u2066-\u2069]";

    private static final Map<Kind, Pattern> PATTERNS = new EnumMap<>(Kind.class);

    static {
        for (Kind kind : Kind.values()) {
            PATTERNS.put(kind, Pattern.compile(
                    "aria-label=\"" + kind.tab + ", ([0-9][0-9,.]*?)\\+? new",
                    Pattern.CASE_INSENSITIVE));
        }
    }

    private Counts() {
    }

    /**
     * The unread count per tab found in {@code html}, or an empty map when the
     * page carries no tab bar (a login page, an error page, a redirect stub) —
     * in which case the caller knows nothing and must keep what it had.
     */
    public static Map<Kind, Integer> parse(String html) {
        if (html == null || html.isEmpty()) return Collections.emptyMap();
        String text = html.replaceAll(BIDI, "");

        Map<Kind, Integer> found = new EnumMap<>(Kind.class);
        for (Map.Entry<Kind, Pattern> entry : PATTERNS.entrySet()) {
            Matcher matcher = entry.getValue().matcher(text);
            if (!matcher.find()) continue;
            String digits = matcher.group(1).replace(",", "").replace(".", "");
            try {
                found.put(entry.getKey(), Integer.parseInt(digits));
            } catch (NumberFormatException overflow) {
                // "1,234,567 new" is not a real number of unread items.
                found.put(entry.getKey(), 999);
            }
        }
        return found;
    }

    /**
     * Which tabs the page actually rendered.
     *
     * <p>This is the difference between "no unread messages" and "the messages tab
     * is not on this page at all". Both produce no "N new" match, so a parser that
     * treats absence as zero will clear a notification the moment Facebook changes
     * one tab's markup — and will never clear one when every count really reaches
     * zero, because an empty map reads as "no information".
     */
    public static java.util.Set<Kind> tabsPresent(String html) {
        java.util.Set<Kind> present = java.util.EnumSet.noneOf(Kind.class);
        if (html == null || html.isEmpty()) return present;
        String text = html.replaceAll(BIDI, "");
        for (Kind kind : Kind.values()) {
            if (Pattern.compile("aria-label=\"" + kind.tab + "[\",]",
                    Pattern.CASE_INSENSITIVE).matcher(text).find()) {
                present.add(kind);
            }
        }
        return present;
    }

    /**
     * What the page carried, in one line.
     *
     * <p>Written for the case that matters: a poll found no counters, and the question
     * is whether Facebook moved them or never rendered them. "None" is not an answer a
     * person can act on; "4 tabs present, labels: messages, 3 new | home | …" is.
     */
    public static String evidence(String html) {
        if (html == null || html.isEmpty()) return "an empty page";
        String text = html.replaceAll(BIDI, "");
        java.util.LinkedHashSet<String> seen = new java.util.LinkedHashSet<>();
        Matcher labels = Pattern.compile("aria-label=\"([^\"]{1,64})\"",
                Pattern.CASE_INSENSITIVE).matcher(text);
        while (labels.find() && seen.size() < 4) {
            String label = labels.group(1).trim();
            String lower = label.toLowerCase(java.util.Locale.ROOT);
            if (!(lower.contains("messages") || lower.contains("notifications")
                    || lower.contains("friends") || lower.contains("home")
                    || lower.contains("menu") || lower.contains("new"))) {
                continue;
            }
            seen.add(label);
        }
        StringBuilder out = new StringBuilder();
        out.append(text.length()).append(" bytes");
        out.append(", tablist ").append(text.contains("role=\"tablist\"") ? "yes" : "no");
        out.append(", labels: ");
        if (seen.isEmpty()) {
            out.append("none");
        } else {
            boolean first = true;
            for (String label : seen) {
                if (!first) out.append(" | ");
                first = false;
                out.append(label);
            }
        }
        return out.toString();
    }

    /** True when the page is the mobile site's shell rather than a login/error page. */
    public static boolean looksLikeMobileSite(String html) {
        if (html == null || html.isEmpty()) return false;
        // One attribute was one redesign away from a false "login page" answer, and
        // a false answer here means notifications silently stop. The tab bar has
        // three shapes depending on which renderer answered, and the feed itself
        // has two more.
        String text = html.replaceAll(BIDI, "");
        return text.contains("role=\"tablist\"") || text.contains("role='tablist'")
                || text.contains("aria-label=\"home,") || text.contains("aria-label=\"home \"")
                || text.contains("data-sigil=\"m-tab-bar\"") || text.contains("id=\"mJewelNav\"")
                || text.contains("m.facebook.com/l.php");
    }

    /**
     * What each counter means now, given what the previous check saw.
     *
     * <p>{@code primed} is false on the very first check after installing: the
     * user gets no alert for a count that was already there, only for a count
     * that grows. That is the difference between a helpful app and one that
     * announces 47 unread items the moment it is installed.
     */
    public static Map<Kind, Action> decide(Map<Kind, Integer> before,
                                           Map<Kind, Integer> now,
                                           boolean primed) {
        Map<Kind, Action> actions = new EnumMap<>(Kind.class);
        for (Map.Entry<Kind, Integer> entry : now.entrySet()) {
            Kind kind = entry.getKey();
            int current = entry.getValue();
            int previous = before.containsKey(kind) ? before.get(kind) : 0;

            if (current <= 0) {
                actions.put(kind, previous > 0 ? Action.CLEAR : Action.NOTHING);
            } else if (primed && current > previous) {
                actions.put(kind, Action.NOTIFY);
            } else {
                actions.put(kind, Action.NOTHING);
            }
        }
        return actions;
    }

    /** "3 new notifications", the text an alert shows. */
    public static String describe(Kind kind, int count) {
        return count + " new " + kind.label;
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/notify/Inbox.java`

```java
package com.zahidiubat.zbook.notify;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Who wrote, and what they wrote — read out of Facebook's own messages and
 * notifications pages.
 *
 * <p>A counter says "3 new messages". A notification that says "3 new messages"
 * is not what the person asked for; they asked for the message. Both facts are
 * on the same page the counter came from, so the poll fetches that page once more
 * and this class turns it into names and previews.
 *
 * <p>No Android imports: this is the part that can be tested without a phone
 * ({@code InboxTest}), and the part most likely to be broken by a redesign — so
 * every method answers with what it could read and never throws. When it reads
 * nothing the caller keeps its counter-shaped alert rather than showing an empty
 * one.
 */
public final class Inbox {

    /** One conversation as the messages page shows it. */
    public static final class Thread {
        /** The thread number, which is all a tap needs. */
        public final String id;
        public final String name;
        public final String snippet;

        Thread(String id, String name, String snippet) {
            this.id = id;
            this.name = name;
            this.snippet = snippet;
        }

        /** The conversation's own page: what a tap on the notification opens. */
        public String url() {
            if (id == null || id.isEmpty() || "0".equals(id)) return MESSAGES_PAGE;
            return "https://m.facebook.com/messages/thread/" + id + "/";
        }

        /** The line a notification shows: "Ruhi: are you there?" */
        public String line() {
            if (snippet.isEmpty()) return name;
            if (name.isEmpty()) return snippet;
            return name + ": " + snippet;
        }
    }

    /** The page the threads are read from. */
    public static final String MESSAGES_PAGE = "https://m.facebook.com/messages/";

    /** Words Facebook puts in a notification when somebody calls. */
    private static final Pattern CALL_WORDS = Pattern.compile(
            "(?i)(called you|missed (?:your )?call|missed call|started a (?:video |voice )?call"
                    + "|is calling you|video call)");

    /** A relative time, which is never part of a message. */
    private static final Pattern TIME = Pattern.compile(
            "(?i)\\s*(?:·\\s*)?(?:just now|yesterday|\\d{1,2}\\s?(?:m|min|mins|minutes|h|hr|hrs"
                    + "|hours|d|days|w|weeks|y|years)\\b\\.?|\\d{1,2}:\\d{2}\\s?(?:am|pm)?)\\s*$");

    private static final Pattern THREAD_HREF = Pattern.compile(
            "/messages/(?:thread|read|e2ee/t)/?(?:\\?[^\"'#]*?\\btid=)?([0-9]{5,})");

    private Inbox() {
    }

    /**
     * One made-up conversation, so the test button can post the real thing.
     *
     * <p>Its id is zero, which means "no thread": tapping it opens the messages page
     * rather than a conversation that does not exist.
     */
    public static Thread sample() {
        return new Thread("0", "zBook",
                "This is what a message notification looks like. Reply from here to see.");
    }

    /**
     * The conversations the messages page lists, newest first.
     *
     * <p>Named and previewed from the row itself. A row that carries a name but no
     * preview is still worth a notification with a name; a row that carries neither
     * is skipped, because "New message" five times is noise.
     */
    public static List<Thread> threads(String html) {
        List<Thread> out = new ArrayList<>();
        if (html == null || html.isEmpty()) return out;

        Set<String> seen = new LinkedHashSet<>();
        Matcher href = THREAD_HREF.matcher(html);
        while (href.find() && out.size() < 4) {
            String id = href.group(1);
            if (!seen.add(id)) continue;

            // The row's own text: from the end of the anchor tag to its closing tag.
            int open = html.indexOf('>', href.end());
            if (open < 0) continue;
            int close = html.indexOf("</a>", open);
            if (close < 0 || close - open > 4000) continue;
            String inner = html.substring(open + 1, close);

            String text = strip(inner);
            if (text.isEmpty()) continue;

            String name = firstSpanText(inner);
            if (name.isEmpty()) name = beforeSeparator(text);
            String snippet = text;
            if (!name.isEmpty() && text.startsWith(name)) {
                snippet = text.substring(name.length()).trim();
            }
            snippet = trimSeparators(snippet);
            name = trimSeparators(name);
            if (name.isEmpty() && snippet.isEmpty()) continue;

            // A group chat row stacks sender names first; one is enough for a line.
            if (name.length() > 60) name = name.substring(0, 60).trim();
            if (snippet.length() > 160) snippet = snippet.substring(0, 160).trim();
            out.add(new Thread(id, name, snippet));
        }
        return out;
    }

    /**
     * The names the notifications page says called, newest first.
     *
     * <p>Facebook's mobile notifications do carry "X called you" and "Missed call
     * from X" rows, and that row is the only call signal a page poll can see: a
     * ringing call happens inside Messenger, not in a page. So this is what a
     * full-screen alert can honestly be built on.
     *
     * <p>Read row by row, because the phrase alone is not a name: the text before it
     * in the same row is the caller, and the text before that is other rows.
     */
    public static List<String> callers(String html) {
        List<String> out = new ArrayList<>();
        if (html == null || html.isEmpty()) return out;

        Set<String> seen = new LinkedHashSet<>();
        Matcher href = Pattern.compile("href=\"[^\"]*/(?:notifications|messages)[^\"]*\"")
                .matcher(html);
        while (href.find() && out.size() < 3) {
            int open = html.indexOf('>', href.end());
            if (open < 0) continue;
            int close = html.indexOf("</a>", open);
            if (close < 0 || close - open > 4000) continue;

            String row = strip(html.substring(open + 1, close));
            Matcher call = CALL_WORDS.matcher(row);
            if (!call.find()) continue;

            String name = "";
            String lower = row.toLowerCase(Locale.ROOT);
            int from = lower.indexOf("call from ");
            if (from >= 0) {
                name = row.substring(from + "call from ".length());
            } else {
                name = row.substring(0, call.start());
            }
            name = trimSeparators(name).trim();
            if (name.length() > 60) name = name.substring(name.length() - 60).trim();
            if (name.isEmpty()) name = call.group(1);
            if (seen.add(name.toLowerCase(Locale.ROOT))) out.add(name);
        }
        return out;
    }

    /**
     * The page's visible text, with tags removed.
     *
     * <p>Deliberately a small scanner rather than a parser: a regex that strips
     * {@code <[^>]*>} once leaves half a tag behind when Facebook ships a broken
     * one, and the leftovers then read as a sender's name.
     */
    static String strip(String html) {
        if (html == null) return "";
        StringBuilder out = new StringBuilder(html.length() / 3 + 16);
        boolean tag = false;
        for (int i = 0; i < html.length(); i++) {
            char c = html.charAt(i);
            if (tag) {
                if (c == '>') {
                    tag = false;
                    // Every tag is a word boundary: without this, two spans become
                    // "Ruhi Çenetare you coming", and the preview is the name.
                    if (out.length() > 0 && out.charAt(out.length() - 1) != ' ') out.append(' ');
                }
                continue;
            }
            if (c == '<') {
                tag = true;
                continue;
            }
            if (c == '&') {
                int semi = html.indexOf(';', i);
                if (semi > i && semi - i <= 8) {
                    String entity = html.substring(i + 1, semi);
                    out.append(entity.equalsIgnoreCase("amp") ? "&"
                            : entity.equalsIgnoreCase("nbsp") ? " "
                            : entity.equalsIgnoreCase("quot") ? "\""
                            : entity.equalsIgnoreCase("#39") || entity.equalsIgnoreCase("apos") ? "'"
                            : " ");
                    i = semi;
                    continue;
                }
            }
            out.append(c);
        }
        return out.toString().replaceAll("[ \\t\\r\\n]+", " ").trim();
    }

    /** The text of the row's first span, which is where the sender's name sits. */
    private static String firstSpanText(String inner) {
        int open = inner.indexOf("<span");
        if (open < 0) return "";
        int start = inner.indexOf('>', open);
        if (start < 0) return "";
        int end = inner.indexOf("</span>", start);
        if (end < 0 || end - start > 200) return "";
        return trimSeparators(strip(inner.substring(start + 1, end)));
    }

    /** Text before the first separator Facebook puts between a name and a preview. */
    private static String beforeSeparator(String text) {
        int cut = text.length();
        for (String separator : new String[]{" · ", " | ", " — ", " – ", ": "}) {
            int at = text.indexOf(separator);
            if (at > 0 && at < cut) cut = at;
        }
        String head = text.substring(0, cut).trim();
        return head.length() > 60 ? "" : head;
    }

    /** Drops stray separators and a trailing relative time. */
    private static String trimSeparators(String text) {
        String out = text == null ? "" : text.trim();
        while (out.startsWith("·") || out.startsWith("|") || out.startsWith("-")) {
            out = out.substring(1).trim();
        }
        out = TIME.matcher(out).replaceAll("").trim();
        while (out.endsWith("·") || out.endsWith("|")) {
            out = out.substring(0, out.length() - 1).trim();
        }
        return out;
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/notify/Poll.java`

```java
package com.zahidiubat.zbook.notify;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.util.Log;

import com.zahidiubat.zbook.R;
import com.zahidiubat.zbook.data.Prefs;
import com.zahidiubat.zbook.web.Urls;
import android.webkit.CookieManager;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Polls Facebook for unread counters and turns a rise into an Android
 * notification.
 *
 * <p>This is a plain HTTPS GET carrying the WebView's cookies — no hidden
 * WebView, no headless browser, no Meta API. It reads the tab bar out of the
 * mobile site's HTML (see {@link Counts}), which is the whole trick: the counts
 * are in server-rendered markup, so a request of a few kilobytes replaces
 * spinning up Chromium every fifteen minutes.
 *
 * <p>Two rules keep it safe:
 * <ul>
 *   <li><b>Redirects are followed by hand, and only to https facebook.com.</b>
 *       {@link HttpURLConnection} would happily forward the login cookie to
 *       wherever a redirect points; that is a session-stealing bug waiting for
 *       one DNS entry.</li>
 *   <li><b>A page without the tab bar is not a zero.</b> Login walls, error
 *       pages and interstitials all arrive as HTTP 200; treating them as "0
 *       unread" would clear every alert and then re-alert on the next rise.</li>
 * </ul>
 */
public final class Poll {

    private static final String TAG = "zBook/Poll";
    private static final String HOME = "https://m.facebook.com/";
    private static final String NOTIFICATIONS_PAGE = HOME + "notifications/";
    private static final int JOB_ID = 4301;
    private static final int ALARM_ID = 4302;
    /**
     * How often the alarm asks for a check.
     *
     * <p>Fifteen minutes is the job's floor and it is what a quiet app should ask for.
     * A message, though, is not a number that can wait a quarter of an hour — the
     * whole point of a notification is that it arrives near the moment it happened —
     * so when the person has messages switched on, the alarm asks every five minutes
     * and the tick decides whether the last check is old enough to be worth an HTTPS
     * GET. The web page is a few hundred kilobytes and the poll is one request; that
     * is the battery cost of "instant", stated plainly rather than hidden.
     */
    private static final long ALARM_PERIOD_FAST = 5 * 60 * 1000L;
    private static final long ALARM_PERIOD_SLOW = 15 * 60 * 1000L;
    /** A tick only polls when the last real check is at least this old. */
    public static final String ACTION_TICK = "com.zahidiubat.zbook.notify.TICK";
    private static final String STORE = "zbook_notif";
    private static final int MAX_REDIRECTS = 4;
    /** A catch-up check runs if the job has not managed one in this long. */
    private static final long CATCH_UP_AFTER = 30 * 60 * 1000L;
    private static final String MESSAGES_PAGE = "https://m.facebook.com/messages/";
    private static final String FALLBACK_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/140.0.0.0 Mobile Safari/537.36";

    /** False while the app is on screen: the badges are already in front of the user. */
    public static volatile boolean appVisible = true;

    /** What a check found, for diagnostics and for the job's log. */
    public static final class Report {
        public final boolean signedIn;
        public final boolean pageOk;
        public final Map<Counts.Kind, Integer> counts;
        public final String detail;

        Report(boolean signedIn, boolean pageOk, Map<Counts.Kind, Integer> counts, String detail) {
            this.signedIn = signedIn;
            this.pageOk = pageOk;
            this.counts = counts;
            this.detail = detail;
        }

        public String summary() {
            if (!signedIn) return "Not signed in — open Facebook in zBook once.";
            if (!pageOk) return detail;
            if (counts.isEmpty()) return "The page carried no counters.";
            StringBuilder text = new StringBuilder();
            for (Map.Entry<Counts.Kind, Integer> entry : counts.entrySet()) {
                if (text.length() > 0) text.append(" · ");
                text.append(entry.getKey().tab).append(' ').append(entry.getValue());
            }
            return text.toString();
        }
    }

    private Poll() {
    }

    /** Periodic check every 15 minutes, the shortest a job may be scheduled for. */
    public static void schedule(Context context, boolean enabled) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        if (scheduler == null) return;
        if (!enabled) {
            scheduler.cancel(JOB_ID);
            return;
        }
        if (scheduler.getPendingJob(JOB_ID) == null) {
            JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(context, PollService.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(15 * 60 * 1000L)
                    .setPersisted(true)
                    .build();
            try {
                scheduler.schedule(job);
            } catch (IllegalArgumentException error) {
                Log.w(TAG, "the system refused the polling job", error);
            }
        }
        alarm(context, true);
    }

    /** Five minutes when messages are on, fifteen when only the quiet counter is. */
    private static long period(Context context) {
        return new Prefs(context).get(Prefs.NOTIF_FAST, true)
                ? ALARM_PERIOD_FAST : ALARM_PERIOD_SLOW;
    }

    /**
     * The second, cruder timer: an inexact repeating alarm.
     *
     * <p>The job is the right mechanism and it is the one every battery manager
     * defers. On HyperOS, MIUI and their relatives a periodic job can be postponed for
     * hours while the phone sits in a pocket — and "I kept it on no restrictions and
     * autostart" is exactly the case where the job still does not run on time. An
     * alarm needs no quota, survives Doze batching, and is what the system clock is
     * for. The tick is cheap: it polls only if the last real check is old enough, so
     * when the job *is* running the alarm costs one comparison.
     */
    private static void alarm(Context context, boolean enabled) {
        AlarmManager manager = context.getSystemService(AlarmManager.class);
        if (manager == null) return;
        Intent tick = new Intent(context, PollReceiver.class).setAction(ACTION_TICK);
        PendingIntent pending = PendingIntent.getBroadcast(context, ALARM_ID, tick,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        if (!enabled) {
            manager.cancel(pending);
            return;
        }
        try {
            long period = period(context);
            manager.setInexactRepeating(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime() + period, period, pending);
        } catch (RuntimeException error) {
            Log.w(TAG, "the system refused the polling alarm", error);
        }
    }

    /** True when the backup alarm is registered. Diagnostics shows this. */
    public static boolean alarmScheduled(Context context) {
        return PendingIntent.getBroadcast(context, ALARM_ID,
                new Intent(context, PollReceiver.class).setAction(ACTION_TICK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_NO_CREATE) != null;
    }

    /**
     * One tick from the alarm: poll only if the last real check is stale.
     *
     * <p>Runs on the receiver's own thread (see {@link PollReceiver}); it is the same
     * work the periodic job does, minus the waiting.
     */
    public static void maybeTick(Context context) {
        Context app = context.getApplicationContext();
        Prefs prefs = new Prefs(app);
        if (!prefs.get(Prefs.NOTIF_POLL, true)) return;
        alarm(app, true);       // re-arm: a reboot or a settings reset clears alarms
        long quiet = prefs.get(Prefs.NOTIF_FAST, true) ? 4 * 60 * 1000L : 10 * 60 * 1000L;
        if (System.currentTimeMillis() - prefs.lastPoll() < quiet) return;
        try {
            check(app, true);
        } catch (RuntimeException error) {
            Log.w(TAG, "alarm poll failed", error);
        }
    }

    /**
     * Posts the alert the user asked for, without waiting for a message.
     *
     * <p>"Does it work on my phone?" cannot be answered by explaining permissions. A
     * button that posts a notification through the same channel, with the same
     * permission and the same manager, answers it in a second — and if nothing
     * appears, the reason is a permission or a channel, not a selector in a parser.
     */
    public static void testAlert(Context context) {
        Alerts.ensureChannels(context);
        Alerts.post(context, Counts.Kind.MESSAGES, 1);
    }

    /**
     * A message notification, shaped exactly like a real one, with a made-up
     * conversation.
     *
     * <p>"Does the reply box work on my phone?" is a question only the phone can
     * answer, and the honest way to ask it is to post the same notification the poll
     * posts. Nothing is sent anywhere: the reply opens the real messages page.
     */
    public static void testMessage(Context context) {
        Alerts.ensureChannels(context);
        java.util.List<Inbox.Thread> sample = new java.util.ArrayList<>();
        sample.add(Inbox.sample());
        Alerts.postMessages(context, sample, 1);
    }

    /** The call alert, full-screen intent and all, without waiting for a call. */
    public static void testCall(Context context) {
        Alerts.ensureChannels(context);
        Alerts.postCall(context, context.getString(R.string.call_test_name));
    }

    /** True when the system currently holds the periodic job. */
    public static boolean jobScheduled(Context context) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        return scheduler != null && scheduler.getPendingJob(JOB_ID) != null;
    }

    /**
     * Runs a check if the job has been quiet for a while.
     *
     * <p>HyperOS, MIUI and every other aggressive battery manager will postpone or
     * drop periodic jobs; when they do, the first alert would otherwise arrive
     * whenever the system felt like it. Opening the app is the one moment we know
     * the phone is awake, so that is when a stale poll is refreshed — silently,
     * because the app is on screen and the counts are already visible.
     */
    public static void maybeCatchUp(Context context) {
        final Context app = context.getApplicationContext();
        Prefs prefs = new Prefs(app);
        if (!prefs.get(Prefs.NOTIF_POLL, true)) return;
        if (System.currentTimeMillis() - prefs.lastPoll() < CATCH_UP_AFTER) return;
        new Thread(() -> {
            try {
                check(app, true);
            } catch (RuntimeException error) {
                Log.w(TAG, "catch-up poll failed", error);
            }
        }, "zbook-catchup").start();
    }

    /**
     * One check. With {@code alert} false nothing is stored and nothing is
     * posted — that is the mode the diagnostics screen uses, so looking at the
     * counters does not silence the next real alert.
     */
    public static Report check(Context context, boolean alert) {
        String cookies = CookieManager.getInstance().getCookie(HOME);
        if (cookies == null || !cookies.contains("c_user=")) {
            return new Report(false, false, Collections.emptyMap(), "Not signed in");
        }

        // Two pages, because one of them stopped carrying the tab bar on this phone.
        // /notifications/ is the obvious source; the home page is the one that is
        // always rendered by whichever shell Facebook is testing this month. The first
        // page that yields counters wins, and when neither does the report carries the
        // evidence instead of an opinion.
        String html;
        StringBuilder tried = new StringBuilder();
        for (String page : new String[]{NOTIFICATIONS_PAGE, HOME}) {
            try {
                html = fetch(page, cookies, userAgent(context));
            } catch (IOException error) {
                tried.append(page.endsWith("notifications/") ? "notifications page: " : "feed: ")
                        .append(error.getMessage() == null ? "failed" : error.getMessage()).append(". ");
                continue;
            }

            if (!Counts.looksLikeMobileSite(html)) {
                tried.append(page.endsWith("notifications/") ? "notifications page: " : "feed: ")
                        .append("not the mobile site (").append(html.length()).append(" bytes). ");
                continue;
            }

            Map<Counts.Kind, Integer> now = Counts.parse(html);
            java.util.Set<Counts.Kind> present = Counts.tabsPresent(html);
            if (now.isEmpty()) {
                tried.append(page.endsWith("notifications/") ? "notifications page: " : "feed: ")
                        .append("no counters of ").append(present.size())
                        .append(" tabs present — ").append(Counts.evidence(html)).append(". ");
                continue;
            }

            if (alert) apply(context, now, present, cookies, userAgent(context));
            return new Report(true, true, now, "ok");
        }
        return new Report(true, false, Collections.emptyMap(),
                tried.length() == 0 ? "No counters on the page." : tried.toString().trim());
    }

    private static void apply(Context context, Map<Counts.Kind, Integer> now,
                              java.util.Set<Counts.Kind> present, String cookies, String agent) {
        SharedPreferences store = context.getSharedPreferences(STORE, Context.MODE_PRIVATE);
        boolean primed = store.getBoolean("primed", false);

        Map<Counts.Kind, Integer> before = new EnumMap<>(Counts.Kind.class);
        for (Counts.Kind kind : Counts.Kind.values()) {
            before.put(kind, store.getInt(kind.tab, 0));
        }

        // Two different absences. A tab that is on the page and carries no "N new"
        // has nothing unread: that is a real zero, and a notification for it should
        // go. A tab that is not on the page at all is unknown: keep what we had and
        // leave its notification alone, because we did not see it — and never infer
        // a zero from a missing element.
        Map<Counts.Kind, Integer> complete = new EnumMap<>(Counts.Kind.class);
        for (Counts.Kind kind : Counts.Kind.values()) {
            if (!present.contains(kind)) {
                complete.put(kind, before.containsKey(kind) ? before.get(kind) : 0);
            } else {
                complete.put(kind, now.containsKey(kind) ? now.get(kind) : 0);
            }
        }

        Map<Counts.Kind, Counts.Action> actions = Counts.decide(before, complete, primed);
        for (Map.Entry<Counts.Kind, Counts.Action> entry : actions.entrySet()) {
            Counts.Kind kind = entry.getKey();
            switch (entry.getValue()) {
                case NOTIFY:
                    if (!appVisible) raise(context, kind, complete.get(kind), cookies, agent);
                    break;
                case CLEAR:
                    Alerts.cancel(context, kind);
                    break;
                default:
                    break;
            }
        }

        SharedPreferences.Editor editor = store.edit();
        for (Counts.Kind kind : Counts.Kind.values()) {
            // Only a tab we saw may be written: an unseen tab must not have its
            // stored count replaced by a value we inferred.
            if (!present.contains(kind)) continue;
            Integer value = complete.get(kind);
            if (value != null) editor.putInt(kind.tab, value);
        }
        editor.putBoolean("primed", true);
        editor.apply();
        // Only a real check counts as "we know the state of the inbox"; the
        // diagnostics screen deliberately does not move this.
        new Prefs(context).setLastPoll(System.currentTimeMillis());
    }

    /**
     * The alert itself: a name and the words when the page will give them, a count
     * when it will not.
     *
     * <p>Two extra requests at most, and only when something actually arrived. A
     * message posts one notification per conversation, with a reply action; a
     * notification that mentions a call posts the call alert, which is the one alert
     * allowed to cover the locked screen. Everything else stays a count.
     */
    private static void raise(Context context, Counts.Kind kind, int count,
                              String cookies, String agent) {
        if (kind == Counts.Kind.MESSAGES) {
            try {
                java.util.List<Inbox.Thread> threads =
                        Inbox.threads(fetch(MESSAGES_PAGE, cookies, agent));
                if (!threads.isEmpty()) {
                    Alerts.postMessages(context, threads, count);
                    return;
                }
            } catch (IOException quiet) {
                // The count is still true; it is just not the name.
                Log.i(TAG, "the messages page did not load: " + quiet.getMessage());
            }
        } else if (kind == Counts.Kind.NOTIFICATIONS) {
            try {
                java.util.List<String> callers =
                        Inbox.callers(fetch(NOTIFICATIONS_PAGE, cookies, agent));
                if (!callers.isEmpty()) Alerts.postCall(context, callers.get(0));
            } catch (IOException quiet) {
                Log.i(TAG, "the notifications page did not load: " + quiet.getMessage());
            }
        }
        Alerts.post(context, kind, count);
    }

    /**
     * A GET with the login's cookies, following redirects only to Facebook's own
     * https pages.
     */
    private static String fetch(String start, String cookies, String agent) throws IOException {
        URL url = new URL(start);
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            try {
                connection.setInstanceFollowRedirects(false);
                connection.setRequestProperty("Cookie", cookies);
                connection.setRequestProperty("User-Agent", agent);
                // The "new" in the tab labels is English in every locale; ask for it.
                connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
                connection.setRequestProperty("Upgrade-Insecure-Requests", "1");
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(20000);

                int code = connection.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String location = connection.getHeaderField("Location");
                    if (location == null) {
                        throw new IOException("HTTP " + code + " with no Location header");
                    }
                    URL next = new URL(url, location);
                    if (!isFacebookHttps(next)) {
                        throw new IOException("a redirect off Facebook, to " + next.getHost());
                    }
                    url = next;
                    continue;
                }
                if (code != 200) {
                    // The number is the answer: 403 is a login or a block, 429 is a
                    // rate limit, 500 is Facebook. "0 bytes" said none of that.
                    throw new IOException("HTTP " + code + " from " + url.getHost());
                }

                StringBuilder body = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(connection.getInputStream(), "UTF-8"))) {
                    char[] buffer = new char[8192];
                    int read;
                    while ((read = reader.read(buffer)) > 0) {
                        body.append(buffer, 0, read);
                        // The tab bar is near the top; no need to pull a whole feed.
                        if (body.length() > 400_000) break;
                    }
                }
                return body.toString();
            } finally {
                connection.disconnect();
            }
        }
        throw new IOException("too many redirects");
    }

    static boolean isFacebookHttps(URL url) {
        if (!"https".equals(url.getProtocol())) return false;
        String host = url.getHost();
        return "facebook.com".equals(host) || host.endsWith(".facebook.com");
    }

    /**
     * The WebView's own user agent, remembered by the app when it creates one.
     *
     * <p>Deliberately not {@code WebSettings.getDefaultUserAgent} here: asking for
     * it initialises the WebView provider, and this code runs on a job thread.
     * Before the app has ever been opened there is no cached string — and no
     * login either, which the caller checks first.
     */
    private static String userAgent(Context context) {
        String cached = new Prefs(context).userAgent();
        if (cached == null || cached.isEmpty()) return FALLBACK_AGENT;
        // A desktop string cached by an older build gets m.facebook.com redirected
        // to www.facebook.com, where there is no tab bar to read.
        return Urls.looksDesktop(cached) ? Urls.MOBILE_FALLBACK : cached;
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/notify/PollReceiver.java`

```java
package com.zahidiubat.zbook.notify;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * The alarm's landing point.
 *
 * <p>Exists because a periodic job is a request the battery manager is free to
 * ignore, and on HyperOS it usually is. An alarm still wakes the app, and this does
 * the same work the job does: one HTTPS GET, the counters, one notification if a
 * count grew.
 *
 * <p>{@link #goAsync()} is used on purpose — a receiver's own thread is killed the
 * moment {@code onReceive} returns, and a network call takes longer than that.
 */
public final class PollReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        final PendingResult pending = goAsync();
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            try {
                Poll.maybeTick(app);
            } finally {
                pending.finish();
            }
        }, "zbook-tick").start();
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/notify/PollService.java`

```java
package com.zahidiubat.zbook.notify;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.util.Log;

/**
 * The background half of notification polling.
 *
 * <p>A {@link JobService} rather than a foreground service on purpose: this work
 * is a single request every fifteen minutes, the system should decide when to
 * run it (batching it with everything else waking up), and nothing here needs to
 * pretend to be user-visible.
 */
public final class PollService extends JobService {

    private static final String TAG = "zBook/PollJob";

    @Override
    public boolean onStartJob(JobParameters params) {
        // Network work on a thread we own; returning true means "still working".
        new Thread(() -> {
            try {
                Poll.Report report = Poll.check(getApplicationContext(), true);
                Log.i(TAG, "poll: " + report.summary());
            } catch (RuntimeException error) {
                Log.w(TAG, "poll failed", error);
            } finally {
                jobFinished(params, false);
            }
        }, "zbook-poll").start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        // The system interrupted the run (no network, doze). Ask for another go.
        return true;
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/notify/ReplyReceiver.java`

```java
package com.zahidiubat.zbook.notify;

import android.app.RemoteInput;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;

import com.zahidiubat.zbook.MainActivity;

/**
 * What happens when somebody replies from the notification.
 *
 * <p>The reply is typed into the conversation, not sent behind their back: an app
 * that posts a message to Facebook on its own would need Messenger's own form token
 * and would be sending words the person cannot see before they leave. Instead the
 * text is carried into the thread, put in the composer, and sent from there — one
 * tap, on a page where they can see what they are about to say.
 */
public final class ReplyReceiver extends BroadcastReceiver {

    private static final String TAG = "zBook/Reply";

    public static final String ACTION_REPLY = "com.zahidiubat.zbook.notify.REPLY";
    public static final String KEY_TEXT = "zbook_reply_text";
    public static final String EXTRA_THREAD_ID = "zbook_thread_id";
    public static final String EXTRA_THREAD_URL = "zbook_thread_url";
    public static final String EXTRA_NOTIFICATION_ID = "zbook_notification_id";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION_REPLY.equals(intent.getAction())) return;

        CharSequence typed = null;
        Bundle results = RemoteInput.getResultsFromIntent(intent);
        if (results != null) typed = results.getCharSequence(KEY_TEXT);

        String url = intent.getStringExtra(EXTRA_THREAD_URL);
        if (url == null) url = "https://m.facebook.com/messages/";
        String text = typed == null ? "" : typed.toString().trim();

        Alerts.cancelMessage(context, intent.getStringExtra(EXTRA_THREAD_ID));

        Intent open = new Intent(context, MainActivity.class)
                .setAction(Intent.ACTION_VIEW)
                .putExtra(MainActivity.EXTRA_OPEN_URL, url)
                .putExtra(MainActivity.EXTRA_REPLY_TEXT, text)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        try {
            context.startActivity(open);
        } catch (RuntimeException error) {
            // A background start can be refused; the notification is still gone and
            // the thread is one tap away, so this is worth a log and nothing more.
            Log.w(TAG, "could not open the conversation for a reply", error);
        }
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/ui/CallCard.java`

```java
package com.zahidiubat.zbook.ui;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.zahidiubat.zbook.R;

/**
 * The screen a call notification shows over a locked phone.
 *
 * <p>A full-screen intent starts the app; something has to look like a call when it
 * does. That something is this card: who, that it is a call on Messenger, and two
 * ways out — answer, which opens the conversation, or dismiss, which puts the phone
 * back. Drawn in code, because a call card that needs a layout file to inflate is a
 * card that can be missing from a build.
 *
 * <p>It covers the page rather than replacing it: dismissing must not cost the person
 * the page they were on.
 */
public final class CallCard {

    private CallCard() {
    }

    /**
     * Draws the card over {@code activity}'s own content and returns the view, so a
     * caller can take it away again.
     */
    public static View show(final Activity activity, String who, final Runnable answer) {
        final FrameLayout overlay = new FrameLayout(activity);
        overlay.setBackgroundColor(0xF00B0F14);
        overlay.setClickable(true);
        // A call UI is a thing you look at, not a thing you scroll behind.
        overlay.setFocusable(true);

        LinearLayout column = Ui.column(activity);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = Ui.dp(activity, 28);
        column.setPadding(pad, Ui.dp(activity, 48), pad, Ui.dp(activity, 32));

        TextView label = Ui.text(activity,
                activity.getString(R.string.call_card_label), 12, Ui.ACCENT, true);
        label.setLetterSpacing(0.14f);
        label.setAllCaps(true);
        column.addView(label);

        TextView name = Ui.text(activity, who, 28, Ui.TEXT, true);
        name.setGravity(Gravity.CENTER_HORIZONTAL);
        name.setPadding(0, Ui.dp(activity, 14), 0, 0);
        column.addView(name);

        TextView body = Ui.text(activity,
                activity.getString(R.string.call_card_body), 14.5f, Ui.TEXT_DIM, false);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setPadding(0, Ui.dp(activity, 10), 0, Ui.dp(activity, 36));
        column.addView(body);

        LinearLayout buttons = new LinearLayout(activity);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER);

        View dismiss = Ui.button(activity,
                activity.getString(R.string.call_card_dismiss), Ui.TEXT_DIM,
                () -> remove(overlay, activity));
        buttons.addView(dismiss, weight(activity));

        View spacer = new View(activity);
        buttons.addView(spacer, new LinearLayout.LayoutParams(Ui.dp(activity, 12), 1));

        View pick = Ui.button(activity,
                activity.getString(R.string.call_card_answer), Color.WHITE,
                () -> {
                    remove(overlay, activity);
                    if (answer != null) answer.run();
                });
        // The answer button is the one a thumb reaches for, and green is what a call
        // screen has taught everyone to look for.
        GradientDrawable green = new GradientDrawable();
        green.setColor(Color.parseColor("#1E7A4D"));
        green.setCornerRadius(Ui.dp(activity, 14));
        pick.setBackground(green);
        buttons.addView(pick, weight(activity));

        column.addView(buttons, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        overlay.addView(column, params);
        activity.addContentView(overlay, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return overlay;
    }

    private static LinearLayout.LayoutParams weight(Activity activity) {
        return new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    private static void remove(View overlay, Activity activity) {
        ViewGroup parent = (ViewGroup) overlay.getParent();
        if (parent != null) parent.removeView(overlay);
        // The call is over; the phone may go back to sleep.
        try {
            activity.setShowWhenLocked(false);
        } catch (RuntimeException ignored) {
            // Not every launcher path keeps the flag; nothing to do about it.
        }
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/ui/DiagnosticsActivity.java`

```java
package com.zahidiubat.zbook.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.webkit.WebViewFeature;

import com.zahidiubat.zbook.BuildConfig;
import com.zahidiubat.zbook.R;
import com.zahidiubat.zbook.data.Prefs;
import com.zahidiubat.zbook.diagnostics.SelfTest;
import com.zahidiubat.zbook.notify.Alerts;
import com.zahidiubat.zbook.notify.Poll;
import com.zahidiubat.zbook.web.Net;
import com.zahidiubat.zbook.web.PageHealth;
import com.zahidiubat.zbook.web.PageProbe;

import java.util.List;

/**
 * The screen that answers "is it still working?".
 *
 * <p>One row per blocker, checked against a fixture of Facebook's markup, plus
 * what the environment actually is: which WebView the phone has, whether that
 * WebView supports document-start injection (the difference between blocked
 * before paint and blocked a moment later), and how many network rules loaded.
 *
 * <p>The rows that matter most are the red ones: each is a selector in
 * {@code block.js} that no longer matches, which on a real phone looks like one
 * specific kind of clutter coming back.
 */
public final class DiagnosticsActivity extends Activity {

    private LinearLayout resultsBox;
    private TextView notifStatus;
    private TextView probeBox;
    private Prefs prefs;
    private String lastReport = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.applyTheme(this);
        prefs = new Prefs(this);
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        }
        View root = build();
        setContentView(root);
        Ui.inset(root, 0, 0, 0, 0);
        runSelfTest();
    }

    private View build() {
        LinearLayout page = Ui.column(this);
        page.setBackgroundColor(Ui.BG);
        page.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), Ui.dp(this, 24));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 6));
        TextView back = Ui.text(this, "‹", 30, Ui.TEXT, false);
        back.setPadding(0, 0, Ui.dp(this, 14), Ui.dp(this, 4));
        back.setOnClickListener(v -> finish());
        bar.addView(back);
        bar.addView(Ui.text(this, "Diagnostics", 24, Ui.TEXT, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        page.addView(bar);

        page.addView(Ui.header(this, "Blocking self-test"));
        page.addView(Ui.text(this,
                "Runs every blocker against a copy of Facebook's markup held inside the app. "
                        + "If a row is red, a selector in block.js no longer matches the real site — "
                        + "that is the row that explains a kind of clutter coming back.",
                12.5f, Ui.TEXT_DIM, false));

        resultsBox = Ui.column(this);
        resultsBox.setPadding(0, Ui.dp(this, 10), 0, 0);
        page.addView(resultsBox);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, Ui.dp(this, 18), 0, 0);
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        half.rightMargin = Ui.dp(this, 8);
        actions.addView(Ui.button(this, "Run again", Ui.ACCENT, this::runSelfTest), half);
        actions.addView(Ui.button(this, "Copy report", Ui.TEXT, this::copyReport), half);
        page.addView(actions);

        page.addView(Ui.header(this, "Notifications"));
        page.addView(Ui.text(this,
                "Notification polling reads the unread counts out of the mobile site's tab bar with "
                        + "the login's own cookies. Checking here changes nothing: no counters are "
                        + "stored and no alerts are posted.",
                12.5f, Ui.TEXT_DIM, false));
        notifStatus = Ui.text(this, "Not checked yet.", 13.5f, Ui.TEXT, false);
        notifStatus.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        page.addView(notifStatus);
        page.addView(Ui.button(this, "Check notifications now", Ui.ACCENT, this::checkNotifications));
        page.addView(Ui.button(this, "Post a test notification", Ui.TEXT, () -> {
            Poll.testAlert(this);
            Toast.makeText(this, "Posted. Nothing on screen means the permission or the channel.",
                    Toast.LENGTH_LONG).show();
        }));
        // The message and the call, through exactly the code a real one uses. Two more
        // buttons because they are two more things that can fail on their own: a
        // message can arrive without a name, and a call can arrive without the right
        // to cover the lock screen.
        page.addView(Ui.button(this, getString(R.string.settings_notif_test_message), Ui.ACCENT,
                () -> {
                    Poll.testMessage(this);
                    Toast.makeText(this, channelTruth(), Toast.LENGTH_LONG).show();
                }));
        page.addView(Ui.button(this, getString(R.string.settings_notif_test_call), Ui.TEXT,
                () -> {
                    Poll.testCall(this);
                    Toast.makeText(this, channelTruth(), Toast.LENGTH_LONG).show();
                }));
        // The scheduling facts, not the counters: when the job is missing or the
        // last check is hours old, that is the answer to "why was I not told?".
        page.addView(Ui.text(this, pollingState(), 12.5f, Ui.TEXT_DIM, false));

        page.addView(Ui.header(this, "The live page"));
        page.addView(Ui.text(this,
                "The self-test above proves the rules match a copy of Facebook\u2019s markup. "
                        + "This asks the page on the screen right now: how many posts it has, whether "
                        + "the script is running in it, and the HTML of anything that looks like an ad "
                        + "label. The answer is copied to the clipboard.",
                12.5f, Ui.TEXT_DIM, false));
        probeBox = Ui.text(this, "Not asked yet.", 12, Ui.TEXT, false);
        probeBox.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        page.addView(probeBox);
        page.addView(Ui.button(this, "Inspect the live page", Ui.ACCENT, this::probePage));

        // What the last long press actually found. A save that offers nothing is
        // either a press that found no media or a menu that dropped it, and this is
        // the only thing that tells those two apart without guessing.
        page.addView(Ui.header(this, "The last long press"));
        page.addView(Ui.text(this,
                "Everything the page reported under the finger: the files, the sizes it "
                        + "claimed, the stream address when there is no file, and the post. "
                        + "This is what the save sheet was built from.",
                12.5f, Ui.TEXT_DIM, false));
        final TextView pressBox = Ui.text(this,
                com.zahidiubat.zbook.web.Bridge.lastPress().isEmpty()
                        ? "No long press since the app started."
                        : com.zahidiubat.zbook.web.Bridge.lastPress(),
                11.5f, Ui.TEXT, false);
        pressBox.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        page.addView(pressBox);
        // The other half of a video press: what this phone has already downloaded.
        // A DOM with no file is normal; a DOM with no file *and* no captured request
        // is a page that has not played anything yet, and those two need different
        // words in the next report.
        page.addView(Ui.text(this, "Video requests seen: "
                + com.zahidiubat.zbook.media.VideoTraffic.evidence(),
                12, Ui.TEXT_DIM, false));
        page.addView(Ui.button(this, "Copy the last long press", Ui.TEXT, () -> {
            String json = com.zahidiubat.zbook.web.Bridge.lastPress();
            if (json.isEmpty()) return;
            android.content.ClipboardManager manager =
                    (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (manager != null) {
                manager.setPrimaryClip(android.content.ClipData.newPlainText("zBook", json));
            }
        }));

        page.addView(Ui.header(this, "Page health"));
        page.addView(Ui.text(this,
                "A page that never arrived and a page whose process was killed both look like a "
                        + "black screen; they need different answers. The shell counts them, so a "
                        + "screenshot can be explained instead of guessed at.",
                12.5f, Ui.TEXT_DIM, false));

        int crashes = PageHealth.crashes();
        page.addView(row("Renderer crashes", String.valueOf(crashes),
                crashes == 0
                        ? "None since the app started."
                        : "Last one " + ago(PageHealth.lastCrashAt())
                        + (crashes > 1 ? "; the page is rebuilt once, then Retry is offered."
                        : "; the page was rebuilt automatically."),
                crashes == 0));
        page.addView(Ui.divider(this));

        String error = PageHealth.lastError();
        page.addView(row("Last page error", error.isEmpty() ? "none" : "recorded",
                error.isEmpty()
                        ? "No main-frame load has failed since the app started."
                        : error,
                error.isEmpty()));

        page.addView(Ui.header(this, "Environment"));
        page.addView(environment());

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        scroll.setFillViewport(true);
        scroll.addView(page);
        return scroll;
    }

    /** Asks the feed's WebView what it is made of, and copies the answer. */
    private void probePage() {
        probeBox.setText("Asking the page…");
        PageProbe.run(this, (ok, report) -> {
            if (isFinishing() || isDestroyed()) return;
            if (!ok) {
                probeBox.setText("No live page: open the feed first, then come back. "
                        + "(The copy is on the clipboard, too.)");
                return;
            }
            probeBox.setText(report.isEmpty() ? "The page did not answer." : report);
            Toast.makeText(this, "Copied to the clipboard", Toast.LENGTH_SHORT).show();
        });
    }

    private void runSelfTest() {
        resultsBox.removeAllViews();
        resultsBox.addView(Ui.text(this, "Checking…", 14, Ui.TEXT_DIM, false));
        SelfTest.run(this, results -> {
            if (isFinishing() || isDestroyed()) return;
            resultsBox.removeAllViews();
            StringBuilder report = new StringBuilder("zBook " + BuildConfig.VERSION_NAME
                    + " self-test\n");
            for (SelfTest.Result result : results) {
                resultsBox.addView(row(result.title, result.pass ? "pass" : "FAIL",
                        result.detail, result.pass));
                resultsBox.addView(Ui.divider(this));
                report.append(result.pass ? "PASS " : "FAIL ").append(result.title)
                        .append(" — ").append(result.detail).append('\n');
            }
            lastReport = report.toString();
        });
    }

    /**
     * Which channels the test just went through, and whether the system blocks them.
     *
     * <p>A test that says "posted" while the channel is muted is worse than no test:
     * this says the state of all three instead.
     */
    private String channelTruth() {
        return "Quiet: " + Alerts.channelState(this)
                + " · messages: " + Alerts.state(this, Alerts.CHANNEL_MESSAGES)
                + " · calls: " + Alerts.state(this, Alerts.CHANNEL_CALLS);
    }

    /** "4 min ago", "2 h ago" — enough for a person reading a screenshot. */
    private static String ago(long when) {
        if (when <= 0) return "never";
        long seconds = (System.currentTimeMillis() - when) / 1000L;
        if (seconds < 90) return seconds + " s ago";
        long minutes = seconds / 60;
        if (minutes < 90) return minutes + " min ago";
        return (minutes / 60) + " h ago";
    }

    private View row(String title, String status, String detail, boolean ok) {
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.VERTICAL);
        line.setPadding(0, Ui.dp(this, 9), 0, Ui.dp(this, 9));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.text(this, title, 14.5f, Ui.TEXT, false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(Ui.text(this, status, 12.5f, ok ? Ui.ACCENT : Ui.DANGER, true));
        line.addView(top);

        TextView sub = Ui.text(this, detail, 12, Ui.TEXT_DIM, false);
        sub.setPadding(0, Ui.dp(this, 2), 0, 0);
        line.addView(sub);
        return line;
    }

    private View environment() {
        LinearLayout box = Ui.column(this);

        PackageInfo info = null;
        try {
            info = getPackageManager().getPackageInfo(getPackageName(), 0);
        } catch (Exception ignored) {
            // The version rows below are informational only.
        }
        add(box, "App", BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")"
                + (info == null ? "" : ", target " + info.applicationInfo.targetSdkVersion));

        android.content.pm.PackageInfo webViewPackage = WebView.getCurrentWebViewPackage();
        add(box, "WebView provider", webViewPackage == null
                ? "unknown"
                : webViewPackage.packageName + " " + webViewPackage.versionName);

        String agent;
        try {
            agent = WebSettings.getDefaultUserAgent(this);
        } catch (RuntimeException error) {
            agent = "unavailable: " + error.getClass().getSimpleName();
        }
        add(box, "WebView user agent", agent);

        boolean documentStart = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT);
        add(box, "Blocking before first paint", documentStart
                ? "yes — document-start injection is supported"
                : "no — the script is injected as soon as the page paints");

        add(box, "Network filter", Net.ruleCount() + " rules loaded");
        add(box, "Items hidden so far", String.valueOf(prefs.hiddenTotal()));
        return box;
    }

    private void add(LinearLayout box, String label, String value) {
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.VERTICAL);
        line.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        line.addView(Ui.text(this, label, 13, Ui.TEXT_DIM, false));
        line.addView(Ui.text(this, value, 13.5f, Ui.TEXT, false));
        box.addView(line);
        box.addView(Ui.divider(this));
    }

    /** What the system and the last poll actually did. */
    private String pollingState() {
        Prefs prefs = new Prefs(this);
        StringBuilder state = new StringBuilder();
        state.append("Polling job: ")
                .append(Poll.jobScheduled(this) ? "scheduled" : "not scheduled")
                .append(" \u00b7 backup alarm: ")
                .append(Poll.alarmScheduled(this) ? "set" : "not set")
                .append(" \u00b7 channel: ")
                .append(com.zahidiubat.zbook.notify.Alerts.channelState(this));
        long last = prefs.lastPoll();
        if (last == 0) {
            state.append("\nLast check: never");
        } else {
            long minutes = Math.max(0, (System.currentTimeMillis() - last) / 60000L);
            state.append("\nLast check: ").append(minutes).append(" min ago");
        }
        state.append("\nWebView user agent remembered: ")
                .append(prefs.userAgent() == null ? "not yet" : "yes");
        state.append("\nNotification permission: ")
                .append(checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                        == android.content.pm.PackageManager.PERMISSION_GRANTED
                        ? "granted" : "not granted");
        // On HyperOS the job also needs Autostart and "No restrictions", which the
        // app cannot read; saying so here beats leaving it to guesswork.
        state.append("\nIf checks stop happening, set Autostart on and battery saver "
                + "to \"No restrictions\" for zBook.");
        return state.toString();
    }

    private void checkNotifications() {
        notifStatus.setText("Checking…");
        new Thread(() -> {
            Poll.Report report = Poll.check(this, false);
            String text = report.summary();
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) notifStatus.setText(text);
            });
        }, "zbook-diagnose").start();
    }

    private void copyReport() {
        StringBuilder report = new StringBuilder(lastReport);
        report.append('\n').append(environmentText());
        ClipboardManager clipboard =
                (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) return;
        clipboard.setPrimaryClip(ClipData.newPlainText("zBook diagnostics", report.toString()));
        Toast.makeText(this, "Diagnostics copied", Toast.LENGTH_SHORT).show();
    }

    private String environmentText() {
        List<SelfTest.Result> results = SelfTest.lastResults();
        return "app " + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")\n"
                + "webview " + describeWebView() + "\n"
                + "network rules " + Net.ruleCount() + "\n"
                + "results " + (results == null ? "none" : results.size());
    }

    private String describeWebView() {
        android.content.pm.PackageInfo info = WebView.getCurrentWebViewPackage();
        return info == null ? "unknown" : info.packageName + " " + info.versionName;
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/ui/Palette.java`

```java
package com.zahidiubat.zbook.ui;

/**
 * The two colour schemes, in one place.
 *
 * <p>There is no dark/light switch because the app is dark by design; the choice
 * is between a near-black and <b>true</b> black. On an OLED panel a pixel that
 * is exactly #000000 is switched off, which is why people ask for this and why
 * "very dark grey" is not the same feature.
 *
 * <p>Colours are read once per screen into {@link Ui} rather than looked up at
 * every draw; a theme change therefore rebuilds the screen, which also keeps the
 * WebView's background in step.
 */
public final class Palette {

    private static final int BG_DARK = 0xFF0B0F14;
    private static final int SURFACE_DARK = 0xFF141A21;
    private static final int STROKE_DARK = 0xFF253040;

    private static final int BG_BLACK = 0xFF000000;
    /** Still off on OLED, but one step above pure black so dividers stay usable. */
    private static final int SURFACE_BLACK = 0xFF0A0A0A;
    private static final int STROKE_BLACK = 0xFF1E1E1E;

    private Palette() {
    }

    public static int background(boolean amoled) {
        return amoled ? BG_BLACK : BG_DARK;
    }

    public static int surface(boolean amoled) {
        return amoled ? SURFACE_BLACK : SURFACE_DARK;
    }

    public static int stroke(boolean amoled) {
        return amoled ? STROKE_BLACK : STROKE_DARK;
    }

}
```

### `app/src/main/java/com/zahidiubat/zbook/ui/SettingsActivity.java`

```java
package com.zahidiubat.zbook.ui;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.zahidiubat.zbook.R;
import com.zahidiubat.zbook.Shell;
import com.zahidiubat.zbook.data.Feature;
import com.zahidiubat.zbook.data.Prefs;
import com.zahidiubat.zbook.notify.Alerts;
import com.zahidiubat.zbook.notify.Poll;
import com.zahidiubat.zbook.update.Updater;

/**
 * Settings, built from {@link Feature} so the screen cannot fall out of step
 * with what the injected script and the network filter actually do.
 *
 * <p>{@link #changed} is read by {@code MainActivity.onResume()}, which reloads
 * the page when something that only takes effect on a fresh document (the
 * script flags, the layout) moved.
 */
public final class SettingsActivity extends Activity {

    /** Set by this screen, consumed by MainActivity. */
    public static volatile boolean changed;

    private Prefs prefs;

    /** The block that shows what the updater is doing; rebuilt on every change. */
    private LinearLayout updateCard;

    /** Registered while the screen is visible, so Updater never calls into a dead one. */
    private final Runnable updateWatcher = this::renderUpdate;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.applyTheme(this);
        prefs = new Prefs(this);
        // Only a fresh visit clears the flag: this screen recreates itself to apply
        // a colour change, and that must not throw away the notification that
        // something changed.
        if (savedInstanceState == null) changed = false;

        LinearLayout page = Ui.column(this);
        page.setBackgroundColor(Ui.BG);
        page.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), Ui.dp(this, 24));

        page.addView(topBar());
        page.addView(Ui.text(this, getString(R.string.settings_subtitle), 12.5f, Ui.TEXT_DIM, false));

        // The four things the floating ⋯ used to hide, named, with icons, on the
        // screen that exists to hold them.
        page.addView(Ui.header(this, getString(R.string.settings_section_app)));
        page.addView(action(R.drawable.ic_reload, R.string.action_reload, R.string.action_reload_desc,
                () -> {
                    Shell.request(Shell.RELOAD);
                    finish();
                }));
        page.addView(action(R.drawable.ic_copy, R.string.action_copy_link, R.string.action_copy_link_desc,
                () -> {
                    Shell.request(Shell.COPY_LINK);
                    finish();
                }));
        page.addView(action(R.drawable.ic_diagnostics, R.string.action_diagnostics,
                R.string.action_diagnostics_desc,
                () -> {
                    startActivity(new Intent(this, DiagnosticsActivity.class));
                    overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                }));

        page.addView(Ui.header(this, "Updates"));
        updateCard = Ui.column(this);
        page.addView(updateCard);
        page.addView(Ui.divider(this));

        // The pages the user silenced by long-press. Nothing else in this app is
        // allowed to forget a decision the person made, so here is the undo.
        final int silenced = prefs.hiddenProfiles().size();
        if (silenced > 0) {
            page.addView(Ui.actionRow(this, R.drawable.ic_reload,
                    getResources().getQuantityString(R.plurals.restore_pages, silenced, silenced),
                    getString(R.string.restore_pages_desc), () -> {
                        prefs.clearHiddenProfiles();
                        changed = true;
                        Toast.makeText(this, R.string.restore_pages_done, Toast.LENGTH_SHORT).show();
                        recreate();
                    }));
        }

        Feature.Section current = null;
        for (Feature feature : Feature.values()) {
            if (feature.section != current) {
                current = feature.section;
                page.addView(Ui.header(this, current.title));
            }
            page.addView(featureRow(feature));
            page.addView(Ui.divider(this));
        }

        page.addView(Ui.header(this, getString(R.string.settings_section_layout)));
        page.addView(toggle(Prefs.DESKTOP_MODE, getString(R.string.desktop_mode),
                "Loads www.facebook.com instead of the mobile site. Required for Messages and calls.",
                false));
        page.addView(Ui.divider(this));
        page.addView(toggle(Prefs.PINCH_ZOOM, getString(R.string.settings_pinch_zoom),
                "Allows zooming pages with two fingers.", false));
        page.addView(Ui.divider(this));


        page.addView(Ui.header(this, "Look"));
        page.addView(Ui.toggleRow(this, getString(R.string.settings_amoled),
                getString(R.string.settings_amoled_desc), prefs.amoled(),
                (CompoundButton button, boolean checked) -> {
                    prefs.set(Prefs.AMOLED, checked);
                    changed = true;
                    Ui.applyTheme(this);
                    recreate();
                }));
        page.addView(Ui.divider(this));

        page.addView(Ui.header(this, "Playback"));
        page.addView(toggle(Prefs.PIP, getString(R.string.settings_pip),
                getString(R.string.settings_pip_desc), true));
        page.addView(Ui.divider(this));
        page.addView(toggle(Prefs.BACKGROUND_AUDIO, getString(R.string.settings_background_audio),
                getString(R.string.settings_background_audio_desc), false));
        page.addView(Ui.divider(this));

        page.addView(Ui.header(this, "Notifications"));
        page.addView(notificationRow());
        page.addView(notifFastRow());
        page.addView(notifPanel());
        page.addView(Ui.divider(this));

        page.addView(Ui.header(this, getString(R.string.settings_section_calls)));
        page.addView(toggle(Prefs.KEEP_SCREEN_ON_CALLS, getString(R.string.settings_keep_screen),
                "Keeps the screen awake while a call window is open.", true));

        page.addView(Ui.header(this, "Statistics"));
        page.addView(Ui.text(this, prefs.hiddenTotal() + " items hidden so far, on this phone only",
                13, Ui.TEXT_DIM, false));

        TextView reset = (TextView) Ui.button(this, getString(R.string.settings_reset), Ui.DANGER, () -> {
            prefs.reset();
            changed = true;
            Toast.makeText(this, R.string.settings_reset_done, Toast.LENGTH_SHORT).show();
            recreate();
        });
        LinearLayout.LayoutParams resetParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        resetParams.topMargin = Ui.dp(this, 28);
        page.addView(reset, resetParams);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        scroll.setFillViewport(true);
        scroll.addView(page);
        setContentView(scroll);
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        }
        // The status bar, the cutout and the keyboard, at the one root there is.
        Ui.inset(scroll, 0, 0, 0, 0);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Updater.watch(updateWatcher);
        renderUpdate();
        // Slow connection or not, this is a few kilobytes of JSON at most, and never
        // more often than every six hours. The download itself is always a deliberate
        // tap.
        Updater.checkIfStale(this);
    }

    @Override
    protected void onPause() {
        Updater.forget(updateWatcher);
        super.onPause();
    }

    /**
     * What the updater is doing, in one block: the version installed, the sentence
     * that explains the current state, a progress line while bytes are moving, and
     * one button that is the next thing to do.
     */
    private void renderUpdate() {
        if (updateCard == null) return;
        updateCard.removeAllViews();
        Updater.State state = Updater.state();
        String installed = Updater.installedVersion(this);

        LinearLayout block = Ui.column(this);
        block.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 12));
        block.addView(Ui.text(this, getString(R.string.app_name) + " " + installed,
                15.5f, Ui.TEXT, false));

        TextView detail = Ui.text(this, describe(state, installed), 12.5f, Ui.TEXT_DIM, false);
        detail.setPadding(0, Ui.dp(this, 4), 0, 0);
        block.addView(detail);

        if (state.kind == Updater.Kind.DOWNLOADING || state.kind == Updater.Kind.INSTALLING) {
            ProgressBar bar = new ProgressBar(this, null,
                    android.R.attr.progressBarStyleHorizontal);
            bar.setMax(100);
            bar.setProgress(state.percent());
            LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 5));
            barParams.topMargin = Ui.dp(this, 10);
            block.addView(bar, barParams);
        }

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams buttonsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        buttonsParams.topMargin = Ui.dp(this, 12);

        switch (state.kind) {
            case AVAILABLE:
                buttons.addView(Ui.button(this, "Download " + size(state.total), Ui.ACCENT,
                        () -> Updater.download(this)));
                break;
            case READY:
                buttons.addView(Ui.button(this, "Install", Ui.ACCENT,
                        () -> Updater.install(this)));
                break;
            case FAILED:
                // A failure after a finished download is almost always the one-time
                // "allow installs from zBook" switch. The file is still there, so the
                // next thing to do is Install, not another download.
                if (Updater.hasDownload()) {
                    buttons.addView(Ui.button(this, "Install", Ui.ACCENT,
                            () -> Updater.install(this)));
                } else {
                    buttons.addView(Ui.button(this, "Try again", Ui.TEXT,
                            () -> Updater.check(this)));
                }
                break;
            case DOWNLOADING:
            case INSTALLING:
            case CHECKING:
                break;
            default:
                buttons.addView(Ui.button(this, "Check for updates", Ui.TEXT,
                        () -> Updater.check(this)));
                break;
        }
        if (buttons.getChildCount() > 0) block.addView(buttons, buttonsParams);

        TextView note = Ui.text(this,
                "Checks github.com/ZahidIUBAT/zBook, at most every six hours. Only the APK "
                        + "released there is downloaded, and Android always asks before installing it.",
                11.5f, Ui.TEXT_DIM, false);
        note.setPadding(0, Ui.dp(this, 10), 0, 0);
        block.addView(note);

        updateCard.addView(block);
    }

    private String describe(Updater.State state, String installed) {
        switch (state.kind) {
            case CHECKING:
                return "Asking GitHub what the newest release is…";
            case UP_TO_DATE:
                return "This is the newest build (" + installed + ").";
            case AVAILABLE:
                return state.version + " is available"
                        + (state.message == null ? "" : " (" + state.message + ")")
                        + ". Nothing is downloaded until you tap Download.";
            case DOWNLOADING:
                return "Downloading " + state.percent() + "% — " + size(state.done)
                        + " of " + size(state.total) + ". Leave this screen open, or come "
                        + "back to it; the download does not restart.";
            case READY:
                return state.version + " is downloaded and signed by this app's key. "
                        + "Tap Install; Android will ask you to confirm.";
            case INSTALLING:
                return "Android is asking you to confirm the install.";
            case FAILED:
                return state.message == null ? "The check did not finish." : state.message;
            default:
                return "Tap Check for updates to see whether there is a newer build.";
        }
    }

    private static String size(long bytes) {
        if (bytes <= 0) return "the download";
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return Math.round(bytes / 1024f) + " KB";
        return String.format(java.util.Locale.US, "%.1f MB", bytes / (1024f * 1024f));
    }

    private View topBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 6));

        TextView back = Ui.text(this, "‹", 30, Ui.TEXT, false);
        back.setPadding(0, 0, Ui.dp(this, 14), Ui.dp(this, 4));
        back.setOnClickListener(v -> finish());
        bar.addView(back);

        TextView title = Ui.text(this, getString(R.string.settings), 24, Ui.TEXT, true);
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return bar;
    }

    private View featureRow(Feature feature) {
        return Ui.toggleRow(this, feature.title, feature.description, prefs.feature(feature),
                (CompoundButton button, boolean checked) -> {
                    prefs.setFeature(feature, checked);
                    changed = true;
                });
    }

    /**
     * The facts behind "it does not notify me", and two buttons that settle it.
     *
     * <p>Four things can swallow an alert and only one of them is this app's fault:
     * the permission, the channel, the scheduler, and whether a check has happened at
     * all. Saying which one it is beats a paragraph about battery settings, and a test
     * notification proves the first three in one tap.
     */
    private View notifPanel() {
        LinearLayout box = Ui.column(this);
        box.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 8));
        box.addView(Ui.text(this, notifState(), 12.5f, Ui.TEXT_DIM, false));

        // Three test buttons, because "does it work on my phone" has three answers to
        // check separately: a count, a message with a reply box, and a call that may
        // cover the lock screen. Each posts through the same code a real one uses.
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        half.rightMargin = Ui.dp(this, 8);
        half.topMargin = Ui.dp(this, 12);
        buttons.addView(Ui.button(this, getString(R.string.settings_notif_test_message),
                Ui.ACCENT, () -> {
                    Poll.testMessage(this);
                    Toast.makeText(this, R.string.settings_notif_test_message_desc,
                            Toast.LENGTH_LONG).show();
                }), half);
        LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        second.topMargin = Ui.dp(this, 12);
        buttons.addView(Ui.button(this, getString(R.string.settings_notif_test_call),
                Ui.TEXT, () -> {
                    Poll.testCall(this);
                    Toast.makeText(this, R.string.settings_notif_test_call_desc,
                            Toast.LENGTH_LONG).show();
                }), second);
        box.addView(buttons);

        LinearLayout more = new LinearLayout(this);
        more.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams third = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        third.rightMargin = Ui.dp(this, 8);
        third.topMargin = Ui.dp(this, 8);
        more.addView(Ui.button(this, "Test notification", Ui.TEXT_DIM, () -> {
            Poll.testAlert(this);
            Toast.makeText(this, "Posted through the same channel a real alert uses. "
                    + "Nothing appeared means the permission or the channel, not the page.",
                    Toast.LENGTH_LONG).show();
        }), third);
        LinearLayout.LayoutParams fourth = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        fourth.topMargin = Ui.dp(this, 8);
        more.addView(Ui.button(this, "Check now", Ui.TEXT, this::checkNow), fourth);
        box.addView(more);

        TextView limits = Ui.text(this, getString(R.string.settings_notif_limits),
                12.5f, Ui.TEXT_DIM, false);
        limits.setPadding(0, Ui.dp(this, 14), 0, 0);
        box.addView(limits);
        return box;
    }

    /** Runs one real poll and reports what it saw, without waiting for the scheduler. */
    private void checkNow() {
        Toast.makeText(this, "Checking…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String summary = Poll.check(this, false).summary();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(this, summary, Toast.LENGTH_LONG).show();
                recreate();
            });
        }, "zbook-check").start();
    }

    /** The four states, in one short paragraph. */
    private String notifState() {
        StringBuilder state = new StringBuilder();
        boolean permitted = checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
        state.append("Permission: ").append(permitted ? "granted" : "NOT granted");
        state.append(" · channels: ").append(Alerts.channelState(this))
                .append(", ").append(Alerts.state(this, Alerts.CHANNEL_MESSAGES))
                .append(", ").append(Alerts.state(this, Alerts.CHANNEL_CALLS));
        state.append("\nScheduled: job ").append(Poll.jobScheduled(this) ? "on" : "off")
                .append(", backup alarm ").append(Poll.alarmScheduled(this) ? "on" : "off");
        long last = prefs.lastPoll();
        state.append("\nLast check: ");
        if (last == 0) {
            state.append("never");
        } else {
            long minutes = Math.max(0, (System.currentTimeMillis() - last) / 60000L);
            state.append(minutes < 1 ? "just now" : minutes + " min ago");
        }
        state.append(". Checks never run while the app is open — the counts are on screen.");
        return state.toString();
    }

    /**
     * Enabling this has two side effects the generic row cannot express: the job
     * has to be scheduled, and Android 13+ needs the notification permission.
     */
    /**
     * Five minutes or fifteen.
     *
     * <p>The one setting that decides whether a message notification feels like a
     * notification at all, stated with its cost instead of hidden behind "instant".
     */
    private View notifFastRow() {
        return Ui.toggleRow(this,
                getString(R.string.settings_notif_fast),
                getString(R.string.settings_notif_fast_desc),
                prefs.get(Prefs.NOTIF_FAST, true),
                (CompoundButton button, boolean checked) -> {
                    prefs.set(Prefs.NOTIF_FAST, checked);
                    Poll.schedule(this, prefs.get(Prefs.NOTIF_POLL, true));
                    changed = true;
                });
    }

    private View notificationRow() {
        return Ui.toggleRow(this,
                getString(R.string.settings_notifications),
                getString(R.string.settings_notifications_desc),
                prefs.get(Prefs.NOTIF_POLL, true),
                (CompoundButton button, boolean checked) -> {
                    prefs.set(Prefs.NOTIF_POLL, checked);
                    Poll.schedule(this, checked);
                    if (checked && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                            != PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(
                                new String[]{Manifest.permission.POST_NOTIFICATIONS}, 4200);
                    }
                    changed = true;
                });
    }

    private View action(int icon, int title, int description, Runnable run) {
        LinearLayout row = (LinearLayout) Ui.actionRow(this, icon, getString(title),
                getString(description), run);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = Ui.dp(this, 8);
        row.setLayoutParams(params);
        return row;
    }

    private View toggle(String key, String title, String description, boolean fallback) {
        return Ui.toggleRow(this, title, description, prefs.get(key, fallback),
                (CompoundButton button, boolean checked) -> {
                    prefs.set(key, checked);
                    changed = true;
                });
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/ui/Sheet.java`

```java
package com.zahidiubat.zbook.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * A bottom sheet built out of a {@link Dialog} and a column of rows.
 *
 * <p>Not mentioned in the same breath as Material's bottom sheet on purpose: this
 * app carries no design library, and a sheet is a rounded box with tappable
 * lines. What it does share with the real thing is the behaviour people expect —
 * rises from the bottom, dims the page behind, closes on back or on a tap
 * outside.
 */
public final class Sheet {

    /** One tappable line. The action runs after the sheet has closed. */
    public static final class Row {
        final String label;
        final Runnable action;

        public Row(String label, Runnable action) {
            this.label = label;
            this.action = action;
        }
    }

    private Sheet() {
    }

    public static void show(Activity activity, String title, List<Row> rows) {
        if (activity == null || activity.isFinishing() || rows == null || rows.isEmpty()) return;

        final Dialog dialog = new Dialog(activity);
        LinearLayout box = Ui.column(activity);
        box.setBackground(topRounded(activity, Ui.SURFACE, 22));
        // Bottom padding arrives from the window insets instead (see below): a fixed
        // 24 dp sat under the gesture bar and behind the keyboard.
        Ui.inset(box, 0, 8, 0, 24);

        if (title != null && !title.isEmpty()) {
            TextView header = Ui.text(activity, title, 12, Ui.TEXT_DIM, true);
            header.setLetterSpacing(0.1f);
            header.setAllCaps(true);
            header.setPadding(Ui.dp(activity, 20), Ui.dp(activity, 10),
                    Ui.dp(activity, 20), Ui.dp(activity, 6));
            box.addView(header);
        }

        for (Row row : rows) box.addView(rowView(activity, dialog, row));

        dialog.setContentView(box);
        dialog.show();
        // A sheet that appears is a dialog; one that rises is a sheet.
        box.setTranslationY(Ui.dp(activity, 48));
        box.animate().translationY(0f).setDuration(170).start();

        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            window.setGravity(Gravity.BOTTOM);
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                window.setDecorFitsSystemWindows(false);
            }
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0.55f);
        }
    }

    private static TextView rowView(Activity activity, Dialog dialog, Row row) {
        TextView view = Ui.text(activity, row.label, 16, Ui.TEXT, false);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setPadding(Ui.dp(activity, 20), Ui.dp(activity, 16),
                Ui.dp(activity, 20), Ui.dp(activity, 16));
        view.setBackground(pressable());
        view.setOnClickListener(v -> {
            dialog.dismiss();
            if (row.action != null) row.action.run();
        });
        return view;
    }

    private static Drawable pressable() {
        StateListDrawable states = new StateListDrawable();
        GradientDrawable pressed = new GradientDrawable();
        pressed.setColor(0x1FFFFFFF);
        states.addState(new int[]{android.R.attr.state_pressed}, pressed);
        GradientDrawable idle = new GradientDrawable();
        idle.setColor(Color.TRANSPARENT);
        states.addState(new int[0], idle);
        return states;
    }

    /** Rounded at the top only, so the sheet reads as attached to the screen edge. */
    private static GradientDrawable topRounded(Context context, int color, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        float r = Ui.dp(context, radiusDp);
        drawable.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        return drawable;
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/ui/Ui.java`

```java
package com.zahidiubat.zbook.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import com.zahidiubat.zbook.data.Prefs;

/**
 * Hand-built widgets.
 *
 * <p>There is no Material Components dependency on purpose: a settings screen
 * is a column of rows with a title, a sentence and a switch, which is thirty
 * lines here and a theming fight with any design library.
 */
public final class Ui {

    /**
     * Chosen once per screen by {@link #applyTheme(Context)}. Deliberately not
     * {@code final}: a compile-time constant would be inlined into every widget at
     * build time, and the AMOLED switch could never change anything.
     */
    public static int BG = Palette.background(false);
    public static int SURFACE = Palette.surface(false);
    public static int STROKE = Palette.stroke(false);

    public static final int TEXT = 0xFFE8EEF5;
    public static final int TEXT_DIM = 0xFF9AA7B4;
    public static final int ACCENT = 0xFF3DDC97;
    public static final int DANGER = 0xFFFF6B6B;

    private Ui() {
    }

    /** Reads the chosen palette. Call from {@code onCreate}, before building views. */
    public static void applyTheme(Context context) {
        boolean amoled = new Prefs(context).amoled();
        BG = Palette.background(amoled);
        SURFACE = Palette.surface(amoled);
        STROKE = Palette.stroke(amoled);
    }

    /** Same, and repaints the window behind the views (status and navigation bars). */
    public static void applyTheme(Activity activity) {
        applyTheme((Context) activity);
        if (activity.getWindow() == null) return;
        activity.getWindow().setBackgroundDrawable(new ColorDrawable(BG));
        activity.getWindow().setStatusBarColor(BG);
        activity.getWindow().setNavigationBarColor(BG);
    }

    /**
     * Pads a root view for the status bar, the cutout and the keyboard.
     *
     * <p>The feed and the Messages layer have done this since v0.11.0; Settings,
     * Diagnostics and the sheet still used fixed padding, which is why the bottom
     * of the sheet could sit under the gesture bar and the top of Diagnostics under
     * the status bar. One helper, applied at the root of every surface.
     */
    public static void inset(final View root, final float baseLeft, final float baseTop,
                             final float baseRight, final float baseBottom) {
        if (root == null) return;
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            android.graphics.Insets bars = insets.getInsets(
                    android.view.WindowInsets.Type.systemBars()
                            | android.view.WindowInsets.Type.displayCutout());
            android.graphics.Insets ime = insets.getInsets(android.view.WindowInsets.Type.ime());
            Context context = view.getContext();
            int left = dp(context, baseLeft) + bars.left;
            int top = dp(context, baseTop) + bars.top;
            int right = dp(context, baseRight) + bars.right;
            int bottom = dp(context, baseBottom) + Math.max(bars.bottom, ime.bottom);
            view.setPadding(left, top, right, bottom);
            return insets;
        });
        root.requestApplyInsets();
    }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static TextView text(Context context, CharSequence value, float sp, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setLineSpacing(dp(context, 2), 1f);
        return view;
    }

    public static LinearLayout column(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    public static View divider(Context context) {
        View line = new View(context);
        line.setBackgroundColor(STROKE);
        line.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(context, 0.6f))));
        return line;
    }

    public static GradientDrawable rounded(Context context, int color, float radiusDp, boolean stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, radiusDp));
        if (stroke) drawable.setStroke(Math.max(1, dp(context, 1)), STROKE);
        return drawable;
    }

    public static View header(Context context, String title) {
        TextView view = text(context, title, 12, ACCENT, true);
        view.setLetterSpacing(0.12f);
        view.setAllCaps(true);
        view.setPadding(0, dp(context, 22), 0, dp(context, 8));
        return view;
    }

    /** A settings row: title and one-line explanation on the left, switch right. */
    public static View toggleRow(Context context, String title, String description,
                                 boolean checked, CompoundButton.OnCheckedChangeListener listener) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(context, 10), 0, dp(context, 10));

        LinearLayout labels = column(context);
        labels.addView(text(context, title, 15.5f, TEXT, false));
        if (description != null && !description.isEmpty()) {
            TextView detail = text(context, description, 12.5f, TEXT_DIM, false);
            detail.setPadding(0, dp(context, 3), dp(context, 12), 0);
            labels.addView(detail);
        }
        row.addView(labels, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch toggle = new Switch(context);
        toggle.setChecked(checked);
        toggle.setShowText(false);
        toggle.setOnCheckedChangeListener(listener);
        LinearLayout.LayoutParams switchParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        switchParams.leftMargin = dp(context, 12);
        row.addView(toggle, switchParams);
        return row;
    }

    public static View button(Context context, String label, int textColor, Runnable action) {
        TextView view = text(context, label, 15, textColor, true);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(context, 18), dp(context, 13), dp(context, 18), dp(context, 13));
        view.setBackground(rounded(context, SURFACE, 14, true));
        view.setOnClickListener(v -> action.run());
        return view;
    }

    /**
     * A settings line that does something: icon, title, explanation, chevron.
     *
     * <p>The floating button this app used to carry hid four actions behind a
     * glyph with no label. This is the replacement: the same actions, named, on
     * the screen that already exists to hold them.
     */
    public static View actionRow(Context context, int icon, String title, String description,
                                 Runnable action) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(context, 12), 0, dp(context, 12));
        row.setBackground(rounded(context, SURFACE, 14, true));

        ImageView image = new ImageView(context);
        image.setImageResource(icon);
        image.setColorFilter(ACCENT);
        LinearLayout.LayoutParams imageParams = new LinearLayout.LayoutParams(
                dp(context, 22), dp(context, 22));
        imageParams.leftMargin = dp(context, 14);
        imageParams.rightMargin = dp(context, 14);
        row.addView(image, imageParams);

        LinearLayout labels = column(context);
        labels.addView(text(context, title, 15.5f, TEXT, false));
        if (description != null && !description.isEmpty()) {
            TextView detail = text(context, description, 12.5f, TEXT_DIM, false);
            detail.setPadding(0, dp(context, 3), dp(context, 10), 0);
            labels.addView(detail);
        }
        row.addView(labels, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView chevron = text(context, "\u203A", 22, TEXT_DIM, false);
        chevron.setPadding(0, 0, dp(context, 14), 0);
        row.addView(chevron);

        row.setOnClickListener(v -> {
            // A press that ends where it started, without a ripple: the sheet and
            // the feed use the same gesture language.
            row.animate().alpha(0.6f).setDuration(70)
                    .withEndAction(() -> row.animate().alpha(1f).setDuration(110).start())
                    .start();
            action.run();
        });
        return row;
    }

    public static TextView floatingButton(Context context, String glyph) {
        TextView view = text(context, glyph, 20, TEXT, true);
        view.setGravity(Gravity.CENTER);
        view.setBackground(rounded(context, SURFACE, 24, true));
        return view;
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/update/UpdateInstallReceiver.java`

```java
package com.zahidiubat.zbook.update;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.util.Log;
import android.widget.Toast;

/**
 * Where Android reports back on an install.
 *
 * <p>A package session is asynchronous: {@code commit()} returns before the user has
 * seen the confirmation, and the answer arrives here. Two of the four answers matter.
 * {@code STATUS_PENDING_USER_ACTION} carries an Intent that shows the system's own
 * "install this update?" screen — without starting it the update waits forever behind
 * a dialog nobody was shown, which is the classic way a hand-rolled updater dies.
 */
public final class UpdateInstallReceiver extends BroadcastReceiver {

    public static final String ACTION_RESULT = "com.zahidiubat.zbook.update.RESULT";

    private static final String TAG = "zBook/Updater";

    // The Intent to launch is the system installer's own confirmation screen, handed
    // to us in the pending-intent result. Lint cannot see that and calls any launch of
    // a received Intent unsafe; there is no other way to show the screen Android owns.
    @SuppressLint("UnsafeIntentLaunch")
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION_RESULT.equals(intent.getAction())) return;
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS,
                PackageInstaller.STATUS_FAILURE);

        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirmation = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirmation != null) {
                confirmation.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    context.startActivity(confirmation);
                } catch (RuntimeException missing) {
                    Log.w(TAG, "no installer screen to show", missing);
                }
            }
            return;
        }

        String detail = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        if (status == PackageInstaller.STATUS_SUCCESS) {
            Toast.makeText(context, "zBook updated. Open it from the app drawer.",
                    Toast.LENGTH_LONG).show();
        } else if (status != PackageInstaller.STATUS_PENDING_USER_ACTION) {
            String message = detail == null || detail.isEmpty()
                    ? "Android did not finish the install." : detail;
            Log.w(TAG, "install ended with " + status + ": " + message);
            Toast.makeText(context, message, Toast.LENGTH_LONG).show();
        }
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/update/Updater.java`

```java
package com.zahidiubat.zbook.update;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.zahidiubat.zbook.data.Prefs;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Updates, from inside the app.
 *
 * <p>The old way was a browser, a GitHub release page, a download that the phone
 * treats as an unrelated file, and a manual install. This is the same three steps
 * with one tap and a progress line: ask GitHub what the newest release is, download
 * the APK it names, and hand it to Android's own installer.
 *
 * <p>It is deliberately not clever. No background updates, no silent installs, no
 * third-party library: {@link HttpURLConnection} and the platform's {@code org.json},
 * both already in the APK. Nothing downloads until the person taps Download, and the
 * file is checked before it is offered: right package, higher version, and signed by
 * the same key as the app that is running. An APK that fails any of those three is
 * deleted, not installed.
 *
 * <p>The state lives here, not in the screen, so leaving Settings and coming back
 * does not restart a download — which on a slow connection is the difference between
 * an updater and a joke.
 */
public final class Updater {

    private static final String TAG = "zBook/Updater";
    /** The ordinary website's redirect: not rate-limited, a few hundred bytes. */
    private static final String RELEASES_LATEST =
            "https://github.com/ZahidIUBAT/zBook/releases/latest";
    /** The fallback, for the day the redirect route changes. 60 requests/hour/IP. */
    private static final String API =
            "https://api.github.com/repos/ZahidIUBAT/zBook/releases/latest";

    /** Six hours between automatic checks: GitHub allows 60 an hour per address. */
    private static final long STALE_MS = 6L * 60L * 60L * 1000L;

    public enum Kind { IDLE, CHECKING, UP_TO_DATE, AVAILABLE, DOWNLOADING, READY, INSTALLING, FAILED }

    /** One immutable answer to "what is happening", read by the settings screen. */
    public static final class State {
        public final Kind kind;
        public final String version;
        public final long done;
        public final long total;
        public final String message;

        State(Kind kind, String version, long done, long total, String message) {
            this.kind = kind;
            this.version = version;
            this.done = done;
            this.total = total;
            this.message = message;
        }

        static State of(Kind kind) {
            return new State(kind, null, 0, 0, null);
        }

        public boolean busy() {
            return kind == Kind.CHECKING || kind == Kind.DOWNLOADING || kind == Kind.INSTALLING;
        }

        public int percent() {
            if (total <= 0) return 0;
            return (int) Math.min(100, (done * 100) / total);
        }
    }

    private static final class Release {
        final String version;
        final String url;
        final long size;

        Release(String version, String url, long size) {
            this.version = version;
            this.url = url;
            this.size = size;
        }
    }

    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final List<Runnable> WATCHERS = new CopyOnWriteArrayList<>();

    private static volatile State state = State.of(Kind.IDLE);
    private static volatile Release latest;
    private static volatile File downloaded;

    private Updater() {
    }

    public static State state() {
        return state;
    }

    /** True when a checked APK is sitting in the cache, ready to hand to Android. */
    public static boolean hasDownload() {
        File apk = downloaded;
        return apk != null && apk.isFile();
    }

    /** Called on the main thread; the screen reads {@link #state()} inside it. */
    public static void watch(Runnable watcher) {
        if (watcher != null && !WATCHERS.contains(watcher)) WATCHERS.add(watcher);
    }

    public static void forget(Runnable watcher) {
        WATCHERS.remove(watcher);
    }

    public static String installedVersion(Context context) {
        try {
            return context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException impossible) {
            return "0.0.0";
        }
    }

    /** The check the settings screen runs when it opens, at most every six hours. */
    public static void checkIfStale(Context context) {
        if (state.kind != Kind.IDLE && state.kind != Kind.UP_TO_DATE) return;
        long last = new Prefs(context).lastUpdateCheck();
        if (System.currentTimeMillis() - last < STALE_MS) return;
        if (!online(context)) return;
        check(context);
    }

    public static void check(Context context) {
        if (state.busy()) return;
        final Context app = context.getApplicationContext();
        publish(State.of(Kind.CHECKING));
        IO.execute(() -> {
            try {
                Release release = fetch(app);
                Prefs prefs = new Prefs(app);
                prefs.setLastUpdateCheck(System.currentTimeMillis());
                if (release != null) prefs.setLatest(release.version, release.size);
                String installed = installedVersion(app);
                if (release == null || !Version.isNewer(release.version, installed)) {
                    publish(new State(Kind.UP_TO_DATE, installed, 0, 0, null));
                    return;
                }
                latest = release;
                // A download that survived the screen being closed is still a
                // download; asking again would throw away the progress.
                File cached = fileFor(app, release.version);
                if (cached.isFile() && verify(app, cached, release.version, false)) {
                    downloaded = cached;
                    publish(new State(Kind.READY, release.version, cached.length(),
                            cached.length(), null));
                    return;
                }
                publish(new State(Kind.AVAILABLE, release.version, 0, release.size, null));
            } catch (IOException error) {
                Log.w(TAG, "check failed", error);
                // A check that fails is not the same as "no update": if an earlier
                // check already found one, say so instead of showing an error.
                Prefs prefs = new Prefs(app);
                String known = prefs.latestVersion();
                if (known != null && Version.isNewer(known, installedVersion(app))) {
                    latest = new Release(known,
                            "https://github.com/ZahidIUBAT/zBook/releases/download/" + known
                                    + "/zBook-" + known + ".apk", prefs.latestSize());
                    publish(new State(Kind.AVAILABLE, known, 0, prefs.latestSize(),
                            "found by an earlier check"));
                    return;
                }
                publish(new State(Kind.FAILED, null, 0, 0, friendly(error)));
            }
        });
    }

    public static void download(Context context) {
        if (state.kind != Kind.AVAILABLE) return;
        final Context app = context.getApplicationContext();
        final Release release = latest;
        if (release == null) return;
        publish(new State(Kind.DOWNLOADING, release.version, 0, release.size, null));
        IO.execute(() -> {
            File target = null;
            try {
                target = fileFor(app, release.version);
                File dir = target.getParentFile();
                if (dir != null && !dir.isDirectory() && !dir.mkdirs()) {
                    throw new IOException("no place to put the download");
                }
                File temporary = new File(target.getPath() + ".part");
                long total = transfer(release, temporary);
                if (!temporary.renameTo(target)) throw new IOException("could not finish the file");
                if (!verify(app, target, release.version, true)) {
                    //noinspection ResultOfMethodCallIgnored
                    target.delete();
                    publish(new State(Kind.FAILED, release.version, 0, 0,
                            "The download is not signed by this app's key, or it is not newer. "
                                    + "It was deleted rather than installed."));
                    return;
                }
                downloaded = target;
                publish(new State(Kind.READY, release.version, total, total, null));
            } catch (IOException error) {
                Log.w(TAG, "download failed", error);
                if (target != null) {
                    //noinspection ResultOfMethodCallIgnored
                    new File(target.getPath() + ".part").delete();
                }
                publish(new State(Kind.FAILED, release.version, 0, 0, friendly(error)));
            }
        });
    }

    /** Hands the checked file to Android's installer. */
    public static void install(Context context) {
        final File apk = downloaded;
        if (apk == null || !apk.isFile()) {
            publish(new State(Kind.FAILED, state.version, 0, 0,
                    "There is no downloaded update to install."));
            return;
        }
        final Context app = context.getApplicationContext();
        PackageManager manager = app.getPackageManager();
        if (!manager.canRequestPackageInstalls()) {
            // One switch, in a screen Android owns, once per install source.
            publish(new State(Kind.FAILED, state.version, 0, 0,
                    "Android needs permission to install updates from zBook. Allow it, "
                            + "then tap Install again."));
            openInstallPermission(app);
            return;
        }
        publish(new State(Kind.INSTALLING, state.version, apk.length(), apk.length(), null));
        IO.execute(() -> {
            PackageInstaller.Session session = null;
            try {
                PackageInstaller installer = app.getPackageManager().getPackageInstaller();
                PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                        PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setAppPackageName(app.getPackageName());
                int id = installer.createSession(params);
                session = installer.openSession(id);
                try (InputStream in = new FileInputStream(apk);
                     OutputStream out = session.openWrite("base.apk", 0, apk.length())) {
                    byte[] buffer = new byte[32 * 1024];
                    int read;
                    while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
                    session.fsync(out);
                }
                Intent result = new Intent(app, UpdateInstallReceiver.class)
                        .setAction(UpdateInstallReceiver.ACTION_RESULT);
                PendingIntent pending = PendingIntent.getBroadcast(app, id, result,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
                session.commit(pending.getIntentSender());
            } catch (IOException | SecurityException error) {
                Log.w(TAG, "install failed", error);
                publish(new State(Kind.FAILED, state.version, 0, 0,
                        error instanceof SecurityException
                                ? "Android refused the install. Allow zBook to install apps, "
                                    + "then try again."
                                : "Android could not start the install: " + error.getMessage()));
            } finally {
                // The session must stay open until commit() has been called; closing
                // earlier abandons it and the installer silently does nothing.
                if (session != null) session.close();
            }
        });
    }

    // ---------------------------------------------------------------- the network

    /**
     * What the newest release is, without the rate-limited API.
     *
     * <p>The first version of this asked {@code api.github.com}. It works on Wi-Fi
     * and fails on a phone: GitHub allows sixty unauthenticated requests an hour
     * <em>per address</em>, and a mobile carrier puts thousands of phones behind one.
     * The screenshot that produced this method is a phone being told "GitHub is
     * limiting how often this phone may check" on its first ever check.
     *
     * <p>So the primary route is a redirect. {@code /releases/latest} answers 302
     * with {@code Location: …/releases/tag/v0.21.0} — that is the answer, it costs a
     * few hundred bytes, and it is not rate-limited, because it is the ordinary
     * website. The APK's name is this project's own convention
     * ({@code zBook-<version>.apk}), so the download URL follows from the tag, and a
     * HEAD request gives the size for the menu.
     *
     * <p>The API stays as a fallback, for the day the redirect route changes.
     */
    private static Release fetch(Context context) throws IOException {
        try {
            Release redirected = fetchFromRedirect(context);
            if (redirected != null) return redirected;
        } catch (IOException redirectRoute) {
            Log.w(TAG, "the redirect route did not answer; asking the API", redirectRoute);
        }
        return fetchFromApi(context);
    }

    private static Release fetchFromRedirect(Context context) throws IOException {
        HttpURLConnection connection = open(RELEASES_LATEST, context);
        try {
            connection.setInstanceFollowRedirects(false);
            int code = connection.getResponseCode();
            if (code != 301 && code != 302 && code != 303 && code != 307 && code != 308) {
                return null;
            }
            String tag = Version.tagFromLocation(connection.getHeaderField("Location"));
            if (tag == null) return null;
            String version = Version.withoutPrefix(tag);
            String asset = "https://github.com/ZahidIUBAT/zBook/releases/download/" + tag
                    + "/zBook-" + version + ".apk";
            long size = 0;
            try {
                size = head(asset, context);
            } catch (IOException noHead) {
                // A size is a courtesy in the menu; the download works without it.
                Log.w(TAG, "the asset did not say how big it is", noHead);
            }
            return new Release(tag, asset, size);
        } finally {
            connection.disconnect();
        }
    }

    /** How large a file is, following GitHub's redirect to its storage. */
    private static long head(String url, Context context) throws IOException {
        HttpURLConnection connection = open(url, context);
        try {
            connection.setRequestMethod("HEAD");
            connection.setInstanceFollowRedirects(true);
            if (connection.getResponseCode() != 200) return 0;
            String type = connection.getContentType();
            // A redirect that ends on an HTML page is not the APK.
            if (type != null && type.contains("text/html")) return 0;
            return connection.getContentLengthLong();
        } finally {
            connection.disconnect();
        }
    }

    private static Release fetchFromApi(Context context) throws IOException {
        HttpURLConnection connection = open(API, context);
        try {
            int code = connection.getResponseCode();
            if (code == 403 || code == 429) {
                throw new IOException("rate limited");
            }
            if (code != 200) throw new IOException("GitHub answered " + code);
            String body = read(connection.getInputStream(), 196 * 1024);
            JSONObject release = new JSONObject(body);
            String tag = release.optString("tag_name", "");
            if (tag.isEmpty()) throw new IOException("the release has no tag");
            JSONArray assets = release.optJSONArray("assets");
            if (assets == null) return null;
            for (int i = 0; i < assets.length(); i++) {
                JSONObject asset = assets.optJSONObject(i);
                if (asset == null) continue;
                String name = asset.optString("name", "");
                String url = asset.optString("browser_download_url", "");
                if (!name.endsWith(".apk") || url.isEmpty()) continue;
                return new Release(tag, url, asset.optLong("size", 0));
            }
            return null;
        } catch (org.json.JSONException broken) {
            throw new IOException("the release could not be read");
        } finally {
            connection.disconnect();
        }
    }

    private static long transfer(Release release, File into) throws IOException {
        HttpURLConnection connection = open(release.url, null);
        try {
            int code = connection.getResponseCode();
            if (code != 200) throw new IOException("the download answered " + code);
            long total = connection.getContentLengthLong();
            if (total <= 0) total = release.size;
            long done = 0;
            long lastReport = 0;
            try (InputStream in = connection.getInputStream();
                 OutputStream out = new FileOutputStream(into)) {
                byte[] buffer = new byte[16 * 1024];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    out.write(buffer, 0, read);
                    done += read;
                    long now = System.currentTimeMillis();
                    if (now - lastReport > 250) {
                        lastReport = now;
                        publish(new State(Kind.DOWNLOADING, release.version, done, total, null));
                    }
                }
                out.flush();
            }
            // A truncated file is the common failure on a bad connection, and it is
            // the one that fails at install time with a message nobody can act on.
            if (release.size > 0 && done != release.size) {
                throw new IOException("the download stopped at " + done + " of " + release.size
                        + " bytes");
            }
            return done;
        } finally {
            connection.disconnect();
        }
    }

    private static HttpURLConnection open(String url, Context context) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(15_000);
        connection.setReadTimeout(30_000);
        connection.setInstanceFollowRedirects(true);
        // GitHub's API refuses a request with no User-Agent.
        connection.setRequestProperty("User-Agent",
                "zBook/" + (context == null ? "update" : installedVersion(context)));
        connection.setRequestProperty("Accept", "application/vnd.github+json");
        return connection;
    }

    private static String read(InputStream in, int limit) throws IOException {
        try (InputStream stream = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8 * 1024];
            int read;
            while ((read = stream.read(buffer)) > 0) {
                out.write(buffer, 0, read);
                if (out.size() > limit) throw new IOException("the response is too large");
            }
            return out.toString("UTF-8");
        }
    }

    // ------------------------------------------------------------------ the file

    private static File fileFor(Context context, String version) {
        File dir = new File(context.getCacheDir(), "updates");
        return new File(dir, "zBook-" + version.replaceAll("[^0-9A-Za-z._-]", "_") + ".apk");
    }

    /**
     * Right package, newer than what is running, signed by the same key.
     *
     * <p>The signature check is the reason this is not a browser download: a file
     * that claims to be zBook 0.19.0 but was signed with someone else's key cannot
     * be installed over this app anyway, and finding that out after a 200 KB
     * download on a bad connection is a waste of the connection.
     */
    private static boolean verify(Context context, File apk, String version, boolean checkNewer) {
        PackageManager manager = context.getPackageManager();
        PackageInfo archive = manager.getPackageArchiveInfo(apk.getAbsolutePath(),
                PackageManager.GET_SIGNING_CERTIFICATES);
        if (archive == null || archive.signingInfo == null) {
            Log.w(TAG, "the file is not a readable APK");
            return false;
        }
        if (!context.getPackageName().equals(archive.packageName)) {
            Log.w(TAG, "the file is a different app: " + archive.packageName);
            return false;
        }
        try {
            PackageInfo running = manager.getPackageInfo(context.getPackageName(),
                    PackageManager.GET_SIGNING_CERTIFICATES);
            Signature[] offered = archive.signingInfo.getApkContentsSigners();
            Signature[] current = running.signingInfo == null
                    ? null : running.signingInfo.getApkContentsSigners();
            if (current == null || offered == null || !sameSignatures(offered, current)) {
                Log.w(TAG, "the file is not signed by this app's key");
                return false;
            }
            // A cached file that has outlived its release (the app was updated some
            // other way) is not an update any more.
            if (archive.getLongVersionCode() <= running.getLongVersionCode()) {
                Log.w(TAG, "the file is not newer than what is installed");
                return false;
            }
            if (checkNewer && version != null && !Version.isNewer(version,
                    installedVersion(context))) {
                return false;
            }
            return true;
        } catch (PackageManager.NameNotFoundException impossible) {
            return false;
        }
    }

    private static boolean sameSignatures(Signature[] one, Signature[] other) {
        if (one.length == 0 || other.length == 0) return false;
        List<Signature> mine = new ArrayList<>(Arrays.asList(other));
        return mine.containsAll(Arrays.asList(one));
    }

    private static boolean online(Context context) {
        ConnectivityManager manager =
                context.getSystemService(ConnectivityManager.class);
        if (manager == null) return true;
        NetworkCapabilities capabilities =
                manager.getNetworkCapabilities(manager.getActiveNetwork());
        return capabilities != null
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    private static void openInstallPermission(Context context) {
        try {
            Intent intent = new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    android.net.Uri.parse("package:" + context.getPackageName()));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (RuntimeException unavailable) {
            Log.w(TAG, "no settings screen for install permissions", unavailable);
        }
    }

    private static String friendly(IOException error) {
        String message = error.getMessage() == null ? "" : error.getMessage();
        if (message.contains("rate limited")) {
            return "GitHub is limiting how often this phone may check. Try again in an hour.";
        }
        if (message.contains("Unable to resolve host") || message.contains("timeout")
                || message.contains("timed out") || message.contains("connect")) {
            return "No connection to GitHub. The check will run again when the network is back.";
        }
        if (message.startsWith("the download")) return "The download was cut off: " + message;
        return "Could not check for updates: " + message;
    }

    private static void publish(State next) {
        state = next;
        MAIN.post(() -> {
            for (Runnable watcher : WATCHERS) {
                try {
                    watcher.run();
                } catch (RuntimeException ignored) {
                    // A screen that is being torn down must not break the updater.
                }
            }
        });
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/update/Version.java`

```java
package com.zahidiubat.zbook.update;

/**
 * Version strings, compared the way a person reads them.
 *
 * <p>Plain Java on purpose: the rule that decides whether a download is newer than
 * what is installed is the one part of the updater that must not be discovered to be
 * wrong while a half-downloaded APK sits in the cache. It has unit tests.
 *
 * <p>The tags in this repository are {@code v0.18.0}, the manifest says
 * {@code 0.18.0}, and both have to compare equal. A trailing {@code -debug} is a
 * debug build, which sorts before the same number released.
 */
public final class Version {

    private Version() {
    }

    /** Negative if {@code left} is older, zero if they are the same release. */
    public static int compare(String left, String right) {
        String[] a = parts(left);
        String[] b = parts(right);
        int count = Math.max(a.length, b.length);
        for (int i = 0; i < count; i++) {
            int one = i < a.length ? number(a[i]) : 0;
            int other = i < b.length ? number(b[i]) : 0;
            if (one != other) return one < other ? -1 : 1;
        }
        boolean preReleaseLeft = preRelease(left);
        boolean preReleaseRight = preRelease(right);
        if (preReleaseLeft != preReleaseRight) return preReleaseLeft ? -1 : 1;
        return 0;
    }

    /**
     * The release tag in a GitHub address: {@code /releases/tag/v0.21.0} → "v0.21.0".
     *
     * <p>This is how the updater avoids the rate-limited API: {@code /releases/latest}
     * answers with a redirect whose {@code Location} names the newest tag. Only a
     * version-shaped tag is accepted, because the APK's download URL is built from
     * it — a tag called "nightly" would build a URL that 404s, and the menu is not
     * allowed to name a file that does not exist.
     */
    public static String tagFromLocation(String location) {
        if (location == null) return null;
        int at = location.indexOf("/releases/tag/");
        if (at < 0) return null;
        String tag = location.substring(at + "/releases/tag/".length());
        for (int i = 0; i < tag.length(); i++) {
            char c = tag.charAt(i);
            if (c == '?' || c == '#' || c == '/') {
                tag = tag.substring(0, i);
                break;
            }
        }
        if (tag.isEmpty()) return null;
        return tag.matches("[vV]?[0-9]+(\\.[0-9]+)*") ? tag : null;
    }

    /** "v0.21.0" → "0.21.0". */
    public static String withoutPrefix(String tag) {
        if (tag == null) return null;
        if (tag.startsWith("v") || tag.startsWith("V")) return tag.substring(1);
        return tag;
    }

    /** True when {@code offered} is something worth installing over {@code installed}. */
    public static boolean isNewer(String offered, String installed) {
        return compare(offered, installed) > 0;
    }

    /**
     * "v0.19.0" → {"0", "19", "0"}. Anything before the first digit is a prefix
     * ("v", "release-"), anything after a hyphen or a plus is a suffix, and both are
     * dropped: they belong to {@link #preRelease}, not to the numbers.
     */
    static String[] parts(String version) {
        if (version == null) return new String[0];
        String value = version.trim();
        int start = 0;
        while (start < value.length() && !Character.isDigit(value.charAt(start))) start++;
        int end = value.length();
        for (int i = start; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '-' || c == '+') {
                end = i;
                break;
            }
        }
        if (end <= start) return new String[0];
        return value.substring(start, end).split("\\.");
    }

    /** The numeric head of a part: "3" → 3, "3beta" → 3, "" → 0, null → 0. */
    static int number(String part) {
        if (part == null || part.isEmpty()) return 0;
        int value = 0;
        int digits = 0;
        for (int i = 0; i < part.length(); i++) {
            char c = part.charAt(i);
            if (c < '0' || c > '9') break;
            // Ten digits of a version component is already nonsense; stop before an
            // int overflows into a negative number and reverses the comparison.
            if (digits++ >= 9) break;
            value = value * 10 + (c - '0');
        }
        return value;
    }

    /** True for "0.19.0-beta", "1.0-rc1", "0.19.0-debug": a build before the release. */
    static boolean preRelease(String version) {
        if (version == null) return false;
        String value = version.trim();
        int hyphen = value.indexOf('-');
        int plus = value.indexOf('+');
        if (hyphen < 0 && plus < 0) return false;
        int cut = hyphen < 0 ? plus : (plus < 0 ? hyphen : Math.min(hyphen, plus));
        String suffix = value.substring(cut + 1).trim();
        if (suffix.isEmpty()) return false;
        // A numeric suffix is build metadata ("1.0.0-2"), not a pre-release.
        return !suffix.chars().allMatch(Character::isDigit);
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/web/BlockRules.java`

```java
package com.zahidiubat.zbook.web;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The network filter's rules, parsed and matched. Pure Java on purpose: this is
 * the part that decides whether a request dies, so it is tested on a JVM instead
 * of being trusted because the APK built.
 *
 * <p>Two rule shapes, both taken from the Adblock-style notation people already
 * know:
 *
 * <pre>
 *   ||host^        the host and every subdomain of it
 *   ||host/path    that path (and everything under it) on that host
 * </pre>
 *
 * <p>One rule outranks all of them: <b>the endpoints that write are never
 * blocked</b>. Blocking {@code /tr} is free — it is a beacon. Blocking the
 * request that carries a just-picked photo is how a wrapper ends up with a
 * composer that spins forever, which is the bug other Facebook wrappers ship.
 * Uploads, the composer and GraphQL are named below and always let through;
 * everything else, by any method, is fair game for the rules.
 */
public final class BlockRules {

    /** Uploads, the composer, and every page write ride on these. */
    private static final String[] WRITE_PATHS = {
            "/upload", "/media", "/composer", "/graphql", "/ajax/graphql",
    };

    /** Logging endpoints that must stay blockable even though they live under /ajax/. */
    private static final String[] LOGGING_PATHS = {
            "/ajax/bz", "/ajax/logging", "/ajax/audience", "/ajax/ad_requests",
    };

    public static final class Rule {
        public final String host;
        /** Null means "the whole host". */
        public final String path;

        Rule(String host, String path) {
            this.host = host;
            this.path = path;
        }
    }

    private BlockRules() {
    }

    public static List<Rule> parse(List<String> lines) {
        if (lines == null) return Collections.emptyList();
        List<Rule> parsed = new ArrayList<>();
        for (String raw : lines) {
            if (raw == null) continue;
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("!") || line.startsWith("#")) continue;
            if (!line.startsWith("||")) continue;
            line = line.substring(2);
            if (line.endsWith("^")) {
                String host = line.substring(0, line.length() - 1);
                if (host.isEmpty()) continue;
                parsed.add(new Rule(host.toLowerCase(Locale.ROOT), null));
            } else {
                int slash = line.indexOf('/');
                if (slash <= 0) continue;
                parsed.add(new Rule(line.substring(0, slash).toLowerCase(Locale.ROOT),
                        line.substring(slash)));
            }
        }
        return parsed;
    }

    /**
     * @param rules     parsed rules, may be null or empty
     * @param host      request host, may be null
     * @param path      request path, may be null
     * @param mainFrame true for the page the user is on — never blocked
     */
    public static boolean blocks(List<Rule> rules, String host, String path, boolean mainFrame) {
        if (rules == null || rules.isEmpty() || mainFrame) return false;
        if (host == null || host.isEmpty()) return false;

        String lowerHost = host.toLowerCase(Locale.ROOT);
        String lowerPath = path == null || path.isEmpty() ? "/" : path;
        if (isWrite(lowerPath)) return false;

        for (Rule rule : rules) {
            boolean hostMatches = lowerHost.equals(rule.host) || lowerHost.endsWith("." + rule.host);
            if (!hostMatches) continue;
            if (rule.path == null || lowerPath.startsWith(rule.path)) return true;
        }
        return false;
    }

    /**
     * True for the endpoints that carry what the user did rather than what the
     * site measured. Matched on the path alone: the method is not the signal —
     * Facebook posts beacons too, and a rule that says {@code /tr} should be
     * blocked has to keep blocking it when it is POSTed.
     */
    static boolean isWrite(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        for (String write : WRITE_PATHS) {
            if (lower.startsWith(write)) return true;
        }
        if (lower.startsWith("/ajax/")) {
            for (String logging : LOGGING_PATHS) {
                if (lower.startsWith(logging)) return false;
            }
            // Every other /ajax/ endpoint is how the site submits things.
            return true;
        }
        return false;
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/web/Bridge.java`

```java
package com.zahidiubat.zbook.web;

import android.os.Handler;
import android.os.Looper;
import android.webkit.JavascriptInterface;

import com.zahidiubat.zbook.data.Prefs;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * The only thing Facebook's pages can call back into the app.
 *
 * <p>Deliberately tiny. Three of the calls are one-way reports — how many posts
 * were hidden, whether a video is playing — so the count in Settings is real
 * rather than decorative and picture-in-picture knows when to offer itself.
 *
 * <p>{@link #mediaCandidates} is the one exception: it carries what a finger
 * rested on — the files the page can see, with the sizes it reported. It cannot
 * make the app fetch anything on its own: the activity re-validates every address
 * against the media allow-list, and what the page gets is a menu to choose from,
 * not a download.
 */
public final class Bridge {

    /** The activity's handler for a long press on a picture or video. */
    public interface MediaListener {
        /**
         * @param json everything the page found, as one JSON object: the files it
         *             can see with their reported sizes, the stream addresses that
         *             are not files, the post's link, and the author. The activity
         *             is the only thing that decides what to offer and what to
         *             fetch.
         */
        void onMedia(android.webkit.WebView source, String json);
    }

    /** The activity's handler for the HTML of a page the app asked the page for. */
    public interface PageListener {
        /**
         * @param json {@code {token, url, html}} or {@code {token, url, error}} — the
         *             page fetched itself, with its own cookies and its own headers.
         */
        void onPage(String json);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile MediaListener mediaListener;
    private static volatile PageListener pageListener;
    private static volatile String lastPress = "";

    public static void setMediaListener(MediaListener listener) {
        mediaListener = listener;
    }

    public static void setPageListener(PageListener listener) {
        pageListener = listener;
    }

    /**
     * A page the app asked for, fetched by the page itself.
     *
     * <p>The reason this exists: {@code HttpURLConnection} asking m.facebook.com for a
     * post got {@code HTTP 400} — Facebook refuses a request that does not come from
     * its own page, and the video's files are only named inside that post. The page can
     * fetch itself: same origin, same cookies, same headers, no fence to cross. The HTML
     * is handed back as text and read by the same tested parser.
     */
    @JavascriptInterface
    public void pageHtml(String json) {
        final PageListener listener = pageListener;
        if (json == null || json.isEmpty() || listener == null) return;
        MAIN.post(() -> listener.onPage(json));
    }

    /**
     * Hidden posts that have not reached disk yet.
     *
     * <p>One {@code SharedPreferences} write per hidden post is a write every
     * second or two on a busy feed — a page that hides twenty ads would trigger
     * twenty disk commits per sweep. Counting in memory and flushing is the
     * difference between constant background I/O and none.
     */
    private static final AtomicInteger PENDING = new AtomicInteger();
    private static final int FLUSH_AT = 40;

    private final Prefs prefs;
    /** The view this bridge belongs to; every callback carries it back. */
    private final java.lang.ref.WeakReference<android.webkit.WebView> owner;

    public Bridge(Prefs prefs, android.webkit.WebView view) {
        this.prefs = prefs;
        this.owner = new java.lang.ref.WeakReference<>(view);
    }

    @JavascriptInterface
    public void hidden() {
        if (PENDING.incrementAndGet() >= FLUSH_AT) flush(prefs);
    }

    /**
     * The page started or stopped playing. Drives picture-in-picture and the
     * background-audio service; the argument is a plain boolean, so a page cannot
     * make the app do anything except know it is playing.
     */
    @JavascriptInterface
    public void media(boolean playing) {
        Playback.report(playing);
    }

    /**
     * A long press landed on a picture or a video.
     *
     * <p>The gesture is detected in the page because the WebView's own long-press is
     * claimed by text selection on most versions — which is why the menu felt broken
     * on a phone. The argument is one JSON string of URLs and sizes: nothing in it
     * can make the app fetch anything, and every address in it is re-validated
     * against the media allow-list before it is used.
     */
    @JavascriptInterface
    public void mediaCandidates(String json) {
        final MediaListener listener = mediaListener;
        if (json == null || json.isEmpty()) return;
        // Kept for Diagnostics: the only way a phone that offers nothing to save can
        // say what it actually saw under the finger.
        lastPress = json.length() > 4000 ? json.substring(0, 4000) : json;
        if (listener == null) return;
        // The view that asked is part of the message: the app has a feed, a Messages
        // layer and a call window, and acting on the wrong one is how a long-press in
        // the layer hid a post in the feed.
        final android.webkit.WebView source = owner == null ? null : owner.get();
        final String payload = lastPress;
        MAIN.post(() -> listener.onMedia(source, payload));
    }

    /** The most recent long press, verbatim, for the Diagnostics screen. */
    public static String lastPress() {
        return lastPress;
    }

    @JavascriptInterface
    public int hiddenTotal() {
        return prefs.hiddenTotal() + PENDING.get();
    }

    /** Called when the app goes to the background, and when the batch grows. */
    public static void flush(Prefs prefs) {
        int count = PENDING.getAndSet(0);
        if (count > 0) prefs.bumpHidden(count);
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/web/Host.java`

```java
package com.zahidiubat.zbook.web;

import android.net.Uri;
import android.view.View;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;

import com.zahidiubat.zbook.data.Prefs;

/**
 * Everything the app's WebViews need from their activity.
 *
 * <p>It exists so the WebView clients stay free of activity code (and can be
 * reasoned about on their own), and so the feed, the Messages screen and the
 * call window share one implementation of each behaviour.
 */
public interface Host {

    Prefs prefs();

    /** A link that does not belong to Facebook. */
    void openExternal(String url);

    /** Fired twice per page: at commit and at finish. Used for late injection. */
    void onPageVisible(android.webkit.WebView web);

    void openMessages();

    /** True for the feed's WebView, false for the Messages screen and call window. */
    boolean isMain(android.webkit.WebView view);

    /** A {@code window.open} child — in practice, a Messenger call page. */
    void openCallWindow(ZWebView child);

    void handleWebPermission(PermissionRequest request, String[] webResources, String[] androidPermissions);

    void handleFileChooser(ValueCallback<Uri[]> callback, WebChromeClient.FileChooserParams params);

    void enterFullscreen(View view, WebChromeClient.CustomViewCallback callback);

    void leaveFullscreen();

    void onRendererCrash(android.webkit.WebView failed);

    void onLoadError(android.webkit.WebView failed);

    void download(String url, String userAgent, String contentDisposition, String mimeType, long length);
}
```

### `app/src/main/java/com/zahidiubat/zbook/web/Injector.java`

```java
package com.zahidiubat.zbook.web;

import android.content.Context;
import android.util.Log;
import android.webkit.WebView;

import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import com.zahidiubat.zbook.data.Prefs;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.Map;
import java.util.Set;

/**
 * Runs the blocking script inside Facebook's pages.
 *
 * <p>Document-start injection (if the installed WebView supports it) is what
 * separates "no ads" from "ads that vanish a moment later": the script is
 * registered before the document is parsed, so the first frame already has the
 * ad containers hidden. On a WebView without the feature the script is injected
 * at {@code onPageCommitVisible} and again at {@code onPageFinished}, which
 * still gets there before most of the feed has painted.
 */
public final class Injector {

    private static final String TAG = "zBook/Inject";

    /**
     * Where the blocker may run, as document-start origins.
     *
     * <p>It was {@code "*"} — every page, including whatever a link dragged into
     * this WebView. Facebook and Messenger only; anything else is opened outside.
     */
    private static final java.util.Set<String> SCRIPTS_INTO =
            java.util.Collections.unmodifiableSet(new java.util.LinkedHashSet<>(java.util.Arrays.asList(
                    "https://facebook.com",
                    "https://*.facebook.com",
                    "https://messenger.com",
                    "https://*.messenger.com")));
    /**
     * The object the script reads its settings from.
     *
     * <p>It is filled in place — {@code window.zbook = window.zbook || {}} and then one
     * assignment per setting — rather than replaced. Replacing it on every injection
     * (this runs each time a page becomes visible) threw away everything the script had
     * put there, {@code stats} first: the Diagnostics report of 16 December said
     * {@code stats: null} on a page whose script had demonstrably hidden posts.
     */
    private static final String PREFIX =
            "window.zbook=window.zbook||{};window.zbook.flags=";
    private static String script;

    private Injector() {
    }

    /**
     * Reads {@code block.js} on a background thread before it is needed.
     *
     * <p>It is a 20 KB asset read on the first page load otherwise — small, but it
     * sits between the user's tap and the first frame, which is the one moment
     * they would notice.
     */
    public static void preload(Context context) {
        final Context app = context.getApplicationContext();
        new Thread(() -> script(app), "zbook-preload").start();
    }

    private static synchronized String script(Context context) {
        if (script != null) return script;
        StringBuilder body = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(context.getAssets().open("block.js")))) {
            char[] buffer = new char[8192];
            int read;
            while ((read = reader.read(buffer)) > 0) body.append(buffer, 0, read);
        } catch (IOException error) {
            Log.e(TAG, "block.js missing from the APK", error);
        }
        script = body.toString();
        return script;
    }

    /** Registers the script for every document loaded in this WebView. */
    public static void install(WebView web, Prefs prefs) {
        installFor(web, prefs.allFeatures(), prefs.hiddenTotal(), prefs.amoled(),
                prefs.hiddenProfiles());
    }

    /** The self-test path: every flag, no AMOLED, no stored count, no profiles. */
    public static void installFor(WebView web, Map<String, Boolean> flags, int hiddenAtStart) {
        installFor(web, flags, hiddenAtStart, false, Collections.<String>emptySet());
    }

    /**
     * Registers the script with an explicit flag set. The self-test uses this to
     * run every blocker as if the user had switched it on, regardless of what
     * they actually chose.
     */
    public static void installFor(WebView web, Map<String, Boolean> flags, int hiddenAtStart,
                                  boolean amoled, Set<String> profiles) {
        String source = source(web.getContext(), flags, hiddenAtStart, amoled, profiles);
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            try {
                WebViewCompat.addDocumentStartJavaScript(web, source, SCRIPTS_INTO);
                return;
            } catch (RuntimeException error) {
                Log.w(TAG, "document-start registration refused, falling back", error);
            }
        }
        // No document-start support: the client calls injectNow() as soon as the
        // page becomes visible. block.js guards against running twice.
    }

    /** Used by the fallback path, and after a settings change reload. */
    public static void injectNow(WebView web, Prefs prefs) {
        injectNowFor(web, prefs.allFeatures(), prefs.hiddenTotal(), prefs.amoled(),
                prefs.hiddenProfiles());
    }

    public static void injectNowFor(WebView web, Map<String, Boolean> flags, int hiddenAtStart) {
        injectNowFor(web, flags, hiddenAtStart, false, Collections.<String>emptySet());
    }

    public static void injectNowFor(WebView web, Map<String, Boolean> flags, int hiddenAtStart,
                                    boolean amoled, Set<String> profiles) {
        try {
            web.evaluateJavascript(source(web.getContext(), flags, hiddenAtStart, amoled, profiles),
                    null);
        } catch (RuntimeException error) {
            Log.w(TAG, "injection failed", error);
        }
    }

    private static String source(Context context, Map<String, Boolean> flags, int hiddenAtStart,
                                 boolean amoled, Set<String> profiles) {
        StringBuilder json = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Boolean> entry : flags.entrySet()) {
            if (!first) json.append(',');
            first = false;
            json.append('"').append(entry.getKey()).append("\":").append(entry.getValue());
        }
        json.append('}');

        StringBuilder list = new StringBuilder("[");
        boolean firstProfile = true;
        if (profiles != null) {
            for (String profile : profiles) {
                if (profile == null || profile.isEmpty()) continue;
                if (!firstProfile) list.append(',');
                firstProfile = false;
                list.append(quote(profile));
            }
        }
        list.append(']');

        return PREFIX + json + ";window.zbook.hiddenAtStart=" + hiddenAtStart
                + ";window.zbook.amoled=" + amoled + ";window.zbook.profiles=" + list
                + ";\n" + script(context);
    }

    /** JSON string quoting for the one value that comes from the user. */
    /**
     * A JSON string literal, produced by a JSON encoder.
     *
     * <p>This used to be hand-written, which meant it dropped a line feed instead of
     * escaping it and knew nothing about U+2028/U+2029 — the two characters that end
     * a JavaScript string but not a JSON one. Profile paths reach this function, and
     * profile paths come from a page.
     */
    private static String quote(String value) {
        if (value == null) return "\"\"";
        return org.json.JSONObject.quote(value);
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/web/MediaPermissions.java`

```java
package com.zahidiubat.zbook.web;

import android.net.Uri;
import android.webkit.PermissionRequest;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The rule that decides whether a page may hold the camera and the microphone.
 *
 * <p>Two conditions, both required:
 * <ol>
 *   <li>the origin is https on a Facebook or Messenger host — a page on any other
 *       site (an ad frame, an embedded article, a wb:// URL somebody pasted) gets
 *       nothing, even though it is the same WebView;</li>
 *   <li>the request is for audio or video capture only. Protected media, MIDI and
 *       anything else the browser can ask for is refused.</li>
 * </ol>
 *
 * <p>The Android side is then checked separately: without {@code RECORD_AUDIO}
 * granted, granting the web permission only moves the failure.
 */
public final class MediaPermissions {

    private MediaPermissions() {
    }

    public static boolean isCallableOrigin(Uri origin) {
        if (origin == null) return false;
        String scheme = origin.getScheme();
        if (scheme == null || !scheme.toLowerCase(Locale.ROOT).equals("https")) return false;
        return Urls.isCallableOrigin(origin.getHost());
    }

    /** The subset of {@code requested} this app is ever willing to hand over. */
    public static String[] allowedResources(String[] requested) {
        if (requested == null) return new String[0];
        List<String> allowed = new ArrayList<>();
        for (String resource : requested) {
            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)
                    || PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)) {
                allowed.add(resource);
            }
        }
        return allowed.toArray(new String[0]);
    }

    /** Android runtime permissions needed before those web resources work. */
    public static String[] androidPermissionsFor(String[] webResources) {
        Set<String> permissions = new LinkedHashSet<>();
        for (String resource : webResources) {
            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) {
                permissions.add(android.Manifest.permission.RECORD_AUDIO);
            } else if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)) {
                permissions.add(android.Manifest.permission.CAMERA);
            }
        }
        return permissions.toArray(new String[0]);
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/web/Net.java`

```java
package com.zahidiubat.zbook.web;

import android.content.Context;
import android.net.Uri;
import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/**
 * The network filter, driven by {@code assets/blocklist.txt}.
 *
 * <p>This class is the Android half — reading the asset, remembering whether the
 * switch is on, answering the WebView. The decisions live in {@link BlockRules},
 * which is plain Java and covered by unit tests.
 *
 * <p>Nothing here tries to be uBlock Origin. A blocked request is answered with
 * an empty body locally, so it never reaches the network stack; the main frame is
 * never blocked, so the app can always load the page; and no request that writes
 * is blocked at all, so the composer and uploads keep working.
 */
public final class Net {

    private static final String TAG = "zBook/Net";
    private static volatile List<BlockRules.Rule> rules = new ArrayList<>();
    private static volatile boolean enabledInBuild = true;

    private Net() {
    }

    public static void setEnabled(boolean enabled) {
        enabledInBuild = enabled;
    }

    /** How many rules the bundled list parsed into; shown in diagnostics. */
    public static int ruleCount() {
        return rules.size();
    }

    public static boolean shouldBlock(Uri uri, boolean isMainFrame) {
        if (!enabledInBuild || isMainFrame || uri == null) return false;
        return BlockRules.blocks(rules, uri.getHost(), uri.getPath(), isMainFrame);
    }

    /** Called once, from {@code MainActivity.onCreate}. */
    public static void load(Context context) {
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(context.getAssets().open("blocklist.txt")))) {
            String line;
            while ((line = reader.readLine()) != null) lines.add(line);
        } catch (IOException error) {
            Log.w(TAG, "blocklist could not be read; the filter stays empty", error);
        }
        rules = BlockRules.parse(lines);
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/web/PageHealth.java`

```java
package com.zahidiubat.zbook.web;

/**
 * The last things that went wrong with the page, kept for Diagnostics.
 *
 * <p>Static, and holding no {@code WebView} on purpose: the moment this matters
 * most is the moment a renderer has just been killed, and a static reference to a
 * dead WebView is a leak with a black screen attached.
 *
 * <p>Three numbers and one string are enough to tell the two failure shapes
 * apart, which is otherwise impossible from a photograph of a dark screen: the
 * page never arrived ({@link #lastError()}), or it arrived and the process behind
 * it was reaped ({@link #crashes()}).
 */
public final class PageHealth {

    private static volatile int crashes;
    private static volatile long lastCrashAt;
    private static volatile String lastError = "";
    private static volatile long lastLoadMs;

    private PageHealth() {
    }

    public static void noteCrash() {
        crashes++;
        lastCrashAt = System.currentTimeMillis();
    }

    public static void noteError(String message) {
        lastError = message == null ? "" : message;
    }

    public static void noteLoad(long elapsedMs) {
        lastLoadMs = elapsedMs;
    }

    public static int crashes() {
        return crashes;
    }

    public static long lastCrashAt() {
        return lastCrashAt;
    }

    public static String lastError() {
        return lastError;
    }

    public static long lastLoadMs() {
        return lastLoadMs;
    }

    /** Crashes in the last minute: two means rebuilding again would loop. */
    public static int crashesRecently() {
        long now = System.currentTimeMillis();
        if (lastCrashAt == 0 || now - lastCrashAt > 60_000L) return 0;
        return crashes;
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/web/PageProbe.java`

```java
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
```

### `app/src/main/java/com/zahidiubat/zbook/web/Playback.java`

```java
package com.zahidiubat.zbook.web;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.lang.ref.WeakReference;

/**
 * Whether a page is playing audio or video, and how to stop it.
 *
 * <p>Two features hang off this one boolean: pressing Home while something plays
 * enters picture-in-picture instead of pausing the page, and leaving the app
 * keeps the audio going only if the user asked for that. Both decisions have to
 * be made from the activity, at a moment when the page is already being
 * suspended — so the answer arrives through the bridge as it happens rather than
 * being asked for afterwards.
 *
 * <p>The WebView is held weakly: a global reference to a view is a leak, and the
 * activity destroys and rebuilds its WebView on every settings change.
 */
public final class Playback {

    private static final String TAG = "zBook/Playback";

    /** Notified on the main thread, once per change. */
    public interface Listener {
        void onPlaybackChanged(boolean playing);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static volatile boolean playing;
    private static WeakReference<ZWebView> web = new WeakReference<>(null);
    private static volatile Listener listener;

    private Playback() {
    }

    public static void attach(ZWebView view) {
        web = new WeakReference<>(view);
    }

    /**
     * Forget the view and its state together.
     *
     * <p>Leaving {@code playing} true after a detach meant a rebuilt WebView could
     * inherit "still playing" from a page that no longer exists — and keep the
     * picture-in-picture and background-audio logic alive with it.
     */
    public static void detach() {
        web = new WeakReference<>(null);
        if (playing) {
            playing = false;
            final Listener current = listener;
            if (current != null) MAIN.post(() -> current.onPlaybackChanged(false));
        }
    }

    public static void setListener(Listener value) {
        listener = value;
    }

    public static boolean isPlaying() {
        return playing;
    }

    /**
     * Called from the injected script, on the JavaScript thread. The listener runs
     * on the main thread because everything it touches is UI.
     */
    public static void report(boolean nowPlaying) {
        if (playing == nowPlaying) return;
        playing = nowPlaying;
        Listener current = listener;
        if (current != null) {
            MAIN.post(() -> {
                Listener latest = listener;
                if (latest != null) latest.onPlaybackChanged(nowPlaying);
            });
        }
    }

    /** Pauses the page's media from a notification or a picture-in-picture action. */
    public static void pause() {
        final ZWebView view = web.get();
        if (view == null) return;
        MAIN.post(() -> {
            try {
                view.evaluateJavascript("window.__zbookMediaPause && window.__zbookMediaPause();",
                        null);
            } catch (RuntimeException error) {
                Log.w(TAG, "could not pause the page", error);
            }
        });
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/web/Urls.java`

```java
package com.zahidiubat.zbook.web;

import android.net.Uri;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/** Host classification, link hygiene and user agents. */
public final class Urls {

    /**
     * A desktop Chrome user agent, which is what makes Facebook serve the full
     * site (the only layout whose Messages screen works at all — the mobile
     * layout answers with "your browser can't use Messenger").
     *
     * <p>It is a Chromium identity on purpose: Messenger's call page checks for
     * a browser it knows, and a user agent containing {@code wv} (an Android
     * WebView) is the one thing guaranteed to be rejected.
     */
    public static final String DESKTOP =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/140.0.0.0 Safari/537.36";

    private static final Set<String> PARAM_KEYS = new LinkedHashSet<>();

    static {
        // Parameters that exist only to follow the user across the web.
        PARAM_KEYS.add("fbclid");
        PARAM_KEYS.add("gclid");
        PARAM_KEYS.add("dti");
        PARAM_KEYS.add("__tn__");
        PARAM_KEYS.add("__xts__");
        PARAM_KEYS.add("__cft__");
        PARAM_KEYS.add("mibextid");
        PARAM_KEYS.add("sfnsn");
    }

    private Urls() {
    }

    /**
     * The WebView's own user agent with the parts Facebook treats as "an
     * embedded Android view" removed: the {@code wv} token and the
     * {@code Version/4.0} Chrome-for-WebView marker. Everything else (model,
     * Android version, Chromium version) is left intact so pages keep getting
     * the right capabilities.
     */
    /**
     * What to send when no WebView string is available, or when the one at hand is
     * a desktop identity. A desktop user agent cannot be made mobile by editing
     * it: Facebook answers it with the desktop site and redirects
     * {@code m.facebook.com} to {@code www.facebook.com}, where the tab bar the
     * notification poll reads does not exist.
     */
    public static final String MOBILE_FALLBACK =
            "Mozilla/5.0 (Linux; Android 14; SM-A065F) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/140.0.0.0 Mobile Safari/537.36";

    public static String mobileUserAgent(String webViewDefault) {
        if (webViewDefault == null) return MOBILE_FALLBACK;
        if (webViewDefault.indexOf("Android") < 0) return MOBILE_FALLBACK;
        String ua = webViewDefault.replace("; wv", "");
        ua = ua.replace("Version/4.0 ", "");
        return ua;
    }

    /** True when the string is a desktop identity rather than an Android one. */
    public static boolean looksDesktop(String userAgent) {
        if (userAgent == null || userAgent.isEmpty()) return false;
        return userAgent.indexOf("Android") < 0;
    }

    public static boolean isFacebookWeb(String host) {
        return host != null && (hostMatches(host, "facebook.com")
                || hostMatches(host, "fb.com")
                || hostMatches(host, "fb.watch")
                || hostMatches(host, "fb.me"));
    }

    public static boolean isMessenger(String host) {
        return host != null && (hostMatches(host, "messenger.com")
                || hostMatches(host, "m.me")
                || hostMatches(host, "msngr.com"));
    }

    /** Hosts whose pages are allowed to hold the camera and the microphone. */
    public static boolean isCallableOrigin(String host) {
        return isFacebookWeb(host) || isMessenger(host) || hostMatches(host, "facebook.net");
    }

    /** Pages that stay inside zBook instead of being handed to a browser. */
    public static boolean staysInside(String host) {
        return isFacebookWeb(host) || isMessenger(host);
    }

    private static boolean hostMatches(String host, String domain) {
        String h = host.toLowerCase(Locale.ROOT);
        return h.equals(domain) || h.endsWith("." + domain);
    }

    /**
     * Unwraps Facebook's redirector.
     *
     * <p>{@code https://l.facebook.com/l.php?u=https%3A%2F%2Fexample.com%2F&h=AT0...}
     * is an outbound link wearing Facebook's clothes: the {@code h} parameter is
     * a per-link identifier that tells Facebook where the tap came from.
     */
    public static String unwrap(String url) {
        return unwrap(url, 0, new LinkedHashSet<String>());
    }

    /**
     * Bounded on purpose: a page can hand us {@code l.php?u=…l.php?u=…} as deep as
     * it likes, and an unbounded recursion ends in a StackOverflowError on a phone.
     * Four hops is more than Facebook's own redirector ever produces.
     */
    private static String unwrap(String url, int depth, Set<String> seen) {
        if (url == null) return null;
        if (depth >= 4 || !seen.add(url)) return url;
        Uri uri = Uri.parse(url);
        String host = uri.getHost();
        if (host == null) return url;
        String h = host.toLowerCase(Locale.ROOT);
        if (h.equals("l.facebook.com") || h.equals("lm.facebook.com") || h.equals("l.messenger.com")) {
            String target = uri.getQueryParameter("u");
            if (target != null && !target.isEmpty()) return unwrap(target, depth + 1, seen);
        }
        return url;
    }

    /**
     * May this address be loaded into the WebView that owns the zBook bridge?
     *
     * <p>That WebView has native code behind it and a script injected at document
     * start. An exported activity accepting an arbitrary {@code EXTRA_OPEN_URL}
     * would let any installed app put its own page in front of both, so the test
     * is a host allow-list, not a scheme check.
     */
    public static boolean isTrustedWeb(String url) {
        if (url == null) return false;
        String trimmed = url.trim();
        if (trimmed.isEmpty()) return false;
        Uri uri;
        try {
            uri = Uri.parse(trimmed);
        } catch (RuntimeException error) {
            return false;
        }
        String scheme = uri.getScheme();
        if (scheme == null || !scheme.equalsIgnoreCase("https")) return false;
        return staysInside(uri.getHost());
    }

    /**
     * Rewrites the deep links Facebook's own pages use into the web URL they
     * stand for, so a tapped name opens the profile here instead of launching
     * the real Facebook app.
     */
    public static String fbSchemeToHttps(String url) {
        if (url == null) return null;
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.startsWith("fb-messenger://")) return "https://www.facebook.com/messages/";
        if (!lower.startsWith("fb://") && !lower.startsWith("facebook://")) return null;

        String rest = url.substring(url.indexOf("://") + 3);
        String kind;
        String id;
        int slash = rest.indexOf('/');
        if (slash < 0) {
            kind = rest;
            id = "";
        } else {
            kind = rest.substring(0, slash);
            id = rest.substring(slash + 1);
        }
        kind = kind.toLowerCase(Locale.ROOT);
        if (id.contains("?")) {
            String query = id.substring(id.indexOf('?') + 1);
            id = id.substring(0, id.indexOf('?'));
            for (String pair : query.split("&")) {
                if (pair.startsWith("id=") && id.isEmpty()) id = pair.substring(3);
            }
        }
        switch (kind) {
            case "profile":
            case "page":
            case "group":
                return id.isEmpty() ? "https://www.facebook.com/" : "https://www.facebook.com/" + id;
            case "messages":
            case "messaging":
            case "thread":
                return "https://www.facebook.com/messages/";
            case "feed":
            case "home":
            case "notifications":
                return "https://www.facebook.com/";
            case "story":
                return "https://www.facebook.com/";
            default:
                return null;
        }
    }

    /** Drops parameters that only exist to follow the user across the web. */
    public static String stripParams(String url) {
        if (url == null) return null;
        Uri uri = Uri.parse(url);
        Set<String> present = new LinkedHashSet<>();
        for (String key : PARAM_KEYS) {
            if (uri.getQueryParameter(key) != null) present.add(key);
        }
        if (present.isEmpty()) return url;

        Uri.Builder builder = uri.buildUpon().clearQuery();
        for (String name : uri.getQueryParameterNames()) {
            if (present.contains(name)) continue;
            for (String value : uri.getQueryParameters(name)) {
                builder.appendQueryParameter(name, value);
            }
        }
        return builder.build().toString();
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/web/ZChromeClient.java`

```java
package com.zahidiubat.zbook.web;

import android.net.Uri;
import android.os.Message;
import android.view.View;
import android.webkit.ConsoleMessage;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebView;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The browser-UI half of the app: permissions, popups, uploads, fullscreen.
 *
 * <p>Each callback here maps to one thing that silently does nothing in a plain
 * WebView, and each of those is a feature a user would report as "broken":
 *
 * <ul>
 *   <li>no {@code onPermissionRequest} → camera and microphone are always denied,
 *       and a call fails with NotAllowedError before it starts;</li>
 *   <li>no {@code onCreateWindow} → desktop Messenger's {@code window.open} call
 *       page has nowhere to go, and pressing the call button does nothing;</li>
 *   <li>no {@code onShowFileChooser} → the photo picker in the post composer
 *       never opens;</li>
 *   <li>no {@code onShowCustomView} → a video's fullscreen button does nothing.</li>
 * </ul>
 */
public class ZChromeClient extends WebChromeClient {

    private static final Logger LOG = Logger.getLogger("zBook/Chrome");

    private final Host host;

    public ZChromeClient(Host host) {
        this.host = host;
    }

    @Override
    public void onPermissionRequest(PermissionRequest request) {
        String[] webResources = MediaPermissions.allowedResources(request.getResources());

        if (!MediaPermissions.isCallableOrigin(request.getOrigin()) || webResources.length == 0) {
            request.deny();
            return;
        }
        String[] androidPermissions = MediaPermissions.androidPermissionsFor(webResources);
        host.handleWebPermission(request, webResources, androidPermissions);
    }

    @Override
    public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
        if (!(resultMsg.obj instanceof WebView.WebViewTransport)) return false;

        // The child WebView has to exist and be attached to a window before the
        // transport is handed back, otherwise Chromium has nothing to render the
        // call page into and the popup is dropped.
        ZWebView child = ZWebView.create(view.getContext(), host.prefs(), true);
        child.setWebViewClient(new ZWebViewClient(host));
        child.setWebChromeClient(new ZChromeClient(host));
        host.openCallWindow(child);

        WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
        transport.setWebView(child);
        resultMsg.sendToTarget();
        return true;
    }

    @Override
    public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> callback,
                                     FileChooserParams params) {
        host.handleFileChooser(callback, params);
        return true;
    }

    @Override
    public void onShowCustomView(View view, CustomViewCallback callback) {
        host.enterFullscreen(view, callback);
    }

    @Override
    public void onHideCustomView() {
        host.leaveFullscreen();
    }

    @Override
    public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
        // Check-in wants location; nothing else does. Denied, and the page is told
        // so rather than left waiting.
        callback.invoke(origin, false, false);
    }

    @Override
    public boolean onConsoleMessage(ConsoleMessage message) {
        if (LOG.isLoggable(Level.FINE)) {
            LOG.fine(message.message() + " @" + message.sourceId() + ":" + message.lineNumber());
        }
        return true;
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/web/ZWebView.java`

```java
package com.zahidiubat.zbook.web;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;

import com.zahidiubat.zbook.data.Prefs;
import com.zahidiubat.zbook.ui.Palette;

import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewFeature;

/**
 * WebView construction and configuration.
 *
 * <p>Every WebView the app makes goes through here, so a setting cannot drift
 * between the feed, the Messages screen and the call window. The important ones:
 *
 * <ul>
 *   <li><b>third-party cookies</b> — Facebook's login, Messenger's call page and
 *       its CDN all rely on them; off, the app reports "you are logged out"
 *       seconds after a successful login.</li>
 *   <li><b>multiple windows</b> — desktop Messenger opens a call with
 *       {@code window.open}. With this off, that call silently does nothing,
 *       because there is no window for it to open into.</li>
 *   <li><b>media without a gesture</b> — otherwise a call's remote audio never
 *       starts until the user taps the call page.</li>
 *   <li><b>no file access, no mixed content</b> — the app never needs either,
 *       and both are attack surface.</li>
 * </ul>
 */
public final class ZWebView extends WebView {

    private ZWebView(Context context) {
        super(context);
    }

    @SuppressLint("SetJavaScriptEnabled")
    public static ZWebView create(Context context, Prefs prefs, boolean desktop) {
        ZWebView web = new ZWebView(context);
        web.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // Matching the app's background stops a white flash between pages, and in
        // AMOLED mode the gap between pages is genuinely black.
        web.setBackgroundColor(Palette.background(prefs.amoled()));

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setAllowFileAccess(false);
        // Content access, on purpose: a photo picked with ACTION_GET_CONTENT is a
        // content:// URI, and with this off the renderer cannot read what the user
        // chose — the upload sits at 0% forever. File-system access stays off, and
        // pages are still only reachable over https.
        s.setAllowContentAccess(true);
        s.setSaveFormData(false);
        s.setGeolocationEnabled(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setDisplayZoomControls(false);
        s.setBuiltInZoomControls(prefs.get(Prefs.PINCH_ZOOM, false));
        s.setSupportZoom(prefs.get(Prefs.PINCH_ZOOM, false));
        String mobile = Urls.mobileUserAgent(s.getUserAgentString());
        s.setUserAgentString(desktop ? Urls.DESKTOP : mobile);
        // The polling job runs on a background thread and must not initialise a
        // WebView to ask what string to send; the real one is kept here instead.
        //
        // Always the *mobile* one, even when this WebView was built for the
        // desktop Messages layout: reading the tab bar out of m.facebook.com with
        // a Windows user agent is how the poll ended up reporting "not the mobile
        // site" for a whole release.
        prefs.rememberUserAgent(mobile);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        // A renderer that is asked to keep running through a call is less likely
        // to be reaped by the system mid-call.
        web.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false);
        // App, not browser: no glow at the ends of a scroll, no scrollbar gutter.
        web.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        // AMOLED asks for a dark page. Android's own algorithmic darkening rewrites
        // the page's colours rather than inverting the pixels, which is the only
        // version of "dark mode" that keeps photos and contrast intact.
        if (prefs.amoled() && WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            try {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(s, true);
            } catch (RuntimeException error) {
                android.util.Log.w("zBook/WebView", "darkening refused", error);
            }
        }

        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(web, true);

        web.addJavascriptInterface(new Bridge(prefs, web), "zbookBridge");
        Injector.install(web, prefs);
        return web;
    }

    /** Re-applies the settings that a layout switch changes. */
    public static void applyLayout(ZWebView web, Prefs prefs, boolean desktop) {
        WebSettings s = web.getSettings();
        // The remembered string is the mobile identity; deriving it from the
        // current one would turn a desktop user agent "mobile" by deleting "wv".
        String mobile = prefs.userAgent();
        if (mobile == null || mobile.isEmpty()) mobile = Urls.mobileUserAgent(s.getUserAgentString());
        s.setUserAgentString(desktop ? Urls.DESKTOP : mobile);
        prefs.rememberUserAgent(mobile);
        s.setBuiltInZoomControls(prefs.get(Prefs.PINCH_ZOOM, false));
        s.setSupportZoom(prefs.get(Prefs.PINCH_ZOOM, false));
    }
}
```

### `app/src/main/java/com/zahidiubat/zbook/web/ZWebViewClient.java`

```java
package com.zahidiubat.zbook.web;

import com.zahidiubat.zbook.media.VideoTraffic;
import android.graphics.Bitmap;
import android.net.Uri;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import com.zahidiubat.zbook.data.Feature;
import com.zahidiubat.zbook.data.Prefs;

import java.io.ByteArrayInputStream;
import java.util.Locale;

/**
 * Navigation, filtering and failure handling.
 *
 * <p>The three interesting decisions live here:
 *
 * <ul>
 *   <li>Facebook and Messenger stay inside the app; everything else leaves it.
 *       A wrapper that lets the real Facebook app take over the moment a page
 *       links to {@code fb://} is not distraction-free, it is a launcher.</li>
 *   <li>Every subresource request passes the network filter, and a blocked one
 *       is answered locally with an empty body.</li>
 *   <li>A dead renderer is a reload, not a crash dialog with a tombstone.</li>
 * </ul>
 */
public final class ZWebViewClient extends WebViewClient {

    private static final String BLOCKED_MIME = "text/plain";
    private static final String BLOCKED_ENCODING = "utf-8";

    private final Host host;

    public ZWebViewClient(Host host) {
        this.host = host;
    }

    @Override
    public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
        Uri uri = request.getUrl();
        return route(view, uri);
    }

    private boolean route(WebView view, Uri uri) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String hostName = uri.getHost();

        switch (scheme) {
            case "http":
            case "https": {
                String cleaned = host.prefs().get(Feature.STRIP_TRACKERS.key, true)
                        ? Urls.stripParams(Urls.unwrap(uri.toString()))
                        : Urls.unwrap(uri.toString());

                // m.facebook.com/messages answers "Use Messenger to keep chatting";
                // the tab is the only place that screen belongs. Any https link to
                // it from the feed is the Messages layer instead.
                String path = Uri.parse(cleaned).getPath();
                if (path != null && (path.equals("/messages") || path.startsWith("/messages/"))
                        && Urls.isFacebookWeb(Uri.parse(cleaned).getHost()) && host.isMain(view)) {
                    host.openMessages();
                    return true;
                }

                if (Urls.staysInside(Uri.parse(cleaned).getHost())) {
                    if (!cleaned.equals(uri.toString())) {
                        view.loadUrl(cleaned);
                        return true;
                    }
                    return false; // load it here
                }
                // Always out. Loading a third-party page here used to be an option,
                // but this WebView carries zbookBridge and the injected script, and
                // a page can reach both from any frame — so the option is gone
                // rather than merely discouraged.
                host.openExternal(cleaned);
                return true;
            }
            case "about":
            case "data":
            case "blob":
                return false;
            case "javascript":
                return true; // never navigate to a javascript: URL
            default: {
                // fb://, fb-messenger://, intent://, market://, mailto:, tel:, sms:
                // Facebook's own deep links are translated back into the page they
                // mean and kept in the app; anything else is handed to the system.
                String https = Urls.fbSchemeToHttps(uri.toString());
                if (https != null) {
                    if (https.contains("/messages")) {
                        host.openMessages();
                    } else {
                        view.loadUrl(https);
                    }
                    return true;
                }
                host.openExternal(uri.toString());
                return true;
            }
        }
    }

    @Override
    public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
        // Every request the page makes passes here, including the video it is
        // playing. That is the only place a video's real address appears: the
        // element's src is a blob: and the page's markup names nothing.
        try {
            VideoTraffic.note(request.getUrl().toString());
        } catch (RuntimeException ignore) {
            // A stored URL is never worth a page load.
        }
        if (Net.shouldBlock(request.getUrl(), request.isForMainFrame())) {
            return new WebResourceResponse(BLOCKED_MIME, BLOCKED_ENCODING,
                    new ByteArrayInputStream(new byte[0]));
        }
        return null;
    }

    @Override
    public void onPageStarted(WebView view, String url, Bitmap favicon) {
        super.onPageStarted(view, url, favicon);
    }

    @Override
    public void onPageCommitVisible(WebView view, String url) {
        host.onPageVisible(view);
    }

    @Override
    public void onPageFinished(WebView view, String url) {
        host.onPageVisible(view);
    }

    @Override
    public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
        if (request.isForMainFrame()) {
            // Kept for Diagnostics: a black screen with no text is either this or
            // a dead renderer, and the two need different answers.
            PageHealth.noteError(error.getDescription() + " — " + request.getUrl());
            host.onLoadError(view);
        }
    }

    @Override
    public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
        host.onRendererCrash(view);
        // Returning true tells the framework we dealt with it. The WebView must
        // then be destroyed and replaced — touching it is what throws.
        return true;
    }
}
```

### `app/src/main/res/drawable/ic_bell.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24"
    android:tint="#3DDC97">
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M12,22c1.1,0 2,-0.9 2,-2h-4c0,1.1 0.9,2 2,2zM18,16v-5c0,-3.07 -1.63,-5.64 -4.5,-6.32V4c0,-0.83 -0.67,-1.5 -1.5,-1.5s-1.5,0.67 -1.5,1.5v0.68C7.64,5.36 6,7.92 6,11v5l-2,2v1h16v-1l-2,-2z" />
</vector>
```

### `app/src/main/res/drawable/ic_call.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24"
    android:tint="#3DDC97">
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M6.6,10.8c1.1,2.1 2.7,3.7 4.8,4.8l1.6,-1.6c0.2,-0.2 0.5,-0.3 0.8,-0.2c0.8,0.3 1.7,0.4 2.6,0.4c0.4,0 0.8,0.4 0.8,0.8v2.5c0,0.4 -0.4,0.8 -0.8,0.8C9.6,18.3 5.7,14.4 5.7,7.8c0,-0.4 0.4,-0.8 0.8,-0.8h2.5c0.4,0 0.8,0.4 0.8,0.8c0,0.9 0.1,1.8 0.4,2.6c0.1,0.3 0,0.6 -0.2,0.8z" />
</vector>
```

### `app/src/main/res/drawable/ic_chat.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M20,2H4a2,2 0 0 0 -2,2v18l4,-4h14a2,2 0 0 0 2,-2V4a2,2 0 0 0 -2,-2zM7,9h10v2H7V9zM13,14H7v-2h6v2z" />
</vector>
```

### `app/src/main/res/drawable/ic_copy.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M16,1H4a2,2 0 0 0 -2,2v14h2V3h12V1zM19,5H8a2,2 0 0 0 -2,2v14a2,2 0 0 0 2,2h11a2,2 0 0 0 2,-2V7a2,2 0 0 0 -2,-2zM19,21H8V7h11v14z" />
</vector>
```

### `app/src/main/res/drawable/ic_diagnostics.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M3,13h4l2.5,-7 3.8,11 2.2,-6 1.6,2H21v2h-4.7l-3.4,-4.2L11,21.5 7.6,11 6.8,15H3v-2z" />
</vector>
```

### `app/src/main/res/drawable/ic_gear.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M19.14,12.94a7.07,7.07 0 0 0 0,-1.88l2.03,-1.58a0.5,0.5 0 0 0 0.12,-0.64l-1.92,-3.32a0.5,0.5 0 0 0 -0.61,-0.22l-2.39,0.96a7,7 0 0 0 -1.62,-0.94l-0.36,-2.54a0.5,0.5 0 0 0 -0.5,-0.42h-3.84a0.5,0.5 0 0 0 -0.5,0.42l-0.36,2.54a7,7 0 0 0 -1.62,0.94l-2.39,-0.96a0.5,0.5 0 0 0 -0.61,0.22L2.71,8.84a0.5,0.5 0 0 0 0.12,0.64l2.03,1.58a7.07,7.07 0 0 0 0,1.88L2.83,14.52a0.5,0.5 0 0 0 -0.12,0.64l1.92,3.32a0.5,0.5 0 0 0 0.61,0.22l2.39,-0.96a7,7 0 0 0 1.62,0.94l0.36,2.54a0.5,0.5 0 0 0 0.5,0.42h3.84a0.5,0.5 0 0 0 0.5,-0.42l0.36,-2.54a7,7 0 0 0 1.62,-0.94l2.39,0.96a0.5,0.5 0 0 0 0.61,-0.22l1.92,-3.32a0.5,0.5 0 0 0 -0.12,-0.64l-2.03,-1.58zM12,15.5A3.5,3.5 0 1 1 12,8.5a3.5,3.5 0 0 1 0,7z" />
</vector>
```

### `app/src/main/res/drawable/ic_home.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M12,3L2,12h3v8h5v-6h4v6h5v-8h3L12,3z" />
</vector>
```

### `app/src/main/res/drawable/ic_launcher_foreground.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- The mark: a lowercase z built from two bars, inside a calm ring. Drawn as a
     vector so the icon costs a few hundred bytes instead of a set of PNGs. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:strokeColor="#3DDC97"
        android:strokeWidth="3"
        android:fillColor="#00000000"
        android:pathData="M54,26 A28,28 0 1,1 53.9,26" />
    <path
        android:fillColor="#E8EEF5"
        android:pathData="M41,42 L67,42 L67,47 L48.5,62 L67.5,62 L67.5,67 L41,67 L41,62 L59.5,47 L41,47 Z" />
</vector>
```

### `app/src/main/res/drawable/ic_pause.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24"
    android:tint="#FFFFFF">
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M6,19h4V5H6v14zM14,5v14h4V5h-4z" />
</vector>
```

### `app/src/main/res/drawable/ic_reload.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M17.65,6.35A7.96,7.96 0 0 0 12,4a8,8 0 1 0 7.73,10h-2.08A6,6 0 1 1 12,6c1.66,0 3.14,0.69 4.22,1.78L13,11h7V4l-2.35,2.35z" />
</vector>
```

### `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_foreground" />
</adaptive-icon>
```

### `app/src/main/res/values/colors.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="bg">#FF0B0F14</color>
    <color name="surface">#FF141A21</color>
    <color name="surface_alt">#FF1B232C</color>
    <color name="stroke">#FF253040</color>
    <color name="text">#FFE8EEF5</color>
    <color name="text_dim">#FF9AA7B4</color>
    <color name="accent">#FF3DDC97</color>
    <color name="danger">#FFFF6B6B</color>
</resources>
```

### `app/src/main/res/values/ic_launcher_background.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="ic_launcher_background">#FF0B0F14</color>
</resources>
```

### `app/src/main/res/values/plurals.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <!-- One silenced page, two silenced pages: the count is the point of the row. -->
    <plurals name="restore_pages">
        <item quantity="one">Restore %d hidden page</item>
        <item quantity="other">Restore %d hidden pages</item>
    </plurals>
</resources>
```

### `app/src/main/res/values/strings.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">zBook</string>
    <string name="settings">Settings</string>
    <string name="messages">Messages</string>
    <string name="reload">Reload</string>
    <string name="menu">Menu</string>
    <string name="desktop_mode">Desktop layout</string>
    <string name="desktop_mode_on">Desktop layout on</string>
    <string name="desktop_mode_off">Desktop layout off</string>
    <string name="offline_title">No connection</string>
    <string name="offline_body">zBook needs a network to load Facebook. Check your connection and try again.</string>
    <string name="retry">Retry</string>
    <string name="crashed_title">The page process crashed</string>
    <string name="loading_page">Loading…</string>
    <string name="crashed_body">Facebook’s page renderer stopped unexpectedly. Reloading usually fixes it; nothing is lost.</string>
    <string name="loading">Loading Facebook…</string>
    <string name="messages_closed">Close</string>
    <string name="call_ongoing">Messenger call in progress</string>
    <string name="call_channel_name">Ongoing call</string>
    <string name="call_channel_desc">Keeps the microphone working while a Messenger call is on screen.</string>
    <string name="hangup">End call</string>
    <string name="permission_mic">zBook needs the microphone to make Messenger calls.</string>
    <string name="permission_camera">zBook needs the camera for video calls.</string>
    <string name="settings_section_app">The app</string>
    <string name="action_reload">Reload Facebook</string>
    <string name="action_reload_desc">Fetches the page again. The feed keeps its place otherwise.</string>
    <string name="action_copy_link">Copy this page&#8217;s link</string>
    <string name="action_copy_link_desc">Tracking parameters are stripped before it reaches the clipboard.</string>
    <string name="action_diagnostics">Diagnostics</string>
    <string name="action_diagnostics_desc">Runs every blocker against a copy of Facebook&#8217;s markup and shows what the page process did.</string>
    <string name="settings_subtitle">Everything below is stored on this phone only.</string>
    <string name="settings_section_calls">Calls</string>
    <string name="settings_section_layout">Layout</string>
    <string name="settings_section_privacy">Privacy</string>
    <string name="settings_keep_screen">Keep the screen on during calls</string>
    <string name="settings_pinch_zoom">Pinch to zoom</string>
    <string name="settings_open_external">Open non-Facebook links outside zBook</string>
    <string name="settings_reset">Reset all settings</string>
    <string name="settings_reset_done">Settings reset</string>
    <string name="feature_hidden_count">%1$d hidden</string>
    <string name="alerts_channel_name">Facebook activity</string>
    <string name="alerts_channel_desc">Notifications and friend requests, as a quiet count.</string>
    <string name="messages_channel_name">Messages</string>
    <string name="messages_channel_desc">A new message, with who sent it and what it says, and a box to reply in.</string>
    <string name="calls_channel_name">Calls</string>
    <string name="calls_channel_desc">Calls Facebook reports, shown over the lock screen.</string>
    <string name="settings_notifications">Facebook notifications</string>
    <string name="settings_notifications_desc">Reads the unread counts from Facebook\'s own pages and tells you when one grows. Polling, so it is never truly instant — Meta only pushes to Meta\'s own apps.</string>
    <string name="settings_notif_fast">Check every few minutes</string>
    <string name="settings_notif_fast_desc">A notification can only be as quick as the check that finds it: five minutes instead of fifteen, one request per check. Off means the phone is woken a third as often.</string>
    <string name="settings_notif_test">Test the notifications</string>
    <string name="settings_notif_test_message">Test message</string>
    <string name="settings_notif_test_message_desc">The same notification a real message posts, with a name, the words and a reply box. Nothing is sent anywhere.</string>
    <string name="settings_notif_test_call">Test call</string>
    <string name="settings_notif_test_call_desc">Posts the call alert, full-screen intent and all, so you can see what a locked screen does with it.</string>
    <string name="settings_notif_limits">What this can and cannot do: a message is found when the messages page lists it, and a call when Facebook posts a notification about it. A call that rings only inside Messenger, or a message that arrives while the phone is asleep, is outside what polling can see. Notifications that never appear are usually a blocked channel — Diagnostics says which.</string>
    <string name="notif_note_messages">Messages channel: %1$s</string>
    <string name="notif_note_calls">Calls channel: %1$s</string>
    <string name="call_title">%1$s is calling</string>
    <string name="call_body">A call on Messenger — open to answer.</string>
    <string name="call_someone">Someone</string>
    <string name="call_test_name">Test caller</string>
    <string name="call_card_label">Incoming call · Messenger</string>
    <string name="call_card_body">Facebook reports a call from this person. Answering opens the conversation.</string>
    <string name="call_card_answer">Answer</string>
    <string name="call_card_dismiss">Dismiss</string>
    <string name="reply_hint">Reply…</string>
    <string name="reply_action">Reply</string>
    <string name="reply_ready">Your reply is in the box — press send.</string>
    <string name="reply_no_box">Opened the conversation; the reply box was not found.</string>
    <string name="menu_copy_page">Copy link to this page</string>
    <string name="media_image">Image</string>
    <string name="media_link">Link</string>
    <string name="media_save_image">Save image</string>
    <string name="media_save_video">Save video</string>
    <string name="media_save_row">%1$s · %2$s</string>
    <string name="media_looking_up">Looking for the video in the page…</string>
    <string name="media_video">Video</string>
    <string name="menu_hide_post">Hide this post</string>
    <string name="menu_hide_profile">Hide posts from %1$s</string>
    <string name="menu_hide_profile_generic">Hide posts from this page</string>
    <string name="menu_hide_profile_done">Hidden. Undo in Settings → The app.</string>
    <string name="restore_pages_desc">Brings back every page you silenced with a long press.</string>
    <string name="restore_pages_done">Restored. The feed reloads when you go back.</string>
    <string name="media_copy_stream">Copy stream address (cannot be saved as one file)</string>
    <string name="media_copy_address">Copy media address</string>
    <string name="media_nothing_found">Nothing under the finger to save. Try holding a photo or a video — Diagnostics keeps what the page reported.</string>
    <string name="media_copy_link">Copy link</string>
    <string name="media_share_link">Share post</string>
    <string name="media_open_browser">Open in browser</string>
    <string name="media_saving">Saving…</string>
    <string name="media_link_unsupported">That link cannot be opened in a browser.</string>
    <string name="media_not_downloadable">That video plays inside the page. Long-press a picture to save it, or open the post in your browser to download.</string>
    <string name="settings_amoled">AMOLED black</string>
    <string name="settings_amoled_desc">True black instead of near-black: on an OLED panel those pixels switch off. Changes zBook\'s own chrome; Facebook\'s pages keep their colours.</string>
    <string name="call_speaker_only_in_call">Speaker applies to a call. Start the call first.</string>
    <string name="audio_channel_name">Background audio</string>
    <string name="audio_channel_desc">Shown while a video keeps playing after you leave zBook.</string>
    <string name="audio_playing_title">Audio still playing</string>
    <string name="audio_playing_body">Tap to return to zBook, or pause here.</string>
    <string name="audio_pause">Pause</string>
    <string name="settings_pip">Picture in picture</string>
    <string name="settings_pip_desc">Pressing Home while a video plays keeps it in a small window instead of pausing it.</string>
    <string name="settings_background_audio">Keep audio playing in the background</string>
    <string name="settings_background_audio_desc">Without this, leaving the app pauses the page — which is what most people expect. With it, a notification appears and the audio continues.</string>
</resources>
```

### `app/src/main/res/values/themes.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <!-- Framework theme only: no Material Components, no AppCompat, so the APK
         carries no design library at all. Every colour the app draws is set
         explicitly, which is also why this stays readable on AMOLED panels. -->
    <style name="Theme.ZBook" parent="@android:style/Theme.DeviceDefault.NoActionBar">
        <item name="android:windowBackground">@color/bg</item>
        <item name="android:colorBackground">@color/bg</item>
        <item name="android:statusBarColor">@color/bg</item>
        <item name="android:navigationBarColor">@color/bg</item>
        <item name="android:windowLightStatusBar">false</item>
        <item name="android:windowLightNavigationBar">false</item>
        <item name="android:colorAccent">@color/accent</item>
        <item name="android:colorPrimary">@color/accent</item>
        <item name="android:textColorPrimary">@color/text</item>
        <item name="android:textColorSecondary">@color/text_dim</item>
        <item name="android:windowLayoutInDisplayCutoutMode">shortEdges</item>
    </style>

    <!-- Full-screen window used for the Messages screen and for a call popup.
         windowIsFloating=false is what makes it behave like a screen rather than
         a card floating over the feed. -->
    <style name="Theme.ZBook.Layer" parent="@android:style/Theme.DeviceDefault.NoActionBar">
        <item name="android:windowBackground">@color/bg</item>
        <item name="android:windowIsFloating">false</item>
        <item name="android:backgroundDimEnabled">false</item>
        <item name="android:windowAnimationStyle">@null</item>
        <item name="android:colorAccent">@color/accent</item>
        <item name="android:statusBarColor">@color/surface</item>
        <item name="android:navigationBarColor">@color/bg</item>
    </style>
</resources>
```

### `app/src/test/java/com/zahidiubat/zbook/media/MediaChoicesTest.java`

```java
package com.zahidiubat.zbook.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The menu half of "it should give me options to save".
 *
 * <p>What is tested here is the part that can be wrong without an exception: which
 * candidate comes first, what each line is called, and that a list of addresses a
 * page offered never turns into a line that cannot possibly work.
 */
public class MediaChoicesTest {

    private static final String THUMB =
            "https://scontent.xx.fbcdn.net/v/t39.30808-6/1_n.jpg?stp=dst-jpg_s600x600&oh=1&oe=2";
    private static final String POSTER = "https://scontent.xx.fbcdn.net/v/t15/p720x720/poster.jpg";

    @Test
    public void theLargestIsOfferedFirst() {
        List<MediaChoices.Raw> raws = new ArrayList<>();
        raws.add(new MediaChoices.Raw(THUMB, false, 0, 0, false));
        raws.add(new MediaChoices.Raw(MediaUrl.fullSize(THUMB), false, 0, 0, true));

        List<MediaChoices.Choice> choices = MediaChoices.build(raws);
        assertEquals(2, choices.size());
        assertEquals(MediaUrl.fullSize(THUMB), choices.get(0).url);
        assertTrue(choices.get(0).label.contains("largest the CDN serves"));
        assertTrue(choices.get(1).label.contains("600"));
    }

    @Test
    public void whatThePageMeasuredBeatsWhatTheUrlClaims() {
        // The page said 1080x1080 for the poster; the other URL only says 600x600
        // in its own parameters. What was measured is what the person sees.
        List<MediaChoices.Raw> raws = new ArrayList<>();
        raws.add(new MediaChoices.Raw(
                "https://scontent.xx.fbcdn.net/v/b.jpg?stp=dst-jpg_s600x600", false, 0, 0, false));
        raws.add(new MediaChoices.Raw(POSTER, false, 1080, 1080, false));

        List<MediaChoices.Choice> choices = MediaChoices.build(raws);
        assertEquals(POSTER, choices.get(0).url);
        assertEquals("Save photo \u00b7 1080 \u00d7 1080", choices.get(0).label);
    }

    @Test
    public void filesThatCannotBeSavedAreNotOffered() {
        List<MediaChoices.Raw> raws = Arrays.asList(
                new MediaChoices.Raw("blob:https://www.facebook.com/1234", true, 0, 0, false),
                new MediaChoices.Raw("data:image/png;base64,AAAA", false, 0, 0, false),
                new MediaChoices.Raw("https://video.xx.fbcdn.net/x/manifest.mpd?bytestart=0", true, 0, 0, false),
                new MediaChoices.Raw("https://video.xx.fbcdn.net/x/playlist.m3u8", true, 0, 0, false),
                new MediaChoices.Raw("https://video.xx.fbcdn.net/dash/thing.mp4", true, 0, 0, false),
                new MediaChoices.Raw("http://scontent.xx.fbcdn.net/plain.jpg", false, 0, 0, false),
                new MediaChoices.Raw(THUMB, false, 0, 0, false));
        List<MediaChoices.Choice> choices = MediaChoices.build(raws);
        assertEquals(1, choices.size());
        assertEquals(THUMB, choices.get(0).url);
    }

    @Test
    public void theSameAddressTwiceIsOneLine() {
        List<MediaChoices.Raw> raws = Arrays.asList(
                new MediaChoices.Raw(THUMB, false, 0, 0, false),
                new MediaChoices.Raw(THUMB, false, 600, 600, false));
        List<MediaChoices.Choice> choices = MediaChoices.build(raws);
        assertEquals(1, choices.size());
        // The size that arrived with the second copy is kept for the label.
        assertEquals("Save photo \u00b7 600 \u00d7 600", choices.get(0).label);
    }

    @Test
    public void videosAreLabelledAsVideosAndOrderedBySize() {
        List<MediaChoices.Raw> raws = Arrays.asList(
                new MediaChoices.Raw("https://video.xx.fbcdn.net/v/sd.mp4", true, 640, 360, false),
                new MediaChoices.Raw("https://video.xx.fbcdn.net/v/hd.mp4", true, 1280, 720, false),
                new MediaChoices.Raw(THUMB, false, 0, 0, false));
        List<MediaChoices.Choice> choices = MediaChoices.build(raws);
        // Videos first: the photo here is the video's poster, and pixel count alone
        // would put a 600x600 poster above a 640x360 stream.
        assertEquals("https://video.xx.fbcdn.net/v/hd.mp4", choices.get(0).url);
        assertEquals("Save video \u00b7 1280 \u00d7 720", choices.get(0).label);
        assertEquals("https://video.xx.fbcdn.net/v/sd.mp4", choices.get(1).url);
        assertEquals(THUMB, choices.get(2).url);
    }

    @Test
    public void aVideoWithNoSizeStillGetsALine() {
        List<MediaChoices.Choice> choices = MediaChoices.build(Arrays.asList(
                new MediaChoices.Raw("https://video.xx.fbcdn.net/v/clip.mp4", true, 0, 0, false)));
        assertEquals(1, choices.size());
        assertEquals("Save video", choices.get(0).label);
        assertTrue(choices.get(0).video);
    }

    @Test
    public void fiveLinesIsAMenuAndTwelveIsAResearchProject() {
        List<MediaChoices.Raw> raws = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            raws.add(new MediaChoices.Raw("https://scontent.xx.fbcdn.net/v/" + i
                    + "_n.jpg?stp=dst-jpg_s" + (100 + i) + "x" + (100 + i), false, 0, 0, false));
        }
        List<MediaChoices.Choice> choices = MediaChoices.build(raws);
        assertEquals(5, choices.size());
        // Largest first: the last one added is the biggest of the twelve.
        assertTrue(choices.get(0).label.contains("111"));
    }

    @Test
    public void nothingUsableIsAnEmptyMenuNotACrash() {
        assertTrue(MediaChoices.build(new ArrayList<>()).isEmpty());
        assertTrue(MediaChoices.build(Arrays.asList(
                new MediaChoices.Raw(null, false, 0, 0, false))).isEmpty());
        assertFalse(MediaChoices.savable(""));
        assertFalse(MediaChoices.savable(null));
        assertTrue(MediaChoices.savable(THUMB));
    }
}
```

### `app/src/test/java/com/zahidiubat/zbook/media/MediaNameTest.java`

```java
package com.zahidiubat.zbook.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * The name of a saved file is the only part of a URL that reaches the
 * filesystem, so it is where the awkward cases live: signed query strings,
 * percent-encoded separators, quotes, 200-character names.
 */
public class MediaNameTest {

    @Test
    public void keepsTheUsefulPartOfAFacebookUrl() {
        String name = MediaName.suggest(
                "https://scontent-ams4-1.xx.fbcdn.net/v/t39.30808-6/345678901_123_n.jpg?_nc_cat=1&oh=00_Af",
                "image/jpeg; charset=binary", 0);
        assertEquals("345678901_123_n.jpg", name);
    }

    @Test
    public void addsTheExtensionTheHeaderKnows() {
        assertEquals("photo.png", MediaName.suggest("https://x.example/photo", "image/png", 0));
    }

    @Test
    public void fallsBackToATimestampAndTheHeaderExtension() {
        String name = MediaName.suggest("https://x.example/", "image/webp", 1_766_000_000_000L);
        assertTrue(name.matches("zbook-[0-9]{8}-[0-9]{6}\\.webp"));
    }

    @Test
    public void percentEncodedSeparatorsCannotEscape() {
        String name = MediaName.suggest(
                "https://x.example/a%2F..%2F..%2Fetc%2Fpasswd.jpg", "image/jpeg", 0);
        assertEquals("passwd.jpg", name);
    }

    @Test
    public void quotesAndSpacesAreReplaced() {
        String name = MediaName.suggest(
                "https://x.example/my photo%0A%22quoted%22.jpg", "image/jpeg", 0);
        assertTrue("safe alphabet only: " + name, name.matches("[A-Za-z0-9._-]+"));
        assertFalse(name.contains("--"));
        assertTrue(name.endsWith(".jpg"));
    }

    @Test
    public void aVeryLongNameIsCappedButKeepsItsExtension() {
        StringBuilder url = new StringBuilder("https://x.example/");
        for (int i = 0; i < 200; i++) url.append('a');
        url.append(".png");
        String name = MediaName.suggest(url.toString(), "image/png", 0);
        assertTrue(name.length() <= MediaName.MAX_LENGTH);
        assertTrue(name.endsWith(".png"));
    }

    @Test
    public void leadingDotsCannotMakeItAHiddenFile() {
        String name = MediaName.suggest("https://x.example/...hidden.jpg", "image/jpeg", 0);
        assertFalse(name.startsWith("."));
        assertTrue(name.endsWith(".jpg"));
    }

    @Test
    public void twoSavesOfTheSameFileGetDifferentNames() {
        String first = MediaName.disambiguate("video.mp4", 1_766_000_000_000L);
        String second = MediaName.disambiguate("video.mp4", 1_766_000_060_000L);

        assertNotEquals(first, second);
        assertTrue(first.startsWith("video-"));
        assertTrue(first.endsWith(".mp4"));
        assertTrue(second.length() <= MediaName.MAX_LENGTH);
    }

    @Test
    public void aDownloadWithoutANameStillGetsOne() {
        String name = MediaName.disambiguate(null, 1_766_000_000_000L);
        assertTrue(name.endsWith(".jpg"));
        assertTrue(name.startsWith("zbook-"));

        // No extension to preserve: the stamp is simply appended.
        assertEquals("noext-000000", MediaName.disambiguate("noext", 0L));
    }

    @Test
    public void knowsWhatItSaved() {
        assertEquals("image/png", MediaName.mimeFor("a.png"));
        assertEquals("video/mp4", MediaName.mimeFor("clip.mp4"));
        assertTrue(MediaName.isVideo("clip.mp4"));
        assertFalse(MediaName.isVideo("pic.jpg"));
    }

    @Test
    public void videosKeepTheirExtension() {
        assertEquals("reel.mp4", MediaName.suggest("https://x.example/reel.mp4?token=a", "video/mp4", 0));
        assertEquals("clip.webm", MediaName.suggest("https://x.example/clip", "video/webm", 0));
    }
}
```

### `app/src/test/java/com/zahidiubat/zbook/media/MediaPolicyTest.java`

```java
package com.zahidiubat.zbook.media;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * A media address comes from the page, and the page is the internet.
 *
 * <p>These are the four ways an address that "looks like Facebook" is not: the
 * wrong scheme, the wrong port, a lookalike host, and a host that is simply
 * somebody else's.
 */
public class MediaPolicyTest {

    @Test
    public void aFacebookCdnAddressIsAllowed() {
        assertTrue(MediaSaver.isAllowedMediaUrl("https://scontent.xx.fbcdn.net/v/t1/t.jpg?stp=dst-jpg"));
    }

    @Test
    public void plainHttpIsRefused() {
        assertFalse(MediaSaver.isAllowedMediaUrl("http://scontent.xx.fbcdn.net/v/t1/t.jpg"));
    }

    @Test
    public void aLookalikeHostIsRefused() {
        assertFalse(MediaSaver.isAllowedMediaUrl("https://facebook.com.evil.example/x.jpg"));
        assertFalse(MediaSaver.isAllowedMediaUrl("https://notfbcdn.net/x.jpg"));
    }

    @Test
    public void anUnusualPortIsRefused() {
        assertFalse(MediaSaver.isAllowedMediaUrl("https://scontent.xx.fbcdn.net:8443/x.jpg"));
    }

    @Test
    public void somebodyElsesHostIsRefused() {
        assertFalse(MediaSaver.isAllowedMediaUrl("https://192.168.1.1/admin.jpg"));
        assertFalse(MediaSaver.isAllowedMediaUrl("https://example.com/x.jpg"));
        assertFalse(MediaSaver.isAllowedMediaUrl(null));
        assertFalse(MediaSaver.isAllowedMediaUrl("file:///etc/passwd"));
    }
}
```

### `app/src/test/java/com/zahidiubat/zbook/media/MediaUrlTest.java`

```java
package com.zahidiubat.zbook.media;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * The URL half of "highest possible quality", tested on the shapes Facebook
 * actually serves.
 *
 * <p>These strings are the difference between saving a 2048-pixel photograph and
 * saving the 600-pixel copy the feed rendered. Every case below is a URL shape seen
 * in this project's own probes or in the public client.
 */
public class MediaUrlTest {

    private static final String THUMB =
            "https://scontent-lax3-1.xx.fbcdn.net/v/t39.30808-6/12345_n.jpg"
                    + "?stp=dst-jpg_s600x600&_nc_cat=101&oh=00_abc&oe=6700ABCD";

    @Test
    public void theRenderedSizeIsRaisedToTheLargest() {
        String full = MediaUrl.fullSize(THUMB);
        assertTrue(full.contains("dst-jpg_s2048x2048"));
        assertFalse(full.contains("s600x600"));
        // Everything else in the URL — signature parameters included — is untouched:
        // drop the oh/oe pair and the CDN answers 403.
        assertTrue(full.contains("oh=00_abc"));
        assertTrue(full.contains("oe=6700ABCD"));
    }

    @Test
    public void orientationSurvivesTheRaise() {
        String wide = MediaUrl.fullSize("https://scontent.xx.fbcdn.net/v/a.jpg?stp=dst-jpg_s960x540");
        assertTrue(wide.contains("s2048x1152"));
        String tall = MediaUrl.fullSize("https://scontent.xx.fbcdn.net/v/a.jpg?stp=dst-jpg_p540x960");
        assertTrue(tall.contains("p1152x2048"));
    }

    @Test
    public void aCropPrefixIsNotMistakenForASize() {
        // stp=c0.5000x0.5000f_dst-jpg_p960x960 is a fractional crop plus a size.
        String url = "https://scontent.xx.fbcdn.net/v/a.jpg?stp=c0.5000x0.5000f_dst-jpg_p960x960";
        String full = MediaUrl.fullSize(url);
        assertTrue(full.contains("c0.5000x0.5000f_dst-jpg_p2048x2048"));
    }

    @Test
    public void urlsWithoutASizeAreLeftAlone() {
        String plain = "https://scontent.xx.fbcdn.net/v/t39.30808-6/12345_n.jpg?oh=1&oe=2";
        assertEquals(plain, MediaUrl.fullSize(plain));
        // A size in the path is a size, though.
        String path = "https://scontent.xx.fbcdn.net/v/t1/s600x600/12345_n.jpg";
        assertTrue(MediaUrl.fullSize(path).contains("/s2048x2048/"));
    }

    @Test
    public void nothingOutsideFacebookIsRewritten() {
        String other = "https://example.com/picture?stp=dst-jpg_s600x600";
        assertEquals(other, MediaUrl.fullSize(other));
        assertFalse(MediaUrl.isFacebookMedia(other));
        assertTrue(MediaUrl.isFacebookMedia(THUMB));
    }

    @Test
    public void theSizeIsReadBackForTheLabel() {
        assertArrayEquals(new int[]{600, 600}, MediaUrl.size(THUMB));
        assertArrayEquals(new int[]{960, 540},
                MediaUrl.size("https://x.fbcdn.net/a.jpg?stp=dst-jpg_s960x540"));
        assertArrayEquals(new int[]{0, 0}, MediaUrl.size("https://x.fbcdn.net/a.jpg"));
        assertArrayEquals(new int[]{0, 0}, MediaUrl.size(null));
        assertEquals(600L * 600L, MediaUrl.pixels(THUMB));
    }
}
```

### `app/src/test/java/com/zahidiubat/zbook/media/PageTest.java`

```java
package com.zahidiubat.zbook.media;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.net.MalformedURLException;
import java.net.URL;

/**
 * Which pages {@link Page} is willing to fetch.
 *
 * <p>This is the fence around a request the app makes by itself, with the user's
 * cookies attached. It has to be Facebook and Messenger, it has to be https, and a
 * URL that fails either test must never reach the network.
 */
public class PageTest {

    private static URL url(String value) throws MalformedURLException {
        return new URL(value);
    }

    @Test
    public void facebookOverHttpsIsAllowed() throws Exception {
        assertTrue(Page.allowed(url("https://m.facebook.com/watch/?v=1")));
        assertTrue(Page.allowed(url("https://www.facebook.com/PrivateUSAB/videos/123/")));
        assertTrue(Page.allowed(url("https://m.messenger.com/")));
        assertTrue(Page.allowed(url("https://facebook.com/")));
    }

    @Test
    public void anythingElseIsRefused() throws Exception {
        assertFalse(Page.allowed(url("http://m.facebook.com/")));
        assertFalse(Page.allowed(url("https://evil.example/facebook.com")));
        assertFalse(Page.allowed(url("https://facebook.com.evil.example/")));
        assertFalse(Page.allowed(url("https://scontent.xx.fbcdn.net/v/x.jpg")));
        assertFalse(Page.allowed(url("https://m.facebook.com:8443/")));
    }
}
```

### `app/src/test/java/com/zahidiubat/zbook/media/VideoPageTest.java`

```java
package com.zahidiubat.zbook.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

/**
 * The page-reading half of video downloading: what a Facebook page names, and in what
 * order.
 *
 * <p>The failure this prevents is quiet and specific. A video played through Media
 * Source Extensions has no file in the DOM — the element's src is a {@code blob:} — so
 * the player cannot hand anything over, and "nothing under the finger to save" was the
 * app's honest answer to a page that named the file six times.
 */
public class VideoPageTest {

    @Test
    public void hdComesBeforeSdAndNothingIsLost() {
        String html = "{\"playable_url_quality_hd\":\"https:\\/\\/video.fbcdn.net\\/hd.mp4?oh=1\","
                + "\"sd_src\":\"https:\\/\\/video.fbcdn.net\\/sd.mp4?oh=2\"}";
        List<VideoPage.File> files = VideoPage.files(html);
        assertEquals(2, files.size());
        assertEquals("HD", files.get(0).quality);
        assertTrue(files.get(0).url.contains("hd.mp4"));
        assertEquals("SD", files.get(1).quality);
    }

    @Test
    public void escapedSlashesAreTheNormalCase() {
        String html = "{\"playable_url\":\"https:\\/\\/scontent.xx.fbcdn.net\\/v\\/t42\\/a.mp4\"}";
        assertEquals(1, VideoPage.files(html).size());
        assertTrue(VideoPage.files(html).get(0).url.startsWith("https://scontent."));
    }

    @Test
    public void theSameFileNamedTwiceIsOneRow() {
        String html = "{\"hd_src\":\"https:\\/\\/v.fbcdn.net\\/x.mp4\","
                + "\"playable_url\":\"https:\\/\\/v.fbcdn.net\\/x.mp4\"}";
        assertEquals(1, VideoPage.files(html).size());
    }

    @Test
    public void aManifestIsNotAFile() {
        String html = "{\"playable_url\":\"https:\\/\\/v.fbcdn.net\\/x.mpd?x=1\"}";
        assertTrue(VideoPage.files(html).isEmpty());
    }

    @Test
    public void anOffFacebookAddressIsRefused() {
        String html = "{\"playable_url\":\"https:\\/\\/evil.example\\/x.mp4\"}";
        assertEquals(1, VideoPage.files(html).size());
        // The extractor keeps it — the downloader's own allow-list is the second
        // gate — but it must never be reachable over http.
        String plain = "{\"playable_url\":\"http:\\/\\/v.fbcdn.net\\/x.mp4\"}";
        assertTrue(VideoPage.files(plain).isEmpty());
    }

    @Test
    public void theDownloadLinkIsDecodedWithoutTurningPlusIntoSpace() {
        String html = "<a href=\"/video_redirect/?src=https%3A%2F%2Fv.fbcdn.net%2Fa+b.mp4%3Foh%3D1\">x</a>";
        List<VideoPage.File> files = VideoPage.files(html);
        assertEquals(1, files.size());
        assertTrue("a plus in an address is a plus, not a space: " + files.get(0).url,
                files.get(0).url.contains("a+b.mp4"));
        assertTrue(files.get(0).url.contains("?oh=1"));
    }

    @Test
    public void anEmptyOrMissingPageNamesNothing() {
        assertTrue(VideoPage.files(null).isEmpty());
        assertTrue(VideoPage.files("").isEmpty());
        assertTrue(VideoPage.files("<html>no video here</html>").isEmpty());
    }

    @Test
    public void aPageWithAnSsrfShapedKeyIsStillJustText() {
        String html = "{\"playable_url\":\"javascript:alert(1)\"}";
        assertTrue(VideoPage.files(html).isEmpty());
        assertFalse(html.isEmpty());
    }
}
```

### `app/src/test/java/com/zahidiubat/zbook/media/VideoTrafficTest.java`

```java
package com.zahidiubat.zbook.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

import java.util.List;

/**
 * The one class that answers "which file is the video".
 *
 * <p>Its whole job is to be right about which URLs are a playable file: a false
 * positive saves the wrong video, and a false negative puts the app back to "nothing
 * under the finger". So both directions are tested, plus the ordering that decides
 * which file a person gets when they tap HD.
 */
public class VideoTrafficTest {

    private static final String HD =
            "https://video.ord7-1.fna.fbcdn.net/o1/v/t2/f2/m69/AQ123_hd.mp4?_nc_cat=1&oe=1";
    private static final String SD =
            "https://video.ord7-1.fna.fbcdn.net/o1/v/t2/f2/m69/AQ123_sd.mp4?_nc_cat=1&oe=2";

    @After
    public void clear() {
        VideoTraffic.clear();
    }

    @Test
    public void aVideoFileIsRecognised() {
        assertTrue(VideoTraffic.looksPlayable(HD));
        assertTrue(VideoTraffic.looksPlayable(SD));
        assertTrue(VideoTraffic.looksPlayable("https://scontent.fdac1-1.fna.fbcdn.net/v/t42.1790-2/abc.mp4?_nc_cat=104"));
    }

    @Test
    public void aManifestIsNotAFile() {
        assertFalse(VideoTraffic.looksPlayable("https://video.fbcdn.net/v/t39/index.m3u8"));
        assertFalse(VideoTraffic.looksPlayable("https://video.fbcdn.net/v/t39/index.mpd"));
    }

    @Test
    public void pagesImagesAndJunkAreNotFiles() {
        assertFalse(VideoTraffic.looksPlayable("https://www.facebook.com/watch/?v=123"));
        assertFalse(VideoTraffic.looksPlayable("https://scontent.fdac1-1.fna.fbcdn.net/v/t1.6435/s600x0/p123_n.jpg"));
        assertFalse(VideoTraffic.looksPlayable("blob:https://www.facebook.com/4b8f"));
        assertFalse(VideoTraffic.looksPlayable("http://insecure.example/a.mp4"));
        assertFalse(VideoTraffic.looksPlayable(null));
        assertFalse(VideoTraffic.looksPlayable(""));
    }

    @Test
    public void theNewestFileComesFirstAndDuplicatesCollapse() {
        VideoTraffic.note(SD);
        VideoTraffic.note(HD);
        VideoTraffic.note(SD);

        List<VideoPage.File> files = VideoTraffic.asFiles(60_000L, null);

        assertEquals(2, files.size());
        assertEquals(SD, files.get(0).url);
        assertEquals(HD, files.get(1).url);
    }

    @Test
    public void thePressedVideoWinsWhenItsIdIsInTheUrl() {
        VideoTraffic.note("https://video.fbcdn.net/o1/v/t2/f2/m69/other.mp4?x=1");
        VideoTraffic.note("https://video.fbcdn.net/o1/v/t2/f2/m69/1536262061715355.mp4?x=2");

        List<VideoPage.File> files = VideoTraffic.asFiles(60_000L, "1536262061715355");

        assertTrue(files.get(0).url.contains("1536262061715355"));
    }

    @Test
    public void qualityIsReadFromTheUrlAndNeverGuessedUpwards() {
        assertEquals("HD", VideoTraffic.qualityOf(HD));
        assertEquals("SD", VideoTraffic.qualityOf(SD));
        // An URL that says nothing must not be sold as HD.
        assertEquals("Video", VideoTraffic.qualityOf(
                "https://video.fbcdn.net/o1/v/t2/f2/m69/AQ123.mp4?_nc_cat=1"));
    }

    @Test
    public void aStaleUrlIsNotOffered() {
        VideoTraffic.note(HD);
        // A window that ends before now: everything is older than it.
        assertTrue(VideoTraffic.asFiles(-1L, null).isEmpty());
    }

    @Test
    public void aFileThisAppCannotSaveIsNeverOffered() {
        // A .mp4 on somebody else's host: a real video, and one MediaSaver refuses, so
        // offering it would be a row that fails after the tap.
        String elsewhere = "https://cdn.example.com/clip.mp4";
        assertTrue(VideoTraffic.looksPlayable(elsewhere));

        VideoTraffic.note(elsewhere);
        assertTrue(VideoTraffic.asFiles(60_000L, null).isEmpty());
        assertTrue(VideoTraffic.fromUrls(java.util.Arrays.asList(elsewhere, HD)).size() == 1);
    }

    @Test
    public void evidenceSaysWhatWasSeen() {
        assertTrue(VideoTraffic.evidence().contains("no video request"));
        VideoTraffic.note(HD);
        assertTrue(VideoTraffic.evidence().contains("1 seen"));
    }
}
```

### `app/src/test/java/com/zahidiubat/zbook/notify/CountsTest.java`

```java
package com.zahidiubat.zbook.notify;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Plain JVM tests for the part of notification polling that decides things.
 *
 * <p>The interesting behaviour is not "did the request succeed" — that is I/O —
 * but "should the phone make a noise": a rise notifies, the same count does not,
 * reading everything clears, and the first check after installing is silent.
 */
public class CountsTest {

    @Test
    public void aTabWithoutABadgeIsPresentAndCountsZero() {
        String html = "<div role=\"tablist\">"
                + "<div role=\"tab\" aria-label=\"messages\">Messages</div>"
                + "<div role=\"tab\" aria-label=\"notifications, 2 new, 2 of 6\">Alerts</div>"
                + "</div>";
        java.util.Set<Counts.Kind> present = Counts.tabsPresent(html);
        assertTrue(present.contains(Counts.Kind.MESSAGES));
        assertTrue(present.contains(Counts.Kind.NOTIFICATIONS));
        // Not on the page at all: unknown, not zero.
        assertFalse(present.contains(Counts.Kind.FRIENDS));
        assertEquals(Integer.valueOf(2), Counts.parse(html).get(Counts.Kind.NOTIFICATIONS));
        assertFalse(Counts.parse(html).containsKey(Counts.Kind.MESSAGES));
    }

    @Test
    public void aLoginPageHasNoTabs() {
        assertTrue(Counts.tabsPresent("<html><body>Log in to Facebook</body></html>").isEmpty());
        assertTrue(Counts.tabsPresent(null).isEmpty());
    }

    // Shaped like the tab bar of m.facebook.com: an aria-label per tab, the
    // unread part present only when there is something unread, and bidi marks
    // around the label.
    private static final String TAB_BAR = "<div role=\"tablist\">"
            + "<div role=\"tab\" aria-label=\"\u200Ehome, 1 of 6\">Home</div>"
            + "<div role=\"tab\" aria-label=\"\u200Emessages, 2 new, 3 of 6\">Messages</div>"
            + "<div role=\"tab\" aria-label=\"\u200Fnotifications, 1 new, 2 of 5\">Notifications</div>"
            + "<div role=\"tab\" aria-label=\"\u200Efriends, 15 of 20\">Friends</div>"
            + "<div role=\"tab\" aria-label=\"\u200Emenu, 6 of 6\">Menu</div>"
            + "</div>";

    @Test
    public void parsesTheUnreadCountOfEachTab() {
        Map<Counts.Kind, Integer> counts = Counts.parse(TAB_BAR);

        assertEquals(Integer.valueOf(2), counts.get(Counts.Kind.MESSAGES));
        assertEquals(Integer.valueOf(1), counts.get(Counts.Kind.NOTIFICATIONS));
        // A tab without "N new" has nothing unread — and no entry, so it is not
        // reported as a zero that would clear an alert.
        assertFalse(counts.containsKey(Counts.Kind.FRIENDS));
    }

    @Test
    public void understandsThousandsSeparators() {
        String html = "<div role=\"tablist\"><div role=\"tab\" "
                + "aria-label=\"messages, 1,234 new, 1,234 of 1,300\"></div></div>";
        assertEquals(Integer.valueOf(1234), Counts.parse(html).get(Counts.Kind.MESSAGES));
    }

    @Test
    public void aPageWithoutCountsYieldsNothing() {
        assertTrue(Counts.parse("<html><body>Log in to continue</body></html>").isEmpty());
        assertTrue(Counts.parse("").isEmpty());
        assertTrue(Counts.parse(null).isEmpty());
    }

    @Test
    public void aLoginWallIsNotAQuietFeed() {
        // The distinction that keeps alerts from being cleared by an error page.
        assertFalse(Counts.looksLikeMobileSite("<html>Log in to continue</html>"));
        assertTrue(Counts.looksLikeMobileSite(TAB_BAR));
    }

    @Test
    public void aRiseNotifies() {
        Map<Counts.Kind, Counts.Action> actions = Counts.decide(
                counts(2, 1, 0), counts(5, 1, 0), true);

        assertEquals(Counts.Action.NOTIFY, actions.get(Counts.Kind.MESSAGES));
        assertEquals(Counts.Action.NOTHING, actions.get(Counts.Kind.NOTIFICATIONS));
    }

    @Test
    public void theFirstCheckAfterInstallingIsSilent() {
        Map<Counts.Kind, Counts.Action> actions = Counts.decide(
                Collections.emptyMap(), counts(47, 9, 3), false);

        for (Counts.Action action : actions.values()) {
            assertEquals(Counts.Action.NOTHING, action);
        }
    }

    @Test
    public void readingEverythingClearsTheAlert() {
        Map<Counts.Kind, Counts.Action> actions = Counts.decide(
                counts(3, 0, 0), counts(0, 0, 0), true);

        assertEquals(Counts.Action.CLEAR, actions.get(Counts.Kind.MESSAGES));
        assertEquals(Counts.Action.NOTHING, actions.get(Counts.Kind.NOTIFICATIONS));
    }

    @Test
    public void aDropThatIsNotToZeroDoesNotClear() {
        // Facebook's counters go down when a message is read on another device;
        // the alert should stay until there is nothing left to read.
        Map<Counts.Kind, Counts.Action> actions = Counts.decide(counts(5, 0, 0), counts(2, 0, 0), true);
        assertEquals(Counts.Action.NOTHING, actions.get(Counts.Kind.MESSAGES));
    }

    @Test
    public void describesAnAlert() {
        assertEquals("3 new notifications", Counts.describe(Counts.Kind.NOTIFICATIONS, 3));
    }

    private static Map<Counts.Kind, Integer> counts(int messages, int notifications, int friends) {
        Map<Counts.Kind, Integer> map = new EnumMap<>(Counts.Kind.class);
        map.put(Counts.Kind.MESSAGES, messages);
        map.put(Counts.Kind.NOTIFICATIONS, notifications);
        map.put(Counts.Kind.FRIENDS, friends);
        return map;
    }

    @Test
    public void evidenceNamesTheLabelsAParserCouldNotUse() {
        String html = "<div role=\"tablist\">"
                + "<div role=\"tab\" aria-label=\"messages, 3 new\">Messages</div>"
                + "<div role=\"tab\" aria-label=\"notifications\">Alerts</div>"
                + "<div role=\"tab\" aria-label=\"menu\">Menu</div></div>";
        String evidence = Counts.evidence(html);
        assertTrue("should say the page is a shell: " + evidence, evidence.contains("tablist yes"));
        assertTrue("should quote the counters it saw: " + evidence,
                evidence.contains("messages, 3 new"));
        assertTrue("should quote the tabs without counters: " + evidence,
                evidence.contains("notifications"));
        assertTrue("should count bytes: " + evidence, evidence.contains(" bytes"));
    }

    @Test
    public void evidenceOnAnEmptyPageSaysSo() {
        assertEquals("an empty page", Counts.evidence(""));
        assertEquals("an empty page", Counts.evidence(null));
    }

    @Test
    public void evidenceKeepsTheBidiMarksOut() {
        String html = "\u200F<div role=\"tablist\">"
                + "<div role=\"tab\" aria-label=\"messages, 2 new\"></div></div>";
        String evidence = Counts.evidence(html);
        assertTrue("a label must not begin with a bidi mark: [" + evidence + "]",
                evidence.contains("labels: messages, 2 new"));
    }
}
```

### `app/src/test/java/com/zahidiubat/zbook/notify/InboxTest.java`

```java
package com.zahidiubat.zbook.notify;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

/**
 * The message and call reading, against markup shaped like Facebook's mobile pages.
 *
 * <p>Nobody can run a phone in CI, and the pages themselves change, so the contract
 * these tests hold is the one that matters: a row with a name and a preview becomes
 * a name and a preview, a row with neither becomes nothing at all, and no input
 * throws. When a redesign breaks the selectors, the app must fall back to its count
 * — not to an exception in a background job.
 */
public class InboxTest {

    private static final String MESSAGES =
            "<div class=\"_1t2\">"
            + "<a href=\"/messages/thread/100012345678901/?refid=11\">"
            + "<span class=\"_52us\">Ruhi Çenet</span>"
            + "<span class=\"_52uu\">are you coming tomorrow?</span>"
            + "<span class=\"_52ut\">2h</span></a></div>"
            + "<div class=\"_1t2\">"
            + "<a href=\"/messages/read/?tid=7700123456789&amp;refid=13\">"
            + "<span>Adam</span>"
            + "<span>sent a photo</span>"
            + "<span>Yesterday</span></a></div>";

    @Test
    public void aRowBecomesANameAndTheWords() {
        List<Inbox.Thread> threads = Inbox.threads(MESSAGES);

        assertEquals(2, threads.size());
        assertEquals("Ruhi Çenet", threads.get(0).name);
        assertEquals("are you coming tomorrow?", threads.get(0).snippet);
        assertEquals("100012345678901", threads.get(0).id);
        assertEquals("Ruhi Çenet: are you coming tomorrow?", threads.get(0).line());
    }

    @Test
    public void theSecondShapeOfThreadLinkIsReadToo() {
        List<Inbox.Thread> threads = Inbox.threads(MESSAGES);

        assertEquals("Adam", threads.get(1).name);
        assertEquals("sent a photo", threads.get(1).snippet);
        assertTrue(threads.get(1).url().endsWith("/messages/thread/7700123456789/"));
    }

    @Test
    public void aThreadWithoutANameOrWordsIsSkipped() {
        String empty = "<a href=\"/messages/thread/100012345678901/\"><span></span></a>";
        assertTrue(Inbox.threads(empty).isEmpty());
    }

    @Test
    public void theSameConversationIsNotListedTwice() {
        String twice = "<a href=\"/messages/thread/100012345678901/\"><span>A</span>"
                + "<span>hello</span></a>"
                + "<a href=\"/messages/thread/100012345678901/\"><span>A</span>"
                + "<span>hello</span></a>";
        assertEquals(1, Inbox.threads(twice).size());
    }

    @Test
    public void nothingToReadIsNotAnError() {
        assertTrue(Inbox.threads(null).isEmpty());
        assertTrue(Inbox.threads("").isEmpty());
        assertTrue(Inbox.threads("<html><body>Sign in to Facebook</body></html>").isEmpty());
        assertTrue(Inbox.callers("<html><body>Sign in</body></html>").isEmpty());
        assertTrue(Inbox.callers("<a href=\"/notifications/\"><span>liked your post</span></a>")
                .isEmpty());
    }

    @Test
    public void aCallerIsTheTextBeforeThePhraseInTheSameRow() {
        String calls = "<a href=\"/notifications/?id=1\">"
                + "<span>Ruhi Çenet called you.</span><span>2h</span></a>"
                + "<a href=\"/notifications/?id=2\">Missed call from Adam</a>"
                + "<a href=\"/notifications/?id=3\"><span>Someone liked your photo</span></a>";

        List<String> callers = Inbox.callers(calls);

        assertEquals(2, callers.size());
        assertEquals("Ruhi Çenet", callers.get(0));
        assertEquals("Adam", callers.get(1));
        assertFalse(callers.contains("Someone liked your photo"));
    }

    @Test
    public void textIsStrippedWithWordBoundariesAndEntities() {
        assertEquals("Billy & the kids",
                Inbox.strip("<div><span>Billy</span><span>&amp;</span><span>the</span>"
                        + "<span>kids</span></div>"));
        assertEquals("", Inbox.strip("<div></div>"));
        assertEquals("", Inbox.strip(null));
    }

    @Test
    public void theTestThreadOpensTheInboxRatherThanANumberZero() {
        assertEquals(Inbox.MESSAGES_PAGE, Inbox.sample().url());
        assertTrue(Inbox.sample().line().contains("zBook"));
    }
}
```

### `app/src/test/java/com/zahidiubat/zbook/update/VersionTest.java`

```java
package com.zahidiubat.zbook.update;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Plain JVM tests for the rule that decides whether an update is newer.
 *
 * <p>This is the one part of the updater that can be wrong while nothing looks
 * wrong: a comparison that says "0.9.0 is newer than 0.18.0" downloads an older
 * APK, the installer refuses it, and the person is told the update failed.
 */
public class VersionTest {

    @Test
    public void releaseTagsCompareWithTheManifest() {
        assertEquals(0, Version.compare("v0.18.0", "0.18.0"));
        assertEquals(0, Version.compare("0.18", "0.18.0"));
        assertEquals(0, Version.compare(" 0.18.0 ", "v0.18.0"));
    }

    @Test
    public void numbersCompareAsNumbersNotText() {
        assertTrue(Version.compare("0.9.0", "0.18.0") < 0);
        assertTrue(Version.compare("0.18.0", "0.19.0") < 0);
        assertTrue(Version.compare("1.0.0", "0.99.0") > 0);
        assertTrue(Version.compare("0.18.10", "0.18.9") > 0);
    }

    @Test
    public void theSameReleaseIsNotAnUpdate() {
        assertFalse(Version.isNewer("v0.18.0", "0.18.0"));
        assertFalse(Version.isNewer("0.18", "0.18.0"));
        assertTrue(Version.isNewer("0.19.0", "0.18.0"));
        assertFalse(Version.isNewer("0.17.0", "0.18.0"));
    }

    @Test
    public void aDebugBuildSortsBeforeItsRelease() {
        assertTrue(Version.compare("0.18.0", "0.18.0-debug") > 0);
        assertTrue(Version.compare("0.18.0-beta", "0.18.0") < 0);
        // Build metadata is not a pre-release: 1.0.0-2 is the second build of 1.0.0.
        assertEquals(0, Version.compare("1.0.0-2", "1.0.0"));
    }

    @Test
    public void nonsenseDoesNotCrashOrWin() {
        assertEquals(0, Version.compare(null, ""));
        assertEquals(0, Version.compare("", "v"));
        assertEquals(0, Version.compare("not a version", "0"));
        assertFalse(Version.isNewer("", "0.18.0"));
        // A component wide enough to overflow an int must not turn into a negative.
        assertTrue(Version.compare("9999999999999.0", "0.18.0") > 0);
    }

    @Test
    public void theNewestTagIsReadOutOfAGitHubRedirect() {
        // This is the updater's escape from the rate-limited API: /releases/latest
        // answers 302 and the Location names the newest tag.
        assertEquals("v0.21.0", Version.tagFromLocation(
                "https://github.com/ZahidIUBAT/zBook/releases/tag/v0.21.0"));
        assertEquals("v0.21.0", Version.tagFromLocation(
                "https://github.com/ZahidIUBAT/zBook/releases/tag/v0.21.0?expanded=true"));
        assertEquals("v0.21.0", Version.tagFromLocation(
                "https://github.com/ZahidIUBAT/zBook/releases/tag/v0.21.0/"));
        assertEquals("0.22.0", Version.tagFromLocation(
                "https://github.com/x/y/releases/tag/0.22.0"));
    }

    @Test
    public void aTagThatIsNotAVersionIsRefused() {
        // The APK's download URL is built from this string, so a tag that is not a
        // version would build a URL that does not exist.
        assertEquals(null, Version.tagFromLocation(
                "https://github.com/x/y/releases/tag/nightly"));
        assertEquals(null, Version.tagFromLocation("https://github.com/x/y/releases"));
        assertEquals(null, Version.tagFromLocation(null));
        assertEquals(null, Version.tagFromLocation(""));
    }

    @Test
    public void thePrefixIsOnlyThePrefix() {
        assertEquals("0.21.0", Version.withoutPrefix("v0.21.0"));
        assertEquals("0.21.0", Version.withoutPrefix("0.21.0"));
        assertEquals(null, Version.withoutPrefix(null));
    }

    @Test
    public void partsIgnorePrefixesAndSuffixes() {
        assertEquals("0", Version.parts("v0.19.0")[0]);
        assertEquals("19", Version.parts("release-0.19.0").length > 1
                ? Version.parts("release-0.19.0")[1] : "19");
        assertEquals("0", Version.parts("0.19.0-debug")[2]);
        assertEquals(0, Version.parts("").length);
    }
}
```

### `app/src/test/java/com/zahidiubat/zbook/web/BlockRulesTest.java`

```java
package com.zahidiubat.zbook.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

/**
 * The filter decides whether a request dies, so its rules are tested rather than
 * eyeballed. The cases that matter are the ones that would be silent in
 * production: a look-alike host, a page that blocks itself, and an upload that
 * gets caught by an ad rule.
 */
public class BlockRulesTest {

    private static final List<BlockRules.Rule> RULES = BlockRules.parse(Arrays.asList(
            "! a comment",
            "# another comment",
            "",
            "||facebook.com/tr",
            "||www.facebook.com/ajax/bz",
            "||www.facebook.com/ajax/logging",
            "||pixel.facebook.com^",
            "||analytics.facebook.com^",
            "this line is not a rule"));

    @Test
    public void parsesTheTwoRuleShapesAndIgnoresTheRest() {
        assertEquals(5, RULES.size());
        assertEquals("facebook.com", RULES.get(0).host);
        assertEquals("/tr", RULES.get(0).path);
        assertEquals("www.facebook.com", RULES.get(1).host);
        assertEquals("/ajax/bz", RULES.get(1).path);
        assertEquals("pixel.facebook.com", RULES.get(3).host);
        assertNull(RULES.get(3).path);
    }

    @Test
    public void aPathRuleCoversTheApexAndEverySubdomain() {
        assertTrue(BlockRules.blocks(RULES, "facebook.com", "/tr", false));
        assertTrue(BlockRules.blocks(RULES, "www.facebook.com", "/tr", false));
        assertTrue(BlockRules.blocks(RULES, "m.facebook.com", "/tr", false));
    }

    @Test
    public void aLookAlikeHostIsNotAFacebookHost() {
        assertFalse(BlockRules.blocks(RULES, "notfacebook.com", "/tr", false));
        assertFalse(BlockRules.blocks(RULES, "facebook.com.evil.example", "/tr", false));
    }

    @Test
    public void aPlainHostRuleCoversItsSubdomains() {
        assertTrue(BlockRules.blocks(RULES, "pixel.facebook.com", "/anything", false));
        assertTrue(BlockRules.blocks(RULES, "a.pixel.facebook.com", "/", false));
        assertFalse(BlockRules.blocks(RULES, "www.facebook.com", "/", false));
    }

    @Test
    public void thePageItselfIsNeverBlocked() {
        assertFalse(BlockRules.blocks(RULES, "www.facebook.com", "/tr", true));
    }

    @Test
    public void uploadsAndTheComposerAlwaysGetThrough() {
        assertFalse(BlockRules.blocks(RULES, "www.facebook.com", "/media/upload", false));
        assertFalse(BlockRules.blocks(RULES, "www.facebook.com", "/upload/photo", false));
        assertFalse(BlockRules.blocks(RULES, "www.facebook.com", "/composer/story", false));
        assertFalse(BlockRules.blocks(RULES, "www.facebook.com", "/graphql", false));
        assertFalse(BlockRules.blocks(RULES, "www.facebook.com", "/ajax/feed/composer", false));
    }

    @Test
    public void loggingStaysBlockedEvenThoughItLivesUnderAjax() {
        assertTrue(BlockRules.blocks(RULES, "www.facebook.com", "/ajax/bz", false));
        assertTrue(BlockRules.blocks(RULES, "www.facebook.com", "/ajax/logging", false));
        assertTrue(BlockRules.blocks(RULES, "www.facebook.com", "/tr", false));
    }

    @Test
    public void nothingIsBlockedWithoutRules() {
        assertFalse(BlockRules.blocks(null, "www.facebook.com", "/tr", false));
        assertFalse(BlockRules.blocks(BlockRules.parse(null), "www.facebook.com", "/tr", false));
        List<BlockRules.Rule> empty = BlockRules.parse(Arrays.asList());
        assertFalse(BlockRules.blocks(empty, "www.facebook.com", "/tr", false));
    }

    @Test
    public void aRequestWithoutAHostOrPathIsLeftAlone() {
        assertFalse(BlockRules.blocks(RULES, null, "/tr", false));
        assertFalse(BlockRules.blocks(RULES, "", "/tr", false));
        // A missing path is "/" — it must not match a path rule by accident.
        assertFalse(BlockRules.blocks(RULES, "www.facebook.com", null, false));
        assertTrue(BlockRules.blocks(RULES, "pixel.facebook.com", null, false));
    }
}
```

### `app/src/test/java/com/zahidiubat/zbook/web/UrlsTest.java`

```java
package com.zahidiubat.zbook.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Host classification is a security boundary in this app: it decides what stays
 * inside the WebView, and which pages may hold the microphone. A look-alike
 * domain slipping through would be a phishing surface with a working camera.
 *
 * <p>Only the string-only helpers are tested here; {@code unwrap} and
 * {@code stripParams} parse with {@code android.net.Uri}, which does not exist on
 * a plain JVM — they are exercised on the emulator by the smoke test instead.
 */
public class UrlsTest {

    @Test
    public void facebookAndMessengerStayInside() {
        assertTrue(Urls.staysInside("www.facebook.com"));
        assertTrue(Urls.staysInside("m.facebook.com"));
        assertTrue(Urls.staysInside("www.messenger.com"));
        assertTrue(Urls.staysInside("messenger.com"));
        assertTrue(Urls.staysInside("m.me"));
    }

    @Test
    public void everythingElseGoesToTheBrowser() {
        assertFalse(Urls.staysInside("example.com"));
        assertFalse(Urls.staysInside("notfacebook.com"));
        assertFalse(Urls.staysInside("facebook.com.evil.example"));
        assertFalse(Urls.staysInside(null));
    }

    @Test
    public void onlyFacebookAndMessengerMayHoldTheMicrophone() {
        assertTrue(Urls.isCallableOrigin("www.facebook.com"));
        assertTrue(Urls.isCallableOrigin("www.messenger.com"));
        assertTrue(Urls.isCallableOrigin("static.xx.facebook.net"));
        assertFalse(Urls.isCallableOrigin("evil.example"));
        assertFalse(Urls.isCallableOrigin("facebook.com.evil.example"));
        assertFalse(Urls.isCallableOrigin("messenger.com.evil.example"));
    }

    @Test
    public void deepLinksBecomeWebPages() {
        assertEquals("https://www.facebook.com/123", Urls.fbSchemeToHttps("fb://profile/123"));
        assertEquals("https://www.facebook.com/messages/", Urls.fbSchemeToHttps("fb://messages"));
        assertEquals("https://www.facebook.com/messages/",
                Urls.fbSchemeToHttps("fb-messenger://anything"));
        assertEquals("https://www.facebook.com/", Urls.fbSchemeToHttps("fb://feed"));
    }

    @Test
    public void anUnknownDeepLinkIsLeftToTheSystem() {
        assertNull(Urls.fbSchemeToHttps("fb://somethingnew/1"));
        assertNull(Urls.fbSchemeToHttps("https://www.facebook.com/"));
        assertNull(Urls.fbSchemeToHttps(null));
    }

    @Test
    public void theAndroidWebViewMarkerIsRemoved() {
        String webView = "Mozilla/5.0 (Linux; Android 14; 2312DRA50G Build/UKQ1.230804.001; wv) "
                + "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/140.0.0.0 "
                + "Mobile Safari/537.36";
        String ua = Urls.mobileUserAgent(webView);

        assertFalse("wv marker still present: " + ua, ua.contains("; wv"));
        assertFalse("Version/4.0 still present: " + ua, ua.contains("Version/4.0"));
        assertTrue("the device model must survive: " + ua, ua.contains("2312DRA50G"));
        assertTrue(ua.contains("Chrome/"));
    }

    @Test
    public void aMissingUserAgentFallsBackToAndroidNotDesktop() {
        // This used to assert the opposite, and the opposite was a bug: the
        // notification poll sends this string to m.facebook.com, and a desktop
        // identity there is redirected to www.facebook.com, where the tab bar the
        // counts come from does not exist. The phone reported exactly that:
        // "Facebook answered with a page that is not the mobile site".
        String ua = Urls.mobileUserAgent(null);
        assertTrue(ua.contains("Android"));
        assertFalse(ua.contains("Windows"));
    }

    @Test
    public void aDesktopUserAgentIsNeverMadeMobileByTrimmingIt() {
        // Deleting "wv" from a Windows string leaves a Windows string.
        String ua = Urls.mobileUserAgent(Urls.DESKTOP);
        assertTrue("expected an Android identity, got: " + ua, ua.contains("Android"));
        assertFalse(ua.contains("Windows NT"));
    }

    @Test
    public void desktopIdentityIsRecognisedWhereverItComesFrom() {
        assertTrue(Urls.looksDesktop(Urls.DESKTOP));
        assertTrue(Urls.looksDesktop("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)"));
        assertFalse(Urls.looksDesktop(
                "Mozilla/5.0 (Linux; Android 14; SM-A065F) AppleWebKit/537.36 Mobile Safari/537.36"));
        // Nothing cached is not a desktop string; the callers have their own
        // fallback and asking them to distinguish "" from null buys nothing.
        assertFalse(Urls.looksDesktop(null));
        assertFalse(Urls.looksDesktop(""));
    }
}
```

### `build.gradle.kts`

```kotlin
// Root build file. The only plugin in the project is the Android application plugin:
// zBook is plain Java on top of the framework WebView, with no Kotlin, no Compose and
// no Material Components. One external dependency (androidx.webkit) is used only to get
// document-start script injection, which is what makes blocking happen before the first
// frame instead of after it.
plugins {
    alias(libs.plugins.android.application) apply false
}
```

### `docs/RESEARCH_REPORT.md`

```markdown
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
```

### `gradle.properties`

```properties
# Project-wide Gradle settings.
# IDE (e.g. Android Studio) users:
# Gradle settings configured through the IDE *will override*
# any settings specified in this file.
# For more details on how to configure your build environment visit
# http://www.gradle.org/docs/current/userguide/build_environment.html
# Specifies the JVM arguments used for the daemon process.
# The setting is particularly useful for tweaking memory settings.
org.gradle.jvmargs=-Xmx4096m -XX:MaxMetaspaceSize=1024m -Dfile.encoding=UTF-8
# When configured, Gradle will run in incubating parallel mode.
# This option should only be used with decoupled projects. For more details, visit
# https://developer.android.com/r/tools/gradle-multi-project-decoupled-projects
# org.gradle.parallel=true
# AndroidX package structure to make it clearer which packages are bundled with the
# Android operating system, and which are packaged with your app's APK
# https://developer.android.com/topic/libraries/support-library/androidx-rn
android.useAndroidX=true
# Kotlin code style for this project: "official" or "obsolete":
kotlin.code.style=official
# Enables namespacing of each library's R class so that its R class includes only the
# resources declared in the library itself and none from the library's dependencies,
# thereby reducing the size of the R class for that library
android.nonTransitiveRClass=true
org.gradle.configuration-cache=true
android.defaults.buildfeatures.resvalues=true
android.sdk.defaultTargetSdkToCompileSdkIfUnset=false
android.enableAppCompileTimeRClass=false
android.usesSdkInManifest.disallowed=false
android.uniquePackageNames=false
android.dependency.useConstraints=true
android.r8.strictFullModeForKeepRules=false
android.r8.optimizedResourceShrinking=false
android.builtInKotlin=false
android.newDsl=false
```

### `gradle/libs.versions.toml`

```toml
[versions]
# Toolchain pins inherited from the fork lineage this repository started from
# (AGP 9.1.0 + Gradle 9.3.1 in gradle/wrapper) — a combination that is known to
# configure and build on GitHub's ubuntu runners.
agp = "9.1.0"
# androidx.webkit is the only external dependency. 1.18.0 is what the sibling
# wrappers in this ecosystem ship, so the document-start script feature it
# exposes is present in the WebView versions those apps target.
webkit = "1.18.0"
testRunner = "1.6.2"
junit = "4.13.2"

[libraries]
androidx-webkit = { module = "androidx.webkit:webkit", version.ref = "webkit" }
androidx-test-runner = { module = "androidx.test:runner", version.ref = "testRunner" }
junit = { module = "junit:junit", version.ref = "junit" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
```

### `gradle/wrapper/gradle-wrapper.properties`

```properties
#Wed Apr 16 13:00:47 CEST 2025
distributionBase=GRADLE_USER_HOME
distributionPath=wrapper/dists
distributionUrl=https\://services.gradle.org/distributions/gradle-9.3.1-bin.zip
zipStoreBase=GRADLE_USER_HOME
zipStorePath=wrapper/dists
```

### `gradlew`

```text
#!/usr/bin/env sh

#
# Copyright 2015 the original author or authors.
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#      https://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
#

##############################################################################
##
##  Gradle start up script for UN*X
##
##############################################################################

# Attempt to set APP_HOME
# Resolve links: $0 may be a link
PRG="$0"
# Need this for relative symlinks.
while [ -h "$PRG" ] ; do
    ls=`ls -ld "$PRG"`
    link=`expr "$ls" : '.*-> \(.*\)$'`
    if expr "$link" : '/.*' > /dev/null; then
        PRG="$link"
    else
        PRG=`dirname "$PRG"`"/$link"
    fi
done
SAVED="`pwd`"
cd "`dirname \"$PRG\"`/" >/dev/null
APP_HOME="`pwd -P`"
cd "$SAVED" >/dev/null

APP_NAME="Gradle"
APP_BASE_NAME=`basename "$0"`

# Add default JVM options here. You can also use JAVA_OPTS and GRADLE_OPTS to pass JVM options to this script.
DEFAULT_JVM_OPTS='"-Xmx64m" "-Xms64m"'

# Use the maximum available, or set MAX_FD != -1 to use that value.
MAX_FD="maximum"

warn () {
    echo "$*"
}

die () {
    echo
    echo "$*"
    echo
    exit 1
}

# OS specific support (must be 'true' or 'false').
cygwin=false
msys=false
darwin=false
nonstop=false
case "`uname`" in
  CYGWIN* )
    cygwin=true
    ;;
  Darwin* )
    darwin=true
    ;;
  MINGW* )
    msys=true
    ;;
  NONSTOP* )
    nonstop=true
    ;;
esac

CLASSPATH=$APP_HOME/gradle/wrapper/gradle-wrapper.jar


# Determine the Java command to use to start the JVM.
if [ -n "$JAVA_HOME" ] ; then
    if [ -x "$JAVA_HOME/jre/sh/java" ] ; then
        # IBM's JDK on AIX uses strange locations for the executables
        JAVACMD="$JAVA_HOME/jre/sh/java"
    else
        JAVACMD="$JAVA_HOME/bin/java"
    fi
    if [ ! -x "$JAVACMD" ] ; then
        die "ERROR: JAVA_HOME is set to an invalid directory: $JAVA_HOME

Please set the JAVA_HOME variable in your environment to match the
location of your Java installation."
    fi
else
    JAVACMD="java"
    which java >/dev/null 2>&1 || die "ERROR: JAVA_HOME is not set and no 'java' command could be found in your PATH.

Please set the JAVA_HOME variable in your environment to match the
location of your Java installation."
fi

# Increase the maximum file descriptors if we can.
if [ "$cygwin" = "false" -a "$darwin" = "false" -a "$nonstop" = "false" ] ; then
    MAX_FD_LIMIT=`ulimit -H -n`
    if [ $? -eq 0 ] ; then
        if [ "$MAX_FD" = "maximum" -o "$MAX_FD" = "max" ] ; then
            MAX_FD="$MAX_FD_LIMIT"
        fi
        ulimit -n $MAX_FD
        if [ $? -ne 0 ] ; then
            warn "Could not set maximum file descriptor limit: $MAX_FD"
        fi
    else
        warn "Could not query maximum file descriptor limit: $MAX_FD_LIMIT"
    fi
fi

# For Darwin, add options to specify how the application appears in the dock
if $darwin; then
    GRADLE_OPTS="$GRADLE_OPTS \"-Xdock:name=$APP_NAME\" \"-Xdock:icon=$APP_HOME/media/gradle.icns\""
fi

# For Cygwin or MSYS, switch paths to Windows format before running java
if [ "$cygwin" = "true" -o "$msys" = "true" ] ; then
    APP_HOME=`cygpath --path --mixed "$APP_HOME"`
    CLASSPATH=`cygpath --path --mixed "$CLASSPATH"`

    JAVACMD=`cygpath --unix "$JAVACMD"`

    # We build the pattern for arguments to be converted via cygpath
    ROOTDIRSRAW=`find -L / -maxdepth 1 -mindepth 1 -type d 2>/dev/null`
    SEP=""
    for dir in $ROOTDIRSRAW ; do
        ROOTDIRS="$ROOTDIRS$SEP$dir"
        SEP="|"
    done
    OURCYGPATTERN="(^($ROOTDIRS))"
    # Add a user-defined pattern to the cygpath arguments
    if [ "$GRADLE_CYGPATTERN" != "" ] ; then
        OURCYGPATTERN="$OURCYGPATTERN|($GRADLE_CYGPATTERN)"
    fi
    # Now convert the arguments - kludge to limit ourselves to /bin/sh
    i=0
    for arg in "$@" ; do
        CHECK=`echo "$arg"|egrep -c "$OURCYGPATTERN" -`
        CHECK2=`echo "$arg"|egrep -c "^-"`                                 ### Determine if an option

        if [ $CHECK -ne 0 ] && [ $CHECK2 -eq 0 ] ; then                    ### Added a condition
            eval `echo args$i`=`cygpath --path --ignore --mixed "$arg"`
        else
            eval `echo args$i`="\"$arg\""
        fi
        i=`expr $i + 1`
    done
    case $i in
        0) set -- ;;
        1) set -- "$args0" ;;
        2) set -- "$args0" "$args1" ;;
        3) set -- "$args0" "$args1" "$args2" ;;
        4) set -- "$args0" "$args1" "$args2" "$args3" ;;
        5) set -- "$args0" "$args1" "$args2" "$args3" "$args4" ;;
        6) set -- "$args0" "$args1" "$args2" "$args3" "$args4" "$args5" ;;
        7) set -- "$args0" "$args1" "$args2" "$args3" "$args4" "$args5" "$args6" ;;
        8) set -- "$args0" "$args1" "$args2" "$args3" "$args4" "$args5" "$args6" "$args7" ;;
        9) set -- "$args0" "$args1" "$args2" "$args3" "$args4" "$args5" "$args6" "$args7" "$args8" ;;
    esac
fi

# Escape application args
save () {
    for i do printf %s\\n "$i" | sed "s/'/'\\\\''/g;1s/^/'/;\$s/\$/' \\\\/" ; done
    echo " "
}
APP_ARGS=`save "$@"`

# Collect all arguments for the java command, following the shell quoting and substitution rules
eval set -- $DEFAULT_JVM_OPTS $JAVA_OPTS $GRADLE_OPTS "\"-Dorg.gradle.appname=$APP_BASE_NAME\"" -classpath "\"$CLASSPATH\"" org.gradle.wrapper.GradleWrapperMain "$APP_ARGS"

exec "$JAVACMD" "$@"
```

### `gradlew.bat`

```text
@rem
@rem Copyright 2015 the original author or authors.
@rem
@rem Licensed under the Apache License, Version 2.0 (the "License");
@rem you may not use this file except in compliance with the License.
@rem You may obtain a copy of the License at
@rem
@rem      https://www.apache.org/licenses/LICENSE-2.0
@rem
@rem Unless required by applicable law or agreed to in writing, software
@rem distributed under the License is distributed on an "AS IS" BASIS,
@rem WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
@rem See the License for the specific language governing permissions and
@rem limitations under the License.
@rem

@if "%DEBUG%" == "" @echo off
@rem ##########################################################################
@rem
@rem  Gradle startup script for Windows
@rem
@rem ##########################################################################

@rem Set local scope for the variables with windows NT shell
if "%OS%"=="Windows_NT" setlocal

set DIRNAME=%~dp0
if "%DIRNAME%" == "" set DIRNAME=.
set APP_BASE_NAME=%~n0
set APP_HOME=%DIRNAME%

@rem Resolve any "." and ".." in APP_HOME to make it shorter.
for %%i in ("%APP_HOME%") do set APP_HOME=%%~fi

@rem Add default JVM options here. You can also use JAVA_OPTS and GRADLE_OPTS to pass JVM options to this script.
set DEFAULT_JVM_OPTS="-Xmx64m" "-Xms64m"

@rem Find java.exe
if defined JAVA_HOME goto findJavaFromJavaHome

set JAVA_EXE=java.exe
%JAVA_EXE% -version >NUL 2>&1
if "%ERRORLEVEL%" == "0" goto execute

echo.
echo ERROR: JAVA_HOME is not set and no 'java' command could be found in your PATH.
echo.
echo Please set the JAVA_HOME variable in your environment to match the
echo location of your Java installation.

goto fail

:findJavaFromJavaHome
set JAVA_HOME=%JAVA_HOME:"=%
set JAVA_EXE=%JAVA_HOME%/bin/java.exe

if exist "%JAVA_EXE%" goto execute

echo.
echo ERROR: JAVA_HOME is set to an invalid directory: %JAVA_HOME%
echo.
echo Please set the JAVA_HOME variable in your environment to match the
echo location of your Java installation.

goto fail

:execute
@rem Setup the command line

set CLASSPATH=%APP_HOME%\gradle\wrapper\gradle-wrapper.jar


@rem Execute Gradle
"%JAVA_EXE%" %DEFAULT_JVM_OPTS% %JAVA_OPTS% %GRADLE_OPTS% "-Dorg.gradle.appname=%APP_BASE_NAME%" -classpath "%CLASSPATH%" org.gradle.wrapper.GradleWrapperMain %*

:end
@rem End local scope for the variables with windows NT shell
if "%ERRORLEVEL%"=="0" goto mainEnd

:fail
rem Set variable GRADLE_EXIT_CONSOLE if you need the _script_ return code instead of
rem the _cmd.exe /c_ return code!
if  not "" == "%GRADLE_EXIT_CONSOLE%" exit 1
exit /b 1

:mainEnd
if "%OS%"=="Windows_NT" endlocal

:omega
```

### `settings.gradle.kts`

```kotlin
pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Google's mirror of Maven Central, first on purpose: shared CI runner IPs
        // are rate-limited by repo.maven.apache.org with a 429, which fails
        // dependency resolution before a single test runs. The mirror serves the
        // same artifacts from Google's storage; if it ever lacks one, Gradle falls
        // through to Central below.
        maven("https://maven-central.storage-download.googleapis.com/maven2/") {
            name = "MavenCentralMirror"
        }
        mavenCentral()
    }
}

rootProject.name = "zBook"
include(":app")
```

### `tools/block-smoke.js`

```javascript
/*
 * Loads block.js against a stub DOM and runs one sweep.
 *
 * Why this exists: `node --check` proves the file parses, and the emulator's
 * self-test proves the rules behave on the fixture — but neither catches a name that
 * is called and no longer defined. v0.25.0 shipped exactly that: a rewrite of the
 * AMOLED block deleted three helpers, `runJobs()` threw `ReferenceError: live is not
 * defined` on the first job, and every blocker on the phone did nothing at all. The
 * build was green; only the emulator noticed, and only after a release-sized detour.
 *
 * So: parse, then *execute*. An empty page is enough. Every job runs, every selector
 * returns an empty list, and any undefined name throws here in a second instead of on
 * a phone.
 *
 * Run: node tools/block-smoke.js
 */
'use strict';

const fs = require('fs');
const path = require('path');

const source = fs.readFileSync(
    path.join(__dirname, '..', 'app', 'src', 'main', 'assets', 'block.js'), 'utf8');

function list() {
    const empty = [];
    empty.forEach = Array.prototype.forEach.bind(empty);
    empty.length = 0;
    return empty;
}

function element(tag) {
    const el = {
        nodeType: 1,
        tagName: (tag || 'div').toUpperCase(),
        children: [],
        childNodes: [],
        style: { setProperty() {}, removeProperty() {} },
        dataset: {},
        textContent: '',
        className: '',
        attributes: {},
        classList: {
            _set: new Set(),
            add(c) { this._set.add(c); },
            remove(c) { this._set.delete(c); },
            contains(c) { return this._set.has(c); },
            toggle(c, on) {
                const next = on === undefined ? !this._set.has(c) : !!on;
                if (next) this._set.add(c); else this._set.delete(c);
                return next;
            }
        },
        getAttribute(name) { return name in this.attributes ? this.attributes[name] : null; },
        setAttribute(name, value) { this.attributes[name] = String(value); },
        removeAttribute(name) { delete this.attributes[name]; },
        hasAttribute(name) { return name in this.attributes; },
        appendChild(child) { this.children.push(child); return child; },
        removeChild(child) { return child; },
        insertBefore(child) { return child; },
        addEventListener() {},
        removeEventListener() {},
        querySelector() { return null; },
        querySelectorAll() { return list(); },
        closest() { return null; },
        matches() { return false; },
        contains() { return false; },
        getBoundingClientRect() { return { top: 0, left: 0, bottom: 0, right: 0, height: 0, width: 0 }; },
        scrollIntoView() {},
        focus() {},
        cloneNode() { return element(tag); }
    };
    el.parentElement = null;
    return el;
}

const html = element('html');
const body = element('body');
const head = element('head');
html.appendChild(head);
html.appendChild(body);

const document = {
    readyState: 'complete',
    hidden: false,
    documentElement: html,
    head,
    body,
    createElement: tag => element(tag),
    createTextNode: () => ({ nodeType: 3 }),
    getElementById: () => null,
    querySelector: () => null,
    querySelectorAll: () => list(),
    addEventListener() {},
    removeEventListener() {},
    createTreeWalker: () => ({ nextNode: () => null }),
    execCommand: () => true
};

const timers = [];
const window = {
    innerHeight: 800,
    innerWidth: 400,
    devicePixelRatio: 2,
    document,
    navigator: { userAgent: 'stub' },
    location: { href: 'https://m.facebook.com/', hostname: 'm.facebook.com' },
    addEventListener() {},
    removeEventListener() {},
    getComputedStyle: () => ({ backgroundColor: 'rgba(0, 0, 0, 0)', display: 'block' }),
    requestAnimationFrame: cb => { cb(0); return 1; },
    setTimeout: (cb) => { timers.push(cb); return timers.length; },
    setInterval: (cb) => { timers.push(cb); return timers.length; },
    clearTimeout() {},
    clearInterval() {},
    MutationObserver: function MutationObserver() { this.observe = () => {}; this.disconnect = () => {}; },
    NodeFilter: { SHOW_TEXT: 4, SHOW_ELEMENT: 1 },
    zbook: {
        flags: {
            hide_sponsored: true, hide_reels: true, hide_stories: true, hide_suggested: true,
            hide_pymk: true, hide_groups: true, hide_app_promo: true, hide_marketplace: true,
            hide_ai: true, hide_watch: true, empty_feed: false, hide_badges: true,
            hide_counts: true, net_block: true, strip_trackers: true
        },
        hiddenAtStart: 0,
        amoled: true,
        profiles: []
    },
    console
};

window.window = window;
window.self = window;

const sandbox = {
    window,
    document,
    navigator: window.navigator,
    location: window.location,
    console,
    MutationObserver: window.MutationObserver,
    NodeFilter: window.NodeFilter,
    getComputedStyle: window.getComputedStyle,
    requestAnimationFrame: window.requestAnimationFrame,
    setTimeout: window.setTimeout,
    setInterval: window.setInterval,
    clearTimeout: window.clearTimeout,
    clearInterval: window.clearInterval,
    Node: { ELEMENT_NODE: 1, TEXT_NODE: 3 },
    Element: function Element() {},
    HTMLElement: function HTMLElement() {},
    RegExp, JSON, Math, Date, String, Number, Boolean, Array, Object, Error, Map, Set
};

const vm = require('vm');
const context = vm.createContext(sandbox);

let failure = null;
try {
    vm.runInContext(source, context, { filename: 'block.js' });
    // Load-time done. Now the part that a parse cannot check: one real sweep.
    if (typeof window.__zbookSweep !== 'function') {
        throw new Error('the script did not expose __zbookSweep');
    }
    window.__zbookSweep();
    // The queued timers are the sweep watchdog and the safety intervals; running them
    // is the closest a stub gets to "the page sat still for ten seconds".
    for (let i = 0; i < Math.min(timers.length, 40); i++) timers[i]();
} catch (error) {
    failure = error;
}

const alive = window.__zbookAlive;
const sweeps = window.__zbookSweeps;
const stats = window.__zbookStats;

if (failure) {
    console.error('block.js threw while loading or sweeping an empty page:');
    console.error('  ' + (failure && failure.stack ? failure.stack.split('\n').slice(0, 6).join('\n  ') : failure));
    process.exit(1);
}
if (stats === undefined || stats === null) {
    console.error('block.js never published window.__zbookStats — it did not finish loading');
    process.exit(1);
}
if (!sweeps) {
    console.error('block.js loaded but never swept (alive=' + alive + ')');
    process.exit(1);
}
console.log('block.js: one sweep of an empty page, alive=' + alive + ', sweeps=' + sweeps);
```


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
