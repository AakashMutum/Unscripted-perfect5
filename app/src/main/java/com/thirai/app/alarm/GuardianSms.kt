package com.thirai.app.alarm

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.util.Log
import com.thirai.app.data.Issue
import com.thirai.app.data.Patient

/**
 * A short text to the guardian's number, for guardians who do not have the app or are away from it.
 * English first, then the patient's language, so whoever picks up the phone can read one of them.
 * Nothing is sent without the SMS permission and a saved number; every attempt is audited with its outcome.
 */
object GuardianSms {
    sealed interface Result {
        data class Sent(val parts: Int) : Result
        data class Skipped(val reason: String) : Result
    }

    /** The message itself. Stage events say so, so a demo text is never mistaken for a real one. */
    fun message(patient: Patient, issue: Issue, detail: String, simulated: Boolean): String {
        val (enTitle, enBody) = GuardianAlert.text("en", patient, issue, detail)
        val (title, body) = GuardianAlert.text(patient.language, patient, issue, detail)
        val head = if (simulated) "THIRAI (demo): " else "THIRAI: "
        val english = "$head$enTitle. $enBody"
        return if (title == enTitle && body == enBody) english else "$english\n$title. $body"
    }

    /** Keeps digits and a leading plus; anything shorter than a phone number is treated as no number. */
    fun number(raw: String): String? {
        val n = raw.trim().let { (if (it.startsWith("+")) "+" else "") + it.filter(Char::isDigit) }
        return n.takeIf { it.count(Char::isDigit) >= 8 }
    }

    fun send(context: Context, patient: Patient, issue: Issue, detail: String, simulated: Boolean): Result {
        val to = number(patient.familyPhone) ?: return Result.Skipped("no guardian number")
        if (context.checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) return Result.Skipped("SMS not allowed on this phone")
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) return Result.Skipped("this phone cannot send SMS")
        return try {
            val sms = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(SmsManager::class.java) else @Suppress("DEPRECATION") SmsManager.getDefault()
            val parts = sms.divideMessage(message(patient, issue, detail, simulated))
            sms.sendMultipartTextMessage(to, null, parts, null, null)
            Result.Sent(parts.size)
        } catch (e: Exception) {
            Log.w("ThiraiSms", "SMS failed", e)
            Result.Skipped("send failed: ${e.javaClass.simpleName}")
        }
    }
}
