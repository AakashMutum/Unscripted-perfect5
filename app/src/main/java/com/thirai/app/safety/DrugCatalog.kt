package com.thirai.app.safety

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.max

enum class DrugStatus { OK, BANNED, NSQ, UNLISTED }
enum class PillShape { ROUND, OBLONG, CAPSULE, SOFTGEL }

data class Drug(
    val id: String, val name: String, val salts: List<String>, val strength: Double, val aliases: List<String>,
    val colour: String, val shape: PillShape, val status: DrugStatus, val note: String, val nsqBatches: List<String>
) {
    val saltKey: String get() = salts.sorted().joinToString("+")
}

/** exact = the written name is a known alias and the strength agrees; anything less must be confirmed. */
data class DrugMatch(val drug: Drug, val exact: Boolean, val score: Double, val reason: String)

class DrugCatalog(val drugs: List<Drug>) {
    private val byId = drugs.associateBy { it.id }
    fun get(id: String): Drug? = byId[id] ?: if (id.startsWith(CUSTOM)) unlisted(id.removePrefix(CUSTOM)) else null

    /**
     * A medicine typed in because the list does not have it. If only the strength is new, it keeps the known salts and
     * any ban, so the duplicate and banned checks still work. Otherwise the pharmacist has to vouch for it.
     */
    fun unlisted(written: String): Drug {
        val text = written.trim().replace(Regex("\\s+"), " ")
        val (name, strength) = parse(text)
        val known = drugs.filter { nameScore(it, name) >= 0.999 }.let { m -> m.firstOrNull { it.status == DrugStatus.BANNED } ?: m.firstOrNull() }
        return Drug(CUSTOM + text, text.replaceFirstChar(Char::uppercase), known?.salts ?: listOf(name.ifBlank { text.lowercase() }), strength ?: 0.0,
            listOf(name), known?.colour ?: "#F4F2EC", known?.shape ?: PillShape.ROUND,
            if (known?.status == DrugStatus.BANNED) DrugStatus.BANNED else DrugStatus.UNLISTED, if (known?.status == DrugStatus.BANNED) known.note else "", emptyList())
    }

    fun search(query: String): List<Drug> {
        if (query.isBlank()) return drugs
        val (name, strength) = parse(query)
        // While a name is still being typed, the start of any word in it counts as a hit.
        fun typed(d: Drug) = name.length >= 2 && (d.aliases + d.name.lowercase()).any { a -> a.startsWith(name) || a.contains(" $name") }
        return drugs.map { it to maxOf(nameScore(it, name), if (typed(it)) 0.9 else 0.0) + if (strength != null && same(strength, it.strength)) 0.15 else 0.0 }
            .filter { it.second > 0.55 }.sortedByDescending { it.second }.map { it.first }
    }

    /**
     * Maps handwriting such as "T. Glimi 1" to a catalogue drug. A strength that disagrees never matches:
     * the wrong strength of the right drug is a medication error, so the line goes to the pharmacist instead.
     */
    fun match(written: String): DrugMatch? {
        val (name, strength) = parse(written)
        if (name.isBlank()) return null
        val ranked = drugs.map { it to nameScore(it, name) }.filter { it.second >= 0.8 }.sortedByDescending { it.second }
        if (ranked.isEmpty()) return null
        if (strength == null) {
            val top = ranked.first()
            return DrugMatch(top.first, false, top.second, "Strength is not written")
        }
        val right = ranked.filter { same(it.first.strength, strength) }
        val top = right.firstOrNull() ?: return null
        if (top.second < ranked.first().second - 0.08) return null
        val rival = right.firstOrNull { it.first.saltKey != top.first.saltKey }
        if (rival != null && top.second - rival.second < 0.05) return null
        val exact = top.second >= 0.999
        return DrugMatch(top.first, exact, top.second, if (exact) "" else "Closest name in the drug list")
    }

    private fun nameScore(d: Drug, q: String): Double {
        val own = d.name.lowercase().substringBefore(" ")
        return (d.aliases + own.takeIf { d.salts.size == 1 }).filterNotNull().maxOf { similarity(it, q) }
    }

    /** Splits "Cap. D3 60K" into ("d3", 60000). */
    internal fun parse(raw: String): Pair<String, Double?> {
        var s = raw.lowercase().replace(Regex("(\\d),(?=\\d{2,3})"), "$1")
        s = s.replace(Regex("^\\s*(tablet|tab|capsule|cap|t|c)\\b[.\\s]*"), "")
        s = s.replace(Regex("[^a-z0-9. ]"), " ").replace(Regex("\\s+"), " ").trim()
        if (drugs.any { s in it.aliases }) return s to null
        val m = Regex("^(.+?)\\s+(\\d+(?:\\.\\d+)?)\\s*(k)?\\s*(mg|mcg|iu|g)?\\b\\s*(.*)$").find(s)
            ?: Regex("^([a-z ]+?)(\\d+(?:\\.\\d+)?)\\s*(k)?\\s*(mg|mcg|iu|g)?\\b\\s*(.*)$").find(s)
            ?: return s.trim('.', ' ') to null
        val n = m.groupValues[2].toDouble() * (if (m.groupValues[3] == "k") 1000 else 1) * (if (m.groupValues[4] == "g") 1000 else 1)
        return m.groupValues[1].trim('.', ' ') to n
    }

    private fun same(a: Double, b: Double) = abs(a - b) < 0.001

    private fun similarity(a: String, b: String): Double {
        if (a == b) return 1.0
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]; dp[0] = i
            for (j in 1..b.length) {
                val t = dp[j]
                dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = t
            }
        }
        return 1.0 - dp[b.length].toDouble() / max(a.length, b.length)
    }

    companion object {
        private const val CUSTOM = "custom:"
        fun fromJson(text: String): DrugCatalog {
            val arr = JSONObject(text).getJSONArray("drugs")
            fun JSONArray.strings() = List(length()) { getString(it) }
            return DrugCatalog(List(arr.length()) {
                val o = arr.getJSONObject(it)
                Drug(
                    o.getString("id"), o.getString("name"), o.getJSONArray("salts").strings(), o.getDouble("strength"),
                    o.getJSONArray("aliases").strings(), o.getString("color"), PillShape.valueOf(o.getString("shape")),
                    DrugStatus.valueOf(o.getString("status")), o.getString("note"), o.getJSONArray("nsqBatches").strings()
                )
            })
        }
    }
}
