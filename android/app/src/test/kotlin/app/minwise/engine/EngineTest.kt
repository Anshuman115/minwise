package app.minwise.engine

import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs shared/vectors.json, which the TypeScript engine runs too. */
class EngineTest {
    @Serializable
    private data class Vectors(
        val windows: List<WindowCase>,
        val verdicts: List<VerdictCase>,
        val phases: List<PhaseCase>,
        val nextChecks: List<NextCheckCase>,
        val openings: List<OpeningCase>,
        val addresses: List<AddressCase>,
        val minutes: List<MinutesCase>,
        val decisions: List<DecisionCase>,
        val replies: List<ReplyCase>,
    )

    @Serializable
    private data class WindowCase(val name: String, val windows: JsonElement, val day: Int, val minute: Int, val active: Boolean, val flipIn: Int?)

    @Serializable
    private data class VerdictCase(
        val name: String, val rules: List<JsonObject>, val target: String, val day: Int, val minute: Int,
        val usage: Map<String, Int>, val state: Live, val close: Close, val why: String?, val by: String?,
    )

    @Serializable
    private data class NextCheckCase(
        val name: String, val rules: List<JsonObject>, val target: String, val now: Long, val day: Int, val minute: Int,
        val usage: Map<String, Int>, val state: Live, val waitMs: Long?,
    )

    @Serializable
    private data class OpeningCase(
        val name: String, val rules: List<JsonObject>, val target: String, val day: Int, val minute: Int,
        val usage: Map<String, Int>, val state: Live, val opensInMs: Long?,
    )

    @Serializable
    private data class Shape(val focusMin: Int, val breakMin: Int, val rounds: Int)

    @Serializable
    private data class PhaseCase(val name: String, val session: Shape, val elapsedMs: Long, val phase: String, val round: Int, val leftMs: Long, val focusedMin: Int)

    @Serializable
    private data class AddressCase(val address: String, val ok: Boolean)

    @Serializable
    private data class MinutesCase(val text: String, val minutes: Int?)

    @Serializable
    private data class DecisionCase(
        val name: String, val messages: List<String>, val level: Int, val passesToday: Int, val minute: Int,
        val action: String, val minutes: Int, val line: String,
    )

    @Serializable
    private data class ReplyCase(val name: String, val content: String, val level: Int, val passesToday: Int, val reply: Read?)

    @Serializable
    private data class Read(val action: String, val minutes: Int, val say: String)

    private val json = Json { ignoreUnknownKeys = true }
    private val shared = File(System.getProperty("minwise.shared")!!)
    private val vectors = json.decodeFromString<Vectors>(shared.resolve("vectors.json").readText())
    private val keeper = Keeper(shared.resolve("keeper.json").readText())

    private fun windowsOf(value: JsonElement): List<Window> =
        if (value is JsonPrimitive) MY_HOURS else json.decodeFromJsonElement(value)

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
            assertEquals(v.name, v.focusedMin, session.focusedMin(v.elapsedMs))
        }
    }

    @Test
    fun nextChecks() {
        assertTrue(vectors.nextChecks.isNotEmpty())
        for (v in vectors.nextChecks) {
            assertEquals(v.name, v.waitMs, nextCheckMs(v.target, v.rules.map(::ruleOf), v.usage, v.state, Clock(v.now, v.day, v.minute)))
        }
    }

    @Test
    fun openings() {
        assertTrue(vectors.openings.isNotEmpty())
        for (v in vectors.openings) {
            fun clockAt(now: Long): Clock {
                val minutes = v.minute + now / MIN
                return Clock(now, ((v.day + minutes / DAY_MIN) % 7).toInt(), (minutes % DAY_MIN).toInt())
            }
            assertEquals(v.name, v.opensInMs, opensAt(v.target, v.rules.map(::ruleOf), v.usage, v.state, clockAt(0), ::clockAt))
        }
    }

    @Test
    fun addresses() {
        assertTrue(vectors.addresses.isNotEmpty())
        for (v in vectors.addresses) assertEquals(v.address, v.ok, keeper.refusal(v.address) == null)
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

    @Test
    fun replies() {
        assertTrue(vectors.replies.isNotEmpty())
        for (v in vectors.replies) {
            fun read() = keeper.parseReply(v.content, KeeperConfig(level = v.level), v.passesToday)
            if (v.reply == null) assertThrows(v.name, IllegalArgumentException::class.java) { read() }
            else assertEquals(v.name, v.reply, read().let { Read(it.action.name.lowercase(), it.minutes, it.say) })
        }
    }

    @Test
    fun aHoldRepeatsTheGoalAndSpentDoesNot() {
        val config = KeeperConfig(level = 3, goals = " Finish the thesis. ")
        fun say(used: Int) = keeper.answerOffline(config, listOf(Turn(true, "bored")), Ask("Reddit", "", used, 900, "")).say
        assertTrue("Finish the thesis." in say(0))
        assertTrue("thesis" !in say(4))
    }
}
