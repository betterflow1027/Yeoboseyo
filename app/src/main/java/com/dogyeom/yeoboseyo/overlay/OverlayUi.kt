package com.dogyeom.yeoboseyo.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.content.ComponentName
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.animation.LinearInterpolator
import com.dogyeom.yeoboseyo.core.AppTarget
import kotlin.math.sin

/** 오버레이 화면 공통 색. */
object OverlayColors {
    val Green = Color.parseColor("#22C55E")
    val GreenSoft = Color.parseColor("#86EFAC")
    val CapsuleBg = Color.parseColor("#F21C2127")
    val ChipBg = Color.WHITE
    val ChipText = Color.parseColor("#1F2937")
    val TextMain = Color.parseColor("#F8FAFC")
    val TextDim = Color.parseColor("#9CA3AF")
    val ButtonDark = Color.parseColor("#334155")
    val GreenInk = Color.parseColor("#0B1F12")
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

fun roundedBg(color: Int, radiusPx: Float, strokeColor: Int? = null, strokeWidthPx: Int = 0): GradientDrawable =
    GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(color)
        cornerRadius = radiusPx
        if (strokeColor != null && strokeWidthPx > 0) {
            setStroke(strokeWidthPx, strokeColor)
        }
    }

fun ringCircleBg(fill: Int, ringColor: Int, ringWidthPx: Int): GradientDrawable =
    GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(fill)
        setStroke(ringWidthPx, ringColor)
    }

/** 실시간 음성 파형(5개 막대). 듣는 중일 때만 움직인다. */
class WaveformView(context: Context) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = OverlayColors.Green
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }
    private var active = false
    private var phase = 0f
    private var level = 0.35f
    private val bars = 5

    private val animator: ValueAnimator = ValueAnimator.ofFloat(0f, (2 * Math.PI).toFloat()).apply {
        duration = 900L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { anim ->
            phase = anim.animatedValue as Float
            invalidate()
        }
    }

    fun setActive(on: Boolean) {
        if (active == on) return
        active = on
        if (on) animator.start() else {
            animator.cancel()
            invalidate()
        }
    }

    /** onRmsChanged 로 들어오는 dB(대략 -2~10)를 0.15~1 높이로 바꾼다. */
    fun setLevel(rmsDb: Float) {
        level = ((rmsDb + 2f) / 12f).coerceIn(0.15f, 1f)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val bw = context.dp(3).toFloat()
        paint.strokeWidth = bw
        val gap = ((w - bw) / (bars - 1)).coerceAtLeast(1f)
        for (i in 0 until bars) {
            val x = bw / 2f + i * gap
            val amp = if (active) {
                val s = sin(phase + i * 1.15f) * 0.5f + 0.5f
                (0.25f + 0.75f * s * level).coerceIn(0.2f, 1f)
            } else {
                when (i) {
                    0, 4 -> 0.3f
                    1, 3 -> 0.55f
                    else -> 0.8f
                }
            }
            val half = h * amp / 2f
            canvas.drawLine(x, h / 2f - half, x, h / 2f + half, paint)
        }
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }
}

/** 최근 공유 앱 아이콘·이름 조회(Android 11+ 패키지 가시성은 매니페스트 <queries> 로 확보). */
object AppInfoLoader {
    data class Info(val icon: Drawable?, val label: String)

    fun load(context: Context, target: AppTarget): Info {
        val pm = context.packageManager
        var icon: Drawable? = null
        var label: String? = null
        if (!target.className.isNullOrEmpty()) {
            try {
                val ai = pm.getActivityInfo(ComponentName(target.packageName, target.className), 0)
                icon = ai.loadIcon(pm)
                label = ai.loadLabel(pm)?.toString()
            } catch (_: Exception) {
            }
        }
        if (icon == null || label.isNullOrBlank()) {
            try {
                val app = pm.getApplicationInfo(target.packageName, 0)
                if (icon == null) icon = app.loadIcon(pm)
                if (label.isNullOrBlank()) label = app.loadLabel(pm)?.toString()
            } catch (_: Exception) {
            }
        }
        return Info(icon, label?.takeIf { it.isNotBlank() } ?: target.packageName.substringAfterLast('.'))
    }
}
