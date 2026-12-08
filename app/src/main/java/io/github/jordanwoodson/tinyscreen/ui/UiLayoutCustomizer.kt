package io.github.jordanwoodson.tinyscreen.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Tablet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jordanwoodson.tinyscreen.settings.AppSettings
import io.github.jordanwoodson.tinyscreen.settings.ChatBarPosition
import io.github.jordanwoodson.tinyscreen.settings.ChatDensity
import io.github.jordanwoodson.tinyscreen.settings.ChatSide
import io.github.jordanwoodson.tinyscreen.settings.CustomNormalUiPreset
import io.github.jordanwoodson.tinyscreen.settings.CustomUnfoldedUiPreset
import io.github.jordanwoodson.tinyscreen.settings.NormalUiConfig
import io.github.jordanwoodson.tinyscreen.settings.NormalUiPreset
import io.github.jordanwoodson.tinyscreen.settings.PortraitDetailsBar
import io.github.jordanwoodson.tinyscreen.settings.PortraitVideoSize
import io.github.jordanwoodson.tinyscreen.settings.UiMode
import io.github.jordanwoodson.tinyscreen.settings.UnfoldedArrangement
import io.github.jordanwoodson.tinyscreen.settings.UnfoldedUiConfig
import io.github.jordanwoodson.tinyscreen.settings.UnfoldedUiPreset
import io.github.jordanwoodson.tinyscreen.settings.UnfoldedVideoHeight
import kotlin.math.roundToInt

/**
 * Quick live sheet for switching and customizing UI layout presets in Normal (phone) or Unfolded mode.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UiLayoutSheet(
    settings: AppSettings,
    activeMode: UiMode,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onDismiss: () -> Unit,
    /** Status bar icons for what lies under the bar beside the sheet; null lets the sheet choose. */
    lightStatusBar: Boolean? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editingMode by rememberSaveable(activeMode) { mutableStateOf(activeMode) }
    var savingMode by remember { mutableStateOf<UiMode?>(null) }
    val surface = MaterialTheme.colorScheme.surface

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = surface,
        // Kept below the status bar so every icon in it sits over the same band
        modifier = if (lightStatusBar != null) Modifier.statusBarsPadding() else Modifier,
        properties = lightStatusBar?.let {
            ModalBottomSheetProperties(
                isAppearanceLightStatusBars = it,
                isAppearanceLightNavigationBars = surface.luminance() > 0.5f,
            )
        } ?: ModalBottomSheetDefaults.properties,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("UI layout & presets", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (editingMode == activeMode) "Changes apply live to this screen"
                        else "Editing ${editingMode.label.lowercase()} layout (applies when ${if (editingMode == UiMode.Unfolded) "unfolded" else "folded"})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, "Close")
                }
            }

            UiModeSelectorRow(
                selected = editingMode,
                activeMode = activeMode,
                onSelect = { editingMode = it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (editingMode == UiMode.Normal) {
                NormalUiPresetSection(
                    config = settings.normalUi,
                    customPresets = settings.customNormalUiPresets,
                    onApplyBuiltIn = { preset -> onChange { it.applyNormalUiPreset(preset) } },
                    onApplyCustom = { custom -> onChange { it.applyCustomNormalUiPreset(custom) } },
                    onDeleteCustom = { id -> onChange { it.withoutCustomNormalUiPreset(id) } },
                    onSaveCurrent = { savingMode = UiMode.Normal },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                NormalLayoutEditorRows(
                    config = settings.normalUi,
                    onUpdate = { update -> onChange { it.copy(normalUi = update(it.normalUi).sanitized()) } },
                )
            } else {
                UnfoldedUiPresetSection(
                    config = settings.unfoldedUi,
                    customPresets = settings.customUnfoldedUiPresets,
                    onApplyBuiltIn = { preset -> onChange { it.applyUnfoldedUiPreset(preset) } },
                    onApplyCustom = { custom -> onChange { it.applyCustomUnfoldedUiPreset(custom) } },
                    onDeleteCustom = { id -> onChange { it.withoutCustomUnfoldedUiPreset(id) } },
                    onSaveCurrent = { savingMode = UiMode.Unfolded },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                UnfoldedLayoutEditorRows(
                    config = settings.unfoldedUi,
                    onUpdate = { update -> onChange { it.copy(unfoldedUi = update(it.unfoldedUi).sanitized()) } },
                )
            }
        }
    }

    savingMode?.let { mode ->
        SaveUiPresetDialog(
            mode = mode,
            onDismiss = { savingMode = null },
            onSave = { name ->
                onChange {
                    if (mode == UiMode.Normal) it.withSavedNormalUiPreset(name)
                    else it.withSavedUnfoldedUiPreset(name)
                }
                savingMode = null
            },
        )
    }
}

@Composable
internal fun UiModeSelectorRow(
    selected: UiMode,
    activeMode: UiMode?,
    onSelect: (UiMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        UiMode.entries.forEach { mode ->
            val chosen = mode == selected
            val icon = if (mode == UiMode.Normal) Icons.Filled.Smartphone else Icons.Filled.Tablet
            val label = if (activeMode == mode) "${mode.label} · active" else mode.label
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (chosen) scheme.primaryContainer else Color.Transparent)
                    .border(
                        width = 1.dp,
                        color = if (chosen) scheme.primary else scheme.outlineVariant,
                        shape = RoundedCornerShape(10.dp),
                    )
                    .selectable(selected = chosen, role = Role.Tab) { onSelect(mode) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    icon,
                    null,
                    tint = if (chosen) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (chosen) scheme.onPrimaryContainer else scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NormalUiPresetSection(
    config: NormalUiConfig,
    customPresets: List<CustomNormalUiPreset>,
    onApplyBuiltIn: (NormalUiPreset) -> Unit,
    onApplyCustom: (CustomNormalUiPreset) -> Unit,
    onDeleteCustom: (String) -> Unit,
    onSaveCurrent: () -> Unit,
    horizontalScroll: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val matchedBuiltIn = NormalUiPreset.matching(config)
    val matchedCustom = if (matchedBuiltIn == null) {
        customPresets.firstOrNull { config.matchesPreset(it.config) }
    } else {
        null
    }
    val subtitle = when {
        matchedBuiltIn != null -> matchedBuiltIn.summary
        matchedCustom != null -> "Saved preset · ${config.videoSize.label} video, ${config.chatDensity.label.lowercase()} chat"
        else -> "Custom · ${config.videoSize.label} video, ${config.detailsBar.label.lowercase()} details, ${config.chatBarPosition.label.lowercase()} bar"
    }
    ListItem(
        headlineContent = { Text("Normal mode presets") },
        supportingContent = {
            Column {
                Text(subtitle)
                val cards: @Composable () -> Unit = {
                    NormalUiPreset.entries.forEach { preset ->
                        val chosen = matchedBuiltIn == preset
                        UiPresetCard(
                            label = preset.label,
                            selected = chosen,
                            onClick = { onApplyBuiltIn(preset) },
                            preview = { NormalLayoutSchematic(preset.config, chosen) },
                        )
                    }
                }
                if (horizontalScroll) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) { cards() }
                } else {
                    FlowRow(
                        Modifier.padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) { cards() }
                }
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    AssistChip(
                        onClick = onSaveCurrent,
                        shape = RoundedCornerShape(8.dp),
                        label = { Text("Save current") },
                        leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(FilterChipDefaults.IconSize)) },
                    )
                }
                if (customPresets.isNotEmpty()) {
                    Text(
                        "Saved normal presets",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                    )
                    customPresets.forEach { preset ->
                        val chosen = matchedCustom?.id == preset.id
                        SavedUiPresetRow(
                            name = preset.name,
                            selected = chosen,
                            onApply = { onApplyCustom(preset) },
                            onDelete = { onDeleteCustom(preset.id) },
                        )
                    }
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UnfoldedUiPresetSection(
    config: UnfoldedUiConfig,
    customPresets: List<CustomUnfoldedUiPreset>,
    onApplyBuiltIn: (UnfoldedUiPreset) -> Unit,
    onApplyCustom: (CustomUnfoldedUiPreset) -> Unit,
    onDeleteCustom: (String) -> Unit,
    onSaveCurrent: () -> Unit,
    horizontalScroll: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val matchedBuiltIn = UnfoldedUiPreset.matching(config)
    val matchedCustom = if (matchedBuiltIn == null) {
        customPresets.firstOrNull { config.matchesPreset(it.config) }
    } else {
        null
    }
    val subtitle = when {
        matchedBuiltIn != null -> matchedBuiltIn.summary
        matchedCustom != null -> "Saved preset · ${config.arrangement.label}, chat ${config.chatSide.label.lowercase()}"
        else -> "Custom · ${config.arrangement.label}, chat ${config.chatSide.label.lowercase()}, ${(config.chatWidthFraction * 100).roundToInt()}% width"
    }
    ListItem(
        headlineContent = { Text("Unfolded mode presets") },
        supportingContent = {
            Column {
                Text(subtitle)
                val cards: @Composable () -> Unit = {
                    UnfoldedUiPreset.entries.forEach { preset ->
                        val chosen = matchedBuiltIn == preset
                        UiPresetCard(
                            label = preset.label,
                            selected = chosen,
                            onClick = { onApplyBuiltIn(preset) },
                            preview = { UnfoldedLayoutSchematic(preset.config, chosen) },
                        )
                    }
                }
                if (horizontalScroll) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) { cards() }
                } else {
                    FlowRow(
                        Modifier.padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) { cards() }
                }
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    AssistChip(
                        onClick = onSaveCurrent,
                        shape = RoundedCornerShape(8.dp),
                        label = { Text("Save current") },
                        leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(FilterChipDefaults.IconSize)) },
                    )
                }
                if (customPresets.isNotEmpty()) {
                    Text(
                        "Saved unfolded presets",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                    )
                    customPresets.forEach { preset ->
                        val chosen = matchedCustom?.id == preset.id
                        SavedUiPresetRow(
                            name = preset.name,
                            selected = chosen,
                            onApply = { onApplyCustom(preset) },
                            onDelete = { onDeleteCustom(preset.id) },
                        )
                    }
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
private fun UiPresetCard(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    preview: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .width(96.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) scheme.primaryContainer else scheme.surfaceContainerLow)
            .border(
                width = 1.dp,
                color = if (selected) scheme.primary else scheme.outlineVariant,
                shape = RoundedCornerShape(10.dp),
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The check sits on the preview's corner so the name keeps the card's whole width
        Box {
            preview()
            if (selected) {
                Icon(
                    Icons.Filled.Check,
                    null,
                    tint = scheme.onPrimary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                        .size(14.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(scheme.primary)
                        .padding(2.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Miniature portrait phone wireframe showing video proportion, details/embeds strips and chat bar. */
@Composable
private fun NormalLayoutSchematic(config: NormalUiConfig, selected: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val videoColor = if (selected) scheme.primary else scheme.primary.copy(alpha = 0.7f)
    val stripColor = if (selected) scheme.onPrimaryContainer.copy(alpha = 0.25f) else scheme.surfaceContainerHighest
    val chatColor = if (selected) scheme.surface.copy(alpha = 0.65f) else scheme.surfaceContainerLowest
    val barColor = if (selected) scheme.primary.copy(alpha = 0.45f) else scheme.outline.copy(alpha = 0.45f)
    val videoWeight = when (config.videoSize) {
        PortraitVideoSize.Compact -> 0.26f
        PortraitVideoSize.Standard -> 0.36f
        PortraitVideoSize.Large -> 0.44f
    }
    Column(
        Modifier
            .size(width = 36.dp, height = 52.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(chatColor)
            .border(1.dp, if (selected) scheme.primary else scheme.outlineVariant, RoundedCornerShape(5.dp))
            .padding(2.dp),
        verticalArrangement = Arrangement.spacedBy(1.5.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .weight(videoWeight)
                .clip(RoundedCornerShape(2.dp))
                .background(videoColor),
        )
        if (config.detailsBar != PortraitDetailsBar.Hidden) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(if (config.detailsBar == PortraitDetailsBar.Expanded) 5.dp else 3.dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(stripColor),
            )
        }
        if (config.showTopEmbeds) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(stripColor.copy(alpha = 0.7f)),
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f - videoWeight),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            if (config.chatBarPosition == ChatBarPosition.Top) {
                Box(Modifier.fillMaxWidth().height(2.5.dp).background(barColor, RoundedCornerShape(1.dp)))
            } else {
                Spacer(Modifier.height(1.dp))
            }
            if (config.chatBarPosition == ChatBarPosition.Bottom) {
                Box(Modifier.fillMaxWidth().height(2.5.dp).background(barColor, RoundedCornerShape(1.dp)))
            }
        }
    }
}

/** Miniature unfolded inner-screen wireframe showing beside/stacked panes, chat side and details rail. */
@Composable
private fun UnfoldedLayoutSchematic(config: UnfoldedUiConfig, selected: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val videoColor = if (selected) scheme.primary else scheme.primary.copy(alpha = 0.7f)
    val detailsColor = if (selected) scheme.onPrimaryContainer.copy(alpha = 0.25f) else scheme.surfaceContainerHighest
    val chatColor = if (selected) scheme.surface.copy(alpha = 0.65f) else scheme.surfaceContainerLowest
    val barColor = if (selected) scheme.primary.copy(alpha = 0.45f) else scheme.outline.copy(alpha = 0.45f)
    val frameMod = Modifier
        .size(width = 54.dp, height = 46.dp)
        .clip(RoundedCornerShape(5.dp))
        .background(chatColor)
        .border(1.dp, if (selected) scheme.primary else scheme.outlineVariant, RoundedCornerShape(5.dp))
        .padding(2.dp)

    val chatBox: @Composable (Modifier) -> Unit = { mod ->
        Column(
            mod.clip(RoundedCornerShape(2.dp)).background(chatColor),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            if (config.chatBarPosition == ChatBarPosition.Top) {
                Box(Modifier.fillMaxWidth().height(3.dp).background(barColor, RoundedCornerShape(1.dp)))
            } else {
                Spacer(Modifier.height(1.dp))
            }
            if (config.chatBarPosition == ChatBarPosition.Bottom) {
                Box(Modifier.fillMaxWidth().height(3.dp).background(barColor, RoundedCornerShape(1.dp)))
            }
        }
    }

    if (config.arrangement == UnfoldedArrangement.Beside) {
        val chatW = config.chatWidthFraction.coerceIn(0.25f, 0.55f)
        val mainW = 1f - chatW
        Row(frameMod, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            val mainPane: @Composable () -> Unit = {
                Column(Modifier.weight(mainW).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val vWeight = when {
                        !config.showDetailsPane -> 1f
                        config.videoHeight == UnfoldedVideoHeight.Compact -> 0.44f
                        config.videoHeight == UnfoldedVideoHeight.Large -> 0.68f
                        else -> 0.55f
                    }
                    Box(Modifier.fillMaxWidth().weight(vWeight).clip(RoundedCornerShape(2.dp)).background(videoColor))
                    if (config.showDetailsPane) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .weight((1f - vWeight).coerceAtLeast(0.15f))
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (config.showBrowsePane) detailsColor else detailsColor.copy(alpha = 0.55f)),
                        )
                    }
                }
            }
            if (config.chatSide == ChatSide.Left) {
                chatBox(Modifier.weight(chatW).fillMaxHeight())
                mainPane()
            } else {
                mainPane()
                chatBox(Modifier.weight(chatW).fillMaxHeight())
            }
        }
    } else {
        val vWeight = when (config.videoHeight) {
            UnfoldedVideoHeight.Compact -> 0.40f
            UnfoldedVideoHeight.Standard -> 0.50f
            UnfoldedVideoHeight.Large -> 0.58f
        }
        Column(frameMod, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Box(Modifier.fillMaxWidth().weight(vWeight).clip(RoundedCornerShape(2.dp)).background(videoColor))
            Row(Modifier.fillMaxWidth().weight(1f - vWeight), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                if (config.showDetailsPane) {
                    val detW = config.detailsWidthFraction.coerceIn(0.25f, 0.45f)
                    val chatW = 1f - detW
                    if (config.chatSide == ChatSide.Left) {
                        chatBox(Modifier.weight(chatW).fillMaxHeight())
                        Box(Modifier.weight(detW).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(detailsColor))
                    } else {
                        Box(Modifier.weight(detW).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(detailsColor))
                        chatBox(Modifier.weight(chatW).fillMaxHeight())
                    }
                } else {
                    chatBox(Modifier.fillMaxSize())
                }
            }
        }
    }
}

@Composable
private fun SavedUiPresetRow(
    name: String,
    selected: Boolean,
    onApply: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(
            selected = selected,
            onClick = onApply,
            shape = RoundedCornerShape(8.dp),
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = scheme.primaryContainer,
                selectedLabelColor = scheme.onPrimaryContainer,
                selectedLeadingIconColor = scheme.onPrimaryContainer,
            ),
            border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = selected,
                borderColor = scheme.outlineVariant,
                selectedBorderColor = scheme.primary,
                selectedBorderWidth = 1.dp,
            ),
            label = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = if (selected) {
                { Icon(Icons.Filled.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
            } else {
                null
            },
        )
        Spacer(Modifier.width(4.dp))
        IconButton(onClick = onDelete) {
            Icon(Icons.Filled.Delete, "Delete $name", tint = scheme.onSurfaceVariant)
        }
    }
}

/** Customization controls for Normal (phone/cover) mode inside the quick sheet. */
@Composable
private fun NormalLayoutEditorRows(
    config: NormalUiConfig,
    onUpdate: ((NormalUiConfig) -> NormalUiConfig) -> Unit,
) {
    UiChipRow(
        title = "Portrait video size",
        subtitle = "Height of the player frame above chat",
        options = PortraitVideoSize.entries.map { it.label },
        selected = config.videoSize.label,
    ) { label ->
        PortraitVideoSize.entries.firstOrNull { it.label == label }?.let { v -> onUpdate { it.copy(videoSize = v) } }
    }
    UiChipRow(
        title = "Stream details bar",
        subtitle = "Title, badges and stream actions under the video",
        options = PortraitDetailsBar.entries.map { it.label },
        selected = config.detailsBar.label,
    ) { label ->
        PortraitDetailsBar.entries.firstOrNull { it.label == label }?.let { v -> onUpdate { it.copy(detailsBar = v) } }
    }
    UiChipRow(
        title = "Chat bar position",
        subtitle = "Place chat tabs and menu at the top or bottom of chat",
        options = ChatBarPosition.entries.map { it.label },
        selected = config.chatBarPosition.label,
    ) { label ->
        ChatBarPosition.entries.firstOrNull { it.label == label }?.let { v -> onUpdate { it.copy(chatBarPosition = v) } }
    }
    UiChipRow(
        title = "Chat density",
        subtitle = "Row padding and line spacing in chat",
        options = ChatDensity.entries.map { it.label },
        selected = config.chatDensity.label,
    ) { label ->
        ChatDensity.entries.firstOrNull { it.label == label }?.let { v -> onUpdate { it.copy(chatDensity = v) } }
    }
    UiToggleRow(
        title = "Show top embeds",
        subtitle = "Strip of streams chat is watching in portrait",
        checked = config.showTopEmbeds,
    ) { v -> onUpdate { it.copy(showTopEmbeds = v) } }
    UiToggleRow(
        title = "Inline chat bar buttons",
        subtitle = "Show Whispers, Users and Chat-only icons directly on the chat strip",
        checked = config.showInlineChatActions,
    ) { v -> onUpdate { it.copy(showInlineChatActions = v) } }
    UiToggleRow(
        title = "Show chat in landscape",
        subtitle = "Keep chat open beside the video when holding the phone sideways",
        checked = config.landscapeChatVisible,
    ) { v -> onUpdate { it.copy(landscapeChatVisible = v) } }
    UiChipRow(
        title = "Landscape chat side",
        subtitle = "Which side chat sits on when sideways",
        options = ChatSide.entries.map { it.label },
        selected = config.landscapeChatSide.label,
    ) { label ->
        ChatSide.entries.firstOrNull { it.label == label }?.let { v -> onUpdate { it.copy(landscapeChatSide = v) } }
    }
    UiSliderRow(
        title = "Landscape chat width",
        value = config.landscapeChatWidthFraction,
        valueRange = 0.20f..0.60f,
        onCommit = { f -> onUpdate { it.copy(landscapeChatWidthFraction = f) } },
    )
    UiToggleRow(
        title = "Top embeds in landscape",
        subtitle = "Show the top embeds strip above chat in landscape",
        checked = config.landscapeShowTopEmbeds,
    ) { v -> onUpdate { it.copy(landscapeShowTopEmbeds = v) } }
    UiToggleRow(
        title = "Stream details in tall landscape",
        subtitle = "Show stream controls under the video when height allows",
        checked = config.landscapeShowControls,
    ) { v -> onUpdate { it.copy(landscapeShowControls = v) } }
}

/** Customization controls for Unfolded (inner screen/tablet) mode inside the quick sheet. */
@Composable
private fun UnfoldedLayoutEditorRows(
    config: UnfoldedUiConfig,
    onUpdate: ((UnfoldedUiConfig) -> UnfoldedUiConfig) -> Unit,
) {
    UiChipRow(
        title = "Unfolded layout",
        subtitle = "Place chat beside the video or stack full-width video on top",
        options = UnfoldedArrangement.entries.map { it.label },
        selected = config.arrangement.label,
    ) { label ->
        UnfoldedArrangement.entries.firstOrNull { it.label == label }?.let { v -> onUpdate { it.copy(arrangement = v) } }
    }
    // Stacked Theater has no side column, so the side only matters beside the video or the details rail
    if (config.arrangement == UnfoldedArrangement.Beside || config.showDetailsPane) {
        UiChipRow(
            title = "Chat side",
            subtitle = "Which side chat sits on in side-by-side and stacked layouts",
            options = ChatSide.entries.map { it.label },
            selected = config.chatSide.label,
        ) { label ->
            ChatSide.entries.firstOrNull { it.label == label }?.let { v -> onUpdate { it.copy(chatSide = v) } }
        }
    }
    if (config.arrangement == UnfoldedArrangement.Beside) {
        // The range the layout can really draw on this window: chat and video keep their minimum widths
        val window = LocalConfiguration.current
        val widthRange = if (window.smallestScreenWidthDp >= 600) {
            besideChatWidthRange(window.screenWidthDp.toFloat())
        } else {
            0.22f..0.62f
        }
        if (widthRange != null) {
            UiSliderRow(
                title = "Chat column width",
                value = config.chatWidthFraction,
                valueRange = widthRange,
                onCommit = { f -> onUpdate { it.copy(chatWidthFraction = f) } },
            )
        }
    } else if (config.showDetailsPane) {
        UiSliderRow(
            title = "Details rail width",
            value = config.detailsWidthFraction,
            valueRange = 0.24f..0.46f,
            onCommit = { f -> onUpdate { it.copy(detailsWidthFraction = f) } },
        )
    }
    UiChipRow(
        title = "Video height",
        subtitle = "Relative video size when sharing space with details or stacked chat",
        options = UnfoldedVideoHeight.entries.map { it.label },
        selected = config.videoHeight.label,
    ) { label ->
        UnfoldedVideoHeight.entries.firstOrNull { it.label == label }?.let { v -> onUpdate { it.copy(videoHeight = v) } }
    }
    UiToggleRow(
        title = "Show details & browse pane",
        subtitle = "Off gives pure video + chat (Theater / Cinema split)",
        checked = config.showDetailsPane,
    ) { v -> onUpdate { it.copy(showDetailsPane = v) } }
    if (config.showDetailsPane) {
        UiToggleRow(
            title = "Show embeds & VODs grid",
            subtitle = "Keep the browse list visible under stream details",
            checked = config.showBrowsePane,
        ) { v -> onUpdate { it.copy(showBrowsePane = v) } }
        if (config.showBrowsePane) {
            UiToggleRow(
                title = "Show top embeds",
                subtitle = "The list of streams chat is watching",
                checked = config.showTopEmbeds,
            ) { v -> onUpdate { it.copy(showTopEmbeds = v) } }
        }
    }
    UiChipRow(
        title = "Chat bar position",
        subtitle = "Place chat tabs and menu at the top or bottom of chat",
        options = ChatBarPosition.entries.map { it.label },
        selected = config.chatBarPosition.label,
    ) { label ->
        ChatBarPosition.entries.firstOrNull { it.label == label }?.let { v -> onUpdate { it.copy(chatBarPosition = v) } }
    }
    UiChipRow(
        title = "Chat density",
        subtitle = "Row padding and line spacing in unfolded chat",
        options = ChatDensity.entries.map { it.label },
        selected = config.chatDensity.label,
    ) { label ->
        ChatDensity.entries.firstOrNull { it.label == label }?.let { v -> onUpdate { it.copy(chatDensity = v) } }
    }
    UiToggleRow(
        title = "Inline chat bar buttons",
        subtitle = "Show Whispers and Users icons directly on the chat strip",
        checked = config.showInlineChatActions,
    ) { v -> onUpdate { it.copy(showInlineChatActions = v) } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UiChipRow(
    title: String,
    subtitle: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = {
            Column {
                Text(subtitle)
                FlowRow(
                    modifier = Modifier.padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    options.forEach { option ->
                        val chosen = option == selected
                        FilterChip(
                            selected = chosen,
                            onClick = { onSelect(option) },
                            shape = RoundedCornerShape(8.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = scheme.primaryContainer,
                                selectedLabelColor = scheme.onPrimaryContainer,
                                selectedLeadingIconColor = scheme.onPrimaryContainer,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = chosen,
                                borderColor = scheme.outlineVariant,
                                selectedBorderColor = scheme.primary,
                                selectedBorderWidth = 1.dp,
                            ),
                            label = { Text(option) },
                            leadingIcon = if (chosen) {
                                { Icon(Icons.Filled.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
internal fun UiToggleRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
    )
}

@Composable
internal fun UiSliderRow(
    title: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onCommit: (Float) -> Unit,
) {
    var current by remember(value) { mutableFloatStateOf(value.coerceIn(valueRange)) }
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = {
            Slider(
                value = current,
                onValueChange = { current = it },
                onValueChangeFinished = { onCommit(current) },
                valueRange = valueRange,
                modifier = Modifier.semantics { contentDescription = title },
            )
        },
        trailingContent = { Text("${(current * 100).roundToInt()}%", fontSize = 13.sp) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
internal fun SaveUiPresetDialog(
    mode: UiMode,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var presetName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save ${if (mode == UiMode.Normal) "normal" else "unfolded"} layout preset") },
        text = {
            OutlinedTextField(
                value = presetName,
                onValueChange = { presetName = it },
                label = { Text("Preset name") },
                placeholder = {
                    Text(if (mode == UiMode.Normal) "e.g. Commute, Cover chat" else "e.g. Desk split, Couch theater")
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                enabled = presetName.isNotBlank(),
                onClick = { onSave(presetName) },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
