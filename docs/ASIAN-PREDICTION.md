# Gemma 3 and Qwen Base on Asian languages

This comparison uses the [same two Base files](benchmarks/base/models.sha256)
as the [earlier replay](BASE-PREDICTION.md), Gemma 3 270M Q8_0 (292 MB)
and Qwen3.5 0.8B Q4_K_M (535 MB).

**Keep Gemma 3 Q8_0 as the first choice for a three-slot CPU keyboard.**
Qwen came closest to a practical advantage on Korean next words and
Indonesian completions. On the full sample, its accuracy was close to
Gemma's, it returned 141 more empty lists, and it took an extra 300 ms
at the median to finish a fresh next-word query. The two runs used the
same OnePlus 15 and the same search settings. Per-language results are
exploratory. The samples are small and neither run controlled for heat.

## What appeared in the first three slots

Each next-word column counts exact hits out of 120 queries. Prefix
columns show hits out of the eligible targets. The two Chinese rows test
different scripts of the same sentences.

| Language | Gemma next | Qwen next | Gemma prefix | Qwen prefix |
| --- | ---: | ---: | ---: | ---: |
| Chinese, Simplified | 13 | 11 | 26 / 72 | 20 / 72 |
| Chinese, Traditional | 14 | 12 | 22 / 72 | 20 / 72 |
| Japanese | 20 | 15 | 18 / 66 | 13 / 66 |
| Korean | 15 | 22 | 38 / 106 | 37 / 106 |
| Hindi | 48 | 43 | 44 / 66 | 33 / 66 |
| Thai | 13 | 16 | 22 / 89 | 27 / 89 |
| Indonesian | 29 | 31 | 64 / 115 | 72 / 115 |
| Total | 152 / 840 | 150 / 840 | 234 / 586 | 222 / 586 |

Qwen's difference from Gemma was −0.2 percentage points on next words
(95% paired interval −2.6 to +2.1) and −2.0 points on completions
(−5.5 to +1.3). Counting longer correct continuations brought the
next-word scores to 168 for Gemma and 169 for Qwen, and the prefix scores
to 260 and 246. With that rule Qwen led by one next-word hit in each
Chinese script.

| Phone measurement | Gemma 3 | Qwen |
| --- | ---: | ---: |
| First suggestion correct, next | 93 / 840 | 82 / 840 |
| First suggestion correct, prefix | 172 / 586 | 168 / 586 |
| Empty lists, next | 71 | 140 |
| Empty lists, prefix | 49 | 121 |
| Next, median / 95th percentile | 309 / 387 ms | 609 / 1,157 ms |
| Prefix, median / 95th percentile | 261 / 295 ms | 281 / 322 ms |

For example, Qwen returned no next word on 41 Traditional Chinese queries
and 32 Japanese ones. Gemma did so on 16 and six respectively. The
[search](../app/src/main/c/lokey.c) tests for a word ending while treating
adjacent Han, kana and Thai letters as part of the same candidate. A valid
annotated boundary may have little probability of a following space or
punctuation. The search deadline can also limit how many paths finish.
This replay cannot separate those effects.

## How well the models predicted the text

Qwen assigned higher probability to the actual Simplified Chinese text
in **32 of 32** sentence pairs. It also led on Traditional Chinese,
Japanese, Korean and Thai. Hindi favored Gemma. The Indonesian difference
was smaller, with Qwen ahead on 19 of 32 sentences.

The [independent scorer](../tools/quantization/text-loss.c) used the same
GGUFs on the laptop CPU with upstream llama.cpp. It took the first 32
sampled groups, reset the context for each sentence, and supplied the
language prompt and the reference text token by token. It scored every
sentence token in a causal batch. It excluded prompt and end-of-sequence
tokens from the score. There was no word filter or time limit.

Lower **bits per UTF-8 byte** means the model assigned more probability
to the observed text. Compare columns within a row. The amount of text
represented by one byte varies across scripts.

| Language | Gemma 3 | Qwen | Sentences favoring Qwen / 32 |
| --- | ---: | ---: | ---: |
| Chinese, Simplified | 1.728 | 1.534 | 32 |
| Chinese, Traditional | 1.811 | 1.663 | 29 |
| Japanese | 1.316 | 1.240 | 25 |
| Korean | 1.468 | 1.402 | 24 |
| Hindi | 0.709 | 0.731 | 11 |
| Thai | 0.701 | 0.645 | 27 |
| Indonesian | 1.406 | 1.365 | 19 |

This measures probability over whole sentences. A model can score the
text well and still return few usable suggestions. Before changing
automatic model selection for Chinese or Japanese, I would test a search
that accepts script-appropriate boundaries under the same time budget.

## Test design

The source is Parallel Universal Dependencies, release 2.18. The treebanks
contain aligned news and Wikipedia sentences. They differ from everyday
keyboard conversations. The public inputs stay outside the repository.
The [saved runs](benchmarks/asia/) contain hashes and measurements.

| Language | Source | Handling |
| --- | --- | --- |
| Chinese | [Chinese PUD](https://universaldependencies.org/treebanks/zh_pud/index.html) | Traditional text and a Simplified version converted with OpenCC `t2s.json` |
| Japanese | [Japanese PUD](https://universaldependencies.org/treebanks/ja_pud/index.html) | Annotated word boundaries |
| Korean | [Korean PUD](https://universaldependencies.org/treebanks/ko_pud/index.html) | Space-delimited units, including attached particles |
| Hindi | [Hindi PUD](https://universaldependencies.org/treebanks/hi_pud/index.html) | Devanagari, including vowel signs |
| Thai | [Thai PUD](https://universaldependencies.org/treebanks/th_pud/index.html) | Annotated word boundaries |
| Indonesian | [Indonesian PUD](https://universaldependencies.org/treebanks/id_pud/index.html) | Latin-script words after spaces |

* Select 120 sentence IDs shared by all six treebanks with a fixed seed
  of 842. Pick one eligible target per translation after at least three
  earlier units and within 192 characters. Match targets across models.
  The two Chinese versions use the same target position. Convert the
  context separately so the unseen suffix cannot influence it.
* Use the original text before the target, preserving all spacing. Chinese,
  Japanese and Thai use the treebank's segmentation without adding spaces.
  Both Chinese versions use Lokey's `Chinese` prompt. Shuffle language
  order within each sentence group. Clear the model cache between prompts.
* For targets long enough, replay with one written character of prefix
  for Chinese, Japanese and Korean, two code points for Hindi, Thai and
  Indonesian. Extend through combining marks and Hindi virama conjuncts.
  That leaves 586 prefix queries in addition to 840 next-word queries per
  model. Prefix queries can reuse the prompt.
* Run Qwen first and Gemma second on the same OnePlus 15 CPU. Use the
  [native replay protocol](BASE-PREDICTION.md#replay-protocol) and the
  keyboard's 240 ms expansion budget. Supply the language label. This
  isolates neural search after script conversion. It excludes Pinyin,
  Romaji, transliteration, language detection, and the final UI.
* Count a hit when one of the first three suggestions matches the entire
  target, including case. Empty lists count as misses. A secondary score
  also accepts suggestions starting with the entire target and continuing
  exactly into the following reference text. The 95% paired bootstrap
  resamples original sentence IDs, keeping all translations and both
  Chinese scripts together. The aggregate counts both Chinese versions.

## Reproduce

Use the [probe build instructions](BASE-PREDICTION.md#reproduce) for a
fresh phone run. The OpenCC command line tool is only needed to prepare
new cases. From the repository root, use the public test files under
their treebanks' CC BY-SA 3.0 terms.

```sh
dir=.local/base-vs/asia
mkdir -p "$dir"
for item in zh-Chinese ja-Japanese ko-Korean hi-Hindi th-Thai id-Indonesian; do
    code=${item%-*}
    name=${item#*-}
    curl -fsSL "https://raw.githubusercontent.com/UniversalDependencies/UD_${name}-PUD/r2.18/${code}_pud-ud-test.conllu" -o "$dir/$code.conllu"
done
python3 tools/bench-prediction.py --serial "$SERIAL" --pud "$dir" \
    --model .local/base-vs/Qwen3.5-0.8B-Base-Q4_K_M.gguf --output "$dir/qwen.json.gz"
python3 tools/bench-prediction.py --serial "$SERIAL" --pud "$dir" \
    --model .local/base-vs/gemma-3-270m-Q8_0.gguf --output "$dir/g3.json.gz"
```

Replay the saved statistics offline with the Python standard library.

```sh
runs=docs/benchmarks/asia
python3 tools/bench-prediction.py "$runs/g3.json.gz" "$runs/qwen.json.gz"
python3 tools/bench-prediction.py --continuation "$runs/g3.json.gz" "$runs/qwen.json.gz"
```

For the independent language-model check use the [host llama.cpp build](../tools/quantization/README.md).
The output columns are sentence group, language, UTF-8 bytes, scored tokens
and total negative log probability in bits. Divide the sum of bits by the
sum of bytes for a language. The two tokenizers may split the text differently.

```sh
cd .local/base-vs
cc -std=c11 -O3 -Illama/include -Illama/ggml/include ../../tools/quantization/text-loss.c \
    -Lbuild/bin -Wl,-rpath,'$ORIGIN/build/bin' -lllama -lm -o text-loss
python3 ../../tools/bench-prediction.py --pud asia --sentences 32 > asia/score-input.tsv
for file in gemma-3-270m-Q8_0 Qwen3.5-0.8B-Base-Q4_K_M; do
    ./text-loss "$file.gguf" < asia/score-input.tsv > "asia/$file.tsv"
done
```
