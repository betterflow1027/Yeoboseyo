package com.dogyeom.yeoboseyo.core

/**
 * v1.5.0 귀여운 타란툴라 스킨 2종 — 드래그 거미·혼자 산책 모드에서 쓰는 비트맵.
 *
 *  - [REDKNEE] 레드니(기본): 검은 몸에 주황·빨강 무릎 무늬.
 *  - [SAPPHIRE] 사파이어 블루: 파랑·금색 무릎 무늬.
 *
 * 두 비트맵 모두 **귀여운 눈이 이미지 아래쪽(+Y)을 향한다** — 회전 기준은 [SpiderWebGeometry.targetRotationDeg]
 * (`atan2(vy, vx) − 90°`) 다.
 */
enum class SpiderSkin(val key: String, val label: String) {
    REDKNEE("redknee", "레드니"),
    SAPPHIRE("sapphire", "사파이어 블루");

    companion object {
        val DEFAULT: SpiderSkin = REDKNEE
        val DEFAULT_KEY: String = REDKNEE.key

        /** 저장된 키 → 스킨. 모르는 값·빈 값은 기본(레드니)으로 안전 복원. */
        fun fromKey(raw: String?): SpiderSkin {
            val k = raw?.trim()?.lowercase() ?: return DEFAULT
            return entries.firstOrNull { it.key == k } ?: DEFAULT
        }

        fun allKeys(): List<String> = entries.map { it.key }
    }
}
