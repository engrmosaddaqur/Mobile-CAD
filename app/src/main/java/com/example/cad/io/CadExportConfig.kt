package com.example.cad.io

enum class ExportFormat(val extension: String, val mimeType: String, val label: String) {
    CADMASTER("cadmaster", "application/octet-stream", "CAD MASTER Native (.cadmaster)"),
    PDF("pdf", "application/pdf", "Vector PDF"),
    SVG("svg", "image/svg+xml", "Vector SVG"),
    PNG("png", "image/png", "PNG Image"),
    JPG("jpg", "image/jpeg", "JPG Image"),
    DXF("dxf", "application/dxf", "AutoCAD DXF (AC1024)"),
    DWG("dwg", "application/acad", "DWG (Requires Native Writer)")
}

enum class ExportPaperSize(val label: String, val shortName: String, val landscapeWidthPt: Double, val landscapeHeightPt: Double) {
    A4("A4 (297×210 mm)", "A4", 842.0, 595.0),
    A3("A3 (420×297 mm)", "A3", 1191.0, 842.0),
    A2("A2 (594×420 mm)", "A2", 1684.0, 1191.0),
    A1("A1 (841×594 mm)", "A1", 2384.0, 1684.0),
    A0("A0 (1189×841 mm)", "A0", 3370.0, 2384.0),
    LETTER("US Letter (11×8.5 in)", "Letter", 792.0, 612.0)
}

enum class ExportOrientation(val label: String) {
    LANDSCAPE("Landscape"),
    PORTRAIT("Portrait")
}

enum class ExportBackgroundMode(val label: String, val isWhitePaper: Boolean) {
    WHITE_PAPER("White Paper", true),
    DARK_BLUEPRINT("Dark Blueprint", false)
}

enum class ExportColorMode(val label: String) {
    COLOR("Full Color"),
    MONOCHROME("Monochrome")
}

enum class ExportResolutionPreset(val label: String, val shortLabel: String, val longEdgePx: Int, val shortEdgePx: Int) {
    STANDARD("Standard (1280×960)", "1280px", 1280, 960),
    HIGH("High Res (2048×1440)", "2048px", 2048, 1440),
    ULTRA_4K("Ultra 4K (3840×2160)", "4K 3840px", 3840, 2160)
}

data class ExportConfig(
    val format: ExportFormat = ExportFormat.PDF,
    val paperSize: ExportPaperSize = ExportPaperSize.A4,
    val orientation: ExportOrientation = ExportOrientation.LANDSCAPE,
    val backgroundMode: ExportBackgroundMode = ExportBackgroundMode.WHITE_PAPER,
    val colorMode: ExportColorMode = ExportColorMode.COLOR,
    val resolutionPreset: ExportResolutionPreset = ExportResolutionPreset.HIGH,
    val includeTitleBlock: Boolean = true,
    val plottableLayersOnly: Boolean = true,
    val includeGrid: Boolean = false
) {
    val isWhiteBackground: Boolean get() = backgroundMode.isWhitePaper
    val isMonochrome: Boolean get() = colorMode == ExportColorMode.MONOCHROME

    fun effectivePdfWidthPt(): Double =
        if (orientation == ExportOrientation.LANDSCAPE) paperSize.landscapeWidthPt else paperSize.landscapeHeightPt

    fun effectivePdfHeightPt(): Double =
        if (orientation == ExportOrientation.LANDSCAPE) paperSize.landscapeHeightPt else paperSize.landscapeWidthPt

    fun effectiveRasterWidthPx(): Int =
        if (orientation == ExportOrientation.LANDSCAPE) resolutionPreset.longEdgePx else resolutionPreset.shortEdgePx

    fun effectiveRasterHeightPx(): Int =
        if (orientation == ExportOrientation.LANDSCAPE) resolutionPreset.shortEdgePx else resolutionPreset.longEdgePx

    fun summaryDescription(): String = when (format) {
        ExportFormat.CADMASTER -> "CAD MASTER Native Lossless Project (.cadmaster)"
        ExportFormat.PDF -> "${paperSize.shortName} ${orientation.label} • ${backgroundMode.label} • ${colorMode.label}"
        ExportFormat.SVG -> "Vector SVG • ${backgroundMode.label} • ${colorMode.label}"
        ExportFormat.PNG, ExportFormat.JPG -> "${effectiveRasterWidthPx()}×${effectiveRasterHeightPx()} px • ${backgroundMode.label} • ${colorMode.label}"
        ExportFormat.DXF -> "AutoCAD ASCII DXF (AC1024) • All layers & blocks"
        ExportFormat.DWG -> "DWG Export (Requires linked LibreDWG / ODA SDK)"
    }
}
