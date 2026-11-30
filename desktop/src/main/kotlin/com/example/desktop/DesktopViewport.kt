package com.example.desktop

import com.example.cad.geometry.CadViewportTransform
import com.example.cad.geometry.ViewportHistoryEntry
import com.example.cad.geometry.ViewportMatrix
import com.example.cad.model.Bounds2D
import com.example.cad.model.Vec2
import java.awt.geom.AffineTransform
import java.awt.geom.Point2D

data class DesktopViewportSnapshot(val centerWorld: Vec2, val zoom: Double)

data class DesktopViewport(
    val centerWorld: Vec2 = Vec2(0.0, 0.0),
    val zoom: Double = CadViewportTransform.DEFAULT_ZOOM,
    val viewWidthPx: Double = 1000.0,
    val viewHeightPx: Double = 700.0,
    val history: List<DesktopViewportSnapshot> = emptyList()
) {
    fun toTransform(): CadViewportTransform = CadViewportTransform(
        centerWorld = centerWorld,
        zoom = zoom,
        viewWidthPx = viewWidthPx.toFloat(),
        viewHeightPx = viewHeightPx.toFloat(),
        history = history.map { ViewportHistoryEntry(it.centerWorld, it.zoom) }
    )

    fun forwardMatrix(): ViewportMatrix = toTransform().forwardMatrix()

    fun toAwtAffineTransform(): AffineTransform {
        val m = forwardMatrix()
        return AffineTransform(m.scaleX, 0.0, 0.0, m.scaleY, m.translateX, m.translateY)
    }

    fun screenToWorld(sx: Double, sy: Double): Vec2 =
        toTransform().screenToWorld(sx, sy)

    fun worldToScreen(world: Vec2): Point2D.Double {
        val s = toTransform().worldToScreen(world)
        return Point2D.Double(s.x, s.y)
    }

    fun visibleWorldBounds(): Bounds2D =
        toTransform().visibleWorldBounds()

    fun panByScreenDelta(dx: Double, dy: Double): DesktopViewport =
        fromTransform(toTransform().panByScreenDelta(dx, dy))

    fun zoomAtScreenPoint(factor: Double, px: Double, py: Double, pushHistory: Boolean = false): DesktopViewport =
        fromTransform(toTransform().zoomAtScreenPoint(factor, px, py, pushHistory))

    fun applyPinchAndPan(
        panDeltaX: Double,
        panDeltaY: Double,
        zoomFactor: Double,
        centroidX: Double,
        centroidY: Double,
        zoomSensitivity: Double = 1.0,
        panSensitivity: Double = 1.0
    ): DesktopViewport = fromTransform(
        toTransform().applyPinchAndPan(
            panDeltaXPx = panDeltaX,
            panDeltaYPx = panDeltaY,
            zoomFactor = zoomFactor,
            centroidX = centroidX,
            centroidY = centroidY,
            zoomSensitivity = zoomSensitivity,
            panSensitivity = panSensitivity
        )
    )

    fun zoomToBounds(bounds: Bounds2D, paddingRatio: Double = 0.84): DesktopViewport =
        fromTransform(toTransform().zoomToBounds(bounds, paddingRatio))

    fun zoomPrevious(): DesktopViewport =
        fromTransform(toTransform().zoomPrevious())

    fun interpolateTo(target: DesktopViewport, fraction: Double): DesktopViewport =
        fromTransform(toTransform().interpolateTo(target.toTransform(), fraction))

    fun zoomPercentage(): Int = toTransform().zoomPercentage()

    companion object {
        fun fromTransform(transform: CadViewportTransform): DesktopViewport = DesktopViewport(
            centerWorld = transform.centerWorld,
            zoom = transform.zoom,
            viewWidthPx = transform.viewWidthPx.toDouble(),
            viewHeightPx = transform.viewHeightPx.toDouble(),
            history = transform.history.map { DesktopViewportSnapshot(it.centerWorld, it.zoom) }
        )
    }
}
