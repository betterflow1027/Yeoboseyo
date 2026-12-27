package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.DialLayout
import com.dogyeom.yeoboseyo.core.DialSide
import com.dogyeom.yeoboseyo.core.RadialDialGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * v1.5.0 4방향 도킹 부채꼴 다이얼 — 상·하 펼침 방향과 미니 버튼(닫기 ✕ · 산책 ON/OFF) 겹침 0% 테스트.
 */
class DockEdgeDialTest {

    private val density = 3f
    private val sw = 1080f
    private val sh = 2340f
    private val bubbleR = 60f

    private fun layoutFor(side: DialSide, count: Int): DialLayout {
        val (cx, cy) = when (side) {
            DialSide.LEFT -> (sw - 0.92f * bubbleR) to 1170f        // 오른쪽 벽에 붙은 버블 → 왼쪽 반원
            DialSide.RIGHT -> (0.92f * bubbleR) to 1170f           // 왼쪽 벽 → 오른쪽 반원
            DialSide.DOWN -> 540f to (120f + 0.92f * bubbleR)      // 위쪽 벽 → 아래쪽 반원
            DialSide.UP -> 540f to (sh - 120f - 0.92f * bubbleR)   // 아래쪽 벽 → 위쪽 반원
        }
        return RadialDialGeometry.layout(
            itemCount = count,
            bubbleCenterX = cx,
            bubbleCenterY = cy,
            bubbleRadiusPx = bubbleR,
            screenW = sw,
            screenH = sh,
            density = density
        )
    }

    @Test
    fun `dial side opens away from the docked edge in all four directions`() {
        assertEquals(DialSide.LEFT, layoutFor(DialSide.LEFT, 6).side)
        assertEquals(DialSide.RIGHT, layoutFor(DialSide.RIGHT, 6).side)
        assertEquals(DialSide.DOWN, layoutFor(DialSide.DOWN, 6).side)
        assertEquals(DialSide.UP, layoutFor(DialSide.UP, 6).side)

        // 4방향 sideFor: 버블이 붙은 가장자리의 반대쪽으로
        assertEquals(DialSide.LEFT, RadialDialGeometry.sideFor(1000f, 1170f, sw, sh))
        assertEquals(DialSide.RIGHT, RadialDialGeometry.sideFor(80f, 1170f, sw, sh))
        assertEquals(DialSide.DOWN, RadialDialGeometry.sideFor(540f, 180f, sw, sh))
        assertEquals(DialSide.UP, RadialDialGeometry.sideFor(540f, sh - 160f, sw, sh))
        // 기존 좌우 규칙(정확히 절반은 LEFT) 유지 — 중앙의 버블도 가로 동률이면 LEFT
        assertEquals(DialSide.LEFT, RadialDialGeometry.sideFor(540f, 1170f, sw, sh))
        assertEquals(DialSide.LEFT, RadialDialGeometry.sideFor(1000f, 1080f))
        assertEquals(DialSide.RIGHT, RadialDialGeometry.sideFor(80f, 1080f))
    }

    @Test
    fun `fan angles point down from the top edge and up from the bottom edge`() {
        assertEquals(90f, RadialDialGeometry.centerAngleFor(DialSide.DOWN), 1e-4f)
        assertEquals(270f, RadialDialGeometry.centerAngleFor(DialSide.UP), 1e-4f)
        assertEquals(180f, RadialDialGeometry.centerAngleFor(DialSide.LEFT), 1e-4f)
        assertEquals(0f, RadialDialGeometry.centerAngleFor(DialSide.RIGHT), 1e-4f)

        // TOP 도킹(아래쪽 반원): 모든 칩이 버블 아래 + 좌우로 펼쳐진다
        for (n in 2..12) {
            val l = layoutFor(DialSide.DOWN, n)
            assertTrue("n=$n", l.slots.all { it.y > l.centerY })
            assertTrue("n=$n 왼쪽 끝", l.slots.any { it.x < l.centerX - 100f })
            assertTrue("n=$n 오른쪽 끝", l.slots.any { it.x > l.centerX + 100f })
            // 첫 항목(클립보드)은 왼쪽, 마지막(기타)은 오른쪽
            assertTrue(l.slots.first().x < l.slots.last().x)
            for (s in l.slots) {
                assertTrue("chip angles within the lower half: ${s.angleDeg}", s.angleDeg in 0f..180f)
                assertTrue(hypot(s.x - l.centerX, s.y - l.centerY) >= l.bubbleRadiusPx + l.itemRadiusPx)
            }
        }
        // BOTTOM 도킹(위쪽 반원): 모든 칩이 버블 위
        for (n in 2..12) {
            val l = layoutFor(DialSide.UP, n)
            assertTrue("n=$n", l.slots.all { it.y < l.centerY })
            assertTrue(l.slots.first().x < l.slots.last().x)
            for (s in l.slots) {
                assertTrue("chip angles within the upper half: ${s.angleDeg}", s.angleDeg in 180f..360f)
                assertTrue(hypot(s.x - l.centerX, s.y - l.centerY) >= l.bubbleRadiusPx + l.itemRadiusPx)
            }
        }
        // 기존 좌우는 그대로
        val left = layoutFor(DialSide.LEFT, 5)
        assertTrue(left.slots.all { it.x <= left.centerX })
        val right = layoutFor(DialSide.RIGHT, 5)
        assertTrue(right.slots.all { it.x >= right.centerX })
    }

    @Test
    fun `vertical fans keep every chip inside the screen bounds`() {
        val topReserved = RadialDialGeometry.TOP_MARGIN_DP * density
        val bottomReserved = RadialDialGeometry.BOTTOM_RESERVED_DP * density
        for (side in listOf(DialSide.DOWN, DialSide.UP)) {
            for (n in 2..12) {
                val l = layoutFor(side, n)
                for (s in l.slots) {
                    assertTrue("$side n=$n x=${s.x}", s.x >= l.itemRadiusPx - 0.01f && s.x <= sw - l.itemRadiusPx + 0.01f)
                    assertTrue("$side n=$n y=${s.y}", s.y >= l.itemRadiusPx + topReserved - 0.01f)
                    assertTrue("$side n=$n y=${s.y}", s.y <= sh - l.itemRadiusPx - bottomReserved + 0.01f)
                }
            }
        }
    }

    @Test
    fun `close and roam mini buttons never overlap chips the bubble or each other on any side`() {
        val closeR = RadialDialGeometry.CLOSE_RADIUS_DP * density
        val roamR = RadialDialGeometry.ROAM_RADIUS_DP * density
        assertEquals(14f, RadialDialGeometry.CLOSE_RADIUS_DP, 1e-6f)
        assertEquals(16f, RadialDialGeometry.ROAM_RADIUS_DP, 1e-6f)
        assertEquals(32f, RadialDialGeometry.ROAM_RADIUS_DP * 2f, 1e-6f)

        for (side in DialSide.values()) {
            for (n in 2..12) {
                val l = layoutFor(side, n)
                val (closeX, closeY) = RadialDialGeometry.closeBadgeCenter(l, density)
                val (roamX, roamY) = RadialDialGeometry.roamBadgeCenter(l, density)

                // 화면 안(가장자리 여백 안)
                for ((mx, my, mr, name) in listOf(
                    listOf(closeX, closeY, closeR, "close"),
                    listOf(roamX, roamY, roamR, "roam")
                ).map { Quad(it[0] as Float, it[1] as Float, it[2] as Float, it[3] as String) }) {
                    assertTrue("$side n=$n $name x=$mx", mx >= mr + RadialDialGeometry.MINI_EDGE_MARGIN_DP * density - 0.01f)
                    assertTrue("$side n=$n $name x=$mx", mx <= sw - mr - RadialDialGeometry.MINI_EDGE_MARGIN_DP * density + 0.01f)
                    assertTrue("$side n=$n $name y=$my", my >= mr + RadialDialGeometry.MINI_EDGE_MARGIN_DP * density - 0.01f)
                    assertTrue("$side n=$n $name y=$my", my <= sh - mr - RadialDialGeometry.MINI_EDGE_MARGIN_DP * density + 0.01f)
                }

                // 서로 겹치지 않는다
                val dCloseRoam = hypot(closeX - roamX, closeY - roamY)
                assertTrue("$side n=$n close-roam=$dCloseRoam", dCloseRoam >= closeR + roamR + 1f)

                // 어떤 칩과도 겹치지 않는다
                for (s in l.slots) {
                    val dc = hypot(closeX - s.x, closeY - s.y)
                    assertTrue("$side n=$n chip=${s.index} close dist=$dc", dc >= closeR + l.itemRadiusPx + 0.5f)
                    val dr = hypot(roamX - s.x, roamY - s.y)
                    assertTrue("$side n=$n chip=${s.index} roam dist=$dr", dr >= roamR + l.itemRadiusPx + 0.5f)
                }
                // 중심 버블과도 겹치지 않는다
                assertTrue("$side n=$n close bubble", hypot(closeX - l.centerX, closeY - l.centerY) >= closeR + l.bubbleRadiusPx + 0.5f)
                assertTrue("$side n=$n roam bubble", hypot(roamX - l.centerX, roamY - l.centerY) >= roamR + l.bubbleRadiusPx + 0.5f)
            }
        }
    }

    @Test
    fun `mini buttons sit opposite each other perpendicular to the fan axis`() {
        // 좌우 벽(왼쪽 반원): 닫기 = 아래(90°), 산책 = 위(270°) — 기존 ✕ 자리 그대로
        val left = layoutFor(DialSide.LEFT, 6)
        val (cx1, cy1) = RadialDialGeometry.closeBadgeCenter(left, density)
        val (rx1, ry1) = RadialDialGeometry.roamBadgeCenter(left, density)
        assertEquals("가까운 벽 쪽에서 화면 안으로 클램핑될 뿐, 버블 중심 x 근처", left.centerX, cx1, 30f)
        assertTrue(cy1 > left.centerY)
        assertEquals("화면 안으로 클램핑 — 버블 중심 x 근처", left.centerX, rx1, 30f)
        assertTrue(ry1 < left.centerY)
        // 상·하 벽(위/아래 반원): 닫기 = 오른쪽(0°), 산책 = 왼쪽(180°)
        val down = layoutFor(DialSide.DOWN, 6)
        val (cx2, cy2) = RadialDialGeometry.closeBadgeCenter(down, density)
        val (rx2, ry2) = RadialDialGeometry.roamBadgeCenter(down, density)
        assertEquals(down.centerY, cy2, 0.01f)
        assertTrue(cx2 > down.centerX)
        assertEquals(down.centerY, ry2, 0.01f)
        assertTrue(rx2 < down.centerX)
        // 산책 버튼은 닫기 버튼의 정반대쪽 — 위/아래·좌/우 반대 방향
        assertTrue(left.centerY - ry1 > 0f && cy1 - left.centerY > 0f)
        assertTrue((cx2 - down.centerX) * (rx2 - down.centerX) < 0f)
    }

    @Test
    fun `selection badge keeps clearing the fan for top and bottom fans`() {
        val badgeW = 240f
        val badgeH = 90f
        for (side in listOf(DialSide.DOWN, DialSide.UP)) {
            for (n in listOf(4, 6, 9, 12)) {
                val l = layoutFor(side, n)
                val (bx, by) = RadialDialGeometry.selectionBadgeCenter(l, badgeW, badgeH, density)
                val left = bx - badgeW / 2f
                val top = by - badgeH / 2f
                val right = bx + badgeW / 2f
                val bottom = by + badgeH / 2f
                assertTrue("$side n=$n badge in screen", left >= 0f && right <= sw && top >= 0f && bottom <= sh)
                for (s in l.slots) {
                    val nx = s.x.coerceIn(left, right)
                    val ny = s.y.coerceIn(top, bottom)
                    assertTrue("$side n=$n chip${s.index}", hypot(s.x - nx, s.y - ny) >= l.itemRadiusPx)
                }
                assertFalse(l.slots.isEmpty())
            }
        }
    }

    private data class Quad(val x: Float, val y: Float, val r: Float, val name: String)
}
