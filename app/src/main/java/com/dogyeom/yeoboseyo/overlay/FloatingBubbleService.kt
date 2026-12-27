package com.dogyeom.yeoboseyo.overlay

import android.Manifest
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.dogyeom.yeoboseyo.MainActivity
import com.dogyeom.yeoboseyo.R
import com.dogyeom.yeoboseyo.core.AppSettings
import com.dogyeom.yeoboseyo.core.AppTarget
import com.dogyeom.yeoboseyo.core.BubbleGeometry
import com.dogyeom.yeoboseyo.core.ClipboardAction
import com.dogyeom.yeoboseyo.core.ClipboardSink
import com.dogyeom.yeoboseyo.core.ColorMath
import com.dogyeom.yeoboseyo.core.DockWall
import com.dogyeom.yeoboseyo.core.HoldSettingsSpec
import com.dogyeom.yeoboseyo.core.HoldToSettingsGesture
import com.dogyeom.yeoboseyo.core.MetaballGeometry
import com.dogyeom.yeoboseyo.core.RadialDialGeometry
import com.dogyeom.yeoboseyo.core.RecognizerText
import com.dogyeom.yeoboseyo.core.SafeRect
import com.dogyeom.yeoboseyo.core.ShareChip
import com.dogyeom.yeoboseyo.core.ShareRowOps
import com.dogyeom.yeoboseyo.core.ShareUiMode
import com.dogyeom.yeoboseyo.core.SpiderOffsetGeometry
import com.dogyeom.yeoboseyo.core.SpiderPreyGame
import com.dogyeom.yeoboseyo.core.SpiderPreySpec
import com.dogyeom.yeoboseyo.core.SpiderWebGeometry
import com.dogyeom.yeoboseyo.core.SquashStretch
import com.dogyeom.yeoboseyo.core.WallSnapMotion
import com.dogyeom.yeoboseyo.core.WebBoard
import com.dogyeom.yeoboseyo.core.YeoboseyoPalette
import com.dogyeom.yeoboseyo.data.AppPrefs
import com.dogyeom.yeoboseyo.data.AppRepository
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * 다른 앱 위에 뜨는 포인트 컬러 마이크 버블(FGS)과, 버블을 누르면 열리는
 * 슬림 인식 캡슐(실시간 STT) · 초컴팩트 한 손 부채꼴 다이얼(기본 공유 UI) · 하단 캡슐 공유 칩을 담당한다.
 *  - 1탭: 말하고(STT) → 끝나면 부채꼴 다이얼(또는 설정에 따라 하단 캡슐)에서 클립보드·앱 선택.
 *  - 길게 누르기(약 400ms): 다이얼 먼저 → 대상 선택 → 바로 말하기(STT) → 인식 끝나면 그 대상으로 즉시 복사/공유.
 *  - 5초 꾹 누르기(기본 ON, 설정에서 끔): 1.0~5.0초 버블 테두리에 진행 링이 차오르고, 5.0초에 다이얼을 닫고
 *    뚜렷한 진동과 함께 설정 화면을 연다. 드래그로 메타볼을 떼어내는 순간 취소된다.
 *  - 버블은 쫀득한 메타볼: 벽에 붙으면 오목한 필렛으로 녹아 붙고, 끌어떼면 액체 다리가 늘다가 임계 거리에서 ‘톡’ 끊어진다.
 *    실제 모양은 전체 화면 FLAG_NOT_TOUCHABLE 캔버스(BubbleMetaballView)가 그리고, 터치 타깃은 기존 버블 크기 창 그대로다.
 *  - 인식 완료 시 자동 복사하지 않는다 — '클립보드'를 골랐을 때만 복사하고 배지·토스트 없이 닫는다.
 *  - 음성 오디오 파일은 어디에도 저장하지 않는다. 변환된 글자만 히스토리에 남는다.
 */
class FloatingBubbleService : Service(), RecognitionListener {

    companion object {
        const val ACTION_START = "com.dogyeom.yeoboseyo.action.START"
        const val ACTION_STOP = "com.dogyeom.yeoboseyo.action.STOP"
        const val ACTION_REFRESH = "com.dogyeom.yeoboseyo.action.REFRESH"

        private const val BUBBLE_BASE_DP = 56
        private const val TOP_MARGIN_DP = 56
        private const val BOTTOM_RESERVED_DP = 96
        private const val LONG_PRESS_MS = HoldSettingsSpec.LONG_PRESS_MS
        /** 5초 꾹 누르기 진행 링·프레임 갱신 주기(약 60fps). */
        private const val FRAME_MS = 16L
        /** 벽 착지 후 필렛이 차오르는 시간(초). */
        private const val FILLET_RAMP_SEC = 0.12f
        /** v1.3.0: 드래그 방향을 갱신할 최소 프레임 이동(px) — 손 떨림 무시. */
        private const val DRAG_DIRECTION_MIN_STEP_PX = 1.0f
        /** v1.3.0: 손을 뗄 때 방향을 갱신할 최소 속도(px/s). */
        private const val RELEASE_DIRECTION_MIN_VELOCITY = 120f
        /** v1.4.0: 거미 시각 중심이 화면 가장자리에 닿지 않도록 남기는 여유(dp). */
        private const val SPIDER_SCREEN_MARGIN_DP = 10

        @Volatile
        var isRunning: Boolean = false
            private set
    }

    private enum class CapsuleState { HIDDEN, LISTENING, DONE, EMPTY }

    /** 다이얼을 띄운 이유 — 1탭(STT 후 선택) 또는 길게 누르기(대상 먼저 선택 → STT). */
    private enum class DialMode { AFTER_STT, PRESELECT }

    private lateinit var wm: WindowManager
    private val main = Handler(Looper.getMainLooper())

    private var prefsSp: SharedPreferences? = null

    // ── 버블 ────────────────────────────────────────────────
    /** 터치 타깃(기존 버블 크기 창). 배경·아이콘은 그리지 않는다 — 모양은 [metaballView] 가 그린다. */
    private var bubbleView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var bubbleSizePx = 0

    // ── 메타볼 캔버스 오버레이(전체 화면 · FLAG_NOT_TOUCHABLE) ──
    private var metaballView: BubbleMetaballView? = null
    private var metaballParams: WindowManager.LayoutParams? = null
    /** 버블이 붙어 있는(또는 끌어떼기 시작한) 벽. */
    private var dockWall: DockWall = DockWall.RIGHT
    /** 벽에 붙어 필렛/다리를 그리는 중인지. false = 자유 원(떼어낸 뒤·스냅 이동 중). */
    private var attachedToWall: Boolean = true
    /** 액체 다리 늘어남 0~1. */
    private var bridgeStretch: Float = 0f
    /** 필렛/다리 표시 정도 0~1(착지 때 차오른다). */
    private var filamentFillet: Float = 1f

    // ── 물리(스쿼시/스트레치 · 벽 스냅) ──────────────────────
    private val squash = SquashStretch()
    private val wallSnap = WallSnapMotion()
    private var snapFillet: Float = 0f
    private var frameScheduled = false
    private var lastFrameAt = 0L

    // ── v1.3.0: 드래그 거미 웹 변신 ──────────────────────────
    /** 설정 스위치(기본 ON) — OFF 면 v1.2.1 물방울 그대로. */
    private var spiderEnabled: Boolean = true
    /** 손가락으로 끌어당기는 중(거미 진행도 > 0). */
    private var spiderDragging: Boolean = false
    /** 손을 뗀 뒤 벽으로 스냅 이동 중(거미 유지). */
    private var spiderInFlight: Boolean = false
    /** 벽에 착지한 뒤 모핑 복귀·웹 페이드아웃 진행 중. */
    private var spiderLanded: Boolean = false
    /** 0 = 물방울+펄스, 1 = 거미. */
    private var spiderMorph: Float = 0f
    /** 0~1 변신 진행도(드래그 거리 기반). */
    private var spiderProgress: Float = 0f
    private var spiderReleaseMorph: Float = 0f
    private var spiderReleaseProgress: Float = 0f
    /** 1 = 진행도 그대로, 착지 후 1→0 으로 웹 페이드아웃. */
    private var webFade: Float = 0f
    /** low-pass 스무딩된 거미 회전 각도(도). */
    private var spiderRotDeg: Float = 0f
    private var spiderTargetRotDeg: Float = 0f
    /** 첫 드래그 방향을 잡았는지 — 첫 방향에서 회전을 바로 맞춘다. */
    private var spiderRotInit: Boolean = false
    /** 걷기 흔들림 시간(초). */
    private var spiderWobbleTime: Float = 0f
    /** 착지 후 경과 시간(초). */
    private var spiderLandElapsed: Float = 0f
    /** 드래그 시작 순간의 버블 중심(px) — 진행도 기준점. */
    private var dragStartCx: Float = 0f
    private var dragStartCy: Float = 0f
    private var lastDragCx: Float = 0f
    private var lastDragCy: Float = 0f
    /** 거미 웹 앵커 = 도킹했던 벽 가장자리 부착 지점(px). */
    private var webAnchorX: Float = 0f
    private var webAnchorY: Float = 0f

    // ── v1.4.0: 손가락 오프셋 · 날아가는 실크 · 먹잇감 미니게임 ──
    /** 터치 중심 대비 거미 시각 중심의 오프셋(px) — 손가락 밖(위쪽 우선 42~48dp)으로 기어나온다. */
    private var spiderOffsetX: Float = 0f
    private var spiderOffsetY: Float = 0f
    /** low-pass 로 따라갈 오프셋 목표(px). */
    private var spiderOffsetTargetX: Float = 0f
    private var spiderOffsetTargetY: Float = 0f
    /** low-pass 스무딩된 드래그 방향 단위 벡터(오프셋 방향 성분). */
    private var spiderDirX: Float = 0f
    private var spiderDirY: Float = 0f
    private var spiderDirTargetX: Float = 0f
    private var spiderDirTargetY: Float = 0f
    /** 손을 떼고 벽으로 날아가는 동안에만 true — 거미 꼬리 → 도착 벽 앵커(px) 실크 라인. */
    private var silkVisible: Boolean = false
    private var silkAnchorX: Float = 0f
    private var silkAnchorY: Float = 0f
    /** 드래그 세션 먹잇감 미니게임(순수 상태) — 최고 기록 저장은 AppRepository. */
    private val preyGame = SpiderPreyGame()
    /** v1.4.0: 캡슐 창이 열려 있는 동안만 등록하는 예측형 뒤로가기 콜백. */
    private var capsuleBackCallback: OnBackInvokedCallback? = null

    // ── 5초 꾹 누르기 → 설정 ────────────────────────────────
    private val holdGesture = HoldToSettingsGesture()
    /** 5초 동작이 실행됨 — 그 손가락의 남은 UP/MOVE 를 삼킨다. */
    private var holdTriggered = false

    private val frameRunnable = object : Runnable {
        override fun run() {
            frameScheduled = false
            stepFrame()
        }
    }

    private val holdTicker = object : Runnable {
        override fun run() {
            if (stopping) return
            if (!holdGesture.isHolding) {
                metaballView?.setHoldProgress(0f)
                return
            }
            val now = SystemClock.uptimeMillis()
            metaballView?.setHoldProgress(holdGesture.progress(now))
            if (holdGesture.shouldTrigger(now)) {
                holdGesture.consumeTrigger()
                triggerHoldSettings()
                return
            }
            main.postDelayed(this, FRAME_MS)
        }
    }

    // ── 캡슐 ────────────────────────────────────────────────
    private var capsuleRoot: LinearLayout? = null
    private var capsuleParams: WindowManager.LayoutParams? = null
    private var shareScroll: HorizontalScrollView? = null
    private var shareRow: LinearLayout? = null
    private var waveform: WaveformView? = null
    private var statusView: TextView? = null
    private var textView: TextView? = null
    private var topActions: LinearLayout? = null
    private var bottomActions: LinearLayout? = null

    private var state = CapsuleState.HIDDEN
    private var finalText: String = ""
    private var stopping = false

    // ── 부채꼴 다이얼 ───────────────────────────────────────
    private var dialView: RadialDialView? = null
    private var dialParams: WindowManager.LayoutParams? = null
    private var dialChips: List<ShareChip> = emptyList()
    private var dialMode: DialMode = DialMode.AFTER_STT
    /** 길게 누르기로 미리 고른 대상 — STT 가 끝나면 이 대상으로 바로 복사/공유한다. */
    private var pendingTarget: ShareChip? = null

    // ── 음성 인식 ────────────────────────────────────────────
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private val recognizerText = RecognizerText()

    private val clipboardSink = object : ClipboardSink {
        override fun copy(label: String, text: String): Boolean {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
            cm.setPrimaryClip(ClipData.newPlainText(label, text))
            return true
        }
    }

    private fun accentHex(): String = AppRepository.settings.value.accentColorHex

    private fun accentArgb(): Int = OverlayColors.accent(accentHex())

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            AppPrefs.KEY_SETTINGS -> main.post {
                if (stopping) return@post
                applyAppearance()
                val accent = accentArgb()
                dialView?.setAccent(accent)
                if (state == CapsuleState.DONE && capsuleRoot != null) rebuildShareRow()
            }
            AppPrefs.KEY_RECENT -> main.post {
                if (stopping) return@post
                if (state == CapsuleState.DONE && capsuleRoot != null) rebuildShareRow()
            }
        }
    }

    // ── 서비스 수명 ─────────────────────────────────────────

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        AppRepository.init(this)
        isRunning = true
        prefsSp = AppPrefs(this).sp.also { it.registerOnSharedPreferenceChangeListener(prefListener) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return try {
            ServiceCompat.startForeground(
                this,
                NotificationHelper.NOTIF_ID,
                NotificationHelper.build(this),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "다른 앱 위에 표시 권한이 필요해요", Toast.LENGTH_LONG).show()
                stopSelf()
                return START_NOT_STICKY
            }
            if (bubbleView == null) addBubble()
            applyAppearance()
            START_STICKY
        } catch (e: SecurityException) {
            Toast.makeText(this, "마이크 권한을 허용해야 플로팅 버튼을 켤 수 있어요", Toast.LENGTH_LONG).show()
            stopSelf()
            START_NOT_STICKY
        } catch (e: IllegalStateException) {
            // 백그라운드에서 FGS 시작이 막힌 경우 등
            Toast.makeText(this, "플로팅 버튼을 다시 켜 주세요", Toast.LENGTH_SHORT).show()
            stopSelf()
            START_NOT_STICKY
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        main.post { onScreenChanged() }
    }

    override fun onDestroy() {
        stopping = true
        isRunning = false
        main.removeCallbacks(frameRunnable)
        main.removeCallbacks(holdTicker)
        frameScheduled = false
        prefsSp?.unregisterOnSharedPreferenceChangeListener(prefListener)
        stopRecognition(cancel = true)
        recognizer?.destroy()
        recognizer = null
        removeDialWindow()
        removeCapsuleWindow()
        removeBubbleWindow()
        AppRepository.updateSettings(this) { it.copy(bubbleEnabled = false) }
        super.onDestroy()
    }

    // ── 화면 계산 ───────────────────────────────────────────

    private fun screenSize(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            b.width() to b.height()
        } else {
            val dm = resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
    }

    @Suppress("DEPRECATION")
    private fun navBarHeight(): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val insets = wm.currentWindowMetrics.windowInsets
                .getInsets(WindowInsets.Type.navigationBars())
            return insets.bottom
        }
        val resId = resources.getIdentifier("navigation_bar_height", "dimen", "android")
        return if (resId > 0) resources.getDimensionPixelSize(resId) else dp(48)
    }

    private fun bubbleDiameterPx(sizePct: Int): Int =
        (dp(BUBBLE_BASE_DP) * sizePct.coerceIn(AppSettings.MIN_SIZE_PCT, AppSettings.MAX_SIZE_PCT) / 100f)
            .toInt().coerceAtLeast(dp(20))

    /**
     * v1.2.1 완만한 물방울 도킹: 버블 중심이 벽에서 `0.92R` 만큼만 떨어져 살짝 파고든다.
     * 도킹된 버블 창의 좌상단 x 는 벽에서 이 값(양수)만큼 화면 밖으로 나간다(왼쪽 벽 -inset, 오른쪽 벽 sw-size+inset).
     * BubbleGeometry.snap/snapToWall 은 '화면 안쪽 여백(edgeMargin)'을 받으므로 음수로 넘긴다.
     */
    private fun dockInsetPx(sizePx: Int): Int =
        (sizePx / 2f * MetaballGeometry.DOCK_SINK_FACTOR).roundToInt()

    private fun dockEdgeMargin(sizePx: Int): Int = -dockInsetPx(sizePx)

    private fun overlayType(): Int = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

    private fun onScreenChanged() {
        val lp = bubbleParams ?: return
        val view = bubbleView ?: return
        val (sw, sh) = screenSize()
        val snapped = BubbleGeometry.snap(
            lp.x, lp.y, lp.width, sw, sh,
            dockEdgeMargin(lp.width), dp(TOP_MARGIN_DP), dp(BOTTOM_RESERVED_DP)
        )
        lp.x = snapped.first
        lp.y = snapped.second
        if (view.isAttachedToWindow) wm.updateViewLayout(view, lp)
        // 메타볼 상태도 새 화면 크기·벽에 맞춘다(도킹 상태로)
        wallSnap.cancel()
        attachedToWall = true
        bridgeStretch = 0f
        filamentFillet = 1f
        squash.reset()
        dockWall = MetaballGeometry.wallFor(lp.x + lp.width / 2f, sw.toFloat())
        resetSpiderVisual()
        syncMetaballGeometry()
        val cParams = capsuleParams
        val cRoot = capsuleRoot
        if (cParams != null && cRoot != null) {
            cParams.width = (sw - dp(16)).coerceAtLeast(dp(200))
            if (cRoot.isAttachedToWindow) wm.updateViewLayout(cRoot, cParams)
            applyCapsuleBottomPadding(cRoot)
        }
        // 다이얼이 열려 있으면 새 화면 크기로 다시 배치한다
        if (dialView != null) {
            val mode = dialMode
            removeDialWindow()
            openDial(mode)
        }
    }

    // ── 버블 (쫀득한 메타볼 + 터치 타깃 분리) ───────────────

    private fun addBubble() {
        val s = AppRepository.settings.value
        val sizePx = bubbleDiameterPx(s.bubbleSizePct)
        bubbleSizePx = sizePx

        // 터치 타깃: 기존 버블과 같은 크기의 투명한 창 — 1탭/길게/5초/드래그 판정만 맡는다.
        // (배경·아이콘은 여기서 그리지 않는다. 모양은 아래 전체 화면 비터치 캔버스가 그린다.)
        val view = FrameLayout(this).apply {
            contentDescription = "여보세요 음성 인식"
            isClickable = true
            isFocusable = true
        }

        val (sw, sh) = screenSize()
        // 도킹 x 가 왼쪽 벽에서 -1px 안팎(음수)일 수 있으므로 저장 여부는 y(기본 -1, 실제는 topMargin 이상)로 판단한다
        val edge = dockEdgeMargin(sizePx)
        val top = dp(TOP_MARGIN_DP)
        val bottom = dp(BOTTOM_RESERVED_DP)
        val pos = if (s.bubbleY >= 0) {
            BubbleGeometry.snap(s.bubbleX, s.bubbleY, sizePx, sw, sh, edge, top, bottom)
        } else {
            BubbleGeometry.defaultPosition(sizePx, sw, sh, edge, top, bottom)
        }
        val lp = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = pos.first
            y = pos.second
        }
        attachBubbleTouch(view, lp)
        wm.addView(view, lp)
        bubbleView = view
        bubbleParams = lp

        // 도킹 상태 초기화 — 저장된 위치는 항상 가장자리에 붙어 있다
        dockWall = MetaballGeometry.wallFor(lp.x + sizePx / 2f, sw.toFloat())
        attachedToWall = true
        bridgeStretch = 0f
        filamentFillet = 1f
        squash.reset()
        wallSnap.cancel()

        // 실제 모양(본체·아이콘·필렛·다리·진행 링·거미 웹)은 전체 화면 비터치 캔버스가 그린다
        addMetaballView()
        syncMetaballStyle()
        spiderEnabled = s.spiderDragEnabled
        resetSpiderVisual()
        syncMetaballGeometry()
    }

    /** 전체 화면 FLAG_NOT_TOUCHABLE 캔버스 — 터치는 아래의 터치 타깃 창으로 그대로 통과한다. */
    private fun addMetaballView() {
        if (metaballView != null) return
        val v = BubbleMetaballView(this)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
        }
        runCatching { wm.addView(v, params) }.onFailure { return }
        metaballView = v
        metaballParams = params
    }

    private fun removeMetaballWindow() {
        val v = metaballView ?: return
        metaballView = null
        metaballParams = null
        if (v.isAttachedToWindow) runCatching { wm.removeView(v) }
    }

    /** 다이얼이 열릴 때: 진행 링이 다이얼 스크림에 가리지 않도록 메타볼 캔버스를 다이얼 위로 올리고 본체는 숨긴다. */
    private fun raiseMetaballAboveDial() {
        val v = metaballView ?: return
        val p = metaballParams ?: return
        if (!v.isAttachedToWindow) return
        runCatching {
            wm.removeView(v)
            wm.addView(v, p)
        }
        v.setDialOverlay(true)
    }

    private fun syncMetaballStyle() {
        val v = metaballView ?: return
        val s = AppRepository.settings.value
        v.setBodyStyle(accentArgb(), s.bubbleAlphaPct / 100f, bubbleSizePx / 2f)
    }

    /** 서비스 상태(중심·벽·필렛·다리·스쿼시)를 캔버스에 반영한다. */
    private fun syncMetaballGeometry() {
        val v = metaballView ?: return
        val lp = bubbleParams ?: return
        val (sw, _) = screenSize()
        v.screenW = sw.toFloat()
        v.setPosition(lp.x + lp.width / 2f, lp.y + lp.height / 2f)
        v.setDock(dockWall, attachedToWall, bridgeStretch, filamentFillet)
        v.setSquash(squash.scaleX, squash.scaleY)
    }

    private fun attachBubbleTouch(view: View, lp: WindowManager.LayoutParams) {
        val slop = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, HoldSettingsSpec.DRAG_SLOP_DP, resources.displayMetrics
        )
        view.setOnTouchListener(object : View.OnTouchListener {
            private var downRawX = 0f
            private var downRawY = 0f
            private var startX = 0
            private var startY = 0
            private var moved = false
            private var downAt = 0L
            private var longPressed = false
            private var longPressRunnable: Runnable? = null
            private var tracker: VelocityTracker? = null

            private fun cancelLongPress() {
                longPressRunnable?.let { main.removeCallbacks(it) }
                longPressRunnable = null
            }

            private fun stopHoldFeedback() {
                main.removeCallbacks(holdTicker)
                metaballView?.setHoldProgress(0f)
            }

            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        // 스냅 이동 중에 누르면 그 자리에서 멈춘다
                        if (wallSnap.active) {
                            wallSnap.cancel()
                            metaballView?.setPosition(lp.x + lp.width / 2f, lp.y + lp.height / 2f)
                        }
                        downRawX = e.rawX
                        downRawY = e.rawY
                        startX = lp.x
                        startY = lp.y
                        moved = false
                        longPressed = false
                        holdTriggered = false
                        downAt = SystemClock.uptimeMillis()
                        cancelLongPress()
                        stopHoldFeedback()

                        // 손을 대는 순간의 벽·도킹 상태를 확정한다(벽에 닿아 있으면 필렛/다리로 이어진다)
                        val (sw, _) = screenSize()
                        val cx = lp.x + lp.width / 2f
                        val cy = lp.y + lp.height / 2f
                        val r = lp.width / 2f
                        dockWall = MetaballGeometry.wallFor(cx, sw.toFloat())
                        val gap = MetaballGeometry.gapToWall(cx, r, dockWall, sw.toFloat())
                        attachedToWall = gap <= MetaballGeometry.dockGapPx(r) + 1.5f
                        bridgeStretch = 0f
                        filamentFillet = if (attachedToWall) 1f else 0f
                        squash.reset()
                        syncMetaballGeometry()

                        // v1.3.0: 드래그 시작 기준점 · 거미 웹 앵커(도킹했던 벽 가장자리) 저장, 거미 상태 초기화
                        dragStartCx = cx
                        dragStartCy = cy
                        lastDragCx = cx
                        lastDragCy = cy
                        webAnchorX = if (dockWall == DockWall.LEFT) 0f else sw.toFloat()
                        webAnchorY = cy
                        resetSpiderVisual()

                        // 5초 꾹 누르기 상태머신 시작 — 설정 OFF면 진행 링·타이머가 아예 없다(0.4초 다이얼은 그대로)
                        holdGesture.enabled = AppRepository.settings.value.longPressSettingsEnabled
                        holdGesture.onDown(downAt)
                        if (holdGesture.isHolding && holdGesture.enabled) main.postDelayed(holdTicker, FRAME_MS)

                        // 약 0.4초 동안 손가락이 터치 슬롭 안에서 멈춰 있으면 길게 누르기(다이얼)
                        val rp = Runnable {
                            longPressRunnable = null
                            if (!moved && !longPressed && !stopping && dialView == null &&
                                holdGesture.shouldOpenDial(SystemClock.uptimeMillis())
                            ) {
                                longPressed = true
                                onBubbleLongPress()
                            }
                        }
                        longPressRunnable = rp
                        main.postDelayed(rp, LONG_PRESS_MS)

                        tracker?.recycle()
                        tracker = VelocityTracker.obtain().also { it.addMovement(e) }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        tracker?.addMovement(e)
                        val dx = e.rawX - downRawX
                        val dy = e.rawY - downRawY
                        val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                        if (!moved && dist > slop) {
                            moved = true
                            cancelLongPress()
                            // 드래그 시작 → 5초 꾹 누르기 타이머·진행 링 취소
                            holdGesture.onMove(dist, slop.toFloat())
                            stopHoldFeedback()
                            if (longPressed) {
                                // 0.4초에 열린 다이얼은 접고 버블을 끈다
                                closeDial()
                                longPressed = false
                            }
                        }
                        if (moved) {
                            if (holdTriggered) return true
                            val (sw, sh) = screenSize()
                            lp.x = (startX + dx.toInt()).coerceIn(0, (sw - lp.width).coerceAtLeast(0))
                            lp.y = (startY + dy.toInt()).coerceIn(0, (sh - lp.height).coerceAtLeast(0))
                            if (v.isAttachedToWindow) wm.updateViewLayout(v, lp)
                            dragMetaball(sw, lp)
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        tracker?.addMovement(e)
                        cancelLongPress()
                        stopHoldFeedback()
                        val now = SystemClock.uptimeMillis()
                        val canceled = e.actionMasked == MotionEvent.ACTION_CANCEL
                        // 5.0초를 막 넘긴 직후에 손을 떼도 설정 화면이 열리게 한다
                        val trigger = !canceled && holdGesture.shouldTrigger(now)
                        holdGesture.onUp()
                        val consumed = holdTriggered || trigger
                        holdTriggered = false
                        if (trigger) {
                            holdGesture.consumeTrigger()
                            triggerHoldSettings()
                        }
                        if (consumed) {
                            tracker?.recycle()
                            tracker = null
                            return true
                        }
                        if (longPressed) {
                            longPressed = false
                        } else if (moved) {
                            var vx = 0f
                            var vy = 0f
                            tracker?.let {
                                it.computeCurrentVelocity(1000)
                                vx = it.xVelocity
                                vy = it.yVelocity
                            }
                            startWallSnap(lp, vx, vy)
                        } else if (!canceled && now - downAt < 450) {
                            v.performClick()
                            onBubbleTap()
                        }
                        tracker?.recycle()
                        tracker = null
                    }
                }
                return true
            }
        })
    }

    /** 드래그 중 메타볼: 벽과 가까우면 액체 다리가 늘어나고, 임계 거리를 넘으면 '톡' 끊어진다. */
    private fun dragMetaball(sw: Int, lp: WindowManager.LayoutParams) {
        val cx = lp.x + lp.width / 2f
        val cy = lp.y + lp.height / 2f
        val r = lp.width / 2f
        val dockGap = MetaballGeometry.dockGapPx(r)
        if (attachedToWall) {
            val gap = MetaballGeometry.gapToWall(cx, r, dockWall, sw.toFloat())
            if (MetaballGeometry.shouldSnapOff(gap, r)) {
                // '톡' — 액체 다리가 임계 거리(반지름 × 2.4)를 넘어 끊어진다
                attachedToWall = false
                bridgeStretch = 0f
                filamentFillet = 0f
                squash.snapBack()
                vibrateSnap()
            } else {
                bridgeStretch = MetaballGeometry.stretchProgress(gap.coerceAtLeast(dockGap), dockGap, r)
                filamentFillet = 1f
            }
        }
        val mv = metaballView ?: return
        mv.setPosition(cx, cy)
        mv.setDock(dockWall, attachedToWall, bridgeStretch, filamentFillet)
        updateSpiderDrag(cx, cy, r)
        ensureFrameLoop()
    }

    // ── v1.3.0: 드래그 거미 웹 변신 ─────────────────────────

    /**
     * 드래그 거리·방향으로 거미 변신 진행도와 회전 목표를 갱신한다.
     *  - 진행도 = SpiderWebGeometry.dragProgress(드래그 시작점에서의 거리, R)
     *  - 회전 목표 = 이동 방향 atan2(vy, vx) + 90° (첫 방향에서는 스무딩 없이 바로 맞춘다)
     */
    private fun updateSpiderDrag(cx: Float, cy: Float, r: Float) {
        if (!spiderEnabled) return
        val dist = hypot((cx - dragStartCx).toDouble(), (cy - dragStartCy).toDouble()).toFloat()
        val p = SpiderWebGeometry.dragProgress(dist, r)
        val stepX = cx - lastDragCx
        val stepY = cy - lastDragCy
        val step = hypot(stepX.toDouble(), stepY.toDouble()).toFloat()
        lastDragCx = cx
        lastDragCy = cy
        if (step >= DRAG_DIRECTION_MIN_STEP_PX) {
            spiderTargetRotDeg = SpiderWebGeometry.targetRotationDeg(stepX, stepY)
            // v1.4.0: 드래그 방향 단위 벡터 — 손가락 밖 오프셋의 방향 성분(dirX·16dp, dirY·10dp)
            spiderDirTargetX = stepX / step
            spiderDirTargetY = stepY / step
            if (!spiderRotInit) {
                spiderRotDeg = spiderTargetRotDeg
                spiderDirX = spiderDirTargetX
                spiderDirY = spiderDirTargetY
                spiderRotInit = true
            }
        }
        if (p > 0f) {
            if (!spiderDragging) {
                spiderDragging = true
                spiderWobbleTime = 0f
                // v1.4.0: 새 드래그 세션 — 점수 0 · 먹잇감 스폰 전
                preyGame.beginSession()
            }
            webFade = 1f
            spiderProgress = p
            spiderMorph = p
            // v1.4.0: 웹이 펼쳐지기 시작할 때(드래그 세션당 1회) 교차점에 먹잇감 4~5마리 스폰
            if (!preyGame.spawned) spawnPrey(initial = true, avoidX = cx + spiderOffsetX, avoidY = cy + spiderOffsetY)
            syncSpiderState()
        }
    }

    /**
     * v1.4.0: 지금 화면·웹 앵커 기준의 풀 웹 판(중심 · coverR · 12가닥 · 8겹 · 안전 영역).
     * 화면 크기를 아직 모르면 null.
     */
    private fun webBoard(): WebBoard? {
        val (sw, sh) = screenSize()
        if (sw <= 0 || sh <= 0) return null
        val w = sw.toFloat()
        val h = sh.toFloat()
        val center = SpiderWebGeometry.webCenter(webAnchorX, webAnchorY, w, h)
        val coverR = SpiderWebGeometry.coverRadius(center[0], center[1], w, h)
        // 안전 영역: 좌우 20dp · 위는 상태바 + 점수 배지(84dp) 아래 · 아래는 내비게이션 바(48dp) 위
        val safe = SafeRect(dp(20).toFloat(), dp(84).toFloat(), w - dp(20), h - dp(48))
        return WebBoard(
            centerX = center[0],
            centerY = center[1],
            webR = coverR,
            angles = SpiderWebGeometry.radialAngles360(),
            rings = SpiderWebGeometry.ringFractions(),
            safe = safe
        )
    }

    /** v1.4.0: 먹잇감 배치 — 첫 스폰 4~5마리 / 다 잡았을 때 리스폰 3~4마리. 터치/거미에서 80dp 이상 떨어진 교차점. */
    private fun spawnPrey(initial: Boolean, avoidX: Float, avoidY: Float) {
        val board = webBoard() ?: return
        val minDist = dp(SpiderPreySpec.SPAWN_MIN_DIST_DP.toInt()).toFloat()
        val sep = dp(SpiderPreySpec.MIN_SEPARATION_DP.toInt()).toFloat()
        if (initial) preyGame.spawnInitial(board, avoidX, avoidY, minDist, sep)
        else preyGame.respawn(board, avoidX, avoidY, minDist, sep)
    }

    /** 거미·웹·먹잇감 상태를 캔버스에 넘긴다(진행도 × 페이드아웃 알파, 걷기 흔들림, 오프셋, 비행 실크 포함). */
    private fun syncSpiderState() {
        val v = metaballView ?: return
        v.setSpiderEnabled(spiderEnabled)
        val active = spiderDragging || spiderInFlight || spiderLanded
        val webA = if (spiderEnabled && active) SpiderWebGeometry.webAlpha(spiderProgress) * webFade else 0f
        val wobble = if (spiderEnabled && (spiderDragging || (spiderInFlight && !spiderLanded))) {
            SpiderWebGeometry.wobbleDeg(spiderWobbleTime)
        } else 0f
        // v1.4.0: 세션 페이드(먹잇감·점수 배지) = 1 → 착지 후 0.45초에 걸쳐 0
        val fade = if (spiderEnabled && active) webFade.coerceIn(0f, 1f) else 0f
        // v1.4.0: 실크 라인은 드래그 중에는 없다 — 손을 떼고 벽으로 날아가는 동안(착지 전)에만
        val silkOn = spiderEnabled && SpiderWebGeometry.silkVisible(spiderDragging, spiderInFlight, spiderLanded)
        v.setSpider(
            morph = if (spiderEnabled) spiderMorph else 0f,
            rotationDeg = spiderRotDeg,
            wobbleDeg = wobble,
            webAlpha = webA,
            webProgress = if (spiderEnabled) spiderProgress else 0f,
            anchorX = webAnchorX,
            anchorY = webAnchorY,
            offsetX = if (spiderEnabled) spiderOffsetX else 0f,
            offsetY = if (spiderEnabled) spiderOffsetY else 0f,
            fade = fade,
            silkOn = silkOn,
            silkX = silkAnchorX,
            silkY = silkAnchorY
        )
        v.setPrey(
            prey = if (spiderEnabled) preyGame.prey else emptyList(),
            popups = if (spiderEnabled) preyGame.popups else emptyList(),
            score = preyGame.score,
            best = AppRepository.spiderHighScore.value,
            timeSec = preyGame.timeSec
        )
    }

    /** 거미·웹 상태를 모두 초기 상태로 되돌린다(다음 드래그 전 · 스냅 가로채기 · 설정 OFF). */
    private fun resetSpiderVisual() {
        spiderDragging = false
        spiderInFlight = false
        spiderLanded = false
        spiderMorph = 0f
        spiderProgress = 0f
        spiderReleaseMorph = 0f
        spiderReleaseProgress = 0f
        webFade = 0f
        spiderRotDeg = 0f
        spiderTargetRotDeg = 0f
        spiderRotInit = false
        spiderWobbleTime = 0f
        spiderLandElapsed = 0f
        // v1.4.0: 오프셋 · 비행 실크 · 먹잇감 세션 초기화
        spiderOffsetX = 0f
        spiderOffsetY = 0f
        spiderOffsetTargetX = 0f
        spiderOffsetTargetY = 0f
        spiderDirX = 0f
        spiderDirY = 0f
        spiderDirTargetX = 0f
        spiderDirTargetY = 0f
        silkVisible = false
        preyGame.reset()
        syncSpiderState()
    }

    /** 설정 스위치 변경 반영 — OFF 로 바뀌면 진행 중인 거미·웹을 즉시 걷어낸다. */
    private fun syncSpiderSetting(on: Boolean) {
        val changed = spiderEnabled != on
        spiderEnabled = on
        metaballView?.setSpiderEnabled(on)
        if (changed) {
            if (!on) resetSpiderVisual()
            syncSpiderState()
        }
    }

    /** 프레임 한 번: 회전 low-pass 스무딩 · 걷기 흔들림 · 손가락 오프셋 · 먹잇감 포획 · 착지 복귀/페이드아웃. */
    private fun stepSpider(dt: Float) {
        if (!spiderEnabled) return
        if (spiderDragging || spiderInFlight) {
            spiderWobbleTime += dt
            spiderRotDeg = SpiderWebGeometry.smoothRotationDeg(spiderRotDeg, spiderTargetRotDeg, dt)
        }
        if (spiderDragging) stepSpiderOffsetAndPrey(dt)
        else if (spiderInFlight || spiderLanded) stepSpiderOffsetReturn(dt)
        if (spiderDragging || spiderInFlight || spiderLanded) preyGame.update(dt)
        if (spiderLanded) {
            spiderLandElapsed += dt
            spiderMorph = spiderReleaseMorph * SpiderWebGeometry.morphBack(spiderLandElapsed)
            webFade = SpiderWebGeometry.webFade(spiderLandElapsed)
            spiderProgress = spiderReleaseProgress
            if (spiderLandElapsed >= SpiderWebGeometry.WEB_FADE_SECONDS) {
                spiderLanded = false
                spiderInFlight = false
                spiderMorph = 0f
                spiderProgress = 0f
                spiderReleaseMorph = 0f
                spiderReleaseProgress = 0f
                webFade = 0f
                spiderRotDeg = 0f
                spiderTargetRotDeg = 0f
                spiderRotInit = false
                spiderWobbleTime = 0f
                spiderLandElapsed = 0f
                silkVisible = false
                preyGame.reset()
            }
        }
        syncSpiderState()
    }

    /**
     * v1.4.0: 드래그 중 거미 시각 오프셋 — 손가락 위쪽 42~48dp 로 기어나오며 드래그 방향 성분을 low-pass 로 섞는다.
     * 같은 프레임에 거미 시각 중심으로 먹잇감을 쓸어 담고(포획 → 15ms 틱 진동 · 점수 저장), 다 잡으면 리스폰한다.
     */
    private fun stepSpiderOffsetAndPrey(dt: Float) {
        spiderDirX = SpiderOffsetGeometry.smooth(spiderDirX, spiderDirTargetX, dt, SpiderOffsetGeometry.DIR_SMOOTH_RATE)
        spiderDirY = SpiderOffsetGeometry.smooth(spiderDirY, spiderDirTargetY, dt, SpiderOffsetGeometry.DIR_SMOOTH_RATE)
        val targetDp = SpiderOffsetGeometry.targetOffsetDp(spiderDirX, spiderDirY)
        spiderOffsetTargetX = targetDp[0] * resources.displayMetrics.density
        spiderOffsetTargetY = targetDp[1] * resources.displayMetrics.density
        spiderOffsetX = SpiderOffsetGeometry.smooth(spiderOffsetX, spiderOffsetTargetX, dt, SpiderOffsetGeometry.SMOOTH_RATE)
        spiderOffsetY = SpiderOffsetGeometry.smooth(spiderOffsetY, spiderOffsetTargetY, dt, SpiderOffsetGeometry.SMOOTH_RATE)
        val lp = bubbleParams ?: return
        val touchX = lp.x + lp.width / 2f
        val touchY = lp.y + lp.height / 2f
        val (sw, sh) = screenSize()
        val clamped = SpiderOffsetGeometry.clampToScreen(
            touchX, touchY, spiderOffsetX, spiderOffsetY,
            sw.toFloat(), sh.toFloat(), dp(SPIDER_SCREEN_MARGIN_DP).toFloat()
        )
        spiderOffsetX = clamped[0]
        spiderOffsetY = clamped[1]
        // 먹잇감 포획 판정 — 거미 시각 중심(손가락 + 오프셋)과 먹잇감 중심 거리 ≤ R×1.15
        if (preyGame.spawned) {
            val visX = touchX + spiderOffsetX
            val visY = touchY + spiderOffsetY
            val hitRadius = SpiderPreySpec.hitRadiusPx(lp.width / 2f)
            val gained = preyGame.capture(visX, visY, hitRadius)
            if (gained > 0) {
                vibrateTick()
                AppRepository.recordSpiderScore(this, preyGame.score)
                if (preyGame.prey.isEmpty()) spawnPrey(initial = false, avoidX = visX, avoidY = visY)
            }
        }
    }

    /** v1.4.0: 손을 뗀 뒤(벽으로 날아가는 동안·착지 복귀) 오프셋을 0 으로 부드럽게 되돌려 착지 위치와 합친다. */
    private fun stepSpiderOffsetReturn(dt: Float) {
        spiderOffsetX = SpiderOffsetGeometry.smooth(spiderOffsetX, 0f, dt, SpiderOffsetGeometry.RETURN_RATE)
        spiderOffsetY = SpiderOffsetGeometry.smooth(spiderOffsetY, 0f, dt, SpiderOffsetGeometry.RETURN_RATE)
        if (abs(spiderOffsetX) < 0.05f) spiderOffsetX = 0f
        if (abs(spiderOffsetY) < 0.05f) spiderOffsetY = 0f
    }

    // ── 물리 프레임 루프 (벽 스냅 스프링 · 스쿼시/스트레치) ─────

    private fun ensureFrameLoop() {
        if (frameScheduled || stopping) return
        if (!wallSnap.active && squash.isSettled && !spiderAnimating) return
        frameScheduled = true
        lastFrameAt = SystemClock.uptimeMillis()
        main.postDelayed(frameRunnable, FRAME_MS)
    }

    /** v1.3.0: 거미·웹 프레임 루프가 필요한 동안(드래그 중 진행도 > 0 · 스냅 비행 · 착지 복귀/페이드). */
    private val spiderAnimating: Boolean
        get() = spiderEnabled && (
            (spiderDragging && spiderProgress > 0f) || spiderInFlight || spiderLanded
        )

    private fun stepFrame() {
        if (stopping) return
        val now = SystemClock.uptimeMillis()
        val dt = ((now - lastFrameAt).coerceIn(1L, 40L)) / 1000f
        lastFrameAt = now
        squash.step(dt)
        if (wallSnap.active) stepWallSnap(dt)
        stepSpider(dt)
        metaballView?.setSquash(squash.scaleX, squash.scaleY)
        if ((wallSnap.active || !squash.isSettled || spiderAnimating) && !frameScheduled) {
            frameScheduled = true
            main.postDelayed(frameRunnable, FRAME_MS)
        }
    }

    /** 손을 뗀 버블: 속도 방향/가까운 벽으로 스프링 스냅 — 벽에 닿으면 찌그러짐 + 필렛이 차오른다. */
    private fun startWallSnap(lp: WindowManager.LayoutParams, vx: Float, vy: Float) {
        val (sw, sh) = screenSize()
        val size = lp.width
        val cx = lp.x + size / 2f
        val wall = BubbleGeometry.targetWallForRelease(cx, vx, sw)
        val snapped = BubbleGeometry.snapToWall(
            lp.x, lp.y, size, sw, sh,
            dockEdgeMargin(size), dp(TOP_MARGIN_DP), dp(BOTTOM_RESERVED_DP), wall
        )
        dockWall = wall
        attachedToWall = false
        bridgeStretch = 0f
        filamentFillet = 0f
        snapFillet = 0f
        squash.reset()
        wallSnap.start(lp.x.toFloat(), lp.y.toFloat(), vx, vy, snapped.first, snapped.second, wall)
        // v1.3.0: 거미로 변신한 채 날아간다 — 착지하면 물방울로 모핑 복귀하며 웹이 사라진다
        if (spiderEnabled && spiderMorph > 0.001f) {
            spiderDragging = false
            spiderInFlight = true
            spiderLanded = false
            spiderReleaseMorph = spiderMorph
            spiderReleaseProgress = spiderProgress
            webFade = 1f
            spiderLandElapsed = 0f
            // v1.4.0: 날아가는 동안에만 꼬리 실크 라인 — 도착 벽 앵커(착지 중심 y)로 팽팽하게 잇는다
            silkVisible = true
            silkAnchorX = if (wall == DockWall.LEFT) 0f else sw.toFloat()
            silkAnchorY = snapped.second + size / 2f
            spiderOffsetTargetX = 0f
            spiderOffsetTargetY = 0f
            if (hypot(vx.toDouble(), vy.toDouble()).toFloat() >= RELEASE_DIRECTION_MIN_VELOCITY) {
                spiderTargetRotDeg = SpiderWebGeometry.targetRotationDeg(vx, vy)
            }
            syncSpiderState()
        } else {
            silkVisible = false
            resetSpiderVisual()
        }
        syncMetaballGeometry()
        ensureFrameLoop()
    }

    private fun stepWallSnap(dt: Float) {
        val lp = bubbleParams ?: return
        val (sw, sh) = screenSize()
        val impact = wallSnap.step(dt, lp.width)
        if (impact != null) {
            // 벽에 닿는 순간: 가로 찌그러짐(스쿼시)·세로 늘어남 + 짧은 진동 + 필렛이 차오르기 시작
            squash.impact(impact)
            vibrateLight()
        }
        if (wallSnap.landed && spiderInFlight && !spiderLanded) {
            // v1.3.0: 벽에 찰싹 붙는 순간 — 거미→물방울 모핑 복귀와 거미 웹 페이드아웃이 시작된다
            spiderLanded = true
            spiderLandElapsed = 0f
            // v1.4.0: 벽에 착지하면 실크 라인은 사라진다
            silkVisible = false
        }
        if (wallSnap.landed) snapFillet = (snapFillet + dt / FILLET_RAMP_SEC).coerceAtMost(1f)
        // 도킹 목표 x 는 벽 밖(왼쪽 -inset, 오른쪽 sw-size+inset)으로 살짝 나가므로 그만큼도 허용한다
        val inset = dockInsetPx(lp.width)
        val x = wallSnap.currentX.roundToInt().coerceIn(-inset, sw - lp.width + inset)
        val y = wallSnap.currentY.roundToInt().coerceIn(0, (sh - lp.height).coerceAtLeast(0))
        if (lp.x != x || lp.y != y) {
            lp.x = x
            lp.y = y
            bubbleView?.let { if (it.isAttachedToWindow) wm.updateViewLayout(it, lp) }
        }
        if (wallSnap.active) {
            filamentFillet = snapFillet
            metaballView?.setPosition(lp.x + lp.width / 2f, lp.y + lp.height / 2f)
            metaballView?.setDock(dockWall, wallSnap.landed, 0f, snapFillet)
        } else {
            finishWallSnap(lp)
        }
    }

    private fun finishWallSnap(lp: WindowManager.LayoutParams) {
        lp.x = wallSnap.targetX
        lp.y = wallSnap.targetY
        bubbleView?.let { if (it.isAttachedToWindow) wm.updateViewLayout(it, lp) }
        attachedToWall = true
        bridgeStretch = 0f
        filamentFillet = 1f
        snapFillet = 1f
        dockWall = wallSnap.wall
        metaballView?.setPosition(lp.x + lp.width / 2f, lp.y + lp.height / 2f)
        metaballView?.setDock(dockWall, true, 0f, 1f)
        AppRepository.updateSettings(this) { it.copy(bubbleX = lp.x, bubbleY = lp.y) }
    }

    /** 5.0초 꾹 누르기 달성: 진행 링·다이얼을 닫고, 뚜렷한 진동과 함께 설정 화면(탭 0)을 연다. */
    private fun triggerHoldSettings() {
        holdTriggered = true
        main.removeCallbacks(holdTicker)
        metaballView?.setHoldProgress(0f)
        if (dialView != null) closeDial()
        vibrateStrong()
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
            putExtra(MainActivity.EXTRA_OPEN_SETTINGS, true)
        }
        runCatching { startActivity(intent) }
    }

    /** 길게 누르기: 다이얼을 먼저 펼쳐 대상을 고르게 하고, 고르면 바로 음성 인식을 시작한다. */
    private fun onBubbleLongPress() {
        if (dialView != null) return
        if (capsuleRoot != null || state != CapsuleState.HIDDEN) closeCapsule()
        vibrateLight()
        openDial(DialMode.PRESELECT)
    }

    /**
     * v1.3.0: 다이얼이 열린 상태에서 가운데 버블(펄스 라인)을 한 번 더 탭 → 설정 화면 바로 열기.
     * 5초 꾸 누르기와 같은 [AppSettings.longPressSettingsEnabled] 토글을 따른다. OFF 면 기존처럼 다이얼만 닫는다.
     * 다이얼을 여는 첫 길게 누르기 터치의 UP 은 다이얼 뷰가 받지 않으므로(새 DOWN→UP 탭만 받음) 바로 열리지 않는다.
     */
    private fun onDialCenterTap() {
        val enabled = AppRepository.settings.value.longPressSettingsEnabled
        closeDial()
        if (!enabled) return
        vibrateLight()
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
            putExtra(MainActivity.EXTRA_OPEN_SETTINGS, true)
        }
        runCatching { startActivity(intent) }
    }

    /** 설정 슬라이더(크기·투명도)와 테마 컬러를 실행 중인 버블·파형·다이얼에 바로 반영한다. */
    private fun applyAppearance() {
        val s = AppRepository.settings.value
        val accent = accentArgb()
        waveform?.setAccentColor(ColorMath.onDark(accent))
        dialView?.setAccent(accent)
        syncSpiderSetting(s.spiderDragEnabled)
        val view = bubbleView ?: return
        val lp = bubbleParams ?: return
        val sizePx = bubbleDiameterPx(s.bubbleSizePct)
        if (sizePx != bubbleSizePx || lp.width != sizePx) {
            bubbleSizePx = sizePx
            lp.width = sizePx
            lp.height = sizePx
            val (sw, sh) = screenSize()
            val snapped = BubbleGeometry.snap(
                lp.x, lp.y, sizePx, sw, sh,
                dockEdgeMargin(sizePx), dp(TOP_MARGIN_DP), dp(BOTTOM_RESERVED_DP)
            )
            lp.x = snapped.first
            lp.y = snapped.second
        }
        // 테마 컬러·투명도·크기는 메타볼 캔버스가 그리고, 캔버스 좌표도 함께 맞춘다
        syncMetaballStyle()
        syncMetaballGeometry()
        if (view.isAttachedToWindow) wm.updateViewLayout(view, lp)
    }

    private fun removeBubbleWindow() {
        wallSnap.cancel()
        main.removeCallbacks(frameRunnable)
        frameScheduled = false
        spiderDragging = false
        spiderInFlight = false
        spiderLanded = false
        spiderMorph = 0f
        spiderProgress = 0f
        webFade = 0f
        silkVisible = false
        preyGame.reset()
        removeMetaballWindow()
        val view = bubbleView ?: return
        bubbleView = null
        bubbleParams = null
        if (view.isAttachedToWindow) runCatching { wm.removeView(view) }
    }

    private fun onBubbleTap() {
        when (state) {
            CapsuleState.HIDDEN -> openCapsule()
            // v1.3.0: '듣고 있어요…' 중 버블을 한 번 더 탭 → 인식을 마무리하고 다이얼을 바로 연다
            CapsuleState.LISTENING -> finishListeningToDial()
            CapsuleState.DONE, CapsuleState.EMPTY -> restartListening()
        }
    }

    /**
     * v1.3.0: STT('듣고 있어요…') 진행 중 버블 1탭 — 인식 캡슐의 '완료'와 같은 종료를 하되 다이얼을 바로 연다.
     *  - 인식된 텍스트(부분 결과 포함)가 있으면: completeWith(text) — 히스토리 기록 후 설정된 공유 UI(기본 부채꼴 다이얼)를 연다.
     *  - 아직 아무 말도 못 들었으면: 인식을 깔끔하게 취소하고 빈 부채꼴 다이얼(PRESELECT — 앱을 고르면 바로 말하기,
     *    가운데 버블 탭 → 설정)을 연다.
     */
    private fun finishListeningToDial() {
        val current = recognizerText.current().trim()
        if (current.isNotEmpty()) {
            completeWith(current)
            return
        }
        stopRecognition(cancel = true)
        recognizerText.reset()
        finalText = ""
        pendingTarget = null
        removeCapsuleWindow()
        state = CapsuleState.HIDDEN
        if (dialView == null) openDial(DialMode.PRESELECT)
    }

    // ── 캡슐 열기/닫기 ──────────────────────────────────────

    private fun openCapsule() {
        if (capsuleRoot != null) return
        val root = buildCapsuleRoot()
        val (sw, _) = screenSize()
        val lp = WindowManager.LayoutParams(
            (sw - dp(16)).coerceAtLeast(dp(200)),
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            // v1.4.0: 캡슐이 열려 있는 동안만 포커스를 받아 뒤로가기(KEYCODE_BACK)로 닫는다 — FLAG_NOT_FOCUSABLE 없음.
            // FLAG_ALT_FOCUSABLE_IM 으로 입력기가 없는 캡슐에 소프트 키보드가 뜨지 않게 막는다.
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            x = 0
            y = 0
        }
        wm.addView(root, lp)
        capsuleRoot = root
        capsuleParams = lp
        installCapsuleBackClose(root)
        startListeningFresh()
    }

    /**
     * v1.4.0: 하단 캡슐 창이 열려 있는 동안만 포커스를 받아 뒤로가기로 닫는다.
     *  - system 뒤로가기 키: OnKeyListener 의 KEYCODE_BACK (DOWN 소비, UP 에서 closeCapsule)
     *  - API 33+ 예측형 뒤로가기: OnBackInvokedCallback (창이 닫힐 때 removeCapsuleWindow 에서 해제)
     */
    private fun installCapsuleBackClose(root: View) {
        root.isFocusable = true
        root.isFocusableInTouchMode = true
        root.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP) closeCapsule()
                true
            } else false
        }
        root.requestFocus()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val dispatcher = root.findOnBackInvokedDispatcher()
            val cb = OnBackInvokedCallback { closeCapsule() }
            if (dispatcher != null) {
                runCatching {
                    dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb)
                    capsuleBackCallback = cb
                }
            }
        }
    }

    private fun closeCapsule() {
        stopRecognition(cancel = true)
        removeCapsuleWindow()
        state = CapsuleState.HIDDEN
        recognizerText.reset()
        finalText = ""
        pendingTarget = null
    }

    private fun removeCapsuleWindow() {
        val root = capsuleRoot ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            capsuleBackCallback?.let { cb ->
                runCatching { root.findOnBackInvokedDispatcher()?.unregisterOnBackInvokedCallback(cb) }
            }
            capsuleBackCallback = null
        }
        capsuleRoot = null
        capsuleParams = null
        shareScroll = null
        shareRow = null
        waveform = null
        statusView = null
        textView = null
        topActions = null
        bottomActions = null
        if (root.isAttachedToWindow) runCatching { wm.removeView(root) }
    }

    private fun buildCapsuleRoot(): LinearLayout {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }
        applyCapsuleBottomPadding(root)

        // 1) 공유 목록: 클립보드(고정 첫 번째) + 최근 공유 앱 N개 + 기타 (가로 스크롤)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }
        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = false
            clipToPadding = false
            addView(row, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            visibility = View.GONE
        }
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(8)
        })
        shareScroll = scroll
        shareRow = row

        // 2) 다크 캡슐
        val capsule = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(OverlayColors.CapsuleBg, dp(26).toFloat(), Color.parseColor("#26FFFFFF"), dp(1))
            setPadding(dp(12), dp(10), dp(10), dp(10))
            elevation = dp(10).toFloat()
        }
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val wave = WaveformView(this).apply {
            setLevel(0f)
            setAccentColor(OverlayColors.accentOnDark(accentHex()))
        }
        topRow.addView(wave, LinearLayout.LayoutParams(dp(44), dp(30)).apply {
            marginEnd = dp(10)
        })
        waveform = wave

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val status = TextView(this).apply {
            textSize = 11f
            setTextColor(OverlayColors.accentOnDark(accentHex()))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val content = TextView(this).apply {
            textSize = 15f
            setTextColor(OverlayColors.TextMain)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setLineSpacing(0f, 1.05f)
        }
        textCol.addView(status, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        textCol.addView(content, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        topRow.addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(6)
        })
        statusView = status
        textView = content

        val topAct = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(topAct, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        topActions = topAct

        capsule.addView(topRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val bottomAct = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            visibility = View.GONE
        }
        capsule.addView(bottomAct, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        })
        bottomActions = bottomAct

        root.addView(capsule, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        return root
    }

    private fun applyCapsuleBottomPadding(root: LinearLayout) {
        root.setPadding(dp(4), dp(4), dp(4), navBarHeight() + dp(14))
    }

    private fun pillButton(
        label: String,
        bg: Int,
        fg: Int,
        strokeColor: Int? = null,
        onClick: () -> Unit
    ): TextView =
        TextView(this).apply {
            text = label
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(fg)
            gravity = Gravity.CENTER
            background = roundedBg(bg, dp(17).toFloat(), strokeColor, if (strokeColor != null) dp(1) else 0)
            setPadding(dp(13), dp(7), dp(13), dp(7))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }

    private fun closeIconButton(onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = "✕"
            textSize = 14f
            setTextColor(Color.parseColor("#CBD5E1"))
            gravity = Gravity.CENTER
            background = roundedBg(Color.parseColor("#26FFFFFF"), dp(17).toFloat())
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
            isClickable = true
            isFocusable = true
            contentDescription = "닫기"
            setOnClickListener { onClick() }
        }

    private fun updateActionsRow() {
        val top = topActions ?: return
        val bottom = bottomActions ?: return
        top.removeAllViews()
        bottom.removeAllViews()
        val accent = accentArgb()
        val onAccent = ColorMath.onAccent(accent)
        when (state) {
            CapsuleState.LISTENING -> {
                bottom.visibility = View.GONE
                top.addView(pillButton("완료", accent, onAccent, strokeColor = OverlayColors.White30) { onDoneTap() })
                top.addView(closeIconButton { closeCapsule() }, LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                    marginStart = dp(6)
                })
            }
            CapsuleState.DONE -> {
                top.visibility = View.GONE
                bottom.visibility = View.VISIBLE
                // 복사는 공유 목록 맨 앞의 '클립보드' 칩이 맡는다(하단 복사 버튼 없음).
                bottom.addView(pillButton("다시", OverlayColors.ButtonDark, Color.WHITE) { restartListening() })
                bottom.addView(closeIconButton { closeCapsule() }, LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                    marginStart = dp(6)
                })
            }
            else -> { // EMPTY
                top.visibility = View.GONE
                bottom.visibility = View.VISIBLE
                bottom.addView(pillButton("다시", accent, onAccent, strokeColor = OverlayColors.White30) { restartListening() })
                bottom.addView(closeIconButton { closeCapsule() }, LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                    marginStart = dp(6)
                })
            }
        }
        if (state == CapsuleState.LISTENING) top.visibility = View.VISIBLE
    }

    private fun showListeningUi() {
        waveform?.setActive(true)
        waveform?.setAccentColor(OverlayColors.accentOnDark(accentHex()))
        statusView?.text = "듣고 있어요…"
        statusView?.setTextColor(OverlayColors.accentOnDark(accentHex()))
        textView?.text = ""
        shareScroll?.visibility = View.GONE
        updateActionsRow()
    }

    private fun showEmptyState(message: String) {
        state = CapsuleState.EMPTY
        waveform?.setActive(false)
        statusView?.text = message
        statusView?.setTextColor(OverlayColors.ErrorText)
        textView?.text = ""
        shareScroll?.visibility = View.GONE
        updateActionsRow()
    }

    // ── 공유 줄(클립보드 고정 + 최근 앱 + 기타) ───────────────

    private fun rebuildShareRow() {
        val row = shareRow ?: return
        val scroll = shareScroll ?: return
        row.removeAllViews()
        val s = AppRepository.settings.value
        val chips = ShareRowOps.chips(AppRepository.recent.value, s.recentCount)
        for (chip in chips) {
            row.addView(
                when (chip) {
                    ShareChip.Clipboard -> buildClipboardChip()
                    is ShareChip.App -> buildAppChip(chip.target)
                    ShareChip.Others -> buildOthersChip()
                }
            )
        }

        // 내용 폭을 재서 화면 폭을 넘을 때만 가로 스크롤
        val rootWidth = capsuleParams?.width ?: screenSize().first
        val maxW = (rootWidth - dp(8)).coerceAtLeast(dp(160))
        row.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val contentW = row.measuredWidth
        val lp = scroll.layoutParams
        lp.width = if (contentW > maxW) maxW else LinearLayout.LayoutParams.WRAP_CONTENT
        lp.height = LinearLayout.LayoutParams.WRAP_CONTENT
        scroll.layoutParams = lp
    }

    /** '클립보드' 칩: 복사 아이콘 + 라벨. 항상 공유 줄 맨 첫 번째다. */
    private fun buildClipboardChip(): LinearLayout {
        val chip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(OverlayColors.ChipBg, dp(19).toFloat())
            setPadding(dp(7), 0, dp(12), 0)
            elevation = dp(3).toFloat()
            isClickable = true
            isFocusable = true
            contentDescription = "클립보드에 복사"
            setOnClickListener { onClipboardChip() }
        }
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_copy_chip)
            setColorFilter(OverlayColors.accentInk(accentHex()))
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        chip.addView(icon, LinearLayout.LayoutParams(dp(18), dp(18)).apply {
            marginEnd = dp(6)
        })
        val label = TextView(this).apply {
            text = ShareRowOps.CLIPBOARD_LABEL
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(OverlayColors.ChipText)
            maxLines = 1
        }
        chip.addView(label)
        chip.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(38)).apply {
            marginEnd = dp(6)
        }
        return chip
    }

    private fun buildAppChip(target: AppTarget): LinearLayout {
        val info = AppInfoLoader.load(this, target)
        val chip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(OverlayColors.ChipBg, dp(19).toFloat())
            setPadding(dp(7), 0, dp(12), 0)
            elevation = dp(3).toFloat()
            isClickable = true
            isFocusable = true
            contentDescription = "${info.label}로 보내기"
            setOnClickListener { onShareChip(target) }
        }
        val icon = ImageView(this).apply {
            if (info.icon != null) setImageDrawable(info.icon)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        chip.addView(icon, LinearLayout.LayoutParams(dp(22), dp(22)).apply {
            marginEnd = dp(6)
        })
        val label = TextView(this).apply {
            text = info.label
            textSize = 12f
            setTextColor(OverlayColors.ChipText)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dp(92)
        }
        chip.addView(label)
        chip.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(38)).apply {
            marginEnd = dp(6)
        }
        return chip
    }

    private fun buildOthersChip(): LinearLayout {
        val chip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(OverlayColors.ChipBg, dp(19).toFloat())
            setPadding(dp(7), 0, dp(12), 0)
            elevation = dp(3).toFloat()
            isClickable = true
            isFocusable = true
            contentDescription = "기타 · 시스템 공유 시트"
            setOnClickListener { onOthersTap() }
        }
        val plus = TextView(this).apply {
            text = "＋"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#64748B"))
            gravity = Gravity.CENTER
            background = roundedBg(Color.parseColor("#E2E8F0"), dp(11).toFloat())
        }
        chip.addView(plus, LinearLayout.LayoutParams(dp(22), dp(22)).apply {
            marginEnd = dp(6)
        })
        val label = TextView(this).apply {
            text = "기타"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(OverlayColors.ChipText)
        }
        chip.addView(label)
        chip.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(38))
        return chip
    }

    /**
     * '클립보드' 칩 탭: 클립보드에 복사 + 짧은 진동만 남기고 캡슐을 닫는다(버블은 유지).
     * 배지·토스트는 띄우지 않는다 — Android 13+ 는 시스템 기본 클립보드 프리뷰를 보여 준다.
     */
    private fun onClipboardChip() {
        val text = finalText
        if (text.isBlank()) return
        val copied = ClipboardAction.copy(clipboardSink, text)
        if (copied) vibrateLight()
        closeCapsule()
    }

    private fun onShareChip(target: AppTarget) {
        val text = finalText
        if (text.isBlank()) return
        ShareHelper.shareToTarget(this, target, text)
        hideCapsuleSoon(350)
    }

    private fun onOthersTap() {
        val text = finalText
        if (text.isBlank()) return
        ShareHelper.shareViaSheet(this, text)
        hideCapsuleSoon(450)
    }

    /** 공유한 뒤에는 대상 앱(또는 공유 시트) 화면을 가리지 않도록 캡슐을 접는다. 버블은 남는다. */
    private fun hideCapsuleSoon(delayMs: Long) {
        main.postDelayed({ if (capsuleRoot != null && state == CapsuleState.DONE) closeCapsule() }, delayMs)
    }

    // ── 음성 인식 ───────────────────────────────────────────

    private fun ensureRecognizer(): SpeechRecognizer? {
        recognizer?.let { return it }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) return null
        val rec = runCatching { SpeechRecognizer.createSpeechRecognizer(this) }.getOrNull() ?: return null
        rec.setRecognitionListener(this)
        recognizer = rec
        return rec
    }

    private fun resetRecognizer() {
        stopRecognition(cancel = true)
        runCatching { recognizer?.destroy() }
        recognizer = null
    }

    private fun recognitionIntent(): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ko-KR")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** 캡슐이 열린 직후 처음 인식 시작 */
    private fun startListeningFresh() {
        if (!hasMicPermission()) {
            state = CapsuleState.LISTENING
            showListeningUi()
            waveform?.setActive(false)
            showEmptyState("마이크 권한이 필요해요")
            return
        }
        val rec = ensureRecognizer()
        if (rec == null) {
            state = CapsuleState.LISTENING
            showListeningUi()
            waveform?.setActive(false)
            showEmptyState("이 기기에는 음성 인식 서비스가 없어요")
            return
        }
        recognizerText.reset()
        finalText = ""
        state = CapsuleState.LISTENING
        showListeningUi()
        listening = true
        runCatching { rec.startListening(recognitionIntent()) }.onFailure {
            listening = false
            showEmptyState("음성 인식을 시작하지 못했어요")
        }
    }

    private fun restartListening() {
        stopRecognition(cancel = true)
        recognizerText.reset()
        finalText = ""
        state = CapsuleState.LISTENING
        showListeningUi()
        main.postDelayed({
            if (state == CapsuleState.LISTENING && capsuleRoot != null) startListeningFresh()
        }, 220)
    }

    private fun stopRecognition(cancel: Boolean) {
        val rec = recognizer ?: return
        if (!listening) return
        listening = false
        runCatching { if (cancel) rec.cancel() else rec.stopListening() }
    }

    private fun onDoneTap() {
        val current = recognizerText.current().trim()
        if (current.isNotEmpty()) {
            completeWith(current)
        } else {
            statusView?.text = "정리하고 있어요…"
            stopRecognition(cancel = false)
        }
    }

    /**
     * 인식 완료(또는 완료 탭): 히스토리 기록 → 길게 누르기로 미리 고른 대상이 있으면 그곳으로 바로 보내고,
     * 아니면 설정에 따라 한 손 부채꼴 다이얼(기본)·하단 캡슐 공유 칩·기본 공유 시트를 연다.
     * 자동 복사·복사됨 배지·토스트는 없다. 복사는 '클립보드'를 골랐을 때만 한다.
     */
    private fun completeWith(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) {
            showEmptyState("못 들었어요 · 다시 말해 주세요")
            return
        }
        state = CapsuleState.DONE
        stopRecognition(cancel = true)
        finalText = text
        waveform?.setActive(false)

        AppRepository.addHistory(this, text)
        vibrateLight()

        // 길게 누르기 → 대상 먼저 선택 → STT: 다이얼을 다시 띄우지 않고 고른 대상으로 바로 복사/공유
        val pending = pendingTarget
        if (pending != null) {
            pendingTarget = null
            performChip(pending, text)
            return
        }

        val s = AppRepository.settings.value
        if (s.autoShareSheet) {
            // 설정 ON: 캡슐을 접고 기본 시스템 공유 시트를 바로 연다(고른 앱은 EXTRA_CHOSEN_COMPONENT 로 추적).
            ShareHelper.shareViaSheet(this, text)
            closeCapsule()
            return
        }
        if (s.shareUiMode == ShareUiMode.DIAL) {
            // 기본: 하단 인식 캡슐을 접고 버블 주변에 초컴팩트 부채꼴 다이얼 + 텍스트 말풍선을 바로 펼친다.
            removeCapsuleWindow()
            openDial(DialMode.AFTER_STT)
            return
        }

        statusView?.text = ShareRowOps.DONE_STATUS
        statusView?.setTextColor(OverlayColors.accentOnDark(accentHex()))
        textView?.text = text
        rebuildShareRow()
        shareScroll?.visibility = View.VISIBLE
        updateActionsRow()
    }

    // ── 한 손 부채꼴 다이얼 ──────────────────────────────────

    private fun openDial(mode: DialMode) {
        if (dialView != null) return
        val lpBubble = bubbleParams ?: return
        val s = AppRepository.settings.value
        val chips = ShareRowOps.chips(AppRepository.recent.value, s.recentCount)
        val entries = chips.map { chip ->
            when (chip) {
                ShareChip.Clipboard -> DialEntry(
                    chip = chip,
                    label = ShareRowOps.CLIPBOARD_LABEL,
                    icon = ContextCompat.getDrawable(this, R.drawable.ic_copy_chip)?.mutate()
                )
                is ShareChip.App -> {
                    val info = AppInfoLoader.load(this, chip.target)
                    DialEntry(chip = chip, label = info.label, icon = info.icon?.mutate())
                }
                ShareChip.Others -> DialEntry(
                    chip = chip,
                    label = ShareRowOps.OTHERS_LABEL,
                    icon = ContextCompat.getDrawable(this, R.drawable.ic_dial_others)?.mutate()
                )
            }
        }
        val (sw, sh) = screenSize()
        val cx = lpBubble.x + lpBubble.width / 2f
        val cy = lpBubble.y + lpBubble.height / 2f
        val layout = RadialDialGeometry.layout(
            itemCount = entries.size,
            bubbleCenterX = cx,
            bubbleCenterY = cy,
            bubbleRadiusPx = lpBubble.width / 2f,
            screenW = sw.toFloat(),
            screenH = sh.toFloat(),
            density = resources.displayMetrics.density
        )
        val view = RadialDialView(
            context = this,
            layout = layout,
            entries = entries,
            accentArgb = accentArgb(),
            message = if (mode == DialMode.AFTER_STT) finalText else "",
            onSelect = { index -> onDialSelect(index) },
            onDismiss = { closeDial() },
            onCenterTap = { onDialCenterTap() }
        )
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType(),
            // v1.4.0: 다이얼이 열려 있는 동안만 포커스를 받아 뒤로가기(KEYCODE_BACK)로 닫는다 — FLAG_NOT_FOCUSABLE 없음.
            // 닫히면 창을 removeView 하므로 평소엔 다른 앱의 키 입력·뒤로가기를 방해하지 않는다.
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
        }
        runCatching { wm.addView(view, params) }.onFailure { return }
        dialView = view
        dialParams = params
        dialChips = chips
        dialMode = mode
        // 진행 링이 다이얼 스크림에 가리지 않도록 메타볼 캔버스를 다이얼 위로 올리고 본체는 숨긴다
        raiseMetaballAboveDial()
    }

    private fun removeDialWindow() {
        val v = dialView ?: return
        dialView = null
        dialParams = null
        if (v.isAttachedToWindow) runCatching { wm.removeView(v) }
        metaballView?.setDialOverlay(false)
    }

    /** ✕ · 바깥쪽 빈 영역으로 닫기 — 아무 것도 보내지 않는다. (가운데 버블 탭은 [onDialCenterTap] — 설정 열기) */
    private fun closeDial() {
        removeDialWindow()
        dialChips = emptyList()
        pendingTarget = null
        state = CapsuleState.HIDDEN
        recognizerText.reset()
        finalText = ""
    }

    private fun onDialSelect(index: Int) {
        val chip = dialChips.getOrNull(index) ?: return
        val mode = dialMode
        val text = finalText
        removeDialWindow()
        dialChips = emptyList()
        if (mode == DialMode.PRESELECT) {
            // 길게 누르기: 대상을 먼저 고르면 바로 STT 시작 → 끝나면 이 대상으로 즉시 복사/공유
            pendingTarget = chip
            state = CapsuleState.HIDDEN
            finalText = ""
            recognizerText.reset()
            openCapsule()
            return
        }
        // 1탭(인식 후): 고른 대상을 즉시 실행
        state = CapsuleState.HIDDEN
        finalText = ""
        recognizerText.reset()
        if (text.isBlank()) return
        performChip(chip, text)
    }

    /** 공유 칩 한 개 실행 — 클립보드(복사+진동 후 닫기) · 최근 앱(바로 전송) · 기타(공유 시트). */
    private fun performChip(chip: ShareChip, text: String) {
        when (chip) {
            ShareChip.Clipboard -> {
                val copied = ClipboardAction.copy(clipboardSink, text)
                if (copied) vibrateLight()
                closeCapsule()
            }
            is ShareChip.App -> {
                ShareHelper.shareToTarget(this, chip.target, text)
                hideCapsuleSoon(350)
            }
            ShareChip.Others -> {
                ShareHelper.shareViaSheet(this, text)
                hideCapsuleSoon(450)
            }
        }
    }

    private fun defaultVibrator(): Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }.getOrNull()

    private fun vibrateLight() {
        runCatching {
            defaultVibrator()?.vibrate(VibrationEffect.createOneShot(25, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    /** 액체 다리가 '톡' 끊어질 때 — 짧고 또렳한 두 박자 진동. */
    private fun vibrateSnap() {
        val done = runCatching {
            defaultVibrator()?.vibrate(
                VibrationEffect.createWaveform(longArrayOf(0L, 14L, 36L, 22L), intArrayOf(0, 160, 0, 100), -1)
            )
        }.getOrNull() != null
        if (!done) runCatching {
            defaultVibrator()?.vibrate(VibrationEffect.createOneShot(30, 170))
        }
    }

    /** 5초 꾹 누르기 달성 — 뚜렷하게 긴 한 번의 진동. */
    private fun vibrateStrong() {
        runCatching {
            defaultVibrator()?.vibrate(VibrationEffect.createOneShot(70, 230))
        }
    }

    /** v1.4.0: 먹잇감 포획 — 짧고 경쾌한 15ms 틱. */
    private fun vibrateTick() {
        runCatching {
            defaultVibrator()?.vibrate(VibrationEffect.createOneShot(15, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    // ── RecognitionListener ─────────────────────────────────

    override fun onReadyForSpeech(params: Bundle?) {
        if (state != CapsuleState.LISTENING) return
        statusView?.text = "듣고 있어요…"
        waveform?.setActive(true)
    }

    override fun onBeginningOfSpeech() {
        if (state != CapsuleState.LISTENING) return
        statusView?.text = "듣고 있어요…"
    }

    override fun onRmsChanged(rmsdB: Float) {
        if (state == CapsuleState.LISTENING) waveform?.setLevel(rmsdB)
    }

    override fun onBufferReceived(buffer: ByteArray?) {}

    override fun onEndOfSpeech() {
        if (state != CapsuleState.LISTENING) return
        statusView?.text = "정리하고 있어요…"
    }

    override fun onError(error: Int) {
        if (state != CapsuleState.LISTENING) return
        listening = false
        waveform?.setActive(false)
        val partial = recognizerText.current().trim()
        if (partial.isNotEmpty()) {
            completeWith(partial)
            return
        }
        val message = when (error) {
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
            SpeechRecognizer.ERROR_NO_MATCH -> "못 들었어요 · 다시 말해 주세요"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "마이크 권한이 필요해요"
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "음성 인식에 연결하지 못했어요 · 다시 시도해 주세요"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "음성 인식기가 바빠요 · 다시 눌러 주세요"
            else -> "인식하지 못했어요 · 다시 눌러 주세요"
        }
        if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_CLIENT) {
            resetRecognizer()
        }
        showEmptyState(message)
    }

    override fun onResults(results: Bundle?) {
        if (state != CapsuleState.LISTENING) return
        listening = false
        waveform?.setActive(false)
        val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
        completeWith(recognizerText.onFinal(best))
    }

    override fun onPartialResults(partialResults: Bundle?) {
        if (state != CapsuleState.LISTENING) return
        val best = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
        recognizerText.onPartial(best)
        val cur = recognizerText.current()
        if (cur.isNotEmpty()) {
            textView?.text = cur
            statusView?.text = "듣고 있어요…"
        }
    }

    override fun onEvent(eventType: Int, params: Bundle?) {}
}
