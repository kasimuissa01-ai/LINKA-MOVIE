package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Cold-start favourite-genre picks, stored the same way WatchHistoryManager
 * stores history: private SharedPreferences, no network, no new tables.
 */
class GenrePreferenceManager private constructor(context: Context) {

    companion object {
        private const val PREFS_NAME = "movieroom_genre_preferences"
        private const val KEY_PICKED_GENRES = "picked_genres"

        val PICKABLE_GENRES = listOf(
            "Action", "Romance", "Comedy", "Drama",
            "Horror", "Zombies", "Animation", "Sci-Fi"
        )

        @Volatile
        private var instance: GenrePreferenceManager? = null

        fun getInstance(context: Context): GenrePreferenceManager {
            return instance ?: synchronized(this) {
                instance ?: GenrePreferenceManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _pickedGenres = MutableStateFlow(load())
    val pickedGenres: StateFlow<Set<String>> = _pickedGenres.asStateFlow()

    private fun load(): Set<String> =
        prefs.getStringSet(KEY_PICKED_GENRES, emptySet())?.toSet() ?: emptySet()

    fun toggleGenre(genre: String) {
        val updated = _pickedGenres.value.toMutableSet()
        if (!updated.add(genre)) updated.remove(genre)
        prefs.edit().putStringSet(KEY_PICKED_GENRES, updated).apply()
        _pickedGenres.value = updated
    }
}
