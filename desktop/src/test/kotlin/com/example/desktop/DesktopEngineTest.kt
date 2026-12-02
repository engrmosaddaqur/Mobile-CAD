package com.example.desktop

import com.example.cad.engine.ActiveTool
import com.example.cad.engine.CadToolExecutor
import com.example.cad.engine.CommandProcessor
import com.example.cad.engine.LayerManagerService
import com.example.cad.engine.ParsedCliInput
import com.example.cad.engine.ToolNumericConfig
import com.example.cad.engine.ToolSession
import com.example.cad.engine.UndoRedoManager
import com.example.cad.geometry.CadFormatter
import com.example.cad.geometry.CadSpatialIndex
import com.example.cad.io.DxfParser
import com.example.cad.io.DxfWriter
import com.example.cad.io.ExportBackgroundMode
import com.example.cad.io.ExportColorMode
import com.example.cad.io.ExportConfig
import com.example.cad.io.ExportFormat
import com.example.cad.io.ExportPaperSize
import com.example.cad.io.SampleDrawings
import com.example.cad.model.CadAngleFormat
import com.example.cad.model.CadDocument
import com.example.cad.model.CadEntity.CadText
import com.example.cad.model.CadGridStyle
import com.example.cad.model.CadLayer
import com.example.cad.model.CadTextAlignment
import com.example.cad.model.CadTextFont
import com.example.cad.model.CadTextStyle
import com.example.cad.model.CadUnitFormat
import com.example.cad.model.CadUnits
import com.example.cad.model.CanvasBackgroundTheme
import com.example.cad.model.HardwareAccelConfig
import com.example.cad.model.SnapSettings
import com.example.cad.model.Vec2
import com.example.cad.model.WorkspaceCustomizationConfig
import com.example.cad.render.PreviewGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

class DesktopEngineTest {

    @Test
    fun `desktop engine formats architectural engineering and dms units accurately`() {
        val archHalf = CadFormatter.formatLength(24.5, CadUnits.INCHES, CadUnitFormat.ARCHITECTURAL, precision = 3)
        assertEquals("2'-1/2\"", archHalf)

        val archMixed = CadFormatter.formatLength(30.25, CadUnits.INCHES, CadUnitFormat.ARCHITECTURAL, precision = 2)
        assertEquals("2'-6 1/4\"", archMixed)

        val dms = CadFormatter.formatAngle(45.5, CadAngleFormat.DEG_MIN_SEC, precision = 1)
        assertTrue(dms.startsWith("45d30'"))
    }

    @Test
    fun `desktop viewport pans zooms and resets bounds accurately`() {
        val vp0 = DesktopViewport(centerWorld = Vec2.ZERO, zoom = 4.0, viewWidthPx = 800.0, viewHeightPx = 600.0)
        val pWorld = vp0.screenToWorld(200.0, 150.0)
        val vpZoomed = vp0.zoomAtScreenPoint(2.0, 200.0, 150.0, pushHistory = true)
        val pAfter = vpZoomed.screenToWorld(200.0, 150.0)
        assertEquals(pWorld.x, pAfter.x, 1e-6)
        assertEquals(pWorld.y, pAfter.y, 1e-6)
        assertEquals(4.0, vpZoomed.zoomPrevious().zoom, 1e-6)

        val centroidX = 280.0
        val centroidY = 220.0
        val beforePinch = vp0.screenToWorld(centroidX, centroidY)
        val pinched = vp0.applyPinchAndPan(0.0, 0.0, 2.0, centroidX, centroidY, zoomSensitivity = 1.0, panSensitivity = 1.0)
        val afterPinch = pinched.screenToWorld(centroidX, centroidY)
        assertEquals(beforePinch.x, afterPinch.x, 1e-6)
        assertEquals(beforePinch.y, afterPinch.y, 1e-6)
        assertEquals(8.0, pinched.zoom, 1e-6)
        val m = pinched.forwardMatrix()
        assertEquals(8.0, m.scaleX, 1e-6)
        assertEquals(-8.0, m.scaleY, 1e-6)
    }

    @Test
    fun `desktop renderer draws scene to offscreen image and exports svg without errors`() {
        val sample = SampleDrawings.architecturalStudioFloorPlan().let { d ->
            d.copy(
                layers = d.layers + CadLayer(name = "NOPLOT_NOTES", isPlottable = false),
                textStyles = d.textStyles + CadTextStyle(name = "CustomArch", fontFamily = CadTextFont.ARIAL_SANS, height = 4.5, isBold = true),
                entities = d.entities + CadText(
                    layerName = "NOPLOT_NOTES",
                    position = Vec2(10.0, 10.0),
                    text = "NON-PLOT GUIDE",
                    height = 4.0,
                    textStyleName = "CustomArch",
                    alignment = CadTextAlignment.CENTER
                )
            )
        }
        val img = BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB)
        val g2 = img.createGraphics()
        try {
            val vp = DesktopViewport(viewWidthPx = 800.0, viewHeightPx = 600.0)
            DesktopRenderer.renderScene(
                g2 = g2,
                doc = sample,
                viewport = vp,
                snapSettings = SnapSettings(gridStyle = CadGridStyle.DOTS),
                bgTheme = CanvasBackgroundTheme.CAD_BLACK,
                cursorWorld = Vec2(10.0, 10.0),
                snapResult = null,
                preview = PreviewGeometry()
            )
            DesktopRenderer.renderScene(
                g2 = g2,
                doc = sample,
                viewport = vp,
                snapSettings = SnapSettings(gridVisible = false),
                bgTheme = CanvasBackgroundTheme.PAPER_WHITE,
                cursorWorld = null,
                snapResult = null,
                preview = PreviewGeometry(),
                plotPreviewOnly = true
            )
            DesktopRenderer.renderScene(
                g2 = g2,
                doc = sample,
                viewport = vp,
                snapSettings = SnapSettings(gridVisible = true),
                bgTheme = CanvasBackgroundTheme.CAD_BLACK,
                cursorWorld = Vec2.ZERO,
                snapResult = null,
                preview = PreviewGeometry(),
                hardwareConfig = HardwareAccelConfig(
                    antiAliasingEnabled = false,
                    autoLodOptimization = true,
                    lodThresholdEntities = 300
                )
            )
            assertTrue(DesktopRenderer.lastRenderedVisibleCount >= 0)
        } finally {
            g2.dispose()
        }

        val tmpSvg = File.createTempFile("mcad_test_", ".svg")
        try {
            DesktopRenderer.exportSvg(sample, tmpSvg)
            val svgContent = tmpSvg.readText()
            assertTrue(svgContent.contains("<svg"))
            assertTrue(!svgContent.contains("NON-PLOT GUIDE"))
        } finally {
            tmpSvg.delete()
        }
    }

    @Test
    fun `dxf style table and layer plot flag round trip cleanly in shared engine`() {
        val doc = CadDocument(
            name = "DesktopRoundTrip",
            layers = listOf(
                CadLayer("0"),
                CadLayer("REF", isPlottable = false)
            ),
            textStyles = CadDocument.defaultTextStyles() + CadTextStyle(
                name = "ShopNote",
                fontFamily = CadTextFont.ROMANS_SERIF,
                height = 5.0,
                widthFactor = 0.85,
                obliqueAngleDeg = 10.0
            ),
            entities = listOf(
                CadText(layerName = "0", position = Vec2(5.0, 5.0), text = "NOTE 1", height = 5.0, textStyleName = "ShopNote")
            )
        )
        val out = ByteArrayOutputStream()
        DxfWriter.write(doc, out)
        val parsed = DxfParser.parse(ByteArrayInputStream(out.toByteArray()), "DesktopRoundTrip")
        val ref = parsed.layers.firstOrNull { it.name == "REF" }
        assertNotNull(ref)
        assertEquals(false, ref!!.isPlottable)
        val style = parsed.textStyles.firstOrNull { it.name == "ShopNote" }
        assertNotNull(style)
        assertEquals(0.85, style!!.widthFactor, 1e-2)
        val undoMgr = UndoRedoManager()
        undoMgr.record(doc, "Edit")
        assertTrue(undoMgr.canUndo)
        assertEquals(ParsedCliInput.OpenDialog("PREVIEW"), CommandProcessor.parse("PRE", null))
        assertEquals(ParsedCliInput.OpenDialog("CUSTOMIZE"), CommandProcessor.parse("CUI", null))
        val steps = CommandProcessor.expandMacroSteps("BOX50", WorkspaceCustomizationConfig())
        assertEquals(listOf("REC", "0,0", "50,50", "ZE"), steps)

        // Verify shared LayerManagerService + UndoRedoManager workflow on desktop
        val layerRes = LayerManagerService.createLayer(doc, "ELEC")
        assertTrue(layerRes.changed)
        assertTrue(undoMgr.recordIfChanged(doc, layerRes.document, layerRes.actionLabel))
        val lockedElec = LayerManagerService.toggleLock(layerRes.document, "ELEC")
        assertTrue("ELEC" in LayerManagerService.lockedLayerNames(lockedElec.document))
        val hiddenElec = LayerManagerService.toggleVisibility(lockedElec.document, "ELEC")
        assertTrue("ELEC" !in LayerManagerService.visibleLayerNames(hiddenElec.document))

        // Verify configurable PDF / PNG export on Desktop
        val tmpPdf = File.createTempFile("mcad_cfg_", ".pdf")
        val tmpPng = File.createTempFile("mcad_cfg_", ".png")
        try {
            DesktopRenderer.exportDocument(
                doc,
                tmpPdf,
                ExportConfig(
                    format = ExportFormat.PDF,
                    paperSize = ExportPaperSize.LETTER,
                    backgroundMode = ExportBackgroundMode.WHITE_PAPER,
                    colorMode = ExportColorMode.MONOCHROME
                )
            )
            assertTrue(tmpPdf.readText().startsWith("%PDF-1.4"))
            DesktopRenderer.exportDocument(doc, tmpPng, ExportConfig(format = ExportFormat.PNG))
            assertTrue(tmpPng.length() > 100L)
        } finally {
            tmpPdf.delete()
            tmpPng.delete()
        }

        // Verify ActiveTool.Dimensioning on Desktop shared engine
        val dimDoc = doc.copy(entities = doc.entities + com.example.cad.model.CadEntity.CadLine(layerName = "0", start = Vec2.ZERO, end = Vec2(12.0, 16.0)))
        val dimOutcome = CadToolExecutor.handlePointTap(
            activeTool = ActiveTool.Dimensioning,
            point = Vec2(6.0, 8.0),
            doc = dimDoc,
            session = ToolSession(),
            config = ToolNumericConfig(),
            hitToleranceWorld = 2.0,
            spatialIndex = CadSpatialIndex.build(dimDoc.entities, dimDoc.blocks)
        )
        assertNotNull(dimOutcome.measurement)
        assertTrue(dimOutcome.measurement!!.primaryValue.startsWith("20"))
    }

    @Test
    fun `desktop renderer and cadmaster codec handle hatches multilines mtext and vector toolbar icons`() {
        val doc = CadDocument(
            name = "DesktopCadMaster",
            entities = listOf(
                com.example.cad.model.CadEntity.CadHatch(
                    layerName = "0",
                    boundary = listOf(Vec2(0.0, 0.0), Vec2(30.0, 0.0), Vec2(30.0, 20.0), Vec2(0.0, 20.0)),
                    patternName = "ANSI31"
                ),
                com.example.cad.model.CadEntity.CadMultiline(
                    layerName = "0",
                    points = listOf(Vec2(0.0, 30.0), Vec2(40.0, 30.0), Vec2(40.0, 50.0)),
                    width = 5.0
                ),
                CadText(layerName = "0", position = Vec2(5.0, 5.0), text = "FLOOR\nPLAN", height = 4.0, isMultiline = true)
            )
        )
        val tmpCadMaster = File.createTempFile("cad_master_test_", ".cadmaster")
        try {
            tmpCadMaster.outputStream().use { com.example.cad.io.CadMasterCodec.write(doc, it) }
            val loaded = tmpCadMaster.inputStream().use {
                com.example.cad.io.CadMasterCodec.read(it, "DesktopCadMaster")
            }
            assertEquals(3, loaded.entities.size)

            val img = BufferedImage(640, 480, BufferedImage.TYPE_INT_RGB)
            val g2 = img.createGraphics()
            try {
                DesktopRenderer.renderScene(
                    g2 = g2,
                    doc = loaded,
                    viewport = DesktopViewport(viewWidthPx = 640.0, viewHeightPx = 480.0),
                    snapSettings = SnapSettings(showLineweights = true),
                    bgTheme = CanvasBackgroundTheme.CAD_BLACK,
                    cursorWorld = Vec2(10.0, 10.0),
                    snapResult = null,
                    preview = PreviewGeometry()
                )
            } finally {
                g2.dispose()
            }
        } finally {
            tmpCadMaster.delete()
        }

        // Ensure custom vector toolbar icons render cleanly across Draw, Modify, and Dimension sets
        val icon = DesktopToolbarIcons.drawToolIcon(com.example.cad.engine.DrawTool.MULTILINE, 20)
        assertEquals(20, icon.iconWidth)
        val modIcon = DesktopToolbarIcons.modifyToolIcon(com.example.cad.engine.ModifyTool.ALIGN, 20)
        assertEquals(20, modIcon.iconHeight)
        val dimIcon = DesktopToolbarIcons.dimensionToolIcon(com.example.cad.model.DimensionType.ORDINATE, 20)
        assertEquals(20, dimIcon.iconWidth)
    }

    @Test
    fun `desktop exports dwg binary and creates blank dwg drawings that re-open cleanly`() {
        val blankDwg = SampleDrawings.blankDrawing("NewFloorPlan", sourceFormat = com.example.cad.model.CadSourceFormat.DWG)
        assertEquals(com.example.cad.model.CadSourceFormat.DWG, blankDwg.sourceFormat)
        val populated = blankDwg.copy(
            layers = blankDwg.layers + CadLayer("WALLS", colorArgb = 0xFFFF0000.toInt()),
            entities = listOf(
                com.example.cad.model.CadEntity.CadLine(layerName = "WALLS", start = Vec2(0.0, 0.0), end = Vec2(250.0, 0.0)),
                com.example.cad.model.CadEntity.CadCircle(layerName = "0", center = Vec2(125.0, 50.0), radius = 25.0),
                CadText(layerName = "0", position = Vec2(10.0, 20.0), text = "HALLWAY", height = 6.0)
            )
        )
        val tmpDwg = File.createTempFile("mcad_desktop_", ".dwg")
        try {
            DesktopRenderer.exportDocument(populated, tmpDwg, ExportConfig(format = ExportFormat.DWG))
            assertTrue(tmpDwg.length() > 64L)
            val reopened = tmpDwg.inputStream().use {
                com.example.cad.io.DwgEngine.readDwg(it, "NewFloorPlan")
            }
            assertTrue("Expected Success opening exported DWG, got $reopened", reopened is com.example.cad.io.DwgOperationResult.Success)
            val loaded = (reopened as com.example.cad.io.DwgOperationResult.Success).document
            assertEquals(com.example.cad.model.CadSourceFormat.DWG, loaded.sourceFormat)
            assertTrue(loaded.layers.any { it.name == "WALLS" })
            assertEquals(3, loaded.entities.size)
        } finally {
            tmpDwg.delete()
        }
    }
}
