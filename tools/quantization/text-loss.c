/* Compare different tokenizers on identical text. Each sentence is scored
 * once, conditioned on Lokey's language prompt, without a search deadline. */
#include "llama.h"
#include <math.h>
#include <stdio.h>
#include <string.h>

static double bits(const float *logits,int n,int target) {
    float high=logits[0];
    for(int i=1;i<n;i++) if(logits[i]>high) high=logits[i];
    double sum=0;
    for(int i=0;i<n;i++) sum+=exp(logits[i]-high);
    return (high-logits[target]+log(sum))/log(2);
}

int main(int argc,char **argv) {
    if(argc!=2) return 2;
    llama_backend_init();
    struct llama_model_params mp=llama_model_default_params();
    mp.n_gpu_layers=0;
    struct llama_model *m=llama_model_load_from_file(argv[1],mp);
    if(!m) return 1;
    const struct llama_vocab *vocab=llama_model_get_vocab(m);
    int size=llama_vocab_n_tokens(vocab);
    struct llama_context_params cp=llama_context_default_params();
    cp.n_ctx=512;cp.n_batch=512;cp.n_ubatch=128;
    cp.n_threads=cp.n_threads_batch=3;
    struct llama_context *ctx=llama_init_from_model(m,cp);
    if(!ctx) return 1;
    struct llama_batch_ext *batch=llama_batch_ext_init(ctx);
    if(!batch) return 1;
    char line[4096],prompt[96];
    while(fgets(line,sizeof(line),stdin)) {
        char *id=strtok(line,"\t"),*language=strtok(NULL,"\t"),*text=strtok(NULL,"\n");
        if(!id || !language || !text) return 2;
        const char *label=!strncmp(language,"Chinese-",8)?"Chinese":language;
        int len=snprintf(prompt,sizeof(prompt),"%s text:\n",label);
        if(len<=0 || len>=(int)sizeof(prompt)) return 2;
        llama_token tokens[512];
        int start=llama_tokenize(vocab,prompt,len,tokens,512,true,false);
        if(start<=0) return 1;
        int count=llama_tokenize(vocab,text,strlen(text),tokens+start,512-start,false,false);
        if(count<=0) return 1;
        llama_memory_clear(llama_get_memory(ctx),true);
        llama_batch_ext_clear(batch);
        for(llama_pos i=0;i<start+count-1;i++) {
            if(llama_batch_ext_add_token(batch,0,tokens[i])!=i ||
               !llama_batch_ext_set_pos(batch,i,&i) ||
               !llama_batch_ext_set_output_logits(batch,i,i>=start-1)) return 1;
        }
        if(llama_process(ctx,LLAMA_PROCESS_TYPE_DECODE,batch)) return 1;
        double total=0;
        for(int i=start;i<start+count;i++) {
            const float *logits=llama_get_logits_ith(ctx,i-1);
            if(!logits) return 1;
            total+=bits(logits,size,tokens[i]);
        }
        if(!isfinite(total)) return 1;
        printf("%s\t%s\t%zu\t%d\t%.6f\n",id,language,strlen(text),count,total);
        fflush(stdout);
    }
    llama_batch_ext_free(batch);
    llama_free(ctx);llama_model_free(m);llama_backend_free();
    return ferror(stdin)?1:0;
}
