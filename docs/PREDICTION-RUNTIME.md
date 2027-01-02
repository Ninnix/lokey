# Prediction speed and parity

The [two Base downloads](MODELS.md) ran on a OnePlus 15 (CPH2747) with
the screen off. These timings cover native inference and word search.
Foreground keyboard latency also depends on power state, cache hits,
dictionary ranking and the UI.

## Gemma 3 on Hexagon v81

The [original charging run](benchmarks/prediction-charging.json) took
104.1 ms to settle the first suggestions on Hexagon and 59.8 ms on CPU.
In a single-token trace, all 313 operations ran in one Hexagon batch.
Projecting onto the 262,144-token vocabulary took 4.31 of its 9.28 ms.
Switching the power mode to burst sped up the DSP but left the host
scoring work almost unchanged.

The CPU normalizes the logits and sums the probability of 158,166 possible
word endings. In a separate diagnostic these two passes took 12.0 ms after
a blocking DSP wait and 1.5 ms after a CPU decode. The host usually resumed
at 538 MHz after blocking. Continuous polling kept it at 2.44 GHz and
reduced those passes to 1.5 ms. The clocks and timings varied with power
state.

Lokey now polls for at most 16 ms per decode while evaluating the prompt
and the first three search steps. A reply ends the wait immediately.
After the limit, the pinned backend resumes its blocking queue read.
This only applies to Gemma 3 on v81. The deadline is thread-local so
speech can use the same backend concurrently. The model, power mode,
search limits and scoring math are unchanged.

### What changed on the OnePlus

The [v81 measurements](benchmarks/gemma-hexagon.json) used the same
Gemma 3 Q8_0 and balanced power mode throughout. The phone was charging
and reported a 1.50 GHz maximum on its fastest cores during these runs.
Each row shows median milliseconds to the first settled suggestions or
the end of the search, across 36 requests per configuration.

| Test | Hexagon blocking | Hexagon bounded polling | CPU |
| --- | ---: | ---: | ---: |
| Separate processes, back to back | 86.4 | 59.9 | 67.9 |
| Separate processes, 350 ms pauses | 89.4 | 75.5 | 85.9 |
| Alternating in one process, back to back | 59.2 | 59.1 | 68.6 |
| Alternating in one process, 350 ms pauses | 67.6 | 67.6 | 85.9 |

With pauses and separate launches, the first suggestions came sooner on
all 36 prompts. The full search took 272.3 → 268.7 ms, and the number
ready within 240 ms stayed at 27/36. Median process CPU time per search
rose from 148.3 to 191.8 ms. Battery impact was not measured. Alternating
both waits in a single process showed little difference under the normal
deadline. The improvement depends on the state of the host.

Each test used three passes over 12 inputs. For separate launches we ran
one process per Hexagon mode and pass, reversing their order for pass two.
The back-to-back run reset all inputs and repeated the same order. The
other tests used the original charging sequence with a warm prompt and a
reversed second pass. In the shared process we alternated which wait ran
first on every input. CPU ran separately, once per pause setting for the
original sequence. Both paused rows use that same CPU measurement.

The [full-vocabulary check](../tools/npu-text-parity.c) produced
byte-identical results across both waits on ten prompts and ten restored
continuations. All 36 six-step pairs had identical words and scores.
All four timed runs kept the same top three in all 144 pairs. Lower
results can change when more candidates fit in the window. These checks
compare the two Hexagon waits. CPU and Hexagon can disagree.

### Reproducing the phase timings

Build the [phase probe](../tools/profile-prediction.c) with
`python3 tools/build-native-probe.py tools/profile-prediction.c --build "$ABI_BUILD"`
using a Hexagon-enabled arm64 CMake build. Stage the probe, matching
`libggml-htp-v81.so` and Gemma GGUF in the same directory on the device.
Run these commands there.

```sh
GGML_HEXAGON_OPPOLL=0 ./profile-prediction model.gguf htp 4 blocking.bin
./profile-prediction model.gguf htp 4 bounded.bin
./profile-prediction model.gguf cpu 4 cpu.bin
sha256sum blocking.bin bounded.bin
```

Each probe writes a backend header followed by JSON arrays containing the
pass, prompt index, step, prefill, decode, normalization and boundary sum,
candidate scan, restore, boundary probability and next token ID. Times are
in milliseconds. Discard the first pass. The binary files contain the
normalized prompt scores and raw continuation logits for four prompts.

## Original charging run with ARM dispatch

The test ran 12 inputs three times, reversing their order on the second
pass. Both the old and optimized search used the same dispatch. All
**144 pairs** returned identical words and scores at six search steps.
With the normal deadline, all 144 kept the first suggestion and 141
kept the exact top three. In the remaining three, the third suggestion
changed from Azzurro to azzurro after one extra step on Gemma Hexagon.

The table gives median milliseconds. “Ready” measures the first point
where remaining paths cannot displace the top three. If fewer words settle,
it uses the time the search finishes, including when the result is empty.
“Finish” includes the rest of the candidate search. The 240 ms clock
starts after prefill and initial candidate selection. An in-flight decode
can run past the cutoff.

| Model | Backend | Six steps, finish | Timed, ready | Timed, finish | Ready within 240 ms after optimization |
| --- | --- | ---: | ---: | ---: | ---: |
| Gemma 3 Q8_0 | CPU | 110.2 → 90.8 | 62.5 → 59.8 | 265.7 → 249.2 | 33/36 |
| Gemma 3 Q8_0 | Hexagon | 196.9 → 174.0 | 114.7 → 104.1 | 280.1 → 272.6 | 27/36 |
| Qwen3.5 GSQ-RCO | CPU | 295.5 → 280.4 | 223.1 → 215.7 | 364.8 → 366.5 | 25/36 |
| Qwen3.5 GSQ-RCO | Hexagon | 273.0 → 250.9 | 197.8 → 177.3 | 350.4 → 320.6 | 27/36 |

Qwen CPU reached the first suggestions sooner but spent a median 1.7 ms
longer finishing the timed search. A separate comparison with and without
ARM dispatch gave byte-identical full-vocabulary results for both models
on each backend. The test included 10 prefills and 10 restored decodes
per model and backend.

The separate `dotprod-test` used 256 synthetic vectors per format. Maximum
absolute error versus portable kernels was zero for Q4_K, Q5_K and Q6_K
and 0.000007629 for Q8_0. The output matches above are observations on
these models and prompts. They do not imply bitwise equality for arbitrary
inputs.

## Earlier run with portable CPU kernels

All **48 pairs** returned the same words in the same order and the same
scores at six search steps. The table shows median native milliseconds
over 12 inputs per model and backend. The phone slowed substantially
before its battery ran out. Compare the paired trials within each run.
Power state and runtime configuration both changed between runs.

| Model | Backend | Ready before | Ready after | Finish before | Finish after |
| --- | --- | ---: | ---: | ---: | ---: |
| Gemma 3 Q8_0 | CPU | 274.2 | 248.3 | 400.3 | 374.5 |
| Gemma 3 Q8_0 | Hexagon | 156.8 | 138.0 | 266.8 | 225.8 |
| Qwen3.5 GSQ-RCO | CPU | 1,310.0 | 1,098.6 | 1,637.4 | 1,589.5 |
| Qwen3.5 GSQ-RCO | Hexagon | 287.8 | 240.5 | 431.1 | 356.8 |

### The 240 ms window with portable CPU kernels

Qwen on Hexagon reached the ready point by 240 ms from request start on
8 of 12 inputs, up from 2. Gemma on Hexagon reached it on 9 of 12 in both
versions. Neither model guarantees an end-to-end response within 240 ms.

| Model | Backend | Ready before → after (ms) | Steps before → after | Same top three |
| --- | --- | ---: | ---: | ---: |
| Gemma 3 Q8_0 | CPU | 284.2 → 267.3 | 5 → 6 | 11/12 |
| Gemma 3 Q8_0 | Hexagon | 156.8 → 137.5 | 7 → 8 | 12/12 |
| Qwen3.5 GSQ-RCO | CPU | 976.0 → 912.7 | 2 → 2 | 12/12 |
| Qwen3.5 GSQ-RCO | Hexagon | 307.9 → 235.9 | 6 → 6 | 12/12 |

The first suggestion was unchanged in every timed pair. For 今日は,
Gemma on CPU kept 朝から and added 一日 in a previously empty slot.
The timed Qwen CPU runs returned fewer than three words on all 12 inputs.
Matching incomplete lists is a consistency check only.

## What changed

Completion, spelling and phrase generation reuse the saved prompt with
matching token IDs while holding the text lock. Gemma discards appended
attention rows. Qwen restores the full snapshot, including recurrent state.
The vocabulary scan rejects uncompetitive scores before reading token
strings and skips impossible ASCII continuations for exact prefixes.
Word-ending probabilities still sum in token order. Search limits, edit
distance, word thresholds and normalization are unchanged.

## Checks and data

The [paired measurements](benchmarks/prediction-runtime.json) compare
the initial Base integration and the optimized search in the same native
process. Each prompt started with a reset. The entry marked `warm` had a
prefilled prompt and an empty prefix. The two versions alternated which
ran first. Both used the same loaded GGUF, four CPU threads and the same
Hexagon-enabled runtime in balanced mode. This diagnostic used the portable
CPU kernels. The first six-step pass disabled the clock cutoff. The second
pass kept the production limit of 48 steps or 240 ms.

Each pair is ordered [before, after]. The file lists column names.
Scores include candidates below the output cutoff. Times exclude loading
and output formatting. This small, single-device sample gives no estimate
of language quality.

The [full-vocabulary probe](../tools/npu-text-parity.c) compared 10
prompts at prefill and after decoding one more token. Repeating the decode
after restoring the prompt gave zero maximum error on both backends for
both models. Across CPU and Hexagon, the top token matched on
[20/20 Gemma outputs](benchmarks/gemma-text-parity.json) and
[18/20 Qwen outputs](benchmarks/qwen-text-parity.json). Both Qwen
differences occurred after the extra token. The two backends can produce
different rankings even when each reproduces its own results exactly.

For the in-app check, stage both predictors in a debug installation and
run `tools/device-test.sh probabilitystate`. This compares complete-word
scores and the next prompt extension before and after speculative work.
Run `probability` separately to test the live candidate pool and deadline.
Both checks passed on the charging phone with ARM dispatch enabled.
The low-battery CPU run had failed the candidate count check for Qwen.

An isolated CPU build with the Loina fork merged onto llama.cpp
`1642219b9d39a152f273ed18627efc509affa075` matched all 24 fixed-depth
results from the pinned runtime. Qwen's six-step median completion time
was 2,193.8 ms on the pin and 2,195.8 ms with the merge during that slow
run. The app keeps the existing runtime revision.
