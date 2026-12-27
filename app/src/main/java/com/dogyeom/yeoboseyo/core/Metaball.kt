package com.dogyeom.yeoboseyo.core

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** 버블이 붙어 있는 벽(화면 왼쪽/오른쪽 가장자리). */
enum class DockWall { LEFT, RIGHT }

/**
 * 벽에 붙은 메타볼(액체 방울)의 형태 파라미터(px).
 *  - [neckHalfPx]: 벽과 만나는 액체 목의 반높이. 도킹 상태에서는 넓고, 늘어날수록 가늘어진다.
 *  - [attachAngleDeg]: 벽 방향(0°)에서 잰, 액체 다리가 원과 만나는 각도. 늘어날수록 원의 벽 쪽(0°)으로 모인다.
 *  - [overhangPx]: 벽 바깥으로 살짝 넘쳐 그려 화면 가장자리의 1px 틈을 막는다(뷰가 잘라 낸다).
 *  - [ctrlWallInsetPx] · [ctrlBackPx]: 베지어 제어점 거리 — 필렛/다리의 오목한 곡률을 만든다.
 *  - [stretch]: 0(도킹) ~ 1(끊어지기 직전).
 *  - [fillet]: 필렛/다리를 드러내는 정도 0~1(벽 착지 때 차오른다).
 */
data class DockBlob(
    val wall: DockWall,
    val neckHalfPx: Float,
    val attachAngleDeg: Float,
    val overhangPx: Float,
    val ctrlWallInsetPx: Float,
    val ctrlBackPx: Float,
    val stretch: Float,
    val fillet: Float
)

/**
 * 쫀득한 메타볼(구이) 버블의 순수 기하 계산 — 안드로이드 의존 없음.
 *
 *  - 벽에 붙어 있을 때(Docked): 원과 화면 가장자리 사이에 오목한 필렛이 생겨 한 몸처럼 녹아 붙는다.
 *  - 벽에서 떼어낼 때(Pull): 벽과 버블이 멀어질수록 액체 다리가 가늘어지며 늘어나고,
 *    벽~버블 가장자리 간격이 버블 반지름의 [BRIDGE_SNAP_FACTOR] 배를 넘으면 '톡' 끊어진다.
 */
object MetaballGeometry {
    /** 액체 다리가 끊어지는 간격 = 버블 반지름 × 이 값 (벽 ~ 버블 가장자리 사이 간격 기준). */
    const val BRIDGE_SNAP_FACTOR = 2.4f

    /** 도킹 필렛이 원과 만나는 각도(벽 방향 0°). */
    const val DOCK_ATTACH_DEG = 58f
    /** 한계까지 늘어났을 때 다리가 원과 만나는 각도. */
    const val STRETCH_ATTACH_DEG = 30f

    /** 벽과 닿는 액체 목의 반높이(반지름 대비). */
    const val DOCK_NECK_FACTOR = 0.54f
    const val STRETCH_NECK_FACTOR = 0.22f

    /** 첫 제어점이 벽에서 안쪽으로 들어오는 거리(벽↔부착점 간격 대비). */
    const val DOCK_CTRL_WALL = 0.62f
    const val STRETCH_CTRL_WALL = 0.50f

    /** 두 번째 제어점이 원의 접선 방향으로 물러나는 거리(반지름 대비). */
    const val DOCK_CTRL_BACK = 0.42f
    const val STRETCH_CTRL_BACK = 0.85f

    /** 화면 가장자리 1px 틈을 막기 위한 벽 바깥 넘침(px). */
    const val OVERHANG_PX = 2f

    /** 버블 중심 x 가 화면 어느 쪽 절반인지로 가까운 벽을 정한다. */
    fun wallFor(centerX: Float, screenW: Float): DockWall =
        if (centerX < screenW / 2f) DockWall.LEFT else DockWall.RIGHT

    /** 벽에서 버블 가장자리까지의 간격(px). 도킹 상태면 edgeMargin 과 같다. */
    fun gapToWall(centerX: Float, radius: Float, wall: DockWall, screenW: Float): Float =
        when (wall) {
            DockWall.LEFT -> centerX - radius
            DockWall.RIGHT -> screenW - (centerX + radius)
        }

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

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    /** 늘어난 정도([stretch] 0~1)와 필렛 정도([fillet] 0~1)로 액체 방울 형태를 계산한다. */
    fun blob(
        centerX: Float,
        radius: Float,
        screenW: Float,
        wall: DockWall,
        stretch: Float,
        fillet: Float = 1f
    ): DockBlob {
        val p = stretch.coerceIn(0f, 1f)
        val f = fillet.coerceIn(0f, 1f)
        val attachDeg = lerp(DOCK_ATTACH_DEG, STRETCH_ATTACH_DEG, p)
        val phi = Math.toRadians(attachDeg.toDouble())
        val attachX = when (wall) {
            DockWall.RIGHT -> centerX + radius * cos(phi).toFloat()
            DockWall.LEFT -> centerX - radius * cos(phi).toFloat()
        }
        val anchorX = when (wall) {
            DockWall.RIGHT -> screenW + OVERHANG_PX
            DockWall.LEFT -> -OVERHANG_PX
        }
        val dx = abs(anchorX - attachX)
        return DockBlob(
            wall = wall,
            neckHalfPx = radius * lerp(DOCK_NECK_FACTOR, STRETCH_NECK_FACTOR, p) * f,
            attachAngleDeg = attachDeg,
            overhangPx = OVERHANG_PX,
            ctrlWallInsetPx = dx * lerp(DOCK_CTRL_WALL, STRETCH_CTRL_WALL, p),
            ctrlBackPx = radius * lerp(DOCK_CTRL_BACK, STRETCH_CTRL_BACK, p),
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

    /** 원과 다리가 만나는 위쪽 부착점 좌표(테스트·미리보기용). */
    fun attachTopY(centerY: Float, radius: Float, blob: DockBlob): Float {
        val phi = Math.toRadians(blob.attachAngleDeg.toDouble())
        return centerY - radius * sin(phi).toFloat()
    }
}
