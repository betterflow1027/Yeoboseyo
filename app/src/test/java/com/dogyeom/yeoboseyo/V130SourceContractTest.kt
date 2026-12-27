package com.dogyeom.yeoboseyo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * v1.3.0 코드 계약 테스트 — 드래그 거미 웹 변신.
 * 에뮬레이터 없이도 새 설계가 실제 소스에 들어갔는지 확인한다.
 *  - 설정: spiderDragEnabled(기본 ON) · SettingsCodec 13필드 · 설정 스위치 문구
 *  - 에셋: ic_bubble_spider.png (drawable-nodpi, 512×512 원본 그대로)
 *  - 캔버스: 평소에는 거미·웹 없음 → 끌면 크로스페이드+스케일 변신, 웹 점점 진해짐(방사선+오목 나선+장력 quadratic),
 *            실크 라인, 회전(방향+±6° 흔들림), 착지 시 복귀
 *  - 서비스: 드래그 거리 진행도, 회전 low-pass, 프레임 루프, 착지 모핑 복귀·웹 페이드아웃, OFF 면 v1.2.1 그대로
 */
class V130SourceContractTest {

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
    private val view get() = source("src/main/java/com/dogyeom/yeoboseyo/overlay/BubbleMetaballView.kt")
    private val dial get() = source("src/main/java/com/dogyeom/yeoboseyo/overlay/RadialDialView.kt")
    private val service get() = source("src/main/java/com/dogyeom/yeoboseyo/overlay/FloatingBubbleService.kt")
    private val ui get() = source("src/main/java/com/dogyeom/yeoboseyo/ui/YeoboseyoUi.kt")
    private val gradle get() = source("build.gradle.kts")

    @Test
    fun `version is bumped past 1 point 3 point 0`() {
        val g = gradle
        val code = Regex("versionCode\\s*=\\s*(\\d+)").find(g)?.groupValues?.get(1)?.toIntOrNull()
        val name = Regex("versionName\\s*=\\s*\"([^\"]+)\"").find(g)?.groupValues?.get(1)
        assertTrue("versionCode 는 7 보다 커야 한다", code != null && code > 7)
        assertTrue("versionName 이 1.3.0 에서 올라가야 한다", name != null && name != "1.3.0")
    }

    @Test
    fun `settings has spider drag toggle default on and codec is 15 fields`() {
        val code = codeOnly(appTarget)
        assertTrue("spiderDragEnabled 기본 ON", code.contains("val spiderDragEnabled: Boolean = true"))
        assertTrue("SettingsCodec 16필드(v1.5.4)", code.contains("const val FIELD_COUNT = 16"))
        assertTrue("13번째 필드 인코딩", code.contains("if (v.spiderDragEnabled) 1 else 0"))
        assertTrue("12필드 이하 저장값은 기본 ON 복원", code.contains("p.getOrNull(12)?.toIntOrNull() ?: 1"))
    }

    @Test
    fun `settings tab shows the spider drag switch with the requested copy`() {
        val code = codeOnly(ui)
        val settingsTab = code.substring(code.indexOf("private fun SettingsTab("), code.indexOf("private fun ColorPickerModal("))
        assertTrue(settingsTab.contains("드래그 거미 웹 변신"))
        assertTrue(settingsTab.contains("테마 컬러로 물든 타란툴라로 변신해 거미줄을 타고 이동해요"))
        assertTrue(settingsTab.contains("checked = settings.spiderDragEnabled"))
        assertTrue(settingsTab.contains("it.copy(spiderDragEnabled = on)"))
        // 기존 5초 꾹 누르기 스위치도 그대로
        assertTrue(settingsTab.contains("checked = settings.longPressSettingsEnabled"))
    }

    @Test
    fun `spider transparent asset is bundled as drawable nodpi`() {
        val f = locate("src/main/res/drawable-nodpi/ic_bubble_spider.png")
        assumeTrue("에셋 파일을 찾지 못해 건너뜀", f != null)
        val bytes = f!!.readBytes()
        assertTrue("PNG 크기가 충분히 커야 한다(512×512 원본)", bytes.size > 50_000)
        // PNG 시그니처
        assertEquals(0x89.toByte(), bytes[0])
        assertEquals('P'.code.toByte(), bytes[1])
        assertEquals('N'.code.toByte(), bytes[2])
        assertEquals('G'.code.toByte(), bytes[3])
        // IHDR 너비·높이 = 512×512 (빅엔디언)
        val w = ((bytes[16].toInt() and 0xFF) shl 24) or ((bytes[17].toInt() and 0xFF) shl 16) or
            ((bytes[18].toInt() and 0xFF) shl 8) or (bytes[19].toInt() and 0xFF)
        val h = ((bytes[20].toInt() and 0xFF) shl 24) or ((bytes[21].toInt() and 0xFF) shl 16) or
            ((bytes[22].toInt() and 0xFF) shl 8) or (bytes[23].toInt() and 0xFF)
        assertEquals(512, w)
        assertEquals(512, h)
        // 컬러 타입 6 = RGBA (투명 배경)
        assertEquals(6, bytes[25].toInt())
        val v = codeOnly(view)
        assertTrue("v1.5.4 하이브리드 타란툴라 3단 마스크 drawable 참조", v.contains("R.drawable.ic_tarantula_base_mask") && v.contains("R.drawable.ic_tarantula_accent_mask") && v.contains("R.drawable.ic_tarantula_overlay"))
        assertTrue("원본 픽셀 그대로(밀도 스케일 없음)", v.contains("inScaled = false"))
    }

    @Test
    fun `idle state draws nothing extra while drag crossfades droplet into the spider`() {
        val code = codeOnly(view)
        assertTrue(code.contains("var spiderEnabled: Boolean = true"))
        assertTrue(code.contains("fun setSpiderEnabled("))
        assertTrue(code.contains("fun setSpider("))
        // 평소(진행도 0)에는 웹·거미를 그리지 않는다
        val onDraw = code.substring(code.indexOf("override fun onDraw("), code.indexOf("private fun drawBody("))
        assertTrue(onDraw.contains("if (spiderEnabled && webAlpha > 0.002f && webProgress > 0.001f) drawWeb(canvas, r, w)"))
        assertTrue("웹은 본체보다 먼저(뒤)에 그린다", onDraw.indexOf("drawWeb(canvas, r, w)") < onDraw.indexOf("drawBody(canvas, r, w, alpha)"))
        val body = code.substring(code.indexOf("private fun drawBody("), code.indexOf("private fun buildDockedPath("))
        // 크로스페이드 + 스케일: 물방울은 (1-morph), 거미는 morph
        assertTrue(body.contains("val morph = if (spiderEnabled) spiderMorph.coerceIn(0f, 1f) else 0f"))
        assertTrue(body.contains("val dropAlpha = alpha * (1f - morph)"))
        assertTrue(body.contains("val dropScale = 1f - DROP_MORPH_SHRINK * morph"))
        assertTrue(body.contains("if (spiderEnabled && morph > 0.01f)"))
        assertTrue(body.contains("drawSilk(canvas, morph, alpha)"))
        assertTrue(body.contains("drawSpider(canvas, r, morph, alpha)"))
        // OFF 면 진행도와 무관하게 거미·웹 없음
        assertTrue(code.contains("const val DROP_MORPH_SHRINK = 0.18f"))
        assertTrue(code.contains("const val SPIDER_START_SCALE = 0.55f"))
    }

    @Test
    fun `spider rotates toward drag direction with wobble and scales in`() {
        val code = codeOnly(view)
        assertTrue(code.contains("private fun drawSpider("))
        val drawSpider = code.substring(code.indexOf("private fun drawSpider("), code.indexOf("private fun drawWeb("))
        assertTrue(drawSpider.contains("canvas.rotate(spiderRotationDeg + gaitTiltDeg)"))
        assertTrue(drawSpider.contains("SpiderWebGeometry.SPIDER_SIZE_FACTOR"))
        // v1.5.3: 스케일은 뽑힘(0.55→0.92)·팝인(0.88→1.12→1.0) 계산값을 서비스에서 받고, 알파는 0.2→1.0
        assertTrue(drawSpider.contains("spiderScaleFactor"))
        assertTrue(drawSpider.contains("SpiderWebGeometry.pullOutAlpha(m)"))
        assertTrue(drawSpider.contains("SpiderWebGeometry.SPIDER_PIVOT_X"))
        assertTrue(drawSpider.contains("SpiderWebGeometry.SPIDER_PIVOT_Y"))
        // v1.5.3: PNG 한 장을 6×6 메시로 휘어 다리 8개가 실제로 교차 보행한다
        assertTrue(drawSpider.contains("SpiderGait.buildLegMesh("))
        assertTrue(drawSpider.contains("canvas.drawBitmapMesh("))
    }

    @Test
    fun `web uses radial strands concave rings quadratic tension and silk line`() {
        val code = codeOnly(view)
        val drawWeb = code.substring(code.indexOf("private fun drawWeb("), code.indexOf("private fun drawHoldRing("))
        // v1.4.0: 360° 균등 방사선 12가닥 + 오목한 나선 8겹 — 화면 끝까지 풀 🕸
        assertTrue(drawWeb.contains("SpiderWebGeometry.radialAngles360()"))
        assertTrue(drawWeb.contains("SpiderWebGeometry.ringFractions()"))
        assertTrue(drawWeb.contains("SpiderWebGeometry.webCenter(webAnchorX, webAnchorY, w, h)"))
        assertTrue(drawWeb.contains("SpiderWebGeometry.coverRadius(cx, cy, w, h)"))
        assertTrue(drawWeb.contains("SpiderWebGeometry.webRadiusAt(p, coverR)"))
        assertTrue(drawWeb.contains("SpiderWebGeometry.tensionControl(cx, cy, pt.x, pt.y, sx, sy, r)"))
        assertTrue("방사선 장력 quadratic", drawWeb.contains("webPath.quadTo(ctrlX[i], ctrlY[i], ex[i], ey[i])"))
        assertTrue("오목한 나선 quadratic", drawWeb.contains("webPath.quadTo("))
        assertTrue(drawWeb.contains("SpiderWebGeometry.RING_SAG"))
        // v1.5.0: 선 두께 2.0dp + 어두운 받침(1.2dp, α 0.68) 이중 톤
        assertTrue(code.contains("const val WEB_STROKE_DP = 2.0f"))
        assertTrue(code.contains("const val WEB_SHADOW_EXTRA_DP = 1.2f"))
        assertTrue(code.contains("const val SILK_STROKE_DP = 1.4f"))
        // v1.4.0 실크 라인: 날아가는 동안에만 — 앵커 → 거미 팽팽한 직선
        val silk = code.substring(code.indexOf("private fun drawSilk("), code.indexOf("private fun drawSpider("))
        assertTrue("비행 중에만 실크", silk.contains("if (!silkVisible) return"))
        assertTrue(silk.contains("silkPath.moveTo(silkAnchorX, silkAnchorY)"))
        assertTrue(silk.contains("silkPath.lineTo(sx, sy)"))
        // 어두운 받침 + 밝은 실선 두 번 그려 밝은/어두운 배경 모두에서 보인다
        assertTrue(drawWeb.contains("withAlpha(Color.BLACK"))
        assertTrue(drawWeb.contains("ColorMath.iconOnAccent(accentColor)"))
    }

    @Test
    fun `geometry formulas live in pure SpiderWebGeometry`() {
        val code = codeOnly(spider)
        assertTrue(code.contains("const val DRAG_SPAN_FACTOR = 2.0f")) // v1.5.3: 1.6 → 2.0
        assertTrue(code.contains("const val WEB_MAX_ALPHA = 0.96f"))
        assertTrue(code.contains("const val RADIAL_COUNT = 12"))
        assertTrue(code.contains("const val RING_COUNT = 8"))
        assertTrue(code.contains("const val WEB_FADE_SECONDS = 0.45f"))
        assertTrue(code.contains("fun dragProgress("))
        assertTrue(code.contains("fun webAlpha("))
        assertTrue(code.contains("fun webFade("))
        assertTrue(code.contains("fun morphBack("))
        assertTrue(code.contains("fun targetRotationDeg("))
        assertTrue(code.contains("fun smoothRotationDeg("))
        assertTrue(code.contains("fun radialAngles360("))
        assertTrue(code.contains("fun webCenter("))
        assertTrue(code.contains("fun coverRadius("))
        assertTrue(code.contains("fun webRadiusAt("))
        assertTrue(code.contains("fun intersection("))
        assertTrue(code.contains("fun silkVisible("))
        assertTrue(code.contains("fun ringFractions("))
        assertTrue(code.contains("fun tensionControl("))
        assertTrue(code.contains("Math.toDegrees(atan2("))
        assertTrue("v1.5.0 타란툴라 눈 방향 −90°", code.contains(".toFloat() - 90f"))
        assertFalse("안드로이드 의존 없는 순수 기하", code.contains("android."))
    }

    @Test
    fun `dial center bubble tap opens settings only on a fresh down up tap while dial is open`() {
        val d = codeOnly(dial)
        assertTrue(d.contains("private val onCenterTap: () -> Unit"))
        val touch = d.substring(d.indexOf("override fun onTouchEvent("), d.indexOf("override fun performClick("))
        // 다이얼이 열린 뒤의 새 DOWN 에서 중심 버블을 잡는다
        assertTrue(touch.contains("downOnCenter = true"))
        assertTrue(touch.indexOf("if (isOnCenter(x, y))") < touch.indexOf("else if (isOnClose(x, y))"))
        // UP 에서만 설정 열기 콜백 — DOWN/생성 시점에는 절대 부르지 않는다
        assertTrue(touch.contains("val center = downOnCenter && isOnCenter(x, y)"))
        assertTrue(touch.contains("center -> onCenterTap()"))
        assertTrue(touch.indexOf("center -> onCenterTap()") > touch.indexOf("MotionEvent.ACTION_UP ->"))
        assertFalse("DOWN 에서 바로 onCenterTap 호출 금지", touch.substring(0, touch.indexOf("MotionEvent.ACTION_UP ->")).contains("onCenterTap()"))
        // 중심 버블 밖으로 움직이면 취소
        assertTrue(touch.contains("if (!isOnCenter(x, y)) downOnCenter = false"))
        // 서비스: 다이얼 뷰에 연결하고, 설정 토글을 따르며, 닫고 MainActivity 설정 탭을 연다
        val s = codeOnly(service)
        assertTrue(s.contains("onCenterTap = { onDialCenterTap() }"))
        val centerTap = s.substring(s.indexOf("private fun onDialCenterTap("), s.indexOf("private fun applyAppearance("))
        assertTrue(centerTap.contains("AppRepository.settings.value.longPressSettingsEnabled"))
        assertTrue(centerTap.indexOf("closeDial()") < centerTap.indexOf("startActivity(intent)"))
        assertTrue(centerTap.contains("putExtra(MainActivity.EXTRA_OPEN_SETTINGS, true)"))
        assertTrue(centerTap.contains("if (!enabled) return"))
        // 설정 토글 문구가 새 동작을 안내한다
        val uiCode = codeOnly(ui)
        val settingsTab = uiCode.substring(uiCode.indexOf("private fun SettingsTab("), uiCode.indexOf("private fun ColorPickerModal("))
        assertTrue(settingsTab.contains("다이얼이 열린 상태에서 가운데 버블을 한 번 더 누르면 앱 설정이 바로 열려요"))
    }

    @Test
    fun `tapping the bubble again while listening finishes and opens the dial`() {
        val s = codeOnly(service)
        val tap = s.substring(s.indexOf("private fun onBubbleTap("), s.indexOf("private fun openCapsule("))
        assertTrue(tap.contains("CapsuleState.LISTENING -> finishListeningToDial()"))
        // 기존 1탭(대기) → STT, DONE/EMPTY → 다시 듣기 유지
        assertTrue(tap.contains("CapsuleState.HIDDEN -> openCapsule()"))
        assertTrue(tap.contains("CapsuleState.DONE, CapsuleState.EMPTY -> restartListening()"))
        val finish = s.substring(s.indexOf("private fun finishListeningToDial("), s.indexOf("private fun openCapsule("))
        // 인식된 텍스트(부분 결과 포함)가 있으면 완료와 같은 경로 — 히스토리 기록 후 설정된 공유 UI(기본 다이얼)
        assertTrue(finish.contains("val current = recognizerText.current().trim()"))
        assertTrue(finish.contains("if (current.isNotEmpty())"))
        assertTrue(finish.contains("completeWith(current)"))
        // 아직 아무 말도 못 들었으면 인식 취소 + 빈 부채꼴 다이얼
        assertTrue(finish.contains("stopRecognition(cancel = true)"))
        assertTrue(finish.contains("removeCapsuleWindow()"))
        assertTrue(finish.contains("state = CapsuleState.HIDDEN"))
        assertTrue(finish.contains("openDial(DialMode.PRESELECT)"))
    }

    @Test
    fun `dial labels no longer sit under every chip and only the highlighted item gets a name badge`() {
        val d = codeOnly(dial)
        val slots = d.substring(d.indexOf("private fun drawSlots("), d.indexOf("private fun drawSelectionBadge("))
        // 비선택 아이템 아래 라벨을 상시로 그리지 않는다(아이콘 아래 텍스트 침범 0)
        assertFalse("아이템 라벨을 슬롯 아래(labelY)에 그리면 겹침이 생긴다", slots.contains("labelY"))
        assertFalse(slots.contains("labelPaint"))
        assertFalse(slots.contains("canvas.drawText(entry.label, "))
        val badge = d.substring(d.indexOf("private fun drawSelectionBadge("), d.indexOf("private fun drawCenterBubble("))
        assertTrue(badge.contains("val index = highlighted"))
        assertTrue(badge.contains("if (index < 0) return"))
        assertTrue(badge.contains("entry.label"))
        assertTrue(badge.contains("RadialDialGeometry.selectionBadgeCenter("))
        assertTrue(badge.contains("canvas.drawRoundRect(rect"))
        // 배지는 라벨 겹침을 막기 위해 마지막에 맨 위에 그린다
        val draw = d.substring(d.indexOf("override fun onDraw("), d.indexOf("private fun drawGuideArcs("))
        assertTrue(draw.indexOf("drawSelectionBadge(canvas)") > draw.indexOf("drawSpeechBubble(canvas)"))
    }

    @Test
    fun `service drives drag progress rotation smoothing and landing fade out`() {
        val code = codeOnly(service)
        assertTrue(code.contains("private var spiderEnabled: Boolean = true"))
        assertTrue(code.contains("SpiderWebGeometry.dragProgress(dist, r)"))
        assertTrue(code.contains("SpiderWebGeometry.targetRotationDeg("))
        assertTrue(code.contains("SpiderWebGeometry.smoothRotationDeg(spiderRotDeg, spiderTargetRotDeg, dt)"))
        assertTrue("v1.5.0 아장아장 걷기", code.contains("SpiderGait.tiltDeg(") && code.contains("SpiderGait.advancePhase("))
        assertTrue(code.contains("SpiderWebGeometry.webAlpha(spiderProgress)"))
        assertTrue(code.contains("if (enabledForWeb && active) webBase * webFade else 0f"))
        assertTrue(code.contains("SpiderWebGeometry.morphBack(spiderLandElapsed)"))
        assertTrue(code.contains("SpiderWebGeometry.webFade(spiderLandElapsed)"))
        // 드래그 시작 기준점·가장자리 앵커 저장
        assertTrue(code.contains("dragStartCx = cx"))
        assertTrue(code.contains("val anchor = webAnchorForEdge(dockEdge, cx, cy, fw.toFloat(), fh.toFloat())")) // v1.5.1: 프레임 좌표계
        assertTrue(code.contains("updateSpiderDrag(cx, cy, r)"))
        // 착지 순간 모핑 복귀·웹 페이드아웃 시작
        assertTrue(code.contains("if (spiderInFlight && !spiderLanded)"))
        assertTrue(code.contains("spiderLanded = true"))
        // 프레임 루프가 거미·웹 동안 계속 돈다
        val ensure = code.substring(code.indexOf("private fun ensureFrameLoop("), code.indexOf("private fun stepFrame("))
        assertTrue(ensure.contains("!spiderAnimating"))
        val frame = code.substring(code.indexOf("private fun stepFrame("), code.indexOf("private fun startWallSnap("))
        assertTrue(frame.contains("stepSpider(dt)"))
        assertTrue(frame.contains("|| spiderAnimating"))
        assertTrue(code.contains("private val spiderAnimating: Boolean"))
        // 설정 OFF 면 v1.2.1 물방울 그대로 (진행도/웹 없음)
        assertTrue(code.contains("private fun updateSpiderDrag("))
        val update = code.substring(code.indexOf("private fun updateSpiderDrag("), code.indexOf("private fun syncSpiderState("))
        assertTrue(update.contains("if (!spiderEnabled) return"))
        val syncSetting = code.substring(code.indexOf("private fun syncSpiderSetting("), code.indexOf("private fun stepSpider("))
        assertTrue(syncSetting.contains("metaballView?.setSpiderEnabled(on)"))
        assertTrue(syncSetting.contains("if (!on && !roamActive && !roamFading) resetSpiderVisual()"))
        assertTrue(code.contains("syncSpiderSetting(s.spiderDragEnabled)"))
        assertTrue(code.contains("spiderEnabled = s.spiderDragEnabled"))
        // 기존 제스처·물리 유지
        assertTrue(code.contains("FLAG_NOT_TOUCHABLE"))
        assertTrue(code.contains("v.setDock(dockEdge, attachedToWall, bridgeStretch, filamentFillet)"))
        assertTrue(code.contains("metaballView?.setSpiderEnabled(on)"))
        assertTrue(code.contains("v.setSpiderEnabled(spiderEnabled || roamVisual)"))
        assertTrue(code.contains("anchorX = webAnchorX"))
        assertTrue(code.contains("anchorY = webAnchorY"))
    }
}
