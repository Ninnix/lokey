#!/usr/bin/env python3
"""Capture speech parity probes and native failures without launching the keyboard."""
import argparse
import fcntl
import json
import shlex
import subprocess
from pathlib import Path

root=Path(__file__).resolve().parents[1]
parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument('--serial',required=True)
parser.add_argument('--label',required=True)
parser.add_argument('--model',choices=['qwen','parakeet','cohere','tinyasr'],default='qwen')
parser.add_argument('--packs',default='it=en-es-it-pt,en=en-es-it-pt')
parser.add_argument('--threads',type=int,default=2)
parser.add_argument('--beam',type=int,default=4)
parser.add_argument('--stream',action='store_true')
parser.add_argument('--mask',default='ff')
parser.add_argument('--remote',default='/data/local/tmp/lokey-hexagon')
parser.add_argument('--passes',type=int,default=2)
parser.add_argument('--profile',action='store_true')
parser.add_argument('--backend',choices=['auto','cpu','decoder','hexagon'],default='hexagon')
parser.add_argument('--op-filter',default='')
parser.add_argument('--fusion',choices=['0','1'],default='1')
parser.add_argument('--batch',type=int,default=2048)
parser.add_argument('--verbose',action='store_true')
parser.add_argument('--capture',action='store_true')
parser.add_argument('--dma64',choices=['0','1'],default='1')
parser.add_argument('fixtures',nargs='*',default=['asr-zh.wav'])
args=parser.parse_args()
device_lock=open('/tmp/lokey-inference-'+args.serial.replace('/','_')+'.lock','w')
fcntl.flock(device_lock,fcntl.LOCK_EX)
assert args.batch>0 and args.passes>0
assert all(c.isalnum() or c in '-_' for c in args.label)
adb=str(Path.home()/'Android/Sdk/platform-tools/adb');remote=args.remote
def run(*command):
    return subprocess.run([adb,'-s',args.serial,*command],stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=300)
model,encoder=('asr.gguf','encoder.gguf') if args.model=='qwen' else (args.model+'.gguf','')
tiny=args.model=='tinyasr'
if tiny:
    if args.backend!='cpu': parser.error('TinyASR requires --backend cpu')
    if not (1<=args.threads<=8 and 1<=args.beam<=16): parser.error('Invalid threads or beam')
    model,encoder='tinylid.bin',args.packs
command=(['taskset',args.mask] if tiny else [])+['env',f'ADSP_LIBRARY_PATH={remote}',f'CDSP_LIBRARY_PATH={remote}','GGML_HEXAGON_POWER_MODE=balanced',
         f'LOKEY_TINY_THREADS={args.threads}',f'LOKEY_TINY_BEAM={args.beam}',f'LOKEY_TINY_STREAM={int(args.stream)}',
         f'GGML_HEXAGON_DMA64={args.dma64}',
         f'LOKEY_SPEECH_PASSES={args.passes}',f'GGML_HEXAGON_PROFILE={int(args.profile)}',
         *([f'LOKEY_ENCODER_DUMP={args.label}.f32'] if args.capture else []),
         f'GGML_HEXAGON_OPFILTER={args.op_filter}',f'GGML_HEXAGON_OPFUSION={args.fusion}',f'GGML_HEXAGON_OPBATCH={args.batch}',f'GGML_HEXAGON_VERBOSE={int(args.verbose)}',
         './npu-speech-probe',model,encoder,args.backend,*args.fixtures]
status=run('shell',f'cd {shlex.quote(remote)} && {shlex.join(command)} > {args.label}.json 2> {args.label}.log')
out=root/'artifacts'
for suffix in ['json','log']+(['f32'] if args.capture else []):
    result=run('exec-out','cat',f'{remote}/{args.label}.{suffix}')
    (out/f'{args.label}.{suffix}').write_bytes(result.stdout)
if status.returncode:
    print('Probe failed:',status.returncode,status.stderr.decode(errors='replace'))
    print((out/f'{args.label}.log').read_text(errors='replace')[-3500:])
else:
    data=json.loads((out/f'{args.label}.json').read_text())
    print(json.dumps(data,ensure_ascii=False,indent=2))
raise SystemExit(status.returncode)
