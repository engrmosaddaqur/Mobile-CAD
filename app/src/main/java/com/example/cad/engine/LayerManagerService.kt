package com.example.cad.engine

import com.example.cad.model.AciColors
import com.example.cad.model.CadDocument
import com.example.cad.model.CadLayer
import com.example.cad.model.CadLineType
import com.example.cad.model.LayerFilterMode
import com.example.cad.model.LayerOperationResult
import com.example.cad.model.LayerSortOrder
import com.example.cad.model.LayerStateSnapshot
import com.example.cad.model.LayerUsageSummary

/**
 * Pure-Kotlin service for managing drawing layers across Android and Desktop CAD engines.
 *
 * Handles creation, visibility toggling, freezing, locking, renaming, purging, isolation,
 * single-pass usage analysis for large drawings, and layer state snapshots without mutating
 * caller state in place so every change pairs cleanly with [UndoRedoManager].
 */
object LayerManagerService {

    const val DEFAULT_LAYER_NAME = "0"

    fun createLayer(
        doc: CadDocument,
        name: String,
        colorArgb: Int = AciColors.toArgb(7),
        aciColor: Int = 7,
        lineType: CadLineType = CadLineType.CONTINUOUS,
        lineWeightMm: Float = 0.25f,
        isPlottable: Boolean = true,
        setAsCurrent: Boolean = true,
        description: String = ""
    ): LayerOperationResult {
        val clean = sanitizeLayerName(name)
        if (clean.isEmpty()) {
            return LayerOperationResult(
                document = doc,
                targetLayer = null,
                actionLabel = "Create Layer",
                changed = false,
                message = "Layer name cannot be empty."
            )
        }
        val existing = findLayer(doc, clean)
        if (existing != null) {
            return LayerOperationResult(
                document = doc,
                targetLayer = existing,
                actionLabel = "Create Layer",
                changed = false,
                message = "Layer '${existing.name}' already exists."
            )
        }

        val newLayer = CadLayer(
            name = clean,
            colorArgb = colorArgb,
            aciColor = aciColor.coerceIn(1, 255),
            lineType = lineType,
            lineWeightMm = lineWeightMm.coerceIn(0.05f, 2.11f),
            isOn = true,
            isFrozen = false,
            isLocked = false,
            isPlottable = isPlottable,
            description = description.trim()
        )
        val nextCurrent = if (setAsCurrent) clean else doc.currentLayerName
        val nextDoc = doc.copy(
            layers = doc.layers + newLayer,
            currentLayerName = nextCurrent,
            isDirty = true
        )
        return LayerOperationResult(
            document = nextDoc,
            targetLayer = newLayer,
            actionLabel = "Create Layer '$clean'",
            changed = true,
            message = "Created layer '$clean'"
        )
    }

    fun setCurrentLayer(doc: CadDocument, name: String): LayerOperationResult {
        val target = findLayer(doc, name)
            ?: return LayerOperationResult(
                document = doc,
                targetLayer = null,
                actionLabel = "Set Current Layer",
                changed = false,
                message = "Layer '$name' not found."
            )
        if (doc.currentLayerName.equals(target.name, ignoreCase = true)) {
            return LayerOperationResult(
                document = doc,
                targetLayer = target,
                actionLabel = "Set Current Layer",
                changed = false,
                message = "Active layer is already '${target.name}'."
            )
        }
        val nextDoc = doc.copy(currentLayerName = target.name)
        return LayerOperationResult(
            document = nextDoc,
            targetLayer = target,
            actionLabel = "Active Layer '${target.name}'",
            changed = true,
            message = "Active layer: ${target.name}"
        )
    }

    fun toggleVisibility(doc: CadDocument, layerName: String): LayerOperationResult {
        val target = findLayer(doc, layerName)
            ?: return missingLayerResult(doc, layerName, "Toggle Visibility")
        return setVisibility(doc, target.name, !target.isOn)
    }

    fun setVisibility(doc: CadDocument, layerName: String, visible: Boolean): LayerOperationResult {
        val target = findLayer(doc, layerName)
            ?: return missingLayerResult(doc, layerName, "Layer Visibility")
        if (target.isOn == visible) {
            return LayerOperationResult(
                document = doc,
                targetLayer = target,
                actionLabel = "Layer Visibility",
                changed = false,
                message = "Layer '${target.name}' is already ${if (visible) "ON" else "OFF"}."
            )
        }
        val updatedLayer = target.copy(isOn = visible)
        val updatedLayers = doc.layers.map { if (it.name == target.name) updatedLayer else it }
        // Deselect entities on layers that become hidden so invisible items aren't edited inadvertently
        var deselectedCount = 0
        val updatedEntities = if (!visible) {
            doc.entities.map { entity ->
                if (entity.isSelected && entity.layerName.equals(target.name, ignoreCase = true)) {
                    deselectedCount++
                    entity.copyCommon(isSelected = false)
                } else {
                    entity
                }
            }
        } else {
            doc.entities
        }
        val nextDoc = doc.copy(layers = updatedLayers, entities = updatedEntities, isDirty = true)
        return LayerOperationResult(
            document = nextDoc,
            targetLayer = updatedLayer,
            actionLabel = "${if (visible) "Show" else "Hide"} Layer '${target.name}'",
            affectedEntityCount = deselectedCount,
            changed = true,
            message = "Layer '${target.name}' turned ${if (visible) "ON" else "OFF"}"
        )
    }

    fun toggleFreeze(doc: CadDocument, layerName: String): LayerOperationResult {
        val target = findLayer(doc, layerName)
            ?: return missingLayerResult(doc, layerName, "Freeze Layer")
        return setFrozen(doc, target.name, !target.isFrozen)
    }

    fun setFrozen(doc: CadDocument, layerName: String, frozen: Boolean): LayerOperationResult {
        val target = findLayer(doc, layerName)
            ?: return missingLayerResult(doc, layerName, "Freeze Layer")
        if (target.isFrozen == frozen) {
            return LayerOperationResult(
                document = doc,
                targetLayer = target,
                actionLabel = "Freeze Layer",
                changed = false,
                message = "Layer '${target.name}' is already ${if (frozen) "frozen" else "thawed"}."
            )
        }
        if (frozen && doc.currentLayerName.equals(target.name, ignoreCase = true)) {
            return LayerOperationResult(
                document = doc,
                targetLayer = target,
                actionLabel = "Freeze Layer",
                changed = false,
                message = "Cannot freeze the active layer '${target.name}'. Switch current layer first."
            )
        }
        val updatedLayer = target.copy(isFrozen = frozen)
        val updatedLayers = doc.layers.map { if (it.name == target.name) updatedLayer else it }
        var deselectedCount = 0
        val updatedEntities = if (frozen) {
            doc.entities.map { entity ->
                if (entity.isSelected && entity.layerName.equals(target.name, ignoreCase = true)) {
                    deselectedCount++
                    entity.copyCommon(isSelected = false)
                } else {
                    entity
                }
            }
        } else {
            doc.entities
        }
        val nextDoc = doc.copy(layers = updatedLayers, entities = updatedEntities, isDirty = true)
        return LayerOperationResult(
            document = nextDoc,
            targetLayer = updatedLayer,
            actionLabel = "${if (frozen) "Freeze" else "Thaw"} Layer '${target.name}'",
            affectedEntityCount = deselectedCount,
            changed = true,
            message = "Layer '${target.name}' ${if (frozen) "frozen" else "thawed"}"
        )
    }

    fun toggleLock(doc: CadDocument, layerName: String): LayerOperationResult {
        val target = findLayer(doc, layerName)
            ?: return missingLayerResult(doc, layerName, "Lock Layer")
        return setLocked(doc, target.name, !target.isLocked)
    }

    fun setLocked(doc: CadDocument, layerName: String, locked: Boolean): LayerOperationResult {
        val target = findLayer(doc, layerName)
            ?: return missingLayerResult(doc, layerName, "Lock Layer")
        if (target.isLocked == locked) {
            return LayerOperationResult(
                document = doc,
                targetLayer = target,
                actionLabel = "Lock Layer",
                changed = false,
                message = "Layer '${target.name}' is already ${if (locked) "locked" else "unlocked"}."
            )
        }
        val updatedLayer = target.copy(isLocked = locked)
        val updatedLayers = doc.layers.map { if (it.name == target.name) updatedLayer else it }
        var lockedEntityCount = 0
        val updatedEntities = if (locked) {
            doc.entities.map { entity ->
                if (entity.layerName.equals(target.name, ignoreCase = true)) {
                    lockedEntityCount++
                    if (entity.isSelected) entity.copyCommon(isSelected = false) else entity
                } else {
                    entity
                }
            }
        } else {
            doc.entities.map { entity ->
                if (entity.layerName.equals(target.name, ignoreCase = true)) lockedEntityCount++
                entity
            }
        }
        val nextDoc = doc.copy(layers = updatedLayers, entities = updatedEntities, isDirty = true)
        return LayerOperationResult(
            document = nextDoc,
            targetLayer = updatedLayer,
            actionLabel = "${if (locked) "Lock" else "Unlock"} Layer '${target.name}'",
            affectedEntityCount = lockedEntityCount,
            changed = true,
            message = "Layer '${target.name}' ${if (locked) "locked" else "unlocked"}"
        )
    }

    fun renameLayer(doc: CadDocument, oldName: String, newName: String): LayerOperationResult {
        if (oldName.equals(DEFAULT_LAYER_NAME, ignoreCase = true)) {
            return LayerOperationResult(
                document = doc,
                targetLayer = findLayer(doc, DEFAULT_LAYER_NAME),
                actionLabel = "Rename Layer",
                changed = false,
                message = "Default layer '0' cannot be renamed."
            )
        }
        val existing = findLayer(doc, oldName)
            ?: return missingLayerResult(doc, oldName, "Rename Layer")
        val cleanNew = sanitizeLayerName(newName)
        if (cleanNew.isEmpty()) {
            return LayerOperationResult(
                document = doc,
                targetLayer = existing,
                actionLabel = "Rename Layer",
                changed = false,
                message = "New layer name cannot be empty."
            )
        }
        val collision = findLayer(doc, cleanNew)
        if (collision != null && !collision.name.equals(existing.name, ignoreCase = true)) {
            return LayerOperationResult(
                document = doc,
                targetLayer = existing,
                actionLabel = "Rename Layer",
                changed = false,
                message = "Layer '${collision.name}' already exists."
            )
        }
        val renamedLayer = existing.copy(name = cleanNew)
        val updatedLayers = doc.layers.map { if (it.name == existing.name) renamedLayer else it }
        var moved = 0
        val updatedEntities = doc.entities.map { e ->
            if (e.layerName.equals(existing.name, ignoreCase = true)) {
                moved++
                e.copyCommon(layerName = cleanNew)
            } else {
                e
            }
        }
        val updatedBlocks = doc.blocks.mapValues { (_, blk) ->
            blk.copy(entities = blk.entities.map { e ->
                if (e.layerName.equals(existing.name, ignoreCase = true)) e.copyCommon(layerName = cleanNew) else e
            })
        }
        val nextCurrent = if (doc.currentLayerName.equals(existing.name, ignoreCase = true)) cleanNew else doc.currentLayerName
        val nextDoc = doc.copy(
            layers = updatedLayers,
            entities = updatedEntities,
            blocks = updatedBlocks,
            currentLayerName = nextCurrent,
            isDirty = true
        )
        return LayerOperationResult(
            document = nextDoc,
            targetLayer = renamedLayer,
            actionLabel = "Rename Layer '${existing.name}' -> '$cleanNew'",
            affectedEntityCount = moved,
            changed = true,
            message = "Renamed layer '${existing.name}' to '$cleanNew'"
        )
    }

    fun updateLayer(doc: CadDocument, oldName: String, transform: (CadLayer) -> CadLayer): LayerOperationResult {
        val existing = findLayer(doc, oldName)
            ?: return missingLayerResult(doc, oldName, "Update Layer")
        val transformed = transform(existing)
        val safeName = if (existing.name.equals(DEFAULT_LAYER_NAME, ignoreCase = true)) {
            DEFAULT_LAYER_NAME
        } else {
            sanitizeLayerName(transformed.name).ifEmpty { existing.name }
        }
        if (!safeName.equals(existing.name, ignoreCase = true)) {
            val collision = findLayer(doc, safeName)
            if (collision != null) {
                return LayerOperationResult(
                    document = doc,
                    targetLayer = existing,
                    actionLabel = "Update Layer",
                    changed = false,
                    message = "Layer '${collision.name}' already exists."
                )
            }
        }
        val nextLayer = transformed.copy(name = safeName)
        if (nextLayer == existing) {
            return LayerOperationResult(
                document = doc,
                targetLayer = existing,
                actionLabel = "Update Layer",
                changed = false,
                message = "No changes applied to layer '${existing.name}'."
            )
        }
        val updatedLayers = doc.layers.map { if (it.name == existing.name) nextLayer else it }
        val renamed = !safeName.equals(existing.name, ignoreCase = true)
        val hidesOrFreezes = (existing.isOn && !nextLayer.isOn) || (!existing.isFrozen && nextLayer.isFrozen) || (!existing.isLocked && nextLayer.isLocked)
        var affected = 0
        val updatedEntities = if (renamed || hidesOrFreezes) {
            doc.entities.map { entity ->
                if (!entity.layerName.equals(existing.name, ignoreCase = true)) entity
                else {
                    affected++
                    var nextEntity = if (renamed) entity.copyCommon(layerName = safeName) else entity
                    if (hidesOrFreezes && nextEntity.isSelected) {
                        nextEntity = nextEntity.copyCommon(isSelected = false)
                    }
                    nextEntity
                }
            }
        } else {
            doc.entities
        }
        val updatedBlocks = if (renamed) {
            doc.blocks.mapValues { (_, blk) ->
                blk.copy(entities = blk.entities.map { e ->
                    if (e.layerName.equals(existing.name, ignoreCase = true)) e.copyCommon(layerName = safeName) else e
                })
            }
        } else {
            doc.blocks
        }
        val nextCurrent = if (renamed && doc.currentLayerName.equals(existing.name, ignoreCase = true)) safeName else doc.currentLayerName
        val nextDoc = doc.copy(
            layers = updatedLayers,
            entities = updatedEntities,
            blocks = updatedBlocks,
            currentLayerName = nextCurrent,
            isDirty = true
        )
        return LayerOperationResult(
            document = nextDoc,
            targetLayer = nextLayer,
            actionLabel = "Update Layer '$safeName'",
            affectedEntityCount = affected,
            changed = true,
            message = "Updated layer '$safeName'"
        )
    }

    fun deleteLayer(
        doc: CadDocument,
        name: String,
        reassignTo: String = DEFAULT_LAYER_NAME
    ): LayerOperationResult {
        if (name.equals(DEFAULT_LAYER_NAME, ignoreCase = true)) {
            return LayerOperationResult(
                document = doc,
                targetLayer = findLayer(doc, DEFAULT_LAYER_NAME),
                actionLabel = "Delete Layer",
                changed = false,
                message = "Default layer '0' cannot be deleted."
            )
        }
        val target = findLayer(doc, name)
            ?: return missingLayerResult(doc, name, "Delete Layer")
        val fallbackLayer = findLayer(doc, reassignTo)?.name ?: DEFAULT_LAYER_NAME
        val remaining = doc.layers.filterNot { it.name.equals(target.name, ignoreCase = true) }
        var movedCount = 0
        val reassigned = doc.entities.map { entity ->
            if (entity.layerName.equals(target.name, ignoreCase = true)) {
                movedCount++
                entity.copyCommon(layerName = fallbackLayer)
            } else {
                entity
            }
        }
        val updatedBlocks = doc.blocks.mapValues { (_, blk) ->
            blk.copy(entities = blk.entities.map { entity ->
                if (entity.layerName.equals(target.name, ignoreCase = true)) {
                    movedCount++
                    entity.copyCommon(layerName = fallbackLayer)
                } else {
                    entity
                }
            })
        }
        val nextCurrent = if (doc.currentLayerName.equals(target.name, ignoreCase = true)) fallbackLayer else doc.currentLayerName
        val nextDoc = doc.copy(
            layers = remaining.ifEmpty { listOf(CadLayer(DEFAULT_LAYER_NAME)) },
            entities = reassigned,
            blocks = updatedBlocks,
            currentLayerName = nextCurrent,
            isDirty = true
        )
        return LayerOperationResult(
            document = nextDoc,
            targetLayer = null,
            actionLabel = "Delete Layer '${target.name}'",
            affectedEntityCount = movedCount,
            changed = true,
            message = "Deleted layer '${target.name}' ($movedCount object(s) reassigned to '$fallbackLayer')"
        )
    }

    fun isolateLayer(doc: CadDocument, name: String): LayerOperationResult {
        val target = findLayer(doc, name)
            ?: return missingLayerResult(doc, name, "Isolate Layer")
        val updated = doc.layers.map { l ->
            if (l.name.equals(target.name, ignoreCase = true)) l.copy(isOn = true, isFrozen = false)
            else l.copy(isOn = false)
        }
        val updatedEntities = doc.entities.map { entity ->
            if (entity.isSelected && !entity.layerName.equals(target.name, ignoreCase = true)) {
                entity.copyCommon(isSelected = false)
            } else {
                entity
            }
        }
        val nextDoc = doc.copy(
            layers = updated,
            entities = updatedEntities,
            currentLayerName = target.name,
            isDirty = true
        )
        return LayerOperationResult(
            document = nextDoc,
            targetLayer = updated.firstOrNull { it.name == target.name },
            actionLabel = "Isolate Layer '${target.name}'",
            changed = true,
            message = "Isolated layer '${target.name}'"
        )
    }

    fun showAllLayers(doc: CadDocument): LayerOperationResult {
        if (doc.layers.all { it.isOn }) {
            return LayerOperationResult(doc, null, "Turn All Layers On", changed = false, message = "All layers are already ON.")
        }
        val updated = doc.layers.map { it.copy(isOn = true) }
        return LayerOperationResult(
            document = doc.copy(layers = updated, isDirty = true),
            targetLayer = null,
            actionLabel = "Turn All Layers On",
            changed = true,
            message = "All layers turned ON"
        )
    }

    fun thawAllLayers(doc: CadDocument): LayerOperationResult {
        if (doc.layers.none { it.isFrozen }) {
            return LayerOperationResult(doc, null, "Thaw All Layers", changed = false, message = "No frozen layers found.")
        }
        val updated = doc.layers.map { it.copy(isFrozen = false) }
        return LayerOperationResult(
            document = doc.copy(layers = updated, isDirty = true),
            targetLayer = null,
            actionLabel = "Thaw All Layers",
            changed = true,
            message = "All layers thawed"
        )
    }

    fun unlockAllLayers(doc: CadDocument): LayerOperationResult {
        if (doc.layers.none { it.isLocked }) {
            return LayerOperationResult(doc, null, "Unlock All Layers", changed = false, message = "No locked layers found.")
        }
        val updated = doc.layers.map { it.copy(isLocked = false) }
        return LayerOperationResult(
            document = doc.copy(layers = updated, isDirty = true),
            targetLayer = null,
            actionLabel = "Unlock All Layers",
            changed = true,
            message = "All layers unlocked"
        )
    }

    fun moveEntitiesToLayer(
        doc: CadDocument,
        entityIds: Set<String>,
        targetLayerName: String
    ): LayerOperationResult {
        if (entityIds.isEmpty()) {
            return LayerOperationResult(doc, null, "Move To Layer", changed = false, message = "No objects selected.")
        }
        val target = findLayer(doc, targetLayerName)
            ?: return missingLayerResult(doc, targetLayerName, "Move To Layer")
        val lockedSet = lockedLayerNames(doc)
        var movedCount = 0
        val updatedEntities = doc.entities.map { entity ->
            if (entity.id in entityIds && !lockedSet.any { it.equals(entity.layerName, ignoreCase = true) }) {
                movedCount++
                entity.copyCommon(layerName = target.name)
            } else {
                entity
            }
        }
        if (movedCount == 0) {
            return LayerOperationResult(
                document = doc,
                targetLayer = target,
                actionLabel = "Move To Layer",
                changed = false,
                message = "No unlocked objects moved to '${target.name}'."
            )
        }
        return LayerOperationResult(
            document = doc.copy(entities = updatedEntities, isDirty = true),
            targetLayer = target,
            actionLabel = "Move $movedCount Object(s) to '${target.name}'",
            affectedEntityCount = movedCount,
            changed = true,
            message = "Moved $movedCount object(s) to layer '${target.name}'"
        )
    }

    fun purgeUnusedLayers(doc: CadDocument): LayerOperationResult {
        val counts = countEntitiesByLayer(doc)
        val kept = mutableListOf<CadLayer>()
        var purgedCount = 0
        for (layer in doc.layers) {
            val used = (counts[layer.name.uppercase()] ?: 0) > 0
            val protected = layer.name.equals(DEFAULT_LAYER_NAME, ignoreCase = true) ||
                layer.name.equals(doc.currentLayerName, ignoreCase = true)
            if (used || protected) {
                kept.add(layer)
            } else {
                purgedCount++
            }
        }
        if (purgedCount == 0) {
            return LayerOperationResult(
                document = doc,
                targetLayer = null,
                actionLabel = "Purge Unused Layers",
                changed = false,
                message = "No unused layers to purge."
            )
        }
        return LayerOperationResult(
            document = doc.copy(layers = kept, isDirty = true),
            targetLayer = null,
            actionLabel = "Purge $purgedCount Unused Layer(s)",
            changed = true,
            message = "Purged $purgedCount unused layer(s)"
        )
    }

    fun queryLayers(
        doc: CadDocument,
        searchQuery: String = "",
        filterMode: LayerFilterMode = LayerFilterMode.ALL,
        sortOrder: LayerSortOrder = LayerSortOrder.NAME_ASC
    ): List<LayerUsageSummary> {
        val counts = countEntitiesByLayer(doc)
        val q = searchQuery.trim()
        val summaries = doc.layers.asSequence()
            .filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) || it.description.contains(q, ignoreCase = true) }
            .map { layer ->
                val count = counts[layer.name.uppercase()] ?: 0
                LayerUsageSummary(
                    layer = layer,
                    entityCount = count,
                    isCurrent = layer.name.equals(doc.currentLayerName, ignoreCase = true),
                    isVisible = layer.isOn && !layer.isFrozen,
                    isEditable = layer.isOn && !layer.isFrozen && !layer.isLocked
                )
            }
            .filter { summary ->
                when (filterMode) {
                    LayerFilterMode.ALL -> true
                    LayerFilterMode.VISIBLE -> summary.isVisible
                    LayerFilterMode.HIDDEN_OR_FROZEN -> !summary.isVisible
                    LayerFilterMode.LOCKED -> summary.layer.isLocked
                    LayerFilterMode.IN_USE -> summary.entityCount > 0
                    LayerFilterMode.UNUSED -> summary.entityCount == 0
                    LayerFilterMode.NON_PLOTTABLE -> !summary.layer.isPlottable
                }
            }
            .toList()

        return when (sortOrder) {
            LayerSortOrder.NAME_ASC -> summaries.sortedBy { it.layer.name.uppercase() }
            LayerSortOrder.NAME_DESC -> summaries.sortedByDescending { it.layer.name.uppercase() }
            LayerSortOrder.ACI_COLOR -> summaries.sortedWith(compareBy({ it.layer.aciColor }, { it.layer.name.uppercase() }))
            LayerSortOrder.ENTITY_COUNT_DESC -> summaries.sortedWith(compareByDescending<LayerUsageSummary> { it.entityCount }.thenBy { it.layer.name.uppercase() })
            LayerSortOrder.STATE -> summaries.sortedWith(
                compareByDescending<LayerUsageSummary> { it.isCurrent }
                    .thenByDescending { it.isVisible }
                    .thenBy { it.layer.isLocked }
                    .thenBy { it.layer.name.uppercase() }
            )
        }
    }

    fun visibleLayerNames(doc: CadDocument): Set<String> =
        doc.layers.filter { it.isOn && !it.isFrozen }.map { it.name }.toSet()

    fun lockedLayerNames(doc: CadDocument): Set<String> =
        doc.layers.filter { it.isLocked }.map { it.name }.toSet()

    fun plottableLayerNames(doc: CadDocument): Set<String> =
        doc.layers.filter { it.isOn && !it.isFrozen && it.isPlottable }.map { it.name }.toSet()

    fun captureLayerState(doc: CadDocument, name: String): LayerStateSnapshot = LayerStateSnapshot(
        name = name.trim().ifEmpty { "LayerState" },
        layers = doc.layers.map { it.copy() },
        currentLayerName = doc.currentLayerName
    )

    fun restoreLayerState(doc: CadDocument, snapshot: LayerStateSnapshot): LayerOperationResult {
        val byUpper = snapshot.layers.associateBy { it.name.uppercase() }
        val merged = doc.layers.map { cur -> byUpper[cur.name.uppercase()] ?: cur }
        val extra = snapshot.layers.filter { snap -> doc.layers.none { it.name.equals(snap.name, ignoreCase = true) } }
        val finalLayers = merged + extra
        val nextCurrent = finalLayers.firstOrNull { it.name.equals(snapshot.currentLayerName, ignoreCase = true) }?.name
            ?: doc.currentLayerName
        val nextDoc = doc.copy(
            layers = finalLayers,
            currentLayerName = nextCurrent,
            isDirty = true
        )
        return LayerOperationResult(
            document = nextDoc,
            targetLayer = findLayer(nextDoc, nextCurrent),
            actionLabel = "Restore Layer State '${snapshot.name}'",
            changed = nextDoc.layers != doc.layers || nextDoc.currentLayerName != doc.currentLayerName,
            message = "Restored layer state '${snapshot.name}'"
        )
    }

    fun countEntitiesByLayer(doc: CadDocument): Map<String, Int> {
        val counts = HashMap<String, Int>(doc.layers.size.coerceAtLeast(8) * 2)
        for (entity in doc.entities) {
            val key = entity.layerName.uppercase()
            counts[key] = (counts[key] ?: 0) + 1
        }
        for ((_, block) in doc.blocks) {
            for (entity in block.entities) {
                val key = entity.layerName.uppercase()
                counts[key] = (counts[key] ?: 0) + 1
            }
        }
        return counts
    }

    private fun findLayer(doc: CadDocument, name: String): CadLayer? {
        val trimmed = name.trim()
        return doc.layers.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }
    }

    private fun sanitizeLayerName(raw: String): String =
        raw.trim().replace(Regex("[<>\\/\":;?*|,=`]"), "")

    private fun missingLayerResult(doc: CadDocument, name: String, action: String) = LayerOperationResult(
        document = doc,
        targetLayer = null,
        actionLabel = action,
        changed = false,
        message = "Layer '$name' not found."
    )
}
