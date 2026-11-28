package com.elisha.trueday.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.elisha.trueday.app.domain.model.ThemeMode

private val TrueDayLightColorScheme = lightColorScheme(
    primary = LightTextPrimary,
    onPrimary = TrueWhite,
    primaryContainer = LightSurfaceContainer,
    onPrimaryContainer = LightTextPrimary,
    secondary = LightSlateAccent,
    onSecondary = TrueWhite,
    secondaryContainer = LightSlateContainer,
    onSecondaryContainer = LightTextPrimary,
    tertiary = LightTextSecondary,
    onTertiary = TrueWhite,
    tertiaryContainer = LightSurfaceVariant,
    onTertiaryContainer = LightTextPrimary,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightBackground,
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = LightSurfaceContainer,
    surfaceContainerHighest = LightOutline,
    outline = LightOutline,
    outlineVariant = LightOutline,
    inverseSurface = TrueBlack,
    inverseOnSurface = TrueWhite,
    inversePrimary = TrueWhite,
    error = LightTextPrimary,
    onError = TrueWhite,
    errorContainer = LightSurfaceContainer,
    onErrorContainer = LightTextPrimary
)

private val TrueDayDarkColorScheme = darkColorScheme(
    primary = DarkTextPrimary,
    onPrimary = TrueBlack,
    primaryContainer = DarkSurfaceContainer,
    onPrimaryContainer = DarkTextPrimary,
    secondary = DarkSlateAccent,
    onSecondary = TrueBlack,
    secondaryContainer = DarkSlateContainer,
    onSecondaryContainer = DarkTextPrimary,
    tertiary = DarkTextSecondary,
    onTertiary = TrueBlack,
    tertiaryContainer = DarkSurfaceVariant,
    onTertiaryContainer = DarkTextPrimary,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceVariant,
    surfaceContainerHigh = DarkSurfaceContainer,
    surfaceContainerHighest = DarkOutline,
    outline = DarkOutline,
    outlineVariant = DarkOutline,
    inverseSurface = TrueWhite,
    inverseOnSurface = TrueBlack,
    inversePrimary = TrueBlack,
    error = DarkTextPrimary,
    onError = TrueBlack,
    errorContainer = DarkSurfaceContainer,
    onErrorContainer = DarkTextPrimary
)

val TrueDayShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun TrueDayTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    // Dynamic wallpaper colors are intentionally disabled to enforce TrueDay's
    // strict zero-clutter monochrome aesthetic.
    val colorScheme = if (darkTheme) TrueDayDarkColorScheme else TrueDayLightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = TrueDayTypography,
        shapes = TrueDayShapes,
        content = content
    )
}
