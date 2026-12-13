/*
 * Hides feed cards that Facebook labels as AI-generated.
 *
 * Facebook marks synthetic media with an "AI info" affordance rather than a
 * stable class name, so the marker is looked up through the accessibility label
 * and the card is removed only when that marker sits inside the same feed item.
 * The rule is deliberately conservative: a card without a marker is left alone.
 */
(function () {
    if (window.__nobookAiPostsHidden) return;
    window.__nobookAiPostsHidden = true;

    var AI_LABEL = /^(?:ai|ai-generated|ai generated|ai info|generated with ai)\b/i;
    var HINT = 'nobook-ai-hint';

    function isAiLabel(value) {
        return typeof value === 'string' && AI_LABEL.test(value.trim());
    }

    function cardOf(node) {
        var el = node;
        for (var depth = 0; el && el !== document.body && depth < 12; depth++, el = el.parentElement) {
            var role = el.getAttribute && el.getAttribute('role');
            if (role === 'article' || role === 'listitem' || role === 'region') return el;
        }
        return null;
    }

    function hide() {
        var marked = document.querySelectorAll('[aria-label]');
        for (var i = 0; i < marked.length; i++) {
            var el = marked[i];
            if (!isAiLabel(el.getAttribute('aria-label'))) continue;
            var card = cardOf(el);
            if (!card || card.id === HINT) continue;
            card.style.display = 'none';
            card.setAttribute('data-nobook-hidden', 'ai');
        }
    }

    function run() {
        hide();
    }

    run();
    if (window.MutationObserver) {
        new MutationObserver(run).observe(document.documentElement || document.body, {
            childList: true,
            subtree: true
        });
    }
})();
