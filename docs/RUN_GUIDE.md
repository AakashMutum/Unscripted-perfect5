# Run guide

## Phone setup

1. Settings > About phone > tap **Build number** seven times. Then Settings > System > Developer options > turn on **USB debugging**.
2. Plug the phone in and accept the prompt.
3. Install the APK: `adb install -r THIRAI.apk`, or copy it to the phone and open it.
4. Open THIRAI, allow notifications, and create the first pharmacist and PIN.
5. Go to **Setup** and allow everything on the list. Type the pharmacist's phone number (the red help button calls it).
6. Turn off the big lock-screen clock: Settings > Display > Lock screen > **Dynamic clock** off.

## Build

Needs JDK 17 or newer and the Android SDK with platform 36.

```bash
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

Do not run `./gradlew :app:connectedDebugAndroidTest` on the demo phone just before the stage: it uninstalls the app.

## Keys (optional)

Put `GEMINI_API_KEY=` and `ELEVENLABS_API_KEY=` in `local.properties` (git-ignored), with no quotes, then rebuild. See [`SECURITY.md`](../SECURITY.md) for what that means for the APK.

## Demo script

1. Sign in as the pharmacist.
2. Stage controls (lightning icon) > **Load the offline demo plan**. The guardian name is prefilled.
3. Follow the green bar: confirm the amber lines, sign each line.
4. **Prove**: count the bag, **Plant an error**, do the teach-back.
5. **Send**. Hand the phone over: the guardian picks a PIN.
6. **Lock and fire a dose in 5 seconds**, press the power button. The dose card opens with no words.
7. **Simulate 2 missed doses**. The guardian notification appears. Sign out and sign in as the guardian.
8. Back as the pharmacist: **Share template .xlsx**, save it, then **Upload a file** and pick it.
9. Afterwards: **Setup > Stop all doses**.
