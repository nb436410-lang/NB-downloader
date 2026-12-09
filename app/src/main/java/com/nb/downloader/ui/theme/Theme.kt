package com.nb.downloader.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val NBNeonDarkColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = ObsidianBlack,
    primaryContainer = DeepTealContainer,
    onPrimaryContainer = IceCyan,
    secondary = ElectricTeal,
    onSecondary = ObsidianBlack,
    secondaryContainer = PanelHighlight,
    onSecondaryContainer = TextPrimary,
    tertiary = SuccessMint,
    onTertiary = ObsidianBlack,
    tertiaryContainer = SuccessContainer,
    onTertiaryContainer = SuccessMint,
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = DeepVoid,
    onSurface = TextPrimary,
    surfaceVariant = MidnightSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = DeepVoid,
    surfaceContainer = MidnightSurface,
    surfaceContainerHigh = ElevatedPanel,
    surfaceContainerHighest = PanelHighlight,
    outline = CyanBorder,
    outlineVariant = CyanBorder.copy(alpha = 0.55f),
    error = ErrorCoral,
    onError = ObsidianBlack,
    errorContainer = ErrorContainer,
    onErrorContainer = ErrorCoral
)

val NBShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NBDownloaderTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = NBNeonDarkColorScheme,
        typography = NBAppTypography,
        shapes = NBShapes,
        content = content
    )
}
