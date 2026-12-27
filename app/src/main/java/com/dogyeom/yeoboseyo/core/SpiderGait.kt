package com.dogyeom.yeoboseyo.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/**
 * v1.5.0 아장아장 걷기(보행 사이클) 수치 — 안드로이드 의존 없음.
 *
 *  - 이동 거리(dp)에 따라 누적되는 [walkPhase] 로 보행 리듬을 만든다(멈추면 위상이 멈춘다).
 *  - **좌우 교차 스쿼시·스트레치**: scaleX = 1 + 0.065·sin(phase)·e, scaleY = 1 − 0.055·sin(phase)·e
 *  - **통통 보행 틸트**: tiltDeg = 10°·sin(phase/2)·e — 속도가 빠를수록 경쾌하게, 멈추면 0° 로 부드럽게 수렴
 *  - **미세한 발걸음 바운스**: bobDp = 1.6dp·|sin(phase)|·e — 수직 축으로 톡톡
 *  - **가만히 멈추면** 제자리에서 1.5Hz 의 아주 은은한 호흡 맥동만 남는다([breathScale]).
 *  - 이동 중 진행 방향 뒤로 아주 은은한 작은 발자국·실크 점 2~3개가 0.35초간 남았다 사라진다([FootprintTrail]).
 *
 *  [energy] e ∈ 0..1 은 이동 속도에 비례해 오르고 멈추면 0 으로 수렴하는 보행 에너지다.
 */
object SpiderGaitSpec {
    /** 보행 한 사이클(2π) 당 이동 거리(dp). */
    const val STRIDE_DP = 22f

    /** 아주 빠른 드래그에서도 어지럽지 않게 보행 위상을 올리는 최대 속도(rad/s, ≈3.5Hz). */
    const val MAX_PHASE_RATE_RAD_S = 22f

    /** 좌우 교차 스쿼시·스트레치 진폭. */
    const val SQUASH_X_AMP = 0.065f
    const val SQUASH_Y_AMP = 0.055f

    /** 통통 보행 틸트 진폭(도). */
    const val TILT_DEG = 10f

    /** 미세한 발걸음 바운스(수직 축, dp). */
    const val BOB_DP = 1.6f

    /** 가만히 멈췄을 때의 은은한 호흡 맥동(1.5Hz). */
    const val IDLE_BREATH_HZ = 1.5f
    const val IDLE_BREATH_AMP = 0.018f

    /** 보행 에너지가 가득 차는 속도(dp/s) — 산책 속도(45~65dp/s)면 0.4~0.6, 드래그면 1. */
    const val FULL_ENERGY_SPEED_DP_S = 110f

    /** 에너지 오름/내림 low-pass 계수(1/s). */
    const val ENERGY_RISE_RATE = 14f
    const val ENERGY_DECAY_RATE = 9f

    /** 발자국·실크 점: 남는 시간(초), 간격(dp), 최대 개수, 반지름(dp), 알파. */
    const val FOOTPRINT_LIFE_SEC = 0.35f
    const val FOOTPRINT_SPACING_DP = 26f
    const val FOOTPRINT_MAX = 3
    const val FOOTPRINT_RADIUS_DP = 1.7f
    const val FOOTPRINT_ALPHA = 0.34f

    // ── v1.5.3: 다리 8개 진짜 교차 보행(메시 워프) ─────────────────
    /** 한쪽 다리 개수(앞→뒤 4쌍 = 8다리). */
    const val LEG_COUNT_PER_SIDE = 4
    /** 한 다리 앞뒤 스윙 진폭(비트맵 한 변 대비 비율) — ±4.5%. */
    const val LEG_SWING_FRAC = 0.045f
    /** 다리 바깥쪽 들어올림 진폭(비트맵 한 변 대비 비율). */
    const val LEG_LIFT_FRAC = 0.028f
    /** 정지(에너지 0)일 때도 남는 미세 떨림 배수. */
    const val LEG_IDLE_FRACTION = 0.15f
    /** 메시 격자: 6×6 정점(가로 5칸 × 세로 5칸) — 가운데 몸통(열 2·3)은 고정. */
    const val MESH_COLS = 6
    const val MESH_ROWS = 6
    /** 메시 정점의 비트맵 내 위치(0~1) — 가로 6열 · 세로 6행(안쪽 4행이 다리 4쌍). */
    val MESH_COL_FRAC = floatArrayOf(0f, 0.15f, 0.30f, 0.70f, 0.85f, 1f)
    val MESH_ROW_FRAC = floatArrayOf(0f, 0.20f, 0.40f, 0.60f, 0.80f, 1f)
    /** 메시 열별 스윙 전달 비율 — 다리 끝(바깥 열) 1.0 · 안쪽 열 0.20 · 몸통(열 2·3) 0. */
    val MESH_COL_AMP = floatArrayOf(1f, 0.75f, 0.20f, 0.20f, 0.75f, 1f)
}

/** 이동 중 뒤에 남는 작은 실크·발자국 점 하나(px). */
data class Footprint(
    val x: Float,
    val y: Float,
    val ageSec: Float = 0f
)

/** 보행 포즈 한 프레임. */
data class GaitPose(
    val phase: Float,
    val energy: Float,
    val scaleX: Float,
    val scaleY: Float,
    val tiltDeg: Float,
    val bobDp: Float,
    val breathScale: Float
)

object SpiderGait {
    private const val TWO_PI = 2.0 * PI

    /** 한 프레임에 진행되는 보행 위상(rad) — 이동 거리(dp)에 비례하되 최대 속도로 제한. */
    fun phaseStepRad(distanceDp: Float, dtSec: Float): Float {
        if (distanceDp <= 0f) return 0f
        val raw = (distanceDp / SpiderGaitSpec.STRIDE_DP) * TWO_PI.toFloat()
        val maxStep = if (dtSec > 0f) SpiderGaitSpec.MAX_PHASE_RATE_RAD_S * dtSec.coerceAtMost(0.05f) else Float.MAX_VALUE
        return raw.coerceAtMost(maxStep)
    }

    /** 이동 거리(dp)에 따라 누적되는 보행 위상(rad) — 4π(dt 안전)로 감아 정밀도 손실을 막는다. */
    fun advancePhase(phase: Float, distanceDp: Float, dtSec: Float): Float {
        val next = phase + phaseStepRad(distanceDp, dtSec)
        val period = (TWO_PI * 2.0).toFloat()
        return next % period
    }

    /** 이동 속도(dp/s) → 보행 에너지 0..1 low-pass. */
    fun energy(current: Float, speedDpPerSec: Float, dtSec: Float): Float {
        val cur = current.coerceIn(0f, 1f)
        if (dtSec <= 0f || dtSec.isNaN()) return cur
        val dt = dtSec.coerceAtMost(0.05f)
        val target = (speedDpPerSec / SpiderGaitSpec.FULL_ENERGY_SPEED_DP_S).coerceIn(0f, 1f)
        val rate = if (target > cur) SpiderGaitSpec.ENERGY_RISE_RATE else SpiderGaitSpec.ENERGY_DECAY_RATE
        val k = 1f - exp(-rate * dt)
        return (cur + (target - cur) * k).coerceIn(0f, 1f)
    }

    /** 좌우 교차 스쿼시(가로) — 1 ± 0.065. */
    fun scaleX(phase: Float, energy: Float): Float =
        1f + SpiderGaitSpec.SQUASH_X_AMP * sin(phase) * energy.coerceIn(0f, 1f)

    /** 좌우 교차 스트레치(세로) — 1 ∓ 0.055. */
    fun scaleY(phase: Float, energy: Float): Float =
        1f - SpiderGaitSpec.SQUASH_Y_AMP * sin(phase) * energy.coerceIn(0f, 1f)

    /** 통통 보행 틸트(도) — 10° · sin(phase/2) · e. 멈추면 0°. */
    fun tiltDeg(phase: Float, energy: Float): Float =
        SpiderGaitSpec.TILT_DEG * sin(phase * 0.5f) * energy.coerceIn(0f, 1f)

    /** 미세한 발걸음 바운스(dp) — 1.6dp · |sin(phase)| · e. */
    fun bobDp(phase: Float, energy: Float): Float =
        SpiderGaitSpec.BOB_DP * abs(sin(phase)) * energy.coerceIn(0f, 1f)

    /** 가만히 멈췄을 때만 남는 1.5Hz 은은한 호흡 맥동 — 이동 중(energy↑)에는 0. */
    fun breathScale(timeSec: Float, energy: Float): Float {
        val e = energy.coerceIn(0f, 1f)
        val idle = 1f - e
        return 1f + SpiderGaitSpec.IDLE_BREATH_AMP * sin(TWO_PI.toFloat() * SpiderGaitSpec.IDLE_BREATH_HZ * timeSec) * idle
    }

    /** 발자국 알파(0..FOOTPRINT_ALPHA) — 0.35초 동안 1 → 0. */
    fun footprintAlpha(ageSec: Float): Float {
        if (ageSec < 0f || ageSec >= SpiderGaitSpec.FOOTPRINT_LIFE_SEC) return 0f
        return SpiderGaitSpec.FOOTPRINT_ALPHA * (1f - ageSec / SpiderGaitSpec.FOOTPRINT_LIFE_SEC)
    }

    /** 한 프레임 포즈. */
    fun pose(phase: Float, energy: Float, timeSec: Float): GaitPose {
        val e = energy.coerceIn(0f, 1f)
        return GaitPose(
            phase = phase,
            energy = e,
            scaleX = scaleX(phase, e),
            scaleY = scaleY(phase, e),
            tiltDeg = tiltDeg(phase, e),
            bobDp = bobDp(phase, e),
            breathScale = breathScale(timeSec, e)
        )
    }

    // ── v1.5.3: 다리 8개 교차 보행 ──────────────────────────────

    /** 보행 에너지 → 다리 스윙 배율(0.15~1.0) — 멈춰도 0.15배 미세 떨림이 살아 있다. */
    fun legAmpScale(energy: Float): Float =
        SpiderGaitSpec.LEG_IDLE_FRACTION + (1f - SpiderGaitSpec.LEG_IDLE_FRACTION) * energy.coerceIn(0f, 1f)

    /**
     * v1.5.3: 다리 [legIndex](0=앞 ~ 3=뒤)의 위상 오프셋(rad) — 교차 4족 보행.
     * 왼쪽 L1·L3 / 오른쪽 R2·R4 가 0(한 조), 왼쪽 L2·L4 / 오른쪽 R1·R3 가 π(반대 조) — 180° 위상차.
     */
    fun legPhaseOffset(legIndex: Int, side: Int): Float {
        val idx = legIndex.coerceIn(0, SpiderGaitSpec.LEG_COUNT_PER_SIDE - 1)
        val s = if (side >= 0) 1 else 0
        return if ((idx + s) % 2 == 0) 0f else PI.toFloat()
    }

    /** v1.5.3: 다리 [legIndex] 의 앞뒤 스윙(비트맵 한 변 대비 비율, +y = 전진 — 눈이 +Y 를 본다). */
    fun legOffsetY(legIndex: Int, side: Int, phase: Float, energy: Float): Float =
        SpiderGaitSpec.LEG_SWING_FRAC * sin(phase + legPhaseOffset(legIndex, side)) * legAmpScale(energy)

    /** v1.5.3: 다리 바깥쪽 들어올림(비트맵 한 변 대비 비율, 0~LEG_LIFT_FRAC) — 앞으로 스윙할 때 살짝 든다. */
    fun legLiftX(legIndex: Int, side: Int, phase: Float, energy: Float): Float =
        SpiderGaitSpec.LEG_LIFT_FRAC * max(0f, cos(phase + legPhaseOffset(legIndex, side))) * legAmpScale(energy)

    /**
     * v1.5.3: 타란툴라 PNG 한 장을 6×6 메시로 휘어 **다리 8개가 실제로 사박사박 걷게** 만든다.
     *  - 몸통(가운데 열 2·3)과 맨 위·아래 행은 고정 → 몸통은 멀쩡, 다리만 앞뒤로 뻗었다 접힌다.
     *  - 왼쪽 바깥 열(0·1)과 오른쪽 바깥 열(4·5)의 안쪽 4행(r=1..4)이 각각 다리 0..3 을 맡는다.
     *  - [verts] 는 (MESH_COLS × MESH_ROWS × 2) 길이의 캔버스 좌표 배열(재사용).
     */
    fun buildLegMesh(verts: FloatArray, left: Float, top: Float, size: Float, phase: Float, energy: Float) {
        val cols = SpiderGaitSpec.MESH_COLS
        val rows = SpiderGaitSpec.MESH_ROWS
        for (r in 0 until rows) {
            val yFrac = SpiderGaitSpec.MESH_ROW_FRAC[r]
            val legIndex = r - 1
            for (c in 0 until cols) {
                val xFrac = SpiderGaitSpec.MESH_COL_FRAC[c]
                val idx = (r * cols + c) * 2
                var x = left + xFrac * size
                var y = top + yFrac * size
                if (legIndex in 0 until SpiderGaitSpec.LEG_COUNT_PER_SIDE && (c <= 1 || c >= 4)) {
                    val side = if (c <= 1) -1 else 1
                    val amp = SpiderGaitSpec.MESH_COL_AMP[c]
                    y += legOffsetY(legIndex, side, phase, energy) * amp * size
                    x += side * legLiftX(legIndex, side, phase, energy) * amp * size
                }
                verts[idx] = x
                verts[idx + 1] = y
            }
        }
    }
}

/**
 * 이동 중 뒤로 남는 작은 실크·발자국 점 궤적(최대 [SpiderGaitSpec.FOOTPRINT_MAX]개, 0.35초 수명).
 * [update] 로 거리(px)·시간(초)을 받아 일정 간격마다 점을 떨어뜨리고 오래된 점을 지운다.
 */
class FootprintTrail(private val density: Float = 1f) {
    var prints: List<Footprint> = emptyList()
        private set

    private var accumulatedPx: Float = 0f

    fun update(dtSec: Float, xPx: Float, yPx: Float, distancePx: Float) {
        val d = if (density > 0f) density else 1f
        if (dtSec > 0f && prints.isNotEmpty()) {
            prints = prints
                .map { it.copy(ageSec = it.ageSec + dtSec) }
                .filter { it.ageSec < SpiderGaitSpec.FOOTPRINT_LIFE_SEC }
        }
        if (distancePx <= 0f) return
        accumulatedPx += distancePx
        val spacingPx = SpiderGaitSpec.FOOTPRINT_SPACING_DP * d
        var guard = 0
        while (accumulatedPx >= spacingPx && guard < 8) {
            accumulatedPx -= spacingPx
            guard++
            prints = (prints + Footprint(xPx, yPx, 0f)).takeLast(SpiderGaitSpec.FOOTPRINT_MAX)
        }
    }

    fun clear() {
        prints = emptyList()
        accumulatedPx = 0f
    }
}
