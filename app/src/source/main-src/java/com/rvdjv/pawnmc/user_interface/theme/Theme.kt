package com.rvdjv.pawnmc.user_interface.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightColorScheme = lightColorScheme(
    primary = md_theme_light_primary,
    onPrimary = md_theme_light_onPrimary,
    primaryContainer = md_theme_light_primaryContainer,
    onPrimaryContainer = md_theme_light_onPrimaryContainer,
    secondary = md_theme_light_secondary,
    onSecondary = md_theme_light_onSecondary,
    secondaryContainer = md_theme_light_secondaryContainer,
    onSecondaryContainer = md_theme_light_onSecondaryContainer,
    tertiary = md_theme_light_tertiary,
    onTertiary = md_theme_light_onTertiary,
    tertiaryContainer = md_theme_light_tertiaryContainer,
    onTertiaryContainer = md_theme_light_onTertiaryContainer,
    error = md_theme_light_error,
    onError = md_theme_light_onError,
    errorContainer = md_theme_light_errorContainer,
    onErrorContainer = md_theme_light_onErrorContainer,
    background = md_theme_light_background,
    onBackground = md_theme_light_onBackground,
    surface = md_theme_light_surface,
    onSurface = md_theme_light_onSurface,
    surfaceVariant = md_theme_light_surfaceVariant,
    onSurfaceVariant = md_theme_light_onSurfaceVariant,
    outline = md_theme_light_outline,
    outlineVariant = md_theme_light_outlineVariant,
    surfaceDim = md_theme_light_surfaceDim,
    surfaceBright = md_theme_light_surfaceBright,
    surfaceContainerLowest = md_theme_light_surfaceContainerLowest,
    surfaceContainerLow = md_theme_light_surfaceContainerLow,
    surfaceContainer = md_theme_light_surfaceContainer,
    surfaceContainerHigh = md_theme_light_surfaceContainerHigh,
    surfaceContainerHighest = md_theme_light_surfaceContainerHighest,
    surfaceTint = md_theme_light_surfaceTint,
    scrim = md_theme_light_scrim,
    inverseSurface = md_theme_light_inverseSurface,
    inverseOnSurface = md_theme_light_inverseOnSurface,
    inversePrimary = md_theme_light_inversePrimary,
)

private val DarkColorScheme = darkColorScheme(
    primary = md_theme_dark_primary,
    onPrimary = md_theme_dark_onPrimary,
    primaryContainer = md_theme_dark_primaryContainer,
    onPrimaryContainer = md_theme_dark_onPrimaryContainer,
    secondary = md_theme_dark_secondary,
    onSecondary = md_theme_dark_onSecondary,
    secondaryContainer = md_theme_dark_secondaryContainer,
    onSecondaryContainer = md_theme_dark_onSecondaryContainer,
    tertiary = md_theme_dark_tertiary,
    onTertiary = md_theme_dark_onTertiary,
    tertiaryContainer = md_theme_dark_tertiaryContainer,
    onTertiaryContainer = md_theme_dark_onTertiaryContainer,
    error = md_theme_dark_error,
    onError = md_theme_dark_onError,
    errorContainer = md_theme_dark_errorContainer,
    onErrorContainer = md_theme_dark_onErrorContainer,
    background = md_theme_dark_background,
    onBackground = md_theme_dark_onBackground,
    surface = md_theme_dark_surface,
    onSurface = md_theme_dark_onSurface,
    surfaceVariant = md_theme_dark_surfaceVariant,
    onSurfaceVariant = md_theme_dark_onSurfaceVariant,
    outline = md_theme_dark_outline,
    outlineVariant = md_theme_dark_outlineVariant,
    surfaceDim = md_theme_dark_surfaceDim,
    surfaceBright = md_theme_dark_surfaceBright,
    surfaceContainerLowest = md_theme_dark_surfaceContainerLowest,
    surfaceContainerLow = md_theme_dark_surfaceContainerLow,
    surfaceContainer = md_theme_dark_surfaceContainer,
    surfaceContainerHigh = md_theme_dark_surfaceContainerHigh,
    surfaceContainerHighest = md_theme_dark_surfaceContainerHighest,
    surfaceTint = md_theme_dark_surfaceTint,
    scrim = md_theme_dark_scrim,
    inverseSurface = md_theme_dark_inverseSurface,
    inverseOnSurface = md_theme_dark_inverseOnSurface,
    inversePrimary = md_theme_dark_inversePrimary,
)

@Composable
fun resolveDarkTheme(theme: com.rvdjv.pawnmc.apps_data.data_config.ContentConfig.AppTheme): Boolean {
    return when (theme) {
        com.rvdjv.pawnmc.apps_data.data_config.ContentConfig.AppTheme.SYSTEM -> isSystemInDarkTheme()
        com.rvdjv.pawnmc.apps_data.data_config.ContentConfig.AppTheme.LIGHT -> false
        com.rvdjv.pawnmc.apps_data.data_config.ContentConfig.AppTheme.DARK -> true
    }
}

@Composable
fun PawnMCTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // TODO: dynamic color on/off
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            // `statusBarColor` is deprecated: on API 35+ the system draws the status bar
            // edge-to-edge and ignores any colour set here, so the surface tone is applied
            // through the appearance flag below instead. Suppressed rather than removed
            // because it is still what tints the bar on the older devices this app
            // supports, where edge-to-edge is not the default.
            @Suppress("DEPRECATION")
            window.statusBarColor = colorScheme.surfaceContainer.toArgb()
            // Both schemes now render containers in the same dark semi-violet
            // palette, so the bar background is dark in either theme and the
            // bar icons must stay light. Derive the flag from the actual bar
            // colour's luminance instead of the light/dark theme flag.
            val barColor = colorScheme.surfaceContainer
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars =
                (0.299 * barColor.red + 0.587 * barColor.green + 0.114 * barColor.blue) > 0.5f
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}

/**
 * Forces the dark palette regardless of the app theme. The main screen is the
 * only consumer: it must look the same - black surfaces, dark containers, cream
 * ink - whether the app runs in light or dark theme, while other interfaces
 * (editor, PocketSAMP) keep following the chosen theme.
 */
@Composable
fun MainDarkTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = Typography,
        content = content
    )
}

/**
 * Wraps section containers of the main screen (main action card, compiler log
 * container, settings promo).
 *
 * - **Dark theme:** the containers keep the dark theme untouched - near-black
 *   surfaces, cream text - exactly as the theme designed them. Nothing is
 *   overridden here.
 * - **Light theme:** the main screen now always renders dark (see
 *   [MainDarkTheme]), so this paper-container branch only remains for callers
 *   outside it.
 */
@Composable
fun DarkSectionContainer(
    content: @Composable () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val onDarkCanvas = scheme.onBackground.luminance() > 0.5f
    if (onDarkCanvas) {
        // Dark theme: pass through untouched. The near-black boxes belong to this
        // theme and stay exactly as its palette defines them.
        MaterialTheme(
            colorScheme = DarkColorScheme.copy(),
            typography = Typography,
            content = content
        )
        return
    }
    // Light theme: paper containers with console ink.
    val containerColor = Color(0xFFE6E5E3)
    val ink = Color(0xFF1D1F1B)
    val inkSecondary = Color(0xFF55584F)
    MaterialTheme(
        colorScheme = DarkColorScheme.copy(
            surface = containerColor,
            surfaceContainerLow = containerColor,
            onSurface = ink,
            onSurfaceVariant = inkSecondary
        ),
        typography = Typography,
        content = content
    )
}