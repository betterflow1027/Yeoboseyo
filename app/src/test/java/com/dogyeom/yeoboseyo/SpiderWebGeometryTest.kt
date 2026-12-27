package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.SpiderWebGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

/**
 * v1.3.0 → v1.5.0 드래그 거미 웹 변신 — 순수 기하·커브 테스트.
 *  - 변신 진행도(드래그 거리 / (R·1.6) smoothstep), 웹 알파(최대 0.96), 페이드아웃·모핑 복귀 커브
 *  - 회전 목표 각도(atan2 − 90° — 타란툴라는 눈이 아래(+Y)를 보므로), 최단 경로 low-pass 스무딩
 *  - 방사선 12가닥 · 오목 나선 8겹 비율, 장력 quadratic 제어점
 */
class SpiderWebGeometryTest {

    private val r = 70f

    // ── 진행도 · 알파 ─────────────────────────────────────

    @Test
    fun `drag progress is zero at start and reaches one at 2 radii`() {
        assertEquals(0f, SpiderWebGeometry.dragProgress(0f, r), 1e-6f)
        assertEquals(0f, SpiderWebGeometry.dragProgress(-10f, r), 1e-6f)
        val span = r * SpiderWebGeometry.DRAG_SPAN_FACTOR
        // v1.5.3: 1.6 → 2.0 — 장력 브릿지와 같이 쭈욱 늘어나다 끊어지는 쫀득함
        assertEquals(2.0f, SpiderWebGeometry.DRAG_SPAN_FACTOR, 1e-6f)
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
    fun `web alpha rises from 0 to a darker max of 0 point 96`() {
        // v1.5.0: "거미줄 조금만 더 짙게" — 최대 알파 0.85 → 0.96 (0.95 이상)
        assertTrue(SpiderWebGeometry.WEB_MAX_ALPHA >= 0.95f)
        assertEquals(0.96f, SpiderWebGeometry.WEB_MAX_ALPHA, 1e-6f)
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
    fun `target rotation faces the movement direction minus 90 degrees for the eyes down tarantula`() {
        // v1.5.0: 타란툴라 스킨은 귀여운 눈이 이미지 아래(+Y)를 향한다 → atan2(vy, vx) − 90°
        // 오른쪽(0°)으로 끌면 −90°(아래를 보던 눈이 오른쪽을 봄), 아래(90°)로 끌면 0°(그대로 아래),
        // 위(−90°)로 끌면 180°(거꾸로 — 눈이 위를 봄), 왼쪽(180°)으로 끌면 90°
        assertEquals(-90f, SpiderWebGeometry.targetRotationDeg(100f, 0f), 1e-3f)
        assertEquals(0f, SpiderWebGeometry.targetRotationDeg(0f, 100f), 1e-3f)
        assertEquals(180f, SpiderWebGeometry.targetRotationDeg(0f, -100f), 1e-3f)
        assertEquals(90f, SpiderWebGeometry.targetRotationDeg(-100f, 0f), 1e-3f)
        assertEquals(-45f, SpiderWebGeometry.targetRotationDeg(100f, 100f), 1e-3f)
        // 왼쪽 아래(135°)로 이동 → 45° 회전: 눈(0,1) → (−sin45, cos45) = 왼쪽 아래
        assertEquals(45f, SpiderWebGeometry.targetRotationDeg(-100f, 100f), 1e-3f)
        assertEquals(0f, SpiderWebGeometry.targetRotationDeg(0f, 0f), 1e-6f)
        // 눈(비트맵의 (0,+1))이 회전 뒤 정확히 이동 방향을 본다 — canvas 회전 행렬 검증
        for ((vx, vy) in listOf(1f to 0f, 0f to 1f, -1f to 0f, 0f to -1f, 1f to 1f, -1f to -1f, 1f to -1f)) {
            val deg = SpiderWebGeometry.targetRotationDeg(vx, vy)
            val rad = Math.toRadians(deg.toDouble())
            // canvas.rotate(θ): 화면 = (x·cosθ − y·sinθ, x·sinθ + y·cosθ); 로컬 눈 (0, 1) → (−sinθ, cosθ)
            val ex = -kotlin.math.sin(rad).toFloat()
            val ey = kotlin.math.cos(rad).toFloat()
            val len = kotlin.math.hypot(vx.toDouble(), vy.toDouble()).toFloat()
            assertEquals("vx=$vx vy=$vy eyeX", vx / len, ex, 1e-4f)
            assertEquals("vx=$vx vy=$vy eyeY", vy / len, ey, 1e-4f)
        }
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
    fun `walking tilt replaces the old wobble as a plus minus 10 degree sinusoid driven by gait phase`() {
        // v1.5.0: 걷기 흔들림은 SpiderGait 가 맡는다 — tiltDeg = 10° · sin(phase/2) · energy
        assertEquals(10f, com.dogyeom.yeoboseyo.core.SpiderGaitSpec.TILT_DEG, 1e-6f)
        assertEquals(0f, com.dogyeom.yeoboseyo.core.SpiderGait.tiltDeg(0f, 1f), 1e-5f)
        val halfPi = (Math.PI / 2).toFloat()
        assertEquals(10f, com.dogyeom.yeoboseyo.core.SpiderGait.tiltDeg(halfPi * 2f, 1f), 1e-3f)
        assertEquals(-10f, com.dogyeom.yeoboseyo.core.SpiderGait.tiltDeg(halfPi * 2f * 3f, 1f), 1e-2f)
        assertEquals(0f, com.dogyeom.yeoboseyo.core.SpiderGait.tiltDeg(halfPi, 0f), 1e-6f)
        for (i in 0..200) {
            val w = com.dogyeom.yeoboseyo.core.SpiderGait.tiltDeg(i * 0.0137f, 1f)
            assertTrue(abs(w) <= com.dogyeom.yeoboseyo.core.SpiderGaitSpec.TILT_DEG + 1e-4f)
        }
    }

    // ── 웹 배치 ───────────────────────────────────────────

    @Test
    fun `web has 12 radial strands evenly spread over the full 360 degrees`() {
        assertTrue(SpiderWebGeometry.RADIAL_COUNT in 10..12)
        assertEquals(12, SpiderWebGeometry.RADIAL_COUNT)
        val angles = SpiderWebGeometry.radialAngles360()
        assertEquals(SpiderWebGeometry.RADIAL_COUNT, angles.size)
        // 360° 균등 분배 — 이웃 간격이 모두 같고 합이 360°
        val gap = angles[1] - angles[0]
        assertEquals(30f, gap, 1e-4f)
        for (i in 0 until angles.size - 1) {
            assertEquals(gap, angles[i + 1] - angles[i], 1e-3f)
        }
        assertEquals(360f, angles.last() - angles.first() + gap, 1e-3f)
        // v1.4.0: 반쪽 부채꼴이 아니라 사방(수평·수직 포함)으로 뻗는다
        for (cardinal in floatArrayOf(0f, 90f, 180f, 270f)) {
            assertTrue("$cardinal° 가닥이 있다", angles.any { abs((it - cardinal + 720f) % 360f) < 1e-3f })
        }
        // 시작 각도를 바꾸면 전체가 회전한다
        val rotated = SpiderWebGeometry.radialAngles360(15f)
        assertEquals(15f, rotated.first(), 1e-4f)
        assertEquals(345f, rotated.last(), 1e-4f)
        // 범위 밖의 가시성: 12가닥이면 반대 방향(-180 차이) 쌍이 6개 생긴다
        var oppositePairs = 0
        for (a in angles) {
            if (angles.any { abs(abs(a - it) - 180f) < 1e-3f }) oppositePairs++
        }
        assertEquals(12, oppositePairs)
    }

    @Test
    fun `web has 8 concave rings that grow monotonically from center to rim`() {
        assertTrue(SpiderWebGeometry.RING_COUNT in 7..9)
        assertEquals(8, SpiderWebGeometry.RING_COUNT)
        val rings = SpiderWebGeometry.ringFractions()
        assertEquals(SpiderWebGeometry.RING_COUNT, rings.size)
        assertTrue(rings.first() in 0.10f..0.30f)
        assertTrue(rings.last() >= 0.95f && rings.last() <= 1f)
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

    // ── v1.4.0 풀 🕸 웹: 중심 편향 · 화면 끝까지 덮는 반지름 ──

    @Test
    fun `full web center is biased from the dock anchor toward the screen center`() {
        val w = 1080f
        val h = 2400f
        // 오른쪽 벽 앵커(1080, 1200) → 화면 중앙 쪽(왼쪽)으로 CENTER_BIAS 만큼 당긴다
        val c = SpiderWebGeometry.webCenter(1080f, 1200f, w, h)
        assertEquals(w * 0.5f + (w - w * 0.5f) * (1f - SpiderWebGeometry.CENTER_BIAS), c[0], 1e-2f)
        assertEquals(1200f, c[1], 1e-2f)
        assertTrue("앵커보다 화면 중앙에 가깝다", abs(c[0] - w * 0.5f) < abs(1080f - w * 0.5f))
        // 화면 중앙 앵커는 그대로 중앙
        val mid = SpiderWebGeometry.webCenter(w * 0.5f, h * 0.5f, w, h)
        assertEquals(w * 0.5f, mid[0], 1e-2f)
        assertEquals(h * 0.5f, mid[1], 1e-2f)
        assertTrue(SpiderWebGeometry.CENTER_BIAS in 0.15f..0.5f)
    }

    @Test
    fun `cover radius reaches every screen corner and never exceeds the screen diagonal`() {
        val w = 1080f
        val h = 2400f
        val diag = hypot(w.toDouble(), h.toDouble()).toFloat()
        // 중심이 모서리에 있으면 coverR == hypot(screenW, screenH)
        assertEquals(diag, SpiderWebGeometry.coverRadius(0f, 0f, w, h), 1e-2f)
        assertEquals(diag, SpiderWebGeometry.coverRadius(w, h, w, h), 1e-2f)
        // 화면 중앙이면 가장 먼 모서리 = 대각선의 절반
        val center = SpiderWebGeometry.coverRadius(w * 0.5f, h * 0.5f, w, h)
        assertEquals(diag * 0.5f, center, 1e-2f)
        // 임의의 점: 네 모서리 중 가장 먼 거리와 정확히 같고, 대각선 이하
        val cx = 702f
        val cy = 930f
        val corners = floatArrayOf(
            hypot(cx.toDouble(), cy.toDouble()).toFloat(),
            hypot((w - cx).toDouble(), cy.toDouble()).toFloat(),
            hypot(cx.toDouble(), (h - cy).toDouble()).toFloat(),
            hypot((w - cx).toDouble(), (h - cy).toDouble()).toFloat()
        )
        val cover = SpiderWebGeometry.coverRadius(cx, cy, w, h)
        assertEquals(corners.max(), cover, 1e-2f)
        assertTrue(cover <= diag + 1e-2f)
        // coverR 이면 모든 모서리가 웹 반지름 안에 들어온다
        for (corner in corners) assertTrue(corner <= cover + 1e-2f)
    }

    @Test
    fun `web radius grows from 0 point 55 of cover radius to the full cover radius`() {
        val cover = 1500f
        assertEquals(0.55f, SpiderWebGeometry.WEB_START_RADIUS, 1e-4f)
        assertEquals(cover * 0.55f, SpiderWebGeometry.webRadiusAt(0f, cover), 1e-3f)
        assertEquals(cover, SpiderWebGeometry.webRadiusAt(1f, cover), 1e-3f)
        var prev = -1f
        for (i in 0..20) {
            val r = SpiderWebGeometry.webRadiusAt(i / 20f, cover)
            assertTrue(r >= prev)
            prev = r
        }
        // 범위 밖은 클램프
        assertEquals(cover * 0.55f, SpiderWebGeometry.webRadiusAt(-3f, cover), 1e-3f)
        assertEquals(cover, SpiderWebGeometry.webRadiusAt(9f, cover), 1e-3f)
    }

    @Test
    fun `intersection points sit on the strands and rings of the web`() {
        val cx = 500f
        val cy = 900f
        val webR = 1200f
        // 링 비율 1.0 × 0° 가닥 = 중심에서 오른쪽으로 webR
        val p0 = SpiderWebGeometry.intersection(cx, cy, webR, 0f, 1f)
        assertEquals(cx + webR, p0.x, 1e-2f)
        assertEquals(cy, p0.y, 1e-2f)
        // 90° 가닥은 아래쪽(+y), 반지름은 webR × 링 비율
        val p1 = SpiderWebGeometry.intersection(cx, cy, webR, 90f, 0.5f)
        assertEquals(cx, p1.x, 1e-2f)
        assertEquals(cy + webR * 0.5f, p1.y, 1e-2f)
        // 링 비율 × webR 이 정확히 중심에서의 거리
        for (a in SpiderWebGeometry.radialAngles360()) {
            for (f in SpiderWebGeometry.ringFractions()) {
                val p = SpiderWebGeometry.intersection(cx, cy, webR, a, f)
                assertEquals(webR * f, hypot((p.x - cx).toDouble(), (p.y - cy).toDouble()).toFloat(), 1e-1f)
            }
        }
    }

    @Test
    fun `silk line is visible only while flying to the wall after release`() {
        // 드래그 중에는 꼬리 실크 없음
        assertFalse(SpiderWebGeometry.silkVisible(dragging = true, inFlight = false, landed = false))
        // 손을 떼고 날아가는 동안에만
        assertTrue(SpiderWebGeometry.silkVisible(dragging = false, inFlight = true, landed = false))
        // 착지하면 사라진다
        assertFalse(SpiderWebGeometry.silkVisible(dragging = false, inFlight = true, landed = true))
        assertFalse(SpiderWebGeometry.silkVisible(dragging = false, inFlight = false, landed = true))
        assertFalse(SpiderWebGeometry.silkVisible(dragging = false, inFlight = false, landed = false))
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
