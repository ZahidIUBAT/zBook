package com.ycngmn.nobook.utils

import androidx.annotation.RawRes

data class Script(
    val isEnabled: Boolean,
    @param:RawRes val resourceId: Int,
    val scriptTitle: String
)

/**
 * Concatenates the enabled scripts into one blob evaluated in the page.
 *
 * Scripts used to be downloaded from upstream's GitHub raw directory. Upstream
 * Nobook was archived in 2026, so that URL is frozen: every script added here
 * would be silently ignored in favour of whatever upstream last shipped, and a
 * failed fetch would fall back to those same stale bundled copies. Bundling
 * keeps the JavaScript that runs in the page and the JavaScript compiled into
 * the APK in lockstep, and removes a network round-trip on first load.
 *
 * [fallbackContent] stays as a seam for tests and future local overrides.
 */
suspend fun fetchScripts(
    scripts: List<Script>,
    fallbackContent: (Int) -> String
): String = buildString {
    scripts.filter { it.isEnabled }.forEach { script ->
        append(fallbackContent(script.resourceId))
    }
}
