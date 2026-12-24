package com.volumeregulator.tv

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.DrawerValue
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.NavigationDrawer
import androidx.tv.material3.NavigationDrawerItem
import androidx.tv.material3.Text
import androidx.tv.material3.darkColorScheme
import androidx.tv.material3.rememberDrawerState
import com.volumeregulator.BlurMethod
import com.volumeregulator.BlurReason
import com.volumeregulator.BlurStatus
import com.volumeregulator.GlobalEffects
import com.volumeregulator.OverlaySettings
import com.volumeregulator.OverlaySettings.Animation
import com.volumeregulator.OverlaySettings.Glass
import com.volumeregulator.OverlaySettings.Position
import com.volumeregulator.OverlaySettings.Speed
import com.volumeregulator.OverlaySettings.Style
import com.volumeregulator.OverlaySettings.Theme
import com.volumeregulator.PreviewPlayer
import com.volumeregulator.StyleNames
import com.volumeregulator.VolumeController
import com.volumeregulator.VolumeModes
import com.volumeregulator.phone.HomeActions
import com.volumeregulator.phone.HomeState
import com.volumeregulator.ui.BarPreview
import com.volumeregulator.update.UpdateManager
import java.util.Locale

/** Everything the TV UI shows. */
data class TvState(
    val home: HomeState = HomeState(),
    val overlay: OverlaySettings = OverlaySettings.TV_DEFAULTS,
    val blur: BlurStatus = BlurStatus(false, emptyList(), false),
    val update: UpdateManager.State = UpdateManager.State.Idle,
    val version: String = "",
    val lastError: String? = null,
    val events: String = "",
    val serviceStatus: String = "",
    val hasSystemColors: Boolean = false,
)

interface TvActions : HomeActions {
    fun setOverlay(s: OverlaySettings)
    fun resetOverlay()
    fun checkUpdate()
    fun installUpdate()
    fun skipUpdate()
    fun clearDiagnostics()
    fun openSettings(action: String)
}

private enum class Page(val title: String, val icon: ImageVector) {
    VOLUME("音量", Icons.Filled.Home),
    TUNING("微調與校準", Icons.Filled.Build),
    EFFECT("音效", Icons.Filled.Settings),
    APPEARANCE("音量條外觀", Icons.Filled.Star),
    UPDATE("更新與診斷", Icons.Filled.Refresh),
}

@Composable
fun TvTheme(accent: Color, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = accent,
            surface = Color(0xFF1F2023),
            background = Color(0xFF111214),
            inverseSurface = Color(0xFFE8EAED),
            inverseOnSurface = Color(0xFF111214),
        ),
        content = content,
    )
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvApp(state: TvState, actions: TvActions, startPage: Int = 0, startCalibrating: Boolean = false) {
    var page by rememberSaveable { mutableStateOf(startPage) }
    var calibrating by rememberSaveable { mutableStateOf(startCalibrating) }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val drawerFocus = remember { FocusRequester() }
    val contentFocus = remember { FocusRequester() }

    // Back from the content returns to the menu (the system handles Back from the menu).
    BackHandler(enabled = drawer.currentValue == DrawerValue.Closed && !calibrating) {
        runCatching { drawerFocus.requestFocus() }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
      // Text outside tv Surfaces / list items uses the content colour: make it light.
      CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        NavigationDrawer(
            drawerState = drawer,
            drawerContent = {
                Column(
                    Modifier.fillMaxHeight().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                ) {
                    Page.entries.forEachIndexed { i, p ->
                        NavigationDrawerItem(
                            selected = page == i,
                            onClick = {
                                page = i
                                calibrating = false
                                runCatching { contentFocus.requestFocus() }
                            },
                            leadingContent = { Icon(p.icon, contentDescription = null) },
                            modifier = if (page == i) Modifier.focusRequester(drawerFocus) else Modifier,
                        ) { Text(p.title) }
                    }
                }
            },
        ) {
            Box(Modifier.fillMaxSize().padding(start = 24.dp, top = 40.dp, end = 48.dp, bottom = 24.dp)) {
                when {
                    calibrating -> CalibrationPage(state.home, actions, contentFocus) {
                        calibrating = false
                        actions.setCompare(null)
                    }
                    else -> when (Page.entries[page]) {
                        Page.VOLUME -> VolumePage(state, actions, contentFocus)
                        Page.TUNING -> TuningPage(state.home, actions, contentFocus) { calibrating = true }
                        Page.EFFECT -> EffectPage(state.home, actions, contentFocus)
                        Page.APPEARANCE -> AppearancePage(state, actions, contentFocus)
                        Page.UPDATE -> UpdatePage(state, actions, contentFocus)
                    }
                }
            }
        }
      }
    }
    LaunchedEffect(Unit) { runCatching { contentFocus.requestFocus() } }
}

@Composable
private fun PageTitle(title: String, subtitle: String? = null) {
    Column(Modifier.padding(bottom = 16.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
        }
    }
}

/** Settings list; the first row gets the initial focus. */
@Composable
private fun RowsList(
    modifier: Modifier = Modifier,
    centered: Boolean = false,
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        modifier = modifier,
        verticalArrangement = if (centered) Arrangement.spacedBy(8.dp, Alignment.CenterVertically) else Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 8.dp, horizontal = 8.dp),
        content = content,
    )
}

@Composable
private fun VolumePage(state: TvState, actions: TvActions, focus: FocusRequester) {
    val h = state.home
    val fixed = h.volumeMode == VolumeModes.Mode.FIXED
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.weight(0.42f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
            if (fixed) {
                Text("整體降低", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(String.format(Locale.US, "%.0f", h.fixedDb), fontSize = 120.sp, fontWeight = FontWeight.Light)
                    Text("dB", fontSize = 40.sp, modifier = Modifier.padding(bottom = 24.dp, start = 8.dp))
                }
                Text("音量鍵由系統處理，整體輸出固定降低", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(16.dp))
                LevelBar(-h.fixedDb / -VolumeModes.MIN_DB, Modifier.fillMaxWidth(0.9f).height(10.dp))
            } else {
                Text("音量", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${h.percent}", fontSize = 120.sp, fontWeight = FontWeight.Light)
                    Text("%", fontSize = 40.sp, modifier = Modifier.padding(bottom = 24.dp, start = 4.dp))
                }
                Text(
                    String.format(Locale.US, "第 %d / %d 格  ·  %+.1f dB  ·  細段 %d / %d", h.systemIndex, h.maxIndex, h.gainDb, h.level, h.maxLevel),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(16.dp))
                LevelBar(h.percent / 100f, Modifier.fillMaxWidth(0.9f).height(10.dp))
            }
        }
        RowsList(Modifier.weight(0.58f).fillMaxHeight(), centered = true) {
            if (state.update is UpdateManager.State.Available) {
                item {
                    TvActionRow(
                        "有新版本 v${(state.update as UpdateManager.State.Available).release.version}",
                        onClick = actions::installUpdate, supporting = "按 OK 下載並安裝", trailing = "更新",
                    )
                }
            }
            if (h.serviceEnabled && h.enabled && !h.deviceAllowed) {
                item {
                    TvActionRow(
                        "已暫停：目前輸出不是指定的藍牙裝置", onClick = {},
                        supporting = "指定的裝置連上後會自動啟用（設定在「音效」頁）", trailing = null,
                    )
                }
            }
            if (h.serviceEnabled && !h.enabled) {
                item {
                    TvActionRow(
                        if (fixed) "已關閉，目前不降低音量" else "微調已關閉，音量鍵交給系統處理",
                        onClick = { actions.setEnabled(true) },
                        modifier = Modifier.focusRequester(focus),
                        supporting = "按 OK 開啟", trailing = "開啟",
                    )
                }
            }
            if (!h.serviceEnabled) {
                item {
                    TvActionRow(
                        "開啟音量微調服務", onClick = actions::openAccessibility,
                        modifier = Modifier.focusRequester(focus),
                        supporting = "到「設定 > 系統 > 無障礙」開啟「音量微調」；兩種模式都需要它保持開啟",
                    )
                }
            }
            val mainFocus = if (h.serviceEnabled && h.enabled) Modifier.focusRequester(focus) else Modifier
            if (fixed) {
                item {
                    TvValueRow(
                        "整體降低", String.format(Locale.US, "%.0f dB", h.fixedDb),
                        onDecrease = { actions.setFixedDb(h.fixedDb - 1f) },
                        onIncrease = { actions.setFixedDb(h.fixedDb + 1f) },
                        modifier = mainFocus,
                        supporting = "◀ 更小聲   ▶ 更大聲（每次 1 dB，0 到 −40 dB）", enabled = h.enabled,
                    )
                }
            } else {
                item {
                    TvValueRow(
                        "音量", "${h.level} / ${h.maxLevel}",
                        onDecrease = { actions.step(-1) }, onIncrease = { actions.step(1) },
                        modifier = mainFocus,
                        supporting = "◀ ▶ 一次調整一個細段", enabled = h.enabled,
                    )
                }
            }
            item {
                TvChoiceRow(
                    "模式",
                    listOf(VolumeModes.Mode.FINE to "細段微調", VolumeModes.Mode.FIXED to "整體降低"),
                    h.volumeMode, actions::setVolumeMode,
                    supporting = if (fixed) "音量鍵交給系統、不顯示音量條（Google TV 建議使用）"
                    else "攔截音量鍵細分音量（Google TV 收不到音量鍵）",
                )
            }
            item {
                TvSwitchRow("啟用", h.enabled, actions::setEnabled,
                    supporting = if (fixed) "關閉時不降低音量" else "關閉時音量鍵交還給系統")
            }
        }
    }
}

@Composable
private fun LevelBar(fraction: Float, modifier: Modifier) {
    Box(modifier.background(Color.White.copy(alpha = 0.2f), androidx.compose.foundation.shape.RoundedCornerShape(50))) {
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f))
                .background(MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.RoundedCornerShape(50))
        )
    }
}

@Composable
private fun TuningPage(h: HomeState, actions: TvActions, focus: FocusRequester, onCalibrate: () -> Unit) {
    if (h.volumeMode == VolumeModes.Mode.FIXED) {
        Column {
            PageTitle("微調與校準", "目前是「整體降低」模式，這些設定只在「細段微調」模式使用")
            RowsList(Modifier.fillMaxWidth(0.7f)) {
                item {
                    TvActionRow("改用細段微調", onClick = { actions.setVolumeMode(VolumeModes.Mode.FINE) },
                        modifier = Modifier.focusRequester(focus),
                        supporting = "需要能攔截音量鍵（Google TV 通常不行）", trailing = null)
                }
            }
        }
        return
    }
    Column {
        PageTitle("微調與校準", "把每一個系統格再細分；藍牙耳機請先校準每格音量差")
        RowsList(Modifier.fillMaxWidth(0.7f)) {
            item {
                TvValueRow(
                    "每格細分段數", "${h.subSteps} 段",
                    onDecrease = { actions.setSubSteps((h.subSteps - 1).coerceAtLeast(1)) },
                    onIncrease = { actions.setSubSteps((h.subSteps + 1).coerceAtMost(20)) },
                    modifier = Modifier.focusRequester(focus),
                )
            }
            item {
                val measured = h.measuredStepDb
                if (measured != null) {
                    TvActionRow("每格音量差", onClick = {}, supporting = "由系統回報，不需要校準",
                        trailing = String.format(Locale.US, "%.1f dB", measured))
                } else {
                    TvValueRow(
                        "每格音量差", String.format(Locale.US, "%.1f dB", h.stepDb),
                        onDecrease = { actions.setStepDb((h.stepDb - 0.5f).coerceAtLeast(0.5f)) },
                        onIncrease = { actions.setStepDb((h.stepDb + 0.5f).coerceAtMost(20f)) },
                        supporting = if (h.bluetooth) "藍牙絕對音量無法回報，建議校準" else "系統無法回報，建議校準",
                    )
                }
            }
            if (h.measuredStepDb == null) {
                item {
                    TvActionRow("校準每格音量差", onClick = onCalibrate, enabled = h.enabled,
                        supporting = "比較兩種聲音，調到一樣大即可")
                }
            }
        }
    }
}

@Composable
private fun CalibrationPage(h: HomeState, actions: TvActions, focus: FocusRequester, onDone: () -> Unit) {
    BackHandler(onBack = onDone)
    LaunchedEffect(Unit) {
        if (h.compareSide == null) actions.setCompare(VolumeController.CompareSide.LOWER)
        runCatching { focus.requestFocus() }
    }
    val upper = h.compareSide == VolumeController.CompareSide.UPPER
    Column {
        PageTitle("校準每格音量差", "播放影片或音樂，按 OK 在 A / B 間切換，用 ◀ ▶ 調整直到兩邊一樣大；按返回完成")
        Row(Modifier.fillMaxWidth(0.8f).padding(vertical = 24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            SideCard("A", "第 ${h.compareIndex - 1} 格", !upper, Modifier.weight(1f))
            SideCard("B", String.format(Locale.US, "第 %d 格  −%.1f dB", h.compareIndex, h.compareDb), upper, Modifier.weight(1f))
        }
        RowsList(Modifier.fillMaxWidth(0.8f)) {
            item {
                TvValueRow(
                    "每格音量差", String.format(Locale.US, "%.1f dB", h.stepDb),
                    onDecrease = { actions.setStepDb((h.stepDb - 0.5f).coerceAtLeast(0.5f)) },
                    onIncrease = { actions.setStepDb((h.stepDb + 0.5f).coerceAtMost(20f)) },
                    modifier = Modifier.focusRequester(focus),
                    supporting = "OK：切換 A / B",
                    onClick = {
                        actions.setCompare(
                            if (upper) VolumeController.CompareSide.LOWER else VolumeController.CompareSide.UPPER
                        )
                    },
                )
            }
            item { TvActionRow("完成", onClick = onDone, trailing = null) }
        }
    }
}

@Composable
private fun SideCard(label: String, text: String, active: Boolean, modifier: Modifier) {
    val bg = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val fg = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Column(
        modifier.background(bg, androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, fontSize = 56.sp, fontWeight = FontWeight.Bold, color = fg)
        Text(text, style = MaterialTheme.typography.titleMedium, color = fg)
        Text(if (active) "正在播放" else " ", style = MaterialTheme.typography.bodySmall, color = fg)
    }
}

@Composable
private fun EffectPage(h: HomeState, actions: TvActions, focus: FocusRequester) {
    Column {
        PageTitle("音效", "細段是用軟體衰減做出來的；沒有效果時換一種方式")
        RowsList(Modifier.fillMaxWidth(0.7f)) {
            item {
                TvChoiceRow(
                    "衰減方式",
                    listOf(GlobalEffects.Mode.GLOBAL to "全域輸出", GlobalEffects.Mode.SESSIONS to "個別 App"),
                    h.mode, actions::setMode,
                    modifier = Modifier.focusRequester(focus),
                    supporting = when {
                        !h.active -> "目前未啟用，沒有掛上音效"
                        h.mode == GlobalEffects.Mode.SESSIONS -> "個別播放器：${h.sessionCount} 個"
                        h.effectOk -> "✔ 全域音效已掛上"
                        else -> "✘ 全域音效掛載失敗 ${h.effectError ?: ""}"
                    },
                )
            }
            item {
                TvSwitchRow(
                    "只在指定的藍牙裝置連線時啟用", h.deviceRuleOn, actions::setDeviceRule,
                    supporting = when {
                        !h.deviceRuleOn -> "關閉：任何輸出都啟用"
                        h.deviceAllowed -> "✔ 指定的裝置已連線"
                        else -> "目前不是指定的裝置，已暫停"
                    },
                )
            }
            if (h.deviceRuleOn) {
                h.allowedDevices.forEach { name ->
                    item {
                        var confirm by remember(name) { mutableStateOf(false) }
                        TvActionRow(
                            (if (name in h.connectedBt) "● " else "○ ") + name,
                            onClick = { if (confirm) actions.removeDevice(name) else confirm = true },
                            supporting = if (confirm) "再按一次 OK 移除" else if (name in h.connectedBt) "已連線" else "未連線",
                            trailing = if (confirm) "移除" else null,
                        )
                    }
                }
                h.connectedBt.filter { it !in h.allowedDevices }.forEach { name ->
                    item { TvActionRow("加入目前裝置：$name", onClick = { actions.addDevice(name) }, trailing = "加入") }
                }
                if (h.connectedBt.isEmpty()) {
                    item { TvActionRow("目前沒有連線的藍牙音訊裝置", onClick = {}, trailing = null) }
                }
            }
            item {
                TvActionRow("重新套用音效", onClick = actions::reapplyEffects,
                    supporting = "降低效果突然沒作用時（例如休眠後）按 OK 重新建立", trailing = null)
            }
            item {
                TvActionRow("測試：降低 20 dB", onClick = actions::testAttenuation,
                    supporting = "播放時按 OK，聲音明顯變小代表有效", trailing = null)
            }
        }
    }
}

@Composable
private fun AppearancePage(state: TvState, actions: TvActions, focus: FocusRequester) {
    val s = state.overlay
    var player by remember { mutableStateOf<PreviewPlayer?>(null) }
    val method = if (s.glass == Glass.OFF) BlurMethod.NONE else state.blur.method(s.samsungBlur)
    fun set(n: OverlaySettings) = actions.setOverlay(n)

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
        Column(Modifier.weight(0.46f)) {
            PageTitle("音量條外觀", "◀ ▶ 調整，右邊即時預覽")
            RowsList {
                item {
                    TvChoiceRow("樣式", Style.entries.map { it to StyleNames.of(it) }, s.style,
                        { set(s.copy(style = it, position = StyleNames.positionFor(s.style, it, s.position))) },
                        modifier = Modifier.focusRequester(focus))
                }
                item {
                    val colors = buildList {
                        if (state.hasSystemColors) add(-1 to "系統主題色")
                        listOf("藍", "青", "綠", "黃", "橘", "紅", "粉", "白").forEachIndexed { i, n -> add(i to n) }
                    }
                    val current = if (s.useSystemColor && state.hasSystemColors) -1 else s.colorIndex
                    TvChoiceRow("顏色", colors, current, {
                        set(if (it < 0) s.copy(useSystemColor = true) else s.copy(useSystemColor = false, colorIndex = it))
                    })
                }
                item {
                    TvChoiceRow("明暗", listOf(Theme.DARK to "深色", Theme.LIGHT to "淺色", Theme.SYSTEM to "跟隨系統"),
                        s.theme, { set(s.copy(theme = it)) })
                }
                item {
                    TvChoiceRow(
                        "毛玻璃", listOf(Glass.OFF to "關", Glass.LIGHT to "弱", Glass.MEDIUM to "中", Glass.STRONG to "強"),
                        s.glass, { set(s.copy(glass = it)) },
                        supporting = if (s.glass != Glass.OFF && !state.blur.crossWindow) blurNote(state.blur, method) else null,
                    )
                }
                if (state.blur.samsungSupported && !state.blur.crossWindow) {
                    item { TvSwitchRow("Samsung 模糊（實驗性）", s.samsungBlur, { set(s.copy(samsungBlur = it)) }) }
                }
                item {
                    TvValueRow("背景不透明度", "${s.backgroundAlpha}%",
                        { set(s.copy(backgroundAlpha = s.backgroundAlpha - 10).clamped()) },
                        { set(s.copy(backgroundAlpha = s.backgroundAlpha + 10).clamped()) })
                }
                item {
                    TvChoiceRow("位置", Position.entries.map { it to positionName(it) }, s.position, { set(s.copy(position = it)) })
                }
                item {
                    TvValueRow("大小", "${s.scale}%",
                        { set(s.copy(scale = s.scale - OverlaySettings.SCALE_STEP).clamped()) },
                        { set(s.copy(scale = s.scale + OverlaySettings.SCALE_STEP).clamped()) })
                }
                item { TvSwitchRow("喇叭圖示", s.showIcon, { set(s.copy(showIcon = it)) }) }
                item { TvSwitchRow("百分比", s.showPercent, { set(s.copy(showPercent = it)) }) }
                item { TvSwitchRow("系統格 / dB 細節", s.showDetail, { set(s.copy(showDetail = it)) }) }
                item {
                    TvValueRow("停留時間", String.format(Locale.US, "%.1f 秒", s.durationMs / 1000f),
                        { set(s.copy(durationMs = s.durationMs - OverlaySettings.DURATION_STEP_MS).clamped()) },
                        { set(s.copy(durationMs = s.durationMs + OverlaySettings.DURATION_STEP_MS).clamped()) })
                }
                item {
                    TvChoiceRow("過渡動畫",
                        listOf(Animation.SLIDE to "滑入", Animation.FADE to "淡入淡出", Animation.SCALE to "縮放", Animation.NONE to "無"),
                        s.animation, { set(s.copy(animation = it)) })
                }
                item {
                    TvChoiceRow("動畫速度", listOf(Speed.FAST to "快", Speed.NORMAL to "一般", Speed.SLOW to "慢"),
                        s.speed, { set(s.copy(speed = it)) })
                }
                item { TvActionRow("▶ 播放預覽", onClick = { player?.play(s) }, trailing = null) }
                item { TvActionRow("恢復預設", onClick = actions::resetOverlay, trailing = null) }
            }
        }
        Column(Modifier.weight(0.54f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
            BarPreview(
                settings = s,
                realBlur = method != BlurMethod.NONE,
                onPlayer = { player = it },
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            )
            Text(
                "預覽為示意，實際會顯示在電視畫面的${positionName(s.position)}",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 12.dp),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
        }
    }
}

private fun blurNote(status: BlurStatus, method: BlurMethod): String {
    val reasons = status.reasons.joinToString("、") {
        when (it) {
            BlurReason.API_TOO_OLD -> "Android 版本低於 12"
            BlurReason.POWER_SAVE -> "省電模式開啟"
            BlurReason.WINDOW_BLURS_DISABLED -> "開發人員選項關閉了視窗模糊"
            BlurReason.REDUCE_TRANSPARENCY -> "降低透明度已開啟"
            BlurReason.SYSTEM_DISABLED -> "裝置不支援即時模糊"
        }
    }
    val fallback = if (method == BlurMethod.SAMSUNG) "改用 Samsung 模糊" else "使用半透明效果"
    return if (reasons.isEmpty()) fallback else "$reasons，$fallback"
}

private fun positionName(p: Position) = when (p) {
    Position.TOP_LEFT -> "左上"
    Position.TOP_CENTER -> "上方置中"
    Position.TOP_RIGHT -> "右上"
    Position.LEFT -> "左側"
    Position.CENTER -> "正中央"
    Position.RIGHT -> "右側"
    Position.BOTTOM_LEFT -> "左下"
    Position.BOTTOM_CENTER -> "下方置中"
    Position.BOTTOM_RIGHT -> "右下"
}

@Composable
private fun UpdatePage(state: TvState, actions: TvActions, focus: FocusRequester) {
    Column {
        PageTitle("更新與診斷", "目前版本 v${state.version}")
        RowsList(Modifier.fillMaxWidth(0.7f)) {
            item {
                val u = state.update
                val (label, supporting, onClick) = when (u) {
                    is UpdateManager.State.Available -> Triple(
                        "更新到 v${u.release.version}", u.release.notes.take(300).ifBlank { "按 OK 下載並安裝" },
                        actions::installUpdate,
                    )
                    is UpdateManager.State.Downloading -> Triple("正在下載 v${u.release.version}", "${(u.progress * 100).toInt()}%", {})
                    is UpdateManager.State.Installing -> Triple("正在安裝 v${u.release.version}", "請在系統畫面確認安裝", {})
                    UpdateManager.State.Checking -> Triple("檢查中…", null, {})
                    UpdateManager.State.UpToDate -> Triple("檢查更新", "已是最新版本", actions::checkUpdate)
                    is UpdateManager.State.Failed -> Triple("檢查更新", u.message, actions::checkUpdate)
                    UpdateManager.State.Idle -> Triple("檢查更新", "從 GitHub Releases 取得新版本", actions::checkUpdate)
                }
                TvActionRow(label, onClick = onClick, modifier = Modifier.focusRequester(focus), supporting = supporting)
            }
            if (state.update is UpdateManager.State.Available) {
                item { TvActionRow("略過這個版本", onClick = actions::skipUpdate, trailing = null) }
            }
            item {
                TvActionRow(
                    "診斷：最近的錯誤", onClick = {},
                    supporting = state.lastError ?: "沒有錯誤紀錄", trailing = null,
                )
            }
            item {
                TvActionRow(
                    "事件紀錄（最近 8 筆）", onClick = {},
                    supporting = state.events.lines().filter { it.isNotBlank() }.takeLast(8)
                        .joinToString("\n").ifBlank { "尚無事件" },
                    trailing = null,
                )
            }
            if (state.lastError != null || state.events.isNotBlank()) {
                item { TvActionRow("清除診斷紀錄", onClick = actions::clearDiagnostics, trailing = null) }
            }
            item {
                TvActionRow("無障礙設定", onClick = { actions.openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS) },
                    supporting = (if (state.home.serviceEnabled) "✔ 音量鍵服務已啟用" else "✘ 音量鍵服務未啟用") +
                        "  ·  ${state.serviceStatus}")
            }
        }
    }
}
