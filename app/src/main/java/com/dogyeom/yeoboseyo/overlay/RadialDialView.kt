package com.dogyeom.yeoboseyo.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import com.dogyeom.yeoboseyo.core.ColorMath
import com.dogyeom.yeoboseyo.core.DialLayout
import com.dogyeom.yeoboseyo.core.DialSlot
import com.dogyeom.yeoboseyo.core.RadialDialGeometry
import com.dogyeom.yeoboseyo.core.ShareChip
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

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
 *  - 바깥쪽 빈 영역 · ✕ · 가운데 버블을 탭하면 닫는다.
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
    private val onDismiss: () -> Unit
) : View(context) {

    private companion object {
        const val CLOSE_RADIUS_DP = 14f
        const val CLOSE_TOUCH_DP = 22f
        const val CLOSE_GAP_DP = 20f
        const val GAP_DP = 8f
    }

    private var accent: Int = accentArgb
    private var messageText: String = message
    private var highlighted = -1
    private var downOnClose = false
    private var downOutside = false

    private val d: Float get() = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * d

    private val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(10f, 10f), 0f)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 11f * context.resources.displayMetrics.scaledDensity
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
    private val iconRect = Rect()

    private var cachedSl: StaticLayout? = null
    private var cachedMessageFor: String? = null
    private val micDrawable: Drawable? = androidx.core.content.ContextCompat
        .getDrawable(context, com.dogyeom.yeoboseyo.R.drawable.ic_stat_mic)?.mutate()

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

    /** 닫기 ✕ 배지 중심 — 버블(또는 말풍선) 아래. */
    private fun closeBadgeCenter(): PointF {
        val r = dp(CLOSE_RADIUS_DP)
        val bubble = speechBubbleRect()
        val half = max(layout.bubbleRadiusPx, bubble?.height()?.div(2f) ?: 0f)
        var y = layout.centerY + half + dp(CLOSE_GAP_DP) + r
        y = y.coerceIn(dp(24f), (layout.screenH - dp(26f)).coerceAtLeast(dp(24f)))
        val x = layout.centerX.coerceIn(dp(24f), (layout.screenW - dp(24f)).coerceAtLeast(dp(24f)))
        return PointF(x, y)
    }

    private fun isOnClose(x: Float, y: Float): Boolean {
        val c = closeBadgeCenter()
        return hypot(x - c.x, y - c.y) <= dp(CLOSE_TOUCH_DP)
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
                downOutside = false
                highlighted = if (hit >= 0) hit else -1
                if (hit < 0) {
                    if (isOnClose(x, y) || isOnCenter(x, y)) {
                        downOnClose = true
                    } else {
                        downOutside = RadialDialGeometry.isOutside(layout, x, y)
                    }
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (downOnClose) return true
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
                val close = downOnClose || isOnClose(x, y)
                val outside = downOutside
                highlighted = -1
                downOnClose = false
                downOutside = false
                invalidate()
                performClick()
                when {
                    hit >= 0 -> onSelect(hit)
                    close -> onDismiss()
                    outside -> onDismiss()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                highlighted = -1
                downOnClose = false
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
        drawSpeechBubble(canvas)
    }

    private fun drawGuideArcs(canvas: Canvas) {
        arcPaint.color = ColorMath.blend(accent, ColorMath.WHITE, 0.35f)
        arcPaint.alpha = 200
        arcPaint.strokeWidth = dp(1.6f)
        arcPaint.pathEffect = DashPathEffect(floatArrayOf(dp(7f), dp(7f)), 0f)
        val dirSign = if (layout.side == com.dogyeom.yeoboseyo.core.DialSide.LEFT) 1f else -1f
        val centerAngle = if (layout.side == com.dogyeom.yeoboseyo.core.DialSide.LEFT) 180f else 0f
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
            // 라벨(어두운 그림자 + 밝은 글자)
            val labelY = slot.y + r + dp(14f)
            labelPaint.isFakeBoldText = selected
            labelPaint.color = 0x99000000.toInt()
            canvas.drawText(entry.label, slot.x + dp(0.6f), labelY + dp(1.2f), labelPaint)
            labelPaint.color = if (selected) ColorMath.onDark(accent) else Color.parseColor("#F1F5F9")
            canvas.drawText(entry.label, slot.x, labelY, labelPaint)
        }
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
        val icon = micDrawable
        if (icon != null) {
            val half = (r * 0.52f)
            runCatching {
                icon.setTint(ColorMath.onAccent(accent))
                iconRect.set((cx - half).toInt(), (cy - half).toInt(), (cx + half).toInt(), (cy + half).toInt())
                icon.bounds = iconRect
                icon.draw(canvas)
            }
        }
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
