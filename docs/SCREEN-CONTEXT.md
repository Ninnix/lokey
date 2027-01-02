# Screen context

GitHub Full can use visible messages for suggestions, adaptive letter sizes,
autocorrection and incoming translation. The feature starts off. Users
who enabled the previous suggestions-only version must review the new
disclosure and select apps again. Google Play builds omit the
service, permission declaration, settings and service resources.

In **Feel → Typing features**, find **Privacy** and turn on **Screen context**. Read the separate
disclosure, choose **I agree**, choose individual apps under **Apps to read**
and enable **Lokey screen context** in Android Accessibility settings. No
app is preselected. Canceling the disclosure leaves access off. Enabling
the Android service alone cannot grant consent. Turn off Screen context in
Lokey to stop the service and forget the choices. Turning off access in Android
also stops capture.

**Apps to read** shows the launcher name, icon and estimated category.
Selected apps, common messaging apps and email handlers load first.
The rest of the list and the icons load in the background. Reopening
the picker during the same visit to Typing features can show the last
list immediately. Cached rows allow revocation. A new grant requires a
fresh launcher result. The preview stays in RAM and is discarded when
you leave the page or turn off Screen context.

Search narrows the visible list. In **Filters**, choose **Top**, **Show**
or **Hide** for each category, then **Apply**. **Suggested** prioritizes
Messages and Email, including WhatsApp, Gmail, Telegram and Messenger.
It hides Banking, Media & games and Other. The separate system-app filter
starts off so preinstalled mail and messaging apps can appear. **Show all**
clears the exclusions. Previously selected apps remain available for
revocation even in hidden categories. Filters never grant or revoke access.

Lokey checks [Android messaging and email intents](https://developer.android.com/reference/android/content/Intent#CATEGORY_APP_MESSAGING),
[application categories](https://developer.android.com/reference/android/content/pm/ApplicationInfo#category)
and local app identifiers and labels. Android groups many messaging and
email apps under Social. Banking detection relies on local names and
keywords and can miss apps or incorrectly classify them. Only select
individual apps you trust. Apps with no match appear under Other.

An accent dot and a Screen context label on the keyboard indicate when the
service watches an eligible editor. The dot remains when another status
occupies the label. Choose apps carefully. Selection covers every conversation
in the app, including private chats. Names and secrets may survive filtering.
A suggestion can repeat visible text and the application receives any word
you insert. See the [privacy policy](PRIVACY.md#screen-context-in-github-full).

## Scope and lifetime

* The IME requires consent, a selected package, a ready model, a visible
  keyboard and a normal text editor. It excludes private fields, passwords,
  numbers, email, names, addresses, URLs, no-suggestions and no-personalized-
  learning fields. Dictation and keyboard tools suspend capture.
* The service subscribes to events only while watching. It uses window and
  focus metadata to invalidate on app changes. It never uses event text.
  Android can report events from other packages. Only a focused application
  window with a matching root can supply text. Every node must match the
  editor package. Capture stops at the lock screen.
* Each new editor session, including another editor in the same package,
  invalidates the previous generation and requests an immediate scan.
  Clicks, focus changes, relevant
  window and content changes, and scrolling invalidate before the 180 ms
  debounce. Ordinary text edits, selection changes and EditText content
  or scroll events do not request traversal. Apps that report every key
  as a general subtree change can still trigger scans.
* The IME drops suggestions, queued callbacks, correction and word caches
  immediately on invalidation, hide, finish, disconnect or revocation.
  A cancellation flag interrupts native work without blocking the UI.
  The serialized prediction worker clears model memory, checkpoints and
  logits before the next request. Late captures and results must still
  match their generation. There is no package-only reuse across sessions.
* Android provides no universal chat ID. If an app silently replaces
  a conversation without an editor or accessibility change, Lokey cannot
  detect it until the next signal. Delayed events and apps that expose old
  views during animations also limit isolation. Leave untrusted apps off.
* Lokey saves consent, selected package names and app filters. Context is held
  in RAM, excluded from logging, statistics and personal learning, and
  never sent to a server. Android [node caching](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#setCacheEnabled(boolean))
  is disabled for this service from API 33. Older devices use platform
  caching and Lokey releases obtained nodes. Dropping references does not
  guarantee physical zeroization of all runtime allocations.

### Extraction

A background worker visits up to 160 nodes including attempted child lookups,
to depth 18, with a 120 ms soft deadline. A single Android call can outlast
the deadline. The worker skips password, sensitive and control subtrees and
uses only visible text leaves. It ignores editable values, hints, clickable
controls, headings, common UI labels, timestamps, likely identifiers,
credential phrases, links and lines with three or more digits. Filters
are conservative and can discard genuine messages.

A visible focused editor supplies the anchor. Without it the result is
empty. Among nodes above the editor that overlap it horizontally, prefer
the nearest copy of each line, keep at most ten lines and 1,024 UTF-16
code units, then sort by top and left coordinates. This reconstructs visual
order even for reversed lists. A header such as a contact name followed by
an online status is discarded. No screenshots, OCR, gestures, accessibility
actions or extra libraries are used.

### Prediction

A downloaded predictor uses the prefix for word suggestions and ranking,
including short continuations if [Multi-word suggestions](KEYBOARD.md#multi-word-suggestions)
is also enabled. Language detection and spelling candidates use the editor.
When all nearby corrections are dictionary words, the model can score the
original and those candidates in the combined context. It still protects known
words and names, requires the existing confidence margins and supports undo.

With **Adaptive letter sizes** on, the Latin keyboard combines normalized
first-token probabilities and whole-word probabilities in equal parts
when both are available. Each candidate adds weight to the next letter
after the typed prefix. The boundary limit stays at 12% of the key pitch.
The result is cached per prefix and discarded on a conversation change.

The model sees its usual language header, the most recent
32 tokens of screen text, a newline, and the typed stem. The existing
192-character editor window takes priority. If the combined prompt exceeds
240 model tokens, the request uses the editor alone. Multi-word suggestions
can start after the first word only when the prompt includes screen text.
An empty or omitted prefix keeps the usual four-word minimum.

The worker uses the loaded tokenizer to take the suffix once per context
and model generation. A fixed prefix lets the existing KV and recurrent
checkpoints reuse matching token IDs. Keeping the newline when the field
is empty prevents the first word from changing the last punctuation token.
Tokenization can still change at word boundaries. While waiting for the
first scan, the IME can offer dictionary suggestions. An empty field with
a usable capture starts a single speculative prefill on the prediction
worker before dictionary lookup. It survives the first keystroke. A new
conversation cancels it. When a draft is already present, the worker
processes the combined prompt directly.

The dictionary can publish at the usual 85 ms deadline. The completion
search publishes up to three words early when all three pass the score
cutoff and every pending path scores below the third word. Extensions
cannot increase a path's log probability. The search continues to fill
the cache. Corrections, ordinary learned completions and longer lists wait
for their scores. One model update may replace the dictionary. A held
touch defers that update until release and new input discards it.

On a new keystroke the previous search can finish its leading words if
the sentence still matches and the word continues its prefix. The new
request looks them up by model, generation, boundary and prefix, then
applies its own casing and ranking. Once those words settle, the worker
yields to the new request. An incompatible edit stops the old search
between decoding steps. Neither path resets the prompt. Changing editor
or conversation still cancels the entire session and clears native state.

With phrases enabled, the worker can extend the visible first word as
soon as the first three settle. It restores the prompt before and after
the continuation and resumes the remaining search. A new request stops
the phrase even if it can reuse the single words. If fewer than three
words qualify, the usual end-of-search rules apply. Paths below the
existing five-unit log probability cutoff can be skipped entirely.

### Incoming translation

Turn on **Translate · Screen context** in the same Privacy panel. Choose the
conversation languages under **Models → TinyTranslate** and install
their packs. The incoming strip reverses the tool's
direction, so an English → Italian draft setting shows Italian → English
above the keyboard. Tap the direction to swap it for this session.
The strip uses the last eligible visible line, which can be a line you sent.
It cannot determine the sender or automatically identify the language.

After 600 ms without a new line, the strip displays partial results as
they arrive. Changing focus, scrolling, closing the keyboard or revoking
access clears the preview and cancels old work. It never writes to the
editor, clipboard or a file. Screen events cannot start a download. If
neither a predictor nor an enabled translation pair is ready, capture
stays off.

### Swipe to type

Swipe still generates up to 16 candidates from the gesture and local
lexicon. With Screen context active, it can rank those candidates from
the model's existing scores for the exact combined prompt. A cache miss
uses the original editor-only scoring. The gesture never triggers a
screen scan or a conversation prefill. The maximum advantage from the
model is 2.24 gesture score units. Switching conversations discards the
pending gesture, alternatives and queued swipes. See the [latency and
swipe measurements](PREDICTION-RESPONSE.md).

### Learn from typing

When both options are on, Lokey can promote a familiar word among the
first three visible model candidates. It reads existing word counts in
the current layout and language. This never introduces a word from
another conversation or a learned correction into the candidate list.
While the indicator is active, the keyboard suspends word and correction
learning even when capture is pending or empty.

The model returns whole-word log probabilities with the early and final
results. The original order and scores stay in the current session's
cache. A lookup needs at most three counts and no additional model call.
An effective count of three after age decay qualifies, and eight reaches
the maximum boost. For a count of `n`, the boost is
`cap × min(1, ln(n) / ln(8))`. The cap is 1.0 after a single typed letter
and 0.25 elsewhere. Strong model leads survive even large counts.
The [OnePlus comparison](SCREEN-PERSONALIZATION.md) covers both models.

The [multilingual measurements and live switch tests](SCREEN-BENCHMARK.md)
cover the new behavior on both LFM and Qwen.

## Initial measurements before speculative prefill and early publication

OnePlus 15 (CPH2747), Android API 37, ARM64 debug build, LFM2.5 350M
Q4_K_M on CPU. [Measurements](benchmarks/screen-context/android.json)
contain only synthetic results. The baseline uses production code at
`5775264` with the same test harness and no context. Off uses GitHub Full
with no prefix. Each row has 20 English replies, including eight pairs
with identical stems and different targets, and four controls. There was
one unscored warmup and a cache reset for each reply. Scores count the
target in the engine's first or first three neural candidates, ignoring
case. They do not measure user acceptance or guarantee a candidate was
displayed.

| Budget | Top 1 | Top 3 | First neural p50 / p95 (ms) | Continued p50 (ms) | Request p95 (ms) | PSS (MiB) |
|---|---:|---:|---:|---:|---:|---:|
| Baseline | 1 | 3 | 399 / 432 | 318 | 3.07 | 334.5 |
| Off | 1 | 3 | 411 / 430 | 311 | 3.12 | 335.1 |
| 8 | 9 | 13 | 505 / 529 | 325 | 3.10 | 334.9 |
| 16 | 8 | 11 | 589 / 615 | 330 | 3.23 | 335.7 |
| 32 | 8 | 10 | 681 / 701 | 313 | 3.08 | 337.8 |
| 64 | 8 | 9 | 1069 / 1092 | 329 | 3.34 | 340.4 |
| 96 | 9 | 14 | 1365 / 1403 | 331 | 2.98 | 343.7 |
| 128 | 9 | 13 | 1655 / 1694 | 327 | 3.10 | 347.0 |

Time to first publication including dictionary fallback had a median near
85 ms in every row. Neural times measure from request to the result, polled
every millisecond. Continued time follows appending the target and a space.
Request time measures the synchronous main-thread call for six successive
letters per case, 24 ms apart. PSS is median process memory sampled after
the continuation, not a peak. These measurements exclude the debounce and
tree scan. The fixed-budget cases use nonempty stems, unaffected by the
empty-field newline change.

With one extra message between the clue and reply, 8, 16 and 32 tokens
scored 3, 5 and 7 top-three hits respectively. **32 tokens** preserves
more of that earlier message while keeping the observed initial model
delay below a second. Eight tokens worked well on immediate clues. The
sample is too small to establish an optimal budget across apps or languages.

### Cost of changing the prefix

The rank-only test feeds an empty reply then 22 successive words. It
ranks three choices, excluding completion search. Each cell is the median
of three timed runs after warmup. The dynamic schedule uses 128 tokens
when empty, 96 at 1–3 words, 64 at 4–10, 32 at 11–20 and zero thereafter.

| Prefix | Empty | Word 1 | Word 4 | Word 11 | Word 21 |
|---|---:|---:|---:|---:|---:|
| Fixed 32, ms | 209 | 13 | 15 | 11 | 12 |
| Dynamic, ms | 717 | 584 | 416 | 267 | 154 |

Each budget change lost prefix reuse. Summing the 23 step medians gives
496 ms fixed and 2,400 ms dynamic. With the previous trailing-newline
trim, word 1 alone took 213 ms at 32 tokens. The dynamic schedule remains
a benchmark option.

### Typing

The [cross-process replay](TESTING.md#fast-typing-across-keyboards) used
English QWERTY with the fast typing profile, one warmup, three measured
rounds and a 24 ms event interval (500 offered WPM). All nine measured
rounds matched all 52 edits. Per-round delivery p95 values were 8/6/7 ms
on the baseline, 9/6/7 ms off, and 10/5/6 ms with a synthetic prefix.
The 1 ms difference in medians is within run-to-run variation. This test
exercised the IME and prediction work without granting the accessibility
service access to personal apps. It excludes live service overhead.

## Reproduction and regression checks

Use a dedicated test device with the [matching app and test APKs](BUILD.md#distributions).
Complete setup, download LFM, leave the accessibility service off and
unlock the test screen. Run the Play command with the Play app installed
and the Full command with Full installed.

```sh
python3 tools/test-device.py --serial SERIAL --label play --install-tests screencontext
python3 tools/test-device.py --serial SERIAL --label full --flavor githubFull --install-tests \
  screencontext screenui privacy fasttyping stablesuggestions \
  screenbench-0 screenbench-8 screenbench-16 screenbench-32 screenbench-64 \
  screenbench-96 screenbench-128 screenlong-8 screenlong-16 screenlong-32 screenbudget
```

Full checks the noisy out-of-order chat fixture, sensitive nodes, allowlist
and editor exclusions, repeated typing events, same-package invalidation,
late captures and requests, UTF-8 token boundaries, warm/cold score parity
and statistics. Model-dependent checks report false if LFM is missing.
The app filter tests cover classification, priority, search, hidden
categories, system apps and access to selected apps. On API 29+
`screenui` checks consent, labels, icons, filter changes, selection,
revocation, stale preview rows and an Android node tree from a synthetic
activity. It reports the first label, first icon, first enabled row and
full list timings on the initial open and on reopening. Only timings
and check outcomes are recorded.
Play checks installed services and class absence.

For the typing comparison, use an isolated test application ID starting
with `org.lokey.app.fasttyping`, run `fasttypingprofile`, and follow the
cross-process replay instructions with `--keyboards lokey --ime
PACKAGE/org.lokey.app.LokeyService --intervals 24 --rounds 3`. For the active
run start the following instrumentation in another terminal two seconds
before replay. It injects a fixture only into the benchmark editor for up
to a minute. Verify that it reports a synthetic session.

```sh
adb shell am instrument -w -e mode screenreplay PACKAGE.test/org.lokey.app.KeyboardTest
```

Before release on a dedicated test device, grant Full access only to a
synthetic messaging app. Switch between two threads with the same empty
editor during prefill and again after suggestions appear. Check that the
old suggestions disappear immediately on the transition, including when
the keyboard stays open. Repeat with scrolling, a new message, a different
editor, a non-selected app, keyboard dismissal, service revocation and
screen lock. Check the indicator and verify with unique synthetic words.
The [live test](SCREEN-BENCHMARK.md) exercises the installed IME and real
events in an isolated synthetic app using a temporary Android test connection.
Third-party chats and system service authorization are outside that test.

## Distribution check

Only upload the Play bundle to Google Play. Full declares a non-accessibility
tool and requires separate prominent disclosure and affirmative consent
before opening system settings. It performs no automated actions. Any
future distribution of the service on Play would require a fresh review
against [Google Play's AccessibilityService policy](https://support.google.com/googleplay/android-developer/answer/10964491?hl=en),
including the permission declaration, demonstration and store disclosure.

```sh
python3 tools/check-distribution.py play app/build/outputs/bundle/playRelease/app-play-release.aab
python3 tools/check-distribution.py githubFull app/build/outputs/apk/githubFull/release/app-githubFull-release.apk
```

## Origin

Andrea Baccega's [initial change](https://github.com/vekexasia/lokey/commit/12860b9857694d4ee9a7fc3d00fc2722da3596c5)
and follow-ups `5bb3028`, `d69d9b0`, `37ed500`, `4a7ea0c`, `c323d62`
and [`2c698ba`](https://github.com/vekexasia/lokey/commit/2c698ba1a736333841c369a7a3f792334a4f97cb)
were selectively cherry-picked with attribution. The integration uses
Lokey's current editor and prediction lifecycle. Multi-word suggestions
were integrated separately in the common keyboard code.

The early single-word callback and touch deferral come from Andrea Baccega's
[`5060a6f`](https://github.com/vekexasia/lokey/commit/5060a6ff10045c2c184bf3b972c431bae69d44f0).
The search cancellation, reuse and early phrase changes also adapt
`5060a6f`. Swipe ranking adapts the separate hunk in [`12860b9`](https://github.com/vekexasia/lokey/commit/12860b9857694d4ee9a7fc3d00fc2722da3596c5).
