package com.example.cad.geometry

import com.example.cad.model.Bounds2D
import com.example.cad.model.Vec2
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Immutable 2D affine viewport transformation matrix (World CAD Y-up <-> Screen Y-down).
 * Row-major 2x3 form:
 *   sx = scaleX * wx + translateX
 *   sy = scaleY * wy + translateY   (scaleY is negative because screen Y increases downward)
 */
data class ViewportMatrix(
    val scaleX: Double,
    val scaleY: Double,
    val translateX: Double,
    val translateY: Double
) {
    fun mapPoint(world: Vec2): Vec2 = Vec2(
        x = scaleX * world.x + translateX,
        y = scaleY * world.y + translateY
    )

    fun inverseMapPoint(screenX: Double, screenY: Double): Vec2 = Vec2(
        x = (screenX - translateX) / scaleX,
        y = (screenY - translateY) / scaleY
    )

    fun toFlatArray(): DoubleArray = doubleArrayOf(
        scaleX, 0.0, translateX,
        0.0, scaleY, translateY
    )
}

data class ViewportHistoryEntry(
    val centerWorld: Vec2,
    val zoom: Double
)

/**
 * Pure-Kotlin viewport camera & transformation engine shared across Android and Desktop.
 * Supports world<->screen coordinate transforms, smooth pinch-to-zoom around an arbitrary
 * screen pivot, two-finger pan, zoom-to-bounds, history stack, and logarithmic interpolation.
 */
data class CadViewportTransform(
    val centerWorld: Vec2 = Vec2.ZERO,
    val zoom: Double = DEFAULT_ZOOM, // pixels per world unit
    val viewWidthPx: Float = 1080f,
    val viewHeightPx: Float = 1400f,
    val history: List<ViewportHistoryEntry> = emptyList()
) {
    val safeWidthPx: Double get() = viewWidthPx.toDouble().coerceAtLeast(1.0)
    val safeHeightPx: Double get() = viewHeightPx.toDouble().coerceAtLeast(1.0)
    val safeZoom: Double get() = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)

    fun forwardMatrix(): ViewportMatrix {
        val z = safeZoom
        val tx = safeWidthPx * 0.5 - centerWorld.x * z
        val ty = safeHeightPx * 0.5 + centerWorld.y * z
        return ViewportMatrix(scaleX = z, scaleY = -z, translateX = tx, translateY = ty)
    }

    fun screenToWorld(screenX: Double, screenY: Double): Vec2 {
        val z = safeZoom
        val wx = centerWorld.x + (screenX - safeWidthPx * 0.5) / z
        val wy = centerWorld.y - (screenY - safeHeightPx * 0.5) / z
        return Vec2(wx, wy)
    }

    fun screenToWorld(screen: Vec2): Vec2 = screenToWorld(screen.x, screen.y)

    fun worldToScreen(world: Vec2): Vec2 {
        val z = safeZoom
        val sx = safeWidthPx * 0.5 + (world.x - centerWorld.x) * z
        val sy = safeHeightPx * 0.5 - (world.y - centerWorld.y) * z
        return Vec2(sx, sy)
    }

    fun visibleWorldBounds(): Bounds2D {
        val z = safeZoom
        val halfW = (safeWidthPx * 0.5) / z
        val halfH = (safeHeightPx * 0.5) / z
        return Bounds2D(
            minX = centerWorld.x - halfW,
            minY = centerWorld.y - halfH,
            maxX = centerWorld.x + halfW,
            maxY = centerWorld.y + halfH
        )
    }

    fun screenRectToWorldBounds(leftPx: Double, topPx: Double, rightPx: Double, bottomPx: Double): Bounds2D {
        val a = screenToWorld(leftPx, topPx)
        val b = screenToWorld(rightPx, bottomPx)
        return Bounds2D.fromPoints(listOf(a, b))
    }

    fun panByScreenDelta(deltaXPx: Double, deltaYPx: Double): CadViewportTransform {
        if (deltaXPx == 0.0 && deltaYPx == 0.0) return this
        val z = safeZoom
        val dxWorld = -deltaXPx / z
        val dyWorld = deltaYPx / z
        return copy(centerWorld = Vec2(centerWorld.x + dxWorld, centerWorld.y + dyWorld))
    }

    fun zoomAtScreenPoint(
        factor: Double,
        pivotScreenX: Double,
        pivotScreenY: Double,
        pushHistory: Boolean = false
    ): CadViewportTransform {
        if (!factor.isFinite() || factor <= 0.0) return this
        val newZoom = (safeZoom * factor).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val worldBefore = screenToWorld(pivotScreenX, pivotScreenY)
        val newCenterX = worldBefore.x - (pivotScreenX - safeWidthPx * 0.5) / newZoom
        val newCenterY = worldBefore.y + (pivotScreenY - safeHeightPx * 0.5) / newZoom
        val nextHistory = if (pushHistory) {
            (history + ViewportHistoryEntry(centerWorld, safeZoom)).takeLast(MAX_HISTORY)
        } else {
            history
        }
        return copy(centerWorld = Vec2(newCenterX, newCenterY), zoom = newZoom, history = nextHistory)
    }

    /**
     * Unified, smooth multi-touch transformation for pinch-to-zoom + two-finger pan.
     * Zoom sensitivity is applied exponentially (factor^sensitivity) so pinch-in and pinch-out
     * remain mathematically symmetric and keep the world point under the gesture centroid anchored.
     */
    fun applyPinchAndPan(
        panDeltaXPx: Double,
        panDeltaYPx: Double,
        zoomFactor: Double,
        centroidX: Double,
        centroidY: Double,
        zoomSensitivity: Double = 1.0,
        panSensitivity: Double = 1.0
    ): CadViewportTransform {
        var next = this
        if (zoomFactor.isFinite() && zoomFactor > 0.0 && kotlin.math.abs(zoomFactor - 1.0) > 1e-4) {
            val clampedSens = zoomSensitivity.coerceIn(0.25, 3.0)
            val effectiveZoom = zoomFactor.coerceIn(0.25, 4.0).pow(clampedSens)
            next = next.zoomAtScreenPoint(effectiveZoom, centroidX, centroidY, pushHistory = false)
        }
        if (panDeltaXPx.isFinite() && panDeltaYPx.isFinite() && (panDeltaXPx != 0.0 || panDeltaYPx != 0.0)) {
            val clampedPanSens = panSensitivity.coerceIn(0.25, 3.0)
            next = next.panByScreenDelta(panDeltaXPx * clampedPanSens, panDeltaYPx * clampedPanSens)
        }
        return next
    }

    fun zoomStepAtCenter(factor: Double, pushHistory: Boolean = true): CadViewportTransform =
        zoomAtScreenPoint(factor, safeWidthPx * 0.5, safeHeightPx * 0.5, pushHistory = pushHistory)

    fun zoomToBounds(bounds: Bounds2D, paddingRatio: Double = 0.82): CadViewportTransform {
        val nextHistory = (history + ViewportHistoryEntry(centerWorld, safeZoom)).takeLast(MAX_HISTORY)
        val bw = max(1.0, bounds.width)
        val bh = max(1.0, bounds.height)
        val zX = (safeWidthPx * paddingRatio) / bw
        val zY = (safeHeightPx * paddingRatio) / bh
        val targetZoom = min(zX, zY).coerceIn(0.05, 800.0)
        return copy(
            centerWorld = bounds.center,
            zoom = targetZoom,
            history = nextHistory
        )
    }

    fun zoomPrevious(): CadViewportTransform {
        if (history.isEmpty()) return this
        val last = history.last()
        return copy(
            centerWorld = last.centerWorld,
            zoom = last.zoom,
            history = history.dropLast(1)
        )
    }

    /**
     * Smoothly interpolates between this transform and [target] using logarithmic zoom
     * interpolation so visual magnification speed feels constant across frames.
     */
    fun interpolateTo(target: CadViewportTransform, fraction: Double): CadViewportTransform {
        val t = fraction.coerceIn(0.0, 1.0)
        if (t <= 0.0) return this
        if (t >= 1.0) return target
        val z0 = safeZoom
        val z1 = target.safeZoom
        val interpZoom = exp(ln(z0) + (ln(z1) - ln(z0)) * t).coerceIn(MIN_ZOOM, MAX_ZOOM)

        // Blend inverse-zoom weighted center for straight-line apparent motion during zoom transitions
        val invZ0 = 1.0 / z0
        val invZ1 = 1.0 / z1
        val invZt = 1.0 / interpZoom
        val weight = if (kotlin.math.abs(invZ1 - invZ0) > 1e-6) {
            ((invZt - invZ0) / (invZ1 - invZ0)).coerceIn(0.0, 1.0)
        } else {
            t
        }
        val cx = centerWorld.x + (target.centerWorld.x - centerWorld.x) * weight
        val cy = centerWorld.y + (target.centerWorld.y - centerWorld.y) * weight
        return target.copy(
            centerWorld = Vec2(cx, cy),
            zoom = interpZoom
        )
    }

    fun zoomPercentage(): Int = ((safeZoom * 100.0) / DEFAULT_ZOOM).toInt().coerceAtLeast(1)

    companion object {
        const val DEFAULT_ZOOM = 6.0
        const val MIN_ZOOM = 0.02
        const val MAX_ZOOM = 4000.0
        const val MAX_HISTORY = 20
    }
}
