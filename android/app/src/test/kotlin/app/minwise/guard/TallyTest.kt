package app.minwise.guard

import app.minwise.guard.Use.Kind.ALL_GONE
import app.minwise.guard.Use.Kind.GONE
import app.minwise.guard.Use.Kind.SHOWN
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class TallyTest {
    private val day = LocalDate.of(2026, 12, 26)
    private val start = day.toEpochDay() * 86_400_000L

    private fun count(until: Long, vararg log: Use) = tally(log.asSequence(), start + until, ZoneOffset.UTC)
    private fun at(second: Long, kind: Use.Kind, screen: String? = null) = Use(start + second * 1000, kind, if (kind == ALL_GONE) null else "x", screen)

    @Test
    fun screensOfOneAppOverlapWithoutCountingTwice() = assertEquals(
        mapOf(day to mapOf("x" to 30)),
        count(99_000, at(0, SHOWN, "a"), at(10, SHOWN, "b"), at(11, GONE, "a"), at(30, GONE, "b"), at(31, GONE, "b")),
    )

    @Test
    fun theScreenGoingOffEndsTheCount() =
        assertEquals(mapOf(day to mapOf("x" to 20)), count(99_000, at(0, SHOWN), at(20, ALL_GONE), at(60, GONE)))

    @Test
    fun midnightSplitsTheCount() = assertEquals(
        mapOf(day to mapOf("x" to 60), day.plusDays(1) to mapOf("x" to 40)),
        count(200_000_000, at(86_340, SHOWN), at(86_440, GONE)),
    )

    @Test
    fun whatIsStillOpenCountsUpToNow() = assertEquals(mapOf(day to mapOf("x" to 5)), count(15_000, at(10, SHOWN)))
}
