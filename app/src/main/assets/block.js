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

  // ------------------------------------------------------------------ helpers

  var HIDDEN = 'zbook-hidden';
  var style = document.createElement('style');
  style.id = 'zbook-style';
  style.textContent =
    '.' + HIDDEN + '{display:none !important;}\n' +
    'html.zbook-zoom *{-webkit-user-select:text;}\n';
  (document.head || ROOT).appendChild(style);

  function each(root, selector, fn) {
    var nodes = root.querySelectorAll(selector);
    for (var i = 0; i < nodes.length; i++) fn(nodes[i]);
  }

  function hide(node) {
    if (!node || node.nodeType !== 1) return false;
    if (node.classList && node.classList.contains(HIDDEN)) return false;
    if (node.classList) node.classList.add(HIDDEN);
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

  function normalise(text) {
    // Strip the trailing "·   Sponsored"-style decorations and PUA glyphs.
    return (text || '')
      .replace(/[\u00b7\u2022\u30fb\u2027]/g, ' ')
      .replace(/[\uE000-\uF8FF]/g, '')
      .replace(/\s+/g, ' ')
      .trim()
      .toLowerCase();
  }

  function isAdLabel(text) {
    var t = normalise(text);
    if (!t || t.length > 48) return false;
    if (SPONSORED.indexOf(t) !== -1) return true;
    for (var i = 0; i < PAID.length; i++) {
      if (t.indexOf(PAID[i]) === 0) return true;
    }
    // Obfuscated "S·p·o·n·s·o·r·e·d" letter splitting.
    if (t.replace(/[^a-z]/g, '') === 'sponsored') return true;
    return false;
  }

  // ------------------------------------------------------------------ features

  function hideSponsored() {
    // 1. Structural ad unit: profile name + story message + call-to-action. This
    //    is language independent, which is why it is checked first.
    each(document, '[data-ad-rendering-role="profile_name"]', function (node) {
      var post = postOf(node) || cardOf(node, 10);
      if (!post) return;
      if (post.querySelector('[data-ad-rendering-role="story_message"]') &&
          post.querySelector('[data-ad-rendering-role^="cta-"]')) {
        hide(post);
      }
    });

    // 2. The explicit label link Facebook has shipped for years.
    each(document, 'a[aria-label="Sponsored"], a[aria-label="Sponsorisé"]', function (node) {
      hide(postOf(node) || cardOf(node, 10));
    });

    // 3. Any short text node that reads as an ad label.
    each(document, 'span, div', function (node) {
      if (node.children.length > 2) return;
      if (!isAdLabel(textOf(node))) return;
      var post = postOf(node);
      if (post) hide(post);
    });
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

    // The Reels and Watch tabs.
    each(document, 'a[href*="/reel"], a[href*="/watch"], [role="tab"]', function (node) {
      var label = normalise(node.getAttribute('aria-label') || textOf(node));
      if (label === 'reels' || label === 'reel' || label === 'watch' || label === 'video') {
        hide(node.closest('[role="tab"]') || node);
      }
    });

    // On the reel viewer itself, go back to the feed instead of scrolling reels.
    if (/^\/(reel|reels)\b/.test(location.pathname)) {
      if (!window.__zbookReelBounced) {
        window.__zbookReelBounced = true;
        if (history.length > 1) history.back();
        else location.replace('/');
      }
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
    var MARKERS = ['ai info', 'made with ai', 'ai-generated', 'imagined with ai', 'ai generated'];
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

  function sweep() {
    if (pending) return;
    if (Date.now() - lastRun < MIN_GAP) return;
    lastRun = Date.now();
    pending = true;
    var run = function () {
      pending = false;
      var jobs = [
        [F.hide_sponsored, hideSponsored],
        [F.hide_reels, hideReels],
        [F.hide_stories, hideStories],
        [F.hide_suggested, hideSuggested],
        [F.hide_pymk, hidePeopleYouMayKnow],
        [F.hide_groups, hideGroups],
        [F.hide_marketplace, hideMarketplace],
        [F.hide_ai, hideAi],
        [F.hide_watch, hideWatchTab],
        [F.hide_badges, hideBadges],
        [F.hide_counts, hideCounts],
        [F.empty_feed, emptyFeed]
      ];
      for (var i = 0; i < jobs.length; i++) {
        if (!jobs[i][0]) continue;
        try {
          jobs[i][1]();
        } catch (e) {
          // One broken feature must not stop the others.
          if (window.console && console.debug) console.debug('zBook: ' + i, e);
        }
      }
    };
    if (window.requestAnimationFrame) requestAnimationFrame(run);
    else setTimeout(run, 16);
  }

  window.__zbookSweep = sweep;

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
  // The app's long-press menu needs to know which picture is under the finger.
  // Facebook's hit test reports "an image inside a link" without saying which
  // image, and only the DOM can answer it — so ask here, where the page is.
  // Returns an absolute URL, or '' when there is nothing to offer.
  window.__zbookImageAt = function (x, y) {
    try {
      var start = document.elementFromPoint(x, y);
      var el = start;
      while (el && el.tagName !== 'IMG' && el.tagName !== 'VIDEO') el = el.parentElement;
      if (el) return el.currentSrc || el.src || '';
      // No replaced element: a cover photo is often a CSS background image.
      el = start;
      while (el && el !== document.documentElement) {
        var bg = window.getComputedStyle(el).backgroundImage;
        if (bg && bg.indexOf('url(') === 0) {
          var url = bg.slice(4, bg.length - 1);
          url = url.split('"').join('').split("'").join('');
          if (url) return url;
        }
        el = el.parentElement;
      }
    } catch (e) {
      // Nothing to offer; the menu simply omits the image actions.
    }
    return '';
  };

  function start() {
    if (running) return;
    running = true;
    if (F.strip_trackers) {
      try { installLinkHygiene(); } catch (e) { /* ignore */ }
    }
    try {
      var observer = new MutationObserver(function () {
        // A hidden page has nothing to hide: the sweep would walk the whole DOM
        // for a feed nobody is looking at.
        if (document.hidden) return;
        sweep();
      });
      observer.observe(ROOT, { childList: true, subtree: true });
    } catch (e) { /* no observer: the interval below still runs */ }

    // A slow safety net: Facebook occasionally replaces whole subtrees without
    // firing a mutation the observer sees (and it covers the observer failing).
    // Skipped while the page is hidden — a timer that wakes the renderer every
    // 1.5 s in the background is pure battery on a phone that is in a pocket.
    setInterval(function () {
      if (!document.hidden) sweep();
    }, 1500);

    // Coming back to a page that changed while it was hidden: one sweep, now.
    document.addEventListener('visibilitychange', function () {
      if (!document.hidden) sweep();
    });

    sweep();
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', start, { once: true });
    // Do not wait for the document to finish before the first pass: the ad rows
    // are usually in the first chunk of markup.
    sweep();
    start();
  } else {
    start();
  }
})();
