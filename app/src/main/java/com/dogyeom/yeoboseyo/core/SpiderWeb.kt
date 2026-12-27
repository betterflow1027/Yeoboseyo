package com.dogyeom.yeoboseyo.core

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/**
 * v1.4.0 → v1.5.0 드래그 거미 웹 변신 — 순수 기하·애니메이션 커브 (안드로이드 의존 없음).
 *
 *  - 물방울을 끌면 드래그 거리 `dragDist / (R · 2.2)` 를 0..1 로 클램프한 뒤 smoothstep 으로 이징해
 *    물방울+펄스 ↔ 타란툴라 크로스페이드 진행도([dragProgress]) 로 쓴다.
 *  - 거미 웹 알파는 진행도 0 → [WEB_MAX_ALPHA](v1.5.0: 0.96 — 조금 더 짙게) 로 진해지고, 착지 뒤
 *    [WEB_FADE_SECONDS](0.45초)에 걸쳐 [webFade] 로 스르륵 사라진다. 거미 → 물방울 모핑 복귀는 [MORPH_BACK_SECONDS](0.16초).
 *  - 타란툴라(레드니·사파이어 블루)는 **눈이 이미지 아래쪽(+Y)을 향하므로** 이동 방향 ([targetRotationDeg])은
 *    `atan2(vy, vx) − 90°` 로 회전한다. 방향은 low-pass([smoothRotationDeg]) 로 따라가고,
 *    걷기 틸트·스쿼시·바운스는 [SpiderGait] 가 맡는다.
 *  - **풀 🕸 웹**: 도킹 앵커를 화면 중앙 쪽으로 [CENTER_BIAS] 만큼 당긴 편향점([webCenter])을 중심으로
 *    방사선 [RADIAL_COUNT](12)가닥(360° 균등) + 오목한 동심 나선 [RING_COUNT](8)겹이 화면 네 모서리까지 닿는
 *    [coverRadius](≤ hypot(screenW, screenH)) 안에서 펼쳐진다. 거미와 가까운 가닥은 [tensionControl] 제어점으로
 *    살짝 장력 있게 휜다(quadratic bezier).
 */
object SpiderWebGeometry {

    /** 변신 진행도 기준 거리 = 버블 반지름 × 이 값 (dragDist / (R · 2.0)) — v1.5.3: 1.6 → 2.0, 장력 브릿지와 같이 쭈욱 늘어나다 끊어지는 쫀득함. */
    const val DRAG_SPAN_FACTOR = 2.0f

    /** 거미 웹 최대 알파 (v1.5.0: 0.85 → 0.96 — "거미줄 조금만 더 짙게"). */
    const val WEB_MAX_ALPHA = 0.96f

    /** 방사형 실 가닥 수 (360° 균등 12가닥 — 요구 범위 10~12). */
    const val RADIAL_COUNT = 12

    /** 오목한 동심 나선 겹 수 (요구 범위 7~9). */
    const val RING_COUNT = 8

    /** 첫 방사 가닥의 각도(도) — 30° 간격이라 수평(0°·180°)·수직(±90°) 가닥이 모두 있다. */
    const val RADIAL_START_DEG = 0f

    /** 웹 중심을 도킹 앵커에서 화면 중앙 쪽으로 당기는 비율(0 = 앵커 그대로, 1 = 화면 중앙). */
    const val CENTER_BIAS = 0.30f

    /** 링이 가닥 사이에서 중심 쪽으로 오므라드는 정도(그 링 반지름 대비). */
    const val RING_SAG = 0.80f

    /** 착지 후 거미 웹이 스르륵 사라지는 시간(초, 요구 범위 0.35~0.45). */
    const val WEB_FADE_SECONDS = 0.45f

    /** 착지 순간 거미 → 물방울+펄스로 모핑 복귀하는 시간(초). */
    const val MORPH_BACK_SECONDS = 0.16f

    /** 회전 low-pass 계수(1/s) — v1.5.3: 24 → 18, 한 박자 여유 있게 부드럽게 따라온다. */
    const val ROTATION_RATE = 18f

    /** v1.5.3: 뽑혀 나오는 동안의 타란툴라 스케일(0.55 → 0.92)과 시작 알파(0.2 → 1.0). */
    const val SPIDER_START_SCALE = 0.55f
    const val SPIDER_PULL_SCALE = 0.92f
    const val SPIDER_START_ALPHA = 0.2f
    /** 뽑힘 알파가 0.2 → 1.0 으로 차오르는 최소 진행도 기울기. */
    const val PULL_ALPHA_RAMP = 0.25f
    /** v1.5.3: `톡!` 끊긴 직후 탄성 팝인 — scale 0.88 → 1.12 → 1.0, 0.18초. */
    const val SPIDER_POP_START = 0.88f
    const val SPIDER_POP_PEAK = 1.12f
    const val SPIDER_POP_SECONDS = 0.18f
    /** 팝인 오버슈트(1.12)까지 가는 비율(0.42) — 그 뒤 나머지 시간에 1.0 으로 안진다. */
    const val SPIDER_POP_UP_FRACTION = 0.42f

    /** 장력으로 휘는 제어점 최대 이동(반지름 대비). */
    const val TENSION_MAX_FACTOR = 0.16f

    /** 장력이 미치는 가닥 수직 거리 폭(반지름 대비). */
    const val TENSION_REACH_FACTOR = 2.0f

    /** 이 수직 거리(반지름 대비)에서 장력 휨이 최대가 된다. */
    const val TENSION_FULL_FACTOR = 0.85f

    /** 거미 비트맵 한 변 = 반지름 × 이 값. */
    const val SPIDER_SIZE_FACTOR = 2.6f

    /** 비트맵 회전 피벗(0~1) — 거미 몸통(두흉부+복부) 중심. */
    const val SPIDER_PIVOT_X = 0.50f
    const val SPIDER_PIVOT_Y = 0.585f

    /** 웹 반지름 성장 시작 비율(진행도 0 → WEB_START_RADIUS·coverR, 진행도 1 → 1.0·coverR). */
    const val WEB_START_RADIUS = 0.55f

    /** 링 반지름 비율(중심 → 바깥, 촘촘한 오목 나선 8겹). */
    private val RING_FRACTIONS =
        floatArrayOf(0.14f, 0.27f, 0.40f, 0.54f, 0.68f, 0.81f, 0.92f, 1.00f)

    private fun smoothstep(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    // ── 진행도 · 알파 · 페이드 ───────────────────────────────

    /**
     * 드래그 거리(px) → 변신 진행도 0..1.
     * `dragDist / (R · 2.2)` 를 0..1 로 클램프한 뒤 smoothstep 으로 부드럽게 이징한다.
     */
    fun dragProgress(dragDistPx: Float, radiusPx: Float): Float {
        if (radiusPx <= 0f || dragDistPx <= 0f) return 0f
        return smoothstep(dragDistPx / (radiusPx * DRAG_SPAN_FACTOR))
    }

    /** 진행도에 따른 거미 웹 알파 (0 → [WEB_MAX_ALPHA]). */
    fun webAlpha(progress: Float): Float = progress.coerceIn(0f, 1f) * WEB_MAX_ALPHA

    /** 착지 후 경과 시간(초)에 따른 웹 페이드아웃 배수 (1 → 0, ease). */
    fun webFade(elapsedSec: Float): Float = 1f - smoothstep(elapsedSec / WEB_FADE_SECONDS)

    /** 착지 후 경과 시간(초)에 따른 거미 → 물방울 모핑 복귀 배수 (1 → 0, ease). */
    fun morphBack(elapsedSec: Float): Float = 1f - smoothstep(elapsedSec / MORPH_BACK_SECONDS)

    /** 실크 라인은 드래그 중에는 없다 — 손을 떼고 벽으로 날아가는 동안(착지 전)에만 보인다. */
    fun silkVisible(dragging: Boolean, inFlight: Boolean, landed: Boolean): Boolean =
        inFlight && !landed && !dragging

    // ── v1.5.3: 물방울에서 타란툴라가 뽑혀 나오기 ─────────────────

    /** 당기는 동안의 스케일 0.55 → 0.92 — 물방울 중심에서 매끈하게 드러난다. */
    fun pullOutScale(morph: Float): Float {
        val c = morph.coerceIn(0f, 1f)
        return SPIDER_START_SCALE + (SPIDER_PULL_SCALE - SPIDER_START_SCALE) * c
    }

    /** 당기는 동안의 알파 0.2 → 1.0(맨 처음 0.25 구간은 0 에서 부드럽게 차오른다 — 착지 모핑 복귀도 0 으로 수렴). */
    fun pullOutAlpha(morph: Float): Float {
        val c = morph.coerceIn(0f, 1f)
        val ramp = (c / PULL_ALPHA_RAMP).coerceIn(0f, 1f)
        val ss = ramp * ramp * (3f - 2f * ramp)
        return (SPIDER_START_ALPHA + (1f - SPIDER_START_ALPHA) * c) * ss
    }

    /** 착지·비행 모핑 복귀 스케일 0.55 → 1.0 (기존 v1.3.0 곡선). */
    fun landingScale(morph: Float): Float {
        val c = morph.coerceIn(0f, 1f)
        return SPIDER_START_SCALE + (1f - SPIDER_START_SCALE) * c
    }

    /**
     * v1.5.3: `톡!` 끊긴 직후 탄성 팝인 — 0(0.88) → 0.42(1.12 오버슈트) → 1(1.0), 0.18초.
     * 앞 구간은 ease-out cubic 으로 확 튀어나오고, 뒤 구간은 smoothstep 으로 안진다.
     */
    fun popInScale(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        return if (p < SPIDER_POP_UP_FRACTION) {
            val t = p / SPIDER_POP_UP_FRACTION
            val inv = 1f - t
            val e = 1f - inv * inv * inv
            SPIDER_POP_START + (SPIDER_POP_PEAK - SPIDER_POP_START) * e
        } else {
            val t = (p - SPIDER_POP_UP_FRACTION) / (1f - SPIDER_POP_UP_FRACTION)
            val s = t * t * (3f - 2f * t)
            SPIDER_POP_PEAK + (1f - SPIDER_POP_PEAK) * s
        }
    }

    // ── 회전 ────────────────────────────────────────────────

    /**
     * 이동 방향 성분 (vx, vy) → 타란툴라 회전 각도(도).
     * v1.5.0 타란툴라 스킨은 **귀여운 눈이 이미지 아래쪽(+Y)을 향하므로** `atan2(vy, vx) − 90°` 로
     * 눈이 정면으로 이동 방향을 본다(오른쪽 이동 vx>0, vy=0 → −90° → 아래를 보던 눈이 오른쪽을 봄).
     * 결과는 −180..180 으로 정규화한다.
     */
    fun targetRotationDeg(vx: Float, vy: Float): Float {
        if (vx == 0f && vy == 0f) return 0f
        val raw = Math.toDegrees(atan2(vy.toDouble(), vx.toDouble())).toFloat() - 90f
        return normalizeDeg(raw)
    }

    /** 각도를 −180..180 범위로 정규화(−180 은 180 으로). */
    fun normalizeDeg(deg: Float): Float {
        var d = deg % 360f
        if (d > 180f) d -= 360f
        if (d <= -180f) d += 360f
        return d
    }

    /** 최단 경로(−180..180]로 감싼 각도 차이. */
    fun angleDeltaDeg(fromDeg: Float, toDeg: Float): Float {
        var d = (toDeg - fromDeg) % 360f
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        return d
    }

    /**
     * 회전 low-pass 스무딩 — `alpha = 1 - exp(-rate · dt)` 만큼 최단 경로로 target 쪽으로 수렴한다.
     * 입력은 0~0.05초로 잘라 프레임이 밀려도 튀지 않는다. 결과는 −180..180 으로 정규화.
     */
    fun smoothRotationDeg(
        currentDeg: Float,
        targetDeg: Float,
        dtSec: Float,
        rate: Float = ROTATION_RATE
    ): Float {
        if (dtSec <= 0f || dtSec.isNaN()) return currentDeg
        val dt = dtSec.coerceAtMost(0.05f)
        val k = 1f - exp(-rate * dt)
        val next = currentDeg + angleDeltaDeg(currentDeg, targetDeg) * k
        return ((next + 540f) % 360f) - 180f
    }

    // ── 풀 🕸 웹 기하 ───────────────────────────────────────

    /** 웹 중심 — 도킹 앵커를 화면 중앙 쪽으로 [CENTER_BIAS] 만큼 당긴 편향점. 반환 [cx, cy]. */
    fun webCenter(anchorX: Float, anchorY: Float, screenW: Float, screenH: Float): FloatArray {
        val bx = anchorX + (screenW * 0.5f - anchorX) * CENTER_BIAS
        val by = anchorY + (screenH * 0.5f - anchorY) * CENTER_BIAS
        return floatArrayOf(bx, by)
    }

    /**
     * 웹이 화면 네 모서리 끝까지 닿는 최대 반지름 = 중심에서 가장 먼 모서리까지의 거리.
     * 항상 `hypot(screenW, screenH)` 이하이고, 중심이 모서리에 있을 때 정확히 그 값이 된다.
     */
    fun coverRadius(cx: Float, cy: Float, screenW: Float, screenH: Float): Float {
        val dx = max(cx, screenW - cx).coerceAtLeast(0f)
        val dy = max(cy, screenH - cy).coerceAtLeast(0f)
        return hypot(dx.toDouble(), dy.toDouble()).toFloat()
    }

    /** 360° 균등 방사 가닥 각도(도). */
    fun radialAngles360(startDeg: Float = RADIAL_START_DEG, count: Int = RADIAL_COUNT): FloatArray {
        val n = count.coerceAtLeast(1)
        return FloatArray(n) { i -> startDeg + 360f * i / n }
    }

    /** 링 반지름 비율(0..1, 단조 증가) — 중심 쪽은 촘촘하고 바깥으로 넓어지는 오목 나선. */
    fun ringFractions(count: Int = RING_COUNT): FloatArray {
        if (count == RING_COUNT) return RING_FRACTIONS.copyOf()
        val n = count.coerceAtLeast(1)
        return FloatArray(n) { i -> 0.14f + 0.86f * (i + 1f) / n }
    }

    /** 진행도에 따른 웹 반지름 — coverR 의 [WEB_START_RADIUS] ~ 1.0 배. */
    fun webRadiusAt(progress: Float, coverR: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        return coverR * (WEB_START_RADIUS + (1f - WEB_START_RADIUS) * p)
    }

    /** 웹 위의 한 점(가닥 각도 × 링 비율). */
    data class WebPoint(val x: Float, val y: Float)

    /** 가닥 i × 링 j 의 교차점(px). */
    fun intersection(
        cx: Float,
        cy: Float,
        webR: Float,
        strandDeg: Float,
        ringFraction: Float
    ): WebPoint {
        val rad = Math.toRadians(strandDeg.toDouble())
        val rr = webR * ringFraction
        return WebPoint(cx + rr * cos(rad).toFloat(), cy + rr * sin(rad).toFloat())
    }

    /**
     * 방사형 실(중심 A → 끝 B)의 장력 휘어짐 — 거미 S 가 가닥 옆으로 가까울수록 그쪽으로 휜다.
     * 반환점은 이차 베지어(A, 제어점, B)의 제어점이다.
     *  - 거미가 가닥 위에 정확히 있으면(수직 거리 0) 휨 0 (가닥은 곧게 당겨짐).
     *  - 수직 거리 [TENSION_FULL_FACTOR]·R 부근에서 최대 [TENSION_MAX_FACTOR]·R, 멀어지면 지수적으로 0.
     */
    fun tensionControl(
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float,
        sx: Float,
        sy: Float,
        radiusPx: Float
    ): TensionPoint {
        val midX = (ax + bx) * 0.5f
        val midY = (ay + by) * 0.5f
        if (radiusPx <= 0f) return TensionPoint(midX, midY, 0f)
        val wx = bx - ax
        val wy = by - ay
        val len = hypot(wx.toDouble(), wy.toDouble()).toFloat()
        if (len < 1e-3f) return TensionPoint(midX, midY, 0f)
        val nx = -wy / len
        val ny = wx / len
        val dx = sx - midX
        val dy = sy - midY
        val perp = dx * nx + dy * ny
        val dist = abs(perp)
        val falloff = exp(-(dist / (radiusPx * TENSION_REACH_FACTOR)).pow(2))
        val strain = (dist / (radiusPx * TENSION_FULL_FACTOR)).coerceIn(0f, 1f)
        val mag = radiusPx * TENSION_MAX_FACTOR * falloff * strain
        val sign = if (perp >= 0f) 1f else -1f
        return TensionPoint(midX + nx * sign * mag, midY + ny * sign * mag, mag)
    }

    /** 장력으로 휜 가닥의 이차 베지어 제어점과 휨 크기(px). */
    data class TensionPoint(val x: Float, val y: Float, val pull: Float)
}

/**
 * v1.4.0 손가락 밖으로 거미 기어나오기 — 터치 지점 대비 거미의 시각적 오프셋(안드로이드 의존 없음).
 *
 *  - 기본은 손가락 위쪽 `-44dp`([BASE_OFFSET_DP]) + 드래그 방향 성분(`dirX·16dp, dirY·10dp`).
 *  - 결과 벡터의 크기는 항상 [MIN_MAGNITUDE_DP]~[MAX_MAGNITUDE_DP](42~48dp) 로 맞춘다.
 *  - low-pass([smooth]) 로 부드럽게 따라가고, 손을 떼면 목표가 0 이 되어 벽 착지 위치로 합쳐진다.
 *  - [clampToScreen] 으로 거미 시각 중심이 화면 밖으로 나가지 않게 오프셋을 줄인다.
 */
object SpiderOffsetGeometry {

    /** 기본 오프셋 y(dp) — 손가락 위쪽. v1.5.3: 44 → 68, 엄지에 가리지 않고 또렷하게 보인다. */
    const val BASE_OFFSET_DP = -68f

    /** 드래그 방향 성분 배율(dp). */
    const val DIR_X_DP = 16f
    const val DIR_Y_DP = 10f

    /** 오프셋 크기 범위(dp). v1.5.3: 42~48 → 66~70. */
    const val MIN_MAGNITUDE_DP = 66f
    const val MAX_MAGNITUDE_DP = 70f

    /** 드래그 방향 단위 벡터 low-pass 계수(1/s). v1.5.3: 24 → 17 — 부드럽게 방향을 따라간다. */
    const val DIR_SMOOTH_RATE = 17f

    /** 드래그 중 오프셋 low-pass 계수(1/s). v1.5.3: 38 → 28 — 한 박자 늦지 않으면서 부드럽게. */
    const val SMOOTH_RATE = 28f

    /** 손을 뗀 뒤 0 으로 돌아가는 low-pass 계수(1/s). v1.5.3: 28 → 22. */
    const val RETURN_RATE = 22f

    // ── v1.5.3: 손가락 정지 시 주변 맴돌기(Orbit) ─────────────────

    /** 맴돌기 궤도 반지름(dp) — 손가락과의 간격 68dp. */
    const val ORBIT_RADIUS_DP = 68f
    /** 궤도 각속도(rad/s) — 천천히 아장아장. */
    const val ORBIT_SPEED_RAD_S = 1.4f
    /** 손가락이 거의 멈춰 있다고 보는 시간(초) — 이 이상 멈추면 궤도를 돈다. */
    const val ORBIT_STILL_SEC = 0.25f
    /** 정지 판정 이동량(dp) — 0.25초 동안 이 값 미만(평균 24dp/s)이면 거의 멈춘 것. */
    const val ORBIT_STILL_MOVE_DP = 6f
    /** 이만큼 거미가 뽑혀 나왔을 때만 궤도를 돈다(진행도 0.85 = 약 1.5R 당김). */
    const val ORBIT_MIN_MORPH = 0.85f

    /** 정지 판정 평균 속도 임계(dp/s) = 6dp / 0.25초 = 24dp/s. */
    val ORBIT_STILL_SPEED_DP_S: Float get() = ORBIT_STILL_MOVE_DP / ORBIT_STILL_SEC

    /** 궤도 위의 오프셋(dp) — [angleRad] 방향으로 반지름 68dp. */
    fun orbitOffsetDp(angleRad: Float, radiusDp: Float = ORBIT_RADIUS_DP): FloatArray =
        floatArrayOf(cos(angleRad) * radiusDp, sin(angleRad) * radiusDp)

    /** 궤도 접선 속도(dp/s) — 거미 회전 목표(`atan2(vy, vx) − 90°`)에 그대로 넣는다. */
    fun orbitVelocityDp(
        angleRad: Float,
        omegaRadS: Float = ORBIT_SPEED_RAD_S,
        radiusDp: Float = ORBIT_RADIUS_DP
    ): FloatArray = floatArrayOf(-sin(angleRad) * radiusDp * omegaRadS, cos(angleRad) * radiusDp * omegaRadS)

    /** 프레임 한 번의 정지 시간 누적 — 속도가 [ORBIT_STILL_SPEED_DP_S] 미만이면 dt 만큼 쌓고, 움직이면 0 으로 되돌린다. */
    fun orbitStillSec(current: Float, speedDpPerSec: Float, dtSec: Float): Float {
        if (dtSec <= 0f || dtSec.isNaN()) return current
        val dt = dtSec.coerceAtMost(0.05f)
        return if (speedDpPerSec < ORBIT_STILL_SPEED_DP_S) (current + dt).coerceAtMost(60f) else 0f
    }

    /** 궤도 모드로 들어갈 조건 — 0.25초 이상 거의 멈춰 있고 거미가 뽑혀 나온 상태. */
    fun orbitShouldEngage(stillSec: Float, morph: Float): Boolean =
        stillSec >= ORBIT_STILL_SEC && morph >= ORBIT_MIN_MORPH

    /** 궤도 각도 한 프레임 진행(rad). */
    fun orbitAngleStep(
        angleRad: Float,
        dtSec: Float,
        omegaRadS: Float = ORBIT_SPEED_RAD_S
    ): Float {
        if (dtSec <= 0f || dtSec.isNaN()) return angleRad
        return angleRad + omegaRadS * dtSec.coerceAtMost(0.05f)
    }

    /**
     * 정규화 전 드래그 방향 (dirX, dirY) → 목표 오프셋(dp) [ox, oy].
     * 방향이 0 이면 위쪽 기본 오프셋(0, -44dp). 크기는 항상 42~48dp.
     */
    fun targetOffsetDp(dirX: Float, dirY: Float): FloatArray {
        val len = hypot(dirX.toDouble(), dirY.toDouble()).toFloat()
        val ux = if (len > 1e-4f) dirX / len else 0f
        val uy = if (len > 1e-4f) dirY / len else 0f
        val rawX = ux * DIR_X_DP
        val rawY = BASE_OFFSET_DP + uy * DIR_Y_DP
        val mag = hypot(rawX.toDouble(), rawY.toDouble()).toFloat()
        if (mag < 1e-4f) return floatArrayOf(0f, BASE_OFFSET_DP)
        val clamped = mag.coerceIn(MIN_MAGNITUDE_DP, MAX_MAGNITUDE_DP)
        val k = clamped / mag
        return floatArrayOf(rawX * k, rawY * k)
    }

    /** 스칼라 low-pass — `alpha = 1 - exp(-rate·dt)`, dt 는 0~0.05초로 자른다. */
    fun smooth(current: Float, target: Float, dtSec: Float, rate: Float): Float {
        if (dtSec <= 0f || dtSec.isNaN()) return current
        val dt = dtSec.coerceAtMost(0.05f)
        val k = 1f - exp(-rate * dt)
        return current + (target - current) * k
    }

    /**
     * 거미 시각 중심(touch + offset)이 화면 [marginPx, screenW-marginPx] × [marginPx, screenH-marginPx]
     * 안에 머물도록 오프셋을 줄여 반환한다(px, [ox, oy]).
     */
    fun clampToScreen(
        touchX: Float,
        touchY: Float,
        offX: Float,
        offY: Float,
        screenW: Float,
        screenH: Float,
        marginPx: Float
    ): FloatArray {
        val vx = (touchX + offX).coerceIn(marginPx, max(marginPx, screenW - marginPx))
        val vy = (touchY + offY).coerceIn(marginPx, max(marginPx, screenH - marginPx))
        return floatArrayOf(vx - touchX, vy - touchY)
    }
}
