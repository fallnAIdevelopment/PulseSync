package com.PulseSync.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val PulseSyncDarkColorScheme = darkColorScheme(
    primary = AcousticCyan,
    onPrimary = ObsidianCanvas,
    primaryContainer = AcousticCyanMuted,
    onPrimaryContainer = AcousticCyanOnContainer,
    secondary = CardiacCoral,
    onSecondary = ObsidianCanvas,
    secondaryContainer = CardiacCoralMuted,
    onSecondaryContainer = CardiacCoralOnContainer,
    tertiary = VagalEmerald,
    onTertiary = ObsidianCanvas,
    tertiaryContainer = VagalEmeraldMuted,
    onTertiaryContainer = VagalEmeraldOnContainer,
    background = ObsidianCanvas,
    onBackground = TextPrimary,
    surface = StudioSurface,
    onSurface = TextPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceElevated,
    surfaceContainerHigh = StudioSurfaceHighest,
    outline = TextMuted,
    outlineVariant = HairlineBorder,
    error = CardiacCoral,
    onError = ObsidianCanvas
)

val PulseSyncShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PulseSyncTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PulseSyncDarkColorScheme,
        typography = PulseSyncTypography,
        shapes = PulseSyncShapes,
        content = content
    )
}
