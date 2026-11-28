package com.hackyourmates.app.data

import java.net.URI

sealed class AppDeepLink {
    data class Join(val code: String) : AppDeepLink()
    data class Exercise(val token: String) : AppDeepLink()
}

object DeepLinkParser {
    fun parse(uriString: String?): AppDeepLink? {
        if (uriString.isNullOrBlank()) return null
        val uri = runCatching { URI(uriString.trim()) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        val segments = uri.path.orEmpty()
            .split('/')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (scheme == "hackyourmates") {
            return when (host) {
                "join" -> segments.firstOrNull()?.let { AppDeepLink.Join(it) }
                "exercise" -> segments.firstOrNull()?.let { AppDeepLink.Exercise(it) }
                else -> null
            }
        }

        if (scheme == "https" || scheme == "http") {
            if (segments.size >= 2) {
                return when (segments[0].lowercase()) {
                    "join" -> AppDeepLink.Join(segments[1])
                    "exercise" -> AppDeepLink.Exercise(segments[1])
                    else -> null
                }
            }
        }

        return null
    }
}
