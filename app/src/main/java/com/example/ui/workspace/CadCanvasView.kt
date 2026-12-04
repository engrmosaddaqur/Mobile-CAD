package com.example.ui.workspace

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.cad.engine.ActiveTool
import com.example.cad.engine.CadWorkspaceUiState
import com.example.cad.engine.ModifyTool
import com.example.cad.geometry.CadFormatter
import com.example.cad.model.CadDocument
import com.example.cad.model.CanvasBackgroundTheme
import com.example.cad.model.HardwareAccelConfig
import com.example.cad.model.OsnapType
import com.example.cad.model.SnapSettings
import com.example.cad.model.TouchGestureConfig
import com.example.cad.model.TouchLongPressAction
import com.example.cad.model.Vec2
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
import kotlin.math.ln
import kotlin.math.pow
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
    onLongPressAt: ((Offset) -> Unit)? = null,
    onTwoFingerTap: () -> Unit = {},
    onThreeFingerTap: () -> Unit = {},
    onSingleDragStart: (Offset) -> Unit,
    onSingleDrag: (Offset, Offset) -> Unit,
    onSingleDragEnd: (Boolean) -> Unit,
    onCanvasDensityChanged: (Float) -> Unit = {},
    onToggleSnapLock: () -> Unit = {},
    onCycleSnapCandidate: () -> Unit = {},
    onZoomIn: () -> Unit = {},
    onZoomOut: () -> Unit = {},
    onZoomExtents: () -> Unit = {},
    onZoomAll: () -> Unit = {},
    onZoomWindow: () -> Unit = {},
    onZoomPrevious: () -> Unit = {},
    onTogglePanTool: () -> Unit = {},
    onClearMeasurement: () -> Unit = {},
    onDismissGripMenu: () -> Unit = {},
    onGripStretch: (String, Int) -> Unit = { _, _ -> },
    onGripModify: (ModifyTool, Vec2, String) -> Unit = { _, _, _ -> },
    onOpenDynamicInputEditor: () -> Unit = {},
    onDismissDynamicInputEditor: () -> Unit = {},
    onSubmitDynamicInput: (Double?, Double?, Double?, Double?) -> Unit = { _, _, _, _ -> },
    modifier: Modifier = Modifier
) {
    var lastTapTime by remember { mutableLongStateOf(0L) }
    var lastTapPos by remember { mutableStateOf(Offset.Zero) }
    var activeTouchDragPos by remember { mutableStateOf<Offset?>(null) }
    var cancelDropZoneHovered by remember { mutableStateOf(false) }

    val density = LocalDensity.current
    val hapticFeedback = LocalHapticFeedback.current
    val layoutDirection = LocalLayoutDirection.current
    val coroutineScope = rememberCoroutineScope()

    val baseCache = remember { BaseSceneBitmapCache() }
    val perfTracker = remember { FramePerfTracker() }
    var hudFps by remember { mutableIntStateOf(60) }
    var hudDrawMs by remember { mutableFloatStateOf(0f) }
    var hudVisCount by remember { mutableIntStateOf(0) }
    var hudCacheHit by remember { mutableStateOf(false) }

    // Viewport animation & active gesture state for 60-120fps pinch/pan + smooth zoom jumps
    var isViewportGesturing by remember { mutableStateOf(false) }
    var displayViewport by remember { mutableStateOf(state.viewport) }
    var lastViewportSize by remember { mutableStateOf(state.viewport.viewWidthPx to state.viewport.viewHeightPx) }
    var wheelActiveUntilNs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(state.viewport, isViewportGesturing) {
        val target = state.viewport
        val sizeChanged = abs(target.viewWidthPx - lastViewportSize.first) > 1f ||
            abs(target.viewHeightPx - lastViewportSize.second) > 1f
        if (sizeChanged) {
            lastViewportSize = target.viewWidthPx to target.viewHeightPx
            displayViewport = target
            return@LaunchedEffect
        }
        if (isViewportGesturing) {
            displayViewport = target
            return@LaunchedEffect
        }

        val start = displayViewport
        val zoomRatio = abs(ln((target.zoom / start.zoom.coerceAtLeast(1e-6)).coerceAtLeast(1e-6)))
        val centerDistPx = hypot(
            (target.centerWorld.x - start.centerWorld.x) * target.zoom,
            (target.centerWorld.y - start.centerWorld.y) * target.zoom
        )
        // Small continuous steps (wheel/fling/identical) apply immediately; discrete jumps ease smoothly
        if ((zoomRatio < 0.06 && centerDistPx < 48.0) || (zoomRatio < 1e-4 && centerDistPx < 0.5)) {
            displayViewport = target
            return@LaunchedEffect
        }

        val durationNs = 210_000_000L
        val startNs = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val rawT = ((now - startNs).toDouble() / durationNs.toDouble()).coerceIn(0.0, 1.0)
            val eased = 1.0 - (1.0 - rawT).pow(3.0)
            displayViewport = start.interpolateTo(target, eased.toFloat())
            if (rawT >= 1.0) break
        }
        displayViewport = target
    }

    // Keep latest callbacks & dynamic configs safe across gesture suspension points
    val currentState by rememberUpdatedState(state)
    val currentTouchConfig by rememberUpdatedState(touchConfig)
    val currentOnPinchOrPan by rememberUpdatedState(onPinchOrPan)
    val currentOnPanFlingDelta by rememberUpdatedState(onPanFlingDelta)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnDoubleTap by rememberUpdatedState(onDoubleTap)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    val currentOnLongPressAt by rememberUpdatedState(onLongPressAt)
    val currentOnTwoFingerTap by rememberUpdatedState(onTwoFingerTap)
    val currentOnThreeFingerTap by rememberUpdatedState(onThreeFingerTap)
    val currentOnSingleDragStart by rememberUpdatedState(onSingleDragStart)
    val currentOnSingleDrag by rememberUpdatedState(onSingleDrag)
    val currentOnSingleDragEnd by rememberUpdatedState(onSingleDragEnd)
    val currentOnCanvasDensityChanged by rememberUpdatedState(onCanvasDensityChanged)

    LaunchedEffect(density.density) {
        currentOnCanvasDensityChanged(density.density)
    }

    val activeOsnapKey = if (state.isTouchSnapSliding || state.session.draggingGrip != null) {
        state.snapResult?.osnapType?.let { it to state.snapResult.point }
    } else {
        null
    }
    LaunchedEffect(activeOsnapKey) {
        if (activeOsnapKey != null) {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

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

    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { sz ->
                containerSize = sz
                onViewportSizeChanged(sz.width.toFloat(), sz.height.toFloat())
            }
    ) {
        val containerWidthPx = containerSize.width.toFloat()
        val containerHeightPx = containerSize.height.toFloat()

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
                                            wheelActiveUntilNs = System.nanoTime() + 180_000_000L
                                            isViewportGesturing = true
                                            onMouseWheelZoom(scrollY, change.position)
                                            displayViewport = currentState.viewport
                                            change.consume()
                                            coroutineScope.launch {
                                                delay(190L)
                                                if (System.nanoTime() >= wheelActiveUntilNs) {
                                                    isViewportGesturing = false
                                                }
                                            }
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
                        displayViewport = currentState.viewport

                        val startPos = down.position
                        val downTimeMs = System.currentTimeMillis()
                        var moved = false
                        var multiTouchUsed = false
                        var singleDragStarted = false
                        var longPressTriggered = false
                        var maxPointers = 1
                        var prevPointerCount = 1
                        var multiTouchMaxMove = 0f
                        var cumulativeZoom = 1f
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
                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val cbAt = currentOnLongPressAt
                                    if (cbAt != null) {
                                        cbAt(startPos)
                                    } else {
                                        currentOnLongPress()
                                    }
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
                                    isViewportGesturing = true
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
                                    if (!multiTouchUsed || prevPointerCount != pressed.size) {
                                        // Reset centroid & velocity tracker cleanly whenever pointer count changes
                                        prevCentroid = null
                                        velocityTracker.resetTracking()
                                    }
                                    multiTouchUsed = true
                                    isViewportGesturing = true
                                    longPressJob?.cancel()
                                    activeTouchDragPos = null

                                    val rawZoom = event.calculateZoom()
                                    val zoomChange = if (rawZoom.isFinite() && rawZoom > 0f) {
                                        rawZoom.coerceIn(0.5f, 2.0f)
                                    } else {
                                        1f
                                    }
                                    val panChange = event.calculatePan()
                                    val centroid = event.calculateCentroid(useCurrent = true)
                                    if (centroid != Offset.Unspecified) {
                                        val lastC = prevCentroid
                                        if (lastC == null) {
                                            prevCentroid = centroid
                                        } else {
                                            velocityTracker.addPosition(pressed[0].uptimeMillis, centroid)
                                            multiTouchMaxMove += (centroid - lastC).getDistance()
                                            prevCentroid = centroid
                                        }
                                        cumulativeZoom *= zoomChange
                                        if (abs(zoomChange - 1f) > 0.0004f || panChange.getDistanceSquared() > 0.01f) {
                                            currentOnPinchOrPan(panChange, zoomChange, centroid)
                                        }
                                    }
                                    prevPointerCount = pressed.size
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                } else if (!multiTouchUsed && pressed.size == 1) {
                                    prevPointerCount = 1
                                    val ch = pressed[0]
                                    val delta = ch.position - prevPos
                                    val totalDist = (ch.position - startPos).getDistance()
                                    prevPos = ch.position

                                    if (!moved && totalDist > touchSlop) {
                                        moved = true
                                        longPressJob?.cancel()
                                        if (!longPressTriggered) {
                                            singleDragStarted = true
                                            val actTool = currentState.activeTool
                                            val isPanSingle = actTool is ActiveTool.Pan ||
                                                (actTool is ActiveTool.Select && currentTouchConfig.oneFingerPanInSelectMode && currentState.session.draggingGrip == null)
                                            if (isPanSingle) {
                                                isViewportGesturing = true
                                            }
                                            activeTouchDragPos = ch.position
                                            currentOnSingleDragStart(startPos)
                                        }
                                    }
                                    if (singleDragStarted && !longPressTriggered) {
                                        activeTouchDragPos = ch.position
                                        val cancelYThresholdPx = with(density) { 74.dp.toPx() }
                                        val cancelHalfWidthPx = with(density) { 120.dp.toPx() }
                                        cancelDropZoneHovered = currentState.isTouchSnapSliding &&
                                            ch.position.y < cancelYThresholdPx &&
                                            abs(ch.position.x - size.width / 2f) < cancelHalfWidthPx
                                        velocityTracker.addPosition(ch.uptimeMillis, ch.position)
                                        currentOnSingleDrag(ch.position, delta)
                                        ch.consume()
                                    }
                                } else {
                                    // Transitioned from >=2 fingers down to 1 finger still touching
                                    prevPointerCount = pressed.size
                                    prevPos = pressed[0].position
                                }
                            }
                        } finally {
                            longPressJob?.cancel()
                            activeTouchDragPos = null
                        }

                        val wasCancelHovered = cancelDropZoneHovered
                        cancelDropZoneHovered = false

                        if (longPressTriggered) {
                            isViewportGesturing = false
                            return@awaitEachGesture
                        }

                        val touchCfg = currentTouchConfig
                        val elapsedMs = System.currentTimeMillis() - downTimeMs

                        if (singleDragStarted) {
                            val actTool = currentState.activeTool
                            val isPanningSingle = actTool is ActiveTool.Pan ||
                                (actTool is ActiveTool.Select && touchCfg.oneFingerPanInSelectMode && currentState.session.draggingGrip == null)
                            currentOnSingleDragEnd(wasCancelHovered)
                            if (touchCfg.inertialFlingEnabled && isPanningSingle) {
                                val vel = velocityTracker.calculateVelocity()
                                if (hypot(vel.x, vel.y) > 220f) {
                                    isViewportGesturing = true
                                    flingJob = coroutineScope.launch {
                                        try {
                                            var vx = vel.x * touchCfg.panSensitivity
                                            var vy = vel.y * touchCfg.panSensitivity
                                            var prevNs = withFrameNanos { it }
                                            while (hypot(vx, vy) > 36f) {
                                                val curNs = withFrameNanos { it }
                                                val dt = ((curNs - prevNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                                                prevNs = curNs
                                                currentOnPanFlingDelta(Offset(vx * dt, vy * dt))
                                                val decay = exp(-5.8f * dt)
                                                vx *= decay
                                                vy *= decay
                                            }
                                        } finally {
                                            isViewportGesturing = false
                                        }
                                    }
                                } else {
                                    isViewportGesturing = false
                                }
                            } else {
                                isViewportGesturing = false
                            }
                        } else if (multiTouchUsed) {
                            val didNotPinch = abs(cumulativeZoom - 1f) < 0.05f
                            val isQuickMultiTap = elapsedMs < 290L && didNotPinch && multiTouchMaxMove < touchSlop * 1.8f
                            if (isQuickMultiTap) {
                                isViewportGesturing = false
                                if (maxPointers >= 3) {
                                    currentOnThreeFingerTap()
                                } else if (maxPointers == 2) {
                                    currentOnTwoFingerTap()
                                }
                            } else if (touchCfg.inertialFlingEnabled && maxPointers == 2 && didNotPinch) {
                                val vel = velocityTracker.calculateVelocity()
                                if (hypot(vel.x, vel.y) > 240f) {
                                    isViewportGesturing = true
                                    flingJob = coroutineScope.launch {
                                        try {
                                            var vx = vel.x * touchCfg.panSensitivity
                                            var vy = vel.y * touchCfg.panSensitivity
                                            var prevNs = withFrameNanos { it }
                                            while (hypot(vx, vy) > 40f) {
                                                val curNs = withFrameNanos { it }
                                                val dt = ((curNs - prevNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                                                prevNs = curNs
                                                currentOnPanFlingDelta(Offset(vx * dt, vy * dt))
                                                val decay = exp(-6.0f * dt)
                                                vx *= decay
                                                vy *= decay
                                            }
                                        } finally {
                                            isViewportGesturing = false
                                        }
                                    }
                                } else {
                                    isViewportGesturing = false
                                }
                            } else {
                                isViewportGesturing = false
                            }
                        } else if (!moved) {
                            isViewportGesturing = false
                            val now = System.currentTimeMillis()
                            if (now - lastTapTime < 280L && (startPos - lastTapPos).getDistance() < 48f) {
                                lastTapTime = 0L
                                currentOnDoubleTap()
                            } else {
                                lastTapTime = now
                                lastTapPos = startPos
                                currentOnTap(startPos)
                            }
                        } else {
                            isViewportGesturing = false
                        }
                    }
                }
        ) {
            val drawStartNs = System.nanoTime()
            val wPx = size.width.roundToInt().coerceAtLeast(1)
            val hPx = size.height.roundToInt().coerceAtLeast(1)
            val activeVp = if (isViewportGesturing) state.viewport else displayViewport

            val cachedKey = baseCache.key
            val cachedBmp = baseCache.bitmap
            val canTransformCachedGesture = isViewportGesturing &&
                hardwareConfig.gpuFrameCaching &&
                state.document.entities.size > 1500 &&
                cachedBmp != null &&
                cachedKey != null &&
                cachedKey.document === state.document &&
                cachedKey.bgTheme == canvasTheme

            val shouldUseStaticCache = !isViewportGesturing &&
                hardwareConfig.gpuFrameCaching &&
                state.document.entities.size > 40 &&
                wPx > 10 &&
                hPx > 10

            if (canTransformCachedGesture) {
                // Fast GPU texture transform during active pinch/pan on huge DWGs (>1500 entities)
                val cachedVp = cachedKey.viewport
                val relScale = (activeVp.zoom / cachedVp.zoom.coerceAtLeast(1e-6)).toFloat()
                val topLeftScreen = activeVp.worldToScreen(cachedVp.screenToWorld(Offset.Zero))
                drawRect(Color(canvasTheme.backgroundArgb))
                withTransform({
                    translate(left = topLeftScreen.x, top = topLeftScreen.y)
                    scale(scaleX = relScale, scaleY = relScale, pivot = Offset.Zero)
                }) {
                    drawImage(cachedBmp)
                }
                perfTracker.cacheHit = true
                renderInteractiveOverlay(
                    doc = state.document,
                    viewport = activeVp,
                    bgTheme = canvasTheme,
                    cursorWorld = state.cursorWorld,
                    snapResult = state.snapResult,
                    preview = state.previewGeometry
                )
            } else if (shouldUseStaticCache) {
                val key = BaseSceneCacheKey(
                    widthPx = wPx,
                    heightPx = hPx,
                    document = state.document,
                    viewport = activeVp,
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
                            viewport = activeVp,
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
                    viewport = activeVp,
                    bgTheme = canvasTheme,
                    cursorWorld = state.cursorWorld,
                    snapResult = state.snapResult,
                    preview = state.previewGeometry
                )
            } else {
                perfTracker.cacheHit = false
                renderScene(
                    doc = state.document,
                    viewport = activeVp,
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

        // Precision 3.2x Touch Loupe Magnifier with live X/Y & OSNAP rim pills
        val dragScreenPos = activeTouchDragPos
        val showLoupe = touchConfig.touchLoupeEnabled && dragScreenPos != null && (
            state.session.draggingGrip != null ||
                state.armedGripStretch != null ||
                (state.activeTool !is ActiveTool.Select && state.activeTool !is ActiveTool.Pan && state.activeTool !is ActiveTool.ZoomWindow)
            )
        if (showLoupe) {
            val loupeDiameterDp = 126.dp
            val loupeSizePx = with(density) { loupeDiameterDp.toPx() }
            val verticalOffsetPx = with(density) { 130.dp.toPx() }
            val navGuardRightPx = with(density) { 64.dp.toPx() }
            val maxCenterX = (containerWidthPx - loupeSizePx - navGuardRightPx).coerceAtLeast(12f)
            val centerX = (dragScreenPos.x - loupeSizePx / 2f).coerceIn(12f, maxCenterX)
            val preferredY = dragScreenPos.y - verticalOffsetPx - loupeSizePx / 2f
            val minTopSafeY = if (centerX < with(density) { 170.dp.toPx() }) with(density) { 68.dp.toPx() } else 12f
            val centerY = if (preferredY >= minTopSafeY) {
                preferredY
            } else {
                (dragScreenPos.y + verticalOffsetPx * 0.72f).coerceAtMost(
                    (containerHeightPx - loupeSizePx - 12f).coerceAtLeast(12f)
                )
            }
            val activeSnap = state.lockedSnap ?: state.snapResult
            val focusWorld = activeSnap?.point ?: state.cursorWorld ?: displayViewport.screenToWorld(dragScreenPos)
            val loupeAccent = osnapAccentColor(activeSnap?.osnapType, activeSnap?.isLocked == true)
            val loupePrecision = state.document.dimensionStyle.decimalPrecision.coerceIn(0, 3)
            val loupeCoordText = String.format(
                Locale.US,
                "%s,%s",
                CadFormatter.formatLength(focusWorld.x, state.document.units, state.document.unitFormat, loupePrecision, includeUnitSuffix = false),
                CadFormatter.formatLength(focusWorld.y, state.document.units, state.document.unitFormat, loupePrecision, includeUnitSuffix = false)
            )

            Box(
                modifier = Modifier
                    .offset { IntOffset(centerX.roundToInt(), centerY.roundToInt()) }
                    .size(loupeDiameterDp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(canvasTheme.backgroundArgb),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .border(if (activeSnap?.osnapType != null) 3.dp else 2.dp, loupeAccent, CircleShape)
                        .testTag("touch_loupe_magnifier")
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val loupeVp = displayViewport.copy(
                            centerWorld = focusWorld,
                            zoom = displayViewport.zoom * 3.2,
                            viewWidthPx = size.width,
                            viewHeightPx = size.height
                        )
                        renderScene(
                            doc = state.document,
                            viewport = loupeVp,
                            snapSettings = state.snapSettings,
                            bgTheme = canvasTheme,
                            cursorWorld = focusWorld,
                            snapResult = activeSnap,
                            preview = state.previewGeometry,
                            spatialIndex = state.spatialIndex,
                            crosshairSizeRatio = 0.28f,
                            hardwareConfig = hardwareConfig
                        )
                        val mid = Offset(size.width / 2f, size.height / 2f)
                        drawCircle(
                            color = loupeAccent.copy(alpha = 0.72f),
                            radius = 9f,
                            center = mid,
                            style = Stroke(width = 1.5f)
                        )
                    }
                }
                // Top-rim live X/Y readout pill
                Surface(
                    color = Color(0xE8101722),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 4.dp)
                        .border(1.dp, Color(0xFF28374D), RoundedCornerShape(8.dp))
                ) {
                    Text(
                        text = loupeCoordText,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Medium,
                        style = MaterialTheme.typography.labelSmall,
                        color = CadCyan,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
                // Bottom-rim OSNAP / Lock status pill
                val activeType = activeSnap?.osnapType
                if (activeType != null) {
                    val countSuffix = if (state.snapCandidates.size > 1) " (${state.snapCandidates.size})" else ""
                    val badgeText = if (state.lockedSnap != null) {
                        "LOCK • ${activeType.shortCode}"
                    } else {
                        "${activeType.shortCode}$countSuffix"
                    }
                    Surface(
                        color = Color(0xEC101722),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 4.dp)
                            .border(1.dp, loupeAccent, RoundedCornerShape(10.dp))
                    ) {
                        Text(
                            text = badgeText,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelSmall,
                            color = loupeAccent,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        // Top-center Touch Cancel Drop Zone while sliding to place a snapped point
        if (state.isTouchSnapSliding) {
            val cancelColor = if (cancelDropZoneHovered) Color(0xFFFF5252) else Color(0xFF9FB0C7)
            val cancelBg = if (cancelDropZoneHovered) Color(0xEC3A1216) else Color(0xDE131B26)
            Surface(
                color = cancelBg,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
                    .border(1.dp, cancelColor, RoundedCornerShape(20.dp))
                    .testTag("touch_snap_cancel_zone")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Slide here and release to cancel point placement",
                        tint = cancelColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (cancelDropZoneHovered) "Release to cancel" else "Drag here to cancel",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cancelColor
                    )
                }
            }
        }

        // Top-left Live Coordinate, Tool & GPU Performance HUD
        if (showCrosshairCoords || hardwareConfig.showPerformanceHud) {
            val pt = state.snapResult?.point ?: state.cursorWorld ?: displayViewport.centerWorld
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
                            text = "${state.activeTool.displayName} • Zoom ${displayViewport.zoomPercentage()}%",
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

        // Top-right Floating Navigation & Zoom Controls Pill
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
                    icon = Icons.Default.Add,
                    desc = "Zoom In",
                    active = false,
                    tag = "nav_zoom_in_btn",
                    onClick = onZoomIn
                )
                NavToolButton(
                    icon = Icons.Default.Remove,
                    desc = "Zoom Out",
                    active = false,
                    tag = "nav_zoom_out_btn",
                    onClick = onZoomOut
                )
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

        // Live Dimension / Measurement Readout Card in the viewport
        val m = state.measurement
        if (m != null) {
            Surface(
                color = Color(0xEA131B26),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp)
                    .border(1.dp, CadCyan.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                    .testTag("viewport_measurement_card")
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.CenterFocusStrong, contentDescription = null, tint = CadCyan)
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(m.title, style = MaterialTheme.typography.labelMedium, color = Color(0xFF9FB0C7))
                        Text(
                            m.primaryValue,
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.titleMedium,
                            color = CadCyan
                        )
                        if (m.secondaryDetails.isNotEmpty()) {
                            Text(
                                m.secondaryDetails,
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFECF2F8)
                            )
                        }
                    }
                    IconButton(
                        onClick = onClearMeasurement,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("dismiss_measurement_btn")
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Clear measurement readout",
                            tint = Color(0xFF9FB0C7),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        } else if (state.activeTool is ActiveTool.Dimensioning) {
            val hint = when (state.session.collectedPoints.size) {
                0 -> "Dimensioning Tool: Tap a line to measure length or tap first point"
                1 -> "Dimensioning Tool: Tap second point to calculate distance"
                else -> "Dimensioning Tool: Tap canvas to place dimension line (or Done)"
            }
            Surface(
                color = Color(0xDC131B26),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp)
                    .border(1.dp, CadAmber.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                    .testTag("dimensioning_hint_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Straighten, contentDescription = null, tint = CadAmber, modifier = Modifier.size(16.dp))
                    Text(hint, style = MaterialTheme.typography.labelSmall, color = Color(0xFFECF2F8))
                }
            }
        }

        // Mobile Touch OSNAP Lock & Overlapping Candidate Cycle HUD
        val activeSnapTarget = state.lockedSnap ?: state.snapResult
        val isTouchDrafting = state.activeTool is ActiveTool.Draw ||
            state.activeTool is ActiveTool.Dimensioning ||
            state.activeTool is ActiveTool.Dimension ||
            state.activeTool is ActiveTool.Measure ||
            (state.activeTool is ActiveTool.Modify && !state.activeTool.tool.isImmediateAction) ||
            state.session.draggingGrip != null
        val showTouchSnapHud = state.snapSettings.osnapEnabled &&
            isTouchDrafting &&
            (state.lockedSnap != null || activeSnapTarget?.osnapType != null || state.snapCandidates.size > 1)
        if (showTouchSnapHud) {
            val osnapColor = osnapAccentColor(activeSnapTarget?.osnapType, state.lockedSnap != null)
            val bottomOffsetDp = if (state.measurement != null || state.activeTool is ActiveTool.Dimensioning || isFullScreen) 84.dp else 12.dp
            Surface(
                color = Color(0xE8131B26),
                shape = RoundedCornerShape(14.dp),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 10.dp, bottom = bottomOffsetDp)
                    .border(1.dp, osnapColor.copy(alpha = 0.78f), RoundedCornerShape(14.dp))
                    .testTag("touch_snap_hud")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
                ) {
                    val snapCode = activeSnapTarget?.osnapType?.shortCode ?: "SNAP"
                    val countTag = if (state.snapCandidates.size > 1) " (${state.snapCandidates.size})" else ""
                    Text(
                        text = if (state.lockedSnap != null) "LOCKED $snapCode" else "$snapCode$countTag",
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelSmall,
                        color = osnapColor
                    )
                    IconButton(
                        onClick = onToggleSnapLock,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .testTag("snap_lock_btn")
                    ) {
                        Icon(
                            imageVector = if (state.lockedSnap != null) Icons.Default.Lock else Icons.Default.LockOpen,
                            contentDescription = if (state.lockedSnap != null) "Unlock snap target" else "Lock snap target",
                            tint = if (state.lockedSnap != null) osnapColor else Color(0xFFECF2F8),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (state.snapCandidates.size > 1) {
                        IconButton(
                            onClick = onCycleSnapCandidate,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(40.dp)
                                .testTag("snap_cycle_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.SwapHoriz,
                                contentDescription = "Cycle overlapping snap targets",
                                tint = CadCyan,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Interactive Tappable Dynamic Input HUD & Inline Coordinate Editor
        val anchor = state.activeDynamicAnchor
        if (state.snapSettings.dynamicInput && anchor != null) {
            val curPt = state.lockedSnap?.point ?: state.snapResult?.point ?: state.cursorWorld ?: anchor
            val liveDist = anchor.distanceTo(curPt)
            val liveAng = (curPt - anchor).angleDeg()
            val liveDelta = curPt - anchor
            val dynBottomOffsetDp = if (state.measurement != null || state.activeTool is ActiveTool.Dimensioning || isFullScreen) 84.dp else 12.dp

            if (state.showDynamicInputEditor) {
                DynamicInputQuickEditorCard(
                    initialDist = liveDist,
                    initialAngleDeg = liveAng,
                    initialDx = liveDelta.x,
                    initialDy = liveDelta.y,
                    unitLabel = state.document.units.shortLabel,
                    tool = state.activeTool,
                    isGripStretch = state.armedGripStretch != null,
                    onSubmit = onSubmitDynamicInput,
                    onCancel = onDismissDynamicInputEditor,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            } else {
                val distStr = CadFormatter.formatLength(
                    liveDist,
                    state.document.units,
                    state.document.unitFormat,
                    state.document.dimensionStyle.decimalPrecision.coerceIn(0, 2),
                    includeUnitSuffix = true
                )
                Surface(
                    color = Color(0xEB101824),
                    shape = RoundedCornerShape(14.dp),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 10.dp, bottom = dynBottomOffsetDp)
                        .minimumInteractiveComponentSize()
                        .border(1.dp, CadCyan.copy(alpha = 0.85f), RoundedCornerShape(14.dp))
                        .clickable { onOpenDynamicInputEditor() }
                        .testTag("canvas_dynamic_input_hud")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = String.format(Locale.US, "L: %s  ∠%.1f°", distStr, liveAng),
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.labelMedium,
                            color = CadCyan
                        )
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Enter exact length and angle",
                            tint = CadAmber,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Floating Grip Tap / Long-Press Quick Action Menu
        val gripMenu = state.gripQuickMenuTarget
        if (gripMenu != null) {
            val gripScreen = displayViewport.worldToScreen(gripMenu.worldPos)
            val estMenuWidthPx = with(density) { 296.dp.toPx() }
            val estMenuHeightPx = with(density) { 104.dp.toPx() }
            val menuX = (gripScreen.x - estMenuWidthPx / 2f).coerceIn(8f, (containerWidthPx - estMenuWidthPx - 8f).coerceAtLeast(8f))
            val aboveY = gripScreen.y - estMenuHeightPx - with(density) { 22.dp.toPx() }
            val menuY = if (aboveY >= 12f) aboveY else (gripScreen.y + with(density) { 24.dp.toPx() }).coerceAtMost((containerHeightPx - estMenuHeightPx - 12f).coerceAtLeast(12f))

            Surface(
                color = Color(0xF0121B28),
                shape = RoundedCornerShape(14.dp),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .offset { IntOffset(menuX.roundToInt(), menuY.roundToInt()) }
                    .widthIn(max = 310.dp)
                    .border(1.5.dp, CadAmber.copy(alpha = 0.85f), RoundedCornerShape(14.dp))
                    .testTag("grip_quick_menu")
            ) {
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "GRIP ACTIONS (${gripMenu.entityLayer})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = CadAmber
                        )
                        IconButton(
                            onClick = onDismissGripMenu,
                            modifier = Modifier.size(32.dp).testTag("grip_action_close")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close grip menu", tint = Color(0xFF9FB0C7), modifier = Modifier.size(16.dp))
                        }
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GripActionPill("Stretch", Icons.Default.OpenWith, CadCyan, "grip_action_stretch") {
                            onGripStretch(gripMenu.entityId, gripMenu.gripIndex)
                        }
                        GripActionPill("Move", Icons.Default.PanTool, Color(0xFFECF2F8), "grip_action_move") {
                            onGripModify(ModifyTool.MOVE, gripMenu.worldPos, gripMenu.entityId)
                        }
                        GripActionPill("Copy", Icons.Default.ContentCopy, Color(0xFFECF2F8), "grip_action_copy") {
                            onGripModify(ModifyTool.COPY, gripMenu.worldPos, gripMenu.entityId)
                        }
                        GripActionPill("Rotate", Icons.AutoMirrored.Filled.RotateRight, Color(0xFFECF2F8), "grip_action_rotate") {
                            onGripModify(ModifyTool.ROTATE, gripMenu.worldPos, gripMenu.entityId)
                        }
                        GripActionPill("Scale", Icons.Default.ZoomOutMap, Color(0xFFECF2F8), "grip_action_scale") {
                            onGripModify(ModifyTool.SCALE, gripMenu.worldPos, gripMenu.entityId)
                        }
                        GripActionPill("Erase", Icons.Default.Delete, Color(0xFFFF6B6B), "grip_action_erase") {
                            onGripModify(ModifyTool.ERASE, gripMenu.worldPos, gripMenu.entityId)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GripActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        color = Color(0xFF1B2738),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .border(1.dp, Color(0xFF334763), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = tint)
        }
    }
}

@Composable
private fun DynamicInputQuickEditorCard(
    initialDist: Double,
    initialAngleDeg: Double,
    initialDx: Double,
    initialDy: Double,
    unitLabel: String,
    tool: ActiveTool,
    isGripStretch: Boolean,
    onSubmit: (Double?, Double?, Double?, Double?) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    var polarMode by remember { mutableStateOf(true) }
    var primaryText by remember {
        mutableStateOf(
            if (tool is ActiveTool.Modify && tool.tool == ModifyTool.SCALE) "2.0"
            else String.format(Locale.US, "%.2f", initialDist.coerceAtLeast(0.0))
        )
    }
    var secondaryText by remember {
        mutableStateOf(String.format(Locale.US, "%.1f", initialAngleDeg))
    }

    val isRotate = tool is ActiveTool.Modify && tool.tool == ModifyTool.ROTATE && !isGripStretch
    val isScale = tool is ActiveTool.Modify && tool.tool == ModifyTool.SCALE && !isGripStretch

    Dialog(onDismissRequest = onCancel) {
        Surface(
            color = Color(0xF5111A26),
            shape = RoundedCornerShape(16.dp),
            shadowElevation = 12.dp,
            modifier = modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp)
                .border(1.5.dp, CadCyan.copy(alpha = 0.85f), RoundedCornerShape(16.dp))
                .testTag("dynamic_input_editor")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isGripStretch) "Precision Grip Stretch" else "Dynamic Input — ${tool.displayName}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = CadCyan
                    )
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier.size(36.dp).testTag("dynamic_input_cancel_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close dynamic input", tint = Color(0xFF9FB0C7), modifier = Modifier.size(18.dp))
                    }
                }

                if (!isRotate && !isScale) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = polarMode,
                            onClick = {
                                polarMode = true
                                primaryText = String.format(Locale.US, "%.2f", initialDist)
                                secondaryText = String.format(Locale.US, "%.1f", initialAngleDeg)
                            },
                            label = { Text("Polar (L / ∠)", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("dynamic_input_mode_polar")
                        )
                        FilterChip(
                            selected = !polarMode,
                            onClick = {
                                polarMode = false
                                primaryText = String.format(Locale.US, "%.2f", initialDx)
                                secondaryText = String.format(Locale.US, "%.2f", initialDy)
                            },
                            label = { Text("Delta (ΔX / ΔY)", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("dynamic_input_mode_delta")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!isRotate) {
                        OutlinedTextField(
                            value = primaryText,
                            onValueChange = { primaryText = it },
                            singleLine = true,
                            label = {
                                Text(
                                    when {
                                        isScale -> "Scale Factor"
                                        polarMode -> "Length ($unitLabel)"
                                        else -> "ΔX ($unitLabel)"
                                    },
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f).testTag("dynamic_input_primary_field")
                        )
                    }
                    if (!isScale) {
                        OutlinedTextField(
                            value = secondaryText,
                            onValueChange = { secondaryText = it },
                            singleLine = true,
                            label = {
                                Text(
                                    if (polarMode || isRotate) "Angle (°)" else "ΔY ($unitLabel)",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f).testTag("dynamic_input_secondary_field")
                        )
                    }
                }

                if (polarMode && !isScale) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("0", "45", "90", "135", "180", "270").forEach { preset ->
                            Surface(
                                color = Color(0xFF1D2B3E),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .clickable { secondaryText = preset }
                                    .border(1.dp, Color(0xFF334763), RoundedCornerShape(8.dp))
                            ) {
                                Text(
                                    text = "$preset°",
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CadAmber,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onCancel) {
                        Text("Cancel", color = Color(0xFF9FB0C7))
                    }
                    Spacer(Modifier.size(8.dp))
                    Button(
                        onClick = {
                            val v1 = primaryText.trim().toDoubleOrNull()
                            val v2 = secondaryText.trim().toDoubleOrNull()
                            when {
                                isRotate -> onSubmit(null, v2, null, null)
                                isScale -> onSubmit(v1, null, null, null)
                                polarMode -> onSubmit(v1, v2, null, null)
                                else -> onSubmit(null, null, v1, v2)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CadCyan, contentColor = Color(0xFF0A121D)),
                        modifier = Modifier.testTag("dynamic_input_apply_btn")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Apply", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun osnapAccentColor(type: OsnapType?, isLocked: Boolean): Color {
    return when (type) {
        OsnapType.ENDPOINT -> CadEmerald
        OsnapType.MIDPOINT -> CadCyan
        OsnapType.INTERSECTION -> CadAmber
        null -> if (isLocked) CadEmerald else CadCyan
        else -> Color(0xFF64B5F6)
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
