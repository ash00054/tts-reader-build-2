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
import com.ttsreader.app.data.DarkStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp

private class Colors(val page: Color, val ink: Color, val accent: Color, val mark: Color)

private fun light(palette: Palette) = when (palette) {
    Palette.PAPER -> Colors(Color(0xFFFBF7EE), Color(0xFF2B2118), Color(0xFF7A4B2B), Color(0xFFF3DFA2))
    Palette.SEPIA -> Colors(Color(0xFFF1E3C8), Color(0xFF433422), Color(0xFF8A5A2B), Color(0xFFDFC488))
    Palette.PARCHMENT -> Colors(Color(0xFFE9DDB9), Color(0xFF33291A), Color(0xFF6B4A1F), Color(0xFFD3BC79))
    Palette.LINEN -> Colors(Color(0xFFF7F5F0), Color(0xFF222222), Color(0xFF52606D), Color(0xFFDCE3EA))
    Palette.MINT -> Colors(Color(0xFFE6F0E4), Color(0xFF1F2D22), Color(0xFF3F6B4A), Color(0xFFC3DDBF))
}

private fun dark(style: DarkStyle) = when (style) {
    DarkStyle.WARM -> Colors(Color(0xFF17130F), Color(0xFFE6DAC6), Color(0xFFD9A86C), Color(0xFF4A3A1E))
    DarkStyle.MIDNIGHT -> Colors(Color(0xFF0E1524), Color(0xFFD5DEEF), Color(0xFF8FB0E8), Color(0xFF263B63))
    DarkStyle.BLACK -> Colors(Color(0xFF000000), Color(0xFFD0D0D0), Color(0xFFB9B9B9), Color(0xFF333333))
    DarkStyle.DOTS -> Colors(Color(0xFF161616), Color(0xFFE0E0E0), Color(0xFF9FC9B0), Color(0xFF29453A))
    DarkStyle.LINES -> Colors(Color(0xFF111827), Color(0xFFDDE3EE), Color(0xFFC8A96A), Color(0xFF3D3520))
}

/** Faint enough that text stays easy to read. */
private fun DrawScope.pattern(style: DarkStyle) {
    val faint = Color.White.copy(alpha = 0.06f)
    val gap = 24.dp.toPx()
    if (style == DarkStyle.DOTS) {
        var y = gap / 2
        while (y < size.height) {
            var x = gap / 2
            while (x < size.width) {
                drawCircle(faint, 1.5.dp.toPx(), Offset(x, y))
                x += gap
            }
            y += gap
        }
    } else if (style == DarkStyle.LINES) {
        var y = gap
        while (y < size.height) {
            drawLine(faint, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            y += gap
        }
    }
}

@Composable
fun ReaderTheme(palette: Palette, darkMode: Boolean, darkStyle: DarkStyle, content: @Composable () -> Unit) {
    val c = if (darkMode) dark(darkStyle) else light(palette)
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
    MaterialTheme(colorScheme = scheme) {
        Box(Modifier.fillMaxSize().background(c.page).drawBehind { if (darkMode) pattern(darkStyle) }) {
            content()
        }
    }
}
