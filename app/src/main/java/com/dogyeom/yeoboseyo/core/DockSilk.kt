package com.dogyeom.yeoboseyo.core

/**
 * v1.5.4 벽에 은은한 실크 2~3가닥이 걸린 물방울 도킹 — 순수 기하(안드로이드 의존 없음).
 *
 * 도킹 상태(d=0)에서 물방울 위·아래(상·하 도킹은 좌·우)로 얇고 은은한 실크 가닥이
 * 벽 경계 쪽으로 자연스럽게 뻗어 고정된 느낌을 준다.
 *
 * 좌표는 **로컬 도킹 프레임** — 벽 = x 0, +x = 화면 안쪽, y = 벽을 따라가는 축, 단위는 물방울 반지름 R 배수.
 *  - 도킹 물방울의 실루엣: 버블 원(중심 0.92R, 반지름 R) + 위·아래 필렛(중심 (0.92R, ∓1.92R), 반지름 0.92R).
 *  - 실크 가닥은 그 위·아래 필렛 어깨(약 y = ∓1.0~1.2R)에서 시작해 벽의 바깥쪽(y = ∓2.1~2.5R)으로 뻗는다.
 */
data class DockSilkStrand(
    val sxR: Float,
    val syR: Float,
    val c1xR: Float,
    val c1yR: Float,
    val c2xR: Float,
    val c2yR: Float,
    val eyR: Float,
    val alpha: Float,
    val strokeDp: Float
)

object DockSilkSpec {
    /** v1.5.4: 가닥 알파 범위 — 은은하게(0.22~0.35). */
    const val ALPHA_MIN = 0.22f
    const val ALPHA_MAX = 0.35f
    /** 가닥 두께 범위(dp) — 0.8~1.0dp 얇은 곡선. */
    const val STROKE_MIN_DP = 0.8f
    const val STROKE_MAX_DP = 1.0f
    /** 도킹 물방울 중심 거리·필렛 반지름(반지름 배수) — MetaballGeometry 도킹 값과 동일. */
    const val CENTER_X_R = 0.92f
    const val FILLET_R = 0.92f
    const val WALL_HALF_R = 1.92f
    /** 가닥 수(위 2 + 아래 1 = 3가닥). */
    const val STRAND_COUNT = 3
}

object DockSilk {

    private val STRANDS: List<DockSilkStrand> = listOf(
        // 위 긴 가닥 — 위 필렛 어깨(125°)에서 벽 바깥쪽 y=-2.48R 로
        DockSilkStrand(
            sxR = 0.392f, syR = -1.166f,
            c1xR = 0.360f, c1yR = -1.680f,
            c2xR = 0.200f, c2yR = -2.200f,
            eyR = -2.480f, alpha = 0.35f, strokeDp = 1.0f
        ),
        // 위 짧은 가닥 — 위 필렛 105°에서 벽 y=-2.12R 로
        DockSilkStrand(
            sxR = 0.682f, syR = -1.031f,
            c1xR = 0.640f, c1yR = -1.420f,
            c2xR = 0.300f, c2yR = -1.850f,
            eyR = -2.120f, alpha = 0.24f, strokeDp = 0.8f
        ),
        // 아래 가닥 — 아래 필렛 어깨에서 벽 바깥쪽 y=+2.40R 로
        DockSilkStrand(
            sxR = 0.392f, syR = 1.166f,
            c1xR = 0.360f, c1yR = 1.680f,
            c2xR = 0.200f, c2yR = 2.200f,
            eyR = 2.400f, alpha = 0.30f, strokeDp = 0.9f
        )
    )

    fun strands(): List<DockSilkStrand> = STRANDS

    /**
     * 가닥 [index] 의 로컬 프레임 베지어 좌표(px) —
     * `[sx, sy, c1x, c1y, c2x, c2y, ex(=0), ey]`.
     */
    fun localPoints(index: Int, radiusPx: Float): FloatArray {
        val s = STRANDS[index]
        return floatArrayOf(
            s.sxR * radiusPx, s.syR * radiusPx,
            s.c1xR * radiusPx, s.c1yR * radiusPx,
            s.c2xR * radiusPx, s.c2yR * radiusPx,
            0f, s.eyR * radiusPx
        )
    }
}
