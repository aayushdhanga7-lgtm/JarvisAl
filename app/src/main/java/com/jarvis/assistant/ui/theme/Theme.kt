package com.jarvis.assistant.ui.theme

import android.app.Activity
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

enum class JarvisThemeMode {
    BLACK,
    WHITE
}

private val JarvisDarkColorScheme = darkColorScheme(
    primary = PureWhite,
    onPrimary = PureBlack,
    primaryContainer = GraphiteVariant,
    onPrimaryContainer = PureWhite,
    secondary = SilverText,
    onSecondary = PureBlack,
    secondaryContainer = CarbonSurface,
    onSecondaryContainer = SilverText,
    tertiary = SlateMuted,
    onTertiary = PureBlack,
    background = PureBlack,
    onBackground = PureWhite,
    surface = PureBlack,
    onSurface = PureWhite,
    surfaceVariant = CarbonSurface,
    onSurfaceVariant = SlateMuted,
    surfaceContainerLowest = PureBlack,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = CarbonSurface,
    surfaceContainerHigh = GraphiteVariant,
    surfaceContainerHighest = CharcoalOutline,
    outline = PewterOutline,
    outlineVariant = CharcoalOutline,
    error = PureWhite,
    onError = PureBlack,
    errorContainer = GraphiteVariant,
    onErrorContainer = PureWhite,
)

private val JarvisLightColorScheme = lightColorScheme(
    primary = PureBlack,
    onPrimary = PureWhite,
    primaryContainer = AshVariant,
    onPrimaryContainer = PureBlack,
    secondary = InkMuted,
    onSecondary = PureWhite,
    secondaryContainer = FogSurface,
    onSecondaryContainer = InkMuted,
    tertiary = DimText,
    onTertiary = PureWhite,
    background = PureLight,
    onBackground = PureBlack,
    surface = PureLight,
    onSurface = PureBlack,
    surfaceVariant = FogSurface,
    onSurfaceVariant = DimText,
    surfaceContainerLowest = PureLight,
    surfaceContainerLow = ChalkSurface,
    surfaceContainer = FogSurface,
    surfaceContainerHigh = AshVariant,
    surfaceContainerHighest = LightHairline,
    outline = MidOutline,
    outlineVariant = LightHairline,
    error = PureBlack,
    onError = PureWhite,
    errorContainer = AshVariant,
    onErrorContainer = PureBlack,
)

val JarvisShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun JarvisTheme(
    themeMode: JarvisThemeMode = JarvisThemeMode.BLACK,
    content: @Composable () -> Unit
) {
    val isDark = themeMode == JarvisThemeMode.BLACK
    val colorScheme = if (isDark) JarvisDarkColorScheme else JarvisLightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !isDark
                insetsController.isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = JarvisTypography,
        shapes = JarvisShapes,
        content = content
    )
}
