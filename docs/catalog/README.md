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
