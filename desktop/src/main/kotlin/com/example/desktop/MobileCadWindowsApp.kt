package com.example.desktop

import com.example.cad.engine.ActiveTool
import com.example.cad.engine.CadDimensioningEngine
import com.example.cad.engine.CadToolExecutor
import com.example.cad.engine.CommandProcessor
import com.example.cad.engine.DrawTool
import com.example.cad.engine.LayerManagerService
import com.example.cad.engine.MeasureTool
import com.example.cad.engine.ModifyTool
import com.example.cad.engine.ParsedCliInput
import com.example.cad.engine.ToolNumericConfig
import com.example.cad.engine.ToolSession
import com.example.cad.engine.UndoRedoManager
import com.example.cad.geometry.CadFormatter
import com.example.cad.geometry.CadSpatialIndex
import com.example.cad.geometry.GeometryEngine
import com.example.cad.geometry.GeometryOperations
import com.example.cad.geometry.SnapEngine
import com.example.cad.geometry.SnapResult
import com.example.cad.io.CadMasterCodec
import com.example.cad.io.DwgEngine
import com.example.cad.io.DwgOperationResult
import com.example.cad.io.DxfParser
import com.example.cad.io.DxfWriter
import com.example.cad.io.SampleDrawings
import com.example.cad.model.Bounds2D
import com.example.cad.model.CadAngleFormat
import com.example.cad.model.CadBlockDefinition
import com.example.cad.model.CadDocument
import com.example.cad.model.CadEntity
import com.example.cad.model.CadEntity.*
import com.example.cad.model.CadLayer
import com.example.cad.model.CadLayout
import com.example.cad.model.CadLineType
import com.example.cad.model.CadSourceFormat
import com.example.cad.model.CadUnitFormat
import com.example.cad.model.CadUnits
import com.example.cad.model.CanvasBackgroundTheme
import com.example.cad.model.DimensionType
import com.example.cad.model.OsnapType
import com.example.cad.model.SnapSettings
import com.example.cad.model.Vec2
import com.example.cad.model.WorkspaceCustomizationConfig
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Cursor
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.Frame
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.Point
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.prefs.Preferences
import javax.swing.BorderFactory
import javax.swing.DefaultComboBoxModel
import javax.swing.JButton
import javax.swing.JComboBox
import javax.swing.JFileChooser
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTextField
import javax.swing.JToolBar
import javax.swing.SwingUtilities
import javax.swing.UIManager
import javax.swing.filechooser.FileNameExtensionFilter
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

class MobileCadFrame : JFrame("Mobile CAD — Professional 2D CAD") {

    private val desktopPrefs = Preferences.userNodeForPackage(MobileCadFrame::class.java)
    private var customization: WorkspaceCustomizationConfig =
        WorkspaceCustomizationConfig.decode(desktopPrefs.get("cui_config_v1", null))
    private var lastCommandInput: String = "LINE"

    private var doc: CadDocument = SampleDrawings.architecturalStudioFloorPlan()
    private var snapSettings: SnapSettings = SnapSettings()
    private var bgTheme: CanvasBackgroundTheme = CanvasBackgroundTheme.CAD_BLACK
    private var activeTool: ActiveTool = ActiveTool.Select
    private var session: ToolSession = ToolSession()
    private var toolConfig: ToolNumericConfig = ToolNumericConfig()
    private val undoManager = UndoRedoManager(defaultMaxDepth = 50)
    private var spatialIndex: CadSpatialIndex = CadSpatialIndex.build(doc.entities, doc.blocks)
    private var clipboardEntities: List<CadEntity> = emptyList()

    private var viewport: DesktopViewport = DesktopViewport(viewWidthPx = 1000.0, viewHeightPx = 680.0)
    private var cursorWorld: Vec2? = null
    private var activeSnap: SnapResult? = null
    private var rectDrag: Pair<Vec2, Vec2>? = null
    private var isFullScreenCanvas: Boolean = false
    private var savedFile: File? = null

    private var drawToolbarCollapsed = false
    private var modifyToolbarCollapsed = false
    private var dimToolbarCollapsed = false
    private var inspectorCollapsed = false

    private val titleStripDocLabel = JLabel("Mobile CAD | ${doc.name}")
    private val titleStripMetaLabel = JLabel("")
    private val promptLabel = DesktopTheme.label("Ready — Select objects or pick a drawing tool", bold = true).apply {
        foreground = DesktopTheme.ACCENT_CYAN
    }
    private val coordsLabel = DesktopTheme.label("0.00, 0.00").apply {
        font = Font(Font.MONOSPACED, Font.PLAIN, 12)
        foreground = DesktopTheme.TEXT_PRIMARY
    }
    private val commandSuggestLabel = DesktopTheme.label("", muted = true).apply {
        font = Font(Font.MONOSPACED, Font.PLAIN, 11)
        foreground = DesktopTheme.ACCENT_AMBER
    }
    private val commandField = DesktopTheme.textField("", 30).apply {
        font = Font(Font.MONOSPACED, Font.PLAIN, 13)
    }
    private val commandHistoryArea = DesktopClassicChrome.buildCommandHistoryArea()

    private val layerComboModel = DefaultComboBoxModel<String>()
    private val layerQuickCombo = JComboBox(layerComboModel).apply {
        background = DesktopTheme.BG_ELEVATED
        foreground = DesktopTheme.TEXT_PRIMARY
    }

    private lateinit var topChromePanel: JPanel
    private lateinit var standardToolbar: JToolBar
    private lateinit var quickAccessPanel: JPanel
    private lateinit var leftToolbarsHost: JPanel
    private lateinit var rightDimToolbarHost: JPanel
    private lateinit var layoutTabsPanel: JPanel
    private lateinit var bottomBar: JPanel
    private lateinit var fullScreenExitFloat: JButton
    private lateinit var inspectorPanel: DesktopInspectorPanel

    private lateinit var osnapBtn: JButton
    private lateinit var gridBtn: JButton
    private lateinit var gsnapBtn: JButton
    private lateinit var orthoBtn: JButton
    private lateinit var polarBtn: JButton
    private lateinit var otrackBtn: JButton
    private lateinit var lwtBtn: JButton
    private lateinit var dynBtn: JButton
    private lateinit var unitBtn: JButton

    private val classicActions: ClassicDesktopActions = object : ClassicDesktopActions {
        override fun getDocument(): CadDocument = doc
        override fun loadSample(doc: CadDocument) { savedFile = null; loadDocument(doc) }
        override fun openDrawing() = openDrawingDialog()
        override fun saveDrawing(saveAs: Boolean) = saveDrawingDialog(saveAs)
        override fun exportWithSettings() = exportWithSettingsDialog()
        override fun plotPreview() = DesktopDialogs.showPlotPreviewDialog(this@MobileCadFrame, doc)

        override fun undo() = performUndo()
        override fun redo() = performRedo()
        override fun cutSelection() = this@MobileCadFrame.cutSelection()
        override fun copySelection() = this@MobileCadFrame.copySelection()
        override fun pasteSelection() = this@MobileCadFrame.pasteSelection()
        override fun selectAll() = selectAllEntities()
        override fun deselectAll() = deselectAllEntities()
        override fun eraseSelection() = eraseSelectedEntities()

        override fun setSelectTool() = setActiveTool(ActiveTool.Select, "SELECT: Click object or drag Window/Crossing box")
        override fun setPanTool() = setActiveTool(ActiveTool.Pan, "PAN: Drag canvas")
        override fun zoomIn() {
            viewport = viewport.zoomAtScreenPoint(1.25, viewport.viewWidthPx / 2.0, viewport.viewHeightPx / 2.0)
            canvasPanel.repaint()
        }
        override fun zoomOut() {
            viewport = viewport.zoomAtScreenPoint(0.8, viewport.viewWidthPx / 2.0, viewport.viewHeightPx / 2.0)
            canvasPanel.repaint()
        }
        override fun zoomExtents() = this@MobileCadFrame.zoomExtents()
        override fun zoomPrevious() {
            viewport = viewport.zoomPrevious()
            canvasPanel.repaint()
        }
        override fun zoomWindow() = setActiveTool(ActiveTool.ZoomWindow, "ZOOM WINDOW: Drag rectangle across region")
        override fun setBackgroundTheme(theme: CanvasBackgroundTheme) {
            bgTheme = theme
            canvasPanel.repaint()
        }
        override fun toggleFullScreen() = toggleFullScreenCanvas()

        override fun runCommand(cmd: String) = submitCommand(cmd)
        override fun finishCommand() = finishActiveTool()
        override fun closePolylineCommand() = closeActivePolyline()
        override fun cancelCommand() = cancelActiveTool()

        override fun openLayerManager() = this@MobileCadFrame.openLayerManager()
        override fun openBlocksManager() {
            inspectorCollapsed = false
            inspectorPanel.isVisible = true
            inspectorPanel.selectTab(2)
            revalidate()
        }
        override fun openExplorerPanel() {
            inspectorCollapsed = false
            inspectorPanel.isVisible = true
            inspectorPanel.selectTab(4)
            revalidate()
        }
        override fun openDesignPropsPanel() {
            inspectorCollapsed = false
            inspectorPanel.isVisible = true
            inspectorPanel.selectTab(3)
            revalidate()
        }
        override fun openTextStyleManager() = this@MobileCadFrame.openTextStyleManager()
        override fun openDimStyleManager() = openDimensionStyleManager()
        override fun openUnitsDialog() = openUnitSettings()
        override fun openDraftingSettings() = openDraftingSettingsDialog()
        override fun openCustomizeDialog() = openCustomizeWorkspace()
        override fun selectLayerFromToolbar(layerName: String) {
            doc = doc.copy(currentLayerName = layerName)
            refreshAllPanels()
        }

        override fun toggleOsnap() { snapSettings = snapSettings.copy(osnapEnabled = !snapSettings.osnapEnabled); refreshStatusFlags() }
        override fun toggleGrid() { snapSettings = snapSettings.copy(gridVisible = !snapSettings.gridVisible); refreshStatusFlags(); canvasPanel.repaint() }
        override fun toggleGridSnap() { snapSettings = snapSettings.copy(gridSnapEnabled = !snapSettings.gridSnapEnabled); refreshStatusFlags() }
        override fun toggleOrtho() { snapSettings = snapSettings.copy(orthoMode = !snapSettings.orthoMode); refreshStatusFlags() }
        override fun togglePolar() { snapSettings = snapSettings.copy(polarTracking = !snapSettings.polarTracking); refreshStatusFlags() }
        override fun toggleOtrack() { snapSettings = snapSettings.copy(osnapTrackingEnabled = !snapSettings.osnapTrackingEnabled); refreshStatusFlags() }
        override fun toggleLineweight() { snapSettings = snapSettings.copy(showLineweights = !snapSettings.showLineweights); refreshStatusFlags(); canvasPanel.repaint() }
        override fun toggleDynamicInput() { snapSettings = snapSettings.copy(dynamicInput = !snapSettings.dynamicInput); refreshStatusFlags() }

        override fun switchLayout(layoutId: String) = switchToLayout(layoutId)
        override fun addLayout() = createPaperLayout()
        override fun renameActiveLayout() = renameCurrentPaperLayout()
        override fun deleteActiveLayout() = deleteCurrentPaperLayout()

        override fun expressIsolateCurrentLayer() {
            val res = LayerManagerService.isolateLayer(doc, doc.currentLayerName)
            if (res.changed) applyDocumentChange(res.actionLabel) { res.document }
        }
        override fun expressShowAllLayers() {
            val r1 = LayerManagerService.showAllLayers(doc)
            val r2 = LayerManagerService.thawAllLayers(r1.document)
            applyDocumentChange("Show/Thaw All Layers") { r2.document }
        }
        override fun expressUnlockAllLayers() {
            val res = LayerManagerService.unlockAllLayers(doc)
            if (res.changed) applyDocumentChange(res.actionLabel) { res.document }
        }
        override fun expressPurgeUnusedLayers() {
            val res = LayerManagerService.purgeUnusedLayers(doc)
            if (res.changed) applyDocumentChange(res.actionLabel) { res.document }
            else appendCommandLog(res.message)
        }
        override fun expressDimensionSelectedLines() {
            val selectedLines = doc.entities.filterIsInstance<CadLine>().filter { it.isSelected }
            if (selectedLines.isEmpty()) {
                appendCommandLog("Select one or more Line entities first to auto-dimension.")
                return
            }
            applyDocumentChange("Dim Selected Lines") { cur ->
                val dims = selectedLines.map { line ->
                    CadDimensioningEngine.buildDimensionEntity(
                        p1 = line.start, p2 = line.end, placementPt = null,
                        doc = cur, preferredType = DimensionType.ALIGNED, sourceEntityId = line.id
                    )
                }
                cur.copy(entities = cur.entities + dims, isDirty = true)
            }
        }

        override fun toggleDrawToolbar() {
            drawToolbarCollapsed = !drawToolbarCollapsed
            rebuildLeftToolbars()
        }
        override fun toggleModifyToolbar() {
            modifyToolbarCollapsed = !modifyToolbarCollapsed
            rebuildLeftToolbars()
        }
        override fun toggleDimensionToolbar() {
            dimToolbarCollapsed = !dimToolbarCollapsed
            rebuildRightDimToolbar()
        }
        override fun toggleInspectorPanel() {
            inspectorCollapsed = !inspectorCollapsed
            inspectorPanel.isVisible = !inspectorCollapsed
            revalidate()
        }
        override fun showAboutDialog() {
            JOptionPane.showMessageDialog(
                this@MobileCadFrame,
                "Mobile CAD Desktop\nProfessional Cross-Platform 2D CAD Software\nClassic Drafting Workspace • Binary DWG, Native .cadmaster, DXF AC1024, PDF/SVG/PNG Export",
                "About Mobile CAD",
                JOptionPane.INFORMATION_MESSAGE
            )
        }
        override fun showCommandHelp() = showHelpDialog()
        override fun exitApp() = dispose()
    }

    private val inspectorHost = object : DesktopInspectorPanel.DesktopInspectorHost {
        override fun getDocument(): CadDocument = doc
        override fun setCurrentLayer(name: String) {
            val res = LayerManagerService.setCurrentLayer(doc, name)
            doc = res.document
            refreshAllPanels()
            appendCommandLog(res.message)
        }
        override fun toggleLayerOn(name: String) {
            val res = LayerManagerService.toggleVisibility(doc, name)
            if (res.changed) applyDocumentChange(res.actionLabel) { res.document }
        }
        override fun toggleLayerFreeze(name: String) {
            val res = LayerManagerService.toggleFreeze(doc, name)
            if (res.changed) applyDocumentChange(res.actionLabel) { res.document }
        }
        override fun toggleLayerLock(name: String) {
            val res = LayerManagerService.toggleLock(doc, name)
            if (res.changed) applyDocumentChange(res.actionLabel) { res.document }
        }
        override fun createLayer(name: String, colorArgb: Int, aci: Int) {
            val res = LayerManagerService.createLayer(doc, name, colorArgb, aci)
            if (res.changed) applyDocumentChange(res.actionLabel) { res.document }
        }
        override fun deleteLayer(name: String) {
            val res = LayerManagerService.deleteLayer(doc, name)
            if (res.changed) applyDocumentChange(res.actionLabel) { res.document }
            else appendCommandLog(res.message)
        }
        override fun openFullLayerManager() = this@MobileCadFrame.openLayerManager()
        override fun showAllLayers() = classicActions.expressShowAllLayers()
        override fun isolateLayer(name: String) {
            val res = LayerManagerService.isolateLayer(doc, name)
            if (res.changed) applyDocumentChange(res.actionLabel) { res.document }
        }
        override fun updateSelectedCommonProperties(
            layerName: String?, colorArgb: Int?, clearCustomColor: Boolean,
            lineType: CadLineType?, clearCustomLineType: Boolean,
            lineWeightMm: Float?, transparency: Float?
        ) {
            if (doc.entities.none { it.isSelected }) return
            applyDocumentChange("Edit Properties") { cur ->
                cur.copy(
                    entities = cur.entities.map { e ->
                        if (!e.isSelected) e
                        else e.copyCommon(
                            layerName = layerName ?: e.layerName,
                            colorArgb = if (clearCustomColor) null else (colorArgb ?: e.colorArgb),
                            lineType = if (clearCustomLineType) null else (lineType ?: e.lineType),
                            lineWeightMm = lineWeightMm ?: e.lineWeightMm,
                            transparency = transparency ?: e.transparency
                        )
                    },
                    isDirty = true
                )
            }
        }
        override fun updateSingleEntityGeometry(updated: CadEntity) {
            applyDocumentChange("Edit Geometry") { cur ->
                val synced = GeometryOperations.updateAssociativeDimensions(
                    cur.entities.map { if (it.id == updated.id) updated else it }
                )
                cur.copy(entities = synced, isDirty = true)
            }
        }
        override fun createBlockFromSelection(name: String) = createBlockDefinitionFromSelection(name)
        override fun insertBlock(name: String) = promptInsertBlock(name)
        override fun deleteBlock(name: String) = deleteBlockDefinition(name)
        override fun updateDesignProperties(
            drawingName: String, projectGroup: String, units: CadUnits, unitFormat: CadUnitFormat,
            angleFormat: CadAngleFormat, paperW: Double, paperH: Double, titleText: String,
            dwgNo: String, author: String
        ) {
            applyDocumentChange("Design Properties") { cur ->
                val updatedLayouts = cur.layouts.map { lay ->
                    if (lay.id == cur.activeLayoutId) {
                        lay.copy(
                            paperWidthMm = paperW,
                            paperHeightMm = paperH,
                            titleBlockTitle = titleText.ifEmpty { drawingName },
                            titleBlockDrawingNo = dwgNo,
                            titleBlockAuthor = author
                        )
                    } else lay
                }
                cur.copy(
                    name = drawingName,
                    projectGroup = projectGroup,
                    units = units,
                    unitFormat = unitFormat,
                    angleFormat = angleFormat,
                    layouts = updatedLayouts,
                    dimensionStyle = cur.dimensionStyle.copy(units = units),
                    isDirty = true
                )
            }
        }
        override fun selectAndFocusEntity(entityId: String) {
            val target = doc.entities.firstOrNull { it.id == entityId } ?: return
            doc = doc.copy(entities = doc.entities.map { it.copyCommon(isSelected = it.id == entityId) })
            val b = GeometryEngine.boundsOf(target, doc.blocks)
            val pad = max(20.0, max(b.width, b.height) * 0.8)
            viewport = viewport.zoomToBounds(Bounds2D(b.minX - pad, b.minY - pad, b.maxX + pad, b.maxY + pad), 0.75)
            refreshAllPanels()
            canvasPanel.repaint()
        }
        override fun switchToLayout(layoutId: String) = this@MobileCadFrame.switchToLayout(layoutId)
        override fun onToggleCollapsed() = classicActions.toggleInspectorPanel()
    }

    private val canvasPanel = object : JPanel() {
        private var pressPoint: Point? = null
        private var lastDragPoint: Point? = null
        private var panning = false
        private var boxSelecting = false
        private var gripDragging: Pair<String, Int>? = null
        private var gripSnapshotDoc: CadDocument? = null

        init {
            background = Color(bgTheme.backgroundArgb.toInt(), true)
            cursor = Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR)
            isFocusable = true

            addMouseListener(object : MouseAdapter() {
                override fun mousePressed(e: MouseEvent) {
                    requestFocusInWindow()
                    pressPoint = e.point
                    lastDragPoint = e.point
                    val wp = viewport.screenToWorld(e.x.toDouble(), e.y.toDouble())
                    if (SwingUtilities.isMiddleMouseButton(e) || SwingUtilities.isRightMouseButton(e) || activeTool is ActiveTool.Pan) {
                        panning = true
                        cursor = Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR)
                        return
                    }
                    if (activeTool is ActiveTool.Select || activeTool is ActiveTool.ZoomWindow || activeTool is ActiveTool.RectSelect) {
                        val hitGrip = findSelectedGripAt(wp)
                        if (hitGrip != null && activeTool is ActiveTool.Select) {
                            gripDragging = hitGrip
                            gripSnapshotDoc = doc
                        } else {
                            boxSelecting = false
                        }
                    }
                }

                override fun mouseReleased(e: MouseEvent) {
                    cursor = Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR)
                    if (panning) {
                        panning = false
                        return
                    }
                    if (gripDragging != null) {
                        val before = gripSnapshotDoc
                        if (before != null && before != doc) {
                            undoManager.record(before, "Grip Stretch")
                            rebuildIndex()
                            refreshAllPanels()
                        }
                        gripDragging = null
                        gripSnapshotDoc = null
                        repaint()
                        return
                    }
                    if (boxSelecting) {
                        val drag = rectDrag
                        rectDrag = null
                        boxSelecting = false
                        if (drag != null) {
                            if (activeTool is ActiveTool.ZoomWindow) {
                                viewport = viewport.zoomToBounds(Bounds2D.fromPoints(listOf(drag.first, drag.second)), 0.92)
                                setActiveTool(ActiveTool.Select, "Zoomed to window")
                            } else {
                                selectByBox(drag.first, drag.second, e.isShiftDown)
                            }
                        }
                        repaint()
                        return
                    }
                    val start = pressPoint
                    if (start != null && hypot((e.x - start.x).toDouble(), (e.y - start.y).toDouble()) < 6.0 && SwingUtilities.isLeftMouseButton(e)) {
                        if (e.clickCount >= 2 && (activeTool == ActiveTool.Draw(DrawTool.POLYLINE) || activeTool == ActiveTool.Draw(DrawTool.MULTILINE) || activeTool == ActiveTool.Draw(DrawTool.HATCH) || activeTool == ActiveTool.Draw(DrawTool.SPLINE))) {
                            finishActiveTool()
                            return
                        }
                        val rawWorld = viewport.screenToWorld(e.x.toDouble(), e.y.toDouble())
                        val resolved = resolveWorldSnap(rawWorld)
                        handleCanvasTap(resolved.point, e.isShiftDown)
                    }
                }
            })

            addMouseMotionListener(object : MouseAdapter() {
                override fun mouseMoved(e: MouseEvent) {
                    val raw = viewport.screenToWorld(e.x.toDouble(), e.y.toDouble())
                    cursorWorld = raw
                    activeSnap = if (activeTool is ActiveTool.Pan || activeTool is ActiveTool.Select) null else resolveWorldSnap(raw)
                    updateCoordinateHud(activeSnap?.point ?: raw)
                    repaint()
                }

                override fun mouseDragged(e: MouseEvent) {
                    val last = lastDragPoint ?: return
                    if (panning) {
                        val sens = customization.touchGestures.panSensitivity.toDouble()
                        viewport = viewport.panByScreenDelta((e.x - last.x) * sens, (e.y - last.y) * sens)
                        lastDragPoint = e.point
                        repaint()
                        return
                    }
                    val wp = viewport.screenToWorld(e.x.toDouble(), e.y.toDouble())
                    val grip = gripDragging
                    if (grip != null) {
                        val snapped = resolveWorldSnap(wp).point
                        val target = doc.entities.firstOrNull { it.id == grip.first }
                        if (target != null) {
                            val moved = GeometryOperations.moveGrip(target, grip.second, snapped)
                            val synced = GeometryOperations.updateAssociativeDimensions(
                                doc.entities.map { if (it.id == target.id) moved else it }
                            )
                            doc = doc.copy(entities = synced, isDirty = true)
                        }
                        cursorWorld = snapped
                        updateCoordinateHud(snapped)
                        repaint()
                        return
                    }
                    val pStart = pressPoint
                    if ((activeTool is ActiveTool.Select || activeTool is ActiveTool.ZoomWindow || activeTool is ActiveTool.RectSelect) &&
                        pStart != null && hypot((e.x - pStart.x).toDouble(), (e.y - pStart.y).toDouble()) > 6.0
                    ) {
                        boxSelecting = true
                        val a = viewport.screenToWorld(pStart.x.toDouble(), pStart.y.toDouble())
                        rectDrag = a to wp
                        cursorWorld = wp
                        updateCoordinateHud(wp)
                        repaint()
                    }
                }
            })

            addMouseWheelListener { e ->
                val sens = customization.touchGestures.pinchZoomSensitivity.toDouble()
                val step = 1.0 + 0.15 * sens
                val factor = if (e.wheelRotation < 0) step else 1.0 / step
                viewport = viewport.zoomAtScreenPoint(factor, e.x.toDouble(), e.y.toDouble())
                repaint()
            }
        }

        private var lastRenderNs = 0L
        private var smoothedFps = 60

        override fun paintComponent(g: Graphics) {
            super.paintComponent(g)
            val startNs = System.nanoTime()
            val g2 = g as Graphics2D
            viewport = viewport.copy(
                viewWidthPx = width.toDouble().coerceAtLeast(100.0),
                viewHeightPx = height.toDouble().coerceAtLeast(100.0)
            )
            val preview = CadToolExecutor.buildPreview(activeTool, session, activeSnap?.point ?: cursorWorld, doc, toolConfig, rectDrag)
            DesktopRenderer.renderScene(
                g2 = g2,
                doc = doc,
                viewport = viewport,
                snapSettings = snapSettings,
                bgTheme = bgTheme,
                cursorWorld = cursorWorld,
                snapResult = activeSnap,
                preview = preview,
                spatialIndex = spatialIndex,
                plotPreviewOnly = false,
                hardwareConfig = customization.hardwareAccel
            )
            val endNs = System.nanoTime()
            if (lastRenderNs > 0L) {
                val intervalNs = endNs - lastRenderNs
                if (intervalNs in 2_000_000L..250_000_000L) {
                    val fps = (1_000_000_000f / intervalNs.toFloat()).roundToInt().coerceIn(1, 144)
                    smoothedFps = ((smoothedFps * 3 + fps) / 4).coerceIn(1, 144)
                }
            }
            lastRenderNs = endNs

            if (customization.hardwareAccel.showPerformanceHud) {
                val drawMs = (endNs - startNs) / 1_000_000.0
                val modeStr = if (customization.hardwareAccel.gpuAcceleratedCanvas) "GPU" else "SW"
                val hudText = String.format(
                    Locale.US, "%s • %d FPS (%.1fms) • %d/%d",
                    modeStr, smoothedFps, drawMs, DesktopRenderer.lastRenderedVisibleCount, doc.entities.size
                )
                g2.color = Color(19, 27, 38, 210)
                g2.fillRoundRect(10, 10, 265, 24, 8, 8)
                g2.color = if (customization.hardwareAccel.gpuAcceleratedCanvas) DesktopTheme.ACCENT_GREEN else DesktopTheme.ACCENT_AMBER
                g2.font = Font(Font.MONOSPACED, Font.BOLD, 11)
                g2.drawString(hudText, 18, 26)
            }
        }
    }

    init {
        defaultCloseOperation = EXIT_ON_CLOSE
        layout = BorderLayout()
        contentPane.background = DesktopTheme.BG_BASE

        DesktopClassicChrome.loadAppIconImage()?.let { iconImage = it }
        jMenuBar = DesktopClassicChrome.buildClassicMenuBar(classicActions)
        buildClassicLayout()
        refreshAllPanels()
        refreshStatusFlags()
        setupKeyboardShortcuts()

        setSize(1440, 900)
        setLocationRelativeTo(null)
        SwingUtilities.invokeLater { zoomExtents() }
    }

    private fun buildClassicLayout() {
        val iconImg = DesktopClassicChrome.loadAppIconImage()
        val titleStrip = DesktopClassicChrome.buildClassicTitleStrip(iconImg, titleStripDocLabel, titleStripMetaLabel)

        layerQuickCombo.addActionListener {
            val sel = layerQuickCombo.selectedItem as? String ?: return@addActionListener
            if (!sel.equals(doc.currentLayerName, true)) {
                doc = doc.copy(currentLayerName = sel)
                refreshAllPanels()
            }
        }
        standardToolbar = DesktopClassicChrome.buildStandardToolbar(classicActions, layerQuickCombo)

        quickAccessPanel = JPanel(FlowLayout(FlowLayout.LEFT, 5, 3)).apply {
            DesktopTheme.stylePanel(this, DesktopTheme.BG_BASE)
            border = BorderFactory.createMatteBorder(1, 0, 0, 0, DesktopTheme.BORDER)
        }

        topChromePanel = JPanel(BorderLayout()).apply {
            DesktopTheme.stylePanel(this, DesktopTheme.BG_PANEL)
            add(titleStrip, BorderLayout.NORTH)
            add(standardToolbar, BorderLayout.CENTER)
            add(quickAccessPanel, BorderLayout.SOUTH)
        }

        // Left Side-by-Side Vertical Toolbars (DRAW + MODIFY)
        leftToolbarsHost = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0)).apply {
            background = DesktopTheme.BG_PANEL
        }
        rebuildLeftToolbars()

        // Right Vertical DIMENSION Toolbar + Dockable 5-Tab Inspector
        rightDimToolbarHost = JPanel(BorderLayout()).apply {
            background = DesktopTheme.BG_PANEL
        }
        rebuildRightDimToolbar()
        inspectorPanel = DesktopInspectorPanel(inspectorHost)
        val rightContainer = JPanel(BorderLayout()).apply {
            add(rightDimToolbarHost, BorderLayout.WEST)
            add(inspectorPanel, BorderLayout.CENTER)
        }

        // Center Workspace: Canvas + Model/Layout1/Layout2 tabs
        layoutTabsPanel = JPanel()
        DesktopClassicChrome.populateLayoutTabsBar(layoutTabsPanel, doc, classicActions)
        fullScreenExitFloat = DesktopTheme.button("Exit Full Screen (F11 / Esc)", accent = true).apply {
            isVisible = false
            addActionListener { toggleFullScreenCanvas() }
        }
        val centerOverlayBar = JPanel(FlowLayout(FlowLayout.RIGHT, 10, 10)).apply {
            isOpaque = false
            add(fullScreenExitFloat)
        }
        canvasPanel.layout = BorderLayout()
        canvasPanel.add(centerOverlayBar, BorderLayout.NORTH)

        val centerWorkspace = JPanel(BorderLayout()).apply {
            add(canvasPanel, BorderLayout.CENTER)
            add(layoutTabsPanel, BorderLayout.SOUTH)
        }

        // Bottom Command Line (History + Suggestions + Input + Status Bar)
        DesktopClassicChrome.attachAutocompleteToCommandField(commandField, commandSuggestLabel) { raw ->
            submitCommand(raw)
        }
        val cliHistoryScroll = JScrollPane(commandHistoryArea).apply {
            preferredSize = Dimension(600, 56)
            border = BorderFactory.createMatteBorder(0, 0, 1, 0, DesktopTheme.BORDER)
        }
        val cliInputRow = JPanel(BorderLayout(8, 2)).apply {
            DesktopTheme.stylePanel(this, DesktopTheme.BG_BASE)
            border = BorderFactory.createEmptyBorder(4, 8, 4, 8)
            val leftLbl = DesktopTheme.label("Command:", bold = true).apply { foreground = DesktopTheme.ACCENT_AMBER }
            val centerStack = JPanel(BorderLayout()).apply {
                isOpaque = false
                add(commandField, BorderLayout.CENTER)
                add(commandSuggestLabel, BorderLayout.EAST)
            }
            val rightBtns = JPanel(FlowLayout(FlowLayout.RIGHT, 4, 0)).apply {
                DesktopTheme.stylePanel(this, DesktopTheme.BG_BASE)
                add(DesktopTheme.button("Done").apply { addActionListener { finishActiveTool() } })
                add(DesktopTheme.button("Close").apply { addActionListener { closeActivePolyline() } })
                add(DesktopTheme.button("Esc").apply { addActionListener { cancelActiveTool() } })
            }
            add(leftLbl, BorderLayout.WEST)
            add(centerStack, BorderLayout.CENTER)
            add(rightBtns, BorderLayout.EAST)
        }

        osnapBtn = statusFlagBtn("OSNAP") { classicActions.toggleOsnap() }
        gridBtn = statusFlagBtn("GRID") { classicActions.toggleGrid() }
        gsnapBtn = statusFlagBtn("SNAP") { classicActions.toggleGridSnap() }
        orthoBtn = statusFlagBtn("ORTHO") { classicActions.toggleOrtho() }
        polarBtn = statusFlagBtn("POLAR") { classicActions.togglePolar() }
        otrackBtn = statusFlagBtn("OTRACK") { classicActions.toggleOtrack() }
        lwtBtn = statusFlagBtn("LWT") { classicActions.toggleLineweight() }
        dynBtn = statusFlagBtn("DYN") { classicActions.toggleDynamicInput() }
        unitBtn = DesktopTheme.button("mm").apply { addActionListener { openUnitSettings() } }

        val statusRow = JPanel(BorderLayout(8, 0)).apply {
            DesktopTheme.stylePanel(this, DesktopTheme.BG_PANEL)
            border = BorderFactory.createEmptyBorder(3, 8, 3, 8)
            val flags = JPanel(FlowLayout(FlowLayout.LEFT, 3, 0)).apply {
                DesktopTheme.stylePanel(this, DesktopTheme.BG_PANEL)
                add(osnapBtn); add(gridBtn); add(gsnapBtn); add(orthoBtn); add(polarBtn)
                add(otrackBtn); add(lwtBtn); add(dynBtn)
                add(DesktopTheme.button("DSET").apply { addActionListener { openDraftingSettingsDialog() } })
                add(unitBtn)
            }
            add(promptLabel, BorderLayout.WEST)
            add(flags, BorderLayout.CENTER)
            add(coordsLabel, BorderLayout.EAST)
        }

        bottomBar = JPanel(BorderLayout()).apply {
            DesktopTheme.stylePanel(this, DesktopTheme.BG_BASE)
            border = BorderFactory.createMatteBorder(1, 0, 0, 0, DesktopTheme.BORDER)
            add(cliHistoryScroll, BorderLayout.NORTH)
            add(cliInputRow, BorderLayout.CENTER)
            add(statusRow, BorderLayout.SOUTH)
        }

        rebuildQuickAccessBar()

        add(topChromePanel, BorderLayout.NORTH)
        add(leftToolbarsHost, BorderLayout.WEST)
        add(centerWorkspace, BorderLayout.CENTER)
        add(rightContainer, BorderLayout.EAST)
        add(bottomBar, BorderLayout.SOUTH)
    }

    private fun statusFlagBtn(text: String, onClick: () -> Unit): JButton = DesktopTheme.button(text).apply {
        font = Font(Font.SANS_SERIF, Font.BOLD, 10)
        margin = java.awt.Insets(2, 6, 2, 6)
        addActionListener { onClick() }
    }

    private fun rebuildQuickAccessBar() {
        quickAccessPanel.removeAll()
        quickAccessPanel.isVisible = customization.showQuickAccessBar
        if (customization.showQuickAccessBar) {
            quickAccessPanel.add(DesktopTheme.label("Quick:", muted = true))
            customization.pinnedTools().forEach { pref ->
                quickAccessPanel.add(DesktopTheme.button(pref.effectiveLabel).apply {
                    addActionListener { submitCommand(pref.commandTrigger) }
                })
            }
            customization.customAliases.filter { it.pinnedQuickAccess }.forEach { alias ->
                quickAccessPanel.add(DesktopTheme.button("⚡ ${alias.alias}", accent = true).apply {
                    toolTipText = alias.targetCommand
                    addActionListener { submitCommand(alias.alias) }
                })
            }
        }
        quickAccessPanel.revalidate()
        quickAccessPanel.repaint()
    }

    private fun rebuildLeftToolbars() {
        leftToolbarsHost.removeAll()
        leftToolbarsHost.layout = java.awt.GridLayout(1, 2, 0, 0)
        leftToolbarsHost.add(
            DesktopClassicChrome.buildVerticalDrawColumn(
                customization = customization,
                collapsed = drawToolbarCollapsed,
                onToggleCollapse = { classicActions.toggleDrawToolbar() },
                actions = classicActions
            )
        )
        leftToolbarsHost.add(
            DesktopClassicChrome.buildVerticalModifyColumn(
                customization = customization,
                collapsed = modifyToolbarCollapsed,
                onToggleCollapse = { classicActions.toggleModifyToolbar() },
                actions = classicActions
            )
        )
        leftToolbarsHost.revalidate()
        leftToolbarsHost.repaint()
    }

    private fun rebuildRightDimToolbar() {
        rightDimToolbarHost.removeAll()
        rightDimToolbarHost.add(
            DesktopClassicChrome.buildRightDimensionToolbar(
                collapsed = dimToolbarCollapsed,
                onToggleCollapse = { classicActions.toggleDimensionToolbar() },
                actions = classicActions
            ),
            BorderLayout.CENTER
        )
        rightDimToolbarHost.revalidate()
        rightDimToolbarHost.repaint()
    }

    private fun setupKeyboardShortcuts() {
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(KeyEventDispatcher { e ->
            if (e.id != KeyEvent.KEY_PRESSED) return@KeyEventDispatcher false
            val ownerComp = KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner
            val textFocused = ownerComp is JTextField || ownerComp is javax.swing.JTextArea
            val keyName = DesktopDialogs.desktopKeyCodeToName(e.keyCode) ?: return@KeyEventDispatcher false
            val ctrl = e.isControlDown
            val shift = e.isShiftDown
            val alt = e.isAltDown
            val isFuncOrMod = ctrl || alt || keyName.startsWith("F") || keyName == "ESC"
            if (textFocused && !isFuncOrMod) return@KeyEventDispatcher false

            if (ctrl && keyName == "X") { cutSelection(); return@KeyEventDispatcher true }
            if (ctrl && keyName == "C") { copySelection(); return@KeyEventDispatcher true }
            if (ctrl && keyName == "V") { pasteSelection(); return@KeyEventDispatcher true }
            if (ctrl && keyName == "O") { openDrawingDialog(); return@KeyEventDispatcher true }

            val matched = customization.findMatchingShortcut(keyName, ctrl, shift, alt)
            if (matched != null) {
                return@KeyEventDispatcher executeShortcutAction(matched.actionId)
            }
            false
        })
    }

    private fun executeShortcutAction(actionId: String): Boolean {
        when (actionId) {
            "act:UNDO" -> performUndo()
            "act:REDO" -> performRedo()
            "act:SAVE" -> saveDrawingDialog(false)
            "act:SELECT_ALL" -> selectAllEntities()
            "act:DESELECT" -> deselectAllEntities()
            "act:ERASE" -> eraseSelectedEntities()
            "act:CUT_CLIP" -> cutSelection()
            "act:COPY_CLIP" -> copySelection()
            "act:PASTE_CLIP" -> pasteSelection()
            "act:CANCEL" -> if (isFullScreenCanvas) toggleFullScreenCanvas() else cancelActiveTool()
            "act:FINISH" -> finishActiveTool()
            "act:REPEAT_LAST" -> submitCommand(lastCommandInput)
            "act:OSNAP" -> classicActions.toggleOsnap()
            "act:GRID" -> classicActions.toggleGrid()
            "act:ORTHO" -> classicActions.toggleOrtho()
            "act:GRIDSNAP" -> classicActions.toggleGridSnap()
            "act:POLAR" -> classicActions.togglePolar()
            "act:OTRACK" -> classicActions.toggleOtrack()
            "act:LWT" -> classicActions.toggleLineweight()
            "act:FULLSCREEN" -> toggleFullScreenCanvas()
            "act:PLOT_PREVIEW" -> DesktopDialogs.showPlotPreviewDialog(this, doc)
            "act:ZOOM_EXTENTS" -> zoomExtents()
            "dlg:LAYERS" -> openLayerManager()
            "dlg:DSETTINGS" -> openDraftingSettingsDialog()
            "dlg:TEXTSTYLE" -> openTextStyleManager()
            "dlg:DIMSTYLE" -> openDimensionStyleManager()
            "dlg:UNITS" -> openUnitSettings()
            "dlg:CUSTOMIZE" -> openCustomizeWorkspace()
            "dlg:BLOCKS" -> classicActions.openBlocksManager()
            "dlg:EXPLORER" -> classicActions.openExplorerPanel()
            "dlg:DESIGNPROPS" -> classicActions.openDesignPropsPanel()
            else -> {
                if (actionId.startsWith("tool:")) submitCommand(actionId.substringAfterLast(':'))
                else if (actionId.startsWith("macro:")) submitCommand(actionId.removePrefix("macro:"))
                else return false
            }
        }
        return true
    }

    private fun toggleFullScreenCanvas() {
        isFullScreenCanvas = !isFullScreenCanvas
        topChromePanel.isVisible = !isFullScreenCanvas
        leftToolbarsHost.isVisible = !isFullScreenCanvas
        rightDimToolbarHost.isVisible = !isFullScreenCanvas
        inspectorPanel.isVisible = !isFullScreenCanvas && !inspectorCollapsed
        bottomBar.isVisible = !isFullScreenCanvas
        jMenuBar?.isVisible = !isFullScreenCanvas
        fullScreenExitFloat.isVisible = isFullScreenCanvas
        extendedState = if (isFullScreenCanvas) Frame.MAXIMIZED_BOTH else Frame.NORMAL
        revalidate()
        repaint()
    }

    private fun copySelection() {
        val selected = doc.entities.filter { it.isSelected }
        if (selected.isEmpty()) {
            appendCommandLog("COPYCLIP: Select objects first.")
            return
        }
        clipboardEntities = selected.map { it.copyCommon(isSelected = false) }
        appendCommandLog("Copied ${clipboardEntities.size} object(s) to clipboard.")
    }

    private fun cutSelection() {
        val locked = LayerManagerService.lockedLayerNames(doc)
        val selected = doc.entities.filter { it.isSelected && it.layerName !in locked }
        if (selected.isEmpty()) {
            appendCommandLog("CUTCLIP: Select unlocked objects first.")
            return
        }
        clipboardEntities = selected.map { it.copyCommon(isSelected = false) }
        val ids = selected.map { it.id }.toSet()
        applyDocumentChange("CUTCLIP") { cur -> cur.copy(entities = cur.entities.filterNot { it.id in ids }, isDirty = true) }
        appendCommandLog("Cut ${clipboardEntities.size} object(s).")
    }

    private fun pasteSelection() {
        if (clipboardEntities.isEmpty()) {
            appendCommandLog("PASTECLIP: Clipboard is empty.")
            return
        }
        applyDocumentChange("PASTECLIP") { cur ->
            val pasted = clipboardEntities.map {
                GeometryOperations.translate(it, Vec2(10.0, 10.0), newId = true).copyCommon(isSelected = true)
            }
            val cleared = cur.entities.map { if (it.isSelected) it.copyCommon(isSelected = false) else it }
            cur.copy(entities = cleared + pasted, isDirty = true)
        }
        appendCommandLog("Pasted ${clipboardEntities.size} object(s).")
    }

    private fun createBlockDefinitionFromSelection(name: String) {
        val selected = doc.entities.filter { it.isSelected }
        if (selected.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Select one or more entities first before defining a Block.", "Create Block", JOptionPane.WARNING_MESSAGE)
            return
        }
        val bp = GeometryEngine.boundsOfAll(selected, doc.blocks).center
        val blk = CadBlockDefinition(name = name, basePoint = bp, entities = selected.map { it.copyCommon(isSelected = false) })
        applyDocumentChange("BLOCK $name") { cur ->
            cur.copy(blocks = cur.blocks + (name to blk), isDirty = true)
        }
        appendCommandLog("Defined block '$name' (${selected.size} objects).")
    }

    private fun promptInsertBlock(defaultName: String? = null) {
        val inp = DesktopDialogs.showInsertBlockDialog(
            owner = this,
            doc = doc,
            defaultBlockName = defaultName ?: toolConfig.insertBlockName,
            defaultScale = toolConfig.insertScale,
            defaultRotation = toolConfig.insertRotationDeg
        ) ?: return
        toolConfig = toolConfig.copy(insertBlockName = inp.blockName, insertScale = inp.scale, insertRotationDeg = inp.rotationDeg)
        setActiveTool(ActiveTool.Draw(DrawTool.INSERT), "INSERT '${inp.blockName}': Click insertion point on canvas")
    }

    private fun deleteBlockDefinition(name: String) {
        if (name !in doc.blocks) return
        applyDocumentChange("Delete Block $name") { cur ->
            cur.copy(
                blocks = cur.blocks - name,
                entities = cur.entities.filterNot { it is CadBlockReference && it.blockName == name },
                isDirty = true
            )
        }
        appendCommandLog("Deleted block '$name'.")
    }

    private fun switchToLayout(layoutId: String) {
        doc = doc.copy(activeLayoutId = layoutId)
        refreshAllPanels()
        zoomExtents()
    }

    private fun createPaperLayout() {
        val idx = doc.layouts.count { !it.isModelSpace } + 1
        val lay = CadLayout(name = "Layout $idx", isModelSpace = false)
        applyDocumentChange("Add Layout $idx") { cur ->
            cur.copy(layouts = cur.layouts + lay, activeLayoutId = lay.id, isDirty = true)
        }
        zoomExtents()
    }

    private fun renameCurrentPaperLayout() {
        val active = doc.activeLayout
        if (active.isModelSpace) return
        val next = JOptionPane.showInputDialog(this, "Layout Name:", active.name)?.trim() ?: return
        if (next.isEmpty()) return
        applyDocumentChange("Rename Layout") { cur ->
            cur.copy(layouts = cur.layouts.map { if (it.id == active.id) it.copy(name = next) else it }, isDirty = true)
        }
    }

    private fun deleteCurrentPaperLayout() {
        val active = doc.activeLayout
        if (active.isModelSpace) return
        applyDocumentChange("Delete Layout") { cur ->
            cur.copy(layouts = cur.layouts.filterNot { it.id == active.id }, activeLayoutId = "model", isDirty = true)
        }
        zoomExtents()
    }

    private fun handleModifyToolSelect(tool: ModifyTool) {
        if (tool.isImmediateAction) {
            when (tool) {
                ModifyTool.ERASE, ModifyTool.DELETE -> eraseSelectedEntities()
                ModifyTool.EXPLODE -> applyDocumentChange("EXPLODE") { cur ->
                    val exploded = mutableListOf<CadEntity>()
                    var changed = false
                    for (e in cur.entities) {
                        if (e.isSelected) {
                            val parts = GeometryOperations.explode(e, cur.blocks)
                            if (parts.isNotEmpty()) { exploded.addAll(parts); changed = true } else exploded.add(e)
                        } else exploded.add(e)
                    }
                    if (!changed) null else cur.copy(entities = exploded, isDirty = true)
                }
                ModifyTool.JOIN -> applyDocumentChange("JOIN") { cur ->
                    val sel = cur.entities.filter { it.isSelected }
                    val joined = GeometryOperations.joinEntities(sel) ?: return@applyDocumentChange null
                    val selIds = sel.map { it.id }.toSet()
                    cur.copy(entities = cur.entities.filterNot { it.id in selIds } + joined, isDirty = true)
                }
                ModifyTool.UNDO -> performUndo()
                ModifyTool.REDO -> performRedo()
                else -> Unit
            }
        } else {
            if (tool == ModifyTool.LENGTHEN) {
                val input = JOptionPane.showInputDialog(this, "Lengthen delta (+/-):", toolConfig.lengthenDelta.toString())
                input?.toDoubleOrNull()?.let { toolConfig = toolConfig.copy(lengthenDelta = it) }
            }
            setActiveTool(ActiveTool.Modify(tool), "${tool.commandName}: Click canvas to apply")
        }
    }

    private fun handleCanvasTap(pt: Vec2, additiveSelect: Boolean) {
        if (activeTool is ActiveTool.Select) {
            val tol = max(1.0, 14.0 / viewport.zoom)
            val vis = visibleLayerSet()
            val hit = GeometryEngine.hitTest(pt, doc.entities, tol, doc.blocks, vis, spatialIndex)
            doc = doc.copy(entities = doc.entities.map { e ->
                when {
                    hit == null && !additiveSelect -> if (e.isSelected) e.copyCommon(isSelected = false) else e
                    hit != null && e.id == hit.id -> e.copyCommon(isSelected = if (additiveSelect) !e.isSelected else true)
                    !additiveSelect -> if (e.isSelected) e.copyCommon(isSelected = false) else e
                    else -> e
                }
            })
            refreshAllPanels()
            val count = doc.entities.count { it.isSelected }
            promptLabel.text = if (count > 0) "$count entity selected" else "Ready"
            canvasPanel.repaint()
            return
        }

        if (activeTool == ActiveTool.Draw(DrawTool.TEXT) || activeTool == ActiveTool.Draw(DrawTool.MTEXT)) {
            val isMt = activeTool == ActiveTool.Draw(DrawTool.MTEXT)
            val input = DesktopDialogs.showPlaceTextDialog(this, doc, isMultilineDefault = isMt) ?: return
            applyDocumentChange(if (input.isMultiline) "MTEXT" else "TEXT") { cur ->
                cur.copy(
                    entities = cur.entities + CadText(
                        layerName = cur.currentLayerName,
                        position = pt,
                        text = input.text,
                        height = input.height,
                        rotationDeg = input.rotationDeg,
                        textStyleName = input.styleName,
                        alignment = input.alignment,
                        isMultiline = input.isMultiline
                    ),
                    isDirty = true
                )
            }
            setActiveTool(ActiveTool.Select, "Placed ${if (input.isMultiline) "multiline " else ""}text")
            return
        }

        if (activeTool == ActiveTool.Draw(DrawTool.INSERT)) {
            val blkName = toolConfig.insertBlockName.takeIf { it in doc.blocks } ?: doc.blocks.keys.firstOrNull()
            if (blkName == null) {
                JOptionPane.showMessageDialog(this, "No blocks defined yet.", "Insert Block", JOptionPane.WARNING_MESSAGE)
                setActiveTool(ActiveTool.Select, "Ready")
                return
            }
            applyDocumentChange("INSERT $blkName") { cur ->
                val ref = CadBlockReference(
                    layerName = cur.currentLayerName,
                    blockName = blkName,
                    insertionPoint = pt,
                    scaleX = toolConfig.insertScale,
                    scaleY = toolConfig.insertScale,
                    rotationDeg = toolConfig.insertRotationDeg
                )
                cur.copy(entities = cur.entities + ref, isDirty = true)
            }
            setActiveTool(ActiveTool.Select, "Inserted block '$blkName'")
            return
        }

        val snapshotBefore = doc
        val tol = max(1.0, 14.0 / viewport.zoom)
        val preferPointOnly = activeSnap?.osnapType == OsnapType.ENDPOINT || activeSnap?.osnapType == OsnapType.INTERSECTION
        val outcome = CadToolExecutor.handlePointTap(
            activeTool = activeTool,
            point = pt,
            doc = doc,
            session = session,
            config = toolConfig,
            hitToleranceWorld = tol,
            preferPointOnly = preferPointOnly,
            spatialIndex = spatialIndex
        )
        session = outcome.nextSession
        val msg = outcome.measurement?.let { m -> "${m.title}: ${m.primaryValue} (${m.secondaryDetails})" } ?: outcome.promptMessage
        promptLabel.text = msg
        appendCommandLog(msg)
        outcome.updatedDocument?.let { nextDoc ->
            if (outcome.shouldCommitHistory) {
                undoManager.record(snapshotBefore, outcome.historyLabel ?: activeTool.displayName)
            }
            doc = nextDoc
            rebuildIndex()
            refreshAllPanels()
        }
        if (outcome.resetToSelect) {
            activeTool = ActiveTool.Select
            session = ToolSession()
        }
        canvasPanel.repaint()
    }

    private fun submitCommand(raw: String) {
        if (raw.isNotBlank()) appendCommandLog("> $raw")
        val steps = CommandProcessor.expandMacroSteps(raw, customization)
        for (step in steps) {
            executeSingleCommandStep(step)
        }
    }

    private fun executeSingleCommandStep(raw: String) {
        when (val parsed = CommandProcessor.parse(raw, session.collectedPoints.lastOrNull())) {
            is ParsedCliInput.SwitchTool -> {
                if (parsed.tool is ActiveTool.Draw) {
                    when (parsed.tool.tool) {
                        DrawTool.BLOCK -> {
                            val name = JOptionPane.showInputDialog(this, "Block Name:", "BLOCK_${doc.blocks.size + 1}")?.trim()
                            if (!name.isNullOrEmpty()) createBlockDefinitionFromSelection(name)
                            return
                        }
                        DrawTool.INSERT -> { promptInsertBlock(); return }
                        DrawTool.HATCH -> {
                            val hc = DesktopDialogs.showHatchConfigDialog(
                                this, toolConfig.hatchPatternName, toolConfig.hatchScale, toolConfig.hatchAngleDeg, toolConfig.hatchSolidFill
                            )
                            if (hc != null) {
                                toolConfig = toolConfig.copy(
                                    hatchPatternName = hc.patternName,
                                    hatchScale = hc.scale,
                                    hatchAngleDeg = hc.angleDeg,
                                    hatchSolidFill = hc.solidFill
                                )
                            }
                        }
                        DrawTool.MULTILINE -> {
                            val w = JOptionPane.showInputDialog(this, "Multiline Width:", toolConfig.multilineWidth.toString())
                            w?.toDoubleOrNull()?.coerceIn(0.5, 500.0)?.let { toolConfig = toolConfig.copy(multilineWidth = it) }
                        }
                        else -> Unit
                    }
                }
                if (parsed.tool is ActiveTool.Modify) {
                    handleModifyToolSelect(parsed.tool.tool)
                } else {
                    setActiveTool(parsed.tool, parsed.promptMessage)
                }
            }
            is ParsedCliInput.PointCoordinate -> handleCanvasTap(parsed.point, false)
            is ParsedCliInput.ScalarValue -> {
                val pts = session.collectedPoints
                val cur = cursorWorld
                if (pts.isNotEmpty() && cur != null) {
                    val dir = (cur - pts.last()).normalized()
                    handleCanvasTap(pts.last() + dir * parsed.value, false)
                }
            }
            ParsedCliInput.ConfirmFinish -> finishActiveTool()
            ParsedCliInput.ClosePolyline -> closeActivePolyline()
            ParsedCliInput.CancelTool -> cancelActiveTool()
            is ParsedCliInput.ZoomCommand -> when (parsed.mode) {
                "PREVIOUS" -> classicActions.zoomPrevious()
                else -> zoomExtents()
            }
            is ParsedCliInput.ToggleFlag -> {
                when (parsed.flag) {
                    "ORTHO" -> classicActions.toggleOrtho()
                    "GRID" -> classicActions.toggleGrid()
                    "OSNAP" -> classicActions.toggleOsnap()
                    "POLAR" -> classicActions.togglePolar()
                    "OTRACK" -> classicActions.toggleOtrack()
                    "LWT" -> classicActions.toggleLineweight()
                }
            }
            ParsedCliInput.SelectAll -> selectAllEntities()
            ParsedCliInput.DeselectAll -> deselectAllEntities()
            ParsedCliInput.SaveDrawing -> saveDrawingDialog(false)
            ParsedCliInput.OpenLayers -> openLayerManager()
            is ParsedCliInput.OpenDialog -> when (parsed.kind) {
                "LAYER" -> openLayerManager()
                "TEXTSTYLE" -> openTextStyleManager()
                "DIMSTYLE" -> openDimensionStyleManager()
                "UNITS" -> openUnitSettings()
                "DSETTINGS" -> openDraftingSettingsDialog()
                "CUSTOMIZE" -> openCustomizeWorkspace()
                "BLOCKS" -> classicActions.openBlocksManager()
                "EXPLORER" -> classicActions.openExplorerPanel()
                "DESIGNPROPS" -> classicActions.openDesignPropsPanel()
                "CUT_CLIP" -> cutSelection()
                "COPY_CLIP" -> copySelection()
                "PASTE_CLIP" -> pasteSelection()
                "PREVIEW" -> DesktopDialogs.showPlotPreviewDialog(this, doc)
                "FULLSCREEN" -> toggleFullScreenCanvas()
                "PROPERTIES" -> {
                    inspectorCollapsed = false
                    inspectorPanel.isVisible = true
                    inspectorPanel.selectTab(1)
                }
            }
            is ParsedCliInput.UndoCommand -> repeat(parsed.steps) { performUndo() }
            is ParsedCliInput.RedoCommand -> repeat(parsed.steps) { performRedo() }
            ParsedCliInput.Help -> showHelpDialog()
            is ParsedCliInput.Unknown -> {
                promptLabel.text = "Unknown command '${parsed.raw}'. Type HELP."
                appendCommandLog("Unknown command '${parsed.raw}'.")
            }
        }
    }

    private fun finishActiveTool() {
        val pts = session.collectedPoints
        when (activeTool) {
            ActiveTool.Draw(DrawTool.POLYLINE) -> if (pts.size >= 2) {
                applyDocumentChange("PLINE") { cur ->
                    cur.copy(entities = cur.entities + CadPolyline(layerName = cur.currentLayerName, points = pts, isClosed = false), isDirty = true)
                }
            }
            ActiveTool.Draw(DrawTool.MULTILINE) -> if (pts.size >= 2) {
                applyDocumentChange("MLINE") { cur ->
                    cur.copy(entities = cur.entities + CadMultiline(layerName = cur.currentLayerName, points = pts, width = toolConfig.multilineWidth, isClosed = false), isDirty = true)
                }
            }
            ActiveTool.Draw(DrawTool.HATCH) -> if (pts.size >= 3) {
                applyDocumentChange("HATCH") { cur ->
                    cur.copy(
                        entities = cur.entities + CadHatch(
                            layerName = cur.currentLayerName,
                            boundary = pts,
                            patternName = if (toolConfig.hatchSolidFill) "SOLID" else toolConfig.hatchPatternName,
                            scale = toolConfig.hatchScale,
                            angleDeg = toolConfig.hatchAngleDeg,
                            solidFill = toolConfig.hatchSolidFill
                        ),
                        isDirty = true
                    )
                }
            }
            ActiveTool.Draw(DrawTool.SPLINE) -> if (pts.size >= 3) {
                applyDocumentChange("SPLINE") { cur ->
                    cur.copy(entities = cur.entities + CadSpline(layerName = cur.currentLayerName, controlPoints = pts), isDirty = true)
                }
            }
            ActiveTool.Modify(ModifyTool.ALIGN) -> if (pts.size >= 2 && doc.entities.any { it.isSelected }) {
                val locked = LayerManagerService.lockedLayerNames(doc)
                val delta = pts[1] - pts[0]
                applyDocumentChange("ALIGN") { cur ->
                    val updated = GeometryOperations.updateAssociativeDimensions(
                        cur.entities.map { if (it.isSelected && it.layerName !in locked) GeometryOperations.translate(it, delta, newId = false) else it }
                    )
                    cur.copy(entities = updated, isDirty = true)
                }
            }
            ActiveTool.Dimensioning,
            ActiveTool.Dimension(DimensionType.LINEAR),
            ActiveTool.Dimension(DimensionType.ALIGNED) -> if (pts.size >= 2) {
                val p1 = pts[0]; val p2 = pts[1]
                val prefType = (activeTool as? ActiveTool.Dimension)?.type ?: DimensionType.ALIGNED
                val measurement = CadDimensioningEngine.measurePointsDistance(p1, p2, doc)
                val dim = CadDimensioningEngine.buildDimensionEntity(
                    p1 = p1, p2 = p2, placementPt = null, doc = doc,
                    preferredType = prefType, sourceEntityId = session.targetEntityIds.firstOrNull()
                )
                applyDocumentChange("DIM") { cur -> cur.copy(entities = cur.entities + dim, isDirty = true) }
                setActiveTool(ActiveTool.Select, "Dimension placed: ${measurement.formattedLength}")
                return
            }
            else -> Unit
        }
        setActiveTool(ActiveTool.Select, "Ready")
    }

    private fun closeActivePolyline() {
        val pts = session.collectedPoints
        if (activeTool == ActiveTool.Draw(DrawTool.POLYLINE) && pts.size >= 3) {
            applyDocumentChange("PLINE CLOSE") { cur ->
                cur.copy(entities = cur.entities + CadPolyline(layerName = cur.currentLayerName, points = pts, isClosed = true), isDirty = true)
            }
            setActiveTool(ActiveTool.Select, "Closed polyline created")
        } else if (activeTool == ActiveTool.Draw(DrawTool.MULTILINE) && pts.size >= 3) {
            applyDocumentChange("MLINE CLOSE") { cur ->
                cur.copy(entities = cur.entities + CadMultiline(layerName = cur.currentLayerName, points = pts, width = toolConfig.multilineWidth, isClosed = true), isDirty = true)
            }
            setActiveTool(ActiveTool.Select, "Closed multiline created")
        }
    }

    private fun cancelActiveTool() {
        session = ToolSession()
        activeTool = ActiveTool.Select
        activeSnap = null
        deselectAllEntities()
        promptLabel.text = "Ready"
    }

    private fun setActiveTool(tool: ActiveTool, msg: String) {
        activeTool = tool
        session = ToolSession()
        when (tool) {
            is ActiveTool.Draw -> lastCommandInput = tool.tool.commandName
            is ActiveTool.Modify -> lastCommandInput = tool.tool.commandName
            is ActiveTool.Dimension -> lastCommandInput = tool.type.commandName
            is ActiveTool.Dimensioning -> lastCommandInput = "DIM"
            is ActiveTool.Measure -> lastCommandInput = tool.tool.commandName
            else -> Unit
        }
        promptLabel.text = msg
        appendCommandLog(msg)
        canvasPanel.repaint()
    }

    private fun resolveWorldSnap(raw: Vec2): SnapResult {
        val tolWorld = max(0.5, snapSettings.snapAperturePx.toDouble() / viewport.zoom)
        return SnapEngine.resolveSnap(
            rawWorldPoint = raw,
            anchorPoint = session.collectedPoints.lastOrNull(),
            entities = doc.entities,
            blocks = doc.blocks,
            visibleLayerNames = visibleLayerSet(),
            snapSettings = snapSettings,
            snapToleranceWorld = tolWorld,
            spatialIndex = spatialIndex
        )
    }

    private fun visibleLayerSet(): Set<String> = LayerManagerService.visibleLayerNames(doc)

    private fun findSelectedGripAt(wp: Vec2): Pair<String, Int>? {
        val tol = max(1.0, 12.0 / viewport.zoom)
        for (entity in doc.entities) {
            if (!entity.isSelected) continue
            GeometryOperations.gripsOf(entity).forEachIndexed { idx, gp ->
                if (gp.distanceTo(wp) <= tol) return entity.id to idx
            }
        }
        return null
    }

    private fun selectByBox(a: Vec2, b: Vec2, additive: Boolean) {
        val hitIds = GeometryEngine.selectByRect(a, b, doc.entities, doc.blocks, visibleLayerSet(), spatialIndex)
        doc = doc.copy(entities = doc.entities.map { e ->
            when {
                e.id in hitIds -> e.copyCommon(isSelected = true)
                additive -> e
                else -> if (e.isSelected) e.copyCommon(isSelected = false) else e
            }
        })
        refreshAllPanels()
        promptLabel.text = "${doc.entities.count { it.isSelected }} entity selected"
    }

    private fun selectAllEntities() {
        val vis = visibleLayerSet()
        doc = doc.copy(entities = doc.entities.map { if (it.layerName in vis) it.copyCommon(isSelected = true) else it })
        refreshAllPanels()
        canvasPanel.repaint()
    }

    private fun deselectAllEntities() {
        doc = doc.copy(entities = doc.entities.map { if (it.isSelected) it.copyCommon(isSelected = false) else it })
        refreshAllPanels()
        canvasPanel.repaint()
    }

    private fun eraseSelectedEntities() {
        val locked = LayerManagerService.lockedLayerNames(doc)
        val removedCount = doc.entities.count { it.isSelected && it.layerName !in locked }
        if (removedCount == 0) return
        applyDocumentChange("ERASE") { cur ->
            cur.copy(entities = cur.entities.filterNot { it.isSelected && it.layerName !in locked }, isDirty = true)
        }
        promptLabel.text = "Erased $removedCount entity(s)"
    }

    private fun applyDocumentChange(label: String, transform: (CadDocument) -> CadDocument?) {
        val next = transform(doc) ?: return
        undoManager.record(doc, label)
        doc = next
        rebuildIndex()
        refreshAllPanels()
        canvasPanel.repaint()
    }

    private fun performUndo() {
        val res = undoManager.undo(doc) ?: run { promptLabel.text = "Nothing to undo"; return }
        doc = res.document
        rebuildIndex()
        refreshAllPanels()
        promptLabel.text = "Undid: ${res.actionLabel}"
        appendCommandLog("Undid: ${res.actionLabel}")
        canvasPanel.repaint()
    }

    private fun performRedo() {
        val res = undoManager.redo(doc) ?: run { promptLabel.text = "Nothing to redo"; return }
        doc = res.document
        rebuildIndex()
        refreshAllPanels()
        promptLabel.text = "Redid: ${res.actionLabel}"
        appendCommandLog("Redid: ${res.actionLabel}")
        canvasPanel.repaint()
    }

    private fun loadDocument(newDoc: CadDocument) {
        doc = newDoc
        undoManager.clear()
        session = ToolSession()
        activeTool = ActiveTool.Select
        rebuildIndex()
        refreshAllPanels()
        refreshStatusFlags()
        zoomExtents()
        appendCommandLog("Loaded '${newDoc.name}' (${newDoc.entities.size} entities).")
    }

    private fun rebuildIndex() {
        spatialIndex = CadSpatialIndex.build(doc.entities, doc.blocks)
    }

    private fun zoomExtents() {
        val b = GeometryEngine.boundsOfAll(doc.entities, doc.blocks)
        viewport = viewport.zoomToBounds(b, 0.85)
        canvasPanel.repaint()
    }

    private fun updateCoordinateHud(wp: Vec2) {
        val fx = CadFormatter.formatLength(wp.x, doc.units, doc.unitFormat, 2, includeUnitSuffix = false)
        val fy = CadFormatter.formatLength(wp.y, doc.units, doc.unitFormat, 2, includeUnitSuffix = false)
        val tag = activeSnap?.osnapType?.shortCode?.let { " [$it]" } ?: ""
        coordsLabel.text = "X: $fx  Y: $fy ${doc.units.shortLabel}$tag"
    }

    private fun refreshStatusFlags() {
        fun styleFlag(btn: JButton, active: Boolean) {
            btn.background = if (active) Color(0x00, 0x5B, 0x6E) else DesktopTheme.BG_ELEVATED
            btn.foreground = if (active) DesktopTheme.ACCENT_CYAN else DesktopTheme.TEXT_MUTED
        }
        styleFlag(osnapBtn, snapSettings.osnapEnabled)
        styleFlag(gridBtn, snapSettings.gridVisible)
        styleFlag(gsnapBtn, snapSettings.gridSnapEnabled)
        styleFlag(orthoBtn, snapSettings.orthoMode)
        styleFlag(polarBtn, snapSettings.polarTracking)
        styleFlag(otrackBtn, snapSettings.osnapTrackingEnabled)
        styleFlag(lwtBtn, snapSettings.showLineweights)
        styleFlag(dynBtn, snapSettings.dynamicInput)
        unitBtn.text = "${doc.units.shortLabel} (${doc.unitFormat.label})"
    }

    private fun refreshAllPanels() {
        val dirtyMark = if (doc.isDirty) "*" else ""
        title = "Mobile CAD | ${doc.name}$dirtyMark"
        titleStripDocLabel.text = "Mobile CAD | ${doc.name}$dirtyMark"
        titleStripMetaLabel.text = "Space: ${doc.activeLayout.name}  •  Layer: ${doc.currentLayerName}  •  Entities: ${doc.entities.size}"

        layerComboModel.removeAllElements()
        doc.layers.forEach { layerComboModel.addElement(it.name) }
        layerComboModel.selectedItem = doc.currentLayerName

        inspectorPanel.refresh(doc, doc.entities.filter { it.isSelected })
        DesktopClassicChrome.populateLayoutTabsBar(layoutTabsPanel, doc, classicActions)
    }

    private fun appendCommandLog(line: String) {
        if (line.isBlank()) return
        val existing = commandHistoryArea.text
        val nextLines = (existing.lines().filter { it.isNotEmpty() } + line).takeLast(60)
        commandHistoryArea.text = nextLines.joinToString("\n")
        commandHistoryArea.caretPosition = commandHistoryArea.document.length
    }

    private fun showHelpDialog() {
        JOptionPane.showMessageDialog(
            this,
            "DRAW: L (Line), PL (Polyline), XL (XLine), RAY, ML (Multiline), C (Circle), A (Arc), EL (Ellipse), REC, POL, SPL, PO, H (Hatch), BO (Boundary), T (Text), MT (MText), B (Block), I (Insert)\n" +
                "MODIFY: M, CO, RO, SC, MI, O, TR, EX, F, CHA, S (Stretch), BR (Break), J (Join), X (Explode), AR, AL (Align), LEN (Lengthen), E (Erase)\n" +
                "DIM & TOOLS: DIM, DLI, DAL, DAN, DRA, DDI, DAR, DCO, DBA, DOR, LE, MLE, DST, LA, ST, UN, DS, CUI, ZE, ZP, PRE, FS",
            "Mobile CAD Command Reference",
            JOptionPane.INFORMATION_MESSAGE
        )
    }

    private fun openLayerManager() {
        DesktopDialogs.showLayerManagerDialog(this, doc) { newLayers, currentName ->
            applyDocumentChange("LAYER") { cur -> cur.copy(layers = newLayers, currentLayerName = currentName, isDirty = true) }
        }
    }

    private fun openDraftingSettingsDialog() {
        DesktopDialogs.showDraftingSettingsDialog(this, snapSettings) { next ->
            snapSettings = next
            refreshStatusFlags()
            canvasPanel.repaint()
        }
    }

    private fun openTextStyleManager() {
        DesktopDialogs.showTextStyleDialog(this, doc) { styles, currentName ->
            applyDocumentChange("STYLE") { cur -> cur.copy(textStyles = styles, currentTextStyleName = currentName, isDirty = true) }
        }
    }

    private fun openDimensionStyleManager() {
        DesktopDialogs.showDimensionStyleDialog(this, doc) { style ->
            applyDocumentChange("DIMSTYLE") { cur -> cur.copy(dimensionStyle = style, isDirty = true) }
        }
    }

    private fun openCustomizeWorkspace() {
        DesktopDialogs.showCustomizeWorkspaceDialog(this, customization) { updated ->
            customization = updated
            desktopPrefs.put("cui_config_v1", updated.encode())
            rebuildQuickAccessBar()
            rebuildLeftToolbars()
            canvasPanel.repaint()
            promptLabel.text = "Workspace CUI updated"
        }
    }

    private fun openUnitSettings() {
        DesktopDialogs.showUnitSettingsDialog(this, doc) { newUnits, newFmt, newAngFmt, newAngPrec, cw, scaleExisting ->
            val oldUnits = doc.units
            val factor = oldUnits.mmFactor / newUnits.mmFactor
            applyDocumentChange("UNITS") { cur ->
                val scaledEntities = if (scaleExisting && kotlin.math.abs(factor - 1.0) > 1e-6) {
                    cur.entities.map { GeometryOperations.scale(it, Vec2.ZERO, factor, newId = false) }
                } else cur.entities
                cur.copy(
                    units = newUnits,
                    unitFormat = newFmt,
                    angleFormat = newAngFmt,
                    anglePrecision = newAngPrec,
                    angleClockwise = cw,
                    dimensionStyle = cur.dimensionStyle.copy(units = newUnits),
                    entities = scaledEntities,
                    isDirty = true
                )
            }
            if (scaleExisting && kotlin.math.abs(factor - 1.0) > 1e-6) zoomExtents()
            refreshStatusFlags()
        }
    }

    private fun openDrawingDialog() {
        val fc = JFileChooser().apply {
            fileFilter = FileNameExtensionFilter("CAD Drawings (*.dwg, *.dxf, *.cadmaster)", "dwg", "dxf", "cadmaster")
        }
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return
        val file = fc.selectedFile
        try {
            val bytes = file.readBytes()
            val hasDwgHeader = bytes.size >= 6 &&
                bytes[0] == 'A'.code.toByte() &&
                bytes[1] == 'C'.code.toByte() &&
                bytes[2] == '1'.code.toByte() &&
                bytes[3] == '0'.code.toByte()
            val isCadMaster = file.extension.equals("cadmaster", true) || CadMasterCodec.isCadMasterPayload(bytes)
            val isAsciiDxf = DwgEngine.isAsciiDxfPayload(bytes)

            val loaded: CadDocument = when {
                isCadMaster -> {
                    bytes.inputStream().use { input -> CadMasterCodec.read(input, file.nameWithoutExtension) }
                }
                (file.extension.equals("dwg", true) || hasDwgHeader) && !isAsciiDxf -> {
                    bytes.inputStream().use { input ->
                        when (val res = DwgEngine.readDwg(input, file.nameWithoutExtension)) {
                            is DwgOperationResult.Success -> res.document
                            is DwgOperationResult.UnsupportedBinaryDwg -> {
                                JOptionPane.showMessageDialog(this, res.diagnosticMessage, "DWG Notice (${res.detectedVersion})", JOptionPane.WARNING_MESSAGE)
                                return
                            }
                        }
                    }
                }
                else -> {
                    bytes.inputStream().use { input -> DxfParser.parse(input, file.nameWithoutExtension) }
                        .let { parsed ->
                            if (file.extension.equals("dwg", true)) parsed.copy(sourceFormat = CadSourceFormat.DWG) else parsed
                        }
                }
            }
            savedFile = file
            loadDocument(loaded)
        } catch (ex: Exception) {
            JOptionPane.showMessageDialog(this, "Failed to open drawing:\n${ex.message}", "Open Error", JOptionPane.ERROR_MESSAGE)
        }
    }

    private fun saveDrawingDialog(saveAs: Boolean) {
        val target = if (!saveAs && savedFile != null && (
                savedFile!!.extension.equals("cadmaster", true) ||
                    savedFile!!.extension.equals("dxf", true) ||
                    savedFile!!.extension.equals("dwg", true)
                )
        ) {
            savedFile!!
        } else {
            val defaultExt = when (doc.sourceFormat) {
                CadSourceFormat.DWG -> "dwg"
                CadSourceFormat.DXF -> "dxf"
                else -> "cadmaster"
            }
            val fc = JFileChooser().apply {
                selectedFile = savedFile ?: File("${doc.name}.$defaultExt")
                val dwgFilter = FileNameExtensionFilter("AutoCAD Binary DWG (*.dwg)", "dwg")
                val mcadFilter = FileNameExtensionFilter("Mobile CAD Project (*.cadmaster)", "cadmaster")
                val dxfFilter = FileNameExtensionFilter("AutoCAD DXF (*.dxf)", "dxf")
                addChoosableFileFilter(dwgFilter)
                addChoosableFileFilter(mcadFilter)
                addChoosableFileFilter(dxfFilter)
                fileFilter = when (doc.sourceFormat) {
                    CadSourceFormat.DWG -> dwgFilter
                    CadSourceFormat.DXF -> dxfFilter
                    else -> mcadFilter
                }
            }
            if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return
            var f = fc.selectedFile
            val desc = fc.fileFilter?.description.orEmpty()
            val wantsDwg = desc.contains("DWG", ignoreCase = true)
            val wantsDxf = desc.contains("DXF", ignoreCase = true)
            if (!f.name.endsWith(".cadmaster", true) && !f.name.endsWith(".dxf", true) && !f.name.endsWith(".dwg", true)) {
                val chosenExt = when {
                    wantsDwg -> "dwg"
                    wantsDxf -> "dxf"
                    else -> defaultExt
                }
                f = File(f.parentFile, "${f.name}.$chosenExt")
            }
            f
        }
        FileOutputStream(target).use { out ->
            when {
                target.extension.equals("dwg", true) -> DwgEngine.writeDwg(doc, out)
                target.extension.equals("cadmaster", true) -> CadMasterCodec.write(doc, out)
                else -> DxfWriter.write(doc, out)
            }
        }
        savedFile = target
        val savedFormat = when (target.extension.lowercase()) {
            "dwg" -> CadSourceFormat.DWG
            "dxf" -> CadSourceFormat.DXF
            else -> CadSourceFormat.CADMASTER
        }
        doc = doc.copy(sourceFormat = savedFormat, isDirty = false)
        refreshAllPanels()
        promptLabel.text = "Saved ${target.name}"
        appendCommandLog("Saved ${target.absolutePath}")
    }

    private fun exportWithSettingsDialog() {
        DesktopDialogs.showExportConfigDialog(this, doc) { cfg ->
            val ext = cfg.format.extension
            val fc = JFileChooser().apply {
                selectedFile = File("${doc.name}.$ext")
                fileFilter = FileNameExtensionFilter("${cfg.format.label} (*.$ext)", ext)
            }
            if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return@showExportConfigDialog
            var f = fc.selectedFile
            if (!f.name.endsWith(".$ext", true)) f = File(f.parentFile, "${f.name}.$ext")
            try {
                DesktopRenderer.exportDocument(doc, f, cfg)
                promptLabel.text = "Exported ${f.name} (${cfg.summaryDescription()})"
                appendCommandLog("Exported ${f.name}")
            } catch (ex: Exception) {
                JOptionPane.showMessageDialog(this, "Export failed:\n${ex.message}", "Export Error", JOptionPane.ERROR_MESSAGE)
            }
        }
    }
}

fun main() {
    System.setProperty("sun.java2d.translaccel", "true")
    System.setProperty("sun.java2d.ddscale", "true")
    System.setProperty("sun.java2d.d3d", "true")
    SwingUtilities.invokeLater {
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName())
        } catch (_: Exception) {
        }
        MobileCadFrame().isVisible = true
    }
}
