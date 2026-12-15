package com.polemarxos.eortologio.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.polemarxos.eortologio.data.Fast
import com.polemarxos.eortologio.store.ThemeMode

/** Byzantine palette: deep red, gold, parchment. */
object Byz {
    val red = Color(0xFF8E1B2C)
    val redDark = Color(0xFF5E0F1B)
    val gold = Color(0xFFC9A24A)
    val goldLight = Color(0xFFE8C878)
    val parchment = Color(0xFFFBF6EC)
    val ink = Color(0xFF2A1A12)
}

val LightColors = lightColorScheme(
    primary = Byz.red, onPrimary = Color.White,
    primaryContainer = Color(0xFFF6DCD9), onPrimaryContainer = Byz.redDark,
    secondary = Color(0xFF9A7420), onSecondary = Color.White,
    secondaryContainer = Color(0xFFF5E6C2), onSecondaryContainer = Color(0xFF3D2C05),
    tertiary = Color(0xFF2F5D7C), tertiaryContainer = Color(0xFFD5E6F2),
    background = Byz.parchment, onBackground = Byz.ink,
    surface = Byz.parchment, onSurface = Byz.ink,
    surfaceVariant = Color(0xFFF1E7D4), onSurfaceVariant = Color(0xFF5B4A3B),
    surfaceContainer = Color(0xFFF4EBDB), surfaceContainerHigh = Color(0xFFEFE4D0), surfaceContainerLow = Color(0xFFF8F1E4),
    surfaceContainerHighest = Color(0xFFEADFC9), surfaceContainerLowest = Color.White,
    outline = Color(0xFFB9A88F), outlineVariant = Color(0xFFDCCDB3),
)

val DarkColors = darkColorScheme(
    primary = Byz.goldLight, onPrimary = Color(0xFF3A2A00),
    primaryContainer = Color(0xFF5E1420), onPrimaryContainer = Color(0xFFFFDADB),
    secondary = Color(0xFFE6A6A6), onSecondary = Color(0xFF4A1016),
    secondaryContainer = Color(0xFF4A3A14), onSecondaryContainer = Color(0xFFF5E1A8),
    tertiary = Color(0xFF9CC7E4), tertiaryContainer = Color(0xFF1F3B50),
    background = Color(0xFF17110F), onBackground = Color(0xFFF1E6D8),
    surface = Color(0xFF17110F), onSurface = Color(0xFFF1E6D8),
    surfaceVariant = Color(0xFF2C221D), onSurfaceVariant = Color(0xFFD5C4B2),
    surfaceContainer = Color(0xFF231A16), surfaceContainerHigh = Color(0xFF2B211C), surfaceContainerLow = Color(0xFF1D1613),
    surfaceContainerHighest = Color(0xFF342923), surfaceContainerLowest = Color(0xFF120D0B),
    outline = Color(0xFF8A7A6A), outlineVariant = Color(0xFF4A3D34),
)

private val serif = FontFamily.Serif
val AppTypography = Typography().let { t ->
    t.copy(
        headlineMedium = t.headlineMedium.copy(fontFamily = serif, fontWeight = FontWeight.SemiBold),
        headlineSmall = t.headlineSmall.copy(fontFamily = serif, fontWeight = FontWeight.SemiBold),
        titleLarge = t.titleLarge.copy(fontFamily = serif, fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontFamily = serif, fontWeight = FontWeight.SemiBold),
    )
}

val LocalDark = staticCompositionLocalOf { false }

@Composable
fun isDark(mode: ThemeMode) = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun AppTheme(dark: Boolean, content: @Composable () -> Unit) {
    val scheme: ColorScheme = if (dark) DarkColors else LightColors
    androidx.compose.runtime.CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, content = content)
    }
}

/** Fasting colours, the same in the month grid, the legend and the day card. */
@Composable
fun fastColor(f: Fast): Color {
    val dark = LocalDark.current
    return when (f) {
        Fast.NONE -> if (dark) Color(0xFF7BC47F) else Color(0xFF3E8E41)
        Fast.DAIRY -> if (dark) Color(0xFFE7D37A) else Color(0xFFB59A1C)
        Fast.FISH -> if (dark) Color(0xFF7FB6E6) else Color(0xFF2D6FA8)
        Fast.ROE -> if (dark) Color(0xFFE8A36B) else Color(0xFFC0661E)
        Fast.OIL -> if (dark) Color(0xFFD9B95C) else Color(0xFF9A7420)
        Fast.STRICT -> if (dark) Color(0xFFE57C7C) else Color(0xFFB3261E)
    }
}

val SmallCaps = TextStyle(fontSize = 12.sp, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold)
