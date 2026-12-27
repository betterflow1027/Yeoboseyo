package com.dogyeom.yeoboseyo.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.View
import androidx.core.content.ContextCompat
import com.dogyeom.yeoboseyo.R
import com.dogyeom.yeoboseyo.core.ColorMath
import com.dogyeom.yeoboseyo.core.DockWall
import com.dogyeom.yeoboseyo.core.MetaballGeometry
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 쫀득한 메타볼(구이) 버블을 그리는 전체 화면 오버레이 캔버스.
 *
 *  - **터치를 받지 않는다**(FLAG_NOT_TOUCHABLE) — 실제 터치 타깃은 기존 버블 크기의 작은 창 그대로다.
 *    그래서 다리가 아무리 길게 늘어나도 터치 영역이 커지거나 다른 화면 터치를 가로채지 않는다.
 *  - 벽에 붙어 있을 때(Docked): 화면 가장자리와 버블 사이에 오목한 베지어 필렛이 그려져 한 몸처럼 녹아 붙는다.
 *  - 끌어 떼는 중(Pull): 벽과 버블 사이의 액체 다리가 늘어나고(목이 가늘어지고 부착 각도가 벽 쪽으로 모임),
 *    임계 간격을 넘으면 서비스가 attached=false 로 바꿔 다리가 '톡' 끊어진 원형 버블로 그린다.
 *  - 착지 순간의 가로 찌그러짐·세로 늘어남(scaleX·scaleY)과 5초 꾹 누르기 진행 링을 같은 캔버스에 그린다.
 *  - 다이얼이 열려 있는 동안(dialOverlay)에는 본체·필렛을 숨기고 진행 링만 그린다(다이얼이 자기 중심 버블을 직접 그리므로).
 */
class BubbleMetaballView(context: Context) : View(context) {

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val blobPath = Path()
    private val ringRect = RectF()
    private val iconRect = Rect()
    private val micDrawable: Drawable? = ContextCompat.getDrawable(context, R.drawable.ic_stat_mic)?.mutate()

    // ── 서비스가 갱신하는 상태 ──────────────────────────────
    var accentColor: Int = Color.parseColor("#1F2937")
    var bodyAlpha: Float = 0.85f
    var radiusPx: Float = 0f
    var centerX: Float = 0f
    var centerY: Float = 0f
    var screenW: Float = 0f
    var attached: Boolean = true
    var wall: DockWall = DockWall.RIGHT
    var dockGapPx: Float = 0f
    var stretch: Float = 0f
    var fillet: Float = 1f
    var bodyScaleX: Float = 1f
    var bodyScaleY: Float = 1f
    var ringProgress: Float = 0f
    /** 다이얼이 열려 있는 동안: 본체·필렛은 다이얼이 직접 그리므로 진행 링만 그린다. */
    var dialOnly: Boolean = false

    fun setBodyStyle(accent: Int, alpha: Float, radius: Float) {
        if (accentColor == accent && bodyAlpha == alpha && radiusPx == radius) return
        accentColor = accent
        bodyAlpha = alpha
        radiusPx = radius
        invalidate()
    }

    fun setPosition(cx: Float, cy: Float) {
        if (centerX == cx && centerY == cy) return
        centerX = cx
        centerY = cy
        invalidate()
    }

    fun setDock(wall: DockWall, attached: Boolean, dockGap: Float, stretch: Float, fillet: Float) {
        if (this.wall == wall && this.attached == attached && dockGapPx == dockGap &&
            this.stretch == stretch && this.fillet == fillet
        ) return
        this.wall = wall
        this.attached = attached
        dockGapPx = dockGap
        this.stretch = stretch
        this.fillet = fillet
        invalidate()
    }

    fun setSquash(sx: Float, sy: Float) {
        if (bodyScaleX == sx && bodyScaleY == sy) return
        bodyScaleX = sx
        bodyScaleY = sy
        invalidate()
    }

    fun setHoldProgress(p: Float) {
        val c = p.coerceIn(0f, 1f)
        if (ringProgress == c) return
        ringProgress = c
        invalidate()
    }

    fun setDialOverlay(on: Boolean) {
        if (dialOnly == on) return
        dialOnly = on
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val r = radiusPx
        val w = if (screenW > 0f) screenW else width.toFloat()
        if (r <= 0f || w <= 0f) return
        val alpha = bodyAlpha.coerceIn(0f, 1f)
        if (!dialOnly && alpha > 0.01f) drawBody(canvas, r, w, alpha)
        if (ringProgress > 0f) drawHoldRing(canvas, r)
    }

    private fun drawBody(canvas: Canvas, r: Float, w: Float, alpha: Float) {
        val rx = r * bodyScaleX
        val ry = r * bodyScaleY
        buildBodyPath(blobPath, centerX, centerY, r, rx, ry, w)
        fillPaint.color = accentColor
        fillPaint.alpha = (Color.alpha(accentColor) * alpha).roundToInt().coerceIn(0, 255)
        canvas.drawPath(blobPath, fillPaint)
        strokePaint.color = OverlayColors.White60
        strokePaint.alpha = (0x66 * alpha).roundToInt().coerceIn(0, 255)
        strokePaint.strokeWidth = dp(2f)
        canvas.drawPath(blobPath, strokePaint)
        drawIcon(canvas, r, alpha)
    }

    /** 벽에 붙어 있으면 액체 필렛/다리를 포함한 메타볼 경로, 아니면 타원. */
    private fun buildBodyPath(path: Path, cx: Float, cy: Float, r: Float, rx: Float, ry: Float, w: Float) {
        path.reset()
        if (!attached || fillet < MIN_FILLET) {
            path.addOval(cx - rx, cy - ry, cx + rx, cy + ry, Path.Direction.CW)
            return
        }
        val blob = MetaballGeometry.blob(cx, r, w, wall, stretch, fillet)
        val sign = if (wall == DockWall.RIGHT) 1f else -1f
        // 벽 바깥으로 살짝 넘쳐(overhang) 화면 가장자리 1px 틈을 막는다 — 뷰 밖이라 잘려 보인다.
        val anchorX = if (sign > 0f) w + blob.overhangPx else -blob.overhangPx
        val phi = Math.toRadians(blob.attachAngleDeg.toDouble())
        val cosP = cos(phi).toFloat()
        val sinP = sin(phi).toFloat()
        // 원(타원) 위의 부착점 — 가로/세로 찌그러짐을 반영한다
        val qx = cx + sign * rx * cosP
        val qyTop = cy - ry * sinP
        val qyBot = cy + ry * sinP
        val neck = blob.neckHalfPx
        val c1x = anchorX - sign * blob.ctrlWallInsetPx
        val c2x = qx + sign * blob.ctrlBackPx * sinP
        val c2TopY = qyTop + blob.ctrlBackPx * cosP
        val c2BotY = qyBot - blob.ctrlBackPx * cosP

        // 1) 벽 위쪽 목 → 위 부착점 (오목한 필렛)
        path.moveTo(anchorX, cy - neck)
        path.cubicTo(c1x, cy - neck, c2x, c2TopY, qx, qyTop)
        // 2) 원호: 벽 반대쪽을 크게 돌아 위 부착점 → 아래 부착점 (0° = +x, 화면 기준 시계 방향이 +)
        val arcSweep = 360f - 2f * blob.attachAngleDeg
        val startDeg = if (sign > 0f) -blob.attachAngleDeg else 180f + blob.attachAngleDeg
        path.arcTo(cx - rx, cy - ry, cx + rx, cy + ry, startDeg, if (sign > 0f) -arcSweep else arcSweep, false)
        // 3) 아래 부착점 → 벽 아래쪽 목
        path.cubicTo(c2x, c2BotY, c1x, cy + neck, anchorX, cy + neck)
        path.close()
    }

    private fun drawIcon(canvas: Canvas, r: Float, alpha: Float) {
        val icon = micDrawable ?: return
        val half = r * 0.52f
        canvas.save()
        canvas.scale(bodyScaleX, bodyScaleY, centerX, centerY)
        runCatching {
            icon.setTint(ColorMath.onAccent(accentColor))
            icon.alpha = (255 * alpha).roundToInt().coerceIn(0, 255)
            iconRect.set(
                (centerX - half).roundToInt(), (centerY - half).roundToInt(),
                (centerX + half).roundToInt(), (centerY + half).roundToInt()
            )
            icon.bounds = iconRect
            icon.draw(canvas)
        }
        canvas.restore()
    }

    /** 5초 꾹 누르기 진행 링 — 버블 테두리 위에 얇게 차오른다(12시 방향 → 시계 방향). */
    private fun drawHoldRing(canvas: Canvas, r: Float) {
        val p = ringProgress.coerceIn(0f, 1f)
        val ringR = r + dp(1.5f)
        val stroke = dp(3f)
        val onAccent = ColorMath.onAccent(accentColor)
        // 밝은 배경·어두운 배경 모두에서 읽히도록 어두운 받침을 깐다
        ringPaint.strokeWidth = stroke + dp(1.8f)
        ringPaint.color = withAlpha(Color.BLACK, 0x38)
        canvas.drawCircle(centerX, centerY, ringR, ringPaint)
        // 트랙(아직 차지 않은 부분)
        ringPaint.strokeWidth = stroke
        ringPaint.color = withAlpha(onAccent, 0x4D)
        canvas.drawCircle(centerX, centerY, ringR, ringPaint)
        // 차오르는 진행 호
        ringRect.set(centerX - ringR, centerY - ringR, centerX + ringR, centerY + ringR)
        ringPaint.color = onAccent
        canvas.drawArc(ringRect, -90f, 360f * p, false, ringPaint)
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)

    private companion object {
        const val MIN_FILLET = 0.02f
    }
}
