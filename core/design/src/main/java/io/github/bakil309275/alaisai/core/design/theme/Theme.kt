package io.github.bakil309275.alaisai.core.design.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT,
}

private val AlaisaiDarkColorScheme = darkColorScheme(
    primary = AlaisaiDarkPrimary,
    onPrimary = AlaisaiDarkOnPrimary,
    secondary = AlaisaiDarkSecondary,
    onSecondary = AlaisaiDarkOnPrimary,
    background = AlaisaiDarkBackground,
    onBackground = AlaisaiDarkOnBackground,
    surface = AlaisaiDarkSurface,
    onSurface = AlaisaiDarkOnBackground,
    surfaceVariant = AlaisaiDarkSurfaceVariant,
    onSurfaceVariant = AlaisaiDarkOnSurfaceVariant,
    surfaceContainerHigh = AlaisaiDarkSurfaceHigh,
    outline = AlaisaiDarkOutline,
    error = AlaisaiDarkDanger,
    onError = AlaisaiWindowToolbarInk,
)

private val AlaisaiLightColorScheme = lightColorScheme(
    primary = AlaisaiLightPrimary,
    onPrimary = AlaisaiLightOnPrimary,
    secondary = AlaisaiLightSecondary,
    onSecondary = AlaisaiLightOnPrimary,
    background = AlaisaiLightBackground,
    onBackground = AlaisaiLightOnBackground,
    surface = AlaisaiLightSurface,
    onSurface = AlaisaiLightOnBackground,
    surfaceVariant = AlaisaiLightSurfaceVariant,
    onSurfaceVariant = AlaisaiLightOnSurfaceVariant,
    surfaceContainerHigh = AlaisaiLightSurfaceVariant,
    outline = AlaisaiLightOutline,
    error = AlaisaiLightDanger,
    onError = AlaisaiWindowToolbarInk,
)

/**
 * Alaisai OS Pro v2.33.2 authoritative Compose theme.
 *
 * `dynamicColor` defaults to `false` to preserve exact visual identity fidelity
 * against `assets/css/app.css` rather than overriding brand colors with Material You wallpaper tints.
 */
@Composable
fun AlaisaiTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    dynamicColor: Boolean = false,
    layoutDirection: LayoutDirection = LayoutDirection.Rtl,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> AlaisaiDarkColorScheme
        else -> AlaisaiLightColorScheme
    }

    val glassPalette = if (darkTheme) AlaisaiDarkGlassPalette else AlaisaiLightGlassPalette

    CompositionLocalProvider(
        LocalLayoutDirection provides layoutDirection,
        LocalAlaisaiGlass provides glassPalette,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AlaisaiTypography,
            content = content,
        )
    }
}
