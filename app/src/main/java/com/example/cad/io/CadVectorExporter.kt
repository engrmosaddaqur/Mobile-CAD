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
import com.example.cad.model.DimensionType
import com.example.cad.model.Vec2
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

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
        val pad = if (config.includeTitleBlock) 44.0 else 28.0
        val footerReserve = if (config.includeTitleBlock) 40.0 else 0.0
        val availW = max(20.0, pageW - pad * 2.0)
        val availH = max(20.0, pageH - pad * 2.0 - footerReserve)
        val bw = max(1e-3, bounds.width)
        val bh = max(1e-3, bounds.height)
        val scale = min(availW / bw, availH / bh)
        val offX = pad + (availW - bw * scale) * 0.5 - bounds.minX * scale
        val offY = pad + (if (config.includeTitleBlock) 32.0 else 0.0) + (availH - bh * scale) * 0.5 - bounds.minY * scale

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
            if (config.isWhiteBackground) {
                sb.append("0.15 0.25 0.38 RG 0.15 0.25 0.38 rg ")
            } else {
                sb.append("0.20 0.70 0.85 RG 0.85 0.92 0.98 rg ")
            }
            sb.append("0.85 w [] 0 d 20 20 ${f(pageW - 40)} ${f(pageH - 40)} re S\n")
            val safeTitle = sanitizePdfAscii(
                "CAD MASTER | ${doc.name} | ${doc.activeLayout.name} | ${config.paperSize.shortName} ${config.orientation.label} | ${doc.units.shortLabel}"
            )
            sb.append("BT /F1 9.0 Tf 28 28 Td ($safeTitle) Tj ET\n")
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
                    Vec2(entity.center.x + entity.radius * kotlin.math.cos(a), entity.center.y + entity.radius * kotlin.math.sin(a))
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
                val safe = sanitizePdfAscii(entity.text)
                val sz = max(7.0, entity.height * scale)
                sb.append("BT /F1 ${f(sz)} Tf ${f(px(entity.position.x))} ${f(py(entity.position.y))} Td ($safe) Tj ET\n")
            }
            is CadDimension -> {
                val valNum = GeometryEngine.computeDimensionValue(entity, doc.dimensionStyle.scaleFactor)
                val label = sanitizePdfAscii(
                    entity.textOverride ?: CadFormatter.formatDimText(
                        entity.dimType,
                        valNum,
                        doc.dimensionStyle.decimalPrecision,
                        doc.units.shortLabel
                    )
                )
                sb.append("${f(px(entity.p1.x))} ${f(py(entity.p1.y))} m ${f(px(entity.dimLinePoint.x))} ${f(py(entity.dimLinePoint.y))} l S\n")
                sb.append("${f(px(entity.p2.x))} ${f(py(entity.p2.y))} m ${f(px(entity.dimLinePoint.x))} ${f(py(entity.dimLinePoint.y))} l S\n")
                sb.append("BT /F1 9.0 Tf ${f(px(entity.dimLinePoint.x))} ${f(py(entity.dimLinePoint.y) + 4.0)} Td ($label) Tj ET\n")
            }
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
        val padWorld = max(10.0, max(baseBounds.width, baseBounds.height) * 0.08)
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
            val tbColor = if (config.isWhiteBackground) "#1E293B" else "#38BDF8"
            val fontSz = max(2.0, min(width, height) * 0.022)
            val m = min(width, height) * 0.02
            w.write("""  <g id="title_block">""" + "\n")
            w.write("""    <rect x="${fmt(m)}" y="${fmt(m)}" width="${fmt(width - m * 2)}" height="${fmt(height - m * 2)}" fill="none" stroke="$tbColor" stroke-width="${fmt(width * 0.002)}" />""" + "\n")
            w.write("""    <text x="${fmt(m * 1.8)}" y="${fmt(height - m * 1.6)}" fill="$tbColor" font-family="monospace" font-size="${fmt(fontSz)}">${escapeXml("CAD MASTER | ${doc.name} | ${doc.units.shortLabel} | ${plotEntities.size} entities")}</text>""" + "\n")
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
                w.write("""    <text x="${fmt(sx(entity.position.x))}" y="${fmt(sy(entity.position.y))}" fill="$resolvedColor" font-family="monospace" font-size="${fmt(entity.height)}">${escapeXml(entity.text)}</text>""" + "\n")
            }
            is CadDimension -> {
                val valNum = GeometryEngine.computeDimensionValue(entity, doc.dimensionStyle.scaleFactor)
                val label = escapeXml(
                    entity.textOverride ?: CadFormatter.formatDimText(
                        entity.dimType,
                        valNum,
                        doc.dimensionStyle.decimalPrecision,
                        doc.units.shortLabel
                    )
                )
                w.write("""    <line x1="${fmt(sx(entity.p1.x))}" y1="${fmt(sy(entity.p1.y))}" x2="${fmt(sx(entity.dimLinePoint.x))}" y2="${fmt(sy(entity.dimLinePoint.y))}" stroke="$resolvedColor" stroke-width="${fmt(resolvedLw * 0.8)}" />""" + "\n")
                w.write("""    <line x1="${fmt(sx(entity.p2.x))}" y1="${fmt(sy(entity.p2.y))}" x2="${fmt(sx(entity.dimLinePoint.x))}" y2="${fmt(sy(entity.dimLinePoint.y))}" stroke="$resolvedColor" stroke-width="${fmt(resolvedLw * 0.8)}" />""" + "\n")
                w.write("""    <text x="${fmt(sx(entity.dimLinePoint.x))}" y="${fmt(sy(entity.dimLinePoint.y))}" fill="$resolvedColor" font-family="monospace" font-size="${fmt(doc.dimensionStyle.textHeight)}">$label</text>""" + "\n")
            }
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

    private fun sanitizePdfAscii(text: String): String =
        text.replace("°", " deg")
            .replace("Ø", "DIA ")
            .replace("⌒", "ARC ")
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
