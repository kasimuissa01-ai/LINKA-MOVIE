package com.example.util

import android.content.Context
import android.net.Uri
import com.example.data.download.OfflineStoragePaths
import com.example.domain.model.DownloadItem
import com.example.domain.model.DownloadStatus
import com.example.domain.model.Episode
import com.example.domain.model.Movie
import java.io.File

/**
 * Shared deterministic helpers for series episode ordering, next-episode resolution,
 * and strict offline-download verification across both Detail and Fullscreen players.
 */
object EpisodePlaybackUtils {

    /**
     * Returns all episodes sorted chronologically by `(seasonNumber, episodeNumber)`,
     * synthesizing Season 1 Episode 1 from [Movie.videoStreamUrl] if missing.
     */
    fun buildSortedEpisodes(movie: Movie): List<Episode> {
        val list = movie.episodes.toMutableList()
        if (list.isNotEmpty() &&
            list.none { it.seasonNumber == 1 && it.episodeNumber == 1 } &&
            movie.videoStreamUrl.isNotBlank()
        ) {
            list.add(
                Episode(
                    id = "synth_s1_e1_${movie.id}",
                    movieId = movie.id,
                    episodeNumber = 1,
                    seasonNumber = 1,
                    title = "Episode 1",
                    description = "Season 1, Episode 1",
                    videoStreamUrl = movie.videoStreamUrl,
                    videoKey = movie.videoKey
                )
            )
        }
        return list.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
    }

    /**
     * Resolves the immediate chronological next episode after [currentEpisodeId],
     * crossing season boundaries naturally (e.g., S1 finale -> S2E1).
     *
     * Returns `null` if [movie] has no episodes, if [currentEpisodeId] cannot be matched,
     * or if the user is already on the final episode of the series.
     */
    fun resolveNextEpisode(movie: Movie, currentEpisodeId: String?): Episode? {
        val sorted = buildSortedEpisodes(movie)
        if (sorted.isEmpty()) return null
        val currentIndex = if (currentEpisodeId.isNullOrBlank()) {
            0
        } else {
            sorted.indexOfFirst { it.id == currentEpisodeId }
        }
        if (currentIndex < 0 || currentIndex + 1 >= sorted.size) return null
        return sorted[currentIndex + 1]
    }

    fun formatEpisodeCode(episode: Episode): String {
        return "S${episode.seasonNumber}E${episode.episodeNumber}"
    }

    fun formatAutoAdvanceBanner(episode: Episode): String {
        val code = formatEpisodeCode(episode)
        val titleSuffix = episode.title.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
        return "Playing $code$titleSuffix • Offline"
    }

    fun formatOfflineMissingMessage(episode: Episode): String {
        val code = formatEpisodeCode(episode)
        val titleSuffix = episode.title.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
        return "$code$titleSuffix is not downloaded offline"
    }

    /**
     * Verifies whether [episodeId] has a completed, non-corrupt offline download owned by [userId].
     * Never falls back to another user's folder or online URLs.
     */
    fun verifyCompletedOfflineEpisodeUri(
        context: Context,
        downloads: List<DownloadItem>,
        userId: String?,
        movieId: String,
        episodeId: String
    ): String? {
        if (episodeId.isBlank()) return null
        val cleanUid = OfflineStoragePaths.cleanUserId(userId)

        val completedItem = downloads.firstOrNull {
            it.movieId == movieId &&
                it.episodeId == episodeId &&
                it.status == DownloadStatus.COMPLETED
        } ?: return null

        val storedPath = completedItem.localFilePath.trim()
        if (storedPath.isNotBlank()) {
            if (storedPath.startsWith("content://")) {
                val isValidUri = try {
                    context.contentResolver.openFileDescriptor(Uri.parse(storedPath), "r")?.use { pfd ->
                        pfd.statSize >= OfflineStoragePaths.MIN_VALID_VIDEO_BYTES
                    } == true
                } catch (_: Exception) {
                    false
                }
                if (isValidUri) return storedPath
            } else {
                val file = File(storedPath.removePrefix("file://"))
                val belongsToUser = !file.absolutePath.contains("/users/") ||
                    file.absolutePath.contains("/users/$cleanUid/")
                if (belongsToUser && file.exists() && file.length() >= OfflineStoragePaths.MIN_VALID_VIDEO_BYTES) {
                    return Uri.fromFile(file).toString()
                }
            }
        }

        val verifiedUserFile = OfflineStoragePaths.findVerifiedFileForUser(
            context = context,
            userId = cleanUid,
            movieId = movieId,
            episodeId = episodeId
        )
        return verifiedUserFile?.let { Uri.fromFile(it).toString() }
    }
}
