package com.example.presentation.viewmodel

import android.content.Context
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.analytics.AppAnalyticsManager
import com.example.data.download.EpisodeDownloadProgress
import com.example.data.download.EpisodeDownloadProgressManager
import com.example.data.local.AppSettingsPreferences
import com.example.data.repository.MovieRepository
import com.example.domain.model.DownloadItem
import com.example.domain.model.Episode
import com.example.domain.model.Movie
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DownloadViewModel(
    private val repository: MovieRepository,
    context: Context? = null
) : ViewModel() {

    private val progressManager: EpisodeDownloadProgressManager? = context?.applicationContext?.let {
        EpisodeDownloadProgressManager.getInstance(it)
    }

    val userSession: StateFlow<com.example.domain.model.UserSession> = repository.userSession

    val downloads: StateFlow<List<DownloadItem>> = repository.getAllDownloads()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val episodeProgressMap: StateFlow<Map<String, EpisodeDownloadProgress>> =
        (progressManager?.let { pm ->
            repository.userSession.flatMapLatest { session ->
                pm.observeAllEpisodeProgress(session.uid)
            }
        } ?: flowOf(emptyMap()))
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyMap()
            )

    private val _isScanningOfflineStorage = MutableStateFlow(false)
    val isScanningOfflineStorage: StateFlow<Boolean> = _isScanningOfflineStorage.asStateFlow()

    fun scanAndVerifyOfflineStorage(context: Context) {
        if (_isScanningOfflineStorage.value) return
        viewModelScope.launch {
            _isScanningOfflineStorage.value = true
            try {
                repository.scanAndVerifyOfflineDownloads(context.applicationContext)
            } finally {
                _isScanningOfflineStorage.value = false
            }
        }
    }

    /** True when Wi-Fi-only downloads is on and the device is not on Wi-Fi/ethernet. */
    private fun wifiOnlyBlocksNetwork(context: Context): Boolean =
        AppSettingsPreferences.getInstance(context).settings.value.wifiOnlyDownloads &&
            !AppSettingsPreferences.isOnWifiOrEthernet(context)

    private fun toast(context: Context, message: String) {
        Toast.makeText(context.applicationContext, message, Toast.LENGTH_LONG).show()
    }

    private fun trackDownloadStarted(movie: Movie, context: Context, episode: Episode? = null) {
        AppAnalyticsManager.getInstance(context).trackEvent(
            eventName = "download_started",
            movieId = movie.id,
            properties = mapOf("episode_id" to (episode?.id ?: ""), "title" to movie.title)
        )
    }

    fun startDownload(movie: Movie, context: Context, episode: Episode? = null) {
        if (wifiOnlyBlocksNetwork(context)) {
            if (episode == null) {
                // Movie downloads have no queue: block now (no download_started
                // event for a download that never starts) and tell the user why.
                toast(context, "Wi-Fi only downloads is on. Connect to Wi-Fi or turn it off in Profile.")
                return
            }
            // Episodes queue in WorkManager under an UNMETERED constraint.
            toast(context, "Wi-Fi only downloads is on. This episode will download when Wi-Fi is available.")
        }
        trackDownloadStarted(movie, context, episode)
        viewModelScope.launch {
            if (episode != null) {
                val uid = repository.userSession.value.uid
                val manager = progressManager ?: EpisodeDownloadProgressManager.getInstance(context)
                manager.startEpisodeDownload(movie, episode, uid)
            } else {
                repository.startDownload(movie, context, null)
            }
        }
    }

    fun startEpisodeDownload(movie: Movie, episode: Episode, context: Context) {
        if (wifiOnlyBlocksNetwork(context)) {
            toast(context, "Wi-Fi only downloads is on. This episode will download when Wi-Fi is available.")
        }
        trackDownloadStarted(movie, context, episode)
        val uid = repository.userSession.value.uid
        val manager = progressManager ?: EpisodeDownloadProgressManager.getInstance(context)
        manager.startEpisodeDownload(movie, episode, uid)
    }

    fun cancelEpisodeDownload(movieId: String, episodeId: String, context: Context) {
        val uid = repository.userSession.value.uid
        val manager = progressManager ?: EpisodeDownloadProgressManager.getInstance(context)
        manager.cancelEpisodeDownload(movieId, episodeId, uid)
    }

    fun pauseEpisodeDownload(movieId: String, episodeId: String, context: Context) {
        val uid = repository.userSession.value.uid
        val manager = progressManager ?: EpisodeDownloadProgressManager.getInstance(context)
        manager.pauseEpisodeDownload(movieId, episodeId, uid)
    }

    fun pauseDownload(downloadId: String) {
        viewModelScope.launch {
            repository.pauseDownload(downloadId)
        }
    }

    fun retryDownload(item: DownloadItem, context: Context, fallbackMovie: Movie? = null) {
        viewModelScope.launch {
            val movie = repository.getMovieById(item.movieId) ?: fallbackMovie
            if (movie != null) {
                val episode = if (!item.episodeId.isNullOrBlank()) {
                    movie.episodes.firstOrNull { it.id == item.episodeId }
                } else null
                if (episode != null) {
                    startEpisodeDownload(movie, episode, context)
                } else if (wifiOnlyBlocksNetwork(context)) {
                    toast(context, "Wi-Fi only downloads is on. Connect to Wi-Fi or turn it off in Profile.")
                } else {
                    trackDownloadStarted(movie, context)
                    repository.retryDownload(item.id, movie, context, null)
                }
            } else {
                android.util.Log.w("DownloadViewModel", "Cannot retry download: movie ${item.movieId} not found in database.")
            }
        }
    }

    fun deleteDownload(downloadId: String, movieId: String = downloadId, episodeId: String? = null, context: Context? = null) {
        if (!episodeId.isNullOrBlank() && context != null) {
            cancelEpisodeDownload(movieId, episodeId, context)
        }
        viewModelScope.launch {
            repository.deleteDownload(downloadId, movieId, episodeId)
        }
    }

    /**
     * Clears all downloaded movies and episodes from disk and local database.
     */
    fun clearAllDownloads(context: Context) {
        val manager = progressManager ?: EpisodeDownloadProgressManager.getInstance(context)
        manager.cancelAllEpisodeDownloads()
        viewModelScope.launch {
            repository.clearAllDownloads(context)
        }
    }

    /**
     * Computes the total storage used by downloaded movies on device in bytes for the current user.
     */
    fun getTotalStorageUsedBytes(context: Context, downloadList: List<DownloadItem>): Long {
        val currentUid = repository.userSession.value.uid
        val diskBytes = com.example.data.download.OfflineStoragePaths.getUserStorageUsedBytes(context, currentUid)
        val dbBytes = downloadList.sumOf { it.downloadedBytes.coerceAtLeast(0L) }
        return maxOf(diskBytes, dbBytes)
    }

    /**
     * Formats bytes into a human-readable storage string (e.g., "1.45 GB", "320.5 MB").
     */
    fun formatStorageSize(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(java.util.Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(java.util.Locale.US, "%.1f MB", mb)
            else -> String.format(java.util.Locale.US, "%.1f KB", kb)
        }
    }
}

