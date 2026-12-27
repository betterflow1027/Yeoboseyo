package com.dogyeom.yeoboseyo

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * v1.2.0 코드 검증용 소스 계약 테스트.
 *
 * 에뮬레이터 없이도 다음 설계가 실제 코드에 들어갔는지 확인한다.
 *  - 인앱 모달(별도 Dialog 창 제거): BackHandler(뒤로 가기) · 스크림 탭 닫힘 · 완료 시 즉시 저장 · safeDrawing 안.
 *  - 메타볼 캔버스는 FLAG_NOT_TOUCHABLE 전체 화면 오버레이(터치 타깃은 기존 버블 창 그대로).
 *  - 5초 꾹 누르기 → MainActivity 설정 탭(tab 0)으로 실행(FLAG_ACTIVITY_NEW_TASK | SINGLE_TOP | CLEAR_TOP).
 *  - 설정 OFF 토글(longPressSettingsEnabled) 스위치.
 */
class V12SourceContractTest {

    private fun locate(rel: String): File? {
        val candidates = listOf(
            File(rel),
            File("app/$rel"),
            File("../app/$rel"),
            File("../$rel")
        )
        return candidates.firstOrNull { it.exists() }?.canonicalFile
    }

    private fun source(rel: String): String {
        val f = locate(rel)
        assumeTrue("소스 파일을 찾지 못해 건너뜀: $rel", f != null)
        return f!!.readText(Charsets.UTF_8)
    }

    private val ui get() = source("src/main/java/com/dogyeom/yeoboseyo/ui/YeoboseyoUi.kt")
    private val service get() = source("src/main/java/com/dogyeom/yeoboseyo/overlay/FloatingBubbleService.kt")
    private val activity get() = source("src/main/java/com/dogyeom/yeoboseyo/MainActivity.kt")

    /** 주석을 뺀 코드만 본다(주석에 옛 Dialog 이름이 남아 있어도 통과). */
    private fun codeOnly(src: String): String =
        src.replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("//[^\n]*"), "")

    @Test
    fun `no separate Dialog or AlertDialog windows remain in the main UI`() {
        val code = codeOnly(ui)
        assertFalse("Dialog( 창 호출이 남아 있으면 안 된다", Regex("\\bDialog\\s*\\(").containsMatchIn(code))
        assertFalse("AlertDialog( 호출이 남아 있으면 안 된다", Regex("\\bAlertDialog\\s*\\(").containsMatchIn(code))
        assertFalse("DialogProperties 사용이 남아 있으면 안 된다", code.contains("DialogProperties"))
        assertFalse("compose.ui.window.Dialog import 가 남아 있으면 안 된다", code.contains("androidx.compose.ui.window.Dialog"))
        assertFalse("material3.AlertDialog import 가 남아 있으면 안 된다", code.contains("androidx.compose.material3.AlertDialog"))
    }

    @Test
    fun `in app modal closes on back press and on scrim tap and respects safeDrawing`() {
        val code = codeOnly(ui)
        val scaffold = code.substring(code.indexOf("private fun InAppModalScaffold("), code.indexOf("private fun ModalCard("))
        assertTrue("BackHandler(onBack = onDismiss) 로 뒤로 가기를 닫아야 한다", scaffold.contains("BackHandler(onBack = onDismiss)"))
        assertTrue("스크림 탭으로 닫아야 한다", scaffold.contains("detectTapGestures { onDismiss() }"))
        assertTrue("safeDrawing 인셋 안에서 그려야 한다", scaffold.contains("windowInsetsPadding(WindowInsets.safeDrawing)"))
        // 카드 안의 탭은 스크림으로 넘어가지 않는다
        val card = code.substring(code.indexOf("private fun ModalCard("), code.indexOf("private fun ClearHistoryModal("))
        assertTrue(card.contains("detectTapGestures { }"))
        // 세 모달이 모두 인앱 스캐폴드를 쓴다
        val picker = code.substring(code.indexOf("private fun ColorPickerModal("), code.indexOf("private fun InAppModalScaffold("))
        assertTrue(picker.contains("InAppModalScaffold(onDismiss = onDismiss)"))
        val clear = code.substring(code.indexOf("private fun ClearHistoryModal("), code.indexOf("private fun PickerTab("))
        assertTrue(clear.contains("InAppModalScaffold(onDismiss = onDismiss)"))
        val share = code.substring(code.indexOf("private fun ShareTargetModal("), code.indexOf("private fun ShareDialogRow("))
        assertTrue(share.contains("InAppModalScaffold(onDismiss = onDismiss)"))
    }

    @Test
    fun `color picker done applies the confirmed hex immediately and cancel does not`() {
        val code = codeOnly(ui)
        // 완료 경로: ColorPickerOps.confirm(candidate, recent) → updateSettings(accentColorHex = confirmed.hex ...)
        assertTrue(code.contains("ColorPickerOps.confirm(candidate, settings.recentColorHexes)"))
        assertTrue(code.contains("accentColorHex = confirmed.hex, recentColorHexes = confirmed.recentColors"))
        val screen = code.substring(code.indexOf("fun YeoboseyoScreen("), code.indexOf("private fun SectionCard("))
        // onDismiss 는 색을 저장하지 않고 모달만 닫는다
        assertTrue(screen.contains("onDismiss = { showColorPicker = false }"))
        // 후보 → 완료 버튼
        val picker = code.substring(code.indexOf("private fun ColorPickerModal("), code.indexOf("private fun InAppModalScaffold("))
        assertTrue(picker.contains("onClick = { onConfirm(candidate) }"))
        assertTrue(picker.contains("onClick = onDismiss"))
        // #HEX · R/G/B 입력칸이 ColorPickerOps 를 거친다
        assertTrue(picker.contains("ColorPickerOps.cleanHexDraft(raw)"))
        assertTrue(picker.contains("ColorPickerOps.hexFromDraft(cleaned)"))
        assertTrue(picker.contains("ColorPickerOps.cleanChannelDraft(raw)"))
        assertTrue(picker.contains("ColorPickerOps.rgbCommit(rInput, gInput, bInput)"))
    }

    @Test
    fun `modals are rendered inside the activity root box and settings tab request switches to tab 0`() {
        val code = codeOnly(ui)
        val screen = code.substring(code.indexOf("fun YeoboseyoScreen("), code.indexOf("private fun SectionCard("))
        assertTrue(screen.contains("ColorPickerModal("))
        assertTrue(screen.contains("ClearHistoryModal("))
        assertTrue(screen.contains("ShareTargetModal("))
        assertTrue("설정 탭 요청 시 tab = 0 으로 전환", screen.contains("LaunchedEffect(settingsRequest)"))
        assertTrue(screen.contains("tab = 0"))
        // 기존 플로팅 버튼 스위치(맨 위)는 그대로
        assertTrue(screen.contains("\"플로팅 버튼\""))
        assertTrue(screen.contains("onCheckedChange = onToggleBubble"))
    }

    @Test
    fun `five second hold toggle exists in settings and is wired to the setting`() {
        val code = codeOnly(ui)
        val settingsTab = code.substring(code.indexOf("private fun SettingsTab("), code.indexOf("private fun ColorPickerModal("))
        assertTrue(settingsTab.contains("버블 5초 꾹 눌러 설정 열기"))
        assertTrue(settingsTab.contains("버블을 떼지 않고 5초 누르면 앱 설정이 열려요"))
        assertTrue(settingsTab.contains("checked = settings.longPressSettingsEnabled"))
        assertTrue(settingsTab.contains("it.copy(longPressSettingsEnabled = on)"))
    }

    @Test
    fun `metaball canvas is a full screen not touchable overlay while the touch target stays bubble sized`() {
        val code = codeOnly(service)
        val addMeta = code.substring(code.indexOf("private fun addMetaballView("), code.indexOf("private fun removeMetaballWindow("))
        assertTrue("메타볼 캔버스는 MATCH_PARENT 전체 화면", addMeta.contains("WindowManager.LayoutParams.MATCH_PARENT"))
        assertTrue("FLAG_NOT_TOUCHABLE 이어야 터치를 가로채지 않는다", addMeta.contains("WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE"))
        // 터치 타깃은 기존 버블 크기 그대로의 창
        val addBubble = code.substring(code.indexOf("private fun addBubble("), code.indexOf("private fun addMetaballView("))
        assertTrue(addBubble.contains("attachBubbleTouch(view, lp)"))
        assertTrue(addBubble.contains("addMetaballView()"))
        // 다이얼이 열리면 진행 링이 스크림에 가리지 않게 위로 올린다
        val openDial = code.substring(code.indexOf("private fun openDial("), code.indexOf("private fun removeDialWindow("))
        assertTrue(openDial.contains("raiseMetaballAboveDial()"))
        val removeDial = code.substring(code.indexOf("private fun removeDialWindow("), code.indexOf("private fun closeDial("))
        assertTrue(removeDial.contains("setDialOverlay(false)"))
    }

    @Test
    fun `five second trigger closes the dial vibrates and opens MainActivity settings tab`() {
        val code = codeOnly(service)
        val trigger = code.substring(code.indexOf("private fun triggerHoldSettings("), code.indexOf("private fun onBubbleLongPress("))
        assertTrue(trigger.contains("if (dialView != null) closeDial()"))
        assertTrue(trigger.contains("vibrateStrong()"))
        assertTrue(trigger.contains("Intent.FLAG_ACTIVITY_NEW_TASK"))
        assertTrue(trigger.contains("Intent.FLAG_ACTIVITY_SINGLE_TOP"))
        assertTrue(trigger.contains("Intent.FLAG_ACTIVITY_CLEAR_TOP"))
        assertTrue(trigger.contains("putExtra(MainActivity.EXTRA_OPEN_SETTINGS, true)"))
        // 다이얼(0.4초)과 5초 상태머신 공존: 길게 누르기 예약은 holdGesture.shouldOpenDial 을 확인한다
        val touch = code.substring(code.indexOf("private fun attachBubbleTouch("), code.indexOf("private fun dragMetaball("))
        assertTrue(touch.contains("holdGesture.shouldOpenDial(SystemClock.uptimeMillis())"))
        assertTrue(touch.contains("holdGesture.onMove("))
        assertTrue(touch.contains("holdGesture.shouldTrigger(now)"))
        assertTrue(touch.contains("triggerHoldSettings()"))
        // 드래그로 떼어내는 중에는 5초 타이머 취소
        assertTrue(touch.contains("stopHoldFeedback()"))
        // 설정 OFF 면 진행 링·타이머가 시작되지 않는다
        assertTrue(touch.contains("holdGesture.enabled = AppRepository.settings.value.longPressSettingsEnabled"))
        assertTrue(touch.contains("if (holdGesture.isHolding && holdGesture.enabled) main.postDelayed(holdTicker"))
    }

    @Test
    fun `drag bridge snaps off with haptic and squash on wall landing`() {
        val code = codeOnly(service)
        val drag = code.substring(code.indexOf("private fun dragMetaball("), code.indexOf("private fun ensureFrameLoop("))
        assertTrue(drag.contains("MetaballGeometry.shouldSnapOff(gap, r)"))
        assertTrue(drag.contains("vibrateSnap()"))
        assertTrue(drag.contains("squash.snapBack()"))
        assertTrue(drag.contains("MetaballGeometry.stretchProgress("))
        val snap = code.substring(code.indexOf("private fun startWallSnap("), code.indexOf("private fun finishWallSnap("))
        // v1.5.0: 던진 속도 벡터 방향 ray-to-edge 4방향 착지 — 직선 ease-out cubic 비행
        assertTrue(snap.contains("DockEdgeGeometry.predictLanding(bounds, cx, cy, vx, vy)"))
        assertTrue(snap.contains("squash.impact(flightImpactSpeed)"))
        assertTrue(snap.contains("vibrateLand()")) // v1.5.1: 착지 전용 가볍고 똑똑한 1틱
    }

    @Test
    fun `MainActivity handles the open settings intent in onCreate and onNewIntent`() {
        val code = codeOnly(activity)
        assertTrue(code.contains("const val EXTRA_OPEN_SETTINGS"))
        assertTrue(code.contains("override fun onNewIntent(intent: Intent)"))
        assertTrue(code.contains("consumeOpenSettings(intent)"))
        assertTrue(code.contains("settingsRequest += 1"))
        assertTrue(code.contains("settingsRequest = request"))
        assertTrue(code.contains("intent.removeExtra(EXTRA_OPEN_SETTINGS)"))
    }
}
