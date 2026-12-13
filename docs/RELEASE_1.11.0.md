# PlanRuler 1.11.0 · Pipe drawing and offsets

## Phone workflows

- Home offers a new isometric sheet and a quick offset. The Pipes tab opens the quick calculator. The 3D workshop and catalogue are one tab away. Switching between these tabs preserves the dimensions.
- Start a run on the grid or select an arrow and enter a length. A cyan preview shows the pending run. The green marker identifies the active end. Pan preserves this end. Dragging away from an active end moves the sheet. New run places a separate start.
- Tap a pipe for its length, deletion, a branch at the touched position, or continuation from A or B. In selection mode, tapping a dimension opens its length. When editing length, choose which end stays fixed. The opposite connected side moves together. Undo reverts the edit.
- To make an unconnected crossing, start a new run and turn on Cross without joining. To join, leave it off and tap a reachable open endpoint. The saved graph distinguishes these two operations.
- Open Offset on a sheet for a two-elbow layout. Geometry is usable without a catalogue fitting. Cuts require either a measured Z or an explicit centreline radius and joint allowance. Straight lengths A and B start at 300 mm and can be edited. Oversized fittings get longer initial straights.
- From a quick result open Details → New isometric drawing, review the prefilled offset and add it. This creates a new project. The three sections are inserted together. A rolling offset preserves both displacements, the third direction and the actual fitting angle. A missing nominal size stays unspecified. The drawing stores centreline geometry and the pipe specification. Fabrication inputs in the confirmation sheet are temporary.

## Workflow evidence

| Reference | Observation and decision |
| --- | --- |
| [Easy Isometric](https://www.easyisometric.com/) | Open ends, connector feedback and contextual properties informed the drawing gestures. Generic specifications cannot determine fitting deductions. |
| [Smart Isometrics routing](https://docs.hexagonppm.com/r/en-US/Intergraph-Smart-Isometrics-Help/Version-2019-Service-Pack-1/18017?contentId=j3E9TYGU8_VxqdOjjhgvVg) and [dimension editing](https://docs.hexagonppm.com/r/en-US/Intergraph-Smart-Isometrics-Help/Version-2019-Service-Pack-1/88074) | The documented desktop interaction previews a route and allows length entry on a selected section. On the phone, Finish and the fixed-end control sit beside the current task. |
| [Siemens COMOS Isometrics, p. 17 and pp. 25–30](https://cache.industry.siemens.com/dl/files/319/109815319/att_1122847/v1/Isometrics_enUS_en-US.pdf#page=17) | A large central view and separate command areas informed the toolbar and contextual controls. Fitting selection needs pipe context. |
| [Geberit Pro Switzerland](https://www.geberit.ch/sanitaer-rohrleitungssysteme/digitale-tools-software/geberit-pro/) and [triangle calculator](https://m.catalog.geberit.com/calculators/triangle/de-CH) | Illustrated layouts and a 50 cm, 45° check informed the default profile and the first visible result. |
| [Pipe Trades Pro](https://www.calculated.com/products/pipe-trades-pro-app/) | Separate rise, roll, advance, travel and take-out make the calculation checkable. Show the centreline distance before the cut. |

The comparison used published help, interface screenshots and the Geberit web calculator. Commercial native apps were not installed. The references do not establish a product ranking or replace field testing.

## Regression checks

The Android journeys cover numeric entry, invalid input, rotation, rolling transfer, drawing with a finger, crossing, shared endpoints, branching, both fixed ends, deletion, undo, persistence, catalogue sizes and a 3D edit. The stress journeys use a synthetic reference photo, 2,000 plan measurements and 200 isometric pipes. Check a 320 dp wide screen at 130% font scale in addition to the normal API 35 emulator.

For H = 500 mm at 45°, the expected travel is 707.1 mm and advance is 500 mm. For an explicitly selected welded elbow with R = 76 mm and a 2 mm allowance at each end, the middle cut is 640.1 mm. At 90° it is 344.0 mm. A 300 mm rise with a 400 mm roll gives the same true offset of 500 mm. These examples check the geometry. Use the actual fitting data for fabrication.

The preview package is `com.planruler.app.test`, version `1.11.0-test` (11100), signed with the local debug certificate. Production signing remains separate.
