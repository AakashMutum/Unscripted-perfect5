package com.thirai.app.safety

enum class Severity { AMBER, RED }
data class SafetyAlert(val severity: Severity, val lineIds: Set<String>, val en: String, val ta: String)

object SafetyEngine {
    /** Everything wrong with the plan right now. A RED alert always blocks Send. */
    fun check(lines: List<PlanLine>): List<SafetyAlert> {
        val out = mutableListOf<SafetyAlert>()
        for (l in lines) {
            val d = l.drug ?: continue
            if (d.status == DrugStatus.BANNED)
                out += SafetyAlert(Severity.RED, setOf(l.id), "${d.name} is banned. ${d.note}", "${d.name} தடை செய்யப்பட்ட மருந்து.")
            if (d.status == DrugStatus.NSQ && !l.batchChecked)
                out += SafetyAlert(
                    Severity.AMBER, setOf(l.id), "Quality alert on ${d.name}. Check the strip is not batch ${d.nsqBatches.joinToString(" or ")}.",
                    "${d.name}: தர எச்சரிக்கை. ${d.nsqBatches.joinToString(", ")} தொகுதி இல்லை என்று சரிபார்க்கவும்."
                )
        }
        lines.filter { it.drug?.status == DrugStatus.UNLISTED && !it.batchChecked }.groupBy { it.drug!!.id }.values.forEach { same ->
            val n = same.first().drug!!.name
            out += SafetyAlert(Severity.AMBER, same.map { it.id }.toSet(), "$n is not in the drug list. The app cannot check it for bans or quality alerts.",
                "$n பட்டியலில் இல்லை. தடை, தர எச்சரிக்கையைச் செயலியால் சரிபார்க்க முடியாது.")
        }
        for (i in lines.indices) for (j in i + 1 until lines.size) {
            val a = lines[i]; val b = lines[j]
            val da = a.drug ?: continue
            val db = b.drug ?: continue
            val shared = da.salts.intersect(db.salts.toSet())
            if (shared.isEmpty()) continue
            // "1-0-1" legitimately gives the same tablet in two slots. Same product written the same way is not a duplicate there.
            val samePrescription = da.id == db.id && a.slot != b.slot && a.rxText.trim().equals(b.rxText.trim(), true)
            if (samePrescription) continue
            val salt = shared.joinToString(" + ")
            out += SafetyAlert(
                Severity.RED, setOf(a.id, b.id),
                "Same medicine twice: ${a.rxText.ifBlank { da.name }} and ${b.rxText.ifBlank { db.name }} both contain $salt. Remove one.",
                "ஒரே மருந்து இரண்டு முறை: ${a.rxText.ifBlank { da.name }}, ${b.rxText.ifBlank { db.name }} ($salt). ஒன்றை நீக்கவும்."
            )
        }
        return out
    }
}
