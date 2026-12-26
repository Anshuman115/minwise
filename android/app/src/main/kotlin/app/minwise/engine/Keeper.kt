package app.minwise.engine

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlin.math.floor

/** The Gatekeeper. [Keeper.decide] mirrors extension/src/keeper.ts and is tested by shared/vectors.json. */

@Serializable
data class Ai(val url: String = "", val model: String = "", val key: String = "")

@Serializable
data class KeeperConfig(
    val name: String = "Keeper",
    val persona: String = "calm",
    val level: Int = 3,
    val goals: String = "",
    val memory: List<String> = emptyList(),
    val aiOn: Boolean = false,
    val ai: Ai = Ai(),
)

@Serializable
data class Level(
    val level: Int,
    val name: String,
    val says: String,
    val maxPass: Int,
    val passesPerDay: Int,
    val holdMin: Int,
)

@Serializable
data class Persona(
    val id: String,
    val name: String,
    val about: String,
    val greet: String,
    val ask: String,
    val pass: String,
    val less: String,
    val hold: String,
    val late: String,
    val spent: String,
)

@Serializable
private data class MinutePattern(val re: String, val times: Int? = null, val value: Int? = null)

@Serializable
private data class KeeperData(
    val levels: List<Level>,
    val defaultMinutes: Int,
    val smallMinutes: Int,
    val lateFrom: Int,
    val lateUntil: Int,
    val minutes: List<MinutePattern>,
    val purpose: List<String>,
    val vague: List<String>,
    val goalLine: String,
    val ownNetwork: String,
    val personas: List<Persona>,
    val system: String,
)

enum class Action { ASK, PASS, HOLD }

enum class Line(val of: (Persona) -> String) {
    ASK(Persona::ask), PASS(Persona::pass), LESS(Persona::less), HOLD(Persona::hold), LATE(Persona::late), SPENT(Persona::spent)
}

data class Decision(val action: Action, val minutes: Int, val line: Line, val asked: Int?)

data class Turn(val mine: Boolean, val text: String)

/** One check in: the app's name, why it is closed, passes used today, the local minute and the local time in words. */
data class Ask(val app: String, val because: String, val passesToday: Int, val minute: Int, val time: String)

data class Reply(val say: String, val action: Action, val minutes: Int, val remember: String?, val offline: Boolean)

/** Reads shared/keeper.json. */
class Keeper(json: String) {
    private val data = lenient.decodeFromString<KeeperData>(json)
    private class Pattern(val re: Regex, val times: Int, val value: Int?)

    private val patterns = data.minutes.map { p ->
        // Android's \d also matches digits of other scripts, JavaScript's does not.
        Pattern(Regex(p.re.replace("\\d", "[0-9]"), RegexOption.IGNORE_CASE), p.times ?: 1, p.value)
    }
    private val purpose = words(data.purpose)
    private val vague = words(data.vague)
    private val ownNetwork = Regex(data.ownNetwork, RegexOption.IGNORE_CASE)

    val personas: List<Persona> get() = data.personas
    val levels: List<Level> get() = data.levels

    fun persona(id: String): Persona = data.personas.find { it.id == id } ?: data.personas.first()
    fun level(level: Int): Level = data.levels[level.coerceIn(1, data.levels.size) - 1]

    /** True for a computer at home or this one, where plain http is acceptable. */
    fun isOwnNetwork(host: String): Boolean = ownNetwork.matches(host)

    fun minutesIn(text: String): Int? {
        for (p in patterns) {
            val hit = p.re.find(text) ?: continue
            return p.value ?: jsRound(hit.groupValues[1].toDouble() * p.times)
        }
        return null
    }

    fun decide(messages: List<String>, level: Int, passesToday: Int, minute: Int): Decision {
        val caps = level(level)
        val asked = messages.fold(null as Int?) { last, m -> minutesIn(m) ?: last }
        val said = messages.joinToString("\n").replace('’', '\'')
        val late = minute >= data.lateFrom || minute < data.lateUntil
        val isVague = vague.containsMatchIn(said)
        val hasPurpose = purpose.containsMatchIn(said) && !(isVague && level >= 4)
        val first = messages.size <= 1

        fun hold(line: Line) = Decision(Action.HOLD, caps.holdMin, line, asked)
        fun ask() = Decision(Action.ASK, 0, Line.ASK, asked)
        fun pass(want: Int, max: Int): Decision {
            val minutes = maxOf(1, minOf(want, max))
            return Decision(Action.PASS, minutes, if (asked != null && minutes < asked) Line.LESS else Line.PASS, asked)
        }

        if (passesToday >= caps.passesPerDay) return hold(Line.SPENT)
        if (hasPurpose) {
            if (!late) return pass(asked ?: data.defaultMinutes, caps.maxPass)
            return if (level >= 4) hold(Line.LATE)
            else pass(asked ?: data.defaultMinutes, maxOf(data.smallMinutes, caps.maxPass / 3))
        }
        if (level == 1) return pass(data.smallMinutes, caps.maxPass)
        if (isVague) {
            if (level >= 3) return hold(if (late) Line.LATE else Line.HOLD)
            return if (first) ask() else pass(data.smallMinutes, caps.maxPass)
        }
        if (first) return ask()
        return if (level >= 4) hold(if (late) Line.LATE else Line.HOLD) else pass(data.smallMinutes, caps.maxPass)
    }

    fun greeting(keeper: KeeperConfig, app: String): String = fill(persona(keeper.persona).greet, mapOf("app" to app))

    private fun speak(keeper: KeeperConfig, app: String, d: Decision): String {
        val line = fill(
            d.line.of(persona(keeper.persona)),
            mapOf("app" to app, "min" to d.minutes, "hold" to d.minutes, "asked" to (d.asked ?: d.minutes)),
        ).replace(Regex("\\b1 minutes\\b"), "1 minute")
        val goal = keeper.goals.trim()
        return if (d.action == Action.HOLD && d.line != Line.SPENT && goal.isNotEmpty()) {
            "$line ${fill(data.goalLine, mapOf("goal" to goal))}"
        } else {
            line
        }
    }

    fun answerOffline(keeper: KeeperConfig, turns: List<Turn>, ask: Ask): Reply {
        val d = decide(turns.filter { it.mine }.map { it.text }, keeper.level, ask.passesToday, ask.minute)
        return Reply(speak(keeper, ask.app, d), d.action, d.minutes, null, offline = true)
    }

    fun systemPrompt(keeper: KeeperConfig, ask: Ask): String {
        val persona = persona(keeper.persona)
        val caps = level(keeper.level)
        return fill(
            data.system,
            mapOf(
                "name" to keeper.name, "app" to ask.app, "because" to ask.because,
                "persona" to "${persona.name}. ${persona.about}", "time" to ask.time,
                "level" to caps.level, "levelName" to caps.name, "used" to ask.passesToday,
                "perDay" to caps.passesPerDay, "maxPass" to caps.maxPass,
                "goals" to keeper.goals.trim().ifEmpty { "none given" },
                "memory" to keeper.memory.joinToString("; ").ifEmpty { "none" },
            ),
        )
    }

    /** Turns model output into a reply that can never exceed the limits the user set. Throws when it cannot be read. */
    fun parseReply(content: String, keeper: KeeperConfig, passesToday: Int): Reply {
        val from = content.indexOf('{')
        val to = content.lastIndexOf('}')
        require(from in 0 until to) { UNREADABLE }
        val json = Json.parseToJsonElement(content.substring(from, to + 1)) as JsonObject
        val say = json.string("say")?.trim()
        val action = when (json.string("action")) {
            "ask" -> Action.ASK
            "pass" -> Action.PASS
            "hold" -> Action.HOLD
            else -> null
        }
        require(!say.isNullOrEmpty() && action != null) { UNREADABLE }
        val caps = level(keeper.level)
        val allowed = if (action == Action.PASS && passesToday >= caps.passesPerDay) Action.HOLD else action
        val wanted = (json["minutes"] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
            ?.takeIf { it.isFinite() }?.let(::jsRound) ?: data.defaultMinutes
        return Reply(
            say = say,
            action = allowed,
            minutes = when (allowed) {
                Action.PASS -> wanted.coerceIn(1, caps.maxPass)
                Action.HOLD -> caps.holdMin
                Action.ASK -> 0
            },
            remember = json.string("remember")?.trim()?.take(160)?.ifEmpty { null },
            offline = false,
        )
    }

    companion object {
        const val UNREADABLE = "The model answered in a form Minwise cannot read."
        private val lenient = Json { ignoreUnknownKeys = true }
        private val slot = Regex("\\{(\\w+)\\}")

        private fun fill(text: String, values: Map<String, Any>) =
            slot.replace(text) { values[it.groupValues[1]]?.toString() ?: it.value }

        private fun words(list: List<String>) =
            Regex("(?:^|[^a-z])(?:${list.joinToString("|", transform = Regex::escape)})(?:$|[^a-z])", RegexOption.IGNORE_CASE)

        private fun jsRound(value: Double): Int = floor(value + 0.5).toInt()

        private fun JsonObject.string(key: String) = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
    }
}
