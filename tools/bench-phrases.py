#!/usr/bin/env python3
"""Measure typed text alone. Only the test APK supplies input, never a live editor."""
import argparse
import gzip
import json
import os
from pathlib import Path
from statistics import median
import subprocess

root=Path(__file__).resolve().parents[1]
fixture=root/'app/src/androidTest/assets/phrase-replies.txt'
replies=[line.split('|') for line in fixture.read_text().splitlines()]
models=['gemma','qwen']

def collect(serial):
    adb=Path(os.environ.get('ANDROID_HOME',Path.home()/'Android/Sdk'))/'platform-tools/adb'
    runner='org.lokey.app.fasttyping.screencheck.test/org.lokey.app.KeyboardTest'
    data={name:[] for name in models}
    for i,part in enumerate([0,2,1,3]):
        for name in models[::1 if i%2==0 else -1]:
            mode=f'phrasebench-{name}-{part}'
            print(mode,flush=True)
            out=subprocess.check_output([adb,'-s',serial,'shell','am','instrument','-w','-e','mode',mode,runner],
                                        text=True,timeout=300)
            result=json.loads(out.split('INSTRUMENTATION_RESULT: results=')[1].splitlines()[0])
            assert result['passed'] and 'INSTRUMENTATION_CODE: -1' in out, out[:500]
            data[name].extend(result[mode]['rows'])
    return data

# Charge one tap for an exact match, otherwise type the word and its space.
# A phrase occupies slot three. Skip boundaries already covered by an accepted phrase.
def replay(rows,minimum=1,score=-100,limit=3,deadline=float('inf'),protect=False):
    offers=hits=partial=lost=base=taps=0
    costs=[];ready=[]
    for index,n,words,text,scores,first,full,extra in rows:
        if n==1:
            targets=replies[index][2].split()
            next_word=1
        target=targets[n]
        singles=words if first<=deadline else []
        base+=1 if target in singles else len(target)+1
        phrase=[]
        if extra is not None and n>=minimum and scores[0]>=score and (not protect or len(words)<3):
            costs.append(extra)
            if text and full+extra<=deadline:
                phrase=text.split()[:limit]
                ready.append(full+extra)
                offers+=1
                lost+=target in singles[2:]
                if phrase==targets[n:n+len(phrase)]: hits+=1
                elif phrase[0]==target: partial+=1
        if n<next_word: continue
        if phrase and phrase==targets[n:n+len(phrase)]:
            taps+=1
            next_word=n+len(phrase)
        else:
            visible=singles[:2] if phrase else singles
            taps+=1 if target in visible else len(target)+1
    return dict(cases=len(rows),calls=len(costs),offers=offers,hits=hits,partial=partial,wrong=offers-hits-partial,
                lost=lost,base=base,saved=base-taps,extra_ms=round(sum(costs)/len(rows),2),
                ready_ms=round(median(ready)) if ready else 0)

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--serial',help='Collect a new run on an isolated test installation')
    parser.add_argument('--data',type=Path,default=root/'docs/benchmarks/phrase-replies.json.gz')
    parser.add_argument('--split',choices=['all','trial','holdout'],default='all')
    parser.add_argument('--group',help='Filter by language or message category')
    parser.add_argument('--deadline',type=float,default=float('inf'),help='Milliseconds from a space to the next key')
    args=parser.parse_args()
    if args.serial:
        data=collect(args.serial)
        args.data.write_bytes(gzip.compress(json.dumps(data,ensure_ascii=False,separators=(',',':')).encode(),mtime=0))
    data=json.loads(gzip.decompress(args.data.read_bytes()))
    expected=[(i,n) for i,(_,_,reply) in enumerate(replies) for n in range(1,len(reply.split()))]
    def include(i):
        split='trial' if i//3%2==0 else 'holdout'
        return args.split in ('all',split) and (not args.group or args.group in replies[i][:2])
    for name in models:
        rows=sorted(data[name])
        assert [(r[0],r[1]) for r in rows]==expected
        rows=[r for r in rows if include(r[0])]
        assert rows, 'No matching messages'
        for limit in [3,2]:
            print(name,'max words',limit)
            for minimum,score in [(1,-100),(2,-100),(3,-100),(4,-100),(6,-100),
                                  (1,-2),(1,-1.5),(1,-1),(1,-.7),(1,-.5),(4,-.5),(4,-1.5)]:
                result=replay(rows,minimum,score,limit,args.deadline)
                if minimum==1 and score==-100: print('min score',*result)
                print(minimum,score,*result.values())
            print('4 protect',*replay(rows,4,-.5,limit,args.deadline,True).values())

if __name__=='__main__': main()
