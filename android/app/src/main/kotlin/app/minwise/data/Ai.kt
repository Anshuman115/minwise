package app.minwise.data

import app.minwise.engine.Ai
import app.minwise.engine.Ask
import app.minwise.engine.Keeper
import app.minwise.engine.KeeperConfig
import app.minwise.engine.Limits
import app.minwise.engine.Reply
import app.minwise.engine.Turn
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** The connection to an AI service that speaks the OpenAI chat format. */
object AiClient {
    /** For the action that asks. It covers the second try too. */
    const val TIMEOUT_MS = Limits.AI_SECONDS * 1000L
    private val messages get() = Gatekeeper.keeper.messages

    /** A failure whose message is written for the user. */
    class Refused(message: String) : IOException(message)

    /**
     * One answer from the model. [chat] is a random ID, the same for every message of one conversation. Some services
     * refuse a request without it. An answer that cannot be read is asked for once more.
     * Throws [IOException] or [IllegalArgumentException] with a reason.
     */
    suspend fun answer(keeper: KeeperConfig, chat: String, turns: List<Turn>, ask: Ask): Reply {
        val gatekeeper = Gatekeeper.keeper
        val conversation = listOf("system" to gatekeeper.systemPrompt(keeper, ask)) +
            turns.map { (if (it.mine) "user" else "assistant") to it.sent }
        suspend fun complete(messages: List<Pair<String, String>>): String {
            val body = question(keeper.ai.model.trim(), messages)
            return contentOf(request(keeper.ai, "chat/completions") {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("content-type", "application/json")
                setRequestProperty("x-session-id", chat)
                outputStream.use { it.write(body.encodeToByteArray()) }
            })
        }
        val first = complete(conversation)
        return try {
            gatekeeper.parseReply(first)
        } catch (_: IllegalArgumentException) {
            val said = if (first.isBlank()) emptyList() else listOf("assistant" to first)
            gatekeeper.parseReply(complete(conversation + said + ("user" to gatekeeper.again)))
        }
    }

    /** The models the service offers. Throws like [answer]. */
    suspend fun models(ai: Ai): List<String> =
        Keeper.modelsIn(request(ai, "models", notFound = messages.noModels)).ifEmpty { throw Refused(messages.noModels) }

    private fun question(model: String, messages: List<Pair<String, String>>) = buildJsonObject {
        put("model", model)
        putJsonArray("messages") {
            messages.forEach { (role, content) ->
                addJsonObject {
                    put("role", role)
                    put("content", content)
                }
            }
        }
    }.toString()

    /** Why there is no answer, in words for the user. */
    fun failure(e: Exception): String = when (e) {
        is Refused -> e.message.orEmpty()
        is TimeoutCancellationException -> Keeper.filled(messages.timeout, Limits.AI_SECONDS)
        is IOException -> messages.unreachable
        else -> messages.unreadable
    }

    /** What the service says to a request, which [send] completes. [notFound] is why there is nothing at that address. */
    private suspend fun request(
        ai: Ai, path: String, notFound: String = Keeper.filled(messages.status, HttpURLConnection.HTTP_NOT_FOUND), send: HttpURLConnection.() -> Unit = {},
    ): String {
        Gatekeeper.keeper.refusal(ai.url)?.let { throw Refused(it) }
        return runInterruptible(Dispatchers.IO) {
            val connection = URL("${ai.url.trim().trimEnd('/')}/$path").openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = TIMEOUT_MS.toInt()
                connection.readTimeout = TIMEOUT_MS.toInt()
                // A redirect could carry the key to another server.
                connection.instanceFollowRedirects = false
                if (ai.key.isNotBlank()) connection.setRequestProperty("authorization", "Bearer ${ai.key.trim()}")
                connection.send()
                when (val code = connection.responseCode) {
                    in 200..299 -> connection.inputStream.use { it.readBytes().decodeToString() }
                    HttpURLConnection.HTTP_UNAUTHORIZED -> throw Refused(messages.badKey)
                    HttpURLConnection.HTTP_NOT_FOUND -> throw Refused(notFound)
                    else -> throw Refused(Keeper.filled(messages.status, code))
                }
            } finally {
                connection.disconnect()
            }
        }
    }

    private fun contentOf(body: String): String {
        val root = Json.parseToJsonElement(body) as? JsonObject
        val first = (root?.get("choices") as? JsonArray)?.firstOrNull() as? JsonObject
        val content = (first?.get("message") as? JsonObject)?.get("content") as? JsonPrimitive
        return content?.contentOrNull.orEmpty()
    }
}
