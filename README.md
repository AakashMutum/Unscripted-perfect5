# THIRAI

The prescription becomes the lock screen. A native Android app (Kotlin, Compose, Room, CameraX, OkHttp) with two sides: a bilingual pharmacist counter and a patient lock screen with no words.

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

1. **Load the offline demo plan.** Three lines are amber on purpose: two have no food timing written, the D3 has no time of day, and the two reads disagree on half a tablet.
2. Follow the green bar at the bottom. It always opens the next unfinished thing.
3. In **Prove**, tap **Plant an error** to show Mirror Check refusing a weekly drug drawn as daily.
4. Do the teach-back with the mic or the answer chips. Two wrong answers make that picture voice-led.
5. **Send**, then **Lock and fire a dose in 5 seconds**, and press the power button.
6. Tap the dose card with three fingers for the judge's X-Ray.

After rehearsing, use **Setup > Stop all doses**. Otherwise the demo patient's real dose times keep ringing on the phone. Sending a plan or firing a stage dose starts them again.

## Keys (optional)

Keys never appear in the app. Put them in `local.properties` on the Mac, after `GEMINI_API_KEY=` and `ELEVENLABS_API_KEY=` with no quotes, then rebuild and reinstall. The file is git-ignored.

The keys are compiled into the APK, and anyone who has the APK file can extract them. That is fine for a demo phone. Use restricted keys with a spending limit, and do not hand out an APK that contains them. A public release needs a small server that holds the keys instead.

- **Gemini**: reads prescriptions, counts the bag, runs the blind Mirror Check. It uses `gemini-3.5-flash-lite`, and moves to 3.1 Flash-Lite or 3.7 Flash by itself when a model is busy or gone.
- **ElevenLabs**: nicer Tamil voice. Without it the app uses the phone's Tamil voice, then clips shipped in the app, then tones.

## Build and test

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
```

```bash
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

`./gradlew :app:connectedDebugAndroidTest` runs the picture and dose-card tests on an unlocked device. It uninstalls the app afterwards, so do not run it on the demo phone just before the stage.

## Limits to know

- The drug list (79 entries) is a prototype and has not been clinically verified. A registered pharmacist must review it. The quality-alert entry is a labelled sample, not a real CDSCO listing.
- With a Gemini key, prescription, bag and scene photos go to Google.
- Android draws its own clock and date on the system lock screen. The THIRAI dose card that opens over it has none.
- Pictures go on the lock wallpaper while a dose is due and come off afterwards. A separate lock wallpaper you had before is not restored.
- After a restart, alarms resume once the phone has been unlocked one time. Force-stopping the app stops alarms until it is opened again.
- Mirror Check always uses the on-device reader, and any difference it finds blocks Send. With a Gemini key, Gemini gives a second opinion, which blocks only if two models report the same difference.
- A medicine that is not in the list can be added by name. The app cannot check it for bans or quality alerts, so the pharmacist has to tick that they checked it.
- A dose counts as missed two hours after its time.
- The shipped Tamil clips were made with the macOS "Vani" voice, for demo use. Replace them (`app/src/main/res/raw`) before any commercial release.

The font is Mukta Malar, under the SIL Open Font License (`licenses/`).
