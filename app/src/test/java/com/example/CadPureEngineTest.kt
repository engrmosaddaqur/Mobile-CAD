package com.example

import com.example.cad.engine.ActiveTool
import com.example.cad.engine.CadDimensioningEngine
import com.example.cad.engine.CadToolExecutor
import com.example.cad.engine.CommandProcessor
import com.example.cad.engine.DrawTool
import com.example.cad.engine.LayerManagerService
import com.example.cad.engine.ParsedCliInput
import com.example.cad.engine.ToolNumericConfig
import com.example.cad.engine.ToolSession
import com.example.cad.engine.UndoRedoManager
import com.example.cad.geometry.CadFormatter
import com.example.cad.geometry.CadSpatialIndex
import com.example.cad.geometry.CadViewportTransform
import com.example.cad.geometry.GeometryEngine
import com.example.cad.geometry.GeometryOperations
import com.example.cad.geometry.SnapEngine
import com.example.cad.io.CadTemplatePreset
import com.example.cad.io.CadVectorExporter
import com.example.cad.io.DxfParser
import com.example.cad.io.DxfWriter
import com.example.cad.io.ExportBackgroundMode
import com.example.cad.io.ExportColorMode
import com.example.cad.io.ExportConfig
import com.example.cad.io.ExportFormat
import com.example.cad.io.ExportOrientation
import com.example.cad.io.ExportPaperSize
import com.example.cad.io.ExportScalePreset
import com.example.cad.io.SampleDrawings
import com.example.cad.model.AciColors
import com.example.cad.model.CadAngleFormat
import com.example.cad.model.CadBlockDefinition
import com.example.cad.model.CadDocument
import com.example.cad.model.CadEntity.CadArc
import com.example.cad.model.CadEntity.CadCircle
import com.example.cad.model.CadEntity.CadDimension
import com.example.cad.model.CadEntity.CadLine
import com.example.cad.model.CadEntity.CadPolyline
import com.example.cad.model.CadEntity.CadText
import com.example.cad.model.CadLayer
import com.example.cad.model.CadTextAlignment
import com.example.cad.model.CadTextFont
import com.example.cad.model.CadTextStyle
import com.example.cad.model.CadUnitFormat
import com.example.cad.model.CadUnits
import com.example.cad.model.CustomCommandAlias
import com.example.cad.model.CustomToolPreference
import com.example.cad.model.DimensionType
import com.example.cad.model.HardwareAccelConfig
import com.example.cad.model.LayerFilterMode
import com.example.cad.model.LayerSortOrder
import com.example.cad.model.OsnapType
import com.example.cad.model.ShortcutBinding
import com.example.cad.model.SnapSettings
import com.example.cad.model.TouchDoubleTapAction
import com.example.cad.model.TouchGestureConfig
import com.example.cad.model.TouchLongPressAction
import com.example.cad.model.TwoFingerTapAction
import com.example.cad.model.ThreeFingerTapAction
import com.example.cad.model.Vec2
import com.example.cad.model.WorkspaceCustomizationConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class CadPureEngineTest {

    @Test
    fun `cad formatter and dimension formatter support architectural engineering scientific and dms`() {
        assertEquals("2'-6 1/4\"", CadFormatter.formatLength(30.25, CadUnits.INCHES, CadUnitFormat.ARCHITECTURAL, 2))
        assertEquals("1'-6.5\"", CadFormatter.formatLength(18.5, CadUnits.INCHES, CadUnitFormat.ENGINEERING, 1))
        val dimText = CadFormatter.formatDimText(
            type = DimensionType.DIAMETER,
            value = 42.50,
            precision = 2,
            units = "mm",
            unitFormat = CadUnitFormat.DECIMAL,
            cadUnits = CadUnits.MILLIMETERS,
            angleFormat = CadAngleFormat.DECIMAL_DEGREES,
            suppressTrailingZeros = true
        )
        assertEquals("Ø42.5 mm", dimText)
        assertEquals("100g", CadFormatter.formatAngle(90.0, CadAngleFormat.GRADIANS, 0))
    }

    @Test
    fun `dxf round trip preserves style table layer plot flag and unit settings`() {
        val doc = CadDocument(
            name = "PureEngineTest",
            units = CadUnits.INCHES,
            unitFormat = CadUnitFormat.ARCHITECTURAL,
            angleFormat = CadAngleFormat.DEG_MIN_SEC,
            angleClockwise = true,
            layers = listOf(CadLayer("0"), CadLayer("NOPLOT", isPlottable = false, lineWeightMm = 0.09f)),
            textStyles = CadDocument.defaultTextStyles() + CadTextStyle(
                name = "NoteStyle",
                fontFamily = CadTextFont.ROMANS_SERIF,
                height = 4.5,
                widthFactor = 0.85,
                obliqueAngleDeg = 12.0
            ),
            entities = listOf(
                CadText(
                    layerName = "NOPLOT",
                    position = Vec2(10.0, 20.0),
                    text = "NOTE",
                    height = 4.5,
                    textStyleName = "NoteStyle",
                    alignment = CadTextAlignment.CENTER
                )
            )
        )
        val out = ByteArrayOutputStream()
        DxfWriter.write(doc, out)
        val parsed = DxfParser.parse(ByteArrayInputStream(out.toByteArray()), "PureEngineTest")
        assertEquals(CadUnits.INCHES, parsed.units)
        assertEquals(CadUnitFormat.ARCHITECTURAL, parsed.unitFormat)
        assertEquals(CadAngleFormat.DEG_MIN_SEC, parsed.angleFormat)
        assertTrue(parsed.angleClockwise)
        val noPlot = parsed.layers.firstOrNull { it.name == "NOPLOT" }
        assertNotNull(noPlot)
        assertFalse(noPlot!!.isPlottable)
        val parsedStyle = parsed.textStyles.firstOrNull { it.name == "NoteStyle" }
        assertNotNull(parsedStyle)
        assertEquals(0.85, parsedStyle!!.widthFactor, 1e-2)
    }

    @Test
    fun `snap engine resolves x y grid spacing and osnap modes`() {
        val gridRes = SnapEngine.resolveSnap(
            rawWorldPoint = Vec2(14.0, 17.0),
            anchorPoint = null,
            entities = emptyList(),
            blocks = emptyMap(),
            visibleLayerNames = setOf("0"),
            snapSettings = SnapSettings(osnapEnabled = false, gridSnapEnabled = true, polarTracking = false, snapXSpacing = 5.0, snapYSpacing = 20.0),
            snapToleranceWorld = 2.0
        )
        assertEquals(15.0, gridRes.point.x, 1e-6)
        assertEquals(20.0, gridRes.point.y, 1e-6)

        val line = CadLine(start = Vec2(0.0, 0.0), end = Vec2(100.0, 0.0))
        val midRes = SnapEngine.resolveSnap(
            rawWorldPoint = Vec2(50.4, 0.3),
            anchorPoint = null,
            entities = listOf(line),
            blocks = emptyMap(),
            visibleLayerNames = setOf("0"),
            snapSettings = SnapSettings(osnapEnabled = true),
            snapToleranceWorld = 5.0
        )
        assertEquals(OsnapType.MIDPOINT, midRes.osnapType)
        assertEquals(50.0, midRes.point.x, 1e-6)
    }

    @Test
    fun `cli commands and tool executor handle dialogs fullscreen preview and undo`() {
        assertEquals(ParsedCliInput.OpenDialog("TEXTSTYLE"), CommandProcessor.parse("ST", null))
        assertEquals(ParsedCliInput.OpenDialog("DIMSTYLE"), CommandProcessor.parse("DST", null))
        assertEquals(ParsedCliInput.OpenDialog("UNITS"), CommandProcessor.parse("UN", null))
        assertEquals(ParsedCliInput.OpenDialog("DSETTINGS"), CommandProcessor.parse("DS", null))
        assertEquals(ParsedCliInput.OpenDialog("PREVIEW"), CommandProcessor.parse("PRE", null))
        assertEquals(ParsedCliInput.OpenDialog("FULLSCREEN"), CommandProcessor.parse("FS", null))
        assertEquals(ParsedCliInput.OpenDialog("CUSTOMIZE"), CommandProcessor.parse("CUI", null))
        assertEquals(ParsedCliInput.OpenDialog("CUSTOMIZE"), CommandProcessor.parse("CUSTOMIZE", null))
        assertEquals(ParsedCliInput.OpenDialog("CUSTOMIZE"), CommandProcessor.parse("SHORTCUTS", null))
        assertEquals(ParsedCliInput.OpenDialog("CUSTOMIZE"), CommandProcessor.parse("GESTURES", null))
        assertEquals(ParsedCliInput.OpenDialog("CUSTOMIZE"), CommandProcessor.parse("GPU", null))
        assertEquals(ParsedCliInput.SwitchTool(ActiveTool.Draw(DrawTool.TEXT), "TEXT: Tap insertion point to place text"), CommandProcessor.parse("T", null))

        val doc0 = CadDocument(name = "Test")
        val undoMgr = UndoRedoManager()
        val s1 = CadToolExecutor.handlePointTap(ActiveTool.Draw(DrawTool.LINE), Vec2(0.0, 0.0), doc0, ToolSession(), ToolNumericConfig(), 2.0)
        val s2 = CadToolExecutor.handlePointTap(ActiveTool.Draw(DrawTool.LINE), Vec2(50.0, 0.0), doc0, s1.nextSession, ToolNumericConfig(), 2.0)
        assertNotNull(s2.updatedDocument)
        undoMgr.record(doc0, "LINE")
        val doc1 = s2.updatedDocument!!
        assertEquals(1, doc1.entities.size)
        val scaled = GeometryOperations.scale(doc1.entities.first(), Vec2.ZERO, 0.1, newId = false) as CadLine
        assertEquals(5.0, scaled.end.x, 1e-6)
    }

    @Test
    fun `workspace customization round trip preserves hardware touch shortcuts tools and macros`() {
        val customTools = WorkspaceCustomizationConfig.defaultToolPrefs().map { pref ->
            when (pref.toolId) {
                "DRAW:LINE" -> pref.copy(customLabel = "Wall Line", pinnedQuickAccess = true, sortOrder = 1)
                "DRAW:RAY" -> pref.copy(visible = false)
                "DRAW:CIRCLE" -> pref.copy(sortOrder = 0, pinnedQuickAccess = true)
                else -> pref
            }
        }
        val customShortcuts = WorkspaceCustomizationConfig.defaultShortcuts().map { s ->
            if (s.actionId == "act:UNDO") s.copy(keyCodeName = "Q", ctrl = true, shift = true) else s
        }
        val cfg = WorkspaceCustomizationConfig(
            hardwareAccel = HardwareAccelConfig(
                gpuAcceleratedCanvas = false,
                gpuFrameCaching = false,
                antiAliasingEnabled = false,
                autoLodOptimization = true,
                lodThresholdEntities = 3000,
                showPerformanceHud = false
            ),
            touchGestures = TouchGestureConfig(
                pinchZoomSensitivity = 1.6f,
                panSensitivity = 1.25f,
                inertialFlingEnabled = false,
                oneFingerPanInSelectMode = true,
                touchLoupeEnabled = false,
                doubleTapAction = TouchDoubleTapAction.FINISH_TOOL,
                longPressAction = TouchLongPressAction.REPEAT_LAST_CMD,
                twoFingerTapAction = TwoFingerTapAction.TOGGLE_OSNAP,
                threeFingerTapAction = ThreeFingerTapAction.FULL_SCREEN
            ),
            shortcuts = customShortcuts,
            toolPrefs = customTools,
            customAliases = listOf(
                CustomCommandAlias("BOX50", "REC;0,0;50,50;ZE", "50x50 Box | Zoom", pinnedQuickAccess = true),
                CustomCommandAlias("WALL", "LINE;0,0;100,0", "Baseline", pinnedQuickAccess = false)
            ),
            showQuickAccessBar = false
        )

        val decoded = WorkspaceCustomizationConfig.decode(cfg.encode())
        assertEquals(cfg.hardwareAccel, decoded.hardwareAccel)
        assertEquals(1.6f, decoded.touchGestures.pinchZoomSensitivity, 1e-4f)
        assertEquals(1.25f, decoded.touchGestures.panSensitivity, 1e-4f)
        assertFalse(decoded.touchGestures.inertialFlingEnabled)
        assertTrue(decoded.touchGestures.oneFingerPanInSelectMode)
        assertFalse(decoded.touchGestures.touchLoupeEnabled)
        assertEquals(TouchDoubleTapAction.FINISH_TOOL, decoded.touchGestures.doubleTapAction)
        assertEquals(TouchLongPressAction.REPEAT_LAST_CMD, decoded.touchGestures.longPressAction)
        assertEquals(TwoFingerTapAction.TOGGLE_OSNAP, decoded.touchGestures.twoFingerTapAction)
        assertEquals(ThreeFingerTapAction.FULL_SCREEN, decoded.touchGestures.threeFingerTapAction)
        assertFalse(decoded.showQuickAccessBar)

        val undoShortcut = decoded.findMatchingShortcut("q", ctrl = true, shift = true, alt = false)
        assertNotNull(undoShortcut)
        assertEquals("act:UNDO", undoShortcut!!.actionId)
        assertNull(decoded.findMatchingShortcut("z", ctrl = true, shift = false, alt = false))

        val orderedDraw = decoded.orderedToolsForCategory("DRAW")
        assertTrue(orderedDraw.none { it.toolId == "DRAW:RAY" })
        assertEquals("DRAW:CIRCLE", orderedDraw[0].toolId)
        assertEquals("Wall Line", orderedDraw[1].effectiveLabel)

        assertEquals(2, decoded.customAliases.size)
        assertEquals("50x50 Box | Zoom", decoded.customAliases[0].description)
        assertEquals(listOf("REC", "0,0", "50,50", "ZE"), CommandProcessor.expandMacroSteps("box50", decoded))
        assertEquals(listOf("LINE", "0,0", "20,0", "DONE"), CommandProcessor.expandMacroSteps("LINE ; 0,0 ; 20,0 ; DONE", decoded))
    }

    @Test
    fun `shortcut binding matches modifiers and formats combo string cleanly`() {
        val binding = ShortcutBinding("tool:MOD:ROTATE", "Rotate", "r", shift = true)
        assertTrue(binding.matches("R", ctrlDown = false, shiftDown = true, altDown = false))
        assertFalse(binding.matches("R", ctrlDown = true, shiftDown = true, altDown = false))
        assertEquals("Shift+R", binding.displayCombo())
        assertEquals("Unbound", binding.copy(keyCodeName = "").displayCombo())
    }

    @Test
    fun `layer manager service handles create visibility lock rename delete purge and state snapshots`() {
        val baseDoc = CadDocument(
            name = "ComplexFloorPlan",
            entities = listOf(
                CadLine(layerName = "WALLS", start = Vec2.ZERO, end = Vec2(100.0, 0.0), isSelected = true),
                CadLine(layerName = "0", start = Vec2.ZERO, end = Vec2(0.0, 50.0))
            ),
            blocks = mapOf(
                "DOOR" to CadBlockDefinition(
                    name = "DOOR",
                    entities = listOf(CadLine(layerName = "DOORS", start = Vec2.ZERO, end = Vec2(9.0, 0.0)))
                )
            )
        )

        // Create new layer & verify duplicate/invalid guard
        val created = LayerManagerService.createLayer(baseDoc, "WALLS", AciColors.toArgb(1), aciColor = 1)
        assertTrue(created.changed)
        assertEquals("WALLS", created.document.currentLayerName)
        assertFalse(LayerManagerService.createLayer(created.document, "walls").changed)
        assertFalse(LayerManagerService.createLayer(created.document, "   ").changed)

        val doorsRes = LayerManagerService.createLayer(created.document, "DOORS", AciColors.toArgb(3), aciColor = 3, setAsCurrent = false)
        assertTrue(doorsRes.changed)
        val unusedRes = LayerManagerService.createLayer(doorsRes.document, "TEMP_REF", setAsCurrent = false)
        assertTrue(unusedRes.changed)

        // Lock layer: clears selection on entities inside newly locked layer
        val lockedRes = LayerManagerService.toggleLock(unusedRes.document, "WALLS")
        assertTrue(lockedRes.changed)
        assertTrue("WALLS" in LayerManagerService.lockedLayerNames(lockedRes.document))
        assertFalse(lockedRes.document.entities.first { it.layerName == "WALLS" }.isSelected)

        // Toggle visibility OFF -> removes from visibleLayerNames
        val hiddenRes = LayerManagerService.toggleVisibility(lockedRes.document, "WALLS")
        assertTrue(hiddenRes.changed)
        assertFalse("WALLS" in LayerManagerService.visibleLayerNames(hiddenRes.document))

        // Capture snapshot before isolating & modifying
        val snap = LayerManagerService.captureLayerState(hiddenRes.document, "StructuralOnly")

        // Rename DOORS -> OPENINGS updates block entities too
        val renamedRes = LayerManagerService.renameLayer(hiddenRes.document, "DOORS", "OPENINGS")
        assertTrue(renamedRes.changed)
        assertEquals("OPENINGS", renamedRes.document.blocks["DOOR"]!!.entities.first().layerName)

        // Filter & query counts across model + blocks
        val inUse = LayerManagerService.queryLayers(renamedRes.document, filterMode = LayerFilterMode.IN_USE, sortOrder = LayerSortOrder.ENTITY_COUNT_DESC)
        assertTrue(inUse.any { it.layer.name == "OPENINGS" && it.entityCount == 1 })
        val unused = LayerManagerService.queryLayers(renamedRes.document, filterMode = LayerFilterMode.UNUSED)
        assertTrue(unused.any { it.layer.name == "TEMP_REF" })

        // Purge unused removes TEMP_REF & unused defaults (except "0" & active)
        val purgedRes = LayerManagerService.purgeUnusedLayers(renamedRes.document)
        assertTrue(purgedRes.changed)
        assertTrue(purgedRes.document.layers.none { it.name == "TEMP_REF" })
        assertTrue(purgedRes.document.layers.any { it.name == "0" })

        // Protect layer "0" from deletion and reassign deleted layer entities to "0"
        assertFalse(LayerManagerService.deleteLayer(purgedRes.document, "0").changed)
        val deletedWalls = LayerManagerService.deleteLayer(purgedRes.document, "WALLS")
        assertTrue(deletedWalls.changed)
        assertEquals("0", deletedWalls.document.entities.first().layerName)
        assertEquals("0", deletedWalls.document.currentLayerName)

        // Restore saved Layer State snapshot
        val restored = LayerManagerService.restoreLayerState(deletedWalls.document, snap)
        assertTrue(restored.changed)
        assertTrue(restored.document.layers.any { it.name == "WALLS" })
    }

    @Test
    fun `undo redo manager handles transactions no-op deduplication and layer state history`() {
        val undoMgr = UndoRedoManager(defaultMaxDepth = 10)
        val d0 = CadDocument(name = "HistoryTest")

        // No-op diff must not pollute undo stack
        assertFalse(undoMgr.recordIfChanged(d0, d0.copy(), "NoOp"))
        assertFalse(undoMgr.canUndo)

        // Transaction collapses multi-step layer + geometry changes into 1 atomic undo entry
        undoMgr.beginTransaction(d0, "Add Layer & Line")
        val afterLayer = LayerManagerService.createLayer(d0, "PIPING").document
        undoMgr.record(afterLayer, "Ignored inner record")
        val afterLine = afterLayer.copy(entities = listOf(CadLine(layerName = "PIPING", start = Vec2.ZERO, end = Vec2(40.0, 0.0))))
        assertTrue(undoMgr.commitTransaction(afterLine))
        assertEquals(1, undoMgr.undoCount)
        assertEquals("Add Layer & Line", undoMgr.nextUndoLabel)

        // Undo restores original state prior to layer & line creation
        val undone = undoMgr.undo(afterLine)
        assertNotNull(undone)
        assertTrue(undone!!.document.entities.isEmpty())
        assertTrue(undone.document.layers.none { it.name == "PIPING" })

        // Redo reapplies both the layer and the entity
        val redone = undoMgr.redo(undone.document)
        assertNotNull(redone)
        assertEquals(1, redone!!.document.entities.size)
        assertTrue(redone.document.layers.any { it.name == "PIPING" })

        // Rollback discards uncommitted edits cleanly
        undoMgr.beginTransaction(redone.document, "Rolled Back")
        val baseline = undoMgr.rollbackTransaction()
        assertEquals(redone.document, baseline)
        assertFalse(undoMgr.isInTransaction)
    }

    @Test
    fun `precision snapping engine detects endpoints midpoints and exact line-circle-arc intersections`() {
        val hLine = CadLine(layerName = "WALLS", start = Vec2(-20.0, 0.0), end = Vec2(20.0, 0.0))
        val circle = CadCircle(layerName = "0", center = Vec2(0.0, 0.0), radius = 10.0)
        val arc = CadArc(layerName = "0", center = Vec2(0.0, 0.0), radius = 10.0, startAngleDeg = 0.0, endAngleDeg = 90.0)
        val diag = CadLine(layerName = "0", start = Vec2(-15.0, -15.0), end = Vec2(15.0, 15.0))

        // Analytic line-circle intersection at (10, 0)
        val lineCirclePts = GeometryEngine.entityIntersections(hLine, circle)
        assertEquals(2, lineCirclePts.size)
        assertTrue(lineCirclePts.any { it.distanceTo(Vec2(10.0, 0.0)) < 1e-6 })

        // Analytic line-arc intersection at (cos45*10, sin45*10)
        val diagArcPts = GeometryEngine.entityIntersections(diag, arc)
        assertEquals(1, diagArcPts.size)
        val expectedArcInt = Vec2.fromPolar(Vec2.ZERO, 10.0, 45.0)
        assertEquals(expectedArcInt.x, diagArcPts.first().x, 1e-6)
        assertEquals(expectedArcInt.y, diagArcPts.first().y, 1e-6)

        // SnapEngine snaps to exact intersection (10, 0) even with lowercase visible layer name
        val intSnap = SnapEngine.resolveSnap(
            rawWorldPoint = Vec2(10.4, 0.3),
            anchorPoint = null,
            entities = listOf(hLine, circle),
            blocks = emptyMap(),
            visibleLayerNames = setOf("0", "walls"),
            snapSettings = SnapSettings(osnapEnabled = true, enabledOsnaps = setOf(OsnapType.INTERSECTION, OsnapType.ENDPOINT, OsnapType.MIDPOINT)),
            snapToleranceWorld = 2.0
        )
        assertEquals(OsnapType.INTERSECTION, intSnap.osnapType)
        assertEquals(10.0, intSnap.point.x, 1e-6)
        assertEquals(0.0, intSnap.point.y, 1e-6)

        // Endpoint detection beats Midpoint when right on start endpoint
        val endSnap = SnapEngine.resolveSnap(
            rawWorldPoint = Vec2(-19.8, 0.1),
            anchorPoint = null,
            entities = listOf(hLine),
            blocks = emptyMap(),
            visibleLayerNames = setOf("WALLS"),
            snapSettings = SnapSettings(osnapEnabled = true),
            snapToleranceWorld = 2.0
        )
        assertEquals(OsnapType.ENDPOINT, endSnap.osnapType)
        assertEquals(-20.0, endSnap.point.x, 1e-6)

        // Candidate inspector lists endpoint, midpoint, and intersection together
        val candidates = SnapEngine.detectOsnapCandidates(
            rawWorldPoint = Vec2(0.0, 0.0),
            anchorPoint = null,
            entities = listOf(hLine, diag),
            blocks = emptyMap(),
            visibleLayerNames = setOf("0", "WALLS"),
            enabledOsnaps = setOf(OsnapType.ENDPOINT, OsnapType.MIDPOINT, OsnapType.INTERSECTION),
            snapToleranceWorld = 25.0
        )
        assertTrue(candidates.any { it.osnapType == OsnapType.ENDPOINT })
        assertTrue(candidates.any { it.osnapType == OsnapType.MIDPOINT })
        assertTrue(candidates.any { it.osnapType == OsnapType.INTERSECTION && it.point.distanceTo(Vec2.ZERO) < 1e-6 })
    }

    @Test
    fun `vector exporter honors paper size orientation background monochrome and plottable layer settings`() {
        val doc = CadDocument(
            name = "ExportConfigSpec",
            layers = listOf(
                CadLayer("0", colorArgb = 0xFFFFFFFF.toInt(), isPlottable = true),
                CadLayer("CONST", colorArgb = 0xFF64B5F6.toInt(), isPlottable = false)
            ),
            entities = listOf(
                CadLine(layerName = "0", start = Vec2.ZERO, end = Vec2(100.0, 50.0)),
                CadText(layerName = "CONST", position = Vec2(10.0, 10.0), text = "HIDDEN_CONSTR", height = 4.0)
            )
        )

        // A3 Portrait White Monochrome PDF excluding non-plottable layers
        val pdfOut = ByteArrayOutputStream()
        val pdfConfig = ExportConfig(
            format = ExportFormat.PDF,
            paperSize = ExportPaperSize.A3,
            orientation = ExportOrientation.PORTRAIT,
            backgroundMode = ExportBackgroundMode.WHITE_PAPER,
            colorMode = ExportColorMode.MONOCHROME,
            plottableLayersOnly = true,
            includeTitleBlock = true,
            includeGrid = true
        )
        CadVectorExporter.exportToPdf(doc, pdfOut, pdfConfig)
        val pdfStr = pdfOut.toString(Charsets.US_ASCII.name())
        assertTrue(pdfStr.startsWith("%PDF-1.4"))
        assertTrue(pdfStr.contains("/MediaBox [0 0 842.000 1191.000]"))
        assertTrue(pdfStr.contains("A3 Portrait"))
        assertFalse(pdfStr.contains("HIDDEN_CONSTR"))

        // Dark SVG including non-plottable layers when plottableLayersOnly=false
        val svgOut = ByteArrayOutputStream()
        val svgConfig = ExportConfig(
            format = ExportFormat.SVG,
            backgroundMode = ExportBackgroundMode.DARK_BLUEPRINT,
            colorMode = ExportColorMode.COLOR,
            plottableLayersOnly = false,
            includeTitleBlock = true,
            includeGrid = true
        )
        CadVectorExporter.exportToSvg(doc, svgOut, svgConfig)
        val svgStr = svgOut.toString(Charsets.UTF_8.name())
        assertTrue(svgStr.contains("fill=\"#080C12\""))
        assertTrue(svgStr.contains("id=\"drafting_grid\""))
        assertTrue(svgStr.contains("HIDDEN_CONSTR"))
        assertTrue(svgStr.contains("id=\"title_block\""))
    }

    @Test
    fun `cad viewport transform handles affine matrix pinch-to-zoom two-finger pan and log interpolation`() {
        val vp = CadViewportTransform(
            centerWorld = Vec2(25.0, -10.0),
            zoom = 4.0,
            viewWidthPx = 1000f,
            viewHeightPx = 800f
        )

        // Forward matrix matches worldToScreen / screenToWorld round-trip
        val worldPt = Vec2(42.5, 18.0)
        val matrix = vp.forwardMatrix()
        val sViaMatrix = matrix.mapPoint(worldPt)
        val sViaFn = vp.worldToScreen(worldPt)
        assertEquals(sViaFn.x, sViaMatrix.x, 1e-6)
        assertEquals(sViaFn.y, sViaMatrix.y, 1e-6)
        val roundTrip = vp.screenToWorld(sViaFn)
        assertEquals(worldPt.x, roundTrip.x, 1e-6)
        assertEquals(worldPt.y, roundTrip.y, 1e-6)

        // Pinch-only keeps the world point under centroid fixed while scaling exponentially by sensitivity
        val pivotScreenX = 320.0
        val pivotScreenY = 240.0
        val anchoredWorld = vp.screenToWorld(pivotScreenX, pivotScreenY)
        val zoomed = vp.applyPinchAndPan(
            panDeltaXPx = 0.0,
            panDeltaYPx = 0.0,
            zoomFactor = 2.0,
            centroidX = pivotScreenX,
            centroidY = pivotScreenY,
            zoomSensitivity = 1.5,
            panSensitivity = 1.0
        )
        assertEquals(4.0 * Math.pow(2.0, 1.5), zoomed.zoom, 1e-6)
        val afterAnchor = zoomed.screenToWorld(pivotScreenX, pivotScreenY)
        assertEquals(anchoredWorld.x, afterAnchor.x, 1e-5)
        assertEquals(anchoredWorld.y, afterAnchor.y, 1e-5)

        // Combined pinch + two-finger pan shifts world origin smoothly under sensitivity
        val panned = vp.applyPinchAndPan(
            panDeltaXPx = 40.0,
            panDeltaYPx = -20.0,
            zoomFactor = 1.0,
            centroidX = 500.0,
            centroidY = 400.0,
            zoomSensitivity = 1.0,
            panSensitivity = 1.5
        )
        // dxWorld = -(40 * 1.5) / 4 = -15, dyWorld = (-20 * 1.5) / 4 = -7.5
        assertEquals(25.0 - 15.0, panned.centerWorld.x, 1e-6)
        assertEquals(-10.0 - 7.5, panned.centerWorld.y, 1e-6)

        // Logarithmic interpolation at t = 0.5 produces geometric mean zoom = sqrt(2 * 8) = 4
        val zStart = CadViewportTransform(centerWorld = Vec2.ZERO, zoom = 2.0, viewWidthPx = 800f, viewHeightPx = 600f)
        val zEnd = CadViewportTransform(centerWorld = Vec2(100.0, 50.0), zoom = 8.0, viewWidthPx = 800f, viewHeightPx = 600f)
        val mid = zStart.interpolateTo(zEnd, 0.5)
        assertEquals(4.0, mid.zoom, 1e-6)

        // zoomToBounds + zoomPrevious preserves camera history stack
        val zoomedBounds = vp.zoomToBounds(com.example.cad.model.Bounds2D(0.0, 0.0, 200.0, 100.0))
        assertEquals(100.0, zoomedBounds.centerWorld.x, 1e-6)
        assertEquals(50.0, zoomedBounds.centerWorld.y, 1e-6)
        val restored = zoomedBounds.zoomPrevious()
        assertEquals(vp.centerWorld.x, restored.centerWorld.x, 1e-6)
        assertEquals(vp.zoom, restored.zoom, 1e-6)
    }

    @Test
    fun `dimensioning tool measures line lengths polyline segments and point-to-point distances`() {
        val cliDim = CommandProcessor.parse("DIM", null)
        assertTrue(cliDim is ParsedCliInput.SwitchTool && cliDim.tool == ActiveTool.Dimensioning)

        val wallLine = CadLine(layerName = "0", start = Vec2(0.0, 0.0), end = Vec2(30.0, 40.0)) // length = 50
        val poly = CadPolyline(
            layerName = "0",
            points = listOf(Vec2(100.0, 0.0), Vec2(160.0, 0.0), Vec2(160.0, 25.0))
        )
        val doc = CadDocument(
            name = "DimTest",
            units = CadUnits.MILLIMETERS,
            entities = listOf(wallLine, poly)
        )
        val idx = CadSpatialIndex.build(doc.entities, doc.blocks)

        // 1. Direct line measurement calculates exact length (50 mm) and displays readout
        val lineMeasure = CadDimensioningEngine.measureLineLength(wallLine, doc)
        assertEquals(50.0, lineMeasure.length, 1e-6)
        assertEquals(30.0, lineMeasure.deltaX, 1e-6)
        assertEquals(40.0, lineMeasure.deltaY, 1e-6)
        assertEquals("50.00 mm", lineMeasure.formattedLength)

        // 2. Single tap on CadLine via CadToolExecutor measures immediately and queues associative CadDimension placement
        val step1Line = CadToolExecutor.handlePointTap(
            activeTool = ActiveTool.Dimensioning,
            point = Vec2(15.0, 20.0),
            doc = doc,
            session = ToolSession(),
            config = ToolNumericConfig(),
            hitToleranceWorld = 2.5,
            preferPointOnly = false,
            spatialIndex = idx
        )
        assertNotNull(step1Line.measurement)
        assertEquals("50.00 mm", step1Line.measurement!!.primaryValue)
        assertEquals(2, step1Line.nextSession.collectedPoints.size)
        assertEquals(listOf(wallLine.id), step1Line.nextSession.targetEntityIds)

        val step2Place = CadToolExecutor.handlePointTap(
            activeTool = ActiveTool.Dimensioning,
            point = Vec2(10.0, 30.0),
            doc = doc,
            session = step1Line.nextSession,
            config = ToolNumericConfig(),
            hitToleranceWorld = 2.5,
            spatialIndex = idx
        )
        assertNotNull(step2Place.updatedDocument)
        val placedDim = step2Place.updatedDocument!!.entities.last() as CadDimension
        assertEquals(listOf(wallLine.id), placedDim.associatedEntityIds)
        assertEquals(50.0, GeometryEngine.computeDimensionValue(placedDim, 1.0), 1e-6)

        // Associative update when source CadLine is stretched
        val stretchedLine = wallLine.copy(end = Vec2(60.0, 80.0)) // length = 100
        val updatedAfterStretch = GeometryOperations.updateAssociativeDimensions(
            step2Place.updatedDocument!!.entities.map { if (it.id == wallLine.id) stretchedLine else it }
        )
        val updatedDim = updatedAfterStretch.first { it.id == placedDim.id } as CadDimension
        assertEquals(100.0, GeometryEngine.computeDimensionValue(updatedDim, 1.0), 1e-6)

        // 3. Single tap on a polyline segment measures that segment (length = 60)
        val polyStep = CadToolExecutor.handlePointTap(
            activeTool = ActiveTool.Dimensioning,
            point = Vec2(130.0, 0.2),
            doc = doc,
            session = ToolSession(),
            config = ToolNumericConfig(),
            hitToleranceWorld = 2.5,
            spatialIndex = idx
        )
        assertNotNull(polyStep.measurement)
        assertEquals("60.00 mm", polyStep.measurement!!.primaryValue)

        // 4. Two-point selection mode (preferPointOnly = true on endpoints) calculates distance + live preview
        val pt1Step = CadToolExecutor.handlePointTap(
            activeTool = ActiveTool.Dimensioning,
            point = Vec2(0.0, 0.0),
            doc = doc,
            session = ToolSession(),
            config = ToolNumericConfig(),
            hitToleranceWorld = 2.5,
            preferPointOnly = true,
            spatialIndex = idx
        )
        assertEquals(1, pt1Step.nextSession.collectedPoints.size)
        val livePreview = CadToolExecutor.buildPreview(
            activeTool = ActiveTool.Dimensioning,
            session = pt1Step.nextSession,
            cursorWorld = Vec2(3.0, 4.0),
            doc = doc,
            config = ToolNumericConfig(),
            rectSelectionDrag = null
        )
        assertTrue(livePreview.measurementText?.contains("5") == true)

        val pt2Step = CadToolExecutor.handlePointTap(
            activeTool = ActiveTool.Dimensioning,
            point = Vec2(3.0, 4.0),
            doc = doc,
            session = pt1Step.nextSession,
            config = ToolNumericConfig(),
            hitToleranceWorld = 2.5,
            preferPointOnly = true,
            spatialIndex = idx
        )
        assertNotNull(pt2Step.measurement)
        assertEquals("Point-to-Point Distance", pt2Step.measurement!!.title)
        assertEquals("5.00 mm", pt2Step.measurement!!.primaryValue)
    }

    @Test
    fun `touch snapping engine adapts tolerance holds magnetic hysteresis cycles overlapping candidates and locks target for line drafting`() {
        // 1. Display-density-aware touch snap tolerance is wider for finger touch than mouse pointer
        val phoneTouchTol = SnapEngine.computeTouchSnapToleranceWorld(snapAperturePx = 30f, density = 3.0f, zoom = 2.0, isTouchInput = true)
        val pointerTol = SnapEngine.computeTouchSnapToleranceWorld(snapAperturePx = 30f, density = 3.0f, zoom = 2.0, isTouchInput = false)
        assertTrue(phoneTouchTol > pointerTol)
        assertEquals(66.0 * 1.65 / 2.0, phoneTouchTol, 1e-6)

        // 2. Geometry with endpoint, midpoint, and intersection close together
        val baseLine = CadLine(layerName = "0", start = Vec2(0.0, 0.0), end = Vec2(20.0, 0.0)) // midpoint (10, 0)
        val crossLine = CadLine(layerName = "0", start = Vec2(8.0, -10.0), end = Vec2(8.0, 10.0)) // intersects baseLine at (8, 0)
        val shortSpur = CadLine(layerName = "0", start = Vec2(10.0, 0.0), end = Vec2(10.0, 12.0)) // endpoint at (10, 0) overlapping midpoint!
        val entities = listOf(baseLine, crossLine, shortSpur)
        val settings = SnapSettings(
            osnapEnabled = true,
            enabledOsnaps = setOf(OsnapType.ENDPOINT, OsnapType.MIDPOINT, OsnapType.INTERSECTION)
        )

        // Initial touch near (8, 0) locks onto INTERSECTION (8, 0)
        val intResolution = SnapEngine.resolveTouchSnap(
            rawWorldPoint = Vec2(8.4, 0.35),
            anchorPoint = null,
            entities = entities,
            blocks = emptyMap(),
            visibleLayerNames = setOf("0"),
            snapSettings = settings,
            snapToleranceWorld = 4.0
        )
        assertEquals(OsnapType.INTERSECTION, intResolution.snap.osnapType)
        assertEquals(8.0, intResolution.snap.point.x, 1e-6)
        assertEquals(0.0, intResolution.snap.point.y, 1e-6)
        assertTrue(intResolution.snap.isLocked)

        // Magnetic hysteresis holds the snapped INTERSECTION at (8, 0) under slight finger tremor (distance 4.4 <= 4.0 * 1.45)
        val jitterHold = SnapEngine.resolveTouchSnap(
            rawWorldPoint = Vec2(8.0, 4.4),
            anchorPoint = null,
            entities = entities,
            blocks = emptyMap(),
            visibleLayerNames = setOf("0"),
            snapSettings = settings,
            snapToleranceWorld = 4.0,
            previousSnap = intResolution.snap
        )
        assertEquals(OsnapType.INTERSECTION, jitterHold.snap.osnapType)
        assertEquals(8.0, jitterHold.snap.point.x, 1e-6)
        assertEquals(0.0, jitterHold.snap.point.y, 1e-6)

        // Candidate cycling at (9.6, 0.1) detects ENDPOINT, INTERSECTION, and MIDPOINT and cycles cleanly
        val cycle0 = SnapEngine.resolveTouchSnap(
            rawWorldPoint = Vec2(9.6, 0.1),
            anchorPoint = null,
            entities = entities,
            blocks = emptyMap(),
            visibleLayerNames = setOf("0"),
            snapSettings = settings,
            snapToleranceWorld = 5.0,
            candidateCycleIndex = 0
        )
        val cycle1 = SnapEngine.resolveTouchSnap(
            rawWorldPoint = Vec2(9.6, 0.1),
            anchorPoint = null,
            entities = entities,
            blocks = emptyMap(),
            visibleLayerNames = setOf("0"),
            snapSettings = settings,
            snapToleranceWorld = 5.0,
            candidateCycleIndex = 1
        )
        assertTrue(cycle0.candidates.size >= 2)
        val detectedTypes = cycle0.candidates.map { it.osnapType }.toSet()
        assertTrue(OsnapType.ENDPOINT in detectedTypes)
        assertTrue(OsnapType.MIDPOINT in detectedTypes)
        assertTrue(OsnapType.INTERSECTION in detectedTypes)
        assertFalse(cycle0.snap.osnapType == cycle1.snap.osnapType && cycle0.snap.point.distanceTo(cycle1.snap.point) < 1e-4)

        // Explicit lockedSnap remains fixed even when raw finger moves elsewhere on the screen
        val pinnedTarget = intResolution.snap.copy(isLocked = true)
        val lockedRes = SnapEngine.resolveTouchSnap(
            rawWorldPoint = Vec2(50.0, 50.0),
            anchorPoint = null,
            entities = entities,
            blocks = emptyMap(),
            visibleLayerNames = setOf("0"),
            snapSettings = settings,
            snapToleranceWorld = 4.0,
            lockedSnap = pinnedTarget
        )
        assertTrue(lockedRes.snap.isLocked)
        assertEquals(8.0, lockedRes.snap.point.x, 1e-6)
        assertEquals(0.0, lockedRes.snap.point.y, 1e-6)

        // End-to-end: Draft a line locked from shortSpur ENDPOINT (10, 12) to crossLine/baseLine INTERSECTION (8, 0)
        val doc0 = CadDocument(name = "TouchSnapDraft", entities = entities)
        val endSnap = SnapEngine.resolveTouchSnap(
            rawWorldPoint = Vec2(10.5, 11.7),
            anchorPoint = null,
            entities = entities,
            blocks = emptyMap(),
            visibleLayerNames = setOf("0"),
            snapSettings = settings,
            snapToleranceWorld = 3.0
        ).snap
        assertEquals(OsnapType.ENDPOINT, endSnap.osnapType)
        val step1 = CadToolExecutor.handlePointTap(ActiveTool.Draw(DrawTool.LINE), endSnap.point, doc0, ToolSession(), ToolNumericConfig(), 3.0)
        val step2 = CadToolExecutor.handlePointTap(ActiveTool.Draw(DrawTool.LINE), lockedRes.snap.point, doc0, step1.nextSession, ToolNumericConfig(), 3.0)
        val draftedLine = step2.updatedDocument!!.entities.last() as CadLine
        assertEquals(10.0, draftedLine.start.x, 1e-6)
        assertEquals(12.0, draftedLine.start.y, 1e-6)
        assertEquals(8.0, draftedLine.end.x, 1e-6)
        assertEquals(0.0, draftedLine.end.y, 1e-6)
    }

    @Test
    fun `cad master codec round trip preserves hatch multiline mtext blocks layouts and ordinate dims`() {
        val doc = CadDocument(
            name = "CadMasterSuite",
            projectGroup = "Structural Engineering",
            units = CadUnits.METERS,
            entities = listOf(
                com.example.cad.model.CadEntity.CadHatch(
                    layerName = "0",
                    boundary = listOf(Vec2(0.0, 0.0), Vec2(20.0, 0.0), Vec2(20.0, 10.0), Vec2(0.0, 10.0)),
                    patternName = "ANSI31",
                    scale = 1.5,
                    angleDeg = 45.0,
                    solidFill = false
                ),
                com.example.cad.model.CadEntity.CadMultiline(
                    layerName = "0",
                    points = listOf(Vec2(0.0, 20.0), Vec2(40.0, 20.0), Vec2(40.0, 50.0)),
                    width = 6.0,
                    isClosed = false
                ),
                CadText(
                    layerName = "0",
                    position = Vec2(5.0, 5.0),
                    text = "LINE 1\nLINE 2",
                    height = 3.5,
                    isMultiline = true
                ),
                CadDimension(
                    dimType = DimensionType.ORDINATE,
                    p1 = Vec2(35.0, 18.0),
                    p2 = Vec2(35.0, 18.0),
                    dimLinePoint = Vec2(48.0, 18.0)
                )
            )
        )
        val out = ByteArrayOutputStream()
        com.example.cad.io.CadMasterCodec.write(doc, out)
        val decoded = com.example.cad.io.CadMasterCodec.read(ByteArrayInputStream(out.toByteArray()), "CadMasterSuite")
        assertEquals("Structural Engineering", decoded.projectGroup)
        assertEquals(CadUnits.METERS, decoded.units)
        assertEquals(4, decoded.entities.size)
        val hatch = decoded.entities[0] as com.example.cad.model.CadEntity.CadHatch
        assertEquals("ANSI31", hatch.patternName)
        assertEquals(4, hatch.boundary.size)
        val mline = decoded.entities[1] as com.example.cad.model.CadEntity.CadMultiline
        assertEquals(6.0, mline.width, 1e-6)
        val mtext = decoded.entities[2] as CadText
        assertTrue(mtext.isMultiline)
        assertTrue(mtext.text.contains("LINE 2"))
        val ordDim = decoded.entities[3] as CadDimension
        assertEquals(DimensionType.ORDINATE, ordDim.dimType)

        // DXF round-trip & SVG/PDF vector export on Hatch + Multiline + MText
        val dxfOut = ByteArrayOutputStream()
        DxfWriter.write(doc, dxfOut)
        val dxfParsed = DxfParser.parse(ByteArrayInputStream(dxfOut.toByteArray()), "CadMasterDxf")
        assertTrue(dxfParsed.entities.any { it is com.example.cad.model.CadEntity.CadHatch })
        assertTrue(dxfParsed.entities.any { it is com.example.cad.model.CadEntity.CadMultiline })

        val svgOut = ByteArrayOutputStream()
        CadVectorExporter.exportToSvg(doc, svgOut, ExportConfig(format = ExportFormat.SVG))
        assertTrue(svgOut.toString(Charsets.UTF_8.name()).contains("<polygon"))
    }

    @Test
    fun `cad master new tools align lengthen boundary node parallel otrack and cli commands work end to end`() {
        // CLI parsing for CAD MASTER tools
        assertEquals(ParsedCliInput.SwitchTool(ActiveTool.Draw(DrawTool.MULTILINE), "MLINE: Specify start point of multiline"), CommandProcessor.parse("ML", null))
        assertEquals(ParsedCliInput.SwitchTool(ActiveTool.Draw(DrawTool.HATCH), "HATCH: Tap inside closed boundary or pick boundary vertices"), CommandProcessor.parse("H", null))
        assertEquals(ParsedCliInput.SwitchTool(ActiveTool.Draw(DrawTool.BOUNDARY), "BOUNDARY: Tap inside closed contour to extract boundary polyline"), CommandProcessor.parse("BO", null))
        assertEquals(ParsedCliInput.SwitchTool(ActiveTool.Draw(DrawTool.MTEXT), "MTEXT: Specify insertion point for multiline text"), CommandProcessor.parse("MT", null))
        assertEquals(ParsedCliInput.SwitchTool(ActiveTool.Draw(DrawTool.BLOCK), "BLOCK: Configure block definition from selected entities"), CommandProcessor.parse("B", null))
        assertEquals(ParsedCliInput.SwitchTool(ActiveTool.Draw(DrawTool.INSERT), "INSERT: Choose block to place on canvas"), CommandProcessor.parse("I", null))
        assertEquals(ParsedCliInput.OpenDialog("BLOCKS"), CommandProcessor.parse("BLOCKS", null))
        assertEquals(ParsedCliInput.OpenDialog("DESIGNPROPS"), CommandProcessor.parse("DESIGNPROPS", null))
        assertEquals(ParsedCliInput.OpenDialog("EXPLORER"), CommandProcessor.parse("EXPLORER", null))
        assertEquals(ParsedCliInput.SwitchTool(ActiveTool.Dimension(DimensionType.ORDINATE), "DIMORDINATE: Specify feature point, then leader endpoint"), CommandProcessor.parse("DOR", null))

        // Lengthen line by +15
        val line = CadLine(start = Vec2(0.0, 0.0), end = Vec2(10.0, 0.0))
        val longer = GeometryOperations.lengthenLine(line, Vec2(10.0, 0.0), 15.0)
        assertEquals(25.0, longer.start.distanceTo(longer.end), 1e-6)

        // Align segment from (0,0)-(10,0) onto (100,100)-(100,120)
        val aligned = GeometryOperations.alignEntities(
            listOf(line),
            Vec2(0.0, 0.0),
            Vec2(100.0, 100.0),
            Vec2(10.0, 0.0),
            Vec2(100.0, 120.0)
        ).first() as CadLine
        assertEquals(100.0, aligned.start.x, 1e-6)
        assertEquals(100.0, aligned.start.y, 1e-6)
        assertEquals(100.0, aligned.end.x, 1e-6)
        assertEquals(110.0, aligned.end.y, 1e-6)

        // Boundary detection inside enclosed rectangle
        val box = CadPolyline(
            points = listOf(Vec2(0.0, 0.0), Vec2(40.0, 0.0), Vec2(40.0, 30.0), Vec2(0.0, 30.0)),
            isClosed = true
        )
        val detectedBoundary = GeometryOperations.findClosedBoundaryAt(Vec2(20.0, 15.0), listOf(box))
        assertNotNull(detectedBoundary)
        assertEquals(4, detectedBoundary!!.size)

        // Osnap NODE on CadPoint + OTRACK alignment
        val ptEntity = com.example.cad.model.CadEntity.CadPoint(position = Vec2(25.0, 40.0))
        val nodeSnap = SnapEngine.resolveSnap(
            rawWorldPoint = Vec2(25.2, 40.2),
            anchorPoint = null,
            entities = listOf(ptEntity),
            blocks = emptyMap(),
            visibleLayerNames = setOf("0"),
            snapSettings = SnapSettings(osnapEnabled = true, enabledOsnaps = setOf(OsnapType.NODE)),
            snapToleranceWorld = 2.0
        )
        assertEquals(OsnapType.NODE, nodeSnap.osnapType)

        // OTRACK snaps cursor X onto anchor X=25.0 when tracking is enabled
        val otrackRes = SnapEngine.resolveSnap(
            rawWorldPoint = Vec2(25.4, 80.0),
            anchorPoint = Vec2(25.0, 10.0),
            entities = listOf(ptEntity),
            blocks = emptyMap(),
            visibleLayerNames = setOf("0"),
            snapSettings = SnapSettings(osnapEnabled = true, osnapTrackingEnabled = true, polarTracking = false),
            snapToleranceWorld = 2.0
        )
        assertEquals(25.0, otrackRes.point.x, 1e-6)
        assertEquals(80.0, otrackRes.point.y, 1e-6)
    }

    @Test
    fun `cli commands toggle computer mode and mobile mode cleanly`() {
        assertEquals(ParsedCliInput.OpenDialog("COMPUTER_MODE_ON"), CommandProcessor.parse("DESKTOP", null))
        assertEquals(ParsedCliInput.OpenDialog("COMPUTER_MODE_ON"), CommandProcessor.parse("PCMODE", null))
        assertEquals(ParsedCliInput.OpenDialog("COMPUTER_MODE_ON"), CommandProcessor.parse("COMPUTER", null))
        assertEquals(ParsedCliInput.OpenDialog("COMPUTER_MODE_ON"), CommandProcessor.parse("CLASSIC", null))
        assertEquals(ParsedCliInput.OpenDialog("TABLET_MODE_ON"), CommandProcessor.parse("TABLET", null))
        assertEquals(ParsedCliInput.OpenDialog("TABLET_MODE_ON"), CommandProcessor.parse("TABMODE", null))
        assertEquals(ParsedCliInput.OpenDialog("COMPUTER_MODE_OFF"), CommandProcessor.parse("MOBILEMODE", null))
    }

    @Test
    fun `vector exporter renders all dimension types fixed plot scale and active layout title block`() {
        val layouts = listOf(
            com.example.cad.model.CadLayout(
                id = "sheet_a1",
                name = "Sheet-01",
                isModelSpace = false,
                titleBlockTitle = "BRIDGE ABUTMENT",
                titleBlockDrawingNo = "STR-402",
                titleBlockAuthor = "Eng. Karim"
            )
        )
        val doc = CadDocument(
            name = "DimVectorSpec",
            units = CadUnits.MILLIMETERS,
            layouts = layouts,
            activeLayoutId = "sheet_a1",
            entities = listOf(
                CadDimension(dimType = DimensionType.LINEAR, p1 = Vec2(0.0, 0.0), p2 = Vec2(100.0, 0.0), dimLinePoint = Vec2(50.0, -15.0)),
                CadDimension(dimType = DimensionType.ALIGNED, p1 = Vec2(0.0, 0.0), p2 = Vec2(60.0, 80.0), dimLinePoint = Vec2(20.0, 50.0)),
                CadDimension(dimType = DimensionType.RADIUS, p1 = Vec2(50.0, 50.0), p2 = Vec2(75.0, 50.0), dimLinePoint = Vec2(85.0, 50.0)),
                CadDimension(dimType = DimensionType.DIAMETER, p1 = Vec2(50.0, 50.0), p2 = Vec2(50.0, 70.0), dimLinePoint = Vec2(50.0, 85.0)),
                CadDimension(dimType = DimensionType.ANGULAR, p1 = Vec2(0.0, 0.0), p2 = Vec2(40.0, 0.0), p3 = Vec2(0.0, 40.0), dimLinePoint = Vec2(20.0, 20.0)),
                CadDimension(dimType = DimensionType.ARC_LENGTH, p1 = Vec2(0.0, 0.0), p2 = Vec2(20.0, 0.0), p3 = Vec2(0.0, 20.0), dimLinePoint = Vec2(18.0, 18.0)),
                CadDimension(dimType = DimensionType.ORDINATE, p1 = Vec2(35.0, 15.0), p2 = Vec2(35.0, 15.0), dimLinePoint = Vec2(55.0, 15.0)),
                CadDimension(dimType = DimensionType.LEADER, p1 = Vec2(10.0, 10.0), p2 = Vec2(30.0, 30.0), dimLinePoint = Vec2(45.0, 30.0), leaderLabel = "WELD TYP")
            )
        )

        val pdfOut = ByteArrayOutputStream()
        val cfg = ExportConfig(
            format = ExportFormat.PDF,
            paperSize = ExportPaperSize.A4,
            plotScale = ExportScalePreset.SCALE_1_1,
            includeTitleBlock = true
        )
        CadVectorExporter.exportToPdf(doc, pdfOut, cfg)
        val pdfText = pdfOut.toString(Charsets.US_ASCII.name())
        assertTrue(pdfText.contains("BRIDGE ABUTMENT"))
        assertTrue(pdfText.contains("STR-402"))
        assertTrue(pdfText.contains("WELD TYP"))
        assertTrue(pdfText.contains("Scale: 1:1"))

        val svgOut = ByteArrayOutputStream()
        CadVectorExporter.exportToSvg(doc, svgOut, cfg.copy(format = ExportFormat.SVG))
        val svgText = svgOut.toString(Charsets.UTF_8.name())
        assertTrue(svgText.contains("BRIDGE ABUTMENT"))
        assertTrue(svgText.contains("STR-402"))
        assertTrue(svgText.contains("WELD TYP"))
        assertTrue(svgText.contains("R25.00"))
        assertTrue(svgText.contains("Ø40.00") || svgText.contains("D40.00"))
    }

    @Test
    fun `sample drawings instantiate templates with custom format units and title block`() {
        val blank = SampleDrawings.instantiateTemplate(
            preset = CadTemplatePreset.BLANK,
            name = "CleanSheet",
            projectGroup = "Survey",
            units = CadUnits.METERS,
            sourceFormat = com.example.cad.model.CadSourceFormat.CADMASTER
        )
        assertEquals("CleanSheet", blank.name)
        assertEquals(0, blank.entities.size)
        assertEquals(CadUnits.METERS, blank.units)

        CadTemplatePreset.entries.filter { it != CadTemplatePreset.BLANK }.forEach { preset ->
            val created = SampleDrawings.instantiateTemplate(
                preset = preset,
                name = "Project_${preset.id}",
                projectGroup = "QA Team",
                units = CadUnits.MILLIMETERS,
                sourceFormat = com.example.cad.model.CadSourceFormat.DWG
            )
            assertEquals("Project_${preset.id}", created.name)
            assertEquals("QA Team", created.projectGroup)
            assertEquals(com.example.cad.model.CadSourceFormat.DWG, created.sourceFormat)
            assertTrue("Expected non-empty template ${preset.name}", created.entities.isNotEmpty())
            assertTrue(created.layouts.any { !it.isModelSpace && it.titleBlockTitle == "PROJECT_${preset.id}".uppercase() })
        }
    }
}
