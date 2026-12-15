package com.thirai.app.alarm

import com.thirai.app.data.Freq
import com.thirai.app.data.Slot
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Pure date arithmetic for dose times, kept apart from Android so it can be unit tested. */
object Schedule {
    /** After this the scene comes down and the dose counts as missed, so nobody takes a late double dose. */
    const val WINDOW_MS = 2 * 60 * 60 * 1000L
    /** While a dose is waiting the card comes back at this interval. */
    const val REPEAT_MS = 15 * 60 * 1000L

    fun occurrences(slot: Slot, freq: Freq, weekday: Int, startAt: Long, durationDays: Int, from: Long, to: Long, zone: ZoneId): List<Long> {
        val end = Instant.ofEpochMilli(startAt).atZone(zone).plusDays(durationDays.toLong()).toInstant().toEpochMilli()
        val lo = maxOf(from, startAt); val hi = minOf(to, end - 1)
        if (hi < lo) return emptyList()
        val out = mutableListOf<Long>()
        var d: LocalDate = Instant.ofEpochMilli(lo).atZone(zone).toLocalDate()
        val last = Instant.ofEpochMilli(hi).atZone(zone).toLocalDate()
        while (!d.isAfter(last)) {
            if (freq == Freq.DAILY || d.dayOfWeek.value == weekday) {
                val t = d.atTime(LocalTime.of(slot.hour, slot.minute)).atZone(zone).toInstant().toEpochMilli()
                if (t in lo..hi) out += t
            }
            d = d.plusDays(1)
        }
        return out
    }
}
