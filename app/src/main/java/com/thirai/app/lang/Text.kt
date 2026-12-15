package com.thirai.app.lang

/**
 * Text in [lang]. English and Tamil are written side by side in the code so they cannot drift apart;
 * every other language comes from its file in assets/lang, falling back to English.
 * Plain Kotlin, so notifications, SMS and JVM tests use it too.
 */
fun trIn(lang: String, en: String, ta: String): String = when (lang) {
    Languages.ENGLISH -> en
    Languages.TAMIL -> ta
    else -> Languages.find(lang)?.translate(en) ?: en
}
