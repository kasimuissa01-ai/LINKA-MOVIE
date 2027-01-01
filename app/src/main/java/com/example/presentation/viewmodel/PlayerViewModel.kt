package com.example.presentation.viewmodel

import android.content.Context
import android.media.AudioManager
import android.view.Window
import android.view.WindowManager
import androidx.annotation.OptIn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import com.example.data.repository.MovieRepository
import com.example.data.analytics.AppAnalyticsManager
import com.example.data.analytics.PlaybackWatchTracker
import com.example.data.local.SubtitleColorPreset
import com.example.data.local.SubtitleStyleConfig
import com.example.data.local.SubtitleStyleStore
import com.example.domain.model.Movie
import com.example.domain.model.Episode
import com.example.util.EpisodePlaybackUtils
import com.example.util.R2UrlUtils
import com.example.util.SubtitleUtils
import com.example.util.VideoCacheManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
enum class OrientationMode {
    SENSOR,           // Follow sensor (portrait or landscape)
    USER_LANDSCAPE,   // Locked to landscape by user toggle
    USER_PORTRAIT     // Locked to portrait by user toggle
}

@OptIn(UnstableApi::class)
enum class ScreenResizeMode(val label: String, val exoMode: Int) {
    FIT("Fit", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    FILL("Fill", AspectRatioFrameLayout.RESIZE_MODE_FILL),
    ZOOM("Crop", AspectRatioFrameLayout.RESIZE_MODE_ZOOM)
}

data class DoubleTapSeekState(
    val isForward: Boolean = true,
    val visible: Boolean = false,
    val seconds: Int = 10
)

data class StreamDiagnosticInfo(
    val streamUrl: String = "",
    val httpStatusCode: Int? = null,
    val errorCodeName: String = "",
    val failureSummary: String = "",
    val brokenLayer: String = "",
    val actionGuide: String = ""
)

data class PlayerUiState(
    val isPlaying: Boolean = false,
    val isLoading: Boolean = true,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val controlsVisible: Boolean = true,
    val isLocked: Boolean = false,
    val resizeMode: ScreenResizeMode = ScreenResizeMode.ZOOM,
    val resizeToast: String? = null,
    val playbackSpeed: Float = 1.0f,
    val doubleTapSeek: DoubleTapSeekState? = null,
    // Gesture HUDs
    val showVolumeHud: Boolean = false,
    val volumeLevel: Float = 0.5f,
    val showBrightnessHud: Boolean = false,
    val brightnessLevel: Float = 0.5f,
    // Subtitles
    val availableSubtitles: List<String> = listOf("Off"),
    val selectedSubtitle: String = "Off",
    val isOfflinePlayback: Boolean = false,
    val errorMessage: String? = null,
    val streamDiagnostic: StreamDiagnosticInfo? = null,
    val currentPlaybackUrl: String = "",
    val isResolvingStreamUrl: Boolean = true,
    val loadingStage: String = "Buffering cinema stream...",
    val isFullscreen: Boolean = true,
    val orientationMode: OrientationMode = OrientationMode.USER_LANDSCAPE,
    val pendingResumePositionMs: Long = 0L,
    val showResumePrompt: Boolean = false,
    val resumedFromLabel: String? = null,
    val currentEpisodeId: String? = null,
    val autoAdvancedBanner: String? = null,
    val offlineNextMissingEpisode: Episode? = null,
    val subtitleStyle: SubtitleStyleConfig = SubtitleStyleConfig.DEFAULT,
    val showSubtitleCustomizer: Boolean = false
)

@OptIn(UnstableApi::class)
class PlayerViewModel(
    private val repository: MovieRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    var exoPlayer: ExoPlayer? = null
        private set

    private var progressTrackerJob: Job? = null
    private var controlsTimeoutJob: Job? = null
    private var hudDismissJob: Job? = null
    private var doubleTapDismissJob: Job? = null

    private val moviePositions = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private var currentMovieId: String? = null

    private var accumulatedVolume: Float = -1f
    private var accumulatedBrightness: Float = -1f

    private var resumeBannerDismissJob: Job? = null
    private var autoAdvanceBannerJob: Job? = null
    private var isAutoAdvancing: Boolean = false
    private var lastCompletedEpisodeKey: String? = null
    private var explicitlyDisabledSubtitles: Boolean = false

    fun saveMoviePosition(movieId: String, positionMs: Long) {
        if (positionMs > 0L) {
            moviePositions[movieId] = positionMs
        } else {
            moviePositions.remove(movieId)
        }
    }

    fun getMovieLastPosition(movieId: String): Long {
        val memPos = moviePositions[movieId] ?: 0L
        if (memPos > 0L) return memPos
        val ctx = applicationContext ?: return 0L
        val parts = movieId.split("_ep_", limit = 2)
        val mId = parts[0]
        val epId = parts.getOrNull(1)
        return com.example.data.local.WatchHistoryManager.getInstance(ctx)
            .getResumablePositionMs(repository.userSession.value.uid, mId, epId)
    }

    private var currentEpisodeId: String? = null
    private var activeMovie: Movie? = null
    private var activeEpisode: Episode? = null
    private var activeSubtitleUri: String = ""
    private var activeSubtitleLanguage: String = "en"
    private var applicationContext: Context? = null
    private var watchTracker: PlaybackWatchTracker? = null

    private fun buildPlaybackMediaItem(videoUri: android.net.Uri): MediaItem {
        return SubtitleUtils.buildMediaItem(
            videoUri = videoUri,
            subtitleUriString = activeSubtitleUri,
            subtitleLanguage = activeSubtitleLanguage
        )
    }

    private fun applySubtitleTrackPreference(player: ExoPlayer, enabled: Boolean) {
        SubtitleUtils.applyUploadedSubtitleSelection(
            player = player,
            enabled = enabled,
            hasUploadedSubtitle = activeSubtitleUri.isNotBlank(),
            preferredLanguage = activeSubtitleLanguage
        )
    }

    fun initializePlayer(
        context: Context,
        movie: Movie,
        initialPositionMs: Long = 0L,
        episodeId: String? = null,
        skipResumePrompt: Boolean = false
    ) {
        applicationContext = context.applicationContext
        activeMovie = movie
        isAutoAdvancing = false
        lastCompletedEpisodeKey = null
        val savedSubtitleStyle = SubtitleStyleStore.getInstance(context).currentStyle()
        if (_uiState.value.subtitleStyle != savedSubtitleStyle) {
            _uiState.value = _uiState.value.copy(subtitleStyle = savedSubtitleStyle)
        }
        val sortedEpisodes = EpisodePlaybackUtils.buildSortedEpisodes(movie)

        val rawEffectiveEpisodeId = episodeId ?: if (sortedEpisodes.isNotEmpty()) sortedEpisodes.firstOrNull()?.id else null
        val preCheckUid = repository.userSession.value.uid.ifBlank { "guest" }
        val hasEpisodeOfflineFile = if (rawEffectiveEpisodeId != null) {
            com.example.data.download.OfflineStoragePaths.findVerifiedFileForUser(
                context = context,
                userId = preCheckUid,
                movieId = movie.id,
                episodeId = rawEffectiveEpisodeId
            ) != null
        } else false
        val hasWholeMovieOfflineFile = if (episodeId == null || episodeId.startsWith("synth_s1_e1_")) {
            com.example.data.download.OfflineStoragePaths.findVerifiedFileForUser(
                context = context,
                userId = preCheckUid,
                movieId = movie.id,
                episodeId = null
            ) != null || ((movie.videoStreamUrl.startsWith("file:") || movie.videoStreamUrl.startsWith("/")) &&
                java.io.File(movie.videoStreamUrl.removePrefix("file://")).let {
                    it.exists() && it.length() >= com.example.data.download.OfflineStoragePaths.MIN_VALID_VIDEO_BYTES
                })
        } else false

        val effectiveEpisodeId = if ((episodeId == null || episodeId.startsWith("synth_s1_e1_")) && !hasEpisodeOfflineFile && hasWholeMovieOfflineFile) {
            null
        } else {
            rawEffectiveEpisodeId
        }
        val isSameMovie = (currentMovieId == movie.id && currentEpisodeId == effectiveEpisodeId)
        currentMovieId = movie.id
        currentEpisodeId = effectiveEpisodeId
        val positionKey = com.example.data.local.WatchHistoryManager.buildPositionKey(movie.id, effectiveEpisodeId)
        val historyMgr = com.example.data.local.WatchHistoryManager.getInstance(context)
        historyMgr.setUser(preCheckUid)
        val savedDiskPos = historyMgr.getResumablePositionMs(preCheckUid, movie.id, effectiveEpisodeId)
        val savedMemPos = moviePositions[positionKey] ?: 0L
        val recoveredPos = if (savedDiskPos >= com.example.data.local.WatchHistoryManager.MIN_RESUME_POSITION_MS) {
            savedDiskPos
        } else if (savedMemPos >= com.example.data.local.WatchHistoryManager.MIN_RESUME_POSITION_MS) {
            savedMemPos
        } else 0L

        val askResume: Boolean
        val resumedBanner: String?
        val targetStartPos: Long
        if (skipResumePrompt) {
            targetStartPos = initialPositionMs.coerceAtLeast(0L)
            askResume = false
            resumedBanner = null
        } else if (initialPositionMs > 0L) {
            saveMoviePosition(positionKey, initialPositionMs)
            targetStartPos = initialPositionMs
            askResume = false
            resumedBanner = if (initialPositionMs >= com.example.data.local.WatchHistoryManager.MIN_RESUME_POSITION_MS) {
                "Resumed from ${com.example.data.local.WatchHistoryManager.formatTimestamp(initialPositionMs)}"
            } else null
        } else if (recoveredPos > 0L) {
            saveMoviePosition(positionKey, recoveredPos)
            targetStartPos = recoveredPos
            askResume = true
            resumedBanner = null
        } else {
            targetStartPos = 0L
            askResume = false
            resumedBanner = null
        }

        // Initialize or update PlaybackWatchTracker for genuine watch time analytics
        val analyticsMgr = AppAnalyticsManager.getInstance(context)
        if (watchTracker == null || !isSameMovie) {
            watchTracker?.onRelease(exoPlayer)
            watchTracker = PlaybackWatchTracker(analyticsMgr).apply {
                startSession(movie.id, targetStartPos)
            }
        }

        // If player already exists for THIS SAME movie, seek to target and apply resume behavior
        if (exoPlayer != null && isSameMovie) {
            exoPlayer?.let { player ->
                if (player.playbackState == Player.STATE_IDLE) {
                    player.prepare()
                }
                if (targetStartPos > 0L && Math.abs(player.currentPosition - targetStartPos) > 1500L) {
                    player.seekTo(targetStartPos)
                }
                player.playWhenReady = !askResume
                if (!askResume) {
                    player.play()
                } else {
                    player.pause()
                }
                _uiState.value = _uiState.value.copy(
                    isLoading = player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_IDLE,
                    isResolvingStreamUrl = false,
                    loadingStage = "Buffering cinema stream...",
                    isPlaying = !askResume,
                    currentPositionMs = if (targetStartPos > 0L) targetStartPos else player.currentPosition.coerceAtLeast(0L),
                    durationMs = player.duration.coerceAtLeast(0L),
                    errorMessage = null,
                    pendingResumePositionMs = if (askResume) targetStartPos else 0L,
                    showResumePrompt = askResume,
                    resumedFromLabel = resumedBanner,
                    currentEpisodeId = effectiveEpisodeId,
                    offlineNextMissingEpisode = null
                )
                if (resumedBanner != null) scheduleResumeBannerDismiss()
                startProgressTracker()
            }
            return
        }

        // If switching from another movie, release the previous player cleanly
        if (exoPlayer != null) {
            exoPlayer?.stop()
            exoPlayer?.clearMediaItems()
            exoPlayer?.release()
            exoPlayer = null
        }

        _uiState.value = _uiState.value.copy(
            isLoading = true,
            isResolvingStreamUrl = true,
            loadingStage = "Preparing video stream...",
            errorMessage = null,
            currentEpisodeId = effectiveEpisodeId,
            offlineNextMissingEpisode = null
        )

        val player = try {
            VideoCacheManager.buildFastPlayer(context)
        } catch (e: Exception) {
            val fallbackFactory = try { VideoCacheManager.buildRenderersFactory(context) } catch (_: Exception) { null }
            if (fallbackFactory != null) {
                ExoPlayer.Builder(context, fallbackFactory).build()
            } else {
                ExoPlayer.Builder(context).build()
            }
        }
        exoPlayer = player

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _uiState.value = _uiState.value.copy(isPlaying = isPlaying)
                if (isPlaying) {
                    watchTracker?.onPlay(player)
                    startControlsHideTimer()
                } else {
                    watchTracker?.onPause(player)
                    persistCurrentPlaybackPosition(commitNow = true)
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                watchTracker?.onSeekDiscontinuity(newPosition.positionMs)
            }

            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                val hasSub = activeSubtitleUri.isNotBlank()
                val enabled = hasSub && !explicitlyDisabledSubtitles && _uiState.value.selectedSubtitle != "Off"
                applySubtitleTrackPreference(player, enabled)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val isLoading = playbackState == Player.STATE_BUFFERING
                val isReady = playbackState == Player.STATE_READY
                if (playbackState == Player.STATE_ENDED && !_uiState.value.showResumePrompt) {
                    activeMovie?.let { m ->
                        val completedEpId = currentEpisodeId
                        val posKey = com.example.data.local.WatchHistoryManager.buildPositionKey(m.id, completedEpId)
                        moviePositions.remove(posKey)
                        applicationContext?.let { ctx ->
                            com.example.data.local.WatchHistoryManager.getInstance(ctx).clearPlaybackPosition(
                                userId = repository.userSession.value.uid,
                                movieId = m.id,
                                episodeId = completedEpId,
                                commitNow = true
                            )
                        }
                        if (!isAutoAdvancing && lastCompletedEpisodeKey != posKey) {
                            lastCompletedEpisodeKey = posKey
                            handleEpisodePlaybackEnded(m, completedEpId)
                        }
                    }
                }
                _uiState.value = _uiState.value.copy(
                    isLoading = isLoading,
                    isResolvingStreamUrl = if (isReady) false else _uiState.value.isResolvingStreamUrl,
                    loadingStage = when {
                        isReady -> ""
                        isLoading && !_uiState.value.isResolvingStreamUrl -> "Buffering cinema stream..."
                        else -> _uiState.value.loadingStage
                    },
                    durationMs = if (isReady) player.duration.coerceAtLeast(0L) else _uiState.value.durationMs,
                    errorMessage = if (isReady) null else _uiState.value.errorMessage
                )
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                val currentUrl = _uiState.value.currentPlaybackUrl
                android.util.Log.e("PlayerViewModel", "Playback error on $currentUrl: ${error.message} (code: ${error.errorCodeName})")
                watchTracker?.onError(error.errorCodeName, error.message)

                val activeEpId = currentEpisodeId ?: episodeId

                // 1. If playing a local offline file failed:
                // Never delete the user's already-downloaded file!
                // First normalize schemeless paths or check Room for another verified local copy,
                // and only attempt online fallback if the device actually has internet connectivity.
                if (currentUrl.startsWith("file://") || currentUrl.startsWith("/") || currentUrl.startsWith("content://")) {
                    viewModelScope.launch {
                        if (currentUrl.startsWith("/")) {
                            val normalizedUri = android.net.Uri.fromFile(java.io.File(currentUrl)).toString()
                            if (normalizedUri != currentUrl) {
                                _uiState.value = _uiState.value.copy(
                                    isOfflinePlayback = true,
                                    currentPlaybackUrl = normalizedUri,
                                    errorMessage = null,
                                    isLoading = true,
                                    loadingStage = "Preparing offline playback..."
                                )
                                player.setMediaItem(buildPlaybackMediaItem(android.net.Uri.parse(normalizedUri)))
                                applySubtitleTrackPreference(player, activeSubtitleUri.isNotBlank() && !explicitlyDisabledSubtitles)
                                player.prepare()
                                player.playWhenReady = true
                                return@launch
                            }
                        }

                        val currentUid = repository.userSession.value.uid
                        val downloadMgr = repository.getDownloadManager(context)
                        val altLocalUri = (if (!activeEpId.isNullOrBlank()) {
                            downloadMgr.getVerifiedOfflinePlaybackUri(movie.id, activeEpId, currentUid)
                        } else null) ?: downloadMgr.getVerifiedOfflinePlaybackUri(movie.id, null, currentUid)

                        if (altLocalUri != null && altLocalUri != currentUrl) {
                            _uiState.value = _uiState.value.copy(
                                isOfflinePlayback = true,
                                currentPlaybackUrl = altLocalUri,
                                errorMessage = null,
                                isLoading = true,
                                loadingStage = "Preparing offline playback..."
                            )
                            player.setMediaItem(buildPlaybackMediaItem(normalizeMediaUri(altLocalUri)))
                            applySubtitleTrackPreference(player, activeSubtitleUri.isNotBlank() && !explicitlyDisabledSubtitles)
                            player.prepare()
                            player.playWhenReady = true
                            return@launch
                        }

                        if (isNetworkAvailable(context)) {
                            val onlineUrl = if (activeEpId != null) {
                                val ep = movie.episodes.firstOrNull { it.id == activeEpId }
                                if (ep != null) repository.resolveEpisodeOnlineStreamUri(movie, ep) else repository.resolveOnlineStreamUri(movie)
                            } else {
                                repository.resolveOnlineStreamUri(movie)
                            }
                            if (onlineUrl.startsWith("http://") || onlineUrl.startsWith("https://")) {
                                _uiState.value = _uiState.value.copy(
                                    isOfflinePlayback = false,
                                    currentPlaybackUrl = onlineUrl,
                                    errorMessage = null,
                                    isLoading = true
                                )
                                player.setMediaItem(buildPlaybackMediaItem(android.net.Uri.parse(onlineUrl)))
                                applySubtitleTrackPreference(player, activeSubtitleUri.isNotBlank() && !explicitlyDisabledSubtitles)
                                player.prepare()
                                player.playWhenReady = true
                                return@launch
                            }
                        }

                        val localDiagnostic = StreamDiagnosticInfo(
                            streamUrl = currentUrl,
                            errorCodeName = error.errorCodeName,
                            failureSummary = "Unable to play this downloaded video file.",
                            brokenLayer = "Offline Playback",
                            actionGuide = "The downloaded file is preserved on your device. Tap Retry to try again."
                        )
                        _uiState.value = _uiState.value.copy(
                            isPlaying = false,
                            isLoading = false,
                            isResolvingStreamUrl = false,
                            isOfflinePlayback = true,
                            errorMessage = localDiagnostic.failureSummary,
                            streamDiagnostic = localDiagnostic
                        )
                    }
                    return
                }

                // Analyze root cause and HTTP response codes
                var httpCode: Int? = null
                var currCause: Throwable? = error.cause
                while (currCause != null) {
                    if (currCause is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
                        httpCode = currCause.responseCode
                        break
                    }
                    currCause = currCause.cause
                }

                val isNetworkError = error.errorCodeName.contains("NETWORK", ignoreCase = true) ||
                        error.errorCodeName.contains("TIMEOUT", ignoreCase = true) ||
                        error.message?.contains("Unable to connect", ignoreCase = true) == true ||
                        error.message?.contains("UnknownHost", ignoreCase = true) == true

                val diagnostic = when {
                    isNetworkError -> StreamDiagnosticInfo(
                        streamUrl = currentUrl,
                        httpStatusCode = httpCode,
                        errorCodeName = error.errorCodeName,
                        failureSummary = "Please check your internet connection.",
                        brokenLayer = "Network Connection",
                        actionGuide = "Make sure your device is connected to the internet and tap Retry."
                    )
                    httpCode == 404 -> StreamDiagnosticInfo(
                        streamUrl = currentUrl,
                        httpStatusCode = 404,
                        errorCodeName = error.errorCodeName,
                        failureSummary = "This video is currently unavailable.",
                        brokenLayer = "Video Stream",
                        actionGuide = "The video file cannot be reached online. You can select a local video file or try again later."
                    )
                    httpCode == 403 -> StreamDiagnosticInfo(
                        streamUrl = currentUrl,
                        httpStatusCode = 403,
                        errorCodeName = error.errorCodeName,
                        failureSummary = "Video playback is temporarily restricted.",
                        brokenLayer = "Stream Access",
                        actionGuide = "Please tap Retry in a moment or select another title."
                    )
                    else -> StreamDiagnosticInfo(
                        streamUrl = currentUrl,
                        httpStatusCode = httpCode,
                        errorCodeName = error.errorCodeName,
                        failureSummary = "Unable to play video right now.",
                        brokenLayer = "Video Playback",
                        actionGuide = "Please tap Retry or select a video file from your device."
                    )
                }

                // 2. If it was playing an online stream, attempt offline failover or alternative stream:
                viewModelScope.launch {
                    val fallbackOffline = try {
                        val currentUid = repository.userSession.value.uid
                        val downloadMgr = repository.getDownloadManager(context)
                        (if (!activeEpId.isNullOrBlank()) {
                            downloadMgr.getVerifiedOfflinePlaybackUri(movie.id, activeEpId, currentUid)
                        } else null) ?: if (activeEpId.isNullOrBlank() || activeEpId.startsWith("synth_s1_e1_")) {
                            downloadMgr.getVerifiedOfflinePlaybackUri(movie.id, null, currentUid)
                        } else null
                    } catch (_: Exception) { null }
                    if (fallbackOffline != null && fallbackOffline != currentUrl) {
                        android.util.Log.i("PlayerViewModel", "Switching to verified offline video: $fallbackOffline")
                        _uiState.value = _uiState.value.copy(
                            isOfflinePlayback = true,
                            currentPlaybackUrl = fallbackOffline,
                            errorMessage = null,
                            streamDiagnostic = null,
                            isLoading = true,
                            loadingStage = "Playing offline video..."
                        )
                        player.setMediaItem(buildPlaybackMediaItem(normalizeMediaUri(fallbackOffline)))
                        player.prepare()
                        player.playWhenReady = true
                        return@launch
                    }

                    if (activeEpId == null) {
                        val fallbackUrl = repository.resolveOnlineStreamUri(movie, excludeUrl = currentUrl)
                        if (fallbackUrl.isNotBlank() && fallbackUrl != currentUrl) {
                            android.util.Log.w("PlayerViewModel", "Switching to verified stream source: $fallbackUrl")
                            _uiState.value = _uiState.value.copy(
                                currentPlaybackUrl = fallbackUrl,
                                errorMessage = null,
                                streamDiagnostic = null,
                                isLoading = true,
                                loadingStage = "Buffering cinema stream..."
                            )
                            player.setMediaItem(buildPlaybackMediaItem(android.net.Uri.parse(fallbackUrl)))
                            player.prepare()
                            player.playWhenReady = true
                            return@launch
                        }
                    } else {
                        // For a specific episode: NEVER fall back to Episode 1 / Movie stream URL!
                        val targetEp = movie.episodes.firstOrNull { it.id == activeEpId }
                        val epNumber = targetEp?.episodeNumber ?: 2
                        val epTitle = targetEp?.title ?: "Episode $epNumber"
                        val isLocal = currentUrl.startsWith("content:") || currentUrl.startsWith("file:")
                        val diagnosticMsg = if (isLocal) {
                            "Unable to read local video file for $epTitle. Tap 'Select Video' below to choose the file again from your device."
                        } else {
                            "Cloud stream for $epTitle is not available yet. Tap 'Select Video' to play from your device or wait for upload."
                        }
                        _uiState.value = _uiState.value.copy(
                            isPlaying = false,
                            isLoading = false,
                            errorMessage = diagnosticMsg,
                            streamDiagnostic = diagnostic.copy(failureSummary = diagnosticMsg)
                        )
                        return@launch
                    }

                    _uiState.value = _uiState.value.copy(
                        isPlaying = false,
                        isLoading = false,
                        errorMessage = diagnostic.failureSummary,
                        streamDiagnostic = diagnostic
                    )
                }
            }
        })

        // Always verify offline availability from Room + all storage paths BEFORE picking an online URL
        val targetEpisode = if (effectiveEpisodeId != null) {
            sortedEpisodes.firstOrNull { it.id == effectiveEpisodeId }
        } else {
            null
        }
        activeEpisode = targetEpisode

        viewModelScope.launch {
            val currentUid = repository.userSession.value.uid
            val downloadMgr = repository.getDownloadManager(context)

            val verifiedEpisodeOffline = if (effectiveEpisodeId != null) {
                downloadMgr.getVerifiedOfflinePlaybackUri(movie.id, effectiveEpisodeId, currentUid)
            } else null

            val allowWholeMovieCheck = episodeId == null ||
                effectiveEpisodeId.isNullOrBlank() ||
                effectiveEpisodeId.startsWith("synth_s1_e1_") ||
                (targetEpisode?.seasonNumber == 1 && targetEpisode.episodeNumber == 1)

            val verifiedWholeOffline = if (verifiedEpisodeOffline == null && allowWholeMovieCheck) {
                downloadMgr.getVerifiedOfflinePlaybackUri(movie.id, null, currentUid)
            } else null

            val explicitLocalUri = if (verifiedEpisodeOffline == null && verifiedWholeOffline == null) {
                val rawExplicit = when {
                    targetEpisode != null && (targetEpisode.videoStreamUrl.startsWith("content:") || targetEpisode.videoStreamUrl.startsWith("file:") || targetEpisode.videoStreamUrl.startsWith("/")) -> targetEpisode.videoStreamUrl
                    targetEpisode == null && (movie.videoStreamUrl.startsWith("content:") || movie.videoStreamUrl.startsWith("file:") || movie.videoStreamUrl.startsWith("/")) -> movie.videoStreamUrl
                    else -> ""
                }
                if (rawExplicit.startsWith("content:")) {
                    rawExplicit
                } else if (rawExplicit.isNotBlank()) {
                    val f = java.io.File(rawExplicit.removePrefix("file://"))
                    if (f.exists() && f.length() >= 1024 * 1024L && (f.absolutePath.contains("/users/$currentUid/") || f.absolutePath.contains("/$currentUid/"))) {
                        android.net.Uri.fromFile(f).toString()
                    } else null
                } else null
            } else null

            val offlineUri = verifiedEpisodeOffline ?: verifiedWholeOffline ?: explicitLocalUri

            val playbackUrl = if (!offlineUri.isNullOrBlank()) {
                if (verifiedEpisodeOffline == null && verifiedWholeOffline != null) {
                    currentEpisodeId = null
                    activeEpisode = null
                }
                offlineUri
            } else {
                _uiState.value = _uiState.value.copy(
                    isResolvingStreamUrl = true,
                    loadingStage = "Resolving video stream..."
                )
                if (targetEpisode != null) {
                    val epKey = targetEpisode.videoKey
                    val epStream = targetEpisode.videoStreamUrl
                    val candidate = when {
                        epKey.isNotBlank() || epStream.isNotBlank() -> R2UrlUtils.canonicalizeStreamUrl(epStream, epKey)
                        targetEpisode.seasonNumber == 1 && targetEpisode.episodeNumber == 1 && movie.videoStreamUrl.isNotBlank() -> {
                            R2UrlUtils.canonicalizeStreamUrl(movie.videoStreamUrl, movie.videoKey)
                        }
                        else -> ""
                    }
                    candidate.ifBlank { repository.resolveEpisodeOnlineStreamUri(movie, targetEpisode) }
                } else {
                    val candidate = R2UrlUtils.canonicalizeStreamUrl(movie.videoStreamUrl, movie.videoKey)
                    candidate.ifBlank { repository.resolveOnlineStreamUri(movie) }
                }
            }

            if (playbackUrl.isBlank()) {
                val label = targetEpisode?.title ?: movie.title
                _uiState.value = _uiState.value.copy(
                    isPlaying = false,
                    isLoading = false,
                    isResolvingStreamUrl = false,
                    errorMessage = "No video stream is available for '$label'. Please upload a video or configure a stream URL."
                )
                return@launch
            }

            val isOffline = playbackUrl.startsWith("file:") || playbackUrl.startsWith("/") || playbackUrl.startsWith("content:")
            val mediaUri = normalizeMediaUri(playbackUrl)
            val normalizedPlaybackUrl = mediaUri.toString()

            val subEpId = currentEpisodeId
            activeSubtitleUri = repository.resolveSubtitleUri(movie, context, subEpId)
            val resolvedSubEp = subEpId?.let { id -> sortedEpisodes.firstOrNull { it.id == id } }
            activeSubtitleLanguage = (resolvedSubEp?.subtitleLanguage?.ifBlank { null } ?: movie.subtitleLanguage).ifBlank { "en" }
            val hasSubtitle = activeSubtitleUri.isNotBlank()
            val enableSubtitles = hasSubtitle && !explicitlyDisabledSubtitles

            _uiState.value = _uiState.value.copy(
                currentEpisodeId = currentEpisodeId,
                isOfflinePlayback = isOffline,
                currentPlaybackUrl = normalizedPlaybackUrl,
                isResolvingStreamUrl = false,
                isLoading = true,
                loadingStage = if (isOffline) "Preparing offline playback..." else "Buffering cinema stream...",
                errorMessage = null,
                availableSubtitles = if (hasSubtitle) listOf("Off", "English") else listOf("Off"),
                selectedSubtitle = if (enableSubtitles) "English" else "Off",
                currentPositionMs = if (targetStartPos > 0L) targetStartPos else _uiState.value.currentPositionMs,
                pendingResumePositionMs = if (askResume) targetStartPos else 0L,
                showResumePrompt = askResume,
                resumedFromLabel = resumedBanner,
                offlineNextMissingEpisode = null
            )

            player.setMediaItem(buildPlaybackMediaItem(mediaUri), targetStartPos.coerceAtLeast(0L))
            applySubtitleTrackPreference(player, enableSubtitles)
            player.prepare()
            player.playWhenReady = !askResume
            if (!askResume) {
                player.play()
                if (resumedBanner != null) scheduleResumeBannerDismiss()
            }

            startProgressTracker()
        }
    }

    fun confirmResumePlayback() {
        val resumePos = _uiState.value.pendingResumePositionMs
        val label = if (resumePos > 0L) {
            "Resumed from ${com.example.data.local.WatchHistoryManager.formatTimestamp(resumePos)}"
        } else null
        _uiState.value = _uiState.value.copy(
            showResumePrompt = false,
            pendingResumePositionMs = 0L,
            resumedFromLabel = label,
            isPlaying = true
        )
        exoPlayer?.let { player ->
            if (resumePos > 0L && Math.abs(player.currentPosition - resumePos) > 1500L) {
                player.seekTo(resumePos)
            }
            player.playWhenReady = true
            player.play()
        }
        if (label != null) scheduleResumeBannerDismiss()
        startControlsHideTimer()
    }

    fun restartPlaybackFromBeginning() {
        isAutoAdvancing = false
        lastCompletedEpisodeKey = null
        _uiState.value = _uiState.value.copy(
            showResumePrompt = false,
            pendingResumePositionMs = 0L,
            resumedFromLabel = null,
            offlineNextMissingEpisode = null,
            currentPositionMs = 0L,
            isPlaying = true
        )
        val movie = activeMovie
        val epId = currentEpisodeId
        if (movie != null) {
            val posKey = com.example.data.local.WatchHistoryManager.buildPositionKey(movie.id, epId)
            moviePositions.remove(posKey)
            applicationContext?.let { ctx ->
                com.example.data.local.WatchHistoryManager.getInstance(ctx).clearPlaybackPosition(
                    userId = repository.userSession.value.uid,
                    movieId = movie.id,
                    episodeId = epId,
                    commitNow = true
                )
            }
        }
        exoPlayer?.let { player ->
            player.seekTo(0L)
            player.playWhenReady = true
            player.play()
        }
        startControlsHideTimer()
    }

    private fun handleEpisodePlaybackEnded(movie: Movie, completedEpisodeId: String?) {
        val nextEp = EpisodePlaybackUtils.resolveNextEpisode(movie, completedEpisodeId) ?: return
        val ctx = applicationContext ?: return
        // Autoplay-next setting off: stop at the end; manual Next still works.
        if (!com.example.data.local.AppSettingsPreferences.getInstance(ctx).settings.value.autoplayNext) {
            _uiState.value = _uiState.value.copy(isPlaying = false, isLoading = false)
            return
        }
        val player = exoPlayer ?: return
        isAutoAdvancing = true

        viewModelScope.launch {
            try {
                val currentUid = repository.userSession.value.uid
                val offlineUri = repository.getDownloadManager(ctx)
                    .getVerifiedOfflinePlaybackUri(movie.id, nextEp.id, currentUid)

                // Guard against player release or movie switch while checking Room/disk
                if (activeMovie?.id != movie.id || exoPlayer !== player) {
                    return@launch
                }

                if (!offlineUri.isNullOrBlank()) {
                    currentEpisodeId = nextEp.id
                    activeEpisode = nextEp
                    activeMovie = movie
                    lastCompletedEpisodeKey = null

                    val analyticsMgr = AppAnalyticsManager.getInstance(ctx)
                    watchTracker?.onRelease(player)
                    watchTracker = PlaybackWatchTracker(analyticsMgr).apply {
                        startSession(movie.id, 0L)
                    }

                    val mediaUri = normalizeMediaUri(offlineUri)
                    val normalizedPlaybackUrl = mediaUri.toString()
                    activeSubtitleUri = repository.resolveSubtitleUri(movie, ctx, nextEp.id)
                    activeSubtitleLanguage = (nextEp.subtitleLanguage.ifBlank { null } ?: movie.subtitleLanguage).ifBlank { "en" }
                    val hasSubtitle = activeSubtitleUri.isNotBlank()
                    val enableSubtitles = hasSubtitle && !explicitlyDisabledSubtitles

                    _uiState.value = _uiState.value.copy(
                        currentEpisodeId = nextEp.id,
                        isOfflinePlayback = true,
                        currentPlaybackUrl = normalizedPlaybackUrl,
                        isResolvingStreamUrl = false,
                        isLoading = true,
                        loadingStage = "Preparing offline playback...",
                        errorMessage = null,
                        streamDiagnostic = null,
                        availableSubtitles = if (hasSubtitle) listOf("Off", "English") else listOf("Off"),
                        selectedSubtitle = if (enableSubtitles) "English" else "Off",
                        currentPositionMs = 0L,
                        pendingResumePositionMs = 0L,
                        showResumePrompt = false,
                        resumedFromLabel = null,
                        offlineNextMissingEpisode = null,
                        autoAdvancedBanner = EpisodePlaybackUtils.formatAutoAdvanceBanner(nextEp)
                    )

                    player.setMediaItem(buildPlaybackMediaItem(mediaUri), 0L)
                    applySubtitleTrackPreference(player, enableSubtitles)
                    player.prepare()
                    player.playWhenReady = true
                    player.play()
                    scheduleAutoAdvanceBannerDismiss()
                    startProgressTracker()
                } else {
                    _uiState.value = _uiState.value.copy(
                        isPlaying = false,
                        isLoading = false,
                        isResolvingStreamUrl = false,
                        offlineNextMissingEpisode = nextEp
                    )
                }
            } finally {
                isAutoAdvancing = false
            }
        }
    }

    fun dismissOfflineNextNotice() {
        _uiState.value = _uiState.value.copy(offlineNextMissingEpisode = null)
    }

    fun playNextEpisodeOnline(context: Context) {
        val movie = activeMovie ?: return
        val nextEp = _uiState.value.offlineNextMissingEpisode ?: return
        _uiState.value = _uiState.value.copy(offlineNextMissingEpisode = null)
        initializePlayer(
            context = context,
            movie = movie,
            initialPositionMs = 0L,
            episodeId = nextEp.id,
            skipResumePrompt = true
        )
    }

    private fun scheduleAutoAdvanceBannerDismiss() {
        autoAdvanceBannerJob?.cancel()
        autoAdvanceBannerJob = viewModelScope.launch {
            delay(3000)
            _uiState.value = _uiState.value.copy(autoAdvancedBanner = null)
        }
    }

    private fun scheduleResumeBannerDismiss() {
        resumeBannerDismissJob?.cancel()
        resumeBannerDismissJob = viewModelScope.launch {
            delay(3500)
            _uiState.value = _uiState.value.copy(resumedFromLabel = null)
        }
    }

    private fun persistCurrentPlaybackPosition(commitNow: Boolean = false) {
        if (_uiState.value.showResumePrompt) return
        val player = exoPlayer ?: return
        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = player.duration.coerceAtLeast(0L)
        val m = activeMovie ?: return
        if (pos < 1000L) return

        val posKey = com.example.data.local.WatchHistoryManager.buildPositionKey(m.id, currentEpisodeId)
        val ctx = applicationContext ?: return
        val currentUid = repository.userSession.value.uid
        val mgr = com.example.data.local.WatchHistoryManager.getInstance(ctx)
        if (com.example.data.local.WatchHistoryManager.isPlaybackCompleted(pos, dur)) {
            moviePositions.remove(posKey)
            mgr.clearPlaybackPosition(
                userId = currentUid,
                movieId = m.id,
                episodeId = currentEpisodeId,
                commitNow = commitNow
            )
            return
        }
        moviePositions[posKey] = pos
        mgr.recordWatchProgress(
            userId = currentUid,
            movie = m,
            episode = activeEpisode,
            positionMs = pos,
            durationMs = dur,
            commitNow = commitNow
        )
    }

    private fun normalizeMediaUri(rawPathOrUri: String): android.net.Uri {
        val trimmed = rawPathOrUri.trim()
        return if (trimmed.startsWith("/")) {
            android.net.Uri.fromFile(java.io.File(trimmed))
        } else if (trimmed.startsWith("file://")) {
            android.net.Uri.fromFile(java.io.File(trimmed.removePrefix("file://")))
        } else {
            android.net.Uri.parse(trimmed)
        }
    }

    private fun isNetworkAvailable(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    fun retryPlayback(context: Context, movie: Movie, episodeId: String? = currentEpisodeId) {
        lastCompletedEpisodeKey = null
        _uiState.value = _uiState.value.copy(
            isLoading = true,
            isResolvingStreamUrl = true,
            loadingStage = "Reconnecting stream...",
            errorMessage = null,
            offlineNextMissingEpisode = null
        )
        exoPlayer?.let { player ->
            viewModelScope.launch {
                _uiState.value = _uiState.value.copy(
                    loadingStage = "Buffering cinema stream..."
                )
                val playbackUrl = repository.resolvePlaybackUri(movie, context, episodeId)
                if (playbackUrl.isBlank()) {
                    val targetEp = movie.episodes.firstOrNull { it.id == episodeId }
                    val epTitle = targetEp?.title ?: if (episodeId != null) "Episode ${targetEp?.episodeNumber ?: 2}" else movie.title
                    _uiState.value = _uiState.value.copy(
                        isPlaying = false,
                        isLoading = false,
                        isResolvingStreamUrl = false,
                        errorMessage = "No video stream is available for '$epTitle'. Tap 'Select Video' to pick a local file from your device."
                    )
                    return@launch
                }
                val isOffline = playbackUrl.startsWith("file:") || playbackUrl.startsWith("/") || playbackUrl.startsWith("content:")
                val positionKey = if (episodeId != null) "${movie.id}_ep_${episodeId}" else movie.id
                val resumePos = getMovieLastPosition(positionKey)

                activeSubtitleUri = repository.resolveSubtitleUri(movie, context, episodeId)
                val targetSubEp = episodeId?.let { id -> movie.episodes.firstOrNull { it.id == id } }
                activeSubtitleLanguage = (targetSubEp?.subtitleLanguage?.ifBlank { null } ?: movie.subtitleLanguage).ifBlank { "en" }
                val hasSubtitle = activeSubtitleUri.isNotBlank()
                val enableSubtitles = hasSubtitle && !explicitlyDisabledSubtitles

                _uiState.value = _uiState.value.copy(
                    currentEpisodeId = episodeId,
                    isOfflinePlayback = isOffline,
                    currentPlaybackUrl = playbackUrl,
                    isResolvingStreamUrl = false,
                    loadingStage = if (isOffline) "Preparing offline playback..." else "Buffering cinema stream...",
                    errorMessage = null,
                    availableSubtitles = if (hasSubtitle) listOf("Off", "English") else listOf("Off"),
                    selectedSubtitle = if (enableSubtitles) "English" else "Off",
                    offlineNextMissingEpisode = null
                )
                val mediaUri = if (playbackUrl.startsWith("/")) {
                    android.net.Uri.fromFile(java.io.File(playbackUrl))
                } else {
                    android.net.Uri.parse(playbackUrl)
                }
                player.setMediaItem(buildPlaybackMediaItem(mediaUri))
                applySubtitleTrackPreference(player, enableSubtitles)
                if (resumePos > 0L) {
                    player.seekTo(resumePos)
                }
                player.prepare()
                player.playWhenReady = true
            }
        }
    }

    fun playLocalEpisodeUri(context: Context, movie: Movie, episodeId: String, uri: android.net.Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) { }

        viewModelScope.launch {
            val updatedEpisodes = movie.episodes.map { ep ->
                if (ep.id == episodeId) ep.copy(videoStreamUrl = uri.toString()) else ep
            }
            val updatedMovie = movie.copy(episodes = updatedEpisodes)
            try {
                repository.updateMovie(updatedMovie)
            } catch (e: Exception) {
                android.util.Log.w("PlayerViewModel", "Failed to persist local episode URI: ${e.message}")
            }

            lastCompletedEpisodeKey = null
            currentMovieId = movie.id
            currentEpisodeId = episodeId
            activeMovie = updatedMovie
            activeEpisode = updatedMovie.episodes.firstOrNull { it.id == episodeId }
            activeSubtitleUri = repository.resolveSubtitleUri(updatedMovie, context, episodeId)
            activeSubtitleLanguage = (activeEpisode?.subtitleLanguage?.ifBlank { null } ?: updatedMovie.subtitleLanguage).ifBlank { "en" }
            val hasSubtitle = activeSubtitleUri.isNotBlank()
            val enableSubtitles = hasSubtitle && !explicitlyDisabledSubtitles

            _uiState.value = _uiState.value.copy(
                currentEpisodeId = episodeId,
                isOfflinePlayback = true,
                currentPlaybackUrl = uri.toString(),
                isResolvingStreamUrl = false,
                isLoading = true,
                loadingStage = "Playing local episode video...",
                errorMessage = null,
                streamDiagnostic = null,
                availableSubtitles = if (hasSubtitle) listOf("Off", "English") else listOf("Off"),
                selectedSubtitle = if (enableSubtitles) "English" else "Off",
                offlineNextMissingEpisode = null
            )

            exoPlayer?.let { player ->
                player.setMediaItem(buildPlaybackMediaItem(uri))
                applySubtitleTrackPreference(player, enableSubtitles)
                player.prepare()
                player.playWhenReady = true
                player.play()
                startProgressTracker()
            }
        }
    }

    private fun startProgressTracker() {
        progressTrackerJob?.cancel()
        progressTrackerJob = viewModelScope.launch {
            var tickCount = 0
            while (true) {
                exoPlayer?.let { player ->
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val dur = player.duration.coerceAtLeast(0L)
                    watchTracker?.onProgressTick(player)
                    if (!_uiState.value.showResumePrompt && (player.playbackState == Player.STATE_READY || pos > 0L)) {
                        _uiState.value = _uiState.value.copy(
                            currentPositionMs = pos,
                            bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L),
                            durationMs = dur
                        )
                    } else if (dur > 0L) {
                        _uiState.value = _uiState.value.copy(durationMs = dur)
                    }
                    activeMovie?.let { m ->
                        if (!_uiState.value.showResumePrompt && pos > 0L) {
                            val posKey = com.example.data.local.WatchHistoryManager.buildPositionKey(m.id, currentEpisodeId)
                            moviePositions[posKey] = pos
                        }
                    }
                    // Record watch history locally every ~2.4 seconds (8 ticks) or if near end
                    tickCount++
                    if (tickCount % 8 == 0 || (dur > 0L && pos >= dur - 1000L)) {
                        persistCurrentPlaybackPosition(commitNow = false)
                    }
                }
                delay(300)
            }
        }
    }

    fun pause() {
        exoPlayer?.pause()
        exoPlayer?.let { player ->
            watchTracker?.onPause(player)
            persistCurrentPlaybackPosition(commitNow = true)
        }
        _uiState.value = _uiState.value.copy(isPlaying = false)
        showControls(keepVisible = true)
    }

    fun play() {
        exoPlayer?.play()
        exoPlayer?.let { watchTracker?.onPlay(it) }
        _uiState.value = _uiState.value.copy(isPlaying = true)
        startControlsHideTimer()
    }

    fun togglePlayPause() {
        exoPlayer?.let { player ->
            if (player.isPlaying) {
                pause()
            } else {
                play()
            }
        }
    }

    fun toggleControls() {
        val newVisibility = !_uiState.value.controlsVisible
        _uiState.value = _uiState.value.copy(controlsVisible = newVisibility)
        if (newVisibility && (_uiState.value.isPlaying)) {
            startControlsHideTimer()
        }
    }

    fun hideControls() {
        controlsTimeoutJob?.cancel()
        _uiState.value = _uiState.value.copy(controlsVisible = false)
    }

    fun showControls(keepVisible: Boolean = false) {
        _uiState.value = _uiState.value.copy(controlsVisible = true)
        if (!keepVisible && _uiState.value.isPlaying) {
            startControlsHideTimer()
        }
    }

    fun restartControlsHideTimer() {
        if (_uiState.value.isPlaying) {
            startControlsHideTimer()
        }
    }

    private fun startControlsHideTimer() {
        controlsTimeoutJob?.cancel()
        controlsTimeoutJob = viewModelScope.launch {
            delay(2800) // 2.8 seconds auto-hide
            if (_uiState.value.isPlaying) {
                _uiState.value = _uiState.value.copy(controlsVisible = false)
            }
        }
    }

    fun seekTo(positionMs: Long) {
        lastCompletedEpisodeKey = null
        exoPlayer?.seekTo(positionMs)
        _uiState.value = _uiState.value.copy(
            currentPositionMs = positionMs,
            showResumePrompt = false,
            pendingResumePositionMs = 0L,
            offlineNextMissingEpisode = null
        )
        persistCurrentPlaybackPosition(commitNow = false)
        restartControlsHideTimer()
    }

    fun seekRelative(seconds: Int, isForward: Boolean) {
        exoPlayer?.let { player ->
            lastCompletedEpisodeKey = null
            val maxDur = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
            val target = (player.currentPosition + (seconds * 1000L)).coerceIn(0L, maxDur)
            player.seekTo(target)

            val currentSeconds = if (_uiState.value.doubleTapSeek?.isForward == isForward) {
                ((_uiState.value.doubleTapSeek?.seconds ?: 0) + Math.abs(seconds)).coerceAtMost(90)
            } else {
                Math.abs(seconds)
            }

            _uiState.value = _uiState.value.copy(
                doubleTapSeek = DoubleTapSeekState(isForward = isForward, visible = true, seconds = currentSeconds),
                currentPositionMs = target,
                showResumePrompt = false,
                pendingResumePositionMs = 0L,
                offlineNextMissingEpisode = null
            )
            persistCurrentPlaybackPosition(commitNow = false)

            doubleTapDismissJob?.cancel()
            doubleTapDismissJob = viewModelScope.launch {
                delay(800)
                _uiState.value = _uiState.value.copy(doubleTapSeek = null)
            }
        }
    }

    // Vertical Gesture & Direct Controls (Volume & Brightness)
    fun onVolumeDragStart(context: Context) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat().coerceAtLeast(1f)
        val currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
        accumulatedVolume = (currentVolume / maxVolume).coerceIn(0f, 1f)
        _uiState.value = _uiState.value.copy(
            showVolumeHud = true,
            showBrightnessHud = false,
            volumeLevel = accumulatedVolume
        )
    }

    fun onVolumeSwipe(deltaRatio: Float, context: Context) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat().coerceAtLeast(1f)
        if (accumulatedVolume < 0f) {
            val currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
            accumulatedVolume = (currentVolume / maxVolume).coerceIn(0f, 1f)
        }

        // Apply smooth sensitivity multiplier
        accumulatedVolume = (accumulatedVolume + (deltaRatio * 1.35f)).coerceIn(0f, 1f)
        val targetIndex = Math.round(accumulatedVolume * maxVolume).toInt().coerceIn(0, maxVolume.toInt())

        try {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0)
        } catch (e: Exception) {
            android.util.Log.w("PlayerViewModel", "Error setting stream volume: ${e.message}")
        }
        try {
            exoPlayer?.volume = accumulatedVolume
        } catch (e: Exception) {
            // Ignore if volume setting not supported
        }

        _uiState.value = _uiState.value.copy(
            showVolumeHud = true,
            showBrightnessHud = false,
            volumeLevel = accumulatedVolume
        )
        scheduleHudDismiss()
    }

    fun setVolumeDirect(normalized: Float, context: Context) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat().coerceAtLeast(1f)
        accumulatedVolume = normalized.coerceIn(0f, 1f)
        val targetIndex = Math.round(accumulatedVolume * maxVolume).toInt().coerceIn(0, maxVolume.toInt())
        try {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0)
        } catch (e: Exception) {
            android.util.Log.w("PlayerViewModel", "Error direct volume: ${e.message}")
        }
        _uiState.value = _uiState.value.copy(
            showVolumeHud = true,
            showBrightnessHud = false,
            volumeLevel = accumulatedVolume
        )
        scheduleHudDismiss()
    }

    fun onBrightnessDragStart(window: Window?) {
        window ?: return
        val cur = window.attributes.screenBrightness
        accumulatedBrightness = if (cur < 0f) 0.5f else cur.coerceIn(0.05f, 1.0f)
        _uiState.value = _uiState.value.copy(
            showBrightnessHud = true,
            showVolumeHud = false,
            brightnessLevel = accumulatedBrightness
        )
    }

    fun onBrightnessSwipe(deltaRatio: Float, window: Window?) {
        window ?: return
        if (accumulatedBrightness < 0f) {
            val cur = window.attributes.screenBrightness
            accumulatedBrightness = if (cur < 0f) 0.5f else cur.coerceIn(0.05f, 1.0f)
        }

        accumulatedBrightness = (accumulatedBrightness + (deltaRatio * 1.25f)).coerceIn(0.02f, 1.0f)
        val layoutParams = window.attributes
        layoutParams.screenBrightness = accumulatedBrightness
        window.attributes = layoutParams

        _uiState.value = _uiState.value.copy(
            showBrightnessHud = true,
            showVolumeHud = false,
            brightnessLevel = accumulatedBrightness
        )
        scheduleHudDismiss()
    }

    fun setBrightnessDirect(normalized: Float, window: Window?) {
        window ?: return
        accumulatedBrightness = normalized.coerceIn(0.02f, 1.0f)
        val layoutParams = window.attributes
        layoutParams.screenBrightness = accumulatedBrightness
        window.attributes = layoutParams
        _uiState.value = _uiState.value.copy(
            showBrightnessHud = true,
            showVolumeHud = false,
            brightnessLevel = accumulatedBrightness
        )
        scheduleHudDismiss()
    }

    fun onDragEnd() {
        accumulatedVolume = -1f
        accumulatedBrightness = -1f
        scheduleHudDismiss()
    }

    private fun scheduleHudDismiss() {
        hudDismissJob?.cancel()
        hudDismissJob = viewModelScope.launch {
            delay(1400)
            _uiState.value = _uiState.value.copy(
                showVolumeHud = false,
                showBrightnessHud = false
            )
        }
    }

    // Aspect Ratio Cycling
    fun cycleResizeMode() {
        val nextMode = when (_uiState.value.resizeMode) {
            ScreenResizeMode.FIT -> ScreenResizeMode.FILL
            ScreenResizeMode.FILL -> ScreenResizeMode.ZOOM
            ScreenResizeMode.ZOOM -> ScreenResizeMode.FIT
        }
        _uiState.value = _uiState.value.copy(
            resizeMode = nextMode,
            resizeToast = nextMode.label
        )
        viewModelScope.launch {
            delay(1500)
            _uiState.value = _uiState.value.copy(resizeToast = null)
        }
    }

    // Subtitles
    fun selectSubtitle(subtitle: String, context: Context) {
        explicitlyDisabledSubtitles = (subtitle == "Off")
        _uiState.value = _uiState.value.copy(selectedSubtitle = subtitle)
        exoPlayer?.let { player ->
            val enabled = subtitle != "Off"
            applySubtitleTrackPreference(player, enabled)
            val toastText = if (enabled) "English subtitles enabled" else "Subtitles turned off"
            android.widget.Toast.makeText(context, toastText, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    fun openSubtitleCustomizer() {
        controlsTimeoutJob?.cancel()
        applicationContext?.let { ctx ->
            val persisted = SubtitleStyleStore.getInstance(ctx).currentStyle()
            _uiState.value = _uiState.value.copy(subtitleStyle = persisted)
        }
        _uiState.value = _uiState.value.copy(
            showSubtitleCustomizer = true,
            controlsVisible = false
        )
    }

    fun closeSubtitleCustomizer() {
        _uiState.value = _uiState.value.copy(showSubtitleCustomizer = false)
        if (_uiState.value.isPlaying) {
            startControlsHideTimer()
        }
    }

    fun updateSubtitleColor(preset: SubtitleColorPreset) {
        mutateSubtitleStyle { it.copy(colorPreset = preset) }
    }

    fun updateSubtitleFontSize(fontSizeSp: Float) {
        mutateSubtitleStyle {
            it.copy(
                fontSizeSp = fontSizeSp.coerceIn(
                    SubtitleStyleConfig.MIN_FONT_SIZE_SP,
                    SubtitleStyleConfig.MAX_FONT_SIZE_SP
                )
            )
        }
    }

    fun updateSubtitlePosition(bottomPaddingFraction: Float) {
        mutateSubtitleStyle {
            it.copy(
                bottomPaddingFraction = bottomPaddingFraction.coerceIn(
                    SubtitleStyleConfig.MIN_BOTTOM_PADDING_FRACTION,
                    SubtitleStyleConfig.MAX_BOTTOM_PADDING_FRACTION
                )
            )
        }
    }

    fun toggleSubtitleShadow(enabled: Boolean) {
        mutateSubtitleStyle { it.copy(shadowEnabled = enabled) }
    }

    fun toggleSubtitleBackground(enabled: Boolean) {
        mutateSubtitleStyle { it.copy(backgroundEnabled = enabled) }
    }

    fun resetSubtitleStyle() {
        val resetConfig = SubtitleStyleConfig.DEFAULT
        applicationContext?.let { ctx ->
            SubtitleStyleStore.getInstance(ctx).resetToDefault()
        }
        _uiState.value = _uiState.value.copy(subtitleStyle = resetConfig)
    }

    private fun mutateSubtitleStyle(transform: (SubtitleStyleConfig) -> SubtitleStyleConfig) {
        val current = _uiState.value.subtitleStyle
        val updated = transform(current)
        applicationContext?.let { ctx ->
            val store = SubtitleStyleStore.getInstance(ctx)
            store.setStyle(updated)
            _uiState.value = _uiState.value.copy(subtitleStyle = store.currentStyle())
        } ?: run {
            _uiState.value = _uiState.value.copy(subtitleStyle = updated)
        }
    }

    // Playback Speed
    fun setPlaybackSpeed(speed: Float) {
        exoPlayer?.playbackParameters = PlaybackParameters(speed)
        _uiState.value = _uiState.value.copy(playbackSpeed = speed)
    }

    // Lock toggle
    fun toggleLock() {
        val next = !_uiState.value.isLocked
        _uiState.value = _uiState.value.copy(isLocked = next)
        if (!next) {
            showControls()
        } else {
            startControlsHideTimer()
        }
    }

    // Orientation State Machine & Fullscreen
    fun toggleFullscreen() {
        val currentFullscreen = _uiState.value.isFullscreen
        val nextFullscreen = !currentFullscreen
        val nextOrientation = if (nextFullscreen) OrientationMode.USER_LANDSCAPE else OrientationMode.USER_PORTRAIT
        _uiState.value = _uiState.value.copy(
            isFullscreen = nextFullscreen,
            orientationMode = nextOrientation
        )
    }

    fun setFullscreen(fullscreen: Boolean) {
        _uiState.value = _uiState.value.copy(
            isFullscreen = fullscreen,
            orientationMode = if (fullscreen) OrientationMode.USER_LANDSCAPE else OrientationMode.SENSOR
        )
    }

    fun setOrientationMode(mode: OrientationMode) {
        _uiState.value = _uiState.value.copy(
            orientationMode = mode,
            isFullscreen = (mode == OrientationMode.USER_LANDSCAPE)
        )
    }

    fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        val isLandscape = newConfig.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        // If orientation was on sensor mode, follow sensor
        if (_uiState.value.orientationMode == OrientationMode.SENSOR) {
            _uiState.value = _uiState.value.copy(isFullscreen = isLandscape)
        }
    }

    fun releasePlayer(movieId: String? = null) {
        persistCurrentPlaybackPosition(commitNow = true)
        exoPlayer?.let { player ->
            val pos = player.currentPosition.coerceAtLeast(0L)
            if (pos > 0L && !_uiState.value.showResumePrompt) {
                val activeId = currentMovieId ?: movieId
                if (activeId != null) {
                    val posKey = com.example.data.local.WatchHistoryManager.buildPositionKey(activeId, currentEpisodeId)
                    moviePositions[posKey] = pos
                }
            }
        }
        watchTracker?.onRelease(exoPlayer)
        watchTracker = null
        progressTrackerJob?.cancel()
        controlsTimeoutJob?.cancel()
        hudDismissJob?.cancel()
        doubleTapDismissJob?.cancel()
        resumeBannerDismissJob?.cancel()
        autoAdvanceBannerJob?.cancel()
        isAutoAdvancing = false
        lastCompletedEpisodeKey = null
        explicitlyDisabledSubtitles = false
        exoPlayer?.release()
        exoPlayer = null
        currentMovieId = null
        currentEpisodeId = null
        activeMovie = null
        activeEpisode = null
        activeSubtitleUri = ""
        activeSubtitleLanguage = "en"
        _uiState.value = PlayerUiState(
            orientationMode = OrientationMode.USER_LANDSCAPE,
            loadingStage = "Buffering cinema stream...",
            subtitleStyle = applicationContext?.let {
                SubtitleStyleStore.getInstance(it).currentStyle()
            } ?: SubtitleStyleConfig.DEFAULT
        )
    }

    override fun onCleared() {
        super.onCleared()
        releasePlayer()
    }
}
