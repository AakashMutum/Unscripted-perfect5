# THIRAI

The prescription becomes the lock screen. A native Android app (Kotlin, Compose, Room, CameraX, OkHttp) with two sides: a pharmacist counter in English, Tamil or Hindi, and a patient lock screen with no words that speaks the patient's own language.

The picture on the lock screen is built from a photo of the patient's real tablet, taken at the counter. The tablet is cut out of the photo (`imaging/PillCutout.kt`) and drawn into the dose strip (`imaging/ImageCompositor.kt`), which is what the lock screen, the dose notification and the guardian's view all show. The patient matches the picture to the tablet in their hand, not to a name they cannot read.

**Try it:** download the latest APK from [Releases](https://github.com/AakashMutum/Unscripted-perfect5/releases/latest) on an Android phone (Android 8 or newer) and open it. Allow installs from your browser or Files app if Android asks. If Play Protect warns, tap **More details**, then **Install anyway**: it warns because the app comes from outside the Play Store and can send SMS and make calls, which it uses to text the guardian and to let the patient call the pharmacist.

**Judging?** Read [`JUDGES.md`](JUDGES.md): each criterion, the claim, where to check it in the code and how to reproduce it.

<p align="center">
  <a href="https://github.com/AakashMutum/Unscripted-perfect5/actions/workflows/ci.yml"><img src="https://github.com/AakashMutum/Unscripted-perfect5/actions/workflows/ci.yml/badge.svg" alt="CI"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-green.svg" alt="MIT license"></a>
  <img src="https://img.shields.io/badge/Kotlin-2.1-7F52FF.svg" alt="Kotlin 2.1">
  <img src="https://img.shields.io/badge/minSdk-26-3DDC84.svg" alt="minSdk 26">
</p>

## Screenshots

<p align="center">
  <img src="docs/screenshots/01-welcome.jpg" width="200" alt="Welcome: who is using the phone">
  <img src="docs/screenshots/02-capture-upload.jpg" width="200" alt="Pharmacist: photograph or upload a prescription">
  <img src="docs/screenshots/05-what-the-patient-sees.jpg" width="200" alt="What the patient sees">
  <img src="docs/screenshots/06-guardian-home.jpg" width="200" alt="Guardian home: tablets left and the week">
</p>

Left to right: the welcome screen, the pharmacist's capture screen, the patient preview with the phone checklist, and the guardian's home.

> More: [Pitch deck](docs/THIRAI_Idea_Submission.pptx), [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md), [`docs/ADDING_A_LANGUAGE.md`](docs/ADDING_A_LANGUAGE.md), [`docs/RUN_GUIDE.md`](docs/RUN_GUIDE.md), [`docs/AI_JUDGE_GUIDE.md`](docs/AI_JUDGE_GUIDE.md), [`docs/JUDGE_ACCEPTANCE_TESTS.md`](docs/JUDGE_ACCEPTANCE_TESTS.md), [`docs/WHAT_TO_LOOK_FOR.md`](docs/WHAT_TO_LOOK_FOR.md), [`NOVELTY.md`](NOVELTY.md), [`MODEL_CARD.md`](MODEL_CARD.md), [`SECURITY.md`](SECURITY.md), [`CHANGELOG.md`](CHANGELOG.md), [`CONTRIBUTING.md`](CONTRIBUTING.md), [Verified and not covered](#verified-and-not-covered).

## Who uses it

| Role | Signs in | Can do |
|---|---|---|
| Pharmacist | Own username and PIN (4 to 6 digits). Several pharmacists can share one phone | Everything at the counter: capture, check, prove, send, Attention, Audit, Setup, stage controls |
| Guardian | Own username and PIN, set at Send | Only their patient: the pictures, today, the last 7 days, alerts (resolve), the phone checklist. Cannot change medicines or doses |
| Patient | Never | The dose card opens by itself over the lock screen, with no words |

On first launch there are no accounts. The app welcomes the user and asks who is using the phone. **Pharmacist** sets up the first pharmacist account: name, username, phone, and optionally the pharmacy name and area, then a PIN. **Guardian** explains that the pharmacist sets the guardian up at Send, when the guardian picks their own username and PIN.

Signing in is always a username and a PIN; the phone never lists who has an account. A patient may go to a different pharmacy next time, so any pharmacist can add their own account under **New pharmacist on this phone? Create an account**. Every plan records the pharmacist who sent it: the week card shows "Plan from" with their name, pharmacy and area, and the patient's red button calls that pharmacist first. After that, each person stays signed in until they sign out or the app spends 15 minutes in the background. PINs are hashed with PBKDF2 (`app/src/main/java/com/thirai/app/auth/Pin.kt`); five wrong PINs lock the login for 30 seconds; 15 minutes in the background signs the account out. Two missed doses in a row, or the red help button, post a guardian notification that is hidden on the lock screen and opens only after a PIN.

## Architecture

Everything runs on one Android phone, with no server. Gemini and ElevenLabs are optional.

### Components

```mermaid
flowchart LR
  subgraph counter["counter (pharmacist)"]
    Capture --> Check --> Prove --> Send
  end
  auth["auth: PIN login, roles"] --> counter
  auth --> guardian["guardian: read-only home"]
  Capture -->|photo| ai["ai: Gemini dual read"]
  Capture -->|xlsx / csv| sheet["safety: SheetReader"]
  ai --> merge["safety: DualRead.merge, flags, SafetyEngine"]
  sheet --> merge
  Prove --> imaging["imaging: strips, Mirror Check"]
  Prove --> voice["voice: lines in the patient's language, teach-back, pharmacist note"]
  lang["lang: assets/lang/*.json"] --> voice
  lang --> counter
  Send --> data["data: Room"]
  data --> alarm["alarm: AlarmScheduler, BootReceiver"]
  alarm --> patient["patient: DoseLockScreenActivity (no text)"]
  alarm --> galert["GuardianAlert notification"]
  alarm --> sms["GuardianSms"]
  alarm --> refill["Refill countdown"]
  galert --> guardian
```

### Prescription to alarm

```mermaid
sequenceDiagram
  participant Ph as Pharmacist
  participant App as Counter
  participant Al as AlarmScheduler
  participant Pa as Patient
  participant Gu as Guardian
  Ph->>App: photo or spreadsheet
  App->>App: read, merge, flag amber and red
  Ph->>App: check and sign every line
  App->>App: Mirror Check and teach-back
  Ph->>App: Send
  App->>Gu: guardian sets own PIN
  App->>Al: plan saved, next exact alarm
  Al->>Pa: "have you eaten?" full or empty plate
  Pa->>Al: not yet (after-food): wait for the 15-minute repeat
  Al->>Pa: dose card over the lock screen, louder every 20 seconds
  Pa->>Al: taken, or no answer for 2 hours
  Al->>Pa: "how are you feeling?" three faces
  Al->>Gu: two missed in a row, SOS, ate first, refill due, or unwell: notification and SMS
```

### Roles

| | Pharmacist | Guardian | Patient |
|---|---|---|---|
| Sign in | PIN | PIN | never |
| Capture, check, prove, send | yes | no | no |
| Change medicines or doses | yes | no | no |
| See plan pictures, today, week | all patients | own patient | dose card only |
| Resolve alerts | all | own patient | no |
| Audit log, stage controls | yes | no | no |

### Data

Room schema version 4.

```mermaid
erDiagram
  patient ||--o{ dose : has
  patient ||--o{ dose_log : has
  patient ||--o{ attention : has
  patient ||--o| account : "guardian of"
  account ||--o{ dose : "issued by"
  dose ||--o{ dose_log : occurrences
  account {
    long id
    string role
    string name
    string phone
    string pinHash
    string pinSalt
    long patientId
    long createdAt
    string username
    string pharmacy
    string area
  }
  patient {
    long id
    string name
    int totem
    string familyPhone
    bool isDemo
    string language
  }
  dose {
    long id
    long patientId
    string drugName
    float doseCount
    string slot
    string meal
    string freq
    int weekday
    int durationDays
    string voiceNote
    long issuedBy
  }
  dose_log {
    long id
    long doseId
    long patientId
    long scheduledAt
    string status
  }
  attention {
    long id
    long patientId
    string issue
    string detail
    long resolvedAt
  }
  audit {
    long id
    long at
    string actor
    string action
    string json
  }
```

### Code map

| Package | What it does |
|---|---|
| [`auth`](app/src/main/java/com/thirai/app/auth/) | PIN sign-in for the pharmacist and the guardian, lockout and idle sign-out. |
| [`counter`](app/src/main/java/com/thirai/app/counter/) | The pharmacist counter: capture, check, prove, send, Attention, Audit, Setup and stage controls. |
| [`guardian`](app/src/main/java/com/thirai/app/guardian/) | The guardian home: one patient, today, days left, the week and alerts. |
| [`patient`](app/src/main/java/com/thirai/app/patient/) | The dose card over the lock screen, the meal check and the feeling check. No text. |
| [`alarm`](app/src/main/java/com/thirai/app/alarm/) | Exact alarms, reboot recovery, escalation, refill countdown, guardian notification and SMS. |
| [`data`](app/src/main/java/com/thirai/app/data/) | Room database, migrations, repository and audit log. |
| [`safety`](app/src/main/java/com/thirai/app/safety/) | Two-read merge, drug catalogue, safety rules and the spreadsheet reader. |
| [`imaging`](app/src/main/java/com/thirai/app/imaging/) | Tablet cut-out, the dose strip picture and the blind Mirror Check reader. |
| [`voice`](app/src/main/java/com/thirai/app/voice/) | Fixed dose sentences, the voice engine, the teach-back grader and pharmacist voice notes. |
| [`lang`](app/src/main/java/com/thirai/app/lang/) | Loads each language file from assets/lang and translates the counter. |
| [`ai`](app/src/main/java/com/thirai/app/ai/) | Gemini prescription reads, bag count and second opinions. |
| [`demo`](app/src/main/java/com/thirai/app/demo/) | Offline demo plan for the stage, marked as demo data. |

Full detail, including languages and the migration path: [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

## Languages

Each patient has a language, chosen with chips on the Capture patient card: Tamil or Hindi today. The dose sentences, the "have you eaten?" and "how are you feeling?" questions, the teach-back question, the speech recogniser and the teach-back grader all follow it. The counter itself switches between English, Tamil and Hindi in the top bar. A language is one JSON file in `app/src/main/assets/lang/`; [`docs/ADDING_A_LANGUAGE.md`](docs/ADDING_A_LANGUAGE.md) shows how to add Telugu or any other. Patients saved before languages existed keep Tamil.

## Have you eaten?

Before each dose card, the phone asks in the patient's language whether the patient has eaten and shows two large plates, one full and one empty, with no words. After-food tablet and not eaten yet: the card waits and comes back with the 15-minute repeat (a dose still counts as missed after 2 hours). Before-food tablet and already eaten: the card still opens, because that is the pharmacist's call, and the guardian is told. The rules are in `patient/MealGate.kt`, the screen in `patient/MealCheck.kt`.

## After the dose card opens

- **Louder until answered.** Every 20 seconds without a tick, the card chimes and speaks again, one step louder on the alarm stream and with a longer buzz, up to full volume (`alarm/Escalation.kt`). The phone's alarm volume is put back when the card closes.
- **The pharmacist's own voice.** On the Check step the pharmacist can record up to 15 seconds for any medicine ("this one makes you sleepy, take it at night"). It plays right after the fixed sentence on every dose card.
- **How are you feeling?** After the last tick, three faces (happy, neutral, sad) and the spoken question. A sad face tells the guardian. No answer in 20 seconds closes the card; every answer, including none, is audited.

## Guardian alerts

The guardian hears about five things: two missed doses in a row, the red help button, eating before a before-food tablet, a medicine running out, and a sad face after a dose.

- **Notification** on the guardian's phone when they have an account, hidden on the lock screen, opening only after their PIN.
- **SMS** to the guardian number saved on the patient card, when the phone has allowed SMS in Setup. The text is in English and then the patient's language, so it works on a basic phone with no app. Every SMS is audited as sent, or skipped with the reason (no number, not allowed, failed). Stage events start the text with "THIRAI (demo)".
- **Refill countdown.** For courses of two weeks or more, a refill alert is raised once, three days before the last dose (`alarm/Refill.kt`). Short courses such as antibiotics are meant to end and never ask. The guardian home shows days left beside each medicine.

## Upload a prescription file

In **Capture**, **Upload a file** takes a photo, an `.xlsx` or a `.csv`. Photos go the photo way (Gemini dual read, or add by hand without a key). Spreadsheets are read on the phone by `safety/SheetReader.kt` and go through the same `DualRead.merge`, flags and badges as a photo. Every line still has to be checked, photographed, signed, mirror-checked and taught back.

Columns, matched by header without case: `Medicine`, `Dose` (0.5, 1, 1.5, 2), `Timing` (`1-0-1`, or separate `Morning`, `Afternoon`, `Night` columns), `Food` (before or after), `Frequency` (daily or weekly), `Weekday` (for weekly), `Days`. A blank cell is amber; a cell that cannot be read is red. Food timing is never guessed. If `Frequency` is blank but a timing is given, the line is daily. **Share template** sends `app/src/main/assets/prescription_template.xlsx` or `.csv`.

## Put it on a Pixel 7a

1. On the phone: Settings > About phone > tap **Build number** seven times. Then Settings > System > Developer options > turn on **USB debugging**.
2. Plug the phone into the Mac and accept the prompt on the phone.
3. Install:

```bash
~/Library/Android/sdk/platform-tools/adb install -r THIRAI.apk
```

Or copy `THIRAI.apk` to the phone and open it.

4. Open THIRAI, allow notifications, then go to **Setup** and allow everything on the list. Type the pharmacist's phone number there (the red button calls it for real).
5. Turn off the big lock-screen clock, which covers the dose picture: Settings > Display > Lock screen > **Dynamic clock** off.

## Stage script

Tap the lightning icon for every stage control.

0. Sign in as the pharmacist (first launch: choose Pharmacist, then create the name, username, pharmacy and PIN).
1. **Load the offline demo plan.** The guardian name is prefilled. Three lines are amber on purpose: two have no food timing written, the D3 has no time of day, and the two reads disagree on half a tablet.
2. Follow the green bar at the bottom. It always opens the next unfinished thing.
3. In **Prove**, tap **Plant an error** to show Mirror Check refusing a weekly drug drawn as daily.
4. Do the teach-back with the mic or the answer chips. Two wrong answers make that picture voice-led.
5. **Send**, hand the phone over so the guardian picks a username and PIN, then **Lock and fire a dose in 5 seconds**, and press the power button. When the card fires, tap the full or empty plate.
6. Tap the dose card with three fingers for the judge's X-Ray.
7. After the tick, the three faces appear. Tap the sad face: the guardian alert appears in Attention.
8. **Simulate 2 missed doses**: the guardian alert appears. Sign out, sign in as the guardian and see the alert, today, days left and the week.
9. **Simulate a medicine running out**: the refill alert appears for the pharmacist and the guardian.
10. **Upload a file**: share the template, then upload it. The four lines land in Check with the same flags as a photo.
11. To show Hindi, pick हिन्दी on the patient card before Send. The teach-back, the dose card and the questions are then in Hindi.

After rehearsing, use **Setup > Stop all doses**. Otherwise the demo patient's real dose times keep ringing on the phone. Sending a plan or firing a stage dose starts them again.

## Keys (optional)

Keys never appear in the app. Put them in `local.properties` on the Mac, after `GEMINI_API_KEY=` and `ELEVENLABS_API_KEY=` with no quotes, then rebuild and reinstall. The file is git-ignored.

The keys are compiled into the APK, and anyone who has the APK file can extract them. That is fine for a demo phone. Use restricted keys with a spending limit, and do not hand out an APK that contains them. A public release needs a small server that holds the keys instead.

- **Gemini**: reads prescriptions, counts the bag, runs the blind Mirror Check. It uses `gemini-3.5-flash-lite`, and moves to 3.1 Flash-Lite or 3.7 Flash by itself when a model is busy or gone.
- **ElevenLabs**: nicer voice in the patient's language. Without it the app uses the phone's own voice for that language, then (Tamil only) clips shipped in the app, then tones.

## Build and test

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
```

```bash
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

`./gradlew :app:connectedDebugAndroidTest` runs the picture and dose-card tests on an unlocked device. It uninstalls the app afterwards, so do not run it on the demo phone just before the stage.

## Verified and not covered

Verified on commit 5e1e670:

- `./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease` ran: 37 of 37 unit tests passed (`SafetyTest` 15, `RolesAndUploadTest` 6, `AccountsTest` 5, `NewFeaturesTest` 5, `LanguagesTest` 4, `MealGateTest` 2), and `assembleDebug` and `assembleRelease` succeeded.

Not verified:

- The release workflow has not run yet, because no version tag has been pushed.
- Nothing on this branch has been run on a phone yet. The login screens, the guardian home, file upload, alarms and the guardian notification are untested on a device.
- `./gradlew :app:connectedDebugAndroidTest` was not run.
- The guardian notification is posted on the phone the app runs on. Only the SMS reaches another phone, and no SMS has been sent in a test yet.
- The Hindi sentences and the Hindi teach-back patterns have not been reviewed by a native speaker with patients.

## Limits to know

- The drug list (79 entries) is a prototype and has not been clinically verified. A registered pharmacist must review it. The quality-alert entry is a labelled sample, not a real CDSCO listing.
- With a Gemini key, prescription, bag and scene photos go to Google.
- Android draws its own clock and date on the system lock screen. The THIRAI dose card that opens over it has none.
- Pictures go on the lock wallpaper while a dose is due and come off afterwards. A separate lock wallpaper you had before is not restored.
- After a restart, alarms resume once the phone has been unlocked one time. Force-stopping the app stops alarms until it is opened again.
- Mirror Check always uses the on-device reader, and any difference it finds blocks Send. With a Gemini key, Gemini gives a second opinion, which blocks only if two models report the same difference.
- A medicine that is not in the list can be added by name. The app cannot check it for bans or quality alerts, so the pharmacist has to tick that they checked it.
- A dose counts as missed two hours after its time.
- SMS uses the phone's default SIM and normal SMS charges apply. Android may ask the user to confirm SMS permission, and some carriers delay messages.
- The shipped Tamil clips were made with the macOS "Vani" voice, for demo use. Replace them (`app/src/main/res/raw`) before any commercial release.

The code is under the MIT licence ([`LICENSE`](LICENSE)). The font is Mukta Malar, under the SIL Open Font License (`licenses/`).
