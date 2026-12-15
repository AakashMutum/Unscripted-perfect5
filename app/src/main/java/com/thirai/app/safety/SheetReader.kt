package com.thirai.app.safety

import com.thirai.app.data.Freq
import com.thirai.app.data.Meal
import com.thirai.app.data.Slot
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Turns the first sheet of a pharmacist's .xlsx or .csv into reads, exactly like one photo read.
 * Blank cells become null (amber), cells with text that cannot be understood go into [RxRead.unclear] (red).
 * Food timing is never guessed.
 */
object SheetReader {
    private const val MAX_ENTRY = 5 * 1024 * 1024

    fun read(fileName: String, bytes: ByteArray): List<RxRead> =
        toReads(if (fileName.lowercase().endsWith(".csv")) csvRows(String(bytes, Charsets.UTF_8)) else xlsxRows(bytes))

    // ---- Rows to reads -------------------------------------------------------------------------------------------

    private val ALIASES = mapOf(
        "medicine" to listOf("medicine", "medicine name", "drug", "drug name", "name", "tablet"),
        "dose" to listOf("dose", "tablets", "tablets per time", "count", "qty"),
        "timing" to listOf("timing", "pattern", "schedule", "when"),
        "morning" to listOf("morning"),
        "afternoon" to listOf("afternoon", "noon", "lunch"),
        "night" to listOf("night", "evening", "bedtime"),
        "food" to listOf("food", "meal", "before/after food", "food timing"),
        "frequency" to listOf("frequency", "freq", "how often"),
        "weekday" to listOf("weekday", "day", "day of week"),
        "days" to listOf("days", "duration", "duration days", "for days")
    )

    fun toReads(rows: List<List<String>>): List<RxRead> {
        val h = rows.take(5).indexOfFirst { r -> r.any { c -> norm(c) in ALIASES.getValue("medicine") } }
        if (h < 0) return emptyList()
        val col = ALIASES.mapValues { (_, names) -> rows[h].indexOfFirst { norm(it) in names } }
        return rows.drop(h + 1).flatMap { r ->
            fun cell(k: String) = col.getValue(k).takeIf { it >= 0 }?.let { r.getOrNull(it) }?.trim().orEmpty()
            if (r.all { it.isBlank() }) return@flatMap emptyList()
            row(cell("medicine"), cell("dose"), cell("timing"), cell("morning"), cell("afternoon"), cell("night"), cell("food"), cell("frequency"), cell("weekday"), cell("days"))
        }
    }

    private fun norm(s: String) = s.trim().lowercase().replace(Regex("\\s+"), " ")

    private fun row(name: String, dose: String, timing: String, m: String, a: String, n: String, food: String, freqText: String, dayText: String, daysText: String): List<RxRead> {
        val unclear = mutableSetOf<String>()
        val doseCol = if (dose.isBlank()) null else count(dose).also { if (it == null) unclear += "dose_count" }
        // Times of day: a 1-0-1 pattern, or one column per time.
        val slots: List<Pair<Slot, Float?>>? = when {
            timing.isNotBlank() -> pattern(timing).also { if (it == null) unclear += "time_slot" }
            listOf(m, a, n).any { it.isNotBlank() } -> listOf(Slot.MORNING to m, Slot.AFTERNOON to a, Slot.NIGHT to n).mapNotNull { (s, v) -> mark(v)?.let { s to it } }
            else -> null
        }
        val meal = when {
            food.isBlank() -> null
            Regex("before|empty|\\bac\\b").containsMatchIn(food.lowercase()) -> Meal.BEFORE_FOOD
            Regex("after|with|\\bpc\\b").containsMatchIn(food.lowercase()) -> Meal.AFTER_FOOD
            else -> null.also { unclear += "meal_relation" }
        }
        val weekday = if (dayText.isBlank()) null else weekday(dayText).also { if (it == null) unclear += "frequency" }
        val freq = when {
            freqText.isBlank() && dayText.isBlank() && slots != null -> Freq.DAILY
            freqText.isBlank() -> null.also { if (dayText.isNotBlank()) unclear += "frequency" }
            freqText.lowercase().contains("week") -> Freq.WEEKLY.also { if (weekday == null) unclear += "frequency" }
            Regex("daily|every ?day|od|bd|tds").containsMatchIn(freqText.lowercase()) -> Freq.DAILY
            else -> null.also { unclear += "frequency" }
        }
        val days = if (daysText.isBlank()) null else duration(daysText).also { if (it == null) unclear += "duration_days" }
        // An unreadable dose cell is never replaced by the number in the timing pattern.
        fun read(slot: Slot?, c: Float?) = RxRead(name, null, if ("dose_count" in unclear) null else doseCol ?: c, slot, meal, freq, weekday, days, 1.0, unclear.toSet())
        return if (slots.isNullOrEmpty()) listOf(read(null, if (doseCol == null && dose.isBlank()) null else doseCol)) else slots.map { (s, c) -> read(s, c) }
    }

    /** "1", "0.5", "1/2", "½", "1½" -> tablets. Anything else is null. */
    fun count(s: String): Float? {
        val t = s.trim().lowercase().removeSuffix("tablets").removeSuffix("tablet").trim().replace("½", ".5").replace("1/2", "0.5").replace(" .5", ".5")
        val v = (if (t.startsWith(".")) "0$t" else t).toFloatOrNull() ?: return null
        return v.takeIf { it in DualRead.VALID_COUNTS }
    }

    /** "1-0-1" or "0-0-1/2": one entry per time of day that is not zero, with its count. */
    fun pattern(s: String): List<Pair<Slot, Float?>>? {
        val parts = s.trim().split('-', '–').map { it.trim() }
        if (parts.size != 3) return null
        val out = mutableListOf<Pair<Slot, Float?>>()
        for ((i, p) in parts.withIndex()) {
            if (p == "0") continue
            val c = count(p) ?: return null
            out += Slot.entries[i] to c
        }
        return out.ifEmpty { null }
    }

    private fun mark(v: String): Float? {
        val t = v.trim().lowercase()
        if (t.isBlank() || t == "0" || t == "no" || t == "n" || t == "-") return null
        if (t in setOf("yes", "y", "x", "✓", "✔")) return 1f
        return count(t)
    }

    private val DAYS = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")
    fun weekday(s: String): Int? {
        val t = s.trim().lowercase()
        t.toIntOrNull()?.let { return it.takeIf { d -> d in 1..7 } }
        return DAYS.indexOfFirst { t.startsWith(it) }.takeIf { it >= 0 }?.plus(1)
    }

    fun duration(s: String): Int? {
        val t = s.trim().lowercase()
        val n = Regex("^(\\d+)").find(t)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        val rest = t.drop(n.toString().length).trim()
        val d = when { rest.isEmpty() || rest.startsWith("d") -> n; rest.startsWith("w") -> n * 7; else -> return null }
        return d.takeIf { it in 1..365 }
    }

    // ---- CSV -----------------------------------------------------------------------------------------------------

    fun csvRows(text: String): List<List<String>> {
        val src = text.removePrefix("﻿")
        val firstLine = src.lineSequence().firstOrNull().orEmpty()
        val sep = if (firstLine.count { it == ';' } > firstLine.count { it == ',' }) ';' else ','
        val rows = mutableListOf<List<String>>(); var row = mutableListOf<String>(); val f = StringBuilder()
        var quoted = false; var i = 0
        while (i < src.length) {
            val c = src[i]
            when {
                quoted && c == '"' && src.getOrNull(i + 1) == '"' -> { f.append('"'); i++ }
                c == '"' -> quoted = !quoted
                !quoted && c == sep -> { row += f.toString(); f.clear() }
                !quoted && (c == '\n' || c == '\r') -> {
                    if (c == '\r' && src.getOrNull(i + 1) == '\n') i++
                    row += f.toString(); f.clear(); rows += row; row = mutableListOf()
                }
                else -> f.append(c)
            }
            i++
        }
        if (f.isNotEmpty() || row.isNotEmpty()) { row += f.toString(); rows += row }
        return rows
    }

    // ---- XLSX ----------------------------------------------------------------------------------------------------

    fun xlsxRows(bytes: ByteArray): List<List<String>> {
        val files = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (e.name.startsWith("xl/") && e.name.endsWith(".xml") || e.name.endsWith(".rels")) {
                    val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(8192); var total = 0
                    while (true) { val n = z.read(buf); if (n < 0) break; total += n; require(total <= MAX_ENTRY) { "Sheet too large" }; out.write(buf, 0, n) }
                    files[e.name] = out.toByteArray()
                }
            }
        }
        val shared = files["xl/sharedStrings.xml"]?.let { xml(it) }?.let { d ->
            d.getElementsByTagNameNS("*", "si").let { l -> (0 until l.length).map { i -> texts(l.item(i) as Element) } }
        }.orEmpty()
        val sheet = firstSheet(files) ?: return emptyList()
        val rows = sortedMapOf<Int, MutableMap<Int, String>>()
        val cells = xml(sheet).getElementsByTagNameNS("*", "c")
        for (i in 0 until cells.length) {
            val c = cells.item(i) as Element
            val ref = c.getAttribute("r")
            val colLetters = ref.takeWhile { it.isLetter() }
            val r = ref.drop(colLetters.length).toIntOrNull() ?: continue
            val col = colLetters.fold(0) { a, ch -> a * 26 + (ch.uppercaseChar() - 'A' + 1) } - 1
            val v = c.getElementsByTagNameNS("*", "v").item(0)?.textContent
            val value = when (c.getAttribute("t")) {
                "s" -> v?.toIntOrNull()?.let { shared.getOrNull(it) }
                "inlineStr" -> c.getElementsByTagNameNS("*", "is").item(0)?.let { texts(it as Element) }
                else -> v?.let { if (it.endsWith(".0")) it.dropLast(2) else it }
            }.orEmpty()
            rows.getOrPut(r) { mutableMapOf() }[col] = value
        }
        return rows.values.map { m -> (0..(m.keys.maxOrNull() ?: -1)).map { m[it].orEmpty() } }
    }

    private fun firstSheet(files: Map<String, ByteArray>): ByteArray? {
        runCatching {
            val wb = xml(files.getValue("xl/workbook.xml"))
            val id = (wb.getElementsByTagNameNS("*", "sheet").item(0) as Element).attributes.let { a -> (0 until a.length).map { a.item(it) }.first { it.localName == "id" }.nodeValue }
            val rels = xml(files.getValue("xl/_rels/workbook.xml.rels")).getElementsByTagNameNS("*", "Relationship")
            val target = (0 until rels.length).map { rels.item(it) as Element }.first { it.getAttribute("Id") == id }.getAttribute("Target")
            val path = if (target.startsWith("/")) target.drop(1) else "xl/$target"
            return files[path]
        }
        return files.keys.filter { it.startsWith("xl/worksheets/sheet") }.minOrNull()?.let { files[it] }
    }

    /** Text of every <t> in a shared or inline string, leaving out phonetic hints. */
    private fun texts(e: Element): String {
        val l = e.getElementsByTagNameNS("*", "t")
        return (0 until l.length).map { l.item(it) }.filter { it.parentNode?.localName != "rPh" }.joinToString("") { it.textContent }
    }

    private fun xml(b: ByteArray) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true; isExpandEntityReferences = false
        runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
    }.newDocumentBuilder().parse(ByteArrayInputStream(b))
}
