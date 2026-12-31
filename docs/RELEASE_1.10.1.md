# PlanRuler 1.10.1 — measurement and usability audit

## Behaviour changes

- Android Back in the plan workspace now cancels the current point pick, overlay,
  draft or selection before returning to projects. Previously it could close the
  activity instead of returning to the project list.
- Rotating the isometric editor preserves the drawing tool, new-run mode and
  chain origin. A second entered length continues the same run after rotation.
- The drawing is clipped to its canvas, so pipes and dimensions cannot cover the
  header or controls.
- Landscape uses a drawing area on the left and a scrollable control panel on the
  right, including a 320 dp phone rotated to 568 dp width. Previously the bottom
  dock could consume the entire drawing area.
- During length entry the system/grid row and secondary tools collapse. The
  drawing preview, directions, length and Add action remain visible above the
  keyboard. Android resizes the window instead of panning the header off screen.
  Add and keyboard Done clear input focus; tapping the drawing also ends entry.
- Add and Continue use shorter translated labels. The tool row can scroll on
  narrow screens.

The white/blue pipe contours, drawing actions, offset calculator and imported
pipe library from [1.10.0](RELEASE_1.10.0.md) remain part of this branch.

## Measurement checks — 11 December 2026

- Three new JVM stress tests exercise 5,000 deterministic random segments across
  five length units, invalid calibration values, 2,000 stored measurements,
  500 viewport zoom operations and repeated recalibration/undo/redo.
- A real UI journey imports a synthetic 4096 × 3072 image, rejects a zero known
  length, accepts the decimal-comma reference `8,0`, and measures half that
  reference as **4.0 m**. Calibration and geometry survive activity recreation.
- The existing PDF journey covers scale 1:50, measurement, page switching,
  recreation and export. Other document journeys cover photo orientation,
  corrupt import handling and aligned page revision review.

These are software calibration checks with controlled fixtures. They do not
measure camera perspective error or establish the accuracy of an arbitrary
photograph without calibration.

## Load and layout checks

API 35 emulator, software GPU, 1080 × 2340 / density 440. Final audit observations:

| Fixture | Open | Gesture including 250 ms input and settling | Persistence |
| --- | --- | --- | --- |
| 2,000 plan measurements | 971 ms | 12 pans: median 404 ms, max 880 ms | Geometry unchanged after pan, pinch and reopen; sum 1,000 m |
| 200 isometric pipes / 400 nodes | 246 ms | 8 pans: max 454 ms | Nodes and pipes unchanged after reopen |

These are single-run instrumentation timings, not FPS or physical-device
benchmarks. The tests allow 15 seconds to open and 3 seconds per gesture to catch
major regressions without assuming identical CI/emulator hardware.

The input/rotation journey also passed at 720 × 1280 / density 360 (320 dp width)
with Android font scale 1.3. It checks that the keyboard leaves at least 64 dp of
drawing preview, Add is visible, landscape retains at least 96 dp of canvas, and
two 1,250 mm entries across rotation produce a 2,500 mm endpoint.

Real screenshots were inspected for the keyboard, compact portrait and
landscape, heavy fixtures and the updated preview. This is an engineering
usability audit, not a study with recruited users. On the smallest landscape
configuration, secondary controls still require scrolling in the side panel.

## Verification

- **488 unique JVM tests passed**, with full Android lint, translation coverage
  and offline/privacy checks.
- **21 distinct emulator journeys passed across the final verification runs**:
  four audit journeys, seven document journeys, three direct pipe-edit journeys,
  two workbench journeys, two completion journeys, two library/design journeys
  and the performance smoke test. The final affected subset (12 journeys) passed
  after the last input-layout change; the compact journey additionally passed
  with the small-screen/130% font configuration.
- Test setup now leaves a previously restored isometric workspace before
  opening document fixtures. Counter selection uses the current More menu.
  These fixture/selector repairs are separate from the application fixes above.

Build: `./gradlew test lint :app:assembleDebug :app:assembleDebugAndroidTest :app:assemblePreview`.

The instrumentation fixtures are for a dedicated emulator. The document test
class clears that application's test projects during setup. Install the debug
and androidTest APKs, then run `am instrument -w -e class` with these classes:

```text
com.planruler.app.AuditStressJourneyTest
com.planruler.app.PlanRulerDocumentJourneysTest
com.planruler.app.IsometricUsabilityJourneyTest
com.planruler.app.IsometricWorkbenchJourneyTest
com.planruler.app.IsometricCompletionJourneyTest
com.planruler.app.DesignLibraryJourneyTest
com.planruler.app.PerformanceSmokeTest
```

Runner: `com.planruler.app.test/androidx.test.runner.AndroidJUnitRunner`.
Audit screenshots and timing observations are written to the target app's
external files directory as `audit-*.png` and `audit-metrics.txt`.

## Preview deployment

- Delivered `PlanRuler-1.10.1-test.apk`, **13,083,733 bytes**.
- SHA-256: `31a56feeb626e4a88399ab98f1f6b9ab9e1e20851689eaf286df88920af42e57`.
- Package `com.planruler.app.test`, version `1.10.1-test` / `11001`, label
  **PlanRuler test**; existing debug certificate unchanged.
- Installed the previous Desktop 1.10.0 preview, opened its existing crossing
  project, then installed the exact new Desktop APK with `adb install -r`.
  Both saved project files were byte-identical immediately after installation.
  After cold launch (1,163 ms reported by Android), project IDs, names, pages,
  calibration, measurements, isometric nodes, pipes and components still matched.
- The preview updates the separate test app. Production signing and testing on
  the user's physical phone remain outside this emulator verification.
