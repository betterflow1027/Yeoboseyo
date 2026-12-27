package com.dogyeom.yeoboseyo.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import com.dogyeom.yeoboseyo.R
import com.dogyeom.yeoboseyo.core.ColorMath
import com.dogyeom.yeoboseyo.core.DockBlob
import com.dogyeom.yeoboseyo.core.DockEdge
import com.dogyeom.yeoboseyo.core.DockFidgetSpec
import com.dogyeom.yeoboseyo.core.DockSilk
import com.dogyeom.yeoboseyo.core.DockSilkSpec
import com.dogyeom.yeoboseyo.core.DockWall
import com.dogyeom.yeoboseyo.core.FidgetPose
import com.dogyeom.yeoboseyo.core.Footprint
import com.dogyeom.yeoboseyo.core.HybridTint
import com.dogyeom.yeoboseyo.core.MetaballGeometry
import com.dogyeom.yeoboseyo.core.Prey
import com.dogyeom.yeoboseyo.core.PreyKind
import com.dogyeom.yeoboseyo.core.ScorePopup
import com.dogyeom.yeoboseyo.core.SpiderGait
import com.dogyeom.yeoboseyo.core.SpiderGaitSpec
import com.dogyeom.yeoboseyo.core.SpiderPreySpec
import com.dogyeom.yeoboseyo.core.SpiderWebGeometry
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 쫀득한 메타볼(구이) 버블을 그리는 전체 화면 오버레이 캔버스 — v1.5.0 → v1.5.1.
 *
 *  - **터치를 받지 않는다**(FLAG_NOT_TOUCHABLE) — 실제 터치 타깃은 기존 버블 크기의 작은 창 그대로다.
 *  - 벽에 붙어 있을 때(Docked): 완만한 물방울 언덕(단일 Path, 테두리 이음새 0) + 보이스 펄스 라인 아이콘.
 *    **v1.5.0: 좌·우·상·하 4방향 도킹** — 상·하 가장자리는 캔버스를 ±90° 회전한 로컬 프레임에서 같은 곡선을
 *    그려 아래로 볼록(상단 도킹)·위로 볼록(하단 도킹) 물방울이 똑같이 매끄럽게 벽에 녹아 붙는다.
 *  - **v1.4.0 → v1.5.0 드래그 타란툴라 웹 변신**(설정 ON, 기본):
 *    - 물방울을 끌면 크로스페이드+스케일로 **귀여운 타란툴라 스킨**(레드니 / 사파이어 블루, 설정 선택)으로 변신한다.
 *      눈이 이미지 아래(+Y)를 향하므로 회전은 `atan2(vy, vx) − 90°` — 눈이 진행 방향을 정면으로 본다.
 *    - **풀 🕸 웹**: 도킹 앵커를 화면 중앙 쪽으로 당긴 편향점([SpiderWebGeometry.webCenter])을 중심으로
 *      360° 12가닥 방사선 + 오목한 동심 나선 8겹이 화면 네 모서리까지 닿는 `coverRadius` 만큼 펼쳐진다.
 *      v1.5.0: 최대 알파 **0.96** · 선 두께 **2.0dp** + 어두운 받침(+1.2dp, α×0.68) — 더 짙고 선명한 거미줄.
 *    - **아장아장 걷기**([SpiderGait]): 이동 거리 기반 보행 위상으로 좌우 교차 스쿼시·스트레치, 통통 틸트,
 *      수직 바운스, 1.5Hz 호흡 맥동, 뒤로 남는 작은 실크 발자국 점 2~3개.
 *    - **손가락 밖으로 기어나오기**: 거미의 시각적 중심은 터치 중심에서 [spiderOffsetX]/[spiderOffsetY] 만큼 앞서 그려지고,
 *      벽으로 날아가며 0 으로 돌아와 착지 위치와 합쳐진다.
 *    - **실크 라인은 날아가는 동안에만**: 손을 떼고 벽으로 직선 비행하는 동안에만([silkVisible]) 실크 한 가닥.
 *    - **먹잇감 미니게임**: 웹 교차점의 파리(+1)·황금 반딧불(+2) — "+1/+2" 팝업·점수 배지(`3 · BEST 12`).
 *    - 착지하면 다시 물방울로 모핑 복귀(0.16초), 웹·먹잇감·배지는 0.45초에 걸쳐 스르륵 사라진다.
 *    - **혼자 산책 모드**([SpiderRoamSpec]): 웹 알파 0.50 위를 먹잇감 3~4마리를 향해 스스로 기어다닌다(점수 배지 없음).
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
    /** v1.4.0: 거미줄(웹) 실선 — v1.5.0: 2.0dp + 어두운 받침(+1.2dp, α×0.68) 이중 톤. */
    private val webPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    /** v1.5.0: 이동 중 뒤에 남는 작은 실크·발자국 점. */
    private val footprintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    /** v1.4.0: 벽으로 날아가는 동안만 보이는 팽팽한 실크 라인. */
    private val silkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    /** v1.3.0: 거미 비트맵(스킨별) — 회전·스케일 필터링. */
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
    /** v1.5.3: 벽 쪽 잔여 꼭지(테일) 탄성 복원 경로. */
    private val tailPath = Path()
    /** v1.5.4: 도킹 물방울에 걸린 실크 가닥 경로 + 다리 끝 꼼지락 경로. */
    private val dockSilkPath = Path()
    private val fidgetPath = Path()
    private val dockSilkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fidgetOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fidgetLegPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fidgetJointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ringRect = RectF()
    private val spiderDst = RectF()
    /** v1.5.3: 다리 8개 교차 보행 — 6×6 메시 정점 버퍼(재사용). */
    private val spiderMeshVerts = FloatArray(SpiderGaitSpec.MESH_COLS * SpiderGaitSpec.MESH_ROWS * 2)
    private val preyWingRect = RectF()
    private val preyBodyRect = RectF()
    private val badgeRect = RectF()

    /** 상태바 높이(px) — 상단 점수 배지를 상태바 바로 아래 안전 영역에 둔다. */
    private val statusBarPx: Float by lazy {
        val resId = resources.getIdentifier("status_bar_height", "dimen", "android")
        if (resId > 0) resources.getDimensionPixelSize(resId).toFloat() else dp(26f)
    }

    // ── v1.5.4: 하이브리드 타란툴라 3단 레이어(바디·포인트·순백/눈/외곽선) ──
    /** 512×512 마스크 3장 — 리소스에서 1회만 디코드해 둔다. */
    private var tarantulaBaseMask: Bitmap? = null
    private var tarantulaAccentMask: Bitmap? = null
    private var tarantulaOverlay: Bitmap? = null
    private var tarantulaMasksLoaded = false
    /** 현재 테마 색으로 합성한 실시간 캐시 — bubbleColor(accentColor)가 바뀔 때만 1회 재생성. */
    private var hybridSpider: Bitmap? = null
    private var hybridSpiderColor: Int = 0
    private val hybridTintPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    /** v1.5.4: 도킹 물방울 다리 끝 꼼지락 이스터에그 포즈(서비스가 저빈도로 갱신). */
    private var dockFidgetPose: FidgetPose = FidgetPose.INACTIVE

    private fun loadTarantulaMasks() {
        if (tarantulaMasksLoaded) return
        tarantulaMasksLoaded = true
        fun decode(resId: Int): Bitmap? = runCatching {
            val opts = BitmapFactory.Options().apply {
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeResource(resources, resId, opts)
        }.getOrNull()
        tarantulaBaseMask = decode(R.drawable.ic_tarantula_base_mask)
        tarantulaAccentMask = decode(R.drawable.ic_tarantula_accent_mask)
        tarantulaOverlay = decode(R.drawable.ic_tarantula_overlay)
    }

    /**
     * v1.5.4 3단 레이어 합성 — [color] 하나로 타란툴라를 실시간 변환한다.
     *  ① 딥 테마 바디 마스크를 [HybridColors.bodyArgb] 로 SRC_IN 틴트
     *  ② 쨍한 포인트 마스크를 [HybridColors.accentArgb] 로 SRC_IN 틴트
     *  ③ 순백 줄무늬 · 유광 검은 눈 · 외곽선 오버레이는 틴트 없이 맨 위에 그대로.
     */
    private fun composeHybridSpider(color: Int): Bitmap? {
        loadTarantulaMasks()
        val base = tarantulaBaseMask ?: return null
        val accent = tarantulaAccentMask ?: return null
        val overlay = tarantulaOverlay ?: return null
        val colors = HybridTint.colorsForArgb(color)
        val out = runCatching {
            Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888)
        }.getOrNull() ?: return null
        val c = Canvas(out)
        hybridTintPaint.colorFilter = PorterDuffColorFilter(colors.bodyArgb, PorterDuff.Mode.SRC_IN)
        c.drawBitmap(base, 0f, 0f, hybridTintPaint)
        hybridTintPaint.colorFilter = PorterDuffColorFilter(colors.accentArgb, PorterDuff.Mode.SRC_IN)
        c.drawBitmap(accent, 0f, 0f, hybridTintPaint)
        hybridTintPaint.colorFilter = null
        c.drawBitmap(overlay, 0f, 0f, hybridTintPaint)
        return out
    }

    /** 테마색 키로 캐시된 하이브리드 타란툴라 비트맵 — 색이 바뀔 때만 다시 합성(1회). */
    private fun spiderBitmapFor(color: Int): Bitmap? {
        val key = color or 0xFF000000.toInt()
        if (hybridSpider != null && hybridSpiderColor == key) return hybridSpider
        val bmp = composeHybridSpider(key) ?: return hybridSpider
        hybridSpider = bmp
        hybridSpiderColor = key
        return bmp
    }

    /** v1.5.4: 도킹 물방울 다리 끝 꼼지락 포즈 설정. */
    fun setDockFidget(pose: FidgetPose) {
        if (dockFidgetPose == pose) return
        dockFidgetPose = pose
        invalidate()
    }

    // ── 서비스가 갱신하는 상태 ──────────────────────────────
    var accentColor: Int = Color.parseColor("#1F2937")
    var bodyAlpha: Float = 0.85f
    var radiusPx: Float = 0f
    var centerX: Float = 0f
    var centerY: Float = 0f
    var screenW: Float = 0f
    var attached: Boolean = true
    /** v1.5.0: 4방향 도킹 가장자리(좌·우·상·하). */
    var edge: DockEdge = DockEdge.RIGHT
    /**
     * v1.5.1: 이 캔버스(오버레이 창 = 콘텐츠 프레임)의 실제 크기가 바뀌면 알린다.
     * 서비스는 이 크기를 도킹 경계(0 / width / height)로 써서 터치 창 lp.y 와 같은 좌표계를 유지한다.
     */
    var onOverlaySizeChanged: ((Int, Int) -> Unit)? = null
    var stretch: Float = 0f
    var fillet: Float = 1f
    var bodyScaleX: Float = 1f
    var bodyScaleY: Float = 1f
    var ringProgress: Float = 0f
    /** 다이얼이 열려 있는 동안: 본체·필렛은 다이얼이 직접 그리므로 진행 링만 그린다. */
    var dialOnly: Boolean = false

    // ── v1.5.3: 물방울에서 타란툴라가 뽑혀 나오기 + 벽 꼭지 탄성 + 다리 8개 교차 보행 ──
    /** 뽑힘/팝인 절대 스케일 계수 — 당기는 중 0.55→0.92, 팝인 0.88→1.12→1.0. */
    private var spiderScaleFactor: Float = 1f
    /** 당기는 중에는 액체 본체(물방울+장력 브릿지)를 펄스 아이콘과 무관하게 유지한다. */
    private var liquidHold: Boolean = false
    /** 벽 쪽 잔여 꼭지 탄성 복원 상태. */
    private var tailRecoilActive: Boolean = false
    private var tailRecoilEdge: DockEdge = DockEdge.RIGHT
    private var tailRecoilAlong: Float = 0f
    private var tailRecoilProgress: Float = 1f
    private var tailRecoilBaseHalfPx: Float = 0f
    private var tailRecoilLengthPx: Float = 0f

    // ── v1.3.0 드래그 거미 웹 변신 상태 ─────────────────────
    var spiderEnabled: Boolean = true
        private set
    /** 0 = 물방울+펄스, 1 = 거미 (그 사이는 크로스페이드 + 스케일). */
    private var spiderMorph: Float = 0f
    /** 이동 방향을 향한 거미 회전 각도(도, low-pass 스무딩 완료 값) — 눈이 앞을 본다(`atan2 − 90°`). */
    private var spiderRotationDeg: Float = 0f
    /** v1.5.0: 아장아장 걷기 포즈 — 틸트(도)·스쿼시/스트레치·바운스(px)·호흡 배율. */
    private var gaitTiltDeg: Float = 0f
    private var gaitScaleX: Float = 1f
    private var gaitScaleY: Float = 1f
    private var gaitBobPx: Float = 0f
    private var gaitBreath: Float = 1f
    /** v1.5.3: 다리 8개 교차 보행용 보행 위상(rad)·에너지(0~1). */
    private var gaitPhase: Float = 0f
    private var gaitEnergy: Float = 0f
    private var footprintList: List<Footprint> = emptyList()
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
    /** v1.5.0: 점수 배지 표시 여부 — 혼자 산책 모드에서는 숨긴다. */
    private var badgeVisible: Boolean = true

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
        setDock(if (wall == DockWall.LEFT) DockEdge.LEFT else DockEdge.RIGHT, attached, stretch, fillet)
    }

    /** v1.5.0: 4방향 도킹 가장자리(좌·우·상·하) 설정. */
    fun setDock(edge: DockEdge, attached: Boolean, stretch: Float, fillet: Float) {
        if (this.edge == edge && this.attached == attached &&
            this.stretch == stretch && this.fillet == fillet
        ) return
        this.edge = edge
        this.attached = attached
        this.stretch = stretch
        this.fillet = fillet
        invalidate()
    }

    /** v1.5.0: 아장아장 걷기 포즈 — 스쿼시·스트레치·틸트·바운스·호흡 배율 + v1.5.3: 다리 8개 보행용 위상·에너지. */
    fun setGait(
        scaleX: Float,
        scaleY: Float,
        tiltDeg: Float,
        bobPx: Float,
        breathScale: Float,
        phase: Float = 0f,
        energy: Float = 0f
    ) {
        val sx = scaleX.coerceIn(0.85f, 1.15f)
        val sy = scaleY.coerceIn(0.85f, 1.15f)
        val tilt = tiltDeg.coerceIn(-SpiderGaitSpec.TILT_DEG, SpiderGaitSpec.TILT_DEG)
        val bob = bobPx.coerceIn(0f, 6f * resources.displayMetrics.density)
        val br = breathScale.coerceIn(0.95f, 1.05f)
        val ph = phase.coerceIn(-100f, 100f)
        val en = energy.coerceIn(0f, 1f)
        if (gaitScaleX == sx && gaitScaleY == sy && gaitTiltDeg == tilt && gaitBobPx == bob &&
            gaitBreath == br && gaitPhase == ph && gaitEnergy == en
        ) return
        gaitScaleX = sx
        gaitScaleY = sy
        gaitTiltDeg = tilt
        gaitBobPx = bob
        gaitBreath = br
        gaitPhase = ph
        gaitEnergy = en
        invalidate()
    }

    /** v1.5.0: 이동 중 뒤에 남는 작은 실크·발자국 점(0.35초 수명, 최대 3개). */
    fun setFootprints(prints: List<Footprint>) {
        if (footprintList == prints) return
        footprintList = prints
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

    /** v1.5.3: 타란툴라 스케일 계수(뽑힘 0.55→0.92 · 팝인 0.88→1.12→1.0). */
    fun setSpiderScale(scale: Float) {
        val s = scale.coerceIn(0.4f, 1.4f)
        if (spiderScaleFactor == s) return
        spiderScaleFactor = s
        invalidate()
    }

    /** v1.5.3: 당기는 동안 액체 본체(벽에 붙은 물방울+장력 브릿지)를 유지할지 — 펄스 아이콘만 따로 페이드아웃. */
    fun setLiquidHold(on: Boolean) {
        if (liquidHold == on) return
        liquidHold = on
        invalidate()
    }

    /**
     * v1.5.3: `톡!` 끊긴 뒤 벽 쪽에 뾰족하게 남은 잔여 꼭지의 탄성 복원 상태.
     *  - [active] 복원 중 여부 · [edge] 끊긴 벽 · [along] 벽을 따라가는 중심 좌표(px, 좌·우는 y · 상·하는 x)
     *  - [progress] 0(끊긴 직후) → 1(벽 속으로 사라짐) · [baseHalfPx]·[lengthPx] 끊김 순간 밑동 반높이·길이(px)
     */
    fun setTailRecoil(
        active: Boolean,
        edge: DockEdge,
        along: Float,
        progress: Float,
        baseHalfPx: Float,
        lengthPx: Float
    ) {
        val p = progress.coerceIn(0f, 1f)
        if (tailRecoilActive == active && tailRecoilEdge == edge && tailRecoilAlong == along &&
            tailRecoilProgress == p && tailRecoilBaseHalfPx == baseHalfPx && tailRecoilLengthPx == lengthPx
        ) return
        tailRecoilActive = active
        tailRecoilEdge = edge
        tailRecoilAlong = along
        tailRecoilProgress = p
        tailRecoilBaseHalfPx = baseHalfPx
        tailRecoilLengthPx = lengthPx
        invalidate()
    }

    /** v1.3.0 설정 스위치 — OFF 면 거미·웹·먹잇감을 전혀 그리지 않는다(v1.2.1 그대로). */
    fun setSpiderEnabled(on: Boolean) {
        if (spiderEnabled == on) return
        spiderEnabled = on
        invalidate()
    }

    /**
     * v1.4.0 → v1.5.0: 거미 변신·웹 상태를 한 번에 받는다(서비스 프레임 루프가 60fps 로 갱신).
     *  - [offsetX]/[offsetY] 거미 시각 중심의 터치 대비 오프셋(px)
     *  - [fade] 드래그 세션 페이드(1 → 착지 후 0) — 먹잇감·점수 배지에 쓴다
     *  - [silkOn] 벽으로 날아가는 동안만 true · [silkX]/[silkY] 도착 벽 접점(px)
     *  - 걷기 틸트·스쿼시·바운스·호흡은 [setGait], 발자국은 [setFootprints] 로 받는다.
     */
    fun setSpider(
        morph: Float,
        rotationDeg: Float,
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
        val wa = webAlpha.coerceIn(0f, SpiderWebGeometry.WEB_MAX_ALPHA)
        val wp = webProgress.coerceIn(0f, 1f)
        val fd = fade.coerceIn(0f, 1f)
        if (spiderMorph == m && spiderRotationDeg == rot &&
            this.webAlpha == wa && this.webProgress == wp &&
            webAnchorX == anchorX && webAnchorY == anchorY &&
            spiderOffsetX == offsetX && spiderOffsetY == offsetY &&
            sessionFade == fd && silkVisible == silkOn &&
            silkAnchorX == silkX && silkAnchorY == silkY
        ) return
        spiderMorph = m
        spiderRotationDeg = rot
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

    /** v1.4.0 → v1.5.0: 먹잇감 · "+1/+2" 팝업 · 점수(score/best) · 애니메이션 시간 · 점수 배지 표시 여부. */
    fun setPrey(
        prey: List<Prey>,
        popups: List<ScorePopup>,
        score: Int,
        best: Int,
        timeSec: Float,
        badgeVisible: Boolean = true
    ) {
        if (preyList == prey && this.popups == popups && this.score == score &&
            this.best == best && preyTimeSec == timeSec && this.badgeVisible == badgeVisible
        ) return
        preyList = prey
        this.popups = popups
        this.score = score
        this.best = best
        preyTimeSec = timeSec
        this.badgeVisible = badgeVisible
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w != oldw || h != oldh) onOverlaySizeChanged?.invoke(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        val r = radiusPx
        val w = if (screenW > 0f) screenW else width.toFloat()
        if (r <= 0f || w <= 0f) return
        val alpha = bodyAlpha.coerceIn(0f, 1f)
        if (!dialOnly) {
            // 거미 웹은 본체 뒤(먼저)에 그린다 — 평소(진행도 0)에는 아무것도 그리지 않는다
            if (spiderEnabled && webAlpha > 0.002f && webProgress > 0.001f) drawWeb(canvas, r, w)
            // v1.5.3: 끊긴 뒤 벽 쪽 잔여 꼭지가 스프링처럼 벽 속으로 빨려 들어간다
            if (tailRecoilActive && tailRecoilProgress < 1f) drawTailRecoil(canvas, w)
            // 먹잇감은 웹 위(거미 뒤)에 그린다
            if (spiderEnabled && preyList.isNotEmpty() && sessionFade > 0.002f) drawPrey(canvas)
            // v1.5.0: 이동 중 뒤에 남는 작은 실크·발자국 점은 거미 아래에 그린다
            if (spiderEnabled && footprintList.isNotEmpty()) drawFootprints(canvas)
            if (alpha > 0.01f) drawBody(canvas, r, w, alpha)
            if (spiderEnabled && badgeVisible && sessionFade > 0.002f && (preyList.isNotEmpty() || score > 0)) drawScoreBadge(canvas, w)
            if (spiderEnabled && popups.isNotEmpty()) drawPopups(canvas)
        }
        if (ringProgress > 0f) drawHoldRing(canvas, r)
    }

    private fun drawBody(canvas: Canvas, r: Float, w: Float, alpha: Float) {
        // v1.3.0: 거미 변신 진행도 0..1 — 물방울·펄스는 (1-morph)로 사라지고 거미가 morph 로 나타난다
        val morph = if (spiderEnabled) spiderMorph.coerceIn(0f, 1f) else 0f
        val dropAlpha = alpha * (1f - morph)
        val dropScale = 1f - DROP_MORPH_SHRINK * morph
        val h = if (height > 0) height.toFloat() else w * 2f

        // 도킹/필렛 상태: 접선 원호 물방울 / 자유 상태: 타원(스쿼시 반영)
        // v1.5.1: 벽은 캔버스 경계 그 자체(0 / w, 0 / h) — 상태바·내비게이션 바 여백을 더하지 않는다.
        val blob: DockBlob? = if (attached && fillet >= MIN_FILLET) {
            MetaballGeometry.blobForEdge(edge, centerX, centerY, r, w, h, stretch, fillet)
        } else null
        // v1.5.3: 벽에 붙어 장력 브릿지/도킹 물방울을 그리는 동안(liquidHold)에는 액체 본체를 유지하고
        //         (펄스 아이콘만 dropAlpha 로 페이드아웃), 자유 원은 거미 등장에 맞춰 dropAlpha 로 사라진다.
        val dockedShape = blob != null && blob.filletRadiusPx >= MIN_FILLET_RADIUS && blob.attachAngleDeg >= MIN_ATTACH_DEG
        val liquidAlpha = if (dockedShape && liquidHold) alpha else dropAlpha

        if (liquidAlpha > 0.01f) {
            fillPaint.color = accentColor
            fillPaint.alpha = (Color.alpha(accentColor) * liquidAlpha).roundToInt().coerceIn(0, 255)
            if (blob == null || !dockedShape) {
                // 자유 원(또는 필렛이 아직 자라지 않음) — 깔끔한 원형 본체, 테두리 없음
                canvas.save()
                // 변신하며 물방울이 살짝 오므라든다
                if (dropScale < 0.999f) canvas.scale(dropScale, dropScale, centerX, centerY)
                blobPath.reset()
                blobPath.addOval(
                    centerX - r * bodyScaleX, centerY - r * bodyScaleY,
                    centerX + r * bodyScaleX, centerY + r * bodyScaleY,
                    Path.Direction.CW
                )
                canvas.drawPath(blobPath, fillPaint)
                // v1.5.1: 펄스 아이콘은 항상 화면 기준 똑바로 — 가장자리 방향으로만 살짝 안쪽으로 민다
                val inset = dockIconInsetPx(r, blob)
                val dx = when (edge) { DockEdge.LEFT -> inset; DockEdge.RIGHT -> -inset; else -> 0f }
                val dy = when (edge) { DockEdge.TOP -> inset; DockEdge.BOTTOM -> -inset; else -> 0f }
                drawPulseScreen(canvas, r, dropAlpha, centerX + dx, centerY + dy)
                canvas.restore()
            } else {
                // v1.5.4: 도킹 상태(d=0) — 물방울 뒤에 은은한 실크 가닥 + 꼼지락 다리 끝을 먼저 깔고 본체를 그린다
                //          (본체가 안쪽을 덮어 가장자리 밖으로 살짝 내민 부분만 보인다)
                if (dropAlpha > 0.02f && blob.stretch <= MetaballGeometry.TENSION_MIN_STRETCH) {
                    drawDockSilk(canvas, r, w, h, dropAlpha)
                    drawDockFidget(canvas, r, w, h, dropAlpha)
                }
                drawDockedDrop(canvas, r, w, h, dropAlpha, blob, dropScale)
            }
        }

        if (spiderEnabled && morph > 0.01f) {
            // 실크 라인은 거미 아래(뒤)에 그린다 — 날아가는 동안에만
            drawSilk(canvas, morph, alpha)
            drawSpider(canvas, r, morph, alpha)
        }
    }

    /** 가장자리별 로컬 벽 방향(상·하는 로컬 프레임의 왼쪽 벽). */
    private fun dockWallFor(edge: DockEdge): DockWall =
        if (edge == DockEdge.RIGHT) DockWall.RIGHT else DockWall.LEFT

    /**
     * v1.5.0 → v1.5.1 도킹 물방울 본체 — 좌·우는 그대로, 상·하는 캔버스를 ±90° 회전한 로컬 프레임에서
     * 같은 접선 원호 곡선을 그린다(이음새 0% 그대로).
     *
     * v1.5.1 핵심 수정: 벽을 **캔버스 경계 그 자체**로 쓴다(상단 y = 0, 하단 y = h = 캔버스 높이).
     *  - 예전에는 `topSafePx`·`bottomSafePx`(서비스의 화면 좌표계 인셋)만큼 더 안쪽에 벽을 그려서
     *    캔버스 원점이 이미 상태바 아래·내비게이션 바 위였던 창 좌표계와 어긋나 허공에 떠 보이고,
     *    `centerY` 와 `h − bottomSafePx` 가 반대가 되어 하단 물방울이 위쪽 벽에 거꾸로 붙어 잘렸다.
     *  - 이제 상단 벽 = 캔버스 y 0(상태바/펀치홀 바로 아래), 하단 벽 = 캔버스 y h(내비게이션 바 바로 위).
     *    `lcx` 는 벽에서 버블 중심까지의 로컬 거리 = 상단 `centerY`, 하단 `h − centerY`.
     *  - 상·하 도킹의 펄스 아이콘은 회전하지 않고 **화면 기준 똑바로(수평)** 벽 안쪽 중앙에 그린다.
     *    (예전에는 회전 프레임을 따라 90° 돌아가고, 좌표가 어긋나 화면 밖으로 잘렸다.)
     */
    private fun drawDockedDrop(canvas: Canvas, r: Float, w: Float, h: Float, dropAlpha: Float, blob: DockBlob, dropScale: Float) {
        canvas.save()
        // v1.5.3: 당기는 동안 액체 본체+장력 브릿지는 벽에 붙은 채 유지한다 — 중심 축소(dropScale)는 자유 원에만.
        //         (중심 축소를 벽 경로에 적용하면 벽 접점이 벽에서 떨어져 나간다)
        when (edge) {
            DockEdge.LEFT, DockEdge.RIGHT -> {
                val dockWall = dockWallFor(edge)
                val wallX = if (dockWall == DockWall.RIGHT) w else 0f
                canvas.save()
                // 착지 스쿼시는 벽 선을 축으로 — 벽에 붙은 기준선은 그대로 두고 몸만 눌린다(접선 연속 유지)
                canvas.scale(bodyScaleX, bodyScaleY, wallX, centerY)
                if (blob.stretch > MetaballGeometry.TENSION_MIN_STRETCH) {
                    buildTensionBridgePath(blobPath, r, MetaballGeometry.tensionBridgeFromBlob(blob, r), centerX, centerY, w, dockWall)
                } else {
                    buildDockedPath(blobPath, r, blob, centerX, centerY, w, dockWall)
                }
                canvas.drawPath(blobPath, fillPaint)
                canvas.restore()
                drawIcon(canvas, r, w, dropAlpha, blob, 1f, centerX, centerY, dockWall)
            }
            DockEdge.TOP -> {
                // 벽 = 캔버스 최상단 y = 0. rotate(+90°): 로컬 +x(깊이) → 화면 +y(아래), 로컬 +y → 화면 −x
                val wallY = 0f
                val lcx = centerY - wallY
                canvas.save()
                canvas.translate(centerX, wallY)
                canvas.rotate(90f)
                canvas.save()
                canvas.scale(bodyScaleX, bodyScaleY, 0f, 0f)
                if (blob.stretch > MetaballGeometry.TENSION_MIN_STRETCH) {
                    buildTensionBridgePath(blobPath, r, MetaballGeometry.tensionBridgeFromBlob(blob, r), lcx, 0f, h, DockWall.LEFT)
                } else {
                    buildDockedPath(blobPath, r, blob, lcx, 0f, h, DockWall.LEFT)
                }
                canvas.drawPath(blobPath, fillPaint)
                canvas.restore()
                canvas.restore()
                // 펄스 아이콘: 화면 기준 똑바로(수평), 벽에서 살짝 안쪽 중앙 — 절대 잘리지 않는다
                val inset = dockIconInsetPx(r, blob)
                canvas.save()
                // 상·하 도킹의 스쿼시는 벽 선(가로)을 축으로: 화면 x = 어깨(로컬 y) 방향, 화면 y = 깊이(로컬 x) 방향
                canvas.scale(bodyScaleY, bodyScaleX, centerX, wallY)
                drawPulseScreen(canvas, r, dropAlpha, centerX, centerY + inset)
                canvas.restore()
            }
            DockEdge.BOTTOM -> {
                // 벽 = 캔버스 최하단 y = h. rotate(−90°): 로컬 +x(깊이) → 화면 −y(위), 로컬 +y → 화면 +x
                val wallY = h
                val lcx = wallY - centerY
                canvas.save()
                canvas.translate(centerX, wallY)
                canvas.rotate(-90f)
                canvas.save()
                canvas.scale(bodyScaleX, bodyScaleY, 0f, 0f)
                if (blob.stretch > MetaballGeometry.TENSION_MIN_STRETCH) {
                    buildTensionBridgePath(blobPath, r, MetaballGeometry.tensionBridgeFromBlob(blob, r), lcx, 0f, h, DockWall.LEFT)
                } else {
                    buildDockedPath(blobPath, r, blob, lcx, 0f, h, DockWall.LEFT)
                }
                canvas.drawPath(blobPath, fillPaint)
                canvas.restore()
                canvas.restore()
                val inset = dockIconInsetPx(r, blob)
                canvas.save()
                canvas.scale(bodyScaleY, bodyScaleX, centerX, wallY)
                drawPulseScreen(canvas, r, dropAlpha, centerX, centerY - inset)
                canvas.restore()
            }
        }
        canvas.restore()
    }

    /**
     * 벽 → 위 필렛 원호 → 버블 원호 → 아래 필렛 원호 → 벽 을 잇는 하나의 닫힌 경로.
     * 모든 이음점에서 접선이 일치한다(G1): 벽 접점의 접선은 수직(벽과 나란함), 원 접점의 접선은 버블 원과 같다.
     * 좌표 ([cx], [cy]) 와 로컬 폭([wv]) 을 받아 좌우·상하(회전 프레임) 모두 같은 곡선을 쓴다.
     */
    private fun buildDockedPath(path: Path, r: Float, blob: DockBlob, cx: Float, cy: Float, wv: Float, dockWall: DockWall) {
        path.reset()
        val rho = blob.filletRadiusPx
        val theta = blob.attachAngleDeg
        val h = blob.wallHalfPx
        val overhang = blob.overhangPx
        val cyTop = cy - h   // 벽 위쪽 접점 y
        val cyBot = cy + h   // 벽 아래쪽 접점 y
        val rRectL = cx - r
        val rRectT = cy - r
        val rRectR = cx + r
        val rRectB = cy + r
        val bubbleSweep = 360f - 2f * theta

        if (dockWall == DockWall.LEFT) {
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
            val anchorX = wv + overhang
            path.moveTo(anchorX, cyTop)
            path.lineTo(wv, cyTop)
            // 위 필렛: 중심 (W-ρ, cyTop), 0° → 180°-θ
            path.arcTo(wv - 2f * rho, cyTop - rho, wv, cyTop + rho, 0f, 180f - theta, false)
            // 버블 원호: -θ → -(360-2θ) (각도 감소 = 반시계, 왼쪽을 크게 돌아)
            path.arcTo(rRectL, rRectT, rRectR, rRectB, -theta, -bubbleSweep, false)
            // 아래 필렛: 중심 (W-ρ, cyBot), 180°+θ → 360°
            path.arcTo(wv - 2f * rho, cyBot - rho, wv, cyBot + rho, 180f + theta, 180f - theta, false)
            path.lineTo(wv, cyBot)
            path.lineTo(anchorX, cyBot)
            path.close()
        }
    }

    /**
     * v1.5.3: 검은 △ 감성 장력 브릿지 경로 — 벽 접점에서 가늘고 매끈한 **오목 베지어 허리**([MetaballGeometry.TensionBridge.waistHalfPx])를
     * 거쳐 버블 원호에 접선으로 이어진다. 좌·우는 그대로, 상·하는 ±90° 회전한 로컬 왼쪽 벽 프레임에서 같은 곡선을 그린다.
     *  - 위/아래 대칭: 벽 → (3차 베지어) → 허리 → (3차 베지어) → 버블 부착점 → 원호 → 아래 대칭 → 벽
     *  - 모든 이음점 접선 연속: 벽 접점은 수직, 허리는 수평, 부착점은 버블 원 접선.
     */
    private fun buildTensionBridgePath(
        path: Path,
        r: Float,
        tb: MetaballGeometry.TensionBridge,
        cx: Float,
        cy: Float,
        wv: Float,
        dockWall: DockWall
    ) {
        path.reset()
        val w0 = tb.wallHalfPx
        val wh = tb.waistHalfPx
        val xw = tb.waistX
        val tx = tb.attachX
        val ty = tb.attachHalfY
        val th = tb.attachAngleDeg
        val rad = Math.toRadians(th.toDouble())
        val sinT = sin(rad).toFloat()
        val cosT = cos(rad).toFloat()
        // 허리 → 부착점 제어점 (MetaballGeometry.tensionUpperControls 와 같은 수식)
        val chordX = (tx - xw).coerceAtLeast(0f)
        val chordY = (ty - wh).coerceAtLeast(0f)
        val chord = hypot(chordX.toDouble(), chordY.toDouble()).toFloat()
        val k = 0.30f * chordX
        val b = minOf(
            0.45f * chord,
            0.95f * chordY / cosT.coerceAtLeast(0.05f),
            0.95f * chordX / sinT.coerceAtLeast(0.05f)
        )
        val overhang = MetaballGeometry.OVERHANG_PX
        val c1y = w0 - 0.55f * (w0 - wh)
        val bubbleSweep = 360f - 2f * th

        if (dockWall == DockWall.LEFT) {
            path.moveTo(-overhang, cy - w0)
            path.lineTo(0f, cy - w0)
            // 벽 → 허리 (위)
            path.cubicTo(0f, cy - c1y, 0.45f * xw, cy - wh, xw, cy - wh)
            // 허리 → 버블 위 부착점
            path.cubicTo(xw + k, cy - wh, tx - b * sinT, cy - ty + b * cosT, tx, cy - ty)
            // 버블 원호: 위 부착점(180°+θ) → 아래 부착점(180°−θ)
            path.arcTo(cx - r, cy - r, cx + r, cy + r, 180f + th, bubbleSweep, false)
            // 아래 부착점 → 허리
            path.cubicTo(tx - b * sinT, cy + ty - b * cosT, xw + k, cy + wh, xw, cy + wh)
            // 허리 → 벽 (아래)
            path.cubicTo(0.45f * xw, cy + wh, 0f, cy + c1y, 0f, cy + w0)
            path.lineTo(-overhang, cy + w0)
            path.close()
        } else {
            val anchorX = wv + overhang
            path.moveTo(anchorX, cy - w0)
            path.lineTo(wv, cy - w0)
            path.cubicTo(wv, cy - c1y, wv - 0.45f * xw, cy - wh, wv - xw, cy - wh)
            path.cubicTo(wv - (xw + k), cy - wh, wv - (tx - b * sinT), cy - ty + b * cosT, wv - tx, cy - ty)
            // 버블 원호: 위 부착점(−θ) → 아래 부착점(θ) (반시계 = 왼쪽을 크게 돌아)
            path.arcTo(cx - r, cy - r, cx + r, cy + r, -th, -bubbleSweep, false)
            path.cubicTo(wv - (tx - b * sinT), cy + ty - b * cosT, wv - (xw + k), cy + wh, wv - xw, cy + wh)
            path.cubicTo(wv - 0.45f * xw, cy + wh, wv, cy + c1y, wv, cy + w0)
            path.lineTo(anchorX, cy + w0)
            path.close()
        }
    }

    /**
     * v1.5.4: 도킹 물방울 위·아래(상·하는 좌·우)로 뻗는 은은한 실크 2~3가닥.
     *  - 로컬 도킹 프레임(벽 x=0 · +x 안쪽 · y 벽 방향)의 베이지어를 `drawTailRecoil` 과 같은 4방향 변환으로 그린다.
     *  - 본체 뒤(먼저)에 그려 실루엣 어깨에서 벽 바깥쪽으로 자연스럽게 이어지는 가닥만 보인다.
     */
    private fun drawDockSilk(canvas: Canvas, r: Float, w: Float, h: Float, alpha: Float) {
        if (alpha <= 0.01f) return
        // 실크 가닥 색 = 쨍한 테마 포인트(밝은 벽지·어두운 화면 모두에서 은은하게 보인다)
        val ink = HybridTint.colorsForArgb(accentColor).accentArgb
        val strands = DockSilk.strands()
        for (i in 0 until DockSilkSpec.STRAND_COUNT) {
            val s = strands.getOrNull(i) ?: continue
            val pts = DockSilk.localPoints(i, r)
            dockSilkPath.reset()
            dockSilkPath.moveTo(pts[0], pts[1])
            dockSilkPath.cubicTo(pts[2], pts[3], pts[4], pts[5], pts[6], pts[7])
            dockSilkPaint.strokeWidth = dp(s.strokeDp)
            val a = (s.alpha * alpha * 255f).roundToInt().coerceIn(0, 255)
            dockSilkPaint.color = withAlpha(ink, a)
            when (edge) {
                DockEdge.LEFT -> {
                    canvas.save()
                    canvas.translate(0f, centerY)
                    canvas.drawPath(dockSilkPath, dockSilkPaint)
                    canvas.restore()
                }
                DockEdge.RIGHT -> {
                    canvas.save()
                    canvas.translate(w, centerY)
                    canvas.scale(-1f, 1f)
                    canvas.drawPath(dockSilkPath, dockSilkPaint)
                    canvas.restore()
                }
                DockEdge.TOP -> {
                    // rotate(+90°): 로컬 +x(깊이) → 화면 +y(아래), 로컬 +y → 화면 −x
                    canvas.save()
                    canvas.translate(centerX, 0f)
                    canvas.rotate(90f)
                    canvas.drawPath(dockSilkPath, dockSilkPaint)
                    canvas.restore()
                }
                DockEdge.BOTTOM -> {
                    // rotate(−90°): 로컬 +x(깊이) → 화면 −y(위), 로컬 +y → 화면 +x
                    canvas.save()
                    canvas.translate(centerX, h)
                    canvas.rotate(-90f)
                    canvas.drawPath(dockSilkPath, dockSilkPaint)
                    canvas.restore()
                }
            }
        }
    }

    /**
     * v1.5.4: 가끔 안에 숨어 있다 다리 끝 1~2개가 물방울 가장자리 밖으로 살짝 꼼지락 내밀었다 들어간다.
     *  - 화면과 마주 보는 원호(벽 반대쪽 ±26~75°)에서 내민다 — 본체 뒤에 그려 밖으로 나온 끝만 보인다.
     *  - 몸통 딥 테마색 + 어두운 받침 + 관절 포인트(쨍한 테마색) + 작은 순백 반짝이.
     */
    private fun drawDockFidget(canvas: Canvas, r: Float, w: Float, h: Float, alpha: Float) {
        val pose = dockFidgetPose
        if (!pose.active || pose.extend <= 0.001f) return
        val colors = HybridTint.colorsForArgb(accentColor)
        // 벽 방향(중심 → 벽) · 안쪽 방향(벽 반대쪽, +x 로컬) · 벽을 따라가는 접선
        val wallX: Float
        val wallY: Float
        when (edge) {
            DockEdge.LEFT -> { wallX = -1f; wallY = 0f }
            DockEdge.RIGHT -> { wallX = 1f; wallY = 0f }
            DockEdge.TOP -> { wallX = 0f; wallY = -1f }
            DockEdge.BOTTOM -> { wallX = 0f; wallY = 1f }
        }
        val inX = -wallX
        val inY = -wallY
        // 접선 — 왼·오 도킹은 화면 아래(+y), 상·하 도킹은 화면 오른쪽(+x)이 leg 0..3 쪽
        val tanX = -wallY
        val tanY = wallX
        val outlineA = (alpha * 0.88f * 255f).roundToInt().coerceIn(0, 255)
        val bodyA = (alpha * 255f).roundToInt().coerceIn(0, 255)
        for (k in 0..1) {
            val leg = if (k == 0) pose.legA else pose.legB
            if (leg < 0 || leg >= DockFidgetSpec.LEG_COUNT) continue
            val side = if (leg < 4) -1f else 1f
            val idx = leg % 4
            val thetaDeg = FIDGET_LEG_ANGLES[idx]
            val th = Math.toRadians(thetaDeg.toDouble()).toFloat()
            val dx = inX * cos(th) + tanX * side * sin(th)
            val dy = inY * cos(th) + tanY * side * sin(th)
            // 길이 방향에 수직인 벡터(꼼지락 휨)
            val px = -dy
            val py = dx
            val ext = pose.extend * (if (k == 0) 1f else 0.82f)
            val wob = sin(6.2831853f * DockFidgetSpec.WIGGLE_HZ * pose.progress + leg * 0.9f)
            val rootR = r * (DockFidgetSpec.EXTEND_BASE_FRAC - 0.06f)
            val tipR = r * (DockFidgetSpec.EXTEND_BASE_FRAC + 0.12f + DockFidgetSpec.EXTEND_MAX_FRAC * ext)
            val bend = side * r * (0.06f + 0.06f * wob)
            val rx = centerX + dx * rootR
            val ry = centerY + dy * rootR
            val tx = centerX + dx * tipR + px * bend
            val ty = centerY + dy * tipR + py * bend
            val mx = centerX + dx * ((rootR + tipR) * 0.52f) + px * bend * 0.35f
            val my = centerY + dy * ((rootR + tipR) * 0.52f) + py * bend * 0.35f
            fidgetPath.reset()
            fidgetPath.moveTo(rx, ry)
            fidgetPath.quadTo(mx, my, tx, ty)
            // 어두운 받침 → 딥 테마 바디 → 관절(쨍한 포인트) → 작은 순백 반짝이
            fidgetOutlinePaint.strokeWidth = dp(3.8f)
            fidgetOutlinePaint.color = withAlpha(FIDGET_OUTLINE, outlineA)
            canvas.drawPath(fidgetPath, fidgetOutlinePaint)
            fidgetLegPaint.strokeWidth = dp(2.4f)
            fidgetLegPaint.color = withAlpha(colors.bodyArgb, bodyA)
            canvas.drawPath(fidgetPath, fidgetLegPaint)
            // 관절 포인트 — 가장자리 밖으로 나온 부분(내민 만큼)에 보인다
            val jointR = r * (DockFidgetSpec.EXTEND_BASE_FRAC + 0.12f + DockFidgetSpec.EXTEND_MAX_FRAC * ext * 0.86f)
            val jx = centerX + dx * jointR + px * bend * 0.8f
            val jy = centerY + dy * jointR + py * bend * 0.8f
            fidgetJointPaint.color = withAlpha(colors.accentArgb, bodyA)
            canvas.drawCircle(jx, jy, dp(1.7f), fidgetJointPaint)
            // 끝 반짝이 — 순백
            fidgetJointPaint.color = withAlpha(0xFFFFFFFF.toInt(), (alpha * 0.9f * 255f).roundToInt().coerceIn(0, 255))
            canvas.drawCircle(tx, ty, dp(1.0f), fidgetJointPaint)
        }
    }

    /**
     * v1.5.3: `톡!` 끊긴 뒤 벽 쪽에 뾰족하게 남은 잔여 꼭지(테일) — 스프링/감쇠 진동으로 벽 속으로 빨려 들어간다.
     *  로컬 프레임(벽 = x 0, 안쪽 = +x, 중심선 = y 0)으로 뾰족한 물방울 꼬리를 그린 뒤 4방향 벽으로 회전·반전한다.
     */
    private fun drawTailRecoil(canvas: Canvas, w: Float) {
        if (!tailRecoilActive || tailRecoilProgress >= 1f) return
        val h = if (height > 0) height.toFloat() else w * 2f
        val half = MetaballGeometry.tailRecoilHalfPx(tailRecoilBaseHalfPx, tailRecoilProgress)
        val len = MetaballGeometry.tailRecoilLengthAt(tailRecoilLengthPx, tailRecoilProgress)
        if (half <= 0.05f || len <= 0.05f) return
        fillPaint.color = accentColor
        fillPaint.alpha = (Color.alpha(accentColor) * bodyAlpha.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
        val over = MetaballGeometry.OVERHANG_PX
        tailPath.reset()
        tailPath.moveTo(-over, -half)
        tailPath.lineTo(0f, -half)
        // 오목한 곡선으로 뾰족한 끝(len, 0)까지
        tailPath.cubicTo(len * 0.30f, -half, len * 0.62f, -half * 0.30f, len, 0f)
        tailPath.cubicTo(len * 0.62f, half * 0.30f, len * 0.30f, half, 0f, half)
        tailPath.lineTo(-over, half)
        tailPath.close()
        when (tailRecoilEdge) {
            DockEdge.LEFT -> {
                canvas.save()
                canvas.translate(0f, tailRecoilAlong)
                canvas.drawPath(tailPath, fillPaint)
                canvas.restore()
            }
            DockEdge.RIGHT -> {
                canvas.save()
                canvas.translate(w, tailRecoilAlong)
                canvas.scale(-1f, 1f)
                canvas.drawPath(tailPath, fillPaint)
                canvas.restore()
            }
            DockEdge.TOP -> {
                // rotate(+90°): 로컬 +x(깊이) → 화면 +y(아래), 로컬 +y → 화면 −x
                canvas.save()
                canvas.translate(tailRecoilAlong, 0f)
                canvas.rotate(90f)
                canvas.drawPath(tailPath, fillPaint)
                canvas.restore()
            }
            DockEdge.BOTTOM -> {
                // rotate(−90°): 로컬 +x(깊이) → 화면 −y(위), 로컬 +y → 화면 +x
                canvas.save()
                canvas.translate(tailRecoilAlong, h)
                canvas.rotate(-90f)
                canvas.drawPath(tailPath, fillPaint)
                canvas.restore()
            }
        }
    }

    /**
     * v1.5.1: 도킹 시 아이콘을 벽에서 살짝 안쪽으로 미는 거리(px).
     * 원 중심이 벽 쪽(0.92R)에 있어 아이콘이 벽에 쏠려 보이지 않게 `0.06R × (θ/90°) × (1−stretch)`.
     */
    private fun dockIconInsetPx(r: Float, blob: DockBlob?): Float {
        if (blob == null || blob.attachAngleDeg < MIN_ATTACH_DEG) return 0f
        return ICON_DOCK_INSET_FACTOR * r *
            (blob.attachAngleDeg / 90f).coerceIn(0f, 1f) * (1f - blob.stretch.coerceIn(0f, 1f))
    }

    /** v1.5.1: 화면 좌표계에서 **똑바로 선(수평)** 보이스 펄스 아이콘 — 상·하 도킹도 회전하지 않는다. */
    private fun drawPulseScreen(canvas: Canvas, r: Float, alpha: Float, cx: Float, cy: Float) {
        iconPaint.color = ColorMath.iconOnAccent(accentColor)
        iconPaint.alpha = (255 * alpha).roundToInt().coerceIn(0, 255)
        iconPaint.strokeWidth = VoicePulseIcon.strokeWidth(r)
        VoicePulseIcon.buildPath(pulsePath, cx, cy, r)
        canvas.drawPath(pulsePath, iconPaint)
    }

    /** 버블 안의 '보이스 펄스 라인' 아이콘(v1.2.1) — 좌·우 도킹/자유 상태(로컬 프레임 그대로)에 쓴다. */
    private fun drawIcon(
        canvas: Canvas,
        r: Float,
        w: Float,
        alpha: Float,
        blob: DockBlob?,
        iconScale: Float,
        cx: Float,
        cy: Float,
        dockWall: DockWall
    ) {
        // 도킹 상태에서는 원 중심이 벽 쪽(0.92R)에 있어 아이콘이 벽에 쏠려 보이지 않게 살짝 안쪽으로 민다
        var icx = cx
        val inward = dockIconInsetPx(r, blob)
        icx += if (dockWall == DockWall.LEFT) inward else -inward
        canvas.save()
        if (blob != null) {
            val wallX = if (dockWall == DockWall.RIGHT) w else 0f
            canvas.scale(bodyScaleX, bodyScaleY, wallX, cy)
        } else {
            canvas.scale(bodyScaleX, bodyScaleY, cx, cy)
        }
        if (iconScale < 0.999f) canvas.scale(iconScale, iconScale, icx, cy)
        drawPulseScreen(canvas, r, alpha, icx, cy)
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

    /**
     * v1.4.0 → v1.5.0: 물방울이 변신한 타란툴라 — 손가락 밖(오프셋)에서 이동 방향 회전(눈이 앞을 본다) +
     * 아장아장 걷기 포즈(틸트·스쿼시/스트레치·바운스·호흡 맥동).
     */
    private fun drawSpider(canvas: Canvas, r: Float, morph: Float, alpha: Float) {
        // v1.5.4: 타란툴라 = 테마 컬러 하나로 실시간 합성한 하이브리드 비트맵(바디·포인트·순백/눈/외곽선 3단)
        val bmp = spiderBitmapFor(accentColor) ?: return
        val m = morph.coerceIn(0f, 1f)
        // v1.5.3: 스케일은 서비스가 뽑힘(0.55→0.92)·팝인(0.88→1.12→1.0)을 계산해 넘긴다
        val size = r * SpiderWebGeometry.SPIDER_SIZE_FACTOR * spiderScaleFactor
        val left = -SpiderWebGeometry.SPIDER_PIVOT_X * size
        val top = -SpiderWebGeometry.SPIDER_PIVOT_Y * size
        spiderDst.set(left, top, left + size, top + size)
        // v1.5.3: 물방울에서 뽑혀 나오며 알파 0.2→1.0 (물방울→거미 모핑)
        spiderPaint.alpha = (255f * alpha * SpiderWebGeometry.pullOutAlpha(m)).roundToInt().coerceIn(0, 255)
        val sx = centerX + spiderOffsetX
        val sy = centerY + spiderOffsetY
        canvas.save()
        // 통통 발걸음 바운스는 수직 축으로 톡톡
        canvas.translate(sx, sy - gaitBobPx)
        // 눈이 진행 방향을 정면으로 보도록 회전 + 아장아장 보행 틸트
        canvas.rotate(spiderRotationDeg + gaitTiltDeg)
        val scX = gaitScaleX * gaitBreath
        val scY = gaitScaleY * gaitBreath
        if (scX != 1f || scY != 1f) canvas.scale(scX, scY)
        // v1.5.3: PNG 한 장을 6×6 메시로 휘어 다리 8개가 실제로 사박사박 교차 보행한다
        SpiderGait.buildLegMesh(spiderMeshVerts, left, top, size, gaitPhase, gaitEnergy)
        canvas.drawBitmapMesh(
            bmp,
            SpiderGaitSpec.MESH_COLS - 1,
            SpiderGaitSpec.MESH_ROWS - 1,
            spiderMeshVerts,
            0,
            null,
            0,
            spiderPaint
        )
        canvas.restore()
    }

    /** v1.5.0: 이동 중 뒤로 아주 은은하게 남았다 사라지는 작은 실크·발자국 점 2~3개(0.35초). */
    private fun drawFootprints(canvas: Canvas) {
        if (footprintList.isEmpty()) return
        val ink = ColorMath.iconOnAccent(accentColor)
        for (f in footprintList) {
            val a = SpiderGait.footprintAlpha(f.ageSec)
            if (a <= 0.002f) continue
            val life = (f.ageSec / SpiderGaitSpec.FOOTPRINT_LIFE_SEC).coerceIn(0f, 1f)
            val rr = dp(SpiderGaitSpec.FOOTPRINT_RADIUS_DP) * (1f - 0.45f * life)
            footprintPaint.color = withAlpha(ink, (a * 255f).roundToInt().coerceIn(0, 255))
            // 작은 발자국 한 쌍처럼 아주 옅은 점 두 개
            canvas.drawCircle(f.x - rr * 0.9f, f.y, rr * 0.85f, footprintPaint)
            canvas.drawCircle(f.x + rr * 0.9f, f.y - rr * 0.55f, rr * 0.85f, footprintPaint)
        }
    }

    /**
     * v1.4.0 → v1.5.0 풀 🕸 웹 — 화면 끝까지 꽉 차는 더 짙고 선명한 거미줄.
     *  - 중심 = 도킹 앵커를 화면 중앙 쪽으로 [SpiderWebGeometry.CENTER_BIAS] 만큼 당긴 편향점
     *  - 최대 반지름 = 중심에서 가장 먼 모서리까지([SpiderWebGeometry.coverRadius]) → 네 모서리 끝까지 닿는다
     *  - 방사선 12가닥(360° 균등) + 오목한 동심 나선 8겹(가닥 사이 제어점은 중심 쪽 RING_SAG)
     *  - 거미 시각 중심과 가까운 가닥은 장력 제어점으로 휜다(quadratic bezier)
     *  - v1.5.0: 어두운 받침(+1.2dp, α×0.68) + 밝은/테마 대비 실선(2.0dp, 최대 α 0.96) 이중 톤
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
        /** 웹 실선 두께(dp, v1.5.0: 1.6 → 2.0dp — 조금 더 짙게). */
        const val WEB_STROKE_DP = 2.0f
        /** 웹 어두운 받침(그림자) 두께 추가분(dp, 1.0 → 1.2). */
        const val WEB_SHADOW_EXTRA_DP = 1.2f
        /** 웹 어두운 받침 알파 배수(0.55 → 0.68). */
        const val WEB_SHADOW_ALPHA = 0.68f
        /** 실크 라인 두께(dp). */
        const val SILK_STROKE_DP = 1.4f
        /** 실크 라인 최대 알파. */
        const val SILK_ALPHA = 0.85f
        /** 파리·반딧불 날갯짓 주파수(Hz). */
        const val FLY_FLAP_HZ = 9f
        /** 반딧불 후광 맥동 주파수(Hz). */
        const val FIREFLY_PULSE_HZ = 2.1f
        /** v1.5.4: 꼼지락 다리 끝이 나오는 각도(벽 반대쪽 원호 기준 ±26~75°) — leg 0..3 / 4..7. */
        val FIDGET_LEG_ANGLES = floatArrayOf(26f, 44f, 62f, 76f)
        /** v1.5.4: 꼼지락 다리 받침 외곽선 색(짙은 먹청록). */
        const val FIDGET_OUTLINE = 0xFF0A1A1F.toInt()
    }
}
