package com.dogyeom.yeoboseyo.overlay

import android.graphics.Path

/**
 * 버블·다이얼 중심의 '보이스 펄스 라인' 아이콘(v1.2.1) — 스탠드 마이크를 대신하는 정적인 파형 글리프.
 *
 *  꼭짓점 좌표는 버블 반지름 R 기준 비율(화면 좌표, +y 아래)이며 둥근 선 끝(Cap.ROUND)·둥근 이음(Join.ROUND),
 *  선 두께 약 0.095R 로 그린다. 색은 [com.dogyeom.yeoboseyo.core.ColorMath.iconOnAccent] 로 정한다
 *  (어두운 테마 → 부드러운 오프화이트 #E8EAEE, 밝은 테마 → 진한 글자색 자동 전환).
 */
internal object VoicePulseIcon {

    /** 파형 꼭짓점 (x, y) 비율 — R 기준. */
    val POINTS: FloatArray = floatArrayOf(
        -0.48f, 0f,
        -0.26f, 0f,
        -0.14f, -0.34f,
        -0.01f, 0.38f,
        0.12f, -0.24f,
        0.24f, 0.14f,
        0.34f, 0f,
        0.48f, 0f
    )

    /** 선 두께(반지름 대비). */
    const val STROKE_FACTOR = 0.095f

    /** 꼭짓점 개수. */
    val POINT_COUNT: Int get() = POINTS.size / 2

    /** 중심 (cx, cy), 반지름 radius 인 버블 안의 파형 경로를 [path] 에 만든다. */
    fun buildPath(path: Path, cx: Float, cy: Float, radius: Float) {
        path.reset()
        path.moveTo(cx + POINTS[0] * radius, cy + POINTS[1] * radius)
        var i = 2
        while (i < POINTS.size) {
            path.lineTo(cx + POINTS[i] * radius, cy + POINTS[i + 1] * radius)
            i += 2
        }
    }

    /** 선 두께(px). */
    fun strokeWidth(radius: Float): Float = radius * STROKE_FACTOR
}
