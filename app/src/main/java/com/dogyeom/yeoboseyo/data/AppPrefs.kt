package com.dogyeom.yeoboseyo.data

import android.content.Context
import android.content.SharedPreferences
import com.dogyeom.yeoboseyo.core.AppSettings
import com.dogyeom.yeoboseyo.core.AppTarget
import com.dogyeom.yeoboseyo.core.HistoryCodec
import com.dogyeom.yeoboseyo.core.HistoryEntry
import com.dogyeom.yeoboseyo.core.MruOps
import com.dogyeom.yeoboseyo.core.SettingsCodec

/** 기기 안 SharedPreferences 저장소. 서버·외부 계정으로 아무것도 보내지 않는다. */
class AppPrefs(context: Context) {

    val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("yeoboseyo", Context.MODE_PRIVATE)

    fun loadSettings(): AppSettings = SettingsCodec.decode(sp.getString(KEY_SETTINGS, null))

    fun saveSettings(s: AppSettings) {
        sp.edit().putString(KEY_SETTINGS, SettingsCodec.encode(s)).apply()
    }

    fun loadRecent(): List<AppTarget> = MruOps.decode(sp.getString(KEY_RECENT, null))

    fun saveRecent(list: List<AppTarget>) {
        sp.edit().putString(KEY_RECENT, MruOps.encode(list)).apply()
    }

    fun loadHistory(): List<HistoryEntry> = HistoryCodec.decode(sp.getString(KEY_HISTORY, null))

    fun saveHistory(list: List<HistoryEntry>) {
        sp.edit().putString(KEY_HISTORY, HistoryCodec.encode(list)).apply()
    }

    /** v1.4.0: 거미줄 먹잇감 미니게임 최고 기록(점). 설정 13필드 인코딩과 별개 키로 둔다. */
    fun loadSpiderHighScore(): Int = sp.getInt(KEY_SPIDER_HIGH_SCORE, 0).coerceAtLeast(0)

    fun saveSpiderHighScore(score: Int) {
        sp.edit().putInt(KEY_SPIDER_HIGH_SCORE, score.coerceAtLeast(0)).apply()
    }

    companion object {
        const val KEY_SETTINGS = "settings"
        const val KEY_RECENT = "recent"
        const val KEY_HISTORY = "history"
        const val KEY_SPIDER_HIGH_SCORE = "spiderHighScore"
    }
}
