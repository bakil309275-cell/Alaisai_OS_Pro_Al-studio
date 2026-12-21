package io.github.bakil309275.alaisai.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Scheme = darkColorScheme(
    primary = Color(0xFF14B8A6),
    onPrimary = Color(0xFF00201C),
    secondary = Color(0xFFF5B544),
    background = Color(0xFF0F1B2D),
    onBackground = Color(0xFFE8EEF7),
    surface = Color(0xFF16263D),
    onSurface = Color(0xFFE8EEF7),
    surfaceVariant = Color(0xFF1E3250),
    onSurfaceVariant = Color(0xFFB4C2D6),
    error = Color(0xFFFF6B6B),
)

@Composable
fun AlaisaiTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
