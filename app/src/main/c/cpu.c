#include <jni.h>
#include <stdbool.h>
#include <sys/auxv.h>
#include <asm/hwcap.h>

static bool dotprod;

#ifdef LOKEY_DOTPROD
#include "ggml-cpu.h"

// This translation unit always uses baseline instructions, including the probe.
__attribute__((constructor)) static void cpu_init(void) {
    dotprod=(getauxval(AT_HWCAP)&HWCAP_ASIMDDP)!=0;
}

typedef __typeof__(*(ggml_vec_dot_t)0) vec_dot;
#define DISPATCH(name) \
    extern vec_dot __real_ggml_vec_dot_##name, dot_##name; \
    __attribute__((visibility("hidden"))) \
    void __wrap_ggml_vec_dot_##name(int n,float *s,size_t bs,const void *x,size_t bx, \
                                    const void *y,size_t by,int rows) { \
        vec_dot *fn=dotprod?dot_##name:__real_ggml_vec_dot_##name; \
        fn(n,s,bs,x,bx,y,by,rows); \
    }

DISPATCH(q4_K_q8_K)
DISPATCH(q5_K_q8_K)
DISPATCH(q6_K_q8_K)
DISPATCH(q8_0_q8_0)
#endif

JNIEXPORT jboolean JNICALL Java_org_lokey_app_Native_dotprod(JNIEnv *env,jobject self) {
    (void)env;(void)self;
    return dotprod;
}
