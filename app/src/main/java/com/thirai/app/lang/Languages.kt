package com.thirai.app.lang

import android.content.res.AssetManager
import org.json.JSONObject
import java.io.File
import java.util.Locale

/**
 * Every language in assets/lang, loaded once. Adding a language is adding one JSON file.
 * In JVM tests the same files are read from src/main/assets.
 */
object Languages {
    const val TAMIL = "ta"
    const val ENGLISH = "en"
    @Volatile private var loaded: Map<String, Language>? = null

    fun init(assets: AssetManager) {
        if (loaded != null) return
        load(assets.list("lang").orEmpty().filter { it.endsWith(".json") }.map { n -> assets.open("lang/$n").bufferedReader().use { it.readText() } })
    }

    fun load(jsons: List<String>) { loaded = jsons.map(::parse).associateBy { it.code } }

    private fun map(): Map<String, Language> = loaded ?: run {
        val files = File("src/main/assets/lang").listFiles { f -> f.name.endsWith(".json") }.orEmpty()
        load(files.map { it.readText() })
        loaded!!
    }

    fun all(): List<Language> = map().values.sortedBy { it.order }
    fun get(code: String?): Language = map()[code] ?: tamil
    fun find(code: String?): Language? = map()[code]
    val tamil: Language get() = map().getValue(TAMIL)

    fun parse(text: String): Language {
        val o = JSONObject(text)
        val cw = o.getJSONObject("countWords")
        val ui = o.optJSONObject("ui")
        return Language(
            code = o.getString("code"), nativeName = o.getString("nativeName"), label = o.optString("label", o.getString("nativeName").take(1)), englishName = o.getString("englishName"), order = o.optInt("order", 99),
            ttsLocale = Locale.forLanguageTag(o.getString("ttsLocale")), speechLocale = o.getString("speechLocale"),
            before = o.getString("before"), after = o.getString("after"),
            countWords = cw.keys().asSequence().associate { it.toFloat() to cw.getString(it) },
            question = o.getString("question"), ateQuestion = o.getString("ateQuestion"), feelingQuestion = o.getString("feelingQuestion"),
            ui = ui?.keys()?.asSequence()?.associateWith { ui.getString(it) }.orEmpty()
        )
    }
}
