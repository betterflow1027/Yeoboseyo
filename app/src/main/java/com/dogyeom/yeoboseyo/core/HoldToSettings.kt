package com.dogyeom.yeoboseyo.core

/** 버블 5초 꾹 누르기 → 설정 열기 제스처의 시간 사양. */
object HoldSettingsSpec {
    /** 기존 길게 누르기 — 다이얼이 먼저 열리는 시점(ms). */
    const val LONG_PRESS_MS = 400L
    /** 진행 링이 버블 테두리에 차오르기 시작하는 시점(ms). */
    const val RING_START_MS = 1000L
    /** 설정 화면이 열리는 시점(ms). */
    const val TRIGGER_MS = 5000L
    /** 이 거리(dp)를 넘겨 움직이면 드래그로 보고 5초 타이머를 취소한다. */
    const val DRAG_SLOP_DP = 8f
}

/**
 * 버블을 누른 뒤 손을 떼지 않고 제자리에서 유지하는 동안의 순수 상태머신.
 *
 *  - 0.4초: 다이얼(기존 길게 누르기)은 설정과 무관하게 그대로 열린다 — [shouldOpenDial].
 *  - 1.0~5.0초: [progress] 가 0→1 로 차오른다 — 버블 테두리 진행 링(설정 OFF면 항상 0).
 *  - 5.0초: [shouldTrigger] 가 true — 호출자가 [consumeTrigger] 후 다이얼을 닫고 설정 화면을 연다.
 *  - 슬롭을 넘겨 드래그하면 MOVED — 진행 링·5초 타이머 모두 취소.
 *  - 설정 OFF([enabled] = false)면 기존 0.4초 다이얼은 그대로 동작하고 진행 링·5초 동작만 완전히 비활성화된다.
 */
class HoldToSettingsGesture(enabled: Boolean = true) {

    enum class State { IDLE, HOLDING, MOVED, CONSUMED }

    var enabled: Boolean = enabled

    var state: State = State.IDLE
        private set

    /** 손을 누른 시각(uptimeMillis). HOLDING 이 아니면 0. */
    var downAtMs: Long = 0L
        private set

    val isHolding: Boolean get() = state == State.HOLDING

    /** 누른 순간. 손가락이 닿아 있는 동안은 설정과 무관하게 HOLDING 이다. */
    fun onDown(nowMs: Long) {
        downAtMs = nowMs
        state = State.HOLDING
    }

    /**
     * 손가락이 누른 지점에서 [distancePx] 만큼 움직였을 때.
     * 슬롭([slopPx])을 넘으면 드래그로 보고 취소한다.
     * @return 이번 호출로 취소됐으면 true
     */
    fun onMove(distancePx: Float, slopPx: Float): Boolean {
        if (state == State.HOLDING && distancePx > slopPx) {
            state = State.MOVED
            return true
        }
        return false
    }

    /** 손을 떼면 초기 상태로 돌아간다(이미 5초를 넘겼는지는 호출 전 [shouldTrigger] 로 확인). */
    fun onUp() {
        state = State.IDLE
        downAtMs = 0L
    }

    /** 0.4초에 다이얼을 열어야 하는지 — 손을 떼지 않고 제자리(HOLDING)일 때만(설정 ON/OFF와 무관한 기존 기능). */
    fun shouldOpenDial(nowMs: Long): Boolean =
        state == State.HOLDING && nowMs - downAtMs >= HoldSettingsSpec.LONG_PRESS_MS

    /** 1.0~5.0초 사이 진행 링 채움 정도(0~1). 그 전·OFF·드래그·소비 후에는 0. */
    fun progress(nowMs: Long): Float {
        if (!enabled || state != State.HOLDING) return 0f
        val held = nowMs - downAtMs
        if (held < HoldSettingsSpec.RING_START_MS) return 0f
        val span = (HoldSettingsSpec.TRIGGER_MS - HoldSettingsSpec.RING_START_MS).toFloat()
        return ((held - HoldSettingsSpec.RING_START_MS) / span).coerceIn(0f, 1f)
    }

    /** 진행 링을 화면에 보여야 하는지(1.0초 이상, 소비 전). */
    fun isRingVisible(nowMs: Long): Boolean = progress(nowMs) > 0f

    /** 5.0초에 도달했는지(설정 ON일 때만). */
    fun shouldTrigger(nowMs: Long): Boolean =
        enabled && state == State.HOLDING && nowMs - downAtMs >= HoldSettingsSpec.TRIGGER_MS

    /** 5초 도달을 한 번만 실행하도록 소비한다(진행 링은 즉시 0으로 사라진다). */
    fun consumeTrigger() {
        if (state == State.HOLDING) state = State.CONSUMED
    }
}
