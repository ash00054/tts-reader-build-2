package com.ttsreader.app.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.ttsreader.app.data.Palette

private class Colors(val page: Color, val ink: Color, val accent: Color, val mark: Color)

private fun light(palette: Palette) = when (palette) {
    Palette.PAPER -> Colors(Color(0xFFFBF7EE), Color(0xFF2B2118), Color(0xFF7A4B2B), Color(0xFFF3DFA2))
    Palette.SEPIA -> Colors(Color(0xFFF1E3C8), Color(0xFF433422), Color(0xFF8A5A2B), Color(0xFFDFC488))
    Palette.PARCHMENT -> Colors(Color(0xFFE9DDB9), Color(0xFF33291A), Color(0xFF6B4A1F), Color(0xFFD3BC79))
}

private val dark = Colors(Color(0xFF17130F), Color(0xFFE6DAC6), Color(0xFFD9A86C), Color(0xFF4A3A1E))

@Composable
fun ReaderTheme(palette: Palette, darkMode: Boolean, content: @Composable () -> Unit) {
    val c = if (darkMode) dark else light(palette)
    val base = if (darkMode) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = c.accent, onPrimary = c.page,
        background = c.page, onBackground = c.ink,
        surface = c.page, onSurface = c.ink, onSurfaceVariant = c.ink,
        secondaryContainer = c.mark, onSecondaryContainer = c.ink,
        surfaceContainer = c.page, surfaceContainerLow = c.page, surfaceContainerHigh = c.page,
    )
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkMode
                isAppearanceLightNavigationBars = !darkMode
            }
        }
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
