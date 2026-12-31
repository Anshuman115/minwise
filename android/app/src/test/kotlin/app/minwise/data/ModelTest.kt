package app.minwise.data

import app.minwise.engine.Close
import app.minwise.engine.Live
import app.minwise.engine.MIN
import app.minwise.engine.Rule
import app.minwise.engine.Session
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModelTest {
    private val now = 1_798_300_000_000L
    private val rule = Rule("r", "Evenings", targets = listOf("com.reddit.frontpage"))

    @Test
    fun feedsCloseTheWholeAppWhenItsFeedsAreUnknown() {
        val always = rule.copy(targets = listOf("com.reddit.frontpage", "com.facebook.katana"))
        val data = AppData(rules = listOf(always))
        assertEquals(Close.FEEDS, data.verdictFor("com.reddit.frontpage", now).close)
        assertEquals(Close.ALL, data.verdictFor("com.facebook.katana", now).close)
        assertNull(data.opensAtFor("com.facebook.katana", now))
    }

    @Test
    fun dataFromOlderVersionsStillReads() {
        val old = """{"goalMin":45,"live":{"emergencyUntil":${now + MIN}},"keeper":{"persona":"dry","level":4},"events":[
            {"at":$now,"kind":"emergency","minutes":60},{"at":$now,"kind":"leave","target":"x"},{"at":$now,"kind":"pass","target":"x","minutes":5,"why":"reply"}]}"""
        val data = Store.json.decodeFromString<AppData>(old)
        assertEquals(listOf(45, 4, 3), listOf(data.goalMin, data.keeper.level, data.events.size))
    }

    @Test
    fun aFinishedSessionIsRecordedOnceAtItsEnd() {
        val start = now - 60 * MIN
        val data = AppData(live = Live(session = Session(listOf("x"), start, 25))).settled(now).settled(now)
        assertEquals(listOf(Event(start + 25 * MIN, EventKind.SESSION, minutes = 25)), data.events)
    }

    @Test
    fun secondsFallIntoTheQuarterOfAnHourTheyWereSpentIn() {
        val zone = ZoneOffset.UTC
        val day = LocalDate.of(2026, 12, 26)
        val midnight = day.startMs(zone)
        // Two minutes around 00:15, then 100 s that began the evening before.
        val split = AppData().withUsage("x", 120, midnight + 16 * MIN, zone)
        assertEquals(listOf(60, 60, 0), split.line.on(day).take(3))
        val night = split.withUsage("x", 100, midnight + 40_000, zone)
        assertEquals(listOf(100, 60), night.line.on(day).take(2))
        assertEquals("60 s of it were yesterday", 160 to 60, night.usage(day)["x"] to night.usage(day.minusDays(1))["x"])
        assertEquals("a new day starts empty", 0, night.line.on(day.plusDays(1)).sum())
    }

    @Test
    fun aPassEndsTheHoldAndCountsToday() {
        val data = AppData(live = Live(holds = mapOf("x" to now + MIN))).withPass("x", 5, byAi = true, now)
        assertEquals(Live(passes = mapOf("x" to now + 5 * MIN)), data.live)
        assertEquals(1, data.countToday(EventKind.PASS, now))
        assertEquals(0, data.countToday(EventKind.PASS, now + 2 * 24 * 60 * MIN))
        assertEquals("time earned by holding the button is not an AI pass", 1, data.withPass("x", 5, byAi = false, now).aiPassesToday(now))
    }
}
