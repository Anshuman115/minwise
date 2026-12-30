package app.minwise.data

import app.minwise.engine.Rule
import app.minwise.engine.When
import app.minwise.engine.Window
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordsTest {
    private val rule = Rule("r", "Evenings", targets = listOf("com.reddit.frontpage"), timing = When.DURING, windows = listOf(Window(listOf(1), 60, 120)), limitMin = 20)

    @Test
    fun aRuleSaysItsLimitItsHoursAndItsDays() {
        val summary = rule.summary(used = 7).toString()
        for (part in listOf("20 min", "7 used", "01:00", "02:00", "Mon")) assertTrue(summary, part in summary)
    }

    @Test
    fun aTwelveHourClockLeavesOutFullHours() {
        val before = use24Hours
        use24Hours = { false }
        try {
            assertEquals(listOf("12 am", "9:05 am", "12 pm", "6 pm"), listOf(0, 545, 720, 1080).map(::time))
        } finally {
            use24Hours = before
        }
    }

    @Test
    fun countdownReachesZeroAtTheEnd() =
        assertEquals(listOf("0:00", "0:01", "1:00", "1:00:00"), listOf(0L, 1L, 59_001L, 3_600_000L).map(::countdown))
}
