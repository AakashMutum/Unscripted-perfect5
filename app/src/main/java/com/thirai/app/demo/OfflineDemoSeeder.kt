package com.thirai.app.demo

import android.content.Context
import android.graphics.Bitmap
import com.thirai.app.data.DoseLog
import com.thirai.app.data.Freq
import com.thirai.app.data.Issue
import com.thirai.app.data.LogStatus
import com.thirai.app.data.Meal
import com.thirai.app.data.Patient
import com.thirai.app.data.Slot
import com.thirai.app.data.TeachBack
import com.thirai.app.imaging.PillRenderer
import com.thirai.app.imaging.QualityGate
import com.thirai.app.imaging.Totem
import com.thirai.app.safety.DualRead
import com.thirai.app.safety.PlanLine
import com.thirai.app.safety.RxRead
import com.thirai.app.thirai
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Stage data that works in airplane mode. The two "reads" below are recorded, not live, and the counter says so.
 * Everything after them (merging, safety, cut-out, strips, Mirror Check, alarms) is the real code.
 */
class OfflineDemoSeeder(private val context: Context) {
    private val app get() = context.thirai

    fun patient() = Patient(name = "Lakshmi (demo)", totem = 0, isDemo = true)
    /** Prefilled so the stage run reaches Send without typing. The phone number stays optional. */
    fun guardianName() = "Ravi (demo guardian)"
    fun prescription(): Bitmap = PillRenderer.demoPrescription(listOf("T. Glimi 1    1-0-0   AC   x30d", "T. Telma 40    0-0-1   x30d", "T. Metoprolol 25    0-0-1/2   x30d", "Cap. D3 60K    Sun   PC   x8wk"))

    private fun read(second: Boolean) = listOf(
        RxRead("T. Glimi 1", "Glimepiride", 1f, Slot.MORNING, Meal.BEFORE_FOOD, Freq.DAILY, null, 30, 0.96),
        RxRead("T. Telma 40", "Telmisartan", 1f, Slot.NIGHT, null, Freq.DAILY, null, 30, 0.95),
        RxRead("T. Metoprolol 25", "Metoprolol", if (second) 1f else 0.5f, Slot.NIGHT, null, Freq.DAILY, null, 30, 0.88),
        RxRead("Cap. D3 60K", "Cholecalciferol", 1f, null, Meal.AFTER_FOOD, Freq.WEEKLY, 7, 56, 0.93)
    )

    fun mergedPlan(): List<PlanLine> = DualRead.merge(read(false), read(true), app.catalog)

    /** Puts the drawn tablet through the same gate and cut-out as a camera photo. */
    suspend fun photograph(line: PlanLine, changedLook: Boolean = false): PlanLine {
        val drug = line.drug ?: return line
        return app.ops.attachPhoto(line, QualityGate.reticleCrop(frame(PillRenderer.photo(drug, changedLook))), drawing = true)
    }

    /** The drawn photo fills the reticle area exactly, so widen it to a full camera frame first. */
    private fun frame(photo: Bitmap): Bitmap {
        val side = (photo.width / (QualityGate.RETICLE * 1.2f)).toInt()
        val out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(out)
        c.drawColor(photo.getPixel(4, 4))
        c.drawBitmap(photo, (side - photo.width) / 2f, (side - photo.height) / 2f, null)
        return out
    }

    /** Shortcut used by the stage buttons when nothing has been sent yet: a finished demo plan, already at home. */
    suspend fun ensureActive(): Patient {
        app.repo.db.patients().all().firstOrNull { it.isDemo && app.repo.db.doses().activeFor(it.id).isNotEmpty() }?.let { return it }
        val p = patient()
        val lines = mergedPlan().map { l ->
            val filled = l.copy(meal = l.meal ?: Meal.AFTER_FOOD, slot = l.slot ?: Slot.AFTERNOON, flags = emptyMap(), signed = true, teachBack = TeachBack.PASSED)
            app.ops.mirror(app.ops.renderStrip(photograph(filled), Totem.of(p.totem)), deviceOnly = true)
        }
        check(lines.all { it.mirrorOk == true }) { "Demo plan failed Mirror Check" }
        val id = app.ops.send(p, lines, 0)
        return p.copy(id = id)
    }

    /** A believable week ending in two missed night doses in a row. All rows are marked simulated. */
    suspend fun simulateTwoMisses(): Patient {
        val p = ensureActive()
        val db = app.repo.db
        val doses = db.doses().activeFor(p.id)
        val target = doses.firstOrNull { it.drugId.startsWith("metoprolol") } ?: doses.first { it.freq == Freq.DAILY }
        val zone = ZoneId.systemDefault(); val now = System.currentTimeMillis()
        for (d in doses) {
            val past = (0L..7L).map { LocalDate.now(zone).minusDays(it) }
                .filter { d.freq == Freq.DAILY || it.dayOfWeek.value == d.weekday }
                .map { it.atTime(LocalTime.of(d.slot.hour, d.slot.minute)).atZone(zone).toInstant().toEpochMilli() }.filter { it < now }
            past.forEachIndexed { i, t ->
                val missed = d.id == target.id && i < 2
                db.logs().insert(DoseLog(doseId = d.id, patientId = p.id, scheduledAt = t, status = if (missed) LogStatus.MISSED else LogStatus.TAKEN, simulated = true))
            }
        }
        app.repo.raise(p, Issue.MISSED_TWICE, target.drugName, simulated = true)
        return p
    }
}
