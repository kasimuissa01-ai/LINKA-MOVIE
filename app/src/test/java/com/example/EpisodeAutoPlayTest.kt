package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.download.OfflineDownloadManager
import com.example.data.download.OfflineStoragePaths
import com.example.data.local.DownloadEntity
import com.example.data.local.MovieRoomDatabase
import com.example.data.remote.CloudflareR2PresignedClient
import com.example.domain.model.DownloadItem
import com.example.domain.model.DownloadStatus
import com.example.domain.model.Episode
import com.example.domain.model.Movie
import com.example.util.EpisodePlaybackUtils
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.RandomAccessFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EpisodeAutoPlayTest {

    private lateinit var context: Context
    private lateinit var database: MovieRoomDatabase
    private lateinit var downloadManager: OfflineDownloadManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MovieRoomDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        downloadManager = OfflineDownloadManager(
            downloadDao = database.downloadDao(),
            r2Client = CloudflareR2PresignedClient(),
            context = context,
            userIdProvider = { "user_alpha" }
        )
    }

    @After
    fun teardown() {
        database.close()
        File(context.filesDir, "offline_downloads").deleteRecursively()
        File(context.filesDir, "users").deleteRecursively()
    }

    private fun writeValidVideoFile(file: File, bytes: Long = 2L * 1024L * 1024L) {
        file.parentFile?.mkdirs()
        RandomAccessFile(file, "rw").use { it.setLength(bytes) }
    }

    private fun buildSampleSeries(includeEp1: Boolean = true): Movie {
        val eps = mutableListOf(
            Episode(
                id = "ep_s2_e1",
                movieId = "series_1",
                episodeNumber = 1,
                seasonNumber = 2,
                title = "New Dawn",
                videoStreamUrl = "https://cdn.example.com/s2e1.mp4"
            ),
            Episode(
                id = "ep_s1_e2",
                movieId = "series_1",
                episodeNumber = 2,
                seasonNumber = 1,
                title = "The Fallout",
                videoStreamUrl = "https://cdn.example.com/s1e2.mp4"
            )
        )
        if (includeEp1) {
            eps.add(
                Episode(
                    id = "ep_s1_e1",
                    movieId = "series_1",
                    episodeNumber = 1,
                    seasonNumber = 1,
                    title = "Pilot",
                    videoStreamUrl = "https://cdn.example.com/s1e1.mp4"
                )
            )
        }
        return Movie(
            id = "series_1",
            title = "Chronicle",
            description = "Sci-fi anthology series",
            genres = listOf("Sci-Fi"),
            videoStreamUrl = "https://cdn.example.com/s1e1.mp4",
            episodes = eps
        )
    }

    @Test
    fun `resolveNextEpisode sorts deterministically across seasons and stops at series finale`() {
        val series = buildSampleSeries(includeEp1 = true)
        val sorted = EpisodePlaybackUtils.buildSortedEpisodes(series)
        assertEquals(listOf("ep_s1_e1", "ep_s1_e2", "ep_s2_e1"), sorted.map { it.id })

        // Ep 1 -> Ep 2
        val afterEp1 = EpisodePlaybackUtils.resolveNextEpisode(series, "ep_s1_e1")
        assertEquals("ep_s1_e2", afterEp1?.id)

        // Whole-movie Ep 1 fallback (null episodeId) -> Ep 2
        val afterNullEp1 = EpisodePlaybackUtils.resolveNextEpisode(series, null)
        assertEquals("ep_s1_e2", afterNullEp1?.id)

        // Cross-season boundary: S1E2 -> S2E1
        val afterS1Finale = EpisodePlaybackUtils.resolveNextEpisode(series, "ep_s1_e2")
        assertEquals("ep_s2_e1", afterS1Finale?.id)

        // Series finale returns null (never loops back to S1E1)
        val afterFinale = EpisodePlaybackUtils.resolveNextEpisode(series, "ep_s2_e1")
        assertNull(afterFinale)
    }

    @Test
    fun `buildSortedEpisodes synthesizes S1E1 when omitted and resolves S1E2 cleanly`() {
        val series = buildSampleSeries(includeEp1 = false)
        val sorted = EpisodePlaybackUtils.buildSortedEpisodes(series)
        assertEquals(listOf("synth_s1_e1_series_1", "ep_s1_e2", "ep_s2_e1"), sorted.map { it.id })

        val nextAfterSynth = EpisodePlaybackUtils.resolveNextEpisode(series, "synth_s1_e1_series_1")
        assertEquals("ep_s1_e2", nextAfterSynth?.id)
    }

    @Test
    fun `standalone movie returns null next episode`() {
        val singleMovie = Movie(
            id = "film_1",
            title = "Standalone Feature",
            description = "Feature film",
            genres = listOf("Drama"),
            videoStreamUrl = "https://cdn.example.com/film.mp4",
            episodes = emptyList()
        )
        assertNull(EpisodePlaybackUtils.resolveNextEpisode(singleMovie, null))
        assertNull(EpisodePlaybackUtils.resolveNextEpisode(singleMovie, "any"))
    }

    @Test
    fun `auto-advance triggers only when next episode is COMPLETED offline and owned by active user`() = runBlocking {
        val ep2File = OfflineStoragePaths.getPrimaryTargetFile(context, "user_alpha", "series_1", "ep_s1_e2")
        writeValidVideoFile(ep2File)

        database.downloadDao().insertOrUpdate(
            DownloadEntity(
                id = "user_alpha_series_1_ep_ep_s1_e2",
                movieId = "series_1",
                episodeId = "ep_s1_e2",
                movieTitle = "Chronicle - Episode 2",
                coverUrl = "",
                localFilePath = ep2File.absolutePath,
                progress = 1.0f,
                status = DownloadStatus.COMPLETED.name,
                downloadedBytes = ep2File.length(),
                totalBytes = ep2File.length(),
                userId = "user_alpha"
            )
        )

        // Same owner -> verified offline URI returned
        val verifiedForOwner = downloadManager.getVerifiedOfflinePlaybackUri("series_1", "ep_s1_e2", "user_alpha")
        assertNotNull(verifiedForOwner)
        assertTrue(verifiedForOwner!!.contains(ep2File.name))

        // Different account -> strictly denied (never leaks another user's offline file)
        val verifiedForOtherUser = downloadManager.getVerifiedOfflinePlaybackUri("series_1", "ep_s1_e2", "user_beta")
        assertNull(verifiedForOtherUser)

        // Ep 3 (S2E1) not downloaded -> returns null even though online stream URL exists
        val nonDownloaded = downloadManager.getVerifiedOfflinePlaybackUri("series_1", "ep_s2_e1", "user_alpha")
        assertNull(nonDownloaded)
    }

    @Test
    fun `verifyCompletedOfflineEpisodeUri rejects incomplete or corrupt next episodes and enforces account scope`() {
        val validFile = OfflineStoragePaths.getPrimaryTargetFile(context, "user_alpha", "series_1", "ep_s1_e2")
        writeValidVideoFile(validFile, 2L * 1024L * 1024L)

        val tinyFile = OfflineStoragePaths.getPrimaryTargetFile(context, "user_alpha", "series_1", "ep_s2_e1")
        writeValidVideoFile(tinyFile, 512L)

        val downloads = listOf(
            DownloadItem(
                id = "user_alpha_series_1_ep_ep_s1_e2",
                movieId = "series_1",
                episodeId = "ep_s1_e2",
                movieTitle = "The Fallout",
                coverUrl = "",
                localFilePath = validFile.absolutePath,
                progress = 1.0f,
                status = DownloadStatus.COMPLETED,
                downloadedBytes = validFile.length(),
                totalBytes = validFile.length(),
                userId = "user_alpha"
            ),
            DownloadItem(
                id = "user_alpha_series_1_ep_ep_s2_e1",
                movieId = "series_1",
                episodeId = "ep_s2_e1",
                movieTitle = "New Dawn",
                coverUrl = "",
                localFilePath = tinyFile.absolutePath,
                progress = 1.0f,
                status = DownloadStatus.COMPLETED,
                downloadedBytes = tinyFile.length(),
                totalBytes = tinyFile.length(),
                userId = "user_alpha"
            ),
            DownloadItem(
                id = "user_alpha_series_1_ep_ep_s2_e2",
                movieId = "series_1",
                episodeId = "ep_s2_e2",
                movieTitle = "Downloading Ep",
                coverUrl = "",
                localFilePath = validFile.absolutePath,
                progress = 0.7f,
                status = DownloadStatus.DOWNLOADING,
                downloadedBytes = 1024L,
                totalBytes = 2048L,
                userId = "user_alpha"
            )
        )

        // Valid COMPLETED episode passes
        val ok = EpisodePlaybackUtils.verifyCompletedOfflineEpisodeUri(
            context = context,
            downloads = downloads,
            userId = "user_alpha",
            movieId = "series_1",
            episodeId = "ep_s1_e2"
        )
        assertNotNull(ok)

        // Wrong user account fails
        val wrongUser = EpisodePlaybackUtils.verifyCompletedOfflineEpisodeUri(
            context = context,
            downloads = downloads,
            userId = "user_other",
            movieId = "series_1",
            episodeId = "ep_s1_e2"
        )
        assertNull(wrongUser)

        // Corrupt/tiny file (< 1MB) fails
        val corrupt = EpisodePlaybackUtils.verifyCompletedOfflineEpisodeUri(
            context = context,
            downloads = downloads,
            userId = "user_alpha",
            movieId = "series_1",
            episodeId = "ep_s2_e1"
        )
        assertNull(corrupt)

        // Incomplete DOWNLOADING episode fails
        val incomplete = EpisodePlaybackUtils.verifyCompletedOfflineEpisodeUri(
            context = context,
            downloads = downloads,
            userId = "user_alpha",
            movieId = "series_1",
            episodeId = "ep_s2_e2"
        )
        assertNull(incomplete)
    }

    @Test
    fun `banner and missing offline notice messages format cleanly`() {
        val ep = Episode(
            id = "ep_s1_e2",
            movieId = "series_1",
            episodeNumber = 2,
            seasonNumber = 1,
            title = "The Fallout"
        )
        assertEquals("Playing S1E2 • The Fallout • Offline", EpisodePlaybackUtils.formatAutoAdvanceBanner(ep))
        assertEquals("S1E2 (The Fallout) is not downloaded offline", EpisodePlaybackUtils.formatOfflineMissingMessage(ep))
    }
}
