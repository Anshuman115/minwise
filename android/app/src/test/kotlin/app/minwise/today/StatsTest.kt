package app.minwise.today

import app.minwise.data.AppData
import app.minwise.engine.Rule
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsTest {
    private val today = LocalDate.of(2026, 12, 26)
    private fun used(vararg minutes: Int) = AppData(
        goalMin = 30, rules = listOf(Rule("r", targets = listOf("com.reddit.frontpage"))),
        days = minutes.withIndex().associate { (back, m) -> today.minusDays(back.toLong()).toString() to mapOf("com.reddit.frontpage" to m * 60, "gone" to 9999) },
    )

    @Test
    fun daysInARowStopAtTheFirstDayOver() {
        assertEquals(2, used(10, 30, 31, 5).daysWithinGoal(today))
        assertEquals(4, used(10, 30, 0, 5).daysWithinGoal(today))
        assertEquals(0, used(99, 1).daysWithinGoal(today))
        assertEquals(0, AppData().daysWithinGoal(today))
    }

    @Test
    fun theWeekIsComparedOnFullDays() {
        val two = used(500, *IntArray(7) { 20 }, *IntArray(7) { 50 })
        val text = two.comparison(today)
        assertTrue(text, "20 min" in text && "30 min less" in text)
        assertTrue("5 days" in used(1, 1, 1).comparison(today))
    }
}
