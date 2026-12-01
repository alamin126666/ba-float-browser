package com.example.core.security

import android.net.Uri
import com.example.data.models.SearchEngine
import java.util.Locale

object UrlSecurityValidator {

    private val BLOCKED_SCHEMES = setOf("javascript", "file", "content", "data", "vbscript")
    private val ALLOWED_WEB_SCHEMES = setOf("http", "https")

    fun resolveInputToUrl(rawInput: String, searchEngine: SearchEngine): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return searchEngine.homeUrl
        if (trimmed.equals("about:blank", ignoreCase = true)) return "about:blank"

        val parsed = runCatching { Uri.parse(trimmed) }.getOrNull()
        val scheme = parsed?.scheme?.lowercase(Locale.US)

        if (scheme != null) {
            if (scheme in BLOCKED_SCHEMES) {
                return searchEngine.buildSearchUrl(trimmed)
            }
            if (scheme in ALLOWED_WEB_SCHEMES && !parsed.host.isNullOrBlank()) {
                return trimmed
            }
        }

        // Check if input looks like a domain/host (no spaces, has dot or localhost)
        val hasSpaces = trimmed.contains(' ')
        val looksLikeDomain = !hasSpaces && (
            trimmed.contains('.') ||
                trimmed.startsWith("localhost", ignoreCase = true)
            )

        return if (looksLikeDomain) {
            "https://$trimmed"
        } else {
            searchEngine.buildSearchUrl(trimmed)
        }
    }

    fun isAllowedWebNavigation(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        if (url.equals("about:blank", ignoreCase = true)) return true
        val scheme = runCatching { Uri.parse(url).scheme?.lowercase(Locale.US) }.getOrNull()
        return scheme in ALLOWED_WEB_SCHEMES
    }

    fun isSafeDownloadUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase(Locale.US)
        return scheme in ALLOWED_WEB_SCHEMES && !uri.host.isNullOrBlank()
    }

    fun extractHost(url: String?): String {
        if (url.isNullOrBlank()) return ""
        return runCatching { Uri.parse(url).host?.lowercase(Locale.US).orEmpty() }.getOrDefault("")
    }

    fun isSecureHttps(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return url.startsWith("https://", ignoreCase = true)
    }

    fun sanitizeFileName(rawName: String): String {
        val cleaned = rawName.replace(Regex("[^a-zA-Z0-9._-]"), "_").trim('.')
        return cleaned.ifBlank { "download_${System.currentTimeMillis()}" }
    }
}
