package com.volumeregulator.tv

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Switch
import androidx.tv.material3.Text

/**
 * Building blocks of the TV settings, designed for the remote:
 * - value / choice rows change with ◀ ▶ while focused (no extra screen),
 * - OK toggles switches, cycles choices or runs actions,
 * - focus is shown by tv-material's scale + highlight.
 */

/** Left / right on a focused row adjusts it instead of moving focus. */
private fun Modifier.leftRight(onLeft: () -> Unit, onRight: () -> Unit): Modifier =
    onPreviewKeyEvent { e ->
        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when (e.key) {
            Key.DirectionLeft -> { onLeft(); true }
            Key.DirectionRight -> { onRight(); true }
            else -> false
        }
    }

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvValueRow(
    label: String,
    value: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    enabled: Boolean = true,
    /** OK action; defaults to increasing the value. */
    onClick: (() -> Unit)? = null,
) {
    ListItem(
        selected = false,
        enabled = enabled,
        onClick = onClick ?: onIncrease,
        modifier = modifier.leftRight(onDecrease, onIncrease),
        headlineContent = { Text(label) },
        supportingContent = supporting?.let { { Text(it) } },
        trailingContent = { Arrows(value) },
        colors = rowColors(),
    )
}

/** Choice row: ◀ ▶ pick the previous / next option, OK the next one. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun <T> TvChoiceRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
) {
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    fun pick(delta: Int) = onSelect(options[(index + delta).mod(options.size)].first)
    ListItem(
        selected = false,
        onClick = { pick(1) },
        modifier = modifier.leftRight({ pick(-1) }, { pick(1) }),
        headlineContent = { Text(label) },
        supportingContent = supporting?.let { { Text(it) } },
        trailingContent = { Arrows(options[index].second) },
        colors = rowColors(),
    )
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvSwitchRow(
    label: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
) {
    ListItem(
        selected = false,
        onClick = { onToggle(!checked) },
        modifier = modifier,
        headlineContent = { Text(label) },
        supportingContent = supporting?.let { { Text(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        colors = rowColors(),
    )
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvActionRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    trailing: String? = "›",
    enabled: Boolean = true,
) {
    ListItem(
        selected = false,
        enabled = enabled,
        onClick = onClick,
        modifier = modifier,
        headlineContent = { Text(label) },
        supportingContent = supporting?.let { { Text(it) } },
        trailingContent = trailing?.let {
            { Text(it, style = if (it == "›") MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelLarge) }
        },
        colors = rowColors(),
    )
}

@Composable
private fun Arrows(value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("◀", color = LocalContentColor.current.copy(alpha = 0.5f))
        Spacer(Modifier.width(12.dp))
        Text(value, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 4.dp))
        Spacer(Modifier.width(12.dp))
        Text("▶", color = LocalContentColor.current.copy(alpha = 0.5f))
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun rowColors() = ListItemDefaults.colors(
    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
    focusedContainerColor = MaterialTheme.colorScheme.inverseSurface,
    focusedContentColor = MaterialTheme.colorScheme.inverseOnSurface,
)
