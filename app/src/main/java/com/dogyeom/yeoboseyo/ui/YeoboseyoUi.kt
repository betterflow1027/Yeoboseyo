package com.dogyeom.yeoboseyo.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.dogyeom.yeoboseyo.R
import com.dogyeom.yeoboseyo.core.AppSettings
import com.dogyeom.yeoboseyo.core.AppTarget
import com.dogyeom.yeoboseyo.core.HistoryEntry
import com.dogyeom.yeoboseyo.core.MruOps
import com.dogyeom.yeoboseyo.core.ShareChip
import com.dogyeom.yeoboseyo.core.ShareRowOps
import com.dogyeom.yeoboseyo.data.AppRepository
import com.dogyeom.yeoboseyo.overlay.AppInfoLoader
import com.dogyeom.yeoboseyo.overlay.FloatingBubbleService
import com.dogyeom.yeoboseyo.overlay.ShareHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class PermKind { OVERLAY, MIC, NOTIF }

@Composable
fun YeoboseyoScreen(
    tick: Int,
    onToggleBubble: (Boolean) -> Unit,
    onPermissionClick: (PermKind) -> Unit
) {
    val context = LocalContext.current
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

    var tab by remember { mutableIntStateOf(0) }
    var showClearDialog by remember { mutableStateOf(false) }
    var shareEntry by remember { mutableStateOf<HistoryEntry?>(null) }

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
                    .background(YeoColors.Green),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_stat_mic),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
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
            // ── 플로팅 버튼 ON/OFF ──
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
                            text = if (bubbleOn) "켜짐 · 어느 화면에서나 초록 버블을 누르세요"
                            else "다른 앱 위에 뜨는 마이크 버블",
                            fontSize = 12.sp,
                            color = if (bubbleOn) YeoColors.GreenDark else YeoColors.TextDim
                        )
                    }
                    Switch(
                        checked = bubbleOn,
                        onCheckedChange = onToggleBubble,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = YeoColors.Green,
                            checkedBorderColor = YeoColors.Green,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = YeoColors.SwitchOff,
                            uncheckedBorderColor = YeoColors.SwitchOff
                        )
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

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("히스토리를 모두 비울까요?", fontWeight = FontWeight.SemiBold) },
            text = { Text("변환된 텍스트 기록이 전부 지워지며 되돌릴 수 없어요.") },
            confirmButton = {
                TextButton(onClick = {
                    AppRepository.clearHistory(context)
                    showClearDialog = false
                }) { Text("전체 비우기", color = YeoColors.Red, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("취소", color = YeoColors.TextDim) }
            }
        )
    }

    val pendingShare = shareEntry
    if (pendingShare != null) {
        ShareTargetDialog(
            text = pendingShare.text,
            recent = recent,
            recentCount = settings.recentCount,
            onDismiss = { shareEntry = null }
        )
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
private fun PermissionChip(
    label: String,
    granted: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = if (granted) YeoColors.GreenSoft else YeoColors.AmberSoft
    val fg = if (granted) YeoColors.GreenDark else YeoColors.Amber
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
            color = if (selected) YeoColors.GreenDark else YeoColors.TextDim
        )
    }
}

@Composable
private fun SettingsTab(
    settings: AppSettings,
    recent: List<AppTarget>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Column(
        modifier = modifier.verticalScroll(rememberScrollState())
    ) {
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
                        color = YeoColors.GreenDark
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "공유 시트('기타')에서 앱을 고르면 최근 순서로 여기에 자동으로 쌓여요. 직접 등록할 필요 없어요.\n" +
                        "공유 목록 맨 앞의 '${ShareRowOps.CLIPBOARD_LABEL}'는 항상 고정이고 이 개수에 포함되지 않아요.",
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
                    colors = greenSliderColors(),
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
                            "아직 기억된 앱이 없어요\n캡슐의 '기타'로 공유해 보세요",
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
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = YeoColors.Green,
                        checkedBorderColor = YeoColors.Green,
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = YeoColors.SwitchOff,
                        uncheckedBorderColor = YeoColors.SwitchOff
                    )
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
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = YeoColors.Green,
                        checkedBorderColor = YeoColors.Green,
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = YeoColors.SwitchOff,
                        uncheckedBorderColor = YeoColors.SwitchOff
                    )
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // ── 사용법 ──
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(YeoColors.GreenSoft)
                .padding(16.dp)
        ) {
            Column {
                Text("이렇게 써요", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = YeoColors.GreenDark)
                Spacer(Modifier.height(6.dp))
                Text(
                    "1. 다른 화면에서 초록색 마이크 버블을 한 번 누르세요\n" +
                        "2. 말이 끝나면 자동으로 멈추고, 캡슐 위에서 보낼 곳을 고르세요\n" +
                        "3. '${ShareRowOps.CLIPBOARD_LABEL}'를 누르면 복사, 최근 앱을 누르면 바로 전송, '${ShareRowOps.OTHERS_LABEL}'는 공유 시트를 열어요\n" +
                        "4. 버블은 끌어서 옮기고, 가장자리에 붙으며 마지막 위치를 기억해요\n" +
                        "5. 설정에서 '인식 끝나면 기본 공유 시트 바로 열기'를 켜면 말이 끝나자마자 공유 시트가 열려요",
                    fontSize = 12.sp,
                    color = Color(0xFF166534),
                    lineHeight = 19.sp
                )
            }
        }
        Spacer(Modifier.height(20.dp))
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
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 14.sp, color = YeoColors.TextMain, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(valueLabel, fontSize = 13.sp, color = YeoColors.GreenDark, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            colors = greenSliderColors(),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun greenSliderColors() = SliderDefaults.colors(
    thumbColor = YeoColors.Green,
    activeTrackColor = YeoColors.Green,
    inactiveTrackColor = Color(0xFFDCE5DF),
    activeTickColor = Color.Transparent,
    inactiveTickColor = Color.Transparent
)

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
            color = if (shown) YeoColors.GreenDark else YeoColors.TextFaint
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
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(YeoColors.SurfaceAlt)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = YeoColors.GreenDark, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = YeoColors.GreenDark)
    }
}

@Composable
private fun ShareTargetDialog(
    text: String,
    recent: List<AppTarget>,
    recentCount: Int,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    // 캡슐 공유 줄과 같은 순서: 클립보드(고정 첫 번째) → 최근 앱 → 기타(공유 시트)
    val chips = ShareRowOps.chips(recent, recentCount)
    val hasApps = chips.any { it is ShareChip.App }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("어디로 보낼까요?", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(modifier = Modifier.widthIn(min = 240.dp)) {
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
                                        .background(YeoColors.GreenSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = YeoColors.GreenDark, modifier = Modifier.size(15.dp))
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
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("닫기", color = YeoColors.TextDim) }
        }
    )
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
