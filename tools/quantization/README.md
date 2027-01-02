# Prediction model experiments

Use a fresh work directory outside the tracked sources. All paths below assume
`cd .local/base-vs` from the Lokey root. These tools run on the host. They
are independent of the app build and do not change the pinned inference runtime.

## Inputs

Use the full BF16 checkpoint for each model, including its tokenizer and
configuration. Extract only the text model. The replay uses the original
two Instruct downloads unchanged.

| Directory | Source | Revision |
| --- | --- | --- |
| lfm | [LiquidAI/LFM2.5-350M-Base](https://huggingface.co/LiquidAI/LFM2.5-350M-Base) | `9960764e30892e01f29a6dc23df2533fcd8bd5ae` |
| qwen | [Qwen/Qwen3.5-0.8B-Base](https://huggingface.co/Qwen/Qwen3.5-0.8B-Base) | `dc7cdfe2ee4154fa7e30f5b51ca41bfa40174e68` |
| g3 | [unsloth/gemma-3-270m](https://huggingface.co/unsloth/gemma-3-270m) | `edcf1fe394ee1168e7c5538afd104cfb1f7947e6` |
| g4 | [google/gemma-4-E2B](https://huggingface.co/google/gemma-4-E2B) | `433813a669639fd7eaa83155828e9000ed357d53` |

For Gemma 3 the [Google model](https://huggingface.co/google/gemma-3-270m)
was gated. Its public mirror has identical weights and SentencePiece model.
Use `tokenizer.model` with that checkpoint. The mirror's tokenizer JSON differs.
For Qwen include its single shard and index, and exclude the unused speculative
head with `--no-mtp`, as the converter below does.

Check the BF16 and SentencePiece SHA-256 values before conversion.

```sh
sha256sum -c ../../tools/quantization/inputs.sha256
```

## Build

Use llama.cpp [b44d81ddf](https://github.com/ggml-org/llama.cpp/commit/b44d81ddf5fb80e6befc4946a67efa901aa51bf0)
in `llama`. This was upstream HEAD at the start of the experiment. Use an
isolated Python environment for its converter. The runs used Python 3.12,
PyTorch 2.15.0+cpu, Transformers 5.27.1, NumPy 2.6.0 and the checkout's
gguf-py. The other dependencies are the converter's usual tokenizer, YAML,
protobuf, HTTP and progress libraries. No GPU is required.

```sh
tools=../../tools/quantization
cmake -S llama -B build -G Ninja -DCMAKE_BUILD_TYPE=Release -DGGML_NATIVE=ON \
    -DLLAMA_BUILD_EXAMPLES=OFF -DLLAMA_BUILD_TESTS=OFF -DLLAMA_BUILD_SERVER=OFF \
    -DLLAMA_CURL=OFF -DLLAMA_OPENSSL=OFF
cmake --build build -j 3 --target llama-quantize
cc -std=c11 -O3 -march=native -ffast-math -Illama/include -Illama/ggml/include \
    "$tools/calibrate.c" -Lbuild/bin -Wl,-rpath,'$ORIGIN/build/bin' -lllama -lggml-base -lm -o calibrate
cc -std=c11 -O3 -Illama/include -Illama/ggml/include "$tools/timed.c" \
    -Lbuild/bin -Wl,-rpath,'$ORIGIN/build/bin' -lllama -o timed
```

## Convert and quantize

`convert.py` invokes the upstream converter with `--outtype bf16`. It maps
unchanged BF16 embedding tables directly into the writer to avoid expanding
Gemma 4's 4.7 GB per-layer table to FP32 on an 8 GB machine. It checks each
embedding against the original bytes. llama.cpp keeps small tensors such as
normalization vectors in FP32. Every baseline and allocation starts from that
BF16 GGUF. The code never enables requantization.

```sh
export OMP_NUM_THREADS=3 OPENBLAS_NUM_THREADS=1 HF_HUB_OFFLINE=1
for key in lfm qwen g3 g4; do python "$tools/convert.py" "$key" || exit 1; done
quantize=build/bin/llama-quantize
"$quantize" --max-buffer-size 128 lfm-bf16.gguf LFM2.5-350M-Base-Q4_K_M.gguf Q4_K_M 3
"$quantize" --max-buffer-size 128 qwen-bf16.gguf Qwen3.5-0.8B-Base-Q4_K_M.gguf Q4_K_M 3
"$quantize" --max-buffer-size 128 g3-bf16.gguf gemma-3-270m-Q4_K_M.gguf Q4_K_M 3
"$quantize" --max-buffer-size 128 g3-bf16.gguf gemma-3-270m-Q8_0.gguf Q8_0 4
"$quantize" --max-buffer-size 128 g4-bf16.gguf gemma-4-E2B-Q4_K_M.gguf Q4_K_M 3
for bits in 5 4; do
    "$quantize" --max-buffer-size 128 --token-embedding-type "Q${bits}_0" \
        g3-bf16.gguf "gemma-3-270m-emb$bits.gguf" Q4_K_M 4
done
```

For isolated CPU timing use `./timed lfm-bf16.gguf out.gguf 4` or
`./timed g3-bf16.gguf out.gguf 4 Q8_0`. It times the
llama.cpp C API call including file I/O, with a 128 MiB tensor buffer limit.
The Android run built the same source with NDK r28c for arm64-v8a, API 28,
armv8.2-a+dotprod+fp16, static llama.cpp and OpenMP disabled. Stage the input
GGUF and executable once. Run with four and eight threads. Verify input and
output hashes. Record USB times separately.

## Matched-size trials

Clone the following research repositories alongside `llama`. Only these trials
use them. Keep their source outside the app.

| Directory | Repository | Revision |
| --- | --- | --- |
| MACaQ | [Huawei CSL](https://github.com/huawei-csl/MACaQ) | `5509bc081ce5f46948e548c7b56857b09cabf77e` |
| GSQ | [ISTA DASLab](https://github.com/IST-DASLab/GSQ) | `03fc16484c369e3127225615d5e03e8d3a6043e3` |
| RCO | [ISTA DASLab](https://github.com/IST-DASLab/RCO) | `9a1e09c07d468109cbe60a1b87d5036034a79d10` |

Run `python "$tools/study.py" lfm` once per model, replacing `lfm` with
`qwen`, `g3` or `g4`. Use a fresh trial directory for each run. The code
calls llama.cpp through its C API to capture input activations at feed-forward
down projections. It uses six synthetic prompts independent of the test
replies and up to four greedy continuation tokens per prompt. For sensitivity,
three of those continuations are replayed, one per language. Each projection
in turn is degraded to Q2_K and its next-token distribution is compared to
BF16 at the final position. The last layer can have fewer activation samples
because llama.cpp only needs its final position during prefill.

These are small, CPU-scale experiments. Only the down projections can change.
Each allocation keeps the original number of Q4_K and Q6_K tensors for each
matrix shape. The code checks the final byte budget and verifies native
packing against gguf-py after code updates.

* **draw** adapts [Draw Things’ sensitivity and bit allocation procedure](https://engineering.drawthings.ai/p/llm-and-quantization).
  It scales each projection's measured KL by the ratio of sampled activation
  reconstruction errors at Q4_K or Q6_K to Q2_K. The largest estimated
  reductions get Q6_K. This tests allocation only. FTQ encoding, reconstruction
  training and distillation are outside this run.
* **mac** applies MACaQ-R's CPU refinement to the standard Q4_K_M codes.
  Four greedy steps use the BF16 input second moment with 1% diagonal damping.
  Block scales and offsets are fixed. The output runs in stock llama.cpp.
* **gsq** tests a CPU adaptation of GSQ and RCO. RCO uses 80 Adam iterations,
  tangent projection, budget retraction and moment transport. The objective
  approximates joint KL from the weighted log-probability shifts on the
  teacher's top 2,048 tokens. Hard rounding preserves the per-shape budget.
  llama.cpp then packs the selected types from BF16. GSQ's five-way grid
  optimizes the 32 most sensitive coordinates per row for 16 steps with
  fixed scales. CPU autograd and NumPy Gumbel noise replace CUDA RNG replay.
  A hard update must improve the row's calibration error. This differs from
  a full GSQ candidate database and end-to-end RCO training.

The [comparison](../../docs/BASE-PREDICTION.md) describes replay and scoring.
