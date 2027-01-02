# Automatic dictation selection

Setup and Models show the suggested download for the chosen language.
Dictation uses the highest-ranked compatible installed model for the
recording language. An unsupported manual choice falls back temporarily.
A TinyASR pack must be present and the language enabled, even if another
language shares the same file. See [all 75 recommendations](LANGUAGES.md).

## Choosing a backend

The Hexagon probe takes precedence. Without Hexagon, Android low-RAM
devices, devices with at most 4 GiB total RAM or at most four available
CPU cores use the limited CPU profile. These are engineering thresholds.
The OnePlus 15 tests exercise all three policies, with simulated inputs
for limited hardware.

For 36 languages TinyASR is the only recognizer. Maltese and Filipino
each require one of the larger models. For the other 37, compare the
[matched TinyASR trials](benchmarks/tinyasr/languages.csv) with the best
larger model on that backend. Use full-context TinyASR with three correct
language identifications out of three, subject to these error margins.

| Profile | When to suggest TinyASR first | Languages in the overlap |
| --- | --- | --- |
| Hexagon | At least 4 percentage points lower WER or CER | et, hi, lv, lt, mk, fa, ro, th, tr |
| CPU | Lower or equal WER or CER | All of the above plus el, fi, hu, id, ko, pl, ru, sk, uk, vi |
| Limited CPU | Within 3 percentage points of the best CPU alternative or better | All of the above plus ar, hr, en, fr, de, pt, es |

TinyASR runs on the CPU in all three cases. On the [English and Italian
panel](TINYASR-BENCHMARK.md), it took 113 ms median after warm-up and
retained 66 MiB host PSS. Cohere took 512 ms and 416 MiB on CPU or
131 ms and 21 MiB on Hexagon. Cohere had 4.17% WER against TinyASR's
8.89% on that panel. TinyASR particularly struggled with switching
languages within a sentence. Prefer Cohere or Parakeet for that workload.

Three recordings per language give a rough indication. They cannot
establish a universal winner. The conservative Hexagon margin keeps the
larger-sample ranking when accelerators make latency competitive. The
limited CPU margin accepts a small accuracy cost for lower CPU time,
memory and download size. No matched quality data is available here for
the 36 additions.

## Larger-model comparison

The original 21 overlapping languages were compared on the OnePlus 15 using 204 FLEURS test recordings, with 8 to 12 matched clips per language. The same recordings were used for each model that supports a language. The comparison combines new CPU and Hexagon runs with earlier matched OnePlus baselines for Parakeet and Qwen. It uses Lokey’s language hints, four CPU inference threads and the same model quantizations as the [initial Cohere benchmark](COHERE-ASR-BENCHMARK.md). [FLEURS test split](https://huggingface.co/datasets/google/fleurs)

Ranking uses the total number of word edits, or character edits for Mandarin and Japanese. Scoring folds case and ignores punctuation, Arabic diacritics and whitespace in character-based comparisons. Number formatting differences can still count as errors. Exact CPU ties prefer the smaller weights. Exact Hexagon ties prefer the lower median latency. This comparison measures a sample of read speech in each language.

### Measured rankings

The table ranks the three larger models before applying the TinyASR policy. Quality percentages are lower when the model makes fewer errors on the sample. [Suggestions for all 75 languages](LANGUAGES.md)

| Language | Clips | Metric | CPU | Hexagon |
| --- | ---: | --- | --- | --- |
| Arabic | 12 | WER | Cohere 2.40% · Qwen ASR 14.97% | Cohere 1.80% · Qwen ASR 14.37% |
| Chinese | 12 | CER | Qwen ASR 6.40% · Cohere 7.47% | Qwen ASR 7.20% · Cohere 7.47% |
| Czech | 8 | WER | Parakeet 15.03% · Qwen ASR 60.69% | Parakeet 13.29% · Qwen ASR 62.43% |
| Danish | 8 | WER | Parakeet 22.01% · Qwen ASR 32.70% | Parakeet 20.75% · Qwen ASR 30.19% |
| Dutch | 8 | WER | Cohere 5.86% · Parakeet 9.91% · Qwen ASR 15.32% | Cohere 5.86% · Parakeet 9.46% · Qwen ASR 13.96% |
| English | 12 | WER | Cohere 2.53% · Parakeet 3.38% · Qwen ASR 3.38% | Cohere 2.11% · Parakeet 2.95% · Qwen ASR 3.38% |
| Finnish | 8 | WER | Parakeet 17.73% · Qwen ASR 64.54% | Parakeet 17.02% · Qwen ASR 60.99% |
| French | 12 | WER | Cohere 5.86% · Parakeet 5.86% · Qwen ASR 14.06% | Parakeet 5.86% · Cohere 5.86% · Qwen ASR 12.50% |
| German | 12 | WER | Cohere 3.38% · Parakeet 3.86% · Qwen ASR 6.28% | Cohere 3.38% · Parakeet 4.83% · Qwen ASR 6.28% |
| Greek | 8 | WER | Cohere 6.47% · Parakeet 37.81% · Qwen ASR 63.18% | Cohere 6.47% · Parakeet 39.30% · Qwen ASR 58.71% |
| Hungarian | 8 | WER | Parakeet 19.05% · Qwen ASR 72.11% | Parakeet 18.37% · Qwen ASR 69.39% |
| Italian | 8 | WER | Parakeet 1.56% · Cohere 2.60% · Qwen ASR 8.33% | Parakeet 1.56% · Cohere 2.60% · Qwen ASR 8.33% |
| Japanese | 8 | CER | Cohere 3.88% · Qwen ASR 12.14% | Cohere 3.88% · Qwen ASR 11.63% |
| Korean | 8 | WER | Cohere 11.64% · Qwen ASR 20.55% | Cohere 11.64% · Qwen ASR 17.12% |
| Polish | 12 | WER | Cohere 10.29% · Parakeet 14.86% · Qwen ASR 37.71% | Cohere 10.29% · Parakeet 14.29% · Qwen ASR 36.00% |
| Portuguese | 12 | WER | Parakeet 2.04% · Cohere 3.06% · Qwen ASR 4.59% | Parakeet 2.04% · Cohere 3.06% · Qwen ASR 5.61% |
| Romanian | 8 | WER | Parakeet 12.83% · Qwen ASR 58.29% | Parakeet 12.83% · Qwen ASR 54.01% |
| Russian | 12 | WER | Parakeet 7.34% · Qwen ASR 9.60% | Parakeet 6.78% · Qwen ASR 8.47% |
| Spanish | 12 | WER | Cohere 3.41% · Parakeet 4.39% · Qwen ASR 4.88% | Cohere 3.41% · Parakeet 4.39% · Qwen ASR 4.39% |
| Swedish | 8 | WER | Parakeet 12.50% · Qwen ASR 32.64% | Parakeet 13.19% · Qwen ASR 34.03% |
| Vietnamese | 8 | WER | Cohere 4.76% · Qwen ASR 16.45% | Cohere 4.76% · Qwen ASR 15.58% |
