package com.dogyeom.yeoboseyo.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 목업(voice-bubble-mockup-v2.png) 3번 설정의 클린 One UI 팔레트. */
object YeoColors {
    val Bg = Color(0xFFF4F7F5)
    val Surface = Color.White
    val SurfaceAlt = Color(0xFFEDF3EF)
    val TabTrack = Color(0xFFE7EEEA)
    val Green = Color(0xFF22C55E)
    val GreenDark = Color(0xFF15803D)
    val GreenSoft = Color(0xFFDCFCE7)
    val TextMain = Color(0xFF111827)
    val TextDim = Color(0xFF6B7280)
    val TextFaint = Color(0xFF9CA3AF)
    val Outline = Color(0xFFE6ECE8)
    val Amber = Color(0xFFD97706)
    val AmberSoft = Color(0xFFFEF3C7)
    val Red = Color(0xFFEF4444)
    val SwitchOff = Color(0xFFD1D5DB)
}

private val lightColors = lightColorScheme(
    primary = YeoColors.Green,
    onPrimary = Color.White,
    secondary = YeoColors.GreenDark,
    onSecondary = Color.White,
    background = YeoColors.Bg,
    onBackground = YeoColors.TextMain,
    surface = YeoColors.Surface,
    onSurface = YeoColors.TextMain,
    surfaceVariant = YeoColors.SurfaceAlt,
    onSurfaceVariant = YeoColors.TextDim,
    outline = YeoColors.Outline,
    error = YeoColors.Red,
    onError = Color.White
)

private val typography = Typography(
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = YeoColors.TextMain),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = YeoColors.TextMain),
    bodyMedium = TextStyle(fontSize = 14.sp, color = YeoColors.TextMain),
    bodySmall = TextStyle(fontSize = 12.sp, color = YeoColors.TextDim),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
)

private val shapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp)
)

@Composable
fun YeoboseyoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColors,
        typography = typography,
        shapes = shapes,
        content = content
    )
}
