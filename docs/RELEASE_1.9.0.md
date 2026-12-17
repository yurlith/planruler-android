# PlanRuler 1.9.0 — approved compact design

The application now uses the reviewed white/blue visual direction: compact rectangular controls, outlined cards, pale graph paper and full pipe silhouettes. Light is the default for new preferences; existing theme choices remain available.

## Workspaces

- Home actions and project cards use compact horizontal layouts. Settings show a seven-section overview and expand one group at a time.
- The isometric editor keeps the system above the canvas, all six directions in one row, and length/add controls beside each other. Pipe bodies have shaded walls, open mouths, rounded elbows and joint seams. Their minimum screen width is illustrative; saved centreline coordinates and dimensions remain authoritative.
- The two-elbow offset calculator shows the full pipe outline, uses two direction selectors, and keeps the resulting cuts and insertion action accessible. All inputs fit on the tested 1080×2340 / 440 dpi phone screen. Smaller screens and larger fonts retain scrolling.
- The 3D workshop opens with its viewport and short project/parameter access controls instead of expanded forms above the model. The existing 3D renderer uses the same blue palette, with separately distinguishable part colours.
- Shared shapes and colours also apply to measurement, import, export and project screens.

## Swiss pipe library

Twelve navigation families cover steel, stainless steel, Geberit Mapress, FlowFit, Mepla/PushFit, Nussbaum Optipress and Optiflex, PEX, copper, Geberit PE, Silent-db20 and PE100-RC for Sole. Search and application filters are available in both the drawing editor and the standalone reference screen. Existing standard fitting tables remain reachable.

This is a family library with editable physical pipe dimensions, not a complete manufacturer SKU or compatibility database. The supplied manufacturer size example is HakaGerodur GEROtherm KIT PE100-RC 32×3.0, SDR11, from https://www.hakagerodur.ch/de/gerotherm-kit-erdreichkollektoren/. Other dimensions are entered from the pipe datasheet; a modified example does not retain its SDR. Manufacturer references are linked from the family details.

Outside diameter and wall thickness are saved separately from nominal DN. Old projects still decode. Physical reductions are classified and reported without assigning an invented DN, and fitting takeoffs distinguish library materials. Drainage PE and brine PE have separate groups. Inferred network fittings are geometric takeoffs, not purchased manufacturer parts.

## Validation — 5 December 2026

- 477 unique JVM tests passed, including size validation, old/new serialization and physical-diameter reduction takeoff.
- Android lint, translation coverage and offline/privacy checks passed. The translation check now includes the same feature dictionaries used at runtime; 18 previously uncovered UI keys were completed in the release languages.
- 17 API 35 Android journeys passed: the library, drawing by touch/typed length, offset/undo, node edits, persistence, photo measurement, system picker/export, navigation/languages and two 3D editing scenarios.
- After compacting the offset calculator, four affected journeys passed again. After the final catalog navigation change, its two journeys passed again.
- Real emulator screenshots inspected for home, catalog, pipe cross-section, drawing, offset and 3D. No physical-phone acceptance is claimed.
- Preview APK signature verified. Package `com.planruler.app.test`, label `PlanRuler test`, version `1.9.0-test` / `10900`. It updates the separate test app; production data is separate.
- Desktop APK: `PlanRuler-1.9.0-test.apk`, 12,992,057 bytes.
- SHA-256: `0ecc240f34df905aa99f27fbfa9b2bbeb0ea9456e25efc965cff7ff46567ce3c`.

The preview uses the existing Android debug certificate. Google Play signing and publication remain separate from this preview delivery.
