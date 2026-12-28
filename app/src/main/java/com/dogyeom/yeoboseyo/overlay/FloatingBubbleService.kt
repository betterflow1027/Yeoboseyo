package com.dogyeom.yeoboseyo.overlay

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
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
import com.dogyeom.yeoboseyo.core.AutoInputOps
import com.dogyeom.yeoboseyo.core.BubbleGeometry
import com.dogyeom.yeoboseyo.core.ClipboardAction
import com.dogyeom.yeoboseyo.core.ClipboardSink
import com.dogyeom.yeoboseyo.core.ColorMath
import com.dogyeom.yeoboseyo.core.DockBounds
import com.dogyeom.yeoboseyo.core.DockEdge
import com.dogyeom.yeoboseyo.core.DockEdgeGeometry
import com.dogyeom.yeoboseyo.core.DockFidget
import com.dogyeom.yeoboseyo.core.FidgetPose
import com.dogyeom.yeoboseyo.core.FootprintTrail
import com.dogyeom.yeoboseyo.core.HoldSettingsSpec
import com.dogyeom.yeoboseyo.core.HoldToSettingsGesture
import com.dogyeom.yeoboseyo.core.MetaballGeometry
import com.dogyeom.yeoboseyo.core.Prey
import com.dogyeom.yeoboseyo.core.RadialDialGeometry
import com.dogyeom.yeoboseyo.core.ReleaseVelocityTracker
import com.dogyeom.yeoboseyo.core.RecognizerText
import com.dogyeom.yeoboseyo.core.RoamBoard
import com.dogyeom.yeoboseyo.core.SafeRect
import com.dogyeom.yeoboseyo.core.ShareChip
import com.dogyeom.yeoboseyo.core.ShareRowOps
import com.dogyeom.yeoboseyo.core.ShareUiMode
import com.dogyeom.yeoboseyo.core.SpiderGait
import com.dogyeom.yeoboseyo.core.SpiderGaitSpec
import com.dogyeom.yeoboseyo.core.SpiderOffsetGeometry
import com.dogyeom.yeoboseyo.core.SpiderPreyGame
import com.dogyeom.yeoboseyo.core.SpiderPreySpec
import com.dogyeom.yeoboseyo.core.SpiderRoamController
import com.dogyeom.yeoboseyo.core.SpiderRoamSpec
import com.dogyeom.yeoboseyo.core.SpiderWebGeometry
import com.dogyeom.yeoboseyo.core.SquashStretch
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
        /** v1.5.0: 알림 빠른 토글 — 혼자 산책 모드 ON/OFF. */
        const val ACTION_TOGGLE_ROAM = "com.dogyeom.yeoboseyo.action.TOGGLE_ROAM"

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
        /** v1.5.1: VelocityTracker 속도 상한(dp/s) — 과도한 튐 방지. */
        private const val RELEASE_MAX_VELOCITY_DP_S = 9000
        /** v1.5.4: 듣기 캡슐을 닫고 입력창으로 포커스가 돌아오기를 기다리는 시간(ms). */
        private const val AUTO_INSERT_FOCUS_DELAY_MS = 70L
        /** v1.5.4: 꼼지락할 수 없는 상태일 때 다시 살피는 간격(ms) — 저빈도. */
        private const val FIDGET_RETRY_MS = 2500L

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
    /**
     * v1.5.1: 오버레이 창(콘텐츠 프레임) 캔버스 크기(px) — 상태바·컷아웃·내비게이션 바를 뺀 좌표계.
     * 터치 창 lp 좌표와 BubbleMetaballView 캔버스가 같은 원점(프레임 좌상단)을 쓰도록 도킹 기하도 이 크기로 계산한다.
     */
    private var frameWidthPx: Int = 0
    private var frameHeightPx: Int = 0
    /** v1.5.1: 손을 떼는 순간의 던지기 속도 — 최근 100ms 변위·피크로 VelocityTracker 멈칫을 보정한다. */
    private val releaseMotion = ReleaseVelocityTracker()

    // ── 메타볼 캔버스 오버레이(전체 화면 · FLAG_NOT_TOUCHABLE) ──
    private var metaballView: BubbleMetaballView? = null
    private var metaballParams: WindowManager.LayoutParams? = null
    /** v1.5.0: 버블이 붙어 있는 화면 가장자리(좌·우·상·하 4방향). */
    private var dockEdge: DockEdge = DockEdge.RIGHT
    /** 벽에 붙어 필렛/다리를 그리는 중인지. false = 자유 원(떼어낸 뒤·스냅 이동 중). */
    private var attachedToWall: Boolean = true
    /** 액체 다리 늘어남 0~1. */
    private var bridgeStretch: Float = 0f
    /** 필렛/다리 표시 정도 0~1(착지 때 차오른다). */
    private var filamentFillet: Float = 1f

    // ── 물리(스쿼시/스트레치 · v1.5.0 직선 비행 스냅) ─────────
    private val squash = SquashStretch()
    private var snapFillet: Float = 0f
    private var frameScheduled = false
    private var lastFrameAt = 0L
    /** v1.5.0: 던진 방향 직선 비행(ease-out cubic) 상태. */
    private var flightActive: Boolean = false
    private var flightLanded: Boolean = false
    private var flightStartX: Float = 0f
    private var flightStartY: Float = 0f
    private var flightTargetX: Float = 0f
    private var flightTargetY: Float = 0f
    private var flightTargetCx: Float = 0f
    private var flightTargetCy: Float = 0f
    private var flightElapsed: Float = 0f
    private var flightDuration: Float = 0f
    private var flightImpactSpeed: Float = 0f
    private var flightEdge: DockEdge = DockEdge.RIGHT
    /** v1.5.0: 버블을 손가락으로 누르고 있는 중인지 — 산책 재개 판단용. */
    private var bubbleTouching: Boolean = false

    // ── v1.5.3: 안 던지면 원래 자리 복귀 · 벽 꼭지 탄성 복원 · 타란툴라 뽑힘/팝인 · 맴돌기 ──
    /** 드래그 시작 시점의 도킹 원점(가장자리·중심) — 안 던지면 여기로 쫀득하게 되돌아가 합진다. */
    private var originEdge: DockEdge = DockEdge.RIGHT
    private var originCenterX: Float = 0f
    private var originCenterY: Float = 0f
    /** `톡!` 끊긴 직후 벽 쪽 잔여 꼭지의 스프링/감쇠 복원 상태. */
    private var tailRecoilActive: Boolean = false
    private var tailRecoilElapsed: Float = 0f
    private var tailRecoilEdge: DockEdge = DockEdge.RIGHT
    private var tailRecoilAlong: Float = 0f
    private var tailRecoilBaseHalfPx: Float = 0f
    private var tailRecoilLengthPx: Float = 0f
    /** v1.5.3: 끊김 직후 탄성 팝인 경과(초) — 음수면 이번 드래그에서 아직 팝인 전. */
    private var spiderPopElapsed: Float = -1f
    /** v1.5.3: 손가락 정지 시 주변 맴돌기(Orbit) — 정지 누적 시간·각도·직전 손가락 좌표. */
    private var spiderStillSec: Float = 0f
    private var spiderOrbitActive: Boolean = false
    private var spiderOrbitAngle: Float = 0f
    private var orbitPrevTouchX: Float = 0f
    private var orbitPrevTouchY: Float = 0f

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
    /** v1.5.0: 드래그 중 아장아장 걷기 — 보행 위상(rad)·에너지·호흡 시간·발자국 궤적. */
    private var dragGaitPhase: Float = 0f
    private var dragGaitEnergy: Float = 0f
    private var dragGaitTime: Float = 0f
    private var dragPrevCx: Float = 0f
    private var dragPrevCy: Float = 0f
    private var dragFootprints = FootprintTrail(1f)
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
    /** v1.5.4: 캡슐 창이 열려 있는 동안만 등록하는 예측형 뒤로가기 콜백. */
    private var capsuleBackCallback: OnBackInvokedCallback? = null
    // ── v1.5.4: 자동 입력 확인 캡슐(비포커스·비터치) ──────────
    private var insertedCapsuleView: View? = null
    private var insertedCapsuleParams: WindowManager.LayoutParams? = null
    private val removeInsertedCapsuleRunnable = Runnable { removeInsertedCapsule() }

    // ── v1.5.4: 도킹 물방울 다리 끝 꼼지락 이스터에그(저빈도 타이머) ──
    private val dockFidget = DockFidget()
    private var fidgetActive: Boolean = false
    private var fidgetLastAt: Long = 0L
    private val fidgetWakeRunnable = Runnable { onFidgetWake() }
    private val fidgetFrameRunnable = object : Runnable {
        override fun run() {
            if (!fidgetActive || stopping) return
            val now = SystemClock.uptimeMillis()
            val dt = ((now - fidgetLastAt).coerceIn(1L, 40L)) / 1000f
            fidgetLastAt = now
            val pose = dockFidget.update(dt)
            metaballView?.setDockFidget(pose)
            if (pose.active) {
                main.postDelayed(this, FRAME_MS)
            } else {
                fidgetActive = false
                metaballView?.setDockFidget(FidgetPose.INACTIVE)
                startFidgetWait()
            }
        }
    }

    // ── v1.5.0: 혼자 산책 모드(멍때리기 펫) ──────────────────
    private val roam = SpiderRoamController()
    /** 설정 스위치 미러(기본 OFF). */
    private var roamEnabled: Boolean = false
    /** 지금 거미줄 위를 혼자 걸어다니는 중. */
    private var roamActive: Boolean = false
    /** 산책을 끝내고 물방울로 돌아오며 웹·먹잇감이 페이드아웃되는 중. */
    private var roamFading: Boolean = false
    private var roamGaitPhase: Float = 0f
    private var roamGaitEnergy: Float = 0f
    private var roamGaitTime: Float = 0f
    private var roamPrevX: Float = 0f
    private var roamPrevY: Float = 0f
    private var roamAnchorX: Float = 0f
    private var roamAnchorY: Float = 0f
    /** 산책을 시작했을 때의 도킹 창 좌표(px) — 그만두면 즉시 이 자리로 돌아온다. */
    private var roamHomeX: Int = 0
    private var roamHomeY: Int = 0
    private var roamFootprints = FootprintTrail(1f)
    /** 사용자가 다루고 난 뒤 산책을 다시 시작하기까지의 대기(초). */
    private var roamIdleWaitSec: Float = 0f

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
        dragFootprints = FootprintTrail(resources.displayMetrics.density)
        roamFootprints = FootprintTrail(resources.displayMetrics.density)
        prefsSp = AppPrefs(this).sp.also { it.registerOnSharedPreferenceChangeListener(prefListener) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        // v1.5.0: 알림 빠른 토글 — 혼자 산책 모드 ON/OFF 를 뒤집고 즉시 반영한다
        if (intent?.action == ACTION_TOGGLE_ROAM) {
            toggleRoamQuick()
            return START_STICKY
        }
        return try {
            ServiceCompat.startForeground(
                this,
                NotificationHelper.NOTIF_ID,
                NotificationHelper.build(this, AppRepository.settings.value.spiderIdleRoamEnabled),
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
        cancelDockFidget()
        removeInsertedCapsule()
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

    /**
     * v1.5.1: 오버레이 창이 실제로 차지하는 콘텐츠 프레임(캔버스) 크기(px).
     *
     * TYPE_APPLICATION_OVERLAY 창은 상태바(컷아웃 포함) 아래 ~ 내비게이션 바 위 프레임에 배치된다.
     * 그래서 이 프레임의 캔버스 좌표계에서는 위쪽 끝 y = 0 이 상태바/펀치홀 바로 아래, 아래쪽 끝 y = h 가
     * 내비게이션 바 바로 위다. 도킹 벽과 버블 터치 창 좌표(lp.x/lp.y)도 모두 이 프레임 기준이어야
     * BubbleMetaballView 캔버스와 1:1 로 맞는다(v1.5.0 은 화면 전체 크기 + 상태바/내비 인셋을 따로 더해
     * 상·하 물방울이 허공에 뜨고 잘렸다).
     */
    private fun computeFrameSize(): Pair<Int, Int> {
        val (sw, sh) = screenSize()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val insets = wm.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.navigationBars()
            )
            return (sw - insets.left - insets.right).coerceAtLeast(1) to
                (sh - insets.top - insets.bottom).coerceAtLeast(1)
        }
        val top = statusBarInsetPx()
        val bottom = navBarHeight().coerceAtLeast(dp(24))
        return sw to (sh - top - bottom).coerceAtLeast(1)
    }

    /** 캐시된 프레임 크기 — 메타볼 캔버스가 실제로 배치되면 그 크기([onOverlaySizeChanged])로 갱신된다. */
    private fun frameSize(): Pair<Int, Int> {
        if (frameWidthPx > 0 && frameHeightPx > 0) return frameWidthPx to frameHeightPx
        val (w, h) = computeFrameSize()
        frameWidthPx = w
        frameHeightPx = h
        return w to h
    }

    /** API 30 미만에서만 쓰는 상태바 높이 폴백(px). */
    @SuppressLint("InternalInsetResource", "DiscouragedApi")
    private fun statusBarInsetPx(): Int {
        val resId = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) resources.getDimensionPixelSize(resId) else dp(24)
    }

    /** v1.5.1: 4방향 도킹 경계 — 오버레이 캔버스(프레임) 크기로 만든다. 벽은 캔버스 경계(0 / W / 0 / H) 그 자체. */
    private fun dockBounds(radiusPx: Float): DockBounds {
        val (fw, fh) = frameSize()
        return DockEdgeGeometry.bounds(
            radiusPx = radiusPx,
            screenW = fw.toFloat(),
            screenH = fh.toFloat(),
            density = resources.displayMetrics.density,
            sideTopMarginPx = dp(TOP_MARGIN_DP).toFloat(),
            sideBottomMarginPx = dp(BOTTOM_RESERVED_DP).toFloat(),
            sideMarginX = 0f
        )
    }

    /** v1.5.1: 가장자리별 웹 앵커(벽 접점) — 캔버스 경계 그 자체(좌 x=0 · 우 x=fw · 상 y=0 · 하 y=fh). */
    private fun webAnchorForEdge(edge: DockEdge, cx: Float, cy: Float, w: Float, h: Float): Pair<Float, Float> =
        when (edge) {
            DockEdge.LEFT -> 0f to cy
            DockEdge.RIGHT -> w to cy
            DockEdge.TOP -> cx to 0f
            DockEdge.BOTTOM -> cx to h
        }

    /** v1.5.0: 현재 버블을 도킹 자리로 맞춘다(약한 놓기·화면 변경·복원 공통 — 가까운 가장자리 스냅). */
    private fun snapBubbleToEdge(lp: WindowManager.LayoutParams, centerX: Float, centerY: Float) {
        val bounds = dockBounds(lp.width / 2f)
        val landing = DockEdgeGeometry.predictLanding(bounds, centerX, centerY, 0f, 0f)
        lp.x = landing.windowX.roundToInt()
        lp.y = landing.windowY.roundToInt()
        dockEdge = landing.edge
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
        val (sw, _) = screenSize()
        // v1.5.1: 화면 회전 등으로 프레임 크기가 바뀌었을 수 있으니 다시 잰다(캔버스가 다시 배치되면 콜백이 또 맞춘다)
        frameWidthPx = 0
        frameHeightPx = 0
        if (roamActive || roamFading) stopRoamNow(returnToDock = false)
        // v1.5.0: 4방향 중 가장 가까운 가장자리로 다시 스냅
        snapBubbleToEdge(lp, lp.x + lp.width / 2f, lp.y + lp.height / 2f)
        if (view.isAttachedToWindow) wm.updateViewLayout(view, lp)
        // 메타볼 상태도 새 화면 크기·가장자리에 맞춘다(도킹 상태로)
        cancelFlight()
        attachedToWall = true
        bridgeStretch = 0f
        filamentFillet = 1f
        squash.reset()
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

        val (fw, fh) = frameSize()
        // 저장된 위치 — v1.5.0: 4방향 중 가장 가까운 가장자리로 복원(옛 좌우 도킹 저장값도 그대로 호환)
        val pos: Pair<Int, Int>
        if (s.bubbleY >= 0) {
            val bounds = dockBounds(sizePx / 2f)
            val landing = DockEdgeGeometry.predictLanding(
                bounds, s.bubbleX + sizePx / 2f, s.bubbleY + sizePx / 2f, 0f, 0f
            )
            pos = landing.windowX.roundToInt() to landing.windowY.roundToInt()
            dockEdge = landing.edge
        } else {
            val defaultY = ((fh - sizePx) * 55 / 100).coerceIn(dp(TOP_MARGIN_DP), (fh - sizePx - dp(BOTTOM_RESERVED_DP)).coerceAtLeast(dp(TOP_MARGIN_DP)))
            val bounds = dockBounds(sizePx / 2f)
            val landing = DockEdgeGeometry.predictLanding(
                bounds, fw - sizePx / 2f, defaultY + sizePx / 2f, 0f, 0f
            )
            pos = landing.windowX.roundToInt() to landing.windowY.roundToInt()
            dockEdge = landing.edge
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
        attachedToWall = true
        bridgeStretch = 0f
        filamentFillet = 1f
        squash.reset()
        cancelFlight()

        // 실제 모양(본체·아이콘·필렛·다리·진행 링·거미 웹)은 전체 화면 비터치 캔버스가 그린다
        addMetaballView()
        syncMetaballStyle()
        spiderEnabled = s.spiderDragEnabled
        resetSpiderVisual()
        syncMetaballGeometry()
        // v1.5.4: 도킹 물방울 다리 끝 꼼지락 — 첫 꼼지락 예약(6~10초 뒤)
        startFidgetWait()
    }

    /** 전체 화면 FLAG_NOT_TOUCHABLE 캔버스 — 터치는 아래의 터치 타깃 창으로 그대로 통과한다. */
    private fun addMetaballView() {
        if (metaballView != null) return
        val v = BubbleMetaballView(this)
        // v1.5.1: 캔버스의 실제 배치 크기를 도킹 프레임 좌표계의 기준으로 삼는다(터치 창 lp 와 같은 좌표계)
        v.onOverlaySizeChanged = { w, h -> onOverlaySizeChanged(w, h) }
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

    /** v1.5.1: 메타볼 캔버스가 실제로 배치된 크기가 바뀌면 도킹 경계를 이 크기로 다시 맞춘다. */
    private fun onOverlaySizeChanged(w: Int, h: Int) {
        if (w <= 0 || h <= 0 || (frameWidthPx == w && frameHeightPx == h)) return
        frameWidthPx = w
        frameHeightPx = h
        metaballView?.screenW = w.toFloat()
        main.post {
            val lp = bubbleParams ?: return@post
            if (bubbleView == null || roamActive || roamFading || flightActive || bubbleTouching || spiderDragging) {
                syncMetaballGeometry()
                return@post
            }
            snapBubbleToEdge(lp, lp.x + lp.width / 2f, lp.y + lp.height / 2f)
            bubbleView?.let { if (it.isAttachedToWindow) wm.updateViewLayout(it, lp) }
            attachedToWall = true
            bridgeStretch = 0f
            filamentFillet = 1f
            syncMetaballGeometry()
        }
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
        // v1.5.4: 타란툴라는 테마 컬러 하나로 자동 합성된다(별도 스킨 선택 없음) — 뷰가 accentColor 로 실시간 변환
    }

    /** 서비스 상태(중심·가장자리·필렛·다리·스쿼시)를 캔버스에 반영한다. */
    private fun syncMetaballGeometry() {
        val v = metaballView ?: return
        val lp = bubbleParams ?: return
        val (fw, _) = frameSize()
        v.screenW = fw.toFloat()
        v.setPosition(lp.x + lp.width / 2f, lp.y + lp.height / 2f)
        v.setDock(dockEdge, attachedToWall, bridgeStretch, filamentFillet)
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
                        bubbleTouching = true
                        // v1.5.4: 탭·드래그 등 손이 닿으면 꼼지락 이스터에그 즉시 중단
                        cancelDockFidget()
                        // v1.5.0: 산책 중 터치 — 그 자리에서 멈춘다(탭이면 STT, 드래그면 사용자 드래그 우선)
                        if (roamActive) roam.pause()
                        // 스냅 비행 중에 누르면 그 자리에서 멈춘다
                        if (flightActive) {
                            cancelFlight()
                            metaballView?.setPosition(lp.x + lp.width / 2f, lp.y + lp.height / 2f)
                        }
                        downRawX = e.rawX
                        downRawY = e.rawY
                        releaseMotion.reset(e.rawX, e.rawY, e.eventTime)
                        startX = lp.x
                        startY = lp.y
                        moved = false
                        longPressed = false
                        holdTriggered = false
                        downAt = SystemClock.uptimeMillis()
                        cancelLongPress()
                        stopHoldFeedback()

                        // 손을 대는 순간의 가장자리·도킹 상태를 확정한다(가장자리에 닿아 있으면 필렛/다리로 이어진다)
                        val (fw, fh) = frameSize()
                        val cx = lp.x + lp.width / 2f
                        val cy = lp.y + lp.height / 2f
                        val r = lp.width / 2f
                        val roamingNow = roamActive || roamFading
                        if (!roamingNow) {
                            dockEdge = MetaballGeometry.edgeFor(
                                cx, cy, fw.toFloat(), fh.toFloat()
                            )
                            val gap = MetaballGeometry.gapToEdge(
                                dockEdge, cx, cy, r, fw.toFloat(), fh.toFloat()
                            )
                            // v1.5.1: 창 끝 클램핑으로 중심이 벽에서 정확히 R 이어도(gap 0) 도킹으로 본다
                            attachedToWall = gap <= MetaballGeometry.dockGapPx(r) + MetaballGeometry.dockInsetPx(r) + 1.5f
                            bridgeStretch = 0f
                            filamentFillet = if (attachedToWall) 1f else 0f
                        } else {
                            attachedToWall = false
                            bridgeStretch = 0f
                            filamentFillet = 0f
                        }
                        squash.reset()
                        syncMetaballGeometry()

                        // v1.5.3: 드래그 시작 시점의 도킹 원점 저장 — 안 던지면 이 자리로 되돌아간다
                        originEdge = dockEdge
                        originCenterX = cx
                        originCenterY = cy
                        // v1.5.3: 맴돌기·팝인 상태 초기화
                        spiderStillSec = 0f
                        spiderOrbitActive = false
                        spiderPopElapsed = -1f
                        orbitPrevTouchX = cx
                        orbitPrevTouchY = cy
                        metaballView?.setLiquidHold(false)

                        // v1.3.0: 드래그 시작 기준점 · 거미 웹 앵커(도킹했던 가장자리) 저장, 거미 상태 초기화
                        dragStartCx = cx
                        dragStartCy = cy
                        lastDragCx = cx
                        lastDragCy = cy
                        dragPrevCx = cx
                        dragPrevCy = cy
                        if (!roamingNow) {
                            val anchor = webAnchorForEdge(dockEdge, cx, cy, fw.toFloat(), fh.toFloat())
                            webAnchorX = anchor.first
                            webAnchorY = anchor.second
                            resetSpiderVisual()
                        }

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
                        releaseMotion.add(e.rawX, e.rawY, e.eventTime)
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
                            // v1.5.0: 산책 중 드래그 — 산책을 접고 현재 자리에서 사용자 드래그 우선
                            if (roamActive || roamFading) cancelRoamForDrag()
                        }
                        if (moved) {
                            if (holdTriggered) return true
                            val (fw, fh) = frameSize()
                            lp.x = (startX + dx.toInt()).coerceIn(0, (fw - lp.width).coerceAtLeast(0))
                            lp.y = (startY + dy.toInt()).coerceIn(0, (fh - lp.height).coerceAtLeast(0))
                            if (v.isAttachedToWindow) wm.updateViewLayout(v, lp)
                            dragMetaball(fw, lp)
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        tracker?.addMovement(e)
                        releaseMotion.add(e.rawX, e.rawY, e.eventTime)
                        cancelLongPress()
                        stopHoldFeedback()
                        bubbleTouching = false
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
                            tracker?.let { tr ->
                                // v1.5.1 → v1.5.3: 1000ms 기준 · 상한 속도로 계산하고, 떼기 직전 멈칫으로 속도가 죽었으면
                                // 최근 70ms 변위·80ms 피크로 보정한 벡터를 쓴다(0.11초+ 멈칫 정지면 보정 없이 안 던짐).
                                val maxVel = dp(RELEASE_MAX_VELOCITY_DP_S).toFloat()
                                tr.computeCurrentVelocity(1000, maxVel)
                                val thresholdPx = DockEdgeGeometry.FLING_THRESHOLD_DP_S * resources.displayMetrics.density
                                val resolved = releaseMotion.resolve(
                                    tr.xVelocity, tr.yVelocity, e.eventTime, thresholdPx, maxVel
                                )
                                vx = resolved[0]
                                vy = resolved[1]
                            }
                            startWallSnap(lp, vx, vy)
                        } else if (!canceled && now - downAt < 450) {
                            v.performClick()
                            onBubbleTap()
                        } else if (roamActive) {
                            // v1.5.0: 손만 살짝 대었다 뗀 경우 — 산책을 이어 간다
                            roam.resume()
                        }
                        tracker?.recycle()
                        tracker = null
                        // v1.5.4: 손을 뗀 뒤 유휴 상태로 돌아가면 꼼지락 예약을 다시 건다(이미 열린 다이얼·캡슐이면 재시도)
                        if (!moved) startFidgetWait()
                    }
                }
                return true
            }
        })
    }

    /** 드래그 중 메타볼: 가장자리와 가까우면 액체 다리가 늘어나고, 임계 거리를 넘으면 '톡' 끊어진다. */
    private fun dragMetaball(fw: Int, lp: WindowManager.LayoutParams) {
        val (_, fh) = frameSize()
        val cx = lp.x + lp.width / 2f
        val cy = lp.y + lp.height / 2f
        val r = lp.width / 2f
        val dockGap = MetaballGeometry.dockGapPx(r)
        if (attachedToWall) {
            val gap = MetaballGeometry.gapToEdge(
                dockEdge, cx, cy, r, fw.toFloat(), fh.toFloat()
            )
            if (MetaballGeometry.shouldSnapOff(gap, r)) {
                // '톡' — 액체 다리가 임계 거리(v1.5.3: 반지름 × 2.0)를 넘어 끊어진다
                attachedToWall = false
                bridgeStretch = 0f
                filamentFillet = 0f
                squash.snapBack()
                vibrateSnap()
                // v1.5.3: 벽 쪽에 뾰족하게 남은 잔여 꼭지 탄성 복원 시작 + 타란툴라 뽑힘 팝인
                startTailRecoil(cx, cy, r)
                if (spiderEnabled) spiderPopElapsed = 0f
            } else {
                bridgeStretch = MetaballGeometry.stretchProgress(gap.coerceAtLeast(dockGap), dockGap, r)
                filamentFillet = 1f
            }
        }
        val mv = metaballView ?: return
        mv.setPosition(cx, cy)
        mv.setDock(dockEdge, attachedToWall, bridgeStretch, filamentFillet)
        updateSpiderDrag(cx, cy, r)
        ensureFrameLoop()
    }

    /** v1.5.3: 끊긴 벽·벽을 따라가는 중심 좌표·꼭지 크기를 잡고 스프링 복원을 시작한다. */
    private fun startTailRecoil(cx: Float, cy: Float, r: Float) {
        tailRecoilEdge = dockEdge
        tailRecoilAlong = if (dockEdge.isVertical) cx else cy
        tailRecoilBaseHalfPx = MetaballGeometry.tailRecoilBaseHalfPx(r)
        tailRecoilLengthPx = MetaballGeometry.tailRecoilLengthPx(r)
        tailRecoilElapsed = 0f
        tailRecoilActive = true
        syncTailRecoil()
    }

    /** v1.5.3: 잔여 꼭지 복원 상태를 캔버스에 반영한다. */
    private fun syncTailRecoil() {
        val v = metaballView ?: return
        val p = MetaballGeometry.recoilProgress(tailRecoilElapsed, MetaballGeometry.TAIL_RECOIL_SEC)
        v.setTailRecoil(
            tailRecoilActive, tailRecoilEdge, tailRecoilAlong, p,
            tailRecoilBaseHalfPx, tailRecoilLengthPx
        )
    }

    // ── v1.3.0: 드래그 거미 웹 변신 ─────────────────────────

    /**
     * 드래그 거리·방향으로 거미 변신 진행도와 회전 목표를 갱신한다.
     *  - 진행도 = SpiderWebGeometry.dragProgress(드래그 시작점에서의 거리, R)
     *  - 회전 목표 = 이동 방향 atan2(vy, vx) − 90° (타란툴라 눈이 아래(+Y)를 향하므로 — 첫 방향에서는 바로 맞춘다)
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
                // v1.5.3: 새 드래그 세션 — 맴돌기 정지 누적·궤도 초기화
                spiderStillSec = 0f
                spiderOrbitActive = false
                orbitPrevTouchX = cx
                orbitPrevTouchY = cy
                dragGaitPhase = 0f
                dragGaitEnergy = 0f
                dragGaitTime = 0f
                dragFootprints.clear()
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
        val (fw, fh) = frameSize()
        if (fw <= 0 || fh <= 0) return null
        val w = fw.toFloat()
        val h = fh.toFloat()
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

    /** 거미·웹·먹잇감 상태를 캔버스에 넘긴다(진행도 × 페이드아웃 알파, 아장아장 걷기, 오프셋, 비행 실크 포함). */
    private fun syncSpiderState() {
        val v = metaballView ?: return
        val roamVisual = roamActive || roamFading
        v.setSpiderEnabled(spiderEnabled || roamVisual)
        val active = spiderDragging || spiderInFlight || spiderLanded
        val enabledForWeb = spiderEnabled || roamVisual
        // v1.5.0: 산책 중에는 은은한 웹(SpiderRoamSpec.WEB_ALPHA = 0.50), 드래그는 최대 0.96
        val webBase = if (roamVisual) SpiderRoamSpec.WEB_ALPHA else SpiderWebGeometry.webAlpha(spiderProgress)
        val webA = if (enabledForWeb && active) webBase * webFade else 0f
        // v1.4.0: 세션 페이드(먹잇감·점수 배지) = 1 → 착지 후 0.45초에 걸쳐 0
        val fade = if (enabledForWeb && active) webFade.coerceIn(0f, 1f) else 0f
        // v1.4.0: 실크 라인은 드래그 중에는 없다 — 손을 떼고 가장자리로 날아가는 동안(착지 전)에만
        val silkOn = spiderEnabled && !roamVisual && SpiderWebGeometry.silkVisible(spiderDragging, spiderInFlight, spiderLanded)
        // v1.5.3: 당기는 동안에는 액체 본체(벽에 붙은 장력 브릿지)를 유지 — 펄스 아이콘만 뽑힘에 맞춰 페이드아웃
        v.setLiquidHold(spiderDragging && attachedToWall)
        // v1.5.3: 타란툴라 스케일 — 끊김 팝인(0.88→1.12→1.0) · 당김(0.55→0.92) · 착지 복귀(0.55→1.0)
        val spiderScale = when {
            spiderPopElapsed >= 0f -> SpiderWebGeometry.popInScale(
                (spiderPopElapsed / SpiderWebGeometry.SPIDER_POP_SECONDS).coerceIn(0f, 1f)
            )
            spiderDragging -> SpiderWebGeometry.pullOutScale(spiderMorph)
            else -> SpiderWebGeometry.landingScale(spiderMorph)
        }
        v.setSpiderScale(if (enabledForWeb) spiderScale else 1f)
        v.setSpider(
            morph = if (enabledForWeb) spiderMorph else 0f,
            rotationDeg = spiderRotDeg,
            webAlpha = webA,
            webProgress = if (enabledForWeb) spiderProgress else 0f,
            anchorX = webAnchorX,
            anchorY = webAnchorY,
            offsetX = if (spiderEnabled && !roamVisual) spiderOffsetX else 0f,
            offsetY = if (spiderEnabled && !roamVisual) spiderOffsetY else 0f,
            fade = fade,
            silkOn = silkOn,
            silkX = silkAnchorX,
            silkY = silkAnchorY
        )
        // v1.5.0: 아장아장 걷기 포즈(스쿼시·스트레치·틸트·바운스·호흡) + 발자국 점
        // v1.5.3: 다리 8개 교차 보행용 보행 위상·에너지도 함께 넘긴다
        val gaitPhase = if (roamVisual) roamGaitPhase else dragGaitPhase
        val gaitEnergy = if (roamVisual) roamGaitEnergy else dragGaitEnergy
        val gaitTime = if (roamVisual) roamGaitTime else dragGaitTime
        v.setGait(
            scaleX = SpiderGait.scaleX(gaitPhase, gaitEnergy),
            scaleY = SpiderGait.scaleY(gaitPhase, gaitEnergy),
            tiltDeg = SpiderGait.tiltDeg(gaitPhase, gaitEnergy),
            bobPx = SpiderGait.bobDp(gaitPhase, gaitEnergy) * resources.displayMetrics.density,
            breathScale = SpiderGait.breathScale(gaitTime, gaitEnergy),
            phase = gaitPhase,
            energy = gaitEnergy
        )
        v.setFootprints(if (roamVisual) roamFootprints.prints else dragFootprints.prints)
        if (roamVisual) {
            // 혼자 산책 모드 — 먹잇감 3~4마리·팝업만 보여 주고 점수 배지는 숨긴다
            v.setPrey(
                prey = roam.prey.map { Prey(it.id, it.kind, it.x, it.y, 0, 0, it.phase) },
                popups = roam.popups,
                score = 0,
                best = AppRepository.spiderHighScore.value,
                timeSec = roam.timeSec,
                badgeVisible = false
            )
        } else {
            v.setPrey(
                prey = if (spiderEnabled) preyGame.prey else emptyList(),
                popups = if (spiderEnabled) preyGame.popups else emptyList(),
                score = preyGame.score,
                best = AppRepository.spiderHighScore.value,
                timeSec = preyGame.timeSec
            )
        }
    }

    /** 거미·웹 상태를 모두 초기 상태로 되돌린다(다음 드래그 전 · 착지 시 · 설정 OFF). */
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
        dragGaitPhase = 0f
        dragGaitEnergy = 0f
        dragGaitTime = 0f
        dragFootprints.clear()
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
        // v1.5.3: 팝인·맴돌기 상태 초기화 + 액체 유지 해제
        spiderPopElapsed = -1f
        spiderStillSec = 0f
        spiderOrbitActive = false
        metaballView?.setLiquidHold(false)
        syncSpiderState()
    }

    /** 설정 스위치 변경 반영 — OFF 로 바뀌면 진행 중인 거미·웹을 즉시 걷어낸다. */
    private fun syncSpiderSetting(on: Boolean) {
        val changed = spiderEnabled != on
        spiderEnabled = on
        metaballView?.setSpiderEnabled(on)
        if (changed) {
            // 산책 중에는 공유 거미 상태(변신 100%·웹)를 유지한다
            if (!on && !roamActive && !roamFading) resetSpiderVisual()
            syncSpiderState()
        }
    }

    /** 프레임 한 번: 회전 low-pass 스무딩 · 걷기 포즈 · 손가락 오프셋 · 먹잇감 포획 · 착지 복귀/페이드아웃. */
    private fun stepSpider(dt: Float) {
        // v1.5.0: 산책 중에는 산책 전용 스텝(stepRoam)이 거미를 움직인다
        if (roamActive) return
        if (!spiderEnabled && !roamFading) return
        // v1.5.3: `톡!` 끊김 직후 탄성 팝인 경과(0.18초)
        if (spiderPopElapsed >= 0f) {
            spiderPopElapsed = (spiderPopElapsed + dt).coerceAtMost(SpiderWebGeometry.SPIDER_POP_SECONDS)
        }
        if (spiderDragging || spiderInFlight) {
            spiderRotDeg = SpiderWebGeometry.smoothRotationDeg(spiderRotDeg, spiderTargetRotDeg, dt)
        }
        // v1.5.0: 아장아장 걷기 — 거미 시각 중심(손가락 + 오프셋)의 이동 거리로 보행 위상·에너지·발자국 점을 갱신한다.
        // v1.5.3: 손가락이 멉줘도 맴돌기(Orbit) 때 거미가 궤도를 돌면 그 이동이 그대로 보행이 된다.
        if (spiderEnabled && (spiderDragging || spiderInFlight || spiderLanded)) {
            val lp = bubbleParams
            if (lp != null) {
                val cx = lp.x + lp.width / 2f + spiderOffsetX
                val cy = lp.y + lp.height / 2f + spiderOffsetY
                val d = resources.displayMetrics.density
                val distPx = hypot((cx - dragPrevCx).toDouble(), (cy - dragPrevCy).toDouble()).toFloat()
                dragPrevCx = cx
                dragPrevCy = cy
                dragGaitTime += dt
                if (spiderDragging) {
                    if (distPx > 0.01f) dragGaitPhase = SpiderGait.advancePhase(dragGaitPhase, distPx / d, dt)
                    dragGaitEnergy = SpiderGait.energy(dragGaitEnergy, (distPx / d) / dt.coerceAtLeast(0.001f), dt)
                    dragFootprints.update(dt, cx, cy, distPx)
                } else {
                    dragGaitEnergy = SpiderGait.energy(dragGaitEnergy, 0f, dt)
                    dragFootprints.update(dt, cx, cy, 0f)
                }
            }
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
                dragGaitPhase = 0f
                dragGaitEnergy = 0f
                dragGaitTime = 0f
                dragFootprints.clear()
                spiderLandElapsed = 0f
                silkVisible = false
                preyGame.reset()
                // v1.5.3: 팝인·맴돌기 상태 초기화
                spiderPopElapsed = -1f
                spiderStillSec = 0f
                spiderOrbitActive = false
                if (roamFading) {
                    // v1.5.0: 산책 종료 페이드아웃 완료
                    roamFading = false
                    roam.stop()
                    roamFootprints.clear()
                    roamGaitEnergy = 0f
                    // v1.5.4: 도킹 유휴로 돌아왔으면 꼼지락 예약
                    startFidgetWait()
                }
            }
        }
        syncSpiderState()
    }

    /**
     * v1.4.0: 드래그 중 거미 시각 오프셋 — 손가락 위쪽 42~48dp 로 기어나오며 드래그 방향 성분을 low-pass 로 섞는다.
     * 같은 프레임에 거미 시각 중심으로 먹잇감을 쓸어 담고(포획 → 15ms 틱 진동 · 점수 저장), 다 잡으면 리스폰한다.
     */
    private fun stepSpiderOffsetAndPrey(dt: Float) {
        val lp = bubbleParams
        val density = resources.displayMetrics.density
        val touchX = if (lp != null) lp.x + lp.width / 2f else orbitPrevTouchX
        val touchY = if (lp != null) lp.y + lp.height / 2f else orbitPrevTouchY
        // ── v1.5.3: 손가락 정지 판정 — 0.25초 이상 거의 멉춰 있으면(이동 < 6dp = 평균 24dp/s 미만) 주변을 맴돈다 ──
        if (dt > 0f) {
            val movePx = hypot((touchX - orbitPrevTouchX).toDouble(), (touchY - orbitPrevTouchY).toDouble()).toFloat()
            val speedDpS = (movePx / dt.coerceAtLeast(0.001f)) / density
            spiderStillSec = SpiderOffsetGeometry.orbitStillSec(spiderStillSec, speedDpS, dt)
        }
        orbitPrevTouchX = touchX
        orbitPrevTouchY = touchY
        if (!spiderOrbitActive && SpiderOffsetGeometry.orbitShouldEngage(spiderStillSec, spiderMorph)) {
            spiderOrbitActive = true
            // 지금 오프셋 방향에서 이어서 궤도를 돈다 — 시각적 튐 없음
            spiderOrbitAngle = kotlin.math.atan2(spiderOffsetY, spiderOffsetX)
        } else if (spiderOrbitActive && spiderStillSec < SpiderOffsetGeometry.ORBIT_STILL_SEC) {
            // 손가락이 다시 움직이면 즉시 궤도 해제 → 민첩한 오프셋 추종으로 복귀
            spiderOrbitActive = false
        }
        if (spiderOrbitActive) {
            spiderOrbitAngle = SpiderOffsetGeometry.orbitAngleStep(spiderOrbitAngle, dt)
            val orbit = SpiderOffsetGeometry.orbitOffsetDp(spiderOrbitAngle)
            spiderOffsetTargetX = orbit[0] * density
            spiderOffsetTargetY = orbit[1] * density
            // 궤도 접선 방향을 눈이 정면으로 본다(atan2(vy, vx) − 90°)
            val vel = SpiderOffsetGeometry.orbitVelocityDp(spiderOrbitAngle)
            spiderTargetRotDeg = SpiderWebGeometry.targetRotationDeg(vel[0], vel[1])
        } else {
            spiderDirX = SpiderOffsetGeometry.smooth(spiderDirX, spiderDirTargetX, dt, SpiderOffsetGeometry.DIR_SMOOTH_RATE)
            spiderDirY = SpiderOffsetGeometry.smooth(spiderDirY, spiderDirTargetY, dt, SpiderOffsetGeometry.DIR_SMOOTH_RATE)
            val targetDp = SpiderOffsetGeometry.targetOffsetDp(spiderDirX, spiderDirY)
            // v1.5.3: 당겨 나오는 동안(morph<1)에는 오프셋이 0 → 68dp 로 자란다 — 물방울 중심에서 뽑혀 나온다
            val pullScale = spiderMorph.coerceIn(0f, 1f)
            spiderOffsetTargetX = targetDp[0] * density * pullScale
            spiderOffsetTargetY = targetDp[1] * density * pullScale
        }
        spiderOffsetX = SpiderOffsetGeometry.smooth(spiderOffsetX, spiderOffsetTargetX, dt, SpiderOffsetGeometry.SMOOTH_RATE)
        spiderOffsetY = SpiderOffsetGeometry.smooth(spiderOffsetY, spiderOffsetTargetY, dt, SpiderOffsetGeometry.SMOOTH_RATE)
        if (lp == null) return
        // 최종 손가락 좌표(움직임이 있었으면 갱신)
        val tx = lp.x + lp.width / 2f
        val ty = lp.y + lp.height / 2f
        val (fw, fh) = frameSize()
        val clamped = SpiderOffsetGeometry.clampToScreen(
            tx, ty, spiderOffsetX, spiderOffsetY,
            fw.toFloat(), fh.toFloat(), dp(SPIDER_SCREEN_MARGIN_DP).toFloat()
        )
        spiderOffsetX = clamped[0]
        spiderOffsetY = clamped[1]
        // 먹잇감 포획 판정 — 거미 시각 중심(손가락 + 오프셋)과 먹잇감 중심 거리 ≤ R×1.15
        if (preyGame.spawned) {
            val visX = tx + spiderOffsetX
            val visY = ty + spiderOffsetY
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

    // ── 물리 프레임 루프 (착지 비행 · 스쿼시/스트레치) ───────────

    private fun ensureFrameLoop() {
        if (frameScheduled || stopping) return
        if (!flightActive && squash.isSettled && !spiderAnimating && !roamEnabled && !tailRecoilActive) return
        frameScheduled = true
        lastFrameAt = SystemClock.uptimeMillis()
        main.postDelayed(frameRunnable, FRAME_MS)
    }

    /** v1.3.0: 거미·웹 프레임 루프가 필요한 동안(드래그 중 진행도 > 0 · 스냅 비행 · 착지 복귀/페이드). */
    private val spiderAnimating: Boolean
        get() = (spiderEnabled || roamFading) && (
            (spiderDragging && spiderProgress > 0f) || spiderInFlight || spiderLanded
        )

    private fun stepFrame() {
        if (stopping) return
        val now = SystemClock.uptimeMillis()
        val dt = ((now - lastFrameAt).coerceIn(1L, 40L)) / 1000f
        lastFrameAt = now
        squash.step(dt)
        if (flightActive) stepWallSnap(dt)
        // v1.5.3: 벽 쪽 잔여 꼭지 스프링/감쇠 복원 — 0.22초에 걸쳐 벽 속으로 빨려 들어간다
        if (tailRecoilActive) {
            tailRecoilElapsed += dt
            if (MetaballGeometry.recoilProgress(tailRecoilElapsed, MetaballGeometry.TAIL_RECOIL_SEC) >= 1f) {
                tailRecoilActive = false
            }
            syncTailRecoil()
        }
        // v1.5.0: 혼자 산책 모드 — 거미를 움직이고, 대기 상태면 다시 시작한다
        stepRoam(dt)
        stepSpider(dt)
        metaballView?.setSquash(squash.scaleX, squash.scaleY)
        if ((flightActive || !squash.isSettled || spiderAnimating || roamEnabled || tailRecoilActive) && !frameScheduled) {
            frameScheduled = true
            main.postDelayed(frameRunnable, FRAME_MS)
        }
    }

    private fun cancelFlight() {
        flightActive = false
        flightLanded = false
    }

    /**
     * v1.5.0 → v1.5.3: 손을 뗀 버블 — 던진 속도 벡터 방향으로 4방향 가장자리(ray-to-edge 교차)까지 **직선 ease-out cubic** 비행.
     * v1.5.3: 안 던졌으면(300dp/s 미만 또는 0.11초+ 멈칫 정지) 가장 가까운 벽이 아니라 **드래그 시작 때 도킹돼 있던 원래 자리**로
     * 쫀득하게 돌아가 합진다([DockEdgeGeometry.predictRelease]).
     */
    private fun startWallSnap(lp: WindowManager.LayoutParams, vx: Float, vy: Float) {
        val cx = lp.x + lp.width / 2f
        val cy = lp.y + lp.height / 2f
        val bounds = dockBounds(lp.width / 2f)
        val landing = DockEdgeGeometry.predictRelease(
            bounds, cx, cy, vx, vy, originEdge, originCenterX, originCenterY
        )
        val startWX = lp.x.toFloat()
        val startWY = lp.y.toFloat()
        dockEdge = landing.edge
        flightEdge = landing.edge
        attachedToWall = false
        bridgeStretch = 0f
        filamentFillet = 0f
        snapFillet = 0f
        squash.reset()
        val flingSpeed = hypot(vx.toDouble(), vy.toDouble()).toFloat()
        val distance = hypot((landing.windowX - startWX).toDouble(), (landing.windowY - startWY).toDouble()).toFloat()
        flightStartX = startWX
        flightStartY = startWY
        flightTargetX = landing.windowX
        flightTargetY = landing.windowY
        flightTargetCx = landing.centerX
        flightTargetCy = landing.centerY
        flightElapsed = 0f
        flightDuration = DockEdgeGeometry.flightDuration(distance, flingSpeed)
        // v1.5.3: 던졌으면 속도 비례, 안 던졌으면 원래 자리로 돌아가는 찰싹 합체 진동(최소 320)
        flightImpactSpeed = if (landing.flung) (flingSpeed * 0.8f).coerceAtLeast(900f) else maxOf(flingSpeed * 0.5f, 320f)
        flightLanded = false
        flightActive = flightDuration > 0f
        val spiderFlying = spiderEnabled && spiderMorph > 0.001f
        if (spiderFlying) {
            // v1.3.0: 거미로 변신한 채 날아간다 — 착지하면 물방울로 모핑 복귀하며 웹이 사라진다
            spiderDragging = false
            spiderInFlight = flightActive
            spiderLanded = !flightActive
            spiderReleaseMorph = spiderMorph
            spiderReleaseProgress = spiderProgress
            webFade = 1f
            spiderLandElapsed = 0f
            // v1.4.0 → v1.5.0: 날아가는 동안에만 꼬리 실크 라인 — 도착 가장자리 벽 접점으로 팽팽하게 잇는다
            silkVisible = flightActive
            val contact = DockEdgeGeometry.wallContact(landing.edge, landing.centerX, landing.centerY, bounds)
            silkAnchorX = contact.first
            silkAnchorY = contact.second
            spiderOffsetTargetX = 0f
            spiderOffsetTargetY = 0f
            if (flingSpeed >= RELEASE_DIRECTION_MIN_VELOCITY) {
                spiderTargetRotDeg = SpiderWebGeometry.targetRotationDeg(vx, vy)
            }
            syncSpiderState()
        } else {
            silkVisible = false
            resetSpiderVisual()
        }
        if (!flightActive) {
            // 이미 착지 자리 — 바로 붙인다
            finishWallSnap(lp)
            return
        }
        syncMetaballGeometry()
        ensureFrameLoop()
    }

    private fun stepWallSnap(dt: Float) {
        val lp = bubbleParams ?: return
        flightElapsed += dt
        val progress = DockEdgeGeometry.flightProgress(flightElapsed, flightDuration)
        val done = progress >= 1f
        if (done && !flightLanded) {
            flightLanded = true
            // 가장자리에 찰싹 붙는 순간: 가로 찌그러짐(스쿼시)·세로 늘어남 + 짧은 진동 + 필렛이 차오르기 시작
            if (flightImpactSpeed > 0f) {
                squash.impact(flightImpactSpeed)
                // v1.5.1: 벽에 찰싹 붙는 순간 — 가볍고 똑똑한 1틱
                vibrateLand()
            }
            if (spiderInFlight && !spiderLanded) {
                // v1.3.0: 벽에 찰싹 붙는 순간 — 거미→물방울 모핑 복귀와 거미 웹 페이드아웃이 시작된다
                spiderLanded = true
                spiderLandElapsed = 0f
                // v1.4.0: 가장자리에 착지하면 실크 라인은 사라진다
                silkVisible = false
            }
        }
        if (flightLanded) snapFillet = (snapFillet + dt / FILLET_RAMP_SEC).coerceAtMost(1f)
        // v1.5.0: 직선 ease-out cubic — 시작점 → 실제 착지점(x·y 모두 함께 이동)
        val x = DockEdgeGeometry.flightX(flightStartX, flightTargetX, progress).roundToInt()
        val y = DockEdgeGeometry.flightY(flightStartY, flightTargetY, progress).roundToInt()
        if (lp.x != x || lp.y != y) {
            lp.x = x
            lp.y = y
            bubbleView?.let { if (it.isAttachedToWindow) wm.updateViewLayout(it, lp) }
        }
        if (!done) {
            filamentFillet = snapFillet
            metaballView?.setPosition(lp.x + lp.width / 2f, lp.y + lp.height / 2f)
            metaballView?.setDock(flightEdge, flightLanded, 0f, snapFillet)
        } else {
            flightActive = false
            finishWallSnap(lp)
        }
    }

    private fun finishWallSnap(lp: WindowManager.LayoutParams) {
        flightActive = false
        lp.x = flightTargetX.roundToInt()
        lp.y = flightTargetY.roundToInt()
        bubbleView?.let { if (it.isAttachedToWindow) wm.updateViewLayout(it, lp) }
        attachedToWall = true
        bridgeStretch = 0f
        filamentFillet = 1f
        snapFillet = 1f
        dockEdge = flightEdge
        metaballView?.setPosition(lp.x + lp.width / 2f, lp.y + lp.height / 2f)
        metaballView?.setDock(dockEdge, true, 0f, 1f)
        AppRepository.updateSettings(this) { it.copy(bubbleX = lp.x, bubbleY = lp.y) }
        AppRepository.recordDockEdge(this, dockEdge)
        // v1.5.4: 벽에 다시 붙으면 꼼지락 예약
        startFidgetWait()
    }

    // ── v1.5.4: 도킹 물방울 다리 끝 꼼지락 이스터에그 ──────────

    /** 지금 꼼지락을 보여 줘도 되는 유휴 도킹 상태인지 — 탭·드래그·다이얼·산책·비행 중엔 없다. */
    private fun canFidget(): Boolean =
        attachedToWall && !flightActive && !spiderDragging && !spiderInFlight && !spiderLanded &&
            !roamActive && !roamFading && dialView == null && capsuleRoot == null &&
            !bubbleTouching && !holdGesture.isHolding && !tailRecoilActive &&
            state == CapsuleState.HIDDEN && !stopping

    /** 6~10초 랜덤 대기를 새로 뽑아 저빈도 타이머를 건다(대기 중 프레임 루프 없음). */
    private fun startFidgetWait() {
        if (stopping || fidgetActive) return
        main.removeCallbacks(fidgetWakeRunnable)
        dockFidget.scheduleNext()
        val delayMs = (dockFidget.waitSec * 1000f).toLong().coerceAtLeast(500L)
        main.postDelayed(fidgetWakeRunnable, delayMs)
    }

    private fun onFidgetWake() {
        if (stopping) return
        if (!canFidget()) {
            // 다이얼·캡슐·산책 등으로 지금은 못 보여 준다 — 잠시 뒤 다시 살핀다
            main.removeCallbacks(fidgetWakeRunnable)
            main.postDelayed(fidgetWakeRunnable, FIDGET_RETRY_MS)
            return
        }
        dockFidget.beginPeek()
        metaballView?.setDockFidget(dockFidget.currentPose())
        fidgetActive = true
        fidgetLastAt = SystemClock.uptimeMillis()
        main.removeCallbacks(fidgetFrameRunnable)
        main.postDelayed(fidgetFrameRunnable, FRAME_MS)
    }

    /** 탭 · 드래그 · 다이얼 · 산책 · 비행 — 꼼지락 즉시 중단. */
    private fun cancelDockFidget() {
        main.removeCallbacks(fidgetWakeRunnable)
        main.removeCallbacks(fidgetFrameRunnable)
        fidgetActive = false
        dockFidget.cancel()
        metaballView?.setDockFidget(FidgetPose.INACTIVE)
    }

    // ── v1.5.0: 혼자 산책 모드(멍때리기 펫) ─────────────────

    /** 산책을 시작할 수 있는 평소 대기 상태인지 — STT·다이얼·캡슐 미열림, 손 안 댐, 드래그/비행 아님. */
    private fun canStartRoam(): Boolean =
        roamEnabled && !roamActive && !roamFading &&
            state == CapsuleState.HIDDEN && capsuleRoot == null && dialView == null &&
            !spiderDragging && !spiderInFlight && !spiderLanded && !flightActive &&
            !bubbleTouching && !holdGesture.isHolding

    /** v1.5.0: 산책 시작 — 도킹 앵커 기준 웹을 펴고, 거미줄 위에 먹잇감 3~4마리를 놓는다. */
    private fun tryStartRoam() {
        if (!canStartRoam()) return
        cancelDockFidget()
        val lp = bubbleParams ?: return
        val (fw, fh) = frameSize()
        if (fw <= 0 || fh <= 0) return
        val w = fw.toFloat()
        val h = fh.toFloat()
        val r = lp.width / 2f
        val d = resources.displayMetrics.density
        val cx = lp.x + r
        val cy = lp.y + r
        val anchor = webAnchorForEdge(dockEdge, cx, cy, w, h)
        roamAnchorX = anchor.first
        roamAnchorY = anchor.second
        webAnchorX = roamAnchorX
        webAnchorY = roamAnchorY
        val center = SpiderWebGeometry.webCenter(roamAnchorX, roamAnchorY, w, h)
        val coverR = SpiderWebGeometry.coverRadius(center[0], center[1], w, h)
        val safe = SafeRect(
            dp(SpiderRoamSpec.SAFE_LEFT_DP.toInt()).toFloat(),
            dp(SpiderRoamSpec.SAFE_TOP_DP.toInt()).toFloat(),
            w - dp(SpiderRoamSpec.SAFE_RIGHT_DP.toInt()),
            h - dp(SpiderRoamSpec.SAFE_BOTTOM_DP.toInt())
        )
        val board = RoamBoard(
            center[0], center[1], coverR,
            SpiderWebGeometry.radialAngles360(), SpiderWebGeometry.ringFractions(),
            safe, d
        )
        if (!roam.start(board, cx, cy)) return

        roamHomeX = lp.x
        roamHomeY = lp.y
        roamActive = true
        roamFading = false
        roamIdleWaitSec = 0f
        roamGaitPhase = 0f
        roamGaitEnergy = 0f
        roamGaitTime = 0f
        roamFootprints.clear()
        roamPrevX = roam.x
        roamPrevY = roam.y
        // 거미 변신 100% · 웹 페이드 없음 — 드래그 세션의 착지 페이드 상태는 접어 둔다
        spiderDragging = false
        spiderInFlight = false
        spiderLanded = false
        spiderMorph = 1f
        spiderProgress = 1f
        webFade = 1f
        spiderRotDeg = SpiderWebGeometry.targetRotationDeg(roam.dirX, roam.dirY)
        spiderTargetRotDeg = spiderRotDeg
        spiderRotInit = true
        silkVisible = false
        spiderOffsetX = 0f
        spiderOffsetY = 0f
        attachedToWall = false
        bridgeStretch = 0f
        filamentFillet = 0f
        squash.reset()
        moveBubbleWindowTo(roam.x, roam.y, lp)
        metaballView?.setPosition(roam.x, roam.y)
        metaballView?.setDock(dockEdge, false, 0f, 0f)
        syncSpiderState()
        ensureFrameLoop()
    }

    /** v1.5.0: 산책 프레임 — 거미를 움직이고(터치 박스도 따라 이동), 대기 상태가 되면 다시 시작한다. */
    private fun stepRoam(dt: Float) {
        if (roamActive) {
            val lp = bubbleParams ?: return
            val d = resources.displayMetrics.density
            roam.update(dt)
            if (roam.caughtThisFrame) vibrateTick()
            val distPx = hypot((roam.x - roamPrevX).toDouble(), (roam.y - roamPrevY).toDouble()).toFloat()
            roamPrevX = roam.x
            roamPrevY = roam.y
            roamGaitTime += dt
            if (distPx > 0.01f) {
                roamGaitPhase = SpiderGait.advancePhase(roamGaitPhase, distPx / d, dt)
                roamGaitEnergy = SpiderGait.energy(roamGaitEnergy, (distPx / d) / dt.coerceAtLeast(0.001f), dt)
            } else {
                roamGaitEnergy = SpiderGait.energy(roamGaitEnergy, 0f, dt)
            }
            roamFootprints.update(dt, roam.x, roam.y, distPx)
            spiderTargetRotDeg = SpiderWebGeometry.targetRotationDeg(roam.dirX, roam.dirY)
            if (roam.speedPxPerSec > 0f) {
                spiderRotDeg = SpiderWebGeometry.smoothRotationDeg(spiderRotDeg, spiderTargetRotDeg, dt)
            }
            moveBubbleWindowTo(roam.x, roam.y, lp)
            metaballView?.setPosition(roam.x, roam.y)
            attachedToWall = false
            metaballView?.setDock(dockEdge, false, 0f, 0f)
            syncSpiderState()
            return
        }
        if (!roamEnabled) return
        if (canStartRoam()) {
            roamIdleWaitSec += dt
            if (roamIdleWaitSec >= SpiderRoamSpec.RESTART_DELAY_SECONDS) {
                roamIdleWaitSec = 0f
                tryStartRoam()
                ensureFrameLoop()
            }
        } else {
            roamIdleWaitSec = 0f
        }
    }

    /** v1.5.0: 터치 타깃 창을 거미 위치로 옮긴다 — 산책 중엔 타란툴라 위치가 곧 터치 박스. */
    private fun moveBubbleWindowTo(cx: Float, cy: Float, lp: WindowManager.LayoutParams) {
        val (fw, fh) = frameSize()
        val x = (cx - lp.width / 2f).roundToInt().coerceIn(0, (fw - lp.width).coerceAtLeast(0))
        val y = (cy - lp.height / 2f).roundToInt().coerceIn(0, (fh - lp.height).coerceAtLeast(0))
        if (lp.x != x || lp.y != y) {
            lp.x = x
            lp.y = y
            bubbleView?.let { if (it.isAttachedToWindow) wm.updateViewLayout(it, lp) }
        }
    }

    /** v1.5.0: 산책을 바로 끝내고 물방울 도킹 자리로 돌아온다(탭 STT · 길게 다이얼). 웹·먹잇감은 0.45초 페이드아웃. */
    private fun endRoamReturnToDock() {
        if (!roamActive && !roamFading) return
        roamActive = false
        roam.pause()
        val lp = bubbleParams
        if (lp == null) {
            roamFading = false
            roam.stop()
            syncSpiderState()
            return
        }
        lp.x = roamHomeX
        lp.y = roamHomeY
        bubbleView?.let { if (it.isAttachedToWindow) wm.updateViewLayout(it, lp) }
        attachedToWall = true
        bridgeStretch = 0f
        filamentFillet = 1f
        squash.reset()
        // 착지 모핑 + 웹 페이드아웃 (0.16초 / 0.45초)
        spiderDragging = false
        spiderInFlight = false
        spiderLanded = true
        spiderLandElapsed = 0f
        spiderReleaseMorph = 1f
        spiderReleaseProgress = 1f
        spiderMorph = 1f
        spiderProgress = 1f
        webFade = 1f
        spiderRotInit = false
        silkVisible = false
        roamFading = true
        metaballView?.setPosition(lp.x + lp.width / 2f, lp.y + lp.height / 2f)
        metaballView?.setDock(dockEdge, true, 0f, 1f)
        syncSpiderState()
        ensureFrameLoop()
    }

    /** v1.5.0: 산책을 즉시 정리(스위치 OFF · 화면 변경 · 서비스 종료) — 페이드 없이 바로. */
    private fun stopRoamNow(returnToDock: Boolean) {
        if (!roamActive && !roamFading) return
        roamActive = false
        roamFading = false
        roam.stop()
        roamFootprints.clear()
        roamGaitEnergy = 0f
        if (returnToDock) {
            val lp = bubbleParams
            if (lp != null) {
                lp.x = roamHomeX
                lp.y = roamHomeY
                bubbleView?.let { if (it.isAttachedToWindow) wm.updateViewLayout(it, lp) }
                attachedToWall = true
                filamentFillet = 1f
                bridgeStretch = 0f
            }
        }
        resetSpiderVisual()
        syncMetaballGeometry()
        // v1.5.4: 도킹으로 돌아왔으면 꼼지락 예약
        if (returnToDock) startFidgetWait()
    }

    /** v1.5.0: 산책 중 드래그 — 산책 시각을 접고 그 자리에서 사용자 드래그로 넘어간다. */
    private fun cancelRoamForDrag() {
        if (!roamActive && !roamFading) return
        roamActive = false
        roamFading = false
        roam.stop()
        roamFootprints.clear()
        roamGaitEnergy = 0f
        attachedToWall = false
        bridgeStretch = 0f
        filamentFillet = 0f
        resetSpiderVisual()
    }

    /** v1.5.0: 설정 스위치 변경 반영 — ON 이면 대기 상태일 때 즉시 산책, OFF 면 즉시 도킹 복귀. */
    private fun syncRoamSetting(on: Boolean) {
        if (roamEnabled == on) return
        roamEnabled = on
        if (on) {
            tryStartRoam()
        } else {
            stopRoamNow(returnToDock = true)
        }
        ensureFrameLoop()
        applyNotification()
    }

    /** v1.5.0: 알림의 `산책 켜기/끄기` — 설정값을 뒤집고 즉시 반영·알림 갱신. */
    private fun toggleRoamQuick() {
        val cur = AppRepository.settings.value.spiderIdleRoamEnabled
        AppRepository.updateSettings(this) { it.copy(spiderIdleRoamEnabled = !cur) }
        syncRoamSetting(!cur)
        applyNotification()
    }

    /** v1.5.0: 상시 알림 갱신 — 산책 버튼 라벨(`산책 켜기/끄기`)과 문구를 현재 상태로. */
    private fun applyNotification() {
        runCatching {
            NotificationHelper.ensureChannel(this)
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            nm.notify(
                NotificationHelper.NOTIF_ID,
                NotificationHelper.build(this, AppRepository.settings.value.spiderIdleRoamEnabled)
            )
        }
    }

    /** 5.0초 꾹 누르기 달성: 진행 링·다이얼을 닫고, 뚜렷한 진동과 함께 설정 화면(탭 0)을 연다. */
    private fun triggerHoldSettings() {
        holdTriggered = true
        main.removeCallbacks(holdTicker)
        metaballView?.setHoldProgress(0f)
        if (dialView != null) closeDial()
        // v1.5.0: 산책 중이었다면 도킹 자리로 돌아온다
        if (roamActive || roamFading) stopRoamNow(returnToDock = true)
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
        // v1.5.0: 산책 중 길게 누르기 — 먼저 물방울 도킹 자리로 돌아온 뒤 다이얼을 연다
        if (roamActive || roamFading) endRoamReturnToDock()
        vibrateLight()
        openDial(DialMode.PRESELECT)
    }

    /**
     * v1.5.0: 다이얼의 산책 미니 버튼 — 혼자 산책 모드를 즉시 토글하고 짧은 햅틱과 함께 다이얼을 닫는다.
     * 켜지면 잠시 뒤 바로 산책을 시작하고, 꺼지면 물방울 도킹으로 돌아온다.
     */
    private fun onDialRoamTap() {
        val cur = AppRepository.settings.value.spiderIdleRoamEnabled
        closeDial()
        vibrateLight()
        AppRepository.updateSettings(this) { it.copy(spiderIdleRoamEnabled = !cur) }
        syncRoamSetting(!cur)
        applyNotification()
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
        // v1.5.0: 혼자 산책 모드 설정 변경 — 알림·다이얼에서 켜고 끄면 즉시 반영된다
        syncRoamSetting(s.spiderIdleRoamEnabled)
        val view = bubbleView ?: return
        val lp = bubbleParams ?: return
        val sizePx = bubbleDiameterPx(s.bubbleSizePct)
        if (sizePx != bubbleSizePx || lp.width != sizePx) {
            bubbleSizePx = sizePx
            lp.width = sizePx
            lp.height = sizePx
            // v1.5.0: 크기가 바뀌어도 현재 가장자리에 그대로 붙어 있게 다시 스냅
            if (roamActive || roamFading) stopRoamNow(returnToDock = true)
            snapBubbleToEdge(lp, lp.x + sizePx / 2f, lp.y + sizePx / 2f)
        }
        // 테마 컬러·투명도·크기는 메타볼 캔버스가 그리고, 캔버스 좌표도 함께 맞춘다
        syncMetaballStyle()
        syncMetaballGeometry()
        if (view.isAttachedToWindow) wm.updateViewLayout(view, lp)
    }

    private fun removeBubbleWindow() {
        cancelFlight()
        cancelDockFidget()
        roamActive = false
        roamFading = false
        roam.stop()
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
        // v1.5.4: 탭 → 꼼지락 이스터에그 즉시 중단
        cancelDockFidget()
        // v1.5.0: 산책 중 탭 → 즉시 STT — 타란툴라가 물방울 도킹 자리로 돌아온다
        if (roamActive || roamFading) endRoamReturnToDock()
        addCapsuleWindow()
        startListeningFresh()
    }

    /** v1.5.4: 캡슐 창 생성(포커스·뒤로가기 콜백 포함) — 듣기 시작과 분리해 DONE 복귀에도 재사용한다. */
    private fun addCapsuleWindow() {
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
        // v1.5.4: 캡슐이 접히고 유휴로 돌아왔으면 꼼지락 예약
        startFidgetWait()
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
     * v1.5.4: 설정 ON + 접근성 서비스 활성 + 편집 가능한 포커스 입력창이 있으면 받아쓴 글을 그 자리에 바로 끼워 넣는다.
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
        // v1.5.4: 선택된 입력창에 바로 넣기 — v1.5.5 에서 접근성 서비스 비활성화(ACCESSIBILITY_ENABLED=false)되어
        // 이 분기는 실행되지 않고, 항상 아래 deliverRecognizedText 의 부채꼴 다이얼/공유 흐름으로 간다.
        if (AutoInputOps.ACCESSIBILITY_ENABLED && s.autoPasteFocusedInput) {
            val acc = YeoboseyoAccessibilityService.activeInstance
            if (acc != null && AutoInputOps.canAutoInsert(true, true, acc.hasFocusedEditableInput())) {
                // 듣기 캡슐을 먼저 접어 원래 앱 입력창으로 포커스를 돌려준 뒤, 잠깐 뒤 그 자리에 끼워 넣는다
                removeCapsuleWindow()
                main.postDelayed({ finishAutoInsert(acc, text) }, AUTO_INSERT_FOCUS_DELAY_MS)
                return
            }
        }
        deliverRecognizedText(text, s)
    }

    /** v1.5.4: 포커스가 돌아온 입력창에 받아쓴 글을 넣는다. 실패하면 기존 다이얼/공유 흐름으로 안전하게 넘어간다. */
    private fun finishAutoInsert(acc: YeoboseyoAccessibilityService, text: String) {
        if (stopping) return
        val inserted = runCatching { acc.insertIntoFocusedInput(text) }.getOrDefault(false)
        if (inserted) {
            // 짧은 완료 햅틱 + 조용한 확인 캡슐("입력창에 넣었어요 ✓") 후 즉시 대기 복귀
            state = CapsuleState.HIDDEN
            recognizerText.reset()
            vibrateLight()
            showInsertedCapsule()
            startFidgetWait()
            return
        }
        deliverRecognizedText(text, AppRepository.settings.value)
    }

    /** STT 완료 후 전달 경로 — 설정에 따라 기본 공유 시트 · 부채꼴 다이얼 · 하단 캡슐 공유 칩. */
    private fun deliverRecognizedText(text: String, s: AppSettings) {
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
        // 하단 캡슐 공유 칩 모드 — 자동 입력 fallback 으로 캡슐이 접혀 있었다면 다시 세워 DONE 상태로 보여 준다
        if (capsuleRoot == null) addCapsuleWindow()
        state = CapsuleState.DONE
        finalText = text
        statusView?.text = ShareRowOps.DONE_STATUS
        statusView?.setTextColor(OverlayColors.accentOnDark(accentHex()))
        textView?.text = text
        rebuildShareRow()
        shareScroll?.visibility = View.VISIBLE
        updateActionsRow()
    }

    /**
     * v1.5.4: 자동 입력 성공 확인 캡슐 — 토스트 대신 조용한 알약 한 줄("입력창에 넣었어요 ✓").
     * 포커스를 가져가지 않는 FLAG_NOT_FOCUSABLE · FLAG_NOT_TOUCHABLE 이라 키보드·입력창을 방해하지 않는다.
     */
    private fun showInsertedCapsule() {
        removeInsertedCapsule()
        val tv = TextView(this).apply {
            text = AutoInputOps.CONFIRM_TEXT
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(OverlayColors.TextMain)
            gravity = Gravity.CENTER
            background = roundedBg(OverlayColors.CapsuleBg, dp(24).toFloat(), Color.parseColor("#26FFFFFF"), dp(1))
            setPadding(dp(18), dp(11), dp(18), dp(11))
            elevation = dp(10).toFloat()
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            x = 0
            y = navBarHeight() + dp(24)
        }
        runCatching { wm.addView(tv, lp) }.onFailure { return }
        insertedCapsuleView = tv
        insertedCapsuleParams = lp
        main.removeCallbacks(removeInsertedCapsuleRunnable)
        main.postDelayed(removeInsertedCapsuleRunnable, AutoInputOps.CONFIRM_CAPSULE_MS)
    }

    private fun removeInsertedCapsule() {
        main.removeCallbacks(removeInsertedCapsuleRunnable)
        val v = insertedCapsuleView ?: return
        insertedCapsuleView = null
        insertedCapsuleParams = null
        if (v.isAttachedToWindow) runCatching { wm.removeView(v) }
    }

    // ── 한 손 부채꼴 다이얼 ──────────────────────────────────

    private fun openDial(mode: DialMode) {
        if (dialView != null) return
        // v1.5.4: 다이얼이 열리면 꼼지락 즉시 중단
        cancelDockFidget()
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
        // v1.5.1: 다이얼도 같은 오버레이 프레임 캔버스에 그려지므로 프레임 크기·중심 좌표로 배치한다
        val (fw, fh) = frameSize()
        val cx = lpBubble.x + lpBubble.width / 2f
        val cy = lpBubble.y + lpBubble.height / 2f
        val layout = RadialDialGeometry.layout(
            itemCount = entries.size,
            bubbleCenterX = cx,
            bubbleCenterY = cy,
            bubbleRadiusPx = lpBubble.width / 2f,
            screenW = fw.toFloat(),
            screenH = fh.toFloat(),
            density = resources.displayMetrics.density
        )
        val view = RadialDialView(
            context = this,
            layout = layout,
            entries = entries,
            accentArgb = accentArgb(),
            message = if (mode == DialMode.AFTER_STT) finalText else "",            onSelect = { index -> onDialSelect(index) },
            onDismiss = { closeDial() },
            onCenterTap = { onDialCenterTap() },
            // v1.5.0: 다이얼 미니 산책 버튼 — 현재 설정 상태로 색을 구분하고, 탭하면 즉시 토글한다
            roamEnabled = s.spiderIdleRoamEnabled,
            onRoamTap = { onDialRoamTap() }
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
        // v1.5.4: 다이얼이 닫히고 유휴로 돌아왔으면 꼼지락 예약
        startFidgetWait()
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

    /** v1.5.1: 벽 착지 — 가볍고 똑똑한 짧은 1틱(착! 붙는 손맛). */
    private fun vibrateLand() {
        runCatching {
            defaultVibrator()?.vibrate(VibrationEffect.createOneShot(14, 140))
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
