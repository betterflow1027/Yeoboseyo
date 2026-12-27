package com.dogyeom.yeoboseyo.core

import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/** RGB 0~255. */
data class Rgb(val r: Int, val g: Int, val b: Int)

/** HSV — h 0~360, s 0~1, v 0~1. */
data class Hsv(val h: Float, val s: Float, val v: Float)

/**
 * 1.1.0 컬러 피커의 순수 색 계산(안드로이드 의존 없음 → JVM 단위 테스트 대상).
 * 모든 색은 '#RRGGBB' 대문자 6자리 HEX 로 다룬다.
 */
object ColorMath {
    const val WHITE: Int = 0xFFFFFFFF.toInt()
    const val BLACK: Int = 0xFF000000.toInt()
    const val TEXT_DARK: Int = 0xFF111827.toInt()
    /** 포인트 버블 위 아이콘용 부드러운 오프화이트(v1.2.1) — 순백 대신 은은한 라이트 그레이. */
    const val ICON_SOFT_WHITE: Int = 0xFFE8EAEE.toInt()

    private val HEX6 = Regex("^[0-9A-Fa-f]{6}$")
    private val HEX3 = Regex("^[0-9A-Fa-f]{3}$")

    /** 입력을 '#RRGGBB' 대문자로 보정한다. '#abc' 같은 3자리도 지원, 잘못된 값은 null. */
    fun normalizeHex(raw: String?): String? {
        if (raw == null) return null
        var s = raw.trim()
        if (s.startsWith("#")) s = s.substring(1)
        s = s.trim()
        val six = when {
            HEX6.matches(s) -> s
            HEX3.matches(s) -> s.map { "$it$it" }.joinToString("")
            else -> return null
        }
        return "#" + six.uppercase(Locale.US)
    }

    fun hexToArgb(hex: String?): Int? {
        val n = normalizeHex(hex) ?: return null
        return (0xFF shl 24) or n.substring(1).toInt(16)
    }

    fun hexToRgb(hex: String?): Rgb? {
        val n = normalizeHex(hex) ?: return null
        val v = n.substring(1).toInt(16)
        return Rgb((v shr 16) and 0xFF, (v shr 8) and 0xFF, v and 0xFF)
    }

    fun rgbToHex(r: Int, g: Int, b: Int): String =
        String.format(
            Locale.US, "#%02X%02X%02X",
            r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255)
        )

    fun rgbToArgb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    fun rgbToHsv(r: Int, g: Int, b: Int): Hsv {
        val rf = r.coerceIn(0, 255) / 255f
        val gf = g.coerceIn(0, 255) / 255f
        val bf = b.coerceIn(0, 255) / 255f
        val max = maxOf(rf, gf, bf)
        val min = minOf(rf, gf, bf)
        val d = max - min
        var h = when {
            d == 0f -> 0f
            max == rf -> 60f * (((gf - bf) / d) % 6f)
            max == gf -> 60f * (((bf - rf) / d) + 2f)
            else -> 60f * (((rf - gf) / d) + 4f)
        }
        if (h < 0f) h += 360f
        val s = if (max == 0f) 0f else d / max
        return Hsv(h, s, max)
    }

    fun hsvToRgb(h: Float, s: Float, v: Float): Rgb {
        val hh = ((h % 360f) + 360f) % 360f
        val ss = s.coerceIn(0f, 1f)
        val vv = v.coerceIn(0f, 1f)
        val c = vv * ss
        val x = c * (1f - abs((hh / 60f) % 2f - 1f))
        val m = vv - c
        val (r1, g1, b1) = when {
            hh < 60f -> Triple(c, x, 0f)
            hh < 120f -> Triple(x, c, 0f)
            hh < 180f -> Triple(0f, c, x)
            hh < 240f -> Triple(0f, x, c)
            hh < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return Rgb(
            ((r1 + m) * 255f).roundToInt().coerceIn(0, 255),
            ((g1 + m) * 255f).roundToInt().coerceIn(0, 255),
            ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
        )
    }

    fun hexToHsv(hex: String?): Hsv {
        val rgb = hexToRgb(hex) ?: hexToRgb(YeoboseyoPalette.DEFAULT_HEX)!!
        return rgbToHsv(rgb.r, rgb.g, rgb.b)
    }

    /** WCAG 상대 휘도(0=검정, 1=흰색). */
    fun luminance(argb: Int): Float {
        fun lin(c: Int): Float {
            val s = c.coerceIn(0, 255) / 255f
            return if (s <= 0.03928f) s / 12.92f else ((s + 0.055f) / 1.055f).pow(2.4f)
        }
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return 0.2126f * lin(r) + 0.7152f * lin(g) + 0.0722f * lin(b)
    }

    /** 밝은 포인트 색 위에는 진한 글자, 어두운 색 위에는 흰 글자를 쓴다. */
    fun isLight(accent: Int): Boolean = luminance(accent) > 0.2f

    fun onAccent(accent: Int): Int = if (isLight(accent)) TEXT_DARK else WHITE

    /**
     * 포인트 버블 위 보이스 펄스 아이콘 색(v1.2.1) — 어두운 색 위에는 순백 대신 부드러운 오프화이트
     * (#E8EAEE), 사용자가 밝은 테마 색을 고르면 진한 글자색(TEXT_DARK)으로 자동 전환한다.
     */
    fun iconOnAccent(accent: Int): Int = if (isLight(accent)) TEXT_DARK else ICON_SOFT_WHITE

    /** WCAG 대비비(1~21) — 두 색 중 밝은 쪽과 어두운 쪽 휘도로 계산한다. */
    fun contrastRatio(a: Int, b: Int): Float {
        val la = luminance(a)
        val lb = luminance(b)
        val hi = maxOf(la, lb)
        val lo = minOf(la, lb)
        return (hi + 0.05f) / (lo + 0.05f)
    }

    /**
     * 배경색 위 작은 글자색 — 흰색(WHITE)과 진한 글자(TEXT_DARK) 중 WCAG 대비가 더 높은 쪽을 고른다.
     * v1.1.1: 스와치 번호처럼 9sp 작은 글자는 반투명(60~70%) 글자가 중간 밝기 색 위에서 3:1 아래로 묻혀
     * 보였으므로, 반투명 대신 불투명 글자로 대비가 큰 쪽을 쓴다(50색 전부 4.2:1 이상).
     */
    fun contrastInk(background: Int): Int =
        if (contrastRatio(background, WHITE) >= contrastRatio(background, TEXT_DARK)) WHITE else TEXT_DARK

    /** [from] 에 [to] 를 [ratio](0~1) 만큼 섞는다. */
    fun blend(from: Int, to: Int, ratio: Float): Int {
        val t = ratio.coerceIn(0f, 1f)
        fun ch(shift: Int): Int {
            val a = (from shr shift) and 0xFF
            val b = (to shr shift) and 0xFF
            return (a + (b - a) * t).roundToInt().coerceIn(0, 255)
        }
        return rgbToArgb(ch(16), ch(8), ch(0))
    }

    /** 밝은 화면 위 은은한 포인트 배경(흰색에 포인트 색 13%). */
    fun soft(accent: Int): Int = blend(WHITE, accent, 0.13f)

    /** 밝은 화면 위 포인트 글자색 — 밝은 포인트 색은 어둡게 눌러 가독성을 지킨다. */
    fun ink(accent: Int): Int = if (luminance(accent) > 0.3f) blend(accent, BLACK, 0.42f) else accent

    /** 짙은 캡슐(#1C2127) 위 글자·파형용 포인트 색 — 너무 어두우면 흰색 쪽으로 밝힌다. */
    fun onDark(accent: Int): Int {
        if (luminance(accent) >= 0.45f) return accent
        var t = 0.3f
        var c = blend(accent, WHITE, t)
        while (luminance(c) < 0.45f && t < 0.92f) {
            t += 0.08f
            c = blend(accent, WHITE, t)
        }
        return c
    }
}

/** 여보세요 50색 표준 팔레트 한 칸(번호 1~50 · 이름 · '#RRGGBB'). */
data class PaletteColor(val number: Int, val name: String, val hex: String) {
    val argb: Int get() = ColorMath.hexToArgb(hex) ?: ColorMath.BLACK
    val isLight: Boolean get() = ColorMath.isLight(argb)
    /** 스와치 번호 표시 색 — 스와치 배경과 대비가 가장 큰 흰색/진한 글자(불투명). */
    val numberInk: Int get() = ColorMath.contrastInk(argb)
}

/** 사용자가 확정한 50색 표준 팔레트. 기본값은 42번 차콜 그레이(#1F2937). */
object YeoboseyoPalette {
    const val SIZE = 50
    const val DEFAULT_NUMBER = 42
    const val DEFAULT_NAME = "차콜 그레이"
    const val DEFAULT_HEX = "#1F2937"
    const val CUSTOM_NAME = "사용자 지정"

    val colors: List<PaletteColor> = listOf(
        PaletteColor(1, "인디고 블루", "#4F46E5"),
        PaletteColor(2, "로열 블루", "#2563EB"),
        PaletteColor(3, "코발트", "#1D4ED8"),
        PaletteColor(4, "스카이 블루", "#0284C7"),
        PaletteColor(5, "시안 블루", "#0EA5E9"),
        PaletteColor(6, "딥 네이비", "#1E3A8A"),
        PaletteColor(7, "슬레이트 블루", "#475569"),
        PaletteColor(8, "페리윙클", "#6366F1"),
        PaletteColor(9, "아이스 블루", "#38BDF8"),
        PaletteColor(10, "미드나잇", "#0F172A"),
        PaletteColor(11, "바이올렛", "#7C3AED"),
        PaletteColor(12, "일렉트릭 퍼플", "#8B5CF6"),
        PaletteColor(13, "딥 퍼플", "#5B21B6"),
        PaletteColor(14, "라벤더", "#A78BFA"),
        PaletteColor(15, "푸시아", "#C026D3"),
        PaletteColor(16, "마젠타", "#DB2777"),
        PaletteColor(17, "로즈 핑크", "#E11D48"),
        PaletteColor(18, "베리 레드", "#BE123C"),
        PaletteColor(19, "블러시 핑크", "#F43F5E"),
        PaletteColor(20, "플럼", "#701A75"),
        PaletteColor(21, "크림슨", "#DC2626"),
        PaletteColor(22, "버밀리온", "#EA580C"),
        PaletteColor(23, "코랄 오렌지", "#F97316"),
        PaletteColor(24, "텐저린", "#FB923C"),
        PaletteColor(25, "살몬 코랄", "#F87171"),
        PaletteColor(26, "테라코타", "#C2410C"),
        PaletteColor(27, "브릭 레드", "#991B1B"),
        PaletteColor(28, "앰버 골드", "#D97706"),
        PaletteColor(29, "머스타드", "#CA8A04"),
        PaletteColor(30, "허니 옐로우", "#EAB308"),
        PaletteColor(31, "틸 블루", "#0D9488"),
        PaletteColor(32, "딥 틸", "#0F766E"),
        PaletteColor(33, "터쿼이즈", "#06B6D4"),
        PaletteColor(34, "아쿠아 민트", "#14B8A6"),
        PaletteColor(35, "에메랄드", "#059669"),
        PaletteColor(36, "포레스트", "#166534"),
        PaletteColor(37, "세이지 그린", "#4D7C0F"),
        PaletteColor(38, "올리브", "#65A30D"),
        PaletteColor(39, "제이드", "#10B981"),
        PaletteColor(40, "다크 에메랄드", "#065F46"),
        PaletteColor(41, "슬레이트 블랙", "#111827"),
        PaletteColor(42, "차콜 그레이", "#1F2937"),
        PaletteColor(43, "그래파이트", "#374151"),
        PaletteColor(44, "스틸 그레이", "#6B7280"),
        PaletteColor(45, "웜 타우프", "#78716C"),
        PaletteColor(46, "에스프레소", "#451A03"),
        PaletteColor(47, "모카 브라운", "#78350F"),
        PaletteColor(48, "구리 브론즈", "#B45309"),
        PaletteColor(49, "딥 버건디", "#881337"),
        PaletteColor(50, "옵시디언", "#09090B")
    )

    val default: PaletteColor get() = byNumber(DEFAULT_NUMBER)!!

    fun byNumber(n: Int): PaletteColor? = colors.firstOrNull { it.number == n }

    fun byHex(hex: String?): PaletteColor? {
        val n = ColorMath.normalizeHex(hex) ?: return null
        return colors.firstOrNull { it.hex == n }
    }

    /** HEX 에 맞는 표준 팔레트 이름, 없으면 '사용자 지정'. */
    fun nameFor(hex: String?): String = byHex(hex)?.name ?: CUSTOM_NAME

    /** 목록·설정 카드에 보여 줄 '이름 · #HEX' 문구. */
    fun labelFor(hex: String?): String {
        val n = ColorMath.normalizeHex(hex) ?: DEFAULT_HEX
        return "${nameFor(n)} · $n"
    }
}

/** 최근에 사용한 색상(최대 5개, 최신이 맨 앞) — 순수 로직. */
object ColorHistoryOps {
    const val MAX = 5

    fun touch(current: List<String>, hex: String): List<String> {
        val norm = ColorMath.normalizeHex(hex) ?: return sanitize(current)
        val rest = current.mapNotNull { ColorMath.normalizeHex(it) }.filter { it != norm }
        return (listOf(norm) + rest).take(MAX)
    }

    fun sanitize(list: List<String>): List<String> {
        val out = ArrayList<String>()
        for (raw in list) {
            val n = ColorMath.normalizeHex(raw) ?: continue
            if (n !in out) out.add(n)
            if (out.size >= MAX) break
        }
        return out
    }
}

/** 공유 UI 방식 — 한 손 부채꼴 다이얼(기본) 또는 기존 하단 캡슐. */
enum class ShareUiMode(val token: String, val label: String) {
    DIAL("DIAL", "한 손 다이얼"),
    CAPSULE("CAPSULE", "하단 캡슐");

    companion object {
        fun fromToken(token: String?): ShareUiMode =
            entries.firstOrNull { it.token.equals(token?.trim(), ignoreCase = true) } ?: DIAL
    }
}
