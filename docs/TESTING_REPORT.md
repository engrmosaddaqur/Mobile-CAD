# CAD MASTER Testing & Verification Report

## Automated Unit & Integration Suites
- **Shared Core & Android Engine (`CadPureEngineTest`)**:
  - Formatter precision (Decimal, Architectural, Engineering, Fractional, Scientific, DMS, Gradians).
  - `.cadmaster` lossless round-trip across hatches, multilines, MText, blocks, layouts, and ordinate dimensions.
  - AC1024 DXF round-trip preserving layers, styles, hatches, multilines, and dimensions.
  - Analytic geometry intersections, `ALIGN`, `LENGTHEN`, `BOUNDARY` polygon tracing, `SnapEngine` (`END`, `MID`, `CEN`, `INT`, `QUA`, `PER`, `TAN`, `NODE`, `PARALLEL`, `OTRACK`), touch snap tolerance & candidate cycling, `UndoRedoManager` transactions, `LayerManagerService`, `CadViewportTransform`, `CadDimensioningEngine`, and `CadVectorExporter` (PDF & SVG).
- **Windows Desktop Module (`DesktopEngineTest`)**:
  - Viewport zoom/pinch/pan transforms, Java2D `DesktopRenderer` offscreen rendering (`CadHatch`, `CadMultiline`, `MText`, lineweights, LOD), `.cadmaster` file I/O, PDF/SVG/PNG desktop exports, and custom vector `DesktopToolbarIcons`.

## Build Verification Targets
- Android Debug APK & Bundle (`:app:assembleDebug :app:bundleDebug`)
- Windows JVM Distribution (`:desktop:installDist`) & CI/CD `jpackage` + Inno Setup `.exe` installer (`.github/workflows/build-and-release.yml`)
