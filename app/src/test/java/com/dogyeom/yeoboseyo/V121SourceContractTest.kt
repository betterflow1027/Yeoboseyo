package com.dogyeom.yeoboseyo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * v1.2.1 코드 계약 테스트 — 완만한 접선 원호 물방울 도킹 · 테두리 제거(단일 Path, 매트) · 보이스 펄스 라인 아이콘.
 * 에뮬레이터 없이도 새 설계가 실제 소스에 들어갔는지 확인한다.
 */
class V121SourceContractTest {

    private fun locate(rel: String): File? {
        val candidates = listOf(File(rel), File("app/$rel"), File("../app/$rel"), File("../$rel"))
        return candidates.firstOrNull { it.exists() }?.canonicalFile
    }

    private fun source(rel: String): String {
        val f = locate(rel)
        assumeTrue("소스 파일을 찾지 못해 건너뜀: $rel", f != null)
        return f!!.readText(Charsets.UTF_8)
    }

    private fun codeOnly(src: String): String =
        src.replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("//[^\\n]*"), "")

    private val metaball get() = source("src/main/java/com/dogyeom/yeoboseyo/core/Metaball.kt")
    private val view get() = source("src/main/java/com/dogyeom/yeoboseyo/overlay/BubbleMetaballView.kt")
    private val dial get() = source("src/main/java/com/dogyeom/yeoboseyo/overlay/RadialDialView.kt")
    private val service get() = source("src/main/java/com/dogyeom/yeoboseyo/overlay/FloatingBubbleService.kt")
    private val pulse get() = source("src/main/java/com/dogyeom/yeoboseyo/overlay/VoicePulseIcon.kt")
    private val colors get() = source("src/main/java/com/dogyeom/yeoboseyo/core/ThemeColors.kt")
    private val gradle get() = source("build.gradle.kts")

    @Test
    fun `docked fillet is a tangent circular arc model not a cubic bezier bridge`() {
        val code = codeOnly(metaball)
        assertTrue(code.contains("DOCK_SINK_FACTOR = 0.08f"))
        assertTrue(code.contains("BRIDGE_SNAP_FACTOR = 2.0f")) // v1.5.3: 1.6 → 2.0 (가늘고 긴 장력 브릿지)
        assertTrue(code.contains("acos("))
        assertTrue(code.contains("filletRadiusPx"))
        assertTrue(code.contains("wallHalfPx"))
        assertTrue(code.contains("fun dockGapPx("))
        assertTrue(code.contains("fun dockInsetPx("))
        // 도킹·끌어떼기 모두 원호 모델 — 제어점 기반 베지어 필렛은 제거됐다
        assertFalse(code.contains("ctrlWallInsetPx"))
        assertFalse(code.contains("ctrlBackPx"))
        assertFalse(code.contains("cubicTo"))
    }

    @Test
    fun `docked body is one matte path with no rim stroke and tangent arc path`() {
        val code = codeOnly(view)
        val drawBody = code.substring(code.indexOf("private fun drawBody("), code.indexOf("private fun buildDockedPath("))
        // 단색 단일 Path 를 한 번에 — 테두리(rim/stroke) 를 따로 그리지 않는다
        assertFalse("도킹 본체에 테두리 stroke 가 남으면 안 된다", drawBody.contains("strokePaint"))
        assertFalse("strokePaint 필드가 남으면 안 된다", code.contains("strokePaint"))
        // 본체 경로는 분기마다 drawPath 한 번씩만 — 자유 원 1 + 좌우 1 + 상 1 + 하 1 (v1.5.0 4방향 도킹)
        assertEquals("본체 경로는 분기마다 drawPath 한 번씩만", 4, Regex("canvas\\.drawPath\\(blobPath, fillPaint\\)").findAll(drawBody).count())
        // 색·알파는 fillPaint 하나로
        assertTrue(drawBody.contains("fillPaint.color = accentColor"))
        assertTrue(drawBody.contains("canvas.drawPath(blobPath, fillPaint)"))
        // 도킹 경로는 벽 직선 + 접선 원호(arcTo) 들로만 이어진다 (v1.5.3: 장력 브릿지는 별도 buildTensionBridgePath)
        val docked = code.substring(code.indexOf("private fun buildDockedPath("), code.indexOf("private fun buildTensionBridgePath("))
        assertTrue(docked.contains("path.lineTo(0f, cyTop)"))
        assertTrue(docked.contains("path.arcTo("))
        assertTrue(docked.contains("bubbleSweep"))
        assertFalse(docked.contains("cubicTo"))
        // 좌우 벽 모두 대칭으로 그린다 (상·하는 같은 곡선을 ±90° 회전한 로컬 왼쪽 벽으로 그린다)
        assertTrue(docked.contains("dockWall == DockWall.LEFT"))
        assertTrue(docked.contains("180f - theta"))
    }

    @Test
    fun `bubble icon is the voice pulse line with soft off white and auto contrast`() {
        val v = codeOnly(view)
        assertTrue("버블 아이콘은 보이스 펄스 라인", v.contains("VoicePulseIcon.buildPath("))
        assertTrue("아이콘 색은 자동 대비 함수", v.contains("ColorMath.iconOnAccent(accentColor)"))
        assertFalse("옛 스탠드 마이크 드로어블 제거", v.contains("ic_stat_mic"))
        assertFalse("micDrawable 제거", v.contains("micDrawable"))
        // 다이얼 중심 버블도 같은 글리프·같은 색
        val d = codeOnly(dial)
        assertTrue(d.contains("VoicePulseIcon.buildPath("))
        assertTrue(d.contains("ColorMath.iconOnAccent(accent)"))
        assertFalse(d.contains("ic_stat_mic"))
        assertFalse(d.contains("micDrawable"))
        // 파형 꼭짓점·두께·색
        val p = codeOnly(pulse)
        assertTrue(p.contains("-0.48f"))
        assertTrue(p.contains("0.38f"))
        assertTrue(p.contains("STROKE_FACTOR = 0.095f"))
        // 둥근 선 끝·이음으로 그린다(버블 뷰·다이얼의 iconPaint)
        assertTrue(codeOnly(view).contains("strokeJoin = Paint.Join.ROUND"))
        assertTrue(codeOnly(view).contains("strokeCap = Paint.Cap.ROUND"))
        val c = codeOnly(colors)
        assertTrue(c.contains("ICON_SOFT_WHITE: Int = 0xFFE8EAEE.toInt()"))
        assertTrue(c.contains("fun iconOnAccent(accent: Int): Int = if (isLight(accent)) TEXT_DARK else ICON_SOFT_WHITE"))
    }

    @Test
    fun `service docks the bubble closer to the wall using the metaball dock gap`() {
        val code = codeOnly(service)
        assertFalse("옛 10dp 여백 도킹 제거", code.contains("EDGE_MARGIN_DP"))
        assertTrue(code.contains("private fun dockInsetPx("))
        assertTrue(code.contains("private fun dockEdgeMargin("))
        assertTrue(code.contains("DOCK_SINK_FACTOR"))
        assertTrue(code.contains("MetaballGeometry.dockGapPx(r)"))
        // 저장된 위치 판정은 y 로 — 왼쪽 벽 도킹 x 는 -1px 안팎의 음수일 수 있다
        assertTrue(code.contains("if (s.bubbleY >= 0)"))
        // 뷰 setDock 시그니처에서 도킹 간격 인자가 빠졌다(뷰가 중심·가장자리에서 직접 계산) — v1.5.0: 4방향 dockEdge
        assertTrue(code.contains("v.setDock(dockEdge, attachedToWall, bridgeStretch, filamentFillet)"))
        assertTrue(code.contains("mv.setDock(dockEdge, attachedToWall, bridgeStretch, filamentFillet)"))
        // v1.5.0: 4방향 도킹 경계·던지기 궤적은 DockEdgeGeometry 가 맡는다 (v1.5.3: 놓으면 predictRelease — 안 던지면 원래 자리 복귀)
        assertTrue(code.contains("val bounds = dockBounds(lp.width / 2f)"))
        assertTrue(code.contains("DockEdgeGeometry.predictRelease("))
        // 기존 물리·햅틱·끊김(v1.5.3: 2.0R)은 유지
        assertTrue(code.contains("MetaballGeometry.shouldSnapOff(gap, r)"))
        assertTrue(code.contains("vibrateSnap()"))
        assertTrue(code.contains("squash.snapBack()"))
    }

    @Test
    fun `version is bumped past 1 point 2 point 1`() {
        val g = gradle
        val code = Regex("versionCode\\s*=\\s*(\\d+)").find(g)?.groupValues?.get(1)?.toIntOrNull()
        val name = Regex("versionName\\s*=\\s*\"([^\"]+)\"").find(g)?.groupValues?.get(1)
        assertTrue("versionCode 는 6 보다 커야 한다", code != null && code > 6)
        assertTrue("versionName 이 1.2.1 에서 올라가야 한다", name != null && name != "1.2.1")
    }
}
