package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.DockEdge
import com.dogyeom.yeoboseyo.core.DockEdgeGeometry
import com.dogyeom.yeoboseyo.core.DockWall
import com.dogyeom.yeoboseyo.core.MetaballGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * v1.5.0 → v1.5.1 4방향 화면 가장자리 도킹 + 던진 방향(ray-to-edge) 착지 예측 — 순수 기하 테스트.
 *  - 좌표계는 오버레이 캔버스(콘텐츠 프레임) 그대로: 1080×2340px, 밀도 3, 버블 반지름 50px
 *  - 벽 = 캔버스 경계 그 자체(좌 0 · 우 1080 · 상 0 · 하 2340). 상태바·내비게이션 바 여백은 기하에 더하지 않는다.
 *  - 좌우 벽 세로 허용 범위: 상단 56dp(168px)·하단 96dp(288px) 예약(둘 다 1.92R=96px 보다 크다)
 *  - 상하 벽 가로 허용 범위: 물방울 어깨 반폭 1.92R(96px) 안쪽 → [96, 984]
 */
class DockEdgeGeometryTest {

    private val density = 3f
    private val sw = 1080f
    private val sh = 2340f
    private val r = 50f
    private val bounds = DockEdgeGeometry.bounds(
        radiusPx = r,
        screenW = sw,
        screenH = sh,
        density = density,
        sideTopMarginPx = 56f * density,
        sideBottomMarginPx = 96f * density,
        sideMarginX = 0f
    )

    @Test
    fun `bounds put docked centers at 0 point 92 radius from the canvas edges`() {
        val docked = MetaballGeometry.dockCenterDistancePx(r)
        assertEquals(0.92f * r, docked, 1e-4f)
        // 벽 = 캔버스 경계 0 / W / 0 / H
        assertEquals(docked, bounds.minCenterX, 1e-4f)
        assertEquals(sw - docked, bounds.maxCenterX, 1e-4f)
        assertEquals(docked, bounds.minCenterY, 1e-4f)
        assertEquals(sh - docked, bounds.maxCenterY, 1e-4f)
        // 상·하 물방울의 평평한 어깨(1.92R)가 좌우 모서리에서 잘리지 않도록 안쪽으로 클램핑
        assertEquals(1.92f * r, bounds.dropShoulderPx, 1e-4f)
        assertEquals(1.92f * r, bounds.sideMinCenterX, 1e-4f)
        assertEquals(sw - 1.92f * r, bounds.sideMaxCenterX, 1e-4f)
        // 좌우 벽 세로 허용 범위
        assertEquals(56f * density + r, bounds.sideMinCenterY, 1e-4f)
        assertEquals(sh - 96f * density - r, bounds.sideMaxCenterY, 1e-4f)
        assertEquals(4f, bounds.insetPx, 1e-4f) // 0.08R
    }

    @Test
    fun `nearest edge picks the closest of the four canvas edges`() {
        assertEquals(DockEdge.LEFT, DockEdgeGeometry.nearestEdge(100f, 1000f, bounds))
        assertEquals(DockEdge.RIGHT, DockEdgeGeometry.nearestEdge(1000f, 1000f, bounds))
        assertEquals(DockEdge.TOP, DockEdgeGeometry.nearestEdge(540f, 300f, bounds))
        assertEquals(DockEdge.BOTTOM, DockEdgeGeometry.nearestEdge(540f, 2000f, bounds))
        // 정확한 중앙은 기존 규칙처럼 오른쪽(가로 우선)
        assertEquals(DockEdge.RIGHT, DockEdgeGeometry.nearestEdge(540f, 1170f, bounds))
        // 상단/하단이 좌우보다 확실히 가까우면 위·아래
        assertEquals(DockEdge.TOP, DockEdgeGeometry.nearestEdge(700f, 120f, bounds))
        assertEquals(DockEdge.BOTTOM, DockEdgeGeometry.nearestEdge(200f, 2220f, bounds))
    }

    @Test
    fun `weak release below 180 dp per second snaps to the nearest edge flush with the canvas edge`() {
        // 위쪽 가장자리 — 벽은 캔버스 최상단 y=0, 중심 = 0.92R, 창 좌상단 y = 0.92R − R = −0.08R
        val top = DockEdgeGeometry.predictLanding(bounds, 540f, 300f, 0f, 0f)
        assertEquals(DockEdge.TOP, top.edge)
        assertFalse(top.flung)
        assertEquals(-bounds.insetPx, top.windowY, 1e-3f)
        assertEquals(540f - r, top.windowX, 1e-3f)
        assertEquals(0.92f * r, top.centerY, 1e-3f)
        // 평평한 윗변(벽)은 캔버스 y = 0, 물방울 볼록한 끝은 centerY + R = 1.92R — 허공에 뜨지 않는다
        assertEquals(1.92f * r, top.centerY + r, 1e-3f)

        // 아래쪽 가장자리 — 벽은 캔버스 최하단 y=sh, 중심 = sh − 0.92R
        val bottom = DockEdgeGeometry.predictLanding(bounds, 540f, 2000f, 0f, 0f)
        assertEquals(DockEdge.BOTTOM, bottom.edge)
        assertEquals(sh - 0.92f * r, bottom.centerY, 1e-3f)
        assertEquals(sh - 2f * r + bounds.insetPx, bottom.windowY, 1e-3f)
        // 평평한 아랫변(벽)은 캔버스 최하단 y = sh(= 내비게이션 바 바로 위), 볼록한 끝 = sh − 1.92R
        assertEquals(sh - 1.92f * r, bottom.centerY - r, 1e-3f)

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
    fun `top and bottom landing clamps along the edge so the drop shoulders never clip`() {
        // 왼쪽 위 모서리 가까이에서 위쪽 벽이 더 가까우면 — 가로 허용 범위 [1.92R, sw−1.92R] 로 클램핑
        val topLeft = DockEdgeGeometry.predictLanding(bounds, 80f, 60f, 0f, 0f)
        assertEquals(DockEdge.TOP, topLeft.edge)
        assertEquals(bounds.sideMinCenterX, topLeft.centerX, 1e-3f)
        assertEquals(1.92f * r, topLeft.centerX, 1e-3f)
        assertEquals(1.92f * r - r, topLeft.windowX, 1e-3f)
        // 평평한 어깨 왼쪽 끝 = centerX − 1.92R = 0 (화면 밖으로 잘리지 않는다)
        assertEquals(0f, topLeft.centerX - 1.92f * r, 1e-3f)

        val topRight = DockEdgeGeometry.predictLanding(bounds, 1000f, 60f, 0f, 0f)
        assertEquals(DockEdge.TOP, topRight.edge)
        assertEquals(bounds.sideMaxCenterX, topRight.centerX, 1e-3f)
        assertEquals(sw - 1.92f * r - r, topRight.windowX, 1e-3f)
        assertEquals(sw, topRight.centerX + 1.92f * r, 1e-3f)

        val bottomLeft = DockEdgeGeometry.predictLanding(bounds, 80f, 2310f, 0f, 0f)
        assertEquals(DockEdge.BOTTOM, bottomLeft.edge)
        assertEquals(bounds.sideMinCenterX, bottomLeft.centerX, 1e-3f)
        // 좌우 벽으로 갈 때는 세로 범위 [56dp+R, sh−96dp−R] 로 클램핑
        val sideClamp = DockEdgeGeometry.predictLanding(bounds, 100f, 2010f, 0f, 0f)
        assertEquals(DockEdge.LEFT, sideClamp.edge)
        assertEquals(bounds.sideMaxCenterY, sideClamp.centerY, 1e-3f)
        assertEquals(bounds.sideMaxCenterY - r, sideClamp.windowY, 1e-3f)
        assertTrue(sideClamp.windowY >= 0f)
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

        // 왼쪽 위로 → 왼쪽 벽 위 (y 는 세로 허용 범위 안으로)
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
    fun `fling threshold is set to 300 dp per second so only real flicks fly`() {
        // v1.5.3: 180 → 300dp/s — 안 던질려는데도 던져지는 현상 제거
        assertEquals(300f, DockEdgeGeometry.FLING_THRESHOLD_DP_S, 1e-6f)
        // 300dp/s = 900px/s (밀도 3) 이상 → ray 착지
        val flung = DockEdgeGeometry.predictLanding(bounds, 540f, 1170f, 0f, -320f * density)
        assertEquals(DockEdge.TOP, flung.edge)
        assertTrue(flung.flung)
        // 45° 오른쪽 위로 확 던지면(310dp/s) 던진 방향의 오른쪽 벽이 먼저
        val light = DockEdgeGeometry.predictLanding(bounds, 540f, 1170f, 310f * density, -310f * density)
        assertTrue(light.flung)
        assertEquals(DockEdge.RIGHT, light.edge) // 45° 오른쪽 위 → 오른쪽 벽이 먼저
        // 그 아래(280dp/s)는 던지지 않는다 — 가까운 가장자리 스냅
        val weak = DockEdgeGeometry.predictLanding(bounds, 540f, 1170f, 0f, -280f * density)
        assertFalse(weak.flung)
        assertEquals(DockEdge.RIGHT, weak.edge)
    }

    @Test
    fun `release velocity keeps the intended direction when the finger hesitates right before lifting`() {
        val thr = 180f * density // 540px/s
        // ① VelocityTracker 가 임계 이상이고 최근 흐름과 일치 → vt 그대로
        val a = DockEdgeGeometry.releaseVelocity(900f, -700f, 800f, -650f, 1000f, -800f, thr)
        assertEquals(900f, a[0], 1e-3f)
        assertEquals(-700f, a[1], 1e-3f)
        // ② 멈칫으로 vt 가 죽었다(50px/s) → 최근 100ms 변위(700, -500) 사용
        val b = DockEdgeGeometry.releaseVelocity(50f, -20f, 700f, -500f, 1200f, -900f, thr)
        assertEquals(700f, b[0], 1e-3f)
        assertEquals(-500f, b[1], 1e-3f)
        // ③ 최근 변위까지 느리면 마지막으로 빨랐던 피크 방향 사용
        val c = DockEdgeGeometry.releaseVelocity(30f, 10f, 120f, -80f, 1000f, -800f, thr)
        assertEquals(1000f, c[0], 1e-3f)
        assertEquals(-800f, c[1], 1e-3f)
        // ④ 모두 임계 미만이면 vt 그대로(던지기 아님 → nearestEdge)
        val d = DockEdgeGeometry.releaseVelocity(100f, 0f, 200f, 0f, 300f, 0f, thr)
        assertEquals(100f, d[0], 1e-3f)
        assertEquals(0f, d[1], 1e-3f)
    }

    @Test
    fun `ray hit returns the first boundary crossing and ignores zero velocity`() {
        val hit = DockEdgeGeometry.rayHit(540f, 1170f, 1f, -1f, bounds)
        assertNotNull(hit)
        assertEquals(DockEdge.RIGHT, hit!!.edge)
        assertEquals(bounds.maxCenterX, hit.x, 1e-2f)
        assertTrue(hit.distancePx > 0f)
        // 반직선은 시작점에서 가장 먼저 만나는 변 — 왼쪽/위 모두 후보지만 위가 가깝다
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
    fun `flight duration is 0 point 13 through 0 point 30 seconds`() {
        // v1.5.3: 0.10~0.24 → 0.13~0.30초 — 궤적과 실크가 눈에 들어오는 리듬
        assertEquals(0.13f, DockEdgeGeometry.MIN_FLIGHT_SECONDS, 1e-6f)
        assertEquals(0.30f, DockEdgeGeometry.MAX_FLIGHT_SECONDS, 1e-6f)
        assertEquals(0.2f, DockEdgeGeometry.flightDuration(600f, 3000f), 1e-4f)
        assertEquals(0.13f, DockEdgeGeometry.flightDuration(100f, 10000f), 1e-4f)
        assertEquals(0.30f, DockEdgeGeometry.flightDuration(2000f, 100f), 1e-4f)
        assertEquals(0f, DockEdgeGeometry.flightDuration(0f, 1000f), 1e-6f)
    }

    @Test
    fun `wall contact anchors on the landed canvas edge for silk and web`() {
        val left = DockEdgeGeometry.wallContact(DockEdge.LEFT, 46f, 1000f, bounds)
        assertEquals(0f, left.first, 1e-4f)
        assertEquals(1000f, left.second, 1e-4f)
        val right = DockEdgeGeometry.wallContact(DockEdge.RIGHT, 1034f, 1000f, bounds)
        assertEquals(sw, right.first, 1e-4f)
        assertEquals(1000f, right.second, 1e-4f)
        val top = DockEdgeGeometry.wallContact(DockEdge.TOP, 600f, 46f, bounds)
        assertEquals(600f, top.first, 1e-4f)
        assertEquals(0f, top.second, 1e-4f)
        val bottom = DockEdgeGeometry.wallContact(DockEdge.BOTTOM, 600f, 2294f, bounds)
        assertEquals(600f, bottom.first, 1e-4f)
        assertEquals(sh, bottom.second, 1e-4f)
    }

    @Test
    fun `top and bottom edges reuse the tangent arc blob anchored on the canvas edge`() {
        // 상단 도킹: 중심 = 0.92R → 벽(캔버스 y=0)까지 거리 0.92R, 접선 원호 물방울 그대로
        val topCx = 540f
        val topCy = 0.92f * r
        val topBlob = MetaballGeometry.blobForEdge(DockEdge.TOP, topCx, topCy, r, sw, sh, 0f, 1f)
        assertEquals(0.92f * r, topBlob.filletRadiusPx, 0.01f)
        assertEquals(1.92f * r, topBlob.wallHalfPx, 0.01f)
        assertEquals(90f, topBlob.attachAngleDeg, 0.01f)
        assertEquals(-0.08f * r, topBlob.gapPx, 0.01f)
        assertEquals(DockWall.LEFT, topBlob.wall)
        // 평평한 윗변(벽) = 캔버스 y 0(어깨 반폭 1.92R), 물방울 볼록한 끝 = 0.92R + R = 1.92R
        assertEquals(1.92f * r, topBlob.wallHalfPx, 0.01f)
        assertEquals(1.92f * r, topCy + r, 0.01f)

        // 하단 도킹: 중심 = sh − 0.92R → 벽(캔버스 y=sh)까지 거리 0.92R
        val botCy = sh - 0.92f * r
        val botBlob = MetaballGeometry.blobForEdge(DockEdge.BOTTOM, topCx, botCy, r, sw, sh, 0f, 1f)
        assertEquals(0.92f * r, botBlob.filletRadiusPx, 0.01f)
        assertEquals(1.92f * r, botBlob.wallHalfPx, 0.01f)
        assertEquals(90f, botBlob.attachAngleDeg, 0.01f)
        assertEquals(-0.08f * r, botBlob.gapPx, 0.01f)
        // 볼록한 끝 = sh − 0.92R − R = sh − 1.92R, 평평한 아랫변(벽) = 캔버스 y sh
        assertEquals(sh - 1.92f * r, botCy - r, 0.01f)

        // 좌·우 가장자리도 같은 값 — 기존 blob() 과 동치
        val leftBlob = MetaballGeometry.blobForEdge(DockEdge.LEFT, 0.92f * r, 1000f, r, sw, sh, 0f, 1f)
        assertEquals(MetaballGeometry.blob(0.92f * r, r, sw, DockWall.LEFT, 0f, 1f), leftBlob)
        // gapToEdge / edgeFor 편의 함수
        assertEquals(-0.08f * r, MetaballGeometry.gapToEdge(DockEdge.TOP, topCx, topCy, r, sw, sh), 0.01f)
        assertEquals(-0.08f * r, MetaballGeometry.gapToEdge(DockEdge.BOTTOM, topCx, botCy, r, sw, sh), 0.01f)
        assertEquals(DockEdge.TOP, MetaballGeometry.edgeFor(topCx, topCy, sw, sh))
        assertEquals(DockEdge.BOTTOM, MetaballGeometry.edgeFor(topCx, botCy, sw, sh))
    }
}
