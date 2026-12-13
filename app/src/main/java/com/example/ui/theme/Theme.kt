package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val LocalGlassPalette = staticCompositionLocalOf { RainyPalette }
val LocalAtmosphereConfig = staticCompositionLocalOf { AtmosphereConfiguration() }

private val RainyShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(34.dp),
)

@Composable
fun RainyFocusTheme(
    atmosphere: AtmosphereConfiguration = AtmosphereConfiguration(),
    content: @Composable () -> Unit,
) {
    val palette = remember(atmosphere) { blendPalettes(atmosphere) }
    val colorScheme = darkColorScheme(
        primary = palette.accentPrimary,
        onPrimary = palette.bgTop,
        primaryContainer = palette.accentPrimary.copy(alpha = 0.22f),
        onPrimaryContainer = palette.textPrimary,
        secondary = palette.accentSecondary,
        onSecondary = palette.bgTop,
        secondaryContainer = palette.accentSecondary.copy(alpha = 0.20f),
        onSecondaryContainer = palette.textPrimary,
        tertiary = palette.orbPrimary,
        background = palette.bgTop,
        onBackground = palette.textPrimary,
        surface = palette.bgMid,
        onSurface = palette.textPrimary,
        surfaceVariant = Color(0x30FFFFFF),
        onSurfaceVariant = palette.textSecondary,
        outline = palette.glassBorderTop,
        error = palette.errorColor,
        onError = palette.bgTop,
    )

    CompositionLocalProvider(
        LocalGlassPalette provides palette,
        LocalAtmosphereConfig provides atmosphere,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = RainyFocusTypography,
            shapes = RainyShapes,
            content = content,
        )
    }
}

@Composable
fun RainyFocusTheme(
    themeOption: AppThemeOption,
    content: @Composable () -> Unit,
) {
    RainyFocusTheme(
        atmosphere = AtmosphereConfiguration(
            primaryTheme = themeOption,
            activeThemes = listOf(themeOption),
        ),
        content = content,
    )
}
