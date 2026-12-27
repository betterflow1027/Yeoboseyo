package com.dogyeom.yeoboseyo.core

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/**
 * v1.5.4 가끔 안에 숨어 있다 다리 끝이 꼼지락거리는 이스터에그 — 한 프레임 포즈(순수 데이터).
 *
 *  - [active] 지금 꼼지락 중인지 · [progress] 0(내밀기 시작) → 1(쏙 들어감)
 *  - [legA]/[legB] 내미는 다리 끝 번호 0..7(왼쪽 0..3 위→아래 · 오른쪽 4..7 위→아래, [legB] = -1 이면 한 개만)
 *  - [extend] 0~1 내민 정도(물방울 가장자리 밖으로 살짝 튀어나온다)
 */
data class FidgetPose(
    val active: Boolean = false,
    val progress: Float = 0f,
    val legA: Int = 0,
    val legB: Int = -1,
    val extend: Float = 0f
) {
    companion object {
        val INACTIVE = FidgetPose()
    }
}

object DockFidgetSpec {
    /** 평소 도킹 상태에서 다음 꼼지락까지의 랜덤 대기(초) — 6~10초에 한 번. */
    const val MIN_INTERVAL_SEC = 6f
    const val MAX_INTERVAL_SEC = 10f
    /** 한 번 내밀었다 들어가는 시간(초). */
    const val DURATION_SEC = 0.9f
    /** 다리 끝 개수(왼 4 + 오 4). */
    const val LEG_COUNT = 8
    /** 꼼지락 시작 반지름 비율 — 물방울 가장자리 안쪽에서 시작. */
    const val EXTEND_BASE_FRAC = 0.76f
    /** 최대로 내미는 길이(물방울 반지름 대비) — 가장자리 밖으로 살짝(최대 1.18R) 튀어나온다. */
    const val EXTEND_MAX_FRAC = 0.30f
    /** 0→1→0 곡선 지수 — 0.62 로 빠르게 쏙 내밀고 천천히 들어간다. */
    const val ENVELOPE_POW = 0.62f
    /** 내미는 동안 좌우로 꼼지락거리는 주파수·진폭. */
    const val WIGGLE_HZ = 3.2f
    const val WIGGLE_AMP = 0.22f
    /** 두 번째 다리 끝이 함께 나올 확률(65%). */
    const val SECOND_LEG_PROB = 0.65f
}

/**
 * 도킹 물방울 다리 끝 꼼지락 상태 머신 — 안드로이드 의존 없음(결정론적 LCG 로 단위 테스트).
 *
 *  - [scheduleNext] 로 6~10초 랜덤 대기를 뽑고, 대기가 차면 [beginPeek] 로 0.9초 꼼지락 시작.
 *  - [update] 가 0.9초를 넘기면 스스로 [active] = false (탭/드래그/다이얼/산책 시엔 [cancel] 로 즉시 중단).
 */
class DockFidget(seed: Long = DEFAULT_SEED) {

    private var rngState: Long = seed

    var active: Boolean = false
        private set
    var progress: Float = 0f
        private set
    var legA: Int = 0
        private set
    var legB: Int = -1
        private set
    /** 다음 꼼지락까지 남은 대기(초). */
    var waitSec: Float = DockFidgetSpec.MIN_INTERVAL_SEC
        private set

    /** 0..1 결정론적 난수(LCG). */
    fun nextFloat(): Float {
        rngState = rngState * 6364136223846793005L + 1442695040888963407L
        val x = ((rngState ushr 33) and 0x7FFFFFFFL).toFloat()
        return x / 2147483648f
    }

    /** 다음 꼼지락까지의 대기를 6~10초 사이에서 새로 뽑는다. */
    fun scheduleNext() {
        waitSec = DockFidgetSpec.MIN_INTERVAL_SEC +
            (DockFidgetSpec.MAX_INTERVAL_SEC - DockFidgetSpec.MIN_INTERVAL_SEC) * nextFloat()
    }

    /** 지금 꼼지락 시작 — 내밀 다리 끝 1~2개를 고른다. */
    fun beginPeek() {
        active = true
        progress = 0f
        legA = (nextFloat() * DockFidgetSpec.LEG_COUNT).toInt().coerceIn(0, DockFidgetSpec.LEG_COUNT - 1)
        val second = nextFloat() < DockFidgetSpec.SECOND_LEG_PROB
        legB = if (second) {
            val dir = if (nextFloat() < 0.5f) 1 else DockFidgetSpec.LEG_COUNT - 1
            (legA + dir) % DockFidgetSpec.LEG_COUNT
        } else -1
    }

    /** 한 프레임 진행. 더 이상 활성이 아니면 [FidgetPose.INACTIVE]. */
    fun update(dtSec: Float): FidgetPose {
        if (!active) return FidgetPose.INACTIVE
        val dt = if (dtSec.isNaN() || dtSec < 0f) 0f else dtSec
        progress = (progress + dt / DockFidgetSpec.DURATION_SEC).coerceAtMost(1f)
        if (progress >= 1f) {
            active = false
            return FidgetPose.INACTIVE
        }
        return currentPose()
    }

    /** 현재 포즈(진행도 변경 없이). */
    fun currentPose(): FidgetPose {
        if (!active) return FidgetPose.INACTIVE
        return FidgetPose(active = true, progress = progress, legA = legA, legB = legB, extend = extendAt(progress, legA))
    }

    /** 탭 · 드래그 · 다이얼 · 산책 등 — 즉시 중단하고 포즈를 거둔다. */
    fun cancel() {
        active = false
        progress = 0f
    }

    companion object {
        const val DEFAULT_SEED: Long = 0x5EED154L

        /** 0→1→0 포락선(쏙 내밀었다 들어간다). */
        fun envelope(progress: Float): Float {
            val p = progress.coerceIn(0f, 1f)
            return sin(PI * p).toFloat().coerceAtLeast(0f).pow(DockFidgetSpec.ENVELOPE_POW)
        }

        /** 진행도·다리 번호에 따른 내민 정도 0..1(꼼지락 위상 포함). */
        fun extendAt(progress: Float, leg: Int): Float {
            val env = envelope(progress)
            val wiggle = 1f - DockFidgetSpec.WIGGLE_AMP +
                DockFidgetSpec.WIGGLE_AMP * (0.5f + 0.5f * sin((2.0 * PI).toFloat() * DockFidgetSpec.WIGGLE_HZ * progress + leg * 0.9f))
            return (env * wiggle).coerceIn(0f, 1f)
        }
    }
}
