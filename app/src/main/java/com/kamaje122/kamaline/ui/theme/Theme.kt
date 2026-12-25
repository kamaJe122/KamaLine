package com.kamaje122.kamaline.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kamaje122.kamaline.data.AppSettings
import com.kamaje122.kamaline.data.Theme
import com.kamaje122.kamaline.km

val KmGreen = Color(0xFF06C755)
val KmRed = Color(0xFFE53935)
val KmAmber = Color(0xFFFB8C00)

val LocalKm = staticCompositionLocalOf { AppSettings() }

private val Light = lightColorScheme(primary = Color(0xFF00873A), secondary = KmGreen)
private val Dark = darkColorScheme(primary = KmGreen, secondary = Color(0xFF7BE0A2))

/** 大太陽下：純白底、純黑字、粗框線。 */
private val Contrast = lightColorScheme(
    primary = Color(0xFF004D1F), onPrimary = Color.White, secondary = Color.Black, onSecondary = Color.White,
    background = Color.White, onBackground = Color.Black, surface = Color.White, onSurface = Color.Black,
    surfaceVariant = Color(0xFFF2F2F2), onSurfaceVariant = Color.Black, outline = Color.Black, outlineVariant = Color.Black,
    surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFF2F2F2), surfaceContainerHighest = Color(0xFFECECEC), surfaceContainerLow = Color.White,
    primaryContainer = Color(0xFFFFEB3B), onPrimaryContainer = Color.Black, secondaryContainer = Color(0xFFFFEB3B), onSecondaryContainer = Color.Black,
    error = Color(0xFFB00000),
)

/** 夜間紅光：只用紅色系，不影響眼睛的夜間視力。 */
private val Red = darkColorScheme(
    primary = Color(0xFFFF5252), onPrimary = Color.Black, secondary = Color(0xFFD32F2F), onSecondary = Color.Black, tertiary = Color(0xFFFF5252),
    background = Color.Black, onBackground = Color(0xFFFF5252), surface = Color.Black, onSurface = Color(0xFFFF5252),
    surfaceVariant = Color(0xFF1C0000), onSurfaceVariant = Color(0xFFE04848), outline = Color(0xFF8E2020), outlineVariant = Color(0xFF4A0000),
    surfaceContainer = Color(0xFF120000), surfaceContainerHigh = Color(0xFF1C0000), surfaceContainerHighest = Color(0xFF260000), surfaceContainerLow = Color(0xFF0A0000),
    primaryContainer = Color(0xFF3A0000), onPrimaryContainer = Color(0xFFFF8080), secondaryContainer = Color(0xFF3A0000), onSecondaryContainer = Color(0xFFFF8080),
    error = Color(0xFFFF8A80), errorContainer = Color(0xFF4A0000), onErrorContainer = Color(0xFFFF8A80),
)

private fun ColorScheme.accent(argb: Int, dark: Boolean): ColorScheme {
    val c = Color(argb)
    val main = if (dark) lerp(c, Color.White, 0.35f) else lerp(c, Color.Black, 0.2f)
    val box = if (dark) lerp(c, Color.Black, 0.6f) else lerp(c, Color.White, 0.8f)
    return copy(
        primary = main, onPrimary = if (dark) Color.Black else Color.White, secondary = main, tertiary = main,
        primaryContainer = box, onPrimaryContainer = if (dark) Color.White else Color.Black,
        secondaryContainer = box, onSecondaryContainer = if (dark) Color.White else Color.Black,
    )
}

@Composable
fun KamaLineTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val s by ctx.km.settings.state.collectAsStateWithLifecycle()
    val dark = when (s.theme) { Theme.LIGHT, Theme.CONTRAST -> false; Theme.DARK, Theme.RED -> true; else -> isSystemInDarkTheme() }
    val scheme = when {
        s.theme == Theme.CONTRAST -> Contrast
        s.theme == Theme.RED -> Red
        s.accent != 0 -> (if (dark) Dark else Light).accent(s.accent, dark)
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> Dark
        else -> Light
    }
    val d = LocalDensity.current
    CompositionLocalProvider(LocalKm provides s, LocalDensity provides Density(d.density, d.fontScale * s.fontScale)) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
