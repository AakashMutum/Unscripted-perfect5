# What is new in THIRAI, and what is not

**Claim:** THIRAI turns a checked prescription into a lock-screen plan with no words, and refuses to send it until a second reader, seeing only the finished picture and voice, rebuilds the same plan.

## What is new

- **A patient side with no text.** The dose card, its notification and the strips carry pictures, badges, colours and Tamil voice only (`patient/DoseLockScreenActivity.kt`, `imaging/ImageCompositor.kt`).
- **Mirror Check.** The finished picture is read back blind and must match the plan before Send (`counter/PlanOps.kt`, `imaging/MirrorDecoder.kt`).
- **Two reads, never a guess.** Each prescription is read twice; disagreements are amber, unreadable fields are red, and food timing is never filled in (`safety/Plan.kt`). Spreadsheets go through the same merge (`safety/SheetReader.kt`).
- **Roles around a patient who does nothing.** The pharmacist builds the plan, the guardian watches it with their own PIN, and the patient only takes the dose.

## What is not new

- Pill reminders and medication alarms.
- OCR of prescriptions with a language model.
- PIN login and PBKDF2 hashing.
- Teach-back as a counselling method.
