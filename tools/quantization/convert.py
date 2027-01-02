"""Use the upstream converter with memory-mapped BF16 embedding tables."""
from pathlib import Path
import sys
import json
import subprocess
import hashlib
import numpy as np
sys.path[:0] = ['llama', 'llama/gguf-py']
import convert_hf_to_gguf
import gguf

if len(sys.argv)!=2:
    sys.exit('Usage: convert.py lfm|g3|qwen|g4')
name = sys.argv[1]
root = {'lfm':'LFM2.5-350M-Base', 'qwen':'Qwen3.5-0.8B-Base',
        'g3':'gemma-3-270m', 'g4':'gemma-4-E2B'}[name]
source, = Path(name).glob('*.safetensors')
output = Path(name+'-bf16.gguf')
if output.exists(): raise FileExistsError(output)
sys.argv += ['--outtype','bf16','--outfile',str(output),'--model-name',root]
if name=='qwen': sys.argv.append('--no-mtp')
with source.open('rb') as f:
    tensors = json.loads(f.read(int.from_bytes(f.read(8), 'little')))
    offset = f.tell()
tables = {'token_embd.weight': '.embed_tokens.weight',
          'per_layer_token_embd.weight': '.embed_tokens_per_layer.weight'}
add = gguf.GGUFWriter.add_tensor

def mapped(self, name, tensor, **options):
    if name in tables and options.get('raw_dtype') == gguf.GGMLQuantizationType.BF16:
        item, = [v for k,v in tensors.items() if k.endswith(tables[name]) and 'visual' not in k]
        shape = item['shape']
        assert item['dtype']=='BF16' and tensor.shape == (shape[0], shape[1]*2)
        tensor = np.memmap(source, mode='r', dtype=np.uint8, shape=tensor.shape,
                           offset=offset+item['data_offsets'][0])
    return add(self, name, tensor, **options)

gguf.GGUFWriter.add_tensor = mapped
convert_hf_to_gguf.main()

# Compare streamed BF16 data before allowing quantization to start.
def span(path, start, size):
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        f.seek(start)
        while size:
            block = f.read(min(size, 1<<22))
            if not block: raise EOFError(path)
            h.update(block)
            size -= len(block)
    return h.hexdigest()
found = set()
for line in subprocess.check_output(['./calibrate',output],text=True).splitlines():
    name,cols,rows,kind,start,size = line.split()
    if name not in tables: continue
    item, = [v for k,v in tensors.items() if k.endswith(tables[name]) and 'visual' not in k]
    a,b = item['data_offsets']
    assert int(kind)==gguf.GGMLQuantizationType.BF16 and int(size)==b-a
    checksum = span(source,offset+a,b-a)
    assert span(output,int(start),b-a)==checksum
    found.add(name)
    print('Verified BF16',name,checksum)
assert 'token_embd.weight' in found
if any(k.endswith(tables['per_layer_token_embd.weight']) for k in tensors):
    assert 'per_layer_token_embd.weight' in found
