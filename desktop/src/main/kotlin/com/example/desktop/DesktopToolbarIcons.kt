package com.example.desktop

import com.example.cad.engine.DrawTool
import com.example.cad.engine.ModifyTool
import com.example.cad.model.DimensionType
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.Arc2D
import java.awt.geom.Ellipse2D
import java.awt.geom.Line2D
import java.awt.geom.Path2D
import java.awt.geom.Rectangle2D
import java.awt.image.BufferedImage
import javax.swing.ImageIcon

/**
 * Crisp geometric Java2D vector icon factory for CAD MASTER Classic desktop toolbars.
 */
object DesktopToolbarIcons {

    private val strokePrimary = Color(0xE2E8F0)
    private val accentCyan = Color(0x22D3EE)
    private val accentAmber = Color(0xFBBF24)
    private val accentGreen = Color(0x34D399)
    private val accentCoral = Color(0xFB7185)
    private val accentBlue = Color(0x60A5FA)

    fun drawToolIcon(tool: DrawTool, size: Int = 18): ImageIcon = renderIcon(size) { g, s ->
        val p = 2.5f
        val m = s / 2f
        val end = s - p
        when (tool) {
            DrawTool.LINE -> {
                g.color = strokePrimary
                g.draw(Line2D.Float(p, end, end, p))
                dot(g, p, end, accentCyan)
                dot(g, end, p, accentCyan)
            }
            DrawTool.POLYLINE -> {
                g.color = strokePrimary
                val path = Path2D.Float().apply {
                    moveTo(p, end - 2f); lineTo(m - 1f, p + 2f); lineTo(m + 2f, end - 4f); lineTo(end, p)
                }
                g.draw(path)
                dot(g, m - 1f, p + 2f, accentCyan)
            }
            DrawTool.TRIANGLE -> {
                g.color = strokePrimary
                val path = Path2D.Float().apply {
                    moveTo(m, p); lineTo(end, end); lineTo(p, end); closePath()
                }
                g.draw(path)
            }
            DrawTool.RECTANGLE -> {
                g.color = strokePrimary
                g.draw(Rectangle2D.Float(p, p + 2f, s - 2 * p, s - 2 * p - 4f))
                dot(g, p, p + 2f, accentCyan)
            }
            DrawTool.POLYGON -> {
                g.color = strokePrimary
                val path = Path2D.Float()
                val r = s * 0.37f
                for (i in 0 until 6) {
                    val a = Math.toRadians(i * 60.0 - 30.0)
                    val x = m + (r * kotlin.math.cos(a)).toFloat()
                    val y = m + (r * kotlin.math.sin(a)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.closePath()
                g.draw(path)
            }
            DrawTool.CIRCLE -> {
                g.color = strokePrimary
                g.draw(Ellipse2D.Float(p + 1f, p + 1f, s - 2 * p - 2f, s - 2 * p - 2f))
                dot(g, m, m, accentCyan)
            }
            DrawTool.ARC -> {
                g.color = strokePrimary
                g.draw(Arc2D.Float(p, p + 2f, s - 2 * p, s - 2 * p, 15f, 165f, Arc2D.OPEN))
                dot(g, p + 1f, m + 2f, accentCyan)
                dot(g, end - 1f, m - 1f, accentCyan)
            }
            DrawTool.ELLIPSE -> {
                g.color = strokePrimary
                g.draw(Ellipse2D.Float(p, p + 3.5f, s - 2 * p, s - 2 * p - 7f))
                dot(g, m, m, accentCyan)
            }
            DrawTool.SPLINE -> {
                g.color = accentCyan
                val path = Path2D.Float().apply {
                    moveTo(p, end)
                    curveTo(p + 2f, p, end - 2f, end, end, p)
                }
                g.draw(path)
            }
            DrawTool.XLINE -> {
                g.color = accentAmber
                g.draw(Line2D.Float(1.5f, end - 1f, s - 1.5f, p + 1f))
                g.color = strokePrimary
                dot(g, m, m, accentCyan)
            }
            DrawTool.RAY -> {
                g.color = strokePrimary
                g.draw(Line2D.Float(p + 1f, end - 1f, end, p + 1f))
                arrowHead(g, end, p + 1f, end - 5f, p + 6f, accentCyan)
                dot(g, p + 1f, end - 1f, accentAmber)
            }
            DrawTool.MULTILINE -> {
                g.color = strokePrimary
                g.draw(Line2D.Float(p, end - 3f, end - 2f, p))
                g.color = accentCyan
                g.draw(Line2D.Float(p + 3f, end, end, p + 3f))
            }
            DrawTool.POINT -> {
                g.color = accentAmber
                g.draw(Line2D.Float(m - 3f, m - 3f, m + 3f, m + 3f))
                g.draw(Line2D.Float(m - 3f, m + 3f, m + 3f, m - 3f))
                dot(g, m, m, accentCyan)
            }
            DrawTool.HATCH -> {
                g.color = strokePrimary
                g.draw(Rectangle2D.Float(p, p + 1f, s - 2 * p, s - 2 * p - 2f))
                g.color = accentGreen
                g.draw(Line2D.Float(p + 1f, m, m, p + 1f))
                g.draw(Line2D.Float(p + 1f, end - 1f, end - 1f, p + 1f))
                g.draw(Line2D.Float(m, end - 1f, end - 1f, m))
            }
            DrawTool.BOUNDARY -> {
                g.color = accentCyan
                g.draw(Rectangle2D.Float(p + 1f, p + 1f, s - 2 * p - 2f, s - 2 * p - 2f))
                dot(g, m, m, accentAmber)
            }
            DrawTool.TEXT -> {
                g.color = strokePrimary
                g.draw(Line2D.Float(p + 1f, p + 2f, end - 1f, p + 2f))
                g.draw(Line2D.Float(m, p + 2f, m, end - 1f))
            }
            DrawTool.MTEXT -> {
                g.color = accentCyan
                g.draw(Line2D.Float(p + 1f, p + 2f, m + 2f, p + 2f))
                g.draw(Line2D.Float(p + 4.5f, p + 2f, p + 4.5f, end - 2f))
                g.color = strokePrimary
                g.draw(Line2D.Float(m + 1f, m, end, m))
                g.draw(Line2D.Float(m + 1f, end - 2f, end, end - 2f))
            }
            DrawTool.BLOCK -> {
                g.color = accentAmber
                g.draw(Rectangle2D.Float(p + 1f, p + 1f, s * 0.45f, s * 0.45f))
                g.color = strokePrimary
                g.draw(Ellipse2D.Float(m - 1f, m - 1f, s * 0.4f, s * 0.4f))
            }
            DrawTool.INSERT -> {
                g.color = accentAmber
                g.draw(Rectangle2D.Float(p + 1f, p + 3f, s - 2 * p - 2f, s - 2 * p - 4f))
                g.color = accentGreen
                g.draw(Line2D.Float(m, 1.5f, m, m + 1f))
                dot(g, m, m + 1f, accentCyan)
            }
        }
    }

    fun modifyToolIcon(tool: ModifyTool, size: Int = 18): ImageIcon = renderIcon(size) { g, s ->
        val p = 2.5f
        val m = s / 2f
        val end = s - p
        when (tool) {
            ModifyTool.MOVE -> {
                g.color = accentCyan
                g.draw(Line2D.Float(m, p, m, end))
                g.draw(Line2D.Float(p, m, end, m))
                dot(g, m, p, accentAmber); dot(g, m, end, accentAmber)
                dot(g, p, m, accentAmber); dot(g, end, m, accentAmber)
            }
            ModifyTool.COPY -> {
                g.color = strokePrimary
                g.draw(Ellipse2D.Float(p, p, s * 0.44f, s * 0.44f))
                g.color = accentCyan
                g.draw(Ellipse2D.Float(m - 1f, m - 1f, s * 0.44f, s * 0.44f))
            }
            ModifyTool.ROTATE -> {
                g.color = accentCyan
                g.draw(Arc2D.Float(p + 1f, p + 1f, s - 2 * p - 2f, s - 2 * p - 2f, 35f, 250f, Arc2D.OPEN))
                dot(g, end - 2f, m - 2f, accentAmber)
            }
            ModifyTool.SCALE -> {
                g.color = strokePrimary
                g.draw(Rectangle2D.Float(p, m - 1f, s * 0.38f, s * 0.38f))
                g.color = accentCyan
                g.draw(Rectangle2D.Float(p, p, s - 2 * p, s - 2 * p))
            }
            ModifyTool.MIRROR -> {
                g.color = strokePrimary
                g.draw(Line2D.Float(p, m, m - 2f, p + 2f))
                g.draw(Line2D.Float(p, m, m - 2f, end - 2f))
                g.color = accentAmber
                g.draw(Line2D.Float(m, p, m, end))
                g.color = accentCyan
                g.draw(Line2D.Float(end, m, m + 2f, p + 2f))
                g.draw(Line2D.Float(end, m, m + 2f, end - 2f))
            }
            ModifyTool.OFFSET -> {
                g.color = strokePrimary
                g.draw(Arc2D.Float(p, p + 2f, s - 2 * p, s - 2 * p, 15f, 150f, Arc2D.OPEN))
                g.color = accentCyan
                g.draw(Arc2D.Float(p + 3f, p + 5f, s - 2 * p - 6f, s - 2 * p - 6f, 15f, 150f, Arc2D.OPEN))
            }
            ModifyTool.TRIM -> {
                g.color = strokePrimary
                g.draw(Line2D.Float(m, p, m, end))
                g.color = accentCoral
                g.draw(Line2D.Float(p, m, m - 1.5f, m))
                g.color = accentCyan
                g.draw(Line2D.Float(m + 2f, m, end, m))
            }
            ModifyTool.EXTEND -> {
                g.color = strokePrimary
                g.draw(Line2D.Float(end - 2f, p, end - 2f, end))
                g.color = accentGreen
                g.draw(Line2D.Float(p, m, end - 2f, m))
            }
            ModifyTool.FILLET -> {
                g.color = strokePrimary
                g.draw(Line2D.Float(p, end, p, m))
                g.draw(Line2D.Float(m, p, end, p))
                g.color = accentCyan
                g.draw(Arc2D.Float(p, p, (m - p) * 2f, (m - p) * 2f, 90f, 90f, Arc2D.OPEN))
            }
            ModifyTool.CHAMFER -> {
                g.color = strokePrimary
                g.draw(Line2D.Float(p, end, p, m))
                g.draw(Line2D.Float(m, p, end, p))
                g.color = accentAmber
                g.draw(Line2D.Float(p, m, m, p))
            }
            ModifyTool.STRETCH -> {
                g.color = accentCyan
                g.draw(Rectangle2D.Float(p, p + 2f, m - p + 1f, s - 2 * p - 4f))
                g.color = accentGreen
                g.draw(Line2D.Float(m, m, end, m))
            }
            ModifyTool.BREAK -> {
                g.color = strokePrimary
                g.draw(Line2D.Float(p, end, m - 2.5f, m + 2.5f))
                g.draw(Line2D.Float(m + 2.5f, m - 2.5f, end, p))
                dot(g, m, m, accentCoral)
            }
            ModifyTool.JOIN -> {
                g.color = accentGreen
                g.draw(Line2D.Float(p, end, end, p))
                dot(g, m, m, accentAmber)
            }
            ModifyTool.EXPLODE -> {
                g.color = accentAmber
                g.draw(Line2D.Float(p, p + 1f, m - 1f, p + 1f))
                g.draw(Line2D.Float(end, p + 1f, end, m - 1f))
                g.draw(Line2D.Float(p, end - 1f, p, m + 1f))
                g.draw(Line2D.Float(m + 1f, end - 1f, end, end - 1f))
            }
            ModifyTool.ARRAY -> {
                g.color = strokePrimary
                for (r in 0..1) for (c in 0..1) {
                    val x = p + c * 6.5f
                    val y = p + r * 6.5f
                    g.draw(Rectangle2D.Float(x, y, 4.5f, 4.5f))
                }
            }
            ModifyTool.ALIGN -> {
                g.color = strokePrimary
                g.draw(Line2D.Float(p, end - 1f, m - 1f, p + 1f))
                g.color = accentCyan
                g.draw(Line2D.Float(m + 1f, end - 1f, end, p + 1f))
                g.color = accentAmber
                g.draw(Line2D.Float(p + 2f, m, end - 2f, m))
            }
            ModifyTool.LENGTHEN -> {
                g.color = strokePrimary
                g.draw(Line2D.Float(p, m, m + 1f, m))
                g.color = accentGreen
                g.draw(Line2D.Float(m + 1f, m, end, m))
                arrowHead(g, end, m, end - 4f, m, accentGreen)
            }
            ModifyTool.ERASE, ModifyTool.DELETE -> {
                g.color = accentCoral
                g.draw(Line2D.Float(p + 1f, p + 1f, end - 1f, end - 1f))
                g.draw(Line2D.Float(p + 1f, end - 1f, end - 1f, p + 1f))
            }
            ModifyTool.UNDO -> {
                g.color = accentBlue
                g.draw(Arc2D.Float(p + 1f, p + 2f, s - 2 * p - 2f, s - 2 * p - 2f, 20f, 180f, Arc2D.OPEN))
                dot(g, p + 2f, m, accentCyan)
            }
            ModifyTool.REDO -> {
                g.color = accentBlue
                g.draw(Arc2D.Float(p + 1f, p + 2f, s - 2 * p - 2f, s - 2 * p - 2f, -20f, 180f, Arc2D.OPEN))
                dot(g, end - 2f, m, accentCyan)
            }
        }
    }

    fun dimensionToolIcon(type: DimensionType?, size: Int = 18): ImageIcon = renderIcon(size) { g, s ->
        val p = 2.5f
        val m = s / 2f
        val end = s - p
        when (type) {
            null -> {
                // Dim Style / Smart Dim
                g.color = accentGreen
                g.draw(Line2D.Float(p, m, end, m))
                g.draw(Line2D.Float(p, p + 2f, p, end - 2f))
                g.draw(Line2D.Float(end, p + 2f, end, end - 2f))
                dot(g, m, p + 2f, accentAmber)
            }
            DimensionType.LINEAR -> {
                g.color = strokePrimary
                g.draw(Line2D.Float(p + 1f, end, p + 1f, p + 2f))
                g.draw(Line2D.Float(end - 1f, end, end - 1f, p + 2f))
                g.color = accentGreen
                g.draw(Line2D.Float(p + 1f, p + 4f, end - 1f, p + 4f))
            }
            DimensionType.ALIGNED -> {
                g.color = accentGreen
                g.draw(Line2D.Float(p, end - 2f, end - 2f, p))
                g.color = strokePrimary
                dot(g, p, end - 2f, accentAmber)
                dot(g, end - 2f, p, accentAmber)
            }
            DimensionType.ANGULAR -> {
                g.color = strokePrimary
                g.draw(Line2D.Float(p, end, end, end))
                g.draw(Line2D.Float(p, end, end - 2f, p))
                g.color = accentGreen
                g.draw(Arc2D.Float(p - 2f, p + 4f, s * 0.8f, s * 0.8f, 5f, 45f, Arc2D.OPEN))
            }
            DimensionType.RADIUS -> {
                g.color = strokePrimary
                g.draw(Arc2D.Float(p, p, s - 2 * p, s - 2 * p, 0f, 130f, Arc2D.OPEN))
                g.color = accentGreen
                g.draw(Line2D.Float(m, m, end - 2f, p + 3f))
                dot(g, m, m, accentAmber)
            }
            DimensionType.DIAMETER -> {
                g.color = strokePrimary
                g.draw(Ellipse2D.Float(p + 1f, p + 1f, s - 2 * p - 2f, s - 2 * p - 2f))
                g.color = accentGreen
                g.draw(Line2D.Float(p + 2f, end - 2f, end - 2f, p + 2f))
            }
            DimensionType.ARC_LENGTH -> {
                g.color = strokePrimary
                g.draw(Arc2D.Float(p + 1f, p + 4f, s - 2 * p - 2f, s - 2 * p - 2f, 20f, 140f, Arc2D.OPEN))
                g.color = accentGreen
                g.draw(Arc2D.Float(p - 1f, p + 1f, s - 2 * p + 2f, s - 2 * p + 2f, 20f, 140f, Arc2D.OPEN))
            }
            DimensionType.CONTINUE -> {
                g.color = accentGreen
                g.draw(Line2D.Float(p, m, end, m))
                g.color = strokePrimary
                g.draw(Line2D.Float(p, p + 2f, p, end - 2f))
                g.draw(Line2D.Float(m, p + 2f, m, end - 2f))
                g.draw(Line2D.Float(end, p + 2f, end, end - 2f))
            }
            DimensionType.BASELINE -> {
                g.color = strokePrimary
                g.draw(Line2D.Float(p + 1f, p + 1f, p + 1f, end - 1f))
                g.color = accentGreen
                g.draw(Line2D.Float(p + 1f, p + 4f, m + 2f, p + 4f))
                g.draw(Line2D.Float(p + 1f, end - 4f, end, end - 4f))
            }
            DimensionType.ORDINATE -> {
                g.color = accentGreen
                g.draw(Line2D.Float(p + 2f, end, p + 2f, p + 2f))
                g.draw(Line2D.Float(p + 2f, p + 2f, end, p + 2f))
                dot(g, p + 2f, end, accentAmber)
            }
            DimensionType.LEADER, DimensionType.MULTILEADER -> {
                g.color = accentGreen
                g.draw(Line2D.Float(p, end - 1f, m, p + 3f))
                g.draw(Line2D.Float(m, p + 3f, end, p + 3f))
                dot(g, p, end - 1f, accentAmber)
            }
        }
    }

    fun standardActionIcon(actionId: String, size: Int = 18): ImageIcon = renderIcon(size) { g, s ->
        val p = 2.5f
        val m = s / 2f
        val end = s - p
        when (actionId) {
            "NEW" -> {
                g.color = strokePrimary
                g.draw(Rectangle2D.Float(p + 1f, p, s - 2 * p - 3f, s - 2 * p))
                g.color = accentAmber
                dot(g, end - 2f, p + 2f, accentAmber)
            }
            "OPEN" -> {
                g.color = accentAmber
                g.draw(Rectangle2D.Float(p, p + 3f, s - 2 * p, s - 2 * p - 4f))
                g.draw(Line2D.Float(p, p + 3f, m, p + 3f))
            }
            "SAVE", "SAVEAS" -> {
                g.color = accentBlue
                g.draw(Rectangle2D.Float(p, p, s - 2 * p, s - 2 * p))
                g.color = strokePrimary
                g.draw(Rectangle2D.Float(p + 3f, p, s - 2 * p - 6f, s * 0.35f))
                if (actionId == "SAVEAS") dot(g, end - 1f, end - 1f, accentAmber)
            }
            "EXPORT" -> {
                g.color = accentGreen
                g.draw(Rectangle2D.Float(p, m - 1f, s - 2 * p, m - p + 1f))
                g.draw(Line2D.Float(m, p, m, m + 2f))
                dot(g, m, m + 2f, accentCyan)
            }
            "PRINT" -> {
                g.color = strokePrimary
                g.draw(Rectangle2D.Float(p, m - 2f, s - 2 * p, 6f))
                g.color = accentCyan
                g.draw(Rectangle2D.Float(p + 3f, p, s - 2 * p - 6f, 5f))
            }
            "CUT" -> {
                g.color = accentCoral
                g.draw(Ellipse2D.Float(p, end - 6f, 4.5f, 4.5f))
                g.draw(Ellipse2D.Float(m, end - 6f, 4.5f, 4.5f))
                g.draw(Line2D.Float(p + 4f, end - 5f, end - 2f, p))
                g.draw(Line2D.Float(m + 1f, end - 5f, p + 2f, p))
            }
            "COPYCLIP" -> {
                g.color = strokePrimary
                g.draw(Rectangle2D.Float(p, p + 2f, s * 0.48f, s * 0.56f))
                g.color = accentCyan
                g.draw(Rectangle2D.Float(m - 1f, p, s * 0.48f, s * 0.56f))
            }
            "PASTECLIP" -> {
                g.color = accentAmber
                g.draw(Rectangle2D.Float(p + 1f, p + 2f, s - 2 * p - 2f, s - 2 * p - 2f))
                g.color = strokePrimary
                g.draw(Line2D.Float(m - 2f, p + 1f, m + 2f, p + 1f))
            }
            "SELECT" -> {
                g.color = accentCyan
                val path = Path2D.Float().apply {
                    moveTo(p + 2f, p); lineTo(end - 2f, m + 1f); lineTo(m, m + 1f); lineTo(m - 2f, end); closePath()
                }
                g.draw(path)
            }
            "PAN" -> {
                g.color = strokePrimary
                g.draw(Line2D.Float(m, p, m, end))
                g.draw(Line2D.Float(p, m, end, m))
                dot(g, m, m, accentCyan)
            }
            "ZOOM_IN" -> {
                g.color = accentCyan
                g.draw(Ellipse2D.Float(p, p, s * 0.56f, s * 0.56f))
                g.draw(Line2D.Float(m + 2f, m + 2f, end, end))
                g.color = accentGreen
                g.draw(Line2D.Float(p + 3.5f, p + 5f, p + 6.5f, p + 5f))
                g.draw(Line2D.Float(p + 5f, p + 3.5f, p + 5f, p + 6.5f))
            }
            "ZOOM_OUT" -> {
                g.color = accentCyan
                g.draw(Ellipse2D.Float(p, p, s * 0.56f, s * 0.56f))
                g.draw(Line2D.Float(m + 2f, m + 2f, end, end))
                g.color = accentAmber
                g.draw(Line2D.Float(p + 3.5f, p + 5f, p + 6.5f, p + 5f))
            }
            "ZOOM_EXTENTS" -> {
                g.color = accentCyan
                g.draw(Rectangle2D.Float(p, p, s - 2 * p, s - 2 * p))
                g.color = accentAmber
                g.draw(Line2D.Float(p + 2f, p + 2f, end - 2f, end - 2f))
                g.draw(Line2D.Float(p + 2f, end - 2f, end - 2f, p + 2f))
            }
            "ZOOM_WINDOW" -> {
                g.color = accentCyan
                g.draw(Rectangle2D.Float(p, p, s - 4f, s - 4f))
                dot(g, end - 1f, end - 1f, accentAmber)
            }
            else -> {
                g.color = accentCyan
                g.draw(Rectangle2D.Float(p + 2f, p + 2f, s - 2 * p - 4f, s - 2 * p - 4f))
            }
        }
    }

    private inline fun renderIcon(size: Int, draw: (Graphics2D, Int) -> Unit): ImageIcon {
        val img = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
        g.stroke = BasicStroke(1.45f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        draw(g, size)
        g.dispose()
        return ImageIcon(img)
    }

    private fun dot(g: Graphics2D, x: Float, y: Float, c: Color) {
        val prev = g.color
        g.color = c
        g.fill(Ellipse2D.Float(x - 1.5f, y - 1.5f, 3f, 3f))
        g.color = prev
    }

    private fun arrowHead(g: Graphics2D, tipX: Float, tipY: Float, tailX: Float, tailY: Float, c: Color) {
        val prev = g.color
        g.color = c
        g.fill(Ellipse2D.Float(tipX - 1.5f, tipY - 1.5f, 3f, 3f))
        g.draw(Line2D.Float(tipX, tipY, tailX, tailY))
        g.color = prev
    }
}
