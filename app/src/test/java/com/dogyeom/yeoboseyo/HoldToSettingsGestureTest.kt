package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.HoldSettingsSpec
import com.dogyeom.yeoboseyo.core.HoldToSettingsGesture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.2.0 버블 5초 꾹 누르기 → 설정 열기 제스처 상태머신 테스트. */
class HoldToSettingsGestureTest {

    @Test
    fun `spec timings are 400ms dial 1000ms ring start and 5000ms trigger`() {
        assertEquals(400L, HoldSettingsSpec.LONG_PRESS_MS)
        assertEquals(1000L, HoldSettingsSpec.RING_START_MS)
        assertEquals(5000L, HoldSettingsSpec.TRIGGER_MS)
        assertEquals(8f, HoldSettingsSpec.DRAG_SLOP_DP, 0.0001f)
    }

    @Test
    fun `dial still opens at 400ms while the finger keeps holding`() {
        val g = HoldToSettingsGesture()
        g.onDown(10_000L)
        assertTrue(g.isHolding)
        assertFalse(g.shouldOpenDial(10_399L))
        assertTrue(g.shouldOpenDial(10_400L))
        // 다이얼이 열린 뒤에도 계속 누르고 있으면 여전히 HOLDING — 링·5초 타이머가 이어진다
        assertTrue(g.isHolding)
        assertTrue(g.shouldOpenDial(12_000L))
    }

    @Test
    fun `ring progress stays zero until 1 second then fills linearly to 1 at 5 seconds`() {
        val g = HoldToSettingsGesture()
        g.onDown(0L)
        assertEquals(0f, g.progress(0L), 0.0001f)
        assertEquals(0f, g.progress(400L), 0.0001f) // 다이얼이 열린 직후에는 링이 보이지 않는다
        assertEquals(0f, g.progress(999L), 0.0001f)
        assertFalse(g.isRingVisible(999L))
        assertTrue(g.progress(1001L) > 0f)
        assertTrue(g.isRingVisible(1001L))
        assertEquals(0.5f, g.progress(3000L), 0.0001f)
        assertEquals(0.75f, g.progress(4000L), 0.0001f)
        assertEquals(1f, g.progress(5000L), 0.0001f)
        assertEquals(1f, g.progress(6000L), 0.0001f)
        // 단조 증가
        var prev = 0f
        var t = 1000L
        while (t <= 5000L) {
            val p = g.progress(t)
            assertTrue("t=$t p=$p prev=$prev", p >= prev)
            prev = p
            t += 50
        }
    }

    @Test
    fun `trigger fires at 5 seconds only once and hides the ring after consume`() {
        val g = HoldToSettingsGesture()
        g.onDown(1_000L)
        assertFalse(g.shouldTrigger(5_999L))
        assertTrue(g.shouldTrigger(6_000L))
        assertEquals(1f, g.progress(6_000L), 0.0001f)
        g.consumeTrigger()
        // 소비 후: 같은 누름에서 다시 트리거되지 않고 링도 사라진다
        assertFalse(g.shouldTrigger(6_100L))
        assertFalse(g.isHolding)
        assertEquals(0f, g.progress(6_100L), 0.0001f)
        assertFalse(g.shouldOpenDial(6_100L))
        g.onUp()
        assertFalse(g.shouldTrigger(9_000L))
    }

    @Test
    fun `dragging past the slop cancels the ring and the 5 second timer`() {
        val g = HoldToSettingsGesture()
        g.onDown(0L)
        // 슬롭 안의 미세한 흔들림은 계속 유지
        assertFalse(g.onMove(distancePx = 6f, slopPx = 8f))
        assertTrue(g.isHolding)
        assertTrue(g.shouldOpenDial(400L))
        // 슬롭을 넘는 순간 취소
        assertTrue(g.onMove(distancePx = 8.1f, slopPx = 8f))
        assertEquals(HoldToSettingsGesture.State.MOVED, g.state)
        assertFalse(g.isHolding)
        assertEquals(0f, g.progress(3000L), 0.0001f)
        assertFalse(g.isRingVisible(3000L))
        assertFalse(g.shouldTrigger(9000L))
        assertFalse(g.shouldOpenDial(9000L))
        // 이미 취소된 뒤에는 다시 트리거되지 않는다
        assertFalse(g.onMove(distancePx = 1f, slopPx = 8f))
        assertFalse(g.shouldTrigger(9000L))
    }

    @Test
    fun `lifting the finger cancels before 5 seconds and 5 second trigger wins when already reached`() {
        val g = HoldToSettingsGesture()
        g.onDown(0L)
        assertTrue(g.progress(4200L) > 0f)
        assertFalse(g.shouldTrigger(4200L))
        g.onUp()
        assertEquals(0f, g.progress(4200L), 0.0001f)
        assertFalse(g.isHolding)
        assertFalse(g.shouldOpenDial(900L))

        // 5.0초를 막 넘긴 뒤 UP 이 오면(틱이 실행되기 전이어도) 호출자가 확인할 수 있도록 shouldTrigger 가 true
        g.onDown(10_000L)
        assertTrue(g.shouldTrigger(15_020L))
        g.onUp()
        assertFalse(g.shouldTrigger(15_020L))
    }

    @Test
    fun `disabled setting turns off the ring and the 5 second trigger but keeps the 400ms dial`() {
        val g = HoldToSettingsGesture(enabled = true)
        g.enabled = false
        g.onDown(0L)
        assertTrue(g.isHolding)
        // 설정 OFF여도 기존 0.4초 길게 누르기 다이얼은 그대로 열린다
        assertTrue(g.shouldOpenDial(400L))
        assertEquals(0f, g.progress(3000L), 0.0001f)
        assertFalse(g.isRingVisible(3000L))
        assertFalse(g.shouldTrigger(9000L))
        g.consumeTrigger()
        assertFalse(g.shouldTrigger(9000L))

        val off = HoldToSettingsGesture(enabled = false)
        off.onDown(100L)
        assertEquals(0f, off.progress(5000L), 0.0001f)
        assertFalse(off.isRingVisible(5000L))
        assertFalse(off.shouldTrigger(9900L))

        // 다시 켜면 동작한다
        g.enabled = true
        g.onDown(100L)
        assertTrue(g.isHolding)
        assertTrue(g.shouldTrigger(5100L))
        assertTrue(g.progress(5100L) > 0f)
    }

    @Test
    fun `full coexistence run dial at 400ms ring at 1 to 5 seconds and settings trigger at 5 seconds`() {
        val g = HoldToSettingsGesture()
        var dialOpenedAt = -1L
        var ringStartedAt = -1L
        var triggeredAt = -1L
        g.onDown(0L)
        var t = 0L
        while (t <= 5200L && triggeredAt < 0) {
            if (dialOpenedAt < 0 && g.shouldOpenDial(t)) dialOpenedAt = t
            if (ringStartedAt < 0 && g.isRingVisible(t)) ringStartedAt = t
            if (g.shouldTrigger(t)) {
                triggeredAt = t
                g.consumeTrigger()
            }
            t += 1
        }
        assertEquals(400L, dialOpenedAt)
        assertEquals(1001L, ringStartedAt)
        assertEquals(5000L, triggeredAt)
        g.onUp()
    }
}
