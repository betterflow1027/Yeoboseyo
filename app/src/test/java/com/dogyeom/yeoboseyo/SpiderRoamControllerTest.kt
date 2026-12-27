package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.RoamBoard
import com.dogyeom.yeoboseyo.core.RoamPhase
import com.dogyeom.yeoboseyo.core.SafeRect
import com.dogyeom.yeoboseyo.core.SpiderRoamController
import com.dogyeom.yeoboseyo.core.SpiderRoamSpec
import com.dogyeom.yeoboseyo.core.SpiderWebGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.random.Random

/**
 * v1.5.0 혼자 산책 모드(멍때리기 펫) — 자율 산책 상태 머신 테스트.
 *  - 시작하면 교차점 안전 영역에 먹잇감 3~4마리, 가장 가까운 먹잇감으로 45~65dp/s 로 걷는다
 *  - 톡 잡아먹고(팝업) 1.2~2.5초 쉬었다가 다음 먹잇감으로 이동, 잡은 만큼 보충
 *  - 안전 영역 유지 · pause/resume · stop
 */
class SpiderRoamControllerTest {

    private val density = 3f
    private val sw = 1080f
    private val sh = 2340f
    private val frame = 1f / 60f

    private fun board(): RoamBoard {
        val anchorX = sw
        val anchorY = 1170f
        val center = SpiderWebGeometry.webCenter(anchorX, anchorY, sw, sh)
        val coverR = SpiderWebGeometry.coverRadius(center[0], center[1], sw, sh)
        val safe = SafeRect(
            SpiderRoamSpec.SAFE_LEFT_DP * density,
            SpiderRoamSpec.SAFE_TOP_DP * density,
            sw - SpiderRoamSpec.SAFE_RIGHT_DP * density,
            sh - SpiderRoamSpec.SAFE_BOTTOM_DP * density
        )
        return RoamBoard(
            center[0], center[1], coverR,
            SpiderWebGeometry.radialAngles360(),
            SpiderWebGeometry.ringFractions(),
            safe, density
        )
    }

    @Test
    fun `start spawns three or four prey inside the safe rect and begins walking`() {
        val c = SpiderRoamController(Random(42))
        assertTrue(c.start(board(), 540f, 1170f))
        assertTrue(c.running)
        assertFalse(c.paused)
        assertTrue("prey=${c.prey.size}", c.prey.size in SpiderRoamSpec.PREY_MIN..SpiderRoamSpec.PREY_MAX)
        assertEquals(SpiderRoamSpec.PREY_MIN, 3)
        assertEquals(SpiderRoamSpec.PREY_MAX, 4)
        val b = board()
        for (p in c.prey) {
            assertTrue("prey (${p.x},${p.y})", b.safe.contains(p.x, p.y))
        }
        assertEquals(RoamPhase.WALKING, c.phase)
        val target = c.targetPrey()
        assertNotNull(target)
        // 목표는 가장 가까운 먹잇감
        assertEquals(c.nearestPreyId(), target!!.id)
        assertTrue(c.legSpeedDpPerSec in SpiderRoamSpec.SPEED_MIN_DP_S..SpiderRoamSpec.SPEED_MAX_DP_S)
        // 산책 웹 알파는 요구 범위 0.45~0.55
        assertTrue(SpiderRoamSpec.WEB_ALPHA in 0.45f..0.55f)
        assertEquals(0.50f, SpiderRoamSpec.WEB_ALPHA, 1e-6f)
    }

    @Test
    fun `walks toward the target at 45 to 65 dp per second and catches it with a popup`() {
        val c = SpiderRoamController(Random(7))
        val b = board()
        c.start(b, 540f, 1170f)
        var caught = false
        var frames = 0
        var prevDist = hypot(c.targetPrey()!!.x - c.x, c.targetPrey()!!.y - c.y)
        while (!caught && frames < 60 * 40) {
            val beforeX = c.x
            val beforeY = c.y
            val target = c.targetPrey()
            c.update(frame)
            frames++
            if (c.phase == RoamPhase.WALKING && target != null && c.caughtThisFrame.not()) {
                // 속도: 45~65dp/s (±프레임 오차)
                val moved = hypot((c.x - beforeX).toDouble(), (c.y - beforeY).toDouble()).toFloat()
                val speedDp = moved / density / frame
                assertTrue("speed=$speedDp dp/s", speedDp <= SpiderRoamSpec.SPEED_MAX_DP_S + 1f)
                assertTrue("leg=${c.legSpeedDpPerSec}", c.legSpeedDpPerSec in SpiderRoamSpec.SPEED_MIN_DP_S..SpiderRoamSpec.SPEED_MAX_DP_S)
                if (c.phase == RoamPhase.WALKING) {
                    val d = hypot((c.targetPrey()!!.x - c.x).toDouble(), (c.targetPrey()!!.y - c.y).toDouble()).toFloat()
                    assertTrue("distance shrinks: $prevDist -> $d", d <= prevDist + 0.51f)
                    prevDist = d
                }
            }
            if (c.caughtThisFrame) {
                caught = true
                assertEquals(1, c.caughtCount)
                assertTrue(c.score >= 1)
                assertEquals(1, c.popups.size)
                assertEquals(RoamPhase.EATING, c.phase)
                assertTrue("eating=${c.phaseLeftSec}", c.phaseLeftSec in 0f..SpiderRoamSpec.EAT_SECONDS + 1e-3f)
                assertTrue("잡은 뒤 먹잇감이 줄어든다", c.prey.size in 1..3)
                assertEquals(0f, c.speedPxPerSec, 1e-4f)
            }
        }
        assertTrue("frame=$frames 안에 먹잇감을 잡아야 한다", caught)
    }

    @Test
    fun `after eating rests 1 point 2 to 2 point 5 seconds then walks to the next prey`() {
        val c = SpiderRoamController(Random(11))
        val b = board()
        c.start(b, 540f, 1170f)
        // 잡을 때까지
        var frames = 0
        while (!c.caughtThisFrame && frames < 60 * 40) {
            c.update(frame)
            frames++
        }
        assertTrue(c.caughtThisFrame)
        // EATING 이 끝나 RESTING 으로
        var guard = 0
        while (c.phase == RoamPhase.EATING && guard < 120) {
            c.update(frame)
            guard++
        }
        assertEquals(RoamPhase.RESTING, c.phase)
        // EATING 은 대략 0.3초
        assertEquals(SpiderRoamSpec.EAT_SECONDS, 0.30f, 1e-6f)
        // 쉬는 동안 제자리
        val restX = c.x
        val restY = c.y
        val restStart = c.timeSec
        var restFrames = 0
        while (c.phase == RoamPhase.RESTING && restFrames < 60 * 10) {
            c.update(frame)
            restFrames++
            if (c.phase == RoamPhase.RESTING) {
                assertEquals(restX, c.x, 1e-4f)
                assertEquals(restY, c.y, 1e-4f)
                assertEquals(0f, c.speedPxPerSec, 1e-4f)
            }
        }
        val restSec = c.timeSec - restStart
        assertTrue("rest=$restSec", restSec in SpiderRoamSpec.REST_MIN_SECONDS - frame..SpiderRoamSpec.REST_MAX_SECONDS + frame)
        assertEquals(1.2f, SpiderRoamSpec.REST_MIN_SECONDS, 1e-6f)
        assertEquals(2.5f, SpiderRoamSpec.REST_MAX_SECONDS, 1e-6f)
        // 다시 걷는다 — 잡은 만큼 보충되어 먹잇감이 3~4마리로 돌아와 있다
        assertEquals(RoamPhase.WALKING, c.phase)
        assertTrue("prey=${c.prey.size}", c.prey.size in SpiderRoamSpec.PREY_MIN..SpiderRoamSpec.PREY_MAX)
        assertNotNull(c.targetPrey())
        c.update(frame)
        assertTrue(c.speedPxPerSec > 0f)
    }

    @Test
    fun `roaming stays inside the safe rect for a long time and keeps catching prey`() {
        val c = SpiderRoamController(Random(3))
        val b = board()
        c.start(b, 540f, 1170f)
        var frames = 0
        while (frames < 60 * 60) {
            c.update(frame)
            frames++
            assertTrue("x=${c.x}", c.x in b.safe.left - 1e-3f..b.safe.right + 1e-3f)
            assertTrue("y=${c.y}", c.y in b.safe.top - 1e-3f..b.safe.bottom + 1e-3f)
        }
        assertTrue("1분 동안 여러 번 잡아먹는다: ${c.caughtCount}", c.caughtCount >= 2)
        assertTrue(c.prey.size in SpiderRoamSpec.PREY_MIN..SpiderRoamSpec.PREY_MAX)
    }

    @Test
    fun `pause freezes the roam and resume continues where it left off`() {
        val c = SpiderRoamController(Random(5))
        c.start(board(), 540f, 1170f)
        repeat(10) { c.update(frame) }
        c.pause()
        val x = c.x
        val y = c.y
        val t = c.timeSec
        repeat(60) { c.update(frame) }
        assertEquals(x, c.x, 0f)
        assertEquals(y, c.y, 0f)
        assertEquals(t, c.timeSec, 0f)
        assertEquals(0f, c.speedPxPerSec, 0f)
        c.resume()
        repeat(10) { c.update(frame) }
        assertTrue(c.timeSec > t)
        assertTrue(hypot((c.x - x).toDouble(), (c.y - y).toDouble()) > 0.0)
    }

    @Test
    fun `stop resets everything and a controller can start again`() {
        val c = SpiderRoamController(Random(9))
        c.start(board(), 540f, 1170f)
        repeat(30) { c.update(frame) }
        assertTrue(c.prey.isNotEmpty())
        c.stop()
        assertFalse(c.running)
        assertTrue(c.prey.isEmpty())
        assertTrue(c.popups.isEmpty())
        assertEquals(0f, c.speedPxPerSec, 0f)
        assertNull(c.targetPrey())
        // 다시 시작 가능
        assertTrue(c.start(board(), 540f, 1170f))
        assertTrue(c.running)
        assertTrue(c.prey.isNotEmpty())
    }

    @Test
    fun `start clamps the spider into the safe rect`() {
        val c = SpiderRoamController(Random(1))
        val b = board()
        c.start(b, 0f, 0f)
        assertTrue(c.x >= b.safe.left)
        assertTrue(c.y >= b.safe.top)
    }
}
