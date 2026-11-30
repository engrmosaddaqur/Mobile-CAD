package com.example

import com.example.cad.engine.ActiveTool
import com.example.cad.engine.CadToolExecutor
import com.example.cad.engine.CommandProcessor
import com.example.cad.engine.DrawTool
import com.example.cad.engine.LayerManagerService
import com.example.cad.engine.ParsedCliInput
import com.example.cad.engine.ToolNumericConfig
import com.example.cad.engine.ToolSession
import com.example.cad.engine.UndoRedoManager
import com.example.cad.geometry.CadFormatter
import com.example.cad.geometry.GeometryEngine
import com.example.cad.geometry.GeometryOperations
import com.example.cad.geometry.SnapEngine
import com.example.cad.io.CadVectorExporter
import com.example.cad.io.DxfParser
import com.example.cad.io.DxfWriter
import com.example.cad.io.ExportBackgroundMode
import com.example.cad.io.ExportColorMode
import com.example.cad.io.ExportConfig
import com.example.cad.io.ExportFormat
import com.example.cad.io.ExportOrientation
import com.example.cad.io.ExportPaperSize
import com.example.cad.model.AciColors
import com.example.cad.model.CadAngleFormat
import com.example.cad.model.CadBlockDefinition
import com.example.cad.model.CadDocument
import com.example.cad.model.CadEntity.CadArc
import com.example.cad.model.CadEntity.CadCircle
import com.example.cad.model.CadEntity.CadLine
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
}
