plugins { id("com.android.library") }
val runtimeRoot=rootProject.file(providers.gradleProperty("lokeyRuntimeRoot").getOrElse(".."))
val tinyTranslate=providers.gradleProperty("lokeyTinyTranslate").orNull ?: runtimeRoot.resolve("tinytranslate").absolutePath
val tinyAsr=providers.gradleProperty("lokeyTinyAsr").orNull
    ?: runtimeRoot.resolve("tinyasr").takeIf { it.resolve("Cargo.toml").isFile }?.absolutePath
android {
    namespace="org.lokey.dotprod"
    compileSdk=37
    ndkVersion="28.2.13676358"
    providers.gradleProperty("lokeyNdkPath").orNull?.let { ndkPath=it }
    defaultConfig {
        minSdk=28
        ndk { abiFilters += "arm64-v8a" }
        externalNativeBuild { cmake {
            arguments += listOf("-DANDROID_STL=c++_static","-DCMAKE_BUILD_TYPE=Release",
                "-DCMAKE_JOB_POOLS=compile=4","-DCMAKE_JOB_POOL_COMPILE=compile",
                "-DGGML_CPU_ARM_ARCH=armv8-a+dotprod+fp16","-DLOKEY_DOTPROD=ON",
                "-DLOKEY_TINYTRANSLATE="+rootProject.file(tinyTranslate).absolutePath)
            tinyAsr?.let { arguments += "-DLOKEY_TINYASR="+rootProject.file(it).absolutePath }
            providers.gradleProperty("lokeyRuntimeRoot").orNull?.let { arguments += "-DLOKEY_RUNTIME_ROOT=$it" }
            targets += listOf("lokey","lokey-cpu")
        } }
    }
    externalNativeBuild { cmake { path=file("../app/src/main/c/CMakeLists.txt");version="3.31.6" } }
}
