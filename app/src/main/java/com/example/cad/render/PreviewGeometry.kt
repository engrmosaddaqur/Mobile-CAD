package com.example.cad.render

import com.example.cad.model.CadEntity
import com.example.cad.model.Vec2

data class PreviewGeometry(
    val entities: List<CadEntity> = emptyList(),
    val measurementText: String? = null,
    val measurementAnchor: Vec2? = null,
    val selectionRect: Pair<Vec2, Vec2>? = null
)
