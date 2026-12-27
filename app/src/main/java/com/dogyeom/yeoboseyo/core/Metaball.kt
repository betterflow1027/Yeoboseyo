package com.dogyeom.yeoboseyo.core

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** 버블이 붙어 있는 벽(화면 왼쪽/오른쪽 가장자리). */
enum class DockWall { LEFT, RIGHT }

/**
 * 벽에 붙은 메타볼(물방울)의 형태 파라미터(px) — v1.2.1 접선 원호(G1 연속) 모델.
 *
 *  위/아래 필렛은 **버블 원과 벽 직선에 동시에 정확히 접하는 원호**다. 그래서 벽 → 필렛 → 원 → 필렛 → 벽
 *  어디에도 꺾임(각도 불연속)이 없고, 본체와 필렛을 하나의 단일 `Path` 로 한 번에 채운다.
 *
 *  - [filletRadiusPx] ρ: 두 접점을 잇는 필렛 원호의 반지름. 도킹 시 `R·(1-sink) = 0.92R`.
 *  - [wallHalfPx] h: 벽에서 원호가 만나는 접점의 중심 기준 높이. 도킹 시 `1.92R`.
 *  - [attachAngleDeg] θ: 벽 방향(0°)에서 잰, 원호가 버블 원과 만나는 각도(도). 도킹 시 90°(원의 꼭대기).
 *  - [neckHalfPx] n: 목(원호의 최저점)의 반높이 `h - ρ`. 도킹 시 R, 끊기기 직전[R.MIN_NECK_FACTOR]·R.
 *  - [overhangPx]: 벽 바깥으로 살짝 넘쳐 그려 화면 가장자리의 1px 틈을 막는다(뷰가 잘라 낸다).
 *  - [gapPx] g: 버블 가장자리~벽 간격 `d - R`. 도킹 시 음수(벽으로 살짝 파고든 상태).
 *  - [stretch]: 0(도킹) ~ 1(끊어지기 직전).
 *  - [fillet]: 필렛이 차오르는 정도 0~1(벽 착지 때 0→1). 1 미만이면 부착 각도 θ 가 그만큼만 자란다.
 */
data class DockBlob(
    val wall: DockWall,
    val filletRadiusPx: Float,
    val wallHalfPx: Float,
    val attachAngleDeg: Float,
    val neckHalfPx: Float,
    val overhangPx: Float,
    val gapPx: Float,
    val stretch: Float,
    val fillet: Float
)

/**
 * 쫀득한 메타볼(구이) 버블의 순수 기하 계산 — 안드로이드 의존 없음.
 *
 *  - 벽에 붙어 있을 때(Docked): 버블 중심이 벽에 `0.92R` 만큼만 떨어져 살짝 파고들고, 양쪽 어깨는
 *    버블 원과 벽 직선에 동시에 접하는 큰 원호(ρ≈0.92R)로 이어져 완만한 물방울 언덕이 된다(v1.2.1).
 *  - 벽에서 떼어낼 때(Pull): 같은 접선 원호 모델에서 목 두께 n 이 R → 0.05R 로 가늘어지며 액체 다리가
 *    늘어나고, 간격이 버블 반지름의 [BRIDGE_SNAP_FACTOR] 배를 넘으면 '톡' 끊어진다.
 */
object MetaballGeometry {
    /**
     * 액체 다리가 끊어지는 간격 = 버블 반지름 × 이 값 (벽 ~ 버블 가장자리 사이 간격 기준).
     * v1.5.1: 2.4 → 1.6 — 도킹 물방울에서 끌어떼는 구간을 짧고 똑 부러지게("쩍쩍 늘어지는 느낌" 제거).
     */
    const val BRIDGE_SNAP_FACTOR = 1.6f

    /**
     * 도킹 시 버블 중심이 벽으로 파고드는 정도 — 중심 거리 `d = R·(1 - 0.08) = 0.92R`,
     * 필렛 반지름 `ρ = d = 0.92R`, 벽 접점 높이 `h = R + d = 1.92R`, 부착 각도 90°.
     */
    const val DOCK_SINK_FACTOR = 0.08f

    /** 늘어남 100%(끊기기 직전)에서의 목 반높이(반지름 대비). */
    const val MIN_NECK_FACTOR = 0.05f

    /** 중심이 벽에 너무 가까워지면(스프링 오버슈트) 기하가 무너지지 않도록 두는 최소 중심 거리(반지름 대비). */
    const val MIN_CENTER_FACTOR = 0.15f

    /** 화면 가장자리 1px 틈을 막기 위한 벽 바깥 넘침(px). */
    const val OVERHANG_PX = 2f

    /** 버블 중심 x 가 화면 어느 쪽 절반인지로 가까운 벽을 정한다(좌우 2방향 시절 API — 호환 유지). */
    fun wallFor(centerX: Float, screenW: Float): DockWall =
        if (centerX < screenW / 2f) DockWall.LEFT else DockWall.RIGHT

    /**
     * v1.5.0 → v1.5.1: 4방향(좌·우·상·하) 중 현재 버블 중심에서 가장 가까운 가장자리.
     * 좌표계는 오버레이 창(콘텐츠 프레임) 캔버스 그대로 — 벽은 x = 0 / screenW, y = 0 / screenH 에 딱 붙어 있다.
     */
    fun edgeFor(
        centerX: Float,
        centerY: Float,
        screenW: Float,
        screenH: Float
    ): DockEdge {
        val dLeft = centerX
        val dRight = screenW - centerX
        val dTop = centerY
        val dBottom = screenH - centerY
        var best = DockEdge.RIGHT
        var bestDist = dRight
        if (dLeft < bestDist) { best = DockEdge.LEFT; bestDist = dLeft }
        if (dTop < bestDist) { best = DockEdge.TOP; bestDist = dTop }
        if (dBottom < bestDist) best = DockEdge.BOTTOM
        return best
    }

    /** v1.5.0 → v1.5.1: 가장자리까지의 거리(중심 → 벽, px). 벽 = 캔버스 경계 0 / screenW / screenH. */
    fun distanceToEdge(
        edge: DockEdge,
        centerX: Float,
        centerY: Float,
        screenW: Float,
        screenH: Float
    ): Float = when (edge) {
        DockEdge.LEFT -> centerX
        DockEdge.RIGHT -> screenW - centerX
        DockEdge.TOP -> centerY
        DockEdge.BOTTOM -> screenH - centerY
    }

    /** v1.5.0 → v1.5.1: 가장자리에서 버블 가장자리까지의 간격(px). 도킹 상태면 [dockGapPx](음수)와 같다. */
    fun gapToEdge(
        edge: DockEdge,
        centerX: Float,
        centerY: Float,
        radius: Float,
        screenW: Float,
        screenH: Float
    ): Float = distanceToEdge(edge, centerX, centerY, screenW, screenH) - radius

    /** 벽에서 버블 가장자리까지의 간격(px). 도킹 상태면 [dockGapPx](음수)와 같다. */
    fun gapToWall(centerX: Float, radius: Float, wall: DockWall, screenW: Float): Float =
        when (wall) {
            DockWall.LEFT -> centerX - radius
            DockWall.RIGHT -> screenW - (centerX + radius)
        }

    /** 벽에 파고든 도킹 간격(px, 음수) = `-R · DOCK_SINK_FACTOR`. 도킹된 버블 창의 좌상단 x 도 이 값만큼 벽 밖이다. */
    fun dockGapPx(radius: Float): Float = -radius * DOCK_SINK_FACTOR

    /** 도킹 시 버블 창이 화면 밖으로 살짝 나가는 정도(px, 양수) — 창 좌상단 x = 벽에서 -inset. */
    fun dockInsetPx(radius: Float): Float = radius * DOCK_SINK_FACTOR

    /** 도킹 시 버블 중심과 벽 사이의 거리(px) = `R · (1 - DOCK_SINK_FACTOR) = 0.92R`. */
    fun dockCenterDistancePx(radius: Float): Float = radius * (1f - DOCK_SINK_FACTOR)

    /** 액체 다리가 끊어지는 간격(px). */
    fun snapThresholdGap(radius: Float): Float = radius * BRIDGE_SNAP_FACTOR

    /** 이 간격을 넘으면 다리가 끊어진다(톡 + 햅틱 + 원형 복귀). */
    fun shouldSnapOff(gap: Float, radius: Float): Boolean = gap > snapThresholdGap(radius)

    /**
     * 도킹 간격([dockGap])에서 끊김 임계값까지의 진행도 0~1.
     * 도킹 상태(간격 ≤ dockGap)면 0.
     */
    fun stretchProgress(gap: Float, dockGap: Float, radius: Float): Float {
        val limit = snapThresholdGap(radius)
        val span = limit - dockGap
        if (span <= 0f) return if (gap >= limit) 1f else 0f
        return ((gap - dockGap) / span).coerceIn(0f, 1f)
    }

    /** 기본 도킹 간격([dockGapPx])을 쓰는 편의 함수. */
    fun stretchProgress(gap: Float, radius: Float): Float =
        stretchProgress(gap, dockGapPx(radius), radius)

    /**
     * 늘어난 정도 [stretch] 0~1 과 필렛 정도 [fillet] 0~1 로 물방울 형태를 계산한다.
     *
     * 1) 목(원호 최저점)의 반높이 `n` 을 정한다: 도킹(p=0)이면 `n = R`(목 없음·완만한 언덕),
     *    끊기기 직전(p=1)이면 `n = 0.05R`(가느다란 실).
     * 2) 목이 `x = ρ` 에서 정확히 n 이 되도록 벽·원에 동시에 접하는 원호 반지름 ρ 를 푼다:
     *    `ρ² - 2ρ(2R + g - n) + (g² + 2gR + n²) = 0`  (작은 근).
     * 3) 부착 각도 θ_full 로 원과 만나는 점이 정해지고, `fillet` 이 1 미만이면 `θ = θ_full · fillet`.
     *    (f→0 이면 ρ→g/2·h→0 으로 원과만 남아, 착지 때 필렛이 벽에서 자라나듯 차오른다.)
     * 4) 주어진 θ 에서 접선 원호 반지름·벽 접점 높이는
     *    `ρ = (d - R·cosθ) / (1 + cosθ)`, `h = (R + ρ)·sinθ`.
     */
    fun blob(
        centerX: Float,
        radius: Float,
        screenW: Float,
        wall: DockWall,
        stretch: Float,
        fillet: Float = 1f
    ): DockBlob {
        val dRaw = when (wall) {
            DockWall.LEFT -> centerX
            DockWall.RIGHT -> screenW - centerX
        }
        return blobFromDistance(dRaw, radius, wall, stretch, fillet)
    }

    /**
     * v1.5.0 → v1.5.1 4방향 도킹 물방울 — [edge] 가장자리 기준으로 [blobFromDistance] 를 계산한다.
     *  - 상(TOP)·하(BOTTOM) 가장자리는 캔버스를 ±90° 회전한 로컬 프레임(벽 = 로컬 x=0, 아래로 볼록)으로
     *    그리므로, [DockBlob.wall] 은 로컬 벽 [DockWall.LEFT] 로 돌려준다.
     *  - v1.5.1: [screenW]·[screenH] 는 **오버레이 캔버스(콘텐츠 프레임) 크기**다. 벽은 캔버스 경계 그 자체
     *    (좌 x=0 · 우 x=screenW · 상 y=0 · 하 y=screenH)라 도킹 물방울의 평평한 밑변이 화면/창 경계에 1px도
     *    뜨지 않고 밀착한다. 상태바·내비게이션 바 안전 여백은 이 기하에 포함하지 않는다(창 자체가 이미
     *    시스템 바 바깥의 콘텐츠 프레임이기 때문).
     */
    fun blobForEdge(
        edge: DockEdge,
        centerX: Float,
        centerY: Float,
        radius: Float,
        screenW: Float,
        screenH: Float,
        stretch: Float,
        fillet: Float = 1f
    ): DockBlob {
        val dRaw = distanceToEdge(edge, centerX, centerY, screenW, screenH)
        val wall = if (edge == DockEdge.RIGHT) DockWall.RIGHT else DockWall.LEFT
        return blobFromDistance(dRaw, radius, wall, stretch, fillet)
    }

    /** 벽까지의 중심 거리 [distancePx] 로 물방울 형태를 계산한다(Left/Right 는 [wall] 방향, 상하는 로컬 Left). */
    fun blobFromDistance(
        distancePx: Float,
        radius: Float,
        wall: DockWall,
        stretch: Float,
        fillet: Float = 1f
    ): DockBlob {
        val p = stretch.coerceIn(0f, 1f)
        val f = fillet.coerceIn(0f, 1f)
        val d = distancePx.coerceAtLeast(radius * MIN_CENTER_FACTOR)
        val g = d - radius

        val nFull = radius * (1f - p * (1f - MIN_NECK_FACTOR))
        val b = 2f * radius + g - nFull
        val disc = b * b - (g * g + 2f * g * radius + nFull * nFull)
        val rhoFull = (b - sqrt(disc.coerceAtLeast(0f))).coerceAtLeast(0f)
        val cosFull = ((d - rhoFull) / (radius + rhoFull).coerceAtLeast(1e-3f)).coerceIn(-1f, 1f)
        val thetaFull = acos(cosFull)
        val theta = thetaFull * f

        val cosT = cos(theta)
        val sinT = sin(theta)
        val rho = ((d - radius * cosT) / (1f + cosT)).coerceAtLeast(0f)
        val h = (radius + rho) * sinT

        return DockBlob(
            wall = wall,
            filletRadiusPx = rho,
            wallHalfPx = h,
            attachAngleDeg = Math.toDegrees(theta.toDouble()).toFloat(),
            neckHalfPx = (h - rho).coerceAtLeast(0f),
            overhangPx = OVERHANG_PX,
            gapPx = g,
            stretch = p,
            fillet = f
        )
    }

    /** 실제 간격(px)에서 바로 계산 — 도킹 간격과 함께 넘긴다. */
    fun blobForGap(
        centerX: Float,
        radius: Float,
        screenW: Float,
        wall: DockWall,
        gap: Float,
        dockGap: Float,
        fillet: Float = 1f
    ): DockBlob = blob(centerX, radius, screenW, wall, stretchProgress(gap, dockGap, radius), fillet)

    /** 수평선(y = centerY) 위에서 액체 다리가 벽과 만나는 목의 위/아래 y 좌표. */
    fun neckTopY(centerY: Float, blob: DockBlob): Float = centerY - blob.neckHalfPx
    fun neckBottomY(centerY: Float, blob: DockBlob): Float = centerY + blob.neckHalfPx

    /** 원과 다리가 만나는 위쪽 부착점의 중심 기준 y 좌표(테스트·미리보기용). */
    fun attachTopY(centerY: Float, radius: Float, blob: DockBlob): Float {
        val phi = Math.toRadians(blob.attachAngleDeg.toDouble())
        return centerY - radius * sin(phi).toFloat()
    }

    /** 원과 다리가 만나는 위쪽 부착점의 x 좌표(테스트·미리보기용). */
    fun attachTopX(centerX: Float, radius: Float, blob: DockBlob): Float {
        val phi = Math.toRadians(blob.attachAngleDeg.toDouble())
        val dx = radius * cos(phi).toFloat()
        return if (blob.wall == DockWall.LEFT) centerX - dx else centerX + dx
    }

    /** 접선 연속(G1) 확인용 — 원호가 벽·원에 만나는 접점에서의 접선 방향 경사를 절댓값으로 돌려준다. */
    fun wallContactHeightAbs(blob: DockBlob): Float = abs(blob.wallHalfPx)
}
