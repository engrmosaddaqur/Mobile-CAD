package com.example.desktop

import com.example.cad.model.Bounds2D
import com.example.cad.model.Vec2
import java.awt.geom.Point2D
import kotlin.math.max
import kotlin.math.min

data class DesktopViewportSnapshot(val centerWorld: Vec2, val zoom: Double)

data class DesktopViewport(
    val centerWorld: Vec2 = Vec2(0.0, 0.0),
    val zoom: Double = 6.0,
    val viewWidthPx: Double = 1000.0,
    val viewHeightPx: Double = 700.0,
    val history: List<DesktopViewportSnapshot> = emptyList()
) {
    fun screenToWorld(sx: Double, sy: Double): Vec2 {
        val wx = centerWorld.x + (sx - viewWidthPx * 0.5) / zoom
        val wy = centerWorld.y - (sy - viewHeightPx * 0.5) / zoom
        return Vec2(wx, wy)
    }

    fun worldToScreen(world: Vec2): Point2D.Double {
        val sx = viewWidthPx * 0.5 + (world.x - centerWorld.x) * zoom
        val sy = viewHeightPx * 0.5 - (world.y - centerWorld.y) * zoom
        return Point2D.Double(sx, sy)
    }

    fun visibleWorldBounds(): Bounds2D {
        val halfW = (viewWidthPx * 0.5) / zoom
        val halfH = (viewHeightPx * 0.5) / zoom
        return Bounds2D(
            minX = centerWorld.x - halfW,
            minY = centerWorld.y - halfH,
            maxX = centerWorld.x + halfW,
            maxY = centerWorld.y + halfH
        )
    }

    fun panByScreenDelta(dx: Double, dy: Double): DesktopViewport {
        return copy(centerWorld = Vec2(centerWorld.x - dx / zoom, centerWorld.y + dy / zoom))
    }

    fun zoomAtScreenPoint(factor: Double, px: Double, py: Double, pushHistory: Boolean = false): DesktopViewport {
        val newZoom = (zoom * factor).coerceIn(0.02, 4000.0)
        val before = screenToWorld(px, py)
        val newCenterX = before.x - (px - viewWidthPx * 0.5) / newZoom
        val newCenterY = before.y + (py - viewHeightPx * 0.5) / newZoom
        val nextHistory = if (pushHistory) (history + DesktopViewportSnapshot(centerWorld, zoom)).takeLast(20) else history
        return copy(centerWorld = Vec2(newCenterX, newCenterY), zoom = newZoom, history = nextHistory)
    }

    fun zoomToBounds(bounds: Bounds2D, paddingRatio: Double = 0.84): DesktopViewport {
        val nextHistory = (history + DesktopViewportSnapshot(centerWorld, zoom)).takeLast(20)
        val bw = max(1.0, bounds.width)
        val bh = max(1.0, bounds.height)
        val zX = (viewWidthPx * paddingRatio) / bw
        val zY = (viewHeightPx * paddingRatio) / bh
        val targetZoom = min(zX, zY).coerceIn(0.05, 800.0)
        return copy(centerWorld = bounds.center, zoom = targetZoom, history = nextHistory)
    }

    fun zoomPrevious(): DesktopViewport {
        val last = history.lastOrNull() ?: return this
        return copy(centerWorld = last.centerWorld, zoom = last.zoom, history = history.dropLast(1))
    }
}
