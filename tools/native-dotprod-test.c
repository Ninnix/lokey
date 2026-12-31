#include <stdio.h>
#include <math.h>
#undef NDEBUG
#include <assert.h>
#define LOKEY_DOTPROD
#include "../app/src/main/c/cpu.c"

int main(void) {
    bool accelerated=dotprod;
    const enum ggml_type types[]={GGML_TYPE_Q4_K,GGML_TYPE_Q5_K,GGML_TYPE_Q6_K,GGML_TYPE_Q8_0};
    ggml_vec_dot_t wrappers[]={__wrap_ggml_vec_dot_q4_K_q8_K,__wrap_ggml_vec_dot_q5_K_q8_K,
        __wrap_ggml_vec_dot_q6_K_q8_K,__wrap_ggml_vec_dot_q8_0_q8_0};
    ggml_vec_dot_t plain[]={__real_ggml_vec_dot_q4_K_q8_K,__real_ggml_vec_dot_q5_K_q8_K,
        __real_ggml_vec_dot_q6_K_q8_K,__real_ggml_vec_dot_q8_0_q8_0};
    puts(accelerated?"Checking both paths":"Checking portable fallback only");
    for(int t=0;t<4;t++) {
        const struct ggml_type_traits_cpu *traits=ggml_get_type_traits_cpu(types[t]);
        assert(traits->vec_dot==wrappers[t]);
        float error=0;
        for(int k=0;k<256;k++) {
            int n=(k%8+1)*256;
            float x[2048],y[2048],a,b,c;
            _Alignas(64) uint8_t u[4096],v[4096];
            for(int i=0;i<n;i++) { x[i]=sinf(i*0.313+k);y[i]=cosf(i*0.17-k*0.4); }
            ggml_get_type_traits(types[t])->from_float_ref(x,u,n);
            ggml_get_type_traits_cpu(traits->vec_dot_type)->from_float(y,v,n);
            plain[t](n,&a,0,u,0,v,0,1);
            dotprod=false;traits->vec_dot(n,&b,0,u,0,v,0,1);
            dotprod=accelerated;traits->vec_dot(n,&c,0,u,0,v,0,1);
            assert(isfinite(a) && isfinite(c) && a==b && fabsf(a-c)<.001f);
            error=fmaxf(error,fabsf(a-c));
        }
        printf("%s: 256 vectors, max error %.9f\n",ggml_get_type_traits(types[t])->type_name,error);
    }
}
