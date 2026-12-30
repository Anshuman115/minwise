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
    fun theWeekIsComparedOnFullDays() {
        val two = used(500, *IntArray(7) { 20 }, *IntArray(7) { 50 })
        val said = two.usualDay(today)
        assertEquals("20 min", said.word)
        assertTrue(said.more, "30 min less" in said.more)
        assertEquals("7 min", used(500, 4, 10).usualDay(today).word)
    }

    @Test
    fun theDayIsQuietOnlyAfterAnHour() {
        val line = MutableList(96) { 0 }
        assertEquals("Nothing yet", dayWords(line, 600))
        // 13:00 to 14:00, with a glance at 9.
        for (q in 52..55) line[q] = 600
        line[36] = 60
        assertEquals("Busiest around 14:00", dayWords(line, 14 * 60 + 59))
        assertEquals("Quiet since 14:00", dayWords(line, 15 * 60))
    }

    @Test
    fun theDayStandsAgainstTheGoal() = assertEquals(
        listOf("All yours", "Plenty left", "More than half used", "18 min left", "That is all 1 h 30 min", "5 min over"),
        listOf(0, 44, 45, 72, 90, 95).map { standing(it, 90) },
    )
}
