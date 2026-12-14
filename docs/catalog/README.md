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

The 14 December 2026 import adds 182 distinct combinations of system, series,
outside diameter and angle from 13 Swiss product tables. Of these, 123 are
Geberit FlowFit, Mepla, PushFit ML or Mapress and 59 are Nussbaum Optipress
or Optiflex. Each record has an article number, a product page and the published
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
a verified Z (including PE drainage) still supports axis geometry. Check the
actual fitting article before using a cut dimension. Steel 3D bend radii are
a separate explicit calculation.

* [Source list](elbow-sources.json) and [normalised measurements](imported-elbows.json)
* `python -B scripts/import_elbows.py` fetches the public tables and refreshes both outputs.
* `python -B scripts/import_elbows.py --offline` reads locally cached product tables.
* `python -B scripts/import_elbows.py --from-evidence` rebuilds the bundled Kotlin
  table from the checked-in JSON. The Android app needs no network for lookup.
