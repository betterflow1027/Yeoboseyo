package com.dogyeom.yeoboseyo.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import com.dogyeom.yeoboseyo.R
import com.dogyeom.yeoboseyo.core.ColorMath
import com.dogyeom.yeoboseyo.core.DockBlob
import com.dogyeom.yeoboseyo.core.DockWall
import com.dogyeom.yeoboseyo.core.MetaballGeometry
import com.dogyeom.yeoboseyo.core.SpiderWebGeometry
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 쫀득한 메타볼(구이) 버블을 그리는 전체 화면 오버레이 캔버스 — v1.3.0.
 *
 *  - **터치를 받지 않는다**(FLAG_NOT_TOUCHABLE) — 실제 터치 타깃은 기존 버블 크기의 작은 창 그대로다.
 *    그래서 다리가 아무리 길게 늘어나도 터치 영역이 커지거나 다른 화면 터치를 가로채지 않는다.
 *  - 벽에 붙어 있을 때(Docked): 버블은 벽 가까이(중심 0.92R) 살짝 파고들고, 위/아래 어깨는 버블 원과
 *    벽 직선에 동시에 정확히 접하는 원호(G1 연속)로 이어져 **꺾임 없는 완만한 물방울 언덕**이 된다.
 *  - 본체·필렛은 **완전히 같은 단색의 단일 Path 를 한 번에 drawPath** 한다 — 도킹 상태에서 원형 테두리
 *    (rim/stroke)를 따로 그리지 않아 이음새가 없다(완전 매트). 평소에는 보이스 펄스 라인 아이콘만 있다.
 *  - **v1.3.0 드래그 거미 웹 변신**(설정 ON, 기본): 벽에서 끌어떼면 진행도(0→1)에 따라 물방울+펄스가
 *    크로스페이드+스케일로 `ic_bubble_spider` 매트 블랙 거미로 변신하고, 도킹했던 벽 앵커를 중심으로
 *    방사형 거미줄(8가닥 + 오목한 5겹 나선)이 점점 진해진다. 거리는 드래그 방향으로 회전(±6° 걷기 흔들림)하고,
 *    앵커와 거미는 가느다란 실크 라인으로 이어지며, 거미 근처 웹 가닥은 장력으로 휜다(quadratic bezier).
 *    착지하면 다시 물방울로 부드럽게 모핑 복귀하고 웹은 0.40초에 걸쳐 스르륵 사라진다. OFF면 v1.2.1 그대로.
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
    /** v1.3.0: 거미줄(웹) 실선. */
    private val webPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    /** v1.3.0: 도킹 앵커 ↔ 거미를 잇는 실크 라인. */
    private val silkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    /** v1.3.0: 거미 비트맵(매트 블랙) — 회전·스케일 필터링. */
    private val spiderPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private val blobPath = Path()
    private val pulsePath = Path()
    private val webPath = Path()
    private val silkPath = Path()
    private val ringRect = RectF()
    private val spiderDst = RectF()

    /** v1.3.0: 거미 에셋(512×512 RGBA, 미니멀 매트 블랙 거미). 밀도 스케일 없이 원본을 그대로 쓴다. */
    private val spiderBitmap: Bitmap? by lazy {
        runCatching {
            val opts = BitmapFactory.Options().apply {
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeResource(resources, R.drawable.ic_bubble_spider, opts)
        }.getOrNull()
    }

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

    // ── v1.3.0 드래그 거미 웹 변신 상태 ─────────────────────
    var spiderEnabled: Boolean = true
        private set
    /** 0 = 물방울+펄스, 1 = 거미 (그 사이는 크로스페이드 + 스케일). */
    private var spiderMorph: Float = 0f
    /** 드래그 방향을 향한 거미 회전 각도(도, low-pass 스무딩 완료 값). */
    private var spiderRotationDeg: Float = 0f
    /** ±6° 걷기 흔들림(도). */
    private var spiderWobbleDeg: Float = 0f
    /** 거미 웹 최종 알파(0..WEB_MAX_ALPHA) — 진행도 × 페이드아웃. */
    private var webAlpha: Float = 0f
    /** 웹 반지름 성장 진행도(0..1). */
    private var webProgress: Float = 0f
    /** 도킹했던 벽 가장자리 부착 지점(px) — 웹 중심 · 실크 라인 시작점. */
    private var webAnchorX: Float = 0f
    private var webAnchorY: Float = 0f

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

    /** v1.3.0 설정 스위치 — OFF 면 거미·웹을 전혀 그리지 않는다(v1.2.1 그대로). */
    fun setSpiderEnabled(on: Boolean) {
        if (spiderEnabled == on) return
        spiderEnabled = on
        invalidate()
    }

    /** v1.3.0: 거미 변신·웹 상태를 한 번에 받는다(서비스 프레임 루프가 60fps 로 갱신). */
    fun setSpider(
        morph: Float,
        rotationDeg: Float,
        wobbleDeg: Float,
        webAlpha: Float,
        webProgress: Float,
        anchorX: Float,
        anchorY: Float
    ) {
        val m = morph.coerceIn(0f, 1f)
        val rot = rotationDeg.coerceIn(-360f, 360f)
        val wob = wobbleDeg.coerceIn(-SpiderWebGeometry.WOBBLE_DEG, SpiderWebGeometry.WOBBLE_DEG)
        val wa = webAlpha.coerceIn(0f, SpiderWebGeometry.WEB_MAX_ALPHA)
        val wp = webProgress.coerceIn(0f, 1f)
        if (spiderMorph == m && spiderRotationDeg == rot && spiderWobbleDeg == wob &&
            this.webAlpha == wa && this.webProgress == wp &&
            webAnchorX == anchorX && webAnchorY == anchorY
        ) return
        spiderMorph = m
        spiderRotationDeg = rot
        spiderWobbleDeg = wob
        this.webAlpha = wa
        this.webProgress = wp
        webAnchorX = anchorX
        webAnchorY = anchorY
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val r = radiusPx
        val w = if (screenW > 0f) screenW else width.toFloat()
        if (r <= 0f || w <= 0f) return
        val alpha = bodyAlpha.coerceIn(0f, 1f)
        if (!dialOnly) {
            // 거미 웹은 본체 뒤(먼저)에 그린다 — 평소(진행도 0)에는 아무것도 그리지 않는다
            if (spiderEnabled && webAlpha > 0.002f && webProgress > 0.001f) drawWeb(canvas, r, w)
            if (alpha > 0.01f) drawBody(canvas, r, w, alpha)
        }
        if (ringProgress > 0f) drawHoldRing(canvas, r)
    }

    private fun drawBody(canvas: Canvas, r: Float, w: Float, alpha: Float) {
        // v1.3.0: 거미 변신 진행도 0..1 — 물방울·펄스는 (1-morph)로 사라지고 거미가 morph 로 나타난다
        val morph = if (spiderEnabled) spiderMorph.coerceIn(0f, 1f) else 0f
        val dropAlpha = alpha * (1f - morph)
        val dropScale = 1f - DROP_MORPH_SHRINK * morph

        // 도킹/필렛 상태: 접선 원호 물방울 / 자유 상태: 타원(스쿼시 반영)
        val blob: DockBlob? = if (attached && fillet >= MIN_FILLET) {
            MetaballGeometry.blob(centerX, r, w, wall, stretch, fillet)
        } else null

        if (dropAlpha > 0.01f) {
            fillPaint.color = accentColor
            fillPaint.alpha = (Color.alpha(accentColor) * dropAlpha).roundToInt().coerceIn(0, 255)
            canvas.save()
            // 변신하며 물방울이 살짝 오므라든다
            if (dropScale < 0.999f) canvas.scale(dropScale, dropScale, centerX, centerY)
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
            canvas.restore()
            drawIcon(canvas, r, w, dropAlpha, blob, dropScale)
        }

        if (spiderEnabled && morph > 0.01f) {
            // 실크 라인은 거미 아래(뒤)에 그린다
            drawSilk(canvas, morph, alpha)
            drawSpider(canvas, r, morph, alpha)
        }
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
    private fun drawIcon(canvas: Canvas, r: Float, w: Float, alpha: Float, blob: DockBlob?, iconScale: Float = 1f) {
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
        if (iconScale < 0.999f) canvas.scale(iconScale, iconScale, icx, centerY)
        iconPaint.color = ColorMath.iconOnAccent(accentColor)
        iconPaint.alpha = (255 * alpha).roundToInt().coerceIn(0, 255)
        iconPaint.strokeWidth = VoicePulseIcon.strokeWidth(r)
        VoicePulseIcon.buildPath(pulsePath, icx, centerY, r)
        canvas.drawPath(pulsePath, iconPaint)
        canvas.restore()
    }

    /** v1.3.0: 도킹 앵커(웹 중심) ↔ 거미를 잇는 가느다란 실크 라인 — 살짝 처지는 quadratic. */
    private fun drawSilk(canvas: Canvas, morph: Float, alpha: Float) {
        val dx = centerX - webAnchorX
        val dy = centerY - webAnchorY
        val len = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (len < 1f) return
        val midX = (webAnchorX + centerX) * 0.5f
        val midY = (webAnchorY + centerY) * 0.5f + len * SILK_SAG
        silkPath.reset()
        silkPath.moveTo(webAnchorX, webAnchorY)
        silkPath.quadTo(midX, midY, centerX, centerY)
        val silkAlpha = (alpha * morph * SILK_ALPHA).coerceIn(0f, 1f)
        val ink = ColorMath.iconOnAccent(accentColor)
        // 어두운 받침 + 밝은 실선 — 밝은/어두운 배경 모두에서 읽힌다
        silkPaint.strokeWidth = dp(SILK_STROKE_DP) + dp(0.8f)
        silkPaint.color = withAlpha(Color.BLACK, (silkAlpha * 0.45f * 255f).roundToInt().coerceIn(0, 255))
        canvas.drawPath(silkPath, silkPaint)
        silkPaint.strokeWidth = dp(SILK_STROKE_DP)
        silkPaint.color = withAlpha(ink, (silkAlpha * 255f).roundToInt().coerceIn(0, 255))
        canvas.drawPath(silkPath, silkPaint)
    }

    /** v1.3.0: 물방울이 변신한 매트 블랙 거미 — 드래그 방향 회전 + ±6° 걷기 흔들림 + 등장 스케일. */
    private fun drawSpider(canvas: Canvas, r: Float, morph: Float, alpha: Float) {
        val bmp = spiderBitmap ?: return
        val m = morph.coerceIn(0f, 1f)
        val size = r * SpiderWebGeometry.SPIDER_SIZE_FACTOR * (SPIDER_START_SCALE + (1f - SPIDER_START_SCALE) * m)
        val left = -SpiderWebGeometry.SPIDER_PIVOT_X * size
        val top = -SpiderWebGeometry.SPIDER_PIVOT_Y * size
        spiderDst.set(left, top, left + size, top + size)
        spiderPaint.alpha = (255f * alpha * m).roundToInt().coerceIn(0, 255)
        canvas.save()
        canvas.translate(centerX, centerY)
        canvas.rotate(spiderRotationDeg + spiderWobbleDeg)
        canvas.drawBitmap(bmp, null, spiderDst, spiderPaint)
        canvas.restore()
    }

    /**
     * v1.3.0: 도킹 앵커를 중심으로 화면 안쪽에 펼쳐지는 거미줄.
     *  - 방사형 8가닥 + 오목한 동심 나선 5겹, 진행도에 따라 반지름이 자라고 알파가 진해진다.
     *  - 거미와 가까운 가닥은 [SpiderWebGeometry.tensionControl] 제어점으로 장력 있게 휜다(quadratic bezier).
     *  - 어두운 받침 + 밝은(테마 대비) 실선 두 번 그려 어떤 앱 위에서도 읽히되 지저분하지 않다.
     */
    private fun drawWeb(canvas: Canvas, r: Float, w: Float) {
        val p = webProgress.coerceIn(0f, 1f)
        val a = webAlpha.coerceIn(0f, SpiderWebGeometry.WEB_MAX_ALPHA)
        if (p <= 0.001f || a <= 0.002f) return
        val h = if (height > 0) height.toFloat() else w * 2f
        val inward = if (webAnchorX <= w * 0.5f) 0f else 180f
        val maxR = min(h * SpiderWebGeometry.WEB_RADIUS_HEIGHT_FACTOR, max(w * 0.96f, r * 8f))
        val webR = maxR * (WEB_START_RADIUS + (1f - WEB_START_RADIUS) * p)
        val angles = SpiderWebGeometry.radialAngles(inward)
        val n = angles.size
        val ex = FloatArray(n)
        val ey = FloatArray(n)
        val ctrlX = FloatArray(n)
        val ctrlY = FloatArray(n)
        val cx = webAnchorX
        val cy = webAnchorY
        for (i in 0 until n) {
            val rad = Math.toRadians(angles[i].toDouble())
            val bx = cx + webR * cos(rad).toFloat()
            val by = cy + webR * sin(rad).toFloat()
            ex[i] = bx
            ey[i] = by
            val t = SpiderWebGeometry.tensionControl(cx, cy, bx, by, centerX, centerY, r)
            ctrlX[i] = t.x
            ctrlY[i] = t.y
        }
        webPath.reset()
        // 방사형 실 가닥(장력으로 휘는 quadratic)
        for (i in 0 until n) {
            webPath.moveTo(cx, cy)
            webPath.quadTo(ctrlX[i], ctrlY[i], ex[i], ey[i])
        }
        // 오목한 동심 나선 — 가닥 위의 점(이차 베지어 t)을 잇고, 가닥 사이는 중심 쪽으로 오므라든다
        val rings = SpiderWebGeometry.ringFractions()
        for (ring in rings) {
            val t = ring.coerceIn(0.02f, 1f)
            val omt = 1f - t
            val px = FloatArray(n)
            val py = FloatArray(n)
            for (i in 0 until n) {
                px[i] = omt * omt * cx + 2f * omt * t * ctrlX[i] + t * t * ex[i]
                py[i] = omt * omt * cy + 2f * omt * t * ctrlY[i] + t * t * ey[i]
            }
            for (i in 0 until n - 1) {
                val mid = Math.toRadians(((angles[i] + angles[i + 1]) * 0.5f).toDouble())
                val sagR = webR * t * SpiderWebGeometry.RING_SAG
                webPath.moveTo(px[i], py[i])
                webPath.quadTo(
                    cx + sagR * cos(mid).toFloat(),
                    cy + sagR * sin(mid).toFloat(),
                    px[i + 1], py[i + 1]
                )
            }
        }
        val ink = ColorMath.iconOnAccent(accentColor)
        webPaint.strokeWidth = dp(WEB_STROKE_DP) + dp(0.9f)
        webPaint.color = withAlpha(Color.BLACK, (a * 0.45f * 255f).roundToInt().coerceIn(0, 255))
        canvas.drawPath(webPath, webPaint)
        webPaint.strokeWidth = dp(WEB_STROKE_DP)
        webPaint.color = withAlpha(ink, (a * 255f).roundToInt().coerceIn(0, 255))
        canvas.drawPath(webPath, webPaint)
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
        /** v1.3.0: 변신할수록 물방울·아이콘이 오므라드는 정도(반지름 대비). */
        const val DROP_MORPH_SHRINK = 0.18f
        /** 거미 등장 시작 스케일(진행도 1에서 1.0). */
        const val SPIDER_START_SCALE = 0.55f
        /** 웹 반지름 성장 시작 비율(진행도 1에서 1.0). */
        const val WEB_START_RADIUS = 0.55f
        /** 웹 실선 두께(dp, 1.0~1.5 범위). */
        const val WEB_STROKE_DP = 1.2f
        /** 실크 라인 두께(dp). */
        const val SILK_STROKE_DP = 1.3f
        /** 실크 라인 최대 알파. */
        const val SILK_ALPHA = 0.85f
        /** 실크 라인이 살짝 처지는 정도(길이 대비 제어점 이동). */
        const val SILK_SAG = 0.04f
    }
}
