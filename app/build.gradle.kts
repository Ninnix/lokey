import java.util.Properties

plugins { id("com.android.application") }
val signingFile=rootProject.file(providers.gradleProperty("lokeySigningProperties").getOrElse(".local/signing/release.properties"))
val signing=Properties().apply { if(signingFile.isFile) signingFile.inputStream().use { load(it) } }
fun signingValue(name:String)=signing.getProperty(name)?.takeIf { it.isNotBlank() }
    ?: error("Missing $name in release signing properties")
val checkReleaseSigning=tasks.register("checkReleaseSigning") {
    doLast { check(signingFile.isFile) { "Release signing is not configured. Run python3 tools/setup-signing.py or set -PlokeySigningProperties=/path/to/release.properties." } }
}
tasks.matching { it.name.matches(Regex("package(Play|GithubFull)Release(Bundle)?")) }.configureEach { dependsOn(checkReleaseSigning) }
val hexagonSdk=providers.gradleProperty("lokeyHexagonSdk").orNull
val dotprod=hexagonSdk==null && providers.gradleProperty("lokeyDotprod").getOrElse("true").toBoolean()
val runtimeRoot=rootProject.file(providers.gradleProperty("lokeyRuntimeRoot").getOrElse(".."))
val tinyTranslate=providers.gradleProperty("lokeyTinyTranslate").orNull ?: runtimeRoot.resolve("tinytranslate").absolutePath
val tinyAsr=providers.gradleProperty("lokeyTinyAsr").orNull
    ?: runtimeRoot.resolve("tinyasr").takeIf { it.resolve("Cargo.toml").isFile }?.absolutePath
val swipeAssets=layout.buildDirectory.dir("generated/swipeAssets")
val prepareSwipe=tasks.register<Exec>("prepareSwipe") {
    inputs.files(rootProject.file("tools/prepare-swipe.py"),file("src/main/assets/swipe-words/sources.json"))
    outputs.dir(swipeAssets)
    commandLine("python3",rootProject.file("tools/prepare-swipe.py"),"--output",swipeAssets.get().asFile)
}
val contextAssets=layout.buildDirectory.dir("generated/contextAssets")
val prepareContext=tasks.register<Exec>("prepareContext") {
    dependsOn(prepareSwipe)
    inputs.files(rootProject.file("tools/prepare-context.py"),file("src/main/assets/context/sources.json"))
    inputs.dir(file("src/main/assets/languages"));inputs.dir(swipeAssets)
    outputs.dir(contextAssets)
    commandLine("python3",rootProject.file("tools/prepare-context.py"),"--output",contextAssets.get().asFile,"--vocabulary",swipeAssets.get().asFile)
}
val hexagonOutput=layout.buildDirectory.dir("generated/hexagon/jniLibs")
val runtimeCredits=tasks.register<Copy>("prepareRuntimeCredits") {
    from(rootProject.file("runtimes.json"))
    into(layout.buildDirectory.dir("generated/runtimeCredits"))
}
val privacyAssets=layout.buildDirectory.dir("generated/notices")
val privacyPolicy=tasks.register("prepareAppNotices") {
    val source=rootProject.file("docs/PRIVACY.md")
    val license=rootProject.file("LICENSE")
    inputs.files(source,license);outputs.dir(privacyAssets)
    doLast {
        val output=privacyAssets.get().asFile.apply { mkdirs() }
        output.resolve("privacy-policy.txt").writeText(source.readText().removePrefix("# ").replace("`","").replace("**",""))
        val licenses=output.resolve("licenses").apply { mkdirs() }
        license.copyTo(licenses.resolve("lokey.txt"),overwrite=true)
    }
}
tasks.matching { it.name=="preBuild" }.configureEach { dependsOn(runtimeCredits,privacyPolicy,prepareSwipe,prepareContext) }
android {
    buildFeatures { buildConfig=true }
    namespace = "org.lokey.app"
    sourceSets["main"].assets.directories += listOf(
        layout.buildDirectory.dir("generated/runtimeCredits"),privacyAssets,swipeAssets,contextAssets
    ).map { it.get().asFile.path }
    compileSdk = 37
    flavorDimensions += "distribution"
    productFlavors {
        create("play") { dimension="distribution" }
        create("githubFull") { dimension="distribution" }
    }
    ndkVersion = "28.2.13676358"
    providers.gradleProperty("lokeyNdkPath").orNull?.let { ndkPath = it }
    defaultConfig {
        applicationId = "org.lokey.app"
        minSdk = 28
        targetSdk = 37
        versionCode = 19
        versionName = "0.1.18"
        testInstrumentationRunner = "org.lokey.app.KeyboardTest"
        buildConfigField("boolean","DOTPROD",dotprod.toString())
        buildConfigField("boolean","TINY_ASR",(tinyAsr!=null).toString())
        // Lokey ships only the ARM64 inference runtimes.
        //noinspection ChromeOsAbiSupport
        ndk { abiFilters += "arm64-v8a" }
        externalNativeBuild { cmake {
            arguments += listOf("-DANDROID_STL=c++_static", "-DCMAKE_BUILD_TYPE=Release",
                "-DCMAKE_JOB_POOLS=compile=4", "-DCMAKE_JOB_POOL_COMPILE=compile")
            providers.gradleProperty("lokeyRuntimeRoot").orNull?.let { arguments += "-DLOKEY_RUNTIME_ROOT=$it" }
            arguments += "-DLOKEY_TINYTRANSLATE="+rootProject.file(tinyTranslate).absolutePath
            tinyAsr?.let { arguments += "-DLOKEY_TINYASR="+rootProject.file(it).absolutePath }
            targets += "lokey"
            if(hexagonSdk!=null) {
                arguments += listOf("-DLOKEY_HEXAGON=ON","-DHEXAGON_SDK_ROOT=$hexagonSdk","-DPREBUILT_LIB_DIR=android_aarch64",
                    "-DLOKEY_HTP_OUTPUT=${hexagonOutput.get().asFile}/arm64-v8a")
                providers.gradleProperty("lokeyHexagonLibs").orNull?.let { arguments += "-DLOKEY_HTP_LIB_DIR=$it" }
            }
        } }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    externalNativeBuild { cmake { path = file("src/main/c/CMakeLists.txt"); version = "3.31.6" } }
    signingConfigs {
        if(signingFile.isFile) create("release") {
            storeFile=rootProject.file(signingValue("storeFile"))
            storePassword=signingValue("storePassword")
            keyAlias=signingValue("keyAlias")
            keyPassword=signingValue("keyPassword")
            storeType="PKCS12"
        }
    }
    buildTypes { release {
        optimization { enable = true }
        if(signingFile.isFile) signingConfig=signingConfigs.getByName("release")
    } }
    if(hexagonSdk!=null) {
        sourceSets["main"].jniLibs.directories += hexagonOutput.get().asFile.path
        packaging.jniLibs { useLegacyPackaging=true;keepDebugSymbols.add("**/libggml-htp-*.so") }
    }
}
// Hexagon builds keep a single library for the DSP kernels.
dependencies { if(dotprod) implementation(project(":native-dotprod")) }
if(hexagonSdk!=null) for(variant in listOf("PlayDebug","PlayRelease","GithubFullDebug","GithubFullRelease")) {
    tasks.matching { it.name=="merge${variant}JniLibFolders" }.configureEach { dependsOn("externalNativeBuild$variant") }
}
