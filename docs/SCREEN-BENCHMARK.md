# Screen context on LFM and Qwen

These measurements use a OnePlus 15 (CPH2747, Android API 37) with LFM2.5
350M Q4_K_M and Qwen3.5 0.8B Q4_K_M. The same ARM64 debug build includes
both CPU and Hexagon. Each model load forces one backend and verifies
`CPU` or `HTP0`. All conversations and edits are synthetic.

[Liquid AI](https://huggingface.co/LiquidAI/LFM2.5-350M) lists English
and Spanish among nine languages for this checkpoint. It omits Italian.
Use English and Spanish to assess LFM in listed languages. Its
Italian and bilingual rows are exploratory. [Qwen3.5-0.8B](https://huggingface.co/Qwen/Qwen3.5-0.8B)
advertises coverage of 201 languages and dialects.

## First letter

The worker can process the screen prefix as soon as the keyboard opens on
an empty field. To isolate how much time this can hide, the test resets
the model cache and alternates the order of two runs for each of 12
prompts across English, Italian and bilingual chats. One starts with an
empty cache. In the other, the 32-token
conversation and newline have already been processed when the first
character arrives. Each cell gives median milliseconds from that character
to the first three settled words, or to search completion when the result
cannot be sent early. The full search continues to prepare later suggestions.

| Model | Backend | Cold first | Prefilled first | Cold full | Prefilled full |
|---|---|---:|---:|---:|---:|
| LFM | CPU | 516 | 205 | 562 | 252 |
| LFM | Hexagon | 178 | 154 | 268 | 248 |
| Qwen | CPU | 789 | 126 | 915 | 257 |
| Qwen | Hexagon | 170 | 113 | 312 | 256 |

This is the benefit **if prefill finishes before the first letter**. It
excludes capture, model loading, dictionary scheduling, any unfinished
prefill and drawing. The timing for a person who immediately starts
typing depends on that overlap. The original 20-reply measurement in
[Screen context](SCREEN-CONTEXT.md) timed a different, longer path.

## Fixed budgets

The [fixture](../app/src/androidTest/java/org/lokey/app/ScreenMatrix.kt)
contains 40 replies, ten each in English, Spanish, Italian and bilingual chats.
Half the bilingual prompts have Italian messages and an English reply,
and half reverse the direction. Each reply has three histories. One gives
a helpful clue, one discusses unrelated curtains and one suggests a
plausible alternative. The clue moves between the newest message and
four messages back. Each history has six successive next-word trials.
The test appends the intended word regardless of the previous result.

That gives **720 positions per model, backend and fixed budget**. The
no-context control tests each of the 240 reply positions once, since
all three inputs would be identical. The observations within each reply
are correlated. The score measures recall of one expected word per
position. Other reasonable answers count as misses. There are 15,360
scored predictions across the four model/backend pairs. Spanish was run
in a separate batch with the same app, metrics and measurement procedure.

The benchmark calls the same native tokenizer, prefill and single-word
search as the keyboard. It uses the intended reply language, resets
state between conversations and reuses it across the six positions.
It scores the first three usable model words case-insensitively. A
timeout with no complete word counts as a miss. The keyboard may also
supply dictionary candidates, spelling corrections and personalization.
Those paths and automatic language detection are outside these scores.

The early result must match the final search's first three words exactly.
If filtering removes one, the full search time is used. Prefill time
includes extracting the suffix and processing the prefix once per
conversation. First and full times measure incremental model work after
prefill. PSS is the median of process samples taken after each reply.
It excludes memory held outside the process, including some accelerator
allocations.

### Choosing a budget

**Keep 32 tokens fixed for now.** Qwen gained 50 helpful-history hits on
CPU (88 to 138 out of 240) and 52 on Hexagon (89 to 141). On Hexagon
the 128-token prefix yielded 161 helpful-history hits and the best overall
top-three score. Its median prefill cost 119 ms, up from 57 ms at 32.
On CPU the corresponding prefill went from 868 to 2,720 ms. A larger
default would penalize people who start typing immediately. At 64 tokens
Qwen had its best top-one result on both backends. These differences
come from a small set of conversations on one device.

**Prefer Qwen for Screen Context.** Even limiting LFM to English and
Spanish, helpful history at 32 tokens gave 36/120 on CPU and 35/120
on Hexagon, up from 31 and 30 without history. Unrelated history
scored only 23/120 on each backend. Across all three history types and
the two listed languages, the 32-token LFM score fell to 82/360 on CPU
and 81/360 on Hexagon. Italian alone does not explain the regression.
The app leaves model selection to the user. For LFM, leave Screen context
off unless highly relevant messages are typical.

Early publication was possible in 14,161 of the 15,360 trials (92.2%).
All early results matched the completed top three. Eighteen searches
returned no word, all on LFM, and were scored as misses. The times below
include these searches. Each measurement used one pass through the
fixture. Device load and thermal variation can affect small differences.

### Top-three hits by language

Each cell gives the **helpful / irrelevant / misleading** counts, each
out of 60. Off uses the identical 60 positions once. Mixed means an
English message with an Italian reply or the reverse.

| Model | Backend | Tokens | English | Spanish | Italian | Mixed |
|---|---|---:|---:|---:|---:|---:|
| LFM | CPU | Off | 16 | 15 | 13 | 14 |
| LFM | CPU | 16 | 14 / 11 / 10 | 13 / 12 / 14 | 8 / 7 / 6 | 10 / 7 / 8 |
| LFM | CPU | 32 | 17 / 11 / 9 | 19 / 12 / 14 | 9 / 5 / 8 | 9 / 8 / 10 |
| LFM | CPU | 48 | 17 / 11 / 9 | 13 / 13 / 14 | 15 / 8 / 10 | 8 / 7 / 8 |
| LFM | CPU | 64 | 17 / 11 / 12 | 15 / 12 / 11 | 13 / 7 / 9 | 7 / 5 / 7 |
| LFM | CPU | 128 | 20 / 10 / 10 | 21 / 11 / 11 | 14 / 7 / 7 | 6 / 5 / 7 |
| LFM | Hexagon | Off | 16 | 14 | 13 | 13 |
| LFM | Hexagon | 16 | 15 / 11 / 11 | 12 / 14 / 16 | 8 / 7 / 6 | 12 / 8 / 9 |
| LFM | Hexagon | 32 | 17 / 12 / 10 | 18 / 11 / 13 | 9 / 5 / 8 | 9 / 8 / 10 |
| LFM | Hexagon | 48 | 16 / 10 / 10 | 14 / 12 / 14 | 14 / 8 / 11 | 8 / 6 / 8 |
| LFM | Hexagon | 64 | 17 / 10 / 13 | 15 / 11 / 11 | 13 / 7 / 9 | 6 / 6 / 8 |
| LFM | Hexagon | 128 | 20 / 9 / 10 | 18 / 13 / 12 | 14 / 7 / 7 | 5 / 6 / 6 |
| Qwen | CPU | Off | 23 | 22 | 17 | 26 |
| Qwen | CPU | 16 | 29 / 23 / 23 | 30 / 23 / 25 | 25 / 19 / 20 | 30 / 25 / 26 |
| Qwen | CPU | 32 | 33 / 23 / 24 | 35 / 24 / 26 | 33 / 20 / 21 | 37 / 25 / 28 |
| Qwen | CPU | 48 | 33 / 24 / 25 | 37 / 26 / 27 | 32 / 19 / 21 | 39 / 25 / 28 |
| Qwen | CPU | 64 | 35 / 24 / 23 | 41 / 25 / 26 | 31 / 20 / 21 | 42 / 26 / 28 |
| Qwen | CPU | 128 | 40 / 25 / 25 | 40 / 24 / 26 | 36 / 19 / 19 | 43 / 25 / 27 |
| Qwen | Hexagon | Off | 22 | 21 | 18 | 28 |
| Qwen | Hexagon | 16 | 30 / 24 / 23 | 30 / 23 / 26 | 26 / 21 / 20 | 30 / 25 / 26 |
| Qwen | Hexagon | 32 | 35 / 23 / 23 | 36 / 26 / 26 | 32 / 20 / 21 | 38 / 25 / 28 |
| Qwen | Hexagon | 48 | 35 / 26 / 25 | 37 / 26 / 27 | 32 / 19 / 21 | 39 / 26 / 28 |
| Qwen | Hexagon | 64 | 35 / 25 / 24 | 41 / 26 / 26 | 32 / 19 / 20 | 42 / 25 / 28 |
| Qwen | Hexagon | 128 | 40 / 25 / 25 | 41 / 26 / 28 | 36 / 19 / 20 | 44 / 25 / 27 |

### Cost and accuracy across all four groups

Top 1 and top 3 are percentages over 720 trials per row, or 240 with
context off. All times are in milliseconds. Prefill and full search
show medians. First gives the median and 95th percentile of the first
result, including full search time for misses. Early gives the percentage of trials in which the first
three usable words could be published before search completion.

| Model | Backend | Tokens | Top 1 | Top 3 | Prefill | First p50 / p95 | Full | Early | PSS MiB |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| LFM | CPU | Off | 14.2% | 24.2% | 0 | 68 / 262 | 267 | 94.2% | 300 |
| LFM | CPU | 16 | 12.1% | 16.7% | 232 | 77 / 276 | 274 | 88.9% | 301 |
| LFM | CPU | 32 | 9.9% | 18.2% | 366 | 88 / 273 | 271 | 87.8% | 303 |
| LFM | CPU | 48 | 10.0% | 18.5% | 429 | 83 / 272 | 271 | 88.8% | 306 |
| LFM | CPU | 64 | 10.4% | 17.5% | 702 | 94 / 275 | 273 | 88.1% | 308 |
| LFM | CPU | 128 | 10.1% | 17.9% | 1475 | 112 / 292 | 276 | 79.6% | 316 |
| LFM | Hexagon | Off | 14.2% | 23.3% | 0 | 53 / 255 | 260 | 94.2% | 113 |
| LFM | Hexagon | 16 | 11.1% | 17.9% | 22 | 58 / 261 | 262 | 90.1% | 115 |
| LFM | Hexagon | 32 | 9.6% | 18.1% | 22 | 62 / 259 | 260 | 89.6% | 115 |
| LFM | Hexagon | 48 | 9.7% | 18.2% | 25 | 64 / 264 | 263 | 88.8% | 117 |
| LFM | Hexagon | 64 | 10.7% | 17.5% | 26 | 62 / 261 | 261 | 89.2% | 118 |
| LFM | Hexagon | 128 | 9.6% | 17.6% | 47 | 79 / 268 | 265 | 84.7% | 124 |
| Qwen | CPU | Off | 20.4% | 36.7% | 0 | 148 / 301 | 294 | 99.2% | 751 |
| Qwen | CPU | 16 | 24.6% | 41.4% | 502 | 186 / 287 | 332 | 96.2% | 753 |
| Qwen | CPU | 32 | 26.9% | 45.7% | 868 | 186 / 293 | 331 | 95.8% | 755 |
| Qwen | CPU | 48 | 27.8% | 46.7% | 1225 | 188 / 309 | 332 | 95.8% | 757 |
| Qwen | CPU | 64 | 30.3% | 47.5% | 1594 | 188 / 310 | 332 | 95.4% | 760 |
| Qwen | CPU | 128 | 29.6% | 48.5% | 2720 | 170 / 298 | 317 | 94.7% | 765 |
| Qwen | Hexagon | Off | 20.4% | 37.1% | 0 | 138 / 197 | 286 | 99.6% | 235 |
| Qwen | Hexagon | 16 | 23.6% | 42.2% | 60 | 156 / 197 | 311 | 97.9% | 235 |
| Qwen | Hexagon | 32 | 27.4% | 46.2% | 57 | 140 / 193 | 287 | 97.4% | 248 |
| Qwen | Hexagon | 48 | 28.1% | 47.4% | 63 | 156 / 214 | 311 | 96.8% | 250 |
| Qwen | Hexagon | 64 | 30.1% | 47.6% | 68 | 139 / 204 | 305 | 96.7% | 259 |
| Qwen | Hexagon | 128 | 29.7% | 49.4% | 119 | 148 / 256 | 309 | 95.6% | 258 |

## Typing and cache checks

On the same phone, the Qwen Hexagon stable-suggestion check published
the dictionary at 85 ms and replaced it once with neural suggestions.
The next prefix hit the cache in 4.93 ms. The fast-typing regression
passed 100 overlapping pairs each for letters, spaces and punctuation.
The [earlier replay](SCREEN-CONTEXT.md#typing) compares edit delivery
with the original keyboard. These checks cover separate parts of the
typing path. Native timings above exclude touch and display latency.

The probability regression compared cached and cold ranking on each
backend. The maximum absolute probability difference on CPU was zero.
On Hexagon it was 0.0044 for LFM and 0.0086 for Qwen. Backend rounding
and the search deadline can affect the final word list. A separate check
requires every early callback to agree with its own completed search.

## Same-app switching

The [live test](../app/src/androidTestGithubFull/java/org/lokey/app/ScreenLive.kt)
temporarily selects an isolated Lokey IME and starts a
[chat activity](../tools/typing-benchmark/src/main/java/org/lokey/benchmark/ChatFixture.kt)
in another process. Android test automation supplies real accessibility
events and windows scoped to that activity. The test uses Lokey's event
handler, worker, extractor, prediction engine and keyboard view. It never
enables an accessibility service in system settings.

The test opens an empty field, checks that prefill starts, enters a draft
one character at a time and changes threads with the window, editor and
draft unchanged. It switches once with visible predictions, then repeats
three round trips that switch back before the new prediction is ready.
It checks that context, word caches, current results and visible suggestions
are empty at invalidation, and that fresh predictions correspond to the
destination. It also checks a delayed incoming message and IME dismissal.

| Model on Hexagon | Switches | Stale state at invalidation | Time from switch action to first clear | Event handler |
|---|---:|---:|---:|---:|
| LFM | 7 | 0 | 5–19 ms | 0–1 ms |
| Qwen | 7 | 0 | 4–15 ms | 0–1 ms |

The 501 ms event in both [LFM](benchmarks/screen-context/live-lfm.json)
and [Qwen](benchmarks/screen-context/live-qwen.json) traces is the initial
window-state notification. It arrived during the typing sequence and
caused one extra invalidation. The switch measurements start just before
the fixture's button action. They do not measure display scanout. Each
event row records Android event type, time to delivery, main-thread queue
time and handler time in milliseconds.

**Release scope.** This exercises actual transitions with Android test
automation. The regular system binding, third-party apps, animations and
transitions without timely events remain unverified. Android supplies no
universal thread identity. Old suggestions may remain visible until an
event reaches the IME. Keep real messaging-app checks in the GitHub Full
release checklist and do not infer universal isolation from this fixture.

## Reproduce

Use the [Hexagon build prerequisites](BUILD.md) and a test phone with a
supported DSP. The init script gives the two apps isolated application IDs.
Install the three debug APKs and stage the same two GGUF files from local
storage. The commands below assume a single connected device.

```sh
./gradlew -I tools/screen-test.gradle -PlokeyHexagonSdk=/path/to/sdk \
  :app:assembleGithubFullDebug :app:assembleGithubFullDebugAndroidTest \
  :typing-benchmark:assembleDebug
adb install -r app/build/outputs/apk/githubFull/debug/app-githubFull-debug.apk
adb install -r app/build/outputs/apk/androidTest/githubFull/debug/app-githubFull-debug-androidTest.apk
adb install -r tools/typing-benchmark/build/outputs/apk/debug/typing-benchmark-debug.apk
pkg=org.lokey.app.fasttyping.screencheck
adb shell run-as "$pkg" mkdir -p files/models
for model in LFM2.5-350M-Q4_K_M.gguf Qwen3.5-0.8B-Q4_K_M.gguf; do
  adb shell -T "run-as $pkg sh -c 'cat > files/models/$model'" < "$model"
done
python3 tools/bench-screen.py live --serial SERIAL
python3 tools/bench-screen.py matrix --serial SERIAL
for mode in probability stablesuggestions fasttyping screencontext; do
  adb shell am instrument -w -e mode "$mode" "$pkg.test/org.lokey.app.KeyboardTest"
done
adb uninstall "$pkg.test"
adb uninstall "$pkg"
adb uninstall org.lokey.benchmark.screencheck
```

Leave the phone unlocked and idle for the live test. The runner restores
the original IME. The longer matrix runs without opening a screen and
saves one JSON file per cell in `artifacts/screen-context`. Use a fresh
`--output` directory after a code, device or model change.

The [summary](benchmarks/screen-context/matrix.json) uses the language
order English, Italian, bilingual, Spanish and the history order helpful, irrelevant,
misleading. Each row of `by_language_context` gives one language group's
hit counts out of 60 per history, or a single count for the control.
To regenerate it from the [compressed observations](benchmarks/screen-context/raw.json.gz)
without a phone, run the following command.

```sh
python3 tools/bench-screen.py summary --output docs/benchmarks/screen-context
```

Each raw row contains the topic, language group, history group, prefill
milliseconds, PSS in MiB and six steps. A step records the target position
(zero for a miss), first time, full time and whether early publication
was possible. The first-letter rows contain first and full times.
