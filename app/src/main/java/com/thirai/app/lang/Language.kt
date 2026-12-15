package com.thirai.app.lang

import java.util.Locale

/**
 * Everything one language needs: the fixed dose sentences the patient hears, the questions, the locales for the
 * phone's voice and speech recogniser, and the counter's UI strings. One JSON file in assets/lang per language.
 */
data class Language(
    val code: String,
    val nativeName: String,
    /** One or two letters for the language switch. */
    val label: String,
    val englishName: String,
    val order: Int,
    val ttsLocale: Locale,
    val speechLocale: String,
    /** Dose sentence for a before-food tablet, with one %s for the count word. */
    val before: String,
    /** Dose sentence for an after-food tablet, with one %s for the count word. */
    val after: String,
    /** 0.5, 1, 1.5 and 2 to a word with a trailing space, or "" for a single tablet. */
    val countWords: Map<Float, String>,
    val question: String,
    val ateQuestion: String,
    val feelingQuestion: String,
    /** English UI string to its translation. Keys may hold Kotlin templates such as "Needs \$need". */
    val ui: Map<String, String>
) {
    private val placeholder = Regex("""\$\{[^}]*\}|\$[A-Za-z_][A-Za-z0-9_]*""")

    /**
     * Template keys compiled once: the English text becomes a pattern, each placeholder a captured value.
     * The most specific key is tried first, so "Refill in $left days" wins over the bare "$it days".
     */
    private val templates: List<Triple<Regex, List<String>, String>> by lazy {
        ui.filterKeys { placeholder.containsMatchIn(it) }.entries.sortedByDescending { placeholder.replace(it.key, "").length }.map { (en, out) ->
            val names = placeholder.findAll(en).map { it.value }.toList()
            val pattern = placeholder.split(en).joinToString("(.*?)") { Regex.escape(it) }
            Triple(Regex("^$pattern$", RegexOption.DOT_MATCHES_ALL), names, out)
        }
    }

    /** The translation of [en], or null when this language has none. */
    fun translate(en: String): String? {
        ui[en]?.let { return it }
        for ((re, names, out) in templates) {
            val m = re.matchEntire(en) ?: continue
            var s = out
            names.forEachIndexed { i, n -> s = s.replace(n, m.groupValues[i + 1]) }
            return s
        }
        return null
    }
}
