package app.minwise.data

import app.minwise.engine.Close
import app.minwise.engine.Live
import app.minwise.engine.MIN
import app.minwise.engine.Rule
import app.minwise.engine.Session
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
        assertEquals("time earned by holding the button is not an AI pass", 1, data.withPass("x", 5, null, now).aiPassesToday(now))
    }
}
