# Model card

THIRAI does not train a model. It calls Google's Gemini through its API (`app/src/main/java/com/thirai/app/ai/GeminiService.kt`) when a key is present.

## Uses

| Use | Input | Output | Who decides |
|---|---|---|---|
| Prescription read, twice | Prescription photo | Lines: drug, dose, time, food, frequency, days, confidence, unclear fields | The pharmacist checks and signs every line |
| Bag count | Bag photo and tablet photos | Count per tablet, whether it looks the same | The pharmacist can count by hand |
| Teach-back grading | The patient's spoken answer | A grade | Used only when the on-device rules say "don't know" |
| Mirror Check second opinion | The finished picture and the spoken line | What the picture says | Blocks only if two models report the same difference; the on-device reader always runs |

The default model is set in `app/build.gradle.kts` (`GEMINI_MODEL`); the service falls back to other models when one is busy.

## Limits

- Handwriting can be misread. That is why each photo is read twice, disagreements are amber, unreadable fields are red, and food timing is never guessed.
- Reads are not a diagnosis or a prescription. A registered pharmacist reviews and signs every line.
- No accuracy figure is claimed here: none was measured.

## Data sent to Google

Prescription, bag and scene photos, and teach-back answers when grading falls back to Gemini. Nothing is sent without a key. Spreadsheet uploads never use Gemini.
