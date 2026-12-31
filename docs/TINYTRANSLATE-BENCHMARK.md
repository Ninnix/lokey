# TinyTranslate, LFM and Qwen on the OnePlus 15

31 December 2026 · [Raw results](benchmarks/tinytranslate/raw.json.gz) · [Scores](benchmarks/tinytranslate/summary.json) · [Pack manifest](benchmarks/tinytranslate/packs.json) · [Android checks](benchmarks/tinytranslate/android.json)

## Decision

**TinyTranslate won this translation comparison.** Across 120 matched messages, it scored 59.60 chrF2, compared with 49.41 for Qwen and 47.32 for LFM. For English and Italian it returned a warm translation in 30 ms at the median and 55 ms at p95. Its median peak memory was less than half that of either alternative.

Use TinyTranslate with four CPU threads and beam four when the user has both language packs. Keep the existing text models for prediction, correction and translation without packs. They cost no additional download for people who already have one. More directions still need native-speaker review. This test measured 13 of the 39 catalog languages.

After the comparison, Lokey made TinyTranslate the default translator. Users can download the missing direction in the translation bar or in Models. A complete pack set takes priority over LFM or Qwen. The benchmark fixtures are isolated from those downloads. No speech models or text models were removed.

## Which language gets translated

Lokey starts a translation draft with the user's selected language. If no language is saved, Lokey uses its existing device-language fallback. The keyboard displays both languages. Tap the source to override it for this draft or tap the target to change the saved destination. Choosing the other side’s language reverses the direction. Switching language cancels any current request. Both languages participate in cache lookup.

TinyTranslate loads the selected source vocabulary and encoder, the destination vocabulary and decoder, and the common core. LFM and Qwen receive the same pair by name in their translation prompts. Neither a layout change nor words from another language can override the selected source.

In the 48 bilingual cases the old dictionary heuristic classified 47 sources correctly. It called “Apri una pull request su GitHub per il ramo tiny-asr.” English. With Italian selected, all three returned “Open a pull request on GitHub for the tiny-asr branch.” In a separate replay of the old behavior, LFM gave the same answers and Qwen changed this one to “Please submit a pull request on GitHub for the tiny-asr branch.” Qwen scored 59.62 with the heuristic and 59.88 with the explicit source. This small difference gives little evidence of a general quality effect. The explicit choice makes the direction predictable, including for pasted text.

## Quality

Mean sentence chrF2 on a 0–100 scale, higher is better. The bilingual group contains 12 keyboard messages and 12 FLORES sentences in each direction.

| Inputs | Count | TinyTranslate | LFM 2.5 350M | Qwen 3.5 0.8B |
| --- | ---: | ---: | ---: | ---: |
| All | 120 | **59.60** | 47.32 | 49.41 |
| English ↔ Italian | 48 | **68.28** | 58.63 | 59.88 |
| Keyboard messages | 24 | **80.94** | 69.03 | 73.03 |
| English ↔ Italian FLORES | 24 | **55.63** | 48.23 | 46.72 |
| Other FLORES directions | 72 | **53.82** | 39.78 | 42.44 |
| Only inputs with three complete outputs | 117 | **59.67** | 48.22 | 50.68 |

The mean difference versus Qwen was +10.19 points (paired 95% bootstrap interval +7.21 to +13.34). Against LFM it was +12.28 (+9.17 to +15.37). Qwen exhausted its 512-token generation limit twice into Maltese and once into Filipino. These attempts scored zero. The last row shows how much those three inputs influenced the ranking. Qwen copied three inputs verbatim, LFM copied one and TinyTranslate copied none. No bilingual output changed across the three timing passes for any model.

### What the scores miss

* On “I'm running late. Start without me!” TinyTranslate returned “Sono in ritardo. Inizia senza di me!” Qwen added “Non” and reversed the instruction. LFM rendered the first sentence as “Vieni lontano.”
* LFM changed Marco's Friday meeting to Thursday while preserving his name and the exact time. It passed all 22 literal checks, which shows why checking strings alone is insufficient.
* All three missed the idiom “Ci penso io.” TinyTranslate produced “I think about it.” The intended message was “I'll take care of it.”
* TinyTranslate passed 21 of the 22 literal checks. Its single miss converted 16:00 to the equivalent 4:00 p.m. Qwen passed 20, losing a line break and a question mark. The URL, email address, emoji and both AB codes survived with all three engines.

## Responsiveness and memory

Times in milliseconds are median / p95. Cold includes loading the model and translating the first message. The cold inputs were short keyboard messages, so cold and mixed-length warm times are not directly comparable. The six cold observations make cold p95 the slowest observed start. The user also waits for Lokey’s 600 ms typing pause.

| CPU, four threads | Load | Cold | Warm, all 138 | Warm, keyboard only | First visible, warm |
| --- | ---: | ---: | ---: | ---: | ---: |
| TinyTranslate | 65.8 / 68.6 | 97.3 / 123.8 | **30.4 / 55.0** | 20.5 / 47.3 | 30.4 / 55.0 |
| LFM | 90.8 / 130.9 | 654.1 / 741.2 | 667.1 / 1,039.2 | 538.3 / 865.4 | 490.4 / 647.2 |
| Qwen | 317.2 / 521.7 | 1,615.7 / 1,761.2 | 1,621.7 / 2,300.5 | 1,165.2 / 2,065.6 | 987.5 / 1,226.3 |

Median process PSS in MiB across six bilingual batches. Retained memory includes a loaded translator. Android may reclaim unrelated pages between baseline and release.

| Model | Baseline | Sampled peak | Retained | After release |
| --- | ---: | ---: | ---: | ---: |
| TinyTranslate | 100.0 | **171.2** | **131.8** | 56.5 |
| LFM | 100.2 | 395.1 | 350.3 | 59.4 |
| Qwen | 100.5 | 763.0 | 717.6 | 59.4 |

One batch per direction with narrower beams gave 67.27 chrF2 at beam one (20.4 / 34.0 ms warm) and 68.00 at beam two (23.9 / 39.5 ms). Beam one dropped the euro sign. Beam four had the highest observed bilingual score, 68.28. The small gap to beam two and the single diagnostic pass leave room for a different choice on slower phones.

Android reported thermal status 0 at all sampled boundaries. Median skin-temperature changes per 24-message bilingual batch were −0.11 °C for TinyTranslate, +0.58 °C for LFM and +1.40 °C for Qwen. Batch durations differ. These readings cannot establish energy consumption. No joules or battery-life advantage are claimed.

The first English batch for each model started awake. The phone entered Doze during the Qwen batch. Restricting the estimate to batches starting and ending in Doze gives warm medians of 30.0, 658.8 and 1,557.5 ms respectively. The host runner was interrupted during the first Italian Qwen batch. All 24 timed rows were recovered from the completed device run and validated against the input plan. Its delayed final temperature is flagged in the archive and excluded from temperature changes.

## Footprint and coverage

| Files | Count | Compressed download or GGUF size | Installed bytes |
| --- | ---: | ---: | ---: |
| TinyTranslate English → Italian | 5 | 46,683,482 | 52,995,813 |
| TinyTranslate English ↔ Italian | 7 | 61,182,825 | 69,558,296 |
| TinyTranslate all 13 test languages, both ways | 40 | 257,219,734 | 295,976,656 |
| LFM | 1 | 229,312,224 | 229,312,224 |
| Qwen | 1 | 532,517,120 | 532,517,120 |

Reversing the first direction needs only the Italian encoder and English decoder. The core and vocabulary files are reused. The runner verifies compressed files against the pinned Git tree and compares SHA-256 on the phone before transferring decompressed files over ADB. The table counts the compressed file contents without protocol overhead.

Before the download UI was added, the two matched TinyASR-enabled ARM64 debug APKs measured 42,919,991 bytes without TinyTranslate and 43,284,527 with it. The difference is **364,536 bytes**. Both exclude model weights. These are isolated debug builds with the same Hexagon libraries.

The [pinned catalog](https://github.com/dkaraush/tinytranslate/blob/7a5531ca12c0712394664dd7dc9f94d888c9a6c5/models/models.json) and file tree contain a vocabulary, input and output pack for **39 of 39** Lokey languages, including Maltese and Filipino (pack code `tl`). This is file availability. The 26 languages without measured translations are Bulgarian, Croatian, Czech, Danish, Dutch, Estonian, Finnish, Greek, Hindi, Hungarian, Indonesian, Latvian, Lithuanian, Macedonian, Malay, Persian, Polish, Romanian, Russian, Slovak, Slovenian, Swedish, Thai, Turkish, Ukrainian and Vietnamese.

## Scores by direction

TinyTranslate had the highest score in 22 of 26 directions. Each direction outside Italian ↔ English has only three examples. A single phrase, spelling choice or writing system can change those rankings. Chinese references use Simplified Chinese and Cantonese references use Traditional characters. The scorer does no script conversion.

| Direction | Cases | TinyTranslate | LFM | Qwen |
| --- | ---: | ---: | ---: | ---: |
| ar → en | 3 | **62.30** | 56.86 | 55.06 |
| de → en | 3 | **66.80** | 54.85 | 55.06 |
| en → ar | 3 | **45.74** | 36.43 | 29.72 |
| en → de | 3 | **71.62** | 56.93 | 54.50 |
| en → es | 3 | **47.21** | 41.47 | 44.37 |
| en → fil | 3 | **59.50** | 26.46 | 24.09 |
| en → fr | 3 | **65.40** | 42.52 | 63.02 |
| en → it | 24 | **66.83** | 53.84 | 55.33 |
| en → ja | 3 | **31.62** | 24.62 | 27.03 |
| en → ko | 3 | 21.72 | **24.48** | 15.98 |
| en → mt | 3 | **55.55** | 12.08 | 8.75 |
| en → pt | 3 | **64.78** | 59.58 | 55.98 |
| en → yue | 3 | **25.12** | 4.63 | 21.87 |
| en → zh | 3 | **56.25** | 19.99 | 38.29 |
| es → en | 3 | 60.38 | **61.19** | 52.02 |
| fil → en | 3 | **56.45** | 39.88 | 42.71 |
| fr → en | 3 | **50.81** | 47.95 | 50.73 |
| fr → it | 3 | **63.81** | 61.37 | 55.09 |
| it → en | 24 | **69.74** | 63.42 | 64.43 |
| it → fr | 3 | **56.56** | 49.34 | 48.26 |
| ja → en | 3 | 45.43 | 36.27 | **45.74** |
| ko → en | 3 | **61.41** | 50.54 | 55.10 |
| mt → en | 3 | **57.67** | 21.52 | 22.44 |
| pt → en | 3 | **65.16** | 41.14 | 54.46 |
| yue → en | 3 | 44.05 | 33.94 | **46.62** |
| zh → en | 3 | **56.24** | 50.72 | 51.56 |

## How to read these measurements

The device was an Android 17 OnePlus 15 (CPH2747, SM8850). All three engines ran on CPU with four threads in the same side-by-side debug APK. LFM 2.5 350M and Qwen 3.5 0.8B used Lokey’s existing Q4_K_M GGUF models, chat prompts, greedy decoding and 512-token cap. [TinyTranslate 0.2.0](https://github.com/dkaraush/tinytranslate/tree/7a5531ca12c0712394664dd7dc9f94d888c9a6c5) ran through its streaming C API with plain text, default controls and beam width four. The ARM64 build links both Rust libraries statically. The combined build disables cross-crate LTO to let the linker share the Rust standard library.

The test used 24 [keyboard messages](benchmarks/tinytranslate/messages.json) and 96 sentences from [FLORES-200 devtest](https://github.com/facebookresearch/flores/blob/main/flores200/README.md). Twelve FLORES cases for English, French and Italian reuse Lokey’s earlier held-out sampling IDs. The runner selects the remaining examples using a fixed seed and length limits. The bilingual group contains the 24 keyboard messages and 24 Italian–English FLORES sentences together (48/120 = 40%). The other 72 cases each exercise one of 24 additional directions. These small groups are useful for spotting failures and provide little evidence for individual language rankings.

Each engine received the same source text and requested language pair. The two general-purpose models received the source language in Lokey’s existing prompt. TinyTranslate requires a known source and target to open the corresponding packs. A separate Italian–English run used Lokey’s former source heuristic for LFM and Qwen. The benchmark excludes the app’s 600 ms input debounce, source identification, result cache and editor rendering. Only source text and pair identifiers go to the test APK. The reference translations stay on the host.

Higher chrF2 means more character overlap with a single reference. For each sentence the scorer applies NFC, removes whitespace, preserves case, averages character n-gram precision and recall over orders 1–6 available on both sides, then calculates F2. Empty outputs score zero. Tables use the unweighted mean of sentence scores on the first pass. Scores reward reference-like phrasing and can miss changed meaning. Checks on 22 keyboard messages look for expected literal strings, punctuation, newlines or a negation pattern. They do not prove semantic correctness. The paired interval resamples the 120 prompts with replacement 3,000 times and reports the 2.5th and 97.5th percentiles. This describes sample variability for these prompts on this device.

Each timed bilingual batch starts a new instrumentation process for one direction, model and repetition. Order rotates across three rounds. Cold time adds model load and the first translation (six samples per model). Files may already be in the OS cache. The other 138 calls per model give the warm median and nearest-rank p95. First visible time uses the first nonblank partial or the final answer when the model finishes before the 60 ms partial update interval. Direction changes require another TinyTranslate load. This prototype releases the previous translator and reloads the shared core. LFM and Qwen can change directions with a prompt.

Memory is app process PSS in MiB, sampled about every 80 ms and read again before release. Short peaks can be missed. The baseline includes the app, language detector and instrumentation. Runs start only at Android thermal status 0, with skin below 34 °C, battery below 35 °C and max reported CPU below 50 °C. These are entry conditions. The runner records temperatures and wake state before and after each batch.

## Integration checks

The full run used explicit pairs before the keyboard source picker was added. The updated APK has the same native library byte for byte. All 12 smoke outputs matched after rebuilding. In the isolated OnePlus install, Android checks exercised both buttons, language search, rejection of a same-language request, a source change with identical text and target, and switching between LFM and Qwen. TinyTranslate handled Italian → English → Italian → English with neither GGUF available to the test. The cancellation check interrupted a streaming translation, rejected the stale request, translated a fresh message, protected an in-use translator from eviction and released it afterward. TinyASR switching and cancellation, localization and model policy checks passed in the combined build.

Instrumentation constructed the translation controls directly and rendered the English (Auto) → Italian bar at 360 dp. The Models screen and credits checks passed after unlocking the phone. The active keyboard remained the production installation, so the separate test keyboard did not run the live host-editor test (`translationui`).

After TinyTranslate became the default, the OnePlus installation test verified the download manager with preloaded compressed files. The first direction installed five files. A second run reused all installed files with no downloads. Reversing it installed two. The shared files kept their timestamps. The tests also exercised cancellation, removal of an isolated copy, and a return to the text model. The [Android checks](benchmarks/tinytranslate/android.json) include a `default_build` section for this later build. Its 43,284,676-byte debug APK has the same native library as the benchmark and includes the pack manifest and license. The reported timing distributions remain the original matched trials.

## Reproduction

Use an isolated, debuggable ARM64 build with [Lokey’s pinned runtimes](BUILD.md#tinyasr) and both curated text models installed. Use the same APK for every measurement. Instrumentation selects each model explicitly. Staging writes to a separate test directory and has no effect on keyboard downloads. The commands below use the original [FLORES-200 dataset](https://github.com/facebookresearch/flores/blob/main/flores200/README.md#download) and Python 3.10 or later. The dataset stays on the host. The scripts do not install Python dependencies.

```sh
git clone --filter=blob:none --sparse https://github.com/dkaraush/tinytranslate.git ../tinytranslate
git -C ../tinytranslate checkout 7a5531ca12c0712394664dd7dc9f94d888c9a6c5
{
    printf '%s\n' /src/ /include/ '/Cargo*' /LICENSE /models/models.json /models/core.ttpack.gz
    printf '/models/%s*.ttpack.gz\n' en it fr de es zh ja ar pt ko mt tl yue
} | git -C ../tinytranslate sparse-checkout set --no-cone --stdin
cat > /tmp/lokey-translation.init.gradle <<'GRADLE'
gradle.beforeProject { p ->
    if (p.path == ':app') {
        p.pluginManager.withPlugin('com.android.application') {
            p.extensions.getByName('androidComponents').finalizeDsl { dsl ->
                dsl.defaultConfig.applicationIdSuffix = '.asrcheck'
            }
        }
    }
}
GRADLE
./gradlew -I /tmp/lokey-translation.init.gradle -PlokeyTinyAsr=../tinyasr -PlokeyTinyTranslate=../tinytranslate :app:assemblePlayDebug :app:assemblePlayDebugAndroidTest
```

Set `ANDROID_SERIAL` and `ANDROID_HOME`, install the debug and test APKs with ADB and install both curated models in the isolated app. The init script gives the debug app a separate ID. The measured APK also included [Hexagon libraries](BUILD.md#tinyasr) for other tasks. The thermal sensor parser is specific to the attached OnePlus. The runner writes its files under the test app’s private `files/translate-bench` directory. Only use the staged packs from the pinned checkout.

```sh
PACKAGE=org.lokey.app.asrcheck
dir=docs/benchmarks/tinytranslate
out=artifacts/translation-run
python3 tools/bench-translation.py prepare --out "$out" --flores /path/to/flores200_dataset.tar.gz
python3 tools/score-translation.py "$out" --archive "$dir/raw.json.gz"
python3 tools/bench-translation.py stage --out "$out" --package "$PACKAGE" --runtime ../tinytranslate
for suite in smoke paired breadth beam auto; do
    python3 tools/bench-translation.py "$suite" --out "$out" --package "$PACKAGE" || break
done
python3 tools/score-translation.py "$out" --archive "$out/raw.json.gz"
```

Only the first two Python commands are needed for offline rescoring of the archived results. FLORES source and reference sentences are reconstructed from the original split. The archive stores model outputs and timings. The scorer reconstructs and checks each input plan against its SHA-256 digest. Results for the authored messages can be inspected with their IDs in [messages.json](benchmarks/tinytranslate/messages.json), numbered from zero. The archive includes 852 timed translations in 47 batches, including smoke tests, repetitions and diagnostics. Use a fresh output directory for a new build. If the archive argument already exists the scorer reads it. The runner checks the hash of each input plan when resuming an interrupted run.

| Input | SHA-256 |
| --- | --- |
| FLORES-200 archive | `b8b0b76783024b85797e5cc75064eb83fc5288b41e9654dabc7be6ae944011f6` |
| LFM 2.5 350M Q4_K_M | `7e6f72643caafc9a68256686638c4d7916f2cec76d1df478d4c3ddcd95a6aed4` |
| Qwen 3.5 0.8B Q4_K_M | `bd258782e35f7f458f8aced1adc053e6e92e89bc735ba3be89d38a06121dc517` |
| Instrumented target APK | `c49885fc4370e17c7af4bbdd304d491c2a1b309dffda99233da14833d6c53f43` |
| Updated keyboard test APK | `e900319a3496522380155098ed73e053192efb7574f3c78abbdefe02d23ac479` |
