package com.volumeregulator.phone

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import android.provider.Settings
import com.volumeregulator.BlurMethod
import com.volumeregulator.BlurReason
import com.volumeregulator.BlurStatus
import com.volumeregulator.OverlaySettings
import com.volumeregulator.OverlaySettings.Animation
import com.volumeregulator.OverlaySettings.Glass
import com.volumeregulator.OverlaySettings.Position
import com.volumeregulator.OverlaySettings.Speed
import com.volumeregulator.OverlaySettings.Style
import com.volumeregulator.OverlaySettings.Theme
import com.volumeregulator.PreviewPlayer
import com.volumeregulator.StyleNames
import com.volumeregulator.ui.BarPreview
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneAppearanceScreen(
    settings: OverlaySettings,
    blurStatus: BlurStatus,
    onOpenSettings: (String) -> Unit,
    hasSystemColors: Boolean,
    onChange: (OverlaySettings) -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit,
) {
    var player by remember { mutableStateOf<PreviewPlayer?>(null) }
    val blurMethod = if (settings.glass == Glass.OFF) BlurMethod.NONE else blurStatus.method(settings.samsungBlur)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("音量條外觀") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = { TextButton(onClick = onReset) { Text("恢復預設") } },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { player?.play(settings) },
                icon = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
                text = { Text("預覽動畫") },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            BarPreview(
                settings = settings,
                realBlur = blurMethod != BlurMethod.NONE,
                onPlayer = { player = it },
                modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(240.dp),
            )
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Section("樣式") { StylePicker(settings.style) { onChange(settings.copy(style = it, position = StyleNames.positionFor(settings.style, it, settings.position))) } }
                Section("顏色") { ColorPicker(settings, hasSystemColors, onChange) }
                Section("外觀") {
                    Label("明暗")
                    Segmented(
                        listOf(Theme.DARK to "深色", Theme.LIGHT to "淺色", Theme.SYSTEM to "跟隨系統"),
                        settings.theme,
                    ) { onChange(settings.copy(theme = it)) }
                    Label("毛玻璃")
                    Segmented(
                        listOf(Glass.OFF to "關", Glass.LIGHT to "弱", Glass.MEDIUM to "中", Glass.STRONG to "強"),
                        settings.glass,
                    ) { onChange(settings.copy(glass = it)) }
                    if (settings.glass != Glass.OFF && !blurStatus.crossWindow) {
                        BlurHelp(blurStatus, blurMethod, settings, onChange, onOpenSettings)
                    }
                    SliderRow("背景不透明度", "${settings.backgroundAlpha}%", settings.backgroundAlpha.toFloat(), 0f..100f, 9) {
                        onChange(settings.copy(backgroundAlpha = it.roundToInt()))
                    }
                    SliderRow("大小", "${settings.scale}%", settings.scale.toFloat(), 75f..150f, 2) {
                        onChange(settings.copy(scale = (it / 25f).roundToInt() * 25))
                    }
                }
                Section("位置") { PositionPicker(settings.position) { onChange(settings.copy(position = it)) } }
                Section("顯示內容") {
                    SwitchRow("喇叭圖示", settings.showIcon) { onChange(settings.copy(showIcon = it)) }
                    SwitchRow("百分比", settings.showPercent) { onChange(settings.copy(showPercent = it)) }
                    SwitchRow("系統格 / dB 細節", settings.showDetail) { onChange(settings.copy(showDetail = it)) }
                    SwitchRow("拖曳音量條調整音量", settings.dragToAdjust) { onChange(settings.copy(dragToAdjust = it)) }
                }
                Section("顯示時間與動畫") {
                    SliderRow(
                        "停留時間", String.format(Locale.US, "%.1f 秒", settings.durationMs / 1000f),
                        settings.durationMs.toFloat(), 1000f..5000f, 7,
                    ) { onChange(settings.copy(durationMs = (it / 500f).roundToInt() * 500)) }
                    Label("過渡動畫")
                    Segmented(
                        listOf(Animation.SLIDE to "滑入", Animation.FADE to "淡入", Animation.SCALE to "縮放", Animation.NONE to "無"),
                        settings.animation,
                    ) { onChange(settings.copy(animation = it)) }
                    if (!android.animation.ValueAnimator.areAnimatorsEnabled()) {
                        Text(
                            "系統已移除或減少動畫；音量條仍會依這裡的設定播放動畫（選「無」可關閉）。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Label("速度")
                    Segmented(
                        listOf(Speed.FAST to "快", Speed.NORMAL to "一般", Speed.SLOW to "慢"),
                        settings.speed,
                    ) { onChange(settings.copy(speed = it)) }
                }
            }
        }
    }
}

/** Why real blur is off, how to fix it, and the Samsung fallback switch. */
@Composable
private fun BlurHelp(
    status: BlurStatus,
    method: BlurMethod,
    settings: OverlaySettings,
    onChange: (OverlaySettings) -> Unit,
    onOpenSettings: (String) -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(14.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("系統的即時模糊目前關閉", style = MaterialTheme.typography.titleSmall)
            status.reasons.forEach { reason ->
                val (text, action, button) = when (reason) {
                    BlurReason.API_TOO_OLD -> Triple("Android 版本低於 12，無法模糊背後畫面。", null, null)
                    BlurReason.POWER_SAVE -> Triple("省電模式已開啟，關閉後即可使用。", Settings.ACTION_BATTERY_SAVER_SETTINGS, "電池設定")
                    BlurReason.WINDOW_BLURS_DISABLED -> Triple(
                        "開發人員選項的「允許視窗層級模糊處理」已關閉。",
                        Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, "開發人員選項",
                    )
                    BlurReason.REDUCE_TRANSPARENCY -> Triple(
                        "輔助功能「降低透明度和模糊效果」已開啟。",
                        Settings.ACTION_ACCESSIBILITY_SETTINGS, "輔助功能",
                    )
                    BlurReason.SYSTEM_DISABLED -> Triple(
                        "裝置廠商停用了 Android 的跨視窗模糊（Samsung 等廠牌常見）。",
                        null, null,
                    )
                }
                Text("• $text", style = MaterialTheme.typography.bodySmall)
                if (action != null && button != null) {
                    TextButton(onClick = { onOpenSettings(action) }) { Text("開啟$button") }
                }
            }
            if (status.samsungSupported && BlurReason.API_TOO_OLD !in status.reasons) {
                SwitchRow("使用 Samsung 模糊（實驗性）", settings.samsungBlur) { onChange(settings.copy(samsungBlur = it)) }
            }
            Text(
                when (method) {
                    BlurMethod.SAMSUNG -> "音量條會改用 Samsung 的模糊；若實際沒有模糊效果請告訴開發者。"
                    else -> "音量條目前使用半透明效果。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
            )
        }
    }
}



@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, (value, label) ->
            SegmentedButton(
                selected = value == selected,
                onClick = { onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                label = { Text(label, maxLines = 1) },
            )
        }
    }
}

@Composable
private fun SliderRow(
    label: String, value: String, current: Float,
    range: ClosedFloatingPointRange<Float>, steps: Int, onChange: (Float) -> Unit,
) {
    LabeledValue(label, value)
    Slider(value = current, onValueChange = onChange, valueRange = range, steps = steps)
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun StylePicker(selected: Style, onSelect: (Style) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(Style.entries.size) { i ->
            val style = Style.entries[i]
            val isSelected = style == selected
            OutlinedCard(
                onClick = { onSelect(style) },
                modifier = Modifier.width(108.dp),
                border = BorderStroke(
                    if (isSelected) 2.dp else 1.dp,
                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
            ) {
                Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    StyleThumb(style, Modifier.height(56.dp).fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    Text(StyleNames.of(style), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
    }
}

/** Tiny drawing of each style for the picker. */
@Composable
private fun StyleThumb(style: Style, modifier: Modifier) {
    val bg = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
    val accent = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    Canvas(modifier) {
        val cx = size.width / 2
        val cy = size.height / 2
        fun bar(left: Float, width: Float, fill: Float, h: Float, y: Float = cy, color: Color = track) {
            drawRoundRect(color, Offset(left, y - h / 2), Size(width, h), CornerRadius(h / 2))
            drawRoundRect(accent, Offset(left, y - h / 2), Size(width * fill, h), CornerRadius(h / 2))
        }
        when (style) {
            Style.CARD -> {
                val w = size.width * 0.9f
                val h = size.height * 0.42f
                drawRoundRect(bg, Offset(cx - w / 2, cy - h / 2), Size(w, h), CornerRadius(h / 2.5f))
                bar(cx - w / 2 + w * 0.12f, w * 0.76f, 0.6f, 4.dp.toPx())
            }
            Style.MINIMAL -> bar(size.width * 0.05f, size.width * 0.9f, 0.55f, 3.dp.toPx())
            Style.VERTICAL -> {
                val w = size.height * 0.36f
                val h = size.height
                drawRoundRect(bg, Offset(cx - w / 2, 0f), Size(w, h), CornerRadius(w / 2))
                val tw = 4.dp.toPx()
                val top = h * 0.15f
                val bottom = h * 0.85f
                drawRoundRect(track, Offset(cx - tw / 2, top), Size(tw, bottom - top), CornerRadius(tw / 2))
                drawRoundRect(accent, Offset(cx - tw / 2, top + (bottom - top) * 0.4f), Size(tw, (bottom - top) * 0.6f), CornerRadius(tw / 2))
            }
            Style.SEGMENTED -> {
                val w = size.width * 0.9f
                val h = size.height * 0.42f
                drawRoundRect(bg, Offset(cx - w / 2, cy - h / 2), Size(w, h), CornerRadius(h / 2.5f))
                val n = 6
                val gap = 2.dp.toPx()
                val left = cx - w / 2 + w * 0.1f
                val segW = (w * 0.8f - gap * (n - 1)) / n
                for (i in 0 until n) {
                    val c = if (i < 4) accent else track
                    drawRoundRect(c, Offset(left + i * (segW + gap), cy - 3.dp.toPx()), Size(segW, 6.dp.toPx()), CornerRadius(2.dp.toPx()))
                }
            }
            Style.RING -> {
                val side = size.height
                drawRoundRect(bg, Offset(cx - side / 2, 0f), Size(side, side), CornerRadius(side / 4))
                val r = side * 0.3f
                val stroke = Stroke(4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawCircle(track, r, Offset(cx, cy), style = stroke)
                drawArc(accent, -90f, 230f, false, Offset(cx - r, cy - r), Size(2 * r, 2 * r), style = stroke)
            }
            Style.ISLAND -> {
                val w = size.width * 0.8f
                val h = size.height * 0.34f
                drawRoundRect(Color.Black, Offset(cx - w / 2, cy - h / 2), Size(w, h), CornerRadius(h / 2))
                bar(cx - w / 2 + w * 0.18f, w * 0.64f, 0.5f, 3.dp.toPx(), color = Color.White.copy(alpha = 0.3f))
            }
            Style.BIG_NUMBER -> {
                val w = size.width * 0.8f
                val h = size.height
                drawRoundRect(bg, Offset(cx - w / 2, 0f), Size(w, h), CornerRadius(h / 4))
                val l = cx - w / 2 + w * 0.12f
                drawRoundRect(onSurface, Offset(l, h * 0.18f), Size(w * 0.18f, h * 0.38f), CornerRadius(3.dp.toPx()))
                drawRoundRect(onSurface, Offset(l + w * 0.22f, h * 0.18f), Size(w * 0.18f, h * 0.38f), CornerRadius(3.dp.toPx()))
                bar(l, w * 0.76f, 0.57f, 3.dp.toPx(), y = h * 0.75f)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorPicker(settings: OverlaySettings, hasSystemColors: Boolean, onChange: (OverlaySettings) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (hasSystemColors) {
            val scheme = MaterialTheme.colorScheme
            Swatch(
                brush = Brush.sweepGradient(listOf(scheme.primary, scheme.tertiary, scheme.secondary, scheme.primary)),
                selected = settings.useSystemColor,
                label = "系統主題色",
            ) { onChange(settings.copy(useSystemColor = true)) }
        }
        OverlaySettings.PALETTE.forEachIndexed { i, c ->
            Swatch(
                brush = Brush.linearGradient(listOf(Color(c), Color(c))),
                selected = !(settings.useSystemColor && hasSystemColors) && settings.colorIndex == i,
                label = null,
            ) { onChange(settings.copy(useSystemColor = false, colorIndex = i)) }
        }
    }
    if (hasSystemColors && settings.useSystemColor) {
        Text(
            "使用系統主題色（Material You），會跟著桌布配色變化。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Swatch(brush: Brush, selected: Boolean, label: String?, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(brush)
            .border(
                if (selected) 3.dp else 1.dp,
                if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                CircleShape,
            )
            .clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(Icons.Filled.Check, contentDescription = label, tint = Color.Black.copy(alpha = 0.7f))
    }
}

/** A phone outline with nine tap targets. */
@Composable
private fun PositionPicker(selected: Position, onSelect: (Position) -> Unit) {
    val rows = listOf(
        listOf(Position.TOP_LEFT, Position.TOP_CENTER, Position.TOP_RIGHT),
        listOf(Position.LEFT, Position.CENTER, Position.RIGHT),
        listOf(Position.BOTTOM_LEFT, Position.BOTTOM_CENTER, Position.BOTTOM_RIGHT),
    )
    val outline = MaterialTheme.colorScheme.outline
    val primary = MaterialTheme.colorScheme.primary
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .width(150.dp)
                .height(230.dp)
                .border(BorderStroke(2.dp, outline), RoundedCornerShape(24.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    row.forEach { pos ->
                        val isSelected = pos == selected
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable { onSelect(pos) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(Modifier.size(if (isSelected) 22.dp else 12.dp)) {
                                if (isSelected) drawCircle(color = primary, radius = size.minDimension / 2)
                                else drawCircle(color = outline, radius = size.minDimension / 2, style = Stroke(1.5.dp.toPx()))
                            }
                        }
                    }
                }
            }
        }
    }
}
