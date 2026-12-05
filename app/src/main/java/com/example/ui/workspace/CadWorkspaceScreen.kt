package com.example.ui.workspace

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MoreVert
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
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.cad.engine.ActiveTool
import com.example.cad.engine.CadWorkspaceUiState
import com.example.cad.engine.CadWorkspaceViewModel
import com.example.cad.engine.CommandProcessor
import com.example.cad.engine.DrawTool
import com.example.cad.engine.ModifyTool
import com.example.cad.engine.WorkspacePanelTab
import com.example.cad.geometry.GeometryEngine
import com.example.cad.io.ExportConfig
import com.example.cad.io.ExportFormat
import com.example.cad.model.CanvasBackgroundTheme
import com.example.cad.model.DimensionType
import com.example.cad.render.CadCanvasRenderer.renderScene
import com.example.cad.render.PreviewGeometry
import com.example.data.WorkspaceViewMode
import com.example.ui.theme.CadAmber
import com.example.ui.theme.CadCoral
import com.example.ui.theme.CadCyan
import com.example.ui.theme.CadEmerald
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun CadWorkspaceScreen(
    viewModel: CadWorkspaceViewModel,
    onNavigateBack: () -> Unit,
    onNavigateHelp: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs by viewModel.userPreferences.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val view = LocalView.current

    var showMoreMenu by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showSaveAsDialog by remember { mutableStateOf(false) }
    var showDimSettingsDialog by remember { mutableStateOf(false) }
    var showDraftingSettingsDialog by remember { mutableStateOf(false) }
    var showTextStyleDialog by remember { mutableStateOf(false) }
    var showFullLayerManager by remember { mutableStateOf(false) }
    var showUnitsDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var showCustomizeDialog by remember { mutableStateOf(false) }
    var showBlockManagerDialog by remember { mutableStateOf(false) }
    var showInsertBlockDialog by remember { mutableStateOf(false) }
    var showDesignPropertiesDialog by remember { mutableStateOf(false) }
    var showDrawingExplorerDialog by remember { mutableStateOf(false) }
    var classicTabletMode by remember { mutableStateOf(true) }
    var showTabletLeftRails by remember { mutableStateOf(true) }
    var showTabletDimRail by remember { mutableStateOf(true) }
    var forceTabletLandscape by rememberSaveable { mutableStateOf(false) }
    var cliFieldFocused by remember { mutableStateOf(false) }
    var pendingExportConfig by remember { mutableStateOf<ExportConfig?>(null) }
    var lastExportConfig by remember { mutableStateOf(ExportConfig()) }
    var commandText by remember { mutableStateOf("") }
    val workspaceFocusRequester = remember { FocusRequester() }
    val activity = remember(view) { view.context.findActivity() }
    val isDesktopPreview = prefs.workspaceViewMode == WorkspaceViewMode.DESKTOP
    val isTabletPreview = prefs.workspaceViewMode == WorkspaceViewMode.TABLET

    LaunchedEffect(prefs.workspaceViewMode) {
        if (prefs.workspaceViewMode != WorkspaceViewMode.TABLET && forceTabletLandscape) {
            forceTabletLandscape = false
        }
    }

    DisposableEffect(activity, isTabletPreview, forceTabletLandscape) {
        if (activity != null && !isDesktopPreview) {
            activity.requestedOrientation = if (isTabletPreview && forceTabletLandscape) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
        onDispose {
            if (isTabletPreview) {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.importFromUri(it) }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val cfg = pendingExportConfig
        if (uri != null && cfg != null) {
            viewModel.exportToUri(uri, cfg)
        }
        pendingExportConfig = null
    }

    LaunchedEffect(Unit) {
        runCatching { workspaceFocusRequester.requestFocus() }
    }

    LaunchedEffect(state.statusBannerMessage) {
        state.statusBannerMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearBanner()
        }
    }

    LaunchedEffect(state.pendingOpenDialog) {
        when (state.pendingOpenDialog) {
            "LAYER" -> { showFullLayerManager = true; viewModel.consumePendingDialog() }
            "TEXTSTYLE" -> { showTextStyleDialog = true; viewModel.consumePendingDialog() }
            "DIMSTYLE" -> { showDimSettingsDialog = true; viewModel.consumePendingDialog() }
            "UNITS" -> { showUnitsDialog = true; viewModel.consumePendingDialog() }
            "DSETTINGS" -> { showDraftingSettingsDialog = true; viewModel.consumePendingDialog() }
            "CUSTOMIZE" -> { showCustomizeDialog = true; viewModel.consumePendingDialog() }
            "BLOCKS" -> { showBlockManagerDialog = true; viewModel.consumePendingDialog() }
            "INSERT_BLOCK" -> { showInsertBlockDialog = true; viewModel.consumePendingDialog() }
            "DESIGNPROPS" -> { showDesignPropertiesDialog = true; viewModel.consumePendingDialog() }
            "EXPLORER" -> { showDrawingExplorerDialog = true; viewModel.consumePendingDialog() }
            else -> Unit
        }
    }

    // Immersive full-screen system bar control when Canvas Full-Screen or Plot Preview is active
    val immersiveActive = state.isFullScreen || state.showPlotPreview
    DisposableEffect(immersiveActive, view) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (controller != null && immersiveActive) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (controller != null && immersiveActive) {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    BackHandler {
        when {
            state.showPlotPreview -> viewModel.setPlotPreview(false)
            state.isFullScreen -> viewModel.setFullScreen(false)
            state.activeTool !is ActiveTool.Select -> viewModel.selectTool(ActiveTool.Select)
            else -> onNavigateBack()
        }
    }

    val anyDialogOpen = showExportDialog || showSaveAsDialog || showDimSettingsDialog ||
        showDraftingSettingsDialog || showTextStyleDialog || showFullLayerManager ||
        showUnitsDialog || showRenameDialog || showHistoryDialog || showCustomizeDialog ||
        showBlockManagerDialog || showInsertBlockDialog || showDesignPropertiesDialog || showDrawingExplorerDialog ||
        state.pendingTextInsertAt != null || state.showCanvasContextMenu || state.errorDialogPair != null

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { _ ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(workspaceFocusRequester)
                .focusable()
                .onPreviewKeyEvent { keyEvent ->
                    if (anyDialogOpen) return@onPreviewKeyEvent false
                    val extracted = CadKeyShortcutHandler.extractKeyPress(keyEvent) ?: return@onPreviewKeyEvent false
                    val (keyName, ctrl, modPair) = extracted
                    val (shift, alt) = modPair
                    val isFunctionOrModifier = ctrl || alt || keyName.startsWith("F") || keyName == "ESC"
                    if (cliFieldFocused && !isFunctionOrModifier) return@onPreviewKeyEvent false
                    val matched = state.customization.findMatchingShortcut(keyName, ctrl, shift, alt)
                        ?: return@onPreviewKeyEvent false
                    viewModel.executeShortcutAction(matched.actionId)
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .let { if (state.isFullScreen) it else it.statusBarsPadding().navigationBarsPadding() }
            ) {
            if (!state.isFullScreen && isDesktopPreview) {
                ComputerModeWorkspace(
                    state = state,
                    prefs = prefs,
                    viewModel = viewModel,
                    commandText = commandText,
                    onCommandTextChange = { commandText = it },
                    onSubmitCommand = {
                        viewModel.submitCommandInput(commandText)
                        commandText = ""
                    },
                    onCliFocusChanged = { cliFieldFocused = it },
                    onNavigateBack = onNavigateBack,
                    onNavigateHelp = onNavigateHelp,
                    onOpenImport = { importLauncher.launch(arrayOf("*/*")) },
                    onOpenExport = { showExportDialog = true },
                    onOpenSaveAs = { showSaveAsDialog = true },
                    onOpenRename = { showRenameDialog = true },
                    onOpenFullLayerManager = { showFullLayerManager = true },
                    onOpenBlockManager = { showBlockManagerDialog = true },
                    onOpenInsertBlock = { showInsertBlockDialog = true },
                    onOpenDesignProperties = { showDesignPropertiesDialog = true },
                    onOpenDrawingExplorer = { showDrawingExplorerDialog = true },
                    onOpenDraftingSettings = { showDraftingSettingsDialog = true },
                    onOpenTextStyleDialog = { showTextStyleDialog = true },
                    onOpenDimSettings = { showDimSettingsDialog = true },
                    onOpenUnitsDialog = { showUnitsDialog = true },
                    onOpenHistoryDialog = { showHistoryDialog = true },
                    onOpenCustomizeDialog = { showCustomizeDialog = true },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val baseDensity = LocalDensity.current
                val physicalWidthDp = maxWidth.value
                val effectiveDensity = remember(baseDensity, physicalWidthDp, isTabletPreview, state.isFullScreen) {
                    if (!state.isFullScreen && isTabletPreview && physicalWidthDp < 680f) {
                        val scale = (physicalWidthDp / 720f).coerceIn(0.42f, 0.98f)
                        Density(
                            density = (baseDensity.density * scale).coerceAtLeast(0.42f),
                            fontScale = (baseDensity.fontScale * 0.94f).coerceAtLeast(0.82f)
                        )
                    } else {
                        baseDensity
                    }
                }
                CompositionLocalProvider(LocalDensity provides effectiveDensity) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val effectiveViewportText = "${maxWidth.value.toInt()}×${maxHeight.value.toInt()}dp"
                Column(modifier = Modifier.fillMaxSize()) {
            if (!state.isFullScreen) {
            // 1. TOP BAR: Responsive header (single row >= 430dp, compact 2-row on narrow phones so title/format never clips)
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val isWideHeader = maxWidth >= 430.dp
                    val moreMenuAnchor: @Composable () -> Unit = {
                        Box {
                            IconButton(
                                onClick = { showMoreMenu = true },
                                modifier = Modifier.testTag("workspace_more_btn")
                            ) {
                                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.cd_more_options))
                            }
                            DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Mobile Mode (Phone Layout)") },
                                    leadingIcon = { Icon(Icons.Default.Smartphone, null, tint = if (prefs.workspaceViewMode == WorkspaceViewMode.MOBILE) CadCyan else MaterialTheme.colorScheme.onSurface) },
                                    onClick = { showMoreMenu = false; viewModel.setWorkspaceViewMode(WorkspaceViewMode.MOBILE) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Tablet Mode (Side Rails Preview)") },
                                    leadingIcon = { Icon(Icons.Default.Tablet, null, tint = if (isTabletPreview) CadCyan else MaterialTheme.colorScheme.onSurface) },
                                    onClick = { showMoreMenu = false; viewModel.setWorkspaceViewMode(WorkspaceViewMode.TABLET) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Desktop Mode (AutoCAD Classic View)") },
                                    leadingIcon = { Icon(Icons.Default.DesktopWindows, null, tint = CadCyan) },
                                    onClick = { showMoreMenu = false; viewModel.setWorkspaceViewMode(WorkspaceViewMode.DESKTOP) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Plot / Print Preview (Full Screen)") },
                                    leadingIcon = { Icon(Icons.Default.Print, null) },
                                    onClick = { showMoreMenu = false; viewModel.setPlotPreview(true) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Full-Screen Canvas (Clean Screen)") },
                                    leadingIcon = { Icon(Icons.Default.Fullscreen, null) },
                                    onClick = { showMoreMenu = false; viewModel.setFullScreen(true) }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("New DWG Drawing") },
                                    leadingIcon = { Icon(Icons.Default.Add, null, tint = CadCyan) },
                                    onClick = { showMoreMenu = false; viewModel.createNewDrawingInWorkspace(com.example.cad.model.CadSourceFormat.DWG) },
                                    modifier = Modifier.testTag("workspace_new_dwg_item")
                                )
                                DropdownMenuItem(
                                    text = { Text("Save As...") },
                                    leadingIcon = { Icon(Icons.Default.SaveAs, null) },
                                    onClick = { showMoreMenu = false; showSaveAsDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Import .cadmaster / DXF / DWG...") },
                                    leadingIcon = { Icon(Icons.Default.UploadFile, null) },
                                    onClick = { showMoreMenu = false; importLauncher.launch(arrayOf("*/*")) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Export (.cadmaster / DWG / DXF / PDF / SVG / PNG / JPG)...") },
                                    leadingIcon = { Icon(Icons.Default.FileDownload, null) },
                                    onClick = { showMoreMenu = false; showExportDialog = true }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Cut Selection") },
                                    leadingIcon = { Icon(Icons.Default.ContentCut, null) },
                                    enabled = state.selectedEntities.isNotEmpty(),
                                    onClick = { showMoreMenu = false; viewModel.cutSelection() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Copy Selection") },
                                    leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                                    enabled = state.selectedEntities.isNotEmpty(),
                                    onClick = { showMoreMenu = false; viewModel.copySelection() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Paste (${state.clipboardEntities.size})") },
                                    leadingIcon = { Icon(Icons.Default.ContentPaste, null) },
                                    enabled = state.clipboardEntities.isNotEmpty(),
                                    onClick = { showMoreMenu = false; viewModel.pasteSelection() }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Layer Properties Manager...") },
                                    leadingIcon = { Icon(Icons.Default.Layers, null) },
                                    onClick = { showMoreMenu = false; showFullLayerManager = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Blocks Manager (BLOCK / INSERT)...") },
                                    leadingIcon = { Icon(Icons.Default.Widgets, null) },
                                    onClick = { showMoreMenu = false; showBlockManagerDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Design Properties (Title Block)...") },
                                    leadingIcon = { Icon(Icons.Default.Info, null) },
                                    onClick = { showMoreMenu = false; showDesignPropertiesDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Drawing Explorer (${state.document.entities.size})...") },
                                    leadingIcon = { Icon(Icons.Default.Search, null) },
                                    onClick = { showMoreMenu = false; showDrawingExplorerDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Drafting Settings (OSNAP / Grid)...") },
                                    leadingIcon = { Icon(Icons.Default.Settings, null) },
                                    onClick = { showMoreMenu = false; showDraftingSettingsDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Text Styles (STYLE)...") },
                                    leadingIcon = { Icon(Icons.Default.TextFields, null) },
                                    onClick = { showMoreMenu = false; showTextStyleDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Dimension Style (DIMSTYLE)...") },
                                    leadingIcon = { Icon(Icons.Default.Straighten, null) },
                                    onClick = { showMoreMenu = false; showDimSettingsDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Drawing Units (${state.document.units.shortLabel})...") },
                                    leadingIcon = { Icon(Icons.Default.Tune, null) },
                                    onClick = { showMoreMenu = false; showUnitsDialog = true }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Select All") },
                                    leadingIcon = { Icon(Icons.Default.SelectAll, null) },
                                    onClick = { showMoreMenu = false; viewModel.selectAll() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Deselect All") },
                                    leadingIcon = { Icon(Icons.Default.Close, null) },
                                    onClick = { showMoreMenu = false; viewModel.deselectAll() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Undo / Redo History (${state.undoCount} / ${state.redoCount})...") },
                                    leadingIcon = { Icon(Icons.Default.History, null) },
                                    onClick = { showMoreMenu = false; showHistoryDialog = true }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text(if (classicTabletMode) "Tablet Classic Rails: ON" else "Tablet Classic Rails: OFF") },
                                    leadingIcon = { Icon(Icons.Default.Tune, null) },
                                    onClick = { showMoreMenu = false; classicTabletMode = !classicTabletMode }
                                )
                                DropdownMenuItem(
                                    text = { Text("Customize Tools, Shortcuts & GPU (CUI)...") },
                                    leadingIcon = { Icon(Icons.Default.Build, null) },
                                    onClick = { showMoreMenu = false; showCustomizeDialog = true }
                                )
                            }
                        }
                    }

                    if (isWideHeader) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onNavigateBack,
                                modifier = Modifier.testTag("workspace_back_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { showRenameDialog = true }
                                    .padding(horizontal = 6.dp)
                            ) {
                                Text(
                                    text = state.document.name + if (state.document.isDirty) " *" else "",
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${state.document.sourceFormat.label} • ${state.document.entities.size} entities • Layer: ${state.document.currentLayerName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { viewModel.saveDrawing() },
                                modifier = Modifier.testTag("workspace_save_btn")
                            ) {
                                Icon(
                                    Icons.Default.Save,
                                    contentDescription = stringResource(R.string.cd_save),
                                    tint = if (state.document.isDirty) CadAmber else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(
                                onClick = { viewModel.undo() },
                                enabled = state.canUndo,
                                modifier = Modifier.testTag("workspace_undo_btn")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Undo,
                                    contentDescription = state.undoDescription?.let { "Undo $it" }
                                        ?: stringResource(R.string.cd_undo)
                                )
                            }
                            IconButton(
                                onClick = { viewModel.redo() },
                                enabled = state.canRedo,
                                modifier = Modifier.testTag("workspace_redo_btn")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Redo,
                                    contentDescription = state.redoDescription?.let { "Redo $it" }
                                        ?: stringResource(R.string.cd_redo)
                                )
                            }
                            WorkspaceViewModePillGroup(
                                activeMode = prefs.workspaceViewMode,
                                viewportText = effectiveViewportText,
                                showRotate = isTabletPreview,
                                forceLandscape = forceTabletLandscape,
                                onSelectMode = viewModel::setWorkspaceViewMode,
                                onToggleRotate = { forceTabletLandscape = !forceTabletLandscape }
                            )
                            IconButton(
                                onClick = { viewModel.toggleFullScreen() },
                                modifier = Modifier.testTag("fullscreen_preview_btn")
                            ) {
                                Icon(
                                    Icons.Default.Fullscreen,
                                    contentDescription = "Full-Screen Canvas"
                                )
                            }
                            moreMenuAnchor()
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = onNavigateBack,
                                    modifier = Modifier.testTag("workspace_back_btn")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { showRenameDialog = true }
                                        .padding(horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = state.document.name + if (state.document.isDirty) " *" else "",
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${state.document.sourceFormat.label} • ${state.document.entities.size} entities • Layer: ${state.document.currentLayerName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.saveDrawing() },
                                    modifier = Modifier.testTag("workspace_save_btn")
                                ) {
                                    Icon(
                                        Icons.Default.Save,
                                        contentDescription = stringResource(R.string.cd_save),
                                        tint = if (state.document.isDirty) CadAmber else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                moreMenuAnchor()
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                IconButton(
                                    onClick = { viewModel.undo() },
                                    enabled = state.canUndo,
                                    modifier = Modifier.testTag("workspace_undo_btn")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Undo,
                                        contentDescription = state.undoDescription?.let { "Undo $it" }
                                            ?: stringResource(R.string.cd_undo)
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.redo() },
                                    enabled = state.canRedo,
                                    modifier = Modifier.testTag("workspace_redo_btn")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Redo,
                                        contentDescription = state.redoDescription?.let { "Redo $it" }
                                            ?: stringResource(R.string.cd_redo)
                                    )
                                }
                                WorkspaceViewModePillGroup(
                                    activeMode = prefs.workspaceViewMode,
                                    viewportText = effectiveViewportText,
                                    showRotate = isTabletPreview,
                                    forceLandscape = forceTabletLandscape,
                                    onSelectMode = viewModel::setWorkspaceViewMode,
                                    onToggleRotate = { forceTabletLandscape = !forceTabletLandscape }
                                )
                                IconButton(
                                    onClick = { viewModel.toggleFullScreen() },
                                    modifier = Modifier.testTag("fullscreen_preview_btn")
                                ) {
                                    Icon(
                                        Icons.Default.Fullscreen,
                                        contentDescription = "Full-Screen Canvas"
                                    )
                                }
                                TextButton(
                                    onClick = { viewModel.createNewDrawingInWorkspace(com.example.cad.model.CadSourceFormat.DWG) },
                                    modifier = Modifier.testTag("compact_new_dwg_btn")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = CadCyan)
                                    Spacer(Modifier.width(4.dp))
                                    Text("New DWG", color = CadCyan, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
            if (state.customization.showQuickAccessBar) {
                QuickAccessRibbonBar(
                    state = state,
                    onRunTrigger = viewModel::executeToolByTrigger,
                    onOpenCustomize = { showCustomizeDialog = true }
                )
            }
            } // end if (!state.isFullScreen) top bar

            if (state.isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // 2. MAIN WORKSPACE (Full-Screen Canvas OR Adaptive Portrait/Landscape)
            if (state.isFullScreen) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    CadCanvasView(
                        state = state,
                        canvasTheme = prefs.canvasTheme,
                        showCrosshairCoords = prefs.showCrosshairCoords,
                        hardwareConfig = state.customization.hardwareAccel,
                        touchConfig = state.customization.touchGestures,
                        isFullScreen = true,
                        onToggleFullScreen = { viewModel.setFullScreen(false) },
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
                    // Floating Clean-Screen Exit & Quick Actions Pill
                    Surface(
                        color = Color(0xE0131B26),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 16.dp)
                            .border(1.dp, CadCyan.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = { viewModel.undo() },
                                enabled = state.canUndo,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, "Undo", tint = if (state.canUndo) Color(0xFFECF2F8) else Color.Gray, modifier = Modifier.size(20.dp))
                            }
                            IconButton(
                                onClick = { viewModel.zoomExtents() },
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(Icons.Default.FitScreen, "Zoom Extents", tint = Color(0xFFECF2F8), modifier = Modifier.size(20.dp))
                            }
                            IconButton(
                                onClick = { viewModel.setPlotPreview(true) },
                                modifier = Modifier.size(38.dp).testTag("fullscreen_plot_preview_btn")
                            ) {
                                Icon(Icons.Default.Print, "Plot Preview", tint = CadAmber, modifier = Modifier.size(20.dp))
                            }
                            TextButton(
                                onClick = { viewModel.setFullScreen(false) },
                                modifier = Modifier.testTag("exit_fullscreen_btn")
                            ) {
                                Icon(Icons.Default.FullscreenExit, null, tint = CadCyan, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Exit Full Screen", color = CadCyan, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            } else {
                BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    val isTabletWorkspace = isTabletPreview ||
                        (prefs.workspaceViewMode != WorkspaceViewMode.MOBILE && maxWidth >= 600.dp)
                    val isPhoneLandscape = !isTabletWorkspace && maxWidth > maxHeight

                    when {
                        isTabletWorkspace && (classicTabletMode || isTabletPreview) -> {
                            Row(modifier = Modifier.fillMaxSize()) {
                                // Left AutoCAD Classic Side-by-Side DRAW & MODIFY Vertical Rails
                                if (showTabletLeftRails) {
                                    TabletVerticalDrawModifyRails(
                                        activeTool = state.activeTool,
                                        onSelectTool = viewModel::selectTool,
                                        onCollapse = { showTabletLeftRails = false }
                                    )
                                } else {
                                    TabletCollapsedRailHandle(
                                        label = "DRAW",
                                        icon = Icons.Default.ChevronRight,
                                        onClick = { showTabletLeftRails = true }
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

                                // Right AutoCAD Classic Vertical DIMENSION Rail
                                if (showTabletDimRail) {
                                    TabletVerticalDimensionRail(
                                        activeTool = state.activeTool,
                                        onSelectDimension = { viewModel.selectTool(ActiveTool.Dimension(it)) },
                                        onOpenDimSettings = { showDimSettingsDialog = true },
                                        onCollapse = { showTabletDimRail = false }
                                    )
                                } else {
                                    TabletCollapsedRailHandle(
                                        label = "DIM",
                                        icon = Icons.Default.ChevronLeft,
                                        onClick = { showTabletDimRail = true }
                                    )
                                }

                                // Right Dockable Panel (Layers / Properties / Blocks / Measure / Design / Explorer)
                                if (state.activePanelTab != null) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier
                                            .width(276.dp)
                                            .fillMaxHeight()
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Column(modifier = Modifier.fillMaxSize()) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                OutlinedButton(
                                                    onClick = { showDesignPropertiesDialog = true },
                                                    modifier = Modifier.weight(1f).height(34.dp)
                                                ) {
                                                    Text("Design", style = MaterialTheme.typography.labelSmall)
                                                }
                                                OutlinedButton(
                                                    onClick = { showDrawingExplorerDialog = true },
                                                    modifier = Modifier.weight(1f).height(34.dp)
                                                ) {
                                                    Text("Explorer", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                            HorizontalDivider()
                                            ActivePanelHost(
                                                state = state,
                                                viewModel = viewModel,
                                                onOpenDimSettings = { showDimSettingsDialog = true },
                                                onOpenTextStyles = { showTextStyleDialog = true },
                                                onOpenFullLayerManager = { showFullLayerManager = true },
                                                onOpenBlockManager = { showBlockManagerDialog = true }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        isPhoneLandscape || isTabletWorkspace -> {
                            Row(modifier = Modifier.fillMaxSize()) {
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
                                if (state.activePanelTab != null) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier
                                            .width(265.dp)
                                            .fillMaxHeight()
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        ActivePanelHost(
                                            state = state,
                                            viewModel = viewModel,
                                            onOpenDimSettings = { showDimSettingsDialog = true },
                                            onOpenTextStyles = { showTextStyleDialog = true },
                                            onOpenFullLayerManager = { showFullLayerManager = true },
                                            onOpenBlockManager = { showBlockManagerDialog = true }
                                        )
                                    }
                                }
                            }
                        }
                        else -> {
                            // Phone Portrait: Maximize canvas + expandable bottom drawer
                            Column(modifier = Modifier.fillMaxSize()) {
                                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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

                                AnimatedVisibility(visible = state.activePanelTab != null) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surface,
                                        tonalElevation = 2.dp,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        ActivePanelHost(
                                            state = state,
                                            viewModel = viewModel,
                                            onOpenDimSettings = { showDimSettingsDialog = true },
                                            onOpenTextStyles = { showTextStyleDialog = true },
                                            onOpenFullLayerManager = { showFullLayerManager = true },
                                            onOpenBlockManager = { showBlockManagerDialog = true }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!state.isFullScreen) {
            // 3. BOTTOM TOOLBAR: Draw | Modify | Dimension | Layers | Measure | Properties
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WorkspaceTabButton(Icons.Default.Edit, "Draw", state.activePanelTab == WorkspacePanelTab.DRAW, "tab_draw") {
                        viewModel.setActivePanelTab(WorkspacePanelTab.DRAW)
                    }
                    WorkspaceTabButton(Icons.Default.Tune, "Modify", state.activePanelTab == WorkspacePanelTab.MODIFY, "tab_modify") {
                        viewModel.setActivePanelTab(WorkspacePanelTab.MODIFY)
                    }
                    WorkspaceTabButton(Icons.Default.Straighten, "Dimension", state.activePanelTab == WorkspacePanelTab.DIMENSION, "tab_dimension") {
                        viewModel.setActivePanelTab(WorkspacePanelTab.DIMENSION)
                    }
                    WorkspaceTabButton(Icons.Default.Layers, "Layers", state.activePanelTab == WorkspacePanelTab.LAYERS, "tab_layers") {
                        viewModel.setActivePanelTab(WorkspacePanelTab.LAYERS)
                    }
                    WorkspaceTabButton(Icons.Default.Widgets, "Blocks", state.activePanelTab == WorkspacePanelTab.BLOCKS, "tab_blocks") {
                        viewModel.setActivePanelTab(WorkspacePanelTab.BLOCKS)
                    }
                    WorkspaceTabButton(Icons.Default.SquareFoot, "Measure", state.activePanelTab == WorkspacePanelTab.MEASURE, "tab_measure") {
                        viewModel.setActivePanelTab(WorkspacePanelTab.MEASURE)
                    }
                    WorkspaceTabButton(Icons.Default.Tune, "Properties", state.activePanelTab == WorkspacePanelTab.PROPERTIES, "tab_properties") {
                        viewModel.setActivePanelTab(WorkspacePanelTab.PROPERTIES)
                    }
                }
            }

            // 4. BOTTOM SECTION: Model / Layout 1 / Layout 2 Tabs + Command Line + Status Bar
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Model & Layout Tabs
                    ModelLayoutTabsRow(
                        state = state,
                        onSwitchLayout = viewModel::switchLayout,
                        onAddLayout = viewModel::addLayout,
                        onRenameLayout = viewModel::renameLayout,
                        onDeleteLayout = viewModel::deleteLayout
                    )

                    // Command Line Interface
                    CommandLineBar(
                        state = state,
                        commandText = commandText,
                        onCommandTextChange = { commandText = it },
                        onSubmit = {
                            viewModel.submitCommandInput(commandText)
                            commandText = ""
                        },
                        onToggleExpand = viewModel::toggleCommandBarExpanded,
                        onCliFocusChanged = { cliFieldFocused = it }
                    )

                    // CAD Precision Status Bar (OSNAP, END, MID, INT, GRID, GSNAP, ORTHO, POLAR, OTRACK, LWT, DYN, UNITS)
                    CadStatusBar(
                        state = state,
                        onToggleOsnap = viewModel::toggleOsnap,
                        onToggleOsnapMode = viewModel::toggleOsnapMode,
                        onOpenOsnapMenu = { showDraftingSettingsDialog = true },
                        onToggleGrid = viewModel::toggleGrid,
                        onToggleGridSnap = viewModel::toggleGridSnap,
                        onToggleOrtho = viewModel::toggleOrtho,
                        onTogglePolar = viewModel::togglePolar,
                        onToggleOtrack = viewModel::toggleOtrack,
                        onToggleLineweight = viewModel::toggleLineweight,
                        onToggleDynamicInput = viewModel::toggleDynamicInput,
                        onOpenUnits = { showUnitsDialog = true }
                    )
                }
            }
            } // end if (!state.isFullScreen) bottom chrome
                } // end inner Column
                } // end inner BoxWithConstraints
                } // end CompositionLocalProvider
            } // end outer BoxWithConstraints
            } // end else (mobile / tablet / fullscreen mode)
        }

            AnimatedVisibility(visible = state.isBusy) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.48f))
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ) {}
                        .testTag("workspace_loading_overlay"),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        tonalElevation = 6.dp,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .padding(24.dp)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = CadCyan)
                            Text(
                                text = state.loadingMessage,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Preparing CAD geometry and spatial index...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            if (state.showPlotPreview) {
                PlotPreviewOverlay(
                    state = state,
                    initialConfig = lastExportConfig,
                    onExportPdf = { mono, whitePaper ->
                        viewModel.setPlotPreview(false)
                        lastExportConfig = lastExportConfig.copy(
                            format = ExportFormat.PDF,
                            backgroundMode = if (whitePaper) com.example.cad.io.ExportBackgroundMode.WHITE_PAPER else com.example.cad.io.ExportBackgroundMode.DARK_BLUEPRINT,
                            colorMode = if (mono) com.example.cad.io.ExportColorMode.MONOCHROME else com.example.cad.io.ExportColorMode.COLOR
                        )
                        showExportDialog = true
                    },
                    onExportPng = { mono, whitePaper ->
                        viewModel.setPlotPreview(false)
                        lastExportConfig = lastExportConfig.copy(
                            format = ExportFormat.PNG,
                            backgroundMode = if (whitePaper) com.example.cad.io.ExportBackgroundMode.WHITE_PAPER else com.example.cad.io.ExportBackgroundMode.DARK_BLUEPRINT,
                            colorMode = if (mono) com.example.cad.io.ExportColorMode.MONOCHROME else com.example.cad.io.ExportColorMode.COLOR
                        )
                        showExportDialog = true
                    },
                    onClose = { viewModel.setPlotPreview(false) }
                )
            }
        }
    }

    // Dialogs
    if (showDimSettingsDialog) {
        DimensionSettingsDialog(
            doc = state.document,
            onDismiss = { showDimSettingsDialog = false },
            onSave = {
                viewModel.updateDimensionStyle(it)
                showDimSettingsDialog = false
            }
        )
    }

    if (showDraftingSettingsDialog) {
        DraftingSettingsDialog(
            snapSettings = state.snapSettings,
            onUpdateSnapSettings = viewModel::updateSnapSettings,
            onToggleOsnapMode = viewModel::toggleOsnapMode,
            onDismiss = { showDraftingSettingsDialog = false }
        )
    }

    if (showTextStyleDialog) {
        TextStyleDialog(
            doc = state.document,
            onSetCurrent = viewModel::setCurrentTextStyle,
            onCreateOrUpdateStyle = viewModel::createTextStyle,
            onDeleteStyle = viewModel::deleteTextStyle,
            onDismiss = { showTextStyleDialog = false }
        )
    }

    if (showFullLayerManager) {
        LayerPropertiesManagerDialog(
            doc = state.document,
            onCreateLayer = viewModel::createLayer,
            onSetCurrentLayer = viewModel::setCurrentLayer,
            onUpdateLayer = viewModel::updateLayer,
            onDeleteLayer = viewModel::deleteLayer,
            onIsolateLayer = viewModel::isolateLayer,
            onShowAllLayers = viewModel::showAllLayers,
            onThawAllLayers = viewModel::thawAllLayers,
            onUnlockAllLayers = viewModel::unlockAllLayers,
            onPurgeUnusedLayers = viewModel::purgeUnusedLayers,
            onDismiss = { showFullLayerManager = false }
        )
    }

    state.pendingTextInsertAt?.let { insertPos ->
        PlaceTextDialog(
            doc = state.document,
            position = insertPos,
            isMultilineInitial = state.pendingMTextIsMultiline,
            onConfirm = { text, height, rot, styleName, align, isMultiline ->
                viewModel.commitPlacedText(insertPos, text, height, rot, styleName, align, isMultiline)
            },
            onDismiss = viewModel::dismissPendingTextPlace
        )
    }

    if (showBlockManagerDialog) {
        BlockManagerDialog(
            doc = state.document,
            selectedCount = state.selectedEntities.size,
            onCreateBlock = { name -> viewModel.createBlockDefinition(name) },
            onStartInsertBlock = { bName ->
                viewModel.updateToolConfig { it.copy(insertBlockName = bName) }
                viewModel.selectTool(ActiveTool.Draw(DrawTool.INSERT))
            },
            onDeleteBlock = viewModel::deleteBlockDefinition,
            onDismiss = { showBlockManagerDialog = false }
        )
    }

    if (showInsertBlockDialog) {
        InsertBlockDialog(
            doc = state.document,
            initialBlockName = state.pendingInsertBlockName ?: state.toolConfig.insertBlockName,
            initialScale = state.toolConfig.insertScale,
            initialRotationDeg = state.toolConfig.insertRotationDeg,
            onConfirmInsert = { blockName, insertionPoint, scale, rot ->
                showInsertBlockDialog = false
                if (insertionPoint == null) {
                    viewModel.updateToolConfig {
                        it.copy(insertBlockName = blockName, insertScale = scale, insertRotationDeg = rot)
                    }
                } else {
                    viewModel.insertBlockReference(blockName, insertionPoint, scale, rot)
                }
            },
            onDismiss = { showInsertBlockDialog = false }
        )
    }

    if (showDesignPropertiesDialog) {
        DesignPropertiesDialog(
            doc = state.document,
            onApply = viewModel::updateDesignProperties,
            onDismiss = { showDesignPropertiesDialog = false }
        )
    }

    if (showDrawingExplorerDialog) {
        DrawingExplorerDialog(
            doc = state.document,
            onFocusEntity = viewModel::focusEntityById,
            onDismiss = { showDrawingExplorerDialog = false }
        )
    }

    if (showExportDialog) {
        ExportConfigDialog(
            drawingName = state.document.name,
            initialConfig = lastExportConfig,
            onConfirmExport = { cfg ->
                showExportDialog = false
                lastExportConfig = cfg
                pendingExportConfig = cfg
                exportLauncher.launch("${state.document.name}.${cfg.format.extension}")
            },
            onDismiss = { showExportDialog = false }
        )
    }

    if (showSaveAsDialog) {
        SaveAsDialog(
            currentName = state.document.name,
            currentFormat = state.document.sourceFormat,
            onConfirm = { newName, format ->
                viewModel.saveAsCopy(newName, format)
                showSaveAsDialog = false
            },
            onDismiss = { showSaveAsDialog = false }
        )
    }

    if (showUnitsDialog) {
        UnitSettingsDialog(
            doc = state.document,
            onApply = viewModel::applyUnitSettings,
            onDismiss = { showUnitsDialog = false }
        )
    }

    if (showRenameDialog) {
        var editedName by remember(state.document.name) { mutableStateOf(state.document.name) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Current Drawing") },
            text = {
                OutlinedTextField(value = editedName, onValueChange = { editedName = it }, label = { Text("Name") }, singleLine = true)
            },
            confirmButton = {
                Button(onClick = { viewModel.saveDrawing(editedName); showRenameDialog = false }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") } }
        )
    }

    if (showHistoryDialog) {
        UndoRedoHistoryDialog(
            state = state,
            onUndoSteps = { steps ->
                viewModel.undo(steps)
                showHistoryDialog = false
            },
            onRedoSteps = { steps ->
                viewModel.redo(steps)
                showHistoryDialog = false
            },
            onDismiss = { showHistoryDialog = false }
        )
    }

    if (showCustomizeDialog) {
        CustomizeWorkspaceDialog(
            config = state.customization,
            onSave = viewModel::updateCustomization,
            onResetDefaults = viewModel::resetCustomizationToDefaults,
            onDismiss = { showCustomizeDialog = false }
        )
    }

    if (state.showCanvasContextMenu) {
        CanvasQuickContextMenuDialog(
            lastCommand = state.lastCommandInput,
            canFinish = state.session.collectedPoints.isNotEmpty(),
            canUndo = state.canUndo,
            canRedo = state.canRedo,
            osnapEnabled = state.snapSettings.osnapEnabled,
            onRepeatLast = viewModel::repeatLastCommand,
            onFinish = { viewModel.finishActiveTool(closeShape = false) },
            onCancel = { viewModel.executeShortcutAction("act:CANCEL") },
            onUndo = { viewModel.undo() },
            onRedo = { viewModel.redo() },
            onZoomExtents = viewModel::zoomExtents,
            onToggleOsnap = viewModel::toggleOsnap,
            onToggleFullScreen = viewModel::toggleFullScreen,
            onOpenCustomize = { showCustomizeDialog = true },
            onDismiss = viewModel::dismissCanvasContextMenu
        )
    }

    state.errorDialogPair?.let { (title, message) ->
        AlertDialog(
            onDismissRequest = viewModel::dismissErrorDialog,
            title = { Text(title) },
            text = { Text(message) },
            confirmButton = { Button(onClick = viewModel::dismissErrorDialog) { Text("OK") } }
        )
    }
}

@Composable
private fun QuickAccessRibbonBar(
    state: CadWorkspaceUiState,
    onRunTrigger: (String) -> Unit,
    onOpenCustomize: () -> Unit
) {
    val pinnedTools = remember(state.customization.toolPrefs) { state.customization.pinnedTools() }
    val pinnedAliases = remember(state.customization.customAliases) {
        state.customization.customAliases.filter { it.pinnedQuickAccess }
    }
    if (pinnedTools.isEmpty() && pinnedAliases.isEmpty()) return

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        modifier = Modifier.fillMaxWidth()
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(pinnedTools, key = { it.toolId }) { tool ->
                val isActive = state.activeTool.displayName.equals(tool.commandTrigger, ignoreCase = true)
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isActive) CadCyan.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .border(1.dp, if (isActive) CadCyan else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onRunTrigger(tool.commandTrigger) }
                        .testTag("qab_tool_${tool.commandTrigger.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            toolIconForId(tool.toolId),
                            contentDescription = tool.effectiveLabel,
                            tint = if (isActive) CadCyan else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = tool.effectiveLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isActive) CadCyan else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }
            items(pinnedAliases, key = { "qab_macro_${it.alias}" }) { alias ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = CadAmber.copy(alpha = 0.14f),
                    modifier = Modifier
                        .border(1.dp, CadAmber.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onRunTrigger(alias.alias) }
                        .testTag("qab_macro_${alias.alias.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = alias.alias, tint = CadAmber, modifier = Modifier.size(14.dp))
                        Text(
                            text = alias.alias,
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = CadAmber,
                            maxLines = 1
                        )
                    }
                }
            }
            item {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenCustomize)
                        .testTag("quick_customize_cui_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.Build, contentDescription = "Customize Toolbar", tint = CadCyan, modifier = Modifier.size(14.dp))
                        Text("CUI", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall, color = CadCyan)
                    }
                }
            }
        }
    }
}

@Composable
private fun UndoRedoHistoryDialog(
    state: CadWorkspaceUiState,
    onUndoSteps: (Int) -> Unit,
    onRedoSteps: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Undo / Redo History") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onUndoSteps(1) },
                        enabled = state.canUndo,
                        modifier = Modifier.weight(1f).testTag("history_undo_one_btn")
                    ) {
                        Text("Undo (${state.undoCount})")
                    }
                    OutlinedButton(
                        onClick = { onRedoSteps(1) },
                        enabled = state.canRedo,
                        modifier = Modifier.weight(1f).testTag("history_redo_one_btn")
                    ) {
                        Text("Redo (${state.redoCount})")
                    }
                }
                if (state.undoHistoryLabels.isEmpty() && state.redoHistoryLabels.isEmpty()) {
                    Text(
                        text = "No drafting history recorded yet in this session.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (state.redoHistoryLabels.isNotEmpty()) {
                            item {
                                Text(
                                    text = "REDO STACK (Tap to reapply)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CadAmber
                                )
                            }
                            items(state.redoHistoryLabels.size) { index ->
                                val label = state.redoHistoryLabels[index]
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onRedoSteps(index + 1) }
                                ) {
                                    Text(
                                        text = "+${index + 1}  $label",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                        if (state.undoHistoryLabels.isNotEmpty()) {
                            item {
                                Text(
                                    text = "UNDO STACK (Tap to revert)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CadCyan,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                            items(state.undoHistoryLabels.size) { index ->
                                val label = state.undoHistoryLabels[index]
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onUndoSteps(index + 1) }
                                ) {
                                    Text(
                                        text = "-${index + 1}  $label",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun ActivePanelHost(
    state: CadWorkspaceUiState,
    viewModel: CadWorkspaceViewModel,
    onOpenDimSettings: () -> Unit,
    onOpenTextStyles: () -> Unit,
    onOpenFullLayerManager: () -> Unit,
    onOpenBlockManager: () -> Unit = {}
) {
    when (state.activePanelTab) {
        WorkspacePanelTab.DRAW -> DrawToolPanel(
            activeTool = state.activeTool,
            sessionPointsCount = state.session.collectedPoints.size,
            config = state.toolConfig,
            currentTextStyleName = state.document.currentTextStyleName,
            customization = state.customization,
            onSelectTool = viewModel::selectTool,
            onUpdateConfig = viewModel::updateToolConfig,
            onFinishShape = viewModel::finishActiveTool,
            onOpenTextStyles = onOpenTextStyles
        )
        WorkspacePanelTab.MODIFY -> ModifyToolPanel(
            activeTool = state.activeTool,
            selectedCount = state.selectedEntities.size,
            config = state.toolConfig,
            sessionPointsCount = state.session.collectedPoints.size,
            customization = state.customization,
            onSelectTool = viewModel::selectTool,
            onUpdateConfig = viewModel::updateToolConfig,
            onSelectAll = viewModel::selectAll,
            onDeselectAll = viewModel::deselectAll,
            onFinishModify = { viewModel.finishActiveTool(closeShape = false) }
        )
        WorkspacePanelTab.DIMENSION -> DimensionToolPanel(
            activeTool = state.activeTool,
            sessionPointsCount = state.session.collectedPoints.size,
            selectedLineCount = state.selectedEntities.count { it is com.example.cad.model.CadEntity.CadLine },
            customization = state.customization,
            onSelectSmartDimension = { viewModel.selectTool(ActiveTool.Dimensioning) },
            onSelectDimension = { viewModel.selectTool(ActiveTool.Dimension(it)) },
            onFinishDimension = { viewModel.finishActiveTool(closeShape = false) },
            onResetDimension = { viewModel.selectTool(ActiveTool.Dimensioning) },
            onDimensionSelectedLines = viewModel::dimensionSelectedLines,
            onOpenDimensionSettings = onOpenDimSettings
        )
        WorkspacePanelTab.LAYERS -> LayerManagerPanel(
            doc = state.document,
            onCreateLayer = viewModel::createLayer,
            onSetCurrentLayer = viewModel::setCurrentLayer,
            onUpdateLayer = viewModel::updateLayer,
            onDeleteLayer = viewModel::deleteLayer,
            onOpenFullLayerManager = onOpenFullLayerManager
        )
        WorkspacePanelTab.BLOCKS -> BlocksPanel(
            blocks = state.document.blocks,
            selectedCount = state.selectedEntities.size,
            onCreateBlock = { name -> viewModel.createBlockDefinition(name) },
            onStartInsertBlock = { bName ->
                viewModel.updateToolConfig { it.copy(insertBlockName = bName) }
                viewModel.selectTool(ActiveTool.Draw(DrawTool.INSERT))
            },
            onDeleteBlock = viewModel::deleteBlockDefinition,
            onOpenBlockManager = onOpenBlockManager
        )
        WorkspacePanelTab.MEASURE -> MeasureToolPanel(
            state = state,
            customization = state.customization,
            onSelectMeasure = { viewModel.selectTool(ActiveTool.Measure(it)) },
            onClearMeasurement = viewModel::clearMeasurement
        )
        WorkspacePanelTab.PROPERTIES -> PropertiesPanel(
            doc = state.document,
            selectedEntities = state.selectedEntities,
            onUpdateProperties = viewModel::updateSelectedProperties,
            onUpdateGeometry = viewModel::updateSingleEntityGeometry
        )
        null -> Unit
    }
}

@Composable
private fun WorkspaceTabButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    val bg = if (active) CadCyan.copy(alpha = 0.2f) else Color.Transparent
    val tint = if (active) CadCyan else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

@Composable
internal fun ModelLayoutTabsRow(
    state: CadWorkspaceUiState,
    onSwitchLayout: (String) -> Unit,
    onAddLayout: () -> Unit,
    onRenameLayout: (String, String) -> Unit,
    onDeleteLayout: (String) -> Unit
) {
    var manageTargetId by remember { mutableStateOf<String?>(null) }

    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(state.document.layouts, key = { it.id }) { layout ->
            val selected = layout.id == state.document.activeLayoutId
            Surface(
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .border(1.dp, if (selected) CadCyan else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                        if (selected && !layout.isModelSpace) manageTargetId = layout.id
                        else onSwitchLayout(layout.id)
                    }
                    .testTag("layout_tab_${layout.name.lowercase().replace(" ", "_")}")
            ) {
                Text(
                    text = layout.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) CadCyan else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
        item {
            IconButton(
                onClick = onAddLayout,
                modifier = Modifier.size(28.dp).testTag("add_layout_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Layout", modifier = Modifier.size(16.dp))
            }
        }
    }

    manageTargetId?.let { lid ->
        val layout = state.document.layouts.firstOrNull { it.id == lid }
        if (layout != null) {
            var newName by remember(lid) { mutableStateOf(layout.name) }
            AlertDialog(
                onDismissRequest = { manageTargetId = null },
                title = { Text("Manage ${layout.name}") },
                text = {
                    OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("Layout Name") }, singleLine = true)
                },
                confirmButton = {
                    Button(onClick = { onRenameLayout(lid, newName); manageTargetId = null }) { Text("Rename") }
                },
                dismissButton = {
                    TextButton(onClick = { onDeleteLayout(lid); manageTargetId = null }) { Text("Delete", color = CadCoral) }
                }
            )
        }
    }
}

@Composable
internal fun CommandLineBar(
    state: CadWorkspaceUiState,
    commandText: String,
    onCommandTextChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onToggleExpand: () -> Unit,
    onCliFocusChanged: (Boolean) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        AnimatedVisibility(visible = state.commandBarExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0B1017), RoundedCornerShape(8.dp))
                    .padding(8.dp)
            ) {
                LazyColumn(modifier = Modifier.heightIn(max = 110.dp)) {
                    items(state.commandHistory) { entry ->
                        Text(
                            text = entry.text,
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                entry.isError -> CadCoral
                                entry.isCommand -> CadCyan
                                else -> Color(0xFFECF2F8)
                            }
                        )
                    }
                }
                if (commandText.isNotBlank()) {
                    val allCmds = remember(state.customization.customAliases) {
                        (state.customization.customAliases.map { it.alias } + CommandProcessor.allKnownCommands).distinct()
                    }
                    val suggestions = allCmds.filter {
                        it.startsWith(commandText.trim().uppercase())
                    }.take(6)
                    if (suggestions.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            items(suggestions) { cmd ->
                                FilterChip(
                                    selected = false,
                                    onClick = { onCommandTextChange(cmd) },
                                    label = { Text(cmd, fontFamily = JetBrainsMonoFamily) }
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = onToggleExpand,
                modifier = Modifier.size(34.dp).testTag("toggle_cmd_history_btn")
            ) {
                Icon(
                    if (state.commandBarExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                    contentDescription = "Expand command history",
                    tint = CadCyan,
                    modifier = Modifier.size(18.dp)
                )
            }
            OutlinedTextField(
                value = commandText,
                onValueChange = onCommandTextChange,
                placeholder = {
                    Text(
                        state.commandPrompt,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = { Icon(Icons.Default.Terminal, null, modifier = Modifier.size(16.dp), tint = CadCyan) },
                singleLine = true,
                textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSubmit() }),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .onFocusChanged { onCliFocusChanged(it.isFocused) }
                    .testTag("command_line_input")
            )
            IconButton(
                onClick = onSubmit,
                modifier = Modifier.size(40.dp).testTag("command_line_send_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Execute command", tint = CadCyan, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
internal fun CadStatusBar(
    state: CadWorkspaceUiState,
    onToggleOsnap: () -> Unit,
    onToggleOsnapMode: (com.example.cad.model.OsnapType) -> Unit,
    onOpenOsnapMenu: () -> Unit,
    onToggleGrid: () -> Unit,
    onToggleGridSnap: () -> Unit,
    onToggleOrtho: () -> Unit,
    onTogglePolar: () -> Unit,
    onToggleOtrack: () -> Unit,
    onToggleLineweight: () -> Unit,
    onToggleDynamicInput: () -> Unit,
    onOpenUnits: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatusPill("OSNAP", state.snapSettings.osnapEnabled, "status_osnap", onToggleOsnap)
        StatusPill(
            label = "END",
            active = state.snapSettings.osnapEnabled && com.example.cad.model.OsnapType.ENDPOINT in state.snapSettings.enabledOsnaps,
            tag = "status_osnap_end"
        ) { onToggleOsnapMode(com.example.cad.model.OsnapType.ENDPOINT) }
        StatusPill(
            label = "MID",
            active = state.snapSettings.osnapEnabled && com.example.cad.model.OsnapType.MIDPOINT in state.snapSettings.enabledOsnaps,
            tag = "status_osnap_mid"
        ) { onToggleOsnapMode(com.example.cad.model.OsnapType.MIDPOINT) }
        StatusPill(
            label = "INT",
            active = state.snapSettings.osnapEnabled && com.example.cad.model.OsnapType.INTERSECTION in state.snapSettings.enabledOsnaps,
            tag = "status_osnap_int"
        ) { onToggleOsnapMode(com.example.cad.model.OsnapType.INTERSECTION) }
        StatusPill("DSET…", false, "status_osnap_cfg", onOpenOsnapMenu)
        StatusPill("GRID", state.snapSettings.gridVisible, "status_grid", onToggleGrid)
        StatusPill("GSNAP", state.snapSettings.gridSnapEnabled, "status_gsnap", onToggleGridSnap)
        StatusPill("ORTHO", state.snapSettings.orthoMode, "status_ortho", onToggleOrtho)
        StatusPill("POLAR", state.snapSettings.polarTracking, "status_polar", onTogglePolar)
        StatusPill("OTRACK", state.snapSettings.osnapTrackingEnabled, "status_otrack", onToggleOtrack)
        StatusPill("LWT", state.snapSettings.showLineweights, "status_lwt", onToggleLineweight)
        StatusPill("DYN", state.snapSettings.dynamicInput, "status_dyn", onToggleDynamicInput)
        Spacer(Modifier.width(4.dp))
        Text(
            text = "${state.document.units.shortLabel.uppercase()} (${state.document.unitFormat.label}) • ${state.document.currentLayerName}",
            fontFamily = JetBrainsMonoFamily,
            style = MaterialTheme.typography.labelSmall,
            color = CadCyan,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onOpenUnits)
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .testTag("status_units_btn")
        )
    }
}

@Composable
private fun TabletVerticalDrawModifyRails(
    activeTool: ActiveTool,
    onSelectTool: (ActiveTool) -> Unit,
    onCollapse: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxHeight()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxHeight()) {
            Row(
                modifier = Modifier
                    .width(96.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("DRW/MOD", style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = CadCyan)
                IconButton(onClick = onCollapse, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Collapse left toolbars", modifier = Modifier.size(16.dp))
                }
            }
            Row(modifier = Modifier.weight(1f)) {
                Column(
                    modifier = Modifier
                        .width(48.dp)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    DrawTool.entries.filter { it != DrawTool.TRIANGLE }.forEach { tool ->
                        val selected = activeTool == ActiveTool.Draw(tool)
                        IconButton(
                            onClick = { onSelectTool(ActiveTool.Draw(tool)) },
                            modifier = Modifier
                                .size(48.dp)
                                .background(if (selected) CadCyan.copy(alpha = 0.22f) else Color.Transparent, RoundedCornerShape(6.dp))
                                .testTag("tablet_rail_draw_${tool.commandName.lowercase()}")
                        ) {
                            Icon(
                                toolIconForId("DRAW:${tool.commandName}"),
                                contentDescription = tool.label,
                                tint = if (selected) CadCyan else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .width(48.dp)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    ModifyTool.entries.filter { it != ModifyTool.DELETE && it != ModifyTool.UNDO && it != ModifyTool.REDO }.forEach { tool ->
                        val selected = activeTool == ActiveTool.Modify(tool)
                        IconButton(
                            onClick = { onSelectTool(ActiveTool.Modify(tool)) },
                            modifier = Modifier
                                .size(48.dp)
                                .background(if (selected) CadCyan.copy(alpha = 0.22f) else Color.Transparent, RoundedCornerShape(6.dp))
                                .testTag("tablet_rail_mod_${tool.commandName.lowercase()}")
                        ) {
                            Icon(
                                toolIconForId("MOD:${tool.commandName}"),
                                contentDescription = tool.label,
                                tint = if (selected) CadCyan else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabletVerticalDimensionRail(
    activeTool: ActiveTool,
    onSelectDimension: (DimensionType) -> Unit,
    onOpenDimSettings: () -> Unit,
    onCollapse: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .width(52.dp)
            .fillMaxHeight()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            IconButton(onClick = onCollapse, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.ChevronRight, contentDescription = "Collapse dimension toolbar", modifier = Modifier.size(16.dp))
            }
            DimensionType.entries.forEach { type ->
                val selected = activeTool == ActiveTool.Dimension(type)
                IconButton(
                    onClick = { onSelectDimension(type) },
                    modifier = Modifier
                        .size(48.dp)
                        .background(if (selected) CadCyan.copy(alpha = 0.22f) else Color.Transparent, RoundedCornerShape(6.dp))
                        .testTag("tablet_rail_dim_${type.commandName.lowercase()}")
                ) {
                    Icon(
                        Icons.Default.Straighten,
                        contentDescription = type.label,
                        tint = if (selected) CadCyan else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            IconButton(onClick = onOpenDimSettings, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Tune, contentDescription = "Dimension Style", tint = CadAmber, modifier = Modifier.size(19.dp))
            }
        }
    }
}

@Composable
private fun TabletCollapsedRailHandle(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .width(28.dp)
            .fillMaxHeight()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = "Expand $label rail", tint = CadCyan, modifier = Modifier.size(16.dp))
            Spacer(Modifier.height(4.dp))
            label.forEach { ch ->
                Text(ch.toString(), style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = CadCyan)
            }
        }
    }
}

@Composable
private fun StatusPill(label: String, active: Boolean, tag: String, onClick: () -> Unit) {
    val bg = if (active) CadEmerald.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface
    val fg = if (active) CadEmerald else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        color = bg,
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier
            .border(1.dp, if (active) CadEmerald else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFamily,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun PlotPreviewOverlay(
    state: CadWorkspaceUiState,
    initialConfig: ExportConfig,
    onExportPdf: (monochrome: Boolean, whitePaper: Boolean) -> Unit,
    onExportPng: (monochrome: Boolean, whitePaper: Boolean) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var whitePaper by remember { mutableStateOf(initialConfig.isWhiteBackground) }
    var monochrome by remember { mutableStateOf(initialConfig.isMonochrome) }
    var fittedForSize by remember(state.document.id) { mutableStateOf<Pair<Int, Int>?>(null) }
    var previewViewport by remember(state.document.id) {
        val bounds = state.spatialIndex?.totalBounds
            ?: GeometryEngine.boundsOfAll(state.document.entities, state.document.blocks)
        mutableStateOf(state.viewport.zoomToBounds(bounds, paddingRatio = 0.85))
    }

    val displayedDoc = remember(state.document, monochrome, whitePaper) {
        if (!monochrome) state.document
        else {
            val ink = if (whitePaper) 0xFF101923.toInt() else 0xFFECF2F8.toInt()
            state.document.copy(entities = state.document.entities.map { it.copyCommon(colorArgb = ink) })
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (whitePaper) Color(0xFFFDFEFE) else Color(0xFF0A192F))
            .testTag("plot_preview_overlay")
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { sz ->
                    val pair = sz.width to sz.height
                    if (sz.width > 10 && sz.height > 10 && fittedForSize != pair) {
                        val bounds = state.spatialIndex?.totalBounds
                            ?: GeometryEngine.boundsOfAll(state.document.entities, state.document.blocks)
                        previewViewport = previewViewport.copy(
                            viewWidthPx = sz.width.toFloat(),
                            viewHeightPx = sz.height.toFloat()
                        ).let { vp ->
                            if (fittedForSize == null) vp.zoomToBounds(bounds, paddingRatio = 0.86) else vp
                        }
                        fittedForSize = pair
                    }
                }
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        var vp = previewViewport
                        if (kotlin.math.abs(zoom - 1f) > 0.001f) {
                            vp = vp.zoomAtScreenPoint(zoom.toDouble(), centroid)
                        }
                        if (pan != Offset.Zero) {
                            vp = vp.panByScreenDelta(pan)
                        }
                        previewViewport = vp
                    }
                }
        ) {
            renderScene(
                doc = displayedDoc,
                viewport = previewViewport,
                snapSettings = state.snapSettings.copy(gridVisible = false),
                bgTheme = if (whitePaper) CanvasBackgroundTheme.PAPER_WHITE else CanvasBackgroundTheme.BLUEPRINT_NAVY,
                cursorWorld = null,
                snapResult = null,
                preview = PreviewGeometry(),
                spatialIndex = state.spatialIndex,
                plotPreviewOnly = true
            )
        }

        // Top Bar
        Surface(
            color = Color(0xD9131B26),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(14.dp)
                .border(1.dp, Color(0xFF28374D), RoundedCornerShape(14.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "PLOT PREVIEW — ${state.document.name} (${state.document.activeLayout.name})",
                    style = MaterialTheme.typography.titleSmall,
                    color = CadCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                IconButton(onClick = onClose, modifier = Modifier.size(34.dp).testTag("close_plot_preview_btn")) {
                    Icon(Icons.Default.Close, "Close Plot Preview", tint = Color(0xFFECF2F8))
                }
            }
        }

        // Bottom Controls Pill
        Surface(
            color = Color(0xE0131B26),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = 18.dp)
                .border(1.dp, CadCyan.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TextButton(
                    onClick = {
                        val bounds = state.spatialIndex?.totalBounds
                            ?: GeometryEngine.boundsOfAll(state.document.entities, state.document.blocks)
                        previewViewport = previewViewport.zoomToBounds(bounds, paddingRatio = 0.86)
                    },
                    modifier = Modifier.testTag("plot_preview_fit_btn")
                ) {
                    Icon(Icons.Default.FitScreen, null, tint = CadCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Fit", color = CadCyan)
                }
                TextButton(
                    onClick = { whitePaper = !whitePaper },
                    modifier = Modifier.testTag("plot_preview_paper_btn")
                ) {
                    Text(if (whitePaper) "Paper" else "Blueprint", color = Color(0xFFECF2F8))
                }
                TextButton(
                    onClick = { monochrome = !monochrome },
                    modifier = Modifier.testTag("plot_preview_mono_btn")
                ) {
                    Text(if (monochrome) "Mono" else "Color", color = if (monochrome) CadEmerald else Color(0xFFECF2F8))
                }
                TextButton(
                    onClick = {
                        val cfg = initialConfig.copy(
                            format = ExportFormat.PDF,
                            backgroundMode = if (whitePaper) com.example.cad.io.ExportBackgroundMode.WHITE_PAPER else com.example.cad.io.ExportBackgroundMode.DARK_BLUEPRINT,
                            colorMode = if (monochrome) com.example.cad.io.ExportColorMode.MONOCHROME else com.example.cad.io.ExportColorMode.COLOR
                        )
                        com.example.cad.io.CadPrintHelper.printDrawing(context, state.document, cfg)
                    },
                    modifier = Modifier.testTag("plot_preview_print_btn")
                ) {
                    Icon(Icons.Default.Print, null, tint = CadEmerald, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Print", color = CadEmerald)
                }
                TextButton(
                    onClick = { onExportPdf(monochrome, whitePaper) },
                    modifier = Modifier.testTag("plot_preview_pdf_btn")
                ) {
                    Text("PDF", color = CadAmber)
                }
                TextButton(
                    onClick = { onExportPng(monochrome, whitePaper) },
                    modifier = Modifier.testTag("plot_preview_png_btn")
                ) {
                    Text("PNG", color = CadAmber)
                }
            }
        }
    }
}

@Composable
private fun WorkspaceViewModePillGroup(
    activeMode: WorkspaceViewMode,
    viewportText: String,
    showRotate: Boolean,
    forceLandscape: Boolean,
    onSelectMode: (WorkspaceViewMode) -> Unit,
    onToggleRotate: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                .testTag("workspace_screen_size_badge")
        ) {
            Text(
                text = viewportText,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMonoFamily,
                color = CadCyan,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                WorkspaceViewMode.entries.forEach { mode ->
                    val selected = activeMode == mode
                    val icon = when (mode) {
                        WorkspaceViewMode.MOBILE -> Icons.Default.Smartphone
                        WorkspaceViewMode.TABLET -> Icons.Default.Tablet
                        WorkspaceViewMode.DESKTOP -> Icons.Default.DesktopWindows
                    }
                    val tag = when (mode) {
                        WorkspaceViewMode.MOBILE -> "view_mode_mobile_btn"
                        WorkspaceViewMode.TABLET -> "view_mode_tablet_btn"
                        WorkspaceViewMode.DESKTOP -> "computer_mode_btn"
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) CadCyan.copy(alpha = 0.2f) else Color.Transparent)
                            .border(
                                width = if (selected) 1.dp else 0.dp,
                                color = if (selected) CadCyan else Color.Transparent,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .clickable { onSelectMode(mode) }
                            .padding(horizontal = 6.dp, vertical = 5.dp)
                            .testTag(tag),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            icon,
                            contentDescription = mode.label,
                            tint = if (selected) CadCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = mode.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) CadCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        if (showRotate) {
            IconButton(
                onClick = onToggleRotate,
                modifier = Modifier
                    .size(32.dp)
                    .testTag("tablet_rotate_btn")
            ) {
                Icon(
                    Icons.Default.ScreenRotation,
                    contentDescription = if (forceLandscape) "Portrait" else "Landscape",
                    tint = if (forceLandscape) CadEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
