package app.minwise.engine

import java.net.MalformedURLException
import java.net.URL
import kotlin.math.floor
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/** The Gatekeeper: an AI model decides who gets a pass. Without one, an app opens after a long press. Mirrors extension/src/keeper.ts. */

private const val KEEP_NOTES = 20
const val NOTE_LENGTH = 160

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

fun KeeperConfig.withNote(note: String): KeeperConfig =
    copy(memory = (memory.filterNot { it.equals(note, ignoreCase = true) } + note).takeLast(KEEP_NOTES))

val KeeperConfig.usesAi: Boolean get() = aiOn && ai.url.isNotBlank()

/** What [KeeperConfig.level] may be. */
val LEVELS = 1..5

@Serializable
data class Level(
    val level: Int,
    val name: String,
    val passesPerDay: Int,
    val holdMin: Int,
)

@Serializable
data class Persona(
    val id: String,
    val name: String,
    val about: String,
    val greet: String,
)

@Serializable
private data class KeeperData(
    val levels: List<Level>,
    val maxPass: Int,
    val quick: List<String>,
    val defaultMinutes: Int,
    val ownNetwork: String,
    val personas: List<Persona>,
    val system: String,
)

enum class Action { ASK, PASS, HOLD }

data class Turn(val mine: Boolean, val text: String)

/** One check in: the app's name, why it is closed, passes used today and the local time in words. */
data class Ask(val app: String, val because: String, val passesToday: Int, val time: String)

data class Reply(val say: String, val action: Action, val minutes: Int, val remember: String?)

/** Reads shared/keeper.json. */
class Keeper(json: String) {
    private val data = lenient.decodeFromString<KeeperData>(json)
    private val ownNetwork = Regex(data.ownNetwork, RegexOption.IGNORE_CASE)

    val personas: List<Persona> get() = data.personas
    val levels: List<Level> get() = data.levels
    val quick: List<String> get() = data.quick

    init {
        require(levels.map { it.level } == LEVELS.toList()) { "keeper.json must describe levels $LEVELS in order" }
    }

    fun persona(id: String): Persona = data.personas.find { it.id == id } ?: data.personas.first()
    fun level(level: Int): Level = data.levels[level - 1]

    /** Why this address of an AI service is not used, or null when it is fine. */
    fun refusal(address: String): String? {
        val url = try {
            URL(address.trim())
        } catch (_: MalformedURLException) {
            null
        }
        return when {
            url?.protocol != "https" && url?.protocol != "http" -> "The address must start with https:// or http://."
            // Without https, the key and the conversation can be read on the way.
            url.protocol == "http" && !ownNetwork.matches(url.host) ->
                "Use https:// for this address. http:// is only for a computer on your own network."
            else -> null
        }
    }

    /** Without an AI, a pass is earned by holding a button: nothing for 5 seconds, then slowly, then faster after a minute. */
    fun snoozeMinutes(heldSeconds: Double): Int {
        if (heldSeconds < 5) return 0
        val earned = if (heldSeconds < 60) 60 + (heldSeconds - 5) * 5 else 335 + (heldSeconds - 60) * 20
        return minOf(data.maxPass, (earned / 60).toInt())
    }

    fun greeting(keeper: KeeperConfig, app: String): String = fill(persona(keeper.persona).greet, mapOf("app" to app))

    fun systemPrompt(keeper: KeeperConfig, ask: Ask): String {
        val persona = persona(keeper.persona)
        val caps = level(keeper.level)
        return fill(
            data.system,
            mapOf(
                "name" to keeper.name, "app" to ask.app, "because" to ask.because,
                "persona" to "${persona.name}. ${persona.about}", "time" to ask.time,
                "level" to caps.level, "levelName" to caps.name, "used" to ask.passesToday,
                "perDay" to caps.passesPerDay, "maxPass" to data.maxPass,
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
        val action = json.string("action").let { word -> Action.entries.find { it.name.lowercase() == word } }
        require(!say.isNullOrEmpty() && action != null) { UNREADABLE }
        val caps = level(keeper.level)
        val allowed = if (action == Action.PASS && passesToday >= caps.passesPerDay) Action.HOLD else action
        val wanted = (json["minutes"] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
            ?.takeIf { it.isFinite() }?.let(::jsRound) ?: data.defaultMinutes
        return Reply(
            say = say,
            action = allowed,
            minutes = when (allowed) {
                Action.PASS -> wanted.coerceIn(1, data.maxPass)
                Action.HOLD -> caps.holdMin
                Action.ASK -> 0
            },
            remember = json.string("remember")?.trim()?.take(NOTE_LENGTH)?.ifEmpty { null },
        )
    }

    companion object {
        const val UNREADABLE = "The model answered in a form Minwise cannot read."
        private val lenient = Json { ignoreUnknownKeys = true }
        private val slot = Regex("\\{(\\w+)\\}")

        private fun fill(text: String, values: Map<String, Any>) =
            slot.replace(text) { values[it.groupValues[1]]?.toString() ?: it.value }

        private fun jsRound(value: Double): Int = floor(value + 0.5).toInt()

        private fun JsonObject.string(key: String) = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
    }
}
