package com.hackyourmates.app.data

import android.content.Context
import android.content.SharedPreferences

class SessionStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var token: String?
        get() = prefs.getString(KEY_TOKEN, null)
        set(value) = prefs.edit().putString(KEY_TOKEN, value).apply()

    var accountId: String?
        get() = prefs.getString(KEY_ACCOUNT_ID, null)
        set(value) = prefs.edit().putString(KEY_ACCOUNT_ID, value).apply()

    var accountName: String?
        get() = prefs.getString(KEY_ACCOUNT_NAME, null)
        set(value) = prefs.edit().putString(KEY_ACCOUNT_NAME, value).apply()

    var accountEmail: String?
        get() = prefs.getString(KEY_ACCOUNT_EMAIL, null)
        set(value) = prefs.edit().putString(KEY_ACCOUNT_EMAIL, value).apply()

    var activeGroupId: String?
        get() = prefs.getString(KEY_ACTIVE_GROUP_ID, null)
        set(value) = prefs.edit().putString(KEY_ACTIVE_GROUP_ID, value).apply()

    var baseUrl: String
        get() = normalizeBaseUrl(prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL) ?: DEFAULT_BASE_URL)
        set(value) {
            val sanitized = normalizeBaseUrl(value)
            prefs.edit().putString(KEY_BASE_URL, sanitized).apply()
        }

    private fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return DEFAULT_BASE_URL
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }

    fun saveSession(auth: AuthResponse) {
        val user = auth.resolvedUser()
        prefs.edit().apply {
            putString(KEY_TOKEN, auth.token)
            if (user != null) {
                putString(KEY_ACCOUNT_ID, user.id)
                putString(KEY_ACCOUNT_NAME, user.name)
                putString(KEY_ACCOUNT_EMAIL, user.email)
                val gid = auth.groupId ?: user.activeGroupId ?: user.groups.firstOrNull()?.id
                if (!gid.isNullOrBlank()) {
                    putString(KEY_ACTIVE_GROUP_ID, gid)
                }
            } else if (!auth.groupId.isNullOrBlank()) {
                putString(KEY_ACTIVE_GROUP_ID, auth.groupId)
            }
        }.apply()
    }

    fun saveUser(user: UserProfile) {
        prefs.edit().apply {
            putString(KEY_ACCOUNT_ID, user.id)
            putString(KEY_ACCOUNT_NAME, user.name)
            putString(KEY_ACCOUNT_EMAIL, user.email)
            val gid = user.activeGroupId ?: user.groups.firstOrNull()?.id
            if (!gid.isNullOrBlank()) {
                putString(KEY_ACTIVE_GROUP_ID, gid)
            }
        }.apply()
    }

    fun clearSession() {
        prefs.edit().apply {
            remove(KEY_TOKEN)
            remove(KEY_ACCOUNT_ID)
            remove(KEY_ACCOUNT_NAME)
            remove(KEY_ACCOUNT_EMAIL)
            remove(KEY_ACTIVE_GROUP_ID)
        }.apply()
    }

    val isSignedIn: Boolean
        get() = !token.isNullOrBlank()

    companion object {
        private const val PREFS_NAME = "hackyourmates_session"
        private const val KEY_TOKEN = "token"
        private const val KEY_ACCOUNT_ID = "account_id"
        private const val KEY_ACCOUNT_NAME = "account_name"
        private const val KEY_ACCOUNT_EMAIL = "account_email"
        private const val KEY_ACTIVE_GROUP_ID = "active_group_id"
        private const val KEY_BASE_URL = "base_url"
        const val DEFAULT_BASE_URL = "https://fish.unexcellent.com"
    }
}
