package com.example.cad.io

import com.example.cad.geometry.CadFormatter
import com.example.cad.geometry.GeometryEngine
import com.example.cad.geometry.GeometryOperations
import com.example.cad.model.Bounds2D
import com.example.cad.model.CadDocument
import com.example.cad.model.CadEntity
import com.example.cad.model.CadEntity.*
import com.example.cad.model.CadLayer
import com.example.cad.model.CadLineType
import com.example.cad.model.DimArrowStyle
import com.example.cad.model.DimensionType
import com.example.cad.model.Vec2
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Pure-Kotlin vector CAD exporter shared between Android and Windows Desktop builds.
 * Generates standards-compliant PDF 1.4 and W3C SVG 1.1 documents configured by [ExportConfig].
 */
object CadVectorExporter {

    private const val INK_DARK_ARGB = 0xFF101923.toInt()
    private const val INK_WHITE_ARGB = 0xFFECF2F8.toInt()

    fun resolvePlotEntities(doc: CadDocument, config: ExportConfig): List<CadEntity> {
        val layerMap = doc.layers.associateBy { it.name.uppercase() }
        return doc.entities.filter { entity ->
            val layer = layerMap[entity.layerName.uppercase()]
            layer == null || (layer.isOn && !layer.isFrozen && (!config.plottableLayersOnly || layer.isPlottable))
        }
    }

    fun resolveStrokeArgb(
        entityArgb: Int?,
        layer: CadLayer?,
        config: ExportConfig
    ): Int {
        if (config.isMonochrome) {
            return if (config.isWhiteBackground) INK_DARK_ARGB else INK_WHITE_ARGB
        }
        val base = entityArgb ?: layer?.colorArgb ?: 0xFFFFFFFF.toInt()
        val rgb = base and 0xFFFFFF
        return if (config.isWhiteBackground && (rgb == 0xFFFFFF || rgb == 0xECF2F8)) {
            INK_DARK_ARGB
        } else {
            base
        }
    }

    fun exportToPdf(
        doc: CadDocument,
        outputStream: OutputStream,
        config: ExportConfig = ExportConfig(format = ExportFormat.PDF)
    ) {
        val pageW = config.effectivePdfWidthPt()
        val pageH = config.effectivePdfHeightPt()
        val plotEntities = resolvePlotEntities(doc, config)
        val bounds = if (plotEntities.isNotEmpty()) {
            GeometryEngine.boundsOfAll(plotEntities, doc.blocks)
        } else {
            GeometryEngine.boundsOfAll(doc.entities, doc.blocks)
        }
        val pad = if (config.includeTitleBlock) 40.0 else 28.0
        val footerReserve = if (config.includeTitleBlock) 54.0 else 0.0
        val availW = max(20.0, pageW - pad * 2.0)
        val availH = max(20.0, pageH - pad * 2.0 - footerReserve)
        val bw = max(1e-3, bounds.width)
        val bh = max(1e-3, bounds.height)
        val (scale, resolvedScaleLabel) = config.computePdfScaleAndDescription(
            availWidthPt = availW,
            availHeightPt = availH,
            boundsWidthWorld = bw,
            boundsHeightWorld = bh,
            unitMmFactor = doc.units.mmFactor
        )
        val offX = pad + (availW - bw * scale) * 0.5 - bounds.minX * scale
        val offY = pad + (if (config.includeTitleBlock) 46.0 else 0.0) + (availH - bh * scale) * 0.5 - bounds.minY * scale

        fun px(wx: Double): Double = wx * scale + offX
        fun py(wy: Double): Double = wy * scale + offY // PDF Y-up matches CAD Y-up
        fun f(d: Double): String = String.format(Locale.US, "%.3f", d)

        val sb = StringBuilder()
        if (!config.isWhiteBackground) {
            sb.append("0.043 0.063 0.090 rg 0 0 ${f(pageW)} ${f(pageH)} re f\n")
        }

        if (config.includeGrid) {
            appendPdfGrid(sb, bounds, ::px, ::py, ::f, config.isWhiteBackground)
        }

        val layerMap = doc.layers.associateBy { it.name.uppercase() }
        for (entity in plotEntities) {
            val layer = layerMap[entity.layerName.uppercase()]
            appendPdfEntity(entity, doc, layer, layerMap, config, scale, ::px, ::py, ::f, sb)
        }

        if (config.includeTitleBlock) {
            val layout = doc.activeLayout
            if (config.isWhiteBackground) {
                sb.append("0.12 0.22 0.34 RG 0.12 0.22 0.34 rg ")
            } else {
                sb.append("0.20 0.72 0.88 RG 0.88 0.94 0.99 rg ")
            }
            // Outer sheet frame + Title Box in bottom-right corner
            val m = 20.0
            sb.append("0.90 w [] 0 d ${f(m)} ${f(m)} ${f(pageW - m * 2)} ${f(pageH - m * 2)} re S\n")
            val boxW = min(340.0, pageW - m * 2 - 20.0)
            val boxH = 42.0
            val bx = pageW - m - boxW
            val by = m
            sb.append("0.75 w ${f(bx)} ${f(by)} ${f(boxW)} ${f(boxH)} re S\n")
            sb.append("${f(bx)} ${f(by + 20.0)} m ${f(bx + boxW)} ${f(by + 20.0)} l S\n")

            val heading = layout.titleBlockTitle.ifBlank { doc.name }
            val dwgNo = layout.titleBlockDrawingNo.ifBlank { "DWG-001" }
            val author = layout.titleBlockAuthor.ifBlank { "Mobile CAD" }
            val line1 = sanitizePdfAscii("$heading  |  $dwgNo  |  ${layout.name}")
            val line2 = sanitizePdfAscii("Scale: $resolvedScaleLabel  •  Units: ${doc.units.shortLabel}  •  $author  •  ${config.paperSize.shortName} ${config.orientation.label}")
            sb.append("BT /F1 9.0 Tf ${f(bx + 8.0)} ${f(by + 27.0)} Td ($line1) Tj ET\n")
            sb.append("BT /F1 7.5 Tf ${f(bx + 8.0)} ${f(by + 7.5)} Td ($line2) Tj ET\n")
        }

        val streamBytes = sb.toString().toByteArray(Charsets.US_ASCII)
        val objects = listOf(
            "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n",
            "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n",
            "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${f(pageW)} ${f(pageH)}] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>\nendobj\n",
            "4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n",
            "5 0 obj\n<< /Length ${streamBytes.size} >>\nstream\n${sb}endstream\nendobj\n"
        )

        val body = StringBuilder("%PDF-1.4\n")
        val offsets = mutableListOf<Int>()
        for (obj in objects) {
            offsets.add(body.length)
            body.append(obj)
        }
        val xrefPos = body.length
        body.append("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
        for (off in offsets) {
            body.append(String.format(Locale.US, "%010d 00000 n \n", off))
        }
        body.append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefPos\n%%EOF\n")
        outputStream.write(body.toString().toByteArray(Charsets.US_ASCII))
        outputStream.flush()
    }

    private fun appendPdfGrid(
        sb: StringBuilder,
        bounds: Bounds2D,
        px: (Double) -> Double,
        py: (Double) -> Double,
        f: (Double) -> String,
        whiteBg: Boolean
    ) {
        val span = max(bounds.width, bounds.height).coerceAtLeast(10.0)
        val rawStep = span / 14.0
        val mag = Math.pow(10.0, floor(kotlin.math.log10(rawStep)))
        val step = (ceil(rawStep / mag) * mag).coerceAtLeast(1.0)
        val startX = floor(bounds.minX / step) * step
        val endX = ceil(bounds.maxX / step) * step
        val startY = floor(bounds.minY / step) * step
        val endY = ceil(bounds.maxY / step) * step
        if (whiteBg) sb.append("0.88 0.90 0.93 RG ") else sb.append("0.13 0.19 0.27 RG ")
        sb.append("0.35 w [] 0 d\n")
        var x = startX
        var guard = 0
        while (x <= endX + 1e-6 && guard < 40) {
            sb.append("${f(px(x))} ${f(py(startY))} m ${f(px(x))} ${f(py(endY))} l S\n")
            x += step
            guard++
        }
        var y = startY
        guard = 0
        while (y <= endY + 1e-6 && guard < 40) {
            sb.append("${f(px(startX))} ${f(py(y))} m ${f(px(endX))} ${f(py(y))} l S\n")
            y += step
            guard++
        }
    }

    private fun appendPdfEntity(
        entity: CadEntity,
        doc: CadDocument,
        layer: CadLayer?,
        layerMap: Map<String, CadLayer>,
        config: ExportConfig,
        scale: Double,
        px: (Double) -> Double,
        py: (Double) -> Double,
        f: (Double) -> String,
        sb: StringBuilder
    ) {
        if (entity is CadBlockReference) {
            val def = doc.blocks[entity.blockName] ?: return
            for (sub in GeometryEngine.explodeBlockReference(entity, def)) {
                val subLayer = layerMap[sub.layerName.uppercase()] ?: layer
                val resolvedColor = resolveStrokeArgb(sub.colorArgb ?: entity.colorArgb, subLayer, config)
                appendPdfEntityWithColor(sub, doc, subLayer, resolvedColor, config, scale, px, py, f, sb)
            }
            return
        }
        val argb = resolveStrokeArgb(entity.colorArgb, layer, config)
        appendPdfEntityWithColor(entity, doc, layer, argb, config, scale, px, py, f, sb)
    }

    private fun appendPdfEntityWithColor(
        entity: CadEntity,
        doc: CadDocument,
        layer: CadLayer?,
        argb: Int,
        config: ExportConfig,
        scale: Double,
        px: (Double) -> Double,
        py: (Double) -> Double,
        f: (Double) -> String,
        sb: StringBuilder
    ) {
        val r = ((argb ushr 16) and 0xFF) / 255.0
        val g = ((argb ushr 8) and 0xFF) / 255.0
        val b = (argb and 0xFF) / 255.0
        val lw = max(0.45, (entity.lineWeightMm ?: layer?.lineWeightMm ?: 0.25f) * 2.2)

        sb.append("${f(r)} ${f(g)} ${f(b)} RG ${f(r)} ${f(g)} ${f(b)} rg ${f(lw)} w 1 J 1 j\n")

        val lt = entity.lineType ?: layer?.lineType ?: CadLineType.CONTINUOUS
        when (lt) {
            CadLineType.DASHED -> sb.append("[6 3] 0 d\n")
            CadLineType.DOTTED -> sb.append("[1.5 3] 0 d\n")
            CadLineType.DASHDOT -> sb.append("[7 2.5 1.5 2.5] 0 d\n")
            CadLineType.CENTER -> sb.append("[10 3 2.5 3] 0 d\n")
            CadLineType.HIDDEN -> sb.append("[4 3] 0 d\n")
            CadLineType.CONTINUOUS -> sb.append("[] 0 d\n")
        }

        when (entity) {
            is CadLine -> sb.append("${f(px(entity.start.x))} ${f(py(entity.start.y))} m ${f(px(entity.end.x))} ${f(py(entity.end.y))} l S\n")
            is CadPolyline -> if (entity.points.size >= 2) {
                sb.append("${f(px(entity.points[0].x))} ${f(py(entity.points[0].y))} m ")
                for (i in 1 until entity.points.size) {
                    sb.append("${f(px(entity.points[i].x))} ${f(py(entity.points[i].y))} l ")
                }
                sb.append(if (entity.isClosed) "s\n" else "S\n")
            }
            is CadCircle -> {
                val pts = (0..48).map { i ->
                    val a = 2.0 * Math.PI * i / 48
                    Vec2(entity.center.x + entity.radius * cos(a), entity.center.y + entity.radius * sin(a))
                }
                sb.append("${f(px(pts[0].x))} ${f(py(pts[0].y))} m ")
                for (i in 1 until pts.size) sb.append("${f(px(pts[i].x))} ${f(py(pts[i].y))} l ")
                sb.append("s\n")
            }
            is CadArc -> {
                val pts = GeometryEngine.sampleArcPoints(entity, 36)
                if (pts.size >= 2) {
                    sb.append("${f(px(pts[0].x))} ${f(py(pts[0].y))} m ")
                    for (i in 1 until pts.size) sb.append("${f(px(pts[i].x))} ${f(py(pts[i].y))} l ")
                    sb.append("S\n")
                }
            }
            is CadEllipse -> {
                val pts = GeometryEngine.sampleEllipsePoints(entity, 48)
                if (pts.size >= 2) {
                    sb.append("${f(px(pts[0].x))} ${f(py(pts[0].y))} m ")
                    for (i in 1 until pts.size) sb.append("${f(px(pts[i].x))} ${f(py(pts[i].y))} l ")
                    sb.append("S\n")
                }
            }
            is CadSpline -> {
                val pts = GeometryEngine.sampleSplinePoints(entity, 10)
                if (pts.size >= 2) {
                    sb.append("${f(px(pts[0].x))} ${f(py(pts[0].y))} m ")
                    for (i in 1 until pts.size) sb.append("${f(px(pts[i].x))} ${f(py(pts[i].y))} l ")
                    sb.append("S\n")
                }
            }
            is CadPoint -> {
                val x = px(entity.position.x)
                val y = py(entity.position.y)
                sb.append("${f(x - 1.5)} ${f(y - 1.5)} 3.000 3.000 re f\n")
            }
            is CadText -> {
                val sz = max(7.0, entity.height * scale)
                val lines = if (entity.isMultiline || '\n' in entity.text) entity.text.split("\n") else listOf(entity.text)
                val tx = px(entity.position.x)
                val ty = py(entity.position.y)
                lines.forEachIndexed { idx, lineText ->
                    val safe = sanitizePdfAscii(lineText)
                    sb.append("BT /F1 ${f(sz)} Tf ${f(tx)} ${f(ty - idx * sz * 1.25)} Td ($safe) Tj ET\n")
                }
            }
            is CadDimension -> appendPdfDimension(entity, doc, config, scale, px, py, f, sb)
            is CadHatch -> {
                if (entity.boundary.size >= 3) {
                    if (entity.solidFill) {
                        sb.append("${f(px(entity.boundary[0].x))} ${f(py(entity.boundary[0].y))} m ")
                        for (i in 1 until entity.boundary.size) {
                            sb.append("${f(px(entity.boundary[i].x))} ${f(py(entity.boundary[i].y))} l ")
                        }
                        sb.append("b\n")
                    } else {
                        for ((a, b) in GeometryOperations.generateHatchLines(entity)) {
                            sb.append("${f(px(a.x))} ${f(py(a.y))} m ${f(px(b.x))} ${f(py(b.y))} l S\n")
                        }
                        sb.append("${f(px(entity.boundary[0].x))} ${f(py(entity.boundary[0].y))} m ")
                        for (i in 1 until entity.boundary.size) {
                            sb.append("${f(px(entity.boundary[i].x))} ${f(py(entity.boundary[i].y))} l ")
                        }
                        sb.append("s\n")
                    }
                }
            }
            is CadMultiline -> if (entity.points.size >= 2) {
                val (left, right) = GeometryOperations.multilineOffsetPolygons(entity)
                for (chain in listOf(left, right)) {
                    if (chain.size >= 2) {
                        sb.append("${f(px(chain[0].x))} ${f(py(chain[0].y))} m ")
                        for (i in 1 until chain.size) {
                            sb.append("${f(px(chain[i].x))} ${f(py(chain[i].y))} l ")
                        }
                        sb.append(if (entity.isClosed) "s\n" else "S\n")
                    }
                }
                if (!entity.isClosed && left.isNotEmpty() && right.isNotEmpty()) {
                    sb.append("${f(px(left.first().x))} ${f(py(left.first().y))} m ${f(px(right.first().x))} ${f(py(right.first().y))} l S\n")
                    sb.append("${f(px(left.last().x))} ${f(py(left.last().y))} m ${f(px(right.last().x))} ${f(py(right.last().y))} l S\n")
                }
            }
            is CadRay, is CadXLine -> {
                for ((a, b) in GeometryEngine.entityToSegments(entity, doc.blocks)) {
                    sb.append("${f(px(a.x))} ${f(py(a.y))} m ${f(px(b.x))} ${f(py(b.y))} l S\n")
                }
            }
            is CadBlockReference -> Unit
        }
    }

    private fun appendPdfDimension(
        dim: CadDimension,
        doc: CadDocument,
        config: ExportConfig,
        scale: Double,
        px: (Double) -> Double,
        py: (Double) -> Double,
        f: (Double) -> String,
        sb: StringBuilder
    ) {
        val style = doc.dimensionStyle
        val lineArgb = resolveStrokeArgb(dim.colorArgb ?: style.lineColorArgb, null, config)
        val lr = ((lineArgb ushr 16) and 0xFF) / 255.0
        val lg = ((lineArgb ushr 8) and 0xFF) / 255.0
        val lb = (lineArgb and 0xFF) / 255.0
        sb.append("${f(lr)} ${f(lg)} ${f(lb)} RG ${f(lr)} ${f(lg)} ${f(lb)} rg 0.65 w [] 0 d\n")

        val sp1x = px(dim.p1.x); val sp1y = py(dim.p1.y)
        val sp2x = px(dim.p2.x); val sp2y = py(dim.p2.y)
        val sdx = px(dim.dimLinePoint.x); val sdy = py(dim.dimLinePoint.y)
        val arrowPt = (style.arrowSize * scale).coerceIn(4.5, 11.0)
        val extOffPt = (style.extensionOffset * scale).coerceIn(1.5, 6.0)
        val extExtPt = (style.extensionExtend * scale).coerceIn(1.5, 7.0)
        val txtPt = (style.textHeight * scale).coerceIn(7.5, 14.0)

        val valNum = GeometryEngine.computeDimensionValue(dim, style.scaleFactor)
        val rawLabel = dim.textOverride ?: if (dim.dimType == DimensionType.LEADER || dim.dimType == DimensionType.MULTILEADER) {
            dim.leaderLabel.ifEmpty { "NOTE" }
        } else {
            CadFormatter.formatDimText(doc, dim.dimType, valNum)
        }
        val label = sanitizePdfAscii(rawLabel)

        fun drawPdfExtension(ox: Double, oy: Double, tx: Double, ty: Double) {
            val dx = tx - ox; val dy = ty - oy
            val len = hypot(dx, dy)
            if (len < 1.5) {
                sb.append("${f(ox)} ${f(oy)} m ${f(tx)} ${f(ty)} l S\n")
                return
            }
            val ux = dx / len; val uy = dy / len
            val gap = min(extOffPt, len * 0.35)
            sb.append("${f(ox + ux * gap)} ${f(oy + uy * gap)} m ${f(tx + ux * extExtPt)} ${f(ty + uy * extExtPt)} l S\n")
        }

        fun drawPdfArrow(tx: Double, ty: Double, fx: Double, fy: Double) {
            val dx = tx - fx; val dy = ty - fy
            val len = hypot(dx, dy)
            if (len < 1.0) return
            val ux = dx / len; val uy = dy / len
            when (style.arrowheadStyle) {
                DimArrowStyle.ARCHITECTURAL_TICK -> {
                    val half = arrowPt * 0.55
                    val txv = ux - uy; val tyv = uy + ux
                    val tLen = hypot(txv, tyv).coerceAtLeast(1.0)
                    val nx = txv / tLen; val ny = tyv / tLen
                    sb.append("${f(tx - nx * half)} ${f(ty - ny * half)} m ${f(tx + nx * half)} ${f(ty + ny * half)} l S\n")
                }
                DimArrowStyle.DOT -> {
                    val rad = max(1.5, arrowPt * 0.28)
                    sb.append("${f(tx - rad)} ${f(ty - rad)} ${f(rad * 2)} ${f(rad * 2)} re f\n")
                }
                DimArrowStyle.OPEN -> {
                    val wing = arrowPt * 0.36
                    val bx = tx - ux * arrowPt; val by = ty - uy * arrowPt
                    sb.append("${f(tx)} ${f(ty)} m ${f(bx - uy * wing)} ${f(by + ux * wing)} l S\n")
                    sb.append("${f(tx)} ${f(ty)} m ${f(bx + uy * wing)} ${f(by - ux * wing)} l S\n")
                }
                DimArrowStyle.CLOSED_FILLED -> {
                    val wing = arrowPt * 0.35
                    val bx = tx - ux * arrowPt; val by = ty - uy * arrowPt
                    sb.append("${f(tx)} ${f(ty)} m ${f(bx - uy * wing)} ${f(by + ux * wing)} l ${f(bx + uy * wing)} ${f(by - ux * wing)} l h f\n")
                }
            }
        }

        var textX = sdx
        var textY = sdy + 4.0

        when (dim.dimType) {
            DimensionType.LINEAR, DimensionType.CONTINUE, DimensionType.BASELINE -> {
                val isHoriz = abs(dim.dimLinePoint.y - (dim.p1.y + dim.p2.y) * 0.5) >=
                    abs(dim.dimLinePoint.x - (dim.p1.x + dim.p2.x) * 0.5)
                val d1x = if (isHoriz) sp1x else sdx
                val d1y = if (isHoriz) sdy else sp1y
                val d2x = if (isHoriz) sp2x else sdx
                val d2y = if (isHoriz) sdy else sp2y
                drawPdfExtension(sp1x, sp1y, d1x, d1y)
                drawPdfExtension(sp2x, sp2y, d2x, d2y)
                sb.append("${f(d1x)} ${f(d1y)} m ${f(d2x)} ${f(d2y)} l S\n")
                drawPdfArrow(d1x, d1y, d2x, d2y)
                drawPdfArrow(d2x, d2y, d1x, d1y)
                textX = (d1x + d2x) * 0.5 - label.length * txtPt * 0.25
                textY = (d1y + d2y) * 0.5 + 5.0
            }
            DimensionType.ALIGNED -> {
                val dir = (dim.p2 - dim.p1).normalized()
                val n = dir.perpendicular()
                val off = (dim.dimLinePoint - dim.p1).dot(n)
                val w1 = dim.p1 + n * off
                val w2 = dim.p2 + n * off
                val d1x = px(w1.x); val d1y = py(w1.y)
                val d2x = px(w2.x); val d2y = py(w2.y)
                drawPdfExtension(sp1x, sp1y, d1x, d1y)
                drawPdfExtension(sp2x, sp2y, d2x, d2y)
                sb.append("${f(d1x)} ${f(d1y)} m ${f(d2x)} ${f(d2y)} l S\n")
                drawPdfArrow(d1x, d1y, d2x, d2y)
                drawPdfArrow(d2x, d2y, d1x, d1y)
                textX = (d1x + d2x) * 0.5 - label.length * txtPt * 0.25
                textY = (d1y + d2y) * 0.5 + 5.0
            }
            DimensionType.RADIUS, DimensionType.DIAMETER -> {
                sb.append("${f(sp1x)} ${f(sp1y)} m ${f(sp2x)} ${f(sp2y)} l S\n")
                sb.append("${f(sp2x)} ${f(sp2y)} m ${f(sdx)} ${f(sdy)} l S\n")
                drawPdfArrow(sp2x, sp2y, sp1x, sp1y)
                textX = sdx + 4.0
                textY = sdy + 4.0
            }
            DimensionType.ANGULAR, DimensionType.ARC_LENGTH -> {
                val p3 = dim.p3 ?: dim.dimLinePoint
                sb.append("${f(sp1x)} ${f(sp1y)} m ${f(sp2x)} ${f(sp2y)} l S\n")
                sb.append("${f(sp1x)} ${f(sp1y)} m ${f(px(p3.x))} ${f(py(p3.y))} l S\n")
                textX = sdx
                textY = sdy + 4.0
            }
            DimensionType.ORDINATE -> {
                val dy = abs(dim.dimLinePoint.y - dim.p1.y)
                val dx = abs(dim.dimLinePoint.x - dim.p1.x)
                val elbowX = if (dy >= dx) sp1x else sdx
                val elbowY = if (dy >= dx) sdy else sp1y
                sb.append("${f(sp1x)} ${f(sp1y)} m ${f(elbowX)} ${f(elbowY)} l ${f(sdx)} ${f(sdy)} l S\n")
                textX = sdx + 4.0
                textY = sdy + 4.0
            }
            DimensionType.LEADER, DimensionType.MULTILEADER -> {
                val landingX = sdx + 18.0
                sb.append("${f(sp1x)} ${f(sp1y)} m ${f(sdx)} ${f(sdy)} l ${f(landingX)} ${f(sdy)} l S\n")
                drawPdfArrow(sp1x, sp1y, sdx, sdy)
                textX = landingX + 3.0
                textY = sdy - txtPt * 0.3
            }
        }

        val textArgb = resolveStrokeArgb(style.textColorArgb, null, config)
        val tr = ((textArgb ushr 16) and 0xFF) / 255.0
        val tg = ((textArgb ushr 8) and 0xFF) / 255.0
        val tb = (textArgb and 0xFF) / 255.0
        sb.append("${f(tr)} ${f(tg)} ${f(tb)} rg BT /F1 ${f(txtPt)} Tf ${f(textX)} ${f(textY)} Td ($label) Tj ET\n")
    }

    fun exportToSvg(
        doc: CadDocument,
        outputStream: OutputStream,
        config: ExportConfig = ExportConfig(format = ExportFormat.SVG, backgroundMode = ExportBackgroundMode.DARK_BLUEPRINT)
    ) {
        val w = OutputStreamWriter(outputStream, Charsets.UTF_8)
        val plotEntities = resolvePlotEntities(doc, config)
        val baseBounds = if (plotEntities.isNotEmpty()) {
            GeometryEngine.boundsOfAll(plotEntities, doc.blocks)
        } else {
            GeometryEngine.boundsOfAll(doc.entities, doc.blocks)
        }
        val padWorld = max(10.0, max(baseBounds.width, baseBounds.height) * 0.09)
        val bounds = baseBounds.expand(padWorld)
        val width = max(10.0, bounds.width)
        val height = max(10.0, bounds.height)
        val bgHex = if (config.isWhiteBackground) "#FFFFFF" else "#080C12"

        fun fmt(d: Double): String = String.format(Locale.US, "%.3f", d)
        fun sy(y: Double): Double = bounds.maxY - y
        fun sx(x: Double): Double = x - bounds.minX
        fun colorHex(argb: Int): String = String.format(Locale.US, "#%06X", argb and 0xFFFFFF)

        w.write("""<?xml version="1.0" encoding="UTF-8"?>""" + "\n")
        w.write("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${fmt(width)} ${fmt(height)}" width="${fmt(width)}" height="${fmt(height)}">""" + "\n")
        w.write("""  <rect width="100%" height="100%" fill="$bgHex" />""" + "\n")

        if (config.includeGrid) {
            val gridColor = if (config.isWhiteBackground) "#E2E8F0" else "#1E293B"
            val span = max(baseBounds.width, baseBounds.height).coerceAtLeast(10.0)
            val rawStep = span / 14.0
            val mag = Math.pow(10.0, floor(kotlin.math.log10(rawStep)))
            val step = (ceil(rawStep / mag) * mag).coerceAtLeast(1.0)
            w.write("""  <g id="drafting_grid" stroke="$gridColor" stroke-width="${fmt(width * 0.0009)}">""" + "\n")
            var x = floor(bounds.minX / step) * step
            var guard = 0
            while (x <= bounds.maxX && guard < 40) {
                w.write("""    <line x1="${fmt(sx(x))}" y1="0" x2="${fmt(sx(x))}" y2="${fmt(height)}" />""" + "\n")
                x += step; guard++
            }
            var y = floor(bounds.minY / step) * step
            guard = 0
            while (y <= bounds.maxY && guard < 40) {
                w.write("""    <line x1="0" y1="${fmt(sy(y))}" x2="${fmt(width)}" y2="${fmt(sy(y))}" />""" + "\n")
                y += step; guard++
            }
            w.write("  </g>\n")
        }

        val visibleLayers = doc.layers.filter {
            it.isOn && !it.isFrozen && (!config.plottableLayersOnly || it.isPlottable)
        }
        val layerMap = visibleLayers.associateBy { it.name.uppercase() }
        val groupedByLayer = plotEntities.groupBy { it.layerName.uppercase() }

        for ((layerKey, layerEntities) in groupedByLayer) {
            val layer = layerMap[layerKey]
            val layerName = layer?.name ?: layerEntities.first().layerName
            w.write("""  <g id="layer_${escapeXml(layerName)}">""" + "\n")
            for (entity in layerEntities) {
                appendSvgEntity(w, entity, doc, layer, layerMap, config, ::sx, ::sy, ::fmt, ::colorHex)
            }
            w.write("  </g>\n")
        }

        if (config.includeTitleBlock) {
            val layout = doc.activeLayout
            val heading = layout.titleBlockTitle.ifBlank { doc.name }
            val dwgNo = layout.titleBlockDrawingNo.ifBlank { "DWG-001" }
            val author = layout.titleBlockAuthor.ifBlank { "Mobile CAD" }
            val tbColor = if (config.isWhiteBackground) "#1E293B" else "#38BDF8"
            val fontSz = max(1.8, min(width, height) * 0.020)
            val m = min(width, height) * 0.02
            w.write("""  <g id="title_block">""" + "\n")
            w.write("""    <rect x="${fmt(m)}" y="${fmt(m)}" width="${fmt(width - m * 2)}" height="${fmt(height - m * 2)}" fill="none" stroke="$tbColor" stroke-width="${fmt(width * 0.002)}" />""" + "\n")
            w.write("""    <text x="${fmt(m * 1.8)}" y="${fmt(height - m * 1.6)}" fill="$tbColor" font-family="monospace" font-size="${fmt(fontSz)}">${escapeXml("$heading | $dwgNo | ${layout.name} | $author | ${doc.units.shortLabel} | ${plotEntities.size} entities")}</text>""" + "\n")
            w.write("  </g>\n")
        }

        w.write("</svg>\n")
        w.flush()
    }

    private fun appendSvgEntity(
        w: OutputStreamWriter,
        entity: CadEntity,
        doc: CadDocument,
        layer: CadLayer?,
        layerMap: Map<String, CadLayer>,
        config: ExportConfig,
        sx: (Double) -> Double,
        sy: (Double) -> Double,
        fmt: (Double) -> String,
        colorHex: (Int) -> String
    ) {
        if (entity is CadBlockReference) {
            val def = doc.blocks[entity.blockName] ?: return
            for (sub in GeometryEngine.explodeBlockReference(entity, def)) {
                val subLayer = layerMap[sub.layerName.uppercase()] ?: layer
                appendSvgEntity(w, sub, doc, subLayer, layerMap, config, sx, sy, fmt, colorHex)
            }
            return
        }

        val resolvedColor = colorHex(resolveStrokeArgb(entity.colorArgb, layer, config))
        val resolvedLw = max(0.35, (entity.lineWeightMm ?: layer?.lineWeightMm ?: 0.25f).toDouble() * 1.6)
        val resolvedLt = entity.lineType ?: layer?.lineType ?: CadLineType.CONTINUOUS
        val dashAttr = when (resolvedLt) {
            CadLineType.DASHED -> """ stroke-dasharray="4,2""""
            CadLineType.DOTTED -> """ stroke-dasharray="1,2""""
            CadLineType.DASHDOT -> """ stroke-dasharray="5,2,1,2""""
            CadLineType.CENTER -> """ stroke-dasharray="8,2,2,2""""
            CadLineType.HIDDEN -> """ stroke-dasharray="3,2""""
            CadLineType.CONTINUOUS -> ""
        }
        val opacityAttr = if (entity.transparency > 0f) """ stroke-opacity="${fmt(1.0 - entity.transparency)}"""" else ""

        when (entity) {
            is CadLine -> w.write("""    <line x1="${fmt(sx(entity.start.x))}" y1="${fmt(sy(entity.start.y))}" x2="${fmt(sx(entity.end.x))}" y2="${fmt(sy(entity.end.y))}" stroke="$resolvedColor" stroke-width="${fmt(resolvedLw)}"$dashAttr$opacityAttr />""" + "\n")
            is CadPolyline -> if (entity.points.size >= 2) {
                val ptsStr = entity.points.joinToString(" ") { "${fmt(sx(it.x))},${fmt(sy(it.y))}" }
                val tag = if (entity.isClosed) "polygon" else "polyline"
                w.write("""    <$tag points="$ptsStr" fill="none" stroke="$resolvedColor" stroke-width="${fmt(resolvedLw)}"$dashAttr$opacityAttr />""" + "\n")
            }
            is CadCircle -> w.write("""    <circle cx="${fmt(sx(entity.center.x))}" cy="${fmt(sy(entity.center.y))}" r="${fmt(entity.radius)}" fill="none" stroke="$resolvedColor" stroke-width="${fmt(resolvedLw)}"$dashAttr$opacityAttr />""" + "\n")
            is CadArc -> {
                val pts = GeometryEngine.sampleArcPoints(entity, 36)
                val ptsStr = pts.joinToString(" ") { "${fmt(sx(it.x))},${fmt(sy(it.y))}" }
                w.write("""    <polyline points="$ptsStr" fill="none" stroke="$resolvedColor" stroke-width="${fmt(resolvedLw)}"$dashAttr$opacityAttr />""" + "\n")
            }
            is CadEllipse -> {
                val pts = GeometryEngine.sampleEllipsePoints(entity, 48)
                val ptsStr = pts.joinToString(" ") { "${fmt(sx(it.x))},${fmt(sy(it.y))}" }
                w.write("""    <polyline points="$ptsStr" fill="none" stroke="$resolvedColor" stroke-width="${fmt(resolvedLw)}"$dashAttr$opacityAttr />""" + "\n")
            }
            is CadSpline -> {
                val pts = GeometryEngine.sampleSplinePoints(entity, 10)
                val ptsStr = pts.joinToString(" ") { "${fmt(sx(it.x))},${fmt(sy(it.y))}" }
                w.write("""    <polyline points="$ptsStr" fill="none" stroke="$resolvedColor" stroke-width="${fmt(resolvedLw)}"$dashAttr$opacityAttr />""" + "\n")
            }
            is CadPoint -> w.write("""    <circle cx="${fmt(sx(entity.position.x))}" cy="${fmt(sy(entity.position.y))}" r="${fmt(resolvedLw * 1.5)}" fill="$resolvedColor" />""" + "\n")
            is CadText -> {
                val lines = if (entity.isMultiline || '\n' in entity.text) entity.text.split("\n") else listOf(entity.text)
                lines.forEachIndexed { idx, lineText ->
                    w.write("""    <text x="${fmt(sx(entity.position.x))}" y="${fmt(sy(entity.position.y) + idx * entity.height * 1.25)}" fill="$resolvedColor" font-family="monospace" font-size="${fmt(entity.height)}">${escapeXml(lineText)}</text>""" + "\n")
                }
            }
            is CadDimension -> appendSvgDimension(w, entity, doc, config, resolvedLw, sx, sy, fmt, colorHex)
            is CadHatch -> if (entity.boundary.size >= 3) {
                val ptsStr = entity.boundary.joinToString(" ") { "${fmt(sx(it.x))},${fmt(sy(it.y))}" }
                if (entity.solidFill) {
                    w.write("""    <polygon points="$ptsStr" fill="$resolvedColor" fill-opacity="0.35" stroke="$resolvedColor" stroke-width="${fmt(resolvedLw)}"$opacityAttr />""" + "\n")
                } else {
                    for ((a, b) in GeometryOperations.generateHatchLines(entity)) {
                        w.write("""    <line x1="${fmt(sx(a.x))}" y1="${fmt(sy(a.y))}" x2="${fmt(sx(b.x))}" y2="${fmt(sy(b.y))}" stroke="$resolvedColor" stroke-width="${fmt(resolvedLw * 0.7)}" />""" + "\n")
                    }
                    w.write("""    <polygon points="$ptsStr" fill="none" stroke="$resolvedColor" stroke-width="${fmt(resolvedLw)}"$opacityAttr />""" + "\n")
                }
            }
            is CadMultiline -> if (entity.points.size >= 2) {
                val (left, right) = GeometryOperations.multilineOffsetPolygons(entity)
                val tag = if (entity.isClosed) "polygon" else "polyline"
                for (chain in listOf(left, right)) {
                    if (chain.size >= 2) {
                        val ptsStr = chain.joinToString(" ") { "${fmt(sx(it.x))},${fmt(sy(it.y))}" }
                        w.write("""    <$tag points="$ptsStr" fill="none" stroke="$resolvedColor" stroke-width="${fmt(resolvedLw)}"$dashAttr$opacityAttr />""" + "\n")
                    }
                }
                if (!entity.isClosed && left.isNotEmpty() && right.isNotEmpty()) {
                    w.write("""    <line x1="${fmt(sx(left.first().x))}" y1="${fmt(sy(left.first().y))}" x2="${fmt(sx(right.first().x))}" y2="${fmt(sy(right.first().y))}" stroke="$resolvedColor" stroke-width="${fmt(resolvedLw)}" />""" + "\n")
                    w.write("""    <line x1="${fmt(sx(left.last().x))}" y1="${fmt(sy(left.last().y))}" x2="${fmt(sx(right.last().x))}" y2="${fmt(sy(right.last().y))}" stroke="$resolvedColor" stroke-width="${fmt(resolvedLw)}" />""" + "\n")
                }
            }
            is CadRay, is CadXLine -> {
                for ((a, b) in GeometryEngine.entityToSegments(entity, doc.blocks)) {
                    w.write("""    <line x1="${fmt(sx(a.x))}" y1="${fmt(sy(a.y))}" x2="${fmt(sx(b.x))}" y2="${fmt(sy(b.y))}" stroke="$resolvedColor" stroke-width="${fmt(resolvedLw)}"$dashAttr$opacityAttr />""" + "\n")
                }
            }
            is CadBlockReference -> Unit
        }
    }

    private fun appendSvgDimension(
        w: OutputStreamWriter,
        dim: CadDimension,
        doc: CadDocument,
        config: ExportConfig,
        lw: Double,
        sx: (Double) -> Double,
        sy: (Double) -> Double,
        fmt: (Double) -> String,
        colorHex: (Int) -> String
    ) {
        val style = doc.dimensionStyle
        val lineColor = colorHex(resolveStrokeArgb(dim.colorArgb ?: style.lineColorArgb, null, config))
        val textColor = colorHex(resolveStrokeArgb(style.textColorArgb, null, config))
        val strokeW = fmt(lw * 0.85)
        val valNum = GeometryEngine.computeDimensionValue(dim, style.scaleFactor)
        val label = escapeXml(
            dim.textOverride ?: if (dim.dimType == DimensionType.LEADER || dim.dimType == DimensionType.MULTILEADER) {
                dim.leaderLabel.ifEmpty { "NOTE" }
            } else {
                CadFormatter.formatDimText(doc, dim.dimType, valNum)
            }
        )

        fun svgLine(x1: Double, y1: Double, x2: Double, y2: Double, opacity: Double = 1.0) {
            val opAttr = if (opacity < 0.99) """ stroke-opacity="${fmt(opacity)}"""" else ""
            w.write("""    <line x1="${fmt(sx(x1))}" y1="${fmt(sy(y1))}" x2="${fmt(sx(x2))}" y2="${fmt(sy(y2))}" stroke="$lineColor" stroke-width="$strokeW"$opAttr />""" + "\n")
        }

        fun svgArrow(tip: Vec2, from: Vec2) {
            val dir = (tip - from).normalized()
            if (dir.length() < 1e-6) return
            val sz = style.arrowSize.coerceAtLeast(1.5)
            val base = tip - dir * sz
            val perp = dir.perpendicular() * (sz * 0.35)
            val p1 = base + perp
            val p2 = base - perp
            w.write("""    <polygon points="${fmt(sx(tip.x))},${fmt(sy(tip.y))} ${fmt(sx(p1.x))},${fmt(sy(p1.y))} ${fmt(sx(p2.x))},${fmt(sy(p2.y))}" fill="$lineColor" />""" + "\n")
        }

        var labelPos = dim.dimLinePoint
        when (dim.dimType) {
            DimensionType.LINEAR, DimensionType.CONTINUE, DimensionType.BASELINE -> {
                val isHoriz = abs(dim.dimLinePoint.y - (dim.p1.y + dim.p2.y) * 0.5) >=
                    abs(dim.dimLinePoint.x - (dim.p1.x + dim.p2.x) * 0.5)
                val d1 = if (isHoriz) Vec2(dim.p1.x, dim.dimLinePoint.y) else Vec2(dim.dimLinePoint.x, dim.p1.y)
                val d2 = if (isHoriz) Vec2(dim.p2.x, dim.dimLinePoint.y) else Vec2(dim.dimLinePoint.x, dim.p2.y)
                svgLine(dim.p1.x, dim.p1.y, d1.x, d1.y, 0.72)
                svgLine(dim.p2.x, dim.p2.y, d2.x, d2.y, 0.72)
                svgLine(d1.x, d1.y, d2.x, d2.y)
                svgArrow(d1, d2)
                svgArrow(d2, d1)
                labelPos = (d1 + d2) * 0.5 + Vec2(0.0, style.textHeight * 0.35)
            }
            DimensionType.ALIGNED -> {
                val dir = (dim.p2 - dim.p1).normalized()
                val n = dir.perpendicular()
                val off = (dim.dimLinePoint - dim.p1).dot(n)
                val d1 = dim.p1 + n * off
                val d2 = dim.p2 + n * off
                svgLine(dim.p1.x, dim.p1.y, d1.x, d1.y, 0.72)
                svgLine(dim.p2.x, dim.p2.y, d2.x, d2.y, 0.72)
                svgLine(d1.x, d1.y, d2.x, d2.y)
                svgArrow(d1, d2)
                svgArrow(d2, d1)
                labelPos = (d1 + d2) * 0.5 + n * (style.textHeight * 0.35)
            }
            DimensionType.RADIUS, DimensionType.DIAMETER -> {
                svgLine(dim.p1.x, dim.p1.y, dim.p2.x, dim.p2.y)
                svgLine(dim.p2.x, dim.p2.y, dim.dimLinePoint.x, dim.dimLinePoint.y)
                svgArrow(dim.p2, dim.p1)
                labelPos = dim.dimLinePoint + Vec2(style.textHeight * 0.3, style.textHeight * 0.3)
            }
            DimensionType.ANGULAR, DimensionType.ARC_LENGTH -> {
                val p3 = dim.p3 ?: dim.dimLinePoint
                svgLine(dim.p1.x, dim.p1.y, dim.p2.x, dim.p2.y, 0.75)
                svgLine(dim.p1.x, dim.p1.y, p3.x, p3.y, 0.75)
                labelPos = dim.dimLinePoint
            }
            DimensionType.ORDINATE -> {
                val dy = abs(dim.dimLinePoint.y - dim.p1.y)
                val dx = abs(dim.dimLinePoint.x - dim.p1.x)
                val elbow = if (dy >= dx) Vec2(dim.p1.x, dim.dimLinePoint.y) else Vec2(dim.dimLinePoint.x, dim.p1.y)
                svgLine(dim.p1.x, dim.p1.y, elbow.x, elbow.y)
                svgLine(elbow.x, elbow.y, dim.dimLinePoint.x, dim.dimLinePoint.y)
                labelPos = dim.dimLinePoint + Vec2(style.textHeight * 0.3, style.textHeight * 0.25)
            }
            DimensionType.LEADER, DimensionType.MULTILEADER -> {
                val landing = dim.dimLinePoint + Vec2(style.textHeight * 3.0, 0.0)
                svgLine(dim.p1.x, dim.p1.y, dim.dimLinePoint.x, dim.dimLinePoint.y)
                svgLine(dim.dimLinePoint.x, dim.dimLinePoint.y, landing.x, landing.y)
                svgArrow(dim.p1, dim.dimLinePoint)
                labelPos = landing + Vec2(style.textHeight * 0.3, 0.0)
            }
        }
        w.write("""    <text x="${fmt(sx(labelPos.x))}" y="${fmt(sy(labelPos.y))}" fill="$textColor" font-family="monospace" font-size="${fmt(style.textHeight)}">$label</text>""" + "\n")
    }

    private fun sanitizePdfAscii(text: String): String =
        text.replace("°", " deg")
            .replace("Ø", "DIA ")
            .replace("⌒", "ARC ")
            .replace("•", "-")
            .replace("×", "x")
            .replace("\\", "\\\\")
            .replace("(", "\\(")
            .replace(")", "\\)")
            .replace(Regex("[^\\x20-\\x7E]"), "?")

    private fun escapeXml(text: String): String =
        text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
