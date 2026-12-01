package com.example.cad.geometry

import com.example.cad.model.Bounds2D
import com.example.cad.model.CadBlockDefinition
import com.example.cad.model.CadEntity
import com.example.cad.model.CadEntity.*
import com.example.cad.model.OsnapType
import com.example.cad.model.SnapSettings
import com.example.cad.model.Vec2
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.round
import kotlin.math.sin

data class SnapResult(
    val point: Vec2,
    val osnapType: OsnapType? = null,
    val trackingGuide: Pair<Vec2, Vec2>? = null,
    val label: String? = null,
    val entityId: String? = null,
    val isLocked: Boolean = false,
    val candidateCount: Int = 0
)

data class SnapCandidate(
    val osnapType: OsnapType,
    val point: Vec2,
    val entityId: String? = null
)

data class TouchSnapResolution(
    val snap: SnapResult,
    val candidates: List<SnapCandidate>
)

object SnapEngine {

    /**
     * Converts screen snap aperture into world tolerance while adapting to physical display density
     * so finger-based touch drafting feels generous and consistent across all phone/tablet DPIs.
     */
    fun computeTouchSnapToleranceWorld(
        snapAperturePx: Float,
        density: Float,
        zoom: Double,
        isTouchInput: Boolean = true,
        touchScale: Float = 1.65f
    ): Double {
        val safeDensity = density.coerceIn(1.0f, 4.5f)
        val basePx = max(snapAperturePx.coerceIn(12f, 96f), 22f * safeDensity)
        val effectivePx = if (isTouchInput) (basePx * touchScale).toDouble() else snapAperturePx.toDouble().coerceAtLeast(12.0)
        return effectivePx / zoom.coerceAtLeast(0.05)
    }

    fun detectOsnapCandidates(
        rawWorldPoint: Vec2,
        anchorPoint: Vec2?,
        entities: List<CadEntity>,
        blocks: Map<String, CadBlockDefinition>,
        visibleLayerNames: Set<String>,
        enabledOsnaps: Set<OsnapType>,
        snapToleranceWorld: Double,
        spatialIndex: CadSpatialIndex? = null
    ): List<SnapCandidate> {
        if (enabledOsnaps.isEmpty() || entities.isEmpty()) return emptyList()

        val visibleNearbyEntities = queryVisibleNearbyEntities(
            rawWorldPoint = rawWorldPoint,
            entities = entities,
            visibleLayerNames = visibleLayerNames,
            queryRadius = snapToleranceWorld * 3.5,
            spatialIndex = spatialIndex
        )

        val rawCandidates = mutableListOf<Pair<OsnapType, Vec2>>()
        val candidateList = mutableListOf<SnapCandidate>()

        for (entity in visibleNearbyEntities) {
            if (GeometryEngine.distanceToEntity(rawWorldPoint, entity, blocks) > snapToleranceWorld * 3.5) {
                continue
            }
            rawCandidates.clear()
            collectEntityOsnaps(entity, anchorPoint, rawWorldPoint, enabledOsnaps, blocks, rawCandidates)
            for ((type, pt) in rawCandidates) {
                candidateList.add(SnapCandidate(type, pt, entity.id))
            }
        }

        if (OsnapType.INTERSECTION in enabledOsnaps) {
            rawCandidates.clear()
            collectIntersections(rawWorldPoint, visibleNearbyEntities, blocks, snapToleranceWorld * 2.5, rawCandidates)
            for ((type, pt) in rawCandidates) {
                candidateList.add(SnapCandidate(type, pt))
            }
        }

        return deduplicateAndSortCandidates(rawWorldPoint, candidateList, snapToleranceWorld * 1.45)
    }

    /**
     * Mobile-first touch snapping resolver with magnetic hysteresis, overlapping candidate
     * cycling (Endpoints, Intersections, Midpoints), and explicit snap-target locking.
     */
    fun resolveTouchSnap(
        rawWorldPoint: Vec2,
        anchorPoint: Vec2?,
        entities: List<CadEntity>,
        blocks: Map<String, CadBlockDefinition>,
        visibleLayerNames: Set<String>,
        snapSettings: SnapSettings,
        snapToleranceWorld: Double,
        spatialIndex: CadSpatialIndex? = null,
        previousSnap: SnapResult? = null,
        lockedSnap: SnapResult? = null,
        candidateCycleIndex: Int = 0,
        hysteresisFactor: Double = 1.45
    ): TouchSnapResolution {
        if (lockedSnap != null && lockedSnap.osnapType != null) {
            val pinned = lockedSnap.copy(
                isLocked = true,
                label = lockedSnap.osnapType.shortCode
            )
            return TouchSnapResolution(snap = pinned, candidates = listOf(SnapCandidate(lockedSnap.osnapType, lockedSnap.point, lockedSnap.entityId)))
        }

        val queryRadius = snapToleranceWorld * 3.5
        val visibleNearbyEntities = queryVisibleNearbyEntities(
            rawWorldPoint = rawWorldPoint,
            entities = entities,
            visibleLayerNames = visibleLayerNames,
            queryRadius = queryRadius,
            spatialIndex = spatialIndex
        )

        var sortedCandidates: List<SnapCandidate> = emptyList()
        var bestCandidate: SnapCandidate? = null

        if (snapSettings.osnapEnabled && snapSettings.enabledOsnaps.isNotEmpty()) {
            val rawCandidates = mutableListOf<SnapCandidate>()
            val scratch = mutableListOf<Pair<OsnapType, Vec2>>()

            for (entity in visibleNearbyEntities) {
                if (GeometryEngine.distanceToEntity(rawWorldPoint, entity, blocks) > queryRadius) {
                    continue
                }
                scratch.clear()
                collectEntityOsnaps(entity, anchorPoint, rawWorldPoint, snapSettings.enabledOsnaps, blocks, scratch)
                for ((type, pt) in scratch) {
                    rawCandidates.add(SnapCandidate(type, pt, entity.id))
                }
            }

            if (OsnapType.INTERSECTION in snapSettings.enabledOsnaps) {
                scratch.clear()
                collectIntersections(rawWorldPoint, visibleNearbyEntities, blocks, snapToleranceWorld * 2.5, scratch)
                for ((type, pt) in scratch) {
                    rawCandidates.add(SnapCandidate(type, pt))
                }
            }

            val inAperture = rawCandidates.filter { it.point.distanceTo(rawWorldPoint) <= snapToleranceWorld }
            sortedCandidates = deduplicateAndSortCandidates(rawWorldPoint, inAperture, snapToleranceWorld)

            // Prefer geometric precision points (END, INT, MID, CEN, QUA, PER, TAN) over NEAREST
            val precisionCandidates = sortedCandidates.filter { it.osnapType != OsnapType.NEAREST }
            val activePool = if (precisionCandidates.isNotEmpty()) precisionCandidates else sortedCandidates

            if (activePool.isNotEmpty()) {
                val idx = ((candidateCycleIndex % activePool.size) + activePool.size) % activePool.size
                bestCandidate = activePool[idx]
            }

            // Magnetic hysteresis: hold previous ENDPOINT / INTERSECTION / MIDPOINT lock across slight finger tremor
            val prevType = previousSnap?.osnapType
            if (prevType != null && prevType != OsnapType.NEAREST && prevType in snapSettings.enabledOsnaps && candidateCycleIndex == 0) {
                val prevDist = rawWorldPoint.distanceTo(previousSnap.point)
                if (prevDist <= snapToleranceWorld * hysteresisFactor) {
                    val curBest = bestCandidate
                    val shouldHoldPrev = curBest == null ||
                        curBest.point.distanceTo(previousSnap.point) < 1e-4 ||
                        rawWorldPoint.distanceTo(curBest.point) > prevDist * 0.55
                    if (shouldHoldPrev) {
                        val held = SnapResult(
                            point = previousSnap.point,
                            osnapType = prevType,
                            trackingGuide = previousSnap.trackingGuide,
                            label = prevType.shortCode,
                            entityId = previousSnap.entityId,
                            isLocked = true,
                            candidateCount = sortedCandidates.size.coerceAtLeast(1)
                        )
                        return TouchSnapResolution(snap = held, candidates = sortedCandidates)
                    }
                }
            }
        }

        if (bestCandidate != null) {
            val snapped = SnapResult(
                point = bestCandidate.point,
                osnapType = bestCandidate.osnapType,
                trackingGuide = null,
                label = bestCandidate.osnapType.shortCode,
                entityId = bestCandidate.entityId,
                isLocked = true,
                candidateCount = sortedCandidates.size
            )
            return TouchSnapResolution(snap = snapped, candidates = sortedCandidates)
        }

        // Fall back to Ortho / Polar / OTRACK / Extension / Grid constraints when no OSNAP locked
        val constrained = resolveConstraintFallback(
            rawWorldPoint = rawWorldPoint,
            anchorPoint = anchorPoint,
            visibleNearbyEntities = visibleNearbyEntities,
            snapSettings = snapSettings,
            snapToleranceWorld = snapToleranceWorld,
            previousSnap = previousSnap
        )
        return TouchSnapResolution(snap = constrained, candidates = sortedCandidates)
    }

    fun resolveSnap(
        rawWorldPoint: Vec2,
        anchorPoint: Vec2?,
        entities: List<CadEntity>,
        blocks: Map<String, CadBlockDefinition>,
        visibleLayerNames: Set<String>,
        snapSettings: SnapSettings,
        snapToleranceWorld: Double,
        spatialIndex: CadSpatialIndex? = null
    ): SnapResult = resolveTouchSnap(
        rawWorldPoint = rawWorldPoint,
        anchorPoint = anchorPoint,
        entities = entities,
        blocks = blocks,
        visibleLayerNames = visibleLayerNames,
        snapSettings = snapSettings,
        snapToleranceWorld = snapToleranceWorld,
        spatialIndex = spatialIndex,
        previousSnap = null,
        lockedSnap = null,
        candidateCycleIndex = 0,
        hysteresisFactor = 1.0
    ).snap

    private fun queryVisibleNearbyEntities(
        rawWorldPoint: Vec2,
        entities: List<CadEntity>,
        visibleLayerNames: Set<String>,
        queryRadius: Double,
        spatialIndex: CadSpatialIndex?
    ): List<CadEntity> {
        val visibleUpper = visibleLayerNames.asSequence().map { it.uppercase() }.toSet()
        fun isLayerVisible(layerName: String): Boolean =
            layerName in visibleLayerNames || layerName.uppercase() in visibleUpper

        return if (spatialIndex != null && spatialIndex.entityCount == entities.size) {
            val box = Bounds2D(
                rawWorldPoint.x - queryRadius,
                rawWorldPoint.y - queryRadius,
                rawWorldPoint.x + queryRadius,
                rawWorldPoint.y + queryRadius
            )
            val hits = IntArrayList(64)
            val stamp = spatialIndex.newStampBuffer()
            spatialIndex.queryBounds(box, hits, stamp, 1)
            val out = ArrayList<CadEntity>(hits.size)
            for (k in 0 until hits.size) {
                val e = entities[hits[k]]
                if (isLayerVisible(e.layerName)) out.add(e)
            }
            out
        } else {
            entities.filter { isLayerVisible(it.layerName) }
        }
    }

    private fun deduplicateAndSortCandidates(
        rawWorldPoint: Vec2,
        candidates: List<SnapCandidate>,
        tolerance: Double
    ): List<SnapCandidate> {
        if (candidates.isEmpty()) return emptyList()
        val sorted = candidates.sortedWith(
            Comparator { a, b ->
                val da = a.point.distanceTo(rawWorldPoint)
                val db = b.point.distanceTo(rawWorldPoint)
                val pa = snapPriority(a.osnapType)
                val pb = snapPriority(b.osnapType)
                // If both points are well within touch tolerance and close to each other, let precision priority lead
                when {
                    abs(da - db) <= max(1e-5, tolerance * 0.12) && pa != pb -> pb.compareTo(pa)
                    da != db -> da.compareTo(db)
                    else -> pb.compareTo(pa)
                }
            }
        )
        val deduped = ArrayList<SnapCandidate>(sorted.size)
        for (c in sorted) {
            val dup = deduped.any { it.osnapType == c.osnapType && it.point.distanceTo(c.point) < 1e-4 }
            if (!dup) deduped.add(c)
        }
        return deduped
    }

    private fun resolveConstraintFallback(
        rawWorldPoint: Vec2,
        anchorPoint: Vec2?,
        visibleNearbyEntities: List<CadEntity>,
        snapSettings: SnapSettings,
        snapToleranceWorld: Double,
        previousSnap: SnapResult? = null
    ): SnapResult {
        var constrained = rawWorldPoint
        var trackingGuide: Pair<Vec2, Vec2>? = null
        var bestOsnap: OsnapType? = null

        if (anchorPoint != null) {
            if (snapSettings.orthoMode) {
                val dx = abs(rawWorldPoint.x - anchorPoint.x)
                val dy = abs(rawWorldPoint.y - anchorPoint.y)
                constrained = if (dx >= dy) {
                    Vec2(rawWorldPoint.x, anchorPoint.y)
                } else {
                    Vec2(anchorPoint.x, rawWorldPoint.y)
                }
                trackingGuide = anchorPoint to constrained
            } else if (snapSettings.polarTracking && snapSettings.polarIncrementDeg > 0.0) {
                val v = rawWorldPoint - anchorPoint
                val dist = v.length()
                if (dist > 1e-4) {
                    val angleDeg = v.angleDeg()
                    val inc = snapSettings.polarIncrementDeg
                    val nearestPolar = round(angleDeg / inc) * inc
                    if (abs(angleDeg - nearestPolar) <= 5.5) {
                        constrained = Vec2.fromPolar(anchorPoint, dist, nearestPolar)
                        val farGuide = Vec2.fromPolar(anchorPoint, dist + 200.0, nearestPolar)
                        trackingGuide = anchorPoint to farGuide
                    }
                }
            }
        }

        // OTRACK (Object Snap Tracking) horizontal/vertical alignment from nearby key points or previous snap
        if (snapSettings.osnapTrackingEnabled && snapSettings.osnapEnabled && trackingGuide == null) {
            val trackPt = previousSnap?.takeIf { it.osnapType != null }?.point ?: anchorPoint
            if (trackPt != null && trackPt.distanceTo(constrained) > snapToleranceWorld * 0.4) {
                val dx = abs(constrained.x - trackPt.x)
                val dy = abs(constrained.y - trackPt.y)
                val trackTol = snapToleranceWorld * 0.45
                when {
                    dx < trackTol && dx <= dy -> {
                        constrained = Vec2(trackPt.x, constrained.y)
                        trackingGuide = trackPt to constrained
                    }
                    dy < trackTol -> {
                        constrained = Vec2(constrained.x, trackPt.y)
                        trackingGuide = trackPt to constrained
                    }
                }
            }
        }

        if (snapSettings.osnapEnabled && OsnapType.EXTENSION in snapSettings.enabledOsnaps && trackingGuide == null) {
            for (entity in visibleNearbyEntities) {
                if (entity is CadLine) {
                    val dir = (entity.end - entity.start).normalized()
                    val (d, proj) = GeometryEngine.pointToInfiniteLineDistance(constrained, entity.start, dir, rayOnly = false)
                    if (d < snapToleranceWorld * 0.55) {
                        constrained = proj
                        bestOsnap = OsnapType.EXTENSION
                        val fromEnd = if (proj.distanceTo(entity.start) < proj.distanceTo(entity.end)) entity.start else entity.end
                        trackingGuide = fromEnd to proj
                        break
                    }
                }
            }
        }

        if (snapSettings.gridSnapEnabled &&
            snapSettings.effectiveSnapX > 1e-6 &&
            snapSettings.effectiveSnapY > 1e-6 &&
            bestOsnap == null
        ) {
            val stepX = snapSettings.effectiveSnapX
            val stepY = snapSettings.effectiveSnapY
            constrained = Vec2(
                round(constrained.x / stepX) * stepX,
                round(constrained.y / stepY) * stepY
            )
        }

        return SnapResult(
            point = constrained,
            osnapType = bestOsnap,
            trackingGuide = trackingGuide,
            label = bestOsnap?.shortCode
        )
    }

    private fun snapPriority(type: OsnapType?): Int = when (type) {
        OsnapType.ENDPOINT -> 10
        OsnapType.INTERSECTION -> 9
        OsnapType.NODE -> 8
        OsnapType.MIDPOINT -> 7
        OsnapType.CENTER -> 6
        OsnapType.QUADRANT -> 5
        OsnapType.PERPENDICULAR -> 4
        OsnapType.TANGENT -> 3
        OsnapType.PARALLEL -> 3
        OsnapType.EXTENSION -> 2
        OsnapType.NEAREST -> 1
        null -> 0
    }

    private fun collectEntityOsnaps(
        entity: CadEntity,
        anchor: Vec2?,
        cursor: Vec2,
        enabled: Set<OsnapType>,
        blocks: Map<String, CadBlockDefinition>,
        out: MutableList<Pair<OsnapType, Vec2>>
    ) {
        when (entity) {
            is CadLine -> {
                if (OsnapType.ENDPOINT in enabled) {
                    out.add(OsnapType.ENDPOINT to entity.start)
                    out.add(OsnapType.ENDPOINT to entity.end)
                }
                if (OsnapType.MIDPOINT in enabled) {
                    out.add(OsnapType.MIDPOINT to (entity.start + entity.end) * 0.5)
                }
                if (OsnapType.PERPENDICULAR in enabled && anchor != null) {
                    val ab = entity.end - entity.start
                    val lenSq = ab.lengthSquared()
                    if (lenSq > 1e-9) {
                        val t = (anchor - entity.start).dot(ab) / lenSq
                        if (t in 0.0..1.0) {
                            out.add(OsnapType.PERPENDICULAR to (entity.start + ab * t))
                        }
                    }
                }
                if (OsnapType.PARALLEL in enabled && anchor != null) {
                    val dir = (entity.end - entity.start).normalized()
                    val v = cursor - anchor
                    val dist = v.length()
                    if (dist > 1e-4) {
                        val proj = anchor + dir * v.dot(dir)
                        if (proj.distanceTo(cursor) < max(3.0, dist * 0.12)) {
                            out.add(OsnapType.PARALLEL to proj)
                        }
                    }
                }
                if (OsnapType.NEAREST in enabled) {
                    out.add(OsnapType.NEAREST to GeometryEngine.pointToSegmentDistance(cursor, entity.start, entity.end).second)
                }
            }
            is CadPolyline -> {
                if (OsnapType.ENDPOINT in enabled) {
                    entity.points.forEach { out.add(OsnapType.ENDPOINT to it) }
                }
                if (OsnapType.MIDPOINT in enabled && entity.points.size >= 2) {
                    val count = if (entity.isClosed) entity.points.size else entity.points.size - 1
                    for (i in 0 until count) {
                        out.add(OsnapType.MIDPOINT to (entity.points[i] + entity.points[(i + 1) % entity.points.size]) * 0.5)
                    }
                }
                if (OsnapType.PERPENDICULAR in enabled && anchor != null && entity.points.size >= 2) {
                    val count = if (entity.isClosed) entity.points.size else entity.points.size - 1
                    for (i in 0 until count) {
                        val a = entity.points[i]
                        val b = entity.points[(i + 1) % entity.points.size]
                        val ab = b - a
                        val lenSq = ab.lengthSquared()
                        if (lenSq > 1e-9) {
                            val t = (anchor - a).dot(ab) / lenSq
                            if (t in 0.0..1.0) {
                                out.add(OsnapType.PERPENDICULAR to (a + ab * t))
                            }
                        }
                    }
                }
                if (OsnapType.NEAREST in enabled) {
                    out.add(OsnapType.NEAREST to GeometryEngine.nearestPointOnEntity(cursor, entity, blocks).second)
                }
            }
            is CadCircle -> {
                if (OsnapType.CENTER in enabled) out.add(OsnapType.CENTER to entity.center)
                if (OsnapType.QUADRANT in enabled) {
                    out.add(OsnapType.QUADRANT to Vec2(entity.center.x + entity.radius, entity.center.y))
                    out.add(OsnapType.QUADRANT to Vec2(entity.center.x - entity.radius, entity.center.y))
                    out.add(OsnapType.QUADRANT to Vec2(entity.center.x, entity.center.y + entity.radius))
                    out.add(OsnapType.QUADRANT to Vec2(entity.center.x, entity.center.y - entity.radius))
                }
                if (OsnapType.TANGENT in enabled && anchor != null) {
                    collectCircleTangents(anchor, entity.center, entity.radius).forEach {
                        out.add(OsnapType.TANGENT to it)
                    }
                }
                if (OsnapType.PERPENDICULAR in enabled && anchor != null) {
                    val dir = (anchor - entity.center).normalized()
                    out.add(OsnapType.PERPENDICULAR to (entity.center + dir * entity.radius))
                    out.add(OsnapType.PERPENDICULAR to (entity.center - dir * entity.radius))
                }
                if (OsnapType.NEAREST in enabled) {
                    out.add(OsnapType.NEAREST to GeometryEngine.nearestPointOnEntity(cursor, entity, blocks).second)
                }
            }
            is CadArc -> {
                if (OsnapType.CENTER in enabled) out.add(OsnapType.CENTER to entity.center)
                if (OsnapType.ENDPOINT in enabled) {
                    out.add(OsnapType.ENDPOINT to Vec2.fromPolar(entity.center, entity.radius, entity.startAngleDeg))
                    out.add(OsnapType.ENDPOINT to Vec2.fromPolar(entity.center, entity.radius, entity.endAngleDeg))
                }
                if (OsnapType.MIDPOINT in enabled) {
                    val sweep = GeometryEngine.normalizeSweepDeg(entity.startAngleDeg, entity.endAngleDeg)
                    out.add(OsnapType.MIDPOINT to Vec2.fromPolar(entity.center, entity.radius, entity.startAngleDeg + sweep * 0.5))
                }
                if (OsnapType.QUADRANT in enabled) {
                    listOf(0.0, 90.0, 180.0, 270.0).forEach { qDeg ->
                        if (GeometryEngine.isAngleOnArc(qDeg, entity)) {
                            out.add(OsnapType.QUADRANT to Vec2.fromPolar(entity.center, entity.radius, qDeg))
                        }
                    }
                }
                if (OsnapType.TANGENT in enabled && anchor != null) {
                    collectCircleTangents(anchor, entity.center, entity.radius)
                        .filter { GeometryEngine.isAngleOnArc((it - entity.center).angleDeg(), entity) }
                        .forEach { out.add(OsnapType.TANGENT to it) }
                }
                if (OsnapType.NEAREST in enabled) {
                    out.add(OsnapType.NEAREST to GeometryEngine.nearestPointOnEntity(cursor, entity, blocks).second)
                }
            }
            is CadEllipse -> {
                if (OsnapType.CENTER in enabled) out.add(OsnapType.CENTER to entity.center)
                val minorOffset = entity.majorAxisEndOffset.perpendicular() * entity.minorToMajorRatio
                if (OsnapType.QUADRANT in enabled) {
                    out.add(OsnapType.QUADRANT to (entity.center + entity.majorAxisEndOffset))
                    out.add(OsnapType.QUADRANT to (entity.center - entity.majorAxisEndOffset))
                    out.add(OsnapType.QUADRANT to (entity.center + minorOffset))
                    out.add(OsnapType.QUADRANT to (entity.center - minorOffset))
                }
                if (OsnapType.ENDPOINT in enabled && abs((entity.endParamRad - entity.startParamRad) - 2.0 * PI) > 1e-4) {
                    val sampled = GeometryEngine.sampleEllipsePoints(entity, 48)
                    if (sampled.size >= 2) {
                        out.add(OsnapType.ENDPOINT to sampled.first())
                        out.add(OsnapType.ENDPOINT to sampled.last())
                    }
                }
            }
            is CadSpline -> {
                if (OsnapType.ENDPOINT in enabled && entity.controlPoints.isNotEmpty()) {
                    out.add(OsnapType.ENDPOINT to entity.controlPoints.first())
                    out.add(OsnapType.ENDPOINT to entity.controlPoints.last())
                }
                if (OsnapType.MIDPOINT in enabled && entity.controlPoints.size >= 2) {
                    val sampled = GeometryEngine.sampleSplinePoints(entity, 8)
                    if (sampled.isNotEmpty()) {
                        out.add(OsnapType.MIDPOINT to sampled[sampled.size / 2])
                    }
                }
            }
            is CadPoint -> {
                if (OsnapType.NODE in enabled) {
                    out.add(OsnapType.NODE to entity.position)
                }
                if (OsnapType.ENDPOINT in enabled || OsnapType.NEAREST in enabled) {
                    out.add(OsnapType.ENDPOINT to entity.position)
                }
            }
            is CadRay -> {
                if (OsnapType.ENDPOINT in enabled) out.add(OsnapType.ENDPOINT to entity.origin)
                if (OsnapType.NEAREST in enabled) {
                    out.add(OsnapType.NEAREST to GeometryEngine.pointToInfiniteLineDistance(cursor, entity.origin, entity.direction, rayOnly = true).second)
                }
            }
            is CadXLine -> {
                if (OsnapType.NEAREST in enabled) {
                    out.add(OsnapType.NEAREST to GeometryEngine.pointToInfiniteLineDistance(cursor, entity.origin, entity.direction, rayOnly = false).second)
                }
            }
            is CadBlockReference -> {
                if (OsnapType.ENDPOINT in enabled) out.add(OsnapType.ENDPOINT to entity.insertionPoint)
                val def = blocks[entity.blockName]
                if (def != null) {
                    GeometryEngine.explodeBlockReference(entity, def).forEach { sub ->
                        collectEntityOsnaps(sub, anchor, cursor, enabled, blocks, out)
                    }
                }
            }
            is CadDimension -> {
                if (OsnapType.ENDPOINT in enabled) {
                    out.add(OsnapType.ENDPOINT to entity.p1)
                    out.add(OsnapType.ENDPOINT to entity.p2)
                    out.add(OsnapType.ENDPOINT to entity.dimLinePoint)
                }
                if (OsnapType.MIDPOINT in enabled) {
                    out.add(OsnapType.MIDPOINT to (entity.p1 + entity.p2) * 0.5)
                }
            }
            is CadText -> {
                if (OsnapType.ENDPOINT in enabled) {
                    out.add(OsnapType.ENDPOINT to entity.position)
                }
            }
            is CadHatch -> {
                if (OsnapType.ENDPOINT in enabled) entity.boundary.forEach { out.add(OsnapType.ENDPOINT to it) }
            }
            is CadMultiline -> {
                if (OsnapType.ENDPOINT in enabled) entity.points.forEach { out.add(OsnapType.ENDPOINT to it) }
                if (OsnapType.MIDPOINT in enabled && entity.points.size >= 2) {
                    val count = if (entity.isClosed) entity.points.size else entity.points.size - 1
                    for (i in 0 until count) {
                        out.add(OsnapType.MIDPOINT to (entity.points[i] + entity.points[(i + 1) % entity.points.size]) * 0.5)
                    }
                }
            }
        }
    }

    private fun collectCircleTangents(from: Vec2, center: Vec2, radius: Double): List<Vec2> {
        val d = from.distanceTo(center)
        if (d <= radius + 1e-6) return emptyList()
        val baseAngle = atan2(from.y - center.y, from.x - center.x)
        val alpha = acos((radius / d).coerceIn(-1.0, 1.0))
        return listOf(
            Vec2(center.x + radius * cos(baseAngle + alpha), center.y + radius * sin(baseAngle + alpha)),
            Vec2(center.x + radius * cos(baseAngle - alpha), center.y + radius * sin(baseAngle - alpha))
        )
    }

    private fun collectIntersections(
        cursor: Vec2,
        entities: List<CadEntity>,
        blocks: Map<String, CadBlockDefinition>,
        radius: Double,
        out: MutableList<Pair<OsnapType, Vec2>>
    ) {
        val nearby = entities.filter { GeometryEngine.distanceToEntity(cursor, it, blocks) <= radius }.take(24)
        val seen = ArrayList<Vec2>(16)
        for (i in nearby.indices) {
            for (j in i + 1 until nearby.size) {
                val pts = GeometryEngine.entityIntersections(nearby[i], nearby[j], blocks)
                for (pt in pts) {
                    if (pt.distanceTo(cursor) <= radius * 1.6 && seen.none { it.distanceTo(pt) < 1e-4 }) {
                        seen.add(pt)
                        out.add(OsnapType.INTERSECTION to pt)
                    }
                }
            }
        }
    }
}
