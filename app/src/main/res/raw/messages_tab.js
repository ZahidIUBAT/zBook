/*
 * Makes Messenger reachable from the mobile feed.
 *
 * The mobile layout's Messages tab loads messenger.com inside a mobile WebView,
 * which Facebook answers with "mobile browser can't use Messenger". The tab is
 * therefore redirected to the desktop Messages inbox, which the app renders in
 * its own activity. A small "Calls" pill is added as a shortcut to the same
 * place, because call controls only exist on the desktop layout.
 */
(function () {
    if (window.__nobookMessagesHooked) return;
    window.__nobookMessagesHooked = true;

    var MESSAGES_URL = 'https://www.facebook.com/messages/';
    var BUTTON_ID = 'nobook-calls-button';

    function isMessagesPage() {
        var href = (window.location && window.location.href) || '';
        return /\/messages(?:\/|$|\?)/.test(href) || /(^|\.)messenger\.com|m\.me/.test(href);
    }

    function goToMessages(event) {
        if (event) {
            event.preventDefault();
            event.stopPropagation();
        }
        window.location.href = MESSAGES_URL;
    }

    // Intercept the mobile navbar's Messages tab (aria-label "Messages", or the
    // chat glyph U+F0388) before it navigates to messenger.com.
    document.addEventListener('click', function (event) {
        var node = event.target;
        var depth = 0;
        while (node && node !== document.body && depth < 10) {
            var label = node.getAttribute ? node.getAttribute('aria-label') || '' : '';
            if (/^messages\b/i.test(label.trim())) {
                goToMessages(event);
                return;
            }
            var glyph = node.textContent || '';
            if (glyph.length <= 2 && /\uF0388/.test(glyph)) {
                goToMessages(event);
                return;
            }
            node = node.parentElement;
            depth++;
        }
    }, true);

    function installButton() {
        if (document.getElementById(BUTTON_ID)) return;
        if (isMessagesPage()) return;
        // The desktop layout already exposes Messenger in its own navigation.
        if (typeof window.isDesktopMode === 'function' && window.isDesktopMode()) return;
        var root = document.body || document.documentElement;
        if (!root) return;

        var button = document.createElement('button');
        button.id = BUTTON_ID;
        button.type = 'button';
        button.setAttribute('aria-label', 'Calls');
        button.textContent = 'Calls';
        button.style.cssText = [
            'position:fixed',
            'right:16px',
            'bottom:16px',
            'z-index:2147483646',
            'border:0',
            'border-radius:999px',
            'padding:10px 16px',
            'font:600 13px/1 -apple-system,"Segoe UI",Roboto,sans-serif',
            'letter-spacing:.2px',
            'color:#ffffff',
            'background:#0084ff',
            'cursor:pointer',
            'box-shadow:0 2px 10px rgba(0,0,0,.28)'
        ].join(';');
        button.addEventListener('click', goToMessages);
        root.appendChild(button);
    }

    installButton();
    if (window.MutationObserver) {
        new MutationObserver(installButton).observe(document.documentElement || document.body, {
            childList: true,
            subtree: true
        });
    }
})();
