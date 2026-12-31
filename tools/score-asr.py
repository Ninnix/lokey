#!/usr/bin/env python3
"""Score transcripts and timing from bench-asr.py without contacting the device."""
import argparse
import gzip
import json
import math
import re
import runpy
import statistics
import unicodedata as ud
from collections import Counter, defaultdict
from pathlib import Path

root=Path(__file__).resolve().parents[1]
edits=runpy.run_path(str(root/'tools/bench-language-quality.py'))['edits']
codes=json.loads((root/'data/supported-languages.json').read_text())
char_languages={'ja','zh','yue','th'}


def words(text,lang):
    text=ud.normalize('NFKC',text).casefold().replace('’',"'")
    if lang=='ar':
        text=''.join(c for c in text if ud.category(c)[0]!='M' and c!='ـ')
    return ''.join(c if c=="'" or ud.category(c)[0] in 'LMN' else ' ' for c in text).split()


def marks(text):
    return Counter((len(words(text[:m.start()],'')),m.group()) for m in re.finditer(r'[.,?!:;]',text))


def percent(errors,count):
    return round(100*errors/count,3) if count else None


def timing(values):
    values=sorted(values)
    if not values: return None
    return dict(n=len(values),median=round(statistics.median(values),4),p95=round(values[math.ceil(.95*len(values))-1],4))


def score(trials,refs,model):
    we=wc=ce=cc=hits=gold=found=correct=lid=noise=false=0
    ms=[];rtf=[]
    for trial in trials:
        ref=refs[trial['fixture']]
        lang=ref['lang']
        text=trial['text']
        if not ref['reference']:
            noise+=1
            false+=bool(text.strip())
            continue
        ms.append(trial['ms'])
        rtf.append(trial['ms']/1000/trial['audio_seconds'])
        a,b=words(ref['reference'],lang),words(text,lang)
        we+=edits(a,b);wc+=len(a)
        a,b=''.join(a),''.join(b)
        ce+=edits(a,b);cc+=len(a)
        if lang in ('it','en','mix'):
            a,b=marks(ref['reference']),marks(text)
            hits+=sum((a&b).values());gold+=sum(a.values());found+=sum(b.values())
        if lang!='mix' and model in ('full','stream','qwen'):
            lid+=1
            value=trial['detected'].strip()
            correct+=codes.get(value,value)==lang
    return dict(n=len(trials),failures=sum(t.get('failed',False) for t in trials),
                word_errors=we,words=wc,wer=percent(we,wc),char_errors=ce,chars=cc,cer=percent(ce,cc),
                punct_hits=hits,punct_gold=gold,punct_predicted=found,punct_accuracy=percent(hits,gold),
                punct_f1=percent(2*hits,gold+found),lid_hits=correct,lid_count=lid,lid=percent(correct,lid),
                hallucinations=false,negatives=noise,false_rate=percent(false,noise),ms=timing(ms),rtf=timing(rtf))


def energy(b):
    start,end=b['start_boot_ms'],b['end_boot_ms']
    seconds=(end-start)/1000
    audio=sum(t['audio_seconds'] for t in b['trials'])
    samples=b['battery']
    at=lambda ms:min(samples,key=lambda v:abs(v[0]-ms))
    idle=[i for ts,i,_ in samples if start-10000<=ts<start]
    busy=[i for ts,i,_ in samples if start<=ts<=end]
    # This OnePlus reports mA, positive while discharging, with USB attached.
    # Charge is quantized in 2000 uAh steps. Neither estimate isolates the SoC.
    mv=(b['before']['mv']+b['after']['mv'])/2
    joules=(at(start)[2]-at(end)[2])*mv*3.6e-6
    result=dict(seconds=seconds,audio=round(audio,4),net_j=round(joules,3),
                net_j_per_audio_s=round(joules/audio,4))
    if idle and busy:
        draw=statistics.mean(busy)-statistics.mean(idle)
        result.update(idle_ma=round(statistics.mean(idle),2),busy_ma=round(statistics.mean(busy),2),
                      delta_j_per_audio_s=round(draw*mv*seconds*1e-6/audio,4))
    return result


def summarize(refs,runs):
    groups=defaultdict(list)
    for name,b in runs.items():
        model=b['model']
        for t in b['trials']:
            if abs(t['audio_seconds']-refs[t['fixture']]['seconds'])>1e-5:
                raise ValueError(f'Audio duration mismatch in {name}')
        key=model+'-'+b['device']
        suite=name.split('-')[0]
        if suite=='tune': key=name[5:]
        if suite=='confirm': key=name[8:].rsplit('-',1)[0]
        groups[suite,key].append(b)
    scores=defaultdict(dict)
    for (suite,key),batches in sorted(groups.items()):
        model=batches[0]['model']
        trials=[t for b in batches for t in (b['trials'][1:] if suite in ('pair','lang','confirm') else b['trials']) if suite!='tune' or t['pass']>0]
        if suite=='lang':
            for lang in codes.values():
                subset=[t for t in trials if refs[t['fixture']]['lang']==lang]
                if not subset: continue
                assert len(set(t['fixture'] for t in subset))==len(subset)
                scores['languages'].setdefault(lang,{})[key]=score(subset,refs,model)
            continue
        if suite=='energy':
            scores[suite][key]=energy(batches[0])
            continue
        result=score(trials,refs,model)
        result['peak_mib']=round(max(b['peak_kib'] for b in batches)/1024,2)
        for tag in ('retained','released'):
            result[tag+'_mib']=round(statistics.median(b[tag+'_kib'] for b in batches)/1024,2)
        if suite in ('pair','confirm'):
            expected=sorted(f for f,r in refs.items() if r['kind']!='fleurs' or r['lang'] in ('it','en'))
            for b in batches:
                if b['trials'][0]['fixture']!='short-it.wav' or sorted(t['fixture'] for t in b['trials'][1:])!=expected:
                    raise ValueError(f'Unmatched fixtures for {key}')
            result['load_ms']=timing(b['load_ms'] for b in batches)
            result['cold_ms']=timing(b['load_ms']+b['trials'][0]['ms'] for b in batches)
            for field in ('first_ms','first_audio_ms','finish_ms','lid_ms'):
                if field in trials[0]:
                    result[field]=timing(t[field] for t in trials if t[field]>0 and refs[t['fixture']]['reference'])
            result['by_kind']={kind:score([t for t in trials if refs[t['fixture']]['kind']==kind],refs,model)
                               for kind in sorted({refs[t['fixture']]['kind'] for t in trials})}
            result['by_lang']={lang:score([t for t in trials if refs[t['fixture']]['lang']==lang],refs,model)
                               for lang in ('it','en','mix')}
            result['short_corpus']=score([t for t in trials if refs[t['fixture']]['kind'] not in ('long','fleurs')],refs,model)
        scores[suite][key]=result
    for lang,rows in scores['languages'].items():
        metric='cer' if lang in char_languages else 'wer'
        scores['rankings'][lang]=sorted(rows,key=lambda key:(rows[key][metric],rows[key]['ms']['median']))
    return scores


if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('manifest',type=Path)
    parser.add_argument('results',type=Path)
    args=parser.parse_args()
    refs={r['file']:r for r in json.loads(args.manifest.read_text())}
    if args.results.is_dir():
        runs={p.stem:json.loads(p.read_text()) for p in sorted(args.results.glob('*.json'))}
    elif args.results.suffix=='.gz':
        with gzip.open(args.results,'rt') as f: runs=json.load(f)
    else: runs=json.loads(args.results.read_text())
    print(json.dumps(summarize(refs,runs),ensure_ascii=False,indent=2))
