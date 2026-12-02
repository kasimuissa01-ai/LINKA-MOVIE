package com.example.presentation.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.SubtitleSearchResult
import com.example.data.remote.SubtitleSearchService
import com.example.data.remote.TmdbMovieResult
import com.example.data.remote.TmdbService
import com.example.data.repository.MovieRepository
import com.example.domain.model.Episode
import com.example.domain.model.Movie
import com.example.domain.model.UploadSession
import com.example.util.MovieCoverUtils
import com.example.util.R2UrlUtils
import com.example.util.SubtitleUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class UploadProgressState(
    val isUploading: Boolean = false,
    val session: UploadSession? = null,
    val overallProgress: Float = 0f,
    val currentPartIndex: Int = 0,
    val statusMessage: String = "",
    val isCompleted: Boolean = false,
    val error: String? = null
)

class AdminViewModel(
    private val repository: MovieRepository,
    private val tmdbService: TmdbService = TmdbService(),
    private val subtitleSearchService: SubtitleSearchService = SubtitleSearchService()
) : ViewModel() {

    val movies: StateFlow<List<Movie>> = repository.getAllMovies()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val userSession: StateFlow<com.example.domain.model.UserSession> = repository.userSession

    private val _uploadState = MutableStateFlow(UploadProgressState())
    val uploadState: StateFlow<UploadProgressState> = _uploadState.asStateFlow()

    // TMDB Search integration states
    private val _tmdbSearchResults = MutableStateFlow<List<TmdbMovieResult>>(emptyList())
    val tmdbSearchResults: StateFlow<List<TmdbMovieResult>> = _tmdbSearchResults.asStateFlow()

    private val _isSearchingTmdb = MutableStateFlow(false)
    val isSearchingTmdb: StateFlow<Boolean> = _isSearchingTmdb.asStateFlow()

    // Online Subtitle Search states (SubDL / OpenSubtitles)
    private val _subtitleSearchResults = MutableStateFlow<List<SubtitleSearchResult>>(emptyList())
    val subtitleSearchResults: StateFlow<List<SubtitleSearchResult>> = _subtitleSearchResults.asStateFlow()

    private val _isSearchingSubtitles = MutableStateFlow(false)
    val isSearchingSubtitles: StateFlow<Boolean> = _isSearchingSubtitles.asStateFlow()

    private val _isDownloadingSubtitle = MutableStateFlow(false)
    val isDownloadingSubtitle: StateFlow<Boolean> = _isDownloadingSubtitle.asStateFlow()

    private val _subtitleSearchMessage = MutableStateFlow<String?>(null)
    val subtitleSearchMessage: StateFlow<String?> = _subtitleSearchMessage.asStateFlow()

    val hasSubtitleApiKeys: Boolean
        get() = subtitleSearchService.hasConfiguredProvider()

    private var tmdbSearchJob: Job? = null
    private var subtitleSearchJob: Job? = null
    private var activeUploadJob: Job? = null

    // Render Backend Connection Status (null = untested, true = online, false = offline)
    private val _supabaseConnectionStatus = MutableStateFlow<Pair<Boolean?, String>>(null to "Untested")
    val supabaseConnectionStatus: StateFlow<Pair<Boolean?, String>> = _supabaseConnectionStatus.asStateFlow()

    private val _isCheckingConnection = MutableStateFlow(false)
    val isCheckingConnection: StateFlow<Boolean> = _isCheckingConnection.asStateFlow()

    private val _isRefreshingCatalog = MutableStateFlow(false)
    val isRefreshingCatalog: StateFlow<Boolean> = _isRefreshingCatalog.asStateFlow()

    init {
        checkBackendConnection()
        refreshMovies()
    }

    fun checkSupabaseConnection() {
        checkBackendConnection()
    }

    fun checkBackendConnection() {
        viewModelScope.launch {
            _isCheckingConnection.value = true
            try {
                val (connected, details) = repository.checkRenderConnection()
                _supabaseConnectionStatus.value = connected to details
            } catch (e: Exception) {
                _supabaseConnectionStatus.value = false to (e.message ?: "Failed to connect to Render")
            } finally {
                _isCheckingConnection.value = false
            }
        }
    }

    fun searchTmdb(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _tmdbSearchResults.value = emptyList()
            _isSearchingTmdb.value = false
            return
        }

        tmdbSearchJob?.cancel()
        tmdbSearchJob = viewModelScope.launch {
            _isSearchingTmdb.value = true
            delay(200) // Debounce typing
            try {
                val results = tmdbService.searchMovies(trimmed)
                _tmdbSearchResults.value = results
            } catch (e: Exception) {
                _tmdbSearchResults.value = emptyList()
            } finally {
                _isSearchingTmdb.value = false
            }
        }
    }

    fun clearTmdbSearch() {
        tmdbSearchJob?.cancel()
        _tmdbSearchResults.value = emptyList()
        _isSearchingTmdb.value = false
    }

    fun searchOnlineSubtitles(
        title: String,
        tmdbId: Int? = null,
        seasonNumber: Int? = null,
        episodeNumber: Int? = null
    ) {
        subtitleSearchJob?.cancel()
        subtitleSearchJob = viewModelScope.launch {
            _isSearchingSubtitles.value = true
            _subtitleSearchMessage.value = null
            try {
                val resp = subtitleSearchService.searchEnglishSubtitles(
                    title = title,
                    tmdbId = tmdbId,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber
                )
                _subtitleSearchResults.value = resp.results
                _subtitleSearchMessage.value = resp.statusMessage
            } catch (e: Exception) {
                _subtitleSearchResults.value = emptyList()
                _subtitleSearchMessage.value = e.message ?: "Subtitle search failed."
            } finally {
                _isSearchingSubtitles.value = false
            }
        }
    }

    fun downloadOnlineSubtitle(
        context: Context,
        candidate: SubtitleSearchResult,
        episodeNumberHint: Int? = null,
        onSuccess: (Uri, String) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isDownloadingSubtitle.value = true
            try {
                val preparedFile = subtitleSearchService.downloadSubtitleToFile(
                    context = context,
                    candidate = candidate,
                    episodeNumberHint = episodeNumberHint
                )
                val uri = Uri.fromFile(preparedFile)
                val text = preparedFile.readText(Charsets.UTF_8)
                val validation = SubtitleUtils.validateAndInspect(text, preparedFile.name)
                val label = "${candidate.provider.displayName} • ${validation.summaryText()}"
                onSuccess(uri, label)
            } catch (e: Exception) {
                onError(e.message ?: "Failed to download subtitle.")
            } finally {
                _isDownloadingSubtitle.value = false
            }
        }
    }

    fun clearSubtitleSearch() {
        subtitleSearchJob?.cancel()
        _subtitleSearchResults.value = emptyList()
        _subtitleSearchMessage.value = null
        _isSearchingSubtitles.value = false
    }

    private suspend fun resolveAndUploadSubtitleIfNeeded(
        context: Context,
        rawSubUrlOrKey: String,
        explicitUri: Uri? = null,
        filenameBase: String
    ): Pair<String, String> {
        val trimmed = rawSubUrlOrKey.trim()
        val uriToUpload: Uri? = explicitUri ?: if (trimmed.isNotBlank() && SubtitleUtils.isLocalSubtitleUri(trimmed)) {
            SubtitleUtils.normalizeUri(trimmed)
        } else null

        if (uriToUpload != null) {
            val uploadedKey = repository.uploadMovieSubtitleWithRender(
                context = context,
                subtitleUri = uriToUpload,
                customFilename = filenameBase
            )
            return uploadedKey to R2UrlUtils.buildUrl(uploadedKey)
        }

        if (trimmed.isBlank()) return "" to ""
        val key = R2UrlUtils.extractKeyFromAnyUrl(trimmed)
        val url = if (key.isNotBlank()) R2UrlUtils.buildUrl(key) else trimmed
        return key to url
    }

    fun addMovieWithMultipartUpload(
        context: android.content.Context,
        title: String,
        description: String,
        genres: List<String>,
        coverUrl: String,
        fileSizeMb: Long,
        streamUrl: String = "",
        releaseYear: Int = 2026,
        rating: Double = 4.8,
        isFeatured: Boolean = false,
        episodes: List<Episode> = emptyList(),
        episodeUris: Map<String, android.net.Uri> = emptyMap(),
        isSwahiliTranslated: Boolean = true,
        country: String = "USA",
        isTrending: Boolean = false,
        subtitleUrl: String = "",
        subtitleLanguage: String = "en",
        episodeSubtitleUris: Map<String, android.net.Uri> = emptyMap()
    ) {
        val movieId = "m_adm_${UUID.randomUUID().toString().take(6)}"
        val sanitizedTitle = title.lowercase().replace(Regex("[^a-z0-9]"), "_").replace(Regex("_+"), "_")
        val fallbackVideoKey = "videos/${System.currentTimeMillis()}-${sanitizedTitle}.mp4"
        val cleanStream = streamUrl.trim().takeIf {
            !it.contains("bunny/trailer.mp4") && !it.contains("BigBuckBunny.mp4")
        } ?: ""
        val cleanSubLang = subtitleLanguage.ifBlank { "en" }
        val rawSubTrimmed = subtitleUrl.trim()
        val initialSubKey = if (rawSubTrimmed.isNotBlank() && !SubtitleUtils.isLocalSubtitleUri(rawSubTrimmed)) {
            R2UrlUtils.extractKeyFromAnyUrl(rawSubTrimmed)
        } else ""
        val initialSubUrl = when {
            initialSubKey.isNotBlank() -> R2UrlUtils.buildUrl(initialSubKey)
            rawSubTrimmed.isNotBlank() -> rawSubTrimmed
            else -> ""
        }

        val newMovie = Movie(
            id = movieId,
            title = title,
            description = description,
            genres = genres,
            coverKey = R2UrlUtils.extractKeyFromAnyUrl(coverUrl),
            coverUrl = if (coverUrl.isNotBlank()) R2UrlUtils.buildUrl(coverUrl) else "",
            videoKey = fallbackVideoKey,
            videoStreamUrl = if (cleanStream.isNotBlank()) R2UrlUtils.buildUrl(cleanStream) else "",
            durationMinutes = 118,
            fileSizeMb = fileSizeMb,
            releaseYear = releaseYear,
            rating = rating,
            cast = listOf("Movie Cast"),
            isFeatured = isFeatured,
            uploadStatus = "completed",
            episodes = episodes.map { it.copy(movieId = movieId) }.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber })),
            isSwahiliTranslated = isSwahiliTranslated,
            phoneNumber = repository.userSession.value.phoneNumber,
            country = country.ifBlank { "USA" },
            isTrending = isTrending,
            subtitleKey = initialSubKey,
            subtitleUrl = initialSubUrl,
            subtitleLanguage = cleanSubLang
        )

        activeUploadJob?.cancel()
        activeUploadJob = viewModelScope.launch {
            // Upload cover image to Cloudflare R2 if it is a local image URI
            var effectiveCoverKey = R2UrlUtils.extractKeyFromAnyUrl(coverUrl)
            var effectiveCoverUrl = coverUrl
            val isLocalCover = coverUrl.startsWith("content://") || coverUrl.startsWith("file://") || coverUrl.startsWith("file:/") || coverUrl.startsWith("/")
            if (isLocalCover) {
                try {
                    _uploadState.value = UploadProgressState(
                        isUploading = true,
                        overallProgress = 0.02f,
                        statusMessage = "Uploading cover poster to Cloudflare R2..."
                    )
                    val coverUri = if (coverUrl.startsWith("/")) {
                        android.net.Uri.fromFile(java.io.File(coverUrl))
                    } else {
                        android.net.Uri.parse(coverUrl)
                    }
                    val r2CoverKey = repository.uploadMovieCoverWithRender(
                        context = context,
                        imageUri = coverUri,
                        customFilename = "${sanitizedTitle}_poster.jpg"
                    )
                    effectiveCoverKey = r2CoverKey
                    effectiveCoverUrl = R2UrlUtils.buildUrl(r2CoverKey)
                    Log.i("AdminViewModel", "Cover successfully uploaded to R2. Key: $r2CoverKey, URL: $effectiveCoverUrl")
                } catch (e: Exception) {
                    Log.w("AdminViewModel", "Cover upload to R2 encountered issue: ${e.message}. Preserving original path.")
                }
            }

            val movieWithCover = newMovie.copy(
                coverKey = effectiveCoverKey,
                coverUrl = effectiveCoverUrl
            )

            // Upload movie-level English subtitle to R2 if a local file was attached
            var effectiveSubKey = movieWithCover.subtitleKey
            var effectiveSubUrl = movieWithCover.subtitleUrl
            if (rawSubTrimmed.isNotBlank() && SubtitleUtils.isLocalSubtitleUri(rawSubTrimmed)) {
                try {
                    _uploadState.value = UploadProgressState(
                        isUploading = true,
                        overallProgress = 0.04f,
                        statusMessage = "Uploading English subtitle to Cloudflare R2..."
                    )
                    val ext = SubtitleUtils.guessExtension(rawSubTrimmed)
                    val (subKey, subUrl) = resolveAndUploadSubtitleIfNeeded(
                        context = context,
                        rawSubUrlOrKey = rawSubTrimmed,
                        filenameBase = "${sanitizedTitle}_en.$ext"
                    )
                    effectiveSubKey = subKey
                    effectiveSubUrl = subUrl
                } catch (e: Exception) {
                    Log.w("AdminViewModel", "Movie subtitle R2 upload warning: ${e.message}")
                }
            }

            val movieWithSubtitle = movieWithCover.copy(
                subtitleKey = effectiveSubKey,
                subtitleUrl = effectiveSubUrl,
                subtitleLanguage = cleanSubLang
            )

            // Upload any local episode video files attached to episodes
            var processedEpisodes = movieWithSubtitle.episodes
            val pendingEpisodeUploads = processedEpisodes.mapIndexedNotNull { index, ep ->
                val uri = episodeUris[ep.id] ?: if (ep.videoStreamUrl.startsWith("content://") || ep.videoStreamUrl.startsWith("file://")) {
                    try { android.net.Uri.parse(ep.videoStreamUrl) } catch (_: Exception) { null }
                } else null
                if (uri != null) Triple(index, ep, uri) else null
            }

            if (pendingEpisodeUploads.isNotEmpty()) {
                val totalEpUploads = pendingEpisodeUploads.size
                val mutableEps = processedEpisodes.toMutableList()
                pendingEpisodeUploads.forEachIndexed { uploadIdx, (epIdx, ep, uri) ->
                    val humanIndex = uploadIdx + 1
                    try {
                        _uploadState.value = UploadProgressState(
                            isUploading = true,
                            overallProgress = 0.1f + (humanIndex.toFloat() / (totalEpUploads + 1)) * 0.7f,
                            statusMessage = "Uploading Episode ${ep.episodeNumber} ($humanIndex/$totalEpUploads) to Cloudflare R2..."
                        )
                        val customFilename = "${sanitizedTitle}_s${ep.seasonNumber}e${ep.episodeNumber}.mp4"
                        val uploadResult = repository.uploadMovieVideoWithRender(
                            context = context,
                            videoUri = uri,
                            customFilename = customFilename
                        ) { progressPct, statusMsg ->
                            _uploadState.value = _uploadState.value.copy(
                                statusMessage = "S${ep.seasonNumber}E${ep.episodeNumber}: $statusMsg"
                            )
                        }
                        val cleanKey = R2UrlUtils.extractCleanVideoKey(uploadResult.key, uploadResult.url)
                        val publicUrl = R2UrlUtils.buildUrl(cleanKey)
                        mutableEps[epIdx] = ep.copy(
                            videoKey = cleanKey,
                            videoStreamUrl = publicUrl
                        )
                        Log.i("AdminViewModel", "Episode ${ep.episodeNumber} uploaded to R2: $cleanKey")
                    } catch (e: Exception) {
                        Log.e("AdminViewModel", "Failed uploading episode ${ep.episodeNumber}: ${e.message}")
                    }
                }
                processedEpisodes = mutableEps
            }

            // Upload any local episode subtitles to Cloudflare R2
            val finalSubProcessedEpisodes = processedEpisodes.map { ep ->
                val pendingSubUri = episodeSubtitleUris[ep.id]
                val rawEpSub = ep.subtitleUrl.ifBlank { ep.subtitleKey }
                if (pendingSubUri != null || SubtitleUtils.isLocalSubtitleUri(rawEpSub)) {
                    try {
                        val ext = SubtitleUtils.guessExtension(pendingSubUri?.toString() ?: rawEpSub)
                        val (epSubKey, epSubUrl) = resolveAndUploadSubtitleIfNeeded(
                            context = context,
                            rawSubUrlOrKey = rawEpSub,
                            explicitUri = pendingSubUri,
                            filenameBase = "${sanitizedTitle}_s${ep.seasonNumber}e${ep.episodeNumber}_en.$ext"
                        )
                        ep.copy(
                            subtitleKey = epSubKey,
                            subtitleUrl = epSubUrl,
                            subtitleLanguage = ep.subtitleLanguage.ifBlank { "en" }
                        )
                    } catch (e: Exception) {
                        Log.w("AdminViewModel", "Failed uploading subtitle for S${ep.seasonNumber}E${ep.episodeNumber}: ${e.message}")
                        ep
                    }
                } else {
                    ep
                }
            }

            val movieWithEpisodes = movieWithSubtitle.copy(episodes = finalSubProcessedEpisodes)
            val isLocalVideoUri = streamUrl.startsWith("content://") || streamUrl.startsWith("file://")

            if (isLocalVideoUri) {
                try {
                    _uploadState.value = UploadProgressState(
                        isUploading = true,
                        overallProgress = 0.05f,
                        statusMessage = "Initiating direct R2 upload via Render..."
                    )

                    val videoUri = android.net.Uri.parse(streamUrl)
                    val preferredFilename = "${sanitizedTitle}.mp4"

                    // Upload directly to Cloudflare R2 using presigned URLs from Render
                    val uploadResult = repository.uploadMovieVideoWithRender(
                        context = context,
                        videoUri = videoUri,
                        customFilename = preferredFilename
                    ) { progressPct, statusMsg ->
                        val fraction = (progressPct / 100f).coerceIn(0f, 1f)
                        _uploadState.value = _uploadState.value.copy(
                            overallProgress = fraction,
                            statusMessage = statusMsg
                        )
                    }

                    // Save the resulting pure video key in Supabase table (full URL generated at runtime)
                    val cleanKey = R2UrlUtils.extractCleanVideoKey(uploadResult.key, uploadResult.url)
                    val publicR2Url = R2UrlUtils.buildUrl(cleanKey)

                    val updatedEpisodes = movieWithEpisodes.episodes.map { ep ->
                        if (ep.seasonNumber == 1 && ep.episodeNumber == 1 && (ep.videoKey.isBlank() || ep.videoStreamUrl.startsWith("content://") || ep.videoStreamUrl.startsWith("file://"))) {
                            ep.copy(videoKey = cleanKey, videoStreamUrl = publicR2Url)
                        } else {
                            ep
                        }
                    }

                    val s1e1Sub = updatedEpisodes.firstOrNull { it.seasonNumber == 1 && it.episodeNumber == 1 }
                    val syncedMovieSubKey = if (updatedEpisodes.isNotEmpty()) {
                        s1e1Sub?.subtitleKey?.ifBlank { movieWithEpisodes.subtitleKey } ?: ""
                    } else movieWithEpisodes.subtitleKey
                    val syncedMovieSubUrl = if (updatedEpisodes.isNotEmpty()) {
                        s1e1Sub?.subtitleUrl?.ifBlank { movieWithEpisodes.subtitleUrl } ?: ""
                    } else movieWithEpisodes.subtitleUrl

                    val movieToSave = movieWithEpisodes.copy(
                        videoKey = cleanKey,
                        videoStreamUrl = publicR2Url,
                        subtitleKey = syncedMovieSubKey,
                        subtitleUrl = syncedMovieSubUrl,
                        uploadStatus = "completed",
                        episodes = updatedEpisodes
                    )
                    repository.insertMovie(movieToSave)
                    com.example.util.MovieNotificationHelper.sendNewMovieNotification(context, movieToSave)

                    _uploadState.value = _uploadState.value.copy(
                        isUploading = false,
                        isCompleted = true,
                        overallProgress = 1.0f,
                        statusMessage = "Movie '${movieToSave.title}' uploaded directly to Cloudflare R2 and saved to Supabase!"
                    )
                } catch (e: Exception) {
                    // Clearly display upload failure to user - do not mark as completed
                    _uploadState.value = _uploadState.value.copy(
                        isUploading = false,
                        isCompleted = false,
                        overallProgress = 0f,
                        error = e.message ?: "Upload failed",
                        statusMessage = "Upload failed: ${e.message}"
                    )
                }
            } else {
                // Direct stream URL / R2 link / catalog entry
                try {
                    val canonicalKey = R2UrlUtils.extractCleanVideoKey(movieWithEpisodes.videoKey, cleanStream)
                    val canonicalStream = if (canonicalKey.isNotBlank()) R2UrlUtils.buildUrl(canonicalKey) else cleanStream

                    val s1e1 = movieWithEpisodes.episodes.firstOrNull { it.seasonNumber == 1 && it.episodeNumber == 1 } ?: movieWithEpisodes.episodes.firstOrNull()
                    val effectiveKey = if (canonicalKey.isNotBlank()) canonicalKey else s1e1?.videoKey ?: ""
                    val effectiveStream = if (canonicalStream.isNotBlank()) canonicalStream else s1e1?.videoStreamUrl ?: ""

                    val updatedEpisodes = movieWithEpisodes.episodes.map { ep ->
                        if (ep.seasonNumber == 1 && ep.episodeNumber == 1 && ep.videoKey.isBlank() && effectiveKey.isNotBlank()) {
                            ep.copy(videoKey = effectiveKey, videoStreamUrl = effectiveStream)
                        } else {
                            ep
                        }
                    }

                    val movieToSave = movieWithEpisodes.copy(
                        videoKey = effectiveKey,
                        videoStreamUrl = effectiveStream,
                        uploadStatus = "completed",
                        episodes = updatedEpisodes
                    )
                    repository.insertMovie(movieToSave)
                    com.example.util.MovieNotificationHelper.sendNewMovieNotification(context, movieToSave)
                    _uploadState.value = UploadProgressState(
                        isUploading = false,
                        isCompleted = true,
                        overallProgress = 1.0f,
                        statusMessage = "Movie '${movieToSave.title}' saved to catalog and synced to Supabase table!"
                    )
                } catch (e: Exception) {
                    _uploadState.value = UploadProgressState(
                        isUploading = false,
                        isCompleted = false,
                        overallProgress = 0f,
                        error = e.message ?: "Failed to save movie",
                        statusMessage = "Error: ${e.message}"
                    )
                }
            }
        }
    }

    fun publishMovieDirectly(
        context: android.content.Context? = null,
        title: String,
        description: String,
        genres: List<String>,
        coverUrl: String,
        fileSizeMb: Long,
        streamUrl: String = "",
        releaseYear: Int = 2026,
        rating: Double = 4.8,
        isFeatured: Boolean = false,
        episodes: List<Episode> = emptyList(),
        episodeUris: Map<String, android.net.Uri> = emptyMap(),
        isSwahiliTranslated: Boolean = true,
        country: String = "USA",
        isTrending: Boolean = false,
        subtitleUrl: String = "",
        subtitleLanguage: String = "en",
        episodeSubtitleUris: Map<String, android.net.Uri> = emptyMap()
    ) {
        val movieId = "m_adm_${UUID.randomUUID().toString().take(6)}"
        val sanitizedTitle = title.lowercase().replace(Regex("[^a-z0-9]"), "_").replace(Regex("_+"), "_")
        val rawVideoKey = "videos/${System.currentTimeMillis()}-${sanitizedTitle}.mp4"
        val cleanStream = streamUrl.trim().takeIf {
            !it.contains("bunny/trailer.mp4") && !it.contains("BigBuckBunny.mp4")
        } ?: ""

        val canonicalVideoKey = R2UrlUtils.extractCleanVideoKey(rawVideoKey, cleanStream)
        val canonicalStream = if (canonicalVideoKey.isNotBlank()) R2UrlUtils.buildUrl(canonicalVideoKey) else cleanStream

        val mappedEpisodes = episodes.map { it.copy(movieId = movieId) }.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
        val s1e1 = mappedEpisodes.firstOrNull { it.seasonNumber == 1 && it.episodeNumber == 1 } ?: mappedEpisodes.firstOrNull()
        val effectiveKey = if (canonicalVideoKey.isNotBlank()) canonicalVideoKey else s1e1?.videoKey ?: ""
        val effectiveStream = if (canonicalStream.isNotBlank()) canonicalStream else s1e1?.videoStreamUrl ?: ""

        viewModelScope.launch {
            var finalCoverKey = R2UrlUtils.extractKeyFromAnyUrl(coverUrl)
            var finalCoverUrl = coverUrl
            val isLocalCover = coverUrl.startsWith("content://") || coverUrl.startsWith("file://") || coverUrl.startsWith("file:/") || coverUrl.startsWith("/")
            if (isLocalCover && context != null) {
                try {
                    _uploadState.value = UploadProgressState(
                        isUploading = true,
                        statusMessage = "Uploading cover poster to Cloudflare R2..."
                    )
                    val coverUri = if (coverUrl.startsWith("/")) {
                        android.net.Uri.fromFile(java.io.File(coverUrl))
                    } else {
                        android.net.Uri.parse(coverUrl)
                    }
                    val r2CoverKey = repository.uploadMovieCoverWithRender(
                        context = context,
                        imageUri = coverUri,
                        customFilename = "${sanitizedTitle}_poster.jpg"
                    )
                    finalCoverKey = r2CoverKey
                    finalCoverUrl = R2UrlUtils.buildUrl(r2CoverKey)
                    Log.i("AdminViewModel", "Cover image uploaded directly to R2. Key: $r2CoverKey, URL: $finalCoverUrl")
                } catch (e: Exception) {
                    Log.w("AdminViewModel", "Direct cover upload warning: ${e.message}")
                }
            }

            var finalSubKey = if (subtitleUrl.isNotBlank() && !SubtitleUtils.isLocalSubtitleUri(subtitleUrl)) {
                R2UrlUtils.extractKeyFromAnyUrl(subtitleUrl)
            } else ""
            var finalSubUrl = if (finalSubKey.isNotBlank()) R2UrlUtils.buildUrl(finalSubKey) else subtitleUrl.trim()
            if (subtitleUrl.isNotBlank() && SubtitleUtils.isLocalSubtitleUri(subtitleUrl) && context != null) {
                try {
                    val ext = SubtitleUtils.guessExtension(subtitleUrl)
                    val (k, u) = resolveAndUploadSubtitleIfNeeded(context, subtitleUrl, filenameBase = "${sanitizedTitle}_en.$ext")
                    finalSubKey = k
                    finalSubUrl = u
                } catch (e: Exception) {
                    Log.w("AdminViewModel", "Direct subtitle upload warning: ${e.message}")
                }
            }

            val processedDirectEpisodes = if (context != null) {
                mappedEpisodes.map { ep ->
                    val pendingSubUri = episodeSubtitleUris[ep.id]
                    val rawEpSub = ep.subtitleUrl.ifBlank { ep.subtitleKey }
                    if (pendingSubUri != null || SubtitleUtils.isLocalSubtitleUri(rawEpSub)) {
                        try {
                            val ext = SubtitleUtils.guessExtension(pendingSubUri?.toString() ?: rawEpSub)
                            val (k, u) = resolveAndUploadSubtitleIfNeeded(
                                context = context,
                                rawSubUrlOrKey = rawEpSub,
                                explicitUri = pendingSubUri,
                                filenameBase = "${sanitizedTitle}_s${ep.seasonNumber}e${ep.episodeNumber}_en.$ext"
                            )
                            ep.copy(subtitleKey = k, subtitleUrl = u, subtitleLanguage = ep.subtitleLanguage.ifBlank { "en" })
                        } catch (_: Exception) { ep }
                    } else ep
                }
            } else mappedEpisodes

            val newMovie = Movie(
                id = movieId,
                title = title,
                description = description,
                genres = genres,
                coverKey = finalCoverKey,
                coverUrl = finalCoverUrl,
                videoKey = effectiveKey,
                videoStreamUrl = effectiveStream,
                durationMinutes = 118,
                fileSizeMb = fileSizeMb,
                releaseYear = releaseYear,
                rating = rating,
                cast = listOf("Movie Cast"),
                isFeatured = isFeatured,
                uploadStatus = "completed",
                episodes = processedDirectEpisodes,
                isSwahiliTranslated = isSwahiliTranslated,
                phoneNumber = repository.userSession.value.phoneNumber,
                country = country.ifBlank { "USA" },
                isTrending = isTrending,
                subtitleKey = finalSubKey,
                subtitleUrl = finalSubUrl,
                subtitleLanguage = subtitleLanguage.ifBlank { "en" }
            )

            try {
                repository.insertMovie(newMovie)
                if (context != null) {
                    com.example.util.MovieNotificationHelper.sendNewMovieNotification(context, newMovie)
                }
                _uploadState.value = UploadProgressState(
                    isUploading = false,
                    isCompleted = true,
                    overallProgress = 1.0f,
                    statusMessage = "Movie '${newMovie.title}' saved with instant local playback!"
                )
            } catch (e: Exception) {
                _uploadState.value = UploadProgressState(
                    isUploading = false,
                    error = e.message ?: "Failed to save movie"
                )
                return@launch
            }

            // Upload episodes in background if any pending URIs or local video files exist
            val pendingEpisodeUploads = mappedEpisodes.mapIndexedNotNull { index, ep ->
                val uri = episodeUris[ep.id] ?: if (ep.videoStreamUrl.startsWith("content://") || ep.videoStreamUrl.startsWith("file://")) {
                    try { android.net.Uri.parse(ep.videoStreamUrl) } catch (_: Exception) { null }
                } else null
                if (uri != null) Triple(index, ep, uri) else null
            }

            if (pendingEpisodeUploads.isNotEmpty() && context != null) {
                val totalEpUploads = pendingEpisodeUploads.size
                val mutableEps = mappedEpisodes.toMutableList()
                pendingEpisodeUploads.forEachIndexed { uploadIdx, (epIdx, ep, uri) ->
                    val humanIndex = uploadIdx + 1
                    try {
                        _uploadState.value = UploadProgressState(
                            isUploading = true,
                            overallProgress = (humanIndex.toFloat() / (totalEpUploads + 1)),
                            statusMessage = "Uploading Episode ${ep.episodeNumber} ($humanIndex/$totalEpUploads) to Cloudflare R2..."
                        )
                        val customFilename = "${sanitizedTitle}_s${ep.seasonNumber}e${ep.episodeNumber}.mp4"
                        val uploadResult = repository.uploadMovieVideoWithRender(
                            context = context,
                            videoUri = uri,
                            customFilename = customFilename
                        ) { progressPct, statusMsg ->
                            _uploadState.value = _uploadState.value.copy(
                                statusMessage = "S${ep.seasonNumber}E${ep.episodeNumber}: $statusMsg"
                            )
                        }
                        val cleanKey = R2UrlUtils.extractCleanVideoKey(uploadResult.key, uploadResult.url)
                        val publicUrl = R2UrlUtils.buildUrl(cleanKey)
                        mutableEps[epIdx] = ep.copy(
                            videoKey = cleanKey,
                            videoStreamUrl = publicUrl
                        )
                        // Progressively persist uploaded episode to catalog
                        repository.updateMovie(newMovie.copy(episodes = mutableEps))
                        Log.i("AdminViewModel", "Episode ${ep.episodeNumber} uploaded to R2 in background: $cleanKey")
                    } catch (e: Exception) {
                        Log.e("AdminViewModel", "Background episode upload failed: ${e.message}")
                    }
                }
                _uploadState.value = UploadProgressState(
                    isUploading = false,
                    isCompleted = true,
                    overallProgress = 1.0f,
                    statusMessage = "Movie '${newMovie.title}' and all episodes published and uploaded to R2!"
                )
            }
        }
    }

    fun cancelUpload() {
        activeUploadJob?.cancel()
        _uploadState.value = UploadProgressState(statusMessage = "Upload cancelled.")
    }

    fun resetUploadState() {
        _uploadState.value = UploadProgressState()
    }

    fun updateMovie(
        movie: Movie,
        context: android.content.Context? = null,
        episodeUris: Map<String, android.net.Uri> = emptyMap(),
        episodeSubtitleUris: Map<String, android.net.Uri> = emptyMap()
    ) {
        val canonicalVideoKey = R2UrlUtils.extractCleanVideoKey(movie.videoKey, movie.videoStreamUrl)
        val effectiveStream = if (canonicalVideoKey.isNotBlank()) R2UrlUtils.buildUrl(canonicalVideoKey) else movie.videoStreamUrl

        viewModelScope.launch {
            val latestMovie = repository.getMovieById(movie.id)
            val sanitizedTitle = movie.title.lowercase().replace(Regex("[^a-z0-9]"), "_").replace(Regex("_+"), "_")

            // Safely merge episodes to preserve already uploaded R2 keys while respecting current episode list
            val existingMap = latestMovie?.episodes?.associateBy { "${it.seasonNumber}_${it.episodeNumber}" } ?: emptyMap()
            var effectiveEpisodes = if (movie.episodes.isNotEmpty()) {
                movie.episodes.map { newEp ->
                    val key = "${newEp.seasonNumber}_${newEp.episodeNumber}"
                    val existing = existingMap[key]
                    if (existing != null && newEp.videoKey.isBlank() && existing.videoKey.isNotBlank()) {
                        newEp.copy(
                            videoKey = existing.videoKey,
                            videoStreamUrl = if (newEp.videoStreamUrl.isBlank()) existing.videoStreamUrl else newEp.videoStreamUrl,
                            fileSizeMb = if (newEp.fileSizeMb > 0) newEp.fileSizeMb else existing.fileSizeMb
                        )
                    } else {
                        newEp
                    }
                }.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
            } else {
                latestMovie?.episodes ?: emptyList()
            }

            // Upload any pending episode videos to Cloudflare R2
            val pendingEpisodeUploads = effectiveEpisodes.mapIndexedNotNull { index, ep ->
                val uri = episodeUris[ep.id] ?: if (ep.videoStreamUrl.startsWith("content://") || ep.videoStreamUrl.startsWith("file://")) {
                    try { android.net.Uri.parse(ep.videoStreamUrl) } catch (_: Exception) { null }
                } else null
                if (uri != null) Triple(index, ep, uri) else null
            }

            if (pendingEpisodeUploads.isNotEmpty() && context != null) {
                val mutableEps = effectiveEpisodes.toMutableList()
                val totalUploads = pendingEpisodeUploads.size
                pendingEpisodeUploads.forEachIndexed { uploadIdx, (epIdx, ep, uri) ->
                    val humanIndex = uploadIdx + 1
                    try {
                        _uploadState.value = UploadProgressState(
                            isUploading = true,
                            overallProgress = 0.1f + (humanIndex.toFloat() / (totalUploads + 1)) * 0.8f,
                            statusMessage = "Uploading S${ep.seasonNumber}E${ep.episodeNumber} to Cloudflare R2 ($humanIndex/$totalUploads)..."
                        )
                        val customFilename = "${sanitizedTitle}_s${ep.seasonNumber}e${ep.episodeNumber}.mp4"
                        val uploadResult = repository.uploadMovieVideoWithRender(
                            context = context,
                            videoUri = uri,
                            customFilename = customFilename
                        ) { progressPct, statusMsg ->
                            _uploadState.value = _uploadState.value.copy(
                                statusMessage = "S${ep.seasonNumber}E${ep.episodeNumber}: $statusMsg"
                            )
                        }
                        val cleanKey = R2UrlUtils.extractCleanVideoKey(uploadResult.key, uploadResult.url)
                        val publicUrl = R2UrlUtils.buildUrl(cleanKey)
                        mutableEps[epIdx] = ep.copy(
                            videoKey = cleanKey,
                            videoStreamUrl = publicUrl
                        )
                        Log.i("AdminViewModel", "Updated movie episode ${ep.episodeNumber} uploaded to R2: $cleanKey")
                    } catch (e: Exception) {
                        Log.e("AdminViewModel", "Episode upload failed: ${e.message}")
                    }
                }
                effectiveEpisodes = mutableEps
            }

            // Upload any pending episode subtitles to Cloudflare R2
            if (context != null) {
                effectiveEpisodes = effectiveEpisodes.map { ep ->
                    val pendingSubUri = episodeSubtitleUris[ep.id]
                    val rawEpSub = ep.subtitleUrl.ifBlank { ep.subtitleKey }
                    if (pendingSubUri != null || SubtitleUtils.isLocalSubtitleUri(rawEpSub)) {
                        try {
                            _uploadState.value = _uploadState.value.copy(
                                isUploading = true,
                                statusMessage = "Uploading subtitle for S${ep.seasonNumber}E${ep.episodeNumber} to Cloudflare R2..."
                            )
                            val ext = SubtitleUtils.guessExtension(pendingSubUri?.toString() ?: rawEpSub)
                            val (epSubKey, epSubUrl) = resolveAndUploadSubtitleIfNeeded(
                                context = context,
                                rawSubUrlOrKey = rawEpSub,
                                explicitUri = pendingSubUri,
                                filenameBase = "${sanitizedTitle}_s${ep.seasonNumber}e${ep.episodeNumber}_en.$ext"
                            )
                            ep.copy(
                                subtitleKey = epSubKey,
                                subtitleUrl = epSubUrl,
                                subtitleLanguage = ep.subtitleLanguage.ifBlank { "en" }
                            )
                        } catch (e: Exception) {
                            Log.w("AdminViewModel", "Episode subtitle upload warning: ${e.message}")
                            ep
                        }
                    } else ep
                }
            }

            // Upload movie-level subtitle ONLY for single movies (or when no S1E1 episode owns it)
            var finalSubKey = movie.subtitleKey
            var finalSubUrl = movie.subtitleUrl
            if (effectiveEpisodes.isNotEmpty()) {
                val s1e1 = effectiveEpisodes.firstOrNull { it.seasonNumber == 1 && it.episodeNumber == 1 }
                if (s1e1 != null) {
                    finalSubKey = s1e1.subtitleKey
                    finalSubUrl = s1e1.subtitleUrl
                } else {
                    finalSubKey = ""
                    finalSubUrl = ""
                }
            } else {
                val rawMovieSub = movie.subtitleUrl.ifBlank { movie.subtitleKey }
                if (rawMovieSub.isNotBlank() && SubtitleUtils.isLocalSubtitleUri(rawMovieSub) && context != null) {
                    try {
                        _uploadState.value = UploadProgressState(
                            isUploading = true,
                            statusMessage = "Uploading English subtitle to Cloudflare R2..."
                        )
                        val ext = SubtitleUtils.guessExtension(rawMovieSub)
                        val (subKey, subUrl) = resolveAndUploadSubtitleIfNeeded(
                            context = context,
                            rawSubUrlOrKey = rawMovieSub,
                            filenameBase = "${sanitizedTitle}_en.$ext"
                        )
                        finalSubKey = subKey
                        finalSubUrl = subUrl
                    } catch (e: Exception) {
                        Log.w("AdminViewModel", "Movie subtitle upload warning during update: ${e.message}")
                    }
                }
            }

            var finalCoverKey = R2UrlUtils.extractKeyFromAnyUrl(if (movie.coverKey.isNotBlank()) movie.coverKey else movie.coverUrl)
            var finalCoverUrl = movie.coverUrl
            if (finalCoverUrl.isBlank() && latestMovie?.coverUrl?.isNotBlank() == true) {
                finalCoverUrl = latestMovie.coverUrl
                finalCoverKey = latestMovie.coverKey
            }
            val isLocalCover = finalCoverUrl.startsWith("content://") || finalCoverUrl.startsWith("file://") || finalCoverUrl.startsWith("file:/") || finalCoverUrl.startsWith("/")
            if (isLocalCover && context != null) {
                try {
                    _uploadState.value = UploadProgressState(
                        isUploading = true,
                        statusMessage = "Uploading cover poster to Cloudflare R2..."
                    )
                    val coverUri = if (finalCoverUrl.startsWith("/")) {
                        android.net.Uri.fromFile(java.io.File(finalCoverUrl))
                    } else {
                        android.net.Uri.parse(finalCoverUrl)
                    }
                    val r2CoverKey = repository.uploadMovieCoverWithRender(
                        context = context,
                        imageUri = coverUri,
                        customFilename = "${sanitizedTitle}_poster.jpg"
                    )
                    finalCoverKey = r2CoverKey
                    finalCoverUrl = R2UrlUtils.buildUrl(r2CoverKey)
                    Log.i("AdminViewModel", "Updated cover uploaded directly to R2. Key: $r2CoverKey, URL: $finalCoverUrl")
                } catch (e: Exception) {
                    Log.w("AdminViewModel", "Cover upload during movie update warning: ${e.message}")
                }
            }

            val updatedMovie = movie.copy(
                coverKey = finalCoverKey,
                coverUrl = finalCoverUrl,
                videoKey = canonicalVideoKey,
                videoStreamUrl = effectiveStream,
                subtitleKey = finalSubKey,
                subtitleUrl = finalSubUrl,
                subtitleLanguage = movie.subtitleLanguage.ifBlank { "en" },
                episodes = effectiveEpisodes
            )
            repository.updateMovie(updatedMovie)
            _uploadState.value = UploadProgressState(
                isUploading = false,
                isCompleted = true,
                statusMessage = "Movie '${updatedMovie.title}' updated with ${updatedMovie.episodes.size} episodes in catalog!"
            )
        }
    }

    /**
     * Adds or updates a single Episode in an existing Movie / TV Series.
     * Optionally uploads the local video file to Cloudflare R2 via Render.
     */
    fun addOrUpdateEpisode(
        context: Context,
        movie: Movie,
        episode: Episode,
        videoUri: Uri? = null,
        subtitleUri: Uri? = null,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            _uploadState.value = UploadProgressState(
                isUploading = true,
                overallProgress = 0.05f,
                statusMessage = "Processing episode '${episode.title}'..."
            )

            var finalVideoKey = episode.videoKey
            var finalStreamUrl = episode.videoStreamUrl
            val finalFileSizeMb = episode.fileSizeMb

            if (videoUri != null) {
                try {
                    _uploadState.value = UploadProgressState(
                        isUploading = true,
                        overallProgress = 0.1f,
                        statusMessage = "Uploading S${episode.seasonNumber}E${episode.episodeNumber} video to Cloudflare R2..."
                    )

                    val sanitizedTitle = movie.title.lowercase().replace(Regex("[^a-z0-9]"), "_")
                    val customFilename = "${sanitizedTitle}_s${episode.seasonNumber}e${episode.episodeNumber}.mp4"

                    val uploadResult = repository.uploadMovieVideoWithRender(
                        context = context,
                        videoUri = videoUri,
                        customFilename = customFilename
                    ) { progressPct, statusMsg ->
                        val fraction = (progressPct / 100f).coerceIn(0f, 1f)
                        _uploadState.value = _uploadState.value.copy(
                            overallProgress = fraction,
                            statusMessage = "S${episode.seasonNumber}E${episode.episodeNumber}: $statusMsg"
                        )
                    }

                    finalVideoKey = R2UrlUtils.extractCleanVideoKey(uploadResult.key, uploadResult.url)
                    finalStreamUrl = R2UrlUtils.buildUrl(finalVideoKey)
                } catch (e: Exception) {
                    Log.e("AdminViewModel", "Episode video upload failed: ${e.message}", e)
                    _uploadState.value = UploadProgressState(
                        isUploading = false,
                        isCompleted = false,
                        error = e.message ?: "Episode video upload failed",
                        statusMessage = "Episode upload failed: ${e.message}"
                    )
                    onResult(false, e.message ?: "Episode video upload failed")
                    return@launch
                }
            } else if (finalStreamUrl.isNotBlank()) {
                val cleanKey = R2UrlUtils.extractCleanVideoKey(finalVideoKey, finalStreamUrl)
                if (cleanKey.isNotBlank()) {
                    finalVideoKey = cleanKey
                    finalStreamUrl = R2UrlUtils.buildUrl(cleanKey)
                }
            }

            var finalSubKey = episode.subtitleKey
            var finalSubUrl = episode.subtitleUrl
            val rawEpSub = episode.subtitleUrl.ifBlank { episode.subtitleKey }
            if (subtitleUri != null || SubtitleUtils.isLocalSubtitleUri(rawEpSub)) {
                try {
                    _uploadState.value = _uploadState.value.copy(
                        isUploading = true,
                        overallProgress = 0.92f,
                        statusMessage = "Uploading S${episode.seasonNumber}E${episode.episodeNumber} English subtitle to R2..."
                    )
                    val sanitizedTitle = movie.title.lowercase().replace(Regex("[^a-z0-9]"), "_")
                    val ext = SubtitleUtils.guessExtension(subtitleUri?.toString() ?: rawEpSub)
                    val (subKey, subUrl) = resolveAndUploadSubtitleIfNeeded(
                        context = context,
                        rawSubUrlOrKey = rawEpSub,
                        explicitUri = subtitleUri,
                        filenameBase = "${sanitizedTitle}_s${episode.seasonNumber}e${episode.episodeNumber}_en.$ext"
                    )
                    finalSubKey = subKey
                    finalSubUrl = subUrl
                } catch (e: Exception) {
                    Log.e("AdminViewModel", "Episode subtitle upload failed: ${e.message}", e)
                    _uploadState.value = UploadProgressState(
                        isUploading = false,
                        isCompleted = false,
                        error = e.message ?: "Episode subtitle upload failed",
                        statusMessage = "Subtitle upload failed: ${e.message}"
                    )
                    onResult(false, e.message ?: "Episode subtitle upload failed")
                    return@launch
                }
            } else if (finalSubUrl.isNotBlank() || finalSubKey.isNotBlank()) {
                val cleanSub = R2UrlUtils.extractKeyFromAnyUrl(finalSubKey.ifBlank { finalSubUrl })
                if (cleanSub.isNotBlank()) {
                    finalSubKey = cleanSub
                    finalSubUrl = R2UrlUtils.buildUrl(cleanSub)
                }
            }

            val updatedEpisode = episode.copy(
                movieId = movie.id,
                videoKey = finalVideoKey,
                videoStreamUrl = finalStreamUrl,
                fileSizeMb = finalFileSizeMb,
                subtitleKey = finalSubKey,
                subtitleUrl = finalSubUrl,
                subtitleLanguage = episode.subtitleLanguage.ifBlank { "en" }
            )

            // Get latest movie state from Room database to avoid overwriting existing episodes
            val latestMovie = repository.getMovieById(movie.id) ?: movie
            val currentEpisodes = latestMovie.episodes.toMutableList()
            val existingIndex = currentEpisodes.indexOfFirst {
                it.id == updatedEpisode.id || (it.seasonNumber == updatedEpisode.seasonNumber && it.episodeNumber == updatedEpisode.episodeNumber)
            }
            if (existingIndex >= 0) {
                currentEpisodes[existingIndex] = updatedEpisode
            } else {
                currentEpisodes.add(updatedEpisode)
            }

            // Sort by season and episode number
            val sortedEpisodes = currentEpisodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))

            val preservedCoverKey = when {
                latestMovie.coverKey.isNotBlank() -> latestMovie.coverKey
                movie.coverKey.isNotBlank() -> movie.coverKey
                else -> R2UrlUtils.extractKeyFromAnyUrl(latestMovie.coverUrl.ifBlank { movie.coverUrl })
            }
            val preservedCoverUrl = when {
                latestMovie.coverUrl.isNotBlank() && !latestMovie.coverUrl.contains("rDe0c5XW4Y9k33W6v60V9l7fEee.jpg") -> latestMovie.coverUrl
                movie.coverUrl.isNotBlank() && !movie.coverUrl.contains("rDe0c5XW4Y9k33W6v60V9l7fEee.jpg") -> movie.coverUrl
                else -> MovieCoverUtils.resolveCoverUrl(latestMovie.title, "", latestMovie.genres)
            }

            val isEditingS1E1 = updatedEpisode.seasonNumber == 1 && updatedEpisode.episodeNumber == 1
            val updatedMovie = latestMovie.copy(
                coverKey = preservedCoverKey,
                coverUrl = preservedCoverUrl,
                subtitleKey = if (isEditingS1E1) updatedEpisode.subtitleKey else latestMovie.subtitleKey,
                subtitleUrl = if (isEditingS1E1) updatedEpisode.subtitleUrl else latestMovie.subtitleUrl,
                episodes = sortedEpisodes
            )

            try {
                repository.updateMovie(updatedMovie)
                _uploadState.value = UploadProgressState(
                    isUploading = false,
                    isCompleted = true,
                    overallProgress = 1.0f,
                    statusMessage = "Successfully saved Season ${updatedEpisode.seasonNumber} Episode ${updatedEpisode.episodeNumber} to '${updatedMovie.title}'!"
                )
                onResult(true, "Episode saved successfully")
            } catch (e: Exception) {
                _uploadState.value = UploadProgressState(
                    isUploading = false,
                    isCompleted = false,
                    error = e.message ?: "Failed to save episode",
                    statusMessage = "Error: ${e.message}"
                )
                onResult(false, e.message ?: "Failed to save episode")
            }
        }
    }

    /**
     * Deletes an episode from an existing movie/show.
     */
    fun deleteEpisode(
        movie: Movie,
        episodeId: String,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val latestMovie = repository.getMovieById(movie.id) ?: movie
            val filteredEpisodes = latestMovie.episodes.filterNot { it.id == episodeId }
            val preservedCoverUrl = when {
                latestMovie.coverUrl.isNotBlank() && !latestMovie.coverUrl.contains("rDe0c5XW4Y9k33W6v60V9l7fEee.jpg") -> latestMovie.coverUrl
                movie.coverUrl.isNotBlank() && !movie.coverUrl.contains("rDe0c5XW4Y9k33W6v60V9l7fEee.jpg") -> movie.coverUrl
                else -> MovieCoverUtils.resolveCoverUrl(latestMovie.title, "", latestMovie.genres)
            }
            val updatedMovie = latestMovie.copy(
                coverUrl = preservedCoverUrl,
                episodes = filteredEpisodes
            )
            try {
                repository.updateMovie(updatedMovie)
                _uploadState.value = UploadProgressState(
                    isUploading = false,
                    isCompleted = true,
                    statusMessage = "Episode removed from '${movie.title}'."
                )
                onResult(true, "Episode deleted")
            } catch (e: Exception) {
                _uploadState.value = UploadProgressState(
                    isUploading = false,
                    error = e.message ?: "Failed to delete episode"
                )
                onResult(false, e.message ?: "Failed to delete episode")
            }
        }
    }

    /**
     * Replaces the cover image of any movie by uploading the selected gallery photo
     * directly to Cloudflare R2 via Render and updating the movie record in Room & Supabase.
     */
    fun updateMovieCoverDirect(
        context: android.content.Context,
        movie: Movie,
        imageUri: android.net.Uri,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            _uploadState.value = UploadProgressState(
                isUploading = true,
                statusMessage = "Uploading new cover poster for '${movie.title}' to Cloudflare R2..."
            )
            try {
                val sanitizedTitle = movie.title.lowercase().replace(Regex("[^a-zA-Z0-9]"), "_")
                val r2CoverUrl = repository.uploadMovieCoverWithRender(
                    context = context,
                    imageUri = imageUri,
                    customFilename = "${sanitizedTitle}_poster.jpg"
                )

                val updatedMovie = movie.copy(coverUrl = r2CoverUrl)
                repository.updateMovie(updatedMovie)

                _uploadState.value = UploadProgressState(
                    isUploading = false,
                    isCompleted = true,
                    statusMessage = "Successfully updated cover for '${movie.title}' in Cloudflare R2 and Supabase!"
                )
                onResult(true, r2CoverUrl)
            } catch (e: Exception) {
                Log.e("AdminViewModel", "Failed to upload cover to R2: ${e.message}", e)
                _uploadState.value = UploadProgressState(
                    isUploading = false,
                    isCompleted = false,
                    error = e.message ?: "Failed to upload cover",
                    statusMessage = "Error: ${e.message}"
                )
                onResult(false, e.message ?: "Failed to upload cover to R2")
            }
        }
    }

    fun addSubAdmin(context: Context, phone: String, onResult: ((Boolean) -> Unit)? = null) {
        val currentPhone = repository.userSession.value.phoneNumber.filter { it.isDigit() }
        viewModelScope.launch {
            val success = repository.addSubAdmin(phone, currentPhone)
            onResult?.invoke(success)
        }
    }

    fun removeSubAdmin(context: Context, phone: String, onResult: ((Boolean) -> Unit)? = null) {
        viewModelScope.launch {
            val success = repository.removeSubAdmin(phone)
            onResult?.invoke(success)
        }
    }

    fun getSubAdmins(context: Context): List<String> {
        return com.example.data.local.SessionManager(context).getSubAdminNumbers().toList()
    }

    fun canModifyMovie(movie: Movie, context: Context?): Boolean {
        val currentPhone = repository.userSession.value.phoneNumber.filter { it.isDigit() }
        val isMain = com.example.data.repository.AuthRepository.isMainAdmin(currentPhone) || 
                     currentPhone == "255696102700" || 
                     currentPhone == "255716123283"
        if (isMain) return true
        val moviePhone = movie.phoneNumber.filter { it.isDigit() }
        return moviePhone.isNotBlank() && (moviePhone == currentPhone || moviePhone.endsWith(currentPhone) || currentPhone.endsWith(moviePhone))
    }

    fun toggleMovieTrending(movie: Movie, context: Context? = null, onResult: ((Boolean, String) -> Unit)? = null) {
        if (!canModifyMovie(movie, context)) {
            onResult?.invoke(false, "Access Denied: Only the uploader or Main Admin can modify trending status.")
            return
        }
        val newStatus = !movie.isTrending
        val updatedMovie = movie.copy(isTrending = newStatus)
        viewModelScope.launch {
            try {
                repository.updateMovie(updatedMovie)
                val statusText = if (newStatus) "added to Trending" else "removed from Trending"
                onResult?.invoke(true, "'${movie.title}' $statusText.")
            } catch (e: Exception) {
                Log.e("AdminViewModel", "Failed to toggle trending: ${e.message}")
                onResult?.invoke(false, "Failed to update trending: ${e.message}")
            }
        }
    }

    fun refreshMovies(onComplete: ((Int) -> Unit)? = null) {
        viewModelScope.launch {
            _isRefreshingCatalog.value = true
            try {
                repository.syncAdminsFromFirestore()
                val list = repository.syncCatalogFromSupabase()
                onComplete?.invoke(list.size)
            } catch (e: Exception) {
                Log.e("AdminViewModel", "Error refreshing movies: ${e.message}")
                onComplete?.invoke(0)
            } finally {
                _isRefreshingCatalog.value = false
            }
        }
    }

    fun deleteMovie(movieId: String, context: Context? = null, onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            val movie = movies.value.find { it.id == movieId }
            if (movie == null) {
                onResult(false, "Movie not found.")
                return@launch
            }

            if (canModifyMovie(movie, context)) {
                repository.deleteMovie(movieId)
                onResult(true, "Movie '${movie.title}' deleted successfully.")
            } else {
                onResult(false, "Access Denied: Sub-admins can only delete movies they uploaded themselves. Main Admin (255696102700) has full authority.")
            }
        }
    }

    fun repairAndSyncAllMoviesToR2(onComplete: (Int) -> Unit) {
        viewModelScope.launch {
            _uploadState.value = UploadProgressState(
                isUploading = true,
                statusMessage = "Repairing & syncing all movie URLs to Cloudflare R2 in Supabase table..."
            )
            val updated = repository.repairAndSyncR2UrlsToSupabase()
            _uploadState.value = UploadProgressState(
                isUploading = false,
                isCompleted = true,
                statusMessage = "Successfully updated $updated movies in Supabase table with R2 URLs!"
            )
            onComplete(updated)
        }
    }
}
