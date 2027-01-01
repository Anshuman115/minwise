package app.minwise.engine

import java.net.MalformedURLException
import java.net.URL
import kotlin.math.floor
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

/** The Gatekeeper: an AI model decides who gets a pass. Without one, an app opens after a long press. Mirrors extension/src/keeper.ts. */

/** An empty [key] is never written, so a backup does not even name it. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Ai(val url: String = "", val model: String = "", @EncodeDefault(EncodeDefault.Mode.NEVER) val key: String = "")

@Serializable
data class KeeperConfig(
    val name: String = "Keeper",
    val level: Int = Limits.LEVEL,
    val goals: String = "",
    val memory: List<String> = emptyList(),
    val aiOn: Boolean = false,
    val ai: Ai = Ai(),
    /** Null in older settings and backups, so read [holdFirst] and [holdMore]. */
    val holdFirstSeconds: Int? = null,
    val holdMoreSeconds: Int? = null,
)

/** How long the hold takes for the first minute. */
val KeeperConfig.holdFirst: Int get() = holdFirstSeconds ?: Limits.HOLD_FIRST_SECONDS

/** How long it takes for each further one. */
val KeeperConfig.holdMore: Int get() = holdMoreSeconds ?: Limits.HOLD_MORE_SECONDS

fun KeeperConfig.withNote(note: String): KeeperConfig =
    copy(memory = (memory.filterNot { it.equals(note, ignoreCase = true) } + note).takeLast(Limits.KEEP_NOTES))

/** Only once it is set up. Until then an app opens by holding, or nothing could open it. */
val KeeperConfig.usesAi: Boolean get() = aiOn && ai.url.isNotBlank() && ai.model.isNotBlank()

/** What [KeeperConfig.level] may be. */
val LEVELS = 1..5

@Serializable
data class Level(
    val level: Int,
    val name: String,
    /** How long the chat pauses after too many noes. */
    val pauseMin: Int,
    /** How the AI is told to sound. */
    val voice: String,
    val greet: String,
    /** How it says no and yes in a sample. */
    val no: String,
    val yes: String,
    /** What it does with a few requests, to show how strict it is. */
    val sample: List<Sample>,
)

/** A request and the minutes it gets, 0 for a no. */
@Serializable
data class Sample(val you: String, val minutes: Int)

/** What Minwise says itself when there is no answer from the AI. `{n}` is a number. */
@Serializable
data class Messages(
    val badAddress: String,
    val notEncrypted: String,
    val unreachable: String,
    val timeout: String,
    val status: String,
    val badKey: String,
    val noModels: String,
    val unreadable: String,
)

@Serializable
private data class KeeperData(
    val levels: List<Level>,
    val quick: List<String>,
    val test: String,
    val messages: Messages,
    val ownNetwork: String,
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

    val levels: List<Level> get() = data.levels
    val quick: List<String> get() = data.quick
    val messages: Messages get() = data.messages

    /** The request that tries out a connection. */
    val test: String get() = data.test

    /** Asks the model to repeat an answer that could not be read. */
    val again: String get() = data.again

    init {
        require(levels.map { it.level } == LEVELS.toList()) { "keeper.json must describe levels $LEVELS in order" }
    }

    fun level(level: Int): Level = data.levels[level - 1]

    /** Why this address of an AI service is not used, or null when it is fine. */
    fun refusal(address: String): String? {
        val url = try {
            URL(address.trim())
        } catch (_: MalformedURLException) {
            null
        }
        return when {
            url?.protocol != "https" && url?.protocol != "http" -> messages.badAddress
            // Without https, the key and the conversation can be read on the way.
            url.protocol == "http" && !ownNetwork.matches(url.host) -> messages.notEncrypted
            else -> null
        }
    }

    /** A short chat that shows how strict [level] is and how it sounds. */
    fun sample(level: Level, app: String): List<Turn> =
        listOf(Turn(mine = false, text = greeting(level, app))) + level.sample.flatMap {
            listOf(Turn(mine = true, text = it.you), Turn(mine = false, text = if (it.minutes == 0) level.no else filled(level.yes, it.minutes)))
        }

    fun greeting(level: Level, app: String): String = fill(level.greet, mapOf("app" to app))

    fun systemPrompt(keeper: KeeperConfig, ask: Ask): String {
        val level = level(keeper.level)
        return fill(
            data.system,
            mapOf(
                "name" to keeper.name, "app" to ask.app, "because" to ask.because,
                "voice" to level.voice, "time" to ask.time,
                "level" to level.level, "levelName" to level.name, "used" to ask.passesToday,
                "next" to ask.passesToday + 1, "maxPass" to Limits.MAX_PASS,
                "goals" to keeper.goals.trim().ifEmpty { "none given" },
                "memory" to keeper.memory.joinToString("; ").ifEmpty { "none" },
            ),
        )
    }

    /** Turns model output into a reply. A pass is never longer than an hour, whatever the model says. Throws when it cannot be read. */
    fun parseReply(content: String): Reply {
        val json = requireNotNull(answerIn(content)) { messages.unreadable }
        val action = json.action()!!
        val wanted = (json["minutes"] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
            ?.takeIf { it.isFinite() }?.let(::jsRound) ?: Limits.UNSAID_PASS
        return Reply(
            say = json.string("say")!!.trim(),
            action = action,
            minutes = if (action == Action.PASS) wanted.coerceIn(1, Limits.MAX_PASS) else 0,
            remember = json.string("remember")?.trim()?.take(Limits.NOTE_LENGTH)?.ifEmpty { null },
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
        /** Without an AI, a pass opens after holding a button: the more minutes, the longer the hold. */
        fun holdSeconds(minutes: Int, first: Int, more: Int): Int = first + more * (minutes - 1)

        /** What the two times of the hold come to. */
        fun holdSays(first: Int, more: Int): String = "$first s for 1 min, ${holdSeconds(5, first, more)} s for 5 min."

        /** The names in a service's list of models. Empty when it is not such a list. */
        fun modelsIn(body: String): List<String> {
            val root = try {
                Json.parseToJsonElement(body)
            } catch (_: SerializationException) {
                return emptyList()
            }
            val list = root as? JsonArray ?: (root as? JsonObject)?.get("data") as? JsonArray ?: return emptyList()
            return list.mapNotNull { (it as? JsonObject)?.string("id")?.ifBlank { null } }.distinct().sortedBy { it.lowercase() }
        }

        /** The [models] whose name has every word of [query] in it. */
        fun matching(models: List<String>, query: String): List<String> {
            val words = query.trim().split(Regex("\\s+"))
            return models.filter { model -> words.all { model.contains(it, ignoreCase = true) } }
        }

        /** [text] with the number in it. */
        fun filled(text: String, n: Int): String = fill(text, mapOf("n" to n))

        private val control = Regex("[\\u0000-\\u001f]+")
        private val lenient = Json { ignoreUnknownKeys = true }
        private val slot = Regex("\\{(\\w+)\\}")

        private fun fill(text: String, values: Map<String, Any>) =
            slot.replace(text) { values[it.groupValues[1]]?.toString() ?: it.value }

        private fun jsRound(value: Double): Int = floor(value + 0.5).toInt()

        private fun JsonObject.string(key: String) = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
    }
}
