package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.DockEdge
import com.dogyeom.yeoboseyo.core.DockEdgeGeometry
import com.dogyeom.yeoboseyo.core.MetaballGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * v1.5.0 4방향 화면 가장자리 도킹 + 던진 방향(ray-to-edge) 착지 예측 — 순수 기하 테스트.
 *  - 화면 1080×2340px, 밀도 3, 버블 반지름 50px, 상단 안전 여백 120px, 하단 안전 여백 120px
 *  - 좌우 세로 범위: 56dp(168px)~하단 96dp(288px) 예약
 */
class DockEdgeGeometryTest {

    private val density = 3f
    private val sw = 1080f
    private val sh = 2340f
    private val r = 50f
    private val topSafe = 120f
    private val bottomSafe = 120f
    private val bounds = DockEdgeGeometry.bounds(
        radiusPx = r,
        screenW = sw,
        screenH = sh,
        topSafePx = topSafe,
        bottomSafePx = bottomSafe,
        density = density,
        sideTopMarginPx = 56f * density,
        sideBottomMarginPx = 96f * density,
        sideMarginX = 0f
    )

    @Test
    fun `bounds put docked centers at 0 point 92 radius and top and bottom safety lines`() {
        val docked = MetaballGeometry.dockCenterDistancePx(r)
        assertEquals(0.92f * r, docked, 1e-4f)
        assertEquals(docked, bounds.minCenterX, 1e-4f)
        assertEquals(sw - docked, bounds.maxCenterX, 1e-4f)
        assertEquals(topSafe + docked, bounds.minCenterY, 1e-4f)
        assertEquals(sh - bottomSafe - docked, bounds.maxCenterY, 1e-4f)
        // 좌우 벽 세로 허용 범위와 상하 벽 가로 허용 범위
        assertEquals(56f * density + r, bounds.sideMinCenterY, 1e-4f)
        assertEquals(sh - 96f * density - r, bounds.sideMaxCenterY, 1e-4f)
        assertEquals(r, bounds.sideMinCenterX, 1e-4f)
        assertEquals(sw - r, bounds.sideMaxCenterX, 1e-4f)
        assertEquals(4f, bounds.insetPx, 1e-4f) // 0.08R
    }

    @Test
    fun `nearest edge picks the closest of the four screen edges`() {
        assertEquals(DockEdge.LEFT, DockEdgeGeometry.nearestEdge(100f, 1000f, bounds))
        assertEquals(DockEdge.RIGHT, DockEdgeGeometry.nearestEdge(1000f, 1000f, bounds))
        assertEquals(DockEdge.TOP, DockEdgeGeometry.nearestEdge(540f, 300f, bounds))
        assertEquals(DockEdge.BOTTOM, DockEdgeGeometry.nearestEdge(540f, 2000f, bounds))
        // 정확한 중앙은 기존 규칙처럼 오른쪽(가로 우선)
        assertEquals(DockEdge.RIGHT, DockEdgeGeometry.nearestEdge(540f, 1170f, bounds))
        // 상단/하단이 좌우보다 확실히 가까우면 위·아래
        assertEquals(DockEdge.TOP, DockEdgeGeometry.nearestEdge(900f, 200f, bounds))
        assertEquals(DockEdge.BOTTOM, DockEdgeGeometry.nearestEdge(200f, 2150f, bounds))
    }

    @Test
    fun `weak release below 420 dp per second snaps to the nearest edge with safety insets`() {
        // 위쪽 가장자리 — 기준선 topSafe(120) − inset(4) = 116, 중심 = topSafe + 0.92R
        val top = DockEdgeGeometry.predictLanding(bounds, 540f, 300f, 0f, 0f)
        assertEquals(DockEdge.TOP, top.edge)
        assertFalse(top.flung)
        assertEquals(topSafe - bounds.insetPx, top.windowY, 1e-3f)
        assertEquals(540f - r, top.windowX, 1e-3f)
        assertEquals(topSafe + 0.92f * r, top.centerY, 1e-3f)

        // 아래쪽 가장자리 — 화면 아래 bottomSafe(120) 위
        val bottom = DockEdgeGeometry.predictLanding(bounds, 540f, 2000f, 0f, 0f)
        assertEquals(DockEdge.BOTTOM, bottom.edge)
        assertEquals(sh - bottomSafe - 2f * r + bounds.insetPx, bottom.windowY, 1e-3f)
        assertEquals(sh - bottomSafe - 0.92f * r, bottom.centerY, 1e-3f)
        // 도킹은 벽 안쪽으로 0.08R(inset) 만큼 살짝 파고들 뿐, 안전 여백 선을 넘지 않는다
        assertTrue("하단 창은 내비게이션 바 안전 여백 선 위", bottom.windowY + 2f * r <= sh - bottomSafe + bounds.insetPx + 1e-3f)

        // 좌우 가장자리 — 기존 0.92R 도킹 그대로
        val left = DockEdgeGeometry.predictLanding(bounds, 100f, 1000f, 0f, 0f)
        assertEquals(DockEdge.LEFT, left.edge)
        assertEquals(-bounds.insetPx, left.windowX, 1e-3f)
        assertEquals(1000f - r, left.windowY, 1e-3f)
        val right = DockEdgeGeometry.predictLanding(bounds, 1000f, 1000f, 0f, 0f)
        assertEquals(DockEdge.RIGHT, right.edge)
        assertEquals(sw - 2f * r + bounds.insetPx, right.windowX, 1e-3f)
    }

    @Test
    fun `top and bottom landing clamps along the edge into the safe area`() {
        // 꼭짓점 가까이에서 위쪽 벽이 더 가까우면 — 가로 허용 범위 [R, sw−R] 로 클램핑
        val topLeft = DockEdgeGeometry.predictLanding(bounds, 20f, 130f, 0f, 0f)
        assertEquals(DockEdge.TOP, topLeft.edge)
        assertEquals(bounds.sideMinCenterX, topLeft.centerX, 1e-3f)
        assertEquals(0f, topLeft.windowX, 1e-3f)
        val topRight = DockEdgeGeometry.predictLanding(bounds, 1060f, 130f, 0f, 0f)
        assertEquals(DockEdge.TOP, topRight.edge)
        assertEquals(bounds.sideMaxCenterX, topRight.centerX, 1e-3f)
        assertEquals(sw - 2f * r, topRight.windowX, 1e-3f)

        val bottomLeft = DockEdgeGeometry.predictLanding(bounds, 20f, 2220f, 0f, 0f)
        assertEquals(DockEdge.BOTTOM, bottomLeft.edge)
        assertEquals(bounds.sideMinCenterX, bottomLeft.centerX, 1e-3f)
        assertEquals(0f, bottomLeft.windowX, 1e-3f)
        // 좌우 벽으로 갈 때는 세로 범위 [56dp+R, sh−96dp−R] 로 클램핑
        val leftTop = DockEdgeGeometry.predictLanding(bounds, 100f, 10f, 0f, 0f)
        // 위쪽이 더 가깝다 → TOP
        assertEquals(DockEdge.TOP, leftTop.edge)
        val sideClamp = DockEdgeGeometry.predictLanding(bounds, 100f, 2010f, 0f, 0f)
        assertEquals(DockEdge.LEFT, sideClamp.edge)
        assertEquals(bounds.sideMaxCenterY, sideClamp.centerY, 1e-3f)
        assertEquals(bounds.sideMaxCenterY - r, sideClamp.windowY, 1e-3f)
        // 창이 화면·안전 여백 밖으로 나가지 않는다
        assertTrue(sideClamp.windowY >= 0f)
        assertTrue(topLeft.windowX >= 0f)
        assertTrue(topRight.windowX + 2f * r <= sw + 1e-3f)
    }

    @Test
    fun `fling up right hits the first edge along the velocity ray`() {
        // 오른쪽 위로 45° 던지기: 오른쪽 벽이 먼저 닿는다 → 오른쪽 벽 위쪽
        val upRight = DockEdgeGeometry.predictLanding(bounds, 540f, 1170f, 3000f, -3000f)
        assertEquals(DockEdge.RIGHT, upRight.edge)
        assertTrue(upRight.flung)
        assertEquals(bounds.maxCenterX, upRight.centerX, 1e-3f)
        // 대각선 궤적: y 도 함께 올라간다 (수평 고정이 아니다)
        val expectedY = 1170f - (bounds.maxCenterX - 540f)
        assertEquals(expectedY, upRight.centerY, 0.5f)
        assertTrue("startY 1170 → targetY ${upRight.centerY}", upRight.centerY < 1170f - 100f)

        // 더 가파른 오른쪽 위(18°): 위쪽 벽이 먼저 닿는다 → 상단 벽 오른쪽
        val steep = DockEdgeGeometry.predictLanding(bounds, 540f, 1170f, 1000f, -3000f)
        assertEquals(DockEdge.TOP, steep.edge)
        assertTrue(steep.flung)
        assertEquals(bounds.minCenterY, steep.centerY, 1e-3f)
        val tan = 1000f / 3000f
        assertEquals(540f + (1170f - bounds.minCenterY) * tan, steep.centerX, 0.5f)
        assertTrue("상단 벽 오른쪽에 착지: ${steep.centerX}", steep.centerX > 540f)

        // 왼쪽 아래로 45° 던지기 → 왼쪽 벽 아래쪽
        val downLeft = DockEdgeGeometry.predictLanding(bounds, 540f, 1170f, -3000f, 3000f)
        assertEquals(DockEdge.LEFT, downLeft.edge)
        assertTrue(downLeft.flung)
        assertEquals(bounds.minCenterX, downLeft.centerX, 1e-3f)
        assertEquals(1170f + (540f - bounds.minCenterX), downLeft.centerY, 0.5f)
        assertTrue(downLeft.centerY > 1170f + 100f)

        // 왼쪽 위로 → 왼쪽 벽 위
        val upLeft = DockEdgeGeometry.predictLanding(bounds, 540f, 1170f, -2000f, -2000f)
        assertEquals(DockEdge.LEFT, upLeft.edge)
        assertEquals(1170f - (540f - bounds.minCenterX), upLeft.centerY, 0.5f)
    }

    @Test
    fun `straight up down left right flings land on the corresponding edge`() {
        val up = DockEdgeGeometry.predictLanding(bounds, 600f, 1200f, 0f, -4000f)
        assertEquals(DockEdge.TOP, up.edge)
        assertTrue(up.flung)
        assertEquals(600f, up.centerX, 1e-3f)
        assertEquals(bounds.minCenterY, up.centerY, 1e-3f)

        val down = DockEdgeGeometry.predictLanding(bounds, 600f, 1200f, 0f, 4000f)
        assertEquals(DockEdge.BOTTOM, down.edge)
        assertTrue(down.flung)
        assertEquals(600f, down.centerX, 1e-3f)
        assertEquals(bounds.maxCenterY, down.centerY, 1e-3f)

        val left = DockEdgeGeometry.predictLanding(bounds, 600f, 1200f, -4000f, 0f)
        assertEquals(DockEdge.LEFT, left.edge)
        assertTrue(left.flung)
        assertEquals(1200f, left.centerY, 1e-3f)
        assertEquals(bounds.minCenterX, left.centerX, 1e-3f)

        val right = DockEdgeGeometry.predictLanding(bounds, 600f, 1200f, 4000f, 0f)
        assertEquals(DockEdge.RIGHT, right.edge)
        assertTrue(right.flung)
        assertEquals(1200f, right.centerY, 1e-3f)
        assertEquals(bounds.maxCenterX, right.centerX, 1e-3f)
    }

    @Test
    fun `fling threshold is 420 dp per second`() {
        assertEquals(420f, DockEdgeGeometry.FLING_THRESHOLD_DP_S, 1e-6f)
        // 420dp/s = 1260px/s (밀도 3) 이상 → ray 착지
        val flung = DockEdgeGeometry.predictLanding(bounds, 540f, 1170f, 0f, -430f * density)
        assertEquals(DockEdge.TOP, flung.edge)
        assertTrue(flung.flung)
        // 그 아래(419dp/s)는 가까운 가장자리 스냅 — 중앙에서는 기존처럼 오른쪽
        val weak = DockEdgeGeometry.predictLanding(bounds, 540f, 1170f, 0f, -419f * density)
        assertFalse(weak.flung)
        assertEquals(DockEdge.RIGHT, weak.edge)
    }

    @Test
    fun `ray hit returns the first boundary crossing and ignores zero velocity`() {
        val hit = DockEdgeGeometry.rayHit(540f, 1170f, 1f, -1f, bounds)
        assertNotNull(hit)
        assertEquals(DockEdge.RIGHT, hit!!.edge)
        assertEquals(bounds.maxCenterX, hit.x, 1e-2f)
        assertTrue(hit.distancePx > 0f)
        // 반직선은 시작점에서 가장 먼저 만나는 변 — 왼쪽/위 모두 후보지만 오른쪽이 가깝다
        val leftTop = DockEdgeGeometry.rayHit(540f, 300f, -1f, -1f, bounds)
        assertEquals(DockEdge.TOP, leftTop!!.edge)
        // 속도 0 이면 교차 없음
        assertEquals(null, DockEdgeGeometry.rayHit(540f, 1170f, 0f, 0f, bounds))
    }

    @Test
    fun `flight eases out cubically along a straight line moving both x and y`() {
        assertEquals(0f, DockEdgeGeometry.easeOutCubic(0f), 1e-6f)
        assertEquals(1f, DockEdgeGeometry.easeOutCubic(1f), 1e-6f)
        // ease-out cubic: 1 − (1−t)³ — 초반이 빠르다(감속)
        assertEquals(1f - 0.5f * 0.5f * 0.5f, DockEdgeGeometry.easeOutCubic(0.5f), 1e-6f)
        assertEquals(0.875f, DockEdgeGeometry.easeOutCubic(0.5f), 1e-6f)
        assertEquals(1f - 0.75f * 0.75f * 0.75f, DockEdgeGeometry.easeOutCubic(0.25f), 1e-6f)
        assertTrue(DockEdgeGeometry.easeOutCubic(0.25f) > 0.25f)
        // 범위 밖 클램프
        assertEquals(0f, DockEdgeGeometry.easeOutCubic(-1f), 0f)
        assertEquals(1f, DockEdgeGeometry.easeOutCubic(2f), 1f)
        var prev = -1f
        for (i in 0..40) {
            val p = DockEdgeGeometry.easeOutCubic(i / 40f)
            assertTrue(p >= prev)
            prev = p
        }

        // 비행 진행도
        assertEquals(0f, DockEdgeGeometry.flightProgress(0f, 0.3f), 1e-6f)
        assertEquals(0.875f, DockEdgeGeometry.flightProgress(0.15f, 0.3f), 1e-5f)
        assertEquals(1f, DockEdgeGeometry.flightProgress(0.3f, 0.3f), 1e-6f)
        assertEquals(1f, DockEdgeGeometry.flightProgress(0.5f, 0f), 1e-6f)

        // 직선 보간 — x·y 모두 출발점 → 착지점으로 함께 움직인다
        val startX = 200f
        val startY = 1500f
        val targetX = 920f
        val targetY = 300f
        val mid = DockEdgeGeometry.flightProgress(0.15f, 0.3f)
        val x = DockEdgeGeometry.flightX(startX, targetX, mid)
        val y = DockEdgeGeometry.flightY(startY, targetY, mid)
        assertEquals(startX + (targetX - startX) * mid, x, 1e-4f)
        assertEquals(startY + (targetY - startY) * mid, y, 1e-4f)
        // 대각선 비율 유지: (x−startX)/(y−startY) = (targetX−startX)/(targetY−startY)
        assertEquals((targetX - startX) / (targetY - startY), (x - startX) / (y - startY), 1e-4f)
        assertEquals(startX, DockEdgeGeometry.flightX(startX, targetX, 0f), 1e-6f)
        assertEquals(targetX, DockEdgeGeometry.flightX(startX, targetX, 1f), 1e-6f)
        assertEquals(startY, DockEdgeGeometry.flightY(startY, targetY, 0f), 1e-6f)
        assertEquals(targetY, DockEdgeGeometry.flightY(startY, targetY, 1f), 1e-6f)
        // 중간에 x 와 y 가 모두 실제로 움직인다 (수평 고정이 아님)
        assertTrue(x != startX && y != startY)
        assertEquals(hypot((x - startX).toDouble(), (y - startY).toDouble()).toFloat(),
            hypot((targetX - startX).toDouble(), (targetY - startY).toDouble()).toFloat() * mid, 1e-2f)
    }

    @Test
    fun `flight duration scales with distance and is clamped to 0 point 14 to 0 point 42 seconds`() {
        assertEquals(0.14f, DockEdgeGeometry.MIN_FLIGHT_SECONDS, 1e-6f)
        assertEquals(0.42f, DockEdgeGeometry.MAX_FLIGHT_SECONDS, 1e-6f)
        assertEquals(0.2f, DockEdgeGeometry.flightDuration(600f, 3000f), 1e-4f)
        assertEquals(0.14f, DockEdgeGeometry.flightDuration(100f, 10000f), 1e-4f)
        assertEquals(0.42f, DockEdgeGeometry.flightDuration(2000f, 100f), 1e-4f)
        assertEquals(0f, DockEdgeGeometry.flightDuration(0f, 1000f), 1e-6f)
    }

    @Test
    fun `wall contact anchors on the landed edge for silk and web`() {
        val left = DockEdgeGeometry.wallContact(DockEdge.LEFT, 46f, 1000f, bounds)
        assertEquals(0f, left.first, 1e-4f)
        assertEquals(1000f, left.second, 1e-4f)
        val right = DockEdgeGeometry.wallContact(DockEdge.RIGHT, 1034f, 1000f, bounds)
        assertEquals(sw, right.first, 1e-4f)
        assertEquals(1000f, right.second, 1e-4f)
        val top = DockEdgeGeometry.wallContact(DockEdge.TOP, 600f, 166f, bounds)
        assertEquals(600f, top.first, 1e-4f)
        assertEquals(topSafe, top.second, 1e-4f)
        val bottom = DockEdgeGeometry.wallContact(DockEdge.BOTTOM, 600f, 2174f, bounds)
        assertEquals(600f, bottom.first, 1e-4f)
        assertEquals(sh - bottomSafe, bottom.second, 1e-4f)
    }

    @Test
    fun `top and bottom edges reuse the tangent arc blob anchored on the safety line`() {
        // 상단 도킹: 중심 = topSafe + 0.92R → 벽까지 거리 0.92R, 접선 원호 물방울 그대로
        val topCx = 540f
        val topCy = topSafe + 0.92f * r
        val topBlob = MetaballGeometry.blobForEdge(
            DockEdge.TOP, topCx, topCy, r, sw, sh, 0f, 1f, topSafe, bottomSafe
        )
        assertEquals(0.92f * r, topBlob.filletRadiusPx, 0.01f)
        assertEquals(1.92f * r, topBlob.wallHalfPx, 0.01f)
        assertEquals(90f, topBlob.attachAngleDeg, 0.01f)
        assertEquals(-0.08f * r, topBlob.gapPx, 0.01f)
        assertEquals(com.dogyeom.yeoboseyo.core.DockWall.LEFT, topBlob.wall)

        // 하단 도킹: 중심 = sh − bottomSafe − 0.92R
        val botCy = sh - bottomSafe - 0.92f * r
        val botBlob = MetaballGeometry.blobForEdge(
            DockEdge.BOTTOM, topCx, botCy, r, sw, sh, 0f, 1f, topSafe, bottomSafe
        )
        assertEquals(0.92f * r, botBlob.filletRadiusPx, 0.01f)
        assertEquals(1.92f * r, botBlob.wallHalfPx, 0.01f)
        assertEquals(90f, botBlob.attachAngleDeg, 0.01f)
        assertEquals(-0.08f * r, botBlob.gapPx, 0.01f)

        // 좌·우 가장자리도 같은 값 — 기존 blob() 과 동치
        val leftBlob = MetaballGeometry.blobForEdge(DockEdge.LEFT, 0.92f * r, 1000f, r, sw, sh, 0f, 1f, topSafe, bottomSafe)
        assertEquals(MetaballGeometry.blob(0.92f * r, r, sw, com.dogyeom.yeoboseyo.core.DockWall.LEFT, 0f, 1f), leftBlob)
        // gapToEdge / edgeFor 편의 함수
        assertEquals(-0.08f * r, MetaballGeometry.gapToEdge(DockEdge.TOP, topCx, topCy, r, sw, sh, topSafe, bottomSafe), 0.01f)
        assertEquals(DockEdge.TOP, MetaballGeometry.edgeFor(topCx, topCy, sw, sh, topSafe, bottomSafe))
        assertEquals(DockEdge.BOTTOM, MetaballGeometry.edgeFor(topCx, botCy, sw, sh, topSafe, bottomSafe))
    }
}
