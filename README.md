# Mobile CAD
**Tagline:** *Professional CAD Design & Drafting Software*

Mobile CAD is a cross-platform 2D Computer-Aided Design application for **Android Smartphones**, **Android Tablets**, and **Windows Desktop (Windows 10/11 `.exe`)**, inspired by the classic AutoCAD 2007 workspace while supporting touch gestures, adaptive tablet rails, and hardware-accelerated rendering.

## Download on GitHub (Android `.APK` & Windows `.EXE`)

Every push or manual run of **Actions -> Build & Release Mobile CAD (APK + AAB + Windows EXE)** automatically builds and publishes ready-to-install files under **Releases -> Mobile CAD Latest** (and as workflow **Artifacts**):

| Platform | File | Direct GitHub Release Link |
| :--- | :--- | :--- |
| **Android Phone / Tablet** | `Mobile_CAD-debug.apk` | [Download Android APK](releases/latest/download/Mobile_CAD-debug.apk) |
| **Android App Bundle** | `Mobile_CAD-debug.aab` | [Download Android AAB](releases/latest/download/Mobile_CAD-debug.aab) |
| **Windows 10 / 11 Installer** | `Mobile_CAD-Setup-1.0.0.exe` | [Download Windows Setup (.EXE)](releases/latest/download/Mobile_CAD-Setup-1.0.0.exe) |
| **Windows 10 / 11 Portable** | `Mobile_CAD-windows-x64.zip` | [Download Portable Zip (`Mobile CAD.exe`)](releases/latest/download/Mobile_CAD-windows-x64.zip) |

> **First-time GitHub setup tip:** After pushing to GitHub, open the **Actions** tab and verify `Build & Release Mobile CAD (APK + AAB + Windows EXE)` finishes green, or click **Run workflow** manually. If Releases do not appear, check **Settings -> Actions -> General -> Workflow permissions** and enable **Read and write permissions**.

## Core Architecture
1. **Shared CAD Core Engine (`com.example.cad.{model,geometry,engine,io}`)**
   - **Entities (`CadEntities.kt`)**: `CadLine`, `CadPolyline`, `CadCircle`, `CadArc`, `CadEllipse`, `CadSpline`, `CadPoint`, `CadRay`, `CadXLine`, `CadMultiline`, `CadHatch`, `CadText` (Single & Multiline `MTEXT`), `CadBlockReference`, and `CadDimension` (Linear, Aligned, Angular, Radius, Diameter, Arc Length, Continue, Baseline, Ordinate, Leader, Multileader).
   - **Geometry & Modifications (`GeometryEngine`, `GeometryOperations`)**: Analytic intersections (line/arc/circle), Window & Crossing selection, Move, Copy, Rotate, Scale, Mirror, Offset, Trim, Extend, Fillet, Chamfer, Stretch, Break, Join, Explode, Rectangular/Polar Array, Align, Lengthen, Erase, boundary detection, and associative dimension updates.
   - **Precision Snapping (`SnapEngine`)**: Endpoint, Midpoint, Center, Quadrant, Intersection, Perpendicular, Tangent, Nearest, Extension, Node, Parallel, OTRACK alignment, Ortho, Polar tracking, Grid Snap, and touch snap candidate cycling & hysteresis.
   - **Command Line (`CommandProcessor`, `CadToolExecutor`)**: Interactive CLI supporting command aliases, macros, coordinate entry (`X,Y`, `@DX,DY`, `@DIST<ANGLE`), and `UndoRedoManager` transactions.
   - **File I/O (`CadMasterCodec`, `DxfParser`, `DxfWriter`, `DwgEngine`, `CadVectorExporter`)**:
     - `.cadmaster` native lossless archive format.
     - Streaming AC1024 DXF reader & writer preserving layers, ACI colors, linetypes, lineweights, blocks, units, hatches, multilines, MText, and dimensions.
     - Vector PDF, SVG 1.1, and high-resolution PNG / JPG export with Paper Space title block and plot style configuration.
     - Binary DWG version header detection (`AC1012`–`AC1032`), DXF-wrapped DWG direct reading, and JNI bridge (`DefaultDwgSdkBridge`) for LibreDWG / ODA Drawings SDK.

2. **Platform Workspaces**
   - **Windows Desktop (`:desktop` module — Swing + Java2D)**: AutoCAD 2007 Classic chrome featuring custom vector toolbar artwork (`DesktopToolbarIcons`), 12-menu bar, Standard toolbar, side-by-side collapsible left `DRAW` & `MODIFY` vertical toolbars, right `DIMENSION` toolbar, dockable/collapsible right panels (Layers, Properties, Blocks Manager, Design Properties, Drawing Explorer), central black Model Space with `Model | Layout 1 | Layout 2` tabs, scrollable CLI, and precision status bar (`SNAP`, `GRID`, `ORTHO`, `POLAR`, `OSNAP`, `OTRACK`, `LWT`, `DYN`, `UNITS`).
   - **Android Tablet & Phone (`:app` module — Jetpack Compose Material 3)**: `BoxWithConstraints` adaptive workspace (`>= 600.dp` Classic Tablet layout with collapsible Draw/Modify/Dimension rails + dockable side panel; `< 600.dp` mobile-first layout with gesture-optimized canvas, touch snap loupe, and collapsible bottom sheet), Room-backed recent drawings + auto-save recovery, and DataStore preferences.

## Documentation
- [User Manual](docs/USER_MANUAL.md)
- [File Formats & DWG Support](docs/FILE_FORMATS.md)
- [Testing & Verification Report](docs/TESTING_REPORT.md)

## Building & Running
- **Build Android Debug APK & AAB:** `gradle :app:assembleDebug :app:bundleDebug`
- **Run Android Unit Tests:** `gradle :app:testDebugUnitTest`
- **Run Windows/JVM Desktop App:** `gradle :desktop:run`
- **Run Desktop Unit Tests & Stage Dist:** `gradle :desktop:test :desktop:installDist`
- **Automated CI/CD Releases:** `.github/workflows/build-and-release.yml` builds and publishes synchronized `Mobile_CAD-debug.apk`, `Mobile_CAD-debug.aab`, `Mobile_CAD-Setup-1.0.0.exe`, and `Mobile_CAD-windows-x64.zip` (`Mobile CAD.exe`) on every push.
