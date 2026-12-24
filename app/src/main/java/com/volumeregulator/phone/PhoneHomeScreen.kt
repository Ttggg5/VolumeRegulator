package com.volumeregulator.phone

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.volumeregulator.GlobalEffects
import com.volumeregulator.VolumeController
import com.volumeregulator.VolumeModes
import com.volumeregulator.update.UpdateManager
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneHomeScreen(
    state: HomeState,
    actions: HomeActions,
    update: UpdateManager.State = UpdateManager.State.Idle,
    updates: UpdateActions? = null,
    version: String = "",
    lastError: String? = null,
    events: String = "",
    serviceStatus: String = "",
) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    var calibrating by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("音量微調") },
                actions = {
                    Switch(
                        checked = state.enabled,
                        onCheckedChange = actions::setEnabled,
                        modifier = Modifier.padding(end = 16.dp),
                    )
                },
                scrollBehavior = scroll,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (updates != null && update is UpdateManager.State.Available ||
                update is UpdateManager.State.Downloading || update is UpdateManager.State.Installing
            ) {
                item { UpdateCard(update, updates) }
            }
            if (!state.serviceEnabled) item { SetupCard(state, actions) }
            if (state.enabled && !state.deviceAllowed) item { PausedCard() }
            item { ModeCard(state, actions) }
            if (state.volumeMode == VolumeModes.Mode.FIXED) {
                item { FixedCard(state, actions) }
            } else {
                item { VolumeCard(state, actions) }
                item { FineTuneCard(state, actions, onCalibrate = { calibrating = true }) }
            }
            item { DevicesCard(state, actions) }
            item { EffectCard(state, actions) }
            item { AppearanceRow(actions) }
            if (updates != null) item { AboutCard(update, updates, version, lastError, events, serviceStatus) }
            item {
                Text(
                    "通話時音量鍵交給系統處理；螢幕關閉時由系統調整，下次按鍵會自動同步。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }

    if (calibrating) {
        CalibrationSheet(
            state = state,
            actions = actions,
            onDismiss = {
                calibrating = false
                actions.setCompare(null)
            },
        )
    }
}

@Composable
private fun SetupCard(state: HomeState, actions: HomeActions) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("開啟音量鍵服務", style = MaterialTheme.typography.titleLarge)
            Text(
                "App 需要無障礙服務來接收音量鍵，才能把每一格再細分。此服務不會讀取畫面內容。",
                style = MaterialTheme.typography.bodyMedium,
            )
            var step = 1
            if (state.needsRestrictedStep) {
                SetupStep(
                    number = step++,
                    text = "若清單中的「音量微調」是灰色：在 App 資訊點右上角 ⋮ →「允許受限制的設定」",
                    button = "開啟 App 資訊",
                    onClick = actions::openAppInfo,
                )
            }
            SetupStep(
                number = step,
                text = "在無障礙設定中開啟「音量微調」",
                button = "開啟無障礙設定",
                onClick = actions::openAccessibility,
            )
        }
    }
}

@Composable
private fun SetupStep(number: Int, text: String, button: String, onClick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Text("$number.", fontWeight = FontWeight.Bold, modifier = Modifier.width(24.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
        FilledTonalButton(onClick = onClick, modifier = Modifier.padding(start = 24.dp)) { Text(button) }
    }
}

@Composable
private fun VolumeCard(state: HomeState, actions: HomeActions) {
    val haptics = LocalHapticFeedback.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "${state.percent}",
                    fontSize = 64.sp,
                    fontWeight = FontWeight.Light,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    "%",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(start = 2.dp, bottom = 14.dp),
                )
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(bottom = 12.dp)) {
                    Text(
                        "第 ${state.systemIndex} / ${state.maxIndex} 格",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        String.format(Locale.US, "%+.1f dB", state.gainDb),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                    )
                }
            }
            Slider(
                value = state.level.toFloat(),
                onValueChange = {
                    val l = it.roundToInt()
                    if (l != state.level) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        actions.setLevel(l)
                    }
                },
                valueRange = 0f..state.maxLevel.coerceAtLeast(1).toFloat(),
                enabled = state.enabled,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(
                    onClick = { actions.step(-1) },
                    enabled = state.enabled,
                    modifier = Modifier.size(48.dp),
                    shape = CircleShape,
                ) { Text("−", fontSize = 24.sp) }
                Text(
                    "細段 ${state.level} / ${state.maxLevel}",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f),
                )
                FilledTonalIconButton(
                    onClick = { actions.step(1) },
                    enabled = state.enabled,
                    modifier = Modifier.size(48.dp),
                    shape = CircleShape,
                ) { Text("+", fontSize = 24.sp) }
            }
        }
    }
}

@Composable
private fun PausedCard() {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("已暫停", style = MaterialTheme.typography.titleMedium)
            Text("目前輸出不是指定的藍牙裝置；指定的裝置連上後會自動啟用。", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun DevicesCard(state: HomeState, actions: HomeActions) {
    Card {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("藍牙裝置", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "只在指定的藍牙裝置連線時啟用",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = state.deviceRuleOn, onCheckedChange = actions::setDeviceRule)
            }
            if (state.deviceRuleOn) {
                if (state.allowedDevices.isEmpty()) {
                    Text("清單是空的：在下方加入目前連線的裝置。", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error)
                }
                state.allowedDevices.forEach { name ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val connected = name in state.connectedBt
                        Text((if (connected) "● " else "○ ") + name, style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f))
                        TextButton(onClick = { actions.removeDevice(name) }) { Text("移除") }
                    }
                }
                val addable = state.connectedBt.filter { it !in state.allowedDevices }
                if (state.connectedBt.isEmpty()) {
                    Text("目前沒有連線的藍牙音訊裝置。", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                addable.forEach { name ->
                    OutlinedButton(onClick = { actions.addDevice(name) }) { Text("加入目前裝置：$name") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModeCard(state: HomeState, actions: HomeActions) {
    Card {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("模式", style = MaterialTheme.typography.titleMedium)
            val modes = listOf(VolumeModes.Mode.FINE to "細段微調", VolumeModes.Mode.FIXED to "整體降低")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                modes.forEachIndexed { i, (mode, label) ->
                    SegmentedButton(
                        selected = state.volumeMode == mode,
                        onClick = { actions.setVolumeMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                    ) { Text(label) }
                }
            }
            Text(
                if (state.volumeMode == VolumeModes.Mode.FIXED) {
                    "音量鍵交給系統處理、不顯示音量條；只把整體音量固定降低。"
                } else {
                    "攔截音量鍵，把每一格系統音量再細分。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FixedCard(state: HomeState, actions: HomeActions) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(20.dp)) {
            Text("整體降低", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(
                String.format(Locale.US, "%.0f dB", state.fixedDb),
                fontSize = 56.sp,
                fontWeight = FontWeight.Light,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Slider(
                value = -state.fixedDb,
                onValueChange = { actions.setFixedDb(-it.roundToInt().toFloat()) },
                valueRange = 0f..-VolumeModes.MIN_DB,
                enabled = state.enabled,
            )
            Row {
                Text("0 dB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Spacer(Modifier.weight(1f))
                Text("−40 dB（最小聲）", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Text(
                "需要保持無障礙服務開啟，降低效果才會持續。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun FineTuneCard(state: HomeState, actions: HomeActions, onCalibrate: () -> Unit) {
    Card {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("微調", style = MaterialTheme.typography.titleMedium)
            LabeledValue("每格細分段數", "${state.subSteps} 段")
            Slider(
                value = state.subSteps.toFloat(),
                onValueChange = { actions.setSubSteps(it.roundToInt()) },
                valueRange = 1f..20f,
                steps = 18,
            )
            val measured = state.measuredStepDb
            if (measured != null) {
                LabeledValue("每格音量差", String.format(Locale.US, "%.1f dB（系統回報）", measured))
            } else {
                LabeledValue("每格音量差", String.format(Locale.US, "%.1f dB", state.stepDb))
                Slider(
                    value = state.stepDb,
                    onValueChange = { actions.setStepDb((it * 2).roundToInt() / 2f) },
                    valueRange = 0.5f..20f,
                )
                Text(
                    if (state.bluetooth) "藍牙絕對音量無法回報每格大小，建議校準，讓每一段都聽得出差異。"
                    else "系統無法回報每格大小，建議校準。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                OutlinedButton(onClick = onCalibrate, enabled = state.enabled) { Text("校準每格音量差") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EffectCard(state: HomeState, actions: HomeActions) {
    Card {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("衰減方式", style = MaterialTheme.typography.titleMedium)
            val modes = listOf(GlobalEffects.Mode.GLOBAL to "全域輸出", GlobalEffects.Mode.SESSIONS to "個別 App")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                modes.forEachIndexed { i, (mode, label) ->
                    SegmentedButton(
                        selected = state.mode == mode,
                        onClick = { actions.setMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                    ) { Text(label) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val ok = state.effectOk
                Icon(
                    if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                    contentDescription = null,
                    tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    when {
                        !state.active -> "目前未啟用，沒有掛上音效"
                        state.mode == GlobalEffects.Mode.SESSIONS -> "個別播放器：${state.sessionCount} 個"
                        ok -> "全域音效已掛上"
                        else -> "全域音效掛載失敗 ${state.effectError ?: ""}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = actions::testAttenuation) { Text("測試：降低 20 dB") }
                OutlinedButton(onClick = actions::reapplyEffects) { Text("重新套用音效") }
            }
            Text(
                "播放音樂時按測試，聲音明顯變小代表有效；沒變化請切換衰減方式。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AppearanceRow(actions: HomeActions) {
    Card(Modifier.fillMaxWidth().clickable(onClick = actions::openAppearance)) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("音量條外觀", style = MaterialTheme.typography.titleMedium)
                Text(
                    "樣式、顏色、毛玻璃、位置、動畫",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

/** Callbacks for update / diagnostics cards. */
interface UpdateActions {
    fun check()
    fun install()
    fun skip()
    fun clearError()
}

@Composable
private fun UpdateCard(update: UpdateManager.State, updates: UpdateActions?) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (update) {
                is UpdateManager.State.Available -> {
                    Text("有新版本 v${update.release.version}", style = MaterialTheme.typography.titleMedium)
                    if (update.release.notes.isNotBlank()) {
                        Text(update.release.notes.take(400), style = MaterialTheme.typography.bodySmall, maxLines = 6)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.Button(onClick = { updates?.install() }) { Text("更新") }
                        TextButton(onClick = { updates?.skip() }) { Text("略過此版本") }
                    }
                }
                is UpdateManager.State.Downloading -> {
                    Text("正在下載 v${update.release.version}", style = MaterialTheme.typography.titleMedium)
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { update.progress }, modifier = Modifier.fillMaxWidth(),
                    )
                }
                is UpdateManager.State.Installing -> {
                    Text("正在安裝 v${update.release.version}", style = MaterialTheme.typography.titleMedium)
                    Text("請在系統畫面按「更新」確認。", style = MaterialTheme.typography.bodySmall)
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun AboutCard(
    update: UpdateManager.State,
    updates: UpdateActions,
    version: String,
    lastError: String?,
    events: String,
    serviceStatus: String,
) {
    var showEvents by remember { mutableStateOf(false) }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    Card {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("更新與診斷", style = MaterialTheme.typography.titleMedium)
            LabeledValue("目前版本", "v$version")
            if (serviceStatus.isNotBlank()) {
                Text(serviceStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                when (update) {
                    UpdateManager.State.Checking -> "檢查中…"
                    UpdateManager.State.UpToDate -> "已是最新版本"
                    is UpdateManager.State.Failed -> update.message
                    is UpdateManager.State.Available -> "有新版本 v${update.release.version}"
                    else -> "會自動檢查 GitHub 上的新版本"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = updates::check, enabled = update !is UpdateManager.State.Checking) { Text("檢查更新") }
            if (lastError != null) {
                Text("最近的錯誤", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                Text(lastError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = updates::clearError) { Text("清除") }
            }
            if (events.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { showEvents = !showEvents }) {
                        Text(if (showEvents) "隱藏事件紀錄" else "顯示事件紀錄")
                    }
                    TextButton(onClick = {
                        clipboard.setText(androidx.compose.ui.text.AnnotatedString("v$version\n${lastError ?: ""}\n$events"))
                    }) { Text("複製") }
                }
                if (showEvents) {
                    Text(
                        events.lines().takeLast(30).joinToString("\n"),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
internal fun LabeledValue(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

/** Calibration: alternate between "one step lower" and "this step minus X dB". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalibrationSheet(state: HomeState, actions: HomeActions, onDismiss: () -> Unit) {
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        // Start comparing as soon as the sheet opens.
        androidx.compose.runtime.LaunchedEffect(Unit) {
            if (state.compareSide == null) actions.setCompare(VolumeController.CompareSide.LOWER)
        }
        CalibrationContent(state, actions, onDone = onDismiss)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalibrationContent(state: HomeState, actions: HomeActions, onDone: () -> Unit) {
    Column(
        Modifier.padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("校準每格音量差", style = MaterialTheme.typography.headlineSmall)
        Text(
            "播放音樂，來回切換 A / B，拖動下方滑桿直到兩邊聽起來一樣大。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val sides = listOf(
            VolumeController.CompareSide.LOWER to "A：第 ${state.compareIndex - 1} 格",
            VolumeController.CompareSide.UPPER to
                String.format(Locale.US, "B：第 %d 格 −%.1f dB", state.compareIndex, state.compareDb),
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            sides.forEachIndexed { i, (side, label) ->
                SegmentedButton(
                    selected = state.compareSide == side,
                    onClick = { actions.setCompare(side) },
                    shape = SegmentedButtonDefaults.itemShape(i, sides.size),
                ) { Text(label, maxLines = 1) }
            }
        }
        LabeledValue("每格音量差", String.format(Locale.US, "%.1f dB", state.stepDb))
        Slider(
            value = state.stepDb,
            onValueChange = { actions.setStepDb((it * 2).roundToInt() / 2f) },
            valueRange = 0.5f..20f,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDone) { Text("完成") }
        }
    }
}
