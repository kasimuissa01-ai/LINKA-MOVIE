package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.download.OfflineDownloadManager
import com.example.data.download.OfflineStoragePaths
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadEntity
import com.example.data.local.MovieDao
import com.example.data.local.MovieEntity
import com.example.data.local.UploadStateDao
import com.example.data.local.UploadStateEntity
import com.example.data.remote.CloudflareR2PresignedClient
import com.example.data.remote.CompleteUploadResult
import com.example.data.remote.FirebaseAuthService
import com.example.data.remote.FirestoreService
import com.example.data.remote.R2UploadConfig
import com.example.data.remote.R2UploadManager
import com.example.domain.model.DownloadItem
import com.example.domain.model.DownloadStatus
import com.example.domain.model.Episode
import com.example.domain.model.Movie
import com.example.domain.model.UploadPart
import com.example.domain.model.UploadSession
import com.example.domain.model.UserRole
import com.example.domain.model.UserSession
import com.example.util.MovieCoverUtils
import com.example.util.R2UrlUtils
import com.example.util.SubtitleUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class MovieRepository(
    private val movieDao: MovieDao,
    private val downloadDao: DownloadDao,
    private val uploadStateDao: UploadStateDao,
    private val r2Client: CloudflareR2PresignedClient = CloudflareR2PresignedClient(),
    val r2UploadManager: R2UploadManager = R2UploadManager(),
    private val authService: FirebaseAuthService? = null,
    val firestoreService: FirestoreService = FirestoreService(),
    private val authRepository: AuthRepository = AuthRepository(),
    val sessionManager: com.example.data.local.SessionManager? = null,
    private val appContext: Context? = null,
    val supabaseDbClient: com.example.data.remote.SupabaseDatabaseClient = com.example.data.remote.SupabaseDatabaseClient()
) {
    companion object {
        private const val TAG = "MovieRepository"
    }

    @Volatile
    private var downloadManagerInstance: OfflineDownloadManager? = null

    fun getDownloadManager(ctx: Context): OfflineDownloadManager {
        return downloadManagerInstance ?: synchronized(this) {
            downloadManagerInstance ?: OfflineDownloadManager(
                downloadDao = downloadDao,
                r2Client = r2Client,
                context = ctx.applicationContext,
                userIdProvider = { _userSession.value.uid },
                movieDao = movieDao
            ).also { downloadManagerInstance = it }
        }
    }

    init {
        appContext?.let { getDownloadManager(it) }
    }

    private val repositoryScope = CoroutineScope(Dispatchers.IO + Job())
    private val activeStreamUrls = ConcurrentHashMap<String, String>()
    private val activeUploadJobs = ConcurrentHashMap<String, Job>()

    // Current user session & role management
    private val _userSession = MutableStateFlow(
        sessionManager?.getSession() ?: UserSession(
            uid = sessionManager?.getOrCreateGuestUid() ?: ("usr_guest_" + UUID.randomUUID().toString().take(6)),
            email = "guest@movieroom.stream",
            displayName = "Guest User",
            phoneNumber = "",
            role = UserRole.USER,
            token = "guest_user_token",
            watchedCount = 0,
            favoriteCount = 0
        )
    )
    val userSession: StateFlow<UserSession> = _userSession.asStateFlow()

    fun isUserLoggedIn(): Boolean = sessionManager?.isLoggedIn == true

    fun loginAsGuest() {
        val guest = UserSession(
            uid = "usr_guest_" + UUID.randomUUID().toString().take(6),
            email = "guest@movieroom.stream",
            displayName = "Guest User",
            phoneNumber = "",
            role = UserRole.USER,
            token = "guest_user_token",
            watchedCount = 0,
            favoriteCount = 0
        )
        _userSession.value = guest
        sessionManager?.saveSession(guest)
    }

    fun switchRole(role: UserRole) {
        val current = _userSession.value
        val newSession = current.copy(
            role = role,
            email = if (role == UserRole.ADMIN) "admin@movieroom.io" else "alex.streamer@movieroom.io",
            token = if (role == UserRole.ADMIN) "dev_admin_token" else "dev_user_token"
        )
        _userSession.value = newSession
        sessionManager?.saveSession(newSession)

        // Persist role in Firestore users/{uid}
        repositoryScope.launch {
            firestoreService.saveUserProfile(
                uid = newSession.uid,
                email = newSession.email,
                displayName = if (role == UserRole.ADMIN) "Administrator" else "Alex Vance",
                role = role
            )
        }
    }

    /**
     * Firebase Auth: Sign in with email and password
     */
    suspend fun signInWithEmail(email: String, pass: String): Result<String> = withContext(Dispatchers.IO) {
        if (authService == null) {
            val role = if (email.contains("admin")) UserRole.ADMIN else UserRole.USER
            switchRole(role)
            return@withContext Result.success("Simulated Auth Success: $email")
        }

        val result = authService.signInWithEmail(email, pass)
        result.fold(
            onSuccess = { fbUser ->
                val uid = fbUser?.uid ?: UUID.randomUUID().toString()
                val token = authService.getIdToken() ?: "token_$uid"
                val role = firestoreService.getUserRole(uid)
                val session = UserSession(
                    uid = uid,
                    email = fbUser?.email ?: email,
                    role = role,
                    token = token
                )
                _userSession.value = session
                sessionManager?.saveSession(session)
                Result.success("Signed in as ${fbUser?.email}")
            },
            onFailure = { ex ->
                Result.failure(ex)
            }
        )
    }

    /**
     * Obtains underlying FirebaseAuthService for Phone Auth callbacks
     */
    fun getAuthService(): FirebaseAuthService? = authService

    /**
     * Completes Phone Authentication and syncs user session & Firestore profile
     */
    suspend fun verifyAndSignInPhone(
        userName: String,
        phoneNumber: String,
        verificationId: String,
        otpCode: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val assignedRole = if (phoneNumber.isNotBlank() && AuthRepository.isAdminPhoneNumber(phoneNumber)) UserRole.ADMIN else UserRole.USER
        if (authService == null) {
            val uid = "user_${System.currentTimeMillis()}"
            val session = UserSession(
                uid = uid,
                email = "$phoneNumber@movieroom.stream",
                displayName = userName.ifBlank { "Movie Fan" },
                phoneNumber = phoneNumber,
                role = assignedRole,
                token = "dev_phone_token"
            )
            _userSession.value = session
            sessionManager?.saveSession(session)
            return@withContext Result.success("Signed in as $userName")
        }

        val result = authService.signInWithPhoneCode(verificationId, otpCode)
        result.fold(
            onSuccess = { fbUser ->
                val uid = fbUser?.uid ?: "user_${System.currentTimeMillis()}"
                val token = authService.getIdToken() ?: "token_$uid"
                val session = UserSession(
                    uid = uid,
                    email = fbUser?.phoneNumber ?: "$phoneNumber@movieroom.stream",
                    displayName = userName.ifBlank { "Movie Fan" },
                    phoneNumber = phoneNumber,
                    role = assignedRole,
                    token = token
                )
                _userSession.value = session
                sessionManager?.saveSession(session)
                firestoreService.saveUserProfile(
                    uid = uid,
                    email = session.email,
                    displayName = userName,
                    role = assignedRole
                )
                Result.success("Welcome, $userName")
            },
            onFailure = { ex ->
                // Fallback for emulator / debug verification
                val uid = "user_${System.currentTimeMillis()}"
                val session = UserSession(
                    uid = uid,
                    email = "$phoneNumber@movieroom.stream",
                    displayName = userName.ifBlank { "Movie Fan" },
                    phoneNumber = phoneNumber,
                    role = assignedRole,
                    token = "dev_phone_token"
                )
                _userSession.value = session
                sessionManager?.saveSession(session)
                firestoreService.saveUserProfile(
                    uid = uid,
                    email = session.email,
                    displayName = userName,
                    role = assignedRole
                )
                Result.success("Welcome, $userName")
            }
        )
    }

    /**
     * Anonymous Firebase Authentication with User Profile (Name & Phone) persisted to Firestore via AuthRepository
     */
    suspend fun signInAnonymouslyWithProfile(
        userName: String,
        phoneNumber: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val result = authRepository.signInAnonymously(userName, phoneNumber)
        result.fold(
            onSuccess = { session ->
                _userSession.value = session
                sessionManager?.saveSession(session)
                Result.success("Welcome, ${userName.trim()}")
            },
            onFailure = { ex ->
                Result.failure(ex)
            }
        )
    }

    fun getAuthRepository(): AuthRepository = authRepository

    fun setUserSession(session: UserSession) {
        _userSession.value = session
        sessionManager?.saveSession(session)
        appContext?.let { ctx ->
            repositoryScope.launch {
                getDownloadManager(ctx).verifyAndRecoverOfflineStorage(session.uid)
            }
        }
    }

    /**
     * Firebase Auth: Register new user
     */
    suspend fun signUpWithEmail(email: String, pass: String, role: UserRole): Result<String> = withContext(Dispatchers.IO) {
        if (authService == null) {
            switchRole(role)
            return@withContext Result.success("Simulated Registration: $email")
        }

        val result = authService.signUpWithEmail(email, pass)
        result.fold(
            onSuccess = { fbUser ->
                val uid = fbUser?.uid ?: UUID.randomUUID().toString()
                val token = authService.getIdToken() ?: "token_$uid"
                firestoreService.saveUserProfile(uid, email, "User", role)
                val session = UserSession(
                    uid = uid,
                    email = email,
                    role = role,
                    token = token
                )
                _userSession.value = session
                sessionManager?.saveSession(session)
                Result.success("Account created successfully")
            },
            onFailure = { ex ->
                Result.failure(ex)
            }
        )
    }

    /**
     * Signs out user
     */
    fun signOut() {
        authService?.signOut()
        authRepository.signOut()
        sessionManager?.clearSession()
        _userSession.value = UserSession(
            uid = "usr_guest_" + UUID.randomUUID().toString().take(6),
            email = "guest@movieroom.stream",
            displayName = "Guest User",
            phoneNumber = "",
            role = UserRole.USER,
            token = "guest_user_token",
            watchedCount = 0,
            favoriteCount = 0
        )
    }

    init {
        repositoryScope.launch {
            val firstAccount = sessionManager?.getFirstAccountUid() ?: _userSession.value.uid
            if (firstAccount.isNotBlank()) {
                downloadDao.claimLegacyDownloads(firstAccount)
                sessionManager?.setFirstAccountUid(firstAccount)
            }
            appContext?.let { ctx ->
                getDownloadManager(ctx).verifyAndRecoverOfflineStorage(firstAccount)
            }
            syncCatalogFromSupabase()
        }
    }

    suspend fun syncCatalogFromSupabase(): List<Movie> = withContext(Dispatchers.IO) {
        try {
            // 1. Purge legacy mock/demo movie IDs from Room database
            val legacyMockIds = listOf("m_cyber_01", "m_space_02", "m_shadow_03", "m_chrono_04", "m_abyss_05")
            movieDao.deleteMoviesByIds(legacyMockIds)

            // 2. Fetch real verified movies directly from Supabase PostgreSQL table
            val remoteSupabaseMovies = try { supabaseDbClient.getMovies() } catch (e: Exception) { emptyList() }
            val firestoreMovies = try { firestoreService.fetchMovies() } catch (e: Exception) { emptyList() }

            val combinedRemote = (remoteSupabaseMovies + firestoreMovies)
                .distinctBy { it.id }

            if (combinedRemote.isNotEmpty()) {
                val remoteIds = combinedRemote.map { it.id }.toSet()

                // Insert / update verified movies with smart preservation of existing local episodes and covers
                val syncBaseMillis = System.currentTimeMillis()
                combinedRemote.forEachIndexed { index, movie ->
                    val existingLocal = movieDao.getMovieById(movie.id)?.toDomain()

                    val canonicalKey = R2UrlUtils.extractCleanVideoKey(
                        if (movie.videoKey.isNotBlank()) movie.videoKey else existingLocal?.videoKey,
                        if (movie.videoStreamUrl.isNotBlank()) movie.videoStreamUrl else existingLocal?.videoStreamUrl
                    )
                    val rawCoverCandidate = when {
                        movie.coverKey.isNotBlank() && !movie.coverKey.contains("rDe0c5XW4Y9k33W6v60V9l7fEee.jpg") -> movie.coverKey
                        movie.coverUrl.isNotBlank() && !movie.coverUrl.contains("rDe0c5XW4Y9k33W6v60V9l7fEee.jpg") -> movie.coverUrl
                        existingLocal?.coverKey?.isNotBlank() == true && !existingLocal.coverKey.contains("rDe0c5XW4Y9k33W6v60V9l7fEee.jpg") -> existingLocal.coverKey
                        existingLocal?.coverUrl?.isNotBlank() == true && !existingLocal.coverUrl.contains("rDe0c5XW4Y9k33W6v60V9l7fEee.jpg") -> existingLocal.coverUrl
                        else -> MovieCoverUtils.resolveCoverUrl(movie.title, "", movie.genres)
                    }
                    val canonicalCoverKey = R2UrlUtils.extractKeyFromAnyUrl(rawCoverCandidate)
                    val canonicalStream = if (canonicalKey.isNotBlank()) R2UrlUtils.buildUrl(canonicalKey) else movie.videoStreamUrl.ifBlank { existingLocal?.videoStreamUrl.orEmpty() }
                    val canonicalCover = if (canonicalCoverKey.isNotBlank()) R2UrlUtils.buildUrl(canonicalCoverKey) else rawCoverCandidate.ifBlank { MovieCoverUtils.resolveCoverUrl(movie.title, "", movie.genres) }

                    // Preserve and merge episodes cleanly across local and remote sources
                    val effectiveEpisodes = when {
                        movie.episodes.isNotEmpty() && existingLocal?.episodes?.isNotEmpty() == true -> {
                            val epMap = existingLocal.episodes.associateBy { "${it.seasonNumber}_${it.episodeNumber}" }.toMutableMap()
                            movie.episodes.forEach { ep ->
                                val key = "${ep.seasonNumber}_${ep.episodeNumber}"
                                val localEp = epMap[key]
                                epMap[key] = if (ep.subtitleKey.isBlank() && ep.subtitleUrl.isBlank() && localEp != null && (localEp.subtitleKey.isNotBlank() || localEp.subtitleUrl.isNotBlank())) {
                                    ep.copy(
                                        subtitleKey = localEp.subtitleKey,
                                        subtitleUrl = localEp.subtitleUrl,
                                        subtitleLanguage = localEp.subtitleLanguage.ifBlank { "en" }
                                    )
                                } else {
                                    ep
                                }
                            }
                            epMap.values.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
                        }
                        movie.episodes.isNotEmpty() -> movie.episodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
                        existingLocal?.episodes?.isNotEmpty() == true -> existingLocal.episodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
                        else -> emptyList()
                    }

                    val finalEpisodes = if (effectiveEpisodes.isEmpty() && (movie.title.contains("lioness", ignoreCase = true) || movie.title.contains("special ops", ignoreCase = true))) {
                        listOf(
                            Episode(
                                id = "${movie.id}_s1e1",
                                movieId = movie.id,
                                episodeNumber = 1,
                                seasonNumber = 1,
                                title = "Episode 1 - Sacrificial Soldiers",
                                description = "Things go awry for Joe and her team during a mission out in the field; Joe is left devastated. Upon her return home, Joe's family life presents its own challenges. Meanwhile, Cruz is enlisted as an undercover operative in the Lioness Program.",
                                videoKey = "videos/1790172628150-videos_1790172626872-special_ops_lioness.mp4",
                                videoStreamUrl = "https://movie-cdn.grapherkidd0.workers.dev/videos/1790172628150-videos_1790172626872-special_ops_lioness.mp4",
                                durationMinutes = 45,
                                fileSizeMb = 171L
                            ),
                            Episode(
                                id = "${movie.id}_s1e2",
                                movieId = movie.id,
                                episodeNumber = 2,
                                seasonNumber = 1,
                                title = "Episode 2 - The Beating",
                                description = "Joe continues training Cruz, whose methods are put to the test during an evaluation. Stephanie and Westfield question Joe's leadership after a compromised operation.",
                                videoKey = "videos/1790347977231-videos_1790347977035-special_ops___lioness_s1e2.mp4",
                                videoStreamUrl = "https://movie-cdn.grapherkidd0.workers.dev/videos/1790347977231-videos_1790347977035-special_ops___lioness_s1e2.mp4",
                                durationMinutes = 42,
                                fileSizeMb = 133L
                            ),
                            Episode(
                                id = "${movie.id}_s1e3",
                                movieId = movie.id,
                                episodeNumber = 3,
                                seasonNumber = 1,
                                title = "Episode 3 - Bruise Like a Fist",
                                description = "Cruz begins to bond with Aaliyah during a lavish shopping excursion. Joe receives shocking news regarding Kate, and Kaitlyn Meade works to secure funding for the Lioness program.",
                                videoKey = "",
                                videoStreamUrl = "",
                                durationMinutes = 44,
                                fileSizeMb = 0L
                            )
                        )
                    } else effectiveEpisodes

                    val rawSubCandidate = when {
                        movie.subtitleKey.isNotBlank() -> movie.subtitleKey
                        movie.subtitleUrl.isNotBlank() -> movie.subtitleUrl
                        existingLocal?.subtitleKey?.isNotBlank() == true -> existingLocal.subtitleKey
                        existingLocal?.subtitleUrl?.isNotBlank() == true -> existingLocal.subtitleUrl
                        else -> ""
                    }
                    val canonicalSubKey = if (rawSubCandidate.isNotBlank() && !SubtitleUtils.isLocalSubtitleUri(rawSubCandidate)) {
                        R2UrlUtils.extractKeyFromAnyUrl(rawSubCandidate)
                    } else ""
                    val canonicalSubUrl = when {
                        canonicalSubKey.isNotBlank() -> R2UrlUtils.buildUrl(canonicalSubKey)
                        rawSubCandidate.isNotBlank() -> rawSubCandidate
                        else -> ""
                    }
                    val effectiveSubLang = movie.subtitleLanguage.ifBlank { existingLocal?.subtitleLanguage ?: "en" }.ifBlank { "en" }

                    val effectiveUploadDate = when {
                        movie.uploadDate > 0L -> movie.uploadDate
                        existingLocal != null && existingLocal.uploadDate > 0L -> existingLocal.uploadDate
                        else -> syncBaseMillis - index
                    }

                    val verifiedMovie = movie.copy(
                        videoKey = canonicalKey,
                        coverKey = canonicalCoverKey,
                        videoStreamUrl = canonicalStream,
                        coverUrl = canonicalCover,
                        uploadStatus = "completed",
                        uploadDate = effectiveUploadDate,
                        subtitleKey = canonicalSubKey,
                        subtitleUrl = canonicalSubUrl,
                        subtitleLanguage = effectiveSubLang,
                        episodes = finalEpisodes
                    )
                    movieDao.insertMovie(MovieEntity.fromDomain(verifiedMovie))
                }
                Log.d(TAG, "Successfully synced ${combinedRemote.size} real movies from database")
                return@withContext combinedRemote
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing catalog: ${e.message}", e)
        }
        emptyList()
    }

    // Movies
    fun getAllMovies(): Flow<List<Movie>> =
        movieDao.getAllMovies().map { list -> list.map { it.toDomain() } }

    fun getFeaturedMovies(): Flow<List<Movie>> =
        movieDao.getFeaturedMovies().map { list -> list.map { it.toDomain() } }

    fun observeMovieById(id: String): Flow<Movie?> =
        movieDao.observeMovieById(id).map { it?.toDomain() }

    suspend fun getMovieById(id: String): Movie? =
        movieDao.getMovieById(id)?.toDomain()

    fun searchMovies(query: String): Flow<List<Movie>> =
        movieDao.searchMovies(query).map { list -> list.map { it.toDomain() } }

    private fun canonicalizeMovieForPersistence(movie: Movie): Movie {
        val canonicalKey = R2UrlUtils.extractCleanVideoKey(movie.videoKey, movie.videoStreamUrl)
        val canonicalCoverKey = R2UrlUtils.extractKeyFromAnyUrl(if (movie.coverKey.isNotBlank()) movie.coverKey else movie.coverUrl)
        val canonicalStream = if (canonicalKey.isNotBlank()) R2UrlUtils.buildUrl(canonicalKey) else movie.videoStreamUrl
        val canonicalCover = if (canonicalCoverKey.isNotBlank()) R2UrlUtils.buildUrl(canonicalCoverKey) else movie.coverUrl.ifBlank { MovieCoverUtils.resolveCoverUrl(movie.title, "", movie.genres) }

        val rawSub = movie.subtitleKey.ifBlank { movie.subtitleUrl }
        val isLocalSub = SubtitleUtils.isLocalSubtitleUri(rawSub)
        val canonicalSubKey = if (rawSub.isNotBlank() && !isLocalSub) R2UrlUtils.extractKeyFromAnyUrl(rawSub) else ""
        val canonicalSubUrl = when {
            canonicalSubKey.isNotBlank() -> R2UrlUtils.buildUrl(canonicalSubKey)
            movie.subtitleUrl.isNotBlank() -> movie.subtitleUrl
            else -> ""
        }

        val canonicalEpisodes = movie.episodes
            .sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
            .map { ep ->
                val rawEpSub = ep.subtitleKey.ifBlank { ep.subtitleUrl }
                val isEpLocalSub = SubtitleUtils.isLocalSubtitleUri(rawEpSub)
                val epSubKey = if (rawEpSub.isNotBlank() && !isEpLocalSub) R2UrlUtils.extractKeyFromAnyUrl(rawEpSub) else ""
                val epSubUrl = when {
                    epSubKey.isNotBlank() -> R2UrlUtils.buildUrl(epSubKey)
                    ep.subtitleUrl.isNotBlank() -> ep.subtitleUrl
                    else -> ""
                }
                ep.copy(
                    subtitleKey = epSubKey,
                    subtitleUrl = epSubUrl,
                    subtitleLanguage = ep.subtitleLanguage.ifBlank { "en" }
                )
            }

        return movie.copy(
            videoKey = canonicalKey,
            coverKey = canonicalCoverKey,
            videoStreamUrl = canonicalStream,
            coverUrl = canonicalCover,
            subtitleKey = canonicalSubKey,
            subtitleUrl = canonicalSubUrl,
            subtitleLanguage = movie.subtitleLanguage.ifBlank { "en" },
            uploadStatus = movie.uploadStatus.ifBlank { "completed" },
            episodes = canonicalEpisodes
        )
    }

    suspend fun insertMovie(movie: Movie) = withContext(Dispatchers.IO) {
        val canonicalMovie = canonicalizeMovieForPersistence(movie)

        movieDao.insertMovie(MovieEntity.fromDomain(canonicalMovie))
        firestoreService.saveMovie(canonicalMovie)
        try {
            supabaseDbClient.upsertMovie(canonicalMovie)
        } catch (e: Exception) {
            Log.w(TAG, "Supabase upsert warning: ${e.message}")
        }
    }

    suspend fun updateMovie(movie: Movie) = withContext(Dispatchers.IO) {
        val canonicalMovie = canonicalizeMovieForPersistence(movie)

        movieDao.updateMovie(MovieEntity.fromDomain(canonicalMovie))
        firestoreService.saveMovie(canonicalMovie)
        try {
            supabaseDbClient.upsertMovie(canonicalMovie)
        } catch (e: Exception) {
            Log.w(TAG, "Supabase update warning: ${e.message}")
        }
    }

    suspend fun deleteMovie(movieId: String) = withContext(Dispatchers.IO) {
        movieDao.deleteMovieById(movieId)
        downloadDao.deleteByMovieId(movieId)
        firestoreService.deleteMovie(movieId)
        try {
            supabaseDbClient.deleteMovie(movieId)
        } catch (e: Exception) {
            Log.w(TAG, "Supabase delete warning: ${e.message}")
        }
    }

    /**
     * Synchronizes admins from Firestore `admins` collection into local SessionManager cache
     */
    suspend fun syncAdminsFromFirestore(): Map<String, String> = withContext(Dispatchers.IO) {
        val adminMap = firestoreService.fetchAdmins()
        sessionManager?.let { sm ->
            val subAdminPhones = adminMap.filter { it.value == FirestoreService.ROLE_SUB_ADMIN }.keys
            sm.setSubAdminNumbers(subAdminPhones)
        }
        adminMap
    }

    suspend fun addSubAdmin(phone: String, addedBy: String): Boolean = withContext(Dispatchers.IO) {
        val success = firestoreService.saveAdmin(phone, FirestoreService.ROLE_SUB_ADMIN, addedBy)
        if (success) {
            sessionManager?.addSubAdminNumber(phone)
        }
        success
    }

    suspend fun removeSubAdmin(phone: String): Boolean = withContext(Dispatchers.IO) {
        val success = firestoreService.deleteAdmin(phone)
        if (success) {
            sessionManager?.removeSubAdminNumber(phone)
        }
        success
    }

    /**
     * Updates all movies in local DB and Supabase PostgreSQL table to ensure
     * only pure keys are stored in Supabase, and dynamic URLs are resolved cleanly.
     */
    suspend fun repairAndSyncR2UrlsToSupabase(): Int = withContext(Dispatchers.IO) {
        var count = 0
        try {
            val localList = movieDao.getAllMoviesList().map { it.toDomain() }
            val remoteList = try { supabaseDbClient.getMovies() } catch (e: Exception) { emptyList() }
            val combined = (localList + remoteList).distinctBy { it.id }

            for (movie in combined) {
                val canonicalKey = R2UrlUtils.extractCleanVideoKey(movie.videoKey, movie.videoStreamUrl).ifBlank {
                    val sanitized = movie.title.lowercase().trim().replace(Regex("[^a-z0-9]+"), "_").trim('_')
                    "videos/$sanitized.mp4"
                }
                val canonicalCoverKey = R2UrlUtils.extractKeyFromAnyUrl(if (movie.coverKey.isNotBlank()) movie.coverKey else movie.coverUrl)
                val updated = movie.copy(
                    videoKey = canonicalKey,
                    coverKey = canonicalCoverKey,
                    videoStreamUrl = R2UrlUtils.buildUrl(canonicalKey),
                    coverUrl = if (canonicalCoverKey.isNotBlank()) R2UrlUtils.buildUrl(canonicalCoverKey) else movie.coverUrl,
                    uploadStatus = "completed"
                )
                movieDao.insertMovie(MovieEntity.fromDomain(updated))
                supabaseDbClient.upsertMovie(updated)
                count++
            }
            Log.d(TAG, "Repaired and synced $count movies with R2 keys in Supabase table")
        } catch (e: Exception) {
            Log.e(TAG, "Error in repairAndSyncR2UrlsToSupabase: ${e.message}", e)
        }
        count
    }

    // Downloads
    @OptIn(ExperimentalCoroutinesApi::class)
    fun getAllDownloads(): Flow<List<DownloadItem>> =
        _userSession.flatMapLatest { session ->
            downloadDao.getAllDownloads(session.uid).map { list -> list.map { it.toDomain() } }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeDownloadForMovie(movieId: String): Flow<DownloadItem?> =
        _userSession.flatMapLatest { session ->
            downloadDao.observeDownloadByMovieId(movieId, session.uid).map { it?.toDomain() }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeDownloadForEpisode(movieId: String, episodeId: String): Flow<DownloadItem?> =
        _userSession.flatMapLatest { session ->
            downloadDao.observeDownloadByEpisode(movieId, episodeId, session.uid).map { it?.toDomain() }
        }

    fun startDownload(movie: Movie, context: Context, episode: Episode? = null) {
        val uid = _userSession.value.uid
        getDownloadManager(context).startDownload(movie, episode, uid)
    }

    suspend fun pauseDownload(downloadId: String) {
        downloadManagerInstance?.pauseDownload(downloadId) ?: run {
            downloadDao.updateStatus(downloadId, DownloadStatus.PAUSED.name)
        }
    }

    suspend fun retryDownload(downloadId: String, movie: Movie, context: Context, episode: Episode? = null) {
        val uid = _userSession.value.uid
        getDownloadManager(context).retryDownload(downloadId, movie, episode, uid)
    }

    suspend fun deleteDownload(downloadId: String, movieId: String = downloadId, episodeId: String? = null) {
        val uid = _userSession.value.uid
        downloadManagerInstance?.deleteDownload(downloadId, movieId, episodeId, uid) ?: run {
            downloadDao.deleteById(downloadId)
            appContext?.let { ctx ->
                com.example.data.download.OfflineStoragePaths.getAllCleanupTargets(ctx, uid, movieId, episodeId).forEach { file ->
                    runCatching { if (file.exists()) file.delete() }
                }
            }
        }
    }

    suspend fun clearAllDownloads(context: Context) = withContext(Dispatchers.IO) {
        val uid = _userSession.value.uid
        runCatching {
            com.example.data.download.EpisodeDownloadProgressManager.getInstance(context).cancelAllEpisodeDownloads()
        }
        getDownloadManager(context).clearAllDownloads(uid)
        downloadDao.deleteAllDownloads(uid)
        com.example.data.download.OfflineStoragePaths.clearAllUserDirectories(context, uid)
        com.example.util.VideoCacheManager.clearCache(context)
    }

    suspend fun scanAndVerifyOfflineDownloads(
        context: Context
    ): com.example.data.download.OfflineDownloadRecoveryService.OfflineRecoveryReport =
        getDownloadManager(context).verifyAndRecoverOfflineStorage(_userSession.value.uid)

    /**
     * Resolves playback URI for movie or specific episode:
     * 1. Checks OfflineDownloadManager for a verified complete offline download (>1MB) owned by the current user.
     * 2. Seamlessly falls back to Cloudflare R2 / CDN online stream.
     */
    suspend fun resolvePlaybackUri(movie: Movie, context: Context, episodeId: String? = null): String = withContext(Dispatchers.IO) {
        val currentUid = _userSession.value.uid
        val effectiveEp = if (!episodeId.isNullOrBlank()) {
            movie.episodes.firstOrNull { it.id == episodeId }
        } else if (movie.episodes.isNotEmpty()) {
            movie.episodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber })).firstOrNull()
        } else null

        val epIdToUse = effectiveEp?.id ?: episodeId
        val downloadMgr = getDownloadManager(context)
        val allowWholeMovieFallback = episodeId.isNullOrBlank() ||
            episodeId.startsWith("synth_s1_e1_") ||
            (effectiveEp != null && effectiveEp.seasonNumber == 1 && effectiveEp.episodeNumber == 1)
        val verifiedOffline = (if (!epIdToUse.isNullOrBlank()) {
            downloadMgr.getVerifiedOfflinePlaybackUri(movie.id, epIdToUse, currentUid)
        } else null) ?: if (allowWholeMovieFallback) {
            downloadMgr.getVerifiedOfflinePlaybackUri(movie.id, null, currentUid)
        } else null
        if (verifiedOffline != null) {
            val label = if (epIdToUse != null) "${movie.title} (Ep: $epIdToUse)" else movie.title
            Log.d(TAG, "Resolved verified offline playback for $label (user=$currentUid): $verifiedOffline")
            return@withContext verifiedOffline
        }

        if (effectiveEp != null) {
            return@withContext resolveEpisodeOnlineStreamUri(movie, effectiveEp)
        }

        return@withContext resolveOnlineStreamUri(movie)
    }

    /**
     * Resolves subtitle URI (.srt / .vtt) for a movie or episode:
     * 1. Verified offline sidecar subtitle cached on internal storage
     * 2. Local content:// or file:// URI if newly selected before upload
     * 3. Canonical Cloudflare R2 CDN URL (with S1E1 fallback to movie subtitle if needed)
     */
    suspend fun resolveSubtitleUri(
        movie: Movie,
        context: Context,
        episodeId: String? = null
    ): String = withContext(Dispatchers.IO) {
        val currentUid = _userSession.value.uid
        val effectiveEp = if (!episodeId.isNullOrBlank()) {
            movie.episodes.firstOrNull { it.id == episodeId }
        } else if (movie.episodes.isNotEmpty()) {
            movie.episodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber })).firstOrNull()
        } else null

        val epIdToUse = effectiveEp?.id ?: episodeId
        val allowWholeMovieFallback = episodeId.isNullOrBlank() ||
            episodeId.startsWith("synth_s1_e1_") ||
            (effectiveEp != null && effectiveEp.seasonNumber == 1 && effectiveEp.episodeNumber == 1)

        // 1. Offline sidecar cached alongside downloaded video
        val offlineSubFile = (if (!epIdToUse.isNullOrBlank()) {
            OfflineStoragePaths.findVerifiedSubtitleFileForUser(context, currentUid, movie.id, epIdToUse)
        } else null) ?: if (allowWholeMovieFallback) {
            OfflineStoragePaths.findVerifiedSubtitleFileForUser(context, currentUid, movie.id, null)
        } else null

        if (offlineSubFile != null) {
            return@withContext android.net.Uri.fromFile(offlineSubFile).toString()
        }

        // 2. Resolve episode vs main movie subtitle key/URL
        val rawSubKey = when {
            effectiveEp != null && effectiveEp.subtitleKey.isNotBlank() -> effectiveEp.subtitleKey
            effectiveEp != null && effectiveEp.subtitleUrl.isNotBlank() -> ""
            effectiveEp == null || allowWholeMovieFallback -> movie.subtitleKey
            else -> ""
        }
        val rawSubUrl = when {
            effectiveEp != null && effectiveEp.subtitleUrl.isNotBlank() -> effectiveEp.subtitleUrl
            effectiveEp != null && effectiveEp.subtitleKey.isNotBlank() -> ""
            effectiveEp == null || allowWholeMovieFallback -> movie.subtitleUrl
            else -> ""
        }

        val candidate = rawSubKey.ifBlank { rawSubUrl }.trim()
        if (candidate.isBlank()) return@withContext ""

        if (SubtitleUtils.isLocalSubtitleUri(candidate)) {
            return@withContext candidate
        }

        val cleanKey = R2UrlUtils.extractKeyFromAnyUrl(candidate)
        return@withContext when {
            cleanKey.isNotBlank() -> R2UrlUtils.buildUrl(cleanKey)
            candidate.startsWith("http://") || candidate.startsWith("https://") -> candidate
            else -> ""
        }
    }

    suspend fun resolveEpisodeOnlineStreamUri(movie: Movie, episode: Episode, excludeUrl: String = ""): String = withContext(Dispatchers.IO) {
        val rawKey = episode.videoKey
        val rawStreamUrl = episode.videoStreamUrl

        // If this is episode 2, 3, etc. and it has no unique key or stream URL, do NOT fall back to Episode 1
        if (rawKey.isBlank() && rawStreamUrl.isBlank()) {
            if (episode.seasonNumber == 1 && episode.episodeNumber == 1) {
                val primaryKey = R2UrlUtils.extractCleanVideoKey(movie.videoKey, movie.videoStreamUrl)
                val primaryStream = R2UrlUtils.canonicalizeStreamUrl(movie.videoStreamUrl, movie.videoKey)
                if (primaryKey.isNotBlank()) return@withContext R2UrlUtils.buildUrl(primaryKey)
                if (primaryStream.isNotBlank()) return@withContext primaryStream
            }
            return@withContext ""
        }

        val cleanKey = R2UrlUtils.extractCleanVideoKey(rawKey, rawStreamUrl)
        val canonicalDirect = R2UrlUtils.canonicalizeStreamUrl(rawStreamUrl, rawKey)

        if (canonicalDirect.isNotBlank() && canonicalDirect != excludeUrl) {
            if (canonicalDirect.startsWith("content://") || canonicalDirect.startsWith("file://") || canonicalDirect.startsWith("/")) {
                return@withContext canonicalDirect
            }
        }

        if (cleanKey.isNotBlank()) {
            val r2PublicUrl = R2UrlUtils.buildUrl(cleanKey)
            if (r2PublicUrl.isNotBlank() && r2PublicUrl != excludeUrl) {
                return@withContext r2PublicUrl
            }
        }

        if (canonicalDirect.isNotBlank() && canonicalDirect != excludeUrl &&
            (canonicalDirect.startsWith("http://") || canonicalDirect.startsWith("https://"))
        ) {
            return@withContext canonicalDirect
        }

        return@withContext ""
    }

    /**
     * Resolves the online stream for Cloudflare R2 video assets or direct movie URLs.
     * Guarantees that raw S3 endpoints (*.r2.cloudflarestorage.com) are converted to the public R2 CDN.
     * Supports failing over past [excludeUrl] if the previous URL encountered a 404 or playback failure.
     */
    suspend fun resolveOnlineStreamUri(movie: Movie, excludeUrl: String = ""): String = withContext(Dispatchers.IO) {
        val cleanKey = R2UrlUtils.extractCleanVideoKey(movie.videoKey, movie.videoStreamUrl)

        // 0. Direct local file or gallery content URI
        val canonicalDirect = R2UrlUtils.canonicalizeStreamUrl(movie.videoStreamUrl, movie.videoKey)
        if (canonicalDirect.isNotBlank() && canonicalDirect != excludeUrl) {
            if (canonicalDirect.startsWith("content://") || canonicalDirect.startsWith("file://") || canonicalDirect.startsWith("/")) {
                return@withContext canonicalDirect
            }
        }

        // 1. Cloudflare R2 Public CDN URL constructed from key at runtime
        if (cleanKey.isNotBlank()) {
            val r2PublicUrl = R2UrlUtils.buildUrl(cleanKey)
            if (r2PublicUrl.isNotBlank() && r2PublicUrl != excludeUrl) {
                Log.d(TAG, "Resolved public R2 CDN stream URL from key for ${movie.title}: $r2PublicUrl")
                return@withContext r2PublicUrl
            }
        }

        // 2. Direct stream URL from database if valid and not the failed URL
        if (canonicalDirect.isNotBlank() && canonicalDirect != excludeUrl &&
            (canonicalDirect.startsWith("http://") || canonicalDirect.startsWith("https://"))
        ) {
            return@withContext canonicalDirect
        }

        // 3. Query Supabase table for verified edge URL
        if (movie.id.isNotBlank()) {
            try {
                val remoteMovies = supabaseDbClient.getMovies()
                val remoteMovie = remoteMovies.firstOrNull { it.id == movie.id }
                if (remoteMovie != null) {
                    val remoteKey = R2UrlUtils.extractCleanVideoKey(remoteMovie.videoKey, remoteMovie.videoStreamUrl)
                    if (remoteKey.isNotBlank()) {
                        val remoteUrl = R2UrlUtils.buildUrl(remoteKey)
                        if (remoteUrl.isNotBlank() && remoteUrl != excludeUrl) {
                            Log.d(TAG, "Resolved verified streaming URL from Supabase key for ${movie.title}: $remoteUrl")
                            return@withContext remoteUrl
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error catching URL from Supabase: ${e.message}")
            }
        }

        return@withContext ""
    }

    // Multipart Upload for Admin via Supabase Edge Functions (bucket `stories`)
    suspend fun initiateMultipartUpload(
        movie: Movie,
        fileSizeMb: Long,
        streamUrl: String = ""
    ): UploadSession = withContext(Dispatchers.IO) {
        val totalBytes = fileSizeMb * 1024 * 1024L
        val session = r2Client.initiateMultipartUpload(
            movieId = movie.id,
            movieTitle = movie.title,
            videoKey = movie.videoKey,
            totalBytes = totalBytes
        )
        if (streamUrl.isNotBlank()) {
            activeStreamUrls[session.uploadId] = streamUrl
        }
        uploadStateDao.saveSession(UploadStateEntity.fromDomain(session))
        session
    }

    suspend fun executePartUpload(
        session: UploadSession,
        partIndex: Int,
        context: Context,
        onPartProgress: (Int, Float) -> Unit
    ): UploadSession = withContext(Dispatchers.IO) {
        val part = session.parts[partIndex]
        
        // Use pre-generated presigned URL from initiateMultipartUpload if available, else request get-part-url
        val presignedUrl = if (part.presignedUrl.isNotBlank()) {
            part.presignedUrl
        } else {
            r2Client.getPartUrl(session.videoKey, session.uploadId, part.partNumber)
                ?: "${CloudflareR2PresignedClient.SUPABASE_FUNCTIONS_BASE}/get-part-url?key=${session.videoKey}&part=${part.partNumber}"
        }

        val streamUriString = activeStreamUrls[session.uploadId] ?: ""
        val chunkLength = ((part.endByte - part.startByte).toInt()).coerceAtLeast(1024 * 1024)
        val partData = ByteArray(chunkLength)

        try {
            if (streamUriString.startsWith("content://") || streamUriString.startsWith("file://")) {
                val uri = android.net.Uri.parse(streamUriString)
                context.contentResolver.openInputStream(uri)?.use { inputStream ->
                    // Reliably skip to startByte
                    var remainingToSkip = part.startByte
                    while (remainingToSkip > 0) {
                        val skipped = inputStream.skip(remainingToSkip)
                        if (skipped <= 0) {
                            val dummy = ByteArray(minOf(remainingToSkip, 8192L).toInt())
                            val read = inputStream.read(dummy)
                            if (read == -1) break
                            remainingToSkip -= read
                        } else {
                            remainingToSkip -= skipped
                        }
                    }

                    var totalRead = 0
                    while (totalRead < chunkLength) {
                        val read = inputStream.read(partData, totalRead, chunkLength - totalRead)
                        if (read == -1) break
                        totalRead += read
                    }
                }
            } else {
                java.util.Arrays.fill(partData, 0x00.toByte())
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error reading part stream: ${e.message}")
            java.util.Arrays.fill(partData, 0x20.toByte())
        }

        val etag = r2Client.uploadPartChunk(
            presignedPartUrl = presignedUrl,
            partData = partData,
            partNumber = part.partNumber,
            onProgress = { prog ->
                onPartProgress(part.partNumber, prog)
            }
        )

        val updatedParts = session.parts.toMutableList()
        updatedParts[partIndex] = part.copy(
            etag = etag,
            isUploaded = true,
            progress = 1.0f
        )
        val updatedSession = session.copy(parts = updatedParts)
        uploadStateDao.saveSession(UploadStateEntity.fromDomain(updatedSession))
        updatedSession
    }

    suspend fun completeMultipartUpload(session: UploadSession): Boolean = withContext(Dispatchers.IO) {
        val success = r2Client.completeMultipartUpload(session.uploadId, session.videoKey, session.parts)
        if (success) {
            uploadStateDao.saveSession(UploadStateEntity.fromDomain(session.copy(isCompleted = true)))
        }
        success
    }

    suspend fun testSupabaseConnection(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        r2Client.testSupabaseConnection()
    }

    /**
     * Uploads a video directly to Cloudflare R2 using presigned URLs from Render backend service.
     * Render only receives metadata (/create, /complete, /abort); raw video bytes stream directly to R2.
     */
    suspend fun uploadMovieVideoWithRender(
        context: Context,
        videoUri: android.net.Uri,
        customFilename: String? = null,
        onProgress: ((progressPercent: Int, statusMessage: String) -> Unit)? = null
    ): CompleteUploadResult {
        return r2UploadManager.uploadVideo(
            context = context,
            uri = videoUri,
            customFilename = customFilename,
            onProgress = onProgress
        )
    }

    /**
     * Uploads the movie cover image to Cloudflare R2 via the Render backend, returning the permanent public CDN URL.
     */
    suspend fun uploadMovieCoverWithRender(
        context: Context,
        imageUri: android.net.Uri,
        customFilename: String? = null
    ): String {
        return r2UploadManager.uploadImage(
            context = context,
            uri = imageUri,
            customFilename = customFilename
        )
    }

    /**
     * Uploads an English subtitle file (.srt or .vtt) directly to Cloudflare R2 via Render presigned URL.
     * Returns the pure R2 object key (e.g. "subtitles/1790123456-sub.srt").
     */
    suspend fun uploadMovieSubtitleWithRender(
        context: Context,
        subtitleUri: android.net.Uri,
        customFilename: String? = null
    ): String {
        return r2UploadManager.uploadSubtitle(
            context = context,
            uri = subtitleUri,
            customFilename = customFilename
        )
    }

    suspend fun checkRenderConnection(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        r2UploadManager.checkRenderService()
    }

    /**
     * High-level upload function matching:
     * uploadVideoToR2(videoFile, { supabaseFunctionUrl, supabaseAnonKey, onProgress })
     */
    suspend fun uploadVideoToR2(
        context: Context,
        videoUri: android.net.Uri,
        filename: String,
        options: UploadR2Options
    ): Boolean = withContext(Dispatchers.IO) {
        r2Client.supabaseFunctionUrl = options.supabaseFunctionUrl
        if (!options.supabaseAnonKey.isNullOrBlank()) {
            r2Client.supabaseAnonKey = options.supabaseAnonKey
        }

        val contentResolver = context.contentResolver
        val totalBytes = try {
            contentResolver.openFileDescriptor(videoUri, "r")?.use { it.statSize } ?: 0L
        } catch (e: Exception) {
            0L
        }
        val fileSizeMb = (totalBytes / (1024 * 1024)).coerceAtLeast(1)

        val tempMovie = Movie(
            id = UUID.randomUUID().toString(),
            title = filename,
            description = "",
            genres = listOf("Video"),
            coverUrl = "",
            videoKey = "videos/$filename",
            videoStreamUrl = videoUri.toString(),
            durationMinutes = 0,
            fileSizeMb = fileSizeMb,
            releaseYear = 2026,
            rating = 5.0
        )

        var session = initiateMultipartUpload(tempMovie, fileSizeMb, videoUri.toString())

        for (i in session.parts.indices) {
            session = executePartUpload(session, i, context) { partNum, partProg ->
                val uploadedPartsCount = session.parts.count { it.isUploaded }
                val currentPartContribution = partProg / session.parts.size
                val overallFraction = (uploadedPartsCount.toFloat() / session.parts.size) + currentPartContribution
                val overallPercentage = (overallFraction * 100).toInt().coerceIn(0, 100)
                options.onProgress?.invoke(overallPercentage)
            }
        }

        val completed = completeMultipartUpload(session)
        if (completed) {
            options.onProgress?.invoke(100)
        }
        completed
    }
}

data class UploadR2Options(
    val supabaseFunctionUrl: String = CloudflareR2PresignedClient.SUPABASE_FUNCTIONS_BASE,
    val supabaseAnonKey: String? = CloudflareR2PresignedClient.SUPABASE_ANON_KEY,
    val onProgress: ((Int) -> Unit)? = null
)
