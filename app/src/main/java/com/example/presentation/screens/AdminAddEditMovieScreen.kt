package com.example.presentation.screens

import android.app.Activity
import android.net.Uri
import android.provider.OpenableColumns
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.example.util.R2UrlUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import com.example.domain.model.Episode
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.remote.TmdbMovieResult
import com.example.domain.model.Movie
import com.example.presentation.components.AdminSubtitleSection
import com.example.presentation.viewmodel.AdminViewModel
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinematicRed
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.util.SubtitleUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminAddEditMovieScreen(
    adminViewModel: AdminViewModel,
    existingMovie: Movie?,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current

    // TMDB Search State
    var tmdbQuery by remember { mutableStateOf("") }
    var selectedTmdbId by remember { mutableStateOf<Int?>(null) }
    val tmdbResults by adminViewModel.tmdbSearchResults.collectAsState()
    val isSearchingTmdb by adminViewModel.isSearchingTmdb.collectAsState()
    var autoFillNotification by remember { mutableStateOf<String?>(null) }

    // Form fields
    var title by remember { mutableStateOf(existingMovie?.title ?: "") }
    var description by remember { mutableStateOf(existingMovie?.description ?: "") }
    val predefinedGenres = listOf(
        "Action", "Romance", "Zombies", "Sci-Fi", "Adventure", "Thriller", "Drama",
        "Horror", "Comedy", "Crime", "Fantasy", "Animation", "Cyberpunk",
        "Martial Arts", "Mystery", "Anime", "Swahiliwood", "War", "Historical", "Documentary"
    )
    var customGenresList by remember { mutableStateOf<List<String>>(emptyList()) }
    val allGenres = (predefinedGenres + customGenresList + (existingMovie?.genres ?: emptyList())).distinct()
    var newCustomGenreText by remember { mutableStateOf("") }

    var selectedGenres by remember {
        mutableStateOf(existingMovie?.genres ?: listOf("Action", "Sci-Fi"))
    }

    val popularCountries = listOf(
        "USA", "India", "Korea", "China", "Tanzania", "Nigeria", "UK", "Japan", "Turkey", "South Africa", "France", "Spain"
    )
    var country by remember(existingMovie?.id) {
        mutableStateOf(existingMovie?.country?.ifBlank { "USA" } ?: "USA")
    }
    var isTrending by remember(existingMovie?.id) {
        mutableStateOf(existingMovie?.isTrending ?: false)
    }

    var coverUrl by remember {
        mutableStateOf(
            existingMovie?.coverUrl?.ifBlank {
                if (existingMovie.coverKey.isNotBlank()) R2UrlUtils.buildUrl(existingMovie.coverKey)
                else com.example.util.MovieCoverUtils.resolveCoverUrl(existingMovie.title, "", existingMovie.genres)
            } ?: ""
        )
    }
    var streamUrl by remember {
        mutableStateOf(
            existingMovie?.videoStreamUrl?.takeIf {
                !it.contains("bunny/trailer.mp4") && !it.contains("BigBuckBunny.mp4")
            } ?: ""
        )
    }
    var isFeaturedOnCarousel by remember {
        mutableStateOf(existingMovie?.isFeatured ?: true)
    }
    var isSwahiliTranslated by remember(existingMovie?.id) {
        mutableStateOf(existingMovie?.isSwahiliTranslated ?: true)
    }
    var subtitleUrl by remember(existingMovie?.id) {
        mutableStateOf(
            existingMovie?.subtitleUrl?.ifBlank { existingMovie.subtitleKey }
                ?: existingMovie?.subtitleKey
                ?: ""
        )
    }
    var fileSizeMb by remember { mutableStateOf(existingMovie?.fileSizeMb?.toString() ?: "480") }
    var releaseYear by remember { mutableStateOf(existingMovie?.releaseYear?.toString() ?: "2024") }
    var rating by remember { mutableStateOf(existingMovie?.rating?.toString() ?: "8.2") }

    // Episodes & TV Series State
    var episodesList by remember(existingMovie?.id) {
        mutableStateOf(existingMovie?.episodes?.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber })) ?: emptyList())
    }
    var isSeries by remember(existingMovie?.id) {
        mutableStateOf(existingMovie?.episodes?.isNotEmpty() == true)
    }
    var showEpisodeDialog by remember { mutableStateOf(false) }
    var episodeBeingEdited by remember { mutableStateOf<Episode?>(null) }
    var activeSeasonTab by remember { mutableStateOf(1) }
    var pendingEpisodeUris by remember { mutableStateOf<Map<String, Uri>>(emptyMap()) }
    var pendingEpisodeSubtitleUris by remember { mutableStateOf<Map<String, Uri>>(emptyMap()) }

    // Video Gallery Picker State
    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var selectedVideoFileName by remember { mutableStateOf<String?>(null) }
    var faststartStatus by remember { mutableStateOf<com.example.util.Mp4FaststartUtils.FaststartStatus?>(null) }
    var faststartDetails by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun syncMainVideoToS1E1(customUri: Uri? = null, customSizeMb: Long? = null) {
        val currentUri = customUri ?: selectedVideoUri
        val effectiveStream = currentUri?.toString() ?: streamUrl
        if (effectiveStream.isNotBlank()) {
            val existingS1E1 = episodesList.firstOrNull { it.seasonNumber == 1 && it.episodeNumber == 1 }
            val targetS1E1Id = existingS1E1?.id ?: "ep_s1_e1_${java.util.UUID.randomUUID().toString().take(8)}"
            val size = customSizeMb ?: (fileSizeMb.toLongOrNull() ?: 450L)
            val updatedS1E1 = (existingS1E1 ?: Episode(
                id = targetS1E1Id,
                movieId = existingMovie?.id ?: "m_series",
                episodeNumber = 1,
                seasonNumber = 1,
                title = "Episode 1",
                description = "Season 1, Episode 1",
                durationMinutes = 45,
                fileSizeMb = size
            )).copy(
                videoStreamUrl = effectiveStream,
                fileSizeMb = size
            )
            val currentList = episodesList.filterNot { it.seasonNumber == 1 && it.episodeNumber == 1 }.toMutableList()
            currentList.add(updatedS1E1)
            episodesList = currentList.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
            if (currentUri != null) {
                pendingEpisodeUris = pendingEpisodeUris + (targetS1E1Id to currentUri)
            }
        }
    }

    fun computeFinalEpisodes(): List<Episode> {
        val effectiveIsSeries = isSeries || episodesList.isNotEmpty()
        if (!effectiveIsSeries) return emptyList()
        val size = fileSizeMb.toLongOrNull() ?: 450L
        val effectiveStream = streamUrl.trim().takeIf { !it.contains("bunny/trailer.mp4") && !it.contains("BigBuckBunny.mp4") } ?: ""
        val hasMainVideo = selectedVideoUri != null || effectiveStream.isNotBlank()
        val hasS1E1 = episodesList.any { it.seasonNumber == 1 && it.episodeNumber == 1 }
        return if (!hasS1E1 && hasMainVideo) {
            val s1e1Id = "ep_s1_e1_${java.util.UUID.randomUUID().toString().take(8)}"
            val cleanSub = subtitleUrl.trim()
            val subKey = if (cleanSub.isNotBlank() && !SubtitleUtils.isLocalSubtitleUri(cleanSub)) {
                R2UrlUtils.extractKeyFromAnyUrl(cleanSub)
            } else ""
            val synth = Episode(
                id = s1e1Id,
                movieId = existingMovie?.id ?: "m_series",
                episodeNumber = 1,
                seasonNumber = 1,
                title = "Episode 1",
                description = "Season 1, Episode 1",
                videoStreamUrl = effectiveStream,
                durationMinutes = 45,
                fileSizeMb = size,
                subtitleKey = subKey,
                subtitleUrl = if (subKey.isNotBlank()) R2UrlUtils.buildUrl(subKey) else cleanSub,
                subtitleLanguage = "en"
            )
            if (selectedVideoUri != null) {
                pendingEpisodeUris = pendingEpisodeUris + (s1e1Id to selectedVideoUri!!)
            }
            if (cleanSub.isNotBlank() && SubtitleUtils.isLocalSubtitleUri(cleanSub)) {
                runCatching { SubtitleUtils.normalizeUri(cleanSub) }.getOrNull()?.let { subUri ->
                    pendingEpisodeSubtitleUris = pendingEpisodeSubtitleUris + (s1e1Id to subUri)
                }
            }
            (listOf(synth) + episodesList).sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
        } else {
            episodesList.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
        }
    }

    fun handleVideoUriSelected(uri: Uri?) {
        if (uri != null) {
            selectedVideoUri = uri
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: Exception) {
                // Some media picker URIs do not allow persistable flags; safely continue
            }
            var displayName = "Selected_Video.mp4"
            var calculatedSizeMb = 0L

            try {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (cursor.moveToFirst()) {
                        if (nameIndex != -1) displayName = cursor.getString(nameIndex) ?: displayName
                        if (sizeIndex != -1) {
                            val sizeBytes = cursor.getLong(sizeIndex)
                            calculatedSizeMb = (sizeBytes / (1024 * 1024)).coerceAtLeast(1L)
                        }
                    }
                }
            } catch (e: Exception) {
                // Ignore cursor errors
            }

            selectedVideoFileName = displayName
            if (calculatedSizeMb > 0) {
                fileSizeMb = calculatedSizeMb.toString()
            }
            streamUrl = uri.toString()

            // If in series mode, automatically map this uploaded video to Season 1 Episode 1
            if (isSeries) {
                syncMainVideoToS1E1(customUri = uri, customSizeMb = calculatedSizeMb)
            }

            // Automatically check MP4 Faststart (Web Optimization)
            faststartStatus = com.example.util.Mp4FaststartUtils.FaststartStatus.CHECKING
            scope.launch {
                val inspection = com.example.util.Mp4FaststartUtils.inspectUri(context, uri)
                faststartStatus = inspection.status
                faststartDetails = inspection.details
            }
        }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? -> handleVideoUriSelected(uri) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? -> handleVideoUriSelected(uri) }

    // Cover Photo Gallery Picker State
    var selectedCoverFileName by remember { mutableStateOf<String?>(null) }

    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val destFile = java.io.File(context.filesDir, "cover_${System.currentTimeMillis()}.jpg")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    destFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                coverUrl = Uri.fromFile(destFile).toString()

                var displayName = "Cover_Photo.jpg"
                try {
                    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (cursor.moveToFirst() && nameIndex != -1) {
                            displayName = cursor.getString(nameIndex) ?: displayName
                        }
                    }
                } catch (e: Exception) { }
                selectedCoverFileName = displayName
            } catch (e: Exception) {
                coverUrl = uri.toString()
                selectedCoverFileName = "Gallery_Cover.jpg"
            }
        }
    }

    val uploadProgressState by adminViewModel.uploadState.collectAsState()
    val supabaseStatus by adminViewModel.supabaseConnectionStatus.collectAsState()
    val isCheckingConn by adminViewModel.isCheckingConnection.collectAsState()
    val scrollState = rememberScrollState()

    val activity = context as? Activity
    androidx.compose.runtime.DisposableEffect(uploadProgressState.isUploading) {
        if (uploadProgressState.isUploading) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    var isVerifyingStream by remember { mutableStateOf(false) }
    var streamVerificationResult by remember { mutableStateOf<String?>(null) }
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()

    fun applyTmdbMovie(tmdb: TmdbMovieResult) {
        focusManager.clearFocus()
        selectedTmdbId = tmdb.id
        title = tmdb.title
        description = tmdb.overview
        coverUrl = tmdb.posterUrl
        releaseYear = tmdb.releaseYear.toString()
        rating = tmdb.rating.toString()
        if (tmdb.genres.isNotEmpty()) {
            selectedGenres = tmdb.genres
        }
        adminViewModel.clearTmdbSearch()
        tmdbQuery = ""
        autoFillNotification = "Auto-filled details for '${tmdb.title}'"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .statusBarsPadding()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .testTag("admin_add_movie_screen")
    ) {
        // Top Header Bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = {
                        adminViewModel.resetUploadState()
                        adminViewModel.clearTmdbSearch()
                        onBackClick()
                    },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(SurfaceDark)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = TextPrimary
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                Column {
                    Text(
                        text = if (existingMovie != null) "Edit Movie" else "Upload Movie",
                        color = TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Render & Cloudflare R2 Connected",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            // Render backend status pill
            Surface(
                color = when (supabaseStatus.first) {
                    true -> Color(0xFF161616)
                    false -> Color(0xFF161616)
                    else -> SurfaceDark
                },
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    when (supabaseStatus.first) {
                        true -> Color(0xFF2E2E2E).copy(alpha = 0.5f)
                        false -> AmberGold.copy(alpha = 0.5f)
                        else -> Color(0x33FFFFFF)
                    }
                ),
                modifier = Modifier.clickable { adminViewModel.checkSupabaseConnection() }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    if (isCheckingConn) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.5.dp,
                            color = Color(0xFFFFFFFF)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    when (supabaseStatus.first) {
                                        true -> Color(0xFF2E2E2E)
                                        false -> AmberGold
                                        else -> Color.Gray
                                    }
                                )
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when (supabaseStatus.first) {
                            true -> "Render Live"
                            false -> "Catalog Mode"
                            else -> "Testing..."
                        },
                        color = TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // TMDB Auto-fill Search Bar
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = AmberGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "TMDB Auto-Fill Search",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = tmdbQuery,
                    onValueChange = {
                        tmdbQuery = it
                        adminViewModel.searchTmdb(it)
                    },
                    placeholder = { Text("Search movie (e.g. Dune, Oppenheimer, Inception...)", color = TextTertiary, fontSize = 13.sp) },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = AmberGold)
                    },
                    trailingIcon = {
                        if (isSearchingTmdb) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = AmberGold,
                                strokeWidth = 2.dp
                            )
                        } else if (tmdbQuery.isNotBlank()) {
                            IconButton(onClick = {
                                tmdbQuery = ""
                                adminViewModel.clearTmdbSearch()
                            }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear", tint = TextSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AmberGold,
                        unfocusedBorderColor = Color(0x33FFFFFF),
                        focusedContainerColor = SurfaceElevated,
                        unfocusedContainerColor = SurfaceElevated,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tmdb_search_input")
                )

                // TMDB Live Results Dropdown
                if (tmdbResults.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Tap to Auto-Fill details:",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        tmdbResults.take(4).forEach { movie ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SurfaceElevated)
                                    .clickable { applyTmdbMovie(movie) }
                                    .padding(8.dp)
                            ) {
                                AsyncImage(
                                    model = movie.posterUrl,
                                    contentDescription = movie.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(width = 44.dp, height = 60.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = movie.title,
                                        color = TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Star,
                                            contentDescription = null,
                                            tint = AmberGold,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "${movie.rating} • ${movie.releaseYear} • ${movie.genres.joinToString()}",
                                            color = TextSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = "Auto Fill",
                                    tint = AmberGold,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Notification when auto-filled
                autoFillNotification?.let { msg ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(AmberGold.copy(alpha = 0.15f))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = AmberGold, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = msg, color = AmberGold, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Poster Preview Card
        val effectivePreviewCover = remember(title, coverUrl, selectedGenres) {
            com.example.util.MovieCoverUtils.resolveCoverUrl(title, coverUrl, selectedGenres)
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(14.dp)
            ) {
                AsyncImage(
                    model = effectivePreviewCover,
                    contentDescription = "Cover preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 75.dp, height = 110.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceElevated)
                )

                Spacer(modifier = Modifier.width(16.dp))

                Column {
                    Text(
                        text = title.ifBlank { "Movie Title Preview" },
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "$releaseYear • Rating: $rating • ${fileSizeMb}MB",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (isFeaturedOnCarousel) {
                        Surface(
                            color = CinematicRed.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = "HERO CAROUSEL ENABLED",
                                color = CinematicRed,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Content Format Selector: Single Movie vs TV Series / Season
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x33FFFFFF)),
            modifier = Modifier.fillMaxWidth().testTag("content_type_selector_card")
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Content Format",
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        color = if (isSeries) AmberGold.copy(alpha = 0.2f) else ElectricBlue.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = if (isSeries) "TV SERIES / SEASONS" else "SINGLE MOVIE",
                            color = if (isSeries) AmberGold else ElectricBlue,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isSeries) "Multi-episode seasons. Upload Episode 1 in the field below, and add Episode 2, 3... in the Series manager."
                           else "Standard standalone film with a single main video file.",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Single Movie Option Button
                    Surface(
                        color = if (!isSeries) CinematicRed else SurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                isSeries = false
                            }
                            .testTag("toggle_content_type_movie")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Movie,
                                contentDescription = null,
                                tint = if (!isSeries) Color(0xFFFFFFFF) else TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Single Movie",
                                color = if (!isSeries) Color(0xFFFFFFFF) else TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // TV Series / Seasons Option Button
                    Surface(
                        color = if (isSeries) CinematicRed else SurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                isSeries = true
                                syncMainVideoToS1E1()
                            }
                            .testTag("toggle_content_type_series")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VideoLibrary,
                                contentDescription = null,
                                tint = if (isSeries) Color(0xFFFFFFFF) else TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "TV Series",
                                color = if (isSeries) Color(0xFFFFFFFF) else TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Movie Title Field
        Text(text = if (isSeries) "Series Title" else "Movie Title", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            placeholder = { Text("e.g. Dune: Part Two", color = TextTertiary) },
            leadingIcon = { Icon(Icons.Default.Movie, contentDescription = null, tint = CinematicRed) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CinematicRed,
                unfocusedBorderColor = Color(0x33FFFFFF),
                focusedContainerColor = SurfaceDark,
                unfocusedContainerColor = SurfaceDark,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("input_movie_title")
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Genres Multi-Selection Chips
        Text(text = "Genres & Categories", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            allGenres.forEach { genre ->
                val isSelected = selectedGenres.contains(genre)
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        selectedGenres = if (isSelected) {
                            if (selectedGenres.size > 1) selectedGenres - genre else selectedGenres
                        } else {
                            selectedGenres + genre
                        }
                    },
                    label = {
                        Text(
                            text = genre,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CinematicRed,
                        selectedLabelColor = Color(0xFFFFFFFF),
                        containerColor = SurfaceDark,
                        labelColor = TextSecondary
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = newCustomGenreText,
                onValueChange = { newCustomGenreText = it },
                placeholder = { Text("Add custom category (e.g. Zombies, Anime...)", color = TextTertiary, fontSize = 12.sp) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CinematicRed,
                    unfocusedBorderColor = Color(0x33FFFFFF),
                    focusedContainerColor = SurfaceDark,
                    unfocusedContainerColor = SurfaceDark,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("input_custom_genre")
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = {
                    val trimmed = newCustomGenreText.trim()
                    if (trimmed.isNotBlank()) {
                        if (trimmed !in selectedGenres) {
                            selectedGenres = selectedGenres + trimmed
                        }
                        customGenresList = (customGenresList + trimmed).distinct()
                        newCustomGenreText = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = CinematicRed),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(50.dp).testTag("btn_add_custom_genre")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add", fontSize = 12.sp)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Country / Nation of Origin
        Text(text = "Country / Nation of Origin", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            popularCountries.forEach { c ->
                val isSelected = country.equals(c, ignoreCase = true)
                FilterChip(
                    selected = isSelected,
                    onClick = { country = c },
                    label = {
                        Text(
                            text = c,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF2E2E2E),
                        selectedLabelColor = Color(0xFFFFFFFF),
                        containerColor = SurfaceDark,
                        labelColor = TextSecondary
                    )
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = country,
            onValueChange = { country = it },
            placeholder = { Text("Or type country name (e.g. USA, India, Korea, Tanzania...)", color = TextTertiary, fontSize = 12.sp) },
            singleLine = true,
            label = { Text("Selected Country", color = TextSecondary, fontSize = 12.sp) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color(0xFF2E2E2E),
                unfocusedBorderColor = Color(0x33FFFFFF),
                focusedContainerColor = SurfaceDark,
                unfocusedContainerColor = SurfaceDark,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().testTag("input_movie_country")
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Description / Synopsis
        Text(text = "Description & Synopsis", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            placeholder = { Text("Enter movie overview and synopsis...", color = TextTertiary) },
            minLines = 3,
            maxLines = 5,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CinematicRed,
                unfocusedBorderColor = Color(0x33FFFFFF),
                focusedContainerColor = SurfaceDark,
                unfocusedContainerColor = SurfaceDark,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("input_movie_description")
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Video File Upload Card (Device Gallery Picker)
        Text(
            text = if (isSeries) "Season 1 • Episode 1 Video (Gallery or Files)" else "Video File (Upload from Gallery)",
            color = TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(6.dp))

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            border = androidx.compose.foundation.BorderStroke(
                width = 1.dp,
                color = if (selectedVideoUri != null) (if (isSeries) AmberGold else ElectricBlue) else Color(0x33FFFFFF)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                if (selectedVideoUri != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background((if (isSeries) AmberGold else ElectricBlue).copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VideoFile,
                                    contentDescription = null,
                                    tint = if (isSeries) AmberGold else ElectricBlue,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = selectedVideoFileName ?: "Video file selected",
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isSeries) "✓ Linked to S1E1 • Ready to upload • ${fileSizeMb} MB" else "Ready to upload • ${fileSizeMb} MB",
                                    color = if (isSeries) AmberGold else ElectricBlue,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSeries) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    videoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                    )
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("btn_change_gallery_video")
                            ) {
                                Text("Gallery", fontSize = 11.sp)
                            }

                            OutlinedButton(
                                onClick = {
                                    filePickerLauncher.launch(arrayOf("video/*", "*/*"))
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("btn_change_files_video")
                            ) {
                                Text("Files", fontSize = 11.sp)
                            }
                        }
                    }

                    // Automated Faststart / Web-Optimization Status Badge
                    if (faststartStatus != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        val isOptimized = faststartStatus == com.example.util.Mp4FaststartUtils.FaststartStatus.OPTIMIZED
                        val isChecking = faststartStatus == com.example.util.Mp4FaststartUtils.FaststartStatus.CHECKING
                        
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    when {
                                        isChecking -> Color(0x223B82F6)
                                        isOptimized -> Color(0x2210B981)
                                        else -> Color(0x228A8A8A)
                                    }
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = when {
                                    isChecking -> Icons.Default.CloudSync
                                    isOptimized -> Icons.Default.Bolt
                                    else -> Icons.Default.Info
                                },
                                contentDescription = null,
                                tint = when {
                                    isChecking -> Color(0xFF8A8A8A)
                                    isOptimized -> Color(0xFF8A8A8A)
                                    else -> Color(0xFFC9C9C9)
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    isChecking -> "Checking streaming container structure..."
                                    isOptimized -> "⚡ Faststart: Web-Optimized (Plays instantly on mobile)"
                                    else -> "Automatic Range-Streaming enabled (Safe for direct playback)"
                                },
                                color = when {
                                    isChecking -> Color(0xFFC9C9C9)
                                    isOptimized -> Color(0xFFC9C9C9)
                                    else -> Color(0xFFFFFFFF)
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = if (isSeries) "Select Episode 1 video from phone" else "Select video from phone",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isSeries) "Upload Episode 1 here. Then add Episode 2, 3... in the Episodes section below."
                                       else "Gallery or Downloads / Storage (MP4, MKV, WebM)",
                                color = TextTertiary,
                                fontSize = 12.sp
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    videoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("btn_pick_gallery_video")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VideoLibrary,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Gallery", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }

                            Button(
                                onClick = {
                                    filePickerLauncher.launch(arrayOf("video/*", "*/*"))
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricBlue,
                                    contentColor = Color(0xFFFFFFFF)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("btn_browse_files_video")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.UploadFile,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Files", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = Color(0x1AFFFFFF))
                Spacer(modifier = Modifier.height(10.dp))

                // Direct Stream URL / Custom fallback
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Video Stream Source / Cloudflare R2 Key",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (title.isNotBlank()) {
                        TextButton(
                            onClick = {
                                val sanitized = title.lowercase().trim().replace(Regex("[^a-z0-9]+"), "_").trim('_')
                                streamUrl = R2UrlUtils.buildUrl("videos/${sanitized}.mp4")
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text("Set R2 Link", color = ElectricBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = streamUrl,
                    onValueChange = { streamUrl = it },
                    placeholder = { Text("${R2UrlUtils.R2_PUBLIC_BASE_URL}/videos/... or R2 key", color = TextTertiary, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Videocam, contentDescription = null, tint = ElectricBlue) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricBlue,
                        unfocusedBorderColor = Color(0x22FFFFFF),
                        focusedContainerColor = ObsidianBlack,
                        unfocusedContainerColor = ObsidianBlack,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_video_stream_url")
                )

                if (streamUrl.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            color = Color(0x222E2E2E),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "✓ Cloudflare R2 Stream URL • Ready to sync",
                                color = Color(0xFFC9C9C9),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        Button(
                            onClick = {
                                isVerifyingStream = true
                                streamVerificationResult = null
                                coroutineScope.launch(Dispatchers.IO) {
                                    val testUrl = R2UrlUtils.canonicalizeStreamUrl(streamUrl, "")
                                    val client = okhttp3.OkHttpClient.Builder()
                                        .connectTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
                                        .readTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
                                        .build()
                                    try {
                                        val req = Request.Builder()
                                            .url(testUrl)
                                            .addHeader("Range", "bytes=0-1024")
                                            .addHeader("User-Agent", "MovieRoom-Player/1.0")
                                            .get()
                                            .build()
                                        client.newCall(req).execute().use { resp ->
                                            streamVerificationResult = if (resp.isSuccessful || resp.code == 206) {
                                                "Online: Cloudflare R2 file verified (HTTP ${resp.code})! Ready for instant playback."
                                            } else if (resp.code == 404) {
                                                "Incomplete/Missing: HTTP 404. Upload is either marked 'Ongoing' (unfinalized multipart) or path is incorrect."
                                            } else {
                                                "HTTP ${resp.code}: ${resp.message}"
                                            }
                                        }
                                    } catch (e: Exception) {
                                        streamVerificationResult = "Check error: ${e.message}"
                                    } finally {
                                        isVerifyingStream = false
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SurfaceElevated,
                                contentColor = TextPrimary
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            if (isVerifyingStream) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(12.dp),
                                    strokeWidth = 1.5.dp,
                                    color = ElectricBlue
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Checking...", fontSize = 10.sp)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Verify R2 File", fontSize = 10.sp)
                            }
                        }
                    }

                    if (streamVerificationResult != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = streamVerificationResult ?: "",
                            color = if (streamVerificationResult?.startsWith("Online") == true) Color(0xFFC9C9C9) else AmberGold,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Cover Poster Upload from Gallery (Real photo upload without URL input)
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (coverUrl.isNotBlank()) CinematicRed.copy(alpha = 0.5f) else Color(0x22FFFFFF)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cover_upload_card")
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = null,
                            tint = AmberGold,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Movie Cover Poster",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Surface(
                        color = CinematicRed.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "Device Gallery",
                            color = CinematicRed,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (coverUrl.isNotBlank()) {
                    // Preview of the selected / existing cover
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 80.dp, height = 110.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, Color(0xFFFFFFFF).copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                        ) {
                            AsyncImage(
                                model = coverUrl,
                                contentDescription = "Cover preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedCoverFileName ?: "Cover Image Attached",
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Selected from device photos for card & banner",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    coverPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SurfaceElevated,
                                    contentColor = Color(0xFFFFFFFF)
                                ),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("button_change_cover_gallery")
                            ) {
                                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(14.dp), tint = AmberGold)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Change from Gallery", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                } else {
                    // Empty dropzone prompt to pick from gallery
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceElevated)
                            .clickable {
                                coverPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(12.dp))
                            .testTag("button_pick_cover_gallery"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudUpload,
                                contentDescription = null,
                                tint = CinematicRed,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Select Cover Photo from Gallery",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Tap to open phone photos (JPG, PNG, WEBP)",
                                color = TextTertiary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Show on Carousel Toggle Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.ViewCarousel,
                        contentDescription = null,
                        tint = CinematicRed,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Featured Hero Carousel",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Show on main home screen rotating banner",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
                Switch(
                    checked = isFeaturedOnCarousel,
                    onCheckedChange = { isFeaturedOnCarousel = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFFFFFFFF),
                        checkedTrackColor = CinematicRed,
                        uncheckedTrackColor = SurfaceElevated
                    ),
                    modifier = Modifier.testTag("toggle_carousel_feature")
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Swahili Translation Feature Toggle
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Translate,
                        contentDescription = null,
                        tint = AmberGold,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Translated in Swahili",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isSwahiliTranslated) "Movie imetafsiriwa kwa Kiswahili (DJ Afro / Ma DJ)" else "Lugha ya asili (Haijatafsiriwa)",
                            color = if (isSwahiliTranslated) AmberGold else TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
                Switch(
                    checked = isSwahiliTranslated,
                    onCheckedChange = { isSwahiliTranslated = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFFFFFFFF),
                        checkedTrackColor = AmberGold,
                        uncheckedTrackColor = SurfaceElevated
                    ),
                    modifier = Modifier.testTag("toggle_swahili_translated")
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // English Subtitle Manager:
        // - For Single Movies: attach the movie's subtitle directly here.
        // - For TV Series once episodes exist or in Edit mode: manage subtitles strictly per-episode below
        //   so uploading Episode 2's subtitle can never overwrite Episode 1 or the series record.
        val hasListedS1E1 = episodesList.any { it.seasonNumber == 1 && it.episodeNumber == 1 }
        val isSeriesManagedPerEpisode = (isSeries || episodesList.isNotEmpty()) && (existingMovie != null || hasListedS1E1)
        if (isSeriesManagedPerEpisode) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = androidx.compose.foundation.BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("series_subtitle_per_episode_notice")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = ElectricBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Episode Subtitles Managed Below",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "In TV Series mode, upload each episode's subtitle (.SRT / .VTT) individually in Series Episodes & Seasons below (tap + SUB or EN SUB on Ep 1, Ep 2, etc.).",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }
            }
        } else {
            AdminSubtitleSection(
                subtitleUrl = subtitleUrl,
                defaultSearchTitle = title,
                tmdbId = selectedTmdbId,
                seasonNumber = if (isSeries) 1 else null,
                episodeNumber = if (isSeries) 1 else null,
                isOriginalLanguageHint = !isSwahiliTranslated,
                adminViewModel = adminViewModel,
                sectionTitle = if (isSeries) "Episode 1 (S1E1) English Subtitle (.SRT / .VTT)" else null,
                helperSubtitle = if (isSeries) "Applies ONLY to Season 1 Episode 1. Add Ep 2, 3... subtitles in Episodes below." else null,
                onSubtitleChanged = { newUrlOrUri, _ ->
                    subtitleUrl = newUrlOrUri
                }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Feature on Trending Shelf Switch
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = if (isTrending) AmberGold else TextSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Trending Movie Control",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isTrending) "Movie is marked as Trending on Home screen" else "Normal catalog release (Not on Trending)",
                            color = if (isTrending) AmberGold else TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
                Switch(
                    checked = isTrending,
                    onCheckedChange = { isTrending = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFFFFFFFF),
                        checkedTrackColor = AmberGold,
                        uncheckedTrackColor = SurfaceElevated
                    ),
                    modifier = Modifier.testTag("toggle_movie_trending")
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Year, Rating & File Size Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Release Year
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Release Year", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = releaseYear,
                    onValueChange = { releaseYear = it },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CinematicRed,
                        unfocusedBorderColor = Color(0x33FFFFFF),
                        focusedContainerColor = SurfaceDark,
                        unfocusedContainerColor = SurfaceDark,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Rating
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "TMDB Rating", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = rating,
                    onValueChange = { rating = it },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AmberGold,
                        unfocusedBorderColor = Color(0x33FFFFFF),
                        focusedContainerColor = SurfaceDark,
                        unfocusedContainerColor = SurfaceDark,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // File Size MB
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Size (MB)", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = fileSizeMb,
                    onValueChange = { fileSizeMb = it },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricBlue,
                        unfocusedBorderColor = Color(0x33FFFFFF),
                        focusedContainerColor = SurfaceDark,
                        unfocusedContainerColor = SurfaceDark,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Series Episodes & Seasons Manager Section
        val seasons = remember(episodesList) {
            val list = episodesList.map { it.seasonNumber }.distinct().sorted()
            if (list.isEmpty()) listOf(1) else list
        }
        val currentSeasonEpisodes = remember(episodesList, activeSeasonTab) {
            episodesList.filter { it.seasonNumber == activeSeasonTab }.sortedBy { it.episodeNumber }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (episodesList.isNotEmpty()) Color(0xFF8A8A8A).copy(alpha = 0.4f) else Color(0x22FFFFFF)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_episodes_manager_card")
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.VideoLibrary,
                            contentDescription = null,
                            tint = if (episodesList.isNotEmpty()) Color(0xFFC9C9C9) else TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Series Episodes & Seasons",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (episodesList.isNotEmpty()) "${episodesList.size} episodes across ${seasons.size} season(s)" else "Single movie or add multi-episode series",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }

                    val nextEpNum = (episodesList.filter { it.seasonNumber == activeSeasonTab }.maxOfOrNull { it.episodeNumber } ?: 0) + 1
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = {
                                episodeBeingEdited = null
                                showEpisodeDialog = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CinematicRed),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("btn_quick_add_next_episode")
                        ) {
                            Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("+ Quick Add Ep $nextEpNum", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                episodeBeingEdited = null
                                showEpisodeDialog = true
                            },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("btn_add_episode_dialog")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(2.dp))
                            Text("Custom", fontSize = 11.sp)
                        }
                    }
                }

                // If in Series mode, but Season 1 Episode 1 has not yet been linked to the episode list
                val hasS1E1 = episodesList.any { it.seasonNumber == 1 && it.episodeNumber == 1 }
                val hasMainVideo = selectedVideoUri != null || streamUrl.isNotBlank()
                if (isSeries && !hasS1E1 && hasMainVideo) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = AmberGold.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(8.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, AmberGold.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { syncMainVideoToS1E1() }
                            .testTag("banner_sync_s1e1")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Info, contentDescription = null, tint = AmberGold, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Main video loaded at top is ready for Episode 1.",
                                    color = AmberGold,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Surface(
                                color = CinematicRed,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "Map to S1E1",
                                    color = Color(0xFFFFFFFF),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Season Tabs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(seasons) { s ->
                            val isSelected = s == activeSeasonTab
                            Surface(
                                color = if (isSelected) CinematicRed else SurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable { activeSeasonTab = s }
                            ) {
                                Text(
                                    text = "Season $s",
                                    color = if (isSelected) Color(0xFFFFFFFF) else TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        color = SurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.clickable {
                            val nextSeason = (seasons.maxOrNull() ?: 1) + 1
                            activeSeasonTab = nextSeason
                            episodeBeingEdited = null
                            showEpisodeDialog = true
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = ElectricBlue, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("+ Season", color = ElectricBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // List of episodes in the active season
                if (currentSeasonEpisodes.isEmpty()) {
                    Surface(
                        color = SurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = "No episodes in Season $activeSeasonTab yet.",
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            TextButton(
                                onClick = {
                                    episodeBeingEdited = null
                                    showEpisodeDialog = true
                                }
                            ) {
                                Text("+ Add Season $activeSeasonTab Episode 1", color = CinematicRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        currentSeasonEpisodes.forEach { ep ->
                            Surface(
                                color = SurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(10.dp)
                                ) {
                                    val isS1E1 = ep.seasonNumber == 1 && ep.episodeNumber == 1
                                    Surface(
                                        color = if (isS1E1) Color(0x332E2E2E) else SurfaceDark,
                                        shape = RoundedCornerShape(4.dp),
                                        border = if (isS1E1) androidx.compose.foundation.BorderStroke(1.dp, CinematicRed.copy(alpha = 0.5f)) else null
                                    ) {
                                        Text(
                                            text = if (isS1E1) "S1E1 • PILOT (STARTS FIRST)" else "S${ep.seasonNumber}E${ep.episodeNumber}",
                                            color = if (isS1E1) CinematicRed else AmberGold,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(10.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = ep.title,
                                                color = TextPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            val hasEpSub = ep.subtitleKey.isNotBlank() ||
                                                ep.subtitleUrl.isNotBlank() ||
                                                pendingEpisodeSubtitleUris.containsKey(ep.id)
                                            Surface(
                                                color = if (hasEpSub) Color(0xFF161616) else Color(0x338A8A8A),
                                                shape = RoundedCornerShape(4.dp),
                                                modifier = Modifier
                                                    .clickable {
                                                        episodeBeingEdited = ep
                                                        showEpisodeDialog = true
                                                    }
                                                    .testTag("episode_subtitle_button_${ep.id}")
                                            ) {
                                                Text(
                                                    text = if (hasEpSub) "EN SUB" else "+ SUB",
                                                    color = if (hasEpSub) Color(0xFFC9C9C9) else AmberGold,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${ep.durationMinutes} min • ${ep.fileSizeMb} MB" +
                                                    if (ep.videoStreamUrl.isNotBlank() || ep.videoKey.isNotBlank()) " • Video Ready" else " • No Video File",
                                            color = TextSecondary,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            episodeBeingEdited = ep
                                            showEpisodeDialog = true
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit", tint = TextSecondary, modifier = Modifier.size(16.dp))
                                    }

                                    IconButton(
                                        onClick = {
                                            episodesList = episodesList.filterNot { it.id == ep.id }
                                            pendingEpisodeUris = pendingEpisodeUris - ep.id
                                            pendingEpisodeSubtitleUris = pendingEpisodeSubtitleUris - ep.id
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = CinematicRed, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }

                        if (pendingEpisodeSubtitleUris.isNotEmpty() || pendingEpisodeUris.isNotEmpty()) {
                            Surface(
                                color = AmberGold.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, AmberGold.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Pending episode changes ready — tap '${if (existingMovie != null) "Update TV Series & Episodes" else "Publish TV Series & Episodes"}' below to upload and save.",
                                    color = AmberGold,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }

                        // Next Episode Quick Add Prompt Card
                        val nextEpNum = (episodesList.filter { it.seasonNumber == activeSeasonTab }.maxOfOrNull { it.episodeNumber } ?: 0) + 1
                        Surface(
                            color = SurfaceElevated.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Next: Season $activeSeasonTab Episode $nextEpNum",
                                        color = TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Upload episode $nextEpNum from Gallery or Files",
                                        color = TextSecondary,
                                        fontSize = 10.sp
                                    )
                                }
                                Button(
                                    onClick = {
                                        episodeBeingEdited = null
                                        showEpisodeDialog = true
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("btn_bottom_quick_add_episode")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("+ Add Ep $nextEpNum", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Upload Progress or Success UI
        if (uploadProgressState.isUploading) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Uploading to Cloudflare R2...",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "${(uploadProgressState.overallProgress * 100).toInt()}%",
                            color = CinematicRed,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    LinearProgressIndicator(
                        progress = { uploadProgressState.overallProgress },
                        color = CinematicRed,
                        trackColor = SurfaceElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = uploadProgressState.statusMessage,
                        color = TextSecondary,
                        fontSize = 12.sp
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Surface(
                        color = Color(0x228A8A8A),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "⚠ Screen kept awake. Please stay on this screen until upload reaches 100% and displays 'Published Successfully'. Exiting mid-way leaves an 'Ongoing' unfinished upload in Cloudflare R2 that cannot be streamed.",
                            color = AmberGold,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        if (uploadProgressState.isCompleted) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF161616)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2E2E2E).copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF2E2E2E), modifier = Modifier.size(26.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Movie Published Successfully!", color = Color(0xFFFFFFFF), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(uploadProgressState.statusMessage, color = Color(0xFFFFFFFF).copy(alpha = 0.85f), fontSize = 12.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            adminViewModel.resetUploadState()
                            onBackClick()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF2E2E2E),
                            contentColor = Color(0xFFFFFFFF)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CloudDone, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Done - View in Catalog", fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        if (uploadProgressState.error != null && !uploadProgressState.isCompleted) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF161616)),
                border = androidx.compose.foundation.BorderStroke(1.dp, CinematicRed.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = CinematicRed, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Upload Notice", color = Color(0xFFFFFFFF), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(uploadProgressState.error ?: "Upload encountered an issue", color = Color(0xFFFFFFFF).copy(alpha = 0.8f), fontSize = 12.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val size = fileSizeMb.toLongOrNull() ?: 450L
                                val year = releaseYear.toIntOrNull() ?: 2024
                                val rate = rating.toDoubleOrNull() ?: 8.0
                                val finalCover = coverUrl.trim()
                                val finalEpisodes = computeFinalEpisodes()
                                adminViewModel.publishMovieDirectly(
                                    context = context,
                                    title = title.ifBlank { if (isSeries || finalEpisodes.isNotEmpty()) "Untitled Series" else "Untitled Movie" },
                                    description = description.ifBlank { "A cinematic release." },
                                    genres = selectedGenres,
                                    coverUrl = finalCover,
                                    fileSizeMb = size,
                                    streamUrl = streamUrl,
                                    releaseYear = year,
                                    rating = rate,
                                    isFeatured = isFeaturedOnCarousel,
                                    episodes = finalEpisodes,
                                    episodeUris = pendingEpisodeUris,
                                    isSwahiliTranslated = isSwahiliTranslated,
                                    country = country.ifBlank { "USA" },
                                    isTrending = isTrending,
                                    subtitleUrl = subtitleUrl,
                                    subtitleLanguage = "en",
                                    episodeSubtitleUris = pendingEpisodeSubtitleUris
                                )
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Save Locally", fontSize = 12.sp)
                        }

                        Button(
                            onClick = {
                                val size = fileSizeMb.toLongOrNull() ?: 450L
                                val year = releaseYear.toIntOrNull() ?: 2024
                                val rate = rating.toDoubleOrNull() ?: 8.0
                                val finalCover = coverUrl.trim()
                                val finalEpisodes = computeFinalEpisodes()
                                adminViewModel.addMovieWithMultipartUpload(
                                    context = context,
                                    title = title.ifBlank { if (isSeries || finalEpisodes.isNotEmpty()) "Untitled Series" else "Untitled Movie" },
                                    description = description.ifBlank { "A cinematic release." },
                                    genres = selectedGenres,
                                    coverUrl = finalCover,
                                    fileSizeMb = size,
                                    streamUrl = streamUrl,
                                    releaseYear = year,
                                    rating = rate,
                                    isFeatured = isFeaturedOnCarousel,
                                    episodes = finalEpisodes,
                                    episodeUris = pendingEpisodeUris,
                                    isSwahiliTranslated = isSwahiliTranslated,
                                    country = country.ifBlank { "USA" },
                                    isTrending = isTrending,
                                    subtitleUrl = subtitleUrl,
                                    subtitleLanguage = "en",
                                    episodeSubtitleUris = pendingEpisodeSubtitleUris
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CinematicRed),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Retry Upload", fontSize = 12.sp)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        // Action Buttons
        Button(
            onClick = {
                val size = fileSizeMb.toLongOrNull() ?: 450L
                val year = releaseYear.toIntOrNull() ?: 2024
                val rate = rating.toDoubleOrNull() ?: 8.0
                val effectiveExistingCover = existingMovie?.coverUrl?.ifBlank {
                    if (existingMovie.coverKey.isNotBlank()) R2UrlUtils.buildUrl(existingMovie.coverKey)
                    else com.example.util.MovieCoverUtils.resolveCoverUrl(existingMovie.title, "", existingMovie.genres)
                } ?: ""
                val finalCover = if (coverUrl.isNotBlank()) coverUrl.trim() else effectiveExistingCover

                val finalEpisodesList = computeFinalEpisodes()

                if (existingMovie != null) {
                    val isNewLocalVideo = streamUrl.isNotBlank() && (streamUrl.startsWith("content://") || streamUrl.startsWith("file://"))
                    
                    if (isNewLocalVideo) {
                        // User chose a new video file from gallery for an existing movie - run multipart upload to R2
                        adminViewModel.addMovieWithMultipartUpload(
                            context = context,
                            title = title.ifBlank { existingMovie.title },
                            description = description.ifBlank { existingMovie.description },
                            genres = selectedGenres,
                            coverUrl = finalCover,
                            fileSizeMb = size,
                            streamUrl = streamUrl,
                            releaseYear = year,
                            rating = rate,
                            isFeatured = isFeaturedOnCarousel,
                            episodes = finalEpisodesList,
                            episodeUris = pendingEpisodeUris,
                            isSwahiliTranslated = isSwahiliTranslated,
                            country = country.ifBlank { "USA" },
                            isTrending = isTrending,
                            subtitleUrl = subtitleUrl,
                            subtitleLanguage = "en",
                            episodeSubtitleUris = pendingEpisodeSubtitleUris
                        )
                    } else {
                        // Updating metadata or direct stream URL
                        val (resolvedStream, resolvedKey) = when {
                            streamUrl.isNotBlank() && (streamUrl.startsWith("http://") || streamUrl.startsWith("https://")) -> {
                                val extractedKey = R2UrlUtils.extractCleanVideoKey(existingMovie.videoKey, streamUrl)
                                Pair(streamUrl, extractedKey)
                            }
                            streamUrl.isNotBlank() -> {
                                val key = if (streamUrl.startsWith("movies/") || streamUrl.startsWith("videos/")) streamUrl else "videos/$streamUrl"
                                Pair(R2UrlUtils.buildUrl(key), key)
                            }
                            existingMovie.videoStreamUrl.isNotBlank() -> {
                                Pair(existingMovie.videoStreamUrl, existingMovie.videoKey)
                            }
                            existingMovie.videoKey.isNotBlank() -> {
                                Pair(R2UrlUtils.buildUrl(existingMovie.videoKey), existingMovie.videoKey)
                            }
                            else -> Pair(streamUrl, "")
                        }
                        val s1e1ForMovieSub = finalEpisodesList.firstOrNull { it.seasonNumber == 1 && it.episodeNumber == 1 }
                        val cleanSubTrimmed = if (finalEpisodesList.isNotEmpty()) {
                            // Series subtitles live on each individual episode; keep movie-level fallback strictly synced to S1E1 (never Episode 2+)
                            s1e1ForMovieSub?.subtitleUrl?.ifBlank { s1e1ForMovieSub.subtitleKey }?.trim().orEmpty()
                        } else {
                            subtitleUrl.trim()
                        }
                        val resolvedSubKey = if (cleanSubTrimmed.isNotBlank() && !SubtitleUtils.isLocalSubtitleUri(cleanSubTrimmed)) {
                            R2UrlUtils.extractKeyFromAnyUrl(cleanSubTrimmed)
                        } else ""
                        val resolvedSubUrl = when {
                            cleanSubTrimmed.isBlank() -> ""
                            resolvedSubKey.isNotBlank() -> R2UrlUtils.buildUrl(resolvedSubKey)
                            else -> cleanSubTrimmed
                        }
                        val updated = existingMovie.copy(
                            title = title,
                            description = description,
                            genres = selectedGenres,
                            coverUrl = finalCover,
                            videoKey = resolvedKey,
                            videoStreamUrl = resolvedStream,
                            durationMinutes = 115,
                            fileSizeMb = size,
                            releaseYear = year,
                            rating = rate,
                            isFeatured = isFeaturedOnCarousel,
                            episodes = finalEpisodesList,
                            isSwahiliTranslated = isSwahiliTranslated,
                            country = country.ifBlank { "USA" },
                            isTrending = isTrending,
                            subtitleKey = resolvedSubKey,
                            subtitleUrl = resolvedSubUrl,
                            subtitleLanguage = "en"
                        )
                        adminViewModel.updateMovie(
                            movie = updated,
                            context = context,
                            episodeUris = pendingEpisodeUris,
                            episodeSubtitleUris = pendingEpisodeSubtitleUris
                        )
                    }
                } else {
                    adminViewModel.addMovieWithMultipartUpload(
                        context = context,
                        title = title.ifBlank { if (isSeries || finalEpisodesList.isNotEmpty()) "Untitled Series" else "Untitled Movie" },
                        description = description.ifBlank { "A cinematic release." },
                        genres = selectedGenres,
                        coverUrl = finalCover,
                        fileSizeMb = size,
                        streamUrl = streamUrl,
                        releaseYear = year,
                        rating = rate,
                        isFeatured = isFeaturedOnCarousel,
                        episodes = finalEpisodesList,
                        episodeUris = pendingEpisodeUris,
                        isSwahiliTranslated = isSwahiliTranslated,
                        country = country.ifBlank { "USA" },
                        isTrending = isTrending,
                        subtitleUrl = subtitleUrl,
                        subtitleLanguage = "en",
                        episodeSubtitleUris = pendingEpisodeSubtitleUris
                    )
                }
            },
            enabled = !uploadProgressState.isUploading,
            colors = ButtonDefaults.buttonColors(
                containerColor = CinematicRed,
                contentColor = Color(0xFFFFFFFF)
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("submit_upload_movie_button")
        ) {
            Icon(
                imageVector = Icons.Default.CloudUpload,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = if (isSeries || episodesList.isNotEmpty()) {
                    if (existingMovie != null) "Update TV Series & Episodes" else "Publish TV Series & Episodes"
                } else {
                    if (existingMovie != null) "Update Movie" else "Publish Movie"
                },
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        }

        if (existingMovie == null) {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    val size = fileSizeMb.toLongOrNull() ?: 450L
                    val year = releaseYear.toIntOrNull() ?: 2024
                    val rate = rating.toDoubleOrNull() ?: 8.0
                    val finalCover = coverUrl.trim()
                    val finalEpisodesList = computeFinalEpisodes()
                    adminViewModel.publishMovieDirectly(
                        context = context,
                        title = title.ifBlank { if (isSeries || finalEpisodesList.isNotEmpty()) "Untitled Series" else "Untitled Movie" },
                        description = description.ifBlank { "A cinematic release." },
                        genres = selectedGenres,
                        coverUrl = finalCover,
                        fileSizeMb = size,
                        streamUrl = streamUrl,
                        releaseYear = year,
                        rating = rate,
                        isFeatured = isFeaturedOnCarousel,
                        episodes = finalEpisodesList,
                        episodeUris = pendingEpisodeUris,
                        isSwahiliTranslated = isSwahiliTranslated,
                        country = country.ifBlank { "USA" },
                        isTrending = isTrending,
                        subtitleUrl = subtitleUrl,
                        subtitleLanguage = "en",
                        episodeSubtitleUris = pendingEpisodeSubtitleUris
                    )
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("btn_publish_directly_to_catalog")
            ) {
                Icon(
                    imageVector = Icons.Default.Save,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Publish Directly to Catalog (Instant)", fontSize = 14.sp)
            }
        }

        Spacer(modifier = Modifier.height(30.dp))
    }

    // Episode Add / Edit Dialog
    if (showEpisodeDialog || episodeBeingEdited != null) {
        val editingEp = episodeBeingEdited
        val nextEpNum = (episodesList.filter { it.seasonNumber == activeSeasonTab }.maxOfOrNull { it.episodeNumber } ?: 0) + 1
        AdminEpisodeEditDialog(
            initialEpisode = editingEp,
            movieId = existingMovie?.id ?: "m_draft",
            seriesTitle = title,
            tmdbId = selectedTmdbId,
            adminViewModel = adminViewModel,
            nextDefaultSeason = activeSeasonTab,
            nextDefaultEpisodeNumber = nextEpNum,
            onDismiss = {
                showEpisodeDialog = false
                episodeBeingEdited = null
            },
            onSave = { ep, videoUri, subUri ->
                showEpisodeDialog = false
                episodeBeingEdited = null

                val current = episodesList.toMutableList()
                val idx = current.indexOfFirst { it.id == ep.id }
                if (idx >= 0) {
                    current[idx] = ep
                } else {
                    current.add(ep)
                }
                val sorted = current.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
                episodesList = sorted
                isSeries = true

                val effectiveUri = videoUri ?: if (ep.videoStreamUrl.startsWith("content://") || ep.videoStreamUrl.startsWith("file://")) {
                    try { android.net.Uri.parse(ep.videoStreamUrl) } catch (_: Exception) { null }
                } else null

                if (effectiveUri != null) {
                    pendingEpisodeUris = pendingEpisodeUris + (ep.id to effectiveUri)
                }

                pendingEpisodeSubtitleUris = if (subUri != null) {
                    pendingEpisodeSubtitleUris + (ep.id to subUri)
                } else {
                    pendingEpisodeSubtitleUris - ep.id
                }
            }
        )
    }
}
