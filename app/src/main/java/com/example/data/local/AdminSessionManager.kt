package com.example.data.local

import android.content.Context

/**
 * Stores the short-lived admin upload session token issued by the Render
 * upload service after the admin code is verified (POST /admin/verify).
 *
 * The token itself is kept in private SharedPreferences so an unlocked
 * session survives an app restart until it expires (4 hours server-side).
 * An in-memory copy lets [com.example.data.remote.R2UploadManager] build its
 * Authorization header without needing a Context on every call; the upload
 * entry points that do have a Context call [load] first to rehydrate it.
 */
object AdminSessionManager {

    private const val PREF_NAME = "movieroom_admin_session"
    private const val KEY_TOKEN = "admin_session_token"
    private const val KEY_EXPIRES_AT_MS = "admin_session_expires_at_ms"

    @Volatile
    private var cachedToken: String? = null

    @Volatile
    private var cachedExpiresAtMs: Long = 0L

    // Token the server has already rejected (e.g. admin code was rotated);
    // never hand it out again even if it is still sitting in prefs.
    @Volatile
    private var invalidatedToken: String? = null

    fun save(context: Context, token: String, expiresAtMs: Long) {
        cachedToken = token
        cachedExpiresAtMs = expiresAtMs
        invalidatedToken = null
        context.applicationContext
            .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TOKEN, token)
            .putLong(KEY_EXPIRES_AT_MS, expiresAtMs)
            .apply()
    }

    /**
     * Reads the stored session (if any) into memory and returns the token
     * when it is still valid, or null when locked/expired.
     */
    fun load(context: Context): String? {
        val prefs = context.applicationContext
            .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val token = prefs.getString(KEY_TOKEN, null)
        val expiresAtMs = prefs.getLong(KEY_EXPIRES_AT_MS, 0L)
        if (token.isNullOrBlank() || token == invalidatedToken ||
            expiresAtMs <= System.currentTimeMillis()
        ) {
            cachedToken = null
            cachedExpiresAtMs = 0L
            if (!token.isNullOrBlank()) {
                prefs.edit().remove(KEY_TOKEN).remove(KEY_EXPIRES_AT_MS).apply()
            }
            return null
        }
        cachedToken = token
        cachedExpiresAtMs = expiresAtMs
        return token
    }

    /** In-memory token for the Authorization header, or null when locked. */
    fun cachedToken(): String? {
        val token = cachedToken ?: return null
        if (token == invalidatedToken || cachedExpiresAtMs <= System.currentTimeMillis()) {
            cachedToken = null
            cachedExpiresAtMs = 0L
            return null
        }
        return token
    }

    fun isUnlocked(context: Context): Boolean = load(context) != null

    fun expiresAtMs(context: Context): Long =
        if (load(context) != null) cachedExpiresAtMs else 0L

    /** Forget the session locally (manual lock from the admin dashboard). */
    fun clear(context: Context) {
        cachedToken = null
        cachedExpiresAtMs = 0L
        invalidatedToken = null
        context.applicationContext
            .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_TOKEN)
            .remove(KEY_EXPIRES_AT_MS)
            .apply()
    }

    /** Mark the current token as rejected by the server so it is not reused. */
    fun invalidateCached() {
        invalidatedToken = cachedToken
        cachedToken = null
        cachedExpiresAtMs = 0L
    }
}
