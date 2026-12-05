package com.example.cad.io

import com.example.cad.model.CadBlockDefinition
import com.example.cad.model.CadDocument
import com.example.cad.model.CadEntity
import com.example.cad.model.CadEntity.*
import com.example.cad.model.CadLayer
import com.example.cad.model.CadLineType
import com.example.cad.model.CadSourceFormat
import com.example.cad.model.CadUnits
import com.example.cad.model.DimensionType
import com.example.cad.model.Vec2
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class CadTemplatePreset(val id: String, val label: String, val subtitle: String) {
    BLANK("blank", "Blank Sheet", "Clean model space & standard layers"),
    STUDIO_FLOOR_PLAN("arch_floor_plan", "Architectural Plan", "Walls, door block & dimensions"),
    SPUR_GEAR("mech_gear", "Spur Gear 16T", "Mechanical gear & bolt pitch circle"),
    STEEL_PORTAL_FRAME("struct_portal", "Portal Frame", "Steel columns, rafters & hatch"),
    RAILWAY_TURNOUT("rail_turnout", "Railway 1:9", "Main line & diverging turnout")
}

object SampleDrawings {

    fun blankDrawing(
        name: String,
        projectGroup: String = "Default Project",
        units: CadUnits = CadUnits.MILLIMETERS,
        sourceFormat: CadSourceFormat = CadSourceFormat.DXF
    ): CadDocument {
        return CadDocument(
            name = name,
            projectGroup = projectGroup,
            units = units,
            sourceFormat = sourceFormat
        )
    }

    fun instantiateTemplate(
        preset: CadTemplatePreset,
        name: String,
        projectGroup: String = "Default Project",
        units: CadUnits = CadUnits.MILLIMETERS,
        sourceFormat: CadSourceFormat = CadSourceFormat.DWG
    ): CadDocument {
        val base = when (preset) {
            CadTemplatePreset.BLANK -> return blankDrawing(
                name = name,
                projectGroup = projectGroup,
                units = units,
                sourceFormat = sourceFormat
            )
            CadTemplatePreset.STUDIO_FLOOR_PLAN -> architecturalStudioFloorPlan()
            CadTemplatePreset.SPUR_GEAR -> mechanicalGearBracket()
            CadTemplatePreset.STEEL_PORTAL_FRAME -> structuralSteelPortalFrame()
            CadTemplatePreset.RAILWAY_TURNOUT -> railwayTrackTurnoutYard()
        }
        val cleanName = name.ifBlank { base.name }
        val updatedLayouts = base.layouts.map { layout ->
            if (!layout.isModelSpace) {
                layout.copy(titleBlockTitle = cleanName.uppercase())
            } else {
                layout
            }
        }
        return base.copy(
            name = cleanName,
            projectGroup = projectGroup.ifBlank { base.projectGroup },
            units = units,
            sourceFormat = sourceFormat,
            layouts = updatedLayouts,
            lastModifiedMs = System.currentTimeMillis()
        )
    }

    fun architecturalStudioFloorPlan(): CadDocument {
        val layers = listOf(
            CadLayer("0", colorArgb = 0xFFFFFFFF.toInt(), aciColor = 7, lineWeightMm = 0.25f),
            CadLayer("WALLS", colorArgb = 0xFFFFFFFF.toInt(), aciColor = 7, lineWeightMm = 0.45f),
            CadLayer("DOORS_WINDOWS", colorArgb = 0xFF00E5FF.toInt(), aciColor = 4, lineWeightMm = 0.20f),
            CadLayer("FURNITURE", colorArgb = 0xFFFFB300.toInt(), aciColor = 40, lineWeightMm = 0.18f),
            CadLayer("DIMENSIONS", colorArgb = 0xFF00E676.toInt(), aciColor = 3, lineWeightMm = 0.15f),
            CadLayer("CENTERLINES", colorArgb = 0xFFFF5252.toInt(), aciColor = 1, lineType = CadLineType.CENTER, lineWeightMm = 0.13f)
        )

        val doorBlock = CadBlockDefinition(
            name = "DOOR_900",
            basePoint = Vec2.ZERO,
            entities = listOf(
                CadLine(layerName = "DOORS_WINDOWS", start = Vec2(0.0, 0.0), end = Vec2(0.0, 9.0)),
                CadArc(layerName = "DOORS_WINDOWS", center = Vec2(0.0, 0.0), radius = 9.0, startAngleDeg = 0.0, endAngleDeg = 90.0)
            )
        )

        val entities = mutableListOf<CadEntity>(
            // Outer structural walls (in dm/scale: 120 x 80 units = 12.0m x 8.0m)
            CadPolyline(
                layerName = "WALLS",
                points = listOf(Vec2(0.0, 0.0), Vec2(120.0, 0.0), Vec2(120.0, 80.0), Vec2(0.0, 80.0)),
                isClosed = true
            ),
            CadPolyline(
                layerName = "WALLS",
                points = listOf(Vec2(3.0, 3.0), Vec2(117.0, 3.0), Vec2(117.0, 77.0), Vec2(3.0, 77.0)),
                isClosed = true
            ),
            // Interior partition walls
            CadLine(layerName = "WALLS", start = Vec2(65.0, 3.0), end = Vec2(65.0, 48.0)),
            CadLine(layerName = "WALLS", start = Vec2(67.0, 3.0), end = Vec2(67.0, 48.0)),
            CadLine(layerName = "WALLS", start = Vec2(65.0, 48.0), end = Vec2(117.0, 48.0)),
            CadLine(layerName = "WALLS", start = Vec2(65.0, 50.0), end = Vec2(117.0, 50.0)),
            // Door swing block
            CadBlockReference(layerName = "DOORS_WINDOWS", blockName = "DOOR_900", insertionPoint = Vec2(65.0, 34.0)),
            // Windows on top & left walls
            CadLine(layerName = "DOORS_WINDOWS", start = Vec2(20.0, 78.5), end = Vec2(50.0, 78.5)),
            CadLine(layerName = "DOORS_WINDOWS", start = Vec2(80.0, 78.5), end = Vec2(105.0, 78.5)),
            // Conference table & chairs
            CadPolyline(
                layerName = "FURNITURE",
                points = listOf(Vec2(18.0, 26.0), Vec2(48.0, 26.0), Vec2(48.0, 46.0), Vec2(18.0, 46.0)),
                isClosed = true
            ),
            CadCircle(layerName = "FURNITURE", center = Vec2(25.0, 21.0), radius = 2.6),
            CadCircle(layerName = "FURNITURE", center = Vec2(41.0, 21.0), radius = 2.6),
            CadCircle(layerName = "FURNITURE", center = Vec2(25.0, 51.0), radius = 2.6),
            CadCircle(layerName = "FURNITURE", center = Vec2(41.0, 51.0), radius = 2.6),
            // Axis centerline
            CadLine(layerName = "CENTERLINES", start = Vec2(-8.0, 40.0), end = Vec2(128.0, 40.0)),
            // Labels
            CadText(layerName = "FURNITURE", position = Vec2(20.0, 62.0), text = "DESIGN STUDIO", height = 3.5),
            CadText(layerName = "FURNITURE", position = Vec2(76.0, 24.0), text = "LAB BAY", height = 3.2),
            // Dimensions
            CadDimension(
                layerName = "DIMENSIONS",
                dimType = DimensionType.LINEAR,
                p1 = Vec2(0.0, 0.0),
                p2 = Vec2(120.0, 0.0),
                dimLinePoint = Vec2(60.0, -10.0)
            ),
            CadDimension(
                layerName = "DIMENSIONS",
                dimType = DimensionType.LINEAR,
                p1 = Vec2(0.0, 0.0),
                p2 = Vec2(0.0, 80.0),
                dimLinePoint = Vec2(-12.0, 40.0)
            )
        )

        return CadDocument(
            name = "Studio_Floor_Plan",
            projectGroup = "Architectural Samples",
            units = CadUnits.CENTIMETERS,
            layers = layers,
            currentLayerName = "WALLS",
            blocks = mapOf("DOOR_900" to doorBlock),
            entities = entities
        )
    }

    fun mechanicalGearBracket(): CadDocument {
        val layers = listOf(
            CadLayer("0", colorArgb = 0xFFFFFFFF.toInt(), aciColor = 7, lineWeightMm = 0.30f),
            CadLayer("PROFILE", colorArgb = 0xFF00E5FF.toInt(), aciColor = 4, lineWeightMm = 0.35f),
            CadLayer("CENTERLINES", colorArgb = 0xFFFF5252.toInt(), aciColor = 1, lineType = CadLineType.CENTER, lineWeightMm = 0.15f),
            CadLayer("DIMENSIONS", colorArgb = 0xFFFFB300.toInt(), aciColor = 40, lineWeightMm = 0.18f)
        )
        val entities = mutableListOf<CadEntity>()
        val center = Vec2(0.0, 0.0)
        // Concentric bores
        entities.add(CadCircle(layerName = "PROFILE", center = center, radius = 14.0))
        entities.add(CadCircle(layerName = "PROFILE", center = center, radius = 24.0))
        entities.add(CadCircle(layerName = "CENTERLINES", center = center, radius = 34.0))

        // 16-tooth spur gear outline polyline
        val teeth = 16
        val rootR = 40.0
        val tipR = 47.0
        val pts = mutableListOf<Vec2>()
        for (i in 0 until teeth) {
            val baseA = 2.0 * PI * i / teeth
            val step = 2.0 * PI / teeth
            pts.add(Vec2(rootR * cos(baseA), rootR * sin(baseA)))
            pts.add(Vec2(tipR * cos(baseA + step * 0.2), tipR * sin(baseA + step * 0.2)))
            pts.add(Vec2(tipR * cos(baseA + step * 0.55), tipR * sin(baseA + step * 0.55)))
            pts.add(Vec2(rootR * cos(baseA + step * 0.75), rootR * sin(baseA + step * 0.75)))
        }
        entities.add(CadPolyline(layerName = "PROFILE", points = pts, isClosed = true))

        // 6 bolt holes on pitch circle
        for (i in 0 until 6) {
            val a = 2.0 * PI * i / 6.0
            entities.add(CadCircle(layerName = "PROFILE", center = Vec2(34.0 * cos(a), 34.0 * sin(a)), radius = 3.2))
        }

        // Crosshairs
        entities.add(CadLine(layerName = "CENTERLINES", start = Vec2(-56.0, 0.0), end = Vec2(56.0, 0.0)))
        entities.add(CadLine(layerName = "CENTERLINES", start = Vec2(0.0, -56.0), end = Vec2(0.0, 56.0)))

        // Radial & Diameter Dimensions
        entities.add(
            CadDimension(
                layerName = "DIMENSIONS",
                dimType = DimensionType.DIAMETER,
                p1 = center,
                p2 = Vec2(14.0 * cos(PI / 4), 14.0 * sin(PI / 4)),
                dimLinePoint = Vec2(28.0, 28.0)
            )
        )
        entities.add(
            CadDimension(
                layerName = "DIMENSIONS",
                dimType = DimensionType.RADIUS,
                p1 = center,
                p2 = Vec2(tipR * cos(-PI / 6), tipR * sin(-PI / 6)),
                dimLinePoint = Vec2(58.0, -34.0)
            )
        )

        return CadDocument(
            name = "Spur_Gear_Assembly",
            projectGroup = "Mechanical Samples",
            units = CadUnits.MILLIMETERS,
            layers = layers,
            currentLayerName = "PROFILE",
            entities = entities
        )
    }

    fun structuralSteelPortalFrame(): CadDocument {
        val layers = listOf(
            CadLayer("0", colorArgb = 0xFFFFFFFF.toInt(), aciColor = 7, lineWeightMm = 0.25f),
            CadLayer("STEEL_MEMBERS", colorArgb = 0xFF00E5FF.toInt(), aciColor = 4, lineWeightMm = 0.40f),
            CadLayer("CONCRETE_FOUNDATION", colorArgb = 0xFFB0BEC5.toInt(), aciColor = 9, lineWeightMm = 0.30f),
            CadLayer("CENTERLINES", colorArgb = 0xFFFF5252.toInt(), aciColor = 1, lineType = CadLineType.CENTER, lineWeightMm = 0.15f),
            CadLayer("DIMENSIONS", colorArgb = 0xFFFFB300.toInt(), aciColor = 40, lineWeightMm = 0.18f)
        )
        val concretePadLeft = listOf(Vec2(-18.0, -14.0), Vec2(18.0, -14.0), Vec2(18.0, 0.0), Vec2(-18.0, 0.0))
        val concretePadRight = listOf(Vec2(142.0, -14.0), Vec2(178.0, -14.0), Vec2(178.0, 0.0), Vec2(142.0, 0.0))
        val entities = listOf(
            // Reinforced concrete footings + ANSI31/EARTH hatch
            CadPolyline(layerName = "CONCRETE_FOUNDATION", points = concretePadLeft, isClosed = true),
            CadHatch(layerName = "CONCRETE_FOUNDATION", boundary = concretePadLeft, patternName = "ANSI31", scale = 1.1, angleDeg = 45.0),
            CadPolyline(layerName = "CONCRETE_FOUNDATION", points = concretePadRight, isClosed = true),
            CadHatch(layerName = "CONCRETE_FOUNDATION", boundary = concretePadRight, patternName = "ANSI31", scale = 1.1, angleDeg = 45.0),
            // Steel portal frame columns & pitched rafters represented with structural multilines
            CadMultiline(layerName = "STEEL_MEMBERS", points = listOf(Vec2(0.0, 0.0), Vec2(0.0, 72.0), Vec2(80.0, 96.0), Vec2(160.0, 72.0), Vec2(160.0, 0.0)), width = 5.0),
            // Ridge tie & eave beam
            CadLine(layerName = "STEEL_MEMBERS", start = Vec2(2.5, 70.0), end = Vec2(157.5, 70.0)),
            // Structural gridlines
            CadLine(layerName = "CENTERLINES", start = Vec2(0.0, -24.0), end = Vec2(0.0, 108.0)),
            CadLine(layerName = "CENTERLINES", start = Vec2(80.0, -12.0), end = Vec2(80.0, 108.0)),
            CadLine(layerName = "CENTERLINES", start = Vec2(160.0, -24.0), end = Vec2(160.0, 108.0)),
            // Annotations & Dimensions
            CadText(layerName = "0", position = Vec2(46.0, 102.0), text = "PORTAL FRAME SECTION A-A\nIPE 360 STEEL RAFTER", height = 3.2, isMultiline = true),
            CadDimension(layerName = "DIMENSIONS", dimType = DimensionType.LINEAR, p1 = Vec2(0.0, 0.0), p2 = Vec2(160.0, 0.0), dimLinePoint = Vec2(80.0, -26.0)),
            CadDimension(layerName = "DIMENSIONS", dimType = DimensionType.ORDINATE, p1 = Vec2(80.0, 96.0), p2 = Vec2(80.0, 96.0), dimLinePoint = Vec2(80.0, 114.0))
        )
        return CadDocument(
            name = "Structural_Portal_Frame",
            projectGroup = "Civil & Structural",
            units = CadUnits.CENTIMETERS,
            layers = layers,
            currentLayerName = "STEEL_MEMBERS",
            entities = entities
        )
    }

    fun railwayTrackTurnoutYard(): CadDocument {
        val layers = listOf(
            CadLayer("0", colorArgb = 0xFFFFFFFF.toInt(), aciColor = 7, lineWeightMm = 0.25f),
            CadLayer("MAIN_TRACK", colorArgb = 0xFF00E676.toInt(), aciColor = 3, lineWeightMm = 0.35f),
            CadLayer("TURNOUT_BRANCH", colorArgb = 0xFF00E5FF.toInt(), aciColor = 4, lineWeightMm = 0.30f),
            CadLayer("SLEEPERS", colorArgb = 0xFFFFB300.toInt(), aciColor = 40, lineWeightMm = 0.18f),
            CadLayer("CENTERLINES", colorArgb = 0xFFFF5252.toInt(), aciColor = 1, lineType = CadLineType.CENTER, lineWeightMm = 0.13f),
            CadLayer("DIMENSIONS", colorArgb = 0xFF82B1FF.toInt(), aciColor = 5, lineWeightMm = 0.15f)
        )
        val entities = mutableListOf<CadEntity>(
            // Double-rail standard gauge main track
            CadMultiline(layerName = "MAIN_TRACK", points = listOf(Vec2(-20.0, 0.0), Vec2(200.0, 0.0)), width = 14.35),
            // Siding turnout diverging branch
            CadMultiline(layerName = "TURNOUT_BRANCH", points = listOf(Vec2(40.0, 0.0), Vec2(115.0, 32.0), Vec2(200.0, 32.0)), width = 14.35),
            // Centerlines
            CadLine(layerName = "CENTERLINES", start = Vec2(-25.0, 0.0), end = Vec2(205.0, 0.0)),
            CadLine(layerName = "CENTERLINES", start = Vec2(40.0, 0.0), end = Vec2(115.0, 32.0)),
            CadText(layerName = "0", position = Vec2(122.0, 46.0), text = "TURNOUT 1:9 GAUGE 1435mm", height = 3.5),
            CadDimension(layerName = "DIMENSIONS", dimType = DimensionType.LINEAR, p1 = Vec2(0.0, -7.175), p2 = Vec2(0.0, 7.175), dimLinePoint = Vec2(-12.0, 0.0)),
            CadDimension(layerName = "DIMENSIONS", dimType = DimensionType.ALIGNED, p1 = Vec2(40.0, 0.0), p2 = Vec2(115.0, 32.0), dimLinePoint = Vec2(72.0, 26.0))
        )
        // Cross sleepers along main line
        for (i in 0..19) {
            val x = -10.0 + i * 10.5
            entities.add(CadLine(layerName = "SLEEPERS", start = Vec2(x, -11.5), end = Vec2(x, 11.5)))
        }
        return CadDocument(
            name = "Railway_Turnout_1_9",
            projectGroup = "Railway Engineering",
            units = CadUnits.MILLIMETERS,
            layers = layers,
            currentLayerName = "MAIN_TRACK",
            entities = entities
        )
    }

    fun allSampleTemplates(): List<CadDocument> = listOf(
        architecturalStudioFloorPlan(),
        mechanicalGearBracket(),
        structuralSteelPortalFrame(),
        railwayTrackTurnoutYard()
    )
}
