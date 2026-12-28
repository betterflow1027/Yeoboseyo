package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.AutoInputOps
import com.dogyeom.yeoboseyo.core.DockEdge
import com.dogyeom.yeoboseyo.core.DockEdgeGeometry
import com.dogyeom.yeoboseyo.core.DockFidget
import com.dogyeom.yeoboseyo.core.DockFidgetSpec
import com.dogyeom.yeoboseyo.core.FidgetPose
import com.dogyeom.yeoboseyo.core.SettingsCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 여보세요 v1.5.6 — 도킹 실크 3가닥 제거 · 다리 끝 꼼지락 크게 확대.
 *
 *  ① 도킹 실크 3가닥 완전 제거(DockSilk.kt 삭제 · 뷰 호출/필드/함수 없음) — 드래그 웹·비행 꼬리 실크·장력 브릿지는 유지
 *  ② 꼼지락 확대 수치: 끝 1.18R → 1.58R(가장자리 밖 0.18R → 0.58R), 밑동→끝 길이 약 1.96배 · 무릎 관절 1.286R ·
 *     지속 1.0초 · 좌우 흔들림 ±16° · 1.0초에 약 2.6번까딱 · 굵기/흰 줄무늬/관절 2개
 *  ③ 4방향 도킹 모두 안쪽 방향이고 화면 밖으로 잘리지 않는다(도킹 경계 클램프 포함 전수 검증)
 *  ④ v1.5.5 접근성 비활성화 유지 · SettingsCodec 16필드 호환 · 버전 14/1.5.6
 */
class V156Test {

    private fun locate(rel: String): File? =
        listOf(File(rel), File("app/$rel"), File("../app/$rel"), File("../$rel"))
            .firstOrNull { it.exists() }?.canonicalFile

    private fun source(rel: String): String {
        val f = locate(rel)
        assumeTrue("소스 파일을 찾지 못해 건너뜀: $rel", f != null)
        return f!!.readText(Charsets.UTF_8)
    }

    private fun codeOnly(src: String): String =
        src.replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("//[^\\n]*"), "")

    private val view get() = codeOnly(source("src/main/java/com/dogyeom/yeoboseyo/overlay/BubbleMetaballView.kt"))
    private val service get() = codeOnly(source("src/main/java/com/dogyeom/yeoboseyo/overlay/FloatingBubbleService.kt"))
    private val manifest get() = source("src/main/AndroidManifest.xml")
    private val gradle get() = source("build.gradle.kts")
    private val fidgetSrc get() = codeOnly(source("src/main/java/com/dogyeom/yeoboseyo/core/DockFidget.kt"))
    /** BubbleMetaballView.FIDGET_LEG_ANGLES 와 같은 값(뷰 companion 은 private). */
    private val FIDGET_ANGLES = floatArrayOf(24f, 42f, 60f, 72f)

    /** 뷰의 drawDockFidget 과 같은 방향 변환 — 테스트용 순수 계산. */
    private fun legDirection(edge: DockEdge, leg: Int, swayRad: Float): Pair<Float, Float> {
        val wallX: Float
        val wallY: Float
        when (edge) {
            DockEdge.LEFT -> { wallX = -1f; wallY = 0f }
            DockEdge.RIGHT -> { wallX = 1f; wallY = 0f }
            DockEdge.TOP -> { wallX = 0f; wallY = -1f }
            DockEdge.BOTTOM -> { wallX = 0f; wallY = 1f }
        }
        val inX = -wallX
        val inY = -wallY
        val tanX = -wallY
        val tanY = wallX
        val side = if (leg < 4) -1f else 1f
        val th = Math.toRadians(FIDGET_ANGLES[leg % 4].toDouble()).toFloat()
        val bx = inX * cos(th) + tanX * side * sin(th)
        val by = inY * cos(th) + tanY * side * sin(th)
        val dx = bx * cos(swayRad) - by * sin(swayRad)
        val dy = bx * sin(swayRad) + by * cos(swayRad)
        return dx to dy
    }

    // ── ① 도킹 실크 3가닥 제거 ─────────────────────────────────

    @Test
    fun `dock silk strands are completely removed in v1_5_6`() {
        assertFalse("DockSilk.kt 삭제", locate("src/main/java/com/dogyeom/yeoboseyo/core/DockSilk.kt") != null)
        assertFalse("뷰에 DockSilk 참조 없음", view.contains("DockSilk"))
        assertFalse("뷰에 drawDockSilk 없음", view.contains("drawDockSilk"))
        assertFalse("뷰에 dockSilkPath/dockSilkPaint 없음", view.contains("dockSilk"))
        assertFalse("도킹 실크 상수 없음", view.contains("STRAND_COUNT") || view.contains("DockSilkSpec"))
        // 코드 전체(Core 포함)에서 DockSilk 를 참조하는 파일이 없어야 한다
        val core = locate("src/main/java/com/dogyeom/yeoboseyo/core")
        assumeTrue("core 디렉터리", core != null)
        val refs = core!!.listFiles()?.filter { it.isFile && it.extension == "kt" }
            ?.filter { it.readText(Charsets.UTF_8).contains("DockSilk") } ?: emptyList()
        assertTrue("코어에 DockSilk 참조 없음: ${refs.map { it.name }}", refs.isEmpty())
    }

    @Test
    fun `drag web flight tail silk and tension bridge remain untouched`() {
        // 드래그 중 풀 🕸 거미줄(SpiderWebGeometry.silkVisible) — 비행 중에만 꼬리 실크 1가닥
        val web = codeOnly(source("src/main/java/com/dogyeom/yeoboseyo/core/SpiderWeb.kt"))
        assertTrue(web.contains("fun silkVisible(dragging: Boolean, inFlight: Boolean, landed: Boolean)"))
        assertTrue(view.contains("private fun drawWeb("))
        assertTrue(view.contains("private fun drawSilk("))
        assertTrue(view.contains("drawSilk(canvas, morph, alpha)"))
        assertTrue(view.contains("silkVisible"))
        assertTrue(view.contains("private val silkPaint"))
        // v1.5.3 장력 브릿지(오목 베지어) 유지
        assertTrue(view.contains("private fun buildTensionBridgePath("))
        assertTrue(view.contains("buildTensionBridgePath(blobPath"))
        // 도킹 본체 그리기 경로는 실크 호출 없이 꼼지락만
        val body = view.substring(view.indexOf("private fun drawBody("), view.indexOf("private fun drawDockedDrop("))
        assertFalse(body.contains("drawDockSilk"))
        assertTrue(body.contains("drawDockFidget(canvas, r, w, h, dropAlpha)"))
        assertTrue(body.indexOf("drawDockFidget(") < body.indexOf("drawDockedDrop(canvas"))
    }

    // ── ② 꼼지락 확대 수치 ─────────────────────────────────────

    @Test
    fun `fidget leg reach is enlarged about two times compared with v1_5_5`() {
        // 구버전: 끝 = 0.76 + 0.12 + 0.30·ext = 0.88 + 0.30·ext (ext=1 → 1.18R) · 밑동 0.70R
        val oldTipAtMax = 0.88f + 0.30f
        val oldRoot = 0.70f
        val oldBeyondEdge = oldTipAtMax - 1.0f
        val oldReach = oldTipAtMax - oldRoot

        // 신버전: 끝 = 0.88 + 0.70·ext (ext=1 → 1.58R) · 밑동 0.64R
        assertEquals(0.88f, DockFidgetSpec.tipRadiusFrac(0f), 0.0001f)
        assertEquals(1.58f, DockFidgetSpec.tipRadiusFrac(1f), 0.0001f)
        val newTipAtMax = DockFidgetSpec.tipRadiusFrac(1f)
        val newBeyondEdge = newTipAtMax - 1.0f
        val newReach = newTipAtMax - DockFidgetSpec.ROOT_FRAC

        // 가장자리 밖으로 나오는 길이 0.18R → 0.58R (3.2배 — 눈에 확 띄게)
        assertTrue("가장자리 밖 내밀기 0.58R", abs(newBeyondEdge - 0.58f) < 0.0001f)
        assertTrue("가장자리 밖 내밀기 2배 이상", newBeyondEdge >= oldBeyondEdge * 2.0f)
        // 밑동→끝 전체 길이 0.48R → 0.94R (약 1.96배 — 1.8~2.2배 목표)
        val reachRatio = newReach / oldReach
        assertTrue("내미는 길이 비율 $reachRatio ∈ 1.8..2.2", reachRatio in 1.8f..2.2f)
        // 무릎 관절도 물방울 가장자리 밖(1.0R 밖 0.286R) — 관절 2개가 또렷이 보인다
        assertEquals(1.286f, DockFidgetSpec.kneeRadiusFrac(1f), 0.0001f)
        assertTrue("무릎 관절이 밖으로", DockFidgetSpec.kneeRadiusFrac(1f) > 1.10f)
        assertTrue("무릎은 밑동·끝 사이", DockFidgetSpec.ROOT_FRAC < DockFidgetSpec.kneeRadiusFrac(1f) &&
            DockFidgetSpec.kneeRadiusFrac(1f) < newTipAtMax)
        // 물방울 반지름 16.8dp(기본 60%) 기준: 끝이 가장자리 밖 9.7dp, 무릎 4.8dp
        val rDp = 16.8f
        assertTrue("기본 크기에서 끝 내밀기 9dp 이상", newBeyondEdge * rDp > 9f)
    }

    @Test
    fun `fidget duration wiggle and thickness are enlarged for clear visibility`() {
        // 지속 시간 0.7~1.1초 (1.0초) · 1.0초에 약 2.6번 까딱 (2~3번)
        assertTrue(DockFidgetSpec.DURATION_SEC in 0.7f..1.1f)
        assertEquals(1.0f, DockFidgetSpec.DURATION_SEC, 0.0001f)
        val wiggles = DockFidgetSpec.WIGGLE_HZ * DockFidgetSpec.DURATION_SEC
        assertTrue("꼼지락 횟수 $wiggles ∈ 2.0..3.0", wiggles in 2.0f..3.0f)
        // 좌우로 흔드는 각도 ±16° · 내민 정도 진폭 0.34 (0.22 → 0.34)
        assertTrue("좌우 흔들림 각도", DockFidgetSpec.SWAY_RAD >= 0.25f)
        assertTrue("꼼지락 진폭", DockFidgetSpec.WIGGLE_AMP >= 0.30f)
        // 주기는 6~10초 유지
        assertEquals(6f, DockFidgetSpec.MIN_INTERVAL_SEC, 0.0001f)
        assertEquals(10f, DockFidgetSpec.MAX_INTERVAL_SEC, 0.0001f)

        // 뷰의 굵기·디테일 상수
        assertTrue(view.contains("const val FIDGET_OUTLINE_DP = 5.2f"))
        assertTrue(view.contains("const val FIDGET_LEG_DP = 3.6f"))
        assertTrue(view.contains("const val FIDGET_STRIPE_DP = 1.3f"))
        assertTrue(view.contains("const val FIDGET_KNEE_R_DP = 3.0f"))
        assertTrue(view.contains("const val FIDGET_TIP_R_DP = 2.4f"))
        // 흰 줄무늬 + 테마색 관절 2개(무릎·끝) + 순백 포인트
        val draw = view.substring(view.indexOf("private fun drawDockFidget("), view.indexOf("private fun drawTailRecoil("))
        assertTrue("흰 줄무늬 스트로크", draw.contains("fidgetLegPaint.strokeWidth = dp(FIDGET_STRIPE_DP)"))
        assertTrue("무릎 관절", draw.contains("canvas.drawCircle(kx, ky, dp(FIDGET_KNEE_R_DP), fidgetJointPaint)"))
        assertTrue("끝 관절", draw.contains("canvas.drawCircle(tx, ty, dp(FIDGET_TIP_R_DP), fidgetJointPaint)"))
        assertTrue("관절 포인트 = 테마색", draw.contains("withAlpha(colors.accentArgb, bodyA)"))
        assertTrue("두 마디 경로(quadTo 2회)", Regex("fidgetPath\\.quadTo\\(").findAll(draw).count() >= 2)
        // 방향 흔들림(SWAY_RAD) · 무릎/끝 반지름 헬퍼 사용
        assertTrue(draw.contains("DockFidgetSpec.SWAY_RAD"))
        assertTrue(draw.contains("DockFidgetSpec.kneeRadiusFrac(ext)"))
        assertTrue(draw.contains("DockFidgetSpec.tipRadiusFrac(ext)"))
    }

    @Test
    fun `fidget state machine peeks for 1 second with 6 to 10 second wait and cancels immediately`() {
        val f = DockFidget(seed = 99L)
        var minWait = Float.MAX_VALUE
        var maxWait = Float.MIN_VALUE
        repeat(200) {
            f.scheduleNext()
            assertTrue(f.waitSec in DockFidgetSpec.MIN_INTERVAL_SEC..DockFidgetSpec.MAX_INTERVAL_SEC)
            minWait = minOf(minWait, f.waitSec)
            maxWait = maxOf(maxWait, f.waitSec)
        }
        assertTrue(maxWait - minWait > 0.5f)

        // 1.0초: 0.5초엔 한창 내밀고, 0.5초 더 지나면 끝난다
        val d = DockFidget(seed = 11L)
        d.beginPeek()
        val mid = d.update(0.5f)
        assertTrue(mid.active)
        assertTrue("가운데에서 충분히 내민다", mid.extend > 0.5f)
        val end = d.update(0.51f)
        assertEquals(FidgetPose.INACTIVE, end)
        assertFalse(d.active)
        // 탭·드래그 즉시 중단
        d.beginPeek()
        d.update(0.1f)
        d.cancel()
        assertEquals(FidgetPose.INACTIVE, d.currentPose())

        // 최대 확장: extendAt 이 1 에 도달하면 끝 1.58R · 무릎 1.286R
        val maxExtend = (0..100).flatMap { p -> (0 until DockFidgetSpec.LEG_COUNT).map { leg -> DockFidget.extendAt(p / 100f, leg) } }.maxOrNull()!!
        assertTrue("최대 내민 정도 ${maxExtend} ≥ 0.99", maxExtend >= 0.99f)
        assertEquals(1.58f, DockFidgetSpec.tipRadiusFrac(maxExtend), 0.01f)
        // 순수 Kotlin — 안드로이드 의존 없음
        assertFalse(fidgetSrc.contains("android."))
    }

    // ── ③ 4방향 도킹 안쪽 방향 · 화면 밖으로 안 잘림 ──────────────

    @Test
    fun `fidget legs extend inward and stay inside the screen for all four dock edges`() {
        // 일반 휴대폰 오버레이 캔버스(px) · 기본 버블 60%: 지름 56dp×0.6 = 33.6dp, R = 16.8dp
        val density = 2.75f
        val w = 1080f
        val h = 2200f
        val r = 16.8f * density
        val bounds = DockEdgeGeometry.bounds(r, w, h, density)
        val tipFrac = DockFidgetSpec.tipRadiusFrac(1f)
        val bendMax = DockFidgetSpec.BEND_BASE_FRAC + DockFidgetSpec.BEND_WIGGLE_FRAC

        for (edge in DockEdge.entries) {
            // 가장 구석(코너)에 도킹했을 때가 가장 위험 — 양 끝 모두 확인
            val landings = listOf(
                DockEdgeGeometry.landingOnEdge(edge, -9999f, -9999f, bounds, false),
                DockEdgeGeometry.landingOnEdge(edge, 99999f, 99999f, bounds, false),
                DockEdgeGeometry.landingOnEdge(edge, w / 2f, h / 2f, bounds, false)
            )
            for (landing in landings) {
                for (leg in 0 until DockFidgetSpec.LEG_COUNT) {
                    for (swaySign in listOf(-1f, 0f, 1f)) {
                        val sway = swaySign * DockFidgetSpec.SWAY_RAD
                        val (dx, dy) = legDirection(edge, leg, sway)
                        val px = -dy
                        val py = dx
                        // 가장 멀리 뻗었을 때: 끝 1.58R + 옆 굽힘 0.22R×0.55, 무릎 1.286R + 굽힘 0.22R
                        val tipX = landing.centerX + dx * r * tipFrac + px * r * bendMax * 0.55f
                        val tipY = landing.centerY + dy * r * tipFrac + py * r * bendMax * 0.55f
                        val kneeX = landing.centerX + dx * r * DockFidgetSpec.kneeRadiusFrac(1f) + px * r * bendMax
                        val kneeY = landing.centerY + dy * r * DockFidgetSpec.kneeRadiusFrac(1f) + py * r * bendMax
                        for ((x, y) in listOf(tipX to tipY, kneeX to kneeY)) {
                            assertTrue("$edge leg$leg 화면 왼쪽 밖 ${x}", x in 2f..(w - 2f))
                            assertTrue("$edge leg$leg 화면 위쪽 밖 ${y}", y in 2f..(h - 2f))
                        }
                        // 안쪽 방향: 벽에서 멀어지는 성분 (LEFT: +x · RIGHT: −x · TOP: +y · BOTTOM: −y)
                        val inward = when (edge) {
                            DockEdge.LEFT -> dx
                            DockEdge.RIGHT -> -dx
                            DockEdge.TOP -> dy
                            DockEdge.BOTTOM -> -dy
                        }
                        // ±16° 흔들려도 최대 88° — 모든 다리가 항상 화면 안쪽 성분을 유지한다
                        assertTrue("$edge leg$leg 안쪽 방향 성분 $inward > 0", inward > 0.01f)
                    }
                }
            }
        }
    }

    // ── ④ 접근성 비활성화 유지 · 설정 호환 · 버전 ──────────────────

    @Test
    fun `accessibility stays disabled and settings keep 16 field compatibility`() {
        assertFalse(AutoInputOps.ACCESSIBILITY_ENABLED)
        assertFalse(AutoInputOps.canAutoInsert(enabled = true, serviceActive = true, focusedEditable = true))
        val m = manifest
        assertFalse(m.contains("BIND_ACCESSIBILITY_SERVICE"))
        assertFalse(m.contains("YeoboseyoAccessibilityService"))
        assertFalse(m.contains("accessibilityservice"))
        assertEquals(16, SettingsCodec.FIELD_COUNT)
        assertEquals(16, SettingsCodec.encode(com.dogyeom.yeoboseyo.core.AppSettings()).split('|').size)
        // 서비스의 꼼지락 저빈도 타이머 유지
        assertTrue(service.contains("private val dockFidget = DockFidget()"))
        assertTrue(service.contains("dockFidget.beginPeek()"))
        assertTrue(service.contains("cancelDockFidget()"))
    }

    @Test
    fun `version is 1 point 5 point 6 with version code 14`() {
        val g = gradle
        assertTrue(g.contains("versionCode = 14"))
        assertTrue(g.contains("versionName = \"1.5.6\""))
    }
}
