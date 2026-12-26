package app.minwise.engine

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Runs shared/vectors.json, which the TypeScript engine runs too, and the cases of extension/test/engine.test.ts. */
class EngineTest {
    @Serializable
    private data class Vectors(
        val myHours: List<Window>,
        val windows: List<WindowCase>,
        val verdicts: List<VerdictCase>,
        val phases: List<PhaseCase>,
        val hosts: List<HostCase>,
        val minutes: List<MinutesCase>,
        val decisions: List<DecisionCase>,
    )

    @Serializable
    private data class WindowCase(val name: String, val windows: JsonElement, val day: Int, val minute: Int, val active: Boolean, val flipIn: Int?)

    @Serializable
    private data class VerdictCase(
        val name: String, val rules: List<JsonObject>, val target: String, val day: Int, val minute: Int,
        val usage: Map<String, Int>, val state: Live, val close: Close, val why: String?, val by: String?,
    )

    @Serializable
    private data class Shape(val focusMin: Int, val breakMin: Int, val rounds: Int)

    @Serializable
    private data class PhaseCase(val name: String, val session: Shape, val elapsedMs: Long, val phase: String, val round: Int, val leftMs: Long)

    @Serializable
    private data class HostCase(val host: String, val own: Boolean)

    @Serializable
    private data class MinutesCase(val text: String, val minutes: Int?)

    @Serializable
    private data class DecisionCase(
        val name: String, val messages: List<String>, val level: Int, val passesToday: Int, val minute: Int,
        val action: String, val minutes: Int, val line: String,
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val shared = File(System.getProperty("minwise.shared")!!)
    private val vectors = json.decodeFromString<Vectors>(shared.resolve("vectors.json").readText())
    private val keeper = Keeper(shared.resolve("keeper.json").readText())

    private fun windowsOf(value: JsonElement): List<Window> =
        if (value is JsonPrimitive) vectors.myHours else json.decodeFromJsonElement(value)

    private fun ruleOf(value: JsonObject): Rule {
        val windows = value.getValue("windows")
        return json.decodeFromJsonElement<Rule>(JsonObject(value + ("windows" to JsonArray(emptyList())))).copy(windows = windowsOf(windows))
    }

    @Test
    fun windows() {
        assertTrue(vectors.windows.isNotEmpty())
        for (v in vectors.windows) {
            val windows = windowsOf(v.windows)
            assertEquals(v.name, v.active, inWindows(windows, v.day, v.minute))
            assertEquals(v.name, v.flipIn, flipIn(windows, v.day, v.minute))
        }
    }

    @Test
    fun verdicts() {
        assertTrue(vectors.verdicts.isNotEmpty())
        for (v in vectors.verdicts) {
            val got = verdict(v.target, v.rules.map(::ruleOf), v.usage, v.state, Clock(0, v.day, v.minute))
            assertEquals(v.name, Verdict(v.close, v.why?.let { Why.valueOf(it.uppercase()) }, v.by), got)
        }
    }

    @Test
    fun phases() {
        assertTrue(vectors.phases.isNotEmpty())
        for (v in vectors.phases) {
            val session = Session(emptyList(), 0, v.session.focusMin, v.session.breakMin, v.session.rounds)
            assertEquals(v.name, Phase(Stage.valueOf(v.phase.uppercase()), v.round, v.leftMs), session.phaseAt(v.elapsedMs))
        }
    }

    @Test
    fun hosts() {
        assertTrue(vectors.hosts.isNotEmpty())
        for (v in vectors.hosts) assertEquals(v.host, v.own, keeper.isOwnNetwork(v.host))
    }

    @Test
    fun minutes() {
        assertTrue(vectors.minutes.isNotEmpty())
        for (v in vectors.minutes) assertEquals(v.text, v.minutes, keeper.minutesIn(v.text))
    }

    @Test
    fun decisions() {
        assertTrue(vectors.decisions.isNotEmpty())
        for (v in vectors.decisions) {
            val got = keeper.decide(v.messages, v.level, v.passesToday, v.minute)
            assertEquals(v.name, Triple(v.action, v.minutes, v.line), Triple(got.action.name.lowercase(), got.minutes, got.line.name.lowercase()))
        }
    }

    // Next check

    private val limited = Rule("a", targets = listOf("x"), close = Close.ALL, limitMin = 10)
    private val monday = Clock(30_000, 1, 600)

    @Test
    fun nextCheckWaitsForTheRestOfTheLimit() = assertEquals(60_000L, nextCheckMs("x", listOf(limited), mapOf("x" to 540), Live(), monday))

    @Test
    fun aUsedLimitWaitsForMidnight() =
        assertEquals(840 * MIN - 30_000, nextCheckMs("x", listOf(limited), mapOf("x" to 600), Live(), monday))

    @Test
    fun aPassEndComesFirst() =
        assertEquals(5_000L, nextCheckMs("x", listOf(limited), mapOf("x" to 600), Live(passes = mapOf("x" to 35_000L)), monday))

    @Test
    fun nothingToWaitFor() = assertNull(nextCheckMs("y", listOf(limited), emptyMap(), Live(), monday))

    // When it opens

    private fun clockAt(now: Long): Clock {
        val minutes = now.floorDiv(MIN) + 600
        return Clock(now, (1 + minutes.floorDiv(1440L)).mod(7), minutes.mod(1440))
    }

    private fun opens(rules: List<Rule>, usage: Map<String, Int> = emptyMap(), live: Live = Live()) =
        opensAt("x", rules, usage, live, clockAt(0), ::clockAt)

    @Test
    fun opensWhenOverlappingHoursAreOver() {
        val every = listOf(0, 1, 2, 3, 4, 5, 6)
        val a = Rule("a", targets = listOf("x"), timing = When.DURING, windows = listOf(Window(every, 540, 660)))
        val b = a.copy(id = "b", windows = listOf(Window(every, 650, 720)))
        assertEquals(120 * MIN, opens(listOf(a, b)))
    }

    @Test
    fun opensAtMidnightWhenTheLimitIsUsed() = assertEquals(840 * MIN, opens(listOf(limited), mapOf("x" to 600)))

    @Test
    fun neverOpensByItself() = assertNull(opens(listOf(limited.copy(limitMin = null))))

    @Test
    fun opensAtTheBreakOfASession() =
        assertEquals(24 * MIN, opens(emptyList(), live = Live(session = Session(listOf("x"), -MIN, 25, 5, 2))))

    // Sessions

    @Test
    fun focusedMinutesLeaveBreaksOut() {
        val session = Session(emptyList(), 0, 25, 5, 2)
        assertEquals(10, session.focusedMin(10 * MIN + 59_000))
        assertEquals(25, session.focusedMin(27 * MIN))
        assertEquals(26, session.focusedMin(31 * MIN))
        assertEquals(50, session.focusedMin(90 * MIN))
    }

    // Model replies

    private val fair = KeeperConfig(level = 3)

    @Test
    fun aPassIsCappedByStrictness() {
        val reply = keeper.parseReply("""{"say":"ok","action":"pass","minutes":600}""", fair, 0)
        assertEquals(Action.PASS to 15, reply.action to reply.minutes)
    }

    @Test
    fun aPassPastTheDailyCountBecomesAHold() {
        val reply = keeper.parseReply("""{"say":"ok","action":"pass","minutes":5}""", fair, 4)
        assertEquals(Action.HOLD to 5, reply.action to reply.minutes)
    }

    @Test
    fun textAroundTheJsonIsIgnored() =
        assertEquals("what for?", keeper.parseReply("```json\n{\"say\":\"what for?\",\"action\":\"ask\"}\n```", fair, 0).say)

    @Test
    fun unreadableRepliesAreRefused() {
        val bad = listOf("""{"say":"x","action":"open"}""", "sure, go ahead", """{"action":"pass"}""", "{", "{\"say\":\"x\"", "")
        for (text in bad) assertThrows(text, IllegalArgumentException::class.java) { keeper.parseReply(text, fair, 0) }
    }

    @Test
    fun oddMinutesFallBackToTheDefault() {
        for (minutes in listOf("\"30\"", "null", "true")) {
            assertEquals(minutes, 10, keeper.parseReply("""{"say":"ok","action":"pass","minutes":$minutes}""", fair, 0).minutes)
        }
        assertEquals(1, keeper.parseReply("""{"say":"ok","action":"pass","minutes":-4}""", fair, 0).minutes)
    }

    @Test
    fun aHoldRepeatsTheGoalAndSpentDoesNot() {
        val config = fair.copy(goals = " Finish the thesis. ")
        fun say(used: Int) = keeper.answerOffline(config, listOf(Turn(true, "bored")), Ask("Reddit", "", used, 900, "")).say
        assertTrue(say(0).endsWith("You wrote: Finish the thesis."))
        assertTrue("thesis" !in say(4))
    }
}
