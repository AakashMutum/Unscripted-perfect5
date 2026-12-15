# Architecture

Everything runs on one Android phone. There is no server; Gemini and ElevenLabs are optional.

## Components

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

## Prescription to alarm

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

## Roles

| | Pharmacist | Guardian | Patient |
|---|---|---|---|
| Sign in | PIN | PIN | never |
| Capture, check, prove, send | yes | no | no |
| Change medicines or doses | yes | no | no |
| See plan pictures, today, week | all patients | own patient | dose card only |
| Resolve alerts | all | own patient | no |
| Audit log, stage controls | yes | no | no |

## Room schema (version 4)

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

Migration 1 to 2 only creates `account`. Migration 3 to 4 gives every account a unique `username` (existing accounts get their name without spaces plus their id), adds `pharmacy` and `area` for pharmacists, and adds `dose.issuedBy`, the pharmacist who sent the plan. Migration 2 to 3 adds `patient.language` (default `ta`, so old patients keep Tamil) and `dose.voiceNote` (default empty). Both are in `data/Migrations.kt`.

## Languages

`lang/Languages.kt` loads every file in `assets/lang/` at start. A `Language` holds the dose sentences, the count words, the three questions, the locales for the phone's voice and the speech recogniser, and the counter strings. `VoiceLines.dose(meal, count, language)` fills the sentence; `VoiceEngine` caches each clip under the language code. English and Tamil counter strings sit side by side in the code (`tr(en, ta)`); other languages are looked up from English, with Kotlin placeholders such as `$left` carried across. See [`ADDING_A_LANGUAGE.md`](ADDING_A_LANGUAGE.md).
