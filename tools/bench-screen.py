#!/usr/bin/env python3
"""Replay synthetic Screen Context checks in the isolated test profile."""
import argparse
import gzip
import json
import math
import os
from pathlib import Path
from statistics import median
import subprocess

parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument('action',choices=['live','matrix','summary','personal','order'])
parser.add_argument('--backend',choices=['cpu','htp'],default='cpu')
parser.add_argument('--serial',help='Android device for live or matrix')
parser.add_argument('--output',type=Path,default=Path('artifacts/screen-context'))
args=parser.parse_args()
out=args.output
out.mkdir(parents=True,exist_ok=True)
package='org.lokey.app.fasttyping.screencheck'
runner=package+'.test/org.lokey.app.KeyboardTest'
budgets=[0,32,16,48,64,128]
pairs=['qwen-htp','lfm-cpu','lfm-htp','qwen-cpu']

def shell(*command):
    if not args.serial: parser.error('Supply --serial to run device checks')
    adb=Path(os.environ.get('ANDROID_HOME',Path.home()/'Android/Sdk'))/'platform-tools/adb'
    return subprocess.check_output([adb,'-s',args.serial,'shell',*command],text=True,timeout=1200).strip()

def instrument(mode):
    print(mode,flush=True)
    text=shell('am','instrument','-w','-e','mode',mode,runner)
    results=[s.split('results=',1)[1] for s in text.splitlines() if s.startswith('INSTRUMENTATION_RESULT: results=')]
    if not results or 'INSTRUMENTATION_CODE: -1' not in text: raise RuntimeError(text[:1200])
    data=json.loads(results[-1])
    assert data['passed']
    return data[mode]

def live():
    ime=package+'/org.lokey.app.LokeyService'
    original=shell('settings','get','secure','default_input_method')
    assert original and original!='null' and original!=ime
    enabled=ime in shell('ime','list','-s').splitlines()
    instrument('fasttypingprofile')
    try:
        if not enabled: shell('ime','enable',ime)
        shell('ime','set',ime)
        for model in ['lfm','qwen']:
            row=instrument('screenlive-'+model)
            (out/f'live-{model}.json').write_text(json.dumps(row)+'\n')
    finally:
        shell('ime','set',original)
        if not enabled: shell('ime','disable',ime)
        assert shell('settings','get','secure','default_input_method')==original

def matrix():
    # Keep one file per cell so an interrupted run can resume on the same APK.
    modes=['screenletter']
    for group in ['enit','es']:
        for i,b in enumerate(budgets):
            modes.extend(f'screenmatrix-{pair}-{b}-{group}' for pair in pairs[i%4:]+pairs[:i%4])
    raw={}
    for mode in modes:
        path=out/(mode+'.json')
        if not path.exists(): path.write_text(json.dumps(instrument(mode))+'\n')
        raw[mode]=json.loads(path.read_text())
    (out/'raw.json.gz').write_bytes(gzip.compress(json.dumps(raw,separators=(',',':')).encode(),mtime=0))

def summary():
    raw=json.loads(gzip.decompress((out/'raw.json.gz').read_bytes()))
    result={'first_letter_ms':{},'matrix':[]}
    for model,rows in raw['screenletter'].items():
        assert len(rows)==12
        result['first_letter_ms'][model]={state:[round(median(r[state][i] for r in rows),2) for i in (0,1)] for state in ['cold','warm']}
    for pair in sorted(pairs):
        model,backend=pair.split('-')
        for budget in sorted(budgets):
            device='CPU' if backend=='cpu' else 'HTP0'
            rows=[]
            empty=0
            for group in ['enit','es']:
                cell=raw[f'screenmatrix-{pair}-{budget}-{group}']
                assert cell['model']==model and cell['budget']==budget and cell['device']==device
                rows.extend(cell['rows'])
                empty+=cell.get('empty',0)
            histories=range(3 if budget else 1)
            keys={(t,g,n) for t,g,n,*_ in rows}
            assert len(keys)==len(rows)
            assert keys=={(t,g,n) for t in range(10) for g in range(4) for n in histories}
            assert all(len(r[-1])==6 for r in rows)
            steps=[s for r in rows for s in r[-1]]
            assert all(0<=pos<=3 and 0<early<=full for pos,early,full,_ in steps)
            first=sorted(s[1] for s in steps)
            hits=[[0 for _ in histories] for _ in range(4)]
            for _,group,history,_,_,trials in rows:
                hits[group][history]+=sum(s[0]>0 for s in trials)
            result['matrix'].append(dict(model=model,device=device,budget=budget,cases=len(steps),
                top1=sum(s[0]==1 for s in steps),top3=sum(s[0]>0 for s in steps),empty=empty,
                by_language=list(map(sum,hits)),by_context=list(map(sum,zip(*hits))) if budget else [],
                by_language_context=hits,
                prefill_ms=round(median(r[3] for r in rows),2),early=sum(s[3] for s in steps),
                first_ms=round(median(first),2),p95_ms=first[math.ceil(.95*len(first))-1],
                full_ms=round(median(s[2] for s in steps),2),pss_mib=median(r[4] for r in rows)))
    (out/'matrix.json').write_text(json.dumps(result,indent=2)+'\n')

def personal():
    raw={}
    for i in range(4):
        for model in (['lfm','qwen'] if i%2==0 else ['qwen','lfm']):
            mode=f'screenpersonal-{model}-{args.backend}-{i}'
            path=out/(mode+'.json')
            if not path.exists(): path.write_text(json.dumps(instrument(mode))+'\n')
            cell=json.loads(path.read_text())
            assert cell['device']==('CPU' if args.backend=='cpu' else 'HTP0')
            raw.setdefault(model,[]).extend(cell['rows'])
    data=json.dumps(raw,separators=(',',':'),ensure_ascii=False).encode()
    (out/f'personal-{args.backend}.json.gz').write_bytes(gzip.compress(data,mtime=0))

if args.action=='live': live()
elif args.action=='personal': personal()
elif args.action=='order':
    for model in ['lfm','qwen']:
        cell=instrument('screenorder-'+model)
        assert cell['model']==model and cell['profile_unchanged'] and len(cell['rows'])==40
        (out/f'order-{model}-{cell["device"]}.json').write_text(json.dumps(cell,separators=(',',':'))+'\n')
else:
    if args.action=='matrix': matrix()
    summary()
