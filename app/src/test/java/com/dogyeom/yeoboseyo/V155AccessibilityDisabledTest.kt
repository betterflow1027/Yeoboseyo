package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.AppSettings
import com.dogyeom.yeoboseyo.core.AutoInputOps
import com.dogyeom.yeoboseyo.core.SettingsCodec
import com.dogyeom.yeoboseyo.core.TextInsertPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * 여보세요 v1.5.5 — 접근성(AccessibilityService) 완전 비활성화 회귀.
 *
 * Google Play 프로텍트 `기기 보호를 위해 앱 차단됨` 대응으로 v1.5.4 의 접근성 선언·권한·설정 UI 를 제거하면서
 * v1.5.4 의 다른 기능(하이브리드 타란툴라 · 실크 3가닥 · 다리 끝 꼼지락)과 설정 직렬화 호환은 그대로 유지한다.
 *
 *  ① 매니페스트·리소스에서 접근성 서비스 완전 제거(BIND_ACCESSIBILITY_SERVICE·AccessibilityService·xml·문자열)
 *  ② AutoInputOps.ACCESSIBILITY_ENABLED=false 로 자동 입력 분기 차단 · STT 완료 후 기존 다이얼/공유 fallback
 *  ③ 설정 UI 에 접근성 토글·상태 배지·권한 버튼·안내 8번 없음
 *  ④ 향후 재활성화를 위한 코드(YeoboseyoAccessibilityService.kt · AutoInput.kt)는 보존
 *  ⑤ v1.5.4 기능(하이브리드 타란툴라·꼼지락)과 SettingsCodec 16필드 호환 유지 · 버전 14/1.5.6
 */
class V155AccessibilityDisabledTest {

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

    private val manifest get() = source("src/main/AndroidManifest.xml")
    private val service get() = source("src/main/java/com/dogyeom/yeoboseyo/overlay/FloatingBubbleService.kt")
    private val ui get() = source("src/main/java/com/dogyeom/yeoboseyo/ui/YeoboseyoUi.kt")
    private val autoInput get() = source("src/main/java/com/dogyeom/yeoboseyo/core/AutoInput.kt")
    private val gradle get() = source("build.gradle.kts")

    // ── ① 매니페스트·리소스 ─────────────────────────────────────

    @Test
    fun `manifest has no accessibility service declaration or bind permission in v1_5_5`() {
        val m = manifest
        assertFalse("BIND_ACCESSIBILITY_SERVICE 권한이 남으면 안 된다", m.contains("BIND_ACCESSIBILITY_SERVICE"))
        assertFalse("AccessibilityService 선언이 남으면 안 된다", m.contains("YeoboseyoAccessibilityService"))
        assertFalse("AccessibilityService 인텐트 필터가 남으면 안 된다", m.contains("android.accessibilityservice.AccessibilityService"))
        assertFalse("accessibilityservice meta-data 가 남으면 안 된다", m.contains("android:name=\"android.accessibilityservice\""))
        assertFalse("accessibility_service_config 참조가 남으면 안 된다", m.contains("accessibility_service_config"))
        assertFalse("XML 설정 파일 자체가 삭제돼야 한다", locate("src/main/res/xml/accessibility_service_config.xml") != null)
        assertFalse("접근성 서비스 문자열이 남으면 안 된다", source("src/main/res/values/strings.xml").contains("accessibility_service"))

        // 기존에 필요한 선언은 그대로 유지된다
        assertTrue("마이크 권한 유지", m.contains("android.permission.RECORD_AUDIO"))
        assertTrue("오버레이 권한 유지", m.contains("android.permission.SYSTEM_ALERT_WINDOW"))
        assertTrue("플로팅 서비스 유지", m.contains(".overlay.FloatingBubbleService"))
        assertTrue("공유 결과 리시버 유지", m.contains(".overlay.ChooserResultReceiver"))
        assertTrue("런처 액티비티 유지", m.contains(".MainActivity"))
    }

    // ── ② 자동 입력 차단 · 다이얼 fallback ──────────────────────

    @Test
    fun `accessibility flag is off and canAutoInsert always returns false`() {
        assertFalse("v1.5.5: 접근성 비활성화 플래그", AutoInputOps.ACCESSIBILITY_ENABLED)
        for (enabled in listOf(true, false)) {
            for (active in listOf(true, false)) {
                for (focused in listOf(true, false)) {
                    assertFalse(
                        "enabled=$enabled active=$active focused=$focused → 항상 false",
                        AutoInputOps.canAutoInsert(enabled, active, focused)
                    )
                }
            }
        }
        // 플래그가 소스에서 상수 false 로 고정돼 있다
        val src = codeOnly(autoInput)
        assertTrue(src.contains("const val ACCESSIBILITY_ENABLED = false"))
        assertTrue(src.contains("ACCESSIBILITY_ENABLED && enabled && serviceActive && focusedEditable"))
    }

    @Test
    fun `stt completion gates auto insert behind the disabled flag and falls back to the dial flow`() {
        val s = codeOnly(service)
        assertTrue(
            "자동 입력 분기는 비활성화 플래그로 막힌다",
            s.contains("if (AutoInputOps.ACCESSIBILITY_ENABLED && s.autoPasteFocusedInput)")
        )
        // 분기 이후에는 항상 기존 전달 경로(다이얼/공유)로 간다
        val complete = s.substring(s.indexOf("private fun completeWith(raw: String)"), s.indexOf("private fun finishAutoInsert("))
        assertTrue(complete.contains("deliverRecognizedText(text, s)"))
        assertTrue(complete.contains("if (AutoInputOps.ACCESSIBILITY_ENABLED && s.autoPasteFocusedInput)"))

        // 기존 fallback 경로: 다이얼 모드 → 원형 다이얼 열기
        val deliver = s.substring(s.indexOf("private fun deliverRecognizedText("), s.indexOf("private fun showInsertedCapsule()"))
        assertTrue(deliver.contains("if (s.autoShareSheet)"))
        assertTrue(deliver.contains("if (s.shareUiMode == ShareUiMode.DIAL)"))
        assertTrue(deliver.contains("openDial(DialMode.AFTER_STT)"))
        assertTrue(deliver.contains("removeCapsuleWindow()"))
        // 기본 설정(다이얼 모드·자동 공유 시트 OFF)에서는 다이얼이 열린다
        val def = AppSettings()
        assertEquals(false, def.autoShareSheet)
        assertTrue("기본 공유 UI 는 다이얼", def.shareUiMode == com.dogyeom.yeoboseyo.core.ShareUiMode.DIAL)
    }

    // ── ③ 설정 UI ─────────────────────────────────────────────

    @Test
    fun `settings screen hides accessibility toggle badge permission button and guide step`() {
        val u = codeOnly(ui)
        assertFalse("UI 에 AutoInputOps 참조 없음", u.contains("AutoInputOps"))
        assertFalse("UI 에 YeoboseyoAccessibilityService 참조 없음", u.contains("YeoboseyoAccessibilityService"))
        assertTrue("설정 화면 유지", u.contains("private fun SettingsTab("))
        val settingsTab = u.substring(u.indexOf("private fun SettingsTab("), u.indexOf("private fun ColorPickerModal("))
        assertFalse("입력창 자동 입력 카드 없음", settingsTab.contains("선택된 입력창에 바로 넣기"))
        assertFalse("자동 입력 토글 없음", settingsTab.contains("autoPasteFocusedInput"))
        assertFalse("접근성 허용 버튼 없음", settingsTab.contains("접근성 허용하러 가기"))
        assertFalse("허용됨/권한 필요 배지 없음", settingsTab.contains("STATUS_GRANTED") || settingsTab.contains("STATUS_NEEDED"))
        assertFalse("안내 8번 문구 없음", u.contains("접근성을 허용하면"))
        assertFalse("안내에 접근성 언급 없음", u.contains("접근성"))
        // 기존 설정 카드는 그대로 있다
        assertTrue("테마 컬러 카드 유지", settingsTab.contains("테마 컬러"))
        assertTrue("공유 UI 방식 카드 유지", settingsTab.contains("공유 UI 방식"))
    }

    // ── ④ 코드 보존(향후 재활성화용) ────────────────────────────

    @Test
    fun `accessibility service source is preserved but not wired to the manifest`() {
        val src = codeOnly(source("src/main/java/com/dogyeom/yeoboseyo/overlay/YeoboseyoAccessibilityService.kt"))
        assertTrue("서비스 클래스 코드 보존", src.contains("class YeoboseyoAccessibilityService : AccessibilityService()"))
        assertTrue("삽입 로직 보존", src.contains("fun insertIntoFocusedInput(text: String): Boolean"))
        assertTrue("텍스트 합성 로직 보존", src.contains("AutoInputOps.composeInsert(existing, selStart, selEnd, text)"))
        // 순수 텍스트 합성 로직은 그대로 동작한다
        assertEquals(TextInsertPlan("가XYZ나다", 4), AutoInputOps.composeInsert("가나다", 1, 1, "XYZ"))
    }

    // ── ⑤ v1.5.4 기능 유지 · 설정 호환 · 버전 ──────────────────

    @Test
    fun `v1_5_4 visual features remain intact alongside the accessibility removal`() {
        val v = codeOnly(source("src/main/java/com/dogyeom/yeoboseyo/overlay/BubbleMetaballView.kt"))
        val s = codeOnly(service)
        // 하이브리드 타란툴라 3단 마스크
        assertTrue(v.contains("R.drawable.ic_tarantula_base_mask"))
        assertTrue(v.contains("R.drawable.ic_tarantula_accent_mask"))
        assertTrue(v.contains("R.drawable.ic_tarantula_overlay"))
        assertTrue(v.contains("PorterDuffColorFilter(colors.bodyArgb, PorterDuff.Mode.SRC_IN)"))
        assertTrue(v.contains("PorterDuffColorFilter(colors.accentArgb, PorterDuff.Mode.SRC_IN)"))
        assertTrue(locate("src/main/res/drawable-nodpi/ic_tarantula_base_mask.png") != null)
        assertTrue(locate("src/main/res/drawable-nodpi/ic_tarantula_accent_mask.png") != null)
        assertTrue(locate("src/main/res/drawable-nodpi/ic_tarantula_overlay.png") != null)
        // v1.5.6: 도킹 실크 3가닥은 제거 · 다리 끝 꼼지락은 유지
        assertFalse("도킹 실크 제거", v.contains("drawDockSilk") || v.contains("DockSilk"))
        assertTrue(v.contains("drawDockFidget(canvas, r, w, h, dropAlpha)"))
        assertTrue(s.contains("private val dockFidget = DockFidget()"))
        assertTrue(s.contains("dockFidget.scheduleNext()"))
        assertTrue(s.contains("dockFidget.beginPeek()"))
        // 코어 로직 파일 유지
        assertTrue(locate("src/main/java/com/dogyeom/yeoboseyo/core/HybridTint.kt") != null)
        assertFalse("DockSilk.kt 삭제", locate("src/main/java/com/dogyeom/yeoboseyo/core/DockSilk.kt") != null)
        assertTrue(locate("src/main/java/com/dogyeom/yeoboseyo/core/DockFidget.kt") != null)
    }

    @Test
    fun `settings codec keeps 16 field compatibility across the v1_5_4 upgrade`() {
        assertEquals(16, SettingsCodec.FIELD_COUNT)
        // v1.5.4 가 저장한 16필드 값(접근성 자동 입력 ON=1)을 v1.5.5 가 그대로 읽는다
        val v154 = SettingsCodec.decode("60|85|5|1|0|-1|-1|0|#1F2937|dial||1|1|redknee|0|1")
        assertEquals(AppSettings(), v154)
        assertTrue(v154.autoPasteFocusedInput)
        // v1.5.3 이하 15필드 저장값도 안전 복원
        val v153 = SettingsCodec.decode("70|50|7|0|1|12|340|1|#EAB308|capsule|#111827,#4F46E5|0|0|sapphire|1")
        assertEquals(70, v153.bubbleSizePct)
        assertEquals(50, v153.bubbleAlphaPct)
        assertEquals("#EAB308", v153.accentColorHex)
        assertTrue(v153.autoPasteFocusedInput)
        // 16필드 인코딩 길이 유지
        assertEquals(16, SettingsCodec.encode(AppSettings()).split('|').size)
        assertEquals(16, SettingsCodec.encode(AppSettings(autoPasteFocusedInput = false)).split('|').size)
    }

    @Test
    fun `version is 1 point 5 point 6 with version code 14`() {
        val g = gradle
        assertTrue(g.contains("versionCode = 14"))
        assertTrue(g.contains("versionName = \"1.5.6\""))
    }
}
