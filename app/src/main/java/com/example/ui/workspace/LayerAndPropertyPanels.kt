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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FilterCenterFocus
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.PrintDisabled
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.cad.engine.LayerManagerService
import com.example.cad.geometry.CadFormatter
import com.example.cad.geometry.GeometryEngine
import com.example.cad.model.AciColors
import com.example.cad.model.CadDocument
import com.example.cad.model.CadEntity
import com.example.cad.model.CadEntity.*
import com.example.cad.model.CadLayer
import com.example.cad.model.CadLineType
import com.example.cad.model.CadTextAlignment
import com.example.cad.model.LayerFilterMode
import com.example.cad.model.LayerSortOrder
import com.example.cad.model.Vec2
import com.example.ui.theme.CadAmber
import com.example.ui.theme.CadCyan
import com.example.ui.theme.JetBrainsMonoFamily
import java.util.Locale
import kotlin.math.PI

private val LINE_WEIGHT_PRESETS = listOf(0.09f, 0.13f, 0.18f, 0.25f, 0.35f, 0.50f, 0.70f, 1.00f)

@Composable
fun LayerManagerPanel(
    doc: CadDocument,
    onCreateLayer: (String, Int, Int) -> Unit,
    onSetCurrentLayer: (String) -> Unit,
    onUpdateLayer: (String, (CadLayer) -> CadLayer) -> Unit,
    onDeleteLayer: (String) -> Unit,
    onOpenFullLayerManager: () -> Unit = {}
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<CadLayer?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 220.dp)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                "Layers (${doc.layers.size}) • ${doc.currentLayerName}",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = onOpenFullLayerManager,
                modifier = Modifier
                    .height(34.dp)
                    .testTag("open_full_layer_manager_btn")
            ) {
                Icon(Icons.Default.Layers, null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Manage", style = MaterialTheme.typography.labelMedium)
            }
            Button(
                onClick = { showCreateDialog = true },
                modifier = Modifier
                    .height(34.dp)
                    .testTag("create_layer_btn")
            ) {
                Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("New", style = MaterialTheme.typography.labelMedium)
            }
        }
        Spacer(Modifier.height(6.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(doc.layers, key = { it.name }) { layer ->
                val isCurrent = layer.name == doc.currentLayerName
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSetCurrentLayer(layer.name) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(Color(layer.colorArgb))
                                .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                                .clickable {
                                    val swatches = AciColors.presetSwatches
                                    val idx = swatches.indexOfFirst { it.first == layer.aciColor }
                                    val next = swatches[(idx + 1) % swatches.size]
                                    onUpdateLayer(layer.name) { it.copy(aciColor = next.first, colorArgb = next.second) }
                                }
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(layer.name, style = MaterialTheme.typography.titleSmall)
                                if (isCurrent) {
                                    Icon(Icons.Default.CheckCircle, "Current layer", tint = CadCyan, modifier = Modifier.size(14.dp))
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    layer.lineType.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable {
                                        val types = CadLineType.entries
                                        val next = types[(types.indexOf(layer.lineType) + 1) % types.size]
                                        onUpdateLayer(layer.name) { it.copy(lineType = next) }
                                    }
                                )
                                Text(
                                    "${layer.lineWeightMm}mm",
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.clickable {
                                        val idx = LINE_WEIGHT_PRESETS.indexOfFirst { it == layer.lineWeightMm }
                                        val next = LINE_WEIGHT_PRESETS[(idx + 1) % LINE_WEIGHT_PRESETS.size]
                                        onUpdateLayer(layer.name) { it.copy(lineWeightMm = next) }
                                    }
                                )
                            }
                        }

                        IconButton(onClick = { onUpdateLayer(layer.name) { it.copy(isOn = !it.isOn) } }, modifier = Modifier.size(34.dp)) {
                            Icon(
                                if (layer.isOn) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = "Toggle layer visibility",
                                tint = if (layer.isOn) CadCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = { onUpdateLayer(layer.name) { it.copy(isFrozen = !it.isFrozen) } }, modifier = Modifier.size(34.dp)) {
                            Icon(
                                Icons.Default.AcUnit,
                                contentDescription = "Freeze/Unfreeze layer",
                                tint = if (layer.isFrozen) Color(0xFF80D8FF) else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = { onUpdateLayer(layer.name) { it.copy(isLocked = !it.isLocked) } }, modifier = Modifier.size(34.dp)) {
                            Icon(
                                if (layer.isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                contentDescription = "Lock/Unlock layer",
                                tint = if (layer.isLocked) CadAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (layer.name != "0") {
                            IconButton(onClick = { renameTarget = layer }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.DriveFileRenameOutline, "Rename layer", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDeleteLayer(layer.name) }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.DeleteOutline, "Delete layer", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateLayerDialog(
            defaultName = "LAYER_${doc.layers.size}",
            onCreate = { name, colorArgb, aci ->
                onCreateLayer(name, colorArgb, aci)
                showCreateDialog = false
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    renameTarget?.let { target ->
        RenameLayerDialog(
            layer = target,
            onRename = { newName ->
                onUpdateLayer(target.name) { it.copy(name = newName) }
                renameTarget = null
            },
            onDismiss = { renameTarget = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LayerPropertiesManagerDialog(
    doc: CadDocument,
    onCreateLayer: (String, Int, Int) -> Unit,
    onSetCurrentLayer: (String) -> Unit,
    onUpdateLayer: (String, (CadLayer) -> CadLayer) -> Unit,
    onDeleteLayer: (String) -> Unit,
    onIsolateLayer: (String) -> Unit,
    onShowAllLayers: () -> Unit,
    onThawAllLayers: () -> Unit,
    onUnlockAllLayers: () -> Unit,
    onPurgeUnusedLayers: () -> Unit = {},
    onDismiss: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf(LayerFilterMode.ALL) }
    var sortOrder by remember { mutableStateOf(LayerSortOrder.NAME_ASC) }
    var showCreate by remember { mutableStateOf(false) }
    var colorEditTarget by remember { mutableStateOf<CadLayer?>(null) }
    var renameTarget by remember { mutableStateOf<CadLayer?>(null) }

    val filteredSummaries = remember(doc.layers, doc.entities, doc.blocks, doc.currentLayerName, search, filterMode, sortOrder) {
        LayerManagerService.queryLayers(
            doc = doc,
            searchQuery = search,
            filterMode = filterMode,
            sortOrder = sortOrder
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("full_layer_manager_dialog"),
        title = { Text("Layer Properties Manager (${doc.layers.size})") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Filter layers") },
                    leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(LayerFilterMode.entries) { mode ->
                        FilterChip(
                            selected = filterMode == mode,
                            onClick = { filterMode = mode },
                            label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(onClick = { showCreate = true }, modifier = Modifier.height(32.dp)) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(onClick = onShowAllLayers, modifier = Modifier.height(32.dp)) {
                        Text("All On", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(onClick = onThawAllLayers, modifier = Modifier.height(32.dp)) {
                        Text("Thaw All", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(onClick = onUnlockAllLayers, modifier = Modifier.height(32.dp)) {
                        Text("Unlock All", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = onPurgeUnusedLayers,
                        modifier = Modifier.height(32.dp).testTag("purge_unused_layers_btn")
                    ) {
                        Text("Purge Unused", style = MaterialTheme.typography.labelSmall)
                    }
                    FilterChip(
                        selected = sortOrder == LayerSortOrder.ENTITY_COUNT_DESC,
                        onClick = {
                            sortOrder = if (sortOrder == LayerSortOrder.NAME_ASC) LayerSortOrder.ENTITY_COUNT_DESC else LayerSortOrder.NAME_ASC
                        },
                        label = {
                            Text(
                                if (sortOrder == LayerSortOrder.ENTITY_COUNT_DESC) "Sort: Count" else "Sort: A-Z",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    )
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 310.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredSummaries, key = { it.layer.name }) { summary ->
                        val layer = summary.layer
                        val isCurrent = summary.isCurrent
                        val count = summary.entityCount
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    if (isCurrent) CadCyan else MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { onSetCurrentLayer(layer.name) }
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Color(layer.colorArgb))
                                            .border(1.5.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                                            .clickable { colorEditTarget = layer }
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(layer.name, style = MaterialTheme.typography.titleSmall)
                                            if (isCurrent) {
                                                Icon(Icons.Default.CheckCircle, "Current", tint = CadCyan, modifier = Modifier.size(15.dp))
                                            }
                                        }
                                        Text(
                                            "$count entity(ies) • ACI ${layer.aciColor}",
                                            fontFamily = JetBrainsMonoFamily,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (layer.name != "0") {
                                        IconButton(onClick = { renameTarget = layer }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Default.DriveFileRenameOutline, "Rename", modifier = Modifier.size(17.dp))
                                        }
                                        IconButton(onClick = { onDeleteLayer(layer.name) }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Default.DeleteOutline, "Delete", modifier = Modifier.size(17.dp))
                                        }
                                    }
                                }

                                // Status toggles: On, Freeze, Lock, Plot, Isolate
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    IconButton(onClick = { onUpdateLayer(layer.name) { it.copy(isOn = !it.isOn) } }, modifier = Modifier.size(32.dp)) {
                                        Icon(
                                            if (layer.isOn) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                            "On/Off",
                                            tint = if (layer.isOn) CadCyan else Color.Gray,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(onClick = { onUpdateLayer(layer.name) { it.copy(isFrozen = !it.isFrozen) } }, modifier = Modifier.size(32.dp)) {
                                        Icon(
                                            Icons.Default.AcUnit,
                                            "Freeze",
                                            tint = if (layer.isFrozen) Color(0xFF80D8FF) else Color.Gray,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(onClick = { onUpdateLayer(layer.name) { it.copy(isLocked = !it.isLocked) } }, modifier = Modifier.size(32.dp)) {
                                        Icon(
                                            if (layer.isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                            "Lock",
                                            tint = if (layer.isLocked) CadAmber else Color.Gray,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(onClick = { onUpdateLayer(layer.name) { it.copy(isPlottable = !it.isPlottable) } }, modifier = Modifier.size(32.dp)) {
                                        Icon(
                                            if (layer.isPlottable) Icons.Default.Print else Icons.Default.PrintDisabled,
                                            "Plot",
                                            tint = if (layer.isPlottable) Color(0xFF00E676) else Color.Gray,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(onClick = { onIsolateLayer(layer.name) }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Default.FilterCenterFocus, "Isolate layer", tint = CadCyan, modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(Modifier.weight(1f))
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            val types = CadLineType.entries
                                            val next = types[(types.indexOf(layer.lineType) + 1) % types.size]
                                            onUpdateLayer(layer.name) { it.copy(lineType = next) }
                                        },
                                        label = { Text(layer.lineType.displayName, style = MaterialTheme.typography.labelSmall) }
                                    )
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            val idx = LINE_WEIGHT_PRESETS.indexOfFirst { it == layer.lineWeightMm }
                                            val next = LINE_WEIGHT_PRESETS[(idx + 1) % LINE_WEIGHT_PRESETS.size]
                                            onUpdateLayer(layer.name) { it.copy(lineWeightMm = next) }
                                        },
                                        label = { Text("${layer.lineWeightMm}mm", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Done") } }
    )

    if (showCreate) {
        CreateLayerDialog(
            defaultName = "LAYER_${doc.layers.size}",
            onCreate = { name, colorArgb, aci ->
                onCreateLayer(name, colorArgb, aci)
                showCreate = false
            },
            onDismiss = { showCreate = false }
        )
    }

    colorEditTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { colorEditTarget = null },
            title = { Text("Color for '${target.name}'") },
            text = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AciColors.presetSwatches.forEach { (aci, argb) ->
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(if (target.aciColor == aci) 3.dp else 1.dp, if (target.aciColor == aci) CadCyan else Color.Gray, CircleShape)
                                .clickable {
                                    onUpdateLayer(target.name) { it.copy(aciColor = aci, colorArgb = argb) }
                                    colorEditTarget = null
                                }
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { colorEditTarget = null }) { Text("Close") } }
        )
    }

    renameTarget?.let { target ->
        RenameLayerDialog(
            layer = target,
            onRename = { newName ->
                onUpdateLayer(target.name) { it.copy(name = newName) }
                renameTarget = null
            },
            onDismiss = { renameTarget = null }
        )
    }
}

@Composable
private fun CreateLayerDialog(
    defaultName: String,
    onCreate: (String, Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf(defaultName) }
    var selectedSwatch by remember { mutableStateOf(AciColors.presetSwatches[4]) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New CAD Layer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Layer Name") },
                    singleLine = true
                )
                Text("Layer Color (ACI)", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AciColors.presetSwatches) { sw ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(sw.second))
                                .border(
                                    width = if (sw == selectedSwatch) 3.dp else 1.dp,
                                    color = if (sw == selectedSwatch) CadCyan else Color.Gray,
                                    shape = CircleShape
                                )
                                .clickable { selectedSwatch = sw }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(newName, selectedSwatch.second, selectedSwatch.first) }) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun RenameLayerDialog(
    layer: CadLayer,
    onRename: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var edited by remember(layer.name) { mutableStateOf(layer.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename Layer") },
        text = {
            OutlinedTextField(value = edited, onValueChange = { edited = it }, label = { Text("Layer Name") }, singleLine = true)
        },
        confirmButton = {
            Button(onClick = { if (edited.isNotBlank()) onRename(edited.trim()) }) { Text("Rename") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun PropertiesPanel(
    doc: CadDocument,
    selectedEntities: List<CadEntity>,
    onUpdateProperties: (
        layerName: String?,
        colorArgb: Int?,
        clearCustomColor: Boolean,
        lineType: CadLineType?,
        clearCustomLineType: Boolean,
        lineWeightMm: Float?,
        transparency: Float?
    ) -> Unit,
    onUpdateGeometry: (CadEntity) -> Unit
) {
    if (selectedEntities.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "Tap an entity on canvas or drag a Window/Crossing box to inspect & edit properties.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val first = selectedEntities.first()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 260.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = if (selectedEntities.size == 1) "${first::class.simpleName?.removePrefix("Cad")} • Layer: ${first.layerName}"
            else "${selectedEntities.size} entities selected",
            style = MaterialTheme.typography.titleSmall,
            color = CadCyan
        )

        // Layer assignment chips
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(doc.layers) { layer ->
                FilterChip(
                    selected = first.layerName == layer.name,
                    onClick = { onUpdateProperties(layer.name, null, false, null, false, null, null) },
                    label = { Text(layer.name) }
                )
            }
        }

        // Color swatches + ByLayer
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                FilterChip(
                    selected = first.colorArgb == null,
                    onClick = { onUpdateProperties(null, null, true, null, false, null, null) },
                    label = { Text("ByLayer") }
                )
            }
            items(AciColors.presetSwatches) { (_, argb) ->
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(if (first.colorArgb == argb) 2.5.dp else 1.dp, if (first.colorArgb == argb) CadCyan else Color.Gray, CircleShape)
                        .clickable { onUpdateProperties(null, argb, false, null, false, null, null) }
                )
            }
        }

        // LineType selector
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            item {
                FilterChip(
                    selected = first.lineType == null,
                    onClick = { onUpdateProperties(null, null, false, null, true, null, null) },
                    label = { Text("LT: ByLayer") }
                )
            }
            items(CadLineType.entries) { lt ->
                FilterChip(
                    selected = first.lineType == lt,
                    onClick = { onUpdateProperties(null, null, false, lt, false, null, null) },
                    label = { Text(lt.displayName) }
                )
            }
        }

        // LineWeight selector
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            items(listOf(0.13f, 0.18f, 0.25f, 0.35f, 0.50f, 0.70f)) { lw ->
                FilterChip(
                    selected = first.lineWeightMm == lw,
                    onClick = { onUpdateProperties(null, null, false, null, false, lw, null) },
                    label = { Text("${lw}mm", fontFamily = JetBrainsMonoFamily) }
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Opacity", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = 1f - first.transparency,
                onValueChange = { v -> onUpdateProperties(null, null, false, null, false, null, (1f - v).coerceIn(0f, 0.9f)) },
                valueRange = 0.1f..1f,
                modifier = Modifier.weight(1f)
            )
            Text("${((1f - first.transparency) * 100).toInt()}%", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall)
        }

        // Single-entity exact geometry inspection & editing
        if (selectedEntities.size == 1) {
            SingleEntityGeometryEditor(doc, first, onUpdateGeometry)
        }
    }
}

@Composable
private fun SingleEntityGeometryEditor(
    doc: CadDocument,
    entity: CadEntity,
    onUpdateGeometry: (CadEntity) -> Unit
) {
    when (entity) {
        is CadCircle -> {
            var cxText by remember(entity.id, entity.center) { mutableStateOf(String.format(Locale.US, "%.2f", entity.center.x)) }
            var cyText by remember(entity.id, entity.center) { mutableStateOf(String.format(Locale.US, "%.2f", entity.center.y)) }
            var rText by remember(entity.id, entity.radius) { mutableStateOf(String.format(Locale.US, "%.2f", entity.radius)) }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    String.format(Locale.US, "Dia: %.2f • Circum: %.2f • Area: %.2f", entity.radius * 2, 2 * PI * entity.radius, PI * entity.radius * entity.radius),
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.labelSmall
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = cxText, onValueChange = { cxText = it }, label = { Text("CX") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = cyText, onValueChange = { cyText = it }, label = { Text("CY") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = rText, onValueChange = { rText = it }, label = { Text("R") }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(onClick = {
                        val cx = cxText.toDoubleOrNull() ?: entity.center.x
                        val cy = cyText.toDoubleOrNull() ?: entity.center.y
                        val r = rText.toDoubleOrNull()?.coerceAtLeast(0.01) ?: entity.radius
                        onUpdateGeometry(entity.copy(center = Vec2(cx, cy), radius = r))
                    }) { Text("Set") }
                }
            }
        }
        is CadLine -> {
            val len = entity.start.distanceTo(entity.end)
            val ang = (entity.end - entity.start).angleDeg()
            var x1 by remember(entity.id, entity.start) { mutableStateOf(String.format(Locale.US, "%.2f", entity.start.x)) }
            var y1 by remember(entity.id, entity.start) { mutableStateOf(String.format(Locale.US, "%.2f", entity.start.y)) }
            var x2 by remember(entity.id, entity.end) { mutableStateOf(String.format(Locale.US, "%.2f", entity.end.x)) }
            var y2 by remember(entity.id, entity.end) { mutableStateOf(String.format(Locale.US, "%.2f", entity.end.y)) }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Len: ${CadFormatter.formatLength(len, doc.units, doc.unitFormat, doc.dimensionStyle.decimalPrecision)} | ∠${CadFormatter.formatAngle(ang, doc.angleFormat, doc.anglePrecision, doc.angleClockwise)}",
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.labelSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = x1, onValueChange = { x1 = it }, label = { Text("X1") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = y1, onValueChange = { y1 = it }, label = { Text("Y1") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = x2, onValueChange = { x2 = it }, label = { Text("X2") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = y2, onValueChange = { y2 = it }, label = { Text("Y2") }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(onClick = {
                        onUpdateGeometry(
                            entity.copy(
                                start = Vec2(x1.toDoubleOrNull() ?: entity.start.x, y1.toDoubleOrNull() ?: entity.start.y),
                                end = Vec2(x2.toDoubleOrNull() ?: entity.end.x, y2.toDoubleOrNull() ?: entity.end.y)
                            )
                        )
                    }) { Text("Set") }
                }
            }
        }
        is CadArc -> {
            var rText by remember(entity.id, entity.radius) { mutableStateOf(String.format(Locale.US, "%.2f", entity.radius)) }
            var sAng by remember(entity.id, entity.startAngleDeg) { mutableStateOf(String.format(Locale.US, "%.1f", entity.startAngleDeg)) }
            var eAng by remember(entity.id, entity.endAngleDeg) { mutableStateOf(String.format(Locale.US, "%.1f", entity.endAngleDeg)) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(value = rText, onValueChange = { rText = it }, label = { Text("R") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = sAng, onValueChange = { sAng = it }, label = { Text("Start°") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = eAng, onValueChange = { eAng = it }, label = { Text("End°") }, singleLine = true, modifier = Modifier.weight(1f))
                Button(onClick = {
                    onUpdateGeometry(
                        entity.copy(
                            radius = rText.toDoubleOrNull()?.coerceAtLeast(0.01) ?: entity.radius,
                            startAngleDeg = sAng.toDoubleOrNull() ?: entity.startAngleDeg,
                            endAngleDeg = eAng.toDoubleOrNull() ?: entity.endAngleDeg
                        )
                    )
                }) { Text("Set") }
            }
        }
        is CadPolyline -> {
            val (area, length) = GeometryEngine.polygonAreaAndPerimeter(entity.points, entity.isClosed)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "${entity.points.size} pts • Len: ${String.format(Locale.US, "%.2f", length)}" +
                        if (entity.isClosed) " • Area: ${String.format(Locale.US, "%.2f", area)}" else "",
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.weight(1f)
                )
                Checkbox(
                    checked = entity.isClosed,
                    onCheckedChange = { closed -> onUpdateGeometry(entity.copy(isClosed = closed)) }
                )
                Text("Closed", style = MaterialTheme.typography.labelSmall)
            }
        }
        is CadText -> {
            var txt by remember(entity.id, entity.text) { mutableStateOf(entity.text) }
            var hTxt by remember(entity.id, entity.height) { mutableStateOf(String.format(Locale.US, "%.2f", entity.height)) }
            var rotTxt by remember(entity.id, entity.rotationDeg) { mutableStateOf(String.format(Locale.US, "%.1f", entity.rotationDeg)) }
            var isMt by remember(entity.id, entity.isMultiline) { mutableStateOf(entity.isMultiline) }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = txt,
                    onValueChange = { txt = it },
                    label = { Text(if (isMt) "Multiline Text (MTEXT)" else "Text") },
                    singleLine = !isMt,
                    maxLines = if (isMt) 4 else 1,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = hTxt, onValueChange = { hTxt = it }, label = { Text("H") }, singleLine = true, modifier = Modifier.weight(0.8f))
                    OutlinedTextField(value = rotTxt, onValueChange = { rotTxt = it }, label = { Text("Rot°") }, singleLine = true, modifier = Modifier.weight(0.8f))
                    FilterChip(
                        selected = isMt,
                        onClick = {
                            isMt = !isMt
                            onUpdateGeometry(entity.copy(isMultiline = isMt))
                        },
                        label = { Text("MTEXT") }
                    )
                    Button(onClick = {
                        onUpdateGeometry(
                            entity.copy(
                                text = txt,
                                height = hTxt.toDoubleOrNull()?.coerceIn(0.5, 500.0) ?: entity.height,
                                rotationDeg = rotTxt.toDoubleOrNull() ?: entity.rotationDeg,
                                isMultiline = isMt
                            )
                        )
                    }) { Text("Set") }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(doc.textStyles) { st ->
                        FilterChip(
                            selected = entity.textStyleName.equals(st.name, ignoreCase = true),
                            onClick = { onUpdateGeometry(entity.copy(textStyleName = st.name)) },
                            label = { Text(st.name) }
                        )
                    }
                    items(CadTextAlignment.entries) { align ->
                        FilterChip(
                            selected = entity.alignment == align,
                            onClick = { onUpdateGeometry(entity.copy(alignment = align)) },
                            label = { Text(align.label) }
                        )
                    }
                }
            }
        }
        is CadHatch -> {
            var pattern by remember(entity.id, entity.patternName) { mutableStateOf(entity.patternName) }
            var scaleTxt by remember(entity.id, entity.scale) { mutableStateOf(String.format(Locale.US, "%.2f", entity.scale)) }
            var angTxt by remember(entity.id, entity.angleDeg) { mutableStateOf(String.format(Locale.US, "%.1f", entity.angleDeg)) }
            var solid by remember(entity.id, entity.solidFill) { mutableStateOf(entity.solidFill) }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("ANSI31", "ANSI32", "CROSS", "DOTS", "SOLID")) { p ->
                        FilterChip(
                            selected = pattern.equals(p, ignoreCase = true),
                            onClick = {
                                pattern = p
                                solid = p == "SOLID"
                                onUpdateGeometry(entity.copy(patternName = p, solidFill = p == "SOLID"))
                            },
                            label = { Text(p) }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = scaleTxt, onValueChange = { scaleTxt = it }, label = { Text("Scale") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = angTxt, onValueChange = { angTxt = it }, label = { Text("Angle°") }, singleLine = true, modifier = Modifier.weight(1f))
                    Checkbox(
                        checked = solid,
                        onCheckedChange = {
                            solid = it
                            onUpdateGeometry(entity.copy(solidFill = it))
                        }
                    )
                    Text("Solid", style = MaterialTheme.typography.labelSmall)
                    Button(onClick = {
                        onUpdateGeometry(
                            entity.copy(
                                patternName = pattern.trim().ifEmpty { "ANSI31" },
                                scale = scaleTxt.toDoubleOrNull()?.coerceIn(0.1, 100.0) ?: entity.scale,
                                angleDeg = angTxt.toDoubleOrNull() ?: entity.angleDeg,
                                solidFill = solid
                            )
                        )
                    }) { Text("Set") }
                }
            }
        }
        is CadMultiline -> {
            var widthTxt by remember(entity.id, entity.width) { mutableStateOf(String.format(Locale.US, "%.2f", entity.width)) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${entity.points.size} pts", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall)
                OutlinedTextField(value = widthTxt, onValueChange = { widthTxt = it }, label = { Text("Width") }, singleLine = true, modifier = Modifier.weight(1f))
                Checkbox(
                    checked = entity.isClosed,
                    onCheckedChange = { closed -> onUpdateGeometry(entity.copy(isClosed = closed)) }
                )
                Text("Closed", style = MaterialTheme.typography.labelSmall)
                Button(onClick = {
                    onUpdateGeometry(
                        entity.copy(width = widthTxt.toDoubleOrNull()?.coerceIn(0.5, 500.0) ?: entity.width)
                    )
                }) { Text("Set") }
            }
        }
        is CadDimension -> {
            var note by remember(entity.id, entity.leaderLabel, entity.textOverride) {
                mutableStateOf(entity.textOverride ?: entity.leaderLabel)
            }
            val valNum = GeometryEngine.computeDimensionValue(entity, doc.dimensionStyle.scaleFactor)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Computed: ${CadFormatter.formatDimText(doc, entity.dimType, valNum)}",
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.labelSmall
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Dimension / Callout Override") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        onUpdateGeometry(entity.copy(textOverride = note.ifBlank { null }, leaderLabel = note))
                    }) { Text("Set") }
                }
            }
        }
        is CadBlockReference -> {
            var sx by remember(entity.id, entity.scaleX) { mutableStateOf(String.format(Locale.US, "%.2f", entity.scaleX)) }
            var rot by remember(entity.id, entity.rotationDeg) { mutableStateOf(String.format(Locale.US, "%.1f", entity.rotationDeg)) }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Block '${entity.blockName}' @ (${String.format(Locale.US, "%.1f, %.1f", entity.insertionPoint.x, entity.insertionPoint.y)})",
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.labelSmall
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = sx, onValueChange = { sx = it }, label = { Text("Scale") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = rot, onValueChange = { rot = it }, label = { Text("Rot°") }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(onClick = {
                        val s = sx.toDoubleOrNull()?.coerceIn(0.05, 100.0) ?: entity.scaleX
                        val r = rot.toDoubleOrNull() ?: entity.rotationDeg
                        onUpdateGeometry(entity.copy(scaleX = s, scaleY = s, rotationDeg = r))
                    }) { Text("Set") }
                }
            }
        }
        else -> Unit
    }
}
