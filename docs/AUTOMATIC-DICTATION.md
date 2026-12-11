# Automatic dictation selection

Automatic ranks speech models by language and backend. Setup suggests the highest-ranked model for the selected language. The Models screen marks that suggestion when it still needs a download. Dictation uses the highest-ranked installed model for the recording language. The 18 languages with a single supported model use that model.

The other 21 languages were compared on the OnePlus 15 using 204 FLEURS test recordings, with 8 to 12 matched clips per language. The same recordings were used for each model that supports a language. The comparison combines new CPU and Hexagon runs with earlier matched OnePlus baselines for Parakeet and Qwen. It uses Lokey’s language hints, four CPU inference threads and the same model quantizations as the [initial Cohere benchmark](COHERE-ASR-BENCHMARK.md). [FLEURS test split](https://huggingface.co/datasets/google/fleurs)

Ranking uses the total number of word edits, or character edits for Mandarin and Japanese. Scoring folds case and ignores punctuation, Arabic diacritics and whitespace in character-based comparisons. Number formatting differences can still count as errors. Exact CPU ties prefer the smaller weights. Exact Hexagon ties prefer the lower median latency. This comparison measures a sample of read speech in each language.

## Measured rankings

The models appear in selection order for each backend. Quality percentages are lower when the model makes fewer errors on the sample. [Suggestions for all 39 languages](LANGUAGES.md)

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
