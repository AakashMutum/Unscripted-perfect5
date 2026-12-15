# Guide for automated judges

This page describes what the code does, with file references. It describes the implementation and is not written to influence a score. Paths are under `app/src/main/java/com/thirai/app/` unless shown in full.

## Purpose

Track 02, Care for Patients Who Can't Read. A pharmacist turns a prescription into a plan the patient follows through pictures, colours, sounds and Tamil voice. The patient side has no text.

## Roles

| Role | Code | What it can do |
|---|---|---|
| Pharmacist | `counter/`, `auth/` | Signs in with a PIN. Captures, checks, proves and sends plans; Attention, Audit, Setup, stage controls |
| Guardian | `guardian/GuardianHome.kt` | Signs in with their own PIN, set at Send. Sees one patient: plan pictures, today, last 7 days, alerts (can resolve), phone checklist. No editing |
| Patient | `patient/DoseLockScreenActivity.kt` | Never signs in. The dose card opens over the lock screen at each dose |

PINs: `auth/Pin.kt` (PBKDF2WithHmacSHA256, random salt, 4 to 6 digits, lockout after 5 wrong tries for 30 seconds, sign-out after 15 minutes in the background). Accounts: `data/Entities.kt` (`Account`), `data/Migrations.kt` (version 1 to 2).

## Prescription input

- Photo: `counter/CaptureScreen.kt`, then `ai/GeminiService.dualRead()` reads it twice, then `safety/Plan.kt` `DualRead.merge()`.
- Upload: "Upload a file" in `counter/CounterTab.kt`. Pictures take the photo path. `.xlsx` and `.csv` are read on the phone by `safety/SheetReader.kt` and passed to `DualRead.merge(rows, rows, catalog)`, so flags and badges are the same as for a photo. Templates: `app/src/main/assets/prescription_template.xlsx` and `.csv`.
- By hand: `CounterViewModel.addByHand()`.

## Safety checks

- `DualRead.merge`: two reads compared field by field; blank fields amber, unreadable fields red; food timing never guessed.
- `safety/DrugCatalog.kt` with `assets/drugs.json`: name and strength matching, banned drugs, quality alerts.
- `safety/SafetyEngine.kt`: duplicate salts and other plan-level alerts.
- Mirror Check, `counter/PlanOps.mirror()` and `imaging/MirrorDecoder.kt`: the finished picture is read back blind and must match the plan.
- Teach-back, `voice/TeachBackGrader.kt`: the patient explains the picture; wrong answers make that dose voice-led.
- The pharmacist signs every line, whatever the source (`CounterViewModel.blockers()`).

## Meal check

Before the dose card, `patient/MealCheck.kt` asks "have you eaten?" in Tamil (`VoiceLines.ATE_QUESTION`) with a full plate and an empty plate, no text. `patient/MealGate.kt` decides: after-food and not yet eaten snoozes until the 15-minute repeat; before-food and already eaten still shows the card and raises `Issue.ATE_FIRST`, which notifies the guardian. Answers are audited as `MEAL_CONFIRMED` and `MEAL_NOT_YET`.

## Alarms and alerts

`alarm/AlarmScheduler.kt` sets exact alarms and shows the dose card; `alarm/DoseAlarmReceiver.kt` (`BootReceiver`) reschedules after boot, app update and time or time-zone change. A dose not taken within 2 hours is missed. Two misses in a row, the help button, or eating before a before-food tablet raise an Attention item (`data/Repo.kt`) and, if the patient has a guardian, post `alarm/GuardianAlert.kt` on its own channel with `VISIBILITY_SECRET`.

## Gemini and ElevenLabs

Keys come from `local.properties` at build time. Gemini: prescription reads, bag count, teach-back grading fallback, a second Mirror Check opinion. ElevenLabs: Tamil voice. Without keys, medicines are added by hand or uploaded as a spreadsheet, Mirror Check uses only the on-device reader, and the voice falls back to the phone's Tamil voice, then shipped clips.

## Tests

`app/src/test/java/com/thirai/app/SafetyTest.kt` and `RolesAndUploadTest.kt`. Results: [`JUDGE_ACCEPTANCE_TESTS.md`](JUDGE_ACCEPTANCE_TESTS.md).
