package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val ShubhyogLightColorScheme = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = Color.White,
    primaryContainer = NavyMist,
    onPrimaryContainer = NavyDeep,
    secondary = BronzePrimary,
    onSecondary = Color.White,
    secondaryContainer = BronzeContainer,
    onSecondaryContainer = BronzeDark,
    tertiary = GoldAccent,
    onTertiary = Color.White,
    tertiaryContainer = GoldContainer,
    onTertiaryContainer = Color(0xFF534218),
    background = IvoryBackground,
    onBackground = TextPrimary,
    surface = IvorySurface,
    onSurface = TextPrimary,
    surfaceVariant = IvorySurfaceLow,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = IvorySurface,
    surfaceContainerLow = IvorySurfaceLow,
    surfaceContainer = IvorySurfaceHigh,
    surfaceContainerHigh = Color(0xFFE3DFD5),
    surfaceContainerHighest = Color(0xFFDAD5CA),
    outline = HairlineBorder,
    outlineVariant = Color(0xFFECE8E0),
    error = StatusCrimson,
    onError = Color.White,
    errorContainer = StatusCrimsonBg,
    onErrorContainer = StatusCrimson
)

private val ShubhyogDarkColorScheme = darkColorScheme(
    primary = BronzeLight,
    onPrimary = NavyDeep,
    primaryContainer = NavyElevated,
    onPrimaryContainer = BronzeLight,
    secondary = GoldLight,
    onSecondary = NavyDeep,
    secondaryContainer = Color(0xFF2B2316),
    onSecondaryContainer = GoldLight,
    tertiary = BronzePrimary,
    onTertiary = NavyDeep,
    tertiaryContainer = Color(0xFF261C12),
    onTertiaryContainer = BronzeLight,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = Color(0xFF080E1A),
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceVariant,
    surfaceContainerHigh = Color(0xFF223354),
    surfaceContainerHighest = Color(0xFF2C4068),
    outline = DarkBorder,
    outlineVariant = Color(0xFF1E2D4A),
    error = Color(0xFFFF8A92),
    onError = Color(0xFF4F0E15),
    errorContainer = Color(0xFF40151A),
    onErrorContainer = Color(0xFFFFCDD1)
)

val ShubhyogShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ShubhyogHRTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) ShubhyogDarkColorScheme else ShubhyogLightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = ShubhyogShapes,
        content = content
    )
}
