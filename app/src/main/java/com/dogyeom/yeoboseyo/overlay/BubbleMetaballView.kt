package com.dogyeom.yeoboseyo.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import com.dogyeom.yeoboseyo.R
import com.dogyeom.yeoboseyo.core.ColorMath
import com.dogyeom.yeoboseyo.core.DockBlob
import com.dogyeom.yeoboseyo.core.DockWall
import com.dogyeom.yeoboseyo.core.MetaballGeometry
import com.dogyeom.yeoboseyo.core.Prey
import com.dogyeom.yeoboseyo.core.PreyKind
import com.dogyeom.yeoboseyo.core.ScorePopup
import com.dogyeom.yeoboseyo.core.SpiderPreySpec
import com.dogyeom.yeoboseyo.core.SpiderWebGeometry
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 쫀득한 메타볼(구이) 버블을 그리는 전체 화면 오버레이 캔버스 — v1.4.0.
 *
 *  - **터치를 받지 않는다**(FLAG_NOT_TOUCHABLE) — 실제 터치 타깃은 기존 버블 크기의 작은 창 그대로다.
 *  - 벽에 붙어 있을 때(Docked): 완만한 물방울 언덕(단일 Path, 테두리 이음새 0) + 보이스 펄스 라인 아이콘.
 *  - **v1.4.0 드래그 거미 웹 변신**(설정 ON, 기본):
 *    - 물방울을 끌면 크로스페이드+스케일로 `ic_bubble_spider` 매트 블랙 거미로 변신한다.
 *    - **풀 🕸 웹**: 도킹 앵커를 화면 중앙 쪽으로 당긴 편향점([SpiderWebGeometry.webCenter])을 중심으로
 *      360° 12가닥 방사선 + 오목한 동심 나선 8겹이 화면 네 모서리까지 닿는 `coverRadius` 만큼 펼쳐진다.
 *      최대 알파 0.85 · 선 두께 1.6dp + 어두운 받침(그림자) 이중 톤으로 어떤 앱 위에서도 선명하게 보인다.
 *    - **손가락 밖으로 기어나오기**: 거미의 시각적 중심은 손가락(터치 중심)에서 [spiderOffsetX]/[spiderOffsetY]
 *      (위쪽 우선 42~48dp) 만큼 앞서 그려지고, 벽으로 날아가며 0 으로 돌아와 착지 위치와 합쳐진다.
 *    - **실크 라인은 날아가는 동안에만**: 드래그 중에는 꼬리 실크를 그리지 않고, 손을 떼고 벽으로 스냅 점프하는
 *      동안([silkVisible])에만 거미 → 도착 벽 앵커로 팽팽한 실크 라인 한 가닥을 그린다. 착지하면 사라진다.
 *    - **먹잇감 미니게임**: 웹 교차점에 놓인 파리(+1)·황금 반딧불(+2)을 거미 시각 중심으로 쓸어 담으면
 *      즉시 포획 — "+1/+2" 팝업·파동 링·상단 점수 배지(`3 · BEST 12`)로 보여 준다.
 *    - 착지하면 다시 물방울로 모핑 복귀(0.16초), 웹·먹잇감·배지는 0.45초에 걸쳐 스르륵 사라진다.
 *      OFF 면 v1.2.1 그대로.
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
    /** v1.4.0: 거미줄(웹) 실선 — 1.6dp + 어두운 받침 이중 톤. */
    private val webPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    /** v1.4.0: 벽으로 날아가는 동안만 보이는 팽팽한 실크 라인. */
    private val silkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    /** v1.3.0: 거미 비트맵(매트 블랙) — 회전·스케일 필터링. */
    private val spiderPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    // ── v1.4.0 먹잇감 · 팝업 · 점수 배지 페인트 ─────────────
    private val preyBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val preyWingFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val preyWingStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val preyGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val popupTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val popupStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        strokeJoin = Paint.Join.ROUND
    }
    private val popupRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val badgeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    private val badgeGlyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL_AND_STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val blobPath = Path()
    private val pulsePath = Path()
    private val webPath = Path()
    private val silkPath = Path()
    private val ringRect = RectF()
    private val spiderDst = RectF()
    private val preyWingRect = RectF()
    private val preyBodyRect = RectF()
    private val badgeRect = RectF()

    /** 상태바 높이(px) — 상단 점수 배지를 상태바 바로 아래 안전 영역에 둔다. */
    private val statusBarPx: Float by lazy {
        val resId = resources.getIdentifier("status_bar_height", "dimen", "android")
        if (resId > 0) resources.getDimensionPixelSize(resId).toFloat() else dp(26f)
    }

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
    /** 도킹했던 벽 가장자리 부착 지점(px) — 웹 중심(편향 전) 기준점. */
    private var webAnchorX: Float = 0f
    private var webAnchorY: Float = 0f

    // ── v1.4.0: 오프셋 · 실크 · 먹잇감 ─────────────────────
    /** 터치 중심 대비 거미 시각 중심의 오프셋(px) — 손가락 밖으로 기어나온다. */
    private var spiderOffsetX: Float = 0f
    private var spiderOffsetY: Float = 0f
    /** 손을 떼고 벽으로 날아가는 동안에만 true — 그때만 꼬리 실크 라인을 그린다. */
    private var silkVisible: Boolean = false
    private var silkAnchorX: Float = 0f
    private var silkAnchorY: Float = 0f
    /** 이번 드래그 세션 페이드(1 = 진행 중, 착지 후 0.45초에 걸쳐 1→0) — 먹잇감·배지 알파. */
    private var sessionFade: Float = 0f
    private var preyList: List<Prey> = emptyList()
    private var popups: List<ScorePopup> = emptyList()
    private var score: Int = 0
    private var best: Int = 0
    private var preyTimeSec: Float = 0f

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

    /** v1.3.0 설정 스위치 — OFF 면 거미·웹·먹잇감을 전혀 그리지 않는다(v1.2.1 그대로). */
    fun setSpiderEnabled(on: Boolean) {
        if (spiderEnabled == on) return
        spiderEnabled = on
        invalidate()
    }

    /**
     * v1.4.0: 거미 변신·웹 상태를 한 번에 받는다(서비스 프레임 루프가 60fps 로 갱신).
     *  - [offsetX]/[offsetY] 거미 시각 중심의 터치 대비 오프셋(px)
     *  - [fade] 드래그 세션 페이드(1 → 착지 후 0) — 먹잇감·점수 배지에 쓴다
     *  - [silkOn] 벽으로 날아가는 동안만 true · [silkX]/[silkY] 도착 벽 앵커(px)
     */
    fun setSpider(
        morph: Float,
        rotationDeg: Float,
        wobbleDeg: Float,
        webAlpha: Float,
        webProgress: Float,
        anchorX: Float,
        anchorY: Float,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        fade: Float = 0f,
        silkOn: Boolean = false,
        silkX: Float = 0f,
        silkY: Float = 0f
    ) {
        val m = morph.coerceIn(0f, 1f)
        val rot = rotationDeg.coerceIn(-360f, 360f)
        val wob = wobbleDeg.coerceIn(-SpiderWebGeometry.WOBBLE_DEG, SpiderWebGeometry.WOBBLE_DEG)
        val wa = webAlpha.coerceIn(0f, SpiderWebGeometry.WEB_MAX_ALPHA)
        val wp = webProgress.coerceIn(0f, 1f)
        val fd = fade.coerceIn(0f, 1f)
        if (spiderMorph == m && spiderRotationDeg == rot && spiderWobbleDeg == wob &&
            this.webAlpha == wa && this.webProgress == wp &&
            webAnchorX == anchorX && webAnchorY == anchorY &&
            spiderOffsetX == offsetX && spiderOffsetY == offsetY &&
            sessionFade == fd && silkVisible == silkOn &&
            silkAnchorX == silkX && silkAnchorY == silkY
        ) return
        spiderMorph = m
        spiderRotationDeg = rot
        spiderWobbleDeg = wob
        this.webAlpha = wa
        this.webProgress = wp
        webAnchorX = anchorX
        webAnchorY = anchorY
        spiderOffsetX = offsetX
        spiderOffsetY = offsetY
        sessionFade = fd
        silkVisible = silkOn
        silkAnchorX = silkX
        silkAnchorY = silkY
        invalidate()
    }

    /** v1.4.0: 먹잇감 · "+1/+2" 팝업 · 점수(score/best) · 애니메이션 시간. */
    fun setPrey(prey: List<Prey>, popups: List<ScorePopup>, score: Int, best: Int, timeSec: Float) {
        if (preyList == prey && this.popups == popups && this.score == score &&
            this.best == best && preyTimeSec == timeSec
        ) return
        preyList = prey
        this.popups = popups
        this.score = score
        this.best = best
        preyTimeSec = timeSec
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
            // 먹잇감은 웹 위(거미 뒤)에 그린다
            if (spiderEnabled && preyList.isNotEmpty() && sessionFade > 0.002f) drawPrey(canvas)
            if (alpha > 0.01f) drawBody(canvas, r, w, alpha)
            if (spiderEnabled && sessionFade > 0.002f && (preyList.isNotEmpty() || score > 0)) drawScoreBadge(canvas, w)
            if (spiderEnabled && popups.isNotEmpty()) drawPopups(canvas)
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
            // 실크 라인은 거미 아래(뒤)에 그린다 — 날아가는 동안에만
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

    /**
     * v1.4.0 실크 라인 — **손을 떼고 벽으로 날아가는 동안에만**([silkVisible]) 보인다.
     * 드래그 중에는 꼬리 실크를 그리지 않는다. 거미 시각 중심 → 도착 벽 앵커를 잇는 팽팽한 직선 한 가닥.
     */
    private fun drawSilk(canvas: Canvas, morph: Float, alpha: Float) {
        if (!silkVisible) return
        val sx = centerX + spiderOffsetX
        val sy = centerY + spiderOffsetY
        val dx = sx - silkAnchorX
        val dy = sy - silkAnchorY
        if (hypot(dx.toDouble(), dy.toDouble()) < 2.0) return
        silkPath.reset()
        silkPath.moveTo(silkAnchorX, silkAnchorY)
        silkPath.lineTo(sx, sy)
        val silkAlpha = (alpha * morph * SILK_ALPHA).coerceIn(0f, 1f)
        val ink = ColorMath.iconOnAccent(accentColor)
        // 어두운 받침 + 밝은 실선 — 밝은/어두운 배경 모두에서 읽힌다
        silkPaint.strokeWidth = dp(SILK_STROKE_DP) + dp(1.0f)
        silkPaint.color = withAlpha(Color.BLACK, (silkAlpha * 0.50f * 255f).roundToInt().coerceIn(0, 255))
        canvas.drawPath(silkPath, silkPaint)
        silkPaint.strokeWidth = dp(SILK_STROKE_DP)
        silkPaint.color = withAlpha(ink, (silkAlpha * 255f).roundToInt().coerceIn(0, 255))
        canvas.drawPath(silkPath, silkPaint)
    }

    /** v1.4.0: 물방울이 변신한 매트 블랙 거미 — 손가락 밖(오프셋)에서 드래그 방향 회전 + ±6° 걷기 흔들림. */
    private fun drawSpider(canvas: Canvas, r: Float, morph: Float, alpha: Float) {
        val bmp = spiderBitmap ?: return
        val m = morph.coerceIn(0f, 1f)
        val size = r * SpiderWebGeometry.SPIDER_SIZE_FACTOR * (SPIDER_START_SCALE + (1f - SPIDER_START_SCALE) * m)
        val left = -SpiderWebGeometry.SPIDER_PIVOT_X * size
        val top = -SpiderWebGeometry.SPIDER_PIVOT_Y * size
        spiderDst.set(left, top, left + size, top + size)
        spiderPaint.alpha = (255f * alpha * m).roundToInt().coerceIn(0, 255)
        canvas.save()
        canvas.translate(centerX + spiderOffsetX, centerY + spiderOffsetY)
        canvas.rotate(spiderRotationDeg + spiderWobbleDeg)
        canvas.drawBitmap(bmp, null, spiderDst, spiderPaint)
        canvas.restore()
    }

    /**
     * v1.4.0 풀 🕸 웹 — 화면 끝까지 꽉 차는 선명한 거미줄.
     *  - 중심 = 도킹 앵커를 화면 중앙 쪽으로 [SpiderWebGeometry.CENTER_BIAS] 만큼 당긴 편향점
     *  - 최대 반지름 = 중심에서 가장 먼 모서리까지([SpiderWebGeometry.coverRadius]) → 네 모서리 끝까지 닿는다
     *  - 방사선 12가닥(360° 균등) + 오목한 동심 나선 8겹(가닥 사이 제어점은 중심 쪽 RING_SAG)
     *  - 거미 시각 중심과 가까운 가닥은 장력 제어점으로 휜다(quadratic bezier)
     *  - 어두운 받침(+1.0dp, α×0.55) + 밝은/테마 대비 실선(1.6dp, 최대 α 0.85) 이중 톤
     */
    private fun drawWeb(canvas: Canvas, r: Float, w: Float) {
        val p = webProgress.coerceIn(0f, 1f)
        val a = webAlpha.coerceIn(0f, SpiderWebGeometry.WEB_MAX_ALPHA)
        if (p <= 0.001f || a <= 0.002f) return
        val h = if (height > 0) height.toFloat() else w * 2f
        val center = SpiderWebGeometry.webCenter(webAnchorX, webAnchorY, w, h)
        val cx = center[0]
        val cy = center[1]
        val coverR = SpiderWebGeometry.coverRadius(cx, cy, w, h)
        val webR = SpiderWebGeometry.webRadiusAt(p, coverR)
        if (webR < 1f) return
        val angles = SpiderWebGeometry.radialAngles360()
        val n = angles.size
        val ex = FloatArray(n)
        val ey = FloatArray(n)
        val ctrlX = FloatArray(n)
        val ctrlY = FloatArray(n)
        // 장력 기준점은 거미의 시각적 중심(손가락 밖으로 기어나온 위치)
        val sx = centerX + spiderOffsetX
        val sy = centerY + spiderOffsetY
        for (i in 0 until n) {
            val pt = SpiderWebGeometry.intersection(cx, cy, webR, angles[i], 1f)
            ex[i] = pt.x
            ey[i] = pt.y
            val t = SpiderWebGeometry.tensionControl(cx, cy, pt.x, pt.y, sx, sy, r)
            ctrlX[i] = t.x
            ctrlY[i] = t.y
        }
        webPath.reset()
        // 방사형 실 가닥 12개(360° — 장력으로 휘는 quadratic)
        for (i in 0 until n) {
            webPath.moveTo(cx, cy)
            webPath.quadTo(ctrlX[i], ctrlY[i], ex[i], ey[i])
        }
        // 오목한 동심 나선 8겹 — 가닥 위의 점(이차 베지어 t)을 닫힌 고리로 잇고, 가닥 사이는 중심 쪽으로 오므라든다
        val rings = SpiderWebGeometry.ringFractions()
        val halfStep = 180f / n
        for (ring in rings) {
            val t = ring.coerceIn(0.02f, 1f)
            val omt = 1f - t
            val px = FloatArray(n)
            val py = FloatArray(n)
            for (i in 0 until n) {
                px[i] = omt * omt * cx + 2f * omt * t * ctrlX[i] + t * t * ex[i]
                py[i] = omt * omt * cy + 2f * omt * t * ctrlY[i] + t * t * ey[i]
            }
            val sagR = webR * t * SpiderWebGeometry.RING_SAG
            webPath.moveTo(px[0], py[0])
            for (i in 0 until n) {
                val next = (i + 1) % n
                val mid = Math.toRadians((angles[i] + halfStep).toDouble())
                webPath.quadTo(
                    cx + sagR * cos(mid).toFloat(), cy + sagR * sin(mid).toFloat(),
                    px[next], py[next]
                )
            }
        }
        val ink = ColorMath.iconOnAccent(accentColor)
        webPaint.strokeWidth = dp(WEB_STROKE_DP) + dp(WEB_SHADOW_EXTRA_DP)
        webPaint.color = withAlpha(Color.BLACK, (a * WEB_SHADOW_ALPHA * 255f).roundToInt().coerceIn(0, 255))
        canvas.drawPath(webPath, webPaint)
        webPaint.strokeWidth = dp(WEB_STROKE_DP)
        webPaint.color = withAlpha(ink, (a * 255f).roundToInt().coerceIn(0, 255))
        canvas.drawPath(webPath, webPaint)
    }

    // ── v1.4.0 먹잇감 · 팝업 · 점수 배지 ─────────────────────

    /** 웹 교차점 위 먹잇감(파리 · 황금 반딧불) — 살짝 둥실거리며 날개가 파닥인다. */
    private fun drawPrey(canvas: Canvas) {
        val fade = sessionFade.coerceIn(0f, 1f)
        if (fade <= 0.002f) return
        val t = preyTimeSec
        val s = dp(SpiderPreySpec.PREY_RADIUS_DP)
        for (item in preyList) {
            val bob = sin(6.2831853f * 1.3f * t + item.phase * 6.2831853f) * dp(1.6f)
            when (item.kind) {
                PreyKind.FLY -> drawFly(canvas, item.x, item.y + bob, s, t, item.phase, fade)
                PreyKind.FIREFLY -> drawFirefly(canvas, item.x, item.y + bob, s, t, item.phase, fade)
            }
        }
    }

    /** 작은 날개 파리 — 타원 몸통 + 반투명 날개 2장(파닥임) + 머리. */
    private fun drawFly(canvas: Canvas, x: Float, y: Float, s: Float, t: Float, phase: Float, fade: Float) {
        val flap = sin(6.2831853f * FLY_FLAP_HZ * t + phase * 6.2831853f) * 0.5f + 0.5f
        val wingW = s * (0.55f + 0.40f * flap)
        preyWingFillPaint.color = withAlpha(0xFFDDE3EA.toInt(), (fade * 0.90f * 255f).roundToInt().coerceIn(0, 255))
        preyWingStrokePaint.strokeWidth = dp(0.7f)
        preyWingStrokePaint.color = withAlpha(0xFF0B1220.toInt(), (fade * 0.55f * 255f).roundToInt().coerceIn(0, 255))
        for (sign in intArrayOf(-1, 1)) {
            canvas.save()
            canvas.translate(x, y)
            canvas.rotate(sign * 34f)
            preyWingRect.set(-wingW * 0.5f, -s * 1.75f, wingW * 0.5f, -s * 0.35f)
            canvas.drawOval(preyWingRect, preyWingFillPaint)
            canvas.drawOval(preyWingRect, preyWingStrokePaint)
            canvas.restore()
        }
        preyBodyPaint.color = withAlpha(0xFF1B2028.toInt(), (fade * 255f).roundToInt().coerceIn(0, 255))
        preyBodyRect.set(x - s * 0.46f, y - s * 0.80f, x + s * 0.46f, y + s * 0.90f)
        canvas.drawOval(preyBodyRect, preyBodyPaint)
        canvas.drawCircle(x, y - s * 0.92f, s * 0.36f, preyBodyPaint)
    }

    /** 황금 반딧불 — 은은한 골드 후광(맥동) + 작은 날개 + 골드 코어. */
    private fun drawFirefly(canvas: Canvas, x: Float, y: Float, s: Float, t: Float, phase: Float, fade: Float) {
        val pulse = 0.62f + 0.38f * sin(6.2831853f * FIREFLY_PULSE_HZ * t + phase * 6.2831853f)
        val haloR = s * (2.3f + 0.8f * pulse)
        preyGlowPaint.shader = RadialGradient(
            x, y, haloR,
            intArrayOf(
                withAlpha(0xFFFFE082.toInt(), (fade * 0.58f * pulse * 255f).roundToInt().coerceIn(0, 255)),
                withAlpha(0xFFFFD54A.toInt(), 0)
            ),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(x, y, haloR, preyGlowPaint)
        val flap = sin(6.2831853f * FLY_FLAP_HZ * 0.8f * t + phase * 6.2831853f) * 0.5f + 0.5f
        val wingW = s * (0.50f + 0.34f * flap)
        preyWingFillPaint.color = withAlpha(0xFFFFF8D6.toInt(), (fade * 0.55f * 255f).roundToInt().coerceIn(0, 255))
        for (sign in intArrayOf(-1, 1)) {
            canvas.save()
            canvas.translate(x, y)
            canvas.rotate(sign * 42f)
            preyWingRect.set(-wingW * 0.5f, -s * 1.35f, wingW * 0.5f, -s * 0.15f)
            canvas.drawOval(preyWingRect, preyWingFillPaint)
            canvas.restore()
        }
        preyBodyPaint.color = withAlpha(0xFFFFC93C.toInt(), (fade * 255f).roundToInt().coerceIn(0, 255))
        canvas.drawCircle(x, y, s * 0.62f, preyBodyPaint)
        preyBodyPaint.color = withAlpha(0xFFFFF4BF.toInt(), (fade * 255f).roundToInt().coerceIn(0, 255))
        canvas.drawCircle(x - s * 0.14f, y - s * 0.16f, s * 0.26f, preyBodyPaint)
    }

    /** 포획 "+1/+2" — 떠오르며 페이드아웃(0.6초) + 퍼지는 파동 링. */
    private fun drawPopups(canvas: Canvas) {
        for (pp in popups) {
            val t = SpiderPreySpec.popupProgress(pp.ageSec)
            val alpha = SpiderPreySpec.popupAlpha(pp.ageSec)
            if (alpha <= 0.01f) continue
            val rise = SpiderPreySpec.popupRisePx(pp.ageSec, density)
            val gold = pp.amount >= 2
            val ringT = (t / 0.55f).coerceIn(0f, 1f)
            if (ringT < 1f) {
                val rr = dp(8f) + dp(22f) * ringT
                popupRingPaint.strokeWidth = dp(2f)
                popupRingPaint.color = withAlpha(
                    if (gold) 0xFFFFD54A.toInt() else 0xFFFFFFFF.toInt(),
                    ((1f - ringT) * 0.75f * 255f).roundToInt().coerceIn(0, 255)
                )
                canvas.drawCircle(pp.x, pp.y, rr, popupRingPaint)
            }
            val label = "+${pp.amount}"
            val sizePx = dp(15f)
            popupTextPaint.textSize = sizePx
            popupStrokePaint.textSize = sizePx
            popupStrokePaint.strokeWidth = dp(3f)
            popupStrokePaint.color = withAlpha(0xFF0B1220.toInt(), (alpha * 0.75f * 255f).roundToInt().coerceIn(0, 255))
            popupTextPaint.color = withAlpha(
                if (gold) 0xFFFFD54A.toInt() else 0xFFFFFFFF.toInt(),
                (alpha * 255f).roundToInt().coerceIn(0, 255)
            )
            canvas.drawText(label, pp.x, pp.y - rise, popupStrokePaint)
            canvas.drawText(label, pp.x, pp.y - rise, popupTextPaint)
        }
    }

    /** 상단 중앙(상태바 아래) 반투명 알약 배지 — `🕷 3 · BEST 12` (미니 거미 글리프 + 점수). */
    private fun drawScoreBadge(canvas: Canvas, w: Float) {
        val fade = sessionFade.coerceIn(0f, 1f)
        if (fade <= 0.002f) return
        val text = "$score  ·  BEST $best"
        val sizePx = dp(13f)
        badgeTextPaint.textSize = sizePx
        badgeTextPaint.textAlign = Paint.Align.LEFT
        val textW = badgeTextPaint.measureText(text)
        val iconW = dp(13f)
        val gap = dp(6f)
        val hpad = dp(13f)
        val badgeH = dp(30f)
        val badgeW = hpad * 2 + iconW + gap + textW
        val left = ((w - badgeW) * 0.5f).coerceAtLeast(dp(8f))
        val top = statusBarPx + dp(10f)
        badgeRect.set(left, top, left + badgeW, top + badgeH)
        val radius = badgeH * 0.5f
        badgeBgPaint.color = withAlpha(0xFF0B1220.toInt(), (fade * 0.80f * 255f).roundToInt().coerceIn(0, 255))
        canvas.drawRoundRect(badgeRect, radius, radius, badgeBgPaint)
        badgeStrokePaint.strokeWidth = dp(1f)
        badgeStrokePaint.color = withAlpha(0xFFFFFFFF.toInt(), (fade * 0.22f * 255f).roundToInt().coerceIn(0, 255))
        canvas.drawRoundRect(badgeRect, radius, radius, badgeStrokePaint)
        // 미니 거미 글리프 — 몸통 2개 원 + 좌우 3쌍 다리
        val ix = left + hpad + iconW * 0.5f
        val iy = top + badgeH * 0.5f
        badgeGlyphPaint.strokeWidth = dp(1.0f)
        badgeGlyphPaint.color = withAlpha(0xFFFFFFFF.toInt(), (fade * 0.95f * 255f).roundToInt().coerceIn(0, 255))
        canvas.drawCircle(ix, iy + dp(1.2f), dp(2.3f), badgeGlyphPaint)
        canvas.drawCircle(ix, iy - dp(1.9f), dp(1.5f), badgeGlyphPaint)
        for (sign in intArrayOf(-1, 1)) {
            for (k in 0..2) {
                val a = Math.toRadians((-38f + 38f * k).toDouble())
                val lx = ix + sign * dp(1.4f)
                val ly = iy + dp(0.2f) + (k - 1) * dp(1.3f)
                val ex2 = lx + sign * dp(4.6f) * cos(a).toFloat()
                val ey2 = ly + dp(4.6f) * sin(a).toFloat()
                canvas.drawLine(lx, ly, ex2, ey2, badgeGlyphPaint)
            }
        }
        badgeTextPaint.color = withAlpha(0xFFFFFFFF.toInt(), (fade * 255f).roundToInt().coerceIn(0, 255))
        val baseline = top + badgeH * 0.5f - (badgeTextPaint.descent() + badgeTextPaint.ascent()) * 0.5f
        canvas.drawText(text, left + hpad + iconW + gap, baseline, badgeTextPaint)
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
        /** 웹 실선 두께(dp, 1.5~1.8 범위). */
        const val WEB_STROKE_DP = 1.6f
        /** 웹 어두운 받침(그림자) 두께 추가분(dp). */
        const val WEB_SHADOW_EXTRA_DP = 1.0f
        /** 웹 어두운 받침 알파 배수. */
        const val WEB_SHADOW_ALPHA = 0.55f
        /** 실크 라인 두께(dp). */
        const val SILK_STROKE_DP = 1.4f
        /** 실크 라인 최대 알파. */
        const val SILK_ALPHA = 0.85f
        /** 파리·반딧불 날갯짓 주파수(Hz). */
        const val FLY_FLAP_HZ = 9f
        /** 반딧불 후광 맥동 주파수(Hz). */
        const val FIREFLY_PULSE_HZ = 2.1f
    }
}
