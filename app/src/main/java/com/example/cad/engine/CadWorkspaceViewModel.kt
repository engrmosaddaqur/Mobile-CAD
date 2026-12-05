package com.example.cad.engine

import android.app.Application
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.cad.geometry.CadSpatialIndex
import com.example.cad.geometry.GeometryEngine
import com.example.cad.geometry.GeometryOperations
import com.example.cad.geometry.SnapCandidate
import com.example.cad.geometry.SnapEngine
import com.example.cad.geometry.SnapResult
import com.example.cad.geometry.TouchSnapResolution
import com.example.cad.io.ExportConfig
import com.example.cad.io.ExportFormat
import com.example.cad.io.SampleDrawings
import com.example.cad.model.CadAngleFormat
import com.example.cad.model.CadDocument
import com.example.cad.model.CadEntity
import com.example.cad.model.CadEntity.*
import com.example.cad.model.CadGridStyle
import com.example.cad.model.CadLayer
import com.example.cad.model.CadLayout
import com.example.cad.model.CadLineType
import com.example.cad.model.CadSourceFormat
import com.example.cad.model.CadTextAlignment
import com.example.cad.model.CadTextStyle
import com.example.cad.model.CadUnitFormat
import com.example.cad.model.CadUnits
import com.example.cad.model.DimensionStyle
import com.example.cad.model.DimensionType
import com.example.cad.model.OsnapType
import com.example.cad.model.SnapSettings
import com.example.cad.model.ThreeFingerTapAction
import com.example.cad.model.TouchDoubleTapAction
import com.example.cad.model.TouchLongPressAction
import com.example.cad.model.TwoFingerTapAction
import com.example.cad.model.Vec2
import com.example.cad.model.WorkspaceCustomizationConfig
import com.example.cad.render.PreviewGeometry
import com.example.cad.render.ViewportState
import com.example.data.CadDatabase
import com.example.data.CadFileRepository
import com.example.data.CadImportOutcome
import com.example.data.UserPreferences
import com.example.data.UserPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

data class GripQuickMenuTarget(
    val entityId: String,
    val gripIndex: Int,
    val worldPos: Vec2,
    val entityLayer: String
)

data class CadWorkspaceUiState(
    val document: CadDocument = CadDocument(),
    val viewport: ViewportState = ViewportState(),
    val activeTool: ActiveTool = ActiveTool.Select,
    val activePanelTab: WorkspacePanelTab? = WorkspacePanelTab.DRAW,
    val snapSettings: SnapSettings = SnapSettings(),
    val toolConfig: ToolNumericConfig = ToolNumericConfig(),
    val session: ToolSession = ToolSession(),
    val cursorWorld: Vec2? = null,
    val snapResult: SnapResult? = null,
    val lockedSnap: SnapResult? = null,
    val snapCandidates: List<SnapCandidate> = emptyList(),
    val snapCycleIndex: Int = 0,
    val isTouchSnapSliding: Boolean = false,
    val canvasDensity: Float = 2.5f,
    val rectSelectionDrag: Pair<Vec2, Vec2>? = null,
    val measurement: MeasurementReadout? = null,
    val commandPrompt: String = "Ready — Select a tool or type a command (LINE, CIRCLE, MOVE...)",
    val commandHistory: List<CommandHistoryEntry> = listOf(
        CommandHistoryEntry("Mobile CAD Engine v2.0 initialized. Native .cadmaster & DXF AC1024 engine ready.")
    ),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val undoCount: Int = 0,
    val redoCount: Int = 0,
    val undoDescription: String? = null,
    val redoDescription: String? = null,
    val undoHistoryLabels: List<String> = emptyList(),
    val redoHistoryLabels: List<String> = emptyList(),
    val statusBannerMessage: String? = null,
    val errorDialogPair: Pair<String, String>? = null,
    val isBusy: Boolean = false,
    val loadingMessage: String = "Loading CAD Drawing...",
    val commandBarExpanded: Boolean = false,
    val isFullScreen: Boolean = false,
    val showPlotPreview: Boolean = false,
    val pendingTextInsertAt: Vec2? = null,
    val pendingMTextIsMultiline: Boolean = false,
    val pendingInsertBlockName: String? = null,
    val clipboardEntities: List<CadEntity> = emptyList(),
    val pendingOpenDialog: String? = null,
    val showCanvasContextMenu: Boolean = false,
    val gripQuickMenuTarget: GripQuickMenuTarget? = null,
    val armedGripStretch: GripQuickMenuTarget? = null,
    val showDynamicInputEditor: Boolean = false,
    val lastCommandInput: String = "LINE",
    val customization: WorkspaceCustomizationConfig = WorkspaceCustomizationConfig(),
    val spatialIndex: CadSpatialIndex? = null
) {
    val activeDynamicAnchor: Vec2?
        get() {
            armedGripStretch?.let { return it.worldPos }
            session.collectedPoints.lastOrNull()?.let { return it }
            val dragging = session.draggingGrip
            if (dragging != null) {
                val ent = document.entities.firstOrNull { it.id == dragging.first }
                if (ent != null) return GeometryOperations.gripsOf(ent).getOrNull(dragging.second)
            }
            return null
        }

    val selectedEntities: List<CadEntity>
        get() {
            val idx = spatialIndex
            return if (idx != null && idx.entityCount == document.entities.size) {
                val out = ArrayList<CadEntity>(idx.selectedIndices.size)
                for (i in idx.selectedIndices) {
                    val e = document.entities[i]
                    if (e.isSelected) out.add(e)
                }
                out
            } else {
                document.entities.filter { it.isSelected }
            }
        }

    val previewGeometry: PreviewGeometry
        get() {
            val armed = armedGripStretch
            val cur = lockedSnap?.point ?: snapResult?.point ?: cursorWorld
            if (armed != null && cur != null) {
                val ent = document.entities.firstOrNull { it.id == armed.entityId }
                if (ent != null) {
                    val ghost = GeometryOperations.moveGrip(ent, armed.gripIndex, cur)
                    val guide = CadLine(layerName = "CONSTRUCTION", start = armed.worldPos, end = cur)
                    val d = armed.worldPos.distanceTo(cur)
                    val ang = (cur - armed.worldPos).angleDeg()
                    return PreviewGeometry(
                        entities = listOf(ghost, guide),
                        measurementText = String.format(java.util.Locale.US, "%.2f %s  ∠%.1f°", d, document.units.shortLabel, ang),
                        measurementAnchor = cur
                    )
                }
            }
            return CadToolExecutor.buildPreview(
                activeTool = activeTool,
                session = session,
                cursorWorld = cur,
                doc = document,
                config = toolConfig,
                rectSelectionDrag = rectSelectionDrag
            )
        }
}

class CadWorkspaceViewModel(application: Application) : AndroidViewModel(application) {
    private val db = CadDatabase.getInstance(application)
    private val fileRepo = CadFileRepository(application, db.recentDrawingDao())
    private val prefsRepo = UserPreferencesRepository(application)

    private val _uiState = MutableStateFlow(CadWorkspaceUiState())
    val uiState: StateFlow<CadWorkspaceUiState> = _uiState.asStateFlow()

    val userPreferences: StateFlow<UserPreferences> = MutableStateFlow(UserPreferences()).also { flow ->
        viewModelScope.launch {
            prefsRepo.preferencesFlow.collect { prefs ->
                flow.value = prefs
                _uiState.update { state ->
                    state.copy(
                        customization = prefs.customization,
                        snapSettings = state.snapSettings.copy(
                            gridSpacing = prefs.gridSpacing,
                            gridXSpacing = prefs.gridSpacing,
                            gridYSpacing = prefs.gridSpacing,
                            snapXSpacing = prefs.gridSpacing,
                            snapYSpacing = prefs.gridSpacing,
                            gridStyle = prefs.gridStyle,
                            majorLineEvery = prefs.majorLineEvery,
                            snapAperturePx = prefs.snapAperturePx,
                            polarIncrementDeg = prefs.polarIncrementDeg
                        )
                    )
                }
            }
        }
    }

    private val undoRedoManager = UndoRedoManager()
    private var autoSaveJob: Job? = null
    private var spatialIndexJob: Job? = null
    private var loadJob: Job? = null
    private var loadedKey: Pair<String, Boolean>? = null
    private var lastRouteLoadKey: Pair<String, Boolean>? = null
    private var pendingGripDragStartDoc: CadDocument? = null
    private var hasZoomedInitial = false

    fun loadDrawing(drawingId: String, recoverAutosave: Boolean = false, forceReload: Boolean = false) {
        val requestedKey = drawingId to recoverAutosave
        if (!forceReload && (loadedKey == requestedKey || lastRouteLoadKey == requestedKey)) return

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, loadingMessage = "Opening CAD Drawing...") }
            try {
                var missingFallback = false
                val loaded = when (drawingId) {
                    "new_blank" -> SampleDrawings.blankDrawing("Drawing_${System.currentTimeMillis() % 1000}")
                    else -> {
                        val diskOrCached = fileRepo.loadDrawingById(drawingId, preferRecovery = recoverAutosave)
                        if (diskOrCached != null) {
                            diskOrCached
                        } else {
                            missingFallback = true
                            SampleDrawings.architecturalStudioFloorPlan()
                        }
                    }
                }
                val initialIndex = withContext(Dispatchers.Default) {
                    CadSpatialIndex.build(loaded.entities, loaded.blocks)
                }
                loadedKey = requestedKey
                lastRouteLoadKey = requestedKey
                setNewDocument(loaded, prebuiltIndex = initialIndex)
                val banner = when {
                    loaded.importWarnings.isNotEmpty() -> loaded.importWarnings.first()
                    missingFallback -> "Saved file was unavailable; opened default architectural plan."
                    else -> null
                }
                if (banner != null) {
                    _uiState.update { it.copy(statusBannerMessage = banner) }
                }
                startAutoSaveLoop()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        errorDialogPair = "Failed to Load Drawing" to (t.message ?: "Unexpected error while reading drawing.")
                    )
                }
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun loadNewDocumentWithParams(name: String, projectGroup: String, units: CadUnits) {
        val doc = SampleDrawings.blankDrawing(name.ifBlank { "Untitled_CAD" }, projectGroup.ifBlank { "Default Project" }, units)
        loadedKey = doc.id to false
        setNewDocument(doc, prebuiltIndex = CadSpatialIndex.build(doc.entities, doc.blocks))
        viewModelScope.launch { fileRepo.saveDrawingInternal(doc, clearRecovery = true) }
        startAutoSaveLoop()
    }

    private fun setNewDocument(doc: CadDocument, prebuiltIndex: CadSpatialIndex? = null) {
        undoRedoManager.clear()
        pendingGripDragStartDoc = null
        hasZoomedInitial = false
        val syncIndex = prebuiltIndex ?: if (doc.entities.size < 1500) {
            CadSpatialIndex.build(doc.entities, doc.blocks)
        } else null

        _uiState.update {
            val bounds = syncIndex?.totalBounds ?: GeometryEngine.boundsOfAll(doc.entities, doc.blocks)
            it.copy(
                document = doc,
                spatialIndex = syncIndex,
                viewport = it.viewport.zoomToBounds(bounds),
                session = ToolSession(),
                activeTool = ActiveTool.Select,
                canUndo = false,
                canRedo = false,
                undoCount = 0,
                redoCount = 0,
                undoDescription = null,
                redoDescription = null,
                undoHistoryLabels = emptyList(),
                redoHistoryLabels = emptyList(),
                commandPrompt = "Opened '${doc.name}' (${doc.entities.size} entities, ${doc.layers.size} layers)"
            )
        }
        if (syncIndex == null) {
            scheduleSpatialIndexRebuild(doc)
        }
    }

    private fun scheduleSpatialIndexRebuild(doc: CadDocument) {
        spatialIndexJob?.cancel()
        if (doc.entities.size < 1500) {
            val idx = CadSpatialIndex.build(doc.entities, doc.blocks)
            _uiState.update { state ->
                if (state.document === doc) state.copy(spatialIndex = idx) else state
            }
            return
        }
        spatialIndexJob = viewModelScope.launch {
            val idx = withContext(Dispatchers.Default) {
                CadSpatialIndex.build(doc.entities, doc.blocks)
            }
            _uiState.update { state ->
                if (state.document === doc) state.copy(spatialIndex = idx) else state
            }
        }
    }

    private fun startAutoSaveLoop() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            while (true) {
                val prefs = userPreferences.value
                delay((prefs.autoSaveIntervalSec.coerceAtLeast(10)) * 1000L)
                val current = _uiState.value.document
                if (prefs.autoSaveEnabled && current.isDirty) {
                    fileRepo.writeAutoSave(current)
                }
            }
        }
    }

    fun onViewportSizeChanged(width: Float, height: Float) {
        if (width <= 10f || height <= 10f) return
        _uiState.update { state ->
            val nextVp = state.viewport.copy(viewWidthPx = width, viewHeightPx = height)
            if (!hasZoomedInitial) {
                hasZoomedInitial = true
                val bounds = state.spatialIndex?.totalBounds
                    ?: GeometryEngine.boundsOfAll(state.document.entities, state.document.blocks)
                state.copy(viewport = nextVp.zoomToBounds(bounds))
            } else {
                state.copy(viewport = nextVp)
            }
        }
    }

    fun onPinchOrPan(panDelta: Offset, zoomFactor: Float, centroid: Offset) {
        _uiState.update { state ->
            val touch = state.customization.touchGestures
            val vp = state.viewport.applyPinchAndPan(
                panDelta = panDelta,
                zoomFactor = zoomFactor,
                centroid = centroid,
                zoomSensitivity = touch.pinchZoomSensitivity,
                panSensitivity = touch.panSensitivity
            )
            state.copy(viewport = vp)
        }
    }

    fun panRawDelta(panDelta: Offset) {
        if (panDelta == Offset.Zero) return
        _uiState.update { state ->
            state.copy(viewport = state.viewport.panByScreenDelta(panDelta))
        }
    }

    fun onMouseWheelZoom(scrollY: Float, pointerScreen: Offset) {
        val sens = _uiState.value.customization.touchGestures.pinchZoomSensitivity.toDouble().coerceIn(0.4, 2.5)
        val step = kotlin.math.exp(kotlin.math.ln(1.15) * sens)
        val factor = if (scrollY > 0f) step else 1.0 / step
        _uiState.update { it.copy(viewport = it.viewport.zoomAtScreenPoint(factor, pointerScreen)) }
    }

    fun zoomInStep() {
        _uiState.update { it.copy(viewport = it.viewport.zoomStepAtCenter(1.35)) }
    }

    fun zoomOutStep() {
        _uiState.update { it.copy(viewport = it.viewport.zoomStepAtCenter(1.0 / 1.35)) }
    }

    fun zoomExtents() {
        _uiState.update { state ->
            val bounds = state.spatialIndex?.totalBounds
                ?: GeometryEngine.boundsOfAll(state.document.entities, state.document.blocks)
            state.copy(viewport = state.viewport.zoomToBounds(bounds))
        }
    }

    fun zoomAll() {
        _uiState.update { state ->
            val layout = state.document.activeLayout
            val bounds = if (!layout.isModelSpace) {
                com.example.cad.model.Bounds2D(-layout.paperWidthMm * 0.55, -layout.paperHeightMm * 0.55, layout.paperWidthMm * 0.55, layout.paperHeightMm * 0.55)
            } else {
                (state.spatialIndex?.totalBounds ?: GeometryEngine.boundsOfAll(state.document.entities, state.document.blocks)).expand(30.0)
            }
            state.copy(viewport = state.viewport.zoomToBounds(bounds))
        }
    }

    fun zoomPrevious() {
        _uiState.update { it.copy(viewport = it.viewport.zoomPrevious()) }
    }

    fun onCanvasDensityChanged(density: Float) {
        val clamped = density.coerceIn(1.0f, 4.5f)
        if (kotlin.math.abs(_uiState.value.canvasDensity - clamped) > 0.05f) {
            _uiState.update { it.copy(canvasDensity = clamped) }
        }
    }

    fun toggleLockCurrentSnap() {
        _uiState.update { state ->
            if (state.lockedSnap != null) {
                state.copy(
                    lockedSnap = null,
                    commandPrompt = "Snap target unlocked"
                )
            } else {
                val target = state.snapResult?.takeIf { it.osnapType != null }
                if (target != null) {
                    val pinned = target.copy(isLocked = true)
                    state.copy(
                        lockedSnap = pinned,
                        snapResult = pinned,
                        cursorWorld = pinned.point,
                        commandPrompt = "Locked onto ${pinned.osnapType!!.label} — Tap canvas to place point"
                    )
                } else {
                    state.copy(commandPrompt = "Move near an Endpoint, Midpoint, or Intersection to lock snap")
                }
            }
        }
    }

    fun clearSnapLock() {
        _uiState.update { it.copy(lockedSnap = null, snapCycleIndex = 0) }
    }

    fun cycleSnapCandidate() {
        _uiState.update { state ->
            val raw = state.cursorWorld ?: return@update state
            val nextIndex = state.snapCycleIndex + 1
            val res = computeTouchSnapResolution(
                raw = raw,
                state = state.copy(lockedSnap = null, snapCycleIndex = nextIndex),
                isTouchInput = true
            )
            state.copy(
                lockedSnap = if (res.snap.osnapType != null) res.snap.copy(isLocked = true) else null,
                snapResult = res.snap,
                snapCandidates = res.candidates,
                snapCycleIndex = nextIndex,
                cursorWorld = res.snap.point,
                commandPrompt = res.snap.osnapType?.let { "Snapped to ${it.label} (${res.candidates.size} nearby)" }
                    ?: "No overlapping snap targets nearby"
            )
        }
    }

    fun onPointerHover(screenPos: Offset) {
        _uiState.update { state ->
            val raw = state.viewport.screenToWorld(screenPos)
            val res = computeTouchSnapResolution(raw, state, isTouchInput = false)
            state.copy(
                cursorWorld = res.snap.point,
                snapResult = res.snap,
                snapCandidates = res.candidates
            )
        }
    }

    private fun findHitGrip(raw: Vec2, state: CadWorkspaceUiState): GripQuickMenuTarget? {
        val gripTol = SnapEngine.computeTouchSnapToleranceWorld(
            snapAperturePx = 28f,
            density = state.canvasDensity,
            zoom = state.viewport.zoom,
            isTouchInput = true,
            touchScale = 1.25f
        )
        var best: GripQuickMenuTarget? = null
        var bestDist = gripTol
        for (entity in state.selectedEntities) {
            val grips = GeometryOperations.gripsOf(entity)
            grips.forEachIndexed { idx, g ->
                val d = g.distanceTo(raw)
                if (d <= bestDist) {
                    bestDist = d
                    best = GripQuickMenuTarget(
                        entityId = entity.id,
                        gripIndex = idx,
                        worldPos = g,
                        entityLayer = entity.layerName
                    )
                }
            }
        }
        return best
    }

    private fun commitArmedGripStretch(targetPoint: Vec2) {
        val state = _uiState.value
        val armed = state.armedGripStretch ?: return
        val lockedLayers = state.document.layers.filter { it.isLocked }.map { it.name }.toSet()
        val targetEnt = state.document.entities.firstOrNull { it.id == armed.entityId }
        if (targetEnt == null || targetEnt.layerName in lockedLayers) {
            _uiState.update { it.copy(armedGripStretch = null, gripQuickMenuTarget = null, commandPrompt = "Layer locked — cannot stretch") }
            return
        }
        pushUndoSnapshot(state.document, "Grip Stretch")
        val updated = state.document.entities.map { e ->
            if (e.id == armed.entityId) GeometryOperations.moveGrip(e, armed.gripIndex, targetPoint) else e
        }
        val synced = GeometryOperations.updateAssociativeDimensions(updated)
        _uiState.update {
            it.copy(
                armedGripStretch = null,
                gripQuickMenuTarget = null,
                showDynamicInputEditor = false,
                lockedSnap = null,
                snapCycleIndex = 0,
                cursorWorld = targetPoint
            )
        }
        commitDocChange(state.document.copy(entities = synced, isDirty = true), "Stretched grip to (${String.format(java.util.Locale.US, "%.1f, %.1f", targetPoint.x, targetPoint.y)})")
    }

    fun onCanvasTap(screenPos: Offset) {
        val state = _uiState.value
        val raw = state.viewport.screenToWorld(screenPos)
        val tol = SnapEngine.computeTouchSnapToleranceWorld(
            snapAperturePx = state.snapSettings.snapAperturePx,
            density = state.canvasDensity,
            zoom = state.viewport.zoom,
            isTouchInput = true
        )

        if (state.armedGripStretch != null) {
            val snap = state.lockedSnap ?: computeTouchSnapResolution(raw, state, isTouchInput = true).snap
            commitArmedGripStretch(snap.point)
            return
        }

        if (state.activeTool is ActiveTool.Select || state.activeTool is ActiveTool.RectSelect) {
            val hitGrip = findHitGrip(raw, state)
            if (hitGrip != null) {
                _uiState.update {
                    it.copy(
                        gripQuickMenuTarget = hitGrip,
                        showCanvasContextMenu = false,
                        showDynamicInputEditor = false,
                        cursorWorld = hitGrip.worldPos,
                        commandPrompt = "Grip selected [${hitGrip.entityLayer}] — Choose Stretch, Move, Copy, Rotate, Scale or Erase"
                    )
                }
                return
            }

            val visibleLayers = state.document.layers.filter { it.isOn && !it.isFrozen }.map { it.name }.toSet()
            val hit = GeometryEngine.hitTest(raw, state.document.entities, tol, state.document.blocks, visibleLayers, state.spatialIndex)
            val updated = state.document.entities.map { entity ->
                if (hit != null && entity.id == hit.id) entity.copyCommon(isSelected = !entity.isSelected)
                else entity
            }
            val selCount = updated.count { it.isSelected }
            val nextDoc = state.document.copy(entities = updated)
            _uiState.update {
                it.copy(
                    document = nextDoc,
                    cursorWorld = raw,
                    lockedSnap = null,
                    snapCycleIndex = 0,
                    gripQuickMenuTarget = null,
                    showDynamicInputEditor = false,
                    commandPrompt = if (hit != null) "Selected $selCount object(s) [${hit.layerName}]" else "Tap entity to select or drag Window/Crossing box"
                )
            }
            scheduleSpatialIndexRebuild(nextDoc)
            return
        }

        if (state.activeTool is ActiveTool.Pan || state.activeTool is ActiveTool.ZoomWindow) return

        val snap = state.lockedSnap ?: computeTouchSnapResolution(raw, state, isTouchInput = true).snap
        commitSnappedToolPoint(snap, state)
    }

    private fun commitSnappedToolPoint(snap: SnapResult, state: CadWorkspaceUiState) {
        val tol = SnapEngine.computeTouchSnapToleranceWorld(
            snapAperturePx = state.snapSettings.snapAperturePx,
            density = state.canvasDensity,
            zoom = state.viewport.zoom,
            isTouchInput = true
        )
        if (state.activeTool is ActiveTool.Draw &&
            (state.activeTool.tool == DrawTool.TEXT || state.activeTool.tool == DrawTool.MTEXT)
        ) {
            val isMt = state.activeTool.tool == DrawTool.MTEXT
            _uiState.update {
                it.copy(
                    pendingTextInsertAt = snap.point,
                    pendingMTextIsMultiline = isMt,
                    cursorWorld = snap.point,
                    snapResult = snap,
                    lockedSnap = null,
                    snapCycleIndex = 0,
                    isTouchSnapSliding = false,
                    commandPrompt = if (isMt) "MTEXT: Enter multiline text in dialog" else "TEXT: Enter text content and style in dialog"
                )
            }
            return
        }
        val preferPointOnly = snap.osnapType == OsnapType.ENDPOINT || snap.osnapType == OsnapType.INTERSECTION
        val outcome = CadToolExecutor.handlePointTap(
            activeTool = state.activeTool,
            point = snap.point,
            doc = state.document,
            session = state.session,
            config = state.toolConfig,
            hitToleranceWorld = tol,
            preferPointOnly = preferPointOnly,
            spatialIndex = state.spatialIndex
        )
        applyToolOutcome(outcome, snap)
    }

    fun dismissPendingTextPlace() {
        _uiState.update { it.copy(pendingTextInsertAt = null, pendingMTextIsMultiline = false) }
    }

    fun commitPlacedText(
        position: Vec2,
        text: String,
        height: Double,
        rotationDeg: Double,
        styleName: String,
        alignment: CadTextAlignment,
        isMultiline: Boolean = _uiState.value.pendingMTextIsMultiline
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) {
            dismissPendingTextPlace()
            return
        }
        val doc = _uiState.value.document
        pushUndoSnapshot(doc, if (isMultiline) "Add MText '$clean'" else "Add Text '$clean'")
        val entity = CadText(
            layerName = doc.currentLayerName,
            position = position,
            text = clean,
            height = height.coerceIn(0.5, 500.0),
            rotationDeg = rotationDeg,
            textStyleName = styleName,
            alignment = alignment,
            isMultiline = isMultiline
        )
        val nextDoc = doc.copy(
            entities = doc.entities + entity,
            currentTextStyleName = styleName,
            isDirty = true
        )
        _uiState.update {
            it.copy(
                pendingTextInsertAt = null,
                pendingMTextIsMultiline = false,
                activeTool = ActiveTool.Select,
                session = ToolSession()
            )
        }
        commitDocChange(nextDoc, "Placed ${if (isMultiline) "multiline " else ""}text \"$clean\"")
    }

    private fun isTouchPointPlacementTool(tool: ActiveTool): Boolean = when (tool) {
        is ActiveTool.Draw -> true
        is ActiveTool.Dimensioning -> true
        is ActiveTool.Dimension -> true
        is ActiveTool.Measure -> true
        is ActiveTool.Modify -> !tool.tool.isImmediateAction
        else -> false
    }

    fun onSingleFingerDragStart(screenPos: Offset) {
        val state = _uiState.value
        val raw = state.viewport.screenToWorld(screenPos)
        if (state.gripQuickMenuTarget != null) {
            _uiState.update { it.copy(gripQuickMenuTarget = null) }
        }
        val armed = state.armedGripStretch
        if (armed != null) {
            pendingGripDragStartDoc = state.document
            _uiState.update {
                it.copy(
                    armedGripStretch = null,
                    session = it.session.copy(draggingGrip = armed.entityId to armed.gripIndex),
                    cursorWorld = armed.worldPos
                )
            }
            return
        }
        if (state.activeTool is ActiveTool.Select) {
            val gripTol = SnapEngine.computeTouchSnapToleranceWorld(
                snapAperturePx = 24f,
                density = state.canvasDensity,
                zoom = state.viewport.zoom,
                isTouchInput = true,
                touchScale = 1.1f
            )
            // Check if dragging an object grip on any selected entity
            for (entity in state.selectedEntities) {
                val grips = GeometryOperations.gripsOf(entity)
                grips.forEachIndexed { idx, g ->
                    if (g.distanceTo(raw) <= gripTol) {
                        pendingGripDragStartDoc = state.document
                        _uiState.update { it.copy(session = it.session.copy(draggingGrip = entity.id to idx), cursorWorld = g) }
                        return
                    }
                }
            }
            if (!state.customization.touchGestures.oneFingerPanInSelectMode) {
                _uiState.update { it.copy(rectSelectionDrag = raw to raw) }
            }
        } else if (state.activeTool is ActiveTool.ZoomWindow || state.activeTool is ActiveTool.RectSelect) {
            _uiState.update { it.copy(rectSelectionDrag = raw to raw) }
        } else if (isTouchPointPlacementTool(state.activeTool)) {
            val res = computeTouchSnapResolution(raw, state.copy(snapCycleIndex = 0), isTouchInput = true)
            _uiState.update {
                it.copy(
                    isTouchSnapSliding = true,
                    snapCycleIndex = 0,
                    cursorWorld = res.snap.point,
                    snapResult = res.snap,
                    snapCandidates = res.candidates
                )
            }
        }
    }

    fun onSingleFingerDrag(screenPos: Offset, delta: Offset) {
        val state = _uiState.value
        if (state.activeTool is ActiveTool.Pan) {
            _uiState.update { it.copy(viewport = it.viewport.panByScreenDelta(delta * state.customization.touchGestures.panSensitivity)) }
            return
        }
        val raw = state.viewport.screenToWorld(screenPos)
        val dragging = state.session.draggingGrip
        if (dragging != null) {
            val res = computeTouchSnapResolution(raw, state, isTouchInput = true)
            val snap = res.snap
            val updated = state.document.entities.map { e ->
                if (e.id == dragging.first) GeometryOperations.moveGrip(e, dragging.second, snap.point) else e
            }
            val synced = GeometryOperations.updateAssociativeDimensions(updated)
            _uiState.update {
                it.copy(
                    document = it.document.copy(entities = synced, isDirty = true),
                    cursorWorld = snap.point,
                    snapResult = snap,
                    snapCandidates = res.candidates
                )
            }
            return
        }
        if (state.activeTool is ActiveTool.Select && state.customization.touchGestures.oneFingerPanInSelectMode) {
            _uiState.update { it.copy(viewport = it.viewport.panByScreenDelta(delta * state.customization.touchGestures.panSensitivity)) }
            return
        }
        val rect = state.rectSelectionDrag
        if (rect != null) {
            _uiState.update { it.copy(rectSelectionDrag = rect.first to raw, cursorWorld = raw) }
        } else {
            val res = computeTouchSnapResolution(raw, state, isTouchInput = true)
            _uiState.update {
                it.copy(
                    cursorWorld = res.snap.point,
                    snapResult = res.snap,
                    snapCandidates = res.candidates,
                    isTouchSnapSliding = isTouchPointPlacementTool(state.activeTool) || state.isTouchSnapSliding
                )
            }
        }
    }

    fun onSingleFingerDragEnd(cancelled: Boolean = false) {
        val state = _uiState.value
        if (state.session.draggingGrip != null) {
            val startDoc = pendingGripDragStartDoc
            pendingGripDragStartDoc = null
            if (startDoc != null && startDoc.entities != state.document.entities) {
                undoRedoManager.record(startDoc, "Grip Edit")
                appendHistory("Grip edited")
            }
            _uiState.update {
                it.withUndoState().copy(
                    session = it.session.copy(draggingGrip = null),
                    isTouchSnapSliding = false,
                    commandPrompt = "Grip edited"
                )
            }
            scheduleSpatialIndexRebuild(state.document)
            return
        }
        if (state.isTouchSnapSliding && isTouchPointPlacementTool(state.activeTool)) {
            _uiState.update { it.copy(isTouchSnapSliding = false) }
            if (cancelled) {
                _uiState.update { it.copy(commandPrompt = "Touch placement cancelled") }
                return
            }
            val finalSnap = state.lockedSnap ?: state.snapResult ?: state.cursorWorld?.let { SnapResult(it) }
            if (finalSnap != null) {
                commitSnappedToolPoint(finalSnap, state)
            }
            return
        }
        val rect = state.rectSelectionDrag ?: return
        if (state.activeTool is ActiveTool.ZoomWindow) {
            val (a, b) = rect
            val bounds = com.example.cad.model.Bounds2D(
                kotlin.math.min(a.x, b.x), kotlin.math.min(a.y, b.y),
                kotlin.math.max(a.x, b.x), kotlin.math.max(a.y, b.y)
            )
            _uiState.update {
                it.copy(
                    viewport = if (bounds.width > 0.5 && bounds.height > 0.5) it.viewport.zoomToBounds(bounds, 0.92) else it.viewport,
                    rectSelectionDrag = null,
                    activeTool = ActiveTool.Select,
                    commandPrompt = "Zoomed to window"
                )
            }
            return
        }
        val visibleLayers = state.document.layers.filter { it.isOn && !it.isFrozen }.map { it.name }.toSet()
        val ids = GeometryEngine.selectByRect(rect.first, rect.second, state.document.entities, state.document.blocks, visibleLayers, state.spatialIndex)
        val updated = state.document.entities.map { e ->
            if (e.id in ids) e.copyCommon(isSelected = true) else e
        }
        val nextDoc = state.document.copy(entities = updated)
        val modeName = if (rect.second.x >= rect.first.x) "Window" else "Crossing"
        _uiState.update {
            it.copy(
                document = nextDoc,
                rectSelectionDrag = null,
                activeTool = ActiveTool.Select,
                commandPrompt = "$modeName select: ${ids.size} entity(ies) added"
            )
        }
        scheduleSpatialIndexRebuild(nextDoc)
    }

    fun selectTool(tool: ActiveTool) {
        if (tool is ActiveTool.Draw && tool.tool == DrawTool.BLOCK) {
            _uiState.update { it.copy(pendingOpenDialog = "BLOCKS") }
            return
        }
        if (tool is ActiveTool.Draw && tool.tool == DrawTool.INSERT) {
            val state = _uiState.value
            val blocks = state.document.blocks
            if (blocks.isEmpty()) {
                _uiState.update { it.copy(pendingOpenDialog = "BLOCKS", commandPrompt = "No blocks defined yet — create a block first") }
                return
            }
            val chosen = state.toolConfig.insertBlockName.takeIf { it in blocks } ?: blocks.keys.first()
            _uiState.update {
                it.copy(
                    toolConfig = it.toolConfig.copy(insertBlockName = chosen),
                    pendingInsertBlockName = chosen,
                    pendingOpenDialog = "INSERT_BLOCK",
                    activeTool = tool,
                    session = ToolSession(),
                    commandPrompt = "INSERT '$chosen': Tap canvas or configure insertion"
                )
            }
            return
        }
        if (tool is ActiveTool.Modify && tool.tool.isImmediateAction) {
            executeImmediateModify(tool.tool)
            return
        }
        val remembered = when (tool) {
            is ActiveTool.Draw -> tool.tool.commandName
            is ActiveTool.Modify -> tool.tool.commandName
            is ActiveTool.Dimension -> tool.type.commandName
            is ActiveTool.Dimensioning -> "DIM"
            is ActiveTool.Measure -> tool.tool.commandName
            else -> null
        }
        _uiState.update {
            it.copy(
                activeTool = tool,
                session = ToolSession(),
                rectSelectionDrag = null,
                lockedSnap = null,
                snapCandidates = emptyList(),
                snapCycleIndex = 0,
                isTouchSnapSliding = false,
                gripQuickMenuTarget = null,
                armedGripStretch = null,
                showDynamicInputEditor = false,
                lastCommandInput = remembered ?: it.lastCommandInput,
                commandPrompt = "${tool.displayName}: Tap or slide finger to snap"
            )
        }
    }

    fun submitCommandInput(raw: String) {
        val steps = CommandProcessor.expandMacroSteps(raw, _uiState.value.customization)
        if (raw.trim().isNotEmpty()) {
            appendHistory("> $raw", isCommand = true)
        }
        for (step in steps) {
            executeSingleCommandStep(step)
        }
    }

    private fun executeSingleCommandStep(raw: String) {
        val state = _uiState.value
        val parsed = CommandProcessor.parse(raw, state.session.collectedPoints.lastOrNull())

        when (parsed) {
            is ParsedCliInput.SwitchTool -> {
                selectTool(parsed.tool)
                appendHistory(parsed.promptMessage)
            }
            is ParsedCliInput.PointCoordinate -> {
                if (state.activeTool is ActiveTool.Select) {
                    _uiState.update { it.copy(cursorWorld = parsed.point, commandPrompt = "Cursor moved to (${parsed.point.x}, ${parsed.point.y})") }
                } else {
                    commitSnappedToolPoint(SnapResult(parsed.point), state)
                }
            }
            is ParsedCliInput.ScalarValue -> handleScalarInput(parsed.value)
            is ParsedCliInput.ConfirmFinish -> finishActiveTool(closeShape = false)
            is ParsedCliInput.ClosePolyline -> finishActiveTool(closeShape = true)
            is ParsedCliInput.CancelTool -> {
                _uiState.update { it.copy(activeTool = ActiveTool.Select, session = ToolSession(), rectSelectionDrag = null, commandPrompt = "Cancelled") }
            }
            is ParsedCliInput.ZoomCommand -> when (parsed.mode) {
                "EXTENTS" -> zoomExtents()
                "PREVIOUS" -> zoomPrevious()
                "ALL" -> zoomAll()
            }
            is ParsedCliInput.ToggleFlag -> when (parsed.flag) {
                "ORTHO" -> toggleOrtho()
                "GRID" -> toggleGrid()
                "OSNAP" -> toggleOsnap()
                "POLAR" -> togglePolar()
                "OTRACK" -> toggleOtrack()
                "LWT" -> toggleLineweight()
            }
            is ParsedCliInput.SelectAll -> selectAll()
            is ParsedCliInput.DeselectAll -> deselectAll()
            is ParsedCliInput.SaveDrawing -> saveDrawing()
            is ParsedCliInput.OpenLayers -> _uiState.update { it.copy(activePanelTab = WorkspacePanelTab.LAYERS) }
            is ParsedCliInput.OpenDialog -> when (parsed.kind) {
                "PREVIEW" -> setPlotPreview(true)
                "FULLSCREEN" -> toggleFullScreen()
                "PROPERTIES" -> _uiState.update { it.copy(activePanelTab = WorkspacePanelTab.PROPERTIES) }
                "BLOCKS" -> _uiState.update { it.copy(activePanelTab = WorkspacePanelTab.BLOCKS, pendingOpenDialog = "BLOCKS") }
                "CUT_CLIP" -> cutSelection()
                "COPY_CLIP" -> copySelection()
                "PASTE_CLIP" -> pasteSelection()
                "COMPUTER_MODE_ON" -> setWorkspaceViewMode(com.example.data.WorkspaceViewMode.DESKTOP)
                "TABLET_MODE_ON" -> setWorkspaceViewMode(com.example.data.WorkspaceViewMode.TABLET)
                "COMPUTER_MODE_OFF" -> setWorkspaceViewMode(com.example.data.WorkspaceViewMode.MOBILE)
                else -> _uiState.update { it.copy(pendingOpenDialog = parsed.kind) }
            }
            is ParsedCliInput.UndoCommand -> undo(parsed.steps)
            is ParsedCliInput.RedoCommand -> redo(parsed.steps)
            is ParsedCliInput.Help -> appendHistory("Commands: LINE(L), PLINE(PL), MLINE(ML), REC, CIRCLE(C), ARC(A), ELLIPSE, SPLINE, HATCH(H), BOUNDARY(BO), BLOCK(B), INSERT(I), TEXT(T), MTEXT(MT), MOVE(M), COPY(CO), ROTATE(RO), MIRROR(MI), OFFSET(O), TRIM(TR), EXTEND(EX), FILLET(F), CHAMFER(CHA), SCALE(SC), ARRAY(AR), ALIGN(AL), LENGTHEN(LEN), DLI, DAL, DAN, DRA, DDI, DOR, UNDO(U), REDO, STYLE(ST), DIMSTYLE(DST), UNITS(UN), DSETTINGS(DS), LAYERS, CUI, PRE, FS, CUTCLIP, COPYCLIP, PASTECLIP, ZE, PAN, SAVE.")
            is ParsedCliInput.Unknown -> appendHistory("Unknown command '${parsed.raw}'. Type HELP for list.", isError = true)
        }
    }

    fun finishActiveTool(closeShape: Boolean = false) {
        val state = _uiState.value
        val doc = state.document
        val pts = state.session.collectedPoints
        when (val active = state.activeTool) {
            is ActiveTool.Draw -> when (active.tool) {
                DrawTool.POLYLINE -> if (pts.size >= 2) {
                    val closed = closeShape && pts.size >= 3
                    pushUndoSnapshot(doc, if (closed) "Close Polyline" else "Finish Polyline")
                    val poly = CadPolyline(layerName = doc.currentLayerName, points = pts, isClosed = closed)
                    _uiState.update { it.copy(activeTool = ActiveTool.Select, session = ToolSession()) }
                    commitDocChange(
                        doc.copy(entities = doc.entities + poly, isDirty = true),
                        if (closed) "Closed Polyline created (${pts.size} vertices)" else "Polyline created (${pts.size} vertices)"
                    )
                    return
                }
                DrawTool.MULTILINE -> if (pts.size >= 2) {
                    val closed = closeShape && pts.size >= 3
                    pushUndoSnapshot(doc, if (closed) "Close Multiline" else "Finish Multiline")
                    val ml = CadMultiline(
                        layerName = doc.currentLayerName,
                        points = pts,
                        width = state.toolConfig.multilineWidth,
                        isClosed = closed
                    )
                    _uiState.update { it.copy(activeTool = ActiveTool.Select, session = ToolSession()) }
                    commitDocChange(
                        doc.copy(entities = doc.entities + ml, isDirty = true),
                        "Multiline created (${pts.size} vertices, W=${state.toolConfig.multilineWidth})"
                    )
                    return
                }
                DrawTool.HATCH -> if (pts.size >= 3) {
                    pushUndoSnapshot(doc, "Finish Hatch")
                    val hatch = CadHatch(
                        layerName = doc.currentLayerName,
                        boundary = pts,
                        patternName = if (state.toolConfig.hatchSolidFill) "SOLID" else state.toolConfig.hatchPatternName,
                        scale = state.toolConfig.hatchScale,
                        angleDeg = state.toolConfig.hatchAngleDeg,
                        solidFill = state.toolConfig.hatchSolidFill
                    )
                    _uiState.update { it.copy(activeTool = ActiveTool.Select, session = ToolSession()) }
                    commitDocChange(
                        doc.copy(entities = doc.entities + hatch, isDirty = true),
                        "Created ${hatch.patternName} Hatch (${pts.size} boundary pts)"
                    )
                    return
                }
                DrawTool.SPLINE -> if (pts.size >= 3) {
                    pushUndoSnapshot(doc, "Finish Spline")
                    val spline = CadSpline(layerName = doc.currentLayerName, controlPoints = pts)
                    _uiState.update { it.copy(activeTool = ActiveTool.Select, session = ToolSession()) }
                    commitDocChange(
                        doc.copy(entities = doc.entities + spline, isDirty = true),
                        "Spline created (${pts.size} control points)"
                    )
                    return
                }
                else -> Unit
            }
            is ActiveTool.Modify -> if (active.tool == ModifyTool.ALIGN && pts.size >= 2 && doc.entities.any { it.isSelected }) {
                val locked = doc.layers.filter { it.isLocked }.map { it.name }.toSet()
                pushUndoSnapshot(doc, "Align 1-Point Pair")
                val delta = pts[1] - pts[0]
                val updated = GeometryOperations.updateAssociativeDimensions(
                    doc.entities.map { e ->
                        if (e.isSelected && e.layerName !in locked) GeometryOperations.translate(e, delta, newId = false) else e
                    }
                )
                _uiState.update { it.copy(activeTool = ActiveTool.Select, session = ToolSession()) }
                commitDocChange(doc.copy(entities = updated, isDirty = true), "Aligned selected entity(ies)")
                return
            }
            is ActiveTool.Dimensioning -> if (pts.size >= 2) {
                val dim = CadDimensioningEngine.buildDimensionEntity(
                    p1 = pts[0],
                    p2 = pts[1],
                    placementPt = null,
                    doc = doc,
                    preferredType = DimensionType.ALIGNED,
                    sourceEntityId = state.session.targetEntityIds.firstOrNull()
                )
                val m = CadDimensioningEngine.measureSegment(
                    p1 = pts[0],
                    p2 = pts[1],
                    doc = doc,
                    sourceEntityId = state.session.targetEntityIds.firstOrNull(),
                    isFromLineEntity = state.session.targetEntityIds.isNotEmpty()
                )
                pushUndoSnapshot(doc, "Dimension (${m.formattedLength})")
                _uiState.update {
                    it.copy(
                        activeTool = ActiveTool.Select,
                        session = ToolSession(lastBaselineOrigin = pts[0], lastContinueEnd = pts[1]),
                        measurement = CadDimensioningEngine.toReadout(m, extraHint = "Placed: ${m.formattedLength}")
                    )
                }
                commitDocChange(
                    doc.copy(entities = doc.entities + dim, isDirty = true),
                    "Placed dimension (${m.formattedLength})"
                )
                return
            }
            is ActiveTool.Dimension -> if (pts.size >= 2 && (active.type == DimensionType.LINEAR || active.type == DimensionType.ALIGNED)) {
                val dim = CadDimensioningEngine.buildDimensionEntity(
                    p1 = pts[0],
                    p2 = pts[1],
                    placementPt = null,
                    doc = doc,
                    preferredType = active.type,
                    sourceEntityId = state.session.targetEntityIds.firstOrNull()
                )
                val m = CadDimensioningEngine.measureSegment(
                    p1 = pts[0],
                    p2 = pts[1],
                    doc = doc,
                    sourceEntityId = state.session.targetEntityIds.firstOrNull(),
                    isFromLineEntity = state.session.targetEntityIds.isNotEmpty()
                )
                pushUndoSnapshot(doc, "${active.type.commandName} (${m.formattedLength})")
                _uiState.update {
                    it.copy(
                        activeTool = ActiveTool.Select,
                        session = ToolSession(lastBaselineOrigin = pts[0], lastContinueEnd = pts[1]),
                        measurement = CadDimensioningEngine.toReadout(m, extraHint = "Placed: ${m.formattedLength}")
                    )
                }
                commitDocChange(
                    doc.copy(entities = doc.entities + dim, isDirty = true),
                    "Placed ${active.type.commandName} (${m.formattedLength})"
                )
                return
            }
            else -> Unit
        }
        _uiState.update {
            it.copy(
                activeTool = ActiveTool.Select,
                session = ToolSession(),
                rectSelectionDrag = null,
                commandPrompt = "Ready"
            )
        }
    }

    fun dimensionSelectedLines() {
        val state = _uiState.value
        val doc = state.document
        val selectedLines = doc.entities.filterIsInstance<CadLine>().filter { it.isSelected }
        if (selectedLines.isEmpty()) {
            _uiState.update {
                it.copy(
                    activeTool = ActiveTool.Dimensioning,
                    session = ToolSession(),
                    commandPrompt = "DIM: Tap any line to measure its length or tap two points"
                )
            }
            return
        }
        pushUndoSnapshot(doc, "Dimension ${selectedLines.size} Line(s)")
        val dims = selectedLines.map { line ->
            CadDimensioningEngine.buildDimensionEntity(
                p1 = line.start,
                p2 = line.end,
                placementPt = null,
                doc = doc,
                preferredType = DimensionType.ALIGNED,
                sourceEntityId = line.id
            )
        }
        val firstM = CadDimensioningEngine.measureLineLength(selectedLines.first(), doc)
        val readout = if (selectedLines.size == 1) {
            CadDimensioningEngine.toReadout(firstM, titleOverride = "Line Length", extraHint = "Associative dimension added")
        } else {
            val totalLen = selectedLines.sumOf { CadDimensioningEngine.measureLineLength(it, doc).length }
            val totalFmt = com.example.cad.geometry.CadFormatter.formatLength(
                totalLen,
                doc.units,
                doc.unitFormat,
                doc.dimensionStyle.decimalPrecision.coerceIn(0, 6)
            )
            MeasurementReadout("Selected Lines (${selectedLines.size})", totalFmt, "First line: ${firstM.formattedLength}")
        }
        _uiState.update { it.copy(measurement = readout) }
        commitDocChange(
            doc.copy(entities = doc.entities + dims, isDirty = true),
            "Dimensioned ${dims.size} selected line(s)"
        )
    }

    private fun executeImmediateModify(tool: ModifyTool) {
        val state = _uiState.value
        val doc = state.document
        val lockedLayers = doc.layers.filter { it.isLocked }.map { it.name }.toSet()
        val selected = doc.entities.filter { it.isSelected && it.layerName !in lockedLayers }

        when (tool) {
            ModifyTool.UNDO -> undo()
            ModifyTool.REDO -> redo()
            ModifyTool.ERASE, ModifyTool.DELETE -> {
                if (selected.isEmpty()) {
                    _uiState.update { it.copy(activeTool = ActiveTool.Modify(tool), commandPrompt = "${tool.commandName}: Select entity to erase") }
                    return
                }
                pushUndoSnapshot(doc, "Erase ${selected.size} object(s)")
                val eraseIds = selected.map { it.id }.toSet()
                val remaining = doc.entities.filterNot { it.id in eraseIds }
                _uiState.update { it.copy(activeTool = ActiveTool.Select, session = ToolSession()) }
                commitDocChange(doc.copy(entities = remaining, isDirty = true), "Erased ${eraseIds.size} object(s)")
            }
            ModifyTool.EXPLODE -> {
                if (selected.isEmpty()) {
                    appendHistory("EXPLODE: Select objects first.", isError = true)
                    return
                }
                pushUndoSnapshot(doc, "Explode ${selected.size} object(s)")
                val out = mutableListOf<CadEntity>()
                var changed = false
                for (e in doc.entities) {
                    if (e.isSelected && e.layerName !in lockedLayers) {
                        val parts = GeometryOperations.explode(e, doc.blocks)
                        if (parts.isNotEmpty()) {
                            out.addAll(parts)
                            changed = true
                        } else {
                            out.add(e)
                        }
                    } else {
                        out.add(e)
                    }
                }
                if (changed) {
                    commitDocChange(doc.copy(entities = out, isDirty = true), "Exploded selected entities")
                } else {
                    appendHistory("EXPLODE: Selected objects cannot be exploded further.")
                }
            }
            ModifyTool.JOIN -> {
                if (selected.size < 2) {
                    appendHistory("JOIN: Select at least 2 touching segments.", isError = true)
                    return
                }
                val joined = GeometryOperations.joinEntities(selected)
                if (joined == null) {
                    appendHistory("JOIN: Selected entities do not form a continuous polyline.", isError = true)
                    return
                }
                pushUndoSnapshot(doc, "Join ${selected.size} entities")
                val joinIds = selected.map { it.id }.toSet()
                val nextEntities = doc.entities.filterNot { it.id in joinIds } + joined
                commitDocChange(doc.copy(entities = nextEntities, isDirty = true), "Joined ${selected.size} objects into polyline")
            }
            else -> Unit
        }
    }

    fun updateCustomization(config: WorkspaceCustomizationConfig) {
        _uiState.update { it.copy(customization = config) }
        viewModelScope.launch {
            prefsRepo.updateCustomization(config)
        }
    }

    fun resetCustomizationToDefaults() {
        updateCustomization(WorkspaceCustomizationConfig())
        _uiState.update { it.copy(statusBannerMessage = "Workspace tools, shortcuts & gestures reset to defaults") }
    }

    fun executeToolByTrigger(triggerOrMacro: String) {
        submitCommandInput(triggerOrMacro)
    }

    fun repeatLastCommand() {
        val last = _uiState.value.lastCommandInput.ifBlank { "LINE" }
        submitCommandInput(last)
    }

    fun dismissCanvasContextMenu() {
        _uiState.update { it.copy(showCanvasContextMenu = false) }
    }

    fun dismissGripQuickMenu() {
        _uiState.update { it.copy(gripQuickMenuTarget = null) }
    }

    fun startArmedGripStretch(entityId: String, gripIndex: Int) {
        val state = _uiState.value
        val ent = state.document.entities.firstOrNull { it.id == entityId } ?: return
        val gPos = GeometryOperations.gripsOf(ent).getOrNull(gripIndex) ?: return
        val target = GripQuickMenuTarget(entityId, gripIndex, gPos, ent.layerName)
        _uiState.update {
            it.copy(
                gripQuickMenuTarget = null,
                armedGripStretch = target,
                cursorWorld = gPos,
                commandPrompt = "GRIP STRETCH: Tap target point, slide finger to snap, or tap Dynamic Input"
            )
        }
    }

    fun triggerGripQuickModify(tool: ModifyTool, anchorPos: Vec2, targetEntityId: String) {
        val state = _uiState.value
        val doc = state.document
        val ensuredEntities = if (doc.entities.any { it.id == targetEntityId && it.isSelected }) {
            doc.entities
        } else {
            doc.entities.map { it.copyCommon(isSelected = it.id == targetEntityId) }
        }
        val ensuredDoc = doc.copy(entities = ensuredEntities)
        if (tool == ModifyTool.ERASE || tool == ModifyTool.DELETE) {
            val lockedLayers = ensuredDoc.layers.filter { it.isLocked }.map { it.name }.toSet()
            val toErase = ensuredDoc.entities.filter { it.isSelected && it.layerName !in lockedLayers }
            if (toErase.isEmpty()) {
                _uiState.update { it.copy(gripQuickMenuTarget = null, commandPrompt = "Layer locked — cannot erase") }
                return
            }
            pushUndoSnapshot(doc, "Erase ${toErase.size} object(s)")
            val eraseIds = toErase.map { it.id }.toSet()
            val remaining = ensuredDoc.entities.filterNot { it.id in eraseIds }
            _uiState.update {
                it.copy(
                    gripQuickMenuTarget = null,
                    armedGripStretch = null,
                    activeTool = ActiveTool.Select,
                    session = ToolSession()
                )
            }
            commitDocChange(ensuredDoc.copy(entities = remaining, isDirty = true), "Erased ${eraseIds.size} object(s)")
            return
        }

        _uiState.update {
            it.copy(
                document = ensuredDoc,
                activeTool = ActiveTool.Modify(tool),
                session = ToolSession(collectedPoints = listOf(anchorPos)),
                gripQuickMenuTarget = null,
                armedGripStretch = null,
                showDynamicInputEditor = false,
                lockedSnap = null,
                cursorWorld = anchorPos,
                commandPrompt = "${tool.commandName}: Base anchored at grip — Tap destination or tap Dynamic Input"
            )
        }
        scheduleSpatialIndexRebuild(ensuredDoc)
    }

    fun openDynamicInputEditor() {
        _uiState.update {
            it.copy(
                showDynamicInputEditor = true,
                gripQuickMenuTarget = null
            )
        }
    }

    fun dismissDynamicInputEditor() {
        _uiState.update { it.copy(showDynamicInputEditor = false) }
    }

    fun submitDynamicInput(
        distance: Double? = null,
        angleDeg: Double? = null,
        dx: Double? = null,
        dy: Double? = null
    ) {
        val state = _uiState.value
        _uiState.update { it.copy(showDynamicInputEditor = false) }

        val anchor = state.activeDynamicAnchor ?: state.cursorWorld ?: Vec2.ZERO
        val cur = state.lockedSnap?.point ?: state.snapResult?.point ?: state.cursorWorld ?: anchor

        if (state.armedGripStretch != null) {
            val targetPt = if (dx != null || dy != null) {
                anchor + Vec2(dx ?: 0.0, dy ?: 0.0)
            } else {
                val dist = distance ?: anchor.distanceTo(cur)
                val ang = angleDeg ?: (cur - anchor).angleDeg()
                Vec2.fromPolar(anchor, dist, ang)
            }
            commitArmedGripStretch(targetPt)
            return
        }

        if (state.activeTool is ActiveTool.Modify && state.activeTool.tool == ModifyTool.ROTATE &&
            state.session.collectedPoints.size == 1 && angleDeg != null && dx == null && dy == null
        ) {
            val pivot = state.session.collectedPoints[0]
            val targetPt = Vec2.fromPolar(pivot, 25.0, angleDeg)
            commitSnappedToolPoint(SnapResult(targetPt), state)
            return
        }

        if (state.activeTool is ActiveTool.Modify && state.activeTool.tool == ModifyTool.SCALE &&
            state.session.collectedPoints.size == 1 && distance != null && distance > 0.0 && dx == null && dy == null
        ) {
            val base = state.session.collectedPoints[0]
            val targetPt = base + Vec2(distance * 25.0, 0.0)
            commitSnappedToolPoint(SnapResult(targetPt), state)
            return
        }

        val targetPt = if (dx != null || dy != null) {
            anchor + Vec2(dx ?: 0.0, dy ?: 0.0)
        } else {
            val dist = (distance ?: anchor.distanceTo(cur)).coerceAtLeast(1e-4)
            val ang = angleDeg ?: (cur - anchor).angleDeg()
            Vec2.fromPolar(anchor, dist, ang)
        }
        commitSnappedToolPoint(SnapResult(targetPt), state)
    }

    fun handleDoubleTap() {
        when (_uiState.value.customization.touchGestures.doubleTapAction) {
            TouchDoubleTapAction.ZOOM_EXTENTS -> zoomExtents()
            TouchDoubleTapAction.FINISH_TOOL -> finishActiveTool(closeShape = false)
            TouchDoubleTapAction.REPEAT_LAST_CMD -> repeatLastCommand()
            TouchDoubleTapAction.TOGGLE_PAN -> {
                val next = if (_uiState.value.activeTool is ActiveTool.Pan) ActiveTool.Select else ActiveTool.Pan
                selectTool(next)
            }
            TouchDoubleTapAction.OPEN_PROPERTIES -> _uiState.update { it.copy(activePanelTab = WorkspacePanelTab.PROPERTIES) }
            TouchDoubleTapAction.NONE -> Unit
        }
    }

    fun handleLongPress(screenPos: Offset? = null) {
        val state = _uiState.value
        if (screenPos != null && state.activeTool is ActiveTool.Select) {
            val raw = state.viewport.screenToWorld(screenPos)
            val hitGrip = findHitGrip(raw, state)
            if (hitGrip != null) {
                _uiState.update {
                    it.copy(
                        gripQuickMenuTarget = hitGrip,
                        showCanvasContextMenu = false,
                        showDynamicInputEditor = false,
                        cursorWorld = hitGrip.worldPos,
                        commandPrompt = "Grip Quick Menu — Stretch, Move, Copy, Rotate, Scale or Erase"
                    )
                }
                return
            }
        }
        when (state.customization.touchGestures.longPressAction) {
            TouchLongPressAction.CONTEXT_MENU -> _uiState.update { it.copy(showCanvasContextMenu = true) }
            TouchLongPressAction.REPEAT_LAST_CMD -> repeatLastCommand()
            TouchLongPressAction.FINISH_TOOL -> finishActiveTool(closeShape = false)
            TouchLongPressAction.CANCEL_TOOL -> {
                _uiState.update {
                    it.copy(
                        activeTool = ActiveTool.Select,
                        session = ToolSession(),
                        rectSelectionDrag = null,
                        gripQuickMenuTarget = null,
                        armedGripStretch = null,
                        showDynamicInputEditor = false,
                        commandPrompt = "Cancelled"
                    )
                }
            }
            TouchLongPressAction.ZOOM_EXTENTS -> zoomExtents()
            TouchLongPressAction.NONE -> Unit
        }
    }

    fun handleTwoFingerTap() {
        when (_uiState.value.customization.touchGestures.twoFingerTapAction) {
            TwoFingerTapAction.UNDO -> undo()
            TwoFingerTapAction.ZOOM_EXTENTS -> zoomExtents()
            TwoFingerTapAction.TOGGLE_OSNAP -> toggleOsnap()
            TwoFingerTapAction.FINISH_TOOL -> finishActiveTool(closeShape = false)
            TwoFingerTapAction.NONE -> Unit
        }
    }

    fun handleThreeFingerTap() {
        when (_uiState.value.customization.touchGestures.threeFingerTapAction) {
            ThreeFingerTapAction.REDO -> redo()
            ThreeFingerTapAction.FULL_SCREEN -> toggleFullScreen()
            ThreeFingerTapAction.PLOT_PREVIEW -> setPlotPreview(true)
            ThreeFingerTapAction.NONE -> Unit
        }
    }

    fun executeShortcutAction(actionId: String): Boolean {
        when (actionId) {
            "act:UNDO" -> undo()
            "act:REDO" -> redo()
            "act:SAVE" -> saveDrawing()
            "act:SELECT_ALL" -> selectAll()
            "act:DESELECT" -> deselectAll()
            "act:ERASE" -> executeImmediateModify(ModifyTool.ERASE)
            "act:CANCEL" -> {
                if (_uiState.value.showPlotPreview) setPlotPreview(false)
                else if (_uiState.value.isFullScreen) setFullScreen(false)
                else {
                    _uiState.update { it.copy(activeTool = ActiveTool.Select, session = ToolSession(), rectSelectionDrag = null, commandPrompt = "Ready") }
                    deselectAll()
                }
            }
            "act:FINISH" -> finishActiveTool(closeShape = false)
            "act:REPEAT_LAST" -> repeatLastCommand()
            "act:OSNAP" -> toggleOsnap()
            "act:GRID" -> toggleGrid()
            "act:ORTHO" -> toggleOrtho()
            "act:GRIDSNAP" -> toggleGridSnap()
            "act:POLAR" -> togglePolar()
            "act:OTRACK" -> toggleOtrack()
            "act:LWT" -> toggleLineweight()
            "act:CUT_CLIP" -> cutSelection()
            "act:COPY_CLIP" -> copySelection()
            "act:PASTE_CLIP" -> pasteSelection()
            "act:FULLSCREEN" -> toggleFullScreen()
            "act:PLOT_PREVIEW" -> setPlotPreview(true)
            "act:ZOOM_EXTENTS" -> zoomExtents()
            "dlg:LAYERS" -> _uiState.update { it.copy(pendingOpenDialog = "LAYER") }
            "dlg:DSETTINGS" -> _uiState.update { it.copy(pendingOpenDialog = "DSETTINGS") }
            "dlg:TEXTSTYLE" -> _uiState.update { it.copy(pendingOpenDialog = "TEXTSTYLE") }
            "dlg:DIMSTYLE" -> _uiState.update { it.copy(pendingOpenDialog = "DIMSTYLE") }
            "dlg:UNITS" -> _uiState.update { it.copy(pendingOpenDialog = "UNITS") }
            "dlg:CUSTOMIZE" -> _uiState.update { it.copy(pendingOpenDialog = "CUSTOMIZE") }
            "dlg:BLOCKS" -> _uiState.update { it.copy(pendingOpenDialog = "BLOCKS") }
            "dlg:EXPLORER" -> _uiState.update { it.copy(pendingOpenDialog = "EXPLORER") }
            "dlg:DESIGNPROPS" -> _uiState.update { it.copy(pendingOpenDialog = "DESIGNPROPS") }
            else -> {
                if (actionId.startsWith("tool:")) {
                    val trigger = actionId.substringAfterLast(':')
                    submitCommandInput(trigger)
                } else if (actionId.startsWith("macro:")) {
                    val alias = actionId.removePrefix("macro:")
                    submitCommandInput(alias)
                } else {
                    return false
                }
            }
        }
        return true
    }

    private fun handleScalarInput(value: Double) {
        val state = _uiState.value
        val tool = state.activeTool
        val pts = state.session.collectedPoints
        if (tool is ActiveTool.Draw && tool.tool == DrawTool.CIRCLE && pts.size == 1 && value > 0) {
            val pt = Vec2(pts[0].x + value, pts[0].y)
            val outcome = CadToolExecutor.handlePointTap(tool, pt, state.document, state.session, state.toolConfig, 1.0)
            applyToolOutcome(outcome, SnapResult(pt))
            return
        }
        if (tool is ActiveTool.Draw && (tool.tool == DrawTool.LINE || tool.tool == DrawTool.POLYLINE) && pts.isNotEmpty()) {
            val last = pts.last()
            val dir = ((state.cursorWorld ?: Vec2(last.x + 1.0, last.y)) - last).normalized()
            val nextPt = last + dir * value
            val outcome = CadToolExecutor.handlePointTap(tool, nextPt, state.document, state.session, state.toolConfig, 1.0)
            applyToolOutcome(outcome, SnapResult(nextPt))
            return
        }
        if (tool is ActiveTool.Modify) {
            when (tool.tool) {
                ModifyTool.OFFSET -> _uiState.update { it.copy(toolConfig = it.toolConfig.copy(offsetDistance = value), commandPrompt = "OFFSET distance set to $value") }
                ModifyTool.FILLET -> _uiState.update { it.copy(toolConfig = it.toolConfig.copy(filletRadius = value), commandPrompt = "FILLET radius set to $value") }
                ModifyTool.ROTATE -> _uiState.update { it.copy(toolConfig = it.toolConfig.copy(rotateAngleDeg = value), commandPrompt = "ROTATE angle set to $value°") }
                ModifyTool.SCALE -> _uiState.update { it.copy(toolConfig = it.toolConfig.copy(scaleFactor = value), commandPrompt = "SCALE factor set to $value") }
                else -> appendHistory("Value $value acknowledged.")
            }
            return
        }
        appendHistory("Entered value: $value")
    }

    private fun applyToolOutcome(outcome: ToolStepOutcome, snap: SnapResult) {
        val current = _uiState.value
        if (outcome.shouldCommitHistory && outcome.updatedDocument != null) {
            pushUndoSnapshot(current.document, outcome.historyLabel ?: current.activeTool.displayName)
        }
        val updatedDoc = outcome.updatedDocument
        _uiState.update {
            it.withUndoState().copy(
                document = updatedDoc ?: it.document,
                session = outcome.nextSession,
                cursorWorld = snap.point,
                snapResult = snap,
                lockedSnap = null,
                snapCycleIndex = 0,
                isTouchSnapSliding = false,
                measurement = outcome.measurement ?: it.measurement,
                commandPrompt = outcome.promptMessage,
                activeTool = if (outcome.resetToSelect) ActiveTool.Select else it.activeTool
            )
        }
        if (updatedDoc != null) {
            scheduleSpatialIndexRebuild(updatedDoc)
        }
        appendHistory(outcome.promptMessage)
    }

    private fun pushUndoSnapshot(doc: CadDocument, actionLabel: String = "CAD Edit") {
        undoRedoManager.record(doc, actionLabel)
    }

    private fun commitDocChange(newDoc: CadDocument, message: String) {
        _uiState.update {
            it.withUndoState().copy(
                document = newDoc,
                commandPrompt = message
            )
        }
        scheduleSpatialIndexRebuild(newDoc)
        appendHistory(message)
    }

    private fun CadWorkspaceUiState.withUndoState(): CadWorkspaceUiState = copy(
        canUndo = undoRedoManager.canUndo,
        canRedo = undoRedoManager.canRedo,
        undoCount = undoRedoManager.undoCount,
        redoCount = undoRedoManager.redoCount,
        undoDescription = undoRedoManager.nextUndoLabel,
        redoDescription = undoRedoManager.nextRedoLabel,
        undoHistoryLabels = undoRedoManager.undoHistoryLabels(),
        redoHistoryLabels = undoRedoManager.redoHistoryLabels()
    )

    fun undo() = undo(1)

    fun undo(steps: Int) {
        val current = _uiState.value
        // Support undoing the last picked vertex on buffered multi-point Draw tools (like PLINE/SPLINE)
        val activeTool = current.activeTool
        if (steps == 1 &&
            current.session.collectedPoints.isNotEmpty() &&
            activeTool is ActiveTool.Draw &&
            activeTool.tool in setOf(DrawTool.POLYLINE, DrawTool.SPLINE, DrawTool.MULTILINE, DrawTool.HATCH)
        ) {
            val remaining = current.session.collectedPoints.dropLast(1)
            val msg = "Removed last vertex (${remaining.size} point(s) active)"
            _uiState.update {
                it.copy(
                    session = it.session.copy(collectedPoints = remaining),
                    commandPrompt = msg
                )
            }
            appendHistory(msg)
            return
        }

        val step = undoRedoManager.undoSteps(current.document, steps) ?: return
        val labelMsg = if (steps > 1) "Undid $steps steps (to ${step.actionLabel})" else "Undid: ${step.actionLabel}"
        _uiState.update {
            it.withUndoState().copy(
                document = step.document,
                session = ToolSession(),
                commandPrompt = labelMsg
            )
        }
        scheduleSpatialIndexRebuild(step.document)
        appendHistory(labelMsg)
    }

    fun redo() = redo(1)

    fun redo(steps: Int) {
        val current = _uiState.value
        val step = undoRedoManager.redoSteps(current.document, steps) ?: return
        val labelMsg = if (steps > 1) "Redid $steps steps (${step.actionLabel})" else "Redid: ${step.actionLabel}"
        _uiState.update {
            it.withUndoState().copy(
                document = step.document,
                session = ToolSession(),
                commandPrompt = labelMsg
            )
        }
        scheduleSpatialIndexRebuild(step.document)
        appendHistory(labelMsg)
    }

    fun selectAll() {
        val state = _uiState.value
        val visible = state.document.layers.filter { it.isOn && !it.isFrozen }.map { it.name }.toSet()
        val updated = state.document.entities.map { if (it.layerName in visible) it.copyCommon(isSelected = true) else it }
        val nextDoc = state.document.copy(entities = updated)
        _uiState.update {
            it.copy(document = nextDoc, commandPrompt = "Selected ${updated.count { e -> e.isSelected }} objects")
        }
        scheduleSpatialIndexRebuild(nextDoc)
    }

    fun deselectAll() {
        val state = _uiState.value
        val updated = state.document.entities.map { it.copyCommon(isSelected = false) }
        val nextDoc = state.document.copy(entities = updated)
        _uiState.update {
            it.copy(document = nextDoc, commandPrompt = "Selection cleared")
        }
        scheduleSpatialIndexRebuild(nextDoc)
    }

    fun setActivePanelTab(tab: WorkspacePanelTab?) {
        _uiState.update { it.copy(activePanelTab = if (it.activePanelTab == tab) null else tab) }
    }

    fun toggleCommandBarExpanded() {
        _uiState.update { it.copy(commandBarExpanded = !it.commandBarExpanded) }
    }

    fun consumePendingDialog() = _uiState.update { it.copy(pendingOpenDialog = null) }
    fun toggleFullScreen() = _uiState.update { it.copy(isFullScreen = !it.isFullScreen) }
    fun setFullScreen(enabled: Boolean) = _uiState.update { it.copy(isFullScreen = enabled) }
    fun setPlotPreview(enabled: Boolean) = _uiState.update { it.copy(showPlotPreview = enabled) }

    fun toggleGrid() = _uiState.update { it.copy(snapSettings = it.snapSettings.copy(gridVisible = !it.snapSettings.gridVisible)) }
    fun toggleGridSnap() = _uiState.update { it.copy(snapSettings = it.snapSettings.copy(gridSnapEnabled = !it.snapSettings.gridSnapEnabled)) }
    fun toggleOrtho() = _uiState.update { it.copy(snapSettings = it.snapSettings.copy(orthoMode = !it.snapSettings.orthoMode)) }
    fun togglePolar() = _uiState.update { it.copy(snapSettings = it.snapSettings.copy(polarTracking = !it.snapSettings.polarTracking)) }
    fun toggleOsnap() = _uiState.update { it.copy(snapSettings = it.snapSettings.copy(osnapEnabled = !it.snapSettings.osnapEnabled)) }
    fun toggleOtrack() = _uiState.update { it.copy(snapSettings = it.snapSettings.copy(osnapTrackingEnabled = !it.snapSettings.osnapTrackingEnabled)) }
    fun toggleLineweight() = _uiState.update { it.copy(snapSettings = it.snapSettings.copy(showLineweights = !it.snapSettings.showLineweights)) }
    fun toggleDynamicInput() = _uiState.update { it.copy(snapSettings = it.snapSettings.copy(dynamicInput = !it.snapSettings.dynamicInput)) }
    fun toggleOsnapMode(mode: OsnapType) = _uiState.update { state ->
        val cur = state.snapSettings.enabledOsnaps
        val next = if (mode in cur) cur - mode else cur + mode
        state.copy(snapSettings = state.snapSettings.copy(enabledOsnaps = next))
    }

    fun copySelection() {
        val selected = _uiState.value.selectedEntities
        if (selected.isEmpty()) {
            _uiState.update { it.copy(commandPrompt = "COPYCLIP: Select objects first") }
            return
        }
        val cloned = selected.map { it.copyCommon(isSelected = false) }
        _uiState.update {
            it.copy(
                clipboardEntities = cloned,
                commandPrompt = "Copied ${cloned.size} object(s) to clipboard"
            )
        }
        appendHistory("COPYCLIP: ${cloned.size} object(s) copied")
    }

    fun cutSelection() {
        val state = _uiState.value
        val doc = state.document
        val locked = doc.layers.filter { it.isLocked }.map { it.name }.toSet()
        val selected = state.selectedEntities.filter { it.layerName !in locked }
        if (selected.isEmpty()) {
            _uiState.update { it.copy(commandPrompt = "CUTCLIP: Select unlocked objects first") }
            return
        }
        val cloned = selected.map { it.copyCommon(isSelected = false) }
        val ids = selected.map { it.id }.toSet()
        pushUndoSnapshot(doc, "Cut ${selected.size} object(s)")
        _uiState.update { it.copy(clipboardEntities = cloned) }
        commitDocChange(doc.copy(entities = doc.entities.filterNot { it.id in ids }, isDirty = true), "Cut ${cloned.size} object(s)")
    }

    fun pasteSelection(offset: Vec2 = Vec2(10.0, 10.0)) {
        val state = _uiState.value
        if (state.clipboardEntities.isEmpty()) {
            _uiState.update { it.copy(commandPrompt = "PASTECLIP: Clipboard is empty") }
            return
        }
        val doc = state.document
        pushUndoSnapshot(doc, "Paste ${state.clipboardEntities.size} object(s)")
        val pasted = state.clipboardEntities.map {
            GeometryOperations.translate(it, offset, newId = true).copyCommon(isSelected = true)
        }
        val cleared = doc.entities.map { if (it.isSelected) it.copyCommon(isSelected = false) else it }
        commitDocChange(
            doc.copy(entities = cleared + pasted, isDirty = true),
            "Pasted ${pasted.size} object(s)"
        )
    }

    fun createBlockDefinition(name: String, basePoint: Vec2? = null): Boolean {
        val clean = name.trim()
        if (clean.isEmpty()) return false
        val state = _uiState.value
        val doc = state.document
        val selected = doc.entities.filter { it.isSelected }
        if (selected.isEmpty()) {
            _uiState.update { it.copy(commandPrompt = "BLOCK: Select at least one entity first") }
            return false
        }
        val bounds = GeometryEngine.boundsOfAll(selected, doc.blocks)
        val bp = basePoint ?: bounds.center
        val blockDef = com.example.cad.model.CadBlockDefinition(
            name = clean,
            basePoint = bp,
            entities = selected.map { it.copyCommon(isSelected = false) }
        )
        pushUndoSnapshot(doc, "Define Block '$clean'")
        val nextBlocks = doc.blocks + (clean to blockDef)
        commitDocChange(doc.copy(blocks = nextBlocks, isDirty = true), "Created block '$clean' (${selected.size} entities)")
        return true
    }

    fun insertBlockReference(
        blockName: String,
        insertionPoint: Vec2,
        scale: Double = 1.0,
        rotationDeg: Double = 0.0
    ) {
        val doc = _uiState.value.document
        if (blockName !in doc.blocks) return
        pushUndoSnapshot(doc, "Insert Block '$blockName'")
        val ref = CadBlockReference(
            layerName = doc.currentLayerName,
            blockName = blockName,
            insertionPoint = insertionPoint,
            scaleX = scale.coerceIn(0.01, 1000.0),
            scaleY = scale.coerceIn(0.01, 1000.0),
            rotationDeg = rotationDeg
        )
        _uiState.update {
            it.copy(
                activeTool = ActiveTool.Select,
                pendingInsertBlockName = null,
                toolConfig = it.toolConfig.copy(insertBlockName = blockName, insertScale = scale, insertRotationDeg = rotationDeg)
            )
        }
        commitDocChange(doc.copy(entities = doc.entities + ref, isDirty = true), "Inserted block '$blockName'")
    }

    fun deleteBlockDefinition(blockName: String) {
        val doc = _uiState.value.document
        if (blockName !in doc.blocks) return
        pushUndoSnapshot(doc, "Delete Block '$blockName'")
        val nextBlocks = doc.blocks - blockName
        val remaining = doc.entities.filterNot { it is CadBlockReference && it.blockName == blockName }
        commitDocChange(doc.copy(blocks = nextBlocks, entities = remaining, isDirty = true), "Deleted block '$blockName'")
    }

    fun updateSnapSettings(transform: (SnapSettings) -> SnapSettings) {
        _uiState.update { it.copy(snapSettings = transform(it.snapSettings)) }
    }

    fun updateToolConfig(transform: (ToolNumericConfig) -> ToolNumericConfig) {
        _uiState.update { it.copy(toolConfig = transform(it.toolConfig)) }
    }

    fun updateDimensionStyle(style: DimensionStyle) {
        val doc = _uiState.value.document
        pushUndoSnapshot(doc, "Dimension Style")
        commitDocChange(doc.copy(dimensionStyle = style, units = style.units, isDirty = true), "Updated dimension style '${style.name}'")
    }

    fun updateUnits(units: CadUnits) {
        val doc = _uiState.value.document
        applyUnitSettings(
            units = units,
            unitFormat = doc.unitFormat,
            precision = doc.dimensionStyle.decimalPrecision,
            angleFormat = doc.angleFormat,
            anglePrecision = doc.anglePrecision,
            angleClockwise = doc.angleClockwise,
            scaleExistingGeometry = false
        )
    }

    fun applyUnitSettings(
        units: CadUnits,
        unitFormat: CadUnitFormat,
        precision: Int,
        angleFormat: CadAngleFormat,
        anglePrecision: Int,
        angleClockwise: Boolean,
        scaleExistingGeometry: Boolean
    ) {
        val doc = _uiState.value.document
        pushUndoSnapshot(doc, "Unit Settings (${units.shortLabel})")
        val factor = if (scaleExistingGeometry && doc.units != units) doc.units.mmFactor / units.mmFactor else 1.0
        val scaledEntities = if (kotlin.math.abs(factor - 1.0) > 1e-6) {
            doc.entities.map { GeometryOperations.scale(it, Vec2.ZERO, factor, newId = false) }
        } else doc.entities
        val scaledBlocks = if (kotlin.math.abs(factor - 1.0) > 1e-6) {
            doc.blocks.mapValues { (_, blk) ->
                blk.copy(
                    basePoint = blk.basePoint * factor,
                    entities = blk.entities.map { GeometryOperations.scale(it, Vec2.ZERO, factor, newId = false) }
                )
            }
        } else doc.blocks
        val nextDoc = doc.copy(
            units = units,
            unitFormat = unitFormat,
            angleFormat = angleFormat,
            anglePrecision = anglePrecision.coerceIn(0, 4),
            angleClockwise = angleClockwise,
            entities = scaledEntities,
            blocks = scaledBlocks,
            dimensionStyle = doc.dimensionStyle.copy(
                units = units,
                decimalPrecision = precision.coerceIn(0, 6)
            ),
            isDirty = true
        )
        commitDocChange(
            nextDoc,
            if (kotlin.math.abs(factor - 1.0) > 1e-6) "Units -> ${units.displayName} (${unitFormat.label}), scaled geometry ×${String.format(java.util.Locale.US, "%.4f", factor)}"
            else "Units -> ${units.displayName} (${unitFormat.label}, .$precision)"
        )
        if (kotlin.math.abs(factor - 1.0) > 1e-6) zoomExtents()
    }

    // Text Style operations
    fun createTextStyle(style: CadTextStyle) {
        val clean = style.name.trim()
        if (clean.isEmpty()) return
        val doc = _uiState.value.document
        if (doc.textStyles.any { it.name.equals(clean, ignoreCase = true) }) {
            updateTextStyle(style.copy(name = clean))
            return
        }
        pushUndoSnapshot(doc, "New Text Style '$clean'")
        val nextDoc = doc.copy(
            textStyles = doc.textStyles + style.copy(name = clean),
            currentTextStyleName = clean,
            isDirty = true
        )
        commitDocChange(nextDoc, "Created text style '$clean'")
    }

    fun updateTextStyle(style: CadTextStyle) {
        val doc = _uiState.value.document
        pushUndoSnapshot(doc, "Edit Text Style '${style.name}'")
        val updated = doc.textStyles.map {
            if (it.name.equals(style.name, ignoreCase = true)) style else it
        }
        commitDocChange(doc.copy(textStyles = updated, isDirty = true), "Updated text style '${style.name}'")
    }

    fun deleteTextStyle(name: String) {
        if (name.equals("Standard", ignoreCase = true)) return
        val doc = _uiState.value.document
        pushUndoSnapshot(doc, "Delete Text Style '$name'")
        val remaining = doc.textStyles.filterNot { it.name.equals(name, ignoreCase = true) }
        val nextCurrent = if (doc.currentTextStyleName.equals(name, ignoreCase = true)) "Standard" else doc.currentTextStyleName
        val updatedEntities = doc.entities.map { e ->
            if (e is CadText && e.textStyleName.equals(name, ignoreCase = true)) e.copy(textStyleName = "Standard") else e
        }
        commitDocChange(
            doc.copy(textStyles = remaining, currentTextStyleName = nextCurrent, entities = updatedEntities, isDirty = true),
            "Deleted text style '$name'"
        )
    }

    fun setCurrentTextStyle(name: String) {
        _uiState.update {
            it.copy(
                document = it.document.copy(currentTextStyleName = name),
                commandPrompt = "Active text style: $name"
            )
        }
    }

    // Layer Manager operations (delegated to shared LayerManagerService)
    private fun applyLayerResult(beforeDoc: com.example.cad.model.CadDocument, result: com.example.cad.model.LayerOperationResult) {
        if (!result.changed) {
            _uiState.update { it.copy(commandPrompt = result.message) }
            return
        }
        if (undoRedoManager.recordIfChanged(beforeDoc, result.document, result.actionLabel)) {
            commitDocChange(result.document, result.message)
        } else {
            _uiState.update { it.copy(document = result.document, commandPrompt = result.message) }
        }
    }

    fun createLayer(name: String, colorArgb: Int, aci: Int) {
        val doc = _uiState.value.document
        val res = LayerManagerService.createLayer(doc, name = name, colorArgb = colorArgb, aciColor = aci)
        applyLayerResult(doc, res)
    }

    fun setCurrentLayer(name: String) {
        val doc = _uiState.value.document
        val res = LayerManagerService.setCurrentLayer(doc, name)
        _uiState.update { it.copy(document = res.document, commandPrompt = res.message) }
    }

    fun toggleLayerVisibility(name: String) {
        val doc = _uiState.value.document
        applyLayerResult(doc, LayerManagerService.toggleVisibility(doc, name))
    }

    fun toggleLayerFreeze(name: String) {
        val doc = _uiState.value.document
        applyLayerResult(doc, LayerManagerService.toggleFreeze(doc, name))
    }

    fun toggleLayerLock(name: String) {
        val doc = _uiState.value.document
        applyLayerResult(doc, LayerManagerService.toggleLock(doc, name))
    }

    fun updateLayer(oldName: String, transform: (CadLayer) -> CadLayer) {
        val doc = _uiState.value.document
        applyLayerResult(doc, LayerManagerService.updateLayer(doc, oldName, transform))
    }

    fun isolateLayer(name: String) {
        val doc = _uiState.value.document
        applyLayerResult(doc, LayerManagerService.isolateLayer(doc, name))
    }

    fun showAllLayers() {
        val doc = _uiState.value.document
        applyLayerResult(doc, LayerManagerService.showAllLayers(doc))
    }

    fun thawAllLayers() {
        val doc = _uiState.value.document
        applyLayerResult(doc, LayerManagerService.thawAllLayers(doc))
    }

    fun unlockAllLayers() {
        val doc = _uiState.value.document
        applyLayerResult(doc, LayerManagerService.unlockAllLayers(doc))
    }

    fun deleteLayer(name: String) {
        val doc = _uiState.value.document
        applyLayerResult(doc, LayerManagerService.deleteLayer(doc, name))
    }

    fun purgeUnusedLayers() {
        val doc = _uiState.value.document
        applyLayerResult(doc, LayerManagerService.purgeUnusedLayers(doc))
    }

    fun moveSelectedToLayer(targetLayerName: String) {
        val doc = _uiState.value.document
        val selectedIds = doc.entities.filter { it.isSelected }.map { it.id }.toSet()
        applyLayerResult(doc, LayerManagerService.moveEntitiesToLayer(doc, selectedIds, targetLayerName))
    }

    // Object Properties updates
    fun updateSelectedProperties(
        layerName: String? = null,
        colorArgb: Int? = null,
        clearCustomColor: Boolean = false,
        lineType: CadLineType? = null,
        clearCustomLineType: Boolean = false,
        lineWeightMm: Float? = null,
        transparency: Float? = null
    ) {
        val doc = _uiState.value.document
        if (doc.entities.none { it.isSelected }) return
        pushUndoSnapshot(doc, "Edit Properties")
        val updated = doc.entities.map { e ->
            if (!e.isSelected) e
            else e.copyCommon(
                layerName = layerName ?: e.layerName,
                colorArgb = if (clearCustomColor) null else (colorArgb ?: e.colorArgb),
                lineType = if (clearCustomLineType) null else (lineType ?: e.lineType),
                lineWeightMm = lineWeightMm ?: e.lineWeightMm,
                transparency = transparency ?: e.transparency
            )
        }
        commitDocChange(doc.copy(entities = updated, isDirty = true), "Updated selected properties")
    }

    fun updateSingleEntityGeometry(updatedEntity: CadEntity) {
        val doc = _uiState.value.document
        pushUndoSnapshot(doc, "Edit Geometry")
        val updated = GeometryOperations.updateAssociativeDimensions(
            doc.entities.map { if (it.id == updatedEntity.id) updatedEntity else it }
        )
        commitDocChange(doc.copy(entities = updated, isDirty = true), "Updated entity geometry")
    }

    // Model & Layout Tabs
    fun switchLayout(layoutId: String) {
        _uiState.update { state ->
            state.copy(document = state.document.copy(activeLayoutId = layoutId))
        }
        zoomAll()
    }

    fun addLayout() {
        val doc = _uiState.value.document
        pushUndoSnapshot(doc, "Add Layout")
        val idx = doc.layouts.count { !it.isModelSpace } + 1
        val newLayout = CadLayout(name = "Layout $idx", isModelSpace = false)
        commitDocChange(
            doc.copy(layouts = doc.layouts + newLayout, activeLayoutId = newLayout.id, isDirty = true),
            "Added Layout $idx"
        )
        zoomAll()
    }

    fun renameLayout(layoutId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        val doc = _uiState.value.document
        pushUndoSnapshot(doc, "Rename Layout")
        val updated = doc.layouts.map { if (it.id == layoutId && !it.isModelSpace) it.copy(name = clean) else it }
        commitDocChange(doc.copy(layouts = updated, isDirty = true), "Renamed layout to '$clean'")
    }

    fun deleteLayout(layoutId: String) {
        val doc = _uiState.value.document
        val target = doc.layouts.firstOrNull { it.id == layoutId } ?: return
        if (target.isModelSpace) return
        pushUndoSnapshot(doc, "Delete Layout '${target.name}'")
        val remaining = doc.layouts.filterNot { it.id == layoutId }
        val nextActive = if (doc.activeLayoutId == layoutId) "model" else doc.activeLayoutId
        commitDocChange(
            doc.copy(layouts = remaining, activeLayoutId = nextActive, isDirty = true),
            "Deleted layout '${target.name}'"
        )
    }

    fun updateDesignProperties(
        drawingName: String,
        projectGroup: String,
        titleBlockTitle: String,
        titleBlockDrawingNo: String,
        titleBlockAuthor: String,
        paperWidthMm: Double,
        paperHeightMm: Double
    ) {
        val doc = _uiState.value.document
        val cleanName = drawingName.trim().ifEmpty { doc.name }
        val cleanGroup = projectGroup.trim().ifEmpty { doc.projectGroup }
        pushUndoSnapshot(doc, "Update Design Properties")
        val updatedLayouts = doc.layouts.map { layout ->
            if (layout.id == doc.activeLayoutId) {
                layout.copy(
                    titleBlockTitle = titleBlockTitle.trim().ifEmpty { layout.titleBlockTitle },
                    titleBlockDrawingNo = titleBlockDrawingNo.trim().ifEmpty { layout.titleBlockDrawingNo },
                    titleBlockAuthor = titleBlockAuthor.trim().ifEmpty { layout.titleBlockAuthor },
                    paperWidthMm = paperWidthMm.coerceIn(50.0, 5000.0),
                    paperHeightMm = paperHeightMm.coerceIn(50.0, 5000.0)
                )
            } else layout
        }
        commitDocChange(
            doc.copy(
                name = cleanName,
                projectGroup = cleanGroup,
                layouts = updatedLayouts,
                isDirty = true
            ),
            "Updated design properties for '$cleanName'"
        )
    }

    fun focusEntityById(entityId: String) {
        val state = _uiState.value
        val doc = state.document
        val target = doc.entities.firstOrNull { it.id == entityId } ?: return
        val updated = doc.entities.map { it.copyCommon(isSelected = it.id == entityId) }
        val bounds = GeometryEngine.boundsOf(target, doc.blocks).expand(20.0)
        val nextDoc = doc.copy(entities = updated)
        _uiState.update {
            it.copy(
                document = nextDoc,
                viewport = it.viewport.zoomToBounds(bounds),
                activeTool = ActiveTool.Select,
                commandPrompt = "Focused ${target::class.simpleName?.removePrefix("Cad")} on layer '${target.layerName}'"
            )
        }
        scheduleSpatialIndexRebuild(nextDoc)
    }

    // Saving, Save As, Importing, Exporting
    fun saveDrawing(newName: String? = null) {
        viewModelScope.launch {
            val doc = _uiState.value.document.let {
                if (!newName.isNullOrBlank()) it.copy(name = newName.trim()) else it
            }
            val saved = fileRepo.saveDrawingInternal(doc, clearRecovery = true)
            _uiState.update {
                it.copy(
                    document = saved,
                    statusBannerMessage = "Saved '${saved.name}.${saved.sourceFormat.extension}' safely (backup created)"
                )
            }
        }
    }

    fun saveAsCopy(newName: String, format: CadSourceFormat? = null) {
        viewModelScope.launch {
            val clean = newName.trim().ifEmpty { "${_uiState.value.document.name}_Copy" }
            val current = _uiState.value.document
            val copyDoc = current.copy(
                id = java.util.UUID.randomUUID().toString(),
                name = clean,
                sourceFormat = format ?: current.sourceFormat
            )
            val saved = fileRepo.saveDrawingInternal(copyDoc, clearRecovery = true)
            loadedKey = saved.id to false
            _uiState.update {
                it.copy(
                    document = saved,
                    statusBannerMessage = "Saved copy as '${saved.name}.${saved.sourceFormat.extension}'"
                )
            }
        }
    }

    fun createNewDrawingInWorkspace(format: CadSourceFormat = CadSourceFormat.DWG) {
        viewModelScope.launch {
            val blank = com.example.cad.io.SampleDrawings.blankDrawing(
                name = "${format.label}_Drawing_${System.currentTimeMillis() % 10000}",
                units = userPreferences.value.defaultUnits,
                sourceFormat = format
            )
            val saved = fileRepo.saveDrawingInternal(blank, clearRecovery = true)
            val initialIndex = withContext(Dispatchers.Default) {
                CadSpatialIndex.build(saved.entities, saved.blocks)
            }
            loadedKey = saved.id to false
            setNewDocument(saved, prebuiltIndex = initialIndex)
            _uiState.update {
                it.copy(
                    statusBannerMessage = "Created new .${format.extension.uppercase()} drawing '${saved.name}'"
                )
            }
        }
    }

    fun importFromUri(uri: Uri) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, loadingMessage = "Importing CAD File...") }
            try {
                when (val res = fileRepo.importFromUri(uri)) {
                    is CadImportOutcome.Success -> {
                        val initialIndex = withContext(Dispatchers.Default) {
                            CadSpatialIndex.build(res.document.entities, res.document.blocks)
                        }
                        loadedKey = res.document.id to false
                        setNewDocument(res.document, prebuiltIndex = initialIndex)
                        _uiState.update {
                            it.copy(
                                statusBannerMessage = res.document.importWarnings.firstOrNull()
                                    ?: "Imported '${res.document.name}' (${res.document.entities.size} entities)"
                            )
                        }
                    }
                    is CadImportOutcome.Error -> {
                        _uiState.update {
                            it.copy(errorDialogPair = res.title to res.message)
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(errorDialogPair = "Import Error" to (t.message ?: "Failed to open selected file."))
                }
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun exportToUri(uri: Uri, format: ExportFormat) {
        exportToUri(uri, ExportConfig(format = format))
    }

    fun exportToUri(uri: Uri, config: ExportConfig) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, loadingMessage = "Exporting ${config.format.label}...") }
            val res = fileRepo.exportToUri(_uiState.value.document, uri, config)
            res.fold(
                onSuccess = { msg -> _uiState.update { it.copy(isBusy = false, statusBannerMessage = msg) } },
                onFailure = { err -> _uiState.update { it.copy(isBusy = false, errorDialogPair = "Export Diagnostic" to (err.message ?: "Export failed")) } }
            )
        }
    }

    fun clearBanner() = _uiState.update { it.copy(statusBannerMessage = null) }
    fun dismissErrorDialog() = _uiState.update { it.copy(errorDialogPair = null) }
    fun clearMeasurement() = _uiState.update { it.copy(measurement = null) }

    fun setWorkspaceViewMode(mode: com.example.data.WorkspaceViewMode) {
        viewModelScope.launch { prefsRepo.updateWorkspaceViewMode(mode) }
        val (banner, prompt) = when (mode) {
            com.example.data.WorkspaceViewMode.MOBILE ->
                "Mobile Mode preview active" to "Mobile touch workspace active"
            com.example.data.WorkspaceViewMode.TABLET ->
                "Tablet Mode preview active (Draw/Modify + Dimension side rails)" to "Tablet CAD layout active — side toolbars & inspector ready"
            com.example.data.WorkspaceViewMode.DESKTOP ->
                "Desktop Mode (AutoCAD Classic View) enabled" to "Desktop Mode active — Full menus, classic vertical toolbars & inspector ready"
        }
        _uiState.update {
            it.copy(
                statusBannerMessage = banner,
                commandPrompt = prompt
            )
        }
    }

    fun setComputerMode(enabled: Boolean) {
        setWorkspaceViewMode(
            if (enabled) com.example.data.WorkspaceViewMode.DESKTOP
            else com.example.data.WorkspaceViewMode.MOBILE
        )
    }

    fun setComputerModeScale(scale: Float) {
        viewModelScope.launch { prefsRepo.updateComputerModeScale(scale) }
    }

    private fun computeTouchSnapResolution(
        raw: Vec2,
        state: CadWorkspaceUiState,
        isTouchInput: Boolean
    ): TouchSnapResolution {
        val visibleLayers = state.document.layers.filter { it.isOn && !it.isFrozen }.map { it.name }.toSet()
        val tolWorld = SnapEngine.computeTouchSnapToleranceWorld(
            snapAperturePx = state.snapSettings.snapAperturePx,
            density = state.canvasDensity,
            zoom = state.viewport.zoom,
            isTouchInput = isTouchInput
        )
        return SnapEngine.resolveTouchSnap(
            rawWorldPoint = raw,
            anchorPoint = state.session.collectedPoints.lastOrNull(),
            entities = state.document.entities,
            blocks = state.document.blocks,
            visibleLayerNames = visibleLayers,
            snapSettings = state.snapSettings,
            snapToleranceWorld = tolWorld,
            spatialIndex = state.spatialIndex,
            previousSnap = state.snapResult,
            lockedSnap = state.lockedSnap,
            candidateCycleIndex = state.snapCycleIndex
        )
    }

    private fun computeSnap(raw: Vec2, state: CadWorkspaceUiState): SnapResult =
        computeTouchSnapResolution(raw, state, isTouchInput = false).snap

    private fun appendHistory(msg: String, isError: Boolean = false, isCommand: Boolean = false) {
        _uiState.update {
            it.copy(
                commandHistory = (it.commandHistory + CommandHistoryEntry(msg, isError, isCommand)).takeLast(40)
            )
        }
    }

    override fun onCleared() {
        loadJob?.cancel()
        autoSaveJob?.cancel()
        spatialIndexJob?.cancel()
        super.onCleared()
    }
}
