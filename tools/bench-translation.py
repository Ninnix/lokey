#!/usr/bin/env python3
"""Stage public language packs or run matched CPU translation trials on the OnePlus."""
import argparse
import gzip
import hashlib
import json
import os
from pathlib import Path
import random
import re
import shlex
import subprocess
import tarfile
import time

root=Path(__file__).resolve().parents[1]
data=root/'docs/benchmarks/tinytranslate'
revision='7a5531ca12c0712394664dd7dc9f94d888c9a6c5'
languages=dict(en='eng_Latn',it='ita_Latn',fr='fra_Latn',de='deu_Latn',es='spa_Latn',
               zh='zho_Hans',ja='jpn_Jpan',ar='arb_Arab',pt='por_Latn',ko='kor_Hang',
               mt='mlt_Latn',fil='tgl_Latn',yue='yue_Hant')
parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument('action',choices=['prepare','stage','smoke','paired','breadth','auto','beam'])
parser.add_argument('--out',type=Path,required=True)
parser.add_argument('--flores',type=Path)
parser.add_argument('--runtime',type=Path)
parser.add_argument('--serial',default=os.getenv('ANDROID_SERIAL'))
parser.add_argument('--package',default='org.lokey.app.asrcheck')
parser.add_argument('--models',nargs='+',choices=['tiny','lfm','qwen'],default=['tiny','lfm','qwen'])
args=parser.parse_args()
out=args.out
out.mkdir(exist_ok=True,parents=True)
adb=[str(Path(os.getenv('ANDROID_HOME',Path.home()/'Android/Sdk'))/'platform-tools/adb')]
if args.serial: adb+=['-s',args.serial]
package=args.package
if not re.fullmatch(r'[A-Za-z0-9._]+',package): parser.error('Invalid package')
remote='files/translate-bench'

def save(path,obj):
    tmp=path.with_suffix('.tmp')
    tmp.write_text(json.dumps(obj,ensure_ascii=False,indent=2)+'\n')
    tmp.replace(path)

def shell(command,payload=None):
    return subprocess.check_output(adb+['shell','-T',command],input=payload,timeout=420).decode()

def app(command,payload=None):
    return shell('run-as '+package+' sh -c '+shlex.quote(command),payload)

def digest(blob):
    return hashlib.sha256(blob).hexdigest()

def prepare():
    if not args.flores: parser.error('Specify --flores with the original FLORES-200 tar.gz')
    if digest(args.flores.read_bytes())!='b8b0b76783024b85797e5cc75064eb83fc5288b41e9654dabc7be6ae944011f6':
        raise ValueError('Unexpected FLORES archive')
    with tarfile.open(args.flores) as archive:
        rows={c:archive.extractfile(f'./flores200_dataset/devtest/{lang}.devtest').read().decode().splitlines()
              for c,lang in languages.items()}
    messages=json.loads((data/'messages.json').read_text())
    cases=[dict(id=f'msg-{i:02}',src='keyboard',**{'from':a},to=b,source=s,reference=r,guards=g)
           for i,(a,b,s,r,g) in enumerate(messages)]
    # Retain the previous Lokey sampling test's held-out rows. Extend without selecting on model output.
    fixed={'en-it':[66,999,712],'it-en':[123,229,308],'en-fr':[235,760,209],'fr-en':[327,491,333]}
    used={i for ids in fixed.values() for i in ids}
    order=list(range(len(rows['en'])))
    random.Random(20261231).shuffle(order)
    for x,y in [('en',c) for c in languages if c!='en']+[('it','fr')]:
        for a,b in [(x,y),(y,x)]:
            pair=a+'-'+b
            indices=fixed.get(pair,[]).copy()
            need=12 if 'it' in pair and 'en' in pair else 3
            for i in order:
                if len(indices)==need: break
                if i not in used and 45<=len(rows['en'][i])<=140 and max(len(rows[c][i]) for c in (a,b))<=200:
                    indices.append(i);used.add(i)
            for i in indices:
                cases.append(dict(id=f'flores-{i}-{pair}',src='flores',**{'from':a},to=b,
                                  source=rows[a][i],reference=rows[b][i],guards=[]))
    assert len(cases)==120 and len({c['id'] for c in cases})==120
    save(out/'cases.json',cases)
    print(len(cases),'cases')

def stage():
    repo=args.runtime
    if not repo: parser.error('Specify --runtime pointing to the pinned TinyTranslate checkout')
    def git(*cmd):
        return subprocess.check_output(['git','-C',repo,*cmd],text=True).strip()
    if git('rev-parse','HEAD')!=revision: raise ValueError('Unexpected TinyTranslate revision')
    tree={line.split()[3]:line.split()[2] for line in git('ls-tree','-r','HEAD','models').splitlines()}
    catalog=json.loads((repo/'models/models.json').read_text())
    codes=re.findall(r'to Mapping\("(\w+)"',(root/'app/src/main/java/org/lokey/app/LanguageLayouts.kt').read_text())
    coverage={}
    for code in codes:
        row=next(row for row in catalog if code in row['lang'])
        coverage[code]=[row[k] for k in ('file','input_file','output_file')]
        if not all('models/'+f in tree for f in coverage[code]): raise ValueError(code)
    if len(coverage)!=39: raise ValueError('Expected all 39 Lokey languages')
    manifest=dict(revision=revision,coverage=coverage,packs={})
    app('mkdir -p '+remote)
    existing={s.split()[1]:s.split()[0] for s in app('cd '+remote+' && (sha256sum *.ttpack 2>/dev/null || true)').splitlines()}
    for name in sorted({'core.ttpack.gz'}|{name for c in languages for name in coverage[c]}):
        blob=(repo/'models'/name).read_bytes()
        if hashlib.sha1(f'blob {len(blob)}'.encode()+b'\0'+blob).hexdigest()!=tree['models/'+name]:
            raise ValueError(name)
        raw=gzip.decompress(blob)
        dest=name.removesuffix('.gz')
        check=digest(raw)
        if existing.get(dest)!=check:
            app(f'cd {remote} && cat > {dest}.tmp && mv {dest}.tmp {dest}',raw)
            if app(f'cd {remote} && sha256sum {dest}').split()[0]!=check: raise ValueError(dest)
        manifest['packs'][dest]=dict(download=len(blob),bytes=len(raw),sha256=check)
        print(dest,len(raw),flush=True)
    save(out/'packs.json',manifest)

def sensors():
    text=shell('dumpsys thermalservice; dumpsys battery; dumpsys power | grep mWakefulness=')
    def value(pattern):
        return float(re.findall(pattern,text)[-1])
    return dict(status=value(r'Thermal Status: (\d+)'),skin=value(r'mValue=([\d.]+), mType=3, mName=skin'),
                cpu=max(map(float,re.findall(r'mValue=([\d.]+), mType=0, mName=CPU\d',text)[-8:])),
                battery=value(r'temperature: (\d+)')/10,wake=re.search(r'mWakefulness=(\w+)',text)[1])

def run(label,model,cases,beam=4,known=True):
    path=out/(label+'-'+model+'.json')
    plan=dict(model=model,beam=beam,threads=4,known=known,checkLifecycle=label=='smoke',
              cases=[{k:c[k] for k in ['id','source','from','to']} for c in cases])
    payload=json.dumps(plan,ensure_ascii=False).encode()
    signature=digest(payload)
    if path.exists():
        if json.loads(path.read_text())['plan_sha256']!=signature: raise ValueError('Stale '+str(path))
        return
    app(f'cd {remote} && cat > plan.json',payload)
    before=sensors()
    while before['status'] or before['skin']>=34 or before['battery']>=35 or before['cpu']>=50:
        print('Cooling',before,flush=True)
        time.sleep(8)
        before=sensors()
    print(path.stem,len(cases),before,flush=True)
    save(out/'running.json',dict(path=path.name,before=before,plan_sha256=signature))
    result=shell(f'am instrument -w -e mode translatebench {package}.test/org.lokey.app.KeyboardTest')
    if '"passed":true' not in result: raise RuntimeError(result[:2000])
    after=sensors()
    summary=json.loads(result.split('results=',1)[1].splitlines()[0])['translatebench']
    rows=[json.loads(line) for line in app(f'cat {remote}/rows.jsonl').splitlines()]
    if summary['model']!=model or [r['id'] for r in rows]!=[c['id'] for c in cases]: raise ValueError('Mismatched run')
    save(path,dict(plan_sha256=signature,before=before,after=after,summary=summary,rows=rows))
    print('  ',round(sum(r['ms'] for r in rows)),'ms',summary['peak_kib'],'KiB',flush=True)

def bench():
    cases=json.loads((out/'cases.json').read_text())
    def bilingual(c): return {c['from'],c['to']}=={'en','it'}
    paired=[c for c in cases if bilingual(c)]
    if args.action=='smoke':
        for model in args.models: run('smoke',model,paired[:4])
    if args.action=='paired':
        for i in range(3):
            for src in ['en','it']:
                group=[c for c in paired if c['from']==src]
                group=group[i:]+group[:i]
                for model in args.models[i:]+args.models[:i]: run(f'paired-{i}-{src}',model,group)
    if args.action=='breadth':
        rest=[c for c in cases if not bilingual(c)]
        for i in range(0,len(rest),12):
            offset=(i//12)%len(args.models)
            for model in args.models[offset:]+args.models[:offset]: run(f'breadth-{i//12}',model,rest[i:i+12])
    if args.action=='auto':
        for model in args.models:
            if model=='tiny': continue
            for src in ['en','it']: run('auto-'+src,model,[c for c in paired if c['from']==src],known=False)
    if args.action=='beam':
        for beam in [1,2]:
            for src in ['en','it']: run(f'beam-{beam}-{src}','tiny',[c for c in paired if c['from']==src],beam)

if args.action=='prepare': prepare()
elif args.action=='stage': stage()
else: bench()
