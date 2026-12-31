#!/usr/bin/env python3
"""Run matched ASR trials with the Android JNI speech probe."""
import argparse
import fcntl
import json
import os
import re
import shlex
import statistics
import subprocess
import time
from pathlib import Path

root=Path(__file__).resolve().parents[1]
parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument('--serial',required=True)
parser.add_argument('--remote',default='/data/local/tmp/lokey-tiny-v10')
parser.add_argument('--manifest',type=Path,required=True)
parser.add_argument('--out',type=Path,required=True)
parser.add_argument('--suite',choices=['languages','paired','tune','energy','restricted'],required=True)
models=['qwen','parakeet','cohere','full','stream']
parser.add_argument('--models',nargs='+',choices=models,default=models)
parser.add_argument('--probe',default='npu-speech-probe')
parser.add_argument('--repeat',type=int,default=3)
parser.add_argument('--threads',type=int,default=2)
parser.add_argument('--beam',type=int,default=4)
parser.add_argument('--mask',default='ff')
args=parser.parse_args()
if not (1<=args.threads<=8 and 1<=args.beam<=16 and args.repeat>0 and re.fullmatch('[a-fA-F0-9]+',args.mask)):
    parser.error('Invalid thread count, beam, repeat or CPU affinity')
args.out.mkdir(parents=True,exist_ok=True)
lock=open('/tmp/lokey-inference-'+args.serial.replace('/','_')+'.lock','w')
fcntl.flock(lock,fcntl.LOCK_EX)
cases=json.loads(args.manifest.read_text())
langs=(root/'app/src/main/java/org/lokey/app/ModelLanguages.kt').read_text()
support={m:re.search(key+'Codes="([^"]+)"',langs)[1].split() for m,key in
         [('parakeet','parakeet'),('qwen','qwenVoice'),('cohere','cohere')]}
sdk=Path(os.environ.get('ANDROID_HOME',Path.home()/'Android/Sdk'))
adb=[str(sdk/'platform-tools/adb'),'-s',args.serial]

def shell(command):
    return subprocess.check_output(adb+['shell',command],text=True,timeout=600)


def verify_audio():
    files={r['file']:r['wav_sha256'] for r in cases}
    if len(files)!=len(cases): raise ValueError('Duplicate fixture')
    data=shell('cd '+shlex.quote(args.remote)+' && '+shlex.join(['sha256sum',*files]))
    for line in data.splitlines():
        digest,name=line.split(None,1)
        if digest!=files.pop(name): raise ValueError('Fixture checksum mismatch: '+name)
    if files: raise ValueError('Missing fixtures: '+str(list(files)))

def sensors():
    data=shell('dumpsys thermalservice; dumpsys battery; dumpsys power | grep mWakefulness=')
    def value(pattern):
        return float(re.findall(pattern,data)[-1])
    return dict(status=value(r'Thermal Status: (\d+)'),skin=value(r'mValue=([\d.]+), mType=3, mName=skin'),
                cpu=max(map(float,re.findall(r'mValue=([\d.]+), mType=0, mName=CPU\d',data)[-8:])),
                battery=value(r'temperature: (\d+)')/10,current=value(r'Battery current : (-?\d+)'),
                mv=value(r'\n  voltage: (\d+)'),charge=value(r'Charge counter: (\d+)'),
                wake=re.search('mWakefulness=(\\w+)',data)[1])

# Perfetto TracePacket field 38 carries battery counters and 40 carries the
# power rails. Read only these fields of the uncompressed android.power trace.
def varint(data,i):
    v=bits=0
    while True:
        b=data[i]
        i+=1
        v|=(b&127)<<bits
        if b<128: return v,i
        bits+=7

def fields(data):
    i=0
    while i<len(data):
        tag,i=varint(data,i)
        field,kind=divmod(tag,8)
        if kind==0: value,i=varint(data,i)
        else:
            if kind==2: n,i=varint(data,i)
            else: n={1:8,5:4}[kind]
            value=data[i:i+n]
            i+=n
        yield field,value

def counters(trace):
    battery=[];rails=[]
    for field,packet in fields(trace):
        if field!=1: continue
        row=dict(fields(packet))
        if 38 in row:
            b=dict(fields(row[38]))
            current=b[3]
            if current>=1<<63: current-=1<<64
            battery.append([row[8]//1000000,current,b[1]])
        if 40 in row:
            rail=[dict(fields(v))[3] for k,v in fields(row[40]) if k==2]
            rails.append(rail)
    return dict(battery=battery,rails=rails)

def energy_run(command):
    path='/data/misc/perfetto-traces/lokey-asr-energy'
    config=('buffers { size_kb: 2048 } data_sources { config { name: "android.power" '
            'android_power_config { battery_poll_ms: 500 battery_counters: BATTERY_COUNTER_CURRENT '
            'battery_counters: BATTERY_COUNTER_CHARGE collect_power_rails: true } } } duration_ms: 300000')
    # The gauge updates much more slowly than a single short recording.
    data=shell(f'echo {shlex.quote(config)} | perfetto --txt -c - -o {path} 2>/dev/null & trace=$!; '
               f'sleep 15; {command}; result=$?; sleep 6; kill -INT "$trace"; wait "$trace"; exit "$result"')
    trace=subprocess.check_output(adb+['exec-out','cat',path])
    result=counters(trace)
    if not result['battery']: raise RuntimeError('No Perfetto battery data')
    return data,result

def run(label,model,backend,files,candidates='',passes=1,threads=args.threads,mask=args.mask,beam=args.beam):
    path=args.out/(label+'.json')
    tiny=model in ('stream','full')
    settings=dict(model=model,device=backend,mask=mask,threads=threads if tiny else 4,
                  beam=beam if tiny else None,candidates=candidates)
    if path.exists():
        recorded=json.loads(path.read_text())
        if any(recorded[k]!=v for k,v in settings.items()) or [t['fixture'] for t in recorded['trials']]!=files*passes:
            raise ValueError('Incompatible previous run: '+str(path))
        return
    name,extra=('tinylid.bin',candidates) if tiny else ('asr.gguf','encoder.gguf') if model=='qwen' else (model+'.gguf','')
    cmd=['taskset',mask,'env','ADSP_LIBRARY_PATH='+args.remote,'CDSP_LIBRARY_PATH='+args.remote,
         'GGML_HEXAGON_POWER_MODE=balanced','GGML_HEXAGON_DMA64=0','LOKEY_MEASURE_PSS=1','LOKEY_KEEP_FAILURES=1',
         f'LOKEY_SPEECH_PASSES={passes}',f'LOKEY_TINY_THREADS={threads}',f'LOKEY_TINY_BEAM={beam}',
         f'LOKEY_TINY_STREAM={int(model=="stream")}','./'+args.probe,name,extra,backend,*files]
    for _ in range(120):
        before=sensors()
        if before['status']==0 and before['skin']<34 and before['battery']<35 and before['cpu']<50: break
        time.sleep(5)
    else: raise RuntimeError(before)
    print(label,before,flush=True)
    command=shlex.join(cmd)+' 2>probe.log'
    cd='cd '+shlex.quote(args.remote)+' && '
    if args.suite=='energy':
        data,energy=energy_run(cd+command)
    else:
        data=shell(cd+command)
    after=sensors()
    result=json.loads(data)
    if args.suite=="energy": result.update(energy)
    assert (result['backend']=='CPU' if backend=='cpu' else result['backend'].startswith('HTP0'))
    assert [t['fixture'] for t in result['trials']]==files*passes
    result.update(settings,before=before,after=after)
    tmp=path.with_suffix('.partial')
    tmp.write_text(json.dumps(result,ensure_ascii=False)+'\n')
    tmp.replace(path)
    print(label,len(result['trials']),round(statistics.median(t['ms'] for t in result['trials'])),after,flush=True)

verify_audio()
fleurs=[r for r in cases if r['kind']=='fleurs']
configs=[(m,b) for m in args.models for b in (['cpu','hexagon'] if m in support else ['cpu'])]
packs=re.findall(r'Pack\("([^"]+)\.tzf"',(root/'app/src/main/java/org/lokey/app/TinyAsr.kt').read_text())
mapping={code:next((p for p in packs if code in p.split('-')),None)
         for code in sorted({r['lang'] for r in fleurs})}
enabled=[f'{code}={pack}' for code,pack in mapping.items() if pack]
pair='it=en-es-it-pt,en=en-es-it-pt'
if args.suite=='languages':
    for model,backend in configs:
        if model not in support:
            for code,pack in mapping.items():
                if not pack: continue
                files=[r['file'] for r in fleurs if r['lang']==code]
                # Preload the pack under test to inventory it. All 37 candidates
                # still participate in every automatic language decision.
                order=sorted(enabled,key=lambda item:not item.startswith(code+'='))
                run(f'lang-{model}-cpu-{code}',model,backend,[files[0]]+files,','.join(order))
            continue
        selected=[r['file'] for r in fleurs if r['lang'] in support[model]]
        for i in range(0,len(selected),9):
            files=selected[i:i+9]
            run(f'lang-{model}-{backend}-{i//9}',model,backend,[files[0]]+files)
elif args.suite=='restricted':
    # Separate diagnostic. Repeat detection misses with just one language
    # enabled to distinguish a routing error from a missing recognizer.
    for code,pack in mapping.items():
        if not pack: continue
        batch=json.loads((args.out/f'lang-full-cpu-{code}.json').read_text())
        files=[t['fixture'] for t in batch['trials'][1:] if t['detected']!=code or t.get('failed')]
        if files: run('restricted-'+code,'full','cpu',files,f'{code}={pack}')
elif args.suite=='paired':
    files=[r['file'] for r in cases if r['kind']!='fleurs' or r['lang'] in ('it','en')]
    files.sort(key=lambda f:(f.split('-')[0],f))
    for repeat in range(args.repeat):
        for model,backend in (configs if repeat%2==0 else configs[::-1]):
            run(f'pair-{model}-{backend}-{repeat}',model,backend,['short-it.wav']+files,
                pair if model not in support else '')
elif args.suite=='tune':
    files=['short-it.wav','message-en.wav','technical-it.wav','it-00.wav','en-00.wav']
    for model in args.models:
        if model in support: continue
        for mask,threads in [('ff',1),('ff',2),('ff',4),('3f',2),('3f',4),('c0',1),('c0',2)]:
            for beam in (4,1,2):
                run(f'tune-{model}-{threads}-{mask}-{beam}',model,'cpu',files,pair,args.repeat+1,threads,mask,beam)
elif args.suite=='energy':
    # Repeat the same pair for roughly one minute per configuration, long enough
    # to span multiple updates of the phone's battery gauge.
    files=['it-00.wav','en-00.wav']
    for model,backend in configs:
        batch=json.loads((args.out/f'pair-{model}-{backend}-0.json').read_text())
        duration=sum(t['ms'] for t in batch['trials'] if t['fixture'] in files)
        passes=max(2,round(60000/duration))
        run(f'energy-{model}-{backend}',model,backend,files,pair if model not in support else '',passes)
