package com.dogyeom.yeoboseyo.core

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** 다이얼이 펼쳐지는 방향 — 버블이 오른쪽 가장자리면 LEFT, 왼쪽 가장자리면 RIGHT. */
enum class DialSide { LEFT, RIGHT }

/**
 * 부채꼴 다이얼 위 한 항목의 중심 좌표(px).
 * [ring] 0 = 안쪽(기본 반경 93dp), 1 = 바깥쪽(2단, 128dp).
 */
data class DialSlot(
    val index: Int,
    val x: Float,
    val y: Float,
    val radiusDp: Float,
    val angleDeg: Float,
    val ring: Int
)

data class DialLayout(
    val side: DialSide,
    val centerX: Float,
    val centerY: Float,
    val bubbleRadiusPx: Float,
    val itemRadiusPx: Float,
    val sweepDeg: Float,
    val twoRing: Boolean,
    val slots: List<DialSlot>,
    val screenW: Float,
    val screenH: Float,
    /** 이 반경 밖을 누르면 '바깥쪽 빈 영역' → 닫기. */
    val reachPx: Float
)

/**
 * 초컴팩트 한 손 부채꼴 다이얼 배치 계산(순수 로직).
 *  - 반지름 93dp(88~96dp 범위) · 부채꼴 120~140° — 엄지를 살짝만 움직여 위·아래 끝까지 닿는다.
 *  - 버블이 화면 오른쪽 절반이면 왼쪽으로, 왼쪽 절반이면 오른쪽으로 자동 반전.
 *  - 항목이 7개 이상이면 안쪽(93dp)/바깥쪽(128dp) 2단 + 항목 40dp 로 겹침을 막는다.
 */
object RadialDialGeometry {
    const val BASE_RADIUS_DP = 93f
    const val MIN_RADIUS_DP = 88f
    const val MAX_RADIUS_DP = 96f
    const val OUTER_RING_RADIUS_DP = 128f
    const val MIN_SWEEP_DEG = 120f
    const val MAX_SWEEP_DEG = 140f
    const val BASE_SWEEP_DEG = 130f
    const val ITEM_DIAMETER_DP = 42f
    const val TWO_RING_ITEM_DIAMETER_DP = 40f
    const val TWO_RING_THRESHOLD = 7
    const val MAX_ITEMS = 12 // 클립보드 1 + 최근 앱 최대 10 + 기타 1
    const val EDGE_MARGIN_DP = 4f
    const val TOP_MARGIN_DP = 28f
    const val BOTTOM_RESERVED_DP = 48f
    const val HIT_SLOP_DP = 10f
    const val OUTSIDE_MARGIN_DP = 14f
    /** 겹침 방지 비교에 쓰는 최소 간격 여유분(dp). */
    private const val GAP_EXTRA_DP = 2f

    fun sideFor(bubbleCenterX: Float, screenW: Float): DialSide =
        if (bubbleCenterX >= screenW / 2f) DialSide.LEFT else DialSide.RIGHT

    /** 항목 수에 맞는 부채꼴 각도(120~140°). 겹치지 않을 만큼만 넓히고 최대 140° 에서 멈춘다. */
    fun sweepFor(itemCount: Int, twoRing: Boolean, radiusDp: Float = BASE_RADIUS_DP): Float {
        if (twoRing) return MAX_SWEEP_DEG
        if (itemCount <= 1) return MIN_SWEEP_DEG
        val needed = (ITEM_DIAMETER_DP + GAP_EXTRA_DP) / (2f * radiusDp)
        val minGapDeg = Math.toDegrees(2.0 * asin(needed.coerceAtMost(1f).toDouble())).toFloat()
        return ((itemCount - 1) * minGapDeg).coerceIn(MIN_SWEEP_DEG, MAX_SWEEP_DEG)
    }

    fun layout(
        itemCount: Int,
        bubbleCenterX: Float,
        bubbleCenterY: Float,
        bubbleRadiusPx: Float,
        screenW: Float,
        screenH: Float,
        density: Float,
        edgeMarginDp: Float = EDGE_MARGIN_DP,
        topMarginDp: Float = TOP_MARGIN_DP,
        bottomReservedDp: Float = BOTTOM_RESERVED_DP
    ): DialLayout {
        val d = if (density > 0f) density else 1f
        val count = itemCount.coerceIn(0, MAX_ITEMS)
        val side = sideFor(bubbleCenterX, screenW)
        val twoRing = count >= TWO_RING_THRESHOLD
        val sweep = sweepFor(count, twoRing, BASE_RADIUS_DP)
        val itemDiameterDp = if (twoRing) TWO_RING_ITEM_DIAMETER_DP else ITEM_DIAMETER_DP
        val itemRadiusPx = itemDiameterDp / 2f * d
        val dirSign = if (side == DialSide.LEFT) 1f else -1f
        val centerAngle = if (side == DialSide.LEFT) 180f else 0f
        val half = sweep / 2f

        val slots = ArrayList<DialSlot>(count)
        for (i in 0 until count) {
            val ring = if (twoRing) i % 2 else 0
            val radiusDp = if (ring == 0) BASE_RADIUS_DP else OUTER_RING_RADIUS_DP
            // 위→아래 순서로 호를 따라 균등 배치(겹침 방지)
            val progress = if (count <= 1) 0.5f else i.toFloat() / (count - 1)
            val theta = centerAngle + dirSign * (half - sweep * progress)
            val rad = Math.toRadians(theta.toDouble())
            var x = bubbleCenterX + (radiusDp * d * cos(rad)).toFloat()
            var y = bubbleCenterY + (radiusDp * d * sin(rad)).toFloat()

            val minX = itemRadiusPx + edgeMarginDp * d
            val maxX = screenW - itemRadiusPx - edgeMarginDp * d
            val minY = itemRadiusPx + topMarginDp * d
            val maxY = screenH - itemRadiusPx - bottomReservedDp * d
            x = if (maxX >= minX) x.coerceIn(minX, maxX) else screenW / 2f
            y = if (maxY >= minY) y.coerceIn(minY, maxY) else screenH / 2f
            slots.add(DialSlot(i, x, y, radiusDp, theta, ring))
        }

        val maxRadiusPx = (if (twoRing) OUTER_RING_RADIUS_DP else BASE_RADIUS_DP) * d
        val reach = maxRadiusPx + itemRadiusPx + OUTSIDE_MARGIN_DP * d
        return DialLayout(
            side = side,
            centerX = bubbleCenterX,
            centerY = bubbleCenterY,
            bubbleRadiusPx = bubbleRadiusPx,
            itemRadiusPx = itemRadiusPx,
            sweepDeg = sweep,
            twoRing = twoRing,
            slots = slots,
            screenW = screenW,
            screenH = screenH,
            reachPx = reach
        )
    }

    /** 터치 좌표에서 가장 가까운 항목 인덱스. 없으면 -1. */
    fun hitTest(layout: DialLayout, x: Float, y: Float, slopPx: Float = 0f): Int {
        var best = -1
        var bestDist = Float.MAX_VALUE
        val limit = layout.itemRadiusPx + slopPx
        for (s in layout.slots) {
            val dist = hypot(x - s.x, y - s.y)
            if (dist <= limit && dist < bestDist) {
                bestDist = dist
                best = s.index
            }
        }
        return best
    }

    /** 다이얼 영역 밖(바깥쪽 빈 영역)인지 — 그곳을 탭하면 닫는다. */
    fun isOutside(layout: DialLayout, x: Float, y: Float): Boolean =
        hypot(x - layout.centerX, y - layout.centerY) > layout.reachPx

    /** 항목 중심 사이의 최소 거리(dp) — 겹침 검증용. */
    fun minCenterDistanceDp(layout: DialLayout, density: Float): Float {
        val d = if (density > 0f) density else 1f
        var min = Float.MAX_VALUE
        for (a in layout.slots.indices) {
            for (b in a + 1 until layout.slots.size) {
                val dist = hypot(
                    layout.slots[a].x - layout.slots[b].x,
                    layout.slots[a].y - layout.slots[b].y
                ) / d
                if (dist < min) min = dist
            }
        }
        return if (min == Float.MAX_VALUE) 0f else min
    }
}
