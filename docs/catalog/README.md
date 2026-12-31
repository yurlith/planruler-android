# Offline pipe dimensions

`pipe-sources.json` identifies each manufacturer system separately. Run
`python scripts/import_pipe_library.py` from the repository root to retrieve the
public product tables. Python 3 and `pypdf` are needed (the latter for the Wieland
PDF only). `--offline` rebuilds the data from the downloaded snapshots under the
ignored `artifacts/catalog/raw` directory.

The importer writes `ImportedPipeSizes.kt` and `imported-pipes.json`. The evidence
file records source URLs, exact article numbers, physical dimensions, retrieval
date and source SHA-256. It includes all delivery variants returned by the source;
the size picker combines delivery lengths with identical diameter and wall.
Missing DN is left null. Wall thickness is never calculated by rounding OD/SDR.
The checked SANCO source is the 2022 catalogue, page 5, straight-length table.

132 imported system/size choices cover Geberit Mapress (stainless, C-steel and
Therm), FlowFit, Mepla, PushFit ML, Geberit PE/PN4 and Silent-db20; Nussbaum
Optipress Aquaplus/Therm and Optiflex PE-Xc/PB/PE-RT/Flowpress; Wieland SANCO; and
HakaGerodur GEROtherm DUPLEX SDR11/SDR9. PushFit ML includes only d16/d20/d25.

The app also retains the previously checked 14-size selected EN 10220 steel
series and the GEROtherm KIT 32x3.0 SDR11 reference. Chromstahl and PEX cards are
alternate navigation to the named Mapress stainless and Optiflex PE-Xc series,
not generic dimensions asserted for every alloy or PE-Xa/b/c system. This makes
160 size choices across the 12 navigation groups (including those aliases).

These are pipe dimensions, not a universal manufacturer fittings database or an
approval for an application. Fitting mounting dimensions must stay tied to their
own product series; neither a nominal diameter nor an outside diameter establishes
cross-manufacturer fitting compatibility. Physical dimensions, the article and
the exact source URL are retained in saved isometric pipe specifications.

## Two-socket elbows

The import, last checked on 31 December 2026, holds 227 distinct combinations of
system, series, outside diameter and angle from 16 Swiss product tables. Of these,
123 are Geberit FlowFit, Mepla, PushFit ML or Mapress, 18 are butt-welded Geberit PE
bends (45° and 88.5°), 27 are Geberit Silent-db20 bends and 59 are Nussbaum Optipress or Optiflex. Each record has an article number, a product page and the published
Z from the intersection of the axes to the end of the inserted pipe. Geberit
publishes these Z values in centimetres. The importer converts them to millimetres.
The Nussbaum tables give z in millimetres. The separate angle and compatibility
references for the three Optiflex Profix 85140 elbows are in the source list.

The pipe library displays the applicable articles for the selected pipe. For a
pair of equal elbows, the insert length is the centreline travel minus twice
the sum of Z and the joint allowance. For example, two FlowFit 620.063.00.1
elbows on d32 at 45° each take 23 mm. With H = 500 mm and no allowance the
insert is 500 / sin(45°) − 46 = 661.1 mm to one decimal place.

Only exact matches have automatic Z. The pipe must match a catalogue entry
including its wall. A different angle, a custom dimension or a product without
a verified Z still supports axis geometry. For Geberit PE the deduction is the leg X,
from the axis intersection to the welded face; the length lost in the weld is not
included and can be entered as the joint allowance. Silent-db20 bends have a long leg X and a
short leg X1 (see the front view of PRO_101430); the calculator asks which one faces the
pipe and the isometric drawing never picks one by itself. Check the
actual fitting article before using a cut dimension. Steel 3D bend radii are
a separate explicit calculation.

* [Source list](elbow-sources.json) and [normalised measurements](imported-elbows.json)
* `python -B scripts/import_elbows.py` fetches the public tables and refreshes both outputs.
* `python -B scripts/import_elbows.py --offline` reads locally cached product tables.
* `python -B scripts/import_elbows.py --from-evidence` rebuilds the bundled Kotlin
  table from the checked-in JSON. The Android app needs no network for lookup.

## Fitting reference in 1.15.0

The APK bundles [461 Nussbaum articles](nussbaum-fittings.json) from 36 Swiss
tables and [633 Geberit articles](geberit-fittings.json) from 44 Swiss tables.
These are selected supply-system ranges. The fitting index omits drainage.
The existing pipe library and previously saved project specifications stay intact.

| Category | Articles |
| --- | ---: |
| Elbows | 226 |
| Reducers | 184 |
| Tees | 435 |
| Couplings and unions | 104 |
| Flanges, loose and blind flanges, stub ends and collars | 145 |

The pipe library opens the reference by series and diameter. Choose fittings
to browse all products or type e.g. `80049.24`, `Nussbaum DN20 PN16`,
`4×Ø14 K75`, `Mapress 54 45°` or `15×18×15`. The star list is local to
the installation. Opening an article from an offset shows its exact dimensions
without changing the form. Only the separately verified two-socket elbows
in the calculator supply automatic takeoff values.

Lengths are millimetres. The importer preserves case and subscripts such as
`L` and `l`. Port order in tees is inlet, branch, outlet. Geberit uses d, d1, d2
and Nussbaum d1, d2, d3. Exact port order is retained in the drawing and table.
Do not infer an overall width from a leg length or assume the same numbering
of L and Z across series. The drawing is a schematic. The flange face uses the
published outer and bolt-circle diameters and hole pattern. A dashed centre
opening indicates an unspecified bore. A blind flange has no central opening.
K on a Geberit collar is the shortening limit and can be zero.

932 articles have a published Z or individual Z values. Missing measurements
are left absent. A flange's nominal size and pipe OD are independent. Where a
Swiss Geberit flange lacks DN, the importer checks the [German table](https://catalog.geberit.de/de-DE/product/PRO_332664)
for the same product ID, article, EAN and dimensional fields. 59 articles
carry this additional source. Article 33732 retains both documented nominal
options. All linear dimensions come from the Swiss tables.

For a spot check compare [Nussbaum 80049.24](https://www.nussbaum.ch/de/r/installationstechnik/optipress-aquaplus/fittings/flanschuebergaenge/80049-optipress-aquaplus-flanschuebergang-pn-16-7341914960321900705.html)
and [Geberit Mapress 33744](https://catalog.geberit.ch/de-CH/product/PRO_332665).
Check the exact product and manufacturer's installation instructions before fabrication.

Both importers use Python 3.10 or later. Run from the repository root.

```sh
python -B scripts/import_nussbaum_fittings.py --check
python -B scripts/import_geberit_fittings.py --check
./gradlew :core:model:test
```

Omit `--check` to refresh from manufacturer tables. The `--offline` option
replays a complete local cache from an earlier download. Review changes to
measurements and product coverage before updating the test expectations.

### Isometric pipe cuts

The drawing stores the article and the binding from each socket to the adjoining
pipe. Dimensions are in millimetres. On every calculation the stored deductions
are checked against the packaged catalogue, the actual diameters, series, service
and directions. Changing a run can invalidate a part. In that case the editor
and the CSV withhold the cut until the connection is corrected.

* Measure between the flange sealing face, tee or elbow axis and free pipe end.
  Subtract the two applicable Z dimensions from the true three-dimensional span.
* The drawing and its PDF, SVG and DXF exports print each Z beside its fitting
  (DXF layer `PR_TAKEOUT`); `showTakeouts` on the sheet turns them off. A pipe
  that has only a DN has no product, so it gets no Z until a pipe is chosen.
* Welded steel uses the offset calculator's 3D elbow radius (Z = R · tan(α/2)) and
  equal tee table. The weld gap is a sheet setting, 2 mm by default, deducted once
  per weld; two pipes welded in line share it. Reducers and unequal tees have no Z.
* Tee sockets follow the order through, branch, through. For instance Nussbaum
  80010.24 uses Z1, Z2, Z3 and Geberit 620.121.00.1 uses Z, Z1, Z2.
* A two-socket reducer has one distance between stops. Choose the stop coinciding
  with the drawing point. The pipe on that side gets zero deduction. The other
  pipe takes the whole Z. A spigot reducer accepts pipe on its socket side only
  and uses the spigot tip as the reference. Never substitute H or L for missing Z.

The lower bound for a piece between two press connections uses the L columns in
[Optipress-Aquaplus §5.12.1](https://www.nussbaum.ch/de/t/systembeschrieb/optipress-aquaplus/planung-und-ausfuehrung/129-57.html),
[Optipress-Therm §5.10.1](https://www.nussbaum.ch/de/t/systembeschrieb/optipress-therm/planung-und-ausfuehrung/119-29.html)
and [Optiflex-Flowpress table 19](https://www.nussbaum.ch/upload/rm/sy/st/systembeschrieb-optiflex-299-1-082-pdf-10.pdf#page=25).
Geberit Mapress uses Lmin of the site instructions 971.869 (p. 13) and
[972.156 (p. 67)](https://www.geberit.nl/_assets/local-media/downloadcenter/geberit-mapress-therm-technisch-handboek-972-156-00-0.pdf),
with the larger HCP value from d76.1; FlowFit
[971.620, tables 54–56](https://www.geberit.co.uk/_assets/local-media/literature/installation-guides/geberit-flowfit-installation-guide.pdf);
Mepla the [2020 application technique, tables 25–27](https://cdn-geberit-country-sg.prod.web.geberit.com/_assets/local-media/brochures/2020-geberit-mepla-application-technique.pdf).
Other series show the geometric cut only and state that no minimum is known. Check installation clearances,
minimum lengths and the exact combination of fittings in the product manual.
