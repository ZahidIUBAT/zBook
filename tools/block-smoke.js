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
