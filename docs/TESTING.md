# Testing Lokey

Run commands from the repository root. Use a dedicated test editor and synthetic
text; keyboard injection tests must not target a private conversation.

## Build and device runner

```sh
./gradlew :app:assemblePlayDebug :app:assemblePlayDebugAndroidTest
python3 tools/test-device.py --serial SERIAL --label check --install-tests \
  interaction customizationui modelui
```

For GitHub Full replace `PlayDebug` with `GithubFullDebug` in both Gradle
tasks and add `--flavor githubFull` to the runner. Run `screencontext` on
each flavor. See [Screen context](SCREEN-CONTEXT.md) for model fixtures and
budget comparisons. The [personalization checks](SCREEN-PERSONALIZATION.md)
compare all four combinations of Screen context and Learn from typing
in an isolated app with synthetic profiles. The [prediction response checks](PREDICTION-RESPONSE.md)
measure interrupted searches, first phrase delivery and swipe accuracy.

Install the app APK separately before running the tests. The runner installs
only its instrumentation APK when `--install-tests` is given; it does not
replace models or clear app storage. Inference checks are serialized per phone.
The original keyboard layout is restored after the run.

## Fast typing across keyboards

The standalone benchmark runs an editor in a separate process from the keyboard
and injects touchscreen down/up events at the centers of accessibility keys.
It never uses `input text`, which bypasses keyboard processing. Install the
benchmark and leave the phone unlocked:

```sh
./gradlew :typing-benchmark:assembleDebug
adb install -r tools/typing-benchmark/build/outputs/apk/debug/typing-benchmark-debug.apk
python3 tools/bench-typing.py --serial SERIAL --label typing --intervals 80 40 24
python3 tools/bench-typing.py --serial SERIAL --label typing-bursts --intervals 120 40 24 12
python3 tools/bench-typing.py --serial SERIAL --label typing-terminal --terminal
python3 tools/bench-typing.py --serial SERIAL --label typing-slow --read-delay-ms 4
```

The default intervals offer 150, 300 and 500 WPM using five characters per word;
120 and 12 ms extend the replay to 100 and 1,000 offered WPM. Each
round types the same pangram and presses Backspace eight times. One warmup round
precedes three measured rounds. The runner waits three seconds after each replay
for queued edits to finish. Results include the actual and expected text,
matched edit states, latency percentiles, editor-read counts and injection
lateness. `latency_*` runs from the scheduled finger release to the editor's text
change; `delivery_*` starts when the release is actually submitted. Changes
received before release count as zero. These measure text delivery rather than
display scanout or prediction quality. A late injector inflates scheduled latency;
inspect both metrics and injection lateness. Compare correctness
as well as latency. The report's `passed` flag means the harness completed;
per-round `correct` records the text and deletion result, ignoring case.

The default `--injector direct` requires Android 12 or later. Its shell helper
submits touchscreen events to Android's input manager without waiting for window
transactions after each tap. `--injector uiautomation` preserves the older mode
and supports earlier Android versions. Android's two-argument UiAutomation
injection method synchronizes window transactions before Down and after Up even
with `sync=false`; that wait can limit the replay rate. Each report records the
injector and the p95 duration of release submission (`injection_up_p95_ms`).
Compare builds using the same injector and do not interpret a large scheduled
latency as entirely time spent processing an already submitted key.

`--terminal` implements Termux's raw input contract: committed text is forwarded,
the local editable buffer stays empty, and deletion uses character deletion or
key events. `--read-delay-ms` adds a fixed delay to each editor read to expose
blocking work; this is a controlled stress test rather than a measurement of a
specific host app. Neither test opens an SSH session.

The runner recognizes LoKey, Gboard and SwiftKey Beta, reports their installed
versions, and restores the selected input method after each test. For another
package, use `--keyboards swiftkey --ime PACKAGE/SERVICE`. The benchmark stops
if its editor loses focus. JSON reports and raw logs go in `artifacts/`.
Rotate the phone and pass `--orientation landscape` to require a landscape
run. Choose the keyboard's full-width or split layout before each comparison.
Use `--output-dir` to save test artifacts to another directory.
Use the same device, settings, model availability and workloads for before/after
comparisons; the runner does not normalize keyboard preferences.

The `fasttyping` instrumentation mode checks shared editor reads, clipping,
selection and mutation invalidation, local prediction scheduling/cancellation,
adaptive geometry freezing and flushing after cancelled touches,
and 300 overlapping thumb pairs with reverse
release order, including spaces and punctuation. It also checks that disabling
adaptation restores the original geometry. `fasttypingprofile` enables typing
features only in isolated `org.lokey.app.fasttyping*` test packages, leaving the
installed app's profile alone.
The terminal check uses the actual IME with a raw editor to verify zero ordinary
typing reads, Unicode backspace, Enter/arrows, Hangul and dead-key composition,
and cancellation of pending composition without deleting committed terminal text.

Ordinary letter bursts coalesce optional editor/suggestion refreshes over a
32 ms budget. Word boundaries, deletion, selections and composition bypass that
budget; text commits and pressed-key rendering keep their immediate paths.

The 2026-11-26 OnePlus 15 rerun is saved in `artifacts/throughput-summary.json`.
With direct injection, median per-round delivery p95 changed from 7 to 6 ms at
100/300 WPM, 10.5 to 11 ms at 500 WPM, and 27 to 22.5 ms at 1,000 WPM.
The 500 WPM latency result is effectively flat; editor reads fell from 109.5 to
94 per 52-action round. Gboard measured 7/6/8/13 ms and SwiftKey 18/10/10/16 ms
at those four speeds. LoKey's 500/1,000 WPM checks use six measured rounds;
other cells use three, with warmups excluded. All scored rounds were correct.
LoKey used an isolated QWERTY/English profile with swipe, adaptive keys,
autocorrect, learning, sound and haptics enabled, and no downloaded models.
Competitor settings stayed as installed. These short, one-phone English replays
do not establish prediction quality or a universal speed ranking; small timing
differences can be noise. Darchy's supplied results use a different editor and
input route and were not rerun as part of this comparison.

The 2026-11-17 OnePlus 15 comparison is recorded in
`artifacts/fast-typing-summary.json`. It uses optimized isolated before/after
builds with identical native libraries and bundled assets, QWERTY/English,
all four typing features enabled, and no downloaded neural model. Gboard and
SwiftKey Beta retain their installed settings. Results describe this workload
on one phone; they do not establish a universally fastest keyboard.

| Keyboard | 300 WPM p95 | 500 WPM p95 |
| --- | ---: | ---: |
| LoKey before | 18 ms | 341 ms |
| LoKey after | 16 ms | 20 ms |
| Gboard Beta | 19 ms | 33 ms |
| SwiftKey Beta | 21 ms | 21 ms |

Each cell is the median of three per-round p95 values. Small differences can be
run-to-run noise. Every normal round delivered the expected final text and
deletions. With 4 ms delayed editor reads at 300 WPM, LoKey's median p95 fell
from 976 to 23 ms and reads fell from 581 to 112 per round. The raw terminal
case changed from three deletion failures to three correct rounds, with zero
ordinary editor reads and a median p95 of 16 ms.

The real Termux smoke check types `lokeyxyz`, deletes three characters to leave
`lokey`, then clears the line without executing a shell command. SSH network
latency is outside these measurements. The existing `imeflow` suggestion check
for `?` after `Ciao come stai` fails in both isolated builds without a text model;
its earlier real-swipe assertions and the five targeted regression modes pass.

See [CONTRIBUTING.md](../CONTRIBUTING.md) for choosing checks by failure mode.
The `adaptive` mode checks bounded visible resizing, stationary letter anchors,
frozen geometry during touches, private-field gates, absence of learning/storage,
and all built-in layouts at two widths. It can also replay synthetic taps with
saved research model probabilities; these are not human typing results.
The `swipe` mode compares the original and expanded dictionaries and validates
the endpoint index on recorded QWERTY traces and synthetic paths on other layouts.
The `labels` mode records actual text drawing bounds across built-in layouts
and their custom clones, portrait/landscape, keyboard heights, Shift, both symbol pages,
numeric input, suggestions, and adaptive keys; it checks for overlap/overflow.
The `local` mode evaluates prediction, correction, dictionary coverage and
public-corpus next-word cases with isolated empty model storage. Its public
fixture is prepared/staged by `research/tools/research-local-fixtures.py` and
`research-local-phone.py`; full results are pulled with the latter
`--results` option to avoid Android's instrumentation message limit. Installed
model files/preferences remain in place.
`adaptiveenable` enables adaptive letters and swipe for hands-on testing.

The `memory` mode checks both text models and the dictation models for warm reuse,
release, unmapped GGUF files and successful inference after reload. It also
checks worker reservations and prediction/speech/translation cache invalidation.
Use `--accelerator cpu` or `--accelerator hexagon` to require the actual backend;
translation retains its CPU path. The public speech fixture is
`../whisper.cpp/samples/jfk.wav`, staged as `files/jfk.wav` in the test app.

The [Cohere ASR benchmark](COHERE-ASR-BENCHMARK.md) compares Cohere, Parakeet and Qwen on matched CPU and Hexagon runs across six languages.

### Polish dictation

The `speechcorpus` mode reads `files/speech-corpus/fixtures.json` with a `file` field for each mono 16 kHz PCM WAV beside it. The optional `language` field defaults to Polish. The mode compares Parakeet, Qwen and, when staged, Cohere where supported. Qwen and Cohere each run with language detection and the fixture language. The report in `files/speech-corpus/results.json` includes text, audio duration, decode time, and the backend. Pass `-e speech_accelerator cpu` or `-e speech_accelerator hexagon` to select the backend.

On the OnePlus 15, the same 24 Polish FLEURS test recordings contained 392 reference words. The sample used distinct reference sentences, random seed 181, and four recordings per speaker gender in each duration range from 0–6, 6–9, and 9–15 seconds. Word error rate ignores punctuation and casing and retains diacritics. Times measure decoding after model load. [FLEURS](https://huggingface.co/datasets/google/fleurs/tree/70bb2e84b976b7e960aa89f1c648e09c59f894dd)

| Model and language mode | Hexagon WER | Hexagon median | CPU WER | CPU median |
| --- | ---: | ---: | ---: | ---: |
| Parakeet v3 | 10.2% | 209 ms | 10.2% | 1,503 ms |
| Qwen3 ASR, automatic | 33.4% | 1,391 ms | 35.5% | 3,015 ms |
| Qwen3 ASR, Polish | 32.9% | 1,318 ms | 35.5% | 2,938 ms |

### Cross-language autocorrect

Stage [language-corrections.json](../tools/typing-benchmark/language-corrections.json) as
`files/correction-corpus.json` in an isolated test app. Run
`correctioncorpus-local`, `correctioncorpus-gemma`, or `correctioncorpus-qwen`.
Use empty model storage for the local run and install the named text model
for each model run. The report records each expected and actual edit.
For each proposed edit, the check exercises a space commit, undo, and a
deferred punctuation commit in an editor.

In the initial OnePlus 15 runs, all three configurations preserved all ten valid forms per language.
Across 120 checks of valid forms and 72 checks of deliberately mistyped
words, there were no substitutions to an infinitive or other incorrect
form. Every mismatch was a missed correction.

| Language | Bundled dictionary | LFM 2.5 | Qwen 3.5 |
| --- | ---: | ---: | ---: |
| English | 4/6 | 6/6 | 6/6 |
| Spanish | 0/6 | 2/6 | 4/6 |
| French | 0/6 | 3/6 | 3/6 |
| Portuguese | 0/6 | 0/6 | 0/6 |

The table counts expected corrections applied in the curated cases. For
example, Qwen restored `saldré` and `hablábamos` in Spanish, while
`viajaria` and `ella termino` stayed as typed. Portuguese `estavamos`
stayed as typed in all three runs. These cases target verb-form preservation
and common typos or missing accents. The `layoutui` suite covers native
Hindi input and Mandarin Pinyin composition.

The follow-up adds accent restoration and narrow context checks for
conjugated forms. Its results below use the original six typo cases per
language, followed by the expanded fixture totals.

| Language | Original cases, bundled dictionary | Original cases, either model | Expanded cases, all configurations |
| --- | ---: | ---: | ---: |
| English | 6/6 | 6/6 | 6/6 |
| Spanish | 6/6 | 6/6 | 7/7 |
| French | 6/6 | 6/6 | 7/7 |
| Portuguese | 3/6 | 3/6 | 5/8 |

All three configurations preserved the 50 valid input examples in the
expanded fixture. Spanish now restores `viajaría` and uses the past-tense
context in `Ayer ella terminó`. French uses the preceding words to recognize
`Il est allé` even when the unaccented final word appears in another
language. Portuguese restores forms such as `estávamos` and `tínhamos`.
The remaining Portuguese misses involve ambiguous forms of `vira`,
`e`, and `de` that can be valid in other contexts.

### Arabic, Indonesian, Russian, and German autocorrect

The same correction runner accepts
[next-language-corrections.json](../tools/typing-benchmark/next-language-corrections.json).
Arabic, Indonesian, and Russian use a list of known spelling corrections
on the active language layout. For these three languages, the corpus rows
exercise the same rules with each model configuration. German uses the
dictionary and the selected model, with an accent check that keeps the
word's ending.

The German baseline corrected zero of eight typos with the dictionary
alone and four with either model. Qwen changed `Ich wunschte` to
`Ich wünsche`, shifting the verb to the present tense. The accent check
now restores `wünschte` and allows a capitalized noun after an article,
as in `das Mädchen`.

On the OnePlus 15, the follow-up corrected all eight Arabic, Indonesian,
and Russian examples per language and all ten expanded German examples.
All three configurations preserved the 41 valid forms, including Russian
`учиться`, German `fuhren`, and the surname `Muller`.

The `spellinglayouts` mode checks correction, undo, valid forms, and
the autocorrect toggle through the actual IME. The Arabic check finishes
the word with an Arabic comma.

### Multilingual dictation

To reproduce the first multilingual sample, put the FLEURS test TSV and audio
archive in each locale folder as `test.tsv` and `test.tar.gz`. Use
[FLEURS revision 70bb2e84](https://huggingface.co/datasets/google/fleurs/tree/70bb2e84b976b7e960aa89f1c648e09c59f894dd/data).

```sh
python3 tools/bench-language-quality.py prepare .local/multilingual-quality \
  English=en_us Chinese=cmn_hans_cn Hindi=hi_in Spanish=es_419
```

Stage the generated `corpus/` as `files/speech-corpus/` alongside the
model files and run `speechcorpus`. Pull `results.json` from each run
to score them together.

```sh
python3 tools/bench-language-quality.py score .local/multilingual-quality \
  .local/multilingual-quality/speech-hexagon-decoded.json \
  .local/multilingual-quality/speech-cpu-decoded.json
```

Each language uses 24 distinct transcripts selected with seed 181, with
four recordings per speaker gender in each duration range from 0–7, 7–10,
and 10–15 seconds. Scoring folds case, ignores punctuation and preserves
diacritics and vowel marks. It uses character error rate for Mandarin and
word error rate for English, Hindi, and Spanish. Decode timing excludes
model load.

On the OnePlus 15, each backend completed 240 decodes over the same 96
recordings. Qwen3 ASR used its Q4_K decoder and Q8_0 audio encoder.

| Language | Model and language mode | Hexagon error | Hexagon median | CPU error | CPU median |
| --- | --- | ---: | ---: | ---: | ---: |
| English | Parakeet v3 | 4.11% | 280 ms | 4.31% | 1,613 ms |
| English | Qwen3 ASR, automatic | 4.93% | 1,485 ms | 4.93% | 2,940 ms |
| English | Qwen3 ASR, English | 4.93% | 1,406 ms | 4.93% | 2,884 ms |
| Mandarin | Qwen3 ASR, automatic | 7.40% | 1,333 ms | 6.86% | 4,400 ms |
| Mandarin | Qwen3 ASR, Chinese | 7.40% | 1,257 ms | 6.86% | 4,469 ms |
| Hindi | Qwen3 ASR, automatic | 30.23% | 2,587 ms | 32.56% | 6,438 ms |
| Hindi | Qwen3 ASR, Hindi | 29.30% | 2,437 ms | 30.23% | 6,643 ms |
| Spanish | Parakeet v3 | 3.57% | 319 ms | 3.81% | 1,602 ms |
| Spanish | Qwen3 ASR, automatic | 4.29% | 1,249 ms | 4.52% | 5,090 ms |
| Spanish | Qwen3 ASR, Spanish | 3.57% | 1,244 ms | 4.52% | 4,864 ms |

Parakeet covered English and Spanish in this batch. One Hindi clip
(`hi_in-1078154098564425938.wav`) ended after the first few words and
returned replacement characters in all four Qwen runs. Its errors are
included in the table.

### Dictation follow-up

The Qwen decoder now completes UTF-8 sequences across token boundaries
and reuses the single-token decode batch. The same Hindi recording
transcribed both sentences on the follow-up runs on CPU and Hexagon. Stage that recording
as `files/asr-hi-utf8.wav` to include it in the `speech` regression checks.

| Language | Hexagon result | Before error | After error | Before median | After median |
| --- | --- | ---: | ---: | ---: | ---: |
| Mandarin | Previous automatic vs new Chinese hint | 7.40% CER | 7.40% CER | 1,333 ms | 1,122 ms |
| Hindi | Previous automatic vs new Hindi hint | 30.23% WER | 26.74% WER | 2,587 ms | 2,191 ms |

With the same Hindi hint on both runs, word error rate fell from
29.30% to 26.74%. All 24 Mandarin transcripts matched the prior
outputs for their respective language modes. Mandarin Pinyin dictation
also joins the editor text without adding spaces.

The follow-up compared French and Brazilian Portuguese on Hexagon with
24 additional FLEURS recordings per language. French used 12 recordings
per speaker gender. The Brazilian Portuguese test split labels its
recordings as male, so the sample uses eight per duration range.

| Language | Model and language mode | WER | Median decode |
| --- | --- | ---: | ---: |
| French | Parakeet v3 | 4.58% | 271 ms |
| French | Qwen3 ASR, automatic | 10.07% | 1,386 ms |
| French | Qwen3 ASR, French | 10.44% | 1,397 ms |
| Brazilian Portuguese | Parakeet v3 | 1.94% | 281 ms |
| Brazilian Portuguese | Qwen3 ASR, automatic | 5.34% | 1,305 ms |
| Brazilian Portuguese | Qwen3 ASR, Portuguese | 5.34% | 1,294 ms |

The `modelpolicy` mode checks automatic model preferences for all 75 languages across CPU, limited CPU and Hexagon,
layout-based dictation routing, installed-model fallback, and manual overrides.
Stage Gemma, Qwen Base, Parakeet, Qwen ASR, Cohere and the English → Italian TinyTranslate packs before running it.

Run `automatic` for model card switching, `modeldelete` for upgrade recovery
and stale job checks and `catalogprediction` for the [predictor replay](CATALOG-PREDICTION.md).
For `tinypacks`, stage the compressed TinyASR files in `files/tiny-fixtures/`.
This mode checks each pack hash, unpacks it in temporary storage and opens
the recognizer through the C API. Use `tinyasr` with the audio fixtures
for transcription, cancellation and pack reuse. GitHub Full's
`screencontext` uses synthetic messages. Stage both English and Italian
TinyTranslate packs to exercise incoming translation and its cancellation.

### OnePlus 15 catalog checks, January 2, 2027

The isolated GitHub Full debug install verified and opened 36 TinyASR
packs with 73 distinct codes. The audio replay switched between Italian,
English and German. The 900 predictor queries are in the [replay CSV](benchmarks/catalog-prediction.csv).
The model policy test used live Hexagon detection and supplied both CPU
profiles as test inputs.

The synthetic screen test kept the typed words fixed and changed the
visible message. The letter probabilities changed between requests for
a guitar and a pizza. In the correction test, “I will bring the sowp”
ended in “soup” or “soap” according to the incoming request. An already
correct “soap” stayed intact. The translation strip showed an Italian
request for coffee in English and cleared it on cancellation. These
checks did not grant Android accessibility access to any personal apps.

The Play debug build verified that the accessibility service was absent.
It translated fixtures into English, Italian, French, Spanish, Japanese,
Afrikaans, Bengali and Hebrew. These are functional checks. Neither the
typing error rate nor translation quality across all 75 languages was
measured.

### Arabic, Indonesian, Russian, and German dictation

The OnePlus 15 ran 240 Hexagon decodes over 96 FLEURS clips. The same
sampler used `Arabic=ar_eg`, `Indonesian=id_id`, `Russian=ru_ru`, and
`German=de_de`. Russian was balanced by speaker gender. The Arabic test
split labels the sampled recordings as female. The Indonesian and German
test splits label the sampled recordings as male.

| Language | Model and language mode | WER | Median decode |
| --- | --- | ---: | ---: |
| Arabic | Qwen3 ASR, automatic | 25.00% | 1,519 ms |
| Arabic | Qwen3 ASR, Arabic | 24.43% | 1,453 ms |
| Indonesian | Qwen3 ASR, automatic | 9.78% | 1,319 ms |
| Indonesian | Qwen3 ASR, Indonesian | 10.06% | 1,259 ms |
| Russian | Parakeet v3 | 7.96% | 384 ms |
| Russian | Qwen3 ASR, automatic | 9.28% | 1,495 ms |
| Russian | Qwen3 ASR, Russian | 8.75% | 1,445 ms |
| German | Parakeet v3 | 6.22% | 421 ms |
| German | Qwen3 ASR, automatic | 7.60% | 1,450 ms |
| German | Qwen3 ASR, German | 7.14% | 1,353 ms |

In this comparison, Parakeet led Qwen in Russian and German. The current
German and Arabic suggestions use the later [dictation rankings](AUTOMATIC-DICTATION.md).
Indonesian uses Qwen's language detection, which had the lower word error
rate in this sample.

### Idle memory and battery

The `memoryidle` mode waits for the real two-minute production sweep, records
PSS before/after eviction and checks reloading. Leave the phone idle for these
checks so the active IME cannot warm models in the same process.
Repeated editor cleanup runs during the timeout check and must not postpone
model eviction. These checks run without opening a test or loading screen.
Keep the device awake when measuring the timer separately from deep sleep or
Android's earlier background reclamation.
The headless `battery` mode checks that no memory sweeps run with an empty model
cache, repeated cleanups do not queue native resets, new work still receives one
cleanup, and hidden refreshes do not query an editor. These are work-avoidance
checks, not a measurement of battery percentage or hours saved.

```sh
python3 tools/test-device.py --serial SERIAL --label memory-cpu --accelerator cpu memory memoryidle
python3 tools/test-device.py --serial SERIAL --label memory-npu --accelerator hexagon memory memoryidle
```

The runner saves JSON results and logs in `artifacts/`; screenshots are kept
locally and ignored by Git. Keep source fixtures with tests or in `research/`.

## Localization and privacy

```sh
python3 tools/check-locales.py
python3 tools/test-device.py --serial SERIAL --label locales localization privacy
python3 tools/test-app-locales.py --serial SERIAL
```

Resource checks cover all 40 interface languages and the Traditional Chinese variant,
formatting arguments and nonempty strings. Android checks also draw the
keyboard, validate accessibility text and preserve user-provided names and
clipboard content. The visible-screen runner changes Android's per-app locale,
checks three pages in representative languages, and restores the original
locale and screen-awake setting. Keep the phone unlocked for these UI checks.

The privacy check opens the policy through the Models screen, checks the
packaged contact and content, and verifies that setup links to it as well.

`modelui` checks that TinyASR is present, Gemma's terms follow the card's
expanded state, and TinyTranslate shows the language count and Telegram logo.
With packs installed, it also checks both language deletion grids and cancels
before removing anything. The contributor link check intercepts the GitHub intent.
With the Translate tool enabled and a missing language pair, it opens the
tool from the keyboard preview, checks the card highlight and verifies
that Download is visible and no transfer starts.

`translationguide` opens the missing-pack route directly. It checks the
scroll position and highlighted Download action. On Android 10 and later
it opens the picker, checks the initial pair, download size and minimum
selection, then cancels without transferring data. The captures are saved
as `files/translate-guided.png` and `files/translate-languages.png`.
`modeldelete` also tests both predictor upgrades with a synthetic GGUF,
including rejection of a same-size file with the wrong SHA-256.

## Model correctness

`nativelibrary` verifies the loaded ARM64 runtime. With Qwen installed,
`phrases` checks the default-off preference, the four-word threshold,
sentence and line breaks, short replies with a synthetic conversation
prefix, empty captures, the two-word limit, disabling during a request
and cancellation. [Phrase replay](PHRASES.md) compares alternatives
on 602 word boundaries per model with screen context absent.
`feel` exercises the translated switch. `fasttyping` covers deferred updates across release,
cancellation and a newer prediction. `fasttouch` runs the same touch and
local prediction checks headlessly, omitting the live terminal editor.

With both Gemma 3 270M and Qwen3.5 0.8B Base installed, `phrasecpu` runs the
same twelve English prompts on each model. It calls the native decoder
directly so even short prompts measure the cost of a phrase. It compares
the KV state after a continuation against the same incremental input without one.
Each row reports prefill, first result, full search and extra phrase
time in milliseconds, the first word, the continuation and the maximum
absolute log probability difference from a cold prompt. Build with
`-PlokeyDotprod=false` to repeat on the portable CPU path.

On a OnePlus 15 (CPH2747, Android 37), the
[Play debug measurements](benchmarks/phrase-cpu.json) used Q4_K_M weights,
one warm-up per model load and a cache reset before each prompt. The
order was portable, two runtimes, single runtime, then the reverse.
Medians below pool both passes, 24 trials per model and build.
The first result is the time after prefill until three words settle or
the search finishes. The search has a 240 ms budget. The optional
phrase runs afterwards for up to 120 ms plus the last decode and
state handling. Times exclude UI scheduling and drawing.

| Model | CPU build | Prefill ms | First ms | Full search ms | Extra phrase ms |
|---|---|---:|---:|---:|---:|
| LFM | Portable | 62.66 | 41.94 | 246.66 | 33.46 |
| LFM | Two runtimes | 43.88 | 30.39 | 247.49 | 27.28 |
| LFM | Single runtime | 41.17 | 36.23 | 247.70 | 28.31 |
| Qwen | Portable | 129.81 | 114.10 | 256.53 | 97.49 |
| Qwen | Two runtimes | 105.01 | 100.45 | 254.01 | 83.88 |
| Qwen | Single runtime | 103.34 | 102.18 | 252.11 | 79.71 |

The single runtime matched the portable first word and continuation
in all 48 comparisons. LFM offered a phrase on 8 of 12 prompts and
Qwen on 11. The two-runtime experiment changed one Qwen ending from
“to the day” to “to the new”. Incremental scores after speculative
decoding matched both the control and cold scores within each build.
These short English fixtures test consistency and timing. They cannot
establish a gain in language quality.

Fresh isolated Play debug APKs measured 41,299,080 bytes with the
portable build and 41,302,752 bytes with dispatch (+3,672 bytes).
The discarded two-runtime build added 11,062,976 native bytes over its
portable control. The JSON uses `baseline`, `dual` and `single` for
these variants and a `2` suffix for the second pass. Its byte counts
separate fresh packaging from the native code in the timed builds.

`probability` checks token-matched RAM checkpoints against fresh prompt
execution, speculative-state isolation, immediate prefix filtering, bounded
editor windows and stale-result rejection. `probabilitystate` checks exact
score and state restoration after word, spelling and phrase searches,
independently of the number of paths reached by the deadline. See the
[paired measurements](PREDICTION-RUNTIME.md). These checks exercise CPU
and also Hexagon when available. `probabilitylanguages` uses 20
hand-picked fixtures across nine languages. Those reference hits are fixture
results, not a language-quality benchmark.

`translationmodels` checks the language picker and missing-pack routing with neither, one and both predictors available. With both English and Italian directions installed, it tests a partial pack set, translation, cache reuse, swapping direction, deletion and rejection of cached output after deletion. All file changes are confined to the test directory.

`translationpacks` checks the 75-language manifest, download queue, cancellation and pack reuse. In a disposable debug install, copy the seven pinned compressed files (`core`, `en`, `it`, `en_in`, `it_in`, `en_out`, `it_out`) from `models/NAME.ttpack.gz` into `files/models/tinytranslate/NAME.ttpack.part` before the first run. Stage `fr`, `fr_in`, `fr_out`, `es`, `es_in` and `es_out` the same way to test two successive language choices in the translation tool. The job resumes these complete downloads without an HTTP transfer. Existing complete packs are reused. The test leaves both directions installed.

`translatebench` runs one TinyTranslate batch from a [host-generated plan](TINYTRANSLATE-BENCHMARK.md#reproduction).

`correction` checks real replacements and undo as well as words that should
remain unchanged. `translation` and `translationui` cover generated output,
cancellation and selection/cursor guards. For `translationui`, select the
test keyboard and install both directions for English, Italian and French.
Stage the three German packs as complete `.part` files to check that
selecting German keeps the editor open while typing and translates the latest
draft after the transfer. The test also checks swapping
languages during a draft, Back in the language
picker and source editor, typing after exit, and regular keyboard dismissal.
On phones using gesture navigation it also tests an edge swipe.
Speech and model checks require
the corresponding weights and fixtures; do not redownload large files just
to rerun a UI-only change.

The C11 boundary check in `tools/native-word-test.c` can be built with address
and undefined-behavior sanitizers without loading a model.

After a default CPU build, use its CMake build directory and matching
output directory to run the optional vector test. Replace `HASH` with
the directory whose `CMakeCache.txt` has `LOKEY_DOTPROD` enabled.

```sh
cmake --build app/.cxx/Release/HASH/arm64-v8a --target dotprod-test
adb push app/build/intermediates/cxx/Release/HASH/obj/arm64-v8a/dotprod-test /data/local/tmp/lokey-dotprod-test
adb shell /data/local/tmp/lokey-dotprod-test
adb shell unlink /data/local/tmp/lokey-dotprod-test
```

The test verifies that GGML's function pointers reach the dispatch code.
It forces the portable path and then restores hardware selection on
1,024 synthetic vectors. It exercises both paths on an ASIMDDP device
and only the portable path on older CPUs.

## Recorded devices

OnePlus 15 and POCO F3 reports are in `artifacts/`. Measurements depend on the
recorded model, runtime, backend, prompt and power/thermal state. Old model
selection experiments are historical evidence and do not add models to the
current four-card catalog.

The localization and color-reset checks are summarized in
[publication-readiness.json](../artifacts/publication-readiness.json). Release
signing checks are recorded separately when a signed release is built. An
ARM64 library with 16 KB ELF alignment still needs runtime testing on a 16 KB
page-size Android device.
