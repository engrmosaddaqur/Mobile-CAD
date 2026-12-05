package com.example.desktop

import com.example.cad.geometry.CadFormatter
import com.example.cad.geometry.GeometryEngine
import com.example.cad.io.ExportBackgroundMode
import com.example.cad.io.ExportColorMode
import com.example.cad.io.ExportConfig
import com.example.cad.io.ExportFormat
import com.example.cad.io.ExportOrientation
import com.example.cad.io.ExportPaperSize
import com.example.cad.io.ExportResolutionPreset
import com.example.cad.io.ExportScalePreset
import com.example.cad.model.AciColors
import com.example.cad.model.CadAngleFormat
import com.example.cad.model.CadDocument
import com.example.cad.model.CadGridStyle
import com.example.cad.model.CadLayer
import com.example.cad.model.CadLineType
import com.example.cad.model.CadTextAlignment
import com.example.cad.model.CadTextFont
import com.example.cad.model.CadTextStyle
import com.example.cad.model.CadUnitFormat
import com.example.cad.model.CadUnits
import com.example.cad.model.CanvasBackgroundTheme
import com.example.cad.model.CustomCommandAlias
import com.example.cad.model.CustomToolPreference
import com.example.cad.model.DimArrowStyle
import com.example.cad.model.DimensionStyle
import com.example.cad.model.DimensionTextPosition
import com.example.cad.model.OsnapType
import com.example.cad.model.ShortcutBinding
import com.example.cad.model.SnapSettings
import com.example.cad.model.WorkspaceCustomizationConfig
import com.example.cad.render.PreviewGeometry
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Component
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.GridLayout
import java.awt.Insets
import java.awt.Point
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.print.Printable
import java.awt.print.PrinterJob
import java.io.File
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.DefaultListModel
import javax.swing.JButton
import javax.swing.JCheckBox
import javax.swing.JComboBox
import javax.swing.JComponent
import javax.swing.JDialog
import javax.swing.JFileChooser
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JList
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JSlider
import javax.swing.JSpinner
import javax.swing.JTabbedPane
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.ListCellRenderer
import javax.swing.ListSelectionModel
import javax.swing.SpinnerNumberModel
import javax.swing.SwingConstants
import javax.swing.filechooser.FileNameExtensionFilter

internal object DesktopTheme {
    val BG_BASE = Color(0x0D, 0x13, 0x1C)
    val BG_PANEL = Color(0x14, 0x1D, 0x29)
    val BG_ELEVATED = Color(0x1B, 0x26, 0x36)
    val BORDER = Color(0x2A, 0x3A, 0x4E)
    val TEXT_PRIMARY = Color(0xEA, 0xF0, 0xF6)
    val TEXT_MUTED = Color(0x93, 0xA5, 0xBC)
    val ACCENT_CYAN = Color(0x00, 0xE5, 0xFF)
    val ACCENT_AMBER = Color(0xFF, 0xB3, 0x00)
    val ACCENT_GREEN = Color(0x00, 0xE6, 0x76)
    val ACCENT_RED = Color(0xFF, 0x52, 0x52)

    fun stylePanel(panel: JComponent, bg: Color = BG_PANEL) {
        panel.background = bg
        panel.foreground = TEXT_PRIMARY
    }

    fun label(text: String, muted: Boolean = false, bold: Boolean = false): JLabel {
        return JLabel(text).apply {
            foreground = if (muted) TEXT_MUTED else TEXT_PRIMARY
            if (bold) font = font.deriveFont(Font.BOLD)
        }
    }

    fun button(text: String, accent: Boolean = false): JButton {
        return JButton(text).apply {
            background = if (accent) Color(0x00, 0x5B, 0x6E) else BG_ELEVATED
            foreground = if (accent) ACCENT_CYAN else TEXT_PRIMARY
            border = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(if (accent) ACCENT_CYAN else BORDER, 1),
                BorderFactory.createEmptyBorder(5, 11, 5, 11)
            )
            isFocusPainted = false
        }
    }

    fun checkBox(text: String, selected: Boolean): JCheckBox {
        return JCheckBox(text, selected).apply {
            background = BG_PANEL
            foreground = TEXT_PRIMARY
            isFocusPainted = false
        }
    }

    fun textField(value: String, cols: Int = 14): JTextField {
        return JTextField(value, cols).apply {
            background = BG_BASE
            foreground = TEXT_PRIMARY
            caretColor = ACCENT_CYAN
            border = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER, 1),
                BorderFactory.createEmptyBorder(4, 6, 4, 6)
            )
        }
    }

    fun <T> comboBox(items: Array<T>, selected: T? = null): JComboBox<T> {
        return JComboBox(items).apply {
            background = BG_ELEVATED
            foreground = TEXT_PRIMARY
            if (selected != null) selectedItem = selected
        }
    }
}

data class PlaceTextInput(
    val text: String,
    val height: Double,
    val rotationDeg: Double,
    val styleName: String,
    val alignment: CadTextAlignment,
    val isMultiline: Boolean = false
)

data class InsertBlockInput(
    val blockName: String,
    val scale: Double,
    val rotationDeg: Double
)

data class HatchConfigInput(
    val patternName: String,
    val scale: Double,
    val angleDeg: Double,
    val solidFill: Boolean
)

object DesktopDialogs {

    fun showDraftingSettingsDialog(
        owner: JFrame,
        current: SnapSettings,
        onApply: (SnapSettings) -> Unit
    ) {
        val dlg = JDialog(owner, "Drafting Settings (DSETTINGS / OSNAP)", true)
        dlg.contentPane.background = DesktopTheme.BG_PANEL
        dlg.layout = BorderLayout(8, 8)

        val tabs = JTabbedPane().apply {
            background = DesktopTheme.BG_PANEL
            foreground = DesktopTheme.TEXT_PRIMARY
        }

        // Tab 1: Object Snap
        val osnapPanel = JPanel(BorderLayout(8, 8)).apply {
            DesktopTheme.stylePanel(this)
            border = BorderFactory.createEmptyBorder(12, 12, 12, 12)
        }
        val osnapEnabledCb = DesktopTheme.checkBox("Enable Running Object Snap (F3 / OSNAP)", current.osnapEnabled)
        val osnapGrid = JPanel(GridLayout(0, 2, 8, 8)).apply { DesktopTheme.stylePanel(this) }
        val osnapBoxes = OsnapType.entries.associateWith { type ->
            DesktopTheme.checkBox("${type.label} (${type.shortCode})", type in current.enabledOsnaps)
        }
        osnapBoxes.values.forEach { osnapGrid.add(it) }

        val osnapTop = JPanel(FlowLayout(FlowLayout.LEFT, 8, 4)).apply {
            DesktopTheme.stylePanel(this)
            add(osnapEnabledCb)
            add(DesktopTheme.button("Select All").apply {
                addActionListener { osnapBoxes.values.forEach { it.isSelected = true } }
            })
            add(DesktopTheme.button("Clear All").apply {
                addActionListener { osnapBoxes.values.forEach { it.isSelected = false } }
            })
        }
        val apertureSlider = JSlider(10, 56, current.snapAperturePx.toInt().coerceIn(10, 56)).apply {
            background = DesktopTheme.BG_PANEL
            foreground = DesktopTheme.TEXT_PRIMARY
            majorTickSpacing = 10
            paintTicks = true
            paintLabels = true
        }
        val apertureBox = JPanel(BorderLayout(8, 4)).apply {
            DesktopTheme.stylePanel(this)
            add(DesktopTheme.label("AutoSnap Aperture Box Size (px):"), BorderLayout.NORTH)
            add(apertureSlider, BorderLayout.CENTER)
        }
        osnapPanel.add(osnapTop, BorderLayout.NORTH)
        osnapPanel.add(osnapGrid, BorderLayout.CENTER)
        osnapPanel.add(apertureBox, BorderLayout.SOUTH)
        tabs.addTab("Object Snap", osnapPanel)

        // Tab 2: Snap & Grid
        val gridPanel = JPanel(GridBagLayout()).apply {
            DesktopTheme.stylePanel(this)
            border = BorderFactory.createEmptyBorder(12, 12, 12, 12)
        }
        val gridVisibleCb = DesktopTheme.checkBox("Display Grid (F7 / GRID)", current.gridVisible)
        val gridSnapCb = DesktopTheme.checkBox("Enable Grid Snap (F9)", current.gridSnapEnabled)
        val adaptiveGridCb = DesktopTheme.checkBox("Adaptive Grid (auto-subdivide on zoom)", current.adaptiveGrid)
        val gridXField = DesktopTheme.textField(current.effectiveGridX.toString(), 8)
        val gridYField = DesktopTheme.textField(current.effectiveGridY.toString(), 8)
        val snapXField = DesktopTheme.textField(current.effectiveSnapX.toString(), 8)
        val snapYField = DesktopTheme.textField(current.effectiveSnapY.toString(), 8)
        val majorEveryField = DesktopTheme.textField(current.majorLineEvery.toString(), 6)
        val gridStyleCombo = DesktopTheme.comboBox(CadGridStyle.entries.toTypedArray(), current.gridStyle)

        fun addRow(panel: JPanel, row: Int, label: String, comp: Component) {
            val gbc = GridBagConstraints().apply {
                insets = Insets(5, 6, 5, 6)
                anchor = GridBagConstraints.WEST
                fill = GridBagConstraints.HORIZONTAL
                gridy = row
            }
            gbc.gridx = 0; gbc.weightx = 0.45
            panel.add(DesktopTheme.label(label), gbc)
            gbc.gridx = 1; gbc.weightx = 0.55
            panel.add(comp, gbc)
        }

        addRow(gridPanel, 0, "Grid Display:", gridVisibleCb)
        addRow(gridPanel, 1, "Grid Snap:", gridSnapCb)
        addRow(gridPanel, 2, "Grid Style:", gridStyleCombo)
        addRow(gridPanel, 3, "Grid X Spacing:", gridXField)
        addRow(gridPanel, 4, "Grid Y Spacing:", gridYField)
        addRow(gridPanel, 5, "Snap X Spacing:", snapXField)
        addRow(gridPanel, 6, "Snap Y Spacing:", snapYField)
        addRow(gridPanel, 7, "Major Line Every (N):", majorEveryField)
        addRow(gridPanel, 8, "Zoom Behavior:", adaptiveGridCb)
        tabs.addTab("Snap & Grid", gridPanel)

        // Tab 3: Polar & Ortho
        val polarPanel = JPanel(GridBagLayout()).apply {
            DesktopTheme.stylePanel(this)
            border = BorderFactory.createEmptyBorder(12, 12, 12, 12)
        }
        val orthoCb = DesktopTheme.checkBox("Ortho Mode 90° Lock (F8 / ORTHO)", current.orthoMode)
        val polarCb = DesktopTheme.checkBox("Polar Tracking (F10 / POLAR)", current.polarTracking)
        val trackingCb = DesktopTheme.checkBox("Object Snap Tracking Guides (F11)", current.osnapTrackingEnabled)
        val dynInputCb = DesktopTheme.checkBox("Dynamic Input & Dimension Tooltip (F12)", current.dynamicInput)
        val polarIncCombo = DesktopTheme.comboBox(arrayOf(5.0, 10.0, 15.0, 22.5, 30.0, 45.0, 90.0), current.polarIncrementDeg)
        addRow(polarPanel, 0, "Orthogonal Lock:", orthoCb)
        addRow(polarPanel, 1, "Polar Guides:", polarCb)
        addRow(polarPanel, 2, "Polar Increment Angle (°):", polarIncCombo)
        addRow(polarPanel, 3, "Object Snap Tracking:", trackingCb)
        addRow(polarPanel, 4, "Dynamic HUD:", dynInputCb)
        tabs.addTab("Polar & Tracking", polarPanel)

        val footer = JPanel(FlowLayout(FlowLayout.RIGHT, 8, 8)).apply {
            DesktopTheme.stylePanel(this, DesktopTheme.BG_BASE)
            add(DesktopTheme.button("Cancel").apply { addActionListener { dlg.dispose() } })
            add(DesktopTheme.button("Apply Settings", accent = true).apply {
                addActionListener {
                    val gx = gridXField.text.toDoubleOrNull()?.coerceIn(0.05, 10000.0) ?: current.effectiveGridX
                    val gy = gridYField.text.toDoubleOrNull()?.coerceIn(0.05, 10000.0) ?: current.effectiveGridY
                    val sx = snapXField.text.toDoubleOrNull()?.coerceIn(0.05, 10000.0) ?: current.effectiveSnapX
                    val sy = snapYField.text.toDoubleOrNull()?.coerceIn(0.05, 10000.0) ?: current.effectiveSnapY
                    val maj = majorEveryField.text.toIntOrNull()?.coerceIn(2, 20) ?: current.majorLineEvery
                    val enabled = osnapBoxes.filterValues { it.isSelected }.keys.toSet()
                    onApply(
                        current.copy(
                            osnapEnabled = osnapEnabledCb.isSelected,
                            enabledOsnaps = enabled,
                            snapAperturePx = apertureSlider.value.toFloat(),
                            gridVisible = gridVisibleCb.isSelected,
                            gridSnapEnabled = gridSnapCb.isSelected,
                            gridStyle = gridStyleCombo.selectedItem as? CadGridStyle ?: CadGridStyle.LINES,
                            gridSpacing = gx,
                            gridXSpacing = gx,
                            gridYSpacing = gy,
                            snapXSpacing = sx,
                            snapYSpacing = sy,
                            majorLineEvery = maj,
                            adaptiveGrid = adaptiveGridCb.isSelected,
                            orthoMode = orthoCb.isSelected,
                            polarTracking = polarCb.isSelected,
                            polarIncrementDeg = (polarIncCombo.selectedItem as? Double) ?: current.polarIncrementDeg,
                            osnapTrackingEnabled = trackingCb.isSelected,
                            dynamicInput = dynInputCb.isSelected
                        )
                    )
                    dlg.dispose()
                }
            })
        }

        dlg.add(tabs, BorderLayout.CENTER)
        dlg.add(footer, BorderLayout.SOUTH)
        dlg.setSize(540, 480)
        dlg.setLocationRelativeTo(owner)
        dlg.isVisible = true
    }

    fun showLayerManagerDialog(
        owner: JFrame,
        doc: CadDocument,
        onApply: (layers: List<CadLayer>, currentLayerName: String) -> Unit
    ) {
        val dlg = JDialog(owner, "Layer Properties Manager (LAYER)", true)
        dlg.contentPane.background = DesktopTheme.BG_PANEL
        dlg.layout = BorderLayout(8, 8)

        val working = doc.layers.toMutableList()
        var currentName = doc.currentLayerName
        val counts = doc.entities.groupingBy { it.layerName }.eachCount()

        val listModel = DefaultListModel<CadLayer>()
        fun rebuildList(selectName: String = currentName) {
            listModel.clear()
            working.forEach { listModel.addElement(it) }
        }
        rebuildList()

        val layerList = JList(listModel).apply {
            background = DesktopTheme.BG_BASE
            foreground = DesktopTheme.TEXT_PRIMARY
            selectionMode = ListSelectionModel.SINGLE_SELECTION
            cellRenderer = ListCellRenderer { _, value, _, isSelected, _ ->
                JPanel(BorderLayout(8, 2)).apply {
                    background = if (isSelected) DesktopTheme.BG_ELEVATED else DesktopTheme.BG_BASE
                    border = BorderFactory.createEmptyBorder(6, 8, 6, 8)
                    val swatch = JPanel().apply {
                        preferredSize = Dimension(14, 14)
                        background = Color(value.colorArgb and 0xFFFFFF)
                        border = BorderFactory.createLineBorder(Color.GRAY, 1)
                    }
                    val curTag = if (value.name.equals(currentName, true)) " ★ CURRENT" else ""
                    val title = DesktopTheme.label("${value.name}$curTag", bold = value.name.equals(currentName, true))
                    val flags = listOfNotNull(
                        if (!value.isOn) "OFF" else null,
                        if (value.isFrozen) "FROZEN" else null,
                        if (value.isLocked) "LOCKED" else null,
                        if (!value.isPlottable) "NO-PLOT" else null
                    ).joinToString(" · ").ifEmpty { "Active" }
                    val meta = DesktopTheme.label("${counts[value.name] ?: 0} obj · ${value.lineType.displayName} · ${value.lineWeightMm}mm · $flags", muted = true)
                    meta.font = meta.font.deriveFont(11f)
                    val txt = JPanel(GridLayout(2, 1)).apply {
                        isOpaque = false
                        add(title)
                        add(meta)
                    }
                    add(swatch, BorderLayout.WEST)
                    add(txt, BorderLayout.CENTER)
                }
            }
        }
        if (working.isNotEmpty()) {
            val idx = working.indexOfFirst { it.name.equals(currentName, true) }.coerceAtLeast(0)
            layerList.selectedIndex = idx
        }

        // Right inspector for selected layer
        val detailPanel = JPanel(GridBagLayout()).apply {
            DesktopTheme.stylePanel(this)
            border = BorderFactory.createEmptyBorder(10, 12, 10, 12)
        }
        val nameField = DesktopTheme.textField("", 16)
        val onCb = DesktopTheme.checkBox("Layer On (Visible)", true)
        val frozenCb = DesktopTheme.checkBox("Frozen in Viewports", false)
        val lockedCb = DesktopTheme.checkBox("Locked (Prevent Edits)", false)
        val plotCb = DesktopTheme.checkBox("Plottable (DXF 290 & Print)", true)
        val ltCombo = DesktopTheme.comboBox(CadLineType.entries.toTypedArray())
        val weights = arrayOf(0.05f, 0.09f, 0.13f, 0.15f, 0.18f, 0.20f, 0.25f, 0.30f, 0.35f, 0.40f, 0.50f, 0.70f, 1.00f, 1.40f, 2.11f)
        val lwCombo = DesktopTheme.comboBox(weights)
        val swatchPanel = JPanel(FlowLayout(FlowLayout.LEFT, 4, 4)).apply { DesktopTheme.stylePanel(this) }

        var ignoreEvents = false
        fun updateSelected(transform: (CadLayer) -> CadLayer) {
            if (ignoreEvents) return
            val i = layerList.selectedIndex
            if (i !in working.indices) return
            val old = working[i]
            val updated = transform(old)
            working[i] = updated
            if (old.name.equals(currentName, true)) currentName = updated.name
            listModel.set(i, updated)
        }

        fun loadSelectedIntoFields() {
            val l = layerList.selectedValue ?: return
            ignoreEvents = true
            nameField.text = l.name
            nameField.isEnabled = l.name != "0"
            onCb.isSelected = l.isOn
            frozenCb.isSelected = l.isFrozen
            lockedCb.isSelected = l.isLocked
            plotCb.isSelected = l.isPlottable
            ltCombo.selectedItem = l.lineType
            lwCombo.selectedItem = weights.minByOrNull { kotlin.math.abs(it - l.lineWeightMm) } ?: 0.25f
            swatchPanel.removeAll()
            AciColors.presetSwatches.forEach { (aci, argb) ->
                val btn = JButton(" ").apply {
                    preferredSize = Dimension(22, 22)
                    background = Color(argb and 0xFFFFFF)
                    border = BorderFactory.createLineBorder(
                        if (l.colorArgb == argb) DesktopTheme.ACCENT_CYAN else Color.DARK_GRAY,
                        if (l.colorArgb == argb) 2 else 1
                    )
                    addActionListener {
                        updateSelected { it.copy(colorArgb = argb, aciColor = aci) }
                        loadSelectedIntoFields()
                    }
                }
                swatchPanel.add(btn)
            }
            swatchPanel.revalidate()
            swatchPanel.repaint()
            ignoreEvents = false
        }

        layerList.addListSelectionListener { if (!it.valueIsAdjusting) loadSelectedIntoFields() }
        onCb.addActionListener { updateSelected { it.copy(isOn = onCb.isSelected) } }
        frozenCb.addActionListener { updateSelected { it.copy(isFrozen = frozenCb.isSelected) } }
        lockedCb.addActionListener { updateSelected { it.copy(isLocked = lockedCb.isSelected) } }
        plotCb.addActionListener { updateSelected { it.copy(isPlottable = plotCb.isSelected) } }
        ltCombo.addActionListener {
            val lt = ltCombo.selectedItem as? CadLineType ?: return@addActionListener
            updateSelected { it.copy(lineType = lt) }
        }
        lwCombo.addActionListener {
            val lw = lwCombo.selectedItem as? Float ?: return@addActionListener
            updateSelected { it.copy(lineWeightMm = lw) }
        }

        fun addDetailRow(row: Int, lbl: String, c: Component) {
            val gbc = GridBagConstraints().apply {
                insets = Insets(5, 6, 5, 6)
                anchor = GridBagConstraints.WEST
                fill = GridBagConstraints.HORIZONTAL
                gridy = row
            }
            gbc.gridx = 0; gbc.weightx = 0.35; detailPanel.add(DesktopTheme.label(lbl), gbc)
            gbc.gridx = 1; gbc.weightx = 0.65; detailPanel.add(c, gbc)
        }
        val renameBtn = DesktopTheme.button("Rename").apply {
            addActionListener {
                val clean = nameField.text.trim()
                if (clean.isNotEmpty() && working.none { it.name.equals(clean, true) }) {
                    updateSelected { it.copy(name = clean) }
                }
            }
        }
        val nameBox = JPanel(BorderLayout(6, 0)).apply {
            DesktopTheme.stylePanel(this)
            add(nameField, BorderLayout.CENTER)
            add(renameBtn, BorderLayout.EAST)
        }
        addDetailRow(0, "Layer Name:", nameBox)
        addDetailRow(1, "ACI Color:", swatchPanel)
        addDetailRow(2, "Linetype:", ltCombo)
        addDetailRow(3, "Lineweight (mm):", lwCombo)
        addDetailRow(4, "Visibility:", onCb)
        addDetailRow(5, "Viewport Freeze:", frozenCb)
        addDetailRow(6, "Edit Lock:", lockedCb)
        addDetailRow(7, "Plot Output:", plotCb)

        val topActions = JPanel(FlowLayout(FlowLayout.LEFT, 6, 6)).apply {
            DesktopTheme.stylePanel(this, DesktopTheme.BG_BASE)
            add(DesktopTheme.button("+ New Layer", accent = true).apply {
                addActionListener {
                    val name = JOptionPane.showInputDialog(dlg, "New layer name:", "LAYER_${working.size + 1}")?.trim()
                    if (!name.isNullOrEmpty() && working.none { it.name.equals(name, true) }) {
                        working.add(CadLayer(name = name, colorArgb = AciColors.toArgb(4), aciColor = 4))
                        rebuildList(name)
                        layerList.selectedIndex = working.lastIndex
                    }
                }
            })
            add(DesktopTheme.button("Set Current").apply {
                addActionListener {
                    layerList.selectedValue?.let { sel ->
                        currentName = sel.name
                        layerList.repaint()
                    }
                }
            })
            add(DesktopTheme.button("Delete").apply {
                addActionListener {
                    val idx = layerList.selectedIndex
                    if (idx in working.indices && working[idx].name != "0") {
                        val removed = working.removeAt(idx)
                        if (currentName.equals(removed.name, true)) currentName = "0"
                        rebuildList()
                        layerList.selectedIndex = 0
                    }
                }
            })
            add(DesktopTheme.button("Isolate").apply {
                addActionListener {
                    val sel = layerList.selectedValue ?: return@addActionListener
                    for (i in working.indices) {
                        working[i] = working[i].copy(isOn = working[i].name.equals(sel.name, true))
                    }
                    rebuildList(sel.name)
                    loadSelectedIntoFields()
                }
            })
            add(DesktopTheme.button("Show All").apply {
                addActionListener {
                    for (i in working.indices) working[i] = working[i].copy(isOn = true, isFrozen = false)
                    rebuildList()
                    loadSelectedIntoFields()
                }
            })
            add(DesktopTheme.button("Unlock All").apply {
                addActionListener {
                    for (i in working.indices) working[i] = working[i].copy(isLocked = false)
                    rebuildList()
                    loadSelectedIntoFields()
                }
            })
        }

        val center = JPanel(BorderLayout(10, 0)).apply {
            DesktopTheme.stylePanel(this)
            border = BorderFactory.createEmptyBorder(6, 10, 6, 10)
            val sp = JScrollPane(layerList).apply {
                preferredSize = Dimension(290, 360)
                border = BorderFactory.createLineBorder(DesktopTheme.BORDER)
            }
            add(sp, BorderLayout.WEST)
            add(detailPanel, BorderLayout.CENTER)
        }

        val footer = JPanel(FlowLayout(FlowLayout.RIGHT, 8, 8)).apply {
            DesktopTheme.stylePanel(this, DesktopTheme.BG_BASE)
            add(DesktopTheme.button("Cancel").apply { addActionListener { dlg.dispose() } })
            add(DesktopTheme.button("Apply & Close", accent = true).apply {
                addActionListener {
                    onApply(working.toList(), currentName)
                    dlg.dispose()
                }
            })
        }

        loadSelectedIntoFields()
        dlg.add(topActions, BorderLayout.NORTH)
        dlg.add(center, BorderLayout.CENTER)
        dlg.add(footer, BorderLayout.SOUTH)
        dlg.setSize(740, 480)
        dlg.setLocationRelativeTo(owner)
        dlg.isVisible = true
    }

    fun showTextStyleDialog(
        owner: JFrame,
        doc: CadDocument,
        onApply: (styles: List<CadTextStyle>, currentStyleName: String) -> Unit
    ) {
        val dlg = JDialog(owner, "Text Style Manager (STYLE)", true)
        dlg.contentPane.background = DesktopTheme.BG_PANEL
        dlg.layout = BorderLayout(8, 8)

        val working = doc.textStyles.toMutableList()
        var currentName = doc.currentTextStyleName

        val styleNamesCombo = DesktopTheme.comboBox(working.map { it.name }.toTypedArray(), currentName)
        val fontCombo = DesktopTheme.comboBox(CadTextFont.entries.toTypedArray())
        val alignCombo = DesktopTheme.comboBox(CadTextAlignment.entries.toTypedArray())
        val heightField = DesktopTheme.textField("3.5", 10)
        val widthField = DesktopTheme.textField("1.0", 10)
        val obliqueField = DesktopTheme.textField("0.0", 10)
        val boldCb = DesktopTheme.checkBox("Bold", false)
        val italicCb = DesktopTheme.checkBox("Italic", false)

        fun loadStyle(name: String) {
            val st = working.firstOrNull { it.name.equals(name, true) } ?: return
            fontCombo.selectedItem = st.fontFamily
            alignCombo.selectedItem = st.alignment
            heightField.text = st.height.toString()
            widthField.text = st.widthFactor.toString()
            obliqueField.text = st.obliqueAngleDeg.toString()
            boldCb.isSelected = st.isBold
            italicCb.isSelected = st.isItalic
        }

        fun saveCurrentFieldsIntoList(targetName: String) {
            val idx = working.indexOfFirst { it.name.equals(targetName, true) }
            if (idx < 0) return
            working[idx] = working[idx].copy(
                fontFamily = fontCombo.selectedItem as? CadTextFont ?: CadTextFont.SIMPLEX_MONO,
                alignment = alignCombo.selectedItem as? CadTextAlignment ?: CadTextAlignment.LEFT,
                height = heightField.text.toDoubleOrNull()?.coerceIn(0.2, 500.0) ?: working[idx].height,
                widthFactor = widthField.text.toDoubleOrNull()?.coerceIn(0.3, 3.0) ?: working[idx].widthFactor,
                obliqueAngleDeg = obliqueField.text.toDoubleOrNull()?.coerceIn(-45.0, 45.0) ?: working[idx].obliqueAngleDeg,
                isBold = boldCb.isSelected,
                isItalic = italicCb.isSelected
            )
        }

        var prevSelected = currentName
        styleNamesCombo.addActionListener {
            saveCurrentFieldsIntoList(prevSelected)
            val next = styleNamesCombo.selectedItem as? String ?: return@addActionListener
            prevSelected = next
            currentName = next
            loadStyle(next)
        }

        val topBar = JPanel(FlowLayout(FlowLayout.LEFT, 6, 8)).apply {
            DesktopTheme.stylePanel(this, DesktopTheme.BG_BASE)
            add(DesktopTheme.label("Style:"))
            add(styleNamesCombo)
            add(DesktopTheme.button("+ New").apply {
                addActionListener {
                    saveCurrentFieldsIntoList(prevSelected)
                    val newName = JOptionPane.showInputDialog(dlg, "New Text Style name:", "Style_${working.size + 1}")?.trim()
                    if (!newName.isNullOrEmpty() && working.none { it.name.equals(newName, true) }) {
                        working.add(CadTextStyle(name = newName))
                        styleNamesCombo.addItem(newName)
                        styleNamesCombo.selectedItem = newName
                    }
                }
            })
            add(DesktopTheme.button("Delete").apply {
                addActionListener {
                    val sel = styleNamesCombo.selectedItem as? String ?: return@addActionListener
                    if (!sel.equals("Standard", true) && working.size > 1) {
                        working.removeAll { it.name.equals(sel, true) }
                        styleNamesCombo.removeItem(sel)
                        prevSelected = working.first().name
                        currentName = prevSelected
                        styleNamesCombo.selectedItem = prevSelected
                        loadStyle(prevSelected)
                    }
                }
            })
        }

        val form = JPanel(GridBagLayout()).apply {
            DesktopTheme.stylePanel(this)
            border = BorderFactory.createEmptyBorder(12, 16, 12, 16)
        }
        fun addRow(row: Int, lbl: String, c: Component) {
            val gbc = GridBagConstraints().apply {
                insets = Insets(5, 6, 5, 6)
                anchor = GridBagConstraints.WEST
                fill = GridBagConstraints.HORIZONTAL
                gridy = row
            }
            gbc.gridx = 0; gbc.weightx = 0.4; form.add(DesktopTheme.label(lbl), gbc)
            gbc.gridx = 1; gbc.weightx = 0.6; form.add(c, gbc)
        }
        addRow(0, "Font Family:", fontCombo)
        addRow(1, "Default Text Height:", heightField)
        addRow(2, "Width Factor (0.3–3.0):", widthField)
        addRow(3, "Oblique Angle (-45°..45°):", obliqueField)
        addRow(4, "Default Alignment:", alignCombo)
        addRow(5, "Font Weight / Style:", JPanel(FlowLayout(FlowLayout.LEFT, 8, 0)).apply {
            DesktopTheme.stylePanel(this)
            add(boldCb); add(italicCb)
        })

        val footer = JPanel(FlowLayout(FlowLayout.RIGHT, 8, 8)).apply {
            DesktopTheme.stylePanel(this, DesktopTheme.BG_BASE)
            add(DesktopTheme.button("Cancel").apply { addActionListener { dlg.dispose() } })
            add(DesktopTheme.button("Set Current & Save", accent = true).apply {
                addActionListener {
                    saveCurrentFieldsIntoList(prevSelected)
                    onApply(working.toList(), currentName)
                    dlg.dispose()
                }
            })
        }

        loadStyle(currentName)
        dlg.add(topBar, BorderLayout.NORTH)
        dlg.add(form, BorderLayout.CENTER)
        dlg.add(footer, BorderLayout.SOUTH)
        dlg.setSize(470, 390)
        dlg.setLocationRelativeTo(owner)
        dlg.isVisible = true
    }

    fun showDimensionStyleDialog(
        owner: JFrame,
        doc: CadDocument,
        onApply: (DimensionStyle) -> Unit
    ) {
        val dlg = JDialog(owner, "Dimension Style Manager (DIMSTYLE)", true)
        dlg.contentPane.background = DesktopTheme.BG_PANEL
        dlg.layout = BorderLayout(8, 8)
        val cur = doc.dimensionStyle

        val nameField = DesktopTheme.textField(cur.name, 14)
        val arrowCombo = DesktopTheme.comboBox(DimArrowStyle.entries.toTypedArray(), cur.arrowheadStyle)
        val posCombo = DesktopTheme.comboBox(DimensionTextPosition.entries.toTypedArray(), cur.textPosition)
        val unitsCombo = DesktopTheme.comboBox(CadUnits.entries.toTypedArray(), cur.units)
        val textStyleCombo = DesktopTheme.comboBox(doc.textStyles.map { it.name }.toTypedArray(), cur.textStyleName)
        val textHField = DesktopTheme.textField(cur.textHeight.toString(), 8)
        val arrowSizeField = DesktopTheme.textField(cur.arrowSize.toString(), 8)
        val extOffField = DesktopTheme.textField(cur.extensionOffset.toString(), 8)
        val extExtField = DesktopTheme.textField(cur.extensionExtend.toString(), 8)
        val scaleField = DesktopTheme.textField(cur.scaleFactor.toString(), 8)
        val precSpinner = JSpinner(SpinnerNumberModel(cur.decimalPrecision.coerceIn(0, 4), 0, 4, 1))
        val suppressZeroCb = DesktopTheme.checkBox("Suppress Trailing Zeros", cur.suppressTrailingZeros)

        val presets = JPanel(FlowLayout(FlowLayout.LEFT, 6, 6)).apply {
            DesktopTheme.stylePanel(this, DesktopTheme.BG_BASE)
            add(DesktopTheme.label("Presets:"))
            add(DesktopTheme.button("ISO-25").apply {
                addActionListener {
                    nameField.text = "ISO-25"
                    arrowCombo.selectedItem = DimArrowStyle.CLOSED_FILLED
                    textHField.text = "3.5"; arrowSizeField.text = "2.8"; extOffField.text = "1.5"; extExtField.text = "2.0"
                }
            })
            add(DesktopTheme.button("Architectural").apply {
                addActionListener {
                    nameField.text = "Arch-Tick"
                    arrowCombo.selectedItem = DimArrowStyle.ARCHITECTURAL_TICK
                    textHField.text = "4.0"; arrowSizeField.text = "3.2"; extOffField.text = "2.0"; extExtField.text = "2.5"
                }
            })
            add(DesktopTheme.button("Mechanical").apply {
                addActionListener {
                    nameField.text = "Mech-Fine"
                    arrowCombo.selectedItem = DimArrowStyle.CLOSED_FILLED
                    textHField.text = "2.8"; arrowSizeField.text = "2.4"; extOffField.text = "1.0"; extExtField.text = "1.5"
                }
            })
        }

        val form = JPanel(GridBagLayout()).apply {
            DesktopTheme.stylePanel(this)
            border = BorderFactory.createEmptyBorder(10, 14, 10, 14)
        }
        fun addRow(row: Int, lbl: String, c: Component) {
            val gbc = GridBagConstraints().apply {
                insets = Insets(4, 6, 4, 6)
                anchor = GridBagConstraints.WEST
                fill = GridBagConstraints.HORIZONTAL
                gridy = row
            }
            gbc.gridx = 0; gbc.weightx = 0.45; form.add(DesktopTheme.label(lbl), gbc)
            gbc.gridx = 1; gbc.weightx = 0.55; form.add(c, gbc)
        }
        addRow(0, "Style Name:", nameField)
        addRow(1, "Arrowhead Style:", arrowCombo)
        addRow(2, "Arrowhead Size:", arrowSizeField)
        addRow(3, "Text Height:", textHField)
        addRow(4, "Text Placement:", posCombo)
        addRow(5, "Linked Text Style:", textStyleCombo)
        addRow(6, "Extension Offset:", extOffField)
        addRow(7, "Extension Extend:", extExtField)
        addRow(8, "Primary Units:", unitsCombo)
        addRow(9, "Precision (Decimals):", precSpinner)
        addRow(10, "Linear Scale Factor:", scaleField)
        addRow(11, "Zero Suppression:", suppressZeroCb)

        val footer = JPanel(FlowLayout(FlowLayout.RIGHT, 8, 8)).apply {
            DesktopTheme.stylePanel(this, DesktopTheme.BG_BASE)
            add(DesktopTheme.button("Cancel").apply { addActionListener { dlg.dispose() } })
            add(DesktopTheme.button("Apply Style", accent = true).apply {
                addActionListener {
                    onApply(
                        cur.copy(
                            name = nameField.text.trim().ifEmpty { "ISO-25" },
                            arrowheadStyle = arrowCombo.selectedItem as? DimArrowStyle ?: cur.arrowheadStyle,
                            textPosition = posCombo.selectedItem as? DimensionTextPosition ?: cur.textPosition,
                            units = unitsCombo.selectedItem as? CadUnits ?: cur.units,
                            textStyleName = textStyleCombo.selectedItem as? String ?: cur.textStyleName,
                            textHeight = textHField.text.toDoubleOrNull()?.coerceIn(0.5, 100.0) ?: cur.textHeight,
                            arrowSize = arrowSizeField.text.toDoubleOrNull()?.coerceIn(0.5, 100.0) ?: cur.arrowSize,
                            extensionOffset = extOffField.text.toDoubleOrNull()?.coerceIn(0.0, 50.0) ?: cur.extensionOffset,
                            extensionExtend = extExtField.text.toDoubleOrNull()?.coerceIn(0.0, 50.0) ?: cur.extensionExtend,
                            decimalPrecision = (precSpinner.value as? Int) ?: cur.decimalPrecision,
                            scaleFactor = scaleField.text.toDoubleOrNull()?.coerceIn(0.001, 10000.0) ?: cur.scaleFactor,
                            suppressTrailingZeros = suppressZeroCb.isSelected
                        )
                    )
                    dlg.dispose()
                }
            })
        }

        dlg.add(presets, BorderLayout.NORTH)
        dlg.add(JScrollPane(form).apply { border = null }, BorderLayout.CENTER)
        dlg.add(footer, BorderLayout.SOUTH)
        dlg.setSize(490, 540)
        dlg.setLocationRelativeTo(owner)
        dlg.isVisible = true
    }

    fun showUnitSettingsDialog(
        owner: JFrame,
        doc: CadDocument,
        onApply: (CadUnits, CadUnitFormat, CadAngleFormat, Int, Boolean, Boolean) -> Unit
    ) {
        val dlg = JDialog(owner, "Drawing Units (UNITS)", true)
        dlg.contentPane.background = DesktopTheme.BG_PANEL
        dlg.layout = BorderLayout(8, 8)

        val unitCombo = DesktopTheme.comboBox(CadUnits.entries.toTypedArray(), doc.units)
        val formatCombo = DesktopTheme.comboBox(CadUnitFormat.entries.toTypedArray(), doc.unitFormat)
        val angleFmtCombo = DesktopTheme.comboBox(CadAngleFormat.entries.toTypedArray(), doc.angleFormat)
        val anglePrecSpinner = JSpinner(SpinnerNumberModel(doc.anglePrecision.coerceIn(0, 4), 0, 4, 1))
        val cwCb = DesktopTheme.checkBox("Measure Angles Clockwise", doc.angleClockwise)
        val scaleExistingCb = DesktopTheme.checkBox("Scale existing drawing objects to match new units", false)
        val sampleLabel = DesktopTheme.label("", bold = true).apply { foreground = DesktopTheme.ACCENT_CYAN }

        fun refreshSample() {
            val u = unitCombo.selectedItem as? CadUnits ?: doc.units
            val f = formatCombo.selectedItem as? CadUnitFormat ?: doc.unitFormat
            val af = angleFmtCombo.selectedItem as? CadAngleFormat ?: doc.angleFormat
            val ap = (anglePrecSpinner.value as? Int) ?: doc.anglePrecision
            val lenSample = CadFormatter.formatLength(125.5, u, f, 2)
            val angSample = CadFormatter.formatAngle(45.25, af, ap, cwCb.isSelected)
            sampleLabel.text = "Sample Output:  $lenSample   |   $angSample"
        }
        unitCombo.addActionListener { refreshSample() }
        formatCombo.addActionListener { refreshSample() }
        angleFmtCombo.addActionListener { refreshSample() }
        anglePrecSpinner.addChangeListener { refreshSample() }
        cwCb.addActionListener { refreshSample() }
        refreshSample()

        val form = JPanel(GridBagLayout()).apply {
            DesktopTheme.stylePanel(this)
            border = BorderFactory.createEmptyBorder(12, 14, 12, 14)
        }
        fun addRow(row: Int, lbl: String, c: Component) {
            val gbc = GridBagConstraints().apply {
                insets = Insets(5, 6, 5, 6)
                anchor = GridBagConstraints.WEST
                fill = GridBagConstraints.HORIZONTAL
                gridy = row
            }
            gbc.gridx = 0; gbc.weightx = 0.42; form.add(DesktopTheme.label(lbl), gbc)
            gbc.gridx = 1; gbc.weightx = 0.58; form.add(c, gbc)
        }
        addRow(0, "Insertion Units:", unitCombo)
        addRow(1, "Length Display Format:", formatCombo)
        addRow(2, "Angle Display Format:", angleFmtCombo)
        addRow(3, "Angle Precision:", anglePrecSpinner)
        addRow(4, "Angle Direction:", cwCb)
        addRow(5, "Rescaling:", scaleExistingCb)
        addRow(6, "Live Preview:", sampleLabel)

        val footer = JPanel(FlowLayout(FlowLayout.RIGHT, 8, 8)).apply {
            DesktopTheme.stylePanel(this, DesktopTheme.BG_BASE)
            add(DesktopTheme.button("Cancel").apply { addActionListener { dlg.dispose() } })
            add(DesktopTheme.button("Apply Units", accent = true).apply {
                addActionListener {
                    onApply(
                        unitCombo.selectedItem as? CadUnits ?: doc.units,
                        formatCombo.selectedItem as? CadUnitFormat ?: doc.unitFormat,
                        angleFmtCombo.selectedItem as? CadAngleFormat ?: doc.angleFormat,
                        (anglePrecSpinner.value as? Int) ?: doc.anglePrecision,
                        cwCb.isSelected,
                        scaleExistingCb.isSelected
                    )
                    dlg.dispose()
                }
            })
        }

        dlg.add(form, BorderLayout.CENTER)
        dlg.add(footer, BorderLayout.SOUTH)
        dlg.setSize(490, 360)
        dlg.setLocationRelativeTo(owner)
        dlg.isVisible = true
    }

    fun showPlaceTextDialog(
        owner: JFrame,
        doc: CadDocument,
        isMultilineDefault: Boolean = false
    ): PlaceTextInput? {
        val defStyle = doc.textStyleByName(doc.currentTextStyleName)
        val singleField = DesktopTheme.textField("", 22)
        val multiArea = JTextArea(4, 24).apply {
            background = DesktopTheme.BG_BASE
            foreground = DesktopTheme.TEXT_PRIMARY
            caretColor = DesktopTheme.ACCENT_CYAN
            lineWrap = true
            wrapStyleWord = true
        }
        val heightField = DesktopTheme.textField(defStyle.height.toString(), 8)
        val rotField = DesktopTheme.textField("0", 8)
        val styleCombo = DesktopTheme.comboBox(doc.textStyles.map { it.name }.toTypedArray(), defStyle.name)
        val alignCombo = DesktopTheme.comboBox(CadTextAlignment.entries.toTypedArray(), defStyle.alignment)
        val multiCb = DesktopTheme.checkBox("Multiline Text (MTEXT)", isMultilineDefault)

        val panel = JPanel(BorderLayout(8, 8)).apply {
            DesktopTheme.stylePanel(this)
            border = BorderFactory.createEmptyBorder(8, 8, 8, 8)
        }
        val fields = JPanel(GridLayout(0, 2, 8, 8)).apply {
            DesktopTheme.stylePanel(this)
            add(DesktopTheme.label("Text Style:")); add(styleCombo)
            add(DesktopTheme.label("Height:")); add(heightField)
            add(DesktopTheme.label("Rotation (°):")); add(rotField)
            add(DesktopTheme.label("Alignment:")); add(alignCombo)
            add(DesktopTheme.label("Mode:")); add(multiCb)
        }
        val contentHolder = JPanel(BorderLayout(4, 4)).apply {
            DesktopTheme.stylePanel(this)
            add(DesktopTheme.label(if (isMultilineDefault) "Multiline Text Content (Enter = newline):" else "Text Content:"), BorderLayout.NORTH)
            add(if (isMultilineDefault) JScrollPane(multiArea) else singleField, BorderLayout.CENTER)
        }
        panel.add(contentHolder, BorderLayout.NORTH)
        panel.add(fields, BorderLayout.CENTER)

        val title = if (isMultilineDefault) "Place Multiline Text (MTEXT)" else "Place CAD Text (TEXT)"
        val res = JOptionPane.showConfirmDialog(owner, panel, title, JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE)
        if (res != JOptionPane.OK_OPTION) return null
        val txt = (if (isMultilineDefault) multiArea.text else singleField.text).trim()
        if (txt.isEmpty()) return null
        return PlaceTextInput(
            text = txt,
            height = heightField.text.toDoubleOrNull()?.coerceIn(0.2, 500.0) ?: defStyle.height,
            rotationDeg = rotField.text.toDoubleOrNull() ?: 0.0,
            styleName = styleCombo.selectedItem as? String ?: defStyle.name,
            alignment = alignCombo.selectedItem as? CadTextAlignment ?: defStyle.alignment,
            isMultiline = multiCb.isSelected || '\n' in txt
        )
    }

    fun showInsertBlockDialog(
        owner: JFrame,
        doc: CadDocument,
        defaultBlockName: String,
        defaultScale: Double,
        defaultRotation: Double
    ): InsertBlockInput? {
        if (doc.blocks.isEmpty()) {
            JOptionPane.showMessageDialog(owner, "No blocks are defined yet. Select entities and choose Block (B) first.", "Insert Block", JOptionPane.INFORMATION_MESSAGE)
            return null
        }
        val names = doc.blocks.keys.sorted().toTypedArray()
        val blkCombo = DesktopTheme.comboBox(names, defaultBlockName.takeIf { it in doc.blocks } ?: names.first())
        val scaleField = DesktopTheme.textField(defaultScale.toString(), 8)
        val rotField = DesktopTheme.textField(defaultRotation.toString(), 8)
        val panel = JPanel(GridLayout(0, 2, 8, 8)).apply {
            DesktopTheme.stylePanel(this)
            border = BorderFactory.createEmptyBorder(8, 8, 8, 8)
            add(DesktopTheme.label("Block Name:")); add(blkCombo)
            add(DesktopTheme.label("Uniform Scale:")); add(scaleField)
            add(DesktopTheme.label("Rotation (°):")); add(rotField)
        }
        val res = JOptionPane.showConfirmDialog(owner, panel, "Insert Block (INSERT)", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE)
        if (res != JOptionPane.OK_OPTION) return null
        val chosen = blkCombo.selectedItem as? String ?: return null
        return InsertBlockInput(
            blockName = chosen,
            scale = scaleField.text.toDoubleOrNull()?.coerceIn(0.01, 1000.0) ?: 1.0,
            rotationDeg = rotField.text.toDoubleOrNull() ?: 0.0
        )
    }

    fun showHatchConfigDialog(
        owner: JFrame,
        initialPattern: String,
        initialScale: Double,
        initialAngle: Double,
        initialSolid: Boolean
    ): HatchConfigInput? {
        val patterns = arrayOf("ANSI31", "ANSI32", "ANSI37", "CROSS", "GRID", "BRICK", "EARTH", "SOLID")
        val patCombo = DesktopTheme.comboBox(patterns, initialPattern).apply { isEditable = true }
        val scaleField = DesktopTheme.textField(initialScale.toString(), 8)
        val angleField = DesktopTheme.textField(initialAngle.toString(), 8)
        val solidCb = DesktopTheme.checkBox("Solid Fill", initialSolid)
        val panel = JPanel(GridLayout(0, 2, 8, 8)).apply {
            DesktopTheme.stylePanel(this)
            border = BorderFactory.createEmptyBorder(8, 8, 8, 8)
            add(DesktopTheme.label("Pattern Name:")); add(patCombo)
            add(DesktopTheme.label("Pattern Scale:")); add(scaleField)
            add(DesktopTheme.label("Pattern Angle (°):")); add(angleField)
            add(DesktopTheme.label("Fill Mode:")); add(solidCb)
        }
        val res = JOptionPane.showConfirmDialog(owner, panel, "Hatch Pattern Settings (HATCH)", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE)
        if (res != JOptionPane.OK_OPTION) return null
        return HatchConfigInput(
            patternName = (patCombo.selectedItem?.toString()?.trim()?.uppercase()?.ifEmpty { "ANSI31" }) ?: "ANSI31",
            scale = scaleField.text.toDoubleOrNull()?.coerceIn(0.05, 100.0) ?: 1.0,
            angleDeg = angleField.text.toDoubleOrNull() ?: 45.0,
            solidFill = solidCb.isSelected
        )
    }

    fun showPlotPreviewDialog(owner: JFrame, doc: CadDocument) {
        val dlg = JDialog(owner, "Plot / Print Full-Screen Preview — ${doc.name}", true)
        dlg.layout = BorderLayout()
        var paperWhite = true
        var monochrome = false
        var viewport = DesktopViewport(viewWidthPx = 1200.0, viewHeightPx = 800.0).zoomToBounds(
            GeometryEngine.boundsOfAll(doc.entities, doc.blocks),
            0.88
        )

        fun plotDocForStyle(): CadDocument {
            if (!monochrome) return doc
            val ink = if (paperWhite) 0xFF101923.toInt() else 0xFFECF2F8.toInt()
            return doc.copy(entities = doc.entities.map { it.copyCommon(colorArgb = ink) })
        }

        val previewCanvas = object : JPanel() {
            var dragLast: Point? = null
            init {
                addMouseListener(object : MouseAdapter() {
                    override fun mousePressed(e: MouseEvent) { dragLast = e.point }
                    override fun mouseReleased(e: MouseEvent) { dragLast = null }
                })
                addMouseMotionListener(object : MouseAdapter() {
                    override fun mouseDragged(e: MouseEvent) {
                        val last = dragLast ?: return
                        viewport = viewport.panByScreenDelta((e.x - last.x).toDouble(), (e.y - last.y).toDouble())
                        dragLast = e.point
                        repaint()
                    }
                })
                addMouseWheelListener { e ->
                    val factor = if (e.wheelRotation < 0) 1.15 else 1.0 / 1.15
                    viewport = viewport.zoomAtScreenPoint(factor, e.x.toDouble(), e.y.toDouble())
                    repaint()
                }
            }

            override fun paintComponent(g: Graphics) {
                super.paintComponent(g)
                val g2 = g as Graphics2D
                viewport = viewport.copy(viewWidthPx = width.toDouble().coerceAtLeast(100.0), viewHeightPx = height.toDouble().coerceAtLeast(100.0))
                val theme = if (paperWhite) CanvasBackgroundTheme.PAPER_WHITE else CanvasBackgroundTheme.BLUEPRINT_NAVY
                DesktopRenderer.renderScene(
                    g2 = g2,
                    doc = plotDocForStyle(),
                    viewport = viewport,
                    snapSettings = SnapSettings(gridVisible = false),
                    bgTheme = theme,
                    cursorWorld = null,
                    snapResult = null,
                    preview = PreviewGeometry(),
                    spatialIndex = null,
                    plotPreviewOnly = true
                )
            }
        }

        val bar = JPanel(FlowLayout(FlowLayout.LEFT, 8, 6)).apply {
            DesktopTheme.stylePanel(this, DesktopTheme.BG_BASE)
            val sheetLabel = DesktopTheme.label("PLOT PREVIEW — ${doc.name}", bold = true).apply {
                foreground = DesktopTheme.ACCENT_CYAN
            }
            add(sheetLabel)
            add(Box.createHorizontalStrut(12))
            add(DesktopTheme.button("Paper / Blueprint").apply {
                addActionListener { paperWhite = !paperWhite; previewCanvas.repaint() }
            })
            val monoBtn = DesktopTheme.button("Style: Color")
            monoBtn.addActionListener {
                monochrome = !monochrome
                monoBtn.text = if (monochrome) "Style: Mono" else "Style: Color"
                previewCanvas.repaint()
            }
            add(monoBtn)
            add(DesktopTheme.button("Fit Sheet").apply {
                addActionListener {
                    viewport = viewport.zoomToBounds(GeometryEngine.boundsOfAll(doc.entities, doc.blocks), 0.88)
                    previewCanvas.repaint()
                }
            })
            add(DesktopTheme.button("Print...", accent = true).apply {
                addActionListener {
                    val job = PrinterJob.getPrinterJob()
                    job.jobName = "Mobile CAD - ${doc.name}"
                    job.setPrintable { graphics, pageFormat, pageIndex ->
                        if (pageIndex > 0) return@setPrintable Printable.NO_SUCH_PAGE
                        val g2 = graphics as Graphics2D
                        g2.translate(pageFormat.imageableX, pageFormat.imageableY)
                        val w = pageFormat.imageableWidth.coerceAtLeast(100.0)
                        val h = pageFormat.imageableHeight.coerceAtLeast(100.0)
                        val vp = DesktopViewport(viewWidthPx = w, viewHeightPx = h).zoomToBounds(
                            GeometryEngine.boundsOfAll(doc.entities, doc.blocks), 0.88
                        )
                        DesktopRenderer.renderScene(
                            g2 = g2,
                            doc = plotDocForStyle(),
                            viewport = vp,
                            snapSettings = SnapSettings(gridVisible = false),
                            bgTheme = CanvasBackgroundTheme.PAPER_WHITE,
                            cursorWorld = null,
                            snapResult = null,
                            preview = PreviewGeometry(),
                            spatialIndex = null,
                            plotPreviewOnly = true
                        )
                        Printable.PAGE_EXISTS
                    }
                    if (job.printDialog()) {
                        runCatching { job.print() }.onFailure { err ->
                            JOptionPane.showMessageDialog(dlg, "Print failed:\n${err.message}", "Print Error", JOptionPane.ERROR_MESSAGE)
                        }
                    }
                }
            })
            add(DesktopTheme.button("Export PDF", accent = true).apply {
                addActionListener {
                    val fc = JFileChooser().apply {
                        selectedFile = File("${doc.name}_plot.pdf")
                        fileFilter = FileNameExtensionFilter("Vector PDF (*.pdf)", "pdf")
                    }
                    if (fc.showSaveDialog(dlg) == JFileChooser.APPROVE_OPTION) {
                        var f = fc.selectedFile
                        if (!f.name.endsWith(".pdf", true)) f = File(f.parentFile, "${f.name}.pdf")
                        val cfg = ExportConfig(
                            format = ExportFormat.PDF,
                            backgroundMode = if (paperWhite) ExportBackgroundMode.WHITE_PAPER else ExportBackgroundMode.DARK_BLUEPRINT,
                            colorMode = if (monochrome) ExportColorMode.MONOCHROME else ExportColorMode.COLOR
                        )
                        DesktopRenderer.exportDocument(doc, f, cfg)
                        JOptionPane.showMessageDialog(dlg, "Exported PDF:\n${f.absolutePath}")
                    }
                }
            })
            add(DesktopTheme.button("Export PNG", accent = true).apply {
                addActionListener {
                    val fc = JFileChooser().apply {
                        selectedFile = File("${doc.name}_plot.png")
                        fileFilter = FileNameExtensionFilter("PNG Image (*.png)", "png")
                    }
                    if (fc.showSaveDialog(dlg) == JFileChooser.APPROVE_OPTION) {
                        var f = fc.selectedFile
                        if (!f.name.endsWith(".png", true)) f = File(f.parentFile, "${f.name}.png")
                        DesktopRenderer.exportPng(
                            doc,
                            f,
                            ExportConfig(
                                format = ExportFormat.PNG,
                                backgroundMode = if (paperWhite) ExportBackgroundMode.WHITE_PAPER else ExportBackgroundMode.DARK_BLUEPRINT,
                                colorMode = if (monochrome) ExportColorMode.MONOCHROME else ExportColorMode.COLOR
                            )
                        )
                        JOptionPane.showMessageDialog(dlg, "Exported PNG:\n${f.absolutePath}")
                    }
                }
            })
            add(DesktopTheme.button("Export SVG", accent = true).apply {
                addActionListener {
                    val fc = JFileChooser().apply {
                        selectedFile = File("${doc.name}_plot.svg")
                        fileFilter = FileNameExtensionFilter("SVG Vector (*.svg)", "svg")
                    }
                    if (fc.showSaveDialog(dlg) == JFileChooser.APPROVE_OPTION) {
                        var f = fc.selectedFile
                        if (!f.name.endsWith(".svg", true)) f = File(f.parentFile, "${f.name}.svg")
                        DesktopRenderer.exportDocument(
                            doc,
                            f,
                            ExportConfig(
                                format = ExportFormat.SVG,
                                backgroundMode = if (paperWhite) ExportBackgroundMode.WHITE_PAPER else ExportBackgroundMode.DARK_BLUEPRINT,
                                colorMode = if (monochrome) ExportColorMode.MONOCHROME else ExportColorMode.COLOR
                            )
                        )
                        JOptionPane.showMessageDialog(dlg, "Exported SVG:\n${f.absolutePath}")
                    }
                }
            })
            add(DesktopTheme.button("Close (Esc)").apply { addActionListener { dlg.dispose() } })
        }

        dlg.add(bar, BorderLayout.NORTH)
        dlg.add(previewCanvas, BorderLayout.CENTER)
        val screen = owner.graphicsConfiguration.bounds
        dlg.setBounds(screen.x + 24, screen.y + 24, (screen.width * 0.92).toInt(), (screen.height * 0.90).toInt())
        dlg.setLocationRelativeTo(owner)
        dlg.isVisible = true
    }

    fun showCustomizeWorkspaceDialog(
        owner: JFrame,
        current: WorkspaceCustomizationConfig,
        onSave: (WorkspaceCustomizationConfig) -> Unit
    ) {
        val dlg = JDialog(owner, "Customize Workspace (CUI — Tools, Commands, Shortcuts, GPU)", true)
        dlg.layout = BorderLayout(8, 8)
        dlg.contentPane.background = DesktopTheme.BG_PANEL
        var draft = current

        val tabs = JTabbedPane().apply {
            background = DesktopTheme.BG_PANEL
            foreground = DesktopTheme.TEXT_PRIMARY
        }

        // --- TAB 1: TOOLS ---
        val toolsPanel = JPanel(BorderLayout(6, 6)).apply { DesktopTheme.stylePanel(this) }
        val qabChk = DesktopTheme.checkBox("Show Quick-Access Pinned Bar", draft.showQuickAccessBar)
        val catCombo = DesktopTheme.comboBox(arrayOf("DRAW", "MODIFY", "DIMENSION", "MEASURE"), "DRAW")
        val toolListModel = DefaultListModel<CustomToolPreference>()
        val toolList = JList(toolListModel).apply {
            background = DesktopTheme.BG_BASE
            foreground = DesktopTheme.TEXT_PRIMARY
            cellRenderer = ListCellRenderer { _, value, _, isSelected, _ ->
                val badge = buildString {
                    append(if (value.visible) "[ON]  " else "[OFF] ")
                    append(value.effectiveLabel)
                    append("  (${value.commandTrigger})")
                    if (value.pinnedQuickAccess) append("  ★Pinned")
                }
                JLabel(badge).apply {
                    isOpaque = true
                    background = if (isSelected) Color(0x00, 0x5B, 0x6E) else DesktopTheme.BG_BASE
                    foreground = if (value.visible) DesktopTheme.TEXT_PRIMARY else DesktopTheme.TEXT_MUTED
                    border = BorderFactory.createEmptyBorder(4, 8, 4, 8)
                }
            }
        }
        fun reloadToolList() {
            val cat = catCombo.selectedItem as? String ?: "DRAW"
            toolListModel.clear()
            draft.toolPrefs.filter { it.category == cat }.sortedBy { it.sortOrder }.forEach { toolListModel.addElement(it) }
        }
        reloadToolList()
        catCombo.addActionListener { reloadToolList() }

        val toolHeader = JPanel(FlowLayout(FlowLayout.LEFT, 8, 4)).apply {
            DesktopTheme.stylePanel(this)
            add(qabChk)
            add(DesktopTheme.label("Category:"))
            add(catCombo)
        }
        val toolBtns = JPanel(FlowLayout(FlowLayout.LEFT, 6, 4)).apply {
            DesktopTheme.stylePanel(this)
            add(DesktopTheme.button("Toggle Visible").apply {
                addActionListener {
                    val sel = toolList.selectedValue ?: return@addActionListener
                    draft = draft.copy(toolPrefs = draft.toolPrefs.map { if (it.toolId == sel.toolId) it.copy(visible = !it.visible) else it })
                    reloadToolList()
                }
            })
            add(DesktopTheme.button("Toggle Pin ★").apply {
                addActionListener {
                    val sel = toolList.selectedValue ?: return@addActionListener
                    draft = draft.copy(toolPrefs = draft.toolPrefs.map { if (it.toolId == sel.toolId) it.copy(pinnedQuickAccess = !it.pinnedQuickAccess) else it })
                    reloadToolList()
                }
            })
            add(DesktopTheme.button("Rename Label").apply {
                addActionListener {
                    val sel = toolList.selectedValue ?: return@addActionListener
                    val nextLbl = JOptionPane.showInputDialog(dlg, "Custom label for ${sel.defaultLabel} (blank to reset):", sel.effectiveLabel)
                    if (nextLbl != null) {
                        val clean = nextLbl.trim().takeUnless { it.isBlank() || it == sel.defaultLabel }
                        draft = draft.copy(toolPrefs = draft.toolPrefs.map { if (it.toolId == sel.toolId) it.copy(customLabel = clean) else it })
                        reloadToolList()
                    }
                }
            })
            add(DesktopTheme.button("Move Up").apply {
                addActionListener {
                    val idx = toolList.selectedIndex
                    if (idx > 0) {
                        val a = toolListModel.get(idx)
                        val b = toolListModel.get(idx - 1)
                        draft = draft.copy(toolPrefs = draft.toolPrefs.map {
                            when (it.toolId) {
                                a.toolId -> it.copy(sortOrder = b.sortOrder)
                                b.toolId -> it.copy(sortOrder = a.sortOrder)
                                else -> it
                            }
                        })
                        reloadToolList()
                        toolList.selectedIndex = idx - 1
                    }
                }
            })
            add(DesktopTheme.button("Move Down").apply {
                addActionListener {
                    val idx = toolList.selectedIndex
                    if (idx in 0 until toolListModel.size() - 1) {
                        val a = toolListModel.get(idx)
                        val b = toolListModel.get(idx + 1)
                        draft = draft.copy(toolPrefs = draft.toolPrefs.map {
                            when (it.toolId) {
                                a.toolId -> it.copy(sortOrder = b.sortOrder)
                                b.toolId -> it.copy(sortOrder = a.sortOrder)
                                else -> it
                            }
                        })
                        reloadToolList()
                        toolList.selectedIndex = idx + 1
                    }
                }
            })
        }
        toolsPanel.add(toolHeader, BorderLayout.NORTH)
        toolsPanel.add(JScrollPane(toolList), BorderLayout.CENTER)
        toolsPanel.add(toolBtns, BorderLayout.SOUTH)

        // --- TAB 2: COMMANDS & MACROS ---
        val cmdsPanel = JPanel(BorderLayout(6, 6)).apply { DesktopTheme.stylePanel(this) }
        val aliasModel = DefaultListModel<CustomCommandAlias>()
        val aliasList = JList(aliasModel).apply {
            background = DesktopTheme.BG_BASE
            foreground = DesktopTheme.TEXT_PRIMARY
            cellRenderer = ListCellRenderer { _, value, _, isSelected, _ ->
                val pinMark = if (value.pinnedQuickAccess) "★ " else ""
                JLabel("$pinMark${value.alias}  =>  ${value.targetCommand}   (${value.description})").apply {
                    isOpaque = true
                    background = if (isSelected) Color(0x00, 0x5B, 0x6E) else DesktopTheme.BG_BASE
                    foreground = DesktopTheme.TEXT_PRIMARY
                    border = BorderFactory.createEmptyBorder(4, 8, 4, 8)
                }
            }
        }
        fun reloadAliases() {
            aliasModel.clear()
            draft.customAliases.forEach { aliasModel.addElement(it) }
        }
        reloadAliases()
        val newAliasField = DesktopTheme.textField("", 8)
        val newMacroField = DesktopTheme.textField("", 20)
        val newDescField = DesktopTheme.textField("", 14)
        val aliasForm = JPanel(FlowLayout(FlowLayout.LEFT, 6, 4)).apply {
            DesktopTheme.stylePanel(this)
            add(DesktopTheme.label("Alias:"))
            add(newAliasField)
            add(DesktopTheme.label("Macro (; separated):"))
            add(newMacroField)
            add(DesktopTheme.label("Desc:"))
            add(newDescField)
            add(DesktopTheme.button("Add / Update", accent = true).apply {
                addActionListener {
                    val al = newAliasField.text.trim().uppercase().replace(" ", "")
                    val mac = newMacroField.text.trim()
                    if (al.isNotEmpty() && mac.isNotEmpty()) {
                        val item = CustomCommandAlias(al, mac, newDescField.text.trim(), pinnedQuickAccess = true)
                        draft = draft.copy(customAliases = draft.customAliases.filterNot { it.alias.equals(al, true) } + item)
                        newAliasField.text = ""
                        newMacroField.text = ""
                        newDescField.text = ""
                        reloadAliases()
                    }
                }
            })
            add(DesktopTheme.button("Toggle Pin").apply {
                addActionListener {
                    val sel = aliasList.selectedValue ?: return@addActionListener
                    draft = draft.copy(customAliases = draft.customAliases.map { if (it.alias == sel.alias) it.copy(pinnedQuickAccess = !it.pinnedQuickAccess) else it })
                    reloadAliases()
                }
            })
            add(DesktopTheme.button("Delete").apply {
                addActionListener {
                    val sel = aliasList.selectedValue ?: return@addActionListener
                    draft = draft.copy(customAliases = draft.customAliases.filterNot { it.alias == sel.alias })
                    reloadAliases()
                }
            })
        }
        cmdsPanel.add(DesktopTheme.label("Chain tools/coordinates with ';', e.g. REC;0,0;50,50;ZE", muted = true), BorderLayout.NORTH)
        cmdsPanel.add(JScrollPane(aliasList), BorderLayout.CENTER)
        cmdsPanel.add(aliasForm, BorderLayout.SOUTH)

        // --- TAB 3: SHORTCUTS ---
        val keysPanel = JPanel(BorderLayout(6, 6)).apply { DesktopTheme.stylePanel(this) }
        val keyModel = DefaultListModel<ShortcutBinding>()
        val keyList = JList(keyModel).apply {
            background = DesktopTheme.BG_BASE
            foreground = DesktopTheme.TEXT_PRIMARY
            cellRenderer = ListCellRenderer { _, value, _, isSelected, _ ->
                JLabel("${value.label}   [${value.displayCombo()}]   (${value.actionId})").apply {
                    isOpaque = true
                    background = if (isSelected) Color(0x00, 0x5B, 0x6E) else DesktopTheme.BG_BASE
                    foreground = if (value.keyCodeName.isBlank()) DesktopTheme.TEXT_MUTED else DesktopTheme.ACCENT_CYAN
                    border = BorderFactory.createEmptyBorder(4, 8, 4, 8)
                }
            }
        }
        fun reloadKeys() {
            keyModel.clear()
            draft.shortcuts.forEach { keyModel.addElement(it) }
        }
        reloadKeys()
        val captureBox = DesktopTheme.textField("Select action & press key combo here...", 24).apply {
            isEditable = false
            addKeyListener(object : KeyAdapter() {
                override fun keyPressed(e: KeyEvent) {
                    val sel = keyList.selectedValue ?: return
                    val canonical = desktopKeyCodeToName(e.keyCode) ?: return
                    e.consume()
                    val updated = sel.copy(
                        keyCodeName = canonical,
                        ctrl = e.isControlDown,
                        shift = e.isShiftDown,
                        alt = e.isAltDown
                    )
                    draft = draft.copy(shortcuts = draft.shortcuts.map { existing ->
                        when {
                            existing.actionId == updated.actionId -> updated
                            existing.matches(updated.keyCodeName, updated.ctrl, updated.shift, updated.alt) ->
                                existing.copy(keyCodeName = "", ctrl = false, shift = false, alt = false)
                            else -> existing
                        }
                    })
                    text = "Bound ${sel.label} -> ${updated.displayCombo()}"
                    val idx = keyList.selectedIndex
                    reloadKeys()
                    keyList.selectedIndex = idx
                }
            })
        }
        val keysBottom = JPanel(FlowLayout(FlowLayout.LEFT, 8, 4)).apply {
            DesktopTheme.stylePanel(this)
            add(DesktopTheme.label("Rebind:"))
            add(captureBox)
            add(DesktopTheme.button("Unbind").apply {
                addActionListener {
                    val sel = keyList.selectedValue ?: return@addActionListener
                    draft = draft.copy(shortcuts = draft.shortcuts.map {
                        if (it.actionId == sel.actionId) it.copy(keyCodeName = "", ctrl = false, shift = false, alt = false) else it
                    })
                    reloadKeys()
                }
            })
        }
        keysPanel.add(JScrollPane(keyList), BorderLayout.CENTER)
        keysPanel.add(keysBottom, BorderLayout.SOUTH)

        // --- TAB 4: HARDWARE & INPUT ---
        val hw = draft.hardwareAccel
        val tg = draft.touchGestures
        val gpuChk = DesktopTheme.checkBox("Hardware-Accelerated Pipeline (Direct3D / OpenGL VRAM hints)", hw.gpuAcceleratedCanvas)
        val cacheChk = DesktopTheme.checkBox("Volatile Base-Scene Bitmap Frame Caching", hw.gpuFrameCaching)
        val aaChk = DesktopTheme.checkBox("Anti-Aliasing (Smooth Curves, Arcs & Text)", hw.antiAliasingEnabled)
        val lodChk = DesktopTheme.checkBox("Auto-LOD Simplification on Dense Drawings", hw.autoLodOptimization)
        val hudChk = DesktopTheme.checkBox("Show Live FPS & Frame-Time HUD on Canvas", hw.showPerformanceHud)
        val lodSpin = JSpinner(SpinnerNumberModel(hw.lodThresholdEntities, 250, 10000, 250))
        val zoomSlider = JSlider(4, 25, (tg.pinchZoomSensitivity * 10f).toInt().coerceIn(4, 25))
        val panSlider = JSlider(4, 25, (tg.panSensitivity * 10f).toInt().coerceIn(4, 25))
        val hwPanel = JPanel(GridLayout(0, 1, 6, 6)).apply {
            DesktopTheme.stylePanel(this)
            border = BorderFactory.createEmptyBorder(10, 10, 10, 10)
            add(gpuChk); add(cacheChk); add(aaChk); add(lodChk); add(hudChk)
            val rowLod = JPanel(FlowLayout(FlowLayout.LEFT)).apply {
                DesktopTheme.stylePanel(this)
                add(DesktopTheme.label("LOD Threshold Entities:"))
                add(lodSpin)
            }
            add(rowLod)
            add(DesktopTheme.label("Scroll Zoom Sensitivity (0.4x - 2.5x):"))
            add(zoomSlider)
            add(DesktopTheme.label("Pan Sensitivity (0.4x - 2.5x):"))
            add(panSlider)
        }

        tabs.addTab("Tools & Ribbon", toolsPanel)
        tabs.addTab("Commands & Macros", cmdsPanel)
        tabs.addTab("Keyboard Shortcuts", keysPanel)
        tabs.addTab("Hardware & Input", hwPanel)

        val footer = JPanel(FlowLayout(FlowLayout.RIGHT, 8, 6)).apply {
            DesktopTheme.stylePanel(this)
            add(DesktopTheme.button("Reset All Defaults").apply {
                addActionListener {
                    draft = WorkspaceCustomizationConfig()
                    qabChk.isSelected = draft.showQuickAccessBar
                    reloadToolList(); reloadAliases(); reloadKeys()
                    gpuChk.isSelected = draft.hardwareAccel.gpuAcceleratedCanvas
                    cacheChk.isSelected = draft.hardwareAccel.gpuFrameCaching
                    aaChk.isSelected = draft.hardwareAccel.antiAliasingEnabled
                    lodChk.isSelected = draft.hardwareAccel.autoLodOptimization
                    hudChk.isSelected = draft.hardwareAccel.showPerformanceHud
                    lodSpin.value = draft.hardwareAccel.lodThresholdEntities
                    zoomSlider.value = (draft.touchGestures.pinchZoomSensitivity * 10f).toInt()
                    panSlider.value = (draft.touchGestures.panSensitivity * 10f).toInt()
                }
            })
            add(DesktopTheme.button("Apply & Save", accent = true).apply {
                addActionListener {
                    val finalCfg = draft.copy(
                        showQuickAccessBar = qabChk.isSelected,
                        hardwareAccel = draft.hardwareAccel.copy(
                            gpuAcceleratedCanvas = gpuChk.isSelected,
                            gpuFrameCaching = cacheChk.isSelected,
                            antiAliasingEnabled = aaChk.isSelected,
                            autoLodOptimization = lodChk.isSelected,
                            lodThresholdEntities = (lodSpin.value as? Int) ?: 1500,
                            showPerformanceHud = hudChk.isSelected
                        ),
                        touchGestures = draft.touchGestures.copy(
                            pinchZoomSensitivity = zoomSlider.value / 10f,
                            panSensitivity = panSlider.value / 10f
                        )
                    )
                    onSave(finalCfg)
                    dlg.dispose()
                }
            })
            add(DesktopTheme.button("Cancel").apply { addActionListener { dlg.dispose() } })
        }

        dlg.add(tabs, BorderLayout.CENTER)
        dlg.add(footer, BorderLayout.SOUTH)
        dlg.setSize(760, 560)
        dlg.setLocationRelativeTo(owner)
        dlg.isVisible = true
    }

    internal fun desktopKeyCodeToName(keyCode: Int): String? = when (keyCode) {
        in KeyEvent.VK_A..KeyEvent.VK_Z -> ('A' + (keyCode - KeyEvent.VK_A)).toString()
        in KeyEvent.VK_0..KeyEvent.VK_9 -> ('0' + (keyCode - KeyEvent.VK_0)).toString()
        in KeyEvent.VK_F1..KeyEvent.VK_F12 -> "F${1 + (keyCode - KeyEvent.VK_F1)}"
        KeyEvent.VK_ESCAPE -> "ESC"
        KeyEvent.VK_ENTER -> "ENTER"
        KeyEvent.VK_SPACE -> "SPACE"
        KeyEvent.VK_DELETE, KeyEvent.VK_BACK_SPACE -> "DEL"
        KeyEvent.VK_TAB -> "TAB"
        KeyEvent.VK_PLUS, KeyEvent.VK_EQUALS, KeyEvent.VK_ADD -> "PLUS"
        KeyEvent.VK_MINUS, KeyEvent.VK_SUBTRACT -> "MINUS"
        else -> null
    }

    fun showExportConfigDialog(
        owner: JFrame,
        doc: CadDocument,
        initial: ExportConfig = ExportConfig(),
        onConfirm: (ExportConfig) -> Unit
    ) {
        val dlg = JDialog(owner, "Export Settings — ${doc.name}", true)
        dlg.layout = BorderLayout(10, 10)
        dlg.contentPane.background = DesktopTheme.BG_PANEL

        val fmtCombo = DesktopTheme.comboBox(ExportFormat.entries.toTypedArray(), initial.format)
        val paperCombo = DesktopTheme.comboBox(ExportPaperSize.entries.toTypedArray(), initial.paperSize)
        val orientCombo = DesktopTheme.comboBox(ExportOrientation.entries.toTypedArray(), initial.orientation)
        val scaleCombo = DesktopTheme.comboBox(ExportScalePreset.entries.toTypedArray(), initial.plotScale)
        val resCombo = DesktopTheme.comboBox(ExportResolutionPreset.entries.toTypedArray(), initial.resolutionPreset)
        val bgCombo = DesktopTheme.comboBox(ExportBackgroundMode.entries.toTypedArray(), initial.backgroundMode)
        val colorCombo = DesktopTheme.comboBox(ExportColorMode.entries.toTypedArray(), initial.colorMode)
        val plotOnlyChk = DesktopTheme.checkBox("Plottable Layers Only (exclude non-plot layers)", initial.plottableLayersOnly)
        val titleBlockChk = DesktopTheme.checkBox("Include Title Block & Sheet Border", initial.includeTitleBlock)
        val gridChk = DesktopTheme.checkBox("Include Drafting Grid", initial.includeGrid)

        val body = JPanel(GridBagLayout()).apply {
            DesktopTheme.stylePanel(this)
            border = BorderFactory.createEmptyBorder(14, 16, 8, 16)
        }
        val gc = GridBagConstraints().apply {
            fill = GridBagConstraints.HORIZONTAL
            insets = Insets(5, 6, 5, 6)
            weightx = 1.0
        }
        fun addRow(row: Int, label: String, comp: Component) {
            gc.gridy = row; gc.gridx = 0; gc.weightx = 0.35
            body.add(DesktopTheme.label(label, bold = true), gc)
            gc.gridx = 1; gc.weightx = 0.65
            body.add(comp, gc)
        }
        addRow(0, "Output Format:", fmtCombo)
        addRow(1, "PDF Paper Size:", paperCombo)
        addRow(2, "Orientation:", orientCombo)
        addRow(3, "Plot Scale:", scaleCombo)
        addRow(4, "Raster Resolution:", resCombo)
        addRow(5, "Background Theme:", bgCombo)
        addRow(6, "Color Plot Style:", colorCombo)
        gc.gridy = 7; gc.gridx = 0; gc.gridwidth = 2; body.add(plotOnlyChk, gc)
        gc.gridy = 8; body.add(titleBlockChk, gc)
        gc.gridy = 9; body.add(gridChk, gc)
        gc.gridy = 10; body.add(DesktopTheme.label("Tip: Use DWG (.dwg) for AutoCAD exchange or CADMASTER (.cadmaster) for 100% lossless round-trip archive.", muted = true), gc)

        val footer = JPanel(FlowLayout(FlowLayout.RIGHT, 8, 8)).apply {
            DesktopTheme.stylePanel(this, DesktopTheme.BG_BASE)
            add(DesktopTheme.button("Choose File & Export", accent = true).apply {
                addActionListener {
                    val cfg = ExportConfig(
                        format = (fmtCombo.selectedItem as? ExportFormat) ?: ExportFormat.PDF,
                        paperSize = (paperCombo.selectedItem as? ExportPaperSize) ?: ExportPaperSize.A4,
                        orientation = (orientCombo.selectedItem as? ExportOrientation) ?: ExportOrientation.LANDSCAPE,
                        backgroundMode = (bgCombo.selectedItem as? ExportBackgroundMode) ?: ExportBackgroundMode.WHITE_PAPER,
                        colorMode = (colorCombo.selectedItem as? ExportColorMode) ?: ExportColorMode.COLOR,
                        resolutionPreset = (resCombo.selectedItem as? ExportResolutionPreset) ?: ExportResolutionPreset.HIGH,
                        plotScale = (scaleCombo.selectedItem as? ExportScalePreset) ?: ExportScalePreset.FIT,
                        includeTitleBlock = titleBlockChk.isSelected,
                        plottableLayersOnly = plotOnlyChk.isSelected,
                        includeGrid = gridChk.isSelected
                    )
                    dlg.dispose()
                    onConfirm(cfg)
                }
            })
            add(DesktopTheme.button("Cancel").apply { addActionListener { dlg.dispose() } })
        }

        dlg.add(body, BorderLayout.CENTER)
        dlg.add(footer, BorderLayout.SOUTH)
        dlg.pack()
        dlg.setSize(480, dlg.height.coerceAtLeast(380))
        dlg.setLocationRelativeTo(owner)
        dlg.isVisible = true
    }
}
