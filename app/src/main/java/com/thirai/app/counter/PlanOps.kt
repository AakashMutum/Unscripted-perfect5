package com.thirai.app.counter

import android.content.Context
import android.graphics.Bitmap
import com.thirai.app.lang.Language
import com.thirai.app.lang.Languages
import com.thirai.app.ai.GeminiException
import com.thirai.app.ai.GeminiService
import com.thirai.app.data.Actor
import com.thirai.app.data.Dose
import com.thirai.app.data.Issue
import com.thirai.app.data.Patient
import com.thirai.app.data.TeachBack
import com.thirai.app.imaging.ImageCompositor
import com.thirai.app.imaging.MirrorDecoder
import com.thirai.app.imaging.MirrorReading
import com.thirai.app.imaging.PillCutout
import com.thirai.app.imaging.StripSpec
import com.thirai.app.imaging.Totem
import com.thirai.app.safety.PlanLine
import com.thirai.app.thirai
import com.thirai.app.voice.VoiceLines
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The steps that turn a checked line into a picture, a voice and an alarm. Shared by the counter and the demo seeder. */
class PlanOps(private val context: Context) {
    private val app get() = context.thirai
    private val repo get() = app.repo

    /** Cuts the tablet out of an accepted photo. Any strip made from the old photo is thrown away. */
    suspend fun attachPhoto(line: PlanLine, crop: Bitmap, drawing: Boolean): PlanLine = withContext(Dispatchers.Default) {
        val cut = PillCutout.extract(crop)
        val changed = line.previousLook.isNotBlank() && !drawing && PillCutout.looksDifferent(line.previousLook, cut.look)
        line.copy(
            pillPhoto = repo.saveBitmap(cut.bitmap, "pill"), look = cut.look, photoIsDrawing = drawing, photoRough = !cut.clean,
            refillAlert = line.refillAlert || changed, strip = "", mirrorOk = null, mirrorReport = "",
            teachBack = if (changed) TeachBack.NOT_DONE else line.teachBack
        )
    }

    fun spec(line: PlanLine, totem: Totem, pill: Bitmap) =
        StripSpec(pill, line.badge, line.count!!, line.slot!!, line.meal!!, line.freq!!, line.weekday, totem)

    suspend fun renderStrip(line: PlanLine, totem: Totem): PlanLine = withContext(Dispatchers.Default) {
        val pill = repo.loadBitmap(line.pillPhoto) ?: return@withContext line
        line.copy(strip = repo.saveBitmap(ImageCompositor.render(spec(line, totem, pill)), "strip"), mirrorOk = null, mirrorReport = "")
    }

    /**
     * Blind check on the file that will really be sent. The on-device pixel reader always runs, and any difference it finds blocks.
     * Gemini, when reachable, gives a second opinion. A language model sometimes misreads a correct picture, so its objection
     * blocks only when a second model independently reports the same difference.
     * [png] can be swapped for a deliberately wrong picture to prove that the check bites.
     */
    suspend fun mirror(line: PlanLine, png: String = line.strip, deviceOnly: Boolean = false, lang: Language = Languages.tamil): PlanLine = withContext(Dispatchers.Default) {
        val image = repo.loadBitmap(png) ?: return@withContext line.copy(mirrorOk = false, mirrorReport = "No picture")
        val speech = VoiceLines.dose(line.meal!!, line.count!!, lang)
        fun MirrorReading.diff() = differences(line.badge, line.count, line.slot!!, line.meal, line.freq!!, line.weekday)
        val first = MirrorDecoder.read(image, speech)
        var engine = "On-device reader"
        var diff = first.diff()
        val notes = mutableListOf(first.toString())
        if (diff.isEmpty() && !deviceOnly && app.gemini.available) {
            var doubts: List<String>? = null
            var answers = 0
            for (reader in GeminiService.MIRROR_READERS) {
                val seen = try { app.gemini.mirror(image, speech, reader, lang.englishName) } catch (e: GeminiException) { notes += "$reader: no answer"; continue }
                notes += "$reader: $seen"
                engine = "On-device reader and $reader"
                val d = seen.diff()
                answers++
                doubts = doubts?.filter { it in d } ?: d
                if (doubts.isEmpty()) break
            }
            if (answers > 1) diff = doubts.orEmpty()
        }
        repo.audit(Actor.AI, "MIRROR_CHECK", "drug" to line.drug?.name, "engine" to engine, "match" to diff.isEmpty(), "saw" to notes.joinToString(" | "), "differences" to diff.joinToString("; "))
        line.copy(mirrorOk = diff.isEmpty(), mirrorEngine = engine, mirrorReport = diff.joinToString("\n"))
    }

    /** Stores the signed plan and starts the alarms. The caller has already checked every gate. */
    suspend fun send(patient: Patient, lines: List<PlanLine>, seconds: Int): Long = withContext(Dispatchers.Default) {
        val db = repo.db
        val pid = if (patient.id == 0L) db.patients().insert(patient) else patient.id.also { db.patients().update(patient) }
        val saved = patient.copy(id = pid)
        val now = System.currentTimeMillis()
        // Make every sound file before touching the old plan, so a refill never leaves the patient with no plan.
        val lang = Languages.get(patient.language)
        val issuer = app.accounts.current()?.takeIf { it.role == com.thirai.app.data.Role.PHARMACIST }?.id ?: 0L
        val clips = lines.map { app.voice.doseClip(it.meal!!, it.count!!, lang) }
        db.logs().clearPending(pid)
        db.doses().retire(pid)
        lines.forEachIndexed { i, l ->
            db.doses().insert(Dose(
                patientId = pid, rxText = l.rxText, drugId = l.drug!!.id, drugName = l.drug.name, genericSalt = l.drug.saltKey, doseCount = l.count!!,
                slot = l.slot!!, meal = l.meal!!, freq = l.freq!!, weekday = l.weekday, durationDays = l.days!!, badge = l.badge,
                pillPhoto = l.pillPhoto, strip = l.strip, voiceClip = clips[i].path, lookSignature = l.look, teachBack = l.teachBack,
                mirrorEngine = l.mirrorEngine, mirrorReport = l.mirrorReport, startAt = now, voiceNote = l.voiceNote, issuedBy = issuer
            ))
        }
        val at = System.currentTimeMillis()
        db.attention().resolveAll(pid, Issue.REFILL_GUARD, at)
        db.attention().resolveAll(pid, Issue.TEACH_BACK, at)
        db.attention().resolveAll(pid, Issue.REFILL_DUE, at)
        lines.filter { it.teachBack == TeachBack.VOICE_LED }.forEach { repo.raise(saved, Issue.TEACH_BACK, it.drug!!.name) }
        repo.audit(Actor.PHARMACIST, "PLAN_SENT", "patient" to pid, "lines" to lines.size, "seconds" to seconds, "language" to lang.code, "issuedBy" to issuer, "voice" to clips.map { it.source }.distinct().joinToString(),
            "plan" to lines.joinToString(" | ") { "${it.drug!!.name} x${it.count} ${it.slot} ${it.meal} ${it.freq} ${it.days}d" })
        app.scheduler.tick()
        pid
    }
}
