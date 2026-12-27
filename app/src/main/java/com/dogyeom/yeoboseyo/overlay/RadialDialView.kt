package com.dogyeom.yeoboseyo.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import com.dogyeom.yeoboseyo.core.ColorMath
import com.dogyeom.yeoboseyo.core.DialLayout
import com.dogyeom.yeoboseyo.core.DialSide
import com.dogyeom.yeoboseyo.core.DialSlot
import com.dogyeom.yeoboseyo.core.RadialDialGeometry
import com.dogyeom.yeoboseyo.core.ShareChip
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** 부채꼴 다이얼 위 한 항목(칩 + 라벨 + 아이콘). */
data class DialEntry(
    val chip: ShareChip,
    val label: String,
    val icon: Drawable?
)

/**
 * 초컴팩트 한 손 부채꼴 다이얼 오버레이 뷰(전체 화면 한 장).
 *  - 버블 중심에서 [DialLayout] 이 계산한 93dp 부채꼴 호 위에 항목을 그린다.
 *  - 아이콘을 톡 탭하거나, 엄지를 밀어 하이라이트한 뒤 손을 떼면 그 항목 선택.
 *  - 바깥쪽 빈 영역 · ✕ 를 탭하면 닫는다.
 *  - **v1.3.0**: 다이얼이 열린 뒤 가운데 버블(보이스 펄스 라인)을 한 번 더 탭하면 [onCenterTap]
 *    (설정 화면 바로 열기). 다이얼을 여는 첫 길게 누르기 터치의 UP 이 아니라, 열린 뒤의 새 DOWN→UP 탭만 받는다.
 *  - **v1.3.0 라벨 겹침 수정**: 비선택 아이템은 원형 아이콘만 깔끔하게 그리고, 손가락이 닿은(하이라이트된)
 *    항목 하나만 중심 버블 위 이름 배지로 강조한다 — 라벨이 아래 아이콘을 침범하지 않는다.
 *  - **v1.4.0 뒤로가기로 취소**: 다이얼 창은 열려 있는 동안에만 포커스를 받고(서비스가 FLAG_NOT_FOCUSABLE 없이 띄움),
 *    `dispatchKeyEvent` 의 KEYCODE_BACK(ACTION_UP) · API 33+ [OnBackInvokedCallback] 으로 [dismissDial] → 다이얼을 닫는다.
 *    닫히면 창 자체가 removeView 되므로 평소엔 다른 앱의 키 입력·뒤로가기를 전혀 방해하지 않는다.
 *  - **v1.5.0 4방향**: 상·하 도킹이면 부채꼴이 아래(DOWN)/위(UP) 반원으로 펼쳐지고, 닫기 ✕ 와 산책 ON/OFF 미니 버튼은
 *    부채꼴 축의 수직 양쪽(좌우 벽이면 위·아래, 상·하 벽이면 좌·우)에 놓여 어떤 칩과도 겹치지 않는다.
 *  - **v1.5.0 산책 미니 토글**: 닫기 ✕ 반대쪽 32dp 원형 버튼 — 탭하면 [onRoamTap] (혼자 산책 모드 즉시 ON/OFF).
 *    ON = 테마색 + 미니 타란툴라 글리프, OFF = 어두운 반투명.
 *  - 가운데 버블 위에 인식된 텍스트 말풍선이 붙는다.
 */
@android.annotation.SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class RadialDialView(
    context: Context,
    private val layout: DialLayout,
    private val entries: List<DialEntry>,
    accentArgb: Int,
    message: String,
    private val onSelect: (Int) -> Unit,
    private val onDismiss: () -> Unit,
    private val onCenterTap: () -> Unit = onDismiss,
    /** v1.5.0: 혼자 산책 모드 현재 상태 — 미니 버튼 색 구분에 쓴다. */
    roamEnabled: Boolean = false,
    private val onRoamTap: () -> Unit = {}
) : View(context) {

    private companion object {
        const val CLOSE_RADIUS_DP = RadialDialGeometry.CLOSE_RADIUS_DP
        const val CLOSE_TOUCH_DP = RadialDialGeometry.CLOSE_TOUCH_DP
        const val CLOSE_GAP_DP = RadialDialGeometry.CLOSE_GAP_DP
    }

    /** v1.4.0: API 33+ 예측형 뒤로가기 콜백 — 창에 붙는 동안만 등록한다. */
    private var backCallback: OnBackInvokedCallback? = null

    init {
        // v1.4.0: 뒤로가기 키를 받으려면 창이 포커스를 가져야 하고, 뷰가 터치 모드에서 포커스를 받을 수 있어야 한다
        isFocusable = true
        isFocusableInTouchMode = true
    }

    private var accent: Int = accentArgb
    private var messageText: String = message
    private var roamOn: Boolean = roamEnabled
    private var highlighted = -1
    private var downOnClose = false
    private var downOnCenter = false
    private var downOnRoam = false
    private var downOutside = false

    private val d: Float get() = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * d

    private val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(10f, 10f), 0f)
    }
    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = Color.WHITE
        textSize = 15f * context.resources.displayMetrics.scaledDensity
    }
    private val bubbleTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#111827")
        textSize = 13f * context.resources.displayMetrics.scaledDensity
    }
    /** v1.3.0: 선택(하이라이트)된 항목 이름 배지 글자. */
    private val selectionBadgeTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 13f * context.resources.displayMetrics.scaledDensity
        isFakeBoldText = true
    }
    private val iconRect = Rect()

    private var cachedSl: StaticLayout? = null
    private var cachedMessageFor: String? = null
    /** 중심 버블의 '보이스 펄스 라인' 아이콘(v1.2.1) — 버블 오버레이와 같은 글리프. */
    private val pulsePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val pulsePath = Path()

    fun setAccent(argb: Int) {
        if (accent == argb) return
        accent = argb
        invalidate()
    }

    // ── 레이아웃 계산 ────────────────────────────────────────

    private fun messageLayout(): StaticLayout? {
        if (messageText.isBlank()) return null
        if (cachedMessageFor == messageText && cachedSl != null) return cachedSl
        val maxTextW = min(dp(92f), layout.screenW - dp(48f)).coerceAtLeast(dp(48f))
        val sl = StaticLayout.Builder.obtain(
            messageText, 0, messageText.length, bubbleTextPaint, maxTextW.toInt()
        )
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(2)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setLineSpacing(0f, 1.05f)
            .setIncludePad(false)
            .build()
        cachedSl = sl
        cachedMessageFor = messageText
        return sl
    }

    /** 인식된 텍스트 말풍선 사각형 — 버블 자리(다이얼 중심)에 작게 띄운다. 슬롯(안쪽 72dp)을 침범하지 않는다. */
    private fun speechBubbleRect(): RectF? {
        val sl = messageLayout() ?: return null
        val padH = dp(12f)
        val padV = dp(8f)
        val maxW = min(dp(116f), layout.screenW - dp(24f)).coerceAtLeast(dp(70f))
        var textW = dp(24f)
        for (i in 0 until sl.lineCount) textW = max(textW, sl.getLineWidth(i))
        textW = min(textW, maxW - padH * 2)
        val w = textW + padH * 2
        val h = sl.height + padV * 2
        val left = (layout.centerX - w / 2f).coerceIn(dp(8f), (layout.screenW - dp(8f) - w).coerceAtLeast(dp(8f)))
        val top = (layout.centerY - h / 2f).coerceIn(dp(8f), (layout.screenH - dp(8f) - h).coerceAtLeast(dp(8f)))
        return RectF(left, top, left + w, top + h)
    }

    /** 닫기 ✕ 배지 중심 — v1.5.0: 부채꼴 축의 수직 양쪽 중 한 쪽(좌우 벽이면 아래, 상·하 벽이면 오른쪽). */
    private fun closeBadgeCenter(): PointF {
        val bubble = speechBubbleRect()
        val halfH = max(layout.bubbleRadiusPx, bubble?.height()?.div(2f) ?: 0f)
        val halfW = max(layout.bubbleRadiusPx, bubble?.width()?.div(2f) ?: 0f)
        val (x, y) = RadialDialGeometry.closeBadgeCenter(layout, d, halfH, halfW)
        return PointF(x, y)
    }

    /** v1.5.0 산책 ON/OFF 미니 버튼 중심 — 닫기 ✕ 의 정반대쪽. */
    private fun roamBadgeCenter(): PointF {
        val bubble = speechBubbleRect()
        val halfH = max(layout.bubbleRadiusPx, bubble?.height()?.div(2f) ?: 0f)
        val halfW = max(layout.bubbleRadiusPx, bubble?.width()?.div(2f) ?: 0f)
        val (x, y) = RadialDialGeometry.roamBadgeCenter(layout, d, halfH, halfW)
        return PointF(x, y)
    }

    private fun isOnClose(x: Float, y: Float): Boolean {
        val c = closeBadgeCenter()
        return hypot(x - c.x, y - c.y) <= dp(CLOSE_TOUCH_DP)
    }

    private fun isOnRoam(x: Float, y: Float): Boolean {
        val c = roamBadgeCenter()
        return hypot(x - c.x, y - c.y) <= dp(RadialDialGeometry.ROAM_TOUCH_DP)
    }

    private fun isOnCenter(x: Float, y: Float): Boolean =
        messageText.isBlank() &&
            hypot(x - layout.centerX, y - layout.centerY) <= layout.bubbleRadiusPx + dp(4f)

    // ── 터치 ────────────────────────────────────────────────

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        val slop = dp(RadialDialGeometry.HIT_SLOP_DP)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val hit = RadialDialGeometry.hitTest(layout, x, y, slop)
                downOnClose = false
                downOnCenter = false
                downOnRoam = false
                downOutside = false
                highlighted = if (hit >= 0) hit else -1
                if (hit < 0) {
                    if (isOnCenter(x, y)) {
                        // v1.3.0: 가운데 버블 탭 → 설정 화면 바로 열기(설정 토글 ON 시)
                        downOnCenter = true
                    } else if (isOnClose(x, y)) {
                        downOnClose = true
                    } else if (isOnRoam(x, y)) {
                        // v1.5.0: 산책 ON/OFF 미니 버튼
                        downOnRoam = true
                    } else {
                        downOutside = RadialDialGeometry.isOutside(layout, x, y)
                    }
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (downOnClose) return true
                if (downOnRoam) {
                    if (!isOnRoam(x, y)) downOnRoam = false
                    return true
                }
                if (downOnCenter) {
                    // 손가락이 중심 버블 밖으로 벗어나면 중심 탭 취소
                    if (!isOnCenter(x, y)) downOnCenter = false
                    return true
                }
                val hit = RadialDialGeometry.hitTest(layout, x, y, slop + dp(2f))
                if (hit >= 0) {
                    if (highlighted != hit) {
                        highlighted = hit
                        invalidate()
                    }
                    downOutside = false
                } else if (highlighted != -1 && RadialDialGeometry.hitTest(layout, x, y, slop + dp(8f)) < 0) {
                    // 엄지를 밀다 항목 사이로 벗어나면 하이라이트 해제(손을 떼면 아무 것도 하지 않음)
                    highlighted = -1
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                val hit = highlighted
                val close = downOnClose || (!downOnCenter && !downOnRoam && isOnClose(x, y))
                val center = downOnCenter && isOnCenter(x, y)
                val roam = downOnRoam && isOnRoam(x, y)
                val outside = downOutside
                highlighted = -1
                downOnClose = false
                downOnCenter = false
                downOnRoam = false
                downOutside = false
                invalidate()
                performClick()
                when {
                    hit >= 0 -> onSelect(hit)
                    center -> onCenterTap()
                    roam -> onRoamTap()
                    close -> onDismiss()
                    outside -> onDismiss()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                highlighted = -1
                downOnClose = false
                downOnCenter = false
                downOnRoam = false
                downOutside = false
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    // ── v1.4.0 뒤로가기로 취소 ──────────────────────────────

    /** 뒤로가기 → 다이얼 닫기(서비스가 넘긴 onDismiss = closeDial). 항상 true 로 소비한다. */
    fun dismissDial(): Boolean {
        onDismiss()
        return true
    }

    /**
     * v1.4.0: 시스템 뒤로가기(KEYCODE_BACK)를 받으면 다이얼을 닫는다.
     * DOWN 은 다른 기본 처리(앱 종료 등)로 새지 않게 소비만 하고, UP 에서 실제로 닫는다.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP) dismissDial()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        requestFocus()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // 예측형 뒤로가기(targetSdk 35)에서도 KEYCODE_BACK 대신 이 콜백으로 뒤로가기가 온다
            val dispatcher = findOnBackInvokedDispatcher()
            val cb = OnBackInvokedCallback { dismissDial() }
            if (dispatcher != null) {
                runCatching {
                    dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb)
                    backCallback = cb
                }
            }
        }
    }

    override fun onDetachedFromWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backCallback?.let { cb ->
                runCatching { findOnBackInvokedDispatcher()?.unregisterOnBackInvokedCallback(cb) }
            }
            backCallback = null
        }
        super.onDetachedFromWindow()
    }

    // ── 그리기 ────────────────────────────────────────────

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        canvas.drawColor(Color.argb(112, 0, 0, 0))
        drawGuideArcs(canvas)
        drawSlots(canvas)
        drawCenterBubble(canvas)
        drawCloseBadge(canvas)
        drawRoamBadge(canvas)
        drawSpeechBubble(canvas)
        drawSelectionBadge(canvas)
    }

    private fun drawGuideArcs(canvas: Canvas) {
        arcPaint.color = ColorMath.blend(accent, ColorMath.WHITE, 0.35f)
        arcPaint.alpha = 200
        arcPaint.strokeWidth = dp(1.6f)
        arcPaint.pathEffect = DashPathEffect(floatArrayOf(dp(7f), dp(7f)), 0f)
        // v1.5.0 4방향: 펼침 방향(LEFT/RIGHT/UP/DOWN)에 맞는 중심 각도·부호
        val dirSign = RadialDialGeometry.dirSignFor(layout.side)
        val centerAngle = RadialDialGeometry.centerAngleFor(layout.side)
        val startAngle = centerAngle + dirSign * (layout.sweepDeg / 2f)
        val arcSweep = -dirSign * layout.sweepDeg
        val radiiDp = if (layout.twoRing) {
            listOf(RadialDialGeometry.BASE_RADIUS_DP, RadialDialGeometry.OUTER_RING_RADIUS_DP)
        } else {
            listOf(RadialDialGeometry.BASE_RADIUS_DP)
        }
        for (rDp in radiiDp) {
            val r = dp(rDp)
            val rect = RectF(layout.centerX - r, layout.centerY - r, layout.centerX + r, layout.centerY + r)
            canvas.drawArc(rect, startAngle, arcSweep, false, arcPaint)
        }
    }

    private fun drawSlots(canvas: Canvas) {
        val r = layout.itemRadiusPx
        val iconHalf = dp(13f)
        for (slot in layout.slots) {
            val entry = entries.getOrNull(slot.index) ?: continue
            val selected = slot.index == highlighted
            // 그림자
            circlePaint.color = 0x33000000
            canvas.drawCircle(slot.x, slot.y + dp(1.5f), r + dp(1f), circlePaint)
            // 원
            circlePaint.color = if (selected) accent else Color.WHITE
            canvas.drawCircle(slot.x, slot.y, if (selected) r + dp(2f) else r, circlePaint)
            if (selected) {
                ringPaint.color = Color.WHITE
                ringPaint.strokeWidth = dp(2.5f)
                canvas.drawCircle(slot.x, slot.y, r + dp(2f), ringPaint)
            }
            // 아이콘
            val icon = entry.icon
            if (icon != null) {
                val tint = when {
                    entry.chip is ShareChip.App -> null
                    selected -> ColorMath.onAccent(accent)
                    entry.chip is ShareChip.Others -> OverlayColors.OthersIcon
                    else -> ColorMath.ink(accent)
                }
                runCatching {
                    if (tint != null) icon.setTint(tint) else icon.clearColorFilter()
                    iconRect.set(
                        (slot.x - iconHalf).toInt(), (slot.y - iconHalf).toInt(),
                        (slot.x + iconHalf).toInt(), (slot.y + iconHalf).toInt()
                    )
                    icon.bounds = iconRect
                    icon.draw(canvas)
                }
            } else {
                // 아이콘이 없으면 라벨 첫 글자를 동그라미 안에 그린다
                badgeTextPaint.color = if (selected) ColorMath.onAccent(accent) else Color.parseColor("#374151")
                badgeTextPaint.textSize = 15f * resources.displayMetrics.scaledDensity
                val fm = badgeTextPaint.fontMetrics
                val baseY = slot.y - (fm.ascent + fm.descent) / 2f
                canvas.drawText(entry.label.take(1), slot.x, baseY, badgeTextPaint)
            }
            // v1.3.0: 비선택 아이템 아래 라벨을 상시로 그리지 않는다 — 아래 아이콘을 가리던 겹침 제거.
            // 선택된 항목의 전체 이름은 중심 버블 위 이름 배지([drawSelectionBadge])로 또렷하게 보여 준다.
        }
    }

    /**
     * v1.3.0: 선택(하이라이트)된 항목 하나의 이름을 중심 버블(또는 말풍선) 바로 위 알약 배지로 강조한다.
     * 부채꼴 아이콘들은 중심에서 위/아래 ±70° 안쪽에만 있으므로 위쪽 배지와 겹치지 않는다.
     */
    private fun drawSelectionBadge(canvas: Canvas) {
        val index = highlighted
        if (index < 0) return
        val entry = entries.getOrNull(index) ?: return
        val label = entry.label
        if (label.isBlank()) return
        val dm = resources.displayMetrics
        selectionBadgeTextPaint.textSize = 13f * dm.scaledDensity
        val maxTextW = (layout.screenW - dp(2f * RadialDialGeometry.BADGE_SCREEN_MARGIN_DP + 32f)).coerceAtLeast(dp(60f))
        val textW = min(selectionBadgeTextPaint.measureText(label), maxTextW)
        val padH = dp(14f)
        val badgeH = dp(30f)
        val badgeW = textW + padH * 2f
        val bubble = speechBubbleRect()
        val centerHalf = max(layout.bubbleRadiusPx, bubble?.height()?.div(2f) ?: 0f)
        val (bx, by) = RadialDialGeometry.selectionBadgeCenter(layout, badgeW, badgeH, dm.density, centerHalf)
        val rect = RectF(bx - badgeW / 2f, by - badgeH / 2f, bx + badgeW / 2f, by + badgeH / 2f)
        // 그림자 + 알약 배지(테마 포인트 색)
        circlePaint.color = 0x40000000
        canvas.drawRoundRect(RectF(rect.left, rect.top + dp(1.5f), rect.right, rect.bottom + dp(1.5f)), badgeH / 2f, badgeH / 2f, circlePaint)
        circlePaint.color = accent
        canvas.drawRoundRect(rect, badgeH / 2f, badgeH / 2f, circlePaint)
        ringPaint.color = OverlayColors.White60
        ringPaint.strokeWidth = dp(1.2f)
        canvas.drawRoundRect(rect, badgeH / 2f, badgeH / 2f, ringPaint)
        // 글자(넘치면 말줄임)
        val shown = TextUtils.ellipsize(label, selectionBadgeTextPaint, textW, TextUtils.TruncateAt.END).toString()
        selectionBadgeTextPaint.color = ColorMath.onAccent(accent)
        val fm = selectionBadgeTextPaint.fontMetrics
        val baseY = by - (fm.ascent + fm.descent) / 2f
        canvas.drawText(shown, bx, baseY, selectionBadgeTextPaint)
    }

    private fun drawCenterBubble(canvas: Canvas) {
        // 인식된 텍스트가 있으면 중심에는 말풍선이 그려지고, 없으면(길게 누르기) 마이크 버블을 그린다
        if (messageText.isNotBlank()) return
        val cx = layout.centerX
        val cy = layout.centerY
        val r = layout.bubbleRadiusPx
        circlePaint.color = 0x33000000
        canvas.drawCircle(cx, cy + dp(2f), r + dp(1f), circlePaint)
        circlePaint.color = accent
        canvas.drawCircle(cx, cy, r, circlePaint)
        ringPaint.color = OverlayColors.White60
        ringPaint.strokeWidth = dp(2f)
        canvas.drawCircle(cx, cy, r, ringPaint)
        pulsePaint.color = ColorMath.iconOnAccent(accent)
        pulsePaint.strokeWidth = VoicePulseIcon.strokeWidth(r)
        VoicePulseIcon.buildPath(pulsePath, cx, cy, r)
        canvas.drawPath(pulsePath, pulsePaint)
    }

    private fun drawCloseBadge(canvas: Canvas) {
        val c = closeBadgeCenter()
        val r = dp(CLOSE_RADIUS_DP)
        circlePaint.color = 0xCC111827.toInt()
        canvas.drawCircle(c.x, c.y, r, circlePaint)
        ringPaint.color = OverlayColors.White30
        ringPaint.strokeWidth = dp(1.2f)
        canvas.drawCircle(c.x, c.y, r, ringPaint)
        badgeTextPaint.color = Color.WHITE
        badgeTextPaint.textSize = 14f * resources.displayMetrics.scaledDensity
        val fm = badgeTextPaint.fontMetrics
        val baseY = c.y - (fm.ascent + fm.descent) / 2f
        canvas.drawText("✕", c.x, baseY, badgeTextPaint)
    }

    /**
     * v1.5.0 산책 ON/OFF 미니 버튼 — 32dp 원형.
     *  - ON: 테마 포인트 색 배경 + 반짝이는 흰 테 — 미니 타란툴라 글리프.
     *  - OFF: 어두운 반투명 배경 + 흰 테두리.
     */
    private fun drawRoamBadge(canvas: Canvas) {
        val c = roamBadgeCenter()
        val r = dp(RadialDialGeometry.ROAM_RADIUS_DP)
        if (roamOn) {
            circlePaint.color = 0x55000000
            canvas.drawCircle(c.x, c.y + dp(1.5f), r + dp(2.5f), circlePaint)
            circlePaint.color = accent
            canvas.drawCircle(c.x, c.y, r, circlePaint)
            ringPaint.color = Color.WHITE
            ringPaint.strokeWidth = dp(2.4f)
            canvas.drawCircle(c.x, c.y, r, ringPaint)
        } else {
            circlePaint.color = 0xCC111827.toInt()
            canvas.drawCircle(c.x, c.y, r, circlePaint)
            ringPaint.color = OverlayColors.White30
            ringPaint.strokeWidth = dp(1.2f)
            canvas.drawCircle(c.x, c.y, r, ringPaint)
        }
        // 미니 타란툴라 글리프 — 두흉부·복부 두 원 + 좌우 4쌍 다리
        val glyph = if (roamOn) ColorMath.onAccent(accent) else Color.WHITE
        circlePaint.color = glyph
        canvas.drawCircle(c.x, c.y + dp(1.6f), dp(3.0f), circlePaint)
        canvas.drawCircle(c.x, c.y - dp(2.6f), dp(2.2f), circlePaint)
        ringPaint.color = glyph
        ringPaint.strokeWidth = dp(1.2f)
        for (sign in intArrayOf(-1, 1)) {
            for (k in 0..3) {
                val a = Math.toRadians((-62f + 42f * k).toDouble())
                val lx = c.x + sign * dp(2.0f)
                val ly = c.y + dp(1.0f) + (k - 1.5f) * dp(1.0f)
                val ex = lx + sign * dp(5.4f) * cos(a).toFloat()
                val ey = ly + dp(5.4f) * sin(a).toFloat()
                canvas.drawLine(lx, ly, ex, ey, ringPaint)
            }
        }
    }

    private fun drawSpeechBubble(canvas: Canvas) {
        val rect = speechBubbleRect() ?: return
        val sl = messageLayout() ?: return
        val radius = dp(14f)
        circlePaint.color = 0xF7FFFFFF.toInt()
        canvas.drawRoundRect(rect, radius, radius, circlePaint)
        // 말풍선 꼬리(아래쪽)
        val cx = layout.centerX.coerceIn(rect.left + dp(18f), rect.right - dp(18f))
        val tail = android.graphics.Path()
        tail.moveTo(cx - dp(6f), rect.bottom - dp(1f))
        tail.lineTo(cx + dp(6f), rect.bottom - dp(1f))
        tail.lineTo(cx, rect.bottom + dp(7f))
        tail.close()
        canvas.drawPath(tail, circlePaint)
        canvas.save()
        canvas.translate(rect.left + dp(12f), rect.top + dp(8f))
        sl.draw(canvas)
        canvas.restore()
    }
}
