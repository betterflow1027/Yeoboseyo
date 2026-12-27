package com.dogyeom.yeoboseyo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * v1.5.0 코드 계약 테스트 —
 *  ① 레드니·사파이어 블루 타란툴라 스킨 + 설정 선택 칩
 *  ② 눈 방향 −90° 보정 · 아장아장 걷기(보행 수식·발자국)
 *  ③ 더 짙은 거미줄(α 0.96 · 2.0dp · 받침 1.2dp/0.68)
 *  ④ 혼자 산책 모드 + 알림 `산책 켜기/끄기` · 다이얼 미니 산책 버튼
 *  ⑤ 4방향 도킹(좌·우·상·하) + 던진 방향 ray-to-edge 직선 비행
 * 에뮬레이터 없이도 새 설계가 실제 소스에 들어갔는지 확인한다.
 */
class V150SourceContractTest {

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

    private val appTarget get() = source("src/main/java/com/dogyeom/yeoboseyo/core/AppTarget.kt")
    private val skin get() = source("src/main/java/com/dogyeom/yeoboseyo/core/SpiderSkin.kt")
    private val gait get() = source("src/main/java/com/dogyeom/yeoboseyo/core/SpiderGait.kt")
    private val roam get() = source("src/main/java/com/dogyeom/yeoboseyo/core/SpiderRoamController.kt")
    private val edgeGeo get() = source("src/main/java/com/dogyeom/yeoboseyo/core/DockEdgeGeometry.kt")
    private val metaball get() = source("src/main/java/com/dogyeom/yeoboseyo/core/Metaball.kt")
    private val spider get() = source("src/main/java/com/dogyeom/yeoboseyo/core/SpiderWeb.kt")
    private val dialGeo get() = source("src/main/java/com/dogyeom/yeoboseyo/core/RadialDial.kt")
    private val view get() = source("src/main/java/com/dogyeom/yeoboseyo/overlay/BubbleMetaballView.kt")
    private val dial get() = source("src/main/java/com/dogyeom/yeoboseyo/overlay/RadialDialView.kt")
    private val service get() = source("src/main/java/com/dogyeom/yeoboseyo/overlay/FloatingBubbleService.kt")
    private val notif get() = source("src/main/java/com/dogyeom/yeoboseyo/overlay/NotificationHelper.kt")
    private val ui get() = source("src/main/java/com/dogyeom/yeoboseyo/ui/YeoboseyoUi.kt")
    private val prefs get() = source("src/main/java/com/dogyeom/yeoboseyo/data/AppPrefs.kt")
    private val repo get() = source("src/main/java/com/dogyeom/yeoboseyo/data/AppRepository.kt")
    private val gradle get() = source("build.gradle.kts")

    @Test
    fun `version is at least 1 point 5 point 0 with version code 9 or later`() {
        // v1.5.1: 버전 고정 단언은 V151DockFixTest 가 담당한다(9/1.5.0 → 10/1.5.1)
        val g = gradle
        val code = Regex("versionCode\\s*=\\s*(\\d+)").find(g)?.groupValues?.get(1)?.toIntOrNull()
        val name = Regex("versionName\\s*=\\s*\"([^\"]+)\"").find(g)?.groupValues?.get(1)
        assertTrue("versionCode ≥ 9", (code ?: 0) >= 9)
        assertTrue("versionName ≥ 1.5.0", name != null && name.startsWith("1.5."))
    }

    // ── ① 타란툴라 스킨 2종 + 설정 선택 ──────────────────────

    @Test
    fun `two tarantula skins are bundled as 512 transparent drawable nodpi assets`() {
        for (name in listOf("ic_spider_redknee.png", "ic_spider_sapphire.png")) {
            val f = locate("src/main/res/drawable-nodpi/$name")
            assumeTrue("에셋 파일을 찾지 못해 건너뜀: $name", f != null)
            val bytes = f!!.readBytes()
            assertTrue("$name 크기", bytes.size > 50_000)
            assertEquals(0x89.toByte(), bytes[0])
            assertEquals('P'.code.toByte(), bytes[1])
            assertEquals('N'.code.toByte(), bytes[2])
            assertEquals('G'.code.toByte(), bytes[3])
            val w = ((bytes[16].toInt() and 0xFF) shl 24) or ((bytes[17].toInt() and 0xFF) shl 16) or
                ((bytes[18].toInt() and 0xFF) shl 8) or (bytes[19].toInt() and 0xFF)
            val h = ((bytes[20].toInt() and 0xFF) shl 24) or ((bytes[21].toInt() and 0xFF) shl 16) or
                ((bytes[22].toInt() and 0xFF) shl 8) or (bytes[23].toInt() and 0xFF)
            assertEquals(512, w)
            assertEquals(512, h)
            assertEquals("$name RGBA 투명 배경", 6, bytes[25].toInt())
        }
        val s = codeOnly(skin)
        assertTrue(s.contains("REDKNEE(\"redknee\", \"레드니\")"))
        assertTrue(s.contains("SAPPHIRE(\"sapphire\", \"사파이어 블루\")"))
        assertTrue(s.contains("fun fromKey("))
        assertFalse("안드로이드 의존 없는 순수 모델", s.contains("android."))
    }

    @Test
    fun `v1_5_4 hybrid tarantula replaces skin chips with live theme color composition`() {
        // v1.5.4: 별도 스킨 선택 칩 UI 제거 — 테마 컬러 하나로 3단 마스크를 실시간 합성한다
        val v = codeOnly(view)
        assertTrue(v.contains("R.drawable.ic_tarantula_base_mask"))
        assertTrue(v.contains("R.drawable.ic_tarantula_accent_mask"))
        assertTrue(v.contains("R.drawable.ic_tarantula_overlay"))
        assertTrue(v.contains("PorterDuffColorFilter(colors.bodyArgb, PorterDuff.Mode.SRC_IN)"))
        assertTrue(v.contains("PorterDuffColorFilter(colors.accentArgb, PorterDuff.Mode.SRC_IN)"))
        assertTrue(v.contains("spiderBitmapFor(accentColor)"))
        assertTrue(v.contains("inScaled = false"))
        assertFalse("v1.5.4: 뷰가 스킨 선택을 받지 않는다", v.contains("fun setSpiderSkin(skin: SpiderSkin)"))

        val u = codeOnly(ui)
        val settingsTab = u.substring(u.indexOf("private fun SettingsTab("), u.indexOf("private fun ColorPickerModal("))
        assertFalse("v1.5.4: 스킨 선택 칩 UI 제거", settingsTab.contains("SpiderSkin.entries"))
        assertFalse(settingsTab.contains("타란툴라 스킨"))
        assertFalse(settingsTab.contains("it.copy(spiderSkin = skin)"))

        // 저장 호환을 위해 설정 모델의 spiderSkin 자리는 그대로 남긴다(16필드)
        val a = codeOnly(appTarget)
        assertTrue(a.contains("val spiderSkin: SpiderSkin = SpiderSkin.DEFAULT"))
        assertTrue(a.contains("v.spiderSkin.key"))
        assertTrue(a.contains("spiderSkin = SpiderSkin.fromKey(p.getOrNull(13))"))
    }

    // ── ② 눈 방향 −90° + 아장아장 걷기 ─────────────────────────

    @Test
    fun `spider rotation faces movement direction minus 90 degrees for eyes down skins`() {
        val code = codeOnly(spider)
        val rot = code.substring(code.indexOf("fun targetRotationDeg("), code.indexOf("fun normalizeDeg("))
        assertTrue("atan2(vy, vx) − 90°", rot.contains(".toFloat() - 90f"))
        assertTrue(rot.contains("normalizeDeg(raw)"))
        assertFalse("옛 +90° 오프셋 제거", rot.contains("+ 90f"))
    }

    @Test
    fun `walking gait lives in pure SpiderGait with the requested amplitudes`() {
        val code = codeOnly(gait)
        assertFalse("안드로이드 의존 없는 순수 로직", code.contains("android."))
        assertTrue(code.contains("const val STRIDE_DP = 22f"))
        assertTrue(code.contains("const val SQUASH_X_AMP = 0.065f"))
        assertTrue(code.contains("const val SQUASH_Y_AMP = 0.055f"))
        assertTrue(code.contains("const val TILT_DEG = 10f"))
        assertTrue(code.contains("const val BOB_DP = 1.6f"))
        assertTrue(code.contains("const val IDLE_BREATH_HZ = 1.5f"))
        assertTrue(code.contains("const val FOOTPRINT_LIFE_SEC = 0.35f"))
        assertTrue(code.contains("const val FOOTPRINT_MAX = 3"))
        assertTrue(code.contains("fun advancePhase("))
        assertTrue(code.contains("fun energy("))
        assertTrue(code.contains("fun scaleX("))
        assertTrue(code.contains("fun scaleY("))
        assertTrue(code.contains("fun tiltDeg("))
        assertTrue(code.contains("fun bobDp("))
        assertTrue(code.contains("fun breathScale("))
        assertTrue(code.contains("fun footprintAlpha("))
        assertTrue(code.contains("class FootprintTrail("))
    }

    @Test
    fun `view applies the gait pose and footprint dots to the tarantula`() {
        val code = codeOnly(view)
        val drawSpider = code.substring(code.indexOf("private fun drawSpider("), code.indexOf("private fun drawFootprints("))
        assertTrue(drawSpider.contains("canvas.translate(sx, sy - gaitBobPx)"))
        assertTrue(drawSpider.contains("canvas.rotate(spiderRotationDeg + gaitTiltDeg)"))
        assertTrue(drawSpider.contains("val scX = gaitScaleX * gaitBreath"))
        assertTrue(drawSpider.contains("val scY = gaitScaleY * gaitBreath"))
        assertTrue(drawSpider.contains("canvas.scale(scX, scY)"))
        assertTrue(code.contains("private fun drawFootprints("))
        assertTrue(code.contains("SpiderGait.footprintAlpha(f.ageSec)"))
        assertTrue(code.contains("fun setGait("))
        assertTrue(code.contains("fun setFootprints("))
        val onDraw = code.substring(code.indexOf("override fun onDraw("), code.indexOf("private fun drawBody("))
        assertTrue("발자국은 거미(본체) 아래에 그린다", onDraw.indexOf("drawFootprints(canvas)") < onDraw.indexOf("drawBody(canvas, r, w, alpha)"))
        val svc = codeOnly(service)
        assertTrue(svc.contains("SpiderGait.advancePhase("))
        assertTrue(svc.contains("SpiderGait.energy("))
        assertTrue(svc.contains("SpiderGait.scaleX(gaitPhase, gaitEnergy)"))
        assertTrue(svc.contains("SpiderGait.scaleY(gaitPhase, gaitEnergy)"))
        assertTrue(svc.contains("SpiderGait.tiltDeg(gaitPhase, gaitEnergy)"))
        assertTrue(svc.contains("SpiderGait.bobDp(gaitPhase, gaitEnergy)"))
        assertTrue(svc.contains("SpiderGait.breathScale(gaitTime, gaitEnergy)"))
        assertTrue(svc.contains("dragFootprints.update("))
    }

    // ── ③ 더 짙은 거미줄 ─────────────────────────────────────

    @Test
    fun `web is darker and thicker than v1 point 4`() {
        val s = codeOnly(spider)
        assertTrue(s.contains("const val WEB_MAX_ALPHA = 0.96f"))
        val v = codeOnly(view)
        assertTrue(v.contains("const val WEB_STROKE_DP = 2.0f"))
        assertTrue(v.contains("const val WEB_SHADOW_EXTRA_DP = 1.2f"))
        assertTrue(v.contains("const val WEB_SHADOW_ALPHA = 0.68f"))
        val drawWeb = v.substring(v.indexOf("private fun drawWeb("), v.indexOf("private fun drawPrey("))
        assertTrue(drawWeb.contains("webPaint.strokeWidth = dp(WEB_STROKE_DP) + dp(WEB_SHADOW_EXTRA_DP)"))
        assertTrue(drawWeb.contains("webPaint.strokeWidth = dp(WEB_STROKE_DP)"))
    }

    // ── ④ 혼자 산책 모드 + 빠른 토글 ─────────────────────────

    @Test
    fun `roam controller is pure kotlin with the requested speeds rests and safe area`() {
        val code = codeOnly(roam)
        assertFalse("안드로이드 의존 없는 순수 상태 머신", code.contains("android."))
        assertTrue(code.contains("const val PREY_MIN = 3"))
        assertTrue(code.contains("const val PREY_MAX = 4"))
        assertTrue(code.contains("const val SPEED_MIN_DP_S = 45f"))
        assertTrue(code.contains("const val SPEED_MAX_DP_S = 65f"))
        assertTrue(code.contains("const val REST_MIN_SECONDS = 1.2f"))
        assertTrue(code.contains("const val REST_MAX_SECONDS = 2.5f"))
        assertTrue(code.contains("const val WEB_ALPHA = 0.50f"))
        assertTrue(code.contains("const val SAFE_LEFT_DP = 36f"))
        assertTrue(code.contains("const val SAFE_RIGHT_DP = 36f"))
        assertTrue(code.contains("const val SAFE_TOP_DP = 100f"))
        assertTrue(code.contains("const val SAFE_BOTTOM_DP = 96f"))
        assertTrue(code.contains("enum class RoamPhase { WALKING, EATING, RESTING }"))
        assertTrue(code.contains("class RoamBoard("))
        assertTrue(code.contains("class SpiderRoamController("))
        assertTrue(code.contains("fun pause()"))
        assertTrue(code.contains("fun resume()"))
        assertTrue(code.contains("fun stop()"))
    }

    @Test
    fun `service owns the idle roam state machine and returns to dock immediately`() {
        val code = codeOnly(service)
        assertTrue(code.contains("private val roam = SpiderRoamController()"))
        assertTrue(code.contains("private var roamEnabled: Boolean = false"))
        assertTrue(code.contains("private var roamActive: Boolean = false"))
        assertTrue(code.contains("private fun canStartRoam(): Boolean"))
        assertTrue(code.contains("state == CapsuleState.HIDDEN && capsuleRoot == null && dialView == null"))
        assertTrue(code.contains("!bubbleTouching && !holdGesture.isHolding"))
        assertTrue(code.contains("private fun tryStartRoam()"))
        assertTrue(code.contains("SpiderRoamSpec.SAFE_LEFT_DP"))
        assertTrue(code.contains("SpiderRoamSpec.SAFE_TOP_DP"))
        assertTrue(code.contains("SpiderRoamSpec.SAFE_BOTTOM_DP"))
        assertTrue(code.contains("private fun stepRoam(dt: Float)"))
        assertTrue(code.contains("private fun endRoamReturnToDock()"))
        assertTrue(code.contains("private fun stopRoamNow(returnToDock: Boolean)"))
        assertTrue(code.contains("private fun cancelRoamForDrag()"))
        assertTrue(code.contains("private fun syncRoamSetting(on: Boolean)"))
        assertTrue(code.contains("syncRoamSetting(s.spiderIdleRoamEnabled)"))
        // 탭 → STT(도킹 복귀), 길게 → 다이얼, 드래그 → 사용자 드래그 우선
        val openCapsule = code.substring(code.indexOf("private fun openCapsule("), code.indexOf("private fun installCapsuleBackClose("))
        assertTrue(openCapsule.contains("if (roamActive || roamFading) endRoamReturnToDock()"))
        val longPress = code.substring(code.indexOf("private fun onBubbleLongPress("), code.indexOf("private fun onDialRoamTap("))
        assertTrue(longPress.contains("if (roamActive || roamFading) endRoamReturnToDock()"))
        val move = code.substring(code.indexOf("MotionEvent.ACTION_MOVE ->"), code.indexOf("MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->"))
        assertTrue(move.contains("if (roamActive || roamFading) cancelRoamForDrag()"))
        val down = code.substring(code.indexOf("MotionEvent.ACTION_DOWN ->"), code.indexOf("MotionEvent.ACTION_MOVE ->"))
        assertTrue("산책 중 터치하면 그 자리에서 멈춘다", down.contains("if (roamActive) roam.pause()"))
        // 터치 박스(작은 창)가 타란툴라를 따라간다
        assertTrue(code.contains("private fun moveBubbleWindowTo(cx: Float, cy: Float, lp: WindowManager.LayoutParams)"))
        assertTrue(code.substring(code.indexOf("private fun stepRoam("), code.indexOf("private fun moveBubbleWindowTo("))
            .contains("moveBubbleWindowTo(roam.x, roam.y, lp)"))
        // 산책 중에는 은은한 웹(0.50) · 점수 배지 숨김
        assertTrue(code.contains("SpiderRoamSpec.WEB_ALPHA"))
        assertTrue(code.contains("badgeVisible = false"))
        // 꺼지면 즉시 물방울 도킹 복귀
        assertTrue(code.contains("stopRoamNow(returnToDock = true)"))
    }

    @Test
    fun `notification has a quick roam toggle action that flips the setting`() {
        val n = codeOnly(notif)
        assertTrue(n.contains("const val ACTION_ROAM_ON = \"산책 켜기\""))
        assertTrue(n.contains("const val ACTION_ROAM_OFF = \"산책 끄기\""))
        assertTrue(n.contains("fun roamActionLabel(roamEnabled: Boolean): String"))
        assertTrue(n.contains("FloatingBubbleService.ACTION_TOGGLE_ROAM"))
        assertTrue(n.contains("addAction(0, roamActionLabel(roamEnabled), toggleRoamPi)"))
        assertTrue(n.contains("PendingIntent.getService"))
        val s = codeOnly(service)
        assertTrue(s.contains("const val ACTION_TOGGLE_ROAM = \"com.dogyeom.yeoboseyo.action.TOGGLE_ROAM\""))
        assertTrue(s.contains("if (intent?.action == ACTION_TOGGLE_ROAM)"))
        assertTrue(s.contains("private fun toggleRoamQuick()"))
        assertTrue(s.contains("it.copy(spiderIdleRoamEnabled = !cur)"))
        assertTrue(s.contains("private fun applyNotification()"))
        assertTrue(s.contains("NotificationHelper.build(this, AppRepository.settings.value.spiderIdleRoamEnabled)"))
        assertTrue(s.contains("NotificationHelper.build(this, AppRepository.settings.value.spiderIdleRoamEnabled),"))
    }

    @Test
    fun `dial has a 32dp mini roam toggle opposite the close badge without overlapping chips`() {
        val g = codeOnly(dialGeo)
        assertTrue(g.contains("const val ROAM_RADIUS_DP = 16f"))
        assertTrue(g.contains("fun roamBadgeCenter("))
        assertTrue(g.contains("fun closeBadgeCenter("))
        assertTrue(g.contains("enum class DialSide { LEFT, RIGHT, UP, DOWN }"))
        val d = codeOnly(dial)
        assertTrue(d.contains("roamEnabled: Boolean = false"))
        assertTrue(d.contains("private val onRoamTap: () -> Unit"))
        assertTrue(d.contains("private fun drawRoamBadge("))
        assertTrue(d.contains("downOnRoam = true"))
        assertTrue(d.contains("roam -> onRoamTap()"))
        assertTrue(d.contains("RadialDialGeometry.roamBadgeCenter(layout, d, halfH, halfW)"))
        assertTrue(d.contains("RadialDialGeometry.closeBadgeCenter(layout, d, halfH, halfW)"))
        assertTrue(d.contains("RadialDialGeometry.dirSignFor(layout.side)"))
        val s = codeOnly(service)
        assertTrue(s.contains("roamEnabled = s.spiderIdleRoamEnabled"))
        assertTrue(s.contains("onRoamTap = { onDialRoamTap() }"))
        assertTrue(s.contains("private fun onDialRoamTap()"))
        val uiCode = codeOnly(ui)
        val settingsTab = uiCode.substring(uiCode.indexOf("private fun SettingsTab("), uiCode.indexOf("private fun ColorPickerModal("))
        assertTrue(settingsTab.contains("혼자 산책 모드 (멍때리기)"))
        assertTrue(settingsTab.contains("켜 두면 가만히 있을 때 타란툴라가 거미줄 위를 혼자 슬슬 기어다니며 먹잇감을 쫓아가요"))
        assertTrue(settingsTab.contains("checked = settings.spiderIdleRoamEnabled"))
        assertTrue(settingsTab.contains("it.copy(spiderIdleRoamEnabled = on)"))
    }

    // ── ⑤ 4방향 도킹 + 던진 방향 비행 ─────────────────────────

    @Test
    fun `dock edge geometry covers four edges nearest snap ray hit and ease out flight`() {
        val code = codeOnly(edgeGeo)
        assertFalse("안드로이드 의존 없는 순수 기하", code.contains("android."))
        assertTrue(code.contains("enum class DockEdge {"))
        assertTrue(code.contains("LEFT, RIGHT, TOP, BOTTOM"))
        // v1.5.3 황금 밸런스: 180 → 300 dp/s · 비행 0.13~0.30초
        assertTrue(code.contains("const val FLING_THRESHOLD_DP_S = 300f"))
        assertTrue(code.contains("const val MIN_FLIGHT_SECONDS = 0.13f"))
        assertTrue(code.contains("const val MAX_FLIGHT_SECONDS = 0.30f"))
        assertTrue(code.contains("fun releaseVelocity("))
        assertTrue(code.contains("fun nearestEdge("))
        assertTrue(code.contains("fun rayHit("))
        assertTrue(code.contains("fun predictLanding("))
        assertTrue(code.contains("fun flightDuration("))
        assertTrue(code.contains("fun easeOutCubic(t: Float): Float"))
        assertTrue(code.contains("1f - inv * inv * inv"))
        assertTrue(code.contains("fun flightProgress("))
        assertTrue(code.contains("fun flightX("))
        assertTrue(code.contains("fun flightY("))
        assertTrue(code.contains("fun wallContact("))

        val m = codeOnly(metaball)
        assertTrue(m.contains("fun edgeFor("))
        assertTrue(m.contains("fun gapToEdge("))
        assertTrue(m.contains("fun blobForEdge("))
        assertTrue(m.contains("fun blobFromDistance("))

        val s = codeOnly(service)
        assertTrue(s.contains("private var dockEdge: DockEdge = DockEdge.RIGHT"))
        // v1.5.1: 상태바/내비 인셋을 도킹 벽 기준선으로 더하지 않고, 오버레이 프레임(캔버스) 크기로 계산한다
        assertTrue(s.contains("private fun computeFrameSize(): Pair<Int, Int>"))
        assertTrue(s.contains("private fun frameSize(): Pair<Int, Int>"))
        assertTrue(s.contains("WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.navigationBars()"))
        assertTrue(s.contains("private fun dockBounds(radiusPx: Float): DockBounds"))
        assertTrue(s.contains("sideTopMarginPx = dp(TOP_MARGIN_DP).toFloat()"))
        assertTrue(s.contains("sideBottomMarginPx = dp(BOTTOM_RESERVED_DP).toFloat()"))
        assertTrue(s.contains("DockEdgeGeometry.predictRelease("))
        assertTrue(s.contains("DockEdgeGeometry.predictLanding("))
        assertTrue(s.contains("DockEdgeGeometry.flightProgress(flightElapsed, flightDuration)"))
        assertTrue(s.contains("DockEdgeGeometry.flightX(flightStartX, flightTargetX, progress)"))
        assertTrue(s.contains("DockEdgeGeometry.flightY(flightStartY, flightTargetY, progress)"))
        assertTrue(s.contains("DockEdgeGeometry.wallContact(landing.edge, landing.centerX, landing.centerY, bounds)"))
        assertTrue(s.contains("AppRepository.recordDockEdge(this, dockEdge)"))
        assertTrue(s.contains("MetaballGeometry.edgeFor("))
        assertTrue(s.contains("MetaballGeometry.gapToEdge("))
        assertTrue("기존 0.92R 도킹 간격 계산 유지", s.contains("MetaballGeometry.shouldSnapOff(gap, r)"))
        // 옛 2방향·스프링 스냅 제거
        assertFalse(s.contains("WallSnapMotion"))
        assertFalse(s.contains("dockWall"))

        val p = codeOnly(prefs)
        assertTrue(p.contains("const val KEY_DOCK_EDGE = \"dockEdge\""))
        assertTrue(p.contains("fun loadDockEdge(): DockEdge"))
        assertTrue(p.contains("fun saveDockEdge(edge: DockEdge)"))
        val r = codeOnly(repo)
        assertTrue(r.contains("val dockEdge: State<DockEdge>"))
        assertTrue(r.contains("fun recordDockEdge(context: Context? = null, edge: DockEdge)"))
    }

    @Test
    fun `view draws top and bottom docked droplets by rotating the same tangent arc path`() {
        val code = codeOnly(view)
        assertTrue(code.contains("var edge: DockEdge = DockEdge.RIGHT"))
        assertTrue(code.contains("fun setDock(edge: DockEdge, attached: Boolean, stretch: Float, fillet: Float)"))
        // v1.5.1: 벽 = 캔버스 경계 그 자체(0 / h) — 상태바·내비 인셋(topSafePx/bottomSafePx)을 더하지 않는다
        assertTrue(code.contains("MetaballGeometry.blobForEdge(edge, centerX, centerY, r, w, h, stretch, fillet)"))
        assertFalse(code.contains("topSafePx"))
        assertFalse(code.contains("bottomSafePx"))
        assertTrue(code.contains("private fun drawDockedDrop("))
        val drop = code.substring(code.indexOf("private fun drawDockedDrop("), code.indexOf("private fun buildDockedPath("))
        assertTrue("상단 도킹: +90° 회전 프레임", drop.contains("canvas.rotate(90f)"))
        assertTrue("하단 도킹: −90° 회전 프레임", drop.contains("canvas.rotate(-90f)"))
        assertTrue(drop.contains("val lcx = centerY - wallY"))
        assertTrue(drop.contains("val lcx = wallY - centerY"))
        assertTrue(drop.contains("buildDockedPath(blobPath, r, blob, lcx, 0f, h, DockWall.LEFT)"))
        // 펄스 아이콘은 상·하 도킹에서도 회전하지 않고 화면 기준 똑바로(수평)
        assertTrue(drop.contains("drawPulseScreen("))
        // 같은 접선 원호 곡선을 좌표 인자로 재사용 — 이음새 0%
        assertTrue(code.contains("private fun buildDockedPath(path: Path, r: Float, blob: DockBlob, cx: Float, cy: Float, wv: Float, dockWall: DockWall)"))
    }
}
