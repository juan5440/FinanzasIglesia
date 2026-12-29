package com.finanzasiglesia.presentation.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Navy = Color(0xFF0B2545)
val NavyDark = Color(0xFF071A33)
val NavySoft = Color(0xFF163A63)
val Gold = Color(0xFFC6A24A)
val GoldLight = Color(0xFFFBF3DD)
val Green = Color(0xFF1B7F4C)
val GreenLight = Color(0xFFE6F4EC)
val Red = Color(0xFFB3261E)
val RedLight = Color(0xFFFBE9E7)
val Ink = Color(0xFF1F2937)
val Muted = Color(0xFF5F6A7A)
val Line = Color(0xFFD0D5DD)
val PageBackground = Color(0xFFF4F6F9)
val SoftGray = Color(0xFFF2F4F7)

private val LightColors = lightColorScheme(
    primary = Navy,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6F2),
    onPrimaryContainer = NavyDark,
    secondary = Gold,
    onSecondary = NavyDark,
    secondaryContainer = GoldLight,
    onSecondaryContainer = Color(0xFF4A3A12),
    tertiary = Green,
    onTertiary = Color.White,
    tertiaryContainer = GreenLight,
    onTertiaryContainer = Color(0xFF0B3D24),
    error = Red,
    onError = Color.White,
    errorContainer = RedLight,
    onErrorContainer = Color(0xFF5F1510),
    background = PageBackground,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = SoftGray,
    onSurfaceVariant = Muted,
    outline = Line,
    outlineVariant = Color(0xFFE4E7EC)
)

private val AppTypography = Typography(
    displaySmall = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp)
)

@Composable
fun FinanzasTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = AppTypography,
        content = content
    )
}
