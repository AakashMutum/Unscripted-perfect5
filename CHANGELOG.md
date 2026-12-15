# Changelog

## Unreleased

### Added

- App screenshots in the README and in `docs/ADDING_A_LANGUAGE.md` (`docs/screenshots/`).
- The idea submission deck (`docs/THIRAI_Idea_Submission.pptx`).

## 1.1.0

### Added

- Every pharmacist and guardian signs in with their own username and PIN. Several pharmacists can use one phone; a new one adds their account from the login screen. Room database version 4 (`auth/Usernames.kt`, `data/Migrations.kt`).
- Pharmacists can add their pharmacy name and area. Each plan records who issued it, shown as "Plan from" on the week card; the patient's red button calls that pharmacist first.
- A welcome screen on first launch that asks who is using the phone.
- APK downloads from GitHub Releases, named THIRAI-<version>.apk (`.github/workflows/release.yml`).

- Pharmacist and guardian accounts with PIN login: PBKDF2 hashing, lockout after 5 wrong tries, sign-out after 15 minutes in the background (`auth/`).
- Room database version 2 with an `account` table and a migration from version 1 that keeps every patient and dose (`data/Migrations.kt`).
- Guardian section at Capture, guardian PIN at Send, and a read-only guardian home (`guardian/GuardianHome.kt`).
- Guardian notification for two missed doses in a row or the help button, hidden on the lock screen (`alarm/GuardianAlert.kt`).
- Upload a file: pictures, `.xlsx` and `.csv`, with shareable templates (`safety/SheetReader.kt`, `assets/prescription_template.*`).
- A text-free meal check before each dose card: a full or empty plate. After-food doses wait for the meal; eating before a before-food tablet alerts the guardian (`patient/MealGate.kt`, `patient/MealCheck.kt`).
- Languages: each patient hears Tamil or Hindi; the counter switches between English, Tamil and Hindi. A language is one JSON file in `assets/lang` (`lang/`, `docs/ADDING_A_LANGUAGE.md`). Hindi teach-back patterns in `voice/TeachBackGrader.kt`.
- Room database version 3: patient language (old patients keep Tamil) and a voice note per dose.
- Guardian SMS on two missed doses, the help button, eating first, a refill due or feeling unwell, in English and the patient's language (`alarm/GuardianSms.kt`).
- The pharmacist can record a 15-second note per medicine, played after the fixed sentence (`voice/VoiceNote.kt`).
- The dose card rings louder every 20 seconds until it is answered (`alarm/Escalation.kt`).
- Refill countdown for courses of two weeks or more, with an alert three days before (`alarm/Refill.kt`).
- "How are you feeling?" after the tick, with three faces; a sad face tells the guardian (`patient/FeelingCheck.kt`).
- MIT licence and judge documentation.

### Fixed

- An unreadable dose cell in a spreadsheet stays red instead of taking the number from the timing pattern.
- A translated text with a placeholder now uses the most specific match, so "Refill in 5 days" is not read as "5 days".

## 1.0

- Pharmacist counter, dual read, safety checks, Mirror Check, teach-back, exact alarms and the text-free dose card.
