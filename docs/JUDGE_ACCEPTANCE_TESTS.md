# Judge acceptance tests

Results on the branch head after the queue rename fix. Anything that needs a phone or API keys was not run and is marked BLOCKED / NOT RUN, never as a pass.

| ID | Scenario | Preconditions | Steps | Expected | Actual | Result | Evidence |
|---|---|---|---|---|---|---|---|
| AT-01 | Unit tests | JDK 17 or newer, Android SDK 36 | `./gradlew :app:testDebugUnitTest` | All pass | 22 of 22 passed (SafetyTest 15, RolesAndUploadTest 5, MealGateTest 2) | PASS | `app/src/test/` |
| AT-02 | Debug build | Same | `./gradlew :app:assembleDebug` | APK built | Succeeded | PASS | `app/build/outputs/apk/debug/` |
| AT-03 | Spreadsheet templates read like the demo | None | `RolesAndUploadTest.templatesReadTheSameAsTheDemo` | 4 lines, catalogue matches, no flags | As expected | PASS | `safety/SheetReader.kt` |
| AT-04 | 1-0-1 pattern and blank food | None | `RolesAndUploadTest.patternGivesOneLinePerTimeAndBlankFoodStaysAmber` | One line per time, food amber | As expected | PASS | same |
| AT-05 | Unreadable cells and unknown medicine | None | `RolesAndUploadTest.unreadableCellsAreRedAndUnknownMedicineIsRed` | Red flags | As expected | PASS | same |
| AT-06 | PIN hashing, lockout, idle sign-out | None | `RolesAndUploadTest.pinHashAndLockout` | Wrong PIN rejected, lock after 5, idle after 15 min | As expected | PASS | `auth/Pin.kt` |
| AT-07 | Migration SQL matches schema 2 | None | `RolesAndUploadTest.migrationMatchesTheExportedSchema` | Same SQL | As expected | PASS | `data/Migrations.kt` |
| AT-16 | Meal check outcomes | None | `MealGateTest` | After-food waits for the meal; before-food is shown, and flagged if eaten | 2 of 2 passed | PASS | `patient/MealGate.kt` |
| AT-17 | Meal check on the lock screen | Phone | Fire a stage dose, tap the empty plate on an after-food dose | Card closes and returns with the 15-minute repeat; no text on screen | Not run | BLOCKED / NOT RUN | `patient/MealCheck.kt` |
| AT-08 | First launch creates the pharmacist | Phone | Install, open, create name and PIN | Counter opens | Not run | BLOCKED / NOT RUN | |
| AT-09 | Guardian PIN at Send, guardian home | Phone | Demo plan, Send, guardian PIN, sign out, sign in as guardian | Read-only home for one patient | Not run | BLOCKED / NOT RUN | |
| AT-10 | Upload .xlsx and .csv on a phone | Phone | Share template, Upload a file | Lines in Check with flags | Not run | BLOCKED / NOT RUN | |
| AT-11 | Dose card over the lock screen, no text | Phone | Lock and fire a dose in 5 seconds | Card with pictures and voice only | Not run | BLOCKED / NOT RUN | |
| AT-12 | Guardian alert after two misses | Phone, guardian set | Simulate 2 missed doses | Notification hidden on lock screen, opens after PIN | Not run | BLOCKED / NOT RUN | |
| AT-13 | Alarms after reboot and the 1 to 2 migration | Phone with a version 1 install | Install over it, reboot | Plan kept, alarms resume | Not run | BLOCKED / NOT RUN | |
| AT-14 | Photo read with Gemini | Phone, Gemini key | Photograph a prescription | Two reads merged and flagged | Not run | BLOCKED / NOT RUN | |
| AT-15 | Device tests | Phone | `./gradlew :app:connectedDebugAndroidTest` | Pass | Not run | BLOCKED / NOT RUN | `app/src/androidTest/` |
