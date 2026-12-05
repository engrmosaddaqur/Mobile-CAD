package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Tablet
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.cad.io.DefaultDwgSdkBridge
import com.example.cad.model.CadAngleFormat
import com.example.cad.model.CadGridStyle
import com.example.cad.model.CadUnitFormat
import com.example.cad.model.CadUnits
import com.example.cad.model.CanvasBackgroundTheme
import com.example.cad.model.WorkspaceCustomizationConfig
import com.example.data.CadDatabase
import com.example.data.CadFileRepository
import com.example.data.WorkspaceViewMode
import com.example.data.LocalStorageStats
import com.example.data.UserPreferences
import com.example.data.UserPreferencesRepository
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.CadAmber
import com.example.ui.theme.CadEmerald
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.workspace.CustomizeWorkspaceDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    prefsRepo: UserPreferencesRepository,
    onNavigateBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showCustomizeDialog by remember { mutableStateOf(false) }
    val storageRepo = remember(context) {
        CadFileRepository(context.applicationContext, CadDatabase.getInstance(context.applicationContext).recentDrawingDao())
    }
    var storageStats by remember { mutableStateOf<LocalStorageStats?>(null) }

    LaunchedEffect(Unit) {
        storageStats = runCatching { storageRepo.getLocalStorageStats() }.getOrNull()
    }

    val saveApkLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val resultMsg = withContext(Dispatchers.IO) {
                    runCatching {
                        val src = File(context.applicationInfo.sourceDir)
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            src.inputStream().use { input -> input.copyTo(out) }
                        } ?: error("Cannot open destination stream")
                        "APK saved successfully (${src.length() / (1024 * 1024)} MB)"
                    }.getOrElse { "APK save failed: ${it.message}" }
                }
                snackbarHostState.showSnackbar(resultMsg)
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("CAD Settings") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("settings_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .widthIn(max = 820.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SettingSectionCard("Interface Theme") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = preferences.themeMode == mode,
                                onClick = { scope.launch { prefsRepo.updateThemeMode(mode) } },
                                label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) },
                                modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            item {
                SettingSectionCard("Workspace Screen Preview Mode") {
                    Text(
                        text = when (preferences.workspaceViewMode) {
                            WorkspaceViewMode.MOBILE -> "Mobile Mode: Native touch layout sized for handheld phones."
                            WorkspaceViewMode.TABLET -> "Tablet Mode: Density-scaled ~720dp workspace with classic side Draw, Modify & Dimension rails."
                            WorkspaceViewMode.DESKTOP -> "Desktop Mode: AutoCAD Classic PC workspace with top menu bar, toolbars, and dockable inspectors."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WorkspaceViewMode.entries.forEach { mode ->
                            val icon = when (mode) {
                                WorkspaceViewMode.MOBILE -> Icons.Default.Smartphone
                                WorkspaceViewMode.TABLET -> Icons.Default.Tablet
                                WorkspaceViewMode.DESKTOP -> Icons.Default.DesktopWindows
                            }
                            FilterChip(
                                selected = preferences.workspaceViewMode == mode,
                                onClick = { scope.launch { prefsRepo.updateWorkspaceViewMode(mode) } },
                                leadingIcon = {
                                    Icon(icon, contentDescription = mode.label, modifier = Modifier.size(16.dp))
                                },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("settings_view_mode_${mode.name.lowercase()}")
                            )
                        }
                    }
                    if (preferences.workspaceViewMode == WorkspaceViewMode.DESKTOP) {
                        Text(
                            "Desktop Preview Scale",
                            style = MaterialTheme.typography.labelLarge
                        )
                        val scalePresets = listOf(
                            0.60f to "60% Compact",
                            0.75f to "75% Balanced",
                            1.00f to "100% Native"
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            scalePresets.forEach { (presetScale, presetLabel) ->
                                val isSelected = kotlin.math.abs(preferences.computerModeScale - presetScale) < 0.04f
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { scope.launch { prefsRepo.updateComputerModeScale(presetScale) } },
                                    label = { Text(presetLabel) },
                                    modifier = Modifier.testTag("pc_scale_chip_${(presetScale * 100).toInt()}")
                                )
                            }
                        }
                    }
                }
            }

            item {
                SettingSectionCard("Drawing Canvas Background") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CanvasBackgroundTheme.entries.forEach { bg ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { scope.launch { prefsRepo.updateCanvasTheme(bg) } }
                                    .padding(vertical = 6.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Color(bg.backgroundArgb))
                                        .border(2.dp, if (preferences.canvasTheme == bg) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(bg.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                if (preferences.canvasTheme == bg) {
                                    Text("Active", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }

            item {
                SettingSectionCard("Units, Grid & Precision") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Default Drawing Units", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CadUnits.entries.forEach { u ->
                                FilterChip(
                                    selected = preferences.defaultUnits == u,
                                    onClick = { scope.launch { prefsRepo.updateDefaultUnits(u) } },
                                    label = { Text(u.displayName) }
                                )
                            }
                        }

                        Text("Decimal Precision: ${preferences.decimalPrecision} places", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            (0..4).forEach { p ->
                                FilterChip(
                                    selected = preferences.decimalPrecision == p,
                                    onClick = { scope.launch { prefsRepo.updateDecimalPrecision(p) } },
                                    label = { Text(".$p") }
                                )
                            }
                        }

                        Text("Length Format", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CadUnitFormat.entries.forEach { f ->
                                FilterChip(
                                    selected = preferences.unitFormat == f,
                                    onClick = { scope.launch { prefsRepo.updateUnitFormat(f) } },
                                    label = { Text(f.label) }
                                )
                            }
                        }

                        Text("Angle Format", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CadAngleFormat.entries.forEach { af ->
                                FilterChip(
                                    selected = preferences.angleFormat == af,
                                    onClick = { scope.launch { prefsRepo.updateAngleFormat(af) } },
                                    label = { Text(af.label) }
                                )
                            }
                        }

                        Text("Grid Style", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CadGridStyle.entries.forEach { gs ->
                                FilterChip(
                                    selected = preferences.gridStyle == gs,
                                    onClick = { scope.launch { prefsRepo.updateGridStyle(gs) } },
                                    label = { Text(gs.label) }
                                )
                            }
                        }

                        Text("Grid Base Spacing: ${preferences.gridSpacing.toInt()} units", style = MaterialTheme.typography.labelLarge)
                        Slider(
                            value = preferences.gridSpacing.toFloat(),
                            onValueChange = { v -> scope.launch { prefsRepo.updateGridSpacing(v.toDouble()) } },
                            valueRange = 1f..100f
                        )

                        Text("Major Grid Line Every: ${preferences.majorLineEvery} cells", style = MaterialTheme.typography.labelLarge)
                        Slider(
                            value = preferences.majorLineEvery.toFloat(),
                            onValueChange = { v -> scope.launch { prefsRepo.updateMajorLineEvery(v.toInt()) } },
                            valueRange = 2f..12f,
                            steps = 9
                        )

                        Text("OSNAP AutoSnap Aperture: ${preferences.snapAperturePx.toInt()} px", style = MaterialTheme.typography.labelLarge)
                        Slider(
                            value = preferences.snapAperturePx,
                            onValueChange = { v -> scope.launch { prefsRepo.updateSnapAperturePx(v) } },
                            valueRange = 12f..48f
                        )

                        Text("Polar Tracking Increment", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(15.0, 30.0, 45.0, 90.0).forEach { deg ->
                                FilterChip(
                                    selected = preferences.polarIncrementDeg == deg,
                                    onClick = { scope.launch { prefsRepo.updatePolarIncrement(deg) } },
                                    label = { Text("${deg.toInt()}°") }
                                )
                            }
                        }
                    }
                }
            }

            item {
                SettingSectionCard("Auto-Save & Crash Recovery") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Enable Background Auto-Save", style = MaterialTheme.typography.bodyLarge)
                                Text("Writes recovery DXF snapshot automatically while editing", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = preferences.autoSaveEnabled,
                                onCheckedChange = { enabled ->
                                    scope.launch { prefsRepo.updateAutoSave(enabled, preferences.autoSaveIntervalSec) }
                                }
                            )
                        }
                        if (preferences.autoSaveEnabled) {
                            Text("Interval: Every ${preferences.autoSaveIntervalSec} seconds", style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = preferences.autoSaveIntervalSec.toFloat(),
                                onValueChange = { v -> scope.launch { prefsRepo.updateAutoSave(true, v.toInt()) } },
                                valueRange = 10f..90f
                            )
                        }
                    }
                }
            }

            item {
                val cfg = preferences.customization
                val hw = cfg.hardwareAccel
                val tg = cfg.touchGestures
                SettingSectionCard("Hardware Acceleration, Touch & Workspace CUI") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsSwitchRow(
                            title = "GPU Accelerated Canvas Compositing",
                            subtitle = "Hardware-accelerated RenderNode layer for 60-120fps drafting",
                            checked = hw.gpuAcceleratedCanvas
                        ) { enabled ->
                            scope.launch { prefsRepo.updateCustomization(cfg.copy(hardwareAccel = hw.copy(gpuAcceleratedCanvas = enabled))) }
                        }
                        SettingsSwitchRow(
                            title = "GPU Static Frame Caching",
                            subtitle = "Caches entity scene during hover/OSNAP & rubber-band previews",
                            checked = hw.gpuFrameCaching
                        ) { enabled ->
                            scope.launch { prefsRepo.updateCustomization(cfg.copy(hardwareAccel = hw.copy(gpuFrameCaching = enabled))) }
                        }
                        SettingsSwitchRow(
                            title = "Live FPS & Frame-Time HUD",
                            subtitle = "Displays GPU/SW mode, frame latency & culled object counts",
                            checked = hw.showPerformanceHud
                        ) { enabled ->
                            scope.launch { prefsRepo.updateCustomization(cfg.copy(hardwareAccel = hw.copy(showPerformanceHud = enabled))) }
                        }
                        SettingsSwitchRow(
                            title = "Inertial Pan Momentum (Fling)",
                            subtitle = "Smooth kinetic coasting after quick finger pan",
                            checked = tg.inertialFlingEnabled
                        ) { enabled ->
                            scope.launch { prefsRepo.updateCustomization(cfg.copy(touchGestures = tg.copy(inertialFlingEnabled = enabled))) }
                        }
                        SettingsSwitchRow(
                            title = "Precision Touch Loupe Magnifier",
                            subtitle = "Displays zoomed target reticle above fingertip while drafting/editing grips",
                            checked = tg.touchLoupeEnabled
                        ) { enabled ->
                            scope.launch { prefsRepo.updateCustomization(cfg.copy(touchGestures = tg.copy(touchLoupeEnabled = enabled))) }
                        }
                        Text(
                            "Pinch Zoom: ${String.format(Locale.US, "%.1fx", tg.pinchZoomSensitivity)} • Pan Speed: ${String.format(Locale.US, "%.1fx", tg.panSensitivity)}",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Slider(
                            value = tg.pinchZoomSensitivity,
                            onValueChange = { v -> scope.launch { prefsRepo.updateCustomization(cfg.copy(touchGestures = tg.copy(pinchZoomSensitivity = v))) } },
                            valueRange = 0.4f..2.5f
                        )
                        OutlinedButton(
                            onClick = { showCustomizeDialog = true },
                            modifier = Modifier.fillMaxWidth().testTag("settings_open_cui_btn")
                        ) {
                            Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Customize Tools, Shortcuts, Macros & Gestures (CUI)...")
                        }
                    }
                }
            }

            item {
                val sdkLoaded = DefaultDwgSdkBridge.isNativeLibraryLoaded()
                SettingSectionCard("CAD File & Plot Engine Diagnostics") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Lossless Storage: .CADMASTER Sidecar + AC1024 DXF",
                            style = MaterialTheme.typography.bodyMedium,
                            color = CadEmerald
                        )
                        Text(
                            text = "DWG Engine: Built-in binary R13–R2025 reader (AC1012–AC1018, AC1024–AC1032), binary R2000 writer, and vector PDF/SVG plotter with engineering scales." +
                                if (sdkLoaded) " Native SDK linked (${DefaultDwgSdkBridge.sdkName})." else "",
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = CadEmerald
                        )
                    }
                }
            }

            item {
                SettingSectionCard("Local Storage & Backup Cache") {
                    val stats = storageStats
                    Column(
                        modifier = Modifier.testTag("settings_local_storage_card"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (stats != null) {
                            Text(
                                "Saved Drawings: ${stats.drawingCount} (${formatBytesCompact(stats.drawingsBytes)}) • Thumbnails: ${formatBytesCompact(stats.thumbnailsBytes)}",
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.labelSmall
                            )
                            Text(
                                "Rollback Backups (.bak): ${stats.backupCount} (${formatBytesCompact(stats.backupsBytes)}) • Temp Cache: ${formatBytesCompact(stats.cacheBytes)}",
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text("Calculating local offline storage...", style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val freed = storageRepo.clearBackupsAndCache()
                                    storageStats = runCatching { storageRepo.getLocalStorageStats() }.getOrNull()
                                    snackbarHostState.showSnackbar("Cleared ${formatBytesCompact(freed)} of backups & temporary cache")
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("settings_clean_cache_btn")
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Clean Backups & Cache")
                        }
                    }
                }
            }

            item {
                SettingSectionCard("App APK Export & Backup") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Save a copy of the MOBILE CAD installer (.apk) to device storage or share it directly.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { saveApkLauncher.launch("MOBILE_CAD_v1.0.apk") },
                                modifier = Modifier.weight(1f).testTag("export_apk_btn")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Save APK")
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val shareResult = withContext(Dispatchers.IO) {
                                            runCatching {
                                                val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                                                val destApk = File(exportDir, "MOBILE_CAD_v1.0.apk")
                                                File(context.applicationInfo.sourceDir).copyTo(destApk, overwrite = true)
                                                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", destApk)
                                            }
                                        }
                                        shareResult.onSuccess { uri ->
                                            val intent = Intent(Intent.ACTION_SEND).apply {
                                                type = "application/vnd.android.package-archive"
                                                putExtra(Intent.EXTRA_STREAM, uri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(intent, "Share MOBILE CAD APK"))
                                        }.onFailure { err ->
                                            snackbarHostState.showSnackbar("Share failed: ${err.message}")
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f).testTag("share_apk_btn")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share APK")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomizeDialog) {
        CustomizeWorkspaceDialog(
            config = preferences.customization,
            onSave = { updated -> scope.launch { prefsRepo.updateCustomization(updated) } },
            onResetDefaults = { scope.launch { prefsRepo.updateCustomization(WorkspaceCustomizationConfig()) } },
            onDismiss = { showCustomizeDialog = false }
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    switchTag: String = "",
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (switchTag.isNotEmpty()) Modifier.testTag(switchTag) else Modifier
        )
    }
}

@Composable
private fun SettingSectionCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

private fun formatBytesCompact(bytes: Long): String {
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    }
}
