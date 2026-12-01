package com.example.desktop

import com.example.cad.engine.LayerManagerService
import com.example.cad.geometry.GeometryEngine
import com.example.cad.model.AciColors
import com.example.cad.model.CadAngleFormat
import com.example.cad.model.CadDocument
import com.example.cad.model.CadEntity
import com.example.cad.model.CadEntity.*
import com.example.cad.model.CadLayer
import com.example.cad.model.CadLineType
import com.example.cad.model.CadTextAlignment
import com.example.cad.model.CadUnitFormat
import com.example.cad.model.CadUnits
import com.example.cad.model.Vec2
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.Insets
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.util.Locale
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.DefaultListModel
import javax.swing.JButton
import javax.swing.JCheckBox
import javax.swing.JComboBox
import javax.swing.JLabel
import javax.swing.JList
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTabbedPane
import javax.swing.JTable
import javax.swing.JTextField
import javax.swing.ListSelectionModel
import javax.swing.border.EmptyBorder
import javax.swing.table.DefaultTableModel

/**
 * Right-side dockable/collapsible inspector hosting the 5 CAD MASTER Classic panels:
 * 1. Layer Manager
 * 2. Properties Panel
 * 3. Blocks Manager
 * 4. Design Properties
 * 5. Drawing Explorer
 */
class DesktopInspectorPanel(
    private val host: DesktopInspectorHost
) : JPanel(BorderLayout()) {

    interface DesktopInspectorHost {
        fun getDocument(): CadDocument
        fun setCurrentLayer(name: String)
        fun toggleLayerOn(name: String)
        fun toggleLayerFreeze(name: String)
        fun toggleLayerLock(name: String)
        fun createLayer(name: String, colorArgb: Int, aci: Int)
        fun deleteLayer(name: String)
        fun openFullLayerManager()
        fun showAllLayers()
        fun isolateLayer(name: String)

        fun updateSelectedCommonProperties(
            layerName: String? = null,
            colorArgb: Int? = null,
            clearCustomColor: Boolean = false,
            lineType: CadLineType? = null,
            clearCustomLineType: Boolean = false,
            lineWeightMm: Float? = null,
            transparency: Float? = null
        )
        fun updateSingleEntityGeometry(updated: CadEntity)

        fun createBlockFromSelection(name: String)
        fun insertBlock(name: String)
        fun deleteBlock(name: String)

        fun updateDesignProperties(
            drawingName: String,
            projectGroup: String,
            units: CadUnits,
            unitFormat: CadUnitFormat,
            angleFormat: CadAngleFormat,
            paperW: Double,
            paperH: Double,
            titleText: String,
            dwgNo: String,
            author: String
        )

        fun selectAndFocusEntity(entityId: String)
        fun switchToLayout(layoutId: String)
        fun onToggleCollapsed()
    }

    val tabbedPane = JTabbedPane(JTabbedPane.TOP)

    // Tab 1: Layers
    private val layerSummaryLabel = JLabel("Layers")
    private val layerTableModel = object : DefaultTableModel(
        arrayOf("Cur", "Name", "On", "Frz", "Lck"), 0
    ) {
        override fun isCellEditable(row: Int, column: Int): Boolean = false
    }
    private val layerTable = JTable(layerTableModel)

    // Tab 2: Properties
    private val propsHeaderLabel = JLabel("No Selection")
    private val propsContentPanel = JPanel()

    // Tab 3: Blocks
    private val blocksModel = DefaultListModel<String>()
    private val blocksList = JList(blocksModel)
    private val blocksInfoLabel = JLabel("0 blocks")

    // Tab 4: Design Props
    private val docNameField = JTextField(16)
    private val projectGroupField = JTextField(16)
    private val unitsCombo = JComboBox(CadUnits.entries.toTypedArray())
    private val unitFmtCombo = JComboBox(CadUnitFormat.entries.toTypedArray())
    private val angleFmtCombo = JComboBox(CadAngleFormat.entries.toTypedArray())
    private val paperWField = JTextField(6)
    private val paperHField = JTextField(6)
    private val tbTitleField = JTextField(16)
    private val tbDwgNoField = JTextField(16)
    private val tbAuthorField = JTextField(16)
    private val statsLabel = JLabel("")

    // Tab 5: Explorer
    private val explorerSearchField = JTextField(14)
    private val explorerListModel = DefaultListModel<ExplorerRow>()
    private val explorerList = JList(explorerListModel)

    private var refreshing = false

    data class ExplorerRow(val label: String, val entityId: String? = null, val layoutId: String? = null) {
        override fun toString(): String = label
    }

    init {
        preferredSize = Dimension(320, 620)
        minimumSize = Dimension(240, 200)
        border = BorderFactory.createMatteBorder(0, 1, 0, 0, Color(0x334155))

        val header = JPanel(BorderLayout()).apply {
            background = Color(0x1E293B)
            border = EmptyBorder(5, 8, 5, 6)
            add(JLabel("CLASSIC INSPECTOR").apply {
                foreground = Color(0x22D3EE)
                font = Font(Font.SANS_SERIF, Font.BOLD, 11)
            }, BorderLayout.WEST)
            val hideBtn = JButton("Hide ▸").apply {
                margin = Insets(1, 6, 1, 6)
                font = Font(Font.SANS_SERIF, Font.PLAIN, 10)
                addActionListener { host.onToggleCollapsed() }
            }
            add(hideBtn, BorderLayout.EAST)
        }
        add(header, BorderLayout.NORTH)

        tabbedPane.font = Font(Font.SANS_SERIF, Font.BOLD, 11)
        tabbedPane.addTab("Layers", buildLayersTab())
        tabbedPane.addTab("Props", buildPropertiesTab())
        tabbedPane.addTab("Blocks", buildBlocksTab())
        tabbedPane.addTab("Design", buildDesignPropsTab())
        tabbedPane.addTab("Explorer", buildExplorerTab())
        add(tabbedPane, BorderLayout.CENTER)
    }

    fun selectTab(index: Int) {
        if (index in 0 until tabbedPane.tabCount) {
            tabbedPane.selectedIndex = index
        }
    }

    fun refresh(doc: CadDocument, selectedEntities: List<CadEntity>) {
        refreshing = true
        try {
            refreshLayers(doc)
            refreshProperties(doc, selectedEntities)
            refreshBlocks(doc)
            refreshDesignProps(doc)
            refreshExplorer(doc)
        } finally {
            refreshing = false
        }
    }

    private fun buildLayersTab(): JPanel {
        val root = JPanel(BorderLayout(4, 4)).apply { border = EmptyBorder(6, 6, 6, 6) }
        val top = JPanel(BorderLayout()).apply {
            add(layerSummaryLabel.apply { font = Font(Font.SANS_SERIF, Font.BOLD, 11) }, BorderLayout.WEST)
            val fullBtn = JButton("Full Manager...").apply {
                margin = Insets(2, 6, 2, 6)
                addActionListener { host.openFullLayerManager() }
            }
            add(fullBtn, BorderLayout.EAST)
        }
        root.add(top, BorderLayout.NORTH)

        layerTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION)
        layerTable.rowHeight = 22
        layerTable.columnModel.getColumn(0).maxWidth = 34
        layerTable.columnModel.getColumn(2).maxWidth = 36
        layerTable.columnModel.getColumn(3).maxWidth = 36
        layerTable.columnModel.getColumn(4).maxWidth = 36
        layerTable.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                val row = layerTable.rowAtPoint(e.point)
                val col = layerTable.columnAtPoint(e.point)
                if (row < 0) return
                val layerName = layerTableModel.getValueAt(row, 1)?.toString() ?: return
                when (col) {
                    0 -> host.setCurrentLayer(layerName)
                    2 -> host.toggleLayerOn(layerName)
                    3 -> host.toggleLayerFreeze(layerName)
                    4 -> host.toggleLayerLock(layerName)
                    else -> if (e.clickCount >= 2) host.setCurrentLayer(layerName)
                }
            }
        })
        root.add(JScrollPane(layerTable), BorderLayout.CENTER)

        val actions = JPanel(FlowLayout(FlowLayout.LEFT, 4, 4))
        val newBtn = JButton("+ New").apply {
            addActionListener {
                val name = JOptionPane.showInputDialog(this@DesktopInspectorPanel, "New layer name:", "LAYER_${host.getDocument().layers.size}")
                if (!name.isNullOrBlank()) host.createLayer(name.trim(), 0xFF22D3EE.toInt(), 4)
            }
        }
        val curBtn = JButton("Current").apply {
            addActionListener {
                val row = layerTable.selectedRow
                if (row >= 0) host.setCurrentLayer(layerTableModel.getValueAt(row, 1).toString())
            }
        }
        val isoBtn = JButton("Isolate").apply {
            addActionListener {
                val row = layerTable.selectedRow
                if (row >= 0) host.isolateLayer(layerTableModel.getValueAt(row, 1).toString())
            }
        }
        val allOnBtn = JButton("All On").apply { addActionListener { host.showAllLayers() } }
        val delBtn = JButton("Del").apply {
            addActionListener {
                val row = layerTable.selectedRow
                if (row >= 0) host.deleteLayer(layerTableModel.getValueAt(row, 1).toString())
            }
        }
        actions.add(newBtn); actions.add(curBtn); actions.add(isoBtn); actions.add(allOnBtn); actions.add(delBtn)
        root.add(actions, BorderLayout.SOUTH)
        return root
    }

    private fun refreshLayers(doc: CadDocument) {
        layerSummaryLabel.text = "Layers (${doc.layers.size}) • Cur: ${doc.currentLayerName}"
        layerTableModel.rowCount = 0
        for (l in doc.layers) {
            layerTableModel.addRow(arrayOf(
                if (l.name == doc.currentLayerName) "★" else "",
                l.name,
                if (l.isOn) "ON" else "OFF",
                if (l.isFrozen) "FRZ" else "-",
                if (l.isLocked) "LCK" else "-"
            ))
        }
    }

    private fun buildPropertiesTab(): JPanel {
        val root = JPanel(BorderLayout(4, 4)).apply { border = EmptyBorder(6, 6, 6, 6) }
        propsHeaderLabel.font = Font(Font.SANS_SERIF, Font.BOLD, 12)
        root.add(propsHeaderLabel, BorderLayout.NORTH)
        propsContentPanel.layout = BoxLayout(propsContentPanel, BoxLayout.Y_AXIS)
        root.add(JScrollPane(propsContentPanel), BorderLayout.CENTER)
        return root
    }

    private fun refreshProperties(doc: CadDocument, selected: List<CadEntity>) {
        propsContentPanel.removeAll()
        if (selected.isEmpty()) {
            propsHeaderLabel.text = "No objects selected"
            propsContentPanel.add(JLabel("<html>Select one or more objects on the canvas<br>to inspect and edit their CAD properties.</html>"))
            propsContentPanel.revalidate()
            propsContentPanel.repaint()
            return
        }
        val single = selected.singleOrNull()
        propsHeaderLabel.text = if (single != null) {
            "${single::class.simpleName?.removePrefix("Cad")} (ID ${single.id.take(6)})"
        } else {
            "${selected.size} objects selected"
        }

        // Common Properties
        val layerCombo = JComboBox(doc.layers.map { it.name }.toTypedArray()).apply {
            selectedItem = single?.layerName ?: selected.first().layerName
            addActionListener {
                if (!refreshing) {
                    val chosen = selectedItem?.toString() ?: return@addActionListener
                    host.updateSelectedCommonProperties(layerName = chosen)
                }
            }
        }
        propsContentPanel.add(labeledRow("Layer:", layerCombo))

        val ltItems = arrayOf("BYLAYER") + CadLineType.entries.map { it.name }.toTypedArray()
        val ltCombo = JComboBox(ltItems).apply {
            selectedItem = single?.lineType?.name ?: "BYLAYER"
            addActionListener {
                if (!refreshing) {
                    val v = selectedItem?.toString() ?: "BYLAYER"
                    if (v == "BYLAYER") host.updateSelectedCommonProperties(clearCustomLineType = true)
                    else host.updateSelectedCommonProperties(lineType = CadLineType.valueOf(v))
                }
            }
        }
        propsContentPanel.add(labeledRow("Linetype:", ltCombo))

        val lwChoices = arrayOf(0.09f, 0.13f, 0.18f, 0.25f, 0.35f, 0.50f, 0.70f, 1.00f)
        val lwCombo = JComboBox(lwChoices.map { "$it mm" }.toTypedArray()).apply {
            val cur = single?.lineWeightMm ?: 0.25f
            val idx = lwChoices.indexOfFirst { kotlin.math.abs(it - cur) < 0.01f }.coerceAtLeast(3)
            selectedIndex = idx
            addActionListener {
                if (!refreshing) {
                    val chosen = lwChoices.getOrElse(selectedIndex) { 0.25f }
                    host.updateSelectedCommonProperties(lineWeightMm = chosen)
                }
            }
        }
        propsContentPanel.add(labeledRow("Lineweight:", lwCombo))

        val colorPanel = JPanel(FlowLayout(FlowLayout.LEFT, 3, 2))
        val byLayerBtn = JButton("ByLayer").apply {
            margin = Insets(1, 5, 1, 5)
            addActionListener { host.updateSelectedCommonProperties(clearCustomColor = true) }
        }
        colorPanel.add(byLayerBtn)
        AciColors.presetSwatches.take(7).forEach { (aci, argb) ->
            val swBtn = JButton(" ").apply {
                background = Color(argb)
                preferredSize = Dimension(20, 20)
                toolTipText = "ACI $aci"
                addActionListener { host.updateSelectedCommonProperties(colorArgb = argb) }
            }
            colorPanel.add(swBtn)
        }
        propsContentPanel.add(labeledRow("Color:", colorPanel))

        val alphaField = JTextField(String.format(Locale.US, "%.2f", single?.transparency ?: 1.0f), 6)
        val alphaBtn = JButton("Set").apply {
            addActionListener {
                val a = alphaField.text.toFloatOrNull()?.coerceIn(0.05f, 1.0f) ?: return@addActionListener
                host.updateSelectedCommonProperties(transparency = a)
            }
        }
        propsContentPanel.add(labeledRow("Opacity:", rowOf(alphaField, alphaBtn)))

        // Entity-specific Geometry
        if (single != null) {
            propsContentPanel.add(Box.createVerticalStrut(8))
            propsContentPanel.add(JLabel("GEOMETRY & ATTRIBUTES").apply { font = Font(Font.SANS_SERIF, Font.BOLD, 11) })
            when (single) {
                is CadLine -> {
                    val sx = JTextField(fmt(single.start.x), 6)
                    val sy = JTextField(fmt(single.start.y), 6)
                    val ex = JTextField(fmt(single.end.x), 6)
                    val ey = JTextField(fmt(single.end.y), 6)
                    propsContentPanel.add(labeledRow("Start X/Y:", rowOf(sx, sy)))
                    propsContentPanel.add(labeledRow("End X/Y:", rowOf(ex, ey)))
                    val delta = single.end - single.start
                    propsContentPanel.add(JLabel("Length: ${fmt(delta.length())}  Angle: ${fmt(delta.angleDeg())}°"))
                    propsContentPanel.add(applyGeomButton {
                        val ns = Vec2(sx.text.toDoubleOrNull() ?: single.start.x, sy.text.toDoubleOrNull() ?: single.start.y)
                        val ne = Vec2(ex.text.toDoubleOrNull() ?: single.end.x, ey.text.toDoubleOrNull() ?: single.end.y)
                        host.updateSingleEntityGeometry(single.copy(start = ns, end = ne))
                    })
                }
                is CadCircle -> {
                    val cx = JTextField(fmt(single.center.x), 6)
                    val cy = JTextField(fmt(single.center.y), 6)
                    val rField = JTextField(fmt(single.radius), 8)
                    propsContentPanel.add(labeledRow("Center X/Y:", rowOf(cx, cy)))
                    propsContentPanel.add(labeledRow("Radius:", rField))
                    propsContentPanel.add(JLabel("Diameter: ${fmt(single.radius * 2.0)}"))
                    propsContentPanel.add(applyGeomButton {
                        val nc = Vec2(cx.text.toDoubleOrNull() ?: single.center.x, cy.text.toDoubleOrNull() ?: single.center.y)
                        val nr = (rField.text.toDoubleOrNull() ?: single.radius).coerceAtLeast(0.01)
                        host.updateSingleEntityGeometry(single.copy(center = nc, radius = nr))
                    })
                }
                is CadArc -> {
                    val rField = JTextField(fmt(single.radius), 7)
                    val saField = JTextField(fmt(single.startAngleDeg), 6)
                    val eaField = JTextField(fmt(single.endAngleDeg), 6)
                    propsContentPanel.add(labeledRow("Radius:", rField))
                    propsContentPanel.add(labeledRow("Start/End°:", rowOf(saField, eaField)))
                    propsContentPanel.add(applyGeomButton {
                        host.updateSingleEntityGeometry(single.copy(
                            radius = (rField.text.toDoubleOrNull() ?: single.radius).coerceAtLeast(0.01),
                            startAngleDeg = saField.text.toDoubleOrNull() ?: single.startAngleDeg,
                            endAngleDeg = eaField.text.toDoubleOrNull() ?: single.endAngleDeg
                        ))
                    })
                }
                is CadPolyline -> {
                    val closedCb = JCheckBox("Closed Polyline", single.isClosed)
                    val (_, perim) = GeometryEngine.polygonAreaAndPerimeter(single.points, single.isClosed)
                    propsContentPanel.add(JLabel("Vertices: ${single.points.size} • Length: ${fmt(perim)}"))
                    propsContentPanel.add(closedCb)
                    propsContentPanel.add(applyGeomButton {
                        host.updateSingleEntityGeometry(single.copy(isClosed = closedCb.isSelected))
                    })
                }
                is CadMultiline -> {
                    val wField = JTextField(fmt(single.width), 7)
                    val closedCb = JCheckBox("Closed Multiline", single.isClosed)
                    propsContentPanel.add(JLabel("Vertices: ${single.points.size}"))
                    propsContentPanel.add(labeledRow("Width:", wField))
                    propsContentPanel.add(closedCb)
                    propsContentPanel.add(applyGeomButton {
                        host.updateSingleEntityGeometry(single.copy(
                            width = (wField.text.toDoubleOrNull() ?: single.width).coerceAtLeast(0.1),
                            isClosed = closedCb.isSelected
                        ))
                    })
                }
                is CadHatch -> {
                    val patterns = arrayOf("ANSI31", "ANSI32", "ANSI37", "CROSS", "GRID", "BRICK", "SOLID")
                    val patCombo = JComboBox(patterns).apply {
                        isEditable = true
                        selectedItem = single.patternName
                    }
                    val scField = JTextField(fmt(single.scale), 6)
                    val angField = JTextField(fmt(single.angleDeg), 6)
                    val solidCb = JCheckBox("Solid Fill", single.solidFill)
                    propsContentPanel.add(labeledRow("Pattern:", patCombo))
                    propsContentPanel.add(labeledRow("Scale/Ang°:", rowOf(scField, angField)))
                    propsContentPanel.add(solidCb)
                    propsContentPanel.add(applyGeomButton {
                        host.updateSingleEntityGeometry(single.copy(
                            patternName = patCombo.selectedItem?.toString()?.uppercase() ?: single.patternName,
                            scale = (scField.text.toDoubleOrNull() ?: single.scale).coerceIn(0.05, 100.0),
                            angleDeg = angField.text.toDoubleOrNull() ?: single.angleDeg,
                            solidFill = solidCb.isSelected
                        ))
                    })
                }
                is CadText -> {
                    val txtField = JTextField(single.text, 14)
                    val hField = JTextField(fmt(single.height), 6)
                    val rotField = JTextField(fmt(single.rotationDeg), 6)
                    val multiCb = JCheckBox("Multiline (MTEXT)", single.isMultiline)
                    propsContentPanel.add(labeledRow("Text:", txtField))
                    propsContentPanel.add(labeledRow("H / Rot°:", rowOf(hField, rotField)))
                    propsContentPanel.add(multiCb)
                    propsContentPanel.add(applyGeomButton {
                        host.updateSingleEntityGeometry(single.copy(
                            text = txtField.text.ifBlank { single.text },
                            height = (hField.text.toDoubleOrNull() ?: single.height).coerceIn(0.5, 500.0),
                            rotationDeg = rotField.text.toDoubleOrNull() ?: single.rotationDeg,
                            isMultiline = multiCb.isSelected
                        ))
                    })
                }
                is CadBlockReference -> {
                    val sxField = JTextField(fmt(single.scaleX), 6)
                    val syField = JTextField(fmt(single.scaleY), 6)
                    val rotField = JTextField(fmt(single.rotationDeg), 6)
                    propsContentPanel.add(JLabel("Block: ${single.blockName}"))
                    propsContentPanel.add(labeledRow("Scale X/Y:", rowOf(sxField, syField)))
                    propsContentPanel.add(labeledRow("Rotation°:", rotField))
                    propsContentPanel.add(applyGeomButton {
                        host.updateSingleEntityGeometry(single.copy(
                            scaleX = (sxField.text.toDoubleOrNull() ?: single.scaleX).coerceIn(0.01, 1000.0),
                            scaleY = (syField.text.toDoubleOrNull() ?: single.scaleY).coerceIn(0.01, 1000.0),
                            rotationDeg = rotField.text.toDoubleOrNull() ?: single.rotationDeg
                        ))
                    })
                }
                is CadDimension -> {
                    val ovField = JTextField(single.textOverride ?: "", 12)
                    propsContentPanel.add(JLabel("Dim Type: ${single.dimType.commandName}"))
                    propsContentPanel.add(labeledRow("Override:", ovField))
                    propsContentPanel.add(applyGeomButton {
                        host.updateSingleEntityGeometry(single.copy(textOverride = ovField.text.trim().ifEmpty { null }))
                    })
                }
                else -> {
                    val b = GeometryEngine.boundsOf(single, doc.blocks)
                    propsContentPanel.add(JLabel("Bounds: ${fmt(b.width)} × ${fmt(b.height)}"))
                }
            }
        }
        propsContentPanel.revalidate()
        propsContentPanel.repaint()
    }

    private fun buildBlocksTab(): JPanel {
        val root = JPanel(BorderLayout(6, 6)).apply { border = EmptyBorder(6, 6, 6, 6) }
        blocksInfoLabel.font = Font(Font.SANS_SERIF, Font.BOLD, 12)
        root.add(blocksInfoLabel, BorderLayout.NORTH)
        blocksList.selectionMode = ListSelectionModel.SINGLE_SELECTION
        root.add(JScrollPane(blocksList), BorderLayout.CENTER)

        val btns = JPanel(FlowLayout(FlowLayout.LEFT, 4, 4))
        val createBtn = JButton("Create from Sel").apply {
            addActionListener {
                val name = JOptionPane.showInputDialog(this@DesktopInspectorPanel, "New Block Name:", "BLOCK_${host.getDocument().blocks.size + 1}")
                if (!name.isNullOrBlank()) host.createBlockFromSelection(name.trim())
            }
        }
        val insertBtn = JButton("Insert").apply {
            addActionListener {
                val chosen = blocksList.selectedValue?.substringBefore(" (")?.trim() ?: return@addActionListener
                host.insertBlock(chosen)
            }
        }
        val delBtn = JButton("Delete").apply {
            addActionListener {
                val chosen = blocksList.selectedValue?.substringBefore(" (")?.trim() ?: return@addActionListener
                host.deleteBlock(chosen)
            }
        }
        btns.add(createBtn); btns.add(insertBtn); btns.add(delBtn)
        root.add(btns, BorderLayout.SOUTH)
        return root
    }

    private fun refreshBlocks(doc: CadDocument) {
        blocksInfoLabel.text = "Blocks (${doc.blocks.size})"
        blocksModel.clear()
        doc.blocks.values.sortedBy { it.name }.forEach { blk ->
            blocksModel.addElement("${blk.name} (${blk.entities.size} entities)")
        }
    }

    private fun buildDesignPropsTab(): JPanel {
        val root = JPanel(BorderLayout(6, 6)).apply { border = EmptyBorder(6, 6, 6, 6) }
        val form = JPanel(GridBagLayout())
        val g = GridBagConstraints().apply {
            insets = Insets(3, 3, 3, 3)
            fill = GridBagConstraints.HORIZONTAL
            anchor = GridBagConstraints.WEST
        }
        var row = 0
        fun addField(label: String, comp: java.awt.Component) {
            g.gridx = 0; g.gridy = row; g.weightx = 0.0
            form.add(JLabel(label), g)
            g.gridx = 1; g.weightx = 1.0
            form.add(comp, g)
            row++
        }
        addField("Drawing Name:", docNameField)
        addField("Project Group:", projectGroupField)
        addField("Units:", unitsCombo)
        addField("Unit Format:", unitFmtCombo)
        addField("Angle Format:", angleFmtCombo)
        addField("Paper W (mm):", paperWField)
        addField("Paper H (mm):", paperHField)
        addField("Title Block:", tbTitleField)
        addField("Drawing No:", tbDwgNoField)
        addField("Author:", tbAuthorField)
        g.gridx = 0; g.gridy = row++; g.gridwidth = 2
        form.add(statsLabel, g)

        val applyBtn = JButton("Apply Design Properties").apply {
            addActionListener {
                host.updateDesignProperties(
                    drawingName = docNameField.text.trim().ifEmpty { host.getDocument().name },
                    projectGroup = projectGroupField.text.trim().ifEmpty { "General" },
                    units = (unitsCombo.selectedItem as? CadUnits) ?: CadUnits.MILLIMETERS,
                    unitFormat = (unitFmtCombo.selectedItem as? CadUnitFormat) ?: CadUnitFormat.DECIMAL,
                    angleFormat = (angleFmtCombo.selectedItem as? CadAngleFormat) ?: CadAngleFormat.DECIMAL_DEGREES,
                    paperW = paperWField.text.toDoubleOrNull()?.coerceIn(100.0, 2000.0) ?: 420.0,
                    paperH = paperHField.text.toDoubleOrNull()?.coerceIn(100.0, 2000.0) ?: 297.0,
                    titleText = tbTitleField.text.trim(),
                    dwgNo = tbDwgNoField.text.trim(),
                    author = tbAuthorField.text.trim()
                )
            }
        }
        root.add(JScrollPane(form), BorderLayout.CENTER)
        root.add(applyBtn, BorderLayout.SOUTH)
        return root
    }

    private fun refreshDesignProps(doc: CadDocument) {
        docNameField.text = doc.name
        projectGroupField.text = doc.projectGroup
        unitsCombo.selectedItem = doc.units
        unitFmtCombo.selectedItem = doc.unitFormat
        angleFmtCombo.selectedItem = doc.angleFormat
        val lay = doc.activeLayout
        paperWField.text = fmt(lay.paperWidthMm)
        paperHField.text = fmt(lay.paperHeightMm)
        tbTitleField.text = lay.titleBlockTitle
        tbDwgNoField.text = lay.titleBlockDrawingNo
        tbAuthorField.text = lay.titleBlockAuthor
        statsLabel.text = "<html>Entities: ${doc.entities.size} • Layers: ${doc.layers.size} • Blocks: ${doc.blocks.size}<br>Format: ${doc.sourceFormat.name} • Layouts: ${doc.layouts.size}</html>"
    }

    private fun buildExplorerTab(): JPanel {
        val root = JPanel(BorderLayout(6, 6)).apply { border = EmptyBorder(6, 6, 6, 6) }
        val top = JPanel(BorderLayout(4, 4)).apply {
            add(JLabel("Filter:"), BorderLayout.WEST)
            add(explorerSearchField, BorderLayout.CENTER)
            val goBtn = JButton("Find").apply {
                addActionListener { refreshExplorer(host.getDocument()) }
            }
            add(goBtn, BorderLayout.EAST)
        }
        explorerSearchField.addActionListener { refreshExplorer(host.getDocument()) }
        root.add(top, BorderLayout.NORTH)
        explorerList.font = Font(Font.MONOSPACED, Font.PLAIN, 11)
        explorerList.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                val item = explorerList.selectedValue ?: return
                item.entityId?.let { host.selectAndFocusEntity(it) }
                item.layoutId?.let { host.switchToLayout(it) }
            }
        })
        root.add(JScrollPane(explorerList), BorderLayout.CENTER)
        return root
    }

    private fun refreshExplorer(doc: CadDocument) {
        val q = explorerSearchField.text.trim().lowercase()
        explorerListModel.clear()
        explorerListModel.addElement(ExplorerRow("[LAYOUTS (${doc.layouts.size})]"))
        doc.layouts.forEach { l ->
            val txt = "  Layout: ${l.name} (${if (l.isModelSpace) "Model" else "${l.paperWidthMm.toInt()}x${l.paperHeightMm.toInt()}mm"})"
            if (q.isEmpty() || txt.lowercase().contains(q)) explorerListModel.addElement(ExplorerRow(txt, layoutId = l.id))
        }
        explorerListModel.addElement(ExplorerRow("[LAYERS (${doc.layers.size})]"))
        doc.layers.forEach { l ->
            val txt = "  Layer: ${l.name} (${if (l.isOn) "ON" else "OFF"})"
            if (q.isEmpty() || txt.lowercase().contains(q)) explorerListModel.addElement(ExplorerRow(txt))
        }
        explorerListModel.addElement(ExplorerRow("[BLOCKS (${doc.blocks.size})]"))
        doc.blocks.values.forEach { b ->
            val txt = "  Block: ${b.name} (${b.entities.size} items)"
            if (q.isEmpty() || txt.lowercase().contains(q)) explorerListModel.addElement(ExplorerRow(txt))
        }
        explorerListModel.addElement(ExplorerRow("[ENTITIES (${doc.entities.size})]"))
        doc.entities.take(300).forEach { e ->
            val kind = e::class.simpleName?.removePrefix("Cad") ?: "Entity"
            val txt = "  $kind [${e.layerName}] #${e.id.take(5)}"
            if (q.isEmpty() || txt.lowercase().contains(q)) explorerListModel.addElement(ExplorerRow(txt, entityId = e.id))
        }
    }

    private fun labeledRow(label: String, comp: java.awt.Component): JPanel = JPanel(BorderLayout(6, 2)).apply {
        maximumSize = Dimension(Int.MAX_VALUE, 32)
        border = EmptyBorder(2, 0, 2, 0)
        add(JLabel(label).apply { preferredSize = Dimension(78, 22) }, BorderLayout.WEST)
        add(comp, BorderLayout.CENTER)
    }

    private fun rowOf(vararg comps: java.awt.Component): JPanel = JPanel(FlowLayout(FlowLayout.LEFT, 4, 0)).apply {
        comps.forEach { add(it) }
    }

    private fun applyGeomButton(onClick: () -> Unit): JButton = JButton("Apply Geometry").apply {
        addActionListener { onClick() }
    }

    private fun fmt(v: Double): String = String.format(Locale.US, "%.2f", v)
}
