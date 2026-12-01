package com.example.cad.io

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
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
import java.io.OutputStream
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

object CadExportEngine {

    fun exportDocument(doc: CadDocument, outputStream: OutputStream, config: ExportConfig): String {
        when (config.format) {
            ExportFormat.CADMASTER -> CadMasterCodec.write(doc, outputStream)
            ExportFormat.DXF -> DxfWriter.write(doc, outputStream)
            ExportFormat.DWG -> {
                val ok = DwgEngine.writeDwg(doc, outputStream)
                if (!ok) {
                    error("Binary DWG writing requires native LibreDWG / ODA SDK. Use DXF export for full AutoCAD/BricsCAD compatibility.")
                }
            }
            ExportFormat.PDF -> CadVectorExporter.exportToPdf(doc, outputStream, config)
            ExportFormat.SVG -> CadVectorExporter.exportToSvg(doc, outputStream, config)
            ExportFormat.PNG -> exportToRaster(doc, outputStream, Bitmap.CompressFormat.PNG, config)
            ExportFormat.JPG -> exportToRaster(doc, outputStream, Bitmap.CompressFormat.JPEG, config)
        }
        return "Exported ${doc.name}.${config.format.extension} (${config.summaryDescription()})."
    }

    fun exportToPdf(doc: CadDocument, outputStream: OutputStream, whitePaper: Boolean = true) {
        val cfg = ExportConfig(
            format = ExportFormat.PDF,
            backgroundMode = if (whitePaper) ExportBackgroundMode.WHITE_PAPER else ExportBackgroundMode.DARK_BLUEPRINT
        )
        CadVectorExporter.exportToPdf(doc, outputStream, cfg)
    }

    fun exportToPdf(doc: CadDocument, outputStream: OutputStream, config: ExportConfig) {
        CadVectorExporter.exportToPdf(doc, outputStream, config)
    }

    fun exportToSvg(doc: CadDocument, outputStream: OutputStream, whiteBackground: Boolean = false) {
        val cfg = ExportConfig(
            format = ExportFormat.SVG,
            backgroundMode = if (whiteBackground) ExportBackgroundMode.WHITE_PAPER else ExportBackgroundMode.DARK_BLUEPRINT
        )
        CadVectorExporter.exportToSvg(doc, outputStream, cfg)
    }

    fun exportToSvg(doc: CadDocument, outputStream: OutputStream, config: ExportConfig) {
        CadVectorExporter.exportToSvg(doc, outputStream, config)
    }

    fun exportToRaster(
        doc: CadDocument,
        outputStream: OutputStream,
        format: Bitmap.CompressFormat,
        config: ExportConfig
    ) {
        val widthPx = config.effectiveRasterWidthPx()
        val heightPx = config.effectiveRasterHeightPx()
        val bgColor = if (config.isWhiteBackground) Color.WHITE else Color.rgb(11, 16, 23)
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bmp)
            renderToAndroidCanvas(
                doc = doc,
                canvas = canvas,
                widthPx = widthPx,
                heightPx = heightPx,
                backgroundColor = bgColor,
                invertWhiteLines = config.isWhiteBackground,
                drawTitleBlock = config.includeTitleBlock,
                plottableLayersOnly = config.plottableLayersOnly,
                monochrome = config.isMonochrome,
                includeGrid = config.includeGrid,
                precomputedBounds = null,
                isThumbnail = false
            )
            bmp.compress(format, 95, outputStream)
        } finally {
            bmp.recycle()
        }
    }

    fun exportToRaster(
        doc: CadDocument,
        outputStream: OutputStream,
        format: Bitmap.CompressFormat,
        widthPx: Int = 2048,
        heightPx: Int = 1440,
        backgroundColor: Int = Color.rgb(11, 16, 23),
        invertWhiteLines: Boolean = false
    ) {
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bmp)
            renderToAndroidCanvas(
                doc = doc,
                canvas = canvas,
                widthPx = widthPx,
                heightPx = heightPx,
                backgroundColor = backgroundColor,
                invertWhiteLines = invertWhiteLines,
                drawTitleBlock = false,
                plottableLayersOnly = false,
                monochrome = false,
                includeGrid = false,
                precomputedBounds = null,
                isThumbnail = false
            )
            bmp.compress(format, 95, outputStream)
        } finally {
            bmp.recycle()
        }
    }

    fun renderThumbnailBitmap(
        doc: CadDocument,
        widthPx: Int = 480,
        heightPx: Int = 320,
        backgroundColor: Int = Color.rgb(11, 16, 23),
        invertWhiteLines: Boolean = false,
        precomputedBounds: Bounds2D? = null
    ): Bitmap {
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        renderToAndroidCanvas(
            doc = doc,
            canvas = canvas,
            widthPx = widthPx,
            heightPx = heightPx,
            backgroundColor = backgroundColor,
            invertWhiteLines = invertWhiteLines,
            drawTitleBlock = false,
            plottableLayersOnly = false,
            monochrome = false,
            includeGrid = false,
            precomputedBounds = precomputedBounds,
            isThumbnail = true
        )
        return bmp
    }

    private fun renderToAndroidCanvas(
        doc: CadDocument,
        canvas: Canvas,
        widthPx: Int,
        heightPx: Int,
        backgroundColor: Int,
        invertWhiteLines: Boolean,
        drawTitleBlock: Boolean,
        plottableLayersOnly: Boolean,
        monochrome: Boolean,
        includeGrid: Boolean,
        precomputedBounds: Bounds2D? = null,
        isThumbnail: Boolean = false
    ) {
        canvas.drawColor(backgroundColor)
        val layerMap = doc.layers.associateBy { it.name.uppercase() }
        val plotEntities = if (plottableLayersOnly) {
            doc.entities.filter { e ->
                val l = layerMap[e.layerName.uppercase()]
                l == null || (l.isOn && !l.isFrozen && l.isPlottable)
            }
        } else doc.entities

        val bounds = precomputedBounds ?: if (plotEntities.isNotEmpty()) {
            GeometryEngine.boundsOfAll(plotEntities, doc.blocks)
        } else {
            GeometryEngine.boundsOfAll(doc.entities, doc.blocks)
        }

        val pad = if (drawTitleBlock) max(48f, min(widthPx, heightPx) * 0.04f) else max(16f, min(widthPx, heightPx) * 0.08f)
        val availW = max(10f, widthPx - pad * 2f)
        val availH = max(10f, heightPx - pad * 2f - (if (drawTitleBlock) max(56f, heightPx * 0.05f) else 0f))
        val bw = max(1e-3, bounds.width)
        val bh = max(1e-3, bounds.height)
        val scale = min(availW / bw, availH / bh)
        val offsetX = pad + (availW - bw * scale) * 0.5 - bounds.minX * scale
        val offsetY = pad + (availH - bh * scale) * 0.5 + bounds.maxY * scale

        fun toX(wx: Double): Float = (wx * scale + offsetX).toFloat()
        fun toY(wy: Double): Float = (offsetY - wy * scale).toFloat()

        if (includeGrid && !isThumbnail) {
            val span = max(bw, bh).coerceAtLeast(10.0)
            val rawStep = span / 14.0
            val mag = Math.pow(10.0, floor(kotlin.math.log10(rawStep)))
            val step = (ceil(rawStep / mag) * mag).coerceAtLeast(1.0)
            val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.2f
                color = if (invertWhiteLines) Color.argb(90, 148, 163, 184) else Color.argb(65, 56, 189, 248)
            }
            var x = floor(bounds.minX / step) * step
            var gCount = 0
            while (x <= bounds.maxX + 1e-6 && gCount < 40) {
                canvas.drawLine(toX(x), pad, toX(x), heightPx - pad, gridPaint)
                x += step; gCount++
            }
            var y = floor(bounds.minY / step) * step
            gCount = 0
            while (y <= bounds.maxY + 1e-6 && gCount < 40) {
                canvas.drawLine(pad, toY(y), widthPx - pad, toY(y), gridPaint)
                y += step; gCount++
            }
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            isSubpixelText = true
        }

        val step = if (isThumbnail && plotEntities.size > 3500) {
            max(1, plotEntities.size / 3500)
        } else 1

        var idx = 0
        while (idx < plotEntities.size) {
            val entity = plotEntities[idx]
            idx += step
            val layer: CadLayer? = layerMap[entity.layerName.uppercase()]
            if (layer != null && (!layer.isOn || layer.isFrozen || (plottableLayersOnly && !layer.isPlottable))) continue

            var argb = when {
                monochrome -> if (invertWhiteLines) Color.rgb(16, 25, 35) else Color.rgb(236, 242, 248)
                else -> entity.colorArgb ?: layer?.colorArgb ?: Color.WHITE
            }
            if (!monochrome && invertWhiteLines && ((argb and 0xFFFFFF) == 0xFFFFFF || (argb and 0xFFFFFF) == 0xECF2F8)) {
                argb = Color.rgb(16, 25, 35)
            }
            val alpha = ((1f - entity.transparency.coerceIn(0f, 0.9f)) * 255).toInt()
            paint.color = (argb and 0x00FFFFFF) or (alpha shl 24)
            val lw = entity.lineWeightMm ?: layer?.lineWeightMm ?: 0.25f
            paint.strokeWidth = max(1.4f, lw * 4.2f)
            val lt = entity.lineType ?: layer?.lineType ?: CadLineType.CONTINUOUS
            paint.pathEffect = if (isThumbnail) null else lt.dashPatternPx?.let { DashPathEffect(it, 0f) }

            drawEntityOnCanvas(entity, doc, canvas, paint, textPaint, ::toX, ::toY, scale, invertWhiteLines, monochrome)
        }

        if (drawTitleBlock) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(2f, widthPx * 0.0014f)
                color = if (invertWhiteLines) Color.rgb(30, 41, 59) else Color.CYAN
            }
            val m = max(24f, pad * 0.6f)
            val boxW = max(320f, widthPx * 0.28f)
            val boxH = max(56f, heightPx * 0.06f)
            canvas.drawRect(m, m, widthPx - m, heightPx - m, borderPaint)
            canvas.drawRect(widthPx - m - boxW, heightPx - m - boxH, widthPx - m, heightPx - m, borderPaint)
            textPaint.color = borderPaint.color
            textPaint.textSize = max(14f, boxH * 0.28f)
            canvas.drawText("${doc.name} | ${doc.activeLayout.name}", widthPx - m - boxW + 14f, heightPx - m - boxH * 0.54f, textPaint)
            textPaint.textSize = max(11f, boxH * 0.21f)
            canvas.drawText("CAD MASTER | Units: ${doc.units.shortLabel} | Entities: ${plotEntities.size}", widthPx - m - boxW + 14f, heightPx - m - boxH * 0.20f, textPaint)
        }
    }

    private fun drawEntityOnCanvas(
        entity: CadEntity,
        doc: CadDocument,
        canvas: Canvas,
        paint: Paint,
        textPaint: Paint,
        toX: (Double) -> Float,
        toY: (Double) -> Float,
        scale: Double,
        invertWhiteLines: Boolean,
        monochrome: Boolean
    ) {
        when (entity) {
            is CadLine -> canvas.drawLine(toX(entity.start.x), toY(entity.start.y), toX(entity.end.x), toY(entity.end.y), paint)
            is CadPolyline -> if (entity.points.size >= 2) {
                val path = Path()
                path.moveTo(toX(entity.points[0].x), toY(entity.points[0].y))
                for (i in 1 until entity.points.size) {
                    path.lineTo(toX(entity.points[i].x), toY(entity.points[i].y))
                }
                if (entity.isClosed) path.close()
                canvas.drawPath(path, paint)
            }
            is CadCircle -> canvas.drawCircle(toX(entity.center.x), toY(entity.center.y), (entity.radius * scale).toFloat(), paint)
            is CadArc -> {
                val r = (entity.radius * scale).toFloat()
                val cx = toX(entity.center.x)
                val cy = toY(entity.center.y)
                val rect = RectF(cx - r, cy - r, cx + r, cy + r)
                val sweep = GeometryEngine.normalizeSweepDeg(entity.startAngleDeg, entity.endAngleDeg)
                canvas.drawArc(rect, -entity.startAngleDeg.toFloat(), -sweep.toFloat(), false, paint)
            }
            is CadEllipse -> {
                val pts = GeometryEngine.sampleEllipsePoints(entity, 48)
                if (pts.size >= 2) {
                    val path = Path()
                    path.moveTo(toX(pts[0].x), toY(pts[0].y))
                    for (i in 1 until pts.size) path.lineTo(toX(pts[i].x), toY(pts[i].y))
                    canvas.drawPath(path, paint)
                }
            }
            is CadSpline -> {
                val pts = GeometryEngine.sampleSplinePoints(entity, 10)
                if (pts.size >= 2) {
                    val path = Path()
                    path.moveTo(toX(pts[0].x), toY(pts[0].y))
                    for (i in 1 until pts.size) path.lineTo(toX(pts[i].x), toY(pts[i].y))
                    canvas.drawPath(path, paint)
                }
            }
            is CadPoint -> canvas.drawCircle(toX(entity.position.x), toY(entity.position.y), 3f, paint)
            is CadText -> {
                textPaint.color = paint.color
                textPaint.textSize = max(9f, (entity.height * scale).toFloat())
                canvas.save()
                canvas.translate(toX(entity.position.x), toY(entity.position.y))
                canvas.rotate(-entity.rotationDeg.toFloat())
                canvas.drawText(entity.text, 0f, 0f, textPaint)
                canvas.restore()
            }
            is CadBlockReference -> {
                val def = doc.blocks[entity.blockName] ?: return
                for (sub in GeometryEngine.explodeBlockReference(entity, def)) {
                    drawEntityOnCanvas(sub, doc, canvas, paint, textPaint, toX, toY, scale, invertWhiteLines, monochrome)
                }
            }
            is CadDimension -> {
                val dimColor = when {
                    monochrome -> paint.color
                    invertWhiteLines -> Color.rgb(0, 103, 130)
                    else -> doc.dimensionStyle.lineColorArgb
                }
                val origColor = paint.color
                paint.color = dimColor
                paint.strokeWidth = max(1f, paint.strokeWidth * 0.75f)
                canvas.drawLine(toX(entity.p1.x), toY(entity.p1.y), toX(entity.dimLinePoint.x), toY(entity.dimLinePoint.y), paint)
                canvas.drawLine(toX(entity.p2.x), toY(entity.p2.y), toX(entity.dimLinePoint.x), toY(entity.dimLinePoint.y), paint)
                val valNum = GeometryEngine.computeDimensionValue(entity, doc.dimensionStyle.scaleFactor)
                val label = entity.textOverride ?: formatDimText(entity.dimType, valNum, doc.dimensionStyle.decimalPrecision, doc.units.shortLabel)
                textPaint.color = when {
                    monochrome -> paint.color
                    invertWhiteLines -> Color.rgb(178, 106, 0)
                    else -> doc.dimensionStyle.textColorArgb
                }
                textPaint.textSize = max(10f, (doc.dimensionStyle.textHeight * scale).toFloat().coerceAtMost(24f))
                canvas.drawText(label, toX(entity.dimLinePoint.x), toY(entity.dimLinePoint.y) - 4f, textPaint)
                paint.color = origColor
            }
            is CadHatch -> if (entity.boundary.size >= 3) {
                val path = Path().apply {
                    moveTo(toX(entity.boundary[0].x), toY(entity.boundary[0].y))
                    for (i in 1 until entity.boundary.size) lineTo(toX(entity.boundary[i].x), toY(entity.boundary[i].y))
                    close()
                }
                if (entity.solidFill) {
                    val fillPaint = Paint(paint).apply {
                        style = Paint.Style.FILL
                        alpha = 85
                    }
                    canvas.drawPath(path, fillPaint)
                } else {
                    val hatchPaint = Paint(paint).apply {
                        strokeWidth = max(1f, paint.strokeWidth * 0.65f)
                    }
                    for ((a, b) in GeometryOperations.generateHatchLines(entity)) {
                        canvas.drawLine(toX(a.x), toY(a.y), toX(b.x), toY(b.y), hatchPaint)
                    }
                }
                canvas.drawPath(path, paint)
            }
            is CadMultiline -> if (entity.points.size >= 2) {
                val (left, right) = GeometryOperations.multilineOffsetPolygons(entity)
                for (chain in listOf(left, right)) {
                    if (chain.size < 2) continue
                    val path = Path().apply {
                        moveTo(toX(chain[0].x), toY(chain[0].y))
                        for (i in 1 until chain.size) lineTo(toX(chain[i].x), toY(chain[i].y))
                        if (entity.isClosed) close()
                    }
                    canvas.drawPath(path, paint)
                }
                if (!entity.isClosed && left.isNotEmpty() && right.isNotEmpty()) {
                    canvas.drawLine(toX(left.first().x), toY(left.first().y), toX(right.first().x), toY(right.first().y), paint)
                    canvas.drawLine(toX(left.last().x), toY(left.last().y), toX(right.last().x), toY(right.last().y), paint)
                }
            }
            is CadRay, is CadXLine -> {
                val segs = GeometryEngine.entityToSegments(entity, doc.blocks)
                for ((a, b) in segs) {
                    canvas.drawLine(toX(a.x), toY(a.y), toX(b.x), toY(b.y), paint)
                }
            }
        }
    }

    fun formatDimText(type: DimensionType, value: Double, precision: Int, units: String): String =
        CadFormatter.formatDimText(type, value, precision, units)
}
