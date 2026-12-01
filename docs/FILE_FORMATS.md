# Mobile CAD File Formats & DWG Support

## 1. Native `.cadmaster` Archive
- Lossless JSON-structured archive (`CadMasterCodec`) shared identically between Android and Windows Desktop.
- Preserves all `CadEntity` subtypes (`CadLine`, `CadPolyline`, `CadCircle`, `CadArc`, `CadEllipse`, `CadSpline`, `CadPoint`, `CadRay`, `CadXLine`, `CadMultiline`, `CadHatch`, `CadText` with `isMultiline`, `CadBlockReference`, associative `CadDimension`), layers (visibility, freeze, lock, plottable, ACI color, linetype, lineweight), layouts with title block metadata, text styles, and dimension styles.

## 2. DXF (AC1024 ASCII DXF)
- Streaming DXF reader (`DxfParser`) and writer (`DxfWriter`).
- Preserves `$INSUNITS`, `LTYPE`, `STYLE`, `LAYER` tables, `BLOCKS`, and 2D entities including `HATCH`, `MLINE`, `MTEXT`/`TEXT`, `SPLINE`, `ELLIPSE`, `LEADER`, and `DIMENSION`.

## 3. Binary DWG Compatibility Notice
- Mobile CAD inspects binary DWG headers (`AC1012` through `AC1032`) via `DwgEngine` and directly imports DXF-wrapped DWG payloads.
- Proprietary binary `.dwg` files require linking a native binary DWG decoder/encoder (e.g., **LibreDWG** or **ODA Drawings SDK**) implementing `DefaultDwgSdkBridge` JNI symbols (`libredwg_jni`). Without a linked native SDK library, Mobile CAD clearly reports the DWG version header and prompts to convert or export via DXF or `.cadmaster`.

## 4. Print & Graphical Exports
- Vector **PDF** (A4, A3, Letter; Portrait/Landscape; optional Paper Space title block).
- Layered **W3C SVG 1.1**.
- High-resolution **PNG / JPG** with monochrome or color plot styles and plottable-layer filtering.
