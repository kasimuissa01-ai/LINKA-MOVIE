@file:OptIn(
    androidx.media3.common.util.UnstableApi::class
)

package com.example.presentation.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.util.Rational
import android.content.Context
import android.content.pm.ActivityInfo
import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.example.presentation.components.Media3GestureOverlay
import com.example.util.SubtitleUtils
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.example.domain.model.Movie
import com.example.domain.model.Episode
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.foundation.layout.PaddingValues
import com.example.presentation.components.CinematicLoadingOverlay
import com.example.presentation.components.SubtitleCustomizerOverlay
import com.example.presentation.viewmodel.PlayerViewModel
import com.example.util.EpisodePlaybackUtils
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinematicRed
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Premium Netflix-Inspired Video Player Screen.
 *
 * Characteristics:
 * - Deterministic Landscape Orientation: Automatically locks to landscape upon entry,
 *   and restores portrait orientation immediately upon back/exit.
 * - Modern Immersive Fullscreen: Completely hides system status bars, navigation bars,
 *   clock, battery, and notification icons using WindowInsetsControllerCompat.
 * - Minimalist Controls: When controls are hidden, 100% of the display shows only the movie.
 * - Auto-Hide: Controls auto-fade after ~2.8s of inactivity during playback.
 * - Netflix Triad: Center -10s, large Play/Pause, +10s rewind/forward.
 * - Scrubber & Time: Clean seek bar and timestamps with speed & aspect ratio controls.
 */
@Composable
fun VideoPlayerScreen(
    movie: Movie,
    initialPositionMs: Long = 0L,
    episodeId: String? = null,
    playerViewModel: PlayerViewModel,
    onBackClick: () -> Unit,
    // Next recommended movie for non-series titles. The fullscreen route
    // currently passes neither value (AppNavigation has the catalog), so
    // the Next button then only appears for series; wiring these two
    // arguments at the call site enables it for movies with no other change.
    nextRecommendedMovie: Movie? = null,
    onPlayNextRecommended: ((Movie) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val coroutineScope = rememberCoroutineScope()
    val uiState by playerViewModel.uiState.collectAsState()

    val sortedEpisodes = remember(movie.episodes, movie.videoStreamUrl) {
        EpisodePlaybackUtils.buildSortedEpisodes(movie)
    }
    var activeEpisodeId by remember(movie.id, episodeId) {
        mutableStateOf(episodeId ?: sortedEpisodes.firstOrNull()?.id)
    }
    LaunchedEffect(uiState.currentEpisodeId) {
        val syncedId = uiState.currentEpisodeId
        if (!syncedId.isNullOrBlank() && syncedId != activeEpisodeId) {
            activeEpisodeId = syncedId
        }
    }
    val currentEpisode = remember(movie, activeEpisodeId, sortedEpisodes) {
        if (!activeEpisodeId.isNullOrBlank()) sortedEpisodes.firstOrNull { it.id == activeEpisodeId } else sortedEpisodes.firstOrNull()
    }

    var showSubtitleSheet by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showEpisodeModal by remember { mutableStateOf(false) }

    // Screen lock: hides all controls and swallows gestures (movie keeps
    // playing). A tap while locked briefly shows only the unlock button.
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

    // Next: next episode for series, else next recommended movie if wired.
    val nextEpisode = remember(movie, activeEpisodeId) {
        if (movie.episodes.isNotEmpty()) {
            EpisodePlaybackUtils.resolveNextEpisode(movie, activeEpisodeId)
        } else null
    }
    val hasNext = nextEpisode != null ||
        (nextRecommendedMovie != null && onPlayNextRecommended != null)
    val nextLabel = nextEpisode?.let {
        "S${it.seasonNumber}E${it.episodeNumber} ${it.title}"
    } ?: nextRecommendedMovie?.title.orEmpty()
    var showNextConfirm by remember(movie.id) { mutableStateOf(false) }
    val playNextNow: () -> Unit = {
        showNextConfirm = false
        val ep = nextEpisode
        if (ep != null) {
            activeEpisodeId = ep.id
            playerViewModel.initializePlayer(context, movie, 0L, ep.id, skipResumePrompt = true)
            playerViewModel.showControls()
        } else if (nextRecommendedMovie != null) {
            onPlayNextRecommended?.invoke(nextRecommendedMovie)
        }
    }
    val requestNext: () -> Unit = {
        val dur = uiState.durationMs
        val fraction = if (dur > 0L) {
            uiState.currentPositionMs.toFloat() / dur.toFloat()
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
                playerViewModel.hideControls()
                activity?.enterPictureInPictureMode(pipParams(autoEnter = false))
            } catch (_: Exception) { }
        }
    }
    // Auto-enter PiP when leaving the app while playing (Android 12+);
    // cleared on dispose so other screens never auto-enter.
    LaunchedEffect(uiState.isPlaying) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                activity?.setPictureInPictureParams(
                    pipParams(autoEnter = uiState.isPlaying)
                )
            } catch (_: Exception) { }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    activity?.setPictureInPictureParams(pipParams(autoEnter = false))
                } catch (_: Exception) { }
            }
        }
    }

    val episodeVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null && activeEpisodeId != null) {
            playerViewModel.playLocalEpisodeUri(context, movie, activeEpisodeId!!, uri)
        }
    }

    // Helper to safely restore system UI and portrait orientation
    val restoreSystemUiAndOrientation: () -> Unit = {
        activity?.let { act ->
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            val window = act.window
            val insetsController = WindowCompat.getInsetsController(window, window.decorView)
            insetsController.show(WindowInsetsCompat.Type.systemBars())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                try {
                    window.colorMode = ActivityInfo.COLOR_MODE_DEFAULT
                } catch (e: Exception) { }
            }
        }
    }

    // Sync Activity orientation with PlayerViewModel's orientationMode
    LaunchedEffect(uiState.orientationMode) {
        activity?.let { act ->
            when (uiState.orientationMode) {
                com.example.presentation.viewmodel.OrientationMode.SENSOR -> {
                    act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR
                }
                com.example.presentation.viewmodel.OrientationMode.USER_LANDSCAPE -> {
                    act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                }
                com.example.presentation.viewmodel.OrientationMode.USER_PORTRAIT -> {
                    act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
            }
        }
    }

    // Deterministic Landscape + Immersive Fullscreen lifecycle
    DisposableEffect(movie.id, episodeId) {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        playerViewModel.initializePlayer(context, movie, initialPositionMs, episodeId)
        playerViewModel.setOrientationMode(com.example.presentation.viewmodel.OrientationMode.USER_LANDSCAPE)

        activity?.let { act ->
            // 1. Keep screen ON continuously while video player is active
            act.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

            // 2. Hide all system bars for true edge-to-edge immersive playback
            val window = act.window
            val insetsController = WindowCompat.getInsetsController(window, window.decorView)
            insetsController.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insetsController.hide(WindowInsetsCompat.Type.systemBars())

            // 3. Extend video into display cutout / notch area
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }

            // 4. Enable HDR wide color gamut mode if device screen supports HDR
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                try {
                    val isHdrDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        act.display?.isHdr == true
                    } else false
                    if (isHdrDisplay) {
                        window.colorMode = ActivityInfo.COLOR_MODE_HDR
                    }
                } catch (e: Exception) { }
            }
        }

        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            playerViewModel.releasePlayer(movie.id)
            restoreSystemUiAndOrientation()
        }
    }

    // Lifecycle Observer: Stop/Pause playback when user exits or backgrounds the app
    val lifecycleOwner = LocalLifecycleOwner.current
    var wasPlayingBeforeStop by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                        activity?.isInPictureInPictureMode == true
                    if (!inPip) {
                        wasPlayingBeforeStop = playerViewModel.exoPlayer?.isPlaying == true || playerViewModel.exoPlayer?.playWhenReady == true
                        playerViewModel.pause()
                        activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
                Lifecycle.Event.ON_START,
                Lifecycle.Event.ON_RESUME -> {
                    activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    if (wasPlayingBeforeStop) {
                        playerViewModel.play()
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

    // Clean Back Handler:
    // If controls overlay is visible, dismiss controls first.
    // If controls are hidden, exit player and return to portrait screen.
    BackHandler {
        when {
            isLocked -> revealUnlockIcon()
            uiState.showSubtitleCustomizer -> playerViewModel.closeSubtitleCustomizer()
            uiState.controlsVisible -> playerViewModel.hideControls()
            else -> {
                activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                restoreSystemUiAndOrientation()
                onBackClick()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("video_player_screen")
    ) {
        // 1. Fullscreen Video Surface
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = uiState.resizeMode.exoMode
                    keepScreenOn = true
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    SubtitleUtils.stylePlayerSubtitleView(this, uiState.subtitleStyle)
                    player = playerViewModel.exoPlayer
                }
            },
            update = { playerView ->
                playerView.player = playerViewModel.exoPlayer
                playerView.resizeMode = uiState.resizeMode.exoMode
                playerView.keepScreenOn = true
                SubtitleUtils.stylePlayerSubtitleView(playerView, uiState.subtitleStyle)
            },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Custom Media3 Gesture Overlay (Double-tap +/-10s seek, brightness & volume gestures with animated HUDs)
        Media3GestureOverlay(
            player = playerViewModel.exoPlayer,
            locked = isLocked,
            onSingleTap = {
                if (isLocked) revealUnlockIcon() else playerViewModel.toggleControls()
            },
            onSeekRelative = { seconds, isForward ->
                playerViewModel.seekRelative(if (isForward) seconds else -seconds, isForward)
            },
            modifier = Modifier.fillMaxSize()
        )

        // 5. Cinematic Loading State Overlay (Displays ONLY while initially resolving stream URL)
        CinematicLoadingOverlay(
            visible = uiState.isResolvingStreamUrl && uiState.errorMessage == null,
            movie = movie,
            loadingStage = uiState.loadingStage,
            isResolvingStreamUrl = uiState.isResolvingStreamUrl,
            onBackClick = {
                restoreSystemUiAndOrientation()
                onBackClick()
            }
        )

        // 5b. Sleek unobtrusive center buffering spinner when stream is already resolved
        if (uiState.isLoading && !uiState.isResolvingStreamUrl && uiState.errorMessage == null) {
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
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }
            }
        }

        // 6. Error notice banner with full diagnostics breakdown
        uiState.errorMessage?.let { errorText ->
            Surface(
                color = Color(0xEE1A1A1A),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, CinematicRed.copy(alpha = 0.5f)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .widthIn(max = 480.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(20.dp)
                ) {
                    val isConnectionIssue = errorText.contains("internet", ignoreCase = true) ||
                            errorText.contains("connect", ignoreCase = true) ||
                            uiState.streamDiagnostic?.failureSummary?.contains("internet", ignoreCase = true) == true

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = if (isConnectionIssue) AmberGold else CinematicRed,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (isConnectionIssue) "Connection Problem" else "Playback Notice",
                            color = Color(0xFFFFFFFF),
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Surface(
                        color = Color.Black.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(14.dp)
                        ) {
                            val primaryMsg = uiState.streamDiagnostic?.failureSummary ?: errorText
                            val guideMsg = uiState.streamDiagnostic?.actionGuide ?: "Please check your internet or tap Retry."
                            Text(
                                text = primaryMsg,
                                color = Color(0xFFFFFFFF),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = guideMsg,
                                color = TextSecondary,
                                fontSize = 12.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (activeEpisodeId != null) {
                            Button(
                                onClick = {
                                    episodeVideoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("btn_player_pick_episode_video")
                            ) {
                                Icon(Icons.Default.VideoFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Select Video File",
                                    color = Color(0xFFFFFFFF),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Button(
                            onClick = {
                                playerViewModel.retryPlayback(context, movie, activeEpisodeId)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CinematicRed),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("btn_player_retry_stream")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Retry",
                                color = Color(0xFFFFFFFF),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                restoreSystemUiAndOrientation()
                                onBackClick()
                            },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("btn_player_back_to_details")
                        ) {
                            Text(
                                text = "Back to Details",
                                color = Color(0xFFFFFFFF),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // 6b. Non-blocking "Resumed from MM:SS" indicator pill
        AnimatedVisibility(
            visible = uiState.resumedFromLabel != null && !uiState.showResumePrompt && uiState.errorMessage == null && !isLocked && !isInPip,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(250)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 66.dp)
        ) {
            Surface(
                color = Color(0xDD14141C),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, Color(0xFFFFFFFF).copy(alpha = 0.16f)),
                modifier = Modifier.testTag("player_resumed_banner")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = AmberGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = uiState.resumedFromLabel.orEmpty(),
                        color = Color(0xFFFFFFFF),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Start Over",
                        color = CinematicRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable { playerViewModel.restartPlaybackFromBeginning() }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                            .testTag("player_banner_start_over")
                    )
                }
            }
        }

        // 6b-2. Sleek non-blocking auto-advance confirmation pill ("Playing S1E2 • Episode Title • Offline")
        AnimatedVisibility(
            visible = uiState.autoAdvancedBanner != null && !uiState.showResumePrompt && uiState.errorMessage == null && uiState.offlineNextMissingEpisode == null && !isLocked && !isInPip,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(300)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 66.dp)
        ) {
            Surface(
                color = Color(0xE60A0A0A),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, Color(0xFF2E2E2E).copy(alpha = 0.55f)),
                modifier = Modifier.testTag("player_auto_advance_banner")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color(0xFF2E2E2E),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = uiState.autoAdvancedBanner.orEmpty(),
                        color = Color(0xFFFFFFFF),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 6b-3. Non-blocking end-of-episode notice when next episode is NOT downloaded offline
        val missingOfflineEp = uiState.offlineNextMissingEpisode
        if (missingOfflineEp != null && !uiState.showResumePrompt && uiState.errorMessage == null && !isLocked && !isInPip) {
            val hasInternet = remember(missingOfflineEp.id) {
                isVideoPlayerNetworkAvailable(context)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x99000000)),
                contentAlignment = Alignment.Center
            ) {
                IconButton(
                    onClick = {
                        restoreSystemUiAndOrientation()
                        onBackClick()
                    },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(horizontal = 24.dp, vertical = 18.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0x88000000))
                        .testTag("player_offline_next_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color(0xFFFFFFFF)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceDark,
                    border = BorderStroke(1.dp, Color(0xFFFFFFFF).copy(alpha = 0.16f)),
                    modifier = Modifier
                        .widthIn(max = 420.dp)
                        .padding(horizontal = 24.dp)
                        .testTag("player_offline_next_notice_card")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(20.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = Icons.Default.VideoLibrary,
                                    contentDescription = null,
                                    tint = AmberGold,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Next Episode Offline Only",
                                    color = TextPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            IconButton(
                                onClick = { playerViewModel.dismissOfflineNextNotice() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("player_offline_next_dismiss")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Dismiss",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = EpisodePlaybackUtils.formatOfflineMissingMessage(missingOfflineEp),
                            color = Color(0xFFFFFFFF),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Auto-play continues automatically only for episodes saved offline.",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = { playerViewModel.restartPlaybackFromBeginning() },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("player_offline_next_replay")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = TextPrimary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Replay", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    playerViewModel.dismissOfflineNextNotice()
                                    showEpisodeModal = true
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("player_offline_next_episodes")
                            ) {
                                Text("Episodes", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                            if (hasInternet) {
                                Button(
                                    onClick = { playerViewModel.playNextEpisodeOnline(context) },
                                    colors = ButtonDefaults.buttonColors(containerColor = CinematicRed, contentColor = Color(0xFFFFFFFF)),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier
                                        .weight(1.1f)
                                        .height(48.dp)
                                        .testTag("player_offline_next_play_online")
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Play Online", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6c. Resume Playback Prompt Overlay (when reopening a movie/episode with saved progress)
        if (uiState.showResumePrompt && uiState.pendingResumePositionMs > 0L && uiState.errorMessage == null && !isLocked && !isInPip) {
            val savedLabel = remember(uiState.pendingResumePositionMs) {
                com.example.data.local.WatchHistoryManager.formatTimestamp(uiState.pendingResumePositionMs)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xAA000000)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceDark,
                    border = BorderStroke(1.dp, Color(0xFFFFFFFF).copy(alpha = 0.14f)),
                    modifier = Modifier
                        .widthIn(max = 380.dp)
                        .padding(horizontal = 24.dp)
                        .testTag("player_resume_prompt_card")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(22.dp)
                    ) {
                        Text(
                            text = "Resume Watching?",
                            color = TextPrimary,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "You left off at $savedLabel" + if (uiState.isOfflinePlayback) " • Offline" else "",
                            color = TextSecondary,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = { playerViewModel.restartPlaybackFromBeginning() },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("player_start_over_button")
                            ) {
                                Text("Start Over", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            }
                            Button(
                                onClick = { playerViewModel.confirmResumePlayback() },
                                colors = ButtonDefaults.buttonColors(containerColor = CinematicRed, contentColor = Color(0xFFFFFFFF)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .height(48.dp)
                                    .testTag("player_resume_confirm_button")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Resume $savedLabel", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }

        // 7. Minimal Netflix-Style Controls Overlay
        AnimatedVisibility(
            visible = uiState.controlsVisible &&
                !isLocked &&
                !isInPip &&
                !uiState.showSubtitleCustomizer &&
                uiState.errorMessage == null &&
                !uiState.showResumePrompt &&
                uiState.offlineNextMissingEpisode == null,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(200)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xCC000000),
                                Color(0x33000000),
                                Color.Transparent,
                                Color(0x33000000),
                                Color(0xEE000000)
                            )
                        )
                    )
            ) {
                // Lock button: left side, shown briefly with the controls.
                IconButton(
                    onClick = {
                        isLocked = true
                        showSubtitleSheet = false
                        showSpeedDialog = false
                        showEpisodeModal = false
                        playerViewModel.hideControls()
                        revealUnlockIcon()
                    },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 20.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .testTag("player_lock_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Lock screen",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }

                // TOP BAR: ← Back button + Movie Title & Metadata + Subtitles
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 18.dp)
                        .align(Alignment.TopCenter)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        IconButton(
                            onClick = {
                                restoreSystemUiAndOrientation()
                                onBackClick()
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("player_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color(0xFFFFFFFF),
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column {
                            val displayTitle = if (currentEpisode != null) {
                                "${movie.title}: S${currentEpisode.seasonNumber}E${currentEpisode.episodeNumber} ${currentEpisode.title}"
                            } else {
                                movie.title
                            }
                            Text(
                                text = displayTitle,
                                color = Color(0xFFFFFFFF),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )

                            val genreTag = if (movie.genres.isNotEmpty()) " • ${movie.genres.first()}" else ""
                            val metaDuration = currentEpisode?.durationMinutes ?: movie.durationMinutes
                            val metaText = "${movie.releaseYear} • ${metaDuration}m$genreTag"
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = metaText,
                                    color = Color(0xFFFFFFFF).copy(alpha = 0.7f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Normal
                                )
                                if (uiState.isOfflinePlayback) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        color = Color(0x332E2E2E),
                                        shape = RoundedCornerShape(4.dp)
                                    ) {
                                        Text(
                                            text = "OFFLINE",
                                            color = Color(0xFF2E2E2E),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Top Right Actions: Episode selector (for series) + Subtitles & Audio
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (movie.episodes.isNotEmpty()) {
                            Surface(
                                color = Color(0xFFFFFFFF).copy(alpha = 0.2f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .clickable {
                                        showEpisodeModal = true
                                        playerViewModel.restartControlsHideTimer()
                                    }
                                    .testTag("player_episodes_selector_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VideoLibrary,
                                        contentDescription = "Episodes",
                                        tint = Color(0xFFFFFFFF),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Episodes (${movie.episodes.size})",
                                        color = Color(0xFFFFFFFF),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                        }

                        IconButton(
                            onClick = {
                                showSubtitleSheet = true
                                playerViewModel.restartControlsHideTimer()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_cc_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ClosedCaption,
                                contentDescription = "Audio and Subtitles",
                                tint = if (uiState.selectedSubtitle != "Off") CinematicRed else Color(0xFFFFFFFF),
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        if (uiState.availableSubtitles.size > 1) {
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(
                                onClick = {
                                    playerViewModel.openSubtitleCustomizer()
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("player_subtitle_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = "Subtitle Settings",
                                    tint = Color(0xFFFFFFFF),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }

                // CENTER: Netflix-Style Triad (Rewind 10s, Large Play/Pause, Forward 10s)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(44.dp),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    // Rewind 10s
                    IconButton(
                        onClick = {
                            playerViewModel.seekRelative(-10, isForward = false)
                            playerViewModel.restartControlsHideTimer()
                        },
                        modifier = Modifier.size(54.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Replay10,
                            contentDescription = "Rewind 10s",
                            tint = Color(0xFFFFFFFF),
                            modifier = Modifier.size(38.dp)
                        )
                    }

                    // Large Center Play / Pause
                    Surface(
                        color = Color(0xFFFFFFFF).copy(alpha = 0.2f),
                        shape = CircleShape,
                        modifier = Modifier
                            .size(72.dp)
                            .clickable { playerViewModel.togglePlayPause() }
                            .testTag("player_play_pause_button")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = if (uiState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (uiState.isPlaying) "Pause" else "Play",
                                tint = Color(0xFFFFFFFF),
                                modifier = Modifier.size(44.dp)
                            )
                        }
                    }

                    // Forward 10s
                    IconButton(
                        onClick = {
                            playerViewModel.seekRelative(10, isForward = true)
                            playerViewModel.restartControlsHideTimer()
                        },
                        modifier = Modifier.size(54.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Forward10,
                            contentDescription = "Forward 10s",
                            tint = Color(0xFFFFFFFF),
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }

                // BOTTOM CONTROLS: Scrubber Bar + Timestamps + Speed / Aspect Ratio
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp, vertical = 18.dp)
                ) {
                    val duration = uiState.durationMs.coerceAtLeast(1L)
                    val current = uiState.currentPositionMs.coerceIn(0L, duration)

                    // Scrubber Bar
                    Slider(
                        value = (current.toFloat() / duration).coerceIn(0f, 1f),
                        onValueChange = { fraction ->
                            playerViewModel.seekTo((fraction * duration).toLong())
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = CinematicRed,
                            activeTrackColor = CinematicRed,
                            inactiveTrackColor = Color(0xFFFFFFFF).copy(alpha = 0.25f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp)
                            .testTag("player_time_slider")
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    // Row beneath scrubber: Timestamps on left, Speed & Fit on right
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        // Current time & Total Duration
                        Text(
                            text = "${formatTime(current)} / ${formatTime(duration)}",
                            color = Color(0xFFFFFFFF).copy(alpha = 0.9f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )

                        // Clean controls on bottom-right: Next, PiP, Speed and Aspect Ratio
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (hasNext) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .clickable {
                                            requestNext()
                                            playerViewModel.restartControlsHideTimer()
                                        }
                                        .testTag("player_next_button")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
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
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                            }

                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .clickable { enterPip() }
                                        .testTag("player_pip_button")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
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
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                            }

                            // Speed button
                            Surface(
                                color = Color(0xFFFFFFFF).copy(alpha = 0.15f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .clickable {
                                        showSpeedDialog = true
                                        playerViewModel.restartControlsHideTimer()
                                    }
                                    .testTag("player_speed_action_button")
                            ) {
                                Text(
                                    text = "${uiState.playbackSpeed}x",
                                    color = Color(0xFFFFFFFF),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            // Aspect Ratio / Fit button
                            Surface(
                                color = Color(0xFFFFFFFF).copy(alpha = 0.15f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .clickable {
                                        playerViewModel.cycleResizeMode()
                                        playerViewModel.restartControlsHideTimer()
                                    }
                                    .testTag("player_fit_button")
                            ) {
                                Text(
                                    text = uiState.resizeMode.label,
                                    color = Color(0xFFFFFFFF),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            // Rotate Screen Toggle Button (toggles 180° in landscape, or sensor)
                            Surface(
                                color = Color(0xFFFFFFFF).copy(alpha = 0.15f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .clickable {
                                        activity?.let { act ->
                                            val currentOrient = act.requestedOrientation
                                            if (currentOrient == ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE) {
                                                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                                                playerViewModel.setOrientationMode(com.example.presentation.viewmodel.OrientationMode.USER_LANDSCAPE)
                                            } else {
                                                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
                                            }
                                        }
                                        playerViewModel.restartControlsHideTimer()
                                    }
                                    .testTag("player_rotate_toggle_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ScreenRotation,
                                        contentDescription = "Rotate Screen",
                                        tint = Color(0xFFFFFFFF),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Rotate",
                                        color = Color(0xFFFFFFFF),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Unlock button: the only control while locked, shown briefly on tap.
        AnimatedVisibility(
            visible = isLocked && showUnlockIcon && !isInPip,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(250)),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 20.dp)
        ) {
            IconButton(
                onClick = {
                    isLocked = false
                    showUnlockIcon = false
                    playerViewModel.showControls()
                },
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .testTag("player_unlock_button")
            ) {
                Icon(
                    imageVector = Icons.Default.LockOpen,
                    contentDescription = "Unlock screen",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // 8. Live Subtitle Style Customizer Side Drawer + Left Preview
        SubtitleCustomizerOverlay(
            visible = !isLocked && !isInPip && uiState.showSubtitleCustomizer &&
                uiState.availableSubtitles.size > 1 &&
                uiState.errorMessage == null &&
                !uiState.showResumePrompt,
            style = uiState.subtitleStyle,
            onColorSelected = { playerViewModel.updateSubtitleColor(it) },
            onFontSizeSelected = { playerViewModel.updateSubtitleFontSize(it) },
            onPositionSelected = { playerViewModel.updateSubtitlePosition(it) },
            onShadowChanged = { playerViewModel.toggleSubtitleShadow(it) },
            onBackgroundChanged = { playerViewModel.toggleSubtitleBackground(it) },
            onReset = { playerViewModel.resetSubtitleStyle() },
            onDismiss = { playerViewModel.closeSubtitleCustomizer() }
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
                    modifier = Modifier.testTag("player_next_confirm_button")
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

    // Subtitle selection dialog
    if (showSubtitleSheet) {
        AlertDialog(
            onDismissRequest = { showSubtitleSheet = false },
            title = {
                Text(
                    text = "Subtitles & Audio",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    uiState.availableSubtitles.forEach { sub ->
                        val isSelected = uiState.selectedSubtitle == sub
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    playerViewModel.selectSubtitle(sub, context)
                                    showSubtitleSheet = false
                                }
                                .padding(vertical = 10.dp)
                        ) {
                            Text(
                                text = sub,
                                color = if (isSelected) CinematicRed else TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                            if (isSelected) {
                                Icon(Icons.Default.ClosedCaption, contentDescription = null, tint = CinematicRed)
                            }
                        }
                    }
                    if (uiState.availableSubtitles.size <= 1) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "No English subtitle track uploaded for this video yet.",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showSubtitleSheet = false }) {
                    Text("Close", color = TextSecondary)
                }
            },
            containerColor = SurfaceElevated
        )
    }

    // Playback speed selector dialog
    if (showSpeedDialog) {
        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text("Playback Speed", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    speeds.forEach { speed ->
                        val isSelected = uiState.playbackSpeed == speed
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    playerViewModel.setPlaybackSpeed(speed)
                                    showSpeedDialog = false
                                }
                                .padding(vertical = 10.dp)
                        ) {
                            Text(
                                text = "${speed}x",
                                color = if (isSelected) CinematicRed else TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showSpeedDialog = false }) {
                    Text("Close", color = TextSecondary)
                }
            },
            containerColor = SurfaceElevated
        )
    }

    // Episode selector modal dialog
    if (showEpisodeModal && movie.episodes.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showEpisodeModal = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.VideoLibrary,
                        contentDescription = null,
                        tint = CinematicRed,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Select Episode",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
            },
            text = {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                ) {
                    items(sortedEpisodes) { ep ->
                        val isCurrent = (ep.id == activeEpisodeId)
                        Surface(
                            color = if (isCurrent) CinematicRed.copy(alpha = 0.25f) else SurfaceDark,
                            shape = RoundedCornerShape(8.dp),
                            border = if (isCurrent) BorderStroke(1.2.dp, CinematicRed) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    activeEpisodeId = ep.id
                                    showEpisodeModal = false
                                    playerViewModel.initializePlayer(context, movie, 0L, ep.id)
                                }
                                .testTag("modal_select_episode_${ep.episodeNumber}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Icon(
                                    imageVector = if (isCurrent) Icons.Default.PlayArrow else Icons.Default.VideoLibrary,
                                    contentDescription = null,
                                    tint = if (isCurrent) CinematicRed else TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (ep.title.startsWith("Episode", ignoreCase = true)) {
                                            ep.title
                                        } else {
                                            "Episode ${ep.episodeNumber}: ${ep.title}"
                                        },
                                        color = TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (ep.description.isNotBlank()) {
                                        Text(
                                            text = ep.description,
                                            color = TextSecondary,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    val isLocal = ep.videoStreamUrl.startsWith("content:") || ep.videoStreamUrl.startsWith("file:")
                                    val hasVideo = isLocal || ep.videoKey.isNotBlank() || ep.videoStreamUrl.isNotBlank()
                                    Text(
                                        text = if (isLocal) "• Local Video Ready" else if (hasVideo) "• Cloud Stream Ready" else "• Needs Video Source",
                                        color = if (hasVideo) ElectricBlue else AmberGold,
                                        fontSize = 10.sp
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${ep.durationMinutes}m",
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showEpisodeModal = false }) {
                    Text("Close", color = CinematicRed)
                }
            },
            containerColor = SurfaceElevated
        )
    }
}

private fun pipParams(autoEnter: Boolean): PictureInPictureParams {
    val builder = PictureInPictureParams.Builder()
        .setAspectRatio(Rational(16, 9))
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        builder.setAutoEnterEnabled(autoEnter)
    }
    return builder.build()
}

private fun formatTime(millis: Long): String {
    return com.example.data.local.WatchHistoryManager.formatTimestamp(millis)
}

private fun isVideoPlayerNetworkAvailable(context: Context): Boolean {
    return try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (_: Exception) {
        false
    }
}
