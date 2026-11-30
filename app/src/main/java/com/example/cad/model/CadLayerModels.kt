package com.example.cad.model

/**
 * Data models supporting layer management, filtering, sorting, usage analysis,
 * and saved layer states in complex multi-layer CAD drawings.
 */

enum class LayerFilterMode(val label: String) {
    ALL("All"),
    VISIBLE("Visible"),
    HIDDEN_OR_FROZEN("Hidden / Frozen"),
    LOCKED("Locked"),
    IN_USE("In Use"),
    UNUSED("Unused"),
    NON_PLOTTABLE("No-Plot")
}

enum class LayerSortOrder(val label: String) {
    NAME_ASC("Name (A-Z)"),
    NAME_DESC("Name (Z-A)"),
    ACI_COLOR("ACI Color"),
    ENTITY_COUNT_DESC("Most Entities"),
    STATE("Active / State")
}

data class LayerUsageSummary(
    val layer: CadLayer,
    val entityCount: Int,
    val isCurrent: Boolean,
    val isVisible: Boolean,
    val isEditable: Boolean
)

data class LayerStateSnapshot(
    val name: String,
    val layers: List<CadLayer>,
    val currentLayerName: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class LayerOperationResult(
    val document: CadDocument,
    val targetLayer: CadLayer?,
    val actionLabel: String,
    val affectedEntityCount: Int = 0,
    val changed: Boolean = true,
    val message: String
)
