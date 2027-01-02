# Building Lokey

Commands and repository paths below are relative to the repository root.

## Get the source

Keep the app and its pinned runtimes beside each other. If a pinned commit
exists only locally, use the existing checkout for that runtime and skip its
clone command. Run the following from the parent directory.

```sh
git clone https://github.com/Ninnix/lokey.git
git clone --filter=blob:none https://github.com/Loina-AI/loina-core.git
git -C loina-core checkout e6dae01b642a81e732f1a0aeb4190d1d3733cf0f
git clone --filter=blob:none https://github.com/Loina-AI/llama.cpp.git
git -C llama.cpp checkout f74878cc370328c0e3696b60c0ae799f6fc804d7
git clone --filter=blob:none https://github.com/Loina-AI/whisper.cpp.git
git -C whisper.cpp checkout c700fb6849f940ffc334899e34adf951f03bfa7b
git clone --filter=blob:none --sparse https://github.com/dkaraush/tinytranslate.git
git -C tinytranslate sparse-checkout set src include
git -C tinytranslate checkout 7a5531ca12c0712394664dd7dc9f94d888c9a6c5
cd lokey
```

Use the revisions in `runtimes.json` when updating this checkout. The remaining
commands run from the app repository root.

## Build

Use JDK 17+, Android SDK 37, NDK 28.2.13676358, and CMake 3.31.6. Gradle downloads the Android build tooling and Kotlin standard library. Runtime model files are optional and are not bundled into the APK. Application native sources are in `app/src/main/c/lokey.c`; the external inference libraries retain their own implementation languages and are accessed through C APIs.

Python 3 and curl prepare pinned public dictionaries and small word-context
tables during `preBuild`. Sources and checksums are in
`app/src/main/assets/swipe-words/sources.json` and `context/sources.json`; caches
are `.local/swipe-words` and `.local/context`.
The larger dictionaries support swipe and typing without a downloaded text model.
The context tables are pruned public bigram/trigram counts, bundled in the APK;
they do not download or learn from user typing at runtime.

Inference dependencies:

- [loina-core](https://github.com/Loina-AI/loina-core)
- [llama.cpp](https://github.com/Loina-AI/llama.cpp)
- [whisper.cpp](https://github.com/Loina-AI/whisper.cpp) for Parakeet and Cohere Transcribe 2 Nano
- [TinyASR](#tinyasr) for modular CPU dictation
- [TinyTranslate](https://github.com/dkaraush/tinytranslate) for CPU translation

Runtime revisions are pinned in [runtimes.json](../runtimes.json).
TinyTranslate is the only translation runtime. Put Cargo on the Gradle
process’s PATH. The sparse checkout above excludes all language weights.
Set `-PlokeyTinyTranslate=/path/to/tinytranslate` to use a different checkout.
CMake builds its C API offline as a Rust static library for Android ARM64.

```
rustup target add aarch64-linux-android
./gradlew :app:assemblePlayDebug :app:assemblePlayDebugAndroidTest
```

CPU builds ship a single `liblokey.so`. CMake also compiles GGML's ARM
quantization routines with `-march=armv8-a+dotprod` and keeps only the
Q4_K, Q5_K, Q6_K and Q8_0 vector products from this copy. The linker
routes calls through [cpu.c](../app/src/main/c/cpu.c), which checks
[Android hardware capabilities](https://developer.android.com/ndk/guides/cpu-features)
for ASIMDDP at load time. Other CPUs use the original functions. This
keeps GGML's baseline weight layout for both prefill and incremental
decoding. Enabling dot product across the entire backend also changed
weight repacking and caused different scores on the same prompt.

Hexagon builds use the same dispatch for work assigned to the CPU,
including CPU fallback. Set
`-PlokeyDotprod=false` for a portable CPU comparison. Run the
`nativelibrary` instrumentation mode to verify dispatch and
`phrasecpu` to [compare predictions and timing](TESTING.md#model-correctness).
When updating the pinned GGML revision, verify these four C symbols
and their signatures.

For another runtime location, add `-PlokeyRuntimeRoot=/path/to/parent`. For a separately installed NDK, add `-PlokeyNdkPath=/path/to/ndk`.

### TinyASR

Gradle includes TinyASR when it finds `tinyasr/Cargo.toml` beside the other
runtimes. For a separate checkout, pass `-PlokeyTinyAsr=/path/to/tinyasr`.
Builds without that checkout keep the other three speech backends.
Both Rust libraries use the same Android target.
The [pinned runtime](https://github.com/dkaraush/tinyasr/tree/c2e03f26442ab2e4b9e14c3919a85eede2f86d84)
uses Rust 2024 and has no Cargo dependencies. A sparse checkout avoids the model files.

```sh
git clone --filter=blob:none --sparse https://github.com/dkaraush/tinyasr.git ../tinyasr
git -C ../tinyasr sparse-checkout set src include
git -C ../tinyasr checkout c2e03f26442ab2e4b9e14c3919a85eede2f86d84
rustup target add aarch64-linux-android
./gradlew :app:assemblePlayDebug :app:assemblePlayDebugAndroidTest
```

CMake builds the release static library offline with `--features c-api`
under the ABI build directory in `cargo/aarch64-linux-android/release`.
The NDK links it into `liblokey.so`. The bridge calls the v10 C API and
TinyLID. The runtime chooses ARM kernels at run time, including i8mm and
dot product on supporting CPUs. The Hexagon build option still applies to
the other runtimes. See the [OnePlus benchmark](TINYASR-BENCHMARK.md) for
the device tests and replay procedure.

The [TinyTranslate benchmark](TINYTRANSLATE-BENCHMARK.md#reproduction)
stages test fixtures separately from user downloads. To regenerate the
118 pack checksums after a runtime update, use a checkout with the matching
`models/` files and run `python3 tools/prepare-tinytranslate.py ../tinytranslate`.
The manifest is tracked. Normal builds need no weights.

For a Hexagon-enabled APK, install Qualcomm Hexagon SDK 6.7.0.0 (tools 21.0.04) and add `-PlokeyHexagonSdk=/path/to/6.7.0.0`. The build compiles and packages DSP kernels for v73, v75, v79, v81, and v85. An optional `-PlokeyHexagonLibs=/path/to/prebuilt/kernels` reuses kernels built from the same pinned llama.cpp revision. CPU-only builds do not need the SDK. The OnePlus test APK packages v81.

In Hexagon-enabled builds, Gemma 3 and Qwen3.5 Base text prediction use Hexagon when available, in balanced power mode. Qwen ASR runs its audio encoder and decoder on Hexagon. Parakeet and Cohere use Hexagon for supported operations and schedule the rest on CPU. Automatic backend selection retries on CPU if initialization fails. Translation runs on CPU. `Native.textBackend()` and `Native.speechBackend()` report the active paths. See `artifacts/oneplus15-npu-support-summary.json` for measured performance and parity limits.

On v81, Gemma 3 briefly polls the DSP queue during prompt evaluation and
the first three search steps. The [prediction measurements](PREDICTION-RUNTIME.md)
cover latency and CPU time. Set `GGML_HEXAGON_OPPOLL=0` before starting a
native probe to use the original blocking wait. The pinned Hexagon runtime
treats any nonzero value as continuous polling for the whole process.

Install `app/build/outputs/apk/play/debug/app-play-debug.apk`. Open Lokey, enable it in Android settings, then choose it as your keyboard. Allow microphone access from Models. The Try it tab contains an editor.

## Distributions

The commands above build Google Play. Use the following for GitHub Full,
which includes the optional [Screen context](SCREEN-CONTEXT.md) service.

```sh
./gradlew :app:assembleGithubFullDebug :app:assembleGithubFullDebugAndroidTest
```

The APK is `app/build/outputs/apk/githubFull/debug/app-githubFull-debug.apk`.
Both distributions keep the existing application ID for updates. Use a test
profile or separate application ID for side-by-side testing.

## Release builds

See [RELEASING.md](RELEASING.md) for local upload-key setup and signed APK/AAB builds. Release builds require signing credentials; debug builds do not. The privacy policy asset is generated from `docs/PRIVACY.md` during every build.
