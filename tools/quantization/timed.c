#define _POSIX_C_SOURCE 200809L
#include "llama.h"
#include <stdio.h>
#include <time.h>
#include <stdlib.h>
#include <string.h>

int main(int argc,char **argv) {
    if(argc!=4 && (argc!=5 || strcmp(argv[4],"Q8_0"))) return 2;
    struct llama_model_quantize_params p=llama_model_quantize_default_params();
    p.ftype=argc==5?LLAMA_FTYPE_MOSTLY_Q8_0:LLAMA_FTYPE_MOSTLY_Q4_K_M;
    p.nthread=atoi(argv[3]);
    if(p.nthread<1) return 2;
    p.max_buf_size=128u<<20;
    struct timespec a,b;
    clock_gettime(CLOCK_MONOTONIC,&a);
    int status=llama_model_quantize(argv[1],argv[2],&p);
    clock_gettime(CLOCK_MONOTONIC,&b);
    printf("%d threads %.3fs status %d\n",p.nthread,(b.tv_sec-a.tv_sec)+(b.tv_nsec-a.tv_nsec)*1e-9,status);
    return status;
}
