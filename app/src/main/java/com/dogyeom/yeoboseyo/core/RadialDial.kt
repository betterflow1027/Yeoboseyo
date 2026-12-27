package com.dogyeom.yeoboseyo.core

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * 다이얼이 펼쳐지는 방향 — 부채꼴이 열리는 쪽.
 *  - 버블이 오른쪽 벽 → LEFT, 왼쪽 벽 → RIGHT (기존)
 *  - v1.5.0: 위쪽 벽(상단 도킹) → DOWN(아래쪽 반원), 아래쪽 벽(하단 도킹) → UP(위쪽 반원)
 */
enum class DialSide { LEFT, RIGHT, UP, DOWN }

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
 *  - v1.5.0 4방향: 버블이 붙은 가장자리의 반대쪽 반원으로 펼쳐진다 — LEFT → 오른쪽 반원, RIGHT → 왼쪽 반원,
 *    **TOP → 아래쪽 반원(DOWN), BOTTOM → 위쪽 반원(UP)**.
 *  - 항목이 7개 이상이면 안쪽(93dp)/바깥쪽(128dp) 2단 + 항목 38~40dp 로 겹침을 막는다.
 *  - 닫기 ✕ 와 v1.5.0 산책 ON/OFF 미니 버튼은 부채꼴 축의 **수직 양쪽**(좌우 벽이면 위·아래, 상·하 벽이면 좌·우)에 놓여
 *    어떤 칩과도 겹치지 않는다.
 */
object RadialDialGeometry {
    const val BASE_RADIUS_DP = 93f
    const val MIN_RADIUS_DP = 88f
    const val MAX_RADIUS_DP = 96f
    const val OUTER_RING_RADIUS_DP = 128f
    const val MIN_SWEEP_DEG = 120f
    const val MAX_SWEEP_DEG = 140f
    const val BASE_SWEEP_DEG = 130f
    const val ITEM_DIAMETER_DP = 40f
    const val TWO_RING_ITEM_DIAMETER_DP = 38f
    const val TWO_RING_THRESHOLD = 7
    const val MAX_ITEMS = 12 // 클립보드 1 + 최근 앱 최대 10 + 기타 1
    const val EDGE_MARGIN_DP = 4f
    const val TOP_MARGIN_DP = 28f
    const val BOTTOM_RESERVED_DP = 48f
    const val HIT_SLOP_DP = 10f
    const val OUTSIDE_MARGIN_DP = 14f
    /** 겹침 방지 비교에 쓰는 최소 간격 여유분(dp) — 칩 사이 숨 쉴 틈(v1.3.0: 2 → 6dp). */
    private const val GAP_EXTRA_DP = 6f
    /** 선택 항목 이름 배지와 중심 버블(또는 말풍선) 사이 여백(dp). */
    const val BADGE_GAP_DP = 10f
    /** 배지와 화면 가장자리 사이 최소 여백(dp). */
    const val BADGE_SCREEN_MARGIN_DP = 8f

    /** 닫기 ✕ 미니 버튼(지름 28dp). */
    const val CLOSE_RADIUS_DP = 14f
    const val CLOSE_TOUCH_DP = 22f
    const val CLOSE_GAP_DP = 20f
    /** v1.5.0 산책 ON/OFF 미니 버튼(지름 32dp). */
    const val ROAM_RADIUS_DP = 16f
    const val ROAM_TOUCH_DP = 24f
    const val ROAM_GAP_DP = 20f
    /** 미니 버튼 중심과 화면 가장자리 사이 최소 여백(dp). */
    const val MINI_EDGE_MARGIN_DP = 10f

    /** 좌우 2방향 시절 API — 버블이 화면 오른쪽 절반이면 LEFT, 왼쪽 절반이면 RIGHT. */
    fun sideFor(bubbleCenterX: Float, screenW: Float): DialSide =
        if (bubbleCenterX >= screenW / 2f) DialSide.LEFT else DialSide.RIGHT

    /**
     * v1.5.0 4방향 — 버블 중심에서 가장 가까운 화면 가장자리의 **반대쪽**으로 부채꼴이 열린다.
     * 위·아래 가장자리까지의 거리가 좌우보다 짧을 때만 상·하로 펼치고, 아니면 기존 좌우 규칙(정확히 절반이면 LEFT)을 따른다.
     */
    fun sideFor(bubbleCenterX: Float, bubbleCenterY: Float, screenW: Float, screenH: Float): DialSide {
        val horiz = min(bubbleCenterX, screenW - bubbleCenterX)
        val dTop = bubbleCenterY
        val dBottom = screenH - bubbleCenterY
        if (dTop < horiz && dTop <= dBottom) return DialSide.DOWN   // 위쪽 벽에 붙음 → 아래로 펼침
        if (dBottom < horiz && dBottom < dTop) return DialSide.UP   // 아래쪽 벽에 붙음 → 위로 펼침
        return if (bubbleCenterX >= screenW / 2f) DialSide.LEFT else DialSide.RIGHT
    }

    /** 부채꼴 중심 각도(도) — LEFT 180°, RIGHT 0°, UP 270°(−90°), DOWN 90°. */
    fun centerAngleFor(side: DialSide): Float = when (side) {
        DialSide.LEFT -> 180f
        DialSide.RIGHT -> 0f
        DialSide.UP -> 270f
        DialSide.DOWN -> 90f
    }

    /** 항목을 progress 0→1 로 훑을 때 각도가 커지는(+1)지 작아지는(−1)지. 왼쪽→오른쪽 순서가 되도록 정한다. */
    fun dirSignFor(side: DialSide): Float = when (side) {
        DialSide.LEFT -> 1f
        DialSide.RIGHT -> -1f
        DialSide.UP -> -1f
        DialSide.DOWN -> 1f
    }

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
        val side = sideFor(bubbleCenterX, bubbleCenterY, screenW, screenH)
        val twoRing = count >= TWO_RING_THRESHOLD
        val sweep = sweepFor(count, twoRing, BASE_RADIUS_DP)
        val itemDiameterDp = if (twoRing) TWO_RING_ITEM_DIAMETER_DP else ITEM_DIAMETER_DP
        val itemRadiusPx = itemDiameterDp / 2f * d
        val dirSign = dirSignFor(side)
        val centerAngle = centerAngleFor(side)
        val half = sweep / 2f

        val slots = ArrayList<DialSlot>(count)
        for (i in 0 until count) {
            val ring = if (twoRing) i % 2 else 0
            val radiusDp = if (ring == 0) BASE_RADIUS_DP else OUTER_RING_RADIUS_DP
            // 왼쪽→오른쪽(또는 위→아래) 순서로 호를 따라 균등 배치(겹침 방지)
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

    /** 인접한 두 칩 원 사이의 최소 가장자리 여백(dp) — 칩 지름을 뺀 값. */
    fun minChipGapDp(layout: DialLayout, density: Float): Float {
        val d = if (density > 0f) density else 1f
        val chipDiameterDp = layout.itemRadiusPx * 2f / d
        return minCenterDistanceDp(layout, density) - chipDiameterDp
    }

    /**
     * 선택(하이라이트)된 항목의 이름 배지 중심 좌표(px).
     *  - 부채꼴 칩·중심 버블 어느 것과도 절대 겹치지 않게 **부채꼴 전체의 가장 위쪽 끝보다 위**에 둔다.
     *    (가로로는 중심 버블 x 기준, 화면 좌우 여백 안으로 가둔다)
     *  - 위 공간이 모자라면(화면 위쪽에 붙은 버블) 부채꼴 가장 아래쪽 끝 아래로 내린다.
     *  - 전체 배지 사각형은 화면 안에 들어온다.
     *  - [centerHalfHeightPx] 는 중심 버블 또는 인식 텍스트 말풍선의 반높이(px).
     */
    fun selectionBadgeCenter(
        layout: DialLayout,
        badgeW: Float,
        badgeH: Float,
        density: Float,
        centerHalfHeightPx: Float = layout.bubbleRadiusPx
    ): Pair<Float, Float> {
        val d = if (density > 0f) density else 1f
        val gap = BADGE_GAP_DP * d
        val margin = BADGE_SCREEN_MARGIN_DP * d
        val halfW = badgeW / 2f
        val minX = margin + halfW
        val maxX = layout.screenW - margin - halfW
        val x = if (maxX >= minX) layout.centerX.coerceIn(minX, maxX) else layout.screenW / 2f

        // 1순위: 부채꼴(모든 칩 + 중심 버블·말풍선)의 가장 위쪽 끝보다 위 — 어떤 칩과도 겹침 0
        var topEdge = layout.centerY - centerHalfHeightPx
        for (s in layout.slots) topEdge = minOf(topEdge, s.y - layout.itemRadiusPx)
        var y = topEdge - gap - badgeH / 2f
        if (y - badgeH / 2f < margin) {
            // 위 공간이 모자라면 부채꼴 가장 아래쪽 끝 아래로
            var bottomEdge = layout.centerY + centerHalfHeightPx
            for (s in layout.slots) bottomEdge = maxOf(bottomEdge, s.y + layout.itemRadiusPx)
            y = bottomEdge + gap + badgeH / 2f
        }
        y = y.coerceIn(margin + badgeH / 2f, (layout.screenH - margin - badgeH / 2f).coerceAtLeast(margin + badgeH / 2f))
        return x to y
    }

    // ── v1.5.0 미니 버튼(닫기 ✕ · 산책 ON/OFF) — 부채꼴과 겹침 0% ───────

    /**
     * 미니 버튼 중심(px) — 부채꼴이 열리는 축의 **수직 양쪽**에 대칭으로 놓는다.
     *  - 좌·우 벽(LEFT/RIGHT): 닫기 = 중심 버블 아래(90°), 산책 = 중심 버블 위(270°) — 기존 ✕ 자리 그대로.
     *  - 상·하 벽(UP/DOWN): 닫기 = 중심 버블 오른쪽(0°), 산책 = 중심 버블 왼쪽(180°).
     * 부채꼴 칩은 ±(sweep/2)° 안에만 있으므로 수직 방향은 어떤 칩·중심 버블과도 겹치지 않고,
     * 화면 가장자리 여백 안으로 클램핑한다.
     */
    private fun miniButtonCenter(
        layout: DialLayout,
        density: Float,
        centerHalfHeightPx: Float,
        centerHalfWidthPx: Float,
        radiusPx: Float,
        gapDp: Float,
        angleDeg: Float
    ): Pair<Float, Float> {
        val d = if (density > 0f) density else 1f
        val horizontal = angleDeg == 0f || angleDeg == 180f
        val half = max(layout.bubbleRadiusPx, if (horizontal) centerHalfWidthPx else centerHalfHeightPx)
        val dist = half + gapDp * d + radiusPx
        val rad = Math.toRadians(angleDeg.toDouble())
        val rawX = layout.centerX + dist * cos(rad).toFloat()
        val rawY = layout.centerY + dist * sin(rad).toFloat()
        val margin = radiusPx + MINI_EDGE_MARGIN_DP * d
        val minX = margin
        val maxX = layout.screenW - margin
        val minY = margin
        val maxY = layout.screenH - margin
        val x = if (maxX >= minX) rawX.coerceIn(minX, maxX) else layout.screenW / 2f
        val y = if (maxY >= minY) rawY.coerceIn(minY, maxY) else layout.screenH / 2f
        return x to y
    }

    /** 닫기 ✕ 배지 중심(px). */
    fun closeBadgeCenter(
        layout: DialLayout,
        density: Float,
        centerHalfHeightPx: Float = layout.bubbleRadiusPx,
        centerHalfWidthPx: Float = layout.bubbleRadiusPx
    ): Pair<Float, Float> {
        val verticalFan = layout.side == DialSide.UP || layout.side == DialSide.DOWN
        val angle = if (verticalFan) 0f else 90f
        return miniButtonCenter(
            layout, density, centerHalfHeightPx, centerHalfWidthPx, CLOSE_RADIUS_DP * density, CLOSE_GAP_DP, angle
        )
    }

    /** v1.5.0 산책 ON/OFF 미니 버튼 중심(px) — 닫기 ✕ 의 정반대쪽. */
    fun roamBadgeCenter(
        layout: DialLayout,
        density: Float,
        centerHalfHeightPx: Float = layout.bubbleRadiusPx,
        centerHalfWidthPx: Float = layout.bubbleRadiusPx
    ): Pair<Float, Float> {
        val verticalFan = layout.side == DialSide.UP || layout.side == DialSide.DOWN
        val angle = if (verticalFan) 180f else 270f
        return miniButtonCenter(
            layout, density, centerHalfHeightPx, centerHalfWidthPx, ROAM_RADIUS_DP * density, ROAM_GAP_DP, angle
        )
    }
}
