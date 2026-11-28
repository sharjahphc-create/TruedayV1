package com.elisha.trueday.app.domain.time

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Single injectable clock and time-zone abstraction used across TrueDay so no feature
 * calls LocalDate.now() or System.currentTimeMillis() directly.
 */
interface TrueDayClock {
    fun nowInstant(): Instant
    fun zoneId(): ZoneId

    fun nowEpochMs(): Long = nowInstant().toEpochMilli()

    fun nowZoned(): ZonedDateTime = ZonedDateTime.ofInstant(nowInstant(), zoneId())

    fun nowLocalDateTime(): LocalDateTime = nowZoned().toLocalDateTime()

    fun nowLocalTime(): LocalTime = nowLocalDateTime().toLocalTime()

    /**
     * Resolves TrueDay's logical "Today" given [dayStartHour] (0 = Midnight, default 4 = 4:00 AM).
     * Uses local wall-clock time minus [dayStartHour] hours so DST spring-forward and fall-back
     * nights always roll over at the user's chosen local clock hour (e.g., 4:00 AM).
     */
    fun currentLogicalDate(dayStartHour: Int = DEFAULT_DAY_START_HOUR): LocalDate =
        logicalDateFor(nowZoned(), dayStartHour)

    /**
     * Milliseconds remaining until the next logical day boundary in the active [zoneId].
     */
    fun millisUntilNextDayBoundary(dayStartHour: Int = DEFAULT_DAY_START_HOUR): Long =
        millisUntilNextDayBoundary(nowZoned(), dayStartHour)

    companion object {
        const val MIN_DAY_START_HOUR = 0
        const val MAX_DAY_START_HOUR = 8
        const val DEFAULT_DAY_START_HOUR = 4
        const val MIN_BOUNDARY_DELAY_MS = 1_000L

        fun clampDayStartHour(hour: Int): Int = hour.coerceIn(MIN_DAY_START_HOUR, MAX_DAY_START_HOUR)

        fun logicalDateFor(zonedDateTime: ZonedDateTime, dayStartHour: Int): LocalDate {
            val safeHour = clampDayStartHour(dayStartHour)
            return zonedDateTime.toLocalDateTime().minusHours(safeHour.toLong()).toLocalDate()
        }

        fun nextDayBoundary(zonedDateTime: ZonedDateTime, dayStartHour: Int): ZonedDateTime {
            val safeHour = clampDayStartHour(dayStartHour)
            val nextLogicalDay = logicalDateFor(zonedDateTime, safeHour).plusDays(1)
            return ZonedDateTime.of(nextLogicalDay, LocalTime.of(safeHour, 0), zonedDateTime.zone)
        }

        fun millisUntilNextDayBoundary(zonedDateTime: ZonedDateTime, dayStartHour: Int): Long {
            val nextBoundary = nextDayBoundary(zonedDateTime, dayStartHour)
            return Duration.between(zonedDateTime, nextBoundary).toMillis().coerceAtLeast(MIN_BOUNDARY_DELAY_MS)
        }

        fun formatDayStartHour(hour: Int): String {
            val safe = clampDayStartHour(hour)
            return when (safe) {
                0 -> "12:00 AM (Midnight)"
                else -> "$safe:00 AM"
            }
        }

        fun formatDayStartHourCompact(hour: Int): String {
            val safe = clampDayStartHour(hour)
            return when (safe) {
                0 -> "12:00 AM"
                else -> "$safe:00 AM"
            }
        }
    }
}

/**
 * Production clock reading live UTC instant and live system default time zone on every call,
 * so OS time-zone or manual clock changes take effect immediately without restarting the app.
 */
class SystemTrueDayClock : TrueDayClock {
    override fun nowInstant(): Instant = Clock.systemUTC().instant()
    override fun zoneId(): ZoneId = ZoneId.systemDefault()
}

/**
 * Controllable clock for deterministic time-boundary, DST, time-zone, leap-day, and repeat tests.
 */
class MutableTrueDayClock(
    private var currentInstant: Instant,
    private var currentZone: ZoneId
) : TrueDayClock {
    override fun nowInstant(): Instant = currentInstant
    override fun zoneId(): ZoneId = currentZone

    fun set(instant: Instant, zone: ZoneId = currentZone) {
        currentInstant = instant
        currentZone = zone
    }

    fun setLocal(localDateTime: LocalDateTime, zone: ZoneId = currentZone) {
        currentZone = zone
        currentInstant = localDateTime.atZone(zone).toInstant()
    }

    fun setZone(zone: ZoneId) {
        currentZone = zone
    }

    fun advance(duration: Duration) {
        currentInstant = currentInstant.plus(duration)
    }
}

/**
 * Keeps the user's viewed date sensible whenever the logical "Today" changes:
 * - If the user was viewing the previous Today, advance selectedDate to the new Today.
 * - If the user was browsing another date (e.g., tomorrow or next week), preserve that date.
 */
object DayBoundaryPolicy {
    fun reconcileSelectedDate(
        currentSelectedDate: LocalDate,
        previousTodayDate: LocalDate,
        newTodayDate: LocalDate
    ): LocalDate {
        return if (currentSelectedDate == previousTodayDate) {
            newTodayDate
        } else {
            currentSelectedDate
        }
    }
}
