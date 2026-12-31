"""Import physical dimensions from the Geberit Switzerland product catalog.

python -B scripts/import_geberit_fittings.py
python -B scripts/import_geberit_fittings.py --offline

Dimensions in cm are converted to mm. The Swiss technical table supplies lengths.
Flange DN comes from the Swiss product description or, if omitted, Geberit's DE
table for the same article, EAN and dimensions. Never derive DN from the OD.
"""
import argparse
from concurrent.futures import ThreadPoolExecutor
from decimal import Decimal
import json
from pathlib import Path
import re
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
CACHE = ROOT / 'artifacts/catalog/geberit-fittings'
OUT = ROOT / 'docs/catalog/geberit-fittings.json'

# Two-ended elbows, equal and reducing tees, reducers, couplings and PN10/16 flanges.
PRODUCTS = [
    ('flowfit', 'FlowFit ML', 528398, 528399, 528400, 528397, 528355, 1540088),
    ('mepla-pushfit', 'Mepla ML', 102840, 103894, 103895, 103891, 102836, None),
    ('mepla-pushfit', 'PushFit ML', 102710, 102712, 102713, 102709, 102708, None),
    ('mapress', 'Edelstahl 1.4401', 103025, 103037, 103039, 103019, 103014, 332664),
    ('mapress', 'C-Stahl aussen verzinkt', 103184, 103190, 103191, 103183, 103180, 332671),
    ('mapress', 'Therm 1.4520', 3207561, 3207571, 3207575, 3207557, 3207533, 3208089),
]
KINDS = ('ELBOW', 'TEE', 'TEE', 'REDUCER', 'COUPLING', 'FLANGE')
EXTRAS = [
    ('flowfit', 'FlowFit ML', 'FLANGE', 1637423),
    ('mapress', 'C-Stahl aussen verzinkt', 'FLANGE', 332670),
    ('mapress', 'Therm 1.4520', 'FLANGE', 3939573),
    ('mapress', 'Edelstahl 1.4401', 'FLANGE', 332665),
    ('mapress', 'C-Stahl aussen verzinkt', 'FLANGE', 1422101),
    ('mapress', 'C-Stahl aussen verzinkt', 'FLANGE', 332672),
    ('mapress', 'Edelstahl 1.4401', 'FLANGE', 103073),
    ('mapress', 'Edelstahl 1.4401', 'FLANGE', 103074),
    ('mepla-pushfit', 'Mepla ML', 'FLANGE', 102883),
    ('mepla-pushfit', 'Mepla ML', 'FLANGE', 102885),
]
DN_SUPPLEMENTS = (332664, 332670, 332671, 332665, 1422101, 332672, 103074, 102883)


def url(product):
    if str(product).startswith('de-'):
        return f'https://catalog.geberit.de/de-DE/product/PRO_{product[3:]}'
    return f'https://catalog.geberit.ch/de-CH/product/PRO_{product}'


def fetch(product):
    request = urllib.request.Request(url(product), headers={'User-Agent': 'PlanRuler catalog import (public dimensions)'})
    with urllib.request.urlopen(request, timeout=45) as response:
        data = response.read()
    (CACHE / f'{product}.html').write_bytes(data)


def tables():
    for family, variant, *products in PRODUCTS:
        for kind, product in zip(KINDS, products, strict=True):
            if product:
                yield family, variant, kind, product
    yield from EXTRAS


def articles(product):
    html = (CACHE / f'{product}.html').read_text(encoding='utf-8')
    chunks = []
    for m in re.finditer(r'self\.__next_f\.push\((.*?)\)</script>', html):
        chunks.extend(x for x in json.loads(m[1]) if isinstance(x, str))
    flight = ''.join(chunks)
    payload = flight[flight.index('"articles":[') + len('"articles":'):]
    rows, _ = json.JSONDecoder().raw_decode(payload)
    return [row for row in rows if not row.get('archived')]


# Length fields from the chosen tables. m and k are hole and bolt-circle diameters.
# Lowercase symbols represent partial dimensions, distinct from L and H.
UNITS = {
    **dict.fromkeys(('d, ø', 'd1, ø', 'd2, ø', 'di, ø', 'da, ø', 'k', 'm'), 'mm'),
    **dict.fromkeys(('L', 'L1', 'l', 'l2', 'D', 'H', 'h', 'K', 'Z', 'Z1', 'Z2'), 'cm'),
    'arc': '°', 'n': 'St.',
}


def number(value, factor):
    if not re.fullmatch(r'\d+(?:\.\d+)?', value):
        raise ValueError(f'Expected a single numeric value, found {value!r}')
    result = Decimal(value) * factor
    return int(result) if result == int(result) else float(result)


def nominal_size(product, row, supplements):
    """Preserve multiple DN values (notably 15 / 12 on 33732) without choosing one."""
    nominal = re.search(r'\bDN[= ]?(\d+)\b', row['description'])
    if nominal:
        return {'dn': int(nominal[1])}
    companion = supplements[row['id']]
    def dimensions(r):
        return {a['tableHeader']: (a['unitOfMeasure'], [v['value'] for v in a['values']])
                for a in r['technicalAttributes'] if a['tableHeader'] in UNITS or a['tableHeader'] == 'PN'}
    if (not re.fullmatch(r'\d{13}', row['eanCode']) or row['eanCode'] != companion['eanCode']
            or dimensions(row) != dimensions(companion)):
        raise ValueError(f"Review cross-country DN for {row['id']}")
    field, = [a for a in companion['technicalAttributes'] if a['tableHeader'] == 'DN']
    options = [int(v['value']) for v in field['values']]
    if not options or min(options) <= 0:
        raise ValueError(f"Missing DN for {row['id']}")
    result = {'dn': options[0]} if len(options) == 1 else {'dnOptions': options}
    return dict(result, dnSource=url(f'de-{product}'))


def fitting(family, variant, kind, product, row, supplements):
    article = row['id']
    dims = {}
    pn = None
    for attr in row['technicalAttributes']:
        symbol = attr['tableHeader']
        if symbol in ('NPK-Nr.', 'Gültig für System'):
            continue
        values = [v['value'] for v in attr['values']]
        unit = attr['unitOfMeasure']
        if symbol == 'PN' and unit == 'bar' and kind == 'FLANGE' and values in (['10', '16'], ['6']):
            pn = 'PN' + '/'.join(values)
            continue
        if len(values) != 1 or unit != UNITS.get(symbol) or symbol in dims:
            raise ValueError(f'{article}: check {symbol} {unit} {values}')
        value = number(values[0], 10 if unit == 'cm' else 1)
        # K = 0 on some collars explicitly rules out shortening.
        if value > 5000 or (value == 0 and symbol != 'K'):
            raise ValueError(f'{article}: check {symbol}={value}')
        dims[symbol] = value

    d = dims.pop('d, ø', None)
    if d is None and product != 102885:
        raise ValueError(f'{article}: missing pipe diameter')
    angle = dims.pop('arc', None)
    if kind in ('ELBOW', 'TEE'):
        if angle is None or not 0 < angle <= 90:
            raise ValueError(f'{article}: missing or invalid angle')
    elif angle is not None:
        raise ValueError(f'{article}: unexpected angle')
    extra = {}
    if kind == 'TEE':
        # Port order d (run), d1 (branch), d2 (run), not sorted by size.
        # An equal tee carries just d.
        if ('d1, ø' in dims) != ('d2, ø' in dims):
            raise ValueError(f'{article}: check the tee ports')
        diameters = [d, dims.pop('d1, ø', d), dims.pop('d2, ø', d)]
    elif kind == 'REDUCER':
        diameters = [d, dims.pop('d1, ø')]
        if family == 'mapress':
            if 'Einschubende' not in row['description'] or 'H' not in dims:
                raise ValueError(f'{article}: check the spigot end')
            extra['connection'] = 'SPIGOT'
    elif kind == 'FLANGE':
        diameters = [] if d is None else [d]
        for diameter in ('da', 'di'):
            if f'{diameter}, ø' in dims:
                dims[diameter] = dims.pop(f'{diameter}, ø')
        description = row['description']
        if product == 102883 and 'PN 6 und PN 10/16' in description:
            pn = 'PN6/10/16'
        if pn is None:
            raise ValueError(f'{article}: missing PN')
        if 'Bund mit ' in description:
            # A separate stub end for a loose flange has no bolt holes.
            extra['connection'] = pn + ' COLLAR'
        else:
            suffix = ''
            if 'Losflansch' in description:
                suffix = ' LOOSE'
            elif 'Einschubende' in description:
                suffix = ' SPIGOT'
            extra.update(connection=pn + suffix, holes=f"{dims.pop('n')} × Ø{dims['m']}")
        extra.update(nominal_size(product, row, supplements))
    else:
        diameters = [d, d]
    if not dims or any(', ø' in k for k in dims):
        raise ValueError(f'{article}: review dimensions {dims}')
    return dict(family=family, variant=variant, kind=kind, article=article, source=url(product),
                diameters=diameters, angle=angle, dimensions=dims, **extra)


def validate(rows):
    by_id = {r['article']: r for r in rows}
    if not rows or len(rows) != len(by_id):
        raise ValueError('Empty or duplicate article list')
    sources = {(family, variant, kind, url(p)) for family, variant, kind, p in tables()}
    if {(r['family'], r['variant'], r['kind'], r['source']) for r in rows} != sources:
        raise ValueError('Unexpected or missing product pages')
    variants = set()
    for r in rows:
        key = (r['family'], r['variant'], r['kind'], tuple(r['diameters']), r['angle'], r.get('connection'))
        if key in variants:
            raise ValueError(f'Ambiguous options for {key}')
        variants.add(key)
        if r['kind'] == 'FLANGE':
            if bool(r.get('dn')) == bool(r.get('dnOptions')):
                raise ValueError(f"Missing or ambiguous DN for {r['article']}")
            if 'dnSource' in r and r['dnSource'] != r['source'].replace('ch/de-CH', 'de/de-DE'):
                raise ValueError(f"Unrelated DN source for {r['article']}")
    # The takeoff calculator uses only the separately vetted two-socket articles.
    # If either catalogue diverges, review the manufacturer changes before publishing.
    reference = json.loads((OUT.parent / 'imported-elbows.json').read_text(encoding='utf-8'))
    for table in reference['sources']:
        if not table['url'].startswith('https://catalog.geberit.ch/'):
            continue
        for expected in table['rows']:
            r = by_id[expected['article']]
            if (r['family'] != table['family'] or r['variant'] != table['variant']
                    or r['source'] != table['url'] or r['kind'] != 'ELBOW'
                    or r['diameters'] != [expected['outsideMm']] * 2
                    or r['angle'] != expected['angleDeg'] or r['dimensions']['Z'] != expected['zMm']):
                raise ValueError(f"Disagrees with calculator data for {r['article']}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--offline', action='store_true', help='Parse cached product pages only.')
    parser.add_argument('--check', action='store_true', help='Validate the committed data without downloading anything.')
    args = parser.parse_args()
    if args.check:
        rows = json.loads(OUT.read_text(encoding='utf-8'))
        validate(rows)
    else:
        if not args.offline:
            CACHE.mkdir(parents=True, exist_ok=True)
            with ThreadPoolExecutor(3) as pool:
                sources = [p for *_, p in tables()] + [f'de-{p}' for p in DN_SUPPLEMENTS]
                list(pool.map(fetch, sources))
        rows = []
        for family, variant, kind, product in tables():
            data = articles(product)
            if not data:
                raise ValueError(f'No current articles for {url(product)}')
            supplements = {}
            if product in DN_SUPPLEMENTS:
                supplements = {r['id']: r for r in articles(f'de-{product}')}
            rows.extend(fitting(family, variant, kind, product, r, supplements) for r in data)
        validate(rows)
        # One complete article per line for easy review of manufacturer updates.
        entries = ',\n'.join('  ' + json.dumps(r, ensure_ascii=False) for r in rows)
        OUT.write_text('[\n' + entries + '\n]\n', encoding='utf-8', newline='\n')
    print(len(rows), 'Geberit fittings from', len({r['source'] for r in rows}), 'tables')


if __name__ == '__main__':
    main()
