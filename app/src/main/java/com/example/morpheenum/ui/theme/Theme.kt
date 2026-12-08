package com.example.morpheenum.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.Colors
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Shapes
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/** The full Material 3 Expressive scheme, for roles Material 2's [Colors] has no slot for. */
val LocalExpressiveColors = staticCompositionLocalOf<ColorScheme> {
    error("MorpheEnumTheme not applied")
}

/**
 * Material 2 components colored by a Material 3 Expressive color scheme. See docs/DESIGN.md.
 * minSdk is 31, so dynamic color is always available.
 */
@Composable
fun MorpheEnumTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val scheme = when {
        dynamicColor && darkTheme -> dynamicDarkColorScheme(context)
        dynamicColor -> dynamicLightColorScheme(context)
        darkTheme -> ExpressiveDarkColorScheme
        else -> ExpressiveLightColorScheme
    }

    CompositionLocalProvider(LocalExpressiveColors provides scheme) {
        MaterialTheme(
            colors = scheme.toMaterial2Colors(isLight = !darkTheme),
            typography = Typography,
            shapes = Shapes(),
            content = content,
        )
    }
}

/** Maps M3 roles onto M2 slots; secondary takes the expressive tertiary accent. */
private fun ColorScheme.toMaterial2Colors(isLight: Boolean) = Colors(
    primary = primary,
    primaryVariant = primaryContainer,
    secondary = tertiary,
    secondaryVariant = tertiaryContainer,
    background = surface,
    surface = surfaceContainer,
    error = error,
    onPrimary = onPrimary,
    onSecondary = onTertiary,
    onBackground = onSurface,
    onSurface = onSurface,
    onError = onError,
    isLight = isLight,
)
