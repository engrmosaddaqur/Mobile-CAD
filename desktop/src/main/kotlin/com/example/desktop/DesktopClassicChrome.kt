package com.example.desktop

import com.example.cad.engine.CommandProcessor
import com.example.cad.engine.DrawTool
import com.example.cad.engine.ModifyTool
import com.example.cad.io.SampleDrawings
import com.example.cad.model.CadDocument
import com.example.cad.model.CadSourceFormat
import com.example.cad.model.CanvasBackgroundTheme
import com.example.cad.model.DimensionType
import com.example.cad.model.WorkspaceCustomizationConfig
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.GridLayout
import java.awt.Image
import java.awt.Insets
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import javax.imageio.ImageIO
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.ImageIcon
import javax.swing.JButton
import javax.swing.JComboBox
import javax.swing.JLabel
import javax.swing.JMenu
import javax.swing.JMenuBar
import javax.swing.JMenuItem
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.JToolBar
import javax.swing.SwingConstants
import javax.swing.border.EmptyBorder

interface ClassicDesktopActions {
    fun getDocument(): CadDocument
    fun loadSample(doc: CadDocument)
    fun openDrawing()
    fun saveDrawing(saveAs: Boolean)
    fun exportWithSettings()
    fun plotPreview()

    fun undo()
    fun redo()
    fun cutSelection()
    fun copySelection()
    fun pasteSelection()
    fun selectAll()
    fun deselectAll()
    fun eraseSelection()

    fun setSelectTool()
    fun setPanTool()
    fun zoomIn()
    fun zoomOut()
    fun zoomExtents()
    fun zoomPrevious()
    fun zoomWindow()
    fun setBackgroundTheme(theme: CanvasBackgroundTheme)
    fun toggleFullScreen()

    fun runCommand(cmd: String)
    fun finishCommand()
    fun closePolylineCommand()
    fun cancelCommand()

    fun openLayerManager()
    fun openBlocksManager()
    fun openExplorerPanel()
    fun openDesignPropsPanel()
    fun openTextStyleManager()
    fun openDimStyleManager()
    fun openUnitsDialog()
    fun openDraftingSettings()
    fun openCustomizeDialog()
    fun selectLayerFromToolbar(layerName: String)

    fun toggleOsnap()
    fun toggleGrid()
    fun toggleGridSnap()
    fun toggleOrtho()
    fun togglePolar()
    fun toggleOtrack()
    fun toggleLineweight()
    fun toggleDynamicInput()

    fun switchLayout(layoutId: String)
    fun addLayout()
    fun renameActiveLayout()
    fun deleteActiveLayout()

    fun expressIsolateCurrentLayer()
    fun expressShowAllLayers()
    fun expressUnlockAllLayers()
    fun expressPurgeUnusedLayers()
    fun expressDimensionSelectedLines()

    fun toggleDrawToolbar()
    fun toggleModifyToolbar()
    fun toggleDimensionToolbar()
    fun toggleInspectorPanel()
    fun showAboutDialog()
    fun showCommandHelp()
    fun exitApp()
}

object DesktopClassicChrome {

    fun loadAppIconImage(): Image? {
        return try {
            DesktopClassicChrome::class.java.getResourceAsStream("/cadmaster_icon.png")?.use { ImageIO.read(it) }
        } catch (_: Exception) {
            null
        }
    }

    fun buildClassicMenuBar(actions: ClassicDesktopActions): JMenuBar {
        val bar = JMenuBar().apply {
            background = DesktopTheme.BG_PANEL
            border = BorderFactory.createMatteBorder(0, 0, 1, 0, DesktopTheme.BORDER)
        }
        fun menu(title: String, block: JMenu.() -> Unit): JMenu = JMenu(title).apply {
            foreground = DesktopTheme.TEXT_PRIMARY
            block()
        }
        fun item(label: String, onClick: () -> Unit): JMenuItem = JMenuItem(label).apply {
            addActionListener { onClick() }
        }

        // 1. File
        bar.add(menu("File") {
            add(item("New Blank DWG Drawing") { actions.loadSample(SampleDrawings.blankDrawing("Drawing1", sourceFormat = CadSourceFormat.DWG)) })
            add(item("New Blank DXF Drawing") { actions.loadSample(SampleDrawings.blankDrawing("Drawing1", sourceFormat = CadSourceFormat.DXF)) })
            add(JMenu("New from Sample Template").apply {
                SampleDrawings.allSampleTemplates().forEach { tpl ->
                    add(item("${tpl.name} (${tpl.projectGroup})") { actions.loadSample(tpl) })
                }
            })
            addSeparator()
            add(item("Open (.cadmaster / .dwg / .dxf)...   Ctrl+O") { actions.openDrawing() })
            add(item("Save...   Ctrl+S") { actions.saveDrawing(false) })
            add(item("Save As (.dwg / .cadmaster / .dxf)...") { actions.saveDrawing(true) })
            add(item("Export (PDF / SVG / PNG / JPG / DWG / DXF / CADMASTER)...") { actions.exportWithSettings() })
            addSeparator()
            add(item("Plot / Print Preview...   Ctrl+P") { actions.plotPreview() })
            addSeparator()
            add(item("Exit Mobile CAD") { actions.exitApp() })
        })

        // 2. Edit
        bar.add(menu("Edit") {
            add(item("Undo   Ctrl+Z") { actions.undo() })
            add(item("Redo   Ctrl+Y") { actions.redo() })
            addSeparator()
            add(item("Cut   Ctrl+X") { actions.cutSelection() })
            add(item("Copy   Ctrl+C") { actions.copySelection() })
            add(item("Paste   Ctrl+V") { actions.pasteSelection() })
            addSeparator()
            add(item("Select All   Ctrl+A") { actions.selectAll() })
            add(item("Deselect All   Esc") { actions.deselectAll() })
            add(item("Erase   Del") { actions.eraseSelection() })
        })

        // 3. View
        bar.add(menu("View") {
            add(item("Pan") { actions.setPanTool() })
            add(item("Zoom In") { actions.zoomIn() })
            add(item("Zoom Out") { actions.zoomOut() })
            add(item("Zoom Extents   (Z E)") { actions.zoomExtents() })
            add(item("Zoom Previous   (Z P)") { actions.zoomPrevious() })
            add(item("Zoom Window   (Z W)") { actions.zoomWindow() })
            addSeparator()
            add(item("Model Space") { actions.switchLayout("model") })
            add(item("New Paper Layout") { actions.addLayout() })
            addSeparator()
            add(item("Toggle Full Screen Canvas   F11") { actions.toggleFullScreen() })
            add(JMenu("Canvas Theme").apply {
                CanvasBackgroundTheme.entries.forEach { t ->
                    add(item(t.label) { actions.setBackgroundTheme(t) })
                }
            })
        })

        // 4. Insert
        bar.add(menu("Insert") {
            add(item("Block Reference... (I)") { actions.runCommand("INSERT") })
            add(item("Create Block Definition... (B)") { actions.runCommand("BLOCK") })
            add(item("Blocks Manager...") { actions.openBlocksManager() })
            addSeparator()
            add(item("Hatch Fill... (H)") { actions.runCommand("HATCH") })
            add(item("Boundary... (BO)") { actions.runCommand("BOUNDARY") })
            add(item("Single-Line Text (T)") { actions.runCommand("TEXT") })
            add(item("Multiline Text (MT)") { actions.runCommand("MTEXT") })
            add(item("New Paper Space Layout") { actions.addLayout() })
        })

        // 5. Format
        bar.add(menu("Format") {
            add(item("Layer Properties Manager... (LA)") { actions.openLayerManager() })
            add(item("Text Style... (ST)") { actions.openTextStyleManager() })
            add(item("Dimension Style... (DST)") { actions.openDimStyleManager() })
            add(item("Units... (UN)") { actions.openUnitsDialog() })
            add(item("Design Properties...") { actions.openDesignPropsPanel() })
        })

        // 6. Tools
        bar.add(menu("Tools") {
            add(item("Drafting Settings (OSNAP / Grid / Polar)... (DS)") { actions.openDraftingSettings() })
            add(item("Customize Workspace & Shortcuts... (CUI)") { actions.openCustomizeDialog() })
            addSeparator()
            add(item("Distance (DIST)") { actions.runCommand("DIST") })
            add(item("Area (AREA)") { actions.runCommand("AREA") })
            add(item("Perimeter (PERIMETER)") { actions.runCommand("PERIMETER") })
            add(item("Radius (MRADIUS)") { actions.runCommand("MRADIUS") })
            add(item("Diameter (MDIAMETER)") { actions.runCommand("MDIAMETER") })
            add(item("Angle (MANGLE)") { actions.runCommand("MANGLE") })
            add(item("Coordinate ID (ID)") { actions.runCommand("ID") })
            addSeparator()
            add(item("Drawing Explorer") { actions.openExplorerPanel() })
        })

        // 7. Draw
        bar.add(menu("Draw") {
            DrawTool.entries.forEach { dt ->
                add(item("${dt.label} (${dt.commandName})") { actions.runCommand(dt.commandName) })
            }
        })

        // 8. Modify
        bar.add(menu("Modify") {
            ModifyTool.entries.filterNot { it == ModifyTool.DELETE }.forEach { mt ->
                add(item("${mt.label} (${mt.commandName})") { actions.runCommand(mt.commandName) })
            }
        })

        // 9. Dimension
        bar.add(menu("Dimension") {
            add(item("Smart Dimension (DIM)") { actions.runCommand("DIM") })
            DimensionType.entries.forEach { dim ->
                add(item("${dim.label} (${dim.commandName})") { actions.runCommand(dim.commandName) })
            }
            addSeparator()
            add(item("Dimension Selected Lines") { actions.expressDimensionSelectedLines() })
            add(item("Dimension Style Manager... (DST)") { actions.openDimStyleManager() })
        })

        // 10. Express
        bar.add(menu("Express") {
            add(item("Isolate Active Layer") { actions.expressIsolateCurrentLayer() })
            add(item("Show & Thaw All Layers") { actions.expressShowAllLayers() })
            add(item("Unlock All Layers") { actions.expressUnlockAllLayers() })
            add(item("Purge Unused Layers") { actions.expressPurgeUnusedLayers() })
            addSeparator()
            add(item("Auto-Dimension Selected Lines") { actions.expressDimensionSelectedLines() })
            add(item("Boundary from Point (BO)") { actions.runCommand("BOUNDARY") })
        })

        // 11. Window
        bar.add(menu("Window") {
            add(item("Toggle DRAW Vertical Toolbar") { actions.toggleDrawToolbar() })
            add(item("Toggle MODIFY Vertical Toolbar") { actions.toggleModifyToolbar() })
            add(item("Toggle DIMENSION Vertical Toolbar") { actions.toggleDimensionToolbar() })
            add(item("Toggle Right Docking Inspector") { actions.toggleInspectorPanel() })
            addSeparator()
            add(item("Inspector: Layers") { actions.openLayerManager() })
            add(item("Inspector: Blocks") { actions.openBlocksManager() })
            add(item("Inspector: Design Properties") { actions.openDesignPropsPanel() })
            add(item("Inspector: Drawing Explorer") { actions.openExplorerPanel() })
            add(item("Zoom Extents") { actions.zoomExtents() })
        })

        // 12. Help
        bar.add(menu("Help") {
            add(item("CAD Command Reference") { actions.showCommandHelp() })
            add(item("About Mobile CAD") { actions.showAboutDialog() })
        })

        return bar
    }

    fun buildClassicTitleStrip(
        iconImage: Image?,
        titleTextLabel: JLabel,
        docMetaLabel: JLabel
    ): JPanel = JPanel(BorderLayout()).apply {
        background = Color(0x0B111A)
        border = BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 1, 0, DesktopTheme.BORDER),
            EmptyBorder(4, 10, 4, 10)
        )
        val left = JPanel(FlowLayout(FlowLayout.LEFT, 8, 0)).apply {
            isOpaque = false
            if (iconImage != null) {
                add(JLabel(ImageIcon(iconImage.getScaledInstance(20, 20, Image.SCALE_SMOOTH))))
            }
            titleTextLabel.font = Font(Font.SANS_SERIF, Font.BOLD, 13)
            titleTextLabel.foreground = Color(0xF8FAFC)
            add(titleTextLabel)
        }
        docMetaLabel.font = Font(Font.MONOSPACED, Font.PLAIN, 11)
        docMetaLabel.foreground = DesktopTheme.ACCENT_CYAN
        add(left, BorderLayout.WEST)
        add(docMetaLabel, BorderLayout.EAST)
    }

    fun buildStandardToolbar(
        actions: ClassicDesktopActions,
        layerCombo: JComboBox<String>
    ): JToolBar = JToolBar("Standard", JToolBar.HORIZONTAL).apply {
        isFloatable = false
        background = DesktopTheme.BG_PANEL
        border = BorderFactory.createMatteBorder(0, 0, 1, 0, DesktopTheme.BORDER)

        fun iconBtn(iconId: String, tip: String, onClick: () -> Unit): JButton = JButton(
            DesktopToolbarIcons.standardActionIcon(iconId, 18)
        ).apply {
            toolTipText = tip
            background = DesktopTheme.BG_ELEVATED
            margin = Insets(3, 5, 3, 5)
            isFocusPainted = false
            addActionListener { onClick() }
        }

        add(iconBtn("NEW", "New Blank DWG Drawing") { actions.loadSample(SampleDrawings.blankDrawing("Drawing1", sourceFormat = CadSourceFormat.DWG)) })
        add(iconBtn("OPEN", "Open (.cadmaster / .dwg / .dxf) [Ctrl+O]") { actions.openDrawing() })
        add(iconBtn("SAVE", "Save Drawing [Ctrl+S]") { actions.saveDrawing(false) })
        add(iconBtn("SAVEAS", "Save As (.dwg / .cadmaster / .dxf)...") { actions.saveDrawing(true) })
        add(iconBtn("EXPORT", "Export (PDF / SVG / PNG / DXF / DWG / CADMASTER)") { actions.exportWithSettings() })
        add(iconBtn("PRINT", "Plot / Print Preview [Ctrl+P]") { actions.plotPreview() })
        addSeparator()
        add(iconBtn("CUT", "Cut [Ctrl+X]") { actions.cutSelection() })
        add(iconBtn("COPYCLIP", "Copy [Ctrl+C]") { actions.copySelection() })
        add(iconBtn("PASTECLIP", "Paste [Ctrl+V]") { actions.pasteSelection() })
        addSeparator()
        add(iconBtn("UNDO", "Undo [Ctrl+Z]") { actions.undo() })
        add(iconBtn("REDO", "Redo [Ctrl+Y]") { actions.redo() })
        addSeparator()
        add(iconBtn("SELECT", "Select Tool [Esc]") { actions.setSelectTool() })
        add(iconBtn("PAN", "Pan Canvas") { actions.setPanTool() })
        add(iconBtn("ZOOM_IN", "Zoom In") { actions.zoomIn() })
        add(iconBtn("ZOOM_OUT", "Zoom Out") { actions.zoomOut() })
        add(iconBtn("ZOOM_EXTENTS", "Zoom Extents (ZE)") { actions.zoomExtents() })
        add(iconBtn("ZOOM_WINDOW", "Zoom Window (ZW)") { actions.zoomWindow() })
        addSeparator()
        add(DesktopTheme.label(" Layer: ", muted = true))
        layerCombo.preferredSize = Dimension(145, 26)
        layerCombo.maximumSize = Dimension(165, 26)
        add(layerCombo)
        add(DesktopTheme.button("Layers").apply {
            margin = Insets(2, 7, 2, 7)
            addActionListener { actions.openLayerManager() }
        })
        add(DesktopTheme.button("CUI").apply {
            margin = Insets(2, 7, 2, 7)
            toolTipText = "Customize Workspace Tools, Shortcuts & GPU"
            addActionListener { actions.openCustomizeDialog() }
        })
    }

    fun buildVerticalDrawColumn(
        customization: WorkspaceCustomizationConfig,
        collapsed: Boolean,
        onToggleCollapse: () -> Unit,
        actions: ClassicDesktopActions
    ): JPanel = JPanel(BorderLayout()).apply {
        background = DesktopTheme.BG_PANEL
        border = BorderFactory.createMatteBorder(0, 0, 0, 1, DesktopTheme.BORDER)
        val header = JPanel(BorderLayout()).apply {
            background = Color(0x1E293B)
            border = EmptyBorder(3, 4, 3, 4)
            add(JLabel(if (collapsed) "D" else "DRAW").apply {
                foreground = DesktopTheme.ACCENT_CYAN
                font = Font(Font.SANS_SERIF, Font.BOLD, 10)
            }, BorderLayout.WEST)
            add(JButton(if (collapsed) "▸" else "▾").apply {
                margin = Insets(0, 3, 0, 3)
                font = Font(Font.SANS_SERIF, Font.PLAIN, 10)
                toolTipText = "Collapse/Expand Draw Toolbar"
                addActionListener { onToggleCollapse() }
            }, BorderLayout.EAST)
        }
        add(header, BorderLayout.NORTH)
        if (!collapsed) {
            val grid = JPanel(GridLayout(0, 1, 2, 2)).apply {
                background = DesktopTheme.BG_PANEL
                border = EmptyBorder(4, 3, 4, 3)
                val ordered = customization.orderedToolsForCategory("DRAW")
                ordered.forEach { pref ->
                    val tool = DrawTool.entries.firstOrNull { it.commandName.equals(pref.commandTrigger, ignoreCase = true) }
                    val icon = tool?.let { DesktopToolbarIcons.drawToolIcon(it, 18) }
                    add(JButton(icon).apply {
                        text = null
                        toolTipText = "${pref.effectiveLabel} (${pref.commandTrigger})"
                        preferredSize = Dimension(32, 30)
                        background = DesktopTheme.BG_ELEVATED
                        margin = Insets(2, 2, 2, 2)
                        isFocusPainted = false
                        addActionListener { actions.runCommand(pref.commandTrigger) }
                    })
                }
            }
            add(JScrollPane(grid).apply {
                border = null
                horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
                verticalScrollBar.unitIncrement = 14
            }, BorderLayout.CENTER)
        }
    }

    fun buildVerticalModifyColumn(
        customization: WorkspaceCustomizationConfig,
        collapsed: Boolean,
        onToggleCollapse: () -> Unit,
        actions: ClassicDesktopActions
    ): JPanel = JPanel(BorderLayout()).apply {
        background = DesktopTheme.BG_PANEL
        border = BorderFactory.createMatteBorder(0, 0, 0, 1, DesktopTheme.BORDER)
        val header = JPanel(BorderLayout()).apply {
            background = Color(0x1E293B)
            border = EmptyBorder(3, 4, 3, 4)
            add(JLabel(if (collapsed) "M" else "MOD").apply {
                foreground = DesktopTheme.ACCENT_AMBER
                font = Font(Font.SANS_SERIF, Font.BOLD, 10)
            }, BorderLayout.WEST)
            add(JButton(if (collapsed) "▸" else "▾").apply {
                margin = Insets(0, 3, 0, 3)
                font = Font(Font.SANS_SERIF, Font.PLAIN, 10)
                toolTipText = "Collapse/Expand Modify Toolbar"
                addActionListener { onToggleCollapse() }
            }, BorderLayout.EAST)
        }
        add(header, BorderLayout.NORTH)
        if (!collapsed) {
            val grid = JPanel(GridLayout(0, 1, 2, 2)).apply {
                background = DesktopTheme.BG_PANEL
                border = EmptyBorder(4, 3, 4, 3)
                val ordered = customization.orderedToolsForCategory("MODIFY")
                ordered.forEach { pref ->
                    val tool = ModifyTool.entries.firstOrNull { it.commandName.equals(pref.commandTrigger, ignoreCase = true) }
                    val icon = tool?.let { DesktopToolbarIcons.modifyToolIcon(it, 18) }
                    add(JButton(icon).apply {
                        text = null
                        toolTipText = "${pref.effectiveLabel} (${pref.commandTrigger})"
                        preferredSize = Dimension(32, 30)
                        background = DesktopTheme.BG_ELEVATED
                        margin = Insets(2, 2, 2, 2)
                        isFocusPainted = false
                        addActionListener { actions.runCommand(pref.commandTrigger) }
                    })
                }
            }
            add(JScrollPane(grid).apply {
                border = null
                horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
                verticalScrollBar.unitIncrement = 14
            }, BorderLayout.CENTER)
        }
    }

    fun buildRightDimensionToolbar(
        collapsed: Boolean,
        onToggleCollapse: () -> Unit,
        actions: ClassicDesktopActions
    ): JPanel = JPanel(BorderLayout()).apply {
        background = DesktopTheme.BG_PANEL
        border = BorderFactory.createMatteBorder(0, 1, 0, 1, DesktopTheme.BORDER)
        val header = JPanel(BorderLayout()).apply {
            background = Color(0x1E293B)
            border = EmptyBorder(3, 4, 3, 4)
            add(JLabel(if (collapsed) "D" else "DIM").apply {
                foreground = DesktopTheme.ACCENT_GREEN
                font = Font(Font.SANS_SERIF, Font.BOLD, 10)
            }, BorderLayout.WEST)
            add(JButton(if (collapsed) "◂" else "▾").apply {
                margin = Insets(0, 3, 0, 3)
                font = Font(Font.SANS_SERIF, Font.PLAIN, 10)
                toolTipText = "Collapse/Expand Dimension Toolbar"
                addActionListener { onToggleCollapse() }
            }, BorderLayout.EAST)
        }
        add(header, BorderLayout.NORTH)
        if (!collapsed) {
            val grid = JPanel(GridLayout(0, 1, 2, 2)).apply {
                background = DesktopTheme.BG_PANEL
                border = EmptyBorder(4, 3, 4, 3)
                add(JButton(DesktopToolbarIcons.dimensionToolIcon(null, 18)).apply {
                    toolTipText = "Smart Dimension (DIM)"
                    preferredSize = Dimension(32, 30)
                    background = DesktopTheme.BG_ELEVATED
                    addActionListener { actions.runCommand("DIM") }
                })
                DimensionType.entries.forEach { dim ->
                    add(JButton(DesktopToolbarIcons.dimensionToolIcon(dim, 18)).apply {
                        toolTipText = "${dim.label} (${dim.commandName})"
                        preferredSize = Dimension(32, 30)
                        background = DesktopTheme.BG_ELEVATED
                        addActionListener { actions.runCommand(dim.commandName) }
                    })
                }
                add(DesktopTheme.button("DST").apply {
                    toolTipText = "Dimension Style Manager (DST)"
                    font = Font(Font.MONOSPACED, Font.BOLD, 9)
                    margin = Insets(2, 2, 2, 2)
                    addActionListener { actions.openDimStyleManager() }
                })
            }
            add(JScrollPane(grid).apply {
                border = null
                horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
                verticalScrollBar.unitIncrement = 14
            }, BorderLayout.CENTER)
        }
    }

    fun populateLayoutTabsBar(panel: JPanel, doc: CadDocument, actions: ClassicDesktopActions) {
        panel.removeAll()
        panel.layout = FlowLayout(FlowLayout.LEFT, 4, 3)
        panel.background = Color(0x0F1722)
        panel.border = BorderFactory.createMatteBorder(1, 0, 0, 0, DesktopTheme.BORDER)

        doc.layouts.forEach { layout ->
            val active = layout.id == doc.activeLayoutId
            panel.add(JButton(layout.name).apply {
                margin = Insets(2, 10, 2, 10)
                font = Font(Font.SANS_SERIF, if (active) Font.BOLD else Font.PLAIN, 11)
                background = if (active) Color(0x00, 0x5B, 0x6E) else DesktopTheme.BG_ELEVATED
                foreground = if (active) DesktopTheme.ACCENT_CYAN else DesktopTheme.TEXT_MUTED
                isFocusPainted = false
                addActionListener { actions.switchLayout(layout.id) }
            })
        }
        panel.add(DesktopTheme.button("+").apply {
            toolTipText = "Add New Paper Layout"
            margin = Insets(2, 7, 2, 7)
            addActionListener { actions.addLayout() }
        })
        if (!doc.activeLayout.isModelSpace) {
            panel.add(DesktopTheme.button("Rename").apply {
                margin = Insets(2, 7, 2, 7)
                addActionListener { actions.renameActiveLayout() }
            })
            panel.add(DesktopTheme.button("Del").apply {
                margin = Insets(2, 7, 2, 7)
                addActionListener { actions.deleteActiveLayout() }
            })
        }
        panel.revalidate()
        panel.repaint()
    }

    fun buildCommandHistoryArea(): JTextArea = JTextArea(3, 60).apply {
        isEditable = false
        background = Color(0x09, 0x0E, 0x15)
        foreground = Color(0xCB, 0xD5, 0xE1)
        font = Font(Font.MONOSPACED, Font.PLAIN, 11)
        lineWrap = true
        wrapStyleWord = true
        border = EmptyBorder(3, 6, 3, 6)
    }

    fun attachAutocompleteToCommandField(
        field: JTextField,
        suggestLabel: JLabel,
        onSubmit: (String) -> Unit
    ) {
        val typedHistory = mutableListOf<String>()
        var historyCursor = -1

        field.addActionListener {
            val raw = field.text
            if (raw.isNotBlank()) {
                typedHistory.add(0, raw)
                if (typedHistory.size > 50) typedHistory.removeAt(typedHistory.lastIndex)
            }
            historyCursor = -1
            field.text = ""
            suggestLabel.text = ""
            onSubmit(raw)
        }
        field.addKeyListener(object : KeyAdapter() {
            override fun keyReleased(e: KeyEvent) {
                if (e.keyCode == KeyEvent.VK_UP && typedHistory.isNotEmpty()) {
                    historyCursor = (historyCursor + 1).coerceAtMost(typedHistory.lastIndex)
                    field.text = typedHistory[historyCursor]
                    return
                }
                if (e.keyCode == KeyEvent.VK_DOWN) {
                    if (historyCursor > 0) {
                        historyCursor--
                        field.text = typedHistory[historyCursor]
                    } else {
                        historyCursor = -1
                        field.text = ""
                    }
                    return
                }
                val q = field.text.trim().uppercase()
                if (q.isEmpty()) {
                    suggestLabel.text = ""
                } else {
                    val matches = CommandProcessor.allKnownCommands.filter { it.startsWith(q) }.take(5)
                    suggestLabel.text = if (matches.isEmpty()) "" else "Matches: ${matches.joinToString(", ")}"
                }
            }
        })
    }
}
