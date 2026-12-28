package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.DockEdge
import com.dogyeom.yeoboseyo.core.DockEdgeGeometry
import com.dogyeom.yeoboseyo.core.DockWall
import com.dogyeom.yeoboseyo.core.MetaballGeometry
import com.dogyeom.yeoboseyo.core.ReleaseVelocityTracker
import com.dogyeom.yeoboseyo.core.SpiderGait
import com.dogyeom.yeoboseyo.core.SpiderGaitSpec
import com.dogyeom.yeoboseyo.core.SpiderOffsetGeometry
import com.dogyeom.yeoboseyo.core.SpiderWebGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 여보세요 v1.5.3 — 검은 △ 감성 장력 브릿지 · 벽 꼭지 탄성 복원 · 타란툴라 뽑힘/팝인 · 손가락 맴돌기 · 다리 8개 교차 보행.
 *
 *  ① 가늘어지는 장력 브릿지(오목 베지어 허리) — 거리에 비례해 허리 폭이 좁아지고 4방향 모두 유효
 *  ② 끊긴 뒤 벽 쪽 잔여 꼭지 탄성 복원 — recoilEnvelope 0→1 수렴(쏙 들어갔다 튕김)
 *  ③ 안 던졌을 때 원래 자리(originEdge·originCenter) 복귀 · 300dp/s 경계 · 0.11초 정지 미발사
 *  ④ 물방울에서 타란툴라가 뽑혀 나오기(0.55→0.92, α 0.2→1.0) · 팝인(0.88→1.12→1.0)
 *  ⑤ 손가락 정지 시 68dp 궤도 맴돌기(1.4 rad/s · 0.25s · 6dp) · 오프셋 66~70dp
 *  ⑥ 다리 8개 교차 보행(legOffsetY · 6×6 메쉬) — 몸통 고정, 다리만 사박사박
 *  ⑦ 소스 계약 — v1.5.3(11/1.5.3) · 뷰/서비스 연결
 */
class V153TensionBridgeTest {

    private val W = 1080f
    private val H = 2200f
    private val r = 84f
    private val density = 3f

    // ── helpers ───────────────────────────────────────────────

    private fun locate(rel: String): File? =
        listOf(File(rel), File("app/$rel"), File("../app/$rel"), File("../$rel"))
            .firstOrNull { it.exists() }?.canonicalFile

    private fun source(rel: String): String {
        val f = locate(rel)
        assumeTrue("소스 파일을 찾지 못해 건너뜀: $rel", f != null)
        return f!!.readText(Charsets.UTF_8)
    }

    private fun codeOnly(src: String): String =
        src.replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("//[^\\n]*"), "")

    /** 늘어남 p 에서의 벽 ~ 버블 가장자리 간격(px) — stretchProgress 의 정의를 그대로 따른다. */
    private fun gapFor(p: Float, radius: Float = r): Float {
        val dockGap = MetaballGeometry.dockGapPx(radius)
        val limit = MetaballGeometry.snapThresholdGap(radius)
        return dockGap + (limit - dockGap) * p
    }

    private fun bridgeAt(p: Float, radius: Float = r, wall: DockWall = DockWall.LEFT): MetaballGeometry.TensionBridge {
        val d = radius + gapFor(p, radius)
        return MetaballGeometry.tensionBridgeFromDistance(d, radius, wall, p)
    }

    private fun cubic(p0: FloatArray, p1: FloatArray, p2: FloatArray, p3: FloatArray, t: Float): FloatArray {
        val mt = 1f - t
        val a = mt * mt * mt
        val b = 3f * mt * mt * t
        val c = 3f * mt * t * t
        val d = t * t * t
        return floatArrayOf(
            a * p0[0] + b * p1[0] + c * p2[0] + d * p3[0],
            a * p0[1] + b * p1[1] + c * p2[1] + d * p3[1]
        )
    }

    /** 장력 브릿지 위쪽 곡선(벽 → 허리 → 부착점)을 촘촘히 샘플링(로컬: 벽 x=0, 중심선 y=0, 위는 −y). */
    private fun upperCurve(b: MetaballGeometry.TensionBridge, n: Int = 64): List<Pair<Float, Float>> {
        val c = MetaballGeometry.tensionUpperControls(b)
        val p0 = floatArrayOf(c[0], c[1])
        val p1 = floatArrayOf(c[2], c[3])
        val p2 = floatArrayOf(c[4], c[5])
        val p3 = floatArrayOf(c[6], c[7])
        val q1 = floatArrayOf(c[8], c[9])
        val q2 = floatArrayOf(c[10], c[11])
        val q3 = floatArrayOf(c[12], c[13])
        val pts = ArrayList<Pair<Float, Float>>()
        for (i in 0..n) {
            val q = cubic(p0, p1, p2, p3, i.toFloat() / n)
            pts.add(q[0] to q[1])
        }
        for (i in 1..n) {
            val q = cubic(p3, q1, q2, q3, i.toFloat() / n)
            pts.add(q[0] to q[1])
        }
        return pts
    }

    // ── ① 가늘어지는 장력 브릿지 ─────────────────────────────────

    @Test
    fun `waist width narrows monotonically as the bridge stretches with distance`() {
        // 도킹(p=0)은 접선 원호 도킹 물방울과 정확히 이어진다 (허리는 부착점 0.06R 앞쪽으로 클램프)
        val dock = bridgeAt(0f)
        assertEquals(1.92f * r, dock.wallHalfPx, 0.01f)
        assertEquals(r, dock.waistHalfPx, 0.01f)
        assertEquals(90f, dock.attachAngleDeg, 0.01f)
        assertEquals((0.92f - MetaballGeometry.TENSION_WAIST_MARGIN) * r, dock.waistX, 0.01f)
        assertEquals(0.92f * r, dock.attachX, 0.01f)
        assertEquals(r, dock.attachHalfY, 0.01f)

        var prevWaist = Float.MAX_VALUE
        var prevWall = Float.MAX_VALUE
        for (i in 0..20) {
            val p = i / 20f
            val b = bridgeAt(p)
            // 허리 폭(2·wh)은 늘어날수록(거리가 멀수록) 줄어든다
            assertTrue("p=$p waist=${b.waistWidthPx}", b.waistWidthPx < prevWaist + 1e-4f)
            prevWaist = b.waistWidthPx
            // 벽 접점도 점점 좁아져 뾰족한 꼭지 밑동만 남는다
            assertTrue("p=$p wall=${b.wallHalfPx}", b.wallHalfPx < prevWall + 1e-4f)
            prevWall = b.wallHalfPx
            // 부착 각도·허리 위치는 유한한 범위 안
            assertTrue(b.attachAngleDeg in MetaballGeometry.TENSION_ATTACH_SNAP_DEG..90f)
            assertTrue(b.waistX > 0f && b.waistX < b.attachX)
            assertEquals(p, b.stretch, 1e-5f)
        }
        // 끊어지기 직전: 실처럼 가는 허리(0.05R)
        val snap = bridgeAt(1f)
        assertEquals(r * MetaballGeometry.MIN_NECK_FACTOR, snap.waistHalfPx, 0.01f)
        assertEquals(r * MetaballGeometry.TENSION_WALL_HALF_SNAP, snap.wallHalfPx, 0.01f)
        assertEquals(MetaballGeometry.TENSION_ATTACH_SNAP_DEG, snap.attachAngleDeg, 0.01f)
        // 거리 비례: p=0.25 → 0.75 → 허리 폭이 단조 감소한다
        assertTrue(bridgeAt(0.75f).waistWidthPx < bridgeAt(0.25f).waistWidthPx * 0.35f)
    }

    @Test
    fun `sampled curve narrows to the waist and stays smooth with tangent continuity`() {
        for (p in listOf(0.1f, 0.35f, 0.6f, 0.85f, 1f)) {
            val b = bridgeAt(p)
            val pts = upperCurve(b)
            // 모든 점이 중심선 위(음수 y) — 곡선이 몸통을 가로지르지 않는다
            assertTrue("p=$p", pts.all { it.second < 0f && it.first.isFinite() && it.second.isFinite() })
            // 실제 곡선의 최소 반폭(가장 가는 곳) = waistHalfPx (허리 W 에서 정확히)
            val minHalf = pts.minOf { -it.second }
            assertEquals("p=$p minHalf=$minHalf wh=${b.waistHalfPx}", b.waistHalfPx, minHalf, 0.05f)
            // 벽 접점의 반높이 = wallHalfPx
            assertEquals("p=$p wallHalf", b.wallHalfPx, -pts.first().second, 0.05f)
            // 최대 x = 부착점 x, 최대 높이 = 부착점 반높이
            assertEquals("p=$p attachX", b.attachX, pts.maxOf { it.first }, 0.05f)
            assertEquals("p=$p attachHalfY", b.attachHalfY, -pts.last().second, 0.05f)
            // x 는 단조 증가한다(접힘·고리 없음)
            var prevX = -1f
            for ((x, _) in pts) {
                assertTrue("p=$p x=$x prev=$prevX", x >= prevX - 1e-3f)
                prevX = x
            }
            // 캔버스(벽이 캔버스 경계) 밖으로 나가지 않는다
            assertTrue(pts.minOf { it.first } >= -0.001f)
            assertTrue(pts.maxOf { it.first } <= W)
        }

        // G1 접선 연속:
        for (p in listOf(0.05f, 0.3f, 0.7f, 1f)) {
            val b = bridgeAt(p)
            val c = MetaballGeometry.tensionUpperControls(b)
            val wallP0 = floatArrayOf(c[0], c[1])
            val wallP1 = floatArrayOf(c[2], c[3])
            // ① 벽 접점: 제어점이 벽(x=0)을 따라 수직 → 벽 직선과 접선 연속
            assertEquals(0f, wallP1[0] - wallP0[0], 1e-4f)
            // ② 허리: 앞 구간 도착 제어점·뒤 구간 출발 제어점 모두 수평(y = −wh)
            val wIn = floatArrayOf(c[4], c[5])
            val wOut = floatArrayOf(c[8], c[9])
            assertEquals(-b.waistHalfPx, wIn[1], 1e-4f)
            assertEquals(-b.waistHalfPx, wOut[1], 1e-4f)
            // ③ 부착점: 마지막 제어점 → 부착점 방향이 원의 접선 (sinθ, −cosθ) 와 나란하다
            val q2 = floatArrayOf(c[10], c[11])
            val q3 = floatArrayOf(c[12], c[13])
            val tx = sin(Math.toRadians(b.attachAngleDeg.toDouble())).toFloat()
            val ty = -cos(Math.toRadians(b.attachAngleDeg.toDouble())).toFloat()
            val vx = q3[0] - q2[0]
            val vy = q3[1] - q2[1]
            val len = hypot(vx.toDouble(), vy.toDouble()).toFloat()
            if (len > 1e-3f) {
                assertEquals("p=$p tangent x", tx, vx / len, 0.02f)
                assertEquals("p=$p tangent y", ty, vy / len, 0.02f)
            }
            // 부착점은 반지름 r 인 원 위: (cx − attachX)² + attachHalfY² = r²  (cx = d)
            val d = r + gapFor(p)
            val dx = d - b.attachX
            assertEquals("p=$p on circle", r * r, dx * dx + b.attachHalfY * b.attachHalfY, r * 0.5f)
        }
    }

    @Test
    fun `tension bridge is valid on all four edges and maps onto the canvas boundaries`() {
        val bounds = DockEdgeGeometry.bounds(r, W, H, density, sideTopMarginPx = 168f, sideBottomMarginPx = 288f)
        val p = 0.8f
        for (edge in DockEdge.values()) {
            val landing = when (edge) {
                DockEdge.LEFT -> DockEdgeGeometry.landingOnEdge(edge, 500f, 1000f, bounds, false)
                DockEdge.RIGHT -> DockEdgeGeometry.landingOnEdge(edge, 500f, 1000f, bounds, false)
                DockEdge.TOP -> DockEdgeGeometry.landingOnEdge(edge, 540f, 300f, bounds, false)
                DockEdge.BOTTOM -> DockEdgeGeometry.landingOnEdge(edge, 540f, H - 300f, bounds, false)
            }
            // 도킹 중심에서 벽 바깥으로 (gap − dockGap) 만큼 당긴 위치
            val delta = gapFor(p) - MetaballGeometry.dockGapPx(r)
            val out = when (edge) {
                DockEdge.LEFT -> landing.centerX + delta
                DockEdge.RIGHT -> landing.centerX - delta
                DockEdge.TOP -> landing.centerY + delta
                DockEdge.BOTTOM -> landing.centerY - delta
            }
            val cx = if (edge.isVertical) landing.centerX else out
            val cy = if (edge.isVertical) out else landing.centerY
            // 이 위치에서 늘어남은 정확히 p
            val gap = MetaballGeometry.gapToEdge(edge, cx, cy, r, W, H)
            assertEquals("$edge stretch", p, MetaballGeometry.stretchProgress(gap, r), 1e-4f)

            val b = MetaballGeometry.tensionBridgeForEdge(edge, cx, cy, r, W, H, p)
            assertEquals("$edge wall frame", if (edge == DockEdge.RIGHT) DockWall.RIGHT else DockWall.LEFT, b.wall)
            assertTrue("$edge finite", b.wallHalfPx.isFinite() && b.waistHalfPx.isFinite() && b.attachX.isFinite())
            assertTrue("$edge waist", b.waistHalfPx > 0f && b.waistHalfPx < b.wallHalfPx)
            assertTrue("$edge attach>waist", b.attachX > b.waistX)

            // drawDockedDrop 의 Canvas 변환 그대로 화면 좌표로 옮긴다
            val local = upperCurve(b)
            val screen: List<Pair<Float, Float>> = when (edge) {
                DockEdge.LEFT -> local.map { (x, y) -> x to cy + y }
                DockEdge.RIGHT -> local.map { (x, y) -> W - x to cy + y }
                DockEdge.TOP -> local.map { (x, y) -> cx - y to x }
                DockEdge.BOTTOM -> local.map { (x, y) -> cx + y to H - x }
            }
            assertTrue("$edge screen finite", screen.all { it.first.isFinite() && it.second.isFinite() })
            assertTrue("$edge in canvas", screen.all { it.first >= -0.01f && it.first <= W + 0.01f && it.second >= -0.01f && it.second <= H + 0.01f })
            // 벽 접점은 정확히 캔버스 경계 위
            when (edge) {
                DockEdge.LEFT -> assertEquals(0f, screen.first().first, 0.05f)
                DockEdge.RIGHT -> assertEquals(W, screen.first().first, 0.05f)
                DockEdge.TOP -> assertEquals(0f, screen.first().second, 0.05f)
                DockEdge.BOTTOM -> assertEquals(H, screen.first().second, 0.05f)
            }
        }
    }

    @Test
    fun `tensionBridgeFromBlob matches the distance based formula`() {
        val p = 0.6f
        val d = r + gapFor(p)
        val blob = MetaballGeometry.blobForEdge(DockEdge.LEFT, d, 900f, r, W, H, p, 1f)
        val fromBlob = MetaballGeometry.tensionBridgeFromBlob(blob, r)
        val direct = MetaballGeometry.tensionBridgeFromDistance(d, r, DockWall.LEFT, p)
        assertEquals(direct.wallHalfPx, fromBlob.wallHalfPx, 1e-3f)
        assertEquals(direct.waistHalfPx, fromBlob.waistHalfPx, 1e-3f)
        assertEquals(direct.waistX, fromBlob.waistX, 1e-3f)
        assertEquals(direct.attachX, fromBlob.attachX, 1e-3f)
        assertEquals(direct.attachAngleDeg, fromBlob.attachAngleDeg, 1e-3f)
    }

    // ── ② 벽 꼭지 탄성 복원 ─────────────────────────────────────

    @Test
    fun `tail recoil envelope dips bounces and converges from one to zero`() {
        assertEquals(1f, MetaballGeometry.recoilEnvelope(0f), 1e-4f)
        assertEquals(0f, MetaballGeometry.recoilEnvelope(1f), 1e-4f)
        assertEquals(0f, MetaballGeometry.recoilEnvelope(1.5f), 1e-4f)
        assertEquals(1f, MetaballGeometry.recoilEnvelope(-0.2f), 1e-4f)
        // 쏙 들어갔다: p≈1/6 에서 크게 줄어든 뒤, 한 번 튕겨 올라온다
        val dip = MetaballGeometry.recoilEnvelope(1f / 6f)
        assertTrue("dip=$dip", dip < 0.62f)
        val rebound = MetaballGeometry.recoilEnvelope(0.5f)
        assertTrue("rebound=$rebound > dip=$dip", rebound > dip)
        // 0~1 사이, 끝으로 갈수록 0 으로 수렴
        var prev = 2f
        for (i in 0..200) {
            val p = i / 200f
            val e = MetaballGeometry.recoilEnvelope(p)
            assertTrue("p=$p e=$e", e in 0f..1f)
            if (p >= 0.55f) assertTrue("p=$p e=$e", e <= prev + 1e-4f)
            prev = e
        }
        assertTrue(MetaballGeometry.recoilEnvelope(0.95f) < 0.03f)
        // 진행도 = 경과/지속시간 (0.18~0.28초 범위)
        assertTrue(MetaballGeometry.TAIL_RECOIL_SEC in MetaballGeometry.TAIL_RECOIL_MIN_SEC..MetaballGeometry.TAIL_RECOIL_MAX_SEC)
        assertEquals(0f, MetaballGeometry.recoilProgress(0f), 0f)
        assertEquals(0.5f, MetaballGeometry.recoilProgress(0.11f, 0.22f), 1e-4f)
        assertEquals(1f, MetaballGeometry.recoilProgress(1f, 0.22f), 0f)
        // 꼭지 크기: 끊김 순간 밑동 0.18R · 길이 0.88R → p=1 에서 0
        assertEquals(0.18f * r, MetaballGeometry.tailRecoilBaseHalfPx(r), 1e-3f)
        assertEquals(0.88f * r, MetaballGeometry.tailRecoilLengthPx(r), 1e-3f)
        assertEquals(0f, MetaballGeometry.tailRecoilHalfPx(0.18f * r, 1f), 0f)
        assertEquals(0f, MetaballGeometry.tailRecoilLengthAt(0.88f * r, 1f), 0f)
        val halfAtStart = MetaballGeometry.tailRecoilHalfPx(0.18f * r, 0f)
        assertEquals(0.18f * r, halfAtStart, 1e-3f)
    }

    // ── ③ 안 던지면 원래 자리 복귀 · 300dp/s · 0.11초 정지 ──────────

    @Test
    fun `release below 300 dp per second returns to the origin dock spot not the nearest edge`() {
        val bounds = DockEdgeGeometry.bounds(r, W, H, density, sideTopMarginPx = 168f, sideBottomMarginPx = 288f)
        // 왼쪽 벽(y=1000)에 도킹돼 있던 버블을 오른쪽 벽 가까이까지 끌고 가서 살포시 놓는다
        val originLanding = DockEdgeGeometry.landingOnEdge(DockEdge.LEFT, 100f, 1000f, bounds, false)
        val ox = originLanding.centerX
        val oy = originLanding.centerY
        // 지금 위치는 오른쪽 벽 코앞 — nearestEdge 라면 RIGHT 로 갔을 상황
        val curX = bounds.maxCenterX - 12f
        val curY = 1000f
        assertEquals(DockEdge.RIGHT, DockEdgeGeometry.nearestEdge(curX, curY, bounds))

        // 299dp/s = 897px/s (밀도 3) → 안 던짐 → 원래 자리(LEFT, 1000) 로 복귀
        val slow = DockEdgeGeometry.predictRelease(
            bounds, curX, curY, 299f * density, 0f, DockEdge.LEFT, ox, oy
        )
        assertFalse(slow.flung)
        assertEquals(DockEdge.LEFT, slow.edge)
        assertEquals(ox, slow.centerX, 0.01f)
        assertEquals(oy, slow.centerY, 0.01f)
        assertEquals(originLanding.windowX, slow.windowX, 0.01f)
        assertEquals(originLanding.windowY, slow.windowY, 0.01f)

        // 바로 300dp/s = 900px/s 경계: 이상이면 던지기 → 속도 방향 ray 착지(오른쪽)
        assertFalse(DockEdgeGeometry.isFlingSpeed(299.9f * density, 0f, density))
        assertTrue(DockEdgeGeometry.isFlingSpeed(300f * density, 0f, density))
        val boundary = DockEdgeGeometry.predictRelease(
            bounds, curX, curY, 300f * density, 0f, DockEdge.LEFT, ox, oy
        )
        assertTrue(boundary.flung)
        assertEquals(DockEdge.RIGHT, boundary.edge)
        assertEquals(bounds.maxCenterX, boundary.centerX, 0.01f)

        // 위쪽으로 던지면(400dp/s) ray 가 먼저 닿는 위쪽 벽으로
        val up = DockEdgeGeometry.predictRelease(
            bounds, 540f, 1500f, 0f, -400f * density, DockEdge.LEFT, ox, oy
        )
        assertTrue(up.flung)
        assertEquals(DockEdge.TOP, up.edge)
        assertEquals(bounds.minCenterY, up.centerY, 0.01f)

        // 안 던지고 아예 손가락이 멈춘 채(0px/s) 놓아도 원래 자리
        val still = DockEdgeGeometry.predictRelease(bounds, curX, curY, 0f, 0f, DockEdge.LEFT, ox, oy)
        assertFalse(still.flung)
        assertEquals(DockEdge.LEFT, still.edge)
        assertEquals(oy, still.centerY, 0.01f)
    }

    @Test
    fun `tracker windows are tightened and an 0 point 11 second pause never flings`() {
        assertEquals(70L, ReleaseVelocityTracker.RECENT_WINDOW_MS)
        assertEquals(80L, ReleaseVelocityTracker.PEAK_WINDOW_MS)
        assertEquals(110L, ReleaseVelocityTracker.STILL_PAUSE_MS)

        // ① 빠르게 오른쪽 위로 끌다가(1500,−1125 px/s) 48ms 멈칫하고 뗀다 → 피크 보정으로 구제
        val t = ReleaseVelocityTracker()
        t.reset(100f, 1000f, 0L)
        for (i in 1..18) t.add(100f + 24f * i, 1000f - 18f * i, 16L * i)
        val lx = 100f + 24f * 18
        val ly = 1000f - 18f * 18
        t.add(lx, ly, 336L) // 48ms 멈칫 후 같은 자리에서 UP
        assertFalse(t.isStillPaused(336L))
        val rescued = t.resolve(5f, -2f, 336L, 300f * density)
        assertTrue("구제 속도 ${hypot(rescued[0].toDouble(), rescued[1].toDouble())}", hypot(rescued[0].toDouble(), rescued[1].toDouble()) >= 300f * density)
        assertTrue(rescued[0] > 0f && rescued[1] < 0f)

        // ② 정확히 110ms 멈칫 후 UP → 보정 없음(vt 그대로) → 안 던짐
        val p = ReleaseVelocityTracker()
        p.reset(100f, 1000f, 0L)
        for (i in 1..10) p.add(100f + 30f * i, 1000f, 16L * i) // t=160 까지 이동
        val upTime = 160L + 110L
        p.add(400f, 1000f, upTime) // 110ms 정지 후 같은 자리에서 UP
        assertTrue(p.isStillPaused(upTime))
        val calm = p.resolve(0f, 0f, upTime, 300f * density)
        assertEquals(0f, calm[0], 1e-4f)
        assertEquals(0f, calm[1], 1e-4f)
        assertFalse(DockEdgeGeometry.isFlingSpeed(calm[0], calm[1], density))

        // ③ 109ms 멈칫은 정지 판정 전이지만, 피크·최근 창(70/80ms)에 움직임이 없어 vt(0) 그대로 → 여전히 안 던짐
        val q = ReleaseVelocityTracker()
        q.reset(100f, 1000f, 0L)
        for (i in 1..10) q.add(100f + 30f * i, 1000f, 16L * i)
        val up109 = 160L + 109L
        q.add(400f, 1000f, up109)
        assertFalse(q.isStillPaused(up109))
        assertEquals(0f, q.recentVelocity(up109)[0], 1e-4f)
        assertEquals(0f, q.peakVelocity(up109)[0], 1e-4f)
        val calm109 = q.resolve(0f, 0f, up109, 300f * density)
        assertEquals(0f, calm109[0], 1e-4f)

        // ④ 계속 빠르게 움직이다 바로 뗐으면 vt 그대로 (멈칫 없음)
        val n = ReleaseVelocityTracker()
        n.reset(0f, 500f, 0L)
        for (i in 1..10) n.add(20f * i, 500f, 16L * i)
        assertFalse(n.isStillPaused(160L))
        val fast = n.resolve(1250f, 0f, 160L, 300f * density)
        assertEquals(1250f, fast[0], 1e-2f)

        // ⑤ 화면 밀도 2.6 에서도 300dp/s 경계 = 780px/s
        assertFalse(DockEdgeGeometry.isFlingSpeed(779f, 0f, 2.6f))
        assertTrue(DockEdgeGeometry.isFlingSpeed(781f, 0f, 2.6f))
    }

    // ── ④ 타란툴라 뽑힘 · 팝인 ────────────────────────────────────

    @Test
    fun `tarantula pull out scale alpha and pop in follow the directed curve`() {
        // 당기는 동안: scale 0.55 → 0.92, alpha 0.2 → 1.0
        assertEquals(0.55f, SpiderWebGeometry.pullOutScale(0f), 1e-4f)
        assertEquals(0.92f, SpiderWebGeometry.pullOutScale(1f), 1e-4f)
        var prevS = -1f
        var prevA = -1f
        for (i in 0..50) {
            val m = i / 50f
            val s = SpiderWebGeometry.pullOutScale(m)
            val a = SpiderWebGeometry.pullOutAlpha(m)
            assertTrue(s >= prevS)
            assertTrue("m=$m a=$a", a >= prevA - 1e-5f)
            assertTrue(a in 0f..1f)
            prevS = s
            prevA = a
        }
        assertEquals(0f, SpiderWebGeometry.pullOutAlpha(0f), 1e-5f)
        assertEquals(1f, SpiderWebGeometry.pullOutAlpha(1f), 1e-4f)
        // 중간(0.5)은 scale 0.735 · alpha 0.6 (0.2 + 0.8·0.5)
        assertEquals(0.735f, SpiderWebGeometry.pullOutScale(0.5f), 1e-4f)
        assertEquals(0.6f, SpiderWebGeometry.pullOutAlpha(0.5f), 1e-3f)
        // 거미가 드러나기 전(아주 작은 m)은 0 에서 부드럽게 차오른다
        assertTrue(SpiderWebGeometry.pullOutAlpha(0.05f) < 0.15f)

        // 팝인: 0.88 → 1.12 → 1.0 (0.18초)
        assertEquals(0.18f, SpiderWebGeometry.SPIDER_POP_SECONDS, 1e-5f)
        assertEquals(0.88f, SpiderWebGeometry.popInScale(0f), 1e-4f)
        assertEquals(1.12f, SpiderWebGeometry.popInScale(SpiderWebGeometry.SPIDER_POP_UP_FRACTION), 1e-4f)
        assertEquals(1.0f, SpiderWebGeometry.popInScale(1f), 1e-4f)
        assertEquals(1.0f, SpiderWebGeometry.popInScale(1.7f), 1e-4f)
        // 오버슈트 최대는 1.12, 그 뒤 단조 감소해 1.0 으로 수렴
        var maxS = 0f
        var prev = 0f
        for (i in 0..100) {
            val s = SpiderWebGeometry.popInScale(i / 100f)
            if (s > maxS) maxS = s
            if (i > 42) assertTrue("i=$i s=$s", s <= prev + 1e-4f)
            prev = s
        }
        assertEquals(1.12f, maxS, 1e-3f)
        // 착지 모핑 복귀는 기존 0.55 → 1.0
        assertEquals(0.55f, SpiderWebGeometry.landingScale(0f), 1e-4f)
        assertEquals(1.0f, SpiderWebGeometry.landingScale(1f), 1e-4f)
    }

    // ── ⑤ 손가락 주변 맴돌기(Orbit) · 오프셋 68dp ─────────────────

    @Test
    fun `orbit offset stays on a 68 dp circle and velocity is tangent at 1 point 4 rad per second`() {
        assertEquals(68f, SpiderOffsetGeometry.ORBIT_RADIUS_DP, 1e-4f)
        assertEquals(1.4f, SpiderOffsetGeometry.ORBIT_SPEED_RAD_S, 1e-4f)
        assertEquals(0.25f, SpiderOffsetGeometry.ORBIT_STILL_SEC, 1e-4f)
        assertEquals(6f, SpiderOffsetGeometry.ORBIT_STILL_MOVE_DP, 1e-4f)
        assertEquals(24f, SpiderOffsetGeometry.ORBIT_STILL_SPEED_DP_S, 1e-4f)
        // 오프셋도 66~70dp (기본 68dp)
        assertTrue(SpiderOffsetGeometry.BASE_OFFSET_DP in -70f..-66f)
        assertTrue(SpiderOffsetGeometry.MIN_MAGNITUDE_DP >= 64f && SpiderOffsetGeometry.MAX_MAGNITUDE_DP <= 70f)
        for (deg in 0 until 360 step 11) {
            val a = Math.toRadians(deg.toDouble()).toFloat()
            val o = SpiderOffsetGeometry.orbitOffsetDp(a)
            val v = SpiderOffsetGeometry.orbitVelocityDp(a)
            // 반지름 68dp 원 위
            assertEquals(68f, hypot(o[0].toDouble(), o[1].toDouble()).toFloat(), 1e-3f)
            // 속도는 접선 방향: o · v = 0
            assertEquals(0f, o[0] * v[0] + o[1] * v[1], 1e-2f)
            // 속도 크기 = 68 × 1.4 = 95.2 dp/s
            assertEquals(68f * 1.4f, hypot(v[0].toDouble(), v[1].toDouble()).toFloat(), 1e-2f)
            // 눈 회전 목표는 접선 방향 (atan2(vy,vx) − 90°)
            val rot = SpiderWebGeometry.targetRotationDeg(v[0], v[1])
            assertEquals(rot, ((Math.toDegrees(atan2(v[1].toDouble(), v[0].toDouble())).toFloat() - 90f + 540f) % 360f) - 180f, 0.01f)
        }
        // 정지 판정: 24dp/s 미만이면 dt 만큼 쌓이고, 움직이면 0
        var still = 0f
        repeat(16) { still = SpiderOffsetGeometry.orbitStillSec(still, 10f, 1f / 60f) }
        assertTrue("still=$still", still in 0.24f..0.27f)
        assertTrue(SpiderOffsetGeometry.orbitShouldEngage(still, 1f))
        assertFalse(SpiderOffsetGeometry.orbitShouldEngage(still, 0.5f)) // 아직 뽑혀 나오기 전
        assertEquals(0f, SpiderOffsetGeometry.orbitStillSec(0.3f, 30f, 1f / 60f), 0f)
        assertFalse(SpiderOffsetGeometry.orbitShouldEngage(0.24f, 1f))
        // 궤도 각도: 1.4 rad/s (dt 는 0.05초로 잘린다)
        assertEquals(0.07f, SpiderOffsetGeometry.orbitAngleStep(0f, 0.1f), 1e-4f)
        assertEquals(1.4f * 0.05f, SpiderOffsetGeometry.orbitAngleStep(0f, 0.2f), 1e-4f)
    }

    // ── ⑥ 다리 8개 교차 보행 ──────────────────────────────────────

    @Test
    fun `eight legs alternate in a tetrapod gait and stay bounded`() {
        val phase = 0.7f
        // 한 조: 왼L1 · 오R2 · 왼L3 · 오R4 는 같은 위상 → 같은 스윙
        val l1 = SpiderGait.legOffsetY(0, -1, phase, 1f)
        assertEquals(l1, SpiderGait.legOffsetY(1, +1, phase, 1f), 1e-5f)
        assertEquals(l1, SpiderGait.legOffsetY(2, -1, phase, 1f), 1e-5f)
        assertEquals(l1, SpiderGait.legOffsetY(3, +1, phase, 1f), 1e-5f)
        // 반대 조: 왼L2 · 오R1 · 왼L3? (L3 는 1조) — 오R1 은 반대, L1 의 반대 부호
        val r1 = SpiderGait.legOffsetY(0, +1, phase, 1f)
        assertEquals(-l1, r1, 1e-5f)
        assertEquals(SpiderGait.legOffsetY(1, -1, phase, 1f), r1, 1e-5f)
        assertEquals(SpiderGait.legOffsetY(2, +1, phase, 1f), r1, 1e-5f)
        assertEquals(SpiderGait.legOffsetY(3, -1, phase, 1f), r1, 1e-5f)
        // 위상 오프셋은 0 또는 π
        assertEquals(0f, SpiderGait.legPhaseOffset(0, -1), 1e-6f)
        assertEquals(PI.toFloat(), SpiderGait.legPhaseOffset(0, +1), 1e-6f)

        // 진폭: 에너지 1 → LEG_SWING_FRAC · 에너지 0 → 0.15배 미세 떨림
        val full = SpiderGaitSpec.LEG_SWING_FRAC
        assertEquals(full, SpiderGait.legOffsetY(0, -1, (PI / 2).toFloat(), 1f), 1e-5f)
        assertEquals(full * 0.15f, SpiderGait.legOffsetY(0, -1, (PI / 2).toFloat(), 0f), 1e-5f)
        assertTrue(SpiderGait.legAmpScale(0f) <= 0.15f + 1e-6f)
        for (i in 0..200) {
            val ph = i * 0.05f
            for (leg in 0..3) for (side in intArrayOf(-1, 1)) {
                assertTrue(abs(SpiderGait.legOffsetY(leg, side, ph, 1f)) <= full + 1e-5f)
                val lift = SpiderGait.legLiftX(leg, side, ph, 1f)
                assertTrue(lift in 0f..SpiderGaitSpec.LEG_LIFT_FRAC + 1e-5f)
            }
        }
    }

    @Test
    fun `leg mesh warps only the outer leg vertices and keeps the body fixed`() {
        val size = 200f
        val left = -100f
        val top = -117f
        val verts = FloatArray(SpiderGaitSpec.MESH_COLS * SpiderGaitSpec.MESH_ROWS * 2)
        SpiderGait.buildLegMesh(verts, left, top, size, 1.1f, 1f)
        val cols = SpiderGaitSpec.MESH_COLS
        fun idx(r: Int, c: Int) = (r * cols + c) * 2
        // 몸통(가운데 열 2·3)은 모든 행에서 원래 위치 그대로
        for (row in 0 until SpiderGaitSpec.MESH_ROWS) {
            for (c in intArrayOf(2, 3)) {
                val i = idx(row, c)
                assertEquals(left + SpiderGaitSpec.MESH_COL_FRAC[c] * size, verts[i], 1e-4f)
                assertEquals(top + SpiderGaitSpec.MESH_ROW_FRAC[row] * size, verts[i + 1], 1e-4f)
            }
            // 맨 위·맨 아래 행은 바깥 열도 그대로
            if (row == 0 || row == SpiderGaitSpec.MESH_ROWS - 1) {
                for (c in intArrayOf(0, 1, 4, 5)) {
                    val i = idx(row, c)
                    assertEquals(top + SpiderGaitSpec.MESH_ROW_FRAC[row] * size, verts[i + 1], 1e-4f)
                }
            }
        }
        // 다리 행(1..4) 바깥 열은 실제로 움직인다(앞뒤 스윙·들어올림)
        var moved = 0
        for (row in 1..4) {
            for (c in intArrayOf(0, 1, 4, 5)) {
                val i = idx(row, c)
                val baseX = left + SpiderGaitSpec.MESH_COL_FRAC[c] * size
                val baseY = top + SpiderGaitSpec.MESH_ROW_FRAC[row] * size
                if (abs(verts[i] - baseX) > 0.01f || abs(verts[i + 1] - baseY) > 0.01f) moved++
                assertTrue(verts[i].isFinite() && verts[i + 1].isFinite())
            }
        }
        assertTrue("움직인 다리 정점 $moved", moved >= 16)
        // 왼쪽 다리는 바깥(음의 x)으로만, 오른쪽 다리는 바깥(양의 x)으로만 들린다
        for (row in 1..4) {
            val li = idx(row, 0)
            val ri = idx(row, 5)
            assertTrue(verts[li] <= left + 1e-4f)
            assertTrue(verts[ri] >= left + size - 1e-4f)
        }
    }

    // ── ⑦ 소스 계약 ───────────────────────────────────────────────

    @Test
    fun `view draws tension bridge tail recoil pull out and mesh legs`() {
        val v = codeOnly(source("src/main/java/com/dogyeom/yeoboseyo/overlay/BubbleMetaballView.kt"))
        assertTrue(v.contains("private fun buildTensionBridgePath("))
        assertTrue(v.contains("private fun drawTailRecoil("))
        assertTrue(v.contains("MetaballGeometry.tensionBridgeFromBlob(blob, r)"))
        assertTrue(v.contains("MetaballGeometry.TENSION_MIN_STRETCH"))
        // 좌·우 + 상·하(회전 로컬 프레임) 모두 장력 브릿지 경로를 쓴다
        assertEquals(3, Regex("buildTensionBridgePath\\(blobPath, r, MetaballGeometry\\.tensionBridgeFromBlob\\(blob, r\\)").findAll(v).count())
        val bridge = v.substring(v.indexOf("private fun buildTensionBridgePath("), v.indexOf("private fun drawTailRecoil("))
        assertTrue(bridge.contains("path.cubicTo("))
        assertTrue(bridge.contains("path.arcTo(cx - r, cy - r, cx + r, cy + r, 180f + th, bubbleSweep, false)"))
        assertTrue(bridge.contains("path.arcTo(cx - r, cy - r, cx + r, cy + r, -th, -bubbleSweep, false)"))
        // 잔여 꼭지: 4방향 회전·반전
        val tail = v.substring(v.indexOf("private fun drawTailRecoil("), v.indexOf("private fun dockIconInsetPx("))
        assertTrue(tail.contains("DockEdge.TOP ->"))
        assertTrue(tail.contains("canvas.rotate(90f)"))
        assertTrue(tail.contains("canvas.rotate(-90f)"))
        assertTrue(tail.contains("canvas.scale(-1f, 1f)"))
        // 뽑힘 연출 훅
        assertTrue(v.contains("fun setSpiderScale(scale: Float)"))
        assertTrue(v.contains("fun setLiquidHold(on: Boolean)"))
        assertTrue(v.contains("fun setTailRecoil("))
        assertTrue(v.contains("SpiderWebGeometry.pullOutAlpha(m)"))
        // 다리 8개 교차 보행 메시
        assertTrue(v.contains("SpiderGait.buildLegMesh(spiderMeshVerts, left, top, size, gaitPhase, gaitEnergy)"))
        assertTrue(v.contains("canvas.drawBitmapMesh("))
        assertTrue(v.contains("SpiderGaitSpec.MESH_COLS - 1"))
        // 당기는 동안 액체 본체 유지(펄스만 페이드아웃)
        assertTrue(v.contains("val liquidAlpha = if (dockedShape && liquidHold) alpha else dropAlpha"))
    }

    @Test
    fun `service records origin returns to it plays recoil and updates orbit and legs`() {
        val s = codeOnly(source("src/main/java/com/dogyeom/yeoboseyo/overlay/FloatingBubbleService.kt"))
        // 드래그 시작 origin 저장
        assertTrue(s.contains("originEdge = dockEdge"))
        assertTrue(s.contains("originCenterX = cx"))
        assertTrue(s.contains("originCenterY = cy"))
        // 안 던지면 원래 자리로 (predictRelease)
        assertTrue(s.contains("DockEdgeGeometry.predictRelease("))
        assertTrue(s.contains("bounds, cx, cy, vx, vy, originEdge, originCenterX, originCenterY"))
        // 꼭지 탄성 복원 + 팝인
        assertTrue(s.contains("private fun startTailRecoil(cx: Float, cy: Float, r: Float)"))
        assertTrue(s.contains("private fun syncTailRecoil()"))
        assertTrue(s.contains("startTailRecoil(cx, cy, r)"))
        assertTrue(s.contains("if (spiderEnabled) spiderPopElapsed = 0f"))
        assertTrue(s.contains("SpiderWebGeometry.popInScale("))
        assertTrue(s.contains("SpiderWebGeometry.pullOutScale(spiderMorph)"))
        // 맴돌기(Orbit) + 오프셋 68dp + 거미 시각 중심 이동 기반 보행
        assertTrue(s.contains("SpiderOffsetGeometry.orbitShouldEngage(spiderStillSec, spiderMorph)"))
        assertTrue(s.contains("SpiderOffsetGeometry.orbitAngleStep(spiderOrbitAngle, dt)"))
        assertTrue(s.contains("SpiderOffsetGeometry.orbitOffsetDp(spiderOrbitAngle)"))
        assertTrue(s.contains("SpiderOffsetGeometry.orbitVelocityDp(spiderOrbitAngle)"))
        assertTrue(s.contains("spiderTargetRotDeg = SpiderWebGeometry.targetRotationDeg(vel[0], vel[1])"))
        assertTrue(s.contains("val pullScale = spiderMorph.coerceIn(0f, 1f)"))
        assertTrue(s.contains("v.setLiquidHold(spiderDragging && attachedToWall)"))
        assertTrue(s.contains("phase = gaitPhase,"))
        assertTrue(s.contains("energy = gaitEnergy"))
        // 프레임 루프가 꼭지 복원을 계속 돌린다
        assertTrue(s.contains("if (tailRecoilActive) {"))
    }

    @Test
    fun `version is 1 point 5 point 6 with version code 14`() {
        val g = source("build.gradle.kts")
        assertTrue(g.contains("versionCode = 14"))
        assertTrue(g.contains("versionName = \"1.5.6\""))
    }
}
