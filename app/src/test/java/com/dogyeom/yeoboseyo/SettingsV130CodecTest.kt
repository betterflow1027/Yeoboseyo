package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.AppSettings
import com.dogyeom.yeoboseyo.core.SettingsCodec
import com.dogyeom.yeoboseyo.core.ShareUiMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.3.0 AppSettings.spiderDragEnabled — 13필드 확장과 하위 호환 직렬화/역직렬화 테스트. */
class SettingsV130CodecTest {

    @Test
    fun `spider drag toggle is on by default and codec has 13 fields`() {
        assertTrue(AppSettings().spiderDragEnabled)
        assertEquals(16, SettingsCodec.FIELD_COUNT)
    }

    @Test
    fun `encode writes spider flag as the 13th field`() {
        val onFields = SettingsCodec.encode(AppSettings()).split('|')
        assertEquals(SettingsCodec.FIELD_COUNT, onFields.size)
        assertEquals("1", onFields[12])
        assertEquals("1", onFields[11])

        val offFields = SettingsCodec.encode(AppSettings(spiderDragEnabled = false)).split('|')
        assertEquals(SettingsCodec.FIELD_COUNT, offFields.size)
        assertEquals("0", offFields[12])
        // 기존 12번째(longPressSettingsEnabled) 자리는 그대로
        assertEquals("1", offFields[11])
    }

    @Test
    fun `roundtrip preserves spider drag off without touching other fields`() {
        val s = AppSettings(
            bubbleSizePct = 70, bubbleAlphaPct = 60, recentCount = 4,
            historyEnabled = false, bubbleEnabled = true, bubbleX = 26, bubbleY = 800,
            autoShareSheet = true,
            accentColorHex = "#EAB308",
            shareUiMode = ShareUiMode.CAPSULE,
            recentColorHexes = listOf("#DC2626", "#2563EB"),
            longPressSettingsEnabled = false,
            spiderDragEnabled = false
        )
        val decoded = SettingsCodec.decode(SettingsCodec.encode(s))
        assertEquals(s, decoded)
        assertFalse(decoded.spiderDragEnabled)
        assertFalse(decoded.longPressSettingsEnabled)

        val back = decoded.copy(spiderDragEnabled = true)
        assertEquals(s.copy(spiderDragEnabled = true), back)
    }

    @Test
    fun `v1_2_1 twelve field settings decode with spider drag enabled`() {
        // v1.2.1 이 저장한 12필드 값(spiderDragEnabled 없음) — 12번째가 0 이어도 새 필드는 기본 ON
        val raw = "60|85|5|1|0|-1|-1|0|#1F2937|dial||0"
        assertEquals(12, raw.split('|').size)
        val decoded = SettingsCodec.decode(raw)
        assertTrue(decoded.spiderDragEnabled)
        assertFalse(decoded.longPressSettingsEnabled)

        val custom = SettingsCodec.decode("75|40|8|0|1|12|340|1|#EAB308|capsule|#111827,#4F46E5|1")
        assertTrue(custom.spiderDragEnabled)
        assertEquals("#EAB308", custom.accentColorHex)
        assertEquals(ShareUiMode.CAPSULE, custom.shareUiMode)
        assertEquals(listOf("#111827", "#4F46E5"), custom.recentColorHexes)
    }

    @Test
    fun `legacy seven eight and eleven field settings also default spider drag to on`() {
        assertTrue(SettingsCodec.decode("60|85|5|1|0|-1|-1").spiderDragEnabled)
        assertTrue(SettingsCodec.decode("75|40|8|0|1|12|340|1").spiderDragEnabled)
        assertTrue(SettingsCodec.decode("60|85|5|1|0|-1|-1|0|#1F2937|dial|").spiderDragEnabled)
        assertEquals(AppSettings(), SettingsCodec.decode("60|85|5|1|0|-1|-1|0|#1F2937|dial||"))
    }

    @Test
    fun `thirteen field value with zero turns spider drag off and garbage falls back to on`() {
        val off = SettingsCodec.decode("60|85|5|1|0|-1|-1|0|#1F2937|dial|#111827|1|0")
        assertFalse(off.spiderDragEnabled)
        assertTrue(off.longPressSettingsEnabled)
        val garbage = SettingsCodec.decode("60|85|5|1|0|-1|-1|0|#1F2937|dial|#111827|1|NOPE")
        assertTrue(garbage.spiderDragEnabled)
        val on = SettingsCodec.decode("60|85|5|1|0|-1|-1|0|#1F2937|dial|||1")
        assertTrue(on.spiderDragEnabled)
    }

    @Test
    fun `default settings encode then decode roundtrip to identical values`() {
        assertEquals(AppSettings(), SettingsCodec.decode(SettingsCodec.encode(AppSettings())))
    }
}
