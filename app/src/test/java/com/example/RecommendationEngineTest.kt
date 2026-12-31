package com.example

import com.example.domain.model.Movie
import com.example.domain.recommendation.RecommendationEngine
import com.example.domain.recommendation.WatchSignal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationEngineTest {

    private val now = 1_800_000_000_000L
    private val day = 86_400_000L

    private fun movie(id: String, genre: String, trending: Boolean = false, ageDays: Long = 90) =
        Movie(
            id = id, title = id, description = "", genres = listOf(genre),
            rating = 8.0, isTrending = trending, uploadDate = now - ageDays * day
        )

    private val catalog = listOf(
        movie("romance-watched", "Romance"),
        movie("romance-1", "Romance"),
        movie("romance-2", "Romance", ageDays = 2),
        movie("action-watched", "Action"),
        movie("action-1", "Action"),
        movie("action-2", "Action", trending = true),
        movie("comedy-1", "Comedy", trending = true, ageDays = 1),
        movie("horror-1", "Horror")
    )

    @Test
    fun romanceUserSeesRomanceFirstAndCompletedHidden() {
        val history = listOf(
            WatchSignal("romance-watched", progress = 0.98f, watchedMs = 5_400_000, timestamp = now),
            WatchSignal("action-watched", progress = 0.03f, watchedMs = 60_000, timestamp = now)
        )
        val result = RecommendationEngine.forYou(catalog, history, limit = 6, nowMs = now)
        assertFalse(result.any { it.id == "romance-watched" }) // completed hidden
        assertTrue(result.take(2).all { it.genres.contains("Romance") })
        // quit-early Action must rank below Romance picks
        val actionIndex = result.indexOfFirst { it.id == "action-1" }
        val romanceIndex = result.indexOfFirst { it.id == "romance-1" }
        assertTrue(romanceIndex in 0 until actionIndex || actionIndex == -1)
    }

    @Test
    fun actionUserSeesActionFirst() {
        val history = listOf(
            WatchSignal("action-watched", progress = 0.95f, watchedMs = 5_400_000, timestamp = now)
        )
        val result = RecommendationEngine.forYou(catalog, history, limit = 6, nowMs = now)
        assertEquals("Action", result.first().genres.first())
        assertFalse(result.any { it.id == "action-watched" })
    }

    @Test
    fun coldStartUsesTrendingAndNew() {
        val result = RecommendationEngine.forYou(catalog, emptyList(), limit = 4, nowMs = now)
        assertTrue(result.first().isTrending || now - result.first().uploadDate <= 30 * day)
    }

    @Test
    fun pickedGenresSeedColdStart() {
        val result = RecommendationEngine.forYou(
            catalog, emptyList(), pickedGenres = setOf("Horror"), limit = 4, nowMs = now
        )
        assertEquals("horror-1", result.first().id)
    }

    @Test
    fun downloadsBoostGenre() {
        val affinity = RecommendationEngine.genreAffinity(
            catalog, emptyList(), downloadedMovieIds = setOf("comedy-1"), nowMs = now
        )
        assertTrue((affinity["Comedy"] ?: 0.0) > 0.0)
    }
}
