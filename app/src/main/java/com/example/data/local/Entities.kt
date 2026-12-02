package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.DownloadItem
import com.example.domain.model.DownloadStatus
import com.example.domain.model.Episode
import com.example.domain.model.Movie
import com.example.domain.model.UploadPart
import com.example.domain.model.UploadSession
import com.example.util.R2UrlUtils
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "movies")
data class MovieEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val genres: String, // comma separated or JSON
    val coverKey: String = "",
    val coverUrl: String = "",
    val videoKey: String = "",
    val videoStreamUrl: String = "",
    val durationMinutes: Int = 120,
    val fileSizeMb: Long = 500L,
    val releaseYear: Int = 2026,
    val rating: Double = 8.0,
    val cast: String = "",
    val isFeatured: Boolean = false,
    val uploadStatus: String = "completed",
    val uploadDate: Long = System.currentTimeMillis(),
    val episodesJson: String = "", // Serialized episodes list
    val isSwahiliTranslated: Boolean = true,
    val phoneNumber: String = "",
    val country: String = "USA",
    val isTrending: Boolean = false,
    @ColumnInfo(defaultValue = "") val subtitleKey: String = "",
    @ColumnInfo(defaultValue = "") val subtitleUrl: String = "",
    @ColumnInfo(defaultValue = "en") val subtitleLanguage: String = "en"
) {
    fun toDomain(): Movie {
        val parsedGenres = if (genres.isBlank()) emptyList() else genres.split(",").map { it.trim() }
        val cleanVideoKey = R2UrlUtils.extractCleanVideoKey(videoKey, videoStreamUrl)
        val cleanCoverKey = R2UrlUtils.extractKeyFromAnyUrl(if (coverKey.isNotBlank()) coverKey else coverUrl)
        val cleanSubKey = R2UrlUtils.extractKeyFromAnyUrl(if (subtitleKey.isNotBlank()) subtitleKey else subtitleUrl)
        val resolvedStreamUrl = if (cleanVideoKey.isNotBlank()) R2UrlUtils.buildUrl(cleanVideoKey) else videoStreamUrl
        val resolvedCoverUrl = if (cleanCoverKey.isNotBlank()) R2UrlUtils.buildUrl(cleanCoverKey) else coverUrl
        val resolvedSubUrl = if (cleanSubKey.isNotBlank()) R2UrlUtils.buildUrl(cleanSubKey) else subtitleUrl

        val parsedEpisodes = if (episodesJson.isBlank()) {
            emptyList()
        } else {
            try {
                val array = JSONArray(episodesJson)
                val list = mutableListOf<Episode>()
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val epVideoKey = R2UrlUtils.extractCleanVideoKey(obj.optString("videoKey", ""), obj.optString("videoStreamUrl", ""))
                    val epStreamUrl = if (epVideoKey.isNotBlank()) R2UrlUtils.buildUrl(epVideoKey) else obj.optString("videoStreamUrl", "")
                    val rawEpSubKey = obj.optString("subtitleKey", "")
                    val rawEpSubUrl = obj.optString("subtitleUrl", "")
                    val epSubKey = R2UrlUtils.extractKeyFromAnyUrl(rawEpSubKey.ifBlank { rawEpSubUrl })
                    val epSubUrl = if (epSubKey.isNotBlank()) R2UrlUtils.buildUrl(epSubKey) else rawEpSubUrl
                    list.add(
                        Episode(
                            id = obj.optString("id", "${id}_ep_${i + 1}"),
                            movieId = obj.optString("movieId", id),
                            episodeNumber = obj.optInt("episodeNumber", i + 1),
                            seasonNumber = obj.optInt("seasonNumber", 1),
                            title = obj.optString("title", "Episode ${i + 1}"),
                            description = obj.optString("description", ""),
                            videoKey = epVideoKey,
                            videoStreamUrl = epStreamUrl,
                            durationMinutes = obj.optInt("durationMinutes", 45),
                            fileSizeMb = obj.optLong("fileSizeMb", 250L),
                            subtitleKey = epSubKey,
                            subtitleUrl = epSubUrl,
                            subtitleLanguage = obj.optString("subtitleLanguage", "en").ifBlank { "en" }
                        )
                    )
                }
                list.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
            } catch (e: Exception) {
                emptyList()
            }
        }

        return Movie(
            id = id,
            title = title,
            description = description,
            genres = parsedGenres,
            coverKey = cleanCoverKey,
            coverUrl = resolvedCoverUrl,
            videoKey = cleanVideoKey,
            videoStreamUrl = resolvedStreamUrl,
            durationMinutes = durationMinutes,
            fileSizeMb = fileSizeMb,
            releaseYear = releaseYear,
            rating = rating,
            cast = if (cast.isBlank()) emptyList() else cast.split(",").map { it.trim() },
            isFeatured = isFeatured,
            uploadStatus = uploadStatus,
            uploadDate = uploadDate,
            episodes = parsedEpisodes,
            isSwahiliTranslated = isSwahiliTranslated,
            phoneNumber = phoneNumber,
            country = country.ifBlank { "USA" },
            isTrending = isTrending,
            subtitleKey = cleanSubKey,
            subtitleUrl = resolvedSubUrl,
            subtitleLanguage = subtitleLanguage.ifBlank { "en" }
        )
    }

    companion object {
        fun fromDomain(movie: Movie): MovieEntity {
            val cleanVideoKey = R2UrlUtils.extractCleanVideoKey(movie.videoKey, movie.videoStreamUrl)
            val cleanCoverKey = R2UrlUtils.extractKeyFromAnyUrl(if (movie.coverKey.isNotBlank()) movie.coverKey else movie.coverUrl)
            val cleanSubKey = R2UrlUtils.extractKeyFromAnyUrl(if (movie.subtitleKey.isNotBlank()) movie.subtitleKey else movie.subtitleUrl)
            val resolvedSubUrl = if (movie.subtitleUrl.isNotBlank()) movie.subtitleUrl else R2UrlUtils.buildUrl(cleanSubKey)

            val episodesJsonString = if (movie.episodes.isNotEmpty()) {
                val array = JSONArray()
                for (ep in movie.episodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))) {
                    val epSubKey = R2UrlUtils.extractKeyFromAnyUrl(if (ep.subtitleKey.isNotBlank()) ep.subtitleKey else ep.subtitleUrl)
                    val epSubUrl = if (ep.subtitleUrl.isNotBlank()) ep.subtitleUrl else R2UrlUtils.buildUrl(epSubKey)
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
                    array.put(epObj)
                }
                array.toString()
            } else ""

            return MovieEntity(
                id = movie.id,
                title = movie.title,
                description = movie.description,
                genres = movie.genres.joinToString(","),
                coverKey = cleanCoverKey,
                coverUrl = if (movie.coverUrl.isNotBlank()) movie.coverUrl else R2UrlUtils.buildUrl(cleanCoverKey),
                videoKey = cleanVideoKey,
                videoStreamUrl = if (movie.videoStreamUrl.isNotBlank()) movie.videoStreamUrl else R2UrlUtils.buildUrl(cleanVideoKey),
                durationMinutes = movie.durationMinutes,
                fileSizeMb = movie.fileSizeMb,
                releaseYear = movie.releaseYear,
                rating = movie.rating,
                cast = movie.cast.joinToString(","),
                isFeatured = movie.isFeatured,
                uploadStatus = movie.uploadStatus,
                uploadDate = movie.uploadDate,
                episodesJson = episodesJsonString,
                isSwahiliTranslated = movie.isSwahiliTranslated,
                phoneNumber = movie.phoneNumber,
                country = movie.country.ifBlank { "USA" },
                isTrending = movie.isTrending,
                subtitleKey = cleanSubKey,
                subtitleUrl = resolvedSubUrl,
                subtitleLanguage = movie.subtitleLanguage.ifBlank { "en" }
            )
        }
    }
}

@Entity(
    tableName = "downloads",
    indices = [Index(value = ["userId", "movieId"])]
)
data class DownloadEntity(
    @PrimaryKey val id: String,
    val movieId: String,
    val movieTitle: String,
    val coverUrl: String,
    val localFilePath: String,
    val progress: Float,
    val status: String,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val episodeId: String? = null,
    val episodeTitle: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    @ColumnInfo(defaultValue = "") val userId: String = "",
    @ColumnInfo(defaultValue = "0") val isFileVerified: Boolean = false,
    @ColumnInfo(defaultValue = "0") val lastVerifiedAt: Long = 0L
) {
    fun toDomain(): DownloadItem = DownloadItem(
        id = id,
        movieId = movieId,
        movieTitle = movieTitle,
        coverUrl = coverUrl,
        localFilePath = localFilePath,
        progress = progress,
        status = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.QUEUED),
        downloadedBytes = downloadedBytes,
        totalBytes = totalBytes,
        episodeId = episodeId,
        episodeTitle = episodeTitle,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
        userId = userId,
        isFileVerified = isFileVerified,
        lastVerifiedAt = lastVerifiedAt
    )

    companion object {
        fun fromDomain(item: DownloadItem): DownloadEntity = DownloadEntity(
            id = item.id,
            movieId = item.movieId,
            movieTitle = item.movieTitle,
            coverUrl = item.coverUrl,
            localFilePath = item.localFilePath,
            progress = item.progress,
            status = item.status.name,
            downloadedBytes = item.downloadedBytes,
            totalBytes = item.totalBytes,
            episodeId = item.episodeId,
            episodeTitle = item.episodeTitle,
            seasonNumber = item.seasonNumber,
            episodeNumber = item.episodeNumber,
            userId = item.userId,
            isFileVerified = item.isFileVerified,
            lastVerifiedAt = item.lastVerifiedAt
        )
    }
}

@Entity(tableName = "upload_sessions")
data class UploadStateEntity(
    @PrimaryKey val uploadId: String,
    val movieId: String,
    val movieTitle: String,
    val videoKey: String,
    val totalBytes: Long,
    val chunkSize: Long,
    val partsSummary: String, // format: "partNum:etag:isUploaded:progress|..."
    val isCompleted: Boolean,
    val isPaused: Boolean
) {
    fun toDomain(): UploadSession {
        val parsedParts = if (partsSummary.isBlank()) {
            emptyList()
        } else {
            partsSummary.split("|").mapNotNull { entry ->
                val tokens = entry.split(":")
                if (tokens.size >= 5) {
                    UploadPart(
                        partNumber = tokens[0].toIntOrNull() ?: 1,
                        etag = tokens[1],
                        startByte = tokens[2].toLongOrNull() ?: 0L,
                        endByte = tokens[3].toLongOrNull() ?: 0L,
                        isUploaded = tokens[4].toBooleanStrictOrNull() ?: false,
                        progress = tokens.getOrNull(5)?.toFloatOrNull() ?: 0f,
                        presignedUrl = tokens.getOrNull(6)?.let {
                            runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
                        } ?: ""
                    )
                } else null
            }
        }
        return UploadSession(
            uploadId = uploadId,
            movieId = movieId,
            movieTitle = movieTitle,
            videoKey = videoKey,
            totalBytes = totalBytes,
            chunkSize = chunkSize,
            parts = parsedParts,
            isCompleted = isCompleted,
            isPaused = isPaused
        )
    }

    companion object {
        fun fromDomain(session: UploadSession): UploadStateEntity {
            val partsStr = session.parts.joinToString("|") { part ->
                val encodedUrl = if (part.presignedUrl.isNotBlank()) {
                    runCatching { java.net.URLEncoder.encode(part.presignedUrl, "UTF-8") }.getOrDefault(part.presignedUrl)
                } else ""
                "${part.partNumber}:${part.etag}:${part.startByte}:${part.endByte}:${part.isUploaded}:${part.progress}:$encodedUrl"
            }
            return UploadStateEntity(
                uploadId = session.uploadId,
                movieId = session.movieId,
                movieTitle = session.movieTitle,
                videoKey = session.videoKey,
                totalBytes = session.totalBytes,
                chunkSize = session.chunkSize,
                partsSummary = partsStr,
                isCompleted = session.isCompleted,
                isPaused = session.isPaused
            )
        }
    }
}
