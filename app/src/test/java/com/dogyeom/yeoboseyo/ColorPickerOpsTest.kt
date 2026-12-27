package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.AppSettings
import com.dogyeom.yeoboseyo.core.ColorHistoryOps
import com.dogyeom.yeoboseyo.core.ColorMath
import com.dogyeom.yeoboseyo.core.ColorPickerOps
import com.dogyeom.yeoboseyo.core.RgbCommit
import com.dogyeom.yeoboseyo.core.SettingsCodec
import com.dogyeom.yeoboseyo.core.YeoboseyoPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** v1.2.0 인앱 컬러 피커 모달의 `#HEX`·`R/G/B` 입력 → `완료` 즉시 반영 로직 테스트. */
class ColorPickerOpsTest {

    @Test
    fun `hex field draft is trimmed and capped at 7 characters`() {
        assertEquals("#eab308", ColorPickerOps.cleanHexDraft("  #eab308  "))
        assertEquals("#123456", ColorPickerOps.cleanHexDraft("#123456789"))
        assertEquals("#12", ColorPickerOps.cleanHexDraft("  #12"))
        // 완전한 6자리 색일 때만 후보로 반영된다
        assertEquals("#EAB308", ColorPickerOps.hexFromDraft("#eab308"))
        assertNull(ColorPickerOps.hexFromDraft("#12"))
        assertNull(ColorPickerOps.hexFromDraft("zzzzzz"))
    }

    @Test
    fun `rgb fields keep digits only up to three and commit when all channels are 0 to 255`() {
        assertEquals("123", ColorPickerOps.cleanChannelDraft("1a2b3c4"))
        assertEquals("999", ColorPickerOps.cleanChannelDraft("999"))
        assertEquals("", ColorPickerOps.cleanChannelDraft("abc"))

        val commit = ColorPickerOps.rgbCommit("255", "128", "0")
        assertNotNull(commit)
        assertEquals("#FF8000", commit!!.hex)
        assertEquals(ColorMath.rgbToHsv(255, 128, 0), commit.hsv)

        // 하나라도 비었거나 범위를 벗어나면 후보를 바꾸지 않는다(null)
        assertNull(ColorPickerOps.rgbCommit("", "0", "0"))
        assertNull(ColorPickerOps.rgbCommit("256", "0", "0"))
        assertNull(ColorPickerOps.rgbCommit("0", "-1", "0"))
        assertNull(ColorPickerOps.rgbCommit("0", "10", "999"))
    }

    @Test
    fun `confirm normalizes the candidate and puts it first in recent colors`() {
        val first = ColorPickerOps.confirm(" #eab308 ", emptyList())
        assertNotNull(first)
        assertEquals("#EAB308", first!!.hex)
        assertEquals(listOf("#EAB308"), first.recentColors)

        val existing = listOf("#111827", "#2563EB")
        val second = ColorPickerOps.confirm("#eab308", existing)!!
        assertEquals("#EAB308", second.hex)
        assertEquals(listOf("#EAB308", "#111827", "#2563EB"), second.recentColors)

        // 이미 최근 목록에 있으면 맨 앞으로 이동하고 중복은 만들지 않는다
        val moved = ColorPickerOps.confirm("#2563EB", listOf("#111827", "#2563EB"))!!
        assertEquals(listOf("#2563EB", "#111827"), moved.recentColors)

        // 최근 색은 최대 5개
        val full = listOf("#111111", "#222222", "#333333", "#444444", "#555555")
        val capped = ColorPickerOps.confirm("#ABCDEF", full)!!
        assertEquals(5, capped.recentColors.size)
        assertEquals("#ABCDEF", capped.recentColors[0])
        assertEquals("#444444", capped.recentColors[4])

        // 잘못된 후보는 저장하지 않는다
        assertNull(ColorPickerOps.confirm("not-a-color", existing))
    }

    @Test
    fun `dismiss keeps the original color regardless of the candidate`() {
        assertEquals("#1F2937", ColorPickerOps.dismissed("#1F2937"))
        assertEquals("#2563EB", ColorPickerOps.dismissed(" #2563eb "))
        assertEquals(YeoboseyoPalette.DEFAULT_HEX, ColorPickerOps.dismissed("broken"))
    }

    @Test
    fun `done reflects the candidate in settings immediately and survives the codec`() {
        // 시작: 기본 차콜 그레이, 최근 색 [#111827]
        var settings = AppSettings(accentColorHex = YeoboseyoPalette.DEFAULT_HEX, recentColorHexes = listOf("#111827"))

        // 사용자가 R/G/B 입력칸에 255·128·0 을 친다 (입력칸 필터 → 커밋 → 후보)
        val r = ColorPickerOps.cleanChannelDraft("255")
        val g = ColorPickerOps.cleanChannelDraft("128")
        val b = ColorPickerOps.cleanChannelDraft("0")
        val commit: RgbCommit = ColorPickerOps.rgbCommit(r, g, b)!!
        var candidate = settings.accentColorHex
        if (commit.hex != candidate) candidate = commit.hex

        // #HEX 입력칸으로 바꿔 친다
        val draft = ColorPickerOps.cleanHexDraft("#3b82f6")
        ColorPickerOps.hexFromDraft(draft)?.let { candidate = it }
        assertEquals("#3B82F6", candidate)

        // 완료 → ColorPickerModal 의 onConfirm 경로와 동일
        val confirmed = ColorPickerOps.confirm(candidate, settings.recentColorHexes)!!
        settings = settings.copy(accentColorHex = confirmed.hex, recentColorHexes = confirmed.recentColors)
        assertEquals("#3B82F6", settings.accentColorHex)
        assertEquals(listOf("#3B82F6", "#111827"), settings.recentColorHexes)

        // 설정을 저장·복원해도 즉시 반영한 색이 유지된다
        val restored = SettingsCodec.decode(SettingsCodec.encode(settings))
        assertEquals("#3B82F6", restored.accentColorHex)
        assertEquals(listOf("#3B82F6", "#111827"), restored.recentColorHexes)
        assertEquals(ColorHistoryOps.touch(listOf("#111827"), "#3B82F6"), confirmed.recentColors)
    }
}
