package com.tonereset.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object ToneColors {
    val Background = Color(0xFF0B1218)
    val Surface = Color(0xFF131E29)
    val SurfaceElevated = Color(0xFF1A2836)
    val Outline = Color(0xFF283A4B)
    val TextPrimary = Color(0xFFE8F0F6)
    val TextSecondary = Color(0xFF93A7B8)
    val CyanLower = Color(0xFF4DD0E1)
    val AmberCenter = Color(0xFFFFB74D)
    val LavenderUpper = Color(0xFF9FA8DA)
    val EmeraldActive = Color(0xFF66BB6A)
    val CoralDanger = Color(0xFFE57373)
}

private val DarkScheme = darkColorScheme(
    primary = ToneColors.CyanLower,
    onPrimary = Color(0xFF062026),
    secondary = ToneColors.AmberCenter,
    onSecondary = Color(0xFF281800),
    tertiary = ToneColors.LavenderUpper,
    background = ToneColors.Background,
    onBackground = ToneColors.TextPrimary,
    surface = ToneColors.Surface,
    onSurface = ToneColors.TextPrimary,
    surfaceVariant = ToneColors.SurfaceElevated,
    onSurfaceVariant = ToneColors.TextSecondary,
    outline = ToneColors.Outline,
    error = ToneColors.CoralDanger
)

private val ToneTypography = Typography(
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontSize = 17.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium
    )
)

@Composable
fun ToneResetTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkScheme,
        typography = ToneTypography,
        content = content
    )
}
