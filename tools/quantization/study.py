"""FFN down projection trials under the exact Q4_K_M byte budget."""
import ctypes as ct
import math
from pathlib import Path
import shutil
import subprocess
import sys
import time

import numpy as np
import torch

sys.path[:0] = ['llama/gguf-py','MACaQ/llamacpp/refine','GSQ/src/quantization','RCO/src']
import gguf
from gguf_codecs import TableCodec, QT
from gumbel_quantizer_int import GumbelQuantizerInt
import manifold
from uniform_refine import refine_codes

torch.set_num_threads(3)
torch.manual_seed(7)
rng = np.random.default_rng(7)
sys.stdout.reconfigure(line_buffering=True)
lib = ct.CDLL('build/bin/libggml-base.so')
quantize = lib.ggml_quantize_chunk
quantize.restype = ct.c_size_t
quantize.argtypes = [ct.c_int,ct.c_void_p,ct.c_void_p,ct.c_int64,ct.c_int64,ct.c_int64,ct.c_void_p]


def tensors(path):
    out = {}
    for line in subprocess.check_output(['./calibrate',path],text=True).splitlines():
        name,*values = line.split()
        if 'ffn_down' not in name: continue
        width,rows,kind,start,size = map(int,values)
        out[int(name.split('.')[1])] = (width,rows,QT(kind),start,size)
    return dict(sorted(out.items()))


def data(path,tensor,mode='r'):
    width,rows,kind,start,size = tensor
    return np.memmap(path, dtype=np.uint8, mode=mode, offset=start, shape=(rows,size//rows))


def source(path,tensor):
    assert tensor[2]==QT.BF16
    return torch.from_numpy(gguf.dequantize(data(path,tensor),QT.BF16))


def errors(w,x):
    # Sample the same output rows for every candidate bitrate.
    w = w[::max(1,len(w)//64)].contiguous()
    rows,width = w.shape
    errors = []
    for kind in (QT.Q2_K, QT.Q4_K, QT.Q6_K):
        block, size = gguf.GGML_QUANT_SIZES[kind]
        raw = np.empty((rows,width//block*size),np.uint8)
        n = quantize(int(kind),w.data_ptr(),raw.ctypes.data,0,rows,width,None)
        assert n==raw.nbytes
        delta = torch.from_numpy(gguf.dequantize(raw,kind))-w
        errors.append((delta@x.T).square().mean().item())
    return torch.tensor(errors,dtype=torch.float64)


def rco(effects, ratio, budget):
    # A joint approximation to KL based on all layers' logit perturbations.
    # Projection and retraction keep the soft allocation on the cost surface.
    a = torch.zeros_like(ratio,requires_grad=True)
    opt = torch.optim.Adam([a],lr=0.15)
    costs = torch.tensor([0.,1.],dtype=a.dtype)
    manifold.retraction(a,costs,budget,tol=1e-8)
    for _ in range(80):
        opt.zero_grad()
        residual = (a.softmax(1)*ratio.sqrt()).sum(1)
        loss = (residual @ effects).square().sum()
        loss.backward()
        manifold.project_gradient(a,costs)
        opt.step()
        manifold.retraction(a,costs,budget,tol=1e-8)
        manifold.vector_transport(opt,a,costs)
    return a.detach().softmax(1)[:,1]


def allocate(folder,base,ref,original):
    def logits(i):
        return torch.from_numpy(np.fromfile(folder/f'{i}.logits',np.float32)).view(3,-1).double()
    teacher = logits(len(base)).log_softmax(1)
    p = torch.from_numpy(np.exp(teacher.numpy()))
    # Full distributions for individual KL, a fixed high-mass subset for RCO.
    top = teacher.topk(2048,dim=1).indices
    groups = {}
    stats = []
    for i,(width,rows,kind,_,_) in base.items():
        assert kind in (QT.Q4_K,QT.Q6_K)
        groups.setdefault((width,rows),[]).append(i)
        diff = logits(i).log_softmax(1)-teacher
        kl = -(p*diff).sum()/3
        effect = (torch.from_numpy(np.sqrt(p.numpy()))*diff).gather(1,top).flatten()
        x = activations(folder,i,width)
        err = errors(source(ref,original[i]), x)
        stats.append((kl, effect, err[1:]/err[0]))
        print('probe',i,'KL',kl.item(),'errors',err.tolist())
    draw,gsq = {},{}
    for group in groups.values():
        budget = sum(base[i][2]==QT.Q6_K for i in group)
        kl,effects,ratio = [torch.stack(t) for t in zip(*(stats[i] for i in group))]
        assert (kl>=0).all() and torch.isfinite(ratio).all()
        scores = kl*(ratio[:,0]-ratio[:,1])
        allocation = rco(effects,ratio,budget) if 0<budget<len(group) else scores
        for result,values in ((draw,scores),(gsq,allocation)):
            high = values.topk(budget).indices.tolist()
            for j,i in enumerate(group):
                result[i] = QT.Q6_K if j in high else QT.Q4_K
    return draw,gsq


def activations(folder,i,width):
    x = torch.from_numpy(np.fromfile(folder/f'{i}.x',np.float32)).view(-1,width)
    assert len(x)>0 and torch.isfinite(x).all()
    return x


def gsq_rows(codec,state,w,x):
    # Train the 32 most sensitive coordinates in each row. Keep the
    # GGUF scales and minima frozen so hard codes can be stored directly.
    residual = (state.vals-w)@x.T
    sensitivity = ((residual@x)*state.se).abs()
    cols = sensitivity.topk(32,dim=1).indices
    codes = state.q.gather(1,cols)
    step = state.se.gather(1,cols)
    center = codec.n_levels//2
    init = codes.float()-center
    unit = torch.ones((len(w),1))
    q = GumbelQuantizerInt(init,unit,init.size(1),0.2,5.0,'cpu',torch.float32,
                           bits=int(math.log2(codec.n_levels)))
    optimizer = torch.optim.Adam([q.quant_logits], lr=.12)
    loss = residual.square().sum(1)
    best = loss.clone()
    selected = codes.clone()
    mapping = x.T[cols]*step.unsqueeze(-1)
    def costs(shifts):
        error = residual + (shifts.unsqueeze(-1)*mapping).sum(1)
        return error.square().sum(1)
    # The upstream backward op replays CUDA RNG. Use native autograd on CPU.
    shift = q.shift_values.view(-1,1,1)
    for iteration in range(16):
        optimizer.zero_grad()
        alpha = q.quant_logits.masked_fill(~q.valid_shift_mask,-1e9)
        fraction = iteration/15
        noise = torch.from_numpy(rng.gumbel(size=alpha.shape).astype(np.float32))
        sample = ((alpha*(1+3*fraction)+noise)/(1-.7*fraction)).softmax(0)
        error = costs((sample*shift).sum(0))
        (error/loss.clamp_min(1e-12)).mean().backward()
        optimizer.step()
        with torch.no_grad():
            candidate = q.get_hard_weights()[0]+center
            new = costs(candidate-codes)
            better = new<best
            best = torch.minimum(best,new)
            selected[better]=candidate[better].to(torch.int16)
    state.q.scatter_(1,cols,selected)
    state.vals = codec.table[state.q.long()]*state.se-state.me


def refine(folder,ref,original,model,method):
    for i,t in tensors(model).items():
        width,rows,kind,_,_ = t
        w = source(ref,original[i])
        x = activations(folder,i,width)
        raw = data(model,t,'r+')
        codec = TableCodec(kind,'cpu')
        # Bound working memory independently of matrix width.
        changes = 0
        if method=='mac':
            h = x.T@x/len(x)
            h.diagonal().add_(h.diagonal().mean()*.01)
        block = min(rows,1048576//width) if method=='mac' else min(rows,512)
        for j in range(0,rows,block):
            part = raw[j:j+block]
            state = codec.decode(part)
            target = w[j:j+block]
            assert np.array_equal(part,codec.encode(state))
            assert np.allclose(state.vals.numpy(),gguf.dequantize(part,kind),rtol=1e-5,atol=1e-6)
            before = state.q.clone()
            if method=='mac':
                refine_codes(codec,state,target,h,4)
            else:
                gsq_rows(codec,state,target,x)
            changes += int((before!=state.q).sum())
            encoded = codec.encode(state)
            assert np.allclose(state.vals.numpy(),gguf.dequantize(encoded,kind),rtol=1e-5,atol=1e-6)
            part[:] = encoded
        raw.flush()
        print(time.asctime(),method,i,'changes',changes)
        if method=='mac': del h


def study(name):
    folder = Path(name+'-trial')
    folder.mkdir()
    root = {'lfm':'LFM2.5-350M-Base', 'qwen':'Qwen3.5-0.8B-Base',
            'g3':'gemma-3-270m', 'g4':'gemma-4-E2B'}[name]
    ref = Path(name+'-bf16.gguf')
    base = Path(root+'-Q4_K_M.gguf')
    original = tensors(ref)
    default = tensors(base)
    assert list(default)==list(range(len(original)))
    with (folder/'calibrate.log').open('w') as log:
        subprocess.run(['./calibrate',ref,folder],check=True,stderr=log)
    draw,gsq = allocate(folder,default,ref,original)
    for method,types in [('draw',draw),('mac',None),('gsq',gsq)]:
        out = Path(root+'-'+method+'.gguf')
        if out.exists(): raise FileExistsError(out)
        tmp = out.with_suffix('.partial')
        if types:
            config = folder/(method+'.txt')
            config.write_text(''.join(f'^blk[.]{i}[.]ffn_down[.]weight$={kind.name}\n' for i,kind in sorted(types.items())))
            with (folder/(method+'.log')).open('w') as log:
                subprocess.run(['build/bin/llama-quantize','--max-buffer-size','128',
                                '--tensor-type-file',config,ref,tmp,'Q4_K_M','3'],
                               check=True,stdout=log,stderr=subprocess.STDOUT)
            assert types=={i:t[2] for i,t in tensors(tmp).items()}
        else:
            shutil.copyfile(base,tmp)
        assert tmp.stat().st_size==base.stat().st_size
        if method!='draw':
            refine(folder,ref,original,tmp,method)
        tmp.rename(out)
        print(time.asctime(),out)

if __name__=='__main__':
    if len(sys.argv)!=2:
        sys.exit('Usage: study.py lfm|g3|qwen|g4')
    study(sys.argv[1])
