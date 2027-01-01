package com.example.data.analytics

import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.util.Log
import com.google.firebase.analytics.FirebaseAnalytics
import com.example.data.remote.SupabaseDatabaseClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Singleton manager for pseudonymous application usage and playback analytics.
 *
 * Privacy & Architecture Principles:
 * - Completely account-free: ordinary viewers are not required to log in or create an account.
 * - Anonymous Installation Identifier: UUID generated once per installation and persisted in SharedPreferences.
 * - Never collects or transmits phone numbers, passwords, IMEIs, Advertising IDs, or device hardware IDs.
 * - Fully Non-blocking: All queueing, network uploads, and retry loops run asynchronously on IO coroutines.
 * - Offline-Resilient: Events occurring while offline are saved to a local SQLite queue and synced when connectivity restores.
 */
class AppAnalyticsManager private constructor(private val appContext: Context) {

    companion object {
        private const val TAG = "AppAnalyticsManager"
        private const val PREFS_NAME = "movieroom_analytics_prefs"
        private const val KEY_INSTALLATION_ID = "key_installation_id"
        private const val KEY_FIRST_OPEN_RECORDED = "key_first_open_recorded"
        private const val KEY_LAST_APP_OPENED_TIMESTAMP = "key_last_app_opened_ts"
        private const val KEY_LAST_APP_VERSION = "key_last_app_version"
        private const val KEY_APP_UPDATED_RECORDED_FOR_VERSION = "key_app_updated_recorded_for_version"

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        // Events mirrored to Google Analytics (see logToFirebaseAnalytics).
        private val GA_EVENT_ALLOWLIST = setOf(
            "app_opened",
            "movie_started", "movie_resumed", "movie_paused", "movie_completed",
            "playback_error",
            "download_started", "download_completed", "download_failed"
        )

        // Property keys allowed into GA params; everything else is dropped.
        private val GA_PARAM_ALLOWLIST = setOf(
            "episode_id", "is_update", "previous_version", "new_version",
            "duration_sec", "watched_sec", "error_code",
            "size_mb", "source", "reason"
        )

        @Volatile
        private var INSTANCE: AppAnalyticsManager? = null

        fun getInstance(context: Context): AppAnalyticsManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AppAnalyticsManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val prefs: SharedPreferences = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // True if this installation already existed before this process started
    // (read before the lazy installationId below can create one).
    private val hadInstallationIdAtStart: Boolean =
        !prefs.getString(KEY_INSTALLATION_ID, null).isNullOrBlank()
    private val dbHelper = AnalyticsQueueDbHelper(appContext)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    // Pseudonymous installation identifier (stable across normal app restarts)
    val installationId: String by lazy {
        val existing = prefs.getString(KEY_INSTALLATION_ID, null)
        if (!existing.isNullOrBlank()) {
            existing
        } else {
            val newId = UUID.randomUUID().toString()
            prefs.edit().putString(KEY_INSTALLATION_ID, newId).apply()
            newId
        }
    }

    // App Session identifier (regenerated per app process lifecycle)
    var currentAppSessionId: String = UUID.randomUUID().toString()
        private set

    val appVersionName: String by lazy {
        try {
            val info = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
            "${info.versionName ?: "unknown"} (${info.versionCode})"
        } catch (_: Exception) { "unknown" }
    }

    private val isSyncing = AtomicBoolean(false)
    private var hasRecordedAppOpenedThisProcess = false

    // Guards the once-per-process first_open / app_updated check, which can
    // be reached from both init and onAppForegrounded().
    private val lifecycleLock = Any()
    private var lifecycleCheckedThisProcess = false

    // Whether this launch is the first launch after an update, and from
    // which version. Set by checkLifecycleEvents(); read by onAppForegrounded.
    @Volatile private var launchedAsUpdate = false
    @Volatile private var previousVersionAtLaunch: String = ""

    init {
        // Trigger initial queue flush in background
        scope.launch {
            checkLifecycleEvents()
            flushPendingEvents()
        }
    }

    /**
     * Once per process, records at most one of:
     * - 'first_open' for a genuinely new installation, or
     * - 'app_updated' when the stored app version differs from the current
     *   one (including legacy installs that predate version tracking).
     *
     * Client-side dedupe: the flags are committed to SharedPreferences
     * before the event is queued, so rotation, process death or relaunch
     * cannot emit first_open / app_updated twice for the same install /
     * version. A legacy install (installation id or first_open flag already
     * present, but no stored version) is treated as an update, never as a
     * new install, so it does not inflate new-install counts.
     */
    private fun checkLifecycleEvents() {
        val eventsToTrack = mutableListOf<Pair<String, Map<String, Any>>>()
        synchronized(lifecycleLock) {
            if (lifecycleCheckedThisProcess) return
            lifecycleCheckedThisProcess = true

            val currentVersion = appVersionName
            val previousVersion = prefs.getString(KEY_LAST_APP_VERSION, null)
            val firstOpenRecorded = prefs.getBoolean(KEY_FIRST_OPEN_RECORDED, false)
            val isExistingInstall = hadInstallationIdAtStart || firstOpenRecorded
            val updatedAlreadyRecordedFor =
                prefs.getString(KEY_APP_UPDATED_RECORDED_FOR_VERSION, null)

            val isUpdate = when {
                previousVersion != null -> previousVersion != currentVersion
                else -> isExistingInstall // legacy install, version unknown
            }
            launchedAsUpdate = isUpdate
            previousVersionAtLaunch = previousVersion ?: ""

            val editor = prefs.edit()
                .putString(KEY_LAST_APP_VERSION, currentVersion)
                // Suppress any future first_open for an install that already
                // existed, even if the flag was never set by an older build.
                .putBoolean(KEY_FIRST_OPEN_RECORDED, true)

            when {
                !isExistingInstall -> {
                    // Genuinely new installation.
                    eventsToTrack += "first_open" to mapOf(
                        "install_id" to installationId,
                        "is_update" to false
                    )
                }
                isUpdate && updatedAlreadyRecordedFor != currentVersion -> {
                    editor.putString(KEY_APP_UPDATED_RECORDED_FOR_VERSION, currentVersion)
                    eventsToTrack += "app_updated" to mapOf(
                        "is_update" to true,
                        "previous_version" to (previousVersion ?: ""),
                        "new_version" to currentVersion
                    )
                }
            }
            // Commit (not apply) so the dedupe flags survive an immediate kill.
            editor.commit()
        }
        eventsToTrack.forEach { (eventName, properties) ->
            trackEvent(eventName = eventName, properties = properties)
        }
    }

    /**
     * Called when the application is brought to foreground or launched.
     * Guards against duplicate events caused by activity rotation or recreation.
     */
    fun onAppForegrounded() {
        // Run the first_open / app_updated check even if app_opened below is
        // suppressed by the 30s guard, so an update is never missed.
        checkLifecycleEvents()
        if (!hasRecordedAppOpenedThisProcess) {
            hasRecordedAppOpenedThisProcess = true
            currentAppSessionId = UUID.randomUUID().toString()

            val lastOpened = prefs.getLong(KEY_LAST_APP_OPENED_TIMESTAMP, 0L)
            val now = System.currentTimeMillis()
            // Only emit app_opened if more than 30 seconds have passed since last launch
            if (now - lastOpened > 30_000L) {
                prefs.edit().putLong(KEY_LAST_APP_OPENED_TIMESTAMP, now).apply()
                trackEvent(
                    eventName = "app_opened",
                    properties = mapOf(
                        "session_id" to currentAppSessionId,
                        "is_update" to launchedAsUpdate,
                        "previous_version" to previousVersionAtLaunch
                    )
                )
                trackEvent(
                    eventName = "session_started",
                    properties = mapOf(
                        "session_id" to currentAppSessionId,
                        "is_update" to launchedAsUpdate
                    )
                )
            }
        }
    }

    /**
     * Called when application enters background or process shuts down.
     */
    fun onAppBackgrounded() {
        trackEvent(
            eventName = "session_ended",
            properties = mapOf("session_id" to currentAppSessionId)
        )
    }

    /**
     * Submits or enqueues a generic analytics event.
     * Non-blocking: always delegates to background IO.
     */
    fun trackEvent(
        eventName: String,
        movieId: String? = null,
        playbackPositionSeconds: Int? = null,
        properties: Map<String, Any> = emptyMap(),
        customSessionId: String? = null
    ) {
        logToFirebaseAnalytics(eventName, movieId, playbackPositionSeconds, properties)
        val sid = customSessionId ?: currentAppSessionId
        // Every event carries app_version; caller properties cannot override it.
        val enrichedProperties = properties + mapOf("app_version" to appVersionName)
        val event = AnalyticsEvent(
            eventName = eventName,
            installationId = installationId,
            sessionId = sid,
            movieId = movieId,
            playbackPositionSeconds = playbackPositionSeconds,
            properties = enrichedProperties
        )

        scope.launch {
            enqueueEvent(event)
            flushPendingEvents()
        }
    }

    /**
     * Mirrors an allowlisted subset of events to Google Analytics (Firebase
     * Analytics, app/google-services.json) alongside the Supabase pipeline.
     *
     * Safe-params only: catalog ids and numeric playback/download metrics.
     * Never sends installation/session ids, titles, error messages (which can
     * contain stream URLs), phone numbers, or any other PII. Reserved GA
     * names (first_open, app_update, session_start) are auto-collected by
     * Firebase, so first_open / app_updated / session_started / session_ended
     * are not re-logged, and high-volume movie_progress stays Supabase-only.
     * Best-effort: any Firebase failure is swallowed and never blocks callers.
     */
    private fun logToFirebaseAnalytics(
        eventName: String,
        movieId: String?,
        playbackPositionSeconds: Int?,
        properties: Map<String, Any>
    ) {
        if (eventName !in GA_EVENT_ALLOWLIST) return
        try {
            val params = Bundle()
            if (!movieId.isNullOrBlank()) params.putString("movie_id", movieId.take(100))
            if (playbackPositionSeconds != null) {
                params.putLong("playback_position_sec", playbackPositionSeconds.toLong())
            }
            for ((key, value) in properties) {
                if (key !in GA_PARAM_ALLOWLIST) continue
                when (value) {
                    is Boolean -> params.putLong(key, if (value) 1L else 0L)
                    is Int -> params.putLong(key, value.toLong())
                    is Long -> params.putLong(key, value)
                    is Float -> params.putDouble(key, value.toDouble())
                    is Double -> params.putDouble(key, value)
                    is String -> if (value.isNotBlank()) params.putString(key, value.take(100))
                }
            }
            params.putString("app_version", appVersionName.take(100))
            FirebaseAnalytics.getInstance(appContext).logEvent(eventName, params)
        } catch (t: Throwable) {
            Log.d(TAG, "Firebase Analytics log skipped for $eventName: ${t.message}")
        }
    }

    /** Download finished and verified on disk. [source]: network or local_copy. */
    fun trackDownloadCompleted(movieId: String, episodeId: String?, bytes: Long, source: String) {
        trackEvent(
            eventName = "download_completed",
            movieId = movieId,
            properties = mapOf(
                "episode_id" to (episodeId ?: ""),
                "size_mb" to (bytes / (1024.0 * 1024.0)),
                "source" to source
            )
        )
    }

    /**
     * Download ended in FAILED (not pause/cancel). [reason] is a fixed
     * category (no_source / download_error), never a raw exception message.
     */
    fun trackDownloadFailed(movieId: String, episodeId: String?, reason: String) {
        trackEvent(
            eventName = "download_failed",
            movieId = movieId,
            properties = mapOf(
                "episode_id" to (episodeId ?: ""),
                "reason" to reason
            )
        )
    }

    /**
     * Records or updates a video watch session.
     * Ensures playback watch time and completion are accurately persisted.
     */
    fun recordWatchSession(
        sessionId: String,
        movieId: String,
        lastPositionSeconds: Int,
        watchedSeconds: Int,
        isCompleted: Boolean = false
    ) {
        val payload = WatchSessionPayload(
            sessionId = sessionId,
            installationId = installationId,
            movieId = movieId,
            lastPositionSeconds = lastPositionSeconds,
            watchedSeconds = watchedSeconds,
            isCompleted = isCompleted
        )

        scope.launch {
            enqueueWatchSession(payload)
            flushPendingEvents()
        }
    }

    /**
     * Fetches aggregated analytics summary for the Admin Dashboard.
     * Uses the Supabase RPC function `get_admin_analytics_summary`.
     */
    suspend fun fetchAdminAnalyticsSummary(days: Int = 30): Result<AdminAnalyticsSummary> = withContext(Dispatchers.IO) {
        val endpoint = "${SupabaseDatabaseClient.SUPABASE_URL}/rest/v1/rpc/get_admin_analytics_summary"
        val payloadJson = JSONObject().apply {
            put("p_days", days)
        }

        val requestBody = payloadJson.toString().toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url(endpoint)
            .header("apikey", SupabaseDatabaseClient.SUPABASE_ANON_KEY)
            .header("Authorization", "Bearer ${SupabaseDatabaseClient.SUPABASE_ANON_KEY}")
            .header("Content-Type", "application/json")
            .post(requestBody)
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    Log.w(TAG, "Failed to fetch analytics summary: HTTP ${response.code} - $bodyStr")
                    return@withContext Result.failure(Exception("HTTP ${response.code}: $bodyStr"))
                }

                val json = JSONObject(bodyStr)
                val summary = parseSummaryJson(json)
                return@withContext Result.success(summary)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching admin analytics summary: ${e.message}", e)
            return@withContext Result.failure(e)
        }
    }

    private fun parseSummaryJson(json: JSONObject): AdminAnalyticsSummary {
        val movieStatsList = mutableListOf<MovieAnalyticsItem>()
        val movieStatsArray = json.optJSONArray("movie_stats") ?: JSONArray()
        for (i in 0 until movieStatsArray.length()) {
            val obj = movieStatsArray.optJSONObject(i) ?: continue
            movieStatsList.add(
                MovieAnalyticsItem(
                    movieId = obj.optString("movie_id", ""),
                    title = obj.optString("title", "Untitled Movie"),
                    coverUrl = obj.optString("cover_url", ""),
                    uniqueViewers = obj.optLong("unique_viewers", 0L),
                    totalPlays = obj.optLong("total_plays", 0L),
                    totalWatchSeconds = obj.optLong("total_watch_seconds", 0L),
                    avgWatchSeconds = obj.optLong("avg_watch_seconds", 0L),
                    completionRate = obj.optDouble("completion_rate", 0.0)
                )
            )
        }

        val recentEventsList = mutableListOf<RecentActivityItem>()
        val recentEventsArray = json.optJSONArray("recent_events") ?: JSONArray()
        for (i in 0 until recentEventsArray.length()) {
            val obj = recentEventsArray.optJSONObject(i) ?: continue
            recentEventsList.add(
                RecentActivityItem(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    eventName = obj.optString("event_name", ""),
                    installationId = obj.optString("installation_id", "").take(8) + "...",
                    sessionId = obj.optString("session_id", "").take(8) + "...",
                    movieId = obj.optString("movie_id").takeIf { it.isNotBlank() },
                    movieTitle = obj.optString("movie_title", ""),
                    playbackPositionSeconds = if (obj.has("playback_position_seconds")) obj.optInt("playback_position_seconds") else null,
                    createdAt = obj.optString("created_at", "")
                )
            )
        }

        return AdminAnalyticsSummary(
            periodDays = json.optInt("period_days", 30),
            totalInstallations = json.optLong("total_installations", 0L),
            firstOpens = json.optLong("first_opens", 0L),
            activeToday = json.optLong("active_today", 0L),
            active7d = json.optLong("active_7d", 0L),
            active30d = json.optLong("active_30d", 0L),
            returningInstallations = json.optLong("returning_installations", 0L),
            totalPlays = json.optLong("total_plays", 0L),
            totalWatchSeconds = json.optLong("total_watch_seconds", 0L),
            totalWatchHours = json.optDouble("total_watch_hours", 0.0),
            avgWatchSecondsPerPlay = json.optLong("avg_watch_seconds_per_play", 0L),
            playbackErrors = json.optLong("playback_errors", 0L),
            movieStats = movieStatsList,
            recentEvents = recentEventsList,
            serverTimestamp = json.optString("server_timestamp", "")
        )
    }

    // --------------------------------------------------------------------------
    // LOCAL OFFLINE QUEUE & SYNC ENGINE
    // --------------------------------------------------------------------------

    private fun enqueueEvent(event: AnalyticsEvent) {
        try {
            val json = JSONObject().apply {
                put("type", "event")
                put("event_name", event.eventName)
                put("installation_id", event.installationId)
                put("session_id", event.sessionId)
                if (event.movieId != null) put("movie_id", event.movieId)
                if (event.playbackPositionSeconds != null) put("playback_position", event.playbackPositionSeconds)
                put("properties", JSONObject(event.properties))
            }
            dbHelper.insertQueueItem("event", json.toString())
        } catch (e: Exception) {
            Log.w(TAG, "Failed to enqueue event locally: ${e.message}")
        }
    }

    private fun enqueueWatchSession(payload: WatchSessionPayload) {
        try {
            val json = JSONObject().apply {
                put("type", "watch_session")
                put("installation_id", payload.installationId)
                put("session_id", payload.sessionId)
                put("movie_id", payload.movieId)
                put("last_position", payload.lastPositionSeconds)
                put("watched_seconds", payload.watchedSeconds)
                put("is_completed", payload.isCompleted)
            }
            dbHelper.insertQueueItem("watch_session", json.toString())
        } catch (e: Exception) {
            Log.w(TAG, "Failed to enqueue watch session locally: ${e.message}")
        }
    }

    suspend fun flushPendingEvents() = withContext(Dispatchers.IO) {
        if (!isNetworkConnected()) return@withContext
        if (!isSyncing.compareAndSet(false, true)) return@withContext

        try {
            val pendingItems = dbHelper.getPendingItems(limit = 25)
            if (pendingItems.isEmpty()) return@withContext

            for (item in pendingItems) {
                val success = uploadQueueItem(item.type, item.payloadJson)
                if (success) {
                    dbHelper.deleteItem(item.id)
                } else {
                    dbHelper.incrementRetry(item.id)
                    // If server error or table missing, pause flushing temporarily to avoid hammering
                    break
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Queue flush pass encountered: ${e.message}")
        } finally {
            isSyncing.set(false)
        }
    }

    private fun uploadQueueItem(type: String, jsonStr: String): Boolean {
        return try {
            val json = JSONObject(jsonStr)
            if (type == "event") {
                // Call RPC submit_analytics_event
                val endpoint = "${SupabaseDatabaseClient.SUPABASE_URL}/rest/v1/rpc/submit_analytics_event"
                val bodyJson = JSONObject().apply {
                    put("p_event_name", json.optString("event_name"))
                    put("p_installation_id", json.optString("installation_id"))
                    put("p_session_id", json.optString("session_id"))
                    if (json.has("movie_id")) put("p_movie_id", json.optString("movie_id"))
                    if (json.has("playback_position")) put("p_playback_position", json.optInt("playback_position"))
                    put("p_properties", json.optJSONObject("properties") ?: JSONObject())
                }

                val req = Request.Builder()
                    .url(endpoint)
                    .header("apikey", SupabaseDatabaseClient.SUPABASE_ANON_KEY)
                    .header("Authorization", "Bearer ${SupabaseDatabaseClient.SUPABASE_ANON_KEY}")
                    .header("Content-Type", "application/json")
                    .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    resp.isSuccessful
                }
            } else {
                // Call RPC record_watch_session
                val endpoint = "${SupabaseDatabaseClient.SUPABASE_URL}/rest/v1/rpc/record_watch_session"
                val bodyJson = JSONObject().apply {
                    put("p_installation_id", json.optString("installation_id"))
                    put("p_session_id", json.optString("session_id"))
                    put("p_movie_id", json.optString("movie_id"))
                    put("p_last_position", json.optInt("last_position"))
                    put("p_watched_seconds", json.optInt("watched_seconds"))
                    put("p_is_completed", json.optBoolean("is_completed"))
                }

                val req = Request.Builder()
                    .url(endpoint)
                    .header("apikey", SupabaseDatabaseClient.SUPABASE_ANON_KEY)
                    .header("Authorization", "Bearer ${SupabaseDatabaseClient.SUPABASE_ANON_KEY}")
                    .header("Content-Type", "application/json")
                    .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    resp.isSuccessful
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Queue item upload exception: ${e.message}")
            false
        }
    }

    private fun isNetworkConnected(): Boolean {
        return try {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val net = cm?.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            true
        }
    }

    // --------------------------------------------------------------------------
    // INTERNAL SQLITE QUEUE HELPER
    // --------------------------------------------------------------------------
    private data class QueueItem(val id: Long, val type: String, val payloadJson: String, val retryCount: Int)

    private class AnalyticsQueueDbHelper(context: Context) : SQLiteOpenHelper(context, "analytics_offline_queue.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS queue (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    item_type TEXT NOT NULL,
                    payload TEXT NOT NULL,
                    retry_count INTEGER DEFAULT 0,
                    created_at INTEGER NOT NULL
                )
                """.trimIndent()
            )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            db.execSQL("DROP TABLE IF EXISTS queue")
            onCreate(db)
        }

        fun insertQueueItem(type: String, payload: String) {
            val db = writableDatabase
            val values = ContentValues().apply {
                put("item_type", type)
                put("payload", payload)
                put("retry_count", 0)
                put("created_at", System.currentTimeMillis())
            }
            db.insert("queue", null, values)
        }

        fun getPendingItems(limit: Int = 25): List<QueueItem> {
            val db = readableDatabase
            val list = mutableListOf<QueueItem>()
            val cursor = db.rawQuery(
                "SELECT id, item_type, payload, retry_count FROM queue WHERE retry_count < 10 ORDER BY id ASC LIMIT $limit",
                null
            )
            cursor.use {
                while (it.moveToNext()) {
                    list.add(
                        QueueItem(
                            id = it.getLong(0),
                            type = it.getString(1),
                            payloadJson = it.getString(2),
                            retryCount = it.getInt(3)
                        )
                    )
                }
            }
            return list
        }

        fun deleteItem(id: Long) {
            val db = writableDatabase
            db.delete("queue", "id = ?", arrayOf(id.toString()))
        }

        fun incrementRetry(id: Long) {
            val db = writableDatabase
            db.execSQL("UPDATE queue SET retry_count = retry_count + 1 WHERE id = ?", arrayOf(id.toString()))
        }
    }
}
