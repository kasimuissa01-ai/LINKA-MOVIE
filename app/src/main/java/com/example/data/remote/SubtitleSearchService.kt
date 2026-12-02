package com.example.data.remote

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.util.SubtitleUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

enum class SubtitleApiProvider(val displayName: String) {
    SUBDL("SubDL"),
    OPENSUBTITLES("OpenSubtitles")
}

data class SubtitleSearchResult(
    val id: String,
    val provider: SubtitleApiProvider,
    val releaseName: String,
    val language: String = "en",
    val downloadCount: Int = 0,
    val hearingImpaired: Boolean = false,
    val downloadTokenOrUrl: String,
    val formatHint: String = "srt"
)

data class SubtitleSearchResponse(
    val results: List<SubtitleSearchResult>,
    val hasConfiguredKeys: Boolean,
    val configuredProviders: List<SubtitleApiProvider>,
    val statusMessage: String? = null
)

/**
 * Production external subtitle API client supporting:
 * - SubDL API (`BuildConfig.SUBDL_API_KEY`)
 * - OpenSubtitles REST v1 (`BuildConfig.OPENSUBTITLES_API_KEY`)
 *
 * API keys are injected at build time via AI Studio Secrets / `.env`.
 */
class SubtitleSearchService(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()
) {

    companion object {
        private const val TAG = "SubtitleSearchService"
        private const val SUBDL_API_BASE = "https://api.subdl.com/api/v1/subtitles"
        private const val SUBDL_DOWNLOAD_BASE = "https://dl.subdl.com"
        private const val OPENSUBTITLES_API_BASE = "https://api.opensubtitles.com/api/v1"
        private const val USER_AGENT = "MovieRoom v1.0"
    }

    private fun cleanApiKey(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        if (trimmed.endsWith("_DEFAULT_VALUE") || trimmed.equals("null", ignoreCase = true)) return null
        return trimmed
    }

    fun getConfiguredProviders(): List<SubtitleApiProvider> = buildList {
        if (cleanApiKey(BuildConfig.SUBDL_API_KEY) != null) add(SubtitleApiProvider.SUBDL)
        if (cleanApiKey(BuildConfig.OPENSUBTITLES_API_KEY) != null) add(SubtitleApiProvider.OPENSUBTITLES)
    }

    fun hasConfiguredProvider(): Boolean = getConfiguredProviders().isNotEmpty()

    suspend fun searchEnglishSubtitles(
        title: String,
        tmdbId: Int? = null,
        seasonNumber: Int? = null,
        episodeNumber: Int? = null
    ): SubtitleSearchResponse = withContext(Dispatchers.IO) {
        val providers = getConfiguredProviders()
        if (providers.isEmpty()) {
            return@withContext SubtitleSearchResponse(
                results = emptyList(),
                hasConfiguredKeys = false,
                configuredProviders = emptyList(),
                statusMessage = "Add SUBDL_API_KEY or OPENSUBTITLES_API_KEY in AI Studio Secrets to pull English subtitles online."
            )
        }

        val cleanTitle = title.trim()
        if (cleanTitle.isBlank() && (tmdbId == null || tmdbId <= 0)) {
            return@withContext SubtitleSearchResponse(
                results = emptyList(),
                hasConfiguredKeys = true,
                configuredProviders = providers,
                statusMessage = "Enter a movie or episode title first."
            )
        }

        val aggregated = mutableListOf<SubtitleSearchResult>()
        val errors = mutableListOf<String>()

        cleanApiKey(BuildConfig.SUBDL_API_KEY)?.let { subdlKey ->
            try {
                aggregated.addAll(
                    searchSubDl(
                        apiKey = subdlKey,
                        title = cleanTitle,
                        tmdbId = tmdbId,
                        seasonNumber = seasonNumber,
                        episodeNumber = episodeNumber
                    )
                )
            } catch (e: Exception) {
                Log.w(TAG, "SubDL search failed: ${e.message}")
                errors.add("SubDL: ${e.message ?: "error"}")
            }
        }

        cleanApiKey(BuildConfig.OPENSUBTITLES_API_KEY)?.let { osKey ->
            try {
                aggregated.addAll(
                    searchOpenSubtitles(
                        apiKey = osKey,
                        title = cleanTitle,
                        tmdbId = tmdbId,
                        seasonNumber = seasonNumber,
                        episodeNumber = episodeNumber
                    )
                )
            } catch (e: Exception) {
                Log.w(TAG, "OpenSubtitles search failed: ${e.message}")
                errors.add("OpenSubtitles: ${e.message ?: "error"}")
            }
        }

        val sorted = aggregated
            .distinctBy { "${it.provider.name}:${it.id}" }
            .sortedWith(compareBy<SubtitleSearchResult> { it.hearingImpaired }.thenByDescending { it.downloadCount })

        val msg = when {
            sorted.isNotEmpty() -> null
            errors.isNotEmpty() -> errors.joinToString(" • ")
            else -> "No English subtitles found for \"$cleanTitle\"."
        }

        SubtitleSearchResponse(
            results = sorted,
            hasConfiguredKeys = true,
            configuredProviders = providers,
            statusMessage = msg
        )
    }

    private fun searchSubDl(
        apiKey: String,
        title: String,
        tmdbId: Int?,
        seasonNumber: Int?,
        episodeNumber: Int?
    ): List<SubtitleSearchResult> {
        val params = mutableListOf<String>()
        params.add("api_key=${URLEncoder.encode(apiKey, "UTF-8")}")
        params.add("languages=EN")
        params.add("subs_per_page=15")
        if (tmdbId != null && tmdbId > 0) {
            params.add("tmdb_id=$tmdbId")
        } else if (title.isNotBlank()) {
            params.add("film_name=${URLEncoder.encode(title, "UTF-8")}")
        }
        if (seasonNumber != null && seasonNumber > 0) {
            params.add("season_number=$seasonNumber")
            params.add("type=tv")
        } else {
            params.add("type=movie")
        }
        if (episodeNumber != null && episodeNumber > 0) {
            params.add("episode_number=$episodeNumber")
        }

        val url = "$SUBDL_API_BASE?${params.joinToString("&")}"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}")
            }
            val json = JSONObject(body)
            val statusOk = json.optBoolean("status", true)
            if (!statusOk) {
                val msg = json.optString("error", "SubDL query rejected")
                throw IOException(msg)
            }
            val arr = json.optJSONArray("subtitles") ?: return emptyList()
            val list = mutableListOf<SubtitleSearchResult>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val subPath = item.optString("url", "").trim()
                if (subPath.isBlank()) continue
                val fullDownloadUrl = if (subPath.startsWith("http")) subPath else "$SUBDL_DOWNLOAD_BASE${if (subPath.startsWith("/")) subPath else "/$subPath"}"
                val release = item.optString("release_name", "").ifBlank {
                    item.optString("name", title.ifBlank { "English Subtitle" })
                }
                val hi = item.optBoolean("hi", false)
                list.add(
                    SubtitleSearchResult(
                        id = "${release.hashCode()}_$i",
                        provider = SubtitleApiProvider.SUBDL,
                        releaseName = release,
                        language = "English",
                        downloadCount = item.optInt("downloads", 0),
                        hearingImpaired = hi,
                        downloadTokenOrUrl = fullDownloadUrl,
                        formatHint = "srt"
                    )
                )
            }
            return list
        }
    }

    private fun searchOpenSubtitles(
        apiKey: String,
        title: String,
        tmdbId: Int?,
        seasonNumber: Int?,
        episodeNumber: Int?
    ): List<SubtitleSearchResult> {
        val params = mutableListOf<String>()
        params.add("languages=en")
        if (tmdbId != null && tmdbId > 0) {
            params.add("tmdb_id=$tmdbId")
        }
        if (title.isNotBlank()) {
            params.add("query=${URLEncoder.encode(title, "UTF-8")}")
        }
        if (seasonNumber != null && seasonNumber > 0) {
            params.add("season_number=$seasonNumber")
        }
        if (episodeNumber != null && episodeNumber > 0) {
            params.add("episode_number=$episodeNumber")
        }

        val url = "$OPENSUBTITLES_API_BASE/subtitles?${params.joinToString("&")}"
        val request = Request.Builder()
            .url(url)
            .header("Api-Key", apiKey)
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}")
            }
            val json = JSONObject(body)
            val arr = json.optJSONArray("data") ?: return emptyList()
            val list = mutableListOf<SubtitleSearchResult>()
            for (i in 0 until arr.length()) {
                val entry = arr.optJSONObject(i) ?: continue
                val attrs = entry.optJSONObject("attributes") ?: continue
                val files = attrs.optJSONArray("files") ?: continue
                val firstFile = files.optJSONObject(0) ?: continue
                val fileId = firstFile.optLong("file_id", 0L)
                if (fileId <= 0L) continue
                val release = attrs.optString("release", "").ifBlank {
                    firstFile.optString("file_name", title.ifBlank { "OpenSubtitles EN" })
                }
                val fileName = firstFile.optString("file_name", "").lowercase(Locale.US)
                val ext = if (fileName.endsWith(".vtt")) "vtt" else "srt"
                list.add(
                    SubtitleSearchResult(
                        id = fileId.toString(),
                        provider = SubtitleApiProvider.OPENSUBTITLES,
                        releaseName = release,
                        language = "English",
                        downloadCount = attrs.optInt("download_count", 0),
                        hearingImpaired = attrs.optBoolean("hearing_impaired", false),
                        downloadTokenOrUrl = fileId.toString(),
                        formatHint = ext
                    )
                )
            }
            return list
        }
    }

    suspend fun downloadSubtitleToFile(
        context: Context,
        candidate: SubtitleSearchResult,
        episodeNumberHint: Int? = null
    ): File = withContext(Dispatchers.IO) {
        val rawBytes: ByteArray
        var resolvedExt = candidate.formatHint.ifBlank { "srt" }

        when (candidate.provider) {
            SubtitleApiProvider.SUBDL -> {
                val request = Request.Builder()
                    .url(candidate.downloadTokenOrUrl)
                    .header("User-Agent", USER_AGENT)
                    .build()
                rawBytes = httpClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IOException("SubDL download failed (HTTP ${resp.code})")
                    }
                    resp.body?.bytes() ?: throw IOException("SubDL returned an empty download")
                }
            }
            SubtitleApiProvider.OPENSUBTITLES -> {
                val apiKey = cleanApiKey(BuildConfig.OPENSUBTITLES_API_KEY)
                    ?: throw IOException("OPENSUBTITLES_API_KEY is not configured in Secrets.")
                val fileId = candidate.downloadTokenOrUrl.toLongOrNull()
                    ?: throw IOException("Invalid OpenSubtitles file ID")
                val payload = JSONObject().apply {
                    put("file_id", fileId)
                }
                val linkReq = Request.Builder()
                    .url("$OPENSUBTITLES_API_BASE/download")
                    .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
                    .header("Api-Key", apiKey)
                    .header("Accept", "application/json")
                    .header("User-Agent", USER_AGENT)
                    .build()

                val signedUrl = httpClient.newCall(linkReq).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IOException("OpenSubtitles link request failed (HTTP ${resp.code})")
                    }
                    val json = JSONObject(body)
                    json.optString("link", "").trim().ifBlank {
                        throw IOException("OpenSubtitles did not return a download link")
                    }
                }

                val fileReq = Request.Builder()
                    .url(signedUrl)
                    .header("User-Agent", USER_AGENT)
                    .build()
                rawBytes = httpClient.newCall(fileReq).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IOException("OpenSubtitles file download failed (HTTP ${resp.code})")
                    }
                    resp.body?.bytes() ?: throw IOException("OpenSubtitles returned an empty file")
                }
            }
        }

        val extractedTextAndExt = extractSubtitleText(rawBytes, resolvedExt, episodeNumberHint)
        val validation = SubtitleUtils.validateAndInspect(extractedTextAndExt.first, "sub.${extractedTextAndExt.second}")
        if (!validation.isValid) {
            throw IOException(validation.errorMessage ?: "Downloaded file is not a valid SRT/VTT subtitle.")
        }

        SubtitleUtils.writePreparedSubtitleFile(
            context = context,
            rawContent = validation.normalizedContent,
            extension = extractedTextAndExt.second,
            offsetMs = 0L,
            prefix = candidate.provider.name.lowercase(Locale.US)
        )
    }

    private fun extractSubtitleText(
        bytes: ByteArray,
        fallbackExt: String,
        episodeNumberHint: Int?
    ): Pair<String, String> {
        val isZip = bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte()

        if (!isZip) {
            val text = bytes.toString(Charsets.UTF_8)
            val ext = SubtitleUtils.guessExtension(".$fallbackExt", text)
            return text to ext
        }

        var bestName: String? = null
        var bestBytes: ByteArray? = null

        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val name = entry.name
                    val lower = name.lowercase(Locale.US)
                    val isMeta = lower.contains("__macosx") || lower.substringAfterLast('/').startsWith(".")
                    if (!isMeta && (lower.endsWith(".srt") || lower.endsWith(".vtt"))) {
                        val content = zis.readBytes()
                        if (content.isNotEmpty()) {
                            val epTag = episodeNumberHint?.let { String.format(Locale.US, "e%02d", it) }
                            val isEpisodeMatch = epTag != null && lower.contains(epTag)
                            if (bestBytes == null || isEpisodeMatch || (bestName?.endsWith(".vtt") == false && lower.endsWith(".srt"))) {
                                bestName = name
                                bestBytes = content
                                if (isEpisodeMatch) break
                            }
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val finalBytes = bestBytes ?: throw IOException("Archive did not contain a .srt or .vtt subtitle file.")
        val finalText = finalBytes.toString(Charsets.UTF_8)
        val ext = if (bestName?.lowercase(Locale.US)?.endsWith(".vtt") == true) "vtt" else "srt"
        return finalText to ext
    }
}
