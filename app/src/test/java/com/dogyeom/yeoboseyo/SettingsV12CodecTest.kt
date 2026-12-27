package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.AppSettings
import com.dogyeom.yeoboseyo.core.SettingsCodec
import com.dogyeom.yeoboseyo.core.ShareUiMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.2.0 AppSettings.longPressSettingsEnabled — 하위 호환 직렬화/역직렬화 테스트. */
class SettingsV12CodecTest {

    @Test
    fun `long press settings toggle is on by default`() {
        assertTrue(AppSettings().longPressSettingsEnabled)
        assertEquals(15, SettingsCodec.FIELD_COUNT)
    }

    @Test
    fun `encode writes the flag as the 12th field`() {
        val onFields = SettingsCodec.encode(AppSettings()).split('|')
        assertEquals(SettingsCodec.FIELD_COUNT, onFields.size)
        assertEquals("1", onFields[11])

        val offFields = SettingsCodec.encode(AppSettings(longPressSettingsEnabled = false)).split('|')
        assertEquals(SettingsCodec.FIELD_COUNT, offFields.size)
        assertEquals("0", offFields[11])
    }

    @Test
    fun `roundtrip preserves long press settings off`() {
        val s = AppSettings(
            bubbleSizePct = 70, bubbleAlphaPct = 60, recentCount = 4,
            historyEnabled = false, bubbleEnabled = true, bubbleX = 26, bubbleY = 800,
            autoShareSheet = true,
            accentColorHex = "#EAB308",
            shareUiMode = ShareUiMode.CAPSULE,
            recentColorHexes = listOf("#DC2626", "#2563EB"),
            longPressSettingsEnabled = false
        )
        val decoded = SettingsCodec.decode(SettingsCodec.encode(s))
        assertEquals(s, decoded)
        assertFalse(decoded.longPressSettingsEnabled)
    }

    @Test
    fun `v1_1_1 eleven field settings decode with long press settings enabled`() {
        // v1.1.1 이 저장한 11필드 값(longPressSettingsEnabled 없음)
        val raw = "60|85|5|1|0|-1|-1|0|#1F2937|dial|"
        assertEquals(11, raw.split('|').size)
        val decoded = SettingsCodec.decode(raw)
        assertTrue(decoded.longPressSettingsEnabled)
        assertEquals(AppSettings(), decoded)

        val custom = SettingsCodec.decode("75|40|8|0|1|12|340|1|#eab308|capsule|#111827,#4f46e5")
        assertTrue(custom.longPressSettingsEnabled)
        assertEquals("#EAB308", custom.accentColorHex)
        assertEquals(ShareUiMode.CAPSULE, custom.shareUiMode)
        assertEquals(listOf("#111827", "#4F46E5"), custom.recentColorHexes)
    }

    @Test
    fun `legacy seven and eight field settings also default the toggle to on`() {
        assertTrue(SettingsCodec.decode("60|85|5|1|0|-1|-1").longPressSettingsEnabled)
        assertTrue(SettingsCodec.decode("75|40|8|0|1|12|340|1").longPressSettingsEnabled)
    }

    @Test
    fun `twelve field value with zero turns the toggle off and garbage falls back to on`() {
        val off = SettingsCodec.decode("60|85|5|1|0|-1|-1|0|#1F2937|dial|#111827|0")
        assertFalse(off.longPressSettingsEnabled)
        val garbage = SettingsCodec.decode("60|85|5|1|0|-1|-1|0|#1F2937|dial|#111827|NOPE")
        assertTrue(garbage.longPressSettingsEnabled)
        val on = SettingsCodec.decode("60|85|5|1|0|-1|-1|0|#1F2937|dial||1")
        assertTrue(on.longPressSettingsEnabled)
    }

    @Test
    fun `other fields survive when toggling the flag`() {
        val a = AppSettings(accentColorHex = "#2563EB", recentColorHexes = listOf("#2563EB"))
        val b = a.copy(longPressSettingsEnabled = false)
        val back = SettingsCodec.decode(SettingsCodec.encode(b)).copy(longPressSettingsEnabled = true)
        assertEquals(a, back)
    }
}
