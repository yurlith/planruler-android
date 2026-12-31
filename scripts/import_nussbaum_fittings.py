"""Read Swiss Nussbaum tables, keeping article-specific dimensions in mm.

python -B scripts/import_nussbaum_fittings.py            # refresh tables
python -B scripts/import_nussbaum_fittings.py --offline  # replay cached HTML
python -B scripts/import_nussbaum_fittings.py --check    # validate shipped JSON

Only fittings of the listed systems with unambiguous ports are included.
No threaded pipe adapters, sliding or mixed-system parts. The Ø16 Flowpress 1-LU tables
are distinct from Flowpress formstabil and deliberately omitted.
"""
import argparse
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
from hashlib import sha256
import json
import re
import urllib.request

from import_pipe_library import CACHE, NussbaumTable, ROOT, number

DOCS = ROOT / 'docs/catalog'
OUTPUT = DOCS / 'nussbaum-fittings.json'
SNAPSHOTS = ROOT / 'artifacts/catalog/nussbaum-raw'
BASE = 'https://www.nussbaum.ch/de/r/installationstechnik/'
# Reuse the two-socket sources and family/variant labels in elbow-sources.json.
OTHER_TABLES = (
    'optiflex-flowpress/fittings/muffen/84236-optiflex-flowpress-kupplung-7341915024400380458.html',
    'optiflex-flowpress/fittings/t-stuecke/84242-optiflex-flowpress-t-stueck-7341915024405380457.html',
    'optiflex-profix/fittings/muffen/85136-optiflex-profix-kupplung-7341915012418578644.html',
    'optiflex-profix/fittings/t-stuecke/85142-optiflex-profix-t-stueck-7341915012416384339.html',
    'optipress-aquaplus/fittings/bogen-und-winkel/80001-optipress-aquaplus-bogen-90-7341914960263540568.html',
    'optipress-aquaplus/fittings/bogen-und-winkel/80004-optipress-aquaplus-bogen-45-7341914960265540568.html',
    'optipress-aquaplus/fittings/flanschuebergaenge/80049-optipress-aquaplus-flanschuebergang-pn-16-7341914960321900705.html',
    'optipress-aquaplus/fittings/flanschuebergaenge/80051-optipress-aquaplus-flanschuebergang-pn-16-7341914961098900705.html',
    'optipress-aquaplus/fittings/flanschuebergaenge/80052-optipress-aquaplus-flanschboerdel-pn-16-7341914961321900705.html',
    'optipress-aquaplus/fittings/flanschuebergaenge/80053-losflansch-pn-10-7341914961322900705.html',
    'optipress-aquaplus/fittings/flanschuebergaenge/80053-losflansch-pn-16-7341914961593900705.html',
    'optipress-aquaplus/fittings/flanschuebergaenge/80055-blindflansch-pn-10-7341914961994900705.html',
    'optipress-aquaplus/fittings/flanschuebergaenge/80056-blindflansch-pn-16-7341914961995900705.html',
    'optipress-aquaplus/fittings/flanschuebergaenge/81049-optipress-aquaplus-flanschuebergang-pn-16-7341914960258900705.html',
    'optipress-aquaplus/fittings/muffen/80020-optipress-aquaplus-muffe-7341914960287123483.html',
    'optipress-aquaplus/fittings/reduktionen/80021-optipress-aquaplus-reduktion-7341914960296512092.html',
    'optipress-aquaplus/fittings/reduktionen/81021-optipress-aquaplus-reduktion-7341914960228512092.html',
    'optipress-aquaplus/fittings/t-stuecke/80010-optipress-aquaplus-t-stueck-7341914960278929178.html',
    'optipress-aquaplus/fittings/t-stuecke/81010-optipress-aquaplus-t-stueck-7341914960211929178.html',
    'optipress-aquaplus/fittings/verschraubungen/80041-optipress-aquaplus-verschraubung-7341914960310706398.html',
    'optipress-aquaplus/fittings/verschraubungen/81041-optipress-aquaplus-verschraubung-7341914960248706398.html',
    'optipress-therm/fittings/bogen-und-winkel/55001-optipress-therm-bogen-90-7341914991500053538.html',
    'optipress-therm/fittings/bogen-und-winkel/55004-optipress-therm-bogen-45-7341914991502053538.html',
    'optipress-therm/fittings/flanschuebergaenge/55049-optipress-therm-flanschuebergang-pn-16-7341914991549025066.html',
    'optipress-therm/fittings/flanschuebergaenge/55050-optipress-therm-flanschuebergang-pn-6-7341914991550025066.html',
    'optipress-therm/fittings/muffen/55020-optipress-therm-muffe-7341914991520442148.html',
    'optipress-therm/fittings/reduktionen/55021-optipress-therm-reduktion-7341914991521442149.html',
    'optipress-therm/fittings/t-stuecke/55010-optipress-therm-t-stueck-7341914991511247843.html',
    'optipress-therm/fittings/verschraubungen/55041-optipress-therm-verschraubung-7341914991536636455.html',
)


def read(name):
    return json.loads((DOCS / name).read_text(encoding='utf-8'))


def sources():
    systems = {}
    tables = {}
    for info in read('elbow-sources.json'):
        url = info['url']
        if url.startswith(BASE):
            system = url[len(BASE):].split('/')[0]
            systems[system] = tables[url] = info['family'], info['variant']
    for path in OTHER_TABLES:
        tables[BASE + path] = systems[path.split('/')[0]]
    return tables


def parse_row(row, url, system, heading):
    article = row['Art.-Nr.']
    code = url.split('/')[-1][:5]
    if not re.fullmatch(code + r'\.\d+', article) or code not in heading:
        raise ValueError(f'Unexpected product {article} at {url}')
    spigot = 'mit Einsteckende' in heading
    metadata = {'connection': 'SPIGOT'} if spigot else {}
    angle = None
    # W is Winkel (angle), Greek ζ is a loss coefficient. Neither is a length.
    symbols = {k.upper(): number(v) for k, v in row.items() if re.fullmatch('[zLHB][0-3]?', k)}
    if '/bogen-und-winkel/' in url:
        kind = 'ELBOW'
        ports = ('d', 'D') if spigot else ('d', 'd')
        # The 85140 angle comes from angleSource in elbow-sources.json and
        # is cross-checked against the existing calculation catalogue below.
        angle = 90.0 if code == '85140' else number(row['W'].removesuffix('°'))
        if code != '85140' and not row['W'].endswith('°'):
            raise ValueError(f'Angle unit missing at {article}')
    elif '/t-stuecke/' in url:
        kind, ports = 'TEE', ('d1', 'd2', 'd3')
    elif '/muffen/' in url:
        ports = ('d', 'd1' if 'd1' in row else 'd')
        kind = 'COUPLING' if number(row[ports[0]]) == number(row[ports[1]]) else 'REDUCER'
    elif '/reduktionen/' in url and spigot:
        # The larger D here is an insertion end, not the housing diameter.
        kind, ports = 'REDUCER', ('D', 'd')
    elif code in ('55041', '80041', '81041'):
        # G describes the union nut, not a female or male pipe port.
        kind, ports = 'COUPLING', ('d', 'd')
        metadata.update(connection='UNION', thread='G ' + row['G'])
        symbols.update(S=number(row['S']), S1=number(row['S1']))
    elif '/flanschuebergaenge/' in url:
        kind = 'FLANGE'
        pressure = re.search(r'\bPN (\d+)\b', heading)
        if not pressure or f'-pn-{pressure[1]}-' not in url:
            raise ValueError(f'Check flange designation at {article}')
        metadata.update(dn=int(row['DN']), pn=int(pressure[1]))
        symbols.update(D=number(row['D']))
        if code == '80052':
            # Separate stub end. D is the insertion OD, D1 is the collar OD.
            # Bolt holes belong to the 80053 ring sold separately.
            ports = ('D',)
            metadata['connection'] = 'STUB'
            symbols.update(D1=number(row['D1']))
        else:
            metadata['holes'] = row['N']
            symbols.update(K=number(row['K']))
            if code == '80053':
                ports = ('Ø',)
                metadata['connection'] = 'LOOSE'
            elif code in ('80055', '80056'):
                # Blind plates have a DN, but no pipe port.
                ports = ()
                metadata['connection'] = 'BLIND'
            else:
                ports = ('D1' if spigot else 'd',)
    else:
        raise ValueError(url)
    if (any(k in row for k in ('s', 's1', 'R', 'Rp')) or
            ('G' in row and metadata.get('connection') != 'UNION')):
        raise ValueError(f'Review pipe wall or threaded port at {article}')
    return dict(family=system[0], variant=system[1], kind=kind, article=article, source=url,
                diameters=[number(row[k]) for k in ports], angle=angle, dimensions=symbols, **metadata)


def parse_table(url, system, offline):
    filename = SNAPSHOTS / url.split('/')[-1]
    if not offline:
        req = urllib.request.Request(url, headers={'User-Agent': 'PlanRuler catalog import (public dimensions)'})
        with urllib.request.urlopen(req, timeout=40) as response:
            filename.write_bytes(response.read())
    elif not filename.exists():
        # Standard elbows may already have been downloaded by import_elbows.py.
        filename = CACHE / (sha256(url.encode()).hexdigest()[:16] + '.html')
    return parse_html(filename.read_text(encoding='utf-8'), url, system)


def parse_html(html, url, system):
    title = re.search(r'<h1\b[^>]*>(.*?)</h1>', html, re.S)
    table = NussbaumTable()
    table.feed(html)
    if not title or not table.rows:
        raise ValueError(f'No heading or product rows at {url}')
    return [parse_row(r, url, system, title[1]) for r in table.rows]


def validate_flange(row):
    dims, ports, connection = row['dimensions'], row['diameters'], row.get('connection')
    if connection == 'STUB':
        if (set(dims) != {'D', 'D1', 'L'} or ports != [dims['D']] or
                dims['D1'] <= dims['D'] or 'holes' in row):
            raise ValueError(f"Check stub end at {row['article']}")
        return
    # Check the complete manufacturer drilling pattern, including PN6 variants.
    dn, pn = row['dn'], row['pn']
    if pn == 6:
        circles = {32: 90, 40: 100, 50: 110, 65: 130, 80: 150, 100: 170}
        holes = '4x Ø14' if dn <= 65 else '4x Ø18'
    elif pn in (10, 16):
        circles = {20: 75, 25: 85, 32: 100, 40: 110, 50: 125, 65: 145, 80: 160, 100: 180}
        holes = '4x Ø14' if dn <= 25 else '4x Ø18' if dn <= 50 else '8x Ø18'
    else:
        raise ValueError(f"Check pressure at {row['article']}")
    if (row['holes'] != holes or dims['K'] != circles[dn] or
            not dims['D'] > dims['K'] > max(ports, default=0)):
        raise ValueError(f"Check drilling at {row['article']}")
    required = {'D', 'K', 'H1'}
    if connection not in ('BLIND', 'LOOSE'):
        required.update(('H', 'L1' if connection == 'SPIGOT' else 'Z'))
    if set(dims) != required or ('Z' in dims and dims['Z'] >= dims['H']):
        raise ValueError(f"Check flange lengths at {row['article']}")


def validate(rows, tables):
    indexed = {r['article']: r for r in rows}
    if len(indexed) != len(rows) or {r['source'] for r in rows} != set(tables):
        raise ValueError('Duplicate article or missing table')
    for r in rows:
        kind, dimensions, ports = r['kind'], r['dimensions'], r['diameters']
        connection = r.get('connection')
        if kind == 'FLANGE':
            validate_flange(r)
        required = {
            'ELBOW': ['Z', 'L', 'L1'] if connection == 'SPIGOT' else ['Z', 'L'],
            'COUPLING': ['Z', 'L', 'S', 'S1'] if connection == 'UNION' else ['Z', 'L'],
            'REDUCER': ['Z', 'L'],
            'TEE': ['Z1', 'Z2', 'Z3', 'L1', 'L2', 'L3'],
            'FLANGE': ['D'],
        }[kind]
        # Do not pair Zn with Ln by index across product families. In particular,
        # the overall L in the 84242 and 85142 tables follows L1 + L2 (rounded).
        # Keep every published symbol and the original order of d1, d2, d3.
        if (tables[r['source']] != (r['family'], r['variant']) or
                len(ports) != {'TEE': 3, 'FLANGE': 0 if connection == 'BLIND' else 1}.get(kind, 2) or
                not all(0 < v < 1000 for v in ports + list(dimensions.values())) or
                not set(required).issubset(dimensions) or
                (kind == 'REDUCER' and ports[0] <= ports[1]) or
                (kind == 'COUPLING' and ports[0] != ports[1]) or
                (kind == 'ELBOW' and (ports[0] != ports[1] or r['angle'] not in (45, 90))) or
                (kind != 'ELBOW' and r['angle'] is not None) or
                (connection == 'UNION' and not re.fullmatch(r'G [\d¼½¾⅜]+', r['thread'])) or
                ('Z' in dimensions and 'L' in dimensions and dimensions['Z'] >= dimensions['L'])):
            raise ValueError(f"Review {r['article']}")
    for table in read('imported-elbows.json')['sources']:
        if not table['url'].startswith(BASE):
            continue
        for old in table['rows']:
            r = indexed[old['article']]
            if (r['source'] != table['url'] or r['angle'] != old['angleDeg'] or
                    r['diameters'] != [old['outsideMm']] * 2 or r['dimensions']['Z'] != old['zMm']):
                raise ValueError(f"Conflicting calculation value at {r['article']}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--offline', action='store_true')
    parser.add_argument('--check', action='store_true')
    args = parser.parse_args()
    tables = sources()
    if args.check:
        rows = read(OUTPUT.name)
    else:
        SNAPSHOTS.mkdir(parents=True, exist_ok=True)
        with ThreadPoolExecutor(3) as pool:
            batches = pool.map(lambda url: parse_table(url, tables[url], args.offline), tables)
            rows = sorted((r for batch in batches for r in batch), key=lambda r: r['article'])
    validate(rows, tables)
    if not args.check:
        body = ',\n'.join('  ' + json.dumps(r, ensure_ascii=False) for r in rows)
        OUTPUT.write_text('[\n' + body + '\n]\n', encoding='utf-8', newline='\n')
    print(f'{len(rows)} Nussbaum articles, {len(tables)} source tables', dict(Counter(r['kind'] for r in rows)))


if __name__ == '__main__':
    main()
