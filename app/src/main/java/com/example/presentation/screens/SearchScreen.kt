@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.example.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.Movie
import com.example.presentation.components.MovieGridSkeleton
import com.example.presentation.components.MoviePosterCard
import com.example.presentation.viewmodel.MovieViewModel
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinematicRed
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    movieViewModel: MovieViewModel,
    onMovieClick: (Movie) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by movieViewModel.uiState.collectAsState()
    val genres = listOf("All", "Swahili Translated", "Not Translated", "Trending", "Romance", "Zombies", "Action", "Horror", "Comedy", "Sci-Fi", "Animation", "Drama")
    val countryFilters = listOf("All Countries" to null, "USA 🇺🇸" to "USA", "India 🇮🇳" to "India", "Korea 🇰🇷" to "Korea", "China 🇨🇳" to "China", "Tanzania 🇹🇿" to "Tanzania", "Nigeria 🇳🇬" to "Nigeria", "UK 🇬🇧" to "UK", "Japan 🇯🇵" to "Japan", "Turkey 🇹🇷" to "Turkey")
    val years = listOf(2026, 2025, 2024)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .statusBarsPadding()
            .padding(top = 16.dp)
            .testTag("search_screen")
    ) {
        // Search Header
        Text(
            text = "Explore & Search",
            color = TextPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Search textfield
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = { movieViewModel.onSearchQueryChanged(it) },
            placeholder = { Text("Search movies, genres, actors...", color = TextTertiary) },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = "Search", tint = TextSecondary)
            },
            trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { movieViewModel.onSearchQueryChanged("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear", tint = TextSecondary)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                focusedContainerColor = SurfaceDark,
                unfocusedContainerColor = SurfaceDark,
                focusedBorderColor = CinematicRed,
                unfocusedBorderColor = Color(0x33FFFFFF),
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("search_input_field")
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Genre / Category Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(genres) { genre ->
                val isSelected = if (genre == "All") state.selectedGenre == null else state.selectedGenre?.equals(genre, ignoreCase = true) == true
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        movieViewModel.onGenreSelected(if (genre == "All") null else genre)
                    },
                    label = { Text(genre, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = SurfaceDark,
                        labelColor = TextSecondary,
                        selectedContainerColor = when (genre) {
                            "Swahili Translated" -> AmberGold
                            "Not Translated" -> ElectricBlue
                            else -> CinematicRed
                        },
                        selectedLabelColor = when (genre) {
                            "Swahili Translated" -> Color.Black
                            "Not Translated" -> Color.Black
                            else -> Color(0xFFFFFFFF)
                        }
                    ),
                    shape = CircleShape,
                    modifier = Modifier.testTag("filter_chip_$genre")
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Country Quick-Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(countryFilters) { (label, countryCode) ->
                val isSelected = state.selectedCountry == countryCode
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        movieViewModel.onCountrySelected(countryCode)
                    },
                    label = { Text(label, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = SurfaceDark,
                        labelColor = TextSecondary,
                        selectedContainerColor = Color(0xFF2E2E2E),
                        selectedLabelColor = Color(0xFFFFFFFF)
                    ),
                    shape = CircleShape,
                    modifier = Modifier.testTag("filter_country_$label")
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Results Grid, Loading Skeleton, or Empty State
        if (state.isLoading) {
            MovieGridSkeleton()
        } else if (state.searchResults.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(SurfaceDark),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Movie,
                            contentDescription = null,
                            tint = TextTertiary,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = if (state.searchQuery.isNotBlank()) "No such movie yet" else "No movies found",
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Try searching for a different title or clearing the genre filters.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 100.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("search_results_grid")
            ) {
                items(state.searchResults, key = { it.id }) { movie ->
                    MoviePosterCard(
                        movie = movie,
                        cardWidth = 165,
                        cardHeight = 240,
                        onClick = { onMovieClick(movie) }
                    )
                }
            }
        }
    }
}
