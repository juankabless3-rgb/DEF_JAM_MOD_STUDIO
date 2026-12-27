package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = AmberPrimary,
    onPrimary = InkOnAmber,
    primaryContainer = AmberContainer,
    onPrimaryContainer = AmberSoft,
    secondary = EmeraldReady,
    onSecondary = InkOnAmber,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = EmeraldReady,
    tertiary = CyanInfo,
    onTertiary = InkOnAmber,
    tertiaryContainer = CyanContainer,
    onTertiaryContainer = CyanInfo,
    background = ObsidianBase,
    onBackground = InkPrimary,
    surface = ObsidianSurface,
    onSurface = InkPrimary,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianTile,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianElevated,
    surfaceContainerHighest = ObsidianStroke,
    outline = ObsidianStroke,
    outlineVariant = ObsidianTileBorder,
    error = CrimsonError,
    onError = InkOnAmber,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonError,
)

private val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(22.dp),
)

@Composable
fun DefJamStudioTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content,
    )
}
