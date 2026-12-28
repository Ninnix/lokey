#include <jni.h>
#include <sys/auxv.h>
#include <asm/hwcap.h>

JNIEXPORT jboolean JNICALL Java_org_lokey_app_Native_dotprod(JNIEnv *env,jobject self) {
    (void)env;(void)self;
    const unsigned long required=HWCAP_ASIMDDP|HWCAP_FPHP|HWCAP_ASIMDHP;
    return (getauxval(AT_HWCAP)&required)==required;
}
