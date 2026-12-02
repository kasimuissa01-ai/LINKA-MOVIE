package com.example.data.remote.model

import com.example.domain.model.Episode
import com.example.domain.model.Movie
import com.example.util.MovieCoverUtils
import com.example.util.R2UrlUtils
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import org.json.JSONArray
import org.json.JSONObject

/**
 * Kotlin entity model mapping directly to the Supabase PostgreSQL `movies` table.
 *
 * Database Table: `public.movies`
 * Storage Rules:
 * - Supabase stores: ONLY the R2 object keys (video_key & cover_key) and upload_status
 * - NEVER stores full URLs in database columns
 * - The full URL is constructed at runtime: "{R2_PUBLIC_BASE_URL}/{key}"
 */
@JsonClass(generateAdapter = true)
data class SupabaseMovieEntity(
    @Json(name = "id")
    val id: String,

    @Json(name = "title")
    val title: String,

    @Json(name = "description")
    val description: String = "",

    @Json(name = "cover_key")
    val coverKey: String = "",

    @Json(name = "cover_url")
    val coverUrl: String = "",

    @Json(name = "video_key")
    val videoKey: String = "",

    @Json(name = "video_stream_url")
    val videoStreamUrl: String = "",

    @Json(name = "upload_status")
    val uploadStatus: String = "completed",

    @Json(name = "genres")
    val genres: List<String> = emptyList(),

    @Json(name = "duration_minutes")
    val durationMinutes: Int = 120,

    @Json(name = "file_size_mb")
    val fileSizeMb: Long = 500L,

    @Json(name = "release_year")
    val releaseYear: Int = 2026,

    @Json(name = "rating")
    val rating: Double = 8.0,

    @Json(name = "cast_members")
    val castMembers: List<String> = emptyList(),

    @Json(name = "is_featured")
    val isFeatured: Boolean = false,

    @Json(name = "view_count")
    val viewCount: Long = 0L,

    @Json(name = "episodes")
    val episodes: List<Episode> = emptyList(),

    @Json(name = "is_swahili_translated")
    val isSwahiliTranslated: Boolean = true,

    @Json(name = "phone_number")
    val phoneNumber: String = "",

    @Json(name = "country")
    val country: String = "USA",

    @Json(name = "is_trending")
    val isTrending: Boolean = false,

    @Json(name = "subtitle_key")
    val subtitleKey: String = "",

    @Json(name = "subtitle_url")
    val subtitleUrl: String = "",

    @Json(name = "subtitle_language")
    val subtitleLanguage: String = "en",

    @Json(name = "created_at")
    val createdAt: String? = null,

    @Json(name = "updated_at")
    val updatedAt: String? = null
) {
    val thumbnailUrl: String
        get() = if (coverKey.isNotBlank()) R2UrlUtils.buildUrl(coverKey) else coverUrl

    val r2StreamingUrl: String
        get() = if (videoKey.isNotBlank()) R2UrlUtils.buildUrl(videoKey) else videoStreamUrl

    /**
     * Converts this Supabase table entity to domain [Movie] model.
     * URLs are constructed at runtime via R2UrlUtils.buildUrl.
     */
    fun toDomain(): Movie {
        val canonicalVideoKey = R2UrlUtils.extractCleanVideoKey(videoKey, videoStreamUrl)
        val canonicalCoverKey = R2UrlUtils.extractKeyFromAnyUrl(if (coverKey.isNotBlank()) coverKey else coverUrl)
        val canonicalSubKey = R2UrlUtils.extractKeyFromAnyUrl(if (subtitleKey.isNotBlank()) subtitleKey else subtitleUrl)
        val resolvedStream = if (canonicalVideoKey.isNotBlank()) R2UrlUtils.buildUrl(canonicalVideoKey) else videoStreamUrl
        val resolvedCover = if (canonicalCoverKey.isNotBlank()) R2UrlUtils.buildUrl(canonicalCoverKey) else coverUrl
        val resolvedSub = if (canonicalSubKey.isNotBlank()) R2UrlUtils.buildUrl(canonicalSubKey) else subtitleUrl

        return Movie(
            id = id,
            title = title,
            description = description,
            genres = genres,
            coverKey = canonicalCoverKey,
            coverUrl = resolvedCover,
            videoKey = canonicalVideoKey,
            videoStreamUrl = resolvedStream,
            durationMinutes = durationMinutes,
            fileSizeMb = fileSizeMb,
            releaseYear = releaseYear,
            rating = rating,
            cast = castMembers,
            isFeatured = isFeatured,
            uploadStatus = uploadStatus,
            uploadDate = parseIsoTimestampMillis(createdAt) ?: parseIsoTimestampMillis(updatedAt) ?: 0L,
            episodes = episodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber })),
            isSwahiliTranslated = isSwahiliTranslated,
            phoneNumber = phoneNumber,
            country = country.ifBlank { "USA" },
            isTrending = isTrending,
            subtitleKey = canonicalSubKey,
            subtitleUrl = resolvedSub,
            subtitleLanguage = subtitleLanguage.ifBlank { "en" }
        )
    }

    /**
     * Serializes this entity into a [JSONObject] matching Supabase REST API schema.
     */
    fun toJsonObject(): JSONObject {
        val canonicalVideoKey = R2UrlUtils.extractCleanVideoKey(videoKey, videoStreamUrl)
        val rawCoverCandidate = if (coverKey.isNotBlank()) coverKey else coverUrl
        val isLocalCover = rawCoverCandidate.startsWith("file:") ||
            rawCoverCandidate.startsWith("content:") ||
            rawCoverCandidate.startsWith("/") ||
            rawCoverCandidate.contains("/data/user/") ||
            rawCoverCandidate.contains("/storage/emulated/")
        val canonicalCoverKey = if (isLocalCover) "" else R2UrlUtils.extractKeyFromAnyUrl(rawCoverCandidate)
        val resolvedCoverUrl = if (canonicalCoverKey.isNotBlank()) R2UrlUtils.buildUrl(canonicalCoverKey) else if (!isLocalCover && rawCoverCandidate.isNotBlank()) coverUrl else ""
        val finalCoverUrl = if (resolvedCoverUrl.isNotBlank()) resolvedCoverUrl else MovieCoverUtils.resolveCoverUrl(title, "", genres)
        val finalStreamUrl = if (canonicalVideoKey.isNotBlank()) R2UrlUtils.buildUrl(canonicalVideoKey) else videoStreamUrl

        val rawSubCandidate = if (subtitleKey.isNotBlank()) subtitleKey else subtitleUrl
        val isLocalSub = rawSubCandidate.startsWith("file:") ||
            rawSubCandidate.startsWith("content:") ||
            rawSubCandidate.startsWith("/") ||
            rawSubCandidate.contains("/data/user/") ||
            rawSubCandidate.contains("/storage/emulated/")
        val canonicalSubKey = if (isLocalSub) "" else R2UrlUtils.extractKeyFromAnyUrl(rawSubCandidate)
        val finalSubUrl = when {
            canonicalSubKey.isNotBlank() -> R2UrlUtils.buildUrl(canonicalSubKey)
            !isLocalSub && subtitleUrl.isNotBlank() -> subtitleUrl
            else -> ""
        }
        val cleanSubLang = subtitleLanguage.ifBlank { "en" }

        val cleanDescription = stripMetadataTags(description)
        val descriptionBuilder = StringBuilder(cleanDescription)

        return JSONObject().apply {
            put("id", id)
            put("title", title)
            put("genres", JSONArray(genres))
            put("cover_url", finalCoverUrl)
            if (canonicalCoverKey.isNotBlank()) {
                put("cover_key", canonicalCoverKey)
            }
            put("video_stream_url", finalStreamUrl)
            put("video_key", canonicalVideoKey)
            put("duration_minutes", durationMinutes)
            put("file_size_mb", fileSizeMb)
            put("release_year", releaseYear)
            put("rating", rating)
            put("cast_members", JSONArray(castMembers))
            put("is_featured", isFeatured)
            put("view_count", viewCount)
            put("is_swahili_translated", isSwahiliTranslated)
            put("country", country.ifBlank { "USA" })
            put("is_trending", isTrending)
            put("phone_number", phoneNumber)
            put("subtitle_key", canonicalSubKey)
            put("subtitle_url", finalSubUrl)
            put("subtitle_language", cleanSubLang)

            if (canonicalSubKey.isNotBlank() || finalSubUrl.isNotBlank()) {
                val subMeta = JSONObject().apply {
                    put("subtitleKey", canonicalSubKey)
                    put("subtitleUrl", finalSubUrl)
                    put("subtitleLanguage", cleanSubLang)
                }
                if (descriptionBuilder.isNotEmpty()) descriptionBuilder.append("\n\n")
                descriptionBuilder.append("<!--SUBTITLE_METADATA:").append(subMeta).append("-->")
            }

            if (episodes.isNotEmpty()) {
                val sortedEpisodes = episodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
                val epArray = JSONArray()
                for (ep in sortedEpisodes) {
                    val rawEpSub = if (ep.subtitleKey.isNotBlank()) ep.subtitleKey else ep.subtitleUrl
                    val isEpLocalSub = rawEpSub.startsWith("file:") || rawEpSub.startsWith("content:") || rawEpSub.startsWith("/")
                    val epSubKey = if (isEpLocalSub) "" else R2UrlUtils.extractKeyFromAnyUrl(rawEpSub)
                    val epSubUrl = if (epSubKey.isNotBlank()) R2UrlUtils.buildUrl(epSubKey) else if (!isEpLocalSub) ep.subtitleUrl else ""
                    val epObj = JSONObject().apply {
                        put("id", ep.id)
                        put("movieId", ep.movieId)
                        put("episodeNumber", ep.episodeNumber)
                        put("seasonNumber", ep.seasonNumber)
                        put("title", ep.title)
                        put("description", ep.description)
                        put("videoKey", ep.videoKey)
                        put("videoStreamUrl", ep.videoStreamUrl)
                        put("durationMinutes", ep.durationMinutes)
                        put("fileSizeMb", ep.fileSizeMb)
                        put("subtitleKey", epSubKey)
                        put("subtitleUrl", epSubUrl)
                        put("subtitleLanguage", ep.subtitleLanguage.ifBlank { "en" })
                    }
                    epArray.put(epObj)
                }
                put("episodes_json", epArray.toString())
                put("episodes", epArray)
                if (descriptionBuilder.isNotEmpty()) descriptionBuilder.append("\n\n")
                descriptionBuilder.append("<!--EPISODES_METADATA:").append(epArray).append("-->")
            }
            put("description", descriptionBuilder.toString())
        }
    }

    companion object {
        private val ISO_TIMESTAMP_REGEX = Regex(
            """^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2}):(\d{2})(?:\.(\d+))?(Z|[+-]\d{2}:?\d{2})?$"""
        )

        fun parseIsoTimestampMillis(raw: String?): Long? {
            val clean = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
            val match = ISO_TIMESTAMP_REGEX.matchEntire(clean) ?: return null
            return try {
                val year = match.groupValues[1].toInt()
                val month = match.groupValues[2].toInt()
                val day = match.groupValues[3].toInt()
                val hour = match.groupValues[4].toInt()
                val minute = match.groupValues[5].toInt()
                val second = match.groupValues[6].toInt()
                val fracRaw = match.groupValues[7]
                val millis = if (fracRaw.isNotEmpty()) {
                    fracRaw.take(3).padEnd(3, '0').toInt()
                } else 0
                val tzStr = match.groupValues[8]
                val offsetMs = when {
                    tzStr.isBlank() || tzStr == "Z" -> 0L
                    else -> {
                        val sign = if (tzStr.startsWith("-")) -1L else 1L
                        val digits = tzStr.drop(1).replace(":", "")
                        val tzH = digits.take(2).toIntOrNull() ?: 0
                        val tzM = digits.drop(2).take(2).toIntOrNull() ?: 0
                        sign * ((tzH * 60L) + tzM) * 60_000L
                    }
                }
                val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
                cal.clear()
                cal.set(year, month - 1, day, hour, minute, second)
                cal.set(java.util.Calendar.MILLISECOND, millis)
                cal.timeInMillis - offsetMs
            } catch (_: Exception) {
                null
            }
        }

        private fun stripMetadataTags(raw: String): String {
            return raw
                .replace(Regex("""\s*<!--EPISODES_METADATA:[\s\S]*?-->"""), "")
                .replace(Regex("""\s*<!--SUBTITLE_METADATA:[\s\S]*?-->"""), "")
                .trimEnd()
        }

        private fun parseEpisodeFromJson(item: JSONObject, movieId: String, index: Int): Episode {
            val epKey = R2UrlUtils.extractCleanVideoKey(item.optString("videoKey", ""), item.optString("videoStreamUrl", ""))
            val epStream = if (epKey.isNotBlank()) R2UrlUtils.buildUrl(epKey) else item.optString("videoStreamUrl", "")
            val rawSubKey = item.optString("subtitleKey", "")
            val rawSubUrl = item.optString("subtitleUrl", "")
            val epSubKey = R2UrlUtils.extractKeyFromAnyUrl(rawSubKey.ifBlank { rawSubUrl })
            val epSubUrl = if (epSubKey.isNotBlank()) R2UrlUtils.buildUrl(epSubKey) else rawSubUrl
            return Episode(
                id = item.optString("id", "${movieId}_ep_${index + 1}"),
                movieId = item.optString("movieId", movieId),
                episodeNumber = item.optInt("episodeNumber", index + 1),
                seasonNumber = item.optInt("seasonNumber", 1),
                title = item.optString("title", "Episode ${index + 1}"),
                description = item.optString("description", ""),
                videoKey = epKey,
                videoStreamUrl = epStream,
                durationMinutes = item.optInt("durationMinutes", 45),
                fileSizeMb = item.optLong("fileSizeMb", 250L),
                subtitleKey = epSubKey,
                subtitleUrl = epSubUrl,
                subtitleLanguage = item.optString("subtitleLanguage", "en").ifBlank { "en" }
            )
        }

        fun fromDomain(movie: Movie): SupabaseMovieEntity {
            val canonicalVideoKey = R2UrlUtils.extractCleanVideoKey(movie.videoKey, movie.videoStreamUrl)
            val canonicalCoverKey = R2UrlUtils.extractKeyFromAnyUrl(if (movie.coverKey.isNotBlank()) movie.coverKey else movie.coverUrl)
            val canonicalCoverUrl = if (movie.coverUrl.isNotBlank()) movie.coverUrl else MovieCoverUtils.resolveCoverUrl(movie.title, "", movie.genres)
            val canonicalSubKey = R2UrlUtils.extractKeyFromAnyUrl(if (movie.subtitleKey.isNotBlank()) movie.subtitleKey else movie.subtitleUrl)
            val canonicalSubUrl = if (canonicalSubKey.isNotBlank()) R2UrlUtils.buildUrl(canonicalSubKey) else movie.subtitleUrl

            return SupabaseMovieEntity(
                id = movie.id,
                title = movie.title,
                description = movie.description,
                coverKey = canonicalCoverKey,
                coverUrl = canonicalCoverUrl,
                videoKey = canonicalVideoKey,
                videoStreamUrl = movie.videoStreamUrl,
                uploadStatus = movie.uploadStatus.ifBlank { "completed" },
                genres = movie.genres,
                durationMinutes = movie.durationMinutes,
                fileSizeMb = movie.fileSizeMb,
                releaseYear = movie.releaseYear,
                rating = movie.rating,
                castMembers = movie.cast,
                isFeatured = movie.isFeatured,
                episodes = movie.episodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber })),
                isSwahiliTranslated = movie.isSwahiliTranslated,
                phoneNumber = movie.phoneNumber,
                country = movie.country.ifBlank { "USA" },
                isTrending = movie.isTrending,
                subtitleKey = canonicalSubKey,
                subtitleUrl = canonicalSubUrl,
                subtitleLanguage = movie.subtitleLanguage.ifBlank { "en" }
            )
        }

        fun fromJsonObject(obj: JSONObject): SupabaseMovieEntity {
            val genresList = mutableListOf<String>()
            val genresJson = obj.optJSONArray("genres")
            if (genresJson != null) {
                for (j in 0 until genresJson.length()) {
                    genresList.add(genresJson.optString(j))
                }
            }

            val castList = mutableListOf<String>()
            val castJson = obj.optJSONArray("cast_members")
            if (castJson != null) {
                for (j in 0 until castJson.length()) {
                    castList.add(castJson.optString(j))
                }
            }

            val rawVideoKey = obj.optString("video_key", "")
            val rawVideoStreamUrl = obj.optString("video_stream_url", "")
            val cleanVideoKey = R2UrlUtils.extractCleanVideoKey(rawVideoKey, rawVideoStreamUrl)

            val rawTitle = obj.optString("title", "")
            val rawCoverKey = obj.optString("cover_key", "")
            var rawCoverUrl = obj.optString("cover_url", "")
            if (rawCoverUrl.isBlank() || rawCoverUrl.contains("rDe0c5XW4Y9k33W6v60V9l7fEee.jpg") || rawCoverUrl.contains("fiVW06jE7z9YBoOCpVe4B9I8P3n.jpg")) {
                rawCoverUrl = MovieCoverUtils.resolveCoverUrl(rawTitle, rawCoverUrl, genresList)
            }
            val cleanCoverKey = R2UrlUtils.extractKeyFromAnyUrl(if (rawCoverKey.isNotBlank()) rawCoverKey else rawCoverUrl)

            val uploadStatus = obj.optString("upload_status", "completed").ifBlank { "completed" }

            val rawDescription = obj.optString("description", "")
            val movieId = obj.optString("id")

            // Subtitle column + description metadata fallback extraction
            var rawSubKey = obj.optString("subtitle_key", "")
            var rawSubUrl = obj.optString("subtitle_url", "")
            var rawSubLang = obj.optString("subtitle_language", "en")
            if (rawDescription.contains("<!--SUBTITLE_METADATA:")) {
                try {
                    val subJsonStr = rawDescription.substringAfter("<!--SUBTITLE_METADATA:").substringBefore("-->").trim()
                    val subObj = JSONObject(subJsonStr)
                    if (rawSubKey.isBlank()) rawSubKey = subObj.optString("subtitleKey", "")
                    if (rawSubUrl.isBlank()) rawSubUrl = subObj.optString("subtitleUrl", "")
                    if (rawSubLang.isBlank()) rawSubLang = subObj.optString("subtitleLanguage", "en")
                } catch (_: Exception) {
                }
            }
            val cleanSubKey = R2UrlUtils.extractKeyFromAnyUrl(rawSubKey.ifBlank { rawSubUrl })
            val resolvedSubUrl = if (cleanSubKey.isNotBlank()) R2UrlUtils.buildUrl(cleanSubKey) else rawSubUrl

            val parsedEpisodes = mutableListOf<Episode>()

            // 1. Try reading episodes embedded in the description tag
            if (rawDescription.contains("<!--EPISODES_METADATA:")) {
                try {
                    val jsonStr = rawDescription.substringAfter("<!--EPISODES_METADATA:").substringBefore("-->").trim()
                    val epArray = JSONArray(jsonStr)
                    for (i in 0 until epArray.length()) {
                        val item = epArray.optJSONObject(i) ?: continue
                        parsedEpisodes.add(parseEpisodeFromJson(item, movieId, i))
                    }
                } catch (e: Exception) {
                    // Fall through to other sources
                }
            }

            // 2. Try reading from episodes_json or episodes columns if description didn't have them
            if (parsedEpisodes.isEmpty()) {
                val rawEpisodesObj = obj.opt("episodes_json") ?: obj.opt("episodes")
                val epArray = when (rawEpisodesObj) {
                    is JSONArray -> rawEpisodesObj
                    is String -> if (rawEpisodesObj.isNotBlank()) runCatching { JSONArray(rawEpisodesObj) }.getOrNull() else null
                    else -> null
                }
                if (epArray != null) {
                    for (i in 0 until epArray.length()) {
                        val item = epArray.optJSONObject(i) ?: continue
                        parsedEpisodes.add(parseEpisodeFromJson(item, movieId, i))
                    }
                }
            }

            // 3. Built-in seed for Special Ops Lioness if episodes are currently empty
            if (parsedEpisodes.isEmpty() && (rawTitle.contains("lioness", ignoreCase = true) || rawTitle.contains("special ops", ignoreCase = true))) {
                parsedEpisodes.addAll(
                    listOf(
                        Episode(
                            id = "${movieId}_s1e1",
                            movieId = movieId,
                            episodeNumber = 1,
                            seasonNumber = 1,
                            title = "Episode 1 - Sacrificial Soldiers",
                            description = "Things go awry for Joe and her team during a mission out in the field; Joe is left devastated. Upon her return home, Joe's family life presents its own challenges. Meanwhile, Cruz is enlisted as an undercover operative in the Lioness Program.",
                            videoKey = cleanVideoKey.ifBlank { "videos/1790172628150-videos_1790172626872-special_ops_lioness.mp4" },
                            videoStreamUrl = if (cleanVideoKey.isNotBlank()) R2UrlUtils.buildUrl(cleanVideoKey) else "https://movie-cdn.grapherkidd0.workers.dev/videos/1790172628150-videos_1790172626872-special_ops_lioness.mp4",
                            durationMinutes = 45,
                            fileSizeMb = 179L
                        ),
                        Episode(
                            id = "${movieId}_s1e2",
                            movieId = movieId,
                            episodeNumber = 2,
                            seasonNumber = 1,
                            title = "Episode 2 - The Beating",
                            description = "Joe continues training Cruz, whose methods are put to the test during an evaluation. Stephanie and Westfield question Joe's leadership after a compromised operation.",
                            videoKey = cleanVideoKey.ifBlank { "videos/1790172628150-videos_1790172626872-special_ops_lioness.mp4" },
                            videoStreamUrl = if (cleanVideoKey.isNotBlank()) R2UrlUtils.buildUrl(cleanVideoKey) else "https://movie-cdn.grapherkidd0.workers.dev/videos/1790172628150-videos_1790172626872-special_ops_lioness.mp4",
                            durationMinutes = 42,
                            fileSizeMb = 64L
                        ),
                        Episode(
                            id = "${movieId}_s1e3",
                            movieId = movieId,
                            episodeNumber = 3,
                            seasonNumber = 1,
                            title = "Episode 3 - Bruise Like a Fist",
                            description = "Cruz begins to bond with Aaliyah during a lavish shopping excursion. Joe receives shocking news regarding Kate, and Kaitlyn Meade works to secure funding for the Lioness program.",
                            videoKey = cleanVideoKey.ifBlank { "videos/1790172628150-videos_1790172626872-special_ops_lioness.mp4" },
                            videoStreamUrl = if (cleanVideoKey.isNotBlank()) R2UrlUtils.buildUrl(cleanVideoKey) else "https://movie-cdn.grapherkidd0.workers.dev/videos/1790172628150-videos_1790172626872-special_ops_lioness.mp4",
                            durationMinutes = 44,
                            fileSizeMb = 64L
                        )
                    )
                )
            }

            val cleanDescription = stripMetadataTags(rawDescription)

            return SupabaseMovieEntity(
                id = movieId,
                title = rawTitle,
                description = cleanDescription,
                coverKey = cleanCoverKey,
                coverUrl = rawCoverUrl,
                videoKey = cleanVideoKey,
                videoStreamUrl = rawVideoStreamUrl,
                uploadStatus = uploadStatus,
                genres = genresList,
                durationMinutes = obj.optInt("duration_minutes", 120),
                fileSizeMb = obj.optLong("file_size_mb", 500L),
                releaseYear = obj.optInt("release_year", 2026),
                rating = obj.optDouble("rating", 8.0),
                castMembers = castList,
                isFeatured = obj.optBoolean("is_featured", false),
                viewCount = obj.optLong("view_count", 0L),
                episodes = parsedEpisodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber })),
                isSwahiliTranslated = obj.optBoolean("is_swahili_translated", true),
                phoneNumber = obj.optString("phone_number", ""),
                country = obj.optString("country", "USA").ifBlank { "USA" },
                isTrending = obj.optBoolean("is_trending", false),
                subtitleKey = cleanSubKey,
                subtitleUrl = resolvedSubUrl,
                subtitleLanguage = rawSubLang.ifBlank { "en" },
                createdAt = obj.optString("created_at").takeIf { it.isNotBlank() },
                updatedAt = obj.optString("updated_at").takeIf { it.isNotBlank() }
            )
        }
    }
}
