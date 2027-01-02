# Using the keyboard

Commands and repository paths below are relative to the repository root.

Open **Feel → Typing features** to change how the keyboard works.

- **Keyboard & voice** groups swipe typing, adaptive letter sizes, the spacebar action and one-tap speech.
- **Prediction & correction** lets you toggle autocorrect and multi-word suggestions independently.
- **Privacy** lets you control learning, erase learned data and manage Screen context in GitHub Full.

## Multi-word suggestions

Under **Prediction & correction**, switch **Multi-word suggestions** on or
off. It starts off in both builds and requires a downloaded text model.
It works independently of Screen context and needs no additional permissions.

With typed text alone, Lokey waits for four words in the current sentence
and a space. It may offer two words when the first scores highly and the
model has fewer than three single words to offer. A new sentence or line
starts the count over. [Tests on the OnePlus](PHRASES.md) found a small
benefit for predictable expressions and little benefit for ordinary chat.

In GitHub Full, when the model receives messages from
[Screen context](SCREEN-CONTEXT.md), it can offer two or three words
after just one word and a space. Single-word suggestions work throughout.

Tap the last suggestion to insert the whole phrase when available. The first
slot keeps the best single word, including for the Prediction spacebar
action. The phrase can arrive as soon as the first three choices settle.
Holding a key defers the update, and typing new text discards it.

## Enter and Done

Tap the bottom-right key for the action shown. **Enter** sends Return in a terminal or inserts a new line in a text box. **Done** tells the app you’ve finished editing, which may close the keyboard. **Send**, **Search**, **Next** and **Go** follow the active field. The small microphone indicates that holding the same key starts dictation when available.

## Apps and Super shortcuts

Hold **?123** to open the Tools grid next to the key. Slide to a tool or release and tap one. To search installed apps, hold **?123** as **Super** and tap **Space** with another finger. You can also slide to **Space** and release or tap **Space** while Tools is open.

The search panel floats below the status bar and shows up to five results. You can still tap the app between the panel and keyboard. Type part of a name, such as `tgm` for Telegram. The row above the keys has ↑, ↓ and Esc on the right. On the left, tap an icon to reopen an app you recently launched through Lokey. Swipe across the icons to see more. Use ↑ or ↓ to select a result and Enter to open it. Tap a result to open it directly. Esc or Back cancels the search. Search stays inside Lokey.

In **Feel → Tools**, choose which tools appear when you hold **?123**. With **Apps** enabled, the **Super** section lets you turn on **Search apps** and **App shortcuts** independently. Enabling **App shortcuts** shows the available key combinations and moves Tools into the suggestion row, leaving the letter keys free. This option starts off. Hold **?123** and tap a key, or release **?123** when the row appears and then tap the key.

| Key | Action |
| --- | --- |
| D | Search apps |
| B | Browser |
| E | Email |
| F | Files |
| C | Calendar |
| M | Maps |
| S | Messages |
| T or Enter | Terminal |

D and T follow [OmaLauncher](https://github.com/SimonSchubert/omalauncher#keyboard-and-gamepad). Inside OmaLauncher, Lokey forwards Super+T to the launcher. From other apps, the terminal shortcut needs a launchable OmaLauncher terminal or Termux. Android chooses the handler for common apps.

You can turn **Super + Space** on or off separately. Turning off **Apps** disables app shortcuts and search, restores the grid and clears recent apps. Private fields, dictation and other open tools restrict availability.

## Neovim

Enable **Feel → Keyboard size → Neovim** for an extra row above the text keyboard in any theme. Tap **Esc** to leave Insert mode, **Tab** to complete or indent, or use **← ↓ ↑ →** to move. Tap **Ctrl**, then a letter for a shortcut such as **Ctrl+C** or **Ctrl+W**. Ctrl highlights until the next key. Tap Ctrl again to cancel. The receiving terminal or editor handles the shortcuts. The number pad stays unchanged.

## Gestures

- The number row is visible by default. Hold a digit for its alternate symbol.
- Flick up on a letter or digit for the alternate shown on the key. Hold and slide for more choices. Shift and Caps Lock also apply to accents.
- Tap the period key for `.` or flick right for `?`, left for `!` or up for `,`. Hold for all three choices.
- Slide across the spacebar to move the cursor inside the active text field. It stops at the beginning and end, including in empty fields, without moving focus to other controls. Hold Enter to record and release to transcribe.
- While holding Enter, slide up to lock recording. Release your finger and keep talking; the same Enter key becomes Stop. Tap it to stop and transcribe. Slide left while holding, or tap Cancel in the waveform row, to discard audio. The suggestion row shows live microphone levels and a timer while recording.
- Hold Shift to turn on Caps Lock and tap it once to turn it off. Tapping Shift cycles off → one uppercase letter → Caps Lock → off. Active Shift and Caps Lock use the theme’s accent color. Hold Delete for repeat. Hold ?123 for Clipboard, Translate, Layout, Emoji and Apps. Android’s system keyboard switcher remains available.
- Hold comma for quick emojis and slide to **…** to open the emoji picker. You can also hold **?123** and choose **Emoji**.
- Quick emojis show your six most used with **Learn from typing** on, or your six most recent with it off. Starter emojis fill any empty slots.
- Hold the thin handle above predictions for 400 ms, then drag up/down to change keyboard height live between 85% and 120%. Release to save; a cancelled drag restores the prior height.
- After three seconds without input, Enter becomes slightly wider over 180 ms. Letter rows stay fixed. Touching a key restores its standard size after release; no target moves beneath a held finger. Recording/resize gestures suspend idle expansion.
- Feel → Swipe to type enables optional glide input (off by default). Slide across letters and lift for a word. Shape matching combines the detected language’s vocabulary with local model scores. In GitHub Full, an active [Screen context](SCREEN-CONTEXT.md#swipe-to-type) can help resolve similar gestures when the model has already processed the conversation and draft. Alternate words stay in predictions until typing continues. Short upward accent flicks, held accents, space-cursor movement, and voice gestures remain available. Swipe input respects one-letter Shift and Caps Lock. Stale editor results are rejected and consecutive swipes are queued.

Under **Keyboard & voice**, choose a mode for **Spacebar action**.

- **Cursor** is the default. Tap for a space. Hold or slide to move the cursor.
- **Prediction** accepts the first current suggestion on tap. Hold for an ordinary space. If a suggestion is unavailable or stale, tapping inserts a space as usual.
- **Dictation** inserts a space on tap. Hold to record, then release to transcribe. Slide up while recording to lock, or slide left to cancel. The Enter key can stop a locked recording.

Horizontal spacebar swipes move the cursor in all three modes. Prediction acceptance uses the active editor and preserves ordinary space behavior in private fields, terminals, and composition.

## Symbols, numbers, and landscape

Tap `?123` for common punctuation, including the layout’s question mark. Tap `=/<` for more symbols. In International Dead Keys, punctuation on the symbol pages is entered directly.

In **Feel → Keyboard size**, drag the height slider between 85% and 120%. The preview updates as you adjust the height, number row and Neovim controls. Rotate the phone to see the split keyboard in landscape.

Turn off **Show number row** to make letter keys taller at the same keyboard height. This applies to built-in layouts in portrait and landscape, including the split layout. Both `?123` pages still have digits. Custom layouts use the rows saved in the layout editor.

Numeric fields open a keypad with `123` at the top and `0` at the bottom. Decimal, signed, and phone fields show the keys their field type accepts. The keypad starts with digits immediately at its top edge.

Under **Feel → Keyboard size**, turn on **Split keyboard in landscape** to put the letter and symbol keys under both thumbs. Each half has a spacebar and room for two suggestions. The center gap shows the editor behind the keyboard.

## Switch sound and feel

Feel offers eight recorded profiles: Cherry MX Red (linear), Gateron Brown (subtle tactile), Cherry MX Brown (firmer tactile), Cherry MX Blue (clicky), Holy Panda (strong tactile), Kailh BOX Jade (click bar), Razer Green (bright clicky), and Topre 45g (soft electrocapacitive dome). Select & preview plays a short sequence. The preview pads respond separately to press and release. The Haptics switch controls key feedback and the pulse when voice capture starts. Sound volume, release sound volume, haptic strength, and return haptics are independent controls. Silent mode silences the recordings.

Cherry MX Red bundles 86 actual per-key press/release samples from the MIT-licensed Mechvibes recordings. The other seven switch profiles are also bundled and work offline immediately. Cherry MX Red is the default on first installation. The other seven recordings add about 0.23 MB of audio to the APK (0.66 MB for all eight). SoundPool decodes these ahead of typing, with no waveform synthesis or file access in the keypress sound path. Per-key Red sounds distinguish letters, digits, space, Enter, Backspace, and modifiers. Android's LOW_TICK, TICK, and CLICK primitives form distinct switch-specific haptic profiles when supported. Samsung's lighter primitives use a higher amplitude range. When a switch's primitives are unavailable, Lokey can use calibrated Android tap effects, amplitude waveforms, or timed pulses, depending on device support. The phone cannot reproduce physical key travel or spring resistance.

Gateron Brown is a separate recorded tap from the WhatPulse switch sound board, bundled with the APK. It has no separate release recording. Credits are available in Feel and in `app/src/main/assets/switches/CREDITS.txt`; the bundled recording license is beside it. `tools/prepare-switches.py` documents the sample slicing process and uses the original Mechvibes timing maps with a development-time ffmpeg conversion.

## Speed test

Tap **Speed test** above the Try it editor. Back returns to the draft. The test uses the opening of Dante's Inferno I in the selected language. The English passage comes from [Henry Wadsworth Longfellow's 1867 translation](https://www.gutenberg.org/ebooks/1004).

Follow the faded text. The timer starts on first input and freezes when all positions have been scored. Each letter, space and punctuation mark counts on the first attempt. Mistakes appear in the accent color and break the combo. Editing earlier text cannot earn extra points. Each ten consecutive hits adds a multiplier level up to ×4. WPM measures correct characters per minute divided by five.

The three stars track 30 WPM, 90% accuracy and a streak of 30 correct characters (×4). Speed and accuracy use the final values, while the streak uses the longest combo. Prediction taps and inserted words are tracked, including multi-word suggestions. Voice and paste turn a run into practice, with no stars or records.

Personal bests require at least 90% accuracy and are kept per passage and layout. If Record statistics is on, the fastest qualifying run across passages and layouts also appears in Statistics for nerds. Reset statistics clears that entry and keeps the game's personal bests.

Records stay on the phone. Share result opens Android's share sheet with a generated 1080×1350 PNG; the image is exposed through a read-only, URI-granted provider. No account, leaderboard, server, or new Android dependencies are used. `artifacts/speedtest-scorecard-preview.png` is a synthetic preview from the test, not a measured typing record.

`tools/device-test.sh multilingual` compares language detection, partial-word completions, next-word suggestions, typo candidates and prefix-cache timings across installed models. `correction` tests real Android editor replacement and undo, stale results, addresses, cursor moves and disabled correction. `speed` tests scoring, combos, misses, timing, prediction counters, practice mode, restart and PNG sharing. `artifacts/oneplus-multilingual.json` contains the device comparison: 14 short cases in Italian, Spanish, French and English. Qwen and OneJev included the expected word in all 14; LFM did so in 12. Median immediate-vocabulary timing was 44–50 ms, and median warm end-to-end model results were 101 ms (LFM), 142 ms (Qwen), and 150 ms (OneJev), including debounce. These fixtures are a regression check, not a broad language-quality or typing-speed evaluation. Earlier seven-English-prompt timings above used the original predictor.

`python3 tools/ui-prediction-test.py` verifies the installed IME in Lokey’s own editor: Italian, Spanish, French and English typos corrected on space and restored by Backspace. Each phone interaction is guarded against another app becoming foreground. Results are in `artifacts/oneplus-live-prediction.json`.

`tools/device-test.sh interaction` checks idle expansion, fixed touch targets, direct resize/save/cancel, swipe on/off, consumed Shift, new-sentence capitalization, Caps Lock, accent flicks, held accents, and space-cursor gestures. `flow` evaluates noisy swipe paths in four languages including accented words. `imeflow` injects guarded real touch paths into Lokey’s own editor to verify word commits, consecutive swipes, immediate subsequent taps, punctuation spacing, and sentence-level suggestion acceptance. `sentence` checks contextual punctuation and next-word insertion semantics before a trailing space. Keyboard-only captures are saved by the interaction checks.

## Appearance

The sun/moon button changes the app appearance independently of the keyboard. It plays a short real light-switch recording by VSokorelos (CC0), with slightly different on/off pitches; silent/vibrate modes and the system sound volume are respected. Credits are in `assets/ui/CREDITS.txt`.

Feel → Appearance & keyboard themes offers the default charcoal preset, a white preset with orange Enter and active Caps, the bundled Great Wave image supplied by the user, and custom/image styles. The orange is a saturated `#FF5A00` screen approximation inspired by [Computer–1’s RAL 2004 finish](https://teenage.engineering/products/computer-1) and [rabbit r1’s Luminous Orange](https://www.rabbit.tech/newsroom/introducing-r1), rather than a calibrated reproduction of physical paint. The color editor has exactly three palette controls: Background, Keys, and Accent. Keys applies a solid fill to all normal keys, including Space, inactive Shift, Backspace and Numbers, and clears previous row/individual overrides. Enter and active Caps keep the Accent color. Selecting a built-in theme resets color overrides; Light restores white normal keys. Each accepts RGB sliders or a hex code. Tap any key in its preview for a per-key override, or reset individual overrides to the palette.

Choose image imports a picture through Android’s document picker, decodes it off the typing thread, bounds its longest edge to 1600 pixels, and stores a private PNG. A single image spans the rounded keycaps; it is not repeated per key. Key labels choose contrasting text, while action keys retain the selected accent and individual overrides remain available. No image upload or external service is involved. The generic imported-image test uses a synthetic gradient fixture. The Great Wave preset and its render use the actual image supplied by the user.

`tools/device-test.sh themes` checks the sun/moon app toggle, recorded sound playback/silent-mode handling, orange action keys, per-key persistence, bounded image decoding and a continuous image across keycaps. The color field disables prediction while editing hexadecimal values.

Image import also derives matching background, key, and accent colors from a bounded color histogram. All three remain editable; Match colors to image restores the suggested palette. Great Wave uses a curated three-color palette: neutral paper background, pale foam keys and a muted sea-blue accent. Its colors can be customized without changing the original preset. Image labels have a subtle contrasting shadow for readability over the artwork.

Feel places Keyboard layout first, followed by Appearance & keyboard themes and the horizontal switch row. Switches are illustrated from above with their corresponding red, brown, or blue stems; selection still previews the real recordings. Appearance has a top-left Back to Feel control.

The additional recordings are bundled from the WhatPulse sound board, which credits their original open keyboard-sound projects. Cherry Brown, Cherry Blue and Holy Panda supply three press takes and a release each; BOX Jade has one press take; Razer Green supplies three press takes, converted from PCM32 to PCM16 for Android SoundPool compatibility; Topre supplies four press takes and a release. The PCM16 update passed playback checks on POCO F3, and the user confirmed that the interference disappeared. Alternate takes rotate naturally, with playback gain adjusted for the source levels. The files are preloaded off the typing thread and remain local afterward. Very short MPEG-1 recordings are decoded once to a local WAV through Android’s standard decoder, avoiding the four-frame minimum in Android 13’s MP3 extractor. Silent Red was researched but no verified reusable recording was found; the eighth option is honestly labeled Topre, rather than a filtered Red relabeled as Silent Red.

Model downloads use persisted Android background jobs, with progress bars only in the app. No notifications or notification permission prompts are used. Downloads continue across page changes and leaving the app; Android can pause background jobs and resume their partial files later. Cancel remains available on the active model control. Switch cards show type and feel; all eight are available without downloading. Model and switch selection updates the existing views and preserves scroll position. Silent / Do Not Disturb mode continues to mute switch recordings, with an explicit status in Feel.

Each profile defines its own press/return haptic composition when primitives are supported. The OnePlus continues to use optimized tick/click/heavy-click presets grouped by switch weight, avoiding its problematic short-step waveform playback. `tools/device-test.sh recordings` verifies eight distinct bundled source recordings; `feedback` checks decoding and playback for all eight.

Choose **Feel → Appearance → High contrast** for larger, bold black key legends on white keycaps, a black background, and yellow Enter and active Shift keys. The number-row setting and keyboard theme can be used together or independently.

Choose **Feel → Appearance → Terminal** for square, outlined keys and monospaced labels. Tap the selected Terminal tile again or use the palette button below the previews. Tap a color scheme to preview it on the keyboard, then choose **Apply** to keep it or **Cancel** to leave your keyboard unchanged. The picker includes [OmaLauncher’s 23 stock palettes](https://github.com/SimonSchubert/omalauncher/tree/HEAD/app/src/main/assets/themes). Lokey uses each palette’s background, bright foreground and accent. Selection is manual. For a community theme, edit Background, Keys and Accent, then save a preset to keep the terminal styling.

In **Feel → Appearance**, tap any key in the large preview to change its color. **Keyboard themes** shows Dark, Light, Terminal, High contrast, Great Wave, and Your image, followed by saved presets. A checkmark identifies the selected preset. The Terminal picker opens at the current palette and shows its name above the preview. Your image opens the document picker, and cancellation preserves the current theme.

Open **Your palette** to change the background, keys, accent or whole rows. Each color picker offers sixteen swatches, RGB sliders and a hex field. **Reset row colors** keeps individual key overrides. **Reset individual key colors** keeps row colors. Each reset becomes available when the corresponding colors have been customized.

`tools/device-test.sh completion` checks contractions, complete words outside the dictionary, and the reported Costa Azzurra sentence. The correction tests record accepted corrections and unchanged unfamiliar terms separately; incorrect replacements fail. They also check that valid terms, names, and acronyms remain unchanged. Voice cancellation is limited to an active speech job and cannot cancel text prediction. `tools/native-word-test.c` checks UTF-8 and word boundaries without loading a model; it can be compiled as C11 with AddressSanitizer and UndefinedBehaviorSanitizer.

## Clipboard and translation

Hold ?123 and choose Clipboard or Translate. Clipboard shows copied text directly: tap to paste, pin to keep, or delete a clip. Recent clips expire after one hour; pinned clips persist. Android copy actions populate history while Lokey can access the clipboard. Sensitive clips and private fields are excluded.

If the starting language pair is missing, **Translate** opens **Models → Translate** below **Speak** and highlights TinyTranslate. Tap **Download** to choose two or more languages. The picker shows the size of the missing packs. Confirm **Download** to translate in both directions between any of the selected languages. Once installed, tap **Languages** to add more. Return to your app and choose **Translate** again.

Translate provides a source editor above predictions. Type, use suggestions, swipe, or dictate into that box. Lokey writes the translation into the external app’s text field. Once translation finishes, press **Enter** to keep the result and continue typing in the app with the keyboard open. This does not submit the field or add a new line.

Use the **Back** gesture or button to leave the source editor and keep typing or dictating in your app. This keeps the text already inserted and cancels pending translation or dictation. From a language picker, **Back** returns to the draft first. Press **Back** again after leaving Translate to hide the keyboard.

Selected external text becomes the initial source and only that selection is replaced. Without a selection, translation starts with an empty draft at the current caret. Moving the external cursor pauses insertion until Retry, so subsequent results cannot replace unrelated text. Closing the mode keeps the current translated text.

Translate opens with your Lokey language as the source when you include it in the download. Otherwise it starts with the first language you selected and keeps your keyboard language unchanged. Auto follows your language choice in Lokey. A new draft starts with the saved target or, if that matches your source, Italian for English and English for other languages.

Tap **Swap languages** between the two names to reverse the direction for this draft. Lokey keeps your source text and translates it again. Swapping leaves your saved language choices unchanged.

Tap either language to search all 75 languages by name. Both lists show flags and mark the current language with a check. A manual source applies to this draft. Tap **Automatic** in the source picker to return to your Lokey language. Lokey remembers the target you pick. Mixed text and technical terms cannot switch the source automatically.

TinyTranslate runs locally after a short typing pause. A download arrow marks languages that need files. Choosing one as the source or target automatically downloads the missing files for both directions. Keep typing in the source box while the files download. As soon as the active direction is ready, Lokey translates your latest text. Closing Translate lets the transfer continue in the background. Tap **Cancel** to stop the transfer or **Download** to retry. Check translations before sending, especially short questions and idioms.

## Keyboard layouts

Open **Keyboard layout** below the keyboard preview or from **Feel**. Choose a keyboard family and variant, or select **Automatic** to follow the language in **Models**. Lokey suggests the device language during setup. Choosing Italian in Models gives you **Intl Accent** when the layout is automatic. A manually selected layout stays in place.

Choose **New layout** to make a copy of the current keyboard or **Start blank** to begin with the control keys. You can switch between both drafts while editing. They share a name, and **Save layout** saves and activates only the visible draft. To change a saved layout in place, tap **Edit** beside its name.

On an empty row, **Fill row** turns a sequence like `qwertyuiop` into individual keys. Use **Add key** or the **+** beside a row for a single key. Tap a key to edit its text, action, secondary choices or width. Hold and drag to rearrange keys, including between rows. A layout can have up to eight rows with 1–24 keys each.

Turn on **Show language switch key** in **Feel → Keyboard layout** or **hold ?123 → Layout** to add a globe beside the spacebar. Tap it to cycle through your layout shortcuts, or hold it to open the layout picker. Use **Add layout** in the picker to pair layouts such as Russian and English. If you only have one layout, tapping the globe opens the picker.

Hold ?123 → Layout to see your layout shortcuts in a grid with country and region flags. Your current layout is hidden and recently selected layouts appear first. The grid shows a saved Automatic shortcut under the name and flags of the layout it resolves to, once per layout. With no saved shortcuts, the grid starts empty for QWERTY Intl and Intl Accent. For other layouts it starts with QWERTY Intl (dead keys). Tap a layout to switch and return to your text. Add layout shows layouts you can add to the grid. Hold a tile and choose Remove shortcut to take it off the grid. The layout remains available to add again.

On Intl Accent and AZERTY, accent menus start with your selected language and adapt as you type. Flick up on E for `é` in French or `è` in Italian.

- QWERTY offers Intl Accent, Intl dead keys, Spanish ñ, Portuguese ç, Turkish letters and casing, and Vietnamese Telex.
- On AZERTY, hold a top-row letter and slide to its digit (`A → 1` through `P → 0`). Hold the apostrophe for `‘ ’ “ ” « »` or tap it with Shift for `?`.
- QWERTZ: Latin accent alternatives remain available by hold or upward flick.
- Cyrillic: Russian and Ukrainian variants share held alternatives, including ё, є, і, ї and ґ.
- Arabic script: Arabic and Persian variants share language-specific letters and native marks. Persian includes a half-space key.
- Greek: native keys with held tonos and dialytika alternatives.
- Hindi: InScript, Roman transliteration, and Bolnagri. InScript exposes ृ on a quick upward flick of र; held forms include ऋ. Roman transliteration converts words using an offline lexicon and a deterministic composer, with spaces preserved between accepted words.
- Korean: Dubeolsik keys compose Hangul syllables, compound vowels and final consonants as you type.
- Japanese: Romaji becomes hiragana, with kana/kanji suggestions; Shift starts katakana. Backspace edits the composing text.
- Chinese & Cantonese includes Pinyin, Wubi 86, Wubi 98, Jyutping, Cangjie 5 and Sucheng. In Pinyin, Enter commits the letters you typed. You can also tap the raw text in the candidate bar. Space accepts the selected Chinese candidate without adding a word space.
- Wubi automatically commits a four-key code with one match. When a code has multiple matches, tap a candidate, press Space to accept the first, or start the next code to accept the first and continue typing. Start a composition with `z` for temporary Pinyin lookup, such as `znihao` → 你好.
- Jyutping accepts optional tones, so `neihou` and `nei5hou2` both produce 你好. Apostrophes disambiguate syllable boundaries. Cangjie 5 and Sucheng show radical hints on the keys.
- Thai: Kedmanee, including its fourth native row and shifted characters.

Hold digits for US symbols and, where applicable, native digits. Shift is consumed after one character; a second tap locks it. Conversion candidate pages advance using the prediction arrow; Space or Enter accepts the first candidate on the visible page. All exact shape-code candidates remain reachable, including rare Sucheng characters. All conversion dictionaries ship with the app, independently of downloaded language models; source hashes and licenses are bundled. `tools/fetch-input-sources.py` fetches the pinned sources listed in `app/src/main/assets/input-method-sources.json`; `tools/prepare-input-methods.py` rebuilds the Cantonese/shape/Hindi tables. Vietnamese Telex supports structural accents, tones, đ, and repeated-modifier escape sequences. Bengali, Hebrew and Urdu layouts are excluded as requested.

Latin languages retain automatic detection, prediction and guarded autocorrection. Other scripts use Qwen text completion when installed, with script and layout hints; native syllable/conversion input does not depend on neural prediction. This does not imply equal prediction quality in every language. Glide input is currently available for Latin layouts without a composing input method.

`tools/device-test.sh layouts` checks all keymaps, consumed Shift, automatic locale choices, script routing, composing engines, and Chinese/Japanese candidates. `layoutpicker` checks app selection and both appearances; `layoutui` exercises the actual IME in Lokey’s own editor. `speech` benchmarks the installed speech backends against local audio fixtures. Screenshots and machine-readable OnePlus results are under `artifacts/`.

On the attached OnePlus, Android currently rejects system-wide injected touch events. The interaction check dispatches guarded events directly to Lokey’s own View; live typing and layout selection use accessibility actions against Lokey’s editor and IME. The results identify the direct event delivery path.
