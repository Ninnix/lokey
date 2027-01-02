# Lokey models

Commands and repository paths below are relative to the repository root.

## Local models

See [prediction speed and parity](PREDICTION-RUNTIME.md) for CPU and Hexagon measurements and the 240 ms search window.

Choose either predictor under **Models → Prediction**. Word completion, next-word suggestions, phrase prediction and autocorrection share the selected model.

| Prediction model | Download | SHA-256 |
| --- | ---: | --- |
| [Gemma 3 270M Base Q8_0](https://huggingface.co/Ninnix96/Lokey-Gemma-3-270M-GGUF) | 291,548,576 bytes | `2141681f22a959040183796c534242c76b76f46c967493471549fbfa4eea863d` |
| [Qwen3.5 0.8B Base GSQ-RCO Q4_K_M](https://huggingface.co/Ninnix96/Lokey-Qwen3.5-0.8B-Base-GGUF) | 534,707,488 bytes | `61892558c3e28ba8e4abe85e36b0bb1caf194ec9d060009d0d7bb83eb0c694c4` |

Automatic prefers Gemma on CPU and usually Qwen on supported Hexagon devices. See the [language table](LANGUAGES.md) for exceptions. If only one predictor is installed, Lokey uses it. Both conversions start from BF16 weights. See the [on-device comparison](BASE-PREDICTION.md) for the selection tradeoffs. The [Asian-language replay](ASIAN-PREDICTION.md) used the standard Qwen Q4_K_M variant.

Andrea Baccega ([@vekexasia](https://github.com/vekexasia)) first added [Gemma 3 270M Q8_0 for prediction in his Lokey fork](https://github.com/vekexasia/lokey/commit/e4eed08ad7724f133d6f3c166d7652a84a2e847d). In our OnePlus 15 CPU replay, Lokey’s BF16-derived Q8_0 conversion put the intended completion in the first three slots on 286 of 336 two-letter prefixes, up from 217 with LFM 2.5 Instruct.

### Replacing a model on update

An explicit LFM 2.5 Instruct selection moves to Gemma 3 Base. Qwen 3.5
Instruct moves to Qwen 3.5 Base. Automatic stays automatic. Home links
to the replacement card and shows the download size. The user starts
the transfer in Models. Until it succeeds, Lokey uses another installed
predictor if available, then falls back to local suggestions where available.
Retired weights cannot run in the current predictor.

Replacement files need additional space during the download. To reclaim
space first, use the trash icon on the replacement card. The confirmation
identifies the retired model. Removing it leaves any new partial download
intact. A canceled or failed transfer keeps the old files by default. After verifying the new size
and SHA-256 and renaming the download into place, Lokey deletes the retired
weights, partial downloads and validators. Startup rechecks the pinned hashes
before retrying interrupted cleanup. A queued download for a retired revision
does not authorize a new revision.

For a future change in either catalog, benchmark quality by language,
latency and memory on each backend. Keep the old option if it still wins
for a language or device class. Give new weights a distinct filename and
pinned URL, add every retired part to `Models.replacements` and map a
renamed preference in `Prefs`. Verify every file before retiring a bundle.
For converted models such as Qwen ASR, check the source hash before
repacking and install both parts before cleanup. Startup recovery skips
bundles without individual output hashes. Test cancellation, bad hashes,
a crash after install, stale jobs and missing languages.

### Dictation

Automatic chooses dictation models from the setup language, with the device language as the default. It follows a manually selected language-specific layout when recording dictation. It suggests the highest-ranked voice model for each language and backend and uses the highest-ranked installed model for dictation. Selecting either model manually preserves the other resolved choice and leaves Automatic. [Suggestions by language](LANGUAGES.md) · [Dictation rankings](AUTOMATIC-DICTATION.md)

Use the red trash icon on an installed model’s card to remove its download. Deleting Qwen ASR removes both the decoder and audio encoder. If the selected model is deleted, Lokey uses an available replacement.

Qwen ASR uses the recording language for Hindi and Spanish, and for Arabic and Mandarin when the Hexagon backend is active. Cohere uses the recording language as a hint when it supports that language and detects the language otherwise.

Every build includes the [TinyASR runtime](BUILD.md#tinyasr). Tap **Download**
under **Models → Speak → TinyASR**. The first download includes the selected language
and languages inferred from the current layout and saved layout shortcuts.
Automatic layouts follow the device language. Shared layouts use the selected
language if it matches, otherwise their default language. If none are supported,
**Languages** opens the picker. Choose **Use model** to switch to TinyASR.
Automatic considers only enabled languages whose TinyASR packs are installed.
On a later download, Lokey adds the requested language to the enabled set.
If you switch to a language unsupported by a manual choice, Lokey looks for
a compatible installed model and retains your original preference.

Open **Manage languages** to add or disable languages. Checked tiles are enabled.
A download arrow marks a missing pack. The header shows the selected count
and combined download size. Tap **Save** if all the files are local. Current languages stay active until
the transfer succeeds. English and Italian share a single pack.
Adding Spanish or Portuguese to that pair needs no extra download. English can
also reuse the Russian/Ukrainian or Khmer pack.

Unchecking a language disables it and leaves its files on the device.
To remove languages, tap **Delete** in the grid, select the languages and
tap **Delete** again. TinyASR keeps a shared pack while another enabled
language needs it. Removing the last pack also removes TinyLID and Silero VAD.

TinyLID chooses one enabled language for each recording. You can change languages
between messages. Words from a second language within the same recording can be
misheard. TinyASR uses full-context CPU recognition on release and keeps one
recognizer resident. For Filipino use Qwen3 ASR. For Maltese use Parakeet v3.
See [coverage and measurements](TINYASR-BENCHMARK.md).

Prediction still follows the language of recent text without changing the selected model; a new or ambiguous message may need several words to identify its language. The spacebar has no language label. Capability detection runs in the background; inference initialization retains CPU fallback.

Models → Statistics for nerds lets you turn on Record statistics. It starts off. While recording is on, the page also shows the fastest qualifying speed test completed with recording enabled. Turning recording off pauses collection, hides that record and keeps earlier results. Reset statistics clears the local totals, model timings and recorded speed test whether recording is on or off. The game's own personal bests stay in Try it.

The page shows progress toward character milestones, accepted suggestions, applied autocorrections and inserted dictations. Autocorrection shows N/A when switched off. Dictation shows N/A when microphone permission or a usable speech model is missing. For each model used, charts compare the median and 95th percentile over up to 64 recent measurements. Autocomplete times exclude loading and cached results. Speech times measure processing per second of recorded audio and exclude loading. Models may have processed different inputs. The statistics stay on the device.

Bundled frequency vocabularies cover 21 supported Latin-script languages: English, Italian, Spanish, French, Portuguese, German, Dutch, Swedish, Danish, Finnish, Polish, Czech, Slovak, Romanian, Hungarian, Turkish, Croatian, Slovenian, Estonian, Lithuanian and Latvian. This is not support for every European language or script. Vocabulary comes from Hermit Dave's [FrequencyWords](https://github.com/hermitdave/FrequencyWords), derived from OpenSubtitles, under CC BY-SA 4.0; attribution and regeneration instructions are in `assets/languages/CREDITS.txt` and `tools/prepare-languages.py`.

By default, a low-priority worker produces frequency/phrase suggestions after a 35 ms debounce, then ranks complete words from local model probabilities. A bounded search filters token pieces against the typed prefix before selection, adds their normalized log-probabilities, and scores the probability of ending each word. Up to three distinct completed words are displayed; weak word endings are excluded. The dictionary is a fallback rather than a whitelist: names, places, and technical terms can be generated without appearing in it. Native decoding starts at the current word boundary and constrains token sequences to the typed prefix, avoiding partial-token artifacts. Leading apostrophe fragments are rejected, while complete contractions remain valid. Short English contractions such as `Im` and `Ive` are handled without weakening the general protection for capitalized names and acronyms.

A RAM candidate pool retains up to 24 generated words plus the bounded, model-scored dictionary candidates at a word boundary. Prefix extensions select a precomputed state immediately on the UI thread; a thin pool is refilled in the background, and obsolete results are discarded. Up to three RAM checkpoints retain attention/recurrent model memory, exact token IDs, and matching output logits. Appending text decodes only the new tokens when the IDs match. Backspaces and cursor changes restore a matching checkpoint or rebuild the bounded context; speculative completions are restored separately. Editor-session changes clear both caches. No partial recurrent rewinds or disk prompt caches are used. Obsolete jobs cannot replace newer suggestions. If no completion is available yet, the typed word remains available to accept. Once the current word is recognized as complete, the entire text including that word is used for next-word suggestions; accepting one appends it. Partial completions remain available. Punctuation (`?`, `.`, `!`) is scored at its actual tokenizer boundary. Accepting punctuation preserves the final word and removes an intervening automatic space. Neural context uses the last 192 characters before the word boundary, leaving room inside the editor’s 240-character window for the typed prefix. Prediction context is not saved to disk. Private fields disable prediction and voice.

Autocorrection proposes nearby spellings from both the model and the fallback lexicon. It scores every token of a candidate and the probability that the word ends there, comparing the result against the original spelling in the same sentence. Candidates must beat the original by a confidence margin; unfamiliar terms can remain unchanged rather than being forced into a familiar word. Damerau edit distance limits automatic replacements to small spelling changes. Space and punctuation trigger correction; when inference is still running, the boundary is inserted immediately and a late correction is applied only if the editor text, cursor, and session still match. Other input is preserved. Existing words, capitalized unknown names, selected text, mid-word edits, addresses, numeric fields, no-suggestions fields, and private fields are protected. Known contraction forms are the exception to the short-word/name guards. Backspace immediately restores the original spelling, without immediately correcting it again. Enable autocorrection in Feel. Swipe typing, adaptive letters and autocorrection default to off; keyboard height defaults to 100%. Saved preferences take precedence.

Adaptive letter sizes use current on-device letter probabilities to
move shared keycap boundaries by at most 0.12 key pitch. Letter labels and their
original center targets stay fixed; active touches freeze geometry. Letter probabilities aggregate the current model-scored word likelihoods,
including generated and dictionary candidates when a text model is installed.
Without a text model, estimates come from the public dictionary/context counts.
Validated neural candidates/scores are
reused only in the active inference context in memory. Prefix candidates and
letter distributions are prepared on the worker, so a cached tap selects its
next state synchronously. Cache misses start immediately while adaptive letters
are enabled; fresh model inference still takes time.
No touch history, calibration, learned user profile or usage information is saved. Numeric, symbol, composition and private fields bypass adaptation.
Unsupported native alphabets keep fixed keys rather than reuse ASCII priors.

Swipe uses the original geometry decoder and selected text-model context scorer.
Public FrequencyWords dictionaries contain up to 50,000 swipe words for each of
21 Latin-script languages. They load lazily and are indexed by first/last letter
to avoid scanning every word. They do not change the installed text model's
vocabulary or its known-word autocorrection guards.

Without downloaded neural models, a small Kotlin engine reuses those bundled
vocabularies for completion, conservative correction and adaptive-letter priors
in the 21 Latin-script languages. A bounded pass from the resident small
dictionary returns first suggestions while the worker prepares the larger index.
Both passes start without the neural debounce.
A compact public word-pair/triple table adds short context for English, Italian,
Spanish, French, German, Portuguese and Turkish. These are fixed statistics from
Universal Dependencies 2.18, with source pins in `assets/context/sources.json`
and offline attribution in `context/CREDITS.txt`; they are not trained on user
input. Public vocabulary caches are bounded. Correction still needs the user
setting enabled, protects known words/names and uncertain candidates, and keeps
unfamiliar word endpoints unchanged. This helps common spelling errors but does
not provide LLM-level semantics. Native-script prediction coverage is unchanged;
bundled input-method conversion still works. Dictation and translation require
their optional neural models.

Audio is recorded as 16 kHz mono PCM in memory, with a 60-second limit, then transcribed locally. The microphone is released on stop, cancellation, editor changes, and keyboard dismissal. Transcripts are inserted only into the original editor session. Recording and inference never run on the UI thread. Internet access is used only for explicit model downloads; there are no analytics or remote inference endpoints.

Prediction, dictation and translation each retain their loaded model for two
minutes after their last use. A background task scheduled for the next idle
deadline releases idle weights, contexts, checkpoints and model-owned
CPU/Hexagon buffers.
It then asks Android's allocator to return unused heap pages to the OS, rather
than retaining large freed allocations in its caches.
Short pauses and repeated requests reuse the loaded model. Cached prediction
requests also count as use; an unused speech or translation model can expire
while prediction remains active. Speech starts warming when recording starts,
rather than every time the keyboard opens.
Loading and release run on background workers without a loading screen or
blocking typing. Dictionary suggestions remain available while text weights load.
Vocabulary initialization, editor cleanup and dictionary-only requests do not
renew the neural model's idle timestamp.
Repeated cleanup clears native state once until prediction work resumes, and
hidden keyboard callbacks do not refresh prediction. The memory task stops
entirely when no models are resident and is rearmed by a load or model-use job.
Busy inference can briefly postpone reclamation. These changes retain the same
models, scoring/search budgets, prediction delays and CPU/NPU power settings.

Whole worker jobs reserve their model across load/inference calls. Reclamation
skips busy workers and locked native contexts, and never cancels inference to
free memory. Native generations invalidate Kotlin load identities and candidate
caches after eviction, so the next request reloads normally. Android memory
pressure callbacks can request earlier reclamation of models without active
jobs. The deadline task remains necessary on Android versions that no longer
deliver older memory-pressure levels. Timers do not wake a sleeping phone;
expired models can be reclaimed when execution resumes. Shared runtime/device
initialization stays available for subsequent loads; model files and user
settings remain on disk.

Models → Speak offers TinyASR, Parakeet v3, Qwen3-ASR-0.6B and Cohere Transcribe 2 Nano. Cohere uses the 335 MB handy-computer Q4_K_M single-file GGUF through the Loina whisper.cpp fork. Qwen downloads the pinned `cstr/qwen3-asr-0.6b-GGUF` single-file conversion (631 MB), verifies SHA-256, and repacks it for llama.cpp into `Qwen3-ASR-0.6B-Q4_K.gguf` (429 MB) and `mmproj-Qwen3-ASR-0.6B-cstr-Q8_0.gguf` (208 MB). The Q4_K decoder and Q8_0 encoder payloads are copied without requantization; the adapter renames tensors, supplies runtime metadata and generates the deterministic audio position table. The prepared files occupy 637 MB instead of 1.02 GB. Preparation temporarily needs space for both the download and the prepared files (about 1.27 GB, plus any previous Q8 installation). Successful installation removes the source and obsolete Q8 files. Existing Q8 users download the replacement from Models.

The C11 bridge uses llama.cpp and its mtmd public C APIs for the Qwen decoder and audio encoder. Speech jobs share one lock, can be cancelled, and preserve the active editor guard. The runtime revisions are pinned in `runtimes.json`; Parakeet carries a cropped relative-position view compatible with the newer shared GGML bounds checks.

On the OnePlus 15, Q4 passed repeated JFK transcription, official English and Chinese samples, and silence on CPU and Hexagon. Warm JFK transcription took 3.91 seconds on CPU and 1.41 seconds on Hexagon, versus 3.67 and 1.63 seconds with Q8 in the same harness. CPU process PSS after repeated JFK transcription fell from 1,766,262 KiB to 1,311,907 KiB (25.7%); process PSS does not fully account for accelerator allocations. These are limited fixtures, not a broad quality comparison; see `artifacts/oneplus15-asr-q4-summary.json`.

## Model files and licenses

The two text models are the curated Instruct versions. Both use Q4_K_M weights. Qwen3 ASR uses a Q4_K decoder and Q8_0 audio encoder from cstr's conversion. These format names are implementation details and are omitted from the Models cards. Paths and download URLs are defined in `app/src/main/java/org/lokey/app/Models.kt`; changing only a displayed name does not change a model.

Gemma is provided under the [Gemma Terms of Use](https://gemma.ai/resources/terms/). Its use is subject to Section 3.2 and the [Prohibited Use Policy](https://gemma.ai/resources/prohibited-use/). Qwen and Cohere weights use Apache 2.0 and Parakeet weights use CC BY 4.0. Runtime libraries and model weights have separate licenses. Models → Models & inference credits links the original models, conversions, pinned runtime sources and offline license texts.

Downloads use Hugging Face or GitHub and may expose network metadata to the host. See [PRIVACY.md](PRIVACY.md). Lokey sends no prediction, translation or audio content in a model download.

## Translation

TinyTranslate uses the source and target from the [translation bar](KEYBOARD.md#clipboard-and-translation). A new draft starts with the language selected in Lokey or, if you left that language out of your download, the first language you chose. The keyboard remembers the destination. Changing either language invalidates the translation cache.

When the opening direction needs files, **Tools → Translate** opens **Models → Translate** below **Speak** and highlights TinyTranslate before reading any editor text. Tap **Download** to open the language picker. Select at least two languages and confirm the download. The picker shows the combined size of missing files. Each selected language works as both source and target. Tap **Languages** to add more later.

The picker downloads a shared core plus a vocabulary, encoder and decoder for each language. English and Italian together need 61.18 MB. Additional languages reuse the core. The [pack manifest](../app/src/main/assets/tinytranslate.txt) covers all 75 catalog languages, including Filipino (`tl`). The APK includes the runtime and manifest only.

To remove individual languages, tap **Delete** in the language grid, select the languages and tap **Delete** again. This removes their files and keeps the core while other languages remain. If you remove a language from your starting pair, Lokey uses another installed language when possible. Translation needs at least two languages.

Downloads from the [pinned TinyTranslate revision](https://github.com/dkaraush/tinytranslate/tree/7a5531ca12c0712394664dd7dc9f94d888c9a6c5) use the existing resumable queue. Lokey checks compressed size and SHA-256 before unpacking each file, then verifies installed size before renaming it. In Models, tap the **TinyTranslate** name to expand its details. Choose **Delete** and confirm to remove all TinyTranslate files, including partial downloads. The runtime and model packs are covered by the bundled Apache 2.0 notice. See the [OnePlus comparison](TINYTRANSLATE-BENCHMARK.md) for measurements and limitations.

Only TinyTranslate can translate. Changing either language during a draft starts any needed downloads automatically and keeps the editor open. A second choice joins the same queue. Translation waits for all five files for the active direction, including on a cache hit. Dictation in the source editor uses the active speech model. Review important output before sending.
