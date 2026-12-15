# Adding a language

THIRAI ships with Tamil and Hindi. Every language is one JSON file in `app/src/main/assets/lang/`. The app loads every file in that folder at start, so a new language needs no code change to appear in the counter's language switch and in the patient's language chips.

<p align="center">
  <img src="screenshots/03-counter-hindi.jpg" width="200" alt="The counter in Hindi">
  <img src="screenshots/04-counter-tamil.jpg" width="200" alt="The counter in Tamil">
</p>

The same counter screen in Hindi and in Tamil, switched from the top bar.

## Steps

1. Copy `app/src/main/assets/lang/hi.json` to a new file named after the language code, for example `te.json` for Telugu.
2. Translate the values (never the keys of `ui`). The table below says what each key does.
3. Have a native speaker read the dose sentences aloud. These are the only words the patient hears, so they must be short, plain and spoken the way people talk at home.
4. Rebuild and install. The new language shows up in Setup and on the patient card.
5. Run the unit tests. `LanguagesTest` checks that every file loads, that every voice key and all four count words are present, and that the Hindi file covers every counter string.

## Keys

| Key | What it is |
|-----|------------|
| `code` | Language code, also the file name. Stored on each patient. |
| `nativeName` | The language's name in its own script, shown on the patient card. |
| `label` | One or two letters for the counter's language switch. |
| `englishName` | Name in English, used in the audit log and the X-Ray screen. |
| `order` | Position in the switch and the chips. |
| `ttsLocale` | Locale for the phone's own voice, for example `te-IN`. |
| `speechLocale` | Locale for the speech recogniser during teach-back. |
| `before` | Dose sentence for a tablet taken before food. `%s` is replaced by the count word. |
| `after` | Dose sentence for a tablet taken after food. `%s` is replaced by the count word. |
| `countWords` | Words for 0.5, 1, 1.5 and 2 tablets, each with a trailing space. The word for 1 is empty, because a single tablet uses the plain sentence. |
| `question` | The teach-back question: what will you do when you see this picture? |
| `ateQuestion` | Asked before the dose card: have you eaten? |
| `feelingQuestion` | Asked after the tick: how are you feeling? |
| `ui` | Counter screens: English text to its translation. Keys may hold Kotlin templates such as `$need`; keep each placeholder in the translation. A missing entry falls back to English. |

## Sentence order

The dose card lights the tablet, the arrow and the plate as the voice reaches each one. The timing in `VoiceLines.partAt` assumes the first action is said first: before food, the tablet then the meal; after food, the meal then the tablet. Write the sentences in that order.

## What still needs code

Two parts of the counter need a small code change for full support of a new language.

- **Teach-back grading.** `TeachBackGrader` turns a spoken answer into understood or not understood. It has word patterns for Tamil, Hindi, both written in Latin letters, and English. Without patterns for the new language, an answer in it is graded as not understood, and the line becomes voice-led (it repeats until the tick), which is the safe side. Add the words for tablet, food, before, after, half, one, two, "I don't know" and the five badge colours, then add cases to the grader tests.
- **Tap answers.** `sampleAnswers` in `counter/Dialogs.kt` gives the pharmacist answers to tap in a noisy hall. Add a set for the new language, or the Tamil set is shown.

The bundled voice clips in `res/raw/ta_*` are Tamil only. Other languages use ElevenLabs when a key is set, then the phone's own voice for `ttsLocale`. Setup has a button that opens the phone's voice download screen.
