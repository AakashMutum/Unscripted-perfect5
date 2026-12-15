package com.thirai.app.safety

import com.thirai.app.data.Badge
import com.thirai.app.data.Freq
import com.thirai.app.data.Meal
import com.thirai.app.data.Slot
import com.thirai.app.data.TeachBack
import kotlin.math.ceil
import java.util.UUID

enum class Field { DRUG, COUNT, SLOT, MEAL, FREQ, DAYS }
enum class Flag { AMBER, RED }
data class FieldFlag(val flag: Flag, val en: String, val ta: String)

/** One line exactly as one Gemini read returned it. Null means the model could not read it. */
data class RxRead(
    val drugName: String?, val genericSalt: String?, val doseCount: Float?, val slot: Slot?, val meal: Meal?,
    val freq: Freq?, val weekday: Int?, val durationDays: Int?, val confidence: Double, val unclear: Set<String> = emptySet()
)

/** One line of the plan the pharmacist is signing. */
data class PlanLine(
    val id: String = UUID.randomUUID().toString(),
    val rxText: String = "",
    val drug: Drug? = null,
    val count: Float? = null,
    val slot: Slot? = null,
    val meal: Meal? = null,
    val freq: Freq? = null,
    val weekday: Int = 7,
    val days: Int? = null,
    val flags: Map<Field, FieldFlag> = emptyMap(),
    val signed: Boolean = false,
    val batchChecked: Boolean = false,
    val badge: Badge = Badge.BLUE_CIRCLE,
    val pillPhoto: String = "",
    val photoIsDrawing: Boolean = false,
    val photoRough: Boolean = false,
    val photoAttempts: Int = 0,
    val look: String = "",
    val previousLook: String = "",
    val refillAlert: Boolean = false,
    val strip: String = "",
    val mirrorOk: Boolean? = null,
    val mirrorEngine: String = "",
    val mirrorReport: String = "",
    val bagCount: Int? = null,
    val bagLookOk: Boolean? = null,
    val teachBack: TeachBack = TeachBack.NOT_DONE,
    /** Path of the pharmacist's own recorded note, or empty. */
    val voiceNote: String = ""
) {
    val complete get() = drug != null && count != null && slot != null && meal != null && freq != null && days != null

    /** Tablets the bag must hold. A weekly drug is taken once per week, not once per day. */
    val expectedTablets: Int?
        get() {
            val c = count ?: return null
            val d = days ?: return null
            val occasions = if (freq == Freq.WEEKLY) ceil(d / 7.0) else d.toDouble()
            return ceil(c * occasions).toInt()
        }

    /** Doses that look alike to the patient share one teach-back question. */
    val sceneType get() = "$meal|$count|$freq"
}

/** "1-1-1" is kept as one line per time of day, because each time has its own picture and alarm. The tablet itself is shared. */
object Times {
    fun sameTablet(a: PlanLine, b: PlanLine) = a.id == b.id || (a.drug != null && a.drug.id == b.drug?.id)

    /** [l] repeated for each chosen time. The first keeps its id so that the edited card stays in place. */
    fun expand(l: PlanLine, slots: Set<Slot>): List<PlanLine> =
        slots.sorted().mapIndexed { i, s -> l.copy(id = if (i == 0) l.id else UUID.randomUUID().toString(), slot = s) }.ifEmpty { listOf(l) }

    /** Tablets of this kind the bag must hold, over every time of day. */
    fun bagNeed(l: PlanLine, all: List<PlanLine>) = all.filter { it.complete && sameTablet(it, l) }.sumOf { it.expectedTablets ?: 0 }
}

object DualRead {
    private val AMBER_DIFF = FieldFlag(Flag.AMBER, "The two reads disagree", "இரண்டு வாசிப்பும் ஒத்துப்போகவில்லை")
    private val AMBER_LOW = FieldFlag(Flag.AMBER, "Low confidence", "உறுதி குறைவு")
    private val AMBER_MISSING = FieldFlag(Flag.AMBER, "Not written on the prescription", "சீட்டில் எழுதப்படவில்லை")
    private val RED_UNREAD = FieldFlag(Flag.RED, "Could not be read", "படிக்க முடியவில்லை")
    const val MIN_CONFIDENCE = 0.75

    /** Pairs the two independent reads line by line and flags everything the pharmacist must look at. */
    fun merge(a: List<RxRead>, b: List<RxRead>, catalog: DrugCatalog): List<PlanLine> {
        val rest = b.toMutableList()
        val pairs = a.map { x ->
            // Best partner, not first partner: "1-0-1" yields two lines with the same name.
            val y = rest.filter { sameDrug(x, it, catalog) }.maxByOrNull { (if (it.slot == x.slot) 2 else 0) + (if (it.meal == x.meal) 1 else 0) }
            if (y != null) rest.remove(y)
            x to y
        } + rest.map { null to it }
        return assignBadges(pairs.map { (x, y) -> line(x, y, catalog) })
    }

    private fun sameDrug(a: RxRead, b: RxRead, c: DrugCatalog): Boolean {
        val x = a.drugName ?: return false
        val y = b.drugName ?: return false
        if (x.equals(y, true)) return true
        val mx = c.match(x)?.drug
        return mx != null && mx.id == c.match(y)?.drug?.id
    }

    private fun line(x: RxRead?, y: RxRead?, catalog: DrugCatalog): PlanLine {
        val p = x ?: y!!
        val flags = mutableMapOf<Field, FieldFlag>()
        val lowLine = minOf(x?.confidence ?: 1.0, y?.confidence ?: 1.0) < MIN_CONFIDENCE
        val unclear = x?.unclear.orEmpty() + y?.unclear.orEmpty()
        fun <T> pick(f: Field, key: String, get: (RxRead) -> T?, mayBeMissing: Boolean = false): T? {
            val u = x?.let(get)
            val v = y?.let(get)
            val value = u ?: v
            when {
                // Not written at all is a question for the pharmacist; written but illegible is a hard stop.
                value == null -> flags[f] = if (mayBeMissing && key !in unclear) AMBER_MISSING else RED_UNREAD
                x == null || y == null || u != v -> flags[f] = AMBER_DIFF
                key in unclear || (lowLine && unclear.isEmpty()) -> flags[f] = AMBER_LOW
            }
            return value
        }

        val m = p.drugName?.let { catalog.match(it) } ?: y?.drugName?.let { catalog.match(it) }
        when {
            m == null -> flags[Field.DRUG] = if (p.drugName.isNullOrBlank()) RED_UNREAD else FieldFlag(
                Flag.RED, "Name or strength is not in the drug list. Choose it.", "பெயர் அல்லது அளவு பட்டியலில் இல்லை. தேர்ந்தெடுக்கவும்."
            )
            x == null || y == null -> flags[Field.DRUG] = FieldFlag(Flag.AMBER, "Only one of the two reads saw this line", "ஒரு வாசிப்பில் மட்டுமே இந்த வரி இருந்தது")
            !m.exact -> flags[Field.DRUG] = FieldFlag(Flag.AMBER, m.reason, "பட்டியலில் நெருங்கிய பெயர்")
            "drug_name" in unclear || (lowLine && unclear.isEmpty()) -> flags[Field.DRUG] = AMBER_LOW
        }
        return PlanLine(
            rxText = p.drugName.orEmpty(), drug = m?.drug,
            count = pick(Field.COUNT, "dose_count", { it.doseCount?.takeIf { c -> c in VALID_COUNTS } }),
            slot = pick(Field.SLOT, "time_slot", { it.slot }, true),
            // Silence about food is common and must never be guessed, so it blocks signing until someone chooses.
            meal = pick(Field.MEAL, "meal_relation", { it.meal }, true),
            freq = pick(Field.FREQ, "frequency", { it.freq }),
            weekday = p.weekday ?: 7,
            days = pick(Field.DAYS, "duration_days", { it.durationDays?.takeIf { d -> d in 1..365 } }, true),
            flags = flags
        )
    }

    val VALID_COUNTS = listOf(0.5f, 1f, 1.5f, 2f)

    /** Keeps badges unique across the plan while there are enough of them. Same drug keeps the same badge. */
    fun assignBadges(lines: List<PlanLine>): List<PlanLine> {
        val taken = linkedMapOf<String, Badge>()
        return lines.map { l ->
            val key = l.drug?.id ?: l.id
            val badge = taken.getOrPut(key) { Badge.entries.firstOrNull { it !in taken.values } ?: Badge.entries[taken.size % Badge.entries.size] }
            l.copy(badge = badge)
        }
    }
}
