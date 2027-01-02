# TinyASR and Lokey dictation on OnePlus 15

31 December 2026 · TinyASR CPU backend · [Raw trials](benchmarks/tinyasr/raw.json.gz) · [Per-language CSV](benchmarks/tinyasr/languages.csv) · [References and WAV hashes](benchmarks/tinyasr/fixtures.json)

The following report records the original 39-language experiment. For the
current policy, see [automatic dictation](AUTOMATIC-DICTATION.md) and the
[75-language table](LANGUAGES.md).

## Decision at the time of the benchmark

**Keep the existing Automatic choices, all three speech models and whisper.cpp.** TinyASR is a useful manual option for users who value a small download and fast recognition after release. These measurements do not support replacing the current defaults.

**Cohere Transcribe 2 Nano on Hexagon is the best overall compromise on this device for the languages it covers.** This judgment gives transcription accuracy priority across the shared FLEURS languages and the bilingual panel, followed by responsiveness, measured memory and the available power evidence. It has the lowest nine-language mean WER (5.84%), best paired punctuation F1 (84.8%), 131 ms median warm latency and the smallest measured host PSS. It scored 4.17% WER on the paired panel, one extra word error per 360 reference words compared with Parakeet on Hexagon. It has a longer latency tail and supports only 14 languages. The energy measurements cannot resolve a close comparison. There is no single 39-language winner.

* **For English and Italian word accuracy, Parakeet v3 on Hexagon leads** at 3.89% WER and 1.24% CER, with 141 ms median and 1,189 ms p95. Cohere and Parakeet both recovered all words in the three Italian FLEURS clips. The margin on the bilingual panel is too small to justify a policy change.
* **For responsiveness, TinyASR full context leads** at 113 ms median, 381 ms p95 and 495 ms median cold time. Its 38.02 MB English/Italian download and 66.2 MiB retained PSS compare favorably with the CPU alternatives. The matched WER was 8.89% and reached 45.45% on code-switching, compared with 15.15% for Parakeet and Cohere. Detecting the language between recordings worked much better than recognizing both languages inside a sentence.
* **For coverage, TinyASR reaches 37 of 39.** Filipino still needs Qwen3 ASR. Maltese still needs Parakeet. Removing whisper.cpp would remove both Parakeet and Cohere in this codebase, losing Maltese and discarding the two strongest bilingual options. TinyASR plus Qwen alone would cover 38 languages. The full-context TinyASR model tied or beat every other tested configuration on 17 languages, but also made serious errors on some others.
* **Keep full-context recognition in the IME.** Replaying the streaming API used substantially more compute without an accuracy advantage on the dictation panel. It can emit partial text, but the [upstream C API](https://github.com/dkaraush/tinyasr/blob/c2e03f26442ab2e4b9e14c3919a85eede2f86d84/include/tinyasr.h) fixes one language per session. A live preview would need a separate decision about when to commit to a language.

The archive contains 3,069 decodes in 204 batches, including warmups, diagnostics, tuning and energy loops. Repeated decodes increase timing confidence only. They do not increase the number of speakers or distinct phrases. These rankings describe this test set and device.

## Italian and English on identical audio

The first table covers all positive clips, including code switching and the 39 s recording. Errors and punctuation scores are percentages. Lower error rates are better. The last two columns count correct language decisions and false transcripts on non-speech.

| Backend | WER | CER | Punctuation recall | Punctuation F1 | Language | False transcripts |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Tiny full | 8.89 | 3.48 | 71.1 | 73.6 | 57/57 | 0/9 |
| Tiny stream | 9.72 | 4.24 | 66.7 | 69.0 | 57/57 | 0/9 |
| Cohere CPU | 4.17 | 1.41 | 84.4 | 82.6 | — | 0/9 |
| Cohere HTP | 4.17 | 1.41 | 86.7 | 84.8 | — | 0/9 |
| Parakeet CPU | 4.17 | 1.41 | 75.6 | 78.2 | — | 0/9 |
| Parakeet HTP | 3.89 | 1.24 | 75.6 | 75.6 | — | 0/9 |
| Qwen CPU | 7.78 | 2.83 | 62.2 | 64.4 | 57/57 | 0/9 |
| Qwen HTP | 7.78 | 2.94 | 66.7 | 68.2 | 57/57 | 0/9 |

### Responsiveness and memory

Pairs show median / p95. Short covers the 16 scripted utterances. Peak is the largest observed PSS. Retained and released are medians, in MiB.

| Backend | Load ms | Cold ms | Warm ms | Short ms | RTF | Peak | Retained | Released |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Tiny full | 396 / 422 | 495 / 513 | 113 / 381 | 94 / 151 | 0.031 / 0.053 | 128.4 | 66.2 | 3.9 |
| Tiny stream | 425 / 434 | 758 / 790 | 632 / 4667 | 534 / 732 | 0.217 / 0.393 | 125.6 | 67.1 | 4.0 |
| Cohere CPU | 247 / 389 | 564 / 706 | 512 / 3142 | 462 / 605 | 0.183 / 0.197 | 443.8 | 415.5 | 5.9 |
| Cohere HTP | 260 / 291 | 640 / 677 | 131 / 1774 | 117 / 147 | 0.046 / 0.084 | 29.9 | 21.2 | 7.8 |
| Parakeet CPU | 710 / 863 | 1155 / 1180 | 728 / 4249 | 636 / 906 | 0.263 / 0.281 | 692.6 | 455.3 | 6.0 |
| Parakeet HTP | 1068 / 1699 | 1180 / 1836 | 141 / 1189 | 133 / 156 | 0.053 / 0.076 | 50.5 | 38.3 | 8.2 |
| Qwen CPU | 766 / 861 | 1868 / 2023 | 1734 / 7729 | 1563 / 1889 | 0.570 / 0.720 | 1292.2 | 1275.8 | 9.0 |
| Qwen HTP | 1186 / 1365 | 1761 / 1947 | 543 / 2295 | 523 / 573 | 0.175 / 0.252 | 137.0 | 74.4 | 11.9 |

The screen locked during the third pass. For a matched power-state check, the first two passes below use only the 46 warm speech trials per backend recorded while Awake. The final column counts fixtures whose transcript varied across all three passes, including case and punctuation.

| Backend | Awake ms | Variable transcripts |
| --- | ---: | ---: |
| Tiny full | 105 / 381 | 0 |
| Tiny stream | 672 / 4667 | 0 |
| Cohere CPU | 580 / 2845 | 0 |
| Cohere HTP | 132 / 1774 | 0 |
| Parakeet CPU | 798 / 4249 | 0 |
| Parakeet HTP | 138 / 1185 | 0 |
| Qwen CPU | 1826 / 7729 | 0 |
| Qwen HTP | 544 / 2295 | 0 |

Full-context mode feeds a completed recording in one-second blocks. Streaming mode replays the same buffer at the model’s native chunk size without sleeping. It spends 61 / 335 ms of compute before the first text event on 69 positive trials, by which point 640 / 2240 ms of audio have been pushed. The finish call costs 91 / 200 ms. Only committed words count. Both modes first run detection on the saved recording. These timings do not predict live microphone delay. The IME inserts final text only.

### Where recognition differs

WER in percent by language or task. The groups overlap. “Mixed” combines all four bilingual sentences. The last column gives the median decode time for the 39 s Italian clip.

| Backend | IT | EN | Mixed | FLEURS | Brief | Message | Punct. | Tech | Keys | Hiss | Long | Long ms |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Tiny full | 5.6 | 4.6 | 45.5 | 6.1 | 0.0 | 0.0 | 0.0 | 23.8 | 0.0 | 0.0 | 4.0 | 1027 |
| Tiny stream | 5.6 | 6.9 | 45.5 | 8.1 | 0.0 | 0.0 | 0.0 | 23.8 | 0.0 | 0.0 | 4.0 | 12016 |
| Cohere CPU | 2.5 | 3.8 | 15.2 | 3.4 | 0.0 | 0.0 | 0.0 | 23.8 | 0.0 | 0.0 | 0.0 | 7109 |
| Cohere HTP | 2.5 | 3.8 | 15.2 | 3.4 | 0.0 | 0.0 | 0.0 | 23.8 | 0.0 | 0.0 | 0.0 | 2892 |
| Parakeet CPU | 3.0 | 3.1 | 15.2 | 2.7 | 0.0 | 0.0 | 0.0 | 19.0 | 0.0 | 0.0 | 2.7 | 10940 |
| Parakeet HTP | 3.0 | 2.3 | 15.2 | 2.0 | 0.0 | 0.0 | 0.0 | 19.0 | 0.0 | 0.0 | 2.7 | 2918 |
| Qwen CPU | 7.1 | 3.1 | 30.3 | 5.4 | 0.0 | 0.0 | 0.0 | 23.8 | 0.0 | 4.8 | 5.3 | 19187 |
| Qwen HTP | 7.1 | 3.8 | 27.3 | 6.1 | 0.0 | 0.0 | 0.0 | 23.8 | 0.0 | 4.8 | 5.3 | 5446 |

#### Mixed-sentence examples

These are verbatim outputs from the first measured pass. The first example uses a single Italian voice. The second joins separately spoken Italian and English segments.

| Source | Italian with English terms | Italian to English |
| --- | ---: | ---: |
| Reference | Mi mandi il link alla pull request prima della riunione? | Per favore, send me the latest build. |
| Tiny full | Mi mandi il link alla Potrequest prima della riunione. | But for water, send me the latest build. |
| Tiny stream | Mi mandi il link alla Potrequest prima della riunione. | But for water, send me the latest build. |
| Cohere CPU | Mi mandi il link alla pull request prima della riunione? | "Per favore, send me the latest build." |
| Cohere HTP | Mi mandi il link alla pull request prima della riunione? | "Per favore, send me the latest build." |
| Parakeet CPU | Mi mandi il link alla pull request prima della riunione. | Per favore, send me the latest build. |
| Parakeet HTP | Mi mandi il link alla pull request prima della riunione. | Per favore, send me the latest build. |
| Qwen CPU | Mi manda l'link alla pull request prima della riunione. | Please send me the latest build. |
| Qwen HTP | Mi manda l'link alla pull request prima della riunione. | Please send me the latest build. |

## Coverage and language rankings

Both modes opened every applicable pack on the OnePlus. For each of the 37 languages we verified the model’s own code list and decoded speech with the requested language detected on at least two of the three recordings. The Mandarin pack exposes zh-Hans and zh-Hant. The Lokey integration uses the base zh code and produced Simplified Chinese in this test. Traditional Chinese output was not separately evaluated. TinyLID lists Tagalog (tl) but there is no corresponding ASR pack. Neither component provides Maltese recognition.

TinyLID chose the correct language in 106 of 111 recordings with all 37 enabled (95.5%). Its five mistakes were identical across modes. Restricting the list to a single language on those files yielded the requested code and a nonempty transcript in all five cases. Those diagnostic retries are excluded from the rankings.

| Fixture | 37 enabled | One enabled | Metric | Original % | Restricted % |
| --- | ---: | ---: | ---: | ---: | ---: |
| bg-01.wav | hr | bg | WER | 100.0 | 17.6 |
| cs-01.wav | pl | cs | WER | 94.7 | 0.0 |
| ms-01.wav | id | ms | WER | 9.1 | 9.1 |
| sl-02.wav | uk | sl | WER | 100.0 | 14.3 |
| yue-00.wav | zh | yue | CER | 92.0 | 0.0 |

Qwen HTP failed to return a transcript on hu-02. It is included as an empty result in the score and a failed language decision. The sample also failed on retry. No other multilingual decode failed.

Each cell is one measured error percentage for three distinct FLEURS sentences. The scores use WER unless marked CER. The ranking lists the lowest error first, breaking exact ties by median latency on those clips. Small differences and latency tie-breaks are descriptive. A dash means the language is outside that model’s Lokey catalog. LID counts correct TinyLID and Qwen decisions on full-context and CPU runs respectively. Both streaming and HTP decisions are included in [the CSV](benchmarks/tinyasr/languages.csv).

F = Tiny full · S = Tiny stream · C = Cohere CPU · C⁺ = Cohere HTP · P = Parakeet CPU · P⁺ = Parakeet HTP · Q = Qwen CPU · Q⁺ = Qwen HTP

| Language | F | S | C | C⁺ | P | P⁺ | Q | Q⁺ | LID F / Q | Rank |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Arabic | 13.0 | 13.0 | **11.6** | **11.6** | — | — | 21.7 | 21.7 | 3/3 / 3/3 | C⁺ › C › F › S › Q⁺ › Q |
| Bulgarian | 29.6 | 28.2 | — | — | 21.1 | **19.7** | — | — | 2/3 / — | P⁺ › P › S › F |
| Cantonese (CER) | 26.0 | 26.0 | — | — | — | — | **4.8** | **4.8** | 2/3 / 3/3 | Q⁺ › Q › F › S |
| Chinese (CER) | 7.4 | 3.7 | 2.5 | 2.5 | — | — | **0.0** | **0.0** | 3/3 / 3/3 | Q⁺ › Q › C⁺ › C › S › F |
| Croatian | 13.3 | 8.3 | — | — | 11.7 | **6.7** | — | — | 3/3 / — | P⁺ › S › P › F |
| Czech | 49.1 | 50.9 | — | — | 22.8 | **21.1** | 82.5 | 82.5 | 2/3 / 2/3 | P⁺ › P › F › S › Q⁺ › Q |
| Danish | 16.9 | 16.9 | — | — | **13.6** | 15.3 | 30.5 | 28.8 | 3/3 / 3/3 | P › P⁺ › F › S › Q⁺ › Q |
| Dutch | 12.1 | 13.2 | 7.7 | 7.7 | 7.7 | **6.6** | 16.5 | 15.4 | 3/3 / 3/3 | P⁺ › C⁺ › C › P › F › S › Q⁺ › Q |
| English | 8.2 | 12.3 | 6.8 | 6.8 | 5.5 | **4.1** | 5.5 | 6.8 | 3/3 / 3/3 | P⁺ › P › Q › C⁺ › Q⁺ › C › F › S |
| Estonian | **16.4** | **16.4** | — | — | 26.0 | 24.7 | — | — | 3/3 / — | F › S › P⁺ › P |
| Filipino | — | — | — | — | — | — | **47.8** | 50.7 | — / 3/3 | Q › Q⁺ |
| Finnish | **8.5** | **8.5** | — | — | 12.8 | 10.6 | 61.7 | 61.7 | 3/3 / 3/3 | F › S › P⁺ › P › Q⁺ › Q |
| French | 7.8 | **4.9** | 5.9 | 5.9 | **4.9** | **4.9** | 13.7 | 13.7 | 3/3 / 3/3 | P⁺ › S › P › C⁺ › C › F › Q⁺ › Q |
| German | 4.8 | **3.2** | **3.2** | **3.2** | **3.2** | **3.2** | 6.5 | 6.5 | 3/3 / 3/3 | P⁺ › C⁺ › C › S › P › F › Q⁺ › Q |
| Greek | **9.6** | **9.6** | 10.8 | 10.8 | 38.6 | 41.0 | 62.7 | 68.7 | 3/3 / 3/3 | F › S › C⁺ › C › P › P⁺ › Q › Q⁺ |
| Hindi | **5.4** | **5.4** | — | — | — | — | 23.7 | 19.4 | 3/3 / 3/3 | F › S › Q⁺ › Q |
| Hungarian | 23.7 | 25.4 | — | — | 25.4 | **22.0** | 81.4 | 89.8 | 3/3 / 2/3 | P⁺ › F › P › S › Q › Q⁺ |
| Indonesian | **4.9** | **4.9** | — | — | — | — | 7.3 | **4.9** | 3/3 / 2/3 | F › Q⁺ › S › Q |
| Italian | 4.0 | 4.0 | **0.0** | **0.0** | **0.0** | **0.0** | 5.3 | 5.3 | 3/3 / 3/3 | C⁺ › P⁺ › C › P › F › S › Q⁺ › Q |
| Japanese (CER) | 9.9 | 13.6 | 4.3 | 4.3 | — | — | **1.9** | 3.1 | 3/3 / 3/3 | Q › Q⁺ › C⁺ › C › F › S |
| Korean | 25.0 | 25.0 | 27.5 | **22.5** | — | — | 42.5 | 42.5 | 3/3 / 3/3 | C⁺ › F › S › C › Q⁺ › Q |
| Latvian | **12.6** | **12.6** | — | — | 33.3 | 34.5 | — | — | 3/3 / — | F › S › P › P⁺ |
| Lithuanian | **12.2** | **12.2** | — | — | 22.0 | 22.0 | — | — | 3/3 / — | F › S › P⁺ › P |
| Macedonian | **0.0** | **0.0** | — | — | — | — | 44.8 | 46.3 | 3/3 / 2/3 | F › S › Q › Q⁺ |
| Malay | **3.8** | 7.7 | — | — | — | — | 21.2 | 21.2 | 2/3 / 1/3 | F › S › Q⁺ › Q |
| Maltese | — | — | — | — | **11.9** | 13.4 | — | — | — / — | P › P⁺ |
| Persian | **4.5** | **4.5** | — | — | — | — | 68.7 | 71.6 | 3/3 / 2/3 | F › S › Q › Q⁺ |
| Polish | 11.3 | **8.1** | 11.3 | **8.1** | 16.1 | 12.9 | 35.5 | 38.7 | 3/3 / 3/3 | C⁺ › S › F › C › P⁺ › P › Q › Q⁺ |
| Portuguese | 8.0 | 8.0 | 8.0 | 8.0 | **5.3** | **5.3** | 8.0 | 10.7 | 3/3 / 3/3 | P⁺ › P › F › C⁺ › C › S › Q › Q⁺ |
| Romanian | **1.6** | **1.6** | — | — | 6.3 | 6.3 | 22.2 | 17.5 | 3/3 / 3/3 | F › S › P⁺ › P › Q⁺ › Q |
| Russian | **0.0** | **0.0** | — | — | **0.0** | **0.0** | 11.1 | 8.9 | 3/3 / 3/3 | F › P⁺ › P › S › Q⁺ › Q |
| Slovak | **7.4** | **7.4** | — | — | 8.8 | 8.8 | — | — | 3/3 / — | F › S › P⁺ › P |
| Slovenian | 37.3 | 37.3 | — | — | **27.5** | **27.5** | — | — | 2/3 / — | P⁺ › P › F › S |
| Spanish | 3.9 | 2.9 | **2.0** | **2.0** | 3.9 | 3.9 | 4.9 | 3.9 | 3/3 / 3/3 | C⁺ › C › S › F › P⁺ › Q⁺ › P › Q |
| Swedish | 11.1 | 8.3 | — | — | **5.6** | **5.6** | 58.3 | 30.6 | 3/3 / 2/3 | P⁺ › P › S › F › Q⁺ › Q |
| Thai (CER) | **8.6** | **8.6** | — | — | — | — | 10.3 | 12.8 | 3/3 / 3/3 | F › S › Q › Q⁺ |
| Turkish | **8.9** | **8.9** | — | — | — | — | 28.9 | 26.7 | 3/3 / 3/3 | F › S › Q⁺ › Q |
| Ukrainian | **4.7** | 7.0 | — | — | 7.0 | 7.0 | — | — | 3/3 / — | F › P⁺ › S › P |
| Vietnamese | **4.7** | **4.7** | **4.7** | **4.7** | — | — | 12.8 | 14.0 | 3/3 / 3/3 | C⁺ › F › C › S › Q › Q⁺ |

### Comparable language subsets

The common set is nl, en, fr, de, el, it, pl, pt, es. Each language has equal weight in the mean, using its primary metric. The last two columns use each backend’s own supported set, so their denominators vary.

| Backend | Common mean % | Languages | LID | Failed decodes |
| --- | ---: | ---: | ---: | ---: |
| Tiny full | 7.76 | 37 | 106/111 | 0 |
| Tiny stream | 7.37 | 37 | 106/111 | 0 |
| Cohere CPU | 6.19 | 14 | — | 0 |
| Cohere HTP | 5.84 | 14 | — | 0 |
| Parakeet CPU | 9.47 | 25 | — | 0 |
| Parakeet HTP | 9.11 | 25 | — | 0 |
| Qwen CPU | 17.61 | 30 | 82/90 | 0 |
| Qwen HTP | 18.86 | 30 | 84/90 | 1 |

## Snapdragon CPU sweep

Full context with both languages enabled. Every setting gets a warmup pass then three passes of the same five inputs, in order — short Italian, English message, Italian technical terms, Italian FLEURS 00 and English FLEURS 00. Mask ff allows cores 0–7, 3f allows 0–5, and c0 allows 6–7. The five-clip time is the median of the three per-pass sums. This is a fixed-order sweep on one phone.

| Mask | Threads | Beam | WER % | CER % | Clip ms | Five clips ms | Peak MiB |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| c0 | 2 | 1 | 10.29 | 3.36 | 78 / 152 | 476 | 83.8 |
| c0 | 2 | 2 | 10.29 | 3.36 | 80 / 155 | 487 | 84.3 |
| c0 | 2 | 4 | 10.29 | 3.36 | 81 / 157 | 499 | 84.2 |
| ff | 2 | 1 | 10.29 | 3.36 | 81 / 167 | 515 | 84.7 |
| ff | 2 | 2 | 10.29 | 3.36 | 83 / 170 | 528 | 83.5 |
| ff | 2 | 4 | 10.29 | 3.36 | 85 / 174 | 539 | 83.3 |
| ff | 4 | 1 | 10.29 | 3.36 | 109 / 212 | 629 | 88.2 |
| ff | 4 | 4 | 10.29 | 3.36 | 111 / 220 | 643 | 84.9 |
| ff | 4 | 2 | 10.29 | 3.36 | 109 / 212 | 659 | 88.2 |
| c0 | 1 | 1 | 10.29 | 3.36 | 110 / 228 | 695 | 83.1 |
| ff | 1 | 1 | 10.29 | 3.36 | 110 / 229 | 701 | 82.0 |
| ff | 1 | 2 | 10.29 | 3.36 | 112 / 229 | 707 | 83.6 |
| c0 | 1 | 2 | 10.29 | 3.36 | 113 / 228 | 708 | 82.3 |
| c0 | 1 | 4 | 10.29 | 3.36 | 114 / 233 | 719 | 82.3 |
| ff | 1 | 4 | 10.29 | 3.36 | 114 / 236 | 721 | 83.8 |
| 3f | 4 | 1 | 10.29 | 3.36 | 140 / 259 | 797 | 86.6 |
| 3f | 4 | 2 | 10.29 | 3.36 | 145 / 264 | 810 | 87.8 |
| 3f | 4 | 4 | 10.29 | 3.36 | 151 / 270 | 846 | 87.0 |
| 3f | 2 | 1 | 10.29 | 3.36 | 172 / 333 | 1040 | 84.7 |
| 3f | 2 | 2 | 10.29 | 3.36 | 176 / 340 | 1068 | 84.9 |
| 3f | 2 | 4 | 10.29 | 3.36 | 181 / 343 | 1091 | 84.2 |

### Confirmation on the complete panel

After the sweep we repeated the full paired panel three times per configuration, using two threads. A change in the Android power state prompted a second set of checks with an additional unrestricted, greedy configuration. These runs are separate from the main comparison. Compare latency only within the same power state.

| Set | Mask | Beam | Power | WER % | CER % | Mixed WER % | Punctuation F1 | Warm ms | Short ms | Peak MiB |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | c0 | 1 | Awake | 8.33 | 3.24 | 36.36 | 72.9 | 100 / 298 | 82 / 126 | 128.2 |
| 1 | c0 | 2 | Awake | 9.72 | 4.48 | 45.45 | 70.6 | 103 / 311 | 84 / 127 | 128.2 |
| 1 | c0 | 4 | Awake, Dozing | 8.89 | 3.48 | 45.45 | 73.6 | 104 / 318 | 80 / 121 | 128.3 |
| 1 | ff | 4 | Dozing | 8.89 | 3.48 | 45.45 | 73.6 | 85 / 274 | 79 / 97 | 125.8 |
| 2 | c0 | 1 | Awake | 8.33 | 3.24 | 36.36 | 72.9 | 101 / 300 | 82 / 124 | 127.2 |
| 2 | c0 | 2 | Awake | 9.72 | 4.48 | 45.45 | 70.6 | 103 / 307 | 84 / 127 | 128.1 |
| 2 | c0 | 4 | Awake | 8.89 | 3.48 | 45.45 | 73.6 | 105 / 317 | 86 / 129 | 124.0 |
| 2 | ff | 1 | Awake | 8.33 | 3.24 | 36.36 | 72.9 | 126 / 366 | 103 / 159 | 127.9 |

The **best observed Snapdragon setting for this panel** was two threads pinned to CPUs 6–7 with beam 1. It took 476 ms for the five-clip sweep, versus 539 ms for two unrestricted threads with beam 4. In the second full-panel check it scored 8.33% WER with 101 / 300 ms warm latency. The unrestricted beam-1 run produced the same error rates with 126 / 366 ms latency. Greedy decoding helped the mixed sample but gave slightly lower punctuation F1 than beam 4. Every setting tied on the five-clip accuracy subset. The sweep alone would have missed the beam differences.

The app keeps two threads, the upstream beam of 4 and Android scheduling. A fixed mask is specific to this CPU topology. We have no broad language or power comparison of greedy decoding against beam 4, and the accuracy gain is only two words per pass. The tuned result is a device-specific option for further evaluation.

## Temperatures and power

Temperature ranges are measured at the start and end of paired batches. The CPU column gives the hottest end reading across all repeats. The status column gives the maximum Android thermal status observed at the boundaries.

| Backend | Skin start °C | Skin end °C | Battery end °C | CPU end °C | Status | States |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Tiny full | 33.8–33.9 | 33.8–33.9 | 33.0–33.7 | 59.8 | 0 | Awake |
| Tiny stream | 33.8–34.0 | 33.7–34.8 | 33.2–34.0 | 58.3 | 0 | Awake |
| Cohere CPU | 33.7–33.8 | 34.0–34.7 | 33.2–34.9 | 56.0 | 0 | Awake, Dozing |
| Cohere HTP | 33.9–33.9 | 33.6–33.9 | 33.2–34.3 | 45.5 | 0 | Awake, Dozing |
| Parakeet CPU | 33.6–33.9 | 34.1–35.3 | 33.3–33.8 | 57.9 | 0 | Awake, Dozing |
| Parakeet HTP | 33.9–34.0 | 33.7–33.9 | 33.3–33.8 | 44.8 | 0 | Awake, Dozing |
| Qwen CPU | 33.7–33.9 | 34.7–36.0 | 33.4–33.7 | 57.5 | 0 | Awake, Dozing |
| Qwen HTP | 33.9–34.0 | 34.0–34.1 | 33.4–33.6 | 51.7 | 0 | Awake, Dozing |

### Sustained decode

| Backend | Pairs | Wall s | Audio s | Idle mA | Busy mA | Net J | Net J/audio s | ΔJ/audio s | Skin °C |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Tiny full | 105 | 38.4 | 2318.4 | -210 | 212 | 46.0 | 0.020 | 0.022 | 33.6 → 33.8 |
| Tiny stream | 9 | 33.8 | 198.7 | -218 | 294 | 45.7 | 0.230 | 0.276 | 33.8 → 33.9 |
| Cohere CPU | 16 | 50.8 | 353.3 | -210 | 508 | 136.5 | 0.386 | 0.326 | 33.9 → 34.9 |
| Cohere HTP | 68 | 69.0 | 1501.4 | -186 | 61 | 22.9 | 0.015 | 0.036 | 33.8 → 33.3 |
| Parakeet CPU | 10 | 41.7 | 220.8 | -196 | 548 | 136.5 | 0.618 | 0.444 | 33.3 → 34.6 |
| Parakeet HTP | 60 | 56.4 | 1324.8 | -167 | 64 | 0.0 | 0.000 | 0.031 | 33.8 → 33.3 |
| Qwen CPU | 6 | 52.7 | 132.5 | -203 | 487 | 181.3 | 1.369 | 0.863 | 33.3 → 34.8 |
| Qwen HTP | 21 | 68.8 | 463.7 | -212 | 329 | 159.7 | 0.344 | 0.254 | 34.0 → 35.1 |

For power, each configuration looped the same Italian and English FLEURS 00 pair. The repeat count targeted a minute using the initial Awake timings. Actual run lengths differed when Dozing. Each configuration has one sustained trace, including process load and repeated decoding. Perfetto sampled Android power every 500 ms. The raw traces’ decoded current, charge and rail counters are included. CPU and accelerator rail readings were zero throughout.

Net J uses the change in the charge counter nearest the two probe timestamps times mean terminal voltage. A zero here means no measurable net discharge during the window. The gauge changes in 2,000 µAh steps, about 23 J at this voltage. The ΔJ/audio s estimate uses mean busy current less the preceding 10 s mean idle current, multiplied by voltage and runtime and divided by seconds of audio. The vendor reports current in mA, positive on discharge. The phone was charging over USB, there was no external power meter, and current updates were slow. These are whole-phone battery estimates. Direct model energy and an energy winner remain unresolved. The Qwen Hexagon run started Dozing and ended Awake, making it especially sensitive to screen activity. The other seven runs stayed Dozing at both sample boundaries.

## Download and installation

Sizes are measured file lengths in decimal MB. The TinyASR totals include the shared 3.878 MB detector and 1.937 MB VAD downloads exactly once. Lokey validates each compressed file against the SHA-256 digest in its [pack catalog](../app/src/main/java/org/lokey/app/TinyAsr.kt), expands into a temporary file and renames it after checking the length. The 21 recognition packs cover 37 Lokey languages. All weights stay outside the APK.

The ARM64 debug APK measured 42,928,362 bytes with the TinyASR runtime and 42,406,530 bytes without it. The difference of 521,832 bytes comes from the compressed native library. Both builds used the same app code, Hexagon libraries and debug package name. These numbers exclude installed model files and the separate instrumentation APK.

| Configuration | Download MB | Installed weights MB | Lokey languages |
| --- | ---: | ---: | ---: |
| TinyASR, English and Italian | 38.017 | 43.571 | 2 enabled, 4 in pack |
| TinyASR, all relevant packs | 746.496 | 874.121 | 37 |
| Parakeet v3 | 417.895 | 417.895 | 25 |
| Cohere Transcribe 2 Nano | 334.728 | 334.728 | 14 |
| Qwen3 ASR | 631.026 | 636.904 | 30 |

Enabling Spanish and Portuguese after Italian and English costs zero additional bytes. English can also reuse the Russian/Ukrainian pack. Only enabled codes enter detection even when a downloaded pack supports more. A change to another pack releases the old recognizer before loading the new one. Enabling many languages increases disk use without keeping all the models in RAM. Qwen’s download is repacked into two files. No table entry includes caches, resumable downloads, temporary extraction space or the application binary.

## Integration checks on Android

The test APK loaded the static library through the app’s actual JNI entry points. Instrumentation tested invalid and interrupted installs, shared-pack reuse, Italian → English → Italian, switching between the German and English packs, silence, cancellation during a long transcription, the next successful recording, generation changes on memory trim, a Parakeet round trip and explicit unload. The model-policy, localization and model-screen checks passed with TinyASR enabled. The APK compiled with and without TinyASR. The new APK retains 16 KiB ELF load alignment on ARM64.

The first **Download** tap queued Italian from the language setting and English from the layout shortcuts. The Android download job resumed complete local gzip fixtures and verified and installed three files. Cancelling a German addition kept both languages enabled. Retrying installed one additional pack. **Manage languages** displayed only the 37 TinyASR languages, including when packs were already installed and no languages had been enabled. Switching to Spanish reused the same pack. Setup passed in light and dark themes. These tests did not exercise a live network transfer, a connection interruption, microphone capture or insertion into a second editor. The IME’s existing session, connection and generation checks remain in place. Cancellation discards the result and is checked between Rust calls. An in-progress synchronous Rust call must return before its resources can be released.

After measurement, all 21 recognition packs and both shared files were staged in the separate test app’s data directory and checked against the [installed file hashes](benchmarks/tinyasr/installed.sha256). No languages were enabled on the user's behalf. To try the installed model, finish setup in the test app, open **Models → Speak → TinyASR** and select **Use model**. Choose Italian and English in **Manage languages** and save.

### Qwen3 ASR provenance

The [pinned Qwen download](https://huggingface.co/cstr/qwen3-asr-0.6b-GGUF/blob/58bd3202f835f46b24b17142cb503b0860c737a5/qwen3-asr-0.6b-q4_k.gguf) contains 631,026,336 bytes. The cached source and the new copy transferred to the phone both matched the publisher’s SHA-256, `f63771c02dfa486d9399d41ab6ab8cd2d8ca24e077cd32130ea1f67f4fd8dade`. The app repacked the original on the OnePlus and passed separate English, Chinese and silence tests on CPU and Hexagon.

The Q8_0 projector matched exactly. The decoder’s GGUF field `general.file_type` was 12 in the benchmark copy and 14 in the app repack. The other 23 fields, tokenizer, 311 tensor descriptors and offsets matched. Using the phone’s 5,944,736-byte header with the benchmark payload reproduced the exact phone decoder digest. These are the measured SHA-256 values.

| File | SHA-256 |
| --- | --- |
| Benchmark decoder | `0b6ead440ef3797296701c163a087ebd7f9a9db1e7bd4c65c6946f286c0a42bf` |
| App decoder | `382bd3873ba69fff759e463ec1e8770f77ff98312590b87ac836b7a045c31e58` |
| Projector | `b241047cf780388fa7dda43726916ef6308dc69fbaf7df128ec5363191ca2e81` |
| Parakeet | `addef407ab841eef45739e78920fd8c00e63f78eaa823c490e600e0ab58080a1` |
| Cohere | `96685bb54510d43e6cd7c729d02931a232466721cc4de3cec5d5d4f3438bcf81` |

## What ran

OnePlus 15 CPH2747, Android 17, SM8850. Six CPUs (0–5) advertise up to 3.63 GHz and two (6–7) up to 4.61 GHz. The phone exposes ARM dot product and i8mm. The [TinyASR runtime](https://github.com/dkaraush/tinyasr/tree/c2e03f26442ab2e4b9e14c3919a85eede2f86d84) was built as an ARM64 Rust static library with the default optimized CPU dispatch and C API v10. [Model revision 0b8ad96](https://huggingface.co/TelegramMessenger/TinyASR/tree/0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239/models) provides INT4 recognizers, TinyLID and Silero VAD. Lokey builds from `7e75ac9` plus this change, [runtime pins](../runtimes.json), NDK r28c and Hexagon SDK 6.7.0.0. Hexagon used the v81 library, balanced power and DMA64 off.

The extended [native probe](../tools/npu-speech-probe.c) calls Lokey’s C11 JNI speech path on the phone with a small JNI shim. It requires the requested backend to load. Qwen uses the HTP encoder and decoder, while Parakeet and Cohere also schedule CPU work. Existing backends keep their four-thread settings. TinyASR uses two threads for recognition and detection, beam 4 and unrestricted affinity in the main comparison. All variants use automatic recognition without language hints. Shipping Lokey sometimes supplies hints to Qwen and Cohere, so these results do not directly rank the shipping Automatic policy. TinyLID is restricted to the same enabled languages across an entire test, with no reference language passed to the decoder.

### Fixtures and scoring

The [fixture manifest](benchmarks/tinyasr/fixtures.json) identifies 137 mono 16 kHz PCM16 WAVs by SHA-256, with 1,468.46 s of audio including derivatives. All files were checked against the OnePlus copies. No microphone recordings from the phone or private user messages were used.

* The language test uses 117 [Google FLEURS](https://huggingface.co/datasets/google/fleurs) test recordings ([CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)), three distinct sentence IDs per language. The selection combines Lokey’s speech benchmarks, language-policy fixtures and additional test clips from [revision 70bb2e8](https://huggingface.co/datasets/google/fleurs/tree/70bb2e84b976b7e960aa89f1c648e09c59f894dd). Some existing policy references were already lowercased and stripped of punctuation. Scores use the exact references in the manifest. The sample is too small to estimate population error rates.
* The matched Italian/English panel is 161.18 s per pass. It contains six FLEURS clips, the same three Italian clips joined for a 39 s stress test, 16 short dictation clips and three negative controls. The long clip therefore gives those Italian words extra weight. Short utterances use Piper Lessac (US English) and Paola (Italian). They include one-voice code switching in each direction and two splices between voices. These are scripted tests of realistic messages, with synthetic pronunciation and speaker changes. Natural bilingual conversation, real microphone acoustics and different speakers remain untested.
* The two messages also appear with white noise or mixed Cherry Red key recordings from Lokey at 10 dB signal-to-noise ratio. Controls are 3 s of digital silence, 4 s of hiss and 4.375 s of typing. The common JNI energy gate handles zero input. The reported hallucination rate is any nonblank output per negative recording. This does not measure invented content within speech. Each repeat reuses the same audio.
* The [scorer](../tools/score-asr.py) applies NFKC, case folding, straight apostrophes, Arabic mark and tatweel removal, then splits on characters outside Unicode letters, marks, numbers and apostrophes. WER and CER divide total Levenshtein edits by total reference units. CER drops spaces. No number expansion or translation. Empty and failed speech outputs count as deletions. The ranking metric is CER for Cantonese, Chinese, Japanese and Thai, WER elsewhere. Both are available in the machine-readable output.
* Punctuation accuracy is the fraction of reference marks recovered at exactly the same normalized word boundary. F1 also penalizes extra marks. Both count comma, full stop, question mark, exclamation mark, colon and semicolon. A word insertion can shift all following boundaries. Language accuracy counts the exposed TinyLID code or Qwen language prefix on single-language speech, including missed detections as errors. Parakeet and Cohere do not expose a comparable label through these adapters. Mixed speech has no single correct code.
* Each paired repeat launches a fresh process, loads a model, transcribes `short-it.wav` cold, then decodes all 26 fixtures warm in identical order. The middle repeat reverses the order of the eight configurations. Cold means model load plus first decode with uncontrolled OS file cache. The cold p95 of three starts is the maximum. Warm timings include detection, VAD and finalization but exclude WAV reading, recording, UI and insertion. They use 69 positive decodes per configuration. RTF is processing time divided by audio duration per clip. Medians use the middle value or mean of the middle two. P95 uses nearest rank.
* The multilingual pass warms each batch with its first clip, then scores every supported recording once. TinyLID sees all 37 candidates on every trial. The tested pack loads first for inventory, so the first pack is warm by design. A detection can switch to another pack. Existing models run in batches of up to nine. The language sweep spans Awake and Dozing states. Use the paired panel for latency comparisons. Host-side dispatch paused between some early batches for setup and UI checks, so a few post-batch temperatures include extra delay. Decode clocks run entirely on-device.
* All batches wait for thermal status 0, skin below 34 °C, battery below 35 °C and maximum reported CPU temperature below 50 °C. These are entry conditions. The readings are snapshots, and neither clocks nor ambient temperature were fixed. A USB cable supplied power throughout. PSS is the native process’s proportional set size from `smaps_rollup` sampled about every 50 ms, then read after the last decode and after release and allocator purge. Sampling can miss peaks. HTP allocations outside this process and Android UI memory are excluded.

## Reproduce the measurements

For offline rescoring from the repository root, no device or model download is needed.

```sh
dir=docs/benchmarks/tinyasr
python3 tools/score-asr.py "$dir/fixtures.json" "$dir/raw.json.gz" > scores.json
```

[Raw JSON](benchmarks/tinyasr/raw.json.gz) is a gzip-compressed object keyed by run name. It includes transcripts, timings, detections, errors, memory samples, CPU masks, requested configurations, actual backends and environmental readings. [Language results](benchmarks/tinyasr/languages.csv) give both error rates and edit counts. [Android instrumentation](benchmarks/tinyasr/android.json) records the app checks. Exact WAVs are in the local workspace at `artifacts/tinyasr/audio.tar.gz` (SHA-256 `b8d33bc6350152c97d95f45eaf93175a0360a5606c130008ec93780330e022c0`). The audio archive, model weights, compiled static archive, probe and test APKs are excluded from Git.

For another device run, [build with TinyASR](BUILD.md#tinyasr) and the Hexagon SDK. Set `ABI_BUILD` to the corresponding `app/.cxx/Release/<hash>/arm64-v8a` directory. Put the files below in a staging directory. Set `ANDROID_HOME` to the SDK root and `ANDROID_SERIAL` to the target phone. Use a fresh output directory for each experiment. The runner skips existing matching batch names and rejects mismatched parameters or audio hashes.

| Staged filename | Input |
| --- | --- |
| `parakeet.gguf` | Lokey Parakeet v3 Q4_K |
| `cohere.gguf` | Cohere Transcribe 2 Nano Q4_K_M |
| `asr.gguf`, `encoder.gguf` | Lokey’s repacked Qwen3 ASR Q4_K decoder and Q8_0 projector |
| `libggml-htp-v81.so` | OnePlus 15 Hexagon library from the same APK |
| `*.tzf`, `tinylid.bin`, `silero_vad.onnx` | All 23 files in [TinyAsr.kt](../app/src/main/java/org/lokey/app/TinyAsr.kt), checked against the pinned gzip digests before decompression |

```sh
dir=docs/benchmarks/tinyasr
remote=/data/local/tmp/lokey-tiny-v10
python3 tools/build-native-probe.py tools/npu-speech-probe.c --build "$ABI_BUILD"
tar -xzf artifacts/tinyasr/audio.tar.gz -C "$STAGE"
adb shell mkdir -p "$remote"
adb push "$STAGE"/. "$remote/"
adb push .local/native-probes/npu-speech-probe "$remote/"
adb shell chmod 755 "$remote/npu-speech-probe"
bench_asr() {
    python3 tools/bench-asr.py --serial "$ANDROID_SERIAL" --out "$OUT" --manifest "$dir/fixtures.json" "$@"
}
bench_asr --suite languages --models qwen parakeet cohere
bench_asr --suite paired --models full stream cohere parakeet qwen
bench_asr --suite languages --models full stream
bench_asr --suite restricted
bench_asr --suite tune --models full
bench_asr --suite energy --models full stream cohere parakeet qwen
for setting in c0-1 c0-2 c0-4 ff-4; do
    python3 tools/bench-asr.py --serial "$ANDROID_SERIAL" --out "$OUT-confirm/$setting" \
        --manifest "$dir/fixtures.json" --suite paired --models full \
        --mask "${setting%-*}" --beam "${setting#*-}"
    for i in 0 1 2; do
        cp "$OUT-confirm/$setting/pair-full-cpu-$i.json" "$OUT/confirm-$setting-$i.json"
    done
done
for setting in c0-1 c0-2 c0-4 ff-1; do
    python3 tools/bench-asr.py --serial "$ANDROID_SERIAL" --out "$OUT-retest/$setting" \
        --manifest "$dir/fixtures.json" --suite paired --models full \
        --mask "${setting%-*}" --beam "${setting#*-}"
    for i in 0 1 2; do
        cp "$OUT-retest/$setting/pair-full-cpu-$i.json" "$OUT/confirm-retest-$setting-$i.json"
    done
done
python3 tools/score-asr.py "$dir/fixtures.json" "$OUT" > scores.json
```

The runner uses OnePlus-specific sensor names and battery units. Check these before using it on a different device. The native timing probe can also be called directly with `tools/probe-speech-npu.py --model tinyasr --backend cpu`, a serial, label, remote directory, pack mapping and WAV filenames. Add `--stream` for chunked playback.

For app tests we installed side-by-side debug APKs with application ID suffix `.asrcheck` and the existing `KeyboardTest` instrumentation runner. The production package and active IME were left alone. For `-e mode tinyasr`, place `tinylid.bin.gz`, `silero_vad.onnx.gz`, `en-es-it-pt.tzf.gz`, `fr-de.tzf.gz`, `it-00.wav`, `en-00.wav`, `de-00.wav` and `long-it.wav` in the test app’s `files/tiny-fixtures`. Use a disposable debug install. The test restores the language preference and leaves the installed packs available. The optional Parakeet round trip and the existing `modelpolicy` check require the corresponding installed models.
