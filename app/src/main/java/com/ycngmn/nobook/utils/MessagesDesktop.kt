package com.ycngmn.nobook.utils

import android.net.Uri

const val MESSAGES_URL = "https://www.facebook.com/messages/"

private val MESSENGER_PACKAGE_LINK = Regex(
    """package=[^;]*(?:orca|messenger|mlite)""",
    RegexOption.IGNORE_CASE
)

/**
 * True for the links Facebook's mobile site uses to open Messages/Messenger:
 * facebook.com/messages, m.me, messenger.com and the fb-messenger:// and
 * intent:// deep links that start the Messenger app. None of those render
 * usefully inside a mobile WebView, so the main view routes them to the
 * desktop Messages activity instead.
 */
fun isMessagesUrl(url: String): Boolean {
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
    when (uri.scheme?.lowercase()) {
        "fb-messenger", "fb-messenger-share" -> return true
        "intent" -> return MESSENGER_PACKAGE_LINK.containsMatchIn(url)
        "http", "https" -> Unit
        else -> return false
    }
    val host = uri.host?.lowercase() ?: return false
    if (host == "m.me" || host.endsWith(".m.me")) return true
    if (host == "messenger.com" || host.endsWith(".messenger.com")) return true
    return host.endsWith("facebook.com") && (uri.path ?: "").startsWith("/messages")
}

/**
 * Desktop equivalent of a Messages/Messenger link, so a deep link keeps its
 * conversation: facebook.com/messages/t/<id>, m.me/<id>, messenger.com/t/<id>
 * and fb-messenger://user/<id> open that thread. Anything without a numeric
 * conversation id (a username, a group-invite code) opens the inbox.
 */
fun messagesDesktopUrl(url: String): String {
    val inbox = MESSAGES_URL
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return inbox
    val scheme = uri.scheme?.lowercase() ?: ""
    val host = uri.host?.lowercase() ?: ""
    val path = uri.path ?: ""

    fun thread(id: String): String =
        if (id.isBlank()) inbox else "https://www.facebook.com/messages/t/$id"

    // A conversation id is a numeric user/thread id; anything else (a username,
    // an invite code) has no desktop equivalent and falls back to the inbox.
    fun validThreadId(id: String) = id.isNotBlank() && id.all { it.isDigit() }

    return when {
        scheme == "fb-messenger" && (host == "user" || host == "threads") ->
            if (validThreadId(path.trim('/').substringBefore('/'))) thread(path.trim('/').substringBefore('/')) else inbox
        scheme != "http" && scheme != "https" -> inbox
        host == "m.me" || host.endsWith(".m.me") -> {
            val first = path.trim('/').substringBefore('/')
            // m.me/j/<code> is a group invite: no desktop equivalent.
            if (first == "j") inbox else if (validThreadId(first)) thread(first) else inbox
        }
        host == "messenger.com" || host.endsWith(".messenger.com") -> {
            val id = path.removePrefix("/t/").substringBefore('/')
            if (path.startsWith("/t/") && validThreadId(id)) thread(id) else inbox
        }
        host.endsWith("facebook.com") && path.startsWith("/messages") -> {
            val match = Regex("^/messages/(?:e2ee/)?t/([^/]+)").find(path)
            if (match != null && validThreadId(match.groupValues[1])) thread(match.groupValues[1]) else inbox
        }
        else -> inbox
    }
}

private val FACEBOOK_HOST = Regex(
    """^(?:[a-z0-9-]+\.)*(?:facebook|messenger)\.com$""",
    RegexOption.IGNORE_CASE
)

/** True for Facebook's and Messenger's own pages (not their l./lm. link wrappers). */
fun isFacebookWebUrl(url: String): Boolean {
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
    if (uri.scheme?.lowercase() !in setOf("http", "https")) return false
    val host = uri.host?.lowercase() ?: return false
    if (host == "l.facebook.com" || host == "lm.facebook.com") return false
    return FACEBOOK_HOST.matches(host)
}
