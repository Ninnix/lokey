# Screen context with Learn from typing

GitHub Full uses existing word counts to break close calls when both
switches are on. Both start off. No profile text goes into the prompt.
The [ranking rule](SCREEN-CONTEXT.md#learn-from-typing) keeps the model's
candidate set and reads at most three counts. It cannot retrieve a
personal word that the model did not already offer. While Screen context
is active, the keyboard does not learn from typing or suggestion taps.

## Four settings on the OnePlus 15

The CPU test called the keyboard's prediction engine with automatic
language detection, dictionary fallback and stable suggestions. It
rotated all four settings for each of 40 synthetic replies. Each trial
used the first letter of the target and one history selected by topic
and language group. The learning-only setting used the existing personal
completion code. Both switches together used read-only ranking.
Autocorrect and multi-word suggestions were off.

| Model | Settings | First correct | Top three | First neural result | Cached result |
|---|---|---:|---:|---:|---:|
| LFM | Model | 5 / 40 | 14 / 40 | 116 ms | 0.395 ms |
| LFM | Learn from typing | 8 / 40 | 17 / 40 | 325 ms | 1.428 ms |
| LFM | Screen context | 6 / 40 | 10 / 40 | 309 ms | 0.406 ms |
| LFM | Both | 7 / 40 | 10 / 40 | 307 ms | 0.417 ms |
| Qwen | Model | 10 / 40 | 19 / 40 | 250 ms | 0.385 ms |
| Qwen | Learn from typing | 13 / 40 | 19 / 40 | 404 ms | 1.413 ms |
| Qwen | Screen context | 20 / 40 | 28 / 40 | 680 ms | 0.387 ms |
| Qwen | Both | 22 / 40 | 28 / 40 | 676 ms | 0.414 ms |

Qwen with both settings did best on this small sample. LFM did best
with learning alone. Times are medians after a warmup. Each fresh
request starts with a draft and a cleared conversation cache, so it
includes prompt processing without an opportunity for speculative
prefill. It excludes accessibility capture and drawing. The few
milliseconds separating the two screen modes are within normal
variation. The isolated three-word lookup measured 16 µs median and
17–18 µs at p95 across 1,000 calls per run.

All 320 immediate repeats returned the same first word as the fresh
request. Both the in-memory word counts and the encrypted profile file
were unchanged after each model's run. See the [LFM](benchmarks/screen-context/order-lfm-CPU.json)
and [Qwen](benchmarks/screen-context/order-qwen-CPU.json) results.

## Paired candidate replay

Across 1,920 contextual predictions, the first suggestion matched the
intended word **704 times instead of 671** (36.7% vs 34.9%). The rule
changed 62 first choices. It corrected 33 misses and changed 29 misses
to other misses. It displaced no correct first choice in this replay.
The top-three count stayed at 973. A better first choice can help the
Prediction spacebar action. It need not save taps for someone who
selects any of the three suggestions.

| Model and backend | Context alone | With word counts | Top three | Median time to first words |
|---|---:|---:|---:|---:|
| LFM2.5 350M CPU | 98 / 480 | 110 / 480 | 162 | 76 ms |
| LFM2.5 350M Hexagon | 96 / 480 | 101 / 480 | 163 | 75 ms |
| Qwen3.5 0.8B CPU | 239 / 480 | 249 / 480 | 326 | 157 ms |
| Qwen3.5 0.8B Hexagon | 238 / 480 | 244 / 480 | 322 | 161 ms |

These are paired replays of the same candidate lists. Times measure
the native search after screen prefill, including any typed stem. The
ranking runs on those results. It requires no additional decoding.

| Synthetic conversation | Context alone | With word counts |
|---|---:|---:|
| Helpful | 295 / 640 | 304 / 640 |
| Unrelated | 173 / 640 | 186 / 640 |
| Misleading | 203 / 640 | 214 / 640 |
| English | 194 / 480 | 203 / 480 |
| Italian | 146 / 480 | 156 / 480 |
| English and Italian | 134 / 480 | 138 / 480 |
| Spanish | 197 / 480 | 207 / 480 |

The history and language rows describe the same inputs. As in the
[budget comparison](SCREEN-BENCHMARK.md), Italian is exploratory for LFM.
The main profile includes everyday replies plus travel, food and work
vocabulary. Some words overlap the replies by design. With only the
everyday replies the gain fell to 13 first choices. With a profile
favoring competing words the gain was 15. This small, correlated sample
cannot establish the expected benefit for a person's typing history.

## Choosing the boost

We compared caps on even-numbered CPU topics, keeping the other five
topics and all their translations together for a second check. Counts
below three received no boost. We preferred gaining correct first choices
without displacing correct ones. A larger uniform boost could put
“garden” ahead of “game” after typing “ga”.

| Cap on the log score | Correct out of 480 | Gained | Lost |
|---|---:|---:|---:|
| None | 176 | 0 | 0 |
| 0.25 | 185 | 9 | 0 |
| 0.5 | 183 | 10 | 3 |
| 1 | 186 | 14 | 4 |
| 1.5 | 188 | 16 | 4 |
| 2 | 191 | 21 | 6 |
| 3 | 194 | 28 | 10 |
| 1 after one letter, 0.25 elsewhere | 189 | 13 | 0 |

The last rule improved the remaining CPU topics from 161 to 170 correct
out of 480. The Hexagon runs repeated the same texts on a different
backend. The replay measured word boundaries and one- and two-letter
prefixes. Longer prefixes use the conservative 0.25 cap.

## Method and reproduction

The [fixture](../app/src/androidTest/java/org/lokey/app/ScreenMatrix.kt)
uses 40 synthetic replies, each with three histories and a control
without history. For each reply it tries the first target with zero,
one and two typed letters and a later target with one letter. It
supplies the intended language, checks early scores against the final
search and measures model time with a 32-token conversation prefix.
There are 640 positions for each model and backend, including controls.
Both models use Q4_K_M weights on an Android API 37 OnePlus 15.

The profiles use [synthetic replies](../app/src/androidTest/assets/phrase-replies.txt)
and [word counts](../app/src/androidTest/assets/personal-words.txt).
The general profile uses only replies. The competing profile adds the
last vocabulary group in each language with a count of 24. The regular
profile adds all three groups with their stated counts. The recorded
rows contain only test data. No user messages or personal profiles were
accessed for these measurements.

Replay [CPU](benchmarks/screen-context/personal-cpu.json.gz) or
[Hexagon](benchmarks/screen-context/personal-htp.json.gz) with Python.
The `split` row applies the chosen caps. The `none` rows test the same
reranker without a screen prefix as a control. Ordinary learning can
also insert learned completions, so those rows do not model that feature.

```sh
python3 tools/bench-personal.py docs/benchmarks/screen-context/personal-cpu.json.gz --split holdout
python3 tools/bench-personal.py docs/benchmarks/screen-context/personal-htp.json.gz --profile competing
python3 tools/bench-personal.py docs/benchmarks/screen-context/order-qwen-CPU.json
```

For fresh data, use the [isolated app and instrumentation setup](SCREEN-BENCHMARK.md#reproduce).
Install the CPU build for the CPU and full prediction runs. Install a
Hexagon-enabled build for the HTP run. Use a fresh output directory for
each new run. These modes need no keyboard or accessibility permissions.

```sh
python3 tools/bench-screen.py personal --serial SERIAL --backend cpu --output /tmp/lokey-cpu
python3 tools/bench-screen.py order --serial SERIAL --output /tmp/lokey-cpu
python3 tools/bench-screen.py personal --serial SERIAL --backend htp --output /tmp/lokey-htp
```
