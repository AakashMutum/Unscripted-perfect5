package com.thirai.app.alarm

/**
 * How an unanswered dose card grows louder. Every [ROUND_MS] without a tick the card rings again, one step louder
 * on the alarm stream and with a longer buzz, up to full volume. A dose nobody hears is a missed dose.
 */
object Escalation {
    const val ROUND_MS = 20_000L
    const val START = 0.65f
    const val STEP = 0.1f
    const val BUZZ_START_MS = 300L
    const val BUZZ_STEP_MS = 300L
    const val BUZZ_MAX_MS = 2_400L

    data class Level(val volume: Float, val vibrateMs: Long)

    /** Round 0 is the first ring. The volume is a fraction of the alarm stream's maximum. */
    fun level(round: Int): Level {
        val r = round.coerceAtLeast(0)
        return Level((START + STEP * r).coerceAtMost(1f), (BUZZ_START_MS + BUZZ_STEP_MS * r).coerceAtMost(BUZZ_MAX_MS))
    }

    /** The alarm-stream index for [level], never below what the phone is already set to. */
    fun volumeIndex(level: Level, current: Int, max: Int): Int = maxOf(current, Math.round(level.volume * max).coerceIn(0, max))
}
