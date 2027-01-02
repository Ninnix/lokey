#!/usr/bin/env python3
"""Regenerate the pack manifest from the pinned TinyTranslate checkout with models present."""
import gzip
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys

root=Path(__file__).resolve().parents[1]
repo=Path(sys.argv[1]) if len(sys.argv)>1 else root.parent/'tinytranslate'
revision=json.loads((root/'runtimes.json').read_text())['tinytranslate']['revision']
weights=Path(sys.argv[2]) if len(sys.argv)>2 else repo/'models'
tree=subprocess.check_output(['git','-C',repo,'ls-tree','-r',revision,'models'],text=True)
objects={line.split()[3]:line.split()[2] for line in tree.splitlines()}

def read(name):
    path='models/'+name
    data=(weights/name).read_bytes()
    if hashlib.sha1(f'blob {len(data)}'.encode()+b'\0'+data).hexdigest()!=objects[path]:
        raise ValueError('File differs from pinned revision: '+name)
    return data

catalog=json.loads(read('models.json'))
layouts=(root/'app/src/main/java/org/lokey/app/LanguageLayouts.kt').read_text()
codes=re.findall(r'to Mapping\("(\w+)"',layouts)
names=['core']
for code in codes:
    lang=next(row for row in catalog if code in row['lang'])
    name='tl' if code=='fil' else code
    for kind,suffix in [('file',''),('input_file','_in'),('output_file','_out')]:
        assert lang[kind]==name+suffix+'.ttpack.gz'
        names.append(name+suffix)
assert len(set(names))==1+3*len(codes)
lines=[]
for name in names:
    data=read(name+'.ttpack.gz')
    raw=gzip.decompress(data)
    if not raw.startswith(b'TTPACK03'): raise ValueError(name)
    lines.append(f'{name} {len(data)} {len(raw)} {hashlib.sha256(data).hexdigest()}')
(root/'app/src/main/assets/tinytranslate.txt').write_text('\n'.join(lines)+'\n')
