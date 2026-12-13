package com.ycngmn.nobook.utils

import android.content.res.Resources
import com.ycngmn.nobook.R

/**
 * Applies a curated subset of Brave's adblock lists at the network layer.
 *
 * This complements the DOM-based [adblock.js] script: the script hides sponsored
 * posts after Facebook renders them, while this rejects the underlying ad and
 * tracker requests before they load. It only ever rejects more; it never rejects
 * the main Facebook document, so ordinary browsing keeps working.
 *
 * The bundled list intentionally contains network rules only. Cosmetic (`##`),
 * CSS (`#$#`), scriptlet (`#%#`) and regex rules are skipped because a
 * Facebook-only WebView has no need for them and skipping them keeps the parser
 * small, predictable and safe.
 */
object BraveBlockList {

    private data class Rule(val host: String, val pathPrefix: String?)

    @Volatile private var blocked: List<Rule> = emptyList()
    @Volatile private var allowed: List<Rule> = emptyList()
    @Volatile private var enabled = true

    fun setEnabled(value: Boolean) {
        enabled = value
    }

    fun isLoaded(): Boolean = blocked.isNotEmpty() || allowed.isNotEmpty()

    /** Synchronous bootstrap from the bundled resource so blocking works on first load. */
    fun loadInitial(resources: Resources) {
        if (isLoaded()) return
        runCatching { parse(readRaw(resources, R.raw.brave_blocklist)) }
            .onSuccess { (b, a) -> blocked = b; allowed = a }
    }

    fun isBlocked(url: String, isMainFrame: Boolean = false): Boolean {
        if (!enabled || !isLoaded()) return false
        val host = hostOf(url)
        val path = pathOf(url)
        // Never risk breaking the document that carries the app itself.
        if (isMainFrame && isFacebookish(host)) return false
        if (allowed.any { it.matches(host, path) }) return false
        return blocked.any { rule ->
            if (!rule.matches(host, path)) return@any false
            // Whole-domain blocks of first-party Facebook hosts are skipped: a
            // bundled list could otherwise remove Facebook's own assets.
            if (rule.pathPrefix == null && isFacebookish(host)) return@any false
            true
        }
    }

    private fun readRaw(resources: Resources, resId: Int): String =
        resources.openRawResource(resId).bufferedReader().use { it.readText() }

    private fun Rule.matches(host: String, path: String): Boolean {
        if (host != this.host && !host.endsWith(".${this.host}")) return false
        if (pathPrefix == null) return true
        return path.startsWith(pathPrefix)
    }

    private fun parse(text: String): Pair<List<Rule>, List<Rule>> {
        val blocked = mutableListOf<Rule>()
        val allowed = mutableListOf<Rule>()
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("!") || line.startsWith("[")) return@forEach
            // Skip cosmetic / scriptlet / CSS-injection rules.
            if (line.startsWith("#") || line.contains("##")) return@forEach

            val isException = line.startsWith("@@")
            val body = if (isException) line.removePrefix("@@") else line

            // Ignore site-specific rules ($domain=...); this app is Facebook-only
            // and applying another site's allow/deny here would misfire.
            val optionStart = body.indexOf('$')
            if (optionStart >= 0) {
                if (body.substring(optionStart + 1).contains("domain")) return@forEach
                buildRule(body.substring(0, optionStart))?.let {
                    (if (isException) allowed else blocked).add(it)
                }
                return@forEach
            }
            buildRule(body)?.let { (if (isException) allowed else blocked).add(it) }
        }
        return blocked to allowed
    }

    private fun buildRule(pattern: String): Rule? {
        // Inline regex rules (e.g. /ads/) can't be matched by host; skip.
        if (pattern.startsWith("/") && pattern.endsWith("/")) return null

        var value = pattern
        var separatorPath: String? = null
        if (value.startsWith("||")) {
            value = value.removePrefix("||")
            val cut = value.indexOf('^')
            if (cut >= 0) {
                val path = value.substring(cut + 1)
                separatorPath = if (path.isEmpty()) "/" else "/$path"
                value = value.substring(0, cut)
            }
        } else if (value.startsWith("|")) {
            value = value.removePrefix("|")
            value = value.removePrefix("https://").removePrefix("http://").removePrefix("//")
        } else if (value.startsWith("*.")) {
            value = value.removePrefix("*.")
        }

        val slash = value.indexOf('/')
        val host = if (slash >= 0) value.substring(0, slash) else value
        val pathPrefix = if (slash >= 0) value.substring(slash) else separatorPath
        if (host.isEmpty()) return null
        return Rule(host.trimEnd('^', '*', '.'), pathPrefix)
    }

    private fun hostOf(url: String): String = splitUrl(url).first

    private fun pathOf(url: String): String = splitUrl(url).second

    /** Splits an absolute URL into (host without port, path starting with "/"). */
    private fun splitUrl(url: String): Pair<String, String> {
        var rest = url.trim()
        if (rest.startsWith("//")) rest = "http:$rest"
        val afterScheme = if (rest.contains("://")) rest.substringAfter("://") else rest
        val slash = afterScheme.indexOf('/')
        val authority = if (slash >= 0) afterScheme.substring(0, slash) else afterScheme
        val host = if (authority.contains("@")) authority.substringAfter("@") else authority
        val hostOnly = if (host.contains(":")) host.substringBefore(":") else host
        return hostOnly to if (slash >= 0) afterScheme.substring(slash) else "/"
    }

    private fun isFacebookish(host: String): Boolean =
        host.endsWith("facebook.com") ||
            host.endsWith("messenger.com") ||
            host.endsWith("fbcdn.net") ||
            host.endsWith("fbsbx.com") ||
            host.endsWith("facebook.net") ||
            host.endsWith("instagram.com") ||
            host.endsWith("whatsapp.net") ||
            host.endsWith("oculus.com")
}
