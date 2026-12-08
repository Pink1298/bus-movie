package com.busmovie.app.core.network

/**
 * Redacts sensitive query parameters and credentials from URLs before logging or displaying
 * in diagnostics UI.
 */
object UrlSanitizer {
    private val sensitiveKeys = setOf(
        "token",
        "access_token",
        "auth",
        "authorization",
        "key",
        "api_key",
        "apikey",
        "sig",
        "signature",
        "expires",
        "exp",
        "hmac",
        "password",
        "secret",
        "session"
    )

    fun sanitize(rawUrl: String?): String {
        if (rawUrl.isNullOrBlank()) return ""
        val trimmed = rawUrl.trim()
        val queryIndex = trimmed.indexOf('?')
        if (queryIndex < 0) return stripUserInfo(trimmed)

        val base = stripUserInfo(trimmed.substring(0, queryIndex))
        val fragmentIndex = trimmed.indexOf('#', startIndex = queryIndex)
        val queryPart = if (fragmentIndex >= 0) {
            trimmed.substring(queryIndex + 1, fragmentIndex)
        } else {
            trimmed.substring(queryIndex + 1)
        }
        val fragment = if (fragmentIndex >= 0) trimmed.substring(fragmentIndex) else ""

        if (queryPart.isBlank()) return "$base$fragment"

        val redactedParams = queryPart.split('&').joinToString("&") { pair ->
            val eqIdx = pair.indexOf('=')
            if (eqIdx < 0) {
                if (pair.lowercase() in sensitiveKeys) "$pair=***" else pair
            } else {
                val k = pair.substring(0, eqIdx)
                val v = pair.substring(eqIdx + 1)
                if (k.lowercase() in sensitiveKeys && v.isNotEmpty()) {
                    "$k=***"
                } else {
                    pair
                }
            }
        }
        return "$base?$redactedParams$fragment"
    }

    private fun stripUserInfo(url: String): String {
        val schemeIdx = url.indexOf("://")
        if (schemeIdx < 0) return url
        val afterScheme = schemeIdx + 3
        val slashIdx = url.indexOf('/', startIndex = afterScheme).let { if (it < 0) url.length else it }
        val authority = url.substring(afterScheme, slashIdx)
        val atIdx = authority.indexOf('@')
        if (atIdx < 0) return url
        val sanitizedAuthority = "***@" + authority.substring(atIdx + 1)
        return url.substring(0, afterScheme) + sanitizedAuthority + url.substring(slashIdx)
    }
}
