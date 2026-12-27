package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.FootprintTrail
import com.dogyeom.yeoboseyo.core.SpiderGait
import com.dogyeom.yeoboseyo.core.SpiderGaitSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

/**
 * v1.5.0 아장아장 걷기(Walking Gait) — 순수 수식 테스트.
 *  - 이동 거리 기반 walkPhase 누적(멈추면 그대로), 최대 위상 속도 제한
 *  - 좌우 교차 스쿼시·스트레치(±6.5% / ∓5.5%), 통통 틸트(10°), 발걸음 바운스(1.6dp)
 *  - 속도 비례 에너지 low-pass, 정지 시 1.5Hz 호흡 맥동만 남음
 *  - 발자국·실크 점 0.35초 수명, 3개 제한
 */
class SpiderGaitTest {

    private val halfPi = (Math.PI / 2).toFloat()

    @Test
    fun `walk phase advances with distance and stays still when stopped`() {
        // 한 사이클(2π) = 22dp. 1dp 이동하면 2π/22 rad (프레임 최대 속도 안)
        val oneDp = SpiderGait.phaseStepRad(1f, 0.016f)
        assertEquals((2.0 * PI / SpiderGaitSpec.STRIDE_DP).toFloat(), oneDp, 1e-4f)
        assertEquals(0f, SpiderGait.phaseStepRad(0f, 0.016f), 0f)
        assertEquals(0f, SpiderGait.phaseStepRad(-5f, 0.016f), 0f)

        // 거리 비례 누적
        val p1 = SpiderGait.advancePhase(0f, 1f, 0.016f)
        assertEquals(oneDp, p1, 1e-4f)
        val p2 = SpiderGait.advancePhase(p1, 1f, 0.016f)
        assertEquals(oneDp * 2f, p2, 1e-4f)
        // 멈추면 위상이 그대로 (호흡 맥동만 남는다)
        assertEquals(p2, SpiderGait.advancePhase(p2, 0f, 0.016f), 1e-6f)

        // 아주 빠른 드래그(10000dp/s)는 최대 위상 속도(22rad/s)로 제한 — 어지럽지 않다
        val capped = SpiderGait.phaseStepRad(10000f, 0.016f)
        assertEquals(SpiderGaitSpec.MAX_PHASE_RATE_RAD_S * 0.016f, capped, 1e-4f)
        // 큰 dt 도 0.05초로 잘려 한 번에 여러 바퀴 돌지 않는다
        assertTrue(SpiderGait.phaseStepRad(100000f, 5f) <= SpiderGaitSpec.MAX_PHASE_RATE_RAD_S * 0.05f + 1e-4f)

        // 위상은 4π 안으로 감긴다
        var p = 0f
        repeat(500) { p = SpiderGait.advancePhase(p, 1f, 0.016f) }
        assertTrue("phase=$p", p >= 0f && p < (PI * 4.0).toFloat() + 1e-3f)
        assertTrue(p.isFinite())
    }

    @Test
    fun `walking squash and stretch oscillate opposite with the requested amplitudes`() {
        assertEquals(0.065f, SpiderGaitSpec.SQUASH_X_AMP, 1e-6f)
        assertEquals(0.055f, SpiderGaitSpec.SQUASH_Y_AMP, 1e-6f)
        // sin(phase) 최대(π/2): 가로 +6.5%, 세로 −5.5%
        assertEquals(1.065f, SpiderGait.scaleX(halfPi, 1f), 1e-5f)
        assertEquals(0.945f, SpiderGait.scaleY(halfPi, 1f), 1e-5f)
        // 반대 위상(3π/2): 가로 −6.5%, 세로 +5.5%
        assertEquals(0.935f, SpiderGait.scaleX(halfPi * 3f, 1f), 1e-5f)
        assertEquals(1.055f, SpiderGait.scaleY(halfPi * 3f, 1f), 1e-5f)
        // phase 0 → 원래 비율
        assertEquals(1f, SpiderGait.scaleX(0f, 1f), 1e-6f)
        assertEquals(1f, SpiderGait.scaleY(0f, 1f), 1e-6f)
        // 에너지 0(멎음)이면 스쿼시 없음
        assertEquals(1f, SpiderGait.scaleX(halfPi, 0f), 1e-6f)
        assertEquals(1f, SpiderGait.scaleY(halfPi, 0f), 1e-6f)
        // 항상 1 ± 0.065 / 1 ± 0.055 안
        for (i in 0..400) {
            val ph = i * 0.037f
            val sx = SpiderGait.scaleX(ph, 1f)
            val sy = SpiderGait.scaleY(ph, 1f)
            assertTrue(sx in 1f - SpiderGaitSpec.SQUASH_X_AMP - 1e-5f..1f + SpiderGaitSpec.SQUASH_X_AMP + 1e-5f)
            assertTrue(sy in 1f - SpiderGaitSpec.SQUASH_Y_AMP - 1e-5f..1f + SpiderGaitSpec.SQUASH_Y_AMP + 1e-5f)
        }
    }

    @Test
    fun `tilt is ten degrees at half phase and settles to zero when stopping`() {
        assertEquals(10f, SpiderGaitSpec.TILT_DEG, 1e-6f)
        assertEquals(0f, SpiderGait.tiltDeg(0f, 1f), 1e-6f)
        // sin(phase * 0.5): phase = π → +10°, phase = 3π → −10°
        assertEquals(10f, SpiderGait.tiltDeg((Math.PI).toFloat(), 1f), 1e-4f)
        assertEquals(-10f, SpiderGait.tiltDeg((Math.PI * 3).toFloat(), 1f), 1e-4f)
        // 에너지에 비례
        assertEquals(5f, SpiderGait.tiltDeg((Math.PI).toFloat(), 0.5f), 1e-4f)
        // 멈추면(에너지 0) 0°
        assertEquals(0f, SpiderGait.tiltDeg((Math.PI).toFloat(), 0f), 1e-6f)
        for (i in 0..300) {
            val t = SpiderGait.tiltDeg(i * 0.041f, 1f)
            assertTrue(abs(t) <= SpiderGaitSpec.TILT_DEG + 1e-4f)
        }
    }

    @Test
    fun `bounce hops up by up to 1 point 6 dp with every step`() {
        assertEquals(1.6f, SpiderGaitSpec.BOB_DP, 1e-6f)
        assertEquals(0f, SpiderGait.bobDp(0f, 1f), 1e-6f)
        assertEquals(1.6f, SpiderGait.bobDp(halfPi, 1f), 1e-5f)
        assertEquals(1.6f, SpiderGait.bobDp(halfPi * 3f, 1f), 1e-5f)
        assertEquals(0f, SpiderGait.bobDp(halfPi, 0f), 1e-6f)
        // |sin| 이므로 항상 0 이상
        for (i in 0..300) {
            val b = SpiderGait.bobDp(i * 0.029f, 1f)
            assertTrue(b in 0f..SpiderGaitSpec.BOB_DP + 1e-4f)
        }
    }

    @Test
    fun `energy rises with speed and decays to zero when still`() {
        // 느린 산책(55dp/s)은 절반 정도 에너지
        var e = 0f
        repeat(120) { e = SpiderGait.energy(e, 55f, 1f / 60f) } // 2초
        assertEquals(0.5f, e, 0.02f)
        // 빠른 드래그(110dp/s 이상)는 가득
        repeat(120) { e = SpiderGait.energy(e, 150f, 1f / 60f) }
        assertEquals(1f, e, 1e-3f)
        // 멈추면 부드럽게 0 으로
        repeat(240) { e = SpiderGait.energy(e, 0f, 1f / 60f) } // 4초
        assertTrue("e=$e", e < 0.02f)
        // 범위·dt 0 안전
        assertEquals(0.4f, SpiderGait.energy(0.4f, 200f, 0f), 0f)
        assertEquals(0f, SpiderGait.energy(-3f, 0f, 0.016f), 1e-6f)
        assertTrue(SpiderGait.energy(9f, 500f, 0.016f) <= 1f)
    }

    @Test
    fun `idle breathing is a soft 1 point 5 hz pulse that disappears while walking`() {
        assertEquals(1.5f, SpiderGaitSpec.IDLE_BREATH_HZ, 1e-6f)
        assertEquals(0.018f, SpiderGaitSpec.IDLE_BREATH_AMP, 1e-6f)
        // 주기 1/1.5초의 1/4 지점에서 최대
        val quarter = 1f / (4f * SpiderGaitSpec.IDLE_BREATH_HZ)
        assertEquals(1f + SpiderGaitSpec.IDLE_BREATH_AMP, SpiderGait.breathScale(quarter, 0f), 1e-5f)
        assertEquals(1f - SpiderGaitSpec.IDLE_BREATH_AMP, SpiderGait.breathScale(quarter * 3f, 0f), 1e-5f)
        assertEquals(1f, SpiderGait.breathScale(1f / SpiderGaitSpec.IDLE_BREATH_HZ, 0f), 1e-4f)
        // 걸을 때(에너지 1)는 호흡 맥동 0
        assertEquals(1f, SpiderGait.breathScale(quarter, 1f), 1e-6f)
        // 항상 아주 은은하게(±2% 안)
        for (i in 0..300) {
            val b = SpiderGait.breathScale(i * 0.017f, 0f)
            assertTrue(b in 0.98f..1.02f)
        }
    }

    @Test
    fun `pose bundles the same formulas`() {
        val pose = SpiderGait.pose(halfPi, 1f, 0.2f)
        assertEquals(SpiderGait.scaleX(halfPi, 1f), pose.scaleX, 1e-6f)
        assertEquals(SpiderGait.scaleY(halfPi, 1f), pose.scaleY, 1e-6f)
        assertEquals(SpiderGait.tiltDeg(halfPi, 1f), pose.tiltDeg, 1e-6f)
        assertEquals(SpiderGait.bobDp(halfPi, 1f), pose.bobDp, 1e-6f)
        assertEquals(1f, pose.breathScale, 1e-6f)
    }

    @Test
    fun `footprints fade out over 0 point 35 seconds and at most three linger behind`() {
        assertEquals(0.35f, SpiderGaitSpec.FOOTPRINT_LIFE_SEC, 1e-6f)
        assertEquals(SpiderGaitSpec.FOOTPRINT_ALPHA, SpiderGait.footprintAlpha(0f), 1e-6f)
        assertEquals(SpiderGaitSpec.FOOTPRINT_ALPHA * 0.5f, SpiderGait.footprintAlpha(0.175f), 1e-4f)
        assertEquals(0f, SpiderGait.footprintAlpha(0.35f), 1e-6f)
        assertEquals(0f, SpiderGait.footprintAlpha(1f), 1e-6f)
        assertEquals(0f, SpiderGait.footprintAlpha(-0.1f), 1e-6f)

        val density = 2f
        val trail = FootprintTrail(density)
        val spacingPx = SpiderGaitSpec.FOOTPRINT_SPACING_DP * density // 52px
        // 간격의 절반만큼만 이동 → 아직 점이 없다
        trail.update(0.016f, 100f, 200f, spacingPx * 0.5f)
        assertTrue(trail.prints.isEmpty())
        // 나머지 절반 → 점 하나가 떨어진다
        trail.update(0.016f, 110f, 200f, spacingPx * 0.5f)
        assertEquals(1, trail.prints.size)
        assertEquals(110f, trail.prints.last().x, 1e-3f)
        assertEquals(0f, trail.prints.last().ageSec, 1e-6f)

        // 많이 걸어도 최대 3개
        repeat(20) { trail.update(0.016f, 200f + it, 300f, spacingPx * 0.6f) }
        assertEquals(SpiderGaitSpec.FOOTPRINT_MAX, trail.prints.size)
        assertEquals(3, SpiderGaitSpec.FOOTPRINT_MAX)

        // 0.4초 지나면 모두 사라진다
        repeat(30) { trail.update(1f / 60f, 200f, 300f, 0f) }
        assertTrue(trail.prints.isEmpty())

        // clear
        repeat(10) { trail.update(0.016f, 0f, 0f, spacingPx * 0.6f) }
        assertTrue(trail.prints.isNotEmpty())
        trail.clear()
        assertTrue(trail.prints.isEmpty())
    }
}
