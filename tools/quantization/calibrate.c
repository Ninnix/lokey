/* Capture true matmul inputs for K-quant reconstruction. Measure the effect
 * of degrading one projection at a time on the same teacher continuations. */
#include "llama.h"
#include "gguf.h"
#include <assert.h>
#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static int probe=-1,seen;
static FILE **inputs;
static float *weight;

static void perturb(struct ggml_tensor *t) {
    const struct ggml_tensor *w=t->src[0],*x=t->src[1];
    const int width=w->ne[0],rows=w->ne[1];
    assert(t->type==GGML_TYPE_F32 && ggml_is_contiguous(t));
    if(!weight) {
        size_t count=(size_t)width*rows;
        weight=malloc(count*sizeof(float));
        assert(weight && ggml_is_contiguous(w));
        if(w->type==GGML_TYPE_F32) memcpy(weight,w->data,count*sizeof(float));
        else ggml_get_type_traits(w->type)->to_float(w->data,weight,count);
        void *tmp=malloc(count);
        assert(tmp && width%256==0);
        ggml_quantize_chunk(GGML_TYPE_Q2_K,weight,tmp,0,rows,width,NULL);
        ggml_get_type_traits(GGML_TYPE_Q2_K)->to_float(tmp,weight,count);
        free(tmp);
    }
    const float *data=x->data;
    float *out=t->data;
    for(int r=0;r<rows;r++) {
        const float *v=weight+r*width;
        for(int i=0;i<x->ne[1];i++) {
            float sum=0;
            for(int j=0;j<width;j++) sum+=v[j]*data[i*width+j];
            out[i*rows+r]=sum;
        }
    }
}

static bool capture(struct ggml_tensor *t,bool ask,void *unused) {
    (void)unused;
    int layer,n=0;
    if(t->op!=GGML_OP_MUL_MAT || !t->src[0] ||
       sscanf(t->src[0]->name,"blk.%d.ffn_down.weight%n",&layer,&n)!=1 || !n) return false;
    if(ask) return probe<0 || layer==probe;
    const struct ggml_tensor *x=t->src[1];
    assert(x->type==GGML_TYPE_F32 && ggml_is_contiguous(x));
    if(probe<0) {
        size_t size=ggml_nbytes(x);
        if(fwrite(x->data,1,size,inputs[layer])!=size) exit(1);
    } else {
        assert(layer==probe);
        perturb(t);
    }
    seen++;
    return true;
}

static float *decode(struct llama_context *ctx,llama_token *ids,int n) {
    if(llama_decode(ctx,llama_batch_get_one(ids,n))) exit(1);
    float *logits=llama_get_logits_ith(ctx,-1);
    if(!logits) exit(1);
    return logits;
}

int main(int argc,char **argv) {
    if(argc==2) {
        struct gguf_context *g=gguf_init_from_file(argv[1],(struct gguf_init_params){.no_alloc=true});
        if(!g) return 1;
        for(int i=0;i<gguf_get_n_tensors(g);i++) {
            const char *name=gguf_get_tensor_name(g,i);
            const int64_t *ne=gguf_get_tensor_ne(g,i);
            if(strstr(name,".ffn_down.weight") || strstr(name,"token_embd.weight"))
                printf("%s %d %d %d %zu %zu\n",name,(int)ne[0],(int)ne[1],gguf_get_tensor_type(g,i),
                       gguf_get_data_offset(g)+gguf_get_tensor_offset(g,i),gguf_get_tensor_size(g,i));
        }
        gguf_free(g);
        return 0;
    }
    if(argc!=3) return 2;
    llama_backend_init();
    struct llama_model_params mp=llama_model_default_params();
    mp.n_gpu_layers=0;mp.load_mode=LLAMA_LOAD_MODE_MMAP;
    struct llama_model *m=llama_model_load_from_file(argv[1],mp);
    if(!m) return 1;
    const struct llama_vocab *vocab=llama_model_get_vocab(m);
    int layers=llama_model_n_layer(m),v=llama_vocab_n_tokens(vocab);
    struct llama_context_params cp=llama_context_default_params();
    cp.n_ctx=256;cp.n_batch=256;cp.n_ubatch=256;
    cp.n_threads=cp.n_threads_batch=3;
    cp.cb_eval=capture;
    struct llama_context *ctx=llama_init_from_model(m,cp);
    if(!ctx) return 1;
    char path[512];
    inputs=calloc(layers,sizeof(*inputs));
    for(int i=0;i<layers;i++) {
        snprintf(path,sizeof(path),"%s/%d.x",argv[2],i);
        if(!(inputs[i]=fopen(path,"wb"))) return 1;
    }
    const char *prompts[]={
        "English text:\nWe should meet outside the",
        "Italian text:\nHo dimenticato le chiavi nella",
        "Spanish text:\nMañana por la mañana voy a",
        "English text:\nThere are some new photos from",
        "Italian text:\nLa riunione inizia alle",
        "Spanish text:\nNo encuentro el número de"
    };
    enum { count=sizeof(prompts)/sizeof(*prompts) };
    llama_token ids[count][64];
    int length[count];
    for(int s=0;s<count;s++) {
        llama_memory_clear(llama_get_memory(ctx),true);
        int n=llama_tokenize(vocab,prompts[s],strlen(prompts[s]),ids[s],56,true,false);
        assert(n>0);
        float *logits=decode(ctx,ids[s],n);
        for(int i=0;i<4;i++) {
            int best=0;
            for(int j=1;j<v;j++) if(logits[j]>logits[best]) best=j;
            if(llama_vocab_is_eog(vocab,best)) break;
            ids[s][n++]=best;
            logits=decode(ctx,&ids[s][n-1],1);
        }
        length[s]=n;
    }
    for(int i=0;i<layers;i++) {
        if(!ftell(inputs[i]) || fclose(inputs[i])) return 1;
    }
    /* Replay one continuation per language, with identical batch shapes.
     * Save logits for exact KL and a joint logit approximation in RCO. */
    for(probe=0;probe<=layers;probe++) {
        snprintf(path,sizeof(path),"%s/%d.logits",argv[2],probe);
        FILE *file=fopen(path,"wb");
        if(!file) return 1;
        seen=0;
        for(int s=0;s<3;s++) {
            llama_memory_clear(llama_get_memory(ctx),true);
            float *logits=decode(ctx,ids[s],length[s]);
            if(fwrite(logits,sizeof(float),v,file)!=(size_t)v) return 1;
        }
        if(seen!=(probe<layers?3:0) || fclose(file)) return 1;
        free(weight);weight=NULL;
        fprintf(stderr,"scored %d/%d\n",probe,layers);
    }
    free(inputs);llama_free(ctx);llama_model_free(m);llama_backend_free();
    return 0;
}
