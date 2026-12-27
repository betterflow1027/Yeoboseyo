package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.BubbleGeometry
import com.dogyeom.yeoboseyo.core.DockWall
import com.dogyeom.yeoboseyo.core.MetaballGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.2.0 쫀득한 메타볼 — 도킹 필렛/액체 다리 끊김 임계값 순수 기하 테스트. */
class MetaballGeometryTest {

    private val screenW = 1080f
    private val edgeMargin = 26f // 10dp @ 2.6x
    private val radius = 44f // 56dp 버블 60% = 33.6dp 지름 → 반지름 16.8dp @ 2.6x

    @Test
    fun `wall is chosen by which half the bubble center is in`() {
        assertEquals(DockWall.LEFT, MetaballGeometry.wallFor(100f, screenW))
        assertEquals(DockWall.LEFT, MetaballGeometry.wallFor(539f, screenW))
        assertEquals(DockWall.RIGHT, MetaballGeometry.wallFor(541f, screenW))
        assertEquals(DockWall.RIGHT, MetaballGeometry.wallFor(1000f, screenW))
    }

    @Test
    fun `docked bubble has gap equal to edge margin on either wall`() {
        val rightCx = screenW - edgeMargin - radius
        val leftCx = edgeMargin + radius
        assertEquals(edgeMargin, MetaballGeometry.gapToWall(rightCx, radius, DockWall.RIGHT, screenW), 0.001f)
        assertEquals(edgeMargin, MetaballGeometry.gapToWall(leftCx, radius, DockWall.LEFT, screenW), 0.001f)
    }

    @Test
    fun `bridge snaps off just past 2 point 4 times the bubble radius`() {
        val threshold = MetaballGeometry.snapThresholdGap(radius)
        assertEquals(radius * 2.4f, threshold, 0.001f)
        assertEquals(MetaballGeometry.BRIDGE_SNAP_FACTOR, 2.4f, 0.0001f)
        assertFalse(MetaballGeometry.shouldSnapOff(threshold - 0.01f, radius))
        assertFalse(MetaballGeometry.shouldSnapOff(threshold, radius))
        assertTrue(MetaballGeometry.shouldSnapOff(threshold + 0.01f, radius))
        // 기본 버블(반지름 44px): 끊김 간격 ≈ 105.6px (약 40dp) — 화면 폭의 약 10%를 끌면 끊어진다
        assertEquals(105.6f, threshold, 0.01f)
    }

    @Test
    fun `stretch progress runs from 0 at dock gap to 1 at snap threshold`() {
        val limit = MetaballGeometry.snapThresholdGap(radius)
        assertEquals(0f, MetaballGeometry.stretchProgress(edgeMargin, edgeMargin, radius), 0.0001f)
        assertEquals(0f, MetaballGeometry.stretchProgress(edgeMargin - 5f, edgeMargin, radius), 0.0001f)
        assertEquals(1f, MetaballGeometry.stretchProgress(limit, edgeMargin, radius), 0.0001f)
        assertEquals(1f, MetaballGeometry.stretchProgress(limit * 2f, edgeMargin, radius), 0.0001f)
        val mid = (edgeMargin + limit) / 2f
        assertEquals(0.5f, MetaballGeometry.stretchProgress(mid, edgeMargin, radius), 0.0001f)
        // 단조 증가
        var prev = -1f
        for (i in 0..20) {
            val gap = edgeMargin + (limit - edgeMargin) * i / 20f
            val p = MetaballGeometry.stretchProgress(gap, edgeMargin, radius)
            assertTrue("gap=$gap p=$p", p >= prev)
            prev = p
        }
    }

    @Test
    fun `docked blob melts into the wall with wide neck and wide attach angle`() {
        val docked = MetaballGeometry.blob(screenW - edgeMargin - radius, radius, screenW, DockWall.RIGHT, 0f)
        assertEquals(MetaballGeometry.DOCK_ATTACH_DEG, docked.attachAngleDeg, 0.001f)
        assertEquals(radius * MetaballGeometry.DOCK_NECK_FACTOR, docked.neckHalfPx, 0.001f)
        assertEquals(0f, docked.stretch, 0.0001f)
        assertEquals(1f, docked.fillet, 0.0001f)
        // 벽 바깥으로 2px 넘쳐 그려 화면 가장자리 틈을 막는다
        assertEquals(MetaballGeometry.OVERHANG_PX, docked.overhangPx, 0.001f)
        // 도킹 필렛은 버블 반지름의 약 절반 이상 높이로 벽과 이어진다
        assertTrue(docked.neckHalfPx > radius * 0.5f)
        // 필렛은 오목하게 휘도록 제어점이 벽에서 안쪽으로 들어온다
        assertTrue(docked.ctrlWallInsetPx > 0f)
        assertTrue(docked.ctrlBackPx > 0f)
    }

    @Test
    fun `stretched blob narrows its neck and gathers the attach point toward the wall side`() {
        val cx = 300f
        val p0 = MetaballGeometry.blob(cx, radius, screenW, DockWall.RIGHT, 0f)
        val pMid = MetaballGeometry.blob(cx, radius, screenW, DockWall.RIGHT, 0.5f)
        val p1 = MetaballGeometry.blob(cx, radius, screenW, DockWall.RIGHT, 1f)

        assertTrue(pMid.neckHalfPx < p0.neckHalfPx && p1.neckHalfPx < pMid.neckHalfPx)
        assertEquals(radius * MetaballGeometry.STRETCH_NECK_FACTOR, p1.neckHalfPx, 0.001f)
        // 부착 각도: 58° → 30° (원의 벽 쪽으로 모임)
        assertTrue(pMid.attachAngleDeg < p0.attachAngleDeg && p1.attachAngleDeg < pMid.attachAngleDeg)
        assertEquals(MetaballGeometry.STRETCH_ATTACH_DEG, p1.attachAngleDeg, 0.001f)
        // 두 번째 제어점은 늘어날수록 접선 방향으로 더 물러나 다리가 길게 뻗는다
        assertTrue(pMid.ctrlBackPx > p0.ctrlBackPx && p1.ctrlBackPx > pMid.ctrlBackPx)
        // 목은 항상 버블 중심을 기준으로 위아래 대칭
        val cy = 500f
        assertEquals(cy - p1.neckHalfPx, MetaballGeometry.neckTopY(cy, p1), 0.001f)
        assertEquals(cy + p1.neckHalfPx, MetaballGeometry.neckBottomY(cy, p1), 0.001f)
        // 늘어날수록 다리 부착점이 벽 높이(중심 y)에 가까워진다(가늘게 모임)
        assertTrue(
            kotlin.math.abs(MetaballGeometry.attachTopY(cy, radius, p1) - cy) <
                kotlin.math.abs(MetaballGeometry.attachTopY(cy, radius, p0) - cy)
        )
    }

    @Test
    fun `fillet amount scales the neck and zero fillet closes the liquid join`() {
        val half = MetaballGeometry.blob(300f, radius, screenW, DockWall.RIGHT, 0f, fillet = 0.5f)
        val full = MetaballGeometry.blob(300f, radius, screenW, DockWall.RIGHT, 0f, fillet = 1f)
        assertEquals(full.neckHalfPx * 0.5f, half.neckHalfPx, 0.001f)
        val zero = MetaballGeometry.blob(300f, radius, screenW, DockWall.RIGHT, 0f, fillet = 0f)
        assertEquals(0f, zero.neckHalfPx, 0.001f)
        // 필렛 정도는 0~1 로 보정된다
        assertEquals(1f, MetaballGeometry.blob(300f, radius, screenW, DockWall.RIGHT, 5f, fillet = 9f).fillet, 0.0001f)
        assertEquals(0f, MetaballGeometry.blob(300f, radius, screenW, DockWall.RIGHT, -3f, fillet = -1f).stretch, 0.0001f)
    }

    @Test
    fun `blob for gap matches blob for stretch progress on both walls`() {
        val limit = MetaballGeometry.snapThresholdGap(radius)
        val gap = edgeMargin + (limit - edgeMargin) * 0.6f
        val p = MetaballGeometry.stretchProgress(gap, edgeMargin, radius)
        for (wall in DockWall.values()) {
            val cx = if (wall == DockWall.LEFT) 300f else 700f
            val a = MetaballGeometry.blobForGap(cx, radius, screenW, wall, gap, edgeMargin)
            val b = MetaballGeometry.blob(cx, radius, screenW, wall, p)
            assertEquals(b, a)
            assertEquals(wall, a.wall)
        }
    }

    @Test
    fun `small and large bubble sizes keep a positive stretch range`() {
        for (r in listOf(30f, 44f, 60f, 88f)) {
            val limit = MetaballGeometry.snapThresholdGap(r)
            assertTrue("r=$r", limit > edgeMargin)
            assertEquals(0f, MetaballGeometry.stretchProgress(edgeMargin, edgeMargin, r), 0.0001f)
            assertEquals(1f, MetaballGeometry.stretchProgress(limit, edgeMargin, r), 0.0001f)
        }
    }

    @Test
    fun `release target wall follows fling velocity or nearest wall`() {
        // 던진 속도가 기준(700px/s) 이상이면 속도 방향 벽(반대편 벽 스냅)
        assertEquals(DockWall.RIGHT, BubbleGeometry.targetWallForRelease(700f, 900f, 1080))
        assertEquals(DockWall.LEFT, BubbleGeometry.targetWallForRelease(300f, -1200f, 1080))
        // 느리게 놓으면 가까운 벽
        assertEquals(DockWall.LEFT, BubbleGeometry.targetWallForRelease(300f, 120f, 1080))
        assertEquals(DockWall.RIGHT, BubbleGeometry.targetWallForRelease(800f, -200f, 1080))
    }
}
