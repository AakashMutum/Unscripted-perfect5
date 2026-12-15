# Changelog

## Unreleased

### Added

- Pharmacist and guardian accounts with PIN login: PBKDF2 hashing, lockout after 5 wrong tries, sign-out after 15 minutes in the background (`auth/`).
- Room database version 2 with an `account` table and a migration from version 1 that keeps every patient and dose (`data/Migrations.kt`).
- Guardian section at Capture, guardian PIN at Send, and a read-only guardian home (`guardian/GuardianHome.kt`).
- Guardian notification for two missed doses in a row or the help button, hidden on the lock screen (`alarm/GuardianAlert.kt`).
- Upload a file: pictures, `.xlsx` and `.csv`, with shareable templates (`safety/SheetReader.kt`, `assets/prescription_template.*`).
- MIT licence and judge documentation.

### Fixed

- An unreadable dose cell in a spreadsheet stays red instead of taking the number from the timing pattern.

## 1.0

- Pharmacist counter, dual read, safety checks, Mirror Check, teach-back, exact alarms and the text-free dose card.
