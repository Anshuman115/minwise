package app.minwise.data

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
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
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
    private const val TIMEOUT_MS = Limits.AI_SECONDS * 1000
    private val messages get() = Gatekeeper.keeper.messages

    /** A failure whose message is written for the user. */
    class Refused(message: String) : IOException(message)

    /**
     * One answer from the model. [chat] is a random ID, the same for every message of one conversation. Some services
     * refuse a request without it. An answer that cannot be read is asked for once more, within the same time limit.
     * Throws [IOException] or [IllegalArgumentException] with a reason.
     */
    suspend fun answer(keeper: KeeperConfig, chat: String, turns: List<Turn>, ask: Ask): Reply {
        val gatekeeper = Gatekeeper.keeper
        gatekeeper.refusal(keeper.ai.url)?.let { throw Refused(it) }
        val conversation = listOf("system" to gatekeeper.systemPrompt(keeper, ask)) +
            turns.map { (if (it.mine) "user" else "assistant") to it.sent }
        suspend fun complete(messages: List<Pair<String, String>>): String {
            val body = request(keeper.ai.model.trim(), messages)
            return contentOf(runInterruptible(Dispatchers.IO) { post(keeper, chat, body) })
        }
        return withTimeoutOrNull(TIMEOUT_MS.toLong()) {
            val first = complete(conversation)
            try {
                gatekeeper.parseReply(first)
            } catch (_: IllegalArgumentException) {
                val said = if (first.isBlank()) emptyList() else listOf("assistant" to first)
                gatekeeper.parseReply(complete(conversation + said + ("user" to gatekeeper.again)))
            }
        } ?: throw Refused(Keeper.filled(messages.timeout, Limits.AI_SECONDS))
    }

    private fun request(model: String, messages: List<Pair<String, String>>) = buildJsonObject {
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
        is IOException -> messages.unreachable
        else -> messages.unreadable
    }

    private fun post(keeper: KeeperConfig, chat: String, body: String): String {
        val connection = URL("${keeper.ai.url.trim().trimEnd('/')}/chat/completions").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.doOutput = true
            // A redirect could carry the key to another server.
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("content-type", "application/json")
            connection.setRequestProperty("x-session-id", chat)
            if (keeper.ai.key.isNotBlank()) connection.setRequestProperty("authorization", "Bearer ${keeper.ai.key.trim()}")
            connection.outputStream.use { it.write(body.encodeToByteArray()) }
            val code = connection.responseCode
            if (code !in 200..299) throw Refused(Keeper.filled(messages.status, code))
            return connection.inputStream.use { it.readBytes().decodeToString() }
        } finally {
            connection.disconnect()
        }
    }

    private fun contentOf(body: String): String {
        val root = Json.parseToJsonElement(body) as? JsonObject
        val first = (root?.get("choices") as? JsonArray)?.firstOrNull() as? JsonObject
        val content = (first?.get("message") as? JsonObject)?.get("content") as? JsonPrimitive
        return content?.contentOrNull.orEmpty()
    }
}
