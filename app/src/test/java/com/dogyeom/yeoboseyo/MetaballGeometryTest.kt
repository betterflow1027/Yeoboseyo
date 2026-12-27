package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.BubbleGeometry
import com.dogyeom.yeoboseyo.core.ColorMath
import com.dogyeom.yeoboseyo.core.DockBlob
import com.dogyeom.yeoboseyo.core.DockWall
import com.dogyeom.yeoboseyo.core.MetaballGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * v1.2.0 → v1.2.1 쫀득한 메타볼 — 접선 원호(G1 연속) 도킹 물방울 · 액체 다리 끊김 임계값 순수 기하 테스트.
 */
class MetaballGeometryTest {

    private val screenW = 1080f
    private val edgeMargin = 26f // 10dp @ 2.6x
    private val radius = 44f // 56dp 버블 60% = 33.6dp 지름 → 반지름 16.8dp @ 2.6x
    private val cy = 500f

    /** 도킹 상태(간격 = dockGap)로 놓인 버블 중심 x. */
    private fun dockedCenterX(wall: DockWall, r: Float = radius): Float = when (wall) {
        DockWall.LEFT -> MetaballGeometry.dockCenterDistancePx(r)
        DockWall.RIGHT -> screenW - MetaballGeometry.dockCenterDistancePx(r)
    }

    /** 끌어떼기 진행도 p 에서의 실제 간격(px). */
    private fun gapFor(p: Float, r: Float = radius): Float {
        val dockGap = MetaballGeometry.dockGapPx(r)
        val limit = MetaballGeometry.snapThresholdGap(r)
        return dockGap + (limit - dockGap) * p
    }

    private fun centerXForGap(gap: Float, wall: DockWall, r: Float = radius): Float = when (wall) {
        DockWall.LEFT -> r + gap
        DockWall.RIGHT -> screenW - r - gap
    }

    @Test
    fun `wall is chosen by which half the bubble center is in`() {
        assertEquals(DockWall.LEFT, MetaballGeometry.wallFor(100f, screenW))
        assertEquals(DockWall.LEFT, MetaballGeometry.wallFor(539f, screenW))
        assertEquals(DockWall.RIGHT, MetaballGeometry.wallFor(541f, screenW))
        assertEquals(DockWall.RIGHT, MetaballGeometry.wallFor(1000f, screenW))
    }

    @Test
    fun `gap to wall measures from screen edge to bubble edge on either side`() {
        val rightCx = screenW - edgeMargin - radius
        val leftCx = edgeMargin + radius
        assertEquals(edgeMargin, MetaballGeometry.gapToWall(rightCx, radius, DockWall.RIGHT, screenW), 0.001f)
        assertEquals(edgeMargin, MetaballGeometry.gapToWall(leftCx, radius, DockWall.LEFT, screenW), 0.001f)
    }

    @Test
    fun `new dock distance sinks the bubble slightly into the wall and matches the fillet radius`() {
        // v1.2.1: 중심 거리 0.92R, 도킹 간격 -0.08R (벽으로 살짝 파고든다)
        assertEquals(0.92f, MetaballGeometry.dockCenterDistancePx(radius) / radius, 0.0001f)
        assertEquals(1f - MetaballGeometry.DOCK_SINK_FACTOR, MetaballGeometry.dockCenterDistancePx(radius) / radius, 0.0001f)
        assertEquals(-radius * 0.08f, MetaballGeometry.dockGapPx(radius), 0.001f)
        assertEquals(radius * 0.08f, MetaballGeometry.dockInsetPx(radius), 0.001f)
        assertTrue("도킹 중심 거리는 반지름보다 가깝다(살짝 파고듦)", MetaballGeometry.dockCenterDistancePx(radius) < radius)
        // 브리프의 완만한 도킹 범위(중심 0.78~0.95R, 필렛 0.90~1.05R) 안
        assertTrue(1f - MetaballGeometry.DOCK_SINK_FACTOR in 0.78f..0.95f)

        for (wall in DockWall.values()) {
            val cx = dockedCenterX(wall)
            val d = MetaballGeometry.blob(cx, radius, screenW, wall, 0f)
            // 필렛 반지름 ρ = 0.92R (0.90~1.05R 범위의 완만한 원호)
            assertEquals(0.92f * radius, d.filletRadiusPx, 0.01f)
            assertTrue(d.filletRadiusPx >= radius * 0.90f && d.filletRadiusPx <= radius * 1.05f)
            // 벽 접점 높이 h = R + ρ = 1.92R
            assertEquals(1.92f * radius, d.wallHalfPx, 0.01f)
            // 부착 각도 90° — 원의 꼭대기에서 원호가 매끄럽게 이어진다
            assertEquals(90f, d.attachAngleDeg, 0.01f)
            // 목 반높이 = R (도킹은 목이 없는 완만한 언덕)
            assertEquals(radius, d.neckHalfPx, 0.01f)
            // 도킹 간격은 음수(파고듦), 벽 바깥 2px 넘침
            assertEquals(-0.08f * radius, d.gapPx, 0.01f)
            assertEquals(MetaballGeometry.OVERHANG_PX, d.overhangPx, 0.001f)
            assertEquals(0f, d.stretch, 0.0001f)
            assertEquals(1f, d.fillet, 0.0001f)
            // 벽까지의 실제 간격(gapToWall)도 dockGap 과 같다
            assertEquals(MetaballGeometry.gapToWall(cx, radius, wall, screenW), d.gapPx, 0.01f)
        }
    }

    @Test
    fun `bridge snaps off just past 2 times the bubble radius`() {
        // v1.5.3: 1.6R → 2.0R — 참조 영상의 검은 △ 감성처럼 가늘고 매끈한 장력 브릿지가 길게 쭉—! 늘어나다 톡 끊어진다
        val threshold = MetaballGeometry.snapThresholdGap(radius)
        assertEquals(radius * 2.0f, threshold, 0.001f)
        assertEquals(MetaballGeometry.BRIDGE_SNAP_FACTOR, 2.0f, 0.0001f)
        assertFalse(MetaballGeometry.shouldSnapOff(threshold - 0.01f, radius))
        assertFalse(MetaballGeometry.shouldSnapOff(threshold, radius))
        assertTrue(MetaballGeometry.shouldSnapOff(threshold + 0.01f, radius))
        // 기본 버블(반지름 44px): 끊김 간격 = 88px (약 33dp)
        assertEquals(88f, threshold, 0.01f)
    }

    @Test
    fun `stretch progress runs from dock gap to snap threshold`() {
        val dockGap = MetaballGeometry.dockGapPx(radius)
        val limit = MetaballGeometry.snapThresholdGap(radius)
        // 3인자: 도킹 간격 ~ 끊김 임계값
        assertEquals(0f, MetaballGeometry.stretchProgress(dockGap, dockGap, radius), 0.0001f)
        assertEquals(0f, MetaballGeometry.stretchProgress(dockGap - 5f, dockGap, radius), 0.0001f)
        assertEquals(1f, MetaballGeometry.stretchProgress(limit, dockGap, radius), 0.0001f)
        assertEquals(1f, MetaballGeometry.stretchProgress(limit * 2f, dockGap, radius), 0.0001f)
        val mid = (dockGap + limit) / 2f
        assertEquals(0.5f, MetaballGeometry.stretchProgress(mid, dockGap, radius), 0.0001f)
        // 2인자 편의 함수는 기본 도킹 간격(dockGapPx)을 쓴다
        assertEquals(0f, MetaballGeometry.stretchProgress(dockGap, radius), 0.0001f)
        assertEquals(1f, MetaballGeometry.stretchProgress(limit, radius), 0.0001f)
        assertEquals(0.5f, MetaballGeometry.stretchProgress(mid, radius), 0.0001f)
        // 벽에 딱 닿은(간격 0) 상태는 아직 끌어떼기 아주 초반
        val atTouch = MetaballGeometry.stretchProgress(0f, radius)
        assertTrue(atTouch > 0f && atTouch < 0.05f)
        // 단조 증가
        var prev = -1f
        for (i in 0..20) {
            val gap = dockGap + (limit - dockGap) * i / 20f
            val p = MetaballGeometry.stretchProgress(gap, radius)
            assertTrue("gap=$gap p=$p", p >= prev)
            prev = p
        }
    }

    @Test
    fun `fillet arcs are tangent to both wall line and bubble circle for every stretch value`() {
        // G1(접선) 연속: ① 필렛 원 중심 F 와 버블 중심 C 거리 = R + ρ (외접)
        //             ② 벽 접점 P 는 F 에서 정확히 수평(벽과 수직) 거리 ρ — 접선이 벽과 나란하다
        //             ③ 원 접점 T 는 F·C·T 가 일직선 — 원호와 버블 원의 접선이 같다
        val progs = listOf(0f, 0.1f, 0.25f, 0.5f, 0.75f, 0.9f, 1f)
        for (wall in DockWall.values()) {
            for (p in progs) {
                val gap = gapFor(p)
                val cx = centerXForGap(gap, wall)
                val b = MetaballGeometry.blob(cx, radius, screenW, wall, p)
                val rho = b.filletRadiusPx
                val h = b.wallHalfPx
                val th = Math.toRadians(b.attachAngleDeg.toDouble())
                val sign = if (wall == DockWall.LEFT) 1f else -1f // 벽에서 화면 안쪽 방향
                val wallX = if (wall == DockWall.LEFT) 0f else screenW
                val internal = if (wall == DockWall.LEFT) -1f else 1f // 중심에서 벽 쪽 방향

                assertTrue("p=$p rho=$rho", rho > 0f)
                assertTrue("p=$p h=$h", h > 0f)

                // 위 필렛 원 중심과 벽 접점
                val fx = wallX + sign * rho
                val fyTop = cy - h
                val pWallX = wallX
                val pWallY = cy - h
                // ② 벽 접점까지의 거리 = ρ, 벡터가 수평(벽 직선에 수직인 법선) → 접선은 수직 벽과 나란하다
                assertEquals("p=$p wall dist", rho, hypot(fx - pWallX, fyTop - pWallY), 1e-3f)
                assertEquals("p=$p wall normal horizontal", 0f, fyTop - pWallY, 1e-4f)

                // ① 두 원의 중심 거리 = R + ρ
                val distFC = hypot(fx - cx, fyTop - cy)
                assertEquals("p=$p |F-C| = R+rho", radius + rho, distFC, 1e-3f)

                // ③ 원 접점 T: C 에서 F 방향으로 R 만큼
                val tx = cx + (fx - cx) / distFC * radius
                val ty = cy + (fyTop - cy) / distFC * radius
                // MetaballGeometry 헬퍼가 돌려 주는 부착점과 일치
                assertEquals("p=$p attachTopX", tx, MetaballGeometry.attachTopX(cx, radius, b), 1e-3f)
                assertEquals("p=$p attachTopY", ty, MetaballGeometry.attachTopY(cy, radius, b), 1e-3f)
                // T 는 원 위의 점 (중심에서 R)
                assertEquals("p=$p T on circle", radius, hypot(tx - cx, ty - cy), 1e-3f)
                // T 는 필렛 원 위의 점 (F 에서 ρ) — 거리 = ρ, F→T·C→T 같은 직선 위
                assertEquals("p=$p T on fillet", rho, hypot(tx - fx, ty - fyTop), 1e-3f)
                // T - F 가 C - T 와 평행(외접 두 원의 공통 접선) → 외적 ≈ 0
                val cross = (tx - fx) * (cy - ty) - (ty - fyTop) * (cx - tx)
                assertEquals("p=$p collinear F-T-C", 0f, cross, 1e-2f)
                // 부착 각도와 부착점 방향이 일치: 중심→T 벡터 = 내부로 향하는 각도 θ
                val dirX = (tx - cx) / radius
                val dirY = (ty - cy) / radius
                assertEquals("p=$p cos", (internal * cos(th)).toFloat(), dirX, 1e-3f)
                assertEquals("p=$p sin", (-sin(th)).toFloat(), dirY, 1e-3f)

                // 목 반높이 = h - ρ
                assertEquals("p=$p neck", h - rho, b.neckHalfPx, 1e-3f)
            }
        }
    }

    @Test
    fun `pulling narrows the neck and gathers the attach point toward the wall side`() {
        val cxAt = { p: Float -> centerXForGap(gapFor(p), DockWall.LEFT) }
        val p0 = MetaballGeometry.blob(cxAt(0f), radius, screenW, DockWall.LEFT, 0f)
        val pMid = MetaballGeometry.blob(cxAt(0.5f), radius, screenW, DockWall.LEFT, 0.5f)
        val p1 = MetaballGeometry.blob(cxAt(1f), radius, screenW, DockWall.LEFT, 1f)

        // 도킹: 목 반높이 R (목 없음) → 끊기기 직전: 0.05R (가느다란 실)
        assertEquals(radius, p0.neckHalfPx, 0.01f)
        assertTrue(pMid.neckHalfPx < p0.neckHalfPx && p1.neckHalfPx < pMid.neckHalfPx)
        assertEquals(radius * MetaballGeometry.MIN_NECK_FACTOR, p1.neckHalfPx, 0.5f)
        // 부착 각도: 90°(꼭대기) → 30°대 (벽 쪽으로 모임)
        assertEquals(90f, p0.attachAngleDeg, 0.01f)
        assertTrue(pMid.attachAngleDeg < p0.attachAngleDeg && p1.attachAngleDeg < pMid.attachAngleDeg)
        assertTrue("p1 attach=${p1.attachAngleDeg}", p1.attachAngleDeg in 25f..45f)
        // 필렛 원호는 끝까지 양수(꺾임 없이 원호 유지)
        assertTrue(pMid.filletRadiusPx > 0f && p1.filletRadiusPx > 0f)
        // 벽 접점은 늘 중심을 기준으로 위아래 대칭
        assertEquals(cy - p1.neckHalfPx, MetaballGeometry.neckTopY(cy, p1), 0.001f)
        assertEquals(cy + p1.neckHalfPx, MetaballGeometry.neckBottomY(cy, p1), 0.001f)
        // 늘어날수록 부착점이 벽 높이(중심 y)에 가까워진다
        assertTrue(
            abs(MetaballGeometry.attachTopY(cy, radius, p1) - cy) <
                abs(MetaballGeometry.attachTopY(cy, radius, p0) - cy)
        )
    }

    @Test
    fun `fillet amount grows the shoulder continuously and zero fillet leaves only the circle`() {
        val gap = 0.3f * radius
        val cx = radius + gap
        val full = MetaballGeometry.blob(cx, radius, screenW, DockWall.LEFT, 0f, fillet = 1f)
        val half = MetaballGeometry.blob(cx, radius, screenW, DockWall.LEFT, 0f, fillet = 0.5f)
        val zero = MetaballGeometry.blob(cx, radius, screenW, DockWall.LEFT, 0f, fillet = 0f)

        // 필렛 정도는 부착 각도에 비례해 차오른다
        assertEquals(full.attachAngleDeg * 0.5f, half.attachAngleDeg, 0.01f)
        assertTrue(half.wallHalfPx < full.wallHalfPx && half.wallHalfPx > 0f)
        assertTrue(half.filletRadiusPx < full.filletRadiusPx)
        // f = 0 이면 벽 접점 높이 0, 부착 각도 0 — 원만 남는다(ρ = g/2)
        assertEquals(0f, zero.wallHalfPx, 1e-3f)
        assertEquals(0f, zero.attachAngleDeg, 1e-3f)
        assertEquals(gap / 2f, zero.filletRadiusPx, 1e-3f)
        // 필렛 정도·늘어남은 0~1 로 보정된다
        assertEquals(1f, MetaballGeometry.blob(300f, radius, screenW, DockWall.RIGHT, 5f, fillet = 9f).fillet, 0.0001f)
        assertEquals(0f, MetaballGeometry.blob(300f, radius, screenW, DockWall.RIGHT, -3f, fillet = -1f).stretch, 0.0001f)
    }

    @Test
    fun `blob for gap matches blob for stretch progress on both walls`() {
        val dockGap = MetaballGeometry.dockGapPx(radius)
        val limit = MetaballGeometry.snapThresholdGap(radius)
        val gap = dockGap + (limit - dockGap) * 0.6f
        val p = MetaballGeometry.stretchProgress(gap, dockGap, radius)
        for (wall in DockWall.values()) {
            val cx = centerXForGap(gap, wall)
            val a = MetaballGeometry.blobForGap(cx, radius, screenW, wall, gap, dockGap)
            val b = MetaballGeometry.blob(cx, radius, screenW, wall, p)
            assertEquals(b, a)
            assertEquals(wall, a.wall)
        }
    }

    @Test
    fun `small and large bubble sizes keep a positive stretch range and valid arcs`() {
        for (r in listOf(30f, 44f, 60f, 88f)) {
            val dockGap = MetaballGeometry.dockGapPx(r)
            val limit = MetaballGeometry.snapThresholdGap(r)
            assertTrue("r=$r", limit > dockGap)
            assertEquals(0f, MetaballGeometry.stretchProgress(dockGap, dockGap, r), 0.0001f)
            assertEquals(1f, MetaballGeometry.stretchProgress(limit, dockGap, r), 0.0001f)
            // 도킹·중간·끝 모두 원호가 유지된다
            for (p in listOf(0f, 0.5f, 1f)) {
                val gap = dockGap + (limit - dockGap) * p
                val cx = r + gap
                val b = MetaballGeometry.blob(cx, r, screenW, DockWall.LEFT, p)
                assertTrue("r=$r p=$p rho=${b.filletRadiusPx}", b.filletRadiusPx > 0f)
                assertTrue("r=$r p=$p h=${b.wallHalfPx}", b.wallHalfPx > 0f)
            }
            // 도킹 필렛 반지름은 크기와 무관하게 0.92R (중심은 벽에서 0.92R)
            val dockCx = MetaballGeometry.dockCenterDistancePx(r)
            val docked = MetaballGeometry.blob(dockCx, r, screenW, DockWall.LEFT, 0f)
            assertEquals(0.92f * r, docked.filletRadiusPx, 0.01f)
            assertEquals(1.92f * r, docked.wallHalfPx, 0.01f)
            assertEquals(-0.08f * r, docked.gapPx, 0.01f)
        }
    }

    @Test
    fun `over stretched spring keeps a valid blob instead of collapsing`() {
        // 중심이 벽 밖으로 나가 버린 비정상 입력도 최소 중심 거리로 보정돼 NaN·0 나눗셈이 없다
        val b = MetaballGeometry.blob(-100f, radius, screenW, DockWall.LEFT, 0f)
        assertTrue(b.filletRadiusPx.isFinite() && b.filletRadiusPx > 0f)
        assertTrue(b.wallHalfPx.isFinite() && b.wallHalfPx > 0f)
        assertEquals(MetaballGeometry.MIN_CENTER_FACTOR * radius, b.gapPx + radius, 1e-3f)
    }

    @Test
    fun `pulse icon glyph is centered and fits inside the bubble`() {
        val pts = com.dogyeom.yeoboseyo.overlay.VoicePulseIcon.POINTS
        assertTrue(pts.size % 2 == 0)
        assertEquals(8, com.dogyeom.yeoboseyo.overlay.VoicePulseIcon.POINT_COUNT)
        var maxAbsX = 0f
        var maxAbsY = 0f
        for (i in pts.indices step 2) {
            maxAbsX = maxOf(maxAbsX, abs(pts[i]))
            maxAbsY = maxOf(maxAbsY, abs(pts[i + 1]))
            // 선 두께 절반을 더해도 반지름 0.52R 안(아이콘 박스)에 들어온다
            assertTrue(pts[i] in -0.5f..0.5f)
            assertTrue(pts[i + 1] in -0.45f..0.45f)
        }
        assertEquals(0.48f, maxAbsX, 0.0001f)
        assertEquals(0.38f, maxAbsY, 0.0001f)
        // 양 끝은 중심선(y=0)에서 시작·종료, 좌우 대칭 폭
        assertEquals(0f, pts[1], 0.0001f)
        assertEquals(0f, pts[pts.size - 1], 0.0001f)
        assertEquals(pts[0], -pts[pts.size - 2], 0.0001f)
        // 선 두께 ≈ 0.095R
        assertEquals(0.095f, com.dogyeom.yeoboseyo.overlay.VoicePulseIcon.strokeWidth(100f) / 100f, 0.0001f)
        assertEquals(44f * 0.095f, com.dogyeom.yeoboseyo.overlay.VoicePulseIcon.strokeWidth(44f), 0.001f)
    }

    @Test
    fun `pulse icon color is soft off white on dark themes and dark on light themes`() {
        val charcoal = ColorMath.hexToArgb("#1F2937")!!
        val yellow = ColorMath.hexToArgb("#EAB308")!!
        val white = ColorMath.hexToArgb("#FFFFFF")!!
        assertEquals(ColorMath.ICON_SOFT_WHITE, ColorMath.iconOnAccent(charcoal))
        assertEquals(0xFFE8EAEE.toInt(), ColorMath.iconOnAccent(charcoal))
        assertEquals(ColorMath.TEXT_DARK, ColorMath.iconOnAccent(yellow))
        assertEquals(ColorMath.TEXT_DARK, ColorMath.iconOnAccent(white))
        // 순백(#FFFFFF)을 그대로 쓰지 않는다 — 어두운 테마에서 부드러운 오프화이트
        assertTrue(ColorMath.iconOnAccent(charcoal) != ColorMath.WHITE)
    }

    @Test
    fun `release target wall follows fling velocity or nearest wall`() {
        // 던진 속도가 기준(700px/s) 이상이면 속도 방향 벽(반대편 벽 스냅)
        assertEquals(DockWall.RIGHT, BubbleGeometry.targetWallForRelease(700f, 900f, 1080))
        assertEquals(DockWall.LEFT, BubbleGeometry.targetWallForRelease(300f, -1200f, 1080))
        // 느리게 놓으면 가까운 벽
        assertEquals(DockWall.LEFT, BubbleGeometry.targetWallForRelease(300f, 120f, 1080))
        assertEquals(DockWall.RIGHT, BubbleGeometry.targetWallForRelease(800f, 200f, 1080))
    }

    @Suppress("unused")
    private fun unused(b: DockBlob) = b
}
