package com.dogyeom.yeoboseyo.core

/** 선택된 입력창에 받아쓴 글을 끼워 넣은 결과(새 텍스트 + 커서 위치). */
data class TextInsertPlan(val text: String, val cursor: Int)

/**
 * v1.5.4 접근성 기반 '선택된 입력창 자동 입력' — 순수 텍스트 합성 로직 + 설정 문구 계약.
 * 안드로이드 의존 없음(JVM 단위 테스트 대상).
 */
object AutoInputOps {
    /** 자동 입력 성공 시 조용한 확인 캡슐 문구. */
    const val CONFIRM_TEXT = "입력창에 넣었어요 ✓"
    /** 설정 화면 상태 배지. */
    const val STATUS_GRANTED = "허용됨"
    const val STATUS_NEEDED = "권한 필요"
    /** 권한이 꺼져 있을 때 Settings.ACTION_ACCESSIBILITY_SETTINGS 를 여는 버튼. */
    const val PERMISSION_BUTTON_LABEL = "접근성 허용하러 가기"
    /** 설정 카드 제목·한 줄 안내. */
    const val SETTING_TITLE = "선택된 입력창에 바로 넣기"
    const val SETTING_GUIDE = "카톡·문자·검색창에 커서가 있을 때 말하면 바로 쏙! 들어가요."
    /** 확인 캡슐이 머무는 시간(ms) — 잠깐 보이고 바로 대기 복귀. */
    const val CONFIRM_CAPSULE_MS = 1100L

    /**
     * 기존 텍스트와 선택 영역(커서)을 존중해 [insert] 를 끼워 넣는다.
     *  - 선택 영역이 있으면(selStart ≠ selEnd) 그 구간을 [insert] 로 대체한다.
     *  - 선택이 없으면 커서 위치(selStart)에 끼워 넣는다.
     *  - selStart/selEnd 가 -1 이거나 범위 밖이면 안전하게 텍스트 끝에 붙인다.
     */
    fun composeInsert(existing: String, selStart: Int, selEnd: Int, insert: String): TextInsertPlan {
        val len = existing.length
        val a = if (selStart in 0..len) selStart else len
        val b = if (selEnd in 0..len) selEnd else a
        val s = minOf(a, b)
        val e = maxOf(a, b)
        val out = existing.substring(0, s) + insert + existing.substring(e)
        return TextInsertPlan(out, (s + insert.length).coerceIn(0, out.length))
    }

    /** 자동 입력으로 보낼지 — 설정 ON + 접근성 서비스 활성 + 편집 가능한 포커스 입력창이 모두 참일 때. */
    fun canAutoInsert(enabled: Boolean, serviceActive: Boolean, focusedEditable: Boolean): Boolean =
        enabled && serviceActive && focusedEditable
}
