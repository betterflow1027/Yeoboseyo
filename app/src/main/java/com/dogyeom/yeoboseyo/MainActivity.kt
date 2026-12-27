package com.dogyeom.yeoboseyo

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.dogyeom.yeoboseyo.data.AppRepository
import com.dogyeom.yeoboseyo.overlay.FloatingBubbleService
import com.dogyeom.yeoboseyo.ui.PermKind
import com.dogyeom.yeoboseyo.ui.YeoboseyoScreen
import com.dogyeom.yeoboseyo.ui.YeoboseyoTheme

/**
 * 메인 화면. 플로팅 버튼 ON/OFF(권한 3종 확인 후 서비스 시작), 설정(크기·투명도·최근 앱 개수·히스토리 토글),
 * 히스토리(최신순, 복사·공유·삭제·전체 비우기)를 제공한다.
 */
class MainActivity : ComponentActivity() {

    companion object {
        /** v1.2.0: 버블 5초 꾹 누르기로 열면 설정 탭(tab 0)으로 이동한다. */
        const val EXTRA_OPEN_SETTINGS = "com.dogyeom.yeoboseyo.extra.OPEN_SETTINGS"
    }

    private var tick by mutableIntStateOf(0)
    /** 설정 탭으로 이동 요청 횟수 — 늘어날 때마다 화면이 tab 0 으로 전환한다. */
    private var settingsRequest by mutableIntStateOf(0)
    private var pendingEnable = false
    private var askedOverlay = false
    private var askedMic = false
    private var askedNotif = false

    /** 런타임 권한 다이얼로그의 응답을 기다리는 중(다이얼로그가 onResume 을 거쳐도 중복 판정하지 않는다). */
    private var awaitingPermissionResult = false

    private val micLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        awaitingPermissionResult = false
        refreshTick()
        advanceEnable()
    }
    private val notifLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        awaitingPermissionResult = false
        if (!hasNotifPermission()) {
            Toast.makeText(this, "알림 권한이 없으면 상시 알림이 보이지 않아요", Toast.LENGTH_SHORT).show()
        }
        refreshTick()
        advanceEnable()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppRepository.init(this)
        if (savedInstanceState == null) consumeOpenSettings(intent)
        setContent {
            val accentHex = AppRepository.settings.value.accentColorHex
            val request = settingsRequest
            YeoboseyoTheme(accentHex = accentHex) {
                YeoboseyoScreen(
                    tick = tick,
                    settingsRequest = request,
                    onToggleBubble = { wantOn -> onToggleBubble(wantOn) },
                    onPermissionClick = { kind -> onPermissionClick(kind) }
                )
            }
        }
    }

    /** singleTop + CLEAR_TOP: 이미 열려 있던 화면이 다시 오면 설정 탭으로 전환한다. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeOpenSettings(intent)
    }

    private fun consumeOpenSettings(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_SETTINGS, false) == true) {
            settingsRequest += 1
            // 같은 인텐트가 재생성·재전달될 때 또 전환하지 않도록 지운다
            intent.removeExtra(EXTRA_OPEN_SETTINGS)
        }
    }

    override fun onResume() {
        super.onResume()
        refreshTick()
        AppRepository.refresh(this)
        if (pendingEnable && !awaitingPermissionResult) advanceEnable()
    }

    private fun refreshTick() {
        tick += 1
    }

    // ── 권한 확인 ───────────────────────────────────────────

    private fun hasOverlay(): Boolean = Settings.canDrawOverlays(this)

    private fun hasMic(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun hasNotifPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun allGranted(): Boolean = hasOverlay() && hasMic() && hasNotifPermission()

    private fun openOverlaySettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(intent) }
            .onFailure { openAppDetailsSettings() }
    }

    private fun openAppDetailsSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(intent) }
    }

    private fun openNotificationSettings() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(intent) }.onFailure { openAppDetailsSettings() }
    }

    private fun onPermissionClick(kind: PermKind) {
        when (kind) {
            PermKind.OVERLAY -> {
                if (hasOverlay()) openAppDetailsSettings() else openOverlaySettings()
            }
            PermKind.MIC -> {
                if (hasMic()) {
                    openAppDetailsSettings()
                } else {
                    awaitingPermissionResult = true
                    micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
            PermKind.NOTIF -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission()) {
                    awaitingPermissionResult = true
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    openNotificationSettings()
                }
            }
        }
    }

    // ── 플로팅 버튼 ON/OFF ──────────────────────────────────

    private fun onToggleBubble(wantOn: Boolean) {
        if (wantOn) {
            pendingEnable = true
            askedOverlay = false
            askedMic = false
            askedNotif = false
            advanceEnable()
        } else {
            pendingEnable = false
            stopFloating()
        }
    }

    /** 부족한 권한을 하나씩 요청하고, 모두 허용되면 서비스를 시작한다. */
    private fun advanceEnable() {
        if (!pendingEnable) return
        if (allGranted()) {
            pendingEnable = false
            startFloating()
            return
        }
        if (!hasOverlay()) {
            if (!askedOverlay) {
                askedOverlay = true
                openOverlaySettings()
                return
            }
            abortEnable("'다른 앱 위에 표시' 권한을 허용해야 플로팅 버튼을 켤 수 있어요")
            return
        }
        if (!hasMic()) {
            if (!askedMic) {
                askedMic = true
                awaitingPermissionResult = true
                micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                return
            }
            abortEnable("마이크 권한을 허용해야 플로팅 버튼을 켤 수 있어요")
            return
        }
        if (!hasNotifPermission()) {
            if (!askedNotif) {
                askedNotif = true
                awaitingPermissionResult = true
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
            // 알림 권한은 거부해도 서비스 자체는 동작하므로 켜진 상태로 진행한다.
            pendingEnable = false
            startFloating()
            return
        }
        pendingEnable = false
        startFloating()
    }

    private fun abortEnable(message: String) {
        pendingEnable = false
        AppRepository.updateSettings(this) { it.copy(bubbleEnabled = false) }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        refreshTick()
    }

    private fun startFloating() {
        AppRepository.updateSettings(this) { it.copy(bubbleEnabled = true) }
        val intent = Intent(this, FloatingBubbleService::class.java)
            .setAction(FloatingBubbleService.ACTION_START)
        runCatching { ContextCompat.startForegroundService(this, intent) }
            .onFailure {
                AppRepository.updateSettings(this) { s -> s.copy(bubbleEnabled = false) }
                Toast.makeText(this, "플로팅 버튼을 시작하지 못했어요", Toast.LENGTH_SHORT).show()
            }
        refreshTick()
    }

    private fun stopFloating() {
        AppRepository.updateSettings(this) { it.copy(bubbleEnabled = false) }
        stopService(Intent(this, FloatingBubbleService::class.java))
        refreshTick()
    }
}
