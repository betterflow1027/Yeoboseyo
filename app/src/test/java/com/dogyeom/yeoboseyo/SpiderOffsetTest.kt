package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.SpiderOffsetGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

/**
 * v1.4.0 손가락 밖으로 거미 기어나오기 — 터치 오프셋 순수 기하 테스트.
 *  - 기본 (0, -44dp) + 드래그 방향 성분(dirX·16dp, dirY·10dp), 크기는 항상 42~48dp
 *  - low-pass 스무딩(수렴·오버슈트 없음), 화면 안쪽 클램핑, 손을 떼면 0 으로 복귀
 */
class SpiderOffsetTest {

    private fun mag(o: FloatArray) = hypot(o[0].toDouble(), o[1].toDouble()).toFloat()

    @Test
    fun `default offset is 68dp above the finger`() {
        // v1.5.3: 44 → 68dp — 엄지손가락에 가리지 않고 또릿하게 보인다
        assertEquals(-68f, SpiderOffsetGeometry.BASE_OFFSET_DP, 1e-4f)
        val o = SpiderOffsetGeometry.targetOffsetDp(0f, 0f)
        assertEquals(0f, o[0], 1e-4f)
        assertEquals(-68f, o[1], 1e-4f)
        assertEquals(68f, mag(o), 1e-3f)
    }

    @Test
    fun `offset magnitude always stays between 66 and 70dp for any drag direction`() {
        assertEquals(66f, SpiderOffsetGeometry.MIN_MAGNITUDE_DP, 1e-4f)
        assertEquals(70f, SpiderOffsetGeometry.MAX_MAGNITUDE_DP, 1e-4f)
        for (deg in 0 until 360 step 7) {
            val rad = Math.toRadians(deg.toDouble())
            val dx = kotlin.math.cos(rad).toFloat()
            val dy = kotlin.math.sin(rad).toFloat()
            val o = SpiderOffsetGeometry.targetOffsetDp(dx, dy)
            val m = mag(o)
            assertTrue("$deg° 크기 $m 는 66~70dp 안", m in 66f - 1e-2f..70f + 1e-2f)
            // 어느 방향으로 끌어도 거미는 손가락 위쪽에 있다
            assertTrue("$deg° 는 항상 위쪽(음수 y)", o[1] < 0f)
        }
        // 정규화되지 않은 큰 벡터도 같은 결과
        val unit = SpiderOffsetGeometry.targetOffsetDp(1f, 0f)
        val scaled = SpiderOffsetGeometry.targetOffsetDp(30f, 0f)
        assertEquals(unit[0], scaled[0], 1e-3f)
        assertEquals(unit[1], scaled[1], 1e-3f)
    }

    @Test
    fun `drag direction bias shifts the spider toward the pull direction`() {
        val right = SpiderOffsetGeometry.targetOffsetDp(1f, 0f)
        val left = SpiderOffsetGeometry.targetOffsetDp(-1f, 0f)
        assertTrue("오른쪽으로 끌면 오른쪽 위", right[0] > 10f)
        assertTrue("왼쪽으로 끌면 왼쪽 위", left[0] < -10f)
        assertEquals(-right[0], left[0], 1e-3f)
        // 위로 끌면 더 위로(-70), 아래로 끌면 덜 위로(-66) — 다만 반대쪽(손가락 아래)으로는 가지 않는다
        val up = SpiderOffsetGeometry.targetOffsetDp(0f, -1f)
        val down = SpiderOffsetGeometry.targetOffsetDp(0f, 1f)
        assertEquals(0f, up[0], 1e-3f)
        assertEquals(-70f, up[1], 1e-2f)
        assertEquals(0f, down[0], 1e-3f)
        assertEquals(-66f, down[1], 1e-2f)
        assertTrue("위로 끌 때가 아래로 끌 때보다 거미가 더 위에 있다", up[1] < down[1])
    }

    @Test
    fun `smoothing is a low pass that converges without overshooting`() {
        var v = 0f
        val target = 100f
        v = SpiderOffsetGeometry.smooth(v, target, 0.016f, SpiderOffsetGeometry.SMOOTH_RATE)
        assertTrue(v > 0f && v < target)
        val first = v
        repeat(60) { v = SpiderOffsetGeometry.smooth(v, target, 0.016f, SpiderOffsetGeometry.SMOOTH_RATE) }
        assertEquals(target, v, 0.1f)
        assertTrue("오버슈트 없음", v <= target + 1e-4f)
        assertTrue("한 프레임에 다 따라가지 않는다", first < target * 0.5f)
        // dt <= 0 · NaN 이면 그대로
        assertEquals(37f, SpiderOffsetGeometry.smooth(37f, 120f, 0f, 20f), 0f)
        assertEquals(37f, SpiderOffsetGeometry.smooth(37f, 120f, Float.NaN, 20f), 0f)
        // 큰 dt 는 0.05초로 잘려 한 번에 다 가지 않는다
        val big = SpiderOffsetGeometry.smooth(0f, 100f, 5f, 20f)
        assertTrue(big < 100f)
    }

    @Test
    fun `released offset returns to zero quickly with the return rate`() {
        var v = -44f
        repeat(30) { v = SpiderOffsetGeometry.smooth(v, 0f, 0.016f, SpiderOffsetGeometry.RETURN_RATE) }
        // 0.48초면 44dp → 0.1dp 미만으로 합쳐진다
        assertTrue(abs(v) < 0.1f)
        assertTrue(SpiderOffsetGeometry.RETURN_RATE > 5f)
        assertTrue(SpiderOffsetGeometry.SMOOTH_RATE > 5f)
        assertTrue(SpiderOffsetGeometry.DIR_SMOOTH_RATE > 0f)
    }

    @Test
    fun `offset is clamped so the spider stays inside the screen`() {
        val sw = 1080f
        val sh = 2400f
        val margin = 10f
        // 화면 한가운데 — 그대로 유지
        val mid = SpiderOffsetGeometry.clampToScreen(540f, 1200f, 0f, -132f, sw, sh, margin)
        assertEquals(0f, mid[0], 1e-3f)
        assertEquals(-132f, mid[1], 1e-3f)
        // 화면 맨 위(터치 y=50) — 위로 132px 가면 화면 밖(-82) → 시각 중심 y=10 으로 클램프
        val top = SpiderOffsetGeometry.clampToScreen(540f, 50f, 0f, -132f, sw, sh, margin)
        assertEquals(10f, 50f + top[1], 1e-2f)
        assertEquals(-40f, top[1], 1e-2f)
        // 왼쪽 위 모서리 — x·y 모두 안쪽으로
        val corner = SpiderOffsetGeometry.clampToScreen(30f, 30f, -60f, -132f, sw, sh, margin)
        assertEquals(margin, 30f + corner[0], 1e-2f)
        assertEquals(margin, 30f + corner[1], 1e-2f)
        // 오른쪽 끝
        val right = SpiderOffsetGeometry.clampToScreen(sw - 30f, 1200f, 60f, -132f, sw, sh, margin)
        assertEquals(sw - margin, sw - 30f + right[0], 1e-2f)
    }
}
