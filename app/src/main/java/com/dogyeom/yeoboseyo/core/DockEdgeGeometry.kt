package com.dogyeom.yeoboseyo.core

import kotlin.math.hypot

/**
 * v1.5.0 4방향 화면 가장자리 도킹 — 좌(LEFT)·우(RIGHT)·상(TOP)·하(BOTTOM).
 * 기존 좌우 2방향 [DockWall] 과 별개로, 화면 가장자리 전체를 다룬다.
 */
enum class DockEdge {
    LEFT, RIGHT, TOP, BOTTOM;

    /** 상·하 가장자리인지(세로 축 도킹). */
    val isVertical: Boolean get() = this == TOP || this == BOTTOM

    companion object {
        fun fromKey(raw: String?): DockEdge? =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
    }
}

/**
 * 도킹 경계(px) — 버블 반지름·화면 크기·안전 여백으로 만든 4방향 도킹 가능 범위.
 *
 *  - 좌·우 벽에 붙은 버블 중심: x = 0.92R / 화면폭 − 0.92R, y ∈ [sideMinCenterY, sideMaxCenterY]
 *  - 상·하 벽에 붙은 버블 중심: y = topSafe + 0.92R / 화면높이 − bottomSafe − 0.92R, x ∈ [sideMinCenterX, sideMaxCenterX]
 *
 *  상단은 상태바 + 카메라 펀치홀 아래 안전 여백([topSafePx]), 하단은 시스템 내비게이션 바 위 안전 여백
 *  ([bottomSafePx]) 안쪽으로만 붙어 버튼을 가리거나 못 누르게 되는 일이 없다.
 */
data class DockBounds(
    val radiusPx: Float,
    val screenW: Float,
    val screenH: Float,
    val topSafePx: Float,
    val bottomSafePx: Float,
    val sideMinCenterY: Float,
    val sideMaxCenterY: Float,
    val sideMinCenterX: Float,
    val sideMaxCenterX: Float,
    val density: Float
) {
    val sizePx: Float get() = radiusPx * 2f
    val dockedCenterDistPx: Float get() = MetaballGeometry.dockCenterDistancePx(radiusPx)
    val insetPx: Float get() = MetaballGeometry.dockInsetPx(radiusPx)

    /** 버블 중심이 도킹 경계에 닿는 가장 안쪽 좌표(화면 중앙 쪽에서 본 도킹 사각형). */
    val minCenterX: Float get() = dockedCenterDistPx
    val maxCenterX: Float get() = (screenW - dockedCenterDistPx).coerceAtLeast(dockedCenterDistPx)
    val minCenterY: Float get() = topSafePx + dockedCenterDistPx
    val maxCenterY: Float get() = (screenH - bottomSafePx - dockedCenterDistPx).coerceAtLeast(minCenterY)
}

/** 4방향 스냅 예측 결과 — 착지 가장자리와 버블 중심·창 좌상단 좌표(px). */
data class DockLanding(
    val edge: DockEdge,
    val centerX: Float,
    val centerY: Float,
    val windowX: Float,
    val windowY: Float,
    /** 던진 속도 벡터(ray)로 착지점을 정했으면 true, 가까운 가장자리 스냅이면 false. */
    val flung: Boolean
)

/** 반직선(단위 방향) 이 도킹 사각형의 네 변 중 처음 만나는 점. */
data class RayHit(
    val edge: DockEdge,
    val distancePx: Float,
    val x: Float,
    val y: Float
)

/**
 * v1.5.0 4방향 스냅 + 던진 방향 착지 예측 (순수 기하, 안드로이드 의존 없음).
 *
 *  - **던지기**(`flingSpeed ≥ 420dp/s`): 출발 중심에서 속도 방향 단위 벡터로 쏜 반직선이 도킹 사각형의 네 변
 *    중 가장 먼저 만나는 곳([rayHit])에 착지한다 — 오른쪽 위로 휙 던지면 실제 궤적이 먼저 닿는 벽(상단 오른쪽
 *    또는 오른쪽 상단)에 정확히 붙는다.
 *  - **가볍게 놓기**(`flingSpeed < 420dp/s`): 현재 위치에서 가장 가까운 4방향 가장자리로 스냅한다.
 *  - 비행은 출발점 → 착지점 직선 + ease-out cubic([easeOutCubic]) — [flightDuration] 만큼 날아간다.
 */
object DockEdgeGeometry {

    /** 던지기 판정 임계 속도(dp/s). 이 이상이면 속도 방향 ray 로 착지 가장자리를 정한다. */
    const val FLING_THRESHOLD_DP_S = 420f

    /** 비행 최소·최대 시간(초). */
    const val MIN_FLIGHT_SECONDS = 0.14f
    const val MAX_FLIGHT_SECONDS = 0.42f

    /** 약하게 놓았을 때 비행 시간 계산에 쓰는 기준 속도(px/s). */
    const val FLIGHT_REF_SPEED_PX_S = 600f

    /** 도킹 경계 계산 편의 — 좌우 벽의 세로 범위는 상태바/하단 예약 여백부터, 상하는 안전 여백부터. */
    fun bounds(
        radiusPx: Float,
        screenW: Float,
        screenH: Float,
        topSafePx: Float,
        bottomSafePx: Float,
        density: Float,
        sideTopMarginPx: Float = topSafePx,
        sideBottomMarginPx: Float = bottomSafePx,
        sideMarginX: Float = 0f
    ): DockBounds = DockBounds(
        radiusPx = radiusPx,
        screenW = screenW,
        screenH = screenH,
        topSafePx = topSafePx,
        bottomSafePx = bottomSafePx,
        sideMinCenterY = sideTopMarginPx + radiusPx,
        sideMaxCenterY = (screenH - sideBottomMarginPx - radiusPx).coerceAtLeast(sideTopMarginPx + radiusPx),
        sideMinCenterX = sideMarginX + radiusPx,
        sideMaxCenterX = (screenW - sideMarginX - radiusPx).coerceAtLeast(sideMarginX + radiusPx),
        density = density
    )

    /** 현재 버블 중심에서 가장 가까운 4방향 가장자리. 동률이면 가로(오른쪽 우선) — 기존 좌우 규칙과 같다. */
    fun nearestEdge(centerX: Float, centerY: Float, bounds: DockBounds): DockEdge {
        var best = DockEdge.RIGHT
        var bestDist = bounds.maxCenterX - centerX
        val dLeft = centerX - bounds.minCenterX
        if (dLeft < bestDist) { best = DockEdge.LEFT; bestDist = dLeft }
        val dTop = centerY - bounds.minCenterY
        if (dTop < bestDist) { best = DockEdge.TOP; bestDist = dTop }
        val dBottom = bounds.maxCenterY - centerY
        if (dBottom < bestDist) { best = DockEdge.BOTTOM }
        return best
    }

    /**
     * 반직선 (centerX, centerY) + t·(dirX, dirY) (t ≥ 0, (dirX, dirY) 는 단위 벡터) 이
     * 도킹 사각형 [minCenterX..maxCenterX] × [minCenterY..maxCenterY] 의 네 변 중 처음 만나는 점.
     * 속도가 0 이거나 만나는 곳이 없으면 null.
     */
    fun rayHit(centerX: Float, centerY: Float, dirX: Float, dirY: Float, bounds: DockBounds): RayHit? {
        val len = hypot(dirX.toDouble(), dirY.toDouble()).toFloat()
        if (len < 1e-4f) return null
        val dx = dirX / len
        val dy = dirY / len
        var best: RayHit? = null
        fun consider(edge: DockEdge, t: Float, hitX: Float, hitY: Float) {
            if (t < -1e-3f) return
            val tt = if (t < 0f) 0f else t
            val cur = best
            if (cur == null || tt < cur.distancePx) {
                best = RayHit(edge, tt, hitX, hitY)
            }
        }
        val eps = 1e-5f
        if (dx < -eps) {
            val t = (bounds.minCenterX - centerX) / dx
            consider(DockEdge.LEFT, t, bounds.minCenterX, centerY + dy * t)
        }
        if (dx > eps) {
            val t = (bounds.maxCenterX - centerX) / dx
            consider(DockEdge.RIGHT, t, bounds.maxCenterX, centerY + dy * t)
        }
        if (dy < -eps) {
            val t = (bounds.minCenterY - centerY) / dy
            consider(DockEdge.TOP, t, centerX + dx * t, bounds.minCenterY)
        }
        if (dy > eps) {
            val t = (bounds.maxCenterY - centerY) / dy
            consider(DockEdge.BOTTOM, t, centerX + dx * t, bounds.maxCenterY)
        }
        return best
    }

    /** 가장자리별 착지 중심·창 좌상단 — 가장자리를 따라가는 좌표는 안전 범위로 클램핑한다. */
    fun landingOnEdge(
        edge: DockEdge,
        rawCenterX: Float,
        rawCenterY: Float,
        bounds: DockBounds,
        flung: Boolean
    ): DockLanding {
        val r = bounds.radiusPx
        val cx: Float
        val cy: Float
        when (edge) {
            DockEdge.LEFT -> {
                cx = bounds.minCenterX
                cy = rawCenterY.coerceIn(bounds.sideMinCenterY, bounds.sideMaxCenterY)
            }
            DockEdge.RIGHT -> {
                cx = bounds.maxCenterX
                cy = rawCenterY.coerceIn(bounds.sideMinCenterY, bounds.sideMaxCenterY)
            }
            DockEdge.TOP -> {
                cx = rawCenterX.coerceIn(bounds.sideMinCenterX, bounds.sideMaxCenterX)
                cy = bounds.minCenterY
            }
            DockEdge.BOTTOM -> {
                cx = rawCenterX.coerceIn(bounds.sideMinCenterX, bounds.sideMaxCenterX)
                cy = bounds.maxCenterY
            }
        }
        return DockLanding(
            edge = edge,
            centerX = cx,
            centerY = cy,
            windowX = cx - r,
            windowY = cy - r,
            flung = flung
        )
    }

    /**
     * 손을 뗀 순간의 중심·속도(px/s)로 착지점을 예측한다.
     *  - 던지기(속도 ≥ 420dp/s) → 속도 방향 ray 가 처음 만나는 변
     *  - 가볍게 놓기 → 가장 가까운 가장자리
     */
    fun predictLanding(
        bounds: DockBounds,
        centerX: Float,
        centerY: Float,
        velocityX: Float,
        velocityY: Float,
        flingThresholdDpS: Float = FLING_THRESHOLD_DP_S
    ): DockLanding {
        val speed = hypot(velocityX.toDouble(), velocityY.toDouble()).toFloat()
        val thresholdPx = flingThresholdDpS * (if (bounds.density > 0f) bounds.density else 1f)
        if (speed >= thresholdPx) {
            val hit = rayHit(centerX, centerY, velocityX, velocityY, bounds)
            if (hit != null) {
                return landingOnEdge(hit.edge, hit.x, hit.y, bounds, flung = true)
            }
        }
        val edge = nearestEdge(centerX, centerY, bounds)
        return landingOnEdge(edge, centerX, centerY, bounds, flung = false)
    }

    /** 비행 시간(초) — 이동 거리 / 속도(기준 속도 이상), 0.14~0.42초로 보정. */
    fun flightDuration(distancePx: Float, speedPxPerSec: Float): Float {
        if (distancePx <= 0.01f) return 0f
        val speed = maxOf(speedPxPerSec, FLIGHT_REF_SPEED_PX_S)
        return (distancePx / speed).coerceIn(MIN_FLIGHT_SECONDS, MAX_FLIGHT_SECONDS)
    }

    /** ease-out cubic — 확 나가서 찰싹 붙으며 감속한다. */
    fun easeOutCubic(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        val inv = 1f - c
        return 1f - inv * inv * inv
    }

    /** 경과 시간 → 비행 진행도 0..1. */
    fun flightProgress(elapsedSec: Float, durationSec: Float): Float {
        if (durationSec <= 0f) return 1f
        return easeOutCubic(elapsedSec / durationSec)
    }

    /** 직선 비행 위치 — 시작점 + (도착점 − 시작점) × 진행도. x·y 모두 함께 움직인다. */
    fun flightX(startX: Float, targetX: Float, progress: Float): Float = startX + (targetX - startX) * progress
    fun flightY(startY: Float, targetY: Float, progress: Float): Float = startY + (targetY - startY) * progress

    /** 착지 가장자리에서 벽 접촉점(px) — 비행 실크 라인 끝·웹 앵커. */
    fun wallContact(edge: DockEdge, centerX: Float, centerY: Float, bounds: DockBounds): Pair<Float, Float> =
        when (edge) {
            DockEdge.LEFT -> 0f to centerY
            DockEdge.RIGHT -> bounds.screenW to centerY
            DockEdge.TOP -> centerX to bounds.topSafePx
            DockEdge.BOTTOM -> centerX to (bounds.screenH - bounds.bottomSafePx)
        }

    /** 화면 가장자리별 직선 거리(px) — 테스트·디버그용. */
    fun distanceToEdge(edge: DockEdge, centerX: Float, centerY: Float, bounds: DockBounds): Float =
        when (edge) {
            DockEdge.LEFT -> centerX - bounds.minCenterX
            DockEdge.RIGHT -> bounds.maxCenterX - centerX
            DockEdge.TOP -> centerY - bounds.minCenterY
            DockEdge.BOTTOM -> bounds.maxCenterY - centerY
        }
}
