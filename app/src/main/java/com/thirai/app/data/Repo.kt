package com.thirai.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Small, shared data operations used by both the counter and the patient side. */
class Repo(context: Context) {
    private val app = context.applicationContext
    val db = ThiraiDb.get(app)

    suspend fun audit(actor: Actor, action: String, vararg data: Pair<String, Any?>) {
        val json = JSONObject()
        data.forEach { (k, v) -> json.put(k, v ?: JSONObject.NULL) }
        db.audit().insert(Audit(actor = actor, action = action, json = json.toString()))
    }

    suspend fun raise(patient: Patient, issue: Issue, detail: String, simulated: Boolean = false) {
        if (db.attention().openCount(patient.id, issue, detail) == 0)
            db.attention().insert(Attention(patientId = patient.id, patientName = patient.name, issue = issue, detail = detail, simulated = simulated))
        audit(Actor.SYSTEM, "ATTENTION_RAISED", "patient" to patient.id, "issue" to issue.name, "detail" to detail, "simulated" to simulated)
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
    var tamil: Boolean
        get() = sp.getBoolean("tamil", false)
        set(v) = sp.edit().putBoolean("tamil", v).apply()
    var pharmacistPhone: String
        get() = sp.getString("pharmacistPhone", "").orEmpty()
        set(v) = sp.edit().putString("pharmacistPhone", v.trim()).apply()
    val geminiKey: String get() = com.thirai.app.BuildConfig.GEMINI_API_KEY.trim()
    val elevenKey: String get() = com.thirai.app.BuildConfig.ELEVENLABS_API_KEY.trim()

    init { sp.edit().remove("geminiKey").remove("elevenKey").apply() }
}
