# Base and Instruct models for Lokey prediction

The comparison covers 21 distinct GGUF files, 36 phone runs and 33,600
queries. Repeated inputs are counted once per run.

A separate [Asian-language benchmark](ASIAN-PREDICTION.md) compares
Gemma 3 Q8_0 and Qwen Base on 120 aligned sentence groups.

**Gemma 3 270M Q8_0 is my pick for the default keyboard experiment.**
At 292 MB it put 286 of 336 completions in the first three slots on the
short replies. The current 533 MB Qwen put 280 there. Q8_0 also led both
Qwen versions in the seven-language check.
For a smaller download the 190 MB Gemma 3 with Q5_0 embeddings retained
254 next-word hits, one more than the current Qwen.

**Gemma 4 E2B Q4_K_M is stronger for the first suggestion.**
It put the correct next word first 198 and 196 times across two runs,
against 164 for Gemma 3 Q8_0. Its top-three next-word lead fell from 44
hits to eight on the repeat. Its extra 3.14 GB bought no increase in
top-three completions. Median next-word time rose by 98–105 ms.

Switching LFM to Base helped in all three languages. The evidence for
switching Qwen is weaker. “Current” below identifies the Instruct models
in the benchmark build. Lokey now offers [two Base downloads](MODELS.md)
and requires TinyTranslate for translation. The published GGUFs include
license and provenance metadata, so their file hashes differ from the
benchmark copies. Their tensors are identical.

## Phone results

OnePlus 15 (CPH2747), CPU, one full replay per row. Up to three suggestions
are scored against the exact next word. Prefix completion supplies its
first two letters. Sizes are decimal MB. Times are median milliseconds for
the native search to finish, excluding model load. See the [replay
protocol](#replay-protocol) for the time limit and scope.

| Model | MB | Next first | Next top 3 / 602 | Prefix first | Prefix top 3 / 336 | Next ms | Prefix ms |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| LFM2.5 350M Instruct | 229.3 | 97 | 175 (29.1%) | 158 | 217 (64.6%) | 259.2 | 244.0 |
| LFM2.5 350M Base | 229.3 | 141 | 224 (37.2%) | 179 | 247 (73.5%) | 262.1 | 243.9 |
| Qwen3.5 0.8B Instruct | 532.5 | 159 | 253 (42.0%) | 214 | 280 (83.3%) | 302.7 | 256.8 |
| Qwen3.5 0.8B Base | 534.7 | 171 | 264 (43.9%) | 228 | 283 (84.2%) | 326.5 | 264.6 |
| Gemma 3 270M Base | 253.1 | 169 | 256 (42.5%) | 207 | 277 (82.4%) | 263.2 | 199.6 |
| Gemma 3 270M Base Q8_0 | 291.5 | 164 | 258 (42.9%) | 209 | 286 (85.1%) | 258.8 | 174.4 |
| Gemma 3 270M Base Q5_0 embedding | 190.2 | 159 | 254 (42.2%) | 202 | 273 (81.2%) | 277.3 | 244.5 |
| Gemma 3 270M Base Q4_0 embedding | 169.2 | 151 | 240 (39.9%) | 196 | 274 (81.5%) | 263.1 | 242.8 |
| Gemma 4 E2B Base | 3426.7 | 198 | 302 (50.2%) | 239 | 283 (84.2%) | 356.7 | 264.9 |
| Gemma 4 E2B Base, repeat | 3426.7 | 196 | 266 (44.2%) | 233 | 263 (78.3%) | 363.8 | 245.5 |

The second Gemma 4 run used the identical GGUF after the Draw Things and
MACaQ-R trials. The search filled all three slots on 476 of 602 next-word
queries on the first run, 104 on the second and 590 for Gemma 3 Q8_0.
Fewer suggestions can make a prefix search finish sooner even while
coverage suffers. Thermal state and background work were uncontrolled.

All rows use Q4_K_M unless marked. Even at Q4_K_M, Gemma 3's 640-wide
token table is Q8_0 and accounts for 178.3 MB. llama.cpp reported 90
fallback quantizations. The file has 81 Q5_0, 10 Q8_0, 27 Q4_K and 9 Q6_K
matrices. The full Q8_0 file has all 127 matrices in Q8_0, adding 38.4 MB.
The two embedding variants change only the token table.

I ran Gemma 3 Q4_K_M, Q8_0 and the sensitivity-based allocation three
times each. For each file, all three runs had the same top-one and top-three
counts on both tasks. Up to seven of the 938 answer lists changed from the
first run. Median prefix time varied from 174 to 214 ms for Q8_0, 200 to
246 ms for Q4_K_M and 210 to 246 ms for the sensitivity-based allocation.

### How large is the difference?

Top-three differences in percentage points with paired 95% bootstrap
intervals. Each of 10,000 resamples draws 24 whole reply families with
replacement, keeping translations and related word positions together.
Intervals describe variation across these prompts. They exclude run-to-run
timing variation and have no correction for trying several variants.

| Change | Next | Prefix |
| --- | ---: | ---: |
| LFM Instruct → Base | +8.1 [+3.3, +13.0] | +8.9 [+3.9, +14.1] |
| Qwen Instruct → Base | +1.8 [−1.2, +4.3] | +0.9 [−1.2, +3.0] |
| Gemma 3 Q4_K_M → Q8_0 | +0.3 [−1.8, +2.4] | +2.7 [+0.3, +5.2] |
| Qwen Instruct → Gemma 3 Q8_0 | +0.8 [−1.8, +3.5] | +1.8 [−0.9, +4.4] |
| Qwen Instruct → Gemma 4 E2B | +8.1 [+4.5, +11.7] | +0.9 [−2.9, +4.6] |
| Gemma 3 Q8_0 → Gemma 4 E2B | +7.3 [+4.0, +10.5] | −0.9 [−5.0, +3.3] |
| Gemma 3 Q8_0 → Gemma 4 E2B, repeat | +1.3 [−1.7, +4.4] | −6.8 [−12.1, −1.7] |

The two Instruct files are the actual [catalog downloads](../app/src/main/java/org/lokey/app/Models.kt).
They were left unchanged. This compares deployable files. Upstream
quantizer settings and conversion details can contribute to the difference
between Base and Instruct.

### Top-three hits by language

Each cell gives next-word / prefix hits. Italian accounts for seven of
the nine additional completions for Gemma 3 Q8_0 over standard Q4_K_M.

| Model | English / 206, 106 | Italian / 199, 119 | Spanish / 197, 111 |
| --- | ---: | ---: | ---: |
| LFM Instruct | 85 / 89 | 46 / 60 | 44 / 68 |
| LFM Base | 104 / 94 | 53 / 71 | 67 / 82 |
| Qwen Instruct | 104 / 98 | 76 / 90 | 73 / 92 |
| Qwen Base | 113 / 101 | 74 / 93 | 77 / 89 |
| Gemma 3 Base | 110 / 98 | 71 / 90 | 75 / 89 |
| Gemma 3 Base Q8_0 | 109 / 97 | 71 / 97 | 78 / 92 |
| Gemma 4 E2B Base | 115 / 94 | 90 / 94 | 97 / 95 |
| Gemma 4 E2B Base, repeat | 99 / 87 | 82 / 85 | 85 / 91 |

## Seven-language check

The second replay tests new sentences with longer contexts. Each next-word
query starts with an empty cache. Prefix queries can reuse the same prompt.
This costs more time than appending to a sentence. Compare times within
each table. Empty lists count as misses, including 28 prefix queries for
LFM Instruct and seven for Qwen Instruct.

| Model | Next first | Next top 3 / 560 | Prefix first | Prefix top 3 / 357 | Next ms | Prefix ms |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| LFM Instruct | 52 | 95 (17.0%) | 103 | 145 (40.6%) | 421.4 | 250.7 |
| LFM Base | 96 | 159 (28.4%) | 124 | 179 (50.1%) | 444.6 | 250.9 |
| Qwen Instruct | 95 | 163 (29.1%) | 151 | 197 (55.2%) | 642.7 | 281.2 |
| Qwen Base | 114 | 179 (32.0%) | 153 | 206 (57.7%) | 576.9 | 268.6 |
| Gemma 3 Base | 106 | 187 (33.4%) | 173 | 225 (63.0%) | 349.6 | 251.9 |
| Gemma 3 Base, Draw Things allocation | 107 | 189 (33.8%) | 167 | 220 (61.6%) | 331.5 | 248.7 |
| Gemma 3 Base Q8_0 | 116 | 197 (35.2%) | 161 | 230 (64.4%) | 305.8 | 247.2 |
| Gemma 4 E2B Base | 144 | 203 (36.2%) | 186 | 210 (58.8%) | 708.2 | 253.2 |

Gemma 4 put 28 more next words and 25 more completions first than Gemma 3
Q8_0. With three slots its advantage shrank to 1.1 points [−2.0, +4.1]
on next words and it lost 5.6 points [−9.5, −1.7] on completions.
It returned no word 26 times for next words and 39 times for prefixes.
Turkish accounted for 19 of each. Gemma 3 Q8_0 always returned a word.
Gemma 4's next-word 95th percentile reached 1,422 ms against 371 ms for
Gemma 3 Q8_0. The search limit makes these results device-dependent.

Gemma 3 Q8_0 gained 6.1 points [3.0, 9.1] on next words and 9.2 [5.3, 13.2]
on completions over Qwen Instruct. Compared with Qwen Base, it gained
3.2 [0.5, 5.9] and 6.7 [3.4, 10.1]. The smaller gains over Gemma 3 Q4_K_M
were 1.8 [−0.2, 3.8] and 1.4 [−1.1, 3.6]. Q4_K_M put 12 more completions
in first place. Intervals use the paired bootstrap above with individual
sentences as the resampling unit.

The inputs come from the public Universal Dependencies test splits for
English EWT, Italian TWITTIRO, Spanish GSD, French GSD, German GSD,
Portuguese Bosque and Turkish BOUN. The script samples 80 sentences
per language without replacement (seed 842), then one word after at
least three earlier words per sentence. The word must follow a space
within the first 192 characters. It tests a two-character prefix for
words of at least four characters. Genres differ by language and these
texts may have appeared in model pretraining.

## Quantization trials at the same size

Each cell gives next-word / prefix top-three hits out of 602 / 336.
Each row holds GGUF byte size fixed. Only feed-forward down projections
can change. Every variant starts from the same BF16 reference.

| Base | Q4_K_M | Draw Things allocation | MACaQ-R | GSQ-RCO adaptation |
| --- | ---: | ---: | ---: | ---: |
| LFM | 224 / 247 | 222 / 244 | 221 / 243 | 216 / 238 |
| Qwen | 264 / 283 | 266 / 282 | 266 / 283 | 269 / 279 |
| Gemma 3 | 256 / 277 | 262 / 283 | 257 / 277 | 259 / 280 |
| Gemma 4 E2B | 302 / 283, repeat 266 / 263 | 279 / 273 | 267 / 266 | 274 / 265 |

Gemma 3's sensitivity-based allocation gained six hits on each task.
Qwen's GSQ-RCO trial gained five next words and lost four completions.
None of the three variants improved LFM on both measures.
All three Gemma 4 trials fell inside the spread of the two standard runs.
The first-choice counts varied less. Draw Things, MACaQ-R and GSQ-RCO
scored 194 / 234, 196 / 232 and 196 / 232 first-choice hits respectively.
That gives no clear reason to prefer a specialized quantization for this model.

These are CPU experiments with six calibration prompts, separate from the
test replies. The Draw Things trial reallocates precision using sensitivity
and omits FTQ training. MACaQ-R refines existing codes with four greedy steps.
The GSQ-RCO trial uses a joint approximation for allocation and optimizes a
subset of codes with fixed scales. The full research pipelines would require
different training and calibration. See [methods, sources and commands](../tools/quantization/README.md).

## How long does quantization take?

Median seconds over three calls to the same llama.cpp quantization API.
Each starts with a BF16 GGUF already on that device and includes reading
and writing the files. The laptop has a four-core Intel Celeron N5095A.
The last column adds a single uncompressed USB upload and download to
the eight-thread phone median.

| Model | Laptop 4 threads | Phone 4 threads | Phone 8 threads | USB in + out | Phone with USB |
| --- | ---: | ---: | ---: | ---: | ---: |
| Gemma 3 Q4_K_M | 4.16 | 1.62 | 1.48 | 14.75 + 5.36 | 21.59 |
| Gemma 3 Q8_0 | 7.62 | 1.61 | 1.39 | 14.99 + 6.49 | 22.87 |
| LFM Q4_K_M | 12.75 | 7.23 | 4.57 | 18.73 + 4.88 | 28.18 |
| Qwen Q4_K_M | 35.72 | 18.45 | 11.72 | 40.90 + 11.46 | 64.09 |

Use the phone when the input is already there or can be reused. For a
single file round trip the laptop wins. These times exclude download,
HF conversion, hash checks, calibration and refinement. The pinned
[llama.cpp quantizer](https://github.com/ggml-org/llama.cpp/blob/b44d81ddf5fb80e6befc4946a67efa901aa51bf0/src/llama-quant.cpp#L869-L929)
packs weights in CPU threads. It has no Vulkan, OpenCL or Hexagon packing
path to time.

Gemma 3 Q8_0 was byte-identical across both CPUs. Its laptop times
ranged from 4.53 to 7.83 seconds. The phone produced identical hashes
with four and eight threads for all four models tested. Between
laptop and phone, 0.004% of the Gemma 3 Q4_K_M bytes, 0.045% of LFM and
0.038% of Qwen differed. All prediction trials used the laptop files.

Gemma 4 E2B was a separate single run. Converting the verified 10.25 GB
checkpoint to a text-only 9.30 GB BF16 GGUF and checking the two embedding
tables took about 318 seconds. Q4_K_M then took 223.64 seconds on three
laptop threads. Both token tables use Q6_K and occupy 2.26 GB combined.
I did not transfer the 9.30 GB BF16 file to the phone for quantization.

## Replay protocol

* Lokey `665fee037` and the [pinned Android runtime](BUILD.md) at
  `f74878cc3` ran [native word search](../app/src/main/c/lokey.c). The
  separate quantizer used [upstream llama.cpp](https://github.com/ggml-org/llama.cpp/commit/b44d81ddf5fb80e6befc4946a67efa901aa51bf0)
  at the start of the experiment. No runtime or catalog changes are required.
* Replay the [72 synthetic replies](../app/src/androidTest/assets/phrase-replies.txt)
  in fixture order. Reset between sentences. Supply the language label
  and all previous words to the app prompt. For every word after the first,
  run a next-word query. If it has four or more characters, immediately
  run a second query with the first two characters. That query can reuse
  the cached context. Use the reference word to advance even after misses.
* Score exact, case-sensitive word matches. Count empty results as misses.
  There is no dictionary reranking, typo correction, language detection,
  screen context, UI callback or debounce. A plausible synonym still misses.
  Results describe these short replies and this device.
* The 240 ms expansion budget starts after the prompt and root search.
  An ongoing decode can overrun it. Elapsed time covers the full native
  call. The app can deliver suggestions earlier. Speed affects how many
  paths get explored and can change the ranking.

### Reproduce

[Raw runs](benchmarks/base/) contain the phone model, fixture, probe and
GGUF hashes, model size, load time and each query's elapsed milliseconds
and returned words. The timing JSON files hold CPU and USB measurements.
The [model checksums](benchmarks/base/models.sha256) are relative to
`.local/base-vs`, with the two current downloads in `.local/models`.
Run from the repository root with Python 3.11 or newer.

```sh
runs=docs/benchmarks/base
python3 tools/bench-prediction.py "$runs/lfm-instruct.json.gz" "$runs/lfm-Q4_K_M.json.gz"
python3 tools/bench-prediction.py "$runs/g3-Q4_K_M.json.gz" "$runs/g3-Q8_0.json.gz"
python3 tools/bench-prediction.py "$runs/ud-qwen-instruct.json.gz" "$runs/ud-g3-Q8_0.json.gz"
```

For a new replay, [build the Android runtime](BUILD.md) and follow the
[BF16 conversion instructions](../tools/quantization/README.md).
Use the arm64 directory from your local release build and the serial
reported by ADB. The probe runs in its own temporary directory on the
phone and leaves installed models alone.

```sh
python3 tools/build-native-probe.py tools/hexagon-keyboard-bench.c \
    --build app/.cxx/Release/472c6h49/arm64-v8a
python3 tools/bench-prediction.py --serial "$SERIAL" \
    --model .local/base-vs/gemma-3-270m-Q8_0.gguf --output .local/g3-replay.json.gz
```

For the seven-language run add `--ud .local/no-model/corpora` and use
a new output file. Use the [UD 2.18 source list](../app/src/main/assets/context/sources.json),
replacing `-train.conllu` with `-test.conllu` in the filenames and URLs.
The `ud-*` results include SHA-256 values for the test files and save
sentence number, language, prefix flag, time, list length and correct
rank (zero for a miss). They omit the text. Summaries work offline
without downloading the corpora.
