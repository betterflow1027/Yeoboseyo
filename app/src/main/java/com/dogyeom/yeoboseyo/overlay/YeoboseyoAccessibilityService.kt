package com.dogyeom.yeoboseyo.overlay

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.dogyeom.yeoboseyo.core.AutoInputOps

/**
 * v1.5.4 선택된 입력창 자동 입력 — 접근성 서비스.
 *
 * ⚠️ v1.5.5: Google Play 프로텍트 차단(`기기 보호를 위해 앱 차단됨`) 대응으로 **비활성화**했다.
 *  - AndroidManifest.xml 에서 이 서비스 선언(BIND_ACCESSIBILITY_SERVICE · AccessibilityService 인텐트 · meta-data)을 제거했고,
 *    res/xml/accessibility_service_config.xml 과 관련 문자열도 삭제했다.
 *  - AutoInputOps.ACCESSIBILITY_ENABLED = false 라서 FloatingBubbleService 도 이 서비스를 절대 호출하지 않는다.
 *  - 향후 다시 켜려면: 이 클래스 그대로 두고, 매니페스트에 `service` 선언·권한·인텐트 필터·meta-data,
 *    res/xml/accessibility_service_config.xml, 문자열을 되돌린 뒤 ACCESSIBILITY_ENABLED = true 로 바꾼다.
 *
 *  - 설정에서 사용자가 직접 켠 경우에만 동작한다(`Settings.ACTION_ACCESSIBILITY_SETTINGS`).
 *  - 받는 이벤트: 포커스·텍스트 선택·창 상태 변경 알림만(typeViewFocused · typeViewTextSelectionChanged ·
 *    typeWindowStateChanged). [onAccessibilityEvent] 에서는 아무 내용도 읽지도 저장하지도 않는다.
 *  - 실제 사용: 여보세요 STT 가 끝난 순간 [FloatingBubbleService] 가 [insertIntoFocusedInput] 를 부르면
 *    포커스된 편집 가능한 입력창(`isEditable == true`)을 찾아 기존 텍스트·커서 위치를 존중해 받아쓴 글을 끼워 넣는다.
 *    1) `ACTION_SET_TEXT` 로 안전하게 조합 → 2) 실패하면 클립보드 + `ACTION_PASTE` 폴백.
 *  - 입력창이 없거나 편집 불가면 false 를 돌려주고, 서비스는 기존처럼 부채꼴 다이얼로 넘어간다.
 */
class YeoboseyoAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        runCatching {
            // XML 설정(accessibility_service_config.xml)의 나머지 필드는 그대로 두고 이벤트 종류만 맞춘다
            val info = serviceInfo ?: return@runCatching
            info.eventTypes = AccessibilityEvent.TYPE_VIEW_FOCUSED or
                AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED or
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            info.flags = info.flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            serviceInfo = info
        }
        activeInstance = this
    }

    /** 알림만 받는다 — 입력 내용은 여기서 읽거나 저장하지 않는다. */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        if (activeInstance === this) activeInstance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (activeInstance === this) activeInstance = null
        super.onDestroy()
    }

    /**
     * 지금 편집 가능한 포커스 입력창이 있는지 — 캡슐을 닫기 전에 확인하는 용도.
     * (다른 앱 위에 캡슐 창이 떠 있어도 상호작용 창 전체를 살펴 아래 앱의 입력창을 찾는다.)
     */
    fun hasFocusedEditableInput(): Boolean = findFocusedEditable() != null

    /**
     * 포커스된 편집 가능한 입력창에 [text] 를 끼워 넣는다.
     *  - 기존 텍스트와 커서/선택 영역을 존중([AutoInputOps.composeInsert]).
     *  - 성공하면 true, 입력창이 없거나 쓰지 못하면 false(→ 다이얼 fallback).
     */
    fun insertIntoFocusedInput(text: String): Boolean {
        if (text.isEmpty()) return false
        val node = findFocusedEditable() ?: return false
        val existing = runCatching { node.text?.toString() ?: "" }.getOrDefault("")
        val selStart = runCatching { node.textSelectionStart }.getOrDefault(-1)
        val selEnd = runCatching { node.textSelectionEnd }.getOrDefault(-1)
        val plan = AutoInputOps.composeInsert(existing, selStart, selEnd, text)

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, plan.text)
        }
        val setOk = runCatching { node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) }.getOrDefault(false)
        if (setOk) {
            // 커서를 넣은 글자 바로 뒤로 옮긴다(실패해도 무해)
            runCatching {
                val sel = Bundle().apply {
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, plan.cursor)
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, plan.cursor)
                }
                node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, sel)
            }
            return true
        }
        return pasteFallback(node, text)
    }

    /** ACTION_SET_TEXT 실패 시 클립보드에 넣고 ACTION_PASTE 폴백. */
    private fun pasteFallback(node: AccessibilityNodeInfo, text: String): Boolean {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
        val copied = runCatching {
            cm.setPrimaryClip(ClipData.newPlainText("여보세요", text))
            true
        }.getOrDefault(false)
        if (!copied) return false
        return runCatching { node.performAction(AccessibilityNodeInfo.ACTION_PASTE) }.getOrDefault(false)
    }

    /** 포커스된 편집 가능한 입력창 찾기 — 1) 서비스 포커스 → 2) 상호작용 창 전체 트리 탐색. */
    private fun findFocusedEditable(): AccessibilityNodeInfo? {
        val focus = runCatching { findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()
        if (focus != null && focus.isEditable && focus.isEnabled) return focus

        val roots = ArrayList<AccessibilityNodeInfo>()
        val windowList = runCatching { windows }.getOrNull()
        if (windowList != null) {
            for (w in windowList) {
                val root = runCatching { w.root }.getOrNull() ?: continue
                roots.add(root)
            }
        }
        runCatching { rootInActiveWindow }.getOrNull()?.let { active ->
            if (roots.none { it == active }) roots.add(active)
        }
        var fallback: AccessibilityNodeInfo? = null
        for (root in roots) {
            val found = findEditableInTree(root, 0) ?: continue
            if (found.isFocused) return found
            if (fallback == null) fallback = found
        }
        return fallback
    }

    /** 트리에서 편집 가능·활성 노드 탐색(포커스된 것을 우선, 최대 깊이 제한). */
    private fun findEditableInTree(node: AccessibilityNodeInfo, depth: Int): AccessibilityNodeInfo? {
        if (depth > MAX_TREE_DEPTH) return null
        var candidate: AccessibilityNodeInfo? = null
        if (node.isEditable && node.isEnabled) {
            if (node.isFocused) return node
            candidate = node
        }
        val count = runCatching { node.childCount }.getOrDefault(0)
        for (i in 0 until count) {
            val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
            val found = findEditableInTree(child, depth + 1) ?: continue
            if (found.isFocused) return found
            if (candidate == null) candidate = found
        }
        return candidate
    }

    companion object {
        private const val MAX_TREE_DEPTH = 24

        /** 서비스가 연결돼 있는 동안의 인스턴스 — STT 완료 순간에만 사용한다. */
        @Volatile
        var activeInstance: YeoboseyoAccessibilityService? = null
            private set

        fun isActive(): Boolean = activeInstance != null

        /** 시스템 설정(접근성)에 이 서비스가 켜져 있는지 — 설정 화면 상태 배지용. */
        fun isEnabledInSettings(context: Context): Boolean {
            val cn = ComponentName(context.packageName, YeoboseyoAccessibilityService::class.java.name)
            val raw = runCatching {
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                )
            }.getOrNull() ?: return false
            return raw.split(':').any {
                it.equals(cn.flattenToString(), ignoreCase = true) ||
                    it.equals(cn.flattenToShortString(), ignoreCase = true)
            }
        }

        /** 접근성 설정 화면을 바로 연다 — `접근성 허용하러 가기` 버튼. */
        fun openAccessibilitySettings(context: Context) {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }
}
