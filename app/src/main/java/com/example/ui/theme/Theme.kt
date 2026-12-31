package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val MovieRoomDarkColorScheme = darkColorScheme(
    primary = LinkaCream,               // buttons / hover / pressed / selected: cream
    onPrimary = LinkaBackground,        // dark text on cream
    primaryContainer = LinkaPrimary,
    onPrimaryContainer = LinkaCream,
    secondary = LinkaSoft,
    onSecondary = LinkaBackground,
    secondaryContainer = LinkaSurface,
    onSecondaryContainer = LinkaCream,
    tertiary = LinkaMuted,
    onTertiary = LinkaCream,
    tertiaryContainer = LinkaSurface,
    onTertiaryContainer = LinkaSoft,
    background = LinkaBackground,
    onBackground = LinkaCream,
    surface = LinkaSurface,
    onSurface = LinkaCream,
    surfaceVariant = LinkaPrimary,
    onSurfaceVariant = LinkaSoft,
    outline = LinkaMuted,
    outlineVariant = LinkaPrimary,
    error = LinkaSoft,
    onError = LinkaBackground,
    errorContainer = LinkaSurface,
    onErrorContainer = LinkaCream
)

@Composable
fun MovieRoomTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = MovieRoomDarkColorScheme,
        typography = Typography,
        content = content
    )
}
