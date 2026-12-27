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
 * 도킹 경계(px) — 버블 반지름·캔버스 크기로 만든 4방향 도킹 가능 범위.
 *
 * v1.5.1: 좌표계는 **오버레이 창(BubbleMetaballView) 캔버스 = 콘텐츠 프레임** 그대로다.
 *  - 화면 좌표계(상태바·내비게이션 바 포함)와 캔버스 좌표계가 달라 상·하 물방울이 허공에 뜨고 잘리던 버그를
 *    없애기 위해, 벽은 캔버스 경계 그 자체로 둔다.
 *      · 좌벽 x = 0, 우벽 x = screenW, 상벽 y = 0, 하벽 y = screenH
 *      · 이 캔버스의 위쪽 끝은 상태바/펀치홀 바로 아래, 아래쪽 끝은 내비게이션 바 바로 위다.
 *  - 벽에 붙은 버블 중심: 좌·우 x = 0.92R / W − 0.92R, 상·하 y = 0.92R / H − 0.92R
 *  - 상·하 도킹을 따라가는 x 좌표는 `1.92R`(물방울이 벽에 닿는 평평한 어깨 반폭) 안쪽으로 클램핑해
 *    화면 좌우 모서리에서 물방울이 잘리지 않는다.
 *  - 좌·우 도킹을 따라가는 y 좌표는 상단 [withSideMargins] 여백과 하단 예약([withSideMargins]) 안쪽이다.
 */
data class DockBounds(
    val radiusPx: Float,
    val screenW: Float,
    val screenH: Float,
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
    val minCenterY: Float get() = dockedCenterDistPx
    val maxCenterY: Float get() = (screenH - dockedCenterDistPx).coerceAtLeast(dockedCenterDistPx)

    /** 상·하 벽에 붙은 물방울의 평평한 어깨 반폭 = 1.92R (도킹 시 벽 접점 높이). */
    val dropShoulderPx: Float get() = dockedCenterDistPx + radiusPx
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
 * v1.5.0 → v1.5.1 4방향 스냅 + 던진 방향 착지 예측 (순수 기하, 안드로이드 의존 없음).
 *
 *  - **던지기**(`flingSpeed ≥ 300dp/s`): 출발 중심에서 속도 방향 단위 벡터로 쏜 반직선이 도킹 사각형의 네 변
 *    중 가장 먼저 만나는 곳([rayHit])에 착지한다 — 오른쪽 위로 휙 던지면 실제 궤적이 먼저 닿는 벽(상단 오른쪽
 *    또는 오른쪽 상단)에 정확히 붙는다. (v1.5.3: 180 → 300dp/s — 안 던지려는데도 던져지는 현상 제거)
 *  - **안 던짐(가볍게 놓기, `flingSpeed < 300dp/s`)**: [predictRelease] 가 **처음 도킹돼 있던 자리**(originEdge ·
 *    originCenterX · originCenterY)로 되돌아가는 착지를 돌려준다(가장 가까운 벽이 아니라 원래 자리로 합쳤).
 *  - 비행은 출발점 → 착지점 직선 + ease-out cubic([easeOutCubic]) — [flightDuration] 만큼 날아간다.
 *    (v1.5.3: 0.10~0.24초 → 0.13~0.30초 — 궤적과 실크가 눈에 들어오는 리듬)
 */
object DockEdgeGeometry {

    /** 던지기 판정 임계 속도(dp/s). v1.5.3: 180 → 300 — 진짜 `휙!` 스와이프일 때만 던진다. */
    const val FLING_THRESHOLD_DP_S = 300f

    /** 비행 최소·최대 시간(초). v1.5.3: 0.10~0.24 → 0.13~0.30 — 경쾌하되 여유 있는 낙하. */
    const val MIN_FLIGHT_SECONDS = 0.13f
    const val MAX_FLIGHT_SECONDS = 0.30f

    /** 약하게 놓았을 때 비행 시간 계산에 쓰는 기준 속도(px/s). */
    const val FLIGHT_REF_SPEED_PX_S = 600f

    /**
     * 도킹 경계 — [screenW]·[screenH] 는 오버레이 캔버스(콘텐츠 프레임) 크기(px).
     * 벽은 캔버스 경계 0 / screenW / screenH 그 자체다(상태바·내비게이션 바 여백을 기하에 더하지 않는다).
     */
    fun bounds(
        radiusPx: Float,
        screenW: Float,
        screenH: Float,
        density: Float,
        sideTopMarginPx: Float = 0f,
        sideBottomMarginPx: Float = 0f,
        sideMarginX: Float = 0f
    ): DockBounds {
        // 좌·우 벽에 붙은 물방울은 중심에서 위아래로 1.92R 까지 어깨가 뻗는다 — 그만큼은 벽 끝에서 띄운다.
        val shoulder = MetaballGeometry.dockCenterDistancePx(radiusPx) + radiusPx
        val sideTop = maxOf(sideTopMarginPx, shoulder)
        val sideBottom = maxOf(sideBottomMarginPx, shoulder)
        val sideMinY = sideTop + radiusPx
        val sideMaxY = (screenH - sideBottom - radiusPx).coerceAtLeast(sideMinY)
        // 상·하 벽에 붙은 물방울의 평평한 어깨(1.92R)가 좌우 모서리에서 잘리지 않도록 안쪽으로 클램핑한다.
        val minX = shoulder + sideMarginX
        val maxX = (screenW - shoulder - sideMarginX).coerceAtLeast(minX)
        return DockBounds(
            radiusPx = radiusPx,
            screenW = screenW,
            screenH = screenH,
            sideMinCenterY = sideMinY,
            sideMaxCenterY = sideMaxY,
            sideMinCenterX = minX,
            sideMaxCenterX = maxX,
            density = density
        )
    }

    /** 현재 버블 중심에서 가장 가까운 4방향 가장자리. 동률이면 가로(오른쪽 우선) — 기존 좌우 규칙과 같다. */
    fun nearestEdge(centerX: Float, centerY: Float, bounds: DockBounds): DockEdge {
        var best = DockEdge.RIGHT
        var bestDist = bounds.maxCenterX - centerX
        val dLeft = centerX - bounds.minCenterX
        if (dLeft < bestDist) { best = DockEdge.LEFT; bestDist = dLeft }
        val dTop = centerY - bounds.minCenterY
        if (dTop < bestDist) { best = DockEdge.TOP; bestDist = dTop }
        val dBottom = bounds.maxCenterY - centerY
        if (dBottom < bestDist) best = DockEdge.BOTTOM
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
     *  - 던지기(속도 ≥ 300dp/s) → 속도 방향 ray 가 처음 만나는 변
     *  - 가볍게 놓기 → 현재 위치에서 가장 가까운 가장자리(저장 위치 복원·화면 변경·크기 변경용)
     */
    fun predictLanding(
        bounds: DockBounds,
        centerX: Float,
        centerY: Float,
        velocityX: Float,
        velocityY: Float,
        flingThresholdDpS: Float = FLING_THRESHOLD_DP_S
    ): DockLanding {
        val fling = isFlingSpeed(velocityX, velocityY, bounds.density, flingThresholdDpS)
        if (fling) {
            val hit = rayHit(centerX, centerY, velocityX, velocityY, bounds)
            if (hit != null) {
                return landingOnEdge(hit.edge, hit.x, hit.y, bounds, flung = true)
            }
        }
        val edge = nearestEdge(centerX, centerY, bounds)
        return landingOnEdge(edge, centerX, centerY, bounds, flung = false)
    }

    /** v1.5.3: 손을 뗀 속도(px/s)가 던지기 임계(기본 300dp/s) 이상인지 — 순수 판정. */
    fun isFlingSpeed(
        velocityX: Float,
        velocityY: Float,
        density: Float,
        flingThresholdDpS: Float = FLING_THRESHOLD_DP_S
    ): Boolean {
        val speed = hypot(velocityX.toDouble(), velocityY.toDouble()).toFloat()
        val d = if (density > 0f) density else 1f
        return speed >= flingThresholdDpS * d
    }

    /**
     * v1.5.3: 손을 뗀 순간의 **최종 착지** — 안 던졌으면 가장 가까운 벽이 아니라 **처음 도킹돼 있던 자리**로 되돌린다.
     *  - 던지기(속도 ≥ [flingThresholdDpS]·density): 속도 방향 반직선이 처음 닿는 벽([rayHit]) — flung = true
     *  - 안 던지기: [originEdge] 의 [originCenterX]·[originCenterY] 가 가리키는 원래 도킹 자리 — flung = false
     */
    fun predictRelease(
        bounds: DockBounds,
        centerX: Float,
        centerY: Float,
        velocityX: Float,
        velocityY: Float,
        originEdge: DockEdge,
        originCenterX: Float,
        originCenterY: Float,
        flingThresholdDpS: Float = FLING_THRESHOLD_DP_S
    ): DockLanding {
        if (isFlingSpeed(velocityX, velocityY, bounds.density, flingThresholdDpS)) {
            val hit = rayHit(centerX, centerY, velocityX, velocityY, bounds)
            if (hit != null) {
                return landingOnEdge(hit.edge, hit.x, hit.y, bounds, flung = true)
            }
        }
        return landingOnEdge(originEdge, originCenterX, originCenterY, bounds, flung = false)
    }

    /**
     * v1.5.1: 손가락을 떼기 직전 미세하게 멈칫해 VelocityTracker 속도가 죽어도, 던지려던 방향·속도를 살린다.
     *  - [vtVx]/[vtVy]: VelocityTracker 의 (1000ms 기준) 속도 벡터
     *  - [recentVx]/[recentVy]: 최근 [ReleaseVelocity.RECENT_WINDOW_MS] 구간 변위로 계산한 속도 벡터(손을 뗀 점 포함)
     *  - [peakVx]/[peakVy]: 최근 [ReleaseVelocity.PEAK_WINDOW_MS] 구간에서 가장 빨랐던 연속 프레임 속도 벡터
     *  - [thresholdPx]: 던지기 임계 속도(px/s). 모든 후보가 이보다 느리면 가장 정직한(가장 느린) vt 를 그대로 돌려준다.
     * 규칙: ① vt 가 충분히 빠르고(≥ 임계) 최근 흐름의 60% 이상이면 vt
     *       ② 최근 변위 속도가 vt 보다 빠르고 임계 이상이면 recent
     *       ③ 그래도 느리면 peak 가 임계 이상일 때만 peak(멈칫 후 놓기 보정)
     */
    fun releaseVelocity(
        vtVx: Float,
        vtVy: Float,
        recentVx: Float,
        recentVy: Float,
        peakVx: Float,
        peakVy: Float,
        thresholdPx: Float
    ): FloatArray {
        val vt = hypot(vtVx.toDouble(), vtVy.toDouble()).toFloat()
        val recent = hypot(recentVx.toDouble(), recentVy.toDouble()).toFloat()
        val peak = hypot(peakVx.toDouble(), peakVy.toDouble()).toFloat()
        // ① VelocityTracker 가 믿을 만하다
        if (vt >= thresholdPx && vt >= recent * 0.6f) return floatArrayOf(vtVx, vtVy)
        // ② 최근 변위가 더 빠르고 임계 이상 — 멈칫으로 vt 가 죽은 경우를 구제
        if (recent >= thresholdPx && recent >= vt) return floatArrayOf(recentVx, recentVy)
        // ③ 최근 구간에서 가장 빨랐던 방향 — 짧게 멈칫한 뒤 놓은 던지기
        if (peak >= thresholdPx && peak >= vt) return floatArrayOf(peakVx, peakVy)
        return floatArrayOf(vtVx, vtVy)
    }

    /** 비행 시간(초) — 이동 거리 / 속도(기준 속도 이상), 0.13~0.30초로 보정(v1.5.3). */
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

    /** 착지 가장자리에서 벽 접촉점(px) — 비행 실크 라인 끝·웹 앵커. 벽 = 캔버스 경계 그 자체(v1.5.1). */
    fun wallContact(edge: DockEdge, centerX: Float, centerY: Float, bounds: DockBounds): Pair<Float, Float> =
        when (edge) {
            DockEdge.LEFT -> 0f to centerY
            DockEdge.RIGHT -> bounds.screenW to centerY
            DockEdge.TOP -> centerX to 0f
            DockEdge.BOTTOM -> centerX to bounds.screenH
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
