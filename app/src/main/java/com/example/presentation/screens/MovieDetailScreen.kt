package com.example.presentation.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.util.Rational
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import com.example.presentation.components.Media3GestureOverlay
import com.example.presentation.components.SwahiliDescriptionSection
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.data.local.SubtitleStyleConfig
import com.example.data.local.SubtitleStyleStore
import com.example.data.local.WatchHistoryManager
import com.example.data.repository.MovieRepository
import com.example.domain.model.DownloadItem
import com.example.data.download.EpisodeDownloadProgress
import com.example.domain.model.DownloadStatus
import com.example.domain.model.Episode
import com.example.domain.model.Movie
import com.example.presentation.components.MoviePosterCard
import com.example.presentation.components.SubtitleCustomizerOverlay
import com.example.presentation.viewmodel.DownloadViewModel
import com.example.presentation.viewmodel.PlayerViewModel
import com.example.util.EpisodePlaybackUtils
import com.example.util.MovieCoverUtils
import com.example.util.R2UrlUtils
import com.example.util.SubtitleUtils
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinematicRed
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.VideoCacheManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(UnstableApi::class)
@Composable
fun MovieDetailScreen(
    movie: Movie,
    allMovies: List<Movie> = emptyList(),
    downloadViewModel: DownloadViewModel,
    movieRepository: MovieRepository? = null,
    playerViewModel: PlayerViewModel? = null,
    onBackClick: () -> Unit,
    onPlayFullscreenClick: (Movie, Long, String?) -> Unit,
    onSelectRecommendedMovie: (Movie) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val downloads by downloadViewModel.downloads.collectAsState()
    val episodeProgressMap by downloadViewModel.episodeProgressMap.collectAsState()
    val userSession by downloadViewModel.userSession.collectAsState()
    val downloadItem = downloads.find { it.movieId == movie.id && it.episodeId.isNullOrBlank() }
    val context = LocalContext.current
    val activity = context as? Activity
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()

    val watchHistoryManager = remember { WatchHistoryManager.getInstance(context) }
    val watchHistory by watchHistoryManager.historyFlow.collectAsState()
    val subtitleStyleStore = remember(context) { SubtitleStyleStore.getInstance(context) }
    val subtitleStyle by subtitleStyleStore.styleFlow.collectAsState()
    LaunchedEffect(userSession.uid) {
        watchHistoryManager.setUser(userSession.uid)
    }

    // Dedicated Inline ExoPlayer for instantaneous automatic playback
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var showPlayerControls by remember { mutableStateOf(true) }
    // Screen lock (inline + fullscreen): hides controls, swallows gestures,
    // movie keeps playing; a tap while locked briefly shows only unlock.
    var isLocked by remember(movie.id) { mutableStateOf(false) }
    var showUnlockIcon by remember(movie.id) { mutableStateOf(false) }
    var unlockIconTick by remember(movie.id) { mutableStateOf(0) }
    LaunchedEffect(showUnlockIcon, unlockIconTick) {
        if (showUnlockIcon) {
            delay(1800)
            showUnlockIcon = false
        }
    }
    val revealUnlockIcon: () -> Unit = {
        showUnlockIcon = true
        unlockIconTick++
    }
    var showNextConfirm by remember(movie.id) { mutableStateOf(false) }
    var showInlineSubtitleCustomizer by remember(movie.id) { mutableStateOf(false) }
    var streamError by remember { mutableStateOf<String?>(null) }

    val inlinePlayer = remember(movie.id) {
        val player = try {
            VideoCacheManager.buildFastPlayer(context)
        } catch (e: Exception) {
            ExoPlayer.Builder(context).build()
        }
        player.apply {
            playWhenReady = true
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }

    var isFullscreenManual by rememberSaveable { mutableStateOf(false) }
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isFullscreen = isFullscreenManual || isLandscape
    var currentResizeMode by remember { mutableStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }

    val enterFullscreen: () -> Unit = {
        isFullscreenManual = true
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        if (!inlinePlayer.isPlaying) {
            inlinePlayer.play()
        }
    }

    val exitFullscreen: () -> Unit = {
        isFullscreenManual = false
        activity?.let { act ->
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            val insetsController = WindowCompat.getInsetsController(act.window, act.window.decorView)
            insetsController.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val toggleRotateLandscape: () -> Unit = {
        activity?.let { act ->
            val current = act.requestedOrientation
            if (current == ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE) {
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            } else {
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
            }
        }
    }

    // Intercept hardware/gesture Back: close subtitle customizer first, then exit fullscreen without leaving screen
    BackHandler(enabled = isFullscreen || showInlineSubtitleCustomizer || isLocked) {
        if (isLocked) {
            revealUnlockIcon()
        } else if (showInlineSubtitleCustomizer) {
            showInlineSubtitleCustomizer = false
        } else {
            exitFullscreen()
        }
    }

    // Edge-to-edge immersive flags & keep-screen-on in Fullscreen mode
    LaunchedEffect(isFullscreen) {
        activity?.let { act ->
            val window = act.window
            val insetsController = WindowCompat.getInsetsController(window, window.decorView)
            if (isFullscreen) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                insetsController.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                insetsController.hide(WindowInsetsCompat.Type.systemBars())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    window.attributes = window.attributes.apply {
                        layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
            } else {
                insetsController.show(WindowInsetsCompat.Type.systemBars())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    window.attributes = window.attributes.apply {
                        layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                    }
                }
            }
        }
    }

    // Sort all episodes deterministically by Season, then Episode number
    val sortedEpisodes = remember(movie.episodes, movie.videoStreamUrl) {
        EpisodePlaybackUtils.buildSortedEpisodes(movie)
    }

    // Selected Episode state for series - always defaults to the first chronological episode (Season 1 Episode 1)
    var selectedEpisodeId by remember(movie.id) {
        mutableStateOf(sortedEpisodes.firstOrNull()?.id)
    }

    // Auto-align selected episode if currently selected ID is missing or invalid
    LaunchedEffect(sortedEpisodes) {
        if (sortedEpisodes.isNotEmpty()) {
            val exists = sortedEpisodes.any { it.id == selectedEpisodeId }
            if (!exists || selectedEpisodeId == null) {
                selectedEpisodeId = sortedEpisodes.firstOrNull()?.id
            }
        }
    }

    val activeEpisode = remember(movie.id, selectedEpisodeId, sortedEpisodes) {
        sortedEpisodes.firstOrNull { it.id == selectedEpisodeId } ?: sortedEpisodes.firstOrNull()
    }

    var pendingInlineResumeMs by remember(movie.id, selectedEpisodeId) { mutableLongStateOf(0L) }
    var showInlineResumePrompt by remember(movie.id, selectedEpisodeId) { mutableStateOf(false) }
    var resumeChoiceResolved by remember(movie.id, selectedEpisodeId) { mutableStateOf(false) }
    var resolvedInlineSubtitleUri by remember(movie.id, selectedEpisodeId) { mutableStateOf("") }
    var resolvedInlineSubtitleLang by remember(movie.id, selectedEpisodeId) { mutableStateOf("en") }

    LaunchedEffect(isFullscreen, resolvedInlineSubtitleUri) {
        if (!isFullscreen || resolvedInlineSubtitleUri.isBlank()) {
            showInlineSubtitleCustomizer = false
        }
    }

    var skipResumePromptForEpisodeId by remember(movie.id) { mutableStateOf<String?>(null) }
    var autoAdvancedBanner by remember(movie.id) { mutableStateOf<String?>(null) }
    var offlineNextMissingEpisode by remember(movie.id) { mutableStateOf<Episode?>(null) }
    var lastEndedHandledKey by remember(movie.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(autoAdvancedBanner) {
        if (autoAdvancedBanner != null) {
            delay(3000)
            autoAdvancedBanner = null
        }
    }

    val currentActiveEpisode by rememberUpdatedState(activeEpisode)
    val currentShowInlineResumePrompt by rememberUpdatedState(showInlineResumePrompt)
    val currentUserId by rememberUpdatedState(userSession.uid.ifBlank { "guest" })
    val currentDownloads by rememberUpdatedState(downloads)
    val currentMovie by rememberUpdatedState(movie)

    val flushInlineProgress: (Boolean) -> Unit = { commitNow ->
        val pos = try {
            inlinePlayer.currentPosition.coerceAtLeast(0L)
        } catch (_: Exception) {
            currentPositionMs
        }
        val dur = try {
            inlinePlayer.duration.coerceAtLeast(0L)
        } catch (_: Exception) {
            durationMs
        }
        val ep = currentActiveEpisode
        val uid = currentUserId
        val posKey = WatchHistoryManager.buildPositionKey(movie.id, ep?.id)

        if (!currentShowInlineResumePrompt && pos >= 1000L) {
            if (WatchHistoryManager.isPlaybackCompleted(pos, dur)) {
                playerViewModel?.saveMoviePosition(posKey, 0L)
                watchHistoryManager.clearPlaybackPosition(uid, movie.id, ep?.id, commitNow = commitNow)
            } else {
                playerViewModel?.saveMoviePosition(posKey, pos)
                watchHistoryManager.recordWatchProgress(
                    userId = uid,
                    movie = movie,
                    episode = ep,
                    positionMs = pos,
                    durationMs = dur,
                    commitNow = commitNow
                )
            }
        }
    }

    // Auto-hide player controls overlay after 3 seconds
    LaunchedEffect(showPlayerControls, isPlaying, showInlineResumePrompt, isLocked) {
        if (showPlayerControls && isPlaying && !showInlineResumePrompt && !isLocked) {
            delay(3500)
            showPlayerControls = false
        }
    }

    // Periodic time progress tracker + durable local persistence every ~2.5s
    LaunchedEffect(inlinePlayer, isPlaying, selectedEpisodeId) {
        var lastPersistedAt = 0L
        while (true) {
            if (!currentShowInlineResumePrompt && inlinePlayer.isPlaying) {
                val pos = inlinePlayer.currentPosition.coerceAtLeast(0L)
                val dur = inlinePlayer.duration.coerceAtLeast(0L)
                currentPositionMs = pos
                if (dur > 0L) durationMs = dur
                val now = System.currentTimeMillis()
                if (pos >= 1000L && now - lastPersistedAt >= 2500L) {
                    lastPersistedAt = now
                    flushInlineProgress(false)
                }
            }
            delay(500)
        }
    }

    // Compute verified offline readiness reactively so late Room emissions update the inline player cleanly
    val isAnyOfflineCompleted = remember(downloads, movie.id, selectedEpisodeId, userSession.uid) {
        downloads.any {
            it.movieId == movie.id &&
                it.status == DownloadStatus.COMPLETED &&
                (it.episodeId == selectedEpisodeId || it.episodeId.isNullOrBlank())
        }
    }

    // Dynamic stream loading whenever selectedEpisodeId, movie, or verified offline status changes
    LaunchedEffect(
        movie.id,
        selectedEpisodeId,
        downloads,
        isAnyOfflineCompleted,
        userSession.uid,
        movie.subtitleKey,
        movie.subtitleUrl,
        activeEpisode?.subtitleKey,
        activeEpisode?.subtitleUrl
    ) {
        val targetEpisode = sortedEpisodes.firstOrNull { it.id == selectedEpisodeId } ?: sortedEpisodes.firstOrNull()
        val epSpecificDownload = if (targetEpisode != null) {
            downloads.find { it.movieId == movie.id && it.episodeId == targetEpisode.id }
        } else null
        val epDownload = epSpecificDownload ?: if (targetEpisode == null || (targetEpisode.seasonNumber == 1 && targetEpisode.episodeNumber == 1)) {
            downloadItem
        } else null

        val isEpOffline = epDownload?.status == DownloadStatus.COMPLETED
        val storedEpPath = epDownload?.localFilePath?.trim().orEmpty()
        val uid = userSession.uid.ifBlank { "guest" }

        val normalizedStoredLocalUri = if (storedEpPath.isNotBlank()) {
            if (storedEpPath.startsWith("content://")) {
                val valid = try {
                    context.contentResolver.openFileDescriptor(android.net.Uri.parse(storedEpPath), "r")?.use { pfd ->
                        pfd.statSize >= com.example.data.download.OfflineStoragePaths.MIN_VALID_VIDEO_BYTES
                    } == true
                } catch (_: Exception) {
                    false
                }
                if (valid) storedEpPath else null
            } else {
                val f = java.io.File(storedEpPath.removePrefix("file://"))
                if (f.exists() && f.length() >= com.example.data.download.OfflineStoragePaths.MIN_VALID_VIDEO_BYTES) {
                    android.net.Uri.fromFile(f).toString()
                } else null
            }
        } else null

        val verifiedEpFile = if (targetEpisode != null) {
            com.example.data.download.OfflineStoragePaths.findVerifiedFileForUser(context, uid, movie.id, targetEpisode.id)
        } else null
        val verifiedWholeFile = if (epDownload == downloadItem) {
            com.example.data.download.OfflineStoragePaths.findVerifiedFileForUser(context, uid, movie.id, null)
        } else null

        val directOfflineCandidate = (verifiedEpFile ?: verifiedWholeFile)?.let {
            android.net.Uri.fromFile(it).toString()
        }

        val mediaUri = when {
            isEpOffline && normalizedStoredLocalUri != null -> normalizedStoredLocalUri
            isEpOffline && directOfflineCandidate != null -> directOfflineCandidate
            targetEpisode != null -> {
                val epKey = R2UrlUtils.extractCleanVideoKey(targetEpisode.videoKey, targetEpisode.videoStreamUrl)
                if (epKey.isNotBlank()) R2UrlUtils.buildUrl(epKey) else targetEpisode.videoStreamUrl
            }
            else -> {
                val movKey = R2UrlUtils.extractCleanVideoKey(movie.videoKey, movie.videoStreamUrl)
                if (movKey.isNotBlank()) R2UrlUtils.buildUrl(movKey) else movie.videoStreamUrl
            }
        }

        val allowWholeMovieSubFallback = targetEpisode == null ||
            targetEpisode.id.startsWith("synth_s1_e1_") ||
            (targetEpisode.seasonNumber == 1 && targetEpisode.episodeNumber == 1)

        val verifiedEpSubFile = if (targetEpisode != null) {
            com.example.data.download.OfflineStoragePaths.findVerifiedSubtitleFileForUser(context, uid, movie.id, targetEpisode.id)
        } else null
        val verifiedWholeSubFile = if (allowWholeMovieSubFallback) {
            com.example.data.download.OfflineStoragePaths.findVerifiedSubtitleFileForUser(context, uid, movie.id, null)
        } else null

        val subtitleUri = when {
            verifiedEpSubFile != null -> android.net.Uri.fromFile(verifiedEpSubFile).toString()
            verifiedWholeSubFile != null -> android.net.Uri.fromFile(verifiedWholeSubFile).toString()
            targetEpisode != null && (targetEpisode.subtitleKey.isNotBlank() || targetEpisode.subtitleUrl.isNotBlank()) -> {
                val raw = targetEpisode.subtitleUrl.ifBlank { targetEpisode.subtitleKey }
                if (SubtitleUtils.isLocalSubtitleUri(raw)) raw else R2UrlUtils.canonicalizeStreamUrl(targetEpisode.subtitleUrl, targetEpisode.subtitleKey)
            }
            allowWholeMovieSubFallback && (movie.subtitleKey.isNotBlank() || movie.subtitleUrl.isNotBlank()) -> {
                val raw = movie.subtitleUrl.ifBlank { movie.subtitleKey }
                if (SubtitleUtils.isLocalSubtitleUri(raw)) raw else R2UrlUtils.canonicalizeStreamUrl(movie.subtitleUrl, movie.subtitleKey)
            }
            else -> ""
        }
        val subtitleLang = (targetEpisode?.subtitleLanguage?.ifBlank { null } ?: movie.subtitleLanguage).ifBlank { "en" }
        resolvedInlineSubtitleUri = subtitleUri
        resolvedInlineSubtitleLang = subtitleLang

        val currentUri = inlinePlayer.currentMediaItem?.localConfiguration?.uri?.toString()
        val currentSubUri = inlinePlayer.currentMediaItem?.localConfiguration?.subtitleConfigurations?.firstOrNull()?.uri?.toString().orEmpty()
        val normalizedNewSubUri = if (subtitleUri.isNotBlank()) SubtitleUtils.normalizeUri(subtitleUri).toString() else ""
        if (mediaUri.isNotBlank() && (mediaUri != currentUri || normalizedNewSubUri != currentSubUri)) {
            try {
                val parsedUri = if (mediaUri.startsWith("/")) {
                    android.net.Uri.fromFile(java.io.File(mediaUri))
                } else {
                    android.net.Uri.parse(mediaUri)
                }

                val posKey = WatchHistoryManager.buildPositionKey(movie.id, targetEpisode?.id)
                val localSavedPos = watchHistoryManager.getResumablePositionMs(uid, movie.id, targetEpisode?.id)
                val vmSavedPos = playerViewModel?.getMovieLastPosition(posKey) ?: 0L
                val savedResumePos = maxOf(localSavedPos, vmSavedPos)
                val inProgressPos = if (resumeChoiceResolved) {
                    try { inlinePlayer.currentPosition.coerceAtLeast(0L) } catch (_: Exception) { 0L }
                } else 0L

                val shouldSkipPrompt = skipResumePromptForEpisodeId != null &&
                    skipResumePromptForEpisodeId == targetEpisode?.id

                val initialSeekPos = when {
                    shouldSkipPrompt -> 0L
                    inProgressPos >= WatchHistoryManager.MIN_RESUME_POSITION_MS -> inProgressPos
                    savedResumePos >= WatchHistoryManager.MIN_RESUME_POSITION_MS && !resumeChoiceResolved -> savedResumePos
                    else -> 0L
                }

                offlineNextMissingEpisode = null
                lastEndedHandledKey = null

                val mediaItem = SubtitleUtils.buildMediaItem(parsedUri, subtitleUri, subtitleLang)
                inlinePlayer.setMediaItem(mediaItem, initialSeekPos)
                SubtitleUtils.applyUploadedSubtitleSelection(
                    player = inlinePlayer,
                    enabled = subtitleUri.isNotBlank(),
                    hasUploadedSubtitle = subtitleUri.isNotBlank(),
                    preferredLanguage = subtitleLang
                )
                inlinePlayer.prepare()

                when {
                    shouldSkipPrompt -> {
                        skipResumePromptForEpisodeId = null
                        resumeChoiceResolved = true
                        currentPositionMs = 0L
                        pendingInlineResumeMs = 0L
                        showInlineResumePrompt = false
                        inlinePlayer.playWhenReady = true
                        inlinePlayer.play()
                    }
                    inProgressPos >= WatchHistoryManager.MIN_RESUME_POSITION_MS -> {
                        currentPositionMs = inProgressPos
                        inlinePlayer.playWhenReady = true
                        inlinePlayer.play()
                    }
                    savedResumePos >= WatchHistoryManager.MIN_RESUME_POSITION_MS && !resumeChoiceResolved -> {
                        currentPositionMs = savedResumePos
                        pendingInlineResumeMs = savedResumePos
                        showInlineResumePrompt = true
                        showPlayerControls = false
                        inlinePlayer.playWhenReady = false
                        inlinePlayer.pause()
                        isPlaying = false
                    }
                    else -> {
                        pendingInlineResumeMs = 0L
                        showInlineResumePrompt = false
                        currentPositionMs = 0L
                        inlinePlayer.playWhenReady = true
                        inlinePlayer.play()
                    }
                }
            } catch (e: Exception) {
                streamError = e.message
                isBuffering = false
            }
        } else if (mediaUri.isBlank()) {
            isBuffering = false
        }
    }

    DisposableEffect(movie.id) {
        var playerRetryAttempts = 0
        val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                val hasSub = resolvedInlineSubtitleUri.isNotBlank()
                SubtitleUtils.applyUploadedSubtitleSelection(
                    player = inlinePlayer,
                    enabled = hasSub,
                    hasUploadedSubtitle = hasSub,
                    preferredLanguage = resolvedInlineSubtitleLang
                )
            }

            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = (state == Player.STATE_BUFFERING)
                if (state == Player.STATE_READY) {
                    playerRetryAttempts = 0
                    durationMs = inlinePlayer.duration.coerceAtLeast(0L)
                    streamError = null
                } else if (state == Player.STATE_ENDED && !currentShowInlineResumePrompt) {
                    val ep = currentActiveEpisode
                    val m = currentMovie
                    val uid = currentUserId
                    val posKey = WatchHistoryManager.buildPositionKey(m.id, ep?.id)
                    playerViewModel?.saveMoviePosition(posKey, 0L)
                    watchHistoryManager.clearPlaybackPosition(uid, m.id, ep?.id, commitNow = true)

                    val resolvedNextEp = EpisodePlaybackUtils.resolveNextEpisode(m, ep?.id)
                    // Autoplay-next setting off: stop at the end; manual Next still works.
                    val autoplayNextEnabled = com.example.data.local.AppSettingsPreferences
                        .getInstance(context).settings.value.autoplayNext
                    if (!autoplayNextEnabled) {
                        isPlaying = false
                        isBuffering = false
                    } else if (resolvedNextEp != null && lastEndedHandledKey != posKey) {
                        lastEndedHandledKey = posKey
                        val downloadsSnapshot = currentDownloads
                        coroutineScope.launch {
                            val verifiedOfflineUri = withContext(Dispatchers.IO) {
                                movieRepository?.getDownloadManager(context)
                                    ?.getVerifiedOfflinePlaybackUri(m.id, resolvedNextEp.id, uid)
                                    ?: EpisodePlaybackUtils.verifyCompletedOfflineEpisodeUri(
                                        context = context,
                                        downloads = downloadsSnapshot,
                                        userId = uid,
                                        movieId = m.id,
                                        episodeId = resolvedNextEp.id
                                    )
                            }
                            if (currentMovie.id != m.id) return@launch
                            if (!verifiedOfflineUri.isNullOrBlank()) {
                                lastEndedHandledKey = null
                                offlineNextMissingEpisode = null
                                skipResumePromptForEpisodeId = resolvedNextEp.id
                                autoAdvancedBanner = EpisodePlaybackUtils.formatAutoAdvanceBanner(resolvedNextEp)
                                selectedEpisodeId = resolvedNextEp.id
                            } else {
                                isPlaying = false
                                isBuffering = false
                                offlineNextMissingEpisode = resolvedNextEp
                            }
                        }
                    }
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (!playing && !currentShowInlineResumePrompt) {
                    flushInlineProgress(true)
                }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                android.util.Log.e("MovieDetailScreen", "Playback error: ${error.message} (code: ${error.errorCodeName})")
                if (playerRetryAttempts >= 2) {
                    streamError = error.message ?: "Video preview currently unavailable"
                    isBuffering = false
                    try { inlinePlayer.pause() } catch (_: Exception) {}
                    return
                }
                playerRetryAttempts++

                // Never fall back to online URLs when playing a local file without internet
                val currentFailed = inlinePlayer.currentMediaItem?.localConfiguration?.uri?.toString().orEmpty()
                val isLocalPlayback = currentFailed.startsWith("file:") || currentFailed.startsWith("/") || currentFailed.startsWith("content:")
                val hasInternet = try {
                    val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
                    val net = cm?.activeNetwork
                    val caps = cm?.getNetworkCapabilities(net)
                    caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
                } catch (_: Exception) {
                    false
                }
                if (isLocalPlayback && !hasInternet) {
                    streamError = "Unable to play downloaded video offline"
                    isBuffering = false
                    return
                }

                // Only ever retry THIS selected movie's own stream. Never substitute
                // another title (previously hardcoded Sniper Fierce/Speed Demon URLs
                // played a wrong movie when the connection failed).
                if (!hasInternet && !isLocalPlayback) {
                    // Keep loading animation, then clear offline state with Retry.
                    isBuffering = true
                    streamError = "No internet connection. Check your connection and tap Retry."
                    try { inlinePlayer.pause() } catch (_: Exception) {}
                    return
                }
                // Same title/episode only: for episodes after S1E1 use that
                // episode's own stream, never the whole-movie/Episode 1 URL.
                val failedEpisode = currentActiveEpisode
                val workingStream = if (failedEpisode == null ||
                    (failedEpisode.seasonNumber == 1 && failedEpisode.episodeNumber == 1)
                ) {
                    R2UrlUtils.canonicalizeStreamUrl(movie.videoStreamUrl, movie.videoKey)
                } else {
                    R2UrlUtils.canonicalizeStreamUrl(
                        failedEpisode.videoStreamUrl,
                        failedEpisode.videoKey
                    )
                }.takeIf { it.isNotBlank() && it.startsWith("http") && it != currentFailed }

                if (!workingStream.isNullOrBlank()) {
                    try {
                        val fallbackItem = SubtitleUtils.buildMediaItem(
                            android.net.Uri.parse(workingStream),
                            resolvedInlineSubtitleUri,
                            resolvedInlineSubtitleLang
                        )
                        inlinePlayer.setMediaItem(fallbackItem)
                        inlinePlayer.prepare()
                        if (!currentShowInlineResumePrompt) {
                            inlinePlayer.play()
                        }
                    } catch (e: Exception) {
                        streamError = e.message
                        isBuffering = false
                    }
                } else {
                    streamError = "Video stream is currently unavailable"
                    isBuffering = false
                }
            }
        }
        inlinePlayer.addListener(listener)

        onDispose {
            flushInlineProgress(true)
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            inlinePlayer.removeListener(listener)
            inlinePlayer.release()
        }
    }

    // Lifecycle Observer: Pause inline trailer when user leaves the app or backgrounds it
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                        activity?.isInPictureInPictureMode == true
                    if (!inPip) {
                        flushInlineProgress(true)
                        inlinePlayer.pause()
                        isPlaying = false
                        activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (isPlaying) {
                        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Filter recommended movies (matching genres or high rating, excluding current)
    val recommendations = remember(movie.id, allMovies) {
        val related = allMovies.filter { it.id != movie.id }
        val genreMatches = related.filter { other ->
            other.genres.any { g -> movie.genres.contains(g) }
        }
        if (genreMatches.isNotEmpty()) genreMatches else related.sortedByDescending { it.rating }
    }

    // Next: next episode for series, else first recommended movie.
    val nextEpisode = remember(movie, selectedEpisodeId) {
        if (movie.episodes.isNotEmpty()) {
            EpisodePlaybackUtils.resolveNextEpisode(movie, selectedEpisodeId)
        } else null
    }
    val nextRecommendedMovie = if (movie.episodes.isEmpty()) {
        recommendations.firstOrNull()
    } else null
    val hasNext = nextEpisode != null || nextRecommendedMovie != null
    val nextLabel = nextEpisode?.let {
        "S${it.seasonNumber}E${it.episodeNumber} ${it.title}"
    } ?: nextRecommendedMovie?.title.orEmpty()
    val playNextNow: () -> Unit = {
        showNextConfirm = false
        val ep = nextEpisode
        if (ep != null) {
            offlineNextMissingEpisode = null
            lastEndedHandledKey = null
            skipResumePromptForEpisodeId = ep.id
            selectedEpisodeId = ep.id
            showPlayerControls = true
        } else if (nextRecommendedMovie != null) {
            flushInlineProgress(true)
            if (isFullscreen) exitFullscreen()
            onSelectRecommendedMovie(nextRecommendedMovie)
        }
    }
    val requestNext: () -> Unit = {
        val dur = durationMs
        val fraction = if (dur > 0L) {
            currentPositionMs.toFloat() / dur.toFloat()
        } else 0f
        // Confirm only when clearly mid-movie; near start/end switch directly.
        if (fraction > 0.10f && fraction < 0.90f) {
            showNextConfirm = true
        } else {
            playNextNow()
        }
    }

    // Picture-in-picture (manifest already declares supportsPictureInPicture).
    val isInPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        activity?.isInPictureInPictureMode == true
    val enterPip: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                showPlayerControls = false
                activity?.enterPictureInPictureMode(detailPipParams(autoEnter = false))
            } catch (_: Exception) { }
        }
    }
    // Auto-enter PiP on leaving the app only from fullscreen playback
    // (Android 12+); cleared otherwise so browsing never auto-enters.
    LaunchedEffect(isFullscreen, isPlaying) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                activity?.setPictureInPictureParams(
                    detailPipParams(autoEnter = isFullscreen && isPlaying)
                )
            } catch (_: Exception) { }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    activity?.setPictureInPictureParams(detailPipParams(autoEnter = false))
                } catch (_: Exception) { }
            }
        }
    }

    val detailCover = remember(movie.id) {
        com.example.util.MovieCoverUtils.resolveCoverUrl(movie.title, movie.coverUrl, movie.genres)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("movie_detail_screen")
    ) {
        // 1. Scrollable movie details (displayed when in portrait mode)
        if (!isFullscreen) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(bottom = 60.dp)
            ) {
                // Top placeholder reserving 16:9 space for the inline video player
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                )

                // Movie Details Info
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        SubcomposeAsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(detailCover)
                                .crossfade(true)
                                .build(),
                            contentDescription = movie.title,
                            contentScale = ContentScale.Crop,
                            loading = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color(0xFF161616), Color(0xFF0A0A0A))
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        color = CinematicRed,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            },
                            error = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color(0xFF161616), Color(0xFF0A0A0A))
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Movie,
                                            contentDescription = null,
                                            tint = CinematicRed.copy(alpha = 0.8f),
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = movie.title,
                                            color = TextPrimary,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            },
                            modifier = Modifier
                                .width(85.dp)
                                .height(125.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceElevated)
                        )

                        Spacer(modifier = Modifier.width(16.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = movie.title,
                                color = TextPrimary,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Black,
                                lineHeight = 28.sp
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            // Badges Row
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Rating
                                Surface(
                                    color = SurfaceDark,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Star,
                                            contentDescription = null,
                                            tint = AmberGold,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = String.format("%.1f", movie.rating),
                                            color = TextPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Text(
                                    text = "${movie.releaseYear} • ${movie.durationMinutes} min",
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )

                                if (movie.episodes.isNotEmpty()) {
                                    Surface(
                                        color = CinematicRed.copy(alpha = 0.18f),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, CinematicRed.copy(alpha = 0.5f))
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.VideoLibrary,
                                                contentDescription = null,
                                                tint = CinematicRed,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "${movie.episodes.size} Episodes",
                                                color = CinematicRed,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                if (movie.isSwahiliTranslated) {
                                    Surface(
                                        color = AmberGold.copy(alpha = 0.18f),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.5f))
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Translate,
                                                contentDescription = null,
                                                tint = AmberGold,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Translated in Swahili",
                                                color = AmberGold,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = "${movie.fileSizeMb} MB",
                                color = TextSecondary.copy(alpha = 0.8f),
                                fontSize = 12.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Action Area: Resume Playback Banner (when local progress is saved) + Download Movie Button
                    val savedItemForDisplay = remember(watchHistory, movie.id, activeEpisode?.id) {
                        val normEp = activeEpisode?.id?.takeIf { !it.startsWith("synth_s1_e1_") }
                        watchHistory.firstOrNull {
                            if (normEp != null) it.movieId == movie.id && it.episodeId == normEp
                            else it.movieId == movie.id && it.episodeId.isNullOrBlank()
                        }
                    }
                    val displayResumePos = maxOf(
                        pendingInlineResumeMs,
                        savedItemForDisplay?.takeIf {
                            it.lastPositionMs >= WatchHistoryManager.MIN_RESUME_POSITION_MS &&
                                !WatchHistoryManager.isPlaybackCompleted(it.lastPositionMs, it.durationMs)
                        }?.lastPositionMs ?: 0L
                    )
                    if (displayResumePos >= WatchHistoryManager.MIN_RESUME_POSITION_MS) {
                        Button(
                            onClick = {
                                resumeChoiceResolved = true
                                showInlineResumePrompt = false
                                inlinePlayer.seekTo(displayResumePos)
                                currentPositionMs = displayResumePos
                                inlinePlayer.playWhenReady = true
                                inlinePlayer.play()
                                isPlaying = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CinematicRed,
                                contentColor = Color(0xFFFFFFFF)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("detail_inline_resume_cta")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Resume Watching"
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Resume Watching • ${WatchHistoryManager.formatTimestamp(displayResumePos)}",
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    val isMovieActuallyDownloaded = downloadItem != null && isDownloadVerifiedComplete(downloadItem, context)

                    Button(
                        onClick = {
                            if (!isMovieActuallyDownloaded && downloadItem?.status != DownloadStatus.DOWNLOADING) {
                                downloadViewModel.startDownload(movie, context)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SurfaceElevated,
                            contentColor = TextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("detail_download_button")
                    ) {
                        when {
                            downloadItem?.status == DownloadStatus.DOWNLOADING -> {
                                CircularProgressIndicator(
                                    progress = { downloadItem.progress },
                                    color = CinematicRed,
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Downloading ${(downloadItem.progress * 100).toInt()}%",
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            isMovieActuallyDownloaded -> {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = "Downloaded",
                                    tint = Color(0xFF2E2E2E)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Downloaded (Offline Ready)", fontWeight = FontWeight.SemiBold)
                            }
                            downloadItem?.status == DownloadStatus.PAUSED -> {
                                Icon(Icons.Default.Download, contentDescription = "Resume Download", tint = AmberGold)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Not Complete (${(downloadItem.progress * 100).toInt()}%) • Resume",
                                    color = AmberGold,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            downloadItem?.status == DownloadStatus.QUEUED -> {
                                Icon(Icons.Default.Download, contentDescription = "Queued Download", tint = ElectricBlue)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Queued • Not Complete", color = ElectricBlue, fontWeight = FontWeight.SemiBold)
                            }
                            downloadItem?.status == DownloadStatus.FAILED || downloadItem?.status == DownloadStatus.COMPLETED -> {
                                Icon(Icons.Default.Refresh, contentDescription = "Retry Download", tint = CinematicRed)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Not Complete • Retry Download", color = CinematicRed, fontWeight = FontWeight.SemiBold)
                            }
                            else -> {
                                Icon(Icons.Default.Download, contentDescription = "Download")
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Download Movie", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    if (downloadItem?.status == DownloadStatus.DOWNLOADING) {
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { downloadItem.progress },
                            color = CinematicRed,
                            trackColor = SurfaceElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val dBytes = downloadItem.downloadedBytes
                        val tBytes = downloadItem.totalBytes
                        val pct = (downloadItem.progress * 100).toInt()
                        Text(
                            text = if (tBytes > 0) "${formatBytes(dBytes)} / ${formatBytes(tBytes)} ($pct%)" else "${formatBytes(dBytes)} downloaded ($pct%)",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }

                    // Episodes Section right under the download button for series
                    if (sortedEpisodes.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(20.dp))
                        MovieEpisodesSection(
                            movie = movie,
                            downloads = downloads,
                            episodeProgressMap = episodeProgressMap,
                            selectedEpisodeId = selectedEpisodeId,
                            onSelectEpisode = { ep ->
                                offlineNextMissingEpisode = null
                                lastEndedHandledKey = null
                                if (ep.id != selectedEpisodeId) {
                                    flushInlineProgress(true)
                                    selectedEpisodeId = ep.id
                                }
                            },
                            onPlayEpisode = { ep ->
                                offlineNextMissingEpisode = null
                                lastEndedHandledKey = null
                                if (ep.id != selectedEpisodeId) {
                                    flushInlineProgress(true)
                                    selectedEpisodeId = ep.id
                                }
                            },
                            onDownloadEpisode = { ep ->
                                downloadViewModel.startDownload(movie, context, ep)
                            },
                            onCancelDownloadEpisode = { ep ->
                                downloadViewModel.cancelEpisodeDownload(movie.id, ep.id, context)
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Genres
                    Text(
                        text = "Genres",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(movie.genres) { genre ->
                            Surface(
                                color = SurfaceElevated,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = genre,
                                    color = TextPrimary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Synopsis & Swahili Translation
                    Text(
                        text = "Storyline",
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    // Instagram-style Synopsis with on-demand Swahili translation toggle
                    SwahiliDescriptionSection(
                        originalDescription = movie.description,
                        movieTitle = movie.title
                    )

                    // Cast Section
                    if (movie.cast.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(
                            text = "Starring Cast",
                            color = TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(movie.cast) { actor ->
                                Surface(
                                    color = SurfaceDark,
                                    shape = RoundedCornerShape(20.dp)
                                ) {
                                    Text(
                                        text = actor,
                                        color = TextSecondary,
                                        fontSize = 13.sp,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Recommendations Section
                    if (recommendations.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(28.dp))
                        Text(
                            text = "More Like This",
                            color = TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        LazyRow(
                            contentPadding = PaddingValues(end = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.testTag("detail_recommendations_row")
                        ) {
                            items(recommendations, key = { it.id }) { recommendedMovie ->
                                MoviePosterCard(
                                    movie = recommendedMovie,
                                    onClick = {
                                        onSelectRecommendedMovie(recommendedMovie)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Persistent Continuous Video Player (Seamlessly expands to fill screen!)
        Box(
            modifier = if (isFullscreen) {
                Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .testTag("detail_fullscreen_video_container")
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black)
                    .testTag("detail_inline_video_container")
            }
        ) {
            // Custom Gesture Overlay for Double-Tap Seek (+/-10s), Brightness (Left Swipe), Voice/Volume (Right Swipe)
            Media3GestureOverlay(
                player = inlinePlayer,
                locked = isLocked,
                onSingleTap = {
                    if (isLocked) {
                        revealUnlockIcon()
                    } else if (!showInlineResumePrompt && !showInlineSubtitleCustomizer) {
                        showPlayerControls = !showPlayerControls
                    }
                },
                onSeekRelative = { seconds, isForward ->
                    offlineNextMissingEpisode = null
                    lastEndedHandledKey = null
                    val step = if (isForward) 10 else -10
                    val maxDur = inlinePlayer.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
                    val target = (inlinePlayer.currentPosition + (step * 1000L)).coerceIn(0L, maxDur)
                    inlinePlayer.seekTo(target)
                    currentPositionMs = target
                    flushInlineProgress(true)
                },
                modifier = Modifier.fillMaxSize()
            ) {
                // Shimmer skeleton when content is fetching / buffering
            val isShowingLoadingLayer = (!isPlaying && !showInlineResumePrompt && offlineNextMissingEpisode == null) || isBuffering || streamError != null
            if (isShowingLoadingLayer && streamError == null) {
                val shimmerTransition = rememberInfiniteTransition(label = "player_shimmer")
                val shimmerTranslate by shimmerTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 1000f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1200, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "shimmer_translate"
                )

                val shimmerBrush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF0A0A0A),
                        Color(0xFF161616),
                        Color(0xFF0A0A0A)
                    ),
                    start = androidx.compose.ui.geometry.Offset(shimmerTranslate - 300f, 0f),
                    end = androidx.compose.ui.geometry.Offset(shimmerTranslate, 280f)
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(shimmerBrush)
                )

                // Cover preview backdrop beneath shimmering layer
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(detailCover)
                        .crossfade(true)
                        .build(),
                    contentDescription = movie.title,
                    contentScale = ContentScale.Crop,
                    loading = {
                        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0A0A0A)))
                    },
                    error = {
                        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0A0A0A)))
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.4f))
                )

                // Cinematic spinner overlay during initial loading
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = CircleShape,
                        modifier = Modifier.size(68.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            CircularProgressIndicator(
                                color = CinematicRed,
                                strokeWidth = 3.5.dp,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }
                }
            }

            // ExoPlayer Surface (Never recreated or detached, zero reloading!)
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = inlinePlayer
                        useController = false
                        keepScreenOn = true
                        resizeMode = currentResizeMode
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        SubtitleUtils.stylePlayerSubtitleView(this, subtitleStyle)
                    }
                },
                update = { playerView ->
                    playerView.player = inlinePlayer
                    playerView.resizeMode = currentResizeMode
                    playerView.keepScreenOn = isPlaying
                    SubtitleUtils.stylePlayerSubtitleView(playerView, subtitleStyle)
                },
                modifier = Modifier.fillMaxSize()
            )

            // Sleek center spinner during buffering without full screen obstruction
            if (isBuffering && !isShowingLoadingLayer && streamError == null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = CircleShape,
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            CircularProgressIndicator(
                                color = CinematicRed,
                                strokeWidth = 3.5.dp,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                }
            }

            // Error message banner if stream failed
            streamError?.let { err ->
                Surface(
                    color = Color(0xEE161616),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        if (isBuffering) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                        Text(movie.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(err, color = Color.LightGray, fontSize = 12.sp)
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                // Retry the same selected movie only.
                                streamError = null
                                isBuffering = true
                                try {
                                    inlinePlayer.prepare()
                                    inlinePlayer.playWhenReady = true
                                    inlinePlayer.play()
                                } catch (_: Exception) {}
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                        ) { Text("Retry") }
                    }
                }
            }

            // Resume Playback Prompt Card (Shown when local saved position >= 3s is found)
            if (showInlineResumePrompt && pendingInlineResumeMs > 0L && streamError == null && !isLocked && !isInPip) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.68f))
                ) {
                    // Keep Back button accessible while Resume prompt is open
                    IconButton(
                        onClick = {
                            if (isFullscreen) {
                                exitFullscreen()
                            } else {
                                onBackClick()
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .padding(12.dp)
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(0x88000000))
                            .testTag("detail_resume_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color(0xFFFFFFFF)
                        )
                    }

                    Surface(
                        color = Color(0xEE18181F),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 20.dp)
                            .testTag("detail_resume_prompt")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
                        ) {
                            Text(
                                text = "Resume Watching?",
                                color = Color(0xFFFFFFFF),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = buildString {
                                    append("Saved at ${WatchHistoryManager.formatTimestamp(pendingInlineResumeMs)}")
                                    if (isAnyOfflineCompleted) append(" • Offline")
                                },
                                color = Color(0xFFC9C9C9),
                                fontSize = 12.sp
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val ep = activeEpisode
                                        val posKey = WatchHistoryManager.buildPositionKey(movie.id, ep?.id)
                                        val uid = userSession.uid.ifBlank { "guest" }
                                        resumeChoiceResolved = true
                                        showInlineResumePrompt = false
                                        pendingInlineResumeMs = 0L
                                        currentPositionMs = 0L
                                        watchHistoryManager.clearPlaybackPosition(uid, movie.id, ep?.id, commitNow = true)
                                        playerViewModel?.saveMoviePosition(posKey, 0L)
                                        inlinePlayer.seekTo(0L)
                                        inlinePlayer.playWhenReady = true
                                        inlinePlayer.play()
                                        isPlaying = true
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color(0x44FFFFFF)),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("detail_start_over_button")
                                ) {
                                    Text("Start Over", color = Color(0xFFFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                }
                                Button(
                                    onClick = {
                                        val targetPos = pendingInlineResumeMs
                                        resumeChoiceResolved = true
                                        showInlineResumePrompt = false
                                        inlinePlayer.seekTo(targetPos)
                                        currentPositionMs = targetPos
                                        inlinePlayer.playWhenReady = true
                                        inlinePlayer.play()
                                        isPlaying = true
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = CinematicRed, contentColor = Color(0xFFFFFFFF)),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("detail_resume_confirm_button")
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Resume ${WatchHistoryManager.formatTimestamp(pendingInlineResumeMs)}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Auto-advance offline episode confirmation pill
            AnimatedVisibility(
                visible = autoAdvancedBanner != null && !showInlineResumePrompt && offlineNextMissingEpisode == null && streamError == null && !isLocked && !isInPip,
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(300)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 10.dp)
            ) {
                Surface(
                    color = Color(0xE60A0A0A),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, Color(0xFF2E2E2E).copy(alpha = 0.55f)),
                    modifier = Modifier.testTag("detail_auto_advance_banner")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color(0xFF2E2E2E),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = autoAdvancedBanner.orEmpty(),
                            color = Color(0xFFFFFFFF),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // End-of-episode notice card when next episode is NOT downloaded offline
            val missingOfflineEp = offlineNextMissingEpisode
            if (missingOfflineEp != null && !showInlineResumePrompt && streamError == null && !isLocked && !isInPip) {
                val hasInternet = remember(missingOfflineEp.id) {
                    try {
                        val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
                        val net = cm?.activeNetwork
                        val caps = cm?.getNetworkCapabilities(net)
                        caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
                    } catch (_: Exception) {
                        false
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.72f))
                ) {
                    IconButton(
                        onClick = {
                            if (isFullscreen) {
                                exitFullscreen()
                            } else {
                                onBackClick()
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .padding(10.dp)
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0x88000000))
                            .testTag("detail_offline_next_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (isFullscreen) "Exit Fullscreen" else "Back",
                            tint = Color(0xFFFFFFFF)
                        )
                    }

                    Surface(
                        color = SurfaceDark,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color(0xFFFFFFFF).copy(alpha = 0.16f)),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .widthIn(max = 380.dp)
                            .padding(horizontal = 16.dp)
                            .testTag("detail_offline_next_notice_card")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(
                                horizontal = 14.dp,
                                vertical = if (isFullscreen) 16.dp else 10.dp
                            )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VideoLibrary,
                                        contentDescription = null,
                                        tint = AmberGold,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Next Episode Offline Only",
                                        color = TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { offlineNextMissingEpisode = null },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("detail_offline_next_dismiss")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Dismiss",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Text(
                                text = EpisodePlaybackUtils.formatOfflineMissingMessage(missingOfflineEp),
                                color = Color(0xFFFFFFFF),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (isFullscreen) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Auto-play continues automatically only for episodes saved offline.",
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        offlineNextMissingEpisode = null
                                        lastEndedHandledKey = null
                                        currentPositionMs = 0L
                                        inlinePlayer.seekTo(0L)
                                        inlinePlayer.playWhenReady = true
                                        inlinePlayer.play()
                                        isPlaying = true
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("detail_offline_next_replay")
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp), tint = TextPrimary)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Replay", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                                if (isFullscreen) {
                                    OutlinedButton(
                                        onClick = {
                                            offlineNextMissingEpisode = null
                                            exitFullscreen()
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("detail_offline_next_episodes")
                                    ) {
                                        Text("Episodes", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    }
                                }
                                if (hasInternet) {
                                    Button(
                                        onClick = {
                                            offlineNextMissingEpisode = null
                                            lastEndedHandledKey = null
                                            skipResumePromptForEpisodeId = missingOfflineEp.id
                                            selectedEpisodeId = missingOfflineEp.id
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = CinematicRed, contentColor = Color(0xFFFFFFFF)),
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier
                                            .weight(1.1f)
                                            .height(48.dp)
                                            .testTag("detail_offline_next_play_online")
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Play Online", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Video Controls Scrim Overlay
            AnimatedVisibility(
                visible = showPlayerControls &&
                    !isLocked &&
                    !isInPip &&
                    !showInlineSubtitleCustomizer &&
                    !showInlineResumePrompt &&
                    offlineNextMissingEpisode == null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                if (isFullscreen) {
                    // Fullscreen Cinema Overlay
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0x77000000))
                    ) {
                        // Lock button: left side, shown briefly with controls.
                        IconButton(
                            onClick = {
                                isLocked = true
                                showPlayerControls = false
                                showInlineSubtitleCustomizer = false
                                revealUnlockIcon()
                            },
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = 16.dp)
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f))
                                .testTag("detail_lock_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Lock screen",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        // Top row: Back/Collapse, Title & Specs, Subtitle Settings Gear
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                IconButton(
                                    onClick = exitFullscreen,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x88000000))
                                        .testTag("fullscreen_exit_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Exit Fullscreen",
                                        tint = Color(0xFFFFFFFF)
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column {
                                    val fsTitle = activeEpisode?.let {
                                        "${movie.title}: ${EpisodePlaybackUtils.formatEpisodeCode(it)} ${it.title}"
                                    } ?: movie.title
                                    Text(
                                        text = fsTitle,
                                        color = Color(0xFFFFFFFF),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val specsText = listOfNotNull(
                                        movie.releaseYear.takeIf { it > 0 }?.toString(),
                                        movie.durationMinutes.takeIf { it > 0 }?.let { "${it} min" },
                                        movie.genres.firstOrNull()
                                    ).joinToString(" • ")
                                    if (specsText.isNotBlank()) {
                                        Text(
                                            text = specsText,
                                            color = Color(0xFFFFFFFF).copy(alpha = 0.75f),
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }

                            if (resolvedInlineSubtitleUri.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        showPlayerControls = false
                                        showInlineSubtitleCustomizer = true
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x88000000))
                                        .testTag("detail_subtitle_settings_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Settings,
                                        contentDescription = "Subtitle Settings",
                                        tint = Color(0xFFFFFFFF),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }

                        // Center: Rewind 10s, Play/Pause, Forward 10s
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.align(Alignment.Center)
                        ) {
                            IconButton(
                                onClick = {
                                    val target = (inlinePlayer.currentPosition - 10000L).coerceAtLeast(0L)
                                    inlinePlayer.seekTo(target)
                                    currentPositionMs = target
                                    flushInlineProgress(true)
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x88000000))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Replay10,
                                    contentDescription = "Rewind 10s",
                                    tint = Color(0xFFFFFFFF),
                                    modifier = Modifier.size(28.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(32.dp))

                            IconButton(
                                onClick = {
                                    if (inlinePlayer.isPlaying) {
                                        flushInlineProgress(true)
                                        inlinePlayer.pause()
                                    } else {
                                        inlinePlayer.play()
                                    }
                                },
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(CinematicRed)
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color(0xFFFFFFFF),
                                    modifier = Modifier.size(38.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(32.dp))

                            IconButton(
                                onClick = {
                                    val maxDur = inlinePlayer.duration.coerceAtLeast(0L)
                                    val target = (inlinePlayer.currentPosition + 10000L).coerceAtMost(maxDur)
                                    inlinePlayer.seekTo(target)
                                    currentPositionMs = target
                                    flushInlineProgress(true)
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x88000000))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Forward10,
                                    contentDescription = "Forward 10s",
                                    tint = Color(0xFFFFFFFF),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }

                        // Bottom row: Time, Scrubber, Resize, Rotate, Exit Fullscreen
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color(0xDD000000))
                                    )
                                )
                                .padding(horizontal = 20.dp, vertical = 8.dp)
                        ) {
                            val duration = durationMs.coerceAtLeast(1L)
                            val current = currentPositionMs.coerceIn(0L, duration)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${formatDetailTime(current)} / ${formatDetailTime(duration)}",
                                    color = Color(0xFFFFFFFF),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (hasNext) {
                                        Surface(
                                            color = Color.Black.copy(alpha = 0.55f),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .clickable { requestNext() }
                                                .testTag("detail_next_button")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.SkipNext,
                                                    contentDescription = "Play next",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "Next",
                                                    color = Color.White,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                    }

                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        Surface(
                                            color = Color.Black.copy(alpha = 0.55f),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .clickable { enterPip() }
                                                .testTag("detail_pip_button")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.PictureInPictureAlt,
                                                    contentDescription = "Picture in picture",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "PiP",
                                                    color = Color.White,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                    }

                                    // Aspect Ratio Toggle
                                    Surface(
                                        color = Color(0xFFFFFFFF).copy(alpha = 0.15f),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .clickable {
                                                currentResizeMode = when (currentResizeMode) {
                                                    AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                                }
                                            }
                                    ) {
                                        Text(
                                            text = when (currentResizeMode) {
                                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Crop"
                                                AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Stretch"
                                                else -> "Fit"
                                            },
                                            color = Color(0xFFFFFFFF),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(10.dp))

                                    // Rotate Screen (180° Landscape Flip)
                                    IconButton(
                                        onClick = toggleRotateLandscape,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ScreenRotation,
                                            contentDescription = "Rotate Screen",
                                            tint = Color(0xFFFFFFFF),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    // Exit Fullscreen (Round Animated Navy Glass Card)
                                    AnimatedNavyGlassFullscreenButton(
                                        isFullscreen = true,
                                        onClick = exitFullscreen
                                    )
                                }
                            }

                            // Fullscreen Scrubber Bar
                            Slider(
                                value = (current.toFloat() / duration).coerceIn(0f, 1f),
                                onValueChange = { fraction ->
                                    val seekPos = (fraction * duration).toLong()
                                    inlinePlayer.seekTo(seekPos)
                                    currentPositionMs = seekPos
                                },
                                onValueChangeFinished = {
                                    flushInlineProgress(true)
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = CinematicRed,
                                    activeTrackColor = CinematicRed,
                                    inactiveTrackColor = Color(0x55FFFFFF)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(18.dp)
                            )
                        }
                    }
                } else {
                    // Inline Portrait Overlay
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0x77000000))
                    ) {
                        // Lock button: left side, shown briefly with controls.
                        IconButton(
                            onClick = {
                                isLocked = true
                                showPlayerControls = false
                                revealUnlockIcon()
                            },
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = 10.dp)
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f))
                                .testTag("detail_inline_lock_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Lock screen",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Top row: Back button & Fullscreen button
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (isFullscreen) {
                                        exitFullscreen()
                                    } else {
                                        flushInlineProgress(true)
                                        onBackClick()
                                    }
                                },
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x88000000))
                                    .testTag("detail_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = if (isFullscreen) "Exit Fullscreen" else "Back",
                                    tint = Color(0xFFFFFFFF)
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (resolvedInlineSubtitleUri.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            showPlayerControls = false
                                            showInlineSubtitleCustomizer = true
                                            enterFullscreen()
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(Color(0x88000000))
                                            .testTag("detail_inline_subtitle_settings_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Settings,
                                            contentDescription = "Subtitle Settings",
                                            tint = Color(0xFFFFFFFF),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                         }

                        // Center Play / Pause
                        IconButton(
                            onClick = {
                                if (inlinePlayer.isPlaying) {
                                    flushInlineProgress(true)
                                    inlinePlayer.pause()
                                } else {
                                    inlinePlayer.play()
                                }
                            },
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(CinematicRed.copy(alpha = 0.9f))
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color(0xFFFFFFFF),
                                modifier = Modifier.size(32.dp)
                            )
                        }

                        // Bottom row: Title, Subtitle, Expand button and thin scrubber
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color(0xD9000000))
                                    )
                                )
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            val duration = durationMs.coerceAtLeast(1L)
                            val current = currentPositionMs.coerceIn(0L, duration)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    val inlineTitle = activeEpisode?.let {
                                        "${movie.title} • ${EpisodePlaybackUtils.formatEpisodeCode(it)}"
                                    } ?: movie.title
                                    Text(
                                        text = inlineTitle,
                                        color = Color(0xFFFFFFFF),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val subtitleText = listOfNotNull(
                                        movie.releaseYear.takeIf { it > 0 }?.toString(),
                                        movie.durationMinutes.takeIf { it > 0 }?.let { "${it}m" },
                                        movie.genres.firstOrNull()
                                    ).joinToString(" • ")
                                    if (subtitleText.isNotBlank()) {
                                        Text(
                                            text = subtitleText,
                                            color = Color(0xFFFFFFFF).copy(alpha = 0.7f),
                                            fontSize = 11.sp,
                                            maxLines = 1
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (hasNext) {
                                        Surface(
                                            color = Color.Black.copy(alpha = 0.55f),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .clickable { requestNext() }
                                                .testTag("detail_inline_next_button")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.SkipNext,
                                                    contentDescription = "Play next",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "Next",
                                                    color = Color.White,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                    }
                                    Text(
                                        text = "${formatDetailTime(current)} / ${formatDetailTime(duration)}",
                                        color = Color(0xFFFFFFFF).copy(alpha = 0.85f),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    // Authoritative Fullscreen Expand Button (Round Animated Navy Glass Card)
                                    AnimatedNavyGlassFullscreenButton(
                                        isFullscreen = isFullscreen,
                                        onClick = {
                                            if (isFullscreen) {
                                                exitFullscreen()
                                            } else {
                                                enterFullscreen()
                                            }
                                        }
                                    )
                                }
                            }

                            // Thin accent scrubber bar
                            Slider(
                                value = (current.toFloat() / duration).coerceIn(0f, 1f),
                                onValueChange = { fraction ->
                                    val seekPos = (fraction * duration).toLong()
                                    inlinePlayer.seekTo(seekPos)
                                    currentPositionMs = seekPos
                                },
                                onValueChangeFinished = {
                                    flushInlineProgress(true)
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = CinematicRed,
                                    activeTrackColor = CinematicRed,
                                    inactiveTrackColor = Color(0x55FFFFFF)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(18.dp)
                            )
                        }
                    }
                }
            }
        }

            // Unlock button: the only control while locked, briefly on tap.
            AnimatedVisibility(
                visible = isLocked && showUnlockIcon && !isInPip,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(250)),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = if (isFullscreen) 16.dp else 10.dp)
            ) {
                IconButton(
                    onClick = {
                        isLocked = false
                        showUnlockIcon = false
                        showPlayerControls = true
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .testTag("detail_unlock_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.LockOpen,
                        contentDescription = "Unlock screen",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // Live Subtitle Style Customizer Drawer + Left Preview (shown on top of gesture layer in fullscreen)
            SubtitleCustomizerOverlay(
                visible = !isLocked && !isInPip && showInlineSubtitleCustomizer &&
                    isFullscreen &&
                    resolvedInlineSubtitleUri.isNotBlank() &&
                    !showInlineResumePrompt &&
                    offlineNextMissingEpisode == null &&
                    streamError == null,
                style = subtitleStyle,
                onColorSelected = { preset ->
                    subtitleStyleStore.updateStyle { it.copy(colorPreset = preset) }
                },
                onFontSizeSelected = { sizeSp ->
                    subtitleStyleStore.updateStyle {
                        it.copy(
                            fontSizeSp = sizeSp.coerceIn(
                                SubtitleStyleConfig.MIN_FONT_SIZE_SP,
                                SubtitleStyleConfig.MAX_FONT_SIZE_SP
                            )
                        )
                    }
                },
                onPositionSelected = { bottomPad ->
                    subtitleStyleStore.updateStyle {
                        it.copy(
                            bottomPaddingFraction = bottomPad.coerceIn(
                                SubtitleStyleConfig.MIN_BOTTOM_PADDING_FRACTION,
                                SubtitleStyleConfig.MAX_BOTTOM_PADDING_FRACTION
                            )
                        )
                    }
                },
                onShadowChanged = { enabled ->
                    subtitleStyleStore.updateStyle { it.copy(shadowEnabled = enabled) }
                },
                onBackgroundChanged = { enabled ->
                    subtitleStyleStore.updateStyle { it.copy(backgroundEnabled = enabled) }
                },
                onReset = {
                    subtitleStyleStore.resetToDefault()
                },
                onDismiss = {
                    showInlineSubtitleCustomizer = false
                }
            )
        }

        // Confirm before switching away mid-movie (>10% and <90% watched).
        if (showNextConfirm && hasNext) {
            AlertDialog(
                onDismissRequest = { showNextConfirm = false },
                title = {
                    Text(
                        text = "Play next?",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = "You are still watching this. Play $nextLabel now?",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 14.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { playNextNow() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black
                        ),
                        modifier = Modifier.testTag("detail_next_confirm_button")
                    ) {
                        Text(text = "Play next", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showNextConfirm = false }) {
                        Text(text = "Keep watching", color = Color.White)
                    }
                },
                containerColor = Color(0xFF141414)
            )
        }
    }
}

private fun detailPipParams(autoEnter: Boolean): PictureInPictureParams {
    val builder = PictureInPictureParams.Builder()
        .setAspectRatio(Rational(16, 9))
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        builder.setAutoEnterEnabled(autoEnter)
    }
    return builder.build()
}

private fun formatDetailTime(millis: Long): String {
    return WatchHistoryManager.formatTimestamp(millis)
}

/**
 * Premium Round Animated Navy Glass Card Fullscreen Expand/Rotate Button.
 *
 * Features:
 * - Deep midnight navy glassmorphic gradient body with subtle translucent depth.
 * - Frosted glowing glass contour border (highlight top to subtle sapphire rim).
 * - Interactive tactile spring scale response (0.88f on tap with bouncy spring recovery).
 * - Animated luminous white hover/click glow overlay for instant tactile visual feedback.
 * - Dynamic 180° rotation on icon transition between portrait expand and landscape collapse.
 * - Accessible 48dp touch target standard.
 */
@Composable
fun AnimatedNavyGlassFullscreenButton(
    isFullscreen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    // Smooth tactile spring scale bounce
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.88f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "glass_button_scale"
    )

    // Animated white hover / click glow overlay for tactile feel
    val whiteHoverAlpha by animateFloatAsState(
        targetValue = if (isPressed) 0.38f else 0.0f,
        animationSpec = tween(durationMillis = 150),
        label = "glass_button_hover"
    )

    // Smooth 180° rotation transition when toggling fullscreen/rotation
    val iconRotation by animateFloatAsState(
        targetValue = if (isFullscreen) 180f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "glass_button_rotation"
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = 8.dp,
                shape = CircleShape,
                ambientColor = Color.Black,
                spotColor = Color(0x990A192F)
            )
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xE60F2548), // Rich deep navy glass
                        Color(0xD90A1424)  // Obsidian midnight base
                    )
                )
            )
            .border(
                BorderStroke(
                    width = 1.2.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0x99FFFFFF), // Crisp glass highlight
                            Color(0x334A90E2), // Sapphire refraction
                            Color(0x66FFFFFF)  // Lower rim reflection
                        )
                    )
                ),
                shape = CircleShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                onClick()
            }
            .size(42.dp)
            .testTag(if (isFullscreen) "detail_fullscreen_exit_button" else "detail_fullscreen_expand_button"),
        contentAlignment = Alignment.Center
    ) {
        // Animated White Hover / Click Glow Layer
        if (whiteHoverAlpha > 0.001f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFFFFFFF).copy(alpha = whiteHoverAlpha))
            )
        }

        // Crisp luminous icon with animated rotation
        Icon(
            imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
            contentDescription = if (isFullscreen) "Exit Fullscreen" else "Expand Fullscreen",
            tint = Color(0xFFFFFFFF),
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer {
                    rotationZ = iconRotation
                }
        )
    }
}

@Composable
fun TabbedDropdownEpisodeSelector(
    movie: Movie,
    selectedEpisodeId: String?,
    episodeProgressMap: Map<String, EpisodeDownloadProgress> = emptyMap(),
    onSelectEpisode: (Episode) -> Unit,
    modifier: Modifier = Modifier
) {
    if (movie.episodes.isEmpty()) return

    val sortedEpisodes = remember(movie.episodes) {
        movie.episodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
    }
    val seasons = remember(sortedEpisodes) {
        val list = sortedEpisodes.map { it.seasonNumber }.distinct().sorted()
        if (list.isEmpty()) listOf(1) else list
    }
    var selectedSeason by remember(movie.id) {
        mutableStateOf(seasons.firstOrNull() ?: 1)
    }

    val episodesInCurrentSeason = remember(sortedEpisodes, selectedSeason) {
        sortedEpisodes.filter { it.seasonNumber == selectedSeason }.sortedBy { it.episodeNumber }
    }

    val activeEpisode = remember(sortedEpisodes, selectedEpisodeId) {
        sortedEpisodes.firstOrNull { it.id == selectedEpisodeId }
            ?: episodesInCurrentSeason.firstOrNull() ?: sortedEpisodes.firstOrNull()
    }

    var isEpisodeDropdownExpanded by remember { mutableStateOf(false) }
    var isSeasonDropdownExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceDark)
            .border(BorderStroke(1.2.dp, CinematicRed.copy(alpha = 0.35f)), RoundedCornerShape(16.dp))
            .padding(16.dp)
            .testTag("detail_series_tabbed_dropdown_selector")
    ) {
        // TOP HEADER: Title + Season Picker / Badge + Total Count
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = CinematicRed.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.VideoLibrary,
                            contentDescription = null,
                            tint = CinematicRed,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Episodes & Seasons",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${movie.episodes.size} Total Episodes",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            // Season Selector Dropdown (if multiple seasons)
            if (seasons.size > 1) {
                Box {
                    Surface(
                        color = SurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Color(0xFFFFFFFF).copy(alpha = 0.12f)),
                        modifier = Modifier
                            .clickable { isSeasonDropdownExpanded = true }
                            .testTag("season_dropdown_trigger")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Season $selectedSeason",
                                color = TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = if (isSeasonDropdownExpanded) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                                contentDescription = "Select Season",
                                tint = CinematicRed,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = isSeasonDropdownExpanded,
                        onDismissRequest = { isSeasonDropdownExpanded = false },
                        modifier = Modifier.background(SurfaceElevated)
                    ) {
                        seasons.forEach { season ->
                            val isSelected = season == selectedSeason
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Season $season",
                                        color = if (isSelected) CinematicRed else TextPrimary,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        fontSize = 14.sp
                                    )
                                },
                                onClick = {
                                    selectedSeason = season
                                    isSeasonDropdownExpanded = false
                                    val firstEpInSeason = movie.episodes.firstOrNull { it.seasonNumber == season }
                                    if (firstEpInSeason != null) {
                                        onSelectEpisode(firstEpInSeason)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 1. INTERACTIVE DROPDOWN EPISODE SELECTOR TRIGGER
        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                color = SurfaceElevated,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, CinematicRed.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isEpisodeDropdownExpanded = true }
                    .testTag("episode_dropdown_selector_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            color = CinematicRed,
                            shape = CircleShape,
                            modifier = Modifier.size(24.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Playing",
                                    tint = Color(0xFFFFFFFF),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (activeEpisode != null) {
                                    if (activeEpisode.title.startsWith("Episode", ignoreCase = true)) {
                                        activeEpisode.title
                                    } else {
                                        "Episode ${activeEpisode.episodeNumber}: ${activeEpisode.title}"
                                    }
                                } else {
                                    "Select Episode"
                                },
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (activeEpisode != null) {
                                Text(
                                    text = "${activeEpisode.durationMinutes} min • Playing now",
                                    color = CinematicRed,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = CinematicRed.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "SELECT",
                                color = CinematicRed,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = if (isEpisodeDropdownExpanded) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                            contentDescription = "Dropdown Menu",
                            tint = Color(0xFFFFFFFF),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            // Dropdown Menu popup listing all episodes for 1-tap switching
            DropdownMenu(
                expanded = isEpisodeDropdownExpanded,
                onDismissRequest = { isEpisodeDropdownExpanded = false },
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .background(SurfaceElevated)
            ) {
                episodesInCurrentSeason.forEach { ep ->
                    val isSelected = (ep.id == selectedEpisodeId)
                    DropdownMenuItem(
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Default.PlayArrow else Icons.Default.VideoLibrary,
                                        contentDescription = null,
                                        tint = if (isSelected) CinematicRed else TextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = if (ep.title.startsWith("Episode", ignoreCase = true)) {
                                                ep.title
                                            } else {
                                                "Episode ${ep.episodeNumber}: ${ep.title}"
                                            },
                                            color = if (isSelected) CinematicRed else TextPrimary,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${ep.durationMinutes} min",
                                            color = TextSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                val epProgress = episodeProgressMap[ep.id]
                                val isEpDownloading = epProgress?.isDownloading == true
                                val isEpCached = epProgress?.isCompleted == true

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (isEpDownloading) {
                                        Surface(
                                            color = CinematicRed.copy(alpha = 0.2f),
                                            shape = RoundedCornerShape(4.dp),
                                            border = BorderStroke(1.dp, CinematicRed.copy(alpha = 0.4f))
                                        ) {
                                            Text(
                                                text = "${epProgress.progressPercent}% ⬇",
                                                color = CinematicRed,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                    } else if (isEpCached) {
                                        Surface(
                                            color = Color(0xFF2E2E2E).copy(alpha = 0.2f),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = "✓ CACHED",
                                                color = Color(0xFF2E2E2E),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    if (isSelected) {
                                        Surface(
                                            color = CinematicRed,
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = "PLAYING",
                                                color = Color(0xFFFFFFFF),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        onClick = {
                            isEpisodeDropdownExpanded = false
                            onSelectEpisode(ep)
                        },
                        modifier = Modifier.testTag("dropdown_item_episode_${ep.episodeNumber}")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 2. TABBED EPISODE QUICK-SWITCH STRIP
        Text(
            text = "Quick Episode Tabs:",
            color = TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )

        Spacer(modifier = Modifier.height(8.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(episodesInCurrentSeason) { ep ->
                val isSelected = (ep.id == selectedEpisodeId)
                val epProgress = episodeProgressMap[ep.id]
                val isEpDownloading = epProgress?.isDownloading == true
                val isEpCached = epProgress?.isCompleted == true

                Surface(
                    color = if (isSelected) CinematicRed else SurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    border = if (isSelected) {
                        BorderStroke(1.5.dp, Color(0xFFFFFFFF).copy(alpha = 0.85f))
                    } else if (isEpDownloading) {
                        BorderStroke(1.dp, CinematicRed)
                    } else if (isEpCached) {
                        BorderStroke(1.dp, Color(0xFF2E2E2E).copy(alpha = 0.5f))
                    } else {
                        BorderStroke(1.dp, Color(0xFFFFFFFF).copy(alpha = 0.08f))
                    },
                    modifier = Modifier
                        .clickable {
                            onSelectEpisode(ep)
                        }
                        .testTag("tabbed_episode_chip_${ep.episodeNumber}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Default.PlayArrow else Icons.Default.VideoLibrary,
                            contentDescription = null,
                            tint = if (isSelected) Color(0xFFFFFFFF) else if (isEpDownloading) CinematicRed else TextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isEpDownloading) {
                                "Ep ${ep.episodeNumber} (${epProgress.progressPercent}%)"
                            } else if (isEpCached) {
                                "Ep ${ep.episodeNumber} ✓"
                            } else {
                                "Ep ${ep.episodeNumber}"
                            },
                            color = if (isSelected) Color(0xFFFFFFFF) else if (isEpDownloading) CinematicRed else if (isEpCached) Color(0xFF2E2E2E) else TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected || isEpDownloading) FontWeight.Bold else FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${ep.durationMinutes}m",
                            color = if (isSelected) Color(0xFFFFFFFF).copy(alpha = 0.8f) else TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

/**
 * Clean, compact box card with episode number (no cover image),
 * duration, size, offline status, play action, and real-time download status.
 */
@Composable
fun EpisodeBoxCard(
    episode: Episode,
    movie: Movie,
    isSelected: Boolean = false,
    downloadItem: DownloadItem?,
    workProgress: EpisodeDownloadProgress? = null,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDownloading = workProgress?.isDownloading == true || downloadItem?.status == DownloadStatus.DOWNLOADING
    val isCompleted = (downloadItem != null && isDownloadVerifiedComplete(downloadItem, context)) ||
        (downloadItem == null && workProgress?.isCompleted == true)
    val isPaused = !isDownloading && !isCompleted && (workProgress?.isPaused == true || downloadItem?.status == DownloadStatus.PAUSED)
    val isFailedOrMissing = !isDownloading && !isCompleted && (
        workProgress?.isFailed == true ||
            downloadItem?.status == DownloadStatus.FAILED ||
            downloadItem?.status == DownloadStatus.COMPLETED
        )

    val progressFraction = when {
        isCompleted -> 1.0f
        workProgress?.isDownloading == true -> workProgress.progressFraction
        downloadItem != null -> downloadItem.progress
        else -> 0f
    }.coerceIn(0f, 1f)

    val progressPercent = (progressFraction * 100).toInt()

    val bytesDownloaded = when {
        workProgress != null && workProgress.bytesDownloaded > 0L -> workProgress.bytesDownloaded
        downloadItem != null && downloadItem.downloadedBytes > 0L -> downloadItem.downloadedBytes
        else -> (progressFraction * episode.fileSizeMb * 1024L * 1024L).toLong()
    }

    val totalBytes = when {
        workProgress != null && workProgress.totalBytes > 0L -> workProgress.totalBytes
        downloadItem != null && downloadItem.totalBytes > 0L -> downloadItem.totalBytes
        episode.fileSizeMb > 0 -> episode.fileSizeMb * 1024L * 1024L
        else -> 0L
    }

    Surface(
        color = if (isSelected) SurfaceElevated else SurfaceDark,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            1.dp,
            when {
                isSelected -> CinematicRed
                isDownloading -> CinematicRed.copy(alpha = 0.6f)
                isCompleted -> Color(0xFF2E2E2E).copy(alpha = 0.5f)
                else -> Color(0xFFFFFFFF).copy(alpha = 0.08f)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .clickable { onPlay() }
            .testTag("detail_episode_box_card_${episode.episodeNumber}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Little box card with number episode
                Surface(
                    color = if (isSelected) CinematicRed else if (isCompleted) Color(0xFF161616) else SurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) CinematicRed else if (isCompleted) Color(0xFF2E2E2E) else Color(0xFFFFFFFF).copy(alpha = 0.12f)
                    ),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "EP",
                                color = if (isSelected || isCompleted) Color(0xFFFFFFFF).copy(alpha = 0.7f) else TextSecondary,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${episode.episodeNumber}",
                                color = if (isSelected || isCompleted) Color(0xFFFFFFFF) else TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Episode Title and details
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = episode.title.ifBlank { "Episode ${episode.episodeNumber}" },
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${episode.durationMinutes} min • ${episode.fileSizeMb} MB",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                        if (isCompleted) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = Color(0xFF2E2E2E).copy(alpha = 0.18f),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = "Offline Ready",
                                    color = Color(0xFFC9C9C9),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        } else if (isDownloading) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = CinematicRed.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = "Downloading $progressPercent%",
                                    color = CinematicRed,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        } else if (isPaused) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = AmberGold.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = "Paused ($progressPercent%)",
                                    color = AmberGold,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        } else if (isFailedOrMissing) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = CinematicRed.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = "Not Complete",
                                    color = CinematicRed,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }

                // Action buttons: Download status / Play
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isDownloading) {
                        IconButton(
                            onClick = { onCancelDownload?.invoke() },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cancel Download",
                                tint = CinematicRed,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else if (isCompleted) {
                        IconButton(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Downloaded Offline",
                                tint = Color(0xFF2E2E2E),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    } else {
                        IconButton(
                            onClick = onDownload,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = "Download Episode",
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onPlay,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Play Episode",
                            tint = if (isSelected) CinematicRed else Color(0xFFFFFFFF),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            // Real-time download progress bar and detailed byte status
            if (isDownloading) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = CinematicRed,
                    trackColor = SurfaceElevated
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (totalBytes > 0) "${formatBytes(bytesDownloaded)} / ${formatBytes(totalBytes)} ($progressPercent%)" else "${formatBytes(bytesDownloaded)} downloaded ($progressPercent%)",
                        color = TextSecondary,
                        fontSize = 10.sp
                    )
                    val speed = workProgress?.speedText.orEmpty()
                    Text(
                        text = if (speed.isNotBlank()) speed else "Downloading...",
                        color = AmberGold,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
fun MovieEpisodesSection(
    movie: Movie,
    downloads: List<DownloadItem>,
    episodeProgressMap: Map<String, EpisodeDownloadProgress> = emptyMap(),
    selectedEpisodeId: String? = null,
    onSelectEpisode: ((Episode) -> Unit)? = null,
    onPlayEpisode: (Episode) -> Unit,
    onDownloadEpisode: (Episode) -> Unit,
    onCancelDownloadEpisode: ((Episode) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val sortedEpisodes = remember(movie.episodes, movie.videoStreamUrl) {
        EpisodePlaybackUtils.buildSortedEpisodes(movie)
    }
    val seasons = remember(sortedEpisodes) {
        val list = sortedEpisodes.map { it.seasonNumber }.distinct().sorted()
        if (list.isEmpty()) listOf(1) else list
    }
    var selectedSeason by remember(movie.id) {
        mutableStateOf(seasons.firstOrNull() ?: 1)
    }
    var showAllEpisodesDialog by remember { mutableStateOf(false) }

    val episodesInSeason = remember(sortedEpisodes, selectedSeason) {
        sortedEpisodes.filter { it.seasonNumber == selectedSeason }.sortedBy { it.episodeNumber }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Section Header: Resources Detector & Server Info
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Resources Detector",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Source: MovieRoom Server • 1080p FHD",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Source Info",
                        tint = TextSecondary.copy(alpha = 0.7f),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }

            Surface(
                color = CinematicRed.copy(alpha = 0.15f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = "${sortedEpisodes.size} Total",
                    color = CinematicRed,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Season selector tabs (S01, S02, S03...)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(seasons) { season ->
                val isSelected = season == selectedSeason
                val seasonLabel = "S" + season.toString().padStart(2, '0')
                Surface(
                    color = if (isSelected) SurfaceElevated else SurfaceDark,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSelected) CinematicRed else Color(0xFFFFFFFF).copy(alpha = 0.08f)
                    ),
                    modifier = Modifier
                        .clickable { selectedSeason = season }
                        .testTag("season_tab_$season")
                ) {
                    Text(
                        text = seasonLabel,
                        color = if (isSelected) CinematicRed else TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 2-Column Episode Cards Grid (MovieBox Style)
        val chunkedEpisodes = remember(episodesInSeason) {
            episodesInSeason.chunked(2)
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            chunkedEpisodes.forEach { rowEpisodes ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val firstEp = rowEpisodes[0]
                    val firstDownload = downloads.find {
                        (it.episodeId == firstEp.id || it.id == "${movie.id}_ep_${firstEp.id}") && it.movieId == movie.id
                    }
                    val firstProgress = episodeProgressMap[firstEp.id]

                    MovieBoxEpisodeGridCard(
                        episode = firstEp,
                        movie = movie,
                        isSelected = (firstEp.id == selectedEpisodeId),
                        downloadItem = firstDownload,
                        workProgress = firstProgress,
                        onPlay = {
                            onSelectEpisode?.invoke(firstEp)
                            onPlayEpisode(firstEp)
                        },
                        onDownload = { onDownloadEpisode(firstEp) },
                        onCancelDownload = { onCancelDownloadEpisode?.invoke(firstEp) },
                        modifier = Modifier.weight(1f)
                    )

                    if (rowEpisodes.size > 1) {
                        val secondEp = rowEpisodes[1]
                        val secondDownload = downloads.find {
                            (it.episodeId == secondEp.id || it.id == "${movie.id}_ep_${secondEp.id}") && it.movieId == movie.id
                        }
                        val secondProgress = episodeProgressMap[secondEp.id]

                        MovieBoxEpisodeGridCard(
                            episode = secondEp,
                            movie = movie,
                            isSelected = (secondEp.id == selectedEpisodeId),
                            downloadItem = secondDownload,
                            workProgress = secondProgress,
                            onPlay = {
                                onSelectEpisode?.invoke(secondEp)
                                onPlayEpisode(secondEp)
                            },
                            onDownload = { onDownloadEpisode(secondEp) },
                            onCancelDownload = { onCancelDownloadEpisode?.invoke(secondEp) },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        // Odd number of episodes: fill the second slot with "All Episodes" card
                        AllEpisodesCard(
                            onClick = { showAllEpisodesDialog = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // If even number of episodes and at least 2 episodes exist, show "All Episodes" card
            if (chunkedEpisodes.isNotEmpty() && episodesInSeason.size % 2 == 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AllEpisodesCard(
                        onClick = { showAllEpisodesDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Centered Floating Download Season Button
        val seasonContext = LocalContext.current
        val seasonHasUndownloaded = episodesInSeason.any { ep ->
            downloads.none {
                (it.episodeId == ep.id || it.id == "${movie.id}_ep_${ep.id}") && isDownloadVerifiedComplete(it, seasonContext)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = Color(0xFF8A8A8A), // MovieBox green download accent
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .clickable {
                        episodesInSeason.forEach { ep ->
                            val isDownloaded = downloads.any {
                                (it.episodeId == ep.id || it.id == "${movie.id}_ep_${ep.id}") && isDownloadVerifiedComplete(it, seasonContext)
                            }
                            if (!isDownloaded) {
                                onDownloadEpisode(ep)
                            }
                        }
                    }
                    .testTag("download_season_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "Download Season",
                        tint = Color(0xFFFFFFFF),
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (seasonHasUndownloaded) "Download Season $selectedSeason" else "Season $selectedSeason Downloaded",
                        color = Color(0xFFFFFFFF),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    // All Episodes Dialog
    if (showAllEpisodesDialog) {
        AllEpisodesDialog(
            movie = movie,
            episodes = sortedEpisodes,
            selectedEpisodeId = selectedEpisodeId,
            downloads = downloads,
            episodeProgressMap = episodeProgressMap,
            onDismiss = { showAllEpisodesDialog = false },
            onPlayEpisode = { ep ->
                showAllEpisodesDialog = false
                onSelectEpisode?.invoke(ep)
                onPlayEpisode(ep)
            },
            onDownloadEpisode = onDownloadEpisode
        )
    }
}

/**
 * Clean, MovieBox-styled 2-Column Episode Card.
 * Tapping anywhere except the download icon triggers inline playback in the player above.
 * Tapping the download icon directly initiates an offline download.
 */
@Composable
fun MovieBoxEpisodeGridCard(
    episode: Episode,
    movie: Movie,
    isSelected: Boolean = false,
    downloadItem: DownloadItem?,
    workProgress: EpisodeDownloadProgress? = null,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDownloading = workProgress?.isDownloading == true || downloadItem?.status == DownloadStatus.DOWNLOADING
    val isCompleted = (downloadItem != null && isDownloadVerifiedComplete(downloadItem, context)) ||
        (downloadItem == null && workProgress?.isCompleted == true)

    val codeText = "S" + episode.seasonNumber.toString().padStart(2, '0') +
            " EP" + episode.episodeNumber.toString().padStart(2, '0')

    val sizeText = if (episode.fileSizeMb > 0) "${episode.fileSizeMb}MB" else "805MB"
    val durationText = if (episode.durationMinutes > 0) {
        WatchHistoryManager.formatTimestamp(episode.durationMinutes * 60_000L)
    } else {
        "44:12"
    }
    val subtitleText = if (episode.title.isNotBlank() && !episode.title.startsWith("Episode", ignoreCase = true)) {
        episode.title
    } else {
        "Uploaded by MovieRoom"
    }

    Surface(
        color = if (isSelected) SurfaceElevated else SurfaceDark,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) CinematicRed else Color(0xFFFFFFFF).copy(alpha = 0.08f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .height(96.dp)
            .clickable { onPlay() }
            .testTag("moviebox_ep_${episode.seasonNumber}_${episode.episodeNumber}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Row: Code & Direct Download Icon
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = codeText,
                    color = if (isSelected) CinematicRed else Color(0xFFFFFFFF),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )

                // Direct download / progress action
                Box(
                    modifier = Modifier.size(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isDownloading -> {
                            val pct = workProgress?.progressPercent ?: ((downloadItem?.progress ?: 0f) * 100).toInt()
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clickable { onCancelDownload?.invoke() },
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = Color(0xFFC9C9C9),
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "$pct",
                                    color = Color(0xFFC9C9C9),
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        isCompleted -> {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Downloaded",
                                tint = Color(0xFFC9C9C9),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        else -> {
                            IconButton(
                                onClick = onDownload,
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = "Download Episode",
                                    tint = Color(0xFFC9C9C9),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Middle: Size and Duration
            Text(
                text = "$sizeText • $durationText",
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )

            // Bottom: Subtitle / Source uploader
            Text(
                text = subtitleText,
                color = TextSecondary.copy(alpha = 0.75f),
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun AllEpisodesCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = SurfaceDark,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color(0xFFFFFFFF).copy(alpha = 0.08f)),
        modifier = modifier
            .fillMaxWidth()
            .height(96.dp)
            .clickable { onClick() }
            .testTag("all_episodes_card")
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "All Episodes",
                    color = Color(0xFFFFFFFF),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "View All Episodes",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun AllEpisodesDialog(
    movie: Movie,
    episodes: List<Episode>,
    selectedEpisodeId: String?,
    downloads: List<DownloadItem>,
    episodeProgressMap: Map<String, EpisodeDownloadProgress>,
    onDismiss: () -> Unit,
    onPlayEpisode: (Episode) -> Unit,
    onDownloadEpisode: (Episode) -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = ObsidianBlack,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color(0xFFFFFFFF).copy(alpha = 0.12f)),
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Dialog Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = movie.title,
                            color = Color(0xFFFFFFFF),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "All Episodes (${episodes.size})",
                            color = CinematicRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = Color(0xFFFFFFFF)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Scrollable episodes list
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(episodes) { ep ->
                        val dialogContext = LocalContext.current
                        val isSelected = ep.id == selectedEpisodeId
                        val isDownloaded = downloads.any {
                            (it.episodeId == ep.id || it.id == "${movie.id}_ep_${ep.id}") && isDownloadVerifiedComplete(it, dialogContext)
                        }
                        val isDownloading = episodeProgressMap[ep.id]?.isDownloading == true ||
                                downloads.any {
                                    (it.episodeId == ep.id || it.id == "${movie.id}_ep_${ep.id}") && it.status == DownloadStatus.DOWNLOADING
                                }

                        Surface(
                            color = if (isSelected) SurfaceElevated else SurfaceDark,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (isSelected) CinematicRed else Color(0xFFFFFFFF).copy(alpha = 0.06f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPlayEpisode(ep) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "S${ep.seasonNumber.toString().padStart(2, '0')} E${ep.episodeNumber.toString().padStart(2, '0')}: ${ep.title}",
                                        color = if (isSelected) CinematicRed else Color(0xFFFFFFFF),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = "${if (ep.fileSizeMb > 0) "${ep.fileSizeMb}MB" else "805MB"} • ${if (ep.durationMinutes > 0) "${ep.durationMinutes} min" else "44 min"}",
                                        color = TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    when {
                                        isDownloading -> {
                                            CircularProgressIndicator(
                                                color = Color(0xFFC9C9C9),
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        isDownloaded -> {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = "Downloaded",
                                                tint = Color(0xFFC9C9C9),
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                        else -> {
                                            IconButton(
                                                onClick = { onDownloadEpisode(ep) },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Download,
                                                    contentDescription = "Download",
                                                    tint = Color(0xFFC9C9C9),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact horizontal carousel preview card with 16:9 thumbnail and quick play action.
 */
@Composable
fun EpisodeCarouselThumbnailCard(
    episode: Episode,
    movie: Movie,
    isSelected: Boolean,
    downloadItem: DownloadItem?,
    workProgress: EpisodeDownloadProgress? = null,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coverUrl = movie.coverUrl
    val context = LocalContext.current
    val isDownloading = workProgress?.isDownloading == true || downloadItem?.status == DownloadStatus.DOWNLOADING
    val isCompleted = (downloadItem != null && isDownloadVerifiedComplete(downloadItem, context)) ||
        (downloadItem == null && workProgress?.isCompleted == true)

    Surface(
        color = if (isSelected) SurfaceElevated else SurfaceDark,
        shape = RoundedCornerShape(12.dp),
        border = when {
            isSelected -> BorderStroke(1.5.dp, CinematicRed)
            isDownloading -> BorderStroke(1.dp, CinematicRed.copy(alpha = 0.6f))
            isCompleted -> BorderStroke(1.dp, Color(0xFF2E2E2E).copy(alpha = 0.5f))
            else -> BorderStroke(1.dp, Color(0xFFFFFFFF).copy(alpha = 0.08f))
        },
        modifier = modifier
            .width(140.dp)
            .clickable { onPlay() }
            .testTag("carousel_ep_${episode.episodeNumber}")
    ) {
        Column(modifier = Modifier.padding(6.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(SurfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                val epCover = com.example.util.MovieCoverUtils.resolveCoverUrl(movie.title, coverUrl, movie.genres)
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(epCover)
                        .crossfade(true)
                        .build(),
                    contentDescription = episode.title,
                    contentScale = ContentScale.Crop,
                    loading = {
                        Box(
                            modifier = Modifier.fillMaxSize().background(SurfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = CinematicRed,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    },
                    error = {
                        Box(
                            modifier = Modifier.fillMaxSize().background(SurfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Movie,
                                contentDescription = null,
                                tint = CinematicRed.copy(alpha = 0.6f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Dark gradient scrim
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))
                            )
                        )
                )

                // Center Play Icon
                Surface(
                    color = if (isSelected) CinematicRed else Color.Black.copy(alpha = 0.6f),
                    shape = CircleShape,
                    modifier = Modifier.size(24.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Play",
                            tint = Color(0xFFFFFFFF),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                // Top Episode Number Badge
                Surface(
                    color = if (isSelected) CinematicRed else Color.Black.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                ) {
                    Text(
                        text = "EP ${episode.episodeNumber}",
                        color = Color(0xFFFFFFFF),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }

                // Bottom Duration Badge
                Surface(
                    color = Color.Black.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(3.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                ) {
                    Text(
                        text = "${episode.durationMinutes}m",
                        color = Color(0xFFFFFFFF),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = if (episode.title.startsWith("Episode", ignoreCase = true)) {
                    episode.title
                } else {
                    "Ep ${episode.episodeNumber}: ${episode.title}"
                },
                color = if (isSelected) CinematicRed else TextPrimary,
                fontSize = 11.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Clean, modern 2-Column Grid Episode Card with large 16:9 thumbnail preview,
 * rich badges, offline status, and intuitive action controls.
 */
@Composable
fun EpisodeGridCard(
    episode: Episode,
    movie: Movie,
    isSelected: Boolean = false,
    downloadItem: DownloadItem?,
    workProgress: EpisodeDownloadProgress? = null,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val coverUrl = movie.coverUrl
    val context = LocalContext.current
    val isDownloading = workProgress?.isDownloading == true || downloadItem?.status == DownloadStatus.DOWNLOADING
    val isCompleted = (downloadItem != null && isDownloadVerifiedComplete(downloadItem, context)) ||
        (downloadItem == null && workProgress?.isCompleted == true)

    val progressFraction = when {
        isCompleted -> 1.0f
        workProgress?.isDownloading == true -> workProgress.progressFraction
        downloadItem?.status == DownloadStatus.DOWNLOADING -> downloadItem.progress
        else -> 0f
    }.coerceIn(0f, 1f)

    val progressPercent = when {
        isCompleted -> 100
        workProgress?.isDownloading == true -> workProgress.progressPercent
        downloadItem?.status == DownloadStatus.DOWNLOADING -> (downloadItem.progress * 100).toInt()
        else -> 0
    }.coerceIn(0, 100)

    Surface(
        color = if (isSelected) SurfaceElevated else SurfaceDark,
        shape = RoundedCornerShape(14.dp),
        border = when {
            isSelected -> BorderStroke(1.8.dp, CinematicRed)
            isDownloading -> BorderStroke(1.2.dp, CinematicRed.copy(alpha = 0.65f))
            isCompleted -> BorderStroke(1.dp, Color(0xFF2E2E2E).copy(alpha = 0.45f))
            else -> BorderStroke(1.dp, Color(0xFFFFFFFF).copy(alpha = 0.08f))
        },
        shadowElevation = if (isSelected) 6.dp else 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .clickable { onPlay() }
            .testTag("grid_episode_card_${episode.episodeNumber}")
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            // 1. 16:9 Thumbnail Preview with Scrim & Badges
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                val epCover = com.example.util.MovieCoverUtils.resolveCoverUrl(movie.title, coverUrl, movie.genres)
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(epCover)
                        .crossfade(true)
                        .build(),
                    contentDescription = episode.title,
                    contentScale = ContentScale.Crop,
                    loading = {
                        Box(
                            modifier = Modifier.fillMaxSize().background(SurfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = CinematicRed,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    error = {
                        Box(
                            modifier = Modifier.fillMaxSize().background(SurfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Movie,
                                contentDescription = null,
                                tint = CinematicRed.copy(alpha = 0.6f),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Dark Scrim Overlay
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.35f),
                                    Color.Black.copy(alpha = 0.65f)
                                )
                            )
                        )
                )

                // Big Centered Play Trigger
                Surface(
                    color = if (isSelected) CinematicRed else Color.Black.copy(alpha = 0.65f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, Color(0xFFFFFFFF).copy(alpha = 0.3f)),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Play Episode",
                            tint = Color(0xFFFFFFFF),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Top-Left Episode Number Badge
                Surface(
                    color = if (isSelected) CinematicRed else Color.Black.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(0.8.dp, if (isSelected) Color(0xFFFFFFFF).copy(alpha = 0.5f) else Color(0xFFFFFFFF).copy(alpha = 0.15f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = "EP ${episode.episodeNumber}",
                        color = Color(0xFFFFFFFF),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.5.dp)
                    )
                }

                // Top-Right Status Badge (Playing / Cached / Download %)
                if (isDownloading) {
                    Surface(
                        color = CinematicRed.copy(alpha = 0.9f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = "$progressPercent% ⬇",
                            color = Color(0xFFFFFFFF),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.5.dp)
                        )
                    }
                } else if (isCompleted) {
                    Surface(
                        color = Color(0xFF2E2E2E).copy(alpha = 0.9f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = "✓ CACHED",
                            color = Color(0xFFFFFFFF),
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.5.dp)
                        )
                    }
                } else if (isSelected) {
                    Surface(
                        color = CinematicRed,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = "PLAYING",
                            color = Color(0xFFFFFFFF),
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.5.dp)
                        )
                    }
                }

                // Bottom-Right Duration Badge
                Surface(
                    color = Color.Black.copy(alpha = 0.8f),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                ) {
                    Text(
                        text = "${episode.durationMinutes} min",
                        color = Color(0xFFFFFFFF),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 2. Episode Title
            Text(
                text = if (episode.title.startsWith("Episode", ignoreCase = true)) {
                    episode.title
                } else {
                    "Episode ${episode.episodeNumber}: ${episode.title}"
                },
                color = if (isSelected) CinematicRed else TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 17.sp
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Episode Metadata (Size & Season)
            Text(
                text = "Season ${episode.seasonNumber} • ${episode.fileSizeMb} MB",
                color = TextSecondary,
                fontSize = 11.sp
            )

            // Live Download Progress Bar if Downloading
            if (isDownloading) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = CinematicRed,
                    trackColor = SurfaceDark
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 3. Action Buttons Row (Play & Download)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Quick Play Action Pill
                Surface(
                    color = if (isSelected) CinematicRed else CinematicRed.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, CinematicRed.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .clickable { onPlay() }
                        .weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 5.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = if (isSelected) Color(0xFFFFFFFF) else CinematicRed,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = if (isSelected) "Playing" else "Play",
                            color = if (isSelected) Color(0xFFFFFFFF) else CinematicRed,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Download Button / Status Icon
                if (isDownloading) {
                    IconButton(
                        onClick = { onCancelDownload?.invoke() },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cancel Download",
                            tint = CinematicRed,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else if (isCompleted) {
                    IconButton(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Cached",
                            tint = Color(0xFF2E2E2E),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = onDownload,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Download Episode",
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EpisodeDetailCard(
    episode: Episode,
    movie: Movie,
    isSelected: Boolean = false,
    downloadItem: DownloadItem?,
    workProgress: EpisodeDownloadProgress? = null,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val coverUrl = movie.coverUrl
    val context = LocalContext.current

    val isDownloading = workProgress?.isDownloading == true || downloadItem?.status == DownloadStatus.DOWNLOADING
    val isCompleted = (downloadItem != null && isDownloadVerifiedComplete(downloadItem, context)) ||
        (downloadItem == null && workProgress?.isCompleted == true)

    val progressFraction = when {
        isCompleted -> 1.0f
        workProgress?.isDownloading == true -> workProgress.progressFraction
        downloadItem?.status == DownloadStatus.DOWNLOADING -> downloadItem.progress
        else -> 0f
    }.coerceIn(0f, 1f)

    val progressPercent = when {
        isCompleted -> 100
        workProgress?.isDownloading == true -> workProgress.progressPercent
        downloadItem?.status == DownloadStatus.DOWNLOADING -> (downloadItem.progress * 100).toInt()
        else -> 0
    }.coerceIn(0, 100)

    val bytesDownloaded = when {
        workProgress != null && workProgress.bytesDownloaded > 0L -> workProgress.bytesDownloaded
        downloadItem != null && downloadItem.downloadedBytes > 0L -> downloadItem.downloadedBytes
        else -> (progressFraction * episode.fileSizeMb * 1024L * 1024L).toLong()
    }

    val totalBytes = when {
        workProgress != null && workProgress.totalBytes > 0L -> workProgress.totalBytes
        downloadItem != null && downloadItem.totalBytes > 0L -> downloadItem.totalBytes
        episode.fileSizeMb > 0 -> episode.fileSizeMb * 1024L * 1024L
        else -> 0L
    }

    Surface(
        color = if (isSelected) SurfaceElevated else SurfaceDark,
        shape = RoundedCornerShape(12.dp),
        border = when {
            isSelected -> BorderStroke(1.5.dp, CinematicRed)
            isDownloading -> BorderStroke(1.dp, CinematicRed.copy(alpha = 0.5f))
            else -> BorderStroke(1.dp, Color(0xFFFFFFFF).copy(alpha = 0.05f))
        },
        modifier = modifier
            .fillMaxWidth()
            .clickable { onPlay() }
            .testTag("detail_episode_card_${episode.episodeNumber}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Thumbnail with overlay Play icon
                Box(
                    modifier = Modifier
                        .width(110.dp)
                        .height(65.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(SurfaceElevated),
                    contentAlignment = Alignment.Center
                ) {
                    val epCover = com.example.util.MovieCoverUtils.resolveCoverUrl(movie.title, coverUrl, movie.genres)
                    SubcomposeAsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(epCover)
                            .crossfade(true)
                            .build(),
                        contentDescription = episode.title,
                        contentScale = ContentScale.Crop,
                        loading = {
                            Box(
                                modifier = Modifier.fillMaxSize().background(SurfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = CinematicRed,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        },
                        error = {
                            Box(
                                modifier = Modifier.fillMaxSize().background(SurfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Movie,
                                    contentDescription = null,
                                    tint = CinematicRed.copy(alpha = 0.6f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(if (isSelected) CinematicRed.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Play Episode",
                            tint = Color(0xFFFFFFFF),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (episode.title.startsWith("Episode", ignoreCase = true)) {
                                episode.title
                            } else {
                                "Episode ${episode.episodeNumber}: ${episode.title}"
                            },
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isDownloading) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = CinematicRed.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(4.dp),
                                border = BorderStroke(1.dp, CinematicRed.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                ) {
                                    CircularProgressIndicator(
                                        progress = { progressFraction },
                                        color = CinematicRed,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(10.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "$progressPercent%",
                                        color = CinematicRed,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        } else if (isCompleted) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = Color(0xFF2E2E2E).copy(alpha = 0.18f),
                                shape = RoundedCornerShape(4.dp),
                                border = BorderStroke(1.dp, Color(0xFF2E2E2E).copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = "CACHED",
                                    color = Color(0xFF2E2E2E),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        } else if (isSelected) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = CinematicRed,
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = "PLAYING",
                                    color = Color(0xFFFFFFFF),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "${episode.durationMinutes} min • ${episode.fileSizeMb} MB",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }

                // Download / Action Button for Episode
                if (isDownloading) {
                    IconButton(
                        onClick = { onCancelDownload?.invoke() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cancel Download",
                            tint = CinematicRed,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else if (isCompleted) {
                    IconButton(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Cached Locally",
                            tint = Color(0xFF2E2E2E),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = onDownload,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Download Episode",
                            tint = TextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Real-time Download Progress Indicator Box
            if (isDownloading) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = SurfaceElevated.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, CinematicRed.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Caching episode locally...",
                                color = TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "$progressPercent%",
                                color = CinematicRed,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = CinematicRed,
                            trackColor = SurfaceDark
                        )
                        Spacer(modifier = Modifier.height(5.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (totalBytes > 0) "${formatBytes(bytesDownloaded)} / ${formatBytes(totalBytes)}" else "${formatBytes(bytesDownloaded)} downloaded",
                                color = TextSecondary,
                                fontSize = 10.sp
                            )
                            val speed = workProgress?.speedText.orEmpty()
                            Text(
                                text = if (speed.isNotBlank()) speed else "Downloading...",
                                color = AmberGold,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            } else if (isCompleted) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = Color(0xFF2E2E2E),
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Available offline • ${formatBytes(totalBytes)}",
                        color = Color(0xFF2E2E2E),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (episode.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = episode.description,
                    color = TextSecondary.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024) {
        String.format("%.2f GB", mb / 1024.0)
    } else {
        String.format("%.1f MB", mb)
    }
}
