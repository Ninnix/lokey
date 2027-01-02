#define main keyboard_probe_main
#include "hexagon-keyboard-bench.c"
#undef main

// Use the same continuation token even when two backends rank words differently.
int main(int argc,char **argv) {
    if(argc!=5 || (strcmp(argv[2],"cpu") && strcmp(argv[2],"htp")) || atoi(argv[3])<1) {
        fprintf(stderr,"usage: %s model.gguf cpu|htp passes logits.bin\n",argv[0]);
        return 2;
    }
    const struct JNINativeInterface table={.GetStringChars=path_chars,.GetStringLength=path_length,.ReleaseStringChars=path_release};
    JNIEnv env=&table;
    if(!Java_org_lokey_app_Native_loadText(&env,NULL,(jstring)argv[1],!strcmp(argv[2],"cpu")?1:2)) return 1;
    FILE *file=fopen(argv[4],"wb");
    if(!file) return 1;
    const char *texts[]={"See you","Thank you for your","Let me know when you","Can you send me the"};
    llama_token token[16];
    if(llama_tokenize(llama_model_get_vocab(model)," today",6,token,16,false,false)<1) return 1;
    printf("[\"%s\",%d,%d]\n",text_accelerated?"HTP0":"CPU",vocab_size,ending_count);
    for(int pass=0;pass<atoi(argv[3]);pass++) for(int i=0;i<4;i++) {
        char *prompt=prompt_for(texts[i],"English");
        reset_text();
        double start=now_ms();
        if(!prompt || !rank_context(prompt)) return 1;
        double prefill=now_ms()-start;
        free(prompt);
        const struct text_checkpoint *saved=current_checkpoint();
        if(!saved) return 1;
        if(!pass && fwrite(rank_logits,sizeof(float),vocab_size,file)!=(size_t)vocab_size) return 1;
        for(int step=0;step<4;step++) {
            double a=now_ms();
            if(decode_prediction(token,1,true)) return 1;
            const float *logits=llama_get_logits_ith(text_ctx,-1);
            if(!logits) return 1;
            double b=now_ms();
            float norm=log_normalizer(logits);
            double end=0;
            for(int j=0;j<ending_count;j++) end+=exp(logits[token_ends[j]]-norm);
            double c=now_ms();
            struct word_step next[4];
            uint32_t key[128]={0};
            int n=word_steps(" today",key,0,logits,next,4,0,false);
            double d=now_ms();
            if(!pass && !step && fwrite(logits,sizeof(float),vocab_size,file)!=(size_t)vocab_size) return 1;
            double e=now_ms();
            if(!restore_text(saved)) return 1;
            double f=now_ms();
            if(!isfinite(norm) || !isfinite(end) || !n) return 1;
            printf("[%d,%d,%d,%.4f,%.4f,%.4f,%.4f,%.4f,%.9g,%d]\n",
                pass,i,step,prefill,b-a,c-b,d-c,f-e,end,next[0].token);
        }
    }
    close_text();
    return fclose(file)!=0;
}
