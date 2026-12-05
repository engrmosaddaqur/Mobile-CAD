package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpScreen(onNavigateBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Help & CAD Tutorials") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("help_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .widthIn(max = 820.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                HelpCard(
                    title = "1. Touch Loupe, Grips & Mouse Navigation",
                    body = """
                        • Two-finger pinch & pan: Smoothly zoom anchored under your fingers and pan without switching tools.
                        • Precision Touch Loupe & Dynamic Input HUD: While drafting or dragging a vertex grip, look at the zoomed magnifier reticle above your finger and tap the floating coordinate pill to enter exact Polar (Distance < Angle) or Delta values.
                        • Grip Quick Menu: Tap a cyan endpoint/midpoint grip to cycle Stretch, Move, Copy, Rotate, or Erase directly at the vertex.
                        • Selection Box: Drag Left-to-Right (Blue) for Window selection; Right-to-Left (Green) for Crossing selection.
                        • Double-tap canvas: Fit drawing extents; Mouse wheel zooms at cursor and middle-drag pans.
                    """.trimIndent()
                )
            }
            item {
                HelpCard(
                    title = "2. Object Snap (OSNAP), OTRACK & Precision",
                    body = """
                        • END (Square), MID (Triangle), CEN (Circle), QUA (Diamond), INT (X), PER, TAN, NODE, PARALLEL.
                        • OTRACK: Aligns cursor dynamically along X/Y extensions from active object snap points.
                        • LWT: Toggles true millimeter CAD lineweight scaling on canvas.
                        • ORTHO / POLAR: Locks cursor to 90° or polar angle increments (15°/30°/45°).
                    """.trimIndent()
                )
            }
            item {
                HelpCard(
                    title = "3. Command Line & Coordinate Input",
                    body = """
                        Enter commands or exact coordinates in the bottom CLI bar:
                        • Absolute: 120,80 | Relative: @50,0 | Polar: @75<45 | Direct: type distance
                        • Draw: LINE (L), PLINE (PL), MLINE (ML), CIRCLE (C), ARC (A), ELLIPSE (EL), RECTANGLE (REC), POLYGON (POL), SPLINE (SPL), POINT (PO), RAY, XLINE (XL), HATCH (H), BOUNDARY (BO), TEXT (T), MTEXT (MT), BLOCK (B), INSERT (I)
                        • Modify: MOVE (M), COPY (CO), ROTATE (RO), SCALE (SC), MIRROR (MI), OFFSET (O), TRIM (TR), EXTEND (EX), FILLET (F), CHAMFER (CHA), STRETCH (S), BREAK (BR), JOIN (J), EXPLODE (X), ARRAY (AR), ALIGN (AL), LENGTHEN (LEN), ERASE (E)
                        • Dim & Measure: DIMLINEAR, DIMALIGNED, DIMANGULAR, DIMRADIUS, DIMDIAMETER, DIMARC, DIMCONTINUE, DIMBASELINE, DIMORDINATE (DOR), LEADER, MLEADER, DIST (DI), AREA, ID
                    """.trimIndent()
                )
            }
            item {
                HelpCard(
                    title = "4. Plotting, Engineering Scales & System Printing",
                    body = """
                        • Plot Preview (PRE): Inspect layout sheets in Color or Monochrome, toggle White Paper / Blueprint, fit extents, and tap Print to send vector PDF output directly to Android System Print or Save-as-PDF.
                        • Export Options: Choose A4/A3/Letter/ANSI-D/ARCH-D paper sizes, Portrait/Landscape, and fixed engineering plot scales (Fit, 1:1, 1:10, 1:20, 1:50, 1:100, 1:200).
                        • Title Blocks: Edit active layout Title, Drawing No., and Author in the Layout tab to stamp exported PDF, SVG, and raster sheets automatically.
                    """.trimIndent()
                )
            }
            item {
                HelpCard(
                    title = "5. Offline Storage, Templates & Backup Recovery",
                    body = """
                        • Lossless .CADMASTER Sidecar: Every local save writes both interchangeable DXF/DWG and a lossless .cadmaster snapshot so hatches, multilines, associative dimensions, layouts, and blocks reload identically offline.
                        • Engineering Templates: Use 'Create New Project' on Home to start from Blank, Architectural Floor Plan, 16-Tooth Spur Gear, Steel Portal Frame, or Railway 1:9 Turnout.
                        • Duplicate & .BAK Rollback: Every save archives the previous snapshot (.bak) locally. Tap the 3-dot menu on any recent drawing card to Duplicate or Restore Backup (.bak).
                    """.trimIndent()
                )
            }
        }
    }
}

@Composable
private fun HelpCard(title: String, body: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text(body, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodySmall)
        }
    }
}
