package com.dogyeom.yeoboseyo.core

import kotlin.math.hypot
import kotlin.random.Random

/** v1.4.0 거미줄 먹잇감 — 날개 달린 파리(+1점) · 황금 반딧불(+2점). */
enum class PreyKind(val points: Int) {
    FLY(1),
    FIREFLY(2)
}

/** 거미줄 교차점에 앉아 있는 먹잇감 한 마리(px). */
data class Prey(
    val id: Int,
    val kind: PreyKind,
    val x: Float,
    val y: Float,
    /** 어느 방사 가닥(각도 배열 인덱스) 위인지. */
    val strand: Int,
    /** 어느 동심 고리(비율 배열 인덱스) 위인지. */
    val ring: Int,
    /** 날갯짓·반짝임 위상 0..1. */
    val phase: Float
)

/** 포획 순간 먹잇감 자리에서 떠오르며 사라지는 "+1"/"+2" 팝업. */
data class ScorePopup(
    val x: Float,
    val y: Float,
    val amount: Int,
    val ageSec: Float = 0f
)

/** 화면 안전 영역(px) — 먹잇감은 이 안쪽 교차점에만 놓인다. */
data class SafeRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    fun contains(x: Float, y: Float, marginPx: Float = 0f): Boolean =
        x >= left + marginPx && x <= right - marginPx &&
            y >= top + marginPx && y <= bottom - marginPx
}

/** 스폰 후보를 계산할 웹 판 — 중심·최대 반지름(coverR)·가닥 각도·링 비율·안전 영역. */
class WebBoard(
    val centerX: Float,
    val centerY: Float,
    val webR: Float,
    val angles: FloatArray,
    val rings: FloatArray,
    val safe: SafeRect
)

object SpiderPreySpec {
    const val SPAWN_MIN = 4
    const val SPAWN_MAX = 5
    const val RESPAWN_MIN = 3
    const val RESPAWN_MAX = 4

    /** 터치/거미 시각 중심에서 이 거리(dp) 이상 떨어진 교차점에만 스폰. */
    const val SPAWN_MIN_DIST_DP = 80f

    /** 거미 시각 중심과 먹잇감 중심 거리 ≤ R × 이 값이면 즉시 포획. */
    const val HIT_RADIUS_FACTOR = 1.15f

    /** "+1" 팝업이 떠오르다 사라지는 시간(초). */
    const val POPUP_SECONDS = 0.6f

    /** 팝업이 위로 떠오르는 거리(dp). */
    const val POPUP_RISE_DP = 26f

    /** 새로 스폰할 때 기존·직전 먹잇감과의 최소 간격(dp). */
    const val MIN_SEPARATION_DP = 44f

    /** 먹잇감 그림 반지름(dp) — 지름 12~16dp. */
    const val PREY_RADIUS_DP = 7f

    /** 황금 반딧불 등장 확률. */
    const val FIREFLY_CHANCE = 0.28f

    /** 포획 판정 반지름(px) = 버블 반지름 × 1.15. */
    fun hitRadiusPx(radiusPx: Float): Float = radiusPx * HIT_RADIUS_FACTOR

    /** 팝업 진행도 0..1. */
    fun popupProgress(ageSec: Float): Float = (ageSec / POPUP_SECONDS).coerceIn(0f, 1f)

    /** 팝업이 떠오른 거리(px) — ease-out. */
    fun popupRisePx(ageSec: Float, density: Float): Float {
        val t = popupProgress(ageSec)
        return POPUP_RISE_DP * (1f - (1f - t) * (1f - t)) * density
    }

    /** 팝업 알파(1 → 0). */
    fun popupAlpha(ageSec: Float): Float = 1f - popupProgress(ageSec)
}

/** 최고 기록 — 순수 함수(저장은 AppRepository 가 맡는다). */
object SpiderScoreOps {
    fun record(best: Int, score: Int): Int = if (score > best) score else best
}

/**
 * v1.4.0 드래그 세션 하나의 먹잇감 미니게임 상태(순수 Kotlin, 안드로이드 의존 없음).
 *
 *  - 드래그로 웹이 펼쳐지기 시작할 때(세션당 1회) [spawnInitial] 로 교차점 4~5마리 배치.
 *  - 드래그 중 [capture] 로 거미 시각 중심과 [SpiderPreySpec.hitRadiusPx] 이내 먹잇감을 즉시 포획 →
 *    점수 누적 + "+1/+2" 팝업.
 *  - 이번 드래그에서 다 잡으면 [respawn] 으로 새 교차점 3~4마리 리스폰.
 *  - [update] 로 시간·팝업 나이(0.6초) 갱신. 최고 기록 저장은 서비스가 AppRepository 로 한다.
 */
class SpiderPreyGame(private val random: Random = Random.Default) {

    var prey: List<Prey> = emptyList()
        private set
    var popups: List<ScorePopup> = emptyList()
        private set
    var score: Int = 0
        private set
    var timeSec: Float = 0f
        private set
    /** 이번 드래그 세션에서 이미 스폰했는지. */
    var spawned: Boolean = false
        private set

    private var nextId: Int = 1

    /** 드래그 세션 시작 — 점수·먹잇감·팝업 초기화(스폰은 [spawnInitial]). */
    fun beginSession() {
        prey = emptyList()
        popups = emptyList()
        score = 0
        timeSec = 0f
        spawned = false
    }

    /** 모두 초기 상태로(다음 드래그 전 · 설정 OFF). */
    fun reset() {
        beginSession()
        nextId = 1
    }

    /** 첫 스폰 — 4~5마리, 드래그 세션당 1회만. 반환: 실제로 놓인 마릿수. */
    fun spawnInitial(
        board: WebBoard,
        avoidX: Float,
        avoidY: Float,
        minDistPx: Float,
        separationPx: Float
    ): Int {
        if (spawned) return 0
        spawned = true
        return spawn(board, randomCount(SpiderPreySpec.SPAWN_MIN, SpiderPreySpec.SPAWN_MAX), avoidX, avoidY, minDistPx, separationPx)
    }

    /** 다 잡았을 때 리스폰 — 3~4마리. */
    fun respawn(
        board: WebBoard,
        avoidX: Float,
        avoidY: Float,
        minDistPx: Float,
        separationPx: Float
    ): Int = spawn(board, randomCount(SpiderPreySpec.RESPAWN_MIN, SpiderPreySpec.RESPAWN_MAX), avoidX, avoidY, minDistPx, separationPx)

    /**
     * 교차점 후보 — 안전 영역 안쪽 + (avoidX, avoidY) 에서 minDistPx 이상 떨어진 (가닥, 링) 인덱스.
     * 무작위 순서로 돌려준다.
     */
    fun candidates(
        board: WebBoard,
        avoidX: Float,
        avoidY: Float,
        minDistPx: Float
    ): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>()
        val margin = SpiderPreySpec.PREY_RADIUS_DP * 2f
        for (r in board.rings.indices) {
            for (s in board.angles.indices) {
                val p = SpiderWebGeometry.intersection(
                    board.centerX, board.centerY, board.webR, board.angles[s], board.rings[r]
                )
                if (!board.safe.contains(p.x, p.y, margin)) continue
                if (hypot((p.x - avoidX).toDouble(), (p.y - avoidY).toDouble()).toFloat() < minDistPx) continue
                out.add(s to r)
            }
        }
        return out.shuffled(random)
    }

    /**
     * count 마리를 무작위 교차점에 놓는다 — 기존 먹잇감(및 방금 놓은 것)과 separationPx 이상 떨어뜨린다.
     * 자리가 모자라면 놓을 수 있는 만큼만. 반환: 새로 놓은 마릿수.
     */
    fun spawn(
        board: WebBoard,
        count: Int,
        avoidX: Float,
        avoidY: Float,
        minDistPx: Float,
        separationPx: Float
    ): Int {
        if (count <= 0) return 0
        val placed = ArrayList<Prey>(prey)
        var added = 0
        for ((s, r) in candidates(board, avoidX, avoidY, minDistPx)) {
            if (added >= count) break
            val p = SpiderWebGeometry.intersection(
                board.centerX, board.centerY, board.webR, board.angles[s], board.rings[r]
            )
            if (placed.any { hypot((it.x - p.x).toDouble(), (it.y - p.y).toDouble()).toFloat() < separationPx }) continue
            val kind = if (random.nextFloat() < SpiderPreySpec.FIREFLY_CHANCE) PreyKind.FIREFLY else PreyKind.FLY
            placed.add(Prey(nextId++, kind, p.x, p.y, s, r, random.nextFloat()))
            added++
        }
        prey = placed
        return added
    }

    /**
     * 거미 시각 중심 기준 hitRadiusPx 안의 먹잇감을 모두 즉시 포획한다.
     * 포획한 먹잇감마다 "+1/+2" 팝업을 만들고 점수를 더한다. 반환: 이번에 획득한 점수 합(없으면 0).
     */
    fun capture(spiderX: Float, spiderY: Float, hitRadiusPx: Float): Int {
        if (prey.isEmpty() || hitRadiusPx <= 0f) return 0
        val hit = prey.filter {
            hypot((it.x - spiderX).toDouble(), (it.y - spiderY).toDouble()).toFloat() <= hitRadiusPx
        }
        if (hit.isEmpty()) return 0
        val hitIds = hit.map { it.id }.toSet()
        prey = prey.filter { it.id !in hitIds }
        var gained = 0
        for (p in hit) {
            gained += p.kind.points
            popups = popups + ScorePopup(p.x, p.y, p.kind.points, 0f)
        }
        score += gained
        return gained
    }

    /** 프레임 갱신 — 경과 시간과 팝업 나이. 0.6초가 지난 팝업은 지운다. */
    fun update(dtSec: Float) {
        if (dtSec <= 0f) return
        val dt = dtSec.coerceAtMost(0.05f)
        timeSec += dt
        if (popups.isNotEmpty()) {
            popups = popups
                .map { it.copy(ageSec = it.ageSec + dt) }
                .filter { it.ageSec < SpiderPreySpec.POPUP_SECONDS }
        }
    }

    private fun randomCount(min: Int, max: Int): Int = min + random.nextInt(max - min + 1)
}
