package com.vsudcst.hayag.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Design tokens aligned with glass-squid-web/assets/design/tokens.css
private val OceanTeal50 = Color(0xFFF0FDFA)
private val OceanTeal100 = Color(0xFFCCFBF1)
private val OceanTeal400 = Color(0xFF2DD4BF)
private val OceanTeal700 = Color(0xFF0F766E)
private val OceanTeal800 = Color(0xFF115E59)
private val OceanTeal950 = Color(0xFF042F2E)
private val DashboardTeal = Color(0xFF075B58)

private val WarmSand100 = Color(0xFFFAEFDF)
private val WarmSand400 = Color(0xFFE1A555)
private val WarmSand600 = Color(0xFFC27120)
private val WarmSand800 = Color(0xFF7F461F)
private val WarmSand950 = Color(0xFF371D0D)

private val Slate50 = Color(0xFFF8FAFC)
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
    primary = OceanTeal700,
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
    background = Color.White,
    onBackground = Slate900,
    surface = Color.White,
    onSurface = Slate900,
    surfaceVariant = Slate50,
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
    tertiary = DashboardTeal,
    onTertiary = Color.White,
    tertiaryContainer = DashboardTeal,
    onTertiaryContainer = OceanTeal50,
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

private val HayagTypography = Typography(
    displayMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 52.sp,
        lineHeight = 59.sp,
        lineBreak = LineBreak.Heading,
        letterSpacing = (-1.8).sp,
    ),
    displaySmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 38.sp,
        lineHeight = 44.sp,
        lineBreak = LineBreak.Heading,
        letterSpacing = (-1.3).sp,
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.6).sp,
    ),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 23.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
)

private val HayagShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
)

@Composable
fun HayagTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) HayagDarkColorScheme else HayagLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = HayagTypography,
        shapes = HayagShapes,
        content = content,
    )
}
