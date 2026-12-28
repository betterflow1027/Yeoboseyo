package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.AppSettings
import com.dogyeom.yeoboseyo.core.AutoInputOps
import com.dogyeom.yeoboseyo.core.ColorMath
import com.dogyeom.yeoboseyo.core.DockFidget
import com.dogyeom.yeoboseyo.core.DockFidgetSpec
import com.dogyeom.yeoboseyo.core.DockSilk
import com.dogyeom.yeoboseyo.core.DockSilkSpec
import com.dogyeom.yeoboseyo.core.FidgetPose
import com.dogyeom.yeoboseyo.core.HybridTint
import com.dogyeom.yeoboseyo.core.HybridTintSpec
import com.dogyeom.yeoboseyo.core.Rgb
import com.dogyeom.yeoboseyo.core.SettingsCodec
import com.dogyeom.yeoboseyo.core.SpiderSkin
import com.dogyeom.yeoboseyo.core.TextInsertPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot

/**
 * 여보세요 v1.5.4 — 하이브리드 타란툴라 · 실크 가닥 · 다리 끝 꼼지락 · 접근성 자동 입력.
 *
 *  ① 3단 하이브리드 컬러 변환 — 무채색(차콜/검정/흰색) 폴백, 민트/핑크/레드/옐로우 딥 바디·원색 포인트 명도/채도
 *  ② 실크 가닥 3가닥 기하(α 0.22~0.35 · 0.8~1.0dp · 벽 바깥쪽으로) · 꼼지락 상태 머신(6~10초 · 0.9초 · 다리 1~2개)
 *  ③ SettingsCodec 16필드 하위 호환(autoPasteFocusedInput 기본 ON)
 *  ④ (v1.5.5) 접근성 서비스 비활성화 회귀 — 매니페스트·설정 UI 제거 · canAutoInsert 항상 false · 코드 보존 · 텍스트 삽입 위치 합성 로직
 *  ⑤ 3단 마스크 에셋(512×512 RGBA) · 뷰/서비스/UI 소스 계약
 */
class V154Test {

    // ── helpers ───────────────────────────────────────────────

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

    private val view get() = source("src/main/java/com/dogyeom/yeoboseyo/overlay/BubbleMetaballView.kt")
    private val service get() = source("src/main/java/com/dogyeom/yeoboseyo/overlay/FloatingBubbleService.kt")
    private val ui get() = source("src/main/java/com/dogyeom/yeoboseyo/ui/YeoboseyoUi.kt")
    private val manifest get() = source("src/main/AndroidManifest.xml")
    private val gradle get() = source("build.gradle.kts")

    private fun hsvOf(argb: Int): Triple<Float, Float, Float> {
        val hsv = ColorMath.rgbToHsv((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF)
        return Triple(hsv.h, hsv.s, hsv.v)
    }

    private fun hueDistance(a: Float, b: Float): Float {
        val d = abs(a - b) % 360f
        return minOf(d, 360f - d)
    }

    // ── ① 하이브리드 컬러 변환 ─────────────────────────────────

    @Test
    fun `achromatic bubble colors fall back to charcoal body and coral orange accent`() {
        for (hex in listOf("#1F2937", "#000000", "#FFFFFF", "#09090B", "#6B7280", "#F5F5F5", "#78716C")) {
            val c = HybridTint.colorsForHex(hex)
            assertTrue("$hex 는 무채색 폴백", c.achromaticFallback)
            assertEquals("$hex 바디는 기본 차콜", "#1F2937", c.bodyHex)
            assertEquals("$hex 포인트는 코랄 오렌지", HybridTintSpec.FALLBACK_ACCENT_HEX, c.accentHex)
        }
        assertTrue(HybridTint.isAchromatic(Rgb(31, 41, 55))) // 차콜 그레이 #1F2937
        assertTrue(HybridTint.isAchromatic(Rgb(0, 0, 0)))
        assertTrue(HybridTint.isAchromatic(Rgb(255, 255, 255)))
        // 잘못된 값도 안전하게 기본 차콜 폴백
        assertEquals("#1F2937", HybridTint.colorsForHex("nope").bodyHex)
        assertEquals("#1F2937", HybridTint.colorsForHex(null).bodyHex)
    }

    @Test
    fun `mint pink red yellow produce deep dark bodies and vivid bright accents`() {
        val samples = mapOf(
            "민트" to "#14B8A6",
            "핑크" to "#DB2777",
            "레드" to "#DC2626",
            "옐로우" to "#EAB308"
        )
        for ((name, hex) in samples) {
            val input = hsvOf(ColorMath.hexToArgb(hex)!!)
            val c = HybridTint.colorsForHex(hex)
            assertFalse("$name 는 유채색 — 폴백 아님", c.achromaticFallback)
            val body = hsvOf(c.bodyArgb)
            val accent = hsvOf(c.accentArgb)
            assertTrue("$name 바디 채도 ${body.second} ∈ 0.45..0.60", body.second in 0.445f..0.605f)
            assertTrue("$name 바디 명도 ${body.third} ∈ 0.18..0.26", body.third in 0.175f..0.265f)
            assertTrue("$name 포인트 채도 ${accent.second} ≥ 0.72", accent.second >= 0.715f)
            assertTrue("$name 포인트 명도 ${accent.third} ≥ 0.88", accent.third >= 0.875f)
            // 색상은 입력 색을 그대로 유지한다
            assertTrue("$name 바디 색상 유지", hueDistance(body.first, input.first) <= 3f)
            assertTrue("$name 포인트 색상 유지", hueDistance(accent.first, input.first) <= 3f)
            // 딥 바디는 입력보다 어둡고, 포인트는 더 쨍하다
            assertTrue("$name 바디는 딥하게", body.third < input.third)
            assertTrue("$name 포인트는 밝게", accent.third >= input.third - 0.01f)
        }
        // 민트·핑크·레드·옐로우 바디 색이 서로 다르다(실시간 변환)
        val bodies = samples.values.map { HybridTint.colorsForHex(it).bodyHex }.toSet()
        assertEquals(4, bodies.size)
    }

    @Test
    fun `dark and pastel chromatic colors still brighten the accent and stay in body range`() {
        // 어두운 네이비 — 포인트는 0.88 이상으로 밝아진다
        val navy = HybridTint.colorsForHex("#1E3A8A")
        assertFalse(navy.achromaticFallback)
        val navyAccent = hsvOf(navy.accentArgb)
        assertTrue(navyAccent.third >= 0.875f)
        assertTrue(navyAccent.second >= 0.715f)
        assertTrue(hsvOf(navy.bodyArgb).third in 0.175f..0.265f)

        // 파스텔 라벤더 — 바디는 딥 보라로, 포인트는 쨍한 보라로
        val lavender = HybridTint.colorsForHex("#A78BFA")
        assertFalse(lavender.achromaticFallback)
        val lb = hsvOf(lavender.bodyArgb)
        val la = hsvOf(lavender.accentArgb)
        assertTrue(lb.third in 0.175f..0.265f)
        assertTrue(la.second >= 0.715f && la.third >= 0.875f)
        assertTrue(lb.second >= 0.445f && lb.second <= 0.605f)

        // colorsForArgb 는 colorsForHex 와 같은 결과
        val fromHex = HybridTint.colorsForHex("#14B8A6")
        val fromArgb = HybridTint.colorsForArgb(ColorMath.hexToArgb("#14B8A6")!!)
        assertEquals(fromHex, fromArgb)
    }

    // ── ② 실크 가닥 · 꼼지락 상태 머신 ──────────────────────────

    @Test
    fun `dock silk has three faint strands within alpha and stroke ranges reaching past the wall contact`() {
        val strands = DockSilk.strands()
        assertEquals(DockSilkSpec.STRAND_COUNT, strands.size)
        assertEquals(3, strands.size)
        for (s in strands) {
            assertTrue("가닥 알파 ${s.alpha} ∈ 0.22..0.35", s.alpha in DockSilkSpec.ALPHA_MIN..DockSilkSpec.ALPHA_MAX)
            assertTrue("가닥 두께 ${s.strokeDp}dp ∈ 0.8..1.0", s.strokeDp in DockSilkSpec.STROKE_MIN_DP..DockSilkSpec.STROKE_MAX_DP)
            // 벽 바깥쪽(도킹 벽 접점 1.92R 보다 더 멀리)으로 뻗는다
            assertTrue("벽 접점 밖으로", abs(s.eyR) > DockSilkSpec.WALL_HALF_R + 0.1f)
            // 시작점은 물방울 위·아래(상·하 도킹은 좌·우) 어깨 쪽 — y 가 ∓1.0~1.2R
            assertTrue("어깨 시작 y", abs(s.syR) in 1.0f..1.25f)
            assertTrue("벽 안쪽 x", s.sxR > 0f && s.sxR < 1f)
        }
        // 위 2가닥 + 아래 1가닥(위·아래 모두 존재)
        assertTrue(strands.count { it.eyR < 0f } >= 1)
        assertTrue(strands.count { it.eyR > 0f } >= 1)
        // 로컬 프레임 베지어 좌표 — 끝점 x = 0(벽), 8개 좌표
        val r = 100f
        for (i in 0 until DockSilkSpec.STRAND_COUNT) {
            val pts = DockSilk.localPoints(i, r)
            assertEquals(8, pts.size)
            assertEquals(0f, pts[6], 0.0001f)
            assertEquals(strands[i].eyR * r, pts[7], 0.0001f)
            assertEquals(strands[i].sxR * r, pts[0], 0.0001f)
            assertEquals(strands[i].syR * r, pts[1], 0.0001f)
        }
        // 순수 기하 — 안드로이드 의존 없음
        val silkSrc = codeOnly(source("src/main/java/com/dogyeom/yeoboseyo/core/DockSilk.kt"))
        assertFalse(silkSrc.contains("android."))
    }

    @Test
    fun `dock fidget waits 6 to 10 seconds then peeks for 09 seconds with one or two leg tips`() {
        // 대기 간격은 6~10초 범위
        val f = DockFidget(seed = 42L)
        var minWait = Float.MAX_VALUE
        var maxWait = Float.MIN_VALUE
        repeat(200) {
            f.scheduleNext()
            assertTrue("대기 ${f.waitSec} ∈ 6..10", f.waitSec in DockFidgetSpec.MIN_INTERVAL_SEC..DockFidgetSpec.MAX_INTERVAL_SEC)
            minWait = minOf(minWait, f.waitSec)
            maxWait = maxOf(maxWait, f.waitSec)
        }
        assertTrue("랜덤 분포", maxWait - minWait > 0.5f)

        // 꼼지락 시작 — 다리 끝 0..7, 두 번째는 -1 또는 서로 다른 0..7
        val g = DockFidget(seed = 7L)
        var sawSingle = false
        var sawDouble = false
        repeat(100) {
            g.beginPeek()
            assertTrue(g.active)
            assertTrue(g.legA in 0 until DockFidgetSpec.LEG_COUNT)
            if (g.legB == -1) sawSingle = true else {
                assertTrue(g.legB in 0 until DockFidgetSpec.LEG_COUNT)
                assertNotEquals(g.legA, g.legB)
                sawDouble = true
            }
        }
        assertTrue("1개만 내미는 경우", sawSingle)
        assertTrue("2개 함께 내미는 경우", sawDouble)
    }

    @Test
    fun `dock fidget envelope rises and retracts over 09 seconds and cancels immediately`() {
        assertEquals(0f, DockFidget.Companion.envelope(0f), 0.0001f)
        assertEquals(1f, DockFidget.Companion.envelope(0.5f), 0.0001f)
        assertEquals(0f, DockFidget.Companion.envelope(1f), 0.001f)
        // 포락선은 가운데에서 최고 — 0.5 초과 구간은 내려간다
        assertTrue(DockFidget.Companion.envelope(0.25f) > 0f)
        assertTrue(DockFidget.Companion.envelope(0.35f) > DockFidget.Companion.envelope(0.8f))

        val d = DockFidget(seed = 11L)
        assertFalse(d.active)
        assertEquals(FidgetPose.INACTIVE, d.update(0.016f))
        d.beginPeek()
        var pose = d.update(DockFidgetSpec.DURATION_SEC * 0.5f)
        assertTrue(pose.active)
        assertTrue(pose.progress in 0.49f..0.51f)
        assertTrue("가운데에서 충분히 내민다", pose.extend > 0.5f)
        pose = d.update(DockFidgetSpec.DURATION_SEC * 0.55f)
        assertEquals("0.9초가 지나면 스스로 끝난다", FidgetPose.INACTIVE, pose)
        assertFalse(d.active)
        assertEquals(FidgetPose.INACTIVE, d.currentPose())

        // 탭·드래그·다이얼·산책 — 즉시 중단
        d.beginPeek()
        d.update(0.1f)
        assertTrue(d.active)
        d.cancel()
        assertFalse(d.active)
        assertEquals(FidgetPose.INACTIVE, d.currentPose())
        assertEquals(FidgetPose.INACTIVE, d.update(0.05f))

        // extend 는 0..1 로 클램프
        for (leg in 0 until DockFidgetSpec.LEG_COUNT) {
            for (p in 0..20) {
                val e = DockFidget.Companion.extendAt(p / 20f, leg)
                assertTrue(e in 0f..1f)
            }
        }
        // 순수 Kotlin — 안드로이드 의존 없음
        val src = codeOnly(source("src/main/java/com/dogyeom/yeoboseyo/core/DockFidget.kt"))
        assertFalse(src.contains("android."))
    }

    // ── ③ SettingsCodec 16필드 하위 호환 ────────────────────────

    @Test
    fun `settings codec has 16 fields with focused input auto paste on by default`() {
        assertEquals(16, SettingsCodec.FIELD_COUNT)
        val s = AppSettings()
        assertTrue("자동 입력 기본 ON", s.autoPasteFocusedInput)
        val fields = SettingsCodec.encode(s).split('|')
        assertEquals(16, fields.size)
        assertEquals("1", fields[15])
        assertEquals("1", fields[12]) // spiderDragEnabled 자리 유지
        assertEquals("redknee", fields[13]) // 저장 호환 spiderSkin 자리 유지
        assertEquals("0", fields[14]) // spiderIdleRoamEnabled 자리 유지

        val off = SettingsCodec.encode(AppSettings(autoPasteFocusedInput = false)).split('|')
        assertEquals(16, off.size)
        assertEquals("0", off[15])
        val decoded = SettingsCodec.decode(SettingsCodec.encode(AppSettings(autoPasteFocusedInput = false)))
        assertFalse(decoded.autoPasteFocusedInput)

        val full = AppSettings(
            bubbleSizePct = 75, bubbleAlphaPct = 60, recentCount = 4,
            historyEnabled = false, bubbleEnabled = true, bubbleX = 16, bubbleY = 820,
            autoShareSheet = true, accentColorHex = "#14B8A6",
            spiderDragEnabled = false, spiderSkin = SpiderSkin.SAPPHIRE,
            spiderIdleRoamEnabled = true, autoPasteFocusedInput = false
        )
        assertEquals(full, SettingsCodec.decode(SettingsCodec.encode(full)))
    }

    @Test
    fun `fifteen field v1_5_3 settings decode with auto paste on and legacy fields preserved`() {
        // v1.5.3 이 저장한 15필드 값 — 새 필드는 기본 ON 으로 안전 복원
        val raw = "60|85|5|1|0|-1|-1|0|#1F2937|dial||1|1|redknee|0"
        assertEquals(15, raw.split('|').size)
        val decoded = SettingsCodec.decode(raw)
        assertTrue(decoded.autoPasteFocusedInput)
        assertEquals(AppSettings(), decoded)

        val custom = SettingsCodec.decode("70|50|7|0|1|12|340|1|#EAB308|capsule|#111827,#4F46E5|0|0|sapphire|1")
        assertEquals("#EAB308", custom.accentColorHex)
        assertEquals(SpiderSkin.SAPPHIRE, custom.spiderSkin)
        assertTrue(custom.spiderIdleRoamEnabled)
        assertTrue(custom.autoPasteFocusedInput)

        // 13필드(v1.4.0)·7필드(1.0.0)도 그대로 안전
        assertTrue(SettingsCodec.decode("60|85|5|1|0|-1|-1|0|#1F2937|dial||1|1").autoPasteFocusedInput)
        assertTrue(SettingsCodec.decode("60|85|5|1|0|-1|-1").autoPasteFocusedInput)
        assertEquals(AppSettings(), SettingsCodec.decode(null))
        // 16번째 값이 이상해도 기본 ON 으로 안전
        assertTrue(SettingsCodec.decode("60|85|5|1|0|-1|-1|0|#1F2937|dial||1|1|redknee|0|NOPE").autoPasteFocusedInput)
        assertFalse(SettingsCodec.decode("60|85|5|1|0|-1|-1|0|#1F2937|dial||1|1|redknee|0|0").autoPasteFocusedInput)
    }

    // ── ④ 접근성 서비스 · 텍스트 삽입 합성 ─────────────────────

    @Test
    fun `insert composition respects existing text cursor and selection`() {
        // 빈 입력창
        assertEquals(TextInsertPlan("안녕하세요", 5), AutoInputOps.composeInsert("", -1, -1, "안녕하세요"))
        // 커서 위치에 끼워 넣기 — 뒤의 글자는 그대로 남는다
        assertEquals(TextInsertPlan("가XYZ나다", 4), AutoInputOps.composeInsert("가나다", 1, 1, "XYZ"))
        // 끝에 붙이기
        assertEquals(TextInsertPlan("가나다!", 4), AutoInputOps.composeInsert("가나다", 3, 3, "!"))
        // 선택 영역이 있으면 그 구간을 대체
        assertEquals(TextInsertPlan("가X라", 2), AutoInputOps.composeInsert("가나다라", 1, 3, "X"))
        // 뒤집힌 선택도 같은 결과
        assertEquals(TextInsertPlan("가X라", 2), AutoInputOps.composeInsert("가나다라", 3, 1, "X"))
        // 커서 정보 없음(-1) → 끝에 붙인다
        assertEquals(TextInsertPlan("hello world", 11), AutoInputOps.composeInsert("hello ", -1, -1, "world"))
        // 범위 밖 선택 값은 안전하게 보정
        val outOfRange = AutoInputOps.composeInsert("abc", 99, 99, "에러")
        assertEquals("abc에러", outOfRange.text)
        assertEquals(5, outOfRange.cursor)
        // 여러 줄 입력도 그대로(개행 유지)
        val multi = AutoInputOps.composeInsert("제목: ", 4, 4, "첫 줄\n둘째 줄")
        assertEquals("제목: 첫 줄\n둘째 줄", multi.text)
        assertEquals("제목: 첫 줄\n둘째 줄".length, multi.cursor)
    }

    @Test
    fun `auto insert is disabled in v1_5_5 and always falls back to the dial`() {
        // v1.5.5: Play 프로텍트 차단 대응으로 접근성 서비스를 비활성화 — 모든 조건이 참이어도 자동 입력하지 않는다
        assertFalse(AutoInputOps.ACCESSIBILITY_ENABLED)
        assertFalse("v1.5.5 비활성화 → 항상 다이얼 fallback", AutoInputOps.canAutoInsert(enabled = true, serviceActive = true, focusedEditable = true))
        assertFalse("설정 OFF", AutoInputOps.canAutoInsert(enabled = false, serviceActive = true, focusedEditable = true))
        assertFalse("권한 꺼짐 → 다이얼 fallback", AutoInputOps.canAutoInsert(enabled = true, serviceActive = false, focusedEditable = true))
        assertFalse("입력창 없음 → 다이얼 fallback", AutoInputOps.canAutoInsert(enabled = true, serviceActive = true, focusedEditable = false))
        assertEquals("입력창에 넣었어요 ✓", AutoInputOps.CONFIRM_TEXT)
        assertEquals("허용됨", AutoInputOps.STATUS_GRANTED)
        assertEquals("권한 필요", AutoInputOps.STATUS_NEEDED)
        assertEquals("접근성 허용하러 가기", AutoInputOps.PERMISSION_BUTTON_LABEL)
        assertEquals("선택된 입력창에 바로 넣기", AutoInputOps.SETTING_TITLE)
        assertTrue(AutoInputOps.SETTING_GUIDE.contains("카톡·문자·검색창"))
    }

    @Test
    fun `accessibility service is removed from manifest and xml config is deleted in v1_5_5`() {
        val m = manifest
        assertFalse("BIND_ACCESSIBILITY_SERVICE 권한 제거", m.contains("BIND_ACCESSIBILITY_SERVICE"))
        assertFalse("접근성 서비스 선언 제거", m.contains("android:name=\".overlay.YeoboseyoAccessibilityService\""))
        assertFalse("AccessibilityService 인텐트 필터 제거", m.contains("android.accessibilityservice.AccessibilityService"))
        assertFalse("accessibilityservice meta-data 제거", m.contains("android:name=\"android.accessibilityservice\""))
        assertFalse("접근성 설정 xml 참조 제거", m.contains("@xml/accessibility_service_config"))
        assertFalse("accessibility_service_config.xml 삭제", locate("src/main/res/xml/accessibility_service_config.xml") != null)
        assertFalse("접근성 문자열 제거", source("src/main/res/values/strings.xml").contains("accessibility_service"))
    }

    @Test
    fun `accessibility service inserts into focused editable input with set text and paste fallback`() {
        val src = codeOnly(source("src/main/java/com/dogyeom/yeoboseyo/overlay/YeoboseyoAccessibilityService.kt"))
        assertTrue(src.contains("class YeoboseyoAccessibilityService : AccessibilityService()"))
        assertTrue(src.contains("AccessibilityNodeInfo.FOCUS_INPUT"))
        assertTrue(src.contains("isEditable"))
        assertTrue(src.contains("fun hasFocusedEditableInput()"))
        assertTrue(src.contains("fun insertIntoFocusedInput(text: String): Boolean"))
        assertTrue(src.contains("AutoInputOps.composeInsert(existing, selStart, selEnd, text)"))
        assertTrue(src.contains("AccessibilityNodeInfo.ACTION_SET_TEXT"))
        assertTrue(src.contains("AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE"))
        assertTrue(src.contains("AccessibilityNodeInfo.ACTION_PASTE"))
        assertTrue(src.contains("fun isEnabledInSettings(context: Context): Boolean"))
        assertTrue(src.contains("Settings.ACTION_ACCESSIBILITY_SETTINGS"))

        // 서비스 흐름: v1.5.5 비활성화 플래그(false)가 자동 입력 분기를 막고 항상 다이얼/공유 fallback 으로 간다
        val s = codeOnly(service)
        assertTrue(s.contains("if (AutoInputOps.ACCESSIBILITY_ENABLED && s.autoPasteFocusedInput)"))
        // 코드는 향후 재활성화를 위해 보존된다
        assertTrue(s.contains("finishAutoInsert(acc, text)"))
        assertTrue(s.contains("AutoInputOps.canAutoInsert(true, true, acc.hasFocusedEditableInput())"))
        assertTrue(s.contains("acc.insertIntoFocusedInput(text)"))
        assertTrue(s.contains("showInsertedCapsule()"))
        assertTrue(s.contains("removeCapsuleWindow()"))
        assertTrue(s.contains("finishAutoInsert(acc, text)"))
        assertTrue(s.contains("deliverRecognizedText(text, AppRepository.settings.value)"))
        assertTrue(s.contains("private fun deliverRecognizedText(text: String, s: AppSettings)"))
        assertTrue(s.contains("openDial(DialMode.AFTER_STT)"))
        assertTrue(s.contains("AutoInputOps.CONFIRM_TEXT"))
        assertTrue(s.contains("AutoInputOps.CONFIRM_CAPSULE_MS"))
        // 확인 캡슐은 포커스를 가져가지 않는다(입력창·키보드 방해 금지)
        val confirm = s.substring(s.indexOf("private fun showInsertedCapsule()"))
        assertTrue(confirm.contains("WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE"))
        assertTrue(confirm.contains("WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE"))
    }

    @Test
    fun `settings screen has no auto paste switch badge or accessibility permission button in v1_5_5`() {
        val u = codeOnly(ui)
        val settingsTab = u.substring(u.indexOf("private fun SettingsTab("), u.indexOf("private fun ColorPickerModal("))
        assertFalse(settingsTab.contains("AutoInputOps.SETTING_TITLE"))
        assertFalse(settingsTab.contains("AutoInputOps.SETTING_GUIDE"))
        assertFalse(settingsTab.contains("AutoInputOps.STATUS_GRANTED"))
        assertFalse(settingsTab.contains("AutoInputOps.STATUS_NEEDED"))
        assertFalse(settingsTab.contains("AutoInputOps.PERMISSION_BUTTON_LABEL"))
        assertFalse(settingsTab.contains("checked = settings.autoPasteFocusedInput"))
        assertFalse(settingsTab.contains("it.copy(autoPasteFocusedInput = on)"))
        assertFalse(settingsTab.contains("YeoboseyoAccessibilityService.openAccessibilitySettings(context)"))
        assertFalse(u.contains("YeoboseyoAccessibilityService"))
        assertFalse("안내 8번(접근성 자동 입력) 문구 제거", u.contains("접근성을 허용하면"))
    }

    // ── ⑤ 3단 마스크 에셋 · 뷰 연결 계약 ───────────────────────

    @Test
    fun `three hybrid tarantula mask layers are bundled as 512 rgba nodpi assets`() {
        for (name in listOf("ic_tarantula_base_mask.png", "ic_tarantula_accent_mask.png", "ic_tarantula_overlay.png")) {
            val f = locate("src/main/res/drawable-nodpi/$name")
            assumeTrue("에셋 파일을 찾지 못해 건너뜀: $name", f != null)
            val bytes = f!!.readBytes()
            assertEquals("$name PNG", 0x89.toByte(), bytes[0])
            assertEquals('P'.code.toByte(), bytes[1])
            assertEquals('N'.code.toByte(), bytes[2])
            assertEquals('G'.code.toByte(), bytes[3])
            val w = ((bytes[16].toInt() and 0xFF) shl 24) or ((bytes[17].toInt() and 0xFF) shl 16) or
                ((bytes[18].toInt() and 0xFF) shl 8) or (bytes[19].toInt() and 0xFF)
            val h = ((bytes[20].toInt() and 0xFF) shl 24) or ((bytes[21].toInt() and 0xFF) shl 16) or
                ((bytes[22].toInt() and 0xFF) shl 8) or (bytes[23].toInt() and 0xFF)
            assertEquals("$name 512 width", 512, w)
            assertEquals("$name 512 height", 512, h)
            assertEquals("$name RGBA", 6, bytes[25].toInt())
        }
    }

    @Test
    fun `view composites hybrid layers draws dock silk and fidget legs behind the droplet`() {
        val v = codeOnly(view)
        // 3단 합성 — 바디·포인트 틴트, 오버레이는 무틴트
        assertTrue(v.contains("R.drawable.ic_tarantula_base_mask"))
        assertTrue(v.contains("R.drawable.ic_tarantula_accent_mask"))
        assertTrue(v.contains("R.drawable.ic_tarantula_overlay"))
        assertTrue(v.contains("PorterDuffColorFilter(colors.bodyArgb, PorterDuff.Mode.SRC_IN)"))
        assertTrue(v.contains("PorterDuffColorFilter(colors.accentArgb, PorterDuff.Mode.SRC_IN)"))
        // 캐시: bubbleColor 가 바뀔 때만 재합성
        assertTrue(v.contains("hybridSpiderColor == key"))
        assertTrue(v.contains("spiderBitmapFor(accentColor)"))
        // 메시 보행·눈 방향 그대로
        assertTrue(v.contains("SpiderGait.buildLegMesh("))
        assertTrue(v.contains("canvas.drawBitmapMesh("))
        assertTrue(v.contains("spiderRotationDeg + gaitTiltDeg"))
        // 실크 가닥 + 꼼지락 다리 끝 — 본체보다 먼저(뒤)에 그린다
        val body = v.substring(v.indexOf("private fun drawBody("), v.indexOf("private fun drawDockedDrop("))
        assertTrue(body.contains("drawDockSilk(canvas, r, w, h, dropAlpha)"))
        assertTrue(body.contains("drawDockFidget(canvas, r, w, h, dropAlpha)"))
        assertTrue(body.indexOf("drawDockSilk(") < body.indexOf("drawDockedDrop(canvas"))
        assertTrue(body.indexOf("drawDockFidget(") < body.indexOf("drawDockedDrop(canvas"))
        assertTrue(v.contains("DockSilk.localPoints(i, r)"))
        assertTrue(v.contains("fun setDockFidget(pose: FidgetPose)"))
        // 4방향 도킹 모두 실크·꼼지락 좌표 변환
        val silk = v.substring(v.indexOf("private fun drawDockSilk("), v.indexOf("private fun drawDockFidget("))
        for (edge in listOf("DockEdge.LEFT", "DockEdge.RIGHT", "DockEdge.TOP", "DockEdge.BOTTOM")) {
            assertTrue("실크 $edge 변환", silk.contains(edge))
        }
        // 서비스: 꼼지락은 저빈도 타이머(대기 중 프레임 루프 없음) + 탭/드래그/다이얼/산책 시 즉시 중단
        val s = codeOnly(service)
        assertTrue(s.contains("private val dockFidget = DockFidget()"))
        assertTrue(s.contains("dockFidget.scheduleNext()"))
        assertTrue(s.contains("startFidgetWait()"))
        assertTrue(s.contains("cancelDockFidget()"))
        assertTrue(s.contains("dockFidget.beginPeek()"))
        assertTrue(s.contains("metaballView?.setDockFidget("))
    }

    @Test
    fun `version is 1 point 5 point 5 with version code 13`() {
        val g = gradle
        assertTrue(g.contains("versionCode = 13"))
        assertTrue(g.contains("versionName = \"1.5.5\""))
    }
}
