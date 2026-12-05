package com.example

import android.app.Application
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.cad.engine.ActiveTool
import com.example.cad.engine.CadWorkspaceViewModel
import com.example.cad.engine.CommandProcessor
import com.example.cad.engine.DrawTool
import com.example.cad.engine.ModifyTool
import com.example.cad.engine.ParsedCliInput
import com.example.cad.engine.UndoRedoManager
import com.example.cad.geometry.CadSpatialIndex
import com.example.cad.geometry.GeometryEngine
import com.example.cad.geometry.GeometryOperations
import com.example.cad.geometry.IntArrayList
import com.example.cad.geometry.SnapEngine
import com.example.cad.io.CadExportEngine
import com.example.cad.io.DwgBinaryDecoder
import com.example.cad.io.DwgEngine
import com.example.cad.io.DwgOperationResult
import com.example.cad.io.DwgReedSolomon
import com.example.cad.io.DwgSdkBridge
import com.example.cad.io.DxfParser
import com.example.cad.io.DxfWriter
import com.example.cad.io.SampleDrawings
import com.example.cad.model.Bounds2D
import com.example.cad.model.CadBlockDefinition
import com.example.cad.model.CadDocument
import com.example.cad.model.CadEntity
import com.example.cad.model.CadEntity.*
import com.example.cad.model.CadLayer
import com.example.cad.model.CadLineType
import com.example.cad.model.CadSourceFormat
import com.example.cad.model.CadUnits
import com.example.cad.model.DimensionType
import com.example.cad.model.OsnapType
import com.example.cad.model.SnapSettings
import com.example.cad.model.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CadEngineTest {

    @Test
    fun `dxf round trip preserves layers units blocks dimensions and coordinates`() {
        val sample = SampleDrawings.architecturalStudioFloorPlan()
        val out = ByteArrayOutputStream()
        DxfWriter.write(sample, out)

        val reparsed = DxfParser.parse(ByteArrayInputStream(out.toByteArray()), "RoundTrip")
        assertEquals(CadUnits.CENTIMETERS, reparsed.units)
        assertTrue(reparsed.layers.any { it.name == "WALLS" })
        assertTrue(reparsed.layers.any { it.name == "CENTERLINES" && it.lineType == CadLineType.CENTER })
        assertTrue(reparsed.blocks.containsKey("DOOR_900"))
        assertEquals(sample.entities.size, reparsed.entities.size)
        assertTrue(reparsed.importWarnings.isEmpty())
    }

    @Test
    fun `large dxf file with 2500 entities parses and writes accurately`() {
        val many = (0 until 2500).map { i ->
            CadLine(
                layerName = if (i % 2 == 0) "0" else "HIDDEN",
                start = Vec2(i * 1.0, 0.0),
                end = Vec2(i * 1.0, 50.0)
            )
        }
        val doc = CadDocument(name = "LargeStressTest", entities = many)
        val out = ByteArrayOutputStream()
        DxfWriter.write(doc, out)
        val parsed = DxfParser.parse(ByteArrayInputStream(out.toByteArray()), "LargeStressTest")
        assertEquals(2500, parsed.entities.size)
    }

    @Test
    fun `dxf parser reports informative warning on unsupported entities`() {
        val dxfWithUnsupported = """
            0
            SECTION
            2
            ENTITIES
            0
            LINE
            8
            0
            10
            0.0
            20
            0.0
            11
            10.0
            21
            0.0
            0
            3DSOLID
            8
            0
            0
            ENDSEC
            0
            EOF
        """.trimIndent()
        val parsed = DxfParser.parse(ByteArrayInputStream(dxfWithUnsupported.toByteArray()), "WarnTest")
        assertEquals(1, parsed.entities.size)
        assertTrue(parsed.importWarnings.firstOrNull()?.contains("3DSOLID") == true)
    }

    @Test
    fun `dwg engine detects binary version and delegates to native sdk bridge when present`() {
        val fakeBinaryHeader = "AC1032\u0000\u0000\u0000\u0000".toByteArray()
        val unsupported = DwgEngine.readDwg(ByteArrayInputStream(fakeBinaryHeader), "TestDwg")
        assertTrue(unsupported is DwgOperationResult.UnsupportedBinaryDwg)
        assertTrue((unsupported as DwgOperationResult.UnsupportedBinaryDwg).detectedVersion.contains("2018"))

        // Verify SDK integration bridge path
        val sampleOut = ByteArrayOutputStream()
        DxfWriter.write(SampleDrawings.mechanicalGearBracket(), sampleOut)
        val mockSdkBridge = object : DwgSdkBridge {
            override val sdkName = "TestSDK"
            override fun isNativeLibraryLoaded() = true
            override fun convertDwgToDxf(dwgBytes: ByteArray) = sampleOut.toByteArray()
            override fun convertDxfToDwg(dxfBytes: ByteArray, versionCode: String) = dwgBytesWithHeader(dxfBytes)
            private fun dwgBytesWithHeader(b: ByteArray) = "AC1024".toByteArray() + b
        }
        val success = DwgEngine.readDwg(ByteArrayInputStream(fakeBinaryHeader), "GearDwg", bridge = mockSdkBridge)
        assertTrue(success is DwgOperationResult.Success)
        assertTrue((success as DwgOperationResult.Success).document.entities.isNotEmpty())
    }

    @Test
    fun `dwg binary decoder opens R2000 AC1015 binary dwg with layers and geometric entities`() {
        val dwgBytes = buildSyntheticR2000DwgBytes()
        val result = DwgEngine.readDwg(ByteArrayInputStream(dwgBytes), "BuildingPlan")
        assertTrue("Expected Success but got $result", result is DwgOperationResult.Success)
        val doc = (result as DwgOperationResult.Success).document
        assertEquals(CadSourceFormat.DWG, doc.sourceFormat)
        assertTrue(doc.layers.any { it.name == "WALLS" })

        val line = doc.entities.filterIsInstance<CadLine>().firstOrNull()
        assertNotNull(line)
        assertEquals("WALLS", line!!.layerName)
        assertEquals(10.0, line.start.x, 1e-4)
        assertEquals(20.0, line.start.y, 1e-4)
        assertEquals(110.0, line.end.x, 1e-4)
        assertEquals(70.0, line.end.y, 1e-4)

        val circle = doc.entities.filterIsInstance<CadCircle>().firstOrNull()
        assertNotNull(circle)
        assertEquals(50.0, circle!!.center.x, 1e-4)
        assertEquals(50.0, circle.center.y, 1e-4)
        assertEquals(15.0, circle.radius, 1e-4)

        val arc = doc.entities.filterIsInstance<CadArc>().firstOrNull()
        assertNotNull(arc)
        assertEquals(25.0, arc!!.radius, 1e-4)
        assertEquals(0.0, arc.startAngleDeg, 1e-2)
        assertEquals(90.0, arc.endAngleDeg, 1e-2)

        val poly = doc.entities.filterIsInstance<CadPolyline>().firstOrNull()
        assertNotNull(poly)
        assertTrue(poly!!.isClosed)
        assertEquals(3, poly.points.size)
        assertEquals(40.0, poly.points[2].y, 1e-4)
    }

    @Test
    fun `dwg binary decoder unpacks R2004 AC1018 lz77 compressed pages and decodes entities`() {
        // 1. Verify R2004 LZ77 decompressor with literal run + backreference + termination opcode (0x11, 0x00, 0x00)
        val payload = byteArrayOf(
            0x03, // literal len = 3 + 3 = 6
            'A'.code.toByte(), 'B'.code.toByte(), 'C'.code.toByte(), 'D'.code.toByte(), 'E'.code.toByte(), 'F'.code.toByte(),
            0x60, 0x01, // opcode >= 0x40: matchLen = (6-1)=5, matchOff = ((1<<2)|0)+1 = 5, tailLit=0
            0x11, 0x00, 0x00 // end stream
        )
        val decompressed = DwgBinaryDecoder.decompressR2004(payload, 0, payload.size, 11)
        assertEquals("ABCDEFBCDEF", decompressed.decodeToString())

        // 2. Build full synthetic AC1018 container wrapping our R2004 object/handle streams
        val dwgBytes = buildSyntheticR2004DwgBytes()
        val result = DwgEngine.readDwg(ByteArrayInputStream(dwgBytes), "SiteLayout2004")
        assertTrue("Expected R2004 Success but got $result", result is DwgOperationResult.Success)
        val doc = (result as DwgOperationResult.Success).document
        assertEquals(CadSourceFormat.DWG, doc.sourceFormat)
        val line = doc.entities.filterIsInstance<CadLine>().firstOrNull()
        assertNotNull(line)
        assertEquals(5.0, line!!.start.x, 1e-4)
        assertEquals(85.0, line.end.x, 1e-4)
        val circle = doc.entities.filterIsInstance<CadCircle>().firstOrNull()
        assertNotNull(circle)
        assertEquals(12.5, circle!!.radius, 1e-4)
    }

    @Test
    fun `spatial index accelerates 20000 entity hit testing window query and osnap`() {
        val entities = ArrayList<CadEntity>(20000)
        for (i in 0 until 20000) {
            val col = i % 200
            val row = i / 200
            val x0 = col * 10.0
            val y0 = row * 10.0
            if (i % 5 == 0) {
                entities.add(CadCircle(layerName = "0", center = Vec2(x0 + 5.0, y0 + 5.0), radius = 2.0))
            } else {
                entities.add(CadLine(layerName = "0", start = Vec2(x0, y0), end = Vec2(x0 + 8.0, y0 + 6.0)))
            }
        }

        val index = CadSpatialIndex.build(entities, emptyMap())
        assertEquals(20000, index.entityCount)
        assertEquals(3.0, index.totalBounds.minX, 1e-6)
        assertTrue(index.totalBounds.maxX >= 1995.0)

        // Frustum query near center (1200, 500) -> only tiny localized subset returned
        val hits = IntArrayList(64)
        val stamp = index.newStampBuffer()
        index.queryBounds(Bounds2D(1198.0, 498.0, 1212.0, 512.0), hits, stamp, 1)
        assertTrue("Expected localized query < 40 entities, got ${hits.size}", hits.size in 1..40)

        // Hit-test near circle at col=120, row=50 -> center=(1205, 505), radius=2 -> boundary at (1207, 505)
        val hit = GeometryEngine.hitTest(
            worldPoint = Vec2(1206.9, 505.0),
            entities = entities,
            toleranceWorld = 0.5,
            visibleLayerNames = setOf("0"),
            spatialIndex = index
        )
        assertTrue(hit is CadCircle)
        assertEquals(1205.0, (hit as CadCircle).center.x, 1e-4)

        // OSNAP center lock with spatial index
        val snap = SnapEngine.resolveSnap(
            rawWorldPoint = Vec2(1205.3, 505.2),
            anchorPoint = null,
            entities = entities,
            blocks = emptyMap(),
            visibleLayerNames = setOf("0"),
            snapSettings = SnapSettings(osnapEnabled = true),
            snapToleranceWorld = 1.5,
            spatialIndex = index
        )
        assertEquals(OsnapType.CENTER, snap.osnapType)
        assertEquals(1205.0, snap.point.x, 1e-4)
        assertEquals(505.0, snap.point.y, 1e-4)

        // Window selection box
        val selected = GeometryEngine.selectByRect(
            start = Vec2(98.0, 98.0),
            end = Vec2(120.0, 120.0),
            entities = entities,
            visibleLayerNames = setOf("0"),
            spatialIndex = index
        )
        assertTrue(selected.isNotEmpty() && selected.size < 20)
    }

    @Test
    fun `geometry operations trim extend fillet chamfer offset stretch and join work accurately`() {
        // Trim
        val horizontal = CadLine(start = Vec2(0.0, 0.0), end = Vec2(20.0, 0.0))
        val cutter = CadLine(start = Vec2(10.0, -5.0), end = Vec2(10.0, 5.0))
        val trimmed = GeometryOperations.trimEntity(horizontal, Vec2(15.0, 0.0), listOf(horizontal, cutter))
        assertNotNull(trimmed)
        assertEquals(1, trimmed!!.size)
        val kept = trimmed[0] as CadLine
        assertEquals(0.0, kept.start.x, 1e-3)
        assertEquals(10.0, kept.end.x, 1e-3)

        // Extend
        val shortLine = CadLine(start = Vec2(0.0, 0.0), end = Vec2(5.0, 0.0))
        val extended = GeometryOperations.extendEntity(shortLine, Vec2(4.9, 0.0), listOf(shortLine, cutter))
        assertNotNull(extended)
        assertEquals(10.0, extended!!.end.x, 1e-3)

        // Fillet
        val l1 = CadLine(start = Vec2(0.0, 0.0), end = Vec2(20.0, 0.0))
        val l2 = CadLine(start = Vec2(20.0, 0.0), end = Vec2(20.0, 20.0))
        val filletRes = GeometryOperations.filletLines(l1, l2, 4.0)
        assertNotNull(filletRes)
        assertNotNull(filletRes!!.third)
        assertEquals(4.0, filletRes.third!!.radius, 1e-3)

        // Offset
        val off = GeometryOperations.offset(horizontal, 5.0, Vec2(10.0, 10.0)) as CadLine
        assertEquals(5.0, off.start.y, 1e-3)

        // Join
        val seg1 = CadLine(start = Vec2(0.0, 0.0), end = Vec2(10.0, 0.0))
        val seg2 = CadLine(start = Vec2(10.0, 0.0), end = Vec2(10.0, 10.0))
        val joined = GeometryOperations.joinEntities(listOf(seg1, seg2))
        assertNotNull(joined)
        assertEquals(3, joined!!.points.size)

        // Stretch
        val stretched = GeometryOperations.stretch(
            horizontal,
            Bounds2D(15.0, -5.0, 25.0, 5.0),
            Vec2(5.0, 0.0)
        ) as CadLine
        assertEquals(0.0, stretched.start.x, 1e-3)
        assertEquals(25.0, stretched.end.x, 1e-3)
    }

    @Test
    fun `osnap resolves endpoint midpoint center and polar commands`() {
        val line = CadLine(start = Vec2(0.0, 0.0), end = Vec2(100.0, 0.0))
        val circle = CadCircle(center = Vec2(50.0, 50.0), radius = 10.0)
        val settings = SnapSettings(osnapEnabled = true)

        val endSnap = SnapEngine.resolveSnap(Vec2(1.5, 1.0), null, listOf(line), emptyMap(), setOf("0"), settings, 5.0)
        assertEquals(OsnapType.ENDPOINT, endSnap.osnapType)
        assertEquals(0.0, endSnap.point.x, 1e-3)

        val midSnap = SnapEngine.resolveSnap(Vec2(50.5, 1.0), null, listOf(line), emptyMap(), setOf("0"), settings, 5.0)
        assertEquals(OsnapType.MIDPOINT, midSnap.osnapType)
        assertEquals(50.0, midSnap.point.x, 1e-3)

        val cenSnap = SnapEngine.resolveSnap(Vec2(51.0, 50.5), null, listOf(circle), emptyMap(), setOf("0"), settings, 5.0)
        assertEquals(OsnapType.CENTER, cenSnap.osnapType)

        val cliDraw = CommandProcessor.parse("L", null) as ParsedCliInput.SwitchTool
        assertEquals(ActiveTool.Draw(DrawTool.LINE), cliDraw.tool)

        val polarPt = CommandProcessor.parse("@100<0", Vec2(10.0, 20.0)) as ParsedCliInput.PointCoordinate
        assertEquals(110.0, polarPt.point.x, 1e-3)
        assertEquals(20.0, polarPt.point.y, 1e-3)
    }

    @Test
    fun `exports produce valid pdf svg png and jpg outputs`() {
        val doc = SampleDrawings.mechanicalGearBracket()

        val pdfOut = ByteArrayOutputStream()
        CadExportEngine.exportToPdf(doc, pdfOut)
        assertTrue(pdfOut.toByteArray().decodeToString().startsWith("%PDF"))

        val svgOut = ByteArrayOutputStream()
        CadExportEngine.exportToSvg(doc, svgOut)
        val svgText = svgOut.toByteArray().decodeToString()
        assertTrue(svgText.contains("<svg") && svgText.contains("layer_PROFILE"))

        val pngOut = ByteArrayOutputStream()
        CadExportEngine.exportToRaster(doc, pngOut, Bitmap.CompressFormat.PNG, 400, 300)
        assertTrue(pngOut.size() > 100)

        val jpgOut = ByteArrayOutputStream()
        CadExportEngine.exportToRaster(doc, jpgOut, Bitmap.CompressFormat.JPEG, 400, 300)
        assertTrue(jpgOut.size() > 100)
    }

    @Test
    fun `undo redo manager supports multi step revert reapply branch clearing and depth cap`() {
        val manager = UndoRedoManager(defaultMaxDepth = 3)
        val doc0 = CadDocument(name = "Doc0")
        val doc1 = doc0.copy(entities = listOf(CadLine(start = Vec2(0.0, 0.0), end = Vec2(10.0, 0.0))))
        val doc2 = doc0.copy(entities = doc1.entities + CadCircle(center = Vec2(5.0, 5.0), radius = 3.0))
        val doc3 = doc0.copy(entities = doc2.entities + CadLine(start = Vec2(0.0, 10.0), end = Vec2(10.0, 10.0)))
        val doc4 = doc0.copy(entities = doc3.entities + CadLine(start = Vec2(10.0, 0.0), end = Vec2(10.0, 10.0)))

        manager.record(doc0, "Draw Line 1")
        manager.record(doc1, "Draw Circle")
        manager.record(doc2, "Draw Line 2")
        manager.record(doc3, "Draw Line 3") // exceeds depth=3, drops oldest (doc0)

        assertTrue(manager.canUndo)
        assertFalse(manager.canRedo)
        assertEquals(3, manager.undoCount)
        assertEquals(listOf("Draw Line 3", "Draw Line 2", "Draw Circle"), manager.undoHistoryLabels())
        assertEquals("Draw Line 3", manager.nextUndoLabel)

        // Multi-step undo (2 steps: doc4 -> doc2)
        val reverted = manager.undoSteps(doc4, 2)
        assertNotNull(reverted)
        assertEquals(2, reverted!!.document.entities.size)
        assertEquals("Draw Line 2", reverted.actionLabel)
        assertEquals(1, manager.undoCount)
        assertEquals(2, manager.redoCount)
        assertEquals(listOf("Draw Line 2", "Draw Line 3"), manager.redoHistoryLabels())

        // Redo 1 step (doc2 -> doc3)
        val reapplied = manager.redo(reverted.document)
        assertNotNull(reapplied)
        assertEquals(3, reapplied!!.document.entities.size)
        assertEquals(2, manager.undoCount)
        assertEquals(1, manager.redoCount)

        // Recording a new edit while redo stack has items clears the redo branch
        val branchedDoc = reapplied.document.copy(entities = reapplied.document.entities + CadPoint(position = Vec2(1.0, 1.0)))
        manager.record(reapplied.document, "Draw Point")
        assertFalse(manager.canRedo)
        assertEquals(0, manager.redoCount)
        assertNull(manager.redo(reapplied.document))
        assertEquals(4, branchedDoc.entities.size)
    }

    @Test
    fun `command processor parses undo and redo shortcuts with optional step counts`() {
        assertEquals(ParsedCliInput.UndoCommand(1), CommandProcessor.parse("u", null))
        assertEquals(ParsedCliInput.UndoCommand(1), CommandProcessor.parse("UNDO", null))
        assertEquals(ParsedCliInput.UndoCommand(3), CommandProcessor.parse("undo 3", null))
        assertEquals(ParsedCliInput.UndoCommand(2), CommandProcessor.parse("U 2", null))
        assertEquals(ParsedCliInput.RedoCommand(1), CommandProcessor.parse("REDO", null))
        assertEquals(ParsedCliInput.RedoCommand(4), CommandProcessor.parse("redo 4", null))
    }

    @Test
    fun `dxf parser loads files with utf8 bom leading blank lines and non finite coordinates`() {
        val messyDxf = "\uFEFF\n\n  \n0\nSECTION\n\n2\nENTITIES\n0\nLINE\n8\n0\n10\nNaN\n20\n5.0\n11\n25.0\n21\n15.0\n0\nENDSEC\n0\nEOF\n"
        val parsed = DxfParser.parse(ByteArrayInputStream(messyDxf.toByteArray()), "MessyDxf")
        assertEquals(1, parsed.entities.size)
        val line = parsed.entities.first() as CadLine
        assertEquals(0.0, line.start.x, 1e-6)
        assertEquals(5.0, line.start.y, 1e-6)
        assertEquals(25.0, line.end.x, 1e-6)
    }

    @Test
    fun `workspace viewmodel integrates undo redo for drafting cli layouts and vertex rollback`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = CadWorkspaceViewModel(app)
        vm.loadNewDocumentWithParams("UndoTest", "QA", CadUnits.MILLIMETERS)

        assertFalse(vm.uiState.value.canUndo)
        assertEquals(0, vm.uiState.value.document.entities.size)

        // Draw a LINE via CLI
        vm.submitCommandInput("L")
        vm.submitCommandInput("0,0")
        vm.submitCommandInput("100,0")
        assertEquals(1, vm.uiState.value.document.entities.size)
        assertTrue(vm.uiState.value.canUndo)
        assertEquals(1, vm.uiState.value.undoCount)
        assertEquals("LINE", vm.uiState.value.undoDescription)

        // Undo via CLI "U"
        vm.submitCommandInput("U")
        assertEquals(0, vm.uiState.value.document.entities.size)
        assertFalse(vm.uiState.value.canUndo)
        assertTrue(vm.uiState.value.canRedo)
        assertEquals("LINE", vm.uiState.value.redoDescription)

        // Redo via CLI "REDO"
        vm.submitCommandInput("REDO")
        assertEquals(1, vm.uiState.value.document.entities.size)
        assertTrue(vm.uiState.value.canUndo)
        assertFalse(vm.uiState.value.canRedo)

        // Buffered PLINE vertex undo removes last picked vertex before committing
        vm.submitCommandInput("PL")
        vm.submitCommandInput("0,0")
        vm.submitCommandInput("10,0")
        vm.submitCommandInput("10,10")
        assertEquals(3, vm.uiState.value.session.collectedPoints.size)
        vm.undo()
        assertEquals(2, vm.uiState.value.session.collectedPoints.size)
        vm.finishActiveTool()
        assertEquals(2, vm.uiState.value.document.entities.size)

        // Layout operations are also undoable
        val initialLayoutCount = vm.uiState.value.document.layouts.size
        vm.addLayout()
        assertEquals(initialLayoutCount + 1, vm.uiState.value.document.layouts.size)
        vm.undo()
        assertEquals(initialLayoutCount, vm.uiState.value.document.layouts.size)

        // Duplicate loadDrawing with same ID does not discard active edits/undo state
        val activeId = vm.uiState.value.document.id
        vm.loadDrawing(activeId, recoverAutosave = false)
        assertEquals(2, vm.uiState.value.document.entities.size)
        assertTrue(vm.uiState.value.canUndo)
    }

    @Test
    fun `cad formatter handles decimal architectural engineering fractional Scientific and angle formats`() {
        val arch = com.example.cad.geometry.CadFormatter.formatLength(
            value = 30.25,
            units = CadUnits.INCHES,
            format = com.example.cad.model.CadUnitFormat.ARCHITECTURAL,
            precision = 2
        )
        assertEquals("2'-6 1/4\"", arch)

        val eng = com.example.cad.geometry.CadFormatter.formatLength(
            value = 18.5,
            units = CadUnits.INCHES,
            format = com.example.cad.model.CadUnitFormat.ENGINEERING,
            precision = 1
        )
        assertEquals("1'-6.5\"", eng)

        val sci = com.example.cad.geometry.CadFormatter.formatLength(
            value = 1250.0,
            units = CadUnits.MILLIMETERS,
            format = com.example.cad.model.CadUnitFormat.SCIENTIFIC,
            precision = 2
        )
        assertTrue(sci.contains("E+") && sci.endsWith("mm"))

        val dms = com.example.cad.geometry.CadFormatter.formatAngle(
            angleDeg = 30.5,
            format = com.example.cad.model.CadAngleFormat.DEG_MIN_SEC,
            precision = 1
        )
        assertTrue(dms.startsWith("30d30'"))

        val grad = com.example.cad.geometry.CadFormatter.formatAngle(
            angleDeg = 90.0,
            format = com.example.cad.model.CadAngleFormat.GRADIANS,
            precision = 0
        )
        assertEquals("100g", grad)
    }

    @Test
    fun `dxf writer and parser preserve text styles units and layer plot flag`() {
        val doc = CadDocument(
            name = "StyleAndPlotTest",
            units = CadUnits.INCHES,
            unitFormat = com.example.cad.model.CadUnitFormat.ARCHITECTURAL,
            angleFormat = com.example.cad.model.CadAngleFormat.DEG_MIN_SEC,
            angleClockwise = true,
            layers = listOf(
                CadLayer("0"),
                CadLayer("DEFPOINTS", isPlottable = false, lineWeightMm = 0.09f)
            ),
            textStyles = CadDocument.defaultTextStyles() + com.example.cad.model.CadTextStyle(
                name = "NoteStyle",
                fontFamily = com.example.cad.model.CadTextFont.ROMANS_SERIF,
                height = 4.2,
                widthFactor = 0.85,
                obliqueAngleDeg = 12.0
            ),
            entities = listOf(
                CadText(
                    layerName = "DEFPOINTS",
                    position = Vec2(12.0, 24.0),
                    text = "NO PLOT",
                    height = 4.2,
                    textStyleName = "NoteStyle",
                    alignment = com.example.cad.model.CadTextAlignment.CENTER
                )
            )
        )
        val out = ByteArrayOutputStream()
        DxfWriter.write(doc, out)
        val parsed = DxfParser.parse(ByteArrayInputStream(out.toByteArray()), "StyleAndPlotTest")

        assertEquals(CadUnits.INCHES, parsed.units)
        assertEquals(com.example.cad.model.CadUnitFormat.ARCHITECTURAL, parsed.unitFormat)
        assertEquals(com.example.cad.model.CadAngleFormat.DEG_MIN_SEC, parsed.angleFormat)
        assertTrue(parsed.angleClockwise)

        val defLayer = parsed.layers.firstOrNull { it.name == "DEFPOINTS" }
        assertNotNull(defLayer)
        assertFalse(defLayer!!.isPlottable)

        val parsedStyle = parsed.textStyles.firstOrNull { it.name == "NoteStyle" }
        assertNotNull(parsedStyle)
        assertEquals(0.85, parsedStyle!!.widthFactor, 1e-2)
        assertEquals(12.0, parsedStyle.obliqueAngleDeg, 1e-2)

        val parsedTxt = parsed.entities.filterIsInstance<CadText>().firstOrNull()
        assertNotNull(parsedTxt)
        assertEquals("NoteStyle", parsedTxt!!.textStyleName)
        assertEquals(com.example.cad.model.CadTextAlignment.CENTER, parsedTxt.alignment)
    }

    @Test
    fun `snap engine respects independent X and Y grid snap spacing`() {
        val settings = SnapSettings(
            osnapEnabled = false,
            gridSnapEnabled = true,
            polarTracking = false,
            snapXSpacing = 5.0,
            snapYSpacing = 20.0
        )
        val res = SnapEngine.resolveSnap(
            rawWorldPoint = Vec2(14.0, 17.0),
            anchorPoint = null,
            entities = emptyList(),
            blocks = emptyMap(),
            visibleLayerNames = setOf("0"),
            snapSettings = settings,
            snapToleranceWorld = 2.0
        )
        assertEquals(15.0, res.point.x, 1e-6)
        assertEquals(20.0, res.point.y, 1e-6)
    }

    @Test
    fun `viewmodel supports full screen preview text styles layer isolate unit scaling and cli dialogs`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = CadWorkspaceViewModel(app)
        vm.loadNewDocumentWithParams("AutoCadParity", "QA", CadUnits.MILLIMETERS)

        // Draw a 100mm line
        vm.submitCommandInput("L")
        vm.submitCommandInput("0,0")
        vm.submitCommandInput("100,0")
        assertEquals(1, vm.uiState.value.document.entities.size)

        // Full screen and Plot preview toggles + CLI commands
        assertFalse(vm.uiState.value.isFullScreen)
        vm.submitCommandInput("FS")
        assertTrue(vm.uiState.value.isFullScreen)
        vm.toggleFullScreen()
        assertFalse(vm.uiState.value.isFullScreen)

        vm.submitCommandInput("PRE")
        assertTrue(vm.uiState.value.showPlotPreview)
        vm.setPlotPreview(false)
        assertFalse(vm.uiState.value.showPlotPreview)

        vm.submitCommandInput("ST")
        assertEquals("TEXTSTYLE", vm.uiState.value.pendingOpenDialog)
        vm.consumePendingDialog()
        assertNull(vm.uiState.value.pendingOpenDialog)

        // Create Text Style and place text
        vm.createTextStyle(
            com.example.cad.model.CadTextStyle(
                name = "TitleNote",
                fontFamily = com.example.cad.model.CadTextFont.ARIAL_SANS,
                height = 6.0,
                isBold = true
            )
        )
        assertEquals("TitleNote", vm.uiState.value.document.currentTextStyleName)

        vm.submitCommandInput("T")
        vm.submitCommandInput("50,25")
        assertNotNull(vm.uiState.value.pendingTextInsertAt)
        vm.commitPlacedText(
            position = Vec2(50.0, 25.0),
            text = "SECTION A-A",
            height = 6.0,
            rotationDeg = 0.0,
            styleName = "TitleNote",
            alignment = com.example.cad.model.CadTextAlignment.CENTER
        )
        assertNull(vm.uiState.value.pendingTextInsertAt)
        assertTrue(vm.uiState.value.document.entities.any { it is CadText && it.text == "SECTION A-A" && it.textStyleName == "TitleNote" })

        // Layer Isolate & Show All
        vm.createLayer("WALLS", 0xFFFF3B30.toInt(), 1)
        vm.isolateLayer("WALLS")
        assertTrue(vm.uiState.value.document.layerByName("WALLS").isOn)
        assertFalse(vm.uiState.value.document.layerByName("0").isOn)
        vm.showAllLayers()
        assertTrue(vm.uiState.value.document.layerByName("0").isOn)

        // Unit scaling: mm -> cm with scaleExistingGeometry = true should divide 100mm line -> 10cm
        vm.applyUnitSettings(
            units = CadUnits.CENTIMETERS,
            unitFormat = com.example.cad.model.CadUnitFormat.DECIMAL,
            precision = 2,
            angleFormat = com.example.cad.model.CadAngleFormat.DECIMAL_DEGREES,
            anglePrecision = 1,
            angleClockwise = false,
            scaleExistingGeometry = true
        )
        val scaledLine = vm.uiState.value.document.entities.filterIsInstance<CadLine>().first()
        assertEquals(10.0, scaledLine.end.x, 1e-4)
        assertEquals(CadUnits.CENTIMETERS, vm.uiState.value.document.units)
    }

    // ==================== Synthetic Binary DWG Builders for Unit Tests ====================

    private class DwgTestBitWriter {
        private val bytes = ArrayList<Byte>(256)
        private var currentByte = 0
        private var bitsUsed = 0
        var totalBitsWritten: Long = 0L
            private set

        fun writeBit(bit: Int) {
            currentByte = (currentByte shl 1) or (bit and 1)
            bitsUsed++
            totalBitsWritten++
            if (bitsUsed == 8) {
                bytes.add(currentByte.toByte())
                currentByte = 0
                bitsUsed = 0
            }
        }

        fun writeBits(value: Int, count: Int) {
            for (i in count - 1 downTo 0) {
                writeBit((value ushr i) and 1)
            }
        }

        fun writeBB(code: Int) = writeBits(code, 2)

        fun writeRawByte(v: Int) {
            for (i in 7 downTo 0) {
                writeBit((v ushr i) and 1)
            }
        }

        fun writeRawShortLE(v: Int) {
            writeRawByte(v and 0xFF)
            writeRawByte((v ushr 8) and 0xFF)
        }

        fun writeRawIntLE(v: Int) {
            for (i in 0 until 4) writeRawByte((v ushr (i * 8)) and 0xFF)
        }

        fun writeRawLongLE(v: Long) {
            for (i in 0 until 8) writeRawByte(((v ushr (i * 8)) and 0xFFL).toInt())
        }

        fun writeRawDoubleLE(d: Double) = writeRawLongLE(java.lang.Double.doubleToRawLongBits(d))

        fun writeBS(v: Int) {
            when {
                v == 0 -> writeBB(2)
                v == 256 -> writeBB(3)
                v in 1..255 -> { writeBB(1); writeRawByte(v) }
                else -> { writeBB(0); writeRawShortLE(v) }
            }
        }

        fun writeBL(v: Int) {
            when {
                v == 0 -> writeBB(2)
                v in 1..255 -> { writeBB(1); writeRawByte(v) }
                else -> { writeBB(0); writeRawIntLE(v) }
            }
        }

        fun writeBD(d: Double) {
            when (d) {
                0.0 -> writeBB(2)
                1.0 -> writeBB(1)
                else -> { writeBB(0); writeRawDoubleLE(d) }
            }
        }

        fun write3BD(x: Double, y: Double, z: Double = 0.0) {
            writeBD(x); writeBD(y); writeBD(z)
        }

        fun writeTV(text: String) {
            val raw = text.toByteArray(Charsets.UTF_8)
            writeBS(raw.size)
            for (b in raw) writeRawByte(b.toInt() and 0xFF)
        }

        fun writeHandle(code: Int, value: Long) {
            if (value == 0L) {
                writeBits(code, 4)
                writeBits(0, 4)
            } else {
                writeBits(code, 4)
                writeBits(1, 4)
                writeRawByte(value.toInt() and 0xFF)
            }
        }

        fun writeMS(v: Int) {
            writeRawShortLE(v and 0x7FFF)
        }

        fun toByteArray(): ByteArray {
            val copy = bytes.toMutableList()
            if (bitsUsed > 0) {
                copy.add((currentByte shl (8 - bitsUsed)).toByte())
            }
            return copy.toByteArray()
        }
    }

    private fun buildDwgObjectFrame(
        typeCode: Int,
        isR2004Plus: Boolean,
        writeData: (DwgTestBitWriter) -> Unit,
        writeHandles: ((DwgTestBitWriter) -> Unit)? = null
    ): ByteArray {
        val body = DwgTestBitWriter()
        body.writeBS(typeCode)
        // Reserve 32 bits for RL bitSize by building into temp writer first
        val dataPayload = DwgTestBitWriter()
        writeData(dataPayload)
        val payloadStartBits = 16 + 32 // BOT(BS=16 for typeCode or <=18, wait: use BS exact bit length)
        val typeHeader = DwgTestBitWriter().apply { writeBS(typeCode) }
        val handleStartBit = typeHeader.totalBitsWritten + 32L + dataPayload.totalBitsWritten

        val combined = DwgTestBitWriter()
        combined.writeBS(typeCode)
        combined.writeRawIntLE(handleStartBit.toInt())
        writeData(combined)
        writeHandles?.invoke(combined)
        val rawBody = combined.toByteArray()

        val frame = DwgTestBitWriter()
        frame.writeMS(rawBody.size)
        val full = frame.toByteArray() + rawBody
        return if (!isR2004Plus) full else full
    }

    private fun writeCommonEntityHeader(w: DwgTestBitWriter, handle: Long, aciColor: Int, isR2004: Boolean) {
        w.writeHandle(0, handle)
        w.writeBS(0) // eedSize
        w.writeBit(0) // graphicPresent = 0
        w.writeBB(2) // entMode = 2 (model space, no explicit owner handle)
        w.writeBL(0) // numReactors
        if (isR2004) w.writeBit(1) // xdicMissing = 1
        w.writeBit(1) // nolinks = 1
        // CMC
        w.writeBS(aciColor)
        if (isR2004) {
            w.writeBL(0)
            w.writeRawByte(0)
        }
        w.writeBD(1.0) // linetype scale
        w.writeBB(0) // ltypeFlags
        w.writeBB(0) // plotFlags
        w.writeBS(0) // invisibility
        w.writeRawByte(0) // lineweight
    }

    private fun encodeHandlesSection(entries: List<Pair<Long, Long>>): ByteArray {
        val payload = ByteArrayOutputStream()
        var lastH = 0L
        var lastO = 0L
        for ((h, o) in entries) {
            writeUmc(payload, h - lastH)
            writeMc(payload, o - lastO)
            lastH = h
            lastO = o
        }
        val body = payload.toByteArray()
        val blockSize = body.size + 2 // +2 CRC
        val out = ByteArrayOutputStream()
        out.write((blockSize ushr 8) and 0xFF)
        out.write(blockSize and 0xFF)
        out.write(body)
        out.write(0)
        out.write(0)
        return out.toByteArray()
    }

    private fun writeUmc(out: ByteArrayOutputStream, value: Long) {
        var v = value
        do {
            var b = (v and 0x7FL).toInt()
            v = v ushr 7
            if (v > 0) b = b or 0x80
            out.write(b)
        } while (v > 0)
    }

    private fun writeMc(out: ByteArrayOutputStream, value: Long) {
        var v = value
        while (v >= 0x40L) {
            out.write(((v and 0x7FL).toInt()) or 0x80)
            v = v ushr 7
        }
        out.write((v and 0x3FL).toInt())
    }

    private fun buildSyntheticR2000DwgBytes(): ByteArray {
        val buf = ByteArray(4096)
        "AC1015".toByteArray().copyInto(buf, 0)

        val layerOff = 0x100
        val lineOff = 0x200
        val circleOff = 0x300
        val arcOff = 0x400
        val polyOff = 0x500
        val handlesOff = 0x800

        // Layer (51), handle 2, name "WALLS"
        val layerBytes = buildDwgObjectFrame(51, isR2004Plus = false, writeData = { w ->
            w.writeHandle(0, 2L)
            w.writeBS(0) // eed
            w.writeBL(0) // numReactors
            w.writeTV("WALLS")
            w.writeBit(0)
            w.writeBS(0)
            w.writeBit(0)
            w.writeBS(0) // flags (on, unlocked, unfrozen)
            w.writeBS(1) // ACI red
        })
        layerBytes.copyInto(buf, layerOff)

        // Line (19), handle 3, layer 2
        val lineBytes = buildDwgObjectFrame(19, isR2004Plus = false, writeData = { w ->
            writeCommonEntityHeader(w, 3L, 256, isR2004 = false)
            w.writeBit(1) // zIsZero = 1
            w.writeRawDoubleLE(10.0)
            w.writeBB(3); w.writeRawDoubleLE(110.0)
            w.writeRawDoubleLE(20.0)
            w.writeBB(3); w.writeRawDoubleLE(70.0)
        }, writeHandles = { w ->
            w.writeHandle(0, 0L) // xdic
            w.writeHandle(0, 2L) // layer WALLS
        })
        lineBytes.copyInto(buf, lineOff)

        // Circle (18), handle 4, layer 2
        val circleBytes = buildDwgObjectFrame(18, isR2004Plus = false, writeData = { w ->
            writeCommonEntityHeader(w, 4L, 3, isR2004 = false)
            w.write3BD(50.0, 50.0)
            w.writeBD(15.0)
        }, writeHandles = { w ->
            w.writeHandle(0, 0L)
            w.writeHandle(0, 2L)
        })
        circleBytes.copyInto(buf, circleOff)

        // Arc (17), handle 5, layer 2
        val arcBytes = buildDwgObjectFrame(17, isR2004Plus = false, writeData = { w ->
            writeCommonEntityHeader(w, 5L, 5, isR2004 = false)
            w.write3BD(0.0, 0.0)
            w.writeBD(25.0)
            w.writeBit(1) // BT=0
            w.writeBit(1) // BE=default
            w.writeBD(0.0)
            w.writeBD(Math.PI / 2.0)
        }, writeHandles = { w ->
            w.writeHandle(0, 0L)
            w.writeHandle(0, 2L)
        })
        arcBytes.copyInto(buf, arcOff)

        // LWPolyline (77), handle 6, layer 2
        val polyBytes = buildDwgObjectFrame(77, isR2004Plus = false, writeData = { w ->
            writeCommonEntityHeader(w, 6L, 4, isR2004 = false)
            w.writeBS(512) // closed flag
            w.writeBL(3)
            w.writeRawDoubleLE(0.0); w.writeRawDoubleLE(0.0)
            w.writeBB(3); w.writeRawDoubleLE(40.0); w.writeBB(3); w.writeRawDoubleLE(0.0)
            w.writeBB(3); w.writeRawDoubleLE(40.0); w.writeBB(3); w.writeRawDoubleLE(40.0)
        }, writeHandles = { w ->
            w.writeHandle(0, 0L)
            w.writeHandle(0, 2L)
        })
        polyBytes.copyInto(buf, polyOff)

        val handlesSection = encodeHandlesSection(
            listOf(
                2L to layerOff.toLong(),
                3L to lineOff.toLong(),
                4L to circleOff.toLong(),
                5L to arcOff.toLong(),
                6L to polyOff.toLong()
            )
        )
        handlesSection.copyInto(buf, handlesOff)

        val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(0x15, 1) // 1 section locator
        buf[0x19] = 2 // record 2 = AcDb:Handles
        bb.putInt(0x1A, handlesOff)
        bb.putInt(0x1E, handlesSection.size)
        return buf
    }

    private fun buildSyntheticR2004DwgBytes(): ByteArray {
        // Object stream at local offsets 0x00 and 0x80
        val lineBytes = buildDwgObjectFrame(19, isR2004Plus = true, writeData = { w ->
            writeCommonEntityHeader(w, 2L, 1, isR2004 = true)
            w.writeBit(1)
            w.writeRawDoubleLE(5.0)
            w.writeBB(3); w.writeRawDoubleLE(85.0)
            w.writeRawDoubleLE(10.0)
            w.writeBB(3); w.writeRawDoubleLE(40.0)
        })
        val circleBytes = buildDwgObjectFrame(18, isR2004Plus = true, writeData = { w ->
            writeCommonEntityHeader(w, 3L, 2, isR2004 = true)
            w.write3BD(30.0, 30.0)
            w.writeBD(12.5)
        })

        val objStream = ByteArray(256)
        lineBytes.copyInto(objStream, 0)
        circleBytes.copyInto(objStream, 128)

        val handlesSection = encodeHandlesSection(listOf(2L to 0L, 3L to 128L))

        // Lay out data pages starting sequentially from file offset 0x100:
        // page 1 = AcDb:Handles, page 2 = AcDb:AcDbObjects, page 3 = SectionMap, then SectionPageMap at end
        val p1Off = 0x100
        val p1Size = 32 + handlesSection.size
        val p2Off = p1Off + p1Size
        val p2Size = 32 + objStream.size
        val secMapOff = p2Off + p2Size

        // Build Section Map (2 sections: AcDb:Handles, AcDb:AcDbObjects)
        val secMapBody = ByteBuffer.allocate(20 + 2 * (96 + 16)).order(ByteOrder.LITTLE_ENDIAN)
        secMapBody.putInt(0, 2) // numSections
        var pos = 20
        // Section 1: AcDb:Handles
        secMapBody.putLong(pos, handlesSection.size.toLong())
        secMapBody.putInt(pos + 8, 1)
        secMapBody.putInt(pos + 12, 0x7400)
        secMapBody.putInt(pos + 20, 1) // uncompressed
        "AcDb:Handles".toByteArray().copyInto(secMapBody.array(), pos + 32)
        pos += 96
        secMapBody.putInt(pos, 1) // pageNum = 1
        secMapBody.putInt(pos + 4, handlesSection.size)
        secMapBody.putLong(pos + 8, 0L)
        pos += 16

        // Section 2: AcDb:AcDbObjects
        secMapBody.putLong(pos, objStream.size.toLong())
        secMapBody.putInt(pos + 8, 1)
        secMapBody.putInt(pos + 12, 0x7400)
        secMapBody.putInt(pos + 20, 1) // uncompressed
        "AcDb:AcDbObjects".toByteArray().copyInto(secMapBody.array(), pos + 32)
        pos += 96
        secMapBody.putInt(pos, 2) // pageNum = 2
        secMapBody.putInt(pos + 4, objStream.size)
        secMapBody.putLong(pos + 8, 0L)

        val secMapRaw = secMapBody.array()
        val secMapPageSize = 20 + secMapRaw.size
        val pageMapOff = secMapOff + secMapPageSize

        // Section Page Map entries: (1, p1Size), (2, p2Size), (3, secMapPageSize)
        val pageMapRaw = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(1); putInt(p1Size)
            putInt(2); putInt(p2Size)
            putInt(3); putInt(secMapPageSize)
        }.array()
        val pageMapPageSize = 20 + pageMapRaw.size

        val out = ByteArray(pageMapOff + pageMapPageSize + 64)
        "AC1018".toByteArray().copyInto(out, 0)

        // Write masked data pages 1 & 2
        fun writeDataPage(fileOff: Int, payload: ByteArray) {
            val mask = 0x4164536b xor fileOff
            val hdr = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN)
            hdr.putInt(12, payload.size)
            for (k in 0 until 8) {
                hdr.putInt(k * 4, hdr.getInt(k * 4) xor mask)
            }
            hdr.array().copyInto(out, fileOff)
            payload.copyInto(out, fileOff + 32)
        }
        writeDataPage(p1Off, handlesSection)
        writeDataPage(p2Off, objStream)

        // Write system pages (uncompressed: compType = 1)
        fun writeSysPage(fileOff: Int, tag: Int, payload: ByteArray) {
            val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
            bb.putInt(fileOff, tag)
            bb.putInt(fileOff + 4, payload.size)
            bb.putInt(fileOff + 8, payload.size)
            bb.putInt(fileOff + 12, 1)
            payload.copyInto(out, fileOff + 20)
        }
        writeSysPage(secMapOff, 0x4163003B, secMapRaw)
        writeSysPage(pageMapOff, 0x41630E3B, pageMapRaw)

        // Write & LCG-encrypt 0x80..0xEC header
        val plainHdr = ByteArray(0x6C)
        "AcFssFcAJMB".toByteArray().copyInto(plainHdr, 0)
        ByteBuffer.wrap(plainHdr).order(ByteOrder.LITTLE_ENDIAN).apply {
            putLong(0x58, (pageMapOff - 0x100).toLong())
            putInt(0x60, 3) // sectionMapId = page 3
        }
        var seed = 1
        for (i in plainHdr.indices) {
            seed = seed * 0x343fd + 0x269ec3
            out[0x80 + i] = (plainHdr[i].toInt() xor (seed ushr 16)).toByte()
        }
        return out
    }

    @Test
    fun `dwg engine writes binary R2000 dwg and reads back layers and entities losslessly`() {
        val doc = CadDocument(
            name = "FullDwgRoundTrip",
            layers = listOf(
                CadLayer("0", colorArgb = 0xFFFFFFFF.toInt()),
                CadLayer("WALLS", colorArgb = 0xFFFF0000.toInt(), isOn = true, isLocked = true),
                CadLayer("HIDDEN_NOTES", colorArgb = 0xFF00FF00.toInt(), isOn = false)
            ),
            entities = listOf(
                CadLine(layerName = "WALLS", colorArgb = 0xFFFF0000.toInt(), start = Vec2(0.0, 0.0), end = Vec2(120.0, 45.0)),
                CadCircle(layerName = "0", center = Vec2(60.0, 22.5), radius = 18.0),
                CadArc(layerName = "WALLS", center = Vec2(0.0, 0.0), radius = 30.0, startAngleDeg = 15.0, endAngleDeg = 105.0),
                CadPolyline(layerName = "0", points = listOf(Vec2(10.0, 10.0), Vec2(30.0, 10.0), Vec2(30.0, 30.0)), isClosed = true),
                CadPoint(layerName = "0", position = Vec2(5.0, 5.0)),
                CadRay(layerName = "0", origin = Vec2(0.0, 0.0), direction = Vec2(1.0, 1.0)),
                CadXLine(layerName = "0", origin = Vec2(10.0, 0.0), direction = Vec2(0.0, 1.0)),
                CadEllipse(layerName = "0", center = Vec2(80.0, 80.0), majorAxisEndOffset = Vec2(20.0, 0.0), minorToMajorRatio = 0.5),
                CadSpline(layerName = "0", controlPoints = listOf(Vec2(0.0, 0.0), Vec2(25.0, 50.0), Vec2(50.0, 0.0))),
                CadText(layerName = "WALLS", position = Vec2(15.0, 60.0), text = "ROOM 101", height = 5.0, rotationDeg = 15.0),
                CadDimension(
                    layerName = "0",
                    dimType = DimensionType.LINEAR,
                    p1 = Vec2(0.0, 0.0),
                    p2 = Vec2(120.0, 0.0),
                    dimLinePoint = Vec2(60.0, -10.0),
                    textOverride = "120.0"
                ),
                CadHatch(layerName = "0", boundary = listOf(Vec2(0.0, 0.0), Vec2(10.0, 0.0), Vec2(10.0, 10.0), Vec2(0.0, 10.0))),
                CadMultiline(layerName = "0", points = listOf(Vec2(0.0, 100.0), Vec2(50.0, 100.0)), width = 6.0)
            )
        )

        val out = ByteArrayOutputStream()
        val ok = DwgEngine.writeDwg(doc, out)
        assertTrue(ok)
        val dwgBytes = out.toByteArray()
        assertEquals("AC1015", dwgBytes.copyOfRange(0, 6).decodeToString())

        val decodedRes = DwgEngine.readDwg(ByteArrayInputStream(dwgBytes), "FullDwgRoundTrip")
        assertTrue("Expected Success opening written DWG but got $decodedRes", decodedRes is DwgOperationResult.Success)
        val loaded = (decodedRes as DwgOperationResult.Success).document
        assertEquals(CadSourceFormat.DWG, loaded.sourceFormat)

        val walls = loaded.layers.firstOrNull { it.name == "WALLS" }
        assertNotNull(walls)
        assertTrue(walls!!.isLocked)
        val hidden = loaded.layers.firstOrNull { it.name == "HIDDEN_NOTES" }
        assertNotNull(hidden)
        assertFalse(hidden!!.isOn)

        val line = loaded.entities.filterIsInstance<CadLine>().firstOrNull()
        assertNotNull(line)
        assertEquals("WALLS", line!!.layerName)
        assertEquals(120.0, line.end.x, 1e-4)

        assertTrue(loaded.entities.any { it is CadCircle && kotlin.math.abs(it.radius - 18.0) < 1e-4 })
        assertTrue(loaded.entities.any { it is CadArc && kotlin.math.abs(it.endAngleDeg - 105.0) < 1e-2 })
        assertTrue(loaded.entities.any { it is CadPoint && kotlin.math.abs(it.position.x - 5.0) < 1e-4 })
        assertTrue(loaded.entities.any { it is CadRay })
        assertTrue(loaded.entities.any { it is CadXLine })
        assertTrue(loaded.entities.any { it is CadEllipse && kotlin.math.abs(it.minorToMajorRatio - 0.5) < 1e-4 })
        assertTrue(loaded.entities.any { it is CadSpline && it.controlPoints.size == 3 })
        assertTrue(loaded.entities.any { it is CadText && it.text == "ROOM 101" })
        assertTrue(loaded.entities.any { it is CadDimension && kotlin.math.abs(it.p2.x - 120.0) < 1e-2 && it.textOverride == "120.0" })
        assertTrue(loaded.entities.any { it is CadPolyline && it.isClosed && it.points.size == 3 })
        assertTrue(loaded.entities.any { it is CadHatch && it.boundary.size == 4 })
        assertTrue(loaded.entities.any { it is CadMultiline && kotlin.math.abs(it.width - 6.0) < 1e-4 })
    }

    @Test
    fun `dwg binary decoder handles real ODS R2010 AC1024 0x54 header lz77 tailLit and utf8 bom dxf dwg`() {
        // 1. Verify R2004/R2010 LZ77 decompressor preserves hadLiteralRun = true after tailLit > 0
        val comp = ByteArrayOutputStream()
        comp.write(byteArrayOf(0x03, 'K'.code.toByte(), '1'.code.toByte(), '2'.code.toByte(), '3'.code.toByte(), '4'.code.toByte(), '5'.code.toByte())) // 6 bytes (idx 0..5)
        // Repeat '5' 14*146 = 2044 times using 0xF0, 0x00 (matchLen=14, matchOff=1, tailLit=0) -> dIdx = 2050
        repeat(146) {
            comp.write(0xF0)
            comp.write(0x00)
        }
        // Match with tailLit = 1 -> writes 5 '5's + 'P', leaving hadLiteralRun = true -> dIdx = 2056
        comp.write(byteArrayOf(0x61, 0x00, 'P'.code.toByte()))
        // Opcode 0x02 (< 0x10), b0=0x01 -> matchOff = ((1 shl 2) or 0) + 0x801 = 2053 -> dIdx(2056) - 2053 = idx 3 ('3','4','5'), tailLit=2 ('Z','W')
        comp.write(byteArrayOf(0x02, 0x01, 'Z'.code.toByte(), 'W'.code.toByte()))
        comp.write(byteArrayOf(0x11, 0x00, 0x00))
        val compBytes = comp.toByteArray()
        val expectedSize = 6 + 2044 + 6 + 5
        val unpacked = DwgBinaryDecoder.decompressR2004(compBytes, 0, compBytes.size, expectedSize)
        assertEquals(expectedSize, unpacked.size)
        assertEquals('K', unpacked[0].toInt().toChar())
        assertEquals('P', unpacked[6 + 2044 + 5].toInt().toChar())
        assertEquals('3', unpacked[6 + 2044 + 6].toInt().toChar())
        assertEquals('Z', unpacked[expectedSize - 2].toInt().toChar())
        assertEquals('W', unpacked[expectedSize - 1].toInt().toChar())

        // 2. Real ODS AC1024 container with (0x54, 0x5C) header + 0x4163043B compSize at +8 + R2010 object framing
        val dwg2010 = buildSyntheticR2010OdsDwgBytes()
        val r2010Res = DwgEngine.readDwg(ByteArrayInputStream(dwg2010), "Plan2010")
        assertTrue("Expected R2010 Success but got $r2010Res", r2010Res is DwgOperationResult.Success)
        val doc2010 = (r2010Res as DwgOperationResult.Success).document
        assertEquals(CadSourceFormat.DWG, doc2010.sourceFormat)
        val line2010 = doc2010.entities.filterIsInstance<CadLine>().firstOrNull()
        assertNotNull(line2010)
        assertEquals(0xFF00AAFF.toInt(), line2010!!.colorArgb)
        assertEquals(12.0, line2010.start.x, 1e-4)
        assertEquals(88.0, line2010.end.x, 1e-4)

        // 3. UTF-8 BOM + whitespace DXF saved with .dwg extension opens directly
        val dxfAsDwg = "\uFEFF  \r\n999\r\nDXF-in-DWG\r\n0\r\nSECTION\r\n2\r\nENTITIES\r\n0\r\nLINE\r\n8\r\n0\r\n10\r\n0\r\n20\r\n0\r\n11\r\n50\r\n21\r\n50\r\n0\r\nENDSEC\r\n0\r\nEOF\r\n"
        val bomRes = DwgEngine.readDwg(ByteArrayInputStream(dxfAsDwg.toByteArray()), "WrappedDxf")
        assertTrue(bomRes is DwgOperationResult.Success)
        assertEquals(CadSourceFormat.DWG, (bomRes as DwgOperationResult.Success).document.sourceFormat)
        assertEquals(1, bomRes.document.entities.size)

        // 4. Valid empty DWG with >20 object table records (layers/dictionaries) & 0 entities opens cleanly with warning
        val emptyBuf = ByteArray(1024)
        "AC1015".toByteArray().copyInto(emptyBuf, 0)
        val manyHandles = (1L..25L).map { h -> h to 0x100L } // offset points to dummy frame with size 0 -> skipped cleanly
        val hs = encodeHandlesSection(manyHandles)
        hs.copyInto(emptyBuf, 0x200)
        val ebb = ByteBuffer.wrap(emptyBuf).order(ByteOrder.LITTLE_ENDIAN)
        ebb.putInt(0x15, 1)
        emptyBuf[0x19] = 2
        ebb.putInt(0x1A, 0x200)
        ebb.putInt(0x1E, hs.size)
        val emptyRes = DwgEngine.readDwg(ByteArrayInputStream(emptyBuf), "EmptyTemplate")
        assertTrue("Expected empty DWG to open as Success with warning, got $emptyRes", emptyRes is DwgOperationResult.Success)
        assertTrue((emptyRes as DwgOperationResult.Success).document.importWarnings.isNotEmpty())
    }

    private fun buildSyntheticR2010OdsDwgBytes(): ByteArray {
        val dataWriter = DwgTestBitWriter()
        dataWriter.writeBB(0); dataWriter.writeRawByte(19) // BOT = LINE (19)
        // Common entity data (R2010: no handle in data stream)
        dataWriter.writeBS(0) // eedSize
        dataWriter.writeBit(0) // graphicPresent
        dataWriter.writeBB(2) // entMode = model space
        dataWriter.writeBL(0) // numReactors
        dataWriter.writeBit(1) // xdicMissing
        dataWriter.writeBit(1) // nolinks
        // CMC R2004+ TrueColor 0xC200AAFF
        dataWriter.writeBS(0)
        dataWriter.writeBL(0xC200AAFF.toInt())
        dataWriter.writeRawByte(0)
        dataWriter.writeBD(1.0) // ltypeScale
        dataWriter.writeBB(0) // ltypeFlags
        dataWriter.writeBB(0) // plotFlags
        dataWriter.writeBB(0) // materialFlags
        dataWriter.writeRawByte(0) // shadowFlags
        dataWriter.writeBit(0); dataWriter.writeBit(0); dataWriter.writeBit(0) // visual styles
        dataWriter.writeBS(0) // invisibility
        dataWriter.writeRawByte(0) // lineweight
        // LINE coords
        dataWriter.writeBit(1) // zIsZero = 1
        dataWriter.writeRawDoubleLE(12.0)
        dataWriter.writeBB(3); dataWriter.writeRawDoubleLE(88.0)
        dataWriter.writeRawDoubleLE(5.0)
        dataWriter.writeBB(3); dataWriter.writeRawDoubleLE(25.0)
        dataWriter.writeBit(0) // R2010 String stream terminator bit = 0

        val handleWriter = DwgTestBitWriter()
        handleWriter.writeHandle(0, 0L)
        val handleBits = handleWriter.totalBitsWritten
        val umcBits = 8L
        val prePadBits = umcBits + dataWriter.totalBitsWritten + handleBits
        val padBits = ((8L - (prePadBits % 8L)) % 8L).toInt()

        // Build into single writer so bit offsets are exact
        val rawBody = ByteArrayOutputStream().let {
            val w = DwgTestBitWriter()
            w.writeRawByte(handleBits.toInt())
            w.writeBB(0); w.writeRawByte(19)
            w.writeBS(0); w.writeBit(0); w.writeBB(2); w.writeBL(0); w.writeBit(1); w.writeBit(1)
            w.writeBS(0); w.writeBL(0xC200AAFF.toInt()); w.writeRawByte(0)
            w.writeBD(1.0); w.writeBB(0); w.writeBB(0)
            w.writeBB(0); w.writeRawByte(0); w.writeBit(0); w.writeBit(0); w.writeBit(0)
            w.writeBS(0); w.writeRawByte(0)
            w.writeBit(1); w.writeRawDoubleLE(12.0); w.writeBB(3); w.writeRawDoubleLE(88.0)
            w.writeRawDoubleLE(5.0); w.writeBB(3); w.writeRawDoubleLE(25.0)
            w.writeBit(0)
            repeat(padBits) { w.writeBit(0) }
            w.writeHandle(0, 0L)
            w.toByteArray()
        }
        val frame = DwgTestBitWriter()
        frame.writeMS(rawBody.size)
        val objStream = frame.toByteArray() + rawBody

        val handlesSection = encodeHandlesSection(listOf(2L to 0L))

        val p1Off = 0x100
        val p1Size = 32 + handlesSection.size
        val p2Off = p1Off + p1Size
        val p2Size = 32 + objStream.size
        val secMapOff = p2Off + p2Size

        val secMapBody = ByteBuffer.allocate(20 + 2 * (96 + 16)).order(ByteOrder.LITTLE_ENDIAN)
        secMapBody.putInt(0, 2)
        var pos = 20
        secMapBody.putLong(pos, handlesSection.size.toLong())
        secMapBody.putInt(pos + 8, 1)
        secMapBody.putInt(pos + 12, 0x7400)
        secMapBody.putInt(pos + 20, 1)
        "AcDb:Handles".toByteArray().copyInto(secMapBody.array(), pos + 32)
        pos += 96
        secMapBody.putInt(pos, 1); secMapBody.putInt(pos + 4, handlesSection.size); secMapBody.putLong(pos + 8, 0L)
        pos += 16
        secMapBody.putLong(pos, objStream.size.toLong())
        secMapBody.putInt(pos + 8, 1)
        secMapBody.putInt(pos + 12, 0x7400)
        secMapBody.putInt(pos + 20, 1)
        "AcDb:AcDbObjects".toByteArray().copyInto(secMapBody.array(), pos + 32)
        pos += 96
        secMapBody.putInt(pos, 2); secMapBody.putInt(pos + 4, objStream.size); secMapBody.putLong(pos + 8, 0L)

        val secMapRaw = secMapBody.array()
        val secMapPageSize = 20 + secMapRaw.size
        val pageMapOff = secMapOff + secMapPageSize
        val pageMapRaw = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(1); putInt(p1Size)
            putInt(2); putInt(p2Size)
            putInt(3); putInt(secMapPageSize)
        }.array()
        val pageMapPageSize = 20 + pageMapRaw.size

        val out = ByteArray(pageMapOff + pageMapPageSize + 64)
        "AC1024".toByteArray().copyInto(out, 0)

        fun writeOdsDataPage(fileOff: Int, payload: ByteArray) {
            val mask = 0x4164536b xor fileOff
            val hdr = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN)
            hdr.putInt(0, 0x4163043B)
            hdr.putInt(8, payload.size) // ODS spec stores compSize at +8!
            for (k in 0 until 8) {
                hdr.putInt(k * 4, hdr.getInt(k * 4) xor mask)
            }
            hdr.array().copyInto(out, fileOff)
            payload.copyInto(out, fileOff + 32)
        }
        writeOdsDataPage(p1Off, handlesSection)
        writeOdsDataPage(p2Off, objStream)

        fun writeSysPage(fileOff: Int, tag: Int, payload: ByteArray) {
            val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
            bb.putInt(fileOff, tag)
            bb.putInt(fileOff + 4, payload.size)
            bb.putInt(fileOff + 8, payload.size)
            bb.putInt(fileOff + 12, 1)
            payload.copyInto(out, fileOff + 20)
        }
        writeSysPage(secMapOff, 0x4163003B, secMapRaw)
        writeSysPage(pageMapOff, 0x41630E3B, pageMapRaw)

        // Real ODS 0x54 / 0x5C header offsets!
        val plainHdr = ByteArray(0x6C)
        "AcFssFcAJMB".toByteArray().copyInto(plainHdr, 0)
        ByteBuffer.wrap(plainHdr).order(ByteOrder.LITTLE_ENDIAN).apply {
            putLong(0x54, (pageMapOff - 0x100).toLong())
            putInt(0x5C, 3)
        }
        var seed = 1
        for (i in plainHdr.indices) {
            seed = seed * 0x343fd + 0x269ec3
            out[0x80 + i] = (plainHdr[i].toInt() xor (seed ushr 16)).toByte()
        }
        return out
    }

    @Test
    fun `dwg binary round trip preserves blocks units mtext native hatch multiline and all dimension types`() {
        val doorBlock = CadBlockDefinition(
            name = "DOOR_SWING",
            basePoint = Vec2(0.0, 0.0),
            entities = listOf(
                CadLine(start = Vec2(0.0, 0.0), end = Vec2(0.0, 90.0)),
                CadArc(center = Vec2(0.0, 0.0), radius = 90.0, startAngleDeg = 0.0, endAngleDeg = 90.0)
            )
        )
        val doc = CadDocument(
            name = "ParityRoundTrip",
            units = CadUnits.INCHES,
            blocks = mapOf("DOOR_SWING" to doorBlock),
            entities = listOf(
                CadText(position = Vec2(10.0, 10.0), text = "Line 1\nLine 2", height = 4.0, isMultiline = true),
                CadHatch(
                    patternName = "ANSI31",
                    solidFill = false,
                    scale = 1.5,
                    angleDeg = 45.0,
                    boundary = listOf(Vec2(0.0, 0.0), Vec2(30.0, 0.0), Vec2(30.0, 20.0), Vec2(0.0, 20.0))
                ),
                CadMultiline(
                    points = listOf(Vec2(0.0, 50.0), Vec2(40.0, 50.0), Vec2(40.0, 80.0)),
                    width = 12.0,
                    isClosed = false
                ),
                CadBlockReference(
                    blockName = "DOOR_SWING",
                    insertionPoint = Vec2(100.0, 20.0),
                    scaleX = 1.2,
                    scaleY = 1.2,
                    rotationDeg = 90.0
                ),
                CadDimension(
                    dimType = DimensionType.ALIGNED,
                    p1 = Vec2(0.0, 0.0),
                    p2 = Vec2(30.0, 40.0),
                    dimLinePoint = Vec2(10.0, 50.0),
                    textOverride = "50.0"
                ),
                CadDimension(
                    dimType = DimensionType.ANGULAR,
                    p1 = Vec2(10.0, 0.0),
                    p2 = Vec2(0.0, 10.0),
                    p3 = Vec2(0.0, 0.0),
                    dimLinePoint = Vec2(8.0, 8.0),
                    textOverride = "90°"
                ),
                CadDimension(
                    dimType = DimensionType.DIAMETER,
                    p1 = Vec2(50.0, 50.0),
                    p2 = Vec2(70.0, 50.0),
                    dimLinePoint = Vec2(60.0, 50.0)
                ),
                CadDimension(
                    dimType = DimensionType.RADIUS,
                    p1 = Vec2(80.0, 80.0),
                    p2 = Vec2(95.0, 80.0),
                    dimLinePoint = Vec2(80.0, 80.0)
                ),
                CadDimension(
                    dimType = DimensionType.ORDINATE,
                    p1 = Vec2(25.0, 35.0),
                    p2 = Vec2(25.0, 55.0),
                    dimLinePoint = Vec2(25.0, 55.0)
                )
            )
        )

        val out = ByteArrayOutputStream()
        assertTrue(DwgEngine.writeDwg(doc, out))
        val res = DwgEngine.readDwg(ByteArrayInputStream(out.toByteArray()), "ParityRoundTrip")
        assertTrue("Expected Success but got $res", res is DwgOperationResult.Success)
        val loaded = (res as DwgOperationResult.Success).document

        assertEquals(CadUnits.INCHES, loaded.units)
        val loadedBlock = loaded.blocks["DOOR_SWING"]
        assertNotNull("Block DOOR_SWING should be decoded", loadedBlock)
        assertEquals(2, loadedBlock!!.entities.size)

        val insert = loaded.entities.filterIsInstance<CadBlockReference>().firstOrNull()
        assertNotNull(insert)
        assertEquals("DOOR_SWING", insert!!.blockName)
        assertEquals(1.2, insert.scaleX, 1e-4)
        assertEquals(90.0, insert.rotationDeg, 1e-2)

        val mtext = loaded.entities.filterIsInstance<CadText>().firstOrNull()
        assertNotNull(mtext)
        assertTrue(mtext!!.isMultiline)
        assertEquals("Line 1\nLine 2", mtext.text)

        val hatch = loaded.entities.filterIsInstance<CadHatch>().firstOrNull()
        assertNotNull(hatch)
        assertEquals("ANSI31", hatch!!.patternName)
        assertFalse(hatch.solidFill)
        assertEquals(1.5, hatch.scale, 1e-3)
        assertEquals(45.0, hatch.angleDeg, 1e-2)

        val mline = loaded.entities.filterIsInstance<CadMultiline>().firstOrNull()
        assertNotNull(mline)
        assertEquals(12.0, mline!!.width, 1e-3)
        assertEquals(3, mline.points.size)

        val dims = loaded.entities.filterIsInstance<CadDimension>()
        assertTrue(dims.any { it.dimType == DimensionType.ALIGNED && it.textOverride == "50.0" })
        assertTrue(dims.any { it.dimType == DimensionType.ANGULAR && it.p3 != null })
        assertTrue(dims.any { it.dimType == DimensionType.DIAMETER })
        assertTrue(dims.any { it.dimType == DimensionType.RADIUS })
        assertTrue(dims.any { it.dimType == DimensionType.ORDINATE })
    }

    @Test
    fun `reed solomon rs255_239 corrects up to 8 symbol errors per interleaved codeword`() {
        val original = ByteArray(500) { i -> ((i * 37 + 13) and 0xFF).toByte() }
        val blocks = 3
        val encoded = DwgReedSolomon.encodeInterleaved(original, blocks)
        assertEquals(blocks * 255, encoded.size)

        // Inject 8 arbitrary symbol corruptions into each of the 3 interleaved codewords
        val corrupted = encoded.copyOf()
        for (b in 0 until blocks) {
            for (errIdx in 0 until 8) {
                val symIdx = errIdx * 29 + 5
                val pos = symIdx * blocks + b
                corrupted[pos] = (corrupted[pos].toInt() xor (0x5A + errIdx)).toByte()
            }
        }

        val recovered = DwgReedSolomon.decodeInterleaved(corrupted, 0, blocks, original.size)
        assertTrue("Expected RS(255,239) to recover corrupted payload", recovered.contentEquals(original))
    }

    @Test
    fun `dwg binary decoder unpacks R2007 AC1021 reed solomon header pages and objects`() {
        val dwg2007 = buildSyntheticR2007DwgBytes()
        val res = DwgEngine.readDwg(ByteArrayInputStream(dwg2007), "R2007Plan")
        assertTrue("Expected R2007 Success but got $res", res is DwgOperationResult.Success)
        val doc = (res as DwgOperationResult.Success).document
        assertEquals(CadSourceFormat.DWG, doc.sourceFormat)
        val line = doc.entities.filterIsInstance<CadLine>().firstOrNull()
        assertNotNull(line)
        assertEquals(15.0, line!!.start.x, 1e-4)
        assertEquals(95.0, line.end.x, 1e-4)
    }

    private fun buildSyntheticR2007DwgBytes(): ByteArray {
        val rawBody = DwgTestBitWriter().let { w ->
            w.writeBS(19) // LINE
            // R2007 dataEndBit/bitSize placeholder (computed after data section)
            val data = DwgTestBitWriter()
            data.writeBS(0) // eed
            data.writeBit(0) // graphicPresent
            data.writeBB(2) // entMode
            data.writeBL(0) // numReactors
            data.writeBit(1) // xdicMissing
            data.writeBit(1) // nolinks
            // R2007 CMC
            data.writeBS(3) // green
            data.writeBL(0)
            data.writeRawByte(0)
            data.writeBD(1.0) // ltypeScale
            data.writeBB(0); data.writeBB(0)
            data.writeBB(0); data.writeRawByte(0); data.writeBit(0); data.writeBit(0); data.writeBit(0)
            data.writeBS(0); data.writeRawByte(0)
            // LINE geometry
            data.writeBit(1) // zIsZero = 1
            data.writeRawDoubleLE(15.0)
            data.writeBB(3); data.writeRawDoubleLE(95.0)
            data.writeRawDoubleLE(20.0)
            data.writeBB(3); data.writeRawDoubleLE(60.0)
            data.writeBit(0) // no string stream

            val typeHdrBits = DwgTestBitWriter().apply { writeBS(19) }.totalBitsWritten
            val handleStartBit = typeHdrBits + 32L + data.totalBitsWritten

            w.writeRawIntLE(handleStartBit.toInt())
            // Rewrite identical entity payload (R2007+ has no entity handle in data stream)
            w.writeBS(0); w.writeBit(0); w.writeBB(2); w.writeBL(0); w.writeBit(1); w.writeBit(1)
            w.writeBS(3); w.writeBL(0); w.writeRawByte(0)
            w.writeBD(1.0); w.writeBB(0); w.writeBB(0)
            w.writeBB(0); w.writeRawByte(0); w.writeBit(0); w.writeBit(0); w.writeBit(0)
            w.writeBS(0); w.writeRawByte(0)
            w.writeBit(1); w.writeRawDoubleLE(15.0); w.writeBB(3); w.writeRawDoubleLE(95.0)
            w.writeRawDoubleLE(20.0); w.writeBB(3); w.writeRawDoubleLE(60.0)
            w.writeBit(0)
            w.writeHandle(0, 0L)
            w.toByteArray()
        }
        val frame = DwgTestBitWriter()
        frame.writeMS(rawBody.size)
        val objStream = frame.toByteArray() + rawBody
        val handlesSection = encodeHandlesSection(listOf(2L to 0L))

        fun encodePage(raw: ByteArray): ByteArray {
            val blocks = ((raw.size + 238) / 239).coerceAtLeast(1)
            return DwgReedSolomon.encodeInterleaved(raw, blocks)
        }

        // Pages laid out sequentially from 0x480:
        // page 1 = AcDb:Handles, page 2 = AcDb:AcDbObjects, page 3 = SectionMap, finally PagesMap
        val p1Bytes = encodePage(handlesSection)
        val p2Bytes = encodePage(objStream)

        fun utf16SectionName(name: String): ByteArray = name.toByteArray(Charsets.UTF_16LE)
        val handlesName = utf16SectionName("AcDb:Handles")
        val objectsName = utf16SectionName("AcDb:AcDbObjects")
        val secMapBuf = ByteBuffer.allocate(64 + handlesName.size + 56 + 64 + objectsName.size + 56)
            .order(ByteOrder.LITTLE_ENDIAN)

        // Section 1: AcDb:Handles
        secMapBuf.putLong(handlesSection.size.toLong())
        secMapBuf.putLong(0x7400L)
        secMapBuf.putLong(0L)
        secMapBuf.putLong(0L)
        secMapBuf.putLong(handlesName.size.toLong())
        secMapBuf.putLong(0L)
        secMapBuf.putLong(0L)
        secMapBuf.putLong(1L) // numPages
        secMapBuf.put(handlesName)
        secMapBuf.putLong(0L) // startOffset
        secMapBuf.putLong(handlesSection.size.toLong())
        secMapBuf.putLong(1L) // pageId
        secMapBuf.putLong(handlesSection.size.toLong()) // uncompSize
        secMapBuf.putLong(0L) // compSize = 0 (uncompressed)
        secMapBuf.putLong(0L); secMapBuf.putLong(0L)

        // Section 2: AcDb:AcDbObjects
        secMapBuf.putLong(objStream.size.toLong())
        secMapBuf.putLong(0x7400L)
        secMapBuf.putLong(0L)
        secMapBuf.putLong(0L)
        secMapBuf.putLong(objectsName.size.toLong())
        secMapBuf.putLong(0L)
        secMapBuf.putLong(0L)
        secMapBuf.putLong(1L)
        secMapBuf.put(objectsName)
        secMapBuf.putLong(0L)
        secMapBuf.putLong(objStream.size.toLong())
        secMapBuf.putLong(2L) // pageId
        secMapBuf.putLong(objStream.size.toLong())
        secMapBuf.putLong(0L)
        secMapBuf.putLong(0L); secMapBuf.putLong(0L)

        val secMapRaw = secMapBuf.array()
        val p3Bytes = encodePage(secMapRaw)

        val pagesMapRaw = ByteBuffer.allocate(48).order(ByteOrder.LITTLE_ENDIAN).apply {
            putLong(p1Bytes.size.toLong()); putLong(1L)
            putLong(p2Bytes.size.toLong()); putLong(2L)
            putLong(p3Bytes.size.toLong()); putLong(3L)
        }.array()
        val pagesMapEncoded = encodePage(pagesMapRaw)
        val pagesMapOffset = 0x480L + p1Bytes.size + p2Bytes.size + p3Bytes.size

        // Build 3*239 RS header block
        val hdrPlain = ByteArray(3 * 239)
        ByteBuffer.wrap(hdrPlain).order(ByteOrder.LITTLE_ENDIAN).apply {
            putLong(0x18, 1L) // pagesMapFactor
            putLong(0x38, pagesMapOffset - 0x480L)
            putLong(0x50, 0L) // pagesMapCompSize = 0 (uncompressed)
            putLong(0x58, pagesMapRaw.size.toLong())
            putLong(0xB0, 0L) // sectionsMapCompSize = 0
            putLong(0xC0, 3L) // sectionsMapId = 3
            putLong(0xC8, secMapRaw.size.toLong())
            putLong(0xD8, 1L) // sectionsMapFactor
        }
        val hdrRs = DwgReedSolomon.encodeInterleaved(hdrPlain, 3)

        val totalLen = (pagesMapOffset + pagesMapEncoded.size).toInt() + 64
        val out = ByteArray(totalLen)
        "AC1021".toByteArray().copyInto(out, 0)
        hdrRs.copyInto(out, 0x80)
        var cursor = 0x480
        p1Bytes.copyInto(out, cursor); cursor += p1Bytes.size
        p2Bytes.copyInto(out, cursor); cursor += p2Bytes.size
        p3Bytes.copyInto(out, cursor); cursor += p3Bytes.size
        pagesMapEncoded.copyInto(out, pagesMapOffset.toInt())
        return out
    }

    @Test
    fun `viewmodel grip quick menu and dynamic input polar and delta commit geometry accurately`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = CadWorkspaceViewModel(app)
        vm.loadNewDocumentWithParams("TouchDraftingTest", "QA", CadUnits.MILLIMETERS)

        // 1. Dynamic Input in Polar mode finishes a LINE accurately
        vm.selectTool(ActiveTool.Draw(DrawTool.LINE))
        vm.submitDynamicInput(dx = 10.0, dy = 20.0) // anchor / first point at (10, 20)
        assertNotNull(vm.uiState.value.activeDynamicAnchor)
        vm.submitDynamicInput(distance = 50.0, angleDeg = 0.0)
        vm.finishActiveTool()

        val line = vm.uiState.value.document.entities.filterIsInstance<CadLine>().firstOrNull()
        assertNotNull(line)
        assertEquals(10.0, line!!.start.x, 1e-4)
        assertEquals(60.0, line.end.x, 1e-4)
        assertEquals(20.0, line.end.y, 1e-4)

        // 2. Armed Grip Stretch via Dynamic Input Delta moves line endpoint (grip 2)
        vm.startArmedGripStretch(line.id, gripIndex = 2)
        assertNotNull(vm.uiState.value.armedGripStretch)
        vm.submitDynamicInput(dx = 0.0, dy = 30.0)
        assertNull(vm.uiState.value.armedGripStretch)
        val stretched = vm.uiState.value.document.entities.filterIsInstance<CadLine>().first()
        assertEquals(60.0, stretched.end.x, 1e-4)
        assertEquals(50.0, stretched.end.y, 1e-4)

        // 3. Pre-anchored Grip Quick Copy duplicates entity cleanly
        vm.triggerGripQuickModify(ModifyTool.COPY, Vec2(10.0, 20.0), stretched.id)
        vm.submitDynamicInput(dx = 0.0, dy = 100.0)
        assertEquals(2, vm.uiState.value.document.entities.filterIsInstance<CadLine>().size)

        // 4. Pre-anchored Grip Quick Rotate rotates entity by exact angle
        val rotateTarget = vm.uiState.value.document.entities.filterIsInstance<CadLine>().first()
        vm.triggerGripQuickModify(ModifyTool.ROTATE, rotateTarget.start, rotateTarget.id)
        vm.submitDynamicInput(angleDeg = 90.0)
        val rotated = vm.uiState.value.document.entities.filterIsInstance<CadLine>().first { it.id == rotateTarget.id }
        // (10,20)->(60,50) delta=(50,30) rotated +90 deg -> delta=(-30, 50) -> end=(-20, 70)
        assertEquals(-20.0, rotated.end.x, 1e-3)
        assertEquals(70.0, rotated.end.y, 1e-3)

        // 5. Grip Quick Erase deletes selected entity cleanly
        vm.triggerGripQuickModify(ModifyTool.ERASE, rotated.start, rotated.id)
        assertEquals(1, vm.uiState.value.document.entities.filterIsInstance<CadLine>().size)
    }

    @Test
    fun `repository preserves lossless cadmaster sidecar supports duplicate and restores bak snapshot`() = kotlinx.coroutines.runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = com.example.data.CadDatabase.getInstance(app)
        val repo = com.example.data.CadFileRepository(app, db.recentDrawingDao())

        val docV1 = SampleDrawings.structuralSteelPortalFrame().copy(
            name = "SidecarBridge",
            projectGroup = "StructuralQA"
        )
        repo.saveDrawingInternal(docV1, clearRecovery = true)
        com.example.data.CadDocumentMemoryCache.remove(docV1.id)

        // Overwrite with docV2 -> creates .bak snapshot of docV1
        val docV2 = docV1.copy(entities = listOf(CadLine(start = Vec2.ZERO, end = Vec2(10.0, 0.0))))
        repo.saveDrawingInternal(docV2, clearRecovery = true)
        assertTrue(docV1.id in repo.listBackupIds())

        // Duplicate docV2 creates independent copy with Copy suffix
        val dup = repo.duplicateDrawing(docV2.id)
        assertNotNull(dup)
        assertEquals("SidecarBridge_Copy", dup!!.name)
        assertEquals(1, dup.entities.size)

        // Restore docV1 from .bak snapshot recovers original hatch/multiline entity count losslessly
        com.example.data.CadDocumentMemoryCache.remove(docV1.id)
        val restored = repo.restoreFromBackup(docV1.id)
        assertNotNull(restored)
        assertEquals(docV1.entities.size, restored!!.entities.size)
        assertTrue(restored.entities.any { it is CadHatch })

        val statsBeforeClean = repo.getLocalStorageStats()
        assertTrue(statsBeforeClean.drawingCount >= 2)
        assertTrue(statsBeforeClean.backupsBytes > 0L)
        repo.clearBackupsAndCache()
        assertTrue(repo.listBackupIds().isEmpty())
    }
}

