# Lokey supported languages

Lokey offers **75 languages** in setup, typing, prediction, translation and dictation. Each has a keyboard mapping, a TinyTranslate pack set and at least one speech model. Language availability is separate from interface localization, prediction accuracy and dictionary coverage.

## Cohere and TinyASR

* **14 shared languages** — Arabic, Chinese, Dutch, English, French, German, Greek, Italian, Japanese, Korean, Polish, Portuguese, Spanish, Vietnamese.
* **36 additions to Lokey** — Afrikaans, Albanian, Amharic, Armenian, Assamese, Azerbaijani, Bashkir, Belarusian, Bengali, Bosnian, Burmese, Georgian, Gujarati, Hebrew, Icelandic, Kannada, Kazakh, Khmer, Kurdish, Kyrgyz, Lao, Malayalam, Marathi, Mongolian, Norwegian, Odia, Punjabi, Serbian, Sinhala, Tajik, Tamil, Tatar, Telugu, Turkmen, Urdu, Uzbek.
* **No new language is shared with Cohere.** The previous 39 already included every Cohere language. All 36 additions rely on TinyASR for dictation. Filipino still requires Qwen3 ASR and Maltese requires Parakeet v3.

[TinyASR](https://huggingface.co/TelegramMessenger/TinyASR) counts 75 languages and script variants. The [pinned recognizer packs](https://huggingface.co/TelegramMessenger/TinyASR/tree/0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239/models) expose **73 distinct language codes**. Shared packs can contain English more than once. Lokey counts each base code once. Of those 73 codes, 37 also appear in the union of [Parakeet v3](https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3) and [Qwen3 ASR](https://huggingface.co/Qwen/Qwen3-ASR-0.6B). [Cohere Transcribe 2 Nano](https://huggingface.co/CohereLabs/cohere-transcribe-2.0-nano) covers Mandarin, with Cantonese counted separately in Lokey.

## Prediction

[Gemma 3 270M Base Q8_0](https://huggingface.co/Ninnix96/Lokey-Gemma-3-270M-GGUF) and [Qwen3.5 0.8B Base GSQ-RCO Q4_K_M](https://huggingface.co/Ninnix96/Lokey-Qwen3.5-0.8B-Base-GGUF) are prediction models. Both are selectable for all 75 languages. Qwen3 ASR is a separate speech model.

Automatic favors Gemma on CPU. On Hexagon it favors Qwen except for Amharic, Hindi and Lao, where it favors Gemma. See the [prediction comparison](BASE-PREDICTION.md), [Asian-language replay](ASIAN-PREDICTION.md) and [catalog replay](CATALOG-PREDICTION.md). Some prompts yield no suggestions. Bundled word dictionaries cover [21 languages](MODELS.md).

## Speech models by language

The last three columns show the suggested download for each device profile. Automatic uses the best available compatible model. TinyASR requires the language to be enabled as well as downloaded. See [measurements and thresholds](AUTOMATIC-DICTATION.md).

| Language | Code | Keyboard | Supported dictation models | Limited CPU | CPU | Hexagon |
| --- | --- | --- | --- | --- | --- | --- |
| Afrikaans | af | QWERTY Intl | TinyASR | TinyASR | TinyASR | TinyASR |
| Albanian | sq | QWERTY Accent | TinyASR | TinyASR | TinyASR | TinyASR |
| Amharic | am | Ethiopic | TinyASR | TinyASR | TinyASR | TinyASR |
| Arabic | ar | Arabic script | Cohere, Qwen ASR, TinyASR | TinyASR | Cohere | Cohere |
| Armenian | hy | Armenian | TinyASR | TinyASR | TinyASR | TinyASR |
| Assamese | as | Bengali / Assamese | TinyASR | TinyASR | TinyASR | TinyASR |
| Azerbaijani | az | QWERTY Accent | TinyASR | TinyASR | TinyASR | TinyASR |
| Bashkir | ba | Cyrillic | TinyASR | TinyASR | TinyASR | TinyASR |
| Belarusian | be | Cyrillic | TinyASR | TinyASR | TinyASR | TinyASR |
| Bengali | bn | Bengali / Assamese | TinyASR | TinyASR | TinyASR | TinyASR |
| Bosnian | bs | QWERTZ | TinyASR | TinyASR | TinyASR | TinyASR |
| Bulgarian | bg | Cyrillic | Parakeet, TinyASR | Parakeet | Parakeet | Parakeet |
| Burmese | my | Burmese / Shan | TinyASR | TinyASR | TinyASR | TinyASR |
| Cantonese | yue | Jyutping / Cangjie / Sucheng | Qwen ASR, TinyASR | Qwen ASR | Qwen ASR | Qwen ASR |
| Chinese | zh | Chinese Pinyin | Cohere, Qwen ASR, TinyASR | Qwen ASR | Qwen ASR | Qwen ASR |
| Croatian | hr | QWERTZ | Parakeet, TinyASR | TinyASR | Parakeet | Parakeet |
| Czech | cs | QWERTZ | Parakeet, Qwen ASR, TinyASR | Parakeet | Parakeet | Parakeet |
| Danish | da | QWERTY Accent | Parakeet, Qwen ASR, TinyASR | Parakeet | Parakeet | Parakeet |
| Dutch | nl | QWERTY Accent | Cohere, Parakeet, Qwen ASR, TinyASR | Cohere | Cohere | Cohere |
| English | en | QWERTY Intl | Cohere, Parakeet, Qwen ASR, TinyASR | TinyASR | Cohere | Cohere |
| Estonian | et | QWERTY Accent | Parakeet, TinyASR | TinyASR | TinyASR | TinyASR |
| Filipino | fil | QWERTY Accent | Qwen ASR | Qwen ASR | Qwen ASR | Qwen ASR |
| Finnish | fi | QWERTY Accent | Parakeet, Qwen ASR, TinyASR | TinyASR | TinyASR | Parakeet |
| French | fr | AZERTY | Cohere, Parakeet, Qwen ASR, TinyASR | TinyASR | Cohere | Parakeet |
| Georgian | ka | Georgian | TinyASR | TinyASR | TinyASR | TinyASR |
| German | de | QWERTZ | Cohere, Parakeet, Qwen ASR, TinyASR | TinyASR | Cohere | Cohere |
| Greek | el | Greek | Cohere, Parakeet, Qwen ASR, TinyASR | TinyASR | TinyASR | Cohere |
| Gujarati | gu | Gujarati | TinyASR | TinyASR | TinyASR | TinyASR |
| Hebrew | he | Hebrew script | TinyASR | TinyASR | TinyASR | TinyASR |
| Hindi | hi | Devanagari InScript | Qwen ASR, TinyASR | TinyASR | TinyASR | TinyASR |
| Hungarian | hu | QWERTZ | Parakeet, Qwen ASR, TinyASR | TinyASR | TinyASR | Parakeet |
| Icelandic | is | QWERTY Accent | TinyASR | TinyASR | TinyASR | TinyASR |
| Indonesian | id | QWERTY Intl | Qwen ASR, TinyASR | TinyASR | TinyASR | Qwen ASR |
| Italian | it | QWERTY Accent | Cohere, Parakeet, Qwen ASR, TinyASR | Parakeet | Parakeet | Parakeet |
| Japanese | ja | Japanese Romaji | Cohere, Qwen ASR, TinyASR | Cohere | Cohere | Cohere |
| Kannada | kn | Kannada | TinyASR | TinyASR | TinyASR | TinyASR |
| Kazakh | kk | Cyrillic | TinyASR | TinyASR | TinyASR | TinyASR |
| Khmer | km | Khmer | TinyASR | TinyASR | TinyASR | TinyASR |
| Korean | ko | Korean Hangul | Cohere, Qwen ASR, TinyASR | TinyASR | TinyASR | Cohere |
| Kurdish | ku | QWERTY Accent | TinyASR | TinyASR | TinyASR | TinyASR |
| Kyrgyz | ky | Cyrillic | TinyASR | TinyASR | TinyASR | TinyASR |
| Lao | lo | Lao | TinyASR | TinyASR | TinyASR | TinyASR |
| Latvian | lv | QWERTY Accent | Parakeet, TinyASR | TinyASR | TinyASR | TinyASR |
| Lithuanian | lt | QWERTY Accent | Parakeet, TinyASR | TinyASR | TinyASR | TinyASR |
| Macedonian | mk | Cyrillic | Qwen ASR, TinyASR | TinyASR | TinyASR | TinyASR |
| Malay | ms | QWERTY Intl | Qwen ASR, TinyASR | Qwen ASR | Qwen ASR | Qwen ASR |
| Malayalam | ml | Malayalam | TinyASR | TinyASR | TinyASR | TinyASR |
| Maltese | mt | QWERTY Accent | Parakeet | Parakeet | Parakeet | Parakeet |
| Marathi | mr | Devanagari InScript | TinyASR | TinyASR | TinyASR | TinyASR |
| Mongolian | mn | Cyrillic | TinyASR | TinyASR | TinyASR | TinyASR |
| Norwegian | no | QWERTY Accent | TinyASR | TinyASR | TinyASR | TinyASR |
| Odia | or | Odia | TinyASR | TinyASR | TinyASR | TinyASR |
| Persian | fa | Arabic script | Qwen ASR, TinyASR | TinyASR | TinyASR | TinyASR |
| Polish | pl | QWERTY Accent | Cohere, Parakeet, Qwen ASR, TinyASR | TinyASR | TinyASR | Cohere |
| Portuguese | pt | Portuguese QWERTY | Cohere, Parakeet, Qwen ASR, TinyASR | TinyASR | Parakeet | Parakeet |
| Punjabi | pa | Gurmukhi | TinyASR | TinyASR | TinyASR | TinyASR |
| Romanian | ro | QWERTY Accent | Parakeet, Qwen ASR, TinyASR | TinyASR | TinyASR | TinyASR |
| Russian | ru | Cyrillic | Parakeet, Qwen ASR, TinyASR | TinyASR | TinyASR | Parakeet |
| Serbian | sr | Cyrillic | TinyASR | TinyASR | TinyASR | TinyASR |
| Sinhala | si | Sinhala | TinyASR | TinyASR | TinyASR | TinyASR |
| Slovak | sk | QWERTZ | Parakeet, TinyASR | TinyASR | TinyASR | Parakeet |
| Slovenian | sl | QWERTZ | Parakeet, TinyASR | Parakeet | Parakeet | Parakeet |
| Spanish | es | Spanish QWERTY | Cohere, Parakeet, Qwen ASR, TinyASR | TinyASR | Cohere | Cohere |
| Swedish | sv | QWERTY Accent | Parakeet, Qwen ASR, TinyASR | Parakeet | Parakeet | Parakeet |
| Tajik | tg | Cyrillic | TinyASR | TinyASR | TinyASR | TinyASR |
| Tamil | ta | Tamil | TinyASR | TinyASR | TinyASR | TinyASR |
| Tatar | tt | Cyrillic | TinyASR | TinyASR | TinyASR | TinyASR |
| Telugu | te | Telugu | TinyASR | TinyASR | TinyASR | TinyASR |
| Thai | th | Thai Kedmanee | Qwen ASR, TinyASR | TinyASR | TinyASR | TinyASR |
| Turkish | tr | Turkish QWERTY | Qwen ASR, TinyASR | TinyASR | TinyASR | TinyASR |
| Turkmen | tk | QWERTY Accent | TinyASR | TinyASR | TinyASR | TinyASR |
| Ukrainian | uk | Cyrillic | Parakeet, TinyASR | TinyASR | TinyASR | Parakeet |
| Urdu | ur | Arabic script | TinyASR | TinyASR | TinyASR | TinyASR |
| Uzbek | uz | QWERTY Accent | TinyASR | TinyASR | TinyASR | TinyASR |
| Vietnamese | vi | Vietnamese Telex | Cohere, Qwen ASR, TinyASR | TinyASR | TinyASR | Cohere |

## Keyboard coverage and familiarity

All 75 languages have an input method and pass the main-character audit. This checks character access and conversion. Prediction and transcription quality vary. The picker groups 42 variants into 28 families.

- Hindi has InScript, Roman transliteration, and Bolnagri. InScript keeps its familiar primary rows; flick र upward for ृ and hold for ऋ. The omitted vowel forms are available on related keys. Roman input uses a bundled, ranked [Dakshina](https://github.com/google-research-datasets/dakshina) lexicon with deterministic Devanagari composition for other words. Space accepts a word and inserts a space.
- Thai includes ๎ on the held ื key, alongside existing shifted marks.
- Ukrainian includes the modifier apostrophe ʼ on held ь.
- Cantonese has [Jyutping](https://github.com/rime/rime-cantonese), [Cangjie 5](https://github.com/rime/rime-cangjie), and Sucheng (first/last Cangjie code). Jyutping accepts optional tones 1–6: `neihou` or `nei5hou2` → 你好. Conversion runs locally without an LLM. Space accepts; the prediction arrow pages through candidates. The shape layouts show radical hints and can also be used for Chinese.

Nordic letters use held/flicked alternatives, several Central European languages share a general QWERTZ, and Cyrillic layouts share Russian primary positions with additional letters on long press. Assamese shares the Bengali layout and Marathi uses InScript. Japanese uses Romaji and Korean uses Dubeolsik. Regional variants may require other layouts.

Chinese defaults to Simplified Pinyin. Wubi 86 and Wubi 98 are available in the Chinese & Cantonese layout picker. The [full mapping and accent audit](LANGUAGE-LAYOUTS.md) documents the language defaults and retained common characters.

## QWERTY accents

QWERTY Intl appears first and uses dead keys. QWERTY Accent shares 77 useful characters across the supported languages, with the active language’s characters prioritized. Icelandic adds ð and þ to the shared menu.

The visible layout families stay grouped. Changing model or keyboard preferences remains possible after setup.

## Interface language

The app bundles translations for the original 39 interface languages, plus a Traditional Chinese variant. Android chooses the interface language from the system setting, or its per-app override on Android 13 and later. Unsupported locales use English. This does not change the chosen keyboard or model language.

Interface text, accessibility labels and keyboard hints use Android resources. Clipboard contents, custom names and text you enter are preserved. The English privacy policy is available offline from Models and setup. Native-speaker review of the interface translations remains pending.
