# What to look for

A short list for judges and testers. The stage script is in the [README](../README.md#stage-script).

1. **The patient screen has no words.** Fire a stage dose and lock the phone. The card shows the tablet, its badge, the time of day and food, and speaks in Tamil. No text, numbers or app name.
2. **Amber lines.** Load the offline demo plan. Three lines are amber on purpose: no food timing written, no time of day, and two reads that disagree on half a tablet. Send stays blocked until each is confirmed.
3. **Mirror Check refuses a planted error.** In Prove, tap Plant an error. A weekly drug drawn as daily is caught.
4. **The guardian alert after two misses.** Send a plan with a guardian PIN, then Simulate 2 missed doses. A guardian notification appears, hidden on the lock screen. Sign in as the guardian to see the alert, today and the week.
5. **Spreadsheet upload.** Share the template, then Upload a file. The lines land in Check with the same flags as a photo, and still need a tablet photo, a signature, Mirror Check and teach-back.
6. **Roles.** The guardian cannot change medicines. The patient never signs in.
