package com.dogyeom.yeoboseyo.core

/** R·G·B 세 입력칸이 모두 유효할 때의 결과. */
data class RgbCommit(val hex: String, val hsv: Hsv)

/** `완료` 를 눌렀을 때 확정되는 색과 갱신된 최근 색 목록. */
data class ColorConfirm(val hex: String, val recentColors: List<String>)

/**
 * v1.2.0 인앱 컬러 피커 모달의 입력 처리(순수 로직).
 *  - `#HEX` 입력칸: 앞뒤 공백 제거·7자 제한 → 완전한 색일 때만 후보에 반영.
 *  - `R·G·B` 입력칸: 숫자만·3자리 제한 → 세 값이 모두 0~255 일 때만 후보에 반영.
 *  - `완료`: 후보를 정규화해 확정하고 최근 색 1순위로 올린다(잘못된 후보는 저장하지 않는다).
 *  - `취소`·뒤로 가기·스크림 탭: [dismissed] — 후보를 버리고 원래 색을 유지한다.
 */
object ColorPickerOps {

    fun cleanHexDraft(raw: String): String = raw.trim().take(7)

    /** `#HEX` 입력칸 초안이 완전한 색이면 정규화된 '#RRGGBB', 아니면 null. */
    fun hexFromDraft(cleaned: String): String? = ColorMath.normalizeHex(cleaned)

    fun cleanChannelDraft(raw: String): String = raw.filter { it.isDigit() }.take(3)

    /** R·G·B 세 입력칸이 모두 0~255 이면 색·HSV 를 돌려준다(아니면 null → 후보 유지). */
    fun rgbCommit(rDraft: String, gDraft: String, bDraft: String): RgbCommit? {
        val r = rDraft.toIntOrNull() ?: return null
        val g = gDraft.toIntOrNull() ?: return null
        val b = bDraft.toIntOrNull() ?: return null
        if (r !in 0..255 || g !in 0..255 || b !in 0..255) return null
        return RgbCommit(ColorMath.rgbToHex(r, g, b), ColorMath.rgbToHsv(r, g, b))
    }

    /** `완료` 버튼: 후보 색을 정규화하고 최근 색 목록에 1순위로 올린다. 잘못된 색이면 null(저장하지 않음). */
    fun confirm(candidateHex: String, recentColors: List<String>): ColorConfirm? {
        val hex = ColorMath.normalizeHex(candidateHex) ?: return null
        return ColorConfirm(hex, ColorHistoryOps.touch(recentColors, hex))
    }

    /** `취소`·뒤로 가기·스크림 탭으로 닫았을 때 유지되는 색 — 후보와 무관하게 원래 색을 돌려준다. */
    fun dismissed(originalHex: String): String =
        ColorMath.normalizeHex(originalHex) ?: YeoboseyoPalette.DEFAULT_HEX
}
