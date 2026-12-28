package com.dogyeom.yeoboseyo.core

import java.util.Base64

/**
 * 공유 대상 앱 하나(패키지 + 선택적 액티비티).
 * ComponentName.flattenToString() 형식인 "pkg/cls" 또는 패키지 이름만으로 직렬화한다.
 */
data class AppTarget(val packageName: String, val className: String? = null) {

    /** 저장용 문자열. 클래스가 없으면 패키지 이름만 남긴다. */
    fun flatten(): String =
        if (className.isNullOrEmpty()) packageName else "$packageName/$className"

    companion object {
        fun parse(raw: String?): AppTarget? {
            if (raw.isNullOrBlank()) return null
            val parts = raw.trim().split('/', limit = 2)
            val pkg = parts[0].trim()
            if (pkg.isEmpty() || !pkg.contains('.')) return null
            val cls = parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
            return AppTarget(pkg, cls)
        }
    }
}

/** 최근 공유한 앱 MRU 목록 조작(순수 로직). */
object MruOps {
    const val MIN_LIMIT = 1
    const val MAX_LIMIT = 10
    const val DEFAULT_LIMIT = 5

    fun clampLimit(n: Int): Int = n.coerceIn(MIN_LIMIT, MAX_LIMIT)

    /**
     * [target]을 최근 사용 1순위로 올린다.
     * 같은 패키지의 기존 항목은 지우고(액티비티가 달라도 같은 앱으로 본다), [limit]개에서 자른다.
     */
    fun touch(current: List<AppTarget>, target: AppTarget, limit: Int): List<AppTarget> {
        val kept = current.filterNot { it.packageName == target.packageName }
        return (listOf(target) + kept).take(clampLimit(limit))
    }

    /** 화면에 보여 줄 앞의 [limit]개(설정 개수 1~10). */
    fun visible(current: List<AppTarget>, limit: Int): List<AppTarget> =
        current.take(clampLimit(limit))

    fun reset(): List<AppTarget> = emptyList()

    fun encode(list: List<AppTarget>): String =
        list.joinToString("\n") { it.flatten() }

    fun decode(raw: String?): List<AppTarget> {
        if (raw.isNullOrBlank()) return emptyList()
        val seen = HashSet<String>()
        val out = ArrayList<AppTarget>()
        for (line in raw.split('\n')) {
            val target = AppTarget.parse(line) ?: continue
            if (seen.add(target.packageName)) out.add(target)
        }
        return out
    }
}

/** 앱 설정값(순수 데이터)과 범위 보정. */
data class AppSettings(
    val bubbleSizePct: Int = 60,
    val bubbleAlphaPct: Int = 85,
    val recentCount: Int = MruOps.DEFAULT_LIMIT,
    val historyEnabled: Boolean = true,
    val bubbleEnabled: Boolean = false,
    val bubbleX: Int = -1,
    val bubbleY: Int = -1,
    /** 인식이 끝나면 캡슐 대신 기본 시스템 공유 시트를 바로 연다(기본 OFF). */
    val autoShareSheet: Boolean = false,
    /** 1.1.0 테마 포인트 색('#RRGGBB'). 기본은 42번 차콜 그레이(#1F2937). */
    val accentColorHex: String = YeoboseyoPalette.DEFAULT_HEX,
    /** 1.1.0 공유 UI 방식 — 한 손 부채꼴 다이얼(기본) 또는 하단 캡슐. */
    val shareUiMode: ShareUiMode = ShareUiMode.DIAL,
    /** 1.1.0 컬러 피커 '최근에 사용한 색상'(최신순 최대 5개). */
    val recentColorHexes: List<String> = emptyList(),
    /** 1.2.0 버블을 5초 동안 꾹 누르면 앱 설정 화면을 연다(기본 ON). */
    val longPressSettingsEnabled: Boolean = true,
    /** 1.3.0 버블을 끌면 물방울이 거미로 변신해 거미줄을 타고 이동한다(기본 ON). OFF면 v1.2.1 물방울 그대로. */
    val spiderDragEnabled: Boolean = true,
    /** 1.5.0 타란툴라 스킨 — 레드니(기본) / 사파이어 블루. */
    val spiderSkin: SpiderSkin = SpiderSkin.DEFAULT,
    /** 1.5.0 혼자 산책 모드(멍때리기 펫) — 기본 OFF. 평소 업무·타이핑을 방해하지 않는다. */
    val spiderIdleRoamEnabled: Boolean = false,
    /**
     * v1.5.4 선택된 입력창에 바로 넣기(접근성) — 기본 ON.
     * v1.5.5 에서 접근성 서비스 자체를 비활성화했지만(Play 프로텍트 대응) SettingsCodec 16필드 저장 호환을 위해
     * 자리는 그대로 유지한다. 실제 자동 입력 여부는 AutoInputOps.ACCESSIBILITY_ENABLED(false)가 막는다.
     */
    val autoPasteFocusedInput: Boolean = true
) {
    fun sanitized(): AppSettings = copy(
        bubbleSizePct = bubbleSizePct.coerceIn(MIN_SIZE_PCT, MAX_SIZE_PCT),
        bubbleAlphaPct = bubbleAlphaPct.coerceIn(MIN_ALPHA_PCT, MAX_ALPHA_PCT),
        recentCount = MruOps.clampLimit(recentCount),
        accentColorHex = ColorMath.normalizeHex(accentColorHex) ?: YeoboseyoPalette.DEFAULT_HEX,
        recentColorHexes = ColorHistoryOps.sanitize(recentColorHexes)
    )

    companion object {
        const val MIN_SIZE_PCT = 40
        const val MAX_SIZE_PCT = 100
        const val MIN_ALPHA_PCT = 30
        const val MAX_ALPHA_PCT = 100
    }
}

object SettingsCodec {
    /**
     * 현재 저장 필드 수(1.0.1: 8 → 1.1.0: 11 → 1.2.0: 12 → 1.3.0: 13 → v1.5.0: 15 → v1.5.4: autoPasteFocusedInput 추가 = 16).
     * v1.5.5 에서도 필드 수·순서는 그대로(16) — 접근성 서비스만 비활성화했고 설정 직렬화 호환은 유지한다.
     * 기존 7~15필드 저장값은 새 필드를 기본값(자동 입력 ON)으로 안전 복원한다.
     * v1.5.4 부터 타란툴라는 테마 컬러 하나로 자동 합성되지만, 저장 호환을 위해 spiderSkin 자리는 그대로 둔다.
     */
    const val FIELD_COUNT = 16

    fun encode(s: AppSettings): String {
        val v = s.sanitized()
        return listOf(
            v.bubbleSizePct, v.bubbleAlphaPct, v.recentCount,
            if (v.historyEnabled) 1 else 0,
            if (v.bubbleEnabled) 1 else 0,
            v.bubbleX, v.bubbleY,
            if (v.autoShareSheet) 1 else 0,
            v.accentColorHex,
            v.shareUiMode.token,
            v.recentColorHexes.joinToString(","),
            if (v.longPressSettingsEnabled) 1 else 0,
            if (v.spiderDragEnabled) 1 else 0,
            v.spiderSkin.key,
            if (v.spiderIdleRoamEnabled) 1 else 0,
            if (v.autoPasteFocusedInput) 1 else 0
        ).joinToString("|")
    }

    fun decode(raw: String?): AppSettings {
        val def = AppSettings()
        if (raw.isNullOrBlank()) return def
        val p = raw.split('|')
        if (p.size < 7) return def
        return AppSettings(
            bubbleSizePct = p[0].toIntOrNull() ?: def.bubbleSizePct,
            bubbleAlphaPct = p[1].toIntOrNull() ?: def.bubbleAlphaPct,
            recentCount = p[2].toIntOrNull() ?: def.recentCount,
            historyEnabled = (p[3].toIntOrNull() ?: 1) != 0,
            bubbleEnabled = (p[4].toIntOrNull() ?: 0) != 0,
            bubbleX = p[5].toIntOrNull() ?: -1,
            bubbleY = p[6].toIntOrNull() ?: -1,
            // 1.0.0에 저장된 7필드 값은 autoShareSheet 없음 → 기본 OFF
            autoShareSheet = (p.getOrNull(7)?.toIntOrNull() ?: 0) != 0,
            // 1.0.1 이하 저장값(7·8필드)은 테마·모드·최근 색 필드가 없음 → 기본값으로 안전 복원
            accentColorHex = ColorMath.normalizeHex(p.getOrNull(8)) ?: def.accentColorHex,
            shareUiMode = ShareUiMode.fromToken(p.getOrNull(9)),
            recentColorHexes = ColorHistoryOps.sanitize(
                p.getOrNull(10)?.split(',')?.filter { it.isNotBlank() }.orEmpty()
            ),
            // v1.1.1 이하 저장값(11필드)에는 이 필드가 없음 → 기본 ON(true)으로 안전 복원
            longPressSettingsEnabled = (p.getOrNull(11)?.toIntOrNull() ?: 1) != 0,
            // v1.2.1 이하 저장값(7·8·11·12필드)에는 이 필드가 없음 → 기본 ON(true)으로 안전 복원
            spiderDragEnabled = (p.getOrNull(12)?.toIntOrNull() ?: 1) != 0,
            // v1.4.0 이하 저장값(≤13필드)에는 이 필드가 없음 → 기본 레드니로 안전 복원
            spiderSkin = SpiderSkin.fromKey(p.getOrNull(13)),
            // v1.4.0 이하 저장값(≤13필드)에는 이 필드가 없음 → 기본 OFF(false) — 평소엔 산책하지 않는다
            spiderIdleRoamEnabled = (p.getOrNull(14)?.toIntOrNull() ?: 0) != 0,
            // v1.5.3 이하 저장값(≤15필드)에는 이 필드가 없음 → 기본 ON(true) — 권한 없으면 다이얼로 fallback
            autoPasteFocusedInput = (p.getOrNull(15)?.toIntOrNull() ?: 1) != 0
        ).sanitized()
    }
}

/** 변환된 텍스트 히스토리 한 항목(오디오 파일은 저장하지 않는다). */
data class HistoryEntry(val id: String, val text: String, val timestamp: Long)

object HistoryOps {
    const val MAX_ENTRIES = 500

    /** 자동 기록이 켜져 있고 내용이 있을 때만 맨 앞(최신)에 추가한다. */
    fun add(
        entries: List<HistoryEntry>,
        text: String,
        now: Long,
        enabled: Boolean,
        id: String
    ): List<HistoryEntry> {
        val clean = text.trim()
        if (!enabled || clean.isEmpty()) return entries
        return (listOf(HistoryEntry(id, clean, now)) + entries).take(MAX_ENTRIES)
    }

    fun delete(entries: List<HistoryEntry>, id: String): List<HistoryEntry> =
        entries.filterNot { it.id == id }

    fun clear(entries: List<HistoryEntry>): List<HistoryEntry> = emptyList()
}

object HistoryCodec {
    fun encode(entries: List<HistoryEntry>): String =
        entries.joinToString("\n") { e ->
            val b64 = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(e.text.toByteArray(Charsets.UTF_8))
            "${e.id}|${e.timestamp}|$b64"
        }

    fun decode(raw: String?): List<HistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        val out = ArrayList<HistoryEntry>()
        for (line in raw.split('\n')) {
            val p = line.split('|', limit = 3)
            if (p.size != 3) continue
            val ts = p[1].toLongOrNull() ?: continue
            val text = runCatching {
                String(Base64.getUrlDecoder().decode(p[2]), Charsets.UTF_8)
            }.getOrNull() ?: continue
            if (p[0].isBlank() || text.isBlank()) continue
            out.add(HistoryEntry(p[0], text, ts))
        }
        return out
    }
}

/** 플로팅 버블 위치 계산(가장자리 스냅·기본 위치). */
object BubbleGeometry {
    /** 손을 뗄 때 이 속도(px/s) 이상으로 던지면 버블이 날아가는 방향의 벽으로 붙는다. */
    const val FLING_VELOCITY_PX_S = 700f

    /**
     * 손을 뗀 위치와 속도로 붙을 벽을 고른다.
     *  - 던진 속도가 기준 이상이면 속도 방향의 벽(반대편 벽 스냅), 아니면 가까운 벽.
     */
    fun targetWallForRelease(centerX: Float, velocityX: Float, screenW: Int, flingThresholdPxS: Float = FLING_VELOCITY_PX_S): DockWall {
        if (kotlin.math.abs(velocityX) >= flingThresholdPxS) {
            return if (velocityX > 0f) DockWall.RIGHT else DockWall.LEFT
        }
        return if (centerX < screenW / 2f) DockWall.LEFT else DockWall.RIGHT
    }

    /** 고른 [wall] 로 버블을 붙인 좌상단 좌표를 계산한다([snap] 과 같은 세로 보정). */
    fun snapToWall(
        x: Int,
        y: Int,
        size: Int,
        screenW: Int,
        screenH: Int,
        edgeMargin: Int,
        topMargin: Int,
        bottomReserved: Int,
        wall: DockWall
    ): Pair<Int, Int> {
        val maxX = (screenW - size - edgeMargin).coerceAtLeast(edgeMargin)
        val maxY = (screenH - size - bottomReserved).coerceAtLeast(topMargin)
        val snappedX = if (wall == DockWall.LEFT) edgeMargin else maxX
        val clampedY = y.coerceIn(topMargin, maxY)
        return snappedX to clampedY
    }

    /**
     * 드래그가 끝난 버블을 가까운 좌우 가장자리로 붙이고, 세로는 화면 안(topMargin~바닥 예약)으로 가둔다.
     * @return (x, y) — 버블 좌상단 픽셀
     */
    fun snap(
        x: Int,
        y: Int,
        size: Int,
        screenW: Int,
        screenH: Int,
        edgeMargin: Int,
        topMargin: Int,
        bottomReserved: Int
    ): Pair<Int, Int> {
        val maxX = (screenW - size - edgeMargin).coerceAtLeast(edgeMargin)
        val maxY = (screenH - size - bottomReserved).coerceAtLeast(topMargin)
        val centerX = x + size / 2
        val snappedX = if (centerX < screenW / 2) edgeMargin else maxX
        val clampedY = y.coerceIn(topMargin, maxY)
        return snappedX to clampedY
    }

    fun defaultPosition(
        size: Int,
        screenW: Int,
        screenH: Int,
        edgeMargin: Int,
        topMargin: Int,
        bottomReserved: Int
    ): Pair<Int, Int> {
        val x = (screenW - size - edgeMargin).coerceAtLeast(edgeMargin)
        val maxY = (screenH - size - bottomReserved).coerceAtLeast(topMargin)
        val y = ((screenH - size) * 55 / 100).coerceIn(topMargin, maxY)
        return x to y
    }
}

/** 공유 동작 계획과 실패 폴백(순수 로직). */
sealed interface SharePlan {
    data class Direct(val target: AppTarget) : SharePlan
    data object SystemSheet : SharePlan
}

enum class ShareOutcome {
    /** 최근 앱으로 직접 전송됨 */
    SENT,
    /** 시스템 공유 시트(기타)를 열었음 */
    SHEET_OPENED,
    /** 직접 전송에 실패해 앱만 실행함 */
    APP_OPENED,
    /** 앱 실행도 안 돼 클립보드 안내만 남김 */
    CLIPBOARD_ONLY
}

object SharePlanner {
    const val FALLBACK_TOAST = "클립보드에 복사돼 있으니 붙여넣어 주세요"

    fun planForRecent(target: AppTarget): SharePlan = SharePlan.Direct(target)
    fun planForOthers(): SharePlan = SharePlan.SystemSheet

    /** ACTION_SEND 직접 호출이 ActivityNotFoundException 등으로 실패했을 때의 다음 수 */
    fun onDirectFailure(canLaunchPackage: Boolean): ShareOutcome =
        if (canLaunchPackage) ShareOutcome.APP_OPENED else ShareOutcome.CLIPBOARD_ONLY

    fun toastFor(outcome: ShareOutcome): String? = when (outcome) {
        ShareOutcome.SENT, ShareOutcome.SHEET_OPENED -> null
        ShareOutcome.APP_OPENED, ShareOutcome.CLIPBOARD_ONLY -> FALLBACK_TOAST
    }
}

object ShareText {
    fun normalize(text: String): String = text.trim()

    fun subjectFor(text: String): String =
        text.trim().lineSequence().firstOrNull { it.isNotBlank() }?.take(30)
            ?.ifBlank { "여보세요 텍스트" } ?: "여보세요 텍스트"
}

/** 클립보드 복사 동작(플랫폼 ClipboardManager 대신 테스트용 sink 를 받는다). */
interface ClipboardSink {
    /** @return 실제로 복사됐으면 true */
    fun copy(label: String, text: String): Boolean
}

/**
 * 캡슐 공유 줄과 히스토리 공유 다이얼로그에 놓이는 칩 한 개.
 * [Clipboard] 는 항상 첫 번째(고정)이고, 최근 앱 개수(1~10)에 포함되지 않는다.
 */
sealed interface ShareChip {
    /** 항상 맨 앞에 고정되는 클립보드 복사 칩 */
    data object Clipboard : ShareChip

    /** 최근 공유한 앱 */
    data class App(val target: AppTarget) : ShareChip

    /** 시스템 공유 시트('기타') */
    data object Others : ShareChip
}

/** 공유 목록([ShareChip] 나열) 순서 계산(순수 로직). */
object ShareRowOps {
    const val CLIPBOARD_LABEL = "클립보드"
    const val OTHERS_LABEL = "기타"

    /** 인식 완료 직후 캡슐 상태 문구(복사됨 배지·토스트 없이 다음 동작만 안내) */
    const val DONE_STATUS = "보낼 앱이나 클립보드를 누르세요"

    /**
     * [클립보드](고정 첫 번째) + 최근 앱 [limit]개([MruOps.clampLimit] 로 1~10 보정) + [기타].
     * 클립보드·기타는 최근 앱 개수에 들어가지 않는다.
     */
    fun chips(recent: List<AppTarget>, limit: Int): List<ShareChip> =
        listOf(ShareChip.Clipboard) +
            MruOps.visible(recent, limit).map { ShareChip.App(it) } +
            ShareChip.Others
}

object ClipboardAction {
    fun copy(sink: ClipboardSink, text: String): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false
        return runCatching { sink.copy("여보세요", clean) }.getOrDefault(false)
    }
}

/** SpeechRecognizer 결과를 모아 최종 텍스트를 정한다. */
class RecognizerText {
    private var partial: String = ""

    fun onPartial(raw: String?) {
        val t = raw?.trim().orEmpty()
        if (t.isNotEmpty()) partial = t
    }

    /** 최종 결과가 비어 있으면 마지막 부분 결과로 대신한다(기기별 편차 대비). */
    fun onFinal(raw: String?): String {
        val t = raw?.trim().orEmpty()
        return if (t.isNotEmpty()) t else partial
    }

    fun current(): String = partial

    fun reset() {
        partial = ""
    }
}
