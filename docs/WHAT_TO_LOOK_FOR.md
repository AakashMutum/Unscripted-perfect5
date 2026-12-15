# What to look for

A short list for judges and testers. The stage script is in the [README](../README.md#stage-script).

1. **The patient screen has no words.** Fire a stage dose and lock the phone. The card shows the patient's own tablet (cut out of the counter photo), its badge, the time of day and food, and speaks in the patient's language. No text, numbers or app name. Leave it unanswered: every 20 seconds it rings again, louder.
2. **Have you eaten?** Before the card, two plates and a spoken question, no words. The empty plate on an after-food dose makes the card wait.
3. **Amber lines.** Load the offline demo plan. Three lines are amber on purpose: no food timing written, no time of day, and two reads that disagree on half a tablet. Send stays blocked until each is confirmed.
4. **Mirror Check refuses a planted error.** In Prove, tap Plant an error. A weekly drug drawn as daily is caught.
5. **The guardian alert after two misses.** Send a plan with a guardian PIN, then Simulate 2 missed doses. A guardian notification appears, hidden on the lock screen. Sign in as the guardian to see the alert, today and the week.
6. **Spreadsheet upload.** Share the template, then Upload a file. The lines land in Check with the same flags as a photo, and still need a tablet photo, a signature, Mirror Check and teach-back.
7. **Roles.** The guardian cannot change medicines. The patient never signs in.
8. **Hindi.** Pick हिन्दी on the patient card. Teach-back, the dose line and both questions switch to Hindi; the counter can switch too, from the top bar.
9. **How are you feeling?** After the tick, three faces. The sad face reaches the guardian.
10. **The family, even without the app.** With a guardian number and SMS allowed, the same alerts arrive as an SMS in English and the patient's language. Refill alerts come three days before a long course runs out.
11. **The pharmacist's own voice.** Record a short note on a line in Check; it plays after the fixed sentence on the dose card.
