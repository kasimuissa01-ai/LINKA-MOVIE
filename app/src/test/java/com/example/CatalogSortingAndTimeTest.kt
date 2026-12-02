package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.analytics.AdminAnalyticsSummary
import com.example.data.analytics.MovieAnalyticsItem
import com.example.data.local.MovieEntity
import com.example.data.local.MovieRoomDatabase
import com.example.data.local.WatchHistoryManager
import com.example.data.remote.model.SupabaseMovieEntity
import com.example.data.repository.MovieRepository
import com.example.domain.model.Movie
import com.example.presentation.viewmodel.MovieViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CatalogSortingAndTimeTest {

    private lateinit var context: Context
    private lateinit var database: MovieRoomDatabase
    private lateinit var repository: MovieRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MovieRoomDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = MovieRepository(
            movieDao = database.movieDao(),
            downloadDao = database.downloadDao(),
            uploadStateDao = database.uploadStateDao(),
            appContext = context
        )
    }

    @After
    fun teardown() {
        database.close()
    }

    @Test
    fun `durations and playback positions format as H_MM_SS when over 1 hour and MM_SS otherwise`() {
        // 1 hr 34 min 7 sec = 5647 seconds
        assertEquals("1:34:07", WatchHistoryManager.formatTimestamp(5647L * 1000L))
        // 1234 seconds = 20 min 34 sec
        assertEquals("20:34", WatchHistoryManager.formatTimestamp(1234L * 1000L))

        val movieStat = MovieAnalyticsItem(
            movieId = "m1",
            title = "Long Movie",
            coverUrl = "",
            uniqueViewers = 10,
            totalPlays = 12,
            totalWatchSeconds = 5647L,
            avgWatchSeconds = 5647L,
            completionRate = 85.0
        )
        assertEquals("1:34:07", movieStat.avgWatchMinutesFormatted)

        val summary = AdminAnalyticsSummary(avgWatchSecondsPerPlay = 3665L) // 1h 1m 5s
        assertEquals("1:01:05", summary.avgWatchTimeFormatted)
    }

    @Test
    fun `SupabaseMovieEntity parses ISO createdAt into uploadDate accurately`() {
        val olderMs = SupabaseMovieEntity.parseIsoTimestampMillis("2026-11-28T08:15:30.123456+00:00")
        val newerMs = SupabaseMovieEntity.parseIsoTimestampMillis("2026-12-02T01:00:00Z")
        assertNotNull(olderMs)
        assertNotNull(newerMs)
        assertTrue(newerMs!! > olderMs!!)

        val olderMovie = SupabaseMovieEntity(
            id = "old_1",
            title = "Older Movie",
            createdAt = "2026-11-28T08:15:30.123456+00:00"
        ).toDomain()
        val newerMovie = SupabaseMovieEntity(
            id = "new_1",
            title = "Newer Movie",
            createdAt = "2026-12-02T01:00:00Z"
        ).toDomain()

        assertEquals(olderMs, olderMovie.uploadDate)
        assertEquals(newerMs, newerMovie.uploadDate)
    }

    @Test
    fun `MovieViewModel places newest movies first in Zilizotafsiriwa and Trending even with older releaseYear`() = runBlocking {
        val oldSwahili = Movie(
            id = "old_swahili",
            title = "Old Swahili 2026",
            description = "",
            genres = listOf("Action"),
            isSwahiliTranslated = true,
            isTrending = true,
            releaseYear = 2026,
            uploadDate = 1_700_000_000_000L
        )
        val newSwahili = Movie(
            id = "new_swahili",
            title = "Brand New Upload",
            description = "",
            genres = listOf("Action"),
            isSwahiliTranslated = true,
            isTrending = true,
            releaseYear = 2023,
            uploadDate = 1_764_600_000_000L
        )

        database.movieDao().insertMovie(MovieEntity.fromDomain(oldSwahili))
        database.movieDao().insertMovie(MovieEntity.fromDomain(newSwahili))

        val vm = MovieViewModel(repository, autoRefresh = false)
        var latestState = vm.uiState.value
        val collectorJob = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined).launch {
            vm.uiState.collect { latestState = it }
        }
        try {
            var attempts = 0
            while (latestState.allMovies.size < 2 && attempts < 100) {
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(25)
                attempts++
            }
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

            assertEquals("new_swahili", latestState.swahiliMovies.first().id)
            assertEquals("new_swahili", latestState.trendingMovies.first().id)
            assertEquals("new_swahili", latestState.allMovies.first().id)
        } finally {
            collectorJob.cancel()
        }
    }
}
