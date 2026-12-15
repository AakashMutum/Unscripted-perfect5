package com.thirai.app.alarm

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * When a course of tablets runs out. A long course (blood pressure, diabetes) should be refilled before the last
 * day; a short course such as an antibiotic is meant to end, so it never asks for a refill.
 */
object Refill {
    /** Days before the end when the guardian and the pharmacist are told. */
    const val DUE_DAYS = 3
    /** Courses shorter than this are not refilled. */
    const val MIN_COURSE_DAYS = 14

    /** Whole calendar days from today until the day after the last dose; 0 on the day it runs out, negative after. */
    fun daysLeft(startAt: Long, durationDays: Int, now: Long, zone: ZoneId): Int {
        val start = Instant.ofEpochMilli(startAt).atZone(zone).toLocalDate()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return ChronoUnit.DAYS.between(today, start.plusDays(durationDays.toLong())).toInt()
    }

    fun dueSoon(startAt: Long, durationDays: Int, now: Long, zone: ZoneId): Boolean =
        durationDays >= MIN_COURSE_DAYS && daysLeft(startAt, durationDays, now, zone) in 0..DUE_DAYS
}
