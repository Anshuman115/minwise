package app.minwise.data

import app.minwise.engine.Ai
import app.minwise.engine.Close
import app.minwise.engine.KeeperConfig
import app.minwise.engine.Live
import app.minwise.engine.MIN
import app.minwise.engine.Rule
import app.minwise.engine.Session
import app.minwise.engine.When
import app.minwise.engine.Window
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DataTest {
    private val now = 1_798_300_000_000L
    private val rule = Rule("r", "Evenings", targets = listOf("com.reddit.frontpage"), timing = When.DURING, windows = listOf(Window(listOf(1), 60, 120)), limitMin = 20)
    private val full = AppData(
        goalMin = 45, rules = listOf(rule), presets = listOf(Preset("p", "Deep work", 50)),
        keeper = KeeperConfig(name = "Ada", level = 4, memory = listOf("night shifts"), aiOn = true, ai = Ai("https://ai.example/v1", "m", "sk-secret")),
    )

    // Backup

    @Test
    fun aBackupComesBackWholeAndNeverHoldsTheKey() {
        val text = Backup.export(full, now)
        assertFalse(text.contains("sk-secret") || text.contains("\"key\""))
        val mine = AppData(keeper = KeeperConfig(ai = Ai("https://ai.example/v1", "", "my-key")), events = listOf(Event(1, EventKind.PASS)))
        val got = Backup.import(text, mine)
        assertEquals(full.rules to full.presets, got.rules to got.presets)
        assertEquals(full.keeper.copy(ai = full.keeper.ai.copy(key = "my-key")), got.keeper)
        assertEquals(45, got.goalMin)
        assertEquals(mine.events, got.events)
    }

    @Test
    fun aBackupFromTheExtensionKeepsTheRules() {
        val text = """{"format":"minwise","version":1,"exportedAt":"x","goalMin":60,"keeper":{"name":"Bo","persona":"dry","level":2},"web":{"rules":[{"odd":1}]}}"""
        val got = Backup.import(text, full)
        assertEquals(listOf(60, "Bo", full.rules), listOf(got.goalMin, got.keeper.name, got.rules))
    }

    @Test
    fun aKeyIsNotSentToAnAddressFromAFile() {
        val text = Backup.export(full.copy(keeper = full.keeper.copy(ai = Ai("https://other.example", "m"))), now)
        assertEquals(full.keeper, Backup.import(text, full).keeper)
        val keyOnly = AppData(keeper = KeeperConfig(ai = Ai("", "", "my-key")))
        assertEquals(keyOnly.keeper.ai, Backup.import(text, keyOnly).keeper.ai)
        val fresh = Backup.import(text, AppData()).keeper
        assertEquals("https://other.example" to false, fresh.ai.url to fresh.aiOn)
    }

    @Test
    fun aBadFileIsRefusedWithAReason() {
        val good = Backup.export(full, now)
        val bad = listOf(
            "", "[]", "not json", "{}", good.replace("\"minwise\"", "\"other\""), good.replace("\"version\": 1", "\"version\": 2"),
            good.replace("\"level\": 4", "\"level\": 9"), good.replace("\"start\": 60", "\"start\": 6000"),
            good.replace("\"feeds\"", "\"none\""), good.replace("\"goalMin\": 45", "\"goalMin\": 0"), good.replace("\"focusMin\": 50", "\"focusMin\": -1"),
        )
        for (text in bad) {
            assertTrue(text != good)
            val e = assertThrows(text, BadBackup::class.java) { Backup.import(text, full) }
            assertTrue(e.message!!.endsWith("."))
        }
    }

    // Changes

    @Test
    fun feedsCloseTheWholeAppWhenItsFeedsAreUnknown() {
        val always = rule.copy(timing = When.ALWAYS, limitMin = null, targets = listOf("com.reddit.frontpage", "com.facebook.katana"))
        val data = AppData(rules = listOf(always))
        assertEquals(Close.FEEDS, data.verdictFor("com.reddit.frontpage", now).close)
        assertEquals(Close.ALL, data.verdictFor("com.facebook.katana", now).close)
        assertNull(data.opensAtFor("com.facebook.katana", now))
    }

    @Test
    fun anEmergencyPassEndsTheSessionAndKeepsItsMinutes() {
        val data = AppData(live = Live(session = Session(listOf("x"), now - 12 * MIN, 25))).withEmergency(60, now)
        assertNull(data.live.session)
        assertEquals(now + 60 * MIN, data.live.emergencyUntil)
        assertEquals(listOf(EventKind.SESSION to 12, EventKind.EMERGENCY to 60), data.events.map { it.kind to it.minutes })
    }

    @Test
    fun aFinishedSessionIsRecordedOnceAtItsEnd() {
        val start = now - 60 * MIN
        val data = AppData(live = Live(session = Session(listOf("x"), start, 25))).settled(now).settled(now)
        assertEquals(listOf(Event(start + 25 * MIN, EventKind.SESSION, minutes = 25)), data.events)
    }

    @Test
    fun aPassEndsTheHoldAndCountsToday() {
        val data = AppData(live = Live(holds = mapOf("x" to now + MIN))).withPass("x", 5, "reply", now)
        assertEquals(Live(passes = mapOf("x" to now + 5 * MIN)), data.live)
        assertEquals(1, data.countToday(EventKind.PASS, now))
        assertEquals(0, data.countToday(EventKind.PASS, now + 2 * 24 * 60 * MIN))
    }

    // Insight

    private val today = LocalDate.of(2026, 12, 26)
    private fun used(vararg minutes: Int) = AppData(
        goalMin = 30, rules = listOf(rule),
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
        assertEquals("You averaged 20 min a day over the last 7 days, 30 min less than the week before.", two.comparison(today))
        assertEquals("A weekly average appears in 5 days.", used(1, 1, 1).comparison(today))
    }

    // Words

    @Test
    fun rulesReadAsOneLine() {
        use24Hours = true
        assertEquals("Feeds closed after 20 min a day, 01:00 to 02:00 on Mon", rule.summary())
        assertEquals("Whole app closed always", Rule("a", close = Close.ALL).summary())
    }

    @Test
    fun countdownReachesZeroAtTheEnd() =
        assertEquals(listOf("0:00", "0:01", "1:00", "1:00:00"), listOf(0L, 1L, 59_001L, 3_600_000L).map(::countdown))
}
