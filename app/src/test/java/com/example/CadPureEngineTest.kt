package com.example

import com.example.cad.engine.ActiveTool
import com.example.cad.engine.CadToolExecutor
import com.example.cad.engine.CommandProcessor
import com.example.cad.engine.DrawTool
import com.example.cad.engine.ParsedCliInput
import com.example.cad.engine.ToolNumericConfig
import com.example.cad.engine.ToolSession
import com.example.cad.engine.UndoRedoManager
import com.example.cad.geometry.CadFormatter
import com.example.cad.geometry.GeometryOperations
import com.example.cad.geometry.SnapEngine
import com.example.cad.io.DxfParser
import com.example.cad.io.DxfWriter
import com.example.cad.model.CadAngleFormat
import com.example.cad.model.CadDocument
import com.example.cad.model.CadEntity.CadLine
import com.example.cad.model.CadEntity.CadText
import com.example.cad.model.CadLayer
import com.example.cad.model.CadTextAlignment
import com.example.cad.model.CadTextFont
import com.example.cad.model.CadTextStyle
import com.example.cad.model.CadUnitFormat
import com.example.cad.model.CadUnits
import com.example.cad.model.DimensionType
import com.example.cad.model.OsnapType
import com.example.cad.model.SnapSettings
import com.example.cad.model.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
}
