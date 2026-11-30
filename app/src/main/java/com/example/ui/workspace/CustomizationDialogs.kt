package com.example.ui.workspace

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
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
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.cad.model.CustomCommandAlias
import com.example.cad.model.CustomToolPreference
import com.example.cad.model.ShortcutBinding
import com.example.cad.model.ThreeFingerTapAction
import com.example.cad.model.TouchDoubleTapAction
import com.example.cad.model.TouchLongPressAction
import com.example.cad.model.TwoFingerTapAction
import com.example.cad.model.WorkspaceCustomizationConfig
import com.example.ui.theme.CadAmber
import com.example.ui.theme.CadCoral
import com.example.ui.theme.CadCyan
import com.example.ui.theme.CadEmerald
import com.example.ui.theme.JetBrainsMonoFamily
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomizeWorkspaceDialog(
    config: WorkspaceCustomizationConfig,
    onSave: (WorkspaceCustomizationConfig) -> Unit,
    onResetDefaults: () -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(config) { mutableStateOf(config) }
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Tools", "Commands", "Shortcuts", "Gestures", "Hardware")

    var editingShortcut by remember { mutableStateOf<ShortcutBinding?>(null) }
    var editingToolLabel by remember { mutableStateOf<CustomToolPreference?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Customize Workspace (CUI)", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                IconButton(
                    onClick = {
                        draft = WorkspaceCustomizationConfig()
                        onResetDefaults()
                    },
                    modifier = Modifier.testTag("cui_reset_all_btn")
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = "Reset All Defaults", tint = CadAmber)
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
                    tabs.forEachIndexed { idx, title ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = { Text(title, maxLines = 1) },
                            modifier = Modifier.testTag("cui_tab_${title.lowercase()}")
                        )
                    }
                }

                when (selectedTab) {
                    0 -> ToolsCustomizationTab(
                        draft = draft,
                        onUpdate = { draft = it },
                        onEditToolLabel = { editingToolLabel = it }
                    )
                    1 -> CommandsCustomizationTab(
                        draft = draft,
                        onUpdate = { draft = it }
                    )
                    2 -> ShortcutsCustomizationTab(
                        draft = draft,
                        onEditShortcut = { editingShortcut = it },
                        onUpdate = { draft = it }
                    )
                    3 -> GesturesCustomizationTab(
                        draft = draft,
                        onUpdate = { draft = it }
                    )
                    4 -> HardwareAccelCustomizationTab(
                        draft = draft,
                        onUpdate = { draft = it }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(draft)
                    onDismiss()
                },
                modifier = Modifier.testTag("cui_save_btn")
            ) {
                Text("Apply & Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    editingShortcut?.let { binding ->
        ShortcutKeyCaptureDialog(
            binding = binding,
            allBindings = draft.shortcuts,
            onApply = { updatedBinding ->
                val cleared = draft.shortcuts.map { existing ->
                    when {
                        existing.actionId == updatedBinding.actionId -> updatedBinding
                        updatedBinding.keyCodeName.isNotBlank() &&
                            existing.matches(updatedBinding.keyCodeName, updatedBinding.ctrl, updatedBinding.shift, updatedBinding.alt) ->
                            existing.copy(keyCodeName = "", ctrl = false, shift = false, alt = false)
                        else -> existing
                    }
                }
                draft = draft.copy(shortcuts = cleared)
                editingShortcut = null
            },
            onDismiss = { editingShortcut = null }
        )
    }

    editingToolLabel?.let { tool ->
        var labelInput by remember(tool.toolId) { mutableStateOf(tool.effectiveLabel) }
        AlertDialog(
            onDismissRequest = { editingToolLabel = null },
            title = { Text("Rename '${tool.defaultLabel}' Tool") },
            text = {
                OutlinedTextField(
                    value = labelInput,
                    onValueChange = { labelInput = it },
                    label = { Text("Display Label (blank resets to '${tool.defaultLabel}')") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    val clean = labelInput.trim().takeUnless { it == tool.defaultLabel }
                    draft = draft.copy(
                        toolPrefs = draft.toolPrefs.map {
                            if (it.toolId == tool.toolId) it.copy(customLabel = clean) else it
                        }
                    )
                    editingToolLabel = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingToolLabel = null }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolsCustomizationTab(
    draft: WorkspaceCustomizationConfig,
    onUpdate: (WorkspaceCustomizationConfig) -> Unit,
    onEditToolLabel: (CustomToolPreference) -> Unit
) {
    var categoryFilter by remember { mutableStateOf("DRAW") }
    val filtered = remember(draft.toolPrefs, categoryFilter) {
        draft.toolPrefs.filter { it.category == categoryFilter }.sortedBy { it.sortOrder }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Show Quick-Access Ribbon", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = draft.showQuickAccessBar,
                onCheckedChange = { onUpdate(draft.copy(showQuickAccessBar = it)) },
                modifier = Modifier.testTag("cui_toggle_qab")
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("DRAW", "MODIFY", "DIMENSION", "MEASURE").forEach { cat ->
                FilterChip(
                    selected = categoryFilter == cat,
                    onClick = { categoryFilter = cat },
                    label = { Text(cat) }
                )
            }
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 290.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(filtered.size) { index ->
                val item = filtered[index]
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(toolIconForId(item.toolId), contentDescription = null, tint = CadCyan, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.effectiveLabel, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("CMD: ${item.commandTrigger}", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onEditToolLabel(item) }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.Edit, "Rename tool", modifier = Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = {
                                onUpdate(
                                    draft.copy(
                                        toolPrefs = draft.toolPrefs.map {
                                            if (it.toolId == item.toolId) it.copy(pinnedQuickAccess = !it.pinnedQuickAccess) else it
                                        }
                                    )
                                )
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Default.PushPin,
                                "Pin to Quick Access",
                                tint = if (item.pinnedQuickAccess) CadAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                onUpdate(
                                    draft.copy(
                                        toolPrefs = draft.toolPrefs.map {
                                            if (it.toolId == item.toolId) it.copy(visible = !it.visible) else it
                                        }
                                    )
                                )
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                if (item.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                "Toggle tool visibility",
                                tint = if (item.visible) CadEmerald else CadCoral,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            enabled = index > 0,
                            onClick = {
                                if (index > 0) {
                                    val prev = filtered[index - 1]
                                    onUpdate(
                                        draft.copy(
                                            toolPrefs = draft.toolPrefs.map {
                                                when (it.toolId) {
                                                    item.toolId -> it.copy(sortOrder = prev.sortOrder)
                                                    prev.toolId -> it.copy(sortOrder = item.sortOrder)
                                                    else -> it
                                                }
                                            }
                                        )
                                    )
                                }
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.ArrowUpward, "Move tool up", modifier = Modifier.size(15.dp))
                        }
                        IconButton(
                            enabled = index < filtered.lastIndex,
                            onClick = {
                                if (index < filtered.lastIndex) {
                                    val next = filtered[index + 1]
                                    onUpdate(
                                        draft.copy(
                                            toolPrefs = draft.toolPrefs.map {
                                                when (it.toolId) {
                                                    item.toolId -> it.copy(sortOrder = next.sortOrder)
                                                    next.toolId -> it.copy(sortOrder = item.sortOrder)
                                                    else -> it
                                                }
                                            }
                                        )
                                    )
                                }
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.ArrowDownward, "Move tool down", modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommandsCustomizationTab(
    draft: WorkspaceCustomizationConfig,
    onUpdate: (WorkspaceCustomizationConfig) -> Unit
) {
    var aliasName by remember { mutableStateOf("") }
    var targetMacro by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Define custom command aliases & multi-step macros (separate steps with ';', e.g. REC;0,0;50,50;ZE).",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = aliasName,
                onValueChange = { aliasName = it.uppercase().replace(" ", "") },
                label = { Text("Alias") },
                singleLine = true,
                modifier = Modifier.weight(0.36f).testTag("cui_alias_input")
            )
            OutlinedTextField(
                value = targetMacro,
                onValueChange = { targetMacro = it },
                label = { Text("Command / Macro") },
                singleLine = true,
                modifier = Modifier.weight(0.64f).testTag("cui_macro_input")
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = desc,
                onValueChange = { desc = it },
                label = { Text("Description (optional)") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(
                enabled = aliasName.isNotBlank() && targetMacro.isNotBlank(),
                onClick = {
                    val cleanAlias = aliasName.trim().uppercase()
                    val entry = CustomCommandAlias(cleanAlias, targetMacro.trim(), desc.trim(), pinnedQuickAccess = true)
                    val updatedList = draft.customAliases.filterNot { it.alias.equals(cleanAlias, true) } + entry
                    onUpdate(draft.copy(customAliases = updatedList))
                    aliasName = ""
                    targetMacro = ""
                    desc = ""
                },
                modifier = Modifier.testTag("cui_add_alias_btn")
            ) {
                Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add")
            }
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 220.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(draft.customAliases, key = { it.alias }) { item ->
                Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.alias, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, color = CadCyan)
                            Text(item.targetCommand, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall)
                            if (item.description.isNotBlank()) {
                                Text(item.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        IconButton(onClick = {
                            onUpdate(
                                draft.copy(
                                    customAliases = draft.customAliases.map {
                                        if (it.alias == item.alias) it.copy(pinnedQuickAccess = !it.pinnedQuickAccess) else it
                                    }
                                )
                            )
                        }) {
                            Icon(
                                Icons.Default.PushPin,
                                "Pin alias to Quick Access",
                                tint = if (item.pinnedQuickAccess) CadAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = {
                            onUpdate(draft.copy(customAliases = draft.customAliases.filterNot { it.alias == item.alias }))
                        }) {
                            Icon(Icons.Default.Delete, "Delete alias", tint = CadCoral, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutsCustomizationTab(
    draft: WorkspaceCustomizationConfig,
    onEditShortcut: (ShortcutBinding) -> Unit,
    onUpdate: (WorkspaceCustomizationConfig) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(draft.shortcuts, query) {
        if (query.isBlank()) draft.shortcuts
        else draft.shortcuts.filter {
            it.label.contains(query, ignoreCase = true) ||
                it.displayCombo().contains(query, ignoreCase = true) ||
                it.actionId.contains(query, ignoreCase = true)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Filter shortcuts or actions...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 280.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(filtered, key = { it.actionId }) { binding ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onEditShortcut(binding) }
                        .testTag("shortcut_row_${binding.actionId}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(binding.label, style = MaterialTheme.typography.bodyMedium)
                            Text(binding.actionId, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (binding.keyCodeName.isBlank()) Color.Transparent else CadCyan.copy(alpha = 0.16f),
                            modifier = Modifier.border(
                                1.dp,
                                if (binding.keyCodeName.isBlank()) MaterialTheme.colorScheme.outline else CadCyan,
                                RoundedCornerShape(6.dp)
                            )
                        ) {
                            Text(
                                text = binding.displayCombo(),
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (binding.keyCodeName.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else CadCyan,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
            if (draft.customAliases.isNotEmpty()) {
                item {
                    Text("Custom Macro Shortcut Bindings", style = MaterialTheme.typography.labelMedium, color = CadAmber, modifier = Modifier.padding(top = 6.dp))
                }
                items(draft.customAliases, key = { "macro_bind_${it.alias}" }) { alias ->
                    val actionId = "macro:${alias.alias}"
                    val existing = draft.shortcuts.firstOrNull { it.actionId == actionId }
                        ?: ShortcutBinding(actionId, "Run Macro ${alias.alias}", "")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable {
                                if (draft.shortcuts.none { it.actionId == actionId }) {
                                    onUpdate(draft.copy(shortcuts = draft.shortcuts + existing))
                                }
                                onEditShortcut(existing)
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Macro: ${alias.alias}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Text(existing.displayCombo(), fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelMedium, color = CadAmber)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GesturesCustomizationTab(
    draft: WorkspaceCustomizationConfig,
    onUpdate: (WorkspaceCustomizationConfig) -> Unit
) {
    val tg = draft.touchGestures
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 330.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Pinch-to-Zoom Sensitivity: ${String.format(Locale.US, "%.1fx", tg.pinchZoomSensitivity)}", style = MaterialTheme.typography.labelLarge)
            Slider(
                value = tg.pinchZoomSensitivity,
                onValueChange = { onUpdate(draft.copy(touchGestures = tg.copy(pinchZoomSensitivity = it))) },
                valueRange = 0.4f..2.5f
            )
            Text("Pan Sensitivity: ${String.format(Locale.US, "%.1fx", tg.panSensitivity)}", style = MaterialTheme.typography.labelLarge)
            Slider(
                value = tg.panSensitivity,
                onValueChange = { onUpdate(draft.copy(touchGestures = tg.copy(panSensitivity = it))) },
                valueRange = 0.4f..2.5f
            )
        }
        item {
            TogglePrefRow(
                title = "Inertial Pan Momentum (Fling)",
                subtitle = "Smooth kinetic glide when flicking pan gesture",
                checked = tg.inertialFlingEnabled,
                tag = "cui_toggle_fling"
            ) { onUpdate(draft.copy(touchGestures = tg.copy(inertialFlingEnabled = it))) }

            TogglePrefRow(
                title = "1-Finger Pan in Select Mode",
                subtitle = "Drag empty canvas with 1 finger to pan (window box via tool)",
                checked = tg.oneFingerPanInSelectMode,
                tag = "cui_toggle_one_finger_pan"
            ) { onUpdate(draft.copy(touchGestures = tg.copy(oneFingerPanInSelectMode = it))) }

            TogglePrefRow(
                title = "Precision Touch Loupe Magnifier",
                subtitle = "Shows zoomed target reticle above finger while drafting/dragging grips",
                checked = tg.touchLoupeEnabled,
                tag = "cui_toggle_loupe"
            ) { onUpdate(draft.copy(touchGestures = tg.copy(touchLoupeEnabled = it))) }
        }
        item {
            Text("Double-Tap Action", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TouchDoubleTapAction.entries.forEach { act ->
                    FilterChip(
                        selected = tg.doubleTapAction == act,
                        onClick = { onUpdate(draft.copy(touchGestures = tg.copy(doubleTapAction = act))) },
                        label = { Text(act.label) }
                    )
                }
            }
        }
        item {
            Text("Long-Press Gesture", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TouchLongPressAction.entries.forEach { act ->
                    FilterChip(
                        selected = tg.longPressAction == act,
                        onClick = { onUpdate(draft.copy(touchGestures = tg.copy(longPressAction = act))) },
                        label = { Text(act.label) }
                    )
                }
            }
        }
        item {
            Text("Two-Finger Quick Tap", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TwoFingerTapAction.entries.forEach { act ->
                    FilterChip(
                        selected = tg.twoFingerTapAction == act,
                        onClick = { onUpdate(draft.copy(touchGestures = tg.copy(twoFingerTapAction = act))) },
                        label = { Text(act.label) }
                    )
                }
            }
        }
        item {
            Text("Three-Finger Quick Tap", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ThreeFingerTapAction.entries.forEach { act ->
                    FilterChip(
                        selected = tg.threeFingerTapAction == act,
                        onClick = { onUpdate(draft.copy(touchGestures = tg.copy(threeFingerTapAction = act))) },
                        label = { Text(act.label) }
                    )
                }
            }
        }
    }
}

@Composable
private fun HardwareAccelCustomizationTab(
    draft: WorkspaceCustomizationConfig,
    onUpdate: (WorkspaceCustomizationConfig) -> Unit
) {
    val hw = draft.hardwareAccel
    val view = LocalView.current
    val isNativeHwAccel = remember(view) { view.isHardwareAccelerated }

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 330.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = (if (isNativeHwAccel) CadEmerald else CadAmber).copy(alpha = 0.14f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, if (isNativeHwAccel) CadEmerald else CadAmber, RoundedCornerShape(10.dp))
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Speed, null, tint = if (isNativeHwAccel) CadEmerald else CadAmber)
                    Column {
                        Text(
                            if (isNativeHwAccel) "GPU Surface Pipeline: Hardware Accelerated" else "GPU Surface Pipeline: Software Render",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isNativeHwAccel) CadEmerald else CadAmber
                        )
                        Text(
                            "Hardware RenderNode compositing + offscreen static frame cache keep pan/zoom smooth even on dense DWG/DXF sheets.",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
        item {
            TogglePrefRow(
                title = "GPU Accelerated Canvas Compositing",
                subtitle = "Uses hardware compositing layer for 60-120fps pan & zoom",
                checked = hw.gpuAcceleratedCanvas,
                tag = "cui_toggle_gpu"
            ) { onUpdate(draft.copy(hardwareAccel = hw.copy(gpuAcceleratedCanvas = it))) }

            TogglePrefRow(
                title = "Static Base-Scene Frame Caching",
                subtitle = "Caches static entities into GPU/offscreen bitmap during crosshair & OSNAP moves",
                checked = hw.gpuFrameCaching,
                tag = "cui_toggle_frame_cache"
            ) { onUpdate(draft.copy(hardwareAccel = hw.copy(gpuFrameCaching = it))) }

            TogglePrefRow(
                title = "Anti-Aliasing (Smooth Curves & Text)",
                subtitle = "Disable on low-end GPUs for raw fill-rate speed",
                checked = hw.antiAliasingEnabled,
                tag = "cui_toggle_aa"
            ) { onUpdate(draft.copy(hardwareAccel = hw.copy(antiAliasingEnabled = it))) }

            TogglePrefRow(
                title = "Auto-LOD Simplification on Large Drawings",
                subtitle = "Skips sub-pixel strokes & complex dashes beyond threshold",
                checked = hw.autoLodOptimization,
                tag = "cui_toggle_lod"
            ) { onUpdate(draft.copy(hardwareAccel = hw.copy(autoLodOptimization = it))) }

            Text("LOD Simplification Threshold: ${hw.lodThresholdEntities} entities", style = MaterialTheme.typography.labelLarge)
            Slider(
                value = hw.lodThresholdEntities.toFloat(),
                onValueChange = { onUpdate(draft.copy(hardwareAccel = hw.copy(lodThresholdEntities = it.toInt()))) },
                valueRange = 250f..5000f
            )

            TogglePrefRow(
                title = "Show Live FPS & Frame-Time HUD",
                subtitle = "Displays GPU/SW mode, frame ms & culled entity count on canvas",
                checked = hw.showPerformanceHud,
                tag = "cui_toggle_fps_hud"
            ) { onUpdate(draft.copy(hardwareAccel = hw.copy(showPerformanceHud = it))) }
        }
    }
}

@Composable
private fun TogglePrefRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = Modifier.testTag(tag))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShortcutKeyCaptureDialog(
    binding: ShortcutBinding,
    allBindings: List<ShortcutBinding>,
    onApply: (ShortcutBinding) -> Unit,
    onDismiss: () -> Unit
) {
    var keyName by remember(binding) { mutableStateOf(binding.keyCodeName) }
    var ctrl by remember(binding) { mutableStateOf(binding.ctrl) }
    var shift by remember(binding) { mutableStateOf(binding.shift) }
    var alt by remember(binding) { mutableStateOf(binding.alt) }
    var keyPickerExpanded by remember { mutableStateOf(false) }

    val candidate = binding.copy(keyCodeName = keyName, ctrl = ctrl, shift = shift, alt = alt)
    val conflict = if (keyName.isNotBlank()) {
        allBindings.firstOrNull {
            it.actionId != binding.actionId && it.matches(keyName, ctrl, shift, alt)
        }
    } else null

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.onPreviewKeyEvent { keyEvent ->
            val extracted = CadKeyShortcutHandler.extractKeyPress(keyEvent)
            if (extracted != null) {
                keyName = extracted.first
                ctrl = extracted.second
                shift = extracted.third.first
                alt = extracted.third.second
                true
            } else false
        },
        title = { Text("Bind Shortcut: ${binding.label}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CadCyan.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, CadCyan, RoundedCornerShape(10.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Keyboard, null, tint = CadCyan)
                        Column {
                            Text("Press any hardware key combo now, or choose below:", style = MaterialTheme.typography.labelSmall)
                            Text(candidate.displayCombo(), fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.titleMedium, color = CadCyan)
                        }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = ctrl, onClick = { ctrl = !ctrl }, label = { Text("Ctrl") })
                    FilterChip(selected = shift, onClick = { shift = !shift }, label = { Text("Shift") })
                    FilterChip(selected = alt, onClick = { alt = !alt }, label = { Text("Alt") })
                    Box {
                        OutlinedButton(onClick = { keyPickerExpanded = true }) {
                            Text("Key: ${keyName.ifBlank { "Pick..." }}")
                        }
                        DropdownMenu(
                            expanded = keyPickerExpanded,
                            onDismissRequest = { keyPickerExpanded = false },
                            modifier = Modifier.heightIn(max = 260.dp)
                        ) {
                            CadKeyShortcutHandler.selectableKeyNames.forEach { k ->
                                DropdownMenuItem(
                                    text = { Text(k, fontFamily = JetBrainsMonoFamily) },
                                    onClick = {
                                        keyName = k
                                        keyPickerExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                if (conflict != null) {
                    Text(
                        "Conflict: currently bound to '${conflict.label}' (saving will reassign from it).",
                        style = MaterialTheme.typography.labelSmall,
                        color = CadAmber
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = { onApply(binding.copy(keyCodeName = "", ctrl = false, shift = false, alt = false)) }) {
                    Text("Unbind", color = CadCoral)
                }
                Button(onClick = { onApply(candidate) }) { Text("Save Binding") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CanvasQuickContextMenuDialog(
    lastCommand: String,
    canFinish: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    osnapEnabled: Boolean,
    onRepeatLast: () -> Unit,
    onFinish: () -> Unit,
    onCancel: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onZoomExtents: () -> Unit,
    onToggleOsnap: () -> Unit,
    onToggleFullScreen: () -> Unit,
    onOpenCustomize: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick CAD Context Menu") },
        text = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = { onDismiss(); onRepeatLast() }) { Text("Repeat $lastCommand") }
                if (canFinish) {
                    Button(onClick = { onDismiss(); onFinish() }) { Text("Done / Enter") }
                }
                OutlinedButton(onClick = { onDismiss(); onCancel() }) { Text("Cancel (Esc)") }
                OutlinedButton(enabled = canUndo, onClick = { onDismiss(); onUndo() }) { Text("Undo") }
                OutlinedButton(enabled = canRedo, onClick = { onDismiss(); onRedo() }) { Text("Redo") }
                OutlinedButton(onClick = { onDismiss(); onZoomExtents() }) { Text("Zoom Extents") }
                OutlinedButton(onClick = { onDismiss(); onToggleOsnap() }) {
                    Text(if (osnapEnabled) "OSNAP: ON" else "OSNAP: OFF")
                }
                OutlinedButton(onClick = { onDismiss(); onToggleFullScreen() }) { Text("Full Screen") }
                OutlinedButton(onClick = { onDismiss(); onOpenCustomize() }) { Text("Customize (CUI)...") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
