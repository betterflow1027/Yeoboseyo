package com.dogyeom.yeoboseyo

import com.dogyeom.yeoboseyo.core.AppSettings
import com.dogyeom.yeoboseyo.core.SettingsCodec
import com.dogyeom.yeoboseyo.core.ShareUiMode
import com.dogyeom.yeoboseyo.core.SpiderSkin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.5.0 AppSettings — 타란툴라 스킨(spiderSkin, 기본 레드니) · 혼자 산책 모드(spiderIdleRoamEnabled, 기본 OFF)
 * 15필드 확장과 v1.4.0 이하 13필드 저장값 하위 호환 테스트.
 */
class SettingsV150CodecTest {

    @Test
    fun `defaults are redknee skin and roam mode off with 15 fields`() {
        val s = AppSettings()
        assertEquals(SpiderSkin.REDKNEE, s.spiderSkin)
        assertEquals("redknee", s.spiderSkin.key)
        assertEquals("레드니", s.spiderSkin.label)
        assertFalse("혼자 산책 모드 기본 OFF", s.spiderIdleRoamEnabled)
        assertEquals(15, SettingsCodec.FIELD_COUNT)
        assertEquals(2, SpiderSkin.entries.size)
        assertEquals(SpiderSkin.SAPPHIRE, SpiderSkin.fromKey("sapphire"))
        assertEquals("사파이어 블루", SpiderSkin.SAPPHIRE.label)
    }

    @Test
    fun `encode writes skin token and roam flag as fields 14 and 15`() {
        val fields = SettingsCodec.encode(AppSettings()).split('|')
        assertEquals(SettingsCodec.FIELD_COUNT, fields.size)
        assertEquals("redknee", fields[13])
        assertEquals("0", fields[14])
        // 기존 13필드 자리는 그대로 (spiderDragEnabled = 1)
        assertEquals("1", fields[12])

        val custom = SettingsCodec.encode(AppSettings(spiderSkin = SpiderSkin.SAPPHIRE, spiderIdleRoamEnabled = true)).split('|')
        assertEquals(SettingsCodec.FIELD_COUNT, custom.size)
        assertEquals("sapphire", custom[13])
        assertEquals("1", custom[14])
        assertEquals("1", custom[12])
    }

    @Test
    fun `roundtrip preserves skin and roam mode without touching other fields`() {
        val s = AppSettings(
            bubbleSizePct = 70, bubbleAlphaPct = 60, recentCount = 4,
            historyEnabled = false, bubbleEnabled = true, bubbleX = 26, bubbleY = 800,
            autoShareSheet = true,
            accentColorHex = "#EAB308",
            shareUiMode = ShareUiMode.CAPSULE,
            recentColorHexes = listOf("#DC2626", "#2563EB"),
            longPressSettingsEnabled = false,
            spiderDragEnabled = false,
            spiderSkin = SpiderSkin.SAPPHIRE,
            spiderIdleRoamEnabled = true
        )
        val decoded = SettingsCodec.decode(SettingsCodec.encode(s))
        assertEquals(s, decoded)
        assertEquals(SpiderSkin.SAPPHIRE, decoded.spiderSkin)
        assertTrue(decoded.spiderIdleRoamEnabled)
        assertFalse(decoded.spiderDragEnabled)
        assertEquals(s.copy(spiderIdleRoamEnabled = false), SettingsCodec.decode(SettingsCodec.encode(s.copy(spiderIdleRoamEnabled = false))))
    }

    @Test
    fun `v1_4_0 thirteen field settings decode with redknee and roam off`() {
        // v1.4.0 이 저장한 13필드 값 — 새 두 필드는 기본(레드니 · 산책 OFF)으로 안전 복원
        val raw = "60|85|5|1|0|-1|-1|0|#1F2937|dial||1|1"
        assertEquals(13, raw.split('|').size)
        val decoded = SettingsCodec.decode(raw)
        assertEquals(SpiderSkin.REDKNEE, decoded.spiderSkin)
        assertFalse(decoded.spiderIdleRoamEnabled)
        assertTrue(decoded.spiderDragEnabled)
        assertTrue(decoded.longPressSettingsEnabled)
        assertEquals(AppSettings(), decoded)

        // 좌우 도킹 위치·테마·최근 앱 등 기존 값도 그대로 보존
        val custom = SettingsCodec.decode("75|40|8|0|1|12|340|1|#EAB308|capsule|#111827,#4F46E5|0|0")
        assertEquals("#EAB308", custom.accentColorHex)
        assertEquals(ShareUiMode.CAPSULE, custom.shareUiMode)
        assertEquals(listOf("#111827", "#4F46E5"), custom.recentColorHexes)
        assertEquals(12, custom.bubbleX)
        assertEquals(340, custom.bubbleY)
        assertFalse(custom.spiderDragEnabled)
        assertEquals(SpiderSkin.REDKNEE, custom.spiderSkin)
        assertFalse(custom.spiderIdleRoamEnabled)
    }

    @Test
    fun `legacy short settings and garbage skin values fall back safely`() {
        assertEquals(SpiderSkin.REDKNEE, SettingsCodec.decode("60|85|5|1|0|-1|-1").spiderSkin)
        assertFalse(SettingsCodec.decode("60|85|5|1|0|-1|-1").spiderIdleRoamEnabled)
        // 모르는 스킨 키는 레드니로, 범위 밖 로밍 값은 보수적으로 OFF
        val garbage = SettingsCodec.decode("60|85|5|1|0|-1|-1|0|#1F2937|dial||1|1|neon|0")
        assertEquals(SpiderSkin.REDKNEE, garbage.spiderSkin)
        assertFalse(garbage.spiderIdleRoamEnabled)
        val bad = SettingsCodec.decode("60|85|5|1|0|-1|-1|0|#1F2937|dial||1|1|SAPPHIRE|NOPE")
        assertEquals(SpiderSkin.SAPPHIRE, bad.spiderSkin)
        assertFalse(bad.spiderIdleRoamEnabled)
        assertEquals(SpiderSkin.REDKNEE, SpiderSkin.fromKey(null))
        assertEquals(SpiderSkin.REDKNEE, SpiderSkin.fromKey(""))
        assertEquals(SpiderSkin.DEFAULT, SpiderSkin.fromKey("unknown"))
        assertEquals(listOf("redknee", "sapphire"), SpiderSkin.allKeys())
        assertEquals(SpiderSkin.DEFAULT_KEY, SpiderSkin.fromKey(SpiderSkin.DEFAULT_KEY).key)
    }

    @Test
    fun `default settings encode then decode roundtrip to identical values`() {
        assertEquals(AppSettings(), SettingsCodec.decode(SettingsCodec.encode(AppSettings())))
    }
}
