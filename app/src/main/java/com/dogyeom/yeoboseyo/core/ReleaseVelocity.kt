package com.dogyeom.yeoboseyo.core

import kotlin.math.hypot

/**
 * v1.5.1 → v1.5.3 손맛 보정 — 손가락을 떼는 순간의 던지기 속도 벡터를 정한다 (안드로이드 의존 없음).
 *
 * `VelocityTracker` 는 손을 떼기 직전에 손가락이 아주 잠깐 멈칫하면 속도가 0 쪽으로 뚝 떨어져,
 * 사용자가 오른쪽 위로 휙 던졌는데도 `nearestEdge` 로 빠져 엉뚱한 벽에 붙는 일이 생긴다.
 * 그래서 최근 표본(최근 70ms 변위, 최근 80ms 연속 프레임 피크)을 함께 쥐고 있다가
 * [DockEdgeGeometry.releaseVelocity] 규칙으로 VelocityTracker 값과 합쳐 의도한 방향을 살린다.
 *
 * v1.5.3: 보정 구간을 더 짧고 정직하게 좁혔다(최근 변위 100→70ms · 피크 120→80ms) —
 * **0.11초 이상 손가락을 멈춰 놓고 떼면([STILL_PAUSE_MS]) 절대로 던지지 않고** 원래 도킹 자리로 돌아간다.
 *
 *  - [reset] : ACTION_DOWN 에서 시작
 *  - [add]   : ACTION_MOVE · ACTION_UP 마다 손가락 원시 좌표(rawX/rawY)와 eventTime(ms)을 넣는다
 *  - [resolve]: 손을 뗀 순간 VelocityTracker 속도와 함께 최종 벡터(px/s)를 돌려준다
 */
class ReleaseVelocityTracker(
    private val recentWindowMs: Long = RECENT_WINDOW_MS,
    private val peakWindowMs: Long = PEAK_WINDOW_MS
) {
    private val cap = 40
    private val xs = FloatArray(cap)
    private val ys = FloatArray(cap)
    private val ts = LongArray(cap)
    private var head = 0
    private var size = 0

    /** 표본 개수(테스트·디버그용). */
    val sampleCount: Int get() = size

    private fun at(i: Int): Int = (head + i) % cap

    /** 새 제스처 시작 — 이전 표본을 버리고 첫 점을 넣는다. */
    fun reset(x: Float, y: Float, tMs: Long) {
        head = 0
        size = 0
        push(x, y, tMs)
    }

    /** 이동 표본 추가. 시각이 되돌아가면 새 제스처로 보고 초기화한다. 같은 시각이면 마지막 점을 대체한다. */
    fun add(x: Float, y: Float, tMs: Long) {
        if (size > 0) {
            val last = at(size - 1)
            if (tMs < ts[last]) {
                reset(x, y, tMs)
                return
            }
            if (tMs == ts[last]) {
                xs[last] = x
                ys[last] = y
                return
            }
        }
        push(x, y, tMs)
    }

    private fun push(x: Float, y: Float, tMs: Long) {
        val idx: Int
        if (size < cap) {
            idx = at(size)
            size++
        } else {
            idx = head
            head = (head + 1) % cap
        }
        xs[idx] = x
        ys[idx] = y
        ts[idx] = tMs
    }

    /** 마지막 표본 시각(ms). 표본이 없으면 0. */
    fun lastTimeMs(): Long = if (size == 0) 0L else ts[at(size - 1)]

    /**
     * 손가락이 마지막 위치에 **도착한** 시각(ms) — 마지막 표본과 같은 자리([epsPx] 미만)에 머문 꼬리 구간의 시작 시각.
     * 손을 떼기 직전 [isStillPaused] 의 "멈춰 있던 시간" 은 이 시각부터 잰다.
     */
    fun lastMoveTimeMs(epsPx: Float = STILL_EPSILON_PX): Long {
        if (size < 2) return lastTimeMs()
        val last = at(size - 1)
        val lx = xs[last]
        val ly = ys[last]
        var arrival = size - 1
        for (i in size - 2 downTo 0) {
            val idx = at(i)
            if (hypot((xs[idx] - lx).toDouble(), (ys[idx] - ly).toDouble()).toFloat() >= epsPx) break
            arrival = i
        }
        return ts[at(arrival)]
    }

    /**
     * v1.5.3: 손을 떼기 전 [STILL_PAUSE_MS](110ms) 이상 손가락이 거의 멈춰 있었는지.
     * 그렇다면 [resolve] 는 어떤 보정도 하지 않고 VelocityTracker 값을 그대로 돌려줘 던지기를 막는다.
     */
    fun isStillPaused(upTimeMs: Long, epsPx: Float = STILL_EPSILON_PX): Boolean =
        (upTimeMs - lastMoveTimeMs(epsPx)) >= STILL_PAUSE_MS

    /**
     * 최근 [recentWindowMs] 구간의 **변위 / 시간** 속도(px/s).
     * 구간 안 첫 표본(시각 ≥ upTimeMs − window)에서 마지막 표본(보통 ACTION_UP)까지의 직선 변위를 시간으로 나눈다.
     * 구간에 표본이 하나뿐이거나 시간 폭이 없으면 0.
     */
    fun recentVelocity(upTimeMs: Long): FloatArray {
        if (size < 2) return floatArrayOf(0f, 0f)
        val cutoff = upTimeMs - recentWindowMs
        var first = -1
        for (i in 0 until size) {
            if (ts[at(i)] >= cutoff) {
                first = i
                break
            }
        }
        if (first < 0 || first >= size - 1) return floatArrayOf(0f, 0f)
        val a = at(first)
        val b = at(size - 1)
        // 마지막 표본이 손을 뗀 시각보다 한참 이전이면(멈춰 있다가 뗀 것) 이 구간은 버린다
        if (upTimeMs - ts[b] > recentWindowMs) return floatArrayOf(0f, 0f)
        val dt = (ts[b] - ts[a]) / 1000f
        if (dt <= 0.001f) return floatArrayOf(0f, 0f)
        return floatArrayOf((xs[b] - xs[a]) / dt, (ys[b] - ys[a]) / dt)
    }

    /**
     * 최근 [peakWindowMs] 구간에서 두 표본 간격이 [MAX_PEAK_GAP_MS] 이하인 연속 구간 중
     * 가장 빨랐던 프레임 속도 벡터(px/s). 손을 멈춘 뒤 뗀 경우(간격이 크거나 변위 0)는 잡히지 않는다.
     */
    fun peakVelocity(upTimeMs: Long): FloatArray {
        if (size < 2) return floatArrayOf(0f, 0f)
        val cutoff = upTimeMs - peakWindowMs
        var bestSpeed = 0f
        var bx = 0f
        var by = 0f
        for (i in 1 until size) {
            val a = at(i - 1)
            val b = at(i)
            if (ts[b] < cutoff) continue
            val dtMs = ts[b] - ts[a]
            if (dtMs <= 0L || dtMs > MAX_PEAK_GAP_MS) continue
            val dt = dtMs / 1000f
            val vx = (xs[b] - xs[a]) / dt
            val vy = (ys[b] - ys[a]) / dt
            val sp = hypot(vx, vy)
            if (sp > bestSpeed) {
                bestSpeed = sp
                bx = vx
                by = vy
            }
        }
        return floatArrayOf(bx, by)
    }

    /**
     * 손을 떼는 순간의 최종 던지기 속도(px/s).
     * [vtVx]/[vtVy] 는 `VelocityTracker` 값, [thresholdPx] 는 던지기 임계 속도(px/s), [maxSpeedPx] 로 상한을 둔다.
     */
    fun resolve(
        vtVx: Float,
        vtVy: Float,
        upTimeMs: Long,
        thresholdPx: Float,
        maxSpeedPx: Float = Float.MAX_VALUE
    ): FloatArray {
        val recent = recentVelocity(upTimeMs)
        val peak = peakVelocity(upTimeMs)
        // v1.5.3: 0.11초 이상 멈칫 정지 후 손을 뗐으면 보정하지 않는다 → 안 던짐(원래 자리 복귀)
        val v = if (isStillPaused(upTimeMs)) {
            floatArrayOf(vtVx, vtVy)
        } else {
            DockEdgeGeometry.releaseVelocity(
                vtVx, vtVy, recent[0], recent[1], peak[0], peak[1], thresholdPx
            )
        }
        val sp = hypot(v[0].toDouble(), v[1].toDouble()).toFloat()
        if (sp > maxSpeedPx && sp > 0f) {
            val k = maxSpeedPx / sp
            return floatArrayOf(v[0] * k, v[1] * k)
        }
        return v
    }

    companion object {
        /** 최근 변위 속도 구간(ms). v1.5.3: 100 → 70 — 더 짧고 정직하게. */
        const val RECENT_WINDOW_MS = 70L
        /** 프레임 피크 구간(ms). v1.5.3: 120 → 80 — 멈칫을 더 엄하게 본다. */
        const val PEAK_WINDOW_MS = 80L
        /** 피크 계산에 쓰는 연속 표본 최대 간격(ms) — 이보다 성기면 손이 멈춘 구간으로 본다. */
        const val MAX_PEAK_GAP_MS = 40L
        /** v1.5.3: 멈칫 정지 판정(ms) — 이 이상 손가락이 멈춰 있다 떼면 절대 던지지 않는다(200 → 110). */
        const val STILL_PAUSE_MS = 110L
        /** v1.5.3: "거의 멈춤"으로 보는 최소 이동(px) — 이보다 작은 떨림은 정지로 본다. */
        const val STILL_EPSILON_PX = 1.5f
    }
}
