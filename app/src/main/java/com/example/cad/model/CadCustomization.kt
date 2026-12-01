package com.example.cad.model

/**
 * Pure-Kotlin customizable hardware acceleration, touch gestures, keyboard shortcuts,
 * tool visibility/ordering/renaming, and user macro commands shared across Android & Windows Desktop.
 */

enum class TouchDoubleTapAction(val label: String) {
    ZOOM_EXTENTS("Zoom Extents"),
    FINISH_TOOL("Finish Shape / Done"),
    REPEAT_LAST_CMD("Repeat Last Command"),
    TOGGLE_PAN("Toggle Pan Mode"),
    OPEN_PROPERTIES("Open Properties"),
    NONE("Disabled")
}

enum class TouchLongPressAction(val label: String) {
    CONTEXT_MENU("Quick CAD Menu"),
    REPEAT_LAST_CMD("Repeat Last Command"),
    FINISH_TOOL("Finish Shape / Done"),
    CANCEL_TOOL("Cancel Tool (Esc)"),
    ZOOM_EXTENTS("Zoom Extents"),
    NONE("Disabled")
}

enum class TwoFingerTapAction(val label: String) {
    UNDO("Undo Last Action"),
    ZOOM_EXTENTS("Zoom Extents"),
    TOGGLE_OSNAP("Toggle OSNAP"),
    FINISH_TOOL("Finish Shape / Done"),
    NONE("Disabled")
}

enum class ThreeFingerTapAction(val label: String) {
    REDO("Redo Action"),
    FULL_SCREEN("Toggle Full Screen"),
    PLOT_PREVIEW("Plot Preview"),
    NONE("Disabled")
}

data class HardwareAccelConfig(
    val gpuAcceleratedCanvas: Boolean = true,
    val gpuFrameCaching: Boolean = true,
    val antiAliasingEnabled: Boolean = true,
    val autoLodOptimization: Boolean = true,
    val lodThresholdEntities: Int = 1500,
    val showPerformanceHud: Boolean = true
)

data class TouchGestureConfig(
    val pinchZoomSensitivity: Float = 1.0f,
    val panSensitivity: Float = 1.0f,
    val inertialFlingEnabled: Boolean = true,
    val oneFingerPanInSelectMode: Boolean = false,
    val touchLoupeEnabled: Boolean = true,
    val doubleTapAction: TouchDoubleTapAction = TouchDoubleTapAction.ZOOM_EXTENTS,
    val longPressAction: TouchLongPressAction = TouchLongPressAction.CONTEXT_MENU,
    val twoFingerTapAction: TwoFingerTapAction = TwoFingerTapAction.UNDO,
    val threeFingerTapAction: ThreeFingerTapAction = ThreeFingerTapAction.REDO
)

data class ShortcutBinding(
    val actionId: String,
    val label: String,
    val keyCodeName: String,
    val ctrl: Boolean = false,
    val shift: Boolean = false,
    val alt: Boolean = false
) {
    fun matches(key: String, ctrlDown: Boolean, shiftDown: Boolean, altDown: Boolean): Boolean {
        if (keyCodeName.isBlank()) return false
        return keyCodeName.equals(key, ignoreCase = true) &&
            ctrl == ctrlDown &&
            shift == shiftDown &&
            alt == altDown
    }

    fun displayCombo(): String {
        if (keyCodeName.isBlank()) return "Unbound"
        val parts = mutableListOf<String>()
        if (ctrl) parts.add("Ctrl")
        if (shift) parts.add("Shift")
        if (alt) parts.add("Alt")
        parts.add(keyCodeName.uppercase())
        return parts.joinToString("+")
    }
}

data class CustomToolPreference(
    val toolId: String,
    val defaultLabel: String,
    val commandTrigger: String,
    val category: String,
    val customLabel: String? = null,
    val visible: Boolean = true,
    val pinnedQuickAccess: Boolean = false,
    val sortOrder: Int = 0
) {
    val effectiveLabel: String get() = customLabel?.takeIf { it.isNotBlank() } ?: defaultLabel
}

data class CustomCommandAlias(
    val alias: String,
    val targetCommand: String,
    val description: String = "",
    val pinnedQuickAccess: Boolean = false
)

data class WorkspaceCustomizationConfig(
    val hardwareAccel: HardwareAccelConfig = HardwareAccelConfig(),
    val touchGestures: TouchGestureConfig = TouchGestureConfig(),
    val shortcuts: List<ShortcutBinding> = defaultShortcuts(),
    val toolPrefs: List<CustomToolPreference> = defaultToolPrefs(),
    val customAliases: List<CustomCommandAlias> = defaultCustomAliases(),
    val showQuickAccessBar: Boolean = true
) {
    fun toolPref(toolId: String): CustomToolPreference? =
        toolPrefs.firstOrNull { it.toolId.equals(toolId, ignoreCase = true) }

    fun pinnedTools(): List<CustomToolPreference> =
        toolPrefs.filter { it.visible && it.pinnedQuickAccess }.sortedBy { it.sortOrder }

    fun orderedToolsForCategory(category: String): List<CustomToolPreference> =
        toolPrefs.filter { it.category == category && it.visible }.sortedBy { it.sortOrder }

    fun findMatchingShortcut(key: String, ctrl: Boolean, shift: Boolean, alt: Boolean): ShortcutBinding? =
        shortcuts.firstOrNull { it.matches(key, ctrl, shift, alt) }

    fun encode(): String {
        val sb = StringBuilder()
        sb.append("HW|")
            .append(hardwareAccel.gpuAcceleratedCanvas).append('|')
            .append(hardwareAccel.gpuFrameCaching).append('|')
            .append(hardwareAccel.antiAliasingEnabled).append('|')
            .append(hardwareAccel.autoLodOptimization).append('|')
            .append(hardwareAccel.lodThresholdEntities).append('|')
            .append(hardwareAccel.showPerformanceHud).append('\n')

        sb.append("TOUCH|")
            .append(touchGestures.pinchZoomSensitivity).append('|')
            .append(touchGestures.panSensitivity).append('|')
            .append(touchGestures.inertialFlingEnabled).append('|')
            .append(touchGestures.oneFingerPanInSelectMode).append('|')
            .append(touchGestures.touchLoupeEnabled).append('|')
            .append(touchGestures.doubleTapAction.name).append('|')
            .append(touchGestures.longPressAction.name).append('|')
            .append(touchGestures.twoFingerTapAction.name).append('|')
            .append(touchGestures.threeFingerTapAction.name).append('\n')

        sb.append("QAB|").append(showQuickAccessBar).append('\n')

        for (s in shortcuts) {
            sb.append("KEY|")
                .append(esc(s.actionId)).append('|')
                .append(esc(s.label)).append('|')
                .append(esc(s.keyCodeName)).append('|')
                .append(s.ctrl).append('|')
                .append(s.shift).append('|')
                .append(s.alt).append('\n')
        }
        for (t in toolPrefs) {
            sb.append("TOOL|")
                .append(esc(t.toolId)).append('|')
                .append(esc(t.defaultLabel)).append('|')
                .append(esc(t.commandTrigger)).append('|')
                .append(esc(t.category)).append('|')
                .append(esc(t.customLabel ?: "")).append('|')
                .append(t.visible).append('|')
                .append(t.pinnedQuickAccess).append('|')
                .append(t.sortOrder).append('\n')
        }
        for (a in customAliases) {
            sb.append("ALIAS|")
                .append(esc(a.alias)).append('|')
                .append(esc(a.targetCommand)).append('|')
                .append(esc(a.description)).append('|')
                .append(a.pinnedQuickAccess).append('\n')
        }
        return sb.toString()
    }

    companion object {
        private fun esc(s: String): String =
            s.replace("\\", "\\\\").replace("|", "\\p").replace("\n", "\\n")

        private fun unesc(s: String): String {
            val out = StringBuilder(s.length)
            var i = 0
            while (i < s.length) {
                if (s[i] == '\\' && i + 1 < s.length) {
                    when (s[i + 1]) {
                        'p' -> { out.append('|'); i += 2; continue }
                        'n' -> { out.append('\n'); i += 2; continue }
                        '\\' -> { out.append('\\'); i += 2; continue }
                    }
                }
                out.append(s[i])
                i++
            }
            return out.toString()
        }

        fun decode(raw: String?): WorkspaceCustomizationConfig {
            if (raw.isNullOrBlank()) return WorkspaceCustomizationConfig()
            var hw = HardwareAccelConfig()
            var touch = TouchGestureConfig()
            var showQab = true
            val decodedShortcuts = mutableListOf<ShortcutBinding>()
            val decodedTools = mutableListOf<CustomToolPreference>()
            val decodedAliases = mutableListOf<CustomCommandAlias>()
            var sawAliasesSection = false

            for (line in raw.lines()) {
                if (line.isBlank()) continue
                val parts = line.split('|')
                when (parts.firstOrNull()) {
                    "HW" -> if (parts.size >= 7) {
                        hw = HardwareAccelConfig(
                            gpuAcceleratedCanvas = parts[1].toBooleanStrictOrNull() ?: true,
                            gpuFrameCaching = parts[2].toBooleanStrictOrNull() ?: true,
                            antiAliasingEnabled = parts[3].toBooleanStrictOrNull() ?: true,
                            autoLodOptimization = parts[4].toBooleanStrictOrNull() ?: true,
                            lodThresholdEntities = parts[5].toIntOrNull()?.coerceIn(250, 10000) ?: 1500,
                            showPerformanceHud = parts[6].toBooleanStrictOrNull() ?: true
                        )
                    }
                    "TOUCH" -> if (parts.size >= 10) {
                        touch = TouchGestureConfig(
                            pinchZoomSensitivity = parts[1].toFloatOrNull()?.coerceIn(0.4f, 2.5f) ?: 1.0f,
                            panSensitivity = parts[2].toFloatOrNull()?.coerceIn(0.4f, 2.5f) ?: 1.0f,
                            inertialFlingEnabled = parts[3].toBooleanStrictOrNull() ?: true,
                            oneFingerPanInSelectMode = parts[4].toBooleanStrictOrNull() ?: false,
                            touchLoupeEnabled = parts[5].toBooleanStrictOrNull() ?: true,
                            doubleTapAction = runCatching { TouchDoubleTapAction.valueOf(parts[6]) }.getOrDefault(TouchDoubleTapAction.ZOOM_EXTENTS),
                            longPressAction = runCatching { TouchLongPressAction.valueOf(parts[7]) }.getOrDefault(TouchLongPressAction.CONTEXT_MENU),
                            twoFingerTapAction = runCatching { TwoFingerTapAction.valueOf(parts[8]) }.getOrDefault(TwoFingerTapAction.UNDO),
                            threeFingerTapAction = runCatching { ThreeFingerTapAction.valueOf(parts[9]) }.getOrDefault(ThreeFingerTapAction.REDO)
                        )
                    }
                    "QAB" -> if (parts.size >= 2) {
                        showQab = parts[1].toBooleanStrictOrNull() ?: true
                    }
                    "KEY" -> if (parts.size >= 7) {
                        decodedShortcuts.add(
                            ShortcutBinding(
                                actionId = unesc(parts[1]),
                                label = unesc(parts[2]),
                                keyCodeName = unesc(parts[3]),
                                ctrl = parts[4].toBooleanStrictOrNull() ?: false,
                                shift = parts[5].toBooleanStrictOrNull() ?: false,
                                alt = parts[6].toBooleanStrictOrNull() ?: false
                            )
                        )
                    }
                    "TOOL" -> if (parts.size >= 9) {
                        decodedTools.add(
                            CustomToolPreference(
                                toolId = unesc(parts[1]),
                                defaultLabel = unesc(parts[2]),
                                commandTrigger = unesc(parts[3]),
                                category = unesc(parts[4]),
                                customLabel = unesc(parts[5]).takeIf { it.isNotBlank() },
                                visible = parts[6].toBooleanStrictOrNull() ?: true,
                                pinnedQuickAccess = parts[7].toBooleanStrictOrNull() ?: false,
                                sortOrder = parts[8].toIntOrNull() ?: 0
                            )
                        )
                    }
                    "ALIAS" -> if (parts.size >= 5) {
                        sawAliasesSection = true
                        decodedAliases.add(
                            CustomCommandAlias(
                                alias = unesc(parts[1]).uppercase(),
                                targetCommand = unesc(parts[2]),
                                description = unesc(parts[3]),
                                pinnedQuickAccess = parts[4].toBooleanStrictOrNull() ?: false
                            )
                        )
                    }
                }
            }

            // Merge with defaults so newly introduced tools/shortcuts in future versions still exist
            val mergedShortcuts = defaultShortcuts().map { def ->
                decodedShortcuts.firstOrNull { it.actionId == def.actionId } ?: def
            } + decodedShortcuts.filter { dec -> defaultShortcuts().none { it.actionId == dec.actionId } }

            val mergedTools = defaultToolPrefs().map { def ->
                decodedTools.firstOrNull { it.toolId == def.toolId } ?: def
            } + decodedTools.filter { dec -> defaultToolPrefs().none { it.toolId == dec.toolId } }

            return WorkspaceCustomizationConfig(
                hardwareAccel = hw,
                touchGestures = touch,
                shortcuts = mergedShortcuts,
                toolPrefs = mergedTools,
                customAliases = if (sawAliasesSection) decodedAliases else defaultCustomAliases(),
                showQuickAccessBar = showQab
            )
        }

        fun defaultShortcuts(): List<ShortcutBinding> = listOf(
            ShortcutBinding("act:UNDO", "Undo", "Z", ctrl = true),
            ShortcutBinding("act:REDO", "Redo", "Y", ctrl = true),
            ShortcutBinding("act:SAVE", "Save Drawing", "S", ctrl = true),
            ShortcutBinding("act:SELECT_ALL", "Select All", "A", ctrl = true),
            ShortcutBinding("act:ERASE", "Erase Selected", "DEL"),
            ShortcutBinding("act:CANCEL", "Cancel / Esc", "ESC"),
            ShortcutBinding("act:FINISH", "Finish / Enter", "ENTER"),
            ShortcutBinding("act:REPEAT_LAST", "Repeat Last Command", "SPACE"),
            ShortcutBinding("act:OSNAP", "Toggle OSNAP", "F3"),
            ShortcutBinding("act:GRID", "Toggle Grid", "F7"),
            ShortcutBinding("act:ORTHO", "Toggle Ortho 90°", "F8"),
            ShortcutBinding("act:GRIDSNAP", "Toggle Grid Snap", "F9"),
            ShortcutBinding("act:POLAR", "Toggle Polar Tracking", "F10"),
            ShortcutBinding("act:FULLSCREEN", "Toggle Full Screen", "F11"),
            ShortcutBinding("act:OTRACK", "Toggle Object Snap Tracking", "F12"),
            ShortcutBinding("act:LWT", "Toggle Lineweight Display", "W", ctrl = true, shift = true),
            ShortcutBinding("act:CUT_CLIP", "Cut Selected", "X", ctrl = true),
            ShortcutBinding("act:COPY_CLIP", "Copy Selected", "C", ctrl = true),
            ShortcutBinding("act:PASTE_CLIP", "Paste Clipboard", "V", ctrl = true),
            ShortcutBinding("act:PLOT_PREVIEW", "Plot Preview", "P", ctrl = true),
            ShortcutBinding("act:ZOOM_EXTENTS", "Zoom Extents", "E", ctrl = true),
            ShortcutBinding("tool:DRAW:LINE", "Draw Line", "L", ctrl = true),
            ShortcutBinding("tool:DRAW:POLYLINE", "Draw Polyline", "P", shift = true),
            ShortcutBinding("tool:DRAW:CIRCLE", "Draw Circle", "C", ctrl = true, shift = true),
            ShortcutBinding("tool:DRAW:RECTANGLE", "Draw Rectangle", "R", ctrl = true),
            ShortcutBinding("tool:DRAW:TEXT", "Place Text", "T", ctrl = true),
            ShortcutBinding("tool:MOD:MOVE", "Move Tool", "M", ctrl = true),
            ShortcutBinding("tool:MOD:COPY", "Copy Tool", "D", ctrl = true),
            ShortcutBinding("tool:MOD:ROTATE", "Rotate Tool", "R", shift = true),
            ShortcutBinding("tool:DIM:DIMLINEAR", "Linear Dimension", "D", shift = true),
            ShortcutBinding("dlg:LAYERS", "Layer Properties Manager", "L", alt = true),
            ShortcutBinding("dlg:DSETTINGS", "Drafting Settings (OSNAP/Grid)", "G", ctrl = true),
            ShortcutBinding("dlg:TEXTSTYLE", "Text Styles", "T", alt = true),
            ShortcutBinding("dlg:DIMSTYLE", "Dimension Styles", "M", alt = true),
            ShortcutBinding("dlg:UNITS", "Unit Settings", "U", alt = true),
            ShortcutBinding("dlg:BLOCKS", "Blocks Manager", "B", alt = true),
            ShortcutBinding("dlg:EXPLORER", "Drawing Explorer", "E", alt = true),
            ShortcutBinding("dlg:DESIGNPROPS", "Design Properties", "P", alt = true),
            ShortcutBinding("dlg:CUSTOMIZE", "Customize Tools & Shortcuts (CUI)", "K", ctrl = true)
        )

        fun defaultToolPrefs(): List<CustomToolPreference> {
            val out = mutableListOf<CustomToolPreference>()
            var order = 0
            val pinnedDefaults = setOf("DRAW:LINE", "DRAW:PLINE", "DRAW:RECTANGLE", "DRAW:CIRCLE", "DRAW:TEXT", "MOD:MOVE", "MOD:COPY", "MOD:TRIM", "DIM:DIMENSION", "DIM:DIMLINEAR", "MEAS:DIST")

            val drawDefs = listOf(
                "LINE" to "Line", "PLINE" to "Polyline", "TRIANGLE" to "Triangle",
                "RECTANGLE" to "Rectangle", "CIRCLE" to "Circle", "POLYGON" to "Polygon",
                "ARC" to "Arc", "ELLIPSE" to "Ellipse", "SPLINE" to "Spline",
                "TEXT" to "Text", "POINT" to "Point", "RAY" to "Ray", "XLINE" to "XLine",
                "MLINE" to "Multiline", "HATCH" to "Hatch", "BOUNDARY" to "Boundary",
                "MTEXT" to "Multiline Text", "BLOCK" to "Block", "INSERT" to "Insert Block"
            )
            for ((cmd, lbl) in drawDefs) {
                val id = "DRAW:$cmd"
                out.add(CustomToolPreference(id, lbl, cmd, "DRAW", pinnedQuickAccess = id in pinnedDefaults, sortOrder = order++))
            }

            val modDefs = listOf(
                "MOVE" to "Move", "COPY" to "Copy", "ROTATE" to "Rotate", "MIRROR" to "Mirror",
                "OFFSET" to "Offset", "TRIM" to "Trim", "EXTEND" to "Extend", "STRETCH" to "Stretch",
                "FILLET" to "Fillet", "CHAMFER" to "Chamfer", "SCALE" to "Scale", "ARRAY" to "Array",
                "EXPLODE" to "Explode", "JOIN" to "Join", "BREAK" to "Break", "ERASE" to "Erase",
                "DELETE" to "Delete", "UNDO" to "Undo", "REDO" to "Redo",
                "ALIGN" to "Align", "LENGTHEN" to "Lengthen"
            )
            for ((cmd, lbl) in modDefs) {
                val id = "MOD:$cmd"
                out.add(CustomToolPreference(id, lbl, cmd, "MODIFY", pinnedQuickAccess = id in pinnedDefaults, sortOrder = order++))
            }

            val dimDefs = listOf(
                "DIMENSION" to "Dimension", "DIMLINEAR" to "Linear", "DIMALIGNED" to "Aligned", "DIMANGULAR" to "Angular",
                "DIMRADIUS" to "Radius", "DIMDIAMETER" to "Diameter", "DIMARC" to "Arc Length",
                "DIMCONTINUE" to "Continue", "DIMBASELINE" to "Baseline", "DIMORDINATE" to "Ordinate",
                "LEADER" to "Leader", "MLEADER" to "Multileader"
            )
            for ((cmd, lbl) in dimDefs) {
                val id = "DIM:$cmd"
                val trigger = if (cmd == "DIMENSION") "DIM" else cmd
                out.add(CustomToolPreference(id, lbl, trigger, "DIMENSION", pinnedQuickAccess = id in pinnedDefaults, sortOrder = order++))
            }

            val measDefs = listOf(
                "DIST" to "Distance", "AREA" to "Area", "PERIMETER" to "Perimeter",
                "MRADIUS" to "Radius", "MDIAMETER" to "Diameter", "MANGLE" to "Angle", "ID" to "Coordinate"
            )
            for ((cmd, lbl) in measDefs) {
                val id = "MEAS:$cmd"
                out.add(CustomToolPreference(id, lbl, cmd, "MEASURE", pinnedQuickAccess = id in pinnedDefaults, sortOrder = order++))
            }
            return out
        }

        fun defaultCustomAliases(): List<CustomCommandAlias> = listOf(
            CustomCommandAlias("BOX50", "REC;0,0;50,50;ZE", "Draw 50x50 Box & Zoom Fit", pinnedQuickAccess = true),
            CustomCommandAlias("FRAME100", "REC;0,0;100,60;ZE", "100x60 Title Sheet Frame", pinnedQuickAccess = false),
            CustomCommandAlias("CUI", "CUSTOMIZE", "Open Tool/Shortcut Customizer", pinnedQuickAccess = false)
        )
    }
}
