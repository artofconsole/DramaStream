package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DramaDarkColorScheme =
  darkColorScheme(
    primary = CrimsonPrimary,
    onPrimary = TextPrimary,
    primaryContainer = CrimsonContainer,
    onPrimaryContainer = CrimsonSoft,
    secondary = AmberGold,
    onSecondary = ObsidianBg,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = AmberGold,
    tertiary = ShieldEmerald,
    onTertiary = ObsidianBg,
    tertiaryContainer = ShieldEmeraldContainer,
    onTertiaryContainer = ShieldEmerald,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = CharcoalSurface,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = CharcoalSurface,
    surfaceContainer = ElevatedCard,
    surfaceContainerHigh = SurfaceHighest,
    outline = SubtleOutline,
    outlineVariant = SubtleOutline,
    error = ErrorRose,
    onError = ObsidianBg,
  )

private val DramaShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
  )

@Composable
fun DramaStreamTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = DramaDarkColorScheme,
    typography = DramaTypography,
    shapes = DramaShapes,
    content = content,
  )
}
