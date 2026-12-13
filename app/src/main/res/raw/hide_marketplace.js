/*
 * Removes Marketplace recommendations that appear inside the feed.
 *
 * Marketplace cards are ordinary feed cards, so they are identified by the
 * Marketplace item link they contain. Only cards inside the feed container are
 * touched; the dedicated /marketplace/ pages keep working.
 */
(function () {
    if (window.__nobookMarketplaceHidden) return;
    window.__nobookMarketplaceHidden = true;

    var MARKETPLACE_LINK = /\/marketplace\/items\/[0-9]+/i;
    var FEED_SELECTORS = [
        'div[data-mcomponent="MContainer"]',
        'div[role="main"]'
    ];

    function cardOf(node) {
        var el = node;
        for (var depth = 0; el && el !== document.body && depth < 12; depth++, el = el.parentElement) {
            var role = el.getAttribute && el.getAttribute('role');
            if (role === 'article' || role === 'listitem') return el;
        }
        return null;
    }

    function hide() {
        var links = document.querySelectorAll('a[href*="/marketplace/items/"]');
        for (var i = 0; i < links.length; i++) {
            var card = cardOf(links[i]);
            if (!card || card.getAttribute('data-nobook-hidden')) continue;
            if (!card.closest(FEED_SELECTORS.join(','))) continue;
            card.style.display = 'none';
            card.setAttribute('data-nobook-hidden', 'marketplace');
        }
    }

    hide();
    if (window.MutationObserver) {
        new MutationObserver(hide).observe(document.documentElement || document.body, {
            childList: true,
            subtree: true
        });
    }
})();
