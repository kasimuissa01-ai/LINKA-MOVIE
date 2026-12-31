package com.example.domain.recommendation

import com.example.domain.model.Movie
import kotlin.math.max

/** One local watch signal. progress is lastPosition/duration in 0f..1f. */
data class WatchSignal(
    val movieId: String,
    val progress: Float,
    val watchedMs: Long = 0L,
    val timestamp: Long = 0L
)

data class ScoredMovie(val movie: Movie, val score: Double, val reason: String)

/**
 * Simple on-device "For You" scoring for LINKA MOVIE.
 * No network, no new tables: reuses Movie.genres/isTrending/uploadDate/rating,
 * WatchHistoryManager progress, and downloaded movie ids.
 *
 * Rules (agreed plan):
 *  - completed/long watch of a genre  -> strong affinity (+50 scaled)
 *  - downloaded title's genre         -> +30
 *  - picked favourite genre (cold)    -> +35
 *  - quit early (<2 min and <10%)     -> genre penalty (-40 scaled)
 *  - trending +20, new (<=30 days) +15, rating small tie-break
 *  - completed titles hidden from For You
 *  - final list is ~80% taste / ~20% discovery (trending/new/other genre)
 *  - cold start (no history/picks): trending + new first
 */
object RecommendationEngine {

    private const val DAY_MS = 86_400_000L

    fun normalizeGenre(raw: String): String {
        val g = raw.lowercase()
        return when {
            "romance" in g || "love" in g -> "Romance"
            "action" in g -> "Action"
            "horror" in g || "thriller" in g || "suspense" in g -> "Horror"
            "comed" in g || "funny" in g -> "Comedy"
            "zombie" in g -> "Zombies"
            "animat" in g || "anime" in g || "cartoon" in g -> "Animation"
            "sci-fi" in g || "science" in g || "cyber" in g -> "Sci-Fi"
            "drama" in g || "adventure" in g || "epic" in g -> "Drama"
            else -> raw.trim().replaceFirstChar { it.uppercase() }
        }
    }

    fun genresOf(movie: Movie): List<String> =
        movie.genres.map(::normalizeGenre).filter { it.isNotBlank() }.distinct()

    /** Genre affinity map built from history + downloads + cold-start picks. */
    fun genreAffinity(
        movies: List<Movie>,
        history: List<WatchSignal>,
        downloadedMovieIds: Set<String> = emptySet(),
        pickedGenres: Set<String> = emptySet(),
        nowMs: Long = System.currentTimeMillis()
    ): Map<String, Double> {
        val byId = movies.associateBy { it.id }
        val affinity = mutableMapOf<String, Double>()
        fun add(genre: String, value: Double) {
            affinity[genre] = (affinity[genre] ?: 0.0) + value
        }

        // Most recent signal per movie wins (history may hold episodes too).
        val latest = history.groupBy { it.movieId }
            .mapValues { (_, v) -> v.maxByOrNull { it.timestamp }!! }

        for ((movieId, signal) in latest) {
            val movie = byId[movieId] ?: continue
            val genres = genresOf(movie)
            if (genres.isEmpty()) continue
            val recency = recencyWeight(signal.timestamp, nowMs)
            val weight = when {
                signal.progress >= 0.90f -> 50.0          // completed
                signal.progress >= 0.70f -> 42.0          // long watch
                signal.progress >= 0.20f -> 18.0          // medium
                signal.watchedMs in 1 until 120_000L && signal.progress < 0.10f -> -40.0 // quit early
                signal.progress < 0.10f -> -12.0
                else -> 6.0
            } * recency
            genres.forEach { add(it, weight / genres.size) }
        }

        for (movieId in downloadedMovieIds) {
            val movie = byId[movieId] ?: continue
            val genres = genresOf(movie)
            genres.forEach { add(it, 30.0 / max(1, genres.size)) }
        }

        pickedGenres.map(::normalizeGenre).forEach { add(it, 35.0) }
        return affinity
    }

    private fun recencyWeight(timestamp: Long, nowMs: Long): Double {
        if (timestamp <= 0L) return 0.8
        val ageDays = (nowMs - timestamp).coerceAtLeast(0L) / DAY_MS
        return when {
            ageDays <= 7 -> 1.0
            ageDays <= 30 -> 0.85
            ageDays <= 90 -> 0.65
            else -> 0.45
        }
    }

    fun scoreAll(
        movies: List<Movie>,
        history: List<WatchSignal>,
        downloadedMovieIds: Set<String> = emptySet(),
        pickedGenres: Set<String> = emptySet(),
        nowMs: Long = System.currentTimeMillis()
    ): List<ScoredMovie> {
        val affinity = genreAffinity(movies, history, downloadedMovieIds, pickedGenres, nowMs)
        val completedIds = history.filter { it.progress >= 0.90f }.map { it.movieId }.toSet()
        val inProgressIds = history.filter { it.progress in 0.10f..0.90f }.map { it.movieId }.toSet()

        return movies
            .filter { it.id !in completedIds } // completed hidden from For You
            .map { movie ->
                val genres = genresOf(movie)
                val taste = if (genres.isEmpty()) 0.0
                    else genres.sumOf { affinity[it] ?: 0.0 } / genres.size
                var score = taste
                val reasons = mutableListOf<String>()
                if (taste > 5) reasons += "Because you watch ${genres.maxByOrNull { affinity[it] ?: 0.0 }}"
                if (movie.isTrending) { score += 20.0; reasons += "Trending" }
                if (nowMs - movie.uploadDate in 0..(30 * DAY_MS)) { score += 15.0; reasons += "New" }
                if (movie.isFeatured) score += 5.0
                score += (movie.rating - 7.0).coerceIn(-3.0, 3.0) // tie-break only
                if (movie.id in inProgressIds) score -= 25.0 // Continue Watching owns these
                ScoredMovie(movie, score, reasons.firstOrNull() ?: "Discover")
            }
            .sortedWith(
                compareByDescending<ScoredMovie> { it.score }
                    .thenByDescending { it.movie.uploadDate }
                    .thenByDescending { it.movie.rating }
            )
    }

    /**
     * People's Choice: catalog-wide popularity signals actually available
     * on every Movie (rating, admin trending flag, featured flag, recency).
     * No per-movie favourite/watch aggregate is exposed to Home, so none
     * is invented here.
     */
    fun peoplesChoice(
        movies: List<Movie>,
        limit: Int = 20,
        nowMs: Long = System.currentTimeMillis()
    ): List<Movie> {
        if (movies.isEmpty() || limit <= 0) return emptyList()
        return movies
            .map { movie ->
                var score = movie.rating.coerceIn(0.0, 10.0) * 12.0
                if (movie.isTrending) score += 30.0
                if (movie.isFeatured) score += 15.0
                val ageDays = (nowMs - movie.uploadDate).coerceAtLeast(0L) / DAY_MS
                score += when {
                    ageDays <= 7 -> 8.0
                    ageDays <= 30 -> 5.0
                    ageDays <= 90 -> 2.0
                    else -> 0.0
                }
                ScoredMovie(movie, score, "People's Choice")
            }
            .sortedWith(
                compareByDescending<ScoredMovie> { it.score }
                    .thenByDescending { it.movie.rating }
                    .thenByDescending { it.movie.uploadDate }
            )
            .take(limit)
            .map { it.movie }
    }

    /**
     * Final For You list: ~80% best taste matches, ~20% discovery
     * (trending/new titles outside the user's top genres), interleaved
     * so discovery does not sit only at the bottom.
     */
    fun forYou(
        movies: List<Movie>,
        history: List<WatchSignal>,
        downloadedMovieIds: Set<String> = emptySet(),
        pickedGenres: Set<String> = emptySet(),
        limit: Int = 20,
        nowMs: Long = System.currentTimeMillis()
    ): List<Movie> {
        if (movies.isEmpty() || limit <= 0) return emptyList()
        val scored = scoreAll(movies, history, downloadedMovieIds, pickedGenres, nowMs)
        val affinity = genreAffinity(movies, history, downloadedMovieIds, pickedGenres, nowMs)
        val topGenres = affinity.entries.filter { it.value > 5 }
            .sortedByDescending { it.value }.take(3).map { it.key }.toSet()

        // Cold start: no taste yet -> trending/new order is already the score order.
        if (topGenres.isEmpty()) return scored.take(limit).map { it.movie }

        val tastePool = scored.filter { s -> genresOf(s.movie).any { it in topGenres } }
        val discoveryPool = scored.filter { s -> genresOf(s.movie).none { it in topGenres } }

        val discoveryCount = (limit / 5).coerceAtLeast(1) // 20%
        val tasteCount = limit - discoveryCount
        val taste = tastePool.take(tasteCount)
        val discovery = discoveryPool.take(discoveryCount)

        // Interleave: 4 taste, 1 discovery, repeat. Fill gaps from either pool.
        val result = mutableListOf<Movie>()
        val tasteQueue = ArrayDeque(taste.map { it.movie })
        val discoveryQueue = ArrayDeque(discovery.map { it.movie })
        while (result.size < limit && (tasteQueue.isNotEmpty() || discoveryQueue.isNotEmpty())) {
            repeat(4) { if (tasteQueue.isNotEmpty() && result.size < limit) result += tasteQueue.removeFirst() }
            if (discoveryQueue.isNotEmpty() && result.size < limit) result += discoveryQueue.removeFirst()
            if (tasteQueue.isEmpty() && discoveryQueue.isNotEmpty()) {
                while (discoveryQueue.isNotEmpty() && result.size < limit) result += discoveryQueue.removeFirst()
            }
        }
        if (result.size < limit) {
            val used = result.map { it.id }.toSet()
            result += scored.map { it.movie }.filter { it.id !in used }.take(limit - result.size)
        }
        return result.distinctBy { it.id }.take(limit)
    }
}
