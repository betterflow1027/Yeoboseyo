package com.dogyeom.yeoboseyo.core

import kotlin.math.abs

/**
 * 감쇠 조화 진동자(스프링) — 안드로이드 의존 없는 순수 물리.
 *  value 는 목표(0)로부터의 변위, velocity 는 단위/초.
 *  가속도 a = -stiffness · value - damping · velocity
 *  준암시적 오일러를 작은 서브스텝([SUB_STEP])으로 나눠 적분하므로 큰 dt 가 들어와도 발산하지 않는다.
 */
class SpringValue(
    var value: Float = 0f,
    var velocity: Float = 0f,
    val stiffness: Float = 400f,
    val damping: Float = 24f
) {
    fun reset(to: Float = 0f, withVelocity: Float = 0f) {
        value = to
        velocity = withVelocity
    }

    /** @return 갱신된 value */
    fun step(dtSeconds: Float): Float {
        if (dtSeconds <= 0f || dtSeconds.isNaN()) return value
        var remaining = dtSeconds.coerceAtMost(MAX_STEP)
        while (remaining > 0f) {
            val h = remaining.coerceAtMost(SUB_STEP)
            val accel = -stiffness * value - damping * velocity
            velocity += accel * h
            value += velocity * h
            remaining -= h
        }
        if (abs(value) < 1e-5f && abs(velocity) < 1e-4f) {
            value = 0f
            velocity = 0f
        }
        return value
    }

    fun isSettled(posEps: Float, velEps: Float): Boolean =
        abs(value) <= posEps && abs(velocity) <= velEps

    companion object {
        /** 한 번에 적분하는 최대 시간(초). 프레임이 밀려도 이 이상은 진행하지 않는다. */
        const val MAX_STEP = 0.05f
        const val SUB_STEP = 0.004f
    }
}

/**
 * 벽 착지 순간의 가로 찌그러짐(squash)과 세로 늘어남(stretch), 그리고 떼어낼 때의 탄성 복귀.
 *  amount > 0: 가로로 눌린 상태(scaleX = 1 - amount, scaleY = 1 + 0.85·amount)
 *  amount < 0: 가로로 늘어난 상태(끊어진 다리가 원형으로 돌아올 때)
 *  언더댐핑 스프링(감쇠비 ≈ 0.26)이라 벽에 닿은 뒤 두어 번 찰랑거리며 제자리로 돌아온다.
 */
class SquashStretch(
    stiffness: Float = 260f,
    damping: Float = 8.5f
) {
    private val spring = SpringValue(0f, 0f, stiffness, damping)

    /** 0 = 원형. 양수 = 가로로 눌림, 음수 = 가로로 늘어남. */
    val amount: Float get() = spring.amountClamped()

    private fun SpringValue.amountClamped(): Float = value.coerceIn(-MAX_AMOUNT, MAX_AMOUNT)

    val scaleX: Float get() = (1f - amount).coerceIn(0.70f, 1.30f)
    val scaleY: Float get() = (1f + amount * STRETCH_RATIO).coerceIn(0.72f, 1.30f)

    /**
     * 벽에 부딪힌 속도(px/s)로 찌그러짐을 시작한다.
     * @return 시작 찌그러짐 양(0.07~0.30)
     */
    fun impact(speedPxPerSec: Float): Float {
        val a = (abs(speedPxPerSec) / IMPACT_SPEED_FOR_MAX).coerceIn(MIN_IMPACT, MAX_AMOUNT)
        spring.reset(a, 0f)
        return a
    }

    /** 액체 다리가 '톡' 끊어질 때 — 늘어났던 몸이 원형으로 탄성 있게 되돌아온다. */
    fun snapBack(intensity: Float = 0.16f) {
        spring.reset(-intensity.coerceIn(0.05f, 0.25f), 0f)
    }

    fun step(dtSeconds: Float): Float = spring.step(dtSeconds)

    fun reset() = spring.reset(0f, 0f)

    val isSettled: Boolean get() = spring.isSettled(0.002f, 0.02f)

    companion object {
        /** 이 속도(px/s)로 부딪히면 최대(30%) 찌그러짐. */
        const val IMPACT_SPEED_FOR_MAX = 5200f
        const val MIN_IMPACT = 0.07f
        const val MAX_AMOUNT = 0.30f
        const val STRETCH_RATIO = 0.85f
    }
}

/**
 * 손을 뗀 버블이 벽으로 되돌아가는 스냅 운동(가로·세로 스프링).
 *  - 가로: 던진 속도를 이어받아 목표 벽까지 스프링으로 날아가 살짝 부딪힌다(목표를 살짝 넘겼다 돌아옴).
 *  - 세로: 화면 안 예약 영역으로 스프링 보정.
 *  - 벽에 처음 닿는 순간(변위의 부호가 바뀌거나 목표 근처에 닿을 때) 착지로 판정하고 충격 속도를 돌려준다.
 */
class WallSnapMotion(
    stiffnessX: Float = 520f,
    dampingX: Float = 30f,
    stiffnessY: Float = 380f,
    dampingY: Float = 26f
) {
    private val x = SpringValue(0f, 0f, stiffnessX, dampingX)
    private val y = SpringValue(0f, 0f, stiffnessY, dampingY)

    var active: Boolean = false
        private set
    var landed: Boolean = false
        private set

    /** 목표(벽에 붙은 좌상단) 좌표(px). */
    var targetX: Int = 0
        private set
    var targetY: Int = 0
        private set

    var wall: DockWall = DockWall.RIGHT
        private set

    private var prevDx: Float = 0f
    private var impactVelocity: Float = 0f

    /** 현재 그려야 할 좌상단 좌표. */
    val currentX: Float get() = targetX + x.value
    val currentY: Float get() = targetY + y.value

    fun start(fromX: Float, fromY: Float, velocityX: Float, velocityY: Float, targetX: Int, targetY: Int, wall: DockWall) {
        this.targetX = targetX
        this.targetY = targetY
        this.wall = wall
        x.reset(fromX - targetX, velocityX.coerceIn(-MAX_VELOCITY, MAX_VELOCITY))
        y.reset(fromY - targetY, velocityY.coerceIn(-MAX_VELOCITY, MAX_VELOCITY))
        prevDx = x.value
        landed = false
        active = true
        impactVelocity = 0f
    }

    fun cancel() {
        active = false
        landed = false
    }

    /**
     * 한 프레임 진행.
     * @param size 버블 한 변(px) — 착지 판정에 쓴다.
     * @return 이번 프레임에 벽에 충돌했으면 충격 속도(px/s, 양수), 충돌이 아니면 null.
     *         벽에 이미 붙어 있거나 느리게 놓은 경우(속도 < [MIN_IMPACT_SPEED])는 착지만 하고 스쿼시 없음(null).
     */
    fun step(dtSeconds: Float, size: Int): Float? {
        if (!active) return null
        x.step(dtSeconds)
        y.step(dtSeconds)
        var impact: Float? = null
        if (!landed) {
            val nearTarget = abs(x.value) <= size * LAND_FRACTION
            val crossed = prevDx * x.value <= 0f && abs(prevDx) > 0.5f
            if (nearTarget || crossed) {
                landed = true
                val speed = abs(x.velocity)
                if (speed >= MIN_IMPACT_SPEED) {
                    impactVelocity = speed
                    impact = speed
                }
            }
        }
        prevDx = x.value
        if (landed && x.isSettled(POS_EPS, VEL_EPS) && y.isSettled(POS_EPS, VEL_EPS)) {
            active = false
        }
        return impact
    }

    companion object {
        const val MAX_VELOCITY = 9000f
        const val LAND_FRACTION = 0.42f
        const val MIN_IMPACT_SPEED = 900f
        const val POS_EPS = 0.4f
        const val VEL_EPS = 8f
    }
}
