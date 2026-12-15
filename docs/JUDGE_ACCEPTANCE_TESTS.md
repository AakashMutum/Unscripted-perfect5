# Judge acceptance tests

Results on commit 5e1e670. Anything that needs a phone or API keys was not run and is marked BLOCKED / NOT RUN, never as a pass.

| ID | Scenario | Preconditions | Steps | Expected | Actual | Result | Evidence |
|---|---|---|---|---|---|---|---|
| AT-01 | Unit tests | JDK 17 or newer, Android SDK 36 | `./gradlew :app:testDebugUnitTest` | All pass | 37 of 37 passed (SafetyTest 15, RolesAndUploadTest 6, AccountsTest 5, NewFeaturesTest 5, LanguagesTest 4, MealGateTest 2) | PASS | `app/src/test/` |
| AT-02 | Debug build | Same | `./gradlew :app:assembleDebug :app:assembleRelease` | APKs built | Both succeeded; release APK is THIRAI-release.apk | PASS | `app/build/outputs/apk/debug/` |
| AT-03 | Spreadsheet templates read like the demo | None | `RolesAndUploadTest.templatesReadTheSameAsTheDemo` | 4 lines, catalogue matches, no flags | As expected | PASS | `safety/SheetReader.kt` |
| AT-04 | 1-0-1 pattern and blank food | None | `RolesAndUploadTest.patternGivesOneLinePerTimeAndBlankFoodStaysAmber` | One line per time, food amber | As expected | PASS | same |
| AT-05 | Unreadable cells and unknown medicine | None | `RolesAndUploadTest.unreadableCellsAreRedAndUnknownMedicineIsRed` | Red flags | As expected | PASS | same |
| AT-06 | PIN hashing, lockout, idle sign-out | None | `RolesAndUploadTest.pinHashAndLockout` | Wrong PIN rejected, lock after 5, idle after 15 min | As expected | PASS | `auth/Pin.kt` |
| AT-07 | Migration SQL matches schema 2 | None | `RolesAndUploadTest.migrationMatchesTheExportedSchema` | Same SQL | As expected | PASS | `data/Migrations.kt` |
| AT-16 | Meal check outcomes | None | `MealGateTest` | After-food waits for the meal; before-food is shown, and flagged if eaten | 2 of 2 passed | PASS | `patient/MealGate.kt` |
| AT-17 | Meal check on the lock screen | Phone | Fire a stage dose, tap the empty plate on an after-food dose | Card closes and returns with the 15-minute repeat; no text on screen | Not run | BLOCKED / NOT RUN | `patient/MealCheck.kt` |
| AT-08 | First launch asks who is using the phone, then creates the pharmacist | Phone | Install, open, choose Pharmacist, enter name, username, pharmacy and area, create PIN | Welcome and role choice first; counter opens after the PIN; Guardian explains setup at Send | Not run | BLOCKED / NOT RUN | |
| AT-09 | Guardian username and PIN at Send, guardian home | Phone | Demo plan, Send, guardian username and PIN, sign out, sign in as guardian with that username | Read-only home for one patient, with "Plan from" the issuing pharmacist | Not run | BLOCKED / NOT RUN | |
| AT-10 | Upload .xlsx and .csv on a phone | Phone | Share template, Upload a file | Lines in Check with flags | Not run | BLOCKED / NOT RUN | |
| AT-11 | Dose card over the lock screen, no text | Phone | Lock and fire a dose in 5 seconds | Card with pictures and voice only | Not run | BLOCKED / NOT RUN | |
| AT-12 | Guardian alert after two misses | Phone, guardian set | Simulate 2 missed doses | Notification hidden on lock screen, opens after PIN | Not run | BLOCKED / NOT RUN | |
| AT-13 | Alarms after reboot and the 1 to 2 migration | Phone with a version 1 install | Install over it, reboot | Plan kept, alarms resume | Not run | BLOCKED / NOT RUN | |
| AT-14 | Photo read with Gemini | Phone, Gemini key | Photograph a prescription | Two reads merged and flagged | Not run | BLOCKED / NOT RUN | |
| AT-15 | Device tests | Phone | `./gradlew :app:connectedDebugAndroidTest` | Pass | Not run | BLOCKED / NOT RUN | `app/src/androidTest/` |
| AT-18 | Languages load, Hindi lines exact, Hindi covers the counter | None | `LanguagesTest` | 4 of 4 pass | 4 of 4 passed | PASS | `lang/`, `assets/lang/` |
| AT-19 | Hindi teach-back, refill countdown, escalation, SMS text, feeling | None | `NewFeaturesTest` | 5 of 5 pass | 5 of 5 passed | PASS | `voice/TeachBackGrader.kt`, `alarm/` |
| AT-20 | Schema 3 defaults and migration 2 to 3 | None | `RolesAndUploadTest.versionThreeAddsLanguageAndVoiceNoteWithDefaults` | Pass | Passed | PASS | `data/Migrations.kt` |
| AT-21 | Hindi patient end to end | Phone | Pick हिन्दी on the patient card, teach-back, Send, fire a dose | Hindi question, teach-back, dose line and feeling question | Not run | BLOCKED / NOT RUN | |
| AT-22 | Guardian SMS | Phone with a SIM, SMS allowed, guardian number saved | Simulate 2 missed doses | One SMS in English then the patient's language; audit shows GUARDIAN_SMS_SENT | Not run | BLOCKED / NOT RUN | `alarm/GuardianSms.kt` |
| AT-23 | Escalating alarm | Phone | Fire a dose and do not tick for a minute | Louder chime and longer buzz every 20 seconds; volume restored after | Not run | BLOCKED / NOT RUN | `alarm/Escalation.kt` |
| AT-24 | Pharmacist voice note | Phone | Record a note on a line, Send, fire a dose | Note plays after the fixed sentence | Not run | BLOCKED / NOT RUN | `voice/VoiceNote.kt` |
| AT-25 | Feeling check | Phone | Tick a dose, tap the sad face | Guardian alert FEELING_UNWELL; no answer closes in 20 seconds | Not run | BLOCKED / NOT RUN | `patient/FeelingCheck.kt` |
| AT-26 | Migration 2 to 3 on a phone | Phone with a version 2 install | Install over it | Patients keep Tamil, doses keep alarms | Not run | BLOCKED / NOT RUN | `data/Migrations.kt` |
| AT-27 | Usernames, help call fallback, schema 4 | None | `AccountsTest` | 5 of 5 pass | 5 of 5 passed | PASS | `auth/Usernames.kt`, `data/Migrations.kt` |
| AT-28 | Second pharmacist on the same phone | Phone | Sign out, Pharmacist, Create an account with another username, sign in as each | Each signs in only with their own username and PIN; a taken username is refused; a wrong username or PIN gives the same message | Not run | BLOCKED / NOT RUN | `auth/LoginScreen.kt` |
| AT-29 | Red button calls the issuing pharmacist | Phone | Send a plan as a pharmacist with a phone number, fire a dose, press the red button | Calls that pharmacist | Not run | BLOCKED / NOT RUN | `patient/DoseLockScreenActivity.kt` |
| AT-30 | Migration 3 to 4 on a phone | Phone with a version 3 install | Install over it, sign in | Old accounts sign in with their name without spaces plus their id | Not run | BLOCKED / NOT RUN | `data/Migrations.kt` |
| AT-31 | APK from Releases | Tag pushed | Download THIRAI-v1.1.0.apk from Releases and install | Installs after Play Protect's More details, Install anyway | Not run | BLOCKED / NOT RUN | `.github/workflows/release.yml` |
