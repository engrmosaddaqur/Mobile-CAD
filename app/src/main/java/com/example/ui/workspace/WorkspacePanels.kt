package com.example.ui.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ChangeHistory
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ControlCamera
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Hexagon
import androidx.compose.material.icons.filled.JoinFull
import androidx.compose.material.icons.filled.LinearScale
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Polyline
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Reorder
import androidx.compose.material.icons.filled.RoundedCorner
import androidx.compose.material.icons.filled.SquareFoot
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Texture
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.cad.engine.ActiveTool
import com.example.cad.engine.CadWorkspaceUiState
import com.example.cad.engine.DrawTool
import com.example.cad.engine.MeasureTool
import com.example.cad.engine.ModifyTool
import com.example.cad.engine.ToolNumericConfig
import com.example.cad.model.DimensionType
import com.example.cad.model.WorkspaceCustomizationConfig
import com.example.ui.theme.CadAmber
import com.example.ui.theme.CadCyan
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun DrawToolPanel(
    activeTool: ActiveTool,
    sessionPointsCount: Int,
    config: ToolNumericConfig,
    currentTextStyleName: String = "Standard",
    customization: WorkspaceCustomizationConfig = WorkspaceCustomizationConfig(),
    onSelectTool: (ActiveTool) -> Unit,
    onUpdateConfig: ((ToolNumericConfig) -> ToolNumericConfig) -> Unit,
    onFinishShape: (Boolean) -> Unit,
    onOpenTextStyles: () -> Unit = {}
) {
    val orderedPrefs = remember(customization.toolPrefs) {
        customization.orderedToolsForCategory("DRAW")
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(orderedPrefs, key = { it.toolId }) { pref ->
                val tool = DrawTool.entries.firstOrNull { "DRAW:${it.commandName}" == pref.toolId }
                if (tool != null) {
                    val isSelected = activeTool == ActiveTool.Draw(tool)
                    ToolGridChip(
                        icon = drawToolIcon(tool),
                        label = pref.effectiveLabel,
                        selected = isSelected,
                        tag = "draw_tool_${tool.commandName.lowercase()}",
                        onClick = { onSelectTool(ActiveTool.Draw(tool)) }
                    )
                }
            }
        }

        // Contextual controls for Polyline/Spline/Multiline/Hatch, Polygon sides, or Text Style
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (activeTool is ActiveTool.Draw && activeTool.tool == DrawTool.POLYGON) {
                Text("Sides: ${config.polygonSides}", style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMonoFamily)
                TextButton(onClick = { onUpdateConfig { it.copy(polygonSides = (it.polygonSides - 1).coerceAtLeast(3)) } }) { Text("-1") }
                TextButton(onClick = { onUpdateConfig { it.copy(polygonSides = (it.polygonSides + 1).coerceAtMost(32)) } }) { Text("+1") }
            }
            if (activeTool is ActiveTool.Draw && activeTool.tool == DrawTool.MULTILINE) {
                Text("W: ${config.multilineWidth.toInt()}", style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMonoFamily)
                TextButton(onClick = { onUpdateConfig { it.copy(multilineWidth = (it.multilineWidth - 2.0).coerceAtLeast(1.0)) } }) { Text("-2") }
                TextButton(onClick = { onUpdateConfig { it.copy(multilineWidth = (it.multilineWidth + 2.0).coerceAtMost(200.0)) } }) { Text("+2") }
            }
            if (activeTool is ActiveTool.Draw && activeTool.tool == DrawTool.HATCH) {
                val patterns = listOf("ANSI31", "ANSI32", "CROSS", "DOTS", "SOLID")
                FilterChip(
                    selected = config.hatchSolidFill,
                    onClick = { onUpdateConfig { it.copy(hatchSolidFill = !it.hatchSolidFill) } },
                    label = { Text(if (config.hatchSolidFill) "Solid Fill" else config.hatchPatternName) }
                )
                if (!config.hatchSolidFill) {
                    TextButton(onClick = {
                        onUpdateConfig {
                            val nextIdx = (patterns.indexOf(it.hatchPatternName) + 1) % patterns.size
                            it.copy(hatchPatternName = patterns[nextIdx])
                        }
                    }) { Text("Pattern") }
                }
            }
            if (activeTool is ActiveTool.Draw && (activeTool.tool == DrawTool.TEXT || activeTool.tool == DrawTool.MTEXT)) {
                OutlinedButton(
                    onClick = onOpenTextStyles,
                    modifier = Modifier.height(34.dp).testTag("draw_text_style_btn")
                ) {
                    Text("Style: $currentTextStyleName", style = MaterialTheme.typography.labelMedium)
                }
            }
            if (sessionPointsCount > 0 && activeTool is ActiveTool.Draw) {
                if (activeTool.tool == DrawTool.POLYLINE || activeTool.tool == DrawTool.SPLINE || activeTool.tool == DrawTool.MULTILINE) {
                    if (sessionPointsCount >= 3) {
                        OutlinedButton(onClick = { onFinishShape(true) }, modifier = Modifier.height(34.dp)) {
                            Text("Close", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                Button(onClick = { onFinishShape(false) }, modifier = Modifier.height(34.dp)) {
                    Text("Done", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
fun ModifyToolPanel(
    activeTool: ActiveTool,
    selectedCount: Int,
    config: ToolNumericConfig,
    sessionPointsCount: Int = 0,
    customization: WorkspaceCustomizationConfig = WorkspaceCustomizationConfig(),
    onSelectTool: (ActiveTool) -> Unit,
    onUpdateConfig: ((ToolNumericConfig) -> ToolNumericConfig) -> Unit,
    onSelectAll: () -> Unit,
    onDeselectAll: () -> Unit,
    onFinishModify: () -> Unit = {}
) {
    val orderedPrefs = remember(customization.toolPrefs) {
        customization.orderedToolsForCategory("MODIFY")
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(orderedPrefs, key = { it.toolId }) { pref ->
                val tool = ModifyTool.entries.firstOrNull { "MOD:${it.commandName}" == pref.toolId }
                if (tool != null) {
                    val isSelected = activeTool == ActiveTool.Modify(tool)
                    ToolGridChip(
                        icon = modifyToolIcon(tool),
                        label = pref.effectiveLabel,
                        selected = isSelected,
                        tag = "modify_tool_${tool.commandName.lowercase()}",
                        onClick = { onSelectTool(ActiveTool.Modify(tool)) }
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "$selectedCount selected",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            TextButton(onClick = onSelectAll) { Text("Select All") }
            if (selectedCount > 0) {
                TextButton(onClick = onDeselectAll) { Text("Clear") }
            }

            if (activeTool is ActiveTool.Modify && activeTool.tool == ModifyTool.ALIGN && sessionPointsCount >= 2) {
                Button(onClick = onFinishModify, modifier = Modifier.height(34.dp)) {
                    Text("Apply Align", style = MaterialTheme.typography.labelMedium)
                }
            }
            if (activeTool is ActiveTool.Modify) {
                Spacer(Modifier.weight(1f))
                ModifyParamBadge(activeTool.tool, config, onUpdateConfig)
            }
        }
    }
}

@Composable
private fun ModifyParamBadge(
    tool: ModifyTool,
    config: ToolNumericConfig,
    onUpdateConfig: ((ToolNumericConfig) -> ToolNumericConfig) -> Unit
) {
    var editing by remember(tool) { mutableStateOf(false) }
    val label = when (tool) {
        ModifyTool.OFFSET -> "Dist: ${config.offsetDistance}"
        ModifyTool.FILLET -> "Radius: ${config.filletRadius}"
        ModifyTool.CHAMFER -> "D: ${config.chamferDist1}×${config.chamferDist2}"
        ModifyTool.ROTATE -> "Angle: ${config.rotateAngleDeg}°"
        ModifyTool.SCALE -> "Factor: ${config.scaleFactor}x"
        ModifyTool.LENGTHEN -> "Delta: ${config.lengthenDelta}"
        ModifyTool.ARRAY -> if (config.arrayPolarMode) "Polar ${config.arrayPolarCount}" else "${config.arrayRows}×${config.arrayCols}"
        else -> null
    } ?: return

    FilterChip(
        selected = editing,
        onClick = { editing = !editing },
        label = { Text(label, fontFamily = JetBrainsMonoFamily) },
        leadingIcon = { Icon(Icons.Default.Tune, null, modifier = Modifier.size(16.dp)) }
    )

    if (editing) {
        var val1 by remember(tool) {
            mutableStateOf(
                when (tool) {
                    ModifyTool.OFFSET -> config.offsetDistance.toString()
                    ModifyTool.FILLET -> config.filletRadius.toString()
                    ModifyTool.CHAMFER -> config.chamferDist1.toString()
                    ModifyTool.ROTATE -> config.rotateAngleDeg.toString()
                    ModifyTool.SCALE -> config.scaleFactor.toString()
                    ModifyTool.LENGTHEN -> config.lengthenDelta.toString()
                    ModifyTool.ARRAY -> if (config.arrayPolarMode) config.arrayPolarCount.toString() else config.arrayCols.toString()
                    else -> "10"
                }
            )
        }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("${tool.label} Parameter") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (tool == ModifyTool.ARRAY) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !config.arrayPolarMode,
                                onClick = { onUpdateConfig { it.copy(arrayPolarMode = false) } },
                                label = { Text("Rectangular") }
                            )
                            FilterChip(
                                selected = config.arrayPolarMode,
                                onClick = { onUpdateConfig { it.copy(arrayPolarMode = true) } },
                                label = { Text("Polar") }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = val1,
                        onValueChange = { val1 = it },
                        label = {
                            Text(
                                when (tool) {
                                    ModifyTool.OFFSET -> "Offset Distance"
                                    ModifyTool.FILLET -> "Fillet Radius (0 = sharp corner)"
                                    ModifyTool.CHAMFER -> "Chamfer Distance"
                                    ModifyTool.ROTATE -> "Rotation Angle (deg)"
                                    ModifyTool.SCALE -> "Scale Factor"
                                    ModifyTool.LENGTHEN -> "Delta Length (+ extend / - shorten)"
                                    ModifyTool.ARRAY -> if (config.arrayPolarMode) "Item Count" else "Columns"
                                    else -> "Value"
                                }
                            )
                        },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val num = val1.toDoubleOrNull()
                    if (num != null) {
                        onUpdateConfig { c ->
                            when (tool) {
                                ModifyTool.OFFSET -> c.copy(offsetDistance = num.coerceAtLeast(0.1))
                                ModifyTool.FILLET -> c.copy(filletRadius = num.coerceAtLeast(0.0))
                                ModifyTool.CHAMFER -> c.copy(chamferDist1 = num.coerceAtLeast(0.1), chamferDist2 = num.coerceAtLeast(0.1))
                                ModifyTool.ROTATE -> c.copy(rotateAngleDeg = num)
                                ModifyTool.SCALE -> c.copy(scaleFactor = num.coerceAtLeast(0.05))
                                ModifyTool.LENGTHEN -> c.copy(lengthenDelta = num)
                                ModifyTool.ARRAY -> if (c.arrayPolarMode) c.copy(arrayPolarCount = num.toInt().coerceIn(2, 36)) else c.copy(arrayCols = num.toInt().coerceIn(1, 20))
                                else -> c
                            }
                        }
                    }
                    editing = false
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun DimensionToolPanel(
    activeTool: ActiveTool,
    sessionPointsCount: Int = 0,
    selectedLineCount: Int = 0,
    customization: WorkspaceCustomizationConfig = WorkspaceCustomizationConfig(),
    onSelectSmartDimension: () -> Unit = {},
    onSelectDimension: (DimensionType) -> Unit,
    onFinishDimension: () -> Unit = {},
    onResetDimension: () -> Unit = {},
    onDimensionSelectedLines: () -> Unit = {},
    onOpenDimensionSettings: () -> Unit
) {
    val orderedPrefs = remember(customization.toolPrefs) {
        customization.orderedToolsForCategory("DIMENSION")
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(orderedPrefs, key = { it.toolId }) { pref ->
                if (pref.toolId == "DIM:DIMENSION") {
                    ToolGridChip(
                        icon = Icons.Default.SquareFoot,
                        label = pref.effectiveLabel,
                        selected = activeTool == ActiveTool.Dimensioning,
                        tag = "dim_tool_smart",
                        onClick = onSelectSmartDimension
                    )
                } else {
                    val type = DimensionType.entries.firstOrNull { "DIM:${it.commandName}" == pref.toolId }
                    if (type != null) {
                        ToolGridChip(
                            icon = Icons.Default.Straighten,
                            label = pref.effectiveLabel,
                            selected = activeTool == ActiveTool.Dimension(type),
                            tag = "dim_tool_${type.commandName.lowercase()}",
                            onClick = { onSelectDimension(type) }
                        )
                    }
                }
            }
            item {
                ToolGridChip(
                    icon = Icons.Default.Tune,
                    label = "Dim Style",
                    selected = false,
                    tag = "dim_settings_btn",
                    onClick = onOpenDimensionSettings
                )
            }
        }

        val isDimMode = activeTool is ActiveTool.Dimensioning || activeTool is ActiveTool.Dimension
        if (selectedLineCount > 0 || (isDimMode && sessionPointsCount > 0)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (selectedLineCount > 0) {
                    OutlinedButton(
                        onClick = onDimensionSelectedLines,
                        modifier = Modifier.height(34.dp).testTag("dim_selected_lines_btn")
                    ) {
                        Text(
                            if (selectedLineCount == 1) "Dim Selected Line" else "Dim $selectedLineCount Lines",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
                if (isDimMode && sessionPointsCount >= 2) {
                    Button(
                        onClick = onFinishDimension,
                        modifier = Modifier.height(34.dp).testTag("dim_auto_place_btn")
                    ) {
                        Text("Place Dimension", style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (isDimMode && sessionPointsCount > 0) {
                    TextButton(onClick = onResetDimension, modifier = Modifier.height(34.dp)) {
                        Text("Reset", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
fun MeasureToolPanel(
    state: CadWorkspaceUiState,
    customization: WorkspaceCustomizationConfig = state.customization,
    onSelectMeasure: (MeasureTool) -> Unit,
    onClearMeasurement: () -> Unit
) {
    val orderedPrefs = remember(customization.toolPrefs) {
        customization.orderedToolsForCategory("MEASURE")
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(orderedPrefs, key = { it.toolId }) { pref ->
                val tool = MeasureTool.entries.firstOrNull { "MEAS:${it.commandName}" == pref.toolId }
                if (tool != null) {
                    ToolGridChip(
                        icon = Icons.Default.SquareFoot,
                        label = pref.effectiveLabel,
                        selected = state.activeTool == ActiveTool.Measure(tool),
                        tag = "measure_tool_${tool.commandName.lowercase()}",
                        onClick = { onSelectMeasure(tool) }
                    )
                }
            }
            if (state.measurement != null) {
                item {
                    OutlinedButton(onClick = onClearMeasurement) { Text("Clear Readout") }
                }
            }
        }
    }
}

@Composable
fun ToolGridChip(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    val bg = if (selected) CadCyan.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant
    val border = if (selected) CadCyan else MaterialTheme.colorScheme.outlineVariant
    val tint = if (selected) CadCyan else MaterialTheme.colorScheme.onSurface

    Column(
        modifier = Modifier
            .width(68.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

fun toolIconForId(toolId: String): ImageVector {
    DrawTool.entries.firstOrNull { "DRAW:${it.commandName}" == toolId }?.let { return drawToolIcon(it) }
    ModifyTool.entries.firstOrNull { "MOD:${it.commandName}" == toolId }?.let { return modifyToolIcon(it) }
    if (toolId.startsWith("DIM:")) return Icons.Default.Straighten
    if (toolId.startsWith("MEAS:")) return Icons.Default.SquareFoot
    return Icons.Default.Tune
}

private fun drawToolIcon(tool: DrawTool): ImageVector = when (tool) {
    DrawTool.LINE -> Icons.Default.LinearScale
    DrawTool.POLYLINE -> Icons.Default.Polyline
    DrawTool.TRIANGLE -> Icons.Default.ChangeHistory
    DrawTool.RECTANGLE -> Icons.Default.CropSquare
    DrawTool.CIRCLE -> Icons.Default.RadioButtonUnchecked
    DrawTool.POLYGON -> Icons.Default.Hexagon
    DrawTool.ARC -> Icons.Default.RoundedCorner
    DrawTool.ELLIPSE -> Icons.Default.AddCircleOutline
    DrawTool.SPLINE -> Icons.Default.Gesture
    DrawTool.TEXT -> Icons.Default.TextFields
    DrawTool.MTEXT -> Icons.AutoMirrored.Filled.Notes
    DrawTool.POINT -> Icons.Default.MyLocation
    DrawTool.RAY -> Icons.AutoMirrored.Filled.CallMade
    DrawTool.XLINE -> Icons.Default.Timeline
    DrawTool.MULTILINE -> Icons.Default.Reorder
    DrawTool.HATCH -> Icons.Default.Texture
    DrawTool.BOUNDARY -> Icons.Default.CropFree
    DrawTool.BLOCK -> Icons.Default.Widgets
    DrawTool.INSERT -> Icons.Default.AddBox
}

private fun modifyToolIcon(tool: ModifyTool): ImageVector = when (tool) {
    ModifyTool.MOVE -> Icons.Default.ControlCamera
    ModifyTool.COPY -> Icons.Default.ContentCopy
    ModifyTool.ROTATE -> Icons.AutoMirrored.Filled.RotateRight
    ModifyTool.MIRROR -> Icons.Default.Flip
    ModifyTool.OFFSET -> Icons.Default.OpenInFull
    ModifyTool.TRIM -> Icons.Default.ContentCut
    ModifyTool.EXTEND -> Icons.AutoMirrored.Filled.CallMade
    ModifyTool.STRETCH -> Icons.Default.ZoomOutMap
    ModifyTool.FILLET -> Icons.Default.RoundedCorner
    ModifyTool.CHAMFER -> Icons.Default.Architecture
    ModifyTool.SCALE -> Icons.Default.ZoomOutMap
    ModifyTool.ARRAY -> Icons.Default.GridView
    ModifyTool.ALIGN -> Icons.Default.SyncAlt
    ModifyTool.LENGTHEN -> Icons.Default.Straighten
    ModifyTool.EXPLODE -> Icons.Default.AutoFixHigh
    ModifyTool.JOIN -> Icons.Default.JoinFull
    ModifyTool.BREAK -> Icons.AutoMirrored.Filled.MergeType
    ModifyTool.ERASE -> Icons.Default.DeleteSweep
    ModifyTool.DELETE -> Icons.Default.Delete
    ModifyTool.UNDO -> Icons.AutoMirrored.Filled.Undo
    ModifyTool.REDO -> Icons.AutoMirrored.Filled.Redo
}

@Composable
fun BlocksPanel(
    blocks: Map<String, com.example.cad.model.CadBlockDefinition>,
    selectedCount: Int,
    onCreateBlock: (String) -> Unit,
    onStartInsertBlock: (String) -> Unit,
    onDeleteBlock: (String) -> Unit,
    onOpenBlockManager: () -> Unit
) {
    var blockName by remember { mutableStateOf("Block_${blocks.size + 1}") }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = blockName,
                onValueChange = { blockName = it },
                label = { Text("Block Name") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    val trimmed = blockName.trim()
                    if (trimmed.isNotEmpty()) {
                        onCreateBlock(trimmed)
                        blockName = "Block_${blocks.size + 2}"
                    }
                },
                enabled = selectedCount > 0 && blockName.isNotBlank(),
                modifier = Modifier.height(48.dp).testTag("create_block_btn")
            ) {
                Text("Create ($selectedCount)")
            }
            OutlinedButton(
                onClick = onOpenBlockManager,
                modifier = Modifier.height(48.dp)
            ) {
                Text("All")
            }
        }
        if (blocks.isEmpty()) {
            Text(
                text = "Select entities and tap Create to define reusable CAD blocks.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(blocks.values.toList(), key = { it.name }) { blk ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Column {
                                Text(blk.name, style = MaterialTheme.typography.labelMedium)
                                Text("${blk.entities.size} objs", style = MaterialTheme.typography.labelSmall, color = CadCyan)
                            }
                            TextButton(onClick = { onStartInsertBlock(blk.name) }) { Text("Insert") }
                            androidx.compose.material3.IconButton(
                                onClick = { onDeleteBlock(blk.name) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete block ${blk.name}", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
