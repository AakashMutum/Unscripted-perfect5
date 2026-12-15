# Contributing to THIRAI

Issues and pull requests are welcome. Please follow the [code of conduct](CODE_OF_CONDUCT.md). Security issues: see [SECURITY.md](SECURITY.md).

## Set up and run the tests

Needs JDK 17 or newer and the Android SDK with platform 36.

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

`./gradlew :app:connectedDebugAndroidTest` runs the picture and dose-card tests on an unlocked device and uninstalls the app afterwards.

## Rules

- Nothing with words, numbers or the app name on a patient-facing surface: `DoseLockScreenActivity`, `res/layout/notification_dose.xml`, the strips.
- Every counter and guardian string is bilingual through `tr(en, ta)`.
- Any new prescription source goes through `DualRead.merge` and the pharmacist's check. Nothing skips review.
- A database change needs a Room migration and the exported schema in `app/schemas/`.
- Small files per concern, the colours and fonts in `counter/Theme.kt`.
- No em dashes, LF line endings.
