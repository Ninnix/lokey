<p align="center">
  <img src="app/src/main/res/drawable-nodpi/lokey_logo.png" alt="Lokey" width="220">
</p>

<p align="center">
  <a href="https://play.google.com/store/apps/details?id=org.lokey.app">
    <img src="docs/google-play-badge.png" alt="Get it on Google Play" width="240">
  </a>
</p>

**Lokey** is an Android keyboard with local word prediction, dictation and
translation. The models run on your phone. Writing a message does not require
an account, a subscription or a connection to an inference service.

The keyboard is native Kotlin and Android Canvas, with a C11 bridge to the
inference runtimes. It supports **75 languages**, 28 keyboard families,
and a few small models chosen for work that belongs on a phone.

## Screenshots

| Word suggestions | Translation | Appearance |
| --- | --- | --- |
| <img src="docs/screenshots/local-word-suggestions.png" alt="Lokey keyboard suggesting words while typing" width="240"> | <img src="docs/screenshots/translate-as-you-type.png" alt="Lokey translating English text into Spanish" width="240"> | <img src="docs/screenshots/appearance.png" alt="Lokey keyboard themes and appearance settings" width="240"> |

## What you can do

* Get up to three complete-word suggestions, ranked from model probabilities.
* [Multi-word suggestions](docs/KEYBOARD.md#multi-word-suggestions) can
  offer a phrase after four words, or after one word when the model has
  screen context. This starts off in both builds.
* In GitHub Full, optionally use visible messages in selected apps to guide
  suggestions, adaptive letter sizes and corrections, or show an incoming
  translation above the keyboard. [Screen context](docs/SCREEN-CONTEXT.md) is off by default.
* Hold Enter to dictate; slide up to keep recording or left to cancel.
  Or enable One-tap speech in Feel for a floating microphone with stop and
  pause/resume controls. Grant overlay permission to drag it outside the
  keyboard, or keep it beside predictions without that permission.
* Hold **?123** and choose **Translate**. If your language pair needs a
  download, Lokey highlights TinyTranslate under **Models → Translate**.
  Tap either language in the translation bar to change it. Press Enter to
  keep the result and continue typing in the app.
* Hold Shift for Caps Lock. Tap Shift once to turn it off.
* Use native script layouts, accent menus and bundled input converters.
* Change key colors, save designs, create layouts, and choose recorded switch
  sounds and haptic feedback.
* Keep copied text in a local clipboard, with pinning and deletion controls.

Swipe typing, adaptive letters, autocorrection, one-tap speech and personal
learning are optional and start off. Learn from typing in Feel improves the
bundled offline suggestions as well as installed models, with encrypted local
word counts and confirmed corrections. Turning it off erases the profile.
Keyboard height starts at 100%. Settings you have already chosen are preserved.
Recorded switch sounds start on; you can turn them off in Feel.

Hold **?123** to open the Tools grid beside the key. Tap **Space** while
holding it to search installed apps. Turn on **Feel → Tools → App shortcuts**
to move Tools into the suggestion row and [launch apps with letter keys](docs/KEYBOARD.md#apps-and-super-shortcuts).

## Start here

Lokey requires **Android 9 or later and an ARM64 device**. Install it from
[Google Play](https://play.google.com/store/apps/details?id=org.lokey.app) or download the signed
[APK from Releases](https://github.com/Ninnix/lokey/releases), open Lokey, and
follow setup to enable and select the keyboard. Choose your language and download the models you want. Ordinary
keyboard input works without downloading a model.

The interface follows Android's language setting. Android 13 and later also
provide a separate app-language setting. Keyboard layout and model language
remain separate choices. See [supported languages](docs/LANGUAGES.md).

## Models

| Model | Use | Approximate download |
| --- | --- | --- |
| [Gemma 3 270M Base Q8_0](https://huggingface.co/Ninnix96/Lokey-Gemma-3-270M-GGUF) | Prediction and autocorrection | 292 MB |
| [Qwen3.5 0.8B Base GSQ-RCO Q4_K_M](https://huggingface.co/Ninnix96/Lokey-Qwen3.5-0.8B-Base-GGUF) | Prediction and autocorrection | 535 MB |
| TinyTranslate | Translation in 75 languages | Varies by language, about 62 MB for two |
| TinyASR | Dictation in 73 languages | 39 MB for English, Spanish, Italian and Portuguese together |
| Parakeet v3 · 0.6B | Dictation in 25 languages | 418 MB |
| Qwen3 ASR · 0.6B | Dictation in 30 languages | 631 MB download, including its encoder |
| Cohere Transcribe 2 Nano · 456M | Dictation in 14 languages | 335 MB |

Automatic favors Gemma on CPU and usually Qwen on Hexagon. See the
[language and model comparison](docs/LANGUAGES.md) for exceptions and speech choices.
You can choose either predictor under **Models → Prediction**. Upgrading from
the older Instruct models requires a new download.

Translation requires TinyTranslate. Choose at least two languages on the first
download. You can translate both ways between the languages you choose.
Choosing a new language during a draft automatically downloads any missing
files and resumes translation. To remove languages from TinyTranslate or
TinyASR, open the model's language grid and tap **Delete**.

[MODELS.md](docs/MODELS.md) explains selection, formats, memory reuse and limits.

## Build

Use JDK 17 or later, Android SDK 37, NDK 28.2.13676358 CMake 3.31.6 and Rust with the ARM64 Android target.

```sh
./gradlew :app:assemblePlayDebug
```

The APK is written to `app/build/outputs/apk/play/debug/app-play-debug.apk`.
The [build guide](docs/BUILD.md) covers runtime checkouts and optional Hexagon
support. The [release guide](docs/RELEASING.md) covers signing and distribution.

## Privacy

Prediction, translation and speech recognition run locally. The app has no
advertising or analytics SDK. Clipboard history, settings, custom designs and
speed-test records use Android's private app storage.

Model downloads contact Hugging Face or GitHub and their delivery providers, which receive
network request information such as your IP address. Text and microphone audio
are not part of those requests. Opening an external link or sharing a result
uses the app you choose.

Read the [privacy policy](docs/PRIVACY.md) and the developer
[Data Safety disclosure](docs/DATA-SAFETY.md).

## Status and documentation

Lokey is beta software. Device checks cover the OnePlus 15 and POCO F3;
performance and model quality vary with the phone and language. Interface
translations still need full native-speaker review.

* [Keyboard use and customization](docs/KEYBOARD.md)
* [Supported languages](docs/LANGUAGES.md)
* [Language and keyboard mapping](docs/LANGUAGE-LAYOUTS.md)
* [Models and inference](docs/MODELS.md)
* [Building](docs/BUILD.md), [testing](docs/TESTING.md), and [releasing](docs/RELEASING.md)

## Credits

Thanks to [Federico](https://github.com/federicoguastella0) for improving the
Italian UI translations and autocorrect.

Thanks to [MXC48](https://github.com/MXC48) for improving the French AZERTY layout.

Thanks to [Andrea Baccega (@vekexasia)](https://github.com/vekexasia) for
proposing and implementing [Screen context](docs/SCREEN-CONTEXT.md#origin),
introducing Gemma 3 270M for prediction in his fork, and improving prediction
latency and swipe ranking.

Lokey uses [Loina core](https://github.com/Loina-AI/loina-core),
[llama.cpp](https://github.com/Loina-AI/llama.cpp),
[TinyASR](https://github.com/dkaraush/tinyasr),
[TinyTranslate](https://github.com/dkaraush/tinytranslate) and
[whisper.cpp](https://github.com/Loina-AI/whisper.cpp).
Their exact revisions are pinned in [runtimes.json](runtimes.json).

Models, dictionaries, recordings, icons and artwork have their own licenses.
Attribution and license texts are bundled in the app, under Models → Models &
inference credits and Feel → Input & design credits, and in
[the assets directory](app/src/main/assets).

## Contributing and license

See [CONTRIBUTING.md](CONTRIBUTING.md) for correctness checks, performance
comparisons and useful bug reports. Application code is released under the
[MIT license](LICENSE). Third-party runtimes, model weights and bundled assets
retain their own licenses and notices.
