package com.example.cad.engine

import com.example.cad.geometry.CadFormatter
import com.example.cad.geometry.CadSpatialIndex
import com.example.cad.geometry.GeometryEngine
import com.example.cad.model.CadDocument
import com.example.cad.model.CadEntity
import com.example.cad.model.CadEntity.CadDimension
import com.example.cad.model.CadEntity.CadLine
import com.example.cad.model.CadEntity.CadPolyline
import com.example.cad.model.DimensionType
import com.example.cad.model.Vec2
import java.util.Locale
import kotlin.math.abs

data class LineDimensionTarget(
    val entityId: String,
    val start: Vec2,
    val end: Vec2,
    val isPolylineSegment: Boolean
) {
    val length: Double get() = start.distanceTo(end)
}

data class DimensionMeasurement(
    val p1: Vec2,
    val p2: Vec2,
    val length: Double,
    val deltaX: Double,
    val deltaY: Double,
    val angleDeg: Double,
    val formattedLength: String,
    val formattedDetails: String,
    val sourceEntityId: String? = null,
    val isFromLineEntity: Boolean = false
)

/**
 * Pure-Kotlin Dimensioning engine shared by Android & Windows Desktop.
 * Calculates lengths of lines/polyline segments and Euclidean distance + deltas + angle
 * between selected points, and builds associative/styled viewport CadDimension entities.
 */
object CadDimensioningEngine {

    fun measureLineLength(
        line: CadLine,
        doc: CadDocument
    ): DimensionMeasurement = measureSegment(
        p1 = line.start,
        p2 = line.end,
        doc = doc,
        sourceEntityId = line.id,
        isFromLineEntity = true
    )

    fun measurePointsDistance(
        p1: Vec2,
        p2: Vec2,
        doc: CadDocument
    ): DimensionMeasurement = measureSegment(
        p1 = p1,
        p2 = p2,
        doc = doc,
        sourceEntityId = null,
        isFromLineEntity = false
    )

    fun measureSegment(
        p1: Vec2,
        p2: Vec2,
        doc: CadDocument,
        sourceEntityId: String? = null,
        isFromLineEntity: Boolean = sourceEntityId != null
    ): DimensionMeasurement {
        val style = doc.dimensionStyle
        val scale = style.scaleFactor
        val length = p1.distanceTo(p2) * scale
        val dx = (p2.x - p1.x) * scale
        val dy = (p2.y - p1.y) * scale
        val angleDeg = (p2 - p1).angleDeg()
        val prec = style.decimalPrecision.coerceIn(0, 6)
        val u = doc.units.shortLabel

        val formattedLen = CadFormatter.formatLength(
            value = length,
            units = doc.units,
            format = doc.unitFormat,
            precision = prec,
            suppressTrailingZeros = style.suppressTrailingZeros,
            includeUnitSuffix = true
        )
        val dxStr = CadFormatter.formatLength(dx, doc.units, doc.unitFormat, prec, style.suppressTrailingZeros, includeUnitSuffix = true)
        val dyStr = CadFormatter.formatLength(dy, doc.units, doc.unitFormat, prec, style.suppressTrailingZeros, includeUnitSuffix = true)
        val angStr = CadFormatter.formatAngle(angleDeg, doc.angleFormat, doc.anglePrecision)

        val details = "ΔX: $dxStr | ΔY: $dyStr | ∠$angStr"
        return DimensionMeasurement(
            p1 = p1,
            p2 = p2,
            length = length,
            deltaX = dx,
            deltaY = dy,
            angleDeg = angleDeg,
            formattedLength = if (formattedLen.isNotBlank()) formattedLen else String.format(Locale.US, "%.2f %s", length, u),
            formattedDetails = details,
            sourceEntityId = sourceEntityId,
            isFromLineEntity = isFromLineEntity
        )
    }

    /**
     * Finds the closest CadLine or CadPolyline segment under [worldPt] within [tolWorld].
     */
    fun findLineOrSegmentAt(
        worldPt: Vec2,
        doc: CadDocument,
        visibleLayers: Set<String>,
        tolWorld: Double,
        spatialIndex: CadSpatialIndex? = null
    ): LineDimensionTarget? {
        val hit = GeometryEngine.hitTest(
            worldPoint = worldPt,
            entities = doc.entities,
            toleranceWorld = tolWorld,
            blocks = doc.blocks,
            visibleLayerNames = visibleLayers,
            spatialIndex = spatialIndex
        ) ?: return null

        return when (hit) {
            is CadLine -> LineDimensionTarget(
                entityId = hit.id,
                start = hit.start,
                end = hit.end,
                isPolylineSegment = false
            )
            is CadPolyline -> {
                if (hit.points.size < 2) return null
                val segCount = if (hit.isClosed) hit.points.size else hit.points.size - 1
                var bestDist = Double.POSITIVE_INFINITY
                var bestA = hit.points[0]
                var bestB = hit.points[1]
                for (i in 0 until segCount) {
                    val a = hit.points[i]
                    val b = hit.points[(i + 1) % hit.points.size]
                    val (d, _) = GeometryEngine.pointToSegmentDistance(worldPt, a, b)
                    if (d < bestDist) {
                        bestDist = d
                        bestA = a
                        bestB = b
                    }
                }
                if (bestDist <= tolWorld) {
                    LineDimensionTarget(
                        entityId = hit.id,
                        start = bestA,
                        end = bestB,
                        isPolylineSegment = true
                    )
                } else null
            }
            else -> null
        }
    }

    fun buildDimensionEntity(
        p1: Vec2,
        p2: Vec2,
        placementPt: Vec2?,
        doc: CadDocument,
        preferredType: DimensionType = DimensionType.ALIGNED,
        sourceEntityId: String? = null
    ): CadDimension {
        val resolvedType = when (preferredType) {
            DimensionType.LINEAR, DimensionType.ALIGNED -> preferredType
            else -> DimensionType.ALIGNED
        }
        val dimLayer = if (doc.layers.any { it.name.equals("DIMENSIONS", ignoreCase = true) }) {
            doc.layers.first { it.name.equals("DIMENSIONS", ignoreCase = true) }.name
        } else {
            doc.currentLayerName
        }
        val offsetPt = placementPt ?: computeDefaultOffsetPoint(p1, p2, doc.dimensionStyle.textHeight)
        return CadDimension(
            layerName = dimLayer,
            dimType = resolvedType,
            p1 = p1,
            p2 = p2,
            dimLinePoint = offsetPt,
            associatedEntityIds = if (sourceEntityId != null) listOf(sourceEntityId) else emptyList()
        )
    }

    fun computeDefaultOffsetPoint(p1: Vec2, p2: Vec2, textHeight: Double): Vec2 {
        val mid = (p1 + p2) * 0.5
        val len = p1.distanceTo(p2)
        if (len < 1e-6) return mid + Vec2(0.0, maxOf(8.0, textHeight * 3.0))
        val dir = (p2 - p1).normalized()
        var normal = dir.perpendicular()
        // Prefer offsetting upward/rightward for consistent legibility
        if (normal.y < -0.1 || (abs(normal.y) <= 0.1 && normal.x < 0.0)) {
            normal = normal * -1.0
        }
        val offsetDist = maxOf(8.0, textHeight * 3.2, len * 0.12).coerceAtMost(45.0)
        return mid + normal * offsetDist
    }

    fun toReadout(
        measurement: DimensionMeasurement,
        titleOverride: String? = null,
        extraHint: String? = null
    ): MeasurementReadout {
        val title = titleOverride ?: if (measurement.isFromLineEntity) {
            "Line Dimension"
        } else {
            "Point-to-Point Distance"
        }
        val details = if (extraHint.isNullOrBlank()) {
            measurement.formattedDetails
        } else {
            "${measurement.formattedDetails} • $extraHint"
        }
        return MeasurementReadout(
            title = title,
            primaryValue = measurement.formattedLength,
            secondaryDetails = details
        )
    }
}
