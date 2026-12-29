/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.ui.screens.content.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.nonInteractiveScrollbar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.renderer.ConfigurableRenderer
import com.movtery.zalithlauncher.game.renderer.Renderers
import com.movtery.zalithlauncher.game.renderer.config.ChoicePresentation
import com.movtery.zalithlauncher.game.renderer.config.ConfigConfirmation
import com.movtery.zalithlauncher.game.renderer.config.ConfigConfirmationContext
import com.movtery.zalithlauncher.game.renderer.config.ConfigEntryState
import com.movtery.zalithlauncher.game.renderer.config.ConfigScalar
import com.movtery.zalithlauncher.game.renderer.config.ConfigText
import com.movtery.zalithlauncher.game.renderer.config.GlobalRendererConfigStore
import com.movtery.zalithlauncher.game.renderer.config.NumberEntry
import com.movtery.zalithlauncher.game.renderer.config.NumberSliderGesture
import com.movtery.zalithlauncher.game.renderer.config.OrderedChoiceEntry
import com.movtery.zalithlauncher.game.renderer.config.RendererConfigSession
import com.movtery.zalithlauncher.game.renderer.config.SingleChoiceEntry
import com.movtery.zalithlauncher.game.renderer.config.SwitchEntry
import com.movtery.zalithlauncher.game.renderer.config.TextEntry
import com.movtery.zalithlauncher.game.renderer.config.VersionRendererConfigStore
import com.movtery.zalithlauncher.ui.components.AppDialog
import com.movtery.zalithlauncher.ui.components.DefaultSwitch
import com.movtery.zalithlauncher.ui.components.ImePanContainer
import com.movtery.zalithlauncher.ui.components.LittleTextLabel
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.components.OwnOutlinedTextField
import com.movtery.zalithlauncher.ui.components.SimpleAlertDialog
import com.movtery.zalithlauncher.ui.components.SimpleListItem
import com.movtery.zalithlauncher.ui.components.SimpleTextSlider
import com.movtery.zalithlauncher.ui.components.SingleLineTextCheck
import com.movtery.zalithlauncher.ui.components.TitleAndSummary
import com.movtery.zalithlauncher.ui.components.fadeEdge
import com.movtery.zalithlauncher.ui.components.rememberDialogMaxHeight
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.CardPosition
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.rememberSettingsCardShape
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.itemColor
import com.movtery.zalithlauncher.ui.theme.onCardColor
import com.movtery.zalithlauncher.ui.theme.onItemColor
import com.movtery.zalithlauncher.utils.animation.getAnimateTween
import com.movtery.zalithlauncher.utils.getGpuRenderer
import com.movtery.zalithlauncher.utils.platform.getTotalMemory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import sh.calvin.reorderable.ReorderableColumn
import java.io.File

private data class GpuQueryState(
    val loaded: Boolean,
    val renderer: String? = null
)

private data class PendingConfigChange(
    val state: ConfigEntryState,
    val newValue: ConfigScalar,
    val confirmation: ConfigConfirmation
)

/**
 * 统一的渲染器配置对话框
 */
@Composable
fun RendererConfigDialog(
    renderer: ConfigurableRenderer,
    versionFolder: File? = null,
    onDismissRequest: () -> Unit
) {
    val rendererId = renderer.getUniqueIdentifier()
    val needsGpuRenderer = renderer.configSpec.entries.any {
        it.confirmation?.requiresGpuRenderer == true
    }
    val gpuQueryState = produceState(GpuQueryState(loaded = !needsGpuRenderer), renderer) {
        if (needsGpuRenderer) {
            val rendererName = withContext(Dispatchers.IO) { getGpuRenderer() }
            value = GpuQueryState(loaded = true, renderer = rendererName)
        }
    }
    val sessionState = produceState<RendererConfigSession?>(null, renderer, versionFolder) {
        value = withContext(Dispatchers.IO) {
            GlobalRendererConfigStore.migrateLegacy(rendererId, renderer.legacyConfigKeys)
            val versionStore = versionFolder?.let {
                VersionRendererConfigStore(it, Renderers.getLegacyRendererIds())
            }
            RendererConfigSession(
                rendererId = rendererId,
                spec = renderer.configSpec,
                localStore = versionStore ?: GlobalRendererConfigStore
            )
        }
    }
    val session = sessionState.value ?: return
    val confirmationContext = ConfigConfirmationContext(gpuQueryState.value.renderer)
    var pendingChange by remember(session) { mutableStateOf<PendingConfigChange?>(null) }
    var pendingGpuChange by remember(session) { mutableStateOf<PendingConfigChange?>(null) }
    var showResetDialog by remember { mutableStateOf(false) }

    fun requestValueChange(state: ConfigEntryState, newValue: ConfigScalar) {
        val coercedValue = state.entry.coerce(newValue)
        if (coercedValue == state.value) return
        val confirmation = state.entry.confirmation
        if (
            confirmation?.requiresGpuRenderer == true &&
            confirmation.gpuRendererRequired(coercedValue) &&
            !gpuQueryState.value.loaded
        ) {
            pendingGpuChange = PendingConfigChange(state, coercedValue, confirmation)
            return
        }
        if (pendingGpuChange?.state === state) pendingGpuChange = null
        if (confirmation?.shouldConfirm(state.value, coercedValue, confirmationContext) == true) {
            pendingChange = PendingConfigChange(state, coercedValue, confirmation)
        } else {
            state.saveValue(coercedValue)
        }
    }

    LaunchedEffect(gpuQueryState.value.loaded) {
        if (gpuQueryState.value.loaded) {
            pendingGpuChange?.let { change ->
                pendingGpuChange = null
                requestValueChange(change.state, change.newValue)
            }
        }
    }

    DisposableEffect(session) {
        onDispose {
            if (session.isModified()) {
                session.save()
            }
        }
    }

    AppDialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ImePanContainer(
            modifier = Modifier
                .fillMaxWidth(0.6f)
                .heightIn(max = rememberDialogMaxHeight())
                .fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .padding(all = 3.dp)
                    .heightIn(max = (maxHeight - 6.dp).coerceAtMost(rememberDialogMaxHeight()))
                    .wrapContentHeight(),
                shadowElevation = 3.dp,
                color = cardColor(false),
                contentColor = onCardColor(),
                shape = MaterialTheme.shapes.extraLarge
            ) {
                Column(
                    modifier = Modifier.padding(all = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    MarqueeText(
                        text = stringResource(R.string.settings_renderer_config_title),
                        style = MaterialTheme.typography.titleMedium
                    )

                    val scrollState = rememberLazyListState()
                    LazyColumn(
                        modifier = Modifier
                            .fadeEdge(state = scrollState)
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .nonInteractiveScrollbar(
                                state = scrollState.scrollIndicatorState!!,
                                orientation = Orientation.Vertical,
                            ),
                        state = scrollState,
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        itemsIndexed(
                            items = session.states,
                            key = { _, state -> state.entry.id },
                            contentType = { _, state -> state.entry::class }
                        ) { index, state ->
                            val position = when {
                                session.states.size == 1 -> CardPosition.Single
                                index == 0 -> CardPosition.Top
                                index == session.states.lastIndex -> CardPosition.Bottom
                                else -> CardPosition.Middle
                            }
                            when (state.entry) {
                                is SwitchEntry -> SwitchConfigItem(
                                    state = state,
                                    position = position,
                                    versionConfig = versionFolder != null,
                                    onValueChange = ::requestValueChange
                                )
                                is SingleChoiceEntry -> ChoiceConfigItem(
                                    state = state,
                                    position = position,
                                    versionConfig = versionFolder != null,
                                    onValueChange = ::requestValueChange
                                )
                                is OrderedChoiceEntry -> OrderedChoiceConfigItem(
                                    state = state,
                                    position = position,
                                    versionConfig = versionFolder != null
                                )
                                is NumberEntry -> NumberConfigItem(state, position, versionFolder != null)
                                is TextEntry -> TextConfigItem(state, position)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        FilledTonalButton(
                            onClick = { showResetDialog = true },
                            enabled = session.hasOverrides
                        ) {
                            MarqueeText(
                                text = stringResource(
                                    if (versionFolder != null) R.string.versions_config_renderer_reset_global
                                    else R.string.generic_reset
                                )
                            )
                        }
                        Button(onClick = onDismissRequest) {
                            MarqueeText(text = stringResource(R.string.generic_close))
                        }
                    }
                }
            }
        }
    }

    if (showResetDialog) {
        SimpleAlertDialog(
            title = stringResource(R.string.generic_reset),
            text = stringResource(
                if (versionFolder != null) R.string.versions_config_renderer_reset_global_message
                else R.string.settings_renderer_config_reset_message,
                renderer.getRendererName()
            ),
            onConfirm = {
                pendingGpuChange = null
                session.resetAll()
                showResetDialog = false
            },
            onDismiss = {
                showResetDialog = false
            }
        )
    }

    pendingChange?.let { change ->
        val confirmation = change.confirmation
        var remainingSeconds by remember(change) { mutableIntStateOf(confirmation.countdownSeconds) }
        LaunchedEffect(change) {
            while (remainingSeconds > 0) {
                delay(1000)
                remainingSeconds--
            }
        }
        SimpleAlertDialog(
            title = stringResource(confirmation.title ?: R.string.generic_warning),
            text = {
                val message = stringResource(confirmation.message)
                if (confirmation.html) {
                    Text(text = AnnotatedString.fromHtml(message))
                } else {
                    Text(text = message)
                }
            },
            confirmText = if (remainingSeconds > 0) {
                stringResource(R.string.renderer_config_confirm_countdown, remainingSeconds)
            } else {
                stringResource(confirmation.confirmText ?: R.string.generic_confirm)
            },
            confirmEnabled = remainingSeconds == 0,
            onConfirm = {
                change.state.saveValue(change.newValue)
                pendingChange = null
            },
            onCancel = { pendingChange = null },
            onDismissRequest = { pendingChange = null }
        )
    }
}

@Composable
private fun DialogItemLayout(
    position: CardPosition,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = rememberSettingsCardShape(position),
        color = itemColor(false),
        contentColor = onItemColor()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content
        )
    }
}

@Composable
private fun ConfigText.resolve(): String = when (this) {
    is ConfigText.Resource -> stringResource(resId)
    is ConfigText.Dynamic -> value
}

@Composable
private fun EntryHeader(state: ConfigEntryState, modifier: Modifier = Modifier) {
    TitleAndSummary(
        modifier = modifier,
        title = state.entry.title?.resolve() ?: state.entry.id,
        summary = state.entry.description?.resolve()
    )
}

@Composable
private fun ResetEntryButton(state: ConfigEntryState, versionConfig: Boolean = false) {
    val entry = state.entry
    if (entry is OrderedChoiceEntry && entry.inheritFrom != null) {
        if (state.enabled == true && !state.isUsingDefaultValue()) {
            IconButton(onClick = state::restoreDefaultValue) {
                Icon(
                    painter = painterResource(R.drawable.ic_undo),
                    contentDescription = stringResource(R.string.renderer_config_mg_multidraw_restore_order)
                )
            }
        }
        if (versionConfig && state.isOverridden) {
            IconButton(onClick = state::reset) {
                Icon(
                    painter = painterResource(R.drawable.ic_link),
                    contentDescription = stringResource(R.string.generic_follow_global)
                )
            }
        } else if (!versionConfig && state.enabled != true && state.isOverridden) {
            IconButton(onClick = state::reset) {
                Icon(
                    painter = painterResource(R.drawable.ic_refresh),
                    contentDescription = stringResource(R.string.generic_reset)
                )
            }
        }
    } else if (state.isOverridden) {
        IconButton(onClick = state::reset) {
            Icon(
                painter = painterResource(R.drawable.ic_refresh),
                contentDescription = stringResource(R.string.generic_reset)
            )
        }
    }
}

@Composable
private fun SwitchConfigItem(
    state: ConfigEntryState,
    position: CardPosition,
    versionConfig: Boolean,
    onValueChange: (ConfigEntryState, ConfigScalar) -> Unit
) {
    val entry = state.entry as SwitchEntry
    val logicalValue = (state.value as? ConfigScalar.BooleanValue)?.value == true
    val checked = if (entry.inverted) !logicalValue else logicalValue

    fun changeChecked(newChecked: Boolean) {
        val newLogicalValue = if (entry.inverted) !newChecked else newChecked
        onValueChange(state, ConfigScalar.BooleanValue(newLogicalValue))
    }

    DialogItemLayout(position) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { changeChecked(!checked) }
                .padding(all = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EntryHeader(
                modifier = Modifier.weight(1f),
                state = state,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ResetEntryButton(
                    state = state,
                    versionConfig = versionConfig,
                )

                DefaultSwitch(
                    checked = checked,
                    onCheckedChange = ::changeChecked
                )
            }
        }
    }
}

@Composable
private fun ChoiceConfigItem(
    state: ConfigEntryState,
    position: CardPosition,
    versionConfig: Boolean,
    onValueChange: (ConfigEntryState, ConfigScalar) -> Unit
) {
    val entry = state.entry as SingleChoiceEntry
    val toggle = entry.presentation as? ChoicePresentation.Toggle
    if (toggle != null) {
        ToggleChoiceConfigItem(
            state = state,
            toggle = toggle,
            position = position,
            versionConfig = versionConfig,
            onValueChange = onValueChange
        )
        return
    }
    val hasCheckbox = entry.defaultEnabled != null
    val enabled = !hasCheckbox || state.enabled == true
    var expanded by remember { mutableStateOf(false) }
    val selected = entry.options.find { it.value.asString() == state.value.asString() }

    DialogItemLayout(position) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled) { expanded = !expanded }
                .padding(all = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasCheckbox) {
                Checkbox(
                    checked = enabled,
                    onCheckedChange = {
                        state.saveEnabled(it)
                        if (!it) expanded = false
                    }
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                EntryHeader(state)

                LittleTextLabel(
                    modifier = Modifier.alpha(if (enabled) 1f else 0.38f),
                    text = selected?.label?.resolve() ?: state.value.asString(),
                    textStyle = MaterialTheme.typography.labelSmall,
                )
            }

            ResetEntryButton(
                state = state,
                versionConfig = versionConfig,
            )

            val rotation by animateFloatAsState(
                targetValue = if (expanded) -180f else 0f,
                animationSpec = getAnimateTween()
            )
            IconButton(
                modifier = Modifier.rotate(rotation),
                enabled = enabled,
                onClick = { expanded = !expanded }
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_drop_down_rounded),
                    contentDescription = stringResource(
                        if (expanded) R.string.generic_collapse else R.string.generic_expand
                    )
                )
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(animationSpec = getAnimateTween()),
            exit = shrinkVertically(animationSpec = getAnimateTween()) + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
            ) {
                entry.options.forEach { option ->
                    SimpleListItem(
                        modifier = Modifier.fillMaxWidth(),
                        selected = option.value.asString() == state.value.asString(),
                        itemName = option.label?.resolve() ?: option.value.asString(),
                        onClick = {
                            onValueChange(state, option.value)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ToggleChoiceConfigItem(
    state: ConfigEntryState,
    toggle: ChoicePresentation.Toggle,
    position: CardPosition,
    versionConfig: Boolean,
    onValueChange: (ConfigEntryState, ConfigScalar) -> Unit
) {
    val checked = (state.value.asString().toIntOrNull() ?: 0) != 0

    fun changeChecked(newChecked: Boolean) {
        val value = if (newChecked) toggle.enabledValue else toggle.disabledValue
        onValueChange(state, ConfigScalar.IntValue(value))
    }

    DialogItemLayout(position) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { changeChecked(!checked) }
                .padding(all = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EntryHeader(
                modifier = Modifier.weight(1f),
                state = state,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                ResetEntryButton(
                    state = state,
                    versionConfig = versionConfig,
                )

                DefaultSwitch(
                    checked = checked,
                    onCheckedChange = ::changeChecked
                )
            }
        }
    }
}

@Composable
private fun OrderedChoiceConfigItem(
    state: ConfigEntryState,
    position: CardPosition,
    versionConfig: Boolean
) {
    val entry = state.entry as OrderedChoiceEntry
    val hasCheckbox = entry.defaultEnabled != null
    val enabled = !hasCheckbox || state.enabled == true
    var expanded by remember { mutableStateOf(false) }
    val options = entry.options.associateBy { it.value.asString() }
    // 按值字符串记住列表实例，避免重组时重建 ReorderableColumn 的拖动状态
    val orderedValue = state.value.asString()
    val orderedOptions = remember(orderedValue) {
        orderedValue.split(',').mapNotNull(options::get).distinct()
    }

    DialogItemLayout(position) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled) { expanded = !expanded }
                .padding(all = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasCheckbox) {
                Checkbox(
                    checked = enabled,
                    onCheckedChange = {
                        state.saveEnabled(it)
                        if (!it) expanded = false
                    }
                )
            }
            EntryHeader(
                modifier = Modifier.weight(1f),
                state = state,
            )
            ResetEntryButton(
                state = state,
                versionConfig = versionConfig
            )

            val rotation by animateFloatAsState(
                targetValue = if (expanded) -180f else 0f,
                animationSpec = getAnimateTween()
            )
            IconButton(
                modifier = Modifier.rotate(rotation),
                enabled = enabled,
                onClick = { expanded = !expanded }
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_drop_down_rounded),
                    contentDescription = stringResource(
                        if (expanded) R.string.generic_collapse else R.string.generic_expand
                    )
                )
            }
        }

        AnimatedVisibility(
            visible = expanded && enabled,
            enter = expandVertically(animationSpec = getAnimateTween()),
            exit = shrinkVertically(animationSpec = getAnimateTween()) + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
            ) {
                ReorderableColumn(
                    list = orderedOptions,
                    onSettle = { fromIndex, toIndex ->
                        val keys = orderedOptions.map { it.value.asString() }.toMutableList()
                        keys.add(toIndex, keys.removeAt(fromIndex))
                        state.saveValue(ConfigScalar.StringValue(keys.joinToString(",")))
                    }
                ) { index, option, isDragging ->
                    key(option.value.asString()) {
                        ReorderableItem(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val elevation by animateDpAsState(if (isDragging) 4.dp else 0.dp)
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                color = itemColor(false),
                                contentColor = onItemColor(),
                                shadowElevation = elevation,
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                        text = "${index + 1}.",
                                        style = MaterialTheme.typography.labelMedium
                                    )

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = option.label?.resolve() ?: option.value.asString(),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        option.description?.let {
                                            Text(
                                                text = it.resolve(),
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.alpha(0.7f)
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier
                                            .draggableHandle()
                                            .fillMaxHeight()
                                            .clip(CircleShape),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            modifier = Modifier.padding(all = 4.dp),
                                            painter = painterResource(R.drawable.ic_drag_handle),
                                            contentDescription = null
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TextConfigItem(state: ConfigEntryState, position: CardPosition) {
    DialogItemLayout(position) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(all = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EntryHeader(
                    modifier = Modifier.weight(1f),
                    state = state,
                )
                ResetEntryButton(state)
            }

            val text = state.value.asString()
            SingleLineTextCheck(
                text = text,
                onSingleLined = { state.saveValue(ConfigScalar.StringValue(it)) }
            )

            OwnOutlinedTextField(
                modifier = Modifier.fillMaxWidth(),
                value = text,
                textStyle = MaterialTheme.typography.labelMedium,
                onValueChange = { state.saveValue(ConfigScalar.StringValue(it)) },
                singleLine = true,
                shape = MaterialTheme.shapes.large
            )
        }
    }
}

@Composable
private fun NumberConfigItem(state: ConfigEntryState, position: CardPosition, versionConfig: Boolean) {
    val entry = state.entry as NumberEntry
    if (entry.slider != null) {
        SliderNumberConfigItem(state, entry, position, versionConfig)
        return
    }
    var text by remember(state.value, state.isOverridden) { mutableStateOf(state.value.asString()) }
    val parsed = entry.parse(text)

    DialogItemLayout(position) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(all = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EntryHeader(
                    modifier = Modifier.weight(1f),
                    state = state,
                )
                ResetEntryButton(
                    state = state,
                    versionConfig = versionConfig
                )
            }

            OwnOutlinedTextField(
                modifier = Modifier.fillMaxWidth(),
                value = text,
                textStyle = MaterialTheme.typography.labelMedium,
                onValueChange = {
                    text = it
                    entry.parse(it)?.let(state::saveValue)
                },
                singleLine = true,
                isError = parsed == null,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (entry.integerOnly) KeyboardType.Number else KeyboardType.Decimal,
                    imeAction = ImeAction.Done
                ),
                shape = MaterialTheme.shapes.large
            )
        }
    }
}

@Composable
private fun SliderNumberConfigItem(
    state: ConfigEntryState,
    entry: NumberEntry,
    position: CardPosition,
    versionConfig: Boolean
) {
    val slider = requireNotNull(entry.slider)
    val mapping = slider.mapping
    val context = LocalContext.current
    val totalRamBytes by produceState(0L, context, entry.id) {
        value = withContext(Dispatchers.IO) { getTotalMemory(context) }
    }
    val currentValue = state.value.asString().toIntOrNull() ?: -1
    val gesture = remember(state, totalRamBytes) { NumberSliderGesture(mapping, totalRamBytes) }
    var gestureRevision by remember(state) { mutableIntStateOf(0) }
    val currentPosition = gestureRevision.let { gesture.positionFor(currentValue) }
    val disabledText = stringResource(slider.disabledText)
    val suffix = slider.suffix?.let { " $it" }.orEmpty()

    DialogItemLayout(position) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(all = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EntryHeader(
                    modifier = Modifier.weight(1f),
                    state = state,
                )
                ResetEntryButton(
                    state = state,
                    versionConfig = versionConfig
                )
            }
            SimpleTextSlider(
                modifier = Modifier.fillMaxWidth(),
                value = currentPosition,
                valueRange = mapping.positionRange,
                steps = mapping.steps,
                onValueChange = { newPosition ->
                    state.saveValue(ConfigScalar.IntValue(gesture.onPositionChange(newPosition, currentValue)))
                },
                onValueChangeFinished = {
                    gesture.finish()
                    gestureRevision++
                },
                valueText = { sliderPosition ->
                    val value = gesture.valueAt(sliderPosition, currentValue)
                    if (value > 0) "$value$suffix" else disabledText
                }
            )
        }
    }
}
