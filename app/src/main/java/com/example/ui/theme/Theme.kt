package com.example.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = LunoraGold,
    onPrimary = LunoraNavyDark,
    primaryContainer = LunoraNavyCard,
    onPrimaryContainer = LunoraGold,
    secondary = LunoraEmerald,
    onSecondary = LunoraNavyDark,
    background = LunoraNavyDark,
    surface = LunoraNavyCard,
    onBackground = LunoraBg,
    onSurface = LunoraBg
)

private val LightColorScheme = lightColorScheme(
    primary = LunoraNavyDark,
    onPrimary = LunoraSurface,
    primaryContainer = LunoraNavyCard,
    onPrimaryContainer = LunoraGoldLight,
    secondary = LunoraGold,
    onSecondary = LunoraNavyDark,
    tertiary = LunoraEmerald,
    background = LunoraBg,
    surface = LunoraSurface,
    onBackground = LunoraTextPrimary,
    onSurface = LunoraTextPrimary,
    surfaceVariant = LunoraBorder,
    outline = LunoraBorder
)

@Composable
fun LunoraCabTheme(
    darkTheme: Boolean = false, // Keep clean high-contrast premium day theme as default
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                window.statusBarColor = LunoraNavyDark.toArgb()
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
