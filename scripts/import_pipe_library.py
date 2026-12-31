"""Import physical pipe dimensions from public manufacturer catalog pages.

No prices, images or descriptions are copied. Source URLs, article numbers and
retrieval dates accompany the dimensions. Run from the repository root:
    python scripts/import_pipe_library.py
    python scripts/import_pipe_library.py --offline
The offline command reuses the exact HTML snapshots in artifacts/catalog/raw.
"""
import argparse
from concurrent.futures import ThreadPoolExecutor
from datetime import date
import hashlib
from html.parser import HTMLParser
import json
from pathlib import Path
import re
import urllib.request
import sys
from html import unescape

ROOT = Path(__file__).resolve().parents[1]
CACHE = ROOT / 'artifacts/catalog/raw'
MANIFEST = ROOT / 'docs/catalog/pipe-sources.json'
OUTPUT = ROOT / 'core/model/src/main/kotlin/com/planruler/model/ImportedPipeSizes.kt'
sys.path.insert(0, str(ROOT / 'artifacts/catalog/vendor'))


class NussbaumTable(HTMLParser):
    def __init__(self):
        super().__init__()
        self.rows, self.row, self.field, self.parts = [], None, None, []

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag == 'tr':
            self.row = {}
        if tag == 'td' and self.row is not None:
            self.field = attrs.get('data-title')
            self.parts = []

    def handle_data(self, data):
        if self.field:
            self.parts.append(data)

    def handle_endtag(self, tag):
        if tag == 'td' and self.row is not None and self.field:
            self.row[self.field] = ' '.join(''.join(self.parts).split())
            self.field = None
        if tag == 'tr' and self.row is not None:
            if 'Art.-Nr.' in self.row:
                self.rows.append(self.row)
            self.row = None


def number(value):
    value = str(value).strip().replace(',', '.')
    if not re.fullmatch(r'\d+(?:\.\d+)?', value):
        raise ValueError(f'Expected a single numeric dimension, got {value!r}')
    return float(value)


def geberit_rows(html):
    # Public server-rendered page data; no authenticated product API is used.
    chunks = []
    for match in re.finditer(r'self\.__next_f\.push\((.*?)\)</script>', html):
        payload = json.loads(match[1])
        chunks.extend(x for x in payload if isinstance(x, str))
    flight = ''.join(chunks)
    match = re.search(r'"articles":(\[)', flight)
    if match is None:
        raise ValueError('No public article table in Geberit page')
    articles, _ = json.JSONDecoder().raw_decode(flight[match.start(1):])
    rows = []
    for article in articles:
        if article.get('archived'):
            continue
        attrs = {a['tableHeader']: a for a in article['technicalAttributes']}
        def value(key):
            a = attrs[key]
            if key in ('d, ø', 's', 'di, ø') and a['unitOfMeasure'] != 'mm':
                raise ValueError(f'Unexpected dimension unit for {key}')
            return number(a['values'][0]['value'])
        d, e = value('d, ø'), value('s')
        if 'di, ø' in attrs and abs(value('di, ø') - (d - 2 * e)) > .11:
            raise ValueError(f'Inconsistent bore for {article["id"]}')
        rows.append(dict(outside=d, wall=e, dn=int(value('DN')) if 'DN' in attrs else None, article=article['id']))
    return rows


def read_source(source, offline):
    key = hashlib.sha256(source['url'].encode()).hexdigest()[:16]
    pdf = source['parser'] == 'wieland-pdf'
    path = CACHE / f'{key}{".pdf" if pdf else ".html"}'
    if not offline or not path.exists():
        if offline:
            raise FileNotFoundError(path)
        request = urllib.request.Request(source['url'], headers={'User-Agent': 'PlanRuler catalog import (public dimensions)'})
        with urllib.request.urlopen(request, timeout=45) as response:
            data = response.read()
        path.write_bytes(data)
    data = path.read_bytes()
    html = '' if pdf else data.decode('utf-8')
    if source['parser'] == 'geberit':
        rows = geberit_rows(html)
    elif source['parser'] == 'nussbaum':
        table = NussbaumTable()
        table.feed(html)
        rows = [dict(outside=number(r['D']), wall=number(r['s']), dn=None, article=r['Art.-Nr.'])
                for r in table.rows if 'D' in r and 's' in r]
    elif source['parser'] == 'wieland-pdf':
        from pypdf import PdfReader
        text = PdfReader(path).pages[4].extract_text()
        # Page 5 visually checked: lower table is bare SANCO tube in straight lengths.
        text = text.split('SANCO-Rohr in Stangen', 1)[1]
        matches = re.findall(r'^\s*(\d+(?:,\d+)?)\s*x\s*(\d+,\d+)\s+(\d{9})\b', text, re.M)
        # PDF reading order includes the upper coil table after this heading. Straight
        # lengths on this checked edition have article prefixes 4318 / 433 (page 5).
        matches = [row for row in matches if row[2].startswith(('4318', '433'))]
        rows = [dict(outside=number(d), wall=number(e), dn=None, article=article) for d,e,article in matches]
        if len(rows) != 17:
            raise ValueError(f'SANCO table layout changed: {len(rows)} rows')
    elif source['parser'] == 'hakagerodur':
        rows = []
        for tr in re.findall(r'<tr\b[^>]*>(.*?)</tr>', html, re.S):
            text = unescape(re.sub('<[^>]+>', ' ', tr))
            match = re.search(r'(\d+)\s*x\s*([\d.]+)\s*mm.*?SDR\s*(\d+)', text, re.S)
            if match:
                rows.append(dict(outside=number(match[1]), wall=number(match[2]), sdr=int(match[3]), dn=None, article=None))
    else:
        raise ValueError(f'Unknown parser {source["parser"]}')
    if not rows:
        raise ValueError(f'No pipe dimensions found: {source["url"]}')
    if source.get('maxOutside'):
        rows = [r for r in rows if r['outside'] <= source['maxOutside']]
    # Different delivery lengths can share a dimension; retain every article in evidence,
    # show one dimension in the picker. Never derive wall thickness by rounding OD/SDR.
    unique = {}
    for row in rows:
        if not 0 < 2 * row['wall'] < row['outside']:
            raise ValueError(f'Invalid physical dimensions: {row}')
        unique.setdefault((row['outside'], row['wall']), row)
    return source, sorted(unique.values(), key=lambda r: (r['outside'], r['wall'])), rows, hashlib.sha256(data).hexdigest()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--offline', action='store_true')
    args = parser.parse_args()
    CACHE.mkdir(parents=True, exist_ok=True)
    sources = json.loads(MANIFEST.read_text(encoding='utf-8'))
    with ThreadPoolExecutor(max_workers=4) as pool:
        results = list(pool.map(lambda s: read_source(s, args.offline), sources))
    lines = ['package com.planruler.model', '', '// Generated by scripts/import_pipe_library.py. Do not edit dimensions by hand.',
             'internal val importedPipeSizes: List<PipeCatalogSize> = listOf(']
    evidence = []
    for source, rows, all_rows, sha in results:
        for row in rows:
            values = [source['family'], source['variant'], row['article'], source['url']]
            q = [json.dumps(v, ensure_ascii=False) for v in values]
            dn = str(row['dn']) if row['dn'] is not None else 'null'
            sdr = str(row['sdr']) if row.get('sdr') else 'null'
            lines.append(f'    PipeCatalogSize({q[0]}, {q[1]}, PipeLibrarySize({row["outside"]}, {row["wall"]}, {sdr}), {dn}, {q[2]}, {q[3]}),')
        evidence.append(dict(**source, retrieved=str(date.today()), sha256=sha, rows=all_rows))
        print(source['family'], source['variant'], len(rows), 'dimensions')
    lines.append(')')
    OUTPUT.write_text('\n'.join(lines) + '\n', encoding='utf-8')
    (ROOT / 'docs/catalog/imported-pipes.json').write_text(json.dumps(evidence, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')


if __name__ == '__main__':
    main()
