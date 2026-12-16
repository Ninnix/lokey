# Cohere Transcribe 2 Nano on OnePlus 15

## Whisper fork comparison, 16 December 2026

Lokey’s native speech probe compared the previous Cohere runtime with
whisper.cpp `c700fb68` and Loina Core `e6dae01b` on a OnePlus 15 (CPH2747).
The test used 42 FLEURS clips, three per supported language, totaling
490.38 seconds. Both builds used automatic language detection and four CPU
threads. Hexagon ran in balanced mode with DMA64 disabled.

In the first run the phone changed power states. CPU medians were 1,445 ms
for the previous build and 2,383 ms for the fork. Hexagon medians were 808 ms
and 846 ms respectively. To check the difference, we repeated the full test
in six groups of seven clips, alternating which build ran first. Each group
started with an untimed JFK warmup for each build. CPU runs used cores 0–5
(`taskset 3f`), and Hexagon runs kept default CPU affinity. The phone reported
Dozing at the start of every group.

| Repeat | Exact matches | Previous median | Fork median | Previous median RTF | Fork median RTF | Clips faster on fork |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Hexagon | 42/42 | 693 ms | 727 ms | 0.067 | 0.066 | 24/42 |
| CPU | 39/42 | 2,321 ms | 2,268 ms | 0.216 | 0.211 | 40/42 |

The CPU slowdown did not recur under matched conditions. Hexagon timing
varied by clip. Total Hexagon time rose from 37.4 to 39.1 seconds despite
the small improvement in median real-time factor (RTF).

Both runs produced the same transcripts for each build and backend. CPU
differences involved English punctuation, Greek transliteration of Greenwich
and Polish wording. Across the 12 languages scored by word, CPU errors went
from 50 to 51 out of 837 reference words. Hexagon stayed at 49. Japanese and
Chinese had 11 errors in 285 characters on both backends and builds.

Android instrumentation passed Cohere on CPU, Hexagon and automatic selection,
plus Parakeet and Qwen ASR on Hexagon. A 44-second recording of four consecutive
JFK samples produced all four sentences on Hexagon.

In a separate JFK run with `GGML_HEXAGON_PROFILE=1`, the native probe forwarded
GGML debug messages to stderr. HTP0 recorded 580 matrix operations for Parakeet,
3,876 for Qwen ASR and 1,354 for Cohere. These counts include fused operations
and cover both encoder and decoder work. CPU fallback remains available for
unsupported operations.

## Earlier comparison across models

Lokey ran all three models on a OnePlus 15 (CPH2747, Snapdragon SM8850, Hexagon v81, Android 17). The native probe invokes the same load and transcription entry points as Android dictation. Each configuration loaded once, processed the corpus once to warm up, then processed it again for measurement. CPU inference used four threads. Hexagon ran in balanced mode with the same CPU thread count for host work. All models used their default language detection.

## Shared clips

The shared set contains 12 public FLEURS test clips in English, Italian, Spanish and German, totaling 155.22 seconds and 312 reference words. Latency is the median across those clips after loading. Real-time factor is the median of each clip’s processing time divided by its duration. WER aggregates word edits over all 312 reference words. [FLEURS test data](https://huggingface.co/datasets/google/fleurs/tree/70bb2e84b976b7e960aa89f1c648e09c59f894dd)

| Model | Installed weights | CPU median | CPU RTF | CPU WER | Hexagon median | Hexagon RTF | Hexagon WER |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Cohere Transcribe 2 Nano Q4_K_M | 335 MB | 1,543 ms | 0.130 | 2.88% | 702 ms | 0.057 | 2.88% |
| Parakeet TDT 0.6B v3 Q4_K | 418 MB | 2,068 ms | 0.179 | 3.21% | 662 ms | 0.058 | 2.88% |
| Qwen3 ASR 0.6B Q4_K + Q8_0 encoder | 637 MB | 5,380 ms | 0.454 | 7.05% | 1,815 ms | 0.152 | 5.77% |

Cohere’s median CPU latency was 25% below Parakeet’s and 71% below Qwen’s. Hexagon cut Cohere’s median from 1,543 ms to 702 ms. A separate profile on the public JFK fixture recorded Cohere encoder and decoder matrix multiplications on HTP0. The runtime schedules supported operations on Hexagon and runs the rest on CPU.

## Arabic and Mandarin

Three additional test clips per language compared Cohere and Qwen. Arabic uses word error rate, and Mandarin uses character error rate. Scoring folds case and ignores punctuation, Arabic diacritics and Mandarin whitespace. Spoken and written number forms can score as different. All 18 Cohere transcripts matched exactly across CPU and Hexagon. Each model returned an empty transcript on the separate three-second silence fixture.

| Model | Arabic CPU median / WER | Arabic Hexagon median / WER | Mandarin CPU median / CER | Mandarin Hexagon median / CER |
| --- | ---: | ---: | ---: | ---: |
| Cohere | 1,918 ms / 11.59% | 483 ms / 11.59% | 1,356 ms / 2.47% | 261 ms / 2.47% |
| Qwen3 ASR | 6,356 ms / 20.29% | 2,310 ms / 21.74% | 3,626 ms / 0.00% | 1,246 ms / 0.00% |

The initial comparison used three clips per language. Automatic uses a later, broader comparison to rank the models. [Dictation rankings](AUTOMATIC-DICTATION.md)

## Reproduce the inference runs

Build the native probe with `python3 tools/build-native-probe.py tools/npu-speech-probe.c --build <hexagon-cmake-build-dir>`. Stage the binary, the matching `libggml-htp-v81.so`, and mono 16 kHz PCM WAV fixtures into `/data/local/tmp/lokey-asr-bench` on the test phone. Stage the weights as `cohere.gguf`, `parakeet.gguf`, `asr.gguf` and `encoder.gguf`. Use the model files linked from Lokey’s Models screen and the repacked Qwen files. [Cohere Q4_K_M GGUF](https://huggingface.co/handy-computer/cohere-transcribe-2.0-nano-gguf/blob/e964315c3683c5c767418452ccce0819f455ac11/cohere-transcribe-2.0-nano-Q4_K_M.gguf)

Run the probe for `cohere`, `parakeet` and `qwen`, first with `--backend cpu` and then with `--backend hexagon`. For each run, pass an explicit list of the relevant WAV filenames. Add `=language` to a filename to pass a language hint, such as `sample.wav=en` for Cohere or `sample.wav=Spanish` for Qwen.

```sh
python3 tools/probe-speech-npu.py --serial <serial> --remote /data/local/tmp/lokey-asr-bench \
  --model cohere --backend hexagon --dma64 0 --passes 2 --label cohere-hexagon \
  fleurs-en-1675.wav fleurs-en-1904.wav fleurs-en-1950.wav \
  fleurs-it-1787.wav fleurs-it-1849.wav fleurs-it-1883.wav \
  fleurs-es-1764.wav fleurs-es-1852.wav fleurs-es-2001.wav \
  fleurs-de-1738.wav fleurs-de-1849.wav fleurs-de-2003.wav \
  fleurs-ar-1730.wav fleurs-ar-1993.wav fleurs-ar-1995.wav \
  fleurs-zh-1883.wav fleurs-zh-1906.wav fleurs-zh-2006.wav silence.wav
```

Omit the Arabic and Mandarin clips for Parakeet. Use pass `1` for the timed measurements and run `--profile` separately to capture DSP operations without adding profiling overhead to the timing pass.
