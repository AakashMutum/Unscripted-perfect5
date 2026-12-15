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
  Prove --> voice["voice: Tamil lines, teach-back"]
  Send --> data["data: Room"]
  data --> alarm["alarm: AlarmScheduler, BootReceiver"]
  alarm --> patient["patient: DoseLockScreenActivity (no text)"]
  alarm --> galert["GuardianAlert notification"]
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
  Al->>Pa: dose card over the lock screen
  Pa->>Al: taken, or no answer for 2 hours
  Al->>Gu: two missed in a row, SOS, or ate before a before-food tablet: guardian alert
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

## Room schema (version 2)

```mermaid
erDiagram
  patient ||--o{ dose : has
  patient ||--o{ dose_log : has
  patient ||--o{ attention : has
  patient ||--o| account : "guardian of"
  dose ||--o{ dose_log : occurrences
  account { long id string role string name string phone string pinHash string pinSalt long patientId long createdAt }
  patient { long id string name int totem string familyPhone bool isDemo }
  dose { long id long patientId string drugName float doseCount string slot string meal string freq int weekday int durationDays }
  dose_log { long id long doseId long patientId long scheduledAt string status }
  attention { long id long patientId string issue string detail long resolvedAt }
  audit { long id long at string actor string action string json }
```

Migration 1 to 2 only creates `account` (`data/Migrations.kt`).
