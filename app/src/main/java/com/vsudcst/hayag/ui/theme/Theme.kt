package com.vsudcst.hayag.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Design tokens aligned with glass-squid-web/assets/design/tokens.css
private val OceanTeal50 = Color(0xFFF0FDFA)
private val OceanTeal100 = Color(0xFFCCFBF1)
private val OceanTeal300 = Color(0xFF5EEAD4)
private val OceanTeal400 = Color(0xFF2DD4BF)
private val OceanTeal600 = Color(0xFF0D9488)
private val OceanTeal800 = Color(0xFF115E59)
private val OceanTeal950 = Color(0xFF042F2E)
private val DashboardTeal = Color(0xFF075B58)

private val WarmSand100 = Color(0xFFFAEFDF)
private val WarmSand400 = Color(0xFFE1A555)
private val WarmSand600 = Color(0xFFC27120)
private val WarmSand800 = Color(0xFF7F461F)
private val WarmSand950 = Color(0xFF371D0D)

private val Slate50 = Color(0xFFF8FAFC)
private val Slate100 = Color(0xFFF1F5F9)
private val Slate200 = Color(0xFFE2E8F0)
private val Slate300 = Color(0xFFCBD5E1)
private val Slate600 = Color(0xFF475569)
private val Slate700 = Color(0xFF334155)
private val Slate800 = Color(0xFF1E293B)
private val Slate900 = Color(0xFF0F172A)
private val Slate950 = Color(0xFF020617)

private val ErrorRed = Color(0xFFDC2626)
private val ErrorRedLight = Color(0xFFFEE2E2)
private val ErrorRedDark = Color(0xFF7F1D1D)
private val ErrorRedSoft = Color(0xFFF87171)

private val HayagLightColorScheme = lightColorScheme(
    primary = OceanTeal600,
    onPrimary = Color.White,
    primaryContainer = OceanTeal100,
    onPrimaryContainer = OceanTeal950,
    secondary = WarmSand600,
    onSecondary = Color.White,
    secondaryContainer = WarmSand100,
    onSecondaryContainer = WarmSand950,
    tertiary = DashboardTeal,
    onTertiary = Color.White,
    tertiaryContainer = OceanTeal50,
    onTertiaryContainer = OceanTeal950,
    background = Slate50,
    onBackground = Slate900,
    surface = Color.White,
    onSurface = Slate900,
    surfaceVariant = Slate100,
    onSurfaceVariant = Slate600,
    outline = Slate300,
    outlineVariant = Slate200,
    error = ErrorRed,
    onError = Color.White,
    errorContainer = ErrorRedLight,
    onErrorContainer = ErrorRedDark,
)

private val HayagDarkColorScheme = darkColorScheme(
    primary = OceanTeal400,
    onPrimary = OceanTeal950,
    primaryContainer = OceanTeal800,
    onPrimaryContainer = OceanTeal100,
    secondary = WarmSand400,
    onSecondary = WarmSand950,
    secondaryContainer = WarmSand800,
    onSecondaryContainer = WarmSand100,
    tertiary = OceanTeal300,
    onTertiary = OceanTeal950,
    background = Slate950,
    onBackground = Slate50,
    surface = Slate900,
    onSurface = Slate50,
    surfaceVariant = Slate800,
    onSurfaceVariant = Slate300,
    outline = Slate600,
    outlineVariant = Slate700,
    error = ErrorRedSoft,
    onError = Color(0xFF450A0A),
    errorContainer = ErrorRedDark,
    onErrorContainer = ErrorRedLight,
)

@Composable
fun HayagTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) HayagDarkColorScheme else HayagLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}
