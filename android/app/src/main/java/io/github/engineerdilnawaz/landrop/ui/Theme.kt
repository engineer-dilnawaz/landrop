package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** LANDrop's own colours (apps/web/app/globals.css), so the phone looks like the same app as the laptop. */
@Immutable
data class LanDropColors(
    val panel: Color,
    val bar: Color,
    val field: Color,
    val foreground: Color,
    val muted: Color,
    val divider: Color,
    val wall: Color,
    val bubbleIn: Color,
    val bubbleOut: Color,
    val bubbleOutInk: Color,
    val chipOn: Color,
    val chipOnInk: Color,
    val tick: Color,
    val danger: Color,
    val accent: Color = Color(0xFF059669),
    /** White on it is 4.6:1: buttons and badges. */
    val accentFill: Color = Color(0xFF04855D),
)

private val Light = LanDropColors(
    panel = Color(0xFFFBFCFC), bar = Color(0xFFF0F2F5), field = Color(0xFFECEFF2), foreground = Color(0xFF18222A),
    muted = Color(0xFF566570), divider = Color(0xFFE1E6EA), wall = Color(0xFFEFEAE2), bubbleIn = Color(0xFFFFFFFF),
    bubbleOut = Color(0xFFD9F7D2), bubbleOutInk = Color(0xFF18222A), chipOn = Color(0xFFD9F7D2), chipOnInk = Color(0xFF047857),
    tick = Color(0xFF0284C7), danger = Color(0xFFC81E1E),
)
private val Dark = LanDropColors(
    panel = Color(0xFF141B20), bar = Color(0xFF1D262C), field = Color(0xFF27323A), foreground = Color(0xFFE7ECEF),
    muted = Color(0xFF93A1AA), divider = Color(0xFF26313A), wall = Color(0xFF0E1418), bubbleIn = Color(0xFF202B31),
    bubbleOut = Color(0xFF0A5C48), bubbleOutInk = Color(0xFFECFDF5), chipOn = Color(0xFF0D4A39), chipOnInk = Color(0xFF6EE7B7),
    tick = Color(0xFF38BDF8), danger = Color(0xFFF87171),
)

val LocalColors = staticCompositionLocalOf { Light }
val colors: LanDropColors @Composable get() = LocalColors.current

@Composable
fun LanDropTheme(content: @Composable () -> Unit) {
    val c = if (isSystemInDarkTheme()) Dark else Light
    val base = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
    // Flat: surfaces are the panel and field colours, with no tinted elevation.
    val scheme = base.copy(
        primary = c.accentFill, onPrimary = Color.White, primaryContainer = c.chipOn, onPrimaryContainer = c.chipOnInk,
        secondaryContainer = c.chipOn, onSecondaryContainer = c.chipOnInk,
        background = c.panel, onBackground = c.foreground, surface = c.panel, onSurface = c.foreground,
        surfaceVariant = c.field, onSurfaceVariant = c.muted, surfaceTint = Color.Transparent,
        surfaceContainerLowest = c.panel, surfaceContainerLow = c.panel, surfaceContainer = c.bar,
        surfaceContainerHigh = c.bar, surfaceContainerHighest = c.field, outline = c.divider, outlineVariant = c.divider,
        error = c.danger,
    )
    CompositionLocalProvider(LocalColors provides c) { MaterialTheme(colorScheme = scheme, content = content) }
}
