package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.DialLayout
import com.dogyeom.yeoboseyo.core.RadialDialGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.math.max

/**
 * v1.3.0 부채꼴 다이얼 레이아웃 — 아이콘·라벨 겹침 0 확인.
 *  - 칩 지름 40dp(안쪽)·38dp(2단 바깥)로 슬림화, 인접 칩 사이 최소 가장자리 여백 확보
 *  - 이름은 비선택 항목 아래 라벨로 깔지 않고, 선택 항목만 중심 버블 위 배지로 강조 — 배지가 어떤 칩도 침범하지 않는다
 */
class RadialDialV130Test {

    private val density = 3f
    private val screenW = 1080f
    private val screenH = 2340f

    private fun layout(
        count: Int,
        cx: Float = 1000f,
        cy: Float = 1100f,
        sw: Float = screenW,
        sh: Float = screenH
    ): DialLayout = RadialDialGeometry.layout(
        itemCount = count,
        bubbleCenterX = cx,
        bubbleCenterY = cy,
        bubbleRadiusPx = 50f,
        screenW = sw,
        screenH = sh,
        density = density
    )

    @Test
    fun `chip radius is slimmed to 20dp or less`() {
        assertTrue(RadialDialGeometry.ITEM_DIAMETER_DP <= 40.01f)
        assertTrue(RadialDialGeometry.TWO_RING_ITEM_DIAMETER_DP <= 38.01f)
        assertTrue(RadialDialGeometry.ITEM_DIAMETER_DP >= 36f)
        assertTrue(RadialDialGeometry.TWO_RING_ITEM_DIAMETER_DP >= 34f)
        assertEquals(RadialDialGeometry.ITEM_DIAMETER_DP / 2f, layout(5).itemRadiusPx / density, 0.001f)
    }

    @Test
    fun `adjacent chips keep a clear edge gap for every item count`() {
        for (n in 2..12) {
            val l = layout(n, cx = if (n % 2 == 0) 1000f else 80f)
            val gap = RadialDialGeometry.minChipGapDp(l, density)
            assertTrue("n=$n chipGap=${gap}dp 가 너무 좁다", gap >= 2.5f)
        }
        // 가장 빽빽한 6개(1단 끝 각도)와 12개(2단)에서도 2.5dp 이상 여백
        assertTrue(RadialDialGeometry.minChipGapDp(layout(6), density) >= 2.5f)
        assertTrue(RadialDialGeometry.minChipGapDp(layout(12), density) >= 2.5f)
    }

    @Test
    fun `chips never overlap the center bubble`() {
        for (n in 2..12) {
            val l = layout(n)
            val centerR = l.bubbleRadiusPx
            for (s in l.slots) {
                val dist = hypot(s.x - l.centerX, s.y - l.centerY)
                assertTrue("n=$n slot=${s.index}", dist >= centerR + l.itemRadiusPx)
            }
        }
    }

    private fun rectCircleDistance(
        rectLeft: Float, rectTop: Float, rectRight: Float, rectBottom: Float,
        cx: Float, cy: Float
    ): Float {
        // 원 중심에서 사각형까지의 최소 거리(사각형 안이면 0)
        val nx = cx.coerceIn(rectLeft, rectRight)
        val ny = cy.coerceIn(rectTop, rectBottom)
        return hypot(cx - nx, cy - ny)
    }

    @Test
    fun `selection badge sits above the whole fan and never touches any chip or the bubble`() {
        val badgeW = 240f // 80dp — '카카오톡' 같은 긴 이름
        val badgeH = 90f  // 30dp
        val cases = listOf(
            Triple(6, 1000f, 1100f),
            Triple(7, 1000f, 1100f),
            Triple(9, 1000f, 1100f),
            Triple(12, 1000f, 1100f),
            Triple(6, 80f, 1100f),
            Triple(8, 80f, 1400f),
            Triple(5, 1000f, 700f),
            Triple(6, 1000f, 1700f),
            Triple(4, 1000f, 1100f),
            Triple(2, 80f, 600f)
        )
        for ((n, cx, cy) in cases) {
            val l = layout(n, cx = cx, cy = cy)
            val (bx, by) = RadialDialGeometry.selectionBadgeCenter(l, badgeW, badgeH, density)
            val left = bx - badgeW / 2f
            val top = by - badgeH / 2f
            val right = bx + badgeW / 2f
            val bottom = by + badgeH / 2f
            // 화면 안
            assertTrue("n=$n badge=($left,$top,$right,$bottom)", left >= 0f && right <= screenW && top >= 0f && bottom <= screenH)
            // 부채꼴 전체의 가장 위쪽 끝보다 gap 만큼 위
            val fanTop = l.slots.minOf { it.y - l.itemRadiusPx }
            assertTrue("n=$n cy=$cy badgeBottom=$bottom fanTop=$fanTop", bottom <= fanTop - RadialDialGeometry.BADGE_GAP_DP * density + 0.01f)
            // 어떤 칩 원과도 겹치지 않는다(원 중심~사각형 최소 거리 ≥ 칩 반지름)
            for (s in l.slots) {
                val dist = rectCircleDistance(left, top, right, bottom, s.x, s.y)
                assertTrue("n=$n slot=${s.index} dist=$dist chipR=${l.itemRadiusPx}", dist >= l.itemRadiusPx)
            }
            // 칩이 아니라 부채꼴 위라서 중심 버블과도 겹치지 않는다
            val bubbleDist = rectCircleDistance(left, top, right, bottom, l.centerX, l.centerY)
            assertTrue("n=$n bubbleDist=$bubbleDist", bubbleDist >= l.bubbleRadiusPx)
        }
    }

    @Test
    fun `selection badge clears a taller recognition speech bubble when it pokes above the fan`() {
        // AFTER_STT: 중심 말풍선이 부채꼴 위로 올라오면 배지는 말풍선 위로 더 올라간다
        val l = layout(7)
        val speechHalf = 400f // 칩 꼭대기보다 높은 말풍선
        val badgeW = 200f
        val badgeH = 90f
        val (_, by) = RadialDialGeometry.selectionBadgeCenter(l, badgeW, badgeH, density, speechHalf)
        val bottom = by + badgeH / 2f
        assertTrue(bottom <= l.centerY - speechHalf - RadialDialGeometry.BADGE_GAP_DP * density + 0.01f)
        // 말풍선이 낮으면(부채꼴 위가 더 높으면) 그대로 부채꼴 위
        val (_, plainY) = RadialDialGeometry.selectionBadgeCenter(l, badgeW, badgeH, density, 75f)
        assertTrue(plainY > by)
    }

    @Test
    fun `selection badge falls back below the fan when the bubble sits at the top edge`() {
        val l = layout(6, cx = 1000f, cy = 150f)
        val badgeW = 240f
        val badgeH = 90f
        val (bx, by) = RadialDialGeometry.selectionBadgeCenter(l, badgeW, badgeH, density)
        val left = bx - badgeW / 2f
        val top = by - badgeH / 2f
        val right = bx + badgeW / 2f
        val bottom = by + badgeH / 2f
        assertTrue(top >= RadialDialGeometry.BADGE_SCREEN_MARGIN_DP * density - 0.01f)
        assertTrue(bottom <= screenH)
        assertTrue(left >= 0f && right <= screenW)
        // 화면 위꼭지에 붙어도 어떤 칩과도 겹치지 않는다
        for (s in l.slots) {
            assertTrue(rectCircleDistance(left, top, right, bottom, s.x, s.y) >= l.itemRadiusPx)
        }
        // 위가 아니라 부채꼴 아래쪽에 놓인다
        val fanBottom = l.slots.maxOf { it.y + l.itemRadiusPx }
        assertTrue(top >= fanBottom + RadialDialGeometry.BADGE_GAP_DP * density - 0.01f)
    }

    @Test
    fun `badge gap constant keeps the name badge clear of the fan top edge`() {
        assertTrue(RadialDialGeometry.BADGE_GAP_DP in 6f..16f)
        val l = layout(5)
        val badgeH = 90f
        val (_, by) = RadialDialGeometry.selectionBadgeCenter(l, 160f, badgeH, density)
        val fanTop = l.slots.minOf { it.y - l.itemRadiusPx }
        assertEquals(
            RadialDialGeometry.BADGE_GAP_DP * density,
            fanTop - (by + badgeH / 2f),
            0.5f
        )
        assertFalse(l.slots.isEmpty())
        assertTrue(max(0f, 1f) > 0f)
    }
}
