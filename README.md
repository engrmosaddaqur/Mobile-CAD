# MOBILE CAD
**Tagline:** *Professional CAD Design in Your Pocket*

MOBILE CAD is a modular, offline-capable 2D CAD drafting and engineering application for Android smartphones and tablets, built with Kotlin, Jetpack Compose, and a custom hardware-accelerated 2D vector CAD rendering & geometry engine.

## Architecture Overview
1. **CAD Data & File Engine (`com.example.cad.model`, `com.example.cad.io`)**:
   - `CadDocument`, `CadEntity` (`CadLine`, `CadPolyline`, `CadCircle`, `CadArc`, `CadEllipse`, `CadSpline`, `CadPoint`, `CadRay`, `CadXLine`, `CadText`, `CadBlockReference`, `CadDimension`), `CadLayer`, `CadLayout`, `AciColors`.
   - `DxfParser` & `DxfWriter`: Streaming ASCII DXF (AC1024) reader/writer preserving `$INSUNITS`, `LAYER` tables (color, line type, line weight, freeze/lock/on flags), `BLOCKS` (`INSERT`), and all 2D entities, with diagnostic warnings for unsupported entity types.
   - `DwgEngine`: Inspects binary DWG version headers (`AC1006`–`AC1032`), parses DXF-wrapped DWG payloads directly, and provides the `DwgSdkBridge` JNI adapter for linking native **LibreDWG** (`liblibredwg_jni.so`) or **ODA Drawings SDK** libraries in `app/src/main/jniLibs/<abi>/`.
   - `CadExportEngine` & `CadVectorExporter`: Configurable export to Vector PDF (`A4`/`A3`/`Letter`, Portrait/Landscape), layered W3C SVG 1.1, high-resolution PNG/JPG (`1280px`/`2048px`/`4K`), monochrome/color plot styles, plottable-layer filtering, and DXF.
2. **Geometry & Precision Snap Engine (`com.example.cad.geometry`)**:
   - `GeometryEngine` & `GeometryOperations`: Exact analytic 2D intersections (Line-Line, Line-Circle, Line-Arc, Circle-Circle, Circle-Arc, Arc-Arc, Blocks), hit testing, Window/Crossing selection, Move, Copy, Rotate, Mirror, Offset, Trim, Extend, Stretch, Fillet, Chamfer, Scale, Rectangular/Polar Array, Explode, Join, Break, Grip editing, and Associative Dimension updates.
   - `SnapEngine`: Endpoint, Midpoint, Center, analytic Intersection, Perpendicular, Tangent, Nearest, Quadrant, Extension, Grid Snap, Ortho Mode, and Polar Tracking.
3. **CAD Rendering Engine (`com.example.cad.render`)**:
   - `ViewportState` & `CadCanvasRenderer`: Frustum-culled Compose `Canvas` rendering with anchored pinch-zoom, mouse wheel zoom, middle-mouse pan, adaptive grid, UCS triad, Paper Space title blocks, grips, OSNAP markers/badges, and live tool previews.
4. **Workspace Engines & UI (`com.example.cad.engine`, `com.example.ui`)**:
   - `CadWorkspaceViewModel`, `CadToolExecutor`, `CommandProcessor` (AutoCAD-inspired CLI), `LayerManagerService`, `UndoRedoManager`, Room-backed `CadFileRepository` with auto-save crash recovery and backup-before-overwrite, and `UserPreferencesRepository` (DataStore).

## Building & Testing
- Build Debug APK: `gradle :app:assembleDebug`
- Run Android Unit & Robolectric Tests: `gradle :app:testDebugUnitTest`
- Run Windows / Desktop CAD App (JVM): `gradle :desktop:run`
- Build Desktop Distribution & Tests: `gradle :desktop:test :desktop:installDist`
- Automated GitHub Releases (Android APK + Windows `.exe` together): Built and published synchronously via `.github/workflows/build-and-release.yml`, producing `MOBILE_CAD-debug.apk`, standalone `MOBILE_CAD-Setup-1.0.0.exe`, and portable `MOBILE_CAD-windows-x64.zip` (`MOBILE CAD.exe`) together in the `latest` GitHub Release.
- Adding Binary DWG Native SDK: Place compiled ABI libraries (`liblibredwg_jni.so` or ODA JNI wrapper implementing `DefaultDwgSdkBridge.convertDwgToDxf` / `convertDxfToDwg`) under `app/src/main/jniLibs/arm64-v8a/` and `app/src/main/jniLibs/x86_64/`.
