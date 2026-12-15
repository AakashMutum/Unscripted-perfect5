package com.thirai.app.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.thirai.app.R
import com.thirai.app.counter.MainActivity
import com.thirai.app.counter.trIn
import com.thirai.app.data.Issue
import com.thirai.app.data.Patient
import com.thirai.app.thirai

/**
 * The guardian's own channel. Unlike the dose card this one has words, because it is for the guardian, not the patient.
 * It is hidden on the lock screen, and tapping it asks for the guardian's PIN before anything is shown.
 */
object GuardianAlert {
    const val CHANNEL = "guardian"
    const val EXTRA_PATIENT = "alertPatient"
    private const val TAG = "ThiraiGuardian"

    fun createChannel(context: Context) {
        val ch = NotificationChannel(CHANNEL, "Guardian alerts", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Two missed doses in a row, the help button, food eaten before a before-food tablet, a refill due, or feeling unwell"
            lockscreenVisibility = Notification.VISIBILITY_SECRET
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    /** Issues the guardian is told about, by notification when they have an account and by SMS when there is a number. */
    val ISSUES = setOf(Issue.MISSED_TWICE, Issue.SOS, Issue.ATE_FIRST, Issue.REFILL_DUE, Issue.FEELING_UNWELL)

    /** Title and body in [lang]. Shared by the notification and the SMS. */
    fun text(lang: String, patient: Patient, issue: Issue, detail: String): Pair<String, String> = when (issue) {
        Issue.SOS -> trIn(lang, "${patient.name} pressed the help button", "${patient.name} உதவி கேட்டார்") to trIn(lang, "During the $detail dose.", "$detail வேளையில் சிவப்பு பட்டன் அழுத்தப்பட்டது.")
        Issue.ATE_FIRST -> trIn(lang, "${patient.name} ate before a before-food tablet", "${patient.name} சாப்பாட்டுக்கு முன் மாத்திரைக்கு முன்பே சாப்பிட்டார்") to trIn(lang, "Check with the pharmacist about $detail.", "$detail பற்றி மருந்தாளரிடம் கேளுங்கள்.")
        Issue.REFILL_DUE -> trIn(lang, "${patient.name}'s $detail runs out soon", "${patient.name}: $detail விரைவில் தீரும்") to trIn(lang, "Ask the pharmacist for a refill.", "மருந்தாளரிடம் மீண்டும் வாங்கவும்.")
        Issue.FEELING_UNWELL -> trIn(lang, "${patient.name} is not feeling well", "${patient.name} உடல்நலம் சரியில்லை என்றார்") to trIn(lang, "Said so after the $detail dose. Call to check.", "$detail மருந்துக்குப் பிறகு சொன்னார். அழைத்துக் கேளுங்கள்.")
        else -> trIn(lang, "${patient.name} missed $detail twice", "${patient.name}: $detail இரண்டு முறை தவறியது") to trIn(lang, "Two doses in a row were not taken. Open to see the week.", "தொடர்ந்து இரண்டு வேளை எடுக்கவில்லை. பார்க்கத் திறக்கவும்.")
    }

    fun post(context: Context, patient: Patient, issue: Issue, detail: String) {
        val app = context.applicationContext
        val (title, body) = text(app.thirai.prefs.uiLanguage, patient, issue, detail)
        val open = Intent(app, MainActivity::class.java).putExtra(EXTRA_PATIENT, patient.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(app, 100 + patient.id.toInt(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(app, CHANNEL).setSmallIcon(R.drawable.ic_dose).setCategory(Notification.CATEGORY_REMINDER)
            .setContentTitle(title).setContentText(body).setVisibility(Notification.VISIBILITY_SECRET)
            .setAutoCancel(true).setContentIntent(pi).build()
        runCatching { app.getSystemService(NotificationManager::class.java).notify(1000 + patient.id.toInt() * 4 + issue.ordinal, n) }
            .onFailure { Log.w(TAG, "Guardian alert blocked", it) }
    }
}
