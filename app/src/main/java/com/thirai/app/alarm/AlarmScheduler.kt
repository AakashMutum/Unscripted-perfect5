package com.thirai.app.alarm

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import android.widget.RemoteViews
import com.thirai.app.R
import com.thirai.app.counter.MainActivity
import com.thirai.app.data.Actor
import com.thirai.app.data.Dose
import com.thirai.app.data.DoseLog
import com.thirai.app.data.Freq
import com.thirai.app.data.Issue
import com.thirai.app.data.LogStatus
import com.thirai.app.data.Patient
import com.thirai.app.data.Slot
import com.thirai.app.imaging.Totem
import com.thirai.app.patient.DoseLockScreenActivity
import com.thirai.app.thirai
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId

data class DueDose(val log: DoseLog, val dose: Dose, val patient: Patient)

/**
 * The clock of the patient side. Every trigger (alarm, boot, time change, app start, a tick on a card) runs the same
 * [tick], which brings the log up to date with the wall clock and sets exactly one alarm for whatever comes next.
 */
class AlarmScheduler(context: Context) {
    private val app = context.applicationContext
    private val repo get() = app.thirai.repo
    private val db get() = repo.db
    private val state = app.getSharedPreferences("alarm", Context.MODE_PRIVATE)
    private val lock = Mutex()
    private val wallpaper = LockWallpaper(app)

    fun createChannel() {
        val ch = NotificationChannel(CHANNEL, "Dose card", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null); enableVibration(false); lockscreenVisibility = Notification.VISIBILITY_SECRET; setBypassDnd(true)
        }
        app.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    /** @param reshow bring waiting cards back even if they were already shown (after a reboot or a repeat). */
    suspend fun tick(reshow: Boolean = false) = lock.withLock {
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val active = db.doses().active()

        // 1. Fill in every occurrence since the last time we ran, including those that passed while the phone was off.
        for (d in active) {
            val since = now - 7 * DAY
            val known = db.logs().times(d.id, since).toHashSet()
            for (t in Schedule.occurrences(d.slot, d.freq, d.weekday, d.startAt, d.durationDays, since, now, zone)) if (t !in known) {
                val late = now - t >= Schedule.WINDOW_MS
                db.logs().insert(DoseLog(doseId = d.id, patientId = d.patientId, scheduledAt = t, status = if (late) LogStatus.MISSED else LogStatus.PENDING))
                if (late) onMissed(d, t)
            }
        }
        // 2. Close windows that have run out.
        for (l in db.logs().pending()) if (now - l.scheduledAt >= Schedule.WINDOW_MS && db.logs().close(l.id, LogStatus.MISSED, now) > 0)
            db.doses().get(l.doseId)?.let { onMissed(it, l.scheduledAt, l.simulated) }
        // A long course about to run out is raised once per dose; a refill visit sends new doses and starts again.
        for (d in active) if (!state.getBoolean("refill-${d.id}", false) && Refill.dueSoon(d.startAt, d.durationDays, now, zone)) {
            val p = db.patients().get(d.patientId) ?: continue
            state.edit().putBoolean("refill-${d.id}", true).apply()
            repo.raise(p, Issue.REFILL_DUE, d.drugName)
        }

        // 3. Show what is due.
        val due = due(now)
        val lastShown = minOf(state.getLong("shown", 0), now)
        val fresh = due.filter { it.log.scheduledAt > lastShown }
        val repeatDue = due.isNotEmpty() && now - state.getLong("rang", 0) >= Schedule.REPEAT_MS - 5000
        waiting = due.isNotEmpty()
        if (due.isEmpty()) stopShowing()
        else if (fresh.isNotEmpty() || reshow || repeatDue) {
            state.edit().putLong("shown", due.maxOf { it.log.scheduledAt }).putLong("rang", now).apply()
            show(due)
        }
        scheduleNext(active, now, zone)
    }

    suspend fun due(now: Long = System.currentTimeMillis()): List<DueDose> = db.logs().pending()
        .filter { it.scheduledAt <= now && now - it.scheduledAt < Schedule.WINDOW_MS }
        .mapNotNull { l ->
            val d = db.doses().get(l.doseId) ?: return@mapNotNull null
            DueDose(l, d, db.patients().get(l.patientId) ?: return@mapNotNull null)
        }

    suspend fun taken(due: DueDose) {
        if (db.logs().close(due.log.id, LogStatus.TAKEN, System.currentTimeMillis()) > 0) {
            repo.audit(Actor.PATIENT, "DOSE_TAKEN", "patient" to due.patient.id, "dose" to due.dose.drugName, "scheduledAt" to due.log.scheduledAt, "simulated" to due.log.simulated)
            db.attention().resolveAll(due.patient.id, Issue.MISSED_TWICE, System.currentTimeMillis())
        }
        val rest = due()
        // With nothing left to take, a full tick also replaces the repeat alarm with the next real dose.
        if (rest.isEmpty()) tick() else wallpaper.show(rest.first().dose.strip)
    }

    private suspend fun onMissed(d: Dose, at: Long, simulated: Boolean = false) {
        repo.audit(Actor.SYSTEM, "DOSE_MISSED", "patient" to d.patientId, "dose" to d.drugName, "scheduledAt" to at, "simulated" to simulated)
        repo.checkConsecutiveMisses(d, simulated)
    }

    private fun scheduleNext(active: List<Dose>, now: Long, zone: ZoneId) {
        val upcoming = active.mapNotNull { d ->
            val span = if (d.freq == Freq.WEEKLY) 8 * DAY else 2 * DAY
            Schedule.occurrences(d.slot, d.freq, d.weekday, d.startAt, d.durationDays, now + 1, now + span, zone).firstOrNull()
        }.toMutableList()
        nextPending?.takeIf { it > now }?.let { upcoming += it }
        if (waiting) upcoming += now + Schedule.REPEAT_MS
        val am = app.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(app, 1, Intent(app, DoseAlarmReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val at = upcoming.minOrNull()
        if (at == null) { am.cancel(pi); return }
        val open = PendingIntent.getActivity(app, 2, Intent(app, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setAlarmClock(AlarmManager.AlarmClockInfo(at, open), pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    private var nextPending: Long? = null
    private var waiting = false

    private suspend fun show(due: List<DueDose>) {
        val card = Intent(app, DoseLockScreenActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
        val pi = PendingIntent.getActivity(app, 3, card, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val small = RemoteViews(app.packageName, R.layout.notification_dose)
        repo.loadBitmap(due.first().dose.strip)?.let {
            val r = com.thirai.app.imaging.Layout
            val crop = android.graphics.Bitmap.createBitmap(it, r.LEFT.left.toInt(), r.LEFT.top.toInt(), (r.RIGHT.right - r.LEFT.left).toInt(), r.LEFT.height().toInt())
            small.setImageViewBitmap(R.id.strip, android.graphics.Bitmap.createScaledBitmap(crop, 480, 325, true))
        }
        val n = Notification.Builder(app, CHANNEL).setSmallIcon(R.drawable.ic_dose).setCategory(Notification.CATEGORY_ALARM)
            .setCustomContentView(small).setCustomHeadsUpContentView(small).setCustomBigContentView(small)
            .setVisibility(Notification.VISIBILITY_SECRET).setOngoing(true).setShowWhen(false)
            .setColor(Totem.of(due.first().patient.totem).argb).setContentIntent(pi).setFullScreenIntent(pi, true).build()
        val nm = app.getSystemService(NotificationManager::class.java)
        // Posting anew, rather than updating, is what makes Android raise the full-screen card again.
        nm.cancel(NOTE_ID)
        runCatching { nm.notify(NOTE_ID, n) }.onFailure { Log.w(TAG, "Notification blocked", it) }
        // Allowed only while THIRAI itself is on screen; otherwise Android ignores it and the full-screen intent does the job.
        runCatching { app.startActivity(card) }
        wallpaper.show(due.first().dose.strip)
        repo.audit(Actor.SYSTEM, "DOSE_SHOWN", "doses" to due.joinToString { it.dose.drugName }, "patient" to due.first().patient.id)
    }

    /** False when Android would swallow the dose card. Checked before anything is promised to the patient. */
    fun canShowCard(): Boolean {
        val nm = app.getSystemService(NotificationManager::class.java)
        return nm.areNotificationsEnabled() && (Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent())
    }

    fun dismissBanner() = app.getSystemService(NotificationManager::class.java).cancel(NOTE_ID)

    private fun stopShowing() {
        waiting = false
        dismissBanner()
        wallpaper.clear()
    }

    /** Stage control: puts a real pending dose [delayMs] ahead and lets the normal exact-alarm path deliver it. */
    suspend fun fireSoon(slot: Slot, delayMs: Long): Boolean {
        val patient = db.patients().all().firstOrNull { p -> db.doses().activeFor(p.id).any { it.slot == slot } } ?: return false
        val at = System.currentTimeMillis() + delayMs
        db.logs().clearSimulatedPending()
        db.doses().activeFor(patient.id).filter { it.slot == slot }.forEach {
            db.logs().insert(DoseLog(doseId = it.id, patientId = patient.id, scheduledAt = at, status = LogStatus.PENDING, simulated = true))
        }
        nextPending = at
        repo.audit(Actor.PHARMACIST, "DEMO_FIRE", "slot" to slot.name, "at" to at)
        tick()
        return true
    }

    /** Switches every patient's plan off on this phone. History and the audit log stay; [tick] then cancels the alarm. */
    suspend fun stopAll(): Int {
        val stopped = lock.withLock {
            db.logs().clearAllPending()
            nextPending = null
            db.doses().retireAll()
        }
        repo.audit(Actor.PHARMACIST, "ALL_DOSES_STOPPED", "medicines" to stopped)
        tick()
        return stopped
    }

    companion object {
        const val CHANNEL = "dose"
        private const val NOTE_ID = 7
        private const val DAY = 86_400_000L
        private const val TAG = "ThiraiAlarm"
    }
}
