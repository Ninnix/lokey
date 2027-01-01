# Multi-word suggestions with typed text alone

**Leave this option off by default.** The rule we chose saved an
estimated 9 taps out of 4,945 (0.18%). Eight of the nine exact matches
were in routine expressions. None matched in ordinary chat. Offering
phrases more often displaced useful single words and cost taps.

With the switch on and no screen prefix, Lokey waits for four words in
the current sentence and a space. It tries a two-word continuation when
the first word scores at least −0.5 and fewer than three neural choices
are available. It also respects the number of visible suggestion slots.
The score comes from the existing ranking pass. It uses the first token's
log probability with a 0.18 penalty per additional token in that word.
It does not estimate the probability of the entire phrase.

When GitHub Full supplies a conversation prefix, the separate
[contextual behavior](KEYBOARD.md#multi-word-suggestions) remains available.
This experiment covers only typed text.

## Results on a OnePlus 15

The Play debug build ran on a OnePlus 15 (CPH2747, Android API 37) with
ARM dot product instructions on CPU. Both LFM2.5 350M and Qwen3.5 0.8B
used Q4_K_M weights. Each model saw 602 word boundaries. With just the
single-word choices, the simulated cost was 2,599 taps for LFM and 2,346
for Qwen. Positive savings mean fewer taps.

| Model | Minimum typed | Phrase length | Additional rule | Decoder calls | Exact / offered | Taps saved | Extra ms per boundary | Median ready ms |
|---|---:|---:|---|---:|---:|---:|---:|---:|
| LFM | 1 | 2–3 | None | 501 | 13 / 384 | −39 | 23.53 | 290 |
| LFM | 4 | 2–3 | None | 330 | 10 / 251 | −40 | 15.05 | 289 |
| LFM | 4 | 2 | None | 330 | 16 / 251 | −37 | 15.05 | 289 |
| LFM | 4 | 2 | Score | 90 | 12 / 75 | −8 | 4.06 | 289 |
| LFM | 4 | 2 | Score and free neural slot | 28 | 7 / 24 | +7 | 1.31 | 287 |
| Qwen | 1 | 2–3 | None | 551 | 23 / 459 | −69 | 62.49 | 376 |
| Qwen | 4 | 2–3 | None | 337 | 21 / 267 | −29 | 36.27 | 372 |
| Qwen | 4 | 2 | None | 337 | 30 / 267 | −26 | 36.27 | 372 |
| Qwen | 4 | 2 | Score | 29 | 5 / 24 | +5 | 3.41 | 373 |
| Qwen | 4 | 2 | Score and free neural slot | 8 | 2 / 7 | +2 | 0.97 | 377 |

Waiting for four words alone gave 31 exact matches in 518 offers (6%).
It also hid 27 correct third choices. Adding the score and slot checks
and limiting the phrase to two words gave 9 matches in 31 offers (29%)
and reduced estimated decoder calls from 667 to 36. With a 300 ms cutoff
for the next key, only 19 LFM offers and no Qwen offers arrived in time.

| Final rule | Boundaries across both models | LFM exact / offered | Qwen exact / offered |
|---|---:|---:|---:|
| English | 412 | 6 / 12 | 2 / 4 |
| Italian | 398 | 0 / 2 | 0 / 1 |
| Spanish | 394 | 1 / 10 | 0 / 2 |
| Routine | 380 | 6 / 10 | 2 / 3 |
| Chat | 410 | 0 / 8 | 0 / 4 |
| Specific details | 414 | 1 / 6 | No offers |

The language and topic rows group the same replies in two ways. The
[language coverage notes](SCREEN-BENCHMARK.md) explain why Italian
results for LFM are exploratory.

## What the replay measures

The [fixture](../app/src/androidTest/assets/phrase-replies.txt) contains
72 synthetic replies, eight per topic in each language. The test supplies
the target language, resets model state at each reply and reuses it
within that reply. At each space from the first word through the
penultimate word it feeds the intended text, even after a miss. The last
space tests whether the model offers a phrase when only one word remains.

The device ran the actual single-word search, ranking and continuation
decoder. The replay applies alternative rules to those same results.
It counts offers at every boundary. For tap costs, it accepts an exact
case-sensitive phrase in one tap and skips the consumed words. Otherwise
it accepts an exact visible single word in one tap or charges a tap per
character plus a space. The first typed word is common to both paths and
excluded. A phrase uses the third slot.

Extra time averages the measured continuation work over **all** boundaries,
including zeros for skipped calls. Ready time measures the median from
starting the word search to finishing an offered phrase. Singles can
arrive earlier. The two-word replay truncates valid longer offers and
charges their full measured decoding time. The installed decoder stops
at two words, so its timing and some offers can differ.

These are estimates from synthetic replies on one phone. They exclude
drawing, keyboard scheduling, corrections, learning and the dictionary,
whose suggestions can still lose a slot. The simulation assumes perfect
acceptance of correct phrases and no accidental taps. Alternating sets of
three translations gave trial and holdout splits of 300 and 302 positions
per model. The final rule matched 5 of 17 offers on the trial split and
4 of 14 on the holdout. We added the slot check after inspecting both
splits, so there is no independent validation of the final rule.

## Reproduce

Replay the [recorded results](benchmarks/phrase-replies.json.gz) with
Python's standard library. The final rule is the `4 protect` row under
`max words 2` for each model.

```sh
python3 tools/bench-phrases.py
python3 tools/bench-phrases.py --group Italian
python3 tools/bench-phrases.py --group chat --split holdout
python3 tools/bench-phrases.py --deadline 300
```

For fresh measurements on a test phone, build and install the isolated
Play variant. Download both text models in that install. Accessibility
and keyboard activation are unnecessary.

```sh
./gradlew -I tools/screen-test.gradle :app:assemblePlayDebug :app:assemblePlayDebugAndroidTest
adb -s SERIAL install -r app/build/outputs/apk/play/debug/app-play-debug.apk
adb -s SERIAL install -r app/build/outputs/apk/androidTest/play/debug/app-play-debug-androidTest.apk
python3 tools/bench-phrases.py --serial SERIAL --data /tmp/replies.json.gz
```

Each model's rows store the zero-based fixture line, words typed, up to
three singles, validated phrase, ranking scores, milliseconds to first
words, milliseconds through ranking and additional phrase milliseconds
(`null` for an ineligible first word). Only the test fixture supplies text.
