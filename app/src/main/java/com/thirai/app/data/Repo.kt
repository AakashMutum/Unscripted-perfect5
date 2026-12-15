package com.thirai.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.thirai.app.alarm.GuardianAlert
import com.thirai.app.alarm.GuardianSms
import com.thirai.app.thirai
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Small, shared data operations used by both the counter and the patient side. */
class Repo(context: Context) {
    private val app = context.applicationContext
    val db = ThiraiDb.get(app)

    /** People's actions carry the signed-in account. The patient, the AI and the system act on nobody's account. */
    suspend fun audit(actor: Actor, action: String, vararg data: Pair<String, Any?>) {
        val json = JSONObject()
        data.forEach { (k, v) -> json.put(k, v ?: JSONObject.NULL) }
        if (actor == Actor.PHARMACIST || actor == Actor.GUARDIAN) app.thirai.prefs.accountId.takeIf { it != 0L }?.let { json.put("account", it) }
        db.audit().insert(Audit(actor = actor, action = action, json = json.toString()))
    }

    suspend fun raise(patient: Patient, issue: Issue, detail: String, simulated: Boolean = false) {
        val fresh = db.attention().openCount(patient.id, issue, detail) == 0
        if (fresh) db.attention().insert(Attention(patientId = patient.id, patientName = patient.name, issue = issue, detail = detail, simulated = simulated))
        audit(Actor.SYSTEM, "ATTENTION_RAISED", "patient" to patient.id, "issue" to issue.name, "detail" to detail, "simulated" to simulated)
        if (!fresh || issue !in GuardianAlert.ISSUES) return
        db.accounts().guardianFor(patient.id)?.let {
            GuardianAlert.post(app, patient, issue, detail)
            audit(Actor.SYSTEM, "GUARDIAN_ALERTED", "patient" to patient.id, "guardian" to it.id, "issue" to issue.name)
        }
        // The caller may pass a partial patient; the number and language come from the saved one.
        val saved = db.patients().get(patient.id) ?: patient
        when (val r = GuardianSms.send(app, saved, issue, detail, simulated)) {
            is GuardianSms.Result.Sent -> audit(Actor.SYSTEM, "GUARDIAN_SMS_SENT", "patient" to saved.id, "issue" to issue.name, "parts" to r.parts, "simulated" to simulated)
            is GuardianSms.Result.Skipped -> audit(Actor.SYSTEM, "GUARDIAN_SMS_SKIPPED", "patient" to saved.id, "issue" to issue.name, "reason" to r.reason, "simulated" to simulated)
        }
    }

    /** Raises "two in a row" when the two latest finished occurrences of a dose were both missed. */
    suspend fun checkConsecutiveMisses(dose: Dose, simulated: Boolean = false): Boolean {
        val last = db.logs().lastFor(dose.id, 4).filter { it.status != LogStatus.PENDING }.take(2)
        if (last.size < 2 || last.any { it.status != LogStatus.MISSED }) return false
        val p = db.patients().get(dose.patientId) ?: return false
        raise(p, Issue.MISSED_TWICE, dose.drugName, simulated)
        return true
    }

    fun saveBitmap(bmp: Bitmap, prefix: String): String {
        val dir = File(app.filesDir, "img").apply { mkdirs() }
        val f = File(dir, "$prefix-${UUID.randomUUID()}.png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f.absolutePath
    }

    fun loadBitmap(path: String): Bitmap? = if (path.isBlank()) null else BitmapFactory.decodeFile(path)
}

/** App settings. Service keys come only from local.properties at build time and never appear in the app. */
class Prefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("thirai", Context.MODE_PRIVATE)
    /** The counter's language: "en", or a code from assets/lang. Older installs kept only a Tamil switch. */
    var uiLanguage: String
        get() = sp.getString("uiLanguage", null) ?: if (sp.getBoolean("tamil", false)) "ta" else "en"
        set(v) = sp.edit().putString("uiLanguage", v).apply()
    var pharmacistPhone: String
        get() = sp.getString("pharmacistPhone", "").orEmpty()
        set(v) = sp.edit().putString("pharmacistPhone", v.trim()).apply()
    /** The signed-in account, 0 when nobody is signed in. */
    var accountId: Long
        get() = sp.getLong("accountId", 0)
        set(v) = sp.edit().putLong("accountId", v).apply()
    var backgroundAt: Long
        get() = sp.getLong("backgroundAt", 0)
        set(v) = sp.edit().putLong("backgroundAt", v).apply()
    var pinLock: com.thirai.app.auth.PinLock
        get() = com.thirai.app.auth.PinLock(sp.getInt("pinFails", 0), sp.getLong("pinUntil", 0))
        set(v) = sp.edit().putInt("pinFails", v.fails).putLong("pinUntil", v.until).apply()
    val geminiKey: String get() = com.thirai.app.BuildConfig.GEMINI_API_KEY.trim()
    val elevenKey: String get() = com.thirai.app.BuildConfig.ELEVENLABS_API_KEY.trim()

    init { sp.edit().remove("geminiKey").remove("elevenKey").apply() }
}
