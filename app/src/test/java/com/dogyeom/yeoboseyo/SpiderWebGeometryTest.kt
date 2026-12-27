package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.SpiderWebGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

/**
 * v1.3.0 드래그 거미 웹 변신 — 순수 기하·커브 테스트.
 *  - 변신 진행도(드래그 거리 / (R·2.2) smoothstep), 웹 알파, 페이드아웃·모핑 복귀 커브
 *  - 회전 목표 각도(atan2+90°), 최단 경로 low-pass 스무딩, ±6° 걷기 흔들림
 *  - 방사선 7~9가닥 · 오목 나선 4~6겹 비율, 장력 quadratic 제어점
 */
class SpiderWebGeometryTest {

    private val r = 70f

    // ── 진행도 · 알파 ─────────────────────────────────────

    @Test
    fun `drag progress is zero at start and reaches one at 2 point 2 radii`() {
        assertEquals(0f, SpiderWebGeometry.dragProgress(0f, r), 1e-6f)
        assertEquals(0f, SpiderWebGeometry.dragProgress(-10f, r), 1e-6f)
        val span = r * SpiderWebGeometry.DRAG_SPAN_FACTOR
        assertEquals(2.2f, SpiderWebGeometry.DRAG_SPAN_FACTOR, 1e-6f)
        assertEquals(0.5f, SpiderWebGeometry.dragProgress(span * 0.5f, r), 1e-4f)
        assertEquals(1f, SpiderWebGeometry.dragProgress(span, r), 1e-6f)
        assertEquals(1f, SpiderWebGeometry.dragProgress(span * 3f, r), 1e-6f)
        // 반지름이 0 이하면 진행도 0 (NaN 없음)
        assertEquals(0f, SpiderWebGeometry.dragProgress(100f, 0f), 0f)
        assertEquals(0f, SpiderWebGeometry.dragProgress(100f, -5f), 0f)
    }

    @Test
    fun `drag progress is monotonic and eases with smoothstep shape`() {
        val span = r * SpiderWebGeometry.DRAG_SPAN_FACTOR
        var prev = -1f
        for (i in 0..40) {
            val p = SpiderWebGeometry.dragProgress(span * i / 40f, r)
            assertTrue("진행도는 단조 증가", p >= prev)
            assertTrue(p in 0f..1f)
            prev = p
        }
        // smoothstep: 1/4 지점 = 3*(0.25)^2 - 2*(0.25)^3 = 0.15625 — 선형(0.25)보다 완만 시작
        assertEquals(0.15625f, SpiderWebGeometry.dragProgress(span * 0.25f, r), 1e-4f)
        // 거리 비례가 아니라 이징 — 0.1 지점은 선형보다 작다
        assertTrue(SpiderWebGeometry.dragProgress(span * 0.1f, r) < 0.1f)
    }

    @Test
    fun `web alpha rises from 0 to max between 0 point 42 and 0 point 55`() {
        assertTrue(SpiderWebGeometry.WEB_MAX_ALPHA in 0.42f..0.55f)
        assertEquals(0f, SpiderWebGeometry.webAlpha(0f), 1e-6f)
        assertEquals(SpiderWebGeometry.WEB_MAX_ALPHA, SpiderWebGeometry.webAlpha(1f), 1e-6f)
        assertEquals(SpiderWebGeometry.WEB_MAX_ALPHA * 0.3f, SpiderWebGeometry.webAlpha(0.3f), 1e-5f)
        // 범위 밖은 클램프
        assertEquals(0f, SpiderWebGeometry.webAlpha(-1f), 0f)
        assertEquals(SpiderWebGeometry.WEB_MAX_ALPHA, SpiderWebGeometry.webAlpha(5f), 1e-6f)
    }

    @Test
    fun `web fades out over 0 point 35 to 0 point 45 seconds after landing`() {
        assertTrue(SpiderWebGeometry.WEB_FADE_SECONDS in 0.35f..0.45f)
        assertEquals(1f, SpiderWebGeometry.webFade(0f), 1e-6f)
        assertEquals(0.5f, SpiderWebGeometry.webFade(SpiderWebGeometry.WEB_FADE_SECONDS * 0.5f), 1e-4f)
        assertEquals(0f, SpiderWebGeometry.webFade(SpiderWebGeometry.WEB_FADE_SECONDS), 1e-6f)
        assertEquals(0f, SpiderWebGeometry.webFade(5f), 1e-6f)
        var prev = 2f
        for (i in 0..20) {
            val f = SpiderWebGeometry.webFade(SpiderWebGeometry.WEB_FADE_SECONDS * i / 20f)
            assertTrue("페이드아웃은 단조 감소", f <= prev + 1e-6f)
            prev = f
        }
    }

    @Test
    fun `morph back returns from spider to droplet after landing`() {
        assertEquals(1f, SpiderWebGeometry.morphBack(0f), 1e-6f)
        assertEquals(0f, SpiderWebGeometry.morphBack(SpiderWebGeometry.MORPH_BACK_SECONDS), 1e-6f)
        assertEquals(0f, SpiderWebGeometry.morphBack(1f), 1e-6f)
        // 모핑 복귀가 웹 페이드아웃보다 먼저 끝난다 (벽에 붙는 순간 거미가 먼저 물방울로 돌아옴)
        assertTrue(SpiderWebGeometry.MORPH_BACK_SECONDS < SpiderWebGeometry.WEB_FADE_SECONDS)
        assertTrue(SpiderWebGeometry.morphBack(SpiderWebGeometry.MORPH_BACK_SECONDS * 0.5f) in 0.1f..0.9f)
    }

    // ── 회전 · 흔들림 ─────────────────────────────────────

    @Test
    fun `target rotation faces drag direction with 90 degree sprite offset`() {
        // 비트맵은 위쪽을 향함 → 오른쪽(0°)으로 끌면 +90°, 아래(90°)로 끌면 180°, 위(-90°)로 끌면 0°
        assertEquals(90f, SpiderWebGeometry.targetRotationDeg(100f, 0f), 1e-3f)
        assertEquals(180f, SpiderWebGeometry.targetRotationDeg(0f, 100f), 1e-3f)
        assertEquals(0f, SpiderWebGeometry.targetRotationDeg(0f, -100f), 1e-3f)
        assertEquals(-90f, SpiderWebGeometry.targetRotationDeg(-100f, 0f), 1e-3f)
        assertEquals(135f, SpiderWebGeometry.targetRotationDeg(100f, 100f), 1e-3f)
        assertEquals(0f, SpiderWebGeometry.targetRotationDeg(0f, 0f), 1e-6f)
    }

    @Test
    fun `rotation smoothing is a low pass filter that converges without overshoot`() {
        // 한 프레임(16ms)에는 목표의 일부만 따라간다 — 떨림 방지
        val dt = 0.016f
        var deg = 0f
        val target = 90f
        deg = SpiderWebGeometry.smoothRotationDeg(deg, target, dt)
        assertTrue(deg > 0f && deg < target)
        val firstStep = deg
        // 수렴: 0.5초면 사실상 목표에 닿는다
        repeat(40) { deg = SpiderWebGeometry.smoothRotationDeg(deg, target, dt) }
        assertEquals(target, deg, 0.5f)
        // 과도 응답(오버슈트) 없음
        assertTrue(deg <= target + 1e-4f)
        assertTrue(firstStep < target * 0.5f)
        // dt<=0 · NaN 이면 그대로
        assertEquals(37f, SpiderWebGeometry.smoothRotationDeg(37f, 120f, 0f), 0f)
        assertEquals(37f, SpiderWebGeometry.smoothRotationDeg(37f, 120f, Float.NaN), 0f)
        // 큰 dt 도 0.05초로 잘려 한 번에 다 따라가지 않는다
        val bigStep = SpiderWebGeometry.smoothRotationDeg(0f, 180f, 5f)
        assertTrue(abs(bigStep) < 180f)
    }

    @Test
    fun `rotation smoothing takes the shortest path across the plus minus 180 seam`() {
        // 170° → -170° 는 +20° 차이(180° 이음선을 넘는 짧은 길)로 움직인다 — -340° 로 돌지 않는다
        assertEquals(20f, SpiderWebGeometry.angleDeltaDeg(170f, -170f), 1e-3f)
        assertEquals(-20f, SpiderWebGeometry.angleDeltaDeg(-170f, 170f), 1e-3f)
        val next = SpiderWebGeometry.smoothRotationDeg(170f, -170f, 0.016f)
        assertTrue("170 에서 -170 쪽(증가 방향)으로 움직인다", next > 170f || next < -170f)
        assertTrue("한 프레임에 20° 를 다 건너뛰지 않는다", abs(SpiderWebGeometry.angleDeltaDeg(170f, next)) < 20f)
        // 결과는 항상 -180..180 안으로 정규화
        val wrapped = SpiderWebGeometry.smoothRotationDeg(-179f, 179f, 0.05f)
        assertTrue(wrapped in -180f..180f)
        // 정규화는 -180 을 180 으로, 270 을 -90 으로 접는다
        assertEquals(180f, SpiderWebGeometry.normalizeDeg(-180f), 1e-5f)
        assertEquals(-90f, SpiderWebGeometry.normalizeDeg(270f), 1e-5f)
    }

    @Test
    fun `wobble is a plus minus 6 degree sinusoid at 2 point 4 hz`() {
        assertEquals(6f, SpiderWebGeometry.WOBBLE_DEG, 1e-6f)
        assertEquals(0f, SpiderWebGeometry.wobbleDeg(0f), 1e-5f)
        val quarter = 1f / (4f * SpiderWebGeometry.WOBBLE_HZ)
        assertEquals(6f, SpiderWebGeometry.wobbleDeg(quarter), 1e-3f)
        assertEquals(-6f, SpiderWebGeometry.wobbleDeg(quarter * 3f), 1e-3f)
        assertEquals(0f, SpiderWebGeometry.wobbleDeg(1f / SpiderWebGeometry.WOBBLE_HZ), 1e-4f)
        // 항상 ±6° 이내
        for (i in 0..200) {
            val w = SpiderWebGeometry.wobbleDeg(i * 0.0137f)
            assertTrue(abs(w) <= SpiderWebGeometry.WOBBLE_DEG + 1e-4f)
        }
    }

    // ── 웹 배치 ───────────────────────────────────────────

    @Test
    fun `web has 9 radial strands spread symmetrically into the screen`() {
        assertTrue(SpiderWebGeometry.RADIAL_COUNT in 7..9)
        assertEquals(9, SpiderWebGeometry.RADIAL_COUNT)
        val left = SpiderWebGeometry.radialAngles(0f)
        assertEquals(SpiderWebGeometry.RADIAL_COUNT, left.size)
        assertEquals(-SpiderWebGeometry.SPREAD_DEG, left.first(), 1e-4f)
        assertEquals(SpiderWebGeometry.SPREAD_DEG, left.last(), 1e-4f)
        // 중앙 가닥은 화면 안쪽(0°) 방향
        assertEquals(0f, left[left.size / 2], 1e-4f)
        // 균등 간격
        val gap = left[1] - left[0]
        for (i in 1 until left.size - 1) {
            assertEquals(gap, left[i + 1] - left[i], 1e-3f)
        }
        // 오른쪽 벽은 180° 를 중심으로 반대쪽(왼쪽)으로 펼쳐진다
        val right = SpiderWebGeometry.radialAngles(180f)
        assertEquals(180f - SpiderWebGeometry.SPREAD_DEG, right.first(), 1e-4f)
        assertEquals(180f + SpiderWebGeometry.SPREAD_DEG, right.last(), 1e-4f)
        for (a in right) assertTrue(a in 90f..270f)
    }

    @Test
    fun `web has 5 concave rings that grow monotonically from center to rim`() {
        assertTrue(SpiderWebGeometry.RING_COUNT in 4..6)
        val rings = SpiderWebGeometry.ringFractions()
        assertEquals(SpiderWebGeometry.RING_COUNT, rings.size)
        assertTrue(rings.first() in 0.10f..0.30f)
        assertTrue(rings.last() >= 0.90f && rings.last() <= 1f)
        for (i in 0 until rings.size - 1) {
            assertTrue("링 반지름은 중심 → 바깥으로 증가", rings[i + 1] > rings[i])
        }
        // 오목한 나선: 가닥 사이 제어점은 링 반지름의 RING_SAG 배(중심 쪽)로 들어온다
        assertTrue(SpiderWebGeometry.RING_SAG in 0.6f..0.95f)
        // 다른 개수를 요청해도 단조 증가
        val three = SpiderWebGeometry.ringFractions(3)
        assertEquals(3, three.size)
        assertTrue(three[0] < three[1] && three[1] < three[2])
    }

    // ── 장력 곡선 ─────────────────────────────────────────

    @Test
    fun `tension is zero when the spider sits exactly on the strand`() {
        // 가닥: 중심(0,0) → (600,0) (수평). 거미가 가닥 위(300, 0) → 휨 없음
        val t = SpiderWebGeometry.tensionControl(0f, 0f, 600f, 0f, 300f, 0f, r)
        assertEquals(0f, t.pull, 1e-5f)
        assertEquals(300f, t.x, 1e-3f)
        assertEquals(0f, t.y, 1e-3f)
    }

    @Test
    fun `tension pulls nearby strands toward the spider and keeps them bounded`() {
        // 가닥: 중심(0,0) → (600,0). 거미가 아래쪽(+y) (300, 0.8R) → 제어점이 +y 로 휜다
        val spiderY = 0.8f * r
        val near = SpiderWebGeometry.tensionControl(0f, 0f, 600f, 0f, 300f, spiderY, r)
        assertTrue("거미 쪽(+y)으로 휜다", near.y > 0f)
        assertTrue("휨은 최대치(반지름 × TENSION_MAX_FACTOR) 이내", near.pull <= r * SpiderWebGeometry.TENSION_MAX_FACTOR + 1e-4f)
        assertTrue(near.pull > 0.02f * r)
        // 반대편(거미가 위쪽)이면 반대 방향으로 휜다
        val up = SpiderWebGeometry.tensionControl(0f, 0f, 600f, 0f, 300f, -spiderY, r)
        assertTrue(up.y < 0f)
        assertEquals(-near.y, up.y, 1e-3f)
        // 가닥에서 멀리 있으면 거의 휘지 않는다
        val far = SpiderWebGeometry.tensionControl(0f, 0f, 600f, 0f, 300f, 20f * r, r)
        assertTrue(far.pull < near.pull * 0.01f + 1e-5f)
        // 제어점은 중심·끝점 사이 중앙에서 수직으로만 움직인다(x 는 중앙 유지)
        assertEquals(300f, near.x, 1e-3f)
        // 휨은 스파이더가 더 가까울수록 크다(단, 0 에서는 0)
        val low = SpiderWebGeometry.tensionControl(0f, 0f, 600f, 0f, 300f, 0.05f * r, r)
        val mid = SpiderWebGeometry.tensionControl(0f, 0f, 600f, 0f, 300f, 0.5f * r, r)
        assertTrue(low.pull < mid.pull)
    }

    @Test
    fun `tension handles degenerate inputs safely`() {
        val zero = SpiderWebGeometry.tensionControl(10f, 10f, 10f, 10f, 50f, 50f, r)
        assertEquals(10f, zero.x, 1e-4f)
        assertEquals(0f, zero.pull, 0f)
        val noRadius = SpiderWebGeometry.tensionControl(0f, 0f, 600f, 0f, 300f, 50f, 0f)
        assertEquals(0f, noRadius.pull, 0f)
        assertEquals(300f, noRadius.x, 1e-3f)
    }

    @Test
    fun `web radius and spider pivot constants are sane`() {
        assertTrue(SpiderWebGeometry.WEB_RADIUS_HEIGHT_FACTOR in 0.45f..0.75f)
        assertTrue(SpiderWebGeometry.SPIDER_SIZE_FACTOR in 2.0f..3.2f)
        assertEquals(0.5f, SpiderWebGeometry.SPIDER_PIVOT_X, 1e-6f)
        assertTrue(SpiderWebGeometry.SPIDER_PIVOT_Y in 0.45f..0.7f)
        assertTrue(SpiderWebGeometry.ROTATION_RATE > 5f)
        // 장력 최대치가 거미 크기보다 과하지 않다
        assertTrue(SpiderWebGeometry.TENSION_MAX_FACTOR in 0.05f..0.3f)
        assertFalse(SpiderWebGeometry.WEB_FADE_SECONDS.isNaN())
        assertTrue(hypot(3.0, 4.0) == 5.0)
    }
}
