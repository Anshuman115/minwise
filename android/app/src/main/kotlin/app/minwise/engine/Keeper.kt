package app.minwise.engine

import java.net.MalformedURLException
import java.net.URL
import kotlin.math.floor
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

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
    /** What it says to a request, shown with the name. */
    val says: String,
    /** How long the chat pauses after three noes in ten minutes. */
    val pauseMin: Int,
    /** What it does with a few requests, to show how strict it is. */
    val sample: List<Sample>,
)

/** A request and the minutes it gets, 0 for a no. */
@Serializable
data class Sample(val you: String, val minutes: Int)

@Serializable
data class Persona(
    val id: String,
    val name: String,
    val about: String,
    val greet: String,
    /** How it says no and yes in a sample. */
    val no: String,
    val yes: String,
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
    val again: String,
)

enum class Action { ASK, PASS, HOLD }

/** One message. [action] and [minutes] are what the Gatekeeper decided with it. */
data class Turn(val mine: Boolean, val text: String, val action: Action = Action.ASK, val minutes: Int = 0) {
    /** How it goes back to the model. Its own replies keep the JSON form, or it copies the plain text and stops writing JSON. */
    val sent: String
        get() = if (mine) text else buildJsonObject {
            put("say", text)
            put("action", action.name.lowercase())
            put("minutes", minutes)
        }.toString()
}

/** What the model needs to know: the app's name, why it is closed, passes taken today and the local time in words. */
data class Ask(val app: String, val because: String, val passesToday: Int, val time: String)

data class Reply(val say: String, val action: Action, val minutes: Int, val remember: String?)

/** Reads shared/keeper.json. */
class Keeper(json: String) {
    private val data = lenient.decodeFromString<KeeperData>(json)
    private val ownNetwork = Regex(data.ownNetwork, RegexOption.IGNORE_CASE)

    val personas: List<Persona> get() = data.personas
    val levels: List<Level> get() = data.levels
    val quick: List<String> get() = data.quick

    /** Asks the model to repeat an answer that could not be read. */
    val again: String get() = data.again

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

    /** The longest pass, in minutes. */
    val maxPass: Int get() = data.maxPass

    /** Without an AI, a pass opens after holding a button: a second for each minute, and four more. */
    fun holdSeconds(minutes: Int): Int = 4 + minutes

    /** A short chat that shows how [keeper] answers. */
    fun sample(keeper: KeeperConfig, app: String): List<Turn> {
        val voice = persona(keeper.persona)
        return listOf(Turn(mine = false, text = greeting(keeper, app))) + level(keeper.level).sample.flatMap {
            listOf(Turn(mine = true, text = it.you), Turn(mine = false, text = if (it.minutes == 0) voice.no else fill(voice.yes, mapOf("n" to it.minutes))))
        }
    }

    fun greeting(keeper: KeeperConfig, app: String): String = fill(persona(keeper.persona).greet, mapOf("app" to app))

    fun systemPrompt(keeper: KeeperConfig, ask: Ask): String {
        val persona = persona(keeper.persona)
        val level = level(keeper.level)
        return fill(
            data.system,
            mapOf(
                "name" to keeper.name, "app" to ask.app, "because" to ask.because,
                "persona" to "${persona.name}. ${persona.about}", "time" to ask.time,
                "level" to level.level, "levelName" to level.name, "used" to ask.passesToday,
                "next" to ask.passesToday + 1, "maxPass" to data.maxPass,
                "goals" to keeper.goals.trim().ifEmpty { "none given" },
                "memory" to keeper.memory.joinToString("; ").ifEmpty { "none" },
            ),
        )
    }

    /** Turns model output into a reply. A pass is never longer than an hour, whatever the model says. Throws when it cannot be read. */
    fun parseReply(content: String): Reply {
        val json = requireNotNull(answerIn(content)) { UNREADABLE }
        val action = json.action()!!
        val wanted = (json["minutes"] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
            ?.takeIf { it.isFinite() }?.let(::jsRound) ?: data.defaultMinutes
        return Reply(
            say = json.string("say")!!.trim(),
            action = action,
            minutes = if (action == Action.PASS) wanted.coerceIn(1, data.maxPass) else 0,
            remember = json.string("remember")?.trim()?.take(NOTE_LENGTH)?.ifEmpty { null },
        )
    }

    /** The last JSON object that is an answer. A model may think aloud before it, with braces of its own. */
    private fun answerIn(content: String): JsonObject? {
        // Some models break a line inside a sentence, which JSON does not allow.
        val text = content.replace(control, " ")
        var from = text.lastIndexOf('{')
        while (from >= 0) {
            val json = objectAt(text, from)
            if (json != null && !json.string("say").isNullOrBlank() && json.action() != null) return json
            from = if (from == 0) -1 else text.lastIndexOf('{', from - 1)
        }
        return null
    }

    /** The shortest JSON object that starts at [from]. */
    private fun objectAt(text: String, from: Int): JsonObject? {
        var to = text.indexOf('}', from)
        while (to >= 0) {
            try {
                return Json.parseToJsonElement(text.substring(from, to + 1)) as? JsonObject
            } catch (_: SerializationException) {
                to = text.indexOf('}', to + 1)
            }
        }
        return null
    }

    private fun JsonObject.action(): Action? =
        string("action")?.trim()?.lowercase()?.let { word -> Action.entries.find { it.name.lowercase() == word } }

    companion object {
        const val UNREADABLE = "The model answered in a form Minwise cannot read."
        private val control = Regex("[\\u0000-\\u001f]+")
        private val lenient = Json { ignoreUnknownKeys = true }
        private val slot = Regex("\\{(\\w+)\\}")

        private fun fill(text: String, values: Map<String, Any>) =
            slot.replace(text) { values[it.groupValues[1]]?.toString() ?: it.value }

        private fun jsRound(value: Double): Int = floor(value + 0.5).toInt()

        private fun JsonObject.string(key: String) = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
    }
}
