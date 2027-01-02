#!/usr/bin/env python3
"""Score the matched translation runs from bench-translation.py."""
import argparse
from collections import Counter
import gzip
import hashlib
import json
from math import ceil
from pathlib import Path
import random
import re
from statistics import mean,median
import unicodedata

def chrf(hyp,ref):
    # Mean sentence chrF2 with effective orders. Empty results get zero.
    h,r=[''.join(unicodedata.normalize('NFC',s).split()) for s in (hyp,ref)]
    p=[];q=[]
    for n in range(1,min(6,len(h),len(r))+1):
        left,right=[Counter(s[i:i+n] for i in range(len(s)-n+1)) for s in (h,r)]
        hits=sum((left&right).values())
        p.append(hits/left.total())
        q.append(hits/right.total())
    if not sum(p): return 0
    return 500*mean(p)*mean(q)/(4*mean(p)+mean(q))

def guards(case,hyp):
    low=hyp.casefold().replace('’',"'")
    failures=[]
    for token in case['guards']:
        if token=='!neg':
            pattern=r"\b(non|no|mai|anziché|invece)\b" if case['to']=='it' else r"\b(not|no|never|cannot)\b|n't\b"
            if not re.search(pattern,low): failures.append('negation')
        elif token.casefold() not in low: failures.append(token)
    return failures

def interval(a,b):
    # Resample distinct prompts, keeping translations of each prompt together.
    assert a.keys()==b.keys()
    diffs=[a[k]-b[k] for k in sorted(a)]
    rng=random.Random(20261231)
    draws=sorted(mean(rng.choices(diffs,k=len(diffs))) for _ in range(3000))
    return [round(x,2) for x in (mean(diffs),draws[75],draws[2924])]

def times(values):
    return [round(median(values),1),round(sorted(values)[ceil(len(values)*.95)-1],1)]

def summary(cases,runs):
    results={}
    scores={}
    for model in ('tiny','lfm','qwen'):
        if f'paired-0-en-{model}' not in runs: continue
        paired=[runs[f'paired-{i}-{s}-{model}'] for i in range(3) for s in ('en','it')]
        breadth=[runs[f'breadth-{i}-{model}'] for i in range(6)]
        rows=[r for batch in paired[:2]+breadth for r in batch['rows']]
        assert len(rows)==len(cases) and set(r['id'] for r in rows)==set(cases)
        quality={r['id']:r['chrf'] for r in rows}
        for i,batch in enumerate(paired):
            a,b=('en','it') if i%2==0 else ('it','en')
            expected={k for k,c in cases.items() if (c['from'],c['to'])==(a,b)}
            if {r['id'] for r in batch['rows']}!=expected: raise ValueError(f'Mismatched {a}-{b} repetition')
        scores[model]=quality
        def stats(ids):
            return round(mean(quality[i] for i in ids),2)
        def pair(c):
            return c['from']+'-'+c['to']
        by_pair={k:stats(i for i,c in cases.items() if pair(c)==k) for k in sorted(set(map(pair,cases.values())))}
        cold=[b['rows'][0] for b in paired]
        warm=[r for batch in paired for r in batch['rows'][1:]]
        mem=[b['summary'] for b in paired]
        failures={r['id']:r['failures'] for r in rows if r['failures']}
        output={r['id']:r['text'] for r in rows}
        results[model]=dict(all=stats(cases),by_pair=by_pair,
            keyboard=stats(i for i,c in cases.items() if c['src']=='keyboard'),
            bilingual=stats(i for i,c in cases.items() if pair(c) in ('it-en','en-it')),
            bilingual_flores=stats(i for i,c in cases.items() if c['src']=='flores' and pair(c) in ('it-en','en-it')),
            other=stats(i for i,c in cases.items() if pair(c) not in ('it-en','en-it')),
            failures=failures,empty=sum(not r['text'] for r in rows),
            copied=[i for i in cases if cases[i]['source']==output[i]],
            warm_ms=times([r['ms'] for r in warm]),first_visible_ms=times([r['first_ms'] for r in warm]),
            warm_messages_ms=times([r['ms'] for r in warm if cases[r['id']]['src']=='keyboard']),
            cold_ms=times([r['load_ms']+r['ms'] for r in cold]),load_ms=times([r['load_ms'] for r in cold]),
            pss_mib={k:round(median(b[k+'_kib'] for b in mem)/1024,1) for k in ['baseline','peak','retained','released']},
            repeated_differences=sum(r['text']!=output[r['id']] for b in paired[2:] for r in b['rows']))
    for name in ['auto-lfm','auto-qwen','beam-1','beam-2']:
        model=name.split('-')[1] if name.startswith('auto') else 'tiny'
        group='auto' if model!='tiny' else name
        keys=[f'{group}-{src}-{model}' for src in ('en','it')]
        if not all(k in runs for k in keys): continue
        batches=[runs[k] for k in keys]
        rows=[r for b in batches for r in b['rows']]
        assert len(rows)==48 and {r['id'] for r in rows}=={i for i,c in cases.items() if {c['from'],c['to']}=={'en','it'}}
        results[name]=dict(bilingual=round(mean(r['chrf'] for r in rows),2),
            failures={r['id']:r['failures'] for r in rows if r['failures']},
            warm_ms=times([r['ms'] for b in batches for r in b['rows'][1:]]))
    results['intervals']={k:interval(scores['tiny'],scores[k]) for k in ('lfm','qwen') if k in scores}
    failed={r['id'] for key,b in runs.items() if key.startswith(('paired-0-','breadth-')) for r in b['rows'] if not r['text']}
    results['complete_cases']={m:round(mean(s for i,s in q.items() if i not in failed),2) for m,q in scores.items()}
    return results

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('directory',type=Path)
    parser.add_argument('--archive',type=Path)
    args=parser.parse_args()
    base=args.directory
    cases={c['id']:c for c in json.loads((base/'cases.json').read_text())}
    if args.archive and args.archive.exists():
        with gzip.open(args.archive,'rt') as f: runs=json.load(f)
    else:
        runs={p.stem:json.loads(p.read_text()) for p in sorted(base.glob('*.json'))
              if p.stem.startswith(('paired-','breadth-','auto-','beam-','smoke-'))}
    for key,run in runs.items():
        ids=[r['id'] for r in run['rows']]
        model=key.split('-')[-1]
        if run['summary']['model']!=model or len(set(ids))!=len(ids) or len(ids)!=run['summary']['cases']:
            raise ValueError('Mismatched batch '+key)
        plan=dict(model=model,beam=int(key.split('-')[1]) if key.startswith('beam-') else 4,
                  threads=4,known=not key.startswith('auto-'),checkLifecycle=key.startswith('smoke-'),
                  cases=[{k:cases[i][k] for k in ['id','source','from','to']} for i in ids])
        signature=hashlib.sha256(json.dumps(plan,ensure_ascii=False).encode()).hexdigest()
        if signature!=run['plan_sha256']: raise ValueError('Mismatched inputs '+key)
        for r in run['rows']:
            case=cases[r['id']]
            r['chrf']=round(chrf(r['text'],case['reference']),6)
            r['failures']=guards(case,r['text'])
    result=summary(cases,runs)
    if args.archive and not args.archive.exists():
        args.archive.write_bytes(gzip.compress(json.dumps(runs,ensure_ascii=False).encode(),mtime=0))
    print(json.dumps(result,ensure_ascii=False,indent=2))

if __name__=='__main__': main()
