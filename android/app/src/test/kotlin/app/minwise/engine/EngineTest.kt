package app.minwise.engine

import app.minwise.data.AppData
import app.minwise.data.Event
import app.minwise.data.EventKind
import app.minwise.data.pauses
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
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
        val holds: List<HoldCase>,
        val replies: List<ReplyCase>,
        val models: List<ModelsCase>,
        val turns: List<TurnCase>,
        val noes: List<NoCase>,
    )

    @Serializable
    private data class ModelsCase(val name: String, val content: String, val models: List<String>)

    @Serializable
    private data class TurnCase(val name: String, val turn: Said, val sent: String)

    @Serializable
    private data class Said(val from: String, val text: String, val action: String = "ask", val minutes: Int = 0)

    @Serializable
    private data class WindowCase(val name: String, val windows: List<Window>, val day: Int, val minute: Int, val active: Boolean, val flipIn: Int?)

    @Serializable
    private data class VerdictCase(
        val name: String, val rules: List<Rule>, val target: String, val day: Int, val minute: Int,
        val usage: Map<String, Int>, val state: Live, val close: Close, val why: String?, val by: String?,
    )

    @Serializable
    private data class NextCheckCase(
        val name: String, val rules: List<Rule>, val target: String, val now: Long, val day: Int, val minute: Int,
        val usage: Map<String, Int>, val state: Live, val waitMs: Long?,
    )

    @Serializable
    private data class OpeningCase(
        val name: String, val rules: List<Rule>, val target: String, val day: Int, val minute: Int,
        val usage: Map<String, Int>, val state: Live, val opensInMs: Long?,
    )

    @Serializable
    private data class Shape(val focusMin: Int, val breakMin: Int, val rounds: Int)

    @Serializable
    private data class PhaseCase(val name: String, val session: Shape, val elapsedMs: Long, val phase: String, val round: Int, val leftMs: Long, val focusedMin: Int)

    @Serializable
    private data class AddressCase(val address: String, val ok: Boolean)

    @Serializable
    private data class HoldCase(val minutes: Int, val first: Int, val more: Int, val seconds: Int)

    @Serializable
    private data class ReplyCase(val name: String, val content: String, val reply: Read?)

    @Serializable
    private data class NoCase(val name: String, val log: List<Logged>, val pauses: Boolean)

    @Serializable
    private data class Logged(val kind: EventKind, val target: String, val agoMin: Int, val minutes: Int)

    @Serializable
    private data class Read(val action: String, val minutes: Int, val say: String)

    private val json = Json { ignoreUnknownKeys = true }
    private val shared = File(System.getProperty("minwise.shared")!!)
    private val vectors = json.decodeFromString<Vectors>(shared.resolve("vectors.json").readText())
    private val keeper = Keeper(shared.resolve("keeper.json").readText())

    @Test
    fun windows() {
        assertTrue(vectors.windows.isNotEmpty())
        for (v in vectors.windows) {
            assertEquals(v.name, v.active, inWindows(v.windows, v.day, v.minute))
            assertEquals(v.name, v.flipIn, flipIn(v.windows, v.day, v.minute))
        }
    }

    @Test
    fun verdicts() {
        assertTrue(vectors.verdicts.isNotEmpty())
        for (v in vectors.verdicts) {
            val got = verdict(v.target, v.rules, v.usage, v.state, Clock(0, v.day, v.minute))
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
            assertEquals(v.name, v.waitMs, nextCheckMs(v.target, v.rules, v.usage, v.state, Clock(v.now, v.day, v.minute)))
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
            assertEquals(v.name, v.opensInMs, opensAt(v.target, v.rules, v.usage, v.state, clockAt(0), ::clockAt))
        }
    }

    @Test
    fun addresses() {
        assertTrue(vectors.addresses.isNotEmpty())
        for (v in vectors.addresses) assertEquals(v.address, v.ok, keeper.refusal(v.address) == null)
    }

    @Test
    fun holds() {
        assertTrue(vectors.holds.isNotEmpty())
        for (v in vectors.holds) assertEquals("$v", v.seconds, Keeper.holdSeconds(v.minutes, v.first, v.more))
    }

    @Test
    fun replies() {
        assertTrue(vectors.replies.isNotEmpty())
        for (v in vectors.replies) {
            fun read() = keeper.parseReply(v.content)
            if (v.reply == null) assertThrows(v.name, IllegalArgumentException::class.java) { read() }
            else assertEquals(v.name, v.reply, read().let { Read(it.action.name.lowercase(), it.minutes, it.say) })
        }
    }

    @Test
    fun models() {
        assertTrue(vectors.models.isNotEmpty())
        for ((name, content, models) in vectors.models) assertEquals(name, models, Keeper.modelsIn(content))
    }

    @Test
    fun `models are searched by parts of a name`() {
        assertEquals(listOf("openai/gpt-6-luna"), Keeper.matching(listOf("openai/gpt-6-luna", "openai/gpt-6", "x/luna"), " GPT luna"))
        assertEquals(listOf("a", "b"), Keeper.matching(listOf("a", "b"), " "))
    }

    @Test
    fun `the AI decides only once a model is chosen`() {
        val keeper = KeeperConfig(aiOn = true, ai = Ai("https://ai.example/v1"))
        assertEquals(false, keeper.usesAi)
        assertEquals(true, keeper.copy(ai = keeper.ai.copy(model = "m")).usesAi)
    }

    @Test
    fun turns() {
        assertTrue(vectors.turns.isNotEmpty())
        for ((name, said, sent) in vectors.turns) {
            val action = Action.valueOf(said.action.uppercase())
            assertEquals(name, sent, Turn(said.from == "you", said.text, action, said.minutes).sent)
        }
    }

    @Test
    fun noes() {
        assertTrue(vectors.noes.isNotEmpty())
        for (v in vectors.noes) {
            val events = v.log.map { Event(-it.agoMin * MIN, it.kind, it.target, it.minutes) }
            assertEquals(v.name, v.pauses, AppData(events = events).pauses("x", 0))
        }
    }
}
