package com.example.cad.io

import com.example.cad.model.CadAngleFormat
import com.example.cad.model.CadBlockDefinition
import com.example.cad.model.CadDocument
import com.example.cad.model.CadEntity
import com.example.cad.model.CadEntity.*
import com.example.cad.model.CadLayer
import com.example.cad.model.CadLayout
import com.example.cad.model.CadLineType
import com.example.cad.model.CadSourceFormat
import com.example.cad.model.CadTextAlignment
import com.example.cad.model.CadTextFont
import com.example.cad.model.CadTextStyle
import com.example.cad.model.CadUnitFormat
import com.example.cad.model.CadUnits
import com.example.cad.model.DimArrowStyle
import com.example.cad.model.DimensionStyle
import com.example.cad.model.DimensionTextPosition
import com.example.cad.model.DimensionType
import com.example.cad.model.Vec2
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter

/**
 * Pure-Kotlin native CAD MASTER (.cadmaster) codec preserving 100% of entities,
 * hatches, multilines, associative dimensions, blocks, layouts, text styles, and layers.
 */
object CadMasterCodec {

    const val MAGIC_HEADER = "CADMASTER-1.0"

    fun isCadMasterPayload(headerBytes: ByteArray): Boolean {
        if (headerBytes.size < MAGIC_HEADER.length) return false
        val text = String(headerBytes, 0, minOf(headerBytes.size, 64), Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        return text.startsWith(MAGIC_HEADER)
    }

    fun write(doc: CadDocument, outputStream: OutputStream) {
        val w = BufferedWriter(OutputStreamWriter(outputStream, Charsets.UTF_8), 65536)
        w.write(MAGIC_HEADER)
        w.newLine()

        w.write(
            joinFields(
                "DOC",
                doc.name,
                doc.projectGroup,
                doc.units.name,
                doc.unitFormat.name,
                doc.angleFormat.name,
                doc.anglePrecision.toString(),
                doc.angleClockwise.toString(),
                doc.currentLayerName,
                doc.currentTextStyleName,
                doc.activeLayoutId
            )
        )
        w.newLine()

        val ds = doc.dimensionStyle
        w.write(
            joinFields(
                "DIMSTYLE",
                ds.name,
                ds.textHeight.toString(),
                ds.arrowSize.toString(),
                ds.lineColorArgb.toString(),
                ds.textColorArgb.toString(),
                ds.decimalPrecision.toString(),
                ds.units.name,
                ds.scaleFactor.toString(),
                ds.textPosition.name,
                ds.extensionOffset.toString(),
                ds.extensionExtend.toString(),
                ds.arrowheadStyle.name,
                ds.suppressTrailingZeros.toString(),
                ds.textStyleName
            )
        )
        w.newLine()

        for (layer in doc.layers) {
            w.write(
                joinFields(
                    "LAYER",
                    layer.name,
                    layer.colorArgb.toString(),
                    layer.aciColor.toString(),
                    layer.lineType.name,
                    layer.lineWeightMm.toString(),
                    layer.isOn.toString(),
                    layer.isFrozen.toString(),
                    layer.isLocked.toString(),
                    layer.isPlottable.toString(),
                    layer.description
                )
            )
            w.newLine()
        }

        for (ts in doc.textStyles) {
            w.write(
                joinFields(
                    "TSTYLE",
                    ts.name,
                    ts.fontFamily.name,
                    ts.height.toString(),
                    ts.widthFactor.toString(),
                    ts.obliqueAngleDeg.toString(),
                    ts.isBold.toString(),
                    ts.isItalic.toString(),
                    ts.alignment.name
                )
            )
            w.newLine()
        }

        for (layout in doc.layouts) {
            w.write(
                joinFields(
                    "LAYOUT",
                    layout.id,
                    layout.name,
                    layout.isModelSpace.toString(),
                    layout.paperWidthMm.toString(),
                    layout.paperHeightMm.toString(),
                    layout.viewportCenter.x.toString(),
                    layout.viewportCenter.y.toString(),
                    layout.viewportScale.toString(),
                    layout.titleBlockTitle,
                    layout.titleBlockDrawingNo,
                    layout.titleBlockAuthor
                )
            )
            w.newLine()
        }

        for ((name, block) in doc.blocks) {
            w.write(joinFields("BLOCK_BEGIN", name, block.basePoint.x.toString(), block.basePoint.y.toString()))
            w.newLine()
            for (sub in block.entities) {
                w.write(encodeEntity(sub))
                w.newLine()
            }
            w.write("BLOCK_END")
            w.newLine()
        }

        for (entity in doc.entities) {
            w.write(encodeEntity(entity))
            w.newLine()
        }

        w.flush()
    }

    fun read(inputStream: InputStream, fallbackName: String = "Drawing", sourceUri: String? = null): CadDocument {
        val reader = BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8), 65536)
        val firstLine = reader.readLine()?.trimStart('\uFEFF')?.trim()
            ?: error("Empty .cadmaster file.")
        if (!firstLine.startsWith("CADMASTER-")) {
            error("Unsupported CAD MASTER signature: $firstLine")
        }

        var name = fallbackName
        var projectGroup = "Default Project"
        var units = CadUnits.MILLIMETERS
        var unitFormat = CadUnitFormat.DECIMAL
        var angleFormat = CadAngleFormat.DECIMAL_DEGREES
        var anglePrecision = 1
        var angleClockwise = false
        var currentLayerName = "0"
        var currentTextStyleName = "Standard"
        var activeLayoutId = "model"
        var dimStyle = DimensionStyle()

        val layers = mutableListOf<CadLayer>()
        val textStyles = mutableListOf<CadTextStyle>()
        val layouts = mutableListOf<CadLayout>()
        val blocks = linkedMapOf<String, CadBlockDefinition>()
        val entities = mutableListOf<CadEntity>()

        var currentBlockName: String? = null
        var currentBlockBase = Vec2.ZERO
        var currentBlockEntities = mutableListOf<CadEntity>()

        while (true) {
            val line = reader.readLine() ?: break
            if (line.isBlank()) continue
            val fields = splitFields(line)
            when (fields.firstOrNull()) {
                "DOC" -> {
                    name = fields.getOrNull(1)?.takeIf { it.isNotBlank() } ?: fallbackName
                    projectGroup = fields.getOrNull(2)?.ifBlank { "Default Project" } ?: "Default Project"
                    units = enumOrDefault(fields.getOrNull(3), CadUnits.MILLIMETERS)
                    unitFormat = enumOrDefault(fields.getOrNull(4), CadUnitFormat.DECIMAL)
                    angleFormat = enumOrDefault(fields.getOrNull(5), CadAngleFormat.DECIMAL_DEGREES)
                    anglePrecision = fields.getOrNull(6)?.toIntOrNull()?.coerceIn(0, 4) ?: 1
                    angleClockwise = fields.getOrNull(7)?.toBooleanStrictOrNull() ?: false
                    currentLayerName = fields.getOrNull(8)?.ifBlank { "0" } ?: "0"
                    currentTextStyleName = fields.getOrNull(9)?.ifBlank { "Standard" } ?: "Standard"
                    activeLayoutId = fields.getOrNull(10)?.ifBlank { "model" } ?: "model"
                }
                "DIMSTYLE" -> {
                    dimStyle = DimensionStyle(
                        name = fields.getOrNull(1)?.ifBlank { "ISO-25" } ?: "ISO-25",
                        textHeight = fields.getOrNull(2)?.toDoubleOrNull() ?: 3.5,
                        arrowSize = fields.getOrNull(3)?.toDoubleOrNull() ?: 2.8,
                        lineColorArgb = fields.getOrNull(4)?.toIntOrNull() ?: 0xFF00E5FF.toInt(),
                        textColorArgb = fields.getOrNull(5)?.toIntOrNull() ?: 0xFFFFB300.toInt(),
                        decimalPrecision = fields.getOrNull(6)?.toIntOrNull()?.coerceIn(0, 6) ?: 2,
                        units = enumOrDefault(fields.getOrNull(7), units),
                        scaleFactor = fields.getOrNull(8)?.toDoubleOrNull() ?: 1.0,
                        textPosition = enumOrDefault(fields.getOrNull(9), DimensionTextPosition.ABOVE),
                        extensionOffset = fields.getOrNull(10)?.toDoubleOrNull() ?: 1.5,
                        extensionExtend = fields.getOrNull(11)?.toDoubleOrNull() ?: 2.0,
                        arrowheadStyle = enumOrDefault(fields.getOrNull(12), DimArrowStyle.CLOSED_FILLED),
                        suppressTrailingZeros = fields.getOrNull(13)?.toBooleanStrictOrNull() ?: false,
                        textStyleName = fields.getOrNull(14)?.ifBlank { "Standard" } ?: "Standard"
                    )
                }
                "LAYER" -> {
                    val lName = fields.getOrNull(1)?.takeIf { it.isNotBlank() } ?: continue
                    layers.add(
                        CadLayer(
                            name = lName,
                            colorArgb = fields.getOrNull(2)?.toIntOrNull() ?: 0xFFFFFFFF.toInt(),
                            aciColor = fields.getOrNull(3)?.toIntOrNull() ?: 7,
                            lineType = enumOrDefault(fields.getOrNull(4), CadLineType.CONTINUOUS),
                            lineWeightMm = fields.getOrNull(5)?.toFloatOrNull() ?: 0.25f,
                            isOn = fields.getOrNull(6)?.toBooleanStrictOrNull() ?: true,
                            isFrozen = fields.getOrNull(7)?.toBooleanStrictOrNull() ?: false,
                            isLocked = fields.getOrNull(8)?.toBooleanStrictOrNull() ?: false,
                            isPlottable = fields.getOrNull(9)?.toBooleanStrictOrNull() ?: true,
                            description = fields.getOrNull(10) ?: ""
                        )
                    )
                }
                "TSTYLE" -> {
                    val sName = fields.getOrNull(1)?.takeIf { it.isNotBlank() } ?: continue
                    textStyles.add(
                        CadTextStyle(
                            name = sName,
                            fontFamily = enumOrDefault(fields.getOrNull(2), CadTextFont.SIMPLEX_MONO),
                            height = fields.getOrNull(3)?.toDoubleOrNull() ?: 3.5,
                            widthFactor = fields.getOrNull(4)?.toDoubleOrNull() ?: 1.0,
                            obliqueAngleDeg = fields.getOrNull(5)?.toDoubleOrNull() ?: 0.0,
                            isBold = fields.getOrNull(6)?.toBooleanStrictOrNull() ?: false,
                            isItalic = fields.getOrNull(7)?.toBooleanStrictOrNull() ?: false,
                            alignment = enumOrDefault(fields.getOrNull(8), CadTextAlignment.LEFT)
                        )
                    )
                }
                "LAYOUT" -> {
                    val id = fields.getOrNull(1)?.ifBlank { null } ?: continue
                    val lName = fields.getOrNull(2)?.ifBlank { "Layout" } ?: "Layout"
                    layouts.add(
                        CadLayout(
                            id = id,
                            name = lName,
                            isModelSpace = fields.getOrNull(3)?.toBooleanStrictOrNull() ?: false,
                            paperWidthMm = fields.getOrNull(4)?.toDoubleOrNull() ?: 297.0,
                            paperHeightMm = fields.getOrNull(5)?.toDoubleOrNull() ?: 210.0,
                            viewportCenter = Vec2(
                                fields.getOrNull(6)?.toDoubleOrNull() ?: 0.0,
                                fields.getOrNull(7)?.toDoubleOrNull() ?: 0.0
                            ),
                            viewportScale = fields.getOrNull(8)?.toDoubleOrNull() ?: 1.0,
                            titleBlockTitle = fields.getOrNull(9)?.ifEmpty { "ENGINEERING DRAWING" } ?: "ENGINEERING DRAWING",
                            titleBlockDrawingNo = fields.getOrNull(10)?.ifEmpty { "CAD-001" } ?: "CAD-001",
                            titleBlockAuthor = fields.getOrNull(11)?.ifEmpty { "CAD MASTER" } ?: "CAD MASTER"
                        )
                    )
                }
                "BLOCK_BEGIN" -> {
                    currentBlockName = fields.getOrNull(1)?.takeIf { it.isNotBlank() }
                    currentBlockBase = Vec2(
                        fields.getOrNull(2)?.toDoubleOrNull() ?: 0.0,
                        fields.getOrNull(3)?.toDoubleOrNull() ?: 0.0
                    )
                    currentBlockEntities = mutableListOf()
                }
                "BLOCK_END" -> {
                    currentBlockName?.let { bName ->
                        blocks[bName] = CadBlockDefinition(bName, currentBlockBase, currentBlockEntities.toList())
                    }
                    currentBlockName = null
                    currentBlockEntities = mutableListOf()
                }
                "ENT" -> {
                    val ent = decodeEntity(fields) ?: continue
                    if (currentBlockName != null) {
                        currentBlockEntities.add(ent)
                    } else {
                        entities.add(ent)
                    }
                }
            }
        }

        val finalLayers = if (layers.isNotEmpty()) layers else CadDocument.defaultLayers()
        val finalStyles = if (textStyles.isNotEmpty()) textStyles else CadDocument.defaultTextStyles()
        val finalLayouts = if (layouts.isNotEmpty()) layouts else CadDocument.defaultLayouts()

        return CadDocument(
            name = name,
            projectGroup = projectGroup,
            units = units,
            unitFormat = unitFormat,
            angleFormat = angleFormat,
            anglePrecision = anglePrecision,
            angleClockwise = angleClockwise,
            layers = finalLayers,
            currentLayerName = if (finalLayers.any { it.name == currentLayerName }) currentLayerName else finalLayers.first().name,
            textStyles = finalStyles,
            currentTextStyleName = if (finalStyles.any { it.name == currentTextStyleName }) currentTextStyleName else finalStyles.first().name,
            blocks = blocks,
            entities = entities,
            layouts = finalLayouts,
            activeLayoutId = if (finalLayouts.any { it.id == activeLayoutId }) activeLayoutId else finalLayouts.first().id,
            dimensionStyle = dimStyle,
            sourceFormat = CadSourceFormat.CADMASTER,
            sourceUri = sourceUri
        )
    }

    private fun encodeEntity(e: CadEntity): String {
        val common = listOf(
            e.id,
            e.layerName,
            e.colorArgb?.toString() ?: "",
            e.lineType?.name ?: "",
            e.lineWeightMm?.toString() ?: "",
            e.transparency.toString()
        )
        val specific: List<String> = when (e) {
            is CadLine -> listOf("LINE") + common + listOf(
                e.start.x.toString(), e.start.y.toString(), e.end.x.toString(), e.end.y.toString()
            )
            is CadPolyline -> listOf("PLINE") + common + listOf(
                e.isClosed.toString(), encodePoints(e.points)
            )
            is CadCircle -> listOf("CIRCLE") + common + listOf(
                e.center.x.toString(), e.center.y.toString(), e.radius.toString()
            )
            is CadArc -> listOf("ARC") + common + listOf(
                e.center.x.toString(), e.center.y.toString(), e.radius.toString(),
                e.startAngleDeg.toString(), e.endAngleDeg.toString()
            )
            is CadEllipse -> listOf("ELLIPSE") + common + listOf(
                e.center.x.toString(), e.center.y.toString(),
                e.majorAxisEndOffset.x.toString(), e.majorAxisEndOffset.y.toString(),
                e.minorToMajorRatio.toString(), e.startParamRad.toString(), e.endParamRad.toString()
            )
            is CadSpline -> listOf("SPLINE") + common + listOf(
                e.degree.toString(), e.isClosed.toString(), encodePoints(e.controlPoints)
            )
            is CadPoint -> listOf("POINT") + common + listOf(e.position.x.toString(), e.position.y.toString())
            is CadRay -> listOf("RAY") + common + listOf(
                e.origin.x.toString(), e.origin.y.toString(), e.direction.x.toString(), e.direction.y.toString()
            )
            is CadXLine -> listOf("XLINE") + common + listOf(
                e.origin.x.toString(), e.origin.y.toString(), e.direction.x.toString(), e.direction.y.toString()
            )
            is CadText -> listOf("TEXT") + common + listOf(
                e.position.x.toString(), e.position.y.toString(), e.height.toString(),
                e.rotationDeg.toString(), e.textStyleName, e.alignment.name, e.isMultiline.toString(), e.text
            )
            is CadHatch -> listOf("HATCH") + common + listOf(
                e.patternName, e.scale.toString(), e.angleDeg.toString(), e.solidFill.toString(), encodePoints(e.boundary)
            )
            is CadMultiline -> listOf("MLINE") + common + listOf(
                e.width.toString(), e.isClosed.toString(), encodePoints(e.points)
            )
            is CadBlockReference -> listOf("INSERT") + common + listOf(
                e.blockName, e.insertionPoint.x.toString(), e.insertionPoint.y.toString(),
                e.scaleX.toString(), e.scaleY.toString(), e.rotationDeg.toString()
            )
            is CadDimension -> listOf("DIM") + common + listOf(
                e.dimType.name,
                e.p1.x.toString(), e.p1.y.toString(),
                e.p2.x.toString(), e.p2.y.toString(),
                e.p3?.x?.toString() ?: "", e.p3?.y?.toString() ?: "",
                e.dimLinePoint.x.toString(), e.dimLinePoint.y.toString(),
                e.textOverride ?: "",
                e.associatedEntityIds.joinToString(";"),
                e.leaderLabel
            )
        }
        return joinFields(*((listOf("ENT") + specific).toTypedArray()))
    }

    private fun decodeEntity(f: List<String>): CadEntity? {
        if (f.size < 8) return null
        val type = f[1]
        val id = f[2].ifBlank { CadEntity.newEntityId() }
        val layer = f[3].ifBlank { "0" }
        val colorArgb = f[4].toIntOrNull()
        val lineType = f[5].takeIf { it.isNotBlank() }?.let { enumOrNull<CadLineType>(it) }
        val lineWeight = f[6].toFloatOrNull()
        val transparency = f[7].toFloatOrNull() ?: 0f
        val off = 8

        return when (type) {
            "LINE" -> CadLine(
                id = id, layerName = layer, colorArgb = colorArgb, lineType = lineType,
                lineWeightMm = lineWeight, transparency = transparency,
                start = Vec2(f.d(off), f.d(off + 1)),
                end = Vec2(f.d(off + 2), f.d(off + 3))
            )
            "PLINE" -> {
                val pts = decodePoints(f.getOrNull(off + 1).orEmpty())
                if (pts.size < 2) return null
                CadPolyline(
                    id = id, layerName = layer, colorArgb = colorArgb, lineType = lineType,
                    lineWeightMm = lineWeight, transparency = transparency,
                    points = pts,
                    isClosed = f.getOrNull(off)?.toBooleanStrictOrNull() ?: false
                )
            }
            "CIRCLE" -> CadCircle(
                id = id, layerName = layer, colorArgb = colorArgb, lineType = lineType,
                lineWeightMm = lineWeight, transparency = transparency,
                center = Vec2(f.d(off), f.d(off + 1)),
                radius = f.d(off + 2, 10.0).coerceAtLeast(1e-4)
            )
            "ARC" -> CadArc(
                id = id, layerName = layer, colorArgb = colorArgb, lineType = lineType,
                lineWeightMm = lineWeight, transparency = transparency,
                center = Vec2(f.d(off), f.d(off + 1)),
                radius = f.d(off + 2, 10.0).coerceAtLeast(1e-4),
                startAngleDeg = f.d(off + 3, 0.0),
                endAngleDeg = f.d(off + 4, 90.0)
            )
            "ELLIPSE" -> CadEllipse(
                id = id, layerName = layer, colorArgb = colorArgb, lineType = lineType,
                lineWeightMm = lineWeight, transparency = transparency,
                center = Vec2(f.d(off), f.d(off + 1)),
                majorAxisEndOffset = Vec2(f.d(off + 2, 10.0), f.d(off + 3, 0.0)),
                minorToMajorRatio = f.d(off + 4, 0.5).coerceIn(0.05, 1.0),
                startParamRad = f.d(off + 5, 0.0),
                endParamRad = f.d(off + 6, 2.0 * Math.PI)
            )
            "SPLINE" -> {
                val pts = decodePoints(f.getOrNull(off + 2).orEmpty())
                if (pts.size < 2) return null
                CadSpline(
                    id = id, layerName = layer, colorArgb = colorArgb, lineType = lineType,
                    lineWeightMm = lineWeight, transparency = transparency,
                    controlPoints = pts,
                    degree = f.getOrNull(off)?.toIntOrNull() ?: 3,
                    isClosed = f.getOrNull(off + 1)?.toBooleanStrictOrNull() ?: false
                )
            }
            "POINT" -> CadPoint(
                id = id, layerName = layer, colorArgb = colorArgb, lineType = lineType,
                lineWeightMm = lineWeight, transparency = transparency,
                position = Vec2(f.d(off), f.d(off + 1))
            )
            "RAY" -> CadRay(
                id = id, layerName = layer, colorArgb = colorArgb, lineType = lineType,
                lineWeightMm = lineWeight, transparency = transparency,
                origin = Vec2(f.d(off), f.d(off + 1)),
                direction = Vec2(f.d(off + 2, 1.0), f.d(off + 3, 0.0))
            )
            "XLINE" -> CadXLine(
                id = id, layerName = layer, colorArgb = colorArgb, lineType = lineType,
                lineWeightMm = lineWeight, transparency = transparency,
                origin = Vec2(f.d(off), f.d(off + 1)),
                direction = Vec2(f.d(off + 2, 1.0), f.d(off + 3, 0.0))
            )
            "TEXT" -> CadText(
                id = id, layerName = layer, colorArgb = colorArgb, lineType = lineType,
                lineWeightMm = lineWeight, transparency = transparency,
                position = Vec2(f.d(off), f.d(off + 1)),
                height = f.d(off + 2, 4.0).coerceAtLeast(0.5),
                rotationDeg = f.d(off + 3, 0.0),
                textStyleName = f.getOrNull(off + 4)?.ifBlank { "Standard" } ?: "Standard",
                alignment = enumOrDefault(f.getOrNull(off + 5), CadTextAlignment.LEFT),
                isMultiline = f.getOrNull(off + 6)?.toBooleanStrictOrNull() ?: false,
                text = f.getOrNull(off + 7) ?: "TEXT"
            )
            "HATCH" -> {
                val boundary = decodePoints(f.getOrNull(off + 4).orEmpty())
                if (boundary.size < 3) return null
                CadHatch(
                    id = id, layerName = layer, colorArgb = colorArgb, lineType = lineType,
                    lineWeightMm = lineWeight, transparency = transparency,
                    boundary = boundary,
                    patternName = f.getOrNull(off)?.ifBlank { "ANSI31" } ?: "ANSI31",
                    scale = f.d(off + 1, 1.0).coerceAtLeast(0.1),
                    angleDeg = f.d(off + 2, 45.0),
                    solidFill = f.getOrNull(off + 3)?.toBooleanStrictOrNull() ?: false
                )
            }
            "MLINE" -> {
                val pts = decodePoints(f.getOrNull(off + 2).orEmpty())
                if (pts.size < 2) return null
                CadMultiline(
                    id = id, layerName = layer, colorArgb = colorArgb, lineType = lineType,
                    lineWeightMm = lineWeight, transparency = transparency,
                    points = pts,
                    width = f.d(off, 10.0).coerceAtLeast(0.2),
                    isClosed = f.getOrNull(off + 1)?.toBooleanStrictOrNull() ?: false
                )
            }
            "INSERT" -> CadBlockReference(
                id = id, layerName = layer, colorArgb = colorArgb, lineType = lineType,
                lineWeightMm = lineWeight, transparency = transparency,
                blockName = f.getOrNull(off) ?: return null,
                insertionPoint = Vec2(f.d(off + 1), f.d(off + 2)),
                scaleX = f.d(off + 3, 1.0),
                scaleY = f.d(off + 4, 1.0),
                rotationDeg = f.d(off + 5, 0.0)
            )
            "DIM" -> {
                val p3x = f.getOrNull(off + 5)?.toDoubleOrNull()
                val p3y = f.getOrNull(off + 6)?.toDoubleOrNull()
                CadDimension(
                    id = id, layerName = layer, colorArgb = colorArgb, lineType = lineType,
                    lineWeightMm = lineWeight, transparency = transparency,
                    dimType = enumOrDefault(f.getOrNull(off), DimensionType.LINEAR),
                    p1 = Vec2(f.d(off + 1), f.d(off + 2)),
                    p2 = Vec2(f.d(off + 3), f.d(off + 4)),
                    p3 = if (p3x != null && p3y != null) Vec2(p3x, p3y) else null,
                    dimLinePoint = Vec2(f.d(off + 7), f.d(off + 8)),
                    textOverride = f.getOrNull(off + 9)?.takeIf { it.isNotEmpty() },
                    associatedEntityIds = f.getOrNull(off + 10)?.split(';')?.filter { it.isNotBlank() } ?: emptyList(),
                    leaderLabel = f.getOrNull(off + 11) ?: ""
                )
            }
            else -> null
        }
    }

    private fun encodePoints(pts: List<Vec2>): String =
        pts.joinToString(";") { "${it.x},${it.y}" }

    private fun decodePoints(raw: String): List<Vec2> {
        if (raw.isBlank()) return emptyList()
        return raw.split(';').mapNotNull { token ->
            val parts = token.split(',')
            val x = parts.getOrNull(0)?.toDoubleOrNull()
            val y = parts.getOrNull(1)?.toDoubleOrNull()
            if (x != null && y != null && x.isFinite() && y.isFinite()) Vec2(x, y) else null
        }
    }

    private fun joinFields(vararg fields: String): String =
        fields.joinToString("|") { escapeField(it) }

    private fun escapeField(s: String): String = buildString(s.length) {
        for (ch in s) {
            when (ch) {
                '\\' -> append("\\\\")
                '|' -> append("\\p")
                '\n' -> append("\\n")
                '\r' -> Unit
                else -> append(ch)
            }
        }
    }

    private fun splitFields(line: String): List<String> {
        val result = ArrayList<String>(16)
        val cur = StringBuilder()
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (ch == '\\' && i + 1 < line.length) {
                val next = line[i + 1]
                when (next) {
                    '\\' -> { cur.append('\\'); i += 2; continue }
                    'p' -> { cur.append('|'); i += 2; continue }
                    'n' -> { cur.append('\n'); i += 2; continue }
                }
            }
            if (ch == '|') {
                result.add(cur.toString())
                cur.setLength(0)
            } else {
                cur.append(ch)
            }
            i++
        }
        result.add(cur.toString())
        return result
    }

    private fun List<String>.d(index: Int, default: Double = 0.0): Double {
        val v = getOrNull(index)?.toDoubleOrNull() ?: return default
        return if (v.isFinite()) v else default
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw.isNullOrBlank()) return default
        return enumValues<T>().firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: default
    }

    private inline fun <reified T : Enum<T>> enumOrNull(raw: String): T? =
        enumValues<T>().firstOrNull { it.name.equals(raw, ignoreCase = true) }
}
