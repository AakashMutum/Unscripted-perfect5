# Security

To report a security issue, open a GitHub issue that describes the problem without exploit details and asks for a private contact. Please do not publish details until a fix is available.

- **Keys in the APK.** Gemini and ElevenLabs keys are read from `local.properties` at build time and compiled into the APK. Anyone with the APK file can extract them. Use restricted keys with a spending limit and do not hand out an APK that contains them. A public release needs a server that holds the keys.
- **PINs.** Only a salted PBKDF2WithHmacSHA256 hash is stored, in the `account` table (`app/src/main/java/com/thirai/app/auth/Pin.kt`). The PIN is never stored or logged. Five wrong PINs lock the login for 30 seconds. An account is signed out after 15 minutes in the background. A 4 to 6 digit PIN protects against casual use of a shared phone, not against someone who has the phone's storage.
- **What leaves the phone.** With a Gemini key: prescription, bag and scene photos go to Google. With an ElevenLabs key: the dose lines and questions in the patient's language go to ElevenLabs. Voice notes recorded by the pharmacist stay on the phone. Spreadsheet uploads are read on the phone. Without keys nothing leaves the phone. App backup is off (`android:allowBackup="false"`).
- **Notifications.** The guardian alert has text but is hidden on the lock screen (`VISIBILITY_SECRET`) and opens only after a PIN. The patient's dose notification has no text.
- **SMS.** With the SMS permission and a guardian number saved, alerts are sent as SMS through the phone's carrier. The text names the patient, the medicine and the event, so anyone who sees the guardian's phone can read it. Nothing is sent without both, and every attempt is audited with its outcome.
- **Clinical data.** The drug list is a prototype and has not been clinically verified.
