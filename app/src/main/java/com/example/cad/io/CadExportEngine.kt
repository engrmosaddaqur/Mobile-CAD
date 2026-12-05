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
import com.example.cad.model.DimArrowStyle
import com.example.cad.model.DimensionType
import com.example.cad.model.Vec2
import java.io.OutputStream
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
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
                    error("Binary DWG encoding failed for '${doc.name}'. Try DXF or .cadmaster export.")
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
                plotScaleLabel = config.plotScale.label,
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
        plotScaleLabel: String = "Fit to Sheet",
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
        val availH = max(10f, heightPx - pad * 2f - (if (drawTitleBlock) max(68f, heightPx * 0.07f) else 0f))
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
            val layout = doc.activeLayout
            val heading = layout.titleBlockTitle.ifBlank { doc.name }
            val dwgNo = layout.titleBlockDrawingNo.ifBlank { "DWG-001" }
            val author = layout.titleBlockAuthor.ifBlank { "Mobile CAD" }

            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(2f, widthPx * 0.0014f)
                color = if (invertWhiteLines) Color.rgb(30, 41, 59) else Color.CYAN
            }
            val m = max(24f, pad * 0.6f)
            val boxW = max(360f, widthPx * 0.34f)
            val boxH = max(68f, heightPx * 0.072f)
            canvas.drawRect(m, m, widthPx - m, heightPx - m, borderPaint)
            canvas.drawRect(widthPx - m - boxW, heightPx - m - boxH, widthPx - m, heightPx - m, borderPaint)
            canvas.drawLine(widthPx - m - boxW, heightPx - m - boxH * 0.48f, widthPx - m, heightPx - m - boxH * 0.48f, borderPaint)
            textPaint.color = borderPaint.color
            textPaint.textSize = max(14f, boxH * 0.26f)
            canvas.drawText("$heading | $dwgNo | ${layout.name}", widthPx - m - boxW + 14f, heightPx - m - boxH * 0.60f, textPaint)
            textPaint.textSize = max(11f, boxH * 0.19f)
            canvas.drawText("$author • $plotScaleLabel • ${doc.units.shortLabel} • ${plotEntities.size} objs", widthPx - m - boxW + 14f, heightPx - m - boxH * 0.18f, textPaint)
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
                val sz = max(9f, (entity.height * scale).toFloat())
                textPaint.textSize = sz
                canvas.save()
                canvas.translate(toX(entity.position.x), toY(entity.position.y))
                canvas.rotate(-entity.rotationDeg.toFloat())
                val lines = if (entity.isMultiline || '\n' in entity.text) entity.text.split("\n") else listOf(entity.text)
                lines.forEachIndexed { lineIdx, lineStr ->
                    canvas.drawText(lineStr, 0f, lineIdx * sz * 1.25f, textPaint)
                }
                canvas.restore()
            }
            is CadBlockReference -> {
                val def = doc.blocks[entity.blockName] ?: return
                for (sub in GeometryEngine.explodeBlockReference(entity, def)) {
                    drawEntityOnCanvas(sub, doc, canvas, paint, textPaint, toX, toY, scale, invertWhiteLines, monochrome)
                }
            }
            is CadDimension -> drawRasterDimension(entity, doc, canvas, paint, textPaint, toX, toY, scale, invertWhiteLines, monochrome)
            is CadHatch -> if (entity.boundary.size >= 3) {
                val path = Path().apply {
                    moveTo(toX(entity.boundary[0].x), toY(entity.boundary[0].y))
                    for (i in 1 until entity.boundary.size) lineTo(toX(entity.boundary[i].x), toY(entity.boundary[i].y))
                    close()
                }
                if (entity.solidFill || entity.patternName.equals("SOLID", true)) {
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

    private fun drawRasterDimension(
        dim: CadDimension,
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
        val style = doc.dimensionStyle
        val origColor = paint.color
        val origStroke = paint.strokeWidth
        val origStyle = paint.style

        paint.color = when {
            monochrome -> origColor
            invertWhiteLines -> Color.rgb(0, 103, 130)
            else -> style.lineColorArgb
        }
        paint.strokeWidth = max(1f, origStroke * 0.78f)
        val arrowPx = (style.arrowSize * scale).toFloat().coerceIn(7f, 20f)
        val sp1x = toX(dim.p1.x); val sp1y = toY(dim.p1.y)
        val sp2x = toX(dim.p2.x); val sp2y = toY(dim.p2.y)
        val sdx = toX(dim.dimLinePoint.x); val sdy = toY(dim.dimLinePoint.y)

        fun drawArrow(tx: Float, ty: Float, fx: Float, fy: Float) {
            val dx = tx - fx; val dy = ty - fy
            val len = hypot(dx.toDouble(), dy.toDouble()).toFloat()
            if (len < 1f) return
            val ux = dx / len; val uy = dy / len
            when (style.arrowheadStyle) {
                DimArrowStyle.ARCHITECTURAL_TICK -> {
                    val half = arrowPx * 0.5f
                    val ax = ux - uy; val ay = uy + ux
                    val al = hypot(ax.toDouble(), ay.toDouble()).toFloat().coerceAtLeast(1f)
                    canvas.drawLine(tx - ax / al * half, ty - ay / al * half, tx + ax / al * half, ty + ay / al * half, paint)
                }
                DimArrowStyle.DOT -> {
                    paint.style = Paint.Style.FILL
                    canvas.drawCircle(tx, ty, max(2.5f, arrowPx * 0.28f), paint)
                    paint.style = Paint.Style.STROKE
                }
                DimArrowStyle.OPEN -> {
                    val wing = arrowPx * 0.36f
                    val bx = tx - ux * arrowPx; val by = ty - uy * arrowPx
                    canvas.drawLine(tx, ty, bx - uy * wing, by + ux * wing, paint)
                    canvas.drawLine(tx, ty, bx + uy * wing, by - ux * wing, paint)
                }
                DimArrowStyle.CLOSED_FILLED -> {
                    val wing = arrowPx * 0.35f
                    val bx = tx - ux * arrowPx; val by = ty - uy * arrowPx
                    val path = Path().apply {
                        moveTo(tx, ty)
                        lineTo(bx - uy * wing, by + ux * wing)
                        lineTo(bx + uy * wing, by - ux * wing)
                        close()
                    }
                    paint.style = Paint.Style.FILL
                    canvas.drawPath(path, paint)
                    paint.style = Paint.Style.STROKE
                }
            }
        }

        var labelX = sdx
        var labelY = sdy - 5f
        when (dim.dimType) {
            DimensionType.LINEAR, DimensionType.CONTINUE, DimensionType.BASELINE -> {
                val isHoriz = abs(dim.dimLinePoint.y - (dim.p1.y + dim.p2.y) * 0.5) >=
                    abs(dim.dimLinePoint.x - (dim.p1.x + dim.p2.x) * 0.5)
                val d1x = if (isHoriz) sp1x else sdx; val d1y = if (isHoriz) sdy else sp1y
                val d2x = if (isHoriz) sp2x else sdx; val d2y = if (isHoriz) sdy else sp2y
                canvas.drawLine(sp1x, sp1y, d1x, d1y, paint)
                canvas.drawLine(sp2x, sp2y, d2x, d2y, paint)
                canvas.drawLine(d1x, d1y, d2x, d2y, paint)
                drawArrow(d1x, d1y, d2x, d2y)
                drawArrow(d2x, d2y, d1x, d1y)
                labelX = (d1x + d2x) * 0.5f
                labelY = (d1y + d2y) * 0.5f - 6f
            }
            DimensionType.ALIGNED -> {
                val dir = (dim.p2 - dim.p1).normalized()
                val n = dir.perpendicular()
                val off = (dim.dimLinePoint - dim.p1).dot(n)
                val w1 = dim.p1 + n * off; val w2 = dim.p2 + n * off
                val d1x = toX(w1.x); val d1y = toY(w1.y)
                val d2x = toX(w2.x); val d2y = toY(w2.y)
                canvas.drawLine(sp1x, sp1y, d1x, d1y, paint)
                canvas.drawLine(sp2x, sp2y, d2x, d2y, paint)
                canvas.drawLine(d1x, d1y, d2x, d2y, paint)
                drawArrow(d1x, d1y, d2x, d2y)
                drawArrow(d2x, d2y, d1x, d1y)
                labelX = (d1x + d2x) * 0.5f
                labelY = (d1y + d2y) * 0.5f - 6f
            }
            DimensionType.RADIUS, DimensionType.DIAMETER -> {
                canvas.drawLine(sp1x, sp1y, sp2x, sp2y, paint)
                canvas.drawLine(sp2x, sp2y, sdx, sdy, paint)
                drawArrow(sp2x, sp2y, sp1x, sp1y)
            }
            DimensionType.ANGULAR, DimensionType.ARC_LENGTH -> {
                val p3 = dim.p3 ?: dim.dimLinePoint
                canvas.drawLine(sp1x, sp1y, sp2x, sp2y, paint)
                canvas.drawLine(sp1x, sp1y, toX(p3.x), toY(p3.y), paint)
            }
            DimensionType.ORDINATE -> {
                val elbowX = if (abs(dim.dimLinePoint.y - dim.p1.y) >= abs(dim.dimLinePoint.x - dim.p1.x)) sp1x else sdx
                val elbowY = if (abs(dim.dimLinePoint.y - dim.p1.y) >= abs(dim.dimLinePoint.x - dim.p1.x)) sdy else sp1y
                canvas.drawLine(sp1x, sp1y, elbowX, elbowY, paint)
                canvas.drawLine(elbowX, elbowY, sdx, sdy, paint)
            }
            DimensionType.LEADER, DimensionType.MULTILEADER -> {
                val landingX = sdx + 22f
                canvas.drawLine(sp1x, sp1y, sdx, sdy, paint)
                canvas.drawLine(sdx, sdy, landingX, sdy, paint)
                drawArrow(sp1x, sp1y, sdx, sdy)
                labelX = landingX + 4f
                labelY = sdy + 4f
            }
        }

        val valNum = GeometryEngine.computeDimensionValue(dim, style.scaleFactor)
        val label = dim.textOverride ?: if (dim.dimType == DimensionType.LEADER || dim.dimType == DimensionType.MULTILEADER) {
            dim.leaderLabel.ifEmpty { "NOTE" }
        } else {
            CadFormatter.formatDimText(doc, dim.dimType, valNum)
        }
        textPaint.color = when {
            monochrome -> origColor
            invertWhiteLines -> Color.rgb(178, 106, 0)
            else -> style.textColorArgb
        }
        textPaint.textSize = max(11f, (style.textHeight * scale).toFloat().coerceAtMost(24f))
        canvas.drawText(label, labelX, labelY, textPaint)

        paint.color = origColor
        paint.strokeWidth = origStroke
        paint.style = origStyle
    }

    fun formatDimText(type: DimensionType, value: Double, precision: Int, units: String): String =
        CadFormatter.formatDimText(type, value, precision, units)
}
