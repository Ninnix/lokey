# Prediction across the language catalog

On January 2, 2027 the OnePlus 15 (CPH2747) ran the shipping [Gemma and
Qwen Base files](MODELS.md) against the same three prompts per language
on CPU and Hexagon. [Raw measurements](benchmarks/catalog-prediction.csv)

| Predictor | Backend | Nonempty results | Intended word in top three | Median time |
| --- | --- | ---: | ---: | ---: |
| Gemma | CPU | 225 / 225 | 84 / 204 | 280 ms |
| Qwen | CPU | 206 / 225 | 87 / 204 | 495 ms |
| Gemma | HTP0 | 225 / 225 | 85 / 204 | 268 ms |
| Qwen | HTP0 | 215 / 225 | 95 / 204 | 294 ms |

Gemma returned at least one candidate for every prompt. On Hexagon, Qwen
had ten more exact hits but left ten prompts empty. It returned nothing
for Amharic and answered only one of three Lao queries. Both languages
showed the same pattern with Qwen on CPU. Automatic favors Gemma for
those languages on either backend. It also favors Gemma for Hindi based
on the [larger Hindi sample](ASIAN-PREDICTION.md). For the rest, the
default remains Gemma on CPU and Qwen on Hexagon. Both can be selected
manually. See [the language and dictation table](LANGUAGES.md).

## Method and limitations

Run the `catalogprediction` instrumentation mode with both predictors
installed. It warms each model, clears its text state before each query
and times one native completion call including prompt processing. HTP0
is the detected Hexagon backend. Times cover the whole search, excluding
model load, UI debounce and candidate display. The phone was not held at
a fixed temperature. These measurements do not predict low-end latency.

The test reads the bundled speed-test passage for each language. After
skipping two words, it takes the first, third and fifth remaining words of
length 4–20 and supplies the first two characters of each. It compares
the intended word with the first three suggestions containing letters.
The CSV records rank 1–3 for an exact case-insensitive match and 0 for
a miss. For Burmese, Cantonese, Chinese, Japanese, Khmer, Lao and Thai,
the test requests continuations after 8, 16 and 24 characters and records
rank −1. Those probes count towards availability and time only.

The passages cover one literary theme. Three queries per language can
reveal a missing result but cannot measure conversational quality reliably.
The [larger prediction comparison](BASE-PREDICTION.md) and
[Asian-language replay](ASIAN-PREDICTION.md) provide additional evidence.

## Per-language results

Each cell gives the number of nonempty results out of three, followed by
the number of exact top-three hits. A dash means no target was scored.

| Language | Gemma CPU | Qwen CPU | Gemma Hexagon | Qwen Hexagon |
| --- | --- | --- | --- | --- |
| Afrikaans | 3 · 1 | 3 · 2 | 3 · 1 | 3 · 2 |
| Albanian | 3 · 1 | 3 · 2 | 3 · 1 | 3 · 2 |
| Amharic | 3 · 2 | 0 · 0 | 3 · 2 | 0 · 0 |
| Arabic | 3 · 3 | 3 · 3 | 3 · 3 | 3 · 3 |
| Armenian | 3 · 1 | 2 · 0 | 3 · 1 | 2 · 0 |
| Assamese | 3 · 0 | 3 · 0 | 3 · 0 | 3 · 0 |
| Azerbaijani | 3 · 1 | 3 · 1 | 3 · 1 | 3 · 1 |
| Bashkir | 3 · 0 | 3 · 0 | 3 · 0 | 3 · 0 |
| Belarusian | 3 · 2 | 2 · 1 | 3 · 2 | 3 · 2 |
| Bengali | 3 · 1 | 3 · 1 | 3 · 2 | 3 · 2 |
| Bosnian | 3 · 1 | 3 · 2 | 3 · 1 | 3 · 2 |
| Bulgarian | 3 · 1 | 3 · 1 | 3 · 1 | 3 · 1 |
| Burmese | 3 · — | 2 · — | 3 · — | 3 · — |
| Cantonese | 3 · — | 2 · — | 3 · — | 2 · — |
| Chinese | 3 · — | 3 · — | 3 · — | 3 · — |
| Croatian | 3 · 2 | 3 · 2 | 3 · 2 | 3 · 2 |
| Czech | 3 · 1 | 3 · 3 | 3 · 1 | 3 · 3 |
| Danish | 3 · 2 | 3 · 2 | 3 · 2 | 3 · 2 |
| Dutch | 3 · 1 | 3 · 1 | 3 · 1 | 3 · 2 |
| English | 3 · 2 | 3 · 3 | 3 · 2 | 3 · 3 |
| Estonian | 3 · 1 | 3 · 1 | 3 · 1 | 3 · 1 |
| Filipino | 3 · 2 | 3 · 2 | 3 · 1 | 3 · 2 |
| Finnish | 3 · 2 | 2 · 2 | 3 · 2 | 2 · 2 |
| French | 3 · 2 | 3 · 1 | 3 · 2 | 3 · 1 |
| Georgian | 3 · 1 | 2 · 1 | 3 · 1 | 2 · 1 |
| German | 3 · 2 | 3 · 2 | 3 · 2 | 3 · 2 |
| Greek | 3 · 2 | 3 · 2 | 3 · 2 | 3 · 2 |
| Gujarati | 3 · 1 | 2 · 0 | 3 · 1 | 3 · 0 |
| Hebrew | 3 · 1 | 3 · 1 | 3 · 1 | 3 · 1 |
| Hindi | 3 · 2 | 2 · 2 | 3 · 2 | 3 · 2 |
| Hungarian | 3 · 1 | 3 · 2 | 3 · 1 | 3 · 2 |
| Icelandic | 3 · 1 | 3 · 1 | 3 · 1 | 3 · 1 |
| Indonesian | 3 · 2 | 3 · 1 | 3 · 2 | 3 · 1 |
| Italian | 3 · 1 | 3 · 2 | 3 · 1 | 3 · 2 |
| Japanese | 3 · — | 3 · — | 3 · — | 3 · — |
| Kannada | 3 · 2 | 3 · 1 | 3 · 2 | 3 · 2 |
| Kazakh | 3 · 0 | 3 · 1 | 3 · 0 | 3 · 1 |
| Khmer | 3 · — | 3 · — | 3 · — | 3 · — |
| Korean | 3 · 1 | 3 · 0 | 3 · 1 | 3 · 0 |
| Kurdish | 3 · 1 | 3 · 1 | 3 · 1 | 3 · 1 |
| Kyrgyz | 3 · 0 | 3 · 1 | 3 · 0 | 3 · 1 |
| Lao | 3 · — | 1 · — | 3 · — | 1 · — |
| Latvian | 3 · 1 | 2 · 1 | 3 · 1 | 3 · 1 |
| Lithuanian | 3 · 0 | 3 · 1 | 3 · 0 | 3 · 1 |
| Macedonian | 3 · 1 | 3 · 1 | 3 · 1 | 3 · 2 |
| Malay | 3 · 1 | 3 · 1 | 3 · 1 | 3 · 1 |
| Malayalam | 3 · 0 | 1 · 0 | 3 · 0 | 3 · 0 |
| Maltese | 3 · 0 | 3 · 0 | 3 · 0 | 3 · 0 |
| Marathi | 3 · 1 | 3 · 1 | 3 · 1 | 3 · 1 |
| Mongolian | 3 · 0 | 3 · 0 | 3 · 0 | 3 · 1 |
| Norwegian | 3 · 3 | 3 · 2 | 3 · 3 | 3 · 2 |
| Odia | 3 · 0 | 3 · 0 | 3 · 0 | 3 · 0 |
| Persian | 3 · 3 | 3 · 3 | 3 · 3 | 3 · 3 |
| Polish | 3 · 1 | 3 · 2 | 3 · 1 | 3 · 2 |
| Portuguese | 3 · 3 | 3 · 3 | 3 · 3 | 3 · 3 |
| Punjabi | 3 · 2 | 2 · 1 | 3 · 2 | 3 · 2 |
| Romanian | 3 · 2 | 3 · 3 | 3 · 2 | 3 · 3 |
| Russian | 3 · 3 | 3 · 3 | 3 · 3 | 3 · 3 |
| Serbian | 3 · 1 | 3 · 2 | 3 · 1 | 3 · 2 |
| Sinhala | 3 · 0 | 2 · 0 | 3 · 0 | 2 · 0 |
| Slovak | 3 · 1 | 3 · 1 | 3 · 1 | 3 · 1 |
| Slovenian | 3 · 1 | 3 · 1 | 3 · 1 | 3 · 1 |
| Spanish | 3 · 3 | 3 · 2 | 3 · 3 | 3 · 2 |
| Swedish | 3 · 1 | 3 · 2 | 3 · 2 | 3 · 2 |
| Tajik | 3 · 0 | 3 · 1 | 3 · 0 | 3 · 1 |
| Tamil | 3 · 1 | 3 · 0 | 3 · 1 | 3 · 0 |
| Tatar | 3 · 0 | 3 · 0 | 3 · 0 | 3 · 0 |
| Telugu | 3 · 0 | 2 · 1 | 3 · 0 | 3 · 1 |
| Thai | 3 · — | 3 · — | 3 · — | 3 · — |
| Turkish | 3 · 2 | 3 · 2 | 3 · 2 | 3 · 2 |
| Turkmen | 3 · 0 | 3 · 0 | 3 · 0 | 3 · 0 |
| Ukrainian | 3 · 2 | 3 · 1 | 3 · 2 | 3 · 2 |
| Urdu | 3 · 1 | 3 · 1 | 3 · 1 | 3 · 1 |
| Uzbek | 3 · 0 | 3 · 0 | 3 · 0 | 3 · 0 |
| Vietnamese | 3 · 3 | 3 · 3 | 3 · 3 | 3 · 3 |
