package com.example.ui.workspace

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.cad.engine.ActiveTool
import com.example.cad.engine.CadWorkspaceUiState
import com.example.cad.geometry.CadFormatter
import com.example.cad.model.CadDocument
import com.example.cad.model.CanvasBackgroundTheme
import com.example.cad.model.HardwareAccelConfig
import com.example.cad.model.SnapSettings
import com.example.cad.model.TouchGestureConfig
import com.example.cad.model.TouchLongPressAction
import com.example.cad.render.CadCanvasRenderer
import com.example.cad.render.CadCanvasRenderer.renderBaseScene
import com.example.cad.render.CadCanvasRenderer.renderInteractiveOverlay
import com.example.cad.render.CadCanvasRenderer.renderScene
import com.example.cad.render.ViewportState
import com.example.ui.theme.CadAmber
import com.example.ui.theme.CadCyan
import com.example.ui.theme.CadEmerald
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt

private data class BaseSceneCacheKey(
    val widthPx: Int,
    val heightPx: Int,
    val document: CadDocument,
    val viewport: ViewportState,
    val snapSettings: SnapSettings,
    val bgTheme: CanvasBackgroundTheme,
    val hardwareConfig: HardwareAccelConfig
)

private class BaseSceneBitmapCache {
    var bitmap: ImageBitmap? = null
    var key: BaseSceneCacheKey? = null
    val drawScope = CanvasDrawScope()
}

private class FramePerfTracker {
    @Volatile var lastDrawMs: Float = 0.0f
    @Volatile var measuredFps: Int = 60
    @Volatile var lastFrameTimeNs: Long = 0L
    @Volatile var visibleCount: Int = 0
    @Volatile var cacheHit: Boolean = false
}

@Composable
fun CadCanvasView(
    state: CadWorkspaceUiState,
    canvasTheme: CanvasBackgroundTheme,
    showCrosshairCoords: Boolean,
    hardwareConfig: HardwareAccelConfig = HardwareAccelConfig(),
    touchConfig: TouchGestureConfig = TouchGestureConfig(),
    isFullScreen: Boolean = false,
    onToggleFullScreen: () -> Unit = {},
    onViewportSizeChanged: (Float, Float) -> Unit,
    onPinchOrPan: (Offset, Float, Offset) -> Unit,
    onPanFlingDelta: (Offset) -> Unit = {},
    onMouseWheelZoom: (Float, Offset) -> Unit,
    onPointerHover: (Offset) -> Unit,
    onTap: (Offset) -> Unit,
    onDoubleTap: () -> Unit,
    onLongPress: () -> Unit = {},
    onTwoFingerTap: () -> Unit = {},
    onThreeFingerTap: () -> Unit = {},
    onSingleDragStart: (Offset) -> Unit,
    onSingleDrag: (Offset, Offset) -> Unit,
    onSingleDragEnd: () -> Unit,
    onZoomExtents: () -> Unit = {},
    onZoomAll: () -> Unit = {},
    onZoomWindow: () -> Unit = {},
    onZoomPrevious: () -> Unit = {},
    onTogglePanTool: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var lastTapTime by remember { mutableLongStateOf(0L) }
    var lastTapPos by remember { mutableStateOf(Offset.Zero) }
    var activeTouchDragPos by remember { mutableStateOf<Offset?>(null) }

    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val coroutineScope = rememberCoroutineScope()

    val baseCache = remember { BaseSceneBitmapCache() }
    val perfTracker = remember { FramePerfTracker() }
    var hudFps by remember { mutableIntStateOf(60) }
    var hudDrawMs by remember { mutableFloatStateOf(0f) }
    var hudVisCount by remember { mutableIntStateOf(0) }
    var hudCacheHit by remember { mutableStateOf(false) }

    // Keep latest callbacks & dynamic configs safe across gesture suspension points
    val currentState by rememberUpdatedState(state)
    val currentTouchConfig by rememberUpdatedState(touchConfig)
    val currentOnPinchOrPan by rememberUpdatedState(onPinchOrPan)
    val currentOnPanFlingDelta by rememberUpdatedState(onPanFlingDelta)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnDoubleTap by rememberUpdatedState(onDoubleTap)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    val currentOnTwoFingerTap by rememberUpdatedState(onTwoFingerTap)
    val currentOnThreeFingerTap by rememberUpdatedState(onThreeFingerTap)
    val currentOnSingleDragStart by rememberUpdatedState(onSingleDragStart)
    val currentOnSingleDrag by rememberUpdatedState(onSingleDrag)
    val currentOnSingleDragEnd by rememberUpdatedState(onSingleDragEnd)

    var flingJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(hardwareConfig.showPerformanceHud) {
        if (!hardwareConfig.showPerformanceHud) return@LaunchedEffect
        while (true) {
            delay(300L)
            hudFps = perfTracker.measuredFps
            hudDrawMs = perfTracker.lastDrawMs
            hudVisCount = perfTracker.visibleCount
            hudCacheHit = perfTracker.cacheHit
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { sz ->
                onViewportSizeChanged(sz.width.toFloat(), sz.height.toFloat())
            }
    ) {
        val containerWidthPx = constraints.maxWidth.toFloat()
        val containerHeightPx = constraints.maxHeight.toFloat()

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    compositingStrategy = if (hardwareConfig.gpuAcceleratedCanvas) {
                        CompositingStrategy.Auto
                    } else {
                        CompositingStrategy.Offscreen
                    }
                    clip = true
                }
                .testTag("cad_drawing_canvas")
                // Mouse wheel zoom + hover tracking
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            when (event.type) {
                                PointerEventType.Scroll -> {
                                    val change = event.changes.firstOrNull()
                                    if (change != null) {
                                        val scrollY = -change.scrollDelta.y
                                        if (abs(scrollY) > 0.001f) {
                                            onMouseWheelZoom(scrollY, change.position)
                                            change.consume()
                                        }
                                    }
                                }
                                PointerEventType.Move -> {
                                    event.changes.firstOrNull()?.let { ch ->
                                        onPointerHover(ch.position)
                                    }
                                }
                                else -> Unit
                            }
                        }
                    }
                }
                // Touch & mouse button gestures: 2/3-finger tap, pinch+pan, inertial fling, long press, 1-finger draw/select/grip drag
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        flingJob?.cancel()
                        flingJob = null

                        val startPos = down.position
                        val downTimeMs = System.currentTimeMillis()
                        var moved = false
                        var multiTouchUsed = false
                        var singleDragStarted = false
                        var longPressTriggered = false
                        var maxPointers = 1
                        var multiTouchMaxMove = 0f
                        var prevPos = startPos
                        var prevCentroid: Offset? = null
                        val touchSlop = viewConfiguration.touchSlop
                        val velocityTracker = VelocityTracker()
                        velocityTracker.addPosition(down.uptimeMillis, startPos)

                        val longPressJob = if (currentTouchConfig.longPressAction != TouchLongPressAction.NONE) {
                            coroutineScope.launch {
                                delay(430L)
                                if (!moved && !multiTouchUsed && maxPointers == 1) {
                                    longPressTriggered = true
                                    currentOnLongPress()
                                }
                            }
                        } else null

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break
                                maxPointers = maxOf(maxPointers, pressed.size)

                                // Middle mouse button drag -> immediate pan
                                if (event.buttons.isTertiaryPressed && pressed.size == 1) {
                                    multiTouchUsed = true
                                    longPressJob?.cancel()
                                    val cur = pressed[0].position
                                    val delta = cur - prevPos
                                    prevPos = cur
                                    if (delta != Offset.Zero) {
                                        currentOnPinchOrPan(delta, 1f, cur)
                                    }
                                    pressed[0].consume()
                                    continue
                                }

                                if (pressed.size >= 2) {
                                    multiTouchUsed = true
                                    longPressJob?.cancel()
                                    activeTouchDragPos = null

                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    val centroid = event.calculateCentroid(useCurrent = true)
                                    if (centroid != Offset.Unspecified) {
                                        if (prevCentroid == null) {
                                            prevCentroid = centroid
                                            velocityTracker.resetTracking()
                                        }
                                        velocityTracker.addPosition(pressed[0].uptimeMillis, centroid)
                                        val stepDist = (centroid - (prevCentroid ?: centroid)).getDistance()
                                        multiTouchMaxMove += stepDist
                                        prevCentroid = centroid
                                        if (abs(zoomChange - 1f) > 0.002f || panChange != Offset.Zero) {
                                            currentOnPinchOrPan(panChange, zoomChange, centroid)
                                        }
                                    }
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                } else if (!multiTouchUsed && pressed.size == 1) {
                                    val ch = pressed[0]
                                    val delta = ch.position - prevPos
                                    val totalDist = (ch.position - startPos).getDistance()
                                    prevPos = ch.position

                                    if (!moved && totalDist > touchSlop) {
                                        moved = true
                                        longPressJob?.cancel()
                                        if (!longPressTriggered) {
                                            singleDragStarted = true
                                            activeTouchDragPos = ch.position
                                            currentOnSingleDragStart(startPos)
                                        }
                                    }
                                    if (singleDragStarted && !longPressTriggered) {
                                        activeTouchDragPos = ch.position
                                        velocityTracker.addPosition(ch.uptimeMillis, ch.position)
                                        currentOnSingleDrag(ch.position, delta)
                                        ch.consume()
                                    }
                                }
                            }
                        } finally {
                            longPressJob?.cancel()
                            activeTouchDragPos = null
                        }

                        if (longPressTriggered) {
                            return@awaitEachGesture
                        }

                        val touchCfg = currentTouchConfig
                        val elapsedMs = System.currentTimeMillis() - downTimeMs

                        if (singleDragStarted) {
                            val actTool = currentState.activeTool
                            val isPanningSingle = actTool is ActiveTool.Pan ||
                                (actTool is ActiveTool.Select && touchCfg.oneFingerPanInSelectMode && currentState.session.draggingGrip == null)
                            currentOnSingleDragEnd()
                            if (touchCfg.inertialFlingEnabled && isPanningSingle) {
                                val vel = velocityTracker.calculateVelocity()
                                if (hypot(vel.x, vel.y) > 220f) {
                                    flingJob = coroutineScope.launch {
                                        var vx = vel.x * touchCfg.panSensitivity
                                        var vy = vel.y * touchCfg.panSensitivity
                                        var prevNs = withFrameNanos { it }
                                        while (hypot(vx, vy) > 40f) {
                                            val curNs = withFrameNanos { it }
                                            val dt = ((curNs - prevNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                                            prevNs = curNs
                                            currentOnPanFlingDelta(Offset(vx * dt, vy * dt))
                                            val decay = exp(-6.2f * dt)
                                            vx *= decay
                                            vy *= decay
                                        }
                                    }
                                }
                            }
                        } else if (multiTouchUsed) {
                            val isQuickMultiTap = elapsedMs < 290L && multiTouchMaxMove < touchSlop * 1.8f
                            if (isQuickMultiTap) {
                                if (maxPointers >= 3) {
                                    currentOnThreeFingerTap()
                                } else if (maxPointers == 2) {
                                    currentOnTwoFingerTap()
                                }
                            } else if (touchCfg.inertialFlingEnabled && maxPointers == 2) {
                                val vel = velocityTracker.calculateVelocity()
                                if (hypot(vel.x, vel.y) > 240f) {
                                    flingJob = coroutineScope.launch {
                                        var vx = vel.x * touchCfg.panSensitivity
                                        var vy = vel.y * touchCfg.panSensitivity
                                        var prevNs = withFrameNanos { it }
                                        while (hypot(vx, vy) > 45f) {
                                            val curNs = withFrameNanos { it }
                                            val dt = ((curNs - prevNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                                            prevNs = curNs
                                            currentOnPanFlingDelta(Offset(vx * dt, vy * dt))
                                            val decay = exp(-6.5f * dt)
                                            vx *= decay
                                            vy *= decay
                                        }
                                    }
                                }
                            }
                        } else if (!moved) {
                            val now = System.currentTimeMillis()
                            if (now - lastTapTime < 280L && (startPos - lastTapPos).getDistance() < 48f) {
                                lastTapTime = 0L
                                currentOnDoubleTap()
                            } else {
                                lastTapTime = now
                                lastTapPos = startPos
                                currentOnTap(startPos)
                            }
                        }
                    }
                }
        ) {
            val drawStartNs = System.nanoTime()
            val wPx = size.width.roundToInt().coerceAtLeast(1)
            val hPx = size.height.roundToInt().coerceAtLeast(1)

            val shouldUseStaticCache = hardwareConfig.gpuFrameCaching &&
                state.document.entities.size > 40 &&
                wPx > 10 &&
                hPx > 10

            if (shouldUseStaticCache) {
                val key = BaseSceneCacheKey(
                    widthPx = wPx,
                    heightPx = hPx,
                    document = state.document,
                    viewport = state.viewport,
                    snapSettings = state.snapSettings,
                    bgTheme = canvasTheme,
                    hardwareConfig = hardwareConfig
                )
                val existingBmp = baseCache.bitmap
                val cacheValid = existingBmp != null &&
                    existingBmp.width == wPx &&
                    existingBmp.height == hPx &&
                    baseCache.key == key

                val bmp = if (existingBmp != null && existingBmp.width == wPx && existingBmp.height == hPx) {
                    existingBmp
                } else {
                    ImageBitmap(wPx, hPx).also { baseCache.bitmap = it }
                }

                if (!cacheValid) {
                    baseCache.drawScope.draw(density, layoutDirection, ComposeCanvas(bmp), size) {
                        renderBaseScene(
                            doc = state.document,
                            viewport = state.viewport,
                            snapSettings = state.snapSettings,
                            bgTheme = canvasTheme,
                            spatialIndex = state.spatialIndex,
                            plotPreviewOnly = false,
                            hardwareConfig = hardwareConfig
                        )
                    }
                    baseCache.key = key
                }
                perfTracker.cacheHit = cacheValid
                drawImage(bmp)

                renderInteractiveOverlay(
                    doc = state.document,
                    viewport = state.viewport,
                    bgTheme = canvasTheme,
                    cursorWorld = state.cursorWorld,
                    snapResult = state.snapResult,
                    preview = state.previewGeometry
                )
            } else {
                perfTracker.cacheHit = false
                renderScene(
                    doc = state.document,
                    viewport = state.viewport,
                    snapSettings = state.snapSettings,
                    bgTheme = canvasTheme,
                    cursorWorld = state.cursorWorld,
                    snapResult = state.snapResult,
                    preview = state.previewGeometry,
                    spatialIndex = state.spatialIndex,
                    hardwareConfig = hardwareConfig
                )
            }

            val endNs = System.nanoTime()
            perfTracker.lastDrawMs = ((endNs - drawStartNs) / 1_000_000f)
            perfTracker.visibleCount = CadCanvasRenderer.lastRenderedVisibleCount
            val prevEnd = perfTracker.lastFrameTimeNs
            if (prevEnd > 0L) {
                val intervalNs = endNs - prevEnd
                if (intervalNs in 2_000_000L..250_000_000L) {
                    val instantFps = (1_000_000_000f / intervalNs.toFloat()).roundToInt().coerceIn(1, 120)
                    perfTracker.measuredFps = ((perfTracker.measuredFps * 3 + instantFps) / 4).coerceIn(1, 120)
                }
            }
            perfTracker.lastFrameTimeNs = endNs
        }

        // Precision Touch Loupe Magnifier when dragging grips or placing points with touch
        val dragScreenPos = activeTouchDragPos
        val showLoupe = touchConfig.touchLoupeEnabled && dragScreenPos != null && (
            state.session.draggingGrip != null ||
                (state.activeTool !is ActiveTool.Select && state.activeTool !is ActiveTool.Pan && state.activeTool !is ActiveTool.ZoomWindow)
            )
        if (showLoupe && dragScreenPos != null) {
            val loupeDiameterDp = 112.dp
            val loupeSizePx = with(density) { loupeDiameterDp.toPx() }
            val verticalOffsetPx = with(density) { 126.dp.toPx() }
            val centerX = (dragScreenPos.x - loupeSizePx / 2f).coerceIn(12f, (containerWidthPx - loupeSizePx - 12f).coerceAtLeast(12f))
            val preferredY = dragScreenPos.y - verticalOffsetPx - loupeSizePx / 2f
            val centerY = if (preferredY >= 12f) preferredY else (dragScreenPos.y + verticalOffsetPx * 0.7f).coerceAtMost(containerHeightPx - loupeSizePx - 12f)
            val focusWorld = state.snapResult?.point ?: state.cursorWorld ?: state.viewport.screenToWorld(dragScreenPos)

            Surface(
                shape = CircleShape,
                color = Color(canvasTheme.backgroundArgb),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .offset { IntOffset(centerX.roundToInt(), centerY.roundToInt()) }
                    .size(loupeDiameterDp)
                    .clip(CircleShape)
                    .border(2.dp, CadCyan, CircleShape)
                    .testTag("touch_loupe_magnifier")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val loupeVp = state.viewport.copy(
                        centerWorld = focusWorld,
                        zoom = state.viewport.zoom * 2.5,
                        viewWidthPx = size.width,
                        viewHeightPx = size.height
                    )
                    renderScene(
                        doc = state.document,
                        viewport = loupeVp,
                        snapSettings = state.snapSettings,
                        bgTheme = canvasTheme,
                        cursorWorld = focusWorld,
                        snapResult = state.snapResult,
                        preview = state.previewGeometry,
                        spatialIndex = state.spatialIndex,
                        crosshairSizeRatio = 0.25f,
                        hardwareConfig = hardwareConfig
                    )
                }
            }
        }

        // Top-left Live Coordinate, Tool & GPU Performance HUD
        if (showCrosshairCoords || hardwareConfig.showPerformanceHud) {
            val pt = state.snapResult?.point ?: state.cursorWorld ?: state.viewport.centerWorld
            val precision = state.document.dimensionStyle.decimalPrecision.coerceIn(0, 4)
            val xFmt = CadFormatter.formatLength(pt.x, state.document.units, state.document.unitFormat, precision, includeUnitSuffix = false)
            val yFmt = CadFormatter.formatLength(pt.y, state.document.units, state.document.unitFormat, precision, includeUnitSuffix = false)
            val coordText = "X: $xFmt  Y: $yFmt ${state.document.units.shortLabel}"
            Surface(
                color = Color(0xCC131B26),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .border(1.dp, Color(0xFF28374D), RoundedCornerShape(10.dp))
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    if (showCrosshairCoords) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = coordText,
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = CadCyan
                            )
                            state.snapResult?.label?.let { snapLabel ->
                                Text(
                                    text = "[$snapLabel]",
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CadAmber
                                )
                            }
                        }
                        Text(
                            text = "${state.activeTool.displayName} • Zoom ${(state.viewport.zoom * 100 / 6.0).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF9FB0C7)
                        )
                    }
                    if (hardwareConfig.showPerformanceHud) {
                        val msStr = String.format(Locale.US, "%.1fms", hudDrawMs)
                        val gpuLabel = if (hardwareConfig.gpuAcceleratedCanvas) "GPU" else "SW"
                        val cacheLabel = if (hudCacheHit) " • CACHE" else ""
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Default.Speed,
                                contentDescription = "Hardware performance telemetry",
                                tint = if (hardwareConfig.gpuAcceleratedCanvas) CadEmerald else CadAmber,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "$gpuLabel • ${hudFps}fps ($msStr$cacheLabel) • $hudVisCount/${state.document.entities.size}",
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hardwareConfig.gpuAcceleratedCanvas) CadEmerald else CadAmber
                            )
                        }
                    }
                }
            }
        }

        // Top-right Floating Navigation Controls Pill
        Surface(
            color = Color(0xD9131B26),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .border(1.dp, Color(0xFF28374D), RoundedCornerShape(12.dp))
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(4.dp)
            ) {
                NavToolButton(
                    icon = Icons.Default.PanTool,
                    desc = "Toggle Pan mode",
                    active = state.activeTool is ActiveTool.Pan,
                    tag = "nav_pan_btn",
                    onClick = onTogglePanTool
                )
                NavToolButton(
                    icon = Icons.Default.FitScreen,
                    desc = "Zoom Extents",
                    active = false,
                    tag = "nav_zoom_extents_btn",
                    onClick = onZoomExtents
                )
                NavToolButton(
                    icon = Icons.Default.CropFree,
                    desc = "Zoom Window",
                    active = state.activeTool is ActiveTool.ZoomWindow,
                    tag = "nav_zoom_window_btn",
                    onClick = onZoomWindow
                )
                NavToolButton(
                    icon = Icons.AutoMirrored.Filled.Undo,
                    desc = "Zoom Previous",
                    active = false,
                    tag = "nav_zoom_prev_btn",
                    onClick = onZoomPrevious
                )
                NavToolButton(
                    icon = Icons.Default.ZoomOutMap,
                    desc = "Zoom All",
                    active = false,
                    tag = "nav_zoom_all_btn",
                    onClick = onZoomAll
                )
                NavToolButton(
                    icon = if (isFullScreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                    desc = if (isFullScreen) "Exit Full Screen" else "Full Screen Canvas",
                    active = isFullScreen,
                    tag = "nav_fullscreen_btn",
                    onClick = onToggleFullScreen
                )
            }
        }

        // Live Measurement Result Card (when a Measure tool completes)
        state.measurement?.let { m ->
            Surface(
                color = Color(0xEA131B26),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp)
                    .border(1.dp, CadCyan.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Default.CenterFocusStrong, contentDescription = null, tint = CadCyan)
                    Column {
                        Text(m.title, style = MaterialTheme.typography.labelMedium, color = Color(0xFF9FB0C7))
                        Text(m.primaryValue, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.titleMedium, color = CadCyan)
                        if (m.secondaryDetails.isNotEmpty()) {
                            Text(m.secondaryDetails, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall, color = Color(0xFFECF2F8))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavToolButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    active: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(40.dp)
            .background(
                if (active) CadCyan.copy(alpha = 0.22f) else Color.Transparent,
                RoundedCornerShape(8.dp)
            )
            .testTag(tag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = if (active) CadCyan else Color(0xFFECF2F8),
            modifier = Modifier.size(20.dp)
        )
    }
}
