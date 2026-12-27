package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.AppSettings
import com.dogyeom.yeoboseyo.core.AppTarget
import com.dogyeom.yeoboseyo.core.BubbleGeometry
import com.dogyeom.yeoboseyo.core.ClipboardAction
import com.dogyeom.yeoboseyo.core.ClipboardSink
import com.dogyeom.yeoboseyo.core.HistoryCodec
import com.dogyeom.yeoboseyo.core.HistoryEntry
import com.dogyeom.yeoboseyo.core.HistoryOps
import com.dogyeom.yeoboseyo.core.MruOps
import com.dogyeom.yeoboseyo.core.RecognizerText
import com.dogyeom.yeoboseyo.core.SettingsCodec
import com.dogyeom.yeoboseyo.core.ShareChip
import com.dogyeom.yeoboseyo.core.ShareOutcome
import com.dogyeom.yeoboseyo.core.SharePlan
import com.dogyeom.yeoboseyo.core.SharePlanner
import com.dogyeom.yeoboseyo.core.ShareRowOps
import com.dogyeom.yeoboseyo.core.ShareText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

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
