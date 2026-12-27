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
import android.view.MotionEvent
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
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.dogyeom.yeoboseyo.R
import com.dogyeom.yeoboseyo.core.AppSettings
import com.dogyeom.yeoboseyo.core.AppTarget
import com.dogyeom.yeoboseyo.core.BubbleGeometry
import com.dogyeom.yeoboseyo.core.ClipboardAction
import com.dogyeom.yeoboseyo.core.ClipboardSink
import com.dogyeom.yeoboseyo.core.RecognizerText
import com.dogyeom.yeoboseyo.core.ShareChip
import com.dogyeom.yeoboseyo.core.ShareRowOps
import com.dogyeom.yeoboseyo.data.AppPrefs
import com.dogyeom.yeoboseyo.data.AppRepository
import kotlin.math.hypot

/**
 * 다른 앱 위에 뜨는 잔디색 마이크 버블(FGS)과, 버블을 한 번 누르면 열리는
 * 하단 다크 캡슐(실시간 STT → 공유 목록: 클립보드 고정 첫 번째 + 최근 공유 앱 + 기타)을 담당한다.
 * 인식 완료 시 자동 복사하지 않는다 — '클립보드' 칩을 누를 때만 복사하고 배지·토스트 없이 캡슐을 닫는다.
 * 음성 오디오 파일은 어디에도 저장하지 않는다. 변환된 글자만 히스토리에 남는다.
 */
class FloatingBubbleService : Service(), RecognitionListener {

    companion object {
        const val ACTION_START = "com.dogyeom.yeoboseyo.action.START"
        const val ACTION_STOP = "com.dogyeom.yeoboseyo.action.STOP"
        const val ACTION_REFRESH = "com.dogyeom.yeoboseyo.action.REFRESH"

        private const val BUBBLE_BASE_DP = 56
        private const val EDGE_MARGIN_DP = 10
        private const val TOP_MARGIN_DP = 56
        private const val BOTTOM_RESERVED_DP = 96

        @Volatile
        var isRunning: Boolean = false
            private set
    }

    private enum class CapsuleState { HIDDEN, LISTENING, DONE, EMPTY }

    private lateinit var wm: WindowManager
    private val main = Handler(Looper.getMainLooper())

    private var prefsSp: SharedPreferences? = null

    // ── 버블 ────────────────────────────────────────────────
    private var bubbleView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var bubbleSizePx = 0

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

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            AppPrefs.KEY_SETTINGS -> main.post {
                if (stopping) return@post
                applyAppearance()
                if (state == CapsuleState.DONE) rebuildShareRow()
            }
            AppPrefs.KEY_RECENT -> main.post {
                if (stopping) return@post
                if (state == CapsuleState.DONE) rebuildShareRow()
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
        prefsSp?.unregisterOnSharedPreferenceChangeListener(prefListener)
        stopRecognition(cancel = true)
        recognizer?.destroy()
        recognizer = null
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

    private fun overlayType(): Int = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

    private fun onScreenChanged() {
        val lp = bubbleParams ?: return
        val view = bubbleView ?: return
        val (sw, sh) = screenSize()
        val snapped = BubbleGeometry.snap(
            lp.x, lp.y, lp.width, sw, sh,
            dp(EDGE_MARGIN_DP), dp(TOP_MARGIN_DP), dp(BOTTOM_RESERVED_DP)
        )
        lp.x = snapped.first
        lp.y = snapped.second
        if (view.isAttachedToWindow) wm.updateViewLayout(view, lp)
        val cParams = capsuleParams
        val cRoot = capsuleRoot
        if (cParams != null && cRoot != null) {
            cParams.width = (sw - dp(16)).coerceAtLeast(dp(200))
            if (cRoot.isAttachedToWindow) wm.updateViewLayout(cRoot, cParams)
            applyCapsuleBottomPadding(cRoot)
        }
    }

    // ── 버블 ────────────────────────────────────────────────

    private fun addBubble() {
        val s = AppRepository.settings.value
        val sizePx = bubbleDiameterPx(s.bubbleSizePct)
        bubbleSizePx = sizePx

        val view = FrameLayout(this).apply {
            background = ringCircleBg(OverlayColors.Green, Color.parseColor("#66FFFFFF"), dp(2))
            contentDescription = "여보세요 음성 인식"
            isClickable = true
            isFocusable = true
        }
        val iconSize = (sizePx * 0.52f).toInt()
        view.addView(
            ImageView(this).apply {
                setImageResource(R.drawable.ic_stat_mic)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
            },
            FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER)
        )

        val (sw, sh) = screenSize()
        val edge = dp(EDGE_MARGIN_DP)
        val top = dp(TOP_MARGIN_DP)
        val bottom = dp(BOTTOM_RESERVED_DP)
        val pos = if (s.bubbleX >= 0 && s.bubbleY >= 0) {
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
        view.alpha = s.bubbleAlphaPct / 100f
        wm.addView(view, lp)
        bubbleView = view
        bubbleParams = lp
    }

    private fun attachBubbleTouch(view: View, lp: WindowManager.LayoutParams) {
        val slop = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, 8f, resources.displayMetrics
        )
        view.setOnTouchListener(object : View.OnTouchListener {
            private var downRawX = 0f
            private var downRawY = 0f
            private var startX = 0
            private var startY = 0
            private var moved = false
            private var downAt = 0L

            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downRawX = e.rawX
                        downRawY = e.rawY
                        startX = lp.x
                        startY = lp.y
                        moved = false
                        downAt = SystemClock.uptimeMillis()
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - downRawX
                        val dy = e.rawY - downRawY
                        if (!moved && hypot(dx.toDouble(), dy.toDouble()) > slop) moved = true
                        if (moved) {
                            val (sw, sh) = screenSize()
                            lp.x = (startX + dx.toInt()).coerceIn(0, (sw - lp.width).coerceAtLeast(0))
                            lp.y = (startY + dy.toInt()).coerceIn(0, (sh - lp.height).coerceAtLeast(0))
                            if (v.isAttachedToWindow) wm.updateViewLayout(v, lp)
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (moved) {
                            snapBubbleAndSave()
                        } else if (e.actionMasked == MotionEvent.ACTION_UP &&
                            SystemClock.uptimeMillis() - downAt < 450
                        ) {
                            v.performClick()
                            onBubbleTap()
                        }
                    }
                }
                return true
            }
        })
    }

    private fun snapBubbleAndSave() {
        val lp = bubbleParams ?: return
        val view = bubbleView ?: return
        val (sw, sh) = screenSize()
        val snapped = BubbleGeometry.snap(
            lp.x, lp.y, lp.width, sw, sh,
            dp(EDGE_MARGIN_DP), dp(TOP_MARGIN_DP), dp(BOTTOM_RESERVED_DP)
        )
        lp.x = snapped.first
        lp.y = snapped.second
        if (view.isAttachedToWindow) wm.updateViewLayout(view, lp)
        AppRepository.updateSettings(this) { it.copy(bubbleX = lp.x, bubbleY = lp.y) }
    }

    /** 설정 슬라이더(크기·투명도)를 실행 중인 버블에 바로 반영한다. */
    private fun applyAppearance() {
        val s = AppRepository.settings.value
        val view = bubbleView ?: return
        val lp = bubbleParams ?: return
        val sizePx = bubbleDiameterPx(s.bubbleSizePct)
        if (sizePx != bubbleSizePx || lp.width != sizePx) {
            bubbleSizePx = sizePx
            lp.width = sizePx
            lp.height = sizePx
            view.background = ringCircleBg(OverlayColors.Green, Color.parseColor("#66FFFFFF"), dp(2))
            (view as? ViewGroup)?.getChildAt(0)?.let { icon ->
                val iconSize = (sizePx * 0.52f).toInt()
                val p = icon.layoutParams
                p.width = iconSize
                p.height = iconSize
                icon.layoutParams = p
            }
            val (sw, sh) = screenSize()
            val snapped = BubbleGeometry.snap(
                lp.x, lp.y, sizePx, sw, sh,
                dp(EDGE_MARGIN_DP), dp(TOP_MARGIN_DP), dp(BOTTOM_RESERVED_DP)
            )
            lp.x = snapped.first
            lp.y = snapped.second
        }
        view.alpha = s.bubbleAlphaPct / 100f
        if (view.isAttachedToWindow) wm.updateViewLayout(view, lp)
    }

    private fun removeBubbleWindow() {
        val view = bubbleView ?: return
        bubbleView = null
        bubbleParams = null
        if (view.isAttachedToWindow) runCatching { wm.removeView(view) }
    }

    private fun onBubbleTap() {
        when (state) {
            CapsuleState.HIDDEN -> openCapsule()
            CapsuleState.LISTENING, CapsuleState.DONE, CapsuleState.EMPTY -> restartListening()
        }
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
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            x = 0
            y = 0
        }
        wm.addView(root, lp)
        capsuleRoot = root
        capsuleParams = lp
        startListeningFresh()
    }

    private fun closeCapsule() {
        stopRecognition(cancel = true)
        removeCapsuleWindow()
        state = CapsuleState.HIDDEN
        recognizerText.reset()
        finalText = ""
    }

    private fun removeCapsuleWindow() {
        val root = capsuleRoot ?: return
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
            setTextColor(OverlayColors.GreenSoft)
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

    private fun pillButton(label: String, bg: Int, fg: Int, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(fg)
            gravity = Gravity.CENTER
            background = roundedBg(bg, dp(17).toFloat())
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
        when (state) {
            CapsuleState.LISTENING -> {
                bottom.visibility = View.GONE
                top.addView(pillButton("완료", OverlayColors.Green, OverlayColors.GreenInk) { onDoneTap() })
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
                bottom.addView(pillButton("다시", OverlayColors.Green, OverlayColors.GreenInk) { restartListening() })
                bottom.addView(closeIconButton { closeCapsule() }, LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                    marginStart = dp(6)
                })
            }
        }
        if (state == CapsuleState.LISTENING) top.visibility = View.VISIBLE
    }

    private fun showListeningUi() {
        waveform?.setActive(true)
        statusView?.text = "듣고 있어요…"
        statusView?.setTextColor(OverlayColors.GreenSoft)
        textView?.text = ""
        shareScroll?.visibility = View.GONE
        updateActionsRow()
    }

    private fun showEmptyState(message: String) {
        state = CapsuleState.EMPTY
        waveform?.setActive(false)
        statusView?.text = message
        statusView?.setTextColor(Color.parseColor("#FCA5A5"))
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
            setColorFilter(OverlayColors.Green)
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
     * 인식 완료(또는 완료 탭): 히스토리 기록 → (설정에 따라) 공유 목록 표시 또는 기본 공유 시트 바로 열기.
     * 자동 복사·복사됨 배지·토스트는 없다. 복사는 사용자가 '클립보드' 칩을 누를 때만 한다.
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

        if (AppRepository.settings.value.autoShareSheet) {
            // 설정 ON: 캡슐을 접고 기본 시스템 공유 시트를 바로 연다(고른 앱은 EXTRA_CHOSEN_COMPONENT 로 추적).
            ShareHelper.shareViaSheet(this, text)
            closeCapsule()
            return
        }

        statusView?.text = ShareRowOps.DONE_STATUS
        statusView?.setTextColor(OverlayColors.GreenSoft)
        textView?.text = text
        rebuildShareRow()
        shareScroll?.visibility = View.VISIBLE
        updateActionsRow()
    }

    private fun vibrateLight() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(VibrationEffect.createOneShot(25, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                v.vibrate(VibrationEffect.createOneShot(25, VibrationEffect.DEFAULT_AMPLITUDE))
            }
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
