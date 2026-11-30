package com.example.cad.render

import androidx.compose.ui.geometry.Offset
import com.example.cad.geometry.CadViewportTransform
import com.example.cad.geometry.ViewportHistoryEntry
import com.example.cad.geometry.ViewportMatrix
import com.example.cad.model.Bounds2D
import com.example.cad.model.Vec2

data class ViewportSnapshot(
    val centerWorld: Vec2,
    val zoom: Double
)

data class ViewportState(
    val centerWorld: Vec2 = Vec2(0.0, 0.0),
    val zoom: Double = CadViewportTransform.DEFAULT_ZOOM, // pixels per world unit
    val viewWidthPx: Float = 1080f,
    val viewHeightPx: Float = 1400f,
    val history: List<ViewportSnapshot> = emptyList()
) {
    fun toTransform(): CadViewportTransform = CadViewportTransform(
        centerWorld = centerWorld,
        zoom = zoom,
        viewWidthPx = viewWidthPx,
        viewHeightPx = viewHeightPx,
        history = history.map { ViewportHistoryEntry(it.centerWorld, it.zoom) }
    )

    fun forwardMatrix(): ViewportMatrix = toTransform().forwardMatrix()

    fun zoomPercentage(): Int = toTransform().zoomPercentage()

    fun screenToWorld(screen: Offset): Vec2 =
        toTransform().screenToWorld(screen.x.toDouble(), screen.y.toDouble())

    fun worldToScreen(world: Vec2): Offset {
        val sp = toTransform().worldToScreen(world)
        return Offset(sp.x.toFloat(), sp.y.toFloat())
    }

    fun visibleWorldBounds(): Bounds2D = toTransform().visibleWorldBounds()

    fun panByScreenDelta(delta: Offset): ViewportState =
        fromTransform(toTransform().panByScreenDelta(delta.x.toDouble(), delta.y.toDouble()))

    fun zoomAtScreenPoint(factor: Double, pivotScreen: Offset, pushHistory: Boolean = false): ViewportState =
        fromTransform(
            toTransform().zoomAtScreenPoint(
                factor = factor,
                pivotScreenX = pivotScreen.x.toDouble(),
                pivotScreenY = pivotScreen.y.toDouble(),
                pushHistory = pushHistory
            )
        )

    fun applyPinchAndPan(
        panDelta: Offset,
        zoomFactor: Float,
        centroid: Offset,
        zoomSensitivity: Float = 1.0f,
        panSensitivity: Float = 1.0f
    ): ViewportState = fromTransform(
        toTransform().applyPinchAndPan(
            panDeltaXPx = panDelta.x.toDouble(),
            panDeltaYPx = panDelta.y.toDouble(),
            zoomFactor = zoomFactor.toDouble(),
            centroidX = centroid.x.toDouble(),
            centroidY = centroid.y.toDouble(),
            zoomSensitivity = zoomSensitivity.toDouble(),
            panSensitivity = panSensitivity.toDouble()
        )
    )

    fun zoomStepAtCenter(factor: Double, pushHistory: Boolean = true): ViewportState =
        fromTransform(toTransform().zoomStepAtCenter(factor, pushHistory))

    fun zoomToBounds(bounds: Bounds2D, paddingRatio: Double = 0.82): ViewportState =
        fromTransform(toTransform().zoomToBounds(bounds, paddingRatio))

    fun zoomPrevious(): ViewportState =
        fromTransform(toTransform().zoomPrevious())

    fun interpolateTo(target: ViewportState, fraction: Float): ViewportState =
        fromTransform(toTransform().interpolateTo(target.toTransform(), fraction.toDouble()))

    companion object {
        fun fromTransform(t: CadViewportTransform): ViewportState = ViewportState(
            centerWorld = t.centerWorld,
            zoom = t.zoom,
            viewWidthPx = t.viewWidthPx,
            viewHeightPx = t.viewHeightPx,
            history = t.history.map { ViewportSnapshot(it.centerWorld, it.zoom) }
        )
    }
}
