package com.dogyeom.yeoboseyo.core

/**
 * v1.5.4 하이브리드 타란툴라 — 사용자가 고른 테마 컬러(`accentColorHex` · `bubbleColor`) 하나로
 * 3단 마스크(바디 · 포인트 · 순백/눈/외곽선)를 실시간 합성할 때 쓰는 색 계산(순수 Kotlin).
 *
 *  - **딥 테마 바디**: 입력 색의 색상(H)은 그대로 두고, 채도 S 를 0.45~0.60 · 명도 V 를 0.18~0.26 으로 눌러
 *    고급스러운 딥 다크틸/딥 플럼/딥 옥스블러드/딥 에스프레소 톤을 만든다.
 *  - **쨍한 포인트(등 쉐브론 + 다리 관절링)**: S ≥ 0.72 · V ≥ 0.88 로 명도를 끌어올려 선명하게.
 *  - **무채색(차콜·검정·흰색·회색) 폴백**: 기본 차콜 바디 `#1F2937` + 세련된 코랄 오렌지 포인트 `#FF7A4A`.
 *  - 순백 줄무늬 · 유광 검은 눈 · 외곽선은 틴트하지 않고 오버레이로 맨 위에 올린다.
 */
data class HybridColors(
    val bodyArgb: Int,
    val accentArgb: Int,
    val achromaticFallback: Boolean
) {
    val bodyHex: String get() = ColorMath.rgbToHex((bodyArgb shr 16) and 0xFF, (bodyArgb shr 8) and 0xFF, bodyArgb and 0xFF)
    val accentHex: String get() = ColorMath.rgbToHex((accentArgb shr 16) and 0xFF, (accentArgb shr 8) and 0xFF, accentArgb and 0xFF)
}

object HybridTintSpec {
    /** 절대 채도(max−min)/255 이 이보다 낮으면 무채색으로 본다(차콜 #1F2937 ≈ 0.094). */
    const val CHROMA_MIN = 0.12f
    /** 너무 어두운 색(검정)은 무채색 폴백. */
    const val VALUE_MIN = 0.08f

    const val BODY_S_MIN = 0.45f
    const val BODY_S_MAX = 0.60f
    /** 딥 바디 명도 범위 — 스펙: 약 0.18~0.26. */
    const val BODY_V_MIN = 0.18f
    const val BODY_V_MAX = 0.26f
    /** 입력색 명도가 낮은 쪽(0.42)은 바디 V 최대, 밝은 쪽(0.95)은 최소로 매핑. */
    const val BODY_V_INPUT_LO = 0.42f
    const val BODY_V_INPUT_HI = 0.95f
    /** 입력 채도가 0.45→0.95 로 갈수록 바디 채도 0.45→0.60. */
    const val BODY_S_INPUT_LO = 0.45f
    const val BODY_S_INPUT_HI = 0.95f

    const val ACCENT_S_MIN = 0.72f
    const val ACCENT_V_MIN = 0.88f

    /** 무채색 폴백 — 기본 차콜 바디 + 세련된 코랄 오렌지 포인트. */
    const val FALLBACK_BODY_HEX = "#1F2937"
    const val FALLBACK_ACCENT_HEX = "#FF7A4A"
}

object HybridTint {

    fun fallbackColors(): HybridColors = HybridColors(
        bodyArgb = ColorMath.hexToArgb(HybridTintSpec.FALLBACK_BODY_HEX)!!,
        accentArgb = ColorMath.hexToArgb(HybridTintSpec.FALLBACK_ACCENT_HEX)!!,
        achromaticFallback = true
    )

    /** '#RRGGBB' → 하이브리드 3단 합성 색. 잘못된 값은 기본 차콜 폴백. */
    fun colorsForHex(hex: String?): HybridColors {
        val rgb = ColorMath.hexToRgb(hex) ?: return fallbackColors()
        return colorsForRgb(rgb)
    }

    /** ARGB 정수 → 하이브리드 3단 합성 색(알파는 무시). */
    fun colorsForArgb(argb: Int): HybridColors =
        colorsForRgb(Rgb((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF))

    /** RGB → 하이브리드 바디·포인트 색. */
    fun colorsForRgb(rgb: Rgb): HybridColors {
        val r = rgb.r.coerceIn(0, 255)
        val g = rgb.g.coerceIn(0, 255)
        val b = rgb.b.coerceIn(0, 255)
        val mx = maxOf(r, g, b)
        val mn = minOf(r, g, b)
        val chroma = (mx - mn) / 255f
        val hsv = ColorMath.rgbToHsv(r, g, b)
        if (chroma < HybridTintSpec.CHROMA_MIN || hsv.v < HybridTintSpec.VALUE_MIN) return fallbackColors()

        val sT = ((hsv.s - HybridTintSpec.BODY_S_INPUT_LO) /
            (HybridTintSpec.BODY_S_INPUT_HI - HybridTintSpec.BODY_S_INPUT_LO)).coerceIn(0f, 1f)
        val vT = ((hsv.v - HybridTintSpec.BODY_V_INPUT_LO) /
            (HybridTintSpec.BODY_V_INPUT_HI - HybridTintSpec.BODY_V_INPUT_LO)).coerceIn(0f, 1f)
        val bodyS = lerp(HybridTintSpec.BODY_S_MIN, HybridTintSpec.BODY_S_MAX, sT)
        val bodyV = lerp(HybridTintSpec.BODY_V_MAX, HybridTintSpec.BODY_V_MIN, vT)
        val accentS = maxOf(HybridTintSpec.ACCENT_S_MIN, hsv.s.coerceIn(0f, 1f))
        val accentV = maxOf(HybridTintSpec.ACCENT_V_MIN, hsv.v.coerceIn(0f, 1f))

        val body = ColorMath.hsvToRgb(hsv.h, bodyS, bodyV)
        val accent = ColorMath.hsvToRgb(hsv.h, accentS, accentV)
        return HybridColors(
            bodyArgb = ColorMath.rgbToArgb(body.r, body.g, body.b),
            accentArgb = ColorMath.rgbToArgb(accent.r, accent.g, accent.b),
            achromaticFallback = false
        )
    }

    /** 채도가 너무 낮거나(차콜·회색) 거의 검정이면 무채색으로 본다. */
    fun isAchromatic(rgb: Rgb): Boolean {
        val mx = maxOf(rgb.r, rgb.g, rgb.b)
        val mn = minOf(rgb.r, rgb.g, rgb.b)
        val chroma = (mx - mn) / 255f
        val v = mx / 255f
        return chroma < HybridTintSpec.CHROMA_MIN || v < HybridTintSpec.VALUE_MIN
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t.coerceIn(0f, 1f)
}
