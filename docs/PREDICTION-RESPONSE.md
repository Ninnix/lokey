# Prediction response on the OnePlus 15

A new key can use a previous search's leading words as soon as they settle.
If the draft diverges, the old search yields at the next decoding step.
The keyboard keeps its ordinary 85 ms dictionary fallback. An individual
native decode or prompt prefill can still delay the next neural request.

These measurements use a OnePlus 15 (CPH2747, Android API 37) with
LFM2.5-350M and Qwen3.5-0.8B in Q4_K_M. The baseline is `81f3db4`,
which repairs the standalone benchmark without changing Android scoring.
The updated typing build is `85f9f30`. The swipe integration and
standalone comparison use `20a9799`.
All input is synthetic. No accessibility service or change of keyboard
is required for these tests.

## First usable result

CPU debug builds, 20 English replies per row per model. The same combined
prompt was prefetched before each trial. For the first two rows, a second
request arrived 55 ms after the first. Timings start at that second
request and end at its first neural callback, in milliseconds. They
exclude the dictionary and rendering. The third row starts at the initial
request with multi-word suggestions enabled. The last row includes only
the five replies per model that produced a phrase on both builds.

| Median ms | LFM before | LFM after | Qwen before | Qwen after |
|---|---:|---:|---:|---:|
| Continue with the first letter | 104.7 | 25.8 | 656.6 | 50.3 |
| Replace draft with a different stem | 566.1 | 124.5 | 703.6 | 280.3 |
| First word with phrases enabled | 45.5 | 48.0 | 105.7 | 107.3 |
| First phrase when offered | 335.6 | 87.5 | 365.9 | 174.4 |

Continuing a word took 579.0 → 180.6 ms at p95 for LFM and
742.7 → 74.4 ms for Qwen. Replacing the draft took 624.4 → 159.7 ms
and 753.9 → 307.2 ms respectively. The LFM continuation median is
sensitive to how often the first result is ready within 55 ms.

All 120 paired trials kept the target's rank or miss and the same phrase
text. LFM put the target first in 48/60 and in the first three in 52/60.
Qwen scored 57/60 and 60/60. The replacement task repeats the same new
draft with different histories. This measures cancellation more directly
than general language quality. No old callback reached a replacement
request. The phrase sample is small. A phrase may arrive early only
when the leading single words settle. Shorter lists benefit from skipping
paths below the existing score cutoff.

## Ambiguous swipes

Each model scored the same 320 QWERTY traces under three histories.
The 40 conversations span English, Italian, bilingual English/Italian
and Spanish. Two words per conversation each have four traces, from
exact key centers through seeded offsets up to 0.9 key widths. The path,
language, lexicon and up to 16 geometric candidates stay fixed as the
history changes. The on-device baseline recorded both sets of model
scores before enabling the swipe change. The replay compares ranking
rules on those same scores. The clue moves between the latest message and earlier
turns, so some clues fall outside the 32-token suffix. These are simulated
gestures and the three histories reuse the same paths.

The original score adds 0.16 times the typed prompt's token score to
the gesture score. The fork uses the combined prompt at that weight.
On even-numbered topics we compared weights and caps, then used 0.28
with a maximum difference of eight log-score units on the odd topics.
A gesture lead over 2.24 survives any model preference. The **typed
control** applies the same weight and cap to editor-only scores to
separate the effect of tuning from the effect of the screen.

| Held-out first choices out of 160 | Original | Fork | Typed control | Warm screen |
|---|---:|---:|---:|---:|
| LFM, helpful | 122 | 122 | 125 | 126 |
| LFM, unrelated | 122 | 121 | 125 | 122 |
| LFM, misleading | 122 | 121 | 125 | 124 |
| Qwen, helpful | 132 | 137 | 133 | 142 |
| Qwen, unrelated | 132 | 133 | 133 | 137 |
| Qwen, misleading | 132 | 134 | 133 | 138 |

Across all 320 helpful traces per model, first choices improved from
252 to 270 for LFM and from 268 to 289 for Qwen. LFM with unrelated
messages gained 13 correct first choices and lost 10. Its top-three
coverage fell from 297 to 294. On the held-out LFM topics the typed
control was stronger on unrelated and misleading messages. The evidence
for screen text itself is stronger on Qwen.

Median warm ranking time for the union of each word's candidate pools
was 0.75 ms on LFM and 0.66 ms on Qwen. This excludes geometry and
prefill. The keyboard uses the combined scores only for an exact warm
prompt, otherwise it retains the original typed scoring. The GitHub Full
`screencontext` test checks a noisy swipe for “pizza” with a cold and a
warm prompt, then changes conversations while a swipe is pending.

## Standalone native completion

The C tool calls `complete` with a null result sink. Returning words
previously dereferenced it while checking for optional score storage.
The native test now checks empty and nonempty output without JNI.

Each build ran nine prompts three times on each model and backend,
then repeated in reverse build order. The table uses 28 warm English
trials per cell following the convention in `tools/bench-hexagon.py`.
This tool waits for the full list and does its own prompt processing.
There is no early callback, phrase request or interrupted typing here.

| Full search ms | Median before | Median after | Mean before | Mean after |
|---|---:|---:|---:|---:|
| LFM CPU | 302.6 | 322.1 | 309.0 | 261.6 |
| LFM Hexagon | 269.7 | 262.2 | 268.5 | 206.6 |
| Qwen CPU | 392.0 | 421.5 | 406.9 | 396.5 |
| Qwen Hexagon | 339.3 | 350.3 | 337.8 | 330.8 |

A few decisive prompts finished much sooner. Three full-search medians
increased and many prompts continued to spend the 240 ms search budget.
Frequency, thermal state and per-decode time can change how far the search
gets. These runs do not establish a uniform throughput gain.

Including cold and Italian cases, the first word agreed in 216/216
before/after pairs on the same backend. The leading three agreed in
215/216. One Qwen CPU run kept “azzurra” but omitted “azzurro” for
“azzu”. Complete lists matched in 156/216 pairs.

## Reproduce

Replay the [recorded inputs and timings](benchmarks/screen-context/response)
without a device.

```sh
python3 tools/bench-screen.py replay --output docs/benchmarks/screen-context/response
```

For a new run, follow the [isolated setup](SCREEN-BENCHMARK.md#reproduce)
using the CPU build without the Hexagon SDK flag. Only the app and test APKs
and the two models are needed. To test the baseline, use `81f3db4` with
the current test files `KeyboardTest.kt`, `ScreenBench.kt`, `ScreenMatrix.kt`
and the Python runner. Install each pair of APKs in order. Collect
`before` on the baseline and the remaining files on the updated build.

```sh
out=artifacts/response
python3 tools/bench-screen.py rapid --serial SERIAL --output "$out/before"
# Install the updated isolated APKs here.
python3 tools/bench-screen.py rapid --serial SERIAL --output "$out/after"
python3 tools/bench-screen.py swipes --serial SERIAL --output "$out"
python3 tools/bench-screen.py replay --output "$out"
```

Rapid rows hold scene, mode, first word and phrase times in microseconds,
target rank (zero for a miss), the first list and the offered phrase.
Swipe rows hold language group, topic, word index, history, path variant,
zero-based target index (−1 for a geometry miss), warm ranking time in
microseconds and triples of geometry, typed and screen scores multiplied
by 10,000. The optional `native.json.gz` groups the standalone trial JSON
by model and backend. The build order was `fix`, `speed`, `speed2`, `fix2`.
Only the synthetic trial files are included.
