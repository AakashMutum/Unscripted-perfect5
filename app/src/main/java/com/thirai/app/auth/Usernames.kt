package com.thirai.app.auth

/** Rules for usernames, kept pure so they can be tested on the JVM. */
object Usernames {
    private val ALLOWED = Regex("^[a-z0-9._]{3,20}$")

    enum class Problem { INVALID, TAKEN }

    /** What is stored and compared: trimmed and lowercase, so "Priya " and "priya" are the same person. */
    fun normalize(raw: String): String = raw.trim().lowercase()

    /** 3 to 20 letters, digits, dots or underscores, after [normalize]. */
    fun isValid(raw: String): Boolean = ALLOWED.matches(normalize(raw))

    /** Null when [raw] can be used; [taken] holds the usernames already on this phone. */
    fun problem(raw: String, taken: Collection<String>): Problem? = when {
        !isValid(raw) -> Problem.INVALID
        normalize(raw) in taken.map(::normalize) -> Problem.TAKEN
        else -> null
    }
}

/** Who the patient's red help button calls: the pharmacist who issued the plan, else the counter's saved number. */
object HelpCall {
    fun number(issuerPhone: String?, counterPhone: String): String? =
        listOfNotNull(issuerPhone, counterPhone).map { p -> p.filter { it.isDigit() || it == '+' } }.firstOrNull { it.count(Char::isDigit) >= 3 }
}

/** How the pharmacist who issued a plan is named to the guardian and on the week card. */
object Issuer {
    fun label(name: String, pharmacy: String, area: String): String = listOf(name, pharmacy, area).map(String::trim).filter(String::isNotEmpty).joinToString(", ")
}
