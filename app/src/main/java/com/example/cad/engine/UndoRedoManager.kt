package com.example.cad.engine

import com.example.cad.model.CadDocument

/**
 * Core Undo/Redo Stack Manager for CAD drafting and layer state history.
 *
 * Designed as pure Kotlin so it can be shared cleanly across Android and Windows Desktop targets.
 * Uses structural sharing of immutable [CadDocument] snapshots with entity-count-aware depth limits
 * and atomic transaction grouping to handle complex multi-step CAD files cleanly.
 */
class UndoRedoManager(
    private val defaultMaxDepth: Int = 60
) {
    data class HistoryEntry(
        val document: CadDocument,
        val actionLabel: String,
        val timestampMs: Long = System.currentTimeMillis()
    )

    data class StepResult(
        val document: CadDocument,
        val actionLabel: String
    )

    private data class PendingTransaction(
        val baselineDocument: CadDocument,
        val actionLabel: String
    )

    private val undoStack = ArrayDeque<HistoryEntry>()
    private val redoStack = ArrayDeque<HistoryEntry>()
    private var activeTransaction: PendingTransaction? = null

    val canUndo: Boolean
        @Synchronized get() = undoStack.isNotEmpty()

    val canRedo: Boolean
        @Synchronized get() = redoStack.isNotEmpty()

    val undoCount: Int
        @Synchronized get() = undoStack.size

    val redoCount: Int
        @Synchronized get() = redoStack.size

    val nextUndoLabel: String?
        @Synchronized get() = undoStack.lastOrNull()?.actionLabel

    val nextRedoLabel: String?
        @Synchronized get() = redoStack.lastOrNull()?.actionLabel

    val isInTransaction: Boolean
        @Synchronized get() = activeTransaction != null

    @Synchronized
    fun undoHistoryLabels(limit: Int = 20): List<String> =
        undoStack.asReversed().take(limit).map { it.actionLabel }

    @Synchronized
    fun redoHistoryLabels(limit: Int = 20): List<String> =
        redoStack.asReversed().take(limit).map { it.actionLabel }

    @Synchronized
    fun peekUndoEntry(stepsBack: Int = 0): HistoryEntry? {
        if (stepsBack < 0 || stepsBack >= undoStack.size) return null
        return undoStack[undoStack.size - 1 - stepsBack]
    }

    @Synchronized
    fun peekRedoEntry(stepsForward: Int = 0): HistoryEntry? {
        if (stepsForward < 0 || stepsForward >= redoStack.size) return null
        return redoStack[redoStack.size - 1 - stepsForward]
    }

    /**
     * Records a pre-mutation [beforeDocument] snapshot for [actionLabel] and clears any redo branch.
     * When inside an open transaction, intermediate checkpoints are collapsed into the outer transaction.
     */
    @Synchronized
    fun record(beforeDocument: CadDocument, actionLabel: String) {
        if (activeTransaction != null) return
        pushEntry(beforeDocument, actionLabel)
    }

    /**
     * Records a snapshot only if [beforeDocument] and [afterDocument] differ meaningfully in geometry,
     * layers, styles, blocks, layouts, or active layer/unit settings.
     */
    @Synchronized
    fun recordIfChanged(
        beforeDocument: CadDocument,
        afterDocument: CadDocument,
        actionLabel: String
    ): Boolean {
        if (!hasMeaningfulDiff(beforeDocument, afterDocument)) return false
        record(beforeDocument, actionLabel)
        return true
    }

    /**
     * Begins an atomic multi-step undo transaction so compound edits collapse into one Undo step.
     */
    @Synchronized
    fun beginTransaction(beforeDocument: CadDocument, actionLabel: String) {
        if (activeTransaction == null) {
            activeTransaction = PendingTransaction(
                baselineDocument = beforeDocument,
                actionLabel = actionLabel.ifBlank { "Compound Edit" }
            )
        }
    }

    /**
     * Commits an active transaction if the document actually changed relative to its baseline.
     */
    @Synchronized
    fun commitTransaction(currentDocument: CadDocument): Boolean {
        val tx = activeTransaction ?: return false
        activeTransaction = null
        if (!hasMeaningfulDiff(tx.baselineDocument, currentDocument)) return false
        pushEntry(tx.baselineDocument, tx.actionLabel)
        return true
    }

    /**
     * Aborts an active transaction and returns the pre-transaction [CadDocument] baseline if one existed.
     */
    @Synchronized
    fun rollbackTransaction(): CadDocument? {
        val tx = activeTransaction ?: return null
        activeTransaction = null
        return tx.baselineDocument
    }

    fun undo(currentDocument: CadDocument): StepResult? = undoSteps(currentDocument, 1)

    fun redo(currentDocument: CadDocument): StepResult? = redoSteps(currentDocument, 1)

    /**
     * Reverts [steps] consecutive actions from the undo stack and pushes each reverted state
     * onto the redo stack so any undone sequence can be cleanly reapplied.
     */
    @Synchronized
    fun undoSteps(currentDocument: CadDocument, steps: Int): StepResult? {
        if (undoStack.isEmpty()) return null
        activeTransaction = null
        val count = steps.coerceIn(1, undoStack.size)
        var active = currentDocument
        var lastLabel = ""
        repeat(count) {
            val prev = undoStack.removeLastOrNull() ?: return@repeat
            redoStack.addLast(HistoryEntry(document = active, actionLabel = prev.actionLabel))
            active = prev.document
            lastLabel = prev.actionLabel
        }
        return StepResult(document = active, actionLabel = lastLabel)
    }

    /**
     * Reapplies [steps] consecutive actions from the redo stack back onto the document.
     */
    @Synchronized
    fun redoSteps(currentDocument: CadDocument, steps: Int): StepResult? {
        if (redoStack.isEmpty()) return null
        activeTransaction = null
        val count = steps.coerceIn(1, redoStack.size)
        var active = currentDocument
        var lastLabel = ""
        repeat(count) {
            val next = redoStack.removeLastOrNull() ?: return@repeat
            undoStack.addLast(HistoryEntry(document = active, actionLabel = next.actionLabel))
            active = next.document
            lastLabel = next.actionLabel
        }
        return StepResult(document = active, actionLabel = lastLabel)
    }

    @Synchronized
    fun clear() {
        activeTransaction = null
        undoStack.clear()
        redoStack.clear()
    }

    private fun pushEntry(beforeDocument: CadDocument, actionLabel: String) {
        val label = actionLabel.ifBlank { "Edit Drawing" }
        undoStack.addLast(HistoryEntry(document = beforeDocument, actionLabel = label))
        val effectiveLimit = maxDepthFor(beforeDocument.entities.size)
        while (undoStack.size > effectiveLimit) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    private fun hasMeaningfulDiff(a: CadDocument, b: CadDocument): Boolean {
        if (a === b) return false
        return a.entities != b.entities ||
            a.layers != b.layers ||
            a.currentLayerName != b.currentLayerName ||
            a.textStyles != b.textStyles ||
            a.currentTextStyleName != b.currentTextStyleName ||
            a.blocks != b.blocks ||
            a.layouts != b.layouts ||
            a.dimensionStyle != b.dimensionStyle ||
            a.units != b.units ||
            a.unitFormat != b.unitFormat ||
            a.angleFormat != b.angleFormat ||
            a.anglePrecision != b.anglePrecision ||
            a.angleClockwise != b.angleClockwise
    }

    private fun maxDepthFor(entityCount: Int): Int = when {
        entityCount >= 25_000 -> minOf(defaultMaxDepth, 15)
        entityCount >= 10_000 -> minOf(defaultMaxDepth, 30)
        else -> defaultMaxDepth
    }
}
