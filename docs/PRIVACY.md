# Lokey privacy policy

Effective January 2, 2027

Lokey (`org.lokey.app`) is developed by Nicolo' D'Evangelista, also known as
Ninnix. This policy describes the Android app. Websites and other apps you
choose to open have their own privacy policies.

## At a glance

- Lokey processes typing, translation and dictation on your device.
- The app you type in receives the text you insert and handles it under its own policy.
- Model downloads share your IP address with Hugging Face or GitHub and their delivery providers.
- Learning and typing statistics are off by default. You can erase each separately.

## Contact

For privacy questions or requests, email nicolo.deva@gmail.com.

## Typing, prediction and translation

As your selected keyboard, Lokey receives the text you enter and the nearby
editor context that Android and the receiving app make available. Lokey uses
that context to offer suggestions, apply optional autocorrection, and insert
text where you are writing. Translation processes the source text you choose
and inserts the result into the active app.

Prediction and translation run on your device. Lokey does not upload your
messages, editor context, translation source or translation output to the
developer, a model provider or an inference service. Prediction candidates,
model checkpoints and translation working state are held in memory rather
than saved as a typing history. Private/password fields identified through
Android's editor flags disable prediction, dictation and clipboard capture.

In Models → Statistics for nerds, Record statistics is off by default. If you
turn it on, Lokey counts accepted suggestions, characters saved, applied
autocorrections and inserted dictations. It also keeps up to 64 recent
autocomplete or dictation timings per model. Private fields are excluded.
While recording is on, Lokey also keeps the fastest qualifying speed test's
words per minute, accuracy, score, longest combo and passage language.
All statistics stay on your device. Turning recording off stops new
measurements, hides the speed record and keeps existing results. Reset
statistics clears the counts, timings and speed record without changing
the recording setting.

Adaptive letter sizes use current on-device probability estimates from the
installed text model or bundled public dictionary/context tables. The offline
word-context tables contain fixed public corpus counts and never learn from
user typing.
Lokey does not learn from or store touch positions, touch trails, calibration,
letter counts or typing history for this feature. Letter positions stay fixed
while likely keys can become wider. No personalization profile is saved unless
you enable the separate Learn from typing option described below.

## Screen context in GitHub Full

The Google Play build has no screen-reading service. In GitHub Full,
Screen context starts off with no apps selected. To enable it, read and
accept the separate disclosure in Feel → Typing features, select individual
apps under Apps to read and enable Lokey screen context in Android
Accessibility. Lokey stores your consent and selected package names locally.
Turning the switch off clears these choices and stops the service. You can
also revoke access in Android Settings.

The app picker estimates categories locally from launcher details and the
types of actions apps handle. Only your filter preferences are saved in
addition to the choices above. Hiding a category does not revoke access
to apps you already selected. Banking detection can miss apps. Review
each selection before allowing access.

While the keyboard shows the Screen context indicator in a supported field,
Lokey uses Android accessibility events and visible text nodes in the selected
app to help a downloaded model suggest words, adjust letter widths and
choose between nearby spellings when those features are on. With the
separate Translate switch on, TinyTranslate can show a translation of the
last eligible line above the keyboard. It uses downloaded packs and does
not insert the translation or copy it to the clipboard. Visible text
may include private messages,
names or confidential text, even in secret chats. Lokey ignores editable and
password fields and filters likely secrets. App labels and filters can miss
sensitive information. Choose only apps whose visible text you are comfortable
using this way. Lokey takes no screenshots and records no screen images.

Screen text stays in RAM. Lokey does not send it off the device, save it,
log it or include it in statistics or personal learning. Suggestions may
repeat visible text. The app receives words you insert and corrections
applied to the field. Lokey clears the preview and current context and
cancels pending work when it detects a change
of conversation, app or editor, or when the keyboard closes. Detection depends
on the events supplied by Android and the app.

If you also enable Learn from typing, Lokey can use existing word counts
to choose between closely scored suggestions. It checks only words the
model already offered for the current language and layout. While Screen
context is active, typing and accepting suggestions do not update your
word or correction history. You can use either option on its own.

## Optional learning

Learn from typing is disabled by default. When enabled in Feel, Lokey learns
frequent words typed through its keys, words you explicitly select from its
suggestions, and repeated one-edit corrections you explicitly choose. This
works with the bundled dictionary even without downloaded models, and can
also augment suggestions from an installed model. Adaptive letter sizes and
autocorrect still require their own separate switches.

The profile holds at most 1,024 aggregate word/correction entries with counts,
day buckets, language and layout. It does not store sentences, ordered typing
history, touch positions or trails. Words containing digits, URLs and email
syntax are rejected. Pasting, dictation, translation output, swipe output and
the practice test do not train the profile. Learning is excluded from private,
password, email, URL, numeric, phone, person-name and postal-address fields,
fields disabling suggestions, and fields requesting no personalized learning.
These exclusions depend on the receiving app supplying correct Android flags.
An ordinary word or name entered into a normal text field can still be learned
and shown in suggestions; Lokey cannot reliably identify every secret.

Learned data stays on this device and is never uploaded or used to train a
remote model. The profile is encrypted with AES-256-GCM in storage excluded
from backup, using an Android Keystore key restricted to an unlocked device.
It ages with use; entries last observed more than 90 days ago are discarded
when accessed. Turning learning off or choosing Erase learned data in Feel
clears the profile and deletes its encryption key. Erasing while learning
remains enabled allows a fresh profile to form from subsequent typing.
Encryption does not protect against a compromised app/OS, use of the unlocked
keyboard or someone seeing your suggestions. Key and file deletion do not
promise physical overwriting of flash storage or all in-memory strings.

Emoji shortcuts keep a local list of recently selected emojis, with use
counts while learning is enabled. Selections in private fields and the
practice test are excluded. Turning learning off clears the counts and
keeps the six most recent emojis. **Erase learned data** clears the emoji
history as well. Emoji history is stored in app preferences excluded from
backups.

Text you type, paste, dictate or translate is sent to the app in which you
are writing. That app decides how to store or transmit it. Lokey cannot
control the receiving app's data handling.

## Microphone

Dictation requires Android's microphone permission. Lokey records while you
use the recording controls, including a recording you explicitly lock on,
and processes the audio locally with the installed speech model. A recording
is limited to approximately one minute of captured audio. You can stop or cancel
it. The optional One-tap speech switch in Feel adds a floating microphone:
one tap starts locked recording, with stop and pause/resume controls. Pausing
stops microphone capture until you resume. The audio stays in memory, and
hiding the keyboard or changing editors cancels recording.

Enabling One-tap speech asks for Android's Display over other apps permission
if it has not been granted. With permission, its microphone is a movable
overlay outside the keyboard; Lokey remembers its position. Without permission,
the control remains at the right of the keyboard's prediction bar. The overlay
is shown only while Lokey's keyboard is visible in a supported non-private
field, and is removed when the keyboard hides or the feature is disabled.
The permission is used for this control and does not read other apps' screens.

Audio is held in working memory. Lokey does not save microphone recordings
as audio files or upload them. The resulting text is inserted into the
active editor. You can revoke microphone access in Android's app settings
and continue using the keyboard without dictation.

## App search

When you open app search, Lokey asks Android for launchable apps and displays
their names and icons. Search runs on your device. Lokey discards the query
when you close the panel and keeps it out of the active text field, predictions
and typing history. Lokey does not upload the app list or your searches.

Lokey saves the Android component names of up to eight apps you most recently
opened through app search. In Feel → Tools, turn off Apps to clear recent apps.

Optional app shortcuts ask Android which apps can handle each action and
whether OmaLauncher or Termux is available. The shortcuts do not send your
draft or search query to the launched app.
Opening an app from the launcher sends it a launch request
without your search text.

## Clipboard

While Android permits clipboard access and Lokey is active outside a private
field, copied plain text can be added to Lokey's local clipboard history.
Entries marked sensitive by Android are excluded from automatic capture.
The clipboard does not leave the device through a Lokey server or model API.

Recent history holds up to 40 unpinned entries, each no longer than 8,000
characters. Unpinned entries older than one hour are pruned when history is
loaded, read or updated; this is not a scheduled secure-erasure guarantee.
Pinned entries, up to 100, remain until you delete them. You can delete
individual entries or clear recent entries from the Clipboard panel. Clearing
recent entries does not remove pins. Pasting sends the chosen text to the
receiving app.

## Settings, images and speed-test records

Lokey stores your preferences, selected languages and models, custom layouts,
saved designs and copies of images you choose in private app storage. Model
files, partial downloads and the download queue are also stored there.

The speed test keeps the last result and personal bests by passage and
layout separately from optional statistics. These game records include
speed, accuracy and elapsed time and remain when you reset statistics.
The game does not store a transcript of your typing. If you choose Share result, Lokey
creates a score image in its cache and gives the app you select permission
to read that image. The selected app then handles the shared copy.

## Network connections and third parties

Downloading TinyTranslate files sends HTTPS requests to GitHub. Pack names
can identify the requested languages and direction. Other model downloads
use Hugging Face. These services and their delivery providers receive the
requested file name. Requests may include standard
HTTP information such as your IP address, client software information, and
byte ranges needed to resume a download. These providers can process and
retain request information under their own policies. Hugging Face's policy
also describes automatically recorded usage, location, IP and device
information. See https://huggingface.co/privacy.

Model downloads do not include your typing, clipboard contents, images or
microphone recordings. You can use basic keyboard input without downloading
models. Downloads you start may resume after a network interruption or a
restart until you cancel them or they finish.

Opening a source, license-provider or other external website launches your
browser. Contacting the developer launches your email app if you choose to
use one. Those services receive the information you choose to send and
ordinary network metadata under their own policies.

Lokey includes no advertising SDK, advertising identifier access, analytics
SDK or automatic crash-upload service. It has no user accounts and does not
sell your typing or audio or use it to train a remote model. Android, Google
Play and other distribution services may separately process diagnostics or
installation information under their own settings and policies.

## Storage and security

Local files and preferences use Android's app storage protections. Lokey
opts out of Android cloud backup and automatic device-transfer backup.
The app does not add its own encryption layer to clipboard preferences or
custom designs; device security and access to your unlocked phone matter.
Model downloads use HTTPS and cleartext network traffic is disabled.

Working memory is released or reused as sessions and processes change. This
does not promise immediate overwriting of every memory buffer. Android may
retain local caches until it reclaims them or you clear the app's storage.

## Retention, deletion and your choices

Delete clipboard entries and saved designs or layouts using their controls.
To remove all of Lokey's local settings, clipboard history, images, models,
partial downloads and records, clear the app's storage in Android Settings
or uninstall Lokey. Android menu names vary by device. You will need to
configure the keyboard and download models again after clearing storage.

Deleting app data does not delete text already sent to another app, copies
of score images you shared, email you sent, or network logs held by download
providers. Contact the relevant recipient for those copies.

There is no Lokey account to delete and no developer-held database of your
typing or recordings. If you email the developer, the message, your email
address and any attachments are used to answer your request and retained
only as needed for that purpose and applicable legal obligations. You can
request deletion using the email in the Contact section. Do not include sensitive
text or recordings unless you intend to share them.

## Changes

Updates to this policy will be published with a new effective date and
bundled with app updates.
