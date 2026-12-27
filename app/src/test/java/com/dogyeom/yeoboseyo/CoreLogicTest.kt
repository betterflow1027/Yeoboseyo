package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.AppSettings
import com.dogyeom.yeoboseyo.core.AppTarget
import com.dogyeom.yeoboseyo.core.BubbleGeometry
import com.dogyeom.yeoboseyo.core.ClipboardAction
import com.dogyeom.yeoboseyo.core.ClipboardSink
import com.dogyeom.yeoboseyo.core.ColorHistoryOps
import com.dogyeom.yeoboseyo.core.ColorMath
import com.dogyeom.yeoboseyo.core.DialSide
import com.dogyeom.yeoboseyo.core.HistoryCodec
import com.dogyeom.yeoboseyo.core.HistoryEntry
import com.dogyeom.yeoboseyo.core.HistoryOps
import com.dogyeom.yeoboseyo.core.MruOps
import com.dogyeom.yeoboseyo.core.RadialDialGeometry
import com.dogyeom.yeoboseyo.core.RecognizerText
import com.dogyeom.yeoboseyo.core.SettingsCodec
import com.dogyeom.yeoboseyo.core.ShareChip
import com.dogyeom.yeoboseyo.core.ShareOutcome
import com.dogyeom.yeoboseyo.core.SharePlan
import com.dogyeom.yeoboseyo.core.SharePlanner
import com.dogyeom.yeoboseyo.core.ShareRowOps
import com.dogyeom.yeoboseyo.core.ShareText
import com.dogyeom.yeoboseyo.core.ShareUiMode
import com.dogyeom.yeoboseyo.core.YeoboseyoPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class MruOpsTest {

    private fun t(pkg: String, cls: String? = null) = AppTarget(pkg, cls)

    @Test
    fun `new app goes to first position`() {
        val list = MruOps.touch(listOf(t("com.a"), t("com.b")), t("com.c"), 5)
        assertEquals(listOf("com.c", "com.a", "com.b"), list.map { it.packageName })
    }

    @Test
    fun `existing app moves to first without duplicate`() {
        val start = listOf(t("com.a"), t("com.b"), t("com.c"))
        val list = MruOps.touch(start, t("com.c"), 5)
        assertEquals(listOf("com.c", "com.a", "com.b"), list.map { it.packageName })
        assertEquals(3, list.size)
    }

    @Test
    fun `same package with different activity counts as same app and replaces component`() {
        val start = listOf(t("com.kakao.talk", "com.kakao.talk.A"), t("com.a"))
        val list = MruOps.touch(start, t("com.kakao.talk", "com.kakao.talk.B"), 5)
        assertEquals(2, list.size)
        assertEquals("com.kakao.talk", list[0].packageName)
        assertEquals("com.kakao.talk.B", list[0].className)
    }

    @Test
    fun `list is trimmed to limit`() {
        val start = listOf(t("com.a"), t("com.b"), t("com.c"), t("com.d"), t("com.e"))
        val list = MruOps.touch(start, t("com.f"), 5)
        assertEquals(5, list.size)
        assertEquals("com.f", list[0].packageName)
        assertFalse(list.any { it.packageName == "com.e" })
    }

    @Test
    fun `limit is clamped to 1 through 10`() {
        assertEquals(1, MruOps.clampLimit(0))
        assertEquals(1, MruOps.clampLimit(-5))
        assertEquals(10, MruOps.clampLimit(11))
        assertEquals(10, MruOps.clampLimit(100))
        assertEquals(5, MruOps.clampLimit(5))
    }

    @Test
    fun `touch with out of range limit trims to clamped limit`() {
        val start = (1..12).map { t("com.app$it") }
        val list = MruOps.touch(start, t("com.new"), 99)
        assertEquals(10, list.size)
        assertEquals("com.new", list[0].packageName)
        val small = MruOps.touch(start, t("com.new"), 0)
        assertEquals(1, small.size)
    }

    @Test
    fun `visible applies the setting count without changing storage`() {
        val stored = (1..8).map { t("com.app$it") }
        assertEquals(5, MruOps.visible(stored, 5).size)
        assertEquals(1, MruOps.visible(stored, 1).size)
        assertEquals(8, MruOps.visible(stored, 10).size)
        assertEquals(8, stored.size)
    }

    @Test
    fun `reset returns empty list`() {
        assertTrue(MruOps.reset().isEmpty())
    }

    @Test
    fun `encode decode roundtrip keeps order and component`() {
        val original = listOf(t("com.kakao.talk", "com.kakao.talk.Main"), t("com.samsung.android.memo"))
        val decoded = MruOps.decode(MruOps.encode(original))
        assertEquals(original, decoded)
    }

    @Test
    fun `decode skips invalid lines and duplicates`() {
        val raw = "com.a\nnot_a_package\n\ncom.a/com.a.Main\ncom.b"
        val decoded = MruOps.decode(raw)
        assertEquals(listOf("com.a", "com.b"), decoded.map { it.packageName })
    }

    @Test
    fun `parse rejects blank or package without dot`() {
        assertNull(AppTarget.parse(null))
        assertNull(AppTarget.parse(""))
        assertNull(AppTarget.parse("abc"))
        assertNotNull(AppTarget.parse("com.x"))
        assertEquals("com.x.cls", AppTarget.parse("com.x/com.x.cls")?.className)
    }
}

class SettingsTest {

    @Test
    fun `defaults match the confirmed mockup`() {
        val s = AppSettings()
        assertEquals(60, s.bubbleSizePct)
        assertEquals(85, s.bubbleAlphaPct)
        assertEquals(5, s.recentCount)
        assertTrue(s.historyEnabled)
        assertFalse(s.bubbleEnabled)
    }

    @Test
    fun `sanitize clamps size opacity and count`() {
        val s = AppSettings(bubbleSizePct = 5, bubbleAlphaPct = 500, recentCount = 0).sanitized()
        assertEquals(40, s.bubbleSizePct)
        assertEquals(100, s.bubbleAlphaPct)
        assertEquals(1, s.recentCount)
        val s2 = AppSettings(bubbleSizePct = 999, bubbleAlphaPct = 1, recentCount = 99).sanitized()
        assertEquals(100, s2.bubbleSizePct)
        assertEquals(30, s2.bubbleAlphaPct)
        assertEquals(10, s2.recentCount)
    }

    @Test
    fun `codec roundtrip preserves every field`() {
        val s = AppSettings(75, 40, 8, historyEnabled = false, bubbleEnabled = true, bubbleX = 12, bubbleY = 340)
        assertEquals(s, SettingsCodec.decode(SettingsCodec.encode(s)))
    }

    @Test
    fun `decode null or broken returns defaults`() {
        assertEquals(AppSettings(), SettingsCodec.decode(null))
        assertEquals(AppSettings(), SettingsCodec.decode("garbage"))
        assertEquals(AppSettings(), SettingsCodec.decode("1|2"))
    }

    @Test
    fun `auto share sheet toggle is off by default`() {
        assertFalse(AppSettings().autoShareSheet)
        assertEquals(SettingsCodec.FIELD_COUNT, SettingsCodec.encode(AppSettings()).split('|').size)
    }

    @Test
    fun `codec roundtrip preserves auto share sheet on`() {
        val s = AppSettings(autoShareSheet = true)
        val decoded = SettingsCodec.decode(SettingsCodec.encode(s))
        assertTrue(decoded.autoShareSheet)
        assertEquals(s, decoded)
        // 다른 필드도 함께 보존된다
        val mixed = AppSettings(70, 50, 3, historyEnabled = false, bubbleEnabled = true, bubbleX = 7, bubbleY = 99, autoShareSheet = true)
        assertEquals(mixed, SettingsCodec.decode(SettingsCodec.encode(mixed)))
    }

    @Test
    fun `legacy seven field settings decode with auto share sheet off`() {
        // v1.0.0 이 저장한 7필드 값 (autoShareSheet 없음)
        val decoded = SettingsCodec.decode("60|85|5|1|0|-1|-1")
        assertEquals(AppSettings(), decoded)
        assertFalse(decoded.autoShareSheet)
        val legacyOn = SettingsCodec.decode("75|40|8|0|1|12|340")
        assertEquals(AppSettings(75, 40, 8, historyEnabled = false, bubbleEnabled = true, bubbleX = 12, bubbleY = 340), legacyOn)
        assertFalse(legacyOn.autoShareSheet)
    }

    @Test
    fun `v1_1_0 defaults are charcoal gray dial mode and empty recent colors`() {
        val s = AppSettings()
        assertEquals("#1F2937", s.accentColorHex)
        assertEquals(ShareUiMode.DIAL, s.shareUiMode)
        assertTrue(s.recentColorHexes.isEmpty())
        assertEquals(12, SettingsCodec.FIELD_COUNT)
        assertEquals(SettingsCodec.FIELD_COUNT, SettingsCodec.encode(s).split('|').size)
    }

    @Test
    fun `codec roundtrip preserves accent share mode and recent colors`() {
        val s = AppSettings(
            65, 70, 7,
            historyEnabled = false, bubbleEnabled = true, bubbleX = 3, bubbleY = 99,
            autoShareSheet = true,
            accentColorHex = "#EAB308",
            shareUiMode = ShareUiMode.CAPSULE,
            recentColorHexes = listOf("#DC2626", "#2563EB")
        )
        val decoded = SettingsCodec.decode(SettingsCodec.encode(s))
        assertEquals(s, decoded)
        assertEquals("#EAB308", decoded.accentColorHex)
        assertEquals(ShareUiMode.CAPSULE, decoded.shareUiMode)
        assertEquals(listOf("#DC2626", "#2563EB"), decoded.recentColorHexes)
    }

    @Test
    fun `legacy eight field v1_0_1 settings restore new fields to defaults`() {
        val legacy = SettingsCodec.decode("75|40|8|0|1|12|340|1")
        assertTrue(legacy.autoShareSheet)
        assertEquals(75, legacy.bubbleSizePct)
        assertEquals(40, legacy.bubbleAlphaPct)
        assertEquals(8, legacy.recentCount)
        assertFalse(legacy.historyEnabled)
        assertTrue(legacy.bubbleEnabled)
        assertEquals("#1F2937", legacy.accentColorHex)
        assertEquals(ShareUiMode.DIAL, legacy.shareUiMode)
        assertTrue(legacy.recentColorHexes.isEmpty())
    }

    @Test
    fun `invalid accent and mode tokens fall back safely`() {
        val d = SettingsCodec.decode("60|85|5|1|0|-1|-1|0|not-a-color|NOPE|#zzz,#4f46e5")
        assertEquals("#1F2937", d.accentColorHex)
        assertEquals(ShareUiMode.DIAL, d.shareUiMode)
        assertEquals(listOf("#4F46E5"), d.recentColorHexes)
        val lower = SettingsCodec.decode("60|85|5|1|0|-1|-1|0|#eab308|capsule|#111827")
        assertEquals("#EAB308", lower.accentColorHex)
        assertEquals(ShareUiMode.CAPSULE, lower.shareUiMode)
        assertEquals(listOf("#111827"), lower.recentColorHexes)
    }

    @Test
    fun `sanitize keeps at most five distinct valid recent colors`() {
        val s = AppSettings(
            accentColorHex = " eab308 ",
            recentColorHexes = listOf("#111111", "#111111", "zzz", "#222222", "#333333", "#444444", "#555555", "#666666")
        ).sanitized()
        assertEquals("#EAB308", s.accentColorHex)
        assertEquals(listOf("#111111", "#222222", "#333333", "#444444", "#555555"), s.recentColorHexes)
        assertEquals("#1F2937", AppSettings(accentColorHex = "nope").sanitized().accentColorHex)
    }
}

class HistoryTest {

    private fun entries(n: Int): List<HistoryEntry> =
        (1..n).map { HistoryEntry("id$it", "텍스트 $it", 1000L + it) }

    @Test
    fun `add puts newest first when enabled`() {
        val start = entries(2)
        val out = HistoryOps.add(start, "  새 메모  ", now = 5000L, enabled = true, id = "new")
        assertEquals(3, out.size)
        assertEquals(HistoryEntry("new", "새 메모", 5000L), out[0])
        assertEquals("id1", out[1].id)
    }

    @Test
    fun `add is ignored when auto record is off`() {
        val start = entries(2)
        val out = HistoryOps.add(start, "메모", now = 5000L, enabled = false, id = "new")
        assertSame(start, out)
    }

    @Test
    fun `add ignores blank text`() {
        val start = entries(2)
        assertSame(start, HistoryOps.add(start, "   ", now = 5000L, enabled = true, id = "new"))
        assertSame(start, HistoryOps.add(start, "", now = 5000L, enabled = true, id = "new"))
    }

    @Test
    fun `add keeps at most 500 entries and drops oldest`() {
        val start = entries(HistoryOps.MAX_ENTRIES)
        val out = HistoryOps.add(start, "최신", now = 9999L, enabled = true, id = "new")
        assertEquals(HistoryOps.MAX_ENTRIES, out.size)
        assertEquals("new", out.first().id)
        assertFalse(out.any { it.id == "id${HistoryOps.MAX_ENTRIES}" })
    }

    @Test
    fun `delete removes only matching id`() {
        val out = HistoryOps.delete(entries(3), "id2")
        assertEquals(listOf("id1", "id3"), out.map { it.id })
    }

    @Test
    fun `delete unknown id keeps list`() {
        val start = entries(2)
        assertEquals(start, HistoryOps.delete(start, "nope"))
    }

    @Test
    fun `clear empties history`() {
        assertTrue(HistoryOps.clear(entries(4)).isEmpty())
    }

    @Test
    fun `codec roundtrip keeps korean newlines and symbols`() {
        val original = listOf(
            HistoryEntry("a-1", "내일 오전 9시 회의 준비 | 메모", 1700000000000L),
            HistoryEntry("b-2", "첫 줄\n둘째 줄 🎙️", 1700000001000L)
        )
        assertEquals(original, HistoryCodec.decode(HistoryCodec.encode(original)))
    }

    @Test
    fun `codec decode skips broken lines`() {
        val raw = "id1|123|%%%notbase64\nbroken\nid2|456|${'$'}{}"
        val decoded = HistoryCodec.decode(raw)
        assertTrue(decoded.none { it.id == "id1" })
        assertTrue(HistoryCodec.decode(null).isEmpty())
        assertTrue(HistoryCodec.decode("").isEmpty())
    }
}

class BubbleGeometryTest {

    @Test
    fun `bubble snaps to left edge when on left half`() {
        val (x, _) = BubbleGeometry.snap(x = 20, y = 400, size = 100, screenW = 1000, screenH = 2000, edgeMargin = 10, topMargin = 50, bottomReserved = 100)
        assertEquals(10, x)
    }

    @Test
    fun `bubble snaps to right edge when on right half`() {
        val (x, _) = BubbleGeometry.snap(x = 700, y = 400, size = 100, screenW = 1000, screenH = 2000, edgeMargin = 10, topMargin = 50, bottomReserved = 100)
        assertEquals(1000 - 100 - 10, x)
    }

    @Test
    fun `snap uses even split at exact center`() {
        val (x, _) = BubbleGeometry.snap(x = 450, y = 400, size = 100, screenW = 1000, screenH = 2000, edgeMargin = 10, topMargin = 50, bottomReserved = 100)
        assertEquals(1000 - 100 - 10, x) // centerX=500 -> right
    }

    @Test
    fun `vertical position is clamped inside top and bottom bounds`() {
        val (_, top) = BubbleGeometry.snap(x = 10, y = -500, size = 100, screenW = 1000, screenH = 2000, edgeMargin = 10, topMargin = 50, bottomReserved = 100)
        assertEquals(50, top)
        val (_, bottom) = BubbleGeometry.snap(x = 10, y = 5000, size = 100, screenW = 1000, screenH = 2000, edgeMargin = 10, topMargin = 50, bottomReserved = 100)
        assertEquals(2000 - 100 - 100, bottom)
    }

    @Test
    fun `default position sits on right edge around 55 percent height`() {
        val (x, y) = BubbleGeometry.defaultPosition(size = 100, screenW = 1000, screenH = 2000, edgeMargin = 10, topMargin = 50, bottomReserved = 100)
        assertEquals(1000 - 100 - 10, x)
        assertEquals((2000 - 100) * 55 / 100, y)
    }
}

class ShareLogicTest {

    private fun t(pkg: String, cls: String? = null) = AppTarget(pkg, cls)

    @Test
    fun `recent target uses direct send plan`() {
        val plan = SharePlanner.planForRecent(t("com.kakao.talk", "com.kakao.talk.Main"))
        assertTrue(plan is SharePlan.Direct)
        assertEquals("com.kakao.talk", (plan as SharePlan.Direct).target.packageName)
    }

    @Test
    fun `others uses system sheet plan`() {
        assertEquals(SharePlan.SystemSheet, SharePlanner.planForOthers())
    }

    @Test
    fun `direct failure falls back to launching app when possible`() {
        assertEquals(ShareOutcome.APP_OPENED, SharePlanner.onDirectFailure(canLaunchPackage = true))
        assertEquals(SharePlanner.FALLBACK_TOAST, SharePlanner.toastFor(ShareOutcome.APP_OPENED))
    }

    @Test
    fun `direct failure without launch intent falls back to clipboard notice`() {
        assertEquals(ShareOutcome.CLIPBOARD_ONLY, SharePlanner.onDirectFailure(canLaunchPackage = false))
        assertEquals("클립보드에 복사돼 있으니 붙여넣어 주세요", SharePlanner.toastFor(ShareOutcome.CLIPBOARD_ONLY))
    }

    @Test
    fun `successful plans show no fallback toast`() {
        assertNull(SharePlanner.toastFor(ShareOutcome.SENT))
        assertNull(SharePlanner.toastFor(ShareOutcome.SHEET_OPENED))
    }

    @Test
    fun `share text is trimmed and subject is first line up to 30 chars`() {
        assertEquals("안녕", ShareText.normalize("  안녕  "))
        val longLine = "가".repeat(40)
        assertEquals(30, ShareText.subjectFor("$longLine\n둘째 줄").length)
        assertEquals("둘째 줄", ShareText.subjectFor("\n  둘째 줄"))
        assertEquals("여보세요 텍스트", ShareText.subjectFor("   "))
    }
}

class ClipboardActionTest {

    @Test
    fun `copy trims text and reports success`() {
        var seen: Pair<String, String>? = null
        val sink = object : ClipboardSink {
            override fun copy(label: String, text: String): Boolean {
                seen = label to text
                return true
            }
        }
        assertTrue(ClipboardAction.copy(sink, "  메모 내용  "))
        assertEquals("여보세요" to "메모 내용", seen)
    }

    @Test
    fun `empty text is not copied`() {
        var called = false
        val sink = object : ClipboardSink {
            override fun copy(label: String, text: String): Boolean {
                called = true
                return true
            }
        }
        assertFalse(ClipboardAction.copy(sink, "   "))
        assertFalse(called)
    }

    @Test
    fun `sink exception becomes false`() {
        val sink = object : ClipboardSink {
            override fun copy(label: String, text: String): Boolean = throw IllegalStateException("boom")
        }
        assertFalse(ClipboardAction.copy(sink, "내용"))
    }
}

class ShareRowOpsTest {

    private fun t(pkg: String, cls: String? = null) = AppTarget(pkg, cls)

    @Test
    fun `clipboard chip is always the first item`() {
        val chips = ShareRowOps.chips(listOf(t("com.a"), t("com.b")), limit = 5)
        assertEquals(ShareChip.Clipboard, chips.first())
        assertEquals("클립보드", ShareRowOps.CLIPBOARD_LABEL)
    }

    @Test
    fun `row is clipboard then recent apps in MRU order then others`() {
        val recent = listOf(t("com.kakao.talk"), t("com.samsung.android.memo"), t("com.b"))
        val chips = ShareRowOps.chips(recent, limit = 2)
        assertEquals(
            listOf(
                ShareChip.Clipboard,
                ShareChip.App(t("com.kakao.talk")),
                ShareChip.App(t("com.samsung.android.memo")),
                ShareChip.Others
            ),
            chips
        )
    }

    @Test
    fun `clipboard and others are not counted in the recent app limit`() {
        val recent = (1..10).map { t("com.app$it") }
        for (limit in 1..10) {
            val chips = ShareRowOps.chips(recent, limit)
            // 클립보드 1 + 최근 앱 limit + 기타 1
            assertEquals(limit + 2, chips.size)
            assertEquals(limit, chips.count { it is ShareChip.App })
            assertEquals(ShareChip.Clipboard, chips.first())
            assertEquals(ShareChip.Others, chips.last())
        }
    }

    @Test
    fun `empty recent list still shows clipboard first and others last`() {
        assertEquals(listOf(ShareChip.Clipboard, ShareChip.Others), ShareRowOps.chips(emptyList(), limit = 5))
    }

    @Test
    fun `out of range limit is clamped like MruOps`() {
        val recent = (1..12).map { t("com.app$it") }
        assertEquals(3, ShareRowOps.chips(recent, limit = 0).size)   // 클립보드 + 1 + 기타
        assertEquals(12, ShareRowOps.chips(recent, limit = 99).size) // 클립보드 + 10 + 기타
    }

    @Test
    fun `done status guides to app or clipboard without copy notice`() {
        assertEquals("보낼 앱이나 클립보드를 누르세요", ShareRowOps.DONE_STATUS)
        assertFalse(ShareRowOps.DONE_STATUS.contains("복사됨"))
    }
}

class RecognizerTextTest {

    @Test
    fun `final result wins over partial`() {
        val r = RecognizerText()
        r.onPartial("오늘")
        r.onPartial("오늘 회의")
        assertEquals("오늘 회의", r.current())
        assertEquals("오늘 회의 준비", r.onFinal(" 오늘 회의 준비 "))
    }

    @Test
    fun `empty final falls back to last partial`() {
        val r = RecognizerText()
        r.onPartial("내일 오전 아홉 시")
        assertEquals("내일 오전 아홉 시", r.onFinal(null))
        assertEquals("내일 오전 아홉 시", r.onFinal("   "))
    }

    @Test
    fun `blank partials are ignored`() {
        val r = RecognizerText()
        r.onPartial("먼저 들린 말")
        r.onPartial("   ")
        r.onPartial(null)
        assertEquals("먼저 들린 말", r.current())
    }

    @Test
    fun `reset clears partial`() {
        val r = RecognizerText()
        r.onPartial("지워질 말")
        r.reset()
        assertEquals("", r.current())
        assertEquals("", r.onFinal(null))
    }
}

class YeoboseyoPaletteTest {

    @Test
    fun `palette has exactly fifty colors numbered 1 to 50`() {
        assertEquals(50, YeoboseyoPalette.SIZE)
        assertEquals(50, YeoboseyoPalette.colors.size)
        assertEquals((1..50).toList(), YeoboseyoPalette.colors.map { it.number })
    }

    @Test
    fun `all numbers hex codes and names are unique`() {
        assertEquals(50, YeoboseyoPalette.colors.map { it.hex }.toSet().size)
        assertEquals(50, YeoboseyoPalette.colors.map { it.name }.toSet().size)
        assertEquals(50, YeoboseyoPalette.colors.map { it.number }.toSet().size)
    }

    @Test
    fun `all hex codes are valid uppercase six digit and stored normalized`() {
        val hexPattern = Regex("^#[0-9A-F]{6}$")
        for (c in YeoboseyoPalette.colors) {
            assertTrue("${c.number} ${c.name} ${c.hex}", hexPattern.matches(c.hex))
            assertEquals(c.hex, ColorMath.normalizeHex(c.hex))
            assertNotNull(ColorMath.hexToArgb(c.hex))
        }
    }

    @Test
    fun `default is number 42 charcoal gray 1F2937`() {
        val d = YeoboseyoPalette.default
        assertEquals(42, d.number)
        assertEquals("차콜 그레이", d.name)
        assertEquals("#1F2937", d.hex)
        assertEquals(d, YeoboseyoPalette.byNumber(42))
        assertEquals(d, YeoboseyoPalette.byHex("#1f2937"))
        assertEquals("차콜 그레이 · #1F2937", YeoboseyoPalette.labelFor("#1F2937"))
        assertEquals("차콜 그레이", YeoboseyoPalette.DEFAULT_NAME)
        assertEquals("#1F2937", YeoboseyoPalette.DEFAULT_HEX)
    }

    @Test
    fun `palette matches the confirmed 50 color list in order`() {
        val expected = listOf(
            "인디고 블루:#4F46E5", "로열 블루:#2563EB", "코발트:#1D4ED8", "스카이 블루:#0284C7", "시안 블루:#0EA5E9",
            "딥 네이비:#1E3A8A", "슬레이트 블루:#475569", "페리윙클:#6366F1", "아이스 블루:#38BDF8", "미드나잇:#0F172A",
            "바이올렛:#7C3AED", "일렉트릭 퍼플:#8B5CF6", "딥 퍼플:#5B21B6", "라벤더:#A78BFA", "푸시아:#C026D3",
            "마젠타:#DB2777", "로즈 핑크:#E11D48", "베리 레드:#BE123C", "블러시 핑크:#F43F5E", "플럼:#701A75",
            "크림슨:#DC2626", "버밀리온:#EA580C", "코랄 오렌지:#F97316", "텐저린:#FB923C", "살몬 코랄:#F87171",
            "테라코타:#C2410C", "브릭 레드:#991B1B", "앰버 골드:#D97706", "머스타드:#CA8A04", "허니 옐로우:#EAB308",
            "틸 블루:#0D9488", "딥 틸:#0F766E", "터쿼이즈:#06B6D4", "아쿠아 민트:#14B8A6", "에메랄드:#059669",
            "포레스트:#166534", "세이지 그린:#4D7C0F", "올리브:#65A30D", "제이드:#10B981", "다크 에메랄드:#065F46",
            "슬레이트 블랙:#111827", "차콜 그레이:#1F2937", "그래파이트:#374151", "스틸 그레이:#6B7280", "웜 타우프:#78716C",
            "에스프레소:#451A03", "모카 브라운:#78350F", "구리 브론즈:#B45309", "딥 버건디:#881337", "옵시디언:#09090B"
        )
        assertEquals(expected, YeoboseyoPalette.colors.map { "${it.name}:${it.hex}" })
    }

    @Test
    fun `custom hex outside palette is named custom`() {
        assertEquals("사용자 지정", YeoboseyoPalette.nameFor("#123456"))
        assertEquals("사용자 지정", YeoboseyoPalette.CUSTOM_NAME)
        assertEquals("사용자 지정 · #123456", YeoboseyoPalette.labelFor("#123456"))
        assertNull(YeoboseyoPalette.byHex("#123456"))
        assertNull(YeoboseyoPalette.byNumber(0))
        assertNull(YeoboseyoPalette.byNumber(51))
        assertEquals("차콜 그레이 · #1F2937", YeoboseyoPalette.labelFor("not-a-hex"))
    }

    @Test
    fun `color history keeps most recent five distinct colors`() {
        var list = ColorHistoryOps.touch(emptyList(), "#1F2937")
        list = ColorHistoryOps.touch(list, "#eab308")
        list = ColorHistoryOps.touch(list, "#2563EB")
        assertEquals(listOf("#2563EB", "#EAB308", "#1F2937"), list)
        // 이미 있던 색을 다시 고르면 맨 앞으로 이동하고 중복은 생기지 않는다
        list = ColorHistoryOps.touch(list, "#1F2937")
        assertEquals(listOf("#1F2937", "#2563EB", "#EAB308"), list)
        // 5개를 넘으면 가장 오래된 색이 밀려난다
        for (h in listOf("#111111", "#222222", "#333333", "#444444")) list = ColorHistoryOps.touch(list, h)
        assertEquals(5, list.size)
        assertEquals(listOf("#444444", "#333333", "#222222", "#111111", "#1F2937"), list)
        // 잘못된 값은 무시
        assertEquals(list, ColorHistoryOps.touch(list, "nope"))
    }

    @Test
    fun `palette number ink keeps at least 4 to 1 contrast on every swatch`() {
        // v1.1.1: 9sp 번호가 중간 밝기 스와치(4번 스카이 블루 등) 위에서 묻혀 보이지 않도록,
        // 50색 전부 흰색/진한 글자 중 WCAG 대비가 큰 쪽을 고른다.
        var worst = Float.MAX_VALUE
        var worstHex = ""
        for (c in YeoboseyoPalette.colors) {
            val ink = c.numberInk
            assertTrue(ink == ColorMath.WHITE || ink == ColorMath.TEXT_DARK)
            val ratio = ColorMath.contrastRatio(c.argb, ink)
            val best = maxOf(
                ColorMath.contrastRatio(c.argb, ColorMath.WHITE),
                ColorMath.contrastRatio(c.argb, ColorMath.TEXT_DARK)
            )
            assertEquals(best, ratio, 0.0001f)
            if (ratio < worst) {
                worst = ratio
                worstHex = c.hex
            }
        }
        assertTrue("worst $worstHex $worst", worst >= 4.2f)
        // 스크린샷에서 어둡게 묻혀 보이던 4번 스카이 블루는 진한 글자, 어두운 색은 흰 글자
        assertEquals(ColorMath.TEXT_DARK, YeoboseyoPalette.byNumber(4)!!.numberInk)
        assertEquals(ColorMath.WHITE, YeoboseyoPalette.byNumber(1)!!.numberInk)
        assertEquals(ColorMath.WHITE, YeoboseyoPalette.byNumber(42)!!.numberInk)
        assertEquals(ColorMath.TEXT_DARK, YeoboseyoPalette.byNumber(30)!!.numberInk)
    }
}

class ColorMathTest {

    @Test
    fun `normalize hex accepts six and three digit input and rejects junk`() {
        assertEquals("#1F2937", ColorMath.normalizeHex("#1f2937"))
        assertEquals("#1F2937", ColorMath.normalizeHex(" 1f2937 "))
        assertEquals("#AABBCC", ColorMath.normalizeHex("#abc"))
        assertEquals("#FFFFFF", ColorMath.normalizeHex("fff"))
        assertNull(ColorMath.normalizeHex(null))
        assertNull(ColorMath.normalizeHex(""))
        assertNull(ColorMath.normalizeHex("#12"))
        assertNull(ColorMath.normalizeHex("#12345G"))
        assertNull(ColorMath.normalizeHex("#1234567"))
        assertNull(ColorMath.normalizeHex("not-a-color"))
    }

    @Test
    fun `hex and rgb conversions roundtrip`() {
        assertEquals(ColorMath.rgbToArgb(31, 41, 55), ColorMath.hexToArgb("#1F2937"))
        assertEquals(com.dogyeom.yeoboseyo.core.Rgb(31, 41, 55), ColorMath.hexToRgb("#1F2937"))
        assertEquals("#1F2937", ColorMath.rgbToHex(31, 41, 55))
        assertEquals("#00FF00", ColorMath.rgbToHex(-5, 300, 0))
        assertNull(ColorMath.hexToRgb("zzz"))
        assertNull(ColorMath.hexToArgb("zzz"))
    }

    @Test
    fun `rgb to hsv matches known values`() {
        val charcoal = ColorMath.rgbToHsv(31, 41, 55)
        assertEquals(215f, charcoal.h, 0.01f)
        assertEquals(24f / 55f, charcoal.s, 0.001f)
        assertEquals(55f / 255f, charcoal.v, 0.001f)

        val red = ColorMath.rgbToHsv(255, 0, 0)
        assertEquals(0f, red.h, 0.01f)
        assertEquals(1f, red.s, 0.001f)
        assertEquals(1f, red.v, 0.001f)

        val white = ColorMath.rgbToHsv(255, 255, 255)
        assertEquals(0f, white.s, 0.001f)
        assertEquals(1f, white.v, 0.001f)

        val black = ColorMath.rgbToHsv(0, 0, 0)
        assertEquals(0f, black.s, 0.001f)
        assertEquals(0f, black.v, 0.001f)

        val green = ColorMath.rgbToHsv(0, 255, 0)
        assertEquals(120f, green.h, 0.01f)
        val blue = ColorMath.rgbToHsv(0, 0, 255)
        assertEquals(240f, blue.h, 0.01f)
        val cyan = ColorMath.rgbToHsv(0, 255, 255)
        assertEquals(180f, cyan.h, 0.01f)
        // 음수 각도 보정(빨강 계열)
        val magenta = ColorMath.rgbToHsv(255, 0, 128)
        assertEquals(329.88f, magenta.h, 0.1f)
    }

    @Test
    fun `hsv to rgb roundtrips for a spread of colors`() {
        val samples = listOf(
            "#000000", "#FFFFFF", "#FF0000", "#00FF00", "#0000FF", "#FFFF00",
            "#1F2937", "#EAB308", "#38BDF8", "#7C3AED", "#701A75", "#F87171",
            "#0D9488", "#CA8A04", "#881337", "#09090B"
        )
        for (hex in samples) {
            val rgb = ColorMath.hexToRgb(hex)!!
            val hsv = ColorMath.rgbToHsv(rgb.r, rgb.g, rgb.b)
            val back = ColorMath.hsvToRgb(hsv.h, hsv.s, hsv.v)
            assertEquals(hex, ColorMath.rgbToHex(back.r, back.g, back.b))
        }
    }

    @Test
    fun `hue wraps around 360 and saturation value are clamped`() {
        assertEquals(ColorMath.rgbToArgb(255, 0, 0), ColorMath.rgbToArgb(255, 0, 0))
        val at360 = ColorMath.hsvToRgb(360f, 1f, 1f)
        val at0 = ColorMath.hsvToRgb(0f, 1f, 1f)
        assertEquals(at0, at360)
        assertEquals(com.dogyeom.yeoboseyo.core.Rgb(255, 0, 0), at0)
        assertEquals(com.dogyeom.yeoboseyo.core.Rgb(255, 0, 0), ColorMath.hsvToRgb(-360f, 2f, 2f))
        assertEquals(com.dogyeom.yeoboseyo.core.Rgb(0, 0, 0), ColorMath.hsvToRgb(120f, -1f, -1f))
        val neg = ColorMath.hsvToRgb(-120f, 1f, 1f)
        assertEquals(com.dogyeom.yeoboseyo.core.Rgb(0, 0, 255), neg)
    }

    @Test
    fun `letters over accent switch between white and dark by luminance`() {
        assertEquals(ColorMath.WHITE, ColorMath.onAccent(ColorMath.hexToArgb("#1F2937")!!))
        assertEquals(ColorMath.WHITE, ColorMath.onAccent(ColorMath.hexToArgb("#0F172A")!!))
        assertEquals(ColorMath.TEXT_DARK, ColorMath.onAccent(ColorMath.hexToArgb("#EAB308")!!))
        assertEquals(ColorMath.TEXT_DARK, ColorMath.onAccent(ColorMath.hexToArgb("#FFFFFF")!!))
        assertFalse(ColorMath.isLight(ColorMath.hexToArgb("#1F2937")!!))
        assertTrue(ColorMath.isLight(ColorMath.hexToArgb("#38BDF8")!!))
        assertTrue(ColorMath.isLight(ColorMath.hexToArgb("#EAB308")!!))
        assertFalse(ColorMath.isLight(ColorMath.hexToArgb("#7C3AED")!!))
    }

    @Test
    fun `soft tint and ink keep contrast on light surfaces`() {
        val charcoal = ColorMath.hexToArgb("#1F2937")!!
        val soft = ColorMath.soft(charcoal)
        assertTrue(ColorMath.luminance(soft) > 0.7f)
        assertTrue(soft != charcoal)
        assertEquals(charcoal, ColorMath.ink(charcoal))

        val yellow = ColorMath.hexToArgb("#EAB308")!!
        assertTrue(ColorMath.luminance(ColorMath.ink(yellow)) < ColorMath.luminance(yellow))
    }

    @Test
    fun `on dark variant brightens dark accent until readable on the capsule`() {
        val charcoal = ColorMath.hexToArgb("#1F2937")!!
        val onDark = ColorMath.onDark(charcoal)
        assertTrue(ColorMath.luminance(onDark) >= 0.45f)
        assertTrue(ColorMath.luminance(onDark) > ColorMath.luminance(charcoal))
        val yellow = ColorMath.hexToArgb("#EAB308")!!
        assertEquals(yellow, ColorMath.onDark(yellow))
        assertEquals(ColorMath.WHITE, ColorMath.onDark(ColorMath.WHITE))
    }

    @Test
    fun `contrast ratio and ink pick the more readable of white and dark`() {
        assertEquals(21f, ColorMath.contrastRatio(ColorMath.BLACK, ColorMath.WHITE), 0.01f)
        assertEquals(1f, ColorMath.contrastRatio(ColorMath.WHITE, ColorMath.WHITE), 0.0001f)
        assertEquals(ColorMath.WHITE, ColorMath.contrastInk(ColorMath.hexToArgb("#1F2937")!!))
        assertEquals(ColorMath.TEXT_DARK, ColorMath.contrastInk(ColorMath.hexToArgb("#EAB308")!!))
        // 중간 밝기(#0284C7)는 진한 글자(4.33:1)가 흰 글자(4.10:1)보다 조금 더 높다
        val sky = ColorMath.hexToArgb("#0284C7")!!
        assertEquals(ColorMath.TEXT_DARK, ColorMath.contrastInk(sky))
        assertEquals(ColorMath.WHITE, ColorMath.contrastInk(ColorMath.hexToArgb("#6366F1")!!))
        // 대비비는 대칭이고 4:1 이상
        val white = ColorMath.WHITE
        assertEquals(ColorMath.contrastRatio(sky, white), ColorMath.contrastRatio(white, sky), 0.0001f)
        assertTrue(ColorMath.contrastRatio(sky, white) >= 4f)
    }
}

class RadialDialGeometryTest {

    private val density = 3f
    private val screenW = 1080f
    private val screenH = 2340f

    private fun layout(
        count: Int,
        cx: Float = 1000f,
        cy: Float = 1100f,
        sw: Float = screenW,
        sh: Float = screenH
    ) = RadialDialGeometry.layout(
        itemCount = count,
        bubbleCenterX = cx,
        bubbleCenterY = cy,
        bubbleRadiusPx = 50f,
        screenW = sw,
        screenH = sh,
        density = density
    )

    @Test
    fun `dial opens left on right half and right on left half`() {
        assertEquals(DialSide.LEFT, RadialDialGeometry.sideFor(1000f, 1080f))
        assertEquals(DialSide.RIGHT, RadialDialGeometry.sideFor(80f, 1080f))
        assertEquals(DialSide.LEFT, RadialDialGeometry.sideFor(540f, 1080f)) // 정확히 절반도 오른쪽 취급

        val left = layout(5, cx = 1000f)
        assertEquals(DialSide.LEFT, left.side)
        assertTrue(left.slots.all { it.x <= left.centerX + 0.01f })
        assertTrue(left.slots.any { it.x < left.centerX - 100f })

        val right = layout(5, cx = 80f)
        assertEquals(DialSide.RIGHT, right.side)
        assertTrue(right.slots.all { it.x >= right.centerX - 0.01f })
        assertTrue(right.slots.any { it.x > right.centerX + 100f })
    }

    @Test
    fun `base radius stays compact at 88 to 96 dp and sweep at 120 to 140 degrees`() {
        assertTrue(RadialDialGeometry.BASE_RADIUS_DP in 88f..96f)
        assertTrue(RadialDialGeometry.MIN_RADIUS_DP in 88f..96f)
        assertTrue(RadialDialGeometry.MAX_RADIUS_DP in 88f..96f)
        for (n in 2..6) {
            val l = layout(n)
            assertFalse("n=$n", l.twoRing)
            assertTrue("n=$n sweep=${l.sweepDeg}", l.sweepDeg in 120f..140f)
            assertTrue(l.slots.all { it.radiusDp in 88f..96f })
            assertEquals(RadialDialGeometry.BASE_RADIUS_DP, l.slots.first().radiusDp)
            // 엄지 반경만큼만 떨어져 있다(px 기준 88~96dp)
            val distDp = kotlin.math.hypot(
                l.slots.first().x - l.centerX,
                l.slots.first().y - l.centerY
            ) / density
            assertTrue("dist=$distDp", distDp <= 96.01f)
        }
    }

    @Test
    fun `slots run from the top end (clipboard) to the bottom end (others)`() {
        for (n in 2..12) {
            val l = layout(n, cx = if (n % 2 == 0) 1000f else 80f)
            assertEquals(n, l.slots.size)
            assertEquals(listOf(0, 1, n - 1), listOf(l.slots.first().index, l.slots[1].index, l.slots.last().index))
            val angles = l.slots.map { it.angleDeg }
            if (l.side == DialSide.LEFT) {
                for (i in 1 until angles.size) assertTrue("n=$n", angles[i] < angles[i - 1])
            } else {
                for (i in 1 until angles.size) assertTrue("n=$n", angles[i] > angles[i - 1])
            }
            val firstSin = sin(Math.toRadians(angles.first().toDouble()))
            val lastSin = sin(Math.toRadians(angles.last().toDouble()))
            assertTrue("n=$n first=$firstSin last=$lastSin", firstSin < lastSin)
        }
    }

    @Test
    fun `seven or more items switch to two rings without overlapping`() {
        for (n in 2..6) assertFalse("n=$n", layout(n).twoRing)
        for (n in 7..12) {
            val l = layout(n)
            assertTrue("n=$n", l.twoRing)
            assertTrue("n=$n sweep=${l.sweepDeg}", l.sweepDeg in 120f..140f)
            val itemDp = l.itemRadiusPx * 2f / density
            assertTrue("n=$n item=$itemDp", itemDp <= RadialDialGeometry.ITEM_DIAMETER_DP + 0.01f)
            val minDist = RadialDialGeometry.minCenterDistanceDp(l, density)
            assertTrue("n=$n min=$minDist item=$itemDp", minDist >= itemDp)
            // 두 반경(안쪽/바깥쪽)을 모두 쓴다
            assertEquals(2, l.slots.map { it.ring }.toSet().size)
            assertEquals(RadialDialGeometry.BASE_RADIUS_DP, l.slots.first { it.ring == 0 }.radiusDp)
            assertEquals(RadialDialGeometry.OUTER_RING_RADIUS_DP, l.slots.first { it.ring == 1 }.radiusDp)
        }
    }

    @Test
    fun `all slots stay inside the screen bounds even when clamped`() {
        val topReserved = RadialDialGeometry.TOP_MARGIN_DP * density
        val bottomReserved = RadialDialGeometry.BOTTOM_RESERVED_DP * density
        // 위쪽 끝에 붙은 버블
        val top = layout(12, cx = screenW - 40f, cy = 120f)
        for (s in top.slots) {
            assertTrue("x=${s.x}", s.x >= top.itemRadiusPx - 0.01f && s.x <= screenW - top.itemRadiusPx + 0.01f)
            assertTrue("top y=${s.y}", s.y >= top.itemRadiusPx + topReserved - 0.01f)
            assertTrue("top y=${s.y}", s.y <= screenH - top.itemRadiusPx - bottomReserved + 0.01f)
        }
        // 아래쪽 끝에 붙은 버블(왼쪽)
        val bottom = layout(12, cx = 40f, cy = screenH - 120f)
        for (s in bottom.slots) {
            assertTrue("x=${s.x}", s.x >= bottom.itemRadiusPx - 0.01f && s.x <= screenW - bottom.itemRadiusPx + 0.01f)
            assertTrue("bottom y=${s.y}", s.y >= bottom.itemRadiusPx + topReserved - 0.01f)
            assertTrue("bottom y=${s.y}", s.y <= screenH - bottom.itemRadiusPx - bottomReserved + 0.01f)
        }
        // 아주 좁은 화면(한 항목, 왼쪽으로 갈 공간이 모자라 가장자리에 붙는 경우)
        val narrow = layout(1, cx = 390f, cy = 800f, sw = 400f, sh = 800f)
        for (s in narrow.slots) {
            assertTrue("x=${s.x}", s.x >= narrow.itemRadiusPx - 0.01f && s.x <= 400f - narrow.itemRadiusPx + 0.01f)
            assertTrue("y=${s.y}", s.y >= narrow.itemRadiusPx + topReserved - 0.01f && s.y <= 800f - narrow.itemRadiusPx - bottomReserved + 0.01f)
        }
    }

    @Test
    fun `hit test picks the nearest slot and rejects empty spots`() {
        val l = layout(6)
        for (s in l.slots) assertEquals(s.index, RadialDialGeometry.hitTest(l, s.x, s.y))
        val s2 = l.slots[2]
        assertEquals(2, RadialDialGeometry.hitTest(l, s2.x + l.itemRadiusPx - 1f, s2.y))
        assertEquals(-1, RadialDialGeometry.hitTest(l, l.centerX, l.centerY))
        assertEquals(-1, RadialDialGeometry.hitTest(l, 4f, 4f))
        assertEquals(-1, RadialDialGeometry.hitTest(l, screenW - 4f, screenH - 4f))
    }

    @Test
    fun `outside detection marks far empty areas but not the dial or center`() {
        val l = layout(6)
        assertTrue(RadialDialGeometry.isOutside(l, 5f, 5f))
        assertTrue(RadialDialGeometry.isOutside(l, screenW - 5f, screenH - 5f))
        assertTrue(RadialDialGeometry.isOutside(l, 5f, l.centerY))
        assertFalse(RadialDialGeometry.isOutside(l, l.centerX, l.centerY))
        for (s in l.slots) assertFalse(RadialDialGeometry.isOutside(l, s.x, s.y))
    }

    @Test
    fun `item count is bounded to twelve and empty needs no slots`() {
        assertEquals(12, layout(20).slots.size)
        assertEquals(0, layout(0).slots.size)
        assertTrue(layout(0).slots.isEmpty())
    }
}
