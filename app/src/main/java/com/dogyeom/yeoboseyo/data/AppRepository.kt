package com.dogyeom.yeoboseyo.data

import android.content.Context
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.dogyeom.yeoboseyo.core.AppSettings
import com.dogyeom.yeoboseyo.core.AppTarget
import com.dogyeom.yeoboseyo.core.DockEdge
import com.dogyeom.yeoboseyo.core.HistoryOps
import com.dogyeom.yeoboseyo.core.HistoryEntry
import com.dogyeom.yeoboseyo.core.MruOps
import com.dogyeom.yeoboseyo.core.SpiderScoreOps
import java.util.UUID

/**
 * 앱 전체가 함께 보는 상태(서비스·액티비티가 같은 프로세스라 이 객체를 공유한다).
 * 바뀔 때마다 AppPrefs 에 즉시 저장한다.
 */
object AppRepository {
    private var prefs: AppPrefs? = null

    private val _settings = mutableStateOf(AppSettings())
    private val _recent = mutableStateOf<List<AppTarget>>(emptyList())
    private val _history = mutableStateOf<List<HistoryEntry>>(emptyList())
    /** v1.4.0: 거미줄 먹잇감 미니게임 최고 기록(점) — 설정 13필드와 별개로 SharedPreferences 에 저장. */
    private val _spiderHighScore = mutableStateOf(0)
    /** v1.5.0: 마지막으로 붙었던 화면 가장자리(좌·우·상·하) — 별도 키, 기본 RIGHT. */
    private val _dockEdge = mutableStateOf(DockEdge.RIGHT)

    val settings: State<AppSettings> get() = _settings
    val recent: State<List<AppTarget>> get() = _recent
    val history: State<List<HistoryEntry>> get() = _history
    val spiderHighScore: State<Int> get() = _spiderHighScore
    val dockEdge: State<DockEdge> get() = _dockEdge

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val p = AppPrefs(context)
        prefs = p
        _settings.value = p.loadSettings()
        _recent.value = p.loadRecent()
        _history.value = p.loadHistory()
        _spiderHighScore.value = p.loadSpiderHighScore()
        _dockEdge.value = p.loadDockEdge()
    }

    private fun requirePrefs(context: Context? = null): AppPrefs {
        prefs?.let { return it }
        if (context != null) init(context)
        return requireNotNull(prefs) { "AppRepository.init(context) 를 먼저 불러야 합니다" }
    }

    /** SharedPreferences 가 이 프로세스 밖에서 바뀐 경우를 다시 읽는다. */
    fun refresh(context: Context? = null) {
        val p = requirePrefs(context)
        _settings.value = p.loadSettings()
        _recent.value = p.loadRecent()
        _history.value = p.loadHistory()
        _spiderHighScore.value = p.loadSpiderHighScore()
        _dockEdge.value = p.loadDockEdge()
    }

    /** v1.5.0: 버블이 붙은 화면 가장자리를 기억한다(좌·우·상·하). */
    fun recordDockEdge(context: Context? = null, edge: DockEdge) {
        val p = requirePrefs(context)
        if (_dockEdge.value == edge) return
        _dockEdge.value = edge
        p.saveDockEdge(edge)
    }

    /** v1.4.0: 이번 드래그 점수가 최고 기록을 넘으면 갱신·저장한다. 반환: 갱신된 최고 기록. */
    fun recordSpiderScore(context: Context? = null, score: Int): Int {
        val p = requirePrefs(context)
        if (score <= _spiderHighScore.value) return _spiderHighScore.value
        val next = SpiderScoreOps.record(_spiderHighScore.value, score)
        if (next != _spiderHighScore.value) {
            _spiderHighScore.value = next
            p.saveSpiderHighScore(next)
        }
        return _spiderHighScore.value
    }

    fun updateSettings(context: Context? = null, transform: (AppSettings) -> AppSettings) {
        val p = requirePrefs(context)
        val next = transform(_settings.value.sanitized()).sanitized()
        _settings.value = next
        p.saveSettings(next)
    }

    /** 공유 시트에서 고른 앱(또는 직접 보낸 앱)을 최근 사용 1순위로 올린다. 최대 10개까지 기억. */
    fun touchRecent(context: Context? = null, target: AppTarget) {
        val p = requirePrefs(context)
        val next = MruOps.touch(_recent.value, target, MruOps.MAX_LIMIT)
        _recent.value = next
        p.saveRecent(next)
    }

    fun resetRecent(context: Context? = null) {
        val p = requirePrefs(context)
        _recent.value = MruOps.reset()
        p.saveRecent(emptyList())
    }

    /** 텍스트 히스토리에 추가(자동 기록 OFF 면 아무 것도 하지 않는다). */
    fun addHistory(context: Context? = null, text: String, now: Long = System.currentTimeMillis()): Boolean {
        val p = requirePrefs(context)
        val s = _settings.value
        val next = HistoryOps.add(_history.value, text, now, s.historyEnabled, UUID.randomUUID().toString())
        if (next === _history.value) return false
        _history.value = next
        p.saveHistory(next)
        return true
    }

    fun deleteHistory(context: Context? = null, id: String) {
        val p = requirePrefs(context)
        val next = HistoryOps.delete(_history.value, id)
        _history.value = next
        p.saveHistory(next)
    }

    fun clearHistory(context: Context? = null) {
        val p = requirePrefs(context)
        _history.value = HistoryOps.clear(_history.value)
        p.saveHistory(emptyList())
    }
}
