package com.swp81x.nrsuite.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

@Composable
@ReadOnlyComposable
fun categoryColor(category: String): Color =
    categoryColor(category, NrTheme.colors.isLight)

/**
 * Applies the category's identity color as the Material primary/secondary color
 * for the subtree. Screens and shared components can then use
 * MaterialTheme.colorScheme.primary without hardcoding their category.
 */
@Composable
fun CategoryAccentTheme(
    category: String?,
    content: @Composable () -> Unit,
) {
    val accent = category?.let { categoryColor(it) }
    if (accent == null) {
        content()
        return
    }

    // The accent comes from a per-category palette, so the inherited
    // onPrimary/onSecondary token cannot be trusted. Pick the higher-contrast
    // foreground instead of always using black (dark themes) or white (light
    // themes).
    val onAccent = if (accent.luminance() > 0.179f) {
        Color(0xFF0A0D08)
    } else {
        Color.White
    }
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(
            primary = accent,
            onPrimary = onAccent,
            secondary = accent,
            onSecondary = onAccent,
        ),
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes,
        content = content,
    )
}
