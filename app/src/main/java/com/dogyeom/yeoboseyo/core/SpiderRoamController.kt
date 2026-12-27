package com.dogyeom.yeoboseyo.core

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** v1.5.0 혼자 산책 모드 — 거미줄 교차점 위에 앉아 있는 먹잇감 한 마리(px). */
data class RoamPrey(
    val id: Int,
    val kind: PreyKind,
    val x: Float,
    val y: Float,
    /** 날갯짓·반짝임 위상 0..1. */
    val phase: Float
)

/** 산책 상태 — 걸어가기 / 톡 잡아먹기 / 잠시 쉬기. */
enum class RoamPhase { WALKING, EATING, RESTING }

/** 혼자 산책 모드 수치. */
object SpiderRoamSpec {
    const val PREY_MIN = 3
    const val PREY_MAX = 4

    /** 걷는 속도 범위(45~65dp/s) — 매 먹잇감 구간마다 새로 고른다. */
    const val SPEED_MIN_DP_S = 45f
    const val SPEED_MAX_DP_S = 65f

    /** 먹잇감에 닿아 톡 잡아먹는 시간(초). */
    const val EAT_SECONDS = 0.30f

    /** 먹잇감을 잡아먹은 뒤 잠시 쉬는 시간(초). */
    const val REST_MIN_SECONDS = 1.2f
    const val REST_MAX_SECONDS = 2.5f

    /** 산책 중 거미줄 알파(요구 범위 0.45~0.55). */
    const val WEB_ALPHA = 0.50f

    /** 산책 안전 영역 여백(dp) — 좌우 36dp, 상단 100dp, 하단 96dp. */
    const val SAFE_LEFT_DP = 36f
    const val SAFE_RIGHT_DP = 36f
    const val SAFE_TOP_DP = 100f
    const val SAFE_BOTTOM_DP = 96f

    /** 먹잇감끼리 최소 간격(dp). */
    const val PREY_SEPARATION_DP = 44f

    /** 이 거리(px) 안에 먹잇감 중심이 오면 톡 잡아먹는다(반지름 기준이 아니라 dp 로 받는다 — [catchRadiusPx]). */
    const val CATCH_RADIUS_DP = 10f

    /** 처음 먹잇감을 놓을 때 거미 중심에서 이 거리(dp) 이상 떨어진 교차점만 쓴다. */
    const val PREY_MIN_FROM_SPIDER_DP = 64f

    /** 방향 전환 최대 속도(도/초) — 부드러운 곡선으로 돈다. */
    const val TURN_RATE_DEG_S = 260f

    /** 사용자가 다루고 난 뒤 다시 산책을 시작하기 전 여유(초). */
    const val RESTART_DELAY_SECONDS = 0.8f

    fun catchRadiusPx(density: Float): Float = CATCH_RADIUS_DP * (if (density > 0f) density else 1f)
}

/** 산책 판 — 웹 기하(중심·반지름·가닥 각도·링 비율)와 안전 영역([SafeRect], px)·밀도. */
class RoamBoard(
    val centerX: Float,
    val centerY: Float,
    val webR: Float,
    val angles: FloatArray,
    val rings: FloatArray,
    val safe: SafeRect,
    val density: Float
)

/**
 * v1.5.0 혼자 산책 모드(멍때리기 펫) — 순수 Kotlin 상태 머신(안드로이드 의존 없음).
 *
 *  - [start] 하면 거미줄 교차점의 안전 영역 안에 먹잇감 [SpiderRoamSpec.PREY_MIN]~[SpiderRoamSpec.PREY_MAX]마리를 놓고,
 *    가장 가까운 먹잇감을 향해 [SpiderRoamSpec.SPEED_MIN_DP_S]~[SpiderRoamSpec.SPEED_MAX_DP_S]dp/s 로 부드럽게 걸어간다.
 *  - 먹잇감이 [SpiderRoamSpec.CATCH_RADIUS_DP]dp 안에 오면 톡 잡아먹고("+1/+2" 팝업) 잠시(EATING 0.3초)
 *    **1.2~2.5초 쉬었다가** 다음 먹잇감으로 이동한다. 잡으면 같은 수만큼 새 먹잇감을 보충한다.
 *  - [pause]/[resume] 로 사용자 터치 중 산책을 멈췄다 이어 간다. [stop] 하면 초기 상태.
 *  - 위치는 항상 [RoamBoard.safe] 안쪽으로 클램핑된다.
 */
class SpiderRoamController(private val random: Random = Random.Default) {

    var running: Boolean = false
        private set
    var paused: Boolean = false
        private set

    /** 거미 중심(px). */
    var x: Float = 0f
        private set
    var y: Float = 0f
        private set

    /** 진행 방향 단위 벡터. */
    var dirX: Float = 0f
        private set
    var dirY: Float = 1f
        private set

    /** 현재 이동 속도(px/s) — 쉬거나 멎으면 0. */
    var speedPxPerSec: Float = 0f
        private set

    var phase: RoamPhase = RoamPhase.RESTING
        private set
    var phaseLeftSec: Float = 0f
        private set

    var prey: List<RoamPrey> = emptyList()
        private set
    var popups: List<ScorePopup> = emptyList()
        private set

    /** 잡아먹은 먹잇감 수(마릿수). */
    var caughtCount: Int = 0
        private set
    var score: Int = 0
        private set
    var timeSec: Float = 0f
        private set

    /** 직전 [update] 에서 이동한 거리(px) — 보행 위상 누적용. */
    var lastStepDistancePx: Float = 0f
        private set

    /** 직전 [update] 에서 먹잇감을 잡았으면 true(서비스가 짧은 진동을 준다). */
    var caughtThisFrame: Boolean = false
        private set

    /** 걷기 구간 속도(dp/s, 45~65) — 테스트 확인용. */
    var legSpeedDpPerSec: Float = 0f
        private set

    private var nextId: Int = 1
    private var targetId: Int = -1
    private var board: RoamBoard? = null

    /**
     * 산책 시작 — [startX], [startY] 에서 출발해 가장 가까운 먹잇감을 향해 바로 걷기 시작한다.
     * @return 먹잇감을 하나라도 놓았으면 true
     */
    fun start(board: RoamBoard, startX: Float, startY: Float): Boolean {
        this.board = board
        running = true
        paused = false
        x = startX.coerceIn(board.safe.left, board.safe.right)
        y = startY.coerceIn(board.safe.top, board.safe.bottom)
        dirX = 0f
        dirY = 1f
        speedPxPerSec = 0f
        prey = emptyList()
        popups = emptyList()
        caughtCount = 0
        score = 0
        timeSec = 0f
        lastStepDistancePx = 0f
        caughtThisFrame = false
        nextId = 1
        targetId = -1
        phase = RoamPhase.RESTING
        phaseLeftSec = 0f
        val added = spawn(
            board,
            randInt(SpiderRoamSpec.PREY_MIN, SpiderRoamSpec.PREY_MAX),
            x, y,
            SpiderRoamSpec.PREY_MIN_FROM_SPIDER_DP * board.density
        )
        if (added == 0) {
            // 거미에서 먼 교차점이 없으면 최소 거리 없이 다시
            spawn(board, randInt(SpiderRoamSpec.PREY_MIN, SpiderRoamSpec.PREY_MAX), x, y, 0f)
        }
        if (prey.isEmpty()) {
            running = false
            return false
        }
        chooseNextTarget(board)
        return true
    }

    fun pause() {
        paused = true
        speedPxPerSec = 0f
    }

    fun resume() {
        if (running) paused = false
    }

    fun stop() {
        running = false
        paused = false
        speedPxPerSec = 0f
        lastStepDistancePx = 0f
        caughtThisFrame = false
        prey = emptyList()
        popups = emptyList()
        phase = RoamPhase.RESTING
        phaseLeftSec = 0f
        targetId = -1
        legSpeedDpPerSec = 0f
        board = null
    }

    /**
     * 교차점에 먹잇감을 [count] 마리 놓는다 — 안전 영역 안, 기존 먹잇감과 [SpiderRoamSpec.PREY_SEPARATION_DP]dp 이상,
     * (avoidX, avoidY) 에서 [minDistPx] 이상 떨어진 곳. 반환: 새로 놓은 마릿수.
     */
    fun spawn(board: RoamBoard, count: Int, avoidX: Float, avoidY: Float, minDistPx: Float = 0f): Int {
        if (count <= 0) return 0
        val d = if (board.density > 0f) board.density else 1f
        val sepPx = SpiderRoamSpec.PREY_SEPARATION_DP * d
        val marginPx = SpiderPreySpec.PREY_RADIUS_DP * 2f * d
        val candidates = ArrayList<Pair<Float, Float>>()
        for (ring in board.rings) {
            for (ang in board.angles) {
                val p = SpiderWebGeometry.intersection(board.centerX, board.centerY, board.webR, ang, ring)
                if (!board.safe.contains(p.x, p.y, marginPx)) continue
                if (hypot((p.x - avoidX).toDouble(), (p.y - avoidY).toDouble()).toFloat() < minDistPx) continue
                candidates.add(p.x to p.y)
            }
        }
        candidates.shuffle(random)
        val placed = ArrayList<RoamPrey>(prey)
        var added = 0
        for ((px, py) in candidates) {
            if (added >= count) break
            if (placed.any { hypot((it.x - px).toDouble(), (it.y - py).toDouble()).toFloat() < sepPx }) continue
            val kind = if (random.nextFloat() < SpiderPreySpec.FIREFLY_CHANCE) PreyKind.FIREFLY else PreyKind.FLY
            placed.add(RoamPrey(nextId++, kind, px, py, random.nextFloat()))
            added++
        }
        prey = placed
        return added
    }

    /** 가장 가까운 먹잇감 id. 없으면 -1. */
    fun nearestPreyId(): Int {
        var best = -1
        var bestDist = Float.MAX_VALUE
        for (p in prey) {
            val dd = hypot((p.x - x).toDouble(), (p.y - y).toDouble()).toFloat()
            if (dd < bestDist) {
                bestDist = dd
                best = p.id
            }
        }
        return best
    }

    /** 현재 목표 먹잇감(없으면 null). */
    fun targetPrey(): RoamPrey? = prey.firstOrNull { it.id == targetId }

    private fun chooseNextTarget(board: RoamBoard) {
        var id = nearestPreyId()
        if (id < 0) {
            spawn(
                board,
                randInt(SpiderRoamSpec.PREY_MIN, SpiderRoamSpec.PREY_MAX),
                x, y,
                SpiderRoamSpec.PREY_MIN_FROM_SPIDER_DP * board.density
            )
            id = nearestPreyId()
        }
        if (id < 0) {
            phase = RoamPhase.RESTING
            phaseLeftSec = 0.5f
            targetId = -1
            return
        }
        targetId = id
        val target = prey.first { it.id == id }
        val tox = target.x - x
        val toy = target.y - y
        val dist = hypot(tox.toDouble(), toy.toDouble()).toFloat()
        if (dist > 1e-3f) {
            dirX = tox / dist
            dirY = toy / dist
        }
        legSpeedDpPerSec = randRange(SpiderRoamSpec.SPEED_MIN_DP_S, SpiderRoamSpec.SPEED_MAX_DP_S)
        phase = RoamPhase.WALKING
        phaseLeftSec = 0f
    }

    fun update(dtSec: Float) {
        caughtThisFrame = false
        lastStepDistancePx = 0f
        if (!running || paused) return
        if (dtSec <= 0f || dtSec.isNaN()) return
        val dt = dtSec.coerceAtMost(0.05f)
        timeSec += dt
        if (popups.isNotEmpty()) {
            popups = popups
                .map { it.copy(ageSec = it.ageSec + dt) }
                .filter { it.ageSec < SpiderPreySpec.POPUP_SECONDS }
        }
        val b = board ?: return
        when (phase) {
            RoamPhase.WALKING -> stepWalk(dt, b)
            RoamPhase.EATING -> {
                speedPxPerSec = 0f
                phaseLeftSec -= dt
                if (phaseLeftSec <= 0f) {
                    // 잡아먹은 만큼 보충한 뒤 1.2~2.5초 쉰다
                    val missing = SpiderRoamSpec.PREY_MIN - prey.size
                    if (missing > 0) {
                        spawn(b, missing, x, y, SpiderRoamSpec.PREY_MIN_FROM_SPIDER_DP * b.density)
                    }
                    phase = RoamPhase.RESTING
                    phaseLeftSec = randRange(SpiderRoamSpec.REST_MIN_SECONDS, SpiderRoamSpec.REST_MAX_SECONDS)
                }
            }
            RoamPhase.RESTING -> {
                speedPxPerSec = 0f
                phaseLeftSec -= dt
                if (phaseLeftSec <= 0f) chooseNextTarget(b)
            }
        }
    }

    private fun stepWalk(dt: Float, board: RoamBoard) {
        val target = prey.firstOrNull { it.id == targetId }
        if (target == null) {
            chooseNextTarget(board)
            return
        }
        val tox = target.x - x
        val toy = target.y - y
        val dist = hypot(tox.toDouble(), toy.toDouble()).toFloat()
        val catchR = SpiderRoamSpec.catchRadiusPx(board.density)
        if (dist <= catchR) {
            catchPrey(target)
            return
        }
        // 부드러운 회전 — 방향을 최대 TURN_RATE_DEG_S 이내로만 바꾼다
        val desired = atan2(toy.toDouble(), tox.toDouble())
        val current = atan2(dirY.toDouble(), dirX.toDouble())
        var delta = desired - current
        while (delta > Math.PI) delta -= 2.0 * Math.PI
        while (delta < -Math.PI) delta += 2.0 * Math.PI
        val maxTurn = Math.toRadians(SpiderRoamSpec.TURN_RATE_DEG_S.toDouble()) * dt
        val turn = delta.coerceIn(-maxTurn, maxTurn)
        val angle = current + turn
        dirX = cos(angle).toFloat()
        dirY = sin(angle).toFloat()
        val speedPx = legSpeedDpPerSec * board.density
        val step = (speedPx * dt).coerceAtMost(dist)
        x = (x + dirX * step).coerceIn(board.safe.left, board.safe.right)
        y = (y + dirY * step).coerceIn(board.safe.top, board.safe.bottom)
        lastStepDistancePx = step
        speedPxPerSec = speedPx
    }

    private fun catchPrey(target: RoamPrey) {
        prey = prey.filter { it.id != target.id }
        popups = popups + ScorePopup(target.x, target.y, target.kind.points, 0f)
        caughtCount += 1
        score += target.kind.points
        caughtThisFrame = true
        targetId = -1
        speedPxPerSec = 0f
        phase = RoamPhase.EATING
        phaseLeftSec = SpiderRoamSpec.EAT_SECONDS
    }

    private fun randRange(min: Float, max: Float): Float =
        if (max <= min) min else min + random.nextFloat() * (max - min)

    private fun randInt(min: Int, max: Int): Int =
        if (max <= min) min else min + random.nextInt(max - min + 1)
}
