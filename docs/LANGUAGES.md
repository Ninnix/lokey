# Lokey supported languages

Lokey supports the **39 languages listed by Parakeet v3 or Qwen3 ASR**. Broader text-model coverage does not add languages to the app’s keyboard or translation pickers.

Parakeet lists 25 languages and Qwen ASR lists 30; their union is 39. Sources: [Parakeet v3](https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3), [Qwen3 ASR](https://huggingface.co/Qwen/Qwen3-ASR-0.6B).

Cohere Transcribe 2 Nano also supports Arabic, Chinese, Dutch, English, French, German, Greek, Italian, Japanese, Korean, Polish, Portuguese, Spanish and Vietnamese. [Cohere model card](https://huggingface.co/CohereLabs/cohere-transcribe-2.0-nano)

Model flags follow approximate total speaker counts, including second-language speakers. [Ethnologue 2025 ranking](https://www.jetpunk.com/user-quizzes/2026529/top-200-languages-ethnologue-2025) · [European language estimates](https://www.ttn.ch/Languages)

Lokey makes [Gemma 3 270M Base Q8_0](https://huggingface.co/Ninnix96/Lokey-Gemma-3-270M-GGUF) and [Qwen3.5 0.8B Base GSQ-RCO Q4_K_M](https://huggingface.co/Ninnix96/Lokey-Qwen3.5-0.8B-Base-GGUF) available for all 39 languages. The flags show where you can select a model. Prediction quality varies by language. See the [prediction comparison](BASE-PREDICTION.md) and [Asian-language tests](ASIAN-PREDICTION.md) for the measured subsets.

Automatic prefers Gemma on CPU and Qwen with supported Hexagon acceleration. Automatic uses the setup language or the device language, and dictation follows a manually selected language-specific layout.

| CPU dictation | Hexagon dictation | Languages |
| --- | --- | --- |
| Cohere | Cohere | Arabic, Dutch, English, German, Greek, Japanese, Korean, Polish, Spanish, Vietnamese |
| Cohere | Parakeet | French |
| Parakeet | Parakeet | Bulgarian, Croatian, Czech, Danish, Estonian, Finnish, Hungarian, Italian, Latvian, Lithuanian, Maltese, Portuguese, Romanian, Russian, Slovak, Slovenian, Swedish, Ukrainian |
| Qwen ASR | Qwen ASR | Cantonese, Chinese, Filipino, Hindi, Indonesian, Macedonian, Malay, Persian, Thai, Turkish |

Automatic uses the highest-ranked installed model for the recording language. [Dictation rankings](AUTOMATIC-DICTATION.md)

## Complete supported list

| Language | Keyboard | Character coverage | Parakeet | Qwen ASR |
| --- | --- | --- | --- | --- |
| Arabic | Arabic script | available | — | Yes |
| Bulgarian | Cyrillic | available | Yes | — |
| Cantonese | Jyutping / Cangjie / Sucheng | available | — | Yes |
| Chinese | Pinyin / Wubi 86 / Wubi 98 | available | — | Yes |
| Croatian | QWERTZ | available | Yes | — |
| Czech | QWERTZ | available | Yes | Yes |
| Danish | QWERTY Accent | available | Yes | Yes |
| Dutch | QWERTY Accent | available | Yes | Yes |
| English | QWERTY Intl | available | Yes | Yes |
| Estonian | QWERTY Accent | available | Yes | — |
| Filipino | QWERTY Accent | available | — | Yes |
| Finnish | QWERTY Accent | available | Yes | Yes |
| French | AZERTY | available | Yes | Yes |
| German | QWERTZ | available | Yes | Yes |
| Greek | Greek | available | Yes | Yes |
| Hindi | InScript / Roman / Bolnagri | available | — | Yes |
| Hungarian | QWERTZ | available | Yes | Yes |
| Indonesian | QWERTY Intl | available | — | Yes |
| Italian | QWERTY Accent | available | Yes | Yes |
| Japanese | Japanese Romaji | available | — | Yes |
| Korean | Korean Hangul | available | — | Yes |
| Latvian | QWERTY Accent | available | Yes | — |
| Lithuanian | QWERTY Accent | available | Yes | — |
| Macedonian | Cyrillic | available | — | Yes |
| Malay | QWERTY Intl | available | — | Yes |
| Maltese | QWERTY Accent | available | Yes | — |
| Persian | Arabic script | available | — | Yes |
| Polish | QWERTY Accent | available | Yes | Yes |
| Portuguese | Portuguese QWERTY | available | Yes | Yes |
| Romanian | QWERTY Accent | available | Yes | Yes |
| Russian | Cyrillic | available | Yes | Yes |
| Slovak | QWERTZ | available | Yes | — |
| Slovenian | QWERTZ | available | Yes | — |
| Spanish | Spanish QWERTY | available | Yes | Yes |
| Swedish | QWERTY Accent | available | Yes | Yes |
| Thai | Thai Kedmanee | available | — | Yes |
| Turkish | Turkish QWERTY | available | — | Yes |
| Ukrainian | Ukrainian Cyrillic | available | Yes | — |
| Vietnamese | Vietnamese Telex | available | — | Yes |

## Keyboard coverage and familiarity

All 39 mappings now have an implemented input method and pass the main-character audit. This checks character access and conversion, not equal prediction or transcription quality. The picker groups 23 variants into eleven families.

- Hindi has InScript, Roman transliteration, and Bolnagri. InScript keeps its familiar primary rows; flick र upward for ृ and hold for ऋ. The omitted vowel forms are available on related keys. Roman input uses a bundled, ranked [Dakshina](https://github.com/google-research-datasets/dakshina) lexicon with deterministic Devanagari composition for other words. Space accepts a word and inserts a space.
- Thai includes ๎ on the held ื key, alongside existing shifted marks.
- Ukrainian includes the modifier apostrophe ʼ on held ь.
- Cantonese has [Jyutping](https://github.com/rime/rime-cantonese), [Cangjie 5](https://github.com/rime/rime-cangjie), and Sucheng (first/last Cangjie code). Jyutping accepts optional tones 1–6: `neihou` or `nei5hou2` → 你好. Conversion runs locally without an LLM. Space accepts; the prediction arrow pages through candidates. The shape layouts show radical hints and can also be used for Chinese.

Some users will still need to adapt: Nordic letters use held/flicked alternatives, several Central European languages share a general QWERTZ, Bulgarian/Macedonian share Russian primary positions, Japanese uses Romaji rather than kana flick, and Korean uses Dubeolsik rather than a phone keypad. Adding the Hindi and Cantonese variants addresses those input-method preferences without claiming every regional layout is present.

Chinese defaults to Simplified Pinyin. Wubi 86 and Wubi 98 are available in the Chinese & Cantonese layout picker. The [full mapping and accent audit](LANGUAGE-LAYOUTS.md) documents the language defaults and retained common characters.

## QWERTY accents

QWERTY Intl appears first and uses dead keys. QWERTY Accent shares 75 useful characters across the supported languages, with the active language’s characters prioritized. Eleven old common-menu characters are outside the audited main alphabets: ō ŷ ŵ ẁ ẃ ẅ ð ĝ ĥ ĵ þ.

The visible layout families stay grouped. Changing model or keyboard preferences remains possible after setup.

## Interface language

The app bundles translations for all 39 languages above, plus a Traditional Chinese variant. Android chooses the interface language from the system setting, or its per-app override on Android 13 and later. Unsupported locales use English. This does not change the chosen keyboard or model language.

Interface text, accessibility labels and keyboard hints use Android resources. Clipboard contents, custom names and text you enter are preserved. The English privacy policy is available offline from Models and setup. Native-speaker review of the interface translations remains pending.
