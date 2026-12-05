package com.example.ui.workspace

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import com.example.cad.model.CadEntity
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.cad.geometry.CadFormatter
import com.example.cad.model.AciColors
import com.example.cad.model.CadAngleFormat
import com.example.cad.model.CadDocument
import com.example.cad.model.CadGridStyle
import com.example.cad.model.CadSourceFormat
import com.example.cad.model.CadTextAlignment
import com.example.cad.model.CadTextFont
import com.example.cad.model.CadTextStyle
import com.example.cad.model.CadUnitFormat
import com.example.cad.model.CadUnits
import com.example.cad.model.DimArrowStyle
import com.example.cad.model.DimensionStyle
import com.example.cad.model.DimensionTextPosition
import com.example.cad.model.DimensionType
import com.example.cad.io.ExportBackgroundMode
import com.example.cad.io.ExportColorMode
import com.example.cad.io.ExportConfig
import com.example.cad.io.ExportFormat
import com.example.cad.io.ExportOrientation
import com.example.cad.io.ExportPaperSize
import com.example.cad.io.ExportResolutionPreset
import com.example.cad.model.OsnapType
import com.example.cad.model.SnapSettings
import com.example.cad.model.Vec2
import com.example.ui.theme.CadAmber
import com.example.ui.theme.CadCyan
import com.example.ui.theme.JetBrainsMonoFamily
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DimensionSettingsDialog(
    doc: CadDocument,
    onDismiss: () -> Unit,
    onSave: (DimensionStyle) -> Unit
) {
    val style = doc.dimensionStyle
    var styleName by remember { mutableStateOf(style.name) }
    var textHeight by remember { mutableStateOf(style.textHeight.toString()) }
    var arrowSize by remember { mutableStateOf(style.arrowSize.toString()) }
    var scaleFactor by remember { mutableStateOf(style.scaleFactor.toString()) }
    var extOffset by remember { mutableStateOf(style.extensionOffset.toString()) }
    var extExtend by remember { mutableStateOf(style.extensionExtend.toString()) }
    var precision by remember { mutableIntStateOf(style.decimalPrecision) }
    var units by remember { mutableStateOf(style.units) }
    var textPos by remember { mutableStateOf(style.textPosition) }
    var arrowStyle by remember { mutableStateOf(style.arrowheadStyle) }
    var suppressZeros by remember { mutableStateOf(style.suppressTrailingZeros) }
    var textStyleName by remember { mutableStateOf(style.textStyleName) }
    var lineColor by remember { mutableIntStateOf(style.lineColorArgb) }
    var textColor by remember { mutableIntStateOf(style.textColorArgb) }

    val previewFormatted = CadFormatter.formatDimText(
        type = DimensionType.LINEAR,
        value = 125.5 * (scaleFactor.toDoubleOrNull() ?: 1.0),
        precision = precision,
        units = units.shortLabel,
        unitFormat = doc.unitFormat,
        cadUnits = units,
        angleFormat = doc.angleFormat,
        suppressTrailingZeros = suppressZeros
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("dimension_style_dialog"),
        title = { Text("Dimension Style Manager ($styleName)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Standard Presets", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = styleName == "ISO-25",
                        onClick = {
                            styleName = "ISO-25"; textHeight = "3.5"; arrowSize = "2.8"; scaleFactor = "1.0"
                            extOffset = "1.5"; extExtend = "2.0"; arrowStyle = DimArrowStyle.CLOSED_FILLED
                            units = CadUnits.MILLIMETERS; precision = 2
                        },
                        label = { Text("ISO-25") }
                    )
                    FilterChip(
                        selected = styleName == "Architectural",
                        onClick = {
                            styleName = "Architectural"; textHeight = "4.0"; arrowSize = "3.2"; scaleFactor = "1.0"
                            extOffset = "2.0"; extExtend = "2.5"; arrowStyle = DimArrowStyle.ARCHITECTURAL_TICK
                            units = CadUnits.INCHES; precision = 3
                        },
                        label = { Text("Architectural") }
                    )
                    FilterChip(
                        selected = styleName == "Mechanical",
                        onClick = {
                            styleName = "Mechanical"; textHeight = "3.0"; arrowSize = "2.5"; scaleFactor = "1.0"
                            extOffset = "1.2"; extExtend = "1.8"; arrowStyle = DimArrowStyle.OPEN
                            units = CadUnits.MILLIMETERS; precision = 3
                        },
                        label = { Text("Mechanical") }
                    )
                }

                // Live Preview Strip
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF0B1017),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color(0xFF28374D), RoundedCornerShape(10.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(previewFormatted, fontFamily = JetBrainsMonoFamily, color = Color(textColor))
                        Canvas(modifier = Modifier.fillMaxWidth().height(20.dp)) {
                            val lc = Color(lineColor)
                            val y = size.height * 0.5f
                            drawLine(lc, Offset(24f, y), Offset(size.width - 24f, y), strokeWidth = 2.5f)
                            when (arrowStyle) {
                                DimArrowStyle.ARCHITECTURAL_TICK -> {
                                    drawLine(lc, Offset(18f, y + 6f), Offset(30f, y - 6f), strokeWidth = 2.5f)
                                    drawLine(lc, Offset(size.width - 30f, y + 6f), Offset(size.width - 18f, y - 6f), strokeWidth = 2.5f)
                                }
                                DimArrowStyle.DOT -> {
                                    drawCircle(lc, radius = 4f, center = Offset(24f, y))
                                    drawCircle(lc, radius = 4f, center = Offset(size.width - 24f, y))
                                }
                                else -> {
                                    drawCircle(lc, radius = 2.5f, center = Offset(24f, y))
                                    drawCircle(lc, radius = 2.5f, center = Offset(size.width - 24f, y))
                                }
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = textHeight, onValueChange = { textHeight = it }, label = { Text("Text Height") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = arrowSize, onValueChange = { arrowSize = it }, label = { Text("Arrow Size") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = extOffset, onValueChange = { extOffset = it }, label = { Text("Ext Offset") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = extExtend, onValueChange = { extExtend = it }, label = { Text("Ext Extend") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = scaleFactor, onValueChange = { scaleFactor = it }, label = { Text("Scale") }, singleLine = true, modifier = Modifier.weight(1f))
                }

                Text("Arrowhead Style", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DimArrowStyle.entries.forEach { st ->
                        FilterChip(selected = arrowStyle == st, onClick = { arrowStyle = st }, label = { Text(st.label) })
                    }
                }

                Text("Decimal Precision", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (0..4).forEach { p ->
                        FilterChip(selected = precision == p, onClick = { precision = p }, label = { Text(".$p") })
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().clickable { suppressZeros = !suppressZeros },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = suppressZeros, onCheckedChange = { suppressZeros = it })
                    Text("Suppress trailing zeros", style = MaterialTheme.typography.bodySmall)
                }

                Text("Measurement Units", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CadUnits.entries.forEach { u ->
                        FilterChip(selected = units == u, onClick = { units = u }, label = { Text(u.shortLabel) })
                    }
                }

                Text("Text Placement & Style", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DimensionTextPosition.entries.forEach { tp ->
                        FilterChip(selected = textPos == tp, onClick = { textPos = tp }, label = { Text(tp.label) })
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    doc.textStyles.forEach { ts ->
                        FilterChip(
                            selected = textStyleName.equals(ts.name, ignoreCase = true),
                            onClick = { textStyleName = ts.name },
                            label = { Text(ts.name) }
                        )
                    }
                }

                Text("Line Color", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AciColors.presetSwatches.take(7).forEach { (_, argb) ->
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(if (lineColor == argb) 2.5.dp else 1.dp, if (lineColor == argb) CadCyan else Color.Gray, CircleShape)
                                .clickable { lineColor = argb }
                        )
                    }
                }
                Text("Text Color", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AciColors.presetSwatches.take(7).forEach { (_, argb) ->
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(if (textColor == argb) 2.5.dp else 1.dp, if (textColor == argb) CadCyan else Color.Gray, CircleShape)
                                .clickable { textColor = argb }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    style.copy(
                        name = styleName,
                        textHeight = textHeight.toDoubleOrNull()?.coerceIn(0.5, 50.0) ?: style.textHeight,
                        arrowSize = arrowSize.toDoubleOrNull()?.coerceIn(0.5, 40.0) ?: style.arrowSize,
                        scaleFactor = scaleFactor.toDoubleOrNull()?.coerceIn(0.001, 1000.0) ?: style.scaleFactor,
                        extensionOffset = extOffset.toDoubleOrNull()?.coerceIn(0.0, 20.0) ?: style.extensionOffset,
                        extensionExtend = extExtend.toDoubleOrNull()?.coerceIn(0.0, 20.0) ?: style.extensionExtend,
                        decimalPrecision = precision,
                        units = units,
                        textPosition = textPos,
                        arrowheadStyle = arrowStyle,
                        suppressTrailingZeros = suppressZeros,
                        textStyleName = textStyleName,
                        lineColorArgb = lineColor,
                        textColorArgb = textColor
                    )
                )
            }) { Text("Save Style") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DraftingSettingsDialog(
    snapSettings: SnapSettings,
    onUpdateSnapSettings: ((SnapSettings) -> SnapSettings) -> Unit,
    onToggleOsnapMode: (OsnapType) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var gridXStr by remember(snapSettings.effectiveGridX) { mutableStateOf(snapSettings.effectiveGridX.toString()) }
    var gridYStr by remember(snapSettings.effectiveGridY) { mutableStateOf(snapSettings.effectiveGridY.toString()) }
    var snapXStr by remember(snapSettings.effectiveSnapX) { mutableStateOf(snapSettings.effectiveSnapX.toString()) }
    var snapYStr by remember(snapSettings.effectiveSnapY) { mutableStateOf(snapSettings.effectiveSnapY.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("drafting_settings_dialog"),
        title = { Text("Drafting Settings (OSNAP / Grid)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Object Snap") })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Snap & Grid") })
                    Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Polar/Ortho") })
                }

                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (selectedTab) {
                        0 -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Object Snap On (F3)", style = MaterialTheme.typography.titleSmall)
                                Switch(
                                    checked = snapSettings.osnapEnabled,
                                    onCheckedChange = { enabled -> onUpdateSnapSettings { it.copy(osnapEnabled = enabled) } }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Object Snap Tracking (F11)", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = snapSettings.osnapTrackingEnabled,
                                    onCheckedChange = { enabled -> onUpdateSnapSettings { it.copy(osnapTrackingEnabled = enabled) } }
                                )
                            }
                            Text("AutoSnap Aperture: ${snapSettings.snapAperturePx.toInt()} px", style = MaterialTheme.typography.labelLarge)
                            Slider(
                                value = snapSettings.snapAperturePx,
                                onValueChange = { v -> onUpdateSnapSettings { it.copy(snapAperturePx = v) } },
                                valueRange = 12f..48f
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onUpdateSnapSettings { it.copy(enabledOsnaps = OsnapType.entries.toSet()) } },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Select All") }
                                OutlinedButton(
                                    onClick = { onUpdateSnapSettings { it.copy(enabledOsnaps = emptySet()) } },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Clear All") }
                            }
                            OsnapType.entries.forEach { mode ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onToggleOsnapMode(mode) }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(checked = mode in snapSettings.enabledOsnaps, onCheckedChange = { onToggleOsnapMode(mode) })
                                    OsnapSymbolGlyph(mode, Modifier.size(18.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text("${mode.label} (${mode.shortCode})", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }

                        1 -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Display Grid (F7)", style = MaterialTheme.typography.titleSmall)
                                Switch(checked = snapSettings.gridVisible, onCheckedChange = { v -> onUpdateSnapSettings { it.copy(gridVisible = v) } })
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Snap On (F9)", style = MaterialTheme.typography.titleSmall)
                                Switch(checked = snapSettings.gridSnapEnabled, onCheckedChange = { v -> onUpdateSnapSettings { it.copy(gridSnapEnabled = v) } })
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Adaptive Grid Display", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = snapSettings.adaptiveGrid, onCheckedChange = { v -> onUpdateSnapSettings { it.copy(adaptiveGrid = v) } })
                            }

                            Text("Grid Style", style = MaterialTheme.typography.labelLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                CadGridStyle.entries.forEach { gs ->
                                    FilterChip(
                                        selected = snapSettings.gridStyle == gs,
                                        onClick = { onUpdateSnapSettings { it.copy(gridStyle = gs) } },
                                        label = { Text(gs.label) }
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = gridXStr, onValueChange = { gridXStr = it }, label = { Text("Grid X") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = gridYStr, onValueChange = { gridYStr = it }, label = { Text("Grid Y") }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = snapXStr, onValueChange = { snapXStr = it }, label = { Text("Snap X") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = snapYStr, onValueChange = { snapYStr = it }, label = { Text("Snap Y") }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                            Button(
                                onClick = {
                                    val gx = gridXStr.toDoubleOrNull()?.coerceIn(0.1, 1000.0) ?: snapSettings.effectiveGridX
                                    val gy = gridYStr.toDoubleOrNull()?.coerceIn(0.1, 1000.0) ?: snapSettings.effectiveGridY
                                    val sx = snapXStr.toDoubleOrNull()?.coerceIn(0.1, 1000.0) ?: snapSettings.effectiveSnapX
                                    val sy = snapYStr.toDoubleOrNull()?.coerceIn(0.1, 1000.0) ?: snapSettings.effectiveSnapY
                                    onUpdateSnapSettings {
                                        it.copy(
                                            gridSpacing = gx,
                                            gridXSpacing = gx,
                                            gridYSpacing = gy,
                                            snapXSpacing = sx,
                                            snapYSpacing = sy
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Apply Grid & Snap Spacing") }

                            Text("Major Line Every: ${snapSettings.majorLineEvery} intervals", style = MaterialTheme.typography.labelLarge)
                            Slider(
                                value = snapSettings.majorLineEvery.toFloat(),
                                onValueChange = { v -> onUpdateSnapSettings { it.copy(majorLineEvery = v.toInt()) } },
                                valueRange = 2f..12f,
                                steps = 9
                            )
                        }

                        else -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Ortho Mode (F8)", style = MaterialTheme.typography.titleSmall)
                                Switch(checked = snapSettings.orthoMode, onCheckedChange = { v -> onUpdateSnapSettings { it.copy(orthoMode = v) } })
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Polar Tracking (F10)", style = MaterialTheme.typography.titleSmall)
                                Switch(checked = snapSettings.polarTracking, onCheckedChange = { v -> onUpdateSnapSettings { it.copy(polarTracking = v) } })
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Dynamic Input HUD (F12)", style = MaterialTheme.typography.titleSmall)
                                Switch(checked = snapSettings.dynamicInput, onCheckedChange = { v -> onUpdateSnapSettings { it.copy(dynamicInput = v) } })
                            }
                            Text("Polar Increment Angle", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(15.0, 22.5, 30.0, 45.0, 90.0).forEach { deg ->
                                    FilterChip(
                                        selected = snapSettings.polarIncrementDeg == deg,
                                        onClick = { onUpdateSnapSettings { it.copy(polarIncrementDeg = deg) } },
                                        label = { Text("${deg}°") }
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
}

@Composable
private fun OsnapSymbolGlyph(type: OsnapType, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val c = Color(0xFFFFB300)
        val stroke = Stroke(width = 2.4f)
        val w = size.width
        val h = size.height
        val pad = 2f
        when (type) {
            OsnapType.ENDPOINT -> drawRect(c, Offset(pad, pad), Size(w - pad * 2, h - pad * 2), style = stroke)
            OsnapType.MIDPOINT -> {
                val p = Path().apply {
                    moveTo(w * 0.5f, pad)
                    lineTo(pad, h - pad)
                    lineTo(w - pad, h - pad)
                    close()
                }
                drawPath(p, c, style = stroke)
            }
            OsnapType.CENTER -> drawCircle(c, radius = (w - pad * 2) * 0.5f, style = stroke)
            OsnapType.QUADRANT -> {
                val p = Path().apply {
                    moveTo(w * 0.5f, pad)
                    lineTo(w - pad, h * 0.5f)
                    lineTo(w * 0.5f, h - pad)
                    lineTo(pad, h * 0.5f)
                    close()
                }
                drawPath(p, c, style = stroke)
            }
            OsnapType.INTERSECTION -> {
                drawLine(c, Offset(pad, pad), Offset(w - pad, h - pad), strokeWidth = 2.4f)
                drawLine(c, Offset(pad, h - pad), Offset(w - pad, pad), strokeWidth = 2.4f)
            }
            OsnapType.PERPENDICULAR -> {
                drawLine(c, Offset(pad, pad), Offset(pad, h - pad), strokeWidth = 2.4f)
                drawLine(c, Offset(pad, h - pad), Offset(w - pad, h - pad), strokeWidth = 2.4f)
                drawRect(c, Offset(pad, h * 0.5f), Size(w * 0.45f, h * 0.5f - pad), style = stroke)
            }
            OsnapType.TANGENT -> {
                drawCircle(c, radius = (w - pad * 4) * 0.42f, center = Offset(w * 0.5f, h * 0.58f), style = stroke)
                drawLine(c, Offset(pad, pad + 1f), Offset(w - pad, pad + 1f), strokeWidth = 2.4f)
            }
            OsnapType.NEAREST, OsnapType.EXTENSION -> {
                drawLine(c, Offset(pad, pad), Offset(w - pad, pad), strokeWidth = 2.2f)
                drawLine(c, Offset(pad, h - pad), Offset(w - pad, h - pad), strokeWidth = 2.2f)
                drawLine(c, Offset(pad, pad), Offset(w - pad, h - pad), strokeWidth = 2.2f)
                drawLine(c, Offset(w - pad, pad), Offset(pad, h - pad), strokeWidth = 2.2f)
            }
            OsnapType.NODE -> {
                drawCircle(c, radius = (w - pad * 3) * 0.4f, style = stroke)
                drawLine(c, Offset(pad, pad), Offset(w - pad, h - pad), strokeWidth = 2.2f)
                drawLine(c, Offset(pad, h - pad), Offset(w - pad, pad), strokeWidth = 2.2f)
            }
            OsnapType.PARALLEL -> {
                drawLine(c, Offset(pad, h * 0.72f), Offset(w * 0.72f, pad), strokeWidth = 2.4f)
                drawLine(c, Offset(w * 0.28f, h - pad), Offset(w - pad, h * 0.28f), strokeWidth = 2.4f)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TextStyleDialog(
    doc: CadDocument,
    onSetCurrent: (String) -> Unit,
    onCreateOrUpdateStyle: (CadTextStyle) -> Unit,
    onDeleteStyle: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedName by remember { mutableStateOf(doc.currentTextStyleName) }
    val base = doc.textStyleByName(selectedName)
    var fontFamily by remember(selectedName) { mutableStateOf(base.fontFamily) }
    var heightStr by remember(selectedName) { mutableStateOf(base.height.toString()) }
    var widthFactor by remember(selectedName) { mutableFloatStateOf(base.widthFactor.toFloat()) }
    var obliqueDeg by remember(selectedName) { mutableFloatStateOf(base.obliqueAngleDeg.toFloat()) }
    var isBold by remember(selectedName) { mutableStateOf(base.isBold) }
    var isItalic by remember(selectedName) { mutableStateOf(base.isItalic) }
    var alignment by remember(selectedName) { mutableStateOf(base.alignment) }
    var showNewStyleInput by remember { mutableStateOf(false) }
    var newStyleName by remember { mutableStateOf("Notes") }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("text_style_dialog"),
        title = { Text("Text Style Manager (STYLE)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Styles", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { showNewStyleInput = !showNewStyleInput }, modifier = Modifier.height(32.dp)) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New", style = MaterialTheme.typography.labelSmall)
                    }
                    if (!selectedName.equals("Standard", ignoreCase = true)) {
                        IconButton(
                            onClick = {
                                onDeleteStyle(selectedName)
                                selectedName = "Standard"
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.DeleteOutline, "Delete Style", modifier = Modifier.size(18.dp))
                        }
                    }
                }

                if (showNewStyleInput) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = newStyleName, onValueChange = { newStyleName = it }, label = { Text("New Style Name") }, singleLine = true, modifier = Modifier.weight(1f))
                        Button(onClick = {
                            if (newStyleName.isNotBlank()) {
                                val created = base.copy(name = newStyleName.trim())
                                onCreateOrUpdateStyle(created)
                                selectedName = created.name
                                showNewStyleInput = false
                            }
                        }) { Text("Add") }
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    doc.textStyles.forEach { st ->
                        FilterChip(
                            selected = st.name.equals(selectedName, ignoreCase = true),
                            onClick = { selectedName = st.name },
                            label = {
                                Text(if (st.name.equals(doc.currentTextStyleName, ignoreCase = true)) "${st.name} ★" else st.name)
                            }
                        )
                    }
                }

                // Live Specimen Preview
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF0B1017),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color(0xFF28374D), RoundedCornerShape(10.dp))
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        contentAlignment = when (alignment) {
                            CadTextAlignment.LEFT -> Alignment.CenterStart
                            CadTextAlignment.CENTER -> Alignment.Center
                            CadTextAlignment.RIGHT -> Alignment.CenterEnd
                        }
                    ) {
                        Text(
                            text = "AaBbCcDd 123.45 Ø",
                            color = CadAmber,
                            fontFamily = when (fontFamily) {
                                CadTextFont.SIMPLEX_MONO -> FontFamily.Monospace
                                CadTextFont.ARIAL_SANS, CadTextFont.TECHNICAL_CONDENSED -> FontFamily.SansSerif
                                CadTextFont.ROMANS_SERIF -> FontFamily.Serif
                            },
                            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
                            fontStyle = if (isItalic || obliqueDeg > 5f) FontStyle.Italic else FontStyle.Normal,
                            modifier = Modifier.graphicsLayer(scaleX = widthFactor)
                        )
                    }
                }

                Text("Font Family", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CadTextFont.entries.forEach { f ->
                        FilterChip(selected = fontFamily == f, onClick = { fontFamily = f }, label = { Text(f.label) })
                    }
                }

                OutlinedTextField(
                    value = heightStr,
                    onValueChange = { heightStr = it },
                    label = { Text("Default Text Height") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Width Factor: ${String.format(Locale.US, "%.2f", widthFactor)}x", style = MaterialTheme.typography.labelLarge)
                Slider(value = widthFactor, onValueChange = { widthFactor = it }, valueRange = 0.5f..2.0f)

                Text("Oblique Angle: ${obliqueDeg.toInt()}°", style = MaterialTheme.typography.labelLarge)
                Slider(value = obliqueDeg, onValueChange = { obliqueDeg = it }, valueRange = -30f..30f)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = isBold, onClick = { isBold = !isBold }, label = { Text("Bold") })
                    FilterChip(selected = isItalic, onClick = { isItalic = !isItalic }, label = { Text("Italic") })
                }

                Text("Default Justification", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CadTextAlignment.entries.forEach { al ->
                        FilterChip(selected = alignment == al, onClick = { alignment = al }, label = { Text(al.label) })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val updated = CadTextStyle(
                    name = selectedName,
                    fontFamily = fontFamily,
                    height = heightStr.toDoubleOrNull()?.coerceIn(0.5, 500.0) ?: base.height,
                    widthFactor = widthFactor.toDouble(),
                    obliqueAngleDeg = obliqueDeg.toDouble(),
                    isBold = isBold,
                    isItalic = isItalic,
                    alignment = alignment
                )
                onCreateOrUpdateStyle(updated)
                onSetCurrent(selectedName)
                onDismiss()
            }) { Text("Apply & Set Current") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnitSettingsDialog(
    doc: CadDocument,
    onApply: (
        units: CadUnits,
        unitFormat: CadUnitFormat,
        precision: Int,
        angleFormat: CadAngleFormat,
        anglePrecision: Int,
        angleClockwise: Boolean,
        scaleExistingGeometry: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var units by remember { mutableStateOf(doc.units) }
    var unitFormat by remember { mutableStateOf(doc.unitFormat) }
    var precision by remember { mutableIntStateOf(doc.dimensionStyle.decimalPrecision) }
    var angleFormat by remember { mutableStateOf(doc.angleFormat) }
    var anglePrecision by remember { mutableIntStateOf(doc.anglePrecision) }
    var clockwise by remember { mutableStateOf(doc.angleClockwise) }
    var scaleExisting by remember { mutableStateOf(false) }

    val sampleLen = CadFormatter.formatLength(125.5, units, unitFormat, precision)
    val sampleAng = CadFormatter.formatAngle(45.25, angleFormat, anglePrecision, clockwise)

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("unit_settings_dialog"),
        title = { Text("Drawing Units (UNITS)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF0B1017),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color(0xFF28374D), RoundedCornerShape(10.dp))
                ) {
                    Text(
                        text = "Sample: $sampleLen   |   $sampleAng",
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = CadCyan,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Text("Length Format", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CadUnitFormat.entries.forEach { f ->
                        FilterChip(selected = unitFormat == f, onClick = { unitFormat = f }, label = { Text(f.label) })
                    }
                }

                Text("Length Precision", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (0..4).forEach { p ->
                        FilterChip(selected = precision == p, onClick = { precision = p }, label = { Text(".$p") })
                    }
                }

                Text("Angle Format", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CadAngleFormat.entries.forEach { af ->
                        FilterChip(selected = angleFormat == af, onClick = { angleFormat = af }, label = { Text(af.label) })
                    }
                }

                Text("Angle Precision", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (0..4).forEach { ap ->
                        FilterChip(selected = anglePrecision == ap, onClick = { anglePrecision = ap }, label = { Text(".$ap") })
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().clickable { clockwise = !clockwise },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = clockwise, onCheckedChange = { clockwise = it })
                    Text("Measure angles Clockwise", style = MaterialTheme.typography.bodySmall)
                }

                Text("Insertion Scale (Drawing Units)", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CadUnits.entries.forEach { u ->
                        FilterChip(selected = units == u, onClick = { units = u }, label = { Text(u.displayName) })
                    }
                }

                if (units != doc.units) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { scaleExisting = !scaleExisting },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = scaleExisting, onCheckedChange = { scaleExisting = it })
                        Text(
                            "Scale existing geometry from ${doc.units.shortLabel} to ${units.shortLabel}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onApply(units, unitFormat, precision, angleFormat, anglePrecision, clockwise, scaleExisting)
                onDismiss()
            }) { Text("Apply Units") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaceTextDialog(
    doc: CadDocument,
    position: Vec2,
    isMultilineInitial: Boolean = false,
    onConfirm: (text: String, height: Double, rotationDeg: Double, styleName: String, alignment: CadTextAlignment, isMultiline: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val activeStyle = doc.textStyleByName(doc.currentTextStyleName)
    var textContent by remember { mutableStateOf("") }
    var styleName by remember { mutableStateOf(activeStyle.name) }
    var heightStr by remember { mutableStateOf(activeStyle.height.toString()) }
    var rotStr by remember { mutableStateOf("0") }
    var alignment by remember { mutableStateOf(activeStyle.alignment) }
    var isMultiline by remember(position, isMultilineInitial) { mutableStateOf(isMultilineInitial) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("place_text_dialog"),
        title = { Text(if (isMultiline) "Place Multiline Text (MTEXT)" else "Place Drawing Text (TEXT)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    String.format(Locale.US, "Insertion Point: (%.2f, %.2f)", position.x, position.y),
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = CadCyan
                )
                FilterChip(
                    selected = isMultiline,
                    onClick = { isMultiline = !isMultiline },
                    label = { Text("Multiline Text (MTEXT)") }
                )
                OutlinedTextField(
                    value = textContent,
                    onValueChange = { textContent = it },
                    label = { Text(if (isMultiline) "Multiline Text Content" else "Text Content") },
                    singleLine = !isMultiline,
                    minLines = if (isMultiline) 3 else 1,
                    maxLines = if (isMultiline) 6 else 1,
                    modifier = Modifier.fillMaxWidth().testTag("place_text_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = heightStr, onValueChange = { heightStr = it }, label = { Text("Height") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = rotStr, onValueChange = { rotStr = it }, label = { Text("Rotation°") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Text("Text Style", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    doc.textStyles.forEach { st ->
                        FilterChip(
                            selected = styleName.equals(st.name, ignoreCase = true),
                            onClick = {
                                styleName = st.name
                                heightStr = st.height.toString()
                                alignment = st.alignment
                            },
                            label = { Text(st.name) }
                        )
                    }
                }
                Text("Alignment", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CadTextAlignment.entries.forEach { al ->
                        FilterChip(selected = alignment == al, onClick = { alignment = al }, label = { Text(al.label) })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val h = heightStr.toDoubleOrNull() ?: activeStyle.height
                    val rot = rotStr.toDoubleOrNull() ?: 0.0
                    onConfirm(textContent, h, rot, styleName, alignment, isMultiline)
                },
                enabled = textContent.isNotBlank(),
                modifier = Modifier.testTag("place_text_confirm_btn")
            ) { Text("Place Text") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExportConfigDialog(
    drawingName: String,
    initialConfig: ExportConfig = ExportConfig(),
    onConfirmExport: (ExportConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var config by remember(initialConfig) { mutableStateOf(initialConfig) }
    val scrollState = rememberScrollState()
    val isGraphical = config.format in setOf(ExportFormat.PDF, ExportFormat.SVG, ExportFormat.PNG, ExportFormat.JPG)
    val isRaster = config.format == ExportFormat.PNG || config.format == ExportFormat.JPG
    val isPdf = config.format == ExportFormat.PDF

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Export '$drawingName'")
                Text(
                    text = config.summaryDescription(),
                    style = MaterialTheme.typography.labelSmall,
                    color = CadCyan
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Output Format", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ExportFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = config.format == fmt,
                            onClick = { config = config.copy(format = fmt) },
                            label = { Text(fmt.extension.uppercase()) },
                            modifier = Modifier.testTag("export_format_${fmt.extension}")
                        )
                    }
                }

                if (isPdf) {
                    Text("Paper Size", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        com.example.cad.io.ExportPaperSize.entries.forEach { ps ->
                            FilterChip(
                                selected = config.paperSize == ps,
                                onClick = { config = config.copy(paperSize = ps) },
                                label = { Text(ps.label) },
                                modifier = Modifier.testTag("export_paper_${ps.name.lowercase()}")
                            )
                        }
                    }

                    Text("Plot Scale", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        com.example.cad.io.ExportScalePreset.entries.forEach { sc ->
                            FilterChip(
                                selected = config.plotScale == sc,
                                onClick = { config = config.copy(plotScale = sc) },
                                label = { Text(sc.label) },
                                modifier = Modifier.testTag("export_scale_${sc.name.lowercase()}")
                            )
                        }
                    }
                }

                if (isPdf || isRaster) {
                    Text("Orientation", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExportOrientation.entries.forEach { orient ->
                            FilterChip(
                                selected = config.orientation == orient,
                                onClick = { config = config.copy(orientation = orient) },
                                label = { Text(orient.label) },
                                modifier = Modifier.testTag("export_orient_${orient.name.lowercase()}")
                            )
                        }
                    }
                }

                if (isRaster) {
                    Text("Resolution", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ExportResolutionPreset.entries.forEach { res ->
                            FilterChip(
                                selected = config.resolutionPreset == res,
                                onClick = { config = config.copy(resolutionPreset = res) },
                                label = { Text(res.label) },
                                modifier = Modifier.testTag("export_res_${res.name.lowercase()}")
                            )
                        }
                    }
                }

                if (isGraphical) {
                    Text("Background Theme", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExportBackgroundMode.entries.forEach { bg ->
                            FilterChip(
                                selected = config.backgroundMode == bg,
                                onClick = { config = config.copy(backgroundMode = bg) },
                                label = { Text(bg.label) },
                                modifier = Modifier.testTag("export_bg_${bg.name.lowercase()}")
                            )
                        }
                    }

                    Text("Color Plot Style", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExportColorMode.entries.forEach { cm ->
                            FilterChip(
                                selected = config.colorMode == cm,
                                onClick = { config = config.copy(colorMode = cm) },
                                label = { Text(cm.label) },
                                modifier = Modifier.testTag("export_color_${cm.name.lowercase()}")
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ExportSettingToggleRow(
                                label = "Plottable Layers Only",
                                subtitle = "Exclude non-plot construction layers",
                                checked = config.plottableLayersOnly,
                                testTag = "export_toggle_plottable",
                                onCheckedChange = { config = config.copy(plottableLayersOnly = it) }
                            )
                            ExportSettingToggleRow(
                                label = "Include Title Block & Border",
                                subtitle = "Draw engineering sheet frame and metadata",
                                checked = config.includeTitleBlock,
                                testTag = "export_toggle_title_block",
                                onCheckedChange = { config = config.copy(includeTitleBlock = it) }
                            )
                            ExportSettingToggleRow(
                                label = "Include Drafting Grid",
                                subtitle = "Render major coordinate grid lines behind geometry",
                                checked = config.includeGrid,
                                testTag = "export_toggle_grid",
                                onCheckedChange = { config = config.copy(includeGrid = it) }
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = when (config.format) {
                                ExportFormat.CADMASTER -> "Exports lossless native .cadmaster archive preserving all hatches, multilines, MText, blocks, layers, layouts, and styles."
                                ExportFormat.DXF -> "Exports complete AC1024 ASCII DXF with all layers, blocks, text styles, dimension styles, and units."
                                else -> "Exports AutoCAD Binary DWG (R2000 AC1015) with layers, entities, and cross-platform DWG compatibility."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmExport(config) },
                modifier = Modifier.testTag("export_confirm_btn")
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export ${config.format.extension.uppercase()}")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("export_cancel_btn")
            ) { Text("Cancel") }
        }
    )
}

@Composable
private fun ExportSettingToggleRow(
    label: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
fun ExportFormatDialog(
    drawingName: String,
    onPickFormat: (ExportFormat) -> Unit,
    onDismiss: () -> Unit
) {
    ExportConfigDialog(
        drawingName = drawingName,
        onConfirmExport = { cfg -> onPickFormat(cfg.format) },
        onDismiss = onDismiss
    )
}

@Composable
fun SaveAsDialog(
    currentName: String,
    currentFormat: CadSourceFormat = CadSourceFormat.DWG,
    onConfirm: (String, CadSourceFormat) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("${currentName}_v2") }
    var format by remember {
        mutableStateOf(
            if (currentFormat == CadSourceFormat.MCAD) CadSourceFormat.CADMASTER else currentFormat
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Drawing As") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("New Drawing Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Drawing Format", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(CadSourceFormat.DWG, CadSourceFormat.DXF, CadSourceFormat.CADMASTER).forEach { fmt ->
                        FilterChip(
                            selected = format == fmt,
                            onClick = { format = fmt },
                            label = { Text(".${fmt.extension.uppercase()}") }
                        )
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onConfirm(name, format) }) { Text("Save Copy") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BlockManagerDialog(
    doc: CadDocument,
    selectedCount: Int,
    onCreateBlock: (String) -> Unit,
    onStartInsertBlock: (String) -> Unit,
    onDeleteBlock: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("Block_${doc.blocks.size + 1}") }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("block_manager_dialog"),
        title = { Text("Block Manager (BLOCK)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("New Block Name") }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(
                        onClick = {
                            if (name.isNotBlank()) {
                                onCreateBlock(name.trim())
                                name = "Block_${doc.blocks.size + 2}"
                            }
                        },
                        enabled = selectedCount > 0 && name.isNotBlank()
                    ) { Text("Create ($selectedCount)") }
                }
                if (doc.blocks.isEmpty()) {
                    Text(
                        "No blocks defined yet. Select drawing entities first, then create a reusable block.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    doc.blocks.values.forEach { blk ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(blk.name, style = MaterialTheme.typography.titleSmall)
                                    Text("${blk.entities.size} entities", style = MaterialTheme.typography.labelSmall, color = CadCyan)
                                }
                                TextButton(onClick = { onStartInsertBlock(blk.name); onDismiss() }) { Text("Insert") }
                                IconButton(onClick = { onDeleteBlock(blk.name) }) {
                                    Icon(Icons.Default.DeleteOutline, "Delete block ${blk.name}")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InsertBlockDialog(
    doc: CadDocument,
    initialBlockName: String,
    initialScale: Double,
    initialRotationDeg: Double,
    onConfirmInsert: (blockName: String, insertionPoint: Vec2?, scale: Double, rotationDeg: Double) -> Unit,
    onDismiss: () -> Unit
) {
    val blockNames = remember(doc.blocks) { doc.blocks.keys.toList() }
    var selectedBlock by remember(doc.blocks, initialBlockName) {
        mutableStateOf(initialBlockName.takeIf { it in doc.blocks } ?: blockNames.firstOrNull().orEmpty())
    }
    var scaleStr by remember { mutableStateOf(initialScale.toString()) }
    var rotStr by remember { mutableStateOf(initialRotationDeg.toString()) }
    var xStr by remember { mutableStateOf("0") }
    var yStr by remember { mutableStateOf("0") }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("insert_block_dialog"),
        title = { Text("Insert Block (INSERT)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (blockNames.isEmpty()) {
                    Text(
                        "No blocks exist in this drawing yet. Select geometry and run BLOCK to create one.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text("Select Block", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        blockNames.forEach { bName ->
                            FilterChip(
                                selected = selectedBlock == bName,
                                onClick = { selectedBlock = bName },
                                label = { Text(bName) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = scaleStr, onValueChange = { scaleStr = it }, label = { Text("Scale") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = rotStr, onValueChange = { rotStr = it }, label = { Text("Rotation°") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = xStr, onValueChange = { xStr = it }, label = { Text("Direct X") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = yStr, onValueChange = { yStr = it }, label = { Text("Direct Y") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
            }
        },
        confirmButton = {
            if (blockNames.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = {
                        onConfirmInsert(
                            selectedBlock,
                            null,
                            scaleStr.toDoubleOrNull()?.coerceIn(0.01, 1000.0) ?: 1.0,
                            rotStr.toDoubleOrNull() ?: 0.0
                        )
                    }) { Text("Tap to Place") }
                    Button(onClick = {
                        onConfirmInsert(
                            selectedBlock,
                            Vec2(xStr.toDoubleOrNull() ?: 0.0, yStr.toDoubleOrNull() ?: 0.0),
                            scaleStr.toDoubleOrNull()?.coerceIn(0.01, 1000.0) ?: 1.0,
                            rotStr.toDoubleOrNull() ?: 0.0
                        )
                    }) { Text("Insert") }
                }
            } else {
                Button(onClick = onDismiss) { Text("OK") }
            }
        },
        dismissButton = {
            if (blockNames.isNotEmpty()) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
fun DesignPropertiesDialog(
    doc: CadDocument,
    onApply: (
        drawingName: String,
        projectGroup: String,
        titleBlockTitle: String,
        titleBlockDrawingNo: String,
        titleBlockAuthor: String,
        paperWidthMm: Double,
        paperHeightMm: Double
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val layout = doc.activeLayout
    var name by remember(doc.id, doc.name) { mutableStateOf(doc.name) }
    var group by remember(doc.id, doc.projectGroup) { mutableStateOf(doc.projectGroup) }
    var tbTitle by remember(layout.id) { mutableStateOf(layout.titleBlockTitle) }
    var tbNo by remember(layout.id) { mutableStateOf(layout.titleBlockDrawingNo) }
    var tbAuthor by remember(layout.id) { mutableStateOf(layout.titleBlockAuthor) }
    var paperW by remember(layout.id) { mutableStateOf(layout.paperWidthMm.toString()) }
    var paperH by remember(layout.id) { mutableStateOf(layout.paperHeightMm.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("design_properties_dialog"),
        title = { Text("Design Properties (${layout.name})") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Drawing Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = group, onValueChange = { group = it }, label = { Text("Project Group") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = tbTitle, onValueChange = { tbTitle = it }, label = { Text("Title Block Heading") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = tbNo, onValueChange = { tbNo = it }, label = { Text("Drawing No.") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = tbAuthor, onValueChange = { tbAuthor = it }, label = { Text("Author") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = paperW, onValueChange = { paperW = it }, label = { Text("Paper W (mm)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = paperH, onValueChange = { paperH = it }, label = { Text("Paper H (mm)") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Text(
                    "Entities: ${doc.entities.size} • Layers: ${doc.layers.size} • Blocks: ${doc.blocks.size}",
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = CadCyan
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onApply(
                    name,
                    group,
                    tbTitle,
                    tbNo,
                    tbAuthor,
                    paperW.toDoubleOrNull() ?: layout.paperWidthMm,
                    paperH.toDoubleOrNull() ?: layout.paperHeightMm
                )
                onDismiss()
            }) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun DrawingExplorerDialog(
    doc: CadDocument,
    onFocusEntity: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(doc.entities, query) {
        doc.entities.filter { e ->
            val typeName = (e::class.simpleName ?: "").removePrefix("Cad")
            query.isBlank() ||
                typeName.contains(query, ignoreCase = true) ||
                e.layerName.contains(query, ignoreCase = true) ||
                (e is CadEntity.CadText && e.text.contains(query, ignoreCase = true)) ||
                (e is CadEntity.CadBlockReference && e.blockName.contains(query, ignoreCase = true))
        }.take(60)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("drawing_explorer_dialog"),
        title = { Text("Drawing Explorer (${doc.entities.size})") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    placeholder = { Text("Filter by type, layer, text...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (filtered.isEmpty()) {
                    Text("No matching entities.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    filtered.forEach { entity ->
                        val typeName = (entity::class.simpleName ?: "Entity").removePrefix("Cad")
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (entity.isSelected) CadCyan.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    onFocusEntity(entity.id)
                                    onDismiss()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(typeName, style = MaterialTheme.typography.titleSmall)
                                Text("Layer: ${entity.layerName}", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall, color = CadCyan)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
