package com.example.desktop

import com.example.cad.engine.ActiveTool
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
import com.example.cad.io.DwgEngine
import com.example.cad.io.DwgOperationResult
import com.example.cad.io.DxfParser
import com.example.cad.io.DxfWriter
import com.example.cad.io.SampleDrawings
import com.example.cad.model.AciColors
import com.example.cad.model.CadDocument
import com.example.cad.model.CadEntity
import com.example.cad.model.CadEntity.*
import com.example.cad.model.CadLayer
import com.example.cad.model.CadLineType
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
import java.awt.GridLayout
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.Point
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.prefs.Preferences
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.DefaultComboBoxModel
import javax.swing.DefaultListModel
import javax.swing.JButton
import javax.swing.JComboBox
import javax.swing.JFileChooser
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JList
import javax.swing.JMenu
import javax.swing.JMenuBar
import javax.swing.JMenuItem
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTabbedPane
import javax.swing.JTextField
import javax.swing.SwingUtilities
import javax.swing.UIManager
import javax.swing.filechooser.FileNameExtensionFilter
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

class MobileCadFrame : JFrame("MOBILE CAD — Windows Desktop Edition") {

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

    private var viewport: DesktopViewport = DesktopViewport(viewWidthPx = 1000.0, viewHeightPx = 680.0)
    private var cursorWorld: Vec2? = null
    private var activeSnap: SnapResult? = null
    private var rectDrag: Pair<Vec2, Vec2>? = null
    private var isFullScreenCanvas: Boolean = false
    private var savedFile: File? = null

    private val promptLabel = DesktopTheme.label("Ready — Select objects or pick a drawing tool", bold = true).apply {
        foreground = DesktopTheme.ACCENT_CYAN
    }
    private val coordsLabel = DesktopTheme.label("0.00, 0.00").apply {
        font = Font(Font.MONOSPACED, Font.PLAIN, 12)
        foreground = DesktopTheme.TEXT_PRIMARY
    }
    private val commandField = DesktopTheme.textField("", 28).apply {
        font = Font(Font.MONOSPACED, Font.PLAIN, 13)
    }

    private val layerComboModel = DefaultComboBoxModel<String>()
    private val layerQuickCombo = JComboBox(layerComboModel).apply {
        background = DesktopTheme.BG_ELEVATED
        foreground = DesktopTheme.TEXT_PRIMARY
    }

    private val propsBody = JPanel().apply { DesktopTheme.stylePanel(this) }
    private val layerSideModel = DefaultListModel<String>()
    private val layerSideList = JList(layerSideModel).apply {
        background = DesktopTheme.BG_BASE
        foreground = DesktopTheme.TEXT_PRIMARY
    }

    private lateinit var railPanel: JPanel
    private lateinit var leftToolRail: JScrollPane
    private lateinit var rightInspector: JTabbedPane
    private lateinit var topToolbar: JPanel
    private lateinit var quickAccessPanel: JPanel
    private lateinit var bottomBar: JPanel
    private lateinit var fullScreenExitFloat: JButton
    private lateinit var osnapBtn: JButton
    private lateinit var gridBtn: JButton
    private lateinit var gsnapBtn: JButton
    private lateinit var orthoBtn: JButton
    private lateinit var polarBtn: JButton
    private lateinit var unitBtn: JButton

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
                                viewport = viewport.zoomToBounds(
                                    com.example.cad.model.Bounds2D.fromPoints(listOf(drag.first, drag.second)),
                                    0.92
                                )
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
                        if (e.clickCount >= 2 && (activeTool == ActiveTool.Draw(DrawTool.POLYLINE) || activeTool == ActiveTool.Draw(DrawTool.SPLINE))) {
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
                            doc = doc.copy(entities = doc.entities.map { if (it.id == target.id) moved else it }, isDirty = true)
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
                    Locale.US,
                    "%s • %d FPS (%.1fms) • %d/%d",
                    modeStr,
                    smoothedFps,
                    drawMs,
                    DesktopRenderer.lastRenderedVisibleCount,
                    doc.entities.size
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

        buildMenuBar()
        buildToolbarsAndDocks()
        refreshLayerUi()
        refreshPropertiesPanel()
        refreshStatusFlags()
        setupKeyboardShortcuts()

        setSize(1340, 860)
        setLocationRelativeTo(null)
        SwingUtilities.invokeLater { zoomExtents() }
    }

    private fun buildMenuBar() {
        val bar = JMenuBar().apply {
            background = DesktopTheme.BG_PANEL
            border = BorderFactory.createMatteBorder(0, 0, 1, 0, DesktopTheme.BORDER)
        }

        fun menu(title: String, builder: JMenu.() -> Unit): JMenu {
            return JMenu(title).apply {
                foreground = DesktopTheme.TEXT_PRIMARY
                builder()
            }
        }

        fun item(title: String, action: () -> Unit): JMenuItem {
            return JMenuItem(title).apply { addActionListener { action() } }
        }

        bar.add(menu("File") {
            add(item("New Blank Drawing") { loadDocument(SampleDrawings.blankDrawing("Drawing1")) })
            add(item("Sample: Studio Floor Plan") { loadDocument(SampleDrawings.architecturalStudioFloorPlan()) })
            add(item("Sample: Mechanical Bracket") { loadDocument(SampleDrawings.mechanicalGearBracket()) })
            addSeparator()
            add(item("Open DXF / DWG... (Ctrl+O)") { openDrawingDialog() })
            add(item("Save DXF... (Ctrl+S)") { saveDxfDialog() })
            add(item("Export with Settings (PDF / SVG / PNG)...") { exportWithSettingsDialog() })
            add(item("Quick Export SVG...") { exportSvgDialog() })
            add(item("Quick Export PNG...") { exportPngDialog() })
            addSeparator()
            add(item("Plot Preview... (Ctrl+P)") { DesktopDialogs.showPlotPreviewDialog(this@MobileCadFrame, doc) })
        })

        bar.add(menu("Edit") {
            add(item("Undo (Ctrl+Z)") { performUndo() })
            add(item("Redo (Ctrl+Y)") { performRedo() })
            addSeparator()
            add(item("Select All (Ctrl+A)") { selectAllEntities() })
            add(item("Deselect All (Esc)") { deselectAllEntities() })
            add(item("Erase Selected (Del)") { eraseSelectedEntities() })
        })

        bar.add(menu("View") {
            add(item("Zoom Extents (Z E)") { zoomExtents() })
            add(item("Zoom Previous (Z P)") { viewport = viewport.zoomPrevious(); canvasPanel.repaint() })
            add(item("Zoom Window (Z W)") { setActiveTool(ActiveTool.ZoomWindow, "Drag window to zoom") })
            addSeparator()
            add(item("Toggle Full Screen Canvas (F11)") { toggleFullScreenCanvas() })
            addSeparator()
            CanvasBackgroundTheme.entries.forEach { t ->
                add(item("Theme: ${t.label}") {
                    bgTheme = t
                    canvasPanel.repaint()
                })
            }
        })

        bar.add(menu("Drafting") {
            add(item("Layer Properties Manager... (LA)") { openLayerManager() })
            add(item("Drafting Settings & OSNAP... (DS)") { openDraftingSettings() })
            add(item("Text Style Manager... (ST)") { openTextStyleManager() })
            add(item("Dimension Style Manager... (DST)") { openDimensionStyleManager() })
            add(item("Drawing Units... (UN)") { openUnitSettings() })
            addSeparator()
            add(item("Customize Tools, Shortcuts & GPU... (CUI)") { openCustomizeWorkspace() })
        })

        jMenuBar = bar
    }

    private fun buildToolbarsAndDocks() {
        val mainButtonsRow = JPanel(FlowLayout(FlowLayout.LEFT, 6, 5)).apply {
            DesktopTheme.stylePanel(this, DesktopTheme.BG_PANEL)
            add(DesktopTheme.button("Open DXF/DWG").apply { addActionListener { openDrawingDialog() } })
            add(DesktopTheme.button("Save DXF").apply { addActionListener { saveDxfDialog() } })
            add(DesktopTheme.button("Undo").apply { addActionListener { performUndo() } })
            add(DesktopTheme.button("Redo").apply { addActionListener { performRedo() } })
            add(Box.createHorizontalStrut(6))
            add(DesktopTheme.label("Layer:", muted = true))
            layerQuickCombo.preferredSize = Dimension(145, 28)
            layerQuickCombo.addActionListener {
                val sel = layerQuickCombo.selectedItem as? String ?: return@addActionListener
                if (!sel.equals(doc.currentLayerName, true)) {
                    doc = doc.copy(currentLayerName = sel)
                }
            }
            add(layerQuickCombo)
            add(DesktopTheme.button("Layers...").apply { addActionListener { openLayerManager() } })
            add(DesktopTheme.button("Text Styles").apply { addActionListener { openTextStyleManager() } })
            add(DesktopTheme.button("Dim Style").apply { addActionListener { openDimensionStyleManager() } })
            add(DesktopTheme.button("Units").apply { addActionListener { openUnitSettings() } })
            add(DesktopTheme.button("Zoom Fit").apply { addActionListener { zoomExtents() } })
            add(DesktopTheme.button("Plot Preview", accent = true).apply { addActionListener { DesktopDialogs.showPlotPreviewDialog(this@MobileCadFrame, doc) } })
            add(DesktopTheme.button("Full Screen").apply { addActionListener { toggleFullScreenCanvas() } })
            add(DesktopTheme.button("Customize (CUI)").apply { addActionListener { openCustomizeWorkspace() } })
        }

        quickAccessPanel = JPanel(FlowLayout(FlowLayout.LEFT, 5, 3)).apply {
            DesktopTheme.stylePanel(this, DesktopTheme.BG_BASE)
            border = BorderFactory.createMatteBorder(1, 0, 0, 0, DesktopTheme.BORDER)
        }

        topToolbar = JPanel(BorderLayout()).apply {
            DesktopTheme.stylePanel(this, DesktopTheme.BG_PANEL)
            border = BorderFactory.createMatteBorder(0, 0, 1, 0, DesktopTheme.BORDER)
            add(mainButtonsRow, BorderLayout.NORTH)
            add(quickAccessPanel, BorderLayout.SOUTH)
        }

        railPanel = JPanel().apply {
            layout = GridLayout(0, 1, 4, 4)
            DesktopTheme.stylePanel(this, DesktopTheme.BG_PANEL)
            border = BorderFactory.createEmptyBorder(6, 6, 6, 6)
        }
        rebuildCustomizedToolbars()
        leftToolRail = JScrollPane(railPanel).apply {
            preferredSize = Dimension(150, 600)
            border = BorderFactory.createMatteBorder(0, 0, 0, 1, DesktopTheme.BORDER)
            verticalScrollBar.unitIncrement = 16
        }

        // Right inspector dock: Properties + Layers
        layerSideList.addListSelectionListener { e ->
            if (!e.valueIsAdjusting) {
                layerSideList.selectedValue?.let { sel ->
                    doc = doc.copy(currentLayerName = sel)
                    layerQuickCombo.selectedItem = sel
                }
            }
        }
        val layersDock = JPanel(BorderLayout(4, 6)).apply {
            DesktopTheme.stylePanel(this, DesktopTheme.BG_PANEL)
            border = BorderFactory.createEmptyBorder(8, 8, 8, 8)
            add(JScrollPane(layerSideList), BorderLayout.CENTER)
            add(DesktopTheme.button("Open Full Layer Manager...", accent = true).apply {
                addActionListener { openLayerManager() }
            }, BorderLayout.SOUTH)
        }
        val propsScroll = JScrollPane(propsBody).apply { border = null }
        rightInspector = JTabbedPane().apply {
            preferredSize = Dimension(255, 600)
            background = DesktopTheme.BG_PANEL
            foreground = DesktopTheme.TEXT_PRIMARY
            addTab("Properties", propsScroll)
            addTab("Layers", layersDock)
        }

        // Bottom Command Line + CAD Status Bar
        commandField.addActionListener {
            val raw = commandField.text
            commandField.text = ""
            submitCommand(raw)
        }
        val cliRow = JPanel(BorderLayout(8, 4)).apply {
            DesktopTheme.stylePanel(this, DesktopTheme.BG_BASE)
            border = BorderFactory.createEmptyBorder(5, 8, 5, 8)
            val leftLbl = DesktopTheme.label("CMD:", bold = true).apply { foreground = DesktopTheme.ACCENT_AMBER }
            val rightBtns = JPanel(FlowLayout(FlowLayout.RIGHT, 4, 0)).apply {
                DesktopTheme.stylePanel(this, DesktopTheme.BG_BASE)
                add(DesktopTheme.button("Done").apply { addActionListener { finishActiveTool() } })
                add(DesktopTheme.button("Esc").apply { addActionListener { cancelActiveTool() } })
            }
            add(leftLbl, BorderLayout.WEST)
            add(commandField, BorderLayout.CENTER)
            add(rightBtns, BorderLayout.EAST)
        }

        osnapBtn = DesktopTheme.button("OSNAP").apply { addActionListener { snapSettings = snapSettings.copy(osnapEnabled = !snapSettings.osnapEnabled); refreshStatusFlags() } }
        gridBtn = DesktopTheme.button("GRID").apply { addActionListener { snapSettings = snapSettings.copy(gridVisible = !snapSettings.gridVisible); refreshStatusFlags(); canvasPanel.repaint() } }
        gsnapBtn = DesktopTheme.button("SNAP").apply { addActionListener { snapSettings = snapSettings.copy(gridSnapEnabled = !snapSettings.gridSnapEnabled); refreshStatusFlags() } }
        orthoBtn = DesktopTheme.button("ORTHO").apply { addActionListener { snapSettings = snapSettings.copy(orthoMode = !snapSettings.orthoMode); refreshStatusFlags() } }
        polarBtn = DesktopTheme.button("POLAR").apply { addActionListener { snapSettings = snapSettings.copy(polarTracking = !snapSettings.polarTracking); refreshStatusFlags() } }
        unitBtn = DesktopTheme.button("mm").apply { addActionListener { openUnitSettings() } }

        val statusRow = JPanel(BorderLayout(8, 0)).apply {
            DesktopTheme.stylePanel(this, DesktopTheme.BG_PANEL)
            border = BorderFactory.createEmptyBorder(4, 8, 4, 8)
            val flags = JPanel(FlowLayout(FlowLayout.LEFT, 4, 0)).apply {
                DesktopTheme.stylePanel(this, DesktopTheme.BG_PANEL)
                add(osnapBtn); add(gridBtn); add(gsnapBtn); add(orthoBtn); add(polarBtn)
                add(DesktopTheme.button("DSET...").apply { addActionListener { openDraftingSettings() } })
                add(unitBtn)
            }
            add(promptLabel, BorderLayout.WEST)
            add(flags, BorderLayout.CENTER)
            add(coordsLabel, BorderLayout.EAST)
        }

        bottomBar = JPanel(BorderLayout()).apply {
            DesktopTheme.stylePanel(this, DesktopTheme.BG_BASE)
            border = BorderFactory.createMatteBorder(1, 0, 0, 0, DesktopTheme.BORDER)
            add(cliRow, BorderLayout.NORTH)
            add(statusRow, BorderLayout.SOUTH)
        }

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

        add(topToolbar, BorderLayout.NORTH)
        add(leftToolRail, BorderLayout.WEST)
        add(canvasPanel, BorderLayout.CENTER)
        add(rightInspector, BorderLayout.EAST)
        add(bottomBar, BorderLayout.SOUTH)
    }

    private fun setupKeyboardShortcuts() {
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(KeyEventDispatcher { e ->
            if (e.id != KeyEvent.KEY_PRESSED) return@KeyEventDispatcher false
            val textFocused = KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner is JTextField
            val keyName = DesktopDialogs.desktopKeyCodeToName(e.keyCode) ?: return@KeyEventDispatcher false
            val ctrl = e.isControlDown
            val shift = e.isShiftDown
            val alt = e.isAltDown
            val isFuncOrMod = ctrl || alt || keyName.startsWith("F") || keyName == "ESC"
            if (textFocused && !isFuncOrMod) return@KeyEventDispatcher false
            val matched = customization.findMatchingShortcut(keyName, ctrl, shift, alt)
            if (matched != null) {
                return@KeyEventDispatcher executeShortcutAction(matched.actionId)
            }
            if (ctrl && keyName == "O") {
                openDrawingDialog()
                return@KeyEventDispatcher true
            }
            false
        })
    }

    private fun executeShortcutAction(actionId: String): Boolean {
        when (actionId) {
            "act:UNDO" -> performUndo()
            "act:REDO" -> performRedo()
            "act:SAVE" -> saveDxfDialog()
            "act:SELECT_ALL" -> selectAllEntities()
            "act:DESELECT" -> deselectAllEntities()
            "act:ERASE" -> eraseSelectedEntities()
            "act:CANCEL" -> {
                if (isFullScreenCanvas) toggleFullScreenCanvas() else cancelActiveTool()
            }
            "act:FINISH" -> finishActiveTool()
            "act:REPEAT_LAST" -> submitCommand(lastCommandInput)
            "act:OSNAP" -> { snapSettings = snapSettings.copy(osnapEnabled = !snapSettings.osnapEnabled); refreshStatusFlags() }
            "act:GRID" -> { snapSettings = snapSettings.copy(gridVisible = !snapSettings.gridVisible); refreshStatusFlags(); canvasPanel.repaint() }
            "act:ORTHO" -> { snapSettings = snapSettings.copy(orthoMode = !snapSettings.orthoMode); refreshStatusFlags() }
            "act:GRIDSNAP" -> { snapSettings = snapSettings.copy(gridSnapEnabled = !snapSettings.gridSnapEnabled); refreshStatusFlags() }
            "act:POLAR" -> { snapSettings = snapSettings.copy(polarTracking = !snapSettings.polarTracking); refreshStatusFlags() }
            "act:FULLSCREEN" -> toggleFullScreenCanvas()
            "act:PLOT_PREVIEW" -> DesktopDialogs.showPlotPreviewDialog(this, doc)
            "act:ZOOM_EXTENTS" -> zoomExtents()
            "dlg:LAYERS" -> openLayerManager()
            "dlg:DSETTINGS" -> openDraftingSettings()
            "dlg:TEXTSTYLE" -> openTextStyleManager()
            "dlg:DIMSTYLE" -> openDimensionStyleManager()
            "dlg:UNITS" -> openUnitSettings()
            "dlg:CUSTOMIZE" -> openCustomizeWorkspace()
            else -> {
                if (actionId.startsWith("tool:")) {
                    submitCommand(actionId.substringAfterLast(':'))
                } else if (actionId.startsWith("macro:")) {
                    submitCommand(actionId.removePrefix("macro:"))
                } else {
                    return false
                }
            }
        }
        return true
    }

    private fun rebuildCustomizedToolbars() {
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

        railPanel.removeAll()
        fun addSection(title: String) {
            railPanel.add(DesktopTheme.label(title, muted = true, bold = true).apply {
                font = font.deriveFont(10f)
            })
        }
        addSection("NAVIGATION")
        railPanel.add(DesktopTheme.button("Select").apply { addActionListener { setActiveTool(ActiveTool.Select, "SELECT: Click object or drag Window/Crossing box") } })
        railPanel.add(DesktopTheme.button("Pan").apply { addActionListener { setActiveTool(ActiveTool.Pan, "PAN: Drag canvas") } })

        val drawPrefs = customization.orderedToolsForCategory("DRAW")
        if (drawPrefs.isNotEmpty()) {
            addSection("DRAW")
            drawPrefs.forEach { pref ->
                railPanel.add(DesktopTheme.button(pref.effectiveLabel).apply {
                    addActionListener { submitCommand(pref.commandTrigger) }
                })
            }
        }
        val modPrefs = customization.orderedToolsForCategory("MODIFY")
        if (modPrefs.isNotEmpty()) {
            addSection("MODIFY")
            modPrefs.forEach { pref ->
                railPanel.add(DesktopTheme.button(pref.effectiveLabel).apply {
                    addActionListener { submitCommand(pref.commandTrigger) }
                })
            }
        }
        val dimPrefs = customization.orderedToolsForCategory("DIMENSION")
        if (dimPrefs.isNotEmpty()) {
            addSection("DIMENSION")
            dimPrefs.forEach { pref ->
                railPanel.add(DesktopTheme.button(pref.effectiveLabel).apply {
                    addActionListener { submitCommand(pref.commandTrigger) }
                })
            }
        }
        val measPrefs = customization.orderedToolsForCategory("MEASURE")
        if (measPrefs.isNotEmpty()) {
            addSection("MEASURE")
            measPrefs.forEach { pref ->
                railPanel.add(DesktopTheme.button(pref.effectiveLabel).apply {
                    addActionListener { submitCommand(pref.commandTrigger) }
                })
            }
        }
        quickAccessPanel.revalidate()
        quickAccessPanel.repaint()
        railPanel.revalidate()
        railPanel.repaint()
    }

    private fun toggleFullScreenCanvas() {
        isFullScreenCanvas = !isFullScreenCanvas
        topToolbar.isVisible = !isFullScreenCanvas
        leftToolRail.isVisible = !isFullScreenCanvas
        rightInspector.isVisible = !isFullScreenCanvas
        bottomBar.isVisible = !isFullScreenCanvas
        jMenuBar?.isVisible = !isFullScreenCanvas
        fullScreenExitFloat.isVisible = isFullScreenCanvas
        extendedState = if (isFullScreenCanvas) Frame.MAXIMIZED_BOTH else Frame.NORMAL
        revalidate()
        repaint()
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
            refreshPropertiesPanel()
            val count = doc.entities.count { it.isSelected }
            promptLabel.text = if (count > 0) "$count entity selected" else "Ready"
            canvasPanel.repaint()
            return
        }

        if (activeTool == ActiveTool.Draw(DrawTool.TEXT)) {
            val input = DesktopDialogs.showPlaceTextDialog(this, doc) ?: return
            applyDocumentChange("TEXT") { cur ->
                cur.copy(
                    entities = cur.entities + CadText(
                        layerName = cur.currentLayerName,
                        position = pt,
                        text = input.text,
                        height = input.height,
                        rotationDeg = input.rotationDeg,
                        textStyleName = input.styleName,
                        alignment = input.alignment
                    ),
                    isDirty = true
                )
            }
            setActiveTool(ActiveTool.Select, "Text placed")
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
        promptLabel.text = outcome.measurement?.let { m ->
            "${m.title}: ${m.primaryValue} (${m.secondaryDetails})"
        } ?: outcome.promptMessage
        outcome.updatedDocument?.let { nextDoc ->
            if (outcome.shouldCommitHistory) {
                undoManager.record(snapshotBefore, outcome.historyLabel ?: activeTool.displayName)
            }
            doc = nextDoc
            rebuildIndex()
            refreshLayerUi()
            refreshPropertiesPanel()
        }
        if (outcome.resetToSelect) {
            activeTool = ActiveTool.Select
            session = ToolSession()
        }
        canvasPanel.repaint()
    }

    private fun submitCommand(raw: String) {
        val steps = CommandProcessor.expandMacroSteps(raw, customization)
        for (step in steps) {
            executeSingleCommandStep(step)
        }
    }

    private fun executeSingleCommandStep(raw: String) {
        when (val parsed = CommandProcessor.parse(raw, session.collectedPoints.lastOrNull())) {
            is ParsedCliInput.SwitchTool -> {
                if (parsed.tool is ActiveTool.Modify && parsed.tool.tool.isImmediateAction) {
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
                "PREVIOUS" -> { viewport = viewport.zoomPrevious(); canvasPanel.repaint() }
                else -> zoomExtents()
            }
            is ParsedCliInput.ToggleFlag -> {
                when (parsed.flag) {
                    "ORTHO" -> snapSettings = snapSettings.copy(orthoMode = !snapSettings.orthoMode)
                    "GRID" -> snapSettings = snapSettings.copy(gridVisible = !snapSettings.gridVisible)
                    "OSNAP" -> snapSettings = snapSettings.copy(osnapEnabled = !snapSettings.osnapEnabled)
                    "POLAR" -> snapSettings = snapSettings.copy(polarTracking = !snapSettings.polarTracking)
                }
                refreshStatusFlags()
                canvasPanel.repaint()
            }
            ParsedCliInput.SelectAll -> selectAllEntities()
            ParsedCliInput.DeselectAll -> deselectAllEntities()
            ParsedCliInput.SaveDrawing -> saveDxfDialog()
            ParsedCliInput.OpenLayers -> openLayerManager()
            is ParsedCliInput.OpenDialog -> when (parsed.kind) {
                "LAYER" -> openLayerManager()
                "TEXTSTYLE" -> openTextStyleManager()
                "DIMSTYLE" -> openDimensionStyleManager()
                "UNITS" -> openUnitSettings()
                "DSETTINGS" -> openDraftingSettings()
                "CUSTOMIZE" -> openCustomizeWorkspace()
                "PREVIEW" -> DesktopDialogs.showPlotPreviewDialog(this, doc)
                "FULLSCREEN" -> toggleFullScreenCanvas()
                "PROPERTIES" -> rightInspector.selectedIndex = 0
            }
            is ParsedCliInput.UndoCommand -> { repeat(parsed.steps) { performUndo() } }
            is ParsedCliInput.RedoCommand -> { repeat(parsed.steps) { performRedo() } }
            ParsedCliInput.Help -> JOptionPane.showMessageDialog(
                this,
                "Commands: L (Line), PL (Polyline), REC, C (Circle), A (Arc), T (Text), M, CO, RO, MI, O, TR, EX, F, CHA, SC, DLI, DAL, DRA, DDI, LA (Layer), ST (Text Style), DST (Dim Style), UN (Units), DS (OSNAP/Grid), CUI (Customize), PRE (Plot Preview), FS (Full Screen), U (Undo), REDO, ZE"
            )
            is ParsedCliInput.Unknown -> promptLabel.text = "Unknown command '${parsed.raw}'. Try HELP or ESC."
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
            ActiveTool.Draw(DrawTool.SPLINE) -> if (pts.size >= 3) {
                applyDocumentChange("SPLINE") { cur ->
                    cur.copy(entities = cur.entities + CadSpline(layerName = cur.currentLayerName, controlPoints = pts), isDirty = true)
                }
            }
            ActiveTool.Dimensioning,
            ActiveTool.Dimension(DimensionType.LINEAR),
            ActiveTool.Dimension(DimensionType.ALIGNED) -> if (pts.size >= 2) {
                val p1 = pts[0]
                val p2 = pts[1]
                val prefType = (activeTool as? ActiveTool.Dimension)?.type ?: DimensionType.ALIGNED
                val measurement = com.example.cad.engine.CadDimensioningEngine.measurePointsDistance(p1, p2, doc)
                val dim = com.example.cad.engine.CadDimensioningEngine.buildDimensionEntity(
                    p1 = p1,
                    p2 = p2,
                    placementPt = null,
                    doc = doc,
                    preferredType = prefType,
                    sourceEntityId = session.targetEntityIds.firstOrNull()
                )
                applyDocumentChange("DIM") { cur ->
                    cur.copy(entities = cur.entities + dim, isDirty = true)
                }
                setActiveTool(ActiveTool.Select, "Dimension placed: ${measurement.formattedLength} (${measurement.formattedDetails})")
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

    private fun visibleLayerSet(): Set<String> =
        LayerManagerService.visibleLayerNames(doc)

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
        refreshPropertiesPanel()
        promptLabel.text = "${doc.entities.count { it.isSelected }} entity selected"
    }

    private fun selectAllEntities() {
        val vis = visibleLayerSet()
        doc = doc.copy(entities = doc.entities.map { if (it.layerName in vis) it.copyCommon(isSelected = true) else it })
        refreshPropertiesPanel()
        canvasPanel.repaint()
    }

    private fun deselectAllEntities() {
        doc = doc.copy(entities = doc.entities.map { if (it.isSelected) it.copyCommon(isSelected = false) else it })
        refreshPropertiesPanel()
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
        refreshLayerUi()
        refreshPropertiesPanel()
        canvasPanel.repaint()
    }

    private fun performUndo() {
        val res = undoManager.undo(doc) ?: run { promptLabel.text = "Nothing to undo"; return }
        doc = res.document
        rebuildIndex()
        refreshLayerUi()
        refreshPropertiesPanel()
        promptLabel.text = "Undid: ${res.actionLabel}"
        canvasPanel.repaint()
    }

    private fun performRedo() {
        val res = undoManager.redo(doc) ?: run { promptLabel.text = "Nothing to redo"; return }
        doc = res.document
        rebuildIndex()
        refreshLayerUi()
        refreshPropertiesPanel()
        promptLabel.text = "Redid: ${res.actionLabel}"
        canvasPanel.repaint()
    }

    private fun loadDocument(newDoc: CadDocument) {
        doc = newDoc
        undoManager.clear()
        session = ToolSession()
        activeTool = ActiveTool.Select
        rebuildIndex()
        refreshLayerUi()
        refreshPropertiesPanel()
        refreshStatusFlags()
        zoomExtents()
        title = "MOBILE CAD — ${doc.name}"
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
        unitBtn.text = "${doc.units.shortLabel} (${doc.unitFormat.label})"
    }

    private fun refreshLayerUi() {
        layerComboModel.removeAllElements()
        layerSideModel.clear()
        doc.layers.forEach {
            layerComboModel.addElement(it.name)
            layerSideModel.addElement(it.name)
        }
        layerComboModel.selectedItem = doc.currentLayerName
    }

    private fun refreshPropertiesPanel() {
        propsBody.removeAll()
        propsBody.layout = BoxLayoutCompat(propsBody)
        val selected = doc.entities.filter { it.isSelected }
        if (selected.isEmpty()) {
            propsBody.add(DesktopTheme.label("No object selected.", muted = true))
            propsBody.add(DesktopTheme.label("Click any object or drag a box to inspect/edit properties.", muted = true))
        } else {
            propsBody.add(DesktopTheme.label("Selected Objects: ${selected.size}", bold = true).apply {
                foreground = DesktopTheme.ACCENT_CYAN
            })
            val layerCombo = DesktopTheme.comboBox(doc.layers.map { it.name }.toTypedArray(), selected.first().layerName)
            layerCombo.addActionListener {
                val targetLayer = layerCombo.selectedItem as? String ?: return@addActionListener
                applyDocumentChange("Change Layer") { cur ->
                    cur.copy(entities = cur.entities.map { if (it.isSelected) it.copyCommon(layerName = targetLayer) else it }, isDirty = true)
                }
            }
            propsBody.add(DesktopTheme.label("Layer:", muted = true))
            propsBody.add(layerCombo)

            val ltCombo = DesktopTheme.comboBox(CadLineType.entries.toTypedArray(), selected.first().lineType ?: CadLineType.CONTINUOUS)
            ltCombo.addActionListener {
                val lt = ltCombo.selectedItem as? CadLineType ?: return@addActionListener
                applyDocumentChange("Change Linetype") { cur ->
                    cur.copy(entities = cur.entities.map { if (it.isSelected) it.copyCommon(lineType = lt) else it }, isDirty = true)
                }
            }
            propsBody.add(DesktopTheme.label("Linetype Override:", muted = true))
            propsBody.add(ltCombo)

            val lwChoices = arrayOf(0.09f, 0.15f, 0.25f, 0.35f, 0.50f, 0.70f, 1.00f)
            val lwCombo = DesktopTheme.comboBox(lwChoices, selected.first().lineWeightMm ?: 0.25f)
            lwCombo.addActionListener {
                val lw = lwCombo.selectedItem as? Float ?: return@addActionListener
                applyDocumentChange("Change Lineweight") { cur ->
                    cur.copy(entities = cur.entities.map { if (it.isSelected) it.copyCommon(lineWeightMm = lw) else it }, isDirty = true)
                }
            }
            propsBody.add(DesktopTheme.label("Lineweight (mm):", muted = true))
            propsBody.add(lwCombo)

            val colorRow = JPanel(FlowLayout(FlowLayout.LEFT, 4, 4)).apply {
                DesktopTheme.stylePanel(this)
                add(DesktopTheme.button("ByLayer").apply {
                    addActionListener {
                        applyDocumentChange("Color ByLayer") { cur ->
                            cur.copy(entities = cur.entities.map { if (it.isSelected) it.copyCommon(colorArgb = null) else it }, isDirty = true)
                        }
                    }
                })
                AciColors.presetSwatches.take(6).forEach { (_, argb) ->
                    add(JButton(" ").apply {
                        preferredSize = Dimension(20, 20)
                        background = Color(argb and 0xFFFFFF)
                        addActionListener {
                            applyDocumentChange("Change Color") { cur ->
                                cur.copy(entities = cur.entities.map { if (it.isSelected) it.copyCommon(colorArgb = argb) else it }, isDirty = true)
                            }
                        }
                    })
                }
            }
            propsBody.add(DesktopTheme.label("Color Override:", muted = true))
            propsBody.add(colorRow)

            if (selected.size == 1) {
                val single = selected.first()
                propsBody.add(DesktopTheme.label("Type: ${single::class.simpleName}", bold = true))
                when (single) {
                    is CadLine -> {
                        propsBody.add(DesktopTheme.label("Length: ${CadFormatter.formatLength(single.start.distanceTo(single.end), doc.units, doc.unitFormat)}"))
                    }
                    is CadCircle -> {
                        val rField = DesktopTheme.textField(single.radius.toString(), 8)
                        propsBody.add(DesktopTheme.label("Radius:"))
                        propsBody.add(rField)
                        propsBody.add(DesktopTheme.button("Update Radius", accent = true).apply {
                            addActionListener {
                                val nr = rField.text.toDoubleOrNull()?.coerceAtLeast(0.05) ?: return@addActionListener
                                applyDocumentChange("Edit Radius") { cur ->
                                    cur.copy(entities = cur.entities.map { if (it.id == single.id && it is CadCircle) it.copy(radius = nr) else it }, isDirty = true)
                                }
                            }
                        })
                    }
                    is CadText -> {
                        val txtField = DesktopTheme.textField(single.text, 14)
                        val hField = DesktopTheme.textField(single.height.toString(), 8)
                        propsBody.add(DesktopTheme.label("Text:"))
                        propsBody.add(txtField)
                        propsBody.add(DesktopTheme.label("Height:"))
                        propsBody.add(hField)
                        propsBody.add(DesktopTheme.button("Update Text", accent = true).apply {
                            addActionListener {
                                val nh = hField.text.toDoubleOrNull()?.coerceIn(0.2, 500.0) ?: single.height
                                applyDocumentChange("Edit Text") { cur ->
                                    cur.copy(entities = cur.entities.map {
                                        if (it.id == single.id && it is CadText) it.copy(text = txtField.text, height = nh) else it
                                    }, isDirty = true)
                                }
                            }
                        })
                    }
                    else -> Unit
                }
            }
        }
        propsBody.revalidate()
        propsBody.repaint()
    }

    private fun openLayerManager() {
        DesktopDialogs.showLayerManagerDialog(this, doc) { newLayers, currentName ->
            applyDocumentChange("LAYER") { cur ->
                cur.copy(layers = newLayers, currentLayerName = currentName, isDirty = true)
            }
        }
    }

    private fun openDraftingSettings() {
        DesktopDialogs.showDraftingSettingsDialog(this, snapSettings) { next ->
            snapSettings = next
            refreshStatusFlags()
            canvasPanel.repaint()
        }
    }

    private fun openTextStyleManager() {
        DesktopDialogs.showTextStyleDialog(this, doc) { styles, currentName ->
            applyDocumentChange("STYLE") { cur ->
                cur.copy(textStyles = styles, currentTextStyleName = currentName, isDirty = true)
            }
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
            rebuildCustomizedToolbars()
            canvasPanel.repaint()
            promptLabel.text = "Workspace CUI updated (${updated.customAliases.size} macros, ${updated.shortcuts.count { it.keyCodeName.isNotBlank() }} shortcuts)"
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
            fileFilter = FileNameExtensionFilter("CAD Drawings (*.dxf, *.dwg)", "dxf", "dwg")
        }
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return
        val file = fc.selectedFile
        try {
            val loaded: CadDocument = if (file.extension.equals("dwg", true)) {
                FileInputStream(file).use { input ->
                    when (val res = DwgEngine.readDwg(input, file.nameWithoutExtension)) {
                        is DwgOperationResult.Success -> res.document
                        is DwgOperationResult.UnsupportedBinaryDwg -> {
                            JOptionPane.showMessageDialog(this, res.diagnosticMessage, "DWG Notice (${res.detectedVersion})", JOptionPane.WARNING_MESSAGE)
                            return
                        }
                    }
                }
            } else {
                FileInputStream(file).use { input -> DxfParser.parse(input, file.nameWithoutExtension) }
            }
            savedFile = file
            loadDocument(loaded)
        } catch (ex: Exception) {
            JOptionPane.showMessageDialog(this, "Failed to open drawing:\n${ex.message}", "Open Error", JOptionPane.ERROR_MESSAGE)
        }
    }

    private fun saveDxfDialog() {
        val fc = JFileChooser().apply {
            selectedFile = savedFile ?: File("${doc.name}.dxf")
            fileFilter = FileNameExtensionFilter("AutoCAD DXF (*.dxf)", "dxf")
        }
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return
        var file = fc.selectedFile
        if (!file.name.endsWith(".dxf", true)) file = File(file.parentFile, "${file.name}.dxf")
        FileOutputStream(file).use { out -> DxfWriter.write(doc, out) }
        savedFile = file
        doc = doc.copy(isDirty = false)
        promptLabel.text = "Saved DXF to ${file.name}"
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
            } catch (ex: Exception) {
                JOptionPane.showMessageDialog(this, "Export failed:\n${ex.message}", "Export Error", JOptionPane.ERROR_MESSAGE)
            }
        }
    }

    private fun exportSvgDialog() {
        val fc = JFileChooser().apply {
            selectedFile = File("${doc.name}.svg")
            fileFilter = FileNameExtensionFilter("SVG Vector (*.svg)", "svg")
        }
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return
        var f = fc.selectedFile
        if (!f.name.endsWith(".svg", true)) f = File(f.parentFile, "${f.name}.svg")
        DesktopRenderer.exportSvg(doc, f)
        promptLabel.text = "Exported SVG: ${f.name}"
    }

    private fun exportPngDialog() {
        val fc = JFileChooser().apply {
            selectedFile = File("${doc.name}.png")
            fileFilter = FileNameExtensionFilter("PNG Raster (*.png)", "png")
        }
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return
        var f = fc.selectedFile
        if (!f.name.endsWith(".png", true)) f = File(f.parentFile, "${f.name}.png")
        DesktopRenderer.exportPng(doc, f, whiteBg = true)
        promptLabel.text = "Exported PNG: ${f.name}"
    }

    private class BoxLayoutCompat(target: JPanel) : javax.swing.BoxLayout(target, Y_AXIS)
}

fun main() {
    // Enable GPU Hardware Acceleration (Direct3D on Windows + Translucent VRAM caching) before initializing Swing/AWT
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
