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
