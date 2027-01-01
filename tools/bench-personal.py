#!/usr/bin/env python3
"""Replay the same three neural choices with and without synthetic word counts."""
import argparse
from collections import Counter
import gzip
import json
from math import isfinite,log
from pathlib import Path
from statistics import median

root=Path(__file__).resolve().parents[1]
profiles={language:Counter() for language in ('English','Italian','Spanish')}
for line in (root/'app/src/androidTest/assets/phrase-replies.txt').read_text().splitlines():
    language,_,reply=line.split('|')
    profiles[language].update(word for word in reply.lower().split() if len(word)>=2)

# Fixed interests, with competing words sharing the same initial letters.
topics=(root/'app/src/androidTest/assets/personal-words.txt').read_text().splitlines()

def interests(language,profile):
    counts=profiles[language].copy()
    for line in topics:
        lang,count,words=line.split('|')
        if lang!=language or profile=='general' or (profile=='competing' and count!='4'): continue
        counts.update({w:int(count) if profile=='regular' else 24 for w in words.split()})
    return counts

def replay(rows,counts,cap):
    hits=top3=won=lost=moved=0
    ready=[]
    for topic,group,noise,step,language,target,typed,words,scores,first,full in rows:
        assert 0<first<=full and len(words)==len(scores)<=3 and all(map(isfinite,scores))
        ready.append(first/1000)
        if not words: continue
        words=[w.lower() for w in words]
        top3+=target in words
        limit=(1 if len(typed)==1 else .25) if cap=='split' else cap
        def score(i):
            n=counts[language][words[i]]
            if n<3 or not words[0][0].isalpha(): return scores[i]
            return scores[i]+limit*min(1,log(n)/log(8))
        pick=max(range(len(words)),key=score)
        hits+=words[pick]==target
        moved+=pick!=0
        won+=pick!=0 and words[pick]==target
        lost+=pick!=0 and words[0]==target
    return len(rows),hits,top3,won,lost,moved,round(median(ready),1)

def pipeline(data):
    rows=data['rows']
    assert data['profile_unchanged'] and len(rows)==40
    assert {(r[0],r[1]) for r in rows}=={(t,g) for t in range(10) for g in range(4)}
    print(data['model'],data['device'],'reorder p50/p95 ns',*data['reorder_ns'])
    print('mode cases top1 top3 ready_ms cached same_first cached_ms')
    for mode,name in enumerate(['model','learning','screen','both']):
        values=[r[-1][mode] for r in rows]
        cached=[r[2] for r in values if r[2]>=0]
        print(name,len(values),sum(r[0]==1 for r in values),sum(r[0]>0 for r in values),
              round(median(r[1] for r in values)/1000,1),len(cached),sum(r[2]>=0 and r[3] for r in values),
              round(median(cached)/1000,3) if cached else '-')

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('data',type=Path)
    parser.add_argument('--split',choices=['trial','holdout','all'],default='all')
    parser.add_argument('--profile',choices=['general','regular','competing'],default='regular')
    parser.add_argument('--group',choices=['English','Italian','Spanish','bilingual','boundary','typed'])
    args=parser.parse_args()
    if args.data.suffix=='.json':
        return pipeline(json.loads(args.data.read_text()))
    counts={language:interests(language,args.profile) for language in profiles}
    print('model history cap cases top1 top3 won lost moved first_ms')
    for model,rows in json.loads(gzip.decompress(args.data.read_bytes())).items():
        keys={tuple(row[:4]) for row in rows}
        assert len(keys)==len(rows)
        assert keys=={(t,g,n,s) for t in range(10) for g in range(4) for n in range(-1,3) for s in range(4)}
        if args.split!='all':
            rows=[row for row in rows if row[0]%2==int(args.split=='holdout')]
        if args.group:
            rows=[r for r in rows if args.group in [['English','Italian','bilingual','Spanish'][r[1]],'typed' if r[6] else 'boundary']]
        for name,noises in [('none',[-1]),('screen',[0,1,2]),('helpful',[0]),('unrelated',[1]),('misleading',[2])]:
            cell=[r for r in rows if r[2] in noises]
            for cap in [0,.25,.5,1,1.5,2,3,'split']:
                print(model,name,cap,*replay(cell,counts,cap))

if __name__=='__main__': main()
