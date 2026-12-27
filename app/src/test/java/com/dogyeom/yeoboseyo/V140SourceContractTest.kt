package com.dogyeom.yeoboseyo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * v1.4.0 코드 계약 테스트 — 풀 🕸 웹 · 손가락 오프셋 · 비행 실크 · 먹잇감 미니게임 · 뒤로가기 취소.
 * 에뮬레이터 없이도 새 설계가 실제 소스에 들어갔는지 확인한다.
 */
class V140SourceContractTest {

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
    private val spider get() = source("src/main/java/com/dogyeom/yeoboseyo/core/SpiderWeb.kt")
    private val preyGame get() = source("src/main/java/com/dogyeom/yeoboseyo/core/SpiderPreyGame.kt")
    private val view get() = source("src/main/java/com/dogyeom/yeoboseyo/overlay/BubbleMetaballView.kt")
    private val dial get() = source("src/main/java/com/dogyeom/yeoboseyo/overlay/RadialDialView.kt")
    private val service get() = source("src/main/java/com/dogyeom/yeoboseyo/overlay/FloatingBubbleService.kt")
    private val ui get() = source("src/main/java/com/dogyeom/yeoboseyo/ui/YeoboseyoUi.kt")
    private val prefs get() = source("src/main/java/com/dogyeom/yeoboseyo/data/AppPrefs.kt")
    private val repo get() = source("src/main/java/com/dogyeom/yeoboseyo/data/AppRepository.kt")
    private val gradle get() = source("build.gradle.kts")

    @Test
    fun `version is bumped to 1 point 5 point 3 with version code 11`() {
        // v1.5.3: 버전 고정 단언은 여기서 갱신한다(11/1.5.3)
        val g = gradle
        assertTrue(g.contains("versionCode = 11"))
        assertTrue(g.contains("versionName = \"1.5.3\""))
    }

    // ── 1) 풀 🕸 웹: 선명한 0.96 알파 · 360° 12가닥 · 8겹 · 화면 끝까지 ──

    @Test
    fun `full web geometry covers the whole screen with 12 strands and 8 rings at alpha 0 point 96`() {
        val code = codeOnly(spider)
        assertTrue(code.contains("const val WEB_MAX_ALPHA = 0.96f"))
        assertTrue(code.contains("const val RADIAL_COUNT = 12"))
        assertTrue(code.contains("const val RING_COUNT = 8"))
        assertTrue(code.contains("const val WEB_FADE_SECONDS = 0.45f"))
        assertTrue(code.contains("const val CENTER_BIAS = 0.30f"))
        assertTrue(code.contains("fun webCenter("))
        assertTrue(code.contains("fun coverRadius("))
        assertTrue(code.contains("fun radialAngles360("))
        assertTrue(code.contains("fun webRadiusAt("))
        assertTrue(code.contains("fun intersection("))
        assertTrue(code.contains("hypot(dx.toDouble(), dy.toDouble()).toFloat()"))
    }

    @Test
    fun `view draws the full web to the screen corners with thicker two tone strokes`() {
        val code = codeOnly(view)
        val drawWeb = code.substring(code.indexOf("private fun drawWeb("), code.indexOf("private fun drawPrey("))
        assertTrue(drawWeb.contains("SpiderWebGeometry.webCenter(webAnchorX, webAnchorY, w, h)"))
        assertTrue(drawWeb.contains("SpiderWebGeometry.coverRadius(cx, cy, w, h)"))
        assertTrue(drawWeb.contains("SpiderWebGeometry.webRadiusAt(p, coverR)"))
        assertTrue(drawWeb.contains("SpiderWebGeometry.radialAngles360()"))
        assertTrue(drawWeb.contains("SpiderWebGeometry.ringFractions()"))
        // 링 8겹은 가닥 i → (i+1)%n 을 모두 이어 닫힌 고리를 이룬다(360° 풀 웹)
        assertTrue(drawWeb.contains("val next = (i + 1) % n"))
        // 선 두께 2.0dp + 어두운 받침 1.2dp 이중 톤 (v1.5.0: 조금 더 짙게)
        assertTrue(code.contains("const val WEB_STROKE_DP = 2.0f"))
        assertTrue(code.contains("const val WEB_SHADOW_EXTRA_DP = 1.2f"))
        assertTrue(drawWeb.contains("webPaint.strokeWidth = dp(WEB_STROKE_DP) + dp(WEB_SHADOW_EXTRA_DP)"))
        assertTrue(drawWeb.contains("webPaint.strokeWidth = dp(WEB_STROKE_DP)"))
        // 웹 중심 편향 전 앵커 기준 반지름이 화면 높이·폭에 맞춰진다(기존 0.62·높이 제한 제거)
        assertFalse(drawWeb.contains("WEB_RADIUS_HEIGHT_FACTOR"))
    }

    // ── 2) 손가락 밖 오프셋 ─────────────────────────────────

    @Test
    fun `spider offset geometry stays 66 to 70dp upward and is smoothed and clamped`() {
        val code = codeOnly(spider)
        val offset = code.substring(code.indexOf("object SpiderOffsetGeometry"), code.length)
        // v1.5.3: 44 → 68dp (66~70) — 엄지에 가리지 않고 또릿하게
        assertTrue(offset.contains("const val BASE_OFFSET_DP = -68f"))
        assertTrue(offset.contains("const val DIR_X_DP = 16f"))
        assertTrue(offset.contains("const val DIR_Y_DP = 10f"))
        assertTrue(offset.contains("const val MIN_MAGNITUDE_DP = 66f"))
        assertTrue(offset.contains("const val MAX_MAGNITUDE_DP = 70f"))
        assertTrue(offset.contains("fun targetOffsetDp("))
        assertTrue(offset.contains("fun smooth("))
        assertTrue(offset.contains("fun clampToScreen("))
    }

    @Test
    fun `view renders the spider outside the finger using the touch offset`() {
        val code = codeOnly(view)
        assertTrue(code.contains("private var spiderOffsetX: Float = 0f"))
        assertTrue(code.contains("private var spiderOffsetY: Float = 0f"))
        val drawSpider = code.substring(code.indexOf("private fun drawSpider("), code.indexOf("private fun drawWeb("))
        assertTrue("거미는 손가락 중심 + 오프셋에 그린다", drawSpider.contains("val sx = centerX + spiderOffsetX"))
        assertTrue(drawSpider.contains("val sy = centerY + spiderOffsetY"))
        assertTrue(drawSpider.contains("canvas.translate(sx, sy - gaitBobPx)"))
        // 웹 장력 기준점도 거미의 시각적 중심
        val drawWeb = code.substring(code.indexOf("private fun drawWeb("), code.indexOf("private fun drawPrey("))
        assertTrue(drawWeb.contains("val sx = centerX + spiderOffsetX"))
        assertTrue(drawWeb.contains("val sy = centerY + spiderOffsetY"))
    }

    @Test
    fun `service smooths the spider offset while dragging and returns it to zero in flight`() {
        val code = codeOnly(service)
        assertTrue(code.contains("private var spiderOffsetX: Float = 0f"))
        assertTrue(code.contains("SpiderOffsetGeometry.targetOffsetDp(spiderDirX, spiderDirY)"))
        assertTrue(code.contains("SpiderOffsetGeometry.smooth(spiderOffsetX, spiderOffsetTargetX, dt, SpiderOffsetGeometry.SMOOTH_RATE)"))
        assertTrue(code.contains("SpiderOffsetGeometry.clampToScreen("))
        val ret = code.substring(code.indexOf("private fun stepSpiderOffsetReturn("), code.indexOf("private fun ensureFrameLoop("))
        assertTrue(ret.contains("SpiderOffsetGeometry.smooth(spiderOffsetX, 0f, dt, SpiderOffsetGeometry.RETURN_RATE)"))
        assertTrue(code.contains("if (spiderDragging) stepSpiderOffsetAndPrey(dt)"))
        assertTrue(code.contains("else if (spiderInFlight || spiderLanded) stepSpiderOffsetReturn(dt)"))
    }

    // ── 3) 꼬리 실크 라인은 비행 중에만 ─────────────────────

    @Test
    fun `silk line is drawn only during the wall snap flight and vanishes on landing`() {
        val viewCode = codeOnly(view)
        val silk = viewCode.substring(viewCode.indexOf("private fun drawSilk("), viewCode.indexOf("private fun drawSpider("))
        assertTrue("드래그 중에는 실크 없음", silk.contains("if (!silkVisible) return"))
        assertTrue(silk.contains("silkPath.moveTo(silkAnchorX, silkAnchorY)"))
        assertTrue(silk.contains("silkPath.lineTo(sx, sy)"))
        val serviceCode = codeOnly(service)
        assertTrue(serviceCode.contains("SpiderWebGeometry.silkVisible(spiderDragging, spiderInFlight, spiderLanded)"))
        // 날아가기 시작할 때 앵커를 잡고 silkVisible = flightActive
        val snap = serviceCode.substring(serviceCode.indexOf("private fun startWallSnap("), serviceCode.indexOf("private fun stepWallSnap("))
        assertTrue(snap.contains("silkVisible = flightActive"))
        assertTrue(snap.contains("val contact = DockEdgeGeometry.wallContact(landing.edge, landing.centerX, landing.centerY, bounds)"))
        assertTrue(snap.contains("silkAnchorX = contact.first"))
        assertTrue(snap.contains("silkAnchorY = contact.second"))
        // 착지하면 사라진다
        val step = serviceCode.substring(serviceCode.indexOf("private fun stepWallSnap("), serviceCode.indexOf("private fun finishWallSnap("))
        assertTrue(step.contains("silkVisible = false"))
        val geo = codeOnly(spider)
        assertTrue(geo.contains("fun silkVisible(dragging: Boolean, inFlight: Boolean, landed: Boolean)"))
        assertTrue(geo.contains("inFlight && !landed && !dragging"))
    }

    // ── 4) 먹잇감 미니게임 ──────────────────────────────────

    @Test
    fun `prey game is pure kotlin with spawn capture respawn and popup specs`() {
        val code = codeOnly(preyGame)
        assertFalse("안드로이드 의존 없는 순수 로직", code.contains("android."))
        assertTrue(code.contains("enum class PreyKind(val points: Int)"))
        assertTrue(code.contains("FLY(1)"))
        assertTrue(code.contains("FIREFLY(2)"))
        assertTrue(code.contains("const val SPAWN_MIN = 4"))
        assertTrue(code.contains("const val SPAWN_MAX = 5"))
        assertTrue(code.contains("const val RESPAWN_MIN = 3"))
        assertTrue(code.contains("const val RESPAWN_MAX = 4"))
        assertTrue(code.contains("const val SPAWN_MIN_DIST_DP = 80f"))
        assertTrue(code.contains("const val HIT_RADIUS_FACTOR = 1.15f"))
        assertTrue(code.contains("const val POPUP_SECONDS = 0.6f"))
        assertTrue(code.contains("fun spawnInitial("))
        assertTrue(code.contains("fun respawn("))
        assertTrue(code.contains("fun capture("))
        assertTrue(code.contains("fun update("))
        assertTrue(code.contains("fun hitRadiusPx(radiusPx: Float): Float = radiusPx * HIT_RADIUS_FACTOR"))
        assertTrue(code.contains("object SpiderScoreOps"))
    }

    @Test
    fun `view draws prey popups and the top score badge in order`() {
        val code = codeOnly(view)
        val onDraw = code.substring(code.indexOf("override fun onDraw("), code.indexOf("private fun drawBody("))
        val iWeb = onDraw.indexOf("drawWeb(canvas, r, w)")
        val iPrey = onDraw.indexOf("drawPrey(canvas)")
        val iBody = onDraw.indexOf("drawBody(canvas, r, w, alpha)")
        val iBadge = onDraw.indexOf("drawScoreBadge(canvas, w)")
        val iPop = onDraw.indexOf("drawPopups(canvas)")
        assertTrue("웹 → 먹잇감 → 본체 → 배지 → 팝업 순서", iWeb in 0 until iPrey && iPrey < iBody && iBody < iBadge && iBadge < iPop)
        assertTrue(code.contains("private fun drawFly("))
        assertTrue(code.contains("private fun drawFirefly("))
        assertTrue(code.contains("RadialGradient("))
        assertTrue(code.contains("private fun drawPopups("))
        assertTrue(code.contains("private fun drawScoreBadge("))
        assertTrue(code.contains("\"\$score  ·  BEST \$best\""))
        assertTrue("상태바 아래 안전 영역", code.contains("statusBarPx + dp(10f)"))
        assertTrue(code.contains("fun setPrey("))
        assertTrue(code.contains("\"+\${pp.amount}\""))
    }

    @Test
    fun `service spawns prey on drag start captures with the visual spider center and saves the high score`() {
        val code = codeOnly(service)
        val update = code.substring(code.indexOf("private fun updateSpiderDrag("), code.indexOf("private fun webBoard("))
        assertTrue(update.contains("preyGame.beginSession()"))
        assertTrue(update.contains("if (!preyGame.spawned) spawnPrey(initial = true, avoidX = cx + spiderOffsetX, avoidY = cy + spiderOffsetY)"))
        assertTrue(code.contains("private fun spawnPrey(initial: Boolean, avoidX: Float, avoidY: Float)"))
        assertTrue(code.contains("if (initial) preyGame.spawnInitial(board, avoidX, avoidY, minDist, sep)"))
        assertTrue(code.contains("else preyGame.respawn(board, avoidX, avoidY, minDist, sep)"))
        assertTrue(code.contains("val hitRadius = SpiderPreySpec.hitRadiusPx(lp.width / 2f)"))
        assertTrue(code.contains("val gained = preyGame.capture(visX, visY, hitRadius)"))
        assertTrue(code.contains("AppRepository.recordSpiderScore(this, preyGame.score)"))
        assertTrue(code.contains("if (preyGame.prey.isEmpty()) spawnPrey(initial = false, avoidX = visX, avoidY = visY)"))
        // 경쾌한 15ms 틱
        val tick = code.substring(code.indexOf("private fun vibrateTick("), code.indexOf("override fun onReadyForSpeech("))
        assertTrue(tick.contains("VibrationEffect.createOneShot(15, VibrationEffect.DEFAULT_AMPLITUDE)"))
        // 웹이 사라질 때 먹잇감·배지도 함께 사라진다
        assertTrue(code.contains("v.setPrey("))
        assertTrue(code.contains("best = AppRepository.spiderHighScore.value"))
        // 설정 OFF 면 먹잇감·팝업도 비활성
        assertTrue(code.contains("prey = if (spiderEnabled) preyGame.prey else emptyList()"))
    }

    @Test
    fun `high score is persisted separately and shown under the spider drag switch`() {
        val p = codeOnly(prefs)
        assertTrue(p.contains("const val KEY_SPIDER_HIGH_SCORE = \"spiderHighScore\""))
        assertTrue(p.contains("fun loadSpiderHighScore(): Int"))
        assertTrue(p.contains("fun saveSpiderHighScore(score: Int)"))
        val r = codeOnly(repo)
        assertTrue(r.contains("val spiderHighScore: State<Int>"))
        assertTrue(r.contains("fun recordSpiderScore(context: Context? = null, score: Int): Int"))
        assertTrue(r.contains("SpiderScoreOps.record(_spiderHighScore.value, score)"))
        assertTrue(r.contains("p.saveSpiderHighScore(next)"))
        // 기존 설정 인코딩은 하위 호환 (v1.5.0: 15필드)
        val a = codeOnly(appTarget)
        assertTrue(a.contains("const val FIELD_COUNT = 15"))
        assertFalse("SettingsCodec 에 최고 기록 필드를 얹지 않는다", a.contains("spiderHighScore"))
        val uiCode = codeOnly(ui)
        val settingsTab = uiCode.substring(uiCode.indexOf("private fun SettingsTab("), uiCode.indexOf("private fun ColorPickerModal("))
        assertTrue(settingsTab.contains("AppRepository.spiderHighScore.value"))
        assertTrue(settingsTab.contains("\"최고 기록: \${spiderHighScore}점\""))
        assertTrue(settingsTab.contains("checked = settings.spiderDragEnabled"))
    }

    // ── 추가 버그 수정: 뒤로가기 버튼으로 다이얼·캡슐 취소 ──

    @Test
    fun `dial view handles back key and predictive back to dismiss`() {
        val code = codeOnly(dial)
        assertTrue(code.contains("isFocusableInTouchMode = true"))
        assertTrue(code.contains("fun dismissDial(): Boolean"))
        val key = code.substring(code.indexOf("override fun dispatchKeyEvent("), code.indexOf("override fun onAttachedToWindow("))
        assertTrue(key.contains("if (event.keyCode == KeyEvent.KEYCODE_BACK)"))
        assertTrue("ACTION_UP 에서 닫는다", key.contains("if (event.action == KeyEvent.ACTION_UP) dismissDial()"))
        assertTrue("DOWN 은 소비만", key.contains("return true"))
        val attach = code.substring(code.indexOf("override fun onAttachedToWindow("), code.indexOf("override fun onDetachedFromWindow("))
        assertTrue(attach.contains("requestFocus()"))
        assertTrue(attach.contains("findOnBackInvokedDispatcher()"))
        assertTrue(attach.contains("OnBackInvokedCallback { dismissDial() }"))
        assertTrue(attach.contains("dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb)"))
        val detach = code.substring(code.indexOf("override fun onDetachedFromWindow("), code.indexOf("override fun onDraw("))
        assertTrue(detach.contains("unregisterOnBackInvokedCallback(cb)"))
    }

    @Test
    fun `dial and capsule overlay windows drop FLAG_NOT_FOCUSABLE so back reaches them`() {
        val code = codeOnly(service)
        val openDial = code.substring(code.indexOf("private fun openDial("), code.indexOf("private fun removeDialWindow("))
        assertFalse("다이얼 창은 FLAG_NOT_FOCUSABLE 없이 포커스를 받는다", openDial.contains("FLAG_NOT_FOCUSABLE"))
        assertTrue(openDial.contains("WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM"))
        assertTrue(openDial.contains("onDismiss = { closeDial() }"))
        val openCapsule = code.substring(code.indexOf("private fun openCapsule("), code.indexOf("private fun installCapsuleBackClose("))
        assertFalse("캡슐 창도 FLAG_NOT_FOCUSABLE 없음", openCapsule.contains("FLAG_NOT_FOCUSABLE"))
        assertTrue(openCapsule.contains("WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM"))
        assertTrue(openCapsule.contains("installCapsuleBackClose(root)"))
        val installer = code.substring(code.indexOf("private fun installCapsuleBackClose("), code.indexOf("private fun closeCapsule("))
        assertTrue(installer.contains("if (keyCode == KeyEvent.KEYCODE_BACK)"))
        assertTrue(installer.contains("if (event.action == KeyEvent.ACTION_UP) closeCapsule()"))
        assertTrue(installer.contains("OnBackInvokedCallback { closeCapsule() }"))
        assertTrue(installer.contains("root.requestFocus()"))
        val removeCapsule = code.substring(code.indexOf("private fun removeCapsuleWindow("), code.indexOf("private fun buildCapsuleRoot("))
        assertTrue(removeCapsule.contains("unregisterOnBackInvokedCallback(cb)"))
        // 평소 버블·메타볼 캔버스 창은 그대로 비포커스(다른 앱 키 입력을 가로채지 않는다)
        val addBubble = code.substring(code.indexOf("private fun addBubble("), code.indexOf("private fun addMetaballView("))
        assertTrue(addBubble.contains("FLAG_NOT_FOCUSABLE"))
        val metaball = code.substring(code.indexOf("private fun addMetaballView("), code.indexOf("private fun removeMetaballWindow("))
        assertTrue(metaball.contains("FLAG_NOT_FOCUSABLE"))
        assertTrue(metaball.contains("FLAG_NOT_TOUCHABLE"))
        // 버블 터치 타깃 창은 그대로
        assertEquals(true, code.contains("FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL"))
    }
}
