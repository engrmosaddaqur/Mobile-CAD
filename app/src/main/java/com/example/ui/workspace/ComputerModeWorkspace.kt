package com.example.ui.workspace

import android.content.pm.ActivityInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.SquareFoot
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Tablet
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.cad.engine.ActiveTool
import com.example.cad.engine.CadWorkspaceUiState
import com.example.cad.engine.CadWorkspaceViewModel
import com.example.cad.engine.DrawTool
import com.example.cad.engine.MeasureTool
import com.example.cad.engine.ModifyTool
import com.example.cad.model.DimensionType
import com.example.data.UserPreferences
import com.example.data.WorkspaceViewMode
import com.example.ui.theme.CadAmber
import com.example.ui.theme.CadCyan
import com.example.ui.theme.CadEmerald
import com.example.ui.theme.JetBrainsMonoFamily

private enum class ClassicInspectorTab(val label: String) {
    LAYERS("Layers"),
    PROPERTIES("Props"),
    BLOCKS("Blocks"),
    DESIGN("Design"),
    EXPLORER("Explorer")
}

private val CLASSIC_MENU_TITLES = listOf(
    "File", "Edit", "View", "Insert", "Format", "Tools",
    "Draw", "Modify", "Dimension", "Express", "Window", "Help"
)

private val SCALE_PRESETS = listOf(0.60f, 0.75f, 1.00f)

@Composable
fun ComputerModeWorkspace(
    state: CadWorkspaceUiState,
    prefs: UserPreferences,
    viewModel: CadWorkspaceViewModel,
    commandText: String,
    onCommandTextChange: (String) -> Unit,
    onSubmitCommand: () -> Unit,
    onCliFocusChanged: (Boolean) -> Unit,
    onNavigateBack: () -> Unit,
    onNavigateHelp: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenSaveAs: () -> Unit,
    onOpenRename: () -> Unit,
    onOpenFullLayerManager: () -> Unit,
    onOpenBlockManager: () -> Unit,
    onOpenInsertBlock: () -> Unit,
    onOpenDesignProperties: () -> Unit,
    onOpenDrawingExplorer: () -> Unit,
    onOpenDraftingSettings: () -> Unit,
    onOpenTextStyleDialog: () -> Unit,
    onOpenDimSettings: () -> Unit,
    onOpenUnitsDialog: () -> Unit,
    onOpenHistoryDialog: () -> Unit,
    onOpenCustomizeDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var forceLandscape by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(activity, forceLandscape) {
        if (activity != null) {
            activity.requestedOrientation = if (forceLandscape) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    var showLeftRails by rememberSaveable { mutableStateOf(true) }
    var showDimRail by rememberSaveable { mutableStateOf(true) }
    var activeInspector by rememberSaveable { mutableStateOf<ClassicInspectorTab?>(null) }
    var openMenuTitle by remember { mutableStateOf<String?>(null) }
    var showLayerDropdown by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isPhoneNarrow = maxWidth < 600.dp
        val baseDensity = LocalDensity.current
        val targetScale = prefs.computerModeScale.coerceIn(0.55f, 1.0f)
        val effectiveDensity = remember(baseDensity, isPhoneNarrow, targetScale) {
            if (isPhoneNarrow && targetScale < 0.99f) {
                Density(
                    density = (baseDensity.density * targetScale).coerceAtLeast(0.45f),
                    fontScale = (baseDensity.fontScale * 0.92f).coerceAtLeast(0.8f)
                )
            } else {
                baseDensity
            }
        }

        CompositionLocalProvider(LocalDensity provides effectiveDensity) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0E141E))
                    .testTag("computer_mode_workspace")
            ) {
                val dockInspectorSideBySide = maxWidth >= 720.dp
                val virtualWidthDp = maxWidth.value.toInt()
                val virtualHeightDp = maxHeight.value.toInt()

                Column(modifier = Modifier.fillMaxSize()) {
                    // 1. Classic AutoCAD 2007 Title Strip
                    Surface(
                        color = Color(0xFF141E2C),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color(0xFF233246))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = onNavigateBack,
                                modifier = Modifier.size(30.dp).testTag("computer_home_back_btn")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back to Home",
                                    tint = Color(0xFFECF2F8),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Icon(
                                Icons.Default.DesktopWindows,
                                contentDescription = null,
                                tint = CadCyan,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Mobile CAD | ${state.document.name}${if (state.document.isDirty) "*" else ""}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFECF2F8),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onOpenRename() }
                            )
                            Text(
                                text = "${state.document.activeLayout.name} • ${state.document.entities.size} objs • ${virtualWidthDp}×${virtualHeightDp}dp",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                color = CadCyan,
                                maxLines = 1,
                                modifier = Modifier.testTag("computer_screen_size_badge")
                            )

                            if (isPhoneNarrow) {
                                val nextScale = remember(targetScale) {
                                    val idx = SCALE_PRESETS.indexOfFirst { kotlin.math.abs(it - targetScale) < 0.05f }
                                    SCALE_PRESETS[(idx + 1) % SCALE_PRESETS.size]
                                }
                                ClassicTitlePill(
                                    label = "${(targetScale * 100).toInt()}%",
                                    accent = CadAmber,
                                    tag = "computer_scale_cycle_btn",
                                    onClick = { viewModel.setComputerModeScale(nextScale) }
                                )
                            }

                            ClassicTitlePill(
                                label = if (forceLandscape) "Portrait" else "Landscape",
                                icon = Icons.Default.ScreenRotation,
                                accent = if (forceLandscape) CadEmerald else Color(0xFFBFD0E2),
                                tag = "computer_rotate_btn",
                                onClick = { forceLandscape = !forceLandscape }
                            )

                            ClassicTitlePill(
                                label = "Tablet",
                                icon = Icons.Default.Tablet,
                                accent = Color(0xFFBFD0E2),
                                tag = "computer_to_tablet_btn",
                                onClick = {
                                    forceLandscape = false
                                    viewModel.setWorkspaceViewMode(WorkspaceViewMode.TABLET)
                                }
                            )

                            ClassicTitlePill(
                                label = "Mobile",
                                icon = Icons.Default.Smartphone,
                                accent = CadCyan,
                                tag = "computer_mode_exit_btn",
                                onClick = {
                                    forceLandscape = false
                                    viewModel.setWorkspaceViewMode(WorkspaceViewMode.MOBILE)
                                }
                            )
                        }
                    }

                    // 2. Classic Horizontal Menu Bar (File | Edit | View | ... | Help)
                    Surface(
                        color = Color(0xFF1A2535),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color(0xFF233246))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CLASSIC_MENU_TITLES.forEach { title ->
                                Box {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (openMenuTitle == title) CadCyan else Color(0xFFD8E4F0),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(
                                                if (openMenuTitle == title) CadCyan.copy(alpha = 0.18f) else Color.Transparent
                                            )
                                            .clickable { openMenuTitle = title }
                                            .padding(horizontal = 7.dp, vertical = 4.dp)
                                            .testTag("classic_menu_${title.lowercase()}")
                                    )
                                    ClassicMenuDropdown(
                                        menuTitle = title,
                                        expanded = openMenuTitle == title,
                                        onDismiss = { openMenuTitle = null },
                                        state = state,
                                        viewModel = viewModel,
                                        showLeftRails = showLeftRails,
                                        showDimRail = showDimRail,
                                        inspectorOpen = activeInspector != null,
                                        forceLandscape = forceLandscape,
                                        onToggleLeftRails = { showLeftRails = !showLeftRails },
                                        onToggleDimRail = { showDimRail = !showDimRail },
                                        onToggleInspector = { tab ->
                                            activeInspector = if (activeInspector == tab) null else tab
                                        },
                                        onToggleLandscape = { forceLandscape = !forceLandscape },
                                        onSwitchToTabletMode = {
                                            forceLandscape = false
                                            viewModel.setWorkspaceViewMode(WorkspaceViewMode.TABLET)
                                        },
                                        onExitComputerMode = {
                                            forceLandscape = false
                                            viewModel.setWorkspaceViewMode(WorkspaceViewMode.MOBILE)
                                        },
                                        onNavigateBack = onNavigateBack,
                                        onNavigateHelp = onNavigateHelp,
                                        onOpenImport = onOpenImport,
                                        onOpenExport = onOpenExport,
                                        onOpenSaveAs = onOpenSaveAs,
                                        onOpenRename = onOpenRename,
                                        onOpenFullLayerManager = onOpenFullLayerManager,
                                        onOpenBlockManager = onOpenBlockManager,
                                        onOpenInsertBlock = onOpenInsertBlock,
                                        onOpenDesignProperties = onOpenDesignProperties,
                                        onOpenDrawingExplorer = onOpenDrawingExplorer,
                                        onOpenDraftingSettings = onOpenDraftingSettings,
                                        onOpenTextStyleDialog = onOpenTextStyleDialog,
                                        onOpenDimSettings = onOpenDimSettings,
                                        onOpenUnitsDialog = onOpenUnitsDialog,
                                        onOpenHistoryDialog = onOpenHistoryDialog,
                                        onOpenCustomizeDialog = onOpenCustomizeDialog
                                    )
                                }
                            }
                        }
                    }

                    // 3. Classic Standard Toolbar
                    Surface(
                        color = Color(0xFF151E2B),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color(0xFF233246))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            ClassicStdIconBtn(Icons.Default.Save, "Save", tint = if (state.document.isDirty) CadAmber else Color(0xFFECF2F8)) { viewModel.saveDrawing() }
                            ClassicStdIconBtn(Icons.Default.UploadFile, "Import") { onOpenImport() }
                            ClassicStdIconBtn(Icons.Default.FileDownload, "Export") { onOpenExport() }
                            ClassicStdIconBtn(Icons.Default.Print, "Plot Preview") { viewModel.setPlotPreview(true) }
                            ClassicToolbarDivider()
                            ClassicStdIconBtn(Icons.AutoMirrored.Filled.Undo, "Undo", enabled = state.canUndo) { viewModel.undo() }
                            ClassicStdIconBtn(Icons.AutoMirrored.Filled.Redo, "Redo", enabled = state.canRedo) { viewModel.redo() }
                            ClassicStdIconBtn(Icons.Default.ContentCut, "Cut", enabled = state.selectedEntities.isNotEmpty()) { viewModel.cutSelection() }
                            ClassicStdIconBtn(Icons.Default.ContentCopy, "Copy", enabled = state.selectedEntities.isNotEmpty()) { viewModel.copySelection() }
                            ClassicStdIconBtn(Icons.Default.ContentPaste, "Paste", enabled = state.clipboardEntities.isNotEmpty()) { viewModel.pasteSelection() }
                            ClassicToolbarDivider()
                            ClassicStdIconBtn(
                                Icons.Default.PanTool,
                                "Pan",
                                active = state.activeTool is ActiveTool.Pan
                            ) {
                                viewModel.selectTool(if (state.activeTool is ActiveTool.Pan) ActiveTool.Select else ActiveTool.Pan)
                            }
                            ClassicStdIconBtn(Icons.Default.ZoomIn, "Zoom In") { viewModel.zoomInStep() }
                            ClassicStdIconBtn(Icons.Default.ZoomOut, "Zoom Out") { viewModel.zoomOutStep() }
                            ClassicStdIconBtn(Icons.Default.FitScreen, "Zoom Extents") { viewModel.zoomExtents() }
                            ClassicStdIconBtn(
                                Icons.Default.CropFree,
                                "Zoom Window",
                                active = state.activeTool is ActiveTool.ZoomWindow
                            ) { viewModel.selectTool(ActiveTool.ZoomWindow) }
                            ClassicToolbarDivider()

                            // Active Layer Selector Combo
                            Box {
                                val activeLayer = state.document.layerByName(state.document.currentLayerName)
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xFF0E141E))
                                        .border(1.dp, Color(0xFF2D3E55), RoundedCornerShape(4.dp))
                                        .clickable { showLayerDropdown = true }
                                        .padding(horizontal = 6.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .background(Color(activeLayer.colorArgb), RoundedCornerShape(2.dp))
                                    )
                                    Text(
                                        text = activeLayer.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        color = Color(0xFFECF2F8),
                                        maxLines = 1
                                    )
                                }
                                DropdownMenu(expanded = showLayerDropdown, onDismissRequest = { showLayerDropdown = false }) {
                                    state.document.layers.forEach { layer ->
                                        DropdownMenuItem(
                                            text = { Text(layer.name, fontFamily = JetBrainsMonoFamily) },
                                            leadingIcon = {
                                                Box(
                                                    modifier = Modifier
                                                        .size(10.dp)
                                                        .background(Color(layer.colorArgb), RoundedCornerShape(2.dp))
                                                )
                                            },
                                            onClick = {
                                                viewModel.setCurrentLayer(layer.name)
                                                showLayerDropdown = false
                                            }
                                        )
                                    }
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Layer Properties Manager...") },
                                        leadingIcon = { Icon(Icons.Default.Layers, null) },
                                        onClick = { showLayerDropdown = false; onOpenFullLayerManager() }
                                    )
                                }
                            }

                            ClassicStdIconBtn(Icons.Default.Build, "Customize CUI") { onOpenCustomizeDialog() }
                            ClassicStdIconBtn(Icons.Default.Fullscreen, "Full Screen") { viewModel.setFullScreen(true) }
                        }
                    }

                    // 4. Center Workspace: Left DRAW+MODIFY | Black Model Space | Right DIM | Inspector
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            if (showLeftRails) {
                                ClassicDrawModifyToolbars(
                                    activeTool = state.activeTool,
                                    onSelectTool = viewModel::selectTool,
                                    onCollapse = { showLeftRails = false }
                                )
                            } else {
                                ClassicCollapsedStrip(
                                    label = "DRAW",
                                    icon = Icons.Default.ChevronRight,
                                    onClick = { showLeftRails = true }
                                )
                            }

                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                CadCanvasView(
                                    state = state,
                                    canvasTheme = prefs.canvasTheme,
                                    showCrosshairCoords = prefs.showCrosshairCoords,
                                    hardwareConfig = state.customization.hardwareAccel,
                                    touchConfig = state.customization.touchGestures,
                                    isFullScreen = false,
                                    onToggleFullScreen = viewModel::toggleFullScreen,
                                    onViewportSizeChanged = viewModel::onViewportSizeChanged,
                                    onPinchOrPan = viewModel::onPinchOrPan,
                                    onPanFlingDelta = viewModel::panRawDelta,
                                    onMouseWheelZoom = viewModel::onMouseWheelZoom,
                                    onPointerHover = viewModel::onPointerHover,
                                    onTap = viewModel::onCanvasTap,
                                    onDoubleTap = viewModel::handleDoubleTap,
                                    onLongPress = { viewModel.handleLongPress() },
                                    onLongPressAt = viewModel::handleLongPress,
                                    onTwoFingerTap = viewModel::handleTwoFingerTap,
                                    onThreeFingerTap = viewModel::handleThreeFingerTap,
                                    onSingleDragStart = viewModel::onSingleFingerDragStart,
                                    onSingleDrag = viewModel::onSingleFingerDrag,
                                    onSingleDragEnd = viewModel::onSingleFingerDragEnd,
                                    onCanvasDensityChanged = viewModel::onCanvasDensityChanged,
                                    onToggleSnapLock = viewModel::toggleLockCurrentSnap,
                                    onCycleSnapCandidate = viewModel::cycleSnapCandidate,
                                    onZoomIn = viewModel::zoomInStep,
                                    onZoomOut = viewModel::zoomOutStep,
                                    onZoomExtents = viewModel::zoomExtents,
                                    onZoomAll = viewModel::zoomAll,
                                    onZoomWindow = { viewModel.selectTool(ActiveTool.ZoomWindow) },
                                    onZoomPrevious = viewModel::zoomPrevious,
                                    onTogglePanTool = {
                                        val next = if (state.activeTool is ActiveTool.Pan) ActiveTool.Select else ActiveTool.Pan
                                        viewModel.selectTool(next)
                                    },
                                    onClearMeasurement = viewModel::clearMeasurement,
                                    onDismissGripMenu = viewModel::dismissGripQuickMenu,
                                    onGripStretch = viewModel::startArmedGripStretch,
                                    onGripModify = viewModel::triggerGripQuickModify,
                                    onOpenDynamicInputEditor = viewModel::openDynamicInputEditor,
                                    onDismissDynamicInputEditor = viewModel::dismissDynamicInputEditor,
                                    onSubmitDynamicInput = viewModel::submitDynamicInput
                                )
                            }

                            if (showDimRail) {
                                ClassicDimensionToolbar(
                                    activeTool = state.activeTool,
                                    onSelectSmart = { viewModel.selectTool(ActiveTool.Dimensioning) },
                                    onSelectDimension = { viewModel.selectTool(ActiveTool.Dimension(it)) },
                                    onOpenDimSettings = onOpenDimSettings,
                                    onCollapse = { showDimRail = false }
                                )
                            } else {
                                ClassicCollapsedStrip(
                                    label = "DIM",
                                    icon = Icons.Default.ChevronLeft,
                                    onClick = { showDimRail = true }
                                )
                            }

                            if (dockInspectorSideBySide && activeInspector != null) {
                                ClassicInspectorDock(
                                    activeTab = activeInspector!!,
                                    state = state,
                                    viewModel = viewModel,
                                    onSelectTab = { activeInspector = it },
                                    onClose = { activeInspector = null },
                                    onOpenFullLayerManager = onOpenFullLayerManager,
                                    onOpenBlockManager = onOpenBlockManager,
                                    onOpenDesignProperties = onOpenDesignProperties,
                                    onOpenDrawingExplorer = onOpenDrawingExplorer,
                                    modifier = Modifier.width(236.dp).fillMaxHeight()
                                )
                            }

                            // Thin right-edge inspector launcher strip
                            ClassicInspectorLauncherStrip(
                                activeTab = activeInspector,
                                onToggleTab = { tab ->
                                    activeInspector = if (activeInspector == tab) null else tab
                                }
                            )
                        }

                        // Overlay Inspector on narrower virtual viewports so canvas keeps full space
                        if (!dockInspectorSideBySide && activeInspector != null) {
                            ClassicInspectorDock(
                                activeTab = activeInspector!!,
                                state = state,
                                viewModel = viewModel,
                                onSelectTab = { activeInspector = it },
                                onClose = { activeInspector = null },
                                onOpenFullLayerManager = onOpenFullLayerManager,
                                onOpenBlockManager = onOpenBlockManager,
                                onOpenDesignProperties = onOpenDesignProperties,
                                onOpenDrawingExplorer = onOpenDrawingExplorer,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 26.dp)
                                    .width(226.dp)
                                    .fillMaxHeight()
                            )
                        }
                    }

                    // 5. Classic Bottom Chrome: Model/Layouts + Active Command Actions + Command Line + Status Bar
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            ModelLayoutTabsRow(
                                state = state,
                                onSwitchLayout = viewModel::switchLayout,
                                onAddLayout = viewModel::addLayout,
                                onRenameLayout = viewModel::renameLayout,
                                onDeleteLayout = viewModel::deleteLayout
                            )

                            if (state.session.collectedPoints.isNotEmpty() || state.activeTool !is ActiveTool.Select) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFF131B26))
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${state.activeTool.displayName}: ${state.session.collectedPoints.size} pt(s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        color = CadCyan,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (state.session.collectedPoints.size >= 3 && state.activeTool is ActiveTool.Draw) {
                                        TextButton(
                                            onClick = { viewModel.finishActiveTool(closeShape = true) },
                                            modifier = Modifier.height(26.dp)
                                        ) {
                                            Text("Close", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    if (state.session.collectedPoints.isNotEmpty()) {
                                        Button(
                                            onClick = { viewModel.finishActiveTool(closeShape = false) },
                                            modifier = Modifier.height(26.dp)
                                        ) {
                                            Text("Done", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    TextButton(
                                        onClick = { viewModel.executeShortcutAction("act:CANCEL") },
                                        modifier = Modifier.height(26.dp)
                                    ) {
                                        Text("Esc", style = MaterialTheme.typography.labelSmall, color = CadAmber)
                                    }
                                }
                            }

                            CommandLineBar(
                                state = state,
                                commandText = commandText,
                                onCommandTextChange = onCommandTextChange,
                                onSubmit = onSubmitCommand,
                                onToggleExpand = viewModel::toggleCommandBarExpanded,
                                onCliFocusChanged = onCliFocusChanged
                            )

                            CadStatusBar(
                                state = state,
                                onToggleOsnap = viewModel::toggleOsnap,
                                onToggleOsnapMode = viewModel::toggleOsnapMode,
                                onOpenOsnapMenu = onOpenDraftingSettings,
                                onToggleGrid = viewModel::toggleGrid,
                                onToggleGridSnap = viewModel::toggleGridSnap,
                                onToggleOrtho = viewModel::toggleOrtho,
                                onTogglePolar = viewModel::togglePolar,
                                onToggleOtrack = viewModel::toggleOtrack,
                                onToggleLineweight = viewModel::toggleLineweight,
                                onToggleDynamicInput = viewModel::toggleDynamicInput,
                                onOpenUnits = onOpenUnitsDialog
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClassicTitlePill(
    label: String,
    accent: Color,
    tag: String,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 3.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(13.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = JetBrainsMonoFamily,
            color = accent,
            maxLines = 1
        )
    }
}

@Composable
private fun ClassicStdIconBtn(
    icon: ImageVector,
    description: String,
    enabled: Boolean = true,
    active: Boolean = false,
    tint: Color = Color(0xFFECF2F8),
    onClick: () -> Unit
) {
    val effectiveTint = when {
        !enabled -> Color(0xFF5A687A)
        active -> CadCyan
        else -> tint
    }
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) CadCyan.copy(alpha = 0.2f) else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = effectiveTint, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun ClassicToolbarDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = 2.dp)
            .width(1.dp)
            .height(18.dp)
            .background(Color(0xFF2B3B50))
    )
}

@Composable
private fun ClassicDrawModifyToolbars(
    activeTool: ActiveTool,
    onSelectTool: (ActiveTool) -> Unit,
    onCollapse: () -> Unit
) {
    Surface(
        color = Color(0xFF151E2B),
        modifier = Modifier
            .fillMaxHeight()
            .border(1.dp, Color(0xFF233246))
    ) {
        Column(modifier = Modifier.fillMaxHeight()) {
            Row(
                modifier = Modifier
                    .width(64.dp)
                    .background(Color(0xFF1C2838))
                    .padding(horizontal = 3.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("DRW/MOD", style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = CadCyan, maxLines = 1)
                Icon(
                    Icons.Default.ChevronLeft,
                    contentDescription = "Collapse left toolbars",
                    tint = Color(0xFFBFD0E2),
                    modifier = Modifier
                        .size(14.dp)
                        .clickable(onClick = onCollapse)
                )
            }
            Row(modifier = Modifier.weight(1f)) {
                Column(
                    modifier = Modifier
                        .width(32.dp)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    DrawTool.entries.filter { it != DrawTool.TRIANGLE }.forEach { tool ->
                        val selected = activeTool == ActiveTool.Draw(tool)
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (selected) CadCyan.copy(alpha = 0.24f) else Color.Transparent)
                                .clickable { onSelectTool(ActiveTool.Draw(tool)) }
                                .testTag("pc_draw_${tool.commandName.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                toolIconForId("DRAW:${tool.commandName}"),
                                contentDescription = tool.label,
                                tint = if (selected) CadCyan else Color(0xFFD8E4F0),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(Color(0xFF233246))
                )
                Column(
                    modifier = Modifier
                        .width(31.dp)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    ModifyTool.entries
                        .filter { it != ModifyTool.DELETE && it != ModifyTool.UNDO && it != ModifyTool.REDO }
                        .forEach { tool ->
                            val selected = activeTool == ActiveTool.Modify(tool)
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (selected) CadCyan.copy(alpha = 0.24f) else Color.Transparent)
                                    .clickable { onSelectTool(ActiveTool.Modify(tool)) }
                                    .testTag("pc_mod_${tool.commandName.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    toolIconForId("MOD:${tool.commandName}"),
                                    contentDescription = tool.label,
                                    tint = if (selected) CadCyan else Color(0xFFD8E4F0),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                }
            }
        }
    }
}

@Composable
private fun ClassicDimensionToolbar(
    activeTool: ActiveTool,
    onSelectSmart: () -> Unit,
    onSelectDimension: (DimensionType) -> Unit,
    onOpenDimSettings: () -> Unit,
    onCollapse: () -> Unit
) {
    Surface(
        color = Color(0xFF151E2B),
        modifier = Modifier
            .width(34.dp)
            .fillMaxHeight()
            .border(1.dp, Color(0xFF233246))
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clickable(onClick = onCollapse),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.ChevronRight, contentDescription = "Collapse dimension bar", tint = Color(0xFFBFD0E2), modifier = Modifier.size(14.dp))
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (activeTool is ActiveTool.Dimensioning) CadCyan.copy(alpha = 0.24f) else Color.Transparent)
                    .clickable(onClick = onSelectSmart)
                    .testTag("pc_dim_smart"),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.SquareFoot, contentDescription = "Smart Dimension", tint = if (activeTool is ActiveTool.Dimensioning) CadCyan else CadAmber, modifier = Modifier.size(16.dp))
            }
            DimensionType.entries.forEach { type ->
                val selected = activeTool == ActiveTool.Dimension(type)
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (selected) CadCyan.copy(alpha = 0.24f) else Color.Transparent)
                        .clickable { onSelectDimension(type) }
                        .testTag("pc_dim_${type.commandName.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Straighten, contentDescription = type.label, tint = if (selected) CadCyan else Color(0xFFD8E4F0), modifier = Modifier.size(15.dp))
                }
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(onClick = onOpenDimSettings),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Tune, contentDescription = "Dimension Style", tint = CadAmber, modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
private fun ClassicCollapsedStrip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        color = Color(0xFF1A2535),
        modifier = Modifier
            .width(20.dp)
            .fillMaxHeight()
            .border(1.dp, Color(0xFF233246))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = "Expand $label", tint = CadCyan, modifier = Modifier.size(14.dp))
            Spacer(Modifier.height(4.dp))
            label.forEach { ch ->
                Text(ch.toString(), style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = CadCyan)
            }
        }
    }
}

@Composable
private fun ClassicInspectorLauncherStrip(
    activeTab: ClassicInspectorTab?,
    onToggleTab: (ClassicInspectorTab) -> Unit
) {
    Surface(
        color = Color(0xFF151E2B),
        modifier = Modifier
            .width(26.dp)
            .fillMaxHeight()
            .border(1.dp, Color(0xFF233246))
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val entries = listOf(
                ClassicInspectorTab.LAYERS to Icons.Default.Layers,
                ClassicInspectorTab.PROPERTIES to Icons.Default.Tune,
                ClassicInspectorTab.BLOCKS to Icons.Default.Widgets,
                ClassicInspectorTab.DESIGN to Icons.Default.Info,
                ClassicInspectorTab.EXPLORER to Icons.Default.Search
            )
            entries.forEach { (tab, icon) ->
                val selected = activeTab == tab
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (selected) CadCyan.copy(alpha = 0.24f) else Color.Transparent)
                        .clickable { onToggleTab(tab) }
                        .testTag("pc_inspector_toggle_${tab.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        icon,
                        contentDescription = "${tab.label} Inspector",
                        tint = if (selected) CadCyan else Color(0xFFBFD0E2),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ClassicInspectorDock(
    activeTab: ClassicInspectorTab,
    state: CadWorkspaceUiState,
    viewModel: CadWorkspaceViewModel,
    onSelectTab: (ClassicInspectorTab) -> Unit,
    onClose: () -> Unit,
    onOpenFullLayerManager: () -> Unit,
    onOpenBlockManager: () -> Unit,
    onOpenDesignProperties: () -> Unit,
    onOpenDrawingExplorer: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.border(1.dp, Color(0xFF2B3B50))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1A2535))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                ClassicInspectorTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) CadCyan else Color(0xFFBFD0E2),
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (selected) CadCyan.copy(alpha = 0.18f) else Color.Transparent)
                            .clickable { onSelectTab(tab) }
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Close Inspector",
                    tint = Color(0xFFBFD0E2),
                    modifier = Modifier
                        .size(16.dp)
                        .clickable(onClick = onClose)
                )
            }
            HorizontalDivider()
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (activeTab) {
                    ClassicInspectorTab.LAYERS -> LayerManagerPanel(
                        doc = state.document,
                        onCreateLayer = viewModel::createLayer,
                        onSetCurrentLayer = viewModel::setCurrentLayer,
                        onUpdateLayer = viewModel::updateLayer,
                        onDeleteLayer = viewModel::deleteLayer,
                        onOpenFullLayerManager = onOpenFullLayerManager
                    )
                    ClassicInspectorTab.PROPERTIES -> PropertiesPanel(
                        doc = state.document,
                        selectedEntities = state.selectedEntities,
                        onUpdateProperties = viewModel::updateSelectedProperties,
                        onUpdateGeometry = viewModel::updateSingleEntityGeometry
                    )
                    ClassicInspectorTab.BLOCKS -> BlocksPanel(
                        blocks = state.document.blocks,
                        selectedCount = state.selectedEntities.size,
                        onCreateBlock = { viewModel.createBlockDefinition(it) },
                        onStartInsertBlock = { bName ->
                            viewModel.updateToolConfig { it.copy(insertBlockName = bName) }
                            viewModel.selectTool(ActiveTool.Draw(DrawTool.INSERT))
                        },
                        onDeleteBlock = viewModel::deleteBlockDefinition,
                        onOpenBlockManager = onOpenBlockManager
                    )
                    ClassicInspectorTab.DESIGN -> {
                        val activeLayout = state.document.activeLayout
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Title Block & Metadata", style = MaterialTheme.typography.titleSmall, color = CadCyan)
                            Text("Title: ${activeLayout.titleBlockTitle.ifBlank { state.document.name }}", style = MaterialTheme.typography.bodySmall)
                            Text("Project: ${state.document.projectGroup} • #${activeLayout.titleBlockDrawingNo.ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall)
                            Text("Author: ${activeLayout.titleBlockAuthor.ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall)
                            Text("Paper: ${activeLayout.paperWidthMm.toInt()}×${activeLayout.paperHeightMm.toInt()} mm • Units: ${state.document.units.shortLabel}", style = MaterialTheme.typography.bodySmall)
                            Text("Entities: ${state.document.entities.size} • Layouts: ${state.document.layouts.size}", style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = onOpenDesignProperties, modifier = Modifier.fillMaxWidth()) {
                                Text("Edit Title Block...")
                            }
                        }
                    }
                    ClassicInspectorTab.EXPLORER -> {
                        Column(modifier = Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Entities (${state.document.entities.size})", style = MaterialTheme.typography.titleSmall, color = CadCyan)
                                TextButton(onClick = onOpenDrawingExplorer) { Text("Full View") }
                            }
                            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                items(state.document.entities, key = { it.id }) { entity ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { viewModel.focusEntityById(entity.id) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(entity::class.simpleName?.removePrefix("Cad") ?: "Entity", style = MaterialTheme.typography.labelSmall)
                                            Text(entity.layerName, style = MaterialTheme.typography.labelSmall, color = CadCyan, fontFamily = JetBrainsMonoFamily)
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
}

@Composable
private fun ClassicMenuDropdown(
    menuTitle: String,
    expanded: Boolean,
    onDismiss: () -> Unit,
    state: CadWorkspaceUiState,
    viewModel: CadWorkspaceViewModel,
    showLeftRails: Boolean,
    showDimRail: Boolean,
    inspectorOpen: Boolean,
    forceLandscape: Boolean,
    onToggleLeftRails: () -> Unit,
    onToggleDimRail: () -> Unit,
    onToggleInspector: (ClassicInspectorTab) -> Unit,
    onToggleLandscape: () -> Unit,
    onSwitchToTabletMode: () -> Unit,
    onExitComputerMode: () -> Unit,
    onNavigateBack: () -> Unit,
    onNavigateHelp: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenSaveAs: () -> Unit,
    onOpenRename: () -> Unit,
    onOpenFullLayerManager: () -> Unit,
    onOpenBlockManager: () -> Unit,
    onOpenInsertBlock: () -> Unit,
    onOpenDesignProperties: () -> Unit,
    onOpenDrawingExplorer: () -> Unit,
    onOpenDraftingSettings: () -> Unit,
    onOpenTextStyleDialog: () -> Unit,
    onOpenDimSettings: () -> Unit,
    onOpenUnitsDialog: () -> Unit,
    onOpenHistoryDialog: () -> Unit,
    onOpenCustomizeDialog: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        when (menuTitle) {
            "File" -> {
                DropdownMenuItem(text = { Text("New Blank DWG Drawing") }, leadingIcon = { Icon(Icons.Default.Add, null, tint = CadCyan) }, onClick = { onDismiss(); viewModel.createNewDrawingInWorkspace(com.example.cad.model.CadSourceFormat.DWG) })
                DropdownMenuItem(text = { Text("Save Drawing") }, leadingIcon = { Icon(Icons.Default.Save, null) }, onClick = { onDismiss(); viewModel.saveDrawing() })
                DropdownMenuItem(text = { Text("Save As...") }, leadingIcon = { Icon(Icons.Default.SaveAs, null) }, onClick = { onDismiss(); onOpenSaveAs() })
                DropdownMenuItem(text = { Text("Rename Drawing...") }, onClick = { onDismiss(); onOpenRename() })
                HorizontalDivider()
                DropdownMenuItem(text = { Text("Import (.cadmaster / DXF / DWG)...") }, leadingIcon = { Icon(Icons.Default.UploadFile, null) }, onClick = { onDismiss(); onOpenImport() })
                DropdownMenuItem(text = { Text("Export (PDF / SVG / PNG / DXF / DWG / CADMASTER)...") }, leadingIcon = { Icon(Icons.Default.FileDownload, null) }, onClick = { onDismiss(); onOpenExport() })
                DropdownMenuItem(text = { Text("Plot / Print Preview") }, leadingIcon = { Icon(Icons.Default.Print, null) }, onClick = { onDismiss(); viewModel.setPlotPreview(true) })
                HorizontalDivider()
                DropdownMenuItem(text = { Text("Design Properties...") }, leadingIcon = { Icon(Icons.Default.Info, null) }, onClick = { onDismiss(); onOpenDesignProperties() })
                DropdownMenuItem(text = { Text("Drawing Explorer...") }, leadingIcon = { Icon(Icons.Default.Search, null) }, onClick = { onDismiss(); onOpenDrawingExplorer() })
                DropdownMenuItem(text = { Text("Close to Home") }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }, onClick = { onDismiss(); onNavigateBack() })
            }
            "Edit" -> {
                DropdownMenuItem(text = { Text("Undo") }, enabled = state.canUndo, leadingIcon = { Icon(Icons.AutoMirrored.Filled.Undo, null) }, onClick = { onDismiss(); viewModel.undo() })
                DropdownMenuItem(text = { Text("Redo") }, enabled = state.canRedo, leadingIcon = { Icon(Icons.AutoMirrored.Filled.Redo, null) }, onClick = { onDismiss(); viewModel.redo() })
                HorizontalDivider()
                DropdownMenuItem(text = { Text("Cut") }, enabled = state.selectedEntities.isNotEmpty(), leadingIcon = { Icon(Icons.Default.ContentCut, null) }, onClick = { onDismiss(); viewModel.cutSelection() })
                DropdownMenuItem(text = { Text("Copy") }, enabled = state.selectedEntities.isNotEmpty(), leadingIcon = { Icon(Icons.Default.ContentCopy, null) }, onClick = { onDismiss(); viewModel.copySelection() })
                DropdownMenuItem(text = { Text("Paste") }, enabled = state.clipboardEntities.isNotEmpty(), leadingIcon = { Icon(Icons.Default.ContentPaste, null) }, onClick = { onDismiss(); viewModel.pasteSelection() })
                HorizontalDivider()
                DropdownMenuItem(text = { Text("Select All") }, leadingIcon = { Icon(Icons.Default.SelectAll, null) }, onClick = { onDismiss(); viewModel.selectAll() })
                DropdownMenuItem(text = { Text("Deselect All") }, onClick = { onDismiss(); viewModel.deselectAll() })
                DropdownMenuItem(text = { Text("Erase Tool") }, onClick = { onDismiss(); viewModel.selectTool(ActiveTool.Modify(ModifyTool.ERASE)) })
            }
            "View" -> {
                DropdownMenuItem(text = { Text("Zoom Extents") }, leadingIcon = { Icon(Icons.Default.FitScreen, null) }, onClick = { onDismiss(); viewModel.zoomExtents() })
                DropdownMenuItem(text = { Text("Zoom All") }, onClick = { onDismiss(); viewModel.zoomAll() })
                DropdownMenuItem(text = { Text("Zoom Window") }, leadingIcon = { Icon(Icons.Default.CropFree, null) }, onClick = { onDismiss(); viewModel.selectTool(ActiveTool.ZoomWindow) })
                DropdownMenuItem(text = { Text("Zoom Previous") }, onClick = { onDismiss(); viewModel.zoomPrevious() })
                DropdownMenuItem(text = { Text("Zoom In") }, leadingIcon = { Icon(Icons.Default.ZoomIn, null) }, onClick = { onDismiss(); viewModel.zoomInStep() })
                DropdownMenuItem(text = { Text("Zoom Out") }, leadingIcon = { Icon(Icons.Default.ZoomOut, null) }, onClick = { onDismiss(); viewModel.zoomOutStep() })
                DropdownMenuItem(text = { Text("Pan") }, leadingIcon = { Icon(Icons.Default.PanTool, null) }, onClick = { onDismiss(); viewModel.selectTool(ActiveTool.Pan) })
                HorizontalDivider()
                DropdownMenuItem(text = { Text(if (state.snapSettings.gridVisible) "Grid: ON" else "Grid: OFF") }, leadingIcon = { Icon(Icons.Default.GridOn, null) }, onClick = { onDismiss(); viewModel.toggleGrid() })
                DropdownMenuItem(text = { Text("Full-Screen Canvas") }, leadingIcon = { Icon(Icons.Default.Fullscreen, null) }, onClick = { onDismiss(); viewModel.setFullScreen(true) })
                DropdownMenuItem(text = { Text("Switch to Tablet Mode") }, leadingIcon = { Icon(Icons.Default.Tablet, null) }, onClick = { onDismiss(); onSwitchToTabletMode() })
                DropdownMenuItem(text = { Text("Switch to Mobile View") }, leadingIcon = { Icon(Icons.Default.Smartphone, null) }, onClick = { onDismiss(); onExitComputerMode() })
            }
            "Insert" -> {
                DropdownMenuItem(text = { Text("Insert Block...") }, leadingIcon = { Icon(Icons.Default.Widgets, null) }, onClick = { onDismiss(); onOpenInsertBlock() })
                DropdownMenuItem(text = { Text("Blocks Manager...") }, onClick = { onDismiss(); onOpenBlockManager() })
                HorizontalDivider()
                DropdownMenuItem(text = { Text("Single-Line Text") }, leadingIcon = { Icon(Icons.Default.TextFields, null) }, onClick = { onDismiss(); viewModel.selectTool(ActiveTool.Draw(DrawTool.TEXT)) })
                DropdownMenuItem(text = { Text("Multiline Text") }, onClick = { onDismiss(); viewModel.selectTool(ActiveTool.Draw(DrawTool.MTEXT)) })
                DropdownMenuItem(text = { Text("Hatch") }, onClick = { onDismiss(); viewModel.selectTool(ActiveTool.Draw(DrawTool.HATCH)) })
                DropdownMenuItem(text = { Text("Boundary") }, onClick = { onDismiss(); viewModel.selectTool(ActiveTool.Draw(DrawTool.BOUNDARY)) })
            }
            "Format" -> {
                DropdownMenuItem(text = { Text("Layer Properties Manager...") }, leadingIcon = { Icon(Icons.Default.Layers, null) }, onClick = { onDismiss(); onOpenFullLayerManager() })
                DropdownMenuItem(text = { Text("Text Style...") }, leadingIcon = { Icon(Icons.Default.TextFields, null) }, onClick = { onDismiss(); onOpenTextStyleDialog() })
                DropdownMenuItem(text = { Text("Dimension Style...") }, leadingIcon = { Icon(Icons.Default.Straighten, null) }, onClick = { onDismiss(); onOpenDimSettings() })
                DropdownMenuItem(text = { Text("Drawing Units...") }, leadingIcon = { Icon(Icons.Default.Tune, null) }, onClick = { onDismiss(); onOpenUnitsDialog() })
            }
            "Tools" -> {
                DropdownMenuItem(text = { Text("Measure Distance") }, leadingIcon = { Icon(Icons.Default.SquareFoot, null) }, onClick = { onDismiss(); viewModel.selectTool(ActiveTool.Measure(MeasureTool.DISTANCE)) })
                DropdownMenuItem(text = { Text("Measure Area") }, onClick = { onDismiss(); viewModel.selectTool(ActiveTool.Measure(MeasureTool.AREA)) })
                DropdownMenuItem(text = { Text("Measure Perimeter") }, onClick = { onDismiss(); viewModel.selectTool(ActiveTool.Measure(MeasureTool.PERIMETER)) })
                DropdownMenuItem(text = { Text("Measure Angle") }, onClick = { onDismiss(); viewModel.selectTool(ActiveTool.Measure(MeasureTool.ANGLE)) })
                DropdownMenuItem(text = { Text("ID Point Coordinates") }, onClick = { onDismiss(); viewModel.selectTool(ActiveTool.Measure(MeasureTool.COORDINATE)) })
                HorizontalDivider()
                DropdownMenuItem(text = { Text("Drafting Settings (OSNAP / Grid)...") }, leadingIcon = { Icon(Icons.Default.Settings, null) }, onClick = { onDismiss(); onOpenDraftingSettings() })
                DropdownMenuItem(text = { Text("Customize Workspace (CUI)...") }, leadingIcon = { Icon(Icons.Default.Build, null) }, onClick = { onDismiss(); onOpenCustomizeDialog() })
            }
            "Draw" -> {
                DrawTool.entries.filter { it != DrawTool.TRIANGLE }.forEach { tool ->
                    DropdownMenuItem(
                        text = { Text(tool.label) },
                        leadingIcon = { Icon(toolIconForId("DRAW:${tool.commandName}"), null, modifier = Modifier.size(16.dp)) },
                        onClick = { onDismiss(); viewModel.selectTool(ActiveTool.Draw(tool)) }
                    )
                }
            }
            "Modify" -> {
                ModifyTool.entries
                    .filter { it != ModifyTool.DELETE && it != ModifyTool.UNDO && it != ModifyTool.REDO }
                    .forEach { tool ->
                        DropdownMenuItem(
                            text = { Text(tool.label) },
                            leadingIcon = { Icon(toolIconForId("MOD:${tool.commandName}"), null, modifier = Modifier.size(16.dp)) },
                            onClick = { onDismiss(); viewModel.selectTool(ActiveTool.Modify(tool)) }
                        )
                    }
            }
            "Dimension" -> {
                DropdownMenuItem(text = { Text("Smart Dimension") }, onClick = { onDismiss(); viewModel.selectTool(ActiveTool.Dimensioning) })
                DimensionType.entries.forEach { dim ->
                    DropdownMenuItem(text = { Text(dim.label) }, onClick = { onDismiss(); viewModel.selectTool(ActiveTool.Dimension(dim)) })
                }
                HorizontalDivider()
                DropdownMenuItem(text = { Text("Dimension Style Manager...") }, onClick = { onDismiss(); onOpenDimSettings() })
            }
            "Express" -> {
                DropdownMenuItem(text = { Text("Isolate Current Layer") }, onClick = { onDismiss(); viewModel.isolateLayer(state.document.currentLayerName) })
                DropdownMenuItem(text = { Text("Show All Layers") }, onClick = { onDismiss(); viewModel.showAllLayers() })
                DropdownMenuItem(text = { Text("Thaw All Layers") }, onClick = { onDismiss(); viewModel.thawAllLayers() })
                DropdownMenuItem(text = { Text("Unlock All Layers") }, onClick = { onDismiss(); viewModel.unlockAllLayers() })
                DropdownMenuItem(text = { Text("Purge Unused Layers") }, onClick = { onDismiss(); viewModel.purgeUnusedLayers() })
                HorizontalDivider()
                DropdownMenuItem(text = { Text("Auto-Dimension Selected Lines") }, onClick = { onDismiss(); viewModel.dimensionSelectedLines() })
            }
            "Window" -> {
                DropdownMenuItem(text = { Text(if (showLeftRails) "Hide Draw/Modify Toolbars" else "Show Draw/Modify Toolbars") }, onClick = { onDismiss(); onToggleLeftRails() })
                DropdownMenuItem(text = { Text(if (showDimRail) "Hide Dimension Toolbar" else "Show Dimension Toolbar") }, onClick = { onDismiss(); onToggleDimRail() })
                DropdownMenuItem(text = { Text(if (inspectorOpen) "Layers Inspector" else "Open Layers Inspector") }, onClick = { onDismiss(); onToggleInspector(ClassicInspectorTab.LAYERS) })
                DropdownMenuItem(text = { Text("Properties Inspector") }, onClick = { onDismiss(); onToggleInspector(ClassicInspectorTab.PROPERTIES) })
                HorizontalDivider()
                DropdownMenuItem(text = { Text(if (forceLandscape) "Portrait Orientation" else "Landscape Orientation") }, leadingIcon = { Icon(Icons.Default.ScreenRotation, null) }, onClick = { onDismiss(); onToggleLandscape() })
                DropdownMenuItem(text = { Text("Switch to Tablet Mode") }, leadingIcon = { Icon(Icons.Default.Tablet, null) }, onClick = { onDismiss(); onSwitchToTabletMode() })
                DropdownMenuItem(text = { Text("Return to Mobile View") }, leadingIcon = { Icon(Icons.Default.Smartphone, null) }, onClick = { onDismiss(); onExitComputerMode() })
            }
            "Help" -> {
                DropdownMenuItem(text = { Text("Undo / Redo History...") }, onClick = { onDismiss(); onOpenHistoryDialog() })
                DropdownMenuItem(text = { Text("Commands & Gesture Reference...") }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.HelpOutline, null) }, onClick = { onDismiss(); onNavigateHelp() })
            }
        }
    }
}
