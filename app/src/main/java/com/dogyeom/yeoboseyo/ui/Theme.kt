package com.dogyeom.yeoboseyo.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dogyeom.yeoboseyo.core.ColorMath
import com.dogyeom.yeoboseyo.core.YeoboseyoPalette

/** 1.1.0 테마 — 기본 포인트는 42번 차콜 그레이(#1F2937), 나머지는 중립 회색 계열. */
object YeoColors {
    val Bg = Color(0xFFF5F6F8)
    val Surface = Color.White
    val SurfaceAlt = Color(0xFFEEF0F3)
    val TabTrack = Color(0xFFE9EBEE)
    val TextMain = Color(0xFF111827)
    val TextDim = Color(0xFF6B7280)
    val TextFaint = Color(0xFF9CA3AF)
    val Outline = Color(0xFFE7E9ED)
    val Amber = Color(0xFFD97706)
    val AmberSoft = Color(0xFFFEF3C7)
    val Red = Color(0xFFEF4444)
    val SwitchOff = Color(0xFFD1D5DB)
    val SliderOff = Color(0xFFDDE1E6)
}

/** 현재 테마 포인트 색에서 파생한 역할별 색. */
data class YeoAccent(
    /** 포인트 원색(버블·스위치·강조 배경). */
    val base: Color,
    /** 밝은 화면 위 포인트 글자·아이콘(밝은 색은 어둡게 눌러 가독성 확보). */
    val ink: Color,
    /** 밝은 카드 위 은은한 포인트 배경. */
    val soft: Color,
    /** 포인트 배경 위 글자색(흰색 또는 진한 색). */
    val onBase: Color,
    /** 정규화된 '#RRGGBB'. */
    val hex: String
)

fun accentFromHex(hex: String?): YeoAccent {
    val norm = ColorMath.normalizeHex(hex) ?: YeoboseyoPalette.DEFAULT_HEX
    val argb = ColorMath.hexToArgb(norm) ?: ColorMath.hexToArgb(YeoboseyoPalette.DEFAULT_HEX)!!
    return YeoAccent(
        base = Color(argb),
        ink = Color(ColorMath.ink(argb)),
        soft = Color(ColorMath.soft(argb)),
        onBase = Color(ColorMath.onAccent(argb)),
        hex = norm
    )
}

val LocalYeoAccent = staticCompositionLocalOf { accentFromHex(YeoboseyoPalette.DEFAULT_HEX) }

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
fun YeoboseyoTheme(
    accentHex: String = YeoboseyoPalette.DEFAULT_HEX,
    content: @Composable () -> Unit
) {
    val accent = remember(accentHex) { accentFromHex(accentHex) }
    val scheme = lightColorScheme(
        primary = accent.base,
        onPrimary = accent.onBase,
        secondary = accent.ink,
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
    CompositionLocalProvider(LocalYeoAccent provides accent) {
        MaterialTheme(
            colorScheme = scheme,
            typography = typography,
            shapes = shapes,
            content = content
        )
    }
}
