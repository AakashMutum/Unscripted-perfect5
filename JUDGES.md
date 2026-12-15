# Brief for judges

| | |
|---|---|
| Project | **THIRAI: the prescription becomes the lock screen** |
| Author | Aakash Singh Mutum |
| Track | Unscripted Healthtech Buildathon 2026, Track 02: Care for Patients Who Can't Read |
| Repository | https://github.com/AakashMutum/Unscripted-perfect5 |
| Pitch deck | [`docs/THIRAI_Idea_Submission.pptx`](docs/THIRAI_Idea_Submission.pptx) |
| Licence | MIT ([`LICENSE`](LICENSE)) |
| Platform | Native Android (Kotlin, Compose, Room), minSdk 26, one phone, no server |

**One line:** a pharmacist turns a prescription (photo or spreadsheet) into a plan of pictures, colours, sounds and a voice in the patient's own language (Tamil or Hindi, more by adding one file) that opens on the patient's lock screen at each dose, with no text on the patient side. The picture is drawn from a photo of the patient's real tablet. A guardian is told by notification and SMS when doses are missed, the help button is pressed, a medicine runs out or the patient says they feel unwell.

**The problem:** a patient who cannot read cannot follow a written prescription. Wrong tablets, wrong times and missed doses follow, and the family finds out late.

## Evidence by area

The project's own map from each area to its claim, the code that backs it and how to check it.

| Area | Claim | Where to verify | How to reproduce |
|---|---|---|---|
| Problem impact | The patient does nothing but take the dose; the pharmacist builds the plan and the guardian watches it | `README.md` (Who uses it), `app/src/main/java/com/thirai/app/guardian/GuardianHome.kt` | Stage script in `README.md` |
| Text-free patient experience | The dose card, its notification and the strips carry no words or numbers. The tablet in the picture is the patient's real tablet, cut out of the counter photo. Questions are answered with plates and faces | `patient/DoseLockScreenActivity.kt`, `patient/MealCheck.kt`, `patient/FeelingCheck.kt`, `res/layout/notification_dose.xml`, `imaging/PillCutout.kt`, `imaging/ImageCompositor.kt` | Fire a stage dose and lock the phone |
| Languages | Each patient hears their own language; the counter switches between English, Tamil and Hindi; a new language is one JSON file | `lang/`, `assets/lang/*.json`, `voice/VoiceLines.kt`, `voice/TeachBackGrader.kt`, `docs/ADDING_A_LANGUAGE.md` | `LanguagesTest`; pick हिन्दी on the patient card |
| Reaching the family | Notification and SMS on five events; refill countdown; louder alarm until answered; the pharmacist's own recorded note | `alarm/GuardianSms.kt`, `alarm/Refill.kt`, `alarm/Escalation.kt`, `voice/VoiceNote.kt` | `NewFeaturesTest`; stage controls |
| Safety | Two independent reads, catalogue match, amber and red flags, duplicate-salt and ban checks, Mirror Check on the final picture, teach-back; uploads take the same path and every line is signed | `safety/Plan.kt`, `safety/SafetyEngine.kt`, `safety/SheetReader.kt`, `counter/PlanOps.kt` | `./gradlew :app:testDebugUnitTest`; Prove, Plant an error |
| Roles and privacy | Each pharmacist and guardian has their own username and PIN, hashed with PBKDF2; several pharmacists can share a phone and each plan records who issued it; lockout after 5 tries, sign-out after 15 minutes in the background, guardian alert hidden on the lock screen | `auth/Pin.kt`, `auth/Accounts.kt`, `alarm/GuardianAlert.kt` | `RolesAndUploadTest` |
| Technical depth | Exact alarms that survive reboot, update and time-zone change; Room migrations 1 to 2, 2 to 3 and 3 to 4 keep every patient, dose and account | `alarm/AlarmScheduler.kt`, `alarm/DoseAlarmReceiver.kt`, `data/Migrations.kt` | Reboot the phone with a plan active |
| Use of AI | Gemini reads prescriptions twice, counts the bag and gives a second Mirror Check opinion; without a key the app works by hand and with the on-device reader | `ai/GeminiService.kt` | Build without keys and run the stage script |
| Docs and reproducibility | Run steps, stage script, architecture diagrams; CI runs the unit tests and the debug build on every push | `README.md`, `docs/ARCHITECTURE.md`, `.github/workflows/ci.yml` | `./gradlew :app:testDebugUnitTest :app:assembleDebug`, or the Actions tab |

Verified on commit 5e1e670: 37 of 37 unit tests passed (`SafetyTest` 15, `RolesAndUploadTest` 6, `AccountsTest` 5, `NewFeaturesTest` 5, `LanguagesTest` 4, `MealGateTest` 2), and `assembleDebug` and `assembleRelease` succeeded. Not verified on a phone: see "Verified and not covered" in `README.md` and [`docs/JUDGE_ACCEPTANCE_TESTS.md`](docs/JUDGE_ACCEPTANCE_TESTS.md).
