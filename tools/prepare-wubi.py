#!/usr/bin/env python3
"""Rebuild the bundled Wubi tables from their pinned upstream sources."""
import hashlib
import json
import re
import tarfile
from collections import Counter
from pathlib import Path
from urllib.request import urlopen

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'app/src/main/assets'
CACHE = ROOT / '.local/wubi'
SOURCES = json.loads((ASSETS / 'wubi-sources.json').read_text())


def source(name):
    spec = SOURCES[name]
    path = CACHE / name
    if path.exists():
        contents = path.read_bytes()
    else:
        with urlopen(spec['url']) as response:
            contents = response.read()
    if hashlib.sha256(contents).hexdigest() != spec['sha256']:
        raise ValueError(f'Checksum mismatch for {name}')
    if not path.exists():
        path.write_bytes(contents)
    return path


def write(name, rows):
    entries = {}
    for code, text, weight in rows:
        if re.fullmatch('[a-y]{1,4}', code):
            key = code, text
            entries[key] = max(entries.get(key, 1), weight)
    with (ASSETS / f'{name}.tsv').open('w', encoding='utf-8') as out:
        for (code, text), weight in sorted(entries.items(), key=lambda row: row[0][0]):
            out.write(f'{code}\t{text}\t{weight}\n')
    print(f'{name}: {len(entries)} entries')


def wubi86():
    table = source('wubi86_jidian.dict.yaml').read_text(encoding='utf-8').split('...\n', 1)[1]
    for row in table.splitlines():
        if not row or row.startswith('#'):
            continue
        text, code, *weight = row.split('\t')
        yield code, text, int(weight[0]) if weight else 1


def wubi98():
    with tarfile.open(source('fcitx5-98wb.tar.xz')) as archive:
        table = archive.extractfile('fcitx5-98wb/txt/wubi98.txt').read().decode('utf-8')
    ranks = Counter()
    for row in table.split('[Data]\n', 1)[1].splitlines():
        code, text = row.split(' ', 1)
        yield code, text, 1000 - ranks[code]
        ranks[code] += 1


CACHE.mkdir(parents=True, exist_ok=True)
write('wubi86', wubi86())
write('wubi98', wubi98())
for name, upstream, license_file in [
    ('wubi86', 'KyleBing/rime-wubi86-jidian', 'jidian-LICENSE'),
    ('wubi98', 'yanhuacuo/fcitx5-wubi98', 'fcitx5-wubi98-LICENSE.md'),
]:
    notice = f'https://github.com/{upstream}\nConverted to TSV by tools/prepare-wubi.py.\n\n'
    notice += source(license_file).read_text(encoding='utf-8')
    (ASSETS / 'licenses' / f'{name}.txt').write_text(notice, encoding='utf-8')
