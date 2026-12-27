package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.BubbleGeometry
import com.dogyeom.yeoboseyo.core.DockWall
import com.dogyeom.yeoboseyo.core.SquashStretch
import com.dogyeom.yeoboseyo.core.SpringValue
import com.dogyeom.yeoboseyo.core.WallSnapMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** v1.2.0 버블 물리 — 스프링·스쿼시/스트레치·벽 스냅 스프링 테스트. */
class BubblePhysicsTest {

    private val frame = 1f / 60f

    @Test
    fun `spring starts at displacement and decays toward zero`() {
        val s = SpringValue(value = 100f, velocity = 0f, stiffness = 400f, damping = 24f)
        repeat(120) { s.step(frame) } // 2초
        assertTrue("value=${s.value} vel=${s.velocity}", abs(s.value) < 1f)
        assertTrue(abs(s.velocity) < 10f)
        assertTrue(s.isSettled(1f, 10f))
    }

    @Test
    fun `underdamped spring overshoots and wobbles across the target`() {
        val s = SpringValue(value = 100f, velocity = 0f, stiffness = 400f, damping = 14f)
        var signChanges = 0
        var prev = s.value
        var minAfterCross = Float.MAX_VALUE
        repeat(180) {
            val v = s.step(frame)
            if (prev > 0f && v <= 0f || prev < 0f && v >= 0f) signChanges++
            if (v < minAfterCross) minAfterCross = v
            prev = v
        }
        // 목표를 넘나들며 찰랑인다(최소 두 번 부호가 바뀜)
        assertTrue("signChanges=$signChanges", signChanges >= 2)
        assertTrue("min=$minAfterCross", minAfterCross < -5f)
    }

    @Test
    fun `spring is stable for large time steps and ignores zero dt`() {
        val s = SpringValue(value = 50f, velocity = 0f, stiffness = 520f, damping = 30f)
        assertEquals(50f, s.step(0f), 0.0001f)
        repeat(40) { s.step(0.05f) } // 최대 서브스텝(50ms) 반복 — 발산하지 않는다
        assertTrue(s.value.isFinite() && s.velocity.isFinite())
        assertTrue(abs(s.value) < 5f)
        assertTrue(s.isSettled(5f, 200f))
    }

    @Test
    fun `squash impact flattens horizontally and stretches vertically then relaxes`() {
        val squash = SquashStretch()
        assertEquals(1f, squash.scaleX, 0.0001f)
        assertEquals(1f, squash.scaleY, 0.0001f)

        val amount = squash.impact(5200f)
        assertEquals(SquashStretch.MAX_AMOUNT, amount, 0.0001f)
        assertTrue(squash.scaleX < 1f)
        assertTrue(squash.scaleY > 1f)
        // 가로로 눌린 만큼 세로로 늘어난다
        assertEquals(1f - amount, squash.scaleX, 0.0005f)
        assertEquals(1f + amount * SquashStretch.STRETCH_RATIO, squash.scaleY, 0.0005f)

        var maxScaleX = squash.scaleX
        var sawOvershoot = false
        repeat(240) {
            squash.step(frame)
            if (squash.scaleX > 1.01f) sawOvershoot = true
            if (squash.scaleX > maxScaleX) maxScaleX = squash.scaleX
        }
        // 찰랑임: 눌렸던 몸이 제자리를 넘어 살짝 늘어났다가 돌아온다
        assertTrue("overshoot=$sawOvershoot maxScaleX=$maxScaleX", sawOvershoot)
        assertTrue(squash.isSettled)
        assertEquals(1f, squash.scaleX, 0.01f)
        assertEquals(1f, squash.scaleY, 0.01f)
    }

    @Test
    fun `squash impact is clamped to a subtle minimum and maximum`() {
        val soft = SquashStretch().impact(0f)
        assertEquals(SquashStretch.MIN_IMPACT, soft, 0.0001f)
        val hard = SquashStretch().impact(999999f)
        assertEquals(SquashStretch.MAX_AMOUNT, hard, 0.0001f)
        val mid = SquashStretch().impact(1000f)
        assertTrue(mid > SquashStretch.MIN_IMPACT && mid < SquashStretch.MAX_AMOUNT)
    }

    @Test
    fun `snap back stretches horizontally when the liquid bridge snaps`() {
        val squash = SquashStretch()
        squash.snapBack(0.16f)
        // 끊어질 때는 가로로 늘어난(scaleX > 1) 모양에서 원형으로 되돌아온다
        assertTrue(squash.scaleX > 1.05f)
        assertTrue(squash.scaleY < 1f)
        repeat(240) { squash.step(frame) }
        assertTrue(squash.isSettled)
        assertEquals(1f, squash.scaleX, 0.01f)
        assertEquals(1f, squash.scaleY, 0.01f)
        // 보정 범위
        val tiny = SquashStretch().also { it.snapBack(0f) }
        assertTrue(tiny.scaleX > 1f)
        val big = SquashStretch().also { it.snapBack(9f) }
        assertEquals(1.25f, big.scaleX, 0.001f)
    }

    @Test
    fun `wall snap spring lands at the wall once and reports impact speed`() {
        val motion = WallSnapMotion()
        motion.start(fromX = 500f, fromY = 900f, velocityX = 1800f, velocityY = 0f, targetX = 994, targetY = 820, wall = DockWall.RIGHT)
        assertTrue(motion.active)
        assertFalse(motion.landed)

        var impact: Float? = null
        var impactCount = 0
        var frames = 0
        while (motion.active && frames < 600) {
            val got = motion.step(frame, size = 88)
            if (got != null) {
                impactCount++
                impact = got
            }
            frames++
        }
        assertEquals(1, impactCount)
        assertNotNull(impact)
        assertTrue("impact=$impact", impact!! >= WallSnapMotion.MIN_IMPACT_SPEED)
        assertTrue(motion.landed)
        assertFalse(motion.active)
        // 1초 안에 벽에 정착한다
        assertTrue("frames=$frames", frames < 60 * 2)
        assertEquals(994f, motion.currentX, 1.5f)
        assertEquals(820f, motion.currentY, 1.5f)
        assertEquals(DockWall.RIGHT, motion.wall)
        // 정착 후에는 더 이상 착지 이벤트가 없다
        assertNull(motion.step(frame, size = 88))
    }

    @Test
    fun `wall snap flung to the opposite wall reaches the left edge`() {
        val motion = WallSnapMotion()
        val targetX = BubbleGeometry.snapToWall(
            x = 800, y = 600, size = 88, screenW = 1080, screenH = 2400,
            edgeMargin = 26, topMargin = 145, bottomReserved = 250,
            wall = DockWall.LEFT
        )
        assertEquals(26, targetX.first)
        motion.start(fromX = 800f, fromY = 600f, velocityX = -3500f, velocityY = 0f, targetX = targetX.first, targetY = targetX.second, wall = DockWall.LEFT)
        var frames = 0
        while (motion.active && frames < 600) {
            motion.step(frame, size = 88)
            frames++
        }
        assertFalse(motion.active)
        assertTrue(motion.landed)
        assertEquals(26f, motion.currentX, 1.5f)
    }

    @Test
    fun `snap to wall picks the exact edge position and clamps vertically`() {
        val right = BubbleGeometry.snapToWall(500, 30, 88, 1080, 2400, 26, 145, 250, DockWall.RIGHT)
        assertEquals(1080 - 88 - 26, right.first)
        assertEquals(145, right.second)
        val left = BubbleGeometry.snapToWall(500, 2390, 88, 1080, 2400, 26, 145, 250, DockWall.LEFT)
        assertEquals(26, left.first)
        assertEquals(2400 - 88 - 250, left.second)
        // 기존 snap() 과 같은 가로 결과(가까운 벽 기준)
        assertEquals(BubbleGeometry.snap(500, 600, 88, 1080, 2400, 26, 145, 250), BubbleGeometry.snapToWall(500, 600, 88, 1080, 2400, 26, 145, 250, DockWall.RIGHT))
        assertEquals(BubbleGeometry.snap(400, 600, 88, 1080, 2400, 26, 145, 250), BubbleGeometry.snapToWall(400, 600, 88, 1080, 2400, 26, 145, 250, DockWall.LEFT))
    }

    @Test
    fun `gentle release already at the wall lands without a squash impact`() {
        val motion = WallSnapMotion()
        motion.start(fromX = 966f, fromY = 600f, velocityX = 120f, velocityY = 0f, targetX = 966, targetY = 600, wall = DockWall.RIGHT)
        var impactCount = 0
        var frames = 0
        while (motion.active && frames < 600) {
            if (motion.step(frame, size = 88) != null) impactCount++
            frames++
        }
        assertTrue(motion.landed)
        assertFalse(motion.active)
        assertEquals(0, impactCount)
        assertEquals(966f, motion.currentX, 0.5f)
    }

    @Test
    fun `release with slow velocity snaps to the nearer wall`() {
        assertEquals(DockWall.LEFT, BubbleGeometry.targetWallForRelease(centerX = 200f, velocityX = 300f, screenW = 1080))
        assertEquals(DockWall.RIGHT, BubbleGeometry.targetWallForRelease(centerX = 880f, velocityX = -300f, screenW = 1080))
        assertEquals(DockWall.RIGHT, BubbleGeometry.targetWallForRelease(centerX = 880f, velocityX = 1400f, screenW = 1080))
        assertEquals(DockWall.LEFT, BubbleGeometry.targetWallForRelease(centerX = 200f, velocityX = -1400f, screenW = 1080))
    }
}
