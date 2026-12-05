package com.example.desktop

import com.example.cad.geometry.CadFormatter
import com.example.cad.geometry.CadSpatialIndex
import com.example.cad.geometry.GeometryEngine
import com.example.cad.geometry.GeometryOperations
import com.example.cad.geometry.IntArrayList
import com.example.cad.geometry.SnapResult
import com.example.cad.io.CadVectorExporter
import com.example.cad.io.DxfWriter
import com.example.cad.io.ExportBackgroundMode
import com.example.cad.io.ExportConfig
import com.example.cad.io.ExportFormat
import com.example.cad.model.Bounds2D
import com.example.cad.model.CadDocument
import com.example.cad.model.CadEntity
import com.example.cad.model.CadEntity.*
import com.example.cad.model.CadGridStyle
import com.example.cad.model.CadLayer
import com.example.cad.model.CadLineType
import com.example.cad.model.CadTextAlignment
import com.example.cad.model.CadTextFont
import com.example.cad.model.CanvasBackgroundTheme
import com.example.cad.model.DimArrowStyle
import com.example.cad.model.DimensionTextPosition
import com.example.cad.model.DimensionType
import com.example.cad.model.HardwareAccelConfig
import com.example.cad.model.OsnapType
import com.example.cad.model.SnapSettings
import com.example.cad.model.Vec2
import com.example.cad.render.PreviewGeometry
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.font.TextAttribute
import java.awt.geom.AffineTransform
import java.awt.geom.Ellipse2D
import java.awt.geom.Line2D
import java.awt.geom.Path2D
import java.awt.geom.Rectangle2D
import java.awt.image.BufferedImage
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.tan

object DesktopRenderer {

    private val scratchVisible = IntArrayList(1024)
    private var scratchStamp = IntArray(1024)
    private var scratchSeq = 1

    @Volatile
    var lastRenderedVisibleCount: Int = 0
        private set

    fun renderScene(
        g2: Graphics2D,
        doc: CadDocument,
        viewport: DesktopViewport,
        snapSettings: SnapSettings,
        bgTheme: CanvasBackgroundTheme,
        cursorWorld: Vec2?,
        snapResult: SnapResult?,
        preview: PreviewGeometry,
        spatialIndex: CadSpatialIndex? = null,
        plotPreviewOnly: Boolean = false,
        hardwareConfig: HardwareAccelConfig = HardwareAccelConfig()
    ) {
        g2.setRenderingHint(
            RenderingHints.KEY_ANTIALIASING,
            if (hardwareConfig.antiAliasingEnabled) RenderingHints.VALUE_ANTIALIAS_ON else RenderingHints.VALUE_ANTIALIAS_OFF
        )
        g2.setRenderingHint(
            RenderingHints.KEY_TEXT_ANTIALIASING,
            if (hardwareConfig.antiAliasingEnabled) RenderingHints.VALUE_TEXT_ANTIALIAS_ON else RenderingHints.VALUE_TEXT_ANTIALIAS_OFF
        )

        g2.color = Color(bgTheme.backgroundArgb.toInt(), true)
        g2.fillRect(0, 0, viewport.viewWidthPx.toInt() + 2, viewport.viewHeightPx.toInt() + 2)

        val visibleBounds = viewport.visibleWorldBounds()
        val layout = doc.activeLayout
        if (!layout.isModelSpace) {
            drawPaperSpaceSheet(g2, layout, viewport, bgTheme.isDarkCanvas)
        }

        if (!plotPreviewOnly && snapSettings.gridVisible) {
            drawAdaptiveGrid(g2, viewport, visibleBounds, snapSettings, bgTheme.isDarkCanvas)
        }
        if (!plotPreviewOnly) {
            drawAxesAndUcs(g2, viewport, bgTheme.isDarkCanvas)
        }

        val exactLayerMap = HashMap<String, CadLayer>(doc.layers.size * 2)
        val upperLayerMap = HashMap<String, CadLayer>(doc.layers.size * 2)
        for (layer in doc.layers) {
            exactLayerMap[layer.name] = layer
            upperLayerMap[layer.name.uppercase()] = layer
        }
        val expanded = visibleBounds.expand(max(visibleBounds.width, visibleBounds.height) * 0.08)
        val entities = doc.entities
        val useIdx = spatialIndex != null && spatialIndex.entityCount == entities.size
        val lodLimit = hardwareConfig.lodThresholdEntities.coerceAtLeast(250)

        if (useIdx) {
            val idx = spatialIndex!!
            if (scratchStamp.size < entities.size) scratchStamp = IntArray(entities.size + 256)
            scratchSeq++
            if (scratchSeq == Int.MAX_VALUE) {
                scratchStamp.fill(0)
                scratchSeq = 1
            }
            idx.queryBounds(expanded, scratchVisible, scratchStamp, scratchSeq)
            val visCount = scratchVisible.size
            lastRenderedVisibleCount = visCount
            val disableDash = hardwareConfig.autoLodOptimization && visCount > lodLimit
            for (k in 0 until visCount) {
                val eIdx = scratchVisible[k]
                val entity = entities[eIdx]
                val layer = exactLayerMap[entity.layerName] ?: upperLayerMap[entity.layerName.uppercase()]
                if (layer != null && (!layer.isOn || layer.isFrozen || (plotPreviewOnly && !layer.isPlottable))) continue
                val eb = idx.boundsAt(eIdx)
                val maxDimPx = max(eb.width, eb.height) * viewport.zoom
                drawEntity(g2, entity, doc, layer, viewport, bgTheme.isDarkCanvas, false, idx, maxDimPx, disableDash, plotPreviewOnly, snapSettings.showLineweights)
            }
            if (!plotPreviewOnly) {
                for (selIdx in idx.selectedIndices) {
                    val entity = entities[selIdx]
                    if (entity.isSelected) drawGrips(g2, entity, viewport)
                }
            }
        } else {
            var rendered = 0
            val disableDash = hardwareConfig.autoLodOptimization && entities.size > lodLimit
            for (entity in entities) {
                val layer = exactLayerMap[entity.layerName] ?: upperLayerMap[entity.layerName.uppercase()]
                if (layer != null && (!layer.isOn || layer.isFrozen || (plotPreviewOnly && !layer.isPlottable))) continue
                if (entity !is CadRay && entity !is CadXLine) {
                    val eb = GeometryEngine.boundsOf(entity, doc.blocks)
                    if (!expanded.intersects(eb)) continue
                    rendered++
                    drawEntity(g2, entity, doc, layer, viewport, bgTheme.isDarkCanvas, false, null, max(eb.width, eb.height) * viewport.zoom, disableDash, plotPreviewOnly, snapSettings.showLineweights)
                } else {
                    rendered++
                    drawEntity(g2, entity, doc, layer, viewport, bgTheme.isDarkCanvas, false, null, 500.0, disableDash, plotPreviewOnly, snapSettings.showLineweights)
                }
            }
            lastRenderedVisibleCount = rendered
            if (!plotPreviewOnly) {
                for (entity in entities) {
                    if (entity.isSelected) drawGrips(g2, entity, viewport)
                }
            }
        }

        if (plotPreviewOnly) return

        for (pEntity in preview.entities) {
            drawEntity(g2, pEntity, doc, null, viewport, bgTheme.isDarkCanvas, true, null, 500.0, false, false)
        }

        preview.selectionRect?.let { (a, b) ->
            val sa = viewport.worldToScreen(a)
            val sb = viewport.worldToScreen(b)
            val isWindow = b.x >= a.x
            val c = if (isWindow) Color(0x29, 0x79, 0xFF) else Color(0x00, 0xE6, 0x76)
            val x = min(sa.x, sb.x)
            val y = min(sa.y, sb.y)
            val w = abs(sb.x - sa.x)
            val h = abs(sb.y - sa.y)
            g2.color = Color(c.red, c.green, c.blue, 42)
            g2.fill(Rectangle2D.Double(x, y, w, h))
            g2.color = c
            g2.stroke = if (isWindow) BasicStroke(1.8f) else BasicStroke(1.8f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, floatArrayOf(10f, 6f), 0f)
            g2.draw(Rectangle2D.Double(x, y, w, h))
        }

        snapResult?.trackingGuide?.let { (a, b) ->
            val sa = viewport.worldToScreen(a)
            val sb = viewport.worldToScreen(b)
            g2.color = Color(0x00, 0xE6, 0x76, 190)
            g2.stroke = BasicStroke(1.4f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, floatArrayOf(8f, 6f), 0f)
            g2.draw(Line2D.Double(sa.x, sa.y, sb.x, sb.y))
        }

        val activePt = snapResult?.point ?: cursorWorld
        activePt?.let { wp ->
            val sp = viewport.worldToScreen(wp)
            val half = max(24.0, min(viewport.viewWidthPx, viewport.viewHeightPx) * 0.04)
            g2.color = if (bgTheme.isDarkCanvas) Color(236, 242, 248, 150) else Color(16, 25, 35, 150)
            g2.stroke = BasicStroke(1.1f)
            g2.draw(Line2D.Double(sp.x - half, sp.y, sp.x + half, sp.y))
            g2.draw(Line2D.Double(sp.x, sp.y - half, sp.x, sp.y + half))
            g2.draw(Rectangle2D.Double(sp.x - 5, sp.y - 5, 10.0, 10.0))
            snapResult?.osnapType?.let { drawOsnapMarker(g2, sp.x, sp.y, it) }
        }

        if (preview.measurementText != null && preview.measurementAnchor != null) {
            val sp = viewport.worldToScreen(preview.measurementAnchor)
            g2.font = Font(Font.MONOSPACED, Font.BOLD, 13)
            val fm = g2.fontMetrics
            val padH = 8
            val tw = fm.stringWidth(preview.measurementText)
            val bx = sp.x + 14
            val by = sp.y - 26
            g2.color = Color(19, 27, 38, 225)
            g2.fillRoundRect(bx.toInt(), by.toInt(), tw + padH * 2, fm.height + 6, 8, 8)
            g2.color = Color(0, 229, 255)
            g2.drawString(preview.measurementText, (bx + padH).toFloat(), (by + fm.ascent + 3).toFloat())
        }
    }

    private fun adaptiveStep(baseSpacing: Double, zoom: Double, adaptive: Boolean): Double {
        val safe = baseSpacing.coerceAtLeast(0.05)
        val px = safe * zoom
        if (!adaptive) return if (px < 6.0) safe * ceil(8.0 / max(0.1, px)) else safe
        return when {
            px < 16.0 -> safe * 10.0.pow(ceil(log10(28.0 / max(0.01, px))))
            px > 180.0 -> max(0.01, safe * 10.0.pow(floor(log10(48.0 / px))))
            else -> safe
        }
    }

    private fun drawAdaptiveGrid(g2: Graphics2D, viewport: DesktopViewport, bounds: Bounds2D, snap: SnapSettings, isDark: Boolean) {
        val stepX = adaptiveStep(snap.effectiveGridX, viewport.zoom, snap.adaptiveGrid)
        val stepY = adaptiveStep(snap.effectiveGridY, viewport.zoom, snap.adaptiveGrid)
        val majorEvery = snap.majorLineEvery.coerceIn(2, 20)
        val minorColor = if (isDark) Color(0x1A, 0x25, 0x35) else Color(0xE1, 0xE8, 0xF0)
        val majorColor = if (isDark) Color(0x28, 0x3A, 0x52) else Color(0xC2, 0xD0, 0xE0)
        val halfW = viewport.viewWidthPx * 0.5
        val halfH = viewport.viewHeightPx * 0.5
        val startX = floor(bounds.minX / stepX) * stepX
        val endX = ceil(bounds.maxX / stepX) * stepX
        val startY = floor(bounds.minY / stepY) * stepY
        val endY = ceil(bounds.maxY / stepY) * stepY

        if (snap.gridStyle == CadGridStyle.DOTS) {
            val dotMin = if (isDark) Color(0x33, 0x49, 0x66) else Color(0xAA, 0xB8, 0xC9)
            val dotMaj = if (isDark) Color(0x4F, 0x6D, 0x94) else Color(0x7D, 0x91, 0xAA)
            var x = startX
            var xc = 0
            while (x <= endX && xc < 85) {
                val sx = halfW + (x - viewport.centerWorld.x) * viewport.zoom
                val majX = abs((x / (stepX * majorEvery)) - round(x / (stepX * majorEvery))) < 1e-4
                var y = startY
                var yc = 0
                while (y <= endY && yc < 85) {
                    val sy = halfH - (y - viewport.centerWorld.y) * viewport.zoom
                    val majY = abs((y / (stepY * majorEvery)) - round(y / (stepY * majorEvery))) < 1e-4
                    val maj = majX && majY
                    val sz = if (maj) 3.0 else 1.8
                    g2.color = if (maj) dotMaj else dotMin
                    g2.fill(Rectangle2D.Double(sx - sz * 0.5, sy - sz * 0.5, sz, sz))
                    y += stepY
                    yc++
                }
                x += stepX
                xc++
            }
            return
        }

        var x = startX
        var c = 0
        while (x <= endX && c < 180) {
            val sx = halfW + (x - viewport.centerWorld.x) * viewport.zoom
            val maj = abs((x / (stepX * majorEvery)) - round(x / (stepX * majorEvery))) < 1e-4
            g2.color = if (maj) majorColor else minorColor
            g2.stroke = BasicStroke(if (maj) 1.2f else 0.7f)
            g2.draw(Line2D.Double(sx, 0.0, sx, viewport.viewHeightPx))
            x += stepX
            c++
        }
        var y = startY
        c = 0
        while (y <= endY && c < 180) {
            val sy = halfH - (y - viewport.centerWorld.y) * viewport.zoom
            val maj = abs((y / (stepY * majorEvery)) - round(y / (stepY * majorEvery))) < 1e-4
            g2.color = if (maj) majorColor else minorColor
            g2.stroke = BasicStroke(if (maj) 1.2f else 0.7f)
            g2.draw(Line2D.Double(0.0, sy, viewport.viewWidthPx, sy))
            y += stepY
            c++
        }
    }

    private fun drawAxesAndUcs(g2: Graphics2D, viewport: DesktopViewport, isDark: Boolean) {
        val origin = viewport.worldToScreen(Vec2.ZERO)
        val alpha = if (isDark) 105 else 130
        if (origin.y in -10.0..viewport.viewHeightPx + 10.0) {
            g2.color = Color(255, 82, 82, alpha)
            g2.stroke = BasicStroke(1.3f)
            g2.draw(Line2D.Double(0.0, origin.y, viewport.viewWidthPx, origin.y))
        }
        if (origin.x in -10.0..viewport.viewWidthPx + 10.0) {
            g2.color = Color(0, 230, 118, alpha)
            g2.stroke = BasicStroke(1.3f)
            g2.draw(Line2D.Double(origin.x, 0.0, origin.x, viewport.viewHeightPx))
        }
        val ux = 36.0
        val uy = viewport.viewHeightPx - 36.0
        g2.stroke = BasicStroke(2.2f)
        g2.color = Color(255, 82, 82)
        g2.draw(Line2D.Double(ux, uy, ux + 26.0, uy))
        g2.color = Color(0, 230, 118)
        g2.draw(Line2D.Double(ux, uy, ux, uy - 26.0))
        g2.color = Color(159, 176, 199)
        g2.stroke = BasicStroke(1.3f)
        g2.draw(Rectangle2D.Double(ux - 4, uy - 4, 8.0, 8.0))
    }

    private fun drawPaperSpaceSheet(g2: Graphics2D, layout: com.example.cad.model.CadLayout, viewport: DesktopViewport, isDark: Boolean) {
        val hw = layout.paperWidthMm * 0.5
        val hh = layout.paperHeightMm * 0.5
        val tl = viewport.worldToScreen(Vec2(-hw, hh))
        val br = viewport.worldToScreen(Vec2(hw, -hh))
        val sw = br.x - tl.x
        val sh = br.y - tl.y
        if (sw <= 4 || sh <= 4) return
        g2.color = if (isDark) Color(0x12, 0x1C, 0x29) else Color.WHITE
        g2.fill(Rectangle2D.Double(tl.x, tl.y, sw, sh))
        g2.color = Color(0, 229, 255, 180)
        g2.stroke = BasicStroke(2f)
        g2.draw(Rectangle2D.Double(tl.x, tl.y, sw, sh))
    }

    private fun drawGrips(g2: Graphics2D, entity: CadEntity, viewport: DesktopViewport) {
        for (g in GeometryOperations.gripsOf(entity)) {
            val sp = viewport.worldToScreen(g)
            g2.color = Color(0, 229, 255)
            g2.fill(Rectangle2D.Double(sp.x - 5, sp.y - 5, 10.0, 10.0))
            g2.color = Color(8, 12, 18)
            g2.stroke = BasicStroke(1.4f)
            g2.draw(Rectangle2D.Double(sp.x - 5, sp.y - 5, 10.0, 10.0))
        }
    }

    private fun drawEntity(
        g2: Graphics2D,
        entity: CadEntity,
        doc: CadDocument,
        layer: CadLayer?,
        viewport: DesktopViewport,
        isDark: Boolean,
        isPreview: Boolean,
        spatialIndex: CadSpatialIndex?,
        screenExtentPx: Double,
        suppressDash: Boolean,
        ignoreSelection: Boolean,
        showLineweights: Boolean = true
    ) {
        val selected = entity.isSelected && !ignoreSelection
        val baseArgb = entity.colorArgb ?: layer?.colorArgb ?: 0xFFFFFFFF.toInt()
        val rgb = if (!isDark && (baseArgb and 0xFFFFFF) == 0xFFFFFF) 0xFF101923.toInt() else baseArgb
        val alpha = if (isPreview) 215 else ((1f - entity.transparency.coerceIn(0f, 0.9f)) * 255f).toInt()
        val c = if (selected) Color(0, 229, 255, alpha) else Color((rgb shr 16) and 0xFF, (rgb shr 8) and 0xFF, rgb and 0xFF, alpha)
        val lw = entity.lineWeightMm ?: layer?.lineWeightMm ?: 0.25f
        val strokePx = if (showLineweights) max(1.4f, lw * 4.8f) + (if (selected) 1.4f else 0f) else 1.4f + (if (selected) 1.4f else 0f)
        val lt = entity.lineType ?: layer?.lineType ?: CadLineType.CONTINUOUS
        val dash = when {
            isPreview -> floatArrayOf(10f, 5f)
            selected -> floatArrayOf(12f, 5f)
            suppressDash -> null
            else -> lt.dashPatternPx
        }
        g2.color = c
        g2.stroke = if (dash == null) {
            BasicStroke(strokePx, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        } else {
            BasicStroke(strokePx, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10f, dash, 0f)
        }

        when (entity) {
            is CadLine -> {
                val a = viewport.worldToScreen(entity.start)
                val b = viewport.worldToScreen(entity.end)
                g2.draw(Line2D.Double(a.x, a.y, b.x, b.y))
            }
            is CadPolyline -> if (entity.points.size >= 2) {
                val path = Path2D.Double()
                val p0 = viewport.worldToScreen(entity.points[0])
                path.moveTo(p0.x, p0.y)
                for (i in 1 until entity.points.size) {
                    val pi = viewport.worldToScreen(entity.points[i])
                    path.lineTo(pi.x, pi.y)
                }
                if (entity.isClosed) path.closePath()
                g2.draw(path)
            }
            is CadCircle -> {
                val sc = viewport.worldToScreen(entity.center)
                val r = entity.radius * viewport.zoom
                if (r > 0.5) g2.draw(Ellipse2D.Double(sc.x - r, sc.y - r, r * 2, r * 2))
            }
            is CadArc -> {
                val r = entity.radius * viewport.zoom
                if (r < 0.5) return
                val sweep = GeometryEngine.normalizeSweepDeg(entity.startAngleDeg, entity.endAngleDeg)
                val count = max(8, (36 * sweep / 360.0).toInt())
                val path = Path2D.Double()
                for (i in 0..count) {
                    val rad = Math.toRadians(entity.startAngleDeg + sweep * (i.toDouble() / count))
                    val sp = viewport.worldToScreen(Vec2(entity.center.x + entity.radius * cos(rad), entity.center.y + entity.radius * sin(rad)))
                    if (i == 0) path.moveTo(sp.x, sp.y) else path.lineTo(sp.x, sp.y)
                }
                g2.draw(path)
            }
            is CadEllipse -> {
                val pts = GeometryEngine.sampleEllipsePoints(entity, 48)
                if (pts.size >= 2) {
                    val path = Path2D.Double()
                    val p0 = viewport.worldToScreen(pts[0])
                    path.moveTo(p0.x, p0.y)
                    for (i in 1 until pts.size) {
                        val pi = viewport.worldToScreen(pts[i])
                        path.lineTo(pi.x, pi.y)
                    }
                    g2.draw(path)
                }
            }
            is CadSpline -> {
                val pts = GeometryEngine.sampleSplinePoints(entity, 10)
                if (pts.size >= 2) {
                    val path = Path2D.Double()
                    val p0 = viewport.worldToScreen(pts[0])
                    path.moveTo(p0.x, p0.y)
                    for (i in 1 until pts.size) {
                        val pi = viewport.worldToScreen(pts[i])
                        path.lineTo(pi.x, pi.y)
                    }
                    g2.draw(path)
                }
            }
            is CadPoint -> {
                val sp = viewport.worldToScreen(entity.position)
                g2.draw(Line2D.Double(sp.x - 5, sp.y - 5, sp.x + 5, sp.y + 5))
                g2.draw(Line2D.Double(sp.x - 5, sp.y + 5, sp.x + 5, sp.y - 5))
            }
            is CadRay -> {
                val end = entity.origin + entity.direction.normalized() * 50000.0
                val a = viewport.worldToScreen(entity.origin)
                val b = viewport.worldToScreen(end)
                g2.draw(Line2D.Double(a.x, a.y, b.x, b.y))
            }
            is CadXLine -> {
                val d = entity.direction.normalized() * 50000.0
                val a = viewport.worldToScreen(entity.origin - d)
                val b = viewport.worldToScreen(entity.origin + d)
                g2.draw(Line2D.Double(a.x, a.y, b.x, b.y))
            }
            is CadText -> {
                val px = (entity.height * viewport.zoom).toFloat().coerceIn(8f, 96f)
                val sp = viewport.worldToScreen(entity.position)
                val tStyle = doc.textStyleByName(entity.textStyleName)
                val fontName = when (tStyle.fontFamily) {
                    CadTextFont.SIMPLEX_MONO -> Font.MONOSPACED
                    CadTextFont.ARIAL_SANS, CadTextFont.TECHNICAL_CONDENSED -> Font.SANS_SERIF
                    CadTextFont.ROMANS_SERIF -> Font.SERIF
                }
                val fontStyle = (if (tStyle.isBold) Font.BOLD else Font.PLAIN) or (if (tStyle.isItalic) Font.ITALIC else Font.PLAIN)
                var font = Font(fontName, fontStyle, px.toInt())
                val at = AffineTransform.getScaleInstance(tStyle.widthFactor.coerceIn(0.4, 2.5), 1.0)
                if (abs(tStyle.obliqueAngleDeg) > 0.5) {
                    at.shear(-tan(Math.toRadians(tStyle.obliqueAngleDeg.coerceIn(-45.0, 45.0))), 0.0)
                }
                font = font.deriveFont(at)
                g2.font = font
                val fm = g2.fontMetrics
                val tw = fm.stringWidth(entity.text)
                val xOff = when (entity.alignment) {
                    CadTextAlignment.LEFT -> 0f
                    CadTextAlignment.CENTER -> -tw * 0.5f
                    CadTextAlignment.RIGHT -> -tw.toFloat()
                }
                val oldTx = g2.transform
                g2.translate(sp.x, sp.y)
                g2.rotate(Math.toRadians(-entity.rotationDeg))
                val lines = if (entity.isMultiline || '\n' in entity.text) entity.text.split("\n") else listOf(entity.text)
                val lineStep = fm.height.toFloat() * 1.15f
                lines.forEachIndexed { idx, line ->
                    g2.drawString(line, xOff, idx * lineStep)
                }
                g2.transform = oldTx
            }
            is CadHatch -> if (entity.boundary.size >= 3) {
                val poly = Path2D.Double()
                val p0 = viewport.worldToScreen(entity.boundary[0])
                poly.moveTo(p0.x, p0.y)
                for (i in 1 until entity.boundary.size) {
                    val pi = viewport.worldToScreen(entity.boundary[i])
                    poly.lineTo(pi.x, pi.y)
                }
                poly.closePath()
                if (entity.solidFill || entity.patternName.equals("SOLID", ignoreCase = true)) {
                    g2.color = Color(c.red, c.green, c.blue, (alpha * 0.30).toInt().coerceIn(20, 220))
                    g2.fill(poly)
                } else if (screenExtentPx >= 14.0 || selected) {
                    g2.color = Color(c.red, c.green, c.blue, (alpha * 0.72).toInt().coerceIn(25, 230))
                    g2.stroke = BasicStroke(max(0.9f, strokePx * 0.6f))
                    for ((hs, he) in GeometryOperations.generateHatchLines(entity, maxLines = 180)) {
                        val a = viewport.worldToScreen(hs)
                        val b = viewport.worldToScreen(he)
                        g2.draw(Line2D.Double(a.x, a.y, b.x, b.y))
                    }
                }
                g2.color = c
                g2.stroke = BasicStroke(max(1.1f, strokePx * 0.85f))
                g2.draw(poly)
            }
            is CadMultiline -> if (entity.points.size >= 2) {
                val (leftRail, rightRail) = GeometryOperations.multilineOffsetPolygons(entity)
                for (rail in listOf(leftRail, rightRail)) {
                    if (rail.size < 2) continue
                    val p = Path2D.Double()
                    val s0 = viewport.worldToScreen(rail[0])
                    p.moveTo(s0.x, s0.y)
                    for (i in 1 until rail.size) {
                        val si = viewport.worldToScreen(rail[i])
                        p.lineTo(si.x, si.y)
                    }
                    if (entity.isClosed) p.closePath()
                    g2.draw(p)
                }
                if (!entity.isClosed && leftRail.size >= 2 && rightRail.size >= 2) {
                    val ls = viewport.worldToScreen(leftRail.first())
                    val rs = viewport.worldToScreen(rightRail.first())
                    val le = viewport.worldToScreen(leftRail.last())
                    val re = viewport.worldToScreen(rightRail.last())
                    g2.draw(Line2D.Double(ls.x, ls.y, rs.x, rs.y))
                    g2.draw(Line2D.Double(le.x, le.y, re.x, re.y))
                }
            }
            is CadBlockReference -> {
                val children = spatialIndex?.explodedBlockEntities(entity.id)
                    ?: doc.blocks[entity.blockName]?.let { GeometryEngine.explodeBlockReference(entity, it) }
                    ?: return
                for (sub in children) {
                    val target = if (selected) sub.copyCommon(isSelected = true) else sub
                    drawEntity(g2, target, doc, layer, viewport, isDark, isPreview, spatialIndex, screenExtentPx, suppressDash, ignoreSelection, showLineweights)
                }
            }
            is CadDimension -> drawDimension(g2, entity, doc, viewport, isDark, strokePx, ignoreSelection)
        }
    }

    private fun drawDimension(
        g2: Graphics2D,
        dim: CadDimension,
        doc: CadDocument,
        viewport: DesktopViewport,
        isDark: Boolean,
        strokePx: Float,
        ignoreSelection: Boolean
    ) {
        val style = doc.dimensionStyle
        val selected = dim.isSelected && !ignoreSelection
        val lcArgb = if (selected) 0xFF00E5FF.toInt() else style.lineColorArgb
        val lc = Color((lcArgb shr 16) and 0xFF, (lcArgb shr 8) and 0xFF, lcArgb and 0xFF)
        val tcArgb = if (!isDark && (style.textColorArgb and 0xFFFFFF) == 0xFFFFFF) 0xFFB26A00.toInt() else style.textColorArgb
        val tc = Color((tcArgb shr 16) and 0xFF, (tcArgb shr 8) and 0xFF, tcArgb and 0xFF)
        val arrowPx = (style.arrowSize * viewport.zoom).coerceIn(7.0, 20.0)
        val sp1 = viewport.worldToScreen(dim.p1)
        val sp2 = viewport.worldToScreen(dim.p2)
        val sDimPt = viewport.worldToScreen(dim.dimLinePoint)
        val valNum = GeometryEngine.computeDimensionValue(dim, style.scaleFactor)
        val label = dim.textOverride ?: CadFormatter.formatDimText(doc, dim.dimType, valNum)

        g2.color = lc
        g2.stroke = BasicStroke(strokePx)
        when (dim.dimType) {
            DimensionType.LINEAR, DimensionType.CONTINUE, DimensionType.BASELINE -> {
                val isHoriz = abs(dim.dimLinePoint.y - (dim.p1.y + dim.p2.y) * 0.5) >= abs(dim.dimLinePoint.x - (dim.p1.x + dim.p2.x) * 0.5)
                val d1x = if (isHoriz) sp1.x else sDimPt.x
                val d1y = if (isHoriz) sDimPt.y else sp1.y
                val d2x = if (isHoriz) sp2.x else sDimPt.x
                val d2y = if (isHoriz) sDimPt.y else sp2.y
                g2.draw(Line2D.Double(sp1.x, sp1.y, d1x, d1y))
                g2.draw(Line2D.Double(sp2.x, sp2.y, d2x, d2y))
                g2.draw(Line2D.Double(d1x, d1y, d2x, d2y))
                drawArrowhead(g2, d1x, d1y, d2x, d2y, style.arrowheadStyle, arrowPx)
                drawArrowhead(g2, d2x, d2y, d1x, d1y, style.arrowheadStyle, arrowPx)
                drawDimText(g2, label, (d1x + d2x) * 0.5, (d1y + d2y) * 0.5 - 8.0, tc, style.textHeight, viewport.zoom)
            }
            DimensionType.ALIGNED -> {
                val dir = (dim.p2 - dim.p1).normalized()
                val n = dir.perpendicular()
                val off = (dim.dimLinePoint - dim.p1).dot(n)
                val d1 = viewport.worldToScreen(dim.p1 + n * off)
                val d2 = viewport.worldToScreen(dim.p2 + n * off)
                g2.draw(Line2D.Double(sp1.x, sp1.y, d1.x, d1.y))
                g2.draw(Line2D.Double(sp2.x, sp2.y, d2.x, d2.y))
                g2.draw(Line2D.Double(d1.x, d1.y, d2.x, d2.y))
                drawArrowhead(g2, d1.x, d1.y, d2.x, d2.y, style.arrowheadStyle, arrowPx)
                drawArrowhead(g2, d2.x, d2.y, d1.x, d1.y, style.arrowheadStyle, arrowPx)
                drawDimText(g2, label, (d1.x + d2.x) * 0.5, (d1.y + d2.y) * 0.5 - 8.0, tc, style.textHeight, viewport.zoom)
            }
            DimensionType.ORDINATE -> {
                val elbowX = if (abs(dim.dimLinePoint.y - dim.p1.y) >= abs(dim.dimLinePoint.x - dim.p1.x)) sp1.x else sDimPt.x
                val elbowY = if (abs(dim.dimLinePoint.y - dim.p1.y) >= abs(dim.dimLinePoint.x - dim.p1.x)) sDimPt.y else sp1.y
                g2.draw(Line2D.Double(sp1.x, sp1.y, elbowX, elbowY))
                g2.draw(Line2D.Double(elbowX, elbowY, sDimPt.x, sDimPt.y))
                drawDimText(g2, label, sDimPt.x + 8, sDimPt.y - 6, tc, style.textHeight, viewport.zoom)
            }
            else -> {
                g2.draw(Line2D.Double(sp1.x, sp1.y, sp2.x, sp2.y))
                g2.draw(Line2D.Double(sp2.x, sp2.y, sDimPt.x, sDimPt.y))
                drawArrowhead(g2, sp2.x, sp2.y, sp1.x, sp1.y, style.arrowheadStyle, arrowPx)
                drawDimText(g2, dim.textOverride ?: dim.leaderLabel.ifEmpty { label }, sDimPt.x + 6, sDimPt.y - 6, tc, style.textHeight, viewport.zoom)
            }
        }
    }

    private fun drawDimText(g2: Graphics2D, label: String, sx: Double, sy: Double, tc: Color, textHeight: Double, zoom: Double) {
        val px = (textHeight * zoom).toInt().coerceIn(12, 24)
        g2.font = Font(Font.MONOSPACED, Font.BOLD, px)
        val fm = g2.fontMetrics
        val tw = fm.stringWidth(label)
        val bx = (sx - tw * 0.5 - 5.0).toInt()
        val by = (sy - fm.ascent - 2.0).toInt()
        g2.color = Color(11, 16, 23, 210)
        g2.fillRoundRect(bx, by, tw + 10, fm.height + 4, 6, 6)
        g2.color = tc
        g2.drawString(label, (sx - tw * 0.5).toFloat(), sy.toFloat())
    }

    private fun drawArrowhead(g2: Graphics2D, tx: Double, ty: Double, fx: Double, fy: Double, style: DimArrowStyle, size: Double) {
        val len = hypot(tx - fx, ty - fy)
        if (len < 1.0) return
        val ux = (tx - fx) / len
        val uy = (ty - fy) / len
        when (style) {
            DimArrowStyle.ARCHITECTURAL_TICK -> {
                val half = size * 0.5
                val dx = ux - uy
                val dy = uy + ux
                val l = hypot(dx, dy).coerceAtLeast(1.0)
                g2.draw(Line2D.Double(tx - dx / l * half, ty - dy / l * half, tx + dx / l * half, ty + dy / l * half))
            }
            DimArrowStyle.DOT -> {
                val r = max(2.5, size * 0.28)
                g2.fill(Ellipse2D.Double(tx - r, ty - r, r * 2, r * 2))
            }
            DimArrowStyle.OPEN -> {
                val wing = size * 0.36
                val bx = tx - ux * size
                val by = ty - uy * size
                g2.draw(Line2D.Double(tx, ty, bx - uy * wing, by + ux * wing))
                g2.draw(Line2D.Double(tx, ty, bx + uy * wing, by - ux * wing))
            }
            DimArrowStyle.CLOSED_FILLED -> {
                val wing = size * 0.35
                val bx = tx - ux * size
                val by = ty - uy * size
                val p = Path2D.Double()
                p.moveTo(tx, ty)
                p.lineTo(bx - uy * wing, by + ux * wing)
                p.lineTo(bx + uy * wing, by - ux * wing)
                p.closePath()
                g2.fill(p)
            }
        }
    }

    private fun drawOsnapMarker(g2: Graphics2D, cx: Double, cy: Double, type: OsnapType) {
        val s = 8.0
        g2.color = Color(255, 179, 0)
        g2.stroke = BasicStroke(2f)
        when (type) {
            OsnapType.ENDPOINT -> g2.draw(Rectangle2D.Double(cx - s, cy - s, s * 2, s * 2))
            OsnapType.MIDPOINT -> {
                val p = Path2D.Double()
                p.moveTo(cx, cy - s - 2)
                p.lineTo(cx - s, cy + s)
                p.lineTo(cx + s, cy + s)
                p.closePath()
                g2.draw(p)
            }
            OsnapType.CENTER -> g2.draw(Ellipse2D.Double(cx - s, cy - s, s * 2, s * 2))
            OsnapType.QUADRANT -> {
                val p = Path2D.Double()
                p.moveTo(cx, cy - s - 2)
                p.lineTo(cx + s + 2, cy)
                p.lineTo(cx, cy + s + 2)
                p.lineTo(cx - s - 2, cy)
                p.closePath()
                g2.draw(p)
            }
            OsnapType.INTERSECTION -> {
                g2.draw(Line2D.Double(cx - s, cy - s, cx + s, cy + s))
                g2.draw(Line2D.Double(cx - s, cy + s, cx + s, cy - s))
            }
            OsnapType.PERPENDICULAR -> {
                g2.draw(Line2D.Double(cx - s, cy + s, cx + s, cy + s))
                g2.draw(Line2D.Double(cx - s, cy - s, cx - s, cy + s))
                g2.draw(Rectangle2D.Double(cx - s, cy, s, s))
            }
            OsnapType.TANGENT -> {
                g2.draw(Ellipse2D.Double(cx - s * 0.8, cy - s * 0.8, s * 1.6, s * 1.6))
                g2.draw(Line2D.Double(cx - s, cy - s * 0.85, cx + s, cy - s * 0.85))
            }
            OsnapType.NEAREST, OsnapType.EXTENSION -> {
                g2.draw(Line2D.Double(cx - s, cy - s, cx + s, cy - s))
                g2.draw(Line2D.Double(cx - s, cy + s, cx + s, cy + s))
                g2.draw(Line2D.Double(cx - s, cy - s, cx + s, cy + s))
                g2.draw(Line2D.Double(cx + s, cy - s, cx - s, cy + s))
            }
            OsnapType.NODE -> {
                g2.draw(Ellipse2D.Double(cx - s * 0.85, cy - s * 0.85, s * 1.7, s * 1.7))
                g2.draw(Line2D.Double(cx - s, cy - s, cx + s, cy + s))
                g2.draw(Line2D.Double(cx - s, cy + s, cx + s, cy - s))
            }
            OsnapType.PARALLEL -> {
                g2.draw(Line2D.Double(cx - s, cy + s * 0.7, cx + s * 0.3, cy - s * 0.8))
                g2.draw(Line2D.Double(cx - s * 0.2, cy + s * 0.8, cx + s, cy - s * 0.7))
            }
        }
        g2.font = Font(Font.MONOSPACED, Font.BOLD, 11)
        val fm = g2.fontMetrics
        val tag = type.shortCode
        val tw = fm.stringWidth(tag)
        val bx = (cx + 12).toInt()
        val by = (cy + 10).toInt()
        g2.color = Color(16, 24, 36, 220)
        g2.fillRoundRect(bx, by, tw + 10, fm.height + 2, 6, 6)
        g2.color = Color(255, 179, 0)
        g2.drawString(tag, bx + 5, by + fm.ascent + 1)
    }

    fun exportDocument(doc: CadDocument, outFile: File, config: ExportConfig) {
        when (config.format) {
            ExportFormat.CADMASTER -> outFile.outputStream().use { com.example.cad.io.CadMasterCodec.write(doc, it) }
            ExportFormat.DXF -> outFile.outputStream().use { DxfWriter.write(doc, it) }
            ExportFormat.DWG -> outFile.outputStream().use {
                check(com.example.cad.io.DwgEngine.writeDwg(doc, it)) { "Failed to encode binary DWG." }
            }
            ExportFormat.PDF -> outFile.outputStream().use { CadVectorExporter.exportToPdf(doc, it, config) }
            ExportFormat.SVG -> outFile.outputStream().use { CadVectorExporter.exportToSvg(doc, it, config) }
            ExportFormat.PNG -> exportPng(doc, outFile, config)
            ExportFormat.JPG -> exportRaster(doc, outFile, "jpg", config)
        }
    }

    fun exportPng(doc: CadDocument, outFile: File, widthPx: Int = 2400, heightPx: Int = 1600, whiteBg: Boolean = true) {
        val cfg = ExportConfig(
            format = ExportFormat.PNG,
            backgroundMode = if (whiteBg) ExportBackgroundMode.WHITE_PAPER else ExportBackgroundMode.DARK_BLUEPRINT
        )
        exportRaster(doc, outFile, "png", cfg, widthPx, heightPx)
    }

    fun exportPng(doc: CadDocument, outFile: File, config: ExportConfig) {
        exportRaster(doc, outFile, "png", config, config.effectiveRasterWidthPx(), config.effectiveRasterHeightPx())
    }

    private fun exportRaster(
        doc: CadDocument,
        outFile: File,
        imageFormat: String,
        config: ExportConfig,
        widthPx: Int = config.effectiveRasterWidthPx(),
        heightPx: Int = config.effectiveRasterHeightPx()
    ) {
        val plotDoc = if (config.isMonochrome) {
            val ink = if (config.isWhiteBackground) 0xFF101923.toInt() else 0xFFECF2F8.toInt()
            doc.copy(entities = doc.entities.map { it.copyCommon(colorArgb = ink) })
        } else doc
        val img = BufferedImage(widthPx, heightPx, BufferedImage.TYPE_INT_RGB)
        val g2 = img.createGraphics()
        try {
            val plotEntities = CadVectorExporter.resolvePlotEntities(plotDoc, config)
            val bounds = if (plotEntities.isNotEmpty()) {
                GeometryEngine.boundsOfAll(plotEntities, plotDoc.blocks)
            } else {
                GeometryEngine.boundsOfAll(plotDoc.entities, plotDoc.blocks)
            }
            val vp = DesktopViewport(viewWidthPx = widthPx.toDouble(), viewHeightPx = heightPx.toDouble()).zoomToBounds(bounds, 0.88)
            val theme = if (config.isWhiteBackground) CanvasBackgroundTheme.PAPER_WHITE else CanvasBackgroundTheme.CAD_BLACK
            val effectiveDoc = if (config.plottableLayersOnly) plotDoc else plotDoc.copy(layers = plotDoc.layers.map { it.copy(isPlottable = true) })
            renderScene(
                g2 = g2,
                doc = effectiveDoc,
                viewport = vp,
                snapSettings = SnapSettings(gridVisible = config.includeGrid),
                bgTheme = theme,
                cursorWorld = null,
                snapResult = null,
                preview = PreviewGeometry(),
                spatialIndex = null,
                plotPreviewOnly = !config.includeGrid
            )
            if (config.includeTitleBlock) {
                val layout = doc.activeLayout
                val heading = layout.titleBlockTitle.ifBlank { doc.name }
                val dwgNo = layout.titleBlockDrawingNo.ifBlank { "DWG-001" }
                val author = layout.titleBlockAuthor.ifBlank { "Mobile CAD" }
                g2.color = if (config.isWhiteBackground) Color(30, 41, 59) else Color(0, 229, 255)
                g2.stroke = BasicStroke(2f)
                g2.drawRect(24, 24, widthPx - 48, heightPx - 48)
                g2.drawRect(widthPx - 410, heightPx - 86, 386, 62)
                g2.drawLine(widthPx - 410, heightPx - 56, widthPx - 24, heightPx - 56)
                g2.font = Font(Font.MONOSPACED, Font.BOLD, 13)
                g2.drawString("$heading | $dwgNo | ${layout.name}", widthPx - 396, heightPx - 64)
                g2.font = Font(Font.MONOSPACED, Font.PLAIN, 11)
                g2.drawString("$author • ${config.plotScale.label} • ${doc.units.shortLabel} • ${plotEntities.size} objs", widthPx - 396, heightPx - 36)
            }
        } finally {
            g2.dispose()
        }
        ImageIO.write(img, imageFormat, outFile)
    }

    fun exportSvg(doc: CadDocument, outFile: File, widthPx: Int = 1600, heightPx: Int = 1200) {
        outFile.outputStream().use { os ->
            CadVectorExporter.exportToSvg(
                doc,
                os,
                ExportConfig(format = ExportFormat.SVG, backgroundMode = ExportBackgroundMode.WHITE_PAPER)
            )
        }
    }
}
