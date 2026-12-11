# Cohere Transcribe 2 Nano on OnePlus 15

Lokey ran all three models on a OnePlus 15 (CPH2747, Snapdragon SM8850, Hexagon v81, Android 17). The native probe invokes the same load and transcription entry points as Android dictation. Each configuration loaded once, processed the corpus once to warm up, then processed it again for measurement. CPU inference used four threads. Hexagon ran in balanced mode with the same CPU thread count for host work. All models used their default language detection.

## Shared clips

The shared set contains 12 public FLEURS test clips in English, Italian, Spanish and German, totaling 155.22 seconds and 312 reference words. Latency is the median across those clips after loading. Real-time factor is the median of each clip’s processing time divided by its duration. WER aggregates word edits over all 312 reference words. [FLEURS test data](https://huggingface.co/datasets/google/fleurs/tree/70bb2e84b976b7e960aa89f1c648e09c59f894dd)

| Model | Installed weights | CPU median | CPU RTF | CPU WER | Hexagon median | Hexagon RTF | Hexagon WER |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Cohere Transcribe 2 Nano Q4_K_M | 335 MB | 1,543 ms | 0.130 | 2.88% | 702 ms | 0.057 | 2.88% |
| Parakeet TDT 0.6B v3 Q4_K | 418 MB | 2,068 ms | 0.179 | 3.21% | 662 ms | 0.058 | 2.88% |
| Qwen3 ASR 0.6B Q4_K + Q8_0 encoder | 637 MB | 5,380 ms | 0.454 | 7.05% | 1,815 ms | 0.152 | 5.77% |

Cohere’s median CPU latency was 25% below Parakeet’s and 71% below Qwen’s. Hexagon cut Cohere’s median from 1,543 ms to 702 ms. A separate profile on the public JFK fixture recorded Cohere encoder and decoder matrix multiplications on HTP0. The runtime schedules supported operations on Hexagon and runs the rest on CPU.

## Arabic and Mandarin

Three additional test clips per language compared Cohere and Qwen. Arabic uses word error rate, and Mandarin uses character error rate. Scoring folds case and ignores punctuation, Arabic diacritics and Mandarin whitespace. Spoken and written number forms can score as different. All 18 Cohere transcripts matched exactly across CPU and Hexagon. Each model returned an empty transcript on the separate three-second silence fixture.

| Model | Arabic CPU median / WER | Arabic Hexagon median / WER | Mandarin CPU median / CER | Mandarin Hexagon median / CER |
| --- | ---: | ---: | ---: | ---: |
| Cohere | 1,918 ms / 11.59% | 483 ms / 11.59% | 1,356 ms / 2.47% | 261 ms / 2.47% |
| Qwen3 ASR | 6,356 ms / 20.29% | 2,310 ms / 21.74% | 3,626 ms / 0.00% | 1,246 ms / 0.00% |

The initial comparison used three clips per language. Automatic uses a later, broader comparison to rank the models. [Dictation rankings](AUTOMATIC-DICTATION.md)

## Reproduce the inference runs

Build the native probe with `python3 tools/build-native-probe.py tools/npu-speech-probe.c --build <hexagon-cmake-build-dir>`. Stage the binary, the matching `libggml-htp-v81.so`, and mono 16 kHz PCM WAV fixtures into `/data/local/tmp/lokey-asr-bench` on the test phone. Stage the weights as `cohere.gguf`, `parakeet.gguf`, `asr.gguf` and `encoder.gguf`. Use the model files linked from Lokey’s Models screen and the repacked Qwen files. [Cohere Q4_K_M GGUF](https://huggingface.co/handy-computer/cohere-transcribe-2.0-nano-gguf/blob/e964315c3683c5c767418452ccce0819f455ac11/cohere-transcribe-2.0-nano-Q4_K_M.gguf)

Run the probe for `cohere`, `parakeet` and `qwen`, first with `--backend cpu` and then with `--backend hexagon`. For each run, pass an explicit list of the relevant WAV filenames. Add `=language` to a filename to pass a language hint, such as `sample.wav=en` for Cohere or `sample.wav=Spanish` for Qwen.

```sh
python3 tools/probe-speech-npu.py --serial <serial> --remote /data/local/tmp/lokey-asr-bench \
  --model cohere --backend hexagon --dma64 0 --passes 2 --label cohere-hexagon \
  fleurs-en-1675.wav fleurs-en-1904.wav fleurs-en-1950.wav \
  fleurs-it-1787.wav fleurs-it-1849.wav fleurs-it-1883.wav \
  fleurs-es-1764.wav fleurs-es-1852.wav fleurs-es-2001.wav \
  fleurs-de-1738.wav fleurs-de-1849.wav fleurs-de-2003.wav \
  fleurs-ar-1730.wav fleurs-ar-1993.wav fleurs-ar-1995.wav \
  fleurs-zh-1883.wav fleurs-zh-1906.wav fleurs-zh-2006.wav silence.wav
```

Omit the Arabic and Mandarin clips for Parakeet. Use pass `1` for the timed measurements and run `--profile` separately to capture DSP operations without adding profiling overhead to the timing pass.
