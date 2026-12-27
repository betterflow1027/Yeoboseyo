package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.DockBlob
import com.dogyeom.yeoboseyo.core.DockEdge
import com.dogyeom.yeoboseyo.core.DockEdgeGeometry
import com.dogyeom.yeoboseyo.core.DockWall
import com.dogyeom.yeoboseyo.core.MetaballGeometry
import com.dogyeom.yeoboseyo.core.ReleaseVelocityTracker
import com.dogyeom.yeoboseyo.core.SpiderOffsetGeometry
import com.dogyeom.yeoboseyo.core.SpiderWebGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v1.5.1 상·하 도킹 버그 수정 + 손맛 튜닝 검증.
 *
 *  ① 4방향 `blobForEdge` 물방울이 캔버스 경계(0 / W / 0 / H)에 정확히 닿고 잘리지 않는다
 *     — `BubbleMetaballView.drawDockedDrop` 의 Canvas 변환(translate·rotate ±90°)을 그대로 옮긴
 *       외곽선 점으로 TOP/BOTTOM 도킹 물방울의 바운딩 박스·대칭·유한성을 확인한다.
 *  ② TOP/BOTTOM 펄스 아이콘은 회전하지 않고 화면 기준 똑바로(수평) 벌브 안 중앙에 들어간다.
 *  ③ 던지기 임계 180dp/s · 비행 0.10~0.24초 · 1.6R detach · 민첩한 low-pass(38/24/24/s)
 *  ④ `ReleaseVelocityTracker` — 떼기 직전 멈칫에도 던지려던 방향을 살린다.
 *  ⑤ 소스 계약 — v1.5.1 버전(10/1.5.1), 프레임 좌표계(computeFrameSize), 벽=캔버스 경계, 착지 햅틱.
 */
class V151DockFixTest {

    // 가상 오버레이 캔버스(콘텐츠 프레임): 1080×2200px, 반지름 R=84px(56dp@1.5?) — 화면 비율과 무관한 순수 기하
    private val W = 1080f
    private val H = 2200f
    private val r = 84f
    private val docked = MetaballGeometry.dockCenterDistancePx(r) // 0.92R = 77.28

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

    private val gradle get() = source("build.gradle.kts")
    private val edgeGeo get() = source("src/main/java/com/dogyeom/yeoboseyo/core/DockEdgeGeometry.kt")
    private val metaball get() = source("src/main/java/com/dogyeom/yeoboseyo/core/Metaball.kt")
    private val spider get() = source("src/main/java/com/dogyeom/yeoboseyo/core/SpiderWeb.kt")
    private val service get() = source("src/main/java/com/dogyeom/yeoboseyo/overlay/FloatingBubbleService.kt")
    private val view get() = source("src/main/java/com/dogyeom/yeoboseyo/overlay/BubbleMetaballView.kt")

    // ── ① 4방향 blobForEdge · 회전 프레임 외곽선 검증 ──────────────

    /** 상태에 따른 도킹 중심(캔버스 좌표). */
    private fun dockedCenter(edge: DockEdge): Pair<Float, Float> = when (edge) {
        DockEdge.LEFT -> docked to 1000f
        DockEdge.RIGHT -> W - docked to 1000f
        DockEdge.TOP -> 540f to docked
        DockEdge.BOTTOM -> 540f to H - docked
    }

    /**
     * `BubbleMetaballView.buildDockedPath(DockWall.LEFT)` 의 호 순서를 그대로 옮긴 로컬(벽 x=0) 외곽선 점.
     * (위 필렛 180°→θ · 버블 원호 180+θ → 스윕 360−2θ · 아래 필렛 −θ→−180° · 벽 직선 + 2px 넘침)
     */
    private fun leftPathPoints(cx: Float, cy: Float, r: Float, blob: DockBlob, n: Int = 48): List<Pair<Float, Float>> {
        val pts = ArrayList<Pair<Float, Float>>()
        val rho = blob.filletRadiusPx
        val th = blob.attachAngleDeg
        val h = blob.wallHalfPx
        val over = blob.overhangPx
        val cyTop = cy - h
        val cyBot = cy + h
        pts.add(-over to cyTop)
        pts.add(0f to cyTop)
        for (i in 1..n) {
            val a = Math.toRadians(180.0 + (th - 180.0) * i / n)
            pts.add((rho + rho * cos(a)).toFloat() to (cyTop + rho * sin(a)).toFloat())
        }
        val sweep = 360f - 2f * th
        for (i in 1..2 * n) {
            val a = Math.toRadians(180.0 + th + sweep * i / (2.0 * n))
            pts.add((cx + r * cos(a)).toFloat() to (cy + r * sin(a)).toFloat())
        }
        for (i in 1..n) {
            val a = Math.toRadians(-th + (-180.0 + th) * i / n)
            pts.add((rho + rho * cos(a)).toFloat() to (cyBot + rho * sin(a)).toFloat())
        }
        pts.add(0f to cyBot)
        pts.add(-over to cyBot)
        return pts
    }

    /**
     * `drawDockedDrop` 의 Canvas 변환을 그대로 적용해 화면 좌표 점을 돌려준다.
     *  - LEFT/RIGHT: 로컬 (x,y) → (x,y) / (W−x, y)
     *  - TOP: translate(centerX, 0) → rotate(+90°) : 화면 = (centerX − y_local, 0 + x_local)
     *  - BOTTOM: translate(centerX, H) → rotate(−90°) : 화면 = (centerX + y_local, H − x_local)
     */
    private fun screenOutline(edge: DockEdge, cx: Float, cy: Float, blob: DockBlob): List<Pair<Float, Float>> {
        // 로컬 프레임의 버블 중심: 좌 (cx, cy) · 우 (W−cx, cy) · 상 (cy, 0) · 하 (H−cy, 0)
        // (drawDockedDrop 이 buildDockedPath(..., lcx, 0f, ...) 로 부르는 값 그대로)
        return when (edge) {
            DockEdge.LEFT -> leftPathPoints(cx, cy, r, blob)
            DockEdge.RIGHT -> leftPathPoints(W - cx, cy, r, blob).map { (x, y) -> (W - x) to y }
            DockEdge.TOP -> leftPathPoints(cy, 0f, r, blob).map { (x, y) -> (cx - y) to x }
            DockEdge.BOTTOM -> leftPathPoints(H - cy, 0f, r, blob).map { (x, y) -> (cx + y) to (H - x) }
        }
    }

    @Test
    fun `all four edges dock the drop with its flat edge exactly on the canvas boundary`() {
        for (edge in DockEdge.values()) {
            val (cx, cy) = dockedCenter(edge)
            val blob = MetaballGeometry.blobForEdge(edge, cx, cy, r, W, H, 0f, 1f)
            // 도킹 기하: 필렛 0.92R · 벽 접점 높이 1.92R · 부착 90° · 0.08R 파고듦
            assertEquals("$edge rho", 0.92f * r, blob.filletRadiusPx, 0.01f)
            assertEquals("$edge h", 1.92f * r, blob.wallHalfPx, 0.01f)
            assertEquals("$edge theta", 90f, blob.attachAngleDeg, 0.01f)
            assertEquals("$edge gap", -0.08f * r, blob.gapPx, 0.01f)

            val pts = screenOutline(edge, cx, cy, blob)
            assertTrue("$edge 외곽선 점이 유한", pts.all { it.first.isFinite() && it.second.isFinite() })
            val minX = pts.minOf { it.first }
            val maxX = pts.maxOf { it.first }
            val minY = pts.minOf { it.second }
            val maxY = pts.maxOf { it.second }

            // 벽 직선 두 점(인덱스 1 = 위/왼쪽 벽 접점, size−2 = 아래/오른쪽 벽 접점)이 경계 위에 정확히 놓인다
            val pWallTop = pts[1]
            val pWallBot = pts[pts.size - 2]
            when (edge) {
                DockEdge.LEFT -> {
                    assertEquals(0f, pWallTop.first, 0.01f); assertEquals(0f, pWallBot.first, 0.01f)
                    assertEquals(0f, minX + blob.overhangPx, 0.01f) // 벽 x=0, 2px 넘침만 밖으로
                    assertEquals(cx + r, maxX, 0.01f)
                    assertEquals(1.92f * r, maxX, 0.01f)
                    assertEquals(cy - 1.92f * r, minY, 0.05f); assertEquals(cy + 1.92f * r, maxY, 0.05f)
                }
                DockEdge.RIGHT -> {
                    assertEquals(W, pWallTop.first, 0.01f); assertEquals(W, pWallBot.first, 0.01f)
                    assertEquals(W, maxX - blob.overhangPx, 0.01f)
                    assertEquals(cx - r, minX, 0.01f)
                    assertEquals(1.92f * r, W - minX, 0.01f)
                }
                DockEdge.TOP -> {
                    // 평평한 윗변(벽)이 캔버스 최상단 y = 0 에 정확히 밀착 — 허공에 뜨지 않는다
                    assertEquals(0f, pWallTop.second, 0.01f); assertEquals(0f, pWallBot.second, 0.01f)
                    assertEquals(0f, minY + blob.overhangPx, 0.01f) // 벽 y=0, 2px 넘침만 밖으로
                    // 볼록한 끝 = centerY + R = 1.92R
                    assertEquals(cy + r, maxY, 0.01f)
                    assertEquals(1.92f * r, maxY, 0.01f)
                    // 평평한 어깨는 centerX ± 1.92R, 캔버스 안
                    assertEquals(cx - 1.92f * r, minX, 0.05f); assertEquals(cx + 1.92f * r, maxX, 0.05f)
                }
                DockEdge.BOTTOM -> {
                    // 평평한 아랫변(벽)이 캔버스 최하단 y = H(= 내비게이션 바 바로 위)에 정확히 밀착
                    assertEquals(H, pWallTop.second, 0.01f); assertEquals(H, pWallBot.second, 0.01f)
                    assertEquals(H, maxY - blob.overhangPx, 0.01f)
                    // 볼록한 끝 = centerY − R = H − 1.92R
                    assertEquals(H - 1.92f * r, minY, 0.01f)
                    assertEquals(1.92f * r, H - minY, 0.01f)
                    // 평평한 어깨는 centerX ± 1.92R, 캔버스 안
                    assertEquals(cx - 1.92f * r, minX, 0.05f); assertEquals(cx + 1.92f * r, maxX, 0.05f)
                }
            }
            // 어느 방향도 캔버스 경계 밖으로 내용이 나가지 않는다(넘침은 벽 바깥 2px 뿐)
            assertTrue("$edge minX", minX >= -blob.overhangPx - 0.01f)
            assertTrue("$edge maxX", maxX <= W + blob.overhangPx + 0.01f)
            assertTrue("$edge minY", minY >= -blob.overhangPx - 0.01f)
            assertTrue("$edge maxY", maxY <= H + blob.overhangPx + 0.01f)
        }
    }

    @Test
    fun `bottom and top drop outlines are symmetric about the center and never clip`() {
        for (edge in listOf(DockEdge.TOP, DockEdge.BOTTOM)) {
            val (cx, cy) = dockedCenter(edge)
            val blob = MetaballGeometry.blobForEdge(edge, cx, cy, r, W, H, 0f, 1f)
            val pts = screenOutline(edge, cx, cy, blob)
            // 좌우 대칭: 각 점의 거울상(2·cx − x, y)이 외곽선 위(가장 가까운 점 ≤ 0.05px)에 있다
            var worst = 0f
            for ((x, y) in pts) {
                val mx = 2f * cx - x
                var best = Float.MAX_VALUE
                for ((qx, qy) in pts) {
                    val d = hypot((qx - mx).toDouble(), (qy - y).toDouble()).toFloat()
                    if (d < best) best = d
                }
                if (best > worst) worst = best
            }
            assertTrue("$edge 대칭 오차 $worst", worst < 0.05f)
            // 중심 x 기준 좌우 폭이 같다
            assertEquals(cx - pts.minOf { it.first }, pts.maxOf { it.first } - cx, 0.01f)
            // 경로 점 수(위 벽 접점 + 필렛 + 원호 + 필렛 + 아래 벽) — 비어 있지 않고 유한
            assertTrue(pts.size > 100)
        }
    }

    @Test
    fun `top and bottom pulse icon sits upright inside the bulb and never leaves the canvas`() {
        val stroke = r * 0.095f
        val iconHalfW = 0.48f * r + stroke / 2f
        val iconHalfH = 0.38f * r + stroke / 2f
        val iconCorner = hypot(iconHalfW.toDouble(), iconHalfH.toDouble()).toFloat()
        for (edge in listOf(DockEdge.TOP, DockEdge.BOTTOM)) {
            val (cx, cy) = dockedCenter(edge)
            val blob = MetaballGeometry.blobForEdge(edge, cx, cy, r, W, H, 0f, 1f)
            // drawDockedDrop: inset = 0.06R × θ/90° × (1−p), TOP 은 +inset, BOTTOM 은 −inset (화면 좌표 기준)
            val inset = 0.06f * r * (blob.attachAngleDeg / 90f).coerceIn(0f, 1f)
            val iconCy = if (edge == DockEdge.TOP) cy + inset else cy - inset
            // 아이콘 중심은 벌브 원(중심 cy, 반지름 R) 안에 충분히 들어간다(네 귀퉁이까지)
            val dist = abs(iconCy - cy)
            assertTrue("$edge 아이콘 거리 $dist", dist + iconCorner <= r)
            // 아이콘 박스가 캔버스 안
            val top = iconCy - iconHalfH
            val bottom = iconCy + iconHalfH
            assertTrue("$edge icon top $top", top >= 0f)
            assertTrue("$edge icon bottom $bottom", bottom <= H)
            // 화면 기준 똑바로(수평) — 아이콘은 가로가 세로보다 넓다(x/y 축이 바뀌지 않는다)
            assertTrue(iconHalfW > iconHalfH)
        }
        // 소스에서 TOP/BOTTOM 펄스는 회전 프레임 복원 뒤 화면 좌표로 그린다
        val code = codeOnly(view)
        val drop = code.substring(code.indexOf("private fun drawDockedDrop("), code.indexOf("private fun buildDockedPath("))
        assertTrue(drop.contains("drawPulseScreen(canvas, r, dropAlpha, centerX, centerY + inset)"))
        assertTrue(drop.contains("drawPulseScreen(canvas, r, dropAlpha, centerX, centerY - inset)"))
        assertTrue(code.contains("private fun drawPulseScreen("))
    }

    @Test
    fun `docking bounds use the canvas frame edges with no status bar or nav bar gap`() {
        val bounds = DockEdgeGeometry.bounds(r, W, H, density = 3f, sideTopMarginPx = 168f, sideBottomMarginPx = 288f)
        assertEquals(0.92f * r, bounds.minCenterY, 0.01f) // 상단 벽 = 캔버스 y 0
        assertEquals(H - 0.92f * r, bounds.maxCenterY, 0.01f) // 하단 벽 = 캔버스 y H
        // 상·하 착지: 물방울 평평한 면이 정확히 0 / H 에 닿는다
        val top = DockEdgeGeometry.predictLanding(bounds, 540f, 60f, 0f, 0f)
        assertEquals(DockEdge.TOP, top.edge)
        assertEquals(0f, top.centerY - 0.92f * r, 0.01f)
        val bottom = DockEdgeGeometry.predictLanding(bounds, 540f, H - 60f, 0f, 0f)
        assertEquals(DockEdge.BOTTOM, bottom.edge)
        assertEquals(H, bottom.centerY + 0.92f * r, 0.01f)
        // 창 좌상단: 상단은 0.08R 정도만 캔버스 위로, 하단은 0.08R 정도만 아래로(기존 좌우 도킹과 같은 파고듦)
        assertEquals(-bounds.insetPx, top.windowY, 0.01f)
        assertEquals(H - 2f * r + bounds.insetPx, bottom.windowY, 0.01f)
    }

    // ── ② 손맛 튜닝 ────────────────────────────────────────────────

    @Test
    fun `hand feel tuning constants are applied`() {
        // v1.5.3 황금 밸런스: 임계 300dp/s · 비행 0.13~0.30초 · 2.0R · low-pass 28/17/18/22 · DRAG_SPAN 2.0
        assertEquals(300f, DockEdgeGeometry.FLING_THRESHOLD_DP_S, 1e-6f)
        assertEquals(0.13f, DockEdgeGeometry.MIN_FLIGHT_SECONDS, 1e-6f)
        assertEquals(0.30f, DockEdgeGeometry.MAX_FLIGHT_SECONDS, 1e-6f)
        assertEquals(2.0f, MetaballGeometry.BRIDGE_SNAP_FACTOR, 1e-6f)
        assertEquals(28f, SpiderOffsetGeometry.SMOOTH_RATE, 1e-6f)
        assertEquals(17f, SpiderOffsetGeometry.DIR_SMOOTH_RATE, 1e-6f)
        assertEquals(18f, SpiderWebGeometry.ROTATION_RATE, 1e-6f)
        assertEquals(2.0f, SpiderWebGeometry.DRAG_SPAN_FACTOR, 1e-6f)
        // 한 프레임(16ms)에 손가락 오프셋이 3분의 1 넘게 따라붙는다(28/s → 36%) — 부드럽되 늦지 않는다
        val one = SpiderOffsetGeometry.smooth(0f, 100f, 0.016f, SpiderOffsetGeometry.SMOOTH_RATE)
        assertTrue("오프셋 1프레임 추종률 ${one / 100f}", one > 30f)
        // 한 프레임에 다 따라가지도 않는다(부드러움 유지)
        assertTrue(one < 100f)
        // 회전도 한 프레임에 1/4 넘게 따라간다(18/s → 25%)
        val rot = SpiderWebGeometry.smoothRotationDeg(0f, 90f, 0.016f)
        assertTrue("회전 1프레임 ${rot}", rot > 18f && rot < 90f)
        // flightDuration 범위
        assertEquals(0.30f, DockEdgeGeometry.flightDuration(3000f, 100f), 1e-4f)
        assertEquals(0.13f, DockEdgeGeometry.flightDuration(50f, 9000f), 1e-4f)
        assertTrue(DockEdgeGeometry.flightDuration(600f, 4000f) in 0.13f..0.30f)
    }

    @Test
    fun `release velocity tracker rescues a throw from a brief hesitation before lifting`() {
        val thresholdPx = 300f * 3f // 900px/s @ 밀도 3
        val t = ReleaseVelocityTracker()
        // 1) 오른쪽 위로 빠르게 끌다가(1875px/s, 16ms 간격) 마지막 48ms 멈칫하고 손을 뗀다
        t.reset(100f, 1000f, 0L)
        for (i in 1..18) t.add(100f + 24f * i, 1000f - 18f * i, 16L * i)
        val lastX = 100f + 24f * 18
        val lastY = 1000f - 18f * 18
        t.add(lastX, lastY, 336L) // ACTION_UP: 48ms 멈칫 뒤 같은 자리에서 뗌
        // VelocityTracker 가 멈칫 때문에 거의 0 으로 죽었다고 가정
        val res = t.resolve(12f, -4f, 336L, thresholdPx)
        val sp = hypot(res[0].toDouble(), res[1].toDouble()).toFloat()
        assertTrue("구제된 속도 $sp ≥ 임계", sp >= thresholdPx)
        assertTrue("오른쪽 위 방향 유지: ${res[0]}, ${res[1]}", res[0] > 0f && res[1] < 0f)
        // 방향 비율은 원래 이동(24 : −18 = 4 : −3)과 같아야 한다
        assertEquals(-18f / 24f, res[1] / res[0], 0.05f)

        // 2) 일관된 속도(전체 구간 16ms 간격, 1000px/s)라면 vt 와 recent 가 같은 방향
        val u = ReleaseVelocityTracker()
        u.reset(0f, 500f, 0L)
        for (i in 1..10) u.add(16f * i, 500f - 9f * i, 16L * i)
        val spd = u.resolve(1000f, -562.5f, 160L, thresholdPx)
        assertTrue(spd[0] > 0f && spd[1] < 0f)

        // 3) 빠르게 끌다가 200ms 넘게 완전히 멈춰서 놓으면 던지기가 아니다(vt 그대로 → nearestEdge)
        val v = ReleaseVelocityTracker()
        v.reset(0f, 500f, 0L)
        for (i in 1..10) v.add(20f * i, 500f, 16L * i)
        v.add(200f, 500f, 400L) // 240ms 정지 후 UP
        val calm = v.resolve(10f, 0f, 400L, thresholdPx)
        assertEquals(10f, calm[0], 1e-3f)
        assertEquals(0f, calm[1], 1e-3f)

        // 4) 표본 1개뿐이면 최근·피크 모두 0
        val one = ReleaseVelocityTracker()
        one.reset(5f, 5f, 0L)
        assertEquals(0f, one.recentVelocity(0L)[0], 0f)
        assertEquals(0f, one.peakVelocity(0L)[1], 0f)
        assertEquals(1, one.sampleCount)

        // 5) 상한 속도(maxSpeedPx)로 자른다
        val clamp = t.resolve(9000f, -9000f, 336L, thresholdPx, maxSpeedPx = 3000f)
        assertEquals(3000f, hypot(clamp[0].toDouble(), clamp[1].toDouble()).toFloat(), 1f)
    }

    // ── ③ 소스 계약 ────────────────────────────────────────────────

    @Test
    fun `version is 1 point 5 point 3 with version code 11`() {
        val g = gradle
        assertTrue(g.contains("versionCode = 11"))
        assertTrue(g.contains("versionName = \"1.5.3\""))
    }

    @Test
    fun `view draws top and bottom walls on the canvas edge with an upright pulse icon`() {
        val v = codeOnly(view)
        assertFalse("v1.5.1: 상태바/내비 인셋을 도킹 벽에 더하지 않는다", v.contains("topSafePx") || v.contains("bottomSafePx"))
        assertTrue(v.contains("MetaballGeometry.blobForEdge(edge, centerX, centerY, r, w, h, stretch, fillet)"))
        assertTrue(v.contains("var onOverlaySizeChanged: ((Int, Int) -> Unit)? = null"))
        assertTrue(v.contains("override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int)"))
        val drop = v.substring(v.indexOf("private fun drawDockedDrop("), v.indexOf("private fun buildDockedPath("))
        assertTrue(drop.contains("canvas.translate(centerX, wallY)"))
        assertTrue("상단 벽 = 캔버스 최상단", drop.contains("val wallY = 0f"))
        assertTrue("하단 벽 = 캔버스 최하단", drop.contains("val wallY = h"))
        assertTrue("상단 lcx = 중심 거리", drop.contains("val lcx = centerY - wallY"))
        assertTrue("하단 lcx = 벽 − 중심", drop.contains("val lcx = wallY - centerY"))
        assertTrue(drop.contains("canvas.rotate(90f)"))
        assertTrue(drop.contains("canvas.rotate(-90f)"))
        assertTrue("상·하 펄스는 회전 프레임 밖에서 화면 기준 똑바로", drop.contains("drawPulseScreen(canvas, r, dropAlpha, centerX, centerY + inset)"))
        assertTrue(drop.contains("drawPulseScreen(canvas, r, dropAlpha, centerX, centerY - inset)"))
        assertTrue(v.contains("private fun dockIconInsetPx(r: Float, blob: DockBlob?): Float"))
    }

    @Test
    fun `service computes docking in the overlay canvas frame and plays a crisp landing tick`() {
        val s = codeOnly(service)
        assertFalse("v1.5.0 상태바/내비 기준선 제거", s.contains("private fun topSafePx(): Int") || s.contains("private fun bottomSafePx(): Int"))
        assertTrue(s.contains("private fun computeFrameSize(): Pair<Int, Int>"))
        assertTrue(s.contains("private fun frameSize(): Pair<Int, Int>"))
        val db = s.substring(s.indexOf("private fun dockBounds(radiusPx: Float): DockBounds"), s.indexOf("private fun webAnchorForEdge("))
        assertTrue(db.contains("val (fw, fh) = frameSize()"))
        assertTrue(db.contains("screenW = fw.toFloat()"))
        assertTrue(db.contains("screenH = fh.toFloat()"))
        assertFalse("화면 전체 크기(screenSize)로 도킹 경계를 만들지 않는다", db.contains("screenSize()"))
        assertTrue(s.contains("private fun onOverlaySizeChanged(w: Int, h: Int)"))
        assertTrue(s.contains("v.onOverlaySizeChanged = { w, h -> onOverlaySizeChanged(w, h) }"))
        // 상·하 벽 앵커는 캔버스 경계(0 / h)
        val anchor = s.substring(s.indexOf("private fun webAnchorForEdge("), s.indexOf("private fun snapBubbleToEdge("))
        assertTrue(anchor.contains("DockEdge.TOP -> cx to 0f"))
        assertTrue(anchor.contains("DockEdge.BOTTOM -> cx to h"))
        // 속도: 상한 있는 computeCurrentVelocity + 최근 100ms 보정
        assertTrue(s.contains("tr.computeCurrentVelocity(1000, maxVel)"))
        assertTrue(s.contains("releaseMotion.resolve("))
        assertTrue(s.contains("releaseMotion.reset(e.rawX, e.rawY, e.eventTime)"))
        assertTrue(s.contains("releaseMotion.add(e.rawX, e.rawY, e.eventTime)"))
        // 착지 햅틱: 가볍고 똑똑한 1틱
        assertTrue(s.contains("private fun vibrateLand()"))
        val snap = s.substring(s.indexOf("private fun stepWallSnap("), s.indexOf("private fun finishWallSnap("))
        assertTrue("착지 순간 vibrateLand()", snap.contains("vibrateLand()"))
        assertFalse("착지에 25ms vibrateLight 를 쓰지 않는다", snap.contains("vibrateLight()"))
        assertTrue(s.contains("VibrationEffect.createOneShot(14, 140)"))
    }

    @Test
    fun `core geometry source keeps the v1 point 5 point 3 constants`() {
        val e = codeOnly(edgeGeo)
        assertTrue(e.contains("const val FLING_THRESHOLD_DP_S = 300f"))
        assertTrue(e.contains("const val MIN_FLIGHT_SECONDS = 0.13f"))
        assertTrue(e.contains("const val MAX_FLIGHT_SECONDS = 0.30f"))
        assertTrue(e.contains("fun releaseVelocity("))
        assertTrue(e.contains("fun predictRelease("))
        val m = codeOnly(metaball)
        assertTrue(m.contains("const val BRIDGE_SNAP_FACTOR = 2.0f"))
        assertTrue(m.contains("DockEdge.TOP -> centerY"))
        assertTrue(m.contains("DockEdge.BOTTOM -> screenH - centerY"))
        val sp = codeOnly(spider)
        assertTrue(sp.contains("const val SMOOTH_RATE = 28f"))
        assertTrue(sp.contains("const val DIR_SMOOTH_RATE = 17f"))
        assertTrue(sp.contains("const val ROTATION_RATE = 18f"))
        assertTrue(sp.contains("const val RETURN_RATE = 22f"))
        assertTrue(sp.contains("const val DRAG_SPAN_FACTOR = 2.0f"))
        val rv = codeOnly(source("src/main/java/com/dogyeom/yeoboseyo/core/ReleaseVelocity.kt"))
        assertTrue(rv.contains("const val RECENT_WINDOW_MS = 70L"))
        assertTrue(rv.contains("const val PEAK_WINDOW_MS = 80L"))
        assertTrue(rv.contains("const val STILL_PAUSE_MS = 110L"))
    }

    @Suppress("unused")
    private fun unused(b: DockBlob, w: DockWall, s: Float = sqrt(4f)) = b.wall == w && s > 0f
}
