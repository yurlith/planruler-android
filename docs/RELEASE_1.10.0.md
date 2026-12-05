# PlanRuler 1.10.0 — catalog sizes and direct pipe editing

Pipe drawing now exposes selection, deletion and separate runs without searching
through the previous long menu. This builds on the compact white/blue design in
1.9.0.

## Drawing

- Tap a pipe, including its open end, to select it while drawing. Length,
  continuation and deletion appear directly below the canvas. Long press opens
  the selected section's actions: continue from either end, change material,
  branch at the touched point, split or delete.
- New run explicitly asks for a new starting point. Cross without joining keeps
  intersecting pipes topologically separate and draws a visible interruption
  under the crossing. The shared export scene also preserves that interruption.
  A deliberate branch still splits the host and creates a tee.
- A two-column Actions panel groups drawing, pipe library, service, grid,
  offset, valves, parts, sheets and exports. Grid/display controls retain system
  codes, elevations and dimensions. Selecting a pipe no longer shifts it on
  screen when the bottom controls change height.
- Deletion, branching and service changes use the existing undo and project
  persistence paths. Changing one selected pipe's service preserves its material
  and physical size and leaves adjacent pipes unchanged.

## Ready-to-use pipe sizes

The library now supplies 132 imported system/size choices from public Geberit,
Nussbaum, Wieland and HakaGerodur tables. Together with the previously checked
steel/KIT series and alternate Chromstahl/PEX navigation, there are 160 choices
across 12 groups. See [catalog coverage and sources](catalog/README.md).

Choose a manufacturer series and a diameter button: wall thickness, article and
source are supplied automatically and saved with the pipe. Manual dimensions
remain optional. Search dismisses its keyboard after a family is chosen.

The reproducible importer stores numerical source evidence and SHA-256 hashes.
Unknown DN remains unknown. Pipe dimensions do not constitute a complete
manufacturer fittings or compatibility database; fitting mounting dimensions
remain specific to their product series.

## Validation — 5 December 2026

- 485 unique JVM tests passed; full Android lint, translation and offline/privacy
  checks passed. Affected lint targets passed again after the final menu changes.
- Nine distinct API 35 emulator journeys passed across the final verification
  runs: catalog selection/validation, touch drawing, crossing without a tee,
  length editing, delete/undo/reopen, typed offset, node movement, photo-reference
  measurement and deliberate branching/service editing.
- Real screenshots inspected for the size picker, crossing, selected pipe,
  actions panel and tee. Preview installed from the delivered Desktop file and
  cold launched with the prior preview project preserved.
- Package `com.planruler.app.test`, label `PlanRuler test`, version
  `1.10.0-test` / `11000`. Uses the existing debug certificate and updates the
  separate test app; production application data is separate.
- Desktop file: `PlanRuler-1.10.0-test.apk`, 13,059,471 bytes.
- SHA-256: `4a74234ae9a2f04c295f2a2165ab3582fa5595866df04787595fa11fd25d8b12`.

Physical-phone acceptance and production signing are separate from this preview.
