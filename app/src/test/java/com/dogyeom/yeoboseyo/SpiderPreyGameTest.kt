package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.PreyKind
import com.dogyeom.yeoboseyo.core.SafeRect
import com.dogyeom.yeoboseyo.core.SpiderPreyGame
import com.dogyeom.yeoboseyo.core.SpiderPreySpec
import com.dogyeom.yeoboseyo.core.SpiderScoreOps
import com.dogyeom.yeoboseyo.core.SpiderWebGeometry
import com.dogyeom.yeoboseyo.core.WebBoard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.random.Random

/**
 * v1.4.0 거미줄 랜덤 먹잇감 & 지나가면 득점 미니게임 — 순수 로직 테스트.
 *  - 드래그 세션당 1회 스폰 4~5마리 (웹 방사선 × 동심 고리 교차점 · 안전 영역 · 거미에서 80dp 이상)
 *  - 거미 시각 중심 hitRadius(R×1.15) 안이면 즉시 포획 → 점수(+1/+2) + "+1/+2" 팝업(0.6초)
 *  - 다 잡으면 3~4마리 리스폰 · 최고 기록(max) 계산
 */
class SpiderPreyGameTest {

    private val density = 3f // 1080px = 360dp
    private val sw = 1080f
    private val sh = 2400f
    private val radius = 28f * density // 84px (기본 크기 60% → 56dp 지름)

    private fun board(anchorX: Float = sw, anchorY: Float = 1200f): WebBoard {
        val c = SpiderWebGeometry.webCenter(anchorX, anchorY, sw, sh)
        val cover = SpiderWebGeometry.coverRadius(c[0], c[1], sw, sh)
        val safe = SafeRect(20f * density, 84f * density, sw - 20f * density, sh - 48f * density)
        return WebBoard(c[0], c[1], cover, SpiderWebGeometry.radialAngles360(), SpiderWebGeometry.ringFractions(), safe)
    }

    private val minDist = SpiderPreySpec.SPAWN_MIN_DIST_DP * density // 240px
    private val sep = SpiderPreySpec.MIN_SEPARATION_DP * density // 132px

    @Test
    fun `initial spawn places 4 to 5 prey on web intersections inside the safe area away from the spider`() {
        for (seed in 1..12) {
            val game = SpiderPreyGame(Random(seed))
            game.beginSession()
            val b = board()
            val touchX = 600f
            val touchY = 1500f
            val added = game.spawnInitial(b, touchX, touchY, minDist, sep)
            assertTrue("스폰 마릿수 $added", added in SpiderPreySpec.SPAWN_MIN..SpiderPreySpec.SPAWN_MAX)
            assertEquals(added, game.prey.size)
            assertTrue(game.spawned)
            val rings = b.rings
            for (p in game.prey) {
                // 웹 교차점(가닥 × 링) 위에 정확히 있다
                val distFromCenter = hypot((p.x - b.centerX).toDouble(), (p.y - b.centerY).toDouble()).toFloat()
                assertEquals(b.webR * rings[p.ring], distFromCenter, 0.5f)
                assertTrue(p.strand in 0 until SpiderWebGeometry.RADIAL_COUNT)
                assertTrue(p.ring in rings.indices)
                // 안전 영역 안쪽
                assertTrue(b.safe.contains(p.x, p.y))
                // 터치/거미에서 80dp(240px) 이상
                assertTrue(hypot((p.x - touchX).toDouble(), (p.y - touchY).toDouble()).toFloat() >= minDist)
                assertTrue(p.phase in 0f..1f)
            }
            // 먹잇감끼리 44dp(132px) 이상 떨어져 있다
            for (i in game.prey.indices) {
                for (j in i + 1 until game.prey.size) {
                    val d = hypot((game.prey[i].x - game.prey[j].x).toDouble(), (game.prey[i].y - game.prey[j].y).toDouble()).toFloat()
                    assertTrue("먹잇감 간격 $d", d >= sep - 0.5f)
                }
            }
        }
    }

    @Test
    fun `prey sprites spawn only once per drag session`() {
        val game = SpiderPreyGame(Random(7))
        game.beginSession()
        val b = board()
        val first = game.spawnInitial(b, 300f, 1500f, minDist, sep)
        assertTrue(first >= 4)
        val snapshot = game.prey
        val second = game.spawnInitial(b, 300f, 1500f, minDist, sep)
        assertEquals(0, second)
        assertEquals(snapshot, game.prey)
        // 새 세션이면 다시 스폰할 수 있다
        game.beginSession()
        assertFalse(game.spawned)
        assertEquals(0, game.score)
        assertTrue(game.prey.isEmpty())
        assertTrue(game.spawnInitial(b, 300f, 1500f, minDist, sep) >= 4)
    }

    @Test
    fun `capturing inside the hit radius scores points removes prey and pops up the amount`() {
        val game = SpiderPreyGame(Random(3))
        game.beginSession()
        val b = board()
        game.spawnInitial(b, 300f, 1500f, minDist, sep)
        val target = game.prey.first()
        val hitR = SpiderPreySpec.hitRadiusPx(radius)
        assertEquals(radius * 1.15f, hitR, 1e-3f)
        // 살짝 빗나가면(반지름 + 5px) 아무 일도 없다
        assertEquals(0, game.capture(target.x + hitR + 5f, target.y, hitR))
        assertEquals(0, game.score)
        assertTrue(game.popups.isEmpty())
        // hitRadius 안이면 즉시 포획
        val before = game.prey.size
        val gained = game.capture(target.x + hitR - 1f, target.y, hitR)
        assertEquals(target.kind.points, gained)
        assertEquals(before - 1, game.prey.size)
        assertTrue(game.prey.none { it.id == target.id })
        assertEquals(gained, game.score)
        assertEquals(1, game.popups.size)
        assertEquals(target.kind.points, game.popups.first().amount)
        assertEquals(target.x, game.popups.first().x, 0.01f)
        assertEquals(target.y, game.popups.first().y, 0.01f)
        // 점수는 누적된다
        val next = game.prey.first()
        game.capture(next.x, next.y, hitR)
        assertEquals(target.kind.points + next.kind.points, game.score)
    }

    @Test
    fun `fireflies are worth 2 points and flies 1 point`() {
        assertEquals(1, PreyKind.FLY.points)
        assertEquals(2, PreyKind.FIREFLY.points)
        // 여러 시드로 스폰하면 두 종류가 모두 나올 수 있다
        val kinds = HashSet<PreyKind>()
        for (seed in 1..30) {
            val game = SpiderPreyGame(Random(seed))
            game.beginSession()
            game.spawnInitial(board(), 300f, 1500f, minDist, sep)
            kinds.addAll(game.prey.map { it.kind })
        }
        assertTrue("파리 등장", PreyKind.FLY in kinds)
        assertTrue("황금 반딧불 등장", PreyKind.FIREFLY in kinds)
        assertTrue(SpiderPreySpec.FIREFLY_CHANCE in 0.1f..0.5f)
    }

    @Test
    fun `clearing all prey lets the game respawn 3 to 4 new ones away from the spider`() {
        val game = SpiderPreyGame(Random(11))
        game.beginSession()
        val b = board()
        game.spawnInitial(b, 300f, 1500f, minDist, sep)
        val hitR = SpiderPreySpec.hitRadiusPx(radius)
        // 모두 잡는다 — 마지막으로 잡은 자리(avoid)에서 80dp 이상 떨어진 곳에 리스폰
        var lastX = 0f
        var lastY = 0f
        var totalScore = 0
        while (game.prey.isNotEmpty()) {
            val p = game.prey.first()
            lastX = p.x
            lastY = p.y
            totalScore += game.capture(p.x, p.y, hitR)
        }
        assertEquals(totalScore, game.score)
        assertTrue(game.prey.isEmpty())
        val respawned = game.respawn(b, lastX, lastY, minDist, sep)
        assertTrue("리스폰 $respawned", respawned in SpiderPreySpec.RESPAWN_MIN..SpiderPreySpec.RESPAWN_MAX)
        assertEquals(respawned, game.prey.size)
        for (p in game.prey) {
            assertTrue(hypot((p.x - lastX).toDouble(), (p.y - lastY).toDouble()).toFloat() >= minDist)
            assertTrue(b.safe.contains(p.x, p.y))
        }
        // 점수는 유지된다
        assertEquals(totalScore, game.score)
    }

    @Test
    fun `score popups rise and expire after 0 point 6 seconds`() {
        assertEquals(0.6f, SpiderPreySpec.POPUP_SECONDS, 1e-6f)
        val game = SpiderPreyGame(Random(5))
        game.beginSession()
        val b = board()
        game.spawnInitial(b, 300f, 1500f, minDist, sep)
        val p = game.prey.first()
        game.capture(p.x, p.y, SpiderPreySpec.hitRadiusPx(radius))
        assertEquals(1, game.popups.size)
        assertEquals(0f, game.popups.first().ageSec, 1e-6f)
        // 0.3초 지나면 아직 떠 있다 — 절반쯤 떠오르고 알파는 절반
        repeat(6) { game.update(0.05f) }
        assertEquals(0.3f, game.popups.first().ageSec, 1e-3f)
        assertEquals(0.5f, SpiderPreySpec.popupProgress(0.3f), 1e-3f)
        assertTrue(SpiderPreySpec.popupRisePx(0.3f, density) in 1f..(SpiderPreySpec.POPUP_RISE_DP * density))
        assertTrue(SpiderPreySpec.popupAlpha(0.3f) in 0.4f..0.6f)
        // 0.6초가 되면 팝업은 사라진다
        repeat(7) { game.update(0.05f) }
        assertTrue(game.popups.isEmpty())
        // 팝업이 없어도 시간은 흐른다
        assertTrue(game.timeSec > 0.6f)
    }

    @Test
    fun `spawn returns zero when no safe intersection is available`() {
        val game = SpiderPreyGame(Random(9))
        game.beginSession()
        val b = board()
        // 안전 영역이 너무 좁으면 스폰 후보가 없다
        val tiny = WebBoard(b.centerX, b.centerY, b.webR, b.angles, b.rings, SafeRect(0f, 0f, 1f, 1f))
        assertEquals(0, game.spawnInitial(tiny, 0f, 0f, minDist, sep))
        assertTrue(game.prey.isEmpty())
        assertTrue(game.spawned)
    }

    @Test
    fun `candidates exclude points closer than min distance to the spider`() {
        val game = SpiderPreyGame(Random(2))
        val b = board()
        val avoidX = b.centerX
        val avoidY = b.centerY
        val cands = game.candidates(b, avoidX, avoidY, minDist)
        assertTrue(cands.isNotEmpty())
        val all = game.candidates(b, avoidX, avoidY, 0f)
        assertTrue("가까운 거리 제한으로 후보가 줄어든다", cands.size < all.size)
        for ((s, r) in cands) {
            val p = SpiderWebGeometry.intersection(b.centerX, b.centerY, b.webR, b.angles[s], b.rings[r])
            assertTrue(hypot((p.x - avoidX).toDouble(), (p.y - avoidY).toDouble()).toFloat() >= minDist)
        }
    }

    @Test
    fun `high score only ever goes up`() {
        assertEquals(0, SpiderScoreOps.record(0, 0))
        assertEquals(3, SpiderScoreOps.record(0, 3))
        assertEquals(3, SpiderScoreOps.record(3, 2))
        assertEquals(7, SpiderScoreOps.record(3, 7))
        assertEquals(7, SpiderScoreOps.record(7, 7))
    }
}
