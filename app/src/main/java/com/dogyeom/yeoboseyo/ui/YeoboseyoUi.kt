package com.dogyeom.yeoboseyo.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.dogyeom.yeoboseyo.R
import com.dogyeom.yeoboseyo.core.AppSettings
import com.dogyeom.yeoboseyo.core.AppTarget
import com.dogyeom.yeoboseyo.core.AutoInputOps
import com.dogyeom.yeoboseyo.core.ColorHistoryOps
import com.dogyeom.yeoboseyo.core.ColorMath
import com.dogyeom.yeoboseyo.core.ColorPickerOps
import com.dogyeom.yeoboseyo.core.HistoryEntry
import com.dogyeom.yeoboseyo.core.Hsv
import com.dogyeom.yeoboseyo.core.MruOps
import com.dogyeom.yeoboseyo.core.ShareChip
import com.dogyeom.yeoboseyo.core.ShareRowOps
import com.dogyeom.yeoboseyo.core.ShareUiMode
import com.dogyeom.yeoboseyo.core.YeoboseyoPalette
import com.dogyeom.yeoboseyo.data.AppRepository
import com.dogyeom.yeoboseyo.overlay.AppInfoLoader
import com.dogyeom.yeoboseyo.overlay.FloatingBubbleService
import com.dogyeom.yeoboseyo.overlay.ShareHelper
import com.dogyeom.yeoboseyo.overlay.YeoboseyoAccessibilityService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class PermKind { OVERLAY, MIC, NOTIF }

@Composable
fun YeoboseyoScreen(
    tick: Int,
    settingsRequest: Int = 0,
    onToggleBubble: (Boolean) -> Unit,
    onPermissionClick: (PermKind) -> Unit
) {
    val context = LocalContext.current
    val accent = LocalYeoAccent.current
    val settings = AppRepository.settings.value
    val recent = AppRepository.recent.value
    val history = AppRepository.history.value

    val overlayGranted = remember(tick) { Settings.canDrawOverlays(context) }
    val micGranted = remember(tick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    val notifGranted = remember(tick) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
    val running = remember(tick) { FloatingBubbleService.isRunning }
    val bubbleOn = running || settings.bubbleEnabled
    // v1.5.4: 접근성 서비스 허용 상태 — 설정 화면에서 돌아오면 tick 이 올라가 다시 읽는다
    val accessibilityOn = remember(tick) {
        YeoboseyoAccessibilityService.isEnabledInSettings(context) || YeoboseyoAccessibilityService.isActive()
    }

    var tab by remember { mutableIntStateOf(0) }
    var showClearDialog by remember { mutableStateOf(false) }
    var shareEntry by remember { mutableStateOf<HistoryEntry?>(null) }
    var showColorPicker by remember { mutableStateOf(false) }

    // v1.2.0: 버블 5초 꾹 누르기로 이 화면이 불리면(settingsRequest 증가) 설정 탭(tab 0)으로 전환하고
    // 열려 있던 모달은 닫는다.
    LaunchedEffect(settingsRequest) {
        if (settingsRequest > 0) {
            showColorPicker = false
            showClearDialog = false
            shareEntry = null
            tab = 0
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(YeoColors.Bg)
    ) {
        // ── 본문: Activity 창의 safeDrawing(상태바·내비게이션 바·컷아웃·키보드) 안에 놓인다 ──
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(YeoColors.Bg)
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            // ── 헤더 ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(accent.base),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_brand_symbol),
                        contentDescription = null,
                        tint = accent.onBase,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = "여보세요",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = YeoColors.TextMain
                    )
                    Text(
                        text = "플로팅 음성 인식 · 말하면 복사·공유",
                        fontSize = 12.sp,
                        color = YeoColors.TextDim
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                // ── 플로팅 버튼 ON/OFF (위치 유지 — v1.2.0 변경 금지) ──
                SectionCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "플로팅 버튼",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = YeoColors.TextMain
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (bubbleOn) "켜짐 · 어느 화면에서나 포인트 색 버블을 누르세요"
                                else "다른 앱 위에 뜨는 마이크 버블",
                                fontSize = 12.sp,
                                color = if (bubbleOn) accent.ink else YeoColors.TextDim
                            )
                        }
                        Switch(
                            checked = bubbleOn,
                            onCheckedChange = onToggleBubble,
                            colors = accentSwitchColors()
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // ── 권한 상태 배지 3종 ──
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PermissionChip(
                        label = "화면 위 표시",
                        granted = overlayGranted,
                        modifier = Modifier.weight(1f)
                    ) { onPermissionClick(PermKind.OVERLAY) }
                    PermissionChip(
                        label = "마이크",
                        granted = micGranted,
                        modifier = Modifier.weight(1f)
                    ) { onPermissionClick(PermKind.MIC) }
                    PermissionChip(
                        label = "알림",
                        granted = notifGranted,
                        modifier = Modifier.weight(1f)
                    ) { onPermissionClick(PermKind.NOTIF) }
                }

                Spacer(Modifier.height(14.dp))

                // ── 탭 ──
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(YeoColors.TabTrack)
                        .padding(4.dp)
                ) {
                    SegmentTab(
                        label = "설정",
                        selected = tab == 0,
                        modifier = Modifier.weight(1f)
                    ) { tab = 0 }
                    SegmentTab(
                        label = if (history.isEmpty()) "히스토리" else "히스토리 ${history.size}",
                        selected = tab == 1,
                        modifier = Modifier.weight(1f)
                    ) { tab = 1 }
                }

                Spacer(Modifier.height(12.dp))

                if (tab == 0) {
                    SettingsTab(
                        settings = settings,
                        recent = recent,
                        accessibilityOn = accessibilityOn,
                        onOpenColorPicker = { showColorPicker = true },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                } else {
                    HistoryTab(
                        history = history,
                        recent = recent,
                        recentCount = settings.recentCount,
                        onClearAll = { showClearDialog = true },
                        onCopy = { entry ->
                            val ok = ShareHelper.copyToClipboard(context, entry.text)
                            Toast.makeText(
                                context,
                                if (ok) "클립보드에 복사했어요" else "복사하지 못했어요",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onShare = { entry -> shareEntry = entry },
                        onDelete = { entry -> AppRepository.deleteHistory(context, entry.id) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
            }
        }

        // ── 인앱 모달 (Activity 루트 Box 위 · safeDrawing 안) ──────────────
        // v1.2.0: 별도 Dialog 창은 삼성 One UI(3버튼 내비게이션 바)에서 WindowInsets.safeDrawing 이
        // 0 으로 전달돼 버튼이 내비게이션 바와 겹칠 수 있었다. 창을 띄우지 않고 이 Box 위에 그려
        // Activity 창의 safeDrawing 안전 영역을 OS 버전과 무관하게 그대로 쓴다.
        if (showColorPicker) {
            ColorPickerModal(
                initialHex = settings.accentColorHex,
                recentColors = settings.recentColorHexes,
                onDismiss = { showColorPicker = false },
                onConfirm = { candidate ->
                    // 완료: 후보를 정규화해 테마 색으로 즉시 반영하고 최근 색 1순위로 올린다
                    ColorPickerOps.confirm(candidate, settings.recentColorHexes)?.let { confirmed ->
                        AppRepository.updateSettings(context) { s ->
                            s.copy(accentColorHex = confirmed.hex, recentColorHexes = confirmed.recentColors)
                        }
                    }
                    showColorPicker = false
                }
            )
        }

        if (showClearDialog) {
            ClearHistoryModal(
                onDismiss = { showClearDialog = false },
                onConfirm = {
                    AppRepository.clearHistory(context)
                    showClearDialog = false
                }
            )
        }

        val pendingShare = shareEntry
        if (pendingShare != null) {
            ShareTargetModal(
                text = pendingShare.text,
                recent = recent,
                recentCount = settings.recentCount,
                onDismiss = { shareEntry = null }
            )
        }
    }
}

@Composable
private fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    Card(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, YeoColors.Outline, shape),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = YeoColors.Surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        content = { content() }
    )
}

@Composable
private fun accentSwitchColors(): SwitchColors {
    val accent = LocalYeoAccent.current
    return SwitchDefaults.colors(
        checkedThumbColor = Color.White,
        checkedTrackColor = accent.base,
        checkedBorderColor = accent.base,
        uncheckedThumbColor = Color.White,
        uncheckedTrackColor = YeoColors.SwitchOff,
        uncheckedBorderColor = YeoColors.SwitchOff
    )
}

@Composable
private fun accentSliderColors(): SliderColors {
    val accent = LocalYeoAccent.current
    return SliderDefaults.colors(
        thumbColor = accent.base,
        activeTrackColor = accent.base,
        inactiveTrackColor = YeoColors.SliderOff,
        activeTickColor = Color.Transparent,
        inactiveTickColor = Color.Transparent
    )
}

@Composable
private fun PermissionChip(
    label: String,
    granted: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val accent = LocalYeoAccent.current
    val bg = if (granted) accent.soft else YeoColors.AmberSoft
    val fg = if (granted) accent.ink else YeoColors.Amber
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp, horizontal = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.Check else Icons.Rounded.Warning,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Clip
        )
    }
}

@Composable
private fun SegmentTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val accent = LocalYeoAccent.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) Color.White else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) accent.ink else YeoColors.TextDim
        )
    }
}

@Composable
private fun SettingsTab(
    settings: AppSettings,
    recent: List<AppTarget>,
    accessibilityOn: Boolean,
    onOpenColorPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accent = LocalYeoAccent.current
    // v1.4.0: 거미줄 먹잇감 미니게임 최고 기록 — 설정 탭 스위치 카드 아래에 작게 보여 준다
    val spiderHighScore = AppRepository.spiderHighScore.value

    Column(
        modifier = modifier.verticalScroll(rememberScrollState())
    ) {
        // ── 테마 컬러 (50색 표준 + 사용자 지정 컬러 피커) ──
        SectionCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenColorPicker() }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accent.base)
                        .border(2.dp, Color.White, CircleShape)
                        .border(1.dp, YeoColors.Outline, CircleShape)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "테마 컬러",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = YeoColors.TextMain
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        YeoboseyoPalette.labelFor(settings.accentColorHex),
                        fontSize = 12.sp,
                        color = YeoColors.TextDim
                    )
                }
                Text(
                    "변경",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent.ink
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // ── 공유 UI 방식 ──
        SectionCard {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("공유 UI 방식", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = YeoColors.TextMain)
                Spacer(Modifier.height(3.dp))
                Text(
                    if (settings.shareUiMode == ShareUiMode.DIAL)
                        "말이 끝나면 엄지 반경 안의 부채꼴 다이얼이 펼쳐져요 · 버블 길게 누르기로 대상 먼저 고르기"
                    else "말이 끝나면 화면 아래 캡슐에 공유 칩 줄이 펼쳐져요",
                    fontSize = 12.sp,
                    color = YeoColors.TextDim,
                    lineHeight = 17.sp
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(YeoColors.TabTrack)
                        .padding(3.dp)
                ) {
                    SegmentTab(
                        label = ShareUiMode.DIAL.label + " (기본)",
                        selected = settings.shareUiMode == ShareUiMode.DIAL,
                        modifier = Modifier.weight(1f)
                    ) {
                        AppRepository.updateSettings(context) { it.copy(shareUiMode = ShareUiMode.DIAL) }
                    }
                    SegmentTab(
                        label = ShareUiMode.CAPSULE.label,
                        selected = settings.shareUiMode == ShareUiMode.CAPSULE,
                        modifier = Modifier.weight(1f)
                    ) {
                        AppRepository.updateSettings(context) { it.copy(shareUiMode = ShareUiMode.CAPSULE) }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // ── v1.5.4: 선택된 입력창에 바로 넣기 (접근성 서비스 · ON/OFF 토글) ──
        SectionCard {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                AutoInputOps.SETTING_TITLE,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = YeoColors.TextMain
                            )
                            Spacer(Modifier.width(6.dp))
                            // 현재 상태 배지 — 허용됨(테마 포인트) / 권한 필요(앰버)
                            Text(
                                if (accessibilityOn) AutoInputOps.STATUS_GRANTED else AutoInputOps.STATUS_NEEDED,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (accessibilityOn) accent.ink else YeoColors.Amber,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (accessibilityOn) accent.soft else YeoColors.AmberSoft)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            AutoInputOps.SETTING_GUIDE,
                            fontSize = 12.sp,
                            color = YeoColors.TextDim,
                            lineHeight = 17.sp
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = settings.autoPasteFocusedInput,
                        onCheckedChange = { on ->
                            AppRepository.updateSettings(context) { it.copy(autoPasteFocusedInput = on) }
                            // 켜는데 권한이 아직 꺼져 있으면 접근성 설정 화면을 바로 열어 준다
                            if (on && !accessibilityOn) {
                                YeoboseyoAccessibilityService.openAccessibilitySettings(context)
                            }
                        },
                        colors = accentSwitchColors()
                    )
                }
                if (!accessibilityOn) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        AutoInputOps.PERMISSION_BUTTON_LABEL,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent.onBase,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(accent.base)
                            .clickable { YeoboseyoAccessibilityService.openAccessibilitySettings(context) }
                            .padding(vertical = 11.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // ── v1.2.0: 버블 5초 꾹 누르기 → 설정 화면 열기 ──
        SectionCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("다이얼 중심 버블 탭으로 설정 열기 · 버블 5초 꾹 눌러 설정 열기", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = YeoColors.TextMain)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "다이얼이 열린 상태에서 가운데 버블을 한 번 더 누르면 앱 설정이 바로 열려요\n버블을 떼지 않고 5초 누르면 앱 설정이 열려요",
                        fontSize = 12.sp,
                        color = YeoColors.TextDim,
                        lineHeight = 17.sp
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = settings.longPressSettingsEnabled,
                    onCheckedChange = { on ->
                        AppRepository.updateSettings(context) { it.copy(longPressSettingsEnabled = on) }
                    },
                    colors = accentSwitchColors()
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // ── v1.3.0: 드래그 거미 웹 변신 (+ v1.4.0 최고 기록 + v1.5.0 타란툴라 스킨·혼자 산책 모드) ──
        SectionCard {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("드래그 거미 웹 변신", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = YeoColors.TextMain)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            // v1.5.4: 별도 스킨 선택 없이 테마 컬러 하나로 하이브리드 타란툴라가 실시간 변한다
                            "버블을 끌면 테마 컬러로 물든 타란툴라로 변신해 거미줄을 타고 이동해요",
                            fontSize = 12.sp,
                            color = YeoColors.TextDim,
                            lineHeight = 17.sp
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = settings.spiderDragEnabled,
                        onCheckedChange = { on ->
                            AppRepository.updateSettings(context) { it.copy(spiderDragEnabled = on) }
                        },
                        colors = accentSwitchColors()
                    )
                }
                Spacer(Modifier.height(12.dp))
                // ── v1.5.0: 혼자 산책 모드(멍때리기 펫) — 기본 OFF ──
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("혼자 산책 모드 (멍때리기)", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = YeoColors.TextMain)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "켜 두면 가만히 있을 때 타란툴라가 거미줄 위를 혼자 슬슬 기어다니며 먹잇감을 쫓아가요",
                            fontSize = 12.sp,
                            color = YeoColors.TextDim,
                            lineHeight = 17.sp
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = settings.spiderIdleRoamEnabled,
                        onCheckedChange = { on ->
                            AppRepository.updateSettings(context) { it.copy(spiderIdleRoamEnabled = on) }
                        },
                        colors = accentSwitchColors()
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "최고 기록: ${spiderHighScore}점",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent.ink
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // ── 플로팅 버튼 모양 ──
        SectionCard {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("플로팅 버튼 모양", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = YeoColors.TextMain)
                Spacer(Modifier.height(8.dp))
                SliderRow(
                    label = "크기",
                    valueLabel = "${settings.bubbleSizePct}%",
                    value = settings.bubbleSizePct.toFloat(),
                    range = AppSettings.MIN_SIZE_PCT.toFloat()..AppSettings.MAX_SIZE_PCT.toFloat(),
                    steps = AppSettings.MAX_SIZE_PCT - AppSettings.MIN_SIZE_PCT - 1,
                    onChange = { v ->
                        AppRepository.updateSettings(context) { it.copy(bubbleSizePct = v.roundToInt()) }
                    }
                )
                Spacer(Modifier.height(6.dp))
                SliderRow(
                    label = "투명도",
                    valueLabel = "${settings.bubbleAlphaPct}%",
                    value = settings.bubbleAlphaPct.toFloat(),
                    range = AppSettings.MIN_ALPHA_PCT.toFloat()..AppSettings.MAX_ALPHA_PCT.toFloat(),
                    steps = AppSettings.MAX_ALPHA_PCT - AppSettings.MIN_ALPHA_PCT - 1,
                    onChange = { v ->
                        AppRepository.updateSettings(context) { it.copy(bubbleAlphaPct = v.roundToInt()) }
                    }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // ── 최근 공유한 앱(자동 기억) ──
        SectionCard {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "최근 공유한 앱",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = YeoColors.TextMain,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${settings.recentCount}개 표시",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent.ink
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "공유 시트('기타')에서 앱을 고르면 최근 순서로 여기에 자동으로 쌓여요. 직접 등록할 필요 없어요.\n" +
                        "다이얼·공유 목록 맨 위의 '${ShareRowOps.CLIPBOARD_LABEL}'는 항상 고정이고 이 개수에 포함되지 않아요.",
                    fontSize = 12.sp,
                    color = YeoColors.TextDim,
                    lineHeight = 17.sp
                )
                Slider(
                    value = settings.recentCount.toFloat(),
                    onValueChange = { v ->
                        AppRepository.updateSettings(context) { it.copy(recentCount = v.roundToInt()) }
                    },
                    valueRange = MruOps.MIN_LIMIT.toFloat()..MruOps.MAX_LIMIT.toFloat(),
                    steps = MruOps.MAX_LIMIT - MruOps.MIN_LIMIT - 1,
                    colors = accentSliderColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("1개", fontSize = 11.sp, color = YeoColors.TextFaint)
                    Text("10개", fontSize = 11.sp, color = YeoColors.TextFaint)
                }

                Spacer(Modifier.height(10.dp))

                if (recent.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(YeoColors.SurfaceAlt)
                            .padding(vertical = 18.dp, horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "아직 기억된 앱이 없어요\n다이얼·캡슐의 '기타'로 공유해 보세요",
                            fontSize = 12.sp,
                            color = YeoColors.TextDim,
                            lineHeight = 18.sp
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        recent.forEachIndexed { index, target ->
                            val shown = index < settings.recentCount
                            RecentAppRow(target = target, rank = index + 1, shown = shown)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = {
                            AppRepository.resetRecent(context)
                            Toast.makeText(context, "최근 공유 앱 목록을 초기화했어요", Toast.LENGTH_SHORT).show()
                        }) {
                            Text("목록 초기화", fontSize = 13.sp, color = YeoColors.TextDim, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // ── 텍스트 히스토리 자동 기록 ──
        SectionCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("텍스트 히스토리 자동 기록", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = YeoColors.TextMain)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "변환된 글자만 기기에 저장돼요. 음성 파일(오디오)은 저장하지 않아요.",
                        fontSize = 12.sp,
                        color = YeoColors.TextDim,
                        lineHeight = 17.sp
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = settings.historyEnabled,
                    onCheckedChange = { on ->
                        AppRepository.updateSettings(context) { it.copy(historyEnabled = on) }
                    },
                    colors = accentSwitchColors()
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // ── 인식 끝나면 기본 공유 시트 바로 열기 ──
        SectionCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("인식 끝나면 기본 공유 시트 바로 열기", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = YeoColors.TextMain)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "카카오톡·Teams 최근 채팅방 바로 공유",
                        fontSize = 12.sp,
                        color = YeoColors.TextDim,
                        lineHeight = 17.sp
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = settings.autoShareSheet,
                    onCheckedChange = { on ->
                        AppRepository.updateSettings(context) { it.copy(autoShareSheet = on) }
                    },
                    colors = accentSwitchColors()
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // ── 사용법 ──
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(accent.soft)
                .padding(16.dp)
        ) {
            Column {
                Text("이렇게 써요", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = accent.ink)
                Spacer(Modifier.height(6.dp))
                Text(
                    "1. 다른 화면에서 마이크 버블을 한 번 누르고 말하세요 — 1탭: 말하고 고르기\n" +
                        "2. 말이 끝나면 엄지 반경 안의 부채꼴 다이얼이 펼쳐져요. 아이콘을 톡 누르거나 엄지로 밀었다 떼면 바로 복사·전송 (손가락이 닿은 항목 이름은 다이얼 위쪽 이름 배지로 보여요)\n" +
                        "3. 버블을 길게 누르면 다이얼이 먼저 떠요 — 길게 누르기: 고르고 바로 말하기(고른 곳으로 끝나자마자 전송)\n" +
                        "4. '${ShareRowOps.CLIPBOARD_LABEL}'는 복사, 최근 앱은 바로 전송, '${ShareRowOps.OTHERS_LABEL}'는 공유 시트를 열어요\n" +
                        "5. 공유 UI 방식을 '${ShareUiMode.CAPSULE.label}'로 바꾸면 말이 끝난 뒤 화면 아래 칩 줄에서 골라요\n" +
                        "6. 버블은 화면 가장자리에 쫀득하게 붙어 있어요 — 끌어당기면 테마 컬러로 물든 타란툴라로 변신해 도킹했던 벽에서 거미줄이 퍼지고 점점 진해지며, 놓으면 가까운(또는 던진 쪽) 벽으로 찰랑이며 붙어 물방울로 돌아와요 · 테마 컬러는 위 '테마 컬러'에서 언제든 바꿔요 (거미 변신은 위 '드래그 거미 웹 변신'에서 끌 수 있어요)\n" +
                        "7. '듣고 있어요…' 중 버블을 한 번 더 누르면 인식을 마치고 다이얼이 바로 열려요 · 다이얼이 열린 상태에서 가운데 버블을 한 번 더 누르면 이 설정 화면이 바로 열려요 (버블을 떼지 않고 5초 동안 꾹 눌러도 열려요 · 위 토글에서 끌 수 있어요)\n" +
                        "8. 위 '${AutoInputOps.SETTING_TITLE}'을 켜고 접근성을 허용하면, 카톡·문자·검색창에 커서를 둔 채 말했을 때 받아쓴 글이 다이얼 없이 그 입력창에 바로 쏙 들어가요 (입력창이 없으면 다이얼로 열려요)",
                    fontSize = 12.sp,
                    color = accent.ink,
                    lineHeight = 19.sp
                )
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

// ─────────────────────────────────────────────────────────────
// One UI 스타일 2탭 컬러 피커 (표준 50색 / 사용자 지정 2D 스펙트럼 + 밝기)
// ─────────────────────────────────────────────────────────────

private fun hexArgb(hex: String): Int =
    ColorMath.hexToArgb(hex) ?: ColorMath.hexToArgb(YeoboseyoPalette.DEFAULT_HEX)!!

@Composable
private fun ColorPickerModal(
    initialHex: String,
    recentColors: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val accent = LocalYeoAccent.current
    val startHex = remember(initialHex) { ColorMath.normalizeHex(initialHex) ?: YeoboseyoPalette.DEFAULT_HEX }

    var tab by remember { mutableIntStateOf(0) } // 0 = 표준, 1 = 사용자 지정
    val startRgb = remember(startHex) { ColorMath.hexToRgb(startHex)!! }
    var candidate by remember { mutableStateOf(startHex) }
    var hsv by remember { mutableStateOf(ColorMath.hexToHsv(startHex)) }
    var hexInput by remember { mutableStateOf(startHex) }
    var rInput by remember { mutableStateOf(startRgb.r.toString()) }
    var gInput by remember { mutableStateOf(startRgb.g.toString()) }
    var bInput by remember { mutableStateOf(startRgb.b.toString()) }
    val recent = remember(recentColors) { ColorHistoryOps.sanitize(recentColors) }

    fun refreshRgbTexts(hex: String) {
        val rgb = ColorMath.hexToRgb(hex) ?: return
        rInput = rgb.r.toString()
        gInput = rgb.g.toString()
        bInput = rgb.b.toString()
    }

    fun applyHex(hex: String, syncHexField: Boolean = true) {
        val n = ColorMath.normalizeHex(hex) ?: return
        candidate = n
        hsv = ColorMath.hexToHsv(n)
        if (syncHexField) hexInput = n
        refreshRgbTexts(n)
    }

    fun applyHsv(newHsv: Hsv) {
        val h = ((newHsv.h % 360f) + 360f) % 360f
        val s = newHsv.s.coerceIn(0f, 1f)
        val v = newHsv.v.coerceIn(0f, 1f)
        hsv = Hsv(h, s, v)
        val rgb = ColorMath.hsvToRgb(h, s, v)
        val hex = ColorMath.rgbToHex(rgb.r, rgb.g, rgb.b)
        candidate = hex
        hexInput = hex
        rInput = rgb.r.toString()
        gInput = rgb.g.toString()
        bInput = rgb.b.toString()
    }

    /** 직접 편집한 R·G·B 가 모두 0~255 이면 색을 갱신한다(편집 중인 입력칸은 그대로 둔다). */
    fun commitRgbInputs() {
        val commit = ColorPickerOps.rgbCommit(rInput, gInput, bInput) ?: return
        candidate = commit.hex
        hsv = commit.hsv
        hexInput = commit.hex
    }

    // v1.2.0: 별도 Dialog 창을 띄우지 않고 Activity 루트 Box 위에 그리는 인앱 모달.
    //  - 뒤로 가기(BackHandler) · 바깥 스크림 탭 → onDismiss(후보 버리고 닫기)
    //  - 내용은 이 Box 가 준 safeDrawing(상태바·3버튼 내비게이션 바·컷아웃·키보드) 안에만 놓인다.
    InAppModalScaffold(onDismiss = onDismiss) {
        ModalCard(contentPadding = 18.dp) {
            // ── 탭: 표준 / 사용자 지정 ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFFF3F4F6))
                    .padding(4.dp)
            ) {
                PickerTab(label = "표준", selected = tab == 0, modifier = Modifier.weight(1f)) { tab = 0 }
                PickerTab(label = "사용자 지정", selected = tab == 1, modifier = Modifier.weight(1f)) { tab = 1 }
            }

            // ── 가운데 내용(스크롤 가능) ──
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 14.dp)
            ) {
                if (tab == 0) {
                    StandardPaletteGrid(
                        candidate = candidate,
                        onPick = { hex -> applyHex(hex) }
                    )
                } else {
                    CustomColorPane(
                        hsv = hsv,
                        candidate = candidate,
                        onHsvChange = { applyHsv(it) }
                    )
                }
            }

            // ── 공통 하단: 이전|새 색 · HEX · RGB ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .size(width = 52.dp, height = 38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, YeoColors.Outline, RoundedCornerShape(10.dp))
                ) {
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(Color(hexArgb(startHex)))
                    )
                    Box(
                        Modifier
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(Color.White)
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(Color(hexArgb(candidate)))
                    )
                }
                Spacer(Modifier.width(10.dp))
                PickerField(
                    label = "색상 코드",
                    value = hexInput,
                    modifier = Modifier.weight(1f),
                    numeric = false
                ) { raw ->
                    val cleaned = ColorPickerOps.cleanHexDraft(raw)
                    hexInput = cleaned
                    ColorPickerOps.hexFromDraft(cleaned)?.let { n ->
                        if (n != candidate) applyHex(n, syncHexField = false)
                    }
                }
                Spacer(Modifier.width(6.dp))
                PickerField(
                    label = "빨간색",
                    value = rInput,
                    modifier = Modifier.width(42.dp),
                    numeric = true
                ) { raw ->
                    rInput = ColorPickerOps.cleanChannelDraft(raw)
                    commitRgbInputs()
                }
                Spacer(Modifier.width(6.dp))
                PickerField(
                    label = "녹색",
                    value = gInput,
                    modifier = Modifier.width(42.dp),
                    numeric = true
                ) { raw ->
                    gInput = ColorPickerOps.cleanChannelDraft(raw)
                    commitRgbInputs()
                }
                Spacer(Modifier.width(6.dp))
                PickerField(
                    label = "파란색",
                    value = bInput,
                    modifier = Modifier.width(42.dp),
                    numeric = true
                ) { raw ->
                    bInput = ColorPickerOps.cleanChannelDraft(raw)
                    commitRgbInputs()
                }
            }

            // ── 최근에 사용한 색상 ──
            Text(
                "최근에 사용한 색상",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = YeoColors.TextDim,
                modifier = Modifier.padding(top = 12.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (i in 0 until ColorHistoryOps.MAX) {
                    val hex = recent.getOrNull(i)
                    if (hex != null) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(hexArgb(hex)))
                                .border(
                                    if (candidate == hex) 2.5.dp else 1.dp,
                                    if (candidate == hex) accent.base else YeoColors.Outline,
                                    CircleShape
                                )
                                .clickable { applyHex(hex) }
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFF1F3F5))
                                .border(1.dp, YeoColors.Outline, CircleShape)
                        )
                    }
                }
            }

            // ── 취소 | 완료 ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("취소", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = YeoColors.TextMain)
                }
                Box(
                    Modifier
                        .width(1.dp)
                        .height(22.dp)
                        .background(YeoColors.Outline)
                )
                TextButton(
                    onClick = { onConfirm(candidate) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("완료", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = accent.ink)
                }
            }
        }
    }
}

/** 인앱 모달 공통 껍데기 — 스크림(탭하면 닫힘) + safeDrawing 안의 내용 영역. Activity 루트 Box 위에 그린다. */
@Composable
private fun InAppModalScaffold(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    // 뒤로 가기 → 닫기
    BackHandler(onBack = onDismiss)
    // 바깥 스크림 — 탭하면 닫힌다
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x80000000))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
    )
    // 내용 영역 — Activity 창의 safeDrawing(상태바·내비게이션 바·컷아웃·키보드) 안에서 가운데 정렬
    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

/** 인앱 모달 카드 — 흰 라운드 카드. 카드 안의 탭은 아래 스크림으로 넘어가지 않는다. */
@Composable
private fun ModalCard(
    contentPadding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Color.White)
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(horizontal = contentPadding),
        content = content
    )
}

/** 히스토리 '전체 비우기' 확인 — v1.2.0 인앱 모달(예전 AlertDialog). */
@Composable
private fun ClearHistoryModal(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    InAppModalScaffold(onDismiss = onDismiss) {
        ModalCard(contentPadding = 22.dp) {
            Spacer(Modifier.height(22.dp))
            Text(
                "히스토리를 모두 비울까요?",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = YeoColors.TextMain
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "변환된 텍스트 기록이 전부 지워지며 되돌릴 수 없어요.",
                fontSize = 14.sp,
                color = YeoColors.TextDim,
                lineHeight = 20.sp
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("취소", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = YeoColors.TextMain)
                }
                Box(
                    Modifier
                        .width(1.dp)
                        .height(22.dp)
                        .background(YeoColors.Outline)
                )
                TextButton(onClick = onConfirm, modifier = Modifier.weight(1f)) {
                    Text("전체 비우기", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = YeoColors.Red)
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun PickerTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) Color(0xFFE1E4E8) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) YeoColors.TextMain else YeoColors.TextDim
        )
    }
}

@Composable
private fun PickerField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    numeric: Boolean,
    onValueChange: (String) -> Unit
) {
    val accent = LocalYeoAccent.current
    Column(modifier = modifier) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = YeoColors.TextFaint,
            maxLines = 1,
            overflow = TextOverflow.Clip
        )
        Spacer(Modifier.height(2.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = YeoColors.TextMain
            ),
            keyboardOptions = KeyboardOptions(
                keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Ascii,
                imeAction = ImeAction.Done
            ),
            cursorBrush = SolidColor(accent.base),
            modifier = Modifier.fillMaxWidth()
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(YeoColors.Outline)
        )
    }
}

@Composable
private fun StandardPaletteGrid(
    candidate: String,
    onPick: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in 0 until YeoboseyoPalette.SIZE / 5) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (col in 0 until 5) {
                    val c = YeoboseyoPalette.colors[row * 5 + col]
                    PaletteSwatch(
                        color = c,
                        selected = candidate == c.hex,
                        modifier = Modifier.weight(1f)
                    ) { onPick(c.hex) }
                }
            }
        }
    }
}

@Composable
private fun PaletteSwatch(
    color: com.dogyeom.yeoboseyo.core.PaletteColor,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val accent = LocalYeoAccent.current
    val shape = RoundedCornerShape(12.dp)
    val outer = modifier
        .aspectRatio(1.08f)
        .then(
            if (selected) Modifier.border(2.5.dp, accent.base, shape).padding(3.dp)
            else Modifier
        )
        .clip(shape)
        .background(Color(color.argb))
        .clickable(onClick = onClick)
    Box(modifier = outer) {
        Text(
            text = color.number.toString(),
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(color.numberInk),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 5.dp, top = 3.dp)
        )
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .size(17.dp)
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "선택됨",
                    tint = accent.base,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@Composable
private fun CustomColorPane(
    hsv: Hsv,
    candidate: String,
    onHsvChange: (Hsv) -> Unit
) {
    val density = LocalDensity.current
    val pointerPx = with(density) { 26.dp.toPx() }
    var spectrumSize by remember { mutableStateOf(IntSize.Zero) }
    var sliderWidth by remember { mutableIntStateOf(0) }
    // pointerInput 람다는 한 번만 생성되므로 최신 hsv·콜백을 상태로 읽는다
    val currentHsv by rememberUpdatedState(hsv)
    val currentOnChange by rememberUpdatedState(onHsvChange)

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // ── 2D 스펙트럼(가로: 색상 Hue, 세로: 채도 Saturation — 위 연함/아래 진함) ──
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.04f)
                .clip(RoundedCornerShape(14.dp))
                .onSizeChanged { spectrumSize = it }
                .pointerInput(Unit) {
                    detectTapGestures { off ->
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        if (w > 0f && h > 0f) {
                            currentOnChange(
                                Hsv(
                                    h = (off.x / w).coerceIn(0f, 0.9999f) * 360f,
                                    s = (off.y / h).coerceIn(0f, 1f),
                                    v = currentHsv.v
                                )
                            )
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        if (w > 0f && h > 0f) {
                            currentOnChange(
                                Hsv(
                                    h = (change.position.x / w).coerceIn(0f, 0.9999f) * 360f,
                                    s = (change.position.y / h).coerceIn(0f, 1f),
                                    v = currentHsv.v
                                )
                            )
                        }
                    }
                }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val hueStops = (0..12).map { i ->
                    val rgb = ColorMath.hsvToRgb((i * 30f) % 360f, 1f, 1f)
                    Color(ColorMath.rgbToArgb(rgb.r, rgb.g, rgb.b))
                }
                drawRect(
                    brush = Brush.horizontalGradient(colors = hueStops, startX = 0f, endX = w),
                    topLeft = Offset.Zero,
                    size = Size(w, h)
                )
                // 위(채도 0 = 흰색) → 아래(채도 1 = 진한 색)
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White, Color.White.copy(alpha = 0f)),
                        startY = 0f,
                        endY = h
                    ),
                    topLeft = Offset.Zero,
                    size = Size(w, h)
                )
            }
            if (spectrumSize.width > 0 && spectrumSize.height > 0) {
                val px = (hsv.h / 360f * spectrumSize.width)
                val py = (hsv.s * spectrumSize.height)
                Box(
                    modifier = Modifier
                        .offset { IntOffset((px - pointerPx / 2f).roundToInt(), (py - pointerPx / 2f).roundToInt()) }
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(hexArgb(candidate)))
                        .border(2.5.dp, Color.White, CircleShape)
                )
            }
        }

        // ── 밝기(Value) 슬라이더: 검정 → 현재 색 ──
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .onSizeChanged { sliderWidth = it.width }
                    .pointerInput(Unit) {
                        detectTapGestures { off ->
                            if (sliderWidth > 0) {
                                currentOnChange(currentHsv.copy(v = (off.x / sliderWidth).coerceIn(0f, 1f)))
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            if (sliderWidth > 0) {
                                currentOnChange(currentHsv.copy(v = (change.position.x / sliderWidth).coerceIn(0f, 1f)))
                            }
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val trackH = 22.dp.toPx()
                    val cy = h / 2f
                    val top = cy - trackH / 2f
                    val fullRgb = ColorMath.hsvToRgb(hsv.h, hsv.s, 1f)
                    val endColor = Color(ColorMath.rgbToArgb(fullRgb.r, fullRgb.g, fullRgb.b))
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Black, endColor),
                            startX = 0f,
                            endX = w
                        ),
                        topLeft = Offset(0f, top),
                        size = Size(w, trackH),
                        cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                    )
                    val thumbX = (hsv.v.coerceIn(0f, 1f) * w).coerceIn(11.dp.toPx(), (w - 11.dp.toPx()).coerceAtLeast(0f))
                    drawCircle(Color(0x33000000), radius = 12.dp.toPx(), center = Offset(thumbX, cy + 1.dp.toPx()))
                    drawCircle(Color.White, radius = 11.dp.toPx(), center = Offset(thumbX, cy))
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = "${(hsv.v * 100f).roundToInt()}%",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = YeoColors.TextMain,
                modifier = Modifier.width(44.dp)
            )
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit
) {
    val accent = LocalYeoAccent.current
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 14.sp, color = YeoColors.TextMain, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(valueLabel, fontSize = 13.sp, color = accent.ink, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            colors = accentSliderColors(),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun AppIcon(target: AppTarget, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val px = (size.value * 3).toInt().coerceAtLeast(48)
    val bitmap = remember(target.flatten()) {
        val d = AppInfoLoader.load(context, target).icon
        runCatching { d?.toBitmap(px, px)?.asImageBitmap() }.getOrNull()
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(8.dp))
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(8.dp))
                .background(YeoColors.SurfaceAlt),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Apps,
                contentDescription = null,
                tint = YeoColors.TextDim,
                modifier = Modifier.size(size * 0.6f)
            )
        }
    }
}

@Composable
private fun RecentAppRow(target: AppTarget, rank: Int, shown: Boolean) {
    val context = LocalContext.current
    val accent = LocalYeoAccent.current
    val label = remember(target.flatten()) { AppInfoLoader.load(context, target).label }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIcon(target = target, size = 30.dp)
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = if (shown) YeoColors.TextMain else YeoColors.TextFaint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = if (shown) "${rank}순위" else "목록에서 숨김",
            fontSize = 11.sp,
            color = if (shown) accent.ink else YeoColors.TextFaint
        )
    }
}

@Composable
private fun HistoryTab(
    history: List<HistoryEntry>,
    recent: List<AppTarget>,
    recentCount: Int,
    onClearAll: () -> Unit,
    onCopy: (HistoryEntry) -> Unit,
    onShare: (HistoryEntry) -> Unit,
    onDelete: (HistoryEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "최신순 · ${history.size}개",
                fontSize = 12.sp,
                color = YeoColors.TextDim,
                modifier = Modifier.weight(1f)
            )
            if (history.isNotEmpty()) {
                TextButton(onClick = onClearAll) {
                    Text("전체 비우기", fontSize = 13.sp, color = YeoColors.Red, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (history.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 64.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = Color(0xFFCBD5E1),
                    modifier = Modifier.size(44.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text("아직 히스토리가 없어요", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = YeoColors.TextDim)
                Spacer(Modifier.height(4.dp))
                Text("말한 내용이 여기에 최신순으로 쌓여요", fontSize = 12.sp, color = YeoColors.TextFaint)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(history, key = { it.id }) { entry ->
                    HistoryCard(
                        entry = entry,
                        onCopy = { onCopy(entry) },
                        onShare = { onShare(entry) },
                        onDelete = { onDelete(entry) }
                    )
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun HistoryCard(
    entry: HistoryEntry,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    val timeText = remember(entry.timestamp) {
        SimpleDateFormat("M월 d일 (E) a h:mm", Locale.KOREAN).format(Date(entry.timestamp))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(YeoColors.Surface)
            .border(1.dp, YeoColors.Outline, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = entry.text,
            fontSize = 15.sp,
            color = YeoColors.TextMain,
            lineHeight = 21.sp,
            maxLines = 5,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(6.dp))
        Text(timeText, fontSize = 11.sp, color = YeoColors.TextFaint)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            HistoryAction(Icons.Rounded.ContentCopy, "복사", onCopy)
            Spacer(Modifier.width(8.dp))
            HistoryAction(Icons.Rounded.Share, "공유", onShare)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "삭제",
                    tint = YeoColors.TextFaint,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun HistoryAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    val accent = LocalYeoAccent.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(YeoColors.SurfaceAlt)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = accent.ink, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = accent.ink)
    }
}

@Composable
private fun ShareTargetModal(
    text: String,
    recent: List<AppTarget>,
    recentCount: Int,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val accent = LocalYeoAccent.current
    // 캡슐 공유 줄·다이얼과 같은 순서: 클립보드(고정 첫 번째) → 최근 앱 → 기타(공유 시트)
    val chips = ShareRowOps.chips(recent, recentCount)
    val hasApps = chips.any { it is ShareChip.App }
    // v1.2.0: AlertDialog(별도 창) 대신 인앱 모달 — 3버튼 내비게이션 바·키보드 위 안전 영역을 Activity 창의 safeDrawing 으로 보장
    InAppModalScaffold(onDismiss = onDismiss) {
        ModalCard(contentPadding = 20.dp) {
            Spacer(Modifier.height(20.dp))
            Text("어디로 보낼까요?", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = YeoColors.TextMain)
            Spacer(Modifier.height(6.dp))
            // 최근 앱을 10개까지 보여 주면 목록이 길어지므로, 남는 높이 안에서 스크롤되게 한다(닫기 버튼은 항상 보임).
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            ) {
                chips.forEach { chip ->
                    when (chip) {
                        ShareChip.Clipboard -> ShareDialogRow(
                            label = ShareRowOps.CLIPBOARD_LABEL,
                            bold = true,
                            icon = {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(accent.soft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = accent.ink, modifier = Modifier.size(15.dp))
                                }
                            },
                            onClick = {
                                val ok = ShareHelper.copyToClipboard(context, text)
                                if (!ok) Toast.makeText(context, "복사하지 못했어요", Toast.LENGTH_SHORT).show()
                                onDismiss()
                            }
                        )
                        is ShareChip.App -> {
                            val target = chip.target
                            val label = remember(target.flatten()) { AppInfoLoader.load(context, target).label }
                            ShareDialogRow(
                                label = label,
                                icon = { AppIcon(target = target, size = 28.dp) },
                                onClick = {
                                    ShareHelper.shareToTarget(context, target, text)
                                    onDismiss()
                                }
                            )
                        }
                        ShareChip.Others -> ShareDialogRow(
                            label = "${ShareRowOps.OTHERS_LABEL} · 공유 시트",
                            bold = true,
                            icon = {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(YeoColors.SurfaceAlt),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, tint = YeoColors.TextDim, modifier = Modifier.size(15.dp))
                                }
                            },
                            onClick = {
                                ShareHelper.shareViaSheet(context, text)
                                onDismiss()
                            }
                        )
                    }
                    if (chip == ShareChip.Clipboard && !hasApps) {
                        Text(
                            "최근 공유한 앱이 아직 없어요. '${ShareRowOps.OTHERS_LABEL}'로 공유 시트에서 앱을 고르면 다음부터 여기 1순위로 떠요.",
                            fontSize = 12.sp,
                            color = YeoColors.TextDim,
                            lineHeight = 17.sp
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text("닫기", fontSize = 15.sp, color = YeoColors.TextDim)
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun ShareDialogRow(
    label: String,
    bold: Boolean = false,
    icon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        Spacer(Modifier.width(10.dp))
        Text(
            label,
            fontSize = 14.sp,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            color = YeoColors.TextMain,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
