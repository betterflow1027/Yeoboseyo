package com.dogyeom.yeoboseyo.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import com.dogyeom.yeoboseyo.core.ColorMath
import com.dogyeom.yeoboseyo.core.DockBlob
import com.dogyeom.yeoboseyo.core.DockWall
import com.dogyeom.yeoboseyo.core.MetaballGeometry
import kotlin.math.roundToInt

/**
 * 쫀득한 메타볼(구이) 버블을 그리는 전체 화면 오버레이 캔버스 — v1.2.1.
 *
 *  - **터치를 받지 않는다**(FLAG_NOT_TOUCHABLE) — 실제 터치 타깃은 기존 버블 크기의 작은 창 그대로다.
 *    그래서 다리가 아무리 길게 늘어나도 터치 영역이 커지거나 다른 화면 터치를 가로채지 않는다.
 *  - 벽에 붙어 있을 때(Docked): 버블은 벽 가까이(중심 0.92R) 살짝 파고들고, 위/아래 어깨는 버블 원과
 *    벽 직선에 동시에 정확히 접하는 원호(G1 연속)로 이어져 **꺾임 없는 완만한 물방울 언덕**이 된다.
 *  - 본체·필렛은 **완전히 같은 단색의 단일 Path 를 한 번에 drawPath** 한다 — 도킹 상태에서 원형 테두리
 *    (rim/stroke)를 따로 그리지 않아 이음새가 없다(완전 매트).
 *  - 끌어 떼는 중(Pull): 같은 접선 원호 모델에서 목이 가늘어지며 액체 다리가 늘어나고,
 *    임계 간격을 넘으면 서비스가 attached=false 로 바꿔 '톡' 끊어진 원형 버블로 그린다.
 *  - 착지 순간의 가로 찌그러짐·세로 늘어남(scaleX·scaleY)과 5초 꾹 누르기 진행 링을 같은 캔버스에 그린다.
 *  - 다이얼이 열려 있는 동안(dialOnly)에는 본체·필렛을 숨기고 진행 링만 그린다(다이얼이 자기 중심 버블을 직접 그리므로).
 */
class BubbleMetaballView(context: Context) : View(context) {

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val blobPath = Path()
    private val pulsePath = Path()
    private val ringRect = RectF()

    // ── 서비스가 갱신하는 상태 ──────────────────────────────
    var accentColor: Int = Color.parseColor("#1F2937")
    var bodyAlpha: Float = 0.85f
    var radiusPx: Float = 0f
    var centerX: Float = 0f
    var centerY: Float = 0f
    var screenW: Float = 0f
    var attached: Boolean = true
    var wall: DockWall = DockWall.RIGHT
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

    fun setDock(wall: DockWall, attached: Boolean, stretch: Float, fillet: Float) {
        if (this.wall == wall && this.attached == attached &&
            this.stretch == stretch && this.fillet == fillet
        ) return
        this.wall = wall
        this.attached = attached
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
        fillPaint.color = accentColor
        fillPaint.alpha = (Color.alpha(accentColor) * alpha).roundToInt().coerceIn(0, 255)

        // 도킹/필렛 상태: 접선 원호 물방울 / 자유 상태: 타원(스쿼시 반영)
        val blob: DockBlob? = if (attached && fillet >= MIN_FILLET) {
            MetaballGeometry.blob(centerX, r, w, wall, stretch, fillet)
        } else null

        if (blob == null || blob.filletRadiusPx < MIN_FILLET_RADIUS || blob.attachAngleDeg < MIN_ATTACH_DEG) {
            // 자유 원(또는 필렛이 아직 자라지 않음) — 깔끔한 원형 본체, 테두리 없음
            blobPath.reset()
            blobPath.addOval(
                centerX - r * bodyScaleX, centerY - r * bodyScaleY,
                centerX + r * bodyScaleX, centerY + r * bodyScaleY,
                Path.Direction.CW
            )
            canvas.drawPath(blobPath, fillPaint)
        } else {
            // 벽·원·원호를 하나의 연속 경로로 — 단일 Path 를 같은 색으로 한 번에 채운다(이음새 0)
            val wallX = if (wall == DockWall.RIGHT) w else 0f
            canvas.save()
            // 착지 스쿼시는 벽 선을 축으로 — 벽에 붙은 기준선은 그대로 두고 몸만 눌린다(접선 연속 유지)
            canvas.scale(bodyScaleX, bodyScaleY, wallX, centerY)
            buildDockedPath(blobPath, r, blob)
            canvas.drawPath(blobPath, fillPaint)
            canvas.restore()
        }
        drawIcon(canvas, r, w, alpha, blob)
    }

    /**
     * 벽 → 위 필렛 원호 → 버블 원호 → 아래 필렛 원호 → 벽 을 잇는 하나의 닫힌 경로.
     * 모든 이음점에서 접선이 일치한다(G1): 벽 접점의 접선은 수직(벽과 나란함), 원 접점의 접선은 버블 원과 같다.
     */
    private fun buildDockedPath(path: Path, r: Float, blob: DockBlob) {
        path.reset()
        val rho = blob.filletRadiusPx
        val theta = blob.attachAngleDeg
        val h = blob.wallHalfPx
        val overhang = blob.overhangPx
        val cyTop = centerY - h   // 벽 위쪽 접점 y
        val cyBot = centerY + h   // 벽 아래쪽 접점 y
        val rRectL = centerX - r
        val rRectT = centerY - r
        val rRectR = centerX + r
        val rRectB = centerY + r
        val bubbleSweep = 360f - 2f * theta

        if (wall == DockWall.LEFT) {
            val anchorX = -overhang
            path.moveTo(anchorX, cyTop)
            path.lineTo(0f, cyTop)                                                        // 벽 직선(접선: 수직)
            // 위 필렛: 중심 (ρ, cyTop), 180° → θ (각도 감소 = 반시계)
            path.arcTo(0f, cyTop - rho, 2f * rho, cyTop + rho, 180f, theta - 180f, false)
            // 버블 원호: 180°+θ 에서 벽 반대쪽을 크게 돌아 180°-θ 로 (각도 증가 = 시계)
            path.arcTo(rRectL, rRectT, rRectR, rRectB, 180f + theta, bubbleSweep, false)
            // 아래 필렛: 중심 (ρ, cyBot), -θ → -180°
            path.arcTo(0f, cyBot - rho, 2f * rho, cyBot + rho, -theta, theta - 180f, false)
            path.lineTo(0f, cyBot)
            path.lineTo(anchorX, cyBot)
            path.close()
        } else {
            val w = if (screenW > 0f) screenW else width.toFloat()
            val anchorX = w + overhang
            path.moveTo(anchorX, cyTop)
            path.lineTo(w, cyTop)
            // 위 필렛: 중심 (W-ρ, cyTop), 0° → 180°-θ
            path.arcTo(w - 2f * rho, cyTop - rho, w, cyTop + rho, 0f, 180f - theta, false)
            // 버블 원호: -θ → -(360-2θ) (각도 감소 = 반시계, 왼쪽을 크게 돌아)
            path.arcTo(rRectL, rRectT, rRectR, rRectB, -theta, -bubbleSweep, false)
            // 아래 필렛: 중심 (W-ρ, cyBot), 180°+θ → 360°
            path.arcTo(w - 2f * rho, cyBot - rho, w, cyBot + rho, 180f + theta, 180f - theta, false)
            path.lineTo(w, cyBot)
            path.lineTo(anchorX, cyBot)
            path.close()
        }
    }

    /** 버블 안의 '보이스 펄스 라인' 아이콘(v1.2.1) — 배경이 밝으면 진한 색으로 자동 전환. */
    private fun drawIcon(canvas: Canvas, r: Float, w: Float, alpha: Float, blob: DockBlob?) {
        // 도킹 상태에서는 원 중심이 벽 쪽(0.92R)에 있어 아이콘이 벽에 쏠려 보이지 않게 살짝 안쪽으로 민다
        var icx = centerX
        if (blob != null && blob.attachAngleDeg >= MIN_ATTACH_DEG) {
            val inward = ICON_DOCK_INSET_FACTOR * r *
                (blob.attachAngleDeg / 90f).coerceIn(0f, 1f) * (1f - blob.stretch.coerceIn(0f, 1f))
            icx += if (wall == DockWall.LEFT) inward else -inward
        }
        canvas.save()
        if (blob != null) {
            val wallX = if (wall == DockWall.RIGHT) w else 0f
            canvas.scale(bodyScaleX, bodyScaleY, wallX, centerY)
        } else {
            canvas.scale(bodyScaleX, bodyScaleY, centerX, centerY)
        }
        iconPaint.color = ColorMath.iconOnAccent(accentColor)
        iconPaint.alpha = (255 * alpha).roundToInt().coerceIn(0, 255)
        iconPaint.strokeWidth = VoicePulseIcon.strokeWidth(r)
        VoicePulseIcon.buildPath(pulsePath, icx, centerY, r)
        canvas.drawPath(pulsePath, iconPaint)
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
        const val MIN_FILLET_RADIUS = 0.25f
        const val MIN_ATTACH_DEG = 0.5f
        /** 도킹 시 아이콘을 안쪽으로 미는 정도(반지름 대비). */
        const val ICON_DOCK_INSET_FACTOR = 0.06f
    }
}
