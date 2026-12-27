package com.dogyeom.yeoboseyo.core

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/**
 * v1.3.0 드래그 거미 웹 변신 — 순수 기하·애니메이션 커브 (안드로이드 의존 없음).
 *
 *  - 물방울을 끌면 드래그 거리 `dragDist / (R · 2.2)` 를 0..1 로 클램프한 뒤 smoothstep 으로 이징해
 *    물방울+펄스 ↔ 거미 크로스페이드 진행도([dragProgress]) 로 쓴다.
 *  - 거미 웹 알파는 진행도 0 → [WEB_MAX_ALPHA](0.50) 로 진해지고, 착지 뒤 [WEB_FADE_SECONDS](0.40초)에
 *    걸쳐 [webFade] 로 스르륵 사라진다. 거미 → 물방울 모핑 복귀는 [MORPH_BACK_SECONDS](0.16초).
 *  - 거미는 드래그 방향([targetRotationDeg], 위쪽 기준 +90°)을 low-pass([smoothRotationDeg]) 로 따라가고,
 *    ±[WOBBLE_DEG](6°) 걷기 흔들림([wobbleDeg])을 더해 살아있는 움직임을 준다.
 *  - 웹은 도킹 앵커(벽)에서 화면 안쪽으로 [RADIAL_COUNT](8)가닥 방사선 + [RING_COUNT](5)겹 오목한 나선이고,
 *    거미와 가까운 가닥은 [tensionControl] 제어점으로 살짝 장력 있게 휜다(quadratic bezier).
 */
object SpiderWebGeometry {

    /** 변신 진행도 기준 거리 = 버블 반지름 × 이 값 (dragDist / (R · 2.2)). */
    const val DRAG_SPAN_FACTOR = 2.2f

    /** 거미 웹 최대 알파 (요구 범위 0.42~0.55). */
    const val WEB_MAX_ALPHA = 0.50f

    /** 방사형 실 가닥 수 (요구 범위 7~9) — 홀수라 화면 안쪽 정중앙(수평) 가닥이 하나 있다. */
    const val RADIAL_COUNT = 9

    /** 오목한 동심 나선 겹 수 (요구 범위 4~6). */
    const val RING_COUNT = 5

    /** 벽 앵커에서 화면 안쪽으로 펼쳐지는 방사 각도 반폭(도) — 전체 148°. */
    const val SPREAD_DEG = 74f

    /** 링이 가닥 사이에서 중심 쪽으로 오므라드는 정도(그 링 반지름 대비). */
    const val RING_SAG = 0.80f

    /** 착지 후 거미 웹이 스르륵 사라지는 시간(초, 요구 범위 0.35~0.45). */
    const val WEB_FADE_SECONDS = 0.40f

    /** 착지 순간 거미 → 물방울+펄스로 모핑 복귀하는 시간(초). */
    const val MORPH_BACK_SECONDS = 0.16f

    /** 걷기 흔들림 진폭(도, ±6°). */
    const val WOBBLE_DEG = 6f

    /** 걷기 흔들림 주파수(Hz). */
    const val WOBBLE_HZ = 2.4f

    /** 회전 low-pass 계수(1/s) — 급격히 떨리지 않고 따라간다. */
    const val ROTATION_RATE = 14f

    /** 장력으로 휘는 제어점 최대 이동(반지름 대비). */
    const val TENSION_MAX_FACTOR = 0.16f

    /** 장력이 미치는 가닥 수직 거리 폭(반지름 대비). */
    const val TENSION_REACH_FACTOR = 2.0f

    /** 이 수직 거리(반지름 대비)에서 장력 휨이 최대가 된다. */
    const val TENSION_FULL_FACTOR = 0.85f

    /** 거미 비트맵 한 변 = 반지름 × 이 값. */
    const val SPIDER_SIZE_FACTOR = 2.6f

    /** 비트맵 회전 피벗(0~1) — 거미 몸통(두흉부+복부) 중심. */
    const val SPIDER_PIVOT_X = 0.50f
    const val SPIDER_PIVOT_Y = 0.585f

    /** 웹 최대 반지름 = 화면 높이 × 이 값 (화면 폭 0.96 이내로 함께 제한). */
    const val WEB_RADIUS_HEIGHT_FACTOR = 0.62f

    /** 링 반지름 비율(중심 → 바깥, 촘촘한 오목 나선). */
    private val RING_FRACTIONS = floatArrayOf(0.18f, 0.36f, 0.55f, 0.76f, 0.97f)

    private fun smoothstep(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    /**
     * 드래그 거리(px) → 변신 진행도 0..1.
     * `dragDist / (R · 2.2)` 를 0..1 로 클램프한 뒤 smoothstep 으로 부드럽게 이징한다.
     */
    fun dragProgress(dragDistPx: Float, radiusPx: Float): Float {
        if (radiusPx <= 0f || dragDistPx <= 0f) return 0f
        return smoothstep(dragDistPx / (radiusPx * DRAG_SPAN_FACTOR))
    }

    /** 진행도에 따른 거미 웹 알파 (0 → [WEB_MAX_ALPHA]). */
    fun webAlpha(progress: Float): Float = progress.coerceIn(0f, 1f) * WEB_MAX_ALPHA

    /** 착지 후 경과 시간(초)에 따른 웹 페이드아웃 배수 (1 → 0, ease). */
    fun webFade(elapsedSec: Float): Float = 1f - smoothstep(elapsedSec / WEB_FADE_SECONDS)

    /** 착지 후 경과 시간(초)에 따른 거미 → 물방울 모핑 복귀 배수 (1 → 0, ease). */
    fun morphBack(elapsedSec: Float): Float = 1f - smoothstep(elapsedSec / MORPH_BACK_SECONDS)

    /**
     * 드래그 방향 성분 (vx, vy) → 거미 회전 각도(도).
     * 비트맵은 위쪽(−90°)을 향하고 있으므로 `atan2(vy, vx) + 90°` 로 드래그 방향을 향하게 한다.
     * 결과는 −180..180 으로 정규화한다.
     */
    fun targetRotationDeg(vx: Float, vy: Float): Float {
        if (vx == 0f && vy == 0f) return 0f
        val raw = Math.toDegrees(atan2(vy.toDouble(), vx.toDouble())).toFloat() + 90f
        return normalizeDeg(raw)
    }

    /** 각도를 −180..180 범위로 정규화(−180 은 180 으로). */
    fun normalizeDeg(deg: Float): Float {
        var d = deg % 360f
        if (d > 180f) d -= 360f
        if (d <= -180f) d += 360f
        return d
    }

    /** 최단 경로(−180..180]로 감싼 각도 차이. */
    fun angleDeltaDeg(fromDeg: Float, toDeg: Float): Float {
        var d = (toDeg - fromDeg) % 360f
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        return d
    }

    /**
     * 회전 low-pass 스무딩 — `alpha = 1 - exp(-rate · dt)` 만큼 최단 경로로 target 쪽으로 수렴한다.
     * 입력은 0~0.05초로 잘라 프레임이 밀려도 튀지 않는다. 결과는 −180..180 으로 정규화.
     */
    fun smoothRotationDeg(
        currentDeg: Float,
        targetDeg: Float,
        dtSec: Float,
        rate: Float = ROTATION_RATE
    ): Float {
        if (dtSec <= 0f || dtSec.isNaN()) return currentDeg
        val dt = dtSec.coerceAtMost(0.05f)
        val k = 1f - exp(-rate * dt)
        val next = currentDeg + angleDeltaDeg(currentDeg, targetDeg) * k
        return ((next + 540f) % 360f) - 180f
    }

    /** 미세한 걷기 흔들림(도) — ±6° 사인파. */
    fun wobbleDeg(timeSec: Float, phase: Float = 0f): Float =
        WOBBLE_DEG * sin(6.2831853f * WOBBLE_HZ * timeSec + phase)

    /** 방사형 실 가닥 각도(도) — [inwardDeg] 를 중심으로 ±[spreadDeg] 에 균등하게 펼친다. */
    fun radialAngles(
        inwardDeg: Float,
        count: Int = RADIAL_COUNT,
        spreadDeg: Float = SPREAD_DEG
    ): FloatArray {
        val n = count.coerceAtLeast(2)
        return FloatArray(n) { i -> inwardDeg - spreadDeg + (2f * spreadDeg) * i / (n - 1) }
    }

    /** 링 반지름 비율(0..1, 단조 증가) — 중심 쪽은 촘촘하고 바깥으로 넓어지는 오목 나선. */
    fun ringFractions(count: Int = RING_COUNT): FloatArray {
        if (count == RING_COUNT) return RING_FRACTIONS.copyOf()
        val n = count.coerceAtLeast(1)
        return FloatArray(n) { i -> 0.18f + 0.79f * (i + 1f) / n }
    }

    /** 장력으로 휜 가닥의 이차 베지어 제어점과 휨 크기(px). */
    data class TensionPoint(val x: Float, val y: Float, val pull: Float)

    /**
     * 방사형 실(중심 A → 끝 B)의 장력 휘어짐 — 거미 S 가 가닥 옆으로 가까울수록 그쪽으로 휜다.
     * 반환점은 이차 베지어(A, 제어점, B)의 제어점이다.
     *  - 거미가 가닥 위에 정확히 있으면(수직 거리 0) 휨 0 (가닥은 곧게 당겨짐).
     *  - 수직 거리 [TENSION_FULL_FACTOR]·R 부근에서 최대 [TENSION_MAX_FACTOR]·R, 멀어지면 지수적으로 0.
     */
    fun tensionControl(
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float,
        sx: Float,
        sy: Float,
        radiusPx: Float
    ): TensionPoint {
        val midX = (ax + bx) * 0.5f
        val midY = (ay + by) * 0.5f
        if (radiusPx <= 0f) return TensionPoint(midX, midY, 0f)
        val wx = bx - ax
        val wy = by - ay
        val len = hypot(wx.toDouble(), wy.toDouble()).toFloat()
        if (len < 1e-3f) return TensionPoint(midX, midY, 0f)
        val nx = -wy / len
        val ny = wx / len
        val dx = sx - midX
        val dy = sy - midY
        val perp = dx * nx + dy * ny
        val dist = abs(perp)
        val falloff = exp(-(dist / (radiusPx * TENSION_REACH_FACTOR)).pow(2))
        val strain = (dist / (radiusPx * TENSION_FULL_FACTOR)).coerceIn(0f, 1f)
        val mag = radiusPx * TENSION_MAX_FACTOR * falloff * strain
        val sign = if (perp >= 0f) 1f else -1f
        return TensionPoint(midX + nx * sign * mag, midY + ny * sign * mag, mag)
    }
}
