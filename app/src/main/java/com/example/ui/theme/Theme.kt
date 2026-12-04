package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val AutoCleanerDarkColorScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color(0xFF022C22),
    primaryContainer = EmeraldDeep,
    onPrimaryContainer = EmeraldBright,
    secondary = CyanInfo,
    onSecondary = Color(0xFF041D2E),
    secondaryContainer = CyanSurfaceTint,
    onSecondaryContainer = CyanInfo,
    tertiary = AmberWarning,
    onTertiary = Color(0xFF281800),
    tertiaryContainer = AmberSurfaceTint,
    onTertiaryContainer = AmberWarning,
    error = CoralDelete,
    onError = Color.White,
    errorContainer = CoralSurfaceTint,
    onErrorContainer = CoralDelete,
    background = ObsidianBlack,
    onBackground = SlateTextPrimary,
    surface = DeepNavy,
    onSurface = SlateTextPrimary,
    surfaceVariant = NavyCard,
    onSurfaceVariant = SlateTextSecondary,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = DeepNavy,
    surfaceContainer = NavyCard,
    surfaceContainerHigh = NavyCardElevated,
    outline = NavyBorder,
    outlineVariant = NavyBorder
)

val AutoCleanerShapes = Shapes(
    small = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(22.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)
)

@Composable
fun AutoContactCleanerTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = false
        }
    }

    MaterialTheme(
        colorScheme = AutoCleanerDarkColorScheme,
        typography = AppTypography,
        shapes = AutoCleanerShapes,
        content = content
    )
}
